package com.rafiullah.rafinet.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Liquid-glass animated pill toggle inspired by frosted glass hardware switches.
 * - Light state: warm amber glow halo with crisp glossy white glass thumb + Sun icon.
 * - Dark state: soft violet glow halo with crisp glossy white glass thumb + Moon icon.
 */
@Composable
fun GlassThemeToggle(
    isDark: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val trackWidth = 104.dp
    val trackHeight = 52.dp
    val thumbSize = 44.dp
    val trackPadding = 4.dp

    val thumbOffset by animateDpAsState(
        targetValue = if (isDark) trackWidth - thumbSize - trackPadding else trackPadding,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_toggle_offset"
    )

    val glowColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFF9333EA) else Color(0xFFF59E0B),
        animationSpec = tween(350),
        label = "glass_toggle_glow"
    )

    val trackStart by animateColorAsState(
        targetValue = if (isDark) Color(0xFF1A162E) else Color(0xFFFEF3C7),
        animationSpec = tween(350),
        label = "glass_track_start"
    )
    val trackEnd by animateColorAsState(
        targetValue = if (isDark) Color(0xFF2D1B4E) else Color(0xFFFDE68A),
        animationSpec = tween(350),
        label = "glass_track_end"
    )

    val thumbIconTint by animateColorAsState(
        targetValue = if (isDark) Color(0xFFC084FC) else Color(0xFFD97706),
        animationSpec = tween(300),
        label = "glass_icon_tint"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isDark) Color(0x66C084FC) else Color(0x99FFFFFF),
        animationSpec = tween(300),
        label = "glass_border"
    )

    Box(
        modifier = modifier
            .width(trackWidth)
            .height(trackHeight)
            .shadow(
                elevation = 12.dp,
                shape = CircleShape,
                ambientColor = glowColor.copy(alpha = 0.45f),
                spotColor = glowColor.copy(alpha = 0.45f)
            )
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
            .border(1.2.dp, borderColor, CircleShape)
            .semantics {
                contentDescription = if (isDark) "Dark mode enabled" else "Light mode enabled"
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle(!isDark)
            }
            .testTag("glass_theme_toggle")
    ) {
        // Soft internal ambient glow beneath the active side of the track
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glowCenter = if (isDark) {
                Offset(size.width * 0.76f, size.height * 0.5f)
            } else {
                Offset(size.width * 0.24f, size.height * 0.5f)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.42f), Color.Transparent),
                    center = glowCenter,
                    radius = size.height * 0.95f
                ),
                radius = size.height * 0.95f,
                center = glowCenter
            )
        }

        // Background hint icons (Sun on left, Moon on right)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LightMode,
                contentDescription = null,
                tint = if (isDark) Color.White.copy(alpha = 0.35f) else Color(0xFFB45309).copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
            Icon(
                imageVector = Icons.Rounded.DarkMode,
                contentDescription = null,
                tint = if (isDark) Color(0xFFE9D5FF).copy(alpha = 0.35f) else Color(0xFF92400E).copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }

        // Sliding liquid-glass circular thumb
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(thumbSize)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = glowColor.copy(alpha = 0.55f),
                    spotColor = glowColor.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        if (isDark) {
                            listOf(Color(0xFFFFFFFF).copy(alpha = 0.28f), Color(0xFF3B1D6E).copy(alpha = 0.85f))
                        } else {
                            listOf(Color(0xFFFFFFFF), Color(0xFFFFFBEB).copy(alpha = 0.92f))
                        }
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.95f),
                            glowColor.copy(alpha = 0.35f)
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            // Glossy top specular bubble arc
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = if (isDark) 0.45f else 0.85f), Color.Transparent),
                        center = Offset(size.width * 0.36f, size.height * 0.24f),
                        radius = size.width * 0.45f
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.36f, size.height * 0.24f)
                )
            }

            Icon(
                imageVector = if (isDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = null,
                tint = thumbIconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
