package com.rafiullah.rafinet.core.location

data class MockLocationStatus(
    val isActive: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val injectedCount: Long = 0L,
    val lastError: String? = null,
    val activeSince: Long = 0L,
    val egressIp: String? = null,
    val country: String? = null,
    val city: String? = null,
    val provider: String = "gps,network,passive,fused",
    val providers: List<String> = emptyList()
)

data class LocationCheckResult(
    val fusedLat: Double,
    val fusedLng: Double,
    val isMock: Boolean,
    val match: Boolean,
    val error: String?
)
