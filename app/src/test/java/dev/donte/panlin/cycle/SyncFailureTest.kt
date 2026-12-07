package dev.donte.panlin.cycle

import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFailureTest {
    @Test
    fun transientFailuresAreRetryable() {
        for (code in listOf(
            "ABORTED", "DEADLINE_EXCEEDED", "RESOURCE_EXHAUSTED", "UNAVAILABLE"
        )) {
            assertTrue(isRetryableFirestoreCode(code))
        }
        assertTrue(isRetryableSyncFailure(RuntimeException(IOException("offline"))))
    }

    @Test
    fun actionableFailuresRemainVisible() {
        for (code in listOf(
            "PERMISSION_DENIED", "UNAUTHENTICATED", "INVALID_ARGUMENT", "DATA_LOSS"
        )) {
            assertFalse(isRetryableFirestoreCode(code))
        }
        assertFalse(isRetryableSyncFailure(IllegalStateException("invalid data")))
    }
}
