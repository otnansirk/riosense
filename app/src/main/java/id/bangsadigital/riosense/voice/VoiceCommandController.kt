package id.bangsadigital.riosense.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import id.bangsadigital.riosense.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class VoiceFeedbackCard(
    val title: String,
    val subtitle: String,
    val detailLines: List<String> = emptyList(),
    val isError: Boolean = false,
    val speakDetails: Boolean = true,
    val spokenText: String? = null,
    val replyLanguage: AppLanguage? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VoiceUiState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val audioLevel: Float = 0f,
    val feedbackCard: VoiceFeedbackCard? = null
)

/**
 * 3-Tier Seamless Bilingual (ID & EN) Speech-to-Text controller for RioSense:
 *
 * 1. **Tier 1 — Online + Google Speech:** uses streaming Android/Google SpeechRecognizer
 *    (bilingual `id-ID` + `en-US`) while silently checking & downloading missing on-device
 *    language packs in the background on Android 13+.
 * 2. **Tier 2 — Offline + Google On-Device Pack ready:** uses Android On-Device SpeechRecognizer.
 * 3. **Tier 3 — Universal Embedded Fallback:** automatically uses [SherpaOfflineSttEngine]
 *    (embedded Streaming Zipformer2-ID INT8) whenever Google Speech is unavailable (e.g. Nakamichi HU),
 *    when offline without a downloaded pack, or when Android speech errors out.
 */
class VoiceCommandController(
    private val context: Context,
    private val onTranscriptReady: (transcript: String, usedOfflineStt: Boolean) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sherpaOfflineStt = SherpaOfflineSttEngine(context.applicationContext)
    private var speechRecognizer: SpeechRecognizer? = null
    private var warmupRecognizer: SpeechRecognizer? = null
    private var recognizerIsOnDevice: Boolean = false
    private var activeLanguage: AppLanguage = AppLanguage.ID
    private var currentSessionOffline: Boolean = false
    private var hasRetriedOfflineThisTurn: Boolean = false
    private var hasFallenBackToSherpaThisTurn: Boolean = false

    @Volatile private var googleOnDeviceIdReady: Boolean = false
    @Volatile private var googleOnDeviceEnReady: Boolean = false
    private var supportChecked: Boolean = false
    private var silentDownloadAttempted: Boolean = false

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var listenFocusRequest: AudioFocusRequest? = null
    private var hasLegacyListenFocus: Boolean = false

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private val dismissRunnable = Runnable {
        _uiState.update { it.copy(feedbackCard = null) }
    }

    init {
        warmUpOfflinePacksSilently()
    }

    /** Always true because embedded Sherpa Zipformer2-ID INT8 is bundled in APK. */
    fun isAvailable(): Boolean = true

    fun isOnDeviceAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun startListening(language: AppLanguage) {
        mainHandler.post {
            activeLanguage = language
            hasRetriedOfflineThisTurn = false
            hasFallenBackToSherpaThisTurn = false
            cancelDismissTimer()

            val online = isNetworkOnline()
            if (!supportChecked || (online && !silentDownloadAttempted)) {
                warmUpOfflinePacksSilently()
            }

            when {
                online && SpeechRecognizer.isRecognitionAvailable(context) -> {
                    startRecognitionInternal(language = language, forceOffline = false)
                }
                !online && isOnDeviceAvailable() && isGoogleOnDeviceReady() -> {
                    startRecognitionInternal(language = language, forceOffline = true)
                }
                else -> {
                    startSherpaOfflineStt(language)
                }
            }
        }
    }

    /**
     * Silently checks Android 13+ on-device pack status for both `id-ID` and `en-US`,
     * and triggers background download when online without showing any UI prompt.
     */
    fun warmUpOfflinePacksSilently() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isOnDeviceAvailable()) {
            supportChecked = true
            return
        }
        val online = isNetworkOnline()
        if (supportChecked && (!online || silentDownloadAttempted)) return

        supportChecked = true
        if (online) silentDownloadAttempted = true

        runCatching { warmupRecognizer?.destroy() }
        val checker = runCatching {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
        }.getOrNull() ?: return
        warmupRecognizer = checker

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        runCatching {
            checker.checkRecognitionSupport(
                intent,
                context.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        val installed = support.installedOnDeviceLanguages.map { it.lowercase(Locale.US) }
                        val pending = support.pendingOnDeviceLanguages.map { it.lowercase(Locale.US) }
                        val supported = support.supportedOnDeviceLanguages.map { it.lowercase(Locale.US) }

                        googleOnDeviceIdReady = installed.any { it.startsWith("id") }
                        googleOnDeviceEnReady = installed.any { it.startsWith("en") }

                        VoiceDebugLog.log(
                            context,
                            "RioSenseVoice",
                            "Google on-device ready: id=$googleOnDeviceIdReady en=$googleOnDeviceEnReady"
                        )

                        if (!online) {
                            finishWarmupChecker()
                            return
                        }

                        val missingTargets = buildList {
                            // Always prepare id-ID first, then en-US so offline stays bilingual
                            for (prefix in listOf("id", "en")) {
                                val has = installed.any { it.startsWith(prefix) } || pending.any { it.startsWith(prefix) }
                                if (!has) {
                                    supported.firstOrNull { it.startsWith(prefix) }?.let { add(it) }
                                }
                            }
                        }

                        if (missingTargets.isEmpty()) {
                            finishWarmupChecker()
                        } else {
                            downloadLocalesSilently(checker, ArrayDeque(missingTargets))
                        }
                    }

                    override fun onError(error: Int) {
                        finishWarmupChecker()
                    }
                }
            )
        }.onFailure {
            finishWarmupChecker()
        }
    }

    private fun downloadLocalesSilently(checker: SpeechRecognizer, queue: ArrayDeque<String>) {
        if (queue.isEmpty()) {
            refreshReadyFlagsAndFinish(checker)
            return
        }
        val locale = queue.removeFirst()
        val dlIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                checker.triggerModelDownload(
                    dlIntent,
                    context.mainExecutor,
                    object : ModelDownloadListener {
                        override fun onProgress(completedPercent: Int) = Unit

                        override fun onSuccess() {
                            if (locale.lowercase(Locale.US).startsWith("id")) googleOnDeviceIdReady = true
                            if (locale.lowercase(Locale.US).startsWith("en")) googleOnDeviceEnReady = true
                            downloadLocalesSilently(checker, queue)
                        }

                        override fun onScheduled() {
                            downloadLocalesSilently(checker, queue)
                        }

                        override fun onError(error: Int) {
                            downloadLocalesSilently(checker, queue)
                        }
                    }
                )
            }.onFailure {
                downloadLocalesSilently(checker, queue)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { checker.triggerModelDownload(dlIntent) }
            downloadLocalesSilently(checker, queue)
        } else {
            finishWarmupChecker()
        }
    }

    private fun refreshReadyFlagsAndFinish(checker: SpeechRecognizer) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            finishWarmupChecker()
            return
        }
        runCatching {
            checker.checkRecognitionSupport(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
                context.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        val installed = support.installedOnDeviceLanguages.map { it.lowercase(Locale.US) }
                        googleOnDeviceIdReady = installed.any { it.startsWith("id") }
                        googleOnDeviceEnReady = installed.any { it.startsWith("en") }
                        finishWarmupChecker()
                    }

                    override fun onError(error: Int) {
                        finishWarmupChecker()
                    }
                }
            )
        }.onFailure {
            finishWarmupChecker()
        }
    }

    private fun finishWarmupChecker() {
        runCatching { warmupRecognizer?.destroy() }
        warmupRecognizer = null
    }

    private fun isGoogleOnDeviceReady(): Boolean = googleOnDeviceIdReady

    private fun startRecognitionInternal(language: AppLanguage, forceOffline: Boolean) {
        sherpaOfflineStt.cancel()
        val useOnDevice = forceOffline && isOnDeviceAvailable()
        currentSessionOffline = forceOffline

        if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            startSherpaOfflineStt(language)
            return
        }

        val tierName = if (useOnDevice) "GOOGLE_OFFLINE" else "GOOGLE_ONLINE"
        VoiceDebugLog.log(context, "RioSenseVoice", "start STT tier=$tierName uiLang=$language")
        ensureRecognizer(preferOnDevice = useOnDevice)

        // Always keep id-ID primary with en-US bilingual switching regardless of UI language
        val allowedBilingual = arrayListOf("id-ID", "en-US")

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-US", "id-ID"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    allowedBilingual
                )
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE
                )
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    allowedBilingual
                )
            }

            if (forceOffline && !useOnDevice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        _uiState.update {
            it.copy(
                isListening = true,
                partialTranscript = "",
                audioLevel = 0f,
                feedbackCard = null
            )
        }

        requestListenAudioFocus()
        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure {
            abandonListenAudioFocus()
            if (!hasFallenBackToSherpaThisTurn) {
                hasFallenBackToSherpaThisTurn = true
                startSherpaOfflineStt(language)
            } else {
                _uiState.update { state -> state.copy(isListening = false) }
            }
        }
    }

    private fun startSherpaOfflineStt(language: AppLanguage) {
        releaseRecognizer()
        currentSessionOffline = true
        val isId = language == AppLanguage.ID
        VoiceDebugLog.log(context, "RioSenseVoice", "start STT tier=SHERPA_ZIPFORMER_ID uiLang=$language")

        requestListenAudioFocus()
        _uiState.update {
            it.copy(
                isListening = true,
                partialTranscript = "",
                audioLevel = 0f,
                feedbackCard = null
            )
        }

        sherpaOfflineStt.startCapture(
            language = language,
            onLoading = {
                _uiState.update {
                    it.copy(
                        isListening = true,
                        partialTranscript = if (isId) "Menyiapkan suara offline..." else "Preparing offline voice..."
                    )
                }
            },
            onListening = {
                _uiState.update { it.copy(isListening = true, partialTranscript = "") }
            },
            onPartialResult = { partial ->
                _uiState.update { it.copy(isListening = true, partialTranscript = partial) }
            },
            onAudioLevel = { level ->
                _uiState.update { it.copy(audioLevel = level) }
            },
            onProcessing = {
                abandonListenAudioFocus()
                _uiState.update {
                    it.copy(
                        isListening = false,
                        audioLevel = 0f,
                        partialTranscript = if (isId) "Memproses..." else "Processing..."
                    )
                }
            },
            onResult = { transcript ->
                abandonListenAudioFocus()
                _uiState.update {
                    it.copy(isListening = false, partialTranscript = transcript, audioLevel = 0f)
                }
                onTranscriptReady(transcript, true)
            },
            onNoSpeech = {
                abandonListenAudioFocus()
                showFeedback(
                    VoiceFeedbackCard(
                        title = if (isId) "Perintah Suara" else "Voice Command",
                        subtitle = if (isId) {
                            "Suara tidak terdeteksi. Ketuk Mic untuk mencoba lagi."
                        } else {
                            "No speech detected. Tap Mic to try again."
                        },
                        isError = true
                    ),
                    autoDismissMs = 2800L
                )
            },
            onError = { msg ->
                abandonListenAudioFocus()
                showFeedback(
                    VoiceFeedbackCard(
                        title = if (isId) "Perintah Suara" else "Voice Command",
                        subtitle = msg,
                        isError = true
                    ),
                    autoDismissMs = 3600L
                )
            }
        )
    }

    /**
     * Shows the listening UI while [WakeWordService] captures a one-shot "Halo Rio <command>" itself.
     * Main thread only (state is read back synchronously by the wake event handler).
     */
    fun showExternalListening() {
        cancelDismissTimer()
        // Duck the music for the rest of the spoken command, like regular listening does
        requestListenAudioFocus()
        _uiState.update { it.copy(isListening = true, partialTranscript = "", audioLevel = 0f, feedbackCard = null) }
    }

    /** Clears [showExternalListening] without a result. Main thread only. */
    fun cancelExternalListening() {
        abandonListenAudioFocus()
        _uiState.update { it.copy(isListening = false, partialTranscript = "", audioLevel = 0f) }
    }

    /** Runs a command transcribed outside this controller (one-shot wake word) through the normal pipeline. */
    fun submitExternalTranscript(transcript: String) {
        cancelDismissTimer()
        abandonListenAudioFocus()
        _uiState.update { it.copy(isListening = false, partialTranscript = transcript, audioLevel = 0f) }
        onTranscriptReady(transcript, true)
    }

    fun stopListening() {
        mainHandler.post {
            abandonListenAudioFocus()
            if (sherpaOfflineStt.isActive) {
                sherpaOfflineStt.stopAndDecode()
                return@post
            }
            runCatching { speechRecognizer?.stopListening() }
            _uiState.update { it.copy(isListening = false) }
        }
    }

    fun showFeedback(card: VoiceFeedbackCard, autoDismissMs: Long = 5200L) {
        mainHandler.post {
            cancelDismissTimer()
            _uiState.update {
                it.copy(
                    isListening = false,
                    partialTranscript = "",
                    audioLevel = 0f,
                    feedbackCard = card
                )
            }
            if (autoDismissMs > 0L) {
                mainHandler.postDelayed(dismissRunnable, autoDismissMs)
            }
        }
    }

    fun dismissFeedback() {
        mainHandler.post {
            cancelDismissTimer()
            _uiState.update { it.copy(feedbackCard = null) }
        }
    }

    fun scheduleDismissFeedback(delayMs: Long = 1_200L) {
        mainHandler.post {
            if (_uiState.value.feedbackCard == null) return@post
            cancelDismissTimer()
            if (delayMs <= 0L) {
                _uiState.update { it.copy(feedbackCard = null) }
            } else {
                mainHandler.postDelayed(dismissRunnable, delayMs)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            cancelDismissTimer()
            abandonListenAudioFocus()
            finishWarmupChecker()
            releaseRecognizer()
            sherpaOfflineStt.destroy()
        }
    }

    private fun requestListenAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (listenFocusRequest == null) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .build()
                    listenFocusRequest = req
                    am.requestAudioFocus(req)
                }
            } else if (!hasLegacyListenFocus) {
                @Suppress("DEPRECATION")
                val res = am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                hasLegacyListenFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }
    }

    private fun abandonListenAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                listenFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                listenFocusRequest = null
            } else if (hasLegacyListenFocus) {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
                hasLegacyListenFocus = false
            }
        }
    }

    private fun isNetworkOnline(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    private fun cancelDismissTimer() {
        mainHandler.removeCallbacks(dismissRunnable)
    }

    private fun releaseRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun ensureRecognizer(preferOnDevice: Boolean) {
        if (speechRecognizer != null && recognizerIsOnDevice == preferOnDevice) return
        releaseRecognizer()

        val created = if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        }
        recognizerIsOnDevice = preferOnDevice

        speechRecognizer = created.apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _uiState.update { it.copy(isListening = true) }
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 1.2f) / 9.2f).coerceIn(0f, 1f)
                    _uiState.update { it.copy(audioLevel = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    abandonListenAudioFocus()
                    _uiState.update { it.copy(isListening = false, audioLevel = 0f) }
                }

                override fun onError(error: Int) {
                    abandonListenAudioFocus()
                    val isId = activeLanguage == AppLanguage.ID
                    VoiceDebugLog.log(
                        context,
                        "RioSenseVoice",
                        "Google Speech onError code=$error offline=$currentSessionOffline"
                    )

                    if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        _uiState.update { it.copy(isListening = false, partialTranscript = "") }
                        showFeedback(
                            VoiceFeedbackCard(
                                title = if (isId) "Perintah Suara" else "Voice Command",
                                subtitle = if (isId) {
                                    "Suara tidak terdeteksi. Ketuk Mic untuk mencoba lagi."
                                } else {
                                    "No speech detected. Tap Mic to try again."
                                },
                                isError = true
                            ),
                            autoDismissMs = 2800L
                        )
                        return
                    }

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        _uiState.update { it.copy(isListening = false, partialTranscript = "") }
                        showFeedback(
                            VoiceFeedbackCard(
                                title = if (isId) "Izin Mikrofon Diperlukan" else "Microphone Permission Required",
                                subtitle = if (isId) {
                                    "Aktifkan izin mikrofon untuk menggunakan perintah suara."
                                } else {
                                    "Enable microphone permission to use voice commands."
                                },
                                isError = true
                            ),
                            autoDismissMs = 3600L
                        )
                        return
                    }

                    val isNetworkDrop = error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_SERVER
                    if (isNetworkDrop &&
                        !currentSessionOffline &&
                        !hasRetriedOfflineThisTurn &&
                        isOnDeviceAvailable() &&
                        isGoogleOnDeviceReady()
                    ) {
                        hasRetriedOfflineThisTurn = true
                        startRecognitionInternal(language = activeLanguage, forceOffline = true)
                        return
                    }

                    if (!hasFallenBackToSherpaThisTurn) {
                        hasFallenBackToSherpaThisTurn = true
                        startSherpaOfflineStt(activeLanguage)
                        return
                    }

                    _uiState.update { it.copy(isListening = false, partialTranscript = "") }
                    showFeedback(
                        VoiceFeedbackCard(
                            title = if (isId) "Perintah Suara" else "Voice Command",
                            subtitle = if (isId) {
                                "Gagal memulai pengenalan suara (kode $error). Coba lagi."
                            } else {
                                "Speech recognition error (code $error). Please try again."
                            },
                            isError = true
                        ),
                        autoDismissMs = 3600L
                    )
                }

                override fun onResults(results: Bundle?) {
                    abandonListenAudioFocus()
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    VoiceDebugLog.log(
                        context,
                        "RioSenseVoice",
                        "Google Speech onResults=\"$best\" offline=$currentSessionOffline"
                    )
                    _uiState.update { it.copy(isListening = false, partialTranscript = best) }
                    if (best.isNotEmpty()) {
                        onTranscriptReady(best, currentSessionOffline)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _uiState.update { it.copy(partialTranscript = partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }
}
