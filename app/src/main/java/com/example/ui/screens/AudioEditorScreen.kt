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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.engine.ClipAudioBuffer
import com.example.audio.model.AudioClip
import com.example.audio.model.AudioTrack
import com.example.ui.components.TimecodeFormatter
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
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioEditorScreen(
  selectedPair: Pair<AudioTrack, AudioClip>?,
  clipBuffer: ClipAudioBuffer?,
  playheadSample: Long,
  hasClipboard: Boolean,
  onSplitAtPlayhead: () -> Unit,
  onCutClip: () -> Unit,
  onCopyClip: () -> Unit,
  onPasteClip: () -> Unit,
  onDeleteClip: (String, String) -> Unit,
  onTrimClip: (String, String, Long, Long) -> Unit,
  onUpdateClipProps: (String, String, Long?, Float?, Long?, Long?) -> Unit,
  onNormalizeClip: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (selectedPair == null) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier.fillMaxSize().background(ObsidianVoid).padding(24.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = TextMuted, modifier = Modifier.size(44.dp))
        Text("AUDIO EDITOR — NO REGION SELECTED", color = TextPrimary, fontFamily = StudioMonoFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("Record microphone audio, import a file, or generate a synth clip in the Arrangement window, then tap a region to edit it here.", color = TextSecondary, fontSize = 12.sp)
      }
    }
    return
  }

  val (track, clip) = selectedPair
  val trackColor = Color(track.colorHex)
  val maxSourceSamples = clipBuffer?.left?.size?.toLong() ?: (clip.sourceOffsetSample + clip.lengthSamples)
  val sr = clip.sampleRate.coerceAtLeast(1)

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier =
      modifier
        .fillMaxSize()
        .background(ObsidianVoid)
        .verticalScroll(rememberScrollState())
        .padding(12.dp),
  ) {
    // Region Header & Editing Action Toolbar
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(RackSurface)
          .border(1.dp, trackColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
          .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Column {
        Text("${track.name}  ›  ${clip.name}", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
          text = "Start: ${TimecodeFormatter.formatClock(clip.startSample, sr)} · Duration: ${String.format(Locale.US, "%.2f", clip.lengthSamples.toFloat() / sr)} s",
          color = StudioCyan,
          fontFamily = StudioMonoFontFamily,
          fontSize = 10.sp,
        )
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = onSplitAtPlayhead, modifier = Modifier.testTag("editor_split_button")) {
          Icon(Icons.Default.Splitscreen, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Split", color = TextPrimary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onCutClip, modifier = Modifier.testTag("editor_cut_button")) {
          Icon(Icons.Default.ContentCut, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Cut", color = TextPrimary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onCopyClip, modifier = Modifier.testTag("editor_copy_button")) {
          Icon(Icons.Default.ContentCopy, contentDescription = null, tint = CubaseBlue, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Copy", color = TextPrimary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onPasteClip, enabled = hasClipboard, modifier = Modifier.testTag("editor_paste_button")) {
          Icon(Icons.Default.ContentPaste, contentDescription = null, tint = MeterGreen, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Paste", color = if (hasClipboard) TextPrimary else TextMuted, fontSize = 11.sp)
        }
        Button(
          onClick = { onNormalizeClip(track.id, clip.id) },
          colors = ButtonDefaults.buttonColors(containerColor = CubaseBlue),
          modifier = Modifier.testTag("editor_normalize_button"),
        ) {
          Text("Normalize", fontSize = 11.sp)
        }
        OutlinedButton(onClick = { onDeleteClip(track.id, clip.id) }) {
          Icon(Icons.Default.Delete, contentDescription = "Delete region", tint = RecordCrimson, modifier = Modifier.size(15.dp))
        }
      }
    }

    // High-Resolution Waveform + Fade Envelope Display
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(170.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(ControlWell)
          .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
          .padding(10.dp),
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val midY = size.height / 2f
        drawLine(HairlineBorder, Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())

        val peaks = clip.waveformPeaks
        if (peaks.isNotEmpty()) {
          val stepX = size.width / peaks.size.toFloat()
          for (i in peaks.indices) {
            val x = i * stepX + stepX * 0.5f
            val amp = (peaks[i].coerceIn(0.02f, 1f)) * (size.height * 0.45f)
            drawLine(
              color = trackColor,
              start = Offset(x, midY - amp),
              end = Offset(x, midY + amp),
              strokeWidth = (stepX * 0.75f).coerceAtLeast(1.5f),
            )
          }
        }

        // Fade-In and Fade-Out Envelope Overlay
        val clipLen = clip.lengthSamples.coerceAtLeast(1L).toFloat()
        val fadeInX = ((clip.fadeInSamples / clipLen) * size.width).coerceIn(0f, size.width * 0.5f)
        val fadeOutX = size.width - ((clip.fadeOutSamples / clipLen) * size.width).coerceIn(0f, size.width * 0.5f)
        val envPath = Path().apply {
          moveTo(0f, size.height)
          lineTo(fadeInX, 4.dp.toPx())
          lineTo(fadeOutX, 4.dp.toPx())
          lineTo(size.width, size.height)
        }
        drawPath(envPath, color = StudioAmber, style = Stroke(1.8.dp.toPx()))

        // Playhead indicator if within region
        if (playheadSample in clip.startSample..(clip.startSample + clip.lengthSamples)) {
          val px = ((playheadSample - clip.startSample) / clipLen) * size.width
          drawLine(StudioCyan, Offset(px, 0f), Offset(px, size.height), 2.dp.toPx())
        }
      }
    }

    // Region Parameters: Trim Start, Trim Length, Clip Gain, Fade In, Fade Out
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
      ) {
        Text("REGION TRIM & POSITION", color = StudioCyan, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        EditorSliderRow(
          label = "Timeline Start",
          valueText = String.format(Locale.US, "%.2f s", clip.startSample.toFloat() / sr),
          value = (clip.startSample.toFloat() / sr).coerceIn(0f, 30f),
          range = 0f..30f,
          accent = StudioCyan,
          onValueChange = { sec ->
            onUpdateClipProps(track.id, clip.id, (sec * sr).roundToLong(), null, null, null)
          },
        )
        EditorSliderRow(
          label = "Trim Source Start",
          valueText = "${(clip.sourceOffsetSample * 1000L) / sr} ms",
          value = clip.sourceOffsetSample.toFloat(),
          range = 0f..(maxSourceSamples - 512L).coerceAtLeast(1L).toFloat(),
          accent = CubaseBlue,
          onValueChange = { off ->
            val nextOff = off.roundToLong()
            val maxLen = (maxSourceSamples - nextOff).coerceAtLeast(256L)
            onTrimClip(track.id, clip.id, nextOff, minOf(clip.lengthSamples, maxLen))
          },
        )
        EditorSliderRow(
          label = "Region Length",
          valueText = String.format(Locale.US, "%.2f s", clip.lengthSamples.toFloat() / sr),
          value = clip.lengthSamples.toFloat(),
          range = 256f..(maxSourceSamples - clip.sourceOffsetSample).coerceAtLeast(512L).toFloat(),
          accent = MeterGreen,
          onValueChange = { len ->
            onTrimClip(track.id, clip.id, clip.sourceOffsetSample, len.roundToLong())
          },
        )
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            .padding(12.dp),
      ) {
        Text("GAIN & FADE ENVELOPES", color = StudioAmber, fontFamily = StudioMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        EditorSliderRow(
          label = "Clip Gain",
          valueText = String.format(Locale.US, "%.2fx", clip.gainMultiplier),
          value = clip.gainMultiplier,
          range = 0.1f..2.5f,
          accent = StudioAmber,
          onValueChange = { g -> onUpdateClipProps(track.id, clip.id, null, g, null, null) },
        )
        val maxFade = (clip.lengthSamples / 2).coerceAtLeast(100L).toFloat()
        EditorSliderRow(
          label = "Fade In",
          valueText = "${(clip.fadeInSamples * 1000L) / sr} ms",
          value = clip.fadeInSamples.toFloat(),
          range = 0f..maxFade,
          accent = StudioCyan,
          onValueChange = { fi -> onUpdateClipProps(track.id, clip.id, null, null, fi.roundToLong(), null) },
        )
        EditorSliderRow(
          label = "Fade Out",
          valueText = "${(clip.fadeOutSamples * 1000L) / sr} ms",
          value = clip.fadeOutSamples.toFloat(),
          range = 0f..maxFade,
          accent = StudioCyan,
          onValueChange = { fo -> onUpdateClipProps(track.id, clip.id, null, null, null, fo.roundToLong()) },
        )
      }
    }
  }
}

@Composable
private fun EditorSliderRow(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  accent: Color,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
      Text(label, color = TextSecondary, fontSize = 11.sp)
      Text(valueText, color = accent, fontFamily = StudioMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ControlWell),
      modifier = Modifier.height(30.dp),
    )
  }
}
