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

    fun start(
        captureContext: Context = appContext,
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
            hasPrivilegedVoiceCallGrant = hasPrivilegedGrant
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

        // 1. Try native AudioRecord PCM -> WAV engine first (allows live silence probing & gain boost)
        val wavFile = File(recDir, "clros_sim_${safeNum}_$stamp.wav")
        val initialOpen = openFirstWorkingAudioRecord(captureContext, orderedSources)
        if (initialOpen != null) {
            val (firstRecord, firstSource, firstIdx) = initialOpen
            val isDirect = OemRecordingHelper.isDirectLineSource(firstSource)
            activeSourceLabel = OemRecordingHelper.audioSourceLabel(firstSource)
            compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(firstSource)
            activeFile = wavFile
            watchedAudioSessionId.set(firstRecord.audioSessionId)
            refreshSilencedStateForSession(firstRecord.audioSessionId)
            recordingFlag.set(true)

            val remainingSources = orderedSources.drop(firstIdx + 1)
            val m4aFallbackFile = File(recDir, "clros_sim_${safeNum}_${stamp}_fb.m4a")
            val mediaRecorderFallbackSources = buildMediaRecorderFallbackOrder(preferredSource)

            val thread = Thread(
                {
                    runPcmCaptureLoop(
                        captureContext = captureContext,
                        initialRecord = firstRecord,
                        initialSource = firstSource,
                        fallbackSources = remainingSources,
                        outputFile = wavFile,
                        m4aFallbackFile = m4aFallbackFile,
                        mediaRecorderFallbackSources = mediaRecorderFallbackSources,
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

        // 2. Direct fallback to MediaRecorder MPEG-4/AAC if AudioRecord cannot open any source
        val m4aFile = File(recDir, "clros_sim_${safeNum}_$stamp.m4a")
        val mediaRecorderSources = buildMediaRecorderFallbackOrder(preferredSource)
        val openedMr = openFirstWorkingMediaRecorder(captureContext, mediaRecorderSources, m4aFile)
        if (openedMr != null) {
            val (recorder, source, mrIdx) = openedMr
            synchronized(mediaRecorderLock) {
                activeMediaRecorder = recorder
            }
            activeFile = m4aFile
            activeSourceLabel = OemRecordingHelper.audioSourceLabel(source)
            compactSourceLabel = OemRecordingHelper.compactAudioSourceLabel(source)
            recordingFlag.set(true)

            val isDirect = OemRecordingHelper.isDirectLineSource(source)
            if (!isDirect) {
                onFallbackFromDirectLine?.invoke(activeSourceLabel)
            }

            val remainingMrSources = mediaRecorderSources.drop(mrIdx + 1)
            val thread = Thread(
                {
                    runMediaRecorderMonitorLoop(
                        captureContext = captureContext,
                        initialSource = source,
                        remainingSources = remainingMrSources,
                        outputFile = m4aFile,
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
        runCatching { if (m4aFile.exists()) m4aFile.delete() }
        return SimRecordingStartResult(started = false)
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

        val minValid = if (file?.extension == "wav") MIN_VALID_WAV_BYTES else MIN_VALID_M4A_BYTES
        // Discard silent ghost files cleanly instead of persisting empty/OS-silenced audio
        val validFile = if (hadAudible && file != null && file.exists() && file.length() > minValid) {
            file
        } else {
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
            null
        }

        val durationSec = when {
            validFile == null -> 0
            else -> {
                val fromMetadata = OemRecordingHelper.extractAudioDurationSecondsOrZero(validFile)
                if (fromMetadata > 0) {
                    fromMetadata
                } else if (validFile.extension == "wav" && lastPcmBytesWritten > 0L) {
                    val byteRate = activeSampleRateHz * CHANNELS * BITS_PER_SAMPLE / 8
                    ((lastPcmBytesWritten + (byteRate / 2)) / byteRate).toInt().coerceAtLeast(1)
                } else {
                    0
                }
            }
        }

        return SimRecordingStopResult(
            file = validFile,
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

    private fun buildMediaRecorderFallbackOrder(preferredSource: SimRecordAudioSource): List<Int> {
        val base = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.UNPROCESSED,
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

    @SuppressLint("MissingPermission")
    private fun openFirstWorkingAudioRecord(
        captureContext: Context,
        sources: List<Int>
    ): Triple<AudioRecord, Int, Int>? {
        for ((index, source) in sources.withIndex()) {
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
                        .setAudioSource(source)
                        .setAudioFormat(audioFormat)
                        .setBufferSizeInBytes(bufferSizeBytes)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        builder.setPrivacySensitive(false)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        builder.setContext(captureContext)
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
                    activeSampleRateHz = sampleRate
                    return Triple(record, source, index)
                }
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }
        return null
    }

    private fun openFirstWorkingMediaRecorder(
        captureContext: Context,
        sources: List<Int>,
        outputFile: File
    ): Triple<MediaRecorder, Int, Int>? {
        for ((index, source) in sources.withIndex()) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            val recorder = createMediaRecorderInstance(captureContext)
            val started = runCatching {
                recorder.setAudioSource(source)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    recorder.setPrivacySensitive(false)
                }
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(activeSampleRateHz)
                recorder.setAudioEncodingBitRate(64000)
                recorder.setOutputFile(outputFile.absolutePath)
                recorder.prepare()
                recorder.start()
                true
            }.onFailure { err ->
                Log.w(TAG, "MediaRecorder failed with source $source", err)
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }.getOrDefault(false)

            if (started) {
                return Triple(recorder, source, index)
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
        captureContext: Context,
        initialRecord: AudioRecord,
        initialSource: Int,
        fallbackSources: List<Int>,
        outputFile: File,
        m4aFallbackFile: File,
        mediaRecorderFallbackSources: List<Int>,
        onFallbackFromDirectLine: ((activeSourceLabel: String) -> Unit)?,
        onCaptureTelemetry: ((level: Float, compactSourceLabel: String, isSilencedByOs: Boolean) -> Unit)?
    ) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        var currentRecord: AudioRecord = initialRecord
        var currentSource = initialSource
        val remainingFallbacks = ArrayDeque(fallbackSources)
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
                            captureContext = captureContext,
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

                    val applySoftGain = !OemRecordingHelper.isDirectLineSource(currentSource)
                    var framePeak = 0
                    var byteIndex = 0
                    for (i in 0 until readCount) {
                        val rawSample = pcmShorts[i].toInt()
                        val absVal = abs(rawSample)
                        if (absVal > framePeak) framePeak = absVal

                        val processed = if (applySoftGain) {
                            softAmplifyPcm16(rawSample, SOFT_VOICE_GAIN)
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

                    // Universal silence probe across EVERY source (not just VOICE_CALL)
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
                                    "AudioRecord source $currentSource silenced (osSilenced=$isSilencedNow, peak=$checkMaxPeak) — switching to next fallback"
                                )
                                val switched = trySwitchToNextFallback(
                                    captureContext = captureContext,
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
                                    onCaptureTelemetry?.invoke(0f, compactSourceLabel, true)
                                } else if (!anyAudibleCapturedFlag.get()) {
                                    switchToMediaRecorder = true
                                    break
                                }
                            } else if (!anyAudibleCapturedFlag.get()) {
                                Log.w(
                                    TAG,
                                    "All AudioRecord sources delivered silence — falling back to MediaRecorder"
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

        // Seamless runtime fallback into MediaRecorder if every AudioRecord source was silenced
        if (switchToMediaRecorder && recordingFlag.get()) {
            val openedMr = openFirstWorkingMediaRecorder(
                captureContext = captureContext,
                sources = mediaRecorderFallbackSources,
                outputFile = m4aFallbackFile
            )
            if (openedMr != null) {
                val (recorder, source, mrIdx) = openedMr
                synchronized(mediaRecorderLock) {
                    activeMediaRecorder = recorder
                }
                activeFile = m4aFallbackFile
                activeSourceLabel = "${OemRecordingHelper.audioSourceLabel(source)} (AAC)"
                compactSourceLabel = "${OemRecordingHelper.compactAudioSourceLabel(source)} AAC"
                onCaptureTelemetry?.invoke(0f, compactSourceLabel, false)
                runMediaRecorderMonitorLoop(
                    captureContext = captureContext,
                    initialSource = source,
                    remainingSources = mediaRecorderFallbackSources.drop(mrIdx + 1),
                    outputFile = m4aFallbackFile,
                    onCaptureTelemetry = onCaptureTelemetry
                )
            } else {
                onCaptureTelemetry?.invoke(0f, compactSourceLabel, true)
            }
        }
    }

    private fun runMediaRecorderMonitorLoop(
        captureContext: Context,
        initialSource: Int,
        remainingSources: List<Int>,
        outputFile: File,
        onCaptureTelemetry: ((level: Float, compactSourceLabel: String, isSilencedByOs: Boolean) -> Unit)?
    ) {
        val queue = ArrayDeque(remainingSources)
        var currentSource = initialSource
        var silentTicks = 0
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
            } else {
                silentTicks++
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

            // If this MediaRecorder source is silent after ~1.8s and more sources exist, cycle!
            if (!sourceAudibleConfirmed && silentTicks >= MR_SILENCE_TICKS_THRESHOLD && queue.isNotEmpty()) {
                Log.w(TAG, "MediaRecorder source $currentSource silent — trying next source")
                stopAndReleaseActiveMediaRecorder()
                val nextList = queue.toList()
                queue.clear()
                val reopened = openFirstWorkingMediaRecorder(captureContext, nextList, outputFile)
                if (reopened != null) {
                    val (mr, newSrc, idx) = reopened
                    synchronized(mediaRecorderLock) {
                        activeMediaRecorder = mr
                    }
                    currentSource = newSrc
                    nextList.drop(idx + 1).forEach { queue.addLast(it) }
                    activeSourceLabel = "${OemRecordingHelper.audioSourceLabel(newSrc)} (AAC)"
                    compactSourceLabel = "${OemRecordingHelper.compactAudioSourceLabel(newSrc)} AAC"
                    silentTicks = 0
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
        captureContext: Context,
        currentRecord: AudioRecord,
        remainingFallbacks: ArrayDeque<Int>
    ): Pair<AudioRecord, Int>? {
        runCatching { currentRecord.stop() }
        runCatching { currentRecord.release() }

        while (remainingFallbacks.isNotEmpty()) {
            val nextSource = remainingFallbacks.removeFirst()
            val opened = openFirstWorkingAudioRecord(captureContext, listOf(nextSource))
            if (opened != null) {
                return opened.first to opened.second
            }
        }
        return null
    }

    private fun softAmplifyPcm16(sample: Int, gain: Float): Int {
        val boosted = sample * gain
        val limit = 32767f
        return when {
            boosted > limit -> 32767
            boosted < -limit -> -32767
            else -> boosted.roundToInt()
        }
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
        private val CANDIDATE_SAMPLE_RATES = intArrayOf(48000, 44100, 16000, 8000)
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val WAV_HEADER_SIZE = 44
        private const val READ_FRAME_SHORTS = 1024
        private const val SILENCE_PROBE_MS = 900L
        private const val OS_SILENCE_FAST_SWITCH_MS = 350L
        private const val TELEMETRY_INTERVAL_MS = 100L
        private const val MR_POLL_INTERVAL_MS = 110L
        private const val MR_SILENCE_TICKS_THRESHOLD = 9 // ~1.0 second
        private const val SILENCE_PEAK_THRESHOLD = 6
        private const val SOFT_VOICE_GAIN = 2.4f
        private const val MIN_VALID_WAV_BYTES = 2048L
        private const val MIN_VALID_M4A_BYTES = 1024L
    }
}
