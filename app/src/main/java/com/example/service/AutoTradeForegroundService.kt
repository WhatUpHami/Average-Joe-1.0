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
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoFastBotPreferences
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DeepLearningTradingAgent
import com.example.data.FirestoreRepository
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonPreferences
import com.example.data.InvestorPortfoliosCatalog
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
import com.example.data.SlippageAndAuditTracker
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    @Volatile
    private var latestBgQuotesMap: Map<String, MarketQuoteSummary> = emptyMap()

    override fun onCreate() {
        super.onCreate()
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

            val notifPrefs = NotificationPreferencesStore.load(applicationContext)
            val profitBotOn = ProfitFirstBotPreferences.isBotEnabled(applicationContext)
            val activeInvestorId = ProfitFirstBotPreferences.getActiveInvestorId(applicationContext)
            val activeProfile = InvestorPortfoliosCatalog.findProfile(activeInvestorId)
            val unconstrained = ProfitFirstBotPreferences.isUnconstrainedMode(applicationContext)
            val profitAggression = ProfitFirstBotPreferences.getAggression(applicationContext)
            val profitMode = ProfitFirstBotPreferences.getBotMode(applicationContext)

            val cryptoConfig = CryptoFastBotPreferences.load(applicationContext)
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
            if (System.currentTimeMillis() - AutoTradeCoordinator.lastForegroundHeartbeatMs < 15_000L) {
                return@withLock
            }

            // Re-fetch fresh account and positions AFTER the network quote loop so stale cash is never written back
            account = firestoreRepo.fetchAccountOnceStrict().getOrNull() ?: return@withLock
            positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { return@withLock }
            if (account.killSwitchActive || !firestoreRepo.isSessionCurrent()) return@withLock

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
                    ProfitFirstBotPreferences.setBotEnabled(applicationContext, false)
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

            val executedEvents = mutableListOf<String>()

            // 1. Evaluate Trailing Stops, Fixed Stop-Loss, and Take-Profit Exits
            val mutablePositions = positions.toMutableList()
            for (i in mutablePositions.indices) {
                val pos = mutablePositions[i]
                if (pos.quantity <= 0.0) continue
                val quote = quotesMap[pos.symbol] ?: continue
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val px = quote.priceUsd

                if (pos.trailingArmed && pos.trailingPct > 0.0) {
                    var hwm = pos.trailingHwmUsd.takeIf { it > 0.0 } ?: px
                    var trig = pos.trailingTriggerUsd
                    if (px > hwm) {
                        hwm = px
                        trig = hwm * (1.0 - (pos.trailingPct / 100.0))
                        firestoreRepo.updatePositionFields(
                            pos.symbol,
                            mapOf("trailingHwmUsd" to hwm, "trailingTriggerUsd" to trig)
                        )
                    } else if (trig <= 0.0) {
                        trig = hwm * (1.0 - (pos.trailingPct / 100.0))
                    }
                    if (trig > 0.0 && px <= trig) {
                        val sold = performBgSell(
                            account = account,
                            position = pos,
                            priceUsd = px,
                            customUsd = null,
                            sellAll = true,
                            orderType = "TRAILING_STOP",
                            confidence = pos.aiConfidence,
                            reason = "[24/7 BG] Trailing Stop triggered (-${"%.2f".format(pos.trailingPct)}%)"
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

            val fullAiControl = AiFullControlPreferences.isFullControlEnabled(applicationContext)
            val preAssessment = if (fullAiControl) {
                AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
                    account = account,
                    positions = positions,
                    quotesMap = quotesMap,
                    fullControlActive = true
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
                val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd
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
                    growthHorizon = expertHorizon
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
                    val bought = performBgBuy(
                        account = account,
                        symbol = plan.symbol,
                        existingPos = pos,
                        priceUsd = px,
                        usdAmount = plan.usdAmount,
                        trailPctOverride = plan.trailStopPct,
                        confidence = plan.confidence,
                        reason = "[24/7 PROFIT-BOT • ${activeProfile.investorName}] ${plan.reason}",
                        fundingSource = BotFundingSource.EXPERT_BOT,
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
                    val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd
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
                    growthHorizon = cryptoHorizon
                )
                for (sig in cryptoSignals.filter { it.action == "TAKE_PROFIT" || it.action == "STOP_LOSS" }.take(2)) {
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
                        reason = "[CRYPTO-BOT • ${cryptoConfig.strategy.label}] ${sig.reason}"
                    )
                    if (sold != null) {
                        account = sold.first
                        positions = firestoreRepo.fetchPositionsOnceStrict().getOrElse { positions }
                        executedEvents.add("CRYPTO-EXIT ${sig.symbol}")
                    }
                }
                val sweepLimit = cryptoConfig.aggression.maxTradesPerSweep.coerceIn(1, 3)
                for (sig in cryptoSignals.filter { it.action in listOf("SCALP_BUY", "SWING_BUY", "LONG_BUY") }.take(sweepLimit)) {
                    if (!SyncDiagnostics.isProviderQuote(quotesMap[sig.symbol])) continue
                    val existingPos = positions.firstOrNull { it.symbol == sig.symbol }
                    if (existingPos?.isUserManualOnly == true) continue
                    val botCashLeft = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.CRYPTO_BOT).activePoolUsd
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
                val lossPool = finalPositions.filter { it.quantity > 0.0 && it.entryPriceUsd > 0.0 }
                    .sumOf { p ->
                        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
                        val pnl = (px - p.entryPriceUsd) * p.quantity
                        if (pnl < 0.0) pnl else 0.0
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
                        "lastDailySnapshotSource" to "PHONE_BG_SERVICE",
                        "lastUnrealizedLossesUsd" to lossPool
                    )
                )
                firestoreRepo.logAuditEvent(
                    eventType = "DAILY_SNAPSHOT",
                    actor = "PHONE_BG_SERVICE",
                    symbol = "EOD",
                    summary = "24/7 BG EOD Equity $${"%.2f".format(finalEquity)} • Tax Loss Pool ${FormatUtils.formatSignedCurrency(lossPool, SupportedCurrency.USD, emptyMap())}",
                    detail = "Scheduled background EOD snapshot for $today",
                    timeLabel = TimeFmt.dateTime()
                )
                executedEvents.add("EOD Tax Snapshot ($today)")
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
        val livePos = firestoreRepo.fetchPositionsOnceStrict().getOrNull()?.firstOrNull { it.symbol == symbol } ?: existingPos
        val isStock = !MarketCatalog.isCryptoSymbol(symbol)
        val isLiveKraken = KrakenExchangeClient.isLiveModeEnabled(applicationContext) && !isStock

        var effectiveAccount = liveAccount
        var krakenPairSpec: KrakenPairSpec? = null
        var liveUsdFree: Double? = null
        if (isLiveKraken) {
            try {
                val snap = krakenClient.fetchLiveBalances()
                krakenPairSpec = krakenClient.getOrFetchPairSpec(symbol)
                liveUsdFree = snap.usdFree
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

        val effPotential = stockGainPotentialPct ?: (confidence * 100.0)
        val (allowedUsd, _) = BotAccountLedger.allowedUsdForBuy(
            account = effectiveAccount,
            source = fundingSource,
            isStockPurchase = isStock,
            stockGainPotentialPct = effPotential
        )
        val availCashForTrade = liveUsdFree ?: allowedUsd
        val buyGuard = PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = symbol,
            priceUsd = priceUsd,
            requestedNotionalUsd = usdAmount,
            availableCashUsd = availCashForTrade,
            feePercent = effectiveAccount.feePercent,
            maxBuyTradeLimit = effectiveAccount.maxBuyTrade,
            killSwitchActive = effectiveAccount.killSwitchActive,
            isLiveExchangeOrder = isLiveKraken,
            lockedVaultUsd = effectiveAccount.lockedGainsVaultUsd,
            krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = krakenPairSpec?.costMin ?: 0.0,
            lotDecimals = krakenPairSpec?.lotDecimals ?: 6
        )
        if (!buyGuard.approved) return null

        val spreadQuote = latestBgQuotesMap[symbol]
        if (orderTypeOverride != "LIMIT_BUY" && spreadQuote != null) {
            val breaker = SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
                symbol = symbol,
                side = "BUY",
                bidPriceUsd = spreadQuote.bidPriceUsd,
                askPriceUsd = spreadQuote.askPriceUsd,
                spreadPct = spreadQuote.spreadPct,
                referencePriceUsd = priceUsd,
                maxSlippageBps = effectiveAccount.maxSlippageBps,
                limitFallbackEnabled = effectiveAccount.slippageLimitFallbackEnabled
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

        val allocationUsd = buyGuard.approvedNotionalUsd
        val feeUsd = buyGuard.estimatedFeeUsd
        val totalDebitUsd = buyGuard.totalDebitUsd
        var filledUnits = allocationUsd / priceUsd
        var execPrice = priceUsd
        var tradeMode = "PAPER"
        var krakenTxId = ""
        var krakenTag = ""

        if (isLiveKraken) {
            try {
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
        }

        val prevQty = livePos?.quantity ?: 0.0
        val prevEntry = livePos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
        val newTotalQty = prevQty + filledUnits
        val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty
        val effTrail = if (trailPctOverride > 0.0) trailPctOverride else if (effectiveAccount.trailingStopEnabled) effectiveAccount.trailingStopPct else 0.0
        val trailArmed = effTrail > 0.0
        val newHwm = if (trailArmed) max(livePos?.trailingHwmUsd ?: 0.0, execPrice) else 0.0
        val newTrigger = if (trailArmed) newHwm * (1.0 - (effTrail / 100.0)) else 0.0
        val (updatedAccount, accountUpdates) = BotAccountLedger.applyBuyDebit(
            account = effectiveAccount,
            source = fundingSource,
            totalDebitUsd = totalDebitUsd,
            isStockPurchase = isStock
        )

        firestoreRepo.updateAccountFields(accountUpdates)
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
        return updatedAccount to updatedPos
    }

    private fun computeCashUsd(account: UserAccount, rates: Map<String, Double>): Double {
        return BotAccountLedger.totalTradableUsdIncludingBots(account)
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
        private const val CYCLE_INTERVAL_MS = 30_000L
        private const val MIN_CYCLE_COOLDOWN_MS = 28_000L
    }
}
