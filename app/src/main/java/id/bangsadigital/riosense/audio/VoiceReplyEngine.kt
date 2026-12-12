package id.bangsadigital.riosense.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Spoken answers for voice commands, using the head unit's own Android TTS (no extra APK size;
 * Google TTS has offline Indonesian & English voices).
 *
 * Lightweight: the TTS engine is created on the first reply and released after [IDLE_RELEASE_MS] of
 * silence. While speaking, music is ducked (transient audio focus) and restored afterwards.
 */
/** "Answer with voice" toggle (Controls -> Settings), on by default. */
object VoiceReplyPolicy {
    private const val PREFS = "riosense_persistent_state"
    private const val KEY = "voice_reply_enabled"
    private val _enabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val enabled: kotlinx.coroutines.flow.StateFlow<Boolean> = _enabled

    fun init(context: Context) {
        _enabled.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun setEnabled(context: Context, value: Boolean) {
        _enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}

class VoiceReplyEngine(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, AppLanguage>? = null
    private var focusRequest: AudioFocusRequest? = null
    private var activeUtteranceId: String? = null
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val releaseRunnable = Runnable { release() }

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Speaks [text]; returns false if TTS is unavailable for the language (caller can fall back to a chime). */
    fun speak(text: String, language: AppLanguage): Boolean {
        val spoken = normalizeForSpeech(text, language).trim()
        if (spoken.isEmpty()) return false
        main.removeCallbacks(releaseRunnable)
        _isSpeaking.value = true
        val engine = tts
        if (engine == null || !ready) {
            pending = spoken to language
            if (engine == null) init()
            return true
        }
        return speakNow(engine, spoken, language)
    }

    fun stop() {
        pending = null
        activeUtteranceId = null
        _isSpeaking.value = false
        tts?.stop()
        abandonFocus()
    }

    fun release() {
        main.removeCallbacks(releaseRunnable)
        activeUtteranceId = null
        _isSpeaking.value = false
        abandonFocus()
        tts?.shutdown()
        tts = null
        ready = false
        pending = null
    }

    private fun init() {
        tts = TextToSpeech(context.applicationContext) { status ->
            main.post {
                ready = status == TextToSpeech.SUCCESS
                val engine = tts ?: return@post
                if (!ready) {
                    release()
                    return@post
                }
                engine.setAudioAttributes(speechAttributes)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        main.post { onFinished(utteranceId) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        main.post { onFinished(utteranceId) }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        main.post { onFinished(utteranceId) }
                    }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        main.post { onFinished(utteranceId) }
                    }
                })
                pending?.let { (text, lang) -> speakNow(engine, text, lang) }
                pending = null
            }
        }
    }

    private fun speakNow(engine: TextToSpeech, text: String, language: AppLanguage): Boolean {
        val locale = if (language == AppLanguage.ID) Locale("id", "ID") else Locale.US
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            _isSpeaking.value = false
            scheduleRelease()
            return false
        }
        engine.setSpeechRate(1.05f)
        requestFocus()
        val id = "riosense_reply_${System.currentTimeMillis()}"
        activeUtteranceId = id
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        return true
    }

    private fun onFinished(utteranceId: String? = null) {
        if (utteranceId != null && activeUtteranceId != null && utteranceId != activeUtteranceId) {
            return
        }
        activeUtteranceId = null
        _isSpeaking.value = false
        abandonFocus()
        scheduleRelease()
    }

    private fun scheduleRelease() {
        main.removeCallbacks(releaseRunnable)
        main.postDelayed(releaseRunnable, IDLE_RELEASE_MS)
    }

    /** Duck music while speaking (it comes back to full volume afterwards). */
    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAttributes)
                .build()
            focusRequest = req
            runCatching { audioManager.requestAudioFocus(req) }
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        }
        focusRequest = null
    }

    companion object {
        private const val IDLE_RELEASE_MS = 2 * 60_000L

        /** Turns on-screen shorthand into something that sounds natural when read aloud. */
        fun normalizeForSpeech(text: String, language: AppLanguage): String {
            val id = language == AppLanguage.ID
            var s = text
                .replace("·", ", ")
                .replace("•", ", ")
                .replace("\"", "")
            s = s.replace(Regex("(\\d+)[.,](\\d)\\s?V\\b")) { m ->
                if (id) "${m.groupValues[1]} koma ${m.groupValues[2]} volt" else "${m.groupValues[1]} point ${m.groupValues[2]} volts"
            }
            s = s.replace(Regex("(\\d+)\\s?°C")) { m -> if (id) "${m.groupValues[1]} derajat" else "${m.groupValues[1]} degrees" }
            s = s.replace(Regex("(\\d+)\\s?km/h")) { m -> if (id) "${m.groupValues[1]} kilometer per jam" else "${m.groupValues[1]} kilometers per hour" }
            s = s.replace(Regex("(\\d+)[.,](\\d)\\s?PSI")) { m -> if (id) "${m.groupValues[1]} koma ${m.groupValues[2]} P S I" else "${m.groupValues[1]} point ${m.groupValues[2]} P S I" }
            s = s.replace(Regex("\\bPSI\\b"), "P S I")
            s = s.replace(Regex("\\bRPM\\b", RegexOption.IGNORE_CASE), "R P M")
            s = s.replace(Regex("\\bOBD-II\\b"), "O B D")
            s = s.replace(Regex("\\b(\\d{1,3})\\.(\\d{3})\\s?km\\b")) { m -> "${m.groupValues[1]}${m.groupValues[2]} kilometer" }
            s = s.replace(Regex("\\bkm\\b"), if (id) "kilometer" else "kilometers")
            // Tire codes read as positions
            val positions = if (id) {
                mapOf("FL" to "depan kiri", "FR" to "depan kanan", "RL" to "belakang kiri", "RR" to "belakang kanan")
            } else {
                mapOf("FL" to "front left", "FR" to "front right", "RL" to "rear left", "RR" to "rear right")
            }
            s = s.replace(Regex("\\((FL|FR|RL|RR)\\)"), "")
            positions.forEach { (code, word) -> s = s.replace(Regex("\\b$code\\b"), word) }
            return s.replace(Regex("\\s{2,}"), " ").replace(" ,", ",")
        }
    }
}
