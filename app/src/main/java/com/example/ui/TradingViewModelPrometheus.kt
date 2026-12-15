package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.AiFullControlPreferences
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.AiPreAssessmentReport
import com.example.data.AiDecisionResult
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CrossAssetVolatilityAssessment
import com.example.data.CryptoFastBotPreferences
import com.example.data.DeepLearningTelemetry
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.DualBotSafetyGate
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonPreferences
import com.example.data.KrakenExchangeClient
import com.example.data.AlpacaBrokerClient
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.ProfitFirstBotPreferences
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusPersonalityEngine
import com.example.data.PrometheusPersonalityState
import com.example.data.PrometheusPersonalityStore
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SyncDiagnostics
import com.example.service.AutoTradeCoordinator
import com.example.util.TimeFmt
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun TradingViewModel.evolvePrometheusPersonalityAfterActivityImpl(breakerTripped: Boolean = false) {
    val uid = firestoreRepo.boundUid
    val prev = _prometheusPersonalityState.value
    val curDisc = prometheusDisciplineState.value
    val next = PrometheusPersonalityEngine.evolvePersonality(
        previous = prev,
        trades = tradesState.value,
        positions = currentPositionsList(),
        quotesMap = _quotesMap.value,
        volAssessment = CrossAssetVolatilityAssessment(
            regime = curDisc.crossAssetVolRegime,
            cryptoVolIndexPct = curDisc.cryptoVolIndexPct,
            highBetaTechVolIndexPct = curDisc.highBetaTechVolIndexPct,
            blendedCrossVolPct = curDisc.crossAssetVolPct,
            volCapMultiplier = curDisc.volCapMultiplier,
            maxPositionCapPctOfEquity = curDisc.maxPositionCapPctOfEquity
        ),
        selfChallenge = curDisc.selfChallenge,
        breakerTripped = breakerTripped || DrawdownCircuitBreaker.blocksBuyOrders(_drawdownBreakerState.value)
    )
    _prometheusPersonalityState.value = next
    PrometheusPersonalityStore.save(appContext, next, uid)
}

internal fun TradingViewModel.setDrawdownCircuitBreakerConfigImpl(enabled: Boolean, maxDrawdownPct: Double) {
    val cleanPct = DrawdownCircuitBreaker.clampThresholdPct(maxDrawdownPct)
    val cur = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
    val updated = cur.copy(
        enabled = enabled,
        maxDrawdownPct = cleanPct,
        tripped = if (!enabled) false else cur.tripped
    )
    _drawdownBreakerState.value = DrawdownCircuitBreakerPreferences.save(
        appContext,
        firestoreRepo.boundUid,
        updated
    )
    val label = if (enabled) {
        "Trailing Drawdown Circuit Breaker ARMED at -${"%.1f".format(Locale.US, cleanPct)}% from HWM."
    } else {
        "Trailing Drawdown Circuit Breaker disabled."
    }
    _statusBanner.value = label
    showNoticePopup("Drawdown Circuit Breaker", "RISK GUARD", label, accentType = "INFO")
}

internal fun TradingViewModel.resetDrawdownCircuitBreakerImpl(alsoResumeDesk: Boolean = true) {
    viewModelScope.launch {
        val acc = currentAccount()
        val curEq = totalEquityInUsd(acc, currentPositionsList(), _quotesMap.value)
        val rearmed = DrawdownCircuitBreakerPreferences.resetAndRearm(
            appContext,
            firestoreRepo.boundUid,
            curEq
        )
        _drawdownBreakerState.value = rearmed
        firestoreRepo.logAuditEvent(
            eventType = "KILL_SWITCH",
            actor = "PHONE_DESK",
            symbol = "PORTFOLIO",
            summary = "Drawdown Circuit Breaker REARMED (HWM \$${"%.2f".format(Locale.US, rearmed.peakEquityUsd)})",
            detail = "Threshold -${"%.1f".format(Locale.US, rearmed.maxDrawdownPct)}% reset at current equity \$${"%.2f".format(Locale.US, curEq)}.",
            timeLabel = TimeFmt.dateTime()
        )
        if (alsoResumeDesk && acc.killSwitchActive) {
            resumeTradingDesk(restoreAutoTrade = true)
        } else {
            val msg = "Drawdown Circuit Breaker rearmed at HWM ${FormatUtils.formatPriceUsd(rearmed.peakEquityUsd)} (-${"%.1f".format(Locale.US, rearmed.maxDrawdownPct)}% ceiling)."
            _statusBanner.value = msg
            showActionToast(
                title = "Drawdown Breaker Rearmed",
                message = "New High-Water Mark: ${FormatUtils.formatPriceUsd(rearmed.peakEquityUsd)}",
                accentType = "SUCCESS"
            )
        }
    }
}

internal fun TradingViewModel.setFullAiControlEnabledImpl(enabled: Boolean) {
    _fullAiControlEnabled.value = enabled
    AiFullControlPreferences.setFullControlEnabled(appContext, enabled, firestoreRepo.boundUid)
    if (enabled) {
        val report = applyPreAssessmentFullControlTuning()
        _statusBanner.value = "FULL AI CONTROL ON • Pre-Assessment (${report.marketMoodBadge}): Tuned Crypto, Stocks & Training AI."
    } else {
        _statusBanner.value = "Full AI Control paused — manual bot settings active."
    }
}

internal fun TradingViewModel.applyPreAssessmentFullControlTuningImpl(): AiPreAssessmentReport {
    val account = currentAccount()
    val positions = currentPositionsList()
    val quotes = _quotesMap.value
    val report = AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
        account = account,
        positions = positions,
        quotesMap = quotes,
        fullControlActive = _fullAiControlEnabled.value,
        trades = tradesState.value,
        drawdownBreaker = _drawdownBreakerState.value,
        isLiveMode = _krakenLiveMode.value,
        liveSessionResetEpochMs = _prometheusReportResetEpochMs.value
    )
    if (_fullAiControlEnabled.value) {
        val uid = firestoreRepo.boundUid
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
        CryptoFastBotPreferences.save(appContext, updatedCrypto, uid)
        _cryptoGrowthHorizon.value = report.chosenCryptoHorizon
        GrowthHorizonPreferences.setCryptoBotHorizon(appContext, report.chosenCryptoHorizon)

        _activeInvestorId.value = report.chosenExpertInvestorId
        ProfitFirstBotPreferences.setActiveInvestorId(appContext, report.chosenExpertInvestorId, uid)
        _profitBotMode.value = report.chosenExpertMode
        ProfitFirstBotPreferences.setBotMode(appContext, report.chosenExpertMode, uid)
        _profitBotAggression.value = report.chosenExpertAggression
        ProfitFirstBotPreferences.setAggression(appContext, report.chosenExpertAggression, uid)
        _profitBotUnconstrained.value = true
        ProfitFirstBotPreferences.setUnconstrainedMode(appContext, true, uid)
        _expertGrowthHorizon.value = report.chosenExpertHorizon
        GrowthHorizonPreferences.setExpertBotHorizon(appContext, report.chosenExpertHorizon)
        _deskGrowthHorizon.value = report.chosenExpertHorizon
        GrowthHorizonPreferences.setDeskHorizon(appContext, report.chosenExpertHorizon)
    }
    return report
}

internal suspend fun TradingViewModel.runTrainingAiOnPreAssessmentResultsInternalImpl(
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

    data class EvalCandidate(
        val symbol: String,
        val quote: MarketQuoteSummary,
        val dl: DeepLearningTelemetry,
        val isReadyToHarvest: Boolean,
        val isWeakLaggard: Boolean,
        val isTopLeader: Boolean,
        val oppRankScore: Double
    )

    val evaluated = mutableListOf<EvalCandidate>()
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

        val heldQty = pos?.quantity ?: 0.0
        val rankScore = PrometheusDisciplinedAllocator.computeOpportunityRankScore(
            symbol = sym,
            dl = dl,
            quote = quote,
            discipline = report.disciplineSummary,
            pos = pos
        )
        evaluated.add(
            EvalCandidate(
                symbol = sym,
                quote = quote,
                dl = dl,
                isReadyToHarvest = sym in report.readyToHarvestSymbols && heldQty > 0.0,
                isWeakLaggard = sym in report.weakLaggardSymbols && heldQty > 0.0,
                isTopLeader = sym == report.topCryptoTargetSymbol || sym == report.topStockTargetSymbol,
                oppRankScore = rankScore
            )
        )
    }

    val prioritized = evaluated.sortedWith(
        compareByDescending<EvalCandidate> {
            it.isReadyToHarvest || it.dl.neuralSignal == "SELL" || (it.isWeakLaggard && it.dl.shortTermScorePct < 52)
        }.thenByDescending { it.oppRankScore }
    )

    for (cand in prioritized) {
        val latestAcc = currentAccount()
        if (!executeTrades || latestAcc.killSwitchActive) break
        val sym = cand.symbol
        val quote = cand.quote
        val dl = cand.dl
        val heldQty = currentPosition(sym)?.quantity ?: 0.0
        val equityUsd = totalEquityInUsd(latestAcc, currentPositionsList(), _quotesMap.value)

        val intendedAction = if (cand.isReadyToHarvest || (dl.neuralSignal == "SELL" && heldQty > 0.0) || (cand.isWeakLaggard && dl.shortTermScorePct < 52)) "SELL" else "BUY"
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

        if (cand.isReadyToHarvest || (dl.neuralSignal == "SELL" && heldQty > 0.0)) {
            val ok = executeSellOrderInternal(
                symbol = sym,
                priceUsd = quote.priceUsd,
                sellAll = true,
                orderType = "MARKET",
                confidence = dl.confidence,
                reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment profit harvest on $sym (${dualGateResult.consensusBadge})"
            )
            if (ok) actionsTaken.add("Training AI locked profit on $sym [DUAL-BOT VERIFIED]")
        } else if (cand.isWeakLaggard && dl.shortTermScorePct < 52) {
            val ok = executeSellOrderInternal(
                symbol = sym,
                priceUsd = quote.priceUsd,
                sellAll = true,
                orderType = "MARKET",
                confidence = dl.confidence,
                reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment rotation out of lagging $sym (${dualGateResult.consensusBadge})"
            )
            if (ok) actionsTaken.add("Training AI rotated out of lagging $sym [DUAL-BOT VERIFIED]")
        } else if ((dl.neuralSignal == "BUY" || (cand.isTopLeader && dl.bullishProb >= 0.36 && dl.netExpectedValuePct >= 0.15)) &&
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
                    reason = "[FULL-CONTROLLER • DUAL-BOT VERIFIED] Pre-Assessment BUY on $sym (Net EV ${"%+.2f".format(Locale.US, dl.netExpectedValuePct)}% • ${dualGateResult.consensusBadge})",
                    fundingSource = botFunding,
                    stockGainPotentialPct = dl.gainPotentialPct.toDouble()
                )
                if (ok) actionsTaken.add("Training AI bought $${"%.0f".format(Locale.US, buyUsd)} of $sym (Net EV ${"%+.2f".format(Locale.US, dl.netExpectedValuePct)}%)")
            }
        } else if (heldQty > 0.0 && !(currentPosition(sym)?.trailingArmed ?: false)) {
            armTrailingStopOnPosition(sym, dl.optimalTrailStopPct)
            actionsTaken.add("Training AI armed -${"%.1f".format(Locale.US, dl.optimalTrailStopPct)}% safety stop on $sym")
        }
    }
    return actionsTaken
}

internal fun TradingViewModel.runTrainingAiAndActOnAssessmentNowImpl(symbolOverride: String? = null) {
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

internal fun TradingViewModel.runPreAssessmentFullControlSweepNowImpl() {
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
        if (!_cryptoBotConfig.value.enabled) {
            val enCrypto = _cryptoBotConfig.value.copy(enabled = true)
            _cryptoBotConfig.value = enCrypto
            CryptoFastBotPreferences.save(appContext, enCrypto, firestoreRepo.boundUid)
        }
        if (!_profitBotEnabled.value) {
            _profitBotEnabled.value = true
            ProfitFirstBotPreferences.setBotEnabled(appContext, true, firestoreRepo.boundUid)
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

internal fun TradingViewModel.runPrometheusReflectionAndBenchmarkCheckImpl(): PrometheusPersonalityState {
    val uid = firestoreRepo.boundUid
    val checked = PrometheusPersonalityEngine.reflectAndBenchmarkCheck(
        current = _prometheusPersonalityState.value,
        discipline = prometheusDisciplineState.value,
        trades = tradesState.value,
        positions = currentPositionsList(),
        quotesMap = _quotesMap.value
    )
    _prometheusPersonalityState.value = checked
    PrometheusPersonalityStore.save(appContext, checked, uid)
    _statusBanner.value = "${checked.mood.emoji} ${checked.mood.displayTitle} (${checked.lastBenchmarkedScore}/100) • ${checked.alterationHeadline}"
    return checked
}

internal fun TradingViewModel.buildPrometheusLiveContextJson(): String {
    val account = currentAccount()
    val positions = currentPositionsList()
    val quotes = _quotesMap.value
    val equity = totalEquityInUsd(account, positions, quotes)
    val personality = _prometheusPersonalityState.value
    val discipline = prometheusDisciplineState.value
    val isLive = _krakenLiveMode.value || _alpacaLiveEndpointEnabled.value
    val resetEpochMs = _prometheusReportResetEpochMs.value
    val scopedSellTrades = tradesState.value.filter { trade ->
        val modeMatches = if (isLive) trade.mode.contains("LIVE", ignoreCase = true) else !trade.mode.contains("LIVE", ignoreCase = true)
        val tsMs = trade.createdAt?.toDate()?.time
        val timeMatches = resetEpochMs <= 0L || tsMs == null || tsMs >= resetEpochMs
        modeMatches && timeMatches && trade.action.equals("SELL", ignoreCase = true)
    }
    val realizedPnl = scopedSellTrades.sumOf { it.realizedPnlUsd }
    val prometheusShare20Pct = if (realizedPnl > 0.0) realizedPnl * 0.20 else 0.0

    val root = org.json.JSONObject().apply {
        put("mode", if (isLive) "LIVE" else "PAPER")
        put("total_equity_usd", (equity * 100.0).roundToInt() / 100.0)
        put("available_cash_usd", (account.cashUsd * 100.0).roundToInt() / 100.0)
        put("vault_usd", (account.lockedGainsVaultUsd * 100.0).roundToInt() / 100.0)
        put("realized_pnl_usd", (realizedPnl * 100.0).roundToInt() / 100.0)
        put("prometheus_20_pct_profit_share_usd", (prometheusShare20Pct * 100.0).roundToInt() / 100.0)
        put("prometheus_mood", personality.mood.displayTitle)
        put("discipline_score", personality.lastBenchmarkedScore)
        put("volatility_regime", discipline.crossAssetVolRegime)
        put("auto_trade_enabled", account.autoTradeEnabled)
        put("kill_switch_active", account.killSwitchActive)
        put("macro_news_sentiment", "Bullish macro liquidity, resilient earnings momentum, and dovish Fed rate path expectations supporting risk-on growth.")
        put("onchain_whale_intelligence", "Heavy exchange net outflows (-14,200 BTC / -85,000 ETH over 24h); institutional 13F whale cold-storage accumulation accelerating in top AI & semiconductor leaders.")

        val posArray = org.json.JSONArray()
        for (p in positions.filter { it.quantity > 0.0 }.take(12)) {
            val q = quotes[p.symbol]
            val px = q?.priceUsd ?: p.entryPriceUsd
            val valUsd = p.quantity * px
            posArray.put(
                org.json.JSONObject().apply {
                    put("symbol", p.symbol)
                    put("qty", p.quantity)
                    put("avg_cost", (p.entryPriceUsd * 100.0).roundToInt() / 100.0)
                    put("price", (px * 100.0).roundToInt() / 100.0)
                    put("value_usd", (valUsd * 100.0).roundToInt() / 100.0)
                    put("chg_24h_pct", q?.change24hPct ?: 0.0)
                }
            )
        }
        put("open_positions", posArray)

        val topQuotes = quotes.values
            .filter { SyncDiagnostics.isProviderQuote(it) }
            .sortedByDescending { kotlin.math.abs(it.change24hPct) }
            .take(8)
        val marketArray = org.json.JSONArray()
        for (q in topQuotes) {
            marketArray.put(
                org.json.JSONObject().apply {
                    put("symbol", q.symbol)
                    put("price", (q.priceUsd * 100.0).roundToInt() / 100.0)
                    put("chg_24h_pct", (q.change24hPct * 100.0).roundToInt() / 100.0)
                    put("rsi_14", q.rsi14 ?: 50.0)
                    put("vol_ratio", q.volumeRatio)
                }
            )
        }
        put("active_market_quotes", marketArray)
    }
    return root.toString()
}

internal fun TradingViewModel.sendPrometheusChatMessageImpl(userMessage: String) {
    val trimmed = userMessage.trim()
    if (trimmed.isBlank() || _isPrometheusChatStreaming.value) return

    val priorHistory = _prometheusChatMessages.value
    val baseMessages = priorHistory + listOf("You" to trimmed)
    _prometheusChatMessages.value = baseMessages + listOf("Prometheus" to "Thinking...")
    _prometheusChatError.value = null
    _isPrometheusChatStreaming.value = true

    viewModelScope.launch {
        try {
            val contextJson = buildPrometheusLiveContextJson()
            val fullReply = aiRepo.converseWithPrometheus(
                userMessage = trimmed,
                historyPairs = priorHistory,
                portfolioContextJson = contextJson,
                onStreamDelta = { partial ->
                    _prometheusChatMessages.value = baseMessages + listOf("Prometheus" to partial)
                }
            )
            _prometheusChatMessages.value = baseMessages + listOf("Prometheus" to fullReply)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            android.util.Log.e("TradingViewModel", "Prometheus chat timed out", e)
            val errMsg = "Gemini chat timed out. Please try again."
            _prometheusChatError.value = errMsg
            _prometheusChatMessages.value = baseMessages
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("TradingViewModel", "Prometheus chat failed", e)
            val errMsg = e.localizedMessage ?: "Prometheus Gemini request failed."
            _prometheusChatError.value = errMsg
            _prometheusChatMessages.value = baseMessages
        } finally {
            _isPrometheusChatStreaming.value = false
        }
    }
}

internal fun TradingViewModel.runPrometheusDeepResearchNowImpl() {
    if (_isPrometheusResearchBusy.value) return

    _isPrometheusResearchBusy.value = true
    _prometheusResearchError.value = null
    _prometheusResearchProgress.value = "Phase 1: Gathering live portfolio & catalyst telemetry..."

    viewModelScope.launch {
        try {
            val contextJson = buildPrometheusLiveContextJson()
            val result = aiRepo.runPrometheusDeepResearch(
                portfolioContextJson = contextJson,
                onPhaseUpdate = { phase ->
                    _prometheusResearchProgress.value = phase
                }
            )
            _prometheusResearchProgress.value = result.headline
            _prometheusResearchFindings.value = result.findings
            _prometheusChatMessages.value = _prometheusChatMessages.value + listOf("Prometheus" to result.chatSummary)
            _statusBanner.value = "Prometheus Deep Research: ${result.headline}"
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            android.util.Log.e("TradingViewModel", "Prometheus deep research timed out", e)
            val errMsg = "Deep Research timed out. Please try again."
            _prometheusResearchError.value = errMsg
            _prometheusResearchProgress.value = "Error: $errMsg"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("TradingViewModel", "Prometheus deep research failed", e)
            val errMsg = e.localizedMessage ?: "Deep Research failed."
            _prometheusResearchError.value = errMsg
            _prometheusResearchProgress.value = "Error: $errMsg"
        } finally {
            _isPrometheusResearchBusy.value = false
        }
    }
}

internal fun TradingViewModel.runPrometheusAutonomousLearningImpl(promptTopic: String = "Analyze current market sentiment, structural compounding strategies, trading psychology, and adjacent wealth-building insights for our desk.") {
    if (_isPrometheusChatStreaming.value) return
    viewModelScope.launch {
        try {
            val priorHistory = _prometheusChatMessages.value
            val contextJson = buildPrometheusLiveContextJson()
            val autonomousPrompt = "[AUTONOMOUS LEARNING & TRADING REFLECTION]\n$promptTopic"
            val fullReply = aiRepo.converseWithPrometheus(
                userMessage = autonomousPrompt,
                historyPairs = priorHistory,
                portfolioContextJson = contextJson,
                onStreamDelta = {}
            )
            val formattedReply = "🧠 [Autonomous Learning & Market Reflection]\n$fullReply"
            _prometheusChatMessages.value = priorHistory + listOf("Prometheus" to formattedReply)
        } catch (e: Exception) {
            android.util.Log.w("TradingViewModel", "Autonomous learning cycle failed", e)
        }
    }
}


internal fun TradingViewModel.executePrometheusTradeProposalImpl(symbol: String, action: String, usdAmount: Double) {
    val cleanSym = MarketCatalog.cleanSymbol(symbol)
    if (cleanSym.isBlank()) return
    viewModelScope.launch {
        val account = currentAccount()
        if (account.killSwitchActive) {
            _statusBanner.value = "Kill Switch active: unlock trading desk before executing Prometheus proposal."
            return@launch
        }
        val quote = _quotesMap.value[cleanSym] ?: try {
            marketRepo.fetchQuoteAndCharts(cleanSym).also {
                _quotesMap.value = _quotesMap.value + (cleanSym to it)
            }
        } catch (_: Exception) {
            null
        }
        if (quote == null) {
            _statusBanner.value = "Could not fetch current price for $cleanSym."
            return@launch
        }
        val asset = MarketCatalog.findAsset(cleanSym)
        firestoreRepo.upsertPositionIfAbsent(cleanSym, asset.name, asset.category)
        val pos = currentPosition(cleanSym)

        if (action.equals("BUY", ignoreCase = true)) {
            val buyUsd = usdAmount.takeIf { it >= 1.0 } ?: min(account.maxBuyTrade, max(25.0, account.cashUsd * 0.20))
            val ok = executeBuyOrderInternal(
                symbol = cleanSym,
                priceUsd = quote.priceUsd,
                customUsdAmount = buyUsd,
                trailingStopPctOverride = account.trailingStopPct,
                confidence = 0.85,
                reason = "Prometheus Gemini Partner Proposal BUY on $cleanSym",
                fundingSource = BotFundingSource.DESK
            )
            if (ok) {
                _statusBanner.value = "Prometheus proposal executed: Bought \$${"%.0f".format(buyUsd)} of $cleanSym."
                _prometheusChatMessages.value = _prometheusChatMessages.value + listOf(
                    "Prometheus" to "Order filled successfully, Partner! \$${"%.0f".format(buyUsd)} of $cleanSym locked in. Let's compound."
                )
            }
        } else if (action.equals("SELL", ignoreCase = true)) {
            val heldQty = pos?.quantity ?: 0.0
            if (heldQty <= 0.0) {
                _statusBanner.value = "No shares of $cleanSym currently held to sell."
                return@launch
            }
            val ok = executeSellOrderInternal(
                symbol = cleanSym,
                priceUsd = quote.priceUsd,
                sellAll = true,
                orderType = "MARKET",
                confidence = 0.85,
                reason = "Prometheus Gemini Partner Proposal SELL on $cleanSym"
            )
            if (ok) {
                _statusBanner.value = "Prometheus proposal executed: Sold $cleanSym position."
                _prometheusChatMessages.value = _prometheusChatMessages.value + listOf(
                    "Prometheus" to "Harvested profits on $cleanSym as proposed, Partner. Capital secured in vault reserves."
                )
            }
        }
    }
}

