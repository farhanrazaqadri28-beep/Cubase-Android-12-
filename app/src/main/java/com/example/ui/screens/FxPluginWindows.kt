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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.dsp.BiquadEqProcessor
import com.example.audio.model.ChorusSettings
import com.example.audio.model.CompressorSettings
import com.example.audio.model.DistortionSettings
import com.example.audio.model.DistortionType
import com.example.audio.model.EqSettings
import com.example.audio.model.FlangerSettings
import com.example.audio.model.HighPassFilterSettings
import com.example.audio.model.LimiterSettings
import com.example.audio.model.LowPassFilterSettings
import com.example.audio.model.NoiseGateSettings
import com.example.audio.model.PhaserSettings
import com.example.audio.model.ReverbSettings
import com.example.audio.model.TrackMeterState
import com.example.ui.components.StudioParameterSlider
import com.example.ui.components.StudioRotaryKnob
import com.example.ui.components.StudioTogglePill
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LoopViolet
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun ParametricEqPluginWindow(
  settings: EqSettings,
  sampleRate: Float,
  onChange: (EqSettings) -> Unit,
) {
  var selectedBandIdx by remember { mutableIntStateOf(0) }
  val band = settings.bands.getOrElse(selectedBandIdx) { settings.bands.first() }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Live Frequency Response Curve Canvas
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(124.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(ControlWell)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(8.dp),
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(106.dp)) {
        val midY = size.height / 2f
        drawLine(HairlineBorder, Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())
        val path = Path()
        val steps = 80
        val minLog = ln(20.0)
        val maxLog = ln(20000.0)
        for (i in 0..steps) {
          val frac = i.toFloat() / steps
          val freq = kotlin.math.exp(minLog + frac * (maxLog - minLog)).toFloat()
          val db = BiquadEqProcessor.magnitudeResponseDb(settings, freq, sampleRate).coerceIn(-18f, 18f)
          val x = frac * size.width
          val y = midY - (db / 18f) * (size.height * 0.44f)
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = CubaseBlue, style = Stroke(2.2.dp.toPx()))
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      settings.bands.forEachIndexed { idx, b ->
        StudioTogglePill(
          label = "${b.label} ${String.format(Locale.US, "%+.1f", b.gainDb)}",
          active = selectedBandIdx == idx,
          activeColor = if (b.enabled) CubaseBlue else TextMuted,
          onClick = { selectedBandIdx = idx },
          modifier = Modifier.weight(1f),
        )
      }
    }

    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("BAND ${band.label} (${band.type.name})", color = CubaseBlue, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StudioTogglePill(
          label = if (band.enabled) "BAND ON" else "BAND OFF",
          active = band.enabled,
          activeColor = MeterGreen,
          onClick = {
            onChange(settings.copy(bands = settings.bands.mapIndexed { i, b -> if (i == selectedBandIdx) b.copy(enabled = !b.enabled) else b }))
          },
        )
      }
      StudioParameterSlider("Frequency", "${band.frequencyHz.roundToInt()} Hz", band.frequencyHz, 30f..16000f, CubaseBlue, { freq ->
        onChange(settings.copy(bands = settings.bands.mapIndexed { i, b -> if (i == selectedBandIdx) b.copy(frequencyHz = freq) else b }))
      })
      StudioParameterSlider("Gain", String.format(Locale.US, "%+.1f dB", band.gainDb), band.gainDb, -15f..15f, StudioCyan, { gain ->
        onChange(settings.copy(bands = settings.bands.mapIndexed { i, b -> if (i == selectedBandIdx) b.copy(gainDb = gain) else b }))
      })
      StudioParameterSlider("Resonance Q", String.format(Locale.US, "%.2f", band.q), band.q, 0.4f..6.0f, StudioAmber, { q ->
        onChange(settings.copy(bands = settings.bands.mapIndexed { i, b -> if (i == selectedBandIdx) b.copy(q = q) else b }))
      })
    }
  }
}

@Composable
fun CompressorPluginWindow(
  settings: CompressorSettings,
  meter: TrackMeterState,
  onChange: (CompressorSettings) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ControlWell).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      Text("GAIN REDUCTION", color = TextSecondary, fontFamily = StudioMonoFontFamily, fontSize = 11.sp)
      Text("-${String.format(Locale.US, "%.1f", meter.gainReductionDb)} dB", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }

    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioRotaryKnob(settings.thresholdDb, -48f..0f, -18f, "THRESH", "${settings.thresholdDb.roundToInt()}dB", StudioAmber, onValueChange = { onChange(settings.copy(thresholdDb = it)) })
      StudioRotaryKnob(settings.ratio, 1f..20f, 3.5f, "RATIO", "${String.format(Locale.US, "%.1f", settings.ratio)}:1", CubaseBlue, onValueChange = { onChange(settings.copy(ratio = it)) })
      StudioRotaryKnob(settings.attackMs, 1f..100f, 12f, "ATTACK", "${settings.attackMs.roundToInt()}ms", StudioCyan, onValueChange = { onChange(settings.copy(attackMs = it)) })
      StudioRotaryKnob(settings.releaseMs, 20f..600f, 140f, "RELEASE", "${settings.releaseMs.roundToInt()}ms", MeterGreen, onValueChange = { onChange(settings.copy(releaseMs = it)) })
      StudioRotaryKnob(settings.makeupGainDb, 0f..18f, 2f, "MAKEUP", "+${settings.makeupGainDb.roundToInt()}dB", RecordCrimson, onValueChange = { onChange(settings.copy(makeupGainDb = it)) })
    }
  }
}

@Composable
fun ReverbPluginWindow(
  settings: ReverbSettings,
  onChange: (ReverbSettings) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(
      modifier = Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(8.dp)).background(ControlWell).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(8.dp),
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(58.dp)) {
        val preX = ((settings.preDelayMs / 100f) * size.width * 0.25f)
        val path = Path().apply {
          moveTo(preX, size.height)
          lineTo(preX + 8.dp.toPx(), size.height * (1f - settings.wetDry * 0.85f))
          for (i in 1..20) {
            val f = i / 20f
            val x = preX + 8.dp.toPx() + f * (size.width - preX - 8.dp.toPx())
            val env = (1f - f).pow(1.2f + (1f - settings.roomSize) * 2.5f)
            lineTo(x, size.height * (1f - env * settings.wetDry * 0.85f))
          }
          lineTo(size.width, size.height)
        }
        drawPath(path, color = LoopViolet, style = Stroke(2.dp.toPx()))
      }
      Text("ALGORITHMIC STEREO HALL", color = LoopViolet, fontFamily = StudioMonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }

    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioRotaryKnob(settings.roomSize, 0.1f..0.98f, 0.55f, "ROOM", "${(settings.roomSize * 100f).roundToInt()}%", LoopViolet, onValueChange = { onChange(settings.copy(roomSize = it)) })
      StudioRotaryKnob(settings.damping, 0f..0.95f, 0.42f, "DAMPING", "${(settings.damping * 100f).roundToInt()}%", StudioCyan, onValueChange = { onChange(settings.copy(damping = it)) })
      StudioRotaryKnob(settings.preDelayMs, 0f..100f, 18f, "PRE-DLY", "${settings.preDelayMs.roundToInt()}ms", StudioAmber, onValueChange = { onChange(settings.copy(preDelayMs = it)) })
      StudioRotaryKnob(settings.stereoWidth, 0f..1.5f, 1.0f, "WIDTH", "${(settings.stereoWidth * 100f).roundToInt()}%", MeterGreen, onValueChange = { onChange(settings.copy(stereoWidth = it)) })
      StudioRotaryKnob(settings.wetDry, 0f..1f, 0.24f, "WET/DRY", "${(settings.wetDry * 100f).roundToInt()}%", CubaseBlue, onValueChange = { onChange(settings.copy(wetDry = it)) })
    }
  }
}

@Composable
fun NoiseGatePluginWindow(
  settings: NoiseGateSettings,
  meter: TrackMeterState,
  onChange: (NoiseGateSettings) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ControlWell).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      Text("GATE STATUS", color = TextSecondary, fontFamily = StudioMonoFontFamily, fontSize = 11.sp)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (meter.gateOpen) MeterGreen else RecordCrimson))
        Text(if (meter.gateOpen) "OPEN" else "ATTENUATED", color = if (meter.gateOpen) MeterGreen else RecordCrimson, fontFamily = StudioMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }

    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioParameterSlider("Threshold", "${settings.thresholdDb.roundToInt()} dB", settings.thresholdDb, -75f..0f, MeterGreen, { onChange(settings.copy(thresholdDb = it)) })
      StudioParameterSlider("Attack", "${String.format(Locale.US, "%.1f", settings.attackMs)} ms", settings.attackMs, 0.2f..50f, StudioCyan, { onChange(settings.copy(attackMs = it)) })
      StudioParameterSlider("Hold", "${settings.holdMs.roundToInt()} ms", settings.holdMs, 0f..400f, CubaseBlue, { onChange(settings.copy(holdMs = it)) })
      StudioParameterSlider("Release", "${settings.releaseMs.roundToInt()} ms", settings.releaseMs, 10f..1000f, StudioAmber, { onChange(settings.copy(releaseMs = it)) })
      StudioParameterSlider("Range Attenuation", "${settings.rangeDb.roundToInt()} dB", settings.rangeDb, -80f..0f, RecordCrimson, { onChange(settings.copy(rangeDb = it)) })
    }
  }
}

@Composable
fun LimiterPluginWindow(
  settings: LimiterSettings,
  meter: TrackMeterState,
  onChange: (LimiterSettings) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ControlWell).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      Text("PEAK LIMITER GR", color = TextSecondary, fontFamily = StudioMonoFontFamily, fontSize = 11.sp)
      Text("-${String.format(Locale.US, "%.1f", meter.gainReductionDb)} dB", color = RecordCrimson, fontFamily = StudioMonoFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }

    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioParameterSlider("Output Ceiling", String.format(Locale.US, "%.1f dB", settings.ceilingDb), settings.ceilingDb, -12f..0f, RecordCrimson, { onChange(settings.copy(ceilingDb = it)) })
      StudioParameterSlider("Input Drive", String.format(Locale.US, "+%.1f dB", settings.driveDb), settings.driveDb, 0f..18f, StudioAmber, { onChange(settings.copy(driveDb = it)) })
      StudioParameterSlider("Release", "${settings.releaseMs.roundToInt()} ms", settings.releaseMs, 5f..400f, StudioCyan, { onChange(settings.copy(releaseMs = it)) })
    }
  }
}

@Composable
fun ChorusPluginWindow(
  settings: ChorusSettings,
  onChange: (ChorusSettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
  ) {
    StudioParameterSlider("LFO Rate", String.format(Locale.US, "%.2f Hz", settings.rateHz), settings.rateHz, 0.1f..6f, StudioCyan, { onChange(settings.copy(rateHz = it)) })
    StudioParameterSlider("Modulation Depth", String.format(Locale.US, "%.1f ms", settings.depthMs), settings.depthMs, 0.3f..12f, CubaseBlue, { onChange(settings.copy(depthMs = it)) })
    StudioParameterSlider("Center Delay", String.format(Locale.US, "%.1f ms", settings.delayMs), settings.delayMs, 2f..30f, LoopViolet, { onChange(settings.copy(delayMs = it)) })
    StudioParameterSlider("Feedback", "${(settings.feedback * 100f).roundToInt()}%", settings.feedback, 0f..0.7f, StudioAmber, { onChange(settings.copy(feedback = it)) })
    StudioParameterSlider("Wet / Dry", "${(settings.wetDry * 100f).roundToInt()}%", settings.wetDry, 0f..1f, MeterGreen, { onChange(settings.copy(wetDry = it)) })
  }
}

@Composable
fun FlangerPluginWindow(
  settings: FlangerSettings,
  onChange: (FlangerSettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
  ) {
    StudioParameterSlider("Sweep Rate", String.format(Locale.US, "%.2f Hz", settings.rateHz), settings.rateHz, 0.05f..4f, StudioCyan, { onChange(settings.copy(rateHz = it)) })
    StudioParameterSlider("Sweep Depth", "${(settings.depth * 100f).roundToInt()}%", settings.depth, 0f..1f, CubaseBlue, { onChange(settings.copy(depth = it)) })
    StudioParameterSlider("Manual Delay", String.format(Locale.US, "%.1f ms", settings.manualDelayMs), settings.manualDelayMs, 0.3f..8f, LoopViolet, { onChange(settings.copy(manualDelayMs = it)) })
    StudioParameterSlider("Resonance Feedback", "${(settings.feedback * 100f).roundToInt()}%", settings.feedback, -0.85f..0.85f, StudioAmber, { onChange(settings.copy(feedback = it)) })
    StudioParameterSlider("Wet / Dry", "${(settings.wetDry * 100f).roundToInt()}%", settings.wetDry, 0f..1f, MeterGreen, { onChange(settings.copy(wetDry = it)) })
  }
}

@Composable
fun PhaserPluginWindow(
  settings: PhaserSettings,
  onChange: (PhaserSettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
  ) {
    StudioParameterSlider("LFO Rate", String.format(Locale.US, "%.2f Hz", settings.rateHz), settings.rateHz, 0.05f..5f, LoopViolet, { onChange(settings.copy(rateHz = it)) })
    StudioParameterSlider("Sweep Depth", "${(settings.depth * 100f).roundToInt()}%", settings.depth, 0f..1f, StudioCyan, { onChange(settings.copy(depth = it)) })
    StudioParameterSlider("Center Frequency", "${settings.centerFreqHz.roundToInt()} Hz", settings.centerFreqHz, 150f..4000f, CubaseBlue, { onChange(settings.copy(centerFreqHz = it)) })
    StudioParameterSlider("Feedback", "${(settings.feedback * 100f).roundToInt()}%", settings.feedback, 0f..0.85f, StudioAmber, { onChange(settings.copy(feedback = it)) })
    StudioParameterSlider("Wet / Dry", "${(settings.wetDry * 100f).roundToInt()}%", settings.wetDry, 0f..1f, MeterGreen, { onChange(settings.copy(wetDry = it)) })
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DistortionPluginWindow(
  settings: DistortionSettings,
  onChange: (DistortionSettings) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      DistortionType.entries.forEach { t ->
        StudioTogglePill(
          label = t.label,
          active = settings.type == t,
          activeColor = StudioAmber,
          onClick = { onChange(settings.copy(type = t)) },
        )
      }
    }
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(10.dp),
    ) {
      StudioParameterSlider("Saturation Drive", "${(settings.drive * 100f).roundToInt()}%", settings.drive, 0f..1f, RecordCrimson, { onChange(settings.copy(drive = it)) })
      StudioParameterSlider("Tone Filter", "${settings.toneHz.roundToInt()} Hz", settings.toneHz, 600f..14000f, StudioAmber, { onChange(settings.copy(toneHz = it)) })
      StudioParameterSlider("Output Trim", String.format(Locale.US, "%+.1f dB", settings.outputGainDb), settings.outputGainDb, -18f..12f, StudioCyan, { onChange(settings.copy(outputGainDb = it)) })
      StudioParameterSlider("Wet / Dry", "${(settings.wetDry * 100f).roundToInt()}%", settings.wetDry, 0f..1f, MeterGreen, { onChange(settings.copy(wetDry = it)) })
    }
  }
}

@Composable
fun HighPassFilterPluginWindow(
  settings: HighPassFilterSettings,
  onChange: (HighPassFilterSettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(12.dp),
  ) {
    Text("12 dB/OCT BUTTERWORTH / RESONANT HIGH-PASS FILTER", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    StudioParameterSlider("Cutoff Frequency", "${settings.cutoffHz.roundToInt()} Hz", settings.cutoffHz, 20f..2500f, StudioCyan, { onChange(settings.copy(cutoffHz = it)) })
    StudioParameterSlider("Resonance Q", String.format(Locale.US, "%.2f", settings.resonanceQ), settings.resonanceQ, 0.5f..5.0f, StudioAmber, { onChange(settings.copy(resonanceQ = it)) })
  }
}

@Composable
fun LowPassFilterPluginWindow(
  settings: LowPassFilterSettings,
  onChange: (LowPassFilterSettings) -> Unit,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(ConsoleSurface).border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)).padding(12.dp),
  ) {
    Text("12 dB/OCT RESONANT LOW-PASS FILTER", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    StudioParameterSlider("Cutoff Frequency", "${settings.cutoffHz.roundToInt()} Hz", settings.cutoffHz, 120f..18000f, StudioAmber, { onChange(settings.copy(cutoffHz = it)) })
    StudioParameterSlider("Resonance Q", String.format(Locale.US, "%.2f", settings.resonanceQ), settings.resonanceQ, 0.5f..5.0f, StudioCyan, { onChange(settings.copy(resonanceQ = it)) })
  }
}
