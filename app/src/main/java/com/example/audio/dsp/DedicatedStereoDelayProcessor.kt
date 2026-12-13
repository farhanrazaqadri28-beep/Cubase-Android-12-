package com.example.audio.dsp

import com.example.audio.model.StereoDelayPluginSettings
import kotlin.math.abs
import kotlin.math.floor

/**
 * Dedicated Stereo Delay Plugin.
 * Independent Left and Right delay channels with BPM sync, independent L/R feedback,
 * stereo balance control, and wet/dry mix.
 */
class DedicatedStereoDelayProcessor(private var sampleRate: Float = 48000f) {

  private val maxDelaySeconds = 2.5f
  private var bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
  private var delayBufferL = FloatArray(bufferSize)
  private var delayBufferR = FloatArray(bufferSize)
  private var writeIndex = 0

  private var settings = StereoDelayPluginSettings(enabled = false)
  private var bpm = 120f
  private var hasProcessedAudio = false

  private var smoothedTimeL = 0f
  private var smoothedTimeR = 0f
  private var smoothedFbL = 0.40f
  private var smoothedFbR = 0.45f
  private var smoothedBalance = 0f
  private var smoothedMix = 0.30f

  init {
    snapSmoothed()
  }

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
      delayBufferL = FloatArray(bufferSize)
      delayBufferR = FloatArray(bufferSize)
      writeIndex = 0
      hasProcessedAudio = false
      snapSmoothed()
    }
  }

  fun updateSettings(newSettings: StereoDelayPluginSettings, projectBpm: Float) {
    settings = newSettings
    bpm = projectBpm.coerceIn(40f, 240f)
    if (!hasProcessedAudio) snapSmoothed()
  }

  fun reset() {
    delayBufferL.fill(0f)
    delayBufferR.fill(0f)
    writeIndex = 0
    hasProcessedAudio = false
    snapSmoothed()
  }

  private fun snapSmoothed() {
    val maxS = (bufferSize - 4).toFloat()
    smoothedTimeL = ((settings.effectiveLeftMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxS)
    smoothedTimeR = ((settings.effectiveRightMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxS)
    smoothedFbL = settings.leftFeedback.coerceIn(0f, 0.95f)
    smoothedFbR = settings.rightFeedback.coerceIn(0f, 0.95f)
    smoothedBalance = settings.stereoBalance.coerceIn(-1f, 1f)
    smoothedMix = settings.wetDryMix.coerceIn(0f, 1f)
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) return
    if (!hasProcessedAudio) {
      snapSmoothed()
      hasProcessedAudio = true
    }

    val maxS = (bufferSize - 4).toFloat()
    val tL = ((settings.effectiveLeftMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxS)
    val tR = ((settings.effectiveRightMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxS)
    val fbL = settings.leftFeedback.coerceIn(0f, 0.95f)
    val fbR = settings.rightFeedback.coerceIn(0f, 0.95f)
    val bal = settings.stereoBalance.coerceIn(-1f, 1f)
    val mix = settings.wetDryMix.coerceIn(0f, 1f)

    for (i in 0 until frameCount) {
      smoothedTimeL += 0.0025f * (tL - smoothedTimeL)
      smoothedTimeR += 0.0025f * (tR - smoothedTimeR)
      smoothedFbL += 0.006f * (fbL - smoothedFbL)
      smoothedFbR += 0.006f * (fbR - smoothedFbR)
      smoothedBalance += 0.006f * (bal - smoothedBalance)
      smoothedMix += 0.006f * (mix - smoothedMix)

      val inL = left[i]
      val inR = right[i]

      val tapL = readFractional(delayBufferL, writeIndex, smoothedTimeL)
      val tapR = readFractional(delayBufferR, writeIndex, smoothedTimeR)

      delayBufferL[writeIndex] = softClip(inL + tapL * smoothedFbL)
      delayBufferR[writeIndex] = softClip(inR + tapR * smoothedFbR)

      val balGainL = if (smoothedBalance > 0f) 1f - smoothedBalance else 1f
      val balGainR = if (smoothedBalance < 0f) 1f + smoothedBalance else 1f

      val dryAmt = 1f - smoothedMix * 0.5f
      left[i] = inL * dryAmt + tapL * balGainL * smoothedMix
      right[i] = inR * dryAmt + tapR * balGainR * smoothedMix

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
