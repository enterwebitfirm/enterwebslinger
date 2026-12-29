package `in`.enterweb.slinger.feature.aiops.engine

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceRackModeController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val diagnosticTools: DiagnosticToolRegistry,
    private val writeGateInterceptor: WriteGatePolicyInterceptor
) : TextToSpeech.OnInitListener, RecognitionListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _lastTranscript = MutableStateFlow<String?>(null)
    val lastTranscript: StateFlow<String?> = _lastTranscript.asStateFlow()

    private val _lastSpokenResponse = MutableStateFlow<String?>(null)
    val lastSpokenResponse: StateFlow<String?> = _lastSpokenResponse.asStateFlow()

    private val _isBluetoothConnected = MutableStateFlow(false)
    val isBluetoothConnected: StateFlow<Boolean> = _isBluetoothConnected.asStateFlow()

    private val _writeGateSuspended = MutableStateFlow(false)
    val writeGateSuspended: StateFlow<Boolean> = _writeGateSuspended.asStateFlow()

    private val _audioRmsDb = MutableStateFlow(0f)
    val audioRmsDb: StateFlow<Float> = _audioRmsDb.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main)

    init {
        tts = TextToSpeech(context, this)
        checkBluetoothAudio()
        initSpeechRecognizer()
    }

    private fun initSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            scope.launch(Dispatchers.Main) {
                try {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                        setRecognitionListener(this@VoiceRackModeController)
                    }
                } catch (_: Exception) {
                    speechRecognizer = null
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
        }
    }

    fun checkBluetoothAudio(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: emptyArray()
            devices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager?.isBluetoothScoOn == true || audioManager?.isBluetoothA2dpOn == true
        }
        _isBluetoothConnected.value = isBt
        return isBt
    }

    fun toggleListening() {
        if (_isListening.value) {
            stopListening()
        } else {
            startListening()
        }
    }

    fun startListening() {
        val hasMicPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            _isListening.value = false
            _lastSpokenResponse.value = "Microphone permission required for Voice Rack Mode."
            return
        }

        _isListening.value = true
        checkBluetoothAudio()

        scope.launch(Dispatchers.Main) {
            try {
                if (speechRecognizer == null) {
                    initSpeechRecognizer()
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Exception) {
                _isListening.value = false
            }
        }
    }

    fun stopListening() {
        _isListening.value = false
        _audioRmsDb.value = 0f
        scope.launch(Dispatchers.Main) {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {}
        }
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted) {
            stopSpeaking()
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {}
    }

    fun processSpokenText(spokenText: String) {
        val trimmed = spokenText.trim()
        if (trimmed.isEmpty()) return

        _lastTranscript.value = trimmed

        scope.launch(Dispatchers.IO) {
            // 1. Guardrail Check: State-Mutating Intent Detection
            if (writeGateInterceptor.isStateMutating(trimmed)) {
                _writeGateSuspended.value = true
                val voiceNotice = "Write action detected: $trimmed. Automated write halted. Biometric authentication required on device."
                speakOut(voiceNotice)
                _lastSpokenResponse.value = voiceNotice

                // Trigger suspension barrier
                writeGateInterceptor.evaluateAndEnforce(
                    intentText = trimmed,
                    targetSystem = "Voice Rack Controller",
                    proposedDiff = "Spoken write action: '$trimmed'",
                    rollbackProposal = "Revert state within 300s if unconfirmed."
                )
                return@launch
            }

            _writeGateSuspended.value = false

            // 2. Read-Only Diagnostic Command Routing
            val lower = trimmed.lowercase()
            val speechResponse = when {
                lower.startsWith("ping") -> {
                    val target = lower.removePrefix("ping").trim().ifBlank { "8.8.8.8" }
                    val res = diagnosticTools.executeTool("ping", target)
                    if (res.output.contains("Host is UP")) {
                        "Ping to $target succeeded. Host is up."
                    } else {
                        "Ping to $target failed. Host is unreachable."
                    }
                }

                lower.contains("dns") || lower.startsWith("resolve") -> {
                    val domain = lower.substringAfter("dns").substringAfter("resolve").trim().ifBlank { "google.com" }
                    val res = diagnosticTools.executeTool("dns", domain)
                    if (res.isSuccess && !res.output.contains("FAILED")) {
                        "DNS resolution for $domain completed successfully."
                    } else {
                        "DNS lookup for $domain failed."
                    }
                }

                lower.contains("subnet") || lower.contains("scan lan") || lower.contains("sweep") -> {
                    val res = diagnosticTools.executeTool("lan_scan", "10.0.10.1")
                    if (res.isSuccess) "LAN host inventory lookup completed." else "LAN lookup failed: ${res.output.take(80)}"
                }

                lower.contains("interface") || lower.contains("adapter") -> {
                    val res = diagnosticTools.executeTool("interfaces", "")
                    if (res.isSuccess) "Network interface audit complete." else "Interface audit failed."
                }

                lower.contains("tls") || lower.contains("certificate") -> {
                    val res = diagnosticTools.executeTool("tls", "1.1.1.1")
                    if (res.output.contains("SUCCESS")) "TLS handshake succeeded." else "TLS handshake failed."
                }

                lower.contains("health") || lower.contains("status") -> {
                    val res = diagnosticTools.executeTool("ping", "1.1.1.1")
                    if (res.output.contains("Host is UP")) "Network probe succeeded. External target reachable." else "Network probe failed. Target unreachable."
                }

                else -> {
                    val res = diagnosticTools.executeTool("ping", "1.1.1.1")
                    if (res.output.contains("Host is UP")) "Executed connectivity check for '$trimmed'. Target reachable." else "Executed connectivity check for '$trimmed'. Target unreachable."
                }
            }

            _lastSpokenResponse.value = speechResponse
            speakOut(speechResponse)
        }
    }

    private fun speakOut(text: String) {
        if (_isMuted.value) return
        if (isTtsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "SLINGER_TTS_${System.currentTimeMillis()}")
        }
    }

    // --- SpeechRecognizer RecognitionListener callbacks ---
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {
        _audioRmsDb.value = rmsdB.coerceAtLeast(0f)
    }
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {
        _audioRmsDb.value = 0f
    }
    override fun onError(error: Int) {
        _audioRmsDb.value = 0f
        // Stop retrying on fatal permission/audio/client errors to avoid infinite spin loops
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
            error == SpeechRecognizer.ERROR_AUDIO ||
            error == SpeechRecognizer.ERROR_CLIENT
        ) {
            _isListening.value = false
            _lastSpokenResponse.value = "Voice listening stopped (SpeechRecognizer error $error)."
            return
        }
        if (_isListening.value) {
            scope.launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(500)
                if (_isListening.value) {
                    startListening()
                }
            }
        }
    }
    override fun onResults(results: Bundle?) {
        _audioRmsDb.value = 0f
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()
        if (!text.isNullOrBlank()) {
            processSpokenText(text)
        }
        // Continuous hands-free loop
        if (_isListening.value) {
            scope.launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(300)
                if (_isListening.value) {
                    startListening()
                }
            }
        }
    }
    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()
        if (!text.isNullOrBlank()) {
            _lastTranscript.value = text
        }
    }
    override fun onEvent(eventType: Int, params: Bundle?) {}

    fun shutdown() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null

        tts?.stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
    }
}
