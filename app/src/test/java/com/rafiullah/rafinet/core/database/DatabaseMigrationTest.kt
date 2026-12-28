package com.rafiullah.rafinet.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.security.QrCodeHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    private var dbFile: File? = null

    @After
    fun tearDown() {
        dbFile?.delete()
    }

    @Test
    fun migrate3To4_preservesUserServersAndValidatesSchema() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "migration_test_v3_v4.db")
        if (file.exists()) file.delete()
        dbFile = file

        // 1. Create a v3 SQLite database matching schema v3 (before sshHostKeyFingerprint column)
        val v3Helper = object : SQLiteOpenHelper(context, file.absolutePath, null, 3) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `server_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `host` TEXT NOT NULL,
                        `port` INTEGER NOT NULL,
                        `sshUser` TEXT NOT NULL,
                        `authType` TEXT NOT NULL,
                        `password` TEXT,
                        `privateKey` TEXT,
                        `privateKeyPassphrase` TEXT,
                        `tlsEnabled` INTEGER NOT NULL,
                        `sni` TEXT NOT NULL,
                        `alpn` TEXT NOT NULL,
                        `customPayload` TEXT,
                        `countryCode` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `proxyType` TEXT NOT NULL,
                        `proxyUsername` TEXT,
                        `proxyPassword` TEXT,
                        `proxyTlsEnabled` INTEGER NOT NULL,
                        `proxySupportsUdp` INTEGER NOT NULL,
                        `wgPrivateKey` TEXT,
                        `wgPublicKey` TEXT,
                        `wgPresharedKey` TEXT,
                        `wgInterfaceAddress` TEXT,
                        `wgInterfaceDns` TEXT,
                        `wgInterfaceMtu` INTEGER NOT NULL,
                        `wgPeerEndpoint` TEXT,
                        `wgPeerAllowedIps` TEXT,
                        `wgPeerPersistentKeepalive` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `customIconPath` TEXT,
                        `lastConnectedTimestamp` INTEGER NOT NULL,
                        `lastLatencyMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `speed_test_results` (
                        `id` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `pingMs` INTEGER NOT NULL,
                        `jitterMs` INTEGER NOT NULL,
                        `downloadMbps` REAL NOT NULL,
                        `uploadMbps` REAL NOT NULL,
                        `serverLocation` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

        v3Helper.writableDatabase.use { sqlite ->
            sqlite.execSQL(
                """
                INSERT INTO server_profiles (
                    id, name, host, port, sshUser, authType, password, privateKey,
                    privateKeyPassphrase, tlsEnabled, sni, alpn, customPayload,
                    countryCode, protocol, proxyType, proxyUsername, proxyPassword,
                    proxyTlsEnabled, proxySupportsUdp, wgPrivateKey, wgPublicKey,
                    wgPresharedKey, wgInterfaceAddress, wgInterfaceDns, wgInterfaceMtu,
                    wgPeerEndpoint, wgPeerAllowedIps, wgPeerPersistentKeepalive,
                    isFavorite, customIconPath, lastConnectedTimestamp, lastLatencyMs
                ) VALUES (
                    'srv-1', 'My Custom VPS', '203.0.113.10', 443, 'rafi', 'PASSWORD',
                    'enc-pass', NULL, NULL, 1, 'cdn.example.com', 'http/1.1', NULL,
                    'DE', 'SSH_TLS', 'SOCKS5', NULL, NULL, 0, 1, NULL, NULL, NULL,
                    '10.0.0.2/32', '1.1.1.1', 1420, NULL, '0.0.0.0/0, ::/0', 25,
                    1, NULL, 1700000000000, 42
                )
                """.trimIndent()
            )
        }
        v3Helper.close()

        // 2. Open with Room v4 using MIGRATION_3_4 (no fallbackToDestructiveMigration)
        val roomDb = Room.databaseBuilder(
            context,
            RafiNetDatabase::class.java,
            file.absolutePath
        )
            .addMigrations(*RafiNetDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = roomDb.serverProfileDao()
            val profiles = dao.getAllProfiles()
            assertEquals(1, profiles.size)
            val migrated = profiles.first()
            assertEquals("srv-1", migrated.id)
            assertEquals("My Custom VPS", migrated.name)
            assertEquals("203.0.113.10", migrated.host)
            assertTrue(migrated.isFavorite)
            assertNull(migrated.sshHostKeyFingerprint)

            dao.updateHostKeyFingerprint("srv-1", "SHA256:AbCdEf123456")
            val updated = dao.getProfileById("srv-1")
            assertNotNull(updated)
            assertEquals("SHA256:AbCdEf123456", updated?.sshHostKeyFingerprint)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun lockedConfigUri_pinsAndRestoresHostKeyFingerprint() {
        val original = ServerProfile(
            id = "locked-1",
            name = "Pinned VPS",
            host = "198.51.100.22",
            port = 443,
            protocol = TunnelProtocol.SSH_TLS,
            authType = AuthType.PASSWORD,
            sshHostKeyFingerprint = "SHA256:PinnedFingerprintXYZ"
        )

        val uri = QrCodeHelper.profileToUri(original)
        assertTrue(uri.startsWith("rafinet://"))

        val parsed = QrCodeHelper.parseUriToProfile(uri)
        assertNotNull(parsed)
        assertEquals("SHA256:PinnedFingerprintXYZ", parsed?.sshHostKeyFingerprint)
        assertEquals("198.51.100.22", parsed?.host)
    }
}
