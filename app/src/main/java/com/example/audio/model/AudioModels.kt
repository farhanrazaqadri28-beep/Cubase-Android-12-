package com.example.audio.model

import androidx.compose.runtime.Immutable
import java.util.UUID

@Immutable
data class AudioClip(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val fileName: String,
  val startSample: Long,
  val sourceOffsetSample: Long = 0L,
  val lengthSamples: Long,
  val sampleRate: Int,
  val gainMultiplier: Float = 1.0f,
  val fadeInSamples: Long = 0L,
  val fadeOutSamples: Long = 0L,
  val waveformPeaks: FloatArray = FloatArray(0),
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is AudioClip) return false
    return id == other.id &&
      name == other.name &&
      fileName == other.fileName &&
      startSample == other.startSample &&
      sourceOffsetSample == other.sourceOffsetSample &&
      lengthSamples == other.lengthSamples &&
      sampleRate == other.sampleRate &&
      gainMultiplier == other.gainMultiplier &&
      fadeInSamples == other.fadeInSamples &&
      fadeOutSamples == other.fadeOutSamples &&
      waveformPeaks.contentEquals(other.waveformPeaks)
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + name.hashCode()
    result = 31 * result + fileName.hashCode()
    result = 31 * result + startSample.hashCode()
    result = 31 * result + sourceOffsetSample.hashCode()
    result = 31 * result + lengthSamples.hashCode()
    result = 31 * result + sampleRate
    result = 31 * result + gainMultiplier.hashCode()
    result = 31 * result + fadeInSamples.hashCode()
    result = 31 * result + fadeOutSamples.hashCode()
    result = 31 * result + waveformPeaks.contentHashCode()
    return result
  }
}

@Immutable
data class AudioTrack(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val colorHex: Long,
  val volumeGain: Float = 0.85f,
  val pan: Float = 0f,
  val muted: Boolean = false,
  val solo: Boolean = false,
  val armed: Boolean = false,
  val monitorEnabled: Boolean = false,
  val sendReverbLevel: Float = 0f,
  val sendDelayLevel: Float = 0f,
  val rack: TrackPluginRack = TrackPluginRack(),
  val clips: List<AudioClip> = emptyList(),
)

@Immutable
data class MasterBusSettings(
  val volumeGain: Float = 1.0f,
  val rack: TrackPluginRack =
    TrackPluginRack(
      eq = EqSettings(enabled = false),
      compressor = CompressorSettings(enabled = true, thresholdDb = -10f, ratio = 2.5f, makeupGainDb = 0f),
      limiter = LimiterSettings(enabled = true, ceilingDb = -0.3f, driveDb = 0f),
    ),
  val sendReverb: ReverbSettings = ReverbSettings(enabled = true, roomSize = 0.62f, damping = 0.45f, preDelayMs = 24f, stereoWidth = 1.15f, wetDry = 1.0f),
  val sendDelay: PingPongDelaySettings =
    PingPongDelaySettings(
      enabled = true,
      delayTimeMs = 375f,
      feedback = 0.45f,
      wetLevel = 1.0f,
      dryLevel = 0f,
      mix = 1.0f,
      stereoWidth = 1.35f,
    ),
)

@Immutable
data class DawProject(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "Studio Session 01",
  val bpm: Float = 120f,
  val timeSigNumerator: Int = 4,
  val timeSigDenominator: Int = 4,
  val sampleRate: Int = 48000,
  val loopEnabled: Boolean = false,
  val loopStartSample: Long = 0L,
  val loopEndSample: Long = 48000L * 8L,
  val tracks: List<AudioTrack> = defaultTracks(),
  val master: MasterBusSettings = MasterBusSettings(),
  val lastModifiedEpochMs: Long = System.currentTimeMillis(),
) {
  companion object {
    val TRACK_COLORS =
      listOf(
        0xFF2D8CFFL,
        0xFF10B981L,
        0xFFF59E0BL,
        0xFFA855F7L,
        0xFFEC4899L,
        0xFF06B6D4L,
      )

    fun defaultTracks(): List<AudioTrack> =
      listOf(
        AudioTrack(
          id = "trk_vocal",
          name = "Lead Vocal",
          colorHex = TRACK_COLORS[0],
          volumeGain = 1.0f,
          armed = true,
          sendReverbLevel = 0.20f,
          sendDelayLevel = 0.15f,
          rack =
            TrackPluginRack(
              eq = EqSettings(enabled = true),
              compressor = CompressorSettings(enabled = true, thresholdDb = -18f, ratio = 3.2f, makeupGainDb = 2.5f),
              pingPongDelay =
                PingPongDelaySettings(
                  enabled = true,
                  delayTimeMs = 375f,
                  feedback = 0.45f,
                  wetLevel = 1.0f,
                  dryLevel = 1.0f,
                  mix = 0.30f,
                  stereoWidth = 1.35f,
                ),
            ),
        ),
        AudioTrack(
          id = "trk_drums",
          name = "Drum Bus",
          colorHex = TRACK_COLORS[2],
          volumeGain = 0.95f,
          rack =
            TrackPluginRack(
              eq = EqSettings(enabled = true),
              compressor = CompressorSettings(enabled = true, thresholdDb = -14f, ratio = 4.0f, attackMs = 8f, releaseMs = 95f, makeupGainDb = 3.0f),
            ),
        ),
        AudioTrack(
          id = "trk_synth",
          name = "Stereo Synth",
          colorHex = TRACK_COLORS[3],
          volumeGain = 0.85f,
          sendReverbLevel = 0.25f,
          rack =
            TrackPluginRack(
              dualEcho =
                DualEchoSettings(
                  enabled = true,
                  delay1TimeMs = 250f,
                  delay2TimeMs = 375f,
                  delay1Feedback = 0.40f,
                  delay2Feedback = 0.48f,
                  wetDryMix = 0.32f,
                ),
            ),
        ),
        AudioTrack(
          id = "trk_bass",
          name = "Bass / DI",
          colorHex = TRACK_COLORS[1],
          volumeGain = 0.90f,
          rack =
            TrackPluginRack(
              highPassFilter = HighPassFilterSettings(enabled = true, cutoffHz = 35f),
              compressor = CompressorSettings(enabled = true, thresholdDb = -16f, ratio = 3.5f, makeupGainDb = 2f),
            ),
        ),
      )
  }
}

@Immutable
data class TrackMeterState(
  val peakLeft: Float = 0f,
  val peakRight: Float = 0f,
  val rmsLeft: Float = 0f,
  val rmsRight: Float = 0f,
  val gainReductionDb: Float = 0f,
  val gateOpen: Boolean = true,
  val clipped: Boolean = false,
)

@Immutable
data class AudioDeviceSummary(
  val id: Int,
  val name: String,
  val typeLabel: String,
  val isInput: Boolean,
  val isHeadphonesOrUsb: Boolean,
)

@Immutable
data class AudioEngineDiagnostics(
  val sampleRate: Int = 48000,
  val framesPerBuffer: Int = 256,
  val estimatedLatencyMs: Float = 5.3f,
  val lowLatencyModeActive: Boolean = true,
  val selectedOutputDeviceId: Int? = null,
  val selectedInputDeviceId: Int? = null,
  val activeOutputDeviceName: String = "Default Output",
  val activeOutputTypeLabel: String = "SPEAKER",
  val isHeadphonesConnected: Boolean = false,
  val isUsbAudioConnected: Boolean = false,
  val availableOutputs: List<AudioDeviceSummary> = emptyList(),
  val availableInputs: List<AudioDeviceSummary> = emptyList(),
  val inputMicLevel: Float = 0f,
  val hasMicPermission: Boolean = false,
  val activeVoices: Int = 0,
  val audioError: String? = null,
)

@Immutable
data class SavedProjectSummary(
  val id: String,
  val name: String,
  val bpm: Float,
  val trackCount: Int,
  val lastModifiedEpochMs: Long,
)

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
  WAV_16("WAV 16-bit PCM (Lossless)", "wav", "audio/wav"),
  WAV_24("WAV 24-bit PCM (Studio Master)", "wav", "audio/wav"),
  WAV_32F("WAV 32-bit Float (Headroom)", "wav", "audio/wav"),
  AAC_M4A("M4A / AAC Compressed", "m4a", "audio/mp4"),
}

@Immutable
data class ExportConfig(
  val format: ExportFormat = ExportFormat.WAV_24,
  val sampleRate: Int = 48000,
  val aacBitrateKbps: Int = 256,
  val normalizePeak: Boolean = false,
)
