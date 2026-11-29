package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SimRecordingStartResult(
    val started: Boolean,
    val activeSourceLabel: String = "",
    val compactSourceLabel: String = "",
    val isDirectVoiceLine: Boolean = false
)

data class SimRecordingStopResult(
    val file: File?,
    val hadAudibleAudio: Boolean,
    val finalSourceLabel: String,
    val durationSeconds: Int,
    val wasSilencedByOs: Boolean = false
)

/**
 * OEM-aware direct SIM call recorder capturing 16 kHz mono 16-bit PCM WAV audio via [AudioRecord]
 * with universal OS-silence detection (`AudioRecordingConfiguration.isClientSilenced` + live PCM
 * energy probing across EVERY audio source) and automatic runtime fallback to [MediaRecorder] AAC.
 *
 * Key behaviors:
 * 1. Attributes [AudioRecord] and [MediaRecorder] to the active `FOREGROUND_SERVICE_TYPE_MICROPHONE`
 *    service [Context] on Android 12+ so ColorOS / Android AudioFlinger does not silence capture.
 * 2. Monitors [AudioManager.AudioRecordingCallback] (API 29+) and 1.5-second PCM peak energy on
 *    every candidate audio source. If the OS silences any source (not only `VOICE_CALL`), hot-swaps
 *    to the next candidate and truncates silent WAV lead-in so no dead air is saved.
 * 3. If every [AudioRecord] source is silenced at runtime, automatically transitions inside the
 *    active call session to [MediaRecorder] AAC with live `maxAmplitude` level polling.
 * 4. Emits ~10 Hz voice-level telemetry (`0f..1f`, active source label, OS silence state).
 */
class SimCallRecorder(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val recordingFlag = AtomicBoolean(false)
    private val mediaRecorderLock = Any()

    private val watchedAudioSessionId = AtomicInteger(AudioManager.AUDIO_SESSION_ID_GENERATE)
    private val currentSessionSilencedByOs = AtomicBoolean(false)
    private val everSilencedByOsFlag = AtomicBoolean(false)
    private val anyAudibleCapturedFlag = AtomicBoolean(false)

    @Volatile
    private var activeFile: File? = null

    @Volatile
    private var captureThread: Thread? = null

    @Volatile
    private var activeMediaRecorder: MediaRecorder? = null

    @Volatile
    private var lastPcmBytesWritten: Long = 0L

    @Volatile
    private var activeSampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ

    @Volatile
    private var activeCallback: AudioManager.AudioRecordingCallback? = null

    @Volatile
    var activeSourceLabel: String = ""
        private set

    @Volatile
    var compactSourceLabel: String = ""
        private set

    val isRecording: Boolean
        get() = recordingFlag.get()

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private data class CaptureCandidate(
        val context: Context,
        val source: Int
    )

    fun start(
        captureContext: Context = appContext,
        secondaryCaptureContext: Context? = null,
        hasAccessibilityHelper: Boolean = CallRecordingAccessibilityService.isServiceConnected(),
        remoteNumber: String,
        preferredSource: SimRecordAudioSource = SimRecordAudioSource.AUTO,
        onFallbackFromDirectLine: ((activeSourceLabel: String) -> Unit)? = null,
        onCaptureTelemetry: ((level: Float, compactSourceLabel: String, isSilencedByOs: Boolean) -> Unit)? = null
    ): SimRecordingStartResult {
        if (recordingFlag.get()) {
            return SimRecordingStartResult(
                started = true,
                activeSourceLabel = activeSourceLabel,
                compactSourceLabel = compactSourceLabel,
                isDirectVoiceLine = false
            )
        }
        if (!hasAudioPermission()) {
            Log.w(TAG, "Cannot start SIM call recording: RECORD_AUDIO not granted")
            return SimRecordingStartResult(started = false)
        }

        val romFamily = OemRecordingHelper.detectRomFamily()
        val hasPrivilegedGrant = OemRecordingHelper.hasPrivilegedVoiceCallGrant(appContext)
        val orderedSources = OemRecordingHelper.preferredAudioSources(
            romFamily = romFamily,
            selectedSource = preferredSource,
            hasPrivilegedVoiceCallGrant = hasPrivilegedGrant,
            hasAccessibilityHelper = hasAccessibilityHelper
        )
        val candidates = buildCaptureCandidates(
            primaryContext = captureContext,
            secondaryContext = secondaryCaptureContext,
            orderedSources = orderedSources
        )
        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val safeNum = remoteNumber.filter { it.isDigit() }.takeLast(11).ifBlank { "sim" }
        val stamp = System.currentTimeMillis()

        anyAudibleCapturedFlag.set(false)
        currentSessionSilencedByOs.set(false)
        everSilencedByOsFlag.set(false)
        watchedAudioSessionId.set(AudioManager.AUDIO_SESSION_ID_GENERATE)
        lastPcmBytesWritten = 0L
        activeSampleRateHz = DEFAULT_SAMPLE_RATE_HZ

        registerRecordingSilenceCallback()

        val mediaRecorderFallbackSources = buildMediaRecorderFallbackOrder(
            preferredSource = preferredSource,
            hasAccessibilityHelper = hasAccessibilityHelper
        )
        val mediaRecorderCandidates = buildCaptureCandidates(
            primaryContext = captureContext,
            secondaryContext = secondaryCaptureContext,
            orderedSources = mediaRecorderFallbackSources
        )

        // 1. Try native AudioRecord PCM -> WAV engine first (telephony 16 kHz / 8 kHz + dynamic gain)
        val wavFile = File(recDir, "clros_sim_${safeNum}_$stamp.wav")
        val initialOpen = openFirstWorkingAudioRecord(candidates)
        if (initialOpen != null) {
            val (firstRecord, firstCandidate, firstIdx) = initialOpen
            val firstSource = firstCandidate.source
            val isDirect = OemRecordingHelper.isDirectLineSource(firstSource)
            activeSourceLabel = OemRecordingHelper.audioSourceLabel(firstSource)
            compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(firstSource)
            activeFile = wavFile
            watchedAudioSessionId.set(firstRecord.audioSessionId)
            refreshSilencedStateForSession(firstRecord.audioSessionId)
            recordingFlag.set(true)

            val remainingCandidates = candidates.drop(firstIdx + 1)
            val awbFallbackFile = File(recDir, "clros_sim_${safeNum}_${stamp}_fb.awb")

            val thread = Thread(
                {
                    runPcmCaptureLoop(
                        initialRecord = firstRecord,
                        initialSource = firstSource,
                        fallbackCandidates = remainingCandidates,
                        outputFile = wavFile,
                        awbFallbackFile = awbFallbackFile,
                        mediaRecorderCandidates = mediaRecorderCandidates,
                        onFallbackFromDirectLine = onFallbackFromDirectLine,
                        onCaptureTelemetry = onCaptureTelemetry
                    )
                },
                "CLrosSimRecorder"
            ).apply {
                isDaemon = true
                start()
            }
            captureThread = thread
            return SimRecordingStartResult(
                started = true,
                activeSourceLabel = activeSourceLabel,
                compactSourceLabel = compactSourceLabel,
                isDirectVoiceLine = isDirect
            )
        }

        // 2. Direct fallback to MediaRecorder AMR-WB (.awb) if AudioRecord cannot open any source
        val awbFile = File(recDir, "clros_sim_${safeNum}_$stamp.awb")
        val openedMr = openFirstWorkingMediaRecorder(mediaRecorderCandidates, awbFile)
        if (openedMr != null) {
            val (recorder, candidate, mrIdx) = openedMr
            val source = candidate.source
            synchronized(mediaRecorderLock) {
                activeMediaRecorder = recorder
            }
            activeFile = awbFile
            activeSourceLabel = OemRecordingHelper.audioSourceLabel(source)
            compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(source)
            recordingFlag.set(true)

            val isDirect = OemRecordingHelper.isDirectLineSource(source)
            if (!isDirect) {
                onFallbackFromDirectLine?.invoke(activeSourceLabel)
            }

            val remainingMrCandidates = mediaRecorderCandidates.drop(mrIdx + 1)
            val thread = Thread(
                {
                    runMediaRecorderMonitorLoop(
                        initialSource = source,
                        remainingCandidates = remainingMrCandidates,
                        outputFile = awbFile,
                        onCaptureTelemetry = onCaptureTelemetry
                    )
                },
                "CLrosSimMediaRec"
            ).apply {
                isDaemon = true
                start()
            }
            captureThread = thread
            return SimRecordingStartResult(
                started = true,
                activeSourceLabel = activeSourceLabel,
                compactSourceLabel = compactSourceLabel,
                isDirectVoiceLine = isDirect
            )
        }

        unregisterRecordingSilenceCallback()
        runCatching { if (awbFile.exists()) awbFile.delete() }
        return SimRecordingStartResult(started = false)
    }

    private fun buildCaptureCandidates(
        primaryContext: Context,
        secondaryContext: Context?,
        orderedSources: List<Int>
    ): List<CaptureCandidate> {
        val list = mutableListOf<CaptureCandidate>()
        orderedSources.forEach { src ->
            list.add(CaptureCandidate(primaryContext, src))
        }
        if (secondaryContext != null && secondaryContext !== primaryContext) {
            // Dual-context fallback for Android 14-17 OEMs where FGS microphone attribution may
            // behave differently from AccessibilityService attribution.
            orderedSources.take(2).forEach { src ->
                list.add(CaptureCandidate(secondaryContext, src))
            }
        }
        return list
    }

    fun stop(): SimRecordingStopResult {
        if (!recordingFlag.compareAndSet(true, false)) {
            return SimRecordingStopResult(
                file = null,
                hadAudibleAudio = false,
                finalSourceLabel = activeSourceLabel,
                durationSeconds = 0
            )
        }

        val thread = captureThread
        captureThread = null

        if (thread != null) {
            runCatching { thread.join(2000L) }
        }

        stopAndReleaseActiveMediaRecorder()
        unregisterRecordingSilenceCallback()

        val file = activeFile
        activeFile = null
        val hadAudible = anyAudibleCapturedFlag.get()
        val wasSilenced = everSilencedByOsFlag.get() || !hadAudible
        val finalLabel = activeSourceLabel

        val minValid = when (file?.extension?.lowercase()) {
            "wav" -> MIN_VALID_WAV_BYTES
            "awb" -> AmrWbAudioEncoder.MIN_VALID_AWB_BYTES
            else -> MIN_VALID_M4A_BYTES
        }
        // Discard silent ghost files cleanly instead of persisting empty/OS-silenced audio
        val rawValidFile = if (hadAudible && file != null && file.exists() && file.length() > minValid) {
            file
        } else {
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
            null
        }

        // Convert uncompressed PCM WAV to compact RFC 4867 .awb (AMR-WB 16 kHz, 23.85 kbps)
        val finalFile = if (rawValidFile != null && rawValidFile.extension.equals("wav", ignoreCase = true)) {
            val awbOut = File(rawValidFile.parentFile, "${rawValidFile.nameWithoutExtension}.awb")
            val encoded = AmrWbAudioEncoder.encodeWavToAwb(rawValidFile, awbOut)
            if (encoded) {
                runCatching { rawValidFile.delete() }
                awbOut
            } else {
                rawValidFile
            }
        } else {
            rawValidFile
        }

        val durationSec = when {
            finalFile == null -> 0
            else -> {
                val fromMetadata = OemRecordingHelper.extractAudioDurationSecondsOrZero(finalFile)
                if (fromMetadata > 0) {
                    fromMetadata
                } else if (lastPcmBytesWritten > 0L) {
                    val byteRate = activeSampleRateHz * CHANNELS * BITS_PER_SAMPLE / 8
                    ((lastPcmBytesWritten + (byteRate / 2)) / byteRate).toInt().coerceAtLeast(1)
                } else {
                    0
                }
            }
        }

        return SimRecordingStopResult(
            file = finalFile,
            hadAudibleAudio = hadAudible,
            finalSourceLabel = finalLabel,
            durationSeconds = durationSec,
            wasSilencedByOs = wasSilenced
        )
    }

    private fun registerRecordingSilenceCallback() {
        val am = audioManager ?: return
        unregisterRecordingSilenceCallback()
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                val targetSession = watchedAudioSessionId.get()
                if (targetSession == AudioManager.AUDIO_SESSION_ID_GENERATE) return
                val match = configs.firstOrNull { it.clientAudioSessionId == targetSession }
                if (match != null) {
                    currentSessionSilencedByOs.set(match.isClientSilenced)
                    if (match.isClientSilenced) everSilencedByOsFlag.set(true)
                }
            }
        }
        activeCallback = cb
        runCatching {
            am.registerAudioRecordingCallback(cb, mainHandler)
        }
    }

    private fun unregisterRecordingSilenceCallback() {
        val cb = activeCallback ?: return
        activeCallback = null
        runCatching {
            audioManager?.unregisterAudioRecordingCallback(cb)
        }
    }

    private fun refreshSilencedStateForSession(sessionId: Int) {
        val am = audioManager ?: return
        runCatching {
            val match = am.activeRecordingConfigurations.firstOrNull {
                it.clientAudioSessionId == sessionId
            }
            val silenced = match?.isClientSilenced == true
            currentSessionSilencedByOs.set(silenced)
            if (silenced) everSilencedByOsFlag.set(true)
        }
    }

    private fun isMediaRecorderConfigSilenced(activeSource: Int): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            val configs = am.activeRecordingConfigurations
            if (configs.isEmpty()) return@runCatching false
            val bySource = configs.filter { it.clientAudioSource == activeSource }
            val silenced = if (bySource.isNotEmpty()) {
                bySource.all { it.isClientSilenced }
            } else {
                configs.all { it.isClientSilenced }
            }
            if (silenced) everSilencedByOsFlag.set(true)
            silenced
        }.getOrDefault(false)
    }

    private fun buildMediaRecorderFallbackOrder(
        preferredSource: SimRecordAudioSource,
        hasAccessibilityHelper: Boolean
    ): List<Int> {
        val base = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.DEFAULT
        )
        val pinned = when (preferredSource) {
            SimRecordAudioSource.AUTO -> null
            SimRecordAudioSource.VOICE_CALL -> MediaRecorder.AudioSource.VOICE_CALL
            SimRecordAudioSource.VOICE_RECOGNITION -> MediaRecorder.AudioSource.VOICE_RECOGNITION
            SimRecordAudioSource.VOICE_COMMUNICATION -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
            SimRecordAudioSource.MIC -> MediaRecorder.AudioSource.MIC
            SimRecordAudioSource.UNPROCESSED -> MediaRecorder.AudioSource.UNPROCESSED
        }
        return if (pinned != null) (listOf(pinned) + base).distinct() else base
    }

    /**
     * Explicitly disables system AcousticEchoCanceler and NoiseSuppressor attached to the active
     * recording session so remote earpiece/speaker voice is not cancelled out as echo.
     */
    private fun disableEchoSuppressionEffects(audioSessionId: Int) {
        if (audioSessionId == AudioManager.AUDIO_SESSION_ID_GENERATE) return
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(audioSessionId)?.let { aec ->
                    aec.enabled = false
                    aec.release()
                }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(audioSessionId)?.let { ns ->
                    ns.enabled = false
                    ns.release()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openFirstWorkingAudioRecord(
        candidates: List<CaptureCandidate>
    ): Triple<AudioRecord, CaptureCandidate, Int>? {
        for ((index, candidate) in candidates.withIndex()) {
            for (sampleRate in CANDIDATE_SAMPLE_RATES) {
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufferSizeBytes = (minBuf * 2).coerceAtLeast(4096)

                val audioFormat = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build()

                val record = runCatching {
                    val builder = AudioRecord.Builder()
                        .setAudioSource(candidate.source)
                        .setAudioFormat(audioFormat)
                        .setBufferSizeInBytes(bufferSizeBytes)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        builder.setPrivacySensitive(false)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        builder.setContext(candidate.context)
                    }
                    builder.build()
                }.getOrNull() ?: continue

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    runCatching { record.release() }
                    continue
                }

                val started = runCatching {
                    record.startRecording()
                    record.recordingState == AudioRecord.RECORDSTATE_RECORDING
                }.getOrDefault(false)

                if (started) {
                    if (!OemRecordingHelper.isDirectLineSource(candidate.source)) {
                        disableEchoSuppressionEffects(record.audioSessionId)
                    }
                    activeSampleRateHz = sampleRate
                    return Triple(record, candidate, index)
                }
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }
        return null
    }

    private fun openFirstWorkingMediaRecorder(
        candidates: List<CaptureCandidate>,
        outputFile: File
    ): Triple<MediaRecorder, CaptureCandidate, Int>? {
        for ((index, candidate) in candidates.withIndex()) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            val recorder = createMediaRecorderInstance(candidate.context)
            val started = runCatching {
                recorder.setAudioSource(candidate.source)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    recorder.setPrivacySensitive(false)
                }
                recorder.setOutputFormat(MediaRecorder.OutputFormat.AMR_WB)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_WB)
                // Wideband 16 kHz AMR-WB Mode 8 (23.85 kbps -> ~179 KB/min, ~1.34 MB per 7m30s)
                recorder.setAudioSamplingRate(AmrWbAudioEncoder.AMR_WB_SAMPLE_RATE_HZ)
                recorder.setAudioEncodingBitRate(AmrWbAudioEncoder.AMR_WB_BITRATE_BPS)
                recorder.setOutputFile(outputFile.absolutePath)
                recorder.prepare()
                recorder.start()
                // Prime MediaRecorder's peak meter (first getMaxAmplitude() always returns 0)
                runCatching { recorder.maxAmplitude }
                true
            }.onFailure { err ->
                Log.w(TAG, "MediaRecorder AMR-WB failed with source ${candidate.source}", err)
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }.getOrDefault(false)

            if (started) {
                return Triple(recorder, candidate, index)
            }
        }
        return null
    }

    private fun stopAndReleaseActiveMediaRecorder() {
        val mediaRec = synchronized(mediaRecorderLock) {
            val mr = activeMediaRecorder
            activeMediaRecorder = null
            mr
        } ?: return

        runCatching { mediaRec.stop() }.onFailure { err ->
            Log.w(TAG, "MediaRecorder stop warning", err)
        }
        runCatching { mediaRec.reset() }
        runCatching { mediaRec.release() }
    }

    private fun runPcmCaptureLoop(
        initialRecord: AudioRecord,
        initialSource: Int,
        fallbackCandidates: List<CaptureCandidate>,
        outputFile: File,
        awbFallbackFile: File,
        mediaRecorderCandidates: List<CaptureCandidate>,
        onFallbackFromDirectLine: ((activeSourceLabel: String) -> Unit)?,
        onCaptureTelemetry: ((level: Float, compactSourceLabel: String, isSilencedByOs: Boolean) -> Unit)?
    ) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        var currentRecord: AudioRecord = initialRecord
        var currentSource = initialSource
        val remainingFallbacks = ArrayDeque(fallbackCandidates)
        var totalPcmBytesWritten = 0L
        var fallbackNotified = false
        var switchToMediaRecorder = false

        if (!OemRecordingHelper.isDirectLineSource(currentSource)) {
            fallbackNotified = true
            onFallbackFromDirectLine?.invoke(OemRecordingHelper.audioSourceLabel(currentSource))
        }

        val pcmShorts = ShortArray(READ_FRAME_SHORTS)
        val byteScratch = ByteArray(READ_FRAME_SHORTS * 2)

        var checkSamplesAccumulated = 0
        var checkMaxPeak = 0
        var sourceAudibleConfirmed = false
        var osSilencedSinceMs = 0L
        var lastTelemetryEmitMs = 0L
        var smoothedLevel = 0f
        var dynamicGain = SOFT_VOICE_GAIN_MIN

        onCaptureTelemetry?.invoke(
            0f,
            compactSourceLabel,
            currentSessionSilencedByOs.get()
        )

        try {
            FileOutputStream(outputFile).use { fos ->
                // Write placeholder 44-byte WAV header; patched cleanly on finish
                fos.write(ByteArray(WAV_HEADER_SIZE))

                while (recordingFlag.get()) {
                    val readCount = runCatching {
                        currentRecord.read(pcmShorts, 0, pcmShorts.size)
                    }.getOrDefault(-1)

                    if (readCount <= 0) {
                        val switched = trySwitchToNextFallback(
                            currentRecord = currentRecord,
                            remainingFallbacks = remainingFallbacks
                        )
                        if (switched != null) {
                            currentRecord = switched.first
                            currentSource = switched.second
                            activeSourceLabel = OemRecordingHelper.audioSourceLabel(currentSource)
                            compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(currentSource)
                            watchedAudioSessionId.set(currentRecord.audioSessionId)
                            refreshSilencedStateForSession(currentRecord.audioSessionId)
                            checkSamplesAccumulated = 0
                            checkMaxPeak = 0
                            sourceAudibleConfirmed = false
                            osSilencedSinceMs = 0L
                            if (!anyAudibleCapturedFlag.get()) {
                                resetSilentWavBuffer(fos)
                                totalPcmBytesWritten = 0L
                            }
                            if (!fallbackNotified && !OemRecordingHelper.isDirectLineSource(currentSource)) {
                                fallbackNotified = true
                                onFallbackFromDirectLine?.invoke(activeSourceLabel)
                            }
                            continue
                        } else {
                            if (!anyAudibleCapturedFlag.get()) {
                                switchToMediaRecorder = true
                            }
                            break
                        }
                    }

                    var framePeak = 0
                    for (i in 0 until readCount) {
                        val absVal = abs(pcmShorts[i].toInt())
                        if (absVal > framePeak) framePeak = absVal
                    }

                    val applySoftGain = !OemRecordingHelper.isDirectLineSource(currentSource)
                    if (applySoftGain) {
                        // Two-band dynamic auto-gain with noise-floor gating:
                        // - Below noise floor: gently settle toward low idle gain so background hiss is not pumped.
                        // - Quiet remote earpiece/speaker voice: lift smoothly up to 8.5x for clear intelligibility.
                        // - Loud near-end speech: fast attack back to 1.4x + soft-knee limiting to prevent clipping.
                        val targetGain = when {
                            framePeak <= NOISE_FLOOR_PEAK_THRESHOLD -> SOFT_VOICE_GAIN_MIN
                            framePeak > 11000 -> SOFT_VOICE_GAIN_MIN
                            else -> (18000f / framePeak.toFloat()).coerceIn(SOFT_VOICE_GAIN_MIN, SOFT_VOICE_GAIN_MAX)
                        }
                        dynamicGain = if (targetGain < dynamicGain) {
                            dynamicGain * 0.40f + targetGain * 0.60f // fast attack on loud local speech
                        } else {
                            dynamicGain * 0.85f + targetGain * 0.15f // responsive release for quiet remote speech
                        }
                    }

                    var byteIndex = 0
                    for (i in 0 until readCount) {
                        val rawSample = pcmShorts[i].toInt()
                        val processed = if (applySoftGain) {
                            dynamicSoftLevelPcm16(rawSample, dynamicGain)
                        } else {
                            rawSample
                        }
                        byteScratch[byteIndex++] = (processed and 0xFF).toByte()
                        byteScratch[byteIndex++] = ((processed shr 8) and 0xFF).toByte()
                    }

                    fos.write(byteScratch, 0, byteIndex)
                    totalPcmBytesWritten += byteIndex
                    lastPcmBytesWritten = totalPcmBytesWritten

                    val isSilencedNow = currentSessionSilencedByOs.get()
                    val nowMs = System.currentTimeMillis()

                    if (framePeak > SILENCE_PEAK_THRESHOLD && !isSilencedNow) {
                        sourceAudibleConfirmed = true
                        anyAudibleCapturedFlag.set(true)
                        osSilencedSinceMs = 0L
                    } else if (isSilencedNow) {
                        if (osSilencedSinceMs == 0L) osSilencedSinceMs = nowMs
                    } else {
                        osSilencedSinceMs = 0L
                    }

                    // Smooth normalized audio level (0f..1f) for live 5-bar meter
                    val rawNorm = if (isSilencedNow) 0f else normalizePeakToLevel(framePeak)
                    smoothedLevel = if (rawNorm > smoothedLevel) {
                        rawNorm * 0.72f + smoothedLevel * 0.28f
                    } else {
                        rawNorm * 0.35f + smoothedLevel * 0.65f
                    }

                    val probeSamplesTarget = ((activeSampleRateHz.toLong() * SILENCE_PROBE_MS) / 1000L).toInt()
                    if (nowMs - lastTelemetryEmitMs >= TELEMETRY_INTERVAL_MS) {
                        lastTelemetryEmitMs = nowMs
                        val displaySilenced = isSilencedNow ||
                            (!sourceAudibleConfirmed && checkSamplesAccumulated >= probeSamplesTarget && checkMaxPeak <= SILENCE_PEAK_THRESHOLD)
                        onCaptureTelemetry?.invoke(
                            smoothedLevel,
                            compactSourceLabel,
                            displaySilenced
                        )
                    }

                    // Universal silence probe across EVERY candidate (source + attribution context)
                    if (!sourceAudibleConfirmed) {
                        checkSamplesAccumulated += readCount
                        if (framePeak > checkMaxPeak) checkMaxPeak = framePeak

                        val fastOsSilenceTrigger = isSilencedNow &&
                            osSilencedSinceMs > 0L &&
                            (nowMs - osSilencedSinceMs) >= OS_SILENCE_FAST_SWITCH_MS
                        val probeTimedOutSilent = checkSamplesAccumulated >= probeSamplesTarget &&
                            checkMaxPeak <= SILENCE_PEAK_THRESHOLD

                        if (fastOsSilenceTrigger || probeTimedOutSilent) {
                            if (remainingFallbacks.isNotEmpty()) {
                                Log.w(
                                    TAG,
                                    "AudioRecord source $currentSource silenced (osSilenced=$isSilencedNow, peak=$checkMaxPeak) — switching to next candidate"
                                )
                                val switched = trySwitchToNextFallback(
                                    currentRecord = currentRecord,
                                    remainingFallbacks = remainingFallbacks
                                )
                                if (switched != null) {
                                    currentRecord = switched.first
                                    currentSource = switched.second
                                    activeSourceLabel = OemRecordingHelper.audioSourceLabel(currentSource)
                                    compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(currentSource)
                                    watchedAudioSessionId.set(currentRecord.audioSessionId)
                                    refreshSilencedStateForSession(currentRecord.audioSessionId)
                                    checkSamplesAccumulated = 0
                                    checkMaxPeak = 0
                                    sourceAudibleConfirmed = false
                                    osSilencedSinceMs = 0L
                                    if (!anyAudibleCapturedFlag.get()) {
                                        resetSilentWavBuffer(fos)
                                        totalPcmBytesWritten = 0L
                                    }
                                    if (!fallbackNotified && !OemRecordingHelper.isDirectLineSource(currentSource)) {
                                        fallbackNotified = true
                                        onFallbackFromDirectLine?.invoke(activeSourceLabel)
                                    }
                                    onCaptureTelemetry?.invoke(0f, compactSourceLabel, isSilencedNow)
                                } else if (!anyAudibleCapturedFlag.get()) {
                                    switchToMediaRecorder = true
                                    break
                                }
                            } else if (!anyAudibleCapturedFlag.get()) {
                                Log.w(
                                    TAG,
                                    "All AudioRecord candidates delivered silence — falling back to MediaRecorder"
                                )
                                switchToMediaRecorder = true
                                break
                            }
                        }
                    }
                }
                fos.flush()
            }
        } catch (err: Exception) {
            Log.e(TAG, "SIM PCM capture error", err)
        } finally {
            runCatching { currentRecord.stop() }
            runCatching { currentRecord.release() }
            watchedAudioSessionId.set(AudioManager.AUDIO_SESSION_ID_GENERATE)
            if (switchToMediaRecorder) {
                runCatching { if (outputFile.exists()) outputFile.delete() }
                lastPcmBytesWritten = 0L
            } else if (totalPcmBytesWritten > 0L && outputFile.exists()) {
                runCatching { writeWavHeader(outputFile, totalPcmBytesWritten) }
            }
        }

        // Seamless runtime fallback into MediaRecorder AMR-WB (.awb) if every AudioRecord candidate was silenced
        if (switchToMediaRecorder && recordingFlag.get()) {
            val openedMr = openFirstWorkingMediaRecorder(
                candidates = mediaRecorderCandidates,
                outputFile = awbFallbackFile
            )
            if (openedMr != null) {
                val (recorder, candidate, mrIdx) = openedMr
                val source = candidate.source
                synchronized(mediaRecorderLock) {
                    activeMediaRecorder = recorder
                }
                activeFile = awbFallbackFile
                activeSourceLabel = "${OemRecordingHelper.audioSourceLabel(source)} (AWB)"
                compactSourceLabel = "${OemRecordingHelper.compactAudioSourceLabel(source)} AWB"
                onCaptureTelemetry?.invoke(0f, compactSourceLabel, false)
                runMediaRecorderMonitorLoop(
                    initialSource = source,
                    remainingCandidates = mediaRecorderCandidates.drop(mrIdx + 1),
                    outputFile = awbFallbackFile,
                    onCaptureTelemetry = onCaptureTelemetry
                )
            } else {
                onCaptureTelemetry?.invoke(0f, compactSourceLabel, true)
            }
        }
    }

    private fun runMediaRecorderMonitorLoop(
        initialSource: Int,
        remainingCandidates: List<CaptureCandidate>,
        outputFile: File,
        onCaptureTelemetry: ((level: Float, compactSourceLabel: String, isSilencedByOs: Boolean) -> Unit)?
    ) {
        val queue = ArrayDeque(remainingCandidates)
        var currentSource = initialSource
        var silentTicks = 0
        var osSilencedTicks = 0
        var sourceAudibleConfirmed = false
        var smoothedLevel = 0f

        while (recordingFlag.get()) {
            val amp = synchronized(mediaRecorderLock) {
                runCatching { activeMediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            }
            val osSilenced = isMediaRecorderConfigSilenced(currentSource)

            if (amp > SILENCE_PEAK_THRESHOLD && !osSilenced) {
                sourceAudibleConfirmed = true
                anyAudibleCapturedFlag.set(true)
                silentTicks = 0
                osSilencedTicks = 0
            } else {
                silentTicks++
                if (osSilenced) osSilencedTicks++ else osSilencedTicks = 0
            }

            val rawNorm = if (osSilenced) 0f else normalizePeakToLevel(amp)
            smoothedLevel = if (rawNorm > smoothedLevel) {
                rawNorm * 0.72f + smoothedLevel * 0.28f
            } else {
                rawNorm * 0.35f + smoothedLevel * 0.65f
            }

            val silencedIndicator = osSilenced || (!sourceAudibleConfirmed && silentTicks >= MR_SILENCE_TICKS_THRESHOLD)
            onCaptureTelemetry?.invoke(
                smoothedLevel,
                compactSourceLabel,
                silencedIndicator
            )

            // Switch promptly on confirmed OS silencing (~0.55s) or after ~2.5s of total zero audio
            val shouldCycle = !sourceAudibleConfirmed &&
                queue.isNotEmpty() &&
                (osSilencedTicks >= MR_OS_SILENCE_FAST_TICKS || silentTicks >= MR_SILENCE_TICKS_THRESHOLD)
            if (shouldCycle) {
                Log.w(TAG, "MediaRecorder source $currentSource silent (osSilenced=$osSilenced) — trying next candidate")
                stopAndReleaseActiveMediaRecorder()
                val nextList = queue.toList()
                queue.clear()
                val reopened = openFirstWorkingMediaRecorder(nextList, outputFile)
                if (reopened != null) {
                    val (mr, newCandidate, idx) = reopened
                    synchronized(mediaRecorderLock) {
                        activeMediaRecorder = mr
                    }
                    currentSource = newCandidate.source
                    nextList.drop(idx + 1).forEach { queue.addLast(it) }
                    activeSourceLabel = "${OemRecordingHelper.audioSourceLabel(currentSource)} (AWB)"
                    compactSourceLabel = "${OemRecordingHelper.compactAudioSourceLabel(currentSource)} AWB"
                    silentTicks = 0
                    osSilencedTicks = 0
                    sourceAudibleConfirmed = false
                } else {
                    break
                }
            }

            try {
                Thread.sleep(MR_POLL_INTERVAL_MS)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun resetSilentWavBuffer(fos: FileOutputStream) {
        runCatching {
            fos.flush()
            fos.channel.truncate(WAV_HEADER_SIZE.toLong())
            fos.channel.position(WAV_HEADER_SIZE.toLong())
        }
    }

    private fun normalizePeakToLevel(peak: Int): Float {
        if (peak <= SILENCE_PEAK_THRESHOLD) return 0f
        // Perceptual sqrt scaling so conversational voice (peaks 400..12000) fills bars vividly
        val linear = (peak.toFloat() / 16000f).coerceIn(0f, 1f)
        return sqrt(linear).coerceIn(0f, 1f)
    }

    private fun trySwitchToNextFallback(
        currentRecord: AudioRecord,
        remainingFallbacks: ArrayDeque<CaptureCandidate>
    ): Pair<AudioRecord, Int>? {
        runCatching { currentRecord.stop() }
        runCatching { currentRecord.release() }

        while (remainingFallbacks.isNotEmpty()) {
            val nextCandidate = remainingFallbacks.removeFirst()
            val opened = openFirstWorkingAudioRecord(listOf(nextCandidate))
            if (opened != null) {
                return opened.first to opened.second.source
            }
        }
        return null
    }

    private fun writeWavHeader(file: File, pcmDataBytes: Long) {
        val sampleRate = activeSampleRateHz
        val totalDataLen = pcmDataBytes + 36L
        val byteRate = sampleRate * CHANNELS * BITS_PER_SAMPLE / 8
        val blockAlign = (CHANNELS * BITS_PER_SAMPLE / 8).toShort()

        val header = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1) // AudioFormat = PCM
            putShort(CHANNELS.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmDataBytes.toInt())
        }.array()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    private fun createMediaRecorderInstance(captureContext: Context): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(captureContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    companion object {
        private const val TAG = "SimCallRecorder"
        private const val DEFAULT_SAMPLE_RATE_HZ = 16000
        // Telephony-native rates first (wideband 16 kHz / narrowband 8 kHz) for Android 10-17 HALs
        private val CANDIDATE_SAMPLE_RATES = intArrayOf(16000, 8000, 44100, 48000)
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val WAV_HEADER_SIZE = 44
        private const val READ_FRAME_SHORTS = 1024
        private const val SILENCE_PROBE_MS = 1800L
        private const val OS_SILENCE_FAST_SWITCH_MS = 400L
        private const val TELEMETRY_INTERVAL_MS = 100L
        private const val MR_POLL_INTERVAL_MS = 110L
        private const val MR_OS_SILENCE_FAST_TICKS = 5 // ~0.55 second on confirmed OS silence
        private const val MR_SILENCE_TICKS_THRESHOLD = 22 // ~2.5 seconds of total zero audio
        private const val SILENCE_PEAK_THRESHOLD = 6
        private const val NOISE_FLOOR_PEAK_THRESHOLD = 75
        private const val SOFT_VOICE_GAIN_MIN = 1.4f
        private const val SOFT_VOICE_GAIN_MAX = 8.5f
        private const val SOFT_KNEE_THRESHOLD = 25000f
        private const val PCM16_LIMIT = 32767f
        private const val MIN_VALID_WAV_BYTES = 2048L
        private const val MIN_VALID_M4A_BYTES = 1024L

        /**
         * Boosts quiet voice PCM samples with smooth soft-knee limiting above [SOFT_KNEE_THRESHOLD]
         * so remote earpiece audio becomes clearer without harsh clipping on loud local speech.
         */
        internal fun dynamicSoftLevelPcm16(sample: Int, gain: Float): Int {
            val boosted = sample * gain
            val magnitude = abs(boosted)
            if (magnitude <= SOFT_KNEE_THRESHOLD) {
                return boosted.roundToInt()
            }
            val headroom = PCM16_LIMIT - SOFT_KNEE_THRESHOLD
            val excess = magnitude - SOFT_KNEE_THRESHOLD
            val compressed = SOFT_KNEE_THRESHOLD + (headroom * (excess / (excess + headroom)))
            val clamped = compressed.coerceAtMost(PCM16_LIMIT)
            return if (boosted >= 0f) clamped.roundToInt() else -clamped.roundToInt()
        }
    }
}
