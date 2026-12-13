package com.example

import com.example.audio.dsp.BiquadEqProcessor
import com.example.audio.dsp.BiquadFilterProcessor
import com.example.audio.dsp.ChorusProcessor
import com.example.audio.dsp.CompressorProcessor
import com.example.audio.dsp.DedicatedStereoDelayProcessor
import com.example.audio.dsp.DistortionProcessor
import com.example.audio.dsp.DualEchoProcessor
import com.example.audio.dsp.FlangerProcessor
import com.example.audio.dsp.LimiterProcessor
import com.example.audio.dsp.NoiseGateProcessor
import com.example.audio.dsp.PhaserProcessor
import com.example.audio.dsp.PingPongDelayProcessor
import com.example.audio.dsp.StereoReverbProcessor
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.engine.LowLatencyAudioEngine
import com.example.audio.io.WavCodec
import com.example.audio.model.AudioClip
import com.example.audio.model.ChorusSettings
import com.example.audio.model.CompressorSettings
import com.example.audio.model.DelaySyncDivision
import com.example.audio.model.DistortionSettings
import com.example.audio.model.DistortionType
import com.example.audio.model.DualEchoSettings
import com.example.audio.model.EqBand
import com.example.audio.model.EqBandType
import com.example.audio.model.EqSettings
import com.example.audio.model.ExportFormat
import com.example.audio.model.FlangerSettings
import com.example.audio.model.HighPassFilterSettings
import com.example.audio.model.LimiterSettings
import com.example.audio.model.LowPassFilterSettings
import com.example.audio.model.NoiseGateSettings
import com.example.audio.model.PhaserSettings
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.ReverbSettings
import com.example.audio.model.StereoDelayPluginSettings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspEngineTest {

  @Test
  fun `ping pong delay echoes first on Left, second on Right, third on Left, and obeys feedback and width`() {
    val sr = 10000f
    val delay = PingPongDelayProcessor(sr)
    delay.updateSettings(
      PingPongDelaySettings(
        enabled = true,
        delayTimeMs = 100f, // 1000 samples at 10kHz
        feedback = 0.6f,
        wetLevel = 1.0f,
        dryLevel = 0.0f,
        mix = 1.0f,
        stereoWidth = 1.0f,
        highCutHz = 4500f,
      ),
      projectBpm = 120f,
    )

    val frames = 3600
    val left = FloatArray(frames)
    val right = FloatArray(frames)
    for (i in 0 until 10) {
      left[i] = 0.8f
      right[i] = 0.8f
    }

    delay.processBuffer(left, right, frames)

    val tap1L = left.sliceArray(950 until 1050).maxOf { abs(it) }
    val tap1R = right.sliceArray(950 until 1050).maxOf { abs(it) }
    assertTrue("First ping-pong echo must be Left ($tap1L > $tap1R)", tap1L > 0.1f && tap1L > tap1R * 2f)

    val tap2L = left.sliceArray(1950 until 2050).maxOf { abs(it) }
    val tap2R = right.sliceArray(1950 until 2050).maxOf { abs(it) }
    assertTrue("Second ping-pong echo must be Right ($tap2R > $tap2L)", tap2R > 0.05f && tap2R > tap2L * 2f)

    val tap3L = left.sliceArray(2950 until 3050).maxOf { abs(it) }
    val tap3R = right.sliceArray(2950 until 3050).maxOf { abs(it) }
    assertTrue("Third ping-pong echo must return to Left ($tap3L > $tap3R)", tap3L > 0.02f && tap3L > tap3R * 2f)
    assertTrue("Feedback should decay across echoes ($tap1L > $tap2R > $tap3L)", tap1L > tap2R && tap2R > tap3L)

    // Verify stereoWidth = 0 collapses wet echoes to mono
    val monoCheck = PingPongDelayProcessor(sr)
    monoCheck.updateSettings(
      PingPongDelaySettings(enabled = true, delayTimeMs = 50f, feedback = 0.5f, wetLevel = 1.0f, dryLevel = 0.0f, mix = 1.0f, stereoWidth = 0f),
      120f,
    )
    val ml = FloatArray(1000)
    val mr = FloatArray(1000)
    for (i in 0 until 10) {
      ml[i] = 0.7f
      mr[i] = 0.7f
    }
    monoCheck.processBuffer(ml, mr, 1000)
    val maxDiff = (450 until 600).maxOf { abs(ml[it] - mr[it]) }
    assertTrue("Stereo width 0 should yield mono wet signal (diff=$maxDiff)", maxDiff < 0.001f)
  }

  @Test
  fun `ping pong sync mode computes musical division timing from BPM`() {
    val s = PingPongDelaySettings(enabled = true, syncMode = true, syncDivision = DelaySyncDivision.EIGHTH)
    assertEquals(250f, s.effectiveLeftMs(120f), 0.1f)
    assertEquals(125f, PingPongDelaySettings(syncMode = true, syncDivision = DelaySyncDivision.SIXTEENTH).effectiveLeftMs(120f), 0.1f)
  }

  @Test
  fun `dual echo processes two independent delay taps with L-R placement`() {
    val sr = 10000f
    val dual = DualEchoProcessor(sr)
    dual.updateSettings(
      DualEchoSettings(
        enabled = true,
        delay1TimeMs = 100f, // 1000 samples
        delay2TimeMs = 160f, // 1600 samples
        delay1Feedback = 0.5f,
        delay2Feedback = 0.5f,
        delay1Pan = -1.0f, // hard Left
        delay2Pan = 1.0f,  // hard Right
        wetDryMix = 1.0f,
        stereoWidth = 1.0f,
      )
    )
    val l = FloatArray(2200)
    val r = FloatArray(2200)
    for (i in 0 until 10) {
      l[i] = 0.8f
      r[i] = 0.8f
    }
    dual.processBuffer(l, r, 2200)
    val tap1L = l.sliceArray(950 until 1050).maxOf { abs(it) }
    val tap1R = r.sliceArray(950 until 1050).maxOf { abs(it) }
    assertTrue("Tap 1 panned Left ($tap1L > $tap1R)", tap1L > 0.1f && tap1L > tap1R * 3f)

    val tap2L = l.sliceArray(1550 until 1650).maxOf { abs(it) }
    val tap2R = r.sliceArray(1550 until 1650).maxOf { abs(it) }
    assertTrue("Tap 2 panned Right ($tap2R > $tap2L)", tap2R > 0.1f && tap2R > tap2L * 3f)
  }

  @Test
  fun `dedicated stereo delay separates L and R delay times and stereo balance`() {
    val sr = 10000f
    val sd = DedicatedStereoDelayProcessor(sr)
    sd.updateSettings(
      StereoDelayPluginSettings(
        enabled = true,
        leftDelayTimeMs = 80f,  // 800 samples
        rightDelayTimeMs = 140f, // 1400 samples
        leftFeedback = 0.4f,
        rightFeedback = 0.5f,
        stereoBalance = 0f,
        wetDryMix = 1.0f,
      ),
      120f,
    )
    val l = FloatArray(2000)
    val r = FloatArray(2000)
    for (i in 0 until 10) {
      l[i] = 0.8f
      r[i] = 0.8f
    }
    sd.processBuffer(l, r, 2000)
    assertTrue(l.sliceArray(750 until 850).maxOf { abs(it) } > 0.2f)
    assertTrue(r.sliceArray(1350 until 1450).maxOf { abs(it) } > 0.2f)
  }

  @Test
  fun `all 11 additional studio DSP plugins process signal cleanly and deterministically`() {
    val sr = 48000f

    // 1. Parametric EQ
    val eq = BiquadEqProcessor(sr)
    val boostSettings = EqSettings(enabled = true, bands = listOf(EqBand(0, "HMF", EqBandType.PEAKING, 1000f, 12f, 1.0f, true)))
    eq.updateSettings(boostSettings)
    assertEquals(12f, BiquadEqProcessor.magnitudeResponseDb(boostSettings, 1000f, sr), 0.5f)

    // 2. Compressor
    val comp = CompressorProcessor(sr)
    comp.updateSettings(CompressorSettings(enabled = true, thresholdDb = -20f, ratio = 4f, attackMs = 1f, releaseMs = 50f, makeupGainDb = 0f))
    val cl = FloatArray(2048) { i -> sin(2.0 * PI * 440.0 * i / sr).toFloat() * 0.9f }
    val cr = cl.copyOf()
    comp.processBuffer(cl, cr, cl.size)
    assertTrue("Expected positive compressor GR", comp.lastGainReductionDb > 5f)

    // 3. Reverb
    val rev = StereoReverbProcessor(sr)
    rev.updateSettings(ReverbSettings(enabled = true, roomSize = 0.8f, wetDry = 0.5f))
    val rl = FloatArray(4096)
    val rr = FloatArray(4096)
    for (i in 0 until 32) {
      rl[i] = 0.8f
      rr[i] = 0.8f
    }
    rev.processBuffer(rl, rr, rl.size)
    assertTrue("Expected reverb tail energy > 0", rl.sliceArray(2500 until 4096).maxOf { abs(it) } > 0.001f)

    // 4. HPF & 5. LPF
    val filter = BiquadFilterProcessor(sr)
    filter.updateHpf(HighPassFilterSettings(enabled = true, cutoffHz = 1000f))
    val lowSineL = FloatArray(2048) { i -> sin(2.0 * PI * 60.0 * i / sr).toFloat() * 0.8f }
    val lowSineR = lowSineL.copyOf()
    filter.processBuffer(lowSineL, lowSineR, lowSineL.size)
    assertTrue("HPF should strongly attenuate 60 Hz", lowSineL.sliceArray(1024 until 2048).maxOf { abs(it) } < 0.05f)

    filter.reset()
    filter.updateHpf(HighPassFilterSettings(enabled = false))
    filter.updateLpf(LowPassFilterSettings(enabled = true, cutoffHz = 500f))
    val hiSineL = FloatArray(2048) { i -> sin(2.0 * PI * 6000.0 * i / sr).toFloat() * 0.8f }
    val hiSineR = hiSineL.copyOf()
    filter.processBuffer(hiSineL, hiSineR, hiSineL.size)
    assertTrue("LPF should strongly attenuate 6 kHz", hiSineL.sliceArray(1024 until 2048).maxOf { abs(it) } < 0.05f)

    // 6. Noise Gate
    val gate = NoiseGateProcessor(sr)
    gate.updateSettings(NoiseGateSettings(enabled = true, thresholdDb = -20f, attackMs = 1f, holdMs = 0f, releaseMs = 10f, rangeDb = -60f))
    val quietL = FloatArray(4096) { 0.005f } // ~ -46 dBFS
    val quietR = quietL.copyOf()
    gate.processBuffer(quietL, quietR, quietL.size)
    assertFalse("Noise gate should close below threshold", gate.isGateOpen)
    assertTrue("Noise gate should attenuate quiet signal", abs(quietL.last()) < 0.001f)

    // 7. Limiter
    val limiter = LimiterProcessor(sr)
    limiter.updateSettings(LimiterSettings(enabled = true, ceilingDb = -6f, driveDb = 6f, releaseMs = 50f))
    val limL = FloatArray(1024) { i -> sin(2.0 * PI * 220.0 * i / sr).toFloat() * 0.9f }
    val limR = limL.copyOf()
    limiter.processBuffer(limL, limR, limL.size)
    assertTrue("Limiter ceiling -6dB (~0.501) enforced", limL.maxOf { abs(it) } <= 0.52f)
    assertTrue("Limiter reports GR", limiter.lastGainReductionDb > 2f)

    // 8. Chorus, 9. Flanger, 10. Phaser, 11. Distortion
    val chorus = ChorusProcessor(sr).apply { updateSettings(ChorusSettings(enabled = true)) }
    val flanger = FlangerProcessor(sr).apply { updateSettings(FlangerSettings(enabled = true)) }
    val phaser = PhaserProcessor(sr).apply { updateSettings(PhaserSettings(enabled = true)) }
    val dist = DistortionProcessor(sr).apply { updateSettings(DistortionSettings(enabled = true, type = DistortionType.OVERDRIVE, drive = 0.8f)) }
    val modL = FloatArray(1024) { i -> sin(2.0 * PI * 330.0 * i / sr).toFloat() * 0.4f }
    val modR = modL.copyOf()
    chorus.processBuffer(modL, modR, modL.size)
    flanger.processBuffer(modL, modR, modL.size)
    phaser.processBuffer(modL, modR, modL.size)
    dist.processBuffer(modL, modR, modL.size)
    assertTrue("Modulation & Distortion chain produces finite non-zero signal", modL.all { it.isFinite() } && modL.maxOf { abs(it) } > 0.1f)
  }

  @Test
  fun `wav codec 16-bit, 24-bit, 32-bit float round-trip and clip fade mixing work accurately`() {
    val sr = 48000
    val left = FloatArray(1000) { i -> sin(2.0 * PI * 440.0 * i / sr).toFloat() * 0.6f }
    val right = FloatArray(1000) { i -> sin(2.0 * PI * 880.0 * i / sr).toFloat() * 0.5f }
    val original = ClipAudioBuffer(left, right, sr)

    for (fmt in listOf(ExportFormat.WAV_16, ExportFormat.WAV_24, ExportFormat.WAV_32F)) {
      val out = ByteArrayOutputStream()
      WavCodec.writeWav(original, out, fmt)
      val decoded = WavCodec.readWav(ByteArrayInputStream(out.toByteArray()))!!
      assertEquals(sr, decoded.sampleRate)
      assertEquals(1000, decoded.left.size)
      assertEquals(left[150], decoded.left[150], 0.002f)
      assertEquals(right[150], decoded.right[150], 0.002f)
    }

    // Verify normalize scales peak to target
    val normalized = WavCodec.normalize(ClipAudioBuffer(floatArrayOf(0.2f, -0.3f), floatArrayOf(0.1f, 0.1f), sr), 0.9f)
    assertEquals(0.9f, normalized.left.maxOf { abs(it) }, 0.001f)

    // Verify non-destructive clip mixing with sourceOffset and fades
    val clip = AudioClip(name = "FadeClip", fileName = "f.wav", startSample = 100L, sourceOffsetSample = 10L, lengthSamples = 200L, sampleRate = sr, gainMultiplier = 1.0f, fadeInSamples = 50L, fadeOutSamples = 50L)
    val srcBuf = ClipAudioBuffer(FloatArray(500) { 1.0f }, FloatArray(500) { 1.0f }, sr)
    val mixL = FloatArray(400)
    val mixR = FloatArray(400)
    assertTrue(LowLatencyAudioEngine.mixClipIntoBuffer(clip, srcBuf, mixL, mixR, 0L, 400))
    assertEquals(0f, mixL[100], 0.001f) // start of fade-in
    assertEquals(0.5f, mixL[125], 0.05f) // midpoint of fade-in
    assertEquals(1.0f, mixL[200], 0.001f) // full sustain
    assertEquals(0f, mixL[300], 0.001f) // after clip end
  }
}
