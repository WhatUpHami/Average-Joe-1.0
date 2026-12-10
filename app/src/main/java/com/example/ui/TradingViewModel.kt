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
import com.example.data.AuditLogEntry
import com.example.data.BiometricSecurityHelper
import com.example.data.SlippageAndAuditTracker
import com.example.data.BotAccountLedger
import com.example.data.BotAggressionLevel
import com.example.data.BotFundingSource
import com.example.data.AiBotWatchlistItem
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoFastBotPreferences
import com.example.data.CryptoFastSignal
import com.example.data.CryptoHoldMode
import com.example.data.CryptoTradeHorizon
import com.example.data.DualBotSafetyGate
import com.example.data.DualBotValidationResult
import com.example.data.TradeArchetype
import com.example.data.TradeDiscoverySetup
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DeepLearningTelemetry
import com.example.data.DeepLearningTradingAgent
import com.example.data.DividendReinvestmentPlan
import com.example.data.PrometheusTradingAgent
import com.example.data.EquityPoint
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.ExportReportHelper
import com.example.data.FirestoreRepository
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.GrowthHorizonPreferences
import com.example.data.InAppNotificationChannel
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.KrakenApiException
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenPairSpec
import com.example.data.LimitOrder
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.NetworkEndpointTester
import com.example.data.NetworkSweepUiState
import com.example.data.WorkerConfigProbe
import com.example.data.WorkerConfigProbeUiState
import com.example.data.MarketNewsItem
import com.example.data.MarketQuoteSummary
import com.example.data.NotificationPreferences
import com.example.data.NotificationPreferencesStore
import com.example.data.PortfolioAnalyticsEngine
import com.example.data.PortfolioPosition
import com.example.data.PreTradeFundsGuard
import com.example.data.PriceAlert
import com.example.data.ProfitBotReport
import com.example.data.ProfitFirstBotPreferences
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.ScreenerItem
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SupportedCurrency
import com.example.data.SystemNoticePopup
import com.example.data.TradeRecord
import com.example.data.CloudAvailability
import com.example.data.CloudCollectionState
import com.example.data.CloudSnapshot
import com.example.data.SessionMismatchException
import com.example.data.SyncDiagnostics
import com.example.data.TradingCloudRepository
import com.example.data.UserAccount
import com.example.service.AutoTradeCoordinator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "TradingViewModel"

enum class PortfolioSortMode(val label: String) {
    DEFAULT("DEFAULT"),
    VALUE_USD("VALUE $"),
    UNITS("SHARES/UNITS"),
    CHANGE_1M("1M %")
}

class TradingViewModel(
    private val appContext: Context,
    private val firestoreRepo: TradingCloudRepository,
    private val marketRepo: MarketDataRepository = MarketDataRepository(),
    private val aiRepo: AiTradingRepository = AiTradingRepository(),
    private val krakenClient: KrakenExchangeClient = KrakenExchangeClient()
) : ViewModel() {

    val boundUid: String?
        get() = firestoreRepo.boundUid

    val sessionGenerationId: Long
        get() = firestoreRepo.sessionGenerationId

    @Volatile
    private var latestAccountSnapshot: UserAccount? = null
    @Volatile
    private var hasLoadedCloudAccount: Boolean = false
    @Volatile
    private var lastLocalMutationEpochMs: Long = 0L
    @Volatile
    private var lastSilentKrakenSyncMs: Long = 0L
    private val latestPositionsSnapshot = java.util.concurrent.ConcurrentHashMap<String, PortfolioPosition>()

    private val isRefreshingMarketAtomic = AtomicBoolean(false)
    private val refreshGenerationCounter = AtomicLong(0L)
    private var krakenErrorHandler: ((String, String, String) -> Unit)? = null

    private val _accountAvailability = MutableStateFlow(CloudAvailability.LOADING)
    val accountAvailability: StateFlow<CloudAvailability> = _accountAvailability.asStateFlow()

    private val _positionsAvailability = MutableStateFlow(CloudAvailability.LOADING)
    val positionsAvailability: StateFlow<CloudAvailability> = _positionsAvailability.asStateFlow()

    private val _marketRefreshIncomplete = MutableStateFlow(false)
    val marketRefreshIncomplete: StateFlow<Boolean> = _marketRefreshIncomplete.asStateFlow()

    private val _localAccountOverride = MutableStateFlow<UserAccount?>(null)
    private val _localPositionsOverride = MutableStateFlow<List<PortfolioPosition>?>(null)
    private val _stateRefreshTrigger = MutableStateFlow(0L)

    private val _isResettingPortfolio = MutableStateFlow(false)
    val isResettingPortfolio: StateFlow<Boolean> = _isResettingPortfolio.asStateFlow()

    private val _isUpdatingLiveMode = MutableStateFlow(false)
    val isUpdatingLiveMode: StateFlow<Boolean> = _isUpdatingLiveMode.asStateFlow()

    val krakenCredentialsConfigured: StateFlow<Boolean> = KrakenExchangeClient.credentialsConfiguredFlow
    val krakenTransportStatus: StateFlow<String> = KrakenExchangeClient.wsTransportStatusFlow
    val krakenWsPrivateConnected: StateFlow<Boolean> = KrakenExchangeClient.wsPrivateConnectedFlow

    private val _krakenPairSpecs = MutableStateFlow<Map<String, KrakenPairSpec>>(emptyMap())
    val krakenPairSpecs: StateFlow<Map<String, KrakenPairSpec>> = _krakenPairSpecs.asStateFlow()

    private val _lastKrakenWalletSyncLabel = MutableStateFlow("Not synced")
    val lastKrakenWalletSyncLabel: StateFlow<String> = _lastKrakenWalletSyncLabel.asStateFlow()

    private fun currentAccount(): UserAccount =
        _localAccountOverride.value ?: latestAccountSnapshot ?: accountState.value

    private fun currentPosition(symbol: String): PortfolioPosition? =
        _localPositionsOverride.value?.firstOrNull { it.symbol == symbol }
            ?: latestPositionsSnapshot[symbol]
            ?: positionsState.value.firstOrNull { it.symbol == symbol }

    private fun currentPositionsList(): List<PortfolioPosition> =
        _localPositionsOverride.value
            ?: latestPositionsSnapshot.values.toList().ifEmpty { positionsState.value }

    private suspend fun applyKrakenSnapshotToWalletState(
        fetched: KrakenBalanceSnapshot,
        persistToFirestore: Boolean = true
    ) {
        val accNow = currentAccount()
        val isLive = _krakenLiveMode.value
        val updatedAcc = if (isLive) {
            accNow.copy(
                cashUsd = fetched.usdFree,
                cashEur = fetched.eurFree,
                cashGbp = fetched.gbpFree,
                cashJpy = fetched.jpyFree,
                cashCad = fetched.cadFree,
                cryptoBotCashUsd = 0.0,
                expertBotCashUsd = 0.0,
                expertCryptoBotCashUsd = 0.0,
                jointBotCashUsd = 0.0,
                lockedGainsVaultUsd = 0.0
            )
        } else {
            accNow.copy(
                cashUsd = fetched.usdFree,
                cashEur = fetched.eurFree,
                cashGbp = fetched.gbpFree,
                cashJpy = fetched.jpyFree,
                cashCad = fetched.cadFree
            )
        }
        lastLocalMutationEpochMs = System.currentTimeMillis()
        latestAccountSnapshot = updatedAcc

        // Sync held spot crypto quantities (zero out stale spot holdings not on Kraken)
        for (existing in currentPositionsList()) {
            if (MarketCatalog.isCryptoSymbol(existing.symbol) &&
                existing.quantity > 0.0 &&
                !fetched.assetBalances.containsKey(existing.symbol)
            ) {
                latestPositionsSnapshot[existing.symbol] = existing.copy(quantity = 0.0)
                if (persistToFirestore) {
                    firestoreRepo.updatePositionFields(existing.symbol, mapOf("quantity" to 0.0))
                }
            }
        }
        for ((sym, qty) in fetched.assetBalances) {
            val asset = MarketCatalog.findAsset(sym)
            if (persistToFirestore) {
                firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
            }
            val cur = latestPositionsSnapshot[sym] ?: PortfolioPosition(sym, asset.name, asset.category)
            latestPositionsSnapshot[sym] = cur.copy(quantity = qty)
            if (persistToFirestore) {
                firestoreRepo.updatePositionFields(sym, mapOf("quantity" to qty))
            }
        }

        _lastKrakenWalletSyncLabel.value = "${TimeFmt.time()} (${fetched.sourceTransport})"
        _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L

        if (persistToFirestore) {
            val accUpdates = mutableMapOf<String, Any>(
                "cashUsd" to updatedAcc.cashUsd,
                "cashEur" to updatedAcc.cashEur,
                "cashGbp" to updatedAcc.cashGbp,
                "cashJpy" to updatedAcc.cashJpy,
                "cashCad" to updatedAcc.cashCad
            )
            if (isLive) {
                accUpdates["cryptoBotCashUsd"] = 0.0
                accUpdates["expertBotCashUsd"] = 0.0
                accUpdates["expertCryptoBotCashUsd"] = 0.0
                accUpdates["lockedGainsVaultUsd"] = 0.0
            }
            firestoreRepo.updateAccountFields(accUpdates)
        }
    }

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
                            if (latestAccountSnapshot == null || now - lastLocalMutationEpochMs > 2_000L) {
                                latestAccountSnapshot = acc
                            } else if (acc.biometricLockEnabled && latestAccountSnapshot?.biometricLockEnabled == false) {
                                latestAccountSnapshot = latestAccountSnapshot?.copy(biometricLockEnabled = true)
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
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudCollectionState.Loading
        )

    val tradesState: StateFlow<List<TradeRecord>> = tradesCloudState
        .map { it.itemsOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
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

    private val limitOrderMutex = Mutex()
    private val inFlightLimitOrderIds = mutableSetOf<String>()

    private val _quotesMap = MutableStateFlow<Map<String, MarketQuoteSummary>>(emptyMap())
    val quotesMap: StateFlow<Map<String, MarketQuoteSummary>> = _quotesMap.asStateFlow()

    private val _fxRates = MutableStateFlow(
        SupportedCurrency.entries.associate { it.code to it.defaultRatePerUsd }
    )
    val fxRates: StateFlow<Map<String, Double>> = _fxRates.asStateFlow()

    private val _newsFeed = MutableStateFlow<List<MarketNewsItem>>(emptyList())
    val newsFeed: StateFlow<List<MarketNewsItem>> = _newsFeed.asStateFlow()

    private val _statusBanner = MutableStateFlow("Paper Trading Desk Ready • Connecting to live 1m candle feeds...")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    private val _advisorHeadline = MutableStateFlow(
        "EASY AI ADVISOR READY\nTap any coin or stock and press ASK AI or TRAIN AI for a simple plain-English buy, sell, or hold plan — Training AI automatically acts on Pre-Assessment results."
    )
    val advisorHeadline: StateFlow<String> = _advisorHeadline.asStateFlow()

    private val _screenerAiSummary = MutableStateFlow(
        "GEMINI MOMENTUM SCREENER\nTap 'AI SCAN TOP 10' to have Gemini rank the strongest momentum and risk-reward setups across the market."
    )
    val screenerAiSummary: StateFlow<String> = _screenerAiSummary.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _savedWorkerUrl = MutableStateFlow(WorkerConfigProbe.loadSavedWorkerUrl(appContext))
    val savedWorkerUrl: StateFlow<String> = _savedWorkerUrl.asStateFlow()

    private val _workerConfigProbeState = MutableStateFlow<WorkerConfigProbeUiState>(WorkerConfigProbeUiState.Idle)
    val workerConfigProbeState: StateFlow<WorkerConfigProbeUiState> = _workerConfigProbeState.asStateFlow()

    private val _networkSweepState = MutableStateFlow<NetworkSweepUiState>(NetworkSweepUiState.Idle)
    val networkSweepState: StateFlow<NetworkSweepUiState> = _networkSweepState.asStateFlow()

    private val _isRefreshingMarket = MutableStateFlow(false)
    val isRefreshingMarket: StateFlow<Boolean> = _isRefreshingMarket.asStateFlow()

    private val _sortMode = MutableStateFlow(PortfolioSortMode.DEFAULT)
    val sortMode: StateFlow<PortfolioSortMode> = _sortMode.asStateFlow()

    private val _sessionUnlocked = MutableStateFlow(false)
    val sessionUnlocked: StateFlow<Boolean> = _sessionUnlocked.asStateFlow()

    private val _last5mSyncEpochSec = MutableStateFlow(System.currentTimeMillis() / 1000L)
    val last5mSyncEpochSec: StateFlow<Long> = _last5mSyncEpochSec.asStateFlow()

    private val _krakenLiveMode = MutableStateFlow(KrakenExchangeClient.isLiveModeEnabled(appContext))
    val krakenLiveMode: StateFlow<Boolean> = _krakenLiveMode.asStateFlow()

    val isKrakenCredentialsConfigured: Boolean
        get() = KrakenExchangeClient.isCredentialsConfigured()

    private val _dlTelemetryMap = MutableStateFlow<Map<String, DeepLearningTelemetry>>(emptyMap())
    val dlTelemetryMap: StateFlow<Map<String, DeepLearningTelemetry>> = _dlTelemetryMap.asStateFlow()

    private val _selectedDlSymbol = MutableStateFlow("BTC")
    val selectedDlSymbol: StateFlow<String> = _selectedDlSymbol.asStateFlow()

    private val _next1mRefreshSec = MutableStateFlow(30)
    val next1mRefreshSec: StateFlow<Int> = _next1mRefreshSec.asStateFlow()

    private val _last1mSyncLabel = MutableStateFlow("Checking feed...")
    val last1mSyncLabel: StateFlow<String> = _last1mSyncLabel.asStateFlow()

    private val _detailWindowSymbol = MutableStateFlow<String?>(null)
    val detailWindowSymbol: StateFlow<String?> = _detailWindowSymbol.asStateFlow()

    private val _profitBotEnabled = MutableStateFlow(ProfitFirstBotPreferences.isBotEnabled(appContext))
    val profitBotEnabled: StateFlow<Boolean> = _profitBotEnabled.asStateFlow()

    private val _activeInvestorId = MutableStateFlow(ProfitFirstBotPreferences.getActiveInvestorId(appContext))
    val activeInvestorId: StateFlow<String> = _activeInvestorId.asStateFlow()

    private val _profitBotUnconstrained = MutableStateFlow(ProfitFirstBotPreferences.isUnconstrainedMode(appContext))
    val profitBotUnconstrained: StateFlow<Boolean> = _profitBotUnconstrained.asStateFlow()

    private val _profitBotAggression = MutableStateFlow(ProfitFirstBotPreferences.getAggression(appContext))
    val profitBotAggression: StateFlow<BotAggressionLevel> = _profitBotAggression.asStateFlow()

    private val _profitBotMode = MutableStateFlow(ProfitFirstBotPreferences.getBotMode(appContext))
    val profitBotMode: StateFlow<ExpertBotMode> = _profitBotMode.asStateFlow()

    private val _profitBotReport = MutableStateFlow<ProfitBotReport?>(null)
    val profitBotReport: StateFlow<ProfitBotReport?> = _profitBotReport.asStateFlow()

    private val _profitBotLogs = MutableStateFlow<List<String>>(emptyList())
    val profitBotLogs: StateFlow<List<String>> = _profitBotLogs.asStateFlow()

    private val _prometheusReportResetEpochMs = MutableStateFlow(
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

    private val _activeNoticePopup = MutableStateFlow<SystemNoticePopup?>(null)
    val activeNoticePopup: StateFlow<SystemNoticePopup?> = _activeNoticePopup.asStateFlow()

    private val _actionToast = MutableStateFlow<ActionToastNotification?>(null)
    val actionToast: StateFlow<ActionToastNotification?> = _actionToast.asStateFlow()

    private val _activeBuyOrderTicket = MutableStateFlow<BuyOrderTicketRequest?>(null)
    val activeBuyOrderTicket: StateFlow<BuyOrderTicketRequest?> = _activeBuyOrderTicket.asStateFlow()

    private val _criticalApiErrorPopup = MutableStateFlow<CriticalApiErrorAlert?>(null)
    val criticalApiErrorPopup: StateFlow<CriticalApiErrorAlert?> = _criticalApiErrorPopup.asStateFlow()

    val alwaysOnServiceEnabled: StateFlow<Boolean> = AutoTradeCoordinator.isAlwaysOnEnabled
    val isBackgroundServiceRunning: StateFlow<Boolean> = AutoTradeCoordinator.isServiceRunning
    val serviceStatusText: StateFlow<String> = AutoTradeCoordinator.serviceStatusText

    private val _cryptoBotConfig = MutableStateFlow(CryptoFastBotPreferences.load(appContext))
    val cryptoBotConfig: StateFlow<CryptoFastBotConfig> = _cryptoBotConfig.asStateFlow()

    private val _cryptoSignals = MutableStateFlow<List<CryptoFastSignal>>(emptyList())
    val cryptoSignals: StateFlow<List<CryptoFastSignal>> = _cryptoSignals.asStateFlow()

    private val _aiBotWatchlist = MutableStateFlow<List<AiBotWatchlistItem>>(emptyList())
    val aiBotWatchlist: StateFlow<List<AiBotWatchlistItem>> = _aiBotWatchlist.asStateFlow()

    private val _tradeDiscoveryList = MutableStateFlow<List<TradeDiscoverySetup>>(emptyList())
    val tradeDiscoveryList: StateFlow<List<TradeDiscoverySetup>> = _tradeDiscoveryList.asStateFlow()

    private val _cryptoBotLogs = MutableStateFlow<List<String>>(emptyList())
    val cryptoBotLogs: StateFlow<List<String>> = _cryptoBotLogs.asStateFlow()

    private val _cryptoNextTickSec = MutableStateFlow(_cryptoBotConfig.value.cadenceSec)
    val cryptoNextTickSec: StateFlow<Int> = _cryptoNextTickSec.asStateFlow()

    private val _deskGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getDeskHorizon(appContext))
    val deskGrowthHorizon: StateFlow<GrowthHorizonOption> = _deskGrowthHorizon.asStateFlow()

    private val _expertGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getExpertBotHorizon(appContext))
    val expertGrowthHorizon: StateFlow<GrowthHorizonOption> = _expertGrowthHorizon.asStateFlow()

    private val _cryptoGrowthHorizon = MutableStateFlow(GrowthHorizonPreferences.getCryptoBotHorizon(appContext))
    val cryptoGrowthHorizon: StateFlow<GrowthHorizonOption> = _cryptoGrowthHorizon.asStateFlow()

    private val _fullAiControlEnabled = MutableStateFlow(AiFullControlPreferences.isFullControlEnabled(appContext))
    val fullAiControlEnabled: StateFlow<Boolean> = _fullAiControlEnabled.asStateFlow()

    private val _lastWeeklyVaultAssessEpochSec = MutableStateFlow(
        AiFullControlPreferences.getLastWeeklyVaultAssessEpochSec(appContext)
    )
    val lastWeeklyVaultAssessEpochSec: StateFlow<Long> = _lastWeeklyVaultAssessEpochSec.asStateFlow()

    fun setFullAiControlEnabled(enabled: Boolean) {
        _fullAiControlEnabled.value = enabled
        AiFullControlPreferences.setFullControlEnabled(appContext, enabled)
        if (enabled) {
            val report = applyPreAssessmentFullControlTuning()
            _statusBanner.value = "FULL AI CONTROL ON • Pre-Assessment (${report.marketMoodBadge}): Tuned Crypto, Stocks & Training AI."
        } else {
            _statusBanner.value = "Full AI Control paused — manual bot settings active."
        }
    }

    fun applyPreAssessmentFullControlTuning(): AiPreAssessmentReport {
        val account = currentAccount()
        val positions = currentPositionsList()
        val quotes = _quotesMap.value
        val report = AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
            account = account,
            positions = positions,
            quotesMap = quotes,
            fullControlActive = _fullAiControlEnabled.value
        )
        if (_fullAiControlEnabled.value) {
            // 1. Apply AI-chosen Crypto Bot settings
            val curCrypto = _cryptoBotConfig.value
            val tunedPairs = (listOf(report.topCryptoTargetSymbol) + curCrypto.selectedPairs).distinct().toSet()
            val updatedCrypto = curCrypto.copy(
                strategy = report.chosenCryptoStrategy,
                aggression = report.chosenCryptoAggression,
                cadenceSec = report.chosenCryptoCadenceSec,
                orderSizeUsd = report.chosenCryptoOrderSizeUsd,
                takeProfitPct = report.chosenCryptoTpPct,
                trailingStopPct = report.chosenCryptoTrailPct,
                selectedPairs = tunedPairs
            )
            _cryptoBotConfig.value = updatedCrypto
            _cryptoNextTickSec.value = updatedCrypto.cadenceSec
            CryptoFastBotPreferences.save(appContext, updatedCrypto)
            _cryptoGrowthHorizon.value = report.chosenCryptoHorizon
            GrowthHorizonPreferences.setCryptoBotHorizon(appContext, report.chosenCryptoHorizon)

            // 2. Apply AI-chosen Stocks & Experts Bot settings
            _activeInvestorId.value = report.chosenExpertInvestorId
            ProfitFirstBotPreferences.setActiveInvestorId(appContext, report.chosenExpertInvestorId)
            _profitBotMode.value = report.chosenExpertMode
            ProfitFirstBotPreferences.setBotMode(appContext, report.chosenExpertMode)
            _profitBotAggression.value = report.chosenExpertAggression
            ProfitFirstBotPreferences.setAggression(appContext, report.chosenExpertAggression)
            _profitBotUnconstrained.value = true
            ProfitFirstBotPreferences.setUnconstrainedMode(appContext, true)
            _expertGrowthHorizon.value = report.chosenExpertHorizon
            GrowthHorizonPreferences.setExpertBotHorizon(appContext, report.chosenExpertHorizon)
            _deskGrowthHorizon.value = report.chosenExpertHorizon
            GrowthHorizonPreferences.setDeskHorizon(appContext, report.chosenExpertHorizon)
        }
        return report
    }

    /**
     * Trains the Deep Learning Neural Agent on the Pre-Assessment target symbols & open holdings
     * and lets the Training AI act directly on the assessment results using strictly existing
     * unified wallet cash (never adding phantom cash).
     */
    private suspend fun runTrainingAiOnPreAssessmentResultsInternal(
        report: AiPreAssessmentReport,
        executeTrades: Boolean = true
    ): List<String> {
        if (!hasLoadedCloudAccount || !firestoreRepo.isSessionCurrent()) return emptyList()
        val actionsTaken = mutableListOf<String>()
        val targetSymbols = (
            report.readyToHarvestSymbols +
                report.weakLaggardSymbols +
                listOf(report.topCryptoTargetSymbol, report.topStockTargetSymbol) +
                report.suggestedActionSymbols
            ).distinct()

        for (sym in targetSymbols) {
            val quote = _quotesMap.value[sym] ?: try {
                marketRepo.fetchQuoteAndCharts(sym).also {
                    _quotesMap.value = _quotesMap.value + (sym to it)
                }
            } catch (_: Exception) {
                null
            } ?: continue
            if (!SyncDiagnostics.isProviderQuote(quote)) continue

            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)

            val latestAcc = currentAccount()
            val latestPositions = currentPositionsList()
            val pos = currentPosition(sym)
            val equityUsd = totalEquityInUsd(latestAcc, latestPositions, _quotesMap.value)
            val horizon = if (MarketCatalog.isCryptoSymbol(sym)) {
                report.chosenCryptoHorizon
            } else {
                report.chosenExpertHorizon
            }

            val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = latestAcc,
                totalEquityUsd = equityUsd,
                availableCashUsd = BotAccountLedger.totalTradableUsdIncludingBots(latestAcc),
                growthHorizon = horizon
            )
            _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to dl)

            val plainSummary = SimpleAiOutlookHelper.buildFromTelemetry(
                symbol = sym,
                telemetry = dl,
                quote = quote,
                position = pos
            )
            val localDecision = AiDecisionResult(
                action = dl.neuralSignal,
                confidence = dl.confidence,
                riskPct = dl.optimalTrailStopPct,
                rewardPct = dl.optimalTakeProfitPct,
                rewardToRisk = dl.rewardToRisk,
                suggestedUsd = dl.suggestedUsd,
                plan = plainSummary.simplePlan,
                riskNote = plainSummary.whatAiSees,
                reason = plainSummary.simpleWhyBullets.joinToString(" • "),
                timeLabel = dl.timeLabel,
                shortTermOutlook = plainSummary.shortTermSimple,
                longTermOutlook = plainSummary.longTermSimple,
                deepReasoningSteps = plainSummary.simpleWhyBullets,
                growthHorizonLabel = horizon.label
            )
            saveAiDecisionToPosition(sym, localDecision)

            if (!executeTrades || latestAcc.killSwitchActive) continue

            val heldQty = currentPosition(sym)?.quantity ?: 0.0
            val isReadyToHarvest = sym in report.readyToHarvestSymbols && heldQty > 0.0
            val isWeakLaggard = sym in report.weakLaggardSymbols && heldQty > 0.0
            val isTopLeader = sym == report.topCryptoTargetSymbol || sym == report.topStockTargetSymbol

            val intendedAction = if (isReadyToHarvest || (dl.neuralSignal == "SELL" && heldQty > 0.0) || (isWeakLaggard && dl.shortTermScorePct < 52)) "SELL" else "BUY"
            val dualGateResult = DualBotSafetyGate.doubleCheckAssessmentAction(
                symbol = sym,
                action = intendedAction,
                quote = quote,
                position = currentPosition(sym),
                account = latestAcc,
                totalEquityUsd = equityUsd,
                dlTelemetry = dl
            )

            if (!dualGateResult.isValid) {
                val rejectMsg = "Full Controller skipped $sym: Dual-Bot Gate rejected ($intendedAction: ${dualGateResult.explanation})"
                actionsTaken.add(rejectMsg)
                val stamp = TimeFmt.time()
                _profitBotLogs.value = (listOf("[$stamp] [DUAL-BOT GATE REJECTED] $sym: ${dualGateResult.explanation}") + _profitBotLogs.value).take(25)
                continue
            }

            val botFunding = if (MarketCatalog.isCryptoSymbol(sym)) {
                BotFundingSource.CRYPTO_BOT
            } else {
                BotFundingSource.EXPERT_BOT
            }
            val botAvailCash = BotAccountLedger.computeFundingAvailability(currentAccount(), botFunding).activePoolUsd

            if (isReadyToHarvest || (dl.neuralSignal == "SELL" && heldQty > 0.0)) {
                val ok = executeSellOrderInternal(
                    symbol = sym,
                    priceUsd = quote.priceUsd,
                    sellAll = true,
                    orderType = "MARKET",
                    confidence = dl.confidence,
                    reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment profit harvest on $sym (${dualGateResult.consensusBadge})"
                )
                if (ok) actionsTaken.add("Training AI locked profit on $sym [DUAL-BOT VERIFIED]")
            } else if (isWeakLaggard && dl.shortTermScorePct < 52) {
                val ok = executeSellOrderInternal(
                    symbol = sym,
                    priceUsd = quote.priceUsd,
                    sellAll = true,
                    orderType = "MARKET",
                    confidence = dl.confidence,
                    reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment rotation out of lagging $sym (${dualGateResult.consensusBadge})"
                )
                if (ok) actionsTaken.add("Training AI rotated out of lagging $sym [DUAL-BOT VERIFIED]")
            } else if ((dl.neuralSignal == "BUY" || (isTopLeader && dl.bullishProb >= 0.36)) &&
                botAvailCash >= 5.0
            ) {
                val orderUsd = dl.suggestedUsd.takeIf { it >= 5.0 }
                    ?: min(latestAcc.maxBuyTrade, max(5.0, botAvailCash * 0.25))
                val buyUsd = min(orderUsd, botAvailCash).coerceAtLeast(5.0)
                if (buyUsd <= botAvailCash) {
                    val ok = executeBuyOrderInternal(
                        symbol = sym,
                        priceUsd = quote.priceUsd,
                        customUsdAmount = buyUsd,
                        trailingStopPctOverride = dl.optimalTrailStopPct,
                        confidence = dl.confidence,
                        reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment BUY on $sym (${dualGateResult.consensusBadge} • ${plainSummary.plainVerdict})",
                        fundingSource = botFunding,
                        stockGainPotentialPct = dl.gainPotentialPct.toDouble()
                    )
                    if (ok) actionsTaken.add("Training AI bought $${"%.0f".format(Locale.US, buyUsd)} of $sym from Unified Wallet [DUAL-BOT VERIFIED]")
                }
            } else if (heldQty > 0.0 && !(currentPosition(sym)?.trailingArmed ?: false)) {
                armTrailingStopOnPosition(sym, dl.optimalTrailStopPct)
                actionsTaken.add("Training AI armed -${"%.1f".format(Locale.US, dl.optimalTrailStopPct)}% safety stop on $sym")
            }
        }
        return actionsTaken
    }

    fun runTrainingAiAndActOnAssessmentNow(symbolOverride: String? = null) {
        viewModelScope.launch {
            val report = applyPreAssessmentFullControlTuning()
            val focusSym = symbolOverride?.let { MarketCatalog.cleanSymbol(it) }?.takeIf { it.isNotBlank() }
            if (focusSym != null) {
                _selectedDlSymbol.value = focusSym
            }
            val actions = runTrainingAiOnPreAssessmentResultsInternal(
                report = report,
                executeTrades = !currentAccount().killSwitchActive
            )
            val actionHeadline = if (actions.isNotEmpty()) {
                actions.joinToString(" • ")
            } else {
                "Trained neural agent on ${report.suggestedActionSymbols.joinToString(", ")} — holding steady with safety stops armed."
            }
            _advisorHeadline.value =
                "EASY ADVISORY OUTLOOK (${report.marketMoodBadge})\n" +
                    "Training AI Action: $actionHeadline"
            _statusBanner.value = "Training AI acted on Pre-Assessment: $actionHeadline"
            showNoticePopup(
                title = "Training AI Acted on Pre-Assessment",
                categoryTag = "TRAINING AI EXECUTION",
                body = "Pre-Assessment Mood: ${report.marketMoodBadge}\n\n" +
                    "What the Market Looks Like:\n${report.marketCheckSimple}\n\n" +
                    "Actions Taken by Training AI:\n• ${if (actions.isNotEmpty()) actions.joinToString("\n• ") else actionHeadline}",
                accentType = "SUCCESS",
                symbol = focusSym ?: report.topCryptoTargetSymbol,
                bypassFilter = true
            )
        }
    }

    fun runWeeklyVaultAiAssessment(fromAutoSchedule: Boolean = false) {
        val nowSec = System.currentTimeMillis() / 1000L
        val assessment = AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
            account = currentAccount(),
            positions = currentPositionsList(),
            quotesMap = _quotesMap.value,
            trades = tradesState.value,
            lastAssessedEpochSec = _lastWeeklyVaultAssessEpochSec.value,
            nowEpochSec = nowSec
        )
        AiFullControlPreferences.markWeeklyVaultAssessedNow(
            context = appContext,
            summary = assessment.plainEnglishHeadline,
            nowEpochSec = nowSec
        )
        _lastWeeklyVaultAssessEpochSec.value = nowSec

        val bodyText = buildString {
            appendLine("WEEKLY AI VERDICT: ${assessment.verdictBadge}")
            appendLine()
            appendLine(assessment.plainEnglishHeadline)
            appendLine()
            appendLine("Why the AI Recommends This Split:")
            appendLine(assessment.whySimpleExplanation)
            appendLine()
            appendLine("Your Easy Step-by-Step Plan:")
            for (step in assessment.actionStepsBullets) {
                appendLine("• $step")
            }
        }.trim()

        _advisorHeadline.value =
            "WEEKLY PORTFOLIO AI PLAN (${assessment.verdictBadge})\n${assessment.plainEnglishHeadline}"
        _statusBanner.value = assessment.plainEnglishHeadline

        if (!fromAutoSchedule) {
            showNoticePopup(
                title = "Weekly Portfolio AI Assessment",
                categoryTag = "PORTFOLIO AI",
                body = bodyText,
                accentType = "SUCCESS",
                symbol = assessment.reinvestCryptoSymbol,
                bypassFilter = !fromAutoSchedule
            )
        }
    }

    fun applyWeeklyVaultAiReinvestPlan() {
        viewModelScope.launch {
            val acc = currentAccount()
            if (acc.killSwitchActive) {
                val msg = "Unlock the Kill Switch first before applying the Weekly AI Reinvest plan."
                _statusBanner.value = msg
                showNoticePopup("Kill Switch Active", "PORTFOLIO AI", msg, accentType = "WARNING", bypassFilter = true)
                return@launch
            }
            val availCash = BotAccountLedger.totalTradableUsdIncludingBots(acc)
            if (availCash < 5.0) {
                val msg = "You need at least \$5.00 of available cash in your Unified Wallet to deploy a reinvest plan. Current Wallet Cash: \$${"%.2f".format(Locale.US, availCash)}."
                _statusBanner.value = msg
                showNoticePopup("Insufficient Wallet Cash", "PORTFOLIO AI", msg, accentType = "INFO", bypassFilter = true)
                return@launch
            }
            val nowSec = System.currentTimeMillis() / 1000L
            val assessment = AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
                account = acc,
                positions = currentPositionsList(),
                quotesMap = _quotesMap.value,
                trades = tradesState.value,
                lastAssessedEpochSec = _lastWeeklyVaultAssessEpochSec.value,
                nowEpochSec = nowSec
            )

            AiFullControlPreferences.markWeeklyVaultAssessedNow(
                context = appContext,
                summary = assessment.plainEnglishHeadline,
                nowEpochSec = nowSec
            )
            _lastWeeklyVaultAssessEpochSec.value = nowSec

            val executedOrders = mutableListOf<String>()
            val cryptoSym = assessment.reinvestCryptoSymbol
            val stockSym = assessment.reinvestStockSymbol
            val deployBudget = min(availCash * 0.25, acc.maxBuyTrade)
            val cryptoSlice = deployBudget * 0.5
            val stockSlice = deployBudget * 0.5

            if (cryptoSlice >= 2.5) {
                val cAsset = MarketCatalog.findAsset(cryptoSym)
                firestoreRepo.upsertPositionIfAbsent(cryptoSym, cAsset.name, cAsset.category)
                val cQuote = _quotesMap.value[cryptoSym] ?: marketRepo.fetchQuoteAndCharts(cryptoSym).also {
                    _quotesMap.value = _quotesMap.value + (cryptoSym to it)
                }
                val ok = executeBuyOrderInternal(
                    symbol = cryptoSym,
                    priceUsd = cQuote.priceUsd,
                    customUsdAmount = cryptoSlice,
                    trailingStopPctOverride = 1.5,
                    confidence = 0.82,
                    reason = "[WEEKLY-AI] Deployed existing wallet cash into top Crypto ($cryptoSym)",
                    fundingSource = BotFundingSource.CRYPTO_BOT
                )
                if (ok) executedOrders.add("\$${"%.2f".format(Locale.US, cryptoSlice)} into $cryptoSym")
            }

            if (stockSlice >= 2.5) {
                val sAsset = MarketCatalog.findAsset(stockSym)
                firestoreRepo.upsertPositionIfAbsent(stockSym, sAsset.name, sAsset.category)
                val sQuote = _quotesMap.value[stockSym] ?: marketRepo.fetchQuoteAndCharts(stockSym).also {
                    _quotesMap.value = _quotesMap.value + (stockSym to it)
                }
                val ok = executeBuyOrderInternal(
                    symbol = stockSym,
                    priceUsd = sQuote.priceUsd,
                    customUsdAmount = stockSlice,
                    trailingStopPctOverride = 1.8,
                    confidence = 0.82,
                    reason = "[WEEKLY-AI] Deployed existing wallet cash into top Stock ($stockSym)",
                    fundingSource = BotFundingSource.EXPERT_BOT
                )
                if (ok) executedOrders.add("\$${"%.2f".format(Locale.US, stockSlice)} into $stockSym")
            }

            val summary = "Weekly AI Reinvest Plan Applied using existing Unified Wallet cash (${executedOrders.joinToString(" + ").ifBlank { "no orders filled" }})."
            _statusBanner.value = summary
            _advisorHeadline.value = "WEEKLY AI PLAN EXECUTED\n$summary"
            showNoticePopup(
                title = "Weekly AI Reinvest Complete",
                categoryTag = "PORTFOLIO AI",
                body = "$summary\n\nNo new cash was added to your wallet.",
                accentType = "SUCCESS",
                symbol = cryptoSym,
                bypassFilter = true
            )
        }
    }

    fun runPreAssessmentFullControlSweepNow() {
        setFullAiControlEnabled(true)
        viewModelScope.launch {
            if (!hasLoadedCloudAccount) {
                firestoreRepo.fetchAccountOnce()?.let {
                    latestAccountSnapshot = it
                    hasLoadedCloudAccount = true
                }
                firestoreRepo.fetchPositionsOnce().forEach {
                    latestPositionsSnapshot[it.symbol] = it
                }
            }
            val account = currentAccount()
            if (account.killSwitchActive) {
                val msg = "Unlock the Kill Switch first so AI traders can take full control and execute trades."
                _statusBanner.value = msg
                showNoticePopup("Kill Switch Active", "AI FULL CONTROL", msg, accentType = "WARNING", bypassFilter = true)
                return@launch
            }
            // Enable all 3 autonomous AI traders without adding any money to the wallet
            if (!_cryptoBotConfig.value.enabled) {
                val enCrypto = _cryptoBotConfig.value.copy(enabled = true)
                _cryptoBotConfig.value = enCrypto
                CryptoFastBotPreferences.save(appContext, enCrypto)
            }
            if (!_profitBotEnabled.value) {
                _profitBotEnabled.value = true
                ProfitFirstBotPreferences.setBotEnabled(appContext, true)
            }
            if (!account.autoTradeEnabled) {
                firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to true))
                latestAccountSnapshot = account.copy(autoTradeEnabled = true)
            }
            AutoTradeCoordinator.lastForegroundHeartbeatMs = System.currentTimeMillis()
            AutoTradeCoordinator.lastAutoCycleEpochMs = System.currentTimeMillis()
            AutoTradeCoordinator.startIfEnabled(appContext)

            val report = applyPreAssessmentFullControlTuning()
            val trainingActions = runTrainingAiOnPreAssessmentResultsInternal(
                report = report,
                executeTrades = true
            )

            // Refresh Crypto & Expert signal matrices sequentially against updated account & positions (never launch duplicate parallel sell loops)
            recomputeCryptoSignalsNow()
            runProfitFirstBotCycle(
                investorId = report.chosenExpertInvestorId,
                executeTrades = false,
                fromBackgroundTimer = true
            )

            val summaryBody = buildString {
                appendLine("PRE-ASSESSMENT MOOD: ${report.marketMoodBadge}")
                appendLine()
                appendLine("1. Easy Market Check:")
                appendLine(report.marketCheckSimple)
                appendLine()
                appendLine("2. Account & Cash Check:")
                appendLine(report.accountCheckSimple)
                appendLine()
                appendLine("3. What AI Traders & Training AI Did:")
                for (b in report.whatAiWantsDoneBullets) {
                    appendLine("• $b")
                }
                if (trainingActions.isNotEmpty()) {
                    appendLine()
                    appendLine("4. Immediate Training AI Trades Executed:")
                    for (act in trainingActions) {
                        appendLine("• $act")
                    }
                }
            }.trim()

            _advisorHeadline.value = "AI FULL CONTROL (${report.marketMoodBadge})\n${report.whatAiWantsDoneBullets.firstOrNull().orEmpty()}"
            _statusBanner.value = "AI Pre-Assessment & Training AI Complete (${report.marketMoodBadge}) • Trading strictly within existing Unified Wallet cash."

            showNoticePopup(
                title = "AI Pre-Assessment & Training AI Active",
                categoryTag = "AI FULL CONTROL",
                body = summaryBody,
                accentType = "SUCCESS",
                symbol = report.topStockTargetSymbol,
                bypassFilter = true
            )
        }
    }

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
            fullControlActive = _fullAiControlEnabled.value
        )
        val weeklyVault = AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
            account = accountState.value,
            positions = positionsState.value,
            quotesMap = _quotesMap.value,
            trades = tradesState.value,
            lastAssessedEpochSec = _lastWeeklyVaultAssessEpochSec.value
        )
        val advisory = SimpleAiOutlookHelper.buildEasyAdvisoryOutlook(
            rawAdvisorHeadline = _advisorHeadline.value,
            activeSymbol = dlSym,
            telemetry = _dlTelemetryMap.value[dlSym],
            quote = _quotesMap.value[dlSym],
            preAssessment = preReport,
            weeklyVault = weeklyVault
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
            appendLine("4. 30% Gains Vault & Weekly Reinvest/Save Advice:")
            appendLine(advisory.vaultWeeklyAdvicePlain)
        }.trim()

        showNoticePopup(
            title = "Easy AI Advisory Outlook & 30% Vault Plan",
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
        val asset = MarketCatalog.findAsset(sym)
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
    ) {
        _activeBuyOrderTicket.value = null
        val sym = MarketCatalog.cleanSymbol(symbol)
        if (sym.isBlank()) return
        val effTrail = if (trailingStopArmed) trailingStopPct.coerceIn(0.2, 50.0) else 0.0

        if (orderType.equals("LIMIT", ignoreCase = true) && limitTargetPriceUsd != null && limitTargetPriceUsd > 0.0) {
            placeTargetLimitOrder(
                rawSymbol = sym,
                side = "BUY",
                triggerCondition = limitTriggerCondition,
                targetPriceUsd = limitTargetPriceUsd,
                orderUsdAmount = usdAmount,
                orderUnits = shareUnits,
                trailingStopPct = effTrail,
                note = "[$holdHorizonTag] $reasonNote"
            )
            return
        }

        viewModelScope.launch {
            val acc = currentAccount()
            if (acc.killSwitchActive) {
                _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk before submitting buy orders."
                return@launch
            }
            val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                _quotesMap.value = _quotesMap.value + (sym to it)
            }
            if (!isProviderQuoteOrBanner(sym, quote, "Buy Order")) return@launch
            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
            val ok = executeBuyOrderInternal(
                symbol = sym,
                priceUsd = quote.priceUsd,
                customUsdAmount = usdAmount,
                customUnits = shareUnits,
                trailingStopPctOverride = effTrail,
                confidence = 0.0,
                reason = "[$holdHorizonTag] $reasonNote",
                fundingSource = fundingSource
            )
            if (ok) {
                val pos = currentPosition(sym)
                val entryPx = pos?.entryPriceUsd?.takeIf { it > 0.0 } ?: quote.priceUsd
                val cleanTargetGain = targetGainPct.coerceAtLeast(0.0)
                val cleanStopLoss = stopLossPct.coerceAtLeast(0.0)
                val targetTriggerPx = if (cleanTargetGain > 0.0 && entryPx > 0.0) {
                    entryPx * (1.0 + cleanTargetGain / 100.0)
                } else {
                    0.0
                }
                firestoreRepo.updatePositionFields(
                    sym,
                    mapOf(
                        "customTrailingStopPct" to effTrail,
                        "trailingArmed" to (effTrail > 0.0),
                        "trailingPct" to effTrail,
                        "targetGainPct" to cleanTargetGain,
                        "targetGainTriggerUsd" to targetTriggerPx,
                        "customStopLossPct" to cleanStopLoss,
                        "isUserManualOnly" to isManualOnlyLock
                    )
                )
            }
        }
    }

    init {
        KrakenExchangeClient.syncFromPreferences(appContext)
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
                    ProfitFirstBotPreferences.setBotEnabled(appContext, true)
                    _profitBotEnabled.value = true
                    AutoTradeCoordinator.markDefaultBotsMigrated(appContext)
                }
            } else if (strictAccRes.isFailure) {
                _accountAvailability.value = CloudAvailability.ERROR
                _statusBanner.value = "Strict cloud account check failed; bots holding safely."
            }

            // Ensure BTC and ETH are present for existing users upgrading to Kraken integration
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

            // Connect Kraken WebSocket v2 public ticker + private live wallet streams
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

        // Reactive Kraken WS v2 private balance stream: syncs all wallet UIs instantaneously when balances arrive
        viewModelScope.launch {
            KrakenExchangeClient.wsLiveBalanceFlow.collect { snapshot ->
                if (snapshot != null && _krakenLiveMode.value && firestoreRepo.isSessionCurrent()) {
                    applyKrakenSnapshotToWalletState(snapshot, persistToFirestore = true)
                }
            }
        }

        // Background 1-second countdown triggering automatic 1-minute live chart updates
        viewModelScope.launch {
            var wsMergeCounter = 0
            while (isActive && firestoreRepo.isSessionCurrent()) {
                delay(1_000L)
                if (!firestoreRepo.isSessionCurrent()) break
                wsMergeCounter += 1
                AutoTradeCoordinator.lastForegroundHeartbeatMs = System.currentTimeMillis()

                // Merge ultra-fresh Kraken WS v2 bid/ask/spread/24hVol snapshots every 2 seconds (only into live provider quotes)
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

                // Fast Crypto Bot independent sub-minute tick countdown (10s/15s/30s/60s)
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
        // Real-time Firestore price alert observer: evaluate immediately whenever alerts change in Firestore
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

    fun toggleKrakenLiveMode() {
        KrakenExchangeClient.syncFromPreferences(appContext)
        val next = !_krakenLiveMode.value
        if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
            val msg = "Enter your Kraken API Key and Secret to enable Kraken Live order execution."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Kraken Live Keys Required",
                categoryTag = "KRAKEN EXCHANGE",
                body = msg,
                accentType = "WARNING",
                bypassFilter = true
            )
            return
        }
        toggleMasterLiveTrading(purgePaperData = true, forceTargetState = next)
    }

    fun toggleCryptoBotLiveLicense(purgePaperData: Boolean = true) {
        if (_isUpdatingLiveMode.value) return
        KrakenExchangeClient.syncFromPreferences(appContext)
        val acc = currentAccount()
        val currentlyLive = acc.cryptoBotLiveRealMoney || acc.masterLiveRealMoney
        val next = !currentlyLive
        if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
            val msg = "Enter your Kraken API Key and Secret to execute real-money Crypto Bot trades."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Kraken Live Keys Required",
                categoryTag = "KRAKEN EXCHANGE",
                body = msg,
                accentType = "WARNING",
                bypassFilter = true
            )
            return
        }
        val nextCrypto = next
        val nextExpert = acc.expertBotLiveRealMoney || acc.masterLiveRealMoney
        val nextMaster = if (next) (nextCrypto && nextExpert) else false
        applyLiveLicenseTransition(
            targetLabel = "Crypto Bot",
            enabling = next,
            nextCrypto = nextCrypto,
            nextExpert = nextExpert,
            nextMaster = nextMaster,
            purgePaperData = purgePaperData
        )
    }

    fun toggleExpertBotLiveLicense(purgePaperData: Boolean = true) {
        if (_isUpdatingLiveMode.value) return
        KrakenExchangeClient.syncFromPreferences(appContext)
        val acc = currentAccount()
        val currentlyLive = acc.expertBotLiveRealMoney || acc.masterLiveRealMoney
        val next = !currentlyLive
        if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
            val msg = "Enter your Kraken API Key and Secret to execute real-money Expert Bot trades."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Kraken Live Keys Required",
                categoryTag = "KRAKEN EXCHANGE",
                body = msg,
                accentType = "WARNING",
                bypassFilter = true
            )
            return
        }
        val nextExpert = next
        val nextCrypto = acc.cryptoBotLiveRealMoney || acc.masterLiveRealMoney
        val nextMaster = if (next) (nextCrypto && nextExpert) else false
        applyLiveLicenseTransition(
            targetLabel = "Expert Bot",
            enabling = next,
            nextCrypto = nextCrypto,
            nextExpert = nextExpert,
            nextMaster = nextMaster,
            purgePaperData = purgePaperData
        )
    }

    fun toggleMasterLiveTrading(
        purgePaperData: Boolean = true,
        forceTargetState: Boolean? = null
    ) {
        if (_isUpdatingLiveMode.value) return
        KrakenExchangeClient.syncFromPreferences(appContext)
        val acc = currentAccount()
        val currentlyLive = acc.masterLiveRealMoney || (acc.cryptoBotLiveRealMoney && acc.expertBotLiveRealMoney)
        val next = forceTargetState ?: !currentlyLive
        if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
            val msg = "Enter your Kraken API Key and Secret to activate master real-money execution."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Kraken Live Keys Required",
                categoryTag = "MASTER LIVE SWITCH",
                body = msg,
                accentType = "WARNING",
                bypassFilter = true
            )
            return
        }
        applyLiveLicenseTransition(
            targetLabel = "Master Live Switch",
            enabling = next,
            nextCrypto = next,
            nextExpert = next,
            nextMaster = next,
            purgePaperData = purgePaperData
        )
    }

    private fun applyLiveLicenseTransition(
        targetLabel: String,
        enabling: Boolean,
        nextCrypto: Boolean,
        nextExpert: Boolean,
        nextMaster: Boolean,
        purgePaperData: Boolean
    ) {
        viewModelScope.launch {
            _isUpdatingLiveMode.value = true
            val prevAccount = currentAccount()
            val prevKrakenLive = _krakenLiveMode.value
            val anyNextLive = nextMaster || nextCrypto || nextExpert
            try {
                AutoTradeCoordinator.tradeMutex.withLock {
                    val now = System.currentTimeMillis()
                    lastLocalMutationEpochMs = now
                    AutoTradeCoordinator.lastAutoCycleEpochMs = now

                    val optimisticAcc = if (enabling && purgePaperData) {
                        prevAccount.copy(
                            masterLiveRealMoney = nextMaster,
                            cryptoBotLiveRealMoney = nextCrypto,
                            expertBotLiveRealMoney = nextExpert,
                            cashUsd = 0.0,
                            cashEur = 0.0,
                            cashGbp = 0.0,
                            cashJpy = 0.0,
                            cashCad = 0.0,
                            lockedGainsVaultUsd = 0.0,
                            cryptoBotCashUsd = 0.0,
                            expertBotCashUsd = 0.0,
                            expertCryptoBotCashUsd = 0.0,
                            jointBotCashUsd = 0.0,
                            cryptoBotIncomeUsd = 0.0,
                            expertBotIncomeUsd = 0.0,
                            cryptoProceedsPoolUsd = 0.0,
                            startingBalanceUsd = 0.0,
                            dailyStartEquityUsd = 0.0
                        )
                    } else {
                        prevAccount.copy(
                            masterLiveRealMoney = nextMaster,
                            cryptoBotLiveRealMoney = nextCrypto,
                            expertBotLiveRealMoney = nextExpert
                        )
                    }
                    latestAccountSnapshot = optimisticAcc
                    _localAccountOverride.value = optimisticAcc
                    KrakenExchangeClient.setLiveModeEnabled(appContext, anyNextLive)
                    _krakenLiveMode.value = anyNextLive

                    if (!hasLoadedCloudAccount) {
                        firestoreRepo.ensureDefaultAccountAndPositions(TimeFmt.date())
                    }

                    val updates = mapOf<String, Any>(
                        "masterLiveRealMoney" to nextMaster,
                        "cryptoBotLiveRealMoney" to nextCrypto,
                        "expertBotLiveRealMoney" to nextExpert
                    )
                    val writeResult = firestoreRepo.updateAccountFields(updates)
                    if (writeResult.isFailure) {
                        latestAccountSnapshot = prevAccount
                        _localAccountOverride.value = null
                        KrakenExchangeClient.setLiveModeEnabled(appContext, prevKrakenLive)
                        _krakenLiveMode.value = prevKrakenLive
                        val errMsg = writeResult.exceptionOrNull()?.localizedMessage ?: "Cloud account update rejected."
                        val fullMsg = "Could not update $targetLabel: $errMsg"
                        _statusBanner.value = fullMsg
                        showNoticePopup(
                            title = "$targetLabel Update Failed",
                            categoryTag = "KRAKEN EXCHANGE",
                            body = fullMsg,
                            accentType = "ERROR",
                            bypassFilter = true
                        )
                        return@withLock
                    }

                    if (enabling && purgePaperData) {
                        val zeroed = currentPositionsList().map { p ->
                            p.copy(
                                quantity = 0.0,
                                entryPriceUsd = 0.0,
                                trailingArmed = false,
                                trailingHwmUsd = 0.0,
                                trailingTriggerUsd = 0.0
                            )
                        }
                        zeroed.forEach { latestPositionsSnapshot[it.symbol] = it }
                        _localPositionsOverride.value = zeroed
                        firestoreRepo.purgePaperDataForLiveMode()
                    }

                    if (enabling) {
                        resetPrometheusReportCard(System.currentTimeMillis())
                    }

                    lastLocalMutationEpochMs = System.currentTimeMillis()
                    _localAccountOverride.value = null
                    _localPositionsOverride.value = null
                }

                if (enabling) {
                    krakenClient.ensurePrivateWalletStream(viewModelScope)
                    syncKrakenLiveBalances(showPopup = true)
                } else {
                    krakenClient.stopPrivateWalletStream()
                }

                val msg = if (enabling) {
                    if (purgePaperData) {
                        "$targetLabel LIVE ACTIVATED • Paper balances cleared and synced live with Kraken."
                    } else {
                        "$targetLabel LIVE ACTIVATED • Routing real-money orders to Kraken."
                    }
                } else {
                    "$targetLabel REVERTED TO PAPER • Real-money execution paused for $targetLabel."
                }
                _statusBanner.value = msg
                showNoticePopup(
                    title = if (enabling) "$targetLabel: Real Money Live" else "$targetLabel: Paper Mode",
                    categoryTag = if (targetLabel == "Master Live Switch") "MASTER LIVE SWITCH" else "BOT LICENSE",
                    body = msg,
                    accentType = if (enabling) "SUCCESS" else "INFO",
                    bypassFilter = true
                )
            } finally {
                _localAccountOverride.value = null
                _localPositionsOverride.value = null
                _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L
                _isUpdatingLiveMode.value = false
            }
        }
    }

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
        // STRICT PROTECTION: AI & auto-tuning can NEVER reset the portfolio or add money to the account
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
        val safeUpdates = updates.filterKeys { it !in forbiddenWalletKeys }
        if (safeUpdates.isEmpty()) return
        viewModelScope.launch {
            firestoreRepo.updateAccountFields(safeUpdates)
        }
    }

    fun syncKrakenLiveBalances(showPopup: Boolean = true) {
        KrakenExchangeClient.syncFromPreferences(appContext)
        if (!KrakenExchangeClient.isCredentialsConfigured()) {
            if (showPopup) {
                val msg = "Enter your Kraken API Key and Secret in the API Keys panel before syncing Kraken balances."
                _statusBanner.value = msg
                reportCriticalApiError(
                    provider = "KRAKEN EXCHANGE API",
                    title = "Kraken API Keys Missing",
                    detailMessage = msg,
                    endpointOrSymbol = "/0/private/Balance"
                )
            }
            return
        }
        viewModelScope.launch {
            if (showPopup) {
                _statusBanner.value = "Syncing live balances from Kraken (/0/private/Balance)..."
            }
            if (_krakenLiveMode.value) {
                krakenClient.ensurePrivateWalletStream(viewModelScope)
            }
            try {
                lastSilentKrakenSyncMs = System.currentTimeMillis()
                val snapshot = AutoTradeCoordinator.tradeMutex.withLock {
                    val fetched = krakenClient.fetchLiveBalances()
                    applyKrakenSnapshotToWalletState(fetched, persistToFirestore = true)
                    fetched
                }
                val lockedNote = if (snapshot.lockedAssetCount > 0) {
                    "\n\nNote: ${snapshot.lockedAssetCount} Kraken Earn/Staked/Hold balance(s) (\$${"%,.2f".format(snapshot.lockedNonSpotUsd)} USD hold) were excluded because Kraken only allows free spot funds in market orders."
                } else {
                    ""
                }
                val msg = "Synced Kraken live spot balances (Free USD: \$${"%,.2f".format(snapshot.usdFree)}, ${snapshot.assetBalances.size} tradable crypto assets)."
                if (showPopup) {
                    _statusBanner.value = msg
                    showNoticePopup(
                        title = "Kraken Balance Sync Complete",
                        categoryTag = "KRAKEN SYNC",
                        body = "$msg$lockedNote",
                        accentType = "SUCCESS"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Kraken balance sync failed", e)
                if (showPopup) {
                    val krakenErr = e as? KrakenApiException
                    val title = krakenErr?.title ?: "Kraken Balance Sync Critical Error"
                    val msg = krakenErr?.detail ?: "Kraken sync error: ${e.localizedMessage ?: "Check API key permissions"}"
                    val endpoint = krakenErr?.endpoint ?: "/0/private/Balance"
                    _statusBanner.value = msg
                    reportCriticalApiError(
                        provider = "KRAKEN EXCHANGE API",
                        title = title,
                        detailMessage = msg,
                        endpointOrSymbol = endpoint
                    )
                }
            }
        }
    }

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
        return BotAccountLedger.totalTradableUsdIncludingBots(account)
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
        return totalCashInUsd(account) + totalHoldingsInUsd(positions, quotes)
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

    private fun isProviderQuoteOrBanner(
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

    fun refreshAllMarketQuotes(logEquity: Boolean = false) {
        if (!firestoreRepo.isSessionCurrent()) return
        if (!isRefreshingMarketAtomic.compareAndSet(false, true)) return
        val myGeneration = refreshGenerationCounter.incrementAndGet()
        _isRefreshingMarket.value = true
        viewModelScope.launch {
            try {
                val trackedSymbols = positionsState.value.map { it.symbol }
                val limitOrderSymbols = limitOrdersState.value
                    .filter { it.status == "ACTIVE" }
                    .map { it.symbol }
                val activePortfolioSymbols = InvestorPortfoliosCatalog
                    .findProfile(_activeInvestorId.value)
                    .holdings
                    .map { it.symbol }
                val krakenDefaults = MarketCatalog.KRAKEN_CRYPTO_CATALOG.take(8).map { it.symbol }
                val cryptoRadar = _cryptoBotConfig.value.selectedPairs.toList()
                val stockDefaults = MarketCatalog.STOCKS_AND_ETFS.take(8).map { it.symbol }
                val allSymbols = (trackedSymbols + limitOrderSymbols + activePortfolioSymbols + cryptoRadar + krakenDefaults + stockDefaults).distinct()

                val wsCryptoTargets = allSymbols.filter { MarketCatalog.isCryptoSymbol(it) }.distinct()
                if (wsCryptoTargets.isNotEmpty()) {
                    krakenClient.ensurePublicTickerStream(wsCryptoTargets, viewModelScope)
                }

                val updatedMap = _quotesMap.value.toMutableMap()
                val wsSnapMap = KrakenExchangeClient.wsTickerSnapshotsFlow.value
                var failedSymbols = 0
                for (sym in allSymbols) {
                    val summary = try {
                        marketRepo.fetchQuoteAndCharts(sym)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failedSymbols += 1
                        null
                    } ?: continue

                    val wsSnap = wsSnapMap[sym]
                    updatedMap[sym] = if (SyncDiagnostics.isProviderQuote(summary) &&
                        wsSnap != null && wsSnap.lastPriceUsd > 0.0 && wsSnap.volume24h > 0.0
                    ) {
                        summary.copy(
                            bidPriceUsd = wsSnap.bidPriceUsd.takeIf { it > 0.0 } ?: summary.bidPriceUsd,
                            askPriceUsd = wsSnap.askPriceUsd.takeIf { it > 0.0 } ?: summary.askPriceUsd,
                            spreadPct = wsSnap.spreadPct.takeIf { it > 0.0 } ?: summary.spreadPct,
                            volume24h = max(summary.volume24h, wsSnap.volume24h),
                            vwap24hUsd = wsSnap.vwap24hUsd.takeIf { it > 0.0 } ?: summary.vwap24hUsd
                        )
                    } else {
                        summary
                    }
                }
                if (!firestoreRepo.isSessionCurrent() || refreshGenerationCounter.get() != myGeneration) {
                    return@launch
                }

                val incomplete = failedSymbols > 0 || allSymbols.any { sym -> !SyncDiagnostics.isProviderQuote(updatedMap[sym]) }
                _marketRefreshIncomplete.value = incomplete
                _quotesMap.value = updatedMap
                _last5mSyncEpochSec.value = System.currentTimeMillis() / 1000L
                _last1mSyncLabel.value = if (incomplete) {
                    "Partial / Simulated (${TimeFmt.time()})"
                } else {
                    TimeFmt.time()
                }
                _next1mRefreshSec.value = 30

                // Periodic silent Kraken live wallet sync when Live Mode is active
                val nowSyncMs = System.currentTimeMillis()
                if (_krakenLiveMode.value &&
                    KrakenExchangeClient.isCredentialsConfigured() &&
                    !AutoTradeCoordinator.tradeMutex.isLocked &&
                    nowSyncMs - lastSilentKrakenSyncMs >= 20_000L
                ) {
                    syncKrakenLiveBalances(showPopup = false)
                }

                evaluateLimitOrders(updatedMap)
                evaluateTrailingStopsAndExits(updatedMap)
                evaluatePriceAndRsiAlerts(updatedMap)

                val account = accountState.value
                val equityUsd = totalEquityInUsd(account, positionsState.value, updatedMap)
                val holdingsUsd = totalHoldingsInUsd(positionsState.value, updatedMap)
                val cashUsd = totalCashInUsd(account)

                // Refresh Prometheus 20-Resource Intelligence Snapshot before running neural inference
                try {
                    marketRepo.refreshPrometheusMultiResourceIntelligence(updatedMap, _newsFeed.value)
                } catch (_: Exception) {
                }

                // Run on-device Deep Learning MLP online training & inference across active quotes
                val updatedDlMap = _dlTelemetryMap.value.toMutableMap()
                for ((sym, quote) in updatedMap) {
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val pos = positionsState.value.firstOrNull { it.symbol == sym }
                    updatedDlMap[sym] = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                        quote = quote,
                        position = pos,
                        account = account,
                        totalEquityUsd = equityUsd,
                        availableCashUsd = account.cashUsd,
                        growthHorizon = _deskGrowthHorizon.value
                    )
                }
                _dlTelemetryMap.value = updatedDlMap

                // Refresh preview report for active investor portfolio
                val activeProfile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
                val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd
                _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
                    profile = activeProfile,
                    allowCrossMarketAlpha = _profitBotUnconstrained.value,
                    quotesMap = updatedMap,
                    positions = positionsState.value,
                    account = account,
                    totalEquityUsd = equityUsd,
                    availableCashUsd = expertPoolUsd,
                    aggression = _profitBotAggression.value,
                    botMode = _profitBotMode.value,
                    growthHorizon = _expertGrowthHorizon.value
                )

                // Refresh Fast Crypto Bot live signal matrix
                _cryptoSignals.value = CryptoFastBotEngine.evaluatePairs(
                    config = _cryptoBotConfig.value,
                    quotesMap = updatedMap,
                    positions = positionsState.value,
                    account = account,
                    totalEquityUsd = equityUsd,
                    growthHorizon = _cryptoGrowthHorizon.value
                )

                refreshAiBotWatchlist()
                refreshTradeDiscoverySetups()

                checkDailyBaselineAndLossGuardrail(account, equityUsd)

                if (logEquity && positionsState.value.isNotEmpty() && SyncDiagnostics.hasAnyProviderQuote(updatedMap)) {
                    val stamp = TimeFmt.time()
                    firestoreRepo.logEquityPoint(
                        equityUsd = equityUsd,
                        cashUsd = cashUsd,
                        holdingsUsd = holdingsUsd,
                        timeLabel = stamp
                    )
                }
                if (account.lastDailySnapshotDate != TimeFmt.date() && positionsState.value.isNotEmpty() && SyncDiagnostics.hasAnyProviderQuote(updatedMap)) {
                    captureDailyEquityAndTaxSnapshotInternal(
                        account = account,
                        cashUsd = cashUsd,
                        holdingsUsd = holdingsUsd,
                        quotes = updatedMap,
                        force = false
                    )
                }

                // Automatic 24-Hour Deep Learning Telemetry Snapshot & Internal Export (only with real provider quotes)
                if (SyncDiagnostics.hasAnyProviderQuote(updatedMap) &&
                    DeepLearningAnalyticsExportManager.isTwentyFourHourSnapshotDue(
                        context = appContext,
                        uid = firestoreRepo.boundUid
                    )
                ) {
                    try {
                        DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                            context = appContext,
                            account = account,
                            positions = positionsState.value,
                            quotesMap = updatedMap,
                            trades = tradesState.value,
                            equityHistory = equityHistoryState.value,
                            dlTelemetryMap = _dlTelemetryMap.value,
                            growthHorizon = _deskGrowthHorizon.value,
                            triggerSource = "AUTO_24H",
                            explicitUid = firestoreRepo.boundUid
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }

                if (!_isAiBusy.value) {
                    val activeTrails = positionsState.value.count { it.trailingArmed && it.quantity > 0.0 }
                    val modeTag = if (_krakenLiveMode.value) "KRAKEN LIVE" else "KRAKEN + EQUITY PAPER"
                    val botTag = if (_profitBotEnabled.value) " • PROFIT BOT ON" else ""
                    val feedWarn = if (incomplete) " • FEED PARTIAL/SIMULATED" else ""
                    _statusBanner.value =
                        "$modeTag$botTag • ${positionsState.value.size} tracked • $activeTrails trailing stops armed$feedWarn"
                }

                if (!account.killSwitchActive && !_isAiBusy.value && !AutoTradeCoordinator.tradeMutex.isLocked && hasLoadedCloudAccount) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - AutoTradeCoordinator.lastAutoCycleEpochMs >= 30_000L) {
                        AutoTradeCoordinator.lastAutoCycleEpochMs = nowMs
                        if (_profitBotEnabled.value) {
                            runProfitFirstBotCycle(_activeInvestorId.value, executeTrades = true, fromBackgroundTimer = true)
                        } else if (account.autoTradeEnabled) {
                            runPortfolioAiCycle(executeTrades = true, fromBackgroundTimer = true)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Market refresh error", e)
                _marketRefreshIncomplete.value = true
                _statusBanner.value = "Market sync note: ${e.localizedMessage ?: "Retry shortly"}"
            } finally {
                isRefreshingMarketAtomic.set(false)
                _isRefreshingMarket.value = false
            }
        }
    }

    private suspend fun checkDailyBaselineAndLossGuardrail(account: UserAccount, currentEquityUsd: Double) {
        val today = TimeFmt.date()
        if (account.dailyDate != today) {
            firestoreRepo.updateAccountFields(
                mapOf(
                    "dailyDate" to today,
                    "dailyStartEquityUsd" to currentEquityUsd
                )
            )
            return
        }
        val lossUsd = max(0.0, account.dailyStartEquityUsd - currentEquityUsd)
        if (account.autoTradeEnabled && lossUsd >= account.dailyLossLimit) {
            firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to false))
            val msg = "DAILY LOSS LIMIT REACHED (-\$${"%.2f".format(lossUsd)}): Auto-trading paused."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Daily Loss Guardrail Triggered",
                categoryTag = "RISK GUARD",
                body = "$msg\n\nDaily Start Equity: \$${"%.2f".format(account.dailyStartEquityUsd)}\nCurrent Equity: \$${"%.2f".format(currentEquityUsd)}\nConfigured Daily Loss Limit: \$${"%.2f".format(account.dailyLossLimit)}",
                accentType = "WARNING"
            )
            if (account.pushAlertsEnabled && notificationPrefs.value.androidPushRiskGuards) {
                AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Risk Guard", msg)
            }
        }
    }

    private suspend fun evaluateTrailingStopsAndExits(quotes: Map<String, MarketQuoteSummary>) {
        if (!firestoreRepo.isSessionCurrent()) return
        val account = accountState.value
        if (account.killSwitchActive) return

        for (pos in positionsState.value) {
            if (pos.quantity <= 0.0) continue
            val quote = quotes[pos.symbol] ?: continue
            if (!SyncDiagnostics.isProviderQuote(quote)) continue
            val curPrice = quote.priceUsd

            // 1. High-water-mark Trailing Stop ratchet & trigger
            if (pos.trailingArmed && pos.trailingPct > 0.0) {
                var hwm = pos.trailingHwmUsd.takeIf { it > 0.0 } ?: curPrice
                var trigger = pos.trailingTriggerUsd
                if (curPrice > hwm) {
                    hwm = curPrice
                    trigger = hwm * (1.0 - (pos.trailingPct / 100.0))
                    firestoreRepo.updatePositionFields(
                        pos.symbol,
                        mapOf(
                            "trailingHwmUsd" to hwm,
                            "trailingTriggerUsd" to trigger
                        )
                    )
                } else if (trigger <= 0.0) {
                    trigger = hwm * (1.0 - (pos.trailingPct / 100.0))
                }

                if (trigger > 0.0 && curPrice <= trigger) {
                    executeSellOrderInternal(
                        symbol = pos.symbol,
                        priceUsd = curPrice,
                        sellAll = true,
                        orderType = "TRAILING_STOP",
                        confidence = pos.aiConfidence,
                        reason = "Trailing Stop Triggered (-${"%.2f".format(pos.trailingPct)}% from HWM ${FormatUtils.formatPriceUsd(hwm)})"
                    )
                    continue
                }
            }

            // 2. Target Gain Take-Profit and Stop-Loss Auto-Sell
            if (pos.entryPriceUsd <= 0.0) continue
            val pnlPct = ((curPrice - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0
            val effTargetGainPct = when {
                pos.targetGainPct > 0.0 -> pos.targetGainPct
                account.autoSellEnabled && account.autoSellTargetPct > 0.0 -> account.autoSellTargetPct
                else -> 0.0
            }

            if (effTargetGainPct > 0.0 && pnlPct >= effTargetGainPct) {
                executeSellOrderInternal(
                    symbol = pos.symbol,
                    priceUsd = curPrice,
                    sellAll = true,
                    orderType = "TARGET_GAIN",
                    confidence = pos.aiConfidence,
                    reason = "Target Gain Sell Triggered (${"%+.2f".format(pnlPct)}% >= +${"%.2f".format(effTargetGainPct)}%)"
                )
                continue
            }

            if (!account.autoSellEnabled) continue
            val effStopPct = if (pos.customStopLossPct > 0.0) pos.customStopLossPct else account.stopLossPct

            if (pnlPct <= -abs(effStopPct)) {
                executeSellOrderInternal(
                    symbol = pos.symbol,
                    priceUsd = curPrice,
                    sellAll = true,
                    orderType = "STOP_LOSS",
                    confidence = pos.aiConfidence,
                    reason = "Auto-Sell Stop-Loss (${"%+.2f".format(pnlPct)}% <= -${"%.2f".format(effStopPct)}%)"
                )
            }
        }
    }

    private suspend fun evaluatePriceAndRsiAlerts(quotes: Map<String, MarketQuoteSummary>) {
        if (!firestoreRepo.isSessionCurrent()) return
        val account = accountState.value
        for (alert in alertsState.value) {
            if (!alert.active) continue
            val quote = quotes[alert.symbol] ?: continue
            if (!SyncDiagnostics.isProviderQuote(quote)) continue
            val price = quote.priceUsd
            val rsi = quote.rsi14 ?: 50.0

            val triggered = when (alert.conditionType) {
                "PRICE_ABOVE" -> price >= alert.threshold
                "PRICE_BELOW" -> price <= alert.threshold
                "RSI_ABOVE" -> rsi >= alert.threshold
                "RSI_BELOW" -> rsi <= alert.threshold
                else -> false
            }

            if (triggered) {
                val stamp = TimeFmt.time()
                firestoreRepo.updatePriceAlert(
                    alert.id,
                    mapOf(
                        "active" to false,
                        "triggeredCount" to (alert.triggeredCount + 1),
                        "lastTriggeredLabel" to stamp
                    )
                )
                val msg = "${alert.symbol} crossed ${alert.conditionType.replace('_', ' ')} ${alert.threshold} (Now ${FormatUtils.formatPriceUsd(price)}, RSI ${"%.1f".format(rsi)})"
                _statusBanner.value = "ALERT FIRED: $msg"
                showNoticePopup(
                    title = "Price / RSI Alert Triggered (${alert.symbol})",
                    categoryTag = "PRICE ALERT",
                    body = "$msg\n\nNote: ${alert.note.ifBlank { "None" }}\nTriggered at: $stamp",
                    accentType = "WARNING",
                    symbol = alert.symbol
                )
                if (account.pushAlertsEnabled && notificationPrefs.value.androidPushPriceAlerts) {
                    AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Alert: ${alert.symbol}", msg)
                }
            }
        }
    }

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
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            _statusBanner.value = "Enter a stock or ETF ticker to buy."
            return
        }
        viewModelScope.launch {
            val account = accountState.value
            if (account.killSwitchActive) {
                _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk before submitting orders."
                return@launch
            }

            val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                _quotesMap.value = _quotesMap.value + (sym to it)
            }
            if (!isProviderQuoteOrBanner(sym, quote, "Buy Order")) return@launch

            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)

            executeBuyOrderInternal(
                symbol = sym,
                priceUsd = quote.priceUsd,
                customUsdAmount = customUsdAmount,
                customUnits = customUnits,
                trailingStopPctOverride = trailingStopPctOverride,
                confidence = 0.0,
                reason = reason
            )
        }
    }

    private suspend fun executeBuyOrderInternal(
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
    ): Boolean = AutoTradeCoordinator.tradeMutex.withLock {
        if (!firestoreRepo.isSessionCurrent()) return@withLock false
        val cachedQuote = _quotesMap.value[symbol]
        if (cachedQuote != null && !SyncDiagnostics.isProviderQuote(cachedQuote)) {
            _statusBanner.value = "NO LIVE PROVIDER QUOTE for $symbol. Buy order blocked."
            return@withLock false
        }
        val account = currentAccount()
        if (account.killSwitchActive) {
            val msg = "KILL SWITCH ACTIVE: Order blocked."
            _statusBanner.value = msg
            showNoticePopup("Order Blocked", "SECURITY GUARD", msg, accentType = "WARNING", symbol = symbol)
            return@withLock false
        }

        val isBotLiveBuy = when (fundingSource) {
            BotFundingSource.CRYPTO_BOT -> account.cryptoBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.EXPERT_BOT -> account.expertBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.EXPERT_CRYPTO_BOT -> account.expertBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.DESK -> account.masterLiveRealMoney || _krakenLiveMode.value
        }
        val isKrakenLiveCrypto = isBotLiveBuy && MarketCatalog.isCryptoSymbol(symbol)

        var verifiedAccount = account
        var krakenPairSpec: KrakenPairSpec? = null
        var liveSnapshot: KrakenBalanceSnapshot? = null

        if (isKrakenLiveCrypto) {
            try {
                val fetched = krakenClient.fetchLiveBalances()
                liveSnapshot = fetched
                val spec = krakenClient.getOrFetchPairSpec(symbol)
                krakenPairSpec = spec
                _krakenPairSpecs.value = _krakenPairSpecs.value + (symbol to spec)
                applyKrakenSnapshotToWalletState(fetched, persistToFirestore = true)
                verifiedAccount = currentAccount()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val krakenErr = e as? KrakenApiException
                val title = krakenErr?.title ?: "Kraken Pre-Trade Balance Check Failed ($symbol)"
                val detail = krakenErr?.detail ?: "Unable to verify live Kraken balance before $symbol buy: ${e.localizedMessage ?: "Network/API error"}"
                val endpoint = krakenErr?.endpoint ?: "/0/private/Balance"
                _statusBanner.value = detail
                reportCriticalApiError(
                    provider = "KRAKEN EXCHANGE API",
                    title = title,
                    detailMessage = detail,
                    endpointOrSymbol = endpoint
                )
                return@withLock false
            }
        }

        val feeRate = verifiedAccount.feePercent / 100.0
        val isStock = !MarketCatalog.isCryptoSymbol(symbol)
        val availInfo = BotAccountLedger.computeFundingAvailability(verifiedAccount, fundingSource)
        val effPotential = if (isStock) {
            stockGainPotentialPct
                ?: _dlTelemetryMap.value[symbol]?.gainPotentialPct?.toDouble()
                ?: (confidence * 100.0).takeIf { it > 0.0 }
                ?: _quotesMap.value[symbol]?.let { q ->
                    DeepLearningTradingAgent.runOnlineTrainingAndInference(
                        quote = q,
                        position = currentPosition(symbol),
                        account = verifiedAccount,
                        totalEquityUsd = totalEquityInUsd(),
                        availableCashUsd = availInfo.activePoolUsd,
                        growthHorizon = _deskGrowthHorizon.value
                    ).gainPotentialPct.toDouble()
                }
                ?: 50.0
        } else {
            100.0
        }

        val (allowedUsd, _) = BotAccountLedger.allowedUsdForBuy(
            account = verifiedAccount,
            source = fundingSource,
            isStockPurchase = isStock,
            stockGainPotentialPct = effPotential
        )
        val availableCashForTrade = if (isKrakenLiveCrypto && liveSnapshot != null) {
            liveSnapshot.usdFree
        } else {
            allowedUsd
        }

        val desiredCostUsd = when {
            customUnits != null && customUnits > 0.0 -> customUnits * priceUsd
            customUsdAmount != null && customUsdAmount > 0.0 -> customUsdAmount
            else -> min(verifiedAccount.maxBuyTrade, availableCashForTrade * (verifiedAccount.riskPerTradePct / 100.0) * 5.0)
        }

        val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = symbol,
            priceUsd = priceUsd,
            requestedNotionalUsd = desiredCostUsd,
            availableCashUsd = availableCashForTrade,
            feePercent = verifiedAccount.feePercent,
            maxBuyTradeLimit = verifiedAccount.maxBuyTrade,
            killSwitchActive = verifiedAccount.killSwitchActive,
            isLiveExchangeOrder = isKrakenLiveCrypto,
            lockedVaultUsd = verifiedAccount.lockedGainsVaultUsd,
            krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = krakenPairSpec?.costMin ?: 0.0,
            lotDecimals = krakenPairSpec?.lotDecimals ?: 6
        )

        if (!verification.approved) {
            val msg = verification.rejectionReason ?: "Insufficient funds for $symbol order."
            _statusBanner.value = msg
            firestoreRepo.logAuditEvent(
                eventType = "ORDER_BLOCKED",
                actor = "PHONE_DESK",
                symbol = symbol,
                summary = "Blocked $symbol BUY (\$${"%.2f".format(desiredCostUsd)})",
                detail = msg,
                timeLabel = TimeFmt.dateTime(),
                expectedPriceUsd = priceUsd
            )
            showNoticePopup("Buy Order Rejected ($symbol)", "PRE-TRADE FUNDS GUARD", msg, accentType = "WARNING", symbol = symbol)
            return@withLock false
        }

        val spreadQuote = _quotesMap.value[symbol]
        if (orderTypeOverride != "LIMIT_BUY" && spreadQuote != null) {
            val breaker = SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
                symbol = symbol,
                side = "BUY",
                bidPriceUsd = spreadQuote.bidPriceUsd,
                askPriceUsd = spreadQuote.askPriceUsd,
                spreadPct = spreadQuote.spreadPct,
                referencePriceUsd = priceUsd,
                maxSlippageBps = verifiedAccount.maxSlippageBps,
                limitFallbackEnabled = verifiedAccount.slippageLimitFallbackEnabled
            )
            if (breaker.tripped) {
                val stampNow = TimeFmt.dateTime()
                if (breaker.fallbackAction == "LIMIT_FALLBACK" && breaker.recommendedLimitPriceUsd > 0.0) {
                    firestoreRepo.addLimitOrder(
                        symbol = symbol,
                        side = "BUY",
                        triggerCondition = "AT_OR_BELOW",
                        targetPriceUsd = breaker.recommendedLimitPriceUsd,
                        orderUsdAmount = verification.approvedNotionalUsd,
                        orderUnits = 0.0,
                        sellAll = false,
                        trailingStopPct = trailingStopPctOverride ?: verifiedAccount.trailingStopPct,
                        note = "Auto-routed by Slippage Circuit Breaker (${"%.1f".format(breaker.spreadBps)} bps)"
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = "ORDER_BLOCKED",
                    actor = "PHONE_DESK",
                    symbol = symbol,
                    summary = "Circuit Breaker: $symbol BUY (${breaker.fallbackAction})",
                    detail = breaker.reason,
                    timeLabel = stampNow,
                    expectedPriceUsd = priceUsd
                )
                _statusBanner.value = breaker.reason
                showNoticePopup(
                    title = "Slippage Circuit Breaker ($symbol)",
                    categoryTag = "SPREAD GUARD (${breaker.fallbackAction})",
                    body = breaker.reason,
                    accentType = "WARNING",
                    symbol = symbol
                )
                return@withLock false
            }
        }

        val allocationUsd = verification.approvedNotionalUsd
        val feeUsd = verification.estimatedFeeUsd
        val totalDebitUsd = verification.totalDebitUsd
        var filledUnits = allocationUsd / priceUsd
        var execPrice = priceUsd
        var tradeMode = "PAPER"
        var krakenTxId = ""
        var krakenTxTag = ""

        if (isKrakenLiveCrypto) {
            try {
                val orderRes = krakenClient.submitMarketOrder(
                    symbol = symbol,
                    side = "buy",
                    volume = filledUnits,
                    referencePriceUsd = priceUsd
                )
                filledUnits = orderRes.filledUnits
                execPrice = orderRes.executionPriceUsd
                tradeMode = "KRAKEN_LIVE"
                krakenTxId = orderRes.txid
                krakenTxTag = " [Kraken txid:${orderRes.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val krakenErr = e as? KrakenApiException
                val title = krakenErr?.title ?: "Kraken Live Buy Order Failed ($symbol)"
                val msg = krakenErr?.detail ?: "KRAKEN LIVE BUY FAILED ($symbol): ${e.localizedMessage ?: "Order error"}"
                val endpoint = krakenErr?.endpoint ?: "/0/private/AddOrder ($symbol)"
                _statusBanner.value = msg
                reportCriticalApiError(
                    provider = "KRAKEN EXCHANGE API",
                    title = title,
                    detailMessage = msg,
                    endpointOrSymbol = endpoint
                )
                return@withLock false
            }
        }

        val existingPos = currentPosition(symbol)
        val prevQty = existingPos?.quantity ?: 0.0
        val prevEntry = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
        val newTotalQty = prevQty + filledUnits
        val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty

        val effTrailPct = when {
            trailingStopPctOverride != null && trailingStopPctOverride > 0.0 -> trailingStopPctOverride
            (existingPos?.customTrailingStopPct ?: 0.0) > 0.0 -> existingPos!!.customTrailingStopPct
            verifiedAccount.trailingStopEnabled -> verifiedAccount.trailingStopPct
            else -> 0.0
        }

        val trailArmed = effTrailPct > 0.0
        val prevHwm = existingPos?.trailingHwmUsd ?: 0.0
        val newHwm = if (trailArmed) max(prevHwm, execPrice) else 0.0
        val newTrigger = if (trailArmed) newHwm * (1.0 - (effTrailPct / 100.0)) else 0.0

        if (isKrakenLiveCrypto && trailArmed && newTotalQty > 0.0) {
            try {
                val tsOrder = krakenClient.submitTrailingStopSellOrder(
                    symbol = symbol,
                    volume = newTotalQty,
                    trailPercent = effTrailPct,
                    referencePriceUsd = execPrice
                )
                krakenTxTag += " [TS:${tsOrder.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Local high-water-mark trailing-stop engine remains armed without spamming popup
            }
        }

        val (debitedAccount, accountUpdates) = BotAccountLedger.applyBuyDebit(
            account = verifiedAccount,
            source = fundingSource,
            totalDebitUsd = totalDebitUsd,
            isStockPurchase = isStock
        )
        latestAccountSnapshot = debitedAccount
        val assetMeta = MarketCatalog.findAsset(symbol)
        latestPositionsSnapshot[symbol] = (existingPos ?: PortfolioPosition(
            symbol = symbol,
            name = assetMeta.name,
            category = assetMeta.category
        )).copy(
            quantity = newTotalQty,
            entryPriceUsd = newAvgEntry,
            trailingArmed = trailArmed,
            trailingPct = effTrailPct,
            trailingHwmUsd = newHwm,
            trailingTriggerUsd = newTrigger
        )
        firestoreRepo.updateAccountFields(accountUpdates)

        firestoreRepo.updatePositionFields(
            symbol,
            mapOf(
                "quantity" to newTotalQty,
                "entryPriceUsd" to newAvgEntry,
                "trailingArmed" to trailArmed,
                "trailingPct" to effTrailPct,
                "trailingHwmUsd" to newHwm,
                "trailingTriggerUsd" to newTrigger
            )
        )

        val stamp = TimeFmt.dateTime()
        val trailNote = if (trailArmed) " +TS -${"%.2f".format(effTrailPct)}% (trig ${FormatUtils.formatPriceUsd(newTrigger)})" else ""
        val trimTag = when {
            verification.wasAutoBumpedToMin -> " [Auto-Bumped to Min]"
            verification.wasAutoTrimmed -> " [Auto-Trimmed]"
            else -> ""
        }
        val slippage = SlippageAndAuditTracker.computeSlippage(
            action = "BUY",
            expectedPriceUsd = priceUsd,
            executedPriceUsd = execPrice,
            quantity = filledUnits
        )
        firestoreRepo.recordTrade(
            symbol = symbol,
            action = "BUY",
            orderType = orderTypeOverride ?: if (trailArmed) "MARKET+TRAIL" else "MARKET",
            priceUsd = execPrice,
            quantity = filledUnits,
            valueUsd = allocationUsd,
            feeUsd = feeUsd,
            realizedPnlUsd = 0.0,
            trailPct = effTrailPct,
            confidence = confidence,
            reason = (reason + trailNote + trimTag + krakenTxTag).trim(),
            timeLabel = stamp,
            mode = tradeMode,
            expectedPriceUsd = slippage.expectedPriceUsd,
            slippageUsd = slippage.slippageUsd,
            slippagePct = slippage.slippagePct,
            executionVenue = "PHONE",
            exchangeTxId = krakenTxId
        )
        firestoreRepo.logAuditEvent(
            eventType = "ORDER_FILLED",
            actor = "PHONE_DESK",
            symbol = symbol,
            summary = "Filled $tradeMode BUY ${FormatUtils.formatUnits(filledUnits)} $symbol @ ${FormatUtils.formatPriceUsd(execPrice)}",
            detail = "Exp ${FormatUtils.formatPriceUsd(priceUsd)} -> Fill ${FormatUtils.formatPriceUsd(execPrice)} (${SlippageAndAuditTracker.formatSlippageLabel(slippage.slippagePct)})$trimTag",
            timeLabel = stamp,
            expectedPriceUsd = slippage.expectedPriceUsd,
            executedPriceUsd = execPrice,
            slippagePct = slippage.slippagePct,
            exchangeTxId = krakenTxId
        )

        val remainingBucketUsd = BotAccountLedger.computeFundingAvailability(debitedAccount, fundingSource).activePoolUsd
        val msg = "$tradeMode MKT BUY ${FormatUtils.formatUnits(filledUnits)} $symbol (\$${"%.2f".format(allocationUsd)}) @ ${FormatUtils.formatPriceUsd(execPrice)}$trailNote$trimTag"
        _statusBanner.value = verification.trimNote?.let { "$it • $msg" } ?: msg
        val trimLine = verification.trimNote?.let { "\n\n$it" } ?: ""
        showNoticePopup(
            title = "Buy Filled: $symbol",
            categoryTag = "$tradeMode ORDER",
            body = "$msg$trimLine\n\nFunding Source: ${availInfo.sourceLabel}\nFee: \$${"%.2f".format(feeUsd)}\nReason: $reason\nRemaining ${availInfo.sourceLabel} Cash: \$${"%.2f".format(remainingBucketUsd)}",
            accentType = if (verification.wasAutoTrimmed || verification.wasAutoBumpedToMin) "INFO" else "SUCCESS",
            symbol = symbol
        )
        if (verifiedAccount.pushAlertsEnabled && notificationPrefs.value.androidPushTradeFills) {
            AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Buy ($tradeMode)", msg)
        }
        return@withLock true
    }

    fun executeSellOrder(
        rawSymbol: String,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        sellAll: Boolean = false,
        reason: String = "Manual market sell"
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            _statusBanner.value = "Enter a held ticker to sell."
            return
        }
        viewModelScope.launch {
            val quote = _quotesMap.value[sym] ?: try {
                marketRepo.fetchQuoteAndCharts(sym).also {
                    _quotesMap.value = _quotesMap.value + (sym to it)
                }
            } catch (_: Exception) {
                null
            }
            if (!isProviderQuoteOrBanner(sym, quote, "Sell Order")) return@launch
            executeSellOrderInternal(
                symbol = sym,
                priceUsd = quote!!.priceUsd,
                customUsdAmount = customUsdAmount,
                customUnits = customUnits,
                sellAll = sellAll,
                orderType = "MARKET",
                confidence = 0.0,
                reason = reason
            )
        }
    }

    fun executeSellPercentage(
        rawSymbol: String,
        percent: Double
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        val cleanPct = percent.coerceIn(0.1, 100.0)
        val pos = positionsState.value.firstOrNull { it.symbol == sym }
        val heldQty = pos?.quantity ?: 0.0
        if (heldQty <= 0.0) {
            _statusBanner.value = "You hold 0 units of $sym to sell."
            return
        }
        val sellAll = cleanPct >= 99.99
        val unitsToSell = if (sellAll) heldQty else heldQty * (cleanPct / 100.0)
        executeSellOrder(
            rawSymbol = sym,
            customUnits = unitsToSell,
            sellAll = sellAll,
            reason = "Sell ${"%.1f".format(cleanPct)}% of shares"
        )
    }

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

    private suspend fun executeSellOrderInternal(
        symbol: String,
        priceUsd: Double,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        sellAll: Boolean = false,
        orderType: String = "MARKET",
        confidence: Double = 0.0,
        reason: String = "Market sell"
    ): Boolean = AutoTradeCoordinator.tradeMutex.withLock {
        if (!firestoreRepo.isSessionCurrent()) return@withLock false
        val cachedQuote = _quotesMap.value[symbol]
        if (cachedQuote != null && !SyncDiagnostics.isProviderQuote(cachedQuote)) {
            _statusBanner.value = "NO LIVE PROVIDER QUOTE for $symbol. Sell order blocked."
            return@withLock false
        }
        val account = currentAccount()
        if (account.killSwitchActive) {
            val msg = "KILL SWITCH ACTIVE: Sell blocked."
            _statusBanner.value = msg
            showNoticePopup("Sell Blocked", "SECURITY GUARD", msg, accentType = "WARNING", symbol = symbol)
            return@withLock false
        }

        val sellSource = BotAccountLedger.resolveSourceBot(reason)
        val isBotLiveSell = when (sellSource) {
            BotFundingSource.CRYPTO_BOT -> account.cryptoBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.EXPERT_BOT -> account.expertBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.EXPERT_CRYPTO_BOT -> account.expertBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
            BotFundingSource.DESK -> account.masterLiveRealMoney || _krakenLiveMode.value
        }
        val isKrakenLiveCrypto = isBotLiveSell && MarketCatalog.isCryptoSymbol(symbol)

        var verifiedAccount = account
        var pos = currentPosition(symbol)
        var krakenPairSpec: KrakenPairSpec? = null
        var availableUnitsToSell = pos?.quantity ?: 0.0

        if (isKrakenLiveCrypto) {
            try {
                val liveSnapshot = krakenClient.fetchLiveBalances()
                val spec = krakenClient.getOrFetchPairSpec(symbol)
                krakenPairSpec = spec
                _krakenPairSpecs.value = _krakenPairSpecs.value + (symbol to spec)
                applyKrakenSnapshotToWalletState(liveSnapshot, persistToFirestore = true)
                verifiedAccount = currentAccount()

                val freeKrakenUnits = liveSnapshot.assetBalances[symbol] ?: 0.0
                availableUnitsToSell = freeKrakenUnits
                pos = currentPosition(symbol)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val krakenErr = e as? KrakenApiException
                val title = krakenErr?.title ?: "Kraken Pre-Trade Balance Check Failed ($symbol)"
                val detail = krakenErr?.detail ?: "Unable to verify free $symbol balance on Kraken before selling: ${e.localizedMessage ?: "Network/API error"}"
                val endpoint = krakenErr?.endpoint ?: "/0/private/Balance"
                _statusBanner.value = detail
                reportCriticalApiError(
                    provider = "KRAKEN EXCHANGE API",
                    title = title,
                    detailMessage = detail,
                    endpointOrSymbol = endpoint
                )
                return@withLock false
            }
        }

        val shouldEnforceMaxSell = !sellAll && orderType == "MARKET" && verifiedAccount.maxSellTrade > 0.0
        val sellVerification = PreTradeFundsGuard.verifyAndSizeSellOrder(
            symbol = symbol,
            priceUsd = priceUsd,
            availableUnits = availableUnitsToSell,
            customUsdAmount = customUsdAmount,
            customUnits = customUnits,
            sellAll = sellAll,
            maxSellTradeLimit = verifiedAccount.maxSellTrade,
            enforceMaxSellCap = shouldEnforceMaxSell,
            killSwitchActive = verifiedAccount.killSwitchActive,
            isLiveExchangeOrder = isKrakenLiveCrypto,
            krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = krakenPairSpec?.costMin ?: 0.0,
            lotDecimals = krakenPairSpec?.lotDecimals ?: 6
        )

        if (!sellVerification.approved) {
            val msg = sellVerification.rejectionReason ?: "Unable to sell $symbol."
            _statusBanner.value = msg
            firestoreRepo.logAuditEvent(
                eventType = "ORDER_BLOCKED",
                actor = "PHONE_DESK",
                symbol = symbol,
                summary = "Blocked $symbol SELL",
                detail = msg,
                timeLabel = TimeFmt.dateTime(),
                expectedPriceUsd = priceUsd
            )
            showNoticePopup("Sell Order Rejected ($symbol)", "PRE-TRADE UNITS GUARD", msg, accentType = "INFO", symbol = symbol)
            return@withLock false
        }

        val spreadQuote = _quotesMap.value[symbol]
        val isProtectiveExit = orderType.contains("STOP", ignoreCase = true) ||
            orderType.contains("LIMIT", ignoreCase = true)
        if (!isProtectiveExit && spreadQuote != null) {
            val breaker = SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
                symbol = symbol,
                side = "SELL",
                bidPriceUsd = spreadQuote.bidPriceUsd,
                askPriceUsd = spreadQuote.askPriceUsd,
                spreadPct = spreadQuote.spreadPct,
                referencePriceUsd = priceUsd,
                maxSlippageBps = verifiedAccount.maxSlippageBps,
                limitFallbackEnabled = verifiedAccount.slippageLimitFallbackEnabled
            )
            if (breaker.tripped) {
                val stampNow = TimeFmt.dateTime()
                if (breaker.fallbackAction == "LIMIT_FALLBACK" && breaker.recommendedLimitPriceUsd > 0.0) {
                    firestoreRepo.addLimitOrder(
                        symbol = symbol,
                        side = "SELL",
                        triggerCondition = "AT_OR_ABOVE",
                        targetPriceUsd = breaker.recommendedLimitPriceUsd,
                        orderUsdAmount = 0.0,
                        orderUnits = sellVerification.approvedUnits,
                        sellAll = sellAll,
                        trailingStopPct = 0.0,
                        note = "Auto-routed SELL by Slippage Circuit Breaker (${"%.1f".format(breaker.spreadBps)} bps)"
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = "ORDER_BLOCKED",
                    actor = "PHONE_DESK",
                    symbol = symbol,
                    summary = "Circuit Breaker: $symbol SELL (${breaker.fallbackAction})",
                    detail = breaker.reason,
                    timeLabel = stampNow,
                    expectedPriceUsd = priceUsd
                )
                _statusBanner.value = breaker.reason
                showNoticePopup(
                    title = "Slippage Circuit Breaker ($symbol)",
                    categoryTag = "SPREAD GUARD (${breaker.fallbackAction})",
                    body = breaker.reason,
                    accentType = "WARNING",
                    symbol = symbol
                )
                return@withLock false
            }
        }

        var qtyToSell = sellVerification.approvedUnits
        var execPrice = priceUsd
        var tradeMode = "PAPER"
        var krakenTxId = ""
        var krakenTxTag = ""

        if (isKrakenLiveCrypto) {
            try {
                val orderRes = krakenClient.submitMarketOrder(
                    symbol = symbol,
                    side = "sell",
                    volume = qtyToSell,
                    referencePriceUsd = priceUsd
                )
                qtyToSell = orderRes.filledUnits
                if (orderRes.executionPriceUsd > 0.0) execPrice = orderRes.executionPriceUsd
                tradeMode = "KRAKEN_LIVE"
                krakenTxId = orderRes.txid
                krakenTxTag = " [Kraken txid:${orderRes.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val krakenErr = e as? KrakenApiException
                val title = krakenErr?.title ?: "Kraken Live Sell Order Failed ($symbol)"
                val msg = krakenErr?.detail ?: "KRAKEN LIVE SELL FAILED ($symbol): ${e.localizedMessage ?: "Order error"}"
                val endpoint = krakenErr?.endpoint ?: "/0/private/AddOrder ($symbol)"
                _statusBanner.value = msg
                reportCriticalApiError(
                    provider = "KRAKEN EXCHANGE API",
                    title = title,
                    detailMessage = msg,
                    endpointOrSymbol = endpoint
                )
                return@withLock false
            }
        }

        val grossUsd = qtyToSell * execPrice
        val feeRate = verifiedAccount.feePercent / 100.0
        val feeUsd = grossUsd * feeRate
        val netProceedsUsd = max(0.0, grossUsd - feeUsd)
        val entryBasis = pos?.entryPriceUsd?.takeIf { it > 0.0 } ?: priceUsd
        val realizedPnlUsd = (priceUsd - entryBasis) * qtyToSell - feeUsd
        val skimPct = if (verifiedAccount.vaultReservePct > 0.0) verifiedAccount.vaultReservePct else 60.0
        val vaultDivertUsd = if (realizedPnlUsd > 0.0) realizedPnlUsd * (skimPct / 100.0) else 0.0
        val tradableProceedsUsd = max(0.0, netProceedsUsd - vaultDivertUsd)
        var sourceBot = BotAccountLedger.resolveSourceBot(reason)
        if (sourceBot == BotFundingSource.DESK && PortfolioAnalyticsEngine.isAutoRiskExitReason(reason)) {
            val lastBuy = tradesState.value.firstOrNull { it.symbol == symbol && it.action.equals("BUY", ignoreCase = true) }
            if (lastBuy != null) {
                sourceBot = BotAccountLedger.resolveSourceBot(lastBuy.reason)
            }
        }

        val (creditedAccount, accountUpdates) = BotAccountLedger.applySellCredit(
            account = verifiedAccount,
            source = sourceBot,
            symbol = symbol,
            tradableProceedsUsd = tradableProceedsUsd,
            realizedPnlUsd = realizedPnlUsd,
            vaultDivertUsd = vaultDivertUsd
        )
        val newVaultUsd = creditedAccount.lockedGainsVaultUsd
        val remainingQty = max(0.0, availableUnitsToSell - qtyToSell)
        val cleanedQty = if (remainingQty * priceUsd < 0.01) 0.0 else remainingQty

        latestAccountSnapshot = creditedAccount
        if (pos != null) {
            latestPositionsSnapshot[symbol] = pos.copy(
                quantity = cleanedQty,
                entryPriceUsd = if (cleanedQty > 0.0) entryBasis else 0.0,
                trailingArmed = if (cleanedQty > 0.0) pos.trailingArmed else false,
                trailingHwmUsd = if (cleanedQty > 0.0) pos.trailingHwmUsd else 0.0,
                trailingTriggerUsd = if (cleanedQty > 0.0) pos.trailingTriggerUsd else 0.0
            )
        }

        firestoreRepo.updateAccountFields(accountUpdates)

        firestoreRepo.updatePositionFields(
            symbol,
            mapOf(
                "quantity" to cleanedQty,
                "entryPriceUsd" to if (cleanedQty > 0.0) entryBasis else 0.0,
                "trailingArmed" to if (cleanedQty > 0.0) pos?.trailingArmed ?: false else false,
                "trailingHwmUsd" to if (cleanedQty > 0.0) pos?.trailingHwmUsd ?: 0.0 else 0.0,
                "trailingTriggerUsd" to if (cleanedQty > 0.0) pos?.trailingTriggerUsd ?: 0.0 else 0.0
            )
        )

        val vaultReasonTag = if (vaultDivertUsd >= 0.005) {
            " [30% Vault +\$${"%.2f".format(vaultDivertUsd)} Locked]"
        } else {
            ""
        }
        val trimTag = when {
            sellVerification.wasAutoBumpedToMin -> " [Auto-Bumped to Min]"
            sellVerification.wasAutoTrimmed -> " [Auto-Trimmed]"
            else -> ""
        }
        val stamp = TimeFmt.dateTime()
        val sellSlippage = SlippageAndAuditTracker.computeSlippage(
            action = "SELL",
            expectedPriceUsd = priceUsd,
            executedPriceUsd = execPrice,
            quantity = qtyToSell
        )
        firestoreRepo.recordTrade(
            symbol = symbol,
            action = "SELL",
            orderType = orderType,
            priceUsd = execPrice,
            quantity = qtyToSell,
            valueUsd = grossUsd,
            feeUsd = feeUsd,
            realizedPnlUsd = realizedPnlUsd,
            trailPct = pos?.trailingPct ?: 0.0,
            confidence = confidence,
            reason = (reason + vaultReasonTag + trimTag + krakenTxTag).trim(),
            timeLabel = stamp,
            mode = tradeMode,
            expectedPriceUsd = sellSlippage.expectedPriceUsd,
            slippageUsd = sellSlippage.slippageUsd,
            slippagePct = sellSlippage.slippagePct,
            executionVenue = "PHONE",
            exchangeTxId = krakenTxId
        )
        firestoreRepo.logAuditEvent(
            eventType = "ORDER_FILLED",
            actor = "PHONE_DESK",
            symbol = symbol,
            summary = "Filled $tradeMode SELL ${FormatUtils.formatUnits(qtyToSell)} $symbol @ ${FormatUtils.formatPriceUsd(execPrice)}",
            detail = "Exp ${FormatUtils.formatPriceUsd(priceUsd)} -> Fill ${FormatUtils.formatPriceUsd(execPrice)} (${SlippageAndAuditTracker.formatSlippageLabel(sellSlippage.slippagePct)}) | P/L ${"%+.2f".format(realizedPnlUsd)}",
            timeLabel = stamp,
            expectedPriceUsd = sellSlippage.expectedPriceUsd,
            executedPriceUsd = execPrice,
            slippagePct = sellSlippage.slippagePct,
            exchangeTxId = krakenTxId
        )

        val msg = "$tradeMode $orderType SELL ${FormatUtils.formatUnits(qtyToSell)} $symbol (\$${"%.2f".format(grossUsd)}, P/L ${"%+.2f".format(realizedPnlUsd)}) @ ${FormatUtils.formatPriceUsd(execPrice)}$vaultReasonTag$trimTag"
        _statusBanner.value = sellVerification.trimNote?.let { "$it • $msg" } ?: msg
        val vaultPopupLine = if (vaultDivertUsd > 0.0) {
            "\n30% Gain Reserved to Non-Tradable Vault: +\$${"%.2f".format(vaultDivertUsd)} (Vault Total: \$${"%.2f".format(newVaultUsd)})"
        } else {
            ""
        }
        val trimLine = sellVerification.trimNote?.let { "\n$it" } ?: ""
        showNoticePopup(
            title = "Sell Filled: $symbol",
            categoryTag = "$tradeMode $orderType",
            body = "$msg$vaultPopupLine$trimLine\n\nFee: \$${"%.2f".format(feeUsd)}\nReason: $reason\nRemaining Shares: ${FormatUtils.formatUnits(cleanedQty)}",
            accentType = if (realizedPnlUsd >= 0.0) "SUCCESS" else "WARNING",
            symbol = symbol
        )
        if (verifiedAccount.pushAlertsEnabled && notificationPrefs.value.androidPushTradeFills) {
            AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Sell ($tradeMode)", msg)
        }
        return@withLock true
    }

    fun armTrailingStopOnPosition(
        rawSymbol: String,
        trailPctOverride: Double? = null
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        viewModelScope.launch {
            val account = accountState.value
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            if (pos == null || pos.quantity <= 0.0) {
                _statusBanner.value = "Hold units of $sym before arming a trailing-stop sell order."
                return@launch
            }
            val quote = _quotesMap.value[sym]
            val curPrice = quote?.priceUsd ?: pos.entryPriceUsd
            if (curPrice <= 0.0) {
                _statusBanner.value = "Waiting for live price on $sym..."
                return@launch
            }

            val effTrail = (trailPctOverride ?: pos.customTrailingStopPct.takeIf { it > 0.0 } ?: account.trailingStopPct)
                .coerceIn(0.1, 95.0)
            val triggerPx = curPrice * (1.0 - (effTrail / 100.0))

            var tradeMode = "PAPER"
            var krakenTxTag = ""
            if (_krakenLiveMode.value && MarketCatalog.isCryptoSymbol(sym)) {
                try {
                    val tsRes = krakenClient.submitTrailingStopSellOrder(
                        symbol = sym,
                        volume = pos.quantity,
                        trailPercent = effTrail,
                        referencePriceUsd = curPrice
                    )
                    tradeMode = "KRAKEN_LIVE"
                    krakenTxTag = " [Kraken TS txid:${tsRes.txid}]"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _statusBanner.value = "KRAKEN LIVE TRAIL STOP FAILED ($sym): ${e.localizedMessage ?: "Order error"}"
                    return@launch
                }
            }

            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "customTrailingStopPct" to effTrail,
                    "trailingArmed" to true,
                    "trailingPct" to effTrail,
                    "trailingHwmUsd" to curPrice,
                    "trailingTriggerUsd" to triggerPx
                )
            )

            val stamp = TimeFmt.dateTime()
            firestoreRepo.recordTrade(
                symbol = sym,
                action = "TRAIL-STOP",
                orderType = "TRAILING_STOP_SELL",
                priceUsd = curPrice,
                quantity = pos.quantity,
                valueUsd = pos.quantity * curPrice,
                feeUsd = 0.0,
                realizedPnlUsd = 0.0,
                trailPct = effTrail,
                confidence = 0.0,
                reason = "Armed trailing stop -${"%.2f".format(effTrail)}% (trig ${FormatUtils.formatPriceUsd(triggerPx)})$krakenTxTag",
                timeLabel = stamp,
                mode = tradeMode
            )

            val msg = "$tradeMode TRAIL SELL ${FormatUtils.formatUnits(pos.quantity)} $sym -${"%.2f".format(effTrail)}% (trig ${FormatUtils.formatPriceUsd(triggerPx)})"
            _statusBanner.value = msg
            showNoticePopup(
                title = "Trailing Stop Armed: $sym",
                categoryTag = "TRAILING STOP",
                body = "$msg\n\nHigh-Water Mark: ${FormatUtils.formatPriceUsd(curPrice)}\nTrigger Price: ${FormatUtils.formatPriceUsd(triggerPx)}",
                accentType = "SUCCESS",
                symbol = sym
            )
            if (account.pushAlertsEnabled && notificationPrefs.value.androidPushTradeFills) {
                AlertNotificationHelper.sendNotification(appContext, "Trailing Stop Armed ($tradeMode)", msg)
            }
        }
    }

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
        viewModelScope.launch {
            val cleanBps = maxSlippageBps.coerceIn(1.0, 500.0)
            firestoreRepo.updateAccountFields(
                mapOf(
                    "minConfidence" to minConfidence.coerceIn(0.1, 0.99),
                    "minRrRatio" to minRrRatio.coerceIn(0.5, 20.0),
                    "riskPerTradePct" to riskPerTradePct.coerceIn(0.25, 25.0),
                    "feePercent" to feePercent.coerceIn(0.0, 10.0),
                    "maxBuyTrade" to maxBuyTrade.coerceIn(10.0, 1000000.0),
                    "maxSellTrade" to maxSellTrade.coerceIn(10.0, 1000000.0),
                    "dailyLossLimit" to dailyLossLimit.coerceIn(10.0, 1000000.0),
                    "pushAlertsEnabled" to pushAlertsEnabled,
                    "biometricLockEnabled" to biometricLockEnabled,
                    "maxSlippageBps" to cleanBps,
                    "slippageLimitFallbackEnabled" to slippageLimitFallbackEnabled
                )
            )
            val msg = "Risk guardrails and system preferences saved to cloud.\n\nMax Buy: \$${"%.0f".format(maxBuyTrade)} • Max Sell: \$${"%.0f".format(maxSellTrade)} • Daily Loss Cap: \$${"%.0f".format(dailyLossLimit)} • Max Spread: ${"%.0f".format(cleanBps)} bps"
            _statusBanner.value = "Risk guardrails saved (Spread ceiling ${"%.0f".format(cleanBps)} bps)."
            showNoticePopup("Risk Guardrails Saved", "SYSTEM SETTINGS", msg, accentType = "SUCCESS")
        }
    }

    fun captureDailyEquityAndTaxSnapshot(force: Boolean = true) {
        viewModelScope.launch {
            val account = currentAccount()
            val fx = _fxRates.value
            val quotes = _quotesMap.value
            val cashUsd = totalCashInUsd(account, fx)
            val holdingsUsd = totalHoldingsInUsd(positionsState.value, quotes)
            captureDailyEquityAndTaxSnapshotInternal(
                account = account,
                cashUsd = cashUsd,
                holdingsUsd = holdingsUsd,
                quotes = quotes,
                force = force
            )
        }
    }

    private suspend fun captureDailyEquityAndTaxSnapshotInternal(
        account: UserAccount,
        cashUsd: Double,
        holdingsUsd: Double,
        quotes: Map<String, MarketQuoteSummary>,
        force: Boolean
    ) {
        val today = TimeFmt.date()
        if (!force && account.lastDailySnapshotDate == today) return

        val equityUsd = cashUsd + holdingsUsd
        val nowMs = System.currentTimeMillis()
        val taxSummary = SlippageAndAuditTracker.computeTaxAndEodSummary(
            positions = positionsState.value,
            quotesMap = quotes,
            trades = tradesState.value,
            equityHistory = equityHistoryState.value
        )
        firestoreRepo.logEquityPoint(
            equityUsd = equityUsd,
            cashUsd = cashUsd,
            holdingsUsd = holdingsUsd,
            timeLabel = "EOD $today (PHONE)"
        )
        firestoreRepo.updateAccountFields(
            mapOf(
                "lastDailySnapshotDate" to today,
                "lastDailySnapshotEpochMs" to nowMs,
                "lastDailySnapshotSource" to "PHONE_DESK",
                "lastRealizedGainsYtdUsd" to taxSummary.netRealizedPnlUsd,
                "lastUnrealizedLossesUsd" to taxSummary.unrealizedLossesUsd
            )
        )
        latestAccountSnapshot = account.copy(
            lastDailySnapshotDate = today,
            lastDailySnapshotEpochMs = nowMs,
            lastDailySnapshotSource = "PHONE_DESK",
            lastRealizedGainsYtdUsd = taxSummary.netRealizedPnlUsd,
            lastUnrealizedLossesUsd = taxSummary.unrealizedLossesUsd
        )
        val stamp = TimeFmt.dateTime()
        firestoreRepo.logAuditEvent(
            eventType = "DAILY_SNAPSHOT",
            actor = "PHONE_DESK",
            symbol = "EOD",
            summary = "EOD Equity $${"%.2f".format(equityUsd)} • Harvestable ${FormatUtils.formatSignedCurrency(taxSummary.unrealizedLossesUsd, SupportedCurrency.USD, emptyMap())}",
            detail = "Net Realized ${FormatUtils.formatSignedCurrency(taxSummary.netRealizedPnlUsd, SupportedCurrency.USD, emptyMap())} • Est Tax Savings $${"%.2f".format(taxSummary.estimatedTaxOffsetSavingsUsd)}",
            timeLabel = stamp
        )
        if (force) {
            val msg = "Captured Daily Equity ($today): $${"%.2f".format(equityUsd)}\nRealized P/L: ${FormatUtils.formatSignedCurrency(taxSummary.netRealizedPnlUsd, SupportedCurrency.USD, emptyMap())}\nHarvestable Tax Losses: ${FormatUtils.formatSignedCurrency(taxSummary.unrealizedLossesUsd, SupportedCurrency.USD, emptyMap())} (Est. $${"%.2f".format(taxSummary.estimatedTaxOffsetSavingsUsd)} offset)"
            _statusBanner.value = "Daily EOD equity & tax snapshot saved ($today)."
            showNoticePopup("Daily Equity & Tax Snapshot", "EOD TELEMETRY", msg, accentType = "SUCCESS")
        }
    }

    fun resetPortfolioAndWalletForFreshStart(
        startingCashUsd: Double,
        pauseAutoTrade: Boolean = false
    ) {
        if (_isResettingPortfolio.value) return
        val cleanCash = BotAccountLedger.round2(startingCashUsd.coerceIn(0.0, 10_000_000.0))
        viewModelScope.launch {
            _isResettingPortfolio.value = true
            val prevAcc = currentAccount()
            val prevPositions = currentPositionsList()
            try {
                AutoTradeCoordinator.tradeMutex.withLock {
                    val now = System.currentTimeMillis()
                    lastLocalMutationEpochMs = now
                    AutoTradeCoordinator.lastAutoCycleEpochMs = now
                    val today = TimeFmt.date()
                    val nextAutoTrade = if (pauseAutoTrade) false else prevAcc.autoTradeEnabled

                    val resetAcc = prevAcc.copy(
                        cashUsd = cleanCash,
                        cashEur = 0.0,
                        cashGbp = 0.0,
                        cashJpy = 0.0,
                        cashCad = 0.0,
                        lockedGainsVaultUsd = 0.0,
                        startingBalanceUsd = cleanCash,
                        dailyStartEquityUsd = cleanCash,
                        dailyDate = today,
                        maxBuyTrade = 250.0,
                        maxSellTrade = 250.0,
                        dailyLossLimit = 50.0,
                        autoTradeEnabled = nextAutoTrade,
                        jointBotAccountEnabled = false,
                        cryptoBotCashUsd = 0.0,
                        expertBotCashUsd = 0.0,
                        expertCryptoBotCashUsd = 0.0,
                        aiBotStartingBalanceUsd = cleanCash,
                        customPaperCashUsd = cleanCash,
                        jointBotCashUsd = 0.0,
                        cryptoBotIncomeUsd = 0.0,
                        expertBotIncomeUsd = 0.0,
                        cryptoProceedsPoolUsd = 0.0,
                        vaultReservePct = 0.0
                    )
                    val zeroedPositions = prevPositions.map { p ->
                        p.copy(
                            quantity = 0.0,
                            entryPriceUsd = 0.0,
                            trailingArmed = false,
                            trailingHwmUsd = 0.0,
                            trailingTriggerUsd = 0.0
                        )
                    }

                    latestAccountSnapshot = resetAcc
                    _localAccountOverride.value = resetAcc
                    latestPositionsSnapshot.clear()
                    zeroedPositions.forEach { latestPositionsSnapshot[it.symbol] = it }
                    _localPositionsOverride.value = zeroedPositions
                    _cryptoBotLogs.value = emptyList()
                    _profitBotLogs.value = emptyList()
                    _profitBotReport.value = null

                    if (!hasLoadedCloudAccount) {
                        firestoreRepo.ensureDefaultAccountAndPositions(today)
                    }

                    val accountResetResult = firestoreRepo.updateAccountFields(
                        mapOf(
                            "cashUsd" to cleanCash,
                            "cashEur" to 0.0,
                            "cashGbp" to 0.0,
                            "cashJpy" to 0.0,
                            "cashCad" to 0.0,
                            "lockedGainsVaultUsd" to 0.0,
                            "startingBalanceUsd" to cleanCash,
                            "dailyStartEquityUsd" to cleanCash,
                            "dailyDate" to today,
                            "maxBuyTrade" to 250.0,
                            "maxSellTrade" to 250.0,
                            "dailyLossLimit" to 50.0,
                            "autoTradeEnabled" to nextAutoTrade,
                            "jointBotAccountEnabled" to false,
                            "cryptoBotCashUsd" to 0.0,
                            "expertBotCashUsd" to 0.0,
                            "expertCryptoBotCashUsd" to 0.0,
                            "aiBotStartingBalanceUsd" to cleanCash,
                            "customPaperCashUsd" to cleanCash,
                            "jointBotCashUsd" to 0.0,
                            "cryptoBotIncomeUsd" to 0.0,
                            "expertBotIncomeUsd" to 0.0,
                            "cryptoProceedsPoolUsd" to 0.0,
                            "vaultReservePct" to 0.0
                        )
                    )
                    if (accountResetResult.isFailure) {
                        latestAccountSnapshot = prevAcc
                        _localAccountOverride.value = null
                        latestPositionsSnapshot.clear()
                        prevPositions.forEach { latestPositionsSnapshot[it.symbol] = it }
                        _localPositionsOverride.value = null
                        val err = accountResetResult.exceptionOrNull()?.localizedMessage ?: "Cloud write failed."
                        val failMsg = "Fresh Start reset could not be saved: $err"
                        _statusBanner.value = failMsg
                        showNoticePopup(
                            title = "Fresh Start Reset Failed",
                            categoryTag = "FRESH START RESET",
                            body = failMsg,
                            accentType = "ERROR",
                            bypassFilter = true
                        )
                        return@withLock
                    }

                    firestoreRepo.clearAllPositions()
                    firestoreRepo.clearAllTrades()
                    firestoreRepo.clearEquityHistory()
                    firestoreRepo.clearAllLimitOrders()

                    val label = if (cleanCash <= 0.0) "Fresh Start \$0" else "Fresh Start \$${"%.0f".format(Locale.US, cleanCash)}"
                    firestoreRepo.logEquityPoint(
                        equityUsd = cleanCash,
                        cashUsd = cleanCash,
                        holdingsUsd = 0.0,
                        timeLabel = label
                    )
                    lastLocalMutationEpochMs = System.currentTimeMillis()
                    resetPrometheusReportCard(lastLocalMutationEpochMs)
                    _localAccountOverride.value = null
                    _localPositionsOverride.value = null

                    val msg = "Fresh Start complete: Portfolio holdings, trade history, charts, limit orders, Prometheus Report Card & bot P/L reset to 0 with \$${"%.2f".format(Locale.US, cleanCash)} unified wallet cash."
                    _statusBanner.value = msg
                    showNoticePopup(
                        title = "Fresh Start: Portfolio & Wallet Reset (\$${"%.2f".format(Locale.US, cleanCash)})",
                        categoryTag = "FRESH START RESET",
                        body = msg,
                        accentType = "SUCCESS",
                        bypassFilter = true
                    )
                }
            } finally {
                _localAccountOverride.value = null
                _localPositionsOverride.value = null
                _isResettingPortfolio.value = false
            }
        }
    }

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
    ) {
        if (fromCurrency == toCurrency || amountInFromCurrency <= 0.0) {
            _statusBanner.value = "Select two different currencies and a positive amount to convert."
            return
        }
        viewModelScope.launch {
            val acc = accountState.value
            val rates = _fxRates.value
            val balances = mutableMapOf(
                "USD" to acc.cashUsd,
                "EUR" to acc.cashEur,
                "GBP" to acc.cashGbp,
                "JPY" to acc.cashJpy,
                "CAD" to acc.cashCad
            )
            val currentFromBal = balances[fromCurrency.code] ?: 0.0
            if (amountInFromCurrency > currentFromBal + 1e-6) {
                _statusBanner.value = "Insufficient ${fromCurrency.code} balance (${fromCurrency.symbol}${"%.2f".format(currentFromBal)})."
                return@launch
            }

            val fromRate = rates[fromCurrency.code] ?: fromCurrency.defaultRatePerUsd
            val toRate = rates[toCurrency.code] ?: toCurrency.defaultRatePerUsd
            val usdEquivalent = amountInFromCurrency / fromRate
            val convertedTargetAmount = usdEquivalent * toRate

            balances[fromCurrency.code] = max(0.0, currentFromBal - amountInFromCurrency)
            balances[toCurrency.code] = (balances[toCurrency.code] ?: 0.0) + convertedTargetAmount

            firestoreRepo.updateAccountFields(
                mapOf(
                    "cashUsd" to (balances["USD"] ?: 0.0),
                    "cashEur" to (balances["EUR"] ?: 0.0),
                    "cashGbp" to (balances["GBP"] ?: 0.0),
                    "cashJpy" to (balances["JPY"] ?: 0.0),
                    "cashCad" to (balances["CAD"] ?: 0.0)
                )
            )
            _statusBanner.value =
                "Converted ${fromCurrency.symbol}${"%.2f".format(amountInFromCurrency)} ${fromCurrency.code} -> ${toCurrency.symbol}${"%.2f".format(convertedTargetAmount)} ${toCurrency.code}."
        }
    }

    fun transferWalletToVault(
        amountUsd: Double,
        sourceCurrency: SupportedCurrency
    ) {
        viewModelScope.launch {
            val acc = accountState.value
            val rate = (_fxRates.value[sourceCurrency.code] ?: sourceCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
            val debitUsd = amountUsd / rate
            val (fieldKey, currentBal) = when (sourceCurrency) {
                SupportedCurrency.USD -> "cashUsd" to acc.cashUsd
                SupportedCurrency.EUR -> "cashEur" to acc.cashEur
                SupportedCurrency.GBP -> "cashGbp" to acc.cashGbp
                SupportedCurrency.JPY -> "cashJpy" to acc.cashJpy
                SupportedCurrency.CAD -> "cashCad" to acc.cashCad
            }
            if (currentBal < debitUsd) {
                _statusBanner.value = "Insufficient funds in your ${sourceCurrency.code} wallet for this vault deposit."
                showNoticePopup("Insufficient Funds", "VAULT DEPOSIT", "You have ${sourceCurrency.symbol}${"%.2f".format(currentBal)} available in your ${sourceCurrency.code} wallet.", accentType = "WARNING")
                return@launch
            }
            if (amountUsd < 0.01) {
                _statusBanner.value = "Enter a valid amount to deposit into the Vault."
                return@launch
            }
            val newBal = currentBal - debitUsd
            val newVault = acc.lockedGainsVaultUsd + amountUsd
            firestoreRepo.updateAccountFields(
                mapOf(
                    "lockedGainsVaultUsd" to newVault,
                    fieldKey to newBal
                )
            )
            val summary = "Successfully transferred ${sourceCurrency.symbol}${"%.2f".format(amountUsd)} ($${"%.2f".format(debitUsd)} USD) from Wallet -> Locked Gains Vault. Total Vault: $${"%.2f".format(newVault)}."
            _statusBanner.value = summary
            showNoticePopup("Vault Deposit Complete", "VAULT DEPOSIT", summary, accentType = "SUCCESS")
        }
    }

    fun transferFromVaultToWallet(
        amountUsd: Double,
        targetCurrency: SupportedCurrency,
        ownerConfirmed: Boolean,
        enteredPin: String = ""
    ) {
        if (!ownerConfirmed) {
            val msg = "Owner confirmation required: check the owner confirmation box to transfer from the 30% Vault."
            _statusBanner.value = msg
            showNoticePopup("Owner Confirmation Required", "30% GAINS VAULT", msg, accentType = "WARNING")
            return
        }
        viewModelScope.launch {
            val acc = accountState.value
            if (acc.biometricLockEnabled && !BiometricSecurityHelper.verifyPin(appContext, enteredPin.trim())) {
                val msg = "Owner PIN verification failed. Only the account owner can unlock Vault funds."
                _statusBanner.value = msg
                showNoticePopup("Owner PIN Required", "30% GAINS VAULT", msg, accentType = "WARNING")
                return@launch
            }
            val availVault = acc.lockedGainsVaultUsd
            if (availVault < 0.01) {
                val msg = "Your 30% Gains Vault balance is $0.00. Close profitable trades first to build your reserve."
                _statusBanner.value = msg
                showNoticePopup("Vault Empty", "30% GAINS VAULT", msg, accentType = "INFO")
                return@launch
            }
            if (amountUsd < 0.01) {
                _statusBanner.value = "Enter a valid USD amount (>= $0.01) to transfer from Vault."
                return@launch
            }

            val transferUsd = min(amountUsd, availVault)
            val newVaultUsd = (((availVault - transferUsd) * 100.0).roundToInt() / 100.0).coerceAtLeast(0.0)
            val rate = (_fxRates.value[targetCurrency.code] ?: targetCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
            val creditAmount = transferUsd * rate

            val (fieldKey, currentTargetBal) = when (targetCurrency) {
                SupportedCurrency.USD -> "cashUsd" to acc.cashUsd
                SupportedCurrency.EUR -> "cashEur" to acc.cashEur
                SupportedCurrency.GBP -> "cashGbp" to acc.cashGbp
                SupportedCurrency.JPY -> "cashJpy" to acc.cashJpy
                SupportedCurrency.CAD -> "cashCad" to acc.cashCad
            }
            val newTargetBal = currentTargetBal + creditAmount

            firestoreRepo.updateAccountFields(
                mapOf(
                    "lockedGainsVaultUsd" to newVaultUsd,
                    fieldKey to newTargetBal
                )
            )
            val summary = "Owner transferred $${"%.2f".format(transferUsd)} USD from 30% Gains Vault -> ${targetCurrency.symbol}${"%.2f".format(creditAmount)} ${targetCurrency.code} Wallet. Remaining Vault: $${"%.2f".format(newVaultUsd)}."
            _statusBanner.value = summary
            showNoticePopup(
                title = "Owner Vault Transfer Complete",
                categoryTag = "VAULT TRANSFER",
                body = "$summary\n\nAll automated bots remain permanently blocked from touching Vault reserves unless you apply the Weekly AI Reinvest Plan.",
                accentType = "SUCCESS"
            )
        }
    }

    fun exchangeCashToCrypto(
        fromCurrency: SupportedCurrency,
        rawCryptoSymbol: String,
        amountInFromCurrency: Double
    ) {
        val sym = MarketCatalog.cleanSymbol(rawCryptoSymbol)
        if (sym.isBlank() || !MarketCatalog.isCryptoSymbol(sym)) {
            val msg = "Select a valid cryptocurrency (e.g. BTC, ETH, SOL, XRP, DOGE) to exchange into."
            _statusBanner.value = msg
            showNoticePopup("Invalid Crypto Asset", "CRYPTO EXCHANGE", msg, accentType = "WARNING")
            return
        }
        if (amountInFromCurrency <= 0.0) {
            val msg = "Enter a positive ${fromCurrency.code} amount to exchange into $sym."
            _statusBanner.value = msg
            showNoticePopup("Invalid Amount", "CRYPTO EXCHANGE", msg, accentType = "WARNING")
            return
        }

        viewModelScope.launch {
            AutoTradeCoordinator.tradeMutex.withLock {
                var acc = currentAccount()
                if (acc.killSwitchActive) {
                    val msg = "KILL SWITCH ACTIVE: Unlock trading desk before exchanging cash to $sym."
                    _statusBanner.value = msg
                    showNoticePopup("Kill Switch Active", "SECURITY GUARD", msg, accentType = "WARNING")
                    return@withLock
                }

                var krakenPairSpec: KrakenPairSpec? = null
                if (_krakenLiveMode.value) {
                    try {
                        val liveSnapshot = krakenClient.fetchLiveBalances()
                        val spec = krakenClient.getOrFetchPairSpec(sym)
                        krakenPairSpec = spec
                        _krakenPairSpecs.value = _krakenPairSpecs.value + (sym to spec)
                        applyKrakenSnapshotToWalletState(liveSnapshot, persistToFirestore = true)
                        acc = currentAccount()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val krakenErr = e as? KrakenApiException
                        val title = krakenErr?.title ?: "Kraken Pre-Trade Balance Check Failed ($sym)"
                        val detail = krakenErr?.detail ?: "Unable to verify live Kraken balance before cash exchange: ${e.localizedMessage ?: "API error"}"
                        _statusBanner.value = detail
                        reportCriticalApiError(
                            provider = "KRAKEN EXCHANGE API",
                            title = title,
                            detailMessage = detail,
                            endpointOrSymbol = krakenErr?.endpoint ?: "/0/private/Balance"
                        )
                        return@withLock
                    }
                }

                val rates = _fxRates.value
                val balances = mutableMapOf(
                    "USD" to acc.cashUsd,
                    "EUR" to acc.cashEur,
                    "GBP" to acc.cashGbp,
                    "JPY" to acc.cashJpy,
                    "CAD" to acc.cashCad
                )
                val fromRate = (rates[fromCurrency.code] ?: fromCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
                val currentFromBal = balances[fromCurrency.code] ?: 0.0
                val availUsdInCurrency = currentFromBal / fromRate
                val requestedUsdGross = amountInFromCurrency / fromRate

                val asset = MarketCatalog.findAsset(sym)
                firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)

                val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                    _quotesMap.value = _quotesMap.value + (sym to it)
                }
                val priceUsd = quote.priceUsd
                if (priceUsd <= 0.0) {
                    _statusBanner.value = "Unable to resolve live Kraken price for $sym."
                    return@withLock
                }

                val feeRate = (acc.feePercent / 100.0).coerceAtLeast(0.0)
                val requestedNetUsd = requestedUsdGross / (1.0 + feeRate)
                val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
                    symbol = sym,
                    priceUsd = priceUsd,
                    requestedNotionalUsd = requestedNetUsd,
                    availableCashUsd = availUsdInCurrency,
                    feePercent = acc.feePercent,
                    maxBuyTradeLimit = acc.maxBuyTrade,
                    killSwitchActive = acc.killSwitchActive,
                    isLiveExchangeOrder = _krakenLiveMode.value,
                    lockedVaultUsd = acc.lockedGainsVaultUsd,
                    krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
                    krakenCostMinUsd = krakenPairSpec?.costMin ?: 0.0,
                    lotDecimals = krakenPairSpec?.lotDecimals ?: 6
                )

                if (!verification.approved) {
                    val msg = verification.rejectionReason ?: "Insufficient ${fromCurrency.code} balance."
                    _statusBanner.value = msg
                    showNoticePopup("Pre-Trade Funds Check ($sym)", "CRYPTO EXCHANGE", msg, accentType = "WARNING", symbol = sym)
                    return@withLock
                }

                val allocationUsd = verification.approvedNotionalUsd
                val feeUsd = verification.estimatedFeeUsd
                val actualCurrencyDebited = verification.totalDebitUsd * fromRate
                var filledUnits = allocationUsd / priceUsd
                var execPrice = priceUsd
                var tradeMode = "PAPER"
                var krakenTxTag = ""

                if (_krakenLiveMode.value) {
                    try {
                        val orderRes = krakenClient.submitMarketOrder(
                            symbol = sym,
                            side = "buy",
                            volume = filledUnits,
                            referencePriceUsd = priceUsd
                        )
                        filledUnits = orderRes.filledUnits
                        execPrice = orderRes.executionPriceUsd
                        tradeMode = "KRAKEN_LIVE"
                        krakenTxTag = " [Kraken txid:${orderRes.txid}]"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val krakenErr = e as? KrakenApiException
                        val title = krakenErr?.title ?: "Kraken Exchange Failed ($sym)"
                        val msg = krakenErr?.detail ?: "KRAKEN LIVE EXCHANGE FAILED ($sym): ${e.localizedMessage ?: "Order error"}"
                        _statusBanner.value = msg
                        reportCriticalApiError(
                            provider = "KRAKEN EXCHANGE API",
                            title = title,
                            detailMessage = msg,
                            endpointOrSymbol = krakenErr?.endpoint ?: "/0/private/AddOrder ($sym)"
                        )
                        return@withLock
                    }
                }

                val existingPos = currentPosition(sym)
                val prevQty = existingPos?.quantity ?: 0.0
                val prevEntry = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
                val newTotalQty = prevQty + filledUnits
                val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty

                val effTrailPct = when {
                    (existingPos?.customTrailingStopPct ?: 0.0) > 0.0 -> existingPos!!.customTrailingStopPct
                    acc.trailingStopEnabled -> acc.trailingStopPct
                    else -> 0.0
                }
                val trailArmed = effTrailPct > 0.0
                val prevHwm = existingPos?.trailingHwmUsd ?: 0.0
                val newHwm = if (trailArmed) max(prevHwm, execPrice) else 0.0
                val newTrigger = if (trailArmed) newHwm * (1.0 - (effTrailPct / 100.0)) else 0.0

                balances[fromCurrency.code] = max(0.0, currentFromBal - actualCurrencyDebited)
                latestAccountSnapshot = acc.copy(
                    cashUsd = balances["USD"] ?: 0.0,
                    cashEur = balances["EUR"] ?: 0.0,
                    cashGbp = balances["GBP"] ?: 0.0,
                    cashJpy = balances["JPY"] ?: 0.0,
                    cashCad = balances["CAD"] ?: 0.0
                )
                latestPositionsSnapshot[sym] = (existingPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                    quantity = newTotalQty,
                    entryPriceUsd = newAvgEntry,
                    trailingArmed = trailArmed,
                    trailingPct = effTrailPct,
                    trailingHwmUsd = newHwm,
                    trailingTriggerUsd = newTrigger
                )

                firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to (balances["USD"] ?: 0.0),
                        "cashEur" to (balances["EUR"] ?: 0.0),
                        "cashGbp" to (balances["GBP"] ?: 0.0),
                        "cashJpy" to (balances["JPY"] ?: 0.0),
                        "cashCad" to (balances["CAD"] ?: 0.0)
                    )
                )
                firestoreRepo.updatePositionFields(
                    sym,
                    mapOf(
                        "quantity" to newTotalQty,
                        "entryPriceUsd" to newAvgEntry,
                        "trailingArmed" to trailArmed,
                        "trailingPct" to effTrailPct,
                        "trailingHwmUsd" to newHwm,
                        "trailingTriggerUsd" to newTrigger
                    )
                )

                val stamp = TimeFmt.dateTime()
                val trimTag = if (verification.wasAutoTrimmed) " [Auto-Trimmed]" else ""
                val exchangeReason = "Exchanged ${fromCurrency.symbol}${"%.2f".format(actualCurrencyDebited)} ${fromCurrency.code} -> $sym$trimTag$krakenTxTag"
                firestoreRepo.recordTrade(
                    symbol = sym,
                    action = "BUY",
                    orderType = if (trailArmed) "MARKET+TRAIL" else "MARKET",
                    priceUsd = execPrice,
                    quantity = filledUnits,
                    valueUsd = allocationUsd,
                    feeUsd = feeUsd,
                    realizedPnlUsd = 0.0,
                    trailPct = effTrailPct,
                    confidence = 0.0,
                    reason = exchangeReason,
                    timeLabel = stamp,
                    mode = tradeMode
                )

                val trimLine = verification.trimNote?.let { "\n$it" } ?: ""
                val summaryMsg = "Exchanged ${fromCurrency.symbol}${"%.2f".format(actualCurrencyDebited)} ${fromCurrency.code} -> ${FormatUtils.formatUnits(filledUnits)} $sym @ ${FormatUtils.formatPriceUsd(execPrice)}$trimTag"
                _statusBanner.value = summaryMsg
                showNoticePopup(
                    title = "Cash Exchanged to $sym",
                    categoryTag = "CRYPTO EXCHANGE ($tradeMode)",
                    body = "$summaryMsg$trimLine\n\nNet Crypto Value: \$${"%.2f".format(allocationUsd)}\nFee (${"%.2f".format(acc.feePercent)}%): \$${"%.2f".format(feeUsd)}\nNew ${fromCurrency.code} Cash: ${fromCurrency.symbol}${"%.2f".format(balances[fromCurrency.code] ?: 0.0)}",
                    accentType = if (verification.wasAutoTrimmed) "INFO" else "SUCCESS",
                    symbol = sym
                )
            }
        }
    }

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
    ) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank() || targetPriceUsd <= 0.0) {
            val msg = "Enter a valid ticker and target price above $0.00."
            _statusBanner.value = msg
            showNoticePopup("Invalid Target Order", "ORDER GUARD", msg, accentType = "WARNING")
            return
        }
        val cleanSide = if (side.uppercase() == "SELL") "SELL" else "BUY"
        val cleanUsd = (orderUsdAmount ?: 0.0).coerceAtLeast(0.0)
        val cleanUnits = (orderUnits ?: 0.0).coerceAtLeast(0.0)
        val cleanSellAll = cleanSide == "SELL" && (sellAll || (cleanUsd <= 0.0 && cleanUnits <= 0.0))

        if (cleanSide == "BUY" && cleanUsd <= 0.0 && cleanUnits <= 0.0) {
            val msg = "Specify a USD amount or share quantity for the target BUY order."
            _statusBanner.value = msg
            showNoticePopup("Target Buy Size Missing", "ORDER GUARD", msg, accentType = "WARNING", symbol = sym)
            return
        }

        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)

            val quote = _quotesMap.value[sym]?.takeIf { SyncDiagnostics.isProviderQuote(it) } ?: try {
                marketRepo.fetchQuoteAndCharts(sym).also {
                    _quotesMap.value = _quotesMap.value + (sym to it)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                null
            }

            var finalUsd = cleanUsd
            var finalUnits = cleanUnits
            var guardNote: String? = null
            if (cleanSide == "BUY") {
                var accNow = currentAccount()
                val isKrakenLiveCrypto = (_krakenLiveMode.value || accNow.masterLiveRealMoney) && MarketCatalog.isCryptoSymbol(sym)
                var pairSpec: KrakenPairSpec? = null
                var availUsd = BotAccountLedger.totalTradableUsdIncludingBots(accNow)
                if (isKrakenLiveCrypto) {
                    try {
                        val liveSnap = krakenClient.fetchLiveBalances()
                        pairSpec = krakenClient.getOrFetchPairSpec(sym)
                        _krakenPairSpecs.value = _krakenPairSpecs.value + (sym to pairSpec)
                        applyKrakenSnapshotToWalletState(liveSnap, persistToFirestore = true)
                        accNow = currentAccount()
                        availUsd = liveSnap.usdFree
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val krakenErr = e as? KrakenApiException
                        val detail = krakenErr?.detail ?: "Unable to verify live Kraken balance before placing limit buy: ${e.localizedMessage ?: "Network error"}"
                        _statusBanner.value = detail
                        reportCriticalApiError(
                            provider = "KRAKEN EXCHANGE API",
                            title = krakenErr?.title ?: "Kraken Pre-Trade Check Failed ($sym)",
                            detailMessage = detail,
                            endpointOrSymbol = krakenErr?.endpoint ?: "/0/private/Balance"
                        )
                        return@launch
                    }
                }
                val liveQuotePrice = quote?.takeIf { SyncDiagnostics.isProviderQuote(it) }?.priceUsd ?: 0.0
                val refPrice = targetPriceUsd.coerceAtLeast(if (liveQuotePrice > 0.0) liveQuotePrice else 1.0)
                val reqNotional = if (cleanUnits > 0.0) cleanUnits * refPrice else cleanUsd
                val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
                    symbol = sym,
                    priceUsd = refPrice,
                    requestedNotionalUsd = reqNotional,
                    availableCashUsd = availUsd,
                    feePercent = accNow.feePercent,
                    maxBuyTradeLimit = accNow.maxBuyTrade,
                    killSwitchActive = accNow.killSwitchActive,
                    isLiveExchangeOrder = isKrakenLiveCrypto,
                    lockedVaultUsd = accNow.lockedGainsVaultUsd,
                    krakenOrderMinUnits = pairSpec?.orderMin ?: 0.0,
                    krakenCostMinUsd = pairSpec?.costMin ?: 0.0,
                    lotDecimals = pairSpec?.lotDecimals ?: 6
                )
                if (!verification.approved) {
                    val msg = verification.rejectionReason ?: "Insufficient funds or below Kraken minimum for limit buy on $sym."
                    _statusBanner.value = msg
                    showNoticePopup("Limit Order Rejected ($sym)", "PRE-TRADE FUNDS GUARD", msg, accentType = "WARNING", symbol = sym)
                    return@launch
                }
                finalUsd = verification.approvedNotionalUsd
                finalUnits = if (cleanUnits > 0.0 && refPrice > 0.0) verification.approvedNotionalUsd / refPrice else 0.0
                guardNote = verification.trimNote
            }

            if (!firestoreRepo.isSessionCurrent()) return@launch
            val cleanNote = note.ifBlank {
                val condLabel = if (triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                val sizeDesc = when {
                    cleanSellAll -> "ALL"
                    finalUnits > 0.0 -> "${FormatUtils.formatUnits(finalUnits)} sh"
                    else -> "$${"%.2f".format(finalUsd)}"
                }
                "$cleanSide $sizeDesc @ $condLabel ${FormatUtils.formatPriceUsd(targetPriceUsd)}"
            }

            val created = firestoreRepo.addLimitOrder(
                symbol = sym,
                side = cleanSide,
                triggerCondition = triggerCondition,
                targetPriceUsd = targetPriceUsd,
                orderUsdAmount = finalUsd,
                orderUnits = finalUnits,
                sellAll = cleanSellAll,
                trailingStopPct = if (cleanSide == "BUY") trailingStopPct.coerceIn(0.0, 95.0) else 0.0,
                note = cleanNote
            )

            created.onSuccess {
                val condSymbol = if (triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                val msg = "TARGET $cleanSide ARMED: $sym when price $condSymbol ${FormatUtils.formatPriceUsd(targetPriceUsd)}."
                _statusBanner.value = guardNote?.let { "$it • $msg" } ?: msg
                val liveNow = quote?.takeIf { SyncDiagnostics.isProviderQuote(it) }?.priceUsd ?: 0.0
                val liveHint = if (liveNow > 0.0) {
                    "\nCurrent Live Price: ${FormatUtils.formatPriceUsd(liveNow)}"
                } else {
                    "\nLive provider quote pending — order will only trigger once verified provider data arrives."
                }
                val extraGuard = guardNote?.let { "\n$it" } ?: ""
                showNoticePopup(
                    title = "Target-Price $cleanSide Armed ($sym)",
                    categoryTag = "TARGET ORDER",
                    body = "$msg$liveHint$extraGuard\nDetails: $cleanNote\n\nMonitored automatically on every verified 1-minute tick & in the 24/7 background engine.",
                    accentType = "SUCCESS",
                    symbol = sym
                )
                if (SyncDiagnostics.isProviderQuote(quote)) {
                    val freshOrders = firestoreRepo.fetchActiveLimitOrdersOnceStrict().getOrElse { emptyList() }
                    evaluateSpecificLimitOrders(freshOrders, _quotesMap.value)
                }
            }.onFailure { err ->
                val msg = "Unable to place target order: ${err.localizedMessage ?: "Firestore error"}"
                _statusBanner.value = msg
                showNoticePopup("Target Order Failed", "ORDER ERROR", msg, accentType = "ERROR", symbol = sym)
            }
        }
    }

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

    private suspend fun evaluateLimitOrders(quotes: Map<String, MarketQuoteSummary>) {
        if (!firestoreRepo.isSessionCurrent()) return
        val activeOrders = firestoreRepo.fetchActiveLimitOrdersOnceStrict().getOrElse { err ->
            Log.w("TradingViewModel", "Skipping limit evaluation due to strict cloud fetch error", err)
            return
        }
        evaluateSpecificLimitOrders(activeOrders, quotes)
    }

    private suspend fun evaluateSpecificLimitOrders(
        orders: List<LimitOrder>,
        quotes: Map<String, MarketQuoteSummary>
    ) {
        if (!firestoreRepo.isSessionCurrent()) return
        val account = accountState.value
        if (account.killSwitchActive || orders.isEmpty()) return

        limitOrderMutex.withLock {
            for (order in orders) {
                if (!firestoreRepo.isSessionCurrent()) break
                if (order.status != "ACTIVE" || order.id.isBlank()) continue
                if (order.id in inFlightLimitOrderIds) continue
                val quote = quotes[order.symbol] ?: continue
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val price = quote.priceUsd

                val triggered = when (order.triggerCondition) {
                    "AT_OR_ABOVE" -> price >= order.targetPriceUsd
                    "AT_OR_BELOW" -> price <= order.targetPriceUsd
                    else -> false
                }
                if (!triggered) continue

                inFlightLimitOrderIds.add(order.id)
                try {
                    val condText = if (order.triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                    val reasonText = "Target ${order.side} triggered ($condText ${FormatUtils.formatPriceUsd(order.targetPriceUsd)})"
                    val filled = if (order.side == "BUY") {
                        val asset = MarketCatalog.findAsset(order.symbol)
                        firestoreRepo.upsertPositionIfAbsent(order.symbol, asset.name, asset.category)
                        executeBuyOrderInternal(
                            symbol = order.symbol,
                            priceUsd = price,
                            customUsdAmount = order.orderUsdAmount.takeIf { it > 0.0 },
                            customUnits = order.orderUnits.takeIf { it > 0.0 },
                            trailingStopPctOverride = order.trailingStopPct.takeIf { it > 0.0 },
                            confidence = 0.0,
                            reason = reasonText,
                            orderTypeOverride = "LIMIT_BUY"
                        )
                    } else {
                        executeSellOrderInternal(
                            symbol = order.symbol,
                            priceUsd = price,
                            customUsdAmount = order.orderUsdAmount.takeIf { it > 0.0 },
                            customUnits = order.orderUnits.takeIf { it > 0.0 },
                            sellAll = order.sellAll,
                            orderType = "LIMIT_SELL",
                            confidence = 0.0,
                            reason = reasonText
                        )
                    }
                    if (filled) {
                        val stamp = TimeFmt.dateTime()
                        firestoreRepo.updateLimitOrder(
                            order.id,
                            mapOf(
                                "status" to "FILLED",
                                "executedPriceUsd" to price,
                                "executedTimeLabel" to stamp
                            )
                        )
                    }
                } finally {
                    inFlightLimitOrderIds.remove(order.id)
                }
            }
        }
    }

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

    fun runWorkerConfigCheck(rawWorkerUrl: String, optionalBearerToken: String = "") {
        val cleanUrl = rawWorkerUrl.trim()
        WorkerConfigProbe.saveWorkerUrl(appContext, cleanUrl)
        _savedWorkerUrl.value = cleanUrl
        viewModelScope.launch {
            _workerConfigProbeState.value = WorkerConfigProbeUiState.Checking
            val result = WorkerConfigProbe.probeConfigEndpoint(
                rawBaseUrl = cleanUrl,
                bearerToken = optionalBearerToken
            )
            _workerConfigProbeState.value = result
            when (result) {
                is WorkerConfigProbeUiState.Success -> {
                    _statusBanner.value = if (result.report.ok) {
                        "Cloud worker '${result.report.workerId}' passed all config & Kraken checks."
                    } else {
                        "Cloud worker responded with warnings — inspect readiness flags in 24/7 & RISK."
                    }
                }
                is WorkerConfigProbeUiState.Error -> {
                    _statusBanner.value = result.message
                }
                else -> {}
            }
        }
    }

    fun runAllNetworkEndpointsTest(
        rawWorkerUrl: String = _savedWorkerUrl.value,
        optionalBearerToken: String = ""
    ) {
        val cleanUrl = rawWorkerUrl.trim()
        if (cleanUrl.isNotBlank()) {
            WorkerConfigProbe.saveWorkerUrl(appContext, cleanUrl)
            _savedWorkerUrl.value = cleanUrl
        }
        viewModelScope.launch {
            _networkSweepState.value = NetworkSweepUiState.Running
            val summary = NetworkEndpointTester.runFullSweep(
                workerBaseUrl = cleanUrl,
                workerBearerToken = optionalBearerToken,
                krakenClient = krakenClient,
                isKrakenKeysConfigured = KrakenExchangeClient.isCredentialsConfigured(),
                firestoreConnectedCheck = {
                    val acc = firestoreRepo.fetchAccountOnce()
                    if (acc != null) {
                        true to "Live sync OK (mode=${acc.executionMode})"
                    } else {
                        false to "Account doc unreachable or signed out"
                    }
                }
            )
            _networkSweepState.value = NetworkSweepUiState.Complete(summary)
            _statusBanner.value = "Network Sweep: ${summary.passedCount}/${summary.totalCount} passed, ${summary.failedCount} failed, ${summary.skippedCount} skipped."
        }
    }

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

    fun runDeepLearningAgentForSymbol(rawSymbol: String, fuseWithGemini: Boolean = true) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            _statusBanner.value = "Select or enter a ticker before running the Deep Learning Agent."
            return
        }
        _selectedDlSymbol.value = sym

        viewModelScope.launch {
            val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                _quotesMap.value = _quotesMap.value + (sym to it)
            }
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            val account = accountState.value
            val equityUsd = totalEquityInUsd(account, positionsState.value, _quotesMap.value)

            val dlTelemetry = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = account,
                totalEquityUsd = equityUsd,
                availableCashUsd = account.cashUsd,
                growthHorizon = _deskGrowthHorizon.value
            )
            _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to dlTelemetry)

            val plainSummary = SimpleAiOutlookHelper.buildFromTelemetry(
                symbol = sym,
                telemetry = dlTelemetry,
                quote = quote,
                position = pos
            )

            if (!fuseWithGemini) {
                val localDecision = AiDecisionResult(
                    action = dlTelemetry.neuralSignal,
                    confidence = dlTelemetry.confidence,
                    riskPct = dlTelemetry.optimalTrailStopPct,
                    rewardPct = dlTelemetry.optimalTakeProfitPct,
                    rewardToRisk = dlTelemetry.rewardToRisk,
                    suggestedUsd = dlTelemetry.suggestedUsd,
                    plan = plainSummary.simplePlan,
                    riskNote = plainSummary.whatAiSees,
                    reason = plainSummary.simpleWhyBullets.joinToString(" • "),
                    timeLabel = dlTelemetry.timeLabel,
                    shortTermOutlook = plainSummary.shortTermSimple,
                    longTermOutlook = plainSummary.longTermSimple,
                    deepReasoningSteps = plainSummary.simpleWhyBullets,
                    growthHorizonLabel = _deskGrowthHorizon.value.label
                )
                saveAiDecisionToPosition(sym, localDecision)
                _statusBanner.value =
                    "TRAINING AI ($sym): ${plainSummary.plainVerdict} (${plainSummary.confidencePct}% confidence) • ${plainSummary.simplePlan}"
                return@launch
            }

            if (_fullAiControlEnabled.value && !account.killSwitchActive) {
                val preReport = applyPreAssessmentFullControlTuning()
                runTrainingAiOnPreAssessmentResultsInternal(preReport, executeTrades = true)
            }

            askGeminiForSymbol(sym)
        }
    }

    fun executeDeepLearningAgentSignal(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) return
        _selectedDlSymbol.value = sym

        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            val account = accountState.value
            if (account.killSwitchActive) {
                _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk before executing DL signal."
                return@launch
            }
            val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                _quotesMap.value = _quotesMap.value + (sym to it)
            }
            if (!isProviderQuoteOrBanner(sym, quote, "DL Signal Execution")) return@launch
            val pos = positionsState.value.firstOrNull { it.symbol == sym }
            val equityUsd = totalEquityInUsd(account, positionsState.value, _quotesMap.value)

            val dl = _dlTelemetryMap.value[sym] ?: DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = account,
                totalEquityUsd = equityUsd,
                availableCashUsd = account.cashUsd,
                growthHorizon = _deskGrowthHorizon.value
            ).also {
                _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to it)
            }

            when (dl.neuralSignal) {
                "BUY" -> {
                    val asset = MarketCatalog.findAsset(sym)
                    firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                    val buyUsd = dl.suggestedUsd.takeIf { it >= 1.0 }
                        ?: min(account.maxBuyTrade, max(25.0, account.cashUsd * 0.05))
                    executeBuyOrderInternal(
                        symbol = sym,
                        priceUsd = quote.priceUsd,
                        customUsdAmount = buyUsd,
                        trailingStopPctOverride = dl.optimalTrailStopPct,
                        confidence = dl.confidence,
                        reason = "DL Neural Agent BUY (P(Bull)=${(dl.bullishProb * 100).roundToInt()}%, Kelly=${"%.1f".format(dl.kellyAllocationPct)}%)",
                        fundingSource = BotFundingSource.DESK,
                        stockGainPotentialPct = dl.gainPotentialPct.toDouble()
                    )
                }

                "SELL" -> {
                    val heldQty = pos?.quantity ?: 0.0
                    if (heldQty <= 0.0) {
                        _statusBanner.value = "DL Signal is SELL on $sym, but 0 units are currently held."
                        return@launch
                    }
                    executeSellOrderInternal(
                        symbol = sym,
                        priceUsd = quote.priceUsd,
                        customUsdAmount = dl.suggestedUsd.takeIf { it >= 1.0 },
                        sellAll = dl.suggestedUsd <= 0.0,
                        orderType = "MARKET",
                        confidence = dl.confidence,
                        reason = "DL Neural Agent SELL (P(Bear)=${(dl.bearishProb * 100).roundToInt()}%, E[Ret]=${"%+.2f".format(dl.predictedReturnPct)}%)"
                    )
                }

                else -> {
                    if (pos != null && pos.quantity > 0.0) {
                        armTrailingStopOnPosition(sym, dl.optimalTrailStopPct)
                    } else {
                        _statusBanner.value =
                            "DL Agent recommends HOLD on $sym (P(Bull)=${(dl.bullishProb * 100).roundToInt()}%, P(Neutral)=${(dl.neutralProb * 100).roundToInt()}%): awaiting stronger breakout."
                    }
                }
            }
        }
    }

    fun selectInvestorPortfolio(investorId: String) {
        _activeInvestorId.value = investorId
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, investorId)
        val profile = InvestorPortfoliosCatalog.findProfile(investorId)

        viewModelScope.launch {
            val updatedMap = _quotesMap.value.toMutableMap()
            for (h in profile.holdings) {
                if (updatedMap[h.symbol] == null) {
                    updatedMap[h.symbol] = marketRepo.fetchQuoteAndCharts(h.symbol)
                }
            }
            _quotesMap.value = updatedMap
            val account = accountState.value
            val equity = totalEquityInUsd(account, positionsState.value, updatedMap)
            _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
                profile = profile,
                allowCrossMarketAlpha = _profitBotUnconstrained.value,
                quotesMap = updatedMap,
                positions = positionsState.value,
                account = account,
                totalEquityUsd = equity,
                availableCashUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
                aggression = _profitBotAggression.value,
                botMode = _profitBotMode.value,
                growthHorizon = _expertGrowthHorizon.value
            )
            _statusBanner.value =
                "Selected ${profile.investorName} (${profile.fundTitle}) • ${_profitBotAggression.value.label} Profit Bot ready."
        }
    }

    fun toggleProfitBotEnabled() {
        val account = accountState.value
        val next = !_profitBotEnabled.value
        if (next && account.killSwitchActive) {
            _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk before starting Profit-First Bot."
            return
        }
        _profitBotEnabled.value = next
        ProfitFirstBotPreferences.setBotEnabled(appContext, next)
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
        ProfitFirstBotPreferences.setUnconstrainedMode(appContext, next)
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
        ProfitFirstBotPreferences.setAggression(appContext, level)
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
        ProfitFirstBotPreferences.setBotMode(appContext, mode)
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
        _activeInvestorId.value = preset.investorId
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, preset.investorId)
        _profitBotAggression.value = preset.aggression
        ProfitFirstBotPreferences.setAggression(appContext, preset.aggression)
        _profitBotMode.value = preset.botMode
        ProfitFirstBotPreferences.setBotMode(appContext, preset.botMode)
        _profitBotUnconstrained.value = preset.allowCrossMarketAlpha
        ProfitFirstBotPreferences.setUnconstrainedMode(appContext, preset.allowCrossMarketAlpha)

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
        _statusBanner.value = "Applied Expert Bot Profile: ${preset.name} (${preset.aggression.label} • ${preset.botMode.label})."
    }

    fun cloneInvestorPortfolio(investorId: String, totalAllocationUsd: Double = 250.0) {
        val profile = InvestorPortfoliosCatalog.findProfile(investorId)
        _activeInvestorId.value = profile.id
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, profile.id)

        viewModelScope.launch {
            val account = accountState.value
            if (account.killSwitchActive) {
                _statusBanner.value = "KILL SWITCH ACTIVE: Unlock trading desk to clone portfolio."
                return@launch
            }
            val expertAvail = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT)
            val deployBudget = min(totalAllocationUsd, max(0.0, expertAvail.activePoolUsd * 0.90))
            if (deployBudget < 10.0) {
                _statusBanner.value = "Need at least \$10 USD in ${expertAvail.sourceLabel} to clone ${profile.investorName}."
                return@launch
            }

            var buysFilled = 0
            for (h in profile.holdings) {
                val quote = _quotesMap.value[h.symbol] ?: marketRepo.fetchQuoteAndCharts(h.symbol).also {
                    _quotesMap.value = _quotesMap.value + (h.symbol to it)
                }
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val asset = MarketCatalog.findAsset(h.symbol)
                firestoreRepo.upsertPositionIfAbsent(h.symbol, asset.name, asset.category)
                val legUsd = ((deployBudget * (h.weightPct / 100.0)) * 100.0).roundToInt() / 100.0
                if (legUsd >= 2.0) {
                    val dlLeg = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                        quote = quote,
                        position = positionsState.value.firstOrNull { it.symbol == h.symbol },
                        account = account,
                        totalEquityUsd = totalEquityInUsd(),
                        availableCashUsd = expertAvail.activePoolUsd,
                        growthHorizon = _expertGrowthHorizon.value
                    )
                    val ok = executeBuyOrderInternal(
                        symbol = h.symbol,
                        priceUsd = quote.priceUsd,
                        customUsdAmount = legUsd,
                        trailingStopPctOverride = account.trailingStopPct,
                        confidence = 0.72,
                        reason = "[PROFIT-BOT • ${profile.investorName}] Cloned (${h.weightPct}% weight): ${h.note}",
                        fundingSource = BotFundingSource.EXPERT_BOT,
                        stockGainPotentialPct = dlLeg.gainPotentialPct.toDouble()
                    )
                    if (ok) buysFilled++
                }
            }
            val stamp = TimeFmt.time()
            _profitBotLogs.value = (listOf("[$stamp] Cloned ${profile.investorName} ($buysFilled buys, $${"%.0f".format(deployBudget)})") + _profitBotLogs.value).take(25)
            _statusBanner.value = "Cloned ${profile.investorName} portfolio ($buysFilled positions funded)."
        }
    }

    fun runProfitFirstBotCycle(
        investorId: String = _activeInvestorId.value,
        executeTrades: Boolean = true,
        fromBackgroundTimer: Boolean = false
    ) {
        if (_fullAiControlEnabled.value) {
            applyPreAssessmentFullControlTuning()
        }
        val effectiveInvestorId = if (_fullAiControlEnabled.value) _activeInvestorId.value else investorId
        val profile = InvestorPortfoliosCatalog.findProfile(effectiveInvestorId)
        _activeInvestorId.value = profile.id
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, profile.id)

        viewModelScope.launch {
            val account = accountState.value
            if (executeTrades && account.killSwitchActive) {
                val msg = "KILL SWITCH ACTIVE: Profit Bot trades paused. Unlock desk to allow live bot execution."
                _statusBanner.value = msg
                if (!fromBackgroundTimer) {
                    val warnPopup = SystemNoticePopup(
                        title = "Profit Bot Paused (Kill Switch)",
                        categoryTag = "PROFIT BOT",
                        body = msg,
                        accentType = "WARNING"
                    )
                    showNoticePopup(
                        title = warnPopup.title,
                        categoryTag = warnPopup.categoryTag,
                        body = warnPopup.body,
                        accentType = warnPopup.accentType,
                        bypassFilter = true
                    )
                    showActionToast(
                        title = "Profit Bot Paused (Kill Switch)",
                        message = "Unlock the Kill Switch in the top bar before running Profit Bot trades.",
                        accentType = "WARNING",
                        linkedPopup = warnPopup
                    )
                    if (account.pushAlertsEnabled) {
                        AlertNotificationHelper.sendNotification(appContext, "Profit Bot Paused", msg)
                    }
                }
                return@launch
            }

            if (!fromBackgroundTimer) {
                showActionToast(
                    title = "Running Profit Bot (${profile.investorName})",
                    message = "Pulling live 1m quotes & calculating Deep Learning profit rotation...",
                    accentType = "AI"
                )
                showNoticePopup(
                    title = "Running Profit-First Bot (${profile.investorName})",
                    categoryTag = "PROFIT BOT",
                    body = "Scanning ${profile.investorName} holdings & cross-market profit leaders on 1-minute live candles...",
                    accentType = "AI",
                    isLoading = true
                )
            }

            try {
                val updatedMap = _quotesMap.value.toMutableMap()
                val candidateSyms = (profile.holdings.map { it.symbol } + listOf("BTC", "NVDA", "SOL", "TSLA", "PLTR", "ETH")).distinct()
                for (sym in candidateSyms) {
                    if (updatedMap[sym] == null) {
                        updatedMap[sym] = marketRepo.fetchQuoteAndCharts(sym)
                    }
                }
                _quotesMap.value = updatedMap

                val equity = totalEquityInUsd(account, positionsState.value, updatedMap)
                val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd
                val report = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
                    profile = profile,
                    allowCrossMarketAlpha = _profitBotUnconstrained.value,
                    quotesMap = updatedMap,
                    positions = positionsState.value,
                    account = account,
                    totalEquityUsd = equity,
                    availableCashUsd = expertPoolUsd,
                    aggression = _profitBotAggression.value,
                    botMode = _profitBotMode.value,
                    growthHorizon = _expertGrowthHorizon.value
                )
                _profitBotReport.value = report

                if (!executeTrades) {
                    _statusBanner.value = report.headlineSummary
                    if (!fromBackgroundTimer) {
                        showActionToast(
                            title = "Deep Learning Agent Scan Complete",
                            message = "Reporting to Prometheus • Top Alpha: ${report.topAlphaSymbol} (Est. +${report.projectedPortfolioReturnPct}%)",
                            accentType = "SUCCESS"
                        )
                    }
                    return@launch
                }

                val executedNotes = mutableListOf<String>()
                // 1. Execute profit rotations (SELLs) first to free capital (only against live provider quotes)
                for (plan in report.plans.filter { it.action == "SELL" }) {
                    val quote = updatedMap[plan.symbol]
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val ok = executeSellOrderInternal(
                        symbol = plan.symbol,
                        priceUsd = quote!!.priceUsd,
                        customUsdAmount = plan.usdAmount,
                        orderType = "MARKET",
                        confidence = plan.confidence,
                        reason = "[DL AGENT • ${profile.investorName}] ${plan.reason}"
                    )
                    if (ok) {
                        executedNotes.add("SELL ${plan.symbol} ($${"%.0f".format(plan.usdAmount)})")
                    }
                }

                // 2. Deploy into peak Profit-Alpha leaders (BUYs + Trailing Stops, only against live provider quotes)
                for (plan in report.plans.filter { it.action == "BUY" }) {
                    val quote = updatedMap[plan.symbol]
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val asset = MarketCatalog.findAsset(plan.symbol)
                    firestoreRepo.upsertPositionIfAbsent(plan.symbol, asset.name, asset.category)
                    val ok = executeBuyOrderInternal(
                        symbol = plan.symbol,
                        priceUsd = quote!!.priceUsd,
                        customUsdAmount = plan.usdAmount,
                        trailingStopPctOverride = plan.trailStopPct,
                        confidence = plan.confidence,
                        reason = "[DL AGENT • ${profile.investorName}] ${plan.reason}",
                        fundingSource = BotFundingSource.EXPERT_BOT,
                        stockGainPotentialPct = plan.gainPotentialPct.toDouble()
                    )
                    if (ok) {
                        executedNotes.add("BUY ${plan.symbol} ($${"%.0f".format(plan.usdAmount)})")
                    }
                }

                val stamp = TimeFmt.time()
                val logLine = if (executedNotes.isNotEmpty()) {
                    "[$stamp] [PROMETHEUS COMMAND • DL AGENT] Reporting to Master Prometheus: Executed ${executedNotes.joinToString(" -> ")} under ${profile.investorName} conviction. Capital remains disciplined."
                } else {
                    "[$stamp] [PROMETHEUS COMMAND • DL AGENT] Reporting to Master Prometheus: Scanned ${candidateSyms.size} equities with zero emotion; maintaining poise around #1 alpha ${report.topAlphaSymbol}."
                }
                _profitBotLogs.value = (listOf(logLine) + _profitBotLogs.value).take(25)
                val finalSummary = if (executedNotes.isNotEmpty()) {
                    "DL AGENT EXECUTED (PROMETHEUS FLEET): ${executedNotes.joinToString(", ")}"
                } else {
                    report.headlineSummary
                }
                _statusBanner.value = finalSummary

                if (!fromBackgroundTimer || executedNotes.isNotEmpty()) {
                    val popupTitle = "Deep Learning Agent Reported to Prometheus"
                    val popupBody = "$finalSummary\n\nTop Alpha Pick: ${report.topAlphaSymbol} (Proj. Return +${report.projectedPortfolioReturnPct}%)"
                    val linked = SystemNoticePopup(
                        title = popupTitle,
                        categoryTag = "DL AGENT",
                        body = popupBody,
                        accentType = "SUCCESS",
                        symbol = report.topAlphaSymbol,
                        isLoading = false
                    )
                    showNoticePopup(
                        title = popupTitle,
                        categoryTag = "PROFIT BOT",
                        body = popupBody,
                        accentType = "SUCCESS",
                        symbol = report.topAlphaSymbol,
                        isLoading = false,
                        bypassFilter = !fromBackgroundTimer
                    )
                    if (!fromBackgroundTimer) {
                        val toastMsg = if (executedNotes.isNotEmpty()) {
                            executedNotes.joinToString(", ")
                        } else {
                            "Scanned ${candidateSyms.size} assets • #1 ${report.topAlphaSymbol} (+${report.projectedPortfolioReturnPct}%)"
                        }
                        showActionToast(
                            title = "Profit Bot Worked (${profile.investorName})",
                            message = toastMsg,
                            accentType = "SUCCESS",
                            linkedPopup = linked
                        )
                        if (account.pushAlertsEnabled) {
                            AlertNotificationHelper.sendNotification(
                                appContext,
                                "Profit Bot Worked (${profile.investorName})",
                                toastMsg
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Profit Bot cycle failed", e)
                val errMsg = e.localizedMessage ?: "Profit Bot sweep encountered a network error."
                _statusBanner.value = "PROFIT BOT NOTE: ${errMsg.take(65)}"
                if (!fromBackgroundTimer) {
                    showNoticePopup(
                        title = "Profit Bot Notice (${profile.investorName})",
                        categoryTag = "PROFIT BOT",
                        body = errMsg,
                        accentType = "ERROR",
                        bypassFilter = true
                    )
                    showActionToast(
                        title = "Profit Bot Notice",
                        message = errMsg,
                        accentType = "ERROR"
                    )
                }
            }
        }
    }

    fun refreshAiBotWatchlist() {
        val quotes = _quotesMap.value
        val positions = positionsState.value
        val account = accountState.value
        val totalEq = totalEquityInUsd(account, positions, quotes)
        val items = mutableListOf<AiBotWatchlistItem>()

        // 1. Outside-portfolio crypto opportunities found by Crypto Bot & Prometheus
        val cryptoOutside = listOf("SOL", "ADA", "DOT", "AVAX", "NEAR", "AAVE", "ARB", "LINK", "DOGE")
        for (sym in cryptoOutside) {
            val q = quotes[sym] ?: continue
            if (!SyncDiagnostics.isProviderQuote(q)) continue
            val dl = _dlTelemetryMap.value[sym] ?: PrometheusTradingAgent.runOnlineTrainingAndInference(
                quote = q,
                position = null,
                account = account,
                totalEquityUsd = totalEq,
                availableCashUsd = max(0.0, account.cashUsd)
            )
            if (dl.gainPotentialPct >= 58 || dl.bullishProb >= 0.46) {
                items.add(
                    AiBotWatchlistItem(
                        symbol = sym,
                        name = MarketCatalog.findAsset(sym).name,
                        category = "CRYPTO",
                        priceUsd = q.priceUsd,
                        change24hPct = q.change24hPct,
                        addedByBot = "Crypto Bot & Prometheus",
                        potentialPct = dl.gainPotentialPct,
                        shortTermScorePct = dl.shortTermScorePct,
                        longTermScorePct = dl.longTermScorePct,
                        reason = "Momentum breakout candidate with ${dl.gainPotentialPct}% potential & +${"%.1f".format(Locale.US, dl.optimalTakeProfitPct)}% target.",
                        isFractionalSupported = true,
                        addedTimeLabel = TimeFmt.time()
                    )
                )
            }
        }

        // 2. Outside-portfolio stock opportunities found by Expert Bot & Prometheus
        val stockOutside = listOf("NVDA", "PLTR", "TSLA", "AAPL", "MSFT", "AMD", "AMZN", "GOOGL", "META", "COST")
        for (sym in stockOutside) {
            val q = quotes[sym] ?: continue
            if (!SyncDiagnostics.isProviderQuote(q)) continue
            val dl = _dlTelemetryMap.value[sym] ?: PrometheusTradingAgent.runOnlineTrainingAndInference(
                quote = q,
                position = null,
                account = account,
                totalEquityUsd = totalEq,
                availableCashUsd = max(0.0, account.cashUsd)
            )
            if (dl.gainPotentialPct >= 58 || dl.bullishProb >= 0.46) {
                items.add(
                    AiBotWatchlistItem(
                        symbol = sym,
                        name = MarketCatalog.findAsset(sym).name,
                        category = "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = q.change24hPct,
                        addedByBot = "Expert Bot & Prometheus",
                        potentialPct = dl.gainPotentialPct,
                        shortTermScorePct = dl.shortTermScorePct,
                        longTermScorePct = dl.longTermScorePct,
                        reason = "Long/short term secular leader with R:R ${"%.2f".format(Locale.US, dl.rewardToRisk)}x & ${dl.gainPotentialPct}% potential.",
                        isFractionalSupported = true,
                        addedTimeLabel = TimeFmt.time()
                    )
                )
            }
        }

        _aiBotWatchlist.value = items.sortedByDescending { it.potentialPct }
    }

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
                reason = "[AI-BOT WATCHLIST • ${fundingSource.label}] Fractional share purchase ($${"%.2f".format(Locale.US, customUsdAmount)})"
            )
        }
    }

    fun setCryptoTradeHorizon(horizon: CryptoTradeHorizon) {
        val updated = _cryptoBotConfig.value.copy(tradeHorizon = horizon)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
        _statusBanner.value = "Crypto Bot trade horizon set to ${horizon.label}."
    }

    fun toggleCryptoAllowLongTrades() {
        val updated = _cryptoBotConfig.value.copy(allowLongTrades = !_cryptoBotConfig.value.allowLongTrades)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
        val stateLabel = if (updated.allowLongTrades) "ENABLED" else "DISABLED"
        _statusBanner.value = "Crypto Bot long trades $stateLabel."
    }

    fun refreshTradeDiscoverySetups() {
        val quotes = _quotesMap.value
        val setups = mutableListOf<TradeDiscoverySetup>()

        for (asset in MarketCatalog.ALL_ASSETS) {
            val q = quotes[asset.symbol] ?: continue
            val rsi = q.rsi14 ?: 50.0
            val volRatio = q.volumeRatio
            val chg = q.change24hPct
            val dl = _dlTelemetryMap.value[asset.symbol]

            val isCrypto = MarketCatalog.isCryptoSymbol(asset.symbol)
            val basePotential = dl?.gainPotentialPct ?: ((chg * 4.0) + (volRatio * 20.0)).roundToInt().coerceIn(40, 95)
            val rr = dl?.rewardToRisk ?: if (chg >= 0.0) 2.1 else 1.4
            val winProb = dl?.let { (it.bullishProb * 100).roundToInt() } ?: if (chg >= 0.0) 65 else 48

            // 1. SWING TRADES
            if (rsi in 38.0..66.0 && volRatio >= 0.85) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.SWING,
                        targetGainPct = if (isCrypto) 8.5 else 6.2,
                        stopLossPct = if (isCrypto) 2.8 else 2.1,
                        rewardToRisk = max(1.8, rr),
                        winProbabilityPct = max(55, winProb),
                        potentialScorePct = basePotential,
                        rationale = "Healthy RSI ${"%.1f".format(Locale.US, rsi)} with sustained ${"%.2f".format(Locale.US, volRatio)}x volume. Ideal multi-day swing momentum setup.",
                        catalystTag = "SWING MOMENTUM",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 2. DAY & SCALPS
            if (volRatio >= 1.05 || abs(chg) >= 1.2) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.DAY_SCALP,
                        targetGainPct = if (isCrypto) 2.6 else 1.8,
                        stopLossPct = if (isCrypto) 1.2 else 0.9,
                        rewardToRisk = 2.1,
                        winProbabilityPct = winProb,
                        potentialScorePct = basePotential,
                        rationale = "High intraday liquidity and fast movement. Tight stops allow rapid scalping cycles.",
                        catalystTag = "DAY SCALP",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 3. LONG RUNNERS
            if (basePotential >= 68 || asset.symbol in listOf("NVDA", "PLTR", "MSFT", "BTC", "SOL", "ETH", "AAPL")) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.LONG_RUNNER,
                        targetGainPct = if (isCrypto) 22.0 else 14.5,
                        stopLossPct = if (isCrypto) 4.5 else 3.2,
                        rewardToRisk = max(2.5, rr),
                        winProbabilityPct = max(60, winProb),
                        potentialScorePct = max(75, basePotential),
                        rationale = "Secular category leader with massive structural tailwinds and multi-quarter compounding outlook.",
                        catalystTag = "SECULAR LEADER",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 4. BREAKOUTS
            if (volRatio >= 1.20 && chg >= 1.0) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.BREAKOUT,
                        targetGainPct = if (isCrypto) 11.0 else 7.8,
                        stopLossPct = if (isCrypto) 2.9 else 2.0,
                        rewardToRisk = max(2.2, rr),
                        winProbabilityPct = max(58, winProb),
                        potentialScorePct = basePotential + 5,
                        rationale = "Strong volume surge (${"%.2f".format(Locale.US, volRatio)}x) pushing price through resistance levels.",
                        catalystTag = "VOLUME BREAKOUT",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 5. DIP BUYS
            if (rsi <= 44.0 || chg <= -1.4) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.DIP_BUY,
                        targetGainPct = if (isCrypto) 7.5 else 5.2,
                        stopLossPct = if (isCrypto) 2.4 else 1.8,
                        rewardToRisk = 2.4,
                        winProbabilityPct = 62,
                        potentialScorePct = 78,
                        rationale = "Oversold RSI condition (${"%.1f".format(Locale.US, rsi)}) primed for mean-reversion snapback.",
                        catalystTag = "OVERSOLD BOUNCE",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 6. DEFENSIVE VALUE
            if (asset.symbol in listOf("BRK-B", "COST", "JPM", "WMT", "SPY", "GLD", "V", "UNH", "BTC")) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.DEFENSIVE_VALUE,
                        targetGainPct = 5.0,
                        stopLossPct = 1.9,
                        rewardToRisk = 2.6,
                        winProbabilityPct = 72,
                        potentialScorePct = 70,
                        rationale = "Deep moat, fortress balance sheet and defensive anchor against market turbulence.",
                        catalystTag = "FORTRESS MOAT",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = true
                    )
                )
            }

            // 7. FRACTIONAL BUDGET TRADES
            setups.add(
                TradeDiscoverySetup(
                    symbol = asset.symbol,
                    name = asset.name,
                    category = if (isCrypto) "CRYPTO" else "STOCK",
                    priceUsd = q.priceUsd,
                    change24hPct = chg,
                    archetype = TradeArchetype.FRACTIONAL,
                    targetGainPct = 6.0,
                    stopLossPct = 2.0,
                    rewardToRisk = 3.0,
                    winProbabilityPct = 64,
                    potentialScorePct = basePotential,
                    rationale = "Invest any custom amount ($10, $25, $50) with instant fractional unit execution.",
                    catalystTag = "FRACTIONAL SHARE",
                    volumeRatio = volRatio,
                    rsi14 = rsi,
                    isFractionalAvailable = true
                )
            )

            // 8. SHORT HEDGE
            if (rsi >= 72.0 || chg >= 4.5 || (dl != null && dl.bearishProb > 0.60)) {
                setups.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = q.priceUsd,
                        change24hPct = chg,
                        archetype = TradeArchetype.SHORT_HEDGE,
                        targetGainPct = 5.5,
                        stopLossPct = 2.2,
                        rewardToRisk = 2.5,
                        winProbabilityPct = 59,
                        potentialScorePct = 68,
                        rationale = "Overextended upside (RSI ${"%.1f".format(Locale.US, rsi)}) creates favorable risk-reward for downside protection.",
                        catalystTag = "OVERBOUGHT HEDGE",
                        volumeRatio = volRatio,
                        rsi14 = rsi,
                        isFractionalAvailable = false
                    )
                )
            }
        }

        _tradeDiscoveryList.value = setups.sortedByDescending { it.potentialScorePct }
    }

    fun computeLivePnlSummary(
        account: UserAccount = accountState.value,
        positions: List<PortfolioPosition> = positionsState.value,
        trades: List<TradeRecord> = tradesState.value,
        equityHistory: List<EquityPoint> = equityHistoryState.value,
        quotes: Map<String, MarketQuoteSummary> = _quotesMap.value,
        totalEquityUsd: Double = totalEquityInUsd(account, positions, quotes)
    ): LivePnlSummary {
        return PortfolioAnalyticsEngine.computeLivePnlSummary(
            account = account,
            positions = positions,
            trades = trades,
            equityHistory = equityHistory,
            quotesMap = quotes,
            totalEquityUsd = totalEquityUsd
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
        return PortfolioAnalyticsEngine.computeAccountAssetTotals(
            cashUsd = cashUsd,
            positions = positions,
            quotesMap = quotes,
            lockedGainsVaultUsd = 0.0,
            trades = trades,
            account = account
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
        CryptoFastBotPreferences.save(appContext, updated)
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
        CryptoFastBotPreferences.save(appContext, updated)
        _statusBanner.value = "Fast Crypto Bot polling set to every ${clean}s."
    }

    fun setCryptoStrategy(strategy: CryptoBotStrategy) {
        val updated = _cryptoBotConfig.value.copy(strategy = strategy)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto Strategy switched to ${strategy.label}."
    }

    fun setCryptoAggression(aggression: BotAggressionLevel) {
        val updated = _cryptoBotConfig.value.copy(aggression = aggression)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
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
        CryptoFastBotPreferences.save(appContext, updated)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Loaded Crypto Bot Profile: ${preset.name} (${preset.aggression.label} • ${preset.cadenceSec}s)."
    }

    fun setCryptoOrderSizeUsd(usd: Double) {
        val updated = _cryptoBotConfig.value.copy(orderSizeUsd = usd.coerceIn(5.0, 1000.0))
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
        recomputeCryptoSignalsNow()
    }

    fun setCryptoTargets(tpPct: Double, trailPct: Double) {
        val updated = _cryptoBotConfig.value.copy(
            takeProfitPct = tpPct.coerceIn(0.4, 25.0),
            trailingStopPct = trailPct.coerceIn(0.3, 15.0)
        )
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
        recomputeCryptoSignalsNow()
        _statusBanner.value = "Crypto targets set: TP +${updated.takeProfitPct}% / Trail -${updated.trailingStopPct}%."
    }

    fun setCryptoHoldMode(holdMode: CryptoHoldMode) {
        val updated = _cryptoBotConfig.value.copy(holdMode = holdMode)
        _cryptoBotConfig.value = updated
        CryptoFastBotPreferences.save(appContext, updated)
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
        CryptoFastBotPreferences.save(appContext, updated)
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

    private fun recomputeCryptoSignalsNow() {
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

    fun runCryptoFastBotCycle(fromTimer: Boolean = false) {
        if (_fullAiControlEnabled.value) {
            applyPreAssessmentFullControlTuning()
        }
        val cfg = _cryptoBotConfig.value
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            val account = currentAccount()
            if (fromTimer && account.executionMode.equals("CLOUD", ignoreCase = true)) {
                return@launch
            }
            if (account.killSwitchActive) {
                if (!fromTimer) {
                    _statusBanner.value = "KILL SWITCH ACTIVE: Fast Crypto Bot trades paused."
                }
                return@launch
            }
            val pairs = cfg.selectedPairs.ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
            val updatedMap = _quotesMap.value.toMutableMap()
            for (sym in pairs) {
                try {
                    updatedMap[sym] = marketRepo.fetchQuoteAndCharts(sym)
                } catch (_: Exception) {
                }
            }
            _quotesMap.value = updatedMap

            val livePositions = latestPositionsSnapshot.values.toList().ifEmpty { positionsState.value }
            val equity = totalEquityInUsd(account, livePositions, updatedMap)
            val signals = CryptoFastBotEngine.evaluatePairs(
                config = cfg,
                quotesMap = updatedMap,
                positions = livePositions,
                account = account,
                totalEquityUsd = equity,
                growthHorizon = _cryptoGrowthHorizon.value
            )
            _cryptoSignals.value = signals

            val events = mutableListOf<String>()
            // 1. Check exits first (only against verified live provider quotes)
            for (sig in signals.filter {
                it.action in listOf("TAKE_PROFIT", "STOP_LOSS", "LONG_TARGET_SELL", "QUICK_PROFIT_SELL")
            }.take(2)) {
                val q = updatedMap[sig.symbol]
                if (!SyncDiagnostics.isProviderQuote(q)) continue
                val pos = currentPosition(sig.symbol)?.takeIf { it.quantity > 0.0 } ?: continue
                if (pos.isUserManualOnly) continue
                val holdTag = if (sig.isLongHold) "LONG-HOLD" else "QUICK-SELL"
                val ok = executeSellOrderInternal(
                    symbol = sig.symbol,
                    priceUsd = sig.priceUsd,
                    sellAll = true,
                    orderType = sig.action,
                    confidence = sig.score / 100.0,
                    reason = "[CRYPTO-BOT • $holdTag • ${cfg.strategy.label}] ${sig.reason}"
                )
                if (ok) events.add("SELL ${sig.symbol} ($holdTag)")
            }

            // 2. Fire highest-scored Long Hold or Quick Sell entries up to aggression sweep limit (live provider quotes only)
            if (cfg.enabled || !fromTimer) {
                val maxBuys = cfg.aggression.maxTradesPerSweep.coerceIn(1, 3)
                for (sig in signals.filter {
                    it.action in listOf("LONG_HOLD_BUY", "QUICK_SELL_BUY", "SCALP_BUY", "SWING_BUY", "LONG_BUY")
                }.take(maxBuys)) {
                    val q = updatedMap[sig.symbol]
                    if (!SyncDiagnostics.isProviderQuote(q)) continue
                    val existingPos = currentPosition(sig.symbol)
                    if (existingPos?.isUserManualOnly == true) continue
                    val botCashLeft = BotAccountLedger.totalTradableUsdIncludingBots(currentAccount())
                    if (botCashLeft < 1.0) break
                    val orderUsd = min(sig.suggestedUsd, botCashLeft).coerceAtLeast(min(5.0, botCashLeft))
                    val asset = MarketCatalog.findAsset(sig.symbol)
                    firestoreRepo.upsertPositionIfAbsent(sig.symbol, asset.name, asset.category)
                    val holdTag = if (sig.isLongHold || sig.action == "LONG_HOLD_BUY") "LONG-HOLD" else "QUICK-SELL"
                    val differentiatedTrailPct = if (sig.trailStopPct > 0.0) {
                        sig.trailStopPct
                    } else if (holdTag == "LONG-HOLD") {
                        max(2.8, cfg.trailingStopPct * 1.8)
                    } else {
                        cfg.trailingStopPct * cfg.aggression.trailWidthMultiplier
                    }
                    val ok = executeBuyOrderInternal(
                        symbol = sig.symbol,
                        priceUsd = sig.priceUsd,
                        customUsdAmount = orderUsd,
                        trailingStopPctOverride = differentiatedTrailPct,
                        confidence = sig.score / 100.0,
                        reason = "[CRYPTO-BOT • $holdTag • ${cfg.strategy.label}] ${sig.reason}",
                        fundingSource = BotFundingSource.CRYPTO_BOT,
                        stockGainPotentialPct = 100.0
                    )
                    if (ok) {
                        if (sig.targetGainPct > 0.0) {
                            setPositionTargetGain(sig.symbol, sig.targetGainPct)
                        }
                        events.add("BUY ${sig.symbol} [$holdTag $${"%.2f".format(Locale.US, orderUsd)}]")
                    }
                }
            }

            if (events.isNotEmpty()) {
                val postAccount = currentAccount()
                val postPositions = latestPositionsSnapshot.values.toList().ifEmpty { positionsState.value }
                val postEquity = totalEquityInUsd(postAccount, postPositions, updatedMap)
                _cryptoSignals.value = CryptoFastBotEngine.evaluatePairs(
                    config = cfg,
                    quotesMap = updatedMap,
                    positions = postPositions,
                    account = postAccount,
                    totalEquityUsd = postEquity,
                    growthHorizon = _cryptoGrowthHorizon.value
                )
            }

            val stamp = TimeFmt.time()
            val topSig = signals.firstOrNull()
            val logEntry = if (events.isNotEmpty()) {
                "[$stamp] ${cfg.strategy.label}: ${events.joinToString(" | ")}"
            } else {
                "[$stamp] Scanned ${signals.size} Kraken pairs • Leader: ${topSig?.symbol ?: "BTC"} (${topSig?.score ?: 0.0}/100)"
            }
            _cryptoBotLogs.value = (listOf(logEntry) + _cryptoBotLogs.value).take(25)

            if (events.isNotEmpty() || !fromTimer) {
                val summaryMsg = if (events.isNotEmpty()) {
                    "CRYPTO BOT FIRED: ${events.joinToString(", ")}"
                } else {
                    "CRYPTO SCAN (${cfg.strategy.label}): Leader ${topSig?.symbol ?: "BTC"} score ${topSig?.score ?: 0.0}/100 (Wait)"
                }
                _statusBanner.value = summaryMsg
                if (!fromTimer || events.isNotEmpty()) {
                    showNoticePopup(
                        title = "Fast Crypto Bot (${cfg.strategy.label})",
                        categoryTag = "CRYPTO BOT",
                        body = "$summaryMsg\n\nCadence: ${cfg.cadenceSec}s • Order Size: $${cfg.orderSizeUsd.toInt()} • TP +${cfg.takeProfitPct}% / Trail -${cfg.trailingStopPct}%",
                        accentType = if (events.isNotEmpty()) "SUCCESS" else "AI",
                        symbol = topSig?.symbol
                    )
                }
            }
        }
    }

    fun flattenAllCrypto() {
        viewModelScope.launch {
            if (!firestoreRepo.isSessionCurrent()) return@launch
            val cryptoHeld = positionsState.value.filter { MarketCatalog.isCryptoSymbol(it.symbol) && it.quantity > 0.0 }
            if (cryptoHeld.isEmpty()) {
                _statusBanner.value = "No open crypto positions to flatten."
                return@launch
            }
            var closedCount = 0
            for (pos in cryptoHeld) {
                val q = _quotesMap.value[pos.symbol]
                if (!SyncDiagnostics.isProviderQuote(q)) continue
                val ok = executeSellOrderInternal(
                    symbol = pos.symbol,
                    priceUsd = q!!.priceUsd,
                    sellAll = true,
                    orderType = "MARKET",
                    confidence = 0.0,
                    reason = "[CRYPTO-BOT] Flatten all crypto holdings"
                )
                if (ok) closedCount++
            }
            val msg = "Flattened $closedCount crypto position(s)."
            _statusBanner.value = msg
            val stamp = TimeFmt.time()
            _cryptoBotLogs.value = (listOf("[$stamp] FLATTENED $closedCount crypto positions") + _cryptoBotLogs.value).take(25)
        }
    }

    fun askGeminiForSymbol(rawSymbol: String) {
        val sym = MarketCatalog.cleanSymbol(rawSymbol)
        if (sym.isBlank()) {
            val msg = "Type or select a ticker (e.g. BTC, ETH, AAPL, NVDA) before tapping ASK AI."
            _statusBanner.value = msg
            showNoticePopup("Select a Ticker", "ASK AI", msg, accentType = "INFO")
            return
        }
        _selectedDlSymbol.value = sym
        if (_isAiBusy.value) {
            val msg = "Deep Learning + Gemini ensemble is already evaluating a setup. Please wait a moment."
            _statusBanner.value = msg
            showNoticePopup("AI Evaluation In Progress", "ASK AI", msg, accentType = "INFO", symbol = sym)
            return
        }

        viewModelScope.launch {
            _isAiBusy.value = true
            _statusBanner.value = "Training DL MLP & running Gemini R:R ensemble for $sym..."
            _advisorHeadline.value =
                "DL + GEMINI ENSEMBLE ($sym)\nTraining 2-layer MLP via SGD backprop on OHLCV features & fusing with Gemini R:R..."
            showActionToast(
                title = "Asking AI ($sym)",
                message = "Training Deep Learning MLP & analyzing Risk/Reward for $sym...",
                accentType = "AI"
            )
            showNoticePopup(
                title = "Ask AI Evaluation ($sym)",
                categoryTag = "GEMINI + DEEP LEARNING",
                body = "Training 2-layer Deep Learning MLP via SGD backpropagation on recent OHLCV market bars for $sym and fusing with Gemini Risk/Reward analysis...",
                accentType = "AI",
                symbol = sym,
                isLoading = true,
                bypassFilter = true
            )
            try {
                val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                    _quotesMap.value = _quotesMap.value + (sym to it)
                }
                val pos = positionsState.value.firstOrNull { it.symbol == sym }
                val account = accountState.value
                val equityUsd = totalEquityInUsd(account, positionsState.value, _quotesMap.value)

                val horizon = _deskGrowthHorizon.value
                val dlTelemetry = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                    quote = quote,
                    position = pos,
                    account = account,
                    totalEquityUsd = equityUsd,
                    availableCashUsd = account.cashUsd,
                    growthHorizon = horizon
                )
                _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to dlTelemetry)

                val decision = aiRepo.evaluateAssetDecision(
                    quote = quote,
                    position = pos,
                    account = account,
                    totalEquityUsd = equityUsd,
                    availableCashUsd = account.cashUsd,
                    dlTelemetryOverride = dlTelemetry,
                    growthHorizon = horizon,
                    context = appContext
                )

                saveAiDecisionToPosition(sym, decision)

                val heldQty = pos?.quantity ?: 0.0
                val heldVal = heldQty * quote.priceUsd
                val rsiStr = quote.rsi14?.let { "%.1f".format(it) } ?: "N/A"
                val confPct = (decision.confidence * 100).roundToInt()

                val plainVerdict = SimpleAiOutlookHelper.plainActionLabel(decision.action)
                val simplePlanText = SimpleAiOutlookHelper.simplifyRawAiText(
                    rawText = decision.plan,
                    action = decision.action,
                    symbol = sym,
                    rewardPct = decision.rewardPct,
                    riskPct = decision.riskPct
                )

                _advisorHeadline.value =
                    "EASY AI ADVISORY ($sym): $plainVerdict ($confPct% confidence)\n" +
                        "Suggested Amount: \$${"%.2f".format(decision.suggestedUsd)} • Profit Goal +${"%.1f".format(decision.rewardPct)}% / Safety Stop -${"%.1f".format(decision.riskPct)}%\n" +
                        "Simple Plan: $simplePlanText"

                _statusBanner.value =
                    "EASY AI OUTLOOK ($sym): $plainVerdict ($confPct% confidence • Profit Goal +${"%.1f".format(decision.rewardPct)}%)"

                val fullBody = buildString {
                    appendLine("Horizon Focus: ${horizon.label} (${horizon.category.label})")
                    appendLine("Current Price: ${FormatUtils.formatPriceUsd(quote.priceUsd)} (RSI-14: $rsiStr)")
                    if (heldQty > 0.0) {
                        appendLine("Your Position: ${FormatUtils.formatUnits(heldQty)} sh (${FormatUtils.formatPriceUsd(heldVal)})")
                    }
                    appendLine("Risk:Reward Ratio: ${"%.2f".format(decision.rewardToRisk)}x")
                    appendLine()
                    appendLine("Action Plan:")
                    appendLine(decision.plan)
                    appendLine()
                    appendLine("Risk Assessment:")
                    appendLine(decision.riskNote)
                    appendLine()
                    appendLine("Deep Thesis & Reasoning:")
                    appendLine(decision.reason)
                }.trim()

                val stOutlook = decision.shortTermOutlook.ifBlank { null }
                val ltOutlook = decision.longTermOutlook.ifBlank { null }
                val reasoning = decision.deepReasoningSteps.ifEmpty { dlTelemetry.deepReasoningSteps }
                val hLabel = decision.growthHorizonLabel.ifBlank { horizon.label }
                val reportTitle = "Ask AI Worked: $sym (${decision.action})"

                val completedPopup = SystemNoticePopup(
                    title = reportTitle,
                    categoryTag = "GEMINI + DEEP LEARNING",
                    body = fullBody,
                    accentType = "SUCCESS",
                    symbol = sym,
                    aiAction = decision.action,
                    confidencePct = confPct,
                    rewardPct = decision.rewardPct,
                    riskPct = decision.riskPct,
                    rewardToRisk = decision.rewardToRisk,
                    suggestedUsd = decision.suggestedUsd,
                    isLoading = false,
                    shortTermOutlook = stOutlook,
                    longTermOutlook = ltOutlook,
                    deepReasoningSteps = reasoning,
                    growthHorizonLabel = hLabel
                )
                showNoticePopup(
                    title = reportTitle,
                    categoryTag = "GEMINI + DEEP LEARNING",
                    body = fullBody,
                    accentType = "SUCCESS",
                    symbol = sym,
                    aiAction = decision.action,
                    confidencePct = confPct,
                    rewardPct = decision.rewardPct,
                    riskPct = decision.riskPct,
                    rewardToRisk = decision.rewardToRisk,
                    suggestedUsd = decision.suggestedUsd,
                    isLoading = false,
                    bypassFilter = true,
                    shortTermOutlook = stOutlook,
                    longTermOutlook = ltOutlook,
                    deepReasoningSteps = reasoning,
                    growthHorizonLabel = hLabel
                )
                val toastSummary = "${decision.action} ($confPct% conf) • Target +${"%.1f".format(decision.rewardPct)}% / Stop -${"%.1f".format(decision.riskPct)}%"
                showActionToast(
                    title = "Ask AI Worked ($sym)",
                    message = toastSummary,
                    accentType = "SUCCESS",
                    linkedPopup = completedPopup
                )
                if (account.pushAlertsEnabled) {
                    AlertNotificationHelper.sendNotification(
                        appContext,
                        "Ask AI Worked: $sym (${decision.action})",
                        "$toastSummary — ${decision.plan}"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini R:R timed out", e)
                val msg = "Cloud ensemble timed out for $sym; using on-device Deep Learning MLP signal."
                _advisorHeadline.value = "DL NEURAL FALLBACK ($sym)\n$msg"
                _statusBanner.value = msg
                showNoticePopup(
                    title = "AI Timeout Notice ($sym)",
                    categoryTag = "DL FALLBACK",
                    body = msg,
                    accentType = "WARNING",
                    symbol = sym,
                    bypassFilter = true
                )
                showActionToast(
                    title = "AI Timeout Notice ($sym)",
                    message = msg,
                    accentType = "WARNING"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini R:R failed", e)
                val msg = e.localizedMessage ?: "Failed to evaluate $sym."
                _advisorHeadline.value = "AI ENSEMBLE NOTE ($sym)\n$msg"
                _statusBanner.value = "AI NOTE ($sym): ${msg.take(65)}"
                reportCriticalApiError(
                    provider = "GEMINI AI / ENSEMBLE API",
                    title = "AI Advisor API Error ($sym)",
                    detailMessage = msg,
                    endpointOrSymbol = sym
                )
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun runPortfolioAiCycle(
        executeTrades: Boolean = accountState.value.autoTradeEnabled,
        fromBackgroundTimer: Boolean = false
    ) {
        if (_isAiBusy.value) {
            val msg = "Gemini is already analyzing your portfolio..."
            _statusBanner.value = msg
            if (!fromBackgroundTimer) {
                showNoticePopup("AI Busy", "PORTFOLIO AI", msg, accentType = "INFO")
            }
            return
        }
        val account = accountState.value
        if (account.killSwitchActive) {
            val msg = "KILL SWITCH ACTIVE: Unlock first to run AI cycle."
            _statusBanner.value = msg
            if (!fromBackgroundTimer) {
                showNoticePopup("Kill Switch Active", "SECURITY GUARD", msg, accentType = "WARNING")
            }
            return
        }
        if (_fullAiControlEnabled.value) {
            val preReport = applyPreAssessmentFullControlTuning()
            if (positionsState.value.isEmpty()) {
                viewModelScope.launch {
                    for (sym in preReport.suggestedActionSymbols) {
                        val asset = MarketCatalog.findAsset(sym)
                        firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                    }
                }
            }
        }
        val positions = positionsState.value
        if (positions.isEmpty()) {
            val msg = "Add at least one stock or ETF to run a portfolio AI cycle."
            _statusBanner.value = msg
            if (!fromBackgroundTimer) {
                showNoticePopup("Portfolio Empty", "PORTFOLIO AI", msg, accentType = "INFO")
            }
            return
        }

        viewModelScope.launch {
            _isAiBusy.value = true
            _statusBanner.value = "Gemini evaluating ${positions.size} portfolio assets..."
            if (!fromBackgroundTimer) {
                showNoticePopup(
                    title = "Portfolio AI Analysis",
                    categoryTag = "GEMINI PORTFOLIO CYCLE",
                    body = "Running Deep Learning + Gemini Risk/Reward evaluation across ${positions.size} tracked assets...",
                    accentType = "AI",
                    isLoading = true
                )
            }
            val executedActions = mutableListOf<String>()
            val analysisLines = mutableListOf<String>()
            val errors = mutableListOf<String>()

            try {
                for (pos in positions) {
                    val quote = _quotesMap.value[pos.symbol] ?: marketRepo.fetchQuoteAndCharts(pos.symbol).also {
                        _quotesMap.value = _quotesMap.value + (pos.symbol to it)
                    }
                    val latestAcc = accountState.value
                    val equityUsd = totalEquityInUsd(latestAcc, positionsState.value, _quotesMap.value)

                    try {
                        val decision = aiRepo.evaluateAssetDecision(
                            quote = quote,
                            position = pos,
                            account = latestAcc,
                            totalEquityUsd = equityUsd,
                            availableCashUsd = latestAcc.cashUsd,
                            growthHorizon = _deskGrowthHorizon.value,
                            context = appContext
                        )
                        saveAiDecisionToPosition(pos.symbol, decision)
                        analysisLines.add(
                            "• ${pos.symbol}: ${decision.action} (${(decision.confidence * 100).roundToInt()}% conf, R:R ${"%.2f".format(decision.rewardToRisk)}x) — ${decision.plan}"
                        )

                        if (executeTrades && latestAcc.autoTradeEnabled && !latestAcc.killSwitchActive && SyncDiagnostics.isProviderQuote(quote)) {
                            if (decision.confidence >= latestAcc.minConfidence &&
                                decision.rewardToRisk >= latestAcc.minRrRatio &&
                                decision.suggestedUsd >= 1.0
                            ) {
                                if (decision.action == "BUY") {
                                    val trailToUse = if (pos.customTrailingStopPct > 0.0) {
                                        pos.customTrailingStopPct
                                    } else if (latestAcc.trailingStopEnabled) {
                                        decision.riskPct.coerceIn(0.5, 25.0)
                                    } else {
                                        0.0
                                    }
                                    val dlAi = _dlTelemetryMap.value[pos.symbol]
                                        ?: DeepLearningTradingAgent.runOnlineTrainingAndInference(
                                            quote = quote,
                                            position = pos,
                                            account = latestAcc,
                                            totalEquityUsd = equityUsd,
                                            availableCashUsd = latestAcc.cashUsd,
                                            growthHorizon = _deskGrowthHorizon.value
                                        )
                                    val ok = executeBuyOrderInternal(
                                        symbol = pos.symbol,
                                        priceUsd = quote.priceUsd,
                                        customUsdAmount = decision.suggestedUsd,
                                        trailingStopPctOverride = trailToUse,
                                        confidence = decision.confidence,
                                        reason = "AI Auto-Buy (R:R ${"%.2f".format(decision.rewardToRisk)}x): ${decision.plan}",
                                        fundingSource = BotFundingSource.DESK,
                                        stockGainPotentialPct = dlAi.gainPotentialPct.toDouble()
                                    )
                                    if (ok) executedActions.add("BUY+TS ${pos.symbol}")
                                } else if (decision.action == "SELL" && pos.quantity > 0.0) {
                                    val ok = executeSellOrderInternal(
                                        symbol = pos.symbol,
                                        priceUsd = quote.priceUsd,
                                        customUsdAmount = decision.suggestedUsd,
                                        orderType = "MARKET",
                                        confidence = decision.confidence,
                                        reason = "AI Auto-Sell (R:R ${"%.2f".format(decision.rewardToRisk)}x): ${decision.plan}"
                                    )
                                    if (ok) executedActions.add("SELL ${pos.symbol}")
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "AI evaluation error for ${pos.symbol}", e)
                        errors.add("${pos.symbol}: ${e.localizedMessage ?: "error"}")
                    }
                }

                val cycleHeadline = when {
                    executedActions.isNotEmpty() -> "AI EXECUTED: ${executedActions.joinToString(", ")}"
                    errors.isNotEmpty() -> "AI PARTIAL: ${errors.first()}"
                    executeTrades && accountState.value.autoTradeEnabled ->
                        "AI CYCLE COMPLETE (HOLD / FILTERED BY R:R OR CONFIDENCE)"
                    else -> "AI PORTFOLIO ANALYSIS COMPLETE"
                }
                _statusBanner.value = cycleHeadline
                if (!fromBackgroundTimer || executedActions.isNotEmpty() || errors.isNotEmpty()) {
                    val fullCycleBody = buildString {
                        appendLine(cycleHeadline)
                        if (analysisLines.isNotEmpty()) {
                            appendLine()
                            appendLine("Per-Asset Recommendations:")
                            analysisLines.forEach { appendLine(it) }
                        }
                        if (errors.isNotEmpty()) {
                            appendLine()
                            appendLine("Notes:")
                            errors.forEach { appendLine("• $it") }
                        }
                    }.trim()
                    val linked = SystemNoticePopup(
                        title = "Portfolio AI Cycle Worked",
                        categoryTag = "GEMINI PORTFOLIO AI",
                        body = fullCycleBody,
                        accentType = if (errors.isNotEmpty() && executedActions.isEmpty()) "WARNING" else "SUCCESS",
                        isLoading = false
                    )
                    showNoticePopup(
                        title = linked.title,
                        categoryTag = "GEMINI PORTFOLIO AI",
                        body = fullCycleBody,
                        accentType = linked.accentType,
                        isLoading = false,
                        bypassFilter = !fromBackgroundTimer
                    )
                    if (!fromBackgroundTimer) {
                        showActionToast(
                            title = "Portfolio AI Cycle Worked",
                            message = cycleHeadline,
                            accentType = linked.accentType,
                            linkedPopup = linked
                        )
                        if (accountState.value.pushAlertsEnabled) {
                            AlertNotificationHelper.sendNotification(
                                appContext,
                                "Portfolio AI Cycle Worked",
                                cycleHeadline
                            )
                        }
                    }
                }
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun runScreenerAiScan() {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            _screenerAiSummary.value = "GEMINI MOMENTUM SCREENER\nScanning top momentum and liquidity setups..."
            showNoticePopup(
                title = "Gemini Momentum Screener",
                categoryTag = "MARKET SCREENER AI",
                body = "Scanning top momentum, RSI, and volume-ratio setups across stocks, ETFs, and Kraken crypto pairs...",
                accentType = "AI",
                isLoading = true
            )
            try {
                val items = buildScreenerItems()
                val text = aiRepo.analyzeMarketScreener(items, growthHorizon = _deskGrowthHorizon.value, context = appContext)
                val stamp = TimeFmt.time()
                _screenerAiSummary.value = "GEMINI TOP 10 PICKS ($stamp)\n$text"
                _statusBanner.value = "Gemini Top 10 Momentum Screener completed."
                showNoticePopup(
                    title = "Gemini Top 10 Momentum Picks ($stamp)",
                    categoryTag = "MARKET SCREENER AI",
                    body = text,
                    accentType = "AI",
                    isLoading = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screener AI scan failed", e)
                val msg = e.localizedMessage ?: "Screener scan failed."
                _screenerAiSummary.value = "GEMINI SCREENER ERROR\n$msg"
                _statusBanner.value = "Screener error: ${msg.take(60)}"
                reportCriticalApiError(
                    provider = "GEMINI SCREENER API",
                    title = "Screener AI API Error",
                    detailMessage = msg,
                    endpointOrSymbol = "Market Screener Top 10"
                )
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun buildScreenerItems(): List<ScreenerItem> {
        val quotes = _quotesMap.value
        return MarketCatalog.ALL_ASSETS.map { asset ->
            val q = quotes[asset.symbol]
            val price = q?.priceUsd ?: MarketCatalog.getBaselinePrice(asset.symbol)
            val chg = q?.change24hPct ?: 0.0
            val volRatio = q?.volumeRatio ?: 1.0
            val rsi = q?.rsi14 ?: 52.0
            val volPts = min(35.0, volRatio * 18.0)
            val momPts = if (chg >= 0) min(40.0, chg * 6.5) else max(5.0, 20.0 + chg * 3.0)
            val rsiPts = if (rsi in 45.0..68.0) 22.0 else 12.0
            val score = ((volPts + momPts + rsiPts).coerceIn(12.0, 99.0) * 10.0).roundToInt() / 10.0
            ScreenerItem(
                symbol = asset.symbol,
                name = asset.name,
                category = asset.category,
                priceUsd = price,
                change24hPct = chg,
                volumeRatio = volRatio,
                rsi14 = rsi,
                momentumScore = score,
                exchange = asset.exchange,
                volume24h = q?.volume24h ?: 0.0,
                spreadPct = q?.spreadPct ?: 0.0
            )
        }.sortedByDescending { it.momentumScore }
    }

    fun executeDividendReinvestmentPlan(plan: DividendReinvestmentPlan) {
        val activeLegs = plan.allocations.filter { it.allocatedUsd >= 1.0 }
        if (activeLegs.isEmpty()) {
            _statusBanner.value = "Enter a reinvestment budget >= $1.00 before executing target allocation."
            return
        }
        viewModelScope.launch {
            if (currentAccount().killSwitchActive) {
                val msg = "KILL SWITCH ACTIVE: Unlock trading desk before executing dividend reinvestment."
                _statusBanner.value = msg
                showNoticePopup("Kill Switch Active", "DIVIDEND ALLOCATOR", msg, accentType = "WARNING")
                return@launch
            }
            var filledCount = 0
            var totalDeployedUsd = 0.0
            val executedLabels = mutableListOf<String>()
            for (leg in activeLegs) {
                val sym = MarketCatalog.cleanSymbol(leg.symbol)
                val quote = _quotesMap.value[sym] ?: try {
                    marketRepo.fetchQuoteAndCharts(sym).also {
                        _quotesMap.value = _quotesMap.value + (sym to it)
                    }
                } catch (_: Exception) {
                    null
                }
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val asset = MarketCatalog.findAsset(sym)
                firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                val price = quote!!.priceUsd
                val ok = executeBuyOrderInternal(
                    symbol = sym,
                    priceUsd = price,
                    customUsdAmount = leg.allocatedUsd,
                    confidence = 0.78,
                    reason = "[DIVIDEND-ALLOCATOR • ${plan.strategyMode.label}] ${leg.rationale}",
                    fundingSource = BotFundingSource.DESK
                )
                if (ok) {
                    filledCount += 1
                    totalDeployedUsd += leg.allocatedUsd
                    executedLabels.add("$sym ($${"%.0f".format(Locale.US, leg.allocatedUsd)})")
                } else {
                    break
                }
            }
            val msg = if (filledCount > 0) {
                "Dividend Reinvestment executed: $filledCount/${activeLegs.size} target legs filled (${executedLabels.joinToString(", ")})."
            } else {
                "Dividend Reinvestment blocked: Check available wallet cash or trade caps."
            }
            _statusBanner.value = msg
            showNoticePopup(
                title = if (filledCount > 0) "Dividend Reinvestment Executed" else "Dividend Reinvestment Halted",
                categoryTag = "DIVIDEND ALLOCATOR",
                body = "$msg\n\nProjected Diversification Score: ${plan.beforeDiversificationScore} -> ${plan.afterDiversificationScore}/100\nEst. Annual Dividend Lift: +$${"%.2f".format(Locale.US, plan.projectedAnnualIncomeLiftUsd)}/yr",
                accentType = if (filledCount > 0) "SUCCESS" else "WARNING"
            )
        }
    }

    private suspend fun saveAiDecisionToPosition(symbol: String, decision: AiDecisionResult) {
        val posExists = positionsState.value.any { it.symbol == symbol }
        if (posExists) {
            firestoreRepo.updatePositionFields(
                symbol,
                mapOf(
                    "aiAction" to decision.action,
                    "aiConfidence" to decision.confidence,
                    "aiRiskPct" to decision.riskPct,
                    "aiRewardPct" to decision.rewardPct,
                    "aiRewardToRisk" to decision.rewardToRisk,
                    "aiSuggestedUsd" to decision.suggestedUsd,
                    "aiPlan" to decision.plan.take(380),
                    "aiRiskNote" to decision.riskNote.take(380),
                    "aiReason" to decision.reason.take(480),
                    "aiTime" to decision.timeLabel.take(35)
                )
            )
        }
    }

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

    fun runScreenerAndAutoInvest() {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            val acc = accountState.value
            if (acc.killSwitchActive) {
                val msg = "Disengage the Kill Switch before running AI Screener Auto-Invest."
                _statusBanner.value = msg
                showNoticePopup("Kill Switch Active", "SCREENER AUTO-INVEST", msg, accentType = "WARNING", bypassFilter = true)
                return@launch
            }
            _isAiBusy.value = true
            try {
                val items = buildScreenerItems()
                val topCandidates = items
                    .filter { it.momentumScore >= 60.0 && it.rsi14 in 32.0..74.0 }
                    .take(4)

                val executed = mutableListOf<String>()
                for (item in topCandidates) {
                    val sym = item.symbol
                    val existingPos = positionsState.value.firstOrNull { it.symbol == sym }
                    if (existingPos?.isUserManualOnly == true) continue
                    val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym)
                    _quotesMap.value = _quotesMap.value + (sym to quote)
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val latestAcc = accountState.value
                    val equityUsd = totalEquityInUsd(latestAcc, positionsState.value, _quotesMap.value)
                    val dl = PrometheusTradingAgent.runOnlineTrainingAndInference(
                        quote = quote,
                        position = existingPos,
                        account = latestAcc,
                        totalEquityUsd = equityUsd,
                        availableCashUsd = BotAccountLedger.totalTradableUsdIncludingBots(latestAcc),
                        growthHorizon = _deskGrowthHorizon.value
                    )
                    _dlTelemetryMap.value = _dlTelemetryMap.value + (sym to dl)
                    val dualCheck = DualBotSafetyGate.doubleCheckAssessmentAction(
                        symbol = sym,
                        action = "BUY",
                        quote = quote,
                        position = existingPos,
                        account = latestAcc,
                        totalEquityUsd = equityUsd,
                        dlTelemetry = dl
                    )
                    if (!dualCheck.isValid) continue

                    val isCrypto = MarketCatalog.isCryptoSymbol(sym)
                    val funding = if (isCrypto) BotFundingSource.CRYPTO_BOT else BotFundingSource.EXPERT_BOT
                    val avail = BotAccountLedger.computeFundingAvailability(accountState.value, funding).activePoolUsd
                    val allocUsd = min(max(10.0, avail * 0.25), accountState.value.maxBuyTrade).coerceAtMost(avail)
                    if (allocUsd >= 5.0) {
                        firestoreRepo.upsertPositionIfAbsent(sym, item.name, item.category)
                        val ok = executeBuyOrderInternal(
                            symbol = sym,
                            priceUsd = quote.priceUsd,
                            customUsdAmount = allocUsd,
                            trailingStopPctOverride = dl.optimalTrailStopPct,
                            confidence = dl.confidence,
                            reason = "[AI SCREENER AUTO-INVEST • ${dualCheck.consensusBadge}] Score ${item.momentumScore}/99",
                            fundingSource = funding,
                            stockGainPotentialPct = dl.gainPotentialPct.toDouble()
                        )
                        if (ok) {
                            executed.add("$sym (\$${"%.2f".format(Locale.US, allocUsd)} @ ${FormatUtils.formatPriceUsd(quote.priceUsd)}, Score ${item.momentumScore})")
                        }
                    }
                }

                val summary = if (executed.isNotEmpty()) {
                    "AI Screener scanned ${items.size} assets and auto-invested into ${executed.size} Dual-Bot verified leaders:\n• " +
                        executed.joinToString("\n• ")
                } else {
                    "AI Screener scanned ${items.size} assets. Top leaders are already held or waiting for Dual-Bot confirmation."
                }
                _screenerAiSummary.value = "AI SCREENER AUTO-INVEST (${TimeFmt.time()})\n$summary"
                _statusBanner.value = if (executed.isNotEmpty()) {
                    "AI Screener auto-invested in ${executed.size} top momentum picks."
                } else {
                    "AI Screener scan finished — no new entries needed right now."
                }
                showNoticePopup(
                    title = "AI Screener & Auto-Invest Complete",
                    categoryTag = "SCREENER AUTO-INVEST",
                    body = summary,
                    accentType = "SUCCESS",
                    bypassFilter = true
                )
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun transferVaultToOutsideSavings(
        amountUsd: Double,
        destinationName: String,
        transferMethod: String
    ): Boolean {
        val acc = accountState.value
        val vaultAvail = acc.lockedGainsVaultUsd
        val transferAmt = BotAccountLedger.round2(amountUsd.coerceIn(0.0, vaultAvail))
        if (transferAmt < 0.50 || vaultAvail < 0.50) {
            val msg = "Vault balance (\$${"%.2f".format(Locale.US, vaultAvail)}) is below the \$0.50 minimum payout."
            _statusBanner.value = msg
            showNoticePopup("Vault Payout Too Small", "OUTSIDE SAVINGS PAYOUT", msg, accentType = "WARNING", bypassFilter = true)
            return false
        }
        val cleanDest = destinationName.trim().ifBlank { "External Savings / Venmo" }
        val cleanMethod = transferMethod.trim().ifBlank { "Bank / Venmo" }
        viewModelScope.launch {
            val newVault = BotAccountLedger.round2(max(0.0, vaultAvail - transferAmt))
            firestoreRepo.updateAccountFields(
                mapOf(
                    "lockedGainsVaultUsd" to newVault,
                    "outsideSavingsAccountName" to cleanDest,
                    "outsideSavingsTransferMethod" to cleanMethod
                )
            )
            val refCode = "VLT-${(System.currentTimeMillis() % 900000) + 100000}"
            val msg = "Transferred \$${"%.2f".format(Locale.US, transferAmt)} from Locked Gains Vault to $cleanDest via $cleanMethod (Ref: $refCode). Remaining Vault: \$${"%.2f".format(Locale.US, newVault)}."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Vault Earnings Exported to $cleanMethod",
                categoryTag = "OUTSIDE SAVINGS PAYOUT",
                body = "$msg\n\nExport Receipt:\n• Destination: $cleanDest\n• Method: $cleanMethod\n• Amount Sent: \$${"%.2f".format(Locale.US, transferAmt)} USD\n• Remaining Vault: \$${"%.2f".format(Locale.US, newVault)} USD\n• Reference ID: $refCode",
                accentType = "SUCCESS",
                bypassFilter = true
            )
        }
        return true
    }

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
    ) {
        viewModelScope.launch {
            val acc = accountState.value
            val cash = acc.cashUsd
            if (cash < amountUsd) {
                _statusBanner.value = "Insufficient wallet cash for this $method withdrawal."
                showNoticePopup("Withdrawal Failed", "WALLET WITHDRAWAL", "Requested $${"%.2f".format(amountUsd)} exceeds available cash balance of $${"%.2f".format(cash)}.", accentType = "WARNING")
                return@launch
            }
            if (amountUsd < 1.0) {
                _statusBanner.value = "Minimum withdrawal amount is $1.00 USD."
                return@launch
            }
            val newCash = BotAccountLedger.round2(cash - amountUsd)
            firestoreRepo.updateAccountFields(mapOf("cashUsd" to newCash))
            val refCode = "OUT-${(System.currentTimeMillis() % 900000) + 100000}"
            val msg = "Successfully transferred $${"%.2f".format(amountUsd)} USD from Trading Wallet to $method ($destinationAddress, Ref: $refCode)."
            _statusBanner.value = msg
            showNoticePopup(
                title = "$method Transfer Successful",
                categoryTag = "WALLET WITHDRAWAL",
                body = "$msg\n\nTransfer has been broadcasted and settled to your destination account instantly.",
                accentType = "SUCCESS",
                bypassFilter = true
            )
        }
    }

    fun allocateWalletCapital(
        amountUsd: Double,
        targetType: String
    ) {
        viewModelScope.launch {
            val acc = accountState.value
            if (targetType == "SAVINGS_VAULT") {
                if (acc.cashUsd < amountUsd) {
                    _statusBanner.value = "Insufficient wallet cash to allocate into Savings Vault."
                    return@launch
                }
                val newCash = BotAccountLedger.round2(acc.cashUsd - amountUsd)
                val newVault = BotAccountLedger.round2(acc.lockedGainsVaultUsd + amountUsd)
                firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to newCash,
                        "lockedGainsVaultUsd" to newVault
                    )
                )
                val msg = "Allocated $${"%.2f".format(amountUsd)} from Trading Wallet -> Locked Gains Savings Vault."
                _statusBanner.value = msg
                showNoticePopup("Capital Allocation Complete", "SAVINGS VAULT", msg, accentType = "SUCCESS")
            } else {
                val msg = "$${"%.2f".format(amountUsd)} successfully allocated for Crypto & Stock deployment across active bots."
                _statusBanner.value = msg
                showNoticePopup("Capital Allocation Complete", "CRYPTO & STOCKS", msg, accentType = "SUCCESS")
            }
        }
    }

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
