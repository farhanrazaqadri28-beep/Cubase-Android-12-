package com.example.audio.dsp

import com.example.audio.model.DualEchoSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Dedicated Dual Echo Plugin.
 * Two independent echo delay lines (Delay 1 and Delay 2) with independent Time, Feedback,
 * Left/Right stereo placement pan, Stereo Width, and Wet/Dry mix.
 */
class DualEchoProcessor(private var sampleRate: Float = 48000f) {

  private val maxDelaySeconds = 2.5f
  private var bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
  private var delayBuffer1 = FloatArray(bufferSize)
  private var delayBuffer2 = FloatArray(bufferSize)
  private var writeIndex = 0

  private var settings = DualEchoSettings(enabled = false)
  private var hasProcessedAudio = false

  private var smoothedTime1 = 0f
  private var smoothedTime2 = 0f
  private var smoothedFb1 = 0.42f
  private var smoothedFb2 = 0.50f
  private var smoothedPan1 = -0.75f
  private var smoothedPan2 = 0.75f
  private var smoothedMix = 0.35f
  private var smoothedWidth = 1.25f

  init {
    snapSmoothed()
  }

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
      delayBuffer1 = FloatArray(bufferSize)
      delayBuffer2 = FloatArray(bufferSize)
      writeIndex = 0
      hasProcessedAudio = false
      snapSmoothed()
    }
  }

  fun updateSettings(newSettings: DualEchoSettings) {
    settings = newSettings
    if (!hasProcessedAudio) snapSmoothed()
  }

  fun reset() {
    delayBuffer1.fill(0f)
    delayBuffer2.fill(0f)
    writeIndex = 0
    hasProcessedAudio = false
    snapSmoothed()
  }

  private fun snapSmoothed() {
    val maxS = (bufferSize - 4).toFloat()
    smoothedTime1 = ((settings.delay1TimeMs.coerceIn(1f, 2000f) / 1000f) * sampleRate).coerceIn(1f, maxS)
    smoothedTime2 = ((settings.delay2TimeMs.coerceIn(1f, 2000f) / 1000f) * sampleRate).coerceIn(1f, maxS)
    smoothedFb1 = settings.delay1Feedback.coerceIn(0f, 0.95f)
    smoothedFb2 = settings.delay2Feedback.coerceIn(0f, 0.95f)
    smoothedPan1 = settings.delay1Pan.coerceIn(-1f, 1f)
    smoothedPan2 = settings.delay2Pan.coerceIn(-1f, 1f)
    smoothedMix = settings.wetDryMix.coerceIn(0f, 1f)
    smoothedWidth = settings.stereoWidth.coerceIn(0f, 2.0f)
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) return
    if (!hasProcessedAudio) {
      snapSmoothed()
      hasProcessedAudio = true
    }

    val maxS = (bufferSize - 4).toFloat()
    val t1 = ((settings.delay1TimeMs.coerceIn(1f, 2000f) / 1000f) * sampleRate).coerceIn(1f, maxS)
    val t2 = ((settings.delay2TimeMs.coerceIn(1f, 2000f) / 1000f) * sampleRate).coerceIn(1f, maxS)
    val f1 = settings.delay1Feedback.coerceIn(0f, 0.95f)
    val f2 = settings.delay2Feedback.coerceIn(0f, 0.95f)
    val p1 = settings.delay1Pan.coerceIn(-1f, 1f)
    val p2 = settings.delay2Pan.coerceIn(-1f, 1f)
    val mix = settings.wetDryMix.coerceIn(0f, 1f)
    val width = settings.stereoWidth.coerceIn(0f, 2.0f)

    for (i in 0 until frameCount) {
      smoothedTime1 += 0.0025f * (t1 - smoothedTime1)
      smoothedTime2 += 0.0025f * (t2 - smoothedTime2)
      smoothedFb1 += 0.006f * (f1 - smoothedFb1)
      smoothedFb2 += 0.006f * (f2 - smoothedFb2)
      smoothedPan1 += 0.006f * (p1 - smoothedPan1)
      smoothedPan2 += 0.006f * (p2 - smoothedPan2)
      smoothedMix += 0.006f * (mix - smoothedMix)
      smoothedWidth += 0.006f * (width - smoothedWidth)

      val inL = left[i]
      val inR = right[i]
      val mono = (inL + inR) * 0.5f

      val tap1 = readFractional(delayBuffer1, writeIndex, smoothedTime1)
      val tap2 = readFractional(delayBuffer2, writeIndex, smoothedTime2)

      delayBuffer1[writeIndex] = softClip(mono + tap1 * smoothedFb1)
      delayBuffer2[writeIndex] = softClip(mono + tap2 * smoothedFb2)

      // Equal-power stereo placement for Echo 1 & Echo 2
      val norm1 = ((smoothedPan1 + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
      val norm2 = ((smoothedPan2 + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
      val rawWetL = tap1 * cos(norm1) + tap2 * cos(norm2)
      val rawWetR = tap1 * sin(norm1) + tap2 * sin(norm2)

      // Mid/Side Stereo Width
      val mid = (rawWetL + rawWetR) * 0.5f
      val side = (rawWetL - rawWetR) * 0.5f * smoothedWidth
      val wideL = mid + side
      val wideR = mid - side

      val dryAmt = 1f - smoothedMix * 0.5f
      left[i] = inL * dryAmt + wideL * smoothedMix
      right[i] = inR * dryAmt + wideR * smoothedMix

      writeIndex++
      if (writeIndex >= bufferSize) writeIndex = 0
    }
  }

  private fun readFractional(buffer: FloatArray, writeIdx: Int, delaySamples: Float): Float {
    val intPart = floor(delaySamples).toInt()
    val frac = delaySamples - intPart
    var idx0 = writeIdx - intPart
    while (idx0 < 0) idx0 += buffer.size
    var idx1 = idx0 - 1
    if (idx1 < 0) idx1 += buffer.size
    return buffer[idx0] + frac * (buffer[idx1] - buffer[idx0])
  }

  private fun softClip(x: Float): Float =
    if (abs(x) <= 1.0f) x else x / (1f + abs(x) * 0.25f)
}
