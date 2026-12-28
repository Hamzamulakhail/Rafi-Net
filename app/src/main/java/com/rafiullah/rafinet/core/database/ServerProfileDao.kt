package com.rafiullah.rafinet.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerProfileDao {
    @Query("SELECT * FROM server_profiles ORDER BY isFavorite DESC, lastConnectedTimestamp DESC, name ASC")
    fun getAllProfilesFlow(): Flow<List<ServerProfileEntity>>

    @Query("SELECT * FROM server_profiles ORDER BY isFavorite DESC, lastConnectedTimestamp DESC, name ASC")
    suspend fun getAllProfiles(): List<ServerProfileEntity>

    @Query("SELECT * FROM server_profiles WHERE id = :id")
    suspend fun getProfileById(id: String): ServerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ServerProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfiles(profiles: List<ServerProfileEntity>)

    @Update
    suspend fun updateProfile(profile: ServerProfileEntity)

    @Query("DELETE FROM server_profiles WHERE id = :id")
    suspend fun deleteProfileById(id: String)

    @Query("UPDATE server_profiles SET lastConnectedTimestamp = :timestamp WHERE id = :id")
    suspend fun updateLastConnected(id: String, timestamp: Long)

    @Query("UPDATE server_profiles SET lastLatencyMs = :latencyMs WHERE id = :id")
    suspend fun updateLatency(id: String, latencyMs: Long)

    @Query("UPDATE server_profiles SET isFavorite = :isFav WHERE id = :id")
    suspend fun updateFavorite(id: String, isFav: Boolean)

    @Query("UPDATE server_profiles SET sshHostKeyFingerprint = :fingerprint WHERE id = :id")
    suspend fun updateHostKeyFingerprint(id: String, fingerprint: String?)

    @Query("SELECT * FROM server_profiles WHERE isOfficial = 1")
    suspend fun getOfficialProfiles(): List<ServerProfileEntity>

    @Query("DELETE FROM server_profiles WHERE isOfficial = 1")
    suspend fun deleteOfficialProfiles()

    @androidx.room.Transaction
    suspend fun replaceOfficialProfiles(profiles: List<ServerProfileEntity>) {
        deleteOfficialProfiles()
        if (profiles.isNotEmpty()) {
            insertProfiles(profiles)
        }
    }
}

@Dao
interface SpeedTestDao {
    @Query("SELECT * FROM speed_test_results ORDER BY timestamp DESC LIMIT 10")
    fun getRecentSpeedTestsFlow(): Flow<List<SpeedTestResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeedTest(result: SpeedTestResultEntity)

    @Query("DELETE FROM speed_test_results")
    suspend fun clearHistory()
}
