package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.model.AudioEngineDiagnostics
import com.example.audio.model.DawProject
import com.example.audio.model.TrackMeterState
import com.example.ui.components.StereoLedMeter
import com.example.ui.components.StudioTogglePill
import com.example.ui.components.TimecodeFormatter
import com.example.ui.screens.ArrangeScreen
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.AudioSettingsScreen
import com.example.ui.screens.MixerScreen
import com.example.ui.screens.PluginManagerScreen
import com.example.ui.screens.PresetBrowserScreen
import com.example.ui.screens.ProjectWindowScreen
import com.example.ui.theme.ConsoleElevated
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LoopViolet
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun DigitalStudioApp(
  viewModel: StudioViewModel,
  hasMicPermission: Boolean,
  onRequestMicPermission: () -> Unit,
  onLaunchAudioImport: () -> Unit,
  onLaunchMixdownExport: () -> Unit,
) {
  val project by viewModel.project.collectAsStateWithLifecycle()
  val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
  val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
  val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
  val activePluginType by viewModel.activePluginType.collectAsStateWithLifecycle()
  val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
  val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
  val playheadSample by viewModel.playheadSample.collectAsStateWithLifecycle()
  val trackMeters by viewModel.trackMeters.collectAsStateWithLifecycle()
  val masterMeter by viewModel.masterMeter.collectAsStateWithLifecycle()
  val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
  val isMetronomeOn by viewModel.isMetronomeOn.collectAsStateWithLifecycle()
  val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
  val presets by viewModel.presets.collectAsStateWithLifecycle()
  val exportConfig by viewModel.exportConfig.collectAsStateWithLifecycle()
  val hasAutoRecovery by viewModel.hasAutoRecovery.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
  val clipboardClip by viewModel.clipboardClip.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  var showQuickSavePresetDialog by remember { mutableStateOf(false) }

  val snackbarHostState = remember { SnackbarHostState() }
  BackHandler(enabled = currentScreen != StudioScreen.ARRANGE) {
    viewModel.setScreen(StudioScreen.ARRANGE)
  }
  LaunchedEffect(statusMessage) {
    val msg = statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  Scaffold(
    containerColor = ObsidianVoid,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding()) {
      // Cubase 12 Landscape Studio Header: Brand + 7-Screen Tabs + Transport & Timecode Bar
      CubaseStudioHeaderBar(
        project = project,
        currentScreen = currentScreen,
        playheadSample = playheadSample,
        diagnostics = diagnostics,
        isPlaying = isPlaying,
        isRecording = isRecording,
        metronomeOn = isMetronomeOn,
        canUndo = canUndo,
        canRedo = canRedo,
        masterMeter = masterMeter,
        isBusy = isBusy,
        onSelectScreen = { screen ->
          if (screen == StudioScreen.PROJECT_WINDOW) viewModel.refreshSavedProjects()
          viewModel.setScreen(screen)
        },
        onAdjustBpm = { delta -> viewModel.setBpm(project.bpm + delta) },
        onRewind = viewModel::rewindTransport,
        onStop = viewModel::stopTransport,
        onPlayPause = viewModel::togglePlayPause,
        onRecord = {
          if (!hasMicPermission && !isRecording) {
            onRequestMicPermission()
          } else {
            viewModel.toggleRecord(hasMicPermission)
          }
        },
        onToggleLoop = viewModel::toggleLoop,
        onToggleMetronome = viewModel::toggleMetronome,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
      )

      // Active Studio Screen (7 dedicated workspaces)
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (currentScreen) {
          StudioScreen.PROJECT_WINDOW ->
            ProjectWindowScreen(
              project = project,
              savedProjects = savedProjects,
              exportConfig = exportConfig,
              hasAutoRecovery = hasAutoRecovery,
              onNewProject = viewModel::createNewProject,
              onSaveProject = viewModel::saveCurrentProject,
              onSaveProjectAs = viewModel::saveProjectAs,
              onRenameProject = viewModel::renameProject,
              onOpenProject = viewModel::loadSavedProject,
              onDeleteProject = viewModel::deleteSavedProject,
              onRestoreAutoRecovery = viewModel::restoreAutoRecovery,
              onImportAudio = onLaunchAudioImport,
              onUpdateExportConfig = viewModel::updateExportConfig,
              onLaunchExport = onLaunchMixdownExport,
            )
          StudioScreen.ARRANGE ->
            ArrangeScreen(
              project = project,
              selectedTrackId = selectedTrackId,
              selectedClipId = selectedClipId,
              playheadSample = playheadSample,
              trackMeters = trackMeters,
              canUndo = canUndo,
              canRedo = canRedo,
              hasClipboard = clipboardClip != null,
              onSelectTrack = viewModel::selectTrack,
              onSelectClip = viewModel::selectClip,
              onOpenAudioEditor = viewModel::openAudioEditor,
              onOpenPlugin = viewModel::openPluginWindow,
              onAddTrack = { viewModel.addTrack() },
              onDuplicateTrack = viewModel::duplicateTrack,
              onDeleteTrack = viewModel::deleteTrack,
              onRenameTrack = viewModel::renameTrack,
              onSetTrackVolume = viewModel::setTrackVolume,
              onSetTrackPan = viewModel::setTrackPan,
              onSetTrackSends = viewModel::setTrackSends,
              onToggleMute = viewModel::toggleMute,
              onToggleSolo = viewModel::toggleSolo,
              onToggleArm = viewModel::toggleArm,
              onToggleMonitor = viewModel::toggleMonitor,
              onSeekToSample = viewModel::seekToSample,
              onImportAudio = onLaunchAudioImport,
              onAddSynthClip = viewModel::addSynthesizedClip,
              onDeleteClip = viewModel::deleteClip,
              onSplitClip = viewModel::splitSelectedClipAtPlayhead,
              onCutClip = viewModel::cutSelectedClip,
              onCopyClip = viewModel::copySelectedClip,
              onPasteClip = viewModel::pasteClipAtPlayhead,
              onUndo = viewModel::undo,
              onRedo = viewModel::redo,
            )
          StudioScreen.MIXER ->
            MixerScreen(
              project = project,
              selectedTrackId = selectedTrackId,
              trackMeters = trackMeters,
              masterMeter = masterMeter,
              diagnostics = diagnostics,
              onSelectTrack = viewModel::selectTrack,
              onSetTrackVolume = viewModel::setTrackVolume,
              onSetTrackPan = viewModel::setTrackPan,
              onSetTrackSends = viewModel::setTrackSends,
              onToggleMute = viewModel::toggleMute,
              onToggleSolo = viewModel::toggleSolo,
              onToggleArm = viewModel::toggleArm,
              onToggleMonitor = viewModel::toggleMonitor,
              onTogglePluginBypass = viewModel::togglePluginBypass,
              onSetMasterVolume = viewModel::setMasterVolume,
              onUpdateSendReverb = viewModel::updateMasterSendReverb,
              onUpdateSendDelay = viewModel::updateMasterSendDelay,
              onOpenPlugin = viewModel::openPluginWindow,
            )
          StudioScreen.AUDIO_EDITOR -> {
            val selectedPair = viewModel.findSelectedClip()
            val clipBuf = selectedPair?.let { viewModel.audioEngine.getClipAudio(it.second.id) }
            AudioEditorScreen(
              selectedPair = selectedPair,
              clipBuffer = clipBuf,
              playheadSample = playheadSample,
              hasClipboard = clipboardClip != null,
              onSplitAtPlayhead = viewModel::splitSelectedClipAtPlayhead,
              onCutClip = viewModel::cutSelectedClip,
              onCopyClip = viewModel::copySelectedClip,
              onPasteClip = viewModel::pasteClipAtPlayhead,
              onDeleteClip = viewModel::deleteClip,
              onTrimClip = viewModel::trimClip,
              onUpdateClipProps = viewModel::updateClipProperties,
              onNormalizeClip = viewModel::normalizeClip,
            )
          }
          StudioScreen.PLUGIN_MANAGER ->
            PluginManagerScreen(
              project = project,
              selectedTrackId = selectedTrackId,
              activePluginType = activePluginType,
              trackMeters = trackMeters,
              masterMeter = masterMeter,
              onSelectTrack = viewModel::selectTrack,
              onSelectPluginType = viewModel::setActivePluginType,
              onTogglePluginBypass = viewModel::togglePluginBypass,
              onUpdateRack = { transform -> viewModel.updateSelectedRack(recordUndo = false, transform = transform) },
              onOpenPresets = { viewModel.setScreen(StudioScreen.PRESET_BROWSER) },
              onSavePreset = { showQuickSavePresetDialog = true },
            )
          StudioScreen.PRESET_BROWSER ->
            PresetBrowserScreen(
              project = project,
              selectedTrackId = selectedTrackId,
              presets = presets,
              onSelectTrack = viewModel::selectTrack,
              onApplyPreset = viewModel::applyPresetToSelected,
              onSavePreset = viewModel::saveSelectedAsPreset,
              onDeletePreset = viewModel::deletePreset,
            )
          StudioScreen.AUDIO_SETTINGS ->
            AudioSettingsScreen(
              diagnostics = diagnostics,
              onRequestMicPermission = onRequestMicPermission,
              onRefreshDevices = { viewModel.audioEngine.refreshAudioDevices() },
              onSelectInputDevice = viewModel::selectInputDevice,
              onSelectOutputDevice = viewModel::selectOutputDevice,
              onConfigureEngine = viewModel::configureAudioEngine,
              onDismissError = { viewModel.audioEngine.clearError() },
            )
        }
      }
    }
  }

  if (showQuickSavePresetDialog) {
    var presetName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showQuickSavePresetDialog = false },
      containerColor = ConsoleElevated,
      title = { Text("Save Rack Preset", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = presetName,
          onValueChange = { presetName = it },
          label = { Text("Preset Name") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = StudioCyan, unfocusedBorderColor = HairlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (presetName.isNotBlank()) {
              viewModel.saveSelectedAsPreset(presetName.trim(), activePluginType.category)
              showQuickSavePresetDialog = false
            }
          }
        ) {
          Text("Save", color = StudioCyan, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showQuickSavePresetDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      },
    )
  }
}

@Composable
private fun CubaseStudioHeaderBar(
  project: DawProject,
  currentScreen: StudioScreen,
  playheadSample: Long,
  diagnostics: AudioEngineDiagnostics,
  isPlaying: Boolean,
  isRecording: Boolean,
  metronomeOn: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  masterMeter: TrackMeterState,
  isBusy: Boolean,
  onSelectScreen: (StudioScreen) -> Unit,
  onAdjustBpm: (Float) -> Unit,
  onRewind: () -> Unit,
  onStop: () -> Unit,
  onPlayPause: () -> Unit,
  onRecord: () -> Unit,
  onToggleLoop: () -> Unit,
  onToggleMetronome: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(RackSurface)
        .statusBarsPadding()
        .border(1.dp, SubtleDivider)
        .padding(horizontal = 8.dp, vertical = 4.dp),
  ) {
    // Row 1: Brand + Project Pill + 7-Screen Studio Switcher Tabs + Output Device Routing Badge
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = "DIGITAL STUDIO 12",
        color = CubaseBlue,
        fontFamily = StudioMonoFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
      )

      // 7-Screen Switcher Bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
      ) {
        StudioScreen.entries.forEach { screen ->
          val active = currentScreen == screen
          val icon =
            when (screen) {
              StudioScreen.PROJECT_WINDOW -> Icons.Default.FolderOpen
              StudioScreen.ARRANGE -> Icons.Default.GraphicEq
              StudioScreen.MIXER -> Icons.Default.Equalizer
              StudioScreen.AUDIO_EDITOR -> Icons.Default.Edit
              StudioScreen.PLUGIN_MANAGER -> Icons.Default.Tune
              StudioScreen.PRESET_BROWSER -> Icons.Default.Bookmark
              StudioScreen.AUDIO_SETTINGS -> Icons.Default.SettingsInputComponent
            }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier =
              Modifier
                .testTag("nav_${screen.name.lowercase()}")
                .clip(RoundedCornerShape(5.dp))
                .background(if (active) CubaseBlue.copy(alpha = 0.24f) else ConsoleSurface)
                .border(1.dp, if (active) StudioCyan else HairlineBorder, RoundedCornerShape(5.dp))
                .clickable { onSelectScreen(screen) }
                .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            Icon(icon, contentDescription = screen.title, tint = if (active) StudioCyan else TextSecondary, modifier = Modifier.size(14.dp))
            Text(
              text = screen.shortLabel,
              color = if (active) StudioCyan else TextSecondary,
              fontSize = 11.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
            )
          }
        }
      }

      // Routing / Latency Pill
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
          Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(ControlWell)
            .border(1.dp, HairlineBorder, RoundedCornerShape(5.dp))
            .clickable { onSelectScreen(StudioScreen.AUDIO_SETTINGS) }
            .padding(horizontal = 7.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector =
            when {
              diagnostics.isUsbAudioConnected -> Icons.Default.Usb
              diagnostics.isHeadphonesConnected -> Icons.Default.Headphones
              else -> Icons.Default.Speaker
            },
          contentDescription = diagnostics.activeOutputDeviceName,
          tint = if (diagnostics.isHeadphonesConnected || diagnostics.isUsbAudioConnected) MeterGreen else StudioAmber,
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = "${diagnostics.sampleRate / 1000}k · ${String.format(Locale.US, "%.1f", diagnostics.estimatedLatencyMs)}ms",
          color = TextSecondary,
          fontFamily = StudioMonoFontFamily,
          fontSize = 10.sp,
        )
      }
    }

    Spacer(Modifier.height(4.dp))

    // Row 2: Integrated Cubase Transport, Timecode LCD, BPM, Undo/Redo & Master Output Meter
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(ControlWell)
          .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      // Transport Buttons
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        TransportIconBtn(onClick = onRewind, active = false, activeColor = CubaseBlue, testTag = "transport_rewind_button") {
          Icon(Icons.Default.SkipPrevious, contentDescription = "Rewind", tint = TextPrimary, modifier = Modifier.size(18.dp))
        }
        TransportIconBtn(onClick = onStop, active = false, activeColor = CubaseBlue, testTag = "transport_stop_button") {
          Icon(Icons.Default.Stop, contentDescription = "Stop", tint = TextPrimary, modifier = Modifier.size(18.dp))
        }
        TransportIconBtn(onClick = onPlayPause, active = isPlaying, activeColor = MeterGreen, testTag = "transport_play_button") {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = if (isPlaying) MeterGreen else TextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
        TransportIconBtn(onClick = onRecord, active = isRecording, activeColor = RecordCrimson, testTag = "transport_record_button") {
          Icon(Icons.Default.FiberManualRecord, contentDescription = "Record", tint = RecordCrimson, modifier = Modifier.size(18.dp))
        }
        StudioTogglePill(
          label = "LOOP",
          active = project.loopEnabled,
          activeColor = LoopViolet,
          onClick = onToggleLoop,
          testTag = "transport_loop_button",
          modifier = Modifier.height(30.dp),
        )
        StudioTogglePill(
          label = "CLK",
          active = metronomeOn,
          activeColor = StudioAmber,
          onClick = onToggleMetronome,
          testTag = "transport_click_button",
          modifier = Modifier.height(30.dp),
        )
      }

      Spacer(Modifier.width(12.dp))

      // Timecode & Musical Bar LCD
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
          Text(
            text = TimecodeFormatter.formatClock(playheadSample, project.sampleRate),
            color = StudioCyan,
            fontFamily = StudioMonoFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("timecode_clock"),
          )
          Text(
            text = "BAR ${TimecodeFormatter.formatMusical(playheadSample, project.sampleRate, project.bpm, project.timeSigNumerator)} · ${project.timeSigNumerator}/${project.timeSigDenominator}",
            color = TextMuted,
            fontFamily = StudioMonoFontFamily,
            fontSize = 9.sp,
          )
        }

        // BPM Control
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(4.dp)).clickable { onAdjustBpm(-5f) },
          ) { Text("-", color = TextPrimary, fontFamily = StudioMonoFontFamily, fontWeight = FontWeight.Bold) }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${project.bpm.toInt()}", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("BPM", color = TextMuted, fontFamily = StudioMonoFontFamily, fontSize = 8.sp)
          }
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(4.dp)).clickable { onAdjustBpm(5f) },
          ) { Text("+", color = TextPrimary, fontFamily = StudioMonoFontFamily, fontWeight = FontWeight.Bold) }
        }
      }

      Spacer(Modifier.width(12.dp))

      // Project Name + Undo/Redo + Master Stereo Meter
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(28.dp)) {
          Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (canUndo) TextPrimary else TextMuted, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(28.dp)) {
          Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (canRedo) TextPrimary else TextMuted, modifier = Modifier.size(16.dp))
        }
        Text(
          text = project.name,
          color = TextSecondary,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.clickable { onSelectScreen(StudioScreen.PROJECT_WINDOW) },
        )
        StereoLedMeter(
          peakLeft = masterMeter.peakLeft,
          peakRight = masterMeter.peakRight,
          rmsLeft = masterMeter.rmsLeft,
          rmsRight = masterMeter.rmsRight,
          modifier = Modifier.width(16.dp).height(30.dp),
        )
      }
    }

    if (isBusy) {
      Spacer(Modifier.height(3.dp))
      LinearProgressIndicator(
        color = StudioCyan,
        trackColor = ControlWell,
        modifier = Modifier.fillMaxWidth().height(2.dp),
      )
    }
  }
}

@Composable
private fun TransportIconBtn(
  onClick: () -> Unit,
  active: Boolean,
  activeColor: Color,
  testTag: String,
  content: @Composable () -> Unit,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .size(34.dp)
        .testTag(testTag)
        .clip(RoundedCornerShape(5.dp))
        .background(if (active) activeColor.copy(alpha = 0.22f) else ConsoleSurface)
        .border(1.dp, if (active) activeColor else HairlineBorder, RoundedCornerShape(5.dp))
        .clickable(onClick = onClick),
  ) {
    content()
  }
}
