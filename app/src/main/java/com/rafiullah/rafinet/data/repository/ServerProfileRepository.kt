package com.rafiullah.rafinet.data.repository

import com.rafiullah.rafinet.core.database.RafiNetDatabase
import com.rafiullah.rafinet.core.database.ServerProfileEntity
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.security.KeystoreStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ServerProfileRepository(
    private val database: RafiNetDatabase,
    private val keystore: KeystoreStorage
) {
    private val dao = database.serverProfileDao()

    fun getProfilesFlow(): Flow<List<ServerProfile>> {
        return dao.getAllProfilesFlow().map { entities ->
            entities.map { it.toDomain(keystore) }
        }
    }

    suspend fun getAllProfiles(): List<ServerProfile> {
        return dao.getAllProfiles().map { it.toDomain(keystore) }
    }

    suspend fun getProfileById(id: String): ServerProfile? {
        val entity = dao.getProfileById(id) ?: return null
        return entity.toDomain(keystore)
    }

    suspend fun saveProfile(profile: ServerProfile) {
        val entity = profile.toEntity(keystore)
        dao.insertProfile(entity)
    }

    suspend fun deleteProfile(id: String) {
        dao.deleteProfileById(id)
    }

    suspend fun updateLatency(id: String, latencyMs: Long) {
        dao.updateLatency(id, latencyMs)
    }

    suspend fun updateLastConnected(id: String) {
        dao.updateLastConnected(id, System.currentTimeMillis())
    }

    suspend fun toggleFavorite(id: String) {
        val profile = getProfileById(id) ?: return
        dao.updateFavorite(id, !profile.isFavorite)
    }

    suspend fun updateHostKeyFingerprint(id: String, fingerprint: String?) {
        val encrypted = keystore.encrypt(fingerprint)
        dao.updateHostKeyFingerprint(id, encrypted)
    }

    /**
     * Replaces ONLY official synced profiles (`isOfficial = true`).
     * Personal local profiles are never modified or deleted.
     * Existing favorite state & last latency of matching official profile IDs are preserved.
     */
    suspend fun replaceOfficialProfiles(incoming: List<ServerProfile>) {
        val existingOfficial = dao.getOfficialProfiles().associateBy { it.id }
        val entities = incoming.map { raw ->
            val prev = existingOfficial[raw.id]
            val merged = raw.copy(
                isOfficial = true,
                isFavorite = prev?.isFavorite ?: raw.isFavorite,
                lastLatencyMs = if (prev != null && prev.lastLatencyMs > 0) prev.lastLatencyMs else raw.lastLatencyMs,
                lastConnectedTimestamp = prev?.lastConnectedTimestamp ?: raw.lastConnectedTimestamp,
                sshHostKeyFingerprint = raw.sshHostKeyFingerprint ?: keystore.decrypt(prev?.sshHostKeyFingerprint)
            )
            merged.toEntity(keystore)
        }
        dao.replaceOfficialProfiles(entities)
    }

    suspend fun ensureDefaultProfiles() {
        // Zero demo servers pre-seeded. Fresh install starts with zero servers.
    }

    /**
     * One-time removal of the five OLD built-in demo servers.
     * Matches the exact demo NAME only. It never looks at the host, so a real
     * user server (even one on rafinet.net or vpnserverhub.com) is never deleted.
     * Callers must guard this with a DataStore flag so it runs only once.
     */
    suspend fun cleanupDemoProfiles() {
        val demoNames = setOf(
            "amsterdam shield (wireguard)",
            "frankfurt cloud (ssh-tls)",
            "london gateway (ssh-tls)",
            "new york metro (http proxy)",
            "singapore ultra (socks5)",
            "amsterdam shield",
            "frankfurt cloud",
            "london gateway",
            "new york metro",
            "singapore ultra"
        )
        for (entity in dao.getAllProfiles()) {
            if (!entity.isOfficial && entity.name.lowercase().trim() in demoNames) {
                dao.deleteProfileById(entity.id)
            }
        }
    }

    private fun ServerProfileEntity.toDomain(keystore: KeystoreStorage): ServerProfile {
        return ServerProfile(
            id = id,
            name = name,
            host = host,
            port = port,
            sshUser = sshUser,
            authType = authType,
            password = keystore.decrypt(password),
            privateKey = keystore.decrypt(privateKey),
            privateKeyPassphrase = keystore.decrypt(privateKeyPassphrase),
            tlsEnabled = tlsEnabled,
            sni = sni,
            alpn = alpn,
            customPayload = customPayload,
            countryCode = countryCode,
            protocol = protocol,
            proxyType = proxyType,
            proxyUsername = proxyUsername,
            proxyPassword = keystore.decrypt(proxyPassword),
            proxyTlsEnabled = proxyTlsEnabled,
            proxySupportsUdp = proxySupportsUdp,
            wgPrivateKey = keystore.decrypt(wgPrivateKey),
            wgPublicKey = wgPublicKey,
            wgPresharedKey = keystore.decrypt(wgPresharedKey),
            wgInterfaceAddress = wgInterfaceAddress,
            wgInterfaceDns = wgInterfaceDns,
            wgInterfaceMtu = wgInterfaceMtu,
            wgPeerEndpoint = wgPeerEndpoint,
            wgPeerAllowedIps = wgPeerAllowedIps,
            wgPeerPersistentKeepalive = wgPeerPersistentKeepalive,
            isFavorite = isFavorite,
            customIconPath = customIconPath,
            lastConnectedTimestamp = lastConnectedTimestamp,
            lastLatencyMs = lastLatencyMs,
            sshHostKeyFingerprint = keystore.decrypt(sshHostKeyFingerprint),
            isOfficial = isOfficial,
            v2rayType = v2rayType,
            v2rayUuid = keystore.decrypt(v2rayUuid),
            v2rayAlterId = v2rayAlterId,
            v2raySecurity = v2raySecurity,
            v2rayNetwork = v2rayNetwork,
            v2rayWsPath = v2rayWsPath,
            v2rayHostHeader = v2rayHostHeader,
            v2rayFingerprint = v2rayFingerprint,
            v2rayPublicKey = v2rayPublicKey,
            v2rayShortId = v2rayShortId,
            v2rayFlow = v2rayFlow,
            v2rayMethod = v2rayMethod,
            v2rayTls = v2rayTls,
            v2rayReality = v2rayReality
        )
    }

    private fun ServerProfile.toEntity(keystore: KeystoreStorage): ServerProfileEntity {
        return ServerProfileEntity(
            id = id.ifBlank { UUID.randomUUID().toString() },
            name = name,
            host = host,
            port = port,
            sshUser = sshUser,
            authType = authType,
            password = keystore.encrypt(password),
            privateKey = keystore.encrypt(privateKey),
            privateKeyPassphrase = keystore.encrypt(privateKeyPassphrase),
            tlsEnabled = tlsEnabled,
            sni = sni,
            alpn = alpn,
            customPayload = customPayload,
            countryCode = countryCode,
            protocol = protocol,
            proxyType = proxyType,
            proxyUsername = proxyUsername,
            proxyPassword = keystore.encrypt(proxyPassword),
            proxyTlsEnabled = proxyTlsEnabled,
            proxySupportsUdp = proxySupportsUdp,
            wgPrivateKey = keystore.encrypt(wgPrivateKey),
            wgPublicKey = wgPublicKey,
            wgPresharedKey = keystore.encrypt(wgPresharedKey),
            wgInterfaceAddress = wgInterfaceAddress,
            wgInterfaceDns = wgInterfaceDns,
            wgInterfaceMtu = wgInterfaceMtu,
            wgPeerEndpoint = wgPeerEndpoint,
            wgPeerAllowedIps = wgPeerAllowedIps,
            wgPeerPersistentKeepalive = wgPeerPersistentKeepalive,
            isFavorite = isFavorite,
            customIconPath = customIconPath,
            lastConnectedTimestamp = lastConnectedTimestamp,
            lastLatencyMs = lastLatencyMs,
            sshHostKeyFingerprint = keystore.encrypt(sshHostKeyFingerprint),
            isOfficial = isOfficial,
            v2rayType = v2rayType,
            v2rayUuid = keystore.encrypt(v2rayUuid),
            v2rayAlterId = v2rayAlterId,
            v2raySecurity = v2raySecurity,
            v2rayNetwork = v2rayNetwork,
            v2rayWsPath = v2rayWsPath,
            v2rayHostHeader = v2rayHostHeader,
            v2rayFingerprint = v2rayFingerprint,
            v2rayPublicKey = v2rayPublicKey,
            v2rayShortId = v2rayShortId,
            v2rayFlow = v2rayFlow,
            v2rayMethod = v2rayMethod,
            v2rayTls = v2rayTls,
            v2rayReality = v2rayReality
        )
    }
}
