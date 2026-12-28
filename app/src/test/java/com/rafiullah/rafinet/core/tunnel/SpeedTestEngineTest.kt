package com.rafiullah.rafinet.core.tunnel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestEngineTest {

    @Test
    fun computePingAndJitter_dropsSingleOutlierAndCalculatesRealisticRtt() {
        // Suppose one stray GC/socket spike occurs alongside normal ~30ms pings
        val samples = listOf(420L, 32L, 28L, 31L, 29L, 30L)
        val (ping, jitter) = SpeedTestEngine.computePingAndJitter(samples)
        assertTrue("Expected median ping <= 35ms but was $ping", ping in 25L..35L)
        assertTrue("Expected jitter <= 10ms without spike distortion but was $jitter", jitter <= 10L)
    }

    @Test
    fun computeWindowedMbps_measuresSteadyStateHighThroughputAccurately() {
        // Simulate 1s slow ramp-up (5 Mbps) followed by 5s steady 64 Mbps transfer
        // 64 Mbps = 8,000,000 bytes/sec
        val samples = mutableListOf<Pair<Long, Long>>()
        var timeNs = 1_000_000_000L
        var bytes = 0L
        samples.add(timeNs to bytes)

        // First 750ms ramp-up: 500 KB
        timeNs += 750_000_000L
        bytes += 500_000L
        samples.add(timeNs to bytes)

        // Next 5 seconds at 8,000,000 bytes/sec (64 Mbps)
        for (i in 1..10) {
            timeNs += 500_000_000L
            bytes += 4_000_000L
            samples.add(timeNs to bytes)
        }

        val mbps = SpeedTestEngine.computeWindowedMbps(samples, warmupSkipMs = 750L)
        assertEquals(64.0, mbps, 0.5)
    }
}
