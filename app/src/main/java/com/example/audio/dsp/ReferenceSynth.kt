package com.example.audio.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time / offline DSP synthesizer for generating clean musical reference clips
 * (Synth Pluck Arp, Drum Groove, Warm Analog Pad) directly into stereo PCM float arrays.
 */
object ReferenceSynth {

  enum class SynthPatch(val label: String) {
    PLUCK_ARP("Pluck Arp (Delay Test)"),
    DRUM_GROOVE("Drum Groove (4 Bars)"),
    WARM_PAD("Warm Stereo Pad"),
  }

  data class StereoAudioBuffer(
    val left: FloatArray,
    val right: FloatArray,
    val sampleRate: Int,
  )

  fun synthesize(patch: SynthPatch, bpm: Float, sampleRate: Int, bars: Int = 4): StereoAudioBuffer {
    val beatSec = 60.0 / bpm.coerceIn(40f, 240f)
    val totalSamples = (bars * 4 * beatSec * sampleRate).toInt().coerceAtLeast(sampleRate)
    val left = FloatArray(totalSamples)
    val right = FloatArray(totalSamples)

    when (patch) {
      SynthPatch.PLUCK_ARP -> generatePluckArp(left, right, sampleRate, beatSec)
      SynthPatch.DRUM_GROOVE -> generateDrumGroove(left, right, sampleRate, beatSec)
      SynthPatch.WARM_PAD -> generateWarmPad(left, right, sampleRate, beatSec)
    }
    return StereoAudioBuffer(left, right, sampleRate)
  }

  private fun generatePluckArp(left: FloatArray, right: FloatArray, sr: Int, beatSec: Double) {
    // Rhythmic staccato plucks with silence gaps so Ping Pong Delay bounces are super clear!
    val notesHz = doubleArrayOf(220.0, 261.63, 329.63, 392.0, 440.0, 329.63, 293.66, 246.94)
    val stepSamples = (beatSec * 0.5 * sr).toInt().coerceAtLeast(1) // 8th-note grid
    val noteDur = (sr * 0.14).toInt()
    var step = 0
    var pos = 0
    while (pos < left.size) {
      if (step % 2 == 0) { // Quarter-note spaced plucks leaving space for ping pong echoes
        val freq = notesHz[(step / 2) % notesHz.size]
        val pan = if ((step / 2) % 2 == 0) -0.55f else 0.55f
        val gainL = if (pan < 0) 0.75f else 0.35f
        val gainR = if (pan > 0) 0.75f else 0.35f
        for (i in 0 until noteDur) {
          val idx = pos + i
          if (idx >= left.size) break
          val t = i.toDouble() / sr
          val env = exp(-t * 22.0) * (1.0 - exp(-t * 450.0))
          val osc = sin(2.0 * PI * freq * t) + 0.45 * sin(2.0 * PI * freq * 2.0 * t) + 0.2 * sin(2.0 * PI * freq * 3.0 * t)
          val s = (osc * env * 0.38).toFloat()
          left[idx] += s * gainL
          right[idx] += s * gainR
        }
      }
      pos += stepSamples
      step++
    }
  }

  private fun generateDrumGroove(left: FloatArray, right: FloatArray, sr: Int, beatSec: Double) {
    val sixteenth = (beatSec * 0.25 * sr).toInt().coerceAtLeast(1)
    val rng = Random(42)
    var step = 0
    var pos = 0
    while (pos < left.size) {
      val s16 = step % 16
      // Kick on 0, 4, 8, 12
      if (s16 % 4 == 0) {
        val len = (sr * 0.18).toInt()
        for (i in 0 until len) {
          val idx = pos + i
          if (idx >= left.size) break
          val t = i.toDouble() / sr
          val freq = 48.0 + 115.0 * exp(-t * 36.0)
          val env = exp(-t * 14.0)
          val kick = (sin(2.0 * PI * freq * t) * env * 0.65).toFloat()
          left[idx] += kick
          right[idx] += kick
        }
      }
      // Snare on 4, 12
      if (s16 == 4 || s16 == 12) {
        val len = (sr * 0.14).toInt()
        for (i in 0 until len) {
          val idx = pos + i
          if (idx >= left.size) break
          val t = i.toDouble() / sr
          val env = exp(-t * 22.0)
          val body = sin(2.0 * PI * 195.0 * t) * 0.4
          val noise = (rng.nextFloat() * 2f - 1f) * 0.55
          val snare = ((body + noise) * env * 0.5).toFloat()
          left[idx] += snare * 0.92f
          right[idx] += snare * 1.0f
        }
      }
      // Closed Hi-Hat on odd 8ths
      if (s16 % 2 == 0) {
        val len = (sr * 0.045).toInt()
        val panL = if (s16 % 4 == 2) 0.45f else 0.30f
        val panR = if (s16 % 4 == 2) 0.30f else 0.45f
        for (i in 0 until len) {
          val idx = pos + i
          if (idx >= left.size) break
          val t = i.toDouble() / sr
          val env = exp(-t * 75.0)
          val hat = ((rng.nextFloat() * 2f - 1f) * env * 0.32).toFloat()
          left[idx] += hat * panL
          right[idx] += hat * panR
        }
      }
      pos += sixteenth
      step++
    }
  }

  private fun generateWarmPad(left: FloatArray, right: FloatArray, sr: Int, beatSec: Double) {
    // Am9 -> Fmaj7 chord pad across bars
    val chord1 = doubleArrayOf(220.0, 261.63, 329.63, 392.0, 493.88)
    val chord2 = doubleArrayOf(174.61, 220.0, 261.63, 329.63, 392.0)
    val halfSamples = left.size / 2
    for (i in left.indices) {
      val t = i.toDouble() / sr
      val chord = if (i < halfSamples) chord1 else chord2
      val localIdx = if (i < halfSamples) i else i - halfSamples
      val localDur = halfSamples.coerceAtLeast(1)
      val fadeIn = (localIdx / (sr * 0.25)).coerceIn(0.0, 1.0)
      val fadeOut = ((localDur - localIdx) / (sr * 0.25)).coerceIn(0.0, 1.0)
      val env = fadeIn * fadeOut
      var sumL = 0.0
      var sumR = 0.0
      for (n in chord.indices) {
        val f = chord[n]
        sumL += sin(2.0 * PI * (f - 0.35) * t)
        sumR += sin(2.0 * PI * (f + 0.35) * t)
      }
      left[i] = (sumL / chord.size * env * 0.34).toFloat()
      right[i] = (sumR / chord.size * env * 0.34).toFloat()
    }
  }
}
