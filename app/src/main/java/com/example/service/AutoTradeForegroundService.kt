package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AiFullControlPreferences
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.AiTradingRepository
import com.example.data.AlertNotificationHelper
import com.example.data.AlpacaBrokerClient
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoFastBotPreferences
import com.example.data.CryptoToStockRotationEngine
import com.example.data.CryptoToStockRotationPreferences
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.DualVenueExecutionAndTransferEngine
import com.example.data.ExecutionBrokerVenue
import com.example.data.FirestoreRepository
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonPreferences
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenPairSpec
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketQuoteSummary
import com.example.data.NotificationPreferencesStore
import com.example.data.PortfolioPosition
import com.example.data.PreTradeFundsGuard
import com.example.data.ProfitFirstBotPreferences
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.CrossAssetVolatilityAssessment
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusPersonalityEngine
import com.example.data.PrometheusPersonalityStore
import com.example.data.PrometheusTranchePreferences
import com.example.data.SlippageAndAuditTracker
import com.example.data.StockExecutionSessionRouter
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.TradeRecord
import com.example.data.TradingCloudRepository
import com.example.data.UserAccount
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val SERVICE_TAG = "AutoTradeFgService"

object AutoTradeCoordinator {
    private const val PREFS_NAME = "averagejoetrading_247_prefs"
    private const val KEY_ALWAYS_ON = "always_on_247_enabled"
    private const val KEY_DEFAULT_BOTS_MIGRATED = "default_bots_activated_v1"

    val tradeMutex = Mutex()
    @Volatile
    var lastAutoCycleEpochMs: Long = 0L
    @Volatile
    var lastForegroundHeartbeatMs: Long = 0L
    @Volatile
    var lastRecordedEquityUsd: Double = 0.0

    private val _isAlwaysOnEnabled = MutableStateFlow(true)
    val isAlwaysOnEnabled: StateFlow<Boolean> = _isAlwaysOnEnabled.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _serviceStatusText = MutableStateFlow("24/7 Auto-Trade Service standby")
    val serviceStatusText: StateFlow<String> = _serviceStatusText.asStateFlow()

    fun initFromContext(context: Context): Boolean {
        val enabled = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALWAYS_ON, true)
        _isAlwaysOnEnabled.value = enabled
        return enabled
    }

    fun hasMigratedDefaultBots(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEFAULT_BOTS_MIGRATED, false)

    fun markDefaultBotsMigrated(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DEFAULT_BOTS_MIGRATED, true)
            .apply()
    }

    fun setAlwaysOnEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALWAYS_ON, enabled)
            .apply()
        _isAlwaysOnEnabled.value = enabled
        if (enabled) {
            startIfEnabled(appCtx)
        } else {
            _serviceStatusText.value = "24/7 Background Service paused by user"
            stopService(appCtx)
        }
    }

    fun startIfEnabled(context: Context) {
        val appCtx = context.applicationContext
        if (!initFromContext(appCtx)) return
        if (FirebaseApp.getApps(appCtx).isEmpty()) return
        if (Firebase.auth.currentUser == null) return
        try {
            val intent = Intent(appCtx, AutoTradeForegroundService::class.java)
            ContextCompat.startForegroundService(appCtx, intent)
        } catch (e: Exception) {
            Log.w(SERVICE_TAG, "Unable to start foreground service right now: ${e.message}")
            _serviceStatusText.value = "24/7 BG starts when app is active"
        }
    }

    fun stopService(context: Context) {
        val appCtx = context.applicationContext
        try {
            appCtx.stopService(Intent(appCtx, AutoTradeForegroundService::class.java))
        } catch (_: Exception) {
        }
        _isServiceRunning.value = false
    }

    internal fun markServiceRunning(running: Boolean, status: String? = null) {
        _isServiceRunning.value = running
        if (!status.isNullOrBlank()) {
            _serviceStatusText.value = status
        }
    }

    internal fun updateStatus(status: String) {
        _serviceStatusText.value = status
    }
}

class AutoTradeForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    private lateinit var firestoreRepo: TradingCloudRepository
    private val marketRepo = MarketDataRepository()
    private val aiRepo = AiTradingRepository()
    private val krakenClient = KrakenExchangeClient()
    private val alpacaClient = AlpacaBrokerClient()
    @Volatile
    private var latestBgQuotesMap: Map<String, MarketQuoteSummary> = emptyMap()
    @Volatile
    private var latestBgTrades: List<TradeRecord> = emptyList()
    @Volatile
    private var lastBgAlpacaReconcileMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        KrakenExchangeClient.syncFromPreferences(applicationContext)
        AlpacaBrokerClient.syncFromPreferences(applicationContext)
        firestoreRepo = FirestoreRepository(applicationContext)
        ensureServiceChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AutoTradeCoordinator.initFromContext(applicationContext)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotification = buildNotification(
            title = "AverageJoeTrading • 24/7 Auto-Bots Active",
            content = AutoTradeCoordinator.serviceStatusText.value
        )

        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, SERVICE_NOTIFICATION_ID, initialNotification, fgType)
            AutoTradeCoordinator.markServiceRunning(true, "24/7 Bots active • monitoring live 1m feeds")
        } catch (e: Exception) {
            Log.e(SERVICE_TAG, "startForeground failed", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (loopJob?.isActive != true) {
            loopJob = serviceScope.launch {
                runContinuousBotLoop()
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(SERVICE_TAG, "Foreground dataSync time quota reached (fgsType=$fgsType); stopping gracefully.")
        AutoTradeCoordinator.markServiceRunning(false, "24/7 BG paused (OS dataSync quota) • resumes on open")
        loopJob?.cancel()
        stopSelf(startId)
    }

    override fun onDestroy() {
        loopJob?.cancel()
        serviceScope.cancel()
        AutoTradeCoordinator.markServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun runContinuousBotLoop() {
        // Brief initial delay so ViewModel launch finishes initial seed without contention
        delay(8_000L)
        while (serviceScope.isActive) {
            try {
                if (!AutoTradeCoordinator.isAlwaysOnEnabled.value) {
                    stopSelf()
                    break
                }
                if (Firebase.auth.currentUser != null) {
                    executeBackgroundBotCycle()
                } else {
                    updateOngoingNotification(
                        title = "AverageJoeTrading • Waiting for Sign-In",
                        content = "Open app to sign in so 24/7 bots can resume trading."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SERVICE_TAG, "Background bot cycle error", e)
                updateOngoingNotification(
                    title = "AverageJoeTrading • 24/7 Bots Active",
                    content = "Retrying next 1m cycle (${e.localizedMessage?.take(48) ?: "network"})"
                )
            }
            delay(CYCLE_INTERVAL_MS)
        }
    }

    private suspend fun executeBackgroundBotCycle() {
        AutoTradeCoordinator.tradeMutex.withLock {
            val nowMs = System.currentTimeMillis()
            if (nowMs - AutoTradeCoordinator.lastForegroundHeartbeatMs < 15_000L) {
                return@withLock
            }
            if (nowMs - AutoTradeCoordinator.lastAutoCycleEpochMs < MIN_CYCLE_COOLDOWN_MS) {
                return@withLock
            }
            AutoTradeCoordinator.lastAutoCycleEpochMs = nowMs

            if (!firestoreRepo.isSessionCurrent()) {
                val activeUid = Firebase.auth.currentUser?.uid
                if (activeUid.isNullOrBlank()) {
                    AutoTradeCoordinator.updateStatus("24/7 Service waiting for active account session")
                    stopSelf()
                    return@withLock
                }
                firestoreRepo = FirestoreRepository(applicationContext)
            }

            var account = firestoreRepo.fetchAccountOnceStrict().getOrNull() ?: return@withLock
            var positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { return@withLock }
            val alerts = firestoreRepo.fetchAlertsOnce()
            val limitOrders = firestoreRepo.fetchActiveLimitOrdersOnceStrict().getOrElse { return@withLock }

            if (account.killSwitchActive) {
                val pausedText = "Kill Switch Active • Auto-trade bots paused"
                AutoTradeCoordinator.updateStatus(pausedText)
                updateOngoingNotification("AverageJoeTrading • Paused", pausedText)
                return@withLock
            }
            if (account.executionMode.equals("CLOUD", ignoreCase = true)) {
                val cloudText = "Cloud Server Mode Active • Phone 24/7 standing by"
                AutoTradeCoordinator.updateStatus(cloudText)
                updateOngoingNotification("AverageJoeTrading • Cloud Mode", cloudText)
                return@withLock
            }

            val activeUid = firestoreRepo.boundUid
            val notifPrefs = NotificationPreferencesStore.load(applicationContext)
            val profitBotOn = ProfitFirstBotPreferences.isBotEnabled(applicationContext, activeUid)
            val activeInvestorId = ProfitFirstBotPreferences.getActiveInvestorId(applicationContext, activeUid)
            val activeProfile = InvestorPortfoliosCatalog.findProfile(activeInvestorId)
            val unconstrained = ProfitFirstBotPreferences.isUnconstrainedMode(applicationContext, activeUid)
            val profitAggression = ProfitFirstBotPreferences.getAggression(applicationContext, activeUid)
            val profitMode = ProfitFirstBotPreferences.getBotMode(applicationContext, activeUid)

            val cryptoConfig = CryptoFastBotPreferences.load(applicationContext, activeUid)
            val trackedSyms = positions.map { it.symbol }
            val limitSyms = limitOrders.map { it.symbol }
            val profileSyms = activeProfile.holdings.map { it.symbol }
            val alphaBenchmarks = listOf("BTC", "ETH", "NVDA", "TSLA", "SOL", "PLTR", "AAPL", "SPY")
            val allSyms = (trackedSyms + limitSyms + profileSyms + cryptoConfig.selectedPairs + alphaBenchmarks).distinct()

            val quotesMap = HashMap<String, MarketQuoteSummary>(allSyms.size)
            for (sym in allSyms) {
                try {
                    quotesMap[sym] = marketRepo.fetchQuoteAndCharts(sym)
                } catch (_: Exception) {
                }
            }
            if (!SyncDiagnostics.hasAnyProviderQuote(quotesMap)) {
                AutoTradeCoordinator.updateStatus("24/7 Service holding: no live provider quotes")
                return@withLock
            }
            latestBgQuotesMap = quotesMap
            if (AlpacaBrokerClient.isCredentialsConfigured()) {
                try {
                    alpacaClient.fetchClock(AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            if (System.currentTimeMillis() - AutoTradeCoordinator.lastForegroundHeartbeatMs < 15_000L) {
                return@withLock
            }

            // Re-fetch fresh account and positions AFTER the network quote loop so stale cash is never written back
            account = firestoreRepo.fetchAccountOnceStrict().getOrNull() ?: return@withLock
            positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { return@withLock }
            if (account.killSwitchActive || !firestoreRepo.isSessionCurrent()) return@withLock

            if (AlpacaBrokerClient.isCredentialsConfigured() &&
                (AlpacaBrokerClient.isPaperAutoRoutingEnabled(applicationContext) ||
                    AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext)) &&
                System.currentTimeMillis() - lastBgAlpacaReconcileMs >= 60_000L
            ) {
                val (recAccount, recPositions) = reconcileBgAlpacaOrdersAndPositions(account, positions)
                account = recAccount
                positions = recPositions
            }

            val fxRates = marketRepo.fetchFxRates()
            val totalCash = computeCashUsd(account, fxRates)
            val totalHoldings = computeHoldingsUsd(positions, quotesMap)
            val equityUsd = totalCash + totalHoldings

            if (AutoTradeCoordinator.lastRecordedEquityUsd <= 0.0) {
                AutoTradeCoordinator.lastRecordedEquityUsd = equityUsd
            } else {
                val eqChangePct = abs(equityUsd - AutoTradeCoordinator.lastRecordedEquityUsd) / AutoTradeCoordinator.lastRecordedEquityUsd
                if (eqChangePct >= 0.20) {
                    Log.i(SERVICE_TAG, "Account equity changed by ${"%.1f".format(eqChangePct * 100)}% (>20%). Forcing immediate portfolio cycle!")
                    AutoTradeCoordinator.lastRecordedEquityUsd = equityUsd
                    AutoTradeCoordinator.lastAutoCycleEpochMs = 0L
                }
            }

            // Check daily loss guardrail
            val today = TimeFmt.date()
            if (account.dailyDate != today) {
                firestoreRepo.updateAccountFields(
                    mapOf("dailyDate" to today, "dailyStartEquityUsd" to equityUsd)
                )
                account = account.copy(dailyDate = today, dailyStartEquityUsd = equityUsd)
            } else {
                val dailyLoss = max(0.0, account.dailyStartEquityUsd - equityUsd)
                if ((account.autoTradeEnabled || profitBotOn) && dailyLoss >= account.dailyLossLimit) {
                    firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to false))
                    ProfitFirstBotPreferences.setBotEnabled(applicationContext, false, firestoreRepo.boundUid)
                    val formattedLoss = "%.2f".format(dailyLoss)
                    val msg = "DAILY LOSS CAP HIT (-\$$formattedLoss): 24/7 bots paused."
                    AutoTradeCoordinator.updateStatus(msg)
                    updateOngoingNotification("AverageJoeTrading • Risk Guard", msg)
                    if (account.pushAlertsEnabled && notifPrefs.androidPushRiskGuards) {
                        AlertNotificationHelper.sendNotification(applicationContext, "AverageJoeTrading Risk Guard", msg)
                    }
                    return@withLock
                }
            }

            // Check Trailing Equity Drawdown Circuit Breaker
            if (equityUsd > 0.0) {
                val curDd = DrawdownCircuitBreakerPreferences.load(applicationContext, firestoreRepo.boundUid)
                val ddOutcome = DrawdownCircuitBreaker.evaluateEquity(
                    current = curDd,
                    equityUsd = equityUsd,
                    nowEpochMs = System.currentTimeMillis(),
                    nowLabel = TimeFmt.dateTime()
                )
                val savedDd = DrawdownCircuitBreakerPreferences.save(applicationContext, firestoreRepo.boundUid, ddOutcome.state)
                if (DrawdownCircuitBreaker.blocksBuyOrders(savedDd)) {
                    if (ddOutcome.newlyTripped) {
                        firestoreRepo.updateAccountFields(
                            mapOf("autoTradeEnabled" to false, "killSwitchActive" to true)
                        )
                        ProfitFirstBotPreferences.setBotEnabled(applicationContext, false, firestoreRepo.boundUid)
                        firestoreRepo.logAuditEvent(
                            eventType = "KILL_SWITCH",
                            actor = "PHONE_BG_SERVICE",
                            symbol = "PORTFOLIO",
                            summary = "BG DRAWDOWN BREAKER TRIPPED (-${"%.2f".format(Locale.US, savedDd.drawdownPct)}%)",
                            detail = savedDd.tripReason,
                            timeLabel = TimeFmt.dateTime()
                        )
                        if (account.pushAlertsEnabled && notifPrefs.androidPushRiskGuards) {
                            AlertNotificationHelper.sendNotification(
                                applicationContext,
                                "AverageJoeTrading Drawdown Breaker",
                                savedDd.tripReason
                            )
                        }
                    }
                    val ddMsg = "DRAWDOWN BREAKER (-${"%.2f".format(Locale.US, savedDd.drawdownPct)}%) • 24/7 Bots Halted"
                    AutoTradeCoordinator.updateStatus(ddMsg)
                    updateOngoingNotification("AverageJoeTrading • Drawdown Halted", ddMsg)
                    return@withLock
                }
            }

            val executedEvents = mutableListOf<String>()

            // 1. Evaluate Trailing Stops, Fixed Stop-Loss, and Take-Profit Exits
            val mutablePositions = positions.toMutableList()
            for (i in mutablePositions.indices) {
                val pos = mutablePositions[i]
                if (pos.quantity <= 0.0) continue
                val quote = quotesMap[pos.symbol] ?: continue
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val px = quote.priceUsd

                var activePos = pos
                if (pos.trailingArmed && pos.trailingPct > 0.0) {
                    val adaptive = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
                        pos = pos,
                        currentPriceUsd = px,
                        quote = quote,
                        account = account
                    )
                    if (adaptive.didUpdateFields) {
                        activePos = pos.copy(
                            trailingPct = adaptive.effectiveTrailPct,
                            trailingHwmUsd = adaptive.newHwmUsd,
                            trailingTriggerUsd = adaptive.newTriggerUsd
                        )
                        mutablePositions[i] = activePos
                        firestoreRepo.updatePositionFields(
                            pos.symbol,
                            mapOf(
                                "trailingPct" to adaptive.effectiveTrailPct,
                                "trailingHwmUsd" to adaptive.newHwmUsd,
                                "trailingTriggerUsd" to adaptive.newTriggerUsd
                            )
                        )
                    }
                    if (adaptive.shouldTriggerSell) {
                        val sold = performBgSell(
                            account = account,
                            position = activePos,
                            priceUsd = px,
                            customUsd = null,
                            sellAll = true,
                            orderType = "TRAILING_STOP",
                            confidence = pos.aiConfidence,
                            reason = "[24/7 BG] ${adaptive.reason}"
                        )
                        if (sold != null) {
                            account = sold.first
                            mutablePositions[i] = sold.second
                            executedEvents.add("TRAIL-SELL ${pos.symbol}")
                            continue
                        }
                    }
                }

                if (account.autoSellEnabled && pos.entryPriceUsd > 0.0) {
                    val pnlPct = ((px - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0
                    val effSl = if (pos.customStopLossPct > 0.0) pos.customStopLossPct else account.stopLossPct
                    if (pnlPct <= -abs(effSl)) {
                        val sold = performBgSell(
                            account = account,
                            position = pos,
                            priceUsd = px,
                            customUsd = null,
                            sellAll = true,
                            orderType = "STOP_LOSS",
                            confidence = pos.aiConfidence,
                            reason = "[24/7 BG] Auto Stop-Loss (${"%+.2f".format(pnlPct)}%)"
                        )
                        if (sold != null) {
                            account = sold.first
                            mutablePositions[i] = sold.second
                            executedEvents.add("SL-SELL ${pos.symbol}")
                            continue
                        }
                    }
                }

                if (pos.entryPriceUsd > 0.0) {
                    val pnlPct = ((px - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0
                    val uidBg = firestoreRepo.boundUid
                    val isLivePosSymbol = KrakenExchangeClient.isLiveModeEnabled(applicationContext) &&
                        MarketCatalog.isCryptoSymbol(pos.symbol)
                    val bgPairSpec = if (isLivePosSymbol && pnlPct >= 1.2) {
                        try {
                            krakenClient.getOrFetchPairSpec(pos.symbol)
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                    val trancheTaken = PrometheusTranchePreferences.isTrancheTakenForEntry(
                        applicationContext,
                        uidBg,
                        pos.symbol,
                        pos.entryPriceUsd
                    ) || PrometheusDisciplinedAllocator.hasTakenStagedTrancheInTrades(pos.symbol, latestBgTrades)
                    val trancheDecision = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
                        pos = activePos,
                        currentPriceUsd = px,
                        account = account,
                        trancheAlreadyTaken = trancheTaken,
                        isLiveExchangeOrder = isLivePosSymbol,
                        krakenOrderMinUnits = bgPairSpec?.orderMin ?: 0.0,
                        krakenCostMinUsd = bgPairSpec?.costMin ?: 0.0
                    )
                    if (trancheDecision.shouldExecuteTrancheSell) {
                        val soldTranche = performBgSell(
                            account = account,
                            position = pos,
                            priceUsd = px,
                            customUsd = trancheDecision.sellNotionalUsd,
                            sellAll = false,
                            orderType = "TAKE_PROFIT",
                            confidence = pos.aiConfidence,
                            reason = trancheDecision.reason
                        )
                        if (soldTranche != null) {
                            PrometheusTranchePreferences.markTrancheTaken(applicationContext, uidBg, pos.symbol, pos.entryPriceUsd)
                            account = soldTranche.first
                            var runnerPos = soldTranche.second
                            if (runnerPos.quantity > 0.0) {
                                runnerPos = runnerPos.copy(
                                    trailingArmed = true,
                                    trailingPct = trancheDecision.recommendedRunnerTrailPct,
                                    trailingHwmUsd = trancheDecision.recommendedRunnerHwmUsd,
                                    trailingTriggerUsd = trancheDecision.recommendedRunnerTriggerUsd
                                )
                                firestoreRepo.updatePositionFields(
                                    pos.symbol,
                                    mapOf(
                                        "trailingArmed" to true,
                                        "trailingPct" to runnerPos.trailingPct,
                                        "trailingHwmUsd" to runnerPos.trailingHwmUsd,
                                        "trailingTriggerUsd" to runnerPos.trailingTriggerUsd
                                    )
                                )
                            }
                            mutablePositions[i] = runnerPos
                            executedEvents.add("TRANCHE-50% ${pos.symbol}")
                            continue
                        }
                    } else if (trancheDecision.armRunnerStopOnly) {
                        PrometheusTranchePreferences.markTrancheTaken(applicationContext, uidBg, pos.symbol, pos.entryPriceUsd)
                        val armedRunner = pos.copy(
                            trailingArmed = true,
                            trailingPct = trancheDecision.recommendedRunnerTrailPct,
                            trailingHwmUsd = trancheDecision.recommendedRunnerHwmUsd,
                            trailingTriggerUsd = trancheDecision.recommendedRunnerTriggerUsd
                        )
                        firestoreRepo.updatePositionFields(
                            pos.symbol,
                            mapOf(
                                "trailingArmed" to true,
                                "trailingPct" to armedRunner.trailingPct,
                                "trailingHwmUsd" to armedRunner.trailingHwmUsd,
                                "trailingTriggerUsd" to armedRunner.trailingTriggerUsd
                            )
                        )
                        mutablePositions[i] = armedRunner
                    }

                    val effTargetGain = when {
                        pos.targetGainPct > 0.0 -> pos.targetGainPct
                        account.autoSellEnabled && account.autoSellTargetPct > 0.0 -> account.autoSellTargetPct
                        else -> 0.0
                    }
                    if (effTargetGain > 0.0 && pnlPct >= effTargetGain) {
                        val sold = performBgSell(
                            account = account,
                            position = pos,
                            priceUsd = px,
                            customUsd = null,
                            sellAll = true,
                            orderType = "TARGET_GAIN",
                            confidence = pos.aiConfidence,
                            reason = "[24/7 BG] Target Gain +${"%.1f".format(effTargetGain)}% (${"%+.2f".format(pnlPct)}%)"
                        )
                        if (sold != null) {
                            account = sold.first
                            mutablePositions[i] = sold.second
                            executedEvents.add("TP-TARGET-GAIN ${pos.symbol}")
                            continue
                        }
                    }
                }
            }

            // 2. Evaluate Active Price / RSI Alerts
            for (alert in alerts) {
                if (!alert.active) continue
                val q = quotesMap[alert.symbol] ?: continue
                if (!SyncDiagnostics.isProviderQuote(q)) continue
                val price = q.priceUsd
                val rsi = q.rsi14 ?: 50.0
                val hit = when (alert.conditionType) {
                    "PRICE_ABOVE" -> price >= alert.threshold
                    "PRICE_BELOW" -> price <= alert.threshold
                    "RSI_ABOVE" -> rsi >= alert.threshold
                    "RSI_BELOW" -> rsi <= alert.threshold
                    else -> false
                }
                if (hit) {
                    val stamp = TimeFmt.time()
                    firestoreRepo.updatePriceAlert(
                        alert.id,
                        mapOf(
                            "active" to false,
                            "triggeredCount" to (alert.triggeredCount + 1),
                            "lastTriggeredLabel" to stamp
                        )
                    )
                    if (account.pushAlertsEnabled && notifPrefs.androidPushPriceAlerts) {
                        val msg = "${alert.symbol} hit ${alert.conditionType.replace('_', ' ')} ${alert.threshold} (Now ${FormatUtils.formatPriceUsd(price)})"
                        AlertNotificationHelper.sendNotification(applicationContext, "24/7 Alert: ${alert.symbol}", msg)
                    }
                }
            }

            // 2B. Evaluate Target-Price Buy & Sell Limit Orders 24/7
            for (ord in limitOrders) {
                if (ord.status != "ACTIVE" || ord.id.isBlank()) continue
                val q = quotesMap[ord.symbol] ?: continue
                if (!SyncDiagnostics.isProviderQuote(q)) continue
                val px = q.priceUsd
                val hit = when (ord.triggerCondition) {
                    "AT_OR_ABOVE" -> px >= ord.targetPriceUsd
                    "AT_OR_BELOW" -> px <= ord.targetPriceUsd
                    else -> false
                }
                if (!hit) continue

                val condLabel = if (ord.triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                val reasonStr = "[24/7 LIMIT] Target ${ord.side} hit $condLabel ${FormatUtils.formatPriceUsd(ord.targetPriceUsd)}"
                var filled = false
                if (ord.side == "BUY") {
                    val asset = MarketCatalog.findAsset(ord.symbol)
                    firestoreRepo.upsertPositionIfAbsent(ord.symbol, asset.name, asset.category)
                    positions = firestoreRepo.fetchPositionsOnce()
                    val pos = positions.firstOrNull { it.symbol == ord.symbol }
                    val desiredUsd = when {
                        ord.orderUnits > 0.0 -> ord.orderUnits * px
                        ord.orderUsdAmount > 0.0 -> ord.orderUsdAmount
                        else -> min(account.maxBuyTrade, account.cashUsd * 0.1)
                    }
                    val bought = performBgBuy(
                        account = account,
                        symbol = ord.symbol,
                        existingPos = pos,
                        priceUsd = px,
                        usdAmount = desiredUsd,
                        trailPctOverride = ord.trailingStopPct,
                        confidence = 0.0,
                        reason = reasonStr,
                        orderTypeOverride = "LIMIT_BUY"
                    )
                    if (bought != null) {
                        account = bought
                        filled = true
                        executedEvents.add("LIMIT-BUY ${ord.symbol}")
                    }
                } else {
                    val pos = positions.firstOrNull { it.symbol == ord.symbol && it.quantity > 0.0 }
                    if (pos != null) {
                        val customSellUsd = when {
                            ord.sellAll -> null
                            ord.orderUnits > 0.0 -> ord.orderUnits * px
                            ord.orderUsdAmount > 0.0 -> ord.orderUsdAmount
                            else -> null
                        }
                        val sold = performBgSell(
                            account = account,
                            position = pos,
                            priceUsd = px,
                            customUsd = customSellUsd,
                            sellAll = ord.sellAll,
                            orderType = "LIMIT_SELL",
                            confidence = 0.0,
                            reason = reasonStr
                        )
                        if (sold != null) {
                            account = sold.first
                            filled = true
                            executedEvents.add("LIMIT-SELL ${ord.symbol}")
                        }
                    }
                }
                if (filled) {
                    val stamp = TimeFmt.dateTime()
                    firestoreRepo.updateLimitOrder(
                        ord.id,
                        mapOf(
                            "status" to "FILLED",
                            "executedPriceUsd" to px,
                            "executedTimeLabel" to stamp
                        )
                    )
                }
            }

            account = firestoreRepo.fetchAccountOnce() ?: account
            positions = firestoreRepo.fetchPositionsOnce()
            val refreshedEquity = computeCashUsd(account, fxRates) + computeHoldingsUsd(positions, quotesMap)

            val bgTrades = withTimeoutOrNull(2_000L) { firestoreRepo.observeTrades().first() } ?: latestBgTrades
            latestBgTrades = bgTrades
            val bgBreakerNow = DrawdownCircuitBreakerPreferences.load(applicationContext, firestoreRepo.boundUid)

            val bgResetEpochMs = applicationContext
                .getSharedPreferences("alphanode_prometheus_prefs", Context.MODE_PRIVATE)
                .getLong("report_reset_epoch_ms", 0L)
            val fullAiControl = AiFullControlPreferences.isFullControlEnabled(applicationContext, firestoreRepo.boundUid)
            val preAssessment = if (fullAiControl) {
                AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
                    account = account,
                    positions = positions,
                    quotesMap = quotesMap,
                    fullControlActive = true,
                    trades = bgTrades,
                    drawdownBreaker = bgBreakerNow,
                    isLiveMode = KrakenExchangeClient.isLiveModeEnabled(applicationContext),
                    liveSessionResetEpochMs = bgResetEpochMs
                )
            } else {
                null
            }

            val effProfile = if (preAssessment != null) {
                InvestorPortfoliosCatalog.findProfile(preAssessment.chosenExpertInvestorId)
            } else {
                activeProfile
            }
            val effUnconstrained = if (preAssessment != null) true else unconstrained
            val effProfitAggression = preAssessment?.chosenExpertAggression ?: profitAggression
            val effProfitMode = preAssessment?.chosenExpertMode ?: profitMode
            val expertHorizon = preAssessment?.chosenExpertHorizon ?: GrowthHorizonPreferences.getExpertBotHorizon(applicationContext)
            val deskHorizon = preAssessment?.chosenExpertHorizon ?: GrowthHorizonPreferences.getDeskHorizon(applicationContext)
            val cryptoHorizon = preAssessment?.chosenCryptoHorizon ?: GrowthHorizonPreferences.getCryptoBotHorizon(applicationContext)
            val effCryptoConfig = if (preAssessment != null) {
                cryptoConfig.copy(
                    strategy = preAssessment.chosenCryptoStrategy,
                    aggression = preAssessment.chosenCryptoAggression,
                    orderSizeUsd = preAssessment.chosenCryptoOrderSizeUsd,
                    takeProfitPct = preAssessment.chosenCryptoTpPct,
                    trailingStopPct = preAssessment.chosenCryptoTrailPct
                )
            } else {
                cryptoConfig
            }

            // 3. Execute Autonomous Bot Decisions (Profit-First Bot & Portfolio Auto-Trade Bot)
            if (profitBotOn || fullAiControl) {
                val expertPoolUsd = BotAccountLedger.computeFundingAvailability(
                    account = account,
                    source = BotFundingSource.EXPERT_BOT,
                    positions = positions,
                    quotesMap = quotesMap,
                    reserveUsdBuffer = true,
                    alpacaSnapshot = AlpacaBrokerClient.accountSnapshotFlow.value
                ).activePoolUsd
                val report = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
                    profile = effProfile,
                    allowCrossMarketAlpha = effUnconstrained,
                    quotesMap = quotesMap,
                    positions = positions,
                    account = account,
                    totalEquityUsd = refreshedEquity,
                    availableCashUsd = expertPoolUsd,
                    aggression = effProfitAggression,
                    botMode = effProfitMode,
                    growthHorizon = expertHorizon,
                    trades = bgTrades
                )
                for (plan in report.plans.filter { it.action == "SELL" }) {
                    val quote = quotesMap[plan.symbol]
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val pos = positions.firstOrNull { it.symbol == plan.symbol && it.quantity > 0.0 } ?: continue
                    val px = quote!!.priceUsd
                    val sold = performBgSell(
                        account = account,
                        position = pos,
                        priceUsd = px,
                        customUsd = plan.usdAmount,
                        sellAll = false,
                        orderType = "MARKET",
                        confidence = plan.confidence,
                        reason = "[24/7 PROFIT-BOT • ${activeProfile.investorName}] ${plan.reason}"
                    )
                    if (sold != null) {
                        account = sold.first
                        positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                        executedEvents.add("SELL ${plan.symbol}")
                    }
                }
                for (plan in report.plans.filter { it.action == "BUY" }) {
                    val quote = quotesMap[plan.symbol]
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val px = quote!!.priceUsd
                    val asset = MarketCatalog.findAsset(plan.symbol)
                    firestoreRepo.upsertPositionIfAbsent(plan.symbol, asset.name, asset.category)
                    positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                    val pos = positions.firstOrNull { it.symbol == plan.symbol }
                    val bgFundingSource = if (plan.usedCryptoFunds || MarketCatalog.isCryptoSymbol(plan.symbol)) {
                        BotFundingSource.EXPERT_CRYPTO_BOT
                    } else {
                        BotFundingSource.EXPERT_BOT
                    }
                    val bought = performBgBuy(
                        account = account,
                        symbol = plan.symbol,
                        existingPos = pos,
                        priceUsd = px,
                        usdAmount = plan.usdAmount,
                        trailPctOverride = plan.trailStopPct,
                        confidence = plan.confidence,
                        reason = "[24/7 PROFIT-BOT • ${activeProfile.investorName}] ${plan.reason}",
                        fundingSource = bgFundingSource,
                        stockGainPotentialPct = plan.gainPotentialPct.toDouble()
                    )
                    if (bought != null) {
                        account = bought
                        positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                        executedEvents.add("BUY ${plan.symbol}")
                    }
                }
            } else if (account.autoTradeEnabled) {
                for (pos in positions) {
                    val quote = quotesMap[pos.symbol] ?: continue
                    if (!SyncDiagnostics.isProviderQuote(quote)) continue
                    val expertPoolUsd = BotAccountLedger.computeFundingAvailability(
                        account = account,
                        source = BotFundingSource.EXPERT_BOT,
                        positions = positions,
                        quotesMap = quotesMap,
                        reserveUsdBuffer = true,
                        alpacaSnapshot = AlpacaBrokerClient.accountSnapshotFlow.value
                    ).activePoolUsd
                    val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                        quote = quote,
                        position = pos,
                        account = account,
                        totalEquityUsd = refreshedEquity,
                        availableCashUsd = expertPoolUsd,
                        growthHorizon = deskHorizon
                    )
                    val decision = try {
                        aiRepo.evaluateAssetDecision(
                            quote = quote,
                            position = pos,
                            account = account,
                            totalEquityUsd = refreshedEquity,
                            availableCashUsd = expertPoolUsd,
                            dlTelemetryOverride = dl,
                            growthHorizon = deskHorizon,
                            context = applicationContext
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    } ?: continue

                    if (decision.confidence >= account.minConfidence &&
                        decision.rewardToRisk >= account.minRrRatio &&
                        decision.suggestedUsd >= 1.0
                    ) {
                        if (decision.action == "BUY") {
                            val trailPct = if (pos.customTrailingStopPct > 0.0) {
                                pos.customTrailingStopPct
                            } else if (account.trailingStopEnabled) {
                                decision.riskPct.coerceIn(0.5, 25.0)
                            } else {
                                0.0
                            }
                            val bought = performBgBuy(
                                account = account,
                                symbol = pos.symbol,
                                existingPos = pos,
                                priceUsd = quote.priceUsd,
                                usdAmount = decision.suggestedUsd,
                                trailPctOverride = trailPct,
                                confidence = decision.confidence,
                                reason = "[24/7 AUTO-BOT] ${decision.plan}",
                                fundingSource = BotFundingSource.EXPERT_BOT,
                                stockGainPotentialPct = dl.gainPotentialPct.toDouble()
                            )
                            if (bought != null) {
                                account = bought
                                executedEvents.add("AI-BUY ${pos.symbol}")
                            }
                        } else if (decision.action == "SELL" && pos.quantity > 0.0) {
                            val sold = performBgSell(
                                account = account,
                                position = pos,
                                priceUsd = quote.priceUsd,
                                customUsd = decision.suggestedUsd,
                                sellAll = false,
                                orderType = "MARKET",
                                confidence = decision.confidence,
                                reason = "[24/7 AUTO-BOT] ${decision.plan}"
                            )
                            if (sold != null) {
                                account = sold.first
                                executedEvents.add("AI-SELL ${pos.symbol}")
                            }
                        }
                    }
                }
            }

            // 3B. Execute Fast Crypto Bot Sweeps (24/7 Kraken Crypto Pairs)
            if (effCryptoConfig.enabled || fullAiControl) {
                account = firestoreRepo.fetchAccountOnce() ?: account
                positions = firestoreRepo.fetchPositionsOnce()
                val cryptoEquity = computeCashUsd(account, fxRates) + computeHoldingsUsd(positions, quotesMap)
                val cryptoSignals = CryptoFastBotEngine.evaluatePairs(
                    config = effCryptoConfig,
                    quotesMap = quotesMap,
                    positions = positions,
                    account = account,
                    totalEquityUsd = cryptoEquity,
                    growthHorizon = cryptoHorizon,
                    trades = bgTrades
                )
                for (sig in cryptoSignals.filter {
                    it.action in listOf("TAKE_PROFIT", "STOP_LOSS", "LONG_TARGET_SELL", "QUICK_PROFIT_SELL")
                }.take(2)) {
                    if (!SyncDiagnostics.isProviderQuote(quotesMap[sig.symbol])) continue
                    val pos = positions.firstOrNull { it.symbol == sig.symbol && it.quantity > 0.0 } ?: continue
                    if (pos.isUserManualOnly) continue
                    val sold = performBgSell(
                        account = account,
                        position = pos,
                        priceUsd = sig.priceUsd,
                        customUsd = null,
                        sellAll = true,
                        orderType = sig.action,
                        confidence = 0.72,
                        reason = "[CRYPTO-BOT • ${effCryptoConfig.strategy.label}] ${sig.reason}"
                    )
                    if (sold != null) {
                        account = sold.first
                        positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                        executedEvents.add("CRYPTO-EXIT ${sig.symbol}")
                    }
                }
                val sweepLimit = effCryptoConfig.aggression.maxTradesPerSweep.coerceIn(1, 3)
                for (sig in cryptoSignals.filter {
                    it.action in listOf("LONG_HOLD_BUY", "QUICK_SELL_BUY", "SCALP_BUY", "SWING_BUY", "LONG_BUY")
                }.take(sweepLimit)) {
                    if (!SyncDiagnostics.isProviderQuote(quotesMap[sig.symbol])) continue
                    val existingPos = positions.firstOrNull { it.symbol == sig.symbol }
                    if (existingPos?.isUserManualOnly == true) continue
                    val botCashLeft = BotAccountLedger.computeFundingAvailability(
                        account = account,
                        source = BotFundingSource.CRYPTO_BOT,
                        positions = positions,
                        quotesMap = quotesMap,
                        excludeSymbol = sig.symbol,
                        reserveUsdBuffer = true
                    ).activePoolUsd
                    if (botCashLeft < 1.0) break
                    val orderUsd = min(sig.suggestedUsd, botCashLeft)
                    val asset = MarketCatalog.findAsset(sig.symbol)
                    firestoreRepo.upsertPositionIfAbsent(sig.symbol, asset.name, asset.category)
                    positions = firestoreRepo.fetchPositionsOnce()
                    val pos = positions.firstOrNull { it.symbol == sig.symbol }
                    val bought = performBgBuy(
                        account = account,
                        symbol = sig.symbol,
                        existingPos = pos,
                        priceUsd = sig.priceUsd,
                        usdAmount = orderUsd,
                        trailPctOverride = cryptoConfig.trailingStopPct * cryptoConfig.aggression.trailWidthMultiplier,
                        confidence = sig.score / 100.0,
                        reason = "[CRYPTO-BOT • ${cryptoConfig.strategy.label} • ${cryptoConfig.aggression.badgeTag}] ${sig.reason}",
                        fundingSource = BotFundingSource.CRYPTO_BOT
                    )
                    if (bought != null) {
                        account = bought
                        positions = firestoreRepo.fetchPositionsOnce()
                        executedEvents.add("CRYPTO-BUY ${sig.symbol}")
                    }
                }
            }

            // 3C. Autonomous Crypto -> Stock Profit Rotation (HIFO Lots • xStocks & Alpaca • Stock Wash-Lock)
            if ((profitBotOn || fullAiControl || account.autoTradeEnabled) &&
                CryptoToStockRotationPreferences.isRotationEnabled(applicationContext, activeUid) &&
                !CryptoToStockRotationPreferences.isCooldownActive(applicationContext, activeUid)
            ) {
                account = firestoreRepo.fetchAccountOnce() ?: account
                positions = firestoreRepo.fetchPositionsOnce()
                val rotationPlan = CryptoToStockRotationEngine.evaluateBestRotation(
                    account = account,
                    positions = positions,
                    quotesMap = quotesMap,
                    trades = bgTrades,
                    krakenLiveMode = KrakenExchangeClient.isLiveModeEnabled(applicationContext),
                    krakenConfigured = KrakenExchangeClient.isCredentialsConfigured(),
                    alpacaConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
                    alpacaLiveEnabled = AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext),
                    krakenXStocksEnabled = KrakenExchangeClient.isXStocksEnabled(applicationContext)
                )
                if (rotationPlan != null) {
                    val srcPos = positions.firstOrNull {
                        MarketCatalog.cleanSymbol(it.symbol) == rotationPlan.sourceCryptoSymbol && it.quantity > 0.0
                    }
                    val srcQuote = quotesMap[rotationPlan.sourceCryptoSymbol]
                    val tgtQuote = quotesMap[rotationPlan.targetStockSymbol]
                    if (srcPos != null &&
                        SyncDiagnostics.isProviderQuote(srcQuote) &&
                        SyncDiagnostics.isProviderQuote(tgtQuote)
                    ) {
                        val sold = performBgSell(
                            account = account,
                            position = srcPos,
                            priceUsd = srcQuote!!.priceUsd,
                            customUsd = rotationPlan.sellUsd,
                            sellAll = false,
                            orderType = "MARKET",
                            confidence = 0.78,
                            reason = "[24/7 CRYPTO->STOCK ROTATION] ${rotationPlan.rationale}"
                        )
                        if (sold != null) {
                            account = sold.first
                            CryptoToStockRotationPreferences.markRotationExecuted(applicationContext, uid = activeUid)
                            val tgtAsset = MarketCatalog.findAsset(rotationPlan.targetStockSymbol)
                            firestoreRepo.upsertPositionIfAbsent(
                                rotationPlan.targetStockSymbol,
                                tgtAsset.name,
                                tgtAsset.category
                            )
                            positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                            val tgtPos = positions.firstOrNull {
                                MarketCatalog.cleanSymbol(it.symbol) == rotationPlan.targetStockSymbol
                            }
                            val bought = performBgBuy(
                                account = account,
                                symbol = rotationPlan.targetStockSymbol,
                                existingPos = tgtPos,
                                priceUsd = tgtQuote!!.priceUsd,
                                usdAmount = rotationPlan.targetBuyUsd,
                                trailPctOverride = account.trailingStopPct,
                                confidence = 0.80,
                                reason = "[24/7 CRYPTO->STOCK ROTATION • ${rotationPlan.targetVenueLabel}] ${rotationPlan.rationale}",
                                fundingSource = BotFundingSource.EXPERT_BOT
                            )
                            if (bought != null) {
                                account = bought
                                positions = firestoreRepo.fetchPositionsOnce()
                                executedEvents.add("ROTATE ${rotationPlan.sourceCryptoSymbol}->${rotationPlan.targetStockSymbol}")
                            } else {
                                executedEvents.add("ROTATE-SELL ${rotationPlan.sourceCryptoSymbol}")
                            }
                        }
                    }
                }
            }

            // 4. Persist Equity Point & Refresh Ongoing Notification
            val finalAccount = firestoreRepo.fetchAccountOnce() ?: account
            val finalPositions = firestoreRepo.fetchPositionsOnce()
            val finalCash = computeCashUsd(finalAccount, fxRates)
            val finalHoldings = computeHoldingsUsd(finalPositions, quotesMap)
            val finalEquity = finalCash + finalHoldings
            val timeStamp = TimeFmt.time()

            if (finalPositions.isNotEmpty()) {
                firestoreRepo.logEquityPoint(
                    equityUsd = finalEquity,
                    cashUsd = finalCash,
                    holdingsUsd = finalHoldings,
                    timeLabel = "BG $timeStamp"
                )
            }
            if (finalAccount.lastDailySnapshotDate != today && finalPositions.isNotEmpty()) {
                val unrealizedPnl = finalPositions.filter { it.quantity > 0.0 && it.entryPriceUsd > 0.0 }
                    .sumOf { p ->
                        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
                        (px - p.entryPriceUsd) * p.quantity
                    }
                firestoreRepo.logEquityPoint(
                    equityUsd = finalEquity,
                    cashUsd = finalCash,
                    holdingsUsd = finalHoldings,
                    timeLabel = "EOD $today (BG)"
                )
                firestoreRepo.updateAccountFields(
                    mapOf(
                        "lastDailySnapshotDate" to today,
                        "lastDailySnapshotEpochMs" to System.currentTimeMillis(),
                        "lastDailySnapshotSource" to "PHONE_BG_SERVICE"
                    )
                )
                firestoreRepo.logAuditEvent(
                    eventType = "DAILY_SNAPSHOT",
                    actor = "PHONE_BG_SERVICE",
                    symbol = "EOD",
                    summary = "24/7 BG EOD Equity $${"%.2f".format(finalEquity)} • Open P/L ${FormatUtils.formatSignedCurrency(unrealizedPnl, SupportedCurrency.USD, emptyMap())}",
                    detail = "Scheduled background EOD snapshot for $today",
                    timeLabel = TimeFmt.dateTime()
                )
                executedEvents.add("EOD Snapshot ($today)")
            }

            // Automatic 24-Hour Deep Learning Telemetry Snapshot (internal private storage, provider quotes only)
            if (SyncDiagnostics.hasAnyProviderQuote(quotesMap) &&
                DeepLearningAnalyticsExportManager.isTwentyFourHourSnapshotDue(
                    context = applicationContext,
                    uid = firestoreRepo.boundUid
                )
            ) {
                try {
                    val savedMeta = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                        context = applicationContext,
                        account = finalAccount,
                        positions = finalPositions,
                        quotesMap = quotesMap,
                        trades = emptyList(),
                        equityHistory = emptyList(),
                        dlTelemetryMap = emptyMap(),
                        growthHorizon = GrowthHorizonPreferences.getDeskHorizon(applicationContext),
                        triggerSource = "AUTO_24H_BG_SERVICE",
                        explicitUid = firestoreRepo.boundUid
                    )
                    executedEvents.add("24H DL Telemetry Auto-Saved")
                    if (finalAccount.pushAlertsEnabled) {
                        AlertNotificationHelper.sendNotification(
                            applicationContext,
                            "24-Hour Deep Learning Snapshot Ready",
                            "Saved ${savedMeta.lastSavedFileName} to private app storage."
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }

            val botSummary = when {
                profitBotOn && cryptoConfig.enabled -> "Profit-Bot + Crypto-Bot ON"
                profitBotOn && finalAccount.autoTradeEnabled -> "Profit-Bot + Auto-Trade ON"
                cryptoConfig.enabled -> "Fast Crypto-Bot ON"
                profitBotOn -> "Profit-Bot ON (${activeProfile.investorName})"
                finalAccount.autoTradeEnabled -> "Portfolio Auto-Trade ON"
                else -> "Monitoring Exits & Alerts"
            }
            val eventSummary = if (executedEvents.isNotEmpty()) {
                "Last ($timeStamp): ${executedEvents.joinToString(", ")}"
            } else {
                "Synced ${quotesMap.size} assets @ $timeStamp"
            }
            val statusLine = "Eq \$${"%,.2f".format(finalEquity)} • $botSummary • $eventSummary"
            AutoTradeCoordinator.updateStatus(statusLine)
            updateOngoingNotification(
                title = "AverageJoeTrading • 24/7 Bots Running",
                content = statusLine
            )
        }
    }

    private suspend fun reconcileBgAlpacaOrdersAndPositions(
        initialAccount: UserAccount,
        initialPositions: List<PortfolioPosition>
    ): Pair<UserAccount, List<PortfolioPosition>> {
        lastBgAlpacaReconcileMs = System.currentTimeMillis()
        val isLive = AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext)
        val activeUid = firestoreRepo.boundUid
        var workingAcc = initialAccount
        val posMap = initialPositions.associateBy { it.symbol }.toMutableMap()
        return try {
            val knownTxIds = latestBgTrades
                .mapNotNull { it.exchangeTxId.takeIf { id -> id.isNotBlank() } }
                .toSet() + AlpacaBrokerClient.getReconciledOrderIds(applicationContext, activeUid)
            val rec = alpacaClient.reconcileAccountPositionsAndOrders(
                knownRecordedTxIds = knownTxIds,
                isLiveEndpoint = isLive
            )
            val recMode = if (rec.isLiveEndpoint) "KRAKEN_LIVE" else "PAPER"
            val stamp = TimeFmt.dateTime()

            for (ord in rec.newlyFilledOrders) {
                val qty = ord.filledQty
                val px = ord.filledAvgPriceUsd
                if (qty <= 0.0 || px <= 0.0) {
                    AlpacaBrokerClient.markReconciledOrderId(applicationContext, activeUid, ord.txKey)
                    continue
                }
                val sym = ord.symbol
                val asset = MarketCatalog.findAsset(sym)
                firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                val curPos = posMap[sym]

                if (ord.side == "buy") {
                    val allocUsd = qty * px
                    val (debitedAcc, accUpdates) = BotAccountLedger.applyBuyDebit(
                        account = workingAcc,
                        source = BotFundingSource.EXPERT_BOT,
                        totalDebitUsd = allocUsd,
                        isStockPurchase = true
                    )
                    workingAcc = debitedAcc
                    firestoreRepo.updateAccountFields(accUpdates)

                    val prevQty = curPos?.quantity ?: 0.0
                    val prevEntry = curPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: px
                    val newQty = prevQty + qty
                    val newEntry = ((prevQty * prevEntry) + allocUsd) / newQty
                    val effTrail = if (workingAcc.trailingStopEnabled) workingAcc.trailingStopPct else 0.0
                    val trailArmed = effTrail > 0.0
                    val newHwm = if (trailArmed) max(curPos?.trailingHwmUsd ?: 0.0, px) else 0.0
                    val newTrigger = if (trailArmed) newHwm * (1.0 - effTrail / 100.0) else 0.0

                    val updatedPos = (curPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = newQty,
                        entryPriceUsd = newEntry,
                        trailingArmed = trailArmed,
                        trailingPct = effTrail,
                        trailingHwmUsd = newHwm,
                        trailingTriggerUsd = newTrigger
                    )
                    posMap[sym] = updatedPos
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "quantity" to newQty,
                            "entryPriceUsd" to newEntry,
                            "trailingArmed" to trailArmed,
                            "trailingPct" to effTrail,
                            "trailingHwmUsd" to newHwm,
                            "trailingTriggerUsd" to newTrigger
                        )
                    )
                    firestoreRepo.recordTrade(
                        symbol = sym,
                        action = "BUY",
                        orderType = ord.orderType.uppercase(Locale.US),
                        priceUsd = px,
                        quantity = qty,
                        valueUsd = allocUsd,
                        feeUsd = 0.0,
                        realizedPnlUsd = 0.0,
                        trailPct = effTrail,
                        confidence = 0.0,
                        reason = "[ALPACA BG RECONCILED] ${rec.endpointLabel} working BUY fill",
                        timeLabel = stamp,
                        mode = recMode,
                        executionVenue = "ALPACA",
                        exchangeTxId = ord.txKey
                    )
                } else if (ord.side == "sell") {
                    val proceedsUsd = qty * px
                    val entryBasis = curPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: px
                    val realizedPnl = (px - entryBasis) * qty
                    val (creditedAcc, accUpdates) = BotAccountLedger.applySellCredit(
                        account = workingAcc,
                        source = BotFundingSource.EXPERT_BOT,
                        symbol = sym,
                        tradableProceedsUsd = proceedsUsd,
                        realizedPnlUsd = realizedPnl,
                        vaultDivertUsd = 0.0
                    )
                    workingAcc = creditedAcc
                    firestoreRepo.updateAccountFields(accUpdates)

                    val remQty = max(0.0, (curPos?.quantity ?: qty) - qty)
                    val cleanQty = if (remQty * px < 0.01) 0.0 else remQty
                    val updatedPos = (curPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = cleanQty,
                        entryPriceUsd = if (cleanQty > 0.0) entryBasis else 0.0,
                        trailingArmed = cleanQty > 0.0 && (curPos?.trailingArmed == true)
                    )
                    posMap[sym] = updatedPos
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "quantity" to cleanQty,
                            "entryPriceUsd" to updatedPos.entryPriceUsd,
                            "trailingArmed" to updatedPos.trailingArmed
                        )
                    )
                    firestoreRepo.recordTrade(
                        symbol = sym,
                        action = "SELL",
                        orderType = ord.orderType.uppercase(Locale.US),
                        priceUsd = px,
                        quantity = qty,
                        valueUsd = proceedsUsd,
                        feeUsd = 0.0,
                        realizedPnlUsd = realizedPnl,
                        trailPct = 0.0,
                        confidence = 0.0,
                        reason = "[ALPACA BG RECONCILED] ${rec.endpointLabel} working SELL fill",
                        timeLabel = stamp,
                        mode = recMode,
                        executionVenue = "ALPACA",
                        exchangeTxId = ord.txKey
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = "BROKER_RECONCILED",
                    actor = "PHONE_BG_SERVICE",
                    symbol = sym,
                    summary = "BG ${rec.endpointLabel} reconciled ${ord.side.uppercase(Locale.US)} ${FormatUtils.formatUnits(qty)} $sym",
                    detail = "Order ${ord.orderId} reconciled from Alpaca /v2/orders.",
                    timeLabel = stamp,
                    executedPriceUsd = px,
                    exchangeTxId = ord.txKey
                )
                AlpacaBrokerClient.markReconciledOrderId(applicationContext, activeUid, ord.txKey)
            }

            for ((sym, brokerQty) in rec.syncedPositionMap) {
                if (brokerQty <= 0.0) continue
                val curPos = posMap[sym]
                val brokerEntry = rec.syncedPositionAvgEntryMap[sym] ?: curPos?.entryPriceUsd ?: MarketCatalog.getBaselinePrice(sym)
                val qtyDrift = curPos == null || abs(curPos.quantity - brokerQty) > 0.0005
                val entryDrift = curPos != null && brokerEntry > 0.0 && abs(curPos.entryPriceUsd - brokerEntry) > 0.01
                if (qtyDrift || entryDrift) {
                    val asset = MarketCatalog.findAsset(sym)
                    firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                    posMap[sym] = (curPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = brokerQty,
                        entryPriceUsd = brokerEntry
                    )
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf("quantity" to brokerQty, "entryPriceUsd" to brokerEntry)
                    )
                }
            }
            workingAcc to posMap.values.toList()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            initialAccount to initialPositions
        }
    }

    private suspend fun performBgBuy(
        account: UserAccount,
        symbol: String,
        existingPos: PortfolioPosition?,
        priceUsd: Double,
        usdAmount: Double,
        trailPctOverride: Double,
        confidence: Double,
        reason: String,
        orderTypeOverride: String? = null,
        fundingSource: BotFundingSource = BotAccountLedger.resolveSourceBot(reason),
        stockGainPotentialPct: Double? = null
    ): UserAccount? {
        if (priceUsd <= 0.0 || !firestoreRepo.isSessionCurrent()) return null
        val quoteCheck = latestBgQuotesMap[symbol]
        if (!SyncDiagnostics.isProviderQuote(quoteCheck)) return null
        val liveAccount = firestoreRepo.fetchAccountOnceStrict().getOrNull() ?: return null
        if (liveAccount.killSwitchActive) return null
        val ddState = DrawdownCircuitBreakerPreferences.load(applicationContext, firestoreRepo.boundUid)
        if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) return null
        val livePos = firestoreRepo.fetchPositionsOnceStrict().getOrNull()?.firstOrNull { it.symbol == symbol } ?: existingPos
        val isStock = !MarketCatalog.isCryptoSymbol(symbol)
        val isLiveKraken = KrakenExchangeClient.isLiveModeEnabled(applicationContext) && !isStock

        var effectiveAccount = liveAccount
        var krakenPairSpec: KrakenPairSpec? = null
        var liveKrakenSnap: KrakenBalanceSnapshot? = null
        if (isLiveKraken) {
            try {
                val snap = krakenClient.fetchLiveBalances()
                krakenPairSpec = krakenClient.getOrFetchPairSpec(symbol)
                liveKrakenSnap = snap
                effectiveAccount = liveAccount.copy(
                    cashUsd = snap.usdFree,
                    cashEur = snap.eurFree,
                    cashGbp = snap.gbpFree,
                    cashJpy = snap.jpyFree,
                    cashCad = snap.cadFree
                )
                firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to snap.usdFree,
                        "cashEur" to snap.eurFree,
                        "cashGbp" to snap.gbpFree,
                        "cashJpy" to snap.jpyFree,
                        "cashCad" to snap.cadFree
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
        }

        val allLivePositions = firestoreRepo.fetchPositionsOnceStrict().getOrNull() ?: listOfNotNull(livePos)
        val effPotential = stockGainPotentialPct ?: (confidence * 100.0)
        val isLiveAlpacaStock = isStock && AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext)
        val liveAlpacaSnap = if (isLiveAlpacaStock) {
            AlpacaBrokerClient.accountSnapshotFlow.value?.takeIf { it.isLiveEndpoint }
        } else {
            null
        }
        val (allowedUsd, _) = BotAccountLedger.allowedUsdForBuy(
            account = effectiveAccount,
            source = fundingSource,
            isStockPurchase = isStock,
            stockGainPotentialPct = effPotential,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap,
            excludeSymbol = symbol
        )
        val availCashForTrade = BotAccountLedger.computeBrokerExecutionCashCap(
            account = effectiveAccount,
            source = fundingSource,
            symbol = symbol,
            isKrakenLiveCrypto = isLiveKraken,
            liveKrakenSnapshot = liveKrakenSnap,
            isAlpacaLiveStock = isLiveAlpacaStock,
            alpacaLiveSnap = liveAlpacaSnap,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap
        ).coerceAtLeast(if (fundingSource == BotFundingSource.DESK) allowedUsd else 0.0)
        val bgResetEpochMs = applicationContext
            .getSharedPreferences("alphanode_prometheus_prefs", Context.MODE_PRIVATE)
            .getLong("report_reset_epoch_ms", 0L)
        val bgPersonality = PrometheusPersonalityStore.load(applicationContext, firestoreRepo.boundUid)
        val prometheusAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
            symbol = symbol,
            baseDesiredUsd = usdAmount,
            fundingSource = fundingSource,
            account = effectiveAccount,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap,
            trades = latestBgTrades,
            drawdownBreaker = ddState,
            personalityState = bgPersonality,
            isLiveOrder = isLiveKraken || isLiveAlpacaStock,
            liveSessionResetEpochMs = bgResetEpochMs
        )
        if (prometheusAlloc.isBlockedAny) {
            val summaryTxt = when {
                prometheusAlloc.blockedByPrometheusPersonality ->
                    "BG Prometheus ${prometheusAlloc.personalityMood.shortBadge} Veto held $symbol BUY"
                prometheusAlloc.blockedByCashBuffer ->
                    "BG Liquidity Buffer Floor (${prometheusAlloc.requiredCashBufferPct.toInt()}%) held $symbol BUY"
                prometheusAlloc.blockedBySectorCap ->
                    "BG Sector Cap (35% on ${prometheusAlloc.sectorName}) held $symbol BUY"
                prometheusAlloc.blockedByLossCooldown ->
                    "BG Anti-Whipsaw Cooldown (${prometheusAlloc.lossCooldownRemainingMinutes}m) held $symbol BUY"
                prometheusAlloc.blockedByEventShield ->
                    "BG Event Risk Shield (${prometheusAlloc.eventRiskRegime.label}) held $symbol BUY"
                else ->
                    "BG 5m + VWAP Gate held $symbol BUY"
            }
            firestoreRepo.logAuditEvent(
                eventType = "ORDER_BLOCKED",
                actor = "PHONE_BG_SERVICE",
                symbol = symbol,
                summary = summaryTxt,
                detail = prometheusAlloc.explanation,
                timeLabel = TimeFmt.dateTime(),
                expectedPriceUsd = priceUsd
            )
            return null
        }

        val krakenFloorUsd = krakenPairSpec?.costMin ?: 0.0
        var effAvailCash = availCashForTrade
        if (prometheusAlloc.maxDeployableAboveBufferUsd < Double.MAX_VALUE) {
            effAvailCash = kotlin.math.min(effAvailCash, prometheusAlloc.maxDeployableAboveBufferUsd)
        }
        if (prometheusAlloc.sectorRemainingHeadroomUsd < Double.MAX_VALUE) {
            effAvailCash = kotlin.math.min(effAvailCash, prometheusAlloc.sectorRemainingHeadroomUsd)
        }
        val effMaxBuyLimit = if (
            prometheusAlloc.inLiveProbation &&
            prometheusAlloc.probationCapUsd < Double.MAX_VALUE &&
            effectiveAccount.maxBuyTrade > 0.0
        ) {
            kotlin.math.min(
                effectiveAccount.maxBuyTrade,
                kotlin.math.max(prometheusAlloc.probationCapUsd, kotlin.math.min(effectiveAccount.maxBuyTrade, krakenFloorUsd))
            )
        } else {
            effectiveAccount.maxBuyTrade
        }
        val buyGuard = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = symbol,
            priceUsd = priceUsd,
            requestedNotionalUsd = prometheusAlloc.adjustedUsd,
            availableCashUsd = effAvailCash,
            feePercent = effectiveAccount.feePercent,
            maxBuyTradeLimit = effMaxBuyLimit,
            killSwitchActive = effectiveAccount.killSwitchActive,
            isLiveExchangeOrder = isLiveKraken,
            lockedVaultUsd = effectiveAccount.lockedGainsVaultUsd,
            krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = krakenFloorUsd,
            lotDecimals = krakenPairSpec?.lotDecimals ?: 6
        )
        if (!buyGuard.approved) return null

        val spreadQuote = latestBgQuotesMap[symbol]
        if (orderTypeOverride != "LIMIT_BUY" && spreadQuote != null) {
            val effectiveMaxSlipBps = if (prometheusAlloc.recommendLimitRouting && fundingSource != BotFundingSource.DESK) {
                kotlin.math.min(effectiveAccount.maxSlippageBps, 18.0)
            } else {
                effectiveAccount.maxSlippageBps
            }
            val effectiveLimitFallback = effectiveAccount.slippageLimitFallbackEnabled ||
                (prometheusAlloc.recommendLimitRouting && fundingSource != BotFundingSource.DESK)
            val breaker = SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
                symbol = symbol,
                side = "BUY",
                bidPriceUsd = spreadQuote.bidPriceUsd,
                askPriceUsd = spreadQuote.askPriceUsd,
                spreadPct = spreadQuote.spreadPct,
                referencePriceUsd = priceUsd,
                maxSlippageBps = effectiveMaxSlipBps,
                limitFallbackEnabled = effectiveLimitFallback
            )
            if (breaker.tripped) {
                if (breaker.fallbackAction == "LIMIT_FALLBACK" && breaker.recommendedLimitPriceUsd > 0.0) {
                    firestoreRepo.addLimitOrder(
                        symbol = symbol,
                        side = "BUY",
                        triggerCondition = "AT_OR_BELOW",
                        targetPriceUsd = breaker.recommendedLimitPriceUsd,
                        orderUsdAmount = buyGuard.approvedNotionalUsd,
                        orderUnits = 0.0,
                        sellAll = false,
                        trailingStopPct = if (trailPctOverride > 0.0) trailPctOverride else effectiveAccount.trailingStopPct,
                        note = "24/7 BG Circuit Breaker fallback (${"%.1f".format(breaker.spreadBps)} bps)"
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = "ORDER_BLOCKED",
                    actor = "PHONE_BG_SERVICE",
                    symbol = symbol,
                    summary = "BG Circuit Breaker: $symbol BUY (${breaker.fallbackAction})",
                    detail = breaker.reason,
                    timeLabel = TimeFmt.dateTime(),
                    expectedPriceUsd = priceUsd
                )
                return null
            }
        }

        var allocationUsd = buyGuard.approvedNotionalUsd
        var feeUsd = buyGuard.estimatedFeeUsd
        var totalDebitUsd = buyGuard.totalDebitUsd
        var filledUnits = allocationUsd / priceUsd
        var execPrice = priceUsd
        var tradeMode = "PAPER"
        var krakenTxId = ""
        var krakenTag = ""

        if (isLiveKraken) {
            try {
                val liveUsdFree = liveKrakenSnap?.usdFree
                if (!MarketCatalog.isCryptoDollarSymbol(symbol) &&
                    liveUsdFree != null &&
                    totalDebitUsd > liveUsdFree + 0.01
                ) {
                    var shortfallUsd = totalDebitUsd - liveUsdFree
                    for (stableSym in listOf("USDC", "USDT")) {
                        if (shortfallUsd <= 0.01) break
                        val availStableQty = allLivePositions.firstOrNull {
                            MarketCatalog.cleanSymbol(it.symbol) == stableSym && it.quantity > 0.0
                        }?.quantity ?: 0.0
                        if (availStableQty <= 0.0) continue
                        val stablePx = MarketCatalog.resolveQuotePrice(latestBgQuotesMap, stableSym, 1.0).coerceIn(0.95, 1.05)
                        val convertUsd = kotlin.math.min(availStableQty * stablePx, shortfallUsd * 1.004)
                        val convertUnits = (convertUsd / stablePx).coerceAtMost(availStableQty)
                        if (convertUnits * stablePx >= 1.0) {
                            krakenClient.submitMarketOrder(stableSym, "sell", convertUnits, stablePx)
                            shortfallUsd = max(0.0, shortfallUsd - convertUnits * stablePx)
                        }
                    }
                }
                val res = krakenClient.submitMarketOrder(symbol, "buy", filledUnits, priceUsd)
                filledUnits = res.filledUnits
                execPrice = res.executionPriceUsd
                tradeMode = "KRAKEN_LIVE"
                krakenTxId = res.txid
                krakenTag = " [Kraken:${res.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
        } else if (isStock) {
            val krakenLiveNow = KrakenExchangeClient.isLiveModeEnabled(applicationContext)
            val routeDecision = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
                symbol = symbol,
                quote = spreadQuote,
                krakenLiveMode = krakenLiveNow,
                krakenConfigured = KrakenExchangeClient.isCredentialsConfigured(),
                alpacaConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
                alpacaLiveEnabled = AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext),
                krakenXStocksEnabled = KrakenExchangeClient.isXStocksEnabled(applicationContext)
            )
            if (routeDecision.selectedVenue == ExecutionBrokerVenue.KRAKEN &&
                krakenLiveNow &&
                KrakenExchangeClient.isCredentialsConfigured() &&
                KrakenExchangeClient.supportsTokenizedEquity(symbol)
            ) {
                try {
                    val xRes = krakenClient.submitMarketOrder(
                        symbol = routeDecision.executionTicker,
                        side = "buy",
                        volume = filledUnits,
                        referencePriceUsd = priceUsd
                    )
                    filledUnits = xRes.filledUnits
                    if (xRes.executionPriceUsd > 0.0) execPrice = xRes.executionPriceUsd
                    tradeMode = "KRAKEN_LIVE"
                    krakenTxId = xRes.txid
                    krakenTag = " [Kraken xStocks:${xRes.txid}]"
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return null
                }
            } else {
                val useLiveAlpaca = AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext)
                val shouldRouteAlpaca = AlpacaBrokerClient.isCredentialsConfigured() &&
                    (useLiveAlpaca || AlpacaBrokerClient.isPaperAutoRoutingEnabled(applicationContext))
                val stockPlan = StockExecutionSessionRouter.buildExecutionPlan(
                    symbol = symbol,
                    side = "BUY",
                    desiredNotionalUsd = allocationUsd,
                    bidUsd = spreadQuote?.bidPriceUsd ?: 0.0,
                    askUsd = spreadQuote?.askPriceUsd ?: 0.0,
                    refPriceUsd = priceUsd,
                    maxSlippageBps = effectiveAccount.maxSlippageBps,
                    clockOverride = AlpacaBrokerClient.lastClockFlow.value
                )
                if (routeDecision.selectedVenue != ExecutionBrokerVenue.KRAKEN && stockPlan.shouldQueueForNextOpen) {
                    firestoreRepo.logAuditEvent(
                        eventType = "ORDER_BLOCKED",
                        actor = "PHONE_BG_SERVICE",
                        symbol = symbol,
                        summary = "BG ${stockPlan.regime.shortBadge} held $symbol BUY",
                        detail = stockPlan.explanation,
                        timeLabel = TimeFmt.dateTime(),
                        expectedPriceUsd = priceUsd
                    )
                    return null
                }
                if (shouldRouteAlpaca) {
                    try {
                        val alpacaRes = alpacaClient.submitEquityOrder(
                            symbol = symbol,
                            side = "buy",
                            notionalUsd = allocationUsd,
                            requestedUnits = if (stockPlan.extendedHours) stockPlan.wholeShareQty.toDouble() else 0.0,
                            executionPlan = stockPlan,
                            isLiveEndpoint = useLiveAlpaca
                        )
                        if (!alpacaRes.isFilled) {
                            firestoreRepo.logAuditEvent(
                                eventType = "ORDER_ROUTED",
                                actor = "PHONE_BG_SERVICE",
                                symbol = symbol,
                                summary = "BG ${alpacaRes.endpointLabel} working BUY limit ($symbol)",
                                detail = "${stockPlan.explanation} • Status=${alpacaRes.status} id=${alpacaRes.orderId}",
                                timeLabel = TimeFmt.dateTime(),
                                expectedPriceUsd = priceUsd,
                                exchangeTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                            )
                            return null
                        }
                        filledUnits = alpacaRes.filledQty
                        if (alpacaRes.filledAvgPriceUsd > 0.0) execPrice = alpacaRes.filledAvgPriceUsd
                        allocationUsd = filledUnits * execPrice
                        feeUsd = allocationUsd * (effectiveAccount.feePercent / 100.0)
                        totalDebitUsd = allocationUsd + feeUsd
                        tradeMode = if (useLiveAlpaca) "KRAKEN_LIVE" else "PAPER"
                        krakenTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                        krakenTag = " [${alpacaRes.endpointLabel}:${alpacaRes.orderId} • ${stockPlan.regime.shortBadge}]"
                        AlpacaBrokerClient.markReconciledOrderId(applicationContext, firestoreRepo.boundUid, krakenTxId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        return null
                    }
                }
            }
        }

        val prevQty = livePos?.quantity ?: 0.0
        val prevEntry = livePos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
        val newTotalQty = prevQty + filledUnits
        val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty
        val effTrail = if (trailPctOverride > 0.0) trailPctOverride else if (effectiveAccount.trailingStopEnabled) effectiveAccount.trailingStopPct else 0.0
        val trailArmed = effTrail > 0.0
        val newHwm = if (trailArmed) max(livePos?.trailingHwmUsd ?: 0.0, execPrice) else 0.0
        val newTrigger = if (trailArmed) newHwm * (1.0 - (effTrail / 100.0)) else 0.0
        val debitRes = BotAccountLedger.applyBuyDebitWithCryptoDollarPool(
            account = effectiveAccount,
            source = fundingSource,
            totalDebitUsd = totalDebitUsd,
            isStockPurchase = isStock,
            targetBuySymbol = symbol,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap
        )
        val updatedAccount = debitRes.updatedAccount
        val accountUpdates = debitRes.accountUpdates

        firestoreRepo.updateAccountFields(accountUpdates)
        for ((stableSym, newStableQty) in debitRes.stablecoinUnitUpdates) {
            firestoreRepo.updatePositionFields(stableSym, mapOf("quantity" to newStableQty))
        }
        if (prevQty <= 0.0) {
            PrometheusTranchePreferences.clearSymbol(applicationContext, firestoreRepo.boundUid, symbol)
        }
        firestoreRepo.updatePositionFields(
            symbol,
            mapOf(
                "quantity" to newTotalQty,
                "entryPriceUsd" to newAvgEntry,
                "trailingArmed" to trailArmed,
                "trailingPct" to effTrail,
                "trailingHwmUsd" to newHwm,
                "trailingTriggerUsd" to newTrigger
            )
        )
        val stamp = TimeFmt.dateTime()
        val guardTag = when {
            buyGuard.wasAutoBumpedToMin -> " [Auto-Bumped to Min]"
            buyGuard.wasAutoTrimmed -> " [Auto-Trimmed]"
            else -> ""
        }
        val slippage = SlippageAndAuditTracker.computeSlippage("BUY", priceUsd, execPrice, filledUnits)
        firestoreRepo.recordTrade(
            symbol = symbol,
            action = "BUY",
            orderType = orderTypeOverride ?: if (trailArmed) "MARKET+TRAIL" else "MARKET",
            priceUsd = execPrice,
            quantity = filledUnits,
            valueUsd = allocationUsd,
            feeUsd = feeUsd,
            realizedPnlUsd = 0.0,
            trailPct = effTrail,
            confidence = confidence,
            reason = (reason + guardTag + krakenTag).trim(),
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
            actor = "PHONE_BG_SERVICE",
            symbol = symbol,
            summary = "24/7 Bot $tradeMode BUY ${FormatUtils.formatUnits(filledUnits)} $symbol @ ${FormatUtils.formatPriceUsd(execPrice)}",
            detail = "Exp ${FormatUtils.formatPriceUsd(priceUsd)} -> Fill ${FormatUtils.formatPriceUsd(execPrice)} (${SlippageAndAuditTracker.formatSlippageLabel(slippage.slippagePct)})$guardTag",
            timeLabel = stamp,
            expectedPriceUsd = slippage.expectedPriceUsd,
            executedPriceUsd = execPrice,
            slippagePct = slippage.slippagePct,
            exchangeTxId = krakenTxId
        )
        if (effectiveAccount.pushAlertsEnabled && NotificationPreferencesStore.load(applicationContext).androidPushTradeFills) {
            AlertNotificationHelper.sendNotification(
                applicationContext,
                "24/7 Bot Buy ($symbol)",
                "$tradeMode BUY ${FormatUtils.formatUnits(filledUnits)} $symbol (\$${"%.2f".format(allocationUsd)}) @ ${FormatUtils.formatPriceUsd(execPrice)}"
            )
        }
        val bgUid = firestoreRepo.boundUid
        val discSnap = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = updatedAccount,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap,
            trades = latestBgTrades,
            drawdownBreaker = ddState,
            personalityState = bgPersonality,
            isLiveMode = isLiveKraken || isLiveAlpacaStock,
            liveSessionResetEpochMs = bgResetEpochMs
        )
        val evolvedPersonality = PrometheusPersonalityEngine.evolvePersonality(
            previous = bgPersonality,
            trades = latestBgTrades,
            positions = allLivePositions,
            quotesMap = latestBgQuotesMap,
            volAssessment = CrossAssetVolatilityAssessment(
                regime = discSnap.crossAssetVolRegime,
                cryptoVolIndexPct = discSnap.cryptoVolIndexPct,
                highBetaTechVolIndexPct = discSnap.highBetaTechVolIndexPct,
                blendedCrossVolPct = discSnap.crossAssetVolPct,
                volCapMultiplier = discSnap.volCapMultiplier,
                maxPositionCapPctOfEquity = discSnap.maxPositionCapPctOfEquity
            ),
            selfChallenge = discSnap.selfChallenge,
            breakerTripped = DrawdownCircuitBreaker.blocksBuyOrders(ddState)
        )
        PrometheusPersonalityStore.save(applicationContext, evolvedPersonality, bgUid)
        return updatedAccount
    }

    private suspend fun performBgSell(
        account: UserAccount,
        position: PortfolioPosition,
        priceUsd: Double,
        customUsd: Double?,
        sellAll: Boolean,
        orderType: String,
        confidence: Double,
        reason: String
    ): Pair<UserAccount, PortfolioPosition>? {
        if (!firestoreRepo.isSessionCurrent()) return null
        val quoteCheck = latestBgQuotesMap[position.symbol]
        if (!SyncDiagnostics.isProviderQuote(quoteCheck)) return null
        val liveAccount = firestoreRepo.fetchAccountOnceStrict().getOrNull() ?: return null
        if (liveAccount.killSwitchActive) return null
        var livePos = firestoreRepo.fetchPositionsOnceStrict().getOrNull()?.firstOrNull { it.symbol == position.symbol } ?: return null
        if (priceUsd <= 0.0) return null

        val isLiveKraken = KrakenExchangeClient.isLiveModeEnabled(applicationContext) &&
            MarketCatalog.isCryptoSymbol(livePos.symbol)
        var effectiveAccount = liveAccount
        var availableUnits = livePos.quantity
        var krakenPairSpec: KrakenPairSpec? = null

        if (isLiveKraken) {
            try {
                val snap = krakenClient.fetchLiveBalances()
                krakenPairSpec = krakenClient.getOrFetchPairSpec(livePos.symbol)
                val freeUnits = snap.assetBalances[livePos.symbol] ?: 0.0
                availableUnits = freeUnits
                effectiveAccount = liveAccount.copy(
                    cashUsd = snap.usdFree,
                    cashEur = snap.eurFree,
                    cashGbp = snap.gbpFree,
                    cashJpy = snap.jpyFree,
                    cashCad = snap.cadFree
                )
                livePos = livePos.copy(quantity = freeUnits)
                firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to snap.usdFree,
                        "cashEur" to snap.eurFree,
                        "cashGbp" to snap.gbpFree,
                        "cashJpy" to snap.jpyFree,
                        "cashCad" to snap.cadFree
                    )
                )
                firestoreRepo.updatePositionFields(livePos.symbol, mapOf("quantity" to freeUnits))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
        }

        val shouldEnforceCap = !sellAll && orderType == "MARKET" && effectiveAccount.maxSellTrade > 0.0
        val sellGuard = PreTradeFundsGuard.verifyAndSizeSellOrder(
            symbol = livePos.symbol,
            priceUsd = priceUsd,
            availableUnits = availableUnits,
            customUsdAmount = customUsd,
            sellAll = sellAll,
            maxSellTradeLimit = effectiveAccount.maxSellTrade,
            enforceMaxSellCap = shouldEnforceCap,
            killSwitchActive = effectiveAccount.killSwitchActive,
            isLiveExchangeOrder = isLiveKraken,
            krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = krakenPairSpec?.costMin ?: 0.0,
            lotDecimals = krakenPairSpec?.lotDecimals ?: 6
        )
        if (!sellGuard.approved) return null

        val isStockSell = !MarketCatalog.isCryptoSymbol(livePos.symbol)
        var qtyToSell = sellGuard.approvedUnits
        var execPrice = priceUsd
        var tradeMode = "PAPER"
        var krakenTxId = ""
        var krakenTag = ""
        if (isLiveKraken) {
            try {
                val res = krakenClient.submitMarketOrder(livePos.symbol, "sell", qtyToSell, priceUsd)
                qtyToSell = res.filledUnits
                if (res.executionPriceUsd > 0.0) execPrice = res.executionPriceUsd
                tradeMode = "KRAKEN_LIVE"
                krakenTxId = res.txid
                krakenTag = " [Kraken:${res.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
        } else if (isStockSell) {
            val useLiveAlpaca = AlpacaBrokerClient.isLiveEndpointEnabled(applicationContext)
            val shouldRouteAlpaca = AlpacaBrokerClient.isCredentialsConfigured() &&
                (useLiveAlpaca || AlpacaBrokerClient.isPaperAutoRoutingEnabled(applicationContext))
            val stockPlan = StockExecutionSessionRouter.buildExecutionPlan(
                symbol = livePos.symbol,
                side = "SELL",
                desiredNotionalUsd = qtyToSell * priceUsd,
                explicitUnits = qtyToSell,
                bidUsd = quoteCheck?.bidPriceUsd ?: 0.0,
                askUsd = quoteCheck?.askPriceUsd ?: 0.0,
                refPriceUsd = priceUsd,
                maxSlippageBps = effectiveAccount.maxSlippageBps,
                clockOverride = AlpacaBrokerClient.lastClockFlow.value
            )
            if (stockPlan.shouldQueueForNextOpen) {
                firestoreRepo.logAuditEvent(
                    eventType = "ORDER_BLOCKED",
                    actor = "PHONE_BG_SERVICE",
                    symbol = livePos.symbol,
                    summary = "BG ${stockPlan.regime.shortBadge} held ${livePos.symbol} SELL",
                    detail = stockPlan.explanation,
                    timeLabel = TimeFmt.dateTime(),
                    expectedPriceUsd = priceUsd
                )
                return null
            }
            if (shouldRouteAlpaca) {
                try {
                    val alpacaUnits = if (stockPlan.extendedHours) stockPlan.wholeShareQty.toDouble() else qtyToSell
                    val res = alpacaClient.submitEquityOrder(
                        symbol = livePos.symbol,
                        side = "sell",
                        notionalUsd = alpacaUnits * priceUsd,
                        requestedUnits = alpacaUnits,
                        executionPlan = stockPlan,
                        isLiveEndpoint = useLiveAlpaca
                    )
                    if (!res.isFilled) {
                        firestoreRepo.logAuditEvent(
                            eventType = "ORDER_ROUTED",
                            actor = "PHONE_BG_SERVICE",
                            symbol = livePos.symbol,
                            summary = "BG ${res.endpointLabel} working SELL limit (${livePos.symbol})",
                            detail = "${stockPlan.explanation} • Status=${res.status} id=${res.orderId}",
                            timeLabel = TimeFmt.dateTime(),
                            expectedPriceUsd = priceUsd,
                            exchangeTxId = "${res.endpointLabel}:${res.orderId}"
                        )
                        return null
                    }
                    qtyToSell = res.filledQty
                    if (res.filledAvgPriceUsd > 0.0) execPrice = res.filledAvgPriceUsd
                    tradeMode = if (useLiveAlpaca) "KRAKEN_LIVE" else "PAPER"
                    krakenTxId = "${res.endpointLabel}:${res.orderId}"
                    krakenTag = " [${res.endpointLabel}:${res.orderId} • ${stockPlan.regime.shortBadge}]"
                    AlpacaBrokerClient.markReconciledOrderId(applicationContext, firestoreRepo.boundUid, krakenTxId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return null
                }
            }
        }

        val grossUsd = qtyToSell * execPrice
        val feeRate = effectiveAccount.feePercent / 100.0
        val feeUsd = grossUsd * feeRate
        val netProceedsUsd = max(0.0, grossUsd - feeUsd)
        val entryBasis = livePos.entryPriceUsd.takeIf { it > 0.0 } ?: execPrice
        val realizedPnlUsd = (execPrice - entryBasis) * qtyToSell - feeUsd
        val vaultDivertUsd = 0.0
        val tradableProceedsUsd = netProceedsUsd
        val remainingQty = max(0.0, availableUnits - qtyToSell)
        val cleanedQty = if (remainingQty * execPrice < 0.01) 0.0 else remainingQty

        val sourceBot = BotAccountLedger.resolveSourceBot(reason)
        val (updatedAccount, accountUpdates) = BotAccountLedger.applySellCredit(
            account = effectiveAccount,
            source = sourceBot,
            symbol = livePos.symbol,
            tradableProceedsUsd = tradableProceedsUsd,
            realizedPnlUsd = realizedPnlUsd,
            vaultDivertUsd = vaultDivertUsd
        )
        val newVaultUsd = updatedAccount.lockedGainsVaultUsd

        firestoreRepo.updateAccountFields(accountUpdates)
        val updatedPos = livePos.copy(
            quantity = cleanedQty,
            entryPriceUsd = if (cleanedQty > 0.0) entryBasis else 0.0,
            trailingArmed = if (cleanedQty > 0.0) livePos.trailingArmed else false,
            trailingHwmUsd = if (cleanedQty > 0.0) livePos.trailingHwmUsd else 0.0,
            trailingTriggerUsd = if (cleanedQty > 0.0) livePos.trailingTriggerUsd else 0.0
        )
        if (cleanedQty <= 0.0) {
            PrometheusTranchePreferences.clearSymbol(applicationContext, firestoreRepo.boundUid, livePos.symbol)
        }
        firestoreRepo.updatePositionFields(
            livePos.symbol,
            mapOf(
                "quantity" to updatedPos.quantity,
                "entryPriceUsd" to updatedPos.entryPriceUsd,
                "trailingArmed" to updatedPos.trailingArmed,
                "trailingHwmUsd" to updatedPos.trailingHwmUsd,
                "trailingTriggerUsd" to updatedPos.trailingTriggerUsd
            )
        )
        val vaultReasonTag = if (vaultDivertUsd >= 0.005) {
            " [30% Vault +\$${"%.2f".format(vaultDivertUsd)}]"
        } else {
            ""
        }
        val stamp = TimeFmt.dateTime()
        val sellSlippage = SlippageAndAuditTracker.computeSlippage("SELL", priceUsd, execPrice, qtyToSell)
        firestoreRepo.recordTrade(
            symbol = livePos.symbol,
            action = "SELL",
            orderType = orderType,
            priceUsd = execPrice,
            quantity = qtyToSell,
            valueUsd = grossUsd,
            feeUsd = feeUsd,
            realizedPnlUsd = realizedPnlUsd,
            trailPct = livePos.trailingPct,
            confidence = confidence,
            reason = (reason + vaultReasonTag + krakenTag).trim(),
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
            actor = "PHONE_BG_SERVICE",
            symbol = livePos.symbol,
            summary = "24/7 Bot $tradeMode SELL ${FormatUtils.formatUnits(qtyToSell)} ${livePos.symbol} @ ${FormatUtils.formatPriceUsd(execPrice)}",
            detail = "Exp ${FormatUtils.formatPriceUsd(priceUsd)} -> Fill ${FormatUtils.formatPriceUsd(execPrice)} (${SlippageAndAuditTracker.formatSlippageLabel(sellSlippage.slippagePct)}) | P/L ${"%+.2f".format(realizedPnlUsd)}",
            timeLabel = stamp,
            expectedPriceUsd = sellSlippage.expectedPriceUsd,
            executedPriceUsd = execPrice,
            slippagePct = sellSlippage.slippagePct,
            exchangeTxId = krakenTxId
        )
        if (liveAccount.pushAlertsEnabled && NotificationPreferencesStore.load(applicationContext).androidPushTradeFills) {
            AlertNotificationHelper.sendNotification(
                applicationContext,
                "24/7 Bot Sell (${livePos.symbol})",
                "$tradeMode $orderType ${FormatUtils.formatUnits(qtyToSell)} ${livePos.symbol} (${"%+.2f".format(realizedPnlUsd)} P/L)$vaultReasonTag"
            )
        }
        val bgUid = firestoreRepo.boundUid
        val prevPers = PrometheusPersonalityStore.load(applicationContext, bgUid)
        val ddNow = DrawdownCircuitBreakerPreferences.load(applicationContext, bgUid)
        val bgPositionsNow = firestoreRepo.fetchPositionsOnceStrict().getOrNull() ?: listOf(updatedPos)
        val sellDisc = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = updatedAccount,
            positions = bgPositionsNow,
            quotesMap = latestBgQuotesMap,
            trades = latestBgTrades,
            drawdownBreaker = ddNow,
            personalityState = prevPers
        )
        val nextPers = PrometheusPersonalityEngine.evolvePersonality(
            previous = prevPers,
            trades = latestBgTrades,
            positions = bgPositionsNow,
            quotesMap = latestBgQuotesMap,
            volAssessment = CrossAssetVolatilityAssessment(
                regime = sellDisc.crossAssetVolRegime,
                cryptoVolIndexPct = sellDisc.cryptoVolIndexPct,
                highBetaTechVolIndexPct = sellDisc.highBetaTechVolIndexPct,
                blendedCrossVolPct = sellDisc.crossAssetVolPct,
                volCapMultiplier = sellDisc.volCapMultiplier,
                maxPositionCapPctOfEquity = sellDisc.maxPositionCapPctOfEquity
            ),
            selfChallenge = sellDisc.selfChallenge,
            breakerTripped = DrawdownCircuitBreaker.blocksBuyOrders(ddNow)
        )
        PrometheusPersonalityStore.save(applicationContext, nextPers, bgUid)
        return updatedAccount to updatedPos
    }

    private fun computeCashUsd(account: UserAccount, rates: Map<String, Double>): Double {
        return BotAccountLedger.totalTradableUsdIncludingBots(account, fxRates = rates)
    }

    private fun computeHoldingsUsd(
        positions: List<PortfolioPosition>,
        quotes: Map<String, MarketQuoteSummary>
    ): Double {
        return positions.sumOf { pos ->
            val px = quotes[pos.symbol]?.priceUsd ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(pos.symbol)
            pos.quantity * px
        }
    }

    private fun ensureServiceChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "AverageJoeTrading 24/7 Bots",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps AverageJoeTrading live feeds and auto-trade bots running 24/7"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun updateOngoingNotification(title: String, content: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        mgr.notify(SERVICE_NOTIFICATION_ID, buildNotification(title, content))
    }

    private fun buildNotification(title: String, content: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentIntent = PendingIntent.getActivity(this, 0, launchIntent, pendingFlags)

        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(64))
            .setContentText(content.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .build()
    }

    companion object {
        private const val SERVICE_CHANNEL_ID = "averagejoetrading_247_bots"
        private const val SERVICE_NOTIFICATION_ID = 24701
        private const val CYCLE_INTERVAL_MS = 60_000L
        private const val MIN_CYCLE_COOLDOWN_MS = 15_000L
    }
}
