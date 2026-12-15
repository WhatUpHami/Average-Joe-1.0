package com.example.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.AiBotWatchlistItem
import com.example.data.AiDecisionResult
import com.example.data.AlertNotificationHelper
import com.example.data.AlpacaBrokerClient
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastBotEngine
import com.example.data.CryptoToStockRotationEngine
import com.example.data.CryptoToStockRotationPreferences
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.DualBotSafetyGate
import com.example.data.FormatUtils
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.KrakenExchangeClient
import com.example.data.MarketCatalog
import com.example.data.ProfitFirstBotPreferences
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.PrometheusTradingAgent
import com.example.data.ScreenerItem
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SyncDiagnostics
import com.example.data.SystemNoticePopup
import com.example.data.TradeArchetype
import com.example.data.TradeDiscoverySetup
import com.example.util.TimeFmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG_BOTS_MARKET = "TradingViewModel"

internal fun TradingViewModel.runDeepLearningAgentForSymbolImpl(rawSymbol: String, fuseWithGemini: Boolean = true) {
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

internal fun TradingViewModel.executeDeepLearningAgentSignalImpl(rawSymbol: String) {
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

internal fun TradingViewModel.selectInvestorPortfolioImpl(investorId: String) {
    _activeInvestorId.value = investorId
    ProfitFirstBotPreferences.setActiveInvestorId(appContext, investorId, firestoreRepo.boundUid)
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

internal fun TradingViewModel.cloneInvestorPortfolioImpl(investorId: String, totalAllocationUsd: Double = 250.0) {
    val profile = InvestorPortfoliosCatalog.findProfile(investorId)
    _activeInvestorId.value = profile.id
    ProfitFirstBotPreferences.setActiveInvestorId(appContext, profile.id, firestoreRepo.boundUid)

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

internal fun TradingViewModel.runProfitFirstBotCycleImpl(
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
    ProfitFirstBotPreferences.setActiveInvestorId(appContext, profile.id, firestoreRepo.boundUid)

    viewModelScope.launch {
        val account = accountState.value
        val ddState = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
        if (executeTrades && (account.killSwitchActive || DrawdownCircuitBreaker.blocksBuyOrders(ddState))) {
            val msg = if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) {
                "DRAWDOWN CIRCUIT BREAKER TRIPPED (-${"%.2f".format(Locale.US, ddState.drawdownPct)}%): Profit Bot paused. Rearm breaker to resume."
            } else {
                "KILL SWITCH ACTIVE: Profit Bot trades paused. Unlock desk to allow live bot execution."
            }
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
            val expertPoolUsd = BotAccountLedger.computeFundingAvailability(
                account = account,
                source = BotFundingSource.EXPERT_BOT,
                positions = positionsState.value,
                quotesMap = updatedMap,
                reserveUsdBuffer = true,
                fxRates = _fxRates.value,
                alpacaSnapshot = AlpacaBrokerClient.accountSnapshotFlow.value
            ).activePoolUsd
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
                growthHorizon = _expertGrowthHorizon.value,
                trades = tradesState.value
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

            for (plan in report.plans.filter { it.action == "BUY" }) {
                val quote = updatedMap[plan.symbol]
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val asset = MarketCatalog.findAsset(plan.symbol)
                firestoreRepo.upsertPositionIfAbsent(plan.symbol, asset.name, asset.category)
                val dlFundingSource = if (plan.usedCryptoFunds || MarketCatalog.isCryptoSymbol(plan.symbol)) {
                    BotFundingSource.EXPERT_CRYPTO_BOT
                } else {
                    BotFundingSource.EXPERT_BOT
                }
                val ok = executeBuyOrderInternal(
                    symbol = plan.symbol,
                    priceUsd = quote!!.priceUsd,
                    customUsdAmount = plan.usdAmount,
                    trailingStopPctOverride = plan.trailStopPct,
                    confidence = plan.confidence,
                    reason = "[DL AGENT • ${profile.investorName}] ${plan.reason}",
                    fundingSource = dlFundingSource,
                    stockGainPotentialPct = plan.gainPotentialPct.toDouble()
                )
                if (ok) {
                    executedNotes.add("BUY ${plan.symbol} ($${"%.0f".format(plan.usdAmount)})")
                }
            }

            tryExecuteCryptoToStockRotationInternal(updatedMap)?.let { note ->
                executedNotes.add(note)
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
            Log.e(TAG_BOTS_MARKET, "Profit Bot cycle failed", e)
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

internal fun TradingViewModel.refreshAiBotWatchlistImpl() {
    val quotes = _quotesMap.value
    val positions = positionsState.value
    val account = accountState.value
    val totalEq = totalEquityInUsd(account, positions, quotes)
    val items = mutableListOf<AiBotWatchlistItem>()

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

internal fun TradingViewModel.refreshTradeDiscoverySetupsImpl() {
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

internal fun TradingViewModel.runCryptoFastBotCycleImpl(fromTimer: Boolean = false) {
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
        val ddState = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
        if (account.killSwitchActive || DrawdownCircuitBreaker.blocksBuyOrders(ddState)) {
            if (!fromTimer) {
                _statusBanner.value = if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) {
                    "DRAWDOWN CIRCUIT BREAKER TRIPPED: Fast Crypto Bot trades paused."
                } else {
                    "KILL SWITCH ACTIVE: Fast Crypto Bot trades paused."
                }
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

        if (cfg.enabled || !fromTimer) {
            val maxBuys = cfg.aggression.maxTradesPerSweep.coerceIn(1, 3)
            for (sig in signals.filter {
                it.action in listOf("LONG_HOLD_BUY", "QUICK_SELL_BUY", "SCALP_BUY", "SWING_BUY", "LONG_BUY")
            }.take(maxBuys)) {
                val q = updatedMap[sig.symbol]
                if (!SyncDiagnostics.isProviderQuote(q)) continue
                val existingPos = currentPosition(sig.symbol)
                if (existingPos?.isUserManualOnly == true) continue
                val botCashLeft = BotAccountLedger.computeFundingAvailability(
                    account = currentAccount(),
                    source = BotFundingSource.CRYPTO_BOT,
                    positions = livePositions,
                    quotesMap = updatedMap,
                    excludeSymbol = sig.symbol,
                    reserveUsdBuffer = true,
                    fxRates = _fxRates.value
                ).activePoolUsd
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

internal fun TradingViewModel.flattenAllCryptoImpl() {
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

internal fun TradingViewModel.askGeminiForSymbolImpl(rawSymbol: String) {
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
            Log.e(TAG_BOTS_MARKET, "Gemini R:R timed out", e)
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
            Log.e(TAG_BOTS_MARKET, "Gemini R:R failed", e)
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

internal fun TradingViewModel.runPortfolioAiCycleImpl(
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
    val ddState = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
    if (account.killSwitchActive || (executeTrades && DrawdownCircuitBreaker.blocksBuyOrders(ddState))) {
        val msg = if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) {
            "DRAWDOWN CIRCUIT BREAKER TRIPPED (-${"%.2f".format(Locale.US, ddState.drawdownPct)}%): Rearm breaker before running AI auto-trades."
        } else {
            "KILL SWITCH ACTIVE: Unlock first to run AI cycle."
        }
        _statusBanner.value = msg
        if (!fromBackgroundTimer) {
            showNoticePopup("Trading Guard Active", "SECURITY GUARD", msg, accentType = "WARNING")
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
                    Log.e(TAG_BOTS_MARKET, "AI evaluation error for ${pos.symbol}", e)
                    errors.add("${pos.symbol}: ${e.localizedMessage ?: "error"}")
                }
            }

            if (executeTrades && accountState.value.autoTradeEnabled && !accountState.value.killSwitchActive) {
                try {
                    tryExecuteCryptoToStockRotationInternal(_quotesMap.value.toMutableMap())?.let { note ->
                        executedActions.add(note)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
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

internal fun TradingViewModel.runScreenerAiScanImpl() {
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
            Log.e(TAG_BOTS_MARKET, "Screener AI scan failed", e)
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

internal fun TradingViewModel.buildScreenerItemsImpl(): List<ScreenerItem> {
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

internal suspend fun TradingViewModel.saveAiDecisionToPositionImpl(symbol: String, decision: AiDecisionResult) {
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

internal fun TradingViewModel.runScreenerAndAutoInvestImpl() {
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

internal suspend fun TradingViewModel.tryExecuteCryptoToStockRotationInternal(
    workingQuotes: MutableMap<String, com.example.data.MarketQuoteSummary>
): String? {
    if (!_autoCryptoToStockRotationEnabled.value) return null
    val uid = firestoreRepo.boundUid
    if (CryptoToStockRotationPreferences.isCooldownActive(appContext, uid)) return null
    val acc = currentAccount()
    if (acc.killSwitchActive) return null
    val ddState = DrawdownCircuitBreakerPreferences.load(appContext, uid)
    if (DrawdownCircuitBreaker.blocksBuyOrders(ddState)) return null

    val curPositions = currentPositionsList()
    val hasCryptoToRotate = curPositions.any { pos ->
        val sym = MarketCatalog.cleanSymbol(pos.symbol)
        MarketCatalog.isCryptoSymbol(sym) &&
            !MarketCatalog.isCryptoDollarSymbol(sym) &&
            pos.quantity > 0.0 &&
            !pos.isUserManualOnly
    }
    if (!hasCryptoToRotate) return null

    for (cand in CryptoToStockRotationEngine.DEFAULT_STOCK_CANDIDATES) {
        if (workingQuotes[cand] == null) {
            try {
                val q = marketRepo.fetchQuoteAndCharts(cand)
                workingQuotes[cand] = q
            } catch (_: Exception) {
            }
        }
    }
    _quotesMap.value = _quotesMap.value + workingQuotes

    val plan = CryptoToStockRotationEngine.evaluateBestRotation(
        account = acc,
        positions = curPositions,
        quotesMap = workingQuotes,
        trades = tradesState.value,
        dlTelemetryMap = _dlTelemetryMap.value,
        krakenLiveMode = _krakenLiveMode.value,
        krakenConfigured = KrakenExchangeClient.isCredentialsConfigured(),
        alpacaConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
        alpacaLiveEnabled = _alpacaLiveEndpointEnabled.value,
        krakenXStocksEnabled = _krakenXStocksEnabled.value
    ) ?: return null

    val sourceQuote = workingQuotes[plan.sourceCryptoSymbol] ?: return null
    val targetQuote = workingQuotes[plan.targetStockSymbol] ?: return null
    if (!SyncDiagnostics.isProviderQuote(sourceQuote) || !SyncDiagnostics.isProviderQuote(targetQuote)) return null

    val sellOk = executeSellOrderInternal(
        symbol = plan.sourceCryptoSymbol,
        priceUsd = sourceQuote.priceUsd,
        customUnits = plan.sellUnits,
        orderType = "MARKET",
        confidence = 0.78,
        reason = "[CRYPTO->STOCK ROTATION] ${plan.rationale}"
    )
    if (!sellOk) return null

    CryptoToStockRotationPreferences.markRotationExecuted(appContext, uid = uid)
    val asset = MarketCatalog.findAsset(plan.targetStockSymbol)
    firestoreRepo.upsertPositionIfAbsent(plan.targetStockSymbol, asset.name, asset.category)

    val buyOk = executeBuyOrderInternal(
        symbol = plan.targetStockSymbol,
        priceUsd = targetQuote.priceUsd,
        customUsdAmount = plan.targetBuyUsd,
        trailingStopPctOverride = currentAccount().trailingStopPct,
        confidence = 0.80,
        reason = "[CRYPTO->STOCK ROTATION • ${plan.targetVenueLabel}] ${plan.rationale}",
        fundingSource = BotFundingSource.EXPERT_BOT
    )
    return if (buyOk) {
        "ROTATE ${plan.sourceCryptoSymbol}->${plan.targetStockSymbol} (+${"%.1f".format(Locale.US, plan.netAlphaAdvantagePct)}%)"
    } else {
        "ROTATE-SELL ${plan.sourceCryptoSymbol}"
    }
}

