package com.xinglu.trafficlightnav

import android.os.Handler
import android.os.Looper
import java.util.concurrent.TimeUnit

/**
 * 鍊掕鏃剁鐞嗗櫒锛氫互 1 绉掍负 tick 閫掑噺鍓╀綑绉掓暟锛屽苟鍦ㄦ瘡 tick 閫氳繃鍥炶皟閫氱煡 UI銆? * 鏀寔璁惧畾鐩爣绉掓暟銆佸紑濮嬨€佹殏鍋溿€佸仠姝€侀噸缃€? */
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

    /** 璁剧疆鎬绘椂闀匡紙绉掞級锛屼笉鑷姩寮€濮?*/
    fun setDuration(seconds: Int) {
        targetSeconds = seconds.coerceAtLeast(0)
        remainingSeconds = targetSeconds
        isRunning = false
        handler.removeCallbacks(runnable)
        listener?.onTick(remainingSeconds)
    }

    /** 寮€濮嬪€掕鏃?*/
    fun start() {
        if (remainingSeconds <= 0) return
        isRunning = true
        startTimeMillis = System.currentTimeMillis()
        handler.removeCallbacks(runnable)
        listener?.onTick(remainingSeconds)
        handler.postDelayed(runnable, intervalMillis)
    }

    /** 鏆傚仠鍊掕鏃讹紙鍓╀綑鏃堕棿淇濈暀锛?*/
    fun pause() {
        isRunning = false
        handler.removeCallbacks(runnable)
    }

    /** 鍋滄骞堕噸缃埌鍒濆鏃堕暱 */
    fun reset() {
        isRunning = false
        handler.removeCallbacks(runnable)
        remainingSeconds = targetSeconds
        listener?.onTick(remainingSeconds)
    }

    /** 鍋滄骞舵竻闆?*/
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
