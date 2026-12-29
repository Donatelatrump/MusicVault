package com.musicvault.app.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueStateTest {
    @Test fun activeStatesMatchTheStatesWorkersAndRecoveryTreatAsLive() {
        listOf("queued", "running", "waiting").forEach { assertTrue(it, DownloadQueue.isActive(it)) }
    }

    @Test fun terminalAndUnknownStatesAreNotActive() {
        listOf("complete", "failed", "cancelled", "paused", "", "RUNNING").forEach {
            assertFalse(it, DownloadQueue.isActive(it))
        }
    }
}
