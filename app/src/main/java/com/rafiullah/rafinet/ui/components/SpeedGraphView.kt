package com.rafiullah.rafinet.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.core.model.TrafficStats
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.theme.ElectricViolet
import com.rafiullah.rafinet.ui.theme.NeonCyan

@Composable
fun SpeedGraphView(
    stats: TrafficStats,
    modifier: Modifier = Modifier
) {
    // Sliding history of last 15 speed samples
    val downHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val upHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }

    LaunchedEffect(stats.downloadSpeedBps, stats.uploadSpeedBps) {
        val downKb = (stats.downloadSpeedBps / 1024f).coerceAtLeast(0f)
        val upKb = (stats.uploadSpeedBps / 1024f).coerceAtLeast(0f)

        if (downHistory.size >= 15) downHistory.removeAt(0)
        downHistory.add(downKb)

        if (upHistory.size >= 15) upHistory.removeAt(0)
        upHistory.add(upKb)
    }

    AppCard(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            // Live Speed Indicators
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Download Metric
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(AppSpacing.xxl)
                            .clip(CircleShape)
                            .padding(AppSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Download",
                            tint = NeonCyan,
                            modifier = Modifier.size(AppIconSize.inline)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Column {
                        Text(
                            text = "DOWNLOAD",
                            style = AppTypography.caption,
                            color = Color(0xFF8B9CB3),
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatSpeed(stats.downloadSpeedBps),
                            style = AppTypography.heading.copy(fontWeight = FontWeight.Bold),
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Upload Metric
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(AppSpacing.xxl)
                            .clip(CircleShape)
                            .padding(AppSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Upload",
                            tint = ElectricViolet,
                            modifier = Modifier.size(AppIconSize.inline)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Column {
                        Text(
                            text = "UPLOAD",
                            style = AppTypography.caption,
                            color = Color(0xFF8B9CB3),
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatSpeed(stats.uploadSpeedBps),
                            style = AppTypography.heading.copy(fontWeight = FontWeight.Bold),
                            color = ElectricViolet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Smooth Bezier Curve Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimensions.rowMinHeight)
            ) {
                val width = size.width
                val height = size.height

                // Draw horizontal subtle grid lines
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(0f, height * 0.33f),
                    end = Offset(width, height * 0.33f),
                    strokeWidth = 1f
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(0f, height * 0.66f),
                    end = Offset(width, height * 0.66f),
                    strokeWidth = 1f
                )

                // Scale max
                val maxDown = (downHistory.maxOrNull() ?: 10f).coerceAtLeast(10f)
                val stepX = width / (downHistory.size - 1).coerceAtLeast(1)

                // Download Path
                val downPath = Path()
                val downFillPath = Path()

                downHistory.forEachIndexed { i, speed ->
                    val x = i * stepX
                    val y = height - ((speed / maxDown) * (height - 8f)).coerceAtMost(height) - 4f
                    if (i == 0) {
                        downPath.moveTo(x, y)
                        downFillPath.moveTo(x, height)
                        downFillPath.lineTo(x, y)
                    } else {
                        val prevX = (i - 1) * stepX
                        val prevSpeed = downHistory[i - 1]
                        val prevY = height - ((prevSpeed / maxDown) * (height - 8f)).coerceAtMost(height) - 4f
                        val midX = (prevX + x) / 2f
                        downPath.cubicTo(midX, prevY, midX, y, x, y)
                        downFillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                }

                downFillPath.lineTo(width, height)
                downFillPath.close()

                // Draw gradient fill
                drawPath(
                    path = downFillPath,
                    brush = Brush.verticalGradient(
                        listOf(NeonCyan.copy(alpha = 0.22f), Color.Transparent)
                    )
                )

                // Draw stroke
                drawPath(
                    path = downPath,
                    color = NeonCyan,
                    style = Stroke(width = (AppSpacing.xs / 2).toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_048_576 -> String.format("%.2f MB/s", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1_024 -> String.format("%.1f KB/s", bytesPerSec / 1_024.0)
        else -> "$bytesPerSec B/s"
    }
}
