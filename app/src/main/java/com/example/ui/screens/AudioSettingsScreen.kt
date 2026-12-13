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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.model.AudioDeviceSummary
import com.example.audio.model.AudioEngineDiagnostics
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioSettingsScreen(
  diagnostics: AudioEngineDiagnostics,
  onRequestMicPermission: () -> Unit,
  onRefreshDevices: () -> Unit,
  onSelectInputDevice: (Int?) -> Unit,
  onSelectOutputDevice: (Int?) -> Unit,
  onConfigureEngine: (Int, Int) -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier.fillMaxSize().background(ObsidianVoid).verticalScroll(rememberScrollState()).padding(12.dp),
  ) {
    // Error Banner
    diagnostics.audioError?.let { err ->
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(RecordCrimson.copy(alpha = 0.16f))
            .border(1.dp, RecordCrimson, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
          Icon(Icons.Default.Warning, contentDescription = null, tint = RecordCrimson, modifier = Modifier.size(18.dp))
          Text(err, color = TextPrimary, fontSize = 12.sp)
        }
        OutlinedButton(onClick = onDismissError) {
          Text("Dismiss", color = TextPrimary, fontSize = 11.sp)
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      // Left Column: Sample Rate, Buffer Size, Latency & Mic Permission
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
        // Engine Sample Rate & Buffer Size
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
          Text("REAL-TIME AUDIO ENGINE CONFIGURATION", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)

          Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Low-Latency AudioTrack", color = TextSecondary, fontSize = 11.sp)
            Text(
              text = if (diagnostics.lowLatencyModeActive) "ACTIVE (PERFORMANCE_MODE_LOW_LATENCY)" else "STANDARD",
              color = if (diagnostics.lowLatencyModeActive) MeterGreen else StudioAmber,
              fontFamily = StudioMonoFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            )
          }

          Text("Sample Rate", color = TextSecondary, fontSize = 11.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(44100, 48000).forEach { sr ->
              StudioTogglePill(
                label = "$sr Hz",
                active = diagnostics.sampleRate == sr,
                activeColor = StudioCyan,
                testTag = "audio_sr_$sr",
                onClick = { onConfigureEngine(sr, diagnostics.framesPerBuffer) },
              )
            }
          }

          Text("Audio Buffer Size (Frames)", color = TextSecondary, fontSize = 11.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(128, 256, 512, 1024).forEach { buf ->
              StudioTogglePill(
                label = "$buf frames",
                active = diagnostics.framesPerBuffer == buf,
                activeColor = CubaseBlue,
                testTag = "audio_buf_$buf",
                onClick = { onConfigureEngine(diagnostics.sampleRate, buf) },
              )
            }
          }

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(ControlWell)
                .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                .padding(10.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                text = "Estimated Buffer Latency: ~${String.format(Locale.US, "%.1f", diagnostics.estimatedLatencyMs)} ms (single-buffer @ ${diagnostics.sampleRate} Hz)",
                color = StudioAmber,
                fontFamily = StudioMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Actual round-trip latency depends on Android hardware HAL, wired headphones, or USB audio interface. Use wired headphones/USB audio when enabling track Monitor (MON) to prevent feedback.",
                color = TextSecondary,
                fontSize = 10.sp,
              )
            }
          }
        }

        // Microphone Input Status & Live Meter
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
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.Mic, contentDescription = null, tint = if (diagnostics.hasMicPermission) MeterGreen else RecordCrimson, modifier = Modifier.size(18.dp))
              Text("MICROPHONE CAPTURE", color = TextPrimary, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            if (!diagnostics.hasMicPermission) {
              Button(
                onClick = onRequestMicPermission,
                colors = ButtonDefaults.buttonColors(containerColor = RecordCrimson),
                modifier = Modifier.testTag("enable_mic_button"),
              ) {
                Text("Enable Mic", fontSize = 11.sp)
              }
            } else {
              Text("GRANTED", color = MeterGreen, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
          Text("Live Input Peak Level", color = TextSecondary, fontSize = 10.sp)
          LinearProgressIndicator(
            progress = { diagnostics.inputMicLevel.coerceIn(0f, 1f) },
            color = if (diagnostics.inputMicLevel > 0.9f) RecordCrimson else MeterGreen,
            trackColor = ControlWell,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
        }
      }

      // Right Column: Input & Output Audio Device Selection (Headphones, USB Audio, Speakers)
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(RackSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("AUDIO I/O ROUTING", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          OutlinedButton(onClick = onRefreshDevices, modifier = Modifier.height(32.dp).testTag("refresh_audio_devices_button")) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Scan Devices", color = TextPrimary, fontSize = 11.sp)
          }
        }

        // Active Output Status Pill
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(ControlWell)
              .border(1.dp, if (diagnostics.isHeadphonesConnected || diagnostics.isUsbAudioConnected) MeterGreen else HairlineBorder, RoundedCornerShape(6.dp))
              .padding(10.dp),
        ) {
          Icon(
            imageVector =
              when {
                diagnostics.isUsbAudioConnected -> Icons.Default.Usb
                diagnostics.isHeadphonesConnected -> Icons.Default.Headphones
                else -> Icons.Default.Speaker
              },
            contentDescription = null,
            tint = if (diagnostics.isHeadphonesConnected || diagnostics.isUsbAudioConnected) MeterGreen else StudioAmber,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text("Active Output: ${diagnostics.activeOutputDeviceName}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
              text =
                when {
                  diagnostics.isUsbAudioConnected -> "USB Audio Device detected"
                  diagnostics.isHeadphonesConnected -> "Wired / Headset Headphones connected"
                  else -> "Built-in Speaker (Plug in headphones or USB interface for best monitoring)"
                },
              color = TextSecondary,
              fontSize = 10.sp,
            )
          }
        }

        Text("OUTPUT DEVICES", color = TextMuted, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        DeviceSelectionRow(
          label = "System Automatic Routing",
          sublabel = "Default Android output",
          selected = diagnostics.selectedOutputDeviceId == null,
          onClick = { onSelectOutputDevice(null) },
        )
        diagnostics.availableOutputs.forEach { dev ->
          DeviceSelectionRow(
            label = dev.name,
            sublabel = dev.typeLabel,
            selected = diagnostics.selectedOutputDeviceId == dev.id,
            onClick = { onSelectOutputDevice(dev.id) },
          )
        }

        Spacer(Modifier.height(4.dp))
        Text("INPUT DEVICES", color = TextMuted, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        DeviceSelectionRow(
          label = "System Default Microphone",
          sublabel = "Default Android capture",
          selected = diagnostics.selectedInputDeviceId == null,
          onClick = { onSelectInputDevice(null) },
        )
        diagnostics.availableInputs.forEach { dev ->
          DeviceSelectionRow(
            label = dev.name,
            sublabel = dev.typeLabel,
            selected = diagnostics.selectedInputDeviceId == dev.id,
            onClick = { onSelectInputDevice(dev.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun DeviceSelectionRow(
  label: String,
  sublabel: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(6.dp))
        .background(if (selected) CubaseBlue.copy(alpha = 0.18f) else ConsoleSurface)
        .border(1.dp, if (selected) CubaseBlue else HairlineBorder, RoundedCornerShape(6.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 7.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, color = TextPrimary, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
      Text(sublabel, color = TextMuted, fontFamily = StudioMonoFontFamily, fontSize = 9.sp)
    }
    if (selected) {
      Text("SELECTED", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
  }
}
