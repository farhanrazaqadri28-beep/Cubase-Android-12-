package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.model.DawProject
import com.example.audio.model.PluginType
import com.example.audio.model.TrackMeterState
import com.example.audio.model.TrackPluginRack
import com.example.ui.StudioViewModel
import com.example.ui.theme.ConsoleElevated
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RackSurface
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PluginManagerScreen(
  project: DawProject,
  selectedTrackId: String,
  activePluginType: PluginType,
  trackMeters: Map<String, TrackMeterState>,
  masterMeter: TrackMeterState,
  onSelectTrack: (String) -> Unit,
  onSelectPluginType: (PluginType) -> Unit,
  onTogglePluginBypass: (String, PluginType) -> Unit,
  onUpdateRack: ((TrackPluginRack) -> TrackPluginRack) -> Unit,
  onOpenPresets: () -> Unit,
  onSavePreset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isMaster = selectedTrackId == StudioViewModel.MASTER_BUS_ID
  val targetTrack = project.tracks.find { it.id == selectedTrackId } ?: project.tracks.first()
  val activeTargetId = if (isMaster) StudioViewModel.MASTER_BUS_ID else targetTrack.id
  val rack = if (isMaster) project.master.rack else targetTrack.rack
  val targetName = if (isMaster) "Master Stereo Out" else targetTrack.name
  val targetColor = if (isMaster) StudioAmber else Color(targetTrack.colorHex)
  val meter = if (isMaster) masterMeter else (trackMeters[targetTrack.id] ?: TrackMeterState())
  val pluginEnabled = rack.isEnabled(activePluginType)

  Column(modifier = modifier.fillMaxSize().background(ObsidianVoid)) {
    // Top Target Track / Master Bus Selector Bar
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .background(RackSurface)
          .border(1.dp, SubtleDivider)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
      Text("TARGET:", color = TextMuted, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
      project.tracks.forEach { t ->
        val sel = !isMaster && t.id == targetTrack.id
        val c = Color(t.colorHex)
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(5.dp))
              .background(if (sel) c.copy(alpha = 0.22f) else ControlWell)
              .border(1.dp, if (sel) c else HairlineBorder, RoundedCornerShape(5.dp))
              .clickable { onSelectTrack(t.id) }
              .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
          Text(t.name, color = if (sel) c else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
      }
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (isMaster) StudioAmber.copy(alpha = 0.22f) else ControlWell)
            .border(1.dp, if (isMaster) StudioAmber else HairlineBorder, RoundedCornerShape(5.dp))
            .clickable { onSelectTrack(StudioViewModel.MASTER_BUS_ID) }
            .padding(horizontal = 9.dp, vertical = 5.dp),
      ) {
        Text("Master Bus", color = if (isMaster) StudioAmber else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
    }

    // Two-Pane Studio Plugin Manager: Left Rack List (All 14 Plugins) + Right Active Plugin Window
    Row(modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      // Left 14-Plugin Insert Rack List
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
          Modifier
            .width(226.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(RackSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
      ) {
        Text("INSERT RACK (${rack.activePluginsSummary().size}/14)", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))

        val grouped = PluginType.entries.groupBy { it.category }
        grouped.forEach { (category, plugins) ->
          Text(
            text = category.uppercase(),
            color = TextMuted,
            fontFamily = StudioMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
          )
          plugins.forEach { type ->
            val enabled = rack.isEnabled(type)
            val selected = activePluginType == type
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .testTag("plugin_select_${type.name.lowercase()}")
                  .clip(RoundedCornerShape(6.dp))
                  .background(if (selected) ConsoleElevated else ConsoleSurface)
                  .border(1.dp, if (selected) StudioCyan else HairlineBorder, RoundedCornerShape(6.dp))
                  .clickable { onSelectPluginType(type) }
                  .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                Box(
                  modifier =
                    Modifier
                      .size(10.dp)
                      .testTag("plugin_power_${type.name.lowercase()}")
                      .clip(CircleShape)
                      .background(if (enabled) MeterGreen else TextMuted.copy(alpha = 0.3f))
                      .clickable { onTogglePluginBypass(activeTargetId, type) }
                )
                Text(
                  text = type.displayName,
                  color = if (selected) TextPrimary else if (enabled) TextPrimary else TextSecondary,
                  fontSize = 11.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = type.shortTag,
                color = if (enabled) StudioCyan else TextMuted,
                fontFamily = StudioMonoFontFamily,
                fontSize = 9.sp,
              )
            }
          }
        }
      }

      // Right Active Plugin Window
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(RackSurface)
            .border(1.dp, targetColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
      ) {
        // Plugin Window Header Bar
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(ControlWell)
              .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Column {
            Text(
              text = activePluginType.displayName.uppercase(),
              color = StudioCyan,
              fontFamily = StudioMonoFontFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "$targetName · ${activePluginType.category}",
              color = TextSecondary,
              fontSize = 10.sp,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = if (pluginEnabled) "ACTIVE" else "BYPASSED",
              color = if (pluginEnabled) MeterGreen else TextMuted,
              fontFamily = StudioMonoFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            )
            Switch(
              checked = pluginEnabled,
              onCheckedChange = { onTogglePluginBypass(activeTargetId, activePluginType) },
              colors = SwitchDefaults.colors(checkedThumbColor = MeterGreen, checkedTrackColor = MeterGreen.copy(alpha = 0.35f)),
              modifier = Modifier.testTag("plugin_window_bypass_toggle"),
            )
          }
        }

        // Plugin Body
        when (activePluginType) {
          PluginType.PING_PONG_DELAY ->
            PingPongDelayPluginWindow(
              settings = rack.pingPongDelay,
              bpm = project.bpm,
              onChange = { next -> onUpdateRack { it.copy(pingPongDelay = next) } },
              onOpenPresets = onOpenPresets,
              onSavePreset = onSavePreset,
            )
          PluginType.DUAL_ECHO ->
            DualEchoPluginWindow(
              settings = rack.dualEcho,
              onChange = { next -> onUpdateRack { it.copy(dualEcho = next) } },
              onOpenPresets = onOpenPresets,
              onSavePreset = onSavePreset,
            )
          PluginType.STEREO_DELAY ->
            StereoDelayPluginWindow(
              settings = rack.stereoDelay,
              bpm = project.bpm,
              onChange = { next -> onUpdateRack { it.copy(stereoDelay = next) } },
              onOpenPresets = onOpenPresets,
              onSavePreset = onSavePreset,
            )
          PluginType.PARAMETRIC_EQ ->
            ParametricEqPluginWindow(
              settings = rack.eq,
              sampleRate = project.sampleRate.toFloat(),
              onChange = { next -> onUpdateRack { it.copy(eq = next) } },
            )
          PluginType.COMPRESSOR ->
            CompressorPluginWindow(
              settings = rack.compressor,
              meter = meter,
              onChange = { next -> onUpdateRack { it.copy(compressor = next) } },
            )
          PluginType.REVERB ->
            ReverbPluginWindow(
              settings = rack.reverb,
              onChange = { next -> onUpdateRack { it.copy(reverb = next) } },
            )
          PluginType.NOISE_GATE ->
            NoiseGatePluginWindow(
              settings = rack.noiseGate,
              meter = meter,
              onChange = { next -> onUpdateRack { it.copy(noiseGate = next) } },
            )
          PluginType.LIMITER ->
            LimiterPluginWindow(
              settings = rack.limiter,
              meter = meter,
              onChange = { next -> onUpdateRack { it.copy(limiter = next) } },
            )
          PluginType.CHORUS ->
            ChorusPluginWindow(
              settings = rack.chorus,
              onChange = { next -> onUpdateRack { it.copy(chorus = next) } },
            )
          PluginType.FLANGER ->
            FlangerPluginWindow(
              settings = rack.flanger,
              onChange = { next -> onUpdateRack { it.copy(flanger = next) } },
            )
          PluginType.PHASER ->
            PhaserPluginWindow(
              settings = rack.phaser,
              onChange = { next -> onUpdateRack { it.copy(phaser = next) } },
            )
          PluginType.DISTORTION ->
            DistortionPluginWindow(
              settings = rack.distortion,
              onChange = { next -> onUpdateRack { it.copy(distortion = next) } },
            )
          PluginType.HIGH_PASS_FILTER ->
            HighPassFilterPluginWindow(
              settings = rack.highPassFilter,
              onChange = { next -> onUpdateRack { it.copy(highPassFilter = next) } },
            )
          PluginType.LOW_PASS_FILTER ->
            LowPassFilterPluginWindow(
              settings = rack.lowPassFilter,
              onChange = { next -> onUpdateRack { it.copy(lowPassFilter = next) } },
            )
        }
      }
    }
  }
}
