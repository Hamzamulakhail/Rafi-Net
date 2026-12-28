package com.rafiullah.rafinet.ui.screens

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
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.core.location.OemBatteryHelper
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.design.AppButton
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.SectionHeader
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun SelfCheckScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = RafiNetTheme.colors
    val settings by viewModel.settings.collectAsState()
    val isAlwaysOn by viewModel.isAlwaysOnActive.collectAsState()
    val isLockdown by viewModel.isLockdownActive.collectAsState()
    val isBatteryIgnored = viewModel.isBatteryOptimizationIgnored()

    val isKillSwitchPass = settings.killSwitchEnabled
    val isDnsPass = settings.remoteDnsOverSocks
    val isIpv6Pass = settings.ipv6RouteEnabled
    val isSystemPass = isAlwaysOn || isLockdown
    val isBatteryPass = isBatteryIgnored

    val overallPass = isKillSwitchPass && isDnsPass && isIpv6Pass && isSystemPass && isBatteryPass
    val verdictColor = if (overallPass) palette.statusProtected else palette.statusConnecting
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = AppDimensions.screenPadding)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))

            // Overall Verdict Banner
            AppCard(
                borderColor = verdictColor.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = verdictColor,
                        modifier = Modifier.size(AppDimensions.touchTargetMin)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (overallPass) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(AppIconSize.default)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (overallPass) "SYSTEM VERDICT: FULLY HARDENED" else "SYSTEM VERDICT: HARDENING RECOMMENDED",
                            style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                            color = verdictColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs / 2))
                        Text(
                            text = if (overallPass) "All zero-leak security checks passed. Tunnel is hardened."
                            else "Some background or system lockdown options require attention.",
                            style = AppTypography.caption,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            SectionHeader(
                title = "Hardening Self-Check Results",
                subtitle = "Zero-leak verdict and system verification"
            )

            // 1. In-App Kill Switch Check
            SelfCheckItemRow(
                icon = Icons.Default.Security,
                title = "In-App Blackhole Kill Switch",
                subtitle = "Captures 0.0.0.0/0 and drops non-tunnel packets",
                isPass = isKillSwitchPass,
                statusText = if (isKillSwitchPass) "PASS (Active)" else "FAIL (Disabled in Settings)"
            )

            // 2. DNS Leak Protection
            SelfCheckItemRow(
                icon = Icons.Default.Dns,
                title = "Encrypted DNS Tunneling",
                subtitle = "Forces DoH / remote DNS through SOCKS5 tunnel",
                isPass = isDnsPass,
                statusText = if (isDnsPass) "PASS (Tunnel Forced)" else "WARNING (Standard)"
            )

            // 3. IPv6 Blackhole Check
            SelfCheckItemRow(
                icon = Icons.Default.Shield,
                title = "IPv6 Blackhole Leak Protection",
                subtitle = "Routes ::/0 or drops IPv6 outside the tunnel",
                isPass = isIpv6Pass,
                statusText = if (isIpv6Pass) "PASS (IPv6 Blocked)" else "FAIL (Exposed)"
            )

            // 4. System Always-On & Lockdown
            SelfCheckItemRow(
                icon = Icons.Default.Lock,
                title = "Android System Always-On & Lockdown",
                subtitle = "System-level block without active VPN",
                isPass = isSystemPass,
                statusText = when {
                    isLockdown -> "PASS (System Lockdown Active)"
                    isAlwaysOn -> "PASS (Always-On Active)"
                    else -> "WARNING (Not set in Settings)"
                }
            )

            // 5. OEM & Battery Optimization Check
            SelfCheckItemRow(
                icon = Icons.Default.BatteryAlert,
                title = "Battery Optimization Exemption",
                subtitle = "Prevents OEM killers (${OemBatteryHelper.getOemName()}) from terminating TUN service",
                isPass = isBatteryPass,
                statusText = if (isBatteryPass) "PASS (Unrestricted)" else "WARNING (Optimized)"
            )

            // 6. In-App Connection Test Harness
            var isTestingConnection by remember { mutableStateOf(false) }
            var testResultsText by remember { mutableStateOf<String?>(null) }
            val coroutineScope = rememberCoroutineScope()

            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(AppDimensions.touchTargetMin)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppIconSize.default)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "In-App Tunnel Connection Test",
                                style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Fetches 5 HTTPS probes through active tunnel",
                                style = AppTypography.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    AppButton(
                        text = if (isTestingConnection) "Testing..." else "Run 5x HTTPS Probe Test",
                        onClick = {
                            isTestingConnection = true
                            testResultsText = "Running 5 HTTPS probes..."
                            coroutineScope.launch {
                                val summary = withContext(Dispatchers.IO) {
                                    val logs = mutableListOf<String>()
                                    var passCount = 0
                                    var totalLatency = 0L
                                    for (i in 1..5) {
                                        val start = System.currentTimeMillis()
                                        try {
                                            val url = URL("https://1.1.1.1/cdn-cgi/trace")
                                            val conn = url.openConnection() as HttpURLConnection
                                            conn.connectTimeout = 5000
                                            conn.readTimeout = 5000
                                            conn.requestMethod = "GET"
                                            val code = conn.responseCode
                                            val duration = System.currentTimeMillis() - start
                                            if (code in 200..299) {
                                                passCount++
                                                totalLatency += duration
                                                logs.add("Probe #$i: HTTP $code OK (${duration}ms)")
                                            } else {
                                                logs.add("Probe #$i: HTTP $code FAIL (${duration}ms)")
                                            }
                                            conn.disconnect()
                                        } catch (e: Exception) {
                                            logs.add("Probe #$i: EXCEPTION ${e.javaClass.simpleName}: ${e.message}")
                                        }
                                        delay(200)
                                    }
                                    val avgLatency = if (passCount > 0) totalLatency / passCount else 0
                                    "RESULT: $passCount/5 PROBES PASSED | Avg Latency: ${avgLatency}ms\n" + logs.joinToString("\n")
                                }
                                testResultsText = summary
                                isTestingConnection = false
                            }
                        },
                        enabled = !isTestingConnection,
                        loading = isTestingConnection,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("self_check_probe_btn")
                    )

                    if (testResultsText != null) {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = testResultsText!!,
                                style = AppTypography.code,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(AppSpacing.md)
                            )
                        }
                    }
                }
            }

            // Stacked Actions (prevents button text truncation at 1.3x font scale)
            if (!isBatteryPass) {
                AppButton(
                    text = "Fix Battery Settings",
                    onClick = {
                        try { context.startActivity(viewModel.getBatteryOptimizationIntent()) } catch (_: Exception) {}
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self_check_battery_btn")
                )
            }

            if (!isSystemPass) {
                AppButton(
                    text = "Android VPN Settings",
                    onClick = {
                        try { context.startActivity(viewModel.getVpnSettingsIntent()) } catch (_: Exception) {}
                    },
                    isOutlined = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self_check_vpn_btn")
                )
            }

            Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
        }
    }
}

@Composable
fun SelfCheckItemRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isPass: Boolean,
    statusText: String
) {
    val palette = RafiNetTheme.colors
    val statusColor = if (isPass) palette.statusProtected else palette.statusConnecting

    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.14f),
                modifier = Modifier.size(AppDimensions.touchTargetMin)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(AppIconSize.default)
                    )
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs / 2))
                Text(
                    text = subtitle,
                    style = AppTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = statusText,
                    style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

