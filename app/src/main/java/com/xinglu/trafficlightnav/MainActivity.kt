package com.xinglu.trafficlightnav

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.databinding.ActivityMainBinding
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.service.TrafficLightPoller
import com.xinglu.trafficlightnav.util.CoordinateUtil

/**
 * 红绿灯领航车机版 - 主界面。
 *
 * 数据来源：
 * - 有定位时：调用百度 probe_lamp API 获取前方路口真实灯态+倒计时
 * - 无定位/API失败时：回退固定循环模拟（红60s→绿40s→黄5s）
 *
 * 提示音：变灯3咚、即将变灯最后3秒每秒1咚
 */
class MainActivity : AppCompatActivity(), CountdownManager.Listener, TrafficLightPoller.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var countdownManager: CountdownManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var soundPool: SoundPool
    private lateinit var poller: TrafficLightPoller

    private var voiceEnabled = true
    private var voiceMode = "instant"
    private var soundBeep: Int = 0
    private var lastBeepSecond = -1
    private var lastLightStatus: LightStatus = LightStatus.UNKNOWN
    private var isUsingRealData = false

    // 模拟循环（回退用）
    private val cycleStates = listOf(
        TrafficLightView.LightState.RED to 60,
        TrafficLightView.LightState.GREEN to 40,
        TrafficLightView.LightState.YELLOW to 5
    )
    private var cycleIndex = 0
    private var autoCycleEnabled = false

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

        // SoundPool
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(audioAttributes)
            .build()
        soundBeep = soundPool.load(this, android.media.AudioManager.STREAM_SYSTEM, 1)

        loadVoiceSettings()

        countdownManager = CountdownManager.getInstance()
        countdownManager.setListener(this)

        // 红绿灯轮询服务
        poller = TrafficLightPoller(this, 5000)
        poller.setListener(this)

        // 底部按钮：手动切换（仅模拟模式有效）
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

        // 检查定位权限
        if (hasLocationPermission()) {
            // 启动真实 API 轮询
            poller.start()
            // 同时启动模拟循环作为初始显示（直到真实数据到达）
            showState(TrafficLightView.LightState.RED, 60)
            autoCycleEnabled = true
            binding.switchAuto.isChecked = true
            advanceToNextCycle()
        } else {
            // 无定位权限，直接用模拟循环
            requestLocationPermission()
            switchToMockMode()
            showState(TrafficLightView.LightState.RED, 60)
            autoCycleEnabled = true
            binding.switchAuto.isChecked = true
            advanceToNextCycle()
        }
    }

    override fun onResume() {
        super.onResume()
        applyBackgroundSettings()
        loadVoiceSettings()
    }

    override fun onDestroy() {
        poller.stop()
        countdownManager.stop()
        soundPool.release()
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
        // 真实数据到达，切换到真实模式
        if (!isUsingRealData) {
            isUsingRealData = true
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
        }

        val viewState = when (light.status) {
            LightStatus.RED -> TrafficLightView.LightState.RED
            LightStatus.YELLOW -> TrafficLightView.LightState.YELLOW
            LightStatus.GREEN -> TrafficLightView.LightState.GREEN
            LightStatus.UNKNOWN -> TrafficLightView.LightState.OFF
        }

        // 灯色变化时播放提示音
        if (light.status != lastLightStatus && lastLightStatus != LightStatus.UNKNOWN) {
            playBeep(3)
        }
        lastLightStatus = light.status

        // 更新 UI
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

        // 用真实倒计时驱动 CountdownManager
        if (light.countdownSeconds > 0) {
            countdownManager.setDuration(light.countdownSeconds)
            countdownManager.start()
        }
    }

    override fun onFallback() {
        // API 失败，如果之前是真实模式则回退模拟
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
        val interval = if (voiceMode == "gentle") 400L else 250L
        Thread {
            for (i in 0 until times) {
                soundPool.play(soundBeep, 0.6f, 0.6f, 1, 0, 1f)
                try { Thread.sleep(interval) } catch (_: InterruptedException) {}
            }
        }.start()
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
