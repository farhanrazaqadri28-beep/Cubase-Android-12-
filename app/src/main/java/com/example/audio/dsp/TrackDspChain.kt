package com.example.audio.dsp

import com.example.audio.model.AudioTrack
import com.example.audio.model.MasterBusSettings
import com.example.audio.model.TrackMeterState
import com.example.audio.model.TrackPluginRack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full 14-Plugin Studio Channel Strip DSP Signal Chain:
 * NoiseGate -> HPF -> LPF -> Distortion -> Parametric EQ -> Compressor ->
 * Chorus -> Flanger -> Phaser -> Reverb -> PingPongDelay -> DualEcho -> StereoDelay ->
 * Limiter -> Fader & Pan -> Stereo Meter
 */
class TrackDspChain(private var sampleRate: Float = 48000f) {

  val noiseGate = NoiseGateProcessor(sampleRate)
  val filter = BiquadFilterProcessor(sampleRate)
  val distortion = DistortionProcessor(sampleRate)
  val eq = BiquadEqProcessor(sampleRate)
  val compressor = CompressorProcessor(sampleRate)
  val chorus = ChorusProcessor(sampleRate)
  val flanger = FlangerProcessor(sampleRate)
  val phaser = PhaserProcessor(sampleRate)
  val reverb = StereoReverbProcessor(sampleRate)
  val pingPongDelay = PingPongDelayProcessor(sampleRate)
  val dualEcho = DualEchoProcessor(sampleRate)
  val stereoDelay = DedicatedStereoDelayProcessor(sampleRate)
  val limiter = LimiterProcessor(sampleRate)

  fun setSampleRate(rate: Float) {
    if (rate > 0f && rate != sampleRate) {
      sampleRate = rate
      noiseGate.setSampleRate(rate)
      filter.setSampleRate(rate)
      distortion.setSampleRate(rate)
      eq.setSampleRate(rate)
      compressor.setSampleRate(rate)
      chorus.setSampleRate(rate)
      flanger.setSampleRate(rate)
      phaser.setSampleRate(rate)
      reverb.setSampleRate(rate)
      pingPongDelay.setSampleRate(rate)
      dualEcho.setSampleRate(rate)
      stereoDelay.setSampleRate(rate)
      limiter.setSampleRate(rate)
    }
  }

  fun reset() {
    noiseGate.reset()
    filter.reset()
    distortion.reset()
    eq.reset()
    compressor.reset()
    chorus.reset()
    flanger.reset()
    phaser.reset()
    reverb.reset()
    pingPongDelay.reset()
    dualEcho.reset()
    stereoDelay.reset()
    limiter.reset()
  }

  private fun processRack(left: FloatArray, right: FloatArray, frameCount: Int, rack: TrackPluginRack, bpm: Float) {
    noiseGate.updateSettings(rack.noiseGate)
    filter.updateHpf(rack.highPassFilter)
    filter.updateLpf(rack.lowPassFilter)
    distortion.updateSettings(rack.distortion)
    eq.updateSettings(rack.eq)
    compressor.updateSettings(rack.compressor)
    chorus.updateSettings(rack.chorus)
    flanger.updateSettings(rack.flanger)
    phaser.updateSettings(rack.phaser)
    reverb.updateSettings(rack.reverb)
    pingPongDelay.updateSettings(rack.pingPongDelay, bpm)
    dualEcho.updateSettings(rack.dualEcho)
    stereoDelay.updateSettings(rack.stereoDelay, bpm)
    limiter.updateSettings(rack.limiter)

    noiseGate.processBuffer(left, right, frameCount)
    filter.processBuffer(left, right, frameCount)
    distortion.processBuffer(left, right, frameCount)
    eq.processBuffer(left, right, frameCount)
    compressor.processBuffer(left, right, frameCount)
    chorus.processBuffer(left, right, frameCount)
    flanger.processBuffer(left, right, frameCount)
    phaser.processBuffer(left, right, frameCount)
    reverb.processBuffer(left, right, frameCount)
    pingPongDelay.processBuffer(left, right, frameCount)
    dualEcho.processBuffer(left, right, frameCount)
    stereoDelay.processBuffer(left, right, frameCount)
    limiter.processBuffer(left, right, frameCount)
  }

  fun processTrack(
    left: FloatArray,
    right: FloatArray,
    frameCount: Int,
    track: AudioTrack,
    bpm: Float,
  ): TrackMeterState {
    processRack(left, right, frameCount, track.rack, bpm)

    val gain = track.volumeGain.coerceIn(0f, 2.0f)
    val panNorm = ((track.pan.coerceIn(-1f, 1f) + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
    val panGainL = cos(panNorm) * 1.4142135f * gain
    val panGainR = sin(panNorm) * 1.4142135f * gain

    var peakL = 0f
    var peakR = 0f
    var sumSqL = 0f
    var sumSqR = 0f
    var clipped = false

    for (i in 0 until frameCount) {
      val sL = left[i] * panGainL
      val sR = right[i] * panGainR
      left[i] = sL
      right[i] = sR

      val aL = abs(sL)
      val aR = abs(sR)
      if (aL > peakL) peakL = aL
      if (aR > peakR) peakR = aR
      if (aL > 1.0f || aR > 1.0f) clipped = true
      sumSqL += sL * sL
      sumSqR += sR * sR
    }

    val n = frameCount.coerceAtLeast(1).toFloat()
    return TrackMeterState(
      peakLeft = peakL.coerceIn(0f, 1.2f),
      peakRight = peakR.coerceIn(0f, 1.2f),
      rmsLeft = sqrt(sumSqL / n).coerceIn(0f, 1.0f),
      rmsRight = sqrt(sumSqR / n).coerceIn(0f, 1.0f),
      gainReductionDb = max(compressor.lastGainReductionDb, limiter.lastGainReductionDb),
      gateOpen = noiseGate.isGateOpen,
      clipped = clipped,
    )
  }

  fun processMaster(
    left: FloatArray,
    right: FloatArray,
    frameCount: Int,
    master: MasterBusSettings,
    bpm: Float,
  ): TrackMeterState {
    processRack(left, right, frameCount, master.rack, bpm)

    val gain = master.volumeGain.coerceIn(0f, 2.0f)
    var peakL = 0f
    var peakR = 0f
    var sumSqL = 0f
    var sumSqR = 0f
    var clipped = false

    for (i in 0 until frameCount) {
      var sL = left[i] * gain
      var sR = right[i] * gain
      if (abs(sL) > 1.0f || abs(sR) > 1.0f) clipped = true
      sL = softMasterLimit(sL)
      sR = softMasterLimit(sR)

      left[i] = sL
      right[i] = sR

      val aL = abs(sL)
      val aR = abs(sR)
      if (aL > peakL) peakL = aL
      if (aR > peakR) peakR = aR
      sumSqL += sL * sL
      sumSqR += sR * sR
    }

    val n = frameCount.coerceAtLeast(1).toFloat()
    return TrackMeterState(
      peakLeft = peakL.coerceIn(0f, 1.2f),
      peakRight = peakR.coerceIn(0f, 1.2f),
      rmsLeft = sqrt(sumSqL / n).coerceIn(0f, 1.0f),
      rmsRight = sqrt(sumSqR / n).coerceIn(0f, 1.0f),
      gainReductionDb = max(compressor.lastGainReductionDb, limiter.lastGainReductionDb),
      gateOpen = true,
      clipped = clipped,
    )
  }

  private fun softMasterLimit(x: Float): Float {
    val ax = abs(x)
    if (ax <= 0.96f) return x
    val excess = ax - 0.96f
    val compressed = 0.96f + excess / (1f + excess * 12f)
    return if (x >= 0f) compressed.coerceAtMost(0.995f) else -compressed.coerceAtLeast(-0.995f)
  }
}
