package com.rafiullah.rafinet.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.BuildConfig
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.components.GlassThemeToggle
import com.rafiullah.rafinet.ui.components.RafiNetWordmark
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppButton
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppSwitch
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.SettingsGroup
import com.rafiullah.rafinet.ui.design.SettingsRow
import com.rafiullah.rafinet.ui.theme.BrandBlue
import com.rafiullah.rafinet.ui.theme.BrandMint
import com.rafiullah.rafinet.ui.theme.BrandPink
import com.rafiullah.rafinet.ui.theme.BrandSky
import com.rafiullah.rafinet.ui.theme.BrandViolet
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val vpnStatus by viewModel.vpnStatus.collectAsState()
    val mockStatus by viewModel.mockLocationStatus.collectAsState()
    val isSyncingMock by viewModel.isSyncingMockLocation.collectAsState()
    val isLockdown by viewModel.isLockdownActive.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val isBatteryIgnored = viewModel.isBatteryOptimizationIgnored()
    val palette = RafiNetTheme.colors

    var showDevOptionsSheet by remember { mutableStateOf(false) }
    var showMockAppSheet by remember { mutableStateOf(false) }
    var showDnsPickerSheet by remember { mutableStateOf(false) }
    var customPrimaryDns by remember(settings.dnsServer) { mutableStateOf(settings.dnsServer) }
    var customSecondaryDns by remember(settings.secondaryDnsServer) { mutableStateOf(settings.secondaryDnsServer) }
    var checkLocationResult by remember { mutableStateOf<String?>(null) }
    var pendingLocationAction by remember { mutableStateOf<String?>(null) }

    val runCheckLocation = {
        viewModel.mockLocationManager.checkRealLocation { lat, lng, isMock, match, err ->
            checkLocationResult = if (err != null) {
                "Location Check Error: $err"
            } else {
                val targetDesc = if (mockStatus.isActive && mockStatus.latitude != 0.0) {
                    String.format(Locale.US, "\nTarget VPN GPS: %.4f, %.4f", mockStatus.latitude, mockStatus.longitude)
                } else ""
                val verdict = when {
                    isMock && match -> "MATCH"
                    isMock && !match -> "MOCK ACTIVE (Tap Sync)"
                    else -> "REAL DEVICE LOCATION"
                }
                String.format(
                    Locale.US,
                    "Fused Location: %.5f, %.5f%s\nMock: %s\nStatus: %s",
                    lat, lng, targetDesc, isMock, verdict
                )
            }
        }
    }

    val requiredLocationPermissions = remember {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val action = pendingLocationAction
        pendingLocationAction = null
        if (fineGranted) {
            viewModel.setLocationPermissionDenied(false)
            when (action) {
                "enable_gps" -> viewModel.updateGpsOverride(true)
                "check_location" -> runCheckLocation()
            }
        } else if (coarseGranted) {
            viewModel.setLocationPermissionDenied(false)
            checkLocationResult = "Enable Precise location in Android Settings."
        } else {
            viewModel.setLocationPermissionDenied(true)
            checkLocationResult = "Location permission is required for GPS override."
        }
    }

    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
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
            Spacer(modifier = Modifier.height(AppSpacing.md))

            Text(
                text = stringResource(R.string.nav_settings),
                style = AppTypography.title.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // Remote announcement banner (only shown when published by admin)
            if (settings.remoteAnnouncement.isNotBlank()) {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Campaign,
                            contentDescription = "Announcement",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = settings.remoteAnnouncement,
                            style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }

            // Notification Permission Inline Banner (only if denied)
            if (settings.notificationPermissionDenied) {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = palette.statusConnecting.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = palette.statusConnecting,
                            modifier = Modifier.size(AppIconSize.inline)
                        )
                        Text(
                            text = "Notifications disabled",
                            style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CompactSettingPill(
                            label = "Enable",
                            tint = palette.statusConnecting,
                            onClick = {
                                runCatching {
                                    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.lg))
            }

            // 1. Appearance — ONLY the glowing animated glass toggle (no duplicate buttons!)
            SettingsGroup(title = "Appearance") {
                SettingsRow(
                    title = "Theme",
                    subtitle = if (effectiveDark) "Midnight Aurora" else "Aurora Light",
                    icon = Icons.Outlined.DarkMode,
                    iconTint = BrandViolet,
                    trailingContent = {
                        GlassThemeToggle(
                            isDark = effectiveDark,
                            onToggle = { turnDark ->
                                viewModel.updateThemeMode(if (turnDark) ThemeMode.DARK else ThemeMode.LIGHT)
                            }
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 2. Tools
            SettingsGroup(title = "Tools") {
                SettingsRow(
                    title = "Tunnel Logs",
                    icon = Icons.Outlined.BugReport,
                    iconTint = BrandBlue,
                    showDividerBelow = true,
                    onClick = { viewModel.navigateTo(Screen.LOGS) },
                    modifier = Modifier.testTag("settings_logs_item")
                )
                SettingsRow(
                    title = "Split Tunneling",
                    icon = Icons.AutoMirrored.Outlined.AltRoute,
                    iconTint = BrandViolet,
                    onClick = { viewModel.navigateTo(Screen.SPLIT_TUNNEL) },
                    modifier = Modifier.testTag("settings_split_tunnel_item")
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 3. Privacy & Security
            SettingsGroup(title = "Privacy & Security") {
                SettingsRow(
                    title = stringResource(R.string.settings_kill_switch),
                    icon = Icons.Outlined.Security,
                    iconTint = BrandMint,
                    showDividerBelow = true,
                    trailingContent = {
                        AppSwitch(
                            checked = settings.killSwitchEnabled,
                            onCheckedChange = { viewModel.updateKillSwitch(it) }
                        )
                    }
                )

                SettingsRow(
                    title = "System Lockdown",
                    icon = Icons.Outlined.Shield,
                    iconTint = if (isLockdown) palette.statusProtected else palette.statusConnecting,
                    showDividerBelow = true,
                    onClick = { runCatching { context.startActivity(viewModel.getVpnSettingsIntent()) } },
                    trailingContent = {
                        if (!isLockdown) {
                            CompactSettingPill(
                                label = "Set up",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = { runCatching { context.startActivity(viewModel.getVpnSettingsIntent()) } }
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "On",
                                    style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.statusProtected
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "VPN Settings",
                                    tint = textSecondary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(AppIconSize.inline)
                                )
                            }
                        }
                    }
                )

                SettingsRow(
                    title = stringResource(R.string.settings_dns),
                    subtitle = "${settings.dnsProvider} · ${settings.dnsServer}",
                    icon = Icons.Outlined.Dns,
                    iconTint = BrandSky,
                    showDividerBelow = true,
                    onClick = { showDnsPickerSheet = true },
                    modifier = Modifier.testTag("settings_dns_provider_row"),
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(AppIconSize.inline)
                        )
                    }
                )

                SettingsRow(
                    title = stringResource(R.string.settings_ipv6),
                    icon = Icons.Outlined.Lock,
                    iconTint = BrandViolet,
                    showDividerBelow = true,
                    trailingContent = {
                        AppSwitch(
                            checked = settings.ipv6RouteEnabled,
                            onCheckedChange = { viewModel.updateIpv6Route(it) }
                        )
                    }
                )

                SettingsRow(
                    title = "GPS Override",
                    icon = Icons.Outlined.GpsFixed,
                    iconTint = BrandPink,
                    showDividerBelow = true,
                    trailingContent = {
                        AppSwitch(
                            checked = settings.overrideGpsLocation,
                            onCheckedChange = { turnOn ->
                                if (turnOn) {
                                    val isDev = viewModel.mockLocationManager.isDeveloperOptionsEnabled()
                                    val isAppSelected = viewModel.mockLocationManager.isMockLocationAppSelected()
                                    if (!isDev) {
                                        showDevOptionsSheet = true
                                    } else if (!isAppSelected) {
                                        showMockAppSheet = true
                                    } else if (!viewModel.mockLocationManager.hasFineLocationPermission()) {
                                        pendingLocationAction = "enable_gps"
                                        locationPermissionLauncher.launch(requiredLocationPermissions)
                                    } else {
                                        viewModel.updateGpsOverride(true)
                                    }
                                } else {
                                    viewModel.updateGpsOverride(false)
                                }
                            }
                        )
                    }
                )

                if (settings.overrideGpsLocation) {
                    val hasFinePerm = viewModel.mockLocationManager.hasFineLocationPermission()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 62.dp, end = 16.dp, bottom = 12.dp)
                    ) {
                        val lastErr = mockStatus.lastError
                        val (statusText, statusColor) = when {
                            !hasFinePerm -> "Precise location required" to palette.statusFailed
                            lastErr != null -> lastErr to palette.statusFailed
                            vpnStatus.state != VpnState.CONNECTED -> "Waiting for VPN" to palette.statusConnecting
                            isSyncingMock -> "Syncing location…" to palette.statusConnecting
                            mockStatus.isActive && mockStatus.latitude != 0.0 -> {
                                val place = listOfNotNull(
                                    mockStatus.city?.takeIf { it.isNotBlank() && it != "Unknown" },
                                    mockStatus.country?.takeIf { it.isNotBlank() && it != "UN" && it != "Unknown" }
                                ).joinToString(", ")
                                val label = place.ifBlank {
                                    String.format(Locale.US, "%.4f, %.4f", mockStatus.latitude, mockStatus.longitude)
                                }
                                "Active: $label" to palette.statusProtected
                            }
                            else -> "Tap Sync to match exit node" to palette.statusConnecting
                        }
                        Text(
                            text = statusText,
                            style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                            color = statusColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactSettingPill(
                                label = "Check",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("check_location_btn"),
                                onClick = {
                                    if (!viewModel.mockLocationManager.hasFineLocationPermission()) {
                                        pendingLocationAction = "check_location"
                                        locationPermissionLauncher.launch(requiredLocationPermissions)
                                    } else {
                                        runCheckLocation()
                                    }
                                }
                            )
                            if (vpnStatus.state == VpnState.CONNECTED) {
                                CompactSettingPill(
                                    label = if (isSyncingMock) "Syncing…" else "Sync",
                                    tint = palette.statusProtected,
                                    modifier = Modifier.testTag("sync_vpn_location_btn"),
                                    onClick = {
                                        if (!viewModel.mockLocationManager.hasFineLocationPermission()) {
                                            pendingLocationAction = "enable_gps"
                                            locationPermissionLauncher.launch(requiredLocationPermissions)
                                        } else {
                                            viewModel.syncMockLocationToExitNode()
                                        }
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(start = 62.dp)
                    )
                }

                SettingsRow(
                    title = "Battery Saver",
                    icon = Icons.Outlined.BatteryChargingFull,
                    iconTint = if (isBatteryIgnored) palette.statusProtected else palette.statusConnecting,
                    trailingContent = {
                        if (!isBatteryIgnored) {
                            CompactSettingPill(
                                label = "Allow",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = { runCatching { context.startActivity(viewModel.getBatteryOptimizationIntent()) } }
                            )
                        } else {
                            Text(
                                text = "Unrestricted",
                                style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.statusProtected
                            )
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 4. Minimal Software Update Card (no GitHub / admin fields!)
            UpdatesAndSyncSection(
                viewModel = viewModel,
                updateState = updateState,
                pillContent = { label, tint, onClick, mod ->
                    CompactSettingPill(label = label, tint = tint, onClick = onClick, modifier = mod)
                }
            )

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 5. Minimal About Footer Card
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    RafiNetWordmark(logoSize = AppIconSize.default, fontSize = 17)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))
            Spacer(modifier = Modifier.navigationBarsPadding().height(92.dp))
        }
    }

    // Developer Options Bottom Sheet
    if (showDevOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDevOptionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(AppSpacing.xl)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = palette.statusConnecting, modifier = Modifier.size(AppIconSize.feature))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text("Developer Options", style = AppTypography.heading, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Text("Enable Developer options to use GPS override.", style = AppTypography.body, color = textSecondary)
                Spacer(modifier = Modifier.height(AppSpacing.xl))
                AppButton(
                    text = "Open Settings",
                    onClick = {
                        showDevOptionsSheet = false
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS)) }
                    }
                )
            }
        }
    }

    // Select Mock Location App Bottom Sheet
    if (showMockAppSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMockAppSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(AppSpacing.xl)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.GpsFixed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(AppIconSize.feature))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text("Mock Location App", style = AppTypography.heading, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(AppSpacing.md))
                Text("Select RafiNet as mock location app in Developer settings.", style = AppTypography.body, color = textSecondary)
                Spacer(modifier = Modifier.height(AppSpacing.xl))
                AppButton(
                    text = "Open Developer Settings",
                    onClick = {
                        showMockAppSheet = false
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                    }
                )
            }
        }
    }

    // DNS Provider Picker Bottom Sheet
    if (showDnsPickerSheet) {
        val dnsOptions = listOf(
            Triple("Cloudflare", "1.1.1.1", "1.0.0.1"),
            Triple("Google", "8.8.8.8", "8.8.4.4"),
            Triple("Quad9", "9.9.9.9", "149.112.112.112"),
            Triple("DNS-over-HTTPS", "1.1.1.1", "1.0.0.1"),
            Triple("Custom", customPrimaryDns, customSecondaryDns)
        )
        var selectedOption by remember(settings.dnsProvider) { mutableStateOf(settings.dnsProvider) }

        ModalBottomSheet(
            onDismissRequest = { showDnsPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.xl)
                    .padding(bottom = AppSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.settings_dns),
                    style = AppTypography.heading,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))

                dnsOptions.forEach { (provider, primary, secondary) ->
                    val isSelected = selectedOption == provider
                    val subtitleText = when (provider) {
                        "DNS-over-HTTPS" -> "https://cloudflare-dns.com/dns-query"
                        "Custom" -> "Enter custom DNS IPs"
                        else -> "$primary, $secondary"
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else borderColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable {
                                selectedOption = provider
                                if (provider != "Custom") {
                                    viewModel.updateDnsProvider(provider, primary, secondary, remoteDns = true)
                                    showDnsPickerSheet = false
                                }
                            }
                            .testTag("dns_option_${provider.lowercase().replace("-", "_").replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = provider,
                                    style = AppTypography.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subtitleText,
                                    style = AppTypography.caption,
                                    color = textSecondary
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (selectedOption == "Custom") {
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    OutlinedTextField(
                        value = customPrimaryDns,
                        onValueChange = { customPrimaryDns = it },
                        label = { Text("Primary DNS") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dns_custom_primary_input")
                    )
                    OutlinedTextField(
                        value = customSecondaryDns,
                        onValueChange = { customSecondaryDns = it },
                        label = { Text("Secondary DNS") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dns_custom_secondary_input")
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    AppButton(
                        text = "Apply",
                        onClick = {
                            val p = customPrimaryDns.trim().ifBlank { "1.1.1.1" }
                            val s = customSecondaryDns.trim()
                            viewModel.updateDnsProvider("Custom", p, s, remoteDns = true)
                            showDnsPickerSheet = false
                        },
                        modifier = Modifier.testTag("dns_custom_apply_btn")
                    )
                }
            }
        }
    }

    if (checkLocationResult != null) {
        AlertDialog(
            onDismissRequest = { checkLocationResult = null },
            title = { Text("Location Check") },
            text = { Text(checkLocationResult ?: "", style = AppTypography.body) },
            confirmButton = {
                TextButton(onClick = { checkLocationResult = null }) {
                    Text("OK", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }
}

@Composable
private fun CompactSettingPill(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 34.dp)
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}
