package com.example.audio.dsp

import com.example.audio.model.ReverbSettings
import kotlin.math.roundToInt

/**
 * Schroeder / Freeverb-inspired stereo algorithmic reverb with pre-delay, room size,
 * high-frequency damping, stereo width, and wet/dry mix.
 */
class StereoReverbProcessor(private var sampleRate: Float = 48000f) {

  private class CombFilter(size: Int) {
    private var buffer = FloatArray(size.coerceAtLeast(1))
    private var index = 0
    private var filterStore = 0f

    fun resize(newSize: Int) {
      val s = newSize.coerceAtLeast(1)
      if (buffer.size != s) {
        buffer = FloatArray(s)
        index = 0
        filterStore = 0f
      }
    }

    fun clear() {
      buffer.fill(0f)
      filterStore = 0f
    }

    fun process(input: Float, feedback: Float, damp1: Float, damp2: Float): Float {
      val output = buffer[index]
      filterStore = output * damp2 + filterStore * damp1
      buffer[index] = input + filterStore * feedback
      index++
      if (index >= buffer.size) index = 0
      return output
    }
  }

  private class AllpassFilter(size: Int) {
    private var buffer = FloatArray(size.coerceAtLeast(1))
    private var index = 0

    fun resize(newSize: Int) {
      val s = newSize.coerceAtLeast(1)
      if (buffer.size != s) {
        buffer = FloatArray(s)
        index = 0
      }
    }

    fun clear() {
      buffer.fill(0f)
    }

    fun process(input: Float): Float {
      val bufOut = buffer[index]
      val output = -input + bufOut
      buffer[index] = input + bufOut * 0.5f
      index++
      if (index >= buffer.size) index = 0
      return output
    }
  }

  private val baseCombTunings = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
  private val baseAllpassTunings = intArrayOf(556, 441, 341, 225)
  private val stereoSpread = 23

  private val combsL = Array(8) { i -> CombFilter(scaleLength(baseCombTunings[i])) }
  private val combsR = Array(8) { i -> CombFilter(scaleLength(baseCombTunings[i] + stereoSpread)) }
  private val allpassL = Array(4) { i -> AllpassFilter(scaleLength(baseAllpassTunings[i])) }
  private val allpassR = Array(4) { i -> AllpassFilter(scaleLength(baseAllpassTunings[i] + stereoSpread)) }

  private var preDelayL = FloatArray(4800)
  private var preDelayR = FloatArray(4800)
  private var preDelayIdx = 0

  private var settings: ReverbSettings = ReverbSettings()

  private fun scaleLength(base44100: Int): Int =
    ((base44100.toFloat() / 44100f) * sampleRate).roundToInt().coerceAtLeast(8)

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      for (i in combsL.indices) {
        combsL[i].resize(scaleLength(baseCombTunings[i]))
        combsR[i].resize(scaleLength(baseCombTunings[i] + stereoSpread))
      }
      for (i in allpassL.indices) {
        allpassL[i].resize(scaleLength(baseAllpassTunings[i]))
        allpassR[i].resize(scaleLength(baseAllpassTunings[i] + stereoSpread))
      }
      val maxPreSamples = (sampleRate * 0.12f).roundToInt().coerceAtLeast(64)
      preDelayL = FloatArray(maxPreSamples)
      preDelayR = FloatArray(maxPreSamples)
      preDelayIdx = 0
    }
  }

  fun updateSettings(newSettings: ReverbSettings) {
    settings = newSettings
  }

  fun reset() {
    combsL.forEach { it.clear() }
    combsR.forEach { it.clear() }
    allpassL.forEach { it.clear() }
    allpassR.forEach { it.clear() }
    preDelayL.fill(0f)
    preDelayR.fill(0f)
    preDelayIdx = 0
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled || settings.wetDry <= 0.001f) return

    val roomFeedback = 0.70f + settings.roomSize.coerceIn(0f, 1f) * 0.28f
    val damp1 = settings.damping.coerceIn(0f, 1f) * 0.45f
    val damp2 = 1f - damp1
    val wet = settings.wetDry.coerceIn(0f, 1f)
    val dry = 1f - wet * 0.5f
    val width = settings.stereoWidth.coerceIn(0f, 1.5f)
    val wet1 = wet * (width / 2f + 0.5f)
    val wet2 = wet * ((1f - width) / 2f)

    val preDelaySamples =
      ((settings.preDelayMs.coerceIn(0f, 100f) / 1000f) * sampleRate)
        .roundToInt()
        .coerceIn(0, preDelayL.size - 1)

    for (i in 0 until frameCount) {
      val dryL = left[i]
      val dryR = right[i]
      val monoIn = (dryL + dryR) * 0.015f

      preDelayL[preDelayIdx] = monoIn
      preDelayR[preDelayIdx] = monoIn
      val readIdx = (preDelayIdx - preDelaySamples + preDelayL.size) % preDelayL.size
      val delayedInL = preDelayL[readIdx]
      val delayedInR = preDelayR[readIdx]
      preDelayIdx = (preDelayIdx + 1) % preDelayL.size

      var outL = 0f
      var outR = 0f
      for (c in 0 until 8) {
        outL += combsL[c].process(delayedInL, roomFeedback, damp1, damp2)
        outR += combsR[c].process(delayedInR, roomFeedback, damp1, damp2)
      }

      for (a in 0 until 4) {
        outL = allpassL[a].process(outL)
        outR = allpassR[a].process(outR)
      }

      left[i] = dryL * dry + outL * wet1 + outR * wet2
      right[i] = dryR * dry + outR * wet1 + outL * wet2
    }
  }
}
