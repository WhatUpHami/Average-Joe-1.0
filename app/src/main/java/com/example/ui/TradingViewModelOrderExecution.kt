package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.AlertNotificationHelper
import com.example.data.AlpacaApiException
import com.example.data.AlpacaBrokerClient
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.DualVenueExecutionAndTransferEngine
import com.example.data.ExecutionBrokerVenue
import com.example.data.FormatUtils
import com.example.data.KrakenApiException
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenPairSpec
import com.example.data.MarketCatalog
import com.example.data.PortfolioAnalyticsEngine
import com.example.data.PortfolioPosition
import com.example.data.PreTradeFundsGuard
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusTranchePreferences
import com.example.data.SlippageAndAuditTracker
import com.example.data.StockExecutionSessionRouter
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.service.AutoTradeCoordinator
import com.example.util.TimeFmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun TradingViewModel.confirmBuyOrderFromPopupImpl(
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

internal fun TradingViewModel.executeBuyOrderImpl(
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

internal suspend fun TradingViewModel.executeBuyOrderInternalImpl(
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
    val ddState = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
    if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) {
        val msg = "DRAWDOWN CIRCUIT BREAKER TRIPPED (-${"%.2f".format(Locale.US, ddState.drawdownPct)}%): New $symbol buy blocked until rearmed."
        _statusBanner.value = msg
        firestoreRepo.logAuditEvent(
            eventType = "ORDER_BLOCKED",
            actor = "PHONE_DESK",
            symbol = symbol,
            summary = "Drawdown Breaker blocked $symbol BUY",
            detail = msg,
            timeLabel = TimeFmt.dateTime(),
            expectedPriceUsd = priceUsd
        )
        showNoticePopup("Buy Blocked by Drawdown Breaker", "DRAWDOWN CIRCUIT BREAKER", msg, accentType = "WARNING", symbol = symbol)
        return@withLock false
    }

    val isKrakenLiveFlag = when (fundingSource) {
        BotFundingSource.CRYPTO_BOT -> account.cryptoBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
        BotFundingSource.EXPERT_BOT, BotFundingSource.EXPERT_CRYPTO_BOT ->
            account.expertBotLiveRealMoney || account.masterLiveRealMoney || _krakenLiveMode.value
        BotFundingSource.DESK -> account.masterLiveRealMoney || _krakenLiveMode.value
    }
    val isKrakenLiveCrypto = isKrakenLiveFlag && MarketCatalog.isCryptoSymbol(symbol)
    val isAlpacaLiveStock = !MarketCatalog.isCryptoSymbol(symbol) && _alpacaLiveEndpointEnabled.value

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

    val positionsSnapshotNow = currentPositionsList()
    val quotesSnapshotNow = _quotesMap.value
    val (allowedUsd, _) = BotAccountLedger.allowedUsdForBuy(
        account = verifiedAccount,
        source = fundingSource,
        isStockPurchase = isStock,
        stockGainPotentialPct = effPotential,
        positions = positionsSnapshotNow,
        quotesMap = quotesSnapshotNow,
        excludeSymbol = symbol
    )
    val alpacaLiveSnap = if (isAlpacaLiveStock) {
        AlpacaBrokerClient.accountSnapshotFlow.value?.takeIf { it.isLiveEndpoint }
    } else {
        null
    }
    val availableCashForTrade = BotAccountLedger.computeBrokerExecutionCashCap(
        account = verifiedAccount,
        source = fundingSource,
        symbol = symbol,
        isKrakenLiveCrypto = isKrakenLiveCrypto,
        liveKrakenSnapshot = liveSnapshot,
        isAlpacaLiveStock = isAlpacaLiveStock,
        alpacaLiveSnap = alpacaLiveSnap,
        positions = positionsSnapshotNow,
        quotesMap = quotesSnapshotNow,
        fxRates = _fxRates.value
    ).coerceAtLeast(if (fundingSource == BotFundingSource.DESK) allowedUsd else 0.0)

    val baseDesiredUsd = when {
        customUnits != null && customUnits > 0.0 -> customUnits * priceUsd
        customUsdAmount != null && customUsdAmount > 0.0 -> customUsdAmount
        else -> min(verifiedAccount.maxBuyTrade, availableCashForTrade * (verifiedAccount.riskPerTradePct / 100.0) * 5.0)
    }
    val prometheusAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
        symbol = symbol,
        baseDesiredUsd = baseDesiredUsd,
        fundingSource = fundingSource,
        account = verifiedAccount,
        positions = currentPositionsList(),
        quotesMap = _quotesMap.value,
        trades = tradesState.value,
        drawdownBreaker = ddState,
        personalityState = _prometheusPersonalityState.value,
        isLiveOrder = isKrakenLiveCrypto || isAlpacaLiveStock,
        liveSessionResetEpochMs = _prometheusReportResetEpochMs.value
    )
    if (prometheusAlloc.isBlockedAny) {
        val msg = prometheusAlloc.explanation
        _statusBanner.value = msg
        val summaryTitle = when {
            prometheusAlloc.blockedByPrometheusPersonality ->
                "Prometheus ${prometheusAlloc.personalityMood.shortBadge} Veto held $symbol BUY"
            prometheusAlloc.blockedByCashBuffer ->
                "Cash Buffer Floor (${prometheusAlloc.requiredCashBufferPct.roundToInt()}%) held $symbol BUY"
            prometheusAlloc.blockedBySectorCap ->
                "Sector Cap (35% on ${prometheusAlloc.sectorName}) held $symbol BUY"
            prometheusAlloc.blockedByLossCooldown ->
                "Anti-Whipsaw Cooldown (${prometheusAlloc.lossCooldownRemainingMinutes}m) held $symbol BUY"
            prometheusAlloc.blockedByEventShield ->
                "Event Risk Shield (${prometheusAlloc.eventRiskRegime.label}) held $symbol BUY"
            else ->
                "5m + VWAP Gate held $symbol BUY"
        }
        val popupTitle = when {
            prometheusAlloc.blockedByPrometheusPersonality -> "Prometheus Authority Veto ($symbol)"
            prometheusAlloc.blockedByCashBuffer -> "Cash Buffer Floor Active ($symbol)"
            prometheusAlloc.blockedBySectorCap -> "Sector Concentration Cap ($symbol)"
            prometheusAlloc.blockedByLossCooldown -> "Anti-Whipsaw Cooldown ($symbol)"
            prometheusAlloc.blockedByEventShield -> "Event Risk Shield Active ($symbol)"
            else -> "5m + VWAP Confirmation Gate ($symbol)"
        }
        val popupCategory = when {
            prometheusAlloc.blockedByPrometheusPersonality -> "PROMETHEUS PERSONALITY AUTHORITY"
            prometheusAlloc.blockedByCashBuffer -> "PROMETHEUS LIQUIDITY GUARD"
            prometheusAlloc.blockedBySectorCap -> "PROMETHEUS SECTOR CAP"
            prometheusAlloc.blockedByLossCooldown -> "PROMETHEUS ANTI-WHIPSAW"
            prometheusAlloc.blockedByEventShield -> "PROMETHEUS EVENT SHIELD"
            else -> "PROMETHEUS MTF+VWAP GATE"
        }
        firestoreRepo.logAuditEvent(
            eventType = "ORDER_BLOCKED",
            actor = if (fundingSource == BotFundingSource.DESK) "PHONE_DESK" else "PROMETHEUS_ALLOCATOR",
            symbol = symbol,
            summary = summaryTitle,
            detail = msg,
            timeLabel = TimeFmt.dateTime(),
            expectedPriceUsd = priceUsd
        )
        if (fundingSource == BotFundingSource.DESK) {
            showNoticePopup(
                popupTitle,
                popupCategory,
                msg,
                accentType = "WARNING",
                symbol = symbol
            )
        }
        return@withLock false
    }

    val krakenFloorUsd = krakenPairSpec?.costMin ?: 0.0
    var effectiveAvailableCash = availableCashForTrade
    if (prometheusAlloc.maxDeployableAboveBufferUsd < Double.MAX_VALUE) {
        effectiveAvailableCash = min(effectiveAvailableCash, prometheusAlloc.maxDeployableAboveBufferUsd)
    }
    if (prometheusAlloc.sectorRemainingHeadroomUsd < Double.MAX_VALUE) {
        effectiveAvailableCash = min(effectiveAvailableCash, prometheusAlloc.sectorRemainingHeadroomUsd)
    }
    val effectiveMaxBuyLimit = if (
        prometheusAlloc.inLiveProbation &&
        prometheusAlloc.probationCapUsd < Double.MAX_VALUE &&
        verifiedAccount.maxBuyTrade > 0.0
    ) {
        min(
            verifiedAccount.maxBuyTrade,
            max(prometheusAlloc.probationCapUsd, min(verifiedAccount.maxBuyTrade, krakenFloorUsd))
        )
    } else {
        verifiedAccount.maxBuyTrade
    }

    val desiredCostUsd = if (customUnits != null && customUnits > 0.0) {
        var unitBased = baseDesiredUsd * prometheusAlloc.volatilityMultiplier
        if (prometheusAlloc.inLiveProbation && prometheusAlloc.probationCapUsd < Double.MAX_VALUE) {
            unitBased = min(unitBased, max(prometheusAlloc.probationCapUsd, krakenFloorUsd))
        }
        if (prometheusAlloc.maxDeployableAboveBufferUsd < Double.MAX_VALUE) {
            unitBased = min(unitBased, prometheusAlloc.maxDeployableAboveBufferUsd)
        }
        if (prometheusAlloc.sectorRemainingHeadroomUsd < Double.MAX_VALUE) {
            unitBased = min(unitBased, prometheusAlloc.sectorRemainingHeadroomUsd)
        }
        unitBased
    } else {
        prometheusAlloc.adjustedUsd
    }

    val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
        symbol = symbol,
        priceUsd = priceUsd,
        requestedNotionalUsd = desiredCostUsd,
        availableCashUsd = effectiveAvailableCash,
        feePercent = verifiedAccount.feePercent,
        maxBuyTradeLimit = effectiveMaxBuyLimit,
        killSwitchActive = verifiedAccount.killSwitchActive,
        isLiveExchangeOrder = isKrakenLiveCrypto,
        lockedVaultUsd = verifiedAccount.lockedGainsVaultUsd,
        krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
        krakenCostMinUsd = krakenFloorUsd,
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
        val effectiveMaxSlipBps = if (prometheusAlloc.recommendLimitRouting && fundingSource != BotFundingSource.DESK) {
            min(verifiedAccount.maxSlippageBps, 18.0)
        } else {
            verifiedAccount.maxSlippageBps
        }
        val effectiveLimitFallback = verifiedAccount.slippageLimitFallbackEnabled ||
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

    var allocationUsd = verification.approvedNotionalUsd
    var feeUsd = verification.estimatedFeeUsd
    var totalDebitUsd = verification.totalDebitUsd
    var filledUnits = allocationUsd / priceUsd
    var execPrice = priceUsd
    var tradeMode = "PAPER"
    var krakenTxId = ""
    var krakenTxTag = ""

    if (isKrakenLiveCrypto) {
        try {
            if (!MarketCatalog.isCryptoDollarSymbol(symbol) &&
                liveSnapshot != null &&
                totalDebitUsd > liveSnapshot.usdFree + 0.01
            ) {
                var shortfallUsd = totalDebitUsd - liveSnapshot.usdFree
                for (stableSym in listOf("USDC", "USDT")) {
                    if (shortfallUsd <= 0.01) break
                    val availStableQty = liveSnapshot.assetBalances[stableSym] ?: 0.0
                    if (availStableQty <= 0.0) continue
                    val stablePx = MarketCatalog.resolveQuotePrice(_quotesMap.value, stableSym, 1.0).coerceIn(0.95, 1.05)
                    val convertUsd = min(availStableQty * stablePx, shortfallUsd * 1.004)
                    val convertUnits = (convertUsd / stablePx).coerceAtMost(availStableQty)
                    if (convertUnits * stablePx >= 1.0) {
                        krakenClient.submitMarketOrder(
                            symbol = stableSym,
                            side = "sell",
                            volume = convertUnits,
                            referencePriceUsd = stablePx
                        )
                        shortfallUsd = max(0.0, shortfallUsd - convertUnits * stablePx)
                    }
                }
            }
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
    } else if (isStock) {
        val routeDecision = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
            symbol = symbol,
            quote = spreadQuote,
            krakenLiveMode = _krakenLiveMode.value,
            krakenConfigured = KrakenExchangeClient.isCredentialsConfigured(),
            alpacaConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
            alpacaLiveEnabled = _alpacaLiveEndpointEnabled.value,
            krakenXStocksEnabled = _krakenXStocksEnabled.value
        )
        if (routeDecision.selectedVenue == ExecutionBrokerVenue.KRAKEN &&
            _krakenLiveMode.value &&
            KrakenExchangeClient.isCredentialsConfigured() &&
            KrakenExchangeClient.supportsTokenizedEquity(symbol)
        ) {
            try {
                val xOrderRes = krakenClient.submitMarketOrder(
                    symbol = routeDecision.executionTicker,
                    side = "buy",
                    volume = filledUnits,
                    referencePriceUsd = priceUsd
                )
                filledUnits = xOrderRes.filledUnits
                if (xOrderRes.executionPriceUsd > 0.0) execPrice = xOrderRes.executionPriceUsd
                tradeMode = "KRAKEN_LIVE"
                krakenTxId = xOrderRes.txid
                krakenTxTag = " [Kraken xStocks:${xOrderRes.txid}]"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val krakenErr = e as? KrakenApiException
                val msg = krakenErr?.detail ?: "Kraken xStocks Buy Failed ($symbol): ${e.localizedMessage ?: "Order error"}"
                _statusBanner.value = msg
                return@withLock false
            }
        } else {
            val useLiveAlpaca = _alpacaLiveEndpointEnabled.value
            val shouldRouteAlpaca = AlpacaBrokerClient.isCredentialsConfigured() &&
                (useLiveAlpaca || _alpacaPaperRoutingEnabled.value)
            val stockPlan = StockExecutionSessionRouter.buildExecutionPlan(
                symbol = symbol,
                side = "BUY",
                desiredNotionalUsd = allocationUsd,
                bidUsd = spreadQuote?.bidPriceUsd ?: 0.0,
                askUsd = spreadQuote?.askPriceUsd ?: 0.0,
                refPriceUsd = priceUsd,
                maxSlippageBps = verifiedAccount.maxSlippageBps,
                clockOverride = AlpacaBrokerClient.lastClockFlow.value
            )
            val shouldRespectQueue = routeDecision.selectedVenue != ExecutionBrokerVenue.KRAKEN &&
                stockPlan.shouldQueueForNextOpen &&
                (shouldRouteAlpaca || fundingSource != BotFundingSource.DESK)
            if (shouldRespectQueue) {
                val stampNow = TimeFmt.dateTime()
                if (fundingSource == BotFundingSource.DESK && orderTypeOverride != "LIMIT_BUY") {
                    firestoreRepo.addLimitOrder(
                        symbol = symbol,
                        side = "BUY",
                        triggerCondition = "AT_OR_BELOW",
                        targetPriceUsd = stockPlan.limitPriceUsd,
                        orderUsdAmount = allocationUsd,
                        orderUnits = 0.0,
                        sellAll = false,
                        trailingStopPct = trailingStopPctOverride ?: verifiedAccount.trailingStopPct,
                        note = stockPlan.explanation
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = if (fundingSource == BotFundingSource.DESK) "ORDER_QUEUED" else "ORDER_BLOCKED",
                    actor = if (fundingSource == BotFundingSource.DESK) "PHONE_DESK" else "PROMETHEUS_SESSION_ROUTER",
                    symbol = symbol,
                    summary = "${stockPlan.regime.shortBadge} queued $symbol BUY",
                    detail = stockPlan.explanation,
                    timeLabel = stampNow,
                    expectedPriceUsd = priceUsd
                )
                _statusBanner.value = stockPlan.explanation
                if (fundingSource == BotFundingSource.DESK) {
                    showNoticePopup(
                        title = "Stock Session Queue ($symbol)",
                        categoryTag = stockPlan.regime.shortBadge,
                        body = stockPlan.explanation,
                        accentType = "INFO",
                        symbol = symbol
                    )
                }
                return@withLock false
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
                        val stampNow = TimeFmt.dateTime()
                        firestoreRepo.logAuditEvent(
                            eventType = "ORDER_ROUTED",
                            actor = "ALPACA_ROUTER",
                            symbol = symbol,
                            summary = "${alpacaRes.endpointLabel} working ${stockPlan.orderType.uppercase(Locale.US)} BUY ($symbol)",
                            detail = "${stockPlan.explanation} • Status=${alpacaRes.status} id=${alpacaRes.orderId}",
                            timeLabel = stampNow,
                            expectedPriceUsd = priceUsd,
                            exchangeTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                        )
                        _statusBanner.value = "${alpacaRes.endpointLabel} ${stockPlan.regime.shortBadge} working limit for $symbol (ID ${alpacaRes.orderId.take(8)})."
                        return@withLock true
                    }
                    filledUnits = alpacaRes.filledQty
                    if (alpacaRes.filledAvgPriceUsd > 0.0) {
                        execPrice = alpacaRes.filledAvgPriceUsd
                    }
                    allocationUsd = filledUnits * execPrice
                    feeUsd = allocationUsd * feeRate
                    totalDebitUsd = allocationUsd + feeUsd
                    tradeMode = if (useLiveAlpaca) "KRAKEN_LIVE" else "PAPER"
                    krakenTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                    krakenTxTag = " [${alpacaRes.endpointLabel} txid:${alpacaRes.orderId} • ${stockPlan.regime.shortBadge}]"
                    AlpacaBrokerClient.markReconciledOrderId(appContext, firestoreRepo.boundUid, krakenTxId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val alpacaErr = e as? AlpacaApiException
                    val title = alpacaErr?.title ?: "Alpaca Buy Failed ($symbol)"
                    val msg = alpacaErr?.detail ?: "ALPACA BUY FAILED ($symbol): ${e.localizedMessage ?: "Order rejected"}"
                    val endpoint = alpacaErr?.endpoint ?: "/v2/orders ($symbol)"
                    _statusBanner.value = msg
                    reportCriticalApiError(
                        provider = "ALPACA BROKERAGE API",
                        title = title,
                        detailMessage = msg,
                        endpointOrSymbol = endpoint
                    )
                    return@withLock false
                }
            }
        }
    }

    val existingPos = currentPosition(symbol)
    val prevQty = existingPos?.quantity ?: 0.0
    val prevEntry = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
    val newTotalQty = prevQty + filledUnits
    val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty

    val baseTrailPct = when {
        trailingStopPctOverride != null && trailingStopPctOverride > 0.0 -> trailingStopPctOverride
        (existingPos?.customTrailingStopPct ?: 0.0) > 0.0 -> existingPos!!.customTrailingStopPct
        verifiedAccount.trailingStopEnabled -> verifiedAccount.trailingStopPct
        else -> 0.0
    }

    val trailArmed = baseTrailPct > 0.0
    val prevHwm = existingPos?.trailingHwmUsd ?: 0.0
    var newHwm = if (trailArmed) max(prevHwm, execPrice) else 0.0
    var effTrailPct = baseTrailPct
    var newTrigger = if (trailArmed) newHwm * (1.0 - (effTrailPct / 100.0)) else 0.0
    if (trailArmed &&
        trailingStopPctOverride == null &&
        (existingPos?.customTrailingStopPct ?: 0.0) <= 0.0 &&
        existingPos?.isUserManualOnly != true
    ) {
        val buyAdaptive = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
            pos = (existingPos ?: PortfolioPosition(symbol = symbol)).copy(
                quantity = newTotalQty,
                entryPriceUsd = newAvgEntry,
                trailingArmed = true,
                trailingPct = baseTrailPct,
                trailingHwmUsd = newHwm,
                trailingTriggerUsd = existingPos?.trailingTriggerUsd ?: 0.0
            ),
            currentPriceUsd = execPrice,
            quote = MarketCatalog.resolveQuote(_quotesMap.value, symbol),
            account = verifiedAccount
        )
        if (buyAdaptive.isActive) {
            effTrailPct = buyAdaptive.effectiveTrailPct
            newHwm = buyAdaptive.newHwmUsd
            newTrigger = buyAdaptive.newTriggerUsd
        }
    }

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
        }
    }

    val debitResult = BotAccountLedger.applyBuyDebitWithCryptoDollarPool(
        account = verifiedAccount,
        source = fundingSource,
        totalDebitUsd = totalDebitUsd,
        isStockPurchase = isStock,
        targetBuySymbol = symbol,
        positions = currentPositionsList(),
        quotesMap = _quotesMap.value
    )
    val debitedAccount = debitResult.updatedAccount
    val accountUpdates = debitResult.accountUpdates
    latestAccountSnapshot = debitedAccount
    for ((stableSym, newStableQty) in debitResult.stablecoinUnitUpdates) {
        val prevStable = latestPositionsSnapshot[stableSym]
        if (prevStable != null) {
            latestPositionsSnapshot[stableSym] = prevStable.copy(quantity = newStableQty)
        }
        firestoreRepo.updatePositionFields(stableSym, mapOf("quantity" to newStableQty))
    }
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

    if (prevQty <= 0.0) {
        PrometheusTranchePreferences.clearSymbol(appContext, firestoreRepo.boundUid, symbol)
    }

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
    evolvePrometheusPersonalityAfterActivity()
    return@withLock true
}

internal fun TradingViewModel.executeSellOrderImpl(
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

internal fun TradingViewModel.executeSellPercentageImpl(
    rawSymbol: String,
    percent: Double,
    reason: String = "Partial scale-out sell"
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
        reason = reason.ifBlank { "Sell ${"%.1f".format(cleanPct)}% of shares" }
    )
}

internal suspend fun TradingViewModel.executeSellOrderInternalImpl(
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

    val isStockSell = !MarketCatalog.isCryptoSymbol(symbol)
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
    } else if (isStockSell) {
        val useLiveAlpaca = _alpacaLiveEndpointEnabled.value
        val shouldRouteAlpaca = AlpacaBrokerClient.isCredentialsConfigured() &&
            (useLiveAlpaca || _alpacaPaperRoutingEnabled.value)
        val stockPlan = StockExecutionSessionRouter.buildExecutionPlan(
            symbol = symbol,
            side = "SELL",
            desiredNotionalUsd = qtyToSell * priceUsd,
            explicitUnits = qtyToSell,
            bidUsd = spreadQuote?.bidPriceUsd ?: 0.0,
            askUsd = spreadQuote?.askPriceUsd ?: 0.0,
            refPriceUsd = priceUsd,
            maxSlippageBps = verifiedAccount.maxSlippageBps,
            clockOverride = AlpacaBrokerClient.lastClockFlow.value
        )
        val shouldHoldForOpen = stockPlan.shouldQueueForNextOpen &&
            (shouldRouteAlpaca || (!isProtectiveExit && sellSource != BotFundingSource.DESK))
        if (shouldHoldForOpen) {
            val stampNow = TimeFmt.dateTime()
            if (sellSource == BotFundingSource.DESK && !isProtectiveExit) {
                firestoreRepo.addLimitOrder(
                    symbol = symbol,
                    side = "SELL",
                    triggerCondition = "AT_OR_ABOVE",
                    targetPriceUsd = stockPlan.limitPriceUsd,
                    orderUsdAmount = 0.0,
                    orderUnits = qtyToSell,
                    sellAll = sellAll,
                    trailingStopPct = 0.0,
                    note = stockPlan.explanation
                )
            }
            firestoreRepo.logAuditEvent(
                eventType = "ORDER_QUEUED",
                actor = if (sellSource == BotFundingSource.DESK) "PHONE_DESK" else "PROMETHEUS_SESSION_ROUTER",
                symbol = symbol,
                summary = "${stockPlan.regime.shortBadge} queued $symbol SELL",
                detail = stockPlan.explanation,
                timeLabel = stampNow,
                expectedPriceUsd = priceUsd
            )
            _statusBanner.value = stockPlan.explanation
            return@withLock false
        }
        if (shouldRouteAlpaca) {
            try {
                val alpacaUnits = if (stockPlan.extendedHours) stockPlan.wholeShareQty.toDouble() else qtyToSell
                val alpacaRes = alpacaClient.submitEquityOrder(
                    symbol = symbol,
                    side = "sell",
                    notionalUsd = alpacaUnits * priceUsd,
                    requestedUnits = alpacaUnits,
                    executionPlan = stockPlan,
                    isLiveEndpoint = useLiveAlpaca
                )
                if (!alpacaRes.isFilled) {
                    firestoreRepo.logAuditEvent(
                        eventType = "ORDER_ROUTED",
                        actor = "ALPACA_ROUTER",
                        symbol = symbol,
                        summary = "${alpacaRes.endpointLabel} working ${stockPlan.orderType.uppercase(Locale.US)} SELL ($symbol)",
                        detail = "${stockPlan.explanation} • Status=${alpacaRes.status} id=${alpacaRes.orderId}",
                        timeLabel = TimeFmt.dateTime(),
                        expectedPriceUsd = priceUsd,
                        exchangeTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                    )
                    _statusBanner.value = "${alpacaRes.endpointLabel} ${stockPlan.regime.shortBadge} working SELL limit for $symbol (ID ${alpacaRes.orderId.take(8)})."
                    return@withLock true
                }
                qtyToSell = alpacaRes.filledQty
                if (alpacaRes.filledAvgPriceUsd > 0.0) execPrice = alpacaRes.filledAvgPriceUsd
                tradeMode = if (useLiveAlpaca) "KRAKEN_LIVE" else "PAPER"
                krakenTxId = "${alpacaRes.endpointLabel}:${alpacaRes.orderId}"
                krakenTxTag = " [${alpacaRes.endpointLabel} txid:${alpacaRes.orderId} • ${stockPlan.regime.shortBadge}]"
                AlpacaBrokerClient.markReconciledOrderId(appContext, firestoreRepo.boundUid, krakenTxId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val alpacaErr = e as? AlpacaApiException
                val title = alpacaErr?.title ?: "Alpaca Sell Failed ($symbol)"
                val msg = alpacaErr?.detail ?: "ALPACA SELL FAILED ($symbol): ${e.localizedMessage ?: "Order rejected"}"
                val endpoint = alpacaErr?.endpoint ?: "/v2/orders ($symbol)"
                _statusBanner.value = msg
                reportCriticalApiError(
                    provider = "ALPACA BROKERAGE API",
                    title = title,
                    detailMessage = msg,
                    endpointOrSymbol = endpoint
                )
                return@withLock false
            }
        }
    }

    val grossUsd = qtyToSell * execPrice
    val feeRate = verifiedAccount.feePercent / 100.0
    val feeUsd = grossUsd * feeRate
    val netProceedsUsd = max(0.0, grossUsd - feeUsd)
    val entryBasis = pos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
    val realizedPnlUsd = (execPrice - entryBasis) * qtyToSell - feeUsd
    val skimPct = if (MarketCatalog.isCryptoSymbol(symbol)) 35.0 else (if (verifiedAccount.vaultReservePct > 0.0) verifiedAccount.vaultReservePct else 35.0)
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
    val cleanedQty = if (remainingQty * execPrice < 0.01) 0.0 else remainingQty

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
    if (cleanedQty <= 0.0) {
        PrometheusTranchePreferences.clearSymbol(appContext, firestoreRepo.boundUid, symbol)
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
    evolvePrometheusPersonalityAfterActivity()
    return@withLock true
}

internal fun TradingViewModel.armTrailingStopOnPositionImpl(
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

internal fun TradingViewModel.placeTargetLimitOrderImpl(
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
            val prometheusLimitAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
                symbol = sym,
                baseDesiredUsd = reqNotional,
                fundingSource = BotFundingSource.DESK,
                account = accNow,
                positions = currentPositionsList(),
                quotesMap = _quotesMap.value,
                trades = tradesState.value,
                drawdownBreaker = _drawdownBreakerState.value,
                isLiveOrder = isKrakenLiveCrypto,
                liveSessionResetEpochMs = _prometheusReportResetEpochMs.value
            )
            if (prometheusLimitAlloc.blockedByCashBuffer || prometheusLimitAlloc.blockedBySectorCap) {
                val msg = prometheusLimitAlloc.explanation
                _statusBanner.value = msg
                val title = if (prometheusLimitAlloc.blockedByCashBuffer) "Cash Buffer Floor Active ($sym)" else "Sector Concentration Cap ($sym)"
                val badge = if (prometheusLimitAlloc.blockedByCashBuffer) "PROMETHEUS LIQUIDITY GUARD" else "PROMETHEUS SECTOR CAP"
                showNoticePopup(title, badge, msg, accentType = "WARNING", symbol = sym)
                return@launch
            }
            val limitFloorUsd = pairSpec?.costMin ?: 0.0
            var effAvailLimitUsd = availUsd
            if (prometheusLimitAlloc.maxDeployableAboveBufferUsd < Double.MAX_VALUE) {
                effAvailLimitUsd = min(effAvailLimitUsd, prometheusLimitAlloc.maxDeployableAboveBufferUsd)
            }
            if (prometheusLimitAlloc.sectorRemainingHeadroomUsd < Double.MAX_VALUE) {
                effAvailLimitUsd = min(effAvailLimitUsd, prometheusLimitAlloc.sectorRemainingHeadroomUsd)
            }
            val effMaxLimitCap = if (
                prometheusLimitAlloc.inLiveProbation &&
                prometheusLimitAlloc.probationCapUsd < Double.MAX_VALUE &&
                accNow.maxBuyTrade > 0.0
            ) {
                min(accNow.maxBuyTrade, max(prometheusLimitAlloc.probationCapUsd, min(accNow.maxBuyTrade, limitFloorUsd)))
            } else {
                accNow.maxBuyTrade
            }
            val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
                symbol = sym,
                priceUsd = refPrice,
                requestedNotionalUsd = prometheusLimitAlloc.adjustedUsd,
                availableCashUsd = effAvailLimitUsd,
                feePercent = accNow.feePercent,
                maxBuyTradeLimit = effMaxLimitCap,
                killSwitchActive = accNow.killSwitchActive,
                isLiveExchangeOrder = isKrakenLiveCrypto,
                lockedVaultUsd = accNow.lockedGainsVaultUsd,
                krakenOrderMinUnits = pairSpec?.orderMin ?: 0.0,
                krakenCostMinUsd = limitFloorUsd,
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
