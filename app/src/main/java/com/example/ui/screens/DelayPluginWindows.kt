package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.model.DelaySyncDivision
import com.example.audio.model.DualEchoSettings
import com.example.audio.model.PingPongDelaySettings
import com.example.audio.model.StereoDelayPluginSettings
import com.example.ui.components.StudioParameterSlider
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.StudioTogglePill
import com.example.ui.components.TimecodeFormatter
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LoopViolet
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PingPongDelayPluginWindow(
  settings: PingPongDelaySettings,
  bpm: Float,
  onChange: (PingPongDelaySettings) -> Unit,
  onOpenPresets: () -> Unit,
  onSavePreset: () -> Unit,
) {
  val effLeftMs = settings.effectiveLeftMs(bpm)
  val effRightMs = settings.effectiveRightMs(bpm)

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Stereo Ping Pong Tap Visualizer Canvas (1st Echo L -> 2nd Echo R -> alternating L/R)
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(106.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(ControlWell)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(8.dp),
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
        val midY = size.height / 2f
        drawLine(HairlineBorder, Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())

        var accMs = 0f
        val maxWindowMs = (effLeftMs + effRightMs) * 4.5f
        for (tap in 1..8) {
          val isLeft = tap % 2 == 1
          accMs += if (isLeft) effLeftMs else effRightMs
          val x = ((accMs / maxWindowMs.coerceAtLeast(100f)) * (size.width - 20f)) + 10f
          val amp = settings.feedback.pow(tap - 1).coerceIn(0.05f, 1f) * (size.height * 0.40f)
          val barW = 8.dp.toPx()
          if (isLeft) {
            drawRoundRect(
              color = StudioCyan,
              topLeft = Offset(x - barW / 2f, midY - amp),
              size = Size(barW, amp),
              cornerRadius = CornerRadius(2.dp.toPx()),
            )
          } else {
            drawRoundRect(
              color = StudioAmber,
              topLeft = Offset(x - barW / 2f, midY),
              size = Size(barW, amp),
              cornerRadius = CornerRadius(2.dp.toPx()),
            )
          }
        }
      }
      Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("L: 1st Echo (${effLeftMs.roundToInt()}ms)", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text("R: 2nd Echo (${effRightMs.roundToInt()}ms)", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
      }
    }

    // Mode & Timing Toggles + Presets
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      StudioTogglePill(
        label = if (settings.syncMode) "SYNC: BPM (${bpm.roundToInt()})" else "SYNC: FREE MS",
        active = settings.syncMode,
        activeColor = StudioCyan,
        testTag = "ping_pong_sync_toggle",
        onClick = { onChange(settings.copy(syncMode = !settings.syncMode)) },
      )
      StudioTogglePill(
        label = if (settings.independentRightTiming) "R TIMING: INDEP" else "R TIMING: LINKED",
        active = settings.independentRightTiming,
        activeColor = StudioAmber,
        testTag = "ping_pong_indep_right_toggle",
        onClick = { onChange(settings.copy(independentRightTiming = !settings.independentRightTiming)) },
      )
      OutlinedButton(onClick = onOpenPresets, modifier = Modifier.height(34.dp).testTag("ping_pong_preset_load")) {
        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Load Preset", color = TextPrimary, fontSize = 11.sp)
      }
      OutlinedButton(onClick = onSavePreset, modifier = Modifier.height(34.dp).testTag("ping_pong_preset_save")) {
        Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Save Preset", color = TextPrimary, fontSize = 11.sp)
      }
    }

    // Delay Timing (Free ms or Musical Note Divisions)
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      if (settings.syncMode) {
        Text("LEFT NOTE DIVISION (${effLeftMs.roundToInt()} ms)", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          DelaySyncDivision.entries.filter { it != DelaySyncDivision.FREE }.forEach { div ->
            StudioTogglePill(
              label = div.label,
              active = settings.syncDivision == div,
              activeColor = StudioCyan,
              testTag = "ping_pong_sync_div_${div.name.lowercase()}",
              onClick = { onChange(settings.copy(syncDivision = div)) },
            )
          }
        }
        if (settings.independentRightTiming) {
          Spacer(Modifier.height(4.dp))
          Text("RIGHT NOTE DIVISION (${effRightMs.roundToInt()} ms)", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            DelaySyncDivision.entries.filter { it != DelaySyncDivision.FREE }.forEach { div ->
              StudioTogglePill(
                label = div.label,
                active = settings.rightSyncDivision == div,
                activeColor = StudioAmber,
                onClick = { onChange(settings.copy(rightSyncDivision = div)) },
              )
            }
          }
        }
      } else {
        StudioParameterSlider(
          label = if (settings.independentRightTiming) "Left Delay Time" else "Delay Time (L & R)",
          valueText = "${settings.delayTimeMs.roundToInt()} ms",
          value = settings.delayTimeMs,
          valueRange = 10f..2000f,
          accentColor = StudioCyan,
          testTag = "ping_pong_delay_time_slider",
          onValueChange = { onChange(settings.copy(delayTimeMs = it)) },
        )
        if (settings.independentRightTiming) {
          StudioParameterSlider(
            label = "Right Delay Time",
            valueText = "${settings.rightDelayTimeMs.roundToInt()} ms",
            value = settings.rightDelayTimeMs,
            valueRange = 10f..2000f,
            accentColor = StudioAmber,
            onValueChange = { onChange(settings.copy(rightDelayTimeMs = it)) },
          )
        }
      }
    }

    // Core Knobs Row: Feedback, Mix, Wet Level, Dry Level, Stereo Width
    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(8.dp),
    ) {
      StudioRotaryKnob(
        value = settings.feedback,
        valueRange = 0f..0.92f,
        defaultValue = 0.48f,
        label = "FEEDBACK",
        valueLabel = "${(settings.feedback * 100f).roundToInt()}%",
        accentColor = StudioCyan,
        onValueChange = { onChange(settings.copy(feedback = it)) },
      )
      StudioRotaryKnob(
        value = settings.mix,
        valueRange = 0f..1f,
        defaultValue = 0.35f,
        label = "MIX",
        valueLabel = "${(settings.mix * 100f).roundToInt()}%",
        accentColor = CubaseBlue,
        onValueChange = { onChange(settings.copy(mix = it)) },
      )
      StudioRotaryKnob(
        value = settings.wetLevel,
        valueRange = 0f..1.5f,
        defaultValue = 1.0f,
        label = "WET LVL",
        valueLabel = "${(settings.wetLevel * 100f).roundToInt()}%",
        accentColor = MeterGreen,
        onValueChange = { onChange(settings.copy(wetLevel = it)) },
      )
      StudioRotaryKnob(
        value = settings.dryLevel,
        valueRange = 0f..1.5f,
        defaultValue = 1.0f,
        label = "DRY LVL",
        valueLabel = "${(settings.dryLevel * 100f).roundToInt()}%",
        accentColor = TextPrimary,
        onValueChange = { onChange(settings.copy(dryLevel = it)) },
      )
      StudioRotaryKnob(
        value = settings.stereoWidth,
        valueRange = 0f..2.0f,
        defaultValue = 1.35f,
        label = "WIDTH",
        valueLabel = "${(settings.stereoWidth * 100f).roundToInt()}%",
        accentColor = StudioAmber,
        onValueChange = { onChange(settings.copy(stereoWidth = it)) },
      )
    }

    // Input Gain, Output Gain, & High-Cut Damping
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioParameterSlider(
        label = "Input Gain",
        valueText = String.format(Locale.US, "%+.1f dB", settings.inputGainDb),
        value = settings.inputGainDb,
        valueRange = -18f..18f,
        accentColor = MeterGreen,
        onValueChange = { onChange(settings.copy(inputGainDb = it)) },
      )
      StudioParameterSlider(
        label = "Output Gain",
        valueText = String.format(Locale.US, "%+.1f dB", settings.outputGainDb),
        value = settings.outputGainDb,
        valueRange = -18f..12f,
        accentColor = StudioAmber,
        onValueChange = { onChange(settings.copy(outputGainDb = it)) },
      )
      StudioParameterSlider(
        label = "Feedback High-Cut",
        valueText = "${settings.highCutHz.roundToInt()} Hz",
        value = settings.highCutHz,
        valueRange = 800f..12000f,
        accentColor = LoopViolet,
        onValueChange = { onChange(settings.copy(highCutHz = it)) },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DualEchoPluginWindow(
  settings: DualEchoSettings,
  onChange: (DualEchoSettings) -> Unit,
  onOpenPresets: () -> Unit,
  onSavePreset: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Dual Tap Visual Stereo Field
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(92.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(ControlWell)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(8.dp),
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(74.dp)) {
        val midY = size.height / 2f
        drawLine(HairlineBorder, Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())
        val maxMs = 2000f
        for (i in 1..4) {
          val x1 = ((settings.delay1TimeMs * i / maxMs) * (size.width - 20f) + 10f).coerceAtMost(size.width - 6f)
          val amp1 = settings.delay1Feedback.pow(i - 1) * (size.height * 0.36f)
          val y1 = midY + settings.delay1Pan * (size.height * 0.35f) - amp1 * 0.5f
          drawRoundRect(StudioCyan, Offset(x1, y1), Size(7.dp.toPx(), amp1), CornerRadius(2.dp.toPx()))

          val x2 = ((settings.delay2TimeMs * i / maxMs) * (size.width - 20f) + 10f).coerceAtMost(size.width - 6f)
          val amp2 = settings.delay2Feedback.pow(i - 1) * (size.height * 0.36f)
          val y2 = midY + settings.delay2Pan * (size.height * 0.35f) - amp2 * 0.5f
          drawRoundRect(MeterGreen, Offset(x2, y2), Size(7.dp.toPx(), amp2), CornerRadius(2.dp.toPx()))
        }
      }
      Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("TAP 1: ${settings.delay1TimeMs.roundToInt()}ms (${TimecodeFormatter.formatPan(settings.delay1Pan)})", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text("TAP 2: ${settings.delay2TimeMs.roundToInt()}ms (${TimecodeFormatter.formatPan(settings.delay2Pan)})", color = MeterGreen, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
      }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = onOpenPresets, modifier = Modifier.height(34.dp)) {
        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Load Preset", color = TextPrimary, fontSize = 11.sp)
      }
      OutlinedButton(onClick = onSavePreset, modifier = Modifier.height(34.dp)) {
        Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Save Preset", color = TextPrimary, fontSize = 11.sp)
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      // Echo 1 Card
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, StudioCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp)).padding(10.dp),
      ) {
        Text("DELAY LINE 1", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StudioParameterSlider("Delay 1 Time", "${settings.delay1TimeMs.roundToInt()} ms", settings.delay1TimeMs, 20f..2000f, StudioCyan, { onChange(settings.copy(delay1TimeMs = it)) }, testTag = "dual_echo_1_time")
        StudioParameterSlider("Delay 1 Feedback", "${(settings.delay1Feedback * 100f).roundToInt()}%", settings.delay1Feedback, 0f..0.92f, StudioCyan, { onChange(settings.copy(delay1Feedback = it)) })
        StudioParameterSlider("Delay 1 L/R Pan", TimecodeFormatter.formatPan(settings.delay1Pan), settings.delay1Pan, -1f..1f, StudioCyan, { onChange(settings.copy(delay1Pan = it)) })
      }
      // Echo 2 Card
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, MeterGreen.copy(alpha = 0.4f), RoundedCornerShape(8.dp)).padding(10.dp),
      ) {
        Text("DELAY LINE 2", color = MeterGreen, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StudioParameterSlider("Delay 2 Time", "${settings.delay2TimeMs.roundToInt()} ms", settings.delay2TimeMs, 20f..2000f, MeterGreen, { onChange(settings.copy(delay2TimeMs = it)) }, testTag = "dual_echo_2_time")
        StudioParameterSlider("Delay 2 Feedback", "${(settings.delay2Feedback * 100f).roundToInt()}%", settings.delay2Feedback, 0f..0.92f, MeterGreen, { onChange(settings.copy(delay2Feedback = it)) })
        StudioParameterSlider("Delay 2 L/R Pan", TimecodeFormatter.formatPan(settings.delay2Pan), settings.delay2Pan, -1f..1f, MeterGreen, { onChange(settings.copy(delay2Pan = it)) })
      }
    }

    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioRotaryKnob(
        value = settings.wetDryMix,
        valueRange = 0f..1f,
        defaultValue = 0.35f,
        label = "WET / DRY",
        valueLabel = "${(settings.wetDryMix * 100f).roundToInt()}%",
        accentColor = CubaseBlue,
        onValueChange = { onChange(settings.copy(wetDryMix = it)) },
      )
      StudioRotaryKnob(
        value = settings.stereoWidth,
        valueRange = 0f..2f,
        defaultValue = 1.25f,
        label = "WIDTH",
        valueLabel = "${(settings.stereoWidth * 100f).roundToInt()}%",
        accentColor = StudioAmber,
        onValueChange = { onChange(settings.copy(stereoWidth = it)) },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StereoDelayPluginWindow(
  settings: StereoDelayPluginSettings,
  bpm: Float,
  onChange: (StereoDelayPluginSettings) -> Unit,
  onOpenPresets: () -> Unit,
  onSavePreset: () -> Unit,
) {
  val effL = settings.effectiveLeftMs(bpm)
  val effR = settings.effectiveRightMs(bpm)

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      StudioTogglePill(
        label = if (settings.syncToBpm) "BPM SYNC ON (${bpm.roundToInt()})" else "SYNC: FREE MS",
        active = settings.syncToBpm,
        activeColor = StudioCyan,
        testTag = "stereo_delay_sync_toggle",
        onClick = { onChange(settings.copy(syncToBpm = !settings.syncToBpm)) },
      )
      StudioTogglePill(
        label = if (settings.linkChannels) "CHANNELS LINKED" else "INDEPENDENT L/R",
        active = settings.linkChannels,
        activeColor = StudioAmber,
        testTag = "stereo_delay_link_toggle",
        onClick = { onChange(settings.copy(linkChannels = !settings.linkChannels)) },
      )
      OutlinedButton(onClick = onOpenPresets, modifier = Modifier.height(34.dp)) {
        Text("Presets", color = TextPrimary, fontSize = 11.sp)
      }
      OutlinedButton(onClick = onSavePreset, modifier = Modifier.height(34.dp)) {
        Text("Save Preset", color = TextPrimary, fontSize = 11.sp)
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(10.dp),
      ) {
        Text("LEFT CHANNEL (${effL.roundToInt()} ms)", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (settings.syncToBpm) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DelaySyncDivision.entries.filter { it != DelaySyncDivision.FREE }.forEach { div ->
              StudioTogglePill(
                label = div.label,
                active = settings.leftSyncDivision == div,
                activeColor = StudioCyan,
                onClick = { onChange(settings.copy(leftSyncDivision = div)) },
              )
            }
          }
        } else {
          StudioParameterSlider("Left Delay Time", "${settings.leftDelayTimeMs.roundToInt()} ms", settings.leftDelayTimeMs, 10f..2000f, StudioCyan, { onChange(settings.copy(leftDelayTimeMs = it)) }, testTag = "stereo_delay_left_time")
        }
        StudioParameterSlider("Left Feedback", "${(settings.leftFeedback * 100f).roundToInt()}%", settings.leftFeedback, 0f..0.92f, StudioCyan, { onChange(settings.copy(leftFeedback = it)) })
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, StudioAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(10.dp),
      ) {
        Text("RIGHT CHANNEL (${effR.roundToInt()} ms)", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (settings.linkChannels) {
          Text("Linked to Left Channel timing.", color = TextMuted, fontSize = 11.sp)
        } else if (settings.syncToBpm) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DelaySyncDivision.entries.filter { it != DelaySyncDivision.FREE }.forEach { div ->
              StudioTogglePill(
                label = div.label,
                active = settings.rightSyncDivision == div,
                activeColor = StudioAmber,
                onClick = { onChange(settings.copy(rightSyncDivision = div)) },
              )
            }
          }
        } else {
          StudioParameterSlider("Right Delay Time", "${settings.rightDelayTimeMs.roundToInt()} ms", settings.rightDelayTimeMs, 10f..2000f, StudioAmber, { onChange(settings.copy(rightDelayTimeMs = it)) }, testTag = "stereo_delay_right_time")
        }
        StudioParameterSlider("Right Feedback", "${(settings.rightFeedback * 100f).roundToInt()}%", settings.rightFeedback, 0f..0.92f, StudioAmber, { onChange(settings.copy(rightFeedback = it)) })
      }
    }

    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioRotaryKnob(
        value = settings.stereoBalance,
        valueRange = -1f..1f,
        defaultValue = 0f,
        label = "BALANCE",
        valueLabel = TimecodeFormatter.formatPan(settings.stereoBalance),
        accentColor = LoopViolet,
        onValueChange = { onChange(settings.copy(stereoBalance = it)) },
      )
      StudioRotaryKnob(
        value = settings.wetDryMix,
        valueRange = 0f..1f,
        defaultValue = 0.30f,
        label = "WET / DRY",
        valueLabel = "${(settings.wetDryMix * 100f).roundToInt()}%",
        accentColor = CubaseBlue,
        onValueChange = { onChange(settings.copy(wetDryMix = it)) },
      )
    }
  }
}
