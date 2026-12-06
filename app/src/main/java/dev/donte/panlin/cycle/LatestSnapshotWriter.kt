package dev.donte.panlin.cycle

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal class LatestSnapshotWriter(
    private val executor: ExecutorService = Executors.newSingleThreadExecutor(),
    private val onError: (Exception) -> Unit
) {
    private val lock = Any()
    private var revision = 0L

    fun submit(encode: () -> String, write: (String) -> Unit) {
        synchronized(lock) {
            val submittedRevision = ++revision
            executor.execute {
                try {
                    if (synchronized(lock) { submittedRevision != revision }) return@execute
                    val encoded = encode()
                    synchronized(lock) {
                        if (submittedRevision == revision) write(encoded)
                    }
                } catch (error: Exception) {
                    onError(error)
                }
            }
        }
    }

    fun invalidate() {
        synchronized(lock) { revision++ }
    }

    fun close() {
        executor.shutdown()
    }
}
