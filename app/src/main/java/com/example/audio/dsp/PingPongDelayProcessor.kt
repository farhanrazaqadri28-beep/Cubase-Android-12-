package com.example.audio.dsp

import com.example.audio.model.PingPongDelaySettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow

/**
 * Dedicated Stereo Ping Pong Delay DSP Plugin.
 *
 * Audio Behavior:
 * - Sums/takes input scaled by Input Gain and injects into Left delay line.
 * - First echo emerges strictly on the Left channel after DelayTimeL.
 * - Left tap feeds Right delay line -> second echo emerges on the Right channel after DelayTimeR.
 * - Following echoes alternate strictly Left <-> Right <-> Left <-> Right controlled by Feedback.
 * - Wet Level, Dry Level, Mix, Mid/Side Stereo Width, Output Gain, and smooth parameter ramping.
 */
class PingPongDelayProcessor(private var sampleRate: Float = 48000f) {

  private val maxDelaySeconds = 2.5f
  private var bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
  private var delayBufferL = FloatArray(bufferSize)
  private var delayBufferR = FloatArray(bufferSize)
  private var writeIndex = 0

  private var settings = PingPongDelaySettings(enabled = false)
  private var bpm = 120f
  private var hasProcessedAudio = false

  // Smoothed parameters for click-free real-time automation
  private var smoothedSamplesL = 0f
  private var smoothedSamplesR = 0f
  private var smoothedFeedback = 0.48f
  private var smoothedWetLevel = 1.0f
  private var smoothedDryLevel = 1.0f
  private var smoothedMix = 0.35f
  private var smoothedWidth = 1.35f
  private var smoothedInputGain = 1.0f
  private var smoothedOutputGain = 1.0f

  private var lpStateL = 0f
  private var lpStateR = 0f

  init {
    snapSmoothedParameters()
  }

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      bufferSize = (sampleRate * maxDelaySeconds).toInt().coerceAtLeast(4096)
      delayBufferL = FloatArray(bufferSize)
      delayBufferR = FloatArray(bufferSize)
      writeIndex = 0
      lpStateL = 0f
      lpStateR = 0f
      hasProcessedAudio = false
      snapSmoothedParameters()
    }
  }

  fun updateSettings(newSettings: PingPongDelaySettings, projectBpm: Float) {
    settings = newSettings
    bpm = projectBpm.coerceIn(40f, 240f)
    if (!hasProcessedAudio) {
      snapSmoothedParameters()
    }
  }

  fun reset() {
    delayBufferL.fill(0f)
    delayBufferR.fill(0f)
    writeIndex = 0
    lpStateL = 0f
    lpStateR = 0f
    hasProcessedAudio = false
    snapSmoothedParameters()
  }

  private fun snapSmoothedParameters() {
    val maxSamples = (bufferSize - 4).toFloat()
    smoothedSamplesL = ((settings.effectiveLeftMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxSamples)
    smoothedSamplesR = ((settings.effectiveRightMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxSamples)
    smoothedFeedback = settings.feedback.coerceIn(0f, 0.95f)
    smoothedWetLevel = settings.wetLevel.coerceIn(0f, 1.5f)
    smoothedDryLevel = settings.dryLevel.coerceIn(0f, 1.5f)
    smoothedMix = settings.mix.coerceIn(0f, 1f)
    smoothedWidth = settings.stereoWidth.coerceIn(0f, 2.0f)
    smoothedInputGain = dbToGain(settings.inputGainDb)
    smoothedOutputGain = dbToGain(settings.outputGainDb)
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) return
    if (!hasProcessedAudio) {
      snapSmoothedParameters()
      hasProcessedAudio = true
    }

    val maxSamples = (bufferSize - 4).toFloat()
    val targetL = ((settings.effectiveLeftMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxSamples)
    val targetR = ((settings.effectiveRightMs(bpm) / 1000f) * sampleRate).coerceIn(1f, maxSamples)
    val targetFb = settings.feedback.coerceIn(0f, 0.95f)
    val targetWet = settings.wetLevel.coerceIn(0f, 1.5f)
    val targetDry = settings.dryLevel.coerceIn(0f, 1.5f)
    val targetMix = settings.mix.coerceIn(0f, 1f)
    val targetWidth = settings.stereoWidth.coerceIn(0f, 2.0f)
    val targetInGain = dbToGain(settings.inputGainDb)
    val targetOutGain = dbToGain(settings.outputGainDb)

    val cutoffHz = settings.highCutHz.coerceIn(500f, sampleRate * 0.45f)
    val lpCoeff = exp((-2.0 * PI * cutoffHz / sampleRate)).toFloat()
    val lpMix = 1f - lpCoeff
    val timeSmooth = 0.0025f
    val paramSmooth = 0.006f

    for (i in 0 until frameCount) {
      smoothedSamplesL += timeSmooth * (targetL - smoothedSamplesL)
      smoothedSamplesR += timeSmooth * (targetR - smoothedSamplesR)
      smoothedFeedback += paramSmooth * (targetFb - smoothedFeedback)
      smoothedWetLevel += paramSmooth * (targetWet - smoothedWetLevel)
      smoothedDryLevel += paramSmooth * (targetDry - smoothedDryLevel)
      smoothedMix += paramSmooth * (targetMix - smoothedMix)
      smoothedWidth += paramSmooth * (targetWidth - smoothedWidth)
      smoothedInputGain += paramSmooth * (targetInGain - smoothedInputGain)
      smoothedOutputGain += paramSmooth * (targetOutGain - smoothedOutputGain)

      val dryInL = left[i]
      val dryInR = right[i]

      val tapL = readFractional(delayBufferL, writeIndex, smoothedSamplesL)
      val tapR = readFractional(delayBufferR, writeIndex, smoothedSamplesR)

      lpStateL += lpMix * (tapL - lpStateL)
      lpStateR += lpMix * (tapR - lpStateR)

      // Ping-Pong Cross-Feedback Topology:
      // Mono-summed input enters Left delay line first -> 1st echo on Left -> feeds Right delay line -> 2nd echo on Right -> feeds back to Left!
      val monoInput = ((dryInL + dryInR) * 0.5f) * smoothedInputGain
      delayBufferL[writeIndex] = softClip(monoInput + lpStateR * smoothedFeedback)
      delayBufferR[writeIndex] = softClip(lpStateL * smoothedFeedback)

      // Apply Mid/Side stereo width to wet signal
      val mid = (tapL + tapR) * 0.5f
      val side = (tapL - tapR) * 0.5f * smoothedWidth
      val wetL = (mid + side) * smoothedWetLevel
      val wetR = (mid - side) * smoothedWetLevel

      val dryL = dryInL * smoothedDryLevel
      val dryR = dryInR * smoothedDryLevel

      val outL = dryL * (1f - smoothedMix * 0.5f) + wetL * smoothedMix
      val outR = dryR * (1f - smoothedMix * 0.5f) + wetR * smoothedMix

      left[i] = outL * smoothedOutputGain
      right[i] = outR * smoothedOutputGain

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

  private fun softClip(x: Float): Float {
    if (x > 1.5f) return 1.0f
    if (x < -1.5f) return -1.0f
    return x / (1f + abs(x) * 0.25f)
  }

  private fun dbToGain(db: Float): Float = 10f.pow(db.coerceIn(-24f, 24f) / 20f)
}
