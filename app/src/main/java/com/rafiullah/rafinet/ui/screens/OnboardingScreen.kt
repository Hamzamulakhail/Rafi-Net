package com.rafiullah.rafinet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.ui.design.AppButton
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.AuroraBackground
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val description: String,
    val icon: ImageVector,
    val accentColor: Color
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = RafiNetTheme.colors
    val primaryColor = MaterialTheme.colorScheme.primary

    val pages = listOf(
        OnboardingPage(
            title = "Multi-Protocol RafiNet Shield",
            subtitle = "SSH-over-TLS & WireGuard",
            description = "Tunnel ALL device traffic through your personal VPS servers using TLS 1.3 with custom SNI, WireGuard GoBackend, and high-performance proxies.",
            icon = Icons.Filled.Shield,
            accentColor = primaryColor
        ),
        OnboardingPage(
            title = "Dual-Layer Zero-Leak Kill Switch",
            subtitle = "True Packet Blackholing",
            description = "Never leak packets during Wi-Fi drops or network switches. System lockdown integration ensures zero unprotected bytes reach the physical interface.",
            icon = Icons.Filled.Security,
            accentColor = MaterialTheme.colorScheme.secondary
        ),
        OnboardingPage(
            title = "Ghost Privacy & Virtual GPS",
            subtitle = "Zero DNS / IPv6 Leaks",
            description = "In-tunnel DoH resolution and optional mock GPS matching your server exit node location automatically protect your true physical identity.",
            icon = Icons.Filled.LocationOn,
            accentColor = palette.statusProtected
        ),
        OnboardingPage(
            title = "Guided Setup Wizard",
            subtitle = "One-Tap Protection",
            description = "Enable your secure tunnel profile, grant background keepalive permissions, and prepare your device for encrypted browsing.",
            icon = Icons.Filled.CheckCircle,
            accentColor = primaryColor
        )
    )

    var currentPage by remember { mutableIntStateOf(0) }
    val page = pages[currentPage]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        AuroraBackground(connectedAccent = currentPage == pages.lastIndex)

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .navigationBarsPadding()
                .padding(AppDimensions.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with Skip button (slides 0..2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (currentPage < pages.lastIndex) {
                    TextButton(
                        onClick = onComplete,
                        modifier = Modifier.testTag("onboarding_skip_btn")
                    ) {
                        Text(
                            text = "Skip",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = AppTypography.body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }

            // Scrollable Center Content for 1.3x font scale safety
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(AppDimensions.touchTargetMin * 3)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppDimensions.touchTargetMin * 2 + AppSpacing.xxl)
                            .clip(CircleShape)
                            .background(page.accentColor.copy(alpha = 0.12f))
                            .border(AppSpacing.xs / 2, page.accentColor.copy(alpha = 0.35f), CircleShape)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(AppDimensions.touchTargetMin * 2)
                            .clip(CircleShape)
                            .background(palette.glassSurfaceStrong)
                            .border(AppSpacing.xs / 4, page.accentColor.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = page.accentColor,
                            modifier = Modifier.size(AppIconSize.feature)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.xl))

                Text(
                    text = page.subtitle.uppercase(),
                    style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                    color = page.accentColor,
                    letterSpacing = 1.6.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                Text(
                    text = page.title,
                    style = AppTypography.title.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(AppSpacing.md))

                Text(
                    text = page.description,
                    style = AppTypography.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = AppSpacing.sm)
                )

                if (currentPage == pages.lastIndex) {
                    Spacer(modifier = Modifier.height(AppSpacing.lg))
                    SetupChecklistCard()
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Pager Dots
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { index ->
                    val isSelected = index == currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = AppSpacing.xs)
                            .height(6.dp)
                            .width(if (isSelected) AppSpacing.xl else 6.dp)
                            .clip(RoundedCornerShape(AppSpacing.xs))
                            .background(
                                if (isSelected) page.accentColor else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            AppButton(
                text = if (currentPage == pages.lastIndex) "Activate RafiNet" else "Continue",
                onClick = {
                    if (currentPage < pages.lastIndex) {
                        currentPage++
                    } else {
                        onComplete()
                    }
                },
                icon = if (currentPage == pages.lastIndex) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_continue_btn")
            )
        }
    }
}

@Composable
private fun SetupChecklistCard() {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            ChecklistRow(text = "Android VpnService Tunnel Binding")
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            ChecklistRow(text = "Hardware KeyStore AES-256 GCM Storage")
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            ChecklistRow(text = "Dual-Layer Packet Blackhole Active")
        }
    }
}

@Composable
private fun ChecklistRow(text: String) {
    val protectedTint = RafiNetTheme.colors.statusProtected
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(AppIconSize.inline)
                .clip(CircleShape)
                .background(protectedTint.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = protectedTint,
                modifier = Modifier.size(AppSpacing.md)
            )
        }
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Text(
            text = text,
            style = AppTypography.label,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
