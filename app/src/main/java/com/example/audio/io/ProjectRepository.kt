package com.example.audio.io

import android.content.Context
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.model.AudioClip
import com.example.audio.model.AudioTrack
import com.example.audio.model.ChannelStripPreset
import com.example.audio.model.ChorusSettings
import com.example.audio.model.CompressorSettings
import com.example.audio.model.DawProject
import com.example.audio.model.DelaySyncDivision
import com.example.audio.model.DistortionSettings
import com.example.audio.model.DistortionType
import com.example.audio.model.DualEchoSettings
import com.example.audio.model.EqBand
import com.example.audio.model.EqBandType
import com.example.audio.model.EqSettings
import com.example.audio.model.FlangerSettings
import com.example.audio.model.HighPassFilterSettings
import com.example.audio.model.LimiterSettings
import com.example.audio.model.LowPassFilterSettings
import com.example.audio.model.MasterBusSettings
import com.example.audio.model.NoiseGateSettings
import com.example.audio.model.PhaserSettings
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.ReverbSettings
import com.example.audio.model.SavedProjectSummary
import com.example.audio.model.StereoDelayPluginSettings
import com.example.audio.model.TrackPluginRack
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local file-based persistence repository for complete DAW projects (project.json + clip .wav files),
 * auto-recovery snapshots, and Factory + Custom Channel Strip / Plugin Presets.
 */
class ProjectRepository(private val context: Context) {

  private val projectsDir: File
    get() = File(context.filesDir, "projects").apply { mkdirs() }

  private val presetsDir: File
    get() = File(context.filesDir, "presets").apply { mkdirs() }

  private val recoveryFile: File
    get() = File(context.filesDir, "autosave_recovery.json")

  suspend fun saveClipWav(projectId: String, fileName: String, buffer: ClipAudioBuffer) =
    withContext(Dispatchers.IO) {
      val audioDir = File(File(projectsDir, projectId), "audio").apply { mkdirs() }
      val file = File(audioDir, fileName)
      FileOutputStream(file).use { out ->
        WavCodec.writeWav16Bit(buffer, out)
      }
    }

  suspend fun loadClipWav(projectId: String, fileName: String, targetSampleRate: Int): ClipAudioBuffer? =
    withContext(Dispatchers.IO) {
      val file = File(File(File(projectsDir, projectId), "audio"), fileName)
      if (!file.exists()) return@withContext null
      FileInputStream(file).use { stream ->
        val raw = WavCodec.readWav(stream) ?: return@withContext null
        WavCodec.resample(raw, targetSampleRate)
      }
    }

  suspend fun saveAutoRecovery(project: DawProject) =
    withContext(Dispatchers.IO) {
      try {
        recoveryFile.writeText(serializeProject(project).toString())
      } catch (_: Throwable) {
      }
    }

  suspend fun loadAutoRecovery(targetSampleRate: Int): Pair<DawProject, Map<String, ClipAudioBuffer>>? =
    withContext(Dispatchers.IO) {
      if (!recoveryFile.exists()) return@withContext null
      try {
        val project = deserializeProject(JSONObject(recoveryFile.readText()))
        val clipBuffers = HashMap<String, ClipAudioBuffer>()
        for (track in project.tracks) {
          for (clip in track.clips) {
            val loaded = loadClipWav(project.id, clip.fileName, targetSampleRate)
            if (loaded != null) clipBuffers[clip.id] = loaded
          }
        }
        project to clipBuffers
      } catch (_: Throwable) {
        null
      }
    }

  suspend fun hasAutoRecovery(): Boolean =
    withContext(Dispatchers.IO) { recoveryFile.exists() }

  suspend fun saveProject(project: DawProject): Boolean =
    withContext(Dispatchers.IO) {
      try {
        val dir = File(projectsDir, project.id).apply { mkdirs() }
        val updated = project.copy(lastModifiedEpochMs = System.currentTimeMillis())
        val json = serializeProject(updated).toString(2)
        File(dir, "project.json").writeText(json)
        true
      } catch (_: Throwable) {
        false
      }
    }

  suspend fun loadProject(projectId: String, targetSampleRate: Int): Pair<DawProject, Map<String, ClipAudioBuffer>>? =
    withContext(Dispatchers.IO) {
      try {
        val dir = File(projectsDir, projectId)
        val jsonFile = File(dir, "project.json")
        if (!jsonFile.exists()) return@withContext null
        val project = deserializeProject(JSONObject(jsonFile.readText()))
        val clipBuffers = HashMap<String, ClipAudioBuffer>()
        for (track in project.tracks) {
          for (clip in track.clips) {
            val loaded = loadClipWav(project.id, clip.fileName, targetSampleRate)
            if (loaded != null) {
              clipBuffers[clip.id] = loaded
            }
          }
        }
        project to clipBuffers
      } catch (_: Throwable) {
        null
      }
    }

  suspend fun listSavedProjects(): List<SavedProjectSummary> =
    withContext(Dispatchers.IO) {
      projectsDir.listFiles()
        ?.mapNotNull { dir ->
          val file = File(dir, "project.json")
          if (!file.exists()) return@mapNotNull null
          try {
            val obj = JSONObject(file.readText())
            SavedProjectSummary(
              id = obj.getString("id"),
              name = obj.getString("name"),
              bpm = obj.optDouble("bpm", 120.0).toFloat(),
              trackCount = obj.optJSONArray("tracks")?.length() ?: 0,
              lastModifiedEpochMs = obj.optLong("lastModifiedEpochMs", file.lastModified()),
            )
          } catch (_: Throwable) {
            null
          }
        }
        ?.sortedByDescending { it.lastModifiedEpochMs }
        ?: emptyList()
    }

  suspend fun deleteProject(projectId: String): Boolean =
    withContext(Dispatchers.IO) {
      File(projectsDir, projectId).deleteRecursively()
    }

  suspend fun listPresets(): List<ChannelStripPreset> =
    withContext(Dispatchers.IO) {
      val custom =
        presetsDir.listFiles()
          ?.filter { it.extension == "json" }
          ?.mapNotNull { file ->
            try {
              deserializePreset(JSONObject(file.readText()))
            } catch (_: Throwable) {
              null
            }
          }
          ?.sortedBy { it.name.lowercase() }
          ?: emptyList()
      factoryPresets() + custom
    }

  suspend fun savePreset(preset: ChannelStripPreset): Boolean =
    withContext(Dispatchers.IO) {
      try {
        val file = File(presetsDir, "${preset.id}.json")
        file.writeText(serializePreset(preset).toString(2))
        true
      } catch (_: Throwable) {
        false
      }
    }

  suspend fun deletePreset(presetId: String): Boolean =
    withContext(Dispatchers.IO) {
      File(presetsDir, "$presetId.json").delete()
    }

  fun factoryPresets(): List<ChannelStripPreset> =
    listOf(
      ChannelStripPreset(
        id = "factory_clean_vocal_delay",
        name = "Clean Vocal Delay",
        category = "Ping Pong Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            highPassFilter = HighPassFilterSettings(enabled = true, cutoffHz = 95f),
            eq = EqSettings(enabled = true, bands = listOf(EqBand(0, "LOW", EqBandType.LOW_SHELF, 110f, -2f, 0.7f), EqBand(1, "LMF", EqBandType.PEAKING, 350f, -1.5f, 1.2f), EqBand(2, "HMF", EqBandType.PEAKING, 3200f, 2.5f, 1.0f), EqBand(3, "HIGH", EqBandType.HIGH_SHELF, 10500f, 3.0f, 0.7f))),
            compressor = CompressorSettings(enabled = true, thresholdDb = -18f, ratio = 3.2f, makeupGainDb = 2.5f),
            pingPongDelay = PingPongDelaySettings(enabled = true, delayTimeMs = 375f, feedback = 0.35f, mix = 0.24f, stereoWidth = 1.2f, highCutHz = 6000f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_studio_echo",
        name = "Studio Echo",
        category = "Stereo Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            eq = EqSettings(enabled = true),
            stereoDelay = StereoDelayPluginSettings(enabled = true, leftDelayTimeMs = 280f, rightDelayTimeMs = 420f, leftFeedback = 0.42f, rightFeedback = 0.48f, wetDryMix = 0.32f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_ping_pong_wide",
        name = "Ping Pong Wide",
        category = "Ping Pong Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            pingPongDelay = PingPongDelaySettings(enabled = true, delayTimeMs = 375f, syncMode = true, syncDivision = DelaySyncDivision.DOTTED_EIGHTH, feedback = 0.56f, mix = 0.42f, stereoWidth = 1.75f, highCutHz = 7200f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_short_slapback",
        name = "Short Slapback",
        category = "Stereo Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            stereoDelay = StereoDelayPluginSettings(enabled = true, leftDelayTimeMs = 95f, rightDelayTimeMs = 115f, leftFeedback = 0.14f, rightFeedback = 0.16f, wetDryMix = 0.28f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_long_echo",
        name = "Long Echo",
        category = "Ping Pong Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            pingPongDelay = PingPongDelaySettings(enabled = true, delayTimeMs = 750f, feedback = 0.68f, mix = 0.38f, stereoWidth = 1.35f, highCutHz = 4200f),
            reverb = ReverbSettings(enabled = true, roomSize = 0.65f, wetDry = 0.22f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_dual_stereo_echo",
        name = "Dual Stereo Echo",
        category = "Dual Echo",
        isFactory = true,
        rack =
          TrackPluginRack(
            dualEcho = DualEchoSettings(enabled = true, delay1TimeMs = 240f, delay2TimeMs = 380f, delay1Feedback = 0.44f, delay2Feedback = 0.52f, delay1Pan = -0.8f, delay2Pan = 0.8f, wetDryMix = 0.38f, stereoWidth = 1.45f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_vocal_reverb",
        name = "Vocal Reverb",
        category = "Reverb",
        isFactory = true,
        rack =
          TrackPluginRack(
            highPassFilter = HighPassFilterSettings(enabled = true, cutoffHz = 90f),
            compressor = CompressorSettings(enabled = true, thresholdDb = -19f, ratio = 3.5f, makeupGainDb = 2.5f),
            reverb = ReverbSettings(enabled = true, roomSize = 0.68f, damping = 0.40f, preDelayMs = 28f, stereoWidth = 1.25f, wetDry = 0.30f),
          ),
      ),
      ChannelStripPreset(
        id = "factory_ambient_delay",
        name = "Ambient Delay",
        category = "Ping Pong Delay",
        isFactory = true,
        rack =
          TrackPluginRack(
            chorus = ChorusSettings(enabled = true, rateHz = 0.5f, depthMs = 4.0f, wetDry = 0.25f),
            reverb = ReverbSettings(enabled = true, roomSize = 0.82f, damping = 0.35f, preDelayMs = 35f, wetDry = 0.34f),
            pingPongDelay = PingPongDelaySettings(enabled = true, delayTimeMs = 500f, feedback = 0.65f, mix = 0.44f, stereoWidth = 1.6f, highCutHz = 4800f),
          ),
      ),
    )

  private fun serializeProject(p: DawProject): JSONObject =
    JSONObject().apply {
      put("id", p.id)
      put("name", p.name)
      put("bpm", p.bpm.toDouble())
      put("timeSigNumerator", p.timeSigNumerator)
      put("timeSigDenominator", p.timeSigDenominator)
      put("sampleRate", p.sampleRate)
      put("loopEnabled", p.loopEnabled)
      put("loopStartSample", p.loopStartSample)
      put("loopEndSample", p.loopEndSample)
      put("lastModifiedEpochMs", p.lastModifiedEpochMs)
      put("master", serializeMaster(p.master))
      put("tracks", JSONArray().apply { p.tracks.forEach { put(serializeTrack(it)) } })
    }

  private fun deserializeProject(obj: JSONObject): DawProject {
    val tracksArr = obj.getJSONArray("tracks")
    val tracks = (0 until tracksArr.length()).map { deserializeTrack(tracksArr.getJSONObject(it)) }
    return DawProject(
      id = obj.getString("id"),
      name = obj.getString("name"),
      bpm = obj.optDouble("bpm", 120.0).toFloat(),
      timeSigNumerator = obj.optInt("timeSigNumerator", 4),
      timeSigDenominator = obj.optInt("timeSigDenominator", 4),
      sampleRate = obj.optInt("sampleRate", 48000),
      loopEnabled = obj.optBoolean("loopEnabled", false),
      loopStartSample = obj.optLong("loopStartSample", 0L),
      loopEndSample = obj.optLong("loopEndSample", 48000L * 8L),
      tracks = tracks,
      master = obj.optJSONObject("master")?.let { deserializeMaster(it) } ?: MasterBusSettings(),
      lastModifiedEpochMs = obj.optLong("lastModifiedEpochMs", System.currentTimeMillis()),
    )
  }

  private fun serializeMaster(m: MasterBusSettings): JSONObject =
    JSONObject().apply {
      put("volumeGain", m.volumeGain.toDouble())
      put("rack", serializeRack(m.rack))
      put("sendReverb", serializeReverb(m.sendReverb))
      put("sendDelay", serializePingPong(m.sendDelay))
    }

  private fun deserializeMaster(obj: JSONObject): MasterBusSettings =
    MasterBusSettings(
      volumeGain = obj.optDouble("volumeGain", 1.0).toFloat(),
      rack = obj.optJSONObject("rack")?.let { deserializeRack(it) } ?: TrackPluginRack(),
      sendReverb = obj.optJSONObject("sendReverb")?.let { deserializeReverb(it) } ?: ReverbSettings(enabled = true),
      sendDelay = obj.optJSONObject("sendDelay")?.let { deserializePingPong(it) } ?: PingPongDelaySettings(enabled = true),
    )

  private fun serializeTrack(t: AudioTrack): JSONObject =
    JSONObject().apply {
      put("id", t.id)
      put("name", t.name)
      put("colorHex", t.colorHex)
      put("volumeGain", t.volumeGain.toDouble())
      put("pan", t.pan.toDouble())
      put("muted", t.muted)
      put("solo", t.solo)
      put("armed", t.armed)
      put("monitorEnabled", t.monitorEnabled)
      put("sendReverbLevel", t.sendReverbLevel.toDouble())
      put("sendDelayLevel", t.sendDelayLevel.toDouble())
      put("rack", serializeRack(t.rack))
      put("clips", JSONArray().apply { t.clips.forEach { put(serializeClip(it)) } })
    }

  private fun deserializeTrack(obj: JSONObject): AudioTrack {
    val clipsArr = obj.optJSONArray("clips") ?: JSONArray()
    val clips = (0 until clipsArr.length()).map { deserializeClip(clipsArr.getJSONObject(it)) }
    return AudioTrack(
      id = obj.getString("id"),
      name = obj.getString("name"),
      colorHex = obj.optLong("colorHex", DawProject.TRACK_COLORS[0]),
      volumeGain = obj.optDouble("volumeGain", 0.85).toFloat(),
      pan = obj.optDouble("pan", 0.0).toFloat(),
      muted = obj.optBoolean("muted", false),
      solo = obj.optBoolean("solo", false),
      armed = obj.optBoolean("armed", false),
      monitorEnabled = obj.optBoolean("monitorEnabled", false),
      sendReverbLevel = obj.optDouble("sendReverbLevel", 0.0).toFloat(),
      sendDelayLevel = obj.optDouble("sendDelayLevel", 0.0).toFloat(),
      rack = obj.optJSONObject("rack")?.let { deserializeRack(it) } ?: TrackPluginRack(),
      clips = clips,
    )
  }

  private fun serializeClip(c: AudioClip): JSONObject =
    JSONObject().apply {
      put("id", c.id)
      put("name", c.name)
      put("fileName", c.fileName)
      put("startSample", c.startSample)
      put("sourceOffsetSample", c.sourceOffsetSample)
      put("lengthSamples", c.lengthSamples)
      put("sampleRate", c.sampleRate)
      put("gainMultiplier", c.gainMultiplier.toDouble())
      put("fadeInSamples", c.fadeInSamples)
      put("fadeOutSamples", c.fadeOutSamples)
      put("waveformPeaks", JSONArray().apply { c.waveformPeaks.forEach { put(it.toDouble()) } })
    }

  private fun deserializeClip(obj: JSONObject): AudioClip {
    val peaksArr = obj.optJSONArray("waveformPeaks") ?: JSONArray()
    val peaks = FloatArray(peaksArr.length()) { i -> peaksArr.optDouble(i, 0.0).toFloat() }
    return AudioClip(
      id = obj.getString("id"),
      name = obj.getString("name"),
      fileName = obj.getString("fileName"),
      startSample = obj.optLong("startSample", 0L),
      sourceOffsetSample = obj.optLong("sourceOffsetSample", 0L),
      lengthSamples = obj.optLong("lengthSamples", 0L),
      sampleRate = obj.optInt("sampleRate", 48000),
      gainMultiplier = obj.optDouble("gainMultiplier", 1.0).toFloat(),
      fadeInSamples = obj.optLong("fadeInSamples", 0L),
      fadeOutSamples = obj.optLong("fadeOutSamples", 0L),
      waveformPeaks = peaks,
    )
  }

  private fun serializeRack(r: TrackPluginRack): JSONObject =
    JSONObject().apply {
      put("pingPongDelay", serializePingPong(r.pingPongDelay))
      put("dualEcho", serializeDualEcho(r.dualEcho))
      put("stereoDelay", serializeStereoDelay(r.stereoDelay))
      put("eq", serializeEq(r.eq))
      put("compressor", serializeComp(r.compressor))
      put("reverb", serializeReverb(r.reverb))
      put("noiseGate", JSONObject().apply {
        put("enabled", r.noiseGate.enabled); put("thresholdDb", r.noiseGate.thresholdDb.toDouble())
        put("attackMs", r.noiseGate.attackMs.toDouble()); put("holdMs", r.noiseGate.holdMs.toDouble())
        put("releaseMs", r.noiseGate.releaseMs.toDouble()); put("rangeDb", r.noiseGate.rangeDb.toDouble())
      })
      put("chorus", JSONObject().apply {
        put("enabled", r.chorus.enabled); put("rateHz", r.chorus.rateHz.toDouble())
        put("depthMs", r.chorus.depthMs.toDouble()); put("delayMs", r.chorus.delayMs.toDouble())
        put("feedback", r.chorus.feedback.toDouble()); put("wetDry", r.chorus.wetDry.toDouble())
      })
      put("flanger", JSONObject().apply {
        put("enabled", r.flanger.enabled); put("rateHz", r.flanger.rateHz.toDouble())
        put("depth", r.flanger.depth.toDouble()); put("manualDelayMs", r.flanger.manualDelayMs.toDouble())
        put("feedback", r.flanger.feedback.toDouble()); put("wetDry", r.flanger.wetDry.toDouble())
      })
      put("phaser", JSONObject().apply {
        put("enabled", r.phaser.enabled); put("rateHz", r.phaser.rateHz.toDouble())
        put("depth", r.phaser.depth.toDouble()); put("centerFreqHz", r.phaser.centerFreqHz.toDouble())
        put("feedback", r.phaser.feedback.toDouble()); put("wetDry", r.phaser.wetDry.toDouble())
      })
      put("limiter", JSONObject().apply {
        put("enabled", r.limiter.enabled); put("ceilingDb", r.limiter.ceilingDb.toDouble())
        put("driveDb", r.limiter.driveDb.toDouble()); put("releaseMs", r.limiter.releaseMs.toDouble())
      })
      put("distortion", JSONObject().apply {
        put("enabled", r.distortion.enabled); put("type", r.distortion.type.name)
        put("drive", r.distortion.drive.toDouble()); put("toneHz", r.distortion.toneHz.toDouble())
        put("outputGainDb", r.distortion.outputGainDb.toDouble()); put("wetDry", r.distortion.wetDry.toDouble())
      })
      put("hpf", JSONObject().apply {
        put("enabled", r.highPassFilter.enabled); put("cutoffHz", r.highPassFilter.cutoffHz.toDouble())
        put("resonanceQ", r.highPassFilter.resonanceQ.toDouble())
      })
      put("lpf", JSONObject().apply {
        put("enabled", r.lowPassFilter.enabled); put("cutoffHz", r.lowPassFilter.cutoffHz.toDouble())
        put("resonanceQ", r.lowPassFilter.resonanceQ.toDouble())
      })
    }

  private fun deserializeRack(obj: JSONObject): TrackPluginRack {
    val ng = obj.optJSONObject("noiseGate")
    val ch = obj.optJSONObject("chorus")
    val fl = obj.optJSONObject("flanger")
    val ph = obj.optJSONObject("phaser")
    val lm = obj.optJSONObject("limiter")
    val ds = obj.optJSONObject("distortion")
    val hp = obj.optJSONObject("hpf")
    val lp = obj.optJSONObject("lpf")
    return TrackPluginRack(
      pingPongDelay = obj.optJSONObject("pingPongDelay")?.let { deserializePingPong(it) } ?: PingPongDelaySettings(enabled = false),
      dualEcho = obj.optJSONObject("dualEcho")?.let { deserializeDualEcho(it) } ?: DualEchoSettings(enabled = false),
      stereoDelay = obj.optJSONObject("stereoDelay")?.let { deserializeStereoDelay(it) } ?: StereoDelayPluginSettings(enabled = false),
      eq = obj.optJSONObject("eq")?.let { deserializeEq(it) } ?: EqSettings(),
      compressor = obj.optJSONObject("compressor")?.let { deserializeComp(it) } ?: CompressorSettings(),
      reverb = obj.optJSONObject("reverb")?.let { deserializeReverb(it) } ?: ReverbSettings(),
      noiseGate = if (ng != null) NoiseGateSettings(ng.optBoolean("enabled"), ng.optDouble("thresholdDb", -42.0).toFloat(), ng.optDouble("attackMs", 2.0).toFloat(), ng.optDouble("holdMs", 45.0).toFloat(), ng.optDouble("releaseMs", 120.0).toFloat(), ng.optDouble("rangeDb", -60.0).toFloat()) else NoiseGateSettings(),
      chorus = if (ch != null) ChorusSettings(ch.optBoolean("enabled"), ch.optDouble("rateHz", 0.85).toFloat(), ch.optDouble("depthMs", 3.5).toFloat(), ch.optDouble("delayMs", 12.0).toFloat(), ch.optDouble("feedback", 0.15).toFloat(), ch.optDouble("wetDry", 0.35).toFloat()) else ChorusSettings(),
      flanger = if (fl != null) FlangerSettings(fl.optBoolean("enabled"), fl.optDouble("rateHz", 0.45).toFloat(), fl.optDouble("depth", 0.65).toFloat(), fl.optDouble("manualDelayMs", 2.0).toFloat(), fl.optDouble("feedback", 0.55).toFloat(), fl.optDouble("wetDry", 0.45).toFloat()) else FlangerSettings(),
      phaser = if (ph != null) PhaserSettings(ph.optBoolean("enabled"), ph.optDouble("rateHz", 0.6).toFloat(), ph.optDouble("depth", 0.7).toFloat(), ph.optDouble("centerFreqHz", 900.0).toFloat(), ph.optDouble("feedback", 0.45).toFloat(), ph.optDouble("wetDry", 0.45).toFloat()) else PhaserSettings(),
      limiter = if (lm != null) LimiterSettings(lm.optBoolean("enabled"), lm.optDouble("ceilingDb", -0.3).toFloat(), lm.optDouble("driveDb", 2.0).toFloat(), lm.optDouble("releaseMs", 60.0).toFloat()) else LimiterSettings(),
      distortion = if (ds != null) DistortionSettings(ds.optBoolean("enabled"), DistortionType.valueOf(ds.optString("type", DistortionType.WARM_TAPE.name)), ds.optDouble("drive", 0.35).toFloat(), ds.optDouble("toneHz", 5500.0).toFloat(), ds.optDouble("outputGainDb", 0.0).toFloat(), ds.optDouble("wetDry", 0.5).toFloat()) else DistortionSettings(),
      highPassFilter = if (hp != null) HighPassFilterSettings(hp.optBoolean("enabled"), hp.optDouble("cutoffHz", 80.0).toFloat(), hp.optDouble("resonanceQ", 0.707).toFloat()) else HighPassFilterSettings(),
      lowPassFilter = if (lp != null) LowPassFilterSettings(lp.optBoolean("enabled"), lp.optDouble("cutoffHz", 12000.0).toFloat(), lp.optDouble("resonanceQ", 0.707).toFloat()) else LowPassFilterSettings(),
    )
  }

  private fun serializePingPong(d: PingPongDelaySettings): JSONObject =
    JSONObject().apply {
      put("enabled", d.enabled)
      put("delayTimeMs", d.delayTimeMs.toDouble())
      put("rightDelayTimeMs", d.rightDelayTimeMs.toDouble())
      put("independentRightTiming", d.independentRightTiming)
      put("feedback", d.feedback.toDouble())
      put("wetLevel", d.wetLevel.toDouble())
      put("dryLevel", d.dryLevel.toDouble())
      put("mix", d.mix.toDouble())
      put("stereoWidth", d.stereoWidth.toDouble())
      put("inputGainDb", d.inputGainDb.toDouble())
      put("outputGainDb", d.outputGainDb.toDouble())
      put("syncMode", d.syncMode)
      put("syncDivision", d.syncDivision.name)
      put("rightSyncDivision", d.rightSyncDivision.name)
      put("highCutHz", d.highCutHz.toDouble())
    }

  private fun deserializePingPong(obj: JSONObject): PingPongDelaySettings =
    PingPongDelaySettings(
      enabled = obj.optBoolean("enabled", false),
      delayTimeMs = obj.optDouble("delayTimeMs", 375.0).toFloat(),
      rightDelayTimeMs = obj.optDouble("rightDelayTimeMs", 375.0).toFloat(),
      independentRightTiming = obj.optBoolean("independentRightTiming", false),
      feedback = obj.optDouble("feedback", 0.48).toFloat(),
      wetLevel = obj.optDouble("wetLevel", 1.0).toFloat(),
      dryLevel = obj.optDouble("dryLevel", 1.0).toFloat(),
      mix = obj.optDouble("mix", 0.35).toFloat(),
      stereoWidth = obj.optDouble("stereoWidth", 1.35).toFloat(),
      inputGainDb = obj.optDouble("inputGainDb", 0.0).toFloat(),
      outputGainDb = obj.optDouble("outputGainDb", 0.0).toFloat(),
      syncMode = obj.optBoolean("syncMode", false),
      syncDivision = DelaySyncDivision.valueOf(obj.optString("syncDivision", DelaySyncDivision.DOTTED_EIGHTH.name)),
      rightSyncDivision = DelaySyncDivision.valueOf(obj.optString("rightSyncDivision", DelaySyncDivision.DOTTED_EIGHTH.name)),
      highCutHz = obj.optDouble("highCutHz", 6800.0).toFloat(),
    )

  private fun serializeDualEcho(d: DualEchoSettings): JSONObject =
    JSONObject().apply {
      put("enabled", d.enabled)
      put("delay1TimeMs", d.delay1TimeMs.toDouble())
      put("delay2TimeMs", d.delay2TimeMs.toDouble())
      put("delay1Feedback", d.delay1Feedback.toDouble())
      put("delay2Feedback", d.delay2Feedback.toDouble())
      put("delay1Pan", d.delay1Pan.toDouble())
      put("delay2Pan", d.delay2Pan.toDouble())
      put("wetDryMix", d.wetDryMix.toDouble())
      put("stereoWidth", d.stereoWidth.toDouble())
    }

  private fun deserializeDualEcho(obj: JSONObject): DualEchoSettings =
    DualEchoSettings(
      enabled = obj.optBoolean("enabled", false),
      delay1TimeMs = obj.optDouble("delay1TimeMs", 240.0).toFloat(),
      delay2TimeMs = obj.optDouble("delay2TimeMs", 380.0).toFloat(),
      delay1Feedback = obj.optDouble("delay1Feedback", 0.42).toFloat(),
      delay2Feedback = obj.optDouble("delay2Feedback", 0.50).toFloat(),
      delay1Pan = obj.optDouble("delay1Pan", -0.75).toFloat(),
      delay2Pan = obj.optDouble("delay2Pan", 0.75).toFloat(),
      wetDryMix = obj.optDouble("wetDryMix", 0.35).toFloat(),
      stereoWidth = obj.optDouble("stereoWidth", 1.25).toFloat(),
    )

  private fun serializeStereoDelay(d: StereoDelayPluginSettings): JSONObject =
    JSONObject().apply {
      put("enabled", d.enabled)
      put("leftDelayTimeMs", d.leftDelayTimeMs.toDouble())
      put("rightDelayTimeMs", d.rightDelayTimeMs.toDouble())
      put("leftFeedback", d.leftFeedback.toDouble())
      put("rightFeedback", d.rightFeedback.toDouble())
      put("stereoBalance", d.stereoBalance.toDouble())
      put("wetDryMix", d.wetDryMix.toDouble())
      put("syncToBpm", d.syncToBpm)
      put("leftSyncDivision", d.leftSyncDivision.name)
      put("rightSyncDivision", d.rightSyncDivision.name)
      put("linkChannels", d.linkChannels)
    }

  private fun deserializeStereoDelay(obj: JSONObject): StereoDelayPluginSettings =
    StereoDelayPluginSettings(
      enabled = obj.optBoolean("enabled", false),
      leftDelayTimeMs = obj.optDouble("leftDelayTimeMs", 250.0).toFloat(),
      rightDelayTimeMs = obj.optDouble("rightDelayTimeMs", 500.0).toFloat(),
      leftFeedback = obj.optDouble("leftFeedback", 0.40).toFloat(),
      rightFeedback = obj.optDouble("rightFeedback", 0.45).toFloat(),
      stereoBalance = obj.optDouble("stereoBalance", 0.0).toFloat(),
      wetDryMix = obj.optDouble("wetDryMix", 0.30).toFloat(),
      syncToBpm = obj.optBoolean("syncToBpm", false),
      leftSyncDivision = DelaySyncDivision.valueOf(obj.optString("leftSyncDivision", DelaySyncDivision.EIGHTH.name)),
      rightSyncDivision = DelaySyncDivision.valueOf(obj.optString("rightSyncDivision", DelaySyncDivision.QUARTER.name)),
      linkChannels = obj.optBoolean("linkChannels", false),
    )

  private fun serializeEq(e: EqSettings): JSONObject =
    JSONObject().apply {
      put("enabled", e.enabled)
      put("bands", JSONArray().apply {
        e.bands.forEach { b ->
          put(JSONObject().apply {
            put("id", b.id); put("label", b.label); put("type", b.type.name)
            put("frequencyHz", b.frequencyHz.toDouble()); put("gainDb", b.gainDb.toDouble())
            put("q", b.q.toDouble()); put("enabled", b.enabled)
          })
        }
      })
    }

  private fun deserializeEq(obj: JSONObject): EqSettings {
    val arr = obj.optJSONArray("bands")
    val bands =
      if (arr != null && arr.length() > 0) {
        (0 until arr.length()).map { i ->
          val b = arr.getJSONObject(i)
          EqBand(
            id = b.optInt("id", i),
            label = b.optString("label", "BAND"),
            type = EqBandType.valueOf(b.optString("type", EqBandType.PEAKING.name)),
            frequencyHz = b.optDouble("frequencyHz", 1000.0).toFloat(),
            gainDb = b.optDouble("gainDb", 0.0).toFloat(),
            q = b.optDouble("q", 1.0).toFloat(),
            enabled = b.optBoolean("enabled", true),
          )
        }
      } else EqSettings.defaultBands()
    return EqSettings(enabled = obj.optBoolean("enabled", true), bands = bands)
  }

  private fun serializeComp(c: CompressorSettings): JSONObject =
    JSONObject().apply {
      put("enabled", c.enabled); put("thresholdDb", c.thresholdDb.toDouble())
      put("ratio", c.ratio.toDouble()); put("attackMs", c.attackMs.toDouble())
      put("releaseMs", c.releaseMs.toDouble()); put("makeupGainDb", c.makeupGainDb.toDouble())
    }

  private fun deserializeComp(obj: JSONObject): CompressorSettings =
    CompressorSettings(
      enabled = obj.optBoolean("enabled", false),
      thresholdDb = obj.optDouble("thresholdDb", -18.0).toFloat(),
      ratio = obj.optDouble("ratio", 3.5).toFloat(),
      attackMs = obj.optDouble("attackMs", 12.0).toFloat(),
      releaseMs = obj.optDouble("releaseMs", 140.0).toFloat(),
      makeupGainDb = obj.optDouble("makeupGainDb", 2.0).toFloat(),
    )

  private fun serializeReverb(r: ReverbSettings): JSONObject =
    JSONObject().apply {
      put("enabled", r.enabled); put("roomSize", r.roomSize.toDouble())
      put("damping", r.damping.toDouble()); put("preDelayMs", r.preDelayMs.toDouble())
      put("stereoWidth", r.stereoWidth.toDouble()); put("wetDry", r.wetDry.toDouble())
    }

  private fun deserializeReverb(obj: JSONObject): ReverbSettings =
    ReverbSettings(
      enabled = obj.optBoolean("enabled", false),
      roomSize = obj.optDouble("roomSize", 0.55).toFloat(),
      damping = obj.optDouble("damping", 0.42).toFloat(),
      preDelayMs = obj.optDouble("preDelayMs", 18.0).toFloat(),
      stereoWidth = obj.optDouble("stereoWidth", 1.0).toFloat(),
      wetDry = obj.optDouble("wetDry", 0.24).toFloat(),
    )

  private fun serializePreset(p: ChannelStripPreset): JSONObject =
    JSONObject().apply {
      put("id", p.id)
      put("name", p.name)
      put("category", p.category)
      put("isFactory", p.isFactory)
      put("rack", serializeRack(p.rack))
    }

  private fun deserializePreset(obj: JSONObject): ChannelStripPreset =
    ChannelStripPreset(
      id = obj.getString("id"),
      name = obj.getString("name"),
      category = obj.optString("category", "User"),
      isFactory = obj.optBoolean("isFactory", false),
      rack = obj.optJSONObject("rack")?.let { deserializeRack(it) } ?: TrackPluginRack(),
    )
}
