package com.tinyasr.lab.engine

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

object AudioPipeline {
    const val SAMPLE_RATE = 16_000

    @SuppressLint("MissingPermission")
    suspend fun recordStream(
        shouldContinue: () -> Boolean = { true },
        onChunk: suspend (pcm: FloatArray, rms: Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE / 5)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        check(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "Microphone failed to initialize (check permission or emulator audio input)"
        }

        // 100 ms chunks = 1600 samples at 16 kHz
        val shortBuf = ShortArray(1600)
        recorder.startRecording()
        try {
            while (shouldContinue() && currentCoroutineContext().isActive) {
                val n = recorder.read(shortBuf, 0, shortBuf.size)
                if (n > 0) {
                    val floats = FloatArray(n)
                    var sumSq = 0.0
                    for (i in 0 until n) {
                        val v = shortBuf[i] / 32768f
                        floats[i] = v
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / n).toFloat().coerceIn(0f, 1f)
                    onChunk(floats, rms)
                } else if (n < 0) {
                    break
                }
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
    }

    suspend fun savePcmAsWav(file: File, samples: FloatArray) = withContext(Dispatchers.IO) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            val pcmBuf = ByteBuffer.allocate(minOf(dataSize, 65536)).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < samples.size) {
                pcmBuf.clear()
                while (idx < samples.size && pcmBuf.remaining() >= 2) {
                    val clamped = (samples[idx++] * 32767f).toInt().coerceIn(-32768, 32767)
                    pcmBuf.putShort(clamped.toShort())
                }
                out.write(pcmBuf.array(), 0, pcmBuf.position())
            }
        }
    }

    suspend fun decodeAudioToMono16k(context: Context, uri: Uri): FloatArray = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            require(trackIndex >= 0 && format != null) { "No audio track found in selected file" }
            extractor.selectTrack(trackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone && currentCoroutineContext().isActive) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIdx, 0, sampleSize, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                    }
                }
            } finally {
                try {
                    codec.stop()
                } catch (_: Exception) {
                }
                codec.release()
            }

            val rawBytes = pcmOut.toByteArray()
            val totalShorts = rawBytes.size / 2
            val frames = totalShorts / channels.coerceAtLeast(1)
            val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            val mono = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until channels) {
                    sum += bb.short / 32768f
                }
                mono[f] = sum / channels
            }
            resampleLinear(mono, srcRate, SAMPLE_RATE)
        } finally {
            extractor.release()
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt()
            val frac = (pos - idx).toFloat()
            val a = input[idx.coerceIn(0, input.lastIndex)]
            val b = input[(idx + 1).coerceIn(0, input.lastIndex)]
            out[i] = a + (b - a) * frac
        }
        return out
    }

    /**
     * Streaming decode/convert of any Android-decodable audio URI to a 16 kHz mono 16-bit WAV file.
     * Decoded PCM is buffered on disk rather than in memory, so long files do not exhaust the JVM heap.
     * Returns duration in seconds.
     */
    suspend fun decodeAudioToWav16k(context: Context, uri: Uri, outWav: File): Float = withContext(Dispatchers.IO) {
        val rawTmp = File(outWav.parentFile, outWav.name + ".raw")
        val extractor = MediaExtractor()
        var srcRate = 0
        var channels = 0
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            require(trackIndex >= 0 && format != null) { "No audio track found in selected file" }
            extractor.selectTrack(trackIndex)
            srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            try {
                FileOutputStream(rawTmp).use { out ->
                    while (!outputDone && currentCoroutineContext().isActive) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                        when {
                            outIdx >= 0 -> {
                                val outBuf = codec.getOutputBuffer(outIdx)
                                if (outBuf != null && info.size > 0) {
                                    val chunk = ByteArray(info.size)
                                    outBuf.position(info.offset)
                                    outBuf.get(chunk)
                                    out.write(chunk)
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFmt = codec.outputFormat
                                if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    srcRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                }
                                if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                }
                            }
                        }
                    }
                }
            } finally {
                try {
                    codec.stop()
                } catch (_: Exception) {
                }
                codec.release()
            }

            channels = channels.coerceAtLeast(1)
            require(srcRate > 0) { "Audio format has no sample rate" }
            val frameBytes = channels * 2
            val totalFrames = rawTmp.length() / frameBytes
            require(totalFrames > 0) { "Audio file contains no audio samples." }
            val ratio = srcRate.toDouble() / SAMPLE_RATE.toDouble()
            val outFrames = if (ratio == 1.0) totalFrames.toInt()
            else (totalFrames / ratio).toInt().coerceAtLeast(1)

            val out = BufferedOutputStream(FileOutputStream(outWav), 1 shl 16)
            try {
                out.write(wavHeader16BitMono(SAMPLE_RATE, outFrames * 2))
                val buf = ByteArray(65536 - (65536 % frameBytes))
                var globalStart = 0L
                var prev = 0f
                var pos = 0.0
                var written = 0
                val sample = ByteArray(2)
                fun writeSample(v: Float) {
                    val s = (v.coerceIn(-1f, 1f) * 32767f).toInt()
                    sample[0] = (s and 0xFF).toByte()
                    sample[1] = ((s shr 8) and 0xFF).toByte()
                    out.write(sample)
                }
                FileInputStream(rawTmp).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        val frames = read / frameBytes
                        if (frames <= 0) continue
                        val mono = FloatArray(frames)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channels) {
                                val off = (f * channels + c) * 2
                                val v = (buf[off].toInt() and 0xFF) or (buf[off + 1].toInt() shl 8)
                                sum += v.toShort() / 32768f
                            }
                            mono[f] = sum / channels
                        }
                        val chunkEnd = globalStart + frames
                        while (written < outFrames) {
                            val floor = pos.toLong()
                            if (floor + 1 >= chunkEnd) break
                            val frac = (pos - floor).toFloat()
                            val a = if (floor < globalStart) prev else mono[(floor - globalStart).toInt()]
                            val b = mono[(floor + 1 - globalStart).toInt()]
                            writeSample(a + (b - a) * frac)
                            written++
                            pos += ratio
                        }
                        prev = mono[frames - 1]
                        globalStart = chunkEnd
                    }
                }
                while (written < outFrames) {
                    writeSample(prev)
                    written++
                }
                out.flush()
            } finally {
                out.close()
            }
            outFrames / SAMPLE_RATE.toFloat()
        } finally {
            extractor.release()
            rawTmp.delete()
        }
    }

    private fun wavHeader16BitMono(sampleRate: Int, dataBytes: Int): ByteArray {
        val header = ByteArray(44)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(36 + dataBytes)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1)
        bb.putShort(1)
        bb.putInt(sampleRate)
        bb.putInt(sampleRate * 2)
        bb.putShort(2)
        bb.putShort(16)
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataBytes)
        return header
    }
}
