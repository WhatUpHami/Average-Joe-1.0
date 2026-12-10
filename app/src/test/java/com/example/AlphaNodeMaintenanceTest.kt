package com.example

import com.example.data.AuditLogEntry
import com.example.data.CloudAvailability
import com.example.data.CloudCollectionState
import com.example.data.CloudSnapshot
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.EquityPoint
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketQuoteSummary
import com.example.data.OperationType
import com.example.data.PortfolioPosition
import com.example.data.PriceAlert
import com.example.data.QuoteProvenanceStatus
import com.example.data.SessionMismatchException
import com.example.data.SyncDiagnostics
import com.example.data.SyncErrorCategory
import com.example.data.TradeRecord
import com.example.data.TradingCloudRepository
import com.example.data.UserAccount
import com.example.data.buildSanitizedFirestoreErrorPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

internal class FakeTradingCloudRepository(
    override val boundUid: String? = "test_uid_alpha",
    override val sessionGenerationId: Long = SyncDiagnostics.nextSessionGenerationId()
) : TradingCloudRepository {

    var sessionActive: Boolean = true
    var activeAuthUid: String? = boundUid

    var strictAccountResult: Result<UserAccount?> = Result.success(
        UserAccount(
            userId = boundUid.orEmpty(),
            cashUsd = 1000.0,
            startingBalanceUsd = 1000.0
        )
    )
    var strictPositionsResult: Result<List<PortfolioPosition>> = Result.success(emptyList())
    var strictLimitOrdersResult: Result<List<LimitOrder>> = Result.success(emptyList())
    var seedResult: Result<Unit> = Result.success(Unit)
    var mutationResult: Result<Unit> = Result.success(Unit)

    val accountFlow = MutableStateFlow(
        CloudSnapshot<UserAccount?>(
            value = UserAccount(
                userId = boundUid.orEmpty(),
                cashUsd = 1000.0,
                startingBalanceUsd = 1000.0
            ),
            fromCache = false,
            hasPendingWrites = false,
            sessionGenerationId = sessionGenerationId,
            ownerUid = boundUid.orEmpty()
        )
    )
    val positionsFlow = MutableStateFlow(
        CloudSnapshot<List<PortfolioPosition>>(
            value = emptyList(),
            fromCache = false,
            hasPendingWrites = false,
            sessionGenerationId = sessionGenerationId,
            ownerUid = boundUid.orEmpty()
        )
    )
    val tradesCloudFlow = MutableStateFlow<CloudCollectionState<TradeRecord>>(CloudCollectionState.Ready(emptyList()))
    val alertsCloudFlow = MutableStateFlow<CloudCollectionState<PriceAlert>>(CloudCollectionState.Ready(emptyList()))
    val equityCloudFlow = MutableStateFlow<CloudCollectionState<EquityPoint>>(CloudCollectionState.Ready(emptyList()))
    val limitOrdersCloudFlow = MutableStateFlow<CloudCollectionState<LimitOrder>>(CloudCollectionState.Ready(emptyList()))
    val auditLogsCloudFlow = MutableStateFlow<CloudCollectionState<AuditLogEntry>>(CloudCollectionState.Ready(emptyList()))

    val recordedTrades = mutableListOf<String>()
    val recordedAlerts = mutableListOf<PriceAlert>()
    val updatedAlerts = mutableListOf<Pair<String, Map<String, Any>>>()
    val updatedLimitOrders = mutableListOf<Pair<String, Map<String, Any>>>()
    val deletedPositions = mutableListOf<String>()
    val accountFieldUpdates = mutableListOf<Map<String, Any>>()

    override fun isSessionCurrent(): Boolean =
        sessionActive && !boundUid.isNullOrBlank() && activeAuthUid == boundUid

    override fun observeAccount(): Flow<CloudSnapshot<UserAccount?>> = accountFlow
    override fun observePositions(): Flow<CloudSnapshot<List<PortfolioPosition>>> = positionsFlow
    override fun observeTradesState(): Flow<CloudCollectionState<TradeRecord>> = tradesCloudFlow
    override fun observeAlertsState(): Flow<CloudCollectionState<PriceAlert>> = alertsCloudFlow
    override fun observeEquityHistoryState(): Flow<CloudCollectionState<EquityPoint>> = equityCloudFlow
    override fun observeLimitOrdersState(): Flow<CloudCollectionState<LimitOrder>> = limitOrdersCloudFlow
    override fun observeAuditLogsState(): Flow<CloudCollectionState<AuditLogEntry>> = auditLogsCloudFlow

    override fun observeTrades(): Flow<List<TradeRecord>> = tradesCloudFlow.map { it.itemsOrEmpty() }
    override fun observeAlerts(): Flow<List<PriceAlert>> = alertsCloudFlow.map { it.itemsOrEmpty() }
    override fun observeEquityHistory(): Flow<List<EquityPoint>> = equityCloudFlow.map { it.itemsOrEmpty() }
    override fun observeLimitOrders(): Flow<List<LimitOrder>> = limitOrdersCloudFlow.map { it.itemsOrEmpty() }
    override fun observeAuditLogs(): Flow<List<AuditLogEntry>> = auditLogsCloudFlow.map { it.itemsOrEmpty() }

    override suspend fun ensureDefaultAccountAndPositions(todayDate: String): Result<Unit> = seedResult
    override suspend fun clearAllPositions(): Result<Unit> = mutationResult
    override suspend fun purgePaperDataForLiveMode(): Result<Unit> = mutationResult

    override suspend fun updateAccountFields(fields: Map<String, Any>): Result<Unit> {
        if (!isSessionCurrent()) return Result.failure(SessionMismatchException("Stale session"))
        accountFieldUpdates.add(fields)
        return mutationResult
    }

    override suspend fun upsertPositionIfAbsent(symbol: String, name: String, category: String): Result<Unit> =
        if (isSessionCurrent()) mutationResult else Result.failure(SessionMismatchException("Stale session"))

    override suspend fun updatePositionFields(symbol: String, fields: Map<String, Any>): Result<Unit> =
        if (isSessionCurrent()) mutationResult else Result.failure(SessionMismatchException("Stale session"))

    override suspend fun deletePosition(symbol: String): Result<Unit> {
        if (!isSessionCurrent()) return Result.failure(SessionMismatchException("Stale session"))
        deletedPositions.add(symbol)
        return mutationResult
    }

    override suspend fun recordTrade(
        symbol: String,
        action: String,
        orderType: String,
        priceUsd: Double,
        quantity: Double,
        valueUsd: Double,
        feeUsd: Double,
        realizedPnlUsd: Double,
        trailPct: Double,
        confidence: Double,
        reason: String,
        timeLabel: String,
        mode: String,
        expectedPriceUsd: Double,
        slippageUsd: Double,
        slippagePct: Double,
        executionVenue: String,
        exchangeTxId: String
    ): Result<Unit> {
        if (!isSessionCurrent()) return Result.failure(SessionMismatchException("Stale session"))
        recordedTrades.add("$action:$symbol@$priceUsd:$mode")
        return mutationResult
    }

    override suspend fun logAuditEvent(
        eventType: String,
        actor: String,
        symbol: String,
        summary: String,
        detail: String,
        timeLabel: String,
        expectedPriceUsd: Double,
        executedPriceUsd: Double,
        slippagePct: Double,
        exchangeTxId: String
    ): Result<Unit> = mutationResult

    override suspend fun addPriceAlert(symbol: String, conditionType: String, threshold: Double, note: String): Result<Unit> {
        if (!isSessionCurrent()) return Result.failure(SessionMismatchException("Stale session"))
        recordedAlerts.add(
            PriceAlert(
                id = "alert_${recordedAlerts.size + 1}",
                symbol = symbol,
                conditionType = conditionType,
                threshold = threshold,
                note = note,
                active = true
            )
        )
        alertsCloudFlow.value = CloudCollectionState.Ready(recordedAlerts.toList())
        return mutationResult
    }

    override suspend fun updatePriceAlert(alertId: String, fields: Map<String, Any>): Result<Unit> {
        if (!isSessionCurrent()) return Result.failure(SessionMismatchException("Stale session"))
        updatedAlerts.add(alertId to fields)
        return mutationResult
    }

    override suspend fun deletePriceAlert(alertId: String): Result<Unit> = mutationResult

    override suspend fun logEquityPoint(equityUsd: Double, cashUsd: Double, holdingsUsd: Double, timeLabel: String): Result<Unit> =
        mutationResult

    override suspend fun clearEquityHistory(): Result<Unit> = mutationResult
    override suspend fun clearAllTrades(): Result<Unit> = mutationResult
    override suspend fun clearAllLimitOrders(): Result<Unit> = mutationResult

    override suspend fun fetchAccountOnce(): UserAccount? = strictAccountResult.getOrNull()
    override suspend fun fetchPositionsOnce(): List<PortfolioPosition> = strictPositionsResult.getOrDefault(emptyList())
    override suspend fun fetchAlertsOnce(): List<PriceAlert> = recordedAlerts.toList()
    override suspend fun fetchActiveLimitOrdersOnce(): List<LimitOrder> =
        strictLimitOrdersResult.getOrDefault(emptyList())

    override suspend fun fetchAccountOnceStrict(): Result<UserAccount?> =
        if (isSessionCurrent()) strictAccountResult else Result.failure(SessionMismatchException("Stale session"))

    override suspend fun fetchPositionsOnceStrict(): Result<List<PortfolioPosition>> =
        if (isSessionCurrent()) strictPositionsResult else Result.failure(SessionMismatchException("Stale session"))

    override suspend fun fetchActiveLimitOrdersOnceStrict(): Result<List<LimitOrder>> =
        if (isSessionCurrent()) strictLimitOrdersResult else Result.failure(SessionMismatchException("Stale session"))

    override suspend fun addLimitOrder(
        symbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        orderUsdAmount: Double,
        orderUnits: Double,
        sellAll: Boolean,
        trailingStopPct: Double,
        note: String
    ): Result<String> = Result.success("lim_${symbol}_1")

    override suspend fun updateLimitOrder(orderId: String, fields: Map<String, Any>): Result<Unit> {
        updatedLimitOrders.add(orderId to fields)
        return mutationResult
    }

    override suspend fun deleteLimitOrder(orderId: String): Result<Unit> = mutationResult
    override suspend fun flushPendingWritesToGoogleAccount(): Result<Unit> = mutationResult
}

internal fun fakeQuote(
    symbol: String,
    priceUsd: Double,
    sourceName: String = if (MarketCatalog.isCryptoSymbol(symbol)) "Kraken 1m" else "Yahoo 1m",
    provenanceStatus: QuoteProvenanceStatus = QuoteProvenanceStatus.LIVE_PROVIDER,
    isSimulated: Boolean = false,
    marketOpen: Boolean = true
): MarketQuoteSummary = MarketQuoteSummary(
    symbol = symbol,
    name = symbol,
    category = if (MarketCatalog.isCryptoSymbol(symbol)) "LAYER 1" else "TECH & AI",
    priceUsd = priceUsd,
    change24hPct = 1.5,
    intervalMinutes = 1,
    sourceName = sourceName,
    marketOpen = marketOpen,
    ema12 = priceUsd,
    ema26 = priceUsd * 0.99,
    sma50 = priceUsd * 0.98,
    rsi14 = 55.0,
    macd = 0.4,
    macdSignal = 0.2,
    macdHist = 0.2,
    volumeRatio = 1.25,
    dayHighUsd = priceUsd * 1.02,
    dayLowUsd = priceUsd * 0.98,
    recentCandles = emptyList(),
    minuteSeries = listOf(priceUsd * 0.995, priceUsd),
    fiveMinBars = emptyList(),
    provenanceStatus = provenanceStatus,
    isSimulated = isSimulated
)

class AlphaNodeMaintenanceTest {

    @Test
    fun t06_cloudSnapshotAndCollectionStateDistinguishAvailabilityStates() {
        val ready = CloudSnapshot(value = UserAccount(cashUsd = 500.0), fromCache = false, hasPendingWrites = false)
        assertEquals(CloudAvailability.READY, ready.availability)
        assertTrue(ready.isServerConfirmed)

        val cached = CloudSnapshot(value = UserAccount(cashUsd = 500.0), fromCache = true, hasPendingWrites = false)
        assertEquals(CloudAvailability.CACHED, cached.availability)
        assertFalse(cached.isServerConfirmed)

        val pending = CloudSnapshot(value = UserAccount(cashUsd = 500.0), fromCache = false, hasPendingWrites = true)
        assertEquals(CloudAvailability.PENDING, pending.availability)
        assertFalse(pending.isServerConfirmed)

        val missing = CloudSnapshot<UserAccount?>(value = null, fromCache = false, hasPendingWrites = false)
        assertEquals(CloudAvailability.MISSING, missing.availability)

        val errState: CloudCollectionState<TradeRecord> = CloudCollectionState.Error(SyncErrorCategory.PERMISSION_DENIED, "PERMISSION_DENIED")
        assertEquals(CloudAvailability.ERROR, errState.availability)
        assertTrue(errState.itemsOrEmpty().isEmpty())

        val readyEmpty = CloudCollectionState.Ready<TradeRecord>(emptyList())
        assertEquals(CloudAvailability.READY, readyEmpty.availability)
        assertTrue(readyEmpty.itemsOrEmpty().isEmpty())
    }

    @Test
    fun t07_retryCloudListenerRetriesSessionSafelyAndStopsOnSessionLossOrCancellation() = runTest {
        // 1. Exponential backoff bounds check
        assertEquals(1_000L, SyncDiagnostics.retryDelayMs(0))
        assertEquals(2_000L, SyncDiagnostics.retryDelayMs(1))
        assertEquals(16_000L, SyncDiagnostics.retryDelayMs(10))

        // 2. Session termination aborts emission immediately with SessionMismatchException
        var sessionAlive = false
        try {
            SyncDiagnostics.retryCloudListener(
                maxAttempts = 3,
                baseDelayMs = 10L,
                maxDelayMs = 20L,
                sessionCheck = { sessionAlive }
            ) {
                flow { emit("should_not_emit") }
            }.first()
            fail("Expected SessionMismatchException when session is inactive")
        } catch (_: SessionMismatchException) {
            // expected
        }

        // 3. CancellationException propagates without retry
        sessionAlive = true
        val factoryCalls = AtomicInteger(0)
        try {
            SyncDiagnostics.retryCloudListener(
                maxAttempts = 3,
                baseDelayMs = 10L,
                maxDelayMs = 20L,
                sessionCheck = { sessionAlive }
            ) {
                flow<String> {
                    factoryCalls.incrementAndGet()
                    throw CancellationException("job cancelled")
                }
            }.toList()
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            assertEquals(1, factoryCalls.get())
        }
    }

    @Test
    fun t08_fakeRepositoryPinsSessionUidAndGenerationAndRejectsCrossUserAccess() {
        val repoA1 = FakeTradingCloudRepository(boundUid = "uid_alpha")
        val repoA2 = FakeTradingCloudRepository(boundUid = "uid_alpha")
        val repoB = FakeTradingCloudRepository(boundUid = "uid_beta")

        assertNotEquals(repoA1.sessionGenerationId, repoA2.sessionGenerationId)
        assertTrue(repoA1.isSessionCurrent())
        assertTrue(repoB.isSessionCurrent())

        // Simulate auth switch to uid_beta: repoA1 must reject operations
        repoA1.activeAuthUid = "uid_beta"
        assertFalse(repoA1.isSessionCurrent())

        runTest {
            assertTrue(repoA1.recordTrade("BTC", "BUY", "MARKET", 100.0, 1.0, 100.0, 0.1, 0.0, 0.0, 0.9, "test", "now").isFailure)
            assertTrue(repoA1.fetchAccountOnceStrict().exceptionOrNull() is SessionMismatchException)
        }
    }

    @Test
    fun t11_quoteProvenanceRejectsSimulatedCatalogMissingAndInvalidQuotes() {
        val validKraken = fakeQuote("BTC", 95000.0, sourceName = "Kraken 1m")
        val validYahoo = fakeQuote("NVDA", 140.0, sourceName = "Yahoo 1m")
        val simulated = fakeQuote(
            "BTC",
            96450.0,
            sourceName = SyncDiagnostics.SIMULATED_SOURCE_LABEL,
            provenanceStatus = QuoteProvenanceStatus.SIMULATED,
            isSimulated = true,
            marketOpen = false
        )
        val catalogQuote = fakeQuote(
            "AAPL",
            228.40,
            sourceName = "Catalog",
            provenanceStatus = QuoteProvenanceStatus.SIMULATED,
            isSimulated = true
        )
        val disguisedCatalog = fakeQuote(
            "MSFT",
            442.10,
            sourceName = "SIMULATED / NOT LIVE",
            provenanceStatus = QuoteProvenanceStatus.LIVE_PROVIDER,
            isSimulated = false
        )
        val zeroPrice = fakeQuote("ETH", 0.0, sourceName = "Kraken 1m")
        val nanPrice = fakeQuote("SOL", Double.NaN, sourceName = "Kraken 1m")
        val staleQuote = fakeQuote(
            "SPY",
            580.0,
            sourceName = "Yahoo 1m",
            provenanceStatus = QuoteProvenanceStatus.STALE
        )

        assertTrue(SyncDiagnostics.isProviderQuote(validKraken))
        assertTrue(SyncDiagnostics.isProviderQuote(validYahoo))
        assertFalse(SyncDiagnostics.isProviderQuote(null))
        assertFalse(SyncDiagnostics.isProviderQuote(simulated))
        assertFalse(SyncDiagnostics.isProviderQuote(catalogQuote))
        assertFalse(SyncDiagnostics.isProviderQuote(disguisedCatalog))
        assertFalse(SyncDiagnostics.isProviderQuote(zeroPrice))
        assertFalse(SyncDiagnostics.isProviderQuote(nanPrice))
        assertFalse(SyncDiagnostics.isProviderQuote(staleQuote))

        assertEquals(SyncDiagnostics.NO_LIVE_QUOTE_LABEL, SyncDiagnostics.displaySourceLabel(null))
        assertEquals(SyncDiagnostics.SIMULATED_SOURCE_LABEL, SyncDiagnostics.displaySourceLabel(simulated))
        assertEquals("STALE / UNCONFIRMED", SyncDiagnostics.displaySourceLabel(staleQuote))
        assertEquals("Kraken 1m", SyncDiagnostics.displaySourceLabel(validKraken))

        assertFalse(SyncDiagnostics.hasAnyProviderQuote(mapOf("BTC" to simulated, "AAPL" to catalogQuote)))
        assertTrue(SyncDiagnostics.hasAnyProviderQuote(mapOf("BTC" to simulated, "NVDA" to validYahoo)))
    }

    @Test
    fun t15_errorSanitizerStripsPiiPathsAndSecretsAndWebhookValidatorEnforcesHttpsPublicHosts() {
        val secretLeak = SecurityException("UID=secretUser123 email=whale@private.com path=/users/secretUser123/account/main token=abc999")
        val payload = buildSanitizedFirestoreErrorPayload(
            exception = secretLeak,
            operationType = OperationType.GET,
            path = "/users/secretUser123/account/main",
            authPresent = true
        )
        assertFalse(payload.contains("secretUser123"))
        assertFalse(payload.contains("whale@private.com"))
        assertFalse(payload.contains("/users/"))
        assertFalse(payload.contains("abc999"))
        assertTrue(payload.contains("firestore_op=GET"))
        assertTrue(payload.contains("path_present=true"))
        assertTrue(payload.contains("auth_present=true"))

        // Scope keys are deterministic and non-reversible (never raw UID)
        val keyA = SyncDiagnostics.scopeKeyForUid("user_alpha_secret")
        val keyB = SyncDiagnostics.scopeKeyForUid("user_beta_secret")
        assertNotEquals(keyA, keyB)
        assertFalse(keyA.contains("user_alpha_secret"))
        assertEquals("unauthenticated", SyncDiagnostics.scopeKeyForUid(null))

        // Public HTTPS webhook validation
        assertTrue(DeepLearningAnalyticsExportManager.isValidWebhookUrl(""))
        assertTrue(DeepLearningAnalyticsExportManager.isValidWebhookUrl("https://hooks.example.org/telemetry"))
        assertFalse(DeepLearningAnalyticsExportManager.isValidWebhookUrl("http://hooks.example.org/telemetry"))
        assertFalse(DeepLearningAnalyticsExportManager.isValidWebhookUrl("https://localhost:8443/hook"))
        assertFalse(DeepLearningAnalyticsExportManager.isValidWebhookUrl("https://127.0.0.1/hook"))
        assertFalse(DeepLearningAnalyticsExportManager.isValidWebhookUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(DeepLearningAnalyticsExportManager.isValidWebhookUrl("https://10.0.0.12/hook"))
    }
}
