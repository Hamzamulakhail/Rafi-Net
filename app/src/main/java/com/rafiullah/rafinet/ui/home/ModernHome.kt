package com.rafiullah.rafinet.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.components.ProfileAvatar
import com.rafiullah.rafinet.ui.components.RafiNetWordmark
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.auroraGlassCard
import com.rafiullah.rafinet.ui.theme.ProtocolHttpProxy
import com.rafiullah.rafinet.ui.theme.ProtocolSocks5
import com.rafiullah.rafinet.ui.theme.ProtocolSshTls
import com.rafiullah.rafinet.ui.theme.ProtocolV2Ray
import com.rafiullah.rafinet.ui.theme.ProtocolWireGuard
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import java.util.Locale

/** UI state model consumed by Home screen composables. */
data class HomeUiState(
    val vpnState: VpnState,
    val activeProfile: ServerProfile?,
    val hasServers: Boolean,
    val publicIp: String?,
    val elapsedSeconds: Long,
    val bytesUp: Long,
    val bytesDown: Long,
    val recent: List<ServerProfile>
)

@Composable
fun ModernHomeContent(
    state: HomeUiState,
    onConnectToggle: () -> Unit,
    onOpenServerPicker: () -> Unit,
    onAddServer: () -> Unit,
    onOpenLogs: () -> Unit,
    onQuickConnect: (ServerProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = RafiNetTheme.colors
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val connected = state.vpnState == VpnState.CONNECTED

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val minHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .padding(horizontal = AppDimensions.screenPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopRow(
                    vpnState = state.vpnState,
                    textMuted = textMuted,
                    onOpenLogs = onOpenLogs
                )

                Spacer(Modifier.height(AppSpacing.md))

                AnimatedContent(
                    targetState = connected,
                    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
                    label = "timer_anim"
                ) { isConnected ->
                    if (isConnected) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatSessionTimer(state.elapsedSeconds),
                                style = AppTypography.title.copy(
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = 1.sp
                                ),
                                color = textPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Connection duration",
                                style = AppTypography.caption.copy(fontSize = 11.sp),
                                color = textMuted
                            )
                            Spacer(Modifier.height(AppSpacing.sm))
                        }
                    }
                }

                PowerOrb(
                    vpnState = state.vpnState,
                    enabled = state.hasServers,
                    onClick = onConnectToggle
                )

                Spacer(Modifier.height(AppSpacing.lg))

                AnimatedContent(
                    targetState = connected,
                    transitionSpec = {
                        (fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 6 })
                    },
                    label = "stats_swap"
                ) { isConnected ->
                    if (isConnected) {
                        StatsTiles(
                            state = state,
                            textPrimary = textPrimary,
                            textMuted = textMuted
                        )
                    } else {
                        ExitIpStrip(
                            label = "Status",
                            ip = if (state.vpnState == VpnState.CONNECTING) "Connecting..." else "Not Connected",
                            protocolLabel = state.activeProfile?.protocol?.name?.replace("_", " "),
                            textPrimary = textPrimary,
                            textMuted = textMuted
                        )
                    }
                }

                Spacer(Modifier.height(AppSpacing.md))

                if (state.hasServers) {
                    ServerCard(
                        profile = state.activeProfile,
                        textPrimary = textPrimary,
                        textMuted = textMuted,
                        onClick = onOpenServerPicker
                    )
                } else {
                    EmptyServerCard(
                        brandGradient = Brush.linearGradient(palette.brandGradient),
                        textPrimary = textPrimary,
                        textMuted = textMuted,
                        onAdd = onAddServer
                    )
                }

                Spacer(Modifier.height(AppSpacing.lg))
                Spacer(Modifier.navigationBarsPadding().height(92.dp))
            }
        }
    }
}

@Composable
private fun TopRow(
    vpnState: VpnState,
    textMuted: Color,
    onOpenLogs: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        RafiNetWordmark(logoSize = 30.dp, fontSize = 20)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StatusPill(vpnState)
            IconButton(
                onClick = onOpenLogs,
                modifier = Modifier
                    .defaultMinSize(minWidth = AppDimensions.touchTargetMin, minHeight = AppDimensions.touchTargetMin)
                    .testTag("home_logs_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.BugReport,
                    contentDescription = "Diagnostics",
                    tint = textMuted,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusPill(vpnState: VpnState) {
    val palette = RafiNetTheme.colors
    val (label, color) = when (vpnState) {
        VpnState.CONNECTED -> "Protected" to palette.statusProtected
        VpnState.CONNECTING -> "Connecting" to palette.statusConnecting
        VpnState.RECONNECTING -> "Reconnecting" to palette.statusConnecting
        VpnState.KILL_SWITCH_ACTIVE -> "Blocked" to palette.statusBlocked
        VpnState.FAILED -> "Failed" to palette.statusFailed
        VpnState.DISCONNECTED -> "Not protected" to palette.statusNeutral
    }
    val animated by animateColorAsState(color, tween(300), label = "pill")

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(animated.copy(alpha = if (palette.isLight) 0.13f else 0.18f))
            .border(1.dp, animated.copy(alpha = 0.28f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(animated)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            color = animated,
            style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeadlineBlock(
    state: HomeUiState,
    textPrimary: Color,
    textMuted: Color
) {
    val (title, sub) = when {
        !state.hasServers -> "Let’s get you\nset up" to "Add or import a server to start"
        state.vpnState == VpnState.CONNECTED -> "You’re\nprotected" to "Your traffic is encrypted"
        state.vpnState == VpnState.CONNECTING -> "Connecting…" to "Securing your connection"
        state.vpnState == VpnState.RECONNECTING -> "Reconnecting…" to "Kill switch is holding traffic"
        state.vpnState == VpnState.KILL_SWITCH_ACTIVE -> "Traffic\nblocked" to "Kill switch is protecting you"
        state.vpnState == VpnState.FAILED -> "Couldn’t\nconnect" to "Tap the orb to try again"
        else -> "You’re not\nprotected" to "Tap the orb to connect"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.md),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = title,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(150)) },
                label = "headline"
            ) { t ->
                Text(
                    text = t,
                    style = AppTypography.title.copy(
                        fontSize = 34.sp,
                        lineHeight = 39.sp,
                        fontWeight = FontWeight.Light
                    ),
                    color = textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = sub,
                style = AppTypography.label.copy(fontWeight = FontWeight.Normal),
                color = textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (state.vpnState == VpnState.CONNECTED) {
            Spacer(Modifier.width(AppSpacing.md))
            Column(
                modifier = Modifier
                    .auroraGlassCard(cornerRadius = 16.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "SESSION",
                    style = AppTypography.caption.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = textMuted
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatSessionTimer(state.elapsedSeconds),
                    style = AppTypography.body.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PowerOrb(
    vpnState: VpnState,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = RafiNetTheme.colors
    val haptic = LocalHapticFeedback.current
    val busy = vpnState == VpnState.CONNECTING || vpnState == VpnState.RECONNECTING
    val connected = vpnState == VpnState.CONNECTED

    val ringColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> palette.statusProtected
            VpnState.CONNECTING, VpnState.RECONNECTING -> palette.statusConnecting
            VpnState.KILL_SWITCH_ACTIVE -> palette.statusBlocked
            VpnState.FAILED -> palette.statusFailed
            VpnState.DISCONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(500),
        label = "orb_ring_color"
    )
    val secondaryGlow by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF06B6D4)
            VpnState.CONNECTING, VpnState.RECONNECTING -> Color(0xFFF97316)
            VpnState.FAILED -> Color(0xFFF43F5E)
            else -> Color(0xFF8B5CF6)
        },
        animationSpec = tween(500),
        label = "orb_secondary_glow"
    )

    val t = rememberInfiniteTransition(label = "orb_transition")
    val spinFast by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "orb_spin_fast"
    )
    val spinSlow by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "orb_spin_slow"
    )
    val spinCounter by t.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(6500, easing = LinearEasing)),
        label = "orb_spin_counter"
    )
    val breathe by t.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb_breathe"
    )
    val ripplePhase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (busy) 1600 else 3200, easing = LinearEasing)),
        label = "orb_ripple"
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        label = "orb_press"
    )

    val orbCaption = when {
        !enabled -> "Add a server below"
        connected -> "Tap to disconnect"
        busy -> "Connecting…"
        vpnState == VpnState.KILL_SWITCH_ACTIVE -> "Tap to release"
        else -> "Tap to connect"
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(286.dp)) {
            // 1. Living multi-wave aurora aura + expanding sonar ripple rings
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxR = size.minDimension / 2f
                val innerOrbR = 82.dp.toPx()

                // Deep ambient radial halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to ringColor.copy(alpha = (if (connected) 0.42f else 0.28f) * if (palette.isLight) 0.85f else 1f),
                            0.42f to secondaryGlow.copy(alpha = if (connected) 0.22f else 0.14f),
                            1.0f to Color.Transparent
                        ),
                        center = center,
                        radius = maxR * (if (connected) breathe else (0.94f + 0.06f * breathe))
                    ),
                    radius = maxR * (if (connected) breathe else 1f),
                    center = center
                )

                // Three staggered expanding sonar ripples (alive in every state, vivid when connected/connecting)
                val rippleAlphaScale = when {
                    busy -> 0.58f
                    connected -> 0.48f
                    else -> 0.26f
                }
                for (i in 0 until 3) {
                    val p = (ripplePhase + i / 3f) % 1f
                    val radius = innerOrbR + (maxR - innerOrbR) * p
                    val fade = (1f - p) * (1f - p)
                    drawCircle(
                        color = (if (i % 2 == 0) ringColor else secondaryGlow).copy(alpha = fade * rippleAlphaScale),
                        radius = radius,
                        center = center,
                        style = Stroke(width = (1.5f + (1f - p) * 2.5f).dp.toPx())
                    )
                }
            }

            // 2. Precision dial ticks + counter-rotating luminous aurora arcs + orbiting light beads
            Canvas(Modifier.size(232.dp)) {
                val outerStroke = 2.dp.toPx()
                val outerTl = Offset(outerStroke / 2, outerStroke / 2)
                val outerSz = Size(size.width - outerStroke, size.height - outerStroke)
                val outerRadius = size.minDimension / 2f - outerStroke

                if (connected) {
                    // Precision 36-tick instrument dial around the connected glass orb
                    val tickCount = 36
                    val innerTickR = outerRadius - 6.dp.toPx()
                    val majorTickR = outerRadius - 10.dp.toPx()
                    for (i in 0 until tickCount) {
                        val deg = i * (360f / tickCount)
                        val rad = Math.toRadians(deg.toDouble())
                        val wave = ((kotlin.math.sin(Math.toRadians((deg - spinSlow * 2f).toDouble())) + 1.0) / 2.0).toFloat()
                        val isMajor = i % 3 == 0
                        val r0 = if (isMajor) majorTickR else innerTickR
                        val startPt = Offset(
                            center.x + (r0 * kotlin.math.cos(rad)).toFloat(),
                            center.y + (r0 * kotlin.math.sin(rad)).toFloat()
                        )
                        val endPt = Offset(
                            center.x + (outerRadius * kotlin.math.cos(rad)).toFloat(),
                            center.y + (outerRadius * kotlin.math.sin(rad)).toFloat()
                        )
                        drawLine(
                            color = (if (wave > 0.6f) secondaryGlow else ringColor).copy(
                                alpha = (if (isMajor) 0.35f else 0.16f) + wave * 0.45f
                            ),
                            start = startPt,
                            end = endPt,
                            strokeWidth = (if (isMajor) 2.2f else 1.2f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                } else {
                    // Slowly rotating outer dotted constellation ring
                    drawArc(
                        color = ringColor.copy(alpha = if (palette.isLight) 0.28f else 0.34f),
                        startAngle = spinSlow,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = outerTl,
                        size = outerSz,
                        style = Stroke(
                            width = outerStroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 16f), 0f)
                        )
                    )
                }

                // Inner luminous energy track
                val inset = if (connected) 16.dp.toPx() else 13.dp.toPx()
                val innerStroke = if (busy) 4.5.dp.toPx() else if (connected) 3.2.dp.toPx() else 3.dp.toPx()
                val innerTl = Offset(inset, inset)
                val innerSz = Size(size.width - inset * 2, size.height - inset * 2)
                val innerTrackR = (size.minDimension - inset * 2) / 2f

                drawArc(
                    color = ringColor.copy(alpha = if (connected) 0.18f else 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = innerTl,
                    size = innerSz,
                    style = Stroke(innerStroke)
                )

                when {
                    busy -> {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, secondaryGlow, ringColor)),
                            startAngle = spinFast,
                            sweepAngle = 210f,
                            useCenter = false,
                            topLeft = innerTl,
                            size = innerSz,
                            style = Stroke(innerStroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, ringColor.copy(alpha = 0.7f))),
                            startAngle = spinCounter,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = outerTl,
                            size = outerSz,
                            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    connected -> {
                        // Two opposing glowing aurora sweep arcs gliding on the inner track
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, ringColor.copy(alpha = 0.85f), secondaryGlow)
                            ),
                            startAngle = spinSlow,
                            sweepAngle = 135f,
                            useCenter = false,
                            topLeft = innerTl,
                            size = innerSz,
                            style = Stroke(innerStroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color.Transparent, secondaryGlow.copy(alpha = 0.8f), ringColor)
                            ),
                            startAngle = spinCounter + 180f,
                            sweepAngle = 115f,
                            useCenter = false,
                            topLeft = innerTl,
                            size = innerSz,
                            style = Stroke(innerStroke * 0.85f, cap = StrokeCap.Round)
                        )
                        // Subtle glowing bead riding the head of the primary arc
                        val beadRad = Math.toRadians((spinSlow + 135f).toDouble())
                        val bx = center.x + (innerTrackR * kotlin.math.cos(beadRad)).toFloat()
                        val by = center.y + (innerTrackR * kotlin.math.sin(beadRad)).toFloat()
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, secondaryGlow.copy(alpha = 0.75f), Color.Transparent),
                                center = Offset(bx, by),
                                radius = 10.dp.toPx()
                            ),
                            radius = 10.dp.toPx(),
                            center = Offset(bx, by)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.6.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                    else -> {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, ringColor.copy(alpha = 0.55f), secondaryGlow.copy(alpha = 0.45f))),
                            startAngle = spinSlow,
                            sweepAngle = 120f,
                            useCenter = false,
                            topLeft = innerTl,
                            size = innerSz,
                            style = Stroke(innerStroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 3. Central tactile glass orb button (sleek smoked-emerald/pearl-mint glass when connected)
            val connectedCoreColors = if (palette.isLight) {
                listOf(Color(0xFFFFFFFF), Color(0xFFE7FBF4), Color(0xFFCFF5E7))
            } else {
                listOf(Color(0xFF0E332B), Color(0xFF08211C), Color(0xFF051512))
            }
            val connectedAccent = if (palette.isLight) Color(0xFF059669) else Color(0xFF34D399)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(164.dp)
                    .scale(press)
                    .shadow(
                        elevation = if (connected) (if (palette.isLight) 22.dp else 28.dp) else if (palette.isLight) 20.dp else 18.dp,
                        shape = CircleShape,
                        ambientColor = ringColor.copy(alpha = if (connected) 0.55f else 0.45f),
                        spotColor = secondaryGlow.copy(alpha = if (connected) 0.6f else 0.45f)
                    )
                    .clip(CircleShape)
                    .background(
                        if (connected) {
                            Brush.verticalGradient(connectedCoreColors)
                        } else {
                            Brush.verticalGradient(palette.orbDisconnectedGradient)
                        }
                    )
                    .border(
                        width = if (connected) 2.2.dp else 1.8.dp,
                        brush = Brush.sweepGradient(
                            if (connected) {
                                listOf(
                                    connectedAccent.copy(alpha = 0.95f),
                                    secondaryGlow.copy(alpha = 0.85f),
                                    Color.White.copy(alpha = if (palette.isLight) 0.9f else 0.55f),
                                    connectedAccent.copy(alpha = 0.95f)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = if (palette.isLight) 0.95f else 0.38f),
                                    ringColor.copy(alpha = 0.30f),
                                    Color.White.copy(alpha = if (palette.isLight) 0.95f else 0.38f)
                                )
                            }
                        ),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClick()
                        }
                    )
                    .testTag("home_power_orb")
            ) {
                // Glossy top specular light reflection + inner living core glow
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (connected) {
                        // Inner breathing emerald core ring
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    connectedAccent.copy(alpha = if (palette.isLight) 0.16f else 0.28f),
                                    secondaryGlow.copy(alpha = if (palette.isLight) 0.08f else 0.10f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.minDimension * 0.48f * (0.92f + 0.08f * breathe)
                            ),
                            radius = size.minDimension * 0.48f,
                            center = center
                        )
                        // Subtle recessed inner hairline ring for hardware-grade depth
                        drawCircle(
                            color = connectedAccent.copy(alpha = if (palette.isLight) 0.22f else 0.32f),
                            radius = size.minDimension / 2f - 10.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    // Frosted crescent highlight at top-left
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (connected) (if (palette.isLight) 0.72f else 0.22f) else if (palette.isLight) 0.72f else 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.35f, size.height * 0.22f),
                            radius = size.width * 0.50f
                        ),
                        radius = size.width * 0.50f,
                        center = Offset(size.width * 0.35f, size.height * 0.22f)
                    )
                }

                if (connected) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Disconnect VPN",
                            tint = connectedAccent,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(connectedAccent.copy(alpha = if (palette.isLight) 0.14f else 0.20f))
                                .border(
                                    width = 1.dp,
                                    color = connectedAccent.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(connectedAccent)
                            )
                            Text(
                                text = "ON",
                                color = connectedAccent,
                                style = AppTypography.caption.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = "Connect VPN",
                        tint = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else ringColor,
                        modifier = Modifier.size(60.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Text(
            text = orbCaption,
            style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
            color = if (connected) ringColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatsTiles(
    state: HomeUiState,
    textPrimary: Color,
    textMuted: Color
) {
    val palette = RafiNetTheme.colors
    val protocolTag = when (state.activeProfile?.protocol) {
        TunnelProtocol.WIREGUARD -> "WireGuard"
        TunnelProtocol.SSH_TLS -> "SSH-TLS"
        TunnelProtocol.SSH_SOCKS -> "SSH"
        TunnelProtocol.V2RAY -> state.activeProfile.v2rayType.ifBlank { "V2Ray" }
        TunnelProtocol.SOCKS5 -> "SOCKS5"
        TunnelProtocol.SOCKS4 -> "SOCKS4"
        TunnelProtocol.HTTP_PROXY -> "HTTP Proxy"
        TunnelProtocol.HTTPS_PROXY -> "HTTPS Proxy"
        TunnelProtocol.HTTP_CONNECT -> "HTTP CONNECT"
        null -> null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                label = "Time",
                value = formatDuration(state.elapsedSeconds),
                brush = Brush.linearGradient(palette.statTimeGradient),
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Download",
                value = formatBytes(state.bytesDown),
                icon = true,
                up = false,
                brush = Brush.linearGradient(palette.statDownloadGradient),
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Upload",
                value = formatBytes(state.bytesUp),
                icon = true,
                up = true,
                brush = Brush.linearGradient(palette.statUploadGradient),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        ExitIpStrip(
            label = "Exit IP",
            ip = state.publicIp ?: "--",
            protocolLabel = protocolTag,
            textPrimary = textPrimary,
            textMuted = textMuted
        )
    }
}

@Composable
private fun ExitIpStrip(
    label: String,
    ip: String,
    protocolLabel: String?,
    textPrimary: Color,
    textMuted: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .auroraGlassCard(cornerRadius = 18.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                color = textMuted
            )
            if (!protocolLabel.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = protocolLabel,
                    style = AppTypography.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = ip,
            style = AppTypography.label.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    brush: Brush,
    modifier: Modifier = Modifier,
    icon: Boolean = false,
    up: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(brush)
            .padding(horizontal = 12.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon) {
                Icon(
                    imageVector = if (up) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.88f),
                style = AppTypography.caption.copy(fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            color = Color.White,
            style = AppTypography.heading.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ServerCard(
    profile: ServerProfile?,
    textPrimary: Color,
    textMuted: Color,
    onClick: () -> Unit
) {
    val palette = RafiNetTheme.colors
    val (protoLabel, protoColor) = when (profile?.protocol) {
        TunnelProtocol.WIREGUARD -> "WireGuard" to ProtocolWireGuard
        TunnelProtocol.SSH_TLS -> "SSH-TLS" to ProtocolSshTls
        TunnelProtocol.SSH_SOCKS -> "SSH" to ProtocolSshTls
        TunnelProtocol.V2RAY -> when (profile.v2rayType.uppercase()) {
            "VLESS" -> "VLESS"
            "TROJAN" -> "Trojan"
            "SHADOWSOCKS", "SS" -> "SS"
            else -> "VMess"
        } to ProtocolV2Ray
        TunnelProtocol.SOCKS5 -> "SOCKS5" to ProtocolSocks5
        TunnelProtocol.SOCKS4 -> "SOCKS4" to ProtocolSocks5
        TunnelProtocol.HTTPS_PROXY -> "HTTPS" to ProtocolHttpProxy
        TunnelProtocol.HTTP_CONNECT -> "CONNECT" to ProtocolHttpProxy
        TunnelProtocol.HTTP_PROXY -> "HTTP Proxy" to ProtocolHttpProxy
        null -> "--" to MaterialTheme.colorScheme.primary
    }
    val latency = profile?.lastLatencyMs ?: -1L

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AppDimensions.rowMinHeight)
            .auroraGlassCard(cornerRadius = 22.dp, elevated = true)
            .bouncyClickable(onClick = onClick)
            .padding(14.dp)
            .testTag("home_server_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatar(profile = profile, size = 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = profile?.name ?: "Select Server",
                style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold),
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (profile != null) "IP ${profile.host}" else "Tap to choose server location",
                style = AppTypography.caption.copy(fontFeatureSettings = "tnum", fontSize = 11.5.sp),
                color = textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = protoLabel,
                    color = protoColor,
                    style = AppTypography.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(protoColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                latency in 1..100 -> palette.statusProtected
                                latency > 100 -> palette.statusConnecting
                                else -> palette.statusNeutral.copy(alpha = 0.6f)
                            }
                        )
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (latency > 0) "$latency ms" else "--",
                    style = AppTypography.caption.copy(fontFeatureSettings = "tnum"),
                    color = textMuted,
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Choose server",
            tint = textMuted
        )
    }
}

@Composable
private fun RecentRow(
    recent: List<ServerProfile>,
    activeId: String?,
    brandGradient: Brush,
    isLight: Boolean,
    textPrimary: Color,
    onClick: (ServerProfile) -> Unit
) {
    val palette = RafiNetTheme.colors
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_recent_row")
    ) {
        items(recent, key = { it.id }) { p ->
            val active = p.id == activeId
            Text(
                text = p.name,
                color = if (active) Color.White else textPrimary,
                style = AppTypography.label.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 156.dp)
                    .defaultMinSize(minHeight = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .then(
                        if (active) Modifier.background(brandGradient)
                        else Modifier
                            .background(if (isLight) palette.glassSurfaceStrong else palette.glassSurface)
                            .border(1.dp, palette.glassBorderBottom, RoundedCornerShape(50))
                    )
                    .bouncyClickable { onClick(p) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun EmptyServerCard(
    brandGradient: Brush,
    textPrimary: Color,
    textMuted: Color,
    onAdd: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .auroraGlassCard(cornerRadius = 22.dp, elevated = true)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "No servers yet",
            style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold),
            color = textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Add your SSH, WireGuard, V2Ray or proxy server, or import one.",
            style = AppTypography.caption,
            color = textMuted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimensions.buttonHeight)
                .clip(RoundedCornerShape(26.dp))
                .background(brandGradient)
                .bouncyClickable(onClick = onAdd)
                .testTag("home_add_server_btn"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Add your first server",
                color = Color.White,
                style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt().coerceAtMost(6)
    val pre = "KMGTPE"[exp - 1]
    return String.format(Locale.US, "%.1f %sB", bytes / Math.pow(1024.0, exp.toDouble()), pre)
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

private fun formatSessionTimer(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
