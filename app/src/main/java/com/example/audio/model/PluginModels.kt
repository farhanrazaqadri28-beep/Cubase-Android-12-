package com.example.audio.model

import androidx.compose.runtime.Immutable

enum class DelaySyncDivision(val label: String, val beatsMultiplier: Float?) {
  FREE("Free (ms)", null),
  SIXTEENTH("1/16", 0.25f),
  EIGHTH("1/8", 0.5f),
  DOTTED_EIGHTH("1/8D", 0.75f),
  QUARTER("1/4", 1.0f),
  DOTTED_QUARTER("1/4D", 1.5f),
  HALF("1/2", 2.0f),
  WHOLE("1/1", 4.0f),
}

enum class PluginType(val displayName: String, val shortTag: String, val category: String) {
  PING_PONG_DELAY("Ping Pong Delay", "P-PONG", "Delay"),
  DUAL_ECHO("Dual Echo", "DUAL", "Delay"),
  STEREO_DELAY("Stereo Delay", "ST-DLY", "Delay"),
  PARAMETRIC_EQ("Parametric EQ", "EQ", "EQ & Filter"),
  HIGH_PASS_FILTER("High Pass Filter", "HPF", "EQ & Filter"),
  LOW_PASS_FILTER("Low Pass Filter", "LPF", "EQ & Filter"),
  COMPRESSOR("Compressor", "COMP", "Dynamics"),
  NOISE_GATE("Noise Gate", "GATE", "Dynamics"),
  LIMITER("Limiter", "LIMIT", "Dynamics"),
  REVERB("Stereo Reverb", "REV", "Spatial"),
  CHORUS("Stereo Chorus", "CHOR", "Modulation"),
  FLANGER("Stereo Flanger", "FLNG", "Modulation"),
  PHASER("Stereo Phaser", "PHAS", "Modulation"),
  DISTORTION("Tube Distortion", "DIST", "Saturation"),
}

/**
 * Dedicated Stereo Ping Pong Delay Plugin Settings.
 * First echo emerges on Left channel -> alternates L -> R -> L -> R.
 */
@Immutable
data class PingPongDelaySettings(
  val enabled: Boolean = true,
  val delayTimeMs: Float = 375f,
  val rightDelayTimeMs: Float = 375f,
  val independentRightTiming: Boolean = false,
  val feedback: Float = 0.48f,
  val wetLevel: Float = 1.0f,
  val dryLevel: Float = 1.0f,
  val mix: Float = 0.35f,
  val stereoWidth: Float = 1.35f,
  val inputGainDb: Float = 0f,
  val outputGainDb: Float = 0f,
  val syncMode: Boolean = false,
  val syncDivision: DelaySyncDivision = DelaySyncDivision.DOTTED_EIGHTH,
  val rightSyncDivision: DelaySyncDivision = DelaySyncDivision.DOTTED_EIGHTH,
  val highCutHz: Float = 6800f,
) {
  fun effectiveLeftMs(bpm: Float): Float {
    if (!syncMode) return delayTimeMs.coerceIn(1f, 2000f)
    val mult = syncDivision.beatsMultiplier ?: return delayTimeMs.coerceIn(1f, 2000f)
    return ((60_000f / bpm.coerceIn(40f, 240f)) * mult).coerceIn(1f, 2000f)
  }

  fun effectiveRightMs(bpm: Float): Float {
    if (!independentRightTiming) return effectiveLeftMs(bpm)
    if (!syncMode) return rightDelayTimeMs.coerceIn(1f, 2000f)
    val mult = rightSyncDivision.beatsMultiplier ?: return rightDelayTimeMs.coerceIn(1f, 2000f)
    return ((60_000f / bpm.coerceIn(40f, 240f)) * mult).coerceIn(1f, 2000f)
  }
}

/**
 * Separate Functional Dual Echo Plugin Settings.
 * Two independent echo taps with separate Time, Feedback, and L/R Pan placement.
 */
@Immutable
data class DualEchoSettings(
  val enabled: Boolean = false,
  val delay1TimeMs: Float = 240f,
  val delay2TimeMs: Float = 380f,
  val delay1Feedback: Float = 0.42f,
  val delay2Feedback: Float = 0.50f,
  val delay1Pan: Float = -0.75f, // Left placement
  val delay2Pan: Float = 0.75f,  // Right placement
  val wetDryMix: Float = 0.35f,
  val stereoWidth: Float = 1.25f,
)

/**
 * Dedicated Stereo Delay Plugin Settings.
 * Independent Left and Right delay lines with BPM sync and stereo balance.
 */
@Immutable
data class StereoDelayPluginSettings(
  val enabled: Boolean = false,
  val leftDelayTimeMs: Float = 250f,
  val rightDelayTimeMs: Float = 500f,
  val leftFeedback: Float = 0.40f,
  val rightFeedback: Float = 0.45f,
  val stereoBalance: Float = 0f, // -1 L .. 0 C .. +1 R
  val wetDryMix: Float = 0.30f,
  val syncToBpm: Boolean = false,
  val leftSyncDivision: DelaySyncDivision = DelaySyncDivision.EIGHTH,
  val rightSyncDivision: DelaySyncDivision = DelaySyncDivision.QUARTER,
  val linkChannels: Boolean = false,
) {
  fun effectiveLeftMs(bpm: Float): Float {
    if (!syncToBpm) return leftDelayTimeMs.coerceIn(1f, 2000f)
    val mult = leftSyncDivision.beatsMultiplier ?: return leftDelayTimeMs.coerceIn(1f, 2000f)
    return ((60_000f / bpm.coerceIn(40f, 240f)) * mult).coerceIn(1f, 2000f)
  }

  fun effectiveRightMs(bpm: Float): Float {
    if (linkChannels) return effectiveLeftMs(bpm)
    if (!syncToBpm) return rightDelayTimeMs.coerceIn(1f, 2000f)
    val mult = rightSyncDivision.beatsMultiplier ?: return rightDelayTimeMs.coerceIn(1f, 2000f)
    return ((60_000f / bpm.coerceIn(40f, 240f)) * mult).coerceIn(1f, 2000f)
  }
}

enum class EqBandType {
  LOW_SHELF,
  PEAKING,
  HIGH_SHELF,
}

@Immutable
data class EqBand(
  val id: Int,
  val label: String,
  val type: EqBandType,
  val frequencyHz: Float,
  val gainDb: Float,
  val q: Float,
  val enabled: Boolean = true,
)

@Immutable
data class EqSettings(
  val enabled: Boolean = true,
  val bands: List<EqBand> = defaultBands(),
) {
  companion object {
    fun defaultBands(): List<EqBand> =
      listOf(
        EqBand(0, "LOW", EqBandType.LOW_SHELF, 90f, 0f, 0.75f, true),
        EqBand(1, "LMF", EqBandType.PEAKING, 380f, 0f, 1.1f, true),
        EqBand(2, "HMF", EqBandType.PEAKING, 2600f, 0f, 1.2f, true),
        EqBand(3, "HIGH", EqBandType.HIGH_SHELF, 10000f, 0f, 0.75f, true),
      )
  }
}

@Immutable
data class CompressorSettings(
  val enabled: Boolean = false,
  val thresholdDb: Float = -18f,
  val ratio: Float = 3.5f,
  val attackMs: Float = 12f,
  val releaseMs: Float = 140f,
  val makeupGainDb: Float = 2f,
)

@Immutable
data class ReverbSettings(
  val enabled: Boolean = false,
  val roomSize: Float = 0.55f,
  val damping: Float = 0.42f,
  val preDelayMs: Float = 18f,
  val stereoWidth: Float = 1.0f,
  val wetDry: Float = 0.24f,
)

@Immutable
data class NoiseGateSettings(
  val enabled: Boolean = false,
  val thresholdDb: Float = -42f,
  val attackMs: Float = 2f,
  val holdMs: Float = 45f,
  val releaseMs: Float = 120f,
  val rangeDb: Float = -60f,
)

@Immutable
data class ChorusSettings(
  val enabled: Boolean = false,
  val rateHz: Float = 0.85f,
  val depthMs: Float = 3.5f,
  val delayMs: Float = 12f,
  val feedback: Float = 0.15f,
  val wetDry: Float = 0.35f,
)

@Immutable
data class FlangerSettings(
  val enabled: Boolean = false,
  val rateHz: Float = 0.45f,
  val depth: Float = 0.65f,
  val manualDelayMs: Float = 2.0f,
  val feedback: Float = 0.55f,
  val wetDry: Float = 0.45f,
)

@Immutable
data class PhaserSettings(
  val enabled: Boolean = false,
  val rateHz: Float = 0.6f,
  val depth: Float = 0.7f,
  val centerFreqHz: Float = 900f,
  val feedback: Float = 0.45f,
  val wetDry: Float = 0.45f,
)

@Immutable
data class LimiterSettings(
  val enabled: Boolean = false,
  val ceilingDb: Float = -0.3f,
  val driveDb: Float = 2.0f,
  val releaseMs: Float = 60f,
)

enum class DistortionType(val label: String) {
  WARM_TAPE("Warm Tape"),
  OVERDRIVE("Overdrive"),
  FUZZ_CLIP("Hard Fuzz"),
}

@Immutable
data class DistortionSettings(
  val enabled: Boolean = false,
  val type: DistortionType = DistortionType.WARM_TAPE,
  val drive: Float = 0.35f,
  val toneHz: Float = 5500f,
  val outputGainDb: Float = 0f,
  val wetDry: Float = 0.5f,
)

@Immutable
data class HighPassFilterSettings(
  val enabled: Boolean = false,
  val cutoffHz: Float = 80f,
  val resonanceQ: Float = 0.707f,
)

@Immutable
data class LowPassFilterSettings(
  val enabled: Boolean = false,
  val cutoffHz: Float = 12000f,
  val resonanceQ: Float = 0.707f,
)

@Immutable
data class TrackPluginRack(
  val pingPongDelay: PingPongDelaySettings = PingPongDelaySettings(enabled = false),
  val dualEcho: DualEchoSettings = DualEchoSettings(enabled = false),
  val stereoDelay: StereoDelayPluginSettings = StereoDelayPluginSettings(enabled = false),
  val eq: EqSettings = EqSettings(enabled = true),
  val compressor: CompressorSettings = CompressorSettings(enabled = false),
  val reverb: ReverbSettings = ReverbSettings(enabled = false),
  val noiseGate: NoiseGateSettings = NoiseGateSettings(enabled = false),
  val chorus: ChorusSettings = ChorusSettings(enabled = false),
  val flanger: FlangerSettings = FlangerSettings(enabled = false),
  val phaser: PhaserSettings = PhaserSettings(enabled = false),
  val limiter: LimiterSettings = LimiterSettings(enabled = false),
  val distortion: DistortionSettings = DistortionSettings(enabled = false),
  val highPassFilter: HighPassFilterSettings = HighPassFilterSettings(enabled = false),
  val lowPassFilter: LowPassFilterSettings = LowPassFilterSettings(enabled = false),
) {
  fun isEnabled(type: PluginType): Boolean =
    when (type) {
      PluginType.PING_PONG_DELAY -> pingPongDelay.enabled
      PluginType.DUAL_ECHO -> dualEcho.enabled
      PluginType.STEREO_DELAY -> stereoDelay.enabled
      PluginType.PARAMETRIC_EQ -> eq.enabled
      PluginType.HIGH_PASS_FILTER -> highPassFilter.enabled
      PluginType.LOW_PASS_FILTER -> lowPassFilter.enabled
      PluginType.COMPRESSOR -> compressor.enabled
      PluginType.NOISE_GATE -> noiseGate.enabled
      PluginType.LIMITER -> limiter.enabled
      PluginType.REVERB -> reverb.enabled
      PluginType.CHORUS -> chorus.enabled
      PluginType.FLANGER -> flanger.enabled
      PluginType.PHASER -> phaser.enabled
      PluginType.DISTORTION -> distortion.enabled
    }

  fun activePluginsSummary(): List<PluginType> = PluginType.entries.filter { isEnabled(it) }
}

@Immutable
data class ChannelStripPreset(
  val id: String,
  val name: String,
  val category: String,
  val isFactory: Boolean = false,
  val rack: TrackPluginRack,
)
