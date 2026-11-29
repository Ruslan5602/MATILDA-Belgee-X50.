package com.jarvis.belgee

import android.content.Context
import org.vosk.Recognizer

/** VOISK-compatible speech endpoint preferences. Values are seconds. */
class VoiceRecognitionSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("matilda_voice_settings", Context.MODE_PRIVATE)
    var startWaitSeconds: Float
        get() = prefs.getFloat(KEY_START_WAIT, 3.0f).coerceIn(1.0f, 5.0f)
        set(value) { prefs.edit().putFloat(KEY_START_WAIT, value.coerceIn(1.0f, 5.0f)).apply() }
    var silenceStopSeconds: Float
        get() = prefs.getFloat(KEY_SILENCE_STOP, 1.5f).coerceIn(0.5f, 3.0f)
        set(value) { prefs.edit().putFloat(KEY_SILENCE_STOP, value.coerceIn(0.5f, 3.0f)).apply() }

    /** Uses Vosk's endpoint-delay API without hard-linking a method absent in older AAR builds. */
    fun applyTo(recognizer: Recognizer): Boolean = runCatching {
        val method = recognizer.javaClass.getMethod("setEndpointerDelays", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        method.invoke(recognizer, startWaitSeconds, silenceStopSeconds, 20.0f)
        true
    }.getOrDefault(false)

    companion object {
        private const val KEY_START_WAIT = "speech_start_wait_seconds"
        private const val KEY_SILENCE_STOP = "silence_stop_seconds"
    }
}
