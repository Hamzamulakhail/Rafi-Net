package com.rafiullah.rafinet.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.theme.*

@Composable
fun HeroConnectButton(
    vpnState: VpnState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val infiniteTransition = rememberInfiniteTransition(label = "hero_infinite")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    val targetPrimaryColor = when (vpnState) {
        VpnState.CONNECTED -> if (isLight) LightSuccess else DarkSuccess
        VpnState.CONNECTING -> if (isLight) LightPrimary else DarkPrimary
        VpnState.RECONNECTING -> if (isLight) LightWarning else DarkWarning
        VpnState.KILL_SWITCH_ACTIVE, VpnState.FAILED -> if (isLight) LightError else DarkError
        VpnState.DISCONNECTED -> if (isLight) LightPrimary else Color(0xFF38455B)
    }

    val animatedPrimaryColor by animateColorAsState(
        targetValue = targetPrimaryColor,
        animationSpec = tween(500),
        label = "button_color"
    )

    val glowColor = when (vpnState) {
        VpnState.CONNECTED -> (if (isLight) LightSuccess else DarkSuccess).copy(alpha = if (isLight) 0.2f else 0.4f)
        VpnState.CONNECTING -> (if (isLight) LightPrimary else DarkPrimary).copy(alpha = if (isLight) 0.25f else 0.45f)
        VpnState.RECONNECTING -> (if (isLight) LightWarning else DarkWarning).copy(alpha = if (isLight) 0.2f else 0.4f)
        VpnState.KILL_SWITCH_ACTIVE, VpnState.FAILED -> (if (isLight) LightError else DarkError).copy(alpha = if (isLight) 0.25f else 0.5f)
        VpnState.DISCONNECTED -> if (isLight) Color(0xFF6B4DFF).copy(alpha = 0.15f) else Color.Transparent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(AppDimensions.touchTargetMin * 5)
        ) {
            // Expanding Ambient Ripple
            if (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING || vpnState == VpnState.RECONNECTING) {
                Canvas(
                    modifier = Modifier.size(AppDimensions.touchTargetMin * 4.5f)
                ) {
                    val radius = (size.minDimension / 2f) * pulseScale
                    drawCircle(
                        color = animatedPrimaryColor.copy(alpha = pulseAlpha),
                        radius = radius,
                        center = Offset(size.width / 2, size.height / 2)
                    )
                }
            }

            // Spinning Gradient Arc for Connecting
            if (vpnState == VpnState.CONNECTING) {
                Canvas(
                    modifier = Modifier
                        .size(AppDimensions.touchTargetMin * 4)
                        .rotate(spinAngle)
                ) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            if (isLight) {
                                listOf(Color.Transparent, LightPrimary, LightSecondary, LightPrimary)
                            } else {
                                listOf(Color.Transparent, DarkPrimary, DarkSecondary, DarkPrimary)
                            }
                        ),
                        startAngle = 0f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = AppSpacing.xs.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Outer Card / Ring
            Box(
                modifier = Modifier
                    .size(AppDimensions.touchTargetMin * 3.75f)
                    .shadow(
                        elevation = if (isLight) 8.dp else if (vpnState != VpnState.DISCONNECTED) AppSpacing.xxl else AppSpacing.sm,
                        shape = CircleShape,
                        spotColor = if (isLight) Color(0x400A6CFF) else glowColor,
                        ambientColor = if (isLight) Color(0x306B4DFF) else glowColor
                    )
                    .clip(CircleShape)
                    .background(
                        if (isLight) {
                            Brush.linearGradient(listOf(Color.White, Color.White))
                        } else {
                            Brush.radialGradient(
                                colors = listOf(
                                    animatedPrimaryColor.copy(alpha = 0.18f),
                                    DarkBackground
                                )
                            )
                        }
                    )
                    .border(
                        width = if (isLight) 3.dp else (AppSpacing.xs / 2),
                        brush = if (isLight) {
                            Brush.linearGradient(listOf(LightPrimary, LightSecondary))
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    animatedPrimaryColor,
                                    animatedPrimaryColor.copy(alpha = 0.35f)
                                )
                            )
                        },
                        shape = CircleShape
                    )
            )

            // Inner Core Action Button with Bouncy Press
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(AppDimensions.touchTargetMin * 3)
                    .clip(CircleShape)
                    .background(
                        if (isLight) {
                            when (vpnState) {
                                VpnState.CONNECTED -> Brush.linearGradient(listOf(Color(0xFFE8F8F0), Color(0xFFD1F2E2)))
                                VpnState.CONNECTING -> Brush.linearGradient(listOf(Color(0xFFEBF3FF), Color(0xFFDCEBFF)))
                                VpnState.RECONNECTING -> Brush.linearGradient(listOf(Color(0xFFFFF7EB), Color(0xFFFEE8CC)))
                                VpnState.KILL_SWITCH_ACTIVE, VpnState.FAILED -> Brush.linearGradient(listOf(Color(0xFFFFECEE), Color(0xFFFFD6DA)))
                                VpnState.DISCONNECTED -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFF)))
                            }
                        } else {
                            Brush.linearGradient(
                                colors = when (vpnState) {
                                    VpnState.CONNECTED -> listOf(Color(0xFF00B060), DarkSuccess)
                                    VpnState.CONNECTING -> listOf(Color(0xFF0088CC), DarkPrimary)
                                    VpnState.RECONNECTING -> listOf(KillSwitchOrange, DarkWarning)
                                    VpnState.KILL_SWITCH_ACTIVE, VpnState.FAILED -> listOf(Color(0xFFCC0033), DarkError)
                                    VpnState.DISCONNECTED -> listOf(Color(0xFF1B2540), Color(0xFF0F1626))
                                }
                            )
                        }
                    )
                    .border(
                        width = if (isLight) 2.dp else (AppSpacing.xs / 2),
                        brush = if (isLight) {
                            Brush.linearGradient(listOf(LightPrimary.copy(alpha = 0.6f), LightSecondary.copy(alpha = 0.6f)))
                        } else {
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0.1f)))
                        },
                        shape = CircleShape
                    )
                    .bouncyClickable(onClick = { if (enabled) onClick() })
            ) {
                val icon = when (vpnState) {
                    VpnState.CONNECTED -> Icons.Filled.Shield
                    VpnState.CONNECTING -> Icons.Filled.Lock
                    VpnState.RECONNECTING, VpnState.KILL_SWITCH_ACTIVE, VpnState.FAILED -> Icons.Filled.Warning
                    VpnState.DISCONNECTED -> Icons.Filled.PowerSettingsNew
                }

                val iconTint = if (isLight) {
                    when {
                        !enabled -> Color(0xFF8B9CB3)
                        vpnState == VpnState.CONNECTED -> LightSuccess
                        vpnState == VpnState.CONNECTING -> LightPrimary
                        vpnState == VpnState.RECONNECTING -> LightWarning
                        vpnState == VpnState.KILL_SWITCH_ACTIVE || vpnState == VpnState.FAILED -> LightError
                        else -> LightPrimary
                    }
                } else {
                    if (!enabled) Color.White.copy(alpha = 0.35f)
                    else if (vpnState == VpnState.DISCONNECTED) Color.White.copy(alpha = 0.7f)
                    else DarkBackground
                }

                Icon(
                    imageVector = icon,
                    contentDescription = "VPN Power Button",
                    tint = iconTint,
                    modifier = Modifier.size(AppIconSize.feature + AppSpacing.xl)
                )
            }
        }

        Spacer(modifier = Modifier.height(AppSpacing.sm))

        // State Text
        val statusText = when {
            !enabled && vpnState == VpnState.DISCONNECTED -> "NO SERVER SELECTED"
            vpnState == VpnState.CONNECTED -> stringResource(R.string.status_connected)
            vpnState == VpnState.CONNECTING -> stringResource(R.string.status_connecting)
            vpnState == VpnState.RECONNECTING -> stringResource(R.string.status_reconnecting)
            vpnState == VpnState.KILL_SWITCH_ACTIVE -> stringResource(R.string.status_kill_switch)
            vpnState == VpnState.FAILED -> "CONNECTION FAILED"
            vpnState == VpnState.DISCONNECTED -> stringResource(R.string.status_disconnected)
            else -> stringResource(R.string.status_disconnected)
        }

        Text(
            text = statusText.uppercase(),
            style = AppTypography.heading.copy(fontWeight = FontWeight.Bold),
            color = if (!enabled) Color(0xFF8B9CB3) else if (isLight && vpnState == VpnState.DISCONNECTED) LightPrimary else animatedPrimaryColor,
            letterSpacing = 1.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
