package com.example.trafficlightcountdown

import android.os.Bundle
import android.os.PowerManager
import android.view.View
import android.widget.CompoundButton
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.trafficlightcountdown.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), CountdownManager.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var countdownManager: CountdownManager
    private lateinit var wakeLock: PowerManager.WakeLock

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

        // 保持屏幕常亮，适合车机长时间展示
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "TrafficLightCountdown:WakeLock"
        )
        wakeLock.acquire()

        countdownManager = CountdownManager.getInstance()
        countdownManager.setListener(this)

        // 底部按钮：手动切换状态（点击时自动退出自动循环）
        binding.btnRed.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.RED, 60)
        }
        binding.btnYellow.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.YELLOW, 5)
        }
        binding.btnGreen.setOnClickListener {
            autoCycleEnabled = false
            binding.switchAuto.isChecked = false
            showState(TrafficLightView.LightState.GREEN, 40)
        }

        // 自动循环开关
        binding.switchAuto.setOnCheckedChangeListener { _, isChecked ->
            autoCycleEnabled = isChecked
            if (isChecked) {
                // 从当前状态继续循环
                advanceToNextCycle()
            }
        }

        // 默认进入红灯并启动自动循环
        showState(TrafficLightView.LightState.RED, 60)
        autoCycleEnabled = true
        binding.switchAuto.isChecked = true
        advanceToNextCycle()
    }

    override fun onDestroy() {
        countdownManager.stop()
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
    }

    override fun onFinished() {
        binding.tvCountdown.text = "00"
        if (autoCycleEnabled) {
            // 倒计时结束后自动进入下一个灯色
            advanceToNextCycle()
        }
    }

    /** 允许外部（如测试）查询当前是否自动循环 */
    fun isAutoCycleEnabled(): Boolean = autoCycleEnabled
}
