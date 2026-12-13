package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.dsp.ReferenceSynth
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.engine.LowLatencyAudioEngine
import com.example.audio.engine.RecordedAudioResult
import com.example.audio.io.AudioImporterExporter
import com.example.audio.io.ProjectRepository
import com.example.audio.io.WavCodec
import com.example.audio.model.AudioClip
import com.example.audio.model.AudioEngineDiagnostics
import com.example.audio.model.AudioTrack
import com.example.audio.model.ChannelStripPreset
import com.example.audio.model.DawProject
import com.example.audio.model.ExportConfig
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.PluginType
import com.example.audio.model.ReverbSettings
import com.example.audio.model.SavedProjectSummary
import com.example.audio.model.TrackMeterState
import com.example.audio.model.TrackPluginRack
import java.util.UUID
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioScreen(val title: String, val shortLabel: String) {
  PROJECT_WINDOW("Project Window", "Project"),
  ARRANGE("Arrangement Window", "Arrange"),
  MIXER("MixConsole", "Mixer"),
  AUDIO_EDITOR("Audio Editor", "Editor"),
  PLUGIN_MANAGER("Plugin Manager", "Plugins"),
  PRESET_BROWSER("Preset Browser", "Presets"),
  AUDIO_SETTINGS("Audio Settings", "Audio"),
}

data class ClipboardClip(
  val clip: AudioClip,
  val buffer: ClipAudioBuffer?,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = ProjectRepository(application)
  private val importerExporter = AudioImporterExporter(application)
  val audioEngine = LowLatencyAudioEngine(application)

  private val _project =
    MutableStateFlow(
      DawProject(
        sampleRate = audioEngine.configuredSampleRate,
        loopEndSample = audioEngine.configuredSampleRate * 8L,
      )
    )
  val project: StateFlow<DawProject> = _project.asStateFlow()

  private val _currentScreen = MutableStateFlow(StudioScreen.ARRANGE)
  val currentScreen: StateFlow<StudioScreen> = _currentScreen.asStateFlow()

  private val _selectedTrackId = MutableStateFlow<String>(_project.value.tracks.first().id)
  val selectedTrackId: StateFlow<String> = _selectedTrackId.asStateFlow()

  private val _selectedClipId = MutableStateFlow<String?>(null)
  val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

  private val _activePluginType = MutableStateFlow(PluginType.PING_PONG_DELAY)
  val activePluginType: StateFlow<PluginType> = _activePluginType.asStateFlow()

  private val _isMetronomeOn = MutableStateFlow(false)
  val isMetronomeOn: StateFlow<Boolean> = _isMetronomeOn.asStateFlow()

  private val _savedProjects = MutableStateFlow<List<SavedProjectSummary>>(emptyList())
  val savedProjects: StateFlow<List<SavedProjectSummary>> = _savedProjects.asStateFlow()

  private val _presets = MutableStateFlow<List<ChannelStripPreset>>(repository.factoryPresets())
  val presets: StateFlow<List<ChannelStripPreset>> = _presets.asStateFlow()

  private val _exportConfig = MutableStateFlow(ExportConfig(sampleRate = audioEngine.configuredSampleRate))
  val exportConfig: StateFlow<ExportConfig> = _exportConfig.asStateFlow()

  private val _hasAutoRecovery = MutableStateFlow(false)
  val hasAutoRecovery: StateFlow<Boolean> = _hasAutoRecovery.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  // Undo / Redo Stacks
  private val undoStack = ArrayDeque<DawProject>()
  private val redoStack = ArrayDeque<DawProject>()
  private val _canUndo = MutableStateFlow(false)
  val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
  private val _canRedo = MutableStateFlow(false)
  val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

  private val _clipboardClip = MutableStateFlow<ClipboardClip?>(null)
  val clipboardClip: StateFlow<ClipboardClip?> = _clipboardClip.asStateFlow()

  val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
  val isRecording: StateFlow<Boolean> = audioEngine.isRecording
  val playheadSample: StateFlow<Long> = audioEngine.playheadSample
  val trackMeters: StateFlow<Map<String, TrackMeterState>> = audioEngine.trackMeters
  val masterMeter: StateFlow<TrackMeterState> = audioEngine.masterMeter
  val diagnostics: StateFlow<AudioEngineDiagnostics> = audioEngine.diagnostics

  companion object {
    const val MASTER_BUS_ID = "__MASTER_BUS__"
    private const val MAX_UNDO_HISTORY = 30
  }

  init {
    audioEngine.updateProject(_project.value)
    audioEngine.setOnRecordingFinishedListener { result ->
      handleRecordedAudio(result)
    }
    refreshSavedProjects()
    refreshPresets()
    viewModelScope.launch {
      _hasAutoRecovery.value = repository.hasAutoRecovery()
    }
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun setScreen(screen: StudioScreen) {
    _currentScreen.value = screen
  }

  fun selectTrack(trackId: String) {
    _selectedTrackId.value = trackId
    val track = _project.value.tracks.find { it.id == trackId }
    if (track != null && track.clips.none { it.id == _selectedClipId.value }) {
      _selectedClipId.value = track.clips.firstOrNull()?.id
    }
  }

  fun selectClip(trackId: String, clipId: String) {
    _selectedTrackId.value = trackId
    _selectedClipId.value = clipId
  }

  fun openPluginWindow(trackOrMasterId: String, pluginType: PluginType) {
    _selectedTrackId.value = trackOrMasterId
    _activePluginType.value = pluginType
    _currentScreen.value = StudioScreen.PLUGIN_MANAGER
  }

  fun openAudioEditor(trackId: String, clipId: String) {
    _selectedTrackId.value = trackId
    _selectedClipId.value = clipId
    _currentScreen.value = StudioScreen.AUDIO_EDITOR
  }

  fun setActivePluginType(type: PluginType) {
    _activePluginType.value = type
  }

  fun setMicPermissionGranted(granted: Boolean) {
    audioEngine.setMicPermissionGranted(granted)
  }

  // --- Undo / Redo ---

  fun undo() {
    if (undoStack.isEmpty()) return
    val prev = undoStack.removeLast()
    redoStack.addLast(_project.value)
    applyProjectState(prev, recordUndo = false)
    syncUndoFlags()
    _statusMessage.value = "Undo"
  }

  fun redo() {
    if (redoStack.isEmpty()) return
    val next = redoStack.removeLast()
    undoStack.addLast(_project.value)
    applyProjectState(next, recordUndo = false)
    syncUndoFlags()
    _statusMessage.value = "Redo"
  }

  private fun syncUndoFlags() {
    _canUndo.value = undoStack.isNotEmpty()
    _canRedo.value = redoStack.isNotEmpty()
  }

  // --- Transport Controls ---

  fun togglePlayPause() = audioEngine.togglePlayPause()

  fun stopTransport() = audioEngine.stop()

  fun rewindTransport() = audioEngine.seekTo(0L)

  fun seekToSample(sample: Long) = audioEngine.seekTo(sample)

  fun toggleRecord(hasMicPermission: Boolean) {
    if (audioEngine.isRecording.value) {
      audioEngine.stopRecording()
      return
    }
    if (!hasMicPermission) {
      _statusMessage.value = "Grant microphone permission to record live audio."
      return
    }
    val armed = _project.value.tracks.any { it.armed }
    if (!armed) {
      val firstId = _project.value.tracks.firstOrNull()?.id
      if (firstId != null) {
        updateTrack(firstId, recordUndo = false) { it.copy(armed = true) }
      }
    }
    val started = audioEngine.startRecording(true)
    if (!started) {
      _statusMessage.value = "Unable to initialize microphone capture."
    }
  }

  fun toggleLoop() {
    updateProject(recordUndo = true) { it.copy(loopEnabled = !it.loopEnabled) }
  }

  fun toggleMetronome() {
    val next = !_isMetronomeOn.value
    _isMetronomeOn.value = next
    audioEngine.setMetronomeEnabled(next)
  }

  fun setBpm(bpm: Float) {
    val clamped = bpm.coerceIn(40f, 240f)
    updateProject(recordUndo = false) { it.copy(bpm = clamped) }
  }

  fun setTimeSignature(numerator: Int, denominator: Int) {
    updateProject(recordUndo = true) {
      it.copy(timeSigNumerator = numerator.coerceIn(2, 12), timeSigDenominator = denominator)
    }
  }

  // --- Track Management ---

  fun addTrack(name: String? = null) {
    val p = _project.value
    val idx = p.tracks.size + 1
    val color = DawProject.TRACK_COLORS[(idx - 1) % DawProject.TRACK_COLORS.size]
    val newTrack = AudioTrack(name = name ?: "Audio Track $idx", colorHex = color)
    updateProject(recordUndo = true) { it.copy(tracks = it.tracks + newTrack) }
    _selectedTrackId.value = newTrack.id
  }

  fun duplicateTrack(trackId: String) {
    val source = _project.value.tracks.find { it.id == trackId } ?: return
    val newClips =
      source.clips.map { clip ->
        val newClipId = UUID.randomUUID().toString()
        val buf = audioEngine.getClipAudio(clip.id)
        if (buf != null) audioEngine.putClipAudio(newClipId, buf)
        clip.copy(id = newClipId)
      }
    val dup =
      source.copy(
        id = UUID.randomUUID().toString(),
        name = "${source.name} (Copy)",
        armed = false,
        clips = newClips,
      )
    updateProject(recordUndo = true) { it.copy(tracks = it.tracks + dup) }
    _selectedTrackId.value = dup.id
    _statusMessage.value = "Duplicated '${source.name}'."
  }

  fun deleteTrack(trackId: String) {
    val p = _project.value
    if (p.tracks.size <= 1) {
      _statusMessage.value = "At least one track must remain in the project."
      return
    }
    val remaining = p.tracks.filterNot { it.id == trackId }
    updateProject(recordUndo = true) { it.copy(tracks = remaining) }
    if (_selectedTrackId.value == trackId) {
      _selectedTrackId.value = remaining.first().id
    }
  }

  fun renameTrack(trackId: String, newName: String) {
    val trimmed = newName.trim()
    if (trimmed.isNotEmpty()) {
      updateTrack(trackId, recordUndo = true) { it.copy(name = trimmed) }
    }
  }

  fun setTrackVolume(trackId: String, gain: Float) {
    if (trackId == MASTER_BUS_ID) {
      setMasterVolume(gain)
    } else {
      updateTrack(trackId, recordUndo = false) { it.copy(volumeGain = gain.coerceIn(0f, 2.0f)) }
    }
  }

  fun setTrackPan(trackId: String, pan: Float) {
    updateTrack(trackId, recordUndo = false) { it.copy(pan = pan.coerceIn(-1f, 1f)) }
  }

  fun setTrackSends(trackId: String, reverbSend: Float? = null, delaySend: Float? = null) {
    updateTrack(trackId, recordUndo = false) { t ->
      t.copy(
        sendReverbLevel = reverbSend?.coerceIn(0f, 1f) ?: t.sendReverbLevel,
        sendDelayLevel = delaySend?.coerceIn(0f, 1f) ?: t.sendDelayLevel,
      )
    }
  }

  fun toggleMute(trackId: String) {
    updateTrack(trackId, recordUndo = true) { it.copy(muted = !it.muted) }
  }

  fun toggleSolo(trackId: String) {
    updateTrack(trackId, recordUndo = true) { it.copy(solo = !it.solo) }
  }

  fun toggleArm(trackId: String) {
    updateTrack(trackId, recordUndo = true) { it.copy(armed = !it.armed) }
  }

  fun toggleMonitor(trackId: String) {
    updateTrack(trackId, recordUndo = true) { it.copy(monitorEnabled = !it.monitorEnabled) }
  }

  fun setMasterVolume(gain: Float) {
    updateProject(recordUndo = false) { it.copy(master = it.master.copy(volumeGain = gain.coerceIn(0f, 2.0f))) }
  }

  // --- Region Editing (Cut, Copy, Paste, Split, Trim, Fade, Normalize) ---

  fun cutSelectedClip() {
    val (track, clip) = findSelectedClip() ?: return
    _clipboardClip.value = ClipboardClip(clip, audioEngine.getClipAudio(clip.id))
    updateTrack(track.id, recordUndo = true) { t -> t.copy(clips = t.clips.filterNot { it.id == clip.id }) }
    _selectedClipId.value = null
    _statusMessage.value = "Cut '${clip.name}'."
  }

  fun copySelectedClip() {
    val (_, clip) = findSelectedClip() ?: return
    _clipboardClip.value = ClipboardClip(clip, audioEngine.getClipAudio(clip.id))
    _statusMessage.value = "Copied '${clip.name}'."
  }

  fun pasteClipAtPlayhead() {
    val cb = _clipboardClip.value ?: return
    val targetTrackId =
      if (_project.value.tracks.any { it.id == _selectedTrackId.value }) _selectedTrackId.value
      else _project.value.tracks.first().id
    val newId = UUID.randomUUID().toString()
    if (cb.buffer != null) {
      audioEngine.putClipAudio(newId, cb.buffer)
    }
    val pasted = cb.clip.copy(id = newId, startSample = audioEngine.playheadSample.value)
    updateTrack(targetTrackId, recordUndo = true) { t -> t.copy(clips = t.clips + pasted) }
    _selectedClipId.value = newId
    _statusMessage.value = "Pasted '${pasted.name}'."
  }

  fun splitSelectedClipAtPlayhead() {
    val (track, clip) = findSelectedClip() ?: return
    val splitPos = audioEngine.playheadSample.value
    val clipEnd = clip.startSample + clip.lengthSamples
    if (splitPos <= clip.startSample + 256 || splitPos >= clipEnd - 256) {
      _statusMessage.value = "Move playhead inside '${clip.name}' to split."
      return
    }
    val firstLen = splitPos - clip.startSample
    val secondLen = clip.lengthSamples - firstLen
    val buf = audioEngine.getClipAudio(clip.id)

    val leftPeaks =
      if (buf != null) LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right, clip.sourceOffsetSample, firstLen, clip.gainMultiplier)
      else clip.waveformPeaks
    val rightOffset = clip.sourceOffsetSample + firstLen
    val rightPeaks =
      if (buf != null) LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right, rightOffset, secondLen, clip.gainMultiplier)
      else clip.waveformPeaks

    val clipA = clip.copy(lengthSamples = firstLen, fadeOutSamples = minOf(clip.fadeOutSamples, firstLen / 2), waveformPeaks = leftPeaks)
    val clipBId = UUID.randomUUID().toString()
    if (buf != null) audioEngine.putClipAudio(clipBId, buf)
    val clipB =
      clip.copy(
        id = clipBId,
        name = "${clip.name} (2)",
        startSample = splitPos,
        sourceOffsetSample = rightOffset,
        lengthSamples = secondLen,
        fadeInSamples = minOf(clip.fadeInSamples, secondLen / 2),
        waveformPeaks = rightPeaks,
      )

    updateTrack(track.id, recordUndo = true) { t ->
      t.copy(clips = t.clips.flatMap { if (it.id == clip.id) listOf(clipA, clipB) else listOf(it) })
    }
    _selectedClipId.value = clipB.id
    _statusMessage.value = "Split '${clip.name}' at playhead."
  }

  fun trimClip(trackId: String, clipId: String, newStartOffset: Long, newLengthSamples: Long) {
    val buf = audioEngine.getClipAudio(clipId)
    val maxTotal = buf?.left?.size?.toLong() ?: Long.MAX_VALUE
    val clampedOffset = newStartOffset.coerceIn(0L, (maxTotal - 256L).coerceAtLeast(0L))
    val clampedLen = newLengthSamples.coerceIn(256L, (maxTotal - clampedOffset).coerceAtLeast(256L))
    updateTrack(trackId, recordUndo = true) { t ->
      t.copy(
        clips =
          t.clips.map { c ->
            if (c.id == clipId) {
              val peaks =
                if (buf != null) LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right, clampedOffset, clampedLen, c.gainMultiplier)
                else c.waveformPeaks
              c.copy(sourceOffsetSample = clampedOffset, lengthSamples = clampedLen, waveformPeaks = peaks)
            } else c
          }
      )
    }
  }

  fun updateClipProperties(trackId: String, clipId: String, startSample: Long? = null, gainMultiplier: Float? = null, fadeInSamples: Long? = null, fadeOutSamples: Long? = null) {
    val buf = audioEngine.getClipAudio(clipId)
    updateTrack(trackId, recordUndo = false) { t ->
      t.copy(
        clips =
          t.clips.map { c ->
            if (c.id == clipId) {
              val nextGain = gainMultiplier?.coerceIn(0.1f, 3.0f) ?: c.gainMultiplier
              val peaks =
                if (buf != null && gainMultiplier != null) {
                  LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right, c.sourceOffsetSample, c.lengthSamples, nextGain)
                } else c.waveformPeaks
              c.copy(
                startSample = startSample?.coerceAtLeast(0L) ?: c.startSample,
                gainMultiplier = nextGain,
                fadeInSamples = fadeInSamples?.coerceIn(0L, c.lengthSamples / 2) ?: c.fadeInSamples,
                fadeOutSamples = fadeOutSamples?.coerceIn(0L, c.lengthSamples / 2) ?: c.fadeOutSamples,
                waveformPeaks = peaks,
              )
            } else c
          }
      )
    }
  }

  fun normalizeClip(trackId: String, clipId: String) {
    val buf = audioEngine.getClipAudio(clipId) ?: return
    val normalized = WavCodec.normalize(buf, 0.95f)
    audioEngine.putClipAudio(clipId, normalized)
    val track = _project.value.tracks.find { it.id == trackId } ?: return
    val clip = track.clips.find { it.id == clipId } ?: return
    viewModelScope.launch {
      repository.saveClipWav(_project.value.id, clip.fileName, normalized)
      val peaks = LowLatencyAudioEngine.computeWaveformPeaks(normalized.left, normalized.right, clip.sourceOffsetSample, clip.lengthSamples, 1.0f)
      updateTrack(trackId, recordUndo = true) { t ->
        t.copy(clips = t.clips.map { if (it.id == clipId) it.copy(gainMultiplier = 1.0f, waveformPeaks = peaks) else it })
      }
      _statusMessage.value = "Normalized '${clip.name}' to -0.4 dBFS."
    }
  }

  fun deleteClip(trackId: String, clipId: String) {
    updateTrack(trackId, recordUndo = true) { track ->
      track.copy(clips = track.clips.filterNot { it.id == clipId })
    }
    if (_selectedClipId.value == clipId) _selectedClipId.value = null
  }

  fun findSelectedClip(): Pair<AudioTrack, AudioClip>? {
    val cid = _selectedClipId.value
    if (cid != null) {
      for (t in _project.value.tracks) {
        val c = t.clips.find { it.id == cid }
        if (c != null) return t to c
      }
    }
    val selTrack = _project.value.tracks.find { it.id == _selectedTrackId.value } ?: return null
    val firstClip = selTrack.clips.firstOrNull() ?: return null
    return selTrack to firstClip
  }

  // --- Recording, Reference Synthesis, Import & Export ---

  private fun handleRecordedAudio(result: RecordedAudioResult) {
    viewModelScope.launch {
      val clipId = UUID.randomUUID().toString()
      val fileName = "rec_${clipId.take(8)}.wav"
      val buf = ClipAudioBuffer(result.left, result.right, result.sampleRate)
      repository.saveClipWav(_project.value.id, fileName, buf)
      audioEngine.putClipAudio(clipId, buf)

      val peaks = LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right)
      val clip =
        AudioClip(
          id = clipId,
          name = "Mic Take",
          fileName = fileName,
          startSample = result.startSample,
          lengthSamples = buf.left.size.toLong(),
          sampleRate = buf.sampleRate,
          waveformPeaks = peaks,
        )
      updateTrack(result.trackId, recordUndo = true) { it.copy(clips = it.clips + clip) }
      _selectedClipId.value = clipId
      _statusMessage.value = "Recorded audio clip added to track."
    }
  }

  fun addSynthesizedClip(trackId: String, patch: ReferenceSynth.SynthPatch) {
    viewModelScope.launch {
      _isBusy.value = true
      val p = _project.value
      val synthesized = ReferenceSynth.synthesize(patch, p.bpm, p.sampleRate, bars = 4)
      val buf = ClipAudioBuffer(synthesized.left, synthesized.right, synthesized.sampleRate)
      val clipId = UUID.randomUUID().toString()
      val fileName = "synth_${clipId.take(8)}.wav"
      repository.saveClipWav(p.id, fileName, buf)
      audioEngine.putClipAudio(clipId, buf)

      val peaks = LowLatencyAudioEngine.computeWaveformPeaks(buf.left, buf.right)
      val clip =
        AudioClip(
          id = clipId,
          name = patch.label,
          fileName = fileName,
          startSample = 0L,
          lengthSamples = buf.left.size.toLong(),
          sampleRate = buf.sampleRate,
          waveformPeaks = peaks,
        )
      updateTrack(trackId, recordUndo = true) { it.copy(clips = it.clips + clip) }
      _selectedClipId.value = clipId
      _isBusy.value = false
      _statusMessage.value = "Generated '${patch.label}' on track."
    }
  }

  fun importAudioFromUri(uri: Uri, targetTrackId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      val p = _project.value
      val imported = importerExporter.importAudio(uri, p.sampleRate)
      if (imported == null) {
        _isBusy.value = false
        _statusMessage.value = "Could not decode selected audio file."
        return@launch
      }
      val clipId = UUID.randomUUID().toString()
      val fileName = "imp_${clipId.take(8)}.wav"
      repository.saveClipWav(p.id, fileName, imported.buffer)
      audioEngine.putClipAudio(clipId, imported.buffer)

      val peaks = LowLatencyAudioEngine.computeWaveformPeaks(imported.buffer.left, imported.buffer.right)
      val clip =
        AudioClip(
          id = clipId,
          name = imported.displayName.substringBeforeLast('.').ifBlank { "Imported Audio" },
          fileName = fileName,
          startSample = audioEngine.playheadSample.value,
          lengthSamples = imported.buffer.left.size.toLong(),
          sampleRate = imported.buffer.sampleRate,
          waveformPeaks = peaks,
        )
      updateTrack(targetTrackId, recordUndo = true) { it.copy(clips = it.clips + clip) }
      _selectedClipId.value = clipId
      _isBusy.value = false
      _statusMessage.value = "Imported '${clip.name}'."
    }
  }

  fun updateExportConfig(transform: (ExportConfig) -> ExportConfig) {
    _exportConfig.update(transform)
  }

  fun exportMixdownToUri(uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      val cfg = _exportConfig.value
      val mixdown = audioEngine.renderMixdown(_project.value, cfg.sampleRate)
      val ok = importerExporter.exportMixdown(uri, mixdown, cfg)
      _isBusy.value = false
      _statusMessage.value =
        if (ok) "Exported ${cfg.format.label} successfully." else "Failed to export mixdown."
    }
  }

  // --- Plugin Rack & Send Bus Updates ---

  fun updateSelectedRack(recordUndo: Boolean = false, transform: (TrackPluginRack) -> TrackPluginRack) {
    val id = _selectedTrackId.value
    if (id == MASTER_BUS_ID) {
      updateProject(recordUndo = recordUndo) { it.copy(master = it.master.copy(rack = transform(it.master.rack))) }
    } else {
      updateTrack(id, recordUndo = recordUndo) { it.copy(rack = transform(it.rack)) }
    }
  }

  fun togglePluginBypass(trackOrMasterId: String, type: PluginType) {
    val transform: (TrackPluginRack) -> TrackPluginRack = { r ->
      when (type) {
        PluginType.PING_PONG_DELAY -> r.copy(pingPongDelay = r.pingPongDelay.copy(enabled = !r.pingPongDelay.enabled))
        PluginType.DUAL_ECHO -> r.copy(dualEcho = r.dualEcho.copy(enabled = !r.dualEcho.enabled))
        PluginType.STEREO_DELAY -> r.copy(stereoDelay = r.stereoDelay.copy(enabled = !r.stereoDelay.enabled))
        PluginType.PARAMETRIC_EQ -> r.copy(eq = r.eq.copy(enabled = !r.eq.enabled))
        PluginType.HIGH_PASS_FILTER -> r.copy(highPassFilter = r.highPassFilter.copy(enabled = !r.highPassFilter.enabled))
        PluginType.LOW_PASS_FILTER -> r.copy(lowPassFilter = r.lowPassFilter.copy(enabled = !r.lowPassFilter.enabled))
        PluginType.COMPRESSOR -> r.copy(compressor = r.compressor.copy(enabled = !r.compressor.enabled))
        PluginType.NOISE_GATE -> r.copy(noiseGate = r.noiseGate.copy(enabled = !r.noiseGate.enabled))
        PluginType.LIMITER -> r.copy(limiter = r.limiter.copy(enabled = !r.limiter.enabled))
        PluginType.REVERB -> r.copy(reverb = r.reverb.copy(enabled = !r.reverb.enabled))
        PluginType.CHORUS -> r.copy(chorus = r.chorus.copy(enabled = !r.chorus.enabled))
        PluginType.FLANGER -> r.copy(flanger = r.flanger.copy(enabled = !r.flanger.enabled))
        PluginType.PHASER -> r.copy(phaser = r.phaser.copy(enabled = !r.phaser.enabled))
        PluginType.DISTORTION -> r.copy(distortion = r.distortion.copy(enabled = !r.distortion.enabled))
      }
    }
    if (trackOrMasterId == MASTER_BUS_ID) {
      updateProject(recordUndo = true) { it.copy(master = it.master.copy(rack = transform(it.master.rack))) }
    } else {
      updateTrack(trackOrMasterId, recordUndo = true) { it.copy(rack = transform(it.rack)) }
    }
  }

  fun updateMasterSendReverb(transform: (ReverbSettings) -> ReverbSettings) {
    updateProject(recordUndo = false) { it.copy(master = it.master.copy(sendReverb = transform(it.master.sendReverb))) }
  }

  fun updateMasterSendDelay(transform: (PingPongDelaySettings) -> PingPongDelaySettings) {
    updateProject(recordUndo = false) { it.copy(master = it.master.copy(sendDelay = transform(it.master.sendDelay))) }
  }

  // --- Audio Settings ---

  fun configureAudioEngine(sampleRate: Int, framesPerBuffer: Int) {
    audioEngine.reconfigureAudioStream(sampleRate, framesPerBuffer)
    updateProject(recordUndo = false) { it.copy(sampleRate = sampleRate) }
    _exportConfig.update { it.copy(sampleRate = sampleRate) }
    _statusMessage.value = "Audio engine set to $sampleRate Hz / $framesPerBuffer frames."
  }

  fun selectOutputDevice(deviceId: Int?) {
    audioEngine.selectOutputDevice(deviceId)
  }

  fun selectInputDevice(deviceId: Int?) {
    audioEngine.selectInputDevice(deviceId)
  }

  // --- Preset Management ---

  fun applyPresetToSelected(preset: ChannelStripPreset) {
    updateSelectedRack(recordUndo = true) { preset.rack }
    _statusMessage.value = "Loaded preset '${preset.name}'."
  }

  fun saveSelectedAsPreset(name: String, category: String = "User") {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    val p = _project.value
    val id = _selectedTrackId.value
    val rack =
      if (id == MASTER_BUS_ID) p.master.rack
      else p.tracks.find { it.id == id }?.rack ?: return

    val preset =
      ChannelStripPreset(
        id = "user_${UUID.randomUUID().toString().take(8)}",
        name = trimmed,
        category = category,
        isFactory = false,
        rack = rack,
      )
    viewModelScope.launch {
      repository.savePreset(preset)
      refreshPresets()
      _statusMessage.value = "Saved preset '${preset.name}'."
    }
  }

  fun deletePreset(presetId: String) {
    viewModelScope.launch {
      repository.deletePreset(presetId)
      refreshPresets()
    }
  }

  private fun refreshPresets() {
    viewModelScope.launch {
      _presets.value = repository.listPresets()
    }
  }

  // --- Project Management & Auto-Recovery ---

  fun renameProject(newName: String) {
    val trimmed = newName.trim()
    if (trimmed.isNotEmpty()) {
      updateProject(recordUndo = true) { it.copy(name = trimmed) }
    }
  }

  fun saveCurrentProject() {
    viewModelScope.launch {
      _isBusy.value = true
      val ok = repository.saveProject(_project.value)
      repository.saveAutoRecovery(_project.value)
      refreshSavedProjects()
      _isBusy.value = false
      _statusMessage.value = if (ok) "Saved '${_project.value.name}'." else "Failed to save project."
    }
  }

  fun saveProjectAs(newName: String) {
    viewModelScope.launch {
      _isBusy.value = true
      val newId = UUID.randomUUID().toString()
      val oldId = _project.value.id
      val renamed = _project.value.copy(id = newId, name = newName.trim().ifBlank { "Studio Copy" })
      // Copy clip wavs into new project directory
      for (track in renamed.tracks) {
        for (clip in track.clips) {
          val buf = audioEngine.getClipAudio(clip.id) ?: repository.loadClipWav(oldId, clip.fileName, renamed.sampleRate)
          if (buf != null) repository.saveClipWav(newId, clip.fileName, buf)
        }
      }
      _project.value = renamed
      audioEngine.updateProject(renamed)
      val ok = repository.saveProject(renamed)
      refreshSavedProjects()
      _isBusy.value = false
      _statusMessage.value = if (ok) "Saved as '${renamed.name}'." else "Save As failed."
    }
  }

  fun createNewProject(name: String, bpm: Float) {
    audioEngine.stop()
    audioEngine.clearAllClipAudio()
    undoStack.clear()
    redoStack.clear()
    syncUndoFlags()
    val fresh =
      DawProject(
        name = name.trim().ifBlank { "Studio Session" },
        bpm = bpm.coerceIn(40f, 240f),
        sampleRate = audioEngine.configuredSampleRate,
        loopEndSample = audioEngine.configuredSampleRate * 8L,
      )
    _project.value = fresh
    _selectedTrackId.value = fresh.tracks.first().id
    _selectedClipId.value = null
    audioEngine.updateProject(fresh)
    _statusMessage.value = "Created project '${fresh.name}'."
  }

  fun loadSavedProject(projectId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      audioEngine.stop()
      val loaded = repository.loadProject(projectId, audioEngine.configuredSampleRate)
      if (loaded != null) {
        applyLoadedProject(loaded.first, loaded.second)
        _statusMessage.value = "Opened '${loaded.first.name}'."
      } else {
        _statusMessage.value = "Failed to open project."
      }
      _isBusy.value = false
    }
  }

  fun restoreAutoRecovery() {
    viewModelScope.launch {
      _isBusy.value = true
      audioEngine.stop()
      val loaded = repository.loadAutoRecovery(audioEngine.configuredSampleRate)
      if (loaded != null) {
        applyLoadedProject(loaded.first, loaded.second)
        _statusMessage.value = "Recovered session '${loaded.first.name}'."
      } else {
        _statusMessage.value = "No recovery snapshot available."
      }
      _isBusy.value = false
    }
  }

  private fun applyLoadedProject(proj: DawProject, buffers: Map<String, ClipAudioBuffer>) {
    audioEngine.clearAllClipAudio()
    buffers.forEach { (clipId, buf) -> audioEngine.putClipAudio(clipId, buf) }
    undoStack.clear()
    redoStack.clear()
    syncUndoFlags()
    _project.value = proj
    _selectedTrackId.value = proj.tracks.firstOrNull()?.id ?: MASTER_BUS_ID
    _selectedClipId.value = proj.tracks.firstOrNull()?.clips?.firstOrNull()?.id
    audioEngine.updateProject(proj)
  }

  fun deleteSavedProject(projectId: String) {
    viewModelScope.launch {
      repository.deleteProject(projectId)
      refreshSavedProjects()
    }
  }

  fun refreshSavedProjects() {
    viewModelScope.launch {
      _savedProjects.value = repository.listSavedProjects()
    }
  }

  private fun updateProject(recordUndo: Boolean, transform: (DawProject) -> DawProject) {
    val current = _project.value
    val next = transform(current)
    if (next == current) return
    applyProjectState(next, recordUndo)
  }

  private fun applyProjectState(next: DawProject, recordUndo: Boolean) {
    if (recordUndo) {
      undoStack.addLast(_project.value)
      if (undoStack.size > MAX_UNDO_HISTORY) undoStack.removeFirst()
      redoStack.clear()
      syncUndoFlags()
    }
    _project.value = next
    audioEngine.updateProject(next)
    viewModelScope.launch { repository.saveAutoRecovery(next) }
  }

  private fun updateTrack(trackId: String, recordUndo: Boolean, transform: (AudioTrack) -> AudioTrack) {
    updateProject(recordUndo = recordUndo) { project ->
      project.copy(tracks = project.tracks.map { t -> if (t.id == trackId) transform(t) else t })
    }
  }

  override fun onCleared() {
    super.onCleared()
    audioEngine.release()
  }
}
