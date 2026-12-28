package com.rafiullah.rafinet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.AuroraBackground
import com.rafiullah.rafinet.ui.screens.LeakTestScreen
import com.rafiullah.rafinet.ui.screens.LogsScreen
import com.rafiullah.rafinet.ui.screens.ServerEditorScreen
import com.rafiullah.rafinet.ui.screens.ServersScreen
import com.rafiullah.rafinet.ui.screens.SettingsScreen
import com.rafiullah.rafinet.ui.screens.SpeedTestScreen
import com.rafiullah.rafinet.ui.screens.SplitTunnelingScreen
import com.rafiullah.rafinet.ui.theme.DangerRed
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

private data class NavTabItem(
    val screen: Screen,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun MainAppScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentScreen by viewModel.currentScreen.collectAsState()
    val vpnStatus by viewModel.vpnStatus.collectAsState()

    BackHandler(enabled = currentScreen != Screen.HOME) {
        when (currentScreen) {
            Screen.SERVER_EDITOR -> viewModel.navigateTo(Screen.SERVERS)
            Screen.LOGS, Screen.SPLIT_TUNNEL -> viewModel.navigateTo(Screen.SETTINGS)
            else -> viewModel.navigateTo(Screen.HOME)
        }
    }

    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

    val showBottomBar = currentScreen != Screen.SERVER_EDITOR

    val mismatchParts = remember(vpnStatus.state, vpnStatus.errorMessage) {
        val msg = vpnStatus.errorMessage
        if (vpnStatus.state == VpnState.KILL_SWITCH_ACTIVE && msg != null && msg.startsWith("HOST_KEY_MISMATCH|")) {
            val tokens = msg.split("|", limit = 3)
            if (tokens.size == 3) tokens[1] to tokens[2] else null
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuroraBackground(
            connectedAccent = vpnStatus.state == VpnState.CONNECTED
        )

        // Shared screen container applies statusBars + displayCutout insets once at the root
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(topSafeInsets)
        ) {
            Crossfade(
                targetState = currentScreen,
                label = "ScreenTransition"
            ) { screen ->
                when (screen) {
                    Screen.HOME -> HomeScreen(viewModel = viewModel)
                    Screen.SERVERS -> ServersScreen(viewModel = viewModel)
                    Screen.SPEED_TEST -> SpeedTestScreen(viewModel = viewModel)
                    Screen.LEAK_TEST -> LeakTestScreen(viewModel = viewModel)
                    Screen.SETTINGS -> SettingsScreen(viewModel = viewModel)
                    Screen.SPLIT_TUNNEL -> SplitTunnelingScreen(viewModel = viewModel)
                    Screen.LOGS -> LogsScreen(viewModel = viewModel)
                    Screen.SERVER_EDITOR -> ServerEditorScreen(viewModel = viewModel)
                }
            }
        }

        if (showBottomBar) {
            FloatingGlassNavBar(
                currentScreen = currentScreen,
                onSelectScreen = { target -> viewModel.navigateTo(target) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        val mismatchProfile = vpnStatus.activeProfile
        if (mismatchParts != null && mismatchProfile != null) {
            HostKeyMismatchOverlay(
                profile = mismatchProfile,
                expectedFingerprint = mismatchParts.first,
                actualFingerprint = mismatchParts.second,
                onTrustNewKey = {
                    viewModel.trustNewHostKey(context, mismatchProfile, mismatchParts.second)
                },
                onCancel = {
                    viewModel.cancelHostKeyMismatch(context)
                }
            )
        }
    }
}

@Composable
private fun FloatingGlassNavBar(
    currentScreen: Screen,
    onSelectScreen: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val palette = RafiNetTheme.colors

    val navItems = remember {
        listOf(
            NavTabItem(Screen.HOME, R.string.nav_home, Icons.Default.Security, "nav_tab_home"),
            NavTabItem(Screen.SERVERS, R.string.nav_servers, Icons.Default.Dns, "nav_tab_servers"),
            NavTabItem(Screen.SPEED_TEST, R.string.nav_speed_test, Icons.Default.Speed, "nav_tab_speed_test"),
            NavTabItem(Screen.LEAK_TEST, R.string.nav_leak_test, Icons.Default.NetworkCheck, "nav_tab_leak"),
            NavTabItem(Screen.SETTINGS, R.string.nav_settings, Icons.Default.Settings, "nav_tab_settings")
        )
    }

    val selectedIndex = when (currentScreen) {
        Screen.HOME -> 0
        Screen.SERVERS -> 1
        Screen.SPEED_TEST -> 2
        Screen.LEAK_TEST -> 3
        Screen.SETTINGS, Screen.SPLIT_TUNNEL, Screen.LOGS -> 4
        Screen.SERVER_EDITOR -> 1
    }

    val barShape = RoundedCornerShape(28.dp)
    val barBackground = palette.navBarSurface
    val borderBrush = Brush.linearGradient(
        listOf(palette.glassBorderTop, palette.glassBorderBottom)
    )
    val indicatorColor = palette.navBarIndicator

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(64.dp)
            .shadow(
                elevation = if (palette.isLight) 14.dp else 10.dp,
                shape = barShape,
                ambientColor = palette.navBarShadow,
                spotColor = palette.navBarShadow
            )
            .clip(barShape)
            .background(barBackground)
            .border(1.dp, borderBrush, barShape)
            .testTag("main_bottom_nav")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val cellWidth = maxWidth / navItems.size
            val indicatorOffset by animateDpAsState(
                targetValue = cellWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "FloatingNavIndicatorOffset"
            )

            // Selected pill indicator bounded strictly inside its equal-weight cell
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = indicatorOffset)
                    .width(cellWidth)
                    .fillMaxHeight()
                    .padding(2.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(indicatorColor)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                navItems.forEachIndexed { index, item ->
                    val isSelected = index == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(200),
                        label = "NavItemTint"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                if (!isSelected || currentScreen != item.screen) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectScreen(item.screen)
                                }
                            }
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = stringResource(item.labelRes),
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(item.labelRes),
                            style = AppTypography.caption.copy(
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HostKeyMismatchOverlay(
    profile: ServerProfile,
    expectedFingerprint: String,
    actualFingerprint: String,
    onTrustNewKey: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = RafiNetTheme.colors
    val errorTint = palette.statusFailed
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
            .padding(AppDimensions.screenPadding)
            .testTag("host_key_mismatch_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, errorTint.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(errorTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = errorTint,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.md))

                Text(
                    text = stringResource(R.string.host_key_changed_title),
                    style = AppTypography.title,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                Text(
                    text = stringResource(R.string.host_key_changed_body, profile.name, profile.host),
                    style = AppTypography.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(AppSpacing.lg))

                FingerprintBlock(
                    label = stringResource(R.string.host_key_expected_label),
                    fingerprint = expectedFingerprint,
                    accent = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                FingerprintBlock(
                    label = stringResource(R.string.host_key_received_label),
                    fingerprint = actualFingerprint,
                    accent = errorTint
                )

                Spacer(modifier = Modifier.height(AppSpacing.xl))

                Button(
                    onClick = onTrustNewKey,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = errorTint,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(AppDimensions.cardCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimensions.buttonHeight)
                        .testTag("host_key_trust_btn")
                ) {
                    Text(
                        text = stringResource(R.string.host_key_trust_new),
                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(AppDimensions.cardCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimensions.buttonHeight)
                        .testTag("host_key_cancel_btn")
                ) {
                    Text(
                        text = stringResource(R.string.host_key_cancel),
                        style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun FingerprintBlock(
    label: String,
    fingerprint: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Text(
                text = label,
                style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = fingerprint,
                style = AppTypography.code,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
