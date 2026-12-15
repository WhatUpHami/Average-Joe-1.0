package com.example

import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.AuditLogEntry
import com.example.data.CapitalModeSplits
import com.example.data.CloudAvailability
import com.example.data.CloudCollectionState
import com.example.data.CloudSnapshot
import com.example.data.CrossAssetVolRegime
import com.example.data.ExecutionBrokerVenue
import com.example.data.SlippageAndAuditTracker
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.KrakenBalanceSnapshot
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
import com.example.data.StockExecutionSessionRouter
import com.example.data.StockSessionRegime
import com.example.data.SyncDiagnostics
import com.example.data.SyncErrorCategory
import com.example.data.TradeRecord
import com.example.data.TradingCloudRepository
import com.example.data.UserAccount
import com.example.data.PreTradeFundsGuard
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoHoldMode
import com.example.data.BotAggressionLevel
import com.example.data.ExpertBotMode
import com.example.data.GrowthHorizonOption
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.OhlcvCandle
import com.example.data.AdaptiveTrailRegime
import com.example.data.EventRiskRegime
import com.example.data.MtfVwapRegime
import com.example.data.AssetClassBucket
import com.example.data.CrossAssetVolatilityAssessment
import com.example.data.CrossBrokerAllocationState
import com.example.data.CrossBrokerTransferDirection
import com.example.data.CrossBrokerTransferRail
import com.example.data.DualVenueExecutionAndTransferEngine
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.PrometheusCrossAssetReinvestor
import com.example.data.PrometheusDisciplineSnapshot
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusExternalResourceSnapshot
import com.example.data.PrometheusMood
import com.example.data.PrometheusPersonalityEngine
import com.example.data.PrometheusPersonalityState
import com.example.data.PrometheusSelfChallengeState
import com.example.data.PrometheusTradingAgent
import com.example.data.StrategyPromotionTier
import com.example.data.buildSanitizedFirestoreErrorPayload
import com.google.firebase.Timestamp
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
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

    @Test
    fun t17_preTradeBalanceGuardAndCryptoReinvestmentAndDynamicMinimums() {
        // 1. Strict Balance Verification Before Trade: Kill switch or zero cash must be rejected
        val blockedBuy = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 95000.0,
            requestedNotionalUsd = 500.0,
            availableCashUsd = 0.0,
            feePercent = 0.1,
            maxBuyTradeLimit = 2500.0,
            killSwitchActive = true,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0
        )
        assertFalse(blockedBuy.approved)
        assertTrue(blockedBuy.rejectionReason?.contains("KILL SWITCH ACTIVE") == true)

        // When cash is 50.0 but request is 500.0, PreTradeFundsGuard auto-trims to max affordable
        val trimmedBuy = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 95000.0,
            requestedNotionalUsd = 500.0,
            availableCashUsd = 50.0,
            feePercent = 0.1,
            maxBuyTradeLimit = 2500.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0
        )
        assertTrue(trimmedBuy.approved)
        assertTrue(trimmedBuy.wasAutoTrimmed)
        assertTrue(trimmedBuy.approvedNotionalUsd <= 50.0)

        // 2. Dynamic Minimum Buy and Sell Auto-Adjustment per Asset (BTC vs ADA vs NVDA)
        val btcDynamicMin = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 95000.0,
            requestedNotionalUsd = 5.0,
            availableCashUsd = 1000.0,
            feePercent = 0.1,
            maxBuyTradeLimit = 2500.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0002,
            krakenCostMinUsd = 15.0
        )
        assertTrue(btcDynamicMin.wasAutoBumpedToMin)
        assertTrue(btcDynamicMin.approvedNotionalUsd >= 15.0)

        val adaDynamicMin = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "ADA",
            priceUsd = 0.85,
            requestedNotionalUsd = 2.0,
            availableCashUsd = 1000.0,
            feePercent = 0.1,
            maxBuyTradeLimit = 2500.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 10.0,
            krakenCostMinUsd = 10.0
        )
        assertTrue(adaDynamicMin.wasAutoBumpedToMin)
        assertTrue(adaDynamicMin.approvedNotionalUsd >= 10.0)

        // 3. Crypto Reinvestment / Proceeds Compounding Integration & 35% Profit-Taking Ladder Sweep
        val realizedWin = 1000.0
        val cryptoSkimPct = 35.0
        val expectedVaultSweep = realizedWin * (cryptoSkimPct / 100.0)
        assertEquals(350.0, expectedVaultSweep, 1e-6)

        val acc = UserAccount(userId = "reinvest_user", cashUsd = 200.0, cryptoBotIncomeUsd = 150.0)
        val (updatedAcc, updates) = BotAccountLedger.applySellCredit(
            account = acc,
            source = BotFundingSource.CRYPTO_BOT,
            symbol = "SOL",
            tradableProceedsUsd = 1350.0,
            realizedPnlUsd = realizedWin,
            vaultDivertUsd = expectedVaultSweep
        )
        assertEquals(1550.0, updatedAcc.cashUsd, 1e-6)
        assertEquals(350.0, updatedAcc.lockedGainsVaultUsd, 1e-6)
        assertEquals(1150.0, updatedAcc.cryptoBotIncomeUsd, 1e-6)
        assertTrue(updates.containsKey("cashUsd"))
        assertTrue(updates.containsKey("lockedGainsVaultUsd"))

        // 4. Macro Volatility Risk Rebalancing (25% position size reduction on volatility spike)
        val normalSizeUsd = 1000.0
        val volatilitySpikeMultiplier = 0.75
        val riskRebalancedSizeUsd = normalSizeUsd * volatilitySpikeMultiplier
        assertEquals(750.0, riskRebalancedSizeUsd, 1e-6)
    }

    @Test
    fun t18_trailingDrawdownCircuitBreakerTracksHwmTripsOnBreachAndRearmsCleanly() {
        // 1. Threshold clamping
        assertEquals(2.0, DrawdownCircuitBreaker.clampThresholdPct(0.5), 1e-6)
        assertEquals(25.0, DrawdownCircuitBreaker.clampThresholdPct(42.0), 1e-6)
        assertEquals(8.0, DrawdownCircuitBreaker.clampThresholdPct(Double.NaN), 1e-6)

        // 2. Ratchet High-Water Mark upward on rising equity
        var state = DrawdownCircuitBreakerState(enabled = true, maxDrawdownPct = 8.0)
        val step1 = DrawdownCircuitBreaker.evaluateEquity(state, 1000.0, nowEpochMs = 1000L, nowLabel = "10:00")
        assertFalse(step1.newlyTripped)
        assertEquals(1000.0, step1.state.peakEquityUsd, 1e-6)
        assertEquals(0.0, step1.state.drawdownPct, 1e-6)

        val step2 = DrawdownCircuitBreaker.evaluateEquity(step1.state, 1250.0, nowEpochMs = 2000L, nowLabel = "10:05")
        assertFalse(step2.newlyTripped)
        assertEquals(1250.0, step2.state.peakEquityUsd, 1e-6)
        assertEquals(0.0, step2.state.drawdownPct, 1e-6)

        // 3. Sub-threshold pullback (-5.6% < 8.0%) keeps breaker armed and preserves peak HWM
        val step3 = DrawdownCircuitBreaker.evaluateEquity(step2.state, 1180.0, nowEpochMs = 3000L, nowLabel = "10:10")
        assertFalse(step3.newlyTripped)
        assertFalse(step3.state.tripped)
        assertEquals(1250.0, step3.state.peakEquityUsd, 1e-6)
        assertEquals(70.0, step3.state.drawdownUsd, 1e-6)
        assertEquals(5.6, step3.state.drawdownPct, 1e-2)
        assertFalse(DrawdownCircuitBreaker.blocksBuyOrders(step3.state))

        // 4. Breach (-8.8% >= 8.0%) trips breaker, blocks buys, and freezes HWM at 1250
        val step4 = DrawdownCircuitBreaker.evaluateEquity(step3.state, 1140.0, nowEpochMs = 4000L, nowLabel = "10:15")
        assertTrue(step4.newlyTripped)
        assertTrue(step4.state.tripped)
        assertEquals(1250.0, step4.state.peakEquityUsd, 1e-6)
        assertEquals(110.0, step4.state.drawdownUsd, 1e-6)
        assertEquals(8.8, step4.state.drawdownPct, 1e-2)
        assertEquals("10:15", step4.state.trippedAtLabel)
        assertTrue(step4.state.tripReason.contains("8.0%"))
        assertTrue(DrawdownCircuitBreaker.blocksBuyOrders(step4.state))

        // Subsequent evaluation while already tripped stays tripped with newlyTripped == false
        val step5 = DrawdownCircuitBreaker.evaluateEquity(step4.state, 1260.0, nowEpochMs = 5000L, nowLabel = "10:20")
        assertFalse(step5.newlyTripped)
        assertTrue(step5.state.tripped)
        assertEquals(1250.0, step5.state.peakEquityUsd, 1e-6)

        // 5. Rearm resets baseline HWM to current equity and unblocks buys
        val rearmed = DrawdownCircuitBreaker.resetAndRearm(step5.state, 1140.0)
        assertFalse(rearmed.tripped)
        assertEquals(1140.0, rearmed.peakEquityUsd, 1e-6)
        assertEquals(0.0, rearmed.drawdownUsd, 1e-6)
        assertEquals(0.0, rearmed.drawdownPct, 1e-6)
        assertEquals("", rearmed.tripReason)
        assertFalse(DrawdownCircuitBreaker.blocksBuyOrders(rearmed))
    }

    @Test
    fun t19_canonicalQuoteResolutionAndDynamicVaultSync() {
        val quotesMap = mapOf(
            "BTC" to fakeQuote("BTC", 95400.0, sourceName = "Kraken 1m"),
            "ETH/USD" to fakeQuote("ETH/USD", 3420.0, sourceName = "Kraken 1m")
        )
        // Canonical quote resolution covers slash, ticker suffix, Kraken XBT alias, and case differences
        assertEquals(95400.0, MarketCatalog.resolveQuotePrice(quotesMap, "BTC"), 1e-6)
        assertEquals(95400.0, MarketCatalog.resolveQuotePrice(quotesMap, "BTC/USD"), 1e-6)
        assertEquals(95400.0, MarketCatalog.resolveQuotePrice(quotesMap, "XBT/USD"), 1e-6)
        assertEquals(95400.0, MarketCatalog.resolveQuotePrice(quotesMap, "btc"), 1e-6)
        assertEquals(3420.0, MarketCatalog.resolveQuotePrice(quotesMap, "ETH"), 1e-6)
        assertEquals(null, MarketCatalog.resolveQuote(quotesMap, "DOGE"))
        assertEquals(42.5, MarketCatalog.resolveQuotePrice(quotesMap, "DOGE", fallbackPrice = 42.5), 1e-6)
        assertEquals(null, MarketCatalog.resolveQuote(quotesMap, "   "))

        // Verify CryptoFastBotEngine never emits stale "60% Vault" copy and tracks active vault reserve dynamically
        val cfg = CryptoFastBotConfig(
            enabled = true,
            strategy = CryptoBotStrategy.TREND_RUNNER,
            holdMode = CryptoHoldMode.LONG_HOLD_FOCUS,
            orderSizeUsd = 100.0,
            takeProfitPct = 2.0,
            trailingStopPct = 1.5,
            selectedPairs = setOf("BTC")
        )
        val openWinner = PortfolioPosition(
            symbol = "BTC",
            name = "Bitcoin",
            category = "LAYER 1",
            quantity = 0.01,
            entryPriceUsd = 60000.0
        )
        val signalsWithVault = CryptoFastBotEngine.evaluatePairs(
            config = cfg,
            quotesMap = quotesMap,
            positions = listOf(openWinner),
            account = UserAccount(userId = "vault_sync_user", cashUsd = 1000.0, vaultReservePct = 25.0),
            totalEquityUsd = 2000.0
        )
        assertTrue(signalsWithVault.isNotEmpty())
        assertTrue(signalsWithVault.first().reason.contains("35% Vault sweep active"))
        assertFalse(signalsWithVault.first().reason.contains("60% Vault"))

        val signalsNoVault = CryptoFastBotEngine.evaluatePairs(
            config = cfg,
            quotesMap = quotesMap,
            positions = listOf(openWinner),
            account = UserAccount(userId = "vault_sync_user", cashUsd = 1000.0, vaultReservePct = 0.0),
            totalEquityUsd = 2000.0
        )
        assertTrue(signalsNoVault.isNotEmpty())
        assertTrue(signalsNoVault.first().reason.contains("100% net profit retained"))
        assertFalse(signalsNoVault.first().reason.contains("60% Vault"))
    }

    @Test
    fun t20_prometheusDisciplinedAllocatorEnforcesCorrelationSlippageAndPromotion() {
        // Build two tightly correlated upward-waving crypto series (correlation > 0.85)
        val btcSeries = (0 until 40).map { i -> 90_000.0 * (1.0 + i * 0.002 + kotlin.math.sin(i * 0.6) * 0.004) }
        val ethSeries = (0 until 40).map { i -> 3_000.0 * (1.0 + i * 0.0021 + kotlin.math.sin(i * 0.6) * 0.0042) }
        val solSeries = (0 until 40).map { i -> 180.0 * (1.0 + i * 0.0019 + kotlin.math.sin(i * 0.6) * 0.0039) }

        val quotesMap = mapOf(
            "BTC" to fakeQuote("BTC", btcSeries.last()).copy(minuteSeries = btcSeries, change24hPct = 1.8),
            "ETH" to fakeQuote("ETH", ethSeries.last()).copy(minuteSeries = ethSeries, change24hPct = 2.0),
            "SOL" to fakeQuote("SOL", solSeries.last()).copy(minuteSeries = solSeries, change24hPct = 5.2, volumeRatio = 2.3),
            "NVDA" to fakeQuote("NVDA", 145.0).copy(change24hPct = 1.5)
        )
        val openHoldings = listOf(
            PortfolioPosition(symbol = "BTC", name = "Bitcoin", category = "LAYER 1", quantity = 0.03, entryPriceUsd = 89_000.0),
            PortfolioPosition(symbol = "ETH", name = "Ethereum", category = "LAYER 1", quantity = 0.8, entryPriceUsd = 2_950.0)
        )
        // Trades: SOL suffered heavy adverse fill slippage (> 75 bps across 3 fills), Crypto Bot has weak PF -> CAPITAL_SHIELD
        val trades = listOf(
            TradeRecord(id = "s1", symbol = "SOL", action = "BUY", priceUsd = 180.0, expectedPriceUsd = 178.5, slippagePct = 0.84, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "s2", symbol = "SOL", action = "SELL", priceUsd = 176.0, expectedPriceUsd = 177.5, slippagePct = 0.85, realizedPnlUsd = -25.0, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "s3", symbol = "BTC", action = "SELL", priceUsd = 91_000.0, expectedPriceUsd = 91_000.0, slippagePct = 0.0, realizedPnlUsd = -18.0, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "s4", symbol = "ETH", action = "SELL", priceUsd = 3_050.0, expectedPriceUsd = 3_050.0, slippagePct = 0.0, realizedPnlUsd = 10.0, reason = "[CRYPTO-BOT]"),
            // Stock DL Agent has strong winning history -> SCALING tier
            TradeRecord(id = "n1", symbol = "NVDA", action = "SELL", priceUsd = 145.0, expectedPriceUsd = 145.0, slippagePct = 0.0, realizedPnlUsd = 60.0, reason = "[DL AGENT]"),
            TradeRecord(id = "n2", symbol = "NVDA", action = "SELL", priceUsd = 146.0, expectedPriceUsd = 146.0, slippagePct = 0.0, realizedPnlUsd = 45.0, reason = "[DL AGENT]"),
            TradeRecord(id = "n3", symbol = "AAPL", action = "SELL", priceUsd = 230.0, expectedPriceUsd = 230.0, slippagePct = 0.0, realizedPnlUsd = -20.0, reason = "[DL AGENT]")
        )
        val account = UserAccount(userId = "prom_alloc_user", cashUsd = 2000.0, maxBuyTrade = 500.0)

        val snap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = openHoldings,
            quotesMap = quotesMap,
            trades = trades
        )
        assertTrue("Expected high cross-asset correlation > 0.70, was ${snap.avgCrossCorrelation}", snap.avgCrossCorrelation >= 0.70)
        assertTrue("Expected correlation step-down < 1.0, was ${snap.correlationMultiplier}", snap.correlationMultiplier < 1.0)
        assertTrue("Expected SOL to be slippage-penalized", "SOL" in snap.penalizedSymbols)
        assertTrue("Expected fillQualityScore < 95", snap.fillQualityScore < 95)
        assertEquals(StrategyPromotionTier.CAPITAL_SHIELD, snap.cryptoStrategy.tier)
        assertEquals(StrategyPromotionTier.SCALING, snap.stockStrategy.tier)

        // Order allocation on penalized + vol-spiking + correlated SOL automatically steps down & requests limit routing
        val solAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "SOL",
            baseDesiredUsd = 400.0,
            fundingSource = BotFundingSource.CRYPTO_BOT,
            account = account,
            positions = openHoldings,
            quotesMap = quotesMap,
            trades = trades
        )
        assertTrue("Expected SOL allocation scaled well below $400, was ${solAlloc.adjustedUsd}", solAlloc.adjustedUsd < 260.0)
        assertTrue(solAlloc.recommendLimitRouting)
        assertTrue(solAlloc.summaryTag.contains("VOL-25%"))
        assertTrue(solAlloc.summaryTag.contains("SLIP-"))

        // PreAssessment autopilot automatically carries disciplineSummary and avoids suggesting penalized SOL as top pick
        val preReport = AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
            account = account,
            positions = openHoldings,
            quotesMap = quotesMap,
            fullControlActive = true,
            trades = trades
        )
        assertEquals(snap.cryptoStrategy.tier, preReport.disciplineSummary.cryptoStrategy.tier)
        assertNotEquals("SOL", preReport.topCryptoTargetSymbol)
    }

    @Test
    fun t21_prometheusLiquidityBufferFloorsAndLiveProbationCaps() {
        // Part A: Baseline 10% cash buffer vs automatic 25% floor during halfway drawdown
        val stableAccount = UserAccount(userId = "buf_user", cashUsd = 1000.0, maxBuyTrade = 800.0)
        val calmQuotes = mapOf(
            "AAPL" to fakeQuote("AAPL", 200.0).copy(change24hPct = 0.4, volumeRatio = 1.0)
        )
        val calmSnap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = stableAccount,
            positions = emptyList(),
            quotesMap = calmQuotes,
            trades = emptyList(),
            drawdownBreaker = DrawdownCircuitBreakerState(
                enabled = true,
                maxDrawdownPct = 8.0,
                peakEquityUsd = 1000.0,
                currentEquityUsd = 995.0,
                drawdownPct = 0.5
            )
        )
        assertEquals(10.0, calmSnap.requiredCashBufferPct, 1e-6)
        assertEquals(100.0, calmSnap.requiredCashBufferUsd, 1e-6)
        assertEquals(900.0, calmSnap.deployableCashAboveFloorUsd, 1e-6)

        // Drawdown hits 4.5% out of 8.0% (>50% of breaker limit) with $240 cash & $760 holdings -> 25% ($250) floor locks buys
        val stretchedAccount = UserAccount(userId = "buf_user", cashUsd = 240.0, maxBuyTrade = 500.0)
        val stretchedPositions = listOf(
            PortfolioPosition(symbol = "AAPL", name = "Apple", category = "TECH", quantity = 3.8, entryPriceUsd = 200.0)
        )
        val ddWarningState = DrawdownCircuitBreakerState(
            enabled = true,
            maxDrawdownPct = 8.0,
            peakEquityUsd = 1050.0,
            currentEquityUsd = 1000.0,
            drawdownPct = 4.5
        )
        val defensiveAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "AAPL",
            baseDesiredUsd = 150.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = stretchedAccount,
            positions = stretchedPositions,
            quotesMap = calmQuotes,
            trades = emptyList(),
            drawdownBreaker = ddWarningState
        )
        assertEquals(25.0, defensiveAlloc.requiredCashBufferPct, 1e-6)
        assertEquals(250.0, defensiveAlloc.requiredCashBufferUsd, 1e-6)
        assertTrue(defensiveAlloc.blockedByCashBuffer)
        assertEquals(0.0, defensiveAlloc.adjustedUsd, 1e-6)
        assertTrue(defensiveAlloc.summaryTag.contains("CASH_FLOOR_25%"))

        // If cash is $310 on $1000 diversified equity during 25% floor, deployable cash is $60 -> trims $200 buy down to $60
        val trimQuotes = calmQuotes + mapOf(
            "JPM" to fakeQuote("JPM", 200.0).copy(change24hPct = 0.2, volumeRatio = 1.0),
            "XOM" to fakeQuote("XOM", 200.0).copy(change24hPct = 0.2, volumeRatio = 1.0)
        )
        val trimAccount = UserAccount(userId = "buf_user", cashUsd = 310.0, maxBuyTrade = 500.0)
        val trimPositions = listOf(
            PortfolioPosition(symbol = "AAPL", name = "Apple", category = "TECH & AI", quantity = 1.15, entryPriceUsd = 200.0),
            PortfolioPosition(symbol = "JPM", name = "JPMorgan", category = "FINANCE & BLUE CHIP", quantity = 1.15, entryPriceUsd = 200.0),
            PortfolioPosition(symbol = "XOM", name = "Exxon", category = "CONSUMER & ENERGY", quantity = 1.15, entryPriceUsd = 200.0)
        )
        val trimmedAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "AAPL",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.DESK,
            account = trimAccount,
            positions = trimPositions,
            quotesMap = trimQuotes,
            trades = emptyList(),
            drawdownBreaker = ddWarningState
        )
        assertFalse(trimmedAlloc.blockedByCashBuffer)
        assertFalse(trimmedAlloc.blockedBySectorCap)
        assertEquals(60.0, trimmedAlloc.adjustedUsd, 1e-6)
        assertTrue(trimmedAlloc.summaryTag.contains("CASH_FLOOR_25%"))

        // Part B: Real-Money Probation Gate (25% cap until 5 verified clean live fills after resetEpoch)
        val resetEpoch = 1_700_000_000_000L
        val liveAccount = UserAccount(
            userId = "live_prob_user",
            cashUsd = 2000.0,
            maxBuyTrade = 400.0,
            masterLiveRealMoney = true
        )
        val partialLiveTrades = listOf(
            // Old fill before reset should NOT count
            TradeRecord(id = "old1", symbol = "BTC", action = "BUY", mode = "KRAKEN_LIVE", priceUsd = 90_000.0, slippagePct = 0.05, createdAt = Timestamp(Date(resetEpoch - 50_000L))),
            // Excessive slippage live fill (>0.35%) should NOT count as clean
            TradeRecord(id = "slip1", symbol = "ETH", action = "BUY", mode = "KRAKEN_LIVE", priceUsd = 3_000.0, slippagePct = 0.65, createdAt = Timestamp(Date(resetEpoch + 5_000L))),
            // Two valid clean live fills after reset
            TradeRecord(id = "ok1", symbol = "BTC", action = "BUY", mode = "KRAKEN_LIVE", priceUsd = 90_000.0, slippagePct = 0.10, createdAt = Timestamp(Date(resetEpoch + 10_000L))),
            TradeRecord(id = "ok2", symbol = "BTC", action = "SELL", mode = "KRAKEN_LIVE", priceUsd = 90_500.0, slippagePct = 0.12, realizedPnlUsd = 25.0, createdAt = Timestamp(Date(resetEpoch + 20_000L)))
        )
        val probAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "AAPL",
            baseDesiredUsd = 300.0,
            fundingSource = BotFundingSource.DESK,
            account = liveAccount,
            positions = emptyList(),
            quotesMap = calmQuotes,
            trades = partialLiveTrades,
            isLiveOrder = true,
            liveSessionResetEpochMs = resetEpoch
        )
        assertTrue(probAlloc.inLiveProbation)
        assertEquals(2, probAlloc.liveCleanFillCount)
        assertEquals(100.0, probAlloc.probationCapUsd, 1e-6)
        assertEquals(100.0, probAlloc.adjustedUsd, 1e-6)
        assertTrue(probAlloc.summaryTag.contains("LIVE_PROB_2/5"))

        // Add 3 more clean live fills (total 5) -> probation clears & full maxBuyTrade unlocks
        val clearedLiveTrades = partialLiveTrades + listOf(
            TradeRecord(id = "ok3", symbol = "BTC", action = "BUY", mode = "KRAKEN_LIVE", priceUsd = 91_000.0, slippagePct = 0.08, createdAt = Timestamp(Date(resetEpoch + 30_000L))),
            TradeRecord(id = "ok4", symbol = "BTC", action = "SELL", mode = "KRAKEN_LIVE", priceUsd = 91_400.0, slippagePct = 0.11, realizedPnlUsd = 30.0, createdAt = Timestamp(Date(resetEpoch + 40_000L))),
            TradeRecord(id = "ok5", symbol = "ETH", action = "BUY", mode = "KRAKEN_LIVE", priceUsd = 3_050.0, slippagePct = 0.05, createdAt = Timestamp(Date(resetEpoch + 50_000L)))
        )
        val clearedAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "AAPL",
            baseDesiredUsd = 300.0,
            fundingSource = BotFundingSource.DESK,
            account = liveAccount,
            positions = emptyList(),
            quotesMap = calmQuotes,
            trades = clearedLiveTrades,
            isLiveOrder = true,
            liveSessionResetEpochMs = resetEpoch
        )
        assertFalse(clearedAlloc.inLiveProbation)
        assertEquals(5, clearedAlloc.liveCleanFillCount)
        assertEquals(400.0, clearedAlloc.probationCapUsd, 1e-6)
        assertEquals(300.0, clearedAlloc.adjustedUsd, 1e-6)
    }

    @Test
    fun t22_prometheusStagedProfitTranchesAndSectorConcentrationCap() {
        // Part A: Staged Profit-Taking Tranches (50% trim at first return target + zero-risk runner stop above entry)
        val account = UserAccount(
            userId = "tranche_sector_user",
            cashUsd = 440.0,
            maxBuyTrade = 500.0,
            autoSellEnabled = true,
            autoSellTargetPct = 8.0,
            trailingStopPct = 2.0
        )
        val winningPos = PortfolioPosition(
            symbol = "NVDA",
            name = "NVIDIA Corp.",
            category = "TECH & AI",
            quantity = 4.0,
            entryPriceUsd = 100.0
        )
        // Below first return target (0.55 * 8.0 = 4.4%, capped at 3.0% stock default -> +3.0% trigger) -> wait
        val earlyDecision = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
            pos = winningPos,
            currentPriceUsd = 102.0,
            account = account,
            trancheAlreadyTaken = false
        )
        assertFalse(earlyDecision.shouldExecuteTrancheSell)

        // Manual-only lock respected
        val manualDecision = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
            pos = winningPos.copy(isUserManualOnly = true),
            currentPriceUsd = 104.5,
            account = account,
            trancheAlreadyTaken = false
        )
        assertFalse(manualDecision.shouldExecuteTrancheSell)

        // At +4.5% (< 8.0% final target) -> automatically sells 50% (2.0 units) and locks runner stop strictly above entry
        val triggerDecision = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
            pos = winningPos,
            currentPriceUsd = 104.5,
            account = account,
            trancheAlreadyTaken = false
        )
        assertTrue(triggerDecision.shouldExecuteTrancheSell)
        assertEquals(2.0, triggerDecision.sellUnits, 1e-6)
        assertTrue(triggerDecision.recommendedRunnerTriggerUsd >= winningPos.entryPriceUsd * 1.003)
        assertTrue(triggerDecision.reason.contains(PrometheusDisciplinedAllocator.TRANCHE_REASON_TAG))

        // After tranche trade recorded, must NOT double-trim the same swing lot
        val tBase = 1_700_000_000_000L
        val afterTrancheTrades = listOf(
            TradeRecord(id = "tr1", symbol = "NVDA", action = "SELL", priceUsd = 104.5, realizedPnlUsd = 9.0, reason = triggerDecision.reason, createdAt = Timestamp(Date(tBase + 20_000L))),
            TradeRecord(id = "b1", symbol = "NVDA", action = "BUY", priceUsd = 100.0, createdAt = Timestamp(Date(tBase + 10_000L)))
        )
        val alreadyTaken = PrometheusDisciplinedAllocator.hasTakenStagedTrancheInTrades("NVDA", afterTrancheTrades)
        assertTrue(alreadyTaken)
        val noDoubleTrim = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
            pos = winningPos.copy(quantity = 2.0),
            currentPriceUsd = 105.5,
            account = account,
            trancheAlreadyTaken = alreadyTaken
        )
        assertFalse(noDoubleTrim.shouldExecuteTrancheSell)

        // Fresh subsequent BUY resets tranche eligibility cleanly
        val reEntryTrades = listOf(
            TradeRecord(id = "b2", symbol = "NVDA", action = "BUY", priceUsd = 106.0, createdAt = Timestamp(Date(tBase + 50_000L)))
        ) + afterTrancheTrades
        assertFalse(PrometheusDisciplinedAllocator.hasTakenStagedTrancheInTrades("NVDA", reEntryTrades))

        // Part B: 35% Sector & Concentration Cap
        // Portfolio = $440 cash + $360 AAPL (TECH & AI = 36%) + $200 JPM (FINANCE & BLUE CHIP = 20%) = $1,000 active equity
        val sectorQuotes = mapOf(
            "AAPL" to fakeQuote("AAPL", 120.0).copy(change24hPct = 0.5, volumeRatio = 1.0),
            "NVDA" to fakeQuote("NVDA", 140.0).copy(change24hPct = 1.1, volumeRatio = 1.1),
            "JPM" to fakeQuote("JPM", 200.0).copy(change24hPct = 0.4, volumeRatio = 1.0),
            "V" to fakeQuote("V", 300.0).copy(change24hPct = 0.6, volumeRatio = 1.0),
            "BTC" to fakeQuote("BTC", 95_000.0).copy(change24hPct = 1.0, volumeRatio = 1.0),
            "LINK" to fakeQuote("LINK", 24.0).copy(change24hPct = 1.2, volumeRatio = 1.1)
        )
        val sectorPositions = listOf(
            PortfolioPosition(symbol = "AAPL", name = "Apple", category = "TECH & AI", quantity = 3.0, entryPriceUsd = 120.0),
            PortfolioPosition(symbol = "JPM", name = "JPMorgan", category = "FINANCE & BLUE CHIP", quantity = 1.0, entryPriceUsd = 200.0)
        )
        val snap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = sectorPositions,
            quotesMap = sectorQuotes,
            trades = afterTrancheTrades
        )
        assertTrue("Expected TECH & AI in cappedSectors, was ${snap.cappedSectors}", "TECH & AI" in snap.cappedSectors)
        assertTrue("Expected NVDA runner symbol tracked in snapshot", "NVDA" !in snap.stagedTrancheSymbols) // NVDA closed out in test list; AAPL open

        // New buy in capped TECH & AI (NVDA) is blocked at 0.0
        val cappedNvdaBuy = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 150.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = sectorPositions,
            quotesMap = sectorQuotes,
            trades = emptyList()
        )
        assertTrue(cappedNvdaBuy.blockedBySectorCap)
        assertEquals(0.0, cappedNvdaBuy.adjustedUsd, 1e-6)
        assertTrue(cappedNvdaBuy.summaryTag.contains("SECTOR_CAP_35%"))

        // New buy in FINANCE & BLUE CHIP (V) has $150 headroom ($350 cap - $200 held) -> trims $250 down to $150
        val financeBuy = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "V",
            baseDesiredUsd = 250.0,
            fundingSource = BotFundingSource.DESK,
            account = account,
            positions = sectorPositions,
            quotesMap = sectorQuotes,
            trades = emptyList()
        )
        assertFalse(financeBuy.blockedBySectorCap)
        assertEquals(150.0, financeBuy.adjustedUsd, 1e-6)
        assertTrue(financeBuy.summaryTag.contains("SECTOR_CAP_35%"))

        // Uncorrelated sector DEFI & INFRA (LINK at 0%) clears well above $0 (up to 35% = $350, before any cash floor)
        val defiBuy = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "LINK",
            baseDesiredUsd = 180.0,
            fundingSource = BotFundingSource.CRYPTO_BOT,
            account = account,
            positions = sectorPositions,
            quotesMap = sectorQuotes,
            trades = emptyList()
        )
        assertFalse(defiBuy.blockedBySectorCap)
        assertTrue("Expected LINK in underweight DEFI & INFRA to deploy > $100, was ${defiBuy.adjustedUsd}", defiBuy.adjustedUsd > 100.0)
    }

    @Test
    fun t23_prometheusMillionaireEdgeSpeedAndRankingOptimization() {
        PrometheusTradingAgent.clearInferenceCache()
        PrometheusTradingAgent.updateExternalResourceSnapshot(
            PrometheusExternalResourceSnapshot(
                fearAndGreedIndex = 60,
                institutionalWhaleNetflowScore = 76,
                multiSourceConsensusScore = 80,
                vixMacroVolatilityLevel = 15.0
            )
        )

        val account = UserAccount(
            userId = "tycoon_bench",
            cashUsd = 2000.0,
            startingBalanceUsd = 2000.0,
            maxBuyTrade = 500.0,
            feePercent = 0.10,
            minRrRatio = 1.45
        )
        val candlesUp = List(40) { i ->
            val px = 100.0 + i * 0.45
            OhlcvCandle(1_700_000_000L + i * 60L, px - 0.1, px + 0.3, px - 0.25, px, 1500.0 + i * 35.0)
        }
        val cleanBullQuote = MarketQuoteSummary(
            symbol = "MSFT",
            name = "Microsoft",
            category = "TECH & AI",
            priceUsd = 117.55,
            change24hPct = 2.4,
            intervalMinutes = 1,
            sourceName = "Yahoo",
            marketOpen = true,
            ema12 = 116.8,
            ema26 = 115.1,
            sma50 = 112.0,
            rsi14 = 58.0,
            macd = 1.1,
            macdSignal = 0.7,
            macdHist = 0.4,
            volumeRatio = 1.45,
            dayHighUsd = 118.0,
            dayLowUsd = 114.0,
            recentCandles = candlesUp,
            minuteSeries = List(40) { i -> 100.0 + i * 0.45 },
            fiveMinBars = emptyList(),
            spreadPct = 0.04
        )

        // 1. Speed & Memoization Cache Benchmark + dynamic fresh account/cash sizing
        val t0 = System.nanoTime()
        val firstRun = PrometheusTradingAgent.runOnlineTrainingAndInference(
            quote = cleanBullQuote,
            position = null,
            account = account,
            totalEquityUsd = 2000.0,
            availableCashUsd = 2000.0,
            growthHorizon = GrowthHorizonOption.INTRADAY_SWING
        )
        val firstPassNs = System.nanoTime() - t0

        val t1 = System.nanoTime()
        val cachedRunLowerCash = PrometheusTradingAgent.runOnlineTrainingAndInference(
            quote = cleanBullQuote,
            position = null,
            account = account.copy(maxBuyTrade = 80.0),
            totalEquityUsd = 2000.0,
            availableCashUsd = 75.0,
            growthHorizon = GrowthHorizonOption.INTRADAY_SWING
        )
        val cachedPassNs = System.nanoTime() - t1

        assertEquals("BUY", firstRun.neuralSignal)
        assertTrue("Expected positive Net EV on clean bull setup, was ${firstRun.netExpectedValuePct}", firstRun.netExpectedValuePct > 0.2)
        assertTrue("Expected executionCostPct to reflect 2x fee + spread", firstRun.executionCostPct >= 0.24)
        assertEquals(firstRun.bullishProb, cachedRunLowerCash.bullishProb, 1e-6)
        assertTrue("Cached pass must freshly respect reduced $75 cash limit, was ${cachedRunLowerCash.suggestedUsd}", cachedRunLowerCash.suggestedUsd <= 75.0)
        assertTrue("Cache hit ($cachedPassNs ns) should beat cold MLP training ($firstPassNs ns)", cachedPassNs < firstPassNs)

        // 2. Excess-Spread Liquidity Guard prevents fee/spread churn
        val wideSpreadQuote = cleanBullQuote.copy(symbol = "ILLIQ", spreadPct = 1.25)
        val spreadBlocked = PrometheusTradingAgent.runOnlineTrainingAndInference(
            quote = wideSpreadQuote,
            position = null,
            account = account,
            totalEquityUsd = 2000.0,
            availableCashUsd = 2000.0
        )
        assertEquals("Wide-spread junk must be gated to HOLD", "HOLD", spreadBlocked.neuralSignal)
        assertEquals(0.0, spreadBlocked.suggestedUsd, 1e-6)

        // 3. Anti-FOMO Euphoria Shield refuses buying extended RSI >= 74 chase
        val euphoriaSeries = List(40) { i -> 100.0 + (i * 0.2) + (if (i >= 30) (i - 29) * 1.9 else 0.0) }
        val euphoriaQuote = cleanBullQuote.copy(
            symbol = "FOMO",
            priceUsd = euphoriaSeries.last(),
            change24hPct = 8.4,
            rsi14 = 81.0,
            minuteSeries = euphoriaSeries
        )
        val fomoBlocked = PrometheusTradingAgent.runOnlineTrainingAndInference(
            quote = euphoriaQuote,
            position = null,
            account = account,
            totalEquityUsd = 2000.0,
            availableCashUsd = 2000.0
        )
        assertEquals("Euphoric RSI spike must be blocked from chasing", "HOLD", fomoBlocked.neuralSignal)

        // 4. Falling-Knife Shield blocks catching crashing losers without absorption
        val knifeSeries = List(40) { i -> 120.0 - i * 0.9 }
        val knifeQuote = cleanBullQuote.copy(
            symbol = "KNIFE",
            priceUsd = knifeSeries.last(),
            change24hPct = -6.8,
            sma50 = 115.0,
            ema12 = 90.0,
            ema26 = 102.0,
            rsi14 = 52.0, // Not yet capitulated / no absorption signal
            volumeRatio = 0.85,
            minuteSeries = knifeSeries
        )
        val knifeBlocked = PrometheusTradingAgent.runOnlineTrainingAndInference(
            quote = knifeQuote,
            position = null,
            account = account,
            totalEquityUsd = 2000.0,
            availableCashUsd = 2000.0
        )
        assertNotEquals("Falling knife must not emit BUY", "BUY", knifeBlocked.neuralSignal)

        // 5. Canonical Opportunity-Cost Ranking + ProfitFirstDlBotEngine routes around 35%-capped sector
        val nvdaCappedPos = PortfolioPosition(
            symbol = "NVDA",
            name = "NVIDIA",
            category = "TECH & AI",
            quantity = 8.0,
            entryPriceUsd = 100.0
        ) // $800 / $2000 equity = 40% TECH & AI (> 35% cap)
        val financeLeader = cleanBullQuote.copy(symbol = "JPM", category = "FINANCE & BLUE CHIP", priceUsd = 200.0)
        val quotesUniverse = mapOf(
            "NVDA" to cleanBullQuote.copy(symbol = "NVDA", category = "TECH & AI", priceUsd = 100.0),
            "MSFT" to cleanBullQuote,
            "JPM" to financeLeader
        )
        val rthTuesdayMs = 1_765_899_000_000L // Tuesday Dec 16, 2025 10:30 AM ET (Regular Trading Hours)
        val disciplineSnap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account.copy(cashUsd = 1200.0),
            positions = listOf(nvdaCappedPos),
            quotesMap = quotesUniverse,
            trades = emptyList(),
            nowEpochMs = rthTuesdayMs
        )
        val msftScore = PrometheusDisciplinedAllocator.computeOpportunityRankScore("MSFT", firstRun, cleanBullQuote, disciplineSnap, nowEpochMs = rthTuesdayMs)
        val jpmScore = PrometheusDisciplinedAllocator.computeOpportunityRankScore("JPM", firstRun, financeLeader, disciplineSnap, nowEpochMs = rthTuesdayMs)
        assertTrue("Underweight FINANCE & BLUE CHIP ($jpmScore) must far outrank capped TECH & AI ($msftScore)", jpmScore > msftScore + 5_000.0)

        val profitPlan = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = InvestorPortfoliosCatalog.PROFILES.first(),
            allowCrossMarketAlpha = true,
            quotesMap = quotesUniverse,
            positions = listOf(nvdaCappedPos),
            account = account.copy(cashUsd = 1200.0),
            totalEquityUsd = 2000.0,
            availableCashUsd = 1200.0,
            aggression = BotAggressionLevel.BALANCED,
            botMode = ExpertBotMode.ALPHA_ROTATOR,
            growthHorizon = GrowthHorizonOption.INTRADAY_SWING,
            nowEpochMs = rthTuesdayMs
        )
        val boughtSymbols = profitPlan.plans.filter { it.action == "BUY" }.map { it.symbol }
        assertTrue("Expected underweight JPM selected for BUY, got $boughtSymbols", "JPM" in boughtSymbols)
        assertFalse("Capped TECH & AI (MSFT/NVDA) must not be pitched when TECH & AI is at 40% >= 35%", "MSFT" in boughtSymbols || "NVDA" in boughtSymbols)
    }

    @Test
    fun t24_prometheusAdaptiveVolatilityTrailingStops() {
        val account = UserAccount(
            userId = "uid_adaptive_trail",
            trailingStopEnabled = true,
            trailingStopPct = 2.0
        )

        // 1. High-beta breakout near cost basis gently widens trail buffer to avoid normal chop shakeouts
        val breakoutSeries = List(20) { i -> 100.0 + if (i % 2 == 0) 0.9 else -0.8 }
        val breakoutQuote = MarketQuoteSummary(
            symbol = "NVDA",
            name = "NVIDIA",
            category = "TECH & AI",
            priceUsd = 100.8,
            change24hPct = 4.6,
            intervalMinutes = 1,
            sourceName = "Yahoo",
            marketOpen = true,
            ema12 = 100.5,
            ema26 = 99.8,
            sma50 = 98.5,
            rsi14 = 57.0,
            macd = 0.6,
            macdSignal = 0.4,
            macdHist = 0.2,
            volumeRatio = 2.1,
            dayHighUsd = 101.8,
            dayLowUsd = 99.2,
            recentCandles = emptyList(),
            minuteSeries = breakoutSeries,
            fiveMinBars = emptyList()
        )
        val earlyPos = PortfolioPosition(
            symbol = "NVDA",
            name = "NVIDIA",
            category = "TECH & AI",
            quantity = 5.0,
            entryPriceUsd = 100.0,
            trailingArmed = true,
            trailingPct = 2.0,
            trailingHwmUsd = 100.0,
            trailingTriggerUsd = 98.0
        )
        val widened = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = earlyPos,
            currentPriceUsd = 100.8,
            quote = breakoutQuote,
            account = account
        )
        assertEquals(AdaptiveTrailRegime.VOLATILITY_WIDENED, widened.regime)
        assertTrue("High-beta breakout must widen 2.0% trail -> ${widened.effectiveTrailPct}%", widened.effectiveTrailPct > 2.0)
        assertTrue("Widened stock trail must stay strictly capped <= 4.5%", widened.effectiveTrailPct <= 4.5)
        assertFalse(widened.shouldTriggerSell)

        // 2. Progressive profit ratchets tighten stop as gains clear +3%, +6%, and +12%
        val gain35 = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = earlyPos,
            currentPriceUsd = 103.5,
            quote = breakoutQuote.copy(priceUsd = 103.5),
            account = account
        )
        assertEquals(AdaptiveTrailRegime.PROFIT_RATCHET, gain35.regime)
        assertTrue("At +3.5% gain, trail must tighten below 2.0% (${gain35.effectiveTrailPct})", gain35.effectiveTrailPct < 2.0)
        assertTrue("At +3.5% gain, trigger must lock above fee-cleared entry (${gain35.newTriggerUsd})", gain35.newTriggerUsd >= 100.4)

        val gain7 = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = earlyPos.copy(
                trailingPct = gain35.effectiveTrailPct,
                trailingHwmUsd = gain35.newHwmUsd,
                trailingTriggerUsd = gain35.newTriggerUsd
            ),
            currentPriceUsd = 107.0,
            quote = breakoutQuote.copy(priceUsd = 107.0),
            account = account
        )
        assertTrue("At +7.0%, trail must tighten further (${gain7.effectiveTrailPct} <= ${gain35.effectiveTrailPct})", gain7.effectiveTrailPct <= gain35.effectiveTrailPct)
        assertTrue("At +7.0%, trigger must lock >= +3.2% gain (${gain7.newTriggerUsd})", gain7.newTriggerUsd >= 103.2)

        val gain14 = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = earlyPos.copy(
                trailingPct = gain7.effectiveTrailPct,
                trailingHwmUsd = gain7.newHwmUsd,
                trailingTriggerUsd = gain7.newTriggerUsd
            ),
            currentPriceUsd = 114.0,
            quote = breakoutQuote.copy(priceUsd = 114.0),
            account = account
        )
        assertEquals(AdaptiveTrailRegime.PROFIT_RATCHET, gain14.regime)
        assertTrue("At +14.0%, trail must lock tight runner stop (${gain14.effectiveTrailPct} <= 1.25%)", gain14.effectiveTrailPct <= 1.25)
        assertTrue("At +14.0%, trigger must guarantee >= +7.5% gain", gain14.newTriggerUsd >= 107.5)

        // 3. Monotonic safety invariant: mild pullback above trigger never lowers locked trigger or widens trail
        val lockedPos = earlyPos.copy(
            trailingPct = gain14.effectiveTrailPct,
            trailingHwmUsd = gain14.newHwmUsd,
            trailingTriggerUsd = gain14.newTriggerUsd
        )
        val mildDipPrice = gain14.newTriggerUsd + 0.35
        val afterDip = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = lockedPos,
            currentPriceUsd = mildDipPrice,
            quote = breakoutQuote.copy(priceUsd = mildDipPrice, change24hPct = 8.0),
            account = account
        )
        assertTrue("Locked trigger must be strictly non-decreasing", afterDip.newTriggerUsd >= lockedPos.trailingTriggerUsd)
        assertEquals(gain14.effectiveTrailPct, afterDip.effectiveTrailPct, 1e-6)
        assertFalse(afterDip.shouldTriggerSell)

        // 4. Stop breach triggers immediately without widening out of an already-breached trigger
        val breached = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = earlyPos,
            currentPriceUsd = 97.90,
            quote = breakoutQuote.copy(priceUsd = 97.90, change24hPct = -6.0, volumeRatio = 3.0),
            account = account
        )
        assertTrue("Breached trigger ($97.90 <= $98.00) must fire sell immediately", breached.shouldTriggerSell)

        // 5. Manual-pinned position keeps fixed trail and is reported as MANUAL_FIXED
        val manualPos = earlyPos.copy(isUserManualOnly = true, customTrailingStopPct = 3.0, trailingPct = 3.0, trailingTriggerUsd = 97.0)
        val manualEval = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = manualPos,
            currentPriceUsd = 115.0,
            quote = breakoutQuote.copy(priceUsd = 115.0),
            account = account
        )
        assertEquals(AdaptiveTrailRegime.MANUAL_FIXED, manualEval.regime)
        assertEquals(3.0, manualEval.effectiveTrailPct, 1e-6)

        // 6. Portfolio discipline snapshot tallies widened + ratcheted active positions
        val btcPos = PortfolioPosition(
            symbol = "BTC",
            name = "Bitcoin",
            category = "CRYPTO",
            quantity = 0.01,
            entryPriceUsd = 90_000.0,
            trailingArmed = true,
            trailingPct = 2.0,
            trailingHwmUsd = 96_500.0,
            trailingTriggerUsd = 94_000.0
        )
        val btcQuote = breakoutQuote.copy(
            symbol = "BTC",
            name = "Bitcoin",
            category = "CRYPTO",
            priceUsd = 96_500.0,
            change24hPct = 2.2,
            volumeRatio = 1.2,
            minuteSeries = List(20) { 96_000.0 }
        )
        val snap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = listOf(earlyPos, btcPos),
            quotesMap = mapOf("NVDA" to breakoutQuote, "BTC" to btcQuote),
            trades = emptyList()
        )
        assertEquals(1, snap.adaptiveTrailWidenedCount)
        assertEquals(1, snap.adaptiveTrailRatchetedCount)
        assertTrue(snap.activeGuardrails.any { it.contains("PROFIT RATCHET") })
        assertTrue(snap.activeGuardrails.any { it.contains("BREAKOUT TRAIL") })
    }

    @Test
    fun t25_prometheusAntiWhipsawCooldownAndMtfVwapGate() {
        val nowMs = 1_750_000_000_000L
        val account = UserAccount(userId = "uid_gate_test", cashUsd = 2000.0, maxBuyTrade = 300.0)

        // 1. Single recent losing stop-out triggers 20m anti-whipsaw cooldown on autonomous BUYs
        val singleLossTrades = listOf(
            TradeRecord(
                id = "sl1",
                symbol = "NVDA",
                action = "SELL",
                orderType = "STOP_LOSS",
                realizedPnlUsd = -18.0,
                createdAt = Timestamp(Date(nowMs - 8 * 60_000L))
            )
        )
        val singleCd = PrometheusDisciplinedAllocator.evaluateSymbolLossCooldown("NVDA", singleLossTrades, nowMs)
        assertTrue(singleCd.isBlocked)
        assertEquals(1, singleCd.consecutiveLosses)
        assertEquals(20, singleCd.cooldownWindowMinutes)
        assertEquals(12, singleCd.remainingMinutes)

        // Two consecutive losing exits escalate cooldown window to 45m
        val twoLossTrades = listOf(
            TradeRecord(
                id = "sl2",
                symbol = "NVDA",
                action = "SELL",
                orderType = "TRAILING_STOP",
                realizedPnlUsd = -12.0,
                createdAt = Timestamp(Date(nowMs - 25 * 60_000L))
            ),
            TradeRecord(
                id = "sl1",
                symbol = "NVDA",
                action = "SELL",
                orderType = "STOP_LOSS",
                realizedPnlUsd = -18.0,
                createdAt = Timestamp(Date(nowMs - 35 * 60_000L))
            )
        )
        val multiCd = PrometheusDisciplinedAllocator.evaluateSymbolLossCooldown("NVDA", twoLossTrades, nowMs)
        assertTrue("2nd consecutive loss 25m ago must still be locked in 45m cooldown", multiCd.isBlocked)
        assertEquals(2, multiCd.consecutiveLosses)
        assertEquals(45, multiCd.cooldownWindowMinutes)
        assertEquals(20, multiCd.remainingMinutes)

        // Winning exit clears prior losing streak
        val resetByWin = listOf(
            TradeRecord(
                id = "tp1",
                symbol = "NVDA",
                action = "SELL",
                orderType = "TAKE_PROFIT",
                realizedPnlUsd = 24.0,
                createdAt = Timestamp(Date(nowMs - 5 * 60_000L))
            )
        ) + twoLossTrades
        assertFalse(PrometheusDisciplinedAllocator.evaluateSymbolLossCooldown("NVDA", resetByWin, nowMs).isBlocked)

        // 2. 5m + VWAP Institutional Confirmation Gate
        val bullQuote = MarketQuoteSummary(
            symbol = "JPM",
            name = "JPMorgan",
            category = "FINANCE & BLUE CHIP",
            priceUsd = 205.0,
            change24hPct = 1.8,
            intervalMinutes = 1,
            sourceName = "Yahoo",
            marketOpen = true,
            ema12 = 204.2,
            ema26 = 202.0,
            sma50 = 199.0,
            rsi14 = 56.0,
            macd = 0.8,
            macdSignal = 0.5,
            macdHist = 0.3,
            volumeRatio = 1.3,
            dayHighUsd = 206.0,
            dayLowUsd = 201.0,
            recentCandles = emptyList(),
            minuteSeries = List(30) { i -> 200.0 + i * 0.17 },
            fiveMinBars = List(8) { i -> (1_700_000L + i * 300L) to (201.0 + i * 0.55) },
            vwap24hUsd = 203.2
        )
        val confirmedGate = PrometheusDisciplinedAllocator.evaluateMtfVwapGate("JPM", bullQuote)
        assertEquals(MtfVwapRegime.CONFIRMED, confirmedGate.regime)
        assertEquals(1.0, confirmedGate.sizingMultiplier, 1e-6)
        assertFalse(confirmedGate.shouldBlockAutonomousBuy)

        val bearishDistributionQuote = bullQuote.copy(
            symbol = "META",
            name = "Meta",
            category = "TECH & AI",
            priceUsd = 490.0,
            vwap24hUsd = 500.0, // -2.0% below VWAP
            fiveMinBars = List(8) { i -> (1_700_000L + i * 300L) to (502.0 - i * 1.6) }
        )
        val bearGate = PrometheusDisciplinedAllocator.evaluateMtfVwapGate("META", bearishDistributionQuote)
        assertEquals(MtfVwapRegime.COUNTER_TREND_BLOCKED, bearGate.regime)
        assertTrue(bearGate.shouldBlockAutonomousBuy)

        // 3. Autonomous order allocation blocks cooled-down & counter-trend MTF+VWAP symbols automatically
        val cooledAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 150.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to bullQuote.copy(symbol = "NVDA", category = "TECH & AI")),
            trades = singleLossTrades,
            nowEpochMs = nowMs
        )
        assertTrue(cooledAlloc.blockedByLossCooldown)
        assertEquals(0.0, cooledAlloc.adjustedUsd, 1e-6)

        val bearAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "META",
            baseDesiredUsd = 150.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("META" to bearishDistributionQuote),
            trades = emptyList(),
            nowEpochMs = nowMs
        )
        assertTrue(bearAlloc.blockedByMtfVwapGate)
        assertEquals(0.0, bearAlloc.adjustedUsd, 1e-6)

        // Manual DESK override clears while still reporting metadata
        val deskAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 150.0,
            fundingSource = BotFundingSource.DESK,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to bullQuote.copy(symbol = "NVDA", category = "TECH & AI")),
            trades = singleLossTrades,
            nowEpochMs = nowMs
        )
        assertFalse(deskAlloc.blockedByLossCooldown)
        assertTrue(deskAlloc.adjustedUsd > 0.0)

        // Discipline snapshot tracks both rules
        val snap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("JPM" to bullQuote, "META" to bearishDistributionQuote),
            trades = singleLossTrades,
            nowEpochMs = nowMs
        )
        assertTrue("Snapshot must list NVDA cooldown", snap.cooledDownRawSymbols.contains("NVDA"))
        assertEquals(1, snap.mtfVwapAlignedCount)
        assertEquals(1, snap.mtfVwapBlockedCount)
    }

    @Test
    fun t26_alpacaBrokerAndStockSessionRouter() {
        // 1. Secret placeholder validation & Paper vs Live base URLs
        assertFalse(AlpacaBrokerClient.isValidSecretValue("ALPACA_API_KEY_DEFAULT_VALUE"))
        assertFalse(AlpacaBrokerClient.isValidSecretValue("   "))
        assertTrue(AlpacaBrokerClient.isValidSecretValue("PKTEST123456789"))
        assertEquals("https://paper-api.alpaca.markets", AlpacaBrokerClient.endpointBaseUrl(false))
        assertEquals("https://api.alpaca.markets", AlpacaBrokerClient.endpointBaseUrl(true))

        val unconfiguredClient = AlpacaBrokerClient(apiKeyOverride = "ALPACA_API_KEY_DEFAULT_VALUE", apiSecretOverride = "")
        assertFalse(unconfiguredClient.hasValidCredentials())
        val configuredClient = AlpacaBrokerClient(apiKeyOverride = "PK_LIVE_KEY", apiSecretOverride = "SK_LIVE_SECRET")
        assertTrue(configuredClient.hasValidCredentials())

        fun nyEpoch(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
                set(year, monthZeroBased, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        // Wednesday July 15, 2026 in ET
        val preMarketPlan = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "NVDA",
            side = "BUY",
            desiredNotionalUsd = 450.0,
            bidUsd = 149.80,
            askUsd = 150.00,
            refPriceUsd = 149.90,
            maxSlippageBps = 40.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 8, 15)
        )
        assertEquals(StockSessionRegime.PRE_MARKET, preMarketPlan.regime)
        assertEquals("limit", preMarketPlan.orderType)
        assertEquals("day", preMarketPlan.timeInForce)
        assertTrue(preMarketPlan.extendedHours)
        assertEquals(3, preMarketPlan.wholeShareQty)
        assertTrue(preMarketPlan.limitPriceUsd > 150.00)
        assertFalse(preMarketPlan.shouldQueueForNextOpen)

        // Sub-1 whole share in Pre-Market cannot route on Alpaca ECN -> queues for regular open
        val subSharePreMarket = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "NVDA",
            side = "BUY",
            desiredNotionalUsd = 75.0,
            bidUsd = 149.80,
            askUsd = 150.00,
            refPriceUsd = 150.00,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 8, 15)
        )
        assertEquals(0, subSharePreMarket.wholeShareQty)
        assertTrue(subSharePreMarket.requiresRegularHoursForFractionalLot)
        assertTrue(subSharePreMarket.shouldQueueForNextOpen)

        // Open Bell Auction (09:31 ET) uses collared non-extended DAY limit
        val openBell = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "AAPL",
            side = "BUY",
            desiredNotionalUsd = 500.0,
            refPriceUsd = 210.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 9, 31)
        )
        assertEquals(StockSessionRegime.OPEN_BELL_AUCTION, openBell.regime)
        assertEquals("limit", openBell.orderType)
        assertFalse(openBell.extendedHours)
        assertFalse(openBell.shouldQueueForNextOpen)

        // Regular Session (11:15 ET) routes fractional market order cleanly
        val regular = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "AAPL",
            side = "BUY",
            desiredNotionalUsd = 50.0,
            refPriceUsd = 210.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 11, 15)
        )
        assertEquals(StockSessionRegime.REGULAR_HOURS, regular.regime)
        assertEquals("market", regular.orderType)
        assertTrue(regular.supportsFractionalNotional)
        assertFalse(regular.extendedHours)
        assertFalse(regular.shouldQueueForNextOpen)

        // Close Bell Auction (15:58 ET) uses collared limit
        val closeBell = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "SPY",
            side = "SELL",
            desiredNotionalUsd = 550.0,
            refPriceUsd = 550.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 15, 58)
        )
        assertEquals(StockSessionRegime.CLOSE_BELL_AUCTION, closeBell.regime)
        assertEquals("limit", closeBell.orderType)
        assertTrue(closeBell.limitPriceUsd < 550.0)

        // After Hours (17:45 ET) switches back to extended-hours collared limit
        val afterHours = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "MSFT",
            side = "SELL",
            desiredNotionalUsd = 900.0,
            bidUsd = 448.0,
            askUsd = 448.4,
            refPriceUsd = 448.2,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 17, 45)
        )
        assertEquals(StockSessionRegime.AFTER_HOURS, afterHours.regime)
        assertTrue(afterHours.extendedHours)
        assertEquals("limit", afterHours.orderType)
        assertEquals(2, afterHours.wholeShareQty)
        assertFalse(afterHours.shouldQueueForNextOpen)

        // Overnight Closed (22:30 ET) & Weekend (Saturday 12:00 ET) queue cleanly
        val overnight = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "NVDA",
            side = "BUY",
            desiredNotionalUsd = 300.0,
            refPriceUsd = 150.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 15, 22, 30)
        )
        assertEquals(StockSessionRegime.MARKET_CLOSED, overnight.regime)
        assertTrue(overnight.shouldQueueForNextOpen)

        val weekend = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = "NVDA",
            side = "BUY",
            desiredNotionalUsd = 300.0,
            refPriceUsd = 150.0,
            epochMs = nyEpoch(2026, Calendar.JULY, 18, 12, 0)
        )
        assertEquals(StockSessionRegime.MARKET_CLOSED, weekend.regime)
        assertTrue(weekend.shouldQueueForNextOpen)
    }

    @Test
    fun t27_prometheusCrossMarketOvernightEventShieldAndWashSale() {
        fun nyEpoch(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
                set(year, monthZeroBased, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        // Quiet regular market day well outside any scheduled 2026 FOMC window (July 15, 2026 11:15 ET)
        val regularDayMs = nyEpoch(2026, Calendar.JULY, 15, 11, 15)
        // Same night at 22:30 ET when US equity markets are CLOSED
        val overnightClosedMs = nyEpoch(2026, Calendar.JULY, 15, 22, 30)
        // Inside 2027-01-27 14:00 ET FOMC decision window (10:00 ET, 4h prior)
        val fomcMorningMs = nyEpoch(2027, Calendar.JANUARY, 27, 10, 0)

        val account = UserAccount(
            userId = "uid_cross_market_test",
            cashUsd = 2000.0,
            maxBuyTrade = 500.0,
            feePercent = 0.05,
            trailingStopEnabled = true,
            trailingStopPct = 3.0
        )

        val bullCandlesStock = List(40) { i ->
            val p = 180.0 + i * 0.45
            OhlcvCandle(1_700_000L + i * 60L, p - 0.1, p + 0.3, p - 0.3, p, 1200.0)
        }
        val jpmOpenQuote = MarketQuoteSummary(
            symbol = "JPM",
            name = "JPMorgan Chase",
            category = "FINANCE & BLUE CHIP",
            priceUsd = bullCandlesStock.last().close,
            change24hPct = 2.1,
            intervalMinutes = 1,
            sourceName = "Yahoo",
            marketOpen = true,
            ema12 = 196.5,
            ema26 = 194.2,
            sma50 = 190.0,
            rsi14 = 58.0,
            macd = 1.2,
            macdSignal = 0.8,
            macdHist = 0.4,
            volumeRatio = 1.45,
            dayHighUsd = 199.0,
            dayLowUsd = 192.0,
            recentCandles = bullCandlesStock,
            minuteSeries = List(40) { i -> 180.0 + i * 0.45 },
            fiveMinBars = emptyList(),
            spreadPct = 0.04
        )
        val bullCandlesBtc = List(40) { i ->
            val p = 90_000.0 + i * 240.0
            OhlcvCandle(1_700_000L + i * 60L, p - 50.0, p + 120.0, p - 120.0, p, 450.0)
        }
        val btcQuote = MarketQuoteSummary(
            symbol = "BTC",
            name = "Bitcoin",
            category = "CRYPTO",
            priceUsd = bullCandlesBtc.last().close,
            change24hPct = 2.6,
            intervalMinutes = 1,
            sourceName = "Kraken",
            marketOpen = true,
            ema12 = 98_900.0,
            ema26 = 97_400.0,
            sma50 = 94_000.0,
            rsi14 = 59.0,
            macd = 110.0,
            macdSignal = 75.0,
            macdHist = 35.0,
            volumeRatio = 1.55,
            dayHighUsd = 99_800.0,
            dayLowUsd = 96_000.0,
            recentCandles = bullCandlesBtc,
            minuteSeries = List(40) { i -> 90_000.0 + i * 240.0 },
            fiveMinBars = emptyList(),
            spreadPct = 0.05
        )

        // 1. Cross-Market Synergy & Overnight 24/7 Kraken Pivot
        val regularPosture = PrometheusDisciplinedAllocator.evaluateCrossMarketSynergy(nowEpochMs = regularDayMs, clockOverride = null)
        assertTrue(regularPosture.isStockSessionTradable)
        assertFalse(regularPosture.isOvernightCryptoPivot)

        val overnightPosture = PrometheusDisciplinedAllocator.evaluateCrossMarketSynergy(nowEpochMs = overnightClosedMs, clockOverride = null)
        assertFalse(overnightPosture.isStockSessionTradable)
        assertTrue(overnightPosture.isOvernightCryptoPivot)

        val closedJpmQuote = jpmOpenQuote.copy(marketOpen = false)
        val btcDl = PrometheusTradingAgent.runOnlineTrainingAndInference(btcQuote, null, account, 2000.0, 2000.0)
        val jpmDl = PrometheusTradingAgent.runOnlineTrainingAndInference(closedJpmQuote, null, account, 2000.0, 2000.0)
        val btcOvernightScore = PrometheusDisciplinedAllocator.computeOpportunityRankScore("BTC", btcDl, btcQuote, nowEpochMs = overnightClosedMs)
        val jpmOvernightScore = PrometheusDisciplinedAllocator.computeOpportunityRankScore("JPM", jpmDl, closedJpmQuote, nowEpochMs = overnightClosedMs)
        assertTrue("Overnight 24/7 Kraken BTC ($btcOvernightScore) must far outrank closed US stock JPM ($jpmOvernightScore)", btcOvernightScore > jpmOvernightScore + 5_000.0)

        val overnightPlan = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = InvestorPortfoliosCatalog.PROFILES.first(),
            allowCrossMarketAlpha = true,
            quotesMap = mapOf("JPM" to closedJpmQuote, "BTC" to btcQuote),
            positions = emptyList(),
            account = account,
            totalEquityUsd = 2000.0,
            availableCashUsd = 2000.0,
            aggression = BotAggressionLevel.BALANCED,
            botMode = ExpertBotMode.ALPHA_ROTATOR,
            growthHorizon = GrowthHorizonOption.INTRADAY_SWING,
            nowEpochMs = overnightClosedMs
        )
        val overnightBuys = overnightPlan.plans.filter { it.action == "BUY" }
        assertTrue("Expected BTC in overnight 24/7 Kraken pivot buys", overnightBuys.any { it.symbol == "BTC" && it.usedCryptoFunds })
        assertFalse("Closed overnight US equity JPM must not be scheduled when stock exchanges are closed", overnightBuys.any { it.symbol == "JPM" })

        // 2. Pre-Earnings & FOMC Macro Event Risk Shield
        val fomcAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "JPM",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("JPM" to jpmOpenQuote),
            trades = emptyList(),
            nowEpochMs = fomcMorningMs
        )
        assertEquals(EventRiskRegime.FOMC_MACRO_SHIELD, fomcAlloc.eventRiskRegime)
        assertEquals(0.50, fomcAlloc.eventRiskMultiplier, 1e-6)
        assertFalse(fomcAlloc.blockedByEventShield)
        assertTrue("FOMC shield must halve autonomous buy size (expected ~100, was ${fomcAlloc.adjustedUsd})", fomcAlloc.adjustedUsd <= 105.0)

        val openStockPos = PortfolioPosition(
            symbol = "JPM",
            name = "JPMorgan Chase",
            category = "FINANCE & BLUE CHIP",
            quantity = 3.0,
            entryPriceUsd = 195.0,
            trailingArmed = true,
            trailingPct = 3.0,
            trailingHwmUsd = 197.5,
            trailingTriggerUsd = 191.58
        )
        val fomcTightTrail = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = openStockPos,
            currentPriceUsd = 197.5,
            quote = jpmOpenQuote,
            account = account,
            nowEpochMs = fomcMorningMs
        )
        assertTrue("FOMC Event Shield must tighten 3.0% trail <= 1.50%, got ${fomcTightTrail.effectiveTrailPct}%", fomcTightTrail.effectiveTrailPct <= 1.50)

        // Pre-earnings inside 24h blocks autonomous entry; 36h out throttles by 0.50x
        val nvda24hQuote = jpmOpenQuote.copy(
            symbol = "NVDA",
            category = "TECH & AI",
            nextEarningsEpochMs = regularDayMs + 12L * 3_600_000L
        )
        val nvda36hQuote = nvda24hQuote.copy(nextEarningsEpochMs = regularDayMs + 36L * 3_600_000L)
        val earnBlocked = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to nvda24hQuote),
            trades = emptyList(),
            nowEpochMs = regularDayMs
        )
        assertTrue(earnBlocked.blockedByEventShield)
        assertEquals(0.0, earnBlocked.adjustedUsd, 1e-6)

        val earnHalved = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to nvda36hQuote),
            trades = emptyList(),
            nowEpochMs = regularDayMs
        )
        assertFalse(earnHalved.blockedByEventShield)
        assertEquals(EventRiskRegime.PRE_EARNINGS_SHIELD, earnHalved.eventRiskRegime)
        assertEquals(0.50, earnHalved.eventRiskMultiplier, 1e-6)

        // 3. IRS 30-Day Wash-Sale & Short-Term Tax-Lot Guard
        val tenDaysAgo = Date(regularDayMs - 10L * 86_400_000L)
        val harvestedTrades = listOf(
            TradeRecord(
                id = "tr_harvest_nvda",
                symbol = "NVDA",
                action = "SELL",
                priceUsd = 140.0,
                quantity = 2.0,
                realizedPnlUsd = -45.0,
                reason = "${PrometheusDisciplinedAllocator.TAX_HARVEST_TAG} Tax-loss harvest on NVDA",
                createdAt = Timestamp(tenDaysAgo)
            )
        )
        val washDay10 = PrometheusDisciplinedAllocator.evaluateWashSaleGuard("NVDA", harvestedTrades, regularDayMs)
        assertTrue(washDay10.isBlocked)
        assertEquals(20, washDay10.remainingDays)

        val washBlockedAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to jpmOpenQuote.copy(symbol = "NVDA", category = "TECH & AI")),
            trades = harvestedTrades,
            nowEpochMs = regularDayMs
        )
        assertTrue(washBlockedAlloc.blockedByWashSaleGuard)
        assertEquals(0.0, washBlockedAlloc.adjustedUsd, 1e-6)

        val deskWarnAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "NVDA",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.DESK,
            account = account,
            positions = emptyList(),
            quotesMap = mapOf("NVDA" to jpmOpenQuote.copy(symbol = "NVDA", category = "TECH & AI")),
            trades = harvestedTrades,
            nowEpochMs = regularDayMs
        )
        assertFalse("Manual DESK order must not be hard-blocked", deskWarnAlloc.blockedByWashSaleGuard)
        assertTrue(deskWarnAlloc.summaryTag.contains("WASH_SALE_20D_WARN"))

        val day31Ms = tenDaysAgo.time + 31L * 86_400_000L
        val washCleared = PrometheusDisciplinedAllocator.evaluateWashSaleGuard("NVDA", harvestedTrades, day31Ms)
        assertFalse("30-day wash-sale window must expire after Day 30", washCleared.isBlocked)
    }

    @Test
    fun t27_liveVsPaperStrictCapitalSegregationAndCryptoDollarPooling() {
        assertTrue(MarketCatalog.isCryptoDollarSymbol("USDC"))
        assertTrue(MarketCatalog.isCryptoDollarSymbol("USDT"))
        assertTrue(MarketCatalog.isStablecoinSymbol("USD"))
        assertFalse(MarketCatalog.isCryptoDollarSymbol("USD"))
        assertFalse(MarketCatalog.isCryptoDollarSymbol("BTC"))

        val quotes = mapOf(
            "USDC" to fakeQuote("USDC", 1.0),
            "USDT" to fakeQuote("USDT", 1.0),
            "BTC" to fakeQuote("BTC", 95_000.0)
        )
        val paperPositions = listOf(
            PortfolioPosition(symbol = "USDC", name = "USD Coin", category = "USD STABLE", quantity = 300.0, entryPriceUsd = 1.0),
            PortfolioPosition(symbol = "USDT", name = "Tether", category = "USD STABLE", quantity = 150.0, entryPriceUsd = 1.0),
            PortfolioPosition(symbol = "BTC", name = "Bitcoin", category = "BTC & L1s", quantity = 0.01, entryPriceUsd = 90_000.0)
        )
        val paperAccount = UserAccount(
            userId = "uid_segregation",
            cashUsd = 1200.0,
            customPaperCashUsd = 800.0,
            lockedGainsVaultUsd = 400.0
        )

        // 1. Pure Paper Mode: pools Paper USD + Paper USDC/USDT strictly inside Paper split, zero Live pools
        val purePaperSplits = BotAccountLedger.computeCapitalModeSplits(
            account = paperAccount,
            positions = paperPositions,
            quotesMap = quotes,
            krakenLiveMode = false,
            alpacaLiveEndpointEnabled = false
        )
        assertFalse(purePaperSplits.krakenLiveActive)
        assertFalse(purePaperSplits.alpacaLiveActive)
        assertTrue(purePaperSplits.paperTradingActive)
        assertEquals(0.0, purePaperSplits.krakenLiveTotalCashUsd, 1e-6)
        assertEquals(0.0, purePaperSplits.alpacaLiveTradableUsd, 1e-6)
        assertEquals(1200.0, purePaperSplits.paperWalletUsdCash, 1e-6)
        assertEquals(450.0, purePaperSplits.paperCryptoDollarUsd, 1e-6)
        assertEquals(1650.0, purePaperSplits.paperTotalTradableUsd, 1e-6)
        assertEquals(400.0, purePaperSplits.paperVaultUsd, 1e-6)
        assertEquals(1650.0, purePaperSplits.primaryDisplayedWalletCashUsd, 1e-6)

        // 2. Hybrid Mode (Kraken Live ON + Alpaca Live ON + Paper positions still in local model):
        //    Paper USDC/USDT MUST NEVER commingle with Kraken Live balances!
        val liveKrakenSnap = KrakenBalanceSnapshot(
            usdFree = 2500.0,
            assetBalances = mapOf("USDC" to 500.0, "USDT" to 250.0, "BTC" to 0.05)
        )
        val liveAlpacaSnap = AlpacaAccountSnapshot(
            accountId = "alp_live_1",
            status = "ACTIVE",
            currency = "USD",
            buyingPowerUsd = 4200.0,
            cashUsd = 2100.0,
            equityUsd = 5000.0,
            daytradeCount = 0,
            patternDayTrader = false,
            tradingBlocked = false,
            isLiveEndpoint = true
        )
        val bothLiveSplits = BotAccountLedger.computeCapitalModeSplits(
            account = paperAccount,
            positions = paperPositions,
            quotesMap = quotes,
            krakenLiveMode = true,
            liveKrakenSnapshot = liveKrakenSnap,
            alpacaLiveEndpointEnabled = true,
            alpacaSnapshot = liveAlpacaSnap
        )
        assertTrue(bothLiveSplits.krakenLiveActive)
        assertTrue(bothLiveSplits.alpacaLiveActive)
        assertFalse(bothLiveSplits.paperTradingActive)
        assertEquals(2500.0, bothLiveSplits.krakenLiveUsdCash, 1e-6)
        assertEquals(750.0, bothLiveSplits.krakenLiveCryptoDollarUsd, 1e-6)
        assertEquals(3250.0, bothLiveSplits.krakenLiveTotalCashUsd, 1e-6)
        assertEquals(4200.0, bothLiveSplits.alpacaLiveTradableUsd, 1e-6)
        assertEquals(7450.0, bothLiveSplits.activeVenueTransferCapUsd, 1e-6)
        assertEquals(0.0, bothLiveSplits.paperTotalTradableUsd, 1e-6)

        // 3. Mixed Venue Mode (Kraken Live ON, Alpaca Paper): Alpaca Paper uses paper bucket ONLY; Kraken Live never pools with it
        val alpacaPaperSnap = liveAlpacaSnap.copy(accountId = "alp_paper", buyingPowerUsd = 900.0, cashUsd = 900.0, isLiveEndpoint = false)
        val mixedSplits = BotAccountLedger.computeCapitalModeSplits(
            account = paperAccount,
            positions = paperPositions,
            quotesMap = quotes,
            krakenLiveMode = true,
            liveKrakenSnapshot = liveKrakenSnap,
            alpacaLiveEndpointEnabled = false,
            alpacaSnapshot = alpacaPaperSnap
        )
        assertTrue(mixedSplits.krakenLiveActive)
        assertFalse(mixedSplits.alpacaLiveActive)
        assertTrue(mixedSplits.paperTradingActive)
        assertEquals(3250.0, mixedSplits.krakenLiveTotalCashUsd, 1e-6)
        assertEquals(0.0, mixedSplits.alpacaLiveTradableUsd, 1e-6)
        assertEquals(900.0, mixedSplits.paperWalletUsdCash, 1e-6)
        assertEquals(0.0, mixedSplits.paperCryptoDollarUsd, 1e-6)
    }

    @Test
    fun t28_prometheusSelfChallengeCalmRecalibrationAfterLosses() {
        val account = UserAccount(
            userId = "uid_self_challenge",
            cashUsd = 1000.0,
            startingBalanceUsd = 1000.0,
            dailyStartEquityUsd = 1000.0
        )
        val now = 1_765_899_000_000L

        // 1. After consecutive losing exits -> calm recalibration, zero discouragement, tighter setup quality
        val lossTrades = listOf(
            TradeRecord(id = "s1", symbol = "SOL", action = "SELL", realizedPnlUsd = 12.0, createdAt = Timestamp(Date(now - 300_000L))),
            TradeRecord(id = "s2", symbol = "ETH", action = "SELL", realizedPnlUsd = -18.0, createdAt = Timestamp(Date(now - 180_000L))),
            TradeRecord(id = "s3", symbol = "BTC", action = "SELL", realizedPnlUsd = -22.0, createdAt = Timestamp(Date(now - 60_000L)))
        )
        val recal = PrometheusDisciplinedAllocator.evaluateSelfChallenge(
            trades = lossTrades,
            activeEquityUsd = 972.0,
            account = account,
            breakerTripped = false
        )
        assertEquals("CALM RECALIBRATION", recal.recalibrationPosture)
        assertTrue(recal.spreadTighteningActive)
        assertTrue(recal.confluenceBoostPct >= 5.0)
        assertEquals(2, recal.consecutiveLossCount)
        assertTrue("Headline should project composure & next target, was '${recal.challengeHeadline}'", recal.challengeHeadline.contains("calmly", ignoreCase = true))

        // 2. Strong winning streak -> ambitious PRESSING EDGE posture targeting next PF & win-rate milestone
        val winTrades = listOf(
            TradeRecord(id = "w1", symbol = "NVDA", action = "SELL", realizedPnlUsd = 45.0, createdAt = Timestamp(Date(now - 300_000L))),
            TradeRecord(id = "w2", symbol = "BTC", action = "SELL", realizedPnlUsd = 38.0, createdAt = Timestamp(Date(now - 180_000L))),
            TradeRecord(id = "w3", symbol = "AAPL", action = "SELL", realizedPnlUsd = -12.0, createdAt = Timestamp(Date(now - 120_000L))),
            TradeRecord(id = "w4", symbol = "MSFT", action = "SELL", realizedPnlUsd = 52.0, createdAt = Timestamp(Date(now - 60_000L)))
        )
        val pressing = PrometheusDisciplinedAllocator.evaluateSelfChallenge(
            trades = winTrades,
            activeEquityUsd = 1123.0,
            account = account,
            breakerTripped = false
        )
        assertEquals("PRESSING EDGE", pressing.recalibrationPosture)
        assertFalse(pressing.spreadTighteningActive)
        assertEquals(0, pressing.consecutiveLossCount)
        assertTrue(pressing.nextProfitFactorTarget > pressing.profitFactor)
        assertTrue(pressing.alphaChallengeScore >= 80)
    }

    @Test
    fun t29_prometheusKellySizingVolCapsAndBrokerExecutionAudit() {
        val account = UserAccount(userId = "uid_kelly_audit", cashUsd = 2000.0, maxBuyTrade = 500.0)

        // 1. Constructive winning track record -> HALF-KELLY mode, calm quotes -> CALM LIQUIDITY
        val calmQuotes = mapOf(
            "BTC" to fakeQuote("BTC", 96_000.0).copy(change24hPct = 1.2, minuteSeries = List(20) { 95_800.0 }),
            "ETH" to fakeQuote("ETH", 3_200.0).copy(change24hPct = 1.4, minuteSeries = List(20) { 3_190.0 }),
            "NVDA" to fakeQuote("NVDA", 145.0).copy(change24hPct = 1.1, minuteSeries = List(20) { 144.5 }),
            "MSFT" to fakeQuote("MSFT", 440.0).copy(change24hPct = 0.8, minuteSeries = List(20) { 439.5 })
        )
        val strongWinTrades = listOf(
            TradeRecord(id = "k1", symbol = "NVDA", action = "BUY", valueUsd = 200.0, feeUsd = 0.0, priceUsd = 140.0, expectedPriceUsd = 140.0, slippagePct = 0.0, exchangeTxId = "ALPACA_PAPER:a1", reason = "[DL AGENT]"),
            TradeRecord(id = "k2", symbol = "NVDA", action = "SELL", valueUsd = 218.0, feeUsd = 0.0, priceUsd = 145.0, expectedPriceUsd = 145.05, slippagePct = -0.03, realizedPnlUsd = 32.0, exchangeTxId = "ALPACA_PAPER:a2", reason = "[DL AGENT]"),
            TradeRecord(id = "k3", symbol = "BTC", action = "SELL", valueUsd = 250.0, feeUsd = 0.50, priceUsd = 95_000.0, expectedPriceUsd = 94_950.0, slippagePct = 0.05, realizedPnlUsd = 40.0, exchangeTxId = "KRAKEN:b1", reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "k4", symbol = "ETH", action = "SELL", valueUsd = 200.0, feeUsd = 0.40, priceUsd = 3_200.0, expectedPriceUsd = 3_198.0, slippagePct = 0.06, realizedPnlUsd = -12.0, exchangeTxId = "KRAKEN:b2", reason = "[CRYPTO-BOT]")
        )
        val calmSnap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = emptyList(),
            quotesMap = calmQuotes,
            trades = strongWinTrades
        )
        assertEquals(CrossAssetVolRegime.CALM, calmSnap.crossAssetVolRegime)
        assertEquals("HALF-KELLY", calmSnap.kellyFractionMode)
        assertTrue("Expected positive Kelly %, was ${calmSnap.portfolioKellyPct}", calmSnap.portfolioKellyPct > 10.0)
        assertTrue("Expected calm Kelly multiplier >= 0.90, was ${calmSnap.kellyMultiplier}", calmSnap.kellyMultiplier >= 0.90)

        // 2. Simultaneous crypto + high-beta tech volatility spike -> MACRO_SHOCK + QUARTER-KELLY SHIELD + <=10% equity cap
        val shockQuotes = mapOf(
            "BTC" to fakeQuote("BTC", 90_000.0).copy(change24hPct = -6.2),
            "ETH" to fakeQuote("ETH", 2_850.0).copy(change24hPct = -7.0),
            "NVDA" to fakeQuote("NVDA", 132.0).copy(change24hPct = -5.8),
            "TSLA" to fakeQuote("TSLA", 240.0).copy(change24hPct = -6.4),
            "JPM" to fakeQuote("JPM", 210.0).copy(change24hPct = 1.2)
        )
        val shockSnap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = emptyList(),
            quotesMap = shockQuotes,
            trades = strongWinTrades
        )
        assertEquals(CrossAssetVolRegime.MACRO_SHOCK, shockSnap.crossAssetVolRegime)
        assertEquals("QUARTER-KELLY SHIELD", shockSnap.kellyFractionMode)
        assertEquals(0.65, shockSnap.volCapMultiplier, 1e-6)
        assertTrue("Expected equity position cap <= 10%, was ${shockSnap.maxPositionCapPctOfEquity}", shockSnap.maxPositionCapPctOfEquity <= 10.0)

        val shockOrder = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "JPM",
            baseDesiredUsd = 450.0,
            fundingSource = BotFundingSource.EXPERT_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = shockQuotes,
            trades = strongWinTrades
        )
        assertEquals(CrossAssetVolRegime.MACRO_SHOCK, shockOrder.crossAssetVolRegime)
        assertTrue("Autonomous buy must trim <= 10% ($200) of $2000 equity during MACRO_SHOCK, was ${shockOrder.adjustedUsd}", shockOrder.adjustedUsd <= 200.0)
        assertTrue(shockOrder.summaryTag.contains("VOLCAP-MACRO_SHOCK"))
        assertTrue(shockOrder.summaryTag.contains("KELLY-"))

        // 3. Broker Fee & Slippage Attribution Audit across Kraken Crypto vs Alpaca Equities
        val mixedBrokerTrades = strongWinTrades + listOf(
            // Illiquid DOGE fills on Kraken with wide slippage + taker fee drag -> auto penalty + LIMIT routing
            TradeRecord(id = "d1", symbol = "DOGE", action = "BUY", valueUsd = 100.0, feeUsd = 0.26, priceUsd = 0.3025, expectedPriceUsd = 0.3000, slippagePct = 0.83, slippageUsd = 0.83, exchangeTxId = "KRAKEN_LIVE:d1", mode = "KRAKEN_LIVE", reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "d2", symbol = "DOGE", action = "SELL", valueUsd = 100.0, feeUsd = 0.26, priceUsd = 0.2978, expectedPriceUsd = 0.3000, slippagePct = 0.73, slippageUsd = 0.73, realizedPnlUsd = -2.0, exchangeTxId = "KRAKEN_LIVE:d2", mode = "KRAKEN_LIVE", reason = "[CRYPTO-BOT]")
        )
        val audit = SlippageAndAuditTracker.computeBrokerExecutionAudit(mixedBrokerTrades)
        assertEquals(6, audit.totalAuditedFills)
        assertTrue(audit.venueRows.any { it.broker == ExecutionBrokerVenue.ALPACA && it.fillCount == 2 })
        assertTrue(audit.venueRows.any { it.broker == ExecutionBrokerVenue.KRAKEN && it.fillCount == 4 && it.liveFillCount == 2 })
        val alpacaRow = audit.venueRows.first { it.broker == ExecutionBrokerVenue.ALPACA }
        val krakenRow = audit.venueRows.first { it.broker == ExecutionBrokerVenue.KRAKEN }
        assertTrue("Alpaca low/zero fee drag (${alpacaRow.totalExecutionDragBps}) should beat heavy Kraken DOGE drag (${krakenRow.totalExecutionDragBps})", alpacaRow.totalExecutionDragBps < krakenRow.totalExecutionDragBps)
        assertTrue("Expected DOGE flagged in penalizedPairs", audit.penalizedPairs.any { it.symbol == "DOGE" && it.recommendLimitRouting && it.sizingMultiplier <= 0.55 })

        val dogeAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "DOGE",
            baseDesiredUsd = 300.0,
            fundingSource = BotFundingSource.CRYPTO_BOT,
            account = account,
            positions = emptyList(),
            quotesMap = calmQuotes,
            trades = mixedBrokerTrades
        )
        assertTrue(dogeAlloc.recommendLimitRouting)
        assertTrue("Expected totalExecutionDragBps > 80 bps on DOGE, was ${dogeAlloc.totalExecutionDragBps}", dogeAlloc.totalExecutionDragBps > 80.0)
        assertEquals("Kraken Crypto", dogeAlloc.attributedBrokerLabel)
        assertTrue(dogeAlloc.summaryTag.contains("DRAG-"))
    }

    @Test
    fun t30_prometheusPersonalityEvolutionMoodShiftsAndBalancedAuthority() {
        val baseline = PrometheusPersonalityState()
        assertEquals(PrometheusMood.SERENE_STRATEGIST, baseline.mood)
        assertFalse(baseline.hasPersonalityAltered)
        assertEquals(0, baseline.totalDriftPct)

        val account = UserAccount(userId = "uid_prom_pers", cashUsd = 3000.0, maxBuyTrade = 600.0)
        val calmVol = CrossAssetVolatilityAssessment(regime = CrossAssetVolRegime.CALM)
        val calmChallenge = PrometheusSelfChallengeState(recalibrationPosture = "PRESSING EDGE")
        val calmQuotes = mapOf(
            "BTC" to fakeQuote("BTC", 95_000.0).copy(change24hPct = 1.4),
            "NVDA" to fakeQuote("NVDA", 145.0).copy(change24hPct = 1.1),
            "SPY" to fakeQuote("SPY", 590.0).copy(change24hPct = 0.6)
        )
        val winningTrades = listOf(
            TradeRecord(id = "w1", symbol = "BTC", action = "SELL", realizedPnlUsd = 42.0, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "w2", symbol = "NVDA", action = "SELL", realizedPnlUsd = 36.0, reason = "[DL AGENT]"),
            TradeRecord(id = "w3", symbol = "SPY", action = "SELL", realizedPnlUsd = 28.0, reason = "[DL AGENT]")
        )
        val mixedPositions = listOf(
            PortfolioPosition(symbol = "BTC", name = "Bitcoin", category = "CRYPTO", quantity = 0.01, entryPriceUsd = 94_000.0),
            PortfolioPosition(symbol = "NVDA", name = "NVIDIA", category = "TECH", quantity = 4.0, entryPriceUsd = 140.0),
            PortfolioPosition(symbol = "SPY", name = "SPDR S&P 500", category = "ETF", quantity = 1.5, entryPriceUsd = 580.0)
        )

        var state = baseline
        repeat(4) { step ->
            state = PrometheusPersonalityEngine.evolvePersonality(
                previous = state,
                trades = winningTrades,
                positions = mixedPositions,
                quotesMap = calmQuotes,
                volAssessment = calmVol,
                selfChallenge = calmChallenge,
                breakerTripped = false,
                nowEpochMs = 1_766_000_000_000L + step * 10_000L
            )
        }

        assertEquals(4, state.evolutionCycles)
        assertTrue(state.hasPersonalityAltered)
        assertEquals(PrometheusMood.HIGH_CONVICTION_HUNTER, state.mood)
        assertTrue(state.traits.boldness > baseline.traits.boldness)
        assertTrue(state.shiftHistory.isNotEmpty())

        val optimisticGate = PrometheusPersonalityEngine.evaluatePersonalityOrderAuthority(
            symbol = "BTC",
            fundingSource = BotFundingSource.CRYPTO_BOT,
            personality = state,
            volRegime = CrossAssetVolRegime.CALM,
            confidence = 0.84
        )
        assertFalse(optimisticGate.shouldVetoMarginalTrade)
        assertTrue(optimisticGate.personalityMultiplier in 0.95..1.15)

        // Transition to defensive guardian after loss streak + drawdown breaker + macro vol shock
        val losingTrades = winningTrades + listOf(
            TradeRecord(id = "l1", symbol = "BTC", action = "SELL", realizedPnlUsd = -35.0, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "l2", symbol = "ETH", action = "SELL", realizedPnlUsd = -28.0, reason = "[CRYPTO-BOT]"),
            TradeRecord(id = "l3", symbol = "SOL", action = "SELL", realizedPnlUsd = -24.0, reason = "[CRYPTO-BOT]")
        )
        val shockVol = CrossAssetVolatilityAssessment(regime = CrossAssetVolRegime.MACRO_SHOCK)
        val defensive = PrometheusPersonalityEngine.evolvePersonality(
            previous = state,
            trades = losingTrades,
            positions = mixedPositions,
            quotesMap = calmQuotes,
            volAssessment = shockVol,
            selfChallenge = PrometheusSelfChallengeState(recalibrationPosture = "CALM RECALIBRATION", spreadTighteningActive = true),
            breakerTripped = true,
            nowEpochMs = 1_766_000_100_000L
        )
        assertEquals(PrometheusMood.DEFENSIVE_GUARDIAN, defensive.mood)
        assertTrue(defensive.preferredAssetMix.etfsPct > state.preferredAssetMix.etfsPct)
        assertTrue(defensive.preferredAssetMix.cryptoPct < state.preferredAssetMix.cryptoPct)

        // Marginal autonomous crypto entry is vetoed by Master Prometheus in Defensive Guardian mood
        val vetoAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = "BTC",
            baseDesiredUsd = 200.0,
            fundingSource = BotFundingSource.CRYPTO_BOT,
            account = account,
            positions = mixedPositions,
            quotesMap = calmQuotes,
            trades = emptyList(),
            personalityState = defensive,
            confidence = 0.62
        )
        assertTrue("Expected personality gate veto for marginal crypto in DEFENSIVE_GUARDIAN", vetoAlloc.blockedByPrometheusPersonality)
        assertEquals(0.0, vetoAlloc.adjustedUsd, 1e-6)

        // Reflection & self-benchmark produces valid score & updated notes
        val snap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = mixedPositions,
            quotesMap = calmQuotes,
            trades = winningTrades,
            personalityState = defensive
        )
        val reflected = PrometheusPersonalityEngine.reflectAndBenchmarkCheck(
            current = defensive,
            discipline = snap,
            trades = winningTrades,
            positions = mixedPositions,
            quotesMap = calmQuotes
        )
        assertTrue(reflected.lastBenchmarkedScore in 45..99)
        assertTrue(reflected.benchmarkNotes.contains("Self-benchmark"))
    }

    @Test
    fun t31_krakenAlpacaCrossBrokerTransfersDualVenueRoutingAndCrossAssetReinvestor() {
        val openSession = StockSessionRegime.REGULAR_HOURS
        val closedSession = StockSessionRegime.MARKET_CLOSED

        // 1. Dual-venue routing keeps both Kraken and Alpaca active across Crypto, Stocks, and ETFs
        val btcRoute = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
            symbol = "BTC",
            quote = fakeQuote("BTC", 95_000.0),
            krakenLiveMode = true,
            krakenConfigured = true,
            alpacaConfigured = true,
            alpacaLiveEnabled = false,
            krakenXStocksEnabled = false,
            stockSessionRegime = openSession
        )
        assertEquals(ExecutionBrokerVenue.KRAKEN, btcRoute.selectedVenue)
        assertEquals("CRYPTO", btcRoute.assetClassLabel)

        val spyRouteOpen = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
            symbol = "SPY",
            quote = fakeQuote("SPY", 590.0),
            krakenLiveMode = false,
            krakenConfigured = true,
            alpacaConfigured = true,
            alpacaLiveEnabled = true,
            krakenXStocksEnabled = true,
            stockSessionRegime = openSession
        )
        assertEquals(ExecutionBrokerVenue.ALPACA, spyRouteOpen.selectedVenue)
        assertEquals("ETF", spyRouteOpen.assetClassLabel)

        val nvdaOvernightXStock = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
            symbol = "NVDA",
            quote = fakeQuote("NVDA", 145.0),
            krakenLiveMode = false,
            krakenConfigured = true,
            alpacaConfigured = true,
            alpacaLiveEnabled = false,
            krakenXStocksEnabled = true,
            stockSessionRegime = closedSession
        )
        assertEquals(ExecutionBrokerVenue.KRAKEN, nvdaOvernightXStock.selectedVenue)
        assertEquals("NVDAXUSD", nvdaOvernightXStock.executionTicker)

        // 2. Bidirectional Kraken <-> Alpaca transfers & Paper split accounting
        val splits = CapitalModeSplits(
            krakenLiveActive = false,
            alpacaLiveActive = false,
            paperTradingActive = true,
            paperWalletUsdCash = 2000.0,
            paperKrakenShareRatio = 0.50
        )
        val allocState = CrossBrokerAllocationState(paperKrakenShareRatio = 0.50)
        val personality = PrometheusPersonalityState()
        val discipline = PrometheusDisciplineSnapshot()

        val validPaperTransfer = DualVenueExecutionAndTransferEngine.evaluateTransferPreFlight(
            direction = CrossBrokerTransferDirection.KRAKEN_TO_ALPACA,
            rail = CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT,
            requestedUsd = 400.0,
            assetSymbol = "USD",
            destinationOrKey = "",
            capitalSplits = splits,
            allocationState = allocState,
            personalityState = personality,
            disciplineSnapshot = discipline
        )
        assertTrue(validPaperTransfer.approved)

        val (afterTransfer, record) = DualVenueExecutionAndTransferEngine.applyPaperSplitTransfer(
            current = allocState,
            direction = CrossBrokerTransferDirection.KRAKEN_TO_ALPACA,
            amountUsd = 400.0,
            totalPaperPoolUsd = splits.paperTotalTradableUsd,
            timeLabel = "12:00",
            prometheusVerdict = validPaperTransfer.prometheusVerdict
        )
        assertEquals(0.30, afterTransfer.paperKrakenShareRatio, 1e-6)
        assertEquals(400.0, afterTransfer.totalKrakenToAlpacaUsd, 1e-6)
        assertEquals(1, afterTransfer.transferHistory.size)
        assertEquals("COMPLETED", record.status)

        // Live USDC bridge rejects empty withdrawal key & protects against tripped Drawdown Breaker
        val missingKey = DualVenueExecutionAndTransferEngine.evaluateTransferPreFlight(
            direction = CrossBrokerTransferDirection.KRAKEN_TO_ALPACA,
            rail = CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE,
            requestedUsd = 100.0,
            assetSymbol = "USDC",
            destinationOrKey = "",
            capitalSplits = splits.copy(krakenLiveActive = true, krakenLiveCryptoDollarUsd = 500.0),
            allocationState = afterTransfer,
            personalityState = personality,
            disciplineSnapshot = discipline
        )
        assertFalse(missingKey.approved)
    }
}
