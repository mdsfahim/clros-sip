package com.example.telecom

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Encodes 16-bit PCM WAV call recordings into standard RFC 4867 `.awb` (AMR-WB 16 kHz wideband
 * voice at 23.85 kbps — Mode 8) using Android's built-in platform [MediaCodec] (`audio/amr-wb`).
 *
 * Produces ~179 KB/min (~90 KB for 30s, ~1.34 MB for 7m30s) — roughly 10x smaller than raw WAV
 * while preserving HD wideband voice clarity and universal playback across Android & desktop players.
 */
object AmrWbAudioEncoder {

    private const val TAG = "AmrWbAudioEncoder"

    const val AMR_WB_MIME = MediaFormat.MIMETYPE_AUDIO_AMR_WB // "audio/amr-wb"
    const val AMR_WB_SAMPLE_RATE_HZ = 16_000
    const val AMR_WB_BITRATE_BPS = 23_850 // Mode 8: highest wideband speech quality
    const val AMR_WB_FRAME_SAMPLES = 320 // 20 ms at 16 kHz
    const val AMR_WB_FRAME_PCM_BYTES = AMR_WB_FRAME_SAMPLES * 2
    const val MIN_VALID_AWB_BYTES = 70L

    /** Standard RFC 4867 AMR-WB file storage magic header (`#!AMR-WB\n`, 9 bytes). */
    val AWB_MAGIC_HEADER: ByteArray = "#!AMR-WB\n".toByteArray(Charsets.US_ASCII)

    private data class WavFormatInfo(
        val audioFormat: Int,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
        val dataOffset: Long,
        val dataSize: Long
    )

    fun hasValidAwbHeader(bytes: ByteArray): Boolean {
        if (bytes.size < AWB_MAGIC_HEADER.size) return false
        for (i in AWB_MAGIC_HEADER.indices) {
            if (bytes[i] != AWB_MAGIC_HEADER[i]) return false
        }
        return true
    }

    /**
     * Transcodes a 16-bit PCM [wavFile] into a standard `.awb` file at [outputAwbFile].
     * Automatically downmixes stereo to mono and resamples non-16 kHz inputs to 16 kHz wideband.
     * Returns `true` only when [outputAwbFile] exists with a valid `#!AMR-WB\n` header and frames.
     */
    fun encodeWavToAwb(wavFile: File, outputAwbFile: File): Boolean {
        if (!wavFile.exists() || wavFile.length() <= 44L) return false
        val wavInfo = parseWavHeader(wavFile) ?: run {
            Log.w(TAG, "Unable to parse WAV header for ${wavFile.name}")
            return false
        }
        if (wavInfo.audioFormat != 1 || wavInfo.bitsPerSample != 16 || wavInfo.sampleRate <= 0 || wavInfo.channels <= 0) {
            Log.w(
                TAG,
                "Unsupported WAV format: fmt=${wavInfo.audioFormat}, ch=${wavInfo.channels}, rate=${wavInfo.sampleRate}, bits=${wavInfo.bitsPerSample}"
            )
            return false
        }

        val pcm16Mono16k = runCatching {
            readAndNormalizePcm16Mono16k(wavFile, wavInfo)
        }.onFailure { err ->
            Log.w(TAG, "Failed reading WAV PCM data", err)
        }.getOrNull() ?: return false

        if (pcm16Mono16k.size < AMR_WB_FRAME_SAMPLES) return false

        return encodePcm16Mono16kToAwb(pcm16Mono16k, outputAwbFile)
    }

    /**
     * Encodes 16 kHz mono 16-bit PCM samples into an RFC 4867 `.awb` file via [MediaCodec].
     */
    fun encodePcm16Mono16kToAwb(pcmSamples: ShortArray, outputAwbFile: File): Boolean {
        if (pcmSamples.isEmpty()) return false
        var codec: MediaCodec? = null
        runCatching { if (outputAwbFile.exists()) outputAwbFile.delete() }

        return try {
            val format = MediaFormat.createAudioFormat(AMR_WB_MIME, AMR_WB_SAMPLE_RATE_HZ, 1).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, AMR_WB_BITRATE_BPS)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, AMR_WB_FRAME_PCM_BYTES * 8)
            }
            codec = MediaCodec.createEncoderByType(AMR_WB_MIME)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            var presentationTimeUs = 0L
            var idleDrainCycles = 0

            BufferedOutputStream(FileOutputStream(outputAwbFile)).use { out ->
                out.write(AWB_MAGIC_HEADER)

                while (!outputDone) {
                    if (!inputDone) {
                        val inputIndex = codec.dequeueInputBuffer(10_000L)
                        if (inputIndex >= 0) {
                            val inputBuf = codec.getInputBuffer(inputIndex)
                            if (inputBuf != null) {
                                inputBuf.clear()
                                val remainingSamples = pcmSamples.size - sampleCursor
                                if (remainingSamples <= 0) {
                                    codec.queueInputBuffer(
                                        inputIndex,
                                        0,
                                        0,
                                        presentationTimeUs,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputDone = true
                                } else {
                                    val maxSamplesForBuffer = (inputBuf.capacity() / 2)
                                        .coerceAtLeast(AMR_WB_FRAME_SAMPLES)
                                    val alignedChunk = (maxSamplesForBuffer / AMR_WB_FRAME_SAMPLES)
                                        .coerceAtLeast(1) * AMR_WB_FRAME_SAMPLES
                                    val count = remainingSamples.coerceAtMost(alignedChunk)

                                    // Pad final partial 20ms frame with silence for clean AMR-WB framing
                                    val paddedSamples = if (count % AMR_WB_FRAME_SAMPLES == 0) {
                                        count
                                    } else {
                                        ((count / AMR_WB_FRAME_SAMPLES) + 1) * AMR_WB_FRAME_SAMPLES
                                    }
                                    val byteCount = (paddedSamples * 2).coerceAtMost(inputBuf.capacity())
                                    val samplesToWrite = (byteCount / 2).coerceAtMost(paddedSamples)

                                    val scratch = ByteArray(samplesToWrite * 2)
                                    var bIdx = 0
                                    for (i in 0 until samplesToWrite) {
                                        val s = if (i < count) pcmSamples[sampleCursor + i].toInt() else 0
                                        scratch[bIdx++] = (s and 0xFF).toByte()
                                        scratch[bIdx++] = ((s shr 8) and 0xFF).toByte()
                                    }
                                    inputBuf.put(scratch, 0, bIdx)
                                    sampleCursor += count

                                    val isLast = sampleCursor >= pcmSamples.size
                                    codec.queueInputBuffer(
                                        inputIndex,
                                        0,
                                        bIdx,
                                        presentationTimeUs,
                                        if (isLast) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                    )
                                    presentationTimeUs += (samplesToWrite.toLong() * 1_000_000L) / AMR_WB_SAMPLE_RATE_HZ
                                    if (isLast) inputDone = true
                                }
                            }
                        }
                    }

                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outputIndex >= 0 -> {
                            idleDrainCycles = 0
                            val outBuf = codec.getOutputBuffer(outputIndex)
                            if (outBuf != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val frameBytes = ByteArray(bufferInfo.size)
                                outBuf.get(frameBytes)
                                out.write(frameBytes)
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }

                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (inputDone) {
                                idleDrainCycles++
                                if (idleDrainCycles > 80) {
                                    outputDone = true
                                }
                            }
                        }

                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            // Expected once before encoded frames begin
                        }
                    }
                }
                out.flush()
            }

            val valid = outputAwbFile.exists() && outputAwbFile.length() >= MIN_VALID_AWB_BYTES
            if (!valid) {
                runCatching { outputAwbFile.delete() }
            }
            valid
        } catch (err: Exception) {
            Log.e(TAG, "AMR-WB encoding failed", err)
            runCatching { if (outputAwbFile.exists()) outputAwbFile.delete() }
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    private fun parseWavHeader(file: File): WavFormatInfo? {
        return runCatching {
            FileInputStream(file).use { fis ->
                val riff = ByteArray(12)
                if (fis.read(riff) < 12) return@runCatching null
                val riffId = String(riff, 0, 4, Charsets.US_ASCII)
                val waveId = String(riff, 8, 4, Charsets.US_ASCII)
                if (riffId != "RIFF" || waveId != "WAVE") return@runCatching null

                var offset = 12L
                var audioFormat = -1
                var channels = -1
                var sampleRate = -1
                var bitsPerSample = -1
                var dataOffset = -1L
                var dataSize = -1L

                val chunkHeader = ByteArray(8)
                while (fis.read(chunkHeader) == 8) {
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = ByteBuffer.wrap(chunkHeader, 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int
                        .toLong() and 0xFFFFFFFFL
                    offset += 8L

                    when (chunkId) {
                        "fmt " -> {
                            val fmtLen = chunkSize.coerceAtMost(64L).toInt()
                            val fmtBytes = ByteArray(fmtLen)
                            if (fis.read(fmtBytes) < 16) return@runCatching null
                            val buf = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                            audioFormat = buf.short.toInt() and 0xFFFF
                            channels = buf.short.toInt() and 0xFFFF
                            sampleRate = buf.int
                            buf.int // byteRate
                            buf.short // blockAlign
                            bitsPerSample = buf.short.toInt() and 0xFFFF
                            val remaining = chunkSize - fmtLen
                            if (remaining > 0L) skipExact(fis, remaining)
                            offset += chunkSize
                        }

                        "data" -> {
                            dataOffset = offset
                            dataSize = chunkSize.coerceAtMost((file.length() - offset).coerceAtLeast(0L))
                            break
                        }

                        else -> {
                            skipExact(fis, chunkSize)
                            offset += chunkSize
                        }
                    }

                    // RIFF chunks are word-aligned (even byte boundaries)
                    if (chunkSize % 2L == 1L) {
                        skipExact(fis, 1L)
                        offset += 1L
                    }
                }

                if (audioFormat > 0 && dataOffset > 0L && dataSize > 0L) {
                    WavFormatInfo(
                        audioFormat = audioFormat,
                        channels = channels,
                        sampleRate = sampleRate,
                        bitsPerSample = bitsPerSample,
                        dataOffset = dataOffset,
                        dataSize = dataSize
                    )
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun readAndNormalizePcm16Mono16k(file: File, info: WavFormatInfo): ShortArray {
        val frameBytes = info.channels * 2
        val totalFrames = (info.dataSize / frameBytes).toInt().coerceAtLeast(0)
        if (totalFrames <= 0) return ShortArray(0)

        val mono = ShortArray(totalFrames)
        BufferedInputStream(FileInputStream(file)).use { bis ->
            skipExact(bis, info.dataOffset)
            val readBuf = ByteArray(frameBytes * 2048)
            var frameIndex = 0
            while (frameIndex < totalFrames) {
                val maxBytes = ((totalFrames - frameIndex) * frameBytes).coerceAtMost(readBuf.size)
                val read = bis.read(readBuf, 0, maxBytes)
                if (read <= 0) break
                val usableFrames = read / frameBytes
                var pos = 0
                for (f in 0 until usableFrames) {
                    if (info.channels == 1) {
                        val lo = readBuf[pos++].toInt() and 0xFF
                        val hi = readBuf[pos++].toInt()
                        mono[frameIndex++] = ((hi shl 8) or lo).toShort()
                    } else {
                        var sum = 0
                        for (c in 0 until info.channels) {
                            val lo = readBuf[pos++].toInt() and 0xFF
                            val hi = readBuf[pos++].toInt()
                            sum += ((hi shl 8) or lo).toShort().toInt()
                        }
                        mono[frameIndex++] = (sum / info.channels).toShort()
                    }
                }
            }
        }

        return if (info.sampleRate == AMR_WB_SAMPLE_RATE_HZ) {
            mono
        } else {
            resamplePcm16Mono(mono, info.sampleRate, AMR_WB_SAMPLE_RATE_HZ)
        }
    }

    /**
     * Linearly resamples mono 16-bit PCM samples from [srcRate] to [dstRate] (e.g. 8 kHz or 48 kHz -> 16 kHz).
     */
    internal fun resamplePcm16Mono(
        samples: ShortArray,
        srcRate: Int,
        dstRate: Int
    ): ShortArray {
        if (samples.isEmpty() || srcRate <= 0 || dstRate <= 0 || srcRate == dstRate) {
            return samples
        }
        val outLen = ((samples.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val lastIdx = samples.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceAtMost(lastIdx)
            val frac = srcPos - idx0
            val interpolated = samples[idx0] * (1.0 - frac) + samples[idx1] * frac
            out[i] = interpolated.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun skipExact(stream: java.io.InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0L) {
                if (stream.read() == -1) break
                remaining -= 1L
            } else {
                remaining -= skipped
            }
        }
    }
}
