package com.rafiullah.rafinet.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

/**
 * Shared Aurora Canvas Background
 * Renders Aurora Light (#F6F8FF + 4 soft blurred colour blobs: Sky, Lilac, Mint, Rose)
 * or Midnight Aurora Dark independently across all Android API levels (24–36).
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    connectedAccent: Boolean = false
) {
    val palette = RafiNetTheme.colors
    val transition = rememberInfiniteTransition(label = "aurora_bg")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_drift"
    )

    val topBlobColor by animateColorAsState(
        targetValue = if (connectedAccent) palette.auroraBlobMint else palette.auroraBlobSky,
        animationSpec = tween(700),
        label = "aurora_blob_top"
    )
    val midBlobColor by animateColorAsState(
        targetValue = if (connectedAccent) palette.auroraBlobSky else palette.auroraBlobLilac,
        animationSpec = tween(700),
        label = "aurora_blob_mid"
    )

    val blobAlpha = palette.auroraBlobAlpha

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.auroraBaseTop, palette.auroraBaseBottom)
                )
            )
    ) {
        val w = size.width
        val h = size.height
        val baseRadius = maxOf(w, h) * 0.56f

        // 1. Top-start Sky / Mint Aurora
        val c1 = Offset(w * (0.14f + 0.05f * drift), h * (0.10f + 0.04f * drift))
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to topBlobColor.copy(alpha = blobAlpha),
                    0.48f to topBlobColor.copy(alpha = blobAlpha * 0.42f),
                    1.0f to Color.Transparent
                ),
                center = c1,
                radius = baseRadius
            ),
            radius = baseRadius,
            center = c1
        )

        // 2. Center-end Lilac / Sky Aurora
        val c2 = Offset(w * (0.88f - 0.05f * drift), h * (0.38f + 0.04f * drift))
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to midBlobColor.copy(alpha = blobAlpha * 0.95f),
                    0.50f to midBlobColor.copy(alpha = blobAlpha * 0.38f),
                    1.0f to Color.Transparent
                ),
                center = c2,
                radius = baseRadius * 1.05f
            ),
            radius = baseRadius * 1.05f,
            center = c2
        )

        // 3. Lower-start Mint / Sky Aurora
        val c3 = Offset(w * (0.16f + 0.04f * drift), h * (0.76f - 0.05f * drift))
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to palette.auroraBlobMint.copy(alpha = blobAlpha * 0.78f),
                    0.52f to palette.auroraBlobMint.copy(alpha = blobAlpha * 0.28f),
                    1.0f to Color.Transparent
                ),
                center = c3,
                radius = baseRadius * 0.92f
            ),
            radius = baseRadius * 0.92f,
            center = c3
        )

        // 4. Bottom-end soft Rose / Plum Aurora
        val c4 = Offset(w * (0.84f - 0.04f * drift), h * (0.90f - 0.03f * drift))
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to palette.auroraBlobRose.copy(alpha = blobAlpha * 0.72f),
                    0.52f to palette.auroraBlobRose.copy(alpha = blobAlpha * 0.24f),
                    1.0f to Color.Transparent
                ),
                center = c4,
                radius = baseRadius * 0.88f
            ),
            radius = baseRadius * 0.88f,
            center = c4
        )
    }
}

/**
 * Shared frosted glass card modifier backed by the active theme's glass tokens.
 */
@Composable
fun Modifier.auroraGlassCard(
    cornerRadius: Dp = AppDimensions.cardCornerRadius,
    elevated: Boolean = false
): Modifier {
    val palette = RafiNetTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val fill = if (elevated) palette.glassSurfaceStrong else palette.glassSurface
    return this
        .shadow(
            elevation = if (palette.isLight) 10.dp else 0.dp,
            shape = shape,
            ambientColor = palette.glassShadow,
            spotColor = palette.glassShadow
        )
        .clip(shape)
        .background(fill, shape)
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(palette.glassBorderTop, palette.glassBorderBottom)
            ),
            shape = shape
        )
}

/**
 * 1. AppCard
 * Standardized frosted card container with 20dp corner radius and consistent tokens
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = RafiNetTheme.colors.glassSurfaceStrong,
    borderColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(AppSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = RafiNetTheme.colors
    val shape = RoundedCornerShape(22.dp)
    val cardModifier = modifier
        .shadow(
            elevation = if (palette.isLight) 12.dp else 6.dp,
            shape = shape,
            ambientColor = palette.glassShadow,
            spotColor = palette.glassShadow
        )
        .clip(shape)
        .background(backgroundColor, shape)
        .then(
            if (borderColor != Color.Unspecified) {
                Modifier.border(1.dp, borderColor, shape)
            } else {
                Modifier.border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            palette.glassBorderTop,
                            palette.glassBorderBottom.copy(alpha = if (palette.isLight) 0.55f else 0.7f)
                        )
                    ),
                    shape = shape
                )
            }
        )
        .then(if (onClick != null) Modifier.bouncyClickable(onClick = onClick) else Modifier)
        .padding(contentPadding)

    Column(modifier = cardModifier) {
        content()
    }
}

/**
 * 2. SettingsGroup
 * Clean inset-grouped frosted card with subtle section label
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrEmpty()) {
            Text(
                text = title,
                style = AppTypography.caption.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp, bottom = 7.dp)
            )
        }
        AppCard(
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

/**
 * 3. SettingsRow
 * Reusable inset settings item with glossy rounded-square icon tile, clean spacing, and 48dp+ touch target
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    showDividerBelow: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .then(
                    if (onClick != null && enabled) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(),
                            onClick = onClick
                        )
                    } else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    iconTint.copy(alpha = 0.22f),
                                    iconTint.copy(alpha = 0.11f)
                                )
                            )
                        )
                        .border(0.75.dp, iconTint.copy(alpha = 0.24f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) iconTint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(13.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = AppTypography.label.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = AppTypography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                trailingContent()
            } else if (onClick != null) {
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(AppIconSize.inline)
                )
            }
        }
        if (showDividerBelow) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = if (icon != null) 60.dp else AppSpacing.lg)
            )
        }
    }
}

/**
 * 4. AppButton
 * Standardized 52dp height button with 20dp rounded corners
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    isOutlined: Boolean = false,
    buttonColor: Color? = null
) {
    val shape = RoundedCornerShape(AppDimensions.cardCornerRadius)

    if (isOutlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = modifier
                .fillMaxWidth()
                .height(AppDimensions.buttonHeight)
                .bouncyClickable(enabled = enabled && !loading, onClick = onClick),
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = buttonColor ?: MaterialTheme.colorScheme.primary
            ),
            contentPadding = PaddingValues(horizontal = AppSpacing.xl)
        ) {
            ButtonContent(text = text, icon = icon, loading = loading, textColor = buttonColor ?: MaterialTheme.colorScheme.primary)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled && !loading,
            modifier = modifier
                .fillMaxWidth()
                .height(AppDimensions.buttonHeight)
                .bouncyClickable(enabled = enabled && !loading, onClick = onClick),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor ?: MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = AppSpacing.xl)
        ) {
            ButtonContent(text = text, icon = icon, loading = loading, textColor = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun ButtonContent(
    text: String,
    icon: ImageVector?,
    loading: Boolean,
    textColor: Color
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(AppIconSize.default),
            color = textColor,
            strokeWidth = 2.dp
        )
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(AppIconSize.inline)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
            }
            Text(
                text = text,
                style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 5. AppSwitch
 * Proportionate Material 3 switch with accessible 48dp touch container
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minWidth = AppDimensions.touchTargetMin, minHeight = AppDimensions.touchTargetMin),
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

/**
 * 6. SectionHeader
 * Consistent section header style across screens with multi-line safety
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppTypography.title.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = AppTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!actionText.isNullOrEmpty() && onActionClick != null) {
            Spacer(modifier = Modifier.width(AppSpacing.md))
            Text(
                text = actionText,
                style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(AppSpacing.sm))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
            )
        }
    }
}

/**
 * 7. StatusChip
 * Interactive connection/security status chip backed by RafiNetTheme semantic colors
 */
@Composable
fun StatusChip(
    state: VpnState,
    modifier: Modifier = Modifier,
    customLabel: String? = null
) {
    val palette = RafiNetTheme.colors
    val (bgColor, contentColor, labelText) = when (state) {
        VpnState.CONNECTED -> Triple(palette.statusProtected.copy(alpha = 0.14f), palette.statusProtected, customLabel ?: "Protected")
        VpnState.CONNECTING -> Triple(palette.statusConnecting.copy(alpha = 0.14f), palette.statusConnecting, customLabel ?: "Connecting...")
        VpnState.RECONNECTING -> Triple(palette.statusConnecting.copy(alpha = 0.14f), palette.statusConnecting, customLabel ?: "Reconnecting")
        VpnState.KILL_SWITCH_ACTIVE -> Triple(palette.statusBlocked.copy(alpha = 0.14f), palette.statusBlocked, customLabel ?: "Kill Switch Active")
        VpnState.FAILED -> Triple(palette.statusFailed.copy(alpha = 0.14f), palette.statusFailed, customLabel ?: "Connection Failed")
        VpnState.DISCONNECTED -> Triple(palette.statusNeutral.copy(alpha = 0.12f), palette.statusNeutral, customLabel ?: "Not Protected")
    }

    val animatedBg by animateColorAsState(targetValue = bgColor, animationSpec = tween(300), label = "ChipBg")
    val animatedColor by animateColorAsState(targetValue = contentColor, animationSpec = tween(300), label = "ChipFg")

    Surface(
        modifier = modifier.defaultMinSize(minHeight = 32.dp),
        shape = RoundedCornerShape(16.dp),
        color = animatedBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, animatedColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(AppSpacing.sm)
                    .clip(CircleShape)
                    .background(animatedColor)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = labelText,
                style = AppTypography.label,
                color = animatedColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Gradient background modifier using the active theme's Aurora base colors
 */
@Composable
fun screenBackgroundModifier(): Modifier {
    val palette = RafiNetTheme.colors
    return Modifier.background(
        Brush.verticalGradient(
            listOf(palette.auroraBaseTop, palette.auroraBaseBottom)
        )
    )
}
