package com.xinglu.trafficlightnav

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.core.DirectionMatcher
import com.xinglu.trafficlightnav.core.LampTimeline
import com.xinglu.trafficlightnav.databinding.ActivityMainBinding
import com.xinglu.trafficlightnav.location.LocationProvider
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.Turner
import com.xinglu.trafficlightnav.service.LiveTrafficLightEngine
import com.xinglu.trafficlightnav.voice.VoiceAnnouncer
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 主界面：实时显示前方路口的灯色 + 方向 + 倒计时。
 *
 * 界面本身不做任何计算，只订阅 [LiveTrafficLightEngine.state] 渲染；
 * 定位、请求、插值全部在引擎里完成，保证切到设置页再回来能无缝续上。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var engine: LiveTrafficLightEngine
    private lateinit var locationProvider: LocationProvider
    private lateinit var announcer: VoiceAnnouncer

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var renderJob: Job? = null

    private var toneGenerator: ToneGenerator? = null
    private var voiceEnabled = true
    private var voiceMode = "instant"
    private var ttsEnabled = true

    private var lastBeepSecond = -1
    private var lastStatus: LightStatus = LightStatus.UNKNOWN
    private var lastAnnounceKey = ""
    private var lampSignature = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        // 车机常驻显示，用 KEEP_SCREEN_ON 比 WakeLock 更温和
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyBackgroundSettings()

        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_SYSTEM, 80)
        } catch (e: Exception) {
            toneGenerator = null
        }

        announcer = VoiceAnnouncer(this)
        engine = LiveTrafficLightEngine.getInstance(this)
        locationProvider = LocationProvider(this)

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnDiagnose.setOnClickListener {
            startActivity(Intent(this, TrafficLightsActivity::class.java))
        }
        binding.btnRefresh.setOnClickListener {
            engine.refreshNow()
            playBeep(1)
        }

        binding.btnTurnStraight.setOnClickListener { switchTurner(Turner.STRAIGHT) }
        binding.btnTurnLeft.setOnClickListener { switchTurner(Turner.LEFT) }
        binding.btnTurnRight.setOnClickListener { switchTurner(Turner.RIGHT) }

        renderTurner(Turner.fromName(readPrefs().getString("pref_turner", null)))
    }

    override fun onResume() {
        super.onResume()
        applyBackgroundSettings()
        loadVoiceSettings()
        ensureLocationPermission()
        engine.start()

        renderJob?.cancel()
        renderJob = uiScope.launch {
            engine.state.collect { state -> render(state) }
        }
    }

    override fun onPause() {
        renderJob?.cancel()
        renderJob = null
        engine.stop()
        super.onPause()
    }

    override fun onDestroy() {
        uiScope.cancel()
        toneGenerator?.release()
        toneGenerator = null
        announcer.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LocationProvider.REQUEST_CODE) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                engine.refreshNow()
                engine.start()
            }
        }
    }

    // ===== 渲染 =====

    private fun render(state: LiveTrafficLightEngine.UiState) {
        // 顶部定位状态
        binding.tvLocStatus.text = when {
            state.phase == LiveTrafficLightEngine.Phase.NO_PERMISSION -> getString(R.string.locating)
            state.locationAgeSec < 0 -> getString(R.string.locating)
            state.locationAgeSec <= 3 -> "GPS ${state.speedKmh}km/h"
            else -> "GPS ${state.locationAgeSec}s 前 · ${state.speedKmh}km/h"
        }

        // 路口距离 / 方向
        binding.tvCrossingDistance.text = when {
            state.distanceMeters < 0 -> "--"
            state.distanceMeters >= 1000 ->
                getString(R.string.distance_km_fmt, state.distanceMeters / 1000.0)
            else -> getString(R.string.distance_fmt, state.distanceMeters)
        }

        val lampLabel = state.activeLamp?.label ?: state.turner.label()
        binding.tvRoadDirection.text =
            if (state.activeLamp == null) lampLabel else {
                getString(R.string.direction_confidence_fmt, lampLabel, state.confidence)
            }

        // 灯态
        val status = state.status
        val statusColor = statusColor(status)
        binding.tvStatus.text = status.label()
        binding.tvStatus.setTextColor(statusColor)
        binding.colorBar.setBackgroundColor(statusColor)
        binding.trafficLightView.setState(viewState(status))

        // 倒计时（-1 表示服务端没下发倒计时）
        binding.tvCountdown.setTextColor(statusColor)
        binding.tvCountdown.text = if (state.countdown >= 0) {
            String.format(Locale.US, "%02d", state.countdown)
        } else {
            getString(R.string.unknown_countdown)
        }
        binding.tvUnit.text = if (state.countdown >= 0) {
            getString(R.string.seconds_unit)
        } else {
            getString(R.string.no_countdown_hint)
        }

        // 数据来源 / 错误信息
        binding.tvDataSource.text = state.message
        binding.tvDataSource.setTextColor(
            when (state.phase) {
                LiveTrafficLightEngine.Phase.ERROR -> ContextCompat.getColor(this, R.color.light_red)
                LiveTrafficLightEngine.Phase.LIVE -> ContextCompat.getColor(this, R.color.text_tertiary)
                else -> ContextCompat.getColor(this, R.color.text_secondary)
            }
        )

        renderTurner(state.turner)
        renderLampRows(state)
        handleFeedback(state)
    }

    private fun renderTurner(turner: Turner) {
        val active = ContextCompat.getColor(this, R.color.accent_teal)
        val normal = ContextCompat.getColor(this, R.color.text_secondary)
        val pairs = listOf(
            binding.btnTurnStraight to Turner.STRAIGHT,
            binding.btnTurnLeft to Turner.LEFT,
            binding.btnTurnRight to Turner.RIGHT
        )
        for ((button, target) in pairs) {
            val isActive = target == turner
            button.setBackgroundResource(
                if (isActive) R.drawable.btn_turn_active else R.drawable.btn_turn_normal
            )
            button.setTextColor(if (isActive) active else normal)
        }
    }

    /** 右侧「路口各方向」列表：只在方向集合变化时重建视图。 */
    private fun renderLampRows(state: LiveTrafficLightEngine.UiState) {
        val crossing = state.crossing
        if (crossing == null) {
            if (lampSignature.isNotEmpty()) {
                lampSignature = ""
                binding.containerLamps.removeAllViews()
            }
            return
        }

        val sorted = DirectionMatcher.sortForDisplay(crossing.lamps, state.turner)
        val signature = sorted.joinToString("|") { "${it.directionCode}:${it.phases.size}" }
        if (signature != lampSignature) {
            lampSignature = signature
            binding.containerLamps.removeAllViews()
            for (lamp in sorted) {
                val row = layoutInflater.inflate(
                    R.layout.item_lamp_mini, binding.containerLamps, false
                )
                row.tag = lamp.directionCode
                binding.containerLamps.addView(row)
            }
        }

        val elapsed = state.dataAgeSec.coerceAtLeast(0)
        for (index in 0 until binding.containerLamps.childCount) {
            val row = binding.containerLamps.getChildAt(index) as LinearLayout
            val lamp = sorted.getOrNull(index) ?: continue
            val snapshot = LampTimeline.resolve(lamp.phases, elapsed)
            val isActive = lamp == state.activeLamp

            row.alpha = if (isActive) 1f else 0.58f
            (row.findViewById<TextView>(R.id.tvLampDirection)).apply {
                text = lamp.label
                setTextColor(
                    ContextCompat.getColor(
                        this@MainActivity,
                        if (isActive) R.color.accent_teal else R.color.text_secondary
                    )
                )
            }
            (row.findViewById<TextView>(R.id.tvLampStatus)).apply {
                val st = snapshot?.status ?: LightStatus.UNKNOWN
                text = st.label()
                setTextColor(statusColor(st))
            }
            (row.findViewById<TextView>(R.id.tvLampCountdown)).apply {
                val remaining = snapshot?.remainingSec ?: -1
                text = if (remaining >= 0) remaining.toString() else "--"
                setTextColor(
                    ContextCompat.getColor(
                        this@MainActivity,
                        if (isActive) R.color.text_primary else R.color.text_tertiary
                    )
                )
            }
            row.findViewById<View>(R.id.lampDot).setBackgroundResource(
                dotRes(snapshot?.status ?: LightStatus.UNKNOWN)
            )
        }
    }

    /** 变灯提示音 + 语音播报。 */
    private fun handleFeedback(state: LiveTrafficLightEngine.UiState) {
        val status = state.status
        val countdown = state.countdown

        if (status != lastStatus) {
            if (lastStatus != LightStatus.UNKNOWN) {
                playBeep(if (status == LightStatus.GREEN) 3 else 2)
                if (status == LightStatus.GREEN) {
                    announce("绿灯，可以通行", state)
                } else if (status == LightStatus.RED && state.distanceMeters in 0..200) {
                    announce("前方红灯", state)
                }
            }
            lastStatus = status
            lastBeepSecond = -1
        }

        // 红灯即将结束：提醒准备起步
        if (status == LightStatus.RED && countdown in 1..3 && countdown != lastBeepSecond) {
            lastBeepSecond = countdown
            playBeep(1)
            if (countdown == 3) announce("准备起步", state)
        }

        // 绿灯即将结束：提醒不要抢行
        if (status == LightStatus.GREEN && countdown in 1..3 && countdown != lastBeepSecond) {
            lastBeepSecond = countdown
            playBeep(1)
        }
    }

    private fun announce(text: String, state: LiveTrafficLightEngine.UiState) {
        if (!ttsEnabled) return
        val key = "$text-${state.dataAgeSec / 10}"
        if (key == lastAnnounceKey) return
        lastAnnounceKey = key
        announcer.speak(text)
    }

    private fun switchTurner(turner: Turner) {
        engine.setTurner(turner)
        renderTurner(turner)
        playBeep(1)
    }

    // ===== 提示音 =====

    private fun playBeep(times: Int) {
        if (!voiceEnabled || voiceMode == "silent") return
        val intervalMs = if (voiceMode == "gentle") 400L else 220L
        CoroutineScope(Dispatchers.IO).launch {
            val tone = toneGenerator ?: return@launch
            for (i in 0 until times) {
                try {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                } catch (e: Exception) {
                    // ignore
                }
                delay(intervalMs)
            }
        }
    }

    // ===== 设置 =====

    private fun readPrefs(): SharedPreferences =
        getSharedPreferences(LiveTrafficLightEngine.PREFS_NAME, Context.MODE_PRIVATE)

    private fun applyBackgroundSettings() {
        val prefs = readPrefs()
        val bgColorStr = prefs.getString("pref_bg_color", "#0B0E14") ?: "#0B0E14"
        val opacityStr = prefs.getString("pref_bg_opacity", "100") ?: "100"
        val bgColor = try {
            Color.parseColor(bgColorStr)
        } catch (e: Exception) {
            Color.parseColor("#0B0E14")
        }
        val opacity = opacityStr.toIntOrNull() ?: 100
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        val finalColor =
            Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        binding.root.setBackgroundColor(finalColor)
    }

    private fun loadVoiceSettings() {
        val prefs = readPrefs()
        voiceEnabled = prefs.getBoolean("pref_voice_enabled", true)
        voiceMode = prefs.getString("pref_voice_mode", "instant") ?: "instant"
        ttsEnabled = prefs.getBoolean("pref_tts", true)
    }

    private fun ensureLocationPermission() {
        if (!locationProvider.hasLocationPermission()) {
            locationProvider.requestLocationPermission(this)
        }
    }

    private fun statusColor(status: LightStatus): Int = ContextCompat.getColor(
        this,
        when (status) {
            LightStatus.RED -> R.color.light_red
            LightStatus.YELLOW -> R.color.light_yellow
            LightStatus.GREEN -> R.color.light_green
            LightStatus.FLASH_YELLOW -> R.color.light_yellow
            LightStatus.OFF, LightStatus.UNKNOWN -> R.color.text_secondary
        }
    )

    private fun viewState(status: LightStatus): TrafficLightView.LightState = when (status) {
        LightStatus.RED -> TrafficLightView.LightState.RED
        LightStatus.YELLOW -> TrafficLightView.LightState.YELLOW
        LightStatus.GREEN -> TrafficLightView.LightState.GREEN
        LightStatus.FLASH_YELLOW -> TrafficLightView.LightState.YELLOW
        LightStatus.OFF, LightStatus.UNKNOWN -> TrafficLightView.LightState.OFF
    }

    private fun dotRes(status: LightStatus): Int = when (status) {
        LightStatus.RED -> R.drawable.dot_red
        LightStatus.YELLOW, LightStatus.FLASH_YELLOW -> R.drawable.dot_yellow
        LightStatus.GREEN -> R.drawable.dot_green
        LightStatus.OFF, LightStatus.UNKNOWN -> R.drawable.dot_gray
    }
}
