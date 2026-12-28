package com.rafiullah.rafinet.data.remote

import com.rafiullah.rafinet.core.model.ServerProfile
import kotlinx.coroutines.flow.Flow

interface RemoteConfigRepository {
    fun fetchRemoteProfilesFlow(): Flow<RemoteConfigResult>
    suspend fun syncProfilesFromRemote(endpointUrl: String? = null): RemoteConfigResult
}

sealed class RemoteConfigResult {
    object Idle : RemoteConfigResult()
    object Loading : RemoteConfigResult()
    data class Success(val profiles: List<ServerProfile>, val isVerified: Boolean) : RemoteConfigResult()
    data class Error(val message: String) : RemoteConfigResult()
}
