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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.audio.model.AudioEngineDiagnostics
import com.example.audio.model.AudioTrack
import com.example.audio.model.DawProject
import com.example.audio.model.MasterBusSettings
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.PluginType
import com.example.audio.model.ReverbSettings
import com.example.audio.model.TrackMeterState
import com.example.ui.StudioViewModel
import com.example.ui.components.StereoLedMeter
import com.example.ui.components.StudioParameterSlider
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.StudioTogglePill
import com.example.ui.components.TimecodeFormatter
import com.example.ui.components.VerticalChannelFader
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

@Composable
fun MixerScreen(
  project: DawProject,
  selectedTrackId: String,
  trackMeters: Map<String, TrackMeterState>,
  masterMeter: TrackMeterState,
  diagnostics: AudioEngineDiagnostics,
  onSelectTrack: (String) -> Unit,
  onSetTrackVolume: (String, Float) -> Unit,
  onSetTrackPan: (String, Float) -> Unit,
  onSetTrackSends: (String, Float?, Float?) -> Unit,
  onToggleMute: (String) -> Unit,
  onToggleSolo: (String) -> Unit,
  onToggleArm: (String) -> Unit,
  onToggleMonitor: (String) -> Unit,
  onTogglePluginBypass: (String, PluginType) -> Unit,
  onSetMasterVolume: (Float) -> Unit,
  onUpdateSendReverb: ((ReverbSettings) -> ReverbSettings) -> Unit,
  onUpdateSendDelay: ((PingPongDelaySettings) -> PingPongDelaySettings) -> Unit,
  onOpenPlugin: (String, PluginType) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(modifier = modifier.fillMaxSize().background(ObsidianVoid)) {
    // Scrollable Channel Strips + Send Return Buses
    Row(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier =
        Modifier
          .weight(1f)
          .fillMaxHeight()
          .horizontalScroll(rememberScrollState())
          .padding(6.dp),
    ) {
      project.tracks.forEachIndexed { idx, track ->
        MixerChannelStrip(
          channelNumber = idx + 1,
          track = track,
          selected = track.id == selectedTrackId,
          meter = trackMeters[track.id] ?: TrackMeterState(),
          onSelect = { onSelectTrack(track.id) },
          onVolumeChange = { onSetTrackVolume(track.id, it) },
          onPanChange = { onSetTrackPan(track.id, it) },
          onSetSends = { rev, dly -> onSetTrackSends(track.id, rev, dly) },
          onToggleMute = { onToggleMute(track.id) },
          onToggleSolo = { onToggleSolo(track.id) },
          onToggleArm = { onToggleArm(track.id) },
          onToggleMonitor = { onToggleMonitor(track.id) },
          onTogglePluginBypass = { type -> onTogglePluginBypass(track.id, type) },
          onOpenPlugin = { type -> onOpenPlugin(track.id, type) },
        )
      }

      // Master Send FX Return Strips
      SendReturnsStrip(
        sendReverb = project.master.sendReverb,
        sendDelay = project.master.sendDelay,
        onUpdateSendReverb = onUpdateSendReverb,
        onUpdateSendDelay = onUpdateSendDelay,
      )
    }

    // Pinned Master Stereo Out Strip
    MasterChannelStrip(
      master = project.master,
      selected = selectedTrackId == StudioViewModel.MASTER_BUS_ID,
      meter = masterMeter,
      diagnostics = diagnostics,
      onSelect = { onSelectTrack(StudioViewModel.MASTER_BUS_ID) },
      onVolumeChange = onSetMasterVolume,
      onOpenPlugin = { type -> onOpenPlugin(StudioViewModel.MASTER_BUS_ID, type) },
      modifier = Modifier.padding(top = 6.dp, bottom = 6.dp, end = 6.dp),
    )
  }
}

@Composable
private fun MixerChannelStrip(
  channelNumber: Int,
  track: AudioTrack,
  selected: Boolean,
  meter: TrackMeterState,
  onSelect: () -> Unit,
  onVolumeChange: (Float) -> Unit,
  onPanChange: (Float) -> Unit,
  onSetSends: (Float?, Float?) -> Unit,
  onToggleMute: () -> Unit,
  onToggleSolo: () -> Unit,
  onToggleArm: () -> Unit,
  onToggleMonitor: () -> Unit,
  onTogglePluginBypass: (PluginType) -> Unit,
  onOpenPlugin: (PluginType) -> Unit,
) {
  val accent = Color(track.colorHex)
  val border = if (selected) accent else HairlineBorder
  val activeFxCount = track.rack.activePluginsSummary().size

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      Modifier
        .width(142.dp)
        .fillMaxHeight()
        .testTag("mixer_strip_$channelNumber")
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) ConsoleElevated else ConsoleSurface)
        .border(1.dp, border, RoundedCornerShape(8.dp))
        .clickable(onClick = onSelect)
        .padding(6.dp),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(4.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(accent)
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = "$channelNumber ${track.name}",
      color = TextPrimary,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(Modifier.height(5.dp))

    // Insert FX Rack Slots + Quick EQ/Comp Section
    Column(
      verticalArrangement = Arrangement.spacedBy(3.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(5.dp))
          .background(RackSurface)
          .border(1.dp, SubtleDivider, RoundedCornerShape(5.dp))
          .padding(4.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("EQ", track.rack.eq.enabled, CubaseBlue, Modifier.weight(1f)) { onOpenPlugin(PluginType.PARAMETRIC_EQ) }
        InsertSlotBadge("COMP", track.rack.compressor.enabled, StudioAmber, Modifier.weight(1f)) { onOpenPlugin(PluginType.COMPRESSOR) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("P-PNG", track.rack.pingPongDelay.enabled, StudioCyan, Modifier.weight(1f)) { onOpenPlugin(PluginType.PING_PONG_DELAY) }
        InsertSlotBadge("DUAL", track.rack.dualEcho.enabled, MeterGreen, Modifier.weight(1f)) { onOpenPlugin(PluginType.DUAL_ECHO) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("REV", track.rack.reverb.enabled, LoopViolet, Modifier.weight(1f)) { onOpenPlugin(PluginType.REVERB) }
        InsertSlotBadge("FX ($activeFxCount)", activeFxCount > 0, TextPrimary, Modifier.weight(1f)) {
          onOpenPlugin(track.rack.activePluginsSummary().firstOrNull() ?: PluginType.STEREO_DELAY)
        }
      }
      // Quick EQ & Comp bypass switches
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        StudioTogglePill(
          label = "EQ ON",
          active = track.rack.eq.enabled,
          activeColor = CubaseBlue,
          onClick = { onTogglePluginBypass(PluginType.PARAMETRIC_EQ) },
          modifier = Modifier.weight(1f).height(20.dp),
        )
        StudioTogglePill(
          label = "CMP",
          active = track.rack.compressor.enabled,
          activeColor = StudioAmber,
          onClick = { onTogglePluginBypass(PluginType.COMPRESSOR) },
          modifier = Modifier.weight(1f).height(20.dp),
        )
      }
    }

    Spacer(Modifier.height(4.dp))

    // Send FX Sliders (Reverb Send & Ping-Pong Delay Send)
    Column(
      verticalArrangement = Arrangement.spacedBy(2.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(5.dp))
          .background(ControlWell)
          .padding(horizontal = 5.dp, vertical = 3.dp),
    ) {
      StudioParameterSlider(
        label = "Snd Rev",
        valueText = "${(track.sendReverbLevel * 100f).roundToInt()}%",
        value = track.sendReverbLevel,
        valueRange = 0f..1f,
        accentColor = LoopViolet,
        onValueChange = { onSetSends(it, null) },
      )
      StudioParameterSlider(
        label = "Snd Dly",
        valueText = "${(track.sendDelayLevel * 100f).roundToInt()}%",
        value = track.sendDelayLevel,
        valueRange = 0f..1f,
        accentColor = StudioCyan,
        onValueChange = { onSetSends(null, it) },
      )
    }

    Spacer(Modifier.height(4.dp))

    // Pan Rotary Knob + M/S/R/MON
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      StudioRotaryKnob(
        value = track.pan,
        valueRange = -1f..1f,
        defaultValue = 0f,
        label = "PAN",
        valueLabel = TimecodeFormatter.formatPan(track.pan),
        accentColor = accent,
        size = 44.dp,
        onValueChange = onPanChange,
      )
      Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f).padding(start = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
          StudioTogglePill("M", track.muted, StudioAmber, onToggleMute, Modifier.weight(1f).height(24.dp))
          StudioTogglePill("S", track.solo, CubaseBlue, onToggleSolo, Modifier.weight(1f).height(24.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
          StudioTogglePill("R", track.armed, RecordCrimson, onToggleArm, Modifier.weight(1f).height(24.dp))
          StudioTogglePill("MN", track.monitorEnabled, MeterGreen, onToggleMonitor, Modifier.weight(1f).height(24.dp))
        }
      }
    }

    Spacer(Modifier.height(4.dp))

    // dB Readout
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(ControlWell).padding(vertical = 2.dp),
    ) {
      Text(
        text = TimecodeFormatter.formatGainDb(track.volumeGain),
        color = if (meter.clipped) RecordCrimson else TextPrimary,
        fontFamily = StudioMonoFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
      )
    }

    Spacer(Modifier.height(4.dp))

    // Fader + Stereo LED Meter
    Row(
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      VerticalChannelFader(
        gain = track.volumeGain,
        onGainChange = onVolumeChange,
        accentColor = accent,
        modifier = Modifier.fillMaxHeight(),
      )
      Spacer(Modifier.width(4.dp))
      StereoLedMeter(
        peakLeft = meter.peakLeft,
        peakRight = meter.peakRight,
        rmsLeft = meter.rmsLeft,
        rmsRight = meter.rmsRight,
        modifier = Modifier.width(18.dp).fillMaxHeight().padding(vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun SendReturnsStrip(
  sendReverb: ReverbSettings,
  sendDelay: PingPongDelaySettings,
  onUpdateSendReverb: ((ReverbSettings) -> ReverbSettings) -> Unit,
  onUpdateSendDelay: ((PingPongDelaySettings) -> PingPongDelaySettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier =
      Modifier
        .width(138.dp)
        .fillMaxHeight()
        .clip(RoundedCornerShape(8.dp))
        .background(RackSurface)
        .border(1.dp, LoopViolet.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
        .padding(7.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(LoopViolet))
    Text("FX RETURNS", color = LoopViolet, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)

    // Send Reverb Bus
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(ConsoleSurface).padding(6.dp),
    ) {
      Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("FX1 REVERB", color = LoopViolet, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        StudioTogglePill(
          label = if (sendReverb.enabled) "ON" else "OFF",
          active = sendReverb.enabled,
          activeColor = LoopViolet,
          onClick = { onUpdateSendReverb { it.copy(enabled = !it.enabled) } },
          modifier = Modifier.height(20.dp),
        )
      }
      StudioParameterSlider(
        label = "Room",
        valueText = "${(sendReverb.roomSize * 100f).roundToInt()}%",
        value = sendReverb.roomSize,
        valueRange = 0.1f..0.98f,
        accentColor = LoopViolet,
        onValueChange = { v -> onUpdateSendReverb { it.copy(roomSize = v) } },
      )
      StudioParameterSlider(
        label = "Return",
        valueText = "${(sendReverb.wetDry * 100f).roundToInt()}%",
        value = sendReverb.wetDry,
        valueRange = 0f..1f,
        accentColor = LoopViolet,
        onValueChange = { v -> onUpdateSendReverb { it.copy(wetDry = v) } },
      )
    }

    // Send Ping Pong Delay Bus
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(ConsoleSurface).padding(6.dp),
    ) {
      Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("FX2 P-PONG", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        StudioTogglePill(
          label = if (sendDelay.enabled) "ON" else "OFF",
          active = sendDelay.enabled,
          activeColor = StudioCyan,
          onClick = { onUpdateSendDelay { it.copy(enabled = !it.enabled) } },
          modifier = Modifier.height(20.dp),
        )
      }
      StudioParameterSlider(
        label = "Time",
        valueText = "${sendDelay.delayTimeMs.roundToInt()} ms",
        value = sendDelay.delayTimeMs,
        valueRange = 40f..1200f,
        accentColor = StudioCyan,
        onValueChange = { v -> onUpdateSendDelay { it.copy(delayTimeMs = v) } },
      )
      StudioParameterSlider(
        label = "Feedback",
        valueText = "${(sendDelay.feedback * 100f).roundToInt()}%",
        value = sendDelay.feedback,
        valueRange = 0f..0.9f,
        accentColor = StudioCyan,
        onValueChange = { v -> onUpdateSendDelay { it.copy(feedback = v) } },
      )
      StudioParameterSlider(
        label = "Return",
        valueText = "${(sendDelay.mix * 100f).roundToInt()}%",
        value = sendDelay.mix,
        valueRange = 0f..1f,
        accentColor = StudioCyan,
        onValueChange = { v -> onUpdateSendDelay { it.copy(mix = v) } },
      )
    }
  }
}

@Composable
private fun MasterChannelStrip(
  master: MasterBusSettings,
  selected: Boolean,
  meter: TrackMeterState,
  diagnostics: AudioEngineDiagnostics,
  onSelect: () -> Unit,
  onVolumeChange: (Float) -> Unit,
  onOpenPlugin: (PluginType) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      modifier
        .width(138.dp)
        .fillMaxHeight()
        .testTag("master_mixer_strip")
        .clip(RoundedCornerShape(8.dp))
        .background(RackSurface)
        .border(1.2.dp, if (selected) RecordCrimson else StudioAmber.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        .clickable(onClick = onSelect)
        .padding(6.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(RecordCrimson))
    Spacer(Modifier.height(4.dp))
    Text("STEREO OUT", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Text(
      text = diagnostics.activeOutputTypeLabel,
      color = if (diagnostics.isHeadphonesConnected) MeterGreen else TextMuted,
      fontFamily = StudioMonoFontFamily,
      fontSize = 9.sp,
    )

    Spacer(Modifier.height(5.dp))

    Column(
      verticalArrangement = Arrangement.spacedBy(3.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(ControlWell).padding(4.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("EQ", master.rack.eq.enabled, CubaseBlue, Modifier.weight(1f)) { onOpenPlugin(PluginType.PARAMETRIC_EQ) }
        InsertSlotBadge("COMP", master.rack.compressor.enabled, StudioAmber, Modifier.weight(1f)) { onOpenPlugin(PluginType.COMPRESSOR) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("LIMIT", master.rack.limiter.enabled, RecordCrimson, Modifier.weight(1f)) { onOpenPlugin(PluginType.LIMITER) }
        InsertSlotBadge("REV", master.rack.reverb.enabled, LoopViolet, Modifier.weight(1f)) { onOpenPlugin(PluginType.REVERB) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        InsertSlotBadge("P-PNG", master.rack.pingPongDelay.enabled, StudioCyan, Modifier.weight(1f)) { onOpenPlugin(PluginType.PING_PONG_DELAY) }
        InsertSlotBadge("ALL FX", master.rack.activePluginsSummary().isNotEmpty(), TextPrimary, Modifier.weight(1f)) {
          onOpenPlugin(PluginType.LIMITER)
        }
      }
    }

    Spacer(Modifier.height(4.dp))

    Text(
      text = "GR -${String.format("%.1f", meter.gainReductionDb)} dB",
      color = if (meter.gainReductionDb > 0.5f) StudioAmber else TextMuted,
      fontFamily = StudioMonoFontFamily,
      fontSize = 9.sp,
    )

    Spacer(Modifier.height(4.dp))

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(ControlWell).padding(vertical = 2.dp),
    ) {
      Text(
        text = TimecodeFormatter.formatGainDb(master.volumeGain),
        color = TextPrimary,
        fontFamily = StudioMonoFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
      )
    }

    Spacer(Modifier.height(4.dp))

    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
      VerticalChannelFader(
        gain = master.volumeGain,
        onGainChange = onVolumeChange,
        accentColor = StudioAmber,
        modifier = Modifier.fillMaxHeight(),
      )
      Spacer(Modifier.width(4.dp))
      StereoLedMeter(
        peakLeft = meter.peakLeft,
        peakRight = meter.peakRight,
        rmsLeft = meter.rmsLeft,
        rmsRight = meter.rmsRight,
        modifier = Modifier.width(20.dp).fillMaxHeight().padding(vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun InsertSlotBadge(
  label: String,
  active: Boolean,
  color: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .height(22.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(if (active) color.copy(alpha = 0.25f) else ConsoleSurface)
        .border(1.dp, if (active) color else HairlineBorder, RoundedCornerShape(4.dp))
        .clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      color = if (active) color else TextSecondary,
      fontFamily = StudioMonoFontFamily,
      fontSize = 9.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
    )
  }
}
