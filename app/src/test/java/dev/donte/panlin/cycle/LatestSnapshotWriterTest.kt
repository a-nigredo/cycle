package dev.donte.panlin.cycle

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestSnapshotWriterTest {
    @Test
    fun newerSnapshotSupersedesSlowEarlierSnapshot() {
        val executor = Executors.newSingleThreadExecutor()
        val writer = LatestSnapshotWriter(executor) { throw AssertionError(it) }
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val written = mutableListOf<String>()
        writer.submit({ started.countDown(); check(resume.await(5, TimeUnit.SECONDS)); "old" }, { written.add(it) })
        assertTrue(started.await(5, TimeUnit.SECONDS))
        writer.submit({ "new" }, { written.add(it) })
        resume.countDown()
        writer.close()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(listOf("new"), written)
    }

    @Test
    fun invalidatePreventsPendingSnapshotFromOverwritingSyncOrAccountSwitch() {
        val executor = Executors.newSingleThreadExecutor()
        val writer = LatestSnapshotWriter(executor) { throw AssertionError(it) }
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val written = mutableListOf<String>()
        writer.submit({ started.countDown(); check(resume.await(5, TimeUnit.SECONDS)); "old" }, { written.add(it) })
        assertTrue(started.await(5, TimeUnit.SECONDS))
        writer.invalidate()
        resume.countDown()
        writer.close()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(written.isEmpty())
    }

    @Test
    fun closeFinishesTheLatestPendingWrite() {
        val executor = Executors.newSingleThreadExecutor()
        val writer = LatestSnapshotWriter(executor) { throw AssertionError(it) }
        val written = mutableListOf<String>()
        writer.submit({ "final" }, { written.add(it) })
        writer.close()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(listOf("final"), written)
    }
}
