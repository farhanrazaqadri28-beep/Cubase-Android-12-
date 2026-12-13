package com.example.audio.dsp

import com.example.audio.model.ChorusSettings
import com.example.audio.model.DistortionSettings
import com.example.audio.model.DistortionType
import com.example.audio.model.FlangerSettings
import com.example.audio.model.HighPassFilterSettings
import com.example.audio.model.LimiterSettings
import com.example.audio.model.LowPassFilterSettings
import com.example.audio.model.NoiseGateSettings
import com.example.audio.model.PhaserSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Dedicated 2nd-order Biquad High-Pass and Low-Pass Filters.
 */
class BiquadFilterProcessor(private var sampleRate: Float = 48000f) {
  private var hpfSettings = HighPassFilterSettings(enabled = false)
  private var lpfSettings = LowPassFilterSettings(enabled = false)

  private var hb0 = 1f; private var hb1 = 0f; private var hb2 = 0f; private var ha1 = 0f; private var ha2 = 0f
  private var hx1L = 0f; private var hx2L = 0f; private var hy1L = 0f; private var hy2L = 0f
  private var hx1R = 0f; private var hx2R = 0f; private var hy1R = 0f; private var hy2R = 0f

  private var lb0 = 1f; private var lb1 = 0f; private var lb2 = 0f; private var la1 = 0f; private var la2 = 0f
  private var lx1L = 0f; private var lx2L = 0f; private var ly1L = 0f; private var ly2L = 0f
  private var lx1R = 0f; private var lx2R = 0f; private var ly1R = 0f; private var ly2R = 0f

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      recomputeHpf()
      recomputeLpf()
    }
  }

  fun updateHpf(settings: HighPassFilterSettings) {
    if (settings != hpfSettings) {
      hpfSettings = settings
      recomputeHpf()
    }
  }

  fun updateLpf(settings: LowPassFilterSettings) {
    if (settings != lpfSettings) {
      lpfSettings = settings
      recomputeLpf()
    }
  }

  fun reset() {
    hx1L = 0f; hx2L = 0f; hy1L = 0f; hy2L = 0f
    hx1R = 0f; hx2R = 0f; hy1R = 0f; hy2R = 0f
    lx1L = 0f; lx2L = 0f; ly1L = 0f; ly2L = 0f
    lx1R = 0f; lx2R = 0f; ly1R = 0f; ly2R = 0f
  }

  private fun recomputeHpf() {
    val freq = hpfSettings.cutoffHz.toDouble().coerceIn(20.0, sampleRate * 0.45)
    val q = hpfSettings.resonanceQ.toDouble().coerceIn(0.3, 8.0)
    val w = 2.0 * PI * freq / sampleRate
    val cosW = cos(w)
    val alpha = sin(w) / (2.0 * q)
    val a0 = 1.0 + alpha
    hb0 = ((1.0 + cosW) / 2.0 / a0).toFloat()
    hb1 = (-(1.0 + cosW) / a0).toFloat()
    hb2 = ((1.0 + cosW) / 2.0 / a0).toFloat()
    ha1 = (-2.0 * cosW / a0).toFloat()
    ha2 = ((1.0 - alpha) / a0).toFloat()
  }

  private fun recomputeLpf() {
    val freq = lpfSettings.cutoffHz.toDouble().coerceIn(80.0, sampleRate * 0.48)
    val q = lpfSettings.resonanceQ.toDouble().coerceIn(0.3, 8.0)
    val w = 2.0 * PI * freq / sampleRate
    val cosW = cos(w)
    val alpha = sin(w) / (2.0 * q)
    val a0 = 1.0 + alpha
    lb0 = ((1.0 - cosW) / 2.0 / a0).toFloat()
    lb1 = ((1.0 - cosW) / a0).toFloat()
    lb2 = ((1.0 - cosW) / 2.0 / a0).toFloat()
    la1 = (-2.0 * cosW / a0).toFloat()
    la2 = ((1.0 - alpha) / a0).toFloat()
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (hpfSettings.enabled) {
      for (i in 0 until frameCount) {
        val xL = left[i]
        val yL = hb0 * xL + hb1 * hx1L + hb2 * hx2L - ha1 * hy1L - ha2 * hy2L
        hx2L = hx1L; hx1L = xL; hy2L = hy1L; hy1L = if (yL.isFinite()) yL else 0f
        left[i] = hy1L

        val xR = right[i]
        val yR = hb0 * xR + hb1 * hx1R + hb2 * hx2R - ha1 * hy1R - ha2 * hy2R
        hx2R = hx1R; hx1R = xR; hy2R = hy1R; hy1R = if (yR.isFinite()) yR else 0f
        right[i] = hy1R
      }
    }
    if (lpfSettings.enabled) {
      for (i in 0 until frameCount) {
        val xL = left[i]
        val yL = lb0 * xL + lb1 * lx1L + lb2 * lx2L - la1 * ly1L - la2 * ly2L
        lx2L = lx1L; lx1L = xL; ly2L = ly1L; ly1L = if (yL.isFinite()) yL else 0f
        left[i] = ly1L

        val xR = right[i]
        val yR = lb0 * xR + lb1 * lx1R + lb2 * lx2R - la1 * ly1R - la2 * ly2R
        lx2R = lx1R; lx1R = xR; ly2R = ly1R; ly1R = if (yR.isFinite()) yR else 0f
        right[i] = ly1R
      }
    }
  }
}

/**
 * Stereo Noise Gate with Attack, Hold, Release, Threshold, and Range attenuation.
 */
class NoiseGateProcessor(private var sampleRate: Float = 48000f) {
  private var settings = NoiseGateSettings(enabled = false)
  private var envGain = 1f
  private var holdCounter = 0

  @Volatile
  var isGateOpen: Boolean = true
    private set

  fun setSampleRate(rate: Float) {
    if (rate > 0f) sampleRate = rate
  }

  fun updateSettings(newSettings: NoiseGateSettings) {
    settings = newSettings
  }

  fun reset() {
    envGain = 1f
    holdCounter = 0
    isGateOpen = true
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) {
      isGateOpen = true
      return
    }
    val threshLin = CompressorProcessor.dbToLinear(settings.thresholdDb.coerceIn(-80f, 0f))
    val rangeGain = CompressorProcessor.dbToLinear(settings.rangeDb.coerceIn(-80f, 0f))
    val attCoeff = 1f - exp(-1f / ((settings.attackMs.coerceIn(0.2f, 100f) / 1000f) * sampleRate))
    val relCoeff = 1f - exp(-1f / ((settings.releaseMs.coerceIn(10f, 1500f) / 1000f) * sampleRate))
    val holdSamples = ((settings.holdMs.coerceIn(0f, 500f) / 1000f) * sampleRate).toInt()

    var open = false
    for (i in 0 until frameCount) {
      val peak = max(abs(left[i]), abs(right[i]))
      val target =
        if (peak >= threshLin) {
          holdCounter = holdSamples
          open = true
          1f
        } else if (holdCounter > 0) {
          holdCounter--
          open = true
          1f
        } else {
          rangeGain
        }
      val coeff = if (target > envGain) attCoeff else relCoeff
      envGain += coeff * (target - envGain)
      left[i] *= envGain
      right[i] *= envGain
    }
    isGateOpen = open
  }
}

/**
 * Stereo Modulated Chorus Processor (dual quadrature LFO delay lines).
 */
class ChorusProcessor(private var sampleRate: Float = 48000f) {
  private var bufL = FloatArray((sampleRate * 0.1f).toInt().coerceAtLeast(2048))
  private var bufR = FloatArray((sampleRate * 0.1f).toInt().coerceAtLeast(2048))
  private var writeIdx = 0
  private var phase = 0.0
  private var settings = ChorusSettings(enabled = false)

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      val sz = (sampleRate * 0.1f).toInt().coerceAtLeast(2048)
      bufL = FloatArray(sz)
      bufR = FloatArray(sz)
      writeIdx = 0
    }
  }

  fun updateSettings(newSettings: ChorusSettings) {
    settings = newSettings
  }

  fun reset() {
    bufL.fill(0f)
    bufR.fill(0f)
    writeIdx = 0
    phase = 0.0
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled || settings.wetDry <= 0.001f) return
    val baseDelay = (settings.delayMs.coerceIn(2f, 35f) / 1000f) * sampleRate
    val depthSamp = (settings.depthMs.coerceIn(0.2f, 15f) / 1000f) * sampleRate
    val phaseInc = 2.0 * PI * settings.rateHz.coerceIn(0.05f, 8f) / sampleRate
    val fb = settings.feedback.coerceIn(0f, 0.7f)
    val wet = settings.wetDry.coerceIn(0f, 1f)

    for (i in 0 until frameCount) {
      val lfoL = sin(phase).toFloat()
      val lfoR = cos(phase).toFloat() // 90 deg stereo offset
      phase += phaseInc
      if (phase > 2.0 * PI) phase -= 2.0 * PI

      val dL = (baseDelay + lfoL * depthSamp).coerceIn(2f, (bufL.size - 3).toFloat())
      val dR = (baseDelay + lfoR * depthSamp).coerceIn(2f, (bufR.size - 3).toFloat())

      val tapL = readFrac(bufL, writeIdx, dL)
      val tapR = readFrac(bufR, writeIdx, dR)

      val inL = left[i]
      val inR = right[i]
      bufL[writeIdx] = inL + tapL * fb
      bufR[writeIdx] = inR + tapR * fb

      left[i] = inL * (1f - wet * 0.4f) + tapL * wet
      right[i] = inR * (1f - wet * 0.4f) + tapR * wet

      writeIdx++
      if (writeIdx >= bufL.size) writeIdx = 0
    }
  }

  private fun readFrac(buf: FloatArray, w: Int, d: Float): Float {
    val ip = floor(d).toInt()
    val f = d - ip
    var i0 = w - ip
    if (i0 < 0) i0 += buf.size
    var i1 = i0 - 1
    if (i1 < 0) i1 += buf.size
    return buf[i0] + f * (buf[i1] - buf[i0])
  }
}

/**
 * Stereo Flanger Processor (sweeping short comb delay).
 */
class FlangerProcessor(private var sampleRate: Float = 48000f) {
  private var bufL = FloatArray(2048)
  private var bufR = FloatArray(2048)
  private var writeIdx = 0
  private var phase = 0.0
  private var settings = FlangerSettings(enabled = false)

  fun setSampleRate(rate: Float) {
    if (rate > 0f) sampleRate = rate
  }

  fun updateSettings(newSettings: FlangerSettings) {
    settings = newSettings
  }

  fun reset() {
    bufL.fill(0f)
    bufR.fill(0f)
    writeIdx = 0
    phase = 0.0
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled || settings.wetDry <= 0.001f) return
    val base = (settings.manualDelayMs.coerceIn(0.3f, 8f) / 1000f) * sampleRate
    val sweep = (settings.depth.coerceIn(0f, 1f) * 0.006f) * sampleRate
    val phaseInc = 2.0 * PI * settings.rateHz.coerceIn(0.05f, 5f) / sampleRate
    val fb = settings.feedback.coerceIn(-0.88f, 0.88f)
    val wet = settings.wetDry.coerceIn(0f, 1f)

    for (i in 0 until frameCount) {
      val modL = (0.5f + 0.5f * sin(phase).toFloat())
      val modR = (0.5f + 0.5f * sin(phase + 0.7).toFloat())
      phase += phaseInc
      if (phase > 2.0 * PI) phase -= 2.0 * PI

      val dL = (base + modL * sweep).coerceIn(1f, 1800f)
      val dR = (base + modR * sweep).coerceIn(1f, 1800f)

      val tapL = readFrac(bufL, writeIdx, dL)
      val tapR = readFrac(bufR, writeIdx, dR)

      val inL = left[i]
      val inR = right[i]
      bufL[writeIdx] = (inL + tapL * fb).coerceIn(-2f, 2f)
      bufR[writeIdx] = (inR + tapR * fb).coerceIn(-2f, 2f)

      left[i] = inL * (1f - wet * 0.5f) + tapL * wet
      right[i] = inR * (1f - wet * 0.5f) + tapR * wet

      writeIdx++
      if (writeIdx >= bufL.size) writeIdx = 0
    }
  }

  private fun readFrac(buf: FloatArray, w: Int, d: Float): Float {
    val ip = floor(d).toInt()
    val f = d - ip
    var i0 = w - ip
    if (i0 < 0) i0 += buf.size
    var i1 = i0 - 1
    if (i1 < 0) i1 += buf.size
    return buf[i0] + f * (buf[i1] - buf[i0])
  }
}

/**
 * 4-Stage Stereo All-Pass Phaser Processor.
 */
class PhaserProcessor(private var sampleRate: Float = 48000f) {
  private val apL = FloatArray(4)
  private val apR = FloatArray(4)
  private var prevOutL = 0f
  private var prevOutR = 0f
  private var phase = 0.0
  private var settings = PhaserSettings(enabled = false)

  fun setSampleRate(rate: Float) {
    if (rate > 0f) sampleRate = rate
  }

  fun updateSettings(newSettings: PhaserSettings) {
    settings = newSettings
  }

  fun reset() {
    apL.fill(0f)
    apR.fill(0f)
    prevOutL = 0f
    prevOutR = 0f
    phase = 0.0
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled || settings.wetDry <= 0.001f) return
    val phaseInc = 2.0 * PI * settings.rateHz.coerceIn(0.05f, 6f) / sampleRate
    val center = settings.centerFreqHz.coerceIn(150f, 4500f)
    val depth = settings.depth.coerceIn(0f, 1f)
    val fb = settings.feedback.coerceIn(0f, 0.85f)
    val wet = settings.wetDry.coerceIn(0f, 1f)

    for (i in 0 until frameCount) {
      val lfoL = (0.5f + 0.5f * sin(phase).toFloat())
      val lfoR = (0.5f + 0.5f * cos(phase).toFloat())
      phase += phaseInc
      if (phase > 2.0 * PI) phase -= 2.0 * PI

      val freqL = (center * (0.35f + lfoL * depth * 2.5f)).coerceIn(80f, sampleRate * 0.42f)
      val freqR = (center * (0.35f + lfoR * depth * 2.5f)).coerceIn(80f, sampleRate * 0.42f)

      val aL = ((1.0 - PI * freqL / sampleRate) / (1.0 + PI * freqL / sampleRate)).toFloat()
      val aR = ((1.0 - PI * freqR / sampleRate) / (1.0 + PI * freqR / sampleRate)).toFloat()

      val inL = left[i]
      val inR = right[i]
      var yL = inL + prevOutL * fb
      var yR = inR + prevOutR * fb

      for (s in 0 until 4) {
        val out = -aL * yL + apL[s]
        apL[s] = yL + aL * out
        yL = out

        val outR = -aR * yR + apR[s]
        apR[s] = yR + aR * outR
        yR = outR
      }
      prevOutL = yL.coerceIn(-1.5f, 1.5f)
      prevOutR = yR.coerceIn(-1.5f, 1.5f)

      left[i] = inL * (1f - wet * 0.5f) + yL * wet
      right[i] = inR * (1f - wet * 0.5f) + yR * wet
    }
  }
}

/**
 * Tube / Tape / Fuzz Distortion Waveshaper with Pre-Drive & Tone Filter.
 */
class DistortionProcessor(private var sampleRate: Float = 48000f) {
  private var settings = DistortionSettings(enabled = false)
  private var toneL = 0f
  private var toneR = 0f

  fun setSampleRate(rate: Float) {
    if (rate > 0f) sampleRate = rate
  }

  fun updateSettings(newSettings: DistortionSettings) {
    settings = newSettings
  }

  fun reset() {
    toneL = 0f
    toneR = 0f
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) return
    val preGain = 1f + settings.drive.coerceIn(0f, 1f) * 18f
    val outGain = 10f.pow(settings.outputGainDb.coerceIn(-18f, 12f) / 20f)
    val wet = settings.wetDry.coerceIn(0f, 1f)
    val lpCoeff = exp((-2.0 * PI * settings.toneHz.coerceIn(600f, sampleRate * 0.45f) / sampleRate)).toFloat()
    val lpMix = 1f - lpCoeff

    for (i in 0 until frameCount) {
      val dryL = left[i]
      val dryR = right[i]
      val drivenL = dryL * preGain
      val drivenR = dryR * preGain

      val shapedL =
        when (settings.type) {
          DistortionType.WARM_TAPE -> tanh((drivenL * 0.85).toDouble()).toFloat()
          DistortionType.OVERDRIVE -> tanh((drivenL * 1.4).toDouble()).toFloat() * 0.9f
          DistortionType.FUZZ_CLIP -> drivenL.coerceIn(-0.75f, 0.75f) * 1.15f
        }
      val shapedR =
        when (settings.type) {
          DistortionType.WARM_TAPE -> tanh((drivenR * 0.85).toDouble()).toFloat()
          DistortionType.OVERDRIVE -> tanh((drivenR * 1.4).toDouble()).toFloat() * 0.9f
          DistortionType.FUZZ_CLIP -> drivenR.coerceIn(-0.75f, 0.75f) * 1.15f
        }

      toneL += lpMix * (shapedL - toneL)
      toneR += lpMix * (shapedR - toneR)

      left[i] = (dryL * (1f - wet) + toneL * wet) * outGain
      right[i] = (dryR * (1f - wet) + toneR * wet) * outGain
    }
  }
}

/**
 * Stereo Brickwall Peak Limiter with Drive, Ceiling dB, Release, and Gain Reduction telemetry.
 */
class LimiterProcessor(private var sampleRate: Float = 48000f) {
  private var settings = LimiterSettings(enabled = false)
  private var gainEnv = 1f

  @Volatile
  var lastGainReductionDb: Float = 0f
    private set

  fun setSampleRate(rate: Float) {
    if (rate > 0f) sampleRate = rate
  }

  fun updateSettings(newSettings: LimiterSettings) {
    settings = newSettings
  }

  fun reset() {
    gainEnv = 1f
    lastGainReductionDb = 0f
  }

  fun processBuffer(left: FloatArray, right: FloatArray, frameCount: Int) {
    if (!settings.enabled) {
      lastGainReductionDb = 0f
      return
    }
    val drive = CompressorProcessor.dbToLinear(settings.driveDb.coerceIn(0f, 18f))
    val ceiling = CompressorProcessor.dbToLinear(settings.ceilingDb.coerceIn(-12f, 0f))
    val relCoeff = 1f - exp(-1f / ((settings.releaseMs.coerceIn(5f, 500f) / 1000f) * sampleRate))

    var minGain = 1f
    for (i in 0 until frameCount) {
      val sL = left[i] * drive
      val sR = right[i] * drive
      val peak = max(abs(sL), abs(sR))
      val neededGain = if (peak > ceiling && peak > 1e-6f) (ceiling / peak) else 1f
      if (neededGain < gainEnv) {
        gainEnv = neededGain
      } else {
        gainEnv += relCoeff * (neededGain - gainEnv)
      }
      if (gainEnv < minGain) minGain = gainEnv
      left[i] = (sL * gainEnv).coerceIn(-ceiling, ceiling)
      right[i] = (sR * gainEnv).coerceIn(-ceiling, ceiling)
    }
    lastGainReductionDb = if (minGain < 0.999f) -CompressorProcessor.linearToDb(minGain) else 0f
  }
}
