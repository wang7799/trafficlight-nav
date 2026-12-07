package com.xinglu.trafficlightnav.voice

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * 语音播报（TTS）。
 *
 * 车机驾驶场景下视线不能离开路面，变灯前用一句话提示比看屏幕更安全。
 * 做了三重保护：语种不可用时自动降级为静默、同一句话 6 秒内不重复、
 * TTS 引擎初始化失败时全部方法安全返回，不影响主流程。
 */
class VoiceAnnouncer(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var languageSupported = false
    private var lastSpokenAt = 0L
    private var lastSpokenText = ""

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    val result = try {
                        tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                    } catch (e: Exception) {
                        null
                    }
                    languageSupported = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }
        } catch (e: Exception) {
            ready = false
        }
    }

    fun isAvailable(): Boolean = ready && languageSupported

    /**
     * 播报一句话。
     *
     * @param minIntervalMs 与上一句的最小间隔，避免连续变灯时话赶话。
     */
    fun speak(text: String, minIntervalMs: Long = DEFAULT_INTERVAL_MS) {
        if (!isAvailable() || text.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (text == lastSpokenText && now - lastSpokenAt < DUPLICATE_WINDOW_MS) return
        if (now - lastSpokenAt < minIntervalMs) return

        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tln-$now")
            lastSpokenAt = now
            lastSpokenText = text
        } catch (e: Exception) {
            // 播报失败不影响显示
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // ignore
        }
        tts = null
        ready = false
    }

    private companion object {
        const val DEFAULT_INTERVAL_MS = 4000L
        const val DUPLICATE_WINDOW_MS = 6000L
    }
}
