package com.example.audio.io

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.model.ExportConfig
import com.example.audio.model.ExportFormat
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayList
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImportedAudioResult(
  val displayName: String,
  val buffer: ClipAudioBuffer,
)

/**
 * Handles importing WAV/MP3/AAC/M4A/FLAC/OGG audio files via SAF Uri (using WavCodec or MediaExtractor+MediaCodec)
 * and exporting stereo WAV (16/24/32-bit float) or AAC/M4A mixdowns with quality settings.
 */
class AudioImporterExporter(private val context: Context) {

  suspend fun importAudio(uri: Uri, targetSampleRate: Int): ImportedAudioResult? =
    withContext(Dispatchers.IO) {
      val displayName = resolveDisplayName(uri) ?: "Imported Audio"

      val wavAttempt =
        try {
          context.contentResolver.openInputStream(uri)?.use { stream ->
            WavCodec.readWav(stream)
          }
        } catch (_: Throwable) {
          null
        }
      if (wavAttempt != null && wavAttempt.left.isNotEmpty()) {
        return@withContext ImportedAudioResult(
          displayName = displayName,
          buffer = WavCodec.resample(wavAttempt, targetSampleRate),
        )
      }

      val decoded = decodeWithMediaCodec(uri) ?: return@withContext null
      ImportedAudioResult(
        displayName = displayName,
        buffer = WavCodec.resample(decoded, targetSampleRate),
      )
    }

  suspend fun exportMixdown(uri: Uri, rawMixdown: ClipAudioBuffer, config: ExportConfig): Boolean =
    withContext(Dispatchers.IO) {
      val prepared =
        WavCodec.resample(rawMixdown, config.sampleRate).let {
          if (config.normalizePeak) WavCodec.normalize(it, 0.96f) else it
        }

      when (config.format) {
        ExportFormat.WAV_16, ExportFormat.WAV_24, ExportFormat.WAV_32F -> {
          try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
              WavCodec.writeWav(prepared, out, config.format)
              true
            } ?: false
          } catch (_: Throwable) {
            false
          }
        }
        ExportFormat.AAC_M4A -> exportAacM4a(uri, prepared, config.aacBitrateKbps)
      }
    }

  private fun exportAacM4a(uri: Uri, mixdown: ClipAudioBuffer, bitrateKbps: Int): Boolean {
    val tempFile = File(context.cacheDir, "ds12_export_${System.currentTimeMillis()}.m4a")
    var encoder: MediaCodec? = null
    var muxer: MediaMuxer? = null
    return try {
      val sr = mixdown.sampleRate
      val format =
        MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
          setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
          setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps.coerceIn(96, 320) * 1000)
          setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
      encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
      encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      encoder.start()

      muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      var trackIndex = -1
      var muxerStarted = false

      val totalFrames = mixdown.left.size
      var frameCursor = 0
      var inputDone = false
      var outputDone = false
      val info = MediaCodec.BufferInfo()
      val framesPerChunk = 1024

      while (!outputDone) {
        if (!inputDone) {
          val inIdx = encoder.dequeueInputBuffer(5000)
          if (inIdx >= 0) {
            val inBuf = encoder.getInputBuffer(inIdx)
            if (inBuf != null) {
              inBuf.clear()
              if (frameCursor >= totalFrames) {
                encoder.queueInputBuffer(inIdx, 0, 0, (frameCursor * 1_000_000L) / sr, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val count = minOf(framesPerChunk, totalFrames - frameCursor, inBuf.remaining() / 4)
                inBuf.order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until count) {
                  val l = (mixdown.left[frameCursor + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                  val r = (mixdown.right[frameCursor + i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                  inBuf.putShort(l)
                  inBuf.putShort(r)
                }
                val ptsUs = (frameCursor * 1_000_000L) / sr
                encoder.queueInputBuffer(inIdx, 0, count * 4, ptsUs, 0)
                frameCursor += count
              }
            }
          }
        }

        val outIdx = encoder.dequeueOutputBuffer(info, 5000)
        when {
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            trackIndex = muxer.addTrack(encoder.outputFormat)
            muxer.start()
            muxerStarted = true
          }
          outIdx >= 0 -> {
            val outBuf: ByteBuffer? = encoder.getOutputBuffer(outIdx)
            if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
              outBuf.position(info.offset)
              outBuf.limit(info.offset + info.size)
              muxer.writeSampleData(trackIndex, outBuf, info)
            }
            encoder.releaseOutputBuffer(outIdx, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }
      }

      if (muxerStarted) muxer.stop()
      muxer.release()
      muxer = null
      encoder.stop()
      encoder.release()
      encoder = null

      context.contentResolver.openOutputStream(uri)?.use { out ->
        FileInputStream(tempFile).use { input ->
          input.copyTo(out)
        }
        true
      } ?: false
    } catch (_: Throwable) {
      false
    } finally {
      try {
        encoder?.stop()
        encoder?.release()
      } catch (_: Throwable) {
      }
      try {
        muxer?.release()
      } catch (_: Throwable) {
      }
      tempFile.delete()
    }
  }

  private fun decodeWithMediaCodec(uri: Uri): ClipAudioBuffer? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    return try {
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
      if (trackIndex < 0 || format == null) return null

      extractor.selectTrack(trackIndex)
      val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
      var sampleRate = format.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
      var channelCount = format.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)

      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(format, null, null, 0)
      codec.start()

      val leftList = ArrayList<Float>(sampleRate * 4)
      val rightList = ArrayList<Float>(sampleRate * 4)
      val bufferInfo = MediaCodec.BufferInfo()
      var inputDone = false
      var outputDone = false
      val maxSamples = sampleRate * 180

      while (!outputDone && leftList.size < maxSamples) {
        if (!inputDone) {
          val inIdx = codec.dequeueInputBuffer(5000)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)
            if (inBuf != null) {
              val size = extractor.readSampleData(inBuf, 0)
              if (size < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }
        }

        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5000)
        when {
          outIdx >= 0 -> {
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && bufferInfo.size > 0) {
              outBuf.position(bufferInfo.offset)
              outBuf.limit(bufferInfo.offset + bufferInfo.size)
              val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
              val totalShorts = shortBuf.remaining()
              val frames = totalShorts / channelCount.coerceAtLeast(1)
              for (f in 0 until frames) {
                if (leftList.size >= maxSamples) break
                val sL = shortBuf.get() / 32768f
                val sR =
                  if (channelCount >= 2) {
                    val r = shortBuf.get() / 32768f
                    for (extra in 2 until channelCount) shortBuf.get()
                    r
                  } else {
                    sL
                  }
                leftList.add(sL)
                rightList.add(sR)
              }
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val newFmt = codec.outputFormat
            sampleRate = newFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
            channelCount = newFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
          }
        }
      }

      if (leftList.isEmpty()) null
      else ClipAudioBuffer(leftList.toFloatArray(), rightList.toFloatArray(), sampleRate)
    } catch (_: Throwable) {
      null
    } finally {
      try {
        codec?.stop()
        codec?.release()
      } catch (_: Throwable) {
      }
      try {
        extractor.release()
      } catch (_: Throwable) {
      }
    }
  }

  private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int =
    if (containsKey(key)) getInteger(key) else default

  private fun resolveDisplayName(uri: Uri): String? {
    return try {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else null
      }
    } catch (_: Throwable) {
      uri.lastPathSegment
    }
  }
}
