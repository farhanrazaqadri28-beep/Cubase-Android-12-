package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.dsp.ReferenceSynth
import com.example.audio.model.AudioClip
import com.example.audio.model.AudioTrack
import com.example.audio.model.DawProject
import com.example.audio.model.PluginType
import com.example.audio.model.TrackMeterState
import com.example.ui.components.StudioParameterSlider
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.StudioTogglePill
import com.example.ui.components.TimecodeFormatter
import com.example.ui.components.linearToMeterNorm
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
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArrangeScreen(
  project: DawProject,
  selectedTrackId: String,
  selectedClipId: String?,
  playheadSample: Long,
  trackMeters: Map<String, TrackMeterState>,
  canUndo: Boolean,
  canRedo: Boolean,
  hasClipboard: Boolean,
  onSelectTrack: (String) -> Unit,
  onSelectClip: (String, String) -> Unit,
  onOpenAudioEditor: (String, String) -> Unit,
  onOpenPlugin: (String, PluginType) -> Unit,
  onAddTrack: () -> Unit,
  onDuplicateTrack: (String) -> Unit,
  onDeleteTrack: (String) -> Unit,
  onRenameTrack: (String, String) -> Unit,
  onSetTrackVolume: (String, Float) -> Unit,
  onSetTrackPan: (String, Float) -> Unit,
  onSetTrackSends: (String, Float?, Float?) -> Unit,
  onToggleMute: (String) -> Unit,
  onToggleSolo: (String) -> Unit,
  onToggleArm: (String) -> Unit,
  onToggleMonitor: (String) -> Unit,
  onSeekToSample: (Long) -> Unit,
  onImportAudio: () -> Unit,
  onAddSynthClip: (String, ReferenceSynth.SynthPatch) -> Unit,
  onDeleteClip: (String, String) -> Unit,
  onSplitClip: () -> Unit,
  onCutClip: () -> Unit,
  onCopyClip: () -> Unit,
  onPasteClip: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var pixelsPerSecond by remember { mutableFloatStateOf(56f) }
  var showSynthMenu by remember { mutableStateOf(false) }
  var showInspector by remember { mutableStateOf(true) }
  var renameDialogTrack by remember { mutableStateOf<AudioTrack?>(null) }

  val verticalScroll = rememberScrollState()
  val horizontalScroll = rememberScrollState()
  val totalBars = 16
  val secondsPerBar = (60f / project.bpm.coerceIn(40f, 240f)) * project.timeSigNumerator
  val totalSeconds = totalBars * secondsPerBar
  val timelineWidthDp = (totalSeconds * pixelsPerSecond).dp.coerceAtLeast(680.dp)
  val trackRowHeight = 96.dp

  val selectedTrack = project.tracks.find { it.id == selectedTrackId } ?: project.tracks.firstOrNull()
  val selectedClipPair =
    project.tracks.firstNotNullOfOrNull { trk ->
      trk.clips.find { it.id == selectedClipId }?.let { trk to it }
    }

  Column(modifier = modifier.fillMaxSize().background(ObsidianVoid)) {
    // Arrange & Editing Toolbar
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .background(RackSurface)
          .border(1.dp, SubtleDivider)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
      ArrangeActionChip(
        icon = Icons.Default.ViewSidebar,
        label = "Inspector",
        accent = if (showInspector) StudioCyan else TextMuted,
        testTag = "toggle_inspector_button",
        onClick = { showInspector = !showInspector },
      )
      ArrangeActionChip(
        icon = Icons.Default.Add,
        label = "Add Track",
        accent = CubaseBlue,
        testTag = "add_track_button",
        onClick = onAddTrack,
      )
      ArrangeActionChip(
        icon = Icons.Default.AudioFile,
        label = "Import Audio",
        accent = StudioCyan,
        testTag = "import_audio_button",
        onClick = onImportAudio,
      )
      Box {
        ArrangeActionChip(
          icon = Icons.Default.AutoAwesome,
          label = "Synth Clip",
          accent = StudioAmber,
          testTag = "synth_clip_button",
          onClick = { showSynthMenu = true },
        )
        DropdownMenu(
          expanded = showSynthMenu,
          onDismissRequest = { showSynthMenu = false },
          containerColor = ConsoleElevated,
        ) {
          ReferenceSynth.SynthPatch.entries.forEach { patch ->
            DropdownMenuItem(
              text = { Text(patch.label, color = TextPrimary, fontSize = 13.sp) },
              onClick = {
                showSynthMenu = false
                val targetId = selectedTrack?.id ?: return@DropdownMenuItem
                onAddSynthClip(targetId, patch)
              },
            )
          }
        }
      }

      Spacer(Modifier.width(4.dp))
      ArrangeActionChip(
        icon = Icons.Default.Splitscreen,
        label = "Split",
        accent = if (selectedClipPair != null) StudioCyan else TextMuted,
        testTag = "arrange_split_button",
        enabled = selectedClipPair != null,
        onClick = onSplitClip,
      )
      ArrangeActionChip(
        icon = Icons.Default.ContentCut,
        label = "Cut",
        accent = if (selectedClipPair != null) StudioAmber else TextMuted,
        testTag = "arrange_cut_button",
        enabled = selectedClipPair != null,
        onClick = onCutClip,
      )
      ArrangeActionChip(
        icon = Icons.Default.ContentCopy,
        label = "Copy",
        accent = if (selectedClipPair != null) CubaseBlue else TextMuted,
        testTag = "arrange_copy_button",
        enabled = selectedClipPair != null,
        onClick = onCopyClip,
      )
      ArrangeActionChip(
        icon = Icons.Default.ContentPaste,
        label = "Paste",
        accent = if (hasClipboard) MeterGreen else TextMuted,
        testTag = "arrange_paste_button",
        enabled = hasClipboard,
        onClick = onPasteClip,
      )
      ArrangeActionChip(
        icon = Icons.Default.Edit,
        label = "Audio Editor",
        accent = if (selectedClipPair != null) MeterGreen else TextMuted,
        testTag = "arrange_open_editor_button",
        enabled = selectedClipPair != null,
        onClick = {
          val pair = selectedClipPair ?: return@ArrangeActionChip
          onOpenAudioEditor(pair.first.id, pair.second.id)
        },
      )

      Spacer(Modifier.width(4.dp))
      IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(34.dp).testTag("arrange_undo_button")) {
        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (canUndo) TextPrimary else TextMuted, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(34.dp).testTag("arrange_redo_button")) {
        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (canRedo) TextPrimary else TextMuted, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = { pixelsPerSecond = (pixelsPerSecond * 0.75f).coerceAtLeast(24f) }, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out timeline", tint = TextSecondary, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = { pixelsPerSecond = (pixelsPerSecond * 1.33f).coerceAtMost(180f) }, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in timeline", tint = TextSecondary, modifier = Modifier.size(18.dp))
      }
    }

    // Main Split Arrangement Area: [Track Inspector] | [Track Headers] | [Timeline Canvas]
    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
      val inspectorAllowed = showInspector && maxWidth >= 540.dp

      Row(modifier = Modifier.fillMaxSize()) {
        if (inspectorAllowed && selectedTrack != null) {
          TrackInspectorPane(
            track = selectedTrack,
            selectedClip = selectedClipPair?.second,
            canDeleteTrack = project.tracks.size > 1,
            onRenameTrack = { renameDialogTrack = selectedTrack },
            onDuplicateTrack = { onDuplicateTrack(selectedTrack.id) },
            onDeleteTrack = { onDeleteTrack(selectedTrack.id) },
            onVolumeChange = { onSetTrackVolume(selectedTrack.id, it) },
            onPanChange = { onSetTrackPan(selectedTrack.id, it) },
            onSetSends = { rev, dly -> onSetTrackSends(selectedTrack.id, rev, dly) },
            onToggleMute = { onToggleMute(selectedTrack.id) },
            onToggleSolo = { onToggleSolo(selectedTrack.id) },
            onToggleArm = { onToggleArm(selectedTrack.id) },
            onToggleMonitor = { onToggleMonitor(selectedTrack.id) },
            onOpenPlugin = { type -> onOpenPlugin(selectedTrack.id, type) },
            onOpenEditor = {
              val clip = selectedClipPair?.second ?: selectedTrack.clips.firstOrNull()
              if (clip != null) onOpenAudioEditor(selectedTrack.id, clip.id)
            },
          )
        }

        // Track Headers Column
        Column(
          modifier =
            Modifier
              .width(154.dp)
              .fillMaxHeight()
              .background(RackSurface)
              .border(1.dp, SubtleDivider)
        ) {
          Box(
            contentAlignment = Alignment.CenterStart,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(ControlWell)
                .border(1.dp, SubtleDivider)
                .padding(horizontal = 8.dp),
          ) {
            Text(
              text = "TRACKS (${project.tracks.size})",
              color = TextMuted,
              fontFamily = StudioMonoFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            )
          }

          Column(modifier = Modifier.weight(1f).verticalScroll(verticalScroll)) {
            project.tracks.forEachIndexed { idx, track ->
              ArrangeTrackHeader(
                index = idx + 1,
                track = track,
                selected = track.id == selectedTrackId,
                meter = trackMeters[track.id] ?: TrackMeterState(),
                canDelete = project.tracks.size > 1,
                onSelect = { onSelectTrack(track.id) },
                onToggleMute = { onToggleMute(track.id) },
                onToggleSolo = { onToggleSolo(track.id) },
                onToggleArm = { onToggleArm(track.id) },
                onToggleMonitor = { onToggleMonitor(track.id) },
                onOpenFx = {
                  val firstActive = track.rack.activePluginsSummary().firstOrNull() ?: PluginType.PING_PONG_DELAY
                  onOpenPlugin(track.id, firstActive)
                },
                onDeleteTrack = { onDeleteTrack(track.id) },
                modifier = Modifier.height(trackRowHeight),
              )
            }
          }
        }

        // Scrollable Multitrack Timeline Canvas
        Box(
          modifier =
            Modifier
              .weight(1f)
              .fillMaxHeight()
              .horizontalScroll(horizontalScroll)
        ) {
          val density = LocalDensity.current
          val pxPerSecPx = with(density) { pixelsPerSecond.dp.toPx() }
          val playheadSec = playheadSample.toFloat() / project.sampleRate.coerceAtLeast(1)
          val playheadXdp = (playheadSec * pixelsPerSecond).dp

          Column(modifier = Modifier.width(timelineWidthDp).fillMaxHeight()) {
            // Bar / Beat Ruler + Loop Cycle Strip
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(32.dp)
                  .background(ControlWell)
                  .border(1.dp, SubtleDivider)
                  .pointerInput(project.sampleRate, pixelsPerSecond) {
                    detectTapGestures { offset ->
                      val sec = offset.x / pxPerSecPx
                      val targetSample = (sec * project.sampleRate).roundToLong().coerceAtLeast(0L)
                      onSeekToSample(targetSample)
                    }
                  }
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                val barWidthPx = secondsPerBar * pxPerSecPx
                val beatWidthPx = barWidthPx / project.timeSigNumerator.coerceAtLeast(1)

                if (project.loopEnabled) {
                  val loopStartSec = project.loopStartSample.toFloat() / project.sampleRate
                  val loopEndSec = project.loopEndSample.toFloat() / project.sampleRate
                  val lx = loopStartSec * pxPerSecPx
                  val lw = ((loopEndSec - loopStartSec) * pxPerSecPx).coerceAtLeast(4f)
                  drawRect(
                    color = LoopViolet.copy(alpha = 0.45f),
                    topLeft = Offset(lx, 0f),
                    size = Size(lw, 7.dp.toPx()),
                  )
                }

                for (b in 0..totalBars) {
                  val x = b * barWidthPx
                  drawLine(HairlineBorder, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                  for (sub in 1 until project.timeSigNumerator) {
                    val sx = x + sub * beatWidthPx
                    drawLine(SubtleDivider, Offset(sx, size.height * 0.55f), Offset(sx, size.height), 0.8.dp.toPx())
                  }
                }
              }

              for (b in 0 until totalBars) {
                val barX = (b * secondsPerBar * pixelsPerSecond).dp
                Text(
                  text = "${b + 1}",
                  color = TextSecondary,
                  fontFamily = StudioMonoFontFamily,
                  fontSize = 10.sp,
                  modifier = Modifier.offset(x = barX + 4.dp, y = 9.dp),
                )
              }
            }

            // Track Lanes with Grid + Audio Clips + Playhead
            Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(verticalScroll)) {
              Column(modifier = Modifier.fillMaxWidth()) {
                project.tracks.forEach { track ->
                  ArrangeTrackLane(
                    track = track,
                    selected = track.id == selectedTrackId,
                    selectedClipId = selectedClipId,
                    sampleRate = project.sampleRate,
                    secondsPerBar = secondsPerBar,
                    totalBars = totalBars,
                    pixelsPerSecond = pixelsPerSecond,
                    onSelectTrack = { onSelectTrack(track.id) },
                    onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                    onOpenEditor = { clipId -> onOpenAudioEditor(track.id, clipId) },
                    onDeleteClip = { clipId -> onDeleteClip(track.id, clipId) },
                    modifier = Modifier.height(trackRowHeight),
                  )
                }
              }

              // Global Playhead Line
              Box(
                modifier =
                  Modifier
                    .offset(x = playheadXdp)
                    .width(2.dp)
                    .height(trackRowHeight * project.tracks.size)
                    .background(StudioCyan)
              )
            }
          }
        }
      }
    }
  }

  renameDialogTrack?.let { trk ->
    var nameDraft by remember(trk.id) { mutableStateOf(trk.name) }
    AlertDialog(
      onDismissRequest = { renameDialogTrack = null },
      containerColor = ConsoleElevated,
      title = { Text("Rename Track", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = nameDraft,
          onValueChange = { nameDraft = it },
          label = { Text("Track Name") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CubaseBlue, unfocusedBorderColor = HairlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
          modifier = Modifier.fillMaxWidth().testTag("rename_track_input"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onRenameTrack(trk.id, nameDraft)
            renameDialogTrack = null
          },
          modifier = Modifier.testTag("rename_track_confirm"),
        ) {
          Text("Apply", color = StudioCyan, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { renameDialogTrack = null }) {
          Text("Cancel", color = TextSecondary)
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackInspectorPane(
  track: AudioTrack,
  selectedClip: AudioClip?,
  canDeleteTrack: Boolean,
  onRenameTrack: () -> Unit,
  onDuplicateTrack: () -> Unit,
  onDeleteTrack: () -> Unit,
  onVolumeChange: (Float) -> Unit,
  onPanChange: (Float) -> Unit,
  onSetSends: (Float?, Float?) -> Unit,
  onToggleMute: () -> Unit,
  onToggleSolo: () -> Unit,
  onToggleArm: () -> Unit,
  onToggleMonitor: () -> Unit,
  onOpenPlugin: (PluginType) -> Unit,
  onOpenEditor: () -> Unit,
) {
  val trackColor = Color(track.colorHex)
  val activePlugins = track.rack.activePluginsSummary()

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier =
      Modifier
        .width(214.dp)
        .fillMaxHeight()
        .testTag("track_inspector_pane")
        .background(RackSurface)
        .border(1.dp, SubtleDivider)
        .verticalScroll(rememberScrollState())
        .padding(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
        Box(modifier = Modifier.size(8.dp, 18.dp).clip(RoundedCornerShape(2.dp)).background(trackColor))
        Text(track.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Row {
        IconButton(onClick = onRenameTrack, modifier = Modifier.size(28.dp).testTag("inspector_rename_button")) {
          Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename track", tint = StudioCyan, modifier = Modifier.size(15.dp))
        }
        IconButton(onClick = onDuplicateTrack, modifier = Modifier.size(28.dp).testTag("inspector_duplicate_button")) {
          Icon(Icons.Default.FileCopy, contentDescription = "Duplicate track", tint = StudioAmber, modifier = Modifier.size(15.dp))
        }
        if (canDeleteTrack) {
          IconButton(onClick = onDeleteTrack, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Delete track", tint = RecordCrimson, modifier = Modifier.size(15.dp))
          }
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
      StudioTogglePill("M", track.muted, StudioAmber, onToggleMute, Modifier.weight(1f).height(26.dp))
      StudioTogglePill("S", track.solo, CubaseBlue, onToggleSolo, Modifier.weight(1f).height(26.dp))
      StudioTogglePill("R", track.armed, RecordCrimson, onToggleArm, Modifier.weight(1f).height(26.dp))
      StudioTogglePill("MON", track.monitorEnabled, MeterGreen, onToggleMonitor, Modifier.weight(1.2f).height(26.dp))
    }

    // Channel Volume & Pan
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(ConsoleSurface)
          .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
          .padding(8.dp),
    ) {
      StudioParameterSlider(
        label = "Fader Volume",
        valueText = TimecodeFormatter.formatGainDb(track.volumeGain),
        value = track.volumeGain,
        valueRange = 0f..2f,
        accentColor = trackColor,
        onValueChange = onVolumeChange,
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
        StudioRotaryKnob(
          value = track.pan,
          valueRange = -1f..1f,
          defaultValue = 0f,
          label = "PAN",
          valueLabel = TimecodeFormatter.formatPan(track.pan),
          accentColor = trackColor,
          size = 44.dp,
          onValueChange = onPanChange,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).padding(start = 6.dp)) {
          StudioParameterSlider(
            label = "Rev Send",
            valueText = "${(track.sendReverbLevel * 100f).roundToInt()}%",
            value = track.sendReverbLevel,
            valueRange = 0f..1f,
            accentColor = LoopViolet,
            onValueChange = { onSetSends(it, null) },
          )
          StudioParameterSlider(
            label = "Dly Send",
            valueText = "${(track.sendDelayLevel * 100f).roundToInt()}%",
            value = track.sendDelayLevel,
            valueRange = 0f..1f,
            accentColor = StudioCyan,
            onValueChange = { onSetSends(null, it) },
          )
        }
      }
    }

    // Active Insert Plugins
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(ConsoleSurface)
          .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
          .padding(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("INSERTS (${activePlugins.size})", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(ControlWell)
              .border(1.dp, HairlineBorder, RoundedCornerShape(4.dp))
              .clickable { onOpenPlugin(activePlugins.firstOrNull() ?: PluginType.PING_PONG_DELAY) }
              .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
          Icon(Icons.Default.Tune, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(12.dp))
          Spacer(Modifier.width(3.dp))
          Text("Rack", color = TextPrimary, fontSize = 10.sp)
        }
      }

      if (activePlugins.isEmpty()) {
        Text("No active inserts. Tap Rack to add FX.", color = TextMuted, fontSize = 10.sp)
      } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          activePlugins.forEach { plugin ->
            StudioTogglePill(
              label = plugin.shortTag,
              active = true,
              activeColor = CubaseBlue,
              onClick = { onOpenPlugin(plugin) },
              modifier = Modifier.height(24.dp),
            )
          }
        }
      }
    }

    if (selectedClip != null) {
      Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(ControlWell)
            .border(1.dp, trackColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(8.dp),
      ) {
        Text("SELECTED REGION", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(selectedClip.name, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        OutlinedButton(onClick = onOpenEditor, modifier = Modifier.fillMaxWidth().height(32.dp)) {
          Text("Edit Waveform & Fades", color = StudioCyan, fontSize = 10.sp)
        }
      }
    }
  }
}

@Composable
private fun ArrangeActionChip(
  icon: ImageVector,
  label: String,
  accent: Color,
  testTag: String,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier =
      Modifier
        .testTag(testTag)
        .clip(RoundedCornerShape(6.dp))
        .background(ConsoleSurface)
        .border(1.dp, accent.copy(alpha = if (enabled) 0.45f else 0.15f), RoundedCornerShape(6.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 9.dp, vertical = 6.dp),
  ) {
    Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
    Text(label, color = if (enabled) TextPrimary else TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun ArrangeTrackHeader(
  index: Int,
  track: AudioTrack,
  selected: Boolean,
  meter: TrackMeterState,
  canDelete: Boolean,
  onSelect: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleSolo: () -> Unit,
  onToggleArm: () -> Unit,
  onToggleMonitor: () -> Unit,
  onOpenFx: () -> Unit,
  onDeleteTrack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val trackColor = Color(track.colorHex)
  val bg = if (selected) ConsoleElevated else ConsoleSurface

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(bg)
        .border(1.dp, if (selected) trackColor.copy(alpha = 0.65f) else SubtleDivider)
        .clickable(onClick = onSelect)
  ) {
    Box(modifier = Modifier.width(5.dp).fillMaxHeight().background(trackColor))

    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "$index. ${track.name}",
          color = TextPrimary,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (canDelete) {
          Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = "Delete track",
            tint = TextMuted,
            modifier = Modifier.size(15.dp).clickable(onClick = onDeleteTrack),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        StudioTogglePill("M", track.muted, StudioAmber, onToggleMute, Modifier.weight(1f).height(25.dp))
        StudioTogglePill("S", track.solo, CubaseBlue, onToggleSolo, Modifier.weight(1f).height(25.dp))
        StudioTogglePill("R", track.armed, RecordCrimson, onToggleArm, Modifier.weight(1f).height(25.dp))
        StudioTogglePill(
          label = "FX",
          active = track.rack.activePluginsSummary().isNotEmpty(),
          activeColor = StudioCyan,
          onClick = onOpenFx,
          modifier = Modifier.weight(1.2f).height(25.dp),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${TimecodeFormatter.formatGainDb(track.volumeGain)} · ${TimecodeFormatter.formatPan(track.pan)}",
          color = TextSecondary,
          fontFamily = StudioMonoFontFamily,
          fontSize = 9.sp,
        )
        StudioTogglePill("MON", track.monitorEnabled, MeterGreen, onToggleMonitor, Modifier.height(20.dp))
      }
    }

    val meterNorm = linearToMeterNorm(maxOf(meter.peakLeft, meter.peakRight))
    Box(
      contentAlignment = Alignment.BottomCenter,
      modifier = Modifier.width(4.dp).fillMaxHeight().background(ControlWell),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .fillMaxHeight(meterNorm)
            .background(if (meter.clipped) RecordCrimson else MeterGreen)
      )
    }
  }
}

@Composable
private fun ArrangeTrackLane(
  track: AudioTrack,
  selected: Boolean,
  selectedClipId: String?,
  sampleRate: Int,
  secondsPerBar: Float,
  totalBars: Int,
  pixelsPerSecond: Float,
  onSelectTrack: () -> Unit,
  onSelectClip: (String) -> Unit,
  onOpenEditor: (String) -> Unit,
  onDeleteClip: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val trackColor = Color(track.colorHex)
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .background(if (selected) ConsoleSurface.copy(alpha = 0.55f) else ObsidianVoid)
        .border(0.5.dp, SubtleDivider)
        .clickable(onClick = onSelectTrack)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val barWidthPx = secondsPerBar * pixelsPerSecond.dp.toPx()
      for (b in 0..totalBars) {
        val x = b * barWidthPx
        drawLine(SubtleDivider, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
      }
    }

    if (track.clips.isEmpty()) {
      Text(
        text = if (track.armed) "Armed — Press Record ●, Import Audio, or Generate Synth Clip" else "Empty Track — Tap to select",
        color = TextMuted.copy(alpha = 0.7f),
        fontSize = 11.sp,
        modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp),
      )
    } else {
      track.clips.forEach { clip ->
        AudioClipBlock(
          clip = clip,
          selected = clip.id == selectedClipId,
          trackColor = trackColor,
          sampleRate = sampleRate,
          pixelsPerSecond = pixelsPerSecond,
          onSelect = { onSelectClip(clip.id) },
          onOpenEditor = { onOpenEditor(clip.id) },
          onDelete = { onDeleteClip(clip.id) },
        )
      }
    }
  }
}

@Composable
private fun AudioClipBlock(
  clip: AudioClip,
  selected: Boolean,
  trackColor: Color,
  sampleRate: Int,
  pixelsPerSecond: Float,
  onSelect: () -> Unit,
  onOpenEditor: () -> Unit,
  onDelete: () -> Unit,
) {
  val sr = sampleRate.coerceAtLeast(1)
  val startSec = clip.startSample.toFloat() / sr
  val durSec = (clip.lengthSamples.toFloat() / sr).coerceAtLeast(0.4f)
  val xDp = (startSec * pixelsPerSecond).dp
  val widthDp = (durSec * pixelsPerSecond).dp.coerceAtLeast(62.dp)

  Column(
    modifier =
      Modifier
        .offset(x = xDp, y = 4.dp)
        .width(widthDp)
        .height(88.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(trackColor.copy(alpha = if (selected) 0.28f else 0.16f))
        .border(
          width = if (selected) 2.dp else 1.dp,
          color = if (selected) Color.White else trackColor.copy(alpha = 0.85f),
          shape = RoundedCornerShape(6.dp),
        )
        .clickable(onClick = onSelect)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier =
        Modifier
          .fillMaxWidth()
          .background(trackColor.copy(alpha = 0.82f))
          .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
      Text(
        text = clip.name,
        color = ObsidianVoid,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
          imageVector = Icons.Default.Edit,
          contentDescription = "Edit clip",
          tint = ObsidianVoid,
          modifier = Modifier.size(13.dp).clickable(onClick = onOpenEditor),
        )
        Icon(
          imageVector = Icons.Default.Delete,
          contentDescription = "Delete clip",
          tint = ObsidianVoid,
          modifier = Modifier.size(13.dp).clickable(onClick = onDelete),
        )
      }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 4.dp)) {
      val peaks = clip.waveformPeaks
      if (peaks.isEmpty()) return@Canvas
      val midY = size.height / 2f
      val stepX = size.width / peaks.size.toFloat()
      for (i in peaks.indices) {
        val x = i * stepX + stepX * 0.5f
        val amp = (peaks[i].coerceIn(0.03f, 1f)) * (size.height * 0.45f)
        drawLine(
          color = trackColor.copy(alpha = 0.95f),
          start = Offset(x, midY - amp),
          end = Offset(x, midY + amp),
          strokeWidth = (stepX * 0.72f).coerceAtLeast(1.5f),
        )
      }
      drawLine(trackColor.copy(alpha = 0.35f), Offset(0f, midY), Offset(size.width, midY), 0.8.dp.toPx())
    }
  }
}
