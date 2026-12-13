package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.dsp.CompressorProcessor
import com.example.ui.theme.ConsoleElevated
import com.example.ui.theme.ControlWell
import com.example.ui.theme.CubaseBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MeterGreen
import com.example.ui.theme.RecordCrimson
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object TimecodeFormatter {
  fun formatClock(sample: Long, sampleRate: Int): String {
    val sr = sampleRate.coerceAtLeast(1)
    val totalMs = ((sample.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(0L)
    val ms = (totalMs % 1000L).toInt()
    val totalSec = totalMs / 1000L
    val sec = (totalSec % 60L).toInt()
    val min = ((totalSec / 60L) % 60L).toInt()
    val hrs = (totalSec / 3600L).toInt()
    return String.format(Locale.US, "%02d:%02d:%02d.%03d", hrs, min, sec, ms)
  }

  fun formatMusical(sample: Long, sampleRate: Int, bpm: Float, timeSigNum: Int): String {
    val sr = sampleRate.coerceAtLeast(1)
    val beatsPerSec = bpm.coerceIn(40f, 240f) / 60.0
    val totalBeats = (sample.toDouble() / sr) * beatsPerSec
    val sig = timeSigNum.coerceAtLeast(1)
    val bar = (totalBeats / sig).toInt() + 1
    val beat = (totalBeats.toInt() % sig) + 1
    val tick = ((totalBeats - kotlin.math.floor(totalBeats)) * 100).toInt().coerceIn(0, 99)
    return String.format(Locale.US, "%03d.%d.%02d", bar, beat, tick)
  }

  fun formatGainDb(linearGain: Float): String {
    if (linearGain <= 0.0015f) return "-∞ dB"
    val db = CompressorProcessor.linearToDb(linearGain)
    return String.format(Locale.US, "%+.1f dB", db)
  }

  fun formatPan(pan: Float): String {
    val v = (pan * 64f).roundToInt()
    return when {
      v == 0 -> "C"
      v < 0 -> "L${-v}"
      else -> "R$v"
    }
  }
}

@Composable
fun StudioTogglePill(
  label: String,
  active: Boolean,
  activeColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  val bg = if (active) activeColor.copy(alpha = 0.24f) else ControlWell
  val border = if (active) activeColor else HairlineBorder
  val textColor = if (active) activeColor else TextSecondary

  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .clip(RoundedCornerShape(5.dp))
        .background(bg)
        .border(1.dp, border, RoundedCornerShape(5.dp))
        .clickable(onClick = onClick)
        .minimumInteractiveComponentSize()
        .padding(horizontal = 8.dp, vertical = 4.dp),
  ) {
    Text(
      text = label,
      color = textColor,
      fontFamily = StudioMonoFontFamily,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
    )
  }
}

@Composable
fun StudioRotaryKnob(
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  defaultValue: Float,
  label: String,
  valueLabel: String,
  accentColor: Color = CubaseBlue,
  size: Dp = 54.dp,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val minVal = valueRange.start
  val maxVal = valueRange.endInclusive
  val normalized = ((value - minVal) / (maxVal - minVal).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
  var dragAccum by remember(value) { mutableFloatStateOf(normalized) }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .size(size.coerceAtLeast(48.dp))
          .pointerInput(minVal, maxVal, defaultValue) {
            detectTapGestures(onDoubleTap = { onValueChange(defaultValue) })
          }
          .pointerInput(minVal, maxVal) {
            detectDragGestures(
              onDragStart = { dragAccum = normalized },
              onDrag = { change, dragAmount ->
                change.consume()
                val delta = (-dragAmount.y + dragAmount.x * 0.5f) / 180f
                dragAccum = (dragAccum + delta).coerceIn(0f, 1f)
                onValueChange(minVal + dragAccum * (maxVal - minVal))
              },
            )
          },
    ) {
      Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
        val strokeWidth = 3.5.dp.toPx()
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

        // Track background arc (135 deg to 405 deg = 270 deg sweep)
        drawArc(
          color = ControlWell,
          startAngle = 135f,
          sweepAngle = 270f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        // Active value arc
        drawArc(
          color = accentColor,
          startAngle = 135f,
          sweepAngle = 270f * normalized,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        // Knob cap circle
        val r = this.size.minDimension * 0.34f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(
          brush = Brush.verticalGradient(listOf(ConsoleElevated, ControlWell)),
          radius = r,
          center = center,
        )
        drawCircle(
          color = HairlineBorder,
          radius = r,
          center = center,
          style = Stroke(width = 1.dp.toPx()),
        )

        // Pointer tick
        val angleDeg = 135f + 270f * normalized
        val rad = angleDeg * (PI / 180.0)
        val pStart = Offset(center.x + (r * 0.25f) * cos(rad).toFloat(), center.y + (r * 0.25f) * sin(rad).toFloat())
        val pEnd = Offset(center.x + (r * 0.85f) * cos(rad).toFloat(), center.y + (r * 0.85f) * sin(rad).toFloat())
        drawLine(color = accentColor, start = pStart, end = pEnd, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
      }
    }
    Text(
      text = valueLabel,
      color = TextPrimary,
      fontFamily = StudioMonoFontFamily,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
    )
    Text(
      text = label,
      color = TextMuted,
      fontSize = 10.sp,
      maxLines = 1,
    )
  }
}

@Composable
fun StereoLedMeter(
  peakLeft: Float,
  peakRight: Float,
  rmsLeft: Float = 0f,
  rmsRight: Float = 0f,
  modifier: Modifier = Modifier,
) {
  Canvas(
    modifier =
      modifier
        .clip(RoundedCornerShape(3.dp))
        .background(ControlWell)
        .border(1.dp, HairlineBorder, RoundedCornerShape(3.dp))
        .padding(2.dp)
  ) {
    val gap = 2.dp.toPx()
    val chWidth = (size.width - gap) / 2f
    drawChannelBar(0f, chWidth, peakLeft, rmsLeft)
    drawChannelBar(chWidth + gap, chWidth, peakRight, rmsRight)
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChannelBar(
  x: Float,
  width: Float,
  peak: Float,
  rms: Float,
) {
  val segments = 18
  val segGap = 1.5.dp.toPx()
  val segH = ((size.height - segGap * (segments - 1)) / segments).coerceAtLeast(1f)
  val peakNorm = linearToMeterNorm(peak)
  val rmsNorm = linearToMeterNorm(rms)

  for (s in 0 until segments) {
    val frac = (s + 1).toFloat() / segments
    val y = size.height - (s + 1) * segH - s * segGap
    val baseColor =
      when {
        s >= segments - 2 -> RecordCrimson
        s >= segments - 6 -> StudioAmber
        else -> MeterGreen
      }
    val activeColor =
      when {
        frac <= rmsNorm -> baseColor
        frac <= peakNorm -> baseColor.copy(alpha = 0.72f)
        else -> baseColor.copy(alpha = 0.14f)
      }
    drawRoundRect(
      color = activeColor,
      topLeft = Offset(x, y),
      size = Size(width, segH),
      cornerRadius = CornerRadius(1.dp.toPx()),
    )
  }
}

fun linearToMeterNorm(linear: Float): Float {
  if (linear <= 0.002f) return 0f
  val db = CompressorProcessor.linearToDb(linear).coerceIn(-48f, 3f)
  return ((db + 48f) / 51f).coerceIn(0f, 1f)
}

@Composable
fun VerticalChannelFader(
  gain: Float,
  onGainChange: (Float) -> Unit,
  accentColor: Color = CubaseBlue,
  modifier: Modifier = Modifier,
) {
  // Gain mapped logarithmically-ish: 0f -> 0, 0.75 -> 1.0 (0dB), 1.0 -> 2.0 (+6dB)
  val norm = gainToFaderPos(gain)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier,
  ) {
    // dB Scale Ticks
    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.End,
      modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp),
    ) {
      listOf("+6", "0", "-6", "-12", "-24", "-∞").forEach { tick ->
        Text(
          text = tick,
          color = if (tick == "0") TextPrimary else TextMuted,
          fontFamily = StudioMonoFontFamily,
          fontSize = 8.sp,
          textAlign = TextAlign.End,
        )
      }
    }

    Box(
      modifier =
        Modifier
          .width(44.dp)
          .fillMaxHeight()
          .pointerInput(Unit) {
            detectTapGestures(onDoubleTap = { onGainChange(1.0f) })
          }
          .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              val usableHeight = (size.height - 28.dp.toPx()).coerceAtLeast(1f)
              val currentPos = gainToFaderPos(gain)
              val nextPos = (currentPos - dragAmount.y / usableHeight).coerceIn(0f, 1f)
              onGainChange(faderPosToGain(nextPos))
            }
          }
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val trackX = size.width / 2f
        val topPad = 14.dp.toPx()
        val bottomPad = 14.dp.toPx()
        val travel = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        // Recessed fader slot
        drawRoundRect(
          color = ControlWell,
          topLeft = Offset(trackX - 3.dp.toPx(), topPad),
          size = Size(6.dp.toPx(), travel),
          cornerRadius = CornerRadius(3.dp.toPx()),
        )

        // Unity 0 dB marker line
        val unityY = topPad + travel * (1f - 0.75f)
        drawLine(
          color = accentColor.copy(alpha = 0.6f),
          start = Offset(4.dp.toPx(), unityY),
          end = Offset(size.width - 4.dp.toPx(), unityY),
          strokeWidth = 1.dp.toPx(),
        )

        // Active fill from bottom
        val thumbY = topPad + travel * (1f - norm)
        drawRoundRect(
          color = accentColor.copy(alpha = 0.4f),
          topLeft = Offset(trackX - 2.dp.toPx(), thumbY),
          size = Size(4.dp.toPx(), (topPad + travel) - thumbY),
          cornerRadius = CornerRadius(2.dp.toPx()),
        )

        // Milled studio fader cap
        val capW = 32.dp.toPx()
        val capH = 22.dp.toPx()
        val capLeft = (size.width - capW) / 2f
        val capTop = thumbY - capH / 2f
        drawRoundRect(
          brush = Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF1E293B), Color(0xFF334155))),
          topLeft = Offset(capLeft, capTop),
          size = Size(capW, capH),
          cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
          color = HairlineBorder,
          topLeft = Offset(capLeft, capTop),
          size = Size(capW, capH),
          cornerRadius = CornerRadius(4.dp.toPx()),
          style = Stroke(1.dp.toPx()),
        )
        // Center indicator line on cap
        drawLine(
          color = TextPrimary,
          start = Offset(capLeft + 4.dp.toPx(), thumbY),
          end = Offset(capLeft + capW - 4.dp.toPx(), thumbY),
          strokeWidth = 1.6.dp.toPx(),
        )
      }
    }
  }
}

fun gainToFaderPos(gain: Float): Float {
  val g = gain.coerceIn(0f, 2.0f)
  return if (g <= 1.0f) {
    (g * 0.75f)
  } else {
    0.75f + ((g - 1.0f) * 0.25f)
  }.coerceIn(0f, 1f)
}

fun faderPosToGain(pos: Float): Float {
  val p = pos.coerceIn(0f, 1f)
  return if (p <= 0.75f) {
    p / 0.75f
  } else {
    1.0f + ((p - 0.75f) / 0.25f)
  }.coerceIn(0f, 2.0f)
}

@Composable
fun StudioParameterSlider(
  label: String,
  valueText: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  accentColor: Color = CubaseBlue,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(label, color = TextSecondary, fontSize = 11.sp)
      Text(
        text = valueText,
        color = accentColor,
        fontFamily = StudioMonoFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
      )
    }
    Slider(
      value = value.coerceIn(valueRange.start, valueRange.endInclusive),
      onValueChange = onValueChange,
      valueRange = valueRange,
      colors =
        SliderDefaults.colors(
          thumbColor = accentColor,
          activeTrackColor = accentColor,
          inactiveTrackColor = ControlWell,
        ),
      modifier =
        Modifier
          .height(30.dp)
          .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    )
  }
}

