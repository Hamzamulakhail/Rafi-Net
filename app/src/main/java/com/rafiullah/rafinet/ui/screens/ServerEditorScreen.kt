package com.rafiullah.rafinet.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.tunnel.wireguard.WireGuardConfigHelper
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.design.*
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerEditorScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    val profiles by viewModel.profiles.collectAsState()
    val editingId by viewModel.editingProfileId.collectAsState()

    val existingProfile = remember(profiles, editingId) {
        profiles.firstOrNull { it.id == editingId }
    }
    val isOfficialReadOnly = existingProfile?.isOfficial == true

    // Two-Level Editor State
    var level1 by remember(existingProfile) {
        mutableStateOf(
            when (existingProfile?.protocol) {
                TunnelProtocol.WIREGUARD -> "WireGuard"
                TunnelProtocol.V2RAY -> "V2Ray"
                TunnelProtocol.SOCKS5, TunnelProtocol.SOCKS4, TunnelProtocol.HTTP_PROXY, TunnelProtocol.HTTPS_PROXY, TunnelProtocol.HTTP_CONNECT -> "Proxy"
                else -> "SSH"
            }
        )
    }

    var level2 by remember(existingProfile) {
        mutableStateOf(
            existingProfile?.let { p ->
                when (p.protocol) {
                    TunnelProtocol.WIREGUARD -> "Manual"
                    TunnelProtocol.V2RAY -> when (p.v2rayType.uppercase()) {
                        "VLESS" -> "VLESS"
                        "TROJAN" -> "Trojan"
                        "SHADOWSOCKS", "SS" -> "Shadowsocks"
                        else -> "VMess"
                    }
                    TunnelProtocol.SOCKS5 -> "SOCKS5"
                    TunnelProtocol.SOCKS4 -> "SOCKS4"
                    TunnelProtocol.HTTP_PROXY -> if (p.tlsEnabled) "HTTPS" else "HTTP"
                    TunnelProtocol.HTTPS_PROXY -> "HTTPS"
                    TunnelProtocol.HTTP_CONNECT -> "HTTP CONNECT"
                    TunnelProtocol.SSH_SOCKS -> "Direct SSH"
                    TunnelProtocol.SSH_TLS -> when {
                        !p.tlsEnabled -> "Direct SSH"
                        !p.customPayload.isNullOrBlank() -> "SSH + HTTP Payload"
                        p.sni.isNotBlank() -> "SSH + SNI"
                        else -> "SSH + SSL/TLS (Stunnel)"
                    }
                }
            } ?: when (level1) {
                "WireGuard" -> "Manual"
                "V2Ray" -> "VMess"
                "Proxy" -> "SOCKS5"
                else -> "SSH + SSL/TLS (Stunnel)"
            }
        )
    }

    var name by remember(existingProfile) { mutableStateOf(existingProfile?.name ?: "New Server") }
    var host by remember(existingProfile) { mutableStateOf(existingProfile?.host ?: "") }
    var port by remember(existingProfile) { mutableStateOf(existingProfile?.port?.toString() ?: "443") }
    var countryCode by remember(existingProfile) { mutableStateOf(existingProfile?.countryCode ?: "US") }
    val profileId = remember(existingProfile) { existingProfile?.id ?: UUID.randomUUID().toString() }

    // SSH fields
    var sshUser by remember(existingProfile) { mutableStateOf(existingProfile?.sshUser ?: "root") }
    var sshAuthType by remember(existingProfile) { mutableStateOf(existingProfile?.authType ?: AuthType.PASSWORD) }
    var password by remember(existingProfile) { mutableStateOf(existingProfile?.password ?: "") }
    var privateKey by remember(existingProfile) { mutableStateOf(existingProfile?.privateKey ?: "") }
    var privateKeyPassphrase by remember(existingProfile) { mutableStateOf(existingProfile?.privateKeyPassphrase ?: "") }
    var sni by remember(existingProfile) { mutableStateOf(existingProfile?.sni ?: "") }
    var alpn by remember(existingProfile) { mutableStateOf(existingProfile?.alpn ?: "") }

    // Payload & SNI Presets
    var payloadPreset by remember(existingProfile) { mutableStateOf("Standard GET") }
    var customPayload by remember(existingProfile) {
        mutableStateOf(
            existingProfile?.customPayload
                ?: "GET http://[host]:[port]/ HTTP/1.1[crlf]Host: [host][crlf]Connection: keep-alive[crlf][crlf]"
        )
    }

    // WireGuard fields
    var wgPrivateKey by remember(existingProfile) { mutableStateOf(existingProfile?.wgPrivateKey ?: "") }
    var wgPublicKey by remember(existingProfile) { mutableStateOf(existingProfile?.wgPublicKey ?: "") }
    var wgPeerEndpoint by remember(existingProfile) { mutableStateOf(existingProfile?.wgPeerEndpoint ?: "") }
    var wgInterfaceAddress by remember(existingProfile) { mutableStateOf(existingProfile?.wgInterfaceAddress ?: "10.0.0.2/32") }
    var wgInterfaceDns by remember(existingProfile) { mutableStateOf(existingProfile?.wgInterfaceDns ?: "1.1.1.1") }
    var wgConfText by remember { mutableStateOf("") }

    // Proxy fields
    var proxyUser by remember(existingProfile) { mutableStateOf(existingProfile?.proxyUsername ?: "") }
    var proxyPass by remember(existingProfile) { mutableStateOf(existingProfile?.proxyPassword ?: "") }

    // V2Ray fields
    var v2rayUuid by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayUuid ?: "") }
    var v2rayAlterId by remember(existingProfile) { mutableStateOf((existingProfile?.v2rayAlterId ?: 0).toString()) }
    var v2raySecurity by remember(existingProfile) { mutableStateOf(existingProfile?.v2raySecurity ?: "auto") }
    var v2rayNetwork by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayNetwork ?: "tcp") }
    var v2rayWsPath by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayWsPath ?: "") }
    var v2rayHostHeader by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayHostHeader ?: "") }
    var v2rayFingerprint by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayFingerprint ?: "") }
    var v2rayPublicKey by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayPublicKey ?: "") }
    var v2rayShortId by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayShortId ?: "") }
    var v2rayFlow by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayFlow ?: "") }
    var v2rayMethod by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayMethod ?: "aes-256-gcm") }
    var v2rayTls by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayTls ?: true) }
    var v2rayReality by remember(existingProfile) { mutableStateOf(existingProfile?.v2rayReality ?: false) }

    // Test Connection State
    var isTestingConnection by remember { mutableStateOf(false) }
    var testConnectionResult by remember { mutableStateOf<String?>(null) }

    var showLevel1Sheet by remember { mutableStateOf(false) }
    var showLevel2Sheet by remember { mutableStateOf(false) }
    var showPresetSheet by remember { mutableStateOf(false) }

    val palette = RafiNetTheme.colors
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    val presetsMap = mapOf(
        "Standard GET" to "GET http://[host]:[port]/ HTTP/1.1[crlf]Host: [host][crlf]Connection: keep-alive[crlf][crlf]",
        "CONNECT" to "CONNECT [host]:[port] HTTP/1.1[crlf]Host: [host][crlf]Proxy-Connection: Keep-Alive[crlf][crlf]",
        "WebSocket Upgrade" to "GET / HTTP/1.1[crlf]Host: [sni][crlf]Upgrade: websocket[crlf]Connection: Upgrade[crlf]User-Agent: [ua][crlf][crlf]",
        "Host-header" to "GET / HTTP/1.1[crlf]Host: [host][crlf]X-Online-Host: [host][crlf][crlf]",
        "Split payload" to "GET / HTTP/1.1[crlf]Host: [host][crlf][split]CONNECT [host]:[port] HTTP/1.1[crlf][crlf]",
        "Custom" to customPayload
    )

    val renderedLivePreview = remember(customPayload, host, port, sni) {
        customPayload
            .replace("[host]", host.ifBlank { "example.com" })
            .replace("[port]", port.ifBlank { "443" })
            .replace("[crlf]", "\r\n")
            .replace("[sni]", sni.ifBlank { "sni.example.com" })
            .replace("[ua]", "Mozilla/5.0 (Linux; Android 14)")
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = when {
                            isOfficialReadOnly -> "Official Server"
                            existingProfile != null -> "Edit Server Profile"
                            else -> "Add Server Profile"
                        },
                        style = AppTypography.heading
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateTo(Screen.SERVERS) },
                        modifier = Modifier.testTag("editor_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = textPrimary)
                    }
                },
                actions = {
                    if (existingProfile != null && !isOfficialReadOnly) {
                        IconButton(
                            onClick = {
                                viewModel.deleteProfile(existingProfile.id)
                                viewModel.navigateTo(Screen.SERVERS)
                            },
                            modifier = Modifier.testTag("editor_delete_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.statusFailed)
                        }
                    }
                    if (!isOfficialReadOnly) {
                        IconButton(
                            onClick = {
                                val p = port.trim().toIntOrNull() ?: 443
                                val finalProtocol = when (level1) {
                                    "WireGuard" -> TunnelProtocol.WIREGUARD
                                    "V2Ray" -> TunnelProtocol.V2RAY
                                    "Proxy" -> when (level2) {
                                        "SOCKS4" -> TunnelProtocol.SOCKS4
                                        "HTTPS" -> TunnelProtocol.HTTPS_PROXY
                                        "HTTP CONNECT" -> TunnelProtocol.HTTP_CONNECT
                                        "HTTP" -> TunnelProtocol.HTTP_PROXY
                                        else -> TunnelProtocol.SOCKS5
                                    }
                                    else -> if (level2 == "Direct SSH") TunnelProtocol.SSH_SOCKS else TunnelProtocol.SSH_TLS
                                }

                                val tlsEnabled = when (level1) {
                                    "SSH" -> level2 != "Direct SSH"
                                    "Proxy" -> level2 == "HTTPS"
                                    "V2Ray" -> v2rayTls || v2rayReality
                                    else -> false
                                }

                                val resolvedHost = host.trim().ifBlank { "127.0.0.1" }
                                val preservedFingerprint = if (existingProfile != null &&
                                    existingProfile.host == resolvedHost &&
                                    existingProfile.port == p
                                ) {
                                    existingProfile.sshHostKeyFingerprint
                                } else {
                                    null
                                }

                                val resolvedSni = when {
                                    level1 == "V2Ray" -> sni.trim()
                                    level1 == "SSH" && (
                                        level2.contains("SNI") ||
                                            level2.contains("SSL") ||
                                            level2.contains("Payload")
                                        ) -> sni.trim()
                                    else -> ""
                                }

                                val resolvedV2RayType = when (level2.uppercase()) {
                                    "VLESS" -> "VLESS"
                                    "TROJAN" -> "TROJAN"
                                    "SHADOWSOCKS" -> "SHADOWSOCKS"
                                    else -> "VMESS"
                                }

                                val profile = ServerProfile(
                                    id = profileId,
                                    name = name.trim().ifBlank { "Server $resolvedHost" },
                                    host = resolvedHost,
                                    port = p,
                                    protocol = finalProtocol,
                                    countryCode = countryCode,
                                    customIconPath = null,
                                    sshUser = sshUser.trim().ifBlank { "root" },
                                    authType = sshAuthType,
                                    password = if (sshAuthType == AuthType.PASSWORD) password.ifBlank { null } else null,
                                    privateKey = if (sshAuthType == AuthType.PRIVATE_KEY) privateKey.ifBlank { null } else null,
                                    privateKeyPassphrase = if (sshAuthType == AuthType.PRIVATE_KEY) privateKeyPassphrase.ifBlank { null } else null,
                                    tlsEnabled = tlsEnabled,
                                    sni = resolvedSni,
                                    alpn = alpn.trim(),
                                    customPayload = if (level1 == "SSH" && level2.contains("Payload")) customPayload.ifBlank { null } else null,
                                    wgPrivateKey = wgPrivateKey.trim().ifBlank { null },
                                    wgPublicKey = wgPublicKey.trim().ifBlank { null },
                                    wgPeerEndpoint = wgPeerEndpoint.trim().ifBlank { null },
                                    wgInterfaceAddress = wgInterfaceAddress.trim(),
                                    wgInterfaceDns = wgInterfaceDns.trim(),
                                    proxyUsername = proxyUser.trim().ifBlank { null },
                                    proxyPassword = proxyPass.ifBlank { null },
                                    proxyTlsEnabled = level1 == "Proxy" && level2 == "HTTPS",
                                    isFavorite = existingProfile?.isFavorite ?: false,
                                    sshHostKeyFingerprint = preservedFingerprint,
                                    isOfficial = false,
                                    v2rayType = resolvedV2RayType,
                                    v2rayUuid = v2rayUuid.trim().ifBlank { null },
                                    v2rayAlterId = v2rayAlterId.trim().toIntOrNull() ?: 0,
                                    v2raySecurity = v2raySecurity.trim().ifBlank { "auto" },
                                    v2rayNetwork = v2rayNetwork.trim().lowercase().ifBlank { "tcp" },
                                    v2rayWsPath = v2rayWsPath.trim(),
                                    v2rayHostHeader = v2rayHostHeader.trim(),
                                    v2rayFingerprint = v2rayFingerprint.trim(),
                                    v2rayPublicKey = v2rayPublicKey.trim(),
                                    v2rayShortId = v2rayShortId.trim(),
                                    v2rayFlow = v2rayFlow.trim(),
                                    v2rayMethod = v2rayMethod.trim().ifBlank { "aes-256-gcm" },
                                    v2rayTls = v2rayTls,
                                    v2rayReality = v2rayReality
                                )
                                viewModel.saveProfile(profile)
                                viewModel.navigateTo(Screen.SERVERS)
                            },
                            modifier = Modifier.testTag("editor_save_btn")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Save", tint = primaryColor)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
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
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .verticalScroll(rememberScrollState())
                    .padding(AppDimensions.screenPadding),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                if (isOfficialReadOnly) {
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = primaryColor.copy(alpha = 0.45f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = primaryColor)
                            Text(
                                text = "Official synced server — read only. It updates automatically.",
                                style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                                color = textPrimary
                            )
                        }
                    }
                }

                // Only official synced servers show a read-only circular avatar; personal servers have no photo upload.
                if (isOfficialReadOnly && existingProfile != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        com.rafiullah.rafinet.ui.components.ProfileAvatar(
                            profile = existingProfile,
                            size = 84.dp
                        )
                    }
                }

                // Protocol configuration card group
                SettingsGroup(title = "Protocol Configuration") {
                    SettingsRow(
                        title = "Level 1: Protocol Family",
                        subtitle = level1,
                        icon = Icons.Default.VpnKey,
                        iconTint = primaryColor,
                        showDividerBelow = true,
                        onClick = { if (!isOfficialReadOnly) showLevel1Sheet = true },
                        modifier = Modifier.testTag("level1_protocol_card"),
                        trailingContent = {
                            Text(
                                text = level1,
                                style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                                color = primaryColor,
                                modifier = Modifier.testTag("selected_level1_text")
                            )
                        }
                    )
                    SettingsRow(
                        title = "Level 2: Connection Type",
                        subtitle = level2,
                        icon = Icons.Default.Check,
                        iconTint = palette.statusProtected,
                        onClick = { if (!isOfficialReadOnly) showLevel2Sheet = true },
                        modifier = Modifier.testTag("level2_type_card"),
                        trailingContent = {
                            Text(
                                text = level2,
                                style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                                color = textPrimary,
                                modifier = Modifier.testTag("selected_level2_text")
                            )
                        }
                    )
                }

                // General Server Details card
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        Text(
                            text = "Server Details",
                            style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                            color = textPrimary
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (!isOfficialReadOnly) name = it },
                            readOnly = isOfficialReadOnly,
                            label = { Text("Profile Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            OutlinedTextField(
                                value = host,
                                onValueChange = { if (!isOfficialReadOnly) host = it },
                                readOnly = isOfficialReadOnly,
                                label = { Text("Host / IP Address") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(2f)
                                    .testTag("server_host_input")
                            )
                            OutlinedTextField(
                                value = port,
                                onValueChange = { if (!isOfficialReadOnly) port = it.filter { ch -> ch.isDigit() } },
                                readOnly = isOfficialReadOnly,
                                label = { Text("Port") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("server_port_input")
                            )
                        }
                    }
                }

                // Test Connection Action Card
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (host.isNotBlank() && !isTestingConnection) {
                            isTestingConnection = true
                            testConnectionResult = null
                            coroutineScope.launch(Dispatchers.IO) {
                                val targetPort = port.trim().toIntOrNull() ?: 443
                                val startMs = System.currentTimeMillis()
                                try {
                                    Socket().use { socket ->
                                        socket.connect(InetSocketAddress(host.trim(), targetPort), 3500)
                                    }
                                    val elapsed = System.currentTimeMillis() - startMs
                                    withContext(Dispatchers.Main) {
                                        testConnectionResult = "Connection SUCCESS (${elapsed}ms)"
                                        isTestingConnection = false
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        testConnectionResult = "Connection FAILED: ${e.message ?: "Timeout"}"
                                        isTestingConnection = false
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.NetworkCheck,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text("Test TCP Reachability", style = AppTypography.body.copy(fontWeight = FontWeight.Bold))
                        }
                        if (isTestingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }
                    testConnectionResult?.let { res ->
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = res,
                            style = AppTypography.caption,
                            color = if (res.startsWith("Connection SUCCESS")) palette.statusProtected else palette.statusFailed
                        )
                    }
                }

                // Conditional Fields based on Level 1 & Level 2
                when (level1) {
                    "SSH" -> {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                Text(
                                    text = "SSH Credentials",
                                    style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                                    color = textPrimary
                                )

                                // Auth Type Selector
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                ) {
                                    listOf(AuthType.PASSWORD to "Password", AuthType.PRIVATE_KEY to "Private Key").forEach { (auth, label) ->
                                        val selected = sshAuthType == auth
                                        FilterChip(
                                            selected = selected,
                                            onClick = { if (!isOfficialReadOnly) sshAuthType = auth },
                                            label = { Text(label) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = sshUser,
                                    onValueChange = { if (!isOfficialReadOnly) sshUser = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("SSH Username") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (sshAuthType == AuthType.PASSWORD) {
                                    OutlinedTextField(
                                        value = password,
                                        onValueChange = { if (!isOfficialReadOnly) password = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("SSH Password") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = privateKey,
                                        onValueChange = { if (!isOfficialReadOnly) privateKey = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("PEM Private Key") },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                    )
                                    OutlinedTextField(
                                        value = privateKeyPassphrase,
                                        onValueChange = { if (!isOfficialReadOnly) privateKeyPassphrase = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Key Passphrase (optional)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (level2.contains("SNI") || level2.contains("SSL") || level2.contains("Payload")) {
                                    OutlinedTextField(
                                        value = sni,
                                        onValueChange = { if (!isOfficialReadOnly) sni = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("SNI / Server Name (optional for IP)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sni_input_field")
                                    )
                                    OutlinedTextField(
                                        value = alpn,
                                        onValueChange = { if (!isOfficialReadOnly) alpn = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("ALPN (optional, leave empty for Stunnel)") },
                                        placeholder = { Text("e.g. h2, http/1.1") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        if (level2.contains("Payload")) {
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !isOfficialReadOnly) { showPresetSheet = true }
                                            .padding(vertical = AppSpacing.xs)
                                            .testTag("payload_preset_card"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Payload Preset", style = AppTypography.caption, color = textSecondary)
                                            Text(payloadPreset, style = AppTypography.body.copy(fontWeight = FontWeight.Bold), color = textPrimary)
                                        }
                                        Icon(Icons.Default.Refresh, contentDescription = "Pick preset", tint = primaryColor)
                                    }

                                    OutlinedTextField(
                                        value = customPayload,
                                        onValueChange = {
                                            if (!isOfficialReadOnly) {
                                                customPayload = it
                                                payloadPreset = "Custom"
                                            }
                                        },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("HTTP Payload / Injection String") },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .testTag("custom_payload_input")
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(AppSpacing.sm)) {
                                            Text(
                                                text = "Live Payload Preview",
                                                style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                                                color = primaryColor
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(text = renderedLivePreview, style = AppTypography.code, color = textPrimary)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Placeholders: [host], [port], [crlf], [sni], [ua], [split]",
                                            style = AppTypography.caption,
                                            color = textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isOfficialReadOnly) {
                                            TextButton(onClick = {
                                                customPayload = presetsMap[payloadPreset] ?: presetsMap["Standard GET"]!!
                                            }) {
                                                Text("Reset", style = AppTypography.caption, color = primaryColor)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "V2Ray" -> {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                Text(
                                    text = "$level2 Configuration",
                                    style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                                    color = textPrimary
                                )

                                OutlinedTextField(
                                    value = v2rayUuid,
                                    onValueChange = { if (!isOfficialReadOnly) v2rayUuid = it },
                                    readOnly = isOfficialReadOnly,
                                    label = {
                                        Text(
                                            if (level2 == "Trojan" || level2 == "Shadowsocks") "Password"
                                            else "UUID"
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("v2ray_uuid_input")
                                )

                                if (level2 == "VMess") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                    ) {
                                        OutlinedTextField(
                                            value = v2rayAlterId,
                                            onValueChange = { if (!isOfficialReadOnly) v2rayAlterId = it.filter(Char::isDigit) },
                                            readOnly = isOfficialReadOnly,
                                            label = { Text("AlterID") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = v2raySecurity,
                                            onValueChange = { if (!isOfficialReadOnly) v2raySecurity = it },
                                            readOnly = isOfficialReadOnly,
                                            label = { Text("Security") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                if (level2 == "Shadowsocks") {
                                    OutlinedTextField(
                                        value = v2rayMethod,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayMethod = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Cipher Method") },
                                        placeholder = { Text("aes-256-gcm, chacha20-ietf-poly1305") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Network Transport selector
                                Text("Network Transport", style = AppTypography.caption, color = textSecondary)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                ) {
                                    listOf("tcp", "ws", "grpc").forEach { net ->
                                        FilterChip(
                                            selected = v2rayNetwork.equals(net, ignoreCase = true),
                                            onClick = { if (!isOfficialReadOnly) v2rayNetwork = net },
                                            label = { Text(net.uppercase()) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                        )
                                    }
                                }

                                if (v2rayNetwork.equals("ws", ignoreCase = true) || v2rayNetwork.equals("grpc", ignoreCase = true)) {
                                    OutlinedTextField(
                                        value = v2rayWsPath,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayWsPath = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text(if (v2rayNetwork.equals("grpc", ignoreCase = true)) "gRPC Service Name" else "WebSocket Path") },
                                        placeholder = { Text(if (v2rayNetwork.equals("grpc", ignoreCase = true)) "grpc" else "/ws") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = v2rayHostHeader,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayHostHeader = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Host Header (optional)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // TLS & Reality switches
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("TLS Encryption", style = AppTypography.body)
                                    AppSwitch(
                                        checked = v2rayTls,
                                        onCheckedChange = { if (!isOfficialReadOnly) v2rayTls = it }
                                    )
                                }

                                if (level2 == "VLESS") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Reality (XTLS)", style = AppTypography.body)
                                        AppSwitch(
                                            checked = v2rayReality,
                                            onCheckedChange = {
                                                if (!isOfficialReadOnly) {
                                                    v2rayReality = it
                                                    if (it) v2rayTls = true
                                                }
                                            }
                                        )
                                    }
                                    OutlinedTextField(
                                        value = v2rayFlow,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayFlow = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Flow (optional, e.g. xtls-rprx-vision)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (v2rayTls || v2rayReality) {
                                    OutlinedTextField(
                                        value = sni,
                                        onValueChange = { if (!isOfficialReadOnly) sni = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("SNI / Server Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sni_input_field")
                                    )
                                    OutlinedTextField(
                                        value = v2rayFingerprint,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayFingerprint = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("uTLS Fingerprint (optional)") },
                                        placeholder = { Text("chrome, firefox, safari") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (v2rayReality && level2 == "VLESS") {
                                    OutlinedTextField(
                                        value = v2rayPublicKey,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayPublicKey = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Reality Public Key (pbk)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = v2rayShortId,
                                        onValueChange = { if (!isOfficialReadOnly) v2rayShortId = it },
                                        readOnly = isOfficialReadOnly,
                                        label = { Text("Reality Short ID (sid)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (level2 != "Trojan") {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Note: Trojan over TCP/TLS works natively right away. VMess, VLESS, and Shadowsocks require the libv2ray.aar engine library bundled in the build.",
                                            style = AppTypography.caption,
                                            color = textSecondary,
                                            modifier = Modifier.padding(AppSpacing.sm)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "WireGuard" -> {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                Text(
                                    text = "WireGuard Configuration",
                                    style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                                    color = textPrimary
                                )

                                if (level2 == "Import .conf" && !isOfficialReadOnly) {
                                    OutlinedTextField(
                                        value = wgConfText,
                                        onValueChange = {
                                            wgConfText = it
                                            val parsed = WireGuardConfigHelper.parseConf(it, name)
                                            wgPrivateKey = parsed.wgPrivateKey ?: ""
                                            wgPublicKey = parsed.wgPublicKey ?: ""
                                            wgPeerEndpoint = parsed.wgPeerEndpoint ?: ""
                                            wgInterfaceAddress = parsed.wgInterfaceAddress ?: "10.0.0.2/32"
                                            wgInterfaceDns = parsed.wgInterfaceDns ?: "1.1.1.1"
                                            host = parsed.host
                                            port = parsed.port.toString()
                                        },
                                        label = { Text("Paste WireGuard .conf content here") },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                    )
                                }

                                OutlinedTextField(
                                    value = wgPrivateKey,
                                    onValueChange = { if (!isOfficialReadOnly) wgPrivateKey = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Client Private Key") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = wgPublicKey,
                                    onValueChange = { if (!isOfficialReadOnly) wgPublicKey = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Peer Public Key") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = wgPeerEndpoint,
                                    onValueChange = { if (!isOfficialReadOnly) wgPeerEndpoint = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Peer Endpoint (host:port)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = wgInterfaceAddress,
                                    onValueChange = { if (!isOfficialReadOnly) wgInterfaceAddress = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Interface Address (CIDR)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = wgInterfaceDns,
                                    onValueChange = { if (!isOfficialReadOnly) wgInterfaceDns = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("DNS Servers") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    "Proxy" -> {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                Text(
                                    text = "Proxy Credentials",
                                    style = AppTypography.label.copy(fontWeight = FontWeight.SemiBold),
                                    color = textPrimary
                                )
                                OutlinedTextField(
                                    value = proxyUser,
                                    onValueChange = { if (!isOfficialReadOnly) proxyUser = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Proxy Username") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = proxyPass,
                                    onValueChange = { if (!isOfficialReadOnly) proxyPass = it },
                                    readOnly = isOfficialReadOnly,
                                    label = { Text("Proxy Password") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }

    // Level 1 Protocol Bottom Sheet Picker
    if (showLevel1Sheet) {
        ModalBottomSheet(
            onDismissRequest = { showLevel1Sheet = false },
            containerColor = surfaceColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(AppDimensions.screenPadding)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(text = "Select Protocol Family", style = AppTypography.heading, color = textPrimary)
                Text(text = "Choose Level 1 core tunneling architecture", style = AppTypography.body, color = textSecondary)
                Spacer(modifier = Modifier.height(AppSpacing.xs))

                listOf("SSH", "WireGuard", "V2Ray", "Proxy").forEach { proto ->
                    val isSelected = level1 == proto
                    Card(
                        onClick = {
                            level1 = proto
                            level2 = when (proto) {
                                "WireGuard" -> "Manual"
                                "V2Ray" -> "VMess"
                                "Proxy" -> "SOCKS5"
                                else -> "SSH + SSL/TLS (Stunnel)"
                            }
                            if (existingProfile == null) {
                                port = when (proto) {
                                    "WireGuard" -> "51820"
                                    "Proxy" -> "1080"
                                    else -> "443"
                                }
                            }
                            showLevel1Sheet = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("level1_option_$proto")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = proto,
                                style = AppTypography.body.copy(fontWeight = FontWeight.Bold),
                                color = textPrimary
                            )
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = primaryColor)
                            }
                        }
                    }
                }
            }
        }
    }

    // Level 2 Type Bottom Sheet Picker
    if (showLevel2Sheet) {
        ModalBottomSheet(
            onDismissRequest = { showLevel2Sheet = false },
            containerColor = surfaceColor
        ) {
            val level2Options = when (level1) {
                "SSH" -> listOf("Direct SSH", "SSH + SSL/TLS (Stunnel)", "SSH + SNI", "SSH + HTTP Payload", "SSH + Proxy chain")
                "V2Ray" -> listOf("VMess", "VLESS", "Trojan", "Shadowsocks")
                "Proxy" -> listOf("SOCKS5", "SOCKS4", "HTTP", "HTTPS", "HTTP CONNECT")
                "WireGuard" -> listOf("Manual", "Import .conf")
                else -> listOf("Standard")
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(AppDimensions.screenPadding)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(text = "Select Connection Type", style = AppTypography.heading, color = textPrimary)
                Text(text = "Choose Level 2 profile parameters for $level1", style = AppTypography.body, color = textSecondary)
                Spacer(modifier = Modifier.height(AppSpacing.xs))

                level2Options.forEach { option ->
                    val isSelected = level2 == option
                    Card(
                        onClick = {
                            level2 = option
                            if (existingProfile == null && level1 == "SSH") {
                                port = when (option) {
                                    "Direct SSH" -> "22"
                                    "SSH + HTTP Payload" -> "80"
                                    else -> "443"
                                }
                            }
                            showLevel2Sheet = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("level2_option_$option")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = option, style = AppTypography.body.copy(fontWeight = FontWeight.Bold), color = textPrimary)
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = primaryColor)
                            }
                        }
                    }
                }
            }
        }
    }

    // Payload Preset Bottom Sheet Picker
    if (showPresetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPresetSheet = false },
            containerColor = surfaceColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(AppDimensions.screenPadding)
                    .padding(bottom = AppSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(text = "Select Payload Preset", style = AppTypography.heading, color = textPrimary)
                Text(text = "Ready-to-use templates with placeholders", style = AppTypography.body, color = textSecondary)
                Spacer(modifier = Modifier.height(AppSpacing.xs))

                presetsMap.keys.forEach { preset ->
                    val isSelected = payloadPreset == preset
                    Card(
                        onClick = {
                            payloadPreset = preset
                            customPayload = presetsMap[preset] ?: customPayload
                            showPresetSheet = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = preset, style = AppTypography.body.copy(fontWeight = FontWeight.Bold), color = textPrimary)
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = primaryColor)
                            }
                        }
                    }
                }
            }
        }
    }
}
