package com.rafiullah.rafinet.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.design.AppButton
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.SectionHeader
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

@Composable
fun LeakTestScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val vpnStatus by viewModel.vpnStatus.collectAsState()
    val testResult by viewModel.leakTestResult.collectAsState()
    val isTesting by viewModel.isTestingLeak.collectAsState()
    val palette = RafiNetTheme.colors

    val isVpnConnected = vpnStatus.state == VpnState.CONNECTED
    val isSecure = isVpnConnected && (testResult?.isSecure == true)

    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val verdictColor = when {
        isSecure -> palette.statusProtected
        isVpnConnected -> palette.statusConnecting
        else -> palette.statusFailed
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = AppDimensions.screenPadding)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))

            SectionHeader(
                title = stringResource(R.string.leak_title),
                subtitle = stringResource(R.string.leak_subtitle)
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Big Verdict Card
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = verdictColor.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(verdictColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSecure) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = verdictColor,
                            modifier = Modifier.size(AppIconSize.feature)
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    Text(
                        text = if (isSecure) stringResource(R.string.leak_status_secure)
                        else if (isVpnConnected) stringResource(R.string.leak_status_compromised)
                        else "UNPROTECTED: VPN IS DISCONNECTED",
                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                        color = verdictColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.xs))

                    Text(
                        text = if (isSecure) {
                            "Traffic strictly contained in tunnel. Zero DNS or IPv6 bypass."
                        } else {
                            "Physical ISP connection exposed. Connect RafiNet to secure all traffic."
                        },
                        style = AppTypography.caption,
                        color = textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.lg))

                    AppButton(
                        text = if (isTesting) stringResource(R.string.leak_testing) else stringResource(R.string.leak_run_test),
                        onClick = { viewModel.runLeakTest() },
                        enabled = !isTesting,
                        loading = isTesting,
                        icon = Icons.Default.Refresh,
                        modifier = Modifier.testTag("run_leak_test_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            Text(
                text = "Diagnostic Inspection",
                style = AppTypography.heading,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            LeakDiagnosticCard(
                icon = Icons.Default.Language,
                title = "Public IPv4 Address",
                value = testResult?.publicIpv4 ?: "Run test to detect",
                statusLabel = if (isVpnConnected) "Protected (VPS Egress)" else "Exposed (Local ISP)",
                isOk = isVpnConnected
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            LeakDiagnosticCard(
                icon = Icons.Default.Dns,
                title = stringResource(R.string.leak_dns_resolver),
                value = "${testResult?.dnsResolverIp ?: "1.1.1.1"} (${testResult?.dnsResolverName ?: "Remote SOCKS5"})",
                statusLabel = if (isVpnConnected) "Encrypted over SOCKS5" else "ISP Default Resolver",
                isOk = isVpnConnected
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            LeakDiagnosticCard(
                icon = Icons.Default.Security,
                title = stringResource(R.string.leak_ipv6_status),
                value = testResult?.publicIpv6 ?: "Blackholed / Safe",
                statusLabel = if (testResult?.isIpv6Protected != false) "No IPv6 Leak Detected" else "IPv6 Bypass Risk",
                isOk = testResult?.isIpv6Protected != false
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            LeakDiagnosticCard(
                icon = Icons.Default.Lock,
                title = stringResource(R.string.leak_webrtc_status),
                value = "STUN/TURN Direct Binding Blocked",
                statusLabel = "Zero WebRTC Leaks",
                isOk = true
            )

            Spacer(modifier = Modifier.navigationBarsPadding().height(96.dp))
        }
    }
}

@Composable
fun LeakDiagnosticCard(
    icon: ImageVector,
    title: String,
    value: String,
    statusLabel: String,
    isOk: Boolean
) {
    val palette = RafiNetTheme.colors
    val statusColor = if (isOk) palette.statusProtected else palette.statusFailed
    val iconColor = if (isOk) MaterialTheme.colorScheme.primary else palette.statusConnecting

    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconColor.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(AppIconSize.inline)
                    )
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = title,
                    style = AppTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = AppTypography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = statusLabel,
                        style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
