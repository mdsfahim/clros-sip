package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt

data class SimRecordStartResult(
    val started: Boolean,
    val activeSourceLabel: String = "System Voice Line",
    val compactSourceLabel: String = "Voice Line"
)

data class SimRecordStopResult(
    val file: File? = null,
    val durationSeconds: Int = 0,
    val hadAudibleAudio: Boolean = false
)

/**
 * Direct cellular voice-line recorder used ONLY on privileged/rooted/custom-ROM devices where
 * Android grants `android.permission.CAPTURE_AUDIO_OUTPUT`.
 *
 * Uses `MediaRecorder.AudioSource.VOICE_CALL` directly (16 kHz mono 16-bit PCM WAV via
 * [AudioRecord] with live RMS audio telemetry, falling back once to [MediaRecorder] AMR-WB if
 * a custom ROM HAL only exposes `VOICE_CALL` through MediaRecorder).
 */
class SimCallRecorder(private val context: Context) {

    private val appContext = context.applicationContext
    private val recordingActive = AtomicBoolean(false)

    @Volatile
    private var outputFile: File? = null

    @Volatile
    private var startedAtMillis: Long = 0L

    @Volatile
    private var captureThread: Thread? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var mediaRecorder: MediaRecorder? = null

    @Volatile
    private var peakObservedRms: Double = 0.0

    @Volatile
    private var capturedBytes: Long = 0L

    val isRecording: Boolean
        get() = recordingActive.get()

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasPrivilegedVoiceCallPermission(): Boolean {
        return OemRecordingHelper.hasPrivilegedVoiceCallGrant(appContext)
    }

    @SuppressLint("MissingPermission")
    fun start(
        remoteNumber: String,
        onCaptureTelemetry: (level: Float, compactSource: String, isSilenced: Boolean) -> Unit
    ): SimRecordStartResult {
        if (!hasPrivilegedVoiceCallPermission() || !hasAudioPermission()) {
            return SimRecordStartResult(started = false)
        }
        if (!recordingActive.compareAndSet(false, true)) {
            return SimRecordStartResult(started = true)
        }

        peakObservedRms = 0.0
        capturedBytes = 0L
        startedAtMillis = System.currentTimeMillis()

        val recDir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val safeDigits = remoteNumber.filter { it.isDigit() }.takeLast(12).ifBlank { "sim" }

        // Primary path: direct VOICE_CALL PCM -> WAV via AudioRecord (provides live meter + silence check)
        val wavFile = File(recDir, "sim_priv_${safeDigits}_${startedAtMillis}.wav")
        if (startDirectAudioRecord(wavFile, onCaptureTelemetry)) {
            outputFile = wavFile
            return SimRecordStartResult(
                started = true,
                activeSourceLabel = "System Voice Line (WAV)",
                compactSourceLabel = "Voice Line"
            )
        }

        // Secondary fallback for custom ROM HALs that only route VOICE_CALL through MediaRecorder
        val awbFile = File(recDir, "sim_priv_${safeDigits}_${startedAtMillis}.awb")
        if (startDirectMediaRecorder(awbFile)) {
            outputFile = awbFile
            onCaptureTelemetry(0.35f, "Voice Line", false)
            return SimRecordStartResult(
                started = true,
                activeSourceLabel = "System Voice Line (AWB)",
                compactSourceLabel = "Voice Line"
            )
        }

        recordingActive.set(false)
        runCatching { wavFile.delete() }
        runCatching { awbFile.delete() }
        return SimRecordStartResult(started = false)
    }

    @SuppressLint("MissingPermission")
    private fun startDirectAudioRecord(
        targetFile: File,
        onCaptureTelemetry: (level: Float, compactSource: String, isSilenced: Boolean) -> Unit
    ): Boolean {
        val sampleRate = SAMPLE_RATE_HZ
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) return false
        val bufferSize = (minBuf * 2).coerceAtLeast(4096)

        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_CALL)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .build()
        }.getOrNull() ?: return false

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return false
        }

        val started = runCatching {
            recorder.startRecording()
            recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrDefault(false)

        if (!started) {
            runCatching { recorder.release() }
            return false
        }

        audioRecord = recorder
        val worker = Thread({
            var totalDataBytes = 0L
            val shortBuf = ShortArray(bufferSize / 2)
            val byteBuf = ByteArray(shortBuf.size * 2)
            var lastUiReportMs = 0L
            try {
                FileOutputStream(targetFile).use { fos ->
                    // Reserve 44-byte WAV header
                    fos.write(ByteArray(44))
                    while (recordingActive.get()) {
                        val read = recorder.read(shortBuf, 0, shortBuf.size)
                        if (read <= 0) continue

                        var sumSq = 0.0
                        var outIdx = 0
                        for (i in 0 until read) {
                            val s = shortBuf[i]
                            sumSq += (s.toDouble() * s.toDouble())
                            byteBuf[outIdx++] = (s.toInt() and 0xFF).toByte()
                            byteBuf[outIdx++] = ((s.toInt() shr 8) and 0xFF).toByte()
                        }
                        fos.write(byteBuf, 0, read * 2)
                        totalDataBytes += (read * 2).toLong()
                        capturedBytes = totalDataBytes

                        val rms = sqrt(sumSq / read.coerceAtLeast(1))
                        if (rms > peakObservedRms) peakObservedRms = rms

                        val now = System.currentTimeMillis()
                        if (now - lastUiReportMs >= 160L) {
                            lastUiReportMs = now
                            val normalized = (abs(rms) / 3800.0).toFloat().coerceIn(0f, 1f)
                            onCaptureTelemetry(normalized, "Voice Line", false)
                        }
                    }
                    fos.flush()
                }
                writeWavHeader(targetFile, totalDataBytes, sampleRate)
            } catch (t: Throwable) {
                Log.w(TAG, "Direct VOICE_CALL capture loop ended with error: ${t.message}")
            }
        }, "CLrosSimVoiceLineRecorder")
        captureThread = worker
        worker.start()
        return true
    }

    @Suppress("DEPRECATION")
    private fun startDirectMediaRecorder(targetFile: File): Boolean {
        val mr = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                MediaRecorder()
            }
        }.getOrNull() ?: return false

        return try {
            mr.setAudioSource(MediaRecorder.AudioSource.VOICE_CALL)
            mr.setOutputFormat(MediaRecorder.OutputFormat.AMR_WB)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_WB)
            mr.setAudioSamplingRate(SAMPLE_RATE_HZ)
            mr.setAudioEncodingBitRate(23_850)
            mr.setOutputFile(targetFile.absolutePath)
            mr.prepare()
            mr.start()
            mediaRecorder = mr
            peakObservedRms = 100.0
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Direct VOICE_CALL MediaRecorder fallback failed: ${t.message}")
            runCatching { mr.reset() }
            runCatching { mr.release() }
            false
        }
    }

    fun stop(): SimRecordStopResult {
        if (!recordingActive.compareAndSet(true, false)) {
            return SimRecordStopResult()
        }

        val ar = audioRecord
        audioRecord = null
        if (ar != null) {
            runCatching { ar.stop() }
        }
        val worker = captureThread
        captureThread = null
        if (worker != null && worker !== Thread.currentThread()) {
            runCatching { worker.join(1_500L) }
        }
        if (ar != null) {
            runCatching { ar.release() }
        }

        val mr = mediaRecorder
        mediaRecorder = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }

        val file = outputFile
        outputFile = null
        val elapsedSec = ((System.currentTimeMillis() - startedAtMillis) / 1000L)
            .toInt()
            .coerceAtLeast(0)
        startedAtMillis = 0L

        if (file == null || !file.exists() || file.length() <= 128L) {
            runCatching { file?.delete() }
            return SimRecordStopResult(file = null, durationSeconds = 0, hadAudibleAudio = false)
        }

        val hasAudible = peakObservedRms >= 12.0 || file.extension.equals("awb", ignoreCase = true)
        if (!hasAudible) {
            runCatching { file.delete() }
            return SimRecordStopResult(file = null, durationSeconds = elapsedSec, hadAudibleAudio = false)
        }

        return SimRecordStopResult(
            file = file,
            durationSeconds = elapsedSec.coerceAtLeast(1),
            hadAudibleAudio = true
        )
    }

    private fun writeWavHeader(file: File, totalAudioLen: Long, sampleRate: Int) {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalDataLen = totalAudioLen + 36L
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen.toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(totalAudioLen.toInt())
        }.array()

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    companion object {
        private const val TAG = "SimCallRecorder"
        private const val SAMPLE_RATE_HZ = 16_000
    }
}
