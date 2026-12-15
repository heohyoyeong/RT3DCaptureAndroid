package com.rt3d.capture.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rt3d.capture.ui.theme.AccentCyan
import com.rt3d.capture.ui.theme.AccentTeal
import com.rt3d.capture.ui.theme.AxisXColor
import com.rt3d.capture.ui.theme.AxisYColor
import com.rt3d.capture.ui.theme.AxisZColor
import com.rt3d.capture.ui.theme.GlassBorder
import com.rt3d.capture.ui.theme.GlassDark
import com.rt3d.capture.ui.theme.RecordRed
import com.rt3d.capture.ui.theme.TextPrimary
import com.rt3d.capture.ui.theme.TextSecondary
import com.rt3d.capture.ui.theme.WarningAmber
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

@Composable
fun ProGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    borderColor: Color = GlassBorder,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(GlassDark)
            .border(1.dp, borderColor, RoundedCornerShape(cornerRadius))
    ) {
        content()
    }
}

@Composable
fun CameraReticleAndHorizonOverlay(
    showGrid: Boolean,
    accel: FloatArray?,
    modifier: Modifier = Modifier
) {
    // Portrait phone roll angle relative to vertical gravity (+Y is up, +X is right)
    val rollDeg = if (accel != null && accel.size >= 3) {
        val ax = accel[0].toDouble()
        val ay = accel[1].toDouble()
        Math.toDegrees(atan2(ax, ay)).toFloat().coerceIn(-45f, 45f)
    } else {
        0f
    }
    val isLevel = abs(rollDeg) <= 2.0f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.14f)
            val stroke = 1.dp.toPx()
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
            drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
            drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
        }

        // Subtle center reticle brackets
        val bracketHalf = 28.dp.toPx()
        val bracketLen = 8.dp.toPx()
        val reticleColor = Color.White.copy(alpha = 0.35f)
        val reticleStroke = 1.2.dp.toPx()

        // Top-left
        drawLine(reticleColor, Offset(cx - bracketHalf, cy - bracketHalf), Offset(cx - bracketHalf + bracketLen, cy - bracketHalf), reticleStroke)
        drawLine(reticleColor, Offset(cx - bracketHalf, cy - bracketHalf), Offset(cx - bracketHalf, cy - bracketHalf + bracketLen), reticleStroke)
        // Top-right
        drawLine(reticleColor, Offset(cx + bracketHalf, cy - bracketHalf), Offset(cx + bracketHalf - bracketLen, cy - bracketHalf), reticleStroke)
        drawLine(reticleColor, Offset(cx + bracketHalf, cy - bracketHalf), Offset(cx + bracketHalf, cy - bracketHalf + bracketLen), reticleStroke)
        // Bottom-left
        drawLine(reticleColor, Offset(cx - bracketHalf, cy + bracketHalf), Offset(cx - bracketHalf + bracketLen, cy + bracketHalf), reticleStroke)
        drawLine(reticleColor, Offset(cx - bracketHalf, cy + bracketHalf), Offset(cx - bracketHalf, cy + bracketHalf - bracketLen), reticleStroke)
        // Bottom-right
        drawLine(reticleColor, Offset(cx + bracketHalf, cy + bracketHalf), Offset(cx + bracketHalf - bracketLen, cy + bracketHalf), reticleStroke)
        drawLine(reticleColor, Offset(cx + bracketHalf, cy + bracketHalf), Offset(cx + bracketHalf, cy + bracketHalf - bracketLen), reticleStroke)

        // Artificial horizon level bar driven by live IMU
        if (accel != null) {
            val horizonColor = if (isLevel) AccentTeal else Color.White.copy(alpha = 0.72f)
            val gap = 14.dp.toPx()
            val wing = 44.dp.toPx()
            val hStroke = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx()

            // Fixed reference ticks left & right
            drawLine(Color.White.copy(alpha = 0.25f), Offset(cx - wing - 12.dp.toPx(), cy), Offset(cx - wing - 4.dp.toPx(), cy), 1.2.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.25f), Offset(cx + wing + 4.dp.toPx(), cy), Offset(cx + wing + 12.dp.toPx(), cy), 1.2.dp.toPx())

            rotate(degrees = -rollDeg, pivot = Offset(cx, cy)) {
                drawLine(horizonColor, Offset(cx - wing, cy), Offset(cx - gap, cy), hStroke, cap = StrokeCap.Round)
                drawLine(horizonColor, Offset(cx + gap, cy), Offset(cx + wing, cy), hStroke, cap = StrokeCap.Round)
                drawCircle(horizonColor, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
            }
        }
    }
}

@Composable
fun ImuMotionSparkline(
    gyroHistory: List<Float>,
    modifier: Modifier = Modifier
) {
    val latest = gyroHistory.lastOrNull() ?: 0f
    val (motionLabel, motionColor) = when {
        latest < 0.25f -> "STEADY" to AccentTeal
        latest < 1.0f -> "SMOOTH" to AccentCyan
        else -> "FAST" to WarningAmber
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "IMU MOTION (GYRO)",
                color = TextSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(motionColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = String.format(Locale.US, "%s %.2f r/s", motionLabel, latest),
                    color = motionColor,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            val w = size.width
            val h = size.height
            // Baseline
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(0f, h - 1f),
                end = Offset(w, h - 1f),
                strokeWidth = 1f
            )
            if (gyroHistory.size < 2) return@Canvas
            val maxVal = 2.5f
            val stepX = w / (gyroHistory.size - 1).coerceAtLeast(1)

            val linePath = Path()
            val fillPath = Path()
            gyroHistory.forEachIndexed { idx, v ->
                val x = idx * stepX
                val norm = (v / maxVal).coerceIn(0f, 1f)
                val y = h - (norm * (h - 4f)) - 2f
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(motionColor.copy(alpha = 0.32f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = motionColor,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun SensorTripletMiniCard(
    title: String,
    unit: String,
    values: FloatArray?,
    decimals: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = unit,
                color = TextSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        AxisValueRow("X", values?.getOrNull(0), decimals, AxisXColor)
        AxisValueRow("Y", values?.getOrNull(1), decimals, AxisYColor)
        AxisValueRow("Z", values?.getOrNull(2), decimals, AxisZColor)
    }
}

@Composable
private fun AxisValueRow(
    axis: String,
    value: Float?,
    decimals: Int,
    axisColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = axis,
            color = axisColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = value?.let { String.format(Locale.US, "%+.${decimals}f", it) } ?: " ---",
            color = TextPrimary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun GnssSignalBars(
    hasFix: Boolean,
    avgCn0DbHz: Float,
    modifier: Modifier = Modifier
) {
    val activeBars = when {
        !hasFix -> 0
        avgCn0DbHz >= 33f -> 4
        avgCn0DbHz >= 27f -> 3
        avgCn0DbHz >= 20f -> 2
        else -> 1
    }
    val barColor = when {
        activeBars >= 3 -> AccentTeal
        activeBars == 2 -> WarningAmber
        activeBars == 1 -> RecordRed
        else -> TextSecondary
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(5.dp, 8.dp, 11.dp, 14.dp).forEachIndexed { index, height ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(height)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (index < activeBars) barColor else Color.White.copy(alpha = 0.2f))
            )
        }
    }
}

@Composable
fun ProShutterButton(
    isRecording: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 28.dp else 56.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shutterSize"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 8.dp else 28.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shutterCorner"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isRecording) RecordRed else Color.White,
        animationSpec = tween(durationMillis = 220),
        label = "ringColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "recPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Box(
        modifier = modifier.size(86.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isRecording) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(RecordRed.copy(alpha = pulseAlpha))
            )
        }
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f))
                .border(3.5.dp, ringColor, CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCorner))
                    .background(if (enabled) RecordRed else Color.Gray)
            )
        }
    }
}

fun vectorNorm(v: FloatArray?): Float {
    if (v == null || v.size < 3) return 0f
    return sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
}
