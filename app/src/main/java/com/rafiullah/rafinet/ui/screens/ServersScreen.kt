package com.rafiullah.rafinet.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.core.security.QrCodeHelper
import com.rafiullah.rafinet.core.vpn.RafiNetVpnService
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.design.*
import com.rafiullah.rafinet.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profiles by viewModel.profiles.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val vpnStatus by viewModel.vpnStatus.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showImportExportSheet by remember { mutableStateOf(false) }
    var showBulkImportDialog by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showQrDialogProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var showScanQrDialog by remember { mutableStateOf(false) }
    var showExportAllDialog by remember { mutableStateOf(false) }
    var includeSecretsInExport by remember { mutableStateOf(false) }
    
    var bulkText by remember { mutableStateOf("") }
    var subUrl by remember { mutableStateOf("") }
    var manualQrInput by remember { mutableStateOf("") }

    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isVpnConnected = vpnStatus.state == VpnState.CONNECTED

    // System File Picker for Import (ACTION_OPEN_DOCUMENT)
    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val imported = viewModel.importProfileFromUri(context, uri)
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (imported != null) "Successfully imported: ${imported.name}" else "Failed to parse file configuration"
                )
            }
        }
    }

    // System Document Creator for Export (ACTION_CREATE_DOCUMENT)
    val createFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null && pendingExportContent != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(pendingExportContent!!.toByteArray(Charsets.UTF_8))
                }
                scope.launch { snackbarHostState.showSnackbar("Configuration exported successfully") }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Failed to export: ${e.message}") }
            } finally {
                pendingExportContent = null
            }
        }
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            RafiNetVpnService.start(context, activeProfile?.id)
        }
    }

    val filteredProfiles = remember(profiles, searchQuery, selectedTab) {
        profiles.filter { profile ->
            val matchesQuery = profile.name.contains(searchQuery, ignoreCase = true) ||
                    profile.host.contains(searchQuery, ignoreCase = true) ||
                    false

            val matchesTab = when (selectedTab) {
                1 -> profile.isFavorite
                2 -> profile.protocol == TunnelProtocol.SSH_TLS || profile.protocol == TunnelProtocol.SSH_SOCKS
                3 -> profile.protocol == TunnelProtocol.WIREGUARD
                4 -> profile.protocol == TunnelProtocol.V2RAY
                5 -> profile.protocol == TunnelProtocol.SOCKS5 ||
                    profile.protocol == TunnelProtocol.SOCKS4 ||
                    profile.protocol == TunnelProtocol.HTTP_PROXY ||
                    profile.protocol == TunnelProtocol.HTTPS_PROXY ||
                    profile.protocol == TunnelProtocol.HTTP_CONNECT
                else -> true
            }
            matchesQuery && matchesTab
        }
    }

    val palette = RafiNetTheme.colors
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showImportExportSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
                    .testTag("add_server_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add / Import Server")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = AppDimensions.screenPadding)
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.servers_title),
                    style = AppTypography.title.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.glassSurfaceStrong,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { viewModel.pingAllProfiles() }
                        .testTag("ping_all_servers_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
                    ) {
                        Icon(
                            Icons.Default.FlashOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppIconSize.inline)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = stringResource(R.string.servers_test_all_latency),
                            style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Frosted Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search servers…",
                        color = textSecondary,
                        style = AppTypography.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppIconSize.default)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(AppSpacing.lg),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.glassSurfaceStrong,
                    unfocusedContainerColor = palette.glassSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = palette.glassBorderBottom
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_search_input")
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Horizontal Scrollable Protocol Filter Pills (safe at 1.3x font scale & RTL)
            val tabs = listOf("All", "Favorites", "SSH", "WireGuard", "V2Ray", "Proxy")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.md)
            ) {
                itemsIndexed(tabs) { index, title ->
                    val isTabSelected = selectedTab == index
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isTabSelected) MaterialTheme.colorScheme.primary else palette.glassSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isTabSelected) MaterialTheme.colorScheme.primary else palette.glassBorderBottom
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedTab = index }
                            .testTag("server_filter_${title.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                        ) {
                            Text(
                                text = title,
                                style = AppTypography.caption.copy(
                                    fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isTabSelected) MaterialTheme.colorScheme.onPrimary else textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (profiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = AppSpacing.xxl),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(AppDimensions.screenPadding)
                    ) {
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "No Servers Yet",
                            style = AppTypography.heading,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = "Add or import a server to get started.",
                            style = AppTypography.caption,
                            color = textSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.lg))
                        Button(
                            onClick = { showImportExportSheet = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(AppSpacing.md),
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .testTag("servers_add_first_server_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(AppIconSize.inline)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text(
                                text = "Add your first server",
                                style = AppTypography.caption.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            } else {
                // Server Profile List
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    contentPadding = PaddingValues(bottom = 160.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                ) {
                    items(filteredProfiles, key = { it.id }) { profile ->
                        val isSelected = profile.id == activeProfile?.id
                        var showCardMenu by remember { mutableStateOf(false) }

                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isLight) 0.08f else 0.14f)
                        } else {
                            palette.glassSurfaceStrong
                        },
                        borderColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else Color.Unspecified,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        onClick = {
                            viewModel.selectProfile(profile)
                            if (!isVpnConnected) {
                                val prepareIntent = VpnService.prepare(context)
                                if (prepareIntent != null) {
                                    vpnPrepareLauncher.launch(prepareIntent)
                                } else {
                                    RafiNetVpnService.start(context, profile.id)
                                }
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.rafiullah.rafinet.ui.components.ProfileAvatar(profile = profile, size = 46.dp)

                            Spacer(modifier = Modifier.width(AppSpacing.md))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = profile.name,
                                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (profile.isOfficial) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = "Official",
                                                style = AppTypography.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val (protocolLabel, protocolColor) = when (profile.protocol) {
                                        TunnelProtocol.WIREGUARD -> "WireGuard" to ProtocolWireGuard
                                        TunnelProtocol.SSH_TLS -> "SSH-TLS" to ProtocolSshTls
                                        TunnelProtocol.SSH_SOCKS -> "SSH" to ProtocolSshTls
                                        TunnelProtocol.V2RAY -> when (profile.v2rayType.uppercase()) {
                                            "VLESS" -> "VLESS"
                                            "TROJAN" -> "Trojan"
                                            "SHADOWSOCKS", "SS" -> "SS"
                                            else -> "VMess"
                                        } to ProtocolV2Ray
                                        TunnelProtocol.SOCKS5 -> "SOCKS5" to ProtocolSocks5
                                        TunnelProtocol.SOCKS4 -> "SOCKS4" to ProtocolSocks5
                                        TunnelProtocol.HTTPS_PROXY -> "HTTPS" to ProtocolHttpProxy
                                        TunnelProtocol.HTTP_CONNECT -> "CONNECT" to ProtocolHttpProxy
                                        TunnelProtocol.HTTP_PROXY -> "HTTP Proxy" to ProtocolHttpProxy
                                    }
                                    Text(
                                        text = protocolLabel,
                                        style = AppTypography.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = protocolColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(protocolColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    profile.lastLatencyMs in 1..120 -> palette.statusProtected
                                                    profile.lastLatencyMs > 120 -> palette.statusConnecting
                                                    else -> palette.statusNeutral.copy(alpha = 0.55f)
                                                }
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (profile.lastLatencyMs > 0) "${profile.lastLatencyMs} ms" else "Ready",
                                        style = AppTypography.caption,
                                        color = textSecondary
                                    )
                                }
                            }

                            IconButton(onClick = { viewModel.toggleFavorite(profile.id) }) {
                                Icon(
                                    imageVector = if (profile.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (profile.isFavorite) palette.statusConnecting else textSecondary,
                                    modifier = Modifier.size(AppIconSize.inline)
                                )
                            }

                            if (!profile.isOfficial) {
                                IconButton(
                                    onClick = { viewModel.openServerEditor(profile.id) },
                                    modifier = Modifier.testTag("edit_server_${profile.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Profile",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(AppIconSize.inline)
                                    )
                                }
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("official_lock_${profile.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Official read-only server",
                                        tint = textSecondary.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Box {
                                IconButton(onClick = { showCardMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More Options",
                                        tint = textSecondary,
                                        modifier = Modifier.size(AppIconSize.inline)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showCardMenu,
                                    onDismissRequest = { showCardMenu = false },
                                    containerColor = surfaceColor
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Show QR Code") },
                                        leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = {
                                            showCardMenu = false
                                            showQrDialogProfile = profile
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy Link (rafinet://)") },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = {
                                            showCardMenu = false
                                            val uri = QrCodeHelper.profileToUri(profile)
                                            clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(uri))
                                            scope.launch { snackbarHostState.showSnackbar("Configuration link copied") }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share Profile") },
                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = {
                                            showCardMenu = false
                                            val uri = QrCodeHelper.profileToUri(profile)
                                            val sendIntent = Intent().apply {
                                                action = Intent.ACTION_SEND
                                                putExtra(Intent.EXTRA_TEXT, uri)
                                                type = "text/plain"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share ${profile.name}"))
                                        }
                                    )
                                    if (profile.protocol == TunnelProtocol.WIREGUARD) {
                                        DropdownMenuItem(
                                            text = { Text("Export as WireGuard .conf") },
                                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                            onClick = {
                                                showCardMenu = false
                                                pendingExportContent = viewModel.exportWireGuardConf(profile)
                                                createFileLauncher.launch("${profile.name.replace(" ", "_")}.conf")
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Export as .json") },
                                        leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = {
                                            showCardMenu = false
                                            pendingExportContent = QrCodeHelper.exportProfilesToJson(listOf(profile), includeSecrets = true)
                                            createFileLauncher.launch("${profile.name.replace(" ", "_")}.json")
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
        }
    }

    // Import / Export Bottom Sheet
    if (showImportExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showImportExportSheet = false },
            containerColor = surfaceColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimensions.screenPadding)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Text(
                    text = "Server Import & Export",
                    style = AppTypography.heading,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Add, import, or backup server configurations",
                    style = AppTypography.body,
                    color = textSecondary
                )

                Spacer(modifier = Modifier.height(AppSpacing.xs))

                // 1. Manual Add
                ImportOptionRow(
                    icon = Icons.Default.Add,
                    title = "Manual Server Editor",
                    subtitle = "Create or configure custom profile parameters",
                    onClick = {
                        showImportExportSheet = false
                        viewModel.openServerEditor(null)
                    }
                )

                // 2. Paste from Clipboard
                ImportOptionRow(
                    icon = Icons.Default.ContentPaste,
                    title = "Paste from Clipboard",
                    subtitle = "Auto-detect rafinet://, WireGuard .conf, or proxy URI",
                    onClick = {
                        showImportExportSheet = false
                        val clipText = clipboardManager.getText()?.text ?: ""
                        if (clipText.isNotBlank()) {
                            val imported = viewModel.importProfileFromString(clipText)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (imported != null) "Successfully imported: ${imported.name}" else "Failed to parse clipboard configuration"
                                )
                            }
                        } else {
                            scope.launch { snackbarHostState.showSnackbar("Clipboard is empty") }
                        }
                    }
                )

                // 3. Scan QR Code
                ImportOptionRow(
                    icon = Icons.Default.QrCodeScanner,
                    title = "Scan / Enter QR Code",
                    subtitle = "Decode config from QR payload or barcode string",
                    onClick = {
                        showImportExportSheet = false
                        showScanQrDialog = true
                    }
                )

                // 4. File Import
                ImportOptionRow(
                    icon = Icons.Default.UploadFile,
                    title = "Import from File",
                    subtitle = "Select .conf, .json, .txt, or backup file from storage",
                    onClick = {
                        showImportExportSheet = false
                        openFileLauncher.launch(arrayOf("*/*", "application/json", "text/plain"))
                    }
                )

                // 5. Bulk Import
                ImportOptionRow(
                    icon = Icons.Default.UploadFile,
                    title = "Bulk Import (Multiple Links)",
                    subtitle = "Paste several server links, one per line",
                    onClick = {
                        showImportExportSheet = false
                        showBulkImportDialog = true
                    }
                )

                // 6. Subscription URL
                ImportOptionRow(
                    icon = Icons.Default.QrCode,
                    title = "Subscription URL Import",
                    subtitle = "Fetch remote server list via secure HTTPS subscription",
                    onClick = {
                        showImportExportSheet = false
                        showSubscriptionDialog = true
                    }
                )

                // 7. Export All Profiles
                ImportOptionRow(
                    icon = Icons.Default.Download,
                    title = "Export All Profiles (.json)",
                    subtitle = "Backup your server profiles to local storage",
                    onClick = {
                        showImportExportSheet = false
                        showExportAllDialog = true
                    }
                )
            }
        }
    }

    // Export All Dialog (with credentials confirmation)
    if (showExportAllDialog) {
        AlertDialog(
            onDismissRequest = { showExportAllDialog = false },
            title = { Text("Export Profiles Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Export all ${profiles.size} server profiles as a JSON backup file.")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = AppSpacing.sm)
                    ) {
                        Checkbox(
                            checked = includeSecretsInExport,
                            onCheckedChange = { includeSecretsInExport = it }
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = "Include passwords and private keys in backup",
                            style = AppTypography.caption
                        )
                    }
                    if (!includeSecretsInExport) {
                        Text(
                            text = "Safe mode: sensitive credentials will be omitted.",
                            style = AppTypography.caption,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExportAllDialog = false
                        pendingExportContent = viewModel.exportAllProfilesToJson(includeSecretsInExport)
                        createFileLauncher.launch("rafinet_backup.json")
                    }
                ) {
                    Text("Export", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Show QR Code Dialog
    showQrDialogProfile?.let { profile ->
        val uri = QrCodeHelper.profileToUri(profile)
        val qrBitmap = remember(profile) { QrCodeHelper.generateQrBitmap(uri, 512) }

        AlertDialog(
            onDismissRequest = { showQrDialogProfile = null },
            title = { Text(profile.name) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier
                                .size(240.dp)
                                .clip(RoundedCornerShape(AppSpacing.md))
                                .border(1.dp, borderColor, RoundedCornerShape(AppSpacing.md))
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        text = "Scan this code with another device running RafiNet",
                        style = AppTypography.caption,
                        color = textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialogProfile = null }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    // Scan / Enter QR Dialog
    if (showScanQrDialog) {
        AlertDialog(
            onDismissRequest = { showScanQrDialog = false },
            title = { Text("Import via QR / Raw Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Paste decoded QR content, URI or configuration payload:", style = AppTypography.caption)
                    OutlinedTextField(
                        value = manualQrInput,
                        onValueChange = { manualQrInput = it },
                        placeholder = { Text("rafinet://..., stunnel://..., or WireGuard conf") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val imported = viewModel.importProfileFromString(manualQrInput)
                        showScanQrDialog = false
                        manualQrInput = ""
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (imported != null) "Successfully imported: ${imported.name}" else "Failed to parse QR payload"
                            )
                        }
                    }
                ) {
                    Text("Import", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showScanQrDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Bulk Import Dialog
    if (showBulkImportDialog) {
        AlertDialog(
            onDismissRequest = { showBulkImportDialog = false },
            title = { Text("Bulk Import Profiles") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Paste multiple configuration links/URIs (one per line):", style = AppTypography.caption)
                    OutlinedTextField(
                        value = bulkText,
                        onValueChange = { bulkText = it },
                        placeholder = { Text("rafinet://...\nwireguard...\nsocks5://...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val count = viewModel.importBulkProfiles(bulkText)
                        showBulkImportDialog = false
                        bulkText = ""
                        scope.launch {
                            snackbarHostState.showSnackbar("Successfully imported $count servers")
                        }
                    }
                ) {
                    Text("Import", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkImportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Subscription Dialog
    if (showSubscriptionDialog) {
        AlertDialog(
            onDismissRequest = { showSubscriptionDialog = false },
            title = { Text("Subscription URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Enter HTTPS subscription endpoint URL:", style = AppTypography.caption)
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it },
                        placeholder = { Text("https://example.com/subscription.txt") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetUrl = subUrl
                        showSubscriptionDialog = false
                        scope.launch {
                            val res = viewModel.importSubscriptionFromUrl(targetUrl)
                            val msg = res.fold(
                                onSuccess = { count ->
                                    if (count > 0) "Imported $count servers from subscription"
                                    else "No supported profiles found at endpoint"
                                },
                                onFailure = { err -> "Subscription fetch failed: ${err.message}" }
                            )
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                ) {
                    Text("Fetch & Sync", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubscriptionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ImportOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(AppSpacing.md),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Surface(
                shape = RoundedCornerShape(AppSpacing.sm),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = AppTypography.body.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, style = AppTypography.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
