package com.example.data

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/**
 * Explicit cloud collection availability lifecycle so UI, bots, and background workers
 * distinguish confirmed server state from cache, pending writes, missing docs, and errors.
 */
enum class CloudAvailability {
    LOADING,
    READY,
    CACHED,
    PENDING,
    ERROR,
    MISSING
}

/**
 * Snapshot wrapper preserving Firestore snapshot metadata alongside the active session identity.
 */
data class CloudSnapshot<T>(
    val value: T,
    val fromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val sessionGenerationId: Long = 0L,
    val ownerUid: String = ""
) {
    val availability: CloudAvailability
        get() = when {
            value == null -> CloudAvailability.MISSING
            hasPendingWrites -> CloudAvailability.PENDING
            fromCache -> CloudAvailability.CACHED
            else -> CloudAvailability.READY
        }

    val isServerConfirmed: Boolean
        get() = !fromCache && !hasPendingWrites
}

/**
 * Sealed availability state for cloud collections (trades, alerts, equity, limitOrders, auditLogs).
 */
sealed class CloudCollectionState<out T> {
    data object Loading : CloudCollectionState<Nothing>()
    data class Ready<T>(val items: List<T>) : CloudCollectionState<T>()
    data class Cached<T>(val items: List<T>) : CloudCollectionState<T>()
    data class Pending<T>(val items: List<T>) : CloudCollectionState<T>()
    data class Error(
        val category: SyncErrorCategory,
        val codeName: String
    ) : CloudCollectionState<Nothing>()
    data object Missing : CloudCollectionState<Nothing>()

    fun itemsOrEmpty(): List<T> = when (this) {
        is Ready -> items
        is Cached -> items
        is Pending -> items
        else -> emptyList()
    }

    val availability: CloudAvailability
        get() = when (this) {
            is Loading -> CloudAvailability.LOADING
            is Ready -> CloudAvailability.READY
            is Cached -> CloudAvailability.CACHED
            is Pending -> CloudAvailability.PENDING
            is Error -> CloudAvailability.ERROR
            is Missing -> CloudAvailability.MISSING
        }
}

enum class QuoteProvenanceStatus {
    LIVE_PROVIDER,
    SIMULATED,
    STALE,
    MISSING
}

enum class SyncErrorCategory {
    PERMISSION_DENIED,
    UNAUTHENTICATED,
    UNAVAILABLE,
    DEADLINE_EXCEEDED,
    INVALID_DATA,
    SESSION_MISMATCH,
    UNKNOWN
}

data class SessionScope(
    val uid: String,
    val generationId: Long
)

object SyncDiagnostics {
    const val SIMULATED_SOURCE_LABEL = "SIMULATED / NOT LIVE"
    const val NO_LIVE_QUOTE_LABEL = "NO LIVE QUOTE"

    private val sessionGenCounter = AtomicLong(1L)

    fun nextSessionGenerationId(): Long = sessionGenCounter.incrementAndGet()

    /**
     * Bounded exponential backoff (e.g. 1s, 2s, 4s, 8s, 16s cap) for recoverable listener retries.
     */
    fun retryDelayMs(attempt: Int, baseMs: Long = 1_000L, maxMs: Long = 16_000L): Long {
        if (attempt <= 0) return baseMs.coerceAtLeast(100L)
        val shift = min(attempt, 10)
        val raw = baseMs * (1L shl shift)
        return min(raw, maxMs).coerceAtLeast(100L)
    }

    /**
     * Classifies Firestore/cloud errors into coarse categories plus whether transient retry is safe.
     */
    fun classifyException(error: Throwable): Pair<SyncErrorCategory, Boolean> {
        if (error is SessionMismatchException) {
            return SyncErrorCategory.SESSION_MISMATCH to false
        }
        val fsEx = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsEx != null) {
            return when (fsEx.code.name) {
                "PERMISSION_DENIED" ->
                    SyncErrorCategory.PERMISSION_DENIED to false
                "UNAUTHENTICATED" ->
                    SyncErrorCategory.UNAUTHENTICATED to false
                "INVALID_ARGUMENT",
                "FAILED_PRECONDITION",
                "OUT_OF_RANGE" ->
                    SyncErrorCategory.INVALID_DATA to false
                "UNAVAILABLE",
                "ABORTED",
                "RESOURCE_EXHAUSTED",
                "INTERNAL",
                "UNKNOWN" ->
                    SyncErrorCategory.UNAVAILABLE to true
                "DEADLINE_EXCEEDED" ->
                    SyncErrorCategory.DEADLINE_EXCEEDED to true
                else -> SyncErrorCategory.UNKNOWN to false
            }
        }
        return SyncErrorCategory.UNKNOWN to false
    }

    /**
     * Builds a strictly sanitized log payload free of UIDs, emails, tenant IDs,
     * provider details, raw Firestore document paths, and raw exception messages.
     */
    fun sanitizeErrorForLog(
        operation: String,
        error: Throwable,
        pathPresent: Boolean
    ): String {
        val (category, recoverable) = classifyException(error)
        val fsCode = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
            ?.code
            ?.name ?: "NONE"
        val cleanOp = operation.uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(24)
        val exType = error.javaClass.simpleName.ifBlank { "Exception" }.take(40)
        return "firestore_op=$cleanOp category=${category.name} code=$fsCode recoverable=$recoverable path_present=$pathPresent exception=$exType"
    }

    /**
     * Retries transient cloud listener failures with bounded exponential backoff while terminating
     * immediately on permanent auth/permission/session failures or coroutine cancellation.
     */
    fun <T> retryCloudListener(
        maxAttempts: Int = 4,
        baseDelayMs: Long = 1_000L,
        maxDelayMs: Long = 16_000L,
        sessionCheck: () -> Boolean,
        sourceFactory: () -> Flow<T>
    ): Flow<T> = flow {
        var attempt = 0
        while (true) {
            if (!sessionCheck()) {
                throw SessionMismatchException("Session no longer active")
            }
            var shouldRetry = false
            var delayMs = 0L
            try {
                sourceFactory()
                    .catch { err ->
                        if (err is CancellationException) throw err
                        val (_, recoverable) = classifyException(err)
                        if (recoverable && attempt < maxAttempts && sessionCheck()) {
                            shouldRetry = true
                            delayMs = retryDelayMs(attempt, baseDelayMs, maxDelayMs)
                        } else {
                            throw err
                        }
                    }
                    .collect { item ->
                        if (!sessionCheck()) {
                            throw SessionMismatchException("Session changed during emission")
                        }
                        attempt = 0
                        emit(item)
                    }
            } catch (e: CancellationException) {
                throw e
            }
            if (!shouldRetry) {
                break
            }
            attempt += 1
            delay(delayMs)
        }
    }

    /**
     * Returns true ONLY if the quote represents a valid live provider quote (not synthesized/simulated/catalog).
     */
    fun isProviderQuote(quote: MarketQuoteSummary?): Boolean {
        if (quote == null) return false
        if (quote.priceUsd <= 0.0 || quote.priceUsd.isNaN() || quote.priceUsd.isInfinite()) return false
        if (quote.isSimulated) return false
        if (quote.provenanceStatus != QuoteProvenanceStatus.LIVE_PROVIDER) return false
        val src = quote.sourceName.trim()
        if (src.isEmpty()) return false
        if (src.contains("SIMULATED", ignoreCase = true) ||
            src.contains("NOT LIVE", ignoreCase = true) ||
            src.contains("NO LIVE", ignoreCase = true) ||
            src.equals("Catalog", ignoreCase = true)
        ) {
            return false
        }
        return true
    }

    fun isSimulatedOrMissingQuote(quote: MarketQuoteSummary?): Boolean = !isProviderQuote(quote)

    fun classifyQuoteProvenance(quote: MarketQuoteSummary?): QuoteProvenanceStatus {
        if (quote == null || quote.priceUsd <= 0.0) return QuoteProvenanceStatus.MISSING
        if (!isProviderQuote(quote)) {
            return if (quote.provenanceStatus == QuoteProvenanceStatus.STALE) {
                QuoteProvenanceStatus.STALE
            } else {
                QuoteProvenanceStatus.SIMULATED
            }
        }
        return QuoteProvenanceStatus.LIVE_PROVIDER
    }

    fun hasAnyProviderQuote(quotesMap: Map<String, MarketQuoteSummary>): Boolean =
        quotesMap.values.any { isProviderQuote(it) }

    fun displaySourceLabel(quote: MarketQuoteSummary?): String = when (classifyQuoteProvenance(quote)) {
        QuoteProvenanceStatus.LIVE_PROVIDER -> quote!!.sourceName
        QuoteProvenanceStatus.SIMULATED -> SIMULATED_SOURCE_LABEL
        QuoteProvenanceStatus.STALE -> "STALE / UNCONFIRMED"
        QuoteProvenanceStatus.MISSING -> NO_LIVE_QUOTE_LABEL
    }

    /**
     * Deterministic, non-reversible folder/pref key suffix scoped per UID.
     */
    fun scopeKeyForUid(uid: String?): String {
        val clean = uid?.trim().orEmpty()
        if (clean.isEmpty()) return "unauthenticated"
        val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}

class SessionMismatchException(message: String) : IllegalStateException(message)
