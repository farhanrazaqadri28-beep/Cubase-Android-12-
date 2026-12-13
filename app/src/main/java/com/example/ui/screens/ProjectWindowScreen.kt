package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.model.DawProject
import com.example.audio.model.ExportConfig
import com.example.audio.model.ExportFormat
import com.example.audio.model.SavedProjectSummary
import com.example.ui.components.StudioTogglePill
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectWindowScreen(
  project: DawProject,
  savedProjects: List<SavedProjectSummary>,
  exportConfig: ExportConfig,
  hasAutoRecovery: Boolean,
  onNewProject: (String, Float) -> Unit,
  onSaveProject: () -> Unit,
  onSaveProjectAs: (String) -> Unit,
  onRenameProject: (String) -> Unit,
  onOpenProject: (String) -> Unit,
  onDeleteProject: (String) -> Unit,
  onRestoreAutoRecovery: () -> Unit,
  onImportAudio: () -> Unit,
  onUpdateExportConfig: ((ExportConfig) -> ExportConfig) -> Unit,
  onLaunchExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var nameInput by remember(project.id, project.name) { mutableStateOf(project.name) }
  var newBpm by remember(project.bpm) { mutableFloatStateOf(project.bpm) }
  val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = modifier.fillMaxSize().background(ObsidianVoid).padding(12.dp),
  ) {
    // Left Column: Active Project Management + Export Quality Studio
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.weight(1.1f).fillMaxHeight().verticalScroll(rememberScrollState()),
    ) {
      if (hasAutoRecovery) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(StudioAmber.copy(alpha = 0.14f))
              .border(1.dp, StudioAmber, RoundedCornerShape(8.dp))
              .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("AUTO-RECOVERY AVAILABLE", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Restore last auto-saved session snapshot.", color = TextPrimary, fontSize = 11.sp)
          }
          OutlinedButton(onClick = onRestoreAutoRecovery, modifier = Modifier.testTag("restore_recovery_button")) {
            Icon(Icons.Default.Restore, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Recover", color = StudioAmber, fontSize = 11.sp)
          }
        }
      }

      // Project Actions Card
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
      ) {
        Text("PROJECT HUB", color = CubaseBlue, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = nameInput,
          onValueChange = { nameInput = it },
          label = { Text("Project Name") },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = CubaseBlue,
              unfocusedBorderColor = HairlineBorder,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("project_hub_name_input"),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = {
              if (nameInput.trim() != project.name) onRenameProject(nameInput)
              onSaveProject()
            },
            colors = ButtonDefaults.buttonColors(containerColor = CubaseBlue),
            modifier = Modifier.testTag("project_save_button"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Save", fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = { onSaveProjectAs(nameInput) },
            modifier = Modifier.testTag("project_save_as_button"),
          ) {
            Icon(Icons.Default.FileCopy, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Save As", color = TextPrimary, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = { onRenameProject(nameInput) },
            modifier = Modifier.testTag("project_rename_button"),
          ) {
            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Rename", color = TextPrimary, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = { onNewProject(nameInput.ifBlank { "New Studio Session" }, newBpm) },
            modifier = Modifier.testTag("project_new_button"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = MeterGreen, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("New Project", color = TextPrimary, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onImportAudio,
            modifier = Modifier.testTag("project_import_audio_button"),
          ) {
            Icon(Icons.Default.AudioFile, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Import Audio", color = TextPrimary, fontSize = 12.sp)
          }
        }
      }

      // Export Format & Quality Settings Card
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
      ) {
        Text("MIXDOWN EXPORT & QUALITY SETTINGS", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ExportFormat.entries.forEach { fmt ->
            StudioTogglePill(
              label = fmt.label,
              active = exportConfig.format == fmt,
              activeColor = StudioAmber,
              onClick = { onUpdateExportConfig { it.copy(format = fmt) } },
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text("Sample Rate:", color = TextSecondary, fontSize = 11.sp)
          listOf(44100, 48000).forEach { sr ->
            StudioTogglePill(
              label = "$sr Hz",
              active = exportConfig.sampleRate == sr,
              activeColor = StudioCyan,
              onClick = { onUpdateExportConfig { it.copy(sampleRate = sr) } },
            )
          }
        }

        if (exportConfig.format == ExportFormat.AAC_M4A) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("AAC Bitrate:", color = TextSecondary, fontSize = 11.sp)
            listOf(128, 192, 320).forEach { kbps ->
              StudioTogglePill(
                label = "$kbps kbps",
                active = exportConfig.aacBitrateKbps == kbps,
                activeColor = CubaseBlue,
                onClick = { onUpdateExportConfig { it.copy(aacBitrateKbps = kbps) } },
              )
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Normalize Master Peak (-0.3 dBFS)", color = TextSecondary, fontSize = 12.sp)
          Switch(
            checked = exportConfig.normalizePeak,
            onCheckedChange = { checked -> onUpdateExportConfig { it.copy(normalizePeak = checked) } },
            colors = SwitchDefaults.colors(checkedThumbColor = StudioAmber, checkedTrackColor = StudioAmber.copy(alpha = 0.4f)),
          )
        }

        Button(
          onClick = onLaunchExport,
          colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = ObsidianVoid),
          modifier = Modifier.fillMaxWidth().testTag("project_export_mixdown_button"),
        ) {
          Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Export Mixdown (${exportConfig.format.extension.uppercase()})", fontWeight = FontWeight.Bold)
        }
      }
    }

    // Right Column: Recent & Saved Projects Browser
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier =
        Modifier
          .weight(0.9f)
          .fillMaxHeight()
          .clip(RoundedCornerShape(8.dp))
          .background(RackSurface)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(12.dp),
    ) {
      Text("RECENT PROJECTS (${savedProjects.size})", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      if (savedProjects.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Text("No saved projects yet.\nUse Save or Save As to store sessions.", color = TextMuted, fontSize = 12.sp)
        }
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
          items(savedProjects, key = { it.id }) { item ->
            val isCurrent = item.id == project.id
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(if (isCurrent) CubaseBlue.copy(alpha = 0.16f) else ControlWell)
                  .border(1.dp, if (isCurrent) CubaseBlue else HairlineBorder, RoundedCornerShape(6.dp))
                  .clickable { onOpenProject(item.id) }
                  .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(item.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                  "${item.bpm.toInt()} BPM · ${item.trackCount} tracks · ${dateFmt.format(Date(item.lastModifiedEpochMs))}",
                  color = TextSecondary,
                  fontSize = 10.sp,
                )
              }
              IconButton(onClick = { onDeleteProject(item.id) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete saved project", tint = RecordCrimson, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    }
  }
}
