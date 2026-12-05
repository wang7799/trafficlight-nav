package com.xinglu.trafficlightnav

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PorterDuff
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.databinding.ActivityMainBinding
import com.xinglu.trafficlightnav.model.TrafficLight

/**
 * 红绿灯领航车机版 - 主界面。
 *
 * 特性：
 * - 全屏、横屏、常亮，适合车机长时间展示
 * - 超大倒计时 + 当前灯色状态 + 灯色指示条
 * - 手动/自动循环切换
 * - 咚咚咚提示音（SoundPool，变灯/即将变灯时触发）
 * - 背景颜色与透明度自定义
 */
class MainActivity : AppCompatActivity(), CountdownManager.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var countdownManager: CountdownManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var soundPool: SoundPool

    private var voiceEnabled = true
    private var voiceMode = "instant" // instant | gentle | silent

    // SoundPool 音效 ID
    private var soundBeep: Int = 0
    private var lastBeepSecond = -1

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

        // 初始化 SoundPool（咚咚咚提示音）
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(audioAttributes)
            .build()
        // 加载系统自带的 UI 提示音
        soundBeep = soundPool.load(this, android.media.AudioManager.STREAM_SYSTEM, 1)

        loadVoiceSettings()

        countdownManager = CountdownManager.getInstance()
        countdownManager.setListener(this)

        // 底部按钮：手动切换状态
        binding.btnRed.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.RED, 60)
            playBeep(2)
        }
        binding.btnYellow.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.YELLOW, 5)
            playBeep(1)
        }
        binding.btnGreen.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.GREEN, 40)
            playBeep(3)
        }

        // 设置入口
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // 超视距探测入口
        binding.btnSuperDistance.setOnClickListener {
            startActivity(Intent(this, TrafficLightsActivity::class.java))
        }

        // 自动循环开关
        binding.switchAuto.setOnCheckedChangeListener { _, isChecked ->
            autoCycleEnabled = isChecked
            if (isChecked) {
                advanceToNextCycle()
            }
        }

        // 默认进入红灯并启动自动循环
        showState(TrafficLightView.LightState.RED, 60)
        autoCycleEnabled = true
        binding.switchAuto.isChecked = true
        advanceToNextCycle()
    }

    override fun onResume() {
        super.onResume()
        applyBackgroundSettings()
        loadVoiceSettings()
    }

    override fun onDestroy() {
        countdownManager.stop()
        soundPool.release()
        wakeLock.release()
        super.onDestroy()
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

        // 灯色指示条联动
        binding.colorBar.setBackgroundColor(ContextCompat.getColor(this, statusColor))

        countdownManager.setDuration(seconds)
        countdownManager.start()
    }

    private fun advanceToNextCycle() {
        if (!autoCycleEnabled) return
        val (state, seconds) = cycleStates[cycleIndex]
        cycleIndex = (cycleIndex + 1) % cycleStates.size
        showState(state, seconds)
    }

    override fun onTick(secondsRemaining: Int) {
        binding.tvCountdown.text = String.format("%02d", secondsRemaining)

        // 即将变灯时（最后3秒）咚咚咚提醒
        if (secondsRemaining <= 3 && secondsRemaining > 0 && secondsRemaining != lastBeepSecond) {
            lastBeepSecond = secondsRemaining
            playBeep(1)
        }
    }

    override fun onFinished() {
        binding.tvCountdown.text = "00"
        lastBeepSecond = -1
        // 变灯时咚咚咚
        playBeep(3)
        if (autoCycleEnabled) {
            advanceToNextCycle()
        }
    }

    /**
     * 播放咚咚咚提示音。
     * @param times 连续播放次数（1=单咚，2=双咚，3=三咚）
     */
    private fun playBeep(times: Int) {
        if (!voiceEnabled || voiceMode == "silent") return
        val interval = if (voiceMode == "gentle") 400L else 250L
        for (i in 0 until times) {
            soundPool.play(soundBeep, 0.6f, 0.6f, 1, 0, 1f)
            try {
                Thread.sleep(interval)
            } catch (_: InterruptedException) {}
        }
    }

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
}
