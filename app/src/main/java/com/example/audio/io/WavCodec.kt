package com.example.audio.io

import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.model.ExportFormat
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin RIFF WAV codec supporting 8/16/24/32-bit PCM & 32-bit IEEE Float WAV decoding,
 * 16-bit / 24-bit / 32-bit float stereo WAV encoding, peak normalization, and resampling.
 */
object WavCodec {

  fun readWav(inputStream: InputStream): ClipAudioBuffer? {
    val bytes = inputStream.readBytes()
    if (bytes.size < 44) return null
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    val riff = readAscii(bytes, 0, 4)
    val wave = readAscii(bytes, 8, 4)
    if (riff != "RIFF" || wave != "WAVE") return null

    var audioFormat = 1
    var channels = 1
    var sampleRate = 48000
    var bitsPerSample = 16
    var dataOffset = -1
    var dataSize = 0

    var offset = 12
    while (offset + 8 <= bytes.size) {
      val chunkId = readAscii(bytes, offset, 4)
      val chunkSize = buf.getInt(offset + 4).coerceAtLeast(0)
      val bodyStart = offset + 8
      when (chunkId) {
        "fmt " -> {
          if (bodyStart + 16 <= bytes.size) {
            audioFormat = buf.getShort(bodyStart).toInt() and 0xFFFF
            channels = buf.getShort(bodyStart + 2).toInt() and 0xFFFF
            sampleRate = buf.getInt(bodyStart + 4)
            bitsPerSample = buf.getShort(bodyStart + 14).toInt() and 0xFFFF
          }
        }
        "data" -> {
          dataOffset = bodyStart
          dataSize = minOf(chunkSize, bytes.size - bodyStart)
          break
        }
      }
      val paddedSize = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
      offset = bodyStart + paddedSize
    }

    if (dataOffset < 0 || dataSize <= 0 || channels <= 0) return null
    val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
    val frameSize = bytesPerSample * channels
    val frameCount = dataSize / frameSize
    if (frameCount <= 0) return null

    val left = FloatArray(frameCount)
    val right = FloatArray(frameCount)

    for (f in 0 until frameCount) {
      val frameBase = dataOffset + f * frameSize
      val sampleL = decodeSample(bytes, buf, frameBase, audioFormat, bitsPerSample)
      val sampleR =
        if (channels >= 2) {
          decodeSample(bytes, buf, frameBase + bytesPerSample, audioFormat, bitsPerSample)
        } else {
          sampleL
        }
      left[f] = sampleL
      right[f] = sampleR
    }

    return ClipAudioBuffer(left, right, sampleRate.coerceIn(8000, 192000))
  }

  private fun decodeSample(
    bytes: ByteArray,
    buf: ByteBuffer,
    pos: Int,
    audioFormat: Int,
    bitsPerSample: Int,
  ): Float {
    if (pos >= bytes.size) return 0f
    return when {
      audioFormat == 3 && bitsPerSample == 32 && pos + 4 <= bytes.size ->
        buf.getFloat(pos).coerceIn(-1f, 1f)
      bitsPerSample == 8 -> ((bytes[pos].toInt() and 0xFF) - 128) / 128f
      bitsPerSample == 16 && pos + 2 <= bytes.size -> buf.getShort(pos) / 32768f
      bitsPerSample == 24 && pos + 3 <= bytes.size -> {
        val b0 = bytes[pos].toInt() and 0xFF
        val b1 = bytes[pos + 1].toInt() and 0xFF
        val b2 = bytes[pos + 2].toInt()
        val signed24 = (b2 shl 16) or (b1 shl 8) or b0
        signed24 / 8388608f
      }
      bitsPerSample == 32 && pos + 4 <= bytes.size -> buf.getInt(pos) / 2147483648f
      else -> 0f
    }
  }

  fun writeWav(buffer: ClipAudioBuffer, outputStream: OutputStream, format: ExportFormat = ExportFormat.WAV_16) {
    val frameCount = buffer.left.size
    val channels = 2
    val (audioFormatCode, bitsPerSample) =
      when (format) {
        ExportFormat.WAV_24 -> 1 to 24
        ExportFormat.WAV_32F -> 3 to 32
        else -> 1 to 16
      }
    val bytesPerSample = bitsPerSample / 8
    val blockAlign = channels * bytesPerSample
    val byteRate = buffer.sampleRate * blockAlign
    val dataSize = frameCount * blockAlign
    val chunkSize = 36 + dataSize

    val header =
      ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(chunkSize)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(audioFormatCode.toShort())
        putShort(channels.toShort())
        putInt(buffer.sampleRate)
        putInt(byteRate)
        putShort(blockAlign.toShort())
        putShort(bitsPerSample.toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(dataSize)
      }
    outputStream.write(header.array())

    val chunkFrames = 4096
    val pcmBytes = ByteArray(chunkFrames * blockAlign)
    val pcmBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

    var idx = 0
    while (idx < frameCount) {
      val count = minOf(chunkFrames, frameCount - idx)
      pcmBuf.clear()
      when (bitsPerSample) {
        16 -> {
          for (i in 0 until count) {
            val l = (buffer.left[idx + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
            val r = (buffer.right.getOrElse(idx + i) { buffer.left[idx + i] }.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
            pcmBuf.putShort(l)
            pcmBuf.putShort(r)
          }
        }
        24 -> {
          var outPos = 0
          for (i in 0 until count) {
            val sL = (buffer.left[idx + i].coerceIn(-1f, 1f) * 8388607f).roundToInt()
            val sR = (buffer.right.getOrElse(idx + i) { buffer.left[idx + i] }.coerceIn(-1f, 1f) * 8388607f).roundToInt()
            pcmBytes[outPos++] = (sL and 0xFF).toByte()
            pcmBytes[outPos++] = ((sL ushr 8) and 0xFF).toByte()
            pcmBytes[outPos++] = ((sL ushr 16) and 0xFF).toByte()
            pcmBytes[outPos++] = (sR and 0xFF).toByte()
            pcmBytes[outPos++] = ((sR ushr 8) and 0xFF).toByte()
            pcmBytes[outPos++] = ((sR ushr 16) and 0xFF).toByte()
          }
        }
        32 -> {
          for (i in 0 until count) {
            pcmBuf.putFloat(buffer.left[idx + i])
            pcmBuf.putFloat(buffer.right.getOrElse(idx + i) { buffer.left[idx + i] })
          }
        }
      }
      outputStream.write(pcmBytes, 0, count * blockAlign)
      idx += count
    }
    outputStream.flush()
  }

  fun writeWav16Bit(buffer: ClipAudioBuffer, outputStream: OutputStream) {
    writeWav(buffer, outputStream, ExportFormat.WAV_16)
  }

  fun toWavByteArray(buffer: ClipAudioBuffer, format: ExportFormat = ExportFormat.WAV_16): ByteArray {
    val baos = ByteArrayOutputStream(44 + buffer.left.size * 4)
    writeWav(buffer, baos, format)
    return baos.toByteArray()
  }

  fun normalize(buffer: ClipAudioBuffer, targetPeak: Float = 0.96f): ClipAudioBuffer {
    var peak = 0f
    for (i in buffer.left.indices) {
      peak = max(peak, max(abs(buffer.left[i]), abs(buffer.right[i])))
    }
    if (peak <= 1e-5f) return buffer
    val scale = targetPeak / peak
    val outL = FloatArray(buffer.left.size) { i -> buffer.left[i] * scale }
    val outR = FloatArray(buffer.right.size) { i -> buffer.right[i] * scale }
    return ClipAudioBuffer(outL, outR, buffer.sampleRate)
  }

  fun resample(buffer: ClipAudioBuffer, targetSampleRate: Int): ClipAudioBuffer {
    if (buffer.sampleRate == targetSampleRate || buffer.left.isEmpty()) return buffer
    val ratio = buffer.sampleRate.toDouble() / targetSampleRate.toDouble()
    val outLen = (buffer.left.size / ratio).roundToInt().coerceAtLeast(1)
    val outL = FloatArray(outLen)
    val outR = FloatArray(outLen)
    val maxIdx = buffer.left.lastIndex

    for (i in 0 until outLen) {
      val srcPos = i * ratio
      val idx0 = srcPos.toInt().coerceIn(0, maxIdx)
      val idx1 = (idx0 + 1).coerceIn(0, maxIdx)
      val frac = (srcPos - idx0).toFloat()
      outL[i] = buffer.left[idx0] + frac * (buffer.left[idx1] - buffer.left[idx0])
      outR[i] = buffer.right[idx0] + frac * (buffer.right[idx1] - buffer.right[idx0])
    }
    return ClipAudioBuffer(outL, outR, targetSampleRate)
  }

  private fun readAscii(bytes: ByteArray, offset: Int, len: Int): String =
    String(bytes, offset, minOf(len, bytes.size - offset), Charsets.US_ASCII)
}
