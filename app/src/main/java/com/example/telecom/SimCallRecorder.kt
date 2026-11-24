package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

data class SimRecordingStartResult(
    val started: Boolean,
    val activeSourceLabel: String = "",
    val isDirectVoiceLine: Boolean = false
)

/**
 * OEM-aware direct SIM call recorder capturing 16 kHz mono 16-bit PCM WAV audio via [AudioRecord]
 * (with automatic [MediaRecorder] AAC fallback for OEM HALs that prefer it).
 *
 * Key behaviors:
 * 1. Probes Android's native default-dialer [MediaRecorder.AudioSource.VOICE_CALL] first (so any
 *    privileged/OEM/custom ROM allowing two-way capture records internal audio directly).
 * 2. Performs live ~2-second PCM peak/RMS verification while recording: if Android's AudioFlinger
 *    silently zeroes out a restricted voice source, seamlessly switches on-the-fly to the next
 *    OEM-tuned un-cancelled source ([MediaRecorder.AudioSource.VOICE_RECOGNITION] on ColorOS,
 *    Realme UI, OxygenOS, One UI, and HyperOS) without interrupting the recording file.
 * 3. Applies gentle soft-clipped voice-gain boost on non-direct microphone paths for audible clarity.
 */
class SimCallRecorder(context: Context) {

    private val appContext = context.applicationContext
    private val recordingFlag = AtomicBoolean(false)

    @Volatile
    private var activeFile: File? = null

    @Volatile
    private var captureThread: Thread? = null

    @Volatile
    private var activeMediaRecorder: MediaRecorder? = null

    @Volatile
    var activeSourceLabel: String = ""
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
        remoteNumber: String,
        preferredSource: SimRecordAudioSource = SimRecordAudioSource.AUTO,
        onFallbackFromDirectLine: ((activeSourceLabel: String) -> Unit)? = null
    ): SimRecordingStartResult {
        if (recordingFlag.get()) {
            return SimRecordingStartResult(
                started = true,
                activeSourceLabel = activeSourceLabel,
                isDirectVoiceLine = false
            )
        }
        if (!hasAudioPermission()) {
            Log.w(TAG, "Cannot start SIM call recording: RECORD_AUDIO not granted")
            return SimRecordingStartResult(started = false)
        }

        val romFamily = OemRecordingHelper.detectRomFamily()
        val orderedSources = OemRecordingHelper.preferredAudioSources(romFamily, preferredSource)
        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val safeNum = remoteNumber.filter { it.isDigit() }.takeLast(11).ifBlank { "sim" }
        val stamp = System.currentTimeMillis()

        // 1. Try native AudioRecord PCM -> WAV engine first (allows live silence probing & gain boost)
        val wavFile = File(recDir, "clros_sim_${safeNum}_$stamp.wav")
        val initialOpen = openFirstWorkingAudioRecord(orderedSources)
        if (initialOpen != null) {
            val (firstRecord, firstSource, firstIdx) = initialOpen
            val isDirect = OemRecordingHelper.isDirectLineSource(firstSource)
            activeSourceLabel = OemRecordingHelper.audioSourceLabel(firstSource)
            activeFile = wavFile
            recordingFlag.set(true)

            val remainingSources = orderedSources.drop(firstIdx + 1)
            val thread = Thread(
                {
                    runPcmCaptureLoop(
                        initialRecord = firstRecord,
                        initialSource = firstSource,
                        fallbackSources = remainingSources,
                        outputFile = wavFile,
                        onFallbackFromDirectLine = onFallbackFromDirectLine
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
                isDirectVoiceLine = isDirect
            )
        }

        // 2. Fallback to MediaRecorder MPEG-4/AAC (handles OEM HALs that only accept MediaRecorder)
        val m4aFile = File(recDir, "clros_sim_${safeNum}_$stamp.m4a")
        for (source in orderedSources) {
            val recorder = createMediaRecorderInstance()
            val started = runCatching {
                recorder.setAudioSource(source)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(SAMPLE_RATE_HZ)
                recorder.setAudioEncodingBitRate(64000)
                recorder.setOutputFile(m4aFile.absolutePath)
                recorder.prepare()
                recorder.start()
                true
            }.onFailure { err ->
                Log.w(TAG, "MediaRecorder failed with source $source", err)
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }.getOrDefault(false)

            if (started) {
                activeMediaRecorder = recorder
                activeFile = m4aFile
                activeSourceLabel = OemRecordingHelper.audioSourceLabel(source)
                recordingFlag.set(true)
                val isDirect = OemRecordingHelper.isDirectLineSource(source)
                if (!isDirect) {
                    onFallbackFromDirectLine?.invoke(activeSourceLabel)
                }
                return SimRecordingStartResult(
                    started = true,
                    activeSourceLabel = activeSourceLabel,
                    isDirectVoiceLine = isDirect
                )
            }
        }

        runCatching { if (m4aFile.exists()) m4aFile.delete() }
        return SimRecordingStartResult(started = false)
    }

    fun stop(): File? {
        if (!recordingFlag.compareAndSet(true, false)) {
            return null
        }

        val mediaRec = activeMediaRecorder
        val thread = captureThread
        val file = activeFile
        activeMediaRecorder = null
        captureThread = null
        activeFile = null

        if (mediaRec != null) {
            runCatching { mediaRec.stop() }.onFailure { err ->
                Log.w(TAG, "MediaRecorder stop warning", err)
            }
            runCatching { mediaRec.reset() }
            runCatching { mediaRec.release() }
        }

        if (thread != null) {
            runCatching { thread.join(1500L) }
        }

        val minValid = if (file?.extension == "wav") MIN_VALID_WAV_BYTES else MIN_VALID_M4A_BYTES
        return if (file != null && file.exists() && file.length() > minValid) {
            file
        } else {
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun openFirstWorkingAudioRecord(
        sources: List<Int>
    ): Triple<AudioRecord, Int, Int>? {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE_HZ / 2)
        val bufferSizeBytes = (minBuf * 2).coerceAtLeast(4096)

        for ((index, source) in sources.withIndex()) {
            val record = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes
                )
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
                return Triple(record, source, index)
            }
            runCatching { record.stop() }
            runCatching { record.release() }
        }
        return null
    }

    private fun runPcmCaptureLoop(
        initialRecord: AudioRecord,
        initialSource: Int,
        fallbackSources: List<Int>,
        outputFile: File,
        onFallbackFromDirectLine: ((activeSourceLabel: String) -> Unit)?
    ) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }

        var currentRecord: AudioRecord = initialRecord
        var currentSource = initialSource
        val remainingFallbacks = ArrayDeque(fallbackSources)
        var totalPcmBytesWritten = 0L
        var fallbackNotified = false

        if (!OemRecordingHelper.isDirectLineSource(currentSource)) {
            fallbackNotified = true
            onFallbackFromDirectLine?.invoke(OemRecordingHelper.audioSourceLabel(currentSource))
        }

        val pcmShorts = ShortArray(READ_FRAME_SHORTS)
        val byteScratch = ByteArray(READ_FRAME_SHORTS * 2)

        var checkSamplesAccumulated = 0
        var checkMaxPeak = 0

        try {
            FileOutputStream(outputFile).use { fos ->
                // Write placeholder 44-byte WAV header; patched cleanly on finish
                fos.write(ByteArray(WAV_HEADER_SIZE))

                while (recordingFlag.get()) {
                    val readCount = runCatching {
                        currentRecord.read(pcmShorts, 0, pcmShorts.size)
                    }.getOrDefault(-1)

                    if (readCount <= 0) {
                        // Stream errored out — try next fallback source if available
                        val switched = trySwitchToNextFallback(
                            currentRecord = currentRecord,
                            remainingFallbacks = remainingFallbacks
                        )
                        if (switched != null) {
                            currentRecord = switched.first
                            currentSource = switched.second
                            activeSourceLabel = OemRecordingHelper.audioSourceLabel(currentSource)
                            checkSamplesAccumulated = 0
                            checkMaxPeak = 0
                            if (!fallbackNotified && !OemRecordingHelper.isDirectLineSource(currentSource)) {
                                fallbackNotified = true
                                onFallbackFromDirectLine?.invoke(activeSourceLabel)
                            }
                            continue
                        } else {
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

                    // Live ~2-second silence check for OS-restricted direct voice sources
                    if (OemRecordingHelper.isDirectLineSource(currentSource) && remainingFallbacks.isNotEmpty()) {
                        checkSamplesAccumulated += readCount
                        if (framePeak > checkMaxPeak) checkMaxPeak = framePeak

                        if (checkSamplesAccumulated >= SILENCE_PROBE_SAMPLES) {
                            if (checkMaxPeak <= SILENCE_PEAK_THRESHOLD) {
                                Log.w(
                                    TAG,
                                    "Source $currentSource delivered silence (peak=$checkMaxPeak) — switching to fallback"
                                )
                                val switched = trySwitchToNextFallback(
                                    currentRecord = currentRecord,
                                    remainingFallbacks = remainingFallbacks
                                )
                                if (switched != null) {
                                    currentRecord = switched.first
                                    currentSource = switched.second
                                    activeSourceLabel = OemRecordingHelper.audioSourceLabel(currentSource)
                                    checkSamplesAccumulated = 0
                                    checkMaxPeak = 0
                                    if (!fallbackNotified && !OemRecordingHelper.isDirectLineSource(currentSource)) {
                                        fallbackNotified = true
                                        onFallbackFromDirectLine?.invoke(activeSourceLabel)
                                    }
                                }
                            } else {
                                // Confirmed real audio on direct line — stop probing!
                                remainingFallbacks.clear()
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
            if (totalPcmBytesWritten > 0L && outputFile.exists()) {
                runCatching { writeWavHeader(outputFile, totalPcmBytesWritten) }
            }
        }
    }

    private fun trySwitchToNextFallback(
        currentRecord: AudioRecord,
        remainingFallbacks: ArrayDeque<Int>
    ): Pair<AudioRecord, Int>? {
        runCatching { currentRecord.stop() }
        runCatching { currentRecord.release() }

        while (remainingFallbacks.isNotEmpty()) {
            val nextSource = remainingFallbacks.removeFirst()
            val opened = openFirstWorkingAudioRecord(listOf(nextSource))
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
        val totalDataLen = pcmDataBytes + 36L
        val byteRate = SAMPLE_RATE_HZ * CHANNELS * BITS_PER_SAMPLE / 8
        val blockAlign = (CHANNELS * BITS_PER_SAMPLE / 8).toShort()

        val header = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1) // AudioFormat = PCM
            putShort(CHANNELS.toShort())
            putInt(SAMPLE_RATE_HZ)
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

    private fun createMediaRecorderInstance(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    companion object {
        private const val TAG = "SimCallRecorder"
        private const val SAMPLE_RATE_HZ = 16000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val WAV_HEADER_SIZE = 44
        private const val READ_FRAME_SHORTS = 1024
        private const val SILENCE_PROBE_SAMPLES = SAMPLE_RATE_HZ * 2 // ~2 seconds
        private const val SILENCE_PEAK_THRESHOLD = 4
        private const val SOFT_VOICE_GAIN = 2.4f
        private const val MIN_VALID_WAV_BYTES = 2048L
        private const val MIN_VALID_M4A_BYTES = 1024L
    }
}
