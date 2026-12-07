package dev.donte.panlin.cycle

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.IOException

internal fun isRetryableFirestoreCode(code: String): Boolean = code in setOf(
    "ABORTED", "DEADLINE_EXCEEDED", "RESOURCE_EXHAUSTED", "UNAVAILABLE"
)

internal fun isRetryableSyncFailure(error: Throwable): Boolean {
    val causes = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && current !in causes) {
        causes.add(current)
        current = current.cause
    }
    val firestore = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestore != null) {
        return isRetryableFirestoreCode(firestore.code.name)
    }
    return causes.any { it is IOException || it is FirebaseNetworkException }
}
