package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgentStatus
import com.example.model.ConnectionStatus
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CobaltCyan
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalTeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun connectionColor(status: ConnectionStatus): Color = when (status) {
    is ConnectionStatus.Connected -> SignalTeal
    is ConnectionStatus.Connecting, is ConnectionStatus.Reconnecting -> AmberPulse
    is ConnectionStatus.Error -> CoralAlert
    is ConnectionStatus.Disconnected -> Color(0xFF64748B)
}

fun agentStatusColor(status: AgentStatus): Color = when (status) {
    AgentStatus.RUNNING -> SignalTeal
    AgentStatus.WAITING_APPROVAL -> AmberPulse
    AgentStatus.COMPLETED -> CobaltCyan
    AgentStatus.ERROR -> CoralAlert
    AgentStatus.IDLE -> Color(0xFF64748B)
}

@Composable
fun LivePulseDot(
    color: Color,
    isPulsing: Boolean,
    size: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_dot")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 2.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_scale"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_alpha"
    )

    Box(
        modifier = modifier.size(size * 2),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 2)) {
            val baseRadius = size.toPx() / 2f
            if (isPulsing) {
                drawCircle(
                    color = color.copy(alpha = ringAlpha),
                    radius = baseRadius * ringScale
                )
            }
            drawCircle(
                color = color,
                radius = baseRadius
            )
        }
    }
}

@Composable
fun ConnectionStatusBadge(
    status: ConnectionStatus,
    modifier: Modifier = Modifier
) {
    val dotColor = connectionColor(status)
    val isPulsing = status is ConnectionStatus.Connected ||
        status is ConnectionStatus.Connecting ||
        status is ConnectionStatus.Reconnecting

    val label = when (status) {
        is ConnectionStatus.Connected -> stringResource(R.string.status_connected)
        is ConnectionStatus.Connecting -> stringResource(R.string.status_connecting)
        is ConnectionStatus.Reconnecting -> "${stringResource(R.string.status_reconnecting)} #${status.attempt}"
        is ConnectionStatus.Disconnected -> stringResource(R.string.status_disconnected)
        is ConnectionStatus.Error -> stringResource(R.string.status_error)
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(dotColor.copy(alpha = 0.14f))
            .border(1.dp, dotColor.copy(alpha = 0.38f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LivePulseDot(color = dotColor, isPulsing = isPulsing, size = 6.dp)
        Text(
            text = label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = dotColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun SegmentedProgressRail(
    progress: Float,
    isActive: Boolean,
    accentColor: Color = SignalTeal,
    secondaryColor: Color = CobaltCyan,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "progress_rail"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "progress_shimmer")
    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = radius
        )

        val fillWidth = (size.width * animatedProgress).coerceAtLeast(if (animatedProgress > 0f) size.height else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(accentColor, secondaryColor),
                    startX = 0f,
                    endX = fillWidth.coerceAtLeast(1f)
                ),
                size = Size(fillWidth, size.height),
                cornerRadius = radius
            )
            if (isActive) {
                val glowCenter = fillWidth * shimmerOffset
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        startX = glowCenter - 40f,
                        endX = glowCenter + 40f
                    ),
                    size = Size(fillWidth, size.height),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
fun MiniProgressRing(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    size: Dp = 30.dp,
    strokeWidth: Dp = 3.dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(380),
        label = "mini_ring"
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${(animatedProgress * 100).toInt()}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun EventPulseSparkline(
    buckets: List<Int>,
    accentColor: Color = SignalTeal,
    secondaryColor: Color = CobaltCyan,
    height: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (buckets.size < 2 || size.width <= 0f || size.height <= 0f) return@Canvas

        // Subtle baseline & midpoint guides
        drawLine(
            color = gridColor,
            start = Offset(0f, size.height - 2f),
            end = Offset(size.width, size.height - 2f),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.14f),
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1.dp.toPx()
        )

        val maxVal = (buckets.maxOrNull() ?: 1).coerceAtLeast(3).toFloat()
        val stepX = size.width / (buckets.size - 1).coerceAtLeast(1)
        val topPad = 4.dp.toPx()
        val usableHeight = (size.height - topPad - 3.dp.toPx()).coerceAtLeast(1f)

        val linePath = Path()
        val fillPath = Path()

        buckets.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = (value.toFloat() / maxVal).coerceIn(0f, 1f)
            val y = size.height - 3.dp.toPx() - (normalized * usableHeight)
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height - 2f)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (index - 1) * stepX
                val prevNorm = (buckets[index - 1].toFloat() / maxVal).coerceIn(0f, 1f)
                val prevY = size.height - 3.dp.toPx() - (prevNorm * usableHeight)
                val ctrlX = (prevX + x) / 2f
                linePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
            }
        }

        fillPath.lineTo(size.width, size.height - 2f)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.30f),
                    secondaryColor.copy(alpha = 0.04f)
                )
            )
        )

        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(accentColor, secondaryColor)),
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Glowing endpoint beacon
        val lastNorm = (buckets.last().toFloat() / maxVal).coerceIn(0f, 1f)
        val lastY = size.height - 3.dp.toPx() - (lastNorm * usableHeight)
        drawCircle(
            color = secondaryColor.copy(alpha = 0.35f),
            radius = 5.dp.toPx(),
            center = Offset(size.width - 2.dp.toPx(), lastY)
        )
        drawCircle(
            color = accentColor,
            radius = 2.5.dp.toPx(),
            center = Offset(size.width - 2.dp.toPx(), lastY)
        )
    }
}

fun formatClockTime(timestampMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(timestampMs))
}
