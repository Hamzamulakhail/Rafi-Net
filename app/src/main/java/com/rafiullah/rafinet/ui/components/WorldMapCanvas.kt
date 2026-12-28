package com.rafiullah.rafinet.ui.components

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.theme.ElectricViolet
import com.rafiullah.rafinet.ui.theme.NeonCyan
import com.rafiullah.rafinet.ui.theme.ShieldGreen
import com.rafiullah.rafinet.ui.theme.SurfaceDarkContainer

@Composable
fun WorldMapCanvas(
    activeProfile: ServerProfile?,
    vpnState: VpnState,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "map_anim")

    // Pulse animation for destination server pin
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dest_pulse_radius"
    )

    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dest_pulse_alpha"
    )

    val isConnected = vpnState == VpnState.CONNECTED
    val isConnecting = vpnState == VpnState.CONNECTING || vpnState == VpnState.RECONNECTING

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(AppDimensions.cardCornerRadius))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0F1523), Color(0xFF090D15))
                )
            )
            .border(
                width = AppSpacing.xs / 4,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.12f), Color(0x1A00F0FF))
                ),
                shape = RoundedCornerShape(AppDimensions.cardCornerRadius)
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val width = size.width
            val height = size.height

            // 1. Draw continent dot matrix
            val continentDots = listOf(
                // North America
                Offset(width * 0.18f, height * 0.28f), Offset(width * 0.22f, height * 0.25f),
                Offset(width * 0.26f, height * 0.32f), Offset(width * 0.20f, height * 0.40f),
                Offset(width * 0.16f, height * 0.35f), Offset(width * 0.24f, height * 0.45f),

                // South America
                Offset(width * 0.28f, height * 0.65f), Offset(width * 0.30f, height * 0.75f),
                Offset(width * 0.32f, height * 0.82f), Offset(width * 0.26f, height * 0.70f),

                // Europe
                Offset(width * 0.50f, height * 0.28f), Offset(width * 0.54f, height * 0.25f),
                Offset(width * 0.52f, height * 0.35f), Offset(width * 0.48f, height * 0.32f),

                // Africa
                Offset(width * 0.52f, height * 0.55f), Offset(width * 0.56f, height * 0.65f),
                Offset(width * 0.50f, height * 0.72f), Offset(width * 0.48f, height * 0.50f),

                // Asia
                Offset(width * 0.65f, height * 0.28f), Offset(width * 0.72f, height * 0.32f),
                Offset(width * 0.78f, height * 0.38f), Offset(width * 0.68f, height * 0.42f),
                Offset(width * 0.62f, height * 0.35f), Offset(width * 0.75f, height * 0.48f),

                // Australia / Oceania
                Offset(width * 0.82f, height * 0.72f), Offset(width * 0.85f, height * 0.78f),
                Offset(width * 0.78f, height * 0.75f)
            )

            for (dot in continentDots) {
                drawCircle(
                    color = Color(0xFF243048).copy(alpha = 0.65f),
                    radius = 2.5.dp.toPx(),
                    center = dot
                )
            }

            // 2. User Origin Node
            val origin = Offset(width * 0.20f, height * 0.60f)
            drawCircle(
                color = NeonCyan.copy(alpha = 0.3f),
                radius = 7.dp.toPx(),
                center = origin
            )
            drawCircle(
                color = NeonCyan,
                radius = 3.5.dp.toPx(),
                center = origin
            )

            // 3. Destination Server Node
            val destOffset = when (activeProfile?.countryCode?.uppercase()) {
                "DE" -> Offset(width * 0.52f, height * 0.30f)
                "NL" -> Offset(width * 0.50f, height * 0.29f)
                "SG" -> Offset(width * 0.74f, height * 0.55f)
                "US" -> Offset(width * 0.24f, height * 0.38f)
                "GB" -> Offset(width * 0.48f, height * 0.27f)
                else -> Offset(width * 0.52f, height * 0.30f)
            }

            // Connection Arc
            if (isConnected || isConnecting) {
                val path = Path().apply {
                    moveTo(origin.x, origin.y)
                    val controlX = (origin.x + destOffset.x) / 2f
                    val controlY = (origin.y + destOffset.y) / 2f - 45.dp.toPx()
                    quadraticTo(controlX, controlY, destOffset.x, destOffset.y)
                }

                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.15f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                )

                val beamColor = if (isConnected) ShieldGreen else NeonCyan
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(NeonCyan, beamColor, ElectricViolet)
                    ),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                drawCircle(
                    color = beamColor.copy(alpha = pulseAlpha),
                    radius = pulseRadius * density,
                    center = destOffset
                )
            }

            // Destination Pin
            val pinColor = if (isConnected) ShieldGreen else if (isConnecting) NeonCyan else Color(0xFF6B7B95)
            drawCircle(
                color = pinColor,
                radius = 4.5.dp.toPx(),
                center = destOffset
            )
        }

        // Overlay Location Badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(AppSpacing.md)
                .clip(RoundedCornerShape(AppSpacing.md))
                .background(SurfaceDarkContainer.copy(alpha = 0.90f))
                .border(AppSpacing.xs / 4, Color.White.copy(alpha = 0.08f), RoundedCornerShape(AppSpacing.md))
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = if (isConnected) ShieldGreen else NeonCyan,
                    modifier = Modifier.size(AppIconSize.inline)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(
                    text = if (isConnected) {
                        "Virtual: ${activeProfile?.name ?: "Encrypted Tunnel"}"
                    } else if (isConnecting) {
                        "Connecting to ${activeProfile?.countryCode ?: "VPS"}..."
                    } else {
                        "Encrypted Tunnel Ready"
                    },
                    style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
