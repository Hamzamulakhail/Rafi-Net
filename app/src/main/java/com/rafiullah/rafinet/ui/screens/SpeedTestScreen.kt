package com.rafiullah.rafinet.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.database.SpeedTestResultEntity
import com.rafiullah.rafinet.core.tunnel.SpeedTestEngine
import com.rafiullah.rafinet.core.tunnel.SpeedTestPhase
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.auroraGlassCard
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpeedTestScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val vpnStatus by viewModel.vpnStatus.collectAsState()
    val speedHistory by viewModel.speedTestHistory.collectAsState()
    val scope = rememberCoroutineScope()
    val palette = RafiNetTheme.colors
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    var activeJob by remember { mutableStateOf<Job?>(null) }
    var phase by remember { mutableStateOf(SpeedTestPhase.IDLE) }
    var currentSpeedMbps by remember { mutableDoubleStateOf(0.0) }
    var peakSpeedMbps by remember { mutableDoubleStateOf(100.0) }
    var pingMs by remember { mutableLongStateOf(0L) }
    var jitterMs by remember { mutableLongStateOf(0L) }
    var downloadSpeedMbps by remember { mutableDoubleStateOf(0.0) }
    var uploadSpeedMbps by remember { mutableDoubleStateOf(0.0) }
    var testStatusText by remember { mutableStateOf("Ready") }

    val isRunningTest = phase == SpeedTestPhase.PING ||
        phase == SpeedTestPhase.DOWNLOAD ||
        phase == SpeedTestPhase.UPLOAD
    val statusError = phase == SpeedTestPhase.ERROR

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
        }
    }

    val gaugeMaxScale = remember(peakSpeedMbps) {
        maxOf(100.0, ceil(peakSpeedMbps / 50.0) * 50.0)
    }

    val needleAnim = remember { Animatable(0f) }

    LaunchedEffect(currentSpeedMbps, gaugeMaxScale) {
        val targetDegree = ((currentSpeedMbps.coerceIn(0.0, gaugeMaxScale) / gaugeMaxScale) * 270.0).toFloat()
        needleAnim.animateTo(
            targetValue = targetDegree,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    }

    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val badgeColor = when {
        statusError -> palette.statusFailed
        phase == SpeedTestPhase.COMPLETE -> palette.statusProtected
        else -> primaryColor
    }

    val infiniteTransition = rememberInfiniteTransition(label = "speed_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_scale"
    )
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "spin_angle"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = AppDimensions.screenPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.speed_test_title),
                        style = AppTypography.title.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                        color = textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (vpnStatus.activeProfile != null && vpnStatus.state == com.rafiullah.rafinet.core.model.VpnState.CONNECTED) {
                            "Via ${vpnStatus.activeProfile?.name}"
                        } else {
                            "Multi-stream throughput & latency"
                        },
                        style = AppTypography.caption,
                        color = textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = testStatusText,
                        style = AppTypography.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // Ultra-Modern Aurora Gauge
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(264.dp)
                    .scale(if (isRunningTest) pulseScale else 1f)
                    .testTag("speed_test_gauge")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (palette.isLight) 0.22f else 0.32f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }

                Canvas(modifier = Modifier.size(226.dp)) {
                    val strokeWidth = 14.dp.toPx()
                    val diameter = size.width - strokeWidth
                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                    val arcRadius = diameter / 2f
                    val centerPt = Offset(size.width / 2f, size.height / 2f)

                    // Subtle outer dial ticks around the 270 degree arc
                    val tickCount = 28
                    for (i in 0..tickCount) {
                        val deg = 135.0 + (270.0 * i / tickCount)
                        val rad = deg * PI / 180.0
                        val outerR = arcRadius + strokeWidth / 2f + 6.dp.toPx()
                        val innerR = outerR - if (i % 7 == 0) 7.dp.toPx() else 3.5.dp.toPx()
                        val start = Offset(
                            centerPt.x + (innerR * cos(rad)).toFloat(),
                            centerPt.y + (innerR * sin(rad)).toFloat()
                        )
                        val end = Offset(
                            centerPt.x + (outerR * cos(rad)).toFloat(),
                            centerPt.y + (outerR * sin(rad)).toFloat()
                        )
                        drawLine(
                            color = textMuted.copy(alpha = if (i % 7 == 0) 0.45f else 0.2f),
                            start = start,
                            end = end,
                            strokeWidth = if (i % 7 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Track background
                    drawArc(
                        color = textMuted.copy(alpha = 0.18f),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    // Dashed radar overlay when testing
                    if (isRunningTest) {
                        drawArc(
                            color = primaryColor.copy(alpha = 0.42f),
                            startAngle = spinAngle,
                            sweepAngle = 80f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(
                                width = 3.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f),
                                cap = StrokeCap.Round
                            )
                        )
                    }

                    // Progress active arc
                    val sweep = needleAnim.value.coerceIn(0f, 270f)
                    if (sweep > 0f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = palette.brandGradient,
                                center = centerPt
                            ),
                            startAngle = 135f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        // Glowing tip dot at current speed angle
                        val tipRad = (135.0 + sweep) * PI / 180.0
                        val tipPos = Offset(
                            centerPt.x + (arcRadius * cos(tipRad)).toFloat(),
                            centerPt.y + (arcRadius * sin(tipRad)).toFloat()
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 5.dp.toPx(),
                            center = tipPos
                        )
                    }
                }

                // Center Speed Readout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = when (phase) {
                            SpeedTestPhase.PING -> "PING"
                            SpeedTestPhase.DOWNLOAD -> "DOWNLOAD"
                            SpeedTestPhase.UPLOAD -> "UPLOAD"
                            SpeedTestPhase.COMPLETE -> "RESULT"
                            SpeedTestPhase.ERROR -> "ERROR"
                            SpeedTestPhase.IDLE -> "SPEED"
                        },
                        style = AppTypography.caption.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        color = textMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", currentSpeedMbps),
                        style = AppTypography.title.copy(
                            fontSize = 46.sp,
                            lineHeight = 50.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Mbps",
                        style = AppTypography.label.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
                        color = primaryColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // Start / Stop Benchmark Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimensions.buttonHeight)
                    .shadow(
                        elevation = if (palette.isLight) 16.dp else 12.dp,
                        shape = RoundedCornerShape(28.dp),
                        ambientColor = primaryColor.copy(alpha = 0.4f),
                        spotColor = primaryColor.copy(alpha = 0.4f)
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            if (isRunningTest) listOf(palette.statusFailed.copy(alpha = 0.85f), palette.statusFailed)
                            else palette.brandGradient
                        )
                    )
                    .bouncyClickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isRunningTest) {
                            activeJob?.cancel()
                            activeJob = null
                            phase = SpeedTestPhase.IDLE
                            testStatusText = "Cancelled"
                            return@bouncyClickable
                        }

                        phase = SpeedTestPhase.PING
                        testStatusText = "Measuring Ping"
                        currentSpeedMbps = 0.0
                        peakSpeedMbps = 100.0
                        downloadSpeedMbps = 0.0
                        uploadSpeedMbps = 0.0
                        pingMs = 0L
                        jitterMs = 0L

                        activeJob = scope.launch {
                            val finalResult = SpeedTestEngine.runBenchmark { p ->
                                phase = p.phase
                                testStatusText = p.statusLabel
                                currentSpeedMbps = p.liveMbps
                                if (p.liveMbps > peakSpeedMbps) {
                                    peakSpeedMbps = p.liveMbps
                                }
                                if (p.pingMs > 0L) pingMs = p.pingMs
                                if (p.jitterMs > 0L) jitterMs = p.jitterMs
                                if (p.downloadMbps > 0.0) downloadSpeedMbps = p.downloadMbps
                                if (p.uploadMbps > 0.0) uploadSpeedMbps = p.uploadMbps
                            }

                            if (finalResult.phase == SpeedTestPhase.COMPLETE && finalResult.downloadMbps > 0.0) {
                                val entity = SpeedTestResultEntity(
                                    id = UUID.randomUUID().toString(),
                                    timestamp = System.currentTimeMillis(),
                                    pingMs = finalResult.pingMs,
                                    jitterMs = finalResult.jitterMs,
                                    downloadMbps = finalResult.downloadMbps,
                                    uploadMbps = finalResult.uploadMbps,
                                    serverLocation = vpnStatus.activeProfile?.name ?: "Local Network"
                                )
                                viewModel.saveSpeedTestResult(entity)
                            }
                            activeJob = null
                        }
                    }
                    .testTag("start_speed_test_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isRunningTest) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isRunningTest) "Stop Speed Test" else "Start Speed Test",
                        color = Color.White,
                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // Bento Metric Cards Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpeedMetricTile(
                    icon = Icons.Default.Timer,
                    label = "PING",
                    value = if (pingMs > 0) "$pingMs ms" else "--",
                    color = palette.statusProtected,
                    modifier = Modifier.weight(1f)
                )
                SpeedMetricTile(
                    icon = Icons.Default.Speed,
                    label = "JITTER",
                    value = if (jitterMs > 0) "$jitterMs ms" else "--",
                    color = palette.statusConnecting,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpeedMetricTile(
                    icon = Icons.Default.ArrowDownward,
                    label = "DOWNLOAD",
                    value = if (downloadSpeedMbps > 0) String.format(Locale.US, "%.1f Mb/s", downloadSpeedMbps) else "--",
                    color = primaryColor,
                    modifier = Modifier.weight(1f)
                )
                SpeedMetricTile(
                    icon = Icons.Default.ArrowUpward,
                    label = "UPLOAD",
                    value = if (uploadSpeedMbps > 0) String.format(Locale.US, "%.1f Mb/s", uploadSpeedMbps) else "--",
                    color = secondaryColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // History Section Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Test History",
                    style = AppTypography.title.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = textPrimary
                )
                if (speedHistory.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearSpeedTestHistory() }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Clear History",
                            tint = textMuted,
                            modifier = Modifier.size(AppIconSize.default)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            if (speedHistory.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraGlassCard(cornerRadius = 18.dp)
                        .padding(AppSpacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No speed test records on file.",
                        style = AppTypography.caption,
                        color = textMuted
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    speedHistory.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .auroraGlassCard(cornerRadius = 18.dp)
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.serverLocation,
                                    style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(item.timestamp)),
                                    style = AppTypography.caption,
                                    color = textMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "↓ ${String.format(Locale.US, "%.1f", item.downloadMbps)} Mb/s",
                                    style = AppTypography.caption.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = primaryColor
                                )
                                Text(
                                    text = "↑ ${String.format(Locale.US, "%.1f", item.uploadMbps)} Mb/s",
                                    style = AppTypography.caption.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = secondaryColor
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding().height(96.dp))
        }
    }
}

@Composable
private fun SpeedMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .auroraGlassCard(cornerRadius = 20.dp)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = AppTypography.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = AppTypography.body.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
