package com.example.audio.dsp

import com.example.audio.model.CompressorSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Stereo-linked dynamics compressor with soft-knee, attack/release envelope, makeup gain,
 * and real-time gain-reduction metering.
 */
class CompressorProcessor(private var sampleRate: Float = 48000f) {

  private var settings: CompressorSettings = CompressorSettings()
  private var envelopeDb: Float = -96f
  private var attackCoeff: Float = 0.01f
  private var releaseCoeff: Float = 0.001f

  @Volatile
  var lastGainReductionDb: Float = 0f
    private set

  init {
    recomputeTimeConstants()
  }

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      recomputeTimeConstants()
    }
  }

  fun updateSettings(newSettings: CompressorSettings) {
    if (newSettings != settings) {
      settings = newSettings
      recomputeTimeConstants()
    }
  }

  fun reset() {
    envelopeDb = -96f
    lastGainReductionDb = 0f
  }

  private fun recomputeTimeConstants() {
    val attSec = (settings.attackMs.coerceIn(0.2f, 200f) / 1000f)
    val relSec = (settings.releaseMs.coerceIn(5f, 2000f) / 1000f)
    attackCoeff = 1f - exp(-1f / (attSec * sampleRate))
    releaseCoeff = 1f - exp(-1f / (relSec * sampleRate))
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) {
      lastGainReductionDb = 0f
      return
    }

    val threshold = settings.thresholdDb.coerceIn(-60f, 0f)
    val ratio = settings.ratio.coerceIn(1f, 20f)
    val makeupLinear = dbToLinear(settings.makeupGainDb.coerceIn(0f, 24f))
    val kneeWidth = 3f
    val halfKnee = kneeWidth / 2f

    var maxGr = 0f
    for (i in 0 until frameCount) {
      val l = left[i]
      val r = right[i]
      val peak = max(abs(l), abs(r)).coerceAtLeast(1e-6f)
      val inputDb = linearToDb(peak)

      // Smooth peak detector in dB domain
      val coeff = if (inputDb > envelopeDb) attackCoeff else releaseCoeff
      envelopeDb += coeff * (inputDb - envelopeDb)

      // Soft-knee gain computer
      val overDb = envelopeDb - threshold
      val gainReductionDb =
        when {
          overDb <= -halfKnee -> 0f
          overDb >= halfKnee -> overDb * (1f - 1f / ratio)
          else -> {
            val x = overDb + halfKnee
            ((1f - 1f / ratio) * x * x) / (2f * kneeWidth)
          }
        }

      if (gainReductionDb > maxGr) {
        maxGr = gainReductionDb
      }

      val totalGain = dbToLinear(-gainReductionDb) * makeupLinear
      left[i] = l * totalGain
      right[i] = r * totalGain
    }
    lastGainReductionDb = maxGr
  }

  companion object {
    fun linearToDb(linear: Float): Float = (20f * ln(linear.coerceAtLeast(1e-6f)) / ln(10f))

    fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    /**
     * Static transfer curve output dB for UI visualizer.
     */
    fun transferOutputDb(inputDb: Float, settings: CompressorSettings): Float {
      if (!settings.enabled) return inputDb
      val threshold = settings.thresholdDb.coerceIn(-60f, 0f)
      val ratio = settings.ratio.coerceIn(1f, 20f)
      val over = inputDb - threshold
      val gr = if (over > 0f) over * (1f - 1f / ratio) else 0f
      return (inputDb - gr + settings.makeupGainDb).coerceIn(-60f, 6f)
    }
  }
}
