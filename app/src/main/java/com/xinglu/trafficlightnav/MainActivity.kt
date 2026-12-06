package com.xinglu.trafficlightnav

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.databinding.ActivityMainBinding
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.service.TrafficLightPoller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), CountdownManager.Listener, TrafficLightPoller.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var countdownManager: CountdownManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var poller: TrafficLightPoller
    private var toneGenerator: ToneGenerator? = null

    private var voiceEnabled = true
    private var voiceMode = "instant"
    private var lastBeepSecond = -1
    private var lastLightStatus: LightStatus = LightStatus.UNKNOWN
    private var isUsingRealData = false

    private val cycleStates = listOf(
        TrafficLightView.LightState.RED to 60,
        TrafficLightView.LightState.GREEN to 40,
        TrafficLightView.LightState.YELLOW to 5
    )
    private var cycleIndex = 0
    private var autoCycleEnabled = false

    // 车道方向映射
    private val roadFlowDirectionMap = mapOf(
        "11" to "直行", "12" to "左转", "13" to "右转",
        "21" to "直左混行", "22" to "直右混行", "23" to "左右混行",
        "24" to "直左右混行", "31" to "掉头", "99" to "其他"
    )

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

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyBackgroundSettings()

        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "TrafficLightNav:WakeLock"
        )
        wakeLock.acquire()

        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_SYSTEM, 80)
        } catch (e: Exception) {
            toneGenerator = null
        }

        loadVoiceSettings()

        countdownManager = CountdownManager.getInstance()
        countdownManager.setListener(this)

        poller = TrafficLightPoller(this, 5000)
        poller.setListener(this)

        binding.btnRed.setOnClickListener {
            switchToMockMode()
            showState(TrafficLightView.LightState.RED, 60)
            playBeep(2)
        }
        binding.btnYellow.setOnClickListener {
            switchToMockMode()
            showState(TrafficLightView.LightState.YELLOW, 5)
            playBeep(1)
        }
        binding.btnGreen.setOnClickListener {
            switchToMockMode()
            showState(TrafficLightView.LightState.GREEN, 40)
            playBeep(3)
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnSuperDistance.setOnClickListener {
            startActivity(Intent(this, TrafficLightsActivity::class.java))
        }

        binding.switchAuto.setOnCheckedChangeListener { _, isChecked ->
            autoCycleEnabled = isChecked
            if (isChecked && !isUsingRealData) {
                advanceToNextCycle()
            }
        }

        // 初始显示模拟模式
        binding.tvDataSource.text = "模拟模式"
        binding.tvCrossingDistance.text = "--"
        binding.tvRoadDirection.text = "--"

        if (hasLocationPermission()) {
            poller.start()
        } else {
            requestLocationPermission()
        }

        // 启动模拟循环作为初始显示
        switchToMockMode()
        showState(TrafficLightView.LightState.RED, 60)
        advanceToNextCycle()
    }

    override fun onResume() {
        super.onResume()
        applyBackgroundSettings()
        loadVoiceSettings()
    }

    override fun onDestroy() {
        poller.stop()
        countdownManager.stop()
        toneGenerator?.release()
        toneGenerator = null
        wakeLock.release()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            poller.start()
        }
    }

    // ===== TrafficLightPoller.Listener =====

    override fun onRealTimeLight(light: TrafficLightPoller.RealTimeLight) {
        if (!isUsingRealData) {
            isUsingRealData = true
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            binding.tvDataSource.text = "实时数据"
        }

        val viewState = when (light.status) {
            LightStatus.RED -> TrafficLightView.LightState.RED
            LightStatus.YELLOW -> TrafficLightView.LightState.YELLOW
            LightStatus.GREEN -> TrafficLightView.LightState.GREEN
            LightStatus.UNKNOWN -> TrafficLightView.LightState.OFF
        }

        if (light.status != lastLightStatus && lastLightStatus != LightStatus.UNKNOWN) {
            playBeep(3)
        }
        lastLightStatus = light.status

        binding.trafficLightView.setState(viewState)
        val (statusText, statusColor) = when (light.status) {
            LightStatus.RED -> getString(R.string.red_light) to R.color.light_red
            LightStatus.YELLOW -> getString(R.string.yellow_light) to R.color.light_yellow
            LightStatus.GREEN -> getString(R.string.green_light) to R.color.light_green
            LightStatus.UNKNOWN -> getString(R.string.status_unknown) to R.color.text_secondary
        }
        binding.tvStatus.text = statusText
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, statusColor))
        binding.colorBar.setBackgroundColor(ContextCompat.getColor(this, statusColor))

        // 路口距离
        binding.tvCrossingDistance.text = if (light.distance >= 1000) {
            String.format("%.1fkm", light.distance / 1000.0)
        } else {
            "${light.distance}m"
        }

        // 车道方向
        val dirText = roadFlowDirectionMap[light.roadFlowDirection] ?: light.roadFlowDirection ?: "--"
        binding.tvRoadDirection.text = dirText

        if (light.countdownSeconds > 0) {
            countdownManager.setDuration(light.countdownSeconds)
            countdownManager.start()
        }
    }

    override fun onFallback() {
        if (isUsingRealData) {
            switchToMockMode()
            advanceToNextCycle()
        }
    }

    override fun onLocationUnavailable() {
        if (isUsingRealData) {
            switchToMockMode()
            advanceToNextCycle()
        }
    }

    // ===== 模拟循环 =====

    private fun switchToMockMode() {
        isUsingRealData = false
        autoCycleEnabled = true
        binding.switchAuto.isChecked = true
        binding.tvDataSource.text = "模拟模式"
        binding.tvCrossingDistance.text = "--"
        binding.tvRoadDirection.text = "--"
    }

    private fun showState(state: TrafficLightView.LightState, seconds: Int) {
        binding.trafficLightView.setState(state)

        val (statusText, statusColor) = when (state) {
            TrafficLightView.LightState.RED -> getString(R.string.red_light) to R.color.light_red
            TrafficLightView.LightState.YELLOW -> getString(R.string.yellow_light) to R.color.light_yellow
            TrafficLightView.LightState.GREEN -> getString(R.string.green_light) to R.color.light_green
            TrafficLightView.LightState.OFF -> getString(R.string.status_unknown) to R.color.text_secondary
        }
        binding.tvStatus.text = statusText
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, statusColor))
        binding.colorBar.setBackgroundColor(ContextCompat.getColor(this, statusColor))

        countdownManager.setDuration(seconds)
        countdownManager.start()
    }

    private fun advanceToNextCycle() {
        if (!autoCycleEnabled || isUsingRealData) return
        val (state, seconds) = cycleStates[cycleIndex]
        cycleIndex = (cycleIndex + 1) % cycleStates.size
        showState(state, seconds)
    }

    // ===== CountdownManager.Listener =====

    override fun onTick(secondsRemaining: Int) {
        binding.tvCountdown.text = String.format("%02d", secondsRemaining)
        if (secondsRemaining <= 3 && secondsRemaining > 0 && secondsRemaining != lastBeepSecond) {
            lastBeepSecond = secondsRemaining
            playBeep(1)
        }
    }

    override fun onFinished() {
        binding.tvCountdown.text = "00"
        lastBeepSecond = -1
        if (!isUsingRealData) {
            playBeep(3)
            advanceToNextCycle()
        }
    }

    // ===== 提示音 =====

    private fun playBeep(times: Int) {
        if (!voiceEnabled || voiceMode == "silent") return
        val intervalMs = if (voiceMode == "gentle") 400L else 250L
        CoroutineScope(Dispatchers.IO).launch {
            val tone = toneGenerator ?: return@launch
            for (i in 0 until times) {
                try {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                } catch (_: Exception) {}
                delay(intervalMs)
            }
        }
    }

    // ===== 设置 =====

    private fun applyBackgroundSettings() {
        val prefs: SharedPreferences = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val bgColorStr = prefs.getString("pref_bg_color", "#0B0E14") ?: "#0B0E14"
        val opacityStr = prefs.getString("pref_bg_opacity", "100") ?: "100"
        val bgColor = Color.parseColor(bgColorStr)
        val opacity = opacityStr.toIntOrNull() ?: 100
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        val finalColor = Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        binding.root.setBackgroundColor(finalColor)
    }

    private fun loadVoiceSettings() {
        val prefs: SharedPreferences = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        voiceEnabled = prefs.getBoolean("pref_voice_enabled", true)
        voiceMode = prefs.getString("pref_voice_mode", "instant") ?: "instant"
    }

    // ===== 权限 =====

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocationPermission() {
        if (!hasLocationPermission()) {
            androidx.core.app.ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                1001
            )
        }
    }
}
