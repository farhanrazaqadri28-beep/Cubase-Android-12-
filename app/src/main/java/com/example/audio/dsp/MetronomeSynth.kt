package com.example.audio.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Sample-accurate studio metronome click synthesizer synced to BPM and time signature.
 */
class MetronomeSynth {
  private var clickSamplesRemaining = 0
  private var clickTotalSamples = 1
  private var clickFreq = 880f
  private var clickPhase = 0.0
  private var lastBeatIndex = -1L

  fun reset() {
    clickSamplesRemaining = 0
    lastBeatIndex = -1L
    clickPhase = 0.0
  }

  fun mixClick(
    outLeft: FloatArray,
    outRight: FloatArray,
    frameCount: Int,
    startSample: Long,
    sampleRate: Int,
    bpm: Float,
    timeSigNumerator: Int,
  ) {
    val samplesPerBeat = ((60.0 / bpm.coerceIn(40f, 240f)) * sampleRate).toLong().coerceAtLeast(1L)
    val clickDuration = (sampleRate * 0.032f).toInt().coerceAtLeast(64)

    for (i in 0 until frameCount) {
      val globalSample = startSample + i
      val beatIndex = globalSample / samplesPerBeat
      val sampleInBeat = globalSample % samplesPerBeat

      if (sampleInBeat == 0L || beatIndex != lastBeatIndex) {
        lastBeatIndex = beatIndex
        if (sampleInBeat < clickDuration) {
          val isDownbeat = (beatIndex % timeSigNumerator.coerceAtLeast(1)) == 0L
          clickFreq = if (isDownbeat) 1320f else 880f
          clickTotalSamples = clickDuration
          clickSamplesRemaining = clickDuration - sampleInBeat.toInt()
          clickPhase = 0.0
        }
      }

      if (clickSamplesRemaining > 0) {
        val elapsed = (clickTotalSamples - clickSamplesRemaining).toFloat() / clickTotalSamples
        val env = exp(-elapsed * 8f)
        val sample = (sin(clickPhase) * 0.28 * env).toFloat()
        outLeft[i] += sample
        outRight[i] += sample
        clickPhase += 2.0 * PI * clickFreq / sampleRate
        clickSamplesRemaining--
      }
    }
  }
}
