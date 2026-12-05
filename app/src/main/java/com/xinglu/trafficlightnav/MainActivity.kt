package com.xinglu.trafficlightnav

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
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
 * - 超大倒计时 + 当前灯色状态
 * - 手动/自动循环切换
 * - TextToSpeech 语音播报（红变绿/起步/减速等灯）
 * - 背景颜色与透明度自定义（来自 SharedPreferences，由设置页维护）
 */
class MainActivity : AppCompatActivity(), CountdownManager.Listener, TextToSpeech.OnInitListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var countdownManager: CountdownManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var tts: TextToSpeech

    // 播放报文案，由语音模式决定是否实际播报
    private var voiceEnabled = true
    private var voiceMode = "instant" // instant | gentle | silent

    // 自动循环周期：红灯 60s → 绿灯 40s → 黄灯 5s → 回到红灯
    private val cycleStates = listOf(
        TrafficLightView.LightState.RED to 60,
        TrafficLightView.LightState.GREEN to 40,
        TrafficLightView.LightState.YELLOW to 5
    )
    private var cycleIndex = 0
    private var autoCycleEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 车机全屏显示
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

        // 恢复用户自定义的背景色与透明度
        applyBackgroundSettings()

        // 保持屏幕常亮，适合车机长时间展示
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "TrafficLightNav:WakeLock"
        )
        wakeLock.acquire()

        // 初始化语音播报
        tts = TextToSpeech(this, this)
        loadVoiceSettings()

        countdownManager = CountdownManager.getInstance()
        countdownManager.setListener(this)

        // 底部按钮：手动切换状态（点击时自动退出自动循环）
        binding.btnRed.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.RED, 60)
            speak(getString(R.string.speak_red))
        }
        binding.btnYellow.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.YELLOW, 5)
            speak(getString(R.string.speak_yellow))
        }
        binding.btnGreen.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.GREEN, 40)
            speak(getString(R.string.speak_green))
        }

        // 设置入口：点击状态区进入设置页
        binding.tvStatus.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // 超视距探测入口：点击顶部“超视距 2km”进入附近红绿灯页
        binding.tvSuperDistance.setOnClickListener {
            openTrafficLights()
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
        // 从设置页返回后，重新应用背景色与透明度
        applyBackgroundSettings()
        loadVoiceSettings()
    }

    override fun onDestroy() {
        countdownManager.stop()
        tts.shutdown()
        wakeLock.release()
        super.onDestroy()
    }

    /** 切换到指定灯色并启动对应倒计时 */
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

        countdownManager.setDuration(seconds)
        countdownManager.start()
    }

    /** 自动循环：进入下一个灯色状态 */
    private fun advanceToNextCycle() {
        if (!autoCycleEnabled) return
        val (state, seconds) = cycleStates[cycleIndex]
        cycleIndex = (cycleIndex + 1) % cycleStates.size
        showState(state, seconds)
    }

    override fun onTick(secondsRemaining: Int) {
        binding.tvCountdown.text = String.format("%02d", secondsRemaining)

        // 即将变灯时语音提醒（“马上要变灯了”）
        if (secondsRemaining <= 3 && secondsRemaining > 0) {
            speak(getString(R.string.speak_soon))
        }
    }

    override fun onFinished() {
        binding.tvCountdown.text = "00"
        if (autoCycleEnabled) {
            // 倒计时结束后自动进入下一个灯色
            advanceToNextCycle()
        }
    }

    /** 点击“超视距 2km”入口，进入附近红绿灯探测页 */
    private fun openTrafficLights() {
        startActivity(Intent(this, TrafficLightsActivity::class.java))
    }

    /** 附近绿灯语音提醒（在超视距页可复用） */
    fun speakNearbyGreenLights(lights: List<TrafficLight>) {
        val greenLights = lights.filter { it.isGreen() && it.distanceMeters <= 2000 }
        if (greenLights.isNotEmpty() && voiceEnabled && voiceMode != "silent") {
            val names = greenLights.joinToString("、") { it.name }
            speak("前方${greenLights.size}盏绿灯，$names，可以起步")
        }
    }

    /** 根据用户设置应用背景色与透明度 */
    private fun applyBackgroundSettings() {
        val prefs: SharedPreferences = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val bgColorStr = prefs.getString("pref_bg_color", "#0B0E14") ?: "#0B0E14"
        val opacityStr = prefs.getString("pref_bg_opacity", "100") ?: "100"
        val bgColor = Color.parseColor(bgColorStr)
        val opacity = opacityStr.toIntOrNull() ?: 100 // 0..100，100 为不透明

        // 将不透明度合成到背景色的 Alpha 通道
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        val finalColor = Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        binding.root.setBackgroundColor(finalColor)
    }

    /** 加载语音播报设置 */
    private fun loadVoiceSettings() {
        val prefs: SharedPreferences = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        voiceEnabled = prefs.getBoolean("pref_voice_enabled", true)
        voiceMode = prefs.getString("pref_voice_mode", "instant") ?: "instant"
    }

    /** 语音播报：受开关与模式控制 */
    private fun speak(text: String) {
        if (!voiceEnabled || voiceMode == "silent") return
        // 轻柔模式下添加前缀，区分提醒语气
        val speakText = if (voiceMode == "gentle") "温馨提示，$text" else text
        tts.speak(speakText, TextToSpeech.QUEUE_ADD, null)
    }

    override fun onInit(status: Int) {
        // TTS 初始化完成，无需额外处理
    }
}
