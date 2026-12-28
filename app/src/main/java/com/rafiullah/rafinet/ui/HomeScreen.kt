package com.rafiullah.rafinet.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.core.vpn.RafiNetVpnService
import com.rafiullah.rafinet.ui.components.ProfileAvatar
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.home.HomeUiState
import com.rafiullah.rafinet.ui.home.ModernHomeContent
import com.rafiullah.rafinet.ui.theme.ProtocolHttpProxy
import com.rafiullah.rafinet.ui.theme.ProtocolSocks5
import com.rafiullah.rafinet.ui.theme.ProtocolSshTls
import com.rafiullah.rafinet.ui.theme.ProtocolWireGuard
import com.rafiullah.rafinet.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vpnStatus by viewModel.vpnStatus.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val publicIp by viewModel.publicIp.collectAsState()

    var showServerBottomSheet by remember { mutableStateOf(false) }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vpnStatus.state, vpnStatus.connectedAtElapsedRealtime) {
        if (vpnStatus.state == VpnState.CONNECTED && vpnStatus.connectedAtElapsedRealtime > 0L) {
            while (isActive) {
                val currentRealtime = android.os.SystemClock.elapsedRealtime()
                elapsedSeconds = ((currentRealtime - vpnStatus.connectedAtElapsedRealtime) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            RafiNetVpnService.start(context, activeProfile?.id)
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationPermissionState(asked = true, denied = !granted)
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPrepareLauncher.launch(prepareIntent)
        } else {
            RafiNetVpnService.start(context, activeProfile?.id)
        }
    }

    val hasServers = profiles.isNotEmpty()

    val onConnectToggle = {
        if (!hasServers || activeProfile == null) {
            viewModel.navigateTo(Screen.SERVERS)
        } else {
            when (vpnStatus.state) {
                VpnState.CONNECTED, VpnState.CONNECTING, VpnState.RECONNECTING, VpnState.KILL_SWITCH_ACTIVE -> {
                    RafiNetVpnService.stop(context)
                }
                VpnState.DISCONNECTED, VpnState.FAILED -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !settings.notificationPermissionAsked &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val prepareIntent = VpnService.prepare(context)
                        if (prepareIntent != null) {
                            vpnPrepareLauncher.launch(prepareIntent)
                        } else {
                            RafiNetVpnService.start(context, activeProfile?.id)
                        }
                    }
                }
            }
        }
    }

    val isProtected = vpnStatus.state == VpnState.CONNECTED

    val recentlyUsed = remember(profiles) {
        profiles.filter { it.lastConnectedTimestamp > 0L }
            .sortedByDescending { it.lastConnectedTimestamp }
            .take(4)
    }

    val homeState = HomeUiState(
        vpnState = vpnStatus.state,
        activeProfile = activeProfile,
        hasServers = hasServers,
        publicIp = publicIp,
        elapsedSeconds = elapsedSeconds,
        bytesUp = vpnStatus.stats.totalBytesUploaded,
        bytesDown = vpnStatus.stats.totalBytesDownloaded,
        recent = recentlyUsed
    )

    Box(modifier = modifier.fillMaxSize()) {
        ModernHomeContent(
            state = homeState,
            onConnectToggle = onConnectToggle,
            onOpenServerPicker = { showServerBottomSheet = true },
            onAddServer = { viewModel.openServerEditor(null) },
            onOpenLogs = { viewModel.navigateTo(Screen.LOGS) },
            onQuickConnect = { profile ->
                viewModel.selectProfile(profile)
                if (!isProtected) {
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent != null) {
                        vpnPrepareLauncher.launch(prepareIntent)
                    } else {
                        RafiNetVpnService.start(context, profile.id)
                    }
                }
            }
        )
    }

    if (showServerBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showServerBottomSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            scrimColor = Color.Black.copy(alpha = 0.55f)
        ) {
            ServerPickerSheetContent(
                profiles = profiles,
                activeProfile = activeProfile,
                onSelectProfile = { profile ->
                    viewModel.selectProfile(profile)
                    showServerBottomSheet = false
                },
                onToggleFavorite = { profile ->
                    viewModel.toggleFavorite(profile.id)
                }
            )
        }
    }
}

@Composable
fun ServerPickerSheetContent(
    profiles: List<ServerProfile>,
    activeProfile: ServerProfile?,
    onSelectProfile: (ServerProfile) -> Unit,
    onToggleFavorite: (ServerProfile) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }

    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    val filteredProfiles = remember(profiles, searchQuery, selectedTab) {
        profiles.filter { profile ->
            val matchesQuery = profile.name.contains(searchQuery, ignoreCase = true) ||
                profile.host.contains(searchQuery, ignoreCase = true)

            val matchesTab = when (selectedTab) {
                1 -> profile.isFavorite
                2 -> profile.protocol == TunnelProtocol.SSH_TLS
                3 -> profile.protocol == TunnelProtocol.WIREGUARD
                4 -> profile.protocol == TunnelProtocol.SOCKS5 || profile.protocol == TunnelProtocol.HTTP_PROXY
                else -> true
            }
            matchesQuery && matchesTab
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimensions.screenPadding, vertical = AppSpacing.sm)
    ) {
        Text(
            text = "Select Location",
            style = AppTypography.title,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(AppSpacing.sm))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search location or server profile…",
                    color = textSecondary,
                    style = AppTypography.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(AppIconSize.default)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(AppSpacing.lg),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = borderColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sheet_search_input")
        )

        Spacer(modifier = Modifier.height(AppSpacing.sm))

        val tabs = listOf("All", "Favorites", "SSH", "WireGuard", "Proxy")
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            indicator = { tabPositions ->
                if (selectedTab < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = MaterialTheme.colorScheme.primary,
                        height = 2.dp
                    )
                }
            },
            modifier = Modifier.padding(bottom = AppSpacing.md)
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            style = AppTypography.caption.copy(fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium),
                            color = if (selectedTab == index) MaterialTheme.colorScheme.primary else textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        if (profiles.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Dns,
                    contentDescription = null,
                    tint = textSecondary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = "No Servers Available",
                    style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = "Add or import your servers in the Servers tab first",
                    style = AppTypography.caption,
                    color = textSecondary
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(bottom = AppSpacing.lg)
            ) {
                if (profiles.size > 1) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(AppSpacing.md),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable {
                                    val fastest = profiles.minByOrNull { if (it.lastLatencyMs > 0) it.lastLatencyMs else 9999 }
                                    if (fastest != null) onSelectProfile(fastest)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppIconSize.default)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.md))
                                Column {
                                    Text(
                                        text = "Auto (Fastest Location)",
                                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Automatically selects lowest latency tunnel",
                                        style = AppTypography.caption,
                                        color = textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                items(filteredProfiles, key = { it.id }) { profile ->
                    val isSelected = profile.id == activeProfile?.id
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) else borderColor,
                        onClick = { onSelectProfile(profile) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(profile = profile, size = 44.dp)

                            Spacer(modifier = Modifier.width(AppSpacing.md))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val (protocolLabel, protocolColor) = when (profile.protocol) {
                                        TunnelProtocol.WIREGUARD -> "WireGuard" to ProtocolWireGuard
                                        TunnelProtocol.SSH_TLS -> "SSH-TLS" to ProtocolSshTls
                                        TunnelProtocol.SOCKS5 -> "SOCKS5" to ProtocolSocks5
                                        TunnelProtocol.HTTP_PROXY -> "HTTP Proxy" to ProtocolHttpProxy
                                        else -> "Proxy" to ProtocolHttpProxy
                                    }
                                    Text(
                                        text = protocolLabel,
                                        style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                                        color = protocolColor
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Text(
                                        text = if (profile.lastLatencyMs > 0) "${profile.lastLatencyMs} ms" else "--",
                                        style = AppTypography.caption,
                                        color = textSecondary
                                    )
                                }
                            }

                            IconButton(onClick = { onToggleFavorite(profile) }) {
                                Icon(
                                    imageVector = if (profile.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (profile.isFavorite) WarningAmber else textSecondary,
                                    modifier = Modifier.size(AppIconSize.inline)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
