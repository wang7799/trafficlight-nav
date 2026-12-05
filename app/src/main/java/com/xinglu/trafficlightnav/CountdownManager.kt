package com.xinglu.trafficlightnav

import android.os.Handler
import android.os.Looper
import java.util.concurrent.TimeUnit

/**
 * 倒计时管理器：以 1 秒为 tick 递减剩余秒数，并在每 tick 通过回调通知 UI。
 * 支持设定目标秒数、开始、暂停、停止、重置。
 */
class CountdownManager private constructor(
    private val handler: Handler,
    private val intervalMillis: Long = 1000
) {

    interface Listener {
        fun onTick(secondsRemaining: Int)
        fun onFinished()
    }

    private var listener: Listener? = null
    private var remainingSeconds: Int = 0
    private var targetSeconds: Int = 0
    private var isRunning: Boolean = false
    private var startTimeMillis: Long = 0

    private val runnable: Runnable = object : Runnable {
        override fun run() {
            if (!isRunning) return

            val now = System.currentTimeMillis()
            val elapsed = TimeUnit.MILLISECONDS.toSeconds(now - startTimeMillis)
            var newRemaining = targetSeconds - elapsed.toInt()

            if (newRemaining <= 0) {
                newRemaining = 0
                remainingSeconds = 0
                isRunning = false
                handler.removeCallbacks(this)
                listener?.onFinished()
            } else {
                remainingSeconds = newRemaining
                listener?.onTick(remainingSeconds)
                handler.postDelayed(this, intervalMillis)
            }
        }
    }

    companion object {
        @Volatile private var instance: CountdownManager? = null

        fun getInstance(): CountdownManager {
            return instance ?: synchronized(this) {
                instance ?: CountdownManager(Handler(Looper.getMainLooper())).also { instance = it }
            }
        }
    }

    private constructor() : this(Handler(Looper.getMainLooper()))

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    /** 设置总时长（秒），不自动开始 */
    fun setDuration(seconds: Int) {
        targetSeconds = seconds.coerceAtLeast(0)
        remainingSeconds = targetSeconds
        isRunning = false
        handler.removeCallbacks(runnable)
        listener?.onTick(remainingSeconds)
    }

    /** 开始倒计时 */
    fun start() {
        if (remainingSeconds <= 0) return
        isRunning = true
        startTimeMillis = System.currentTimeMillis()
        handler.removeCallbacks(runnable)
        listener?.onTick(remainingSeconds)
        handler.postDelayed(runnable, intervalMillis)
    }

    /** 暂停倒计时（剩余时间保留） */
    fun pause() {
        isRunning = false
        handler.removeCallbacks(runnable)
    }

    /** 停止并重置到初始时长 */
    fun reset() {
        isRunning = false
        handler.removeCallbacks(runnable)
        remainingSeconds = targetSeconds
        listener?.onTick(remainingSeconds)
    }

    /** 停止并清零 */
    fun stop() {
        isRunning = false
        handler.removeCallbacks(runnable)
        remainingSeconds = 0
        listener?.onTick(0)
    }

    fun isRunning(): Boolean = isRunning
    fun getRemainingSeconds(): Int = remainingSeconds
    fun getTargetSeconds(): Int = targetSeconds
}
