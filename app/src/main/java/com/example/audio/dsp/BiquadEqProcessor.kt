package com.example.audio.dsp

import com.example.audio.model.EqBand
import com.example.audio.model.EqBandType
import com.example.audio.model.EqSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time stereo 4-band parametric EQ built with Audio EQ Cookbook biquad IIR filters.
 */
class BiquadEqProcessor(private var sampleRate: Float = 48000f) {

  private class BiquadState {
    var b0 = 1f
    var b1 = 0f
    var b2 = 0f
    var a1 = 0f
    var a2 = 0f

    var x1L = 0f
    var x2L = 0f
    var y1L = 0f
    var y2L = 0f

    var x1R = 0f
    var x2R = 0f
    var y1R = 0f
    var y2R = 0f

    fun resetMemory() {
      x1L = 0f
      x2L = 0f
      y1L = 0f
      y2L = 0f
      x1R = 0f
      x2R = 0f
      y1R = 0f
      y2R = 0f
    }

    fun processLeft(x: Float): Float {
      val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
      x2L = x1L
      x1L = x
      y2L = y1L
      y1L = if (y.isFinite()) y else 0f
      return y1L
    }

    fun processRight(x: Float): Float {
      val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
      x2R = x1R
      x1R = x
      y2R = y1R
      y1R = if (y.isFinite()) y else 0f
      return y1R
    }
  }

  private val bands = Array(4) { BiquadState() }
  private var settings: EqSettings = EqSettings()

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      recomputeCoefficients()
    }
  }

  fun updateSettings(newSettings: EqSettings) {
    if (newSettings != settings) {
      settings = newSettings
      recomputeCoefficients()
    }
  }

  fun reset() {
    bands.forEach { it.resetMemory() }
  }

  private fun recomputeCoefficients() {
    val list = settings.bands
    for (i in 0 until minOf(4, list.size)) {
      val band = list[i]
      val coeffs = computeCoefficients(band, sampleRate)
      bands[i].b0 = coeffs.b0
      bands[i].b1 = coeffs.b1
      bands[i].b2 = coeffs.b2
      bands[i].a1 = coeffs.a1
      bands[i].a2 = coeffs.a2
    }
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) return
    val activeBands = settings.bands
    for (b in 0 until minOf(4, activeBands.size)) {
      if (!activeBands[b].enabled || kotlin.math.abs(activeBands[b].gainDb) < 0.01f) continue
      val filter = bands[b]
      for (i in 0 until frameCount) {
        left[i] = filter.processLeft(left[i])
        right[i] = filter.processRight(right[i])
      }
    }
  }

  data class BiquadCoeffs(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float)

  companion object {
    fun computeCoefficients(band: EqBand, sampleRate: Float): BiquadCoeffs {
      val sr = sampleRate.coerceAtLeast(8000f).toDouble()
      val freq = band.frequencyHz.toDouble().coerceIn(20.0, sr * 0.45)
      val q = band.q.toDouble().coerceIn(0.2, 12.0)
      val gainDb = band.gainDb.toDouble().coerceIn(-24.0, 24.0)

      val aAmp = 10.0.pow(gainDb / 40.0)
      val omega = 2.0 * PI * freq / sr
      val sinW = sin(omega)
      val cosW = cos(omega)
      val alpha = sinW / (2.0 * q)

      var b0: Double
      var b1: Double
      var b2: Double
      var a0: Double
      var a1: Double
      var a2: Double

      when (band.type) {
        EqBandType.PEAKING -> {
          b0 = 1.0 + alpha * aAmp
          b1 = -2.0 * cosW
          b2 = 1.0 - alpha * aAmp
          a0 = 1.0 + alpha / aAmp
          a1 = -2.0 * cosW
          a2 = 1.0 - alpha / aAmp
        }
        EqBandType.LOW_SHELF -> {
          val beta = sqrt(aAmp) / q
          b0 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW + beta * sinW)
          b1 = 2.0 * aAmp * ((aAmp - 1.0) - (aAmp + 1.0) * cosW)
          b2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW - beta * sinW)
          a0 = (aAmp + 1.0) + (aAmp - 1.0) * cosW + beta * sinW
          a1 = -2.0 * ((aAmp - 1.0) + (aAmp + 1.0) * cosW)
          a2 = (aAmp + 1.0) + (aAmp - 1.0) * cosW - beta * sinW
        }
        EqBandType.HIGH_SHELF -> {
          val beta = sqrt(aAmp) / q
          b0 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW + beta * sinW)
          b1 = -2.0 * aAmp * ((aAmp - 1.0) + (aAmp + 1.0) * cosW)
          b2 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW - beta * sinW)
          a0 = (aAmp + 1.0) - (aAmp - 1.0) * cosW + beta * sinW
          a1 = 2.0 * ((aAmp - 1.0) - (aAmp + 1.0) * cosW)
          a2 = (aAmp + 1.0) - (aAmp - 1.0) * cosW - beta * sinW
        }
      }

      return BiquadCoeffs(
        b0 = (b0 / a0).toFloat(),
        b1 = (b1 / a0).toFloat(),
        b2 = (b2 / a0).toFloat(),
        a1 = (a1 / a0).toFloat(),
        a2 = (a2 / a0).toFloat(),
      )
    }

    /**
     * Exact analytical magnitude response in dB at [freqHz] for rendering the EQ curve graph.
     */
    fun magnitudeResponseDb(settings: EqSettings, freqHz: Float, sampleRate: Float = 48000f): Float {
      if (!settings.enabled) return 0f
      val omega = 2.0 * PI * freqHz.toDouble().coerceIn(10.0, sampleRate * 0.49) / sampleRate
      val cosW = cos(omega)
      val cos2W = cos(2.0 * omega)
      val sinW = sin(omega)
      val sin2W = sin(2.0 * omega)

      var totalMagSq = 1.0
      for (band in settings.bands) {
        if (!band.enabled || kotlin.math.abs(band.gainDb) < 0.01f) continue
        val c = computeCoefficients(band, sampleRate)
        val numRe = c.b0 + c.b1 * cosW + c.b2 * cos2W
        val numIm = -(c.b1 * sinW + c.b2 * sin2W)
        val denRe = 1.0 + c.a1 * cosW + c.a2 * cos2W
        val denIm = -(c.a1 * sinW + c.a2 * sin2W)
        val numSq = numRe * numRe + numIm * numIm
        val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
        totalMagSq *= (numSq / denSq)
      }
      val db = 10.0 * (ln(totalMagSq.coerceAtLeast(1e-12)) / ln(10.0))
      return db.toFloat().coerceIn(-24f, 24f)
    }
  }
}
