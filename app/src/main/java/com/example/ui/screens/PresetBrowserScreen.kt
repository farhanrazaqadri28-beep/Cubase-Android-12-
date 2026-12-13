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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.model.ChannelStripPreset
import com.example.audio.model.DawProject
import com.example.ui.StudioViewModel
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetBrowserScreen(
  project: DawProject,
  selectedTrackId: String,
  presets: List<ChannelStripPreset>,
  onSelectTrack: (String) -> Unit,
  onApplyPreset: (ChannelStripPreset) -> Unit,
  onSavePreset: (String, String) -> Unit,
  onDeletePreset: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedCategory by remember { mutableStateOf("All") }
  var newPresetName by remember { mutableStateOf("") }
  val categories = remember(presets) { listOf("All") + presets.map { it.category }.distinct() }
  val filtered = remember(presets, selectedCategory) {
    if (selectedCategory == "All") presets else presets.filter { it.category == selectedCategory }
  }

  val targetTrackName =
    if (selectedTrackId == StudioViewModel.MASTER_BUS_ID) "Master Stereo Out"
    else project.tracks.find { it.id == selectedTrackId }?.name ?: project.tracks.first().name

  Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxSize().background(ObsidianVoid).padding(12.dp)) {
    // Left Column: Target Channel & Save Current Rack as User Preset
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier =
        Modifier
          .width(280.dp)
          .fillMaxHeight()
          .clip(RoundedCornerShape(8.dp))
          .background(RackSurface)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(12.dp),
    ) {
      Text("TARGET CHANNEL", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        project.tracks.forEach { t ->
          StudioTogglePill(
            label = t.name,
            active = selectedTrackId == t.id,
            activeColor = Color(t.colorHex),
            onClick = { onSelectTrack(t.id) },
          )
        }
        StudioTogglePill(
          label = "Master Out",
          active = selectedTrackId == StudioViewModel.MASTER_BUS_ID,
          activeColor = StudioAmber,
          onClick = { onSelectTrack(StudioViewModel.MASTER_BUS_ID) },
        )
      }

      Spacer(Modifier.height(4.dp))
      Text("SAVE CURRENT RACK PRESET", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
      Text("Saves all active plugins & settings from '$targetTrackName'.", color = TextSecondary, fontSize = 11.sp)

      OutlinedTextField(
        value = newPresetName,
        onValueChange = { newPresetName = it },
        label = { Text("Preset Name") },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = StudioCyan, unfocusedBorderColor = HairlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
        modifier = Modifier.fillMaxWidth().testTag("preset_name_input"),
      )

      Button(
        onClick = {
          if (newPresetName.isNotBlank()) {
            onSavePreset(newPresetName.trim(), "User")
            newPresetName = ""
          }
        },
        enabled = newPresetName.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = CubaseBlue),
        modifier = Modifier.fillMaxWidth().testTag("save_preset_confirm_button"),
      ) {
        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text("Save Rack Preset", fontSize = 12.sp)
      }
    }

    // Right Column: Category Filters & Factory/User Presets List
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier =
        Modifier
          .weight(1f)
          .fillMaxHeight()
          .clip(RoundedCornerShape(8.dp))
          .background(ConsoleSurface)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(12.dp),
    ) {
      Text("PRESET BROWSER (${filtered.size}) — APPLY TO: $targetTrackName", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        categories.forEach { cat ->
          StudioTogglePill(
            label = cat,
            active = selectedCategory == cat,
            activeColor = StudioCyan,
            onClick = { selectedCategory = cat },
          )
        }
      }

      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
        items(filtered, key = { it.id }) { preset ->
          val activeSummary = preset.rack.activePluginsSummary().joinToString(" · ") { it.shortTag }.ifBlank { "Clean" }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier =
              Modifier
                .fillMaxWidth()
                .testTag("preset_item_${preset.id}")
                .clip(RoundedCornerShape(6.dp))
                .background(ControlWell)
                .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                .clickable { onApplyPreset(preset) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(preset.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(if (preset.isFactory) CubaseBlue.copy(alpha = 0.2f) else StudioAmber.copy(alpha = 0.2f))
                      .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                  Text(
                    text = if (preset.isFactory) "FACTORY" else "USER",
                    color = if (preset.isFactory) StudioCyan else StudioAmber,
                    fontFamily = StudioMonoFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
              Text("${preset.category} · FX: $activeSummary", color = TextSecondary, fontSize = 10.sp)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(MeterGreen.copy(alpha = 0.18f))
                    .border(1.dp, MeterGreen.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .clickable { onApplyPreset(preset) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MeterGreen, modifier = Modifier.size(13.dp))
                  Text("Load", color = MeterGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }
              if (!preset.isFactory) {
                IconButton(onClick = { onDeletePreset(preset.id) }, modifier = Modifier.size(32.dp)) {
                  Icon(Icons.Default.Delete, contentDescription = "Delete preset", tint = RecordCrimson, modifier = Modifier.size(16.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}
