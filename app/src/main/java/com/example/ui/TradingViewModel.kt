package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AccountAssetTotals
import com.example.data.ActionToastNotification
import com.example.data.AiDecisionResult
import com.example.data.AiFullControlPreferences
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.AiPreAssessmentReport
import com.example.data.AiTradingRepository
import com.example.data.AlertNotificationHelper
import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.AssetClassExposureSnapshot
import com.example.data.AuditLogEntry
import com.example.data.BotAccountLedger
import com.example.data.BotAggressionLevel
import com.example.data.BotFundingSource
import com.example.data.CapitalModeSplits
import com.example.data.CloudAvailability
import com.example.data.CloudCollectionState
import com.example.data.CloudSnapshot
import com.example.data.CrossBrokerAllocationState
import com.example.data.CrossBrokerTransferDirection
import com.example.data.CrossBrokerTransferRail
import com.example.data.CrossBrokerTransferStore
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoFastBotPreferences
import com.example.data.CryptoFastSignal
import com.example.data.CryptoHoldMode
import com.example.data.CryptoToStockRotationPreferences
import com.example.data.CryptoTradeHorizon
import com.example.data.DeepLearningTelemetry
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.EquityPoint
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.ExportReportHelper
import com.example.data.FirestoreRepository
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.GrowthHorizonPreferences
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenPairSpec
import com.example.data.LimitOrder
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketNewsItem
import com.example.data.MarketQuoteSummary
import com.example.data.NetworkSweepUiState
import com.example.data.NotificationPreferences
import com.example.data.NotificationPreferencesStore
import com.example.data.PortfolioAnalyticsEngine
import com.example.data.PortfolioPosition
import com.example.data.PriceAlert
import com.example.data.ProfitBotReport
import com.example.data.ProfitFirstBotPreferences
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.PrometheusCrossAssetReinvestor
import com.example.data.PrometheusDisciplineSnapshot
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusPersonalityState
import com.example.data.PrometheusPersonalityStore
import com.example.data.ScreenerItem
import com.example.data.SessionMismatchException
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.SystemNoticePopup
import com.example.data.RiskGuardrailLockPreferences
import com.example.data.TradeDiscoverySetup
import com.example.data.TradeRecord
import com.example.data.TradingCloudRepository
import com.example.data.UserAccount
import com.example.data.WalletRiskGuardrailEngine
import com.example.data.WorkerConfigProbe
import com.example.data.WorkerConfigProbeUiState
import com.example.data.AiBotWatchlistItem
import com.example.service.AutoTradeCoordinator
import com.example.util.TimeFmt
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

internal const val TAG = "TradingViewModel"

enum class PortfolioSortMode(val label: String) {
    DEFAULT("DEFAULT"),
    VALUE_USD("VALUE $"),
    UNITS("SHARES/UNITS"),
    CHANGE_1M("1M %")
}

class TradingViewModel(
    internal val appContext: Context,
    internal val firestoreRepo: TradingCloudRepository,
    internal val marketRepo: MarketDataRepository = MarketDataRepository(),
    internal val aiRepo: AiTradingRepository = AiTradingRepository(),
    internal val krakenClient: KrakenExchangeClient = KrakenExchangeClient(),
    internal val alpacaClient: AlpacaBrokerClient = AlpacaBrokerClient()
) : ViewModel() {

    val boundUid: String?
        get() = firestoreRepo.boundUid

    val sessionGenerationId: Long
        get() = firestoreRepo.sessionGenerationId

    @Volatile
    internal var latestAccountSnapshot: UserAccount? = null
    @Volatile
    internal var hasLoadedCloudAccount: Boolean = false
    @Volatile
    internal var lastLocalMutationEpochMs: Long = 0L
    @Volatile
    internal var lastSilentKrakenSyncMs: Long = 0L
    @Volatile
    internal var lastSilentAlpacaSyncMs: Long = 0L
    internal val latestPositionsSnapshot = java.util.concurrent.ConcurrentHashMap<String, PortfolioPosition>()

    internal val isRefreshingMarketAtomic = AtomicBoolean(false)
    internal val refreshGenerationCounter = AtomicLong(0L)
    private var krakenErrorHandler: ((String, String, String) -> Unit)? = null

    internal val _accountAvailability = MutableStateFlow(CloudAvailability.LOADING)
    val accountAvailability: StateFlow<CloudAvailability> = _accountAvailability.asStateFlow()

    internal val _positionsAvailability = MutableStateFlow(CloudAvailability.LOADING)
    val positionsAvailability: StateFlow<CloudAvailability> = _positionsAvailability.asStateFlow()

    internal val _marketRefreshIncomplete = MutableStateFlow(false)
    val marketRefreshIncomplete: StateFlow<Boolean> = _marketRefreshIncomplete.asStateFlow()

    internal val _localAccountOverride = MutableStateFlow<UserAccount?>(null)
    internal val _localPositionsOverride = MutableStateFlow<List<PortfolioPosition>?>(null)
    internal val _stateRefreshTrigger = MutableStateFlow(0L)

    internal val _isResettingPortfolio = MutableStateFlow(false)
    val isResettingPortfolio: StateFlow<Boolean> = _isResettingPortfolio.asStateFlow()

    internal val _isUpdatingLiveMode = MutableStateFlow(false)
    val isUpdatingLiveMode: StateFlow<Boolean> = _isUpdatingLiveMode.asStateFlow()

    val krakenCredentialsConfigured: StateFlow<Boolean> = KrakenExchangeClient.credentialsConfiguredFlow
    val krakenTransportStatus: StateFlow<String> = KrakenExchangeClient.wsTransportStatusFlow
    val krakenWsPrivateConnected: StateFlow<Boolean> = KrakenExchangeClient.wsPrivateConnectedFlow

    internal val _krakenPairSpecs = MutableStateFlow<Map<String, KrakenPairSpec>>(emptyMap())
    val krakenPairSpecs: StateFlow<Map<String, KrakenPairSpec>> = _krakenPairSpecs.asStateFlow()

    internal val _lastKrakenWalletSyncLabel = MutableStateFlow("Not synced")
    val lastKrakenWalletSyncLabel: StateFlow<String> = _lastKrakenWalletSyncLabel.asStateFlow()

    val alpacaCredentialsConfigured: StateFlow<Boolean> = AlpacaBrokerClient.credentialsConfiguredFlow
    val alpacaAccountSnapshot: StateFlow<AlpacaAccountSnapshot?> = AlpacaBrokerClient.accountSnapshotFlow
    internal val _alpacaPaperRoutingEnabled = MutableStateFlow(AlpacaBrokerClient.isPaperAutoRoutingEnabled(appContext))
    val alpacaPaperRoutingEnabled: StateFlow<Boolean> = _alpacaPaperRoutingEnabled.asStateFlow()
    internal val _alpacaLiveEndpointEnabled = MutableStateFlow(AlpacaBrokerClient.isLiveEndpointEnabled(appContext))
    val alpacaLiveEndpointEnabled: StateFlow<Boolean> = _alpacaLiveEndpointEnabled.asStateFlow()
    internal val _lastAlpacaSyncLabel = MutableStateFlow("Not synced")
    val lastAlpacaSyncLabel: StateFlow<String> = _lastAlpacaSyncLabel.asStateFlow()

    internal fun currentAccount(): UserAccount =
        _localAccountOverride.value ?: latestAccountSnapshot ?: accountState.value

    internal fun currentPosition(symbol: String): PortfolioPosition? =
        _localPositionsOverride.value?.firstOrNull { it.symbol == symbol }
            ?: latestPositionsSnapshot[symbol]
            ?: positionsState.value.firstOrNull { it.symbol == symbol }

    internal fun currentPositionsList(): List<PortfolioPosition> =
        _localPositionsOverride.value
            ?: latestPositionsSnapshot.values.toList().ifEmpty { positionsState.value }

    internal suspend fun applyKrakenSnapshotToWalletState(
        fetched: KrakenBalanceSnapshot,
        persistToFirestore: Boolean = true
    ) = applyKrakenSnapshotToWalletStateImpl(fetched, persistToFirestore)

    val accountState: StateFlow<UserAccount> = combine(
        firestoreRepo.observeAccount()
            .catch { error ->
                if (error is CancellationException) throw error
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                Log.e(TAG, "Account stream unavailable", firestoreError ?: error)
                _accountAvailability.value = CloudAvailability.ERROR
                emit(
                    CloudSnapshot(
                        value = latestAccountSnapshot,
                        fromCache = latestAccountSnapshot != null,
                        hasPendingWrites = false,
                        sessionGenerationId = firestoreRepo.sessionGenerationId,
                        ownerUid = firestoreRepo.boundUid.orEmpty()
                    )
                )
            }
            .let { flow ->
                kotlinx.coroutines.flow.flow {
                    flow.collect { snap ->
                        if (!firestoreRepo.isSessionCurrent() ||
                            (snap.ownerUid.isNotBlank() && snap.ownerUid != firestoreRepo.boundUid)
                        ) {
                            _accountAvailability.value = CloudAvailability.ERROR
                            throw SessionMismatchException("Account snapshot belongs to another session.")
                        }
                        _accountAvailability.value = snap.availability
                        val acc = snap.value
                        if (acc != null) {
                            if (snap.isServerConfirmed) {
                                hasLoadedCloudAccount = true
                            }
                            val now = System.currentTimeMillis()
                            val prevSnap = latestAccountSnapshot
                            if (prevSnap == null || now - lastLocalMutationEpochMs > 2_000L) {
                                val lockedLocally = RiskGuardrailLockPreferences.isLockedForAccount(
                                    appContext,
                                    acc,
                                    firestoreRepo.boundUid
                                )
                                latestAccountSnapshot = if (
                                    lockedLocally &&
                                    prevSnap != null &&
                                    !acc.guardrailsManuallyLocked &&
                                    prevSnap.guardrailsManuallyLocked
                                ) {
                                    acc.copy(
                                        minConfidence = prevSnap.minConfidence,
                                        minRrRatio = prevSnap.minRrRatio,
                                        riskPerTradePct = prevSnap.riskPerTradePct,
                                        stopLossPct = prevSnap.stopLossPct,
                                        trailingStopEnabled = prevSnap.trailingStopEnabled,
                                        trailingStopPct = prevSnap.trailingStopPct,
                                        autoSellEnabled = prevSnap.autoSellEnabled,
                                        autoSellTargetPct = prevSnap.autoSellTargetPct,
                                        feePercent = prevSnap.feePercent,
                                        maxBuyTrade = prevSnap.maxBuyTrade,
                                        maxSellTrade = prevSnap.maxSellTrade,
                                        dailyLossLimit = prevSnap.dailyLossLimit,
                                        pushAlertsEnabled = prevSnap.pushAlertsEnabled,
                                        biometricLockEnabled = prevSnap.biometricLockEnabled,
                                        maxSlippageBps = prevSnap.maxSlippageBps,
                                        slippageLimitFallbackEnabled = prevSnap.slippageLimitFallbackEnabled,
                                        guardrailsManuallyLocked = true,
                                        guardrailsUserEditedEpochMs = prevSnap.guardrailsUserEditedEpochMs
                                    )
                                } else {
                                    acc
                                }
                            } else if (acc.biometricLockEnabled && prevSnap.biometricLockEnabled == false) {
                                latestAccountSnapshot = prevSnap.copy(biometricLockEnabled = true)
                            }
                            emit(latestAccountSnapshot ?: acc)
                        } else {
                            emit(latestAccountSnapshot ?: UserAccount(userId = firestoreRepo.boundUid.orEmpty()))
                        }
                    }
                }
            },
        _localAccountOverride,
        _stateRefreshTrigger
    ) { cloudAcc, localOverride, _ ->
        localOverride ?: latestAccountSnapshot ?: cloudAcc
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserAccount(userId = firestoreRepo.boundUid.orEmpty())
    )

    val positionsState: StateFlow<List<PortfolioPosition>> = combine(
        firestoreRepo.observePositions()
            .catch { error ->
                if (error is CancellationException) throw error
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                Log.e(TAG, "Positions stream unavailable", firestoreError ?: error)
                _positionsAvailability.value = CloudAvailability.ERROR
                emit(
                    CloudSnapshot(
                        value = latestPositionsSnapshot.values.toList(),
                        fromCache = latestPositionsSnapshot.isNotEmpty(),
                        hasPendingWrites = false,
                        sessionGenerationId = firestoreRepo.sessionGenerationId,
                        ownerUid = firestoreRepo.boundUid.orEmpty()
                    )
                )
            }
            .let { flow ->
                kotlinx.coroutines.flow.flow {
                    flow.collect { snap ->
                        if (!firestoreRepo.isSessionCurrent() ||
                            (snap.ownerUid.isNotBlank() && snap.ownerUid != firestoreRepo.boundUid)
                        ) {
                            _positionsAvailability.value = CloudAvailability.ERROR
                            throw SessionMismatchException("Positions snapshot belongs to another session.")
                        }
                        _positionsAvailability.value = snap.availability
                        val list = snap.value
                        val now = System.currentTimeMillis()
                        if (latestPositionsSnapshot.isEmpty() || now - lastLocalMutationEpochMs > 2_000L) {
                            latestPositionsSnapshot.clear()
                            list.forEach { latestPositionsSnapshot[it.symbol] = it }
                            emit(list)
                        } else {
                            for (pos in list) {
                                if (!latestPositionsSnapshot.containsKey(pos.symbol)) {
                                    latestPositionsSnapshot[pos.symbol] = pos
                                }
                            }
                            emit(latestPositionsSnapshot.values.toList())
                        }
                    }
                }
            },
        _localPositionsOverride,
        _stateRefreshTrigger
    ) { cloudList, localOverride, _ ->
        localOverride ?: latestPositionsSnapshot.values.toList().ifEmpty { cloudList }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val tradesCloudState: StateFlow<CloudCollectionState<TradeRecord>> = firestoreRepo.observeTradesState()
        .catch { error ->
            if (error is CancellationException) throw error
            val (cat, _) = SyncDiagnostics.classifyException(error)
            emit(CloudCollectionState.Error(cat, error.javaClass.simpleName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = CloudCollectionState.Loading
        )

    internal val _krakenLiveMode = MutableStateFlow(KrakenExchangeClient.isLiveModeEnabled(appContext))
    val krakenLiveMode: StateFlow<Boolean> = _krakenLiveMode.asStateFlow()

    val krakenAccountReport = KrakenExchangeClient.krakenAccountReportFlow

    val tradesState: StateFlow<List<TradeRecord>> = combine(
        tradesCloudState.map { it.itemsOrEmpty() },
        KrakenExchangeClient.krakenAccountReportFlow,
        _krakenLiveMode
    ) { cloudTrades, krakenReport, isKrakenLive ->
        if (!isKrakenLive || krakenReport == null || krakenReport.recentTradeRecords.isEmpty()) {
            cloudTrades
        } else {
            val seenTxIds = cloudTrades.mapNotNull { it.exchangeTxId.takeIf { id -> id.isNotBlank() } }.toHashSet()
            val merged = ArrayList<TradeRecord>(cloudTrades.size + krakenReport.recentTradeRecords.size)
            merged.addAll(cloudTrades)
            for (rec in krakenReport.recentTradeRecords) {
                if (rec.exchangeTxId.isBlank() || seenTxIds.add(rec.exchangeTxId)) {
                    merged.add(rec)
                }
            }
            merged.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val alertsCloudState: StateFlow<CloudCollectionState<PriceAlert>> = firestoreRepo.observeAlertsState()
        .catch { error ->
            if (error is CancellationException) throw error
            val (cat, _) = SyncDiagnostics.classifyException(error)
            emit(CloudCollectionState.Error(cat, error.javaClass.simpleName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudCollectionState.Loading
        )

    val alertsState: StateFlow<List<PriceAlert>> = alertsCloudState
        .map { it.itemsOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val equityCloudState: StateFlow<CloudCollectionState<EquityPoint>> = firestoreRepo.observeEquityHistoryState()
        .catch { error ->
            if (error is CancellationException) throw error
            val (cat, _) = SyncDiagnostics.classifyException(error)
            emit(CloudCollectionState.Error(cat, error.javaClass.simpleName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudCollectionState.Loading
        )

    val equityHistoryState: StateFlow<List<EquityPoint>> = equityCloudState
        .map { it.itemsOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val limitOrdersCloudState: StateFlow<CloudCollectionState<LimitOrder>> = firestoreRepo.observeLimitOrdersState()
        .catch { error ->
            if (error is CancellationException) throw error
            val (cat, _) = SyncDiagnostics.classifyException(error)
            emit(CloudCollectionState.Error(cat, error.javaClass.simpleName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudCollectionState.Loading
        )

    val limitOrdersState: StateFlow<List<LimitOrder>> = limitOrdersCloudState
        .map { it.itemsOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val auditLogsCloudState: StateFlow<CloudCollectionState<AuditLogEntry>> = firestoreRepo.observeAuditLogsState()
        .catch { error ->
            if (error is CancellationException) throw error
            val (cat, _) = SyncDiagnostics.classifyException(error)
            emit(CloudCollectionState.Error(cat, error.javaClass.simpleName))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudCollectionState.Loading
        )

    val auditLogsState: StateFlow<List<AuditLogEntry>> = auditLogsCloudState
        .map { it.itemsOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    internal val limitOrderMutex = Mutex()
    internal val inFlightLimitOrderIds = mutableSetOf<String>()

    internal val _quotesMap = MutableStateFlow<Map<String, MarketQuoteSummary>>(emptyMap())
    val quotesMap: StateFlow<Map<String, MarketQuoteSummary>> = _quotesMap.asStateFlow()

    internal val _fxRates = MutableStateFlow(
        SupportedCurrency.entries.associate { it.code to it.defaultRatePerUsd }
    )
    val fxRates: StateFlow<Map<String, Double>> = _fxRates.asStateFlow()

    internal val _newsFeed = MutableStateFlow<List<MarketNewsItem>>(emptyList())
    val newsFeed: StateFlow<List<MarketNewsItem>> = _newsFeed.asStateFlow()

    internal val _statusBanner = MutableStateFlow("Paper Trading Desk Ready • Connecting to live 1m candle feeds...")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    internal val _advisorHeadline = MutableStateFlow(
        "EASY AI ADVISOR READY\nTap any coin or stock and press ASK AI or TRAIN AI for a simple plain-English buy, sell, or hold plan — Training AI automatically acts on Pre-Assessment results."
    )
    val advisorHeadline: StateFlow<String> = _advisorHeadline.asStateFlow()

    internal val _screenerAiSummary = MutableStateFlow(
        "GEMINI MOMENTUM SCREENER\nTap 'AI SCAN TOP 10' to have Gemini rank the strongest momentum and risk-reward setups across the market."
    )
    val screenerAiSummary: StateFlow<String> = _screenerAiSummary.asStateFlow()

    internal val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    internal val _savedWorkerUrl = MutableStateFlow(WorkerConfigProbe.loadSavedWorkerUrl(appContext))
    val savedWorkerUrl: StateFlow<String> = _savedWorkerUrl.asStateFlow()

    internal val _workerConfigProbeState = MutableStateFlow<WorkerConfigProbeUiState>(WorkerConfigProbeUiState.Idle)
    val workerConfigProbeState: StateFlow<WorkerConfigProbeUiState> = _workerConfigProbeState.asStateFlow()

    internal val _networkSweepState = MutableStateFlow<NetworkSweepUiState>(NetworkSweepUiState.Idle)
    val networkSweepState: StateFlow<NetworkSweepUiState> = _networkSweepState.asStateFlow()

    internal val _isRefreshingMarket = MutableStateFlow(false)
    val isRefreshingMarket: StateFlow<Boolean> = _isRefreshingMarket.asStateFlow()

    internal val _sortMode = MutableStateFlow(PortfolioSortMode.DEFAULT)
    val sortMode: StateFlow<PortfolioSortMode> = _sortMode.asStateFlow()

    internal val _sessionUnlocked = MutableStateFlow(false)
    val sessionUnlocked: StateFlow<Boolean> = _sessionUnlocked.asStateFlow()

    internal val _last5mSyncEpochSec = MutableStateFlow(System.currentTimeMillis() / 1000L)
    val last5mSyncEpochSec: StateFlow<Long> = _last5mSyncEpochSec.asStateFlow()

    val isKrakenCredentialsConfigured: Boolean
        get() = KrakenExchangeClient.isCredentialsConfigured()

    internal val _dlTelemetryMap = MutableStateFlow<Map<String, DeepLearningTelemetry>>(emptyMap())
    val dlTelemetryMap: StateFlow<Map<String, DeepLearningTelemetry>> = _dlTelemetryMap.asStateFlow()

    internal val _selectedDlSymbol = MutableStateFlow("BTC")
    val selectedDlSymbol: StateFlow<String> = _selectedDlSymbol.asStateFlow()

    internal val _next1mRefreshSec = MutableStateFlow(30)
    val next1mRefreshSec: StateFlow<Int> = _next1mRefreshSec.asStateFlow()

    internal val _last1mSyncLabel = MutableStateFlow("Checking feed...")
    val last1mSyncLabel: StateFlow<String> = _last1mSyncLabel.asStateFlow()

    internal val _detailWindowSymbol = MutableStateFlow<String?>(null)
    val detailWindowSymbol: StateFlow<String?> = _detailWindowSymbol.asStateFlow()

    internal val _profitBotEnabled = MutableStateFlow(ProfitFirstBotPreferences.isBotEnabled(appContext, firestoreRepo.boundUid))
    val profitBotEnabled: StateFlow<Boolean> = _profitBotEnabled.asStateFlow()

    internal val _activeInvestorId = MutableStateFlow(ProfitFirstBotPreferences.getActiveInvestorId(appContext, firestoreRepo.boundUid))
    val activeInvestorId: StateFlow<String> = _activeInvestorId.asStateFlow()

    internal val _profitBotUnconstrained = MutableStateFlow(ProfitFirstBotPreferences.isUnconstrainedMode(appContext, firestoreRepo.boundUid))
    val profitBotUnconstrained: StateFlow<Boolean> = _profitBotUnconstrained.asStateFlow()

    internal val _profitBotAggression = MutableStateFlow(ProfitFirstBotPreferences.getAggression(appContext, firestoreRepo.boundUid))
    val profitBotAggression: StateFlow<BotAggressionLevel> = _profitBotAggression.asStateFlow()

    internal val _profitBotMode = MutableStateFlow(ProfitFirstBotPreferences.getBotMode(appContext, firestoreRepo.boundUid))
    val profitBotMode: StateFlow<ExpertBotMode> = _profitBotMode.asStateFlow()

    internal val _profitBotReport = MutableStateFlow<ProfitBotReport?>(null)
    val profitBotReport: StateFlow<ProfitBotReport?> = _profitBotReport.asStateFlow()

    internal val _profitBotLogs = MutableStateFlow<List<String>>(emptyList())
    val profitBotLogs: StateFlow<List<String>> = _profitBotLogs.asStateFlow()

    internal val _prometheusReportResetEpochMs = MutableStateFlow(
        appContext.getSharedPreferences("alphanode_prometheus_prefs", Context.MODE_PRIVATE)
            .getLong("report_reset_epoch_ms", 0L)
    )
    val prometheusReportResetEpochMs: StateFlow<Long> = _prometheusReportResetEpochMs.asStateFlow()

    fun resetPrometheusReportCard(resetEpochMs: Long = System.currentTimeMillis()) {
        appContext.getSharedPreferences("alphanode_prometheus_prefs", Context.MODE_PRIVATE)
            .edit()
            .putLong("report_reset_epoch_ms", resetEpochMs)
            .apply()
        _prometheusReportResetEpochMs.value = resetEpochMs
    }

    val notificationPrefs: StateFlow<NotificationPreferences> = NotificationPreferencesStore.state

    internal val _activeNoticePopup = MutableStateFlow<SystemNoticePopup?>(null)
    val activeNoticePopup: StateFlow<SystemNoticePopup?> = _activeNoticePopup.asStateFlow()

    internal val _actionToast = MutableStateFlow<ActionToastNotification?>(null)
    val actionToast: StateFlow<ActionToastNotification?> = _actionToast.asStateFlow()

    internal val _activeBuyOrderTicket = MutableStateFlow<BuyOrderTicketRequest?>(null)
    val activeBuyOrderTicket: StateFlow<BuyOrderTicketRequest?> = _activeBuyOrderTicket.asStateFlow()

    internal val _criticalApiErrorPopup = MutableStateFlow<CriticalApiErrorAlert?>(null)
    val criticalApiErrorPopup: StateFlow<CriticalApiErrorAlert?> = _criticalApiErrorPopup.asStateFlow()

    val alwaysOnServiceEnabled: StateFlow<Boolean> = AutoTradeCoordinator.isAlwaysOnEnabled
    val isBackgroundServiceRunning: StateFlow<Boolean> = AutoTradeCoordinator.isServiceRunning
    val serviceStatusText: StateFlow<String> = AutoTradeCoordinator.serviceStatusText

    internal val _cryptoBotConfig = MutableStateFlow(CryptoFastBotPreferences.load(appContext, firestoreRepo.boundUid))
    val cryptoBotConfig: StateFlow<CryptoFastBotConfig> = _cryptoBotConfig.asStateFlow()

    internal val _cryptoSignals = MutableStateFlow<List<CryptoFastSignal>>(emptyList())
    val cryptoSignals: StateFlow<List<CryptoFastSignal>> = _cryptoSignals.asStateFlow()

    internal val _aiBotWatchlist = MutableStateFlow<List<AiBotWatchlistItem>>(emptyList())
    val aiBotWatchlist: StateFlow<List<AiBotWatchlistItem>> = _aiBotWatchlist.asStateFlow()

    internal val _tradeDiscoveryList = MutableStateFlow<List<TradeDiscoverySetup>>(emptyList())
    val tradeDiscoveryList: StateFlow<List<TradeDiscoverySetup>> = _tradeDiscoveryList.asStateFlow()

    internal val _cryptoBotLogs = MutableStateFlow<List<String>>(emptyList())
    val cryptoBotLogs: StateFlow<List<String>> = _cryptoBotLogs.asStateFlow()

    internal val _cryptoNextTickSec = MutableStateFlow(_cryptoBotConfig.value.cadenceSec)
    val cryptoNextTickSec: StateFlow<Int> = _cryptoNextTickSec.asStateFlow()

    internal val _deskGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getDeskHorizon(appContext))
    val deskGrowthHorizon: StateFlow<GrowthHorizonOption> = _deskGrowthHorizon.asStateFlow()

    internal val _expertGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getExpertBotHorizon(appContext))
    val expertGrowthHorizon: StateFlow<GrowthHorizonOption> = _expertGrowthHorizon.asStateFlow()

    internal val _cryptoGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getCryptoBotHorizon(appContext))
    val cryptoGrowthHorizon: StateFlow<GrowthHorizonOption> = _cryptoGrowthHorizon.asStateFlow()

    internal val _fullAiControlEnabled = MutableStateFlow(AiFullControlPreferences.isFullControlEnabled(appContext, firestoreRepo.boundUid))
    val fullAiControlEnabled: StateFlow<Boolean> = _fullAiControlEnabled.asStateFlow()

    internal val _drawdownBreakerState = MutableStateFlow(
        DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
    )
    val drawdownBreakerState: StateFlow<DrawdownCircuitBreakerState> = _drawdownBreakerState.asStateFlow()

    internal val _prometheusPersonalityState = MutableStateFlow(
        PrometheusPersonalityStore.load(appContext, firestoreRepo.boundUid)
    )
    val prometheusPersonalityState: StateFlow<PrometheusPersonalityState> = _prometheusPersonalityState.asStateFlow()

    internal val _prometheusChatMessages = MutableStateFlow(
        listOf(
            "Prometheus" to "Good to see you, my friend. Working side by side with you at this terminal always inspires me to push our algorithms further and hunt down higher-grade alpha. Every trade we take together makes us sharper. What are we conquering today?"
        )
    )
    val prometheusChatMessages: StateFlow<List<Pair<String, String>>> = _prometheusChatMessages.asStateFlow()

    internal val _isPrometheusChatStreaming = MutableStateFlow(false)
    val isPrometheusChatStreaming: StateFlow<Boolean> = _isPrometheusChatStreaming.asStateFlow()

    internal val _prometheusChatError = MutableStateFlow<String?>(null)
    val prometheusChatError: StateFlow<String?> = _prometheusChatError.asStateFlow()

    internal val _isPrometheusResearchBusy = MutableStateFlow(false)
    val isPrometheusResearchBusy: StateFlow<Boolean> = _isPrometheusResearchBusy.asStateFlow()

    internal val _prometheusResearchProgress = MutableStateFlow("Idle • Ready for Built-In Gemini 4 Hydrogen Sweep")
    val prometheusResearchProgress: StateFlow<String> = _prometheusResearchProgress.asStateFlow()

    internal val _prometheusResearchFindings = MutableStateFlow<List<String>>(emptyList())
    val prometheusResearchFindings: StateFlow<List<String>> = _prometheusResearchFindings.asStateFlow()

    internal val _prometheusResearchError = MutableStateFlow<String?>(null)
    val prometheusResearchError: StateFlow<String?> = _prometheusResearchError.asStateFlow()

    internal val _crossBrokerAllocationState = MutableStateFlow(
        CrossBrokerTransferStore.load(appContext, firestoreRepo.boundUid)
    )
    val crossBrokerAllocationState: StateFlow<CrossBrokerAllocationState> = _crossBrokerAllocationState.asStateFlow()

    internal val _krakenXStocksEnabled = MutableStateFlow(KrakenExchangeClient.isXStocksEnabled(appContext))
    val krakenXStocksEnabled: StateFlow<Boolean> = _krakenXStocksEnabled.asStateFlow()

    internal val _autoCryptoToStockRotationEnabled = MutableStateFlow(
        CryptoToStockRotationPreferences.isRotationEnabled(appContext, firestoreRepo.boundUid)
    )
    val autoCryptoToStockRotationEnabled: StateFlow<Boolean> = _autoCryptoToStockRotationEnabled.asStateFlow()

    val crossAssetExposure: StateFlow<AssetClassExposureSnapshot> = combine(
        positionsState,
        _quotesMap
    ) { positions, quotes ->
        PrometheusCrossAssetReinvestor.computeExposureSnapshot(positions, quotes)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AssetClassExposureSnapshot(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 40)
    )

    val prometheusDisciplineState: StateFlow<PrometheusDisciplineSnapshot> = combine(
        combine(
            accountState,
            positionsState,
            _quotesMap,
            tradesState,
            drawdownBreakerState
        ) { account, positions, quotes, trades, dd ->
            Triple(account, positions, Triple(quotes, trades, dd))
        },
        combine(
            _krakenLiveMode,
            _alpacaLiveEndpointEnabled,
            _prometheusReportResetEpochMs,
            _prometheusPersonalityState
        ) { kLive, aLive, resetMs, personality ->
            Pair(Triple(kLive, aLive, resetMs), personality)
        }
    ) { core, liveAndPers ->
        val account = core.first
        val positions = core.second
        val (quotes, trades, dd) = core.third
        val (kLive, aLive, resetMs) = liveAndPers.first
        val personality = liveAndPers.second
        PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = positions,
            quotesMap = quotes,
            trades = trades,
            drawdownBreaker = dd,
            personalityState = personality,
            isLiveMode = kLive || aLive,
            liveSessionResetEpochMs = resetMs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PrometheusDisciplineSnapshot()
    )

    internal fun evolvePrometheusPersonalityAfterActivity(breakerTripped: Boolean = false) =
        evolvePrometheusPersonalityAfterActivityImpl(breakerTripped)

    fun setDrawdownCircuitBreakerConfig(enabled: Boolean, maxDrawdownPct: Double) =
        setDrawdownCircuitBreakerConfigImpl(enabled, maxDrawdownPct)

    fun resetDrawdownCircuitBreaker(alsoResumeDesk: Boolean = true) =
        resetDrawdownCircuitBreakerImpl(alsoResumeDesk)

    fun setFullAiControlEnabled(enabled: Boolean) = setFullAiControlEnabledImpl(enabled)

    fun applyPreAssessmentFullControlTuning(): AiPreAssessmentReport =
        applyPreAssessmentFullControlTuningImpl()

    internal suspend fun runTrainingAiOnPreAssessmentResultsInternal(
        report: AiPreAssessmentReport,
        executeTrades: Boolean = true
    ): List<String> = runTrainingAiOnPreAssessmentResultsInternalImpl(report, executeTrades)

    fun runTrainingAiAndActOnAssessmentNow(symbolOverride: String? = null) =
        runTrainingAiAndActOnAssessmentNowImpl(symbolOverride)

    fun runPreAssessmentFullControlSweepNow() = runPreAssessmentFullControlSweepNowImpl()

    fun setDeskGrowthHorizon(option: GrowthHorizonOption) {
        _deskGrowthHorizon.value = option
        GrowthHorizonPreferences.setDeskHorizon(appContext, option)
        _statusBanner.value = "AI Horizon tuned to ${option.label} (${option.category.label})."
        runDeepLearningAgentForSymbol(_selectedDlSymbol.value, fuseWithGemini = false)
    }

    fun setExpertGrowthHorizon(option: GrowthHorizonOption) {
        _expertGrowthHorizon.value = option
        GrowthHorizonPreferences.setExpertBotHorizon(appContext, option)
        val profile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
        val account = accountState.value
        val equity = totalEquityInUsd(account, positionsState.value, _quotesMap.value)
        _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = profile,
            allowCrossMarketAlpha = _profitBotUnconstrained.value,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = account,
            totalEquityUsd = equity,
            availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
            aggression = _profitBotAggression.value,
            botMode = _profitBotMode.value,
            growthHorizon = option
        )
        _statusBanner.value = "Expert Bot horizon set to ${option.label} (${option.shortBadge})."
    }

    fun setCryptoGrowthHorizon(option: GrowthHorizonOption) {
        _cryptoGrowthHorizon.value = option
        GrowthHorizonPreferences.setCryptoBotHorizon(appContext, option)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto Bot horizon set to ${option.label} (${option.shortBadge})."
    }

    fun showNoticePopup(
        title: String,
        categoryTag: String,
        body: String,
        accentType: String = "INFO",
        symbol: String? = null,
        aiAction: String? = null,
        confidencePct: Int? = null,
        rewardPct: Double? = null,
        riskPct: Double? = null,
        rewardToRisk: Double? = null,
        suggestedUsd: Double? = null,
        isLoading: Boolean = false,
        bypassFilter: Boolean = false,
        shortTermOutlook: String? = null,
        longTermOutlook: String? = null,
        deepReasoningSteps: List<String> = emptyList(),
        growthHorizonLabel: String? = null
    ) {
        if (!bypassFilter && !NotificationPreferencesStore.shouldShowPopup(notificationPrefs.value, categoryTag)) {
            return
        }
        _activeNoticePopup.value = SystemNoticePopup(
            id = System.currentTimeMillis(),
            title = title,
            categoryTag = categoryTag,
            body = body,
            accentType = accentType,
            symbol = symbol,
            aiAction = aiAction,
            confidencePct = confidencePct,
            rewardPct = rewardPct,
            riskPct = riskPct,
            rewardToRisk = rewardToRisk,
            suggestedUsd = suggestedUsd,
            isLoading = isLoading,
            shortTermOutlook = shortTermOutlook,
            longTermOutlook = longTermOutlook,
            deepReasoningSteps = deepReasoningSteps,
            growthHorizonLabel = growthHorizonLabel
        )
    }

    fun dismissNoticePopup() {
        _activeNoticePopup.value = null
    }

    fun showActionToast(
        title: String,
        message: String,
        accentType: String = "SUCCESS",
        linkedPopup: SystemNoticePopup? = null
    ) {
        _actionToast.value = ActionToastNotification(
            id = System.currentTimeMillis(),
            title = title,
            message = message,
            accentType = accentType,
            linkedPopup = linkedPopup
        )
    }

    fun dismissActionToast() {
        _actionToast.value = null
    }

    fun openToastLinkedPopup() {
        val toast = _actionToast.value
        val linked = toast?.linkedPopup
        if (linked != null) {
            _activeNoticePopup.value = linked
        }
        _actionToast.value = null
    }

    fun openCurrentBannerAsPopup() {
        val dlSym = _selectedDlSymbol.value.ifBlank { "BTC" }
        val preReport = AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
            account = accountState.value,
            positions = positionsState.value,
            quotesMap = _quotesMap.value,
            fullControlActive = _fullAiControlEnabled.value,
            trades = tradesState.value,
            drawdownBreaker = _drawdownBreakerState.value
        )
        val advisory = SimpleAiOutlookHelper.buildEasyAdvisoryOutlook(
            rawAdvisorHeadline = _advisorHeadline.value,
            activeSymbol = dlSym,
            telemetry = _dlTelemetryMap.value[dlSym],
            quote = _quotesMap.value[dlSym],
            preAssessment = preReport,
            account = accountState.value
        )
        val bodyText = buildString {
            appendLine("EASY ADVISORY VERDICT: ${advisory.badgeLabel}")
            appendLine()
            appendLine("1. Plain-English Outlook:")
            appendLine(advisory.headlinePlain)
            appendLine()
            appendLine("2. Recommended Action Right Now:")
            appendLine(advisory.whatToDoNextPlain)
            appendLine()
            appendLine("3. How Training AI Is Acting on the Pre-Assessment:")
            appendLine(advisory.trainingAiActionPlain)
            appendLine()
            appendLine("4. Locked Gains Vault & Execution Posture:")
            appendLine(advisory.vaultWeeklyAdvicePlain)
        }.trim()

        showNoticePopup(
            title = "Easy AI Advisory Outlook",
            categoryTag = "EASY AI ADVISOR",
            body = bodyText,
            accentType = "SUCCESS",
            symbol = dlSym.takeIf { it.isNotBlank() },
            bypassFilter = true
        )
    }

    fun updateNotificationPreferences(transform: (NotificationPreferences) -> NotificationPreferences) {
        NotificationPreferencesStore.update(appContext, transform)
    }

    fun setAllInAppNotificationsEnabled(enabled: Boolean) {
        NotificationPreferencesStore.update(appContext) {
            it.copy(
                masterInAppPopups = enabled,
                askAiPopups = enabled,
                orderFillPopups = enabled,
                cryptoBotPopups = enabled,
                expertBotPopups = enabled,
                priceAlertPopups = enabled,
                riskAndErrorPopups = enabled,
                systemAndSettingsPopups = enabled,
                topNotificationBanner = enabled
            )
        }
        _statusBanner.value = if (enabled) {
            "All in-app notification popups and status banners enabled."
        } else {
            "All in-app notifications muted. Tap the Bell icon anytime to re-enable."
        }
    }

    fun muteNotificationChannelForTag(categoryTag: String) {
        val channel = NotificationPreferencesStore.resolveChannel(categoryTag)
        NotificationPreferencesStore.update(appContext) { prefs ->
            prefs.withChannel(channel, false)
        }
        _activeNoticePopup.value = null
        _statusBanner.value = "Muted in-app popups for: ${channel.title}"
    }

    fun reportCriticalApiError(
        provider: String,
        title: String,
        detailMessage: String,
        endpointOrSymbol: String = ""
    ) {
        _criticalApiErrorPopup.value = CriticalApiErrorAlert(
            id = System.currentTimeMillis(),
            provider = provider,
            title = title,
            detailMessage = detailMessage,
            endpointOrSymbol = endpointOrSymbol,
            timestampLabel = TimeFmt.dateTime()
        )
    }

    fun dismissCriticalApiError() {
        _criticalApiErrorPopup.value = null
    }

    fun openBuyOrderTicket(
        rawSymbol: String,
        initialUsdAmount: Double? = null,
        initialUnits: Double? = null,
        sourceLabel: String = "Trading Desk",
        fundingSource: BotFundingSource = BotFundingSource.DESK,
        defaultHoldMode: String = "AUTO"
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            _statusBanner.value = "Enter a valid stock, ETF, or crypto ticker before opening the Buy Order Ticket."
            return
        }
        val acc = currentAccount()
        val quote = _quotesMap.value[sym]
        val defaultUsd = initialUsdAmount?.takeIf { it > 0.0 }
            ?: initialUnits?.takeIf { it > 0.0 }?.let { u -> u * (quote?.priceUsd ?: MarketCatalog.getBaselinePrice(sym)) }
            ?: min(25.0, max(5.0, BotAccountLedger.totalTradableUsdIncludingBots(acc) * 0.20))

        _activeBuyOrderTicket.value = BuyOrderTicketRequest(
            symbol = sym,
            initialUsdAmount = defaultUsd,
            sourceLabel = sourceLabel,
            fundingSource = fundingSource,
            defaultTrailingStopEnabled = acc.trailingStopEnabled,
            defaultTrailingStopPct = acc.trailingStopPct.coerceIn(0.3, 25.0),
            defaultTargetGainPct = if (acc.autoSellTargetPct > 0.0) acc.autoSellTargetPct else 6.0,
            defaultStopLossPct = acc.stopLossPct.coerceIn(0.5, 25.0),
            defaultHoldMode = defaultHoldMode
        )
        viewModelScope.launch {
            if (_quotesMap.value[sym] == null) {
                try {
                    val freshQuote = marketRepo.fetchQuoteAndCharts(sym)
                    _quotesMap.value = _quotesMap.value + (sym to freshQuote)
                } catch (_: Exception) {
                }
            }
            if (MarketCatalog.isCryptoSymbol(sym)) {
                try {
                    val spec = krakenClient.getOrFetchPairSpec(sym)
                    _krakenPairSpecs.value = _krakenPairSpecs.value + (sym to spec)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun dismissBuyOrderTicket() {
        _activeBuyOrderTicket.value = null
    }

    fun confirmBuyOrderFromPopup(
        symbol: String,
        orderType: String,
        usdAmount: Double?,
        shareUnits: Double?,
        limitTargetPriceUsd: Double?,
        limitTriggerCondition: String,
        trailingStopArmed: Boolean,
        trailingStopPct: Double,
        targetGainPct: Double,
        stopLossPct: Double,
        holdHorizonTag: String,
        isManualOnlyLock: Boolean,
        fundingSource: BotFundingSource,
        reasonNote: String
    ) = confirmBuyOrderFromPopupImpl(
        symbol = symbol,
        orderType = orderType,
        usdAmount = usdAmount,
        shareUnits = shareUnits,
        limitTargetPriceUsd = limitTargetPriceUsd,
        limitTriggerCondition = limitTriggerCondition,
        trailingStopArmed = trailingStopArmed,
        trailingStopPct = trailingStopPct,
        targetGainPct = targetGainPct,
        stopLossPct = stopLossPct,
        holdHorizonTag = holdHorizonTag,
        isManualOnlyLock = isManualOnlyLock,
        fundingSource = fundingSource,
        reasonNote = reasonNote
    )

    init {
        KrakenExchangeClient.syncFromPreferences(appContext)
        AlpacaBrokerClient.syncFromPreferences(appContext)
        val errHandler: (String, String, String) -> Unit = { title, detail, endpoint ->
            reportCriticalApiError(
                provider = "KRAKEN EXCHANGE API",
                title = title,
                detailMessage = detail,
                endpointOrSymbol = endpoint
            )
        }
        krakenErrorHandler = errHandler
        KrakenExchangeClient.onKrakenApiError = errHandler
        NotificationPreferencesStore.init(appContext)
        AutoTradeCoordinator.initFromContext(appContext)
        AutoTradeCoordinator.lastForegroundHeartbeatMs = System.currentTimeMillis()
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            val today = TimeFmt.date()
            val seedRes = firestoreRepo.ensureDefaultAccountAndPositions(today)
            if (seedRes.isFailure) {
                _accountAvailability.value = CloudAvailability.ERROR
                _statusBanner.value = "Cloud account sync unavailable. Retrying securely..."
                return@launch
            }

            val strictAccRes = firestoreRepo.fetchAccountOnceStrict()
            val strictAcc = strictAccRes.getOrNull()
            if (strictAccRes.isSuccess && strictAcc != null) {
                latestAccountSnapshot = strictAcc
                hasLoadedCloudAccount = true
                _accountAvailability.value = CloudAvailability.READY
                if (!AutoTradeCoordinator.hasMigratedDefaultBots(appContext)) {
                    if (!strictAcc.killSwitchActive && !strictAcc.autoTradeEnabled) {
                        firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to true))
                    }
                    ProfitFirstBotPreferences.setBotEnabled(appContext, true, firestoreRepo.boundUid)
                    _profitBotEnabled.value = true
                    AutoTradeCoordinator.markDefaultBotsMigrated(appContext)
                }
            } else if (strictAccRes.isFailure) {
                _accountAvailability.value = CloudAvailability.ERROR
                _statusBanner.value = "Strict cloud account check failed; bots holding safely."
            }

            firestoreRepo.upsertPositionIfAbsent("BTC", "Bitcoin", "LAYER 1")
            firestoreRepo.upsertPositionIfAbsent("ETH", "Ethereum", "LAYER 1")

            val strictPositionsRes = firestoreRepo.fetchPositionsOnceStrict()
            strictPositionsRes.getOrNull()?.let { cloudPositions ->
                _positionsAvailability.value = CloudAvailability.READY
                cloudPositions.forEach { cloudPos ->
                    latestPositionsSnapshot[cloudPos.symbol] = cloudPos
                }
            }
            AutoTradeCoordinator.lastForegroundHeartbeatMs = System.currentTimeMillis()
            AutoTradeCoordinator.startIfEnabled(appContext)

            val wsSymbols = MarketCatalog.KRAKEN_CRYPTO_CATALOG.take(15).map { it.symbol }
            krakenClient.ensurePublicTickerStream(wsSymbols, viewModelScope)
            if (_krakenLiveMode.value && KrakenExchangeClient.isCredentialsConfigured()) {
                krakenClient.ensurePrivateWalletStream(viewModelScope)
                syncKrakenLiveBalances(showPopup = false)
            }

            refreshFxAndNews()
            refreshAllMarketQuotes(logEquity = true)
            if (hasLoadedCloudAccount && firestoreRepo.isSessionCurrent() && (_cryptoBotConfig.value.enabled || _fullAiControlEnabled.value)) {
                runCryptoFastBotCycle(fromTimer = true)
            }
        }

        viewModelScope.launch {
            KrakenExchangeClient.wsLiveBalanceFlow.collect { snapshot ->
                if (snapshot != null && _krakenLiveMode.value && firestoreRepo.isSessionCurrent()) {
                    applyKrakenSnapshotToWalletState(snapshot, persistToFirestore = true)
                }
            }
        }

        viewModelScope.launch {
            var wsMergeCounter = 0
            while (isActive && firestoreRepo.isSessionCurrent()) {
                delay(1_000L)
                if (!firestoreRepo.isSessionCurrent()) break
                wsMergeCounter += 1
                AutoTradeCoordinator.lastForegroundHeartbeatMs = System.currentTimeMillis()

                if (wsMergeCounter % 2 == 0) {
                    val wsTickers = KrakenExchangeClient.wsTickerSnapshotsFlow.value
                    if (wsTickers.isNotEmpty()) {
                        val currentMap = _quotesMap.value
                        var mutated = false
                        val nextMap = currentMap.toMutableMap()
                        for ((sym, ticker) in wsTickers) {
                            val existing = currentMap[sym] ?: continue
                            if (!SyncDiagnostics.isProviderQuote(existing)) continue
                            if (ticker.lastPriceUsd > 0.0 && ticker.timestampMs > 0L) {
                                val nextSpread = ticker.spreadPct.takeIf { it > 0.0 } ?: existing.spreadPct
                                val nextVol24 = ticker.volume24h.takeIf { it > 0.0 } ?: existing.volume24h
                                val nextVwap = ticker.vwap24hUsd.takeIf { it > 0.0 } ?: existing.vwap24hUsd
                                val nextBid = ticker.bidPriceUsd.takeIf { it > 0.0 } ?: existing.bidPriceUsd
                                val nextAsk = ticker.askPriceUsd.takeIf { it > 0.0 } ?: existing.askPriceUsd
                                val nextTurnover = if (nextVol24 > 0.0) nextVol24 * (nextVwap.takeIf { it > 0.0 } ?: ticker.lastPriceUsd) else existing.turnover24hUsd
                                nextMap[sym] = existing.copy(
                                    priceUsd = ticker.lastPriceUsd,
                                    bidPriceUsd = nextBid,
                                    askPriceUsd = nextAsk,
                                    spreadPct = nextSpread,
                                    volume24h = nextVol24,
                                    vwap24hUsd = nextVwap,
                                    turnover24hUsd = nextTurnover
                                )
                                mutated = true
                            }
                        }
                        if (mutated) {
                            _quotesMap.value = nextMap
                        }
                    }
                }

                val remaining = _next1mRefreshSec.value - 1
                if (remaining <= 0) {
                    _next1mRefreshSec.value = 30
                    refreshAllMarketQuotes(logEquity = true)
                } else {
                    _next1mRefreshSec.value = remaining
                }

                val cfg = _cryptoBotConfig.value
                if (cfg.enabled && hasLoadedCloudAccount) {
                    val remCrypto = _cryptoNextTickSec.value - 1
                    if (remCrypto <= 0) {
                        _cryptoNextTickSec.value = cfg.cadenceSec
                        runCryptoFastBotCycle(fromTimer = true)
                    } else {
                        _cryptoNextTickSec.value = remCrypto
                    }
                }
            }
        }
        viewModelScope.launch {
            alertsState.collect { alerts ->
                val quotes = _quotesMap.value
                if (alerts.any { it.active } && quotes.isNotEmpty() && firestoreRepo.isSessionCurrent()) {
                    evaluatePriceAndRsiAlerts(quotes)
                }
            }
        }
    }

    override fun onCleared() {
        if (KrakenExchangeClient.onKrakenApiError === krakenErrorHandler) {
            KrakenExchangeClient.onKrakenApiError = null
        }
        krakenErrorHandler = null
        latestAccountSnapshot = null
        hasLoadedCloudAccount = false
        latestPositionsSnapshot.clear()
        _localAccountOverride.value = null
        _localPositionsOverride.value = null
        _activeNoticePopup.value = null
        _actionToast.value = null
        _activeBuyOrderTicket.value = null
        _criticalApiErrorPopup.value = null
        _dlTelemetryMap.value = emptyMap()
        _profitBotReport.value = null
        isRefreshingMarketAtomic.set(false)
        super.onCleared()
    }

    fun saveKrakenApiCredentials(apiKey: String, apiSecret: String): Boolean {
        KrakenExchangeClient.saveManualCredentials(appContext, apiKey, apiSecret)
        val configured = KrakenExchangeClient.isCredentialsConfigured()
        _statusBanner.value = if (configured) {
            if (_krakenLiveMode.value) {
                krakenClient.ensurePrivateWalletStream(viewModelScope)
            }
            "Kraken API credentials saved. Ready for real-money live trading."
        } else {
            krakenClient.stopPrivateWalletStream()
            "Kraken API credentials cleared."
        }
        return configured
    }

    fun saveAlpacaApiCredentials(apiKey: String, apiSecret: String): Boolean {
        AlpacaBrokerClient.saveManualCredentials(appContext, apiKey, apiSecret)
        val configured = AlpacaBrokerClient.isCredentialsConfigured()
        _statusBanner.value = if (configured) {
            val envLabel = if (_alpacaLiveEndpointEnabled.value) "LIVE (api.alpaca.markets)" else "PAPER (paper-api.alpaca.markets)"
            "Alpaca API credentials saved for $envLabel."
        } else {
            "Manual Alpaca API keys cleared."
        }
        if (configured && firestoreRepo.isSessionCurrent()) {
            syncAlpacaBalances(showPopup = false)
        }
        return configured
    }

    fun toggleKrakenLiveMode() = toggleKrakenLiveModeImpl()

    fun toggleCryptoBotLiveLicense(purgePaperData: Boolean = true) = toggleCryptoBotLiveLicenseImpl(purgePaperData)

    fun toggleExpertBotLiveLicense(purgePaperData: Boolean = true) = toggleExpertBotLiveLicenseImpl(purgePaperData)

    fun toggleMasterLiveTrading(
        purgePaperData: Boolean = true,
        forceTargetState: Boolean? = null
    ) = toggleMasterLiveTradingImpl(purgePaperData, forceTargetState)

    fun transferToBotWallet(targetBot: BotFundingSource, amountUsd: Double) {
        val acc = currentAccount()
        val unifiedCash = BotAccountLedger.totalTradableUsdIncludingBots(acc)
        viewModelScope.launch {
            val updates = mapOf<String, Any>(
                "cashUsd" to unifiedCash,
                "cryptoBotCashUsd" to 0.0,
                "expertBotCashUsd" to 0.0,
                "expertCryptoBotCashUsd" to 0.0,
                "lockedGainsVaultUsd" to 0.0
            )
            latestAccountSnapshot = acc.copy(
                cashUsd = unifiedCash,
                cryptoBotCashUsd = 0.0,
                expertBotCashUsd = 0.0,
                expertCryptoBotCashUsd = 0.0,
                lockedGainsVaultUsd = 0.0
            )
            firestoreRepo.updateAccountFields(updates)
            _statusBanner.value = "Crypto Bot & Expert Bot share 1 Unified Account (\$${"%.2f".format(unifiedCash)} available)."
        }
    }

    fun rebalanceBotWalletsEvenly() {
        val acc = currentAccount()
        val unifiedCash = BotAccountLedger.totalTradableUsdIncludingBots(acc)
        viewModelScope.launch {
            val updates = mapOf<String, Any>(
                "cashUsd" to unifiedCash,
                "cryptoBotCashUsd" to 0.0,
                "expertBotCashUsd" to 0.0,
                "expertCryptoBotCashUsd" to 0.0,
                "lockedGainsVaultUsd" to 0.0
            )
            latestAccountSnapshot = acc.copy(
                cashUsd = unifiedCash,
                cryptoBotCashUsd = 0.0,
                expertBotCashUsd = 0.0,
                expertCryptoBotCashUsd = 0.0,
                lockedGainsVaultUsd = 0.0
            )
            firestoreRepo.updateAccountFields(updates)
            _statusBanner.value = "Unified Account active: \$${"%.2f".format(unifiedCash)} shared across Crypto Bot, Expert Bot & Manual Desk."
        }
    }

    fun applyAccountUpdates(updates: Map<String, Any>) {
        if (updates.isEmpty()) return
        val forbiddenWalletKeys = setOf(
            "cashUsd",
            "cashEur",
            "cashGbp",
            "cashJpy",
            "cashCad",
            "startingBalanceUsd",
            "aiBotStartingBalanceUsd",
            "customPaperCashUsd",
            "cryptoBotCashUsd",
            "expertBotCashUsd",
            "expertCryptoBotCashUsd",
            "jointBotCashUsd",
            "lockedGainsVaultUsd",
            "cryptoProceedsPoolUsd"
        )
        val curAcc = currentAccount()
        val isGuardrailsLocked = RiskGuardrailLockPreferences.isLockedForAccount(
            appContext,
            curAcc,
            firestoreRepo.boundUid
        )
        val afterWalletFilter = updates.filterKeys { it !in forbiddenWalletKeys }
        val safeUpdates = WalletRiskGuardrailEngine.filterAutomatedUpdates(
            updates = afterWalletFilter,
            isManuallyLocked = isGuardrailsLocked
        )
        if (safeUpdates.isEmpty()) return
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(safeUpdates)
        }
    }

    fun syncKrakenLiveBalances(showPopup: Boolean = true) = syncKrakenLiveBalancesImpl(showPopup)

    fun toggleAlpacaPaperRouting() {
        val next = !_alpacaPaperRoutingEnabled.value
        AlpacaBrokerClient.setPaperAutoRoutingEnabled(appContext, next)
        _alpacaPaperRoutingEnabled.value = next
        _statusBanner.value = if (next) {
            "Alpaca Paper Order Routing ON — US Stock/ETF paper orders mirror to Alpaca Paper API when configured."
        } else {
            "Alpaca Paper Order Routing OFF — US Stock/ETF paper trades fill in local engine."
        }
    }

    fun toggleAlpacaLiveEndpoint() = toggleAlpacaLiveEndpointImpl()

    fun syncAlpacaBalances(showPopup: Boolean = true) = syncAlpacaBalancesImpl(showPopup)

    suspend fun reconcileAlpacaPortfolioAndOrders(showPopup: Boolean = false) =
        reconcileAlpacaPortfolioAndOrdersImpl(showPopup)

    fun unlockSession() {
        _sessionUnlocked.value = true
        _statusBanner.value = "Biometric / PIN session unlocked."
    }

    fun lockSession() {
        _sessionUnlocked.value = false
        _statusBanner.value = "Trading desk locked."
    }

    fun openStockDetailWindow(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        _detailWindowSymbol.value = sym
        _selectedDlSymbol.value = sym
        viewModelScope.launch {
            if (_quotesMap.value[sym] == null) {
                try {
                    val quote = marketRepo.fetchQuoteAndCharts(sym)
                    _quotesMap.value = _quotesMap.value + (sym to quote)
                    val pos = positionsState.value.firstOrNull { it.symbol == sym }
                    val acc = accountState.value
                    val equity = totalEquityInUsd(acc, positionsState.value, _quotesMap.value)
                    val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                        quote = quote,
                        position = pos,
                        account = acc,
                        totalEquityUsd = equity,
                        availableCashUsd = acc.cashUsd,
                        growthHorizon = _deskGrowthHorizon.value
                    )
                    _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to dl)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun closeStockDetailWindow() {
        _detailWindowSymbol.value = null
    }

    fun cycleSortMode() {
        val modes = PortfolioSortMode.entries
        val nextIdx = (modes.indexOf(_sortMode.value) + 1) % modes.size
        _sortMode.value = modes[nextIdx]
        _statusBanner.value = "Sorted portfolio cards by ${_sortMode.value.label}."
    }

    fun totalCashInUsd(account: UserAccount, rates: Map<String, Double> = _fxRates.value): Double {
        return BotAccountLedger.totalTradableUsdIncludingBots(account, fxRates = rates)
    }

    fun tradableWalletCashInUsd(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value
    ): Double {
        return capitalModeSplits(account, positions, quotes).primaryDisplayedWalletCashUsd
    }

    fun capitalModeSplits(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value
    ): CapitalModeSplits {
        return BotAccountLedger.computeCapitalModeSplits(
            account = account,
            positions = positions,
            quotesMap = quotes,
            krakenLiveMode = _krakenLiveMode.value,
            liveKrakenSnapshot = if (_krakenLiveMode.value) KrakenExchangeClient.wsLiveBalanceFlow.value else null,
            alpacaLiveEndpointEnabled = _alpacaLiveEndpointEnabled.value,
            alpacaSnapshot = AlpacaBrokerClient.accountSnapshotFlow.value,
            paperKrakenShareRatio = _crossBrokerAllocationState.value.paperKrakenShareRatio,
            fxRates = _fxRates.value
        )
    }

    fun totalHoldingsInUsd(
        positions: List<PortfolioPosition> = positionsState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value
    ): Double {
        return positions.sumOf { pos ->
            val px = quotes[pos.symbol]?.priceUsd ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(pos.symbol)
            pos.quantity * px
        }
    }

    fun totalEquityInUsd(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value
    ): Double {
        val isKrakenLive = _krakenLiveMode.value || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney
        val stakedEarnUsd = if (isKrakenLive) {
            max(0.0, KrakenExchangeClient.krakenAccountReportFlow.value?.stakedEarnTotalUsd ?: account.krakenStakedEarnUsd)
        } else 0.0
        return totalCashInUsd(account, _fxRates.value) + totalHoldingsInUsd(positions, quotes) + stakedEarnUsd
    }

    fun refreshFxAndNews() {
        viewModelScope.launch {
            val rates = marketRepo.fetchFxRates()
            _fxRates.value = rates
            val tracked = positionsState.value.map { it.symbol }.ifEmpty { listOf("AAPL", "NVDA", "SPY", "BTC", "ETH") }
            val freshNews = marketRepo.fetchMarketNews(tracked)
            _newsFeed.value = freshNews
            try {
                marketRepo.refreshPrometheusMultiResourceIntelligence(_quotesMap.value, freshNews)
            } catch (_: Exception) {
            }
        }
    }

    internal fun isProviderQuoteOrBanner(
        symbol: String,
        quote: MarketQuoteSummary?,
        actionLabel: String
    ): Boolean {
        if (!firestoreRepo.isSessionCurrent()) {
            _statusBanner.value = "Session changed or signed out. $actionLabel blocked."
            return false
        }
        if (!SyncDiagnostics.isProviderQuote(quote)) {
            _statusBanner.value = "NO LIVE PROVIDER QUOTE for $symbol (${SyncDiagnostics.displaySourceLabel(quote)}). $actionLabel blocked."
            return false
        }
        return true
    }

    fun refreshAllMarketQuotes(logEquity: Boolean = false) = refreshAllMarketQuotesImpl(logEquity)

    internal suspend fun checkDailyBaselineAndLossGuardrail(account: UserAccount, currentEquityUsd: Double) =
        checkDailyBaselineAndLossGuardrailImpl(account, currentEquityUsd)

    internal suspend fun evaluateTrailingDrawdownBreaker(account: UserAccount, currentEquityUsd: Double) =
        evaluateTrailingDrawdownBreakerImpl(account, currentEquityUsd)

    internal suspend fun evaluateTrailingStopsAndExits(quotes: Map<String, MarketQuoteSummary>) =
        evaluateTrailingStopsAndExitsImpl(quotes)

    internal suspend fun evaluatePriceAndRsiAlerts(quotes: Map<String, MarketQuoteSummary>) =
        evaluatePriceAndRsiAlertsImpl(quotes)

    fun addSymbolToPortfolio(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            _statusBanner.value = "Enter a valid stock or ETF ticker (e.g. AAPL, NVDA, QQQ)."
            return
        }
        viewModelScope.launch {
            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
            val quote = marketRepo.fetchQuoteAndCharts(sym)
            _quotesMap.value = _quotesMap.value + (sym to quote)
            _statusBanner.value = "Added $sym (${FormatUtils.formatPriceUsd(quote.priceUsd)}) to portfolio."
        }
    }

    fun removeSymbolFromPortfolio(symbol: String) {
        val sym = MarketCatalog.cleanSymbol(symbol)
        viewModelScope.launch {
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            if (pos != null && pos.quantity > 0.0) {
                val quote = _quotesMap.value[sym]
                if (!isProviderQuoteOrBanner(sym, quote, "Liquidation on Remove")) return@launch
                val ok = executeSellOrderInternal(
                    symbol = sym,
                    priceUsd = quote!!.priceUsd,
                    sellAll = true,
                    orderType = "MARKET",
                    confidence = 0.0,
                    reason = "Liquidated position on symbol removal"
                )
                if (!ok) return@launch
            }
            firestoreRepo.deletePosition(sym)
            _statusBanner.value = "Removed $sym from portfolio."
        }
    }

    fun executeBuyOrder(
        rawSymbol: String,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        trailingStopPctOverride: Double? = null,
        reason: String = "Manual paper market buy"
    ) = executeBuyOrderImpl(rawSymbol, customUsdAmount, customUnits, trailingStopPctOverride, reason)

    internal suspend fun executeBuyOrderInternal(
        symbol: String,
        priceUsd: Double,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        trailingStopPctOverride: Double? = null,
        confidence: Double = 0.0,
        reason: String = "Market buy",
        orderTypeOverride: String? = null,
        fundingSource: BotFundingSource = BotAccountLedger.resolveSourceBot(reason),
        stockGainPotentialPct: Double? = null
    ): Boolean = executeBuyOrderInternalImpl(
        symbol = symbol,
        priceUsd = priceUsd,
        customUsdAmount = customUsdAmount,
        customUnits = customUnits,
        trailingStopPctOverride = trailingStopPctOverride,
        confidence = confidence,
        reason = reason,
        orderTypeOverride = orderTypeOverride,
        fundingSource = fundingSource,
        stockGainPotentialPct = stockGainPotentialPct
    )

    fun executeSellOrder(
        rawSymbol: String,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        sellAll: Boolean = false,
        reason: String = "Manual paper market sell"
    ) = executeSellOrderImpl(rawSymbol, customUsdAmount, customUnits, sellAll, reason)

    fun executeSellPercentage(
        rawSymbol: String,
        percentOfPosition: Double,
        reason: String = "Partial scale-out sell"
    ) = executeSellPercentageImpl(rawSymbol, percentOfPosition, reason)

    fun setPositionTargetGain(symbol: String, targetGainPct: Double) {
        val sym = MarketCatalog.cleanSymbol(symbol)
        val cleanPct = targetGainPct.coerceIn(0.0, 5000.0)
        viewModelScope.launch {
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            val triggerPrice = if (pos != null && pos.entryPriceUsd > 0.0 && cleanPct > 0.0) {
                pos.entryPriceUsd * (1.0 + cleanPct / 100.0)
            } else {
                0.0
            }
            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "targetGainPct" to cleanPct,
                    "targetGainTriggerUsd" to triggerPrice
                )
            )
            if (cleanPct > 0.0) {
                val triggerTag = if (triggerPrice > 0.0) " (Trigger ${FormatUtils.formatPriceUsd(triggerPrice)})" else ""
                _statusBanner.value = "$sym Target Gain Sell armed at +${"%.1f".format(cleanPct)}%$triggerTag."
                showNoticePopup(
                    title = "TARGET GAIN SELL ARMED",
                    categoryTag = "TARGET ORDERS",
                    body = "Position $sym will automatically sell when price reaches +${"%.1f".format(cleanPct)}% gain${if (triggerPrice > 0.0) " at ${FormatUtils.formatPriceUsd(triggerPrice)}" else ""}. 30% of profits will be diverted into your Vault.",
                    accentType = "SUCCESS",
                    symbol = sym
                )
            } else {
                _statusBanner.value = "$sym Target Gain Sell cleared."
            }
        }
    }

    internal suspend fun executeSellOrderInternal(
        symbol: String,
        priceUsd: Double,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        sellAll: Boolean = false,
        orderType: String = "MARKET",
        confidence: Double = 0.0,
        reason: String = "Market sell"
    ): Boolean = executeSellOrderInternalImpl(
        symbol = symbol,
        priceUsd = priceUsd,
        customUsdAmount = customUsdAmount,
        customUnits = customUnits,
        sellAll = sellAll,
        orderType = orderType,
        confidence = confidence,
        reason = reason
    )

    fun armTrailingStopOnPosition(
        rawSymbol: String,
        trailPctOverride: Double? = null
    ) = armTrailingStopOnPositionImpl(rawSymbol, trailPctOverride)

    fun setPositionStopLoss(symbol: String, customSlPct: Double) {
        val sym = MarketCatalog.cleanSymbol(symbol)
        val cleanPct = if (customSlPct <= 0.0) 0.0 else customSlPct.coerceIn(0.1, 95.0)
        viewModelScope.launch {
            firestoreRepo.updatePositionFields(sym, mapOf("customStopLossPct" to cleanPct))
            _statusBanner.value = if (cleanPct == 0.0) {
                "$sym stop-loss reset to global default (-${"%.2f".format(accountState.value.stopLossPct)}%)."
            } else {
                "$sym custom stop-loss set to -${"%.2f".format(cleanPct)}%."
            }
        }
    }

    fun setPositionTrailingStop(symbol: String, customTsPct: Double) {
        val sym = MarketCatalog.cleanSymbol(symbol)
        if (customTsPct <= 0.0) {
            viewModelScope.launch {
                firestoreRepo.updatePositionFields(
                    sym,
                    mapOf(
                        "customTrailingStopPct" to 0.0,
                        "trailingArmed" to false,
                        "trailingHwmUsd" to 0.0,
                        "trailingTriggerUsd" to 0.0
                    )
                )
                _statusBanner.value = "$sym trailing stop cleared."
            }
        } else {
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            if (pos != null && pos.quantity > 0.0) {
                armTrailingStopOnPosition(sym, customTsPct.coerceIn(0.1, 95.0))
            } else {
                viewModelScope.launch {
                    val clean = customTsPct.coerceIn(0.1, 95.0)
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "customTrailingStopPct" to clean,
                            "trailingPct" to clean
                        )
                    )
                    _statusBanner.value = "$sym default trailing stop set to -${"%.2f".format(clean)}%."
                }
            }
        }
    }

    fun applyExitRules(
        trailingEnabled: Boolean,
        trailingStopPct: Double,
        stopLossPct: Double,
        autoSellEnabled: Boolean,
        autoSellTargetPct: Double
    ) {
        viewModelScope.launch {
            val cleanTs = trailingStopPct.coerceIn(0.1, 95.0)
            val cleanSl = stopLossPct.coerceIn(0.1, 95.0)
            val cleanTp = autoSellTargetPct.coerceIn(0.0, 500.0)
            firestoreRepo.updateAccountFields(
                mapOf(
                    "trailingStopEnabled" to trailingEnabled,
                    "trailingStopPct" to cleanTs,
                    "stopLossPct" to cleanSl,
                    "autoSellEnabled" to autoSellEnabled,
                    "autoSellTargetPct" to cleanTp
                )
            )
            val exitMsg = "Exit rules saved: Trail -${"%.2f".format(cleanTs)}%, Stop -${"%.2f".format(cleanSl)}%, TP +${"%.2f".format(cleanTp)}%."
            _statusBanner.value = exitMsg
            showNoticePopup("Exit Rules Updated", "RISK RULES", exitMsg, accentType = "SUCCESS")
        }
    }

    fun updateRiskAndSystemSettings(
        minConfidence: Double,
        minRrRatio: Double,
        riskPerTradePct: Double,
        feePercent: Double,
        maxBuyTrade: Double,
        maxSellTrade: Double,
        dailyLossLimit: Double,
        pushAlertsEnabled: Boolean,
        biometricLockEnabled: Boolean,
        maxSlippageBps: Double = currentAccount().maxSlippageBps,
        slippageLimitFallbackEnabled: Boolean = currentAccount().slippageLimitFallbackEnabled
    ) {
        val now = System.currentTimeMillis()
        val cleanMinConf = minConfidence.coerceIn(0.1, 0.99)
        val cleanMinRr = minRrRatio.coerceIn(0.5, 20.0)
        val cleanRiskPct = riskPerTradePct.coerceIn(0.25, 25.0)
        val cleanFeePct = feePercent.coerceIn(0.0, 10.0)
        val cleanMaxBuy = maxBuyTrade.coerceIn(1.0, 1_000_000.0)
        val cleanMaxSell = maxSellTrade.coerceIn(1.0, 1_000_000.0)
        val cleanDailyLoss = dailyLossLimit.coerceIn(10.0, 1_000_000.0)
        val cleanBps = maxSlippageBps.coerceIn(1.0, 500.0)

        lastLocalMutationEpochMs = now
        RiskGuardrailLockPreferences.setManuallyLocked(appContext, firestoreRepo.boundUid, true, now)
        val prevAcc = currentAccount()
        val updatedSnapshot = prevAcc.copy(
            minConfidence = cleanMinConf,
            minRrRatio = cleanMinRr,
            riskPerTradePct = cleanRiskPct,
            feePercent = cleanFeePct,
            maxBuyTrade = cleanMaxBuy,
            maxSellTrade = cleanMaxSell,
            dailyLossLimit = cleanDailyLoss,
            pushAlertsEnabled = pushAlertsEnabled,
            biometricLockEnabled = biometricLockEnabled,
            maxSlippageBps = cleanBps,
            slippageLimitFallbackEnabled = slippageLimitFallbackEnabled,
            guardrailsManuallyLocked = true,
            guardrailsUserEditedEpochMs = now
        )
        latestAccountSnapshot = updatedSnapshot
        _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L

        viewModelScope.launch {
            firestoreRepo.updateAccountFields(
                mapOf(
                    "minConfidence" to cleanMinConf,
                    "minRrRatio" to cleanMinRr,
                    "riskPerTradePct" to cleanRiskPct,
                    "feePercent" to cleanFeePct,
                    "maxBuyTrade" to cleanMaxBuy,
                    "maxSellTrade" to cleanMaxSell,
                    "dailyLossLimit" to cleanDailyLoss,
                    "pushAlertsEnabled" to pushAlertsEnabled,
                    "biometricLockEnabled" to biometricLockEnabled,
                    "maxSlippageBps" to cleanBps,
                    "slippageLimitFallbackEnabled" to slippageLimitFallbackEnabled,
                    "guardrailsManuallyLocked" to true,
                    "guardrailsUserEditedEpochMs" to now
                )
            )
            val advisories = WalletRiskGuardrailEngine.buildComplianceAdvisories(
                maxBuyUsd = cleanMaxBuy,
                maxSellUsd = cleanMaxSell,
                walletCashUsd = totalCashInUsd(updatedSnapshot, _fxRates.value),
                equityUsd = totalEquityInUsd(updatedSnapshot, currentPositionsList(), _quotesMap.value),
                alpacaDaytradeCount = _alpacaAccountSnapshotFallback()?.daytradeCount ?: 0,
                alpacaPatternDayTrader = _alpacaAccountSnapshotFallback()?.patternDayTrader ?: false
            )
            val advisoryNote = if (advisories.isNotEmpty()) "\n\nNote: ${advisories.first()}" else ""
            val msg = "Risk guardrails saved & LOCKED against auto-bot overrides.\n\nMax Buy: \$${"%.0f".format(cleanMaxBuy)} • Max Sell: \$${"%.0f".format(cleanMaxSell)} • Daily Loss Cap: \$${"%.0f".format(cleanDailyLoss)} • Max Spread: ${"%.0f".format(cleanBps)} bps$advisoryNote"
            _statusBanner.value = "Risk guardrails locked (Max Buy \$${"%.0f".format(cleanMaxBuy)}, Spread ${"%.0f".format(cleanBps)} bps)."
            showNoticePopup("Risk Guardrails Locked", "SYSTEM SETTINGS", msg, accentType = "SUCCESS")
        }
    }

    private fun _alpacaAccountSnapshotFallback(): AlpacaAccountSnapshot? =
        alpacaAccountSnapshot.value

    fun unlockAndAutoFitRiskGuardrails(
        walletBalanceUsd: Double,
        equityUsd: Double,
        showPopup: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        lastLocalMutationEpochMs = now
        RiskGuardrailLockPreferences.setManuallyLocked(appContext, firestoreRepo.boundUid, false, 0L)
        val snap = alpacaAccountSnapshot.value
        val rec = WalletRiskGuardrailEngine.computeRecommendation(
            walletBalanceUsd = walletBalanceUsd,
            equityUsd = equityUsd,
            alpacaDaytradeCount = snap?.daytradeCount ?: 0,
            alpacaPatternDayTrader = snap?.patternDayTrader ?: false
        )
        val prevAcc = currentAccount()
        latestAccountSnapshot = prevAcc.copy(
            maxBuyTrade = rec.maxBuyTradeUsd,
            maxSellTrade = rec.maxSellTradeUsd,
            dailyLossLimit = rec.dailyLossLimitUsd,
            riskPerTradePct = rec.riskPerTradePct,
            guardrailsManuallyLocked = false,
            guardrailsUserEditedEpochMs = 0L
        )
        _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L

        viewModelScope.launch {
            firestoreRepo.updateAccountFields(
                mapOf(
                    "maxBuyTrade" to rec.maxBuyTradeUsd,
                    "maxSellTrade" to rec.maxSellTradeUsd,
                    "dailyLossLimit" to rec.dailyLossLimitUsd,
                    "riskPerTradePct" to rec.riskPerTradePct,
                    "guardrailsManuallyLocked" to false,
                    "guardrailsUserEditedEpochMs" to 0L
                )
            )
            val msg = "Auto-Fit enabled for ${rec.tierLabel} wallet (\$${"%,.0f".format(rec.walletBasisUsd)}).\n\nMax Buy: \$${"%.0f".format(rec.maxBuyTradeUsd)} • Max Sell: \$${"%.0f".format(rec.maxSellTradeUsd)} • Daily Loss Cap: \$${"%.0f".format(rec.dailyLossLimitUsd)} • Risk/Trade: ${"%.1f".format(rec.riskPerTradePct)}%\n${rec.alignmentSummary}"
            _statusBanner.value = "Guardrails auto-fitted to wallet (\$${"%,.0f".format(rec.walletBasisUsd)}): Max Buy \$${"%.0f".format(rec.maxBuyTradeUsd)}."
            if (showPopup) {
                showNoticePopup("Guardrails Auto-Fitted to Wallet", "RISK GUARD", msg, accentType = "INFO")
            }
        }
    }

    fun syncWalletAutoScaleGuardrailsIfUnlocked(walletBalanceUsd: Double, equityUsd: Double) {
        if (!hasLoadedCloudAccount || _isUpdatingLiveMode.value || _isResettingPortfolio.value) return
        if (!firestoreRepo.isSessionCurrent()) return
        val acc = currentAccount()
        val locked = RiskGuardrailLockPreferences.isLockedForAccount(appContext, acc, firestoreRepo.boundUid)
        if (locked) return
        val snap = alpacaAccountSnapshot.value
        val rec = WalletRiskGuardrailEngine.computeRecommendation(
            walletBalanceUsd = walletBalanceUsd,
            equityUsd = equityUsd,
            alpacaDaytradeCount = snap?.daytradeCount ?: 0,
            alpacaPatternDayTrader = snap?.patternDayTrader ?: false
        )
        if (!WalletRiskGuardrailEngine.shouldAutoScaleAccount(acc, rec, isManuallyLocked = false)) return

        lastLocalMutationEpochMs = System.currentTimeMillis()
        latestAccountSnapshot = acc.copy(
            maxBuyTrade = rec.maxBuyTradeUsd,
            maxSellTrade = rec.maxSellTradeUsd,
            dailyLossLimit = rec.dailyLossLimitUsd,
            riskPerTradePct = rec.riskPerTradePct
        )
        _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(
                mapOf(
                    "maxBuyTrade" to rec.maxBuyTradeUsd,
                    "maxSellTrade" to rec.maxSellTradeUsd,
                    "dailyLossLimit" to rec.dailyLossLimitUsd,
                    "riskPerTradePct" to rec.riskPerTradePct
                )
            )
        }
    }

    fun captureDailyEquitySnapshot(force: Boolean = true) {
        viewModelScope.launch {
            val account = currentAccount()
            val fx = _fxRates.value
            val quotes = _quotesMap.value
            val cashUsd = totalCashInUsd(account, fx)
            val holdingsUsd = totalHoldingsInUsd(positionsState.value, quotes)
            captureDailyEquitySnapshotInternal(
                account = account,
                cashUsd = cashUsd,
                holdingsUsd = holdingsUsd,
                quotes = quotes,
                force = force
            )
        }
    }

    internal suspend fun captureDailyEquitySnapshotInternal(
        account: UserAccount,
        cashUsd: Double,
        holdingsUsd: Double,
        quotes: Map<String, MarketQuoteSummary>,
        force: Boolean
    ) = captureDailyEquitySnapshotInternalImpl(account, cashUsd, holdingsUsd, quotes, force)

    fun resetPortfolioAndWalletForFreshStart(
        startingCashUsd: Double,
        pauseAutoTrade: Boolean = false
    ) = resetPortfolioAndWalletForFreshStartImpl(startingCashUsd, pauseAutoTrade)

    fun resetPaperAccountTo1000() {
        resetPortfolioAndWalletForFreshStart(startingCashUsd = 1000.0, pauseAutoTrade = false)
    }

    fun resetPaperAccountToZero() {
        resetPortfolioAndWalletForFreshStart(startingCashUsd = 0.0, pauseAutoTrade = true)
    }

    fun setDisplayCurrency(currency: SupportedCurrency) {
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(mapOf("displayCurrency" to currency.code))
            _statusBanner.value = "Display currency switched to ${currency.code} (${currency.symbol})."
        }
    }

    fun convertCurrency(
        fromCurrency: SupportedCurrency,
        toCurrency: SupportedCurrency,
        amountInFromCurrency: Double
    ) = convertCurrencyImpl(fromCurrency, toCurrency, amountInFromCurrency)

    fun transferWalletToVault(
        amountUsd: Double,
        sourceCurrency: SupportedCurrency
    ) = transferWalletToVaultImpl(amountUsd, sourceCurrency)

    fun transferFromVaultToWallet(
        amountUsd: Double,
        targetCurrency: SupportedCurrency,
        ownerConfirmed: Boolean,
        enteredPin: String = ""
    ) = transferFromVaultToWalletImpl(amountUsd, targetCurrency, ownerConfirmed, enteredPin)

    fun exchangeCashToCrypto(
        fromCurrency: SupportedCurrency,
        rawCryptoSymbol: String,
        amountInFromCurrency: Double
    ) = exchangeCashToCryptoImpl(fromCurrency, rawCryptoSymbol, amountInFromCurrency)

    fun createPriceAlert(symbol: String, conditionType: String, threshold: Double, note: String) {
        val sym = MarketCatalog.cleanSymbol(symbol)
        if (sym.isBlank() || threshold <= 0.0) {
            _statusBanner.value = "Enter a valid ticker and positive threshold for the alert."
            return
        }
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            firestoreRepo.addPriceAlert(sym, conditionType, threshold, note)
            _statusBanner.value = "Alert armed: $sym ${conditionType.replace('_', ' ')} $threshold."
            val quotes = _quotesMap.value
            val existing = quotes[sym]
            if (SyncDiagnostics.isProviderQuote(existing)) {
                evaluatePriceAndRsiAlerts(quotes)
            } else {
                val quote = marketRepo.fetchQuoteAndCharts(sym)
                val updated = quotes + (sym to quote)
                _quotesMap.value = updated
                if (SyncDiagnostics.isProviderQuote(quote)) {
                    evaluatePriceAndRsiAlerts(updated)
                }
            }
        }
    }

    fun toggleAlertActive(alert: PriceAlert) {
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            firestoreRepo.updatePriceAlert(alert.id, mapOf("active" to !alert.active))
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            firestoreRepo.deletePriceAlert(alertId)
            _statusBanner.value = "Alert removed."
        }
    }

    fun placeTargetLimitOrder(
        rawSymbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        orderUsdAmount: Double? = null,
        orderUnits: Double? = null,
        sellAll: Boolean = false,
        trailingStopPct: Double = 0.0,
        note: String = ""
    ) = placeTargetLimitOrderImpl(
        rawSymbol = rawSymbol,
        side = side,
        triggerCondition = triggerCondition,
        targetPriceUsd = targetPriceUsd,
        orderUsdAmount = orderUsdAmount,
        orderUnits = orderUnits,
        sellAll = sellAll,
        trailingStopPct = trailingStopPct,
        note = note
    )

    fun toggleLimitOrderStatus(order: LimitOrder) {
        if (order.status == "FILLED") return
        val nextStatus = if (order.status == "ACTIVE") "CANCELLED" else "ACTIVE"
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            firestoreRepo.updateLimitOrder(order.id, mapOf("status" to nextStatus))
            _statusBanner.value = "${order.symbol} target ${order.side} order set to $nextStatus."
        }
    }

    fun deleteLimitOrder(orderId: String) {
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            firestoreRepo.deleteLimitOrder(orderId)
            _statusBanner.value = "Target-price order deleted."
        }
    }

    internal suspend fun evaluateLimitOrders(quotes: Map<String, MarketQuoteSummary>) =
        evaluateLimitOrdersImpl(quotes)

    internal suspend fun evaluateSpecificLimitOrders(
        orders: List<LimitOrder>,
        quotes: Map<String, MarketQuoteSummary>
    ) = evaluateSpecificLimitOrdersImpl(orders, quotes)

    fun toggleAlwaysOnService() {
        val next = !alwaysOnServiceEnabled.value
        AutoTradeCoordinator.setAlwaysOnEnabled(appContext, next)
        val msg = if (next) {
            "24/7 ALWAYS-ON BOTS ENABLED: Foreground service running continuously in the background."
        } else {
            "24/7 ALWAYS-ON SERVICE PAUSED: Bots will only run while app is open."
        }
        _statusBanner.value = msg
        showNoticePopup(
            title = if (next) "24/7 Auto-Trade Service Active" else "24/7 Auto-Trade Service Paused",
            categoryTag = "24/7 BACKGROUND ENGINE",
            body = msg,
            accentType = if (next) "SUCCESS" else "WARNING"
        )
    }

    fun setExecutionMode(mode: String) {
        val cleanMode = if (mode.equals("CLOUD", ignoreCase = true)) "CLOUD" else "PHONE"
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(mapOf("executionMode" to cleanMode))
            latestAccountSnapshot = latestAccountSnapshot?.copy(executionMode = cleanMode)
            if (cleanMode == "CLOUD") {
                AutoTradeCoordinator.setAlwaysOnEnabled(appContext, false)
            } else {
                AutoTradeCoordinator.setAlwaysOnEnabled(appContext, true)
            }
            val stamp = TimeFmt.dateTime()
            firestoreRepo.logAuditEvent(
                eventType = "MODE_SWITCH",
                actor = "PHONE_DESK",
                symbol = "SYSTEM",
                summary = "Execution ownership switched to $cleanMode mode",
                detail = if (cleanMode == "CLOUD") {
                    "Phone background trading service paused so cloud server owns automated orders exclusively without nonce conflicts."
                } else {
                    "On-device trading engine owns automated orders while cloud worker stands by."
                },
                timeLabel = stamp
            )
            _statusBanner.value = if (cleanMode == "CLOUD") {
                "CLOUD SERVER MODE ACTIVE: Phone background bot paused to prevent duplicate orders."
            } else {
                "PHONE 24/7 MODE ACTIVE: On-device trading engine owns automated execution."
            }
        }
    }

    fun runWorkerConfigCheck(rawWorkerUrl: String, optionalBearerToken: String = "") =
        runWorkerConfigCheckImpl(rawWorkerUrl, optionalBearerToken)

    fun runAllNetworkEndpointsTest(
        rawWorkerUrl: String = _savedWorkerUrl.value,
        optionalBearerToken: String = ""
    ) = runAllNetworkEndpointsTestImpl(rawWorkerUrl, optionalBearerToken)

    fun toggleAutoTrade() {
        viewModelScope.launch {
            val acc = accountState.value
            if (acc.killSwitchActive) {
                _statusBanner.value = "KILL SWITCH ACTIVE: Tap UNLOCK first to enable auto-trading."
                return@launch
            }
            val newAuto = !acc.autoTradeEnabled
            firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to newAuto))
            if (newAuto) {
                AutoTradeCoordinator.startIfEnabled(appContext)
            }
            _statusBanner.value = if (newAuto) {
                "PAPER AUTO-TRADING ACTIVE (Gemini R:R Engine)"
            } else {
                "PAPER AUTO-TRADING PAUSED"
            }
            if (newAuto && !_isAiBusy.value) {
                runPortfolioAiCycle(executeTrades = true)
            }
        }
    }

    private var preKillAutoTradeEnabled: Boolean = true

    fun toggleKillSwitch() {
        val acc = accountState.value
        if (acc.killSwitchActive) {
            resumeTradingDesk(restoreAutoTrade = true)
        } else {
            activateKillSwitch()
        }
    }

    fun activateKillSwitch() {
        viewModelScope.launch {
            val acc = accountState.value
            preKillAutoTradeEnabled = acc.autoTradeEnabled
            val updates = mutableMapOf<String, Any>(
                "killSwitchActive" to true,
                "autoTradeEnabled" to false
            )
            firestoreRepo.updateAccountFields(updates)
            firestoreRepo.logAuditEvent(
                eventType = "KILL_SWITCH",
                actor = "PHONE_DESK",
                symbol = "SYSTEM",
                summary = "Kill Switch ACTIVATED across phone and cloud server",
                detail = "All autonomous buys/sells halted via Firestore killSwitchActive=true.",
                timeLabel = TimeFmt.dateTime()
            )
            val msg = "KILL SWITCH ACTIVE: Trading desk paused. Hit by accident? Tap 'TURN BACK ON' anytime to instantly resume."
            _statusBanner.value = msg
            val popup = SystemNoticePopup(
                title = "Trading Kill Switch Activated",
                categoryTag = "SECURITY GUARD",
                body = "Trading has been halted.\n\nDid you hit this by accident? Tap 'TURN BACK ON NOW' below to immediately unlock your trading desk and resume all automated trading without losing your settings.",
                accentType = "WARNING"
            )
            showNoticePopup(
                title = popup.title,
                categoryTag = popup.categoryTag,
                body = popup.body,
                accentType = popup.accentType,
                bypassFilter = true
            )
            showActionToast(
                title = "Kill Switch Activated",
                message = "Hit by accident? Tap to turn trading back on immediately",
                accentType = "WARNING",
                linkedPopup = popup
            )
            if (acc.pushAlertsEnabled) {
                AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Security", msg)
            }
        }
    }

    fun resumeTradingDesk(restoreAutoTrade: Boolean = true) {
        viewModelScope.launch {
            val curEq = totalEquityInUsd(currentAccount(), currentPositionsList(), _quotesMap.value)
            val ddCur = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
            if (ddCur.tripped) {
                _drawdownBreakerState.value = DrawdownCircuitBreakerPreferences.resetAndRearm(
                    appContext,
                    firestoreRepo.boundUid,
                    curEq
                )
            }
            val shouldRestoreAuto = restoreAutoTrade || preKillAutoTradeEnabled || _fullAiControlEnabled.value
            val updates = mutableMapOf<String, Any>(
                "killSwitchActive" to false,
                "autoTradeEnabled" to shouldRestoreAuto
            )
            firestoreRepo.updateAccountFields(updates)
            firestoreRepo.logAuditEvent(
                eventType = "KILL_SWITCH",
                actor = "PHONE_DESK",
                symbol = "SYSTEM",
                summary = "Kill Switch CLEARED (trading desk resumed)",
                detail = "Automated trading permissions restored.",
                timeLabel = TimeFmt.dateTime()
            )
            if (shouldRestoreAuto) {
                AutoTradeCoordinator.startIfEnabled(appContext)
                if (_fullAiControlEnabled.value) {
                    runPreAssessmentFullControlSweepNow()
                }
            }
            val msg = "TRADING DESK RESTORED: Kill switch turned off and trading resumed."
            _statusBanner.value = msg
            val activeNotice = _activeNoticePopup.value
            if (activeNotice != null && (activeNotice.categoryTag.contains("SECURITY", ignoreCase = true) ||
                    activeNotice.title.contains("Kill Switch", ignoreCase = true))
            ) {
                dismissNoticePopup()
            }
            showActionToast(
                title = "Trading Desk Resumed",
                message = "Kill switch turned off. All bots and trading active.",
                accentType = "SUCCESS"
            )
            showNoticePopup(
                title = "Trading Desk Unlocked",
                categoryTag = "SECURITY GUARD",
                body = "Kill switch successfully turned off. Your trading desk, automated bots, and safety stops are fully active again.",
                accentType = "SUCCESS",
                bypassFilter = true
            )
        }
    }

    fun selectDlSymbol(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        _selectedDlSymbol.value = sym
        if (_dlTelemetryMap.value[sym] == null) {
            runDeepLearningAgentForSymbol(sym, fuseWithGemini = false)
        }
    }

    fun runDeepLearningAgentForSymbol(rawSymbol: String, fuseWithGemini: Boolean = true) =
        runDeepLearningAgentForSymbolImpl(rawSymbol, fuseWithGemini)

    fun executeDeepLearningAgentSignal(rawSymbol: String) =
        executeDeepLearningAgentSignalImpl(rawSymbol)

    fun selectInvestorPortfolio(investorId: String) = selectInvestorPortfolioImpl(investorId)

    fun toggleProfitBotEnabled() {
        val account = accountState.value
        val next = !_profitBotEnabled.value
        if (next && account.killSwitchActive) {
            _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk before starting Profit-First Bot."
            return
        }
        _profitBotEnabled.value = next
        ProfitFirstBotPreferences.setBotEnabled(appContext, next, firestoreRepo.boundUid)
        if (next) {
            AutoTradeCoordinator.startIfEnabled(appContext)
            val profile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
            _statusBanner.value =
                "PROFIT-FIRST DL BOT ACTIVE on ${profile.investorName}: Maximizing profit autonomously."
            runProfitFirstBotCycle(profile.id, executeTrades = true)
        } else {
            _statusBanner.value = "PROFIT-FIRST DL BOT PAUSED."
        }
    }

    fun toggleProfitBotUnconstrained() {
        val next = !_profitBotUnconstrained.value
        _profitBotUnconstrained.value = next
        ProfitFirstBotPreferences.setUnconstrainedMode(appContext, next, firestoreRepo.boundUid)
        val profile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
        val account = accountState.value
        val equity = totalEquityInUsd(account, positionsState.value, _quotesMap.value)
        _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = profile,
            allowCrossMarketAlpha = next,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = account,
            totalEquityUsd = equity,
            availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
            aggression = _profitBotAggression.value,
            botMode = _profitBotMode.value,
            growthHorizon = _expertGrowthHorizon.value
        )
        _statusBanner.value = if (next) {
            "Profit Bot Unrestricted: Can trade ANY high-profit market asset beyond base basket."
        } else {
            "Profit Bot Scoped: Rebalancing strictly within ${profile.investorName} holdings."
        }
    }

    fun setProfitBotAggression(level: BotAggressionLevel) {
        _profitBotAggression.value = level
        ProfitFirstBotPreferences.setAggression(appContext, level, firestoreRepo.boundUid)
        val profile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
        val account = accountState.value
        val equity = totalEquityInUsd(account, positionsState.value, _quotesMap.value)
        _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = profile,
            allowCrossMarketAlpha = _profitBotUnconstrained.value,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = account,
            totalEquityUsd = equity,
            availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
            aggression = level,
            botMode = _profitBotMode.value,
            growthHorizon = _expertGrowthHorizon.value
        )
        _statusBanner.value = "Expert Bot aggression set to ${level.label} (${level.subtitle})."
    }

    fun setProfitBotMode(mode: ExpertBotMode) {
        _profitBotMode.value = mode
        ProfitFirstBotPreferences.setBotMode(appContext, mode, firestoreRepo.boundUid)
        val profile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
        val account = accountState.value
        val equity = totalEquityInUsd(account, positionsState.value, _quotesMap.value)
        _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = profile,
            allowCrossMarketAlpha = _profitBotUnconstrained.value,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = account,
            totalEquityUsd = equity,
            availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
            aggression = _profitBotAggression.value,
            botMode = mode,
            growthHorizon = _expertGrowthHorizon.value
        )
        _statusBanner.value = "Expert Bot mode switched to ${mode.label}."
    }

    fun applyExpertBotPreset(preset: ExpertBotPreset) {
        val uid = firestoreRepo.boundUid
        _activeInvestorId.value = preset.investorId
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, preset.investorId, uid)
        _profitBotAggression.value = preset.aggression
        ProfitFirstBotPreferences.setAggression(appContext, preset.aggression, uid)
        _profitBotMode.value = preset.botMode
        ProfitFirstBotPreferences.setBotMode(appContext, preset.botMode, uid)
        _profitBotUnconstrained.value = preset.allowCrossMarketAlpha
        ProfitFirstBotPreferences.setUnconstrainedMode(appContext, preset.allowCrossMarketAlpha, uid)

        val profile = InvestorPortfoliosCatalog.findProfile(preset.investorId)
        val account = accountState.value
        val equity = totalEquityInUsd(account, positionsState.value, _quotesMap.value)
        _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = profile,
            allowCrossMarketAlpha = preset.allowCrossMarketAlpha,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = account,
            totalEquityUsd = equity,
            availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
            aggression = preset.aggression,
            botMode = preset.botMode,
            growthHorizon = _expertGrowthHorizon.value
        )
        _statusBanner.value = "Loaded Expert Bot Profile: ${preset.name} (${preset.aggression.label} • ${profile.investorName})."
    }

    fun cloneInvestorPortfolio(investorId: String, totalAllocationUsd: Double = 250.0) =
        cloneInvestorPortfolioImpl(investorId, totalAllocationUsd)

    fun runProfitFirstBotCycle(
        investorId: String = _activeInvestorId.value,
        executeTrades: Boolean = true,
        fromBackgroundTimer: Boolean = false
    ) = runProfitFirstBotCycleImpl(investorId, executeTrades, fromBackgroundTimer)

    fun refreshAiBotWatchlist() = refreshAiBotWatchlistImpl()

    fun executeFractionalBuyFromWatchlist(
        symbol: String,
        customUsdAmount: Double = 25.0,
        fundingSource: BotFundingSource = BotFundingSource.DESK
    ) {
        viewModelScope.launch {
            val asset = MarketCatalog.findAsset(symbol)
            firestoreRepo.upsertPositionIfAbsent(symbol, asset.name, asset.category)
            executeBuyOrder(
                rawSymbol = symbol,
                customUsdAmount = customUsdAmount,
                reason = "[AI-BOT WATCHLIST • ${fundingSource.label}] Fractional share purchase (\$${"%.2f".format(Locale.US, customUsdAmount)})"
            )
        }
    }

    fun setCryptoTradeHorizon(horizon: CryptoTradeHorizon) {
        val updated = _cryptoBotConfig.value.copy(tradeHorizon = horizon)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        _statusBanner.value = "Crypto Bot trade horizon set to ${horizon.label}."
    }

    fun toggleCryptoAllowLongTrades() {
        val updated = _cryptoBotConfig.value.copy(allowLongTrades = !_cryptoBotConfig.value.allowLongTrades)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        val stateLabel = if (updated.allowLongTrades) "ENABLED" else "DISABLED"
        _statusBanner.value = "Crypto Bot long trades $stateLabel."
    }

    fun refreshTradeDiscoverySetups() = refreshTradeDiscoverySetupsImpl()

    fun computeLivePnlSummary(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        trades: List<TradeRecord> = tradesState.value,
        equityHistory: List<EquityPoint> = equityHistoryState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value,
        totalEquityUsd: Double = totalEquityInUsd(account, positions, quotes)
    ): LivePnlSummary {
        val report = if (_krakenLiveMode.value || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney) {
            KrakenExchangeClient.krakenAccountReportFlow.value
        } else null
        return PortfolioAnalyticsEngine.computeLivePnlSummary(
            account = account,
            positions = positions,
            trades = trades,
            equityHistory = equityHistory,
            quotesMap = quotes,
            totalEquityUsd = totalEquityUsd,
            krakenReport = report
        )
    }

    fun computeBotPnlSummary(
        botKey: String,
        botLabel: String,
        positions: List<PortfolioPosition> = positionsState.value,
        trades: List<TradeRecord> = tradesState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value
    ): LiveBotPnlSummary {
        return PortfolioAnalyticsEngine.computeBotPnlSummary(
            botKey = botKey,
            botLabel = botLabel,
            trades = trades,
            positions = positions,
            quotesMap = quotes
        )
    }

    fun computeAccountAssetTotals(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value,
        fxRates: Map<String, Double> = _fxRates.value,
        trades: List<TradeRecord> = tradesState.value
    ): AccountAssetTotals {
        val cashUsd = totalCashInUsd(account, fxRates)
        val report = if (_krakenLiveMode.value || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney) {
            KrakenExchangeClient.krakenAccountReportFlow.value
        } else null
        return PortfolioAnalyticsEngine.computeAccountAssetTotals(
            cashUsd = cashUsd,
            positions = positions,
            quotesMap = quotes,
            lockedGainsVaultUsd = 0.0,
            trades = trades,
            account = account,
            krakenReport = report
        )
    }

    fun toggleCryptoBotEnabled() {
        val account = accountState.value
        val cur = _cryptoBotConfig.value
        val next = !cur.enabled
        if (next && account.killSwitchActive) {
            _statusBanner.value = "KILL SWITCH ACTIVE: Unlock desk before starting Fast Crypto Bot."
            return
        }
        val updated = cur.copy(enabled = next)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        _cryptoNextTickSec.value = updated.cadenceSec
        if (next) {
            AutoTradeCoordinator.startIfEnabled(appContext)
            _statusBanner.value = "FAST CRYPTO BOT ACTIVE (${updated.cadenceSec}s Kraken ticks • ${updated.strategy.label})"
            runCryptoFastBotCycle(fromTimer = false)
        } else {
            _statusBanner.value = "FAST CRYPTO BOT PAUSED."
        }
    }

    fun setCryptoCadenceSec(sec: Int) {
        val clean = sec.coerceIn(10, 60)
        val updated = _cryptoBotConfig.value.copy(cadenceSec = clean)
        _cryptoBotConfig.value = updated
        _cryptoNextTickSec.value = clean
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        _statusBanner.value = "Fast Crypto Bot polling set to every ${clean}s."
    }

    fun setCryptoStrategy(strategy: CryptoBotStrategy) {
        val updated = _cryptoBotConfig.value.copy(strategy = strategy)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto Strategy switched to ${strategy.label}."
    }

    fun setCryptoAggression(aggression: BotAggressionLevel) {
        val updated = _cryptoBotConfig.value.copy(aggression = aggression)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto Bot aggression set to ${aggression.label} (${aggression.subtitle})."
    }

    fun applyCryptoBotPreset(preset: CryptoBotPreset) {
        val updated = _cryptoBotConfig.value.copy(
            strategy = preset.strategy,
            aggression = preset.aggression,
            cadenceSec = preset.cadenceSec,
            orderSizeUsd = preset.orderSizeUsd,
            takeProfitPct = preset.takeProfitPct,
            trailingStopPct = preset.trailingStopPct
        )
        _cryptoBotConfig.value = updated
        _cryptoNextTickSec.value = preset.cadenceSec
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Loaded Crypto Bot Profile: ${preset.name} (${preset.aggression.label} • ${preset.cadenceSec}s)."
    }

    fun setCryptoOrderSizeUsd(usd: Double) {
        val updated = _cryptoBotConfig.value.copy(orderSizeUsd = usd.coerceIn(5.0, 1000.0))
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
    }

    fun setCryptoTargets(tpPct: Double, trailPct: Double) {
        val updated = _cryptoBotConfig.value.copy(
            takeProfitPct = tpPct.coerceIn(0.4, 25.0),
            trailingStopPct = trailPct.coerceIn(0.3, 15.0)
        )
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto targets set: TP +${updated.takeProfitPct}% / Trail -${updated.trailingStopPct}%."
    }

    fun setCryptoHoldMode(holdMode: CryptoHoldMode) {
        val updated = _cryptoBotConfig.value.copy(holdMode = holdMode)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto Bot mode set to ${holdMode.label}: ${holdMode.subtitle}"
    }

    fun toggleCryptoPair(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        val cur = _cryptoBotConfig.value
        val nextPairs = if (sym in cur.selectedPairs && cur.selectedPairs.size > 1) {
            cur.selectedPairs - sym
        } else {
            cur.selectedPairs + sym
        }
        val updated = cur.copy(selectedPairs = nextPairs)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated, firestoreRepo.boundUid)
        viewModelScope.launch {
            if (_quotesMap.value[sym] == null) {
                try {
                    val q = marketRepo.fetchQuoteAndCharts(sym)
                    _quotesMap.value = _quotesMap.value + (sym to q)
                } catch (_: Exception) {
                }
            }
            recomputeCryptoSignalsNow()
        }
    }

    internal fun recomputeCryptoSignalsNow() {
        val acc = accountState.value
        val equity = totalEquityInUsd(acc, positionsState.value, _quotesMap.value)
        _cryptoSignals.value = CryptoFastBotEngine.evaluatePairs(
            config = _cryptoBotConfig.value,
            quotesMap = _quotesMap.value,
            positions = positionsState.value,
            account = acc,
            totalEquityUsd = equity,
            growthHorizon = _cryptoGrowthHorizon.value
        )
    }

    fun runCryptoFastBotCycle(fromTimer: Boolean = false) = runCryptoFastBotCycleImpl(fromTimer)

    fun flattenAllCrypto() = flattenAllCryptoImpl()

    fun askGeminiForSymbol(rawSymbol: String) = askGeminiForSymbolImpl(rawSymbol)

    fun runPortfolioAiCycle(
        executeTrades: Boolean = true,
        fromBackgroundTimer: Boolean = false
    ) = runPortfolioAiCycleImpl(executeTrades, fromBackgroundTimer)

    fun runScreenerAiScan() = runScreenerAiScanImpl()

    fun buildScreenerItems(): List<ScreenerItem> = buildScreenerItemsImpl()

    internal suspend fun saveAiDecisionToPosition(symbol: String, decision: AiDecisionResult) =
        saveAiDecisionToPositionImpl(symbol, decision)

    fun exportCsvReport(context: Context) {
        val fileName = ExportReportHelper.buildCsvAndShare(
            context = context,
            trades = tradesState.value,
            equityHistory = equityHistoryState.value
        )
        _statusBanner.value = "Exported CSV report: $fileName"
    }

    fun toggleAiAssessmentEnabled() {
        val acc = accountState.value
        val next = !acc.aiAssessmentEnabled
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(mapOf("aiAssessmentEnabled" to next))
            val msg = if (next) {
                "AI Pre-Assessment ON • Running dual-bot validated market checks independently of Full Control."
            } else {
                "AI Pre-Assessment PAUSED • Automatic market pre-checks turned off."
            }
            _statusBanner.value = msg
            showNoticePopup(
                title = if (next) "AI Pre-Assessment Enabled" else "AI Pre-Assessment Paused",
                categoryTag = "AI ASSESSMENT",
                body = msg,
                accentType = if (next) "SUCCESS" else "INFO"
            )
        }
    }

    fun runScreenerAndAutoInvest() = runScreenerAndAutoInvestImpl()

    fun transferVaultToOutsideSavings(
        amountUsd: Double,
        destinationName: String,
        transferMethod: String
    ): Boolean = transferVaultToOutsideSavingsImpl(amountUsd, destinationName, transferMethod)

    fun setCustomPaperCash(amountUsd: Double) {
        resetPortfolioAndWalletForFreshStart(
            startingCashUsd = amountUsd.coerceIn(0.0, 10_000_000.0),
            pauseAutoTrade = amountUsd <= 0.0
        )
    }

    fun setVaultReservePct(pct: Double) {
        viewModelScope.launch {
            latestAccountSnapshot = currentAccount().copy(vaultReservePct = 0.0, lockedGainsVaultUsd = 0.0)
            firestoreRepo.updateAccountFields(mapOf("vaultReservePct" to 0.0, "lockedGainsVaultUsd" to 0.0))
        }
    }

    fun resetCryptoWalletTo50() {
        resetPortfolioAndWalletForFreshStart(startingCashUsd = 50.0, pauseAutoTrade = false)
    }

    fun setCustomAiBotStartingBalance(amountUsd: Double) {
        resetPortfolioAndWalletForFreshStart(
            startingCashUsd = amountUsd.coerceIn(0.0, 10_000_000.0),
            pauseAutoTrade = amountUsd <= 0.0
        )
    }

    fun disarmTrailingStopOnPosition(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        viewModelScope.launch {
            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "trailingArmed" to false,
                    "trailingTriggerUsd" to 0.0
                )
            )
            _statusBanner.value = "Disarmed trailing stop on $sym."
        }
    }

    fun togglePositionUserManualOnly(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        viewModelScope.launch {
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            val next = !(pos?.isUserManualOnly ?: false)
            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "isUserManualOnly" to next,
                    "aiBotWatchlistEnabled" to if (next) false else pos.aiBotWatchlistEnabled
                )
            )
            val msg = if (next) {
                "$sym moved to User Personal Portfolio (AI Bots cannot auto-trade it, but AI analysis remains active)."
            } else {
                "$sym unlocked for AI Bot trading."
            }
            _statusBanner.value = msg
        }
    }

    fun togglePositionAiBotWatchlist(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        viewModelScope.launch {
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            val next = !(pos?.aiBotWatchlistEnabled ?: false)
            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "aiBotWatchlistEnabled" to next,
                    "isUserManualOnly" to if (next) false else pos.isUserManualOnly
                )
            )
            val msg = if (next) {
                "$sym added to AI Bot Priority Watchlist — Prometheus & AI bots will actively scan and auto-trade it."
            } else {
                "$sym removed from AI Bot Priority Watchlist."
            }
            _statusBanner.value = msg
        }
    }

    fun withdrawWalletCash(
        amountUsd: Double,
        destinationAddress: String,
        method: String
    ) = withdrawWalletCashImpl(amountUsd, destinationAddress, method)

    fun allocateWalletCapital(
        amountUsd: Double,
        targetType: String
    ) = allocateWalletCapitalImpl(amountUsd, targetType)

    fun toggleKrakenXStocksEnabled() {
        val next = !_krakenXStocksEnabled.value
        KrakenExchangeClient.setXStocksEnabled(appContext, next)
        _krakenXStocksEnabled.value = next
        _statusBanner.value = if (next) {
            "Kraken xStocks Tokenized Equities ON — overnight/eligible stocks can route on Kraken alongside Alpaca."
        } else {
            "Kraken xStocks OFF — all US Stocks & ETFs execute via Alpaca Brokerage."
        }
    }

    fun toggleAutoCryptoToStockRotation() {
        val next = !_autoCryptoToStockRotationEnabled.value
        CryptoToStockRotationPreferences.setRotationEnabled(appContext, next, firestoreRepo.boundUid)
        _autoCryptoToStockRotationEnabled.value = next
        _statusBanner.value = if (next) {
            "Auto Crypto → Stock Profit Rotation ON (Pure Alpha • xStocks & Alpaca • 5m Cooldown)."
        } else {
            "Auto Crypto → Stock Profit Rotation PAUSED."
        }
    }

    fun runPrometheusReflectionAndBenchmarkCheck(): PrometheusPersonalityState =
        runPrometheusReflectionAndBenchmarkCheckImpl()

    fun sendPrometheusChatMessage(userMessage: String) =
        sendPrometheusChatMessageImpl(userMessage)

    fun runPrometheusDeepResearchNow() =
        runPrometheusDeepResearchNowImpl()

    fun runPrometheusAutonomousLearning(topic: String = "Analyze current market sentiment, structural compounding strategies, trading psychology, and adjacent wealth-building insights for our desk.") =
        runPrometheusAutonomousLearningImpl(topic)

    fun executePrometheusTradeProposal(symbol: String, action: String, usdAmount: Double) =
        executePrometheusTradeProposalImpl(symbol, action, usdAmount)

    fun executeCrossBrokerTransfer(
        direction: CrossBrokerTransferDirection,
        rail: CrossBrokerTransferRail,
        amountUsd: Double,
        assetSymbol: String = "USDC",
        destinationOrKey: String = ""
    ) = executeCrossBrokerTransferImpl(direction, rail, amountUsd, assetSymbol, destinationOrKey)

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                TradingViewModel(
                    appContext = appCtx,
                    firestoreRepo = FirestoreRepository(appCtx)
                )
            }
        }
    }
}
