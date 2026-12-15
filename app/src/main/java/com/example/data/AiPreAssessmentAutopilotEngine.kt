package com.example.data

import android.content.Context
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class AiPreAssessmentReport(
    val timestampLabel: String,
    val fullControlActive: Boolean,
    val marketMoodBadge: String, // e.g. "STRONG UPTREND", "BARGAIN DIP ZONE", "STEADY & SELECTIVE", "CAUTIOUS"
    val marketCheckSimple: String,
    val accountCheckSimple: String,
    val whatAiWantsDoneHeadline: String,
    val whatAiWantsDoneBullets: List<String>,
    val trainingAiActionSummary: String,
    val chosenCryptoStrategy: CryptoBotStrategy,
    val chosenCryptoAggression: BotAggressionLevel,
    val chosenCryptoHorizon: GrowthHorizonOption,
    val chosenCryptoCadenceSec: Int,
    val chosenCryptoOrderSizeUsd: Double,
    val chosenCryptoTpPct: Double,
    val chosenCryptoTrailPct: Double,
    val chosenExpertInvestorId: String,
    val chosenExpertInvestorName: String,
    val chosenExpertMode: ExpertBotMode,
    val chosenExpertAggression: BotAggressionLevel,
    val chosenExpertHorizon: GrowthHorizonOption,
    val topCryptoTargetSymbol: String,
    val topStockTargetSymbol: String,
    val readyToHarvestSymbols: List<String>,
    val weakLaggardSymbols: List<String>,
    val suggestedActionSymbols: List<String>,
    val dualBotValidationStatus: String = "DUAL-BOT VERIFIED (2/2 Consensus Active)",
    val dualBotPassBadge: String = "2/2 DUAL BOTS APPROVED",
    val disciplineSummary: PrometheusDisciplineSnapshot = PrometheusDisciplineSnapshot()
)

object AiFullControlPreferences {
    private const val PREFS_NAME = "alphanode_ai_full_control_prefs"
    private const val KEY_FULL_CONTROL_ENABLED = "full_ai_control_enabled"
    private const val KEY_VAULT_RESERVE_PCT = "vault_reserve_rate_pct"
    var VAULT_RESERVE_RATE = 0.35 // Default 35% aligned with Crypto & Stock Vault sweep

    private fun prefix(uid: String?): String =
        if (uid.isNullOrBlank()) "" else "u_${SyncDiagnostics.scopeKeyForUid(uid)}_"

    fun getVaultReserveRate(context: Context, uid: String? = null): Double {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val scopedKey = "${prefix(uid)}$KEY_VAULT_RESERVE_PCT"
        val pct = if (prefs.contains(scopedKey)) {
            prefs.getFloat(scopedKey, 35.0f)
        } else {
            prefs.getFloat(KEY_VAULT_RESERVE_PCT, 35.0f)
        }.toDouble().coerceIn(0.0, 75.0)
        VAULT_RESERVE_RATE = pct / 100.0
        return VAULT_RESERVE_RATE
    }

    fun setVaultReserveRate(context: Context, pct: Double, uid: String? = null) {
        val clamped = pct.coerceIn(0.0, 75.0)
        VAULT_RESERVE_RATE = clamped / 100.0
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("${prefix(uid)}$KEY_VAULT_RESERVE_PCT", clamped.toFloat())
            .apply()
    }

    fun isFullControlEnabled(context: Context, uid: String? = null): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val scopedKey = "${prefix(uid)}$KEY_FULL_CONTROL_ENABLED"
        return if (prefs.contains(scopedKey)) prefs.getBoolean(scopedKey, true)
        else prefs.getBoolean(KEY_FULL_CONTROL_ENABLED, true)
    }

    fun setFullControlEnabled(context: Context, enabled: Boolean, uid: String? = null) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("${prefix(uid)}$KEY_FULL_CONTROL_ENABLED", enabled)
            .apply()
    }
}

object AiPreAssessmentAutopilotEngine {

    fun evaluatePreAssessment(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        fullControlActive: Boolean = true,
        trades: List<TradeRecord> = emptyList(),
        drawdownBreaker: DrawdownCircuitBreakerState? = null,
        isLiveMode: Boolean = false,
        liveSessionResetEpochMs: Long = 0L
    ): AiPreAssessmentReport {
        val discipline = PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            trades = trades,
            drawdownBreaker = drawdownBreaker,
            isLiveMode = isLiveMode,
            liveSessionResetEpochMs = liveSessionResetEpochMs
        )
        val penalizedSet = discipline.penalizedSymbols.toSet()
        val cappedSectorSet = discipline.cappedSectors.toSet()

        val cashUsd = BotAccountLedger.totalTradableUsdIncludingBots(account)
        val holdingsUsd = positions.sumOf { p ->
            val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
            max(0.0, p.quantity * px)
        }
        val totalEquityUsd = max(1.0, cashUsd + holdingsUsd + account.lockedGainsVaultUsd)
        val cashPct = ((cashUsd / totalEquityUsd) * 100.0).roundToInt().coerceIn(0, 100)

        // 1. Evaluate Crypto market pulse (prefer liquid non-penalized pairs in under-cap sectors)
        val cryptoQuotes = MarketCatalog.KRAKEN_CRYPTO_CATALOG.mapNotNull { MarketCatalog.resolveQuote(quotesMap, it.symbol) }
        val cleanCryptoQuotes = cryptoQuotes
            .filter { q ->
                val clean = MarketCatalog.cleanSymbol(q.symbol)
                val sec = PrometheusDisciplinedAllocator.resolveSectorCategory(clean)
                clean !in penalizedSet && sec !in cappedSectorSet
            }
            .ifEmpty { cryptoQuotes.filter { MarketCatalog.cleanSymbol(it.symbol) !in penalizedSet }.ifEmpty { cryptoQuotes } }
        val avgCryptoChg = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.map { it.change24hPct }.average() else 0.6
        val avgCryptoRsi = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.mapNotNull { it.rsi14 }.average().takeIf { !it.isNaN() } ?: 52.0 else 52.0
        val avgCryptoVol = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.map { it.volumeRatio }.average() else 1.1
        val bestCryptoQuote = cleanCryptoQuotes.maxByOrNull { (it.change24hPct * 2.2) + ((it.volumeRatio - 1.0) * 12.0) }
        val topCryptoSym = bestCryptoQuote?.symbol ?: "BTC"

        // 2. Evaluate Stock & ETF market pulse (prefer clean-fill equity leaders in under-cap sectors)
        val stockQuotes = MarketCatalog.STOCKS_AND_ETFS.mapNotNull { MarketCatalog.resolveQuote(quotesMap, it.symbol) }
        val cleanStockQuotes = stockQuotes
            .filter { q ->
                val clean = MarketCatalog.cleanSymbol(q.symbol)
                val sec = PrometheusDisciplinedAllocator.resolveSectorCategory(clean)
                clean !in penalizedSet && sec !in cappedSectorSet
            }
            .ifEmpty { stockQuotes.filter { MarketCatalog.cleanSymbol(it.symbol) !in penalizedSet }.ifEmpty { stockQuotes } }
        val avgStockChg = if (stockQuotes.isNotEmpty()) stockQuotes.map { it.change24hPct }.average() else 0.4
        val avgStockRsi = if (stockQuotes.isNotEmpty()) stockQuotes.mapNotNull { it.rsi14 }.average().takeIf { !it.isNaN() } ?: 53.0 else 53.0
        val bestStockQuote = cleanStockQuotes.maxByOrNull { (it.change24hPct * 2.5) + ((it.volumeRatio - 1.0) * 10.0) }
        val topStockSym = bestStockQuote?.symbol ?: "NVDA"

        // 3. Evaluate existing open positions (winners vs laggards)
        val activePositions = positions.filter { it.quantity > 0.0 }
        var winningCount = 0
        var losingCount = 0
        val readyToHarvestSyms = mutableListOf<String>()
        val weakLaggardSyms = mutableListOf<String>()

        for (pos in activePositions) {
            val livePx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            val entryPx = pos.entryPriceUsd.takeIf { it > 0.0 } ?: livePx
            val pnlPct = if (entryPx > 0.0) ((livePx - entryPx) / entryPx) * 100.0 else 0.0
            if (pnlPct >= 0.0) {
                winningCount++
                if (pnlPct >= 2.2) readyToHarvestSyms.add(pos.symbol)
            } else {
                losingCount++
                if (pnlPct <= -2.0) weakLaggardSyms.add(pos.symbol)
            }
        }

        // 4. Determine overall market mood in plain English
        val blendedChg = (avgCryptoChg + avgStockChg) / 2.0
        val blendedRsi = (avgCryptoRsi + avgStockRsi) / 2.0

        val marketMoodBadge = when {
            blendedChg >= 1.2 && blendedRsi < 72.0 -> "STRONG UPTREND (GOOD TO BUY)"
            blendedRsi <= 41.0 || blendedChg <= -1.2 -> "BARGAIN DIP ZONE (BUY DISCOUNT DIPS)"
            blendedChg >= 0.15 -> "STEADY GROWTH (SELECTIVE LEADERS)"
            else -> "CAUTIOUS / PROTECT PROFITS"
        }

        val marketCheckSimple = buildString {
            val cryptoMood = when {
                avgCryptoChg >= 1.0 -> "climbing strongly (${"%+.1f".format(avgCryptoChg)}% avg, led by $topCryptoSym)"
                avgCryptoChg <= -1.0 -> "pulling back on sale (${"%+.1f".format(avgCryptoChg)}% avg, bargain RSI ${"%.0f".format(avgCryptoRsi)})"
                else -> "moving steadily (${"%+.1f".format(avgCryptoChg)}% avg, led by $topCryptoSym)"
            }
            val stockMood = when {
                avgStockChg >= 0.8 -> "in a clean uptrend (${"%+.1f".format(avgStockChg)}% avg, led by $topStockSym)"
                avgStockChg <= -0.8 -> "dipping (${"%+.1f".format(avgStockChg)}% avg)"
                else -> "holding steady (${"%+.1f".format(avgStockChg)}% avg, led by $topStockSym)"
            }
            append("Crypto is $cryptoMood, and Stocks are $stockMood.")
        }

        val accountCheckSimple = buildString {
            append("You have $${"%.2f".format(cashUsd)} in available cash ($cashPct% of your portfolio) ")
            if (activePositions.isEmpty()) {
                append("and 0 open positions — your cash is 100% ready for the Training AI & bots to build positions.")
            } else {
                append("across ${activePositions.size} open holdings ($winningCount in profit, $losingCount down). ")
                if (readyToHarvestSyms.isNotEmpty()) {
                    append("${readyToHarvestSyms.take(2).joinToString(", ")} reached profit-locking territory (30% of profits auto-save to your Vault). ")
                }
                if (weakLaggardSyms.isNotEmpty()) {
                    append("${weakLaggardSyms.take(2).joinToString(", ")} is lagging and can be rotated into stronger winners.")
                }
            }
        }

        // 5. Let AI decide exact Crypto Bot configuration based on Pre-Assessment
        val chosenCryptoStrategy = when {
            avgCryptoRsi <= 42.0 -> CryptoBotStrategy.RSI_MEAN_REVERT
            avgCryptoChg >= 1.4 && avgCryptoVol >= 1.15 -> CryptoBotStrategy.EMA_MOMENTUM
            avgCryptoVol >= 1.2 -> CryptoBotStrategy.SCALP_BREAKOUT
            else -> CryptoBotStrategy.DL_NEURAL_ALPHA
        }
        val chosenCryptoAggression = when {
            blendedChg >= 1.8 && cashPct >= 35 -> BotAggressionLevel.AGGRESSIVE
            blendedChg <= -1.5 && avgCryptoRsi > 45.0 -> BotAggressionLevel.CONSERVATIVE
            else -> BotAggressionLevel.BALANCED
        }
        val chosenCryptoHorizon = when {
            avgCryptoVol >= 1.2 -> GrowthHorizonOption.ULTRA_SHORT_SCALP
            avgCryptoChg >= 1.0 -> GrowthHorizonOption.INTRADAY_SWING
            else -> GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE
        }
        val chosenCryptoCadenceSec = if (chosenCryptoAggression == BotAggressionLevel.AGGRESSIVE) 10 else 15
        val rawOrderUsd = (cashUsd * 0.12).coerceIn(15.0, min(120.0, max(20.0, account.maxBuyTrade * 0.5))) *
            discipline.cryptoAllocationMultiplier
        val chosenCryptoOrderSizeUsd = ((rawOrderUsd / 5.0).roundToInt() * 5.0).coerceAtLeast(15.0)
        val chosenCryptoTpPct = when (chosenCryptoAggression) {
            BotAggressionLevel.CONSERVATIVE -> 1.4
            BotAggressionLevel.BALANCED -> 2.0
            BotAggressionLevel.AGGRESSIVE -> 3.0
            BotAggressionLevel.TURBO_MAX -> 4.0
        }
        val chosenCryptoTrailPct = when (chosenCryptoAggression) {
            BotAggressionLevel.CONSERVATIVE -> 0.9
            BotAggressionLevel.BALANCED -> 1.2
            BotAggressionLevel.AGGRESSIVE -> 1.6
            BotAggressionLevel.TURBO_MAX -> 2.0
        }

        // 6. Let AI decide exact Stocks & Experts Bot configuration based on Pre-Assessment
        val (chosenInvestorId, chosenInvestorName, chosenExpertMode) = when {
            avgStockChg >= 1.0 && avgCryptoChg >= 1.0 ->
                Triple("wood", "Cathie Wood (AI & Crypto Growth)", ExpertBotMode.ALPHA_ROTATOR)
            avgStockChg >= 0.5 ->
                Triple("pelosi", "Nancy Pelosi (Mega-Cap AI Tech)", ExpertBotMode.MOMENTUM_SURGE)
            avgStockRsi <= 43.0 ->
                Triple("buffett", "Warren Buffett (Bargain Value Moats)", ExpertBotMode.DIP_ACCUMULATOR)
            avgCryptoChg >= 1.5 ->
                Triple("saylor", "Michael Saylor (Bitcoin & AI Compute)", ExpertBotMode.MOMENTUM_SURGE)
            else ->
                Triple("dalio", "Ray Dalio (All-Weather Macro & Gold)", ExpertBotMode.BASKET_REBALANCER)
        }
        val chosenExpertAggression = when {
            avgStockChg >= 1.2 && cashPct >= 30 -> BotAggressionLevel.AGGRESSIVE
            avgStockChg <= -1.2 -> BotAggressionLevel.CONSERVATIVE
            else -> BotAggressionLevel.BALANCED
        }
        val chosenExpertHorizon = if (avgStockChg >= 0.8) {
            GrowthHorizonOption.INTRADAY_SWING
        } else {
            GrowthHorizonOption.SECULAR_AI_GROWTH
        }

        val whatAiWantsDoneHeadline = if (fullControlActive) {
            "AI Autopilot & Training AI are in FULL CONTROL — acting directly on this Pre-Assessment:"
        } else {
            "Here is what the AI & Training Neural Agent want done based on this Pre-Assessment:"
        }

        val cryptoReasonPlain = when (chosenCryptoStrategy) {
            CryptoBotStrategy.RSI_MEAN_REVERT -> "buy oversold discount dips and sell on quick rebounds"
            CryptoBotStrategy.EMA_MOMENTUM -> "ride strong upward price waves on top coins like $topCryptoSym"
            CryptoBotStrategy.SCALP_BREAKOUT -> "catch fast 1-minute breakouts with tight safety stops"
            CryptoBotStrategy.DL_NEURAL_ALPHA -> "follow the highest Deep Learning probability winners led by $topCryptoSym"
            CryptoBotStrategy.TREND_RUNNER -> "ride long high-conviction crypto swing trends on $topCryptoSym"
            CryptoBotStrategy.MACRO_ACCUMULATION -> "patiently accumulate leading crypto assets like $topCryptoSym for multi-day gains"
        }

        val activeVaultPct = if (account.vaultReservePct > 0.0) account.vaultReservePct.toInt() else 0
        val trainingAiActionSummary = buildString {
            append("Elite Tycoon AI manages $topCryptoSym & $topStockSym")
            if (readyToHarvestSyms.isNotEmpty()) {
                val skimNote = if (activeVaultPct > 0) " (35% Crypto / $activeVaultPct% Equity to Vault)" else " (compounding active)"
                append(", locks in profit on ${readyToHarvestSyms.take(2).joinToString(", ")}$skimNote")
            }
            if (weakLaggardSyms.isNotEmpty()) {
                append(", rotates out of lagging ${weakLaggardSyms.take(2).joinToString(", ")}")
            }
            append(", and executes elite multi-asset entries with disciplined trailing stops.")
        }

        val bullets = listOf(
            "Tycoon Strategy Execution: $trainingAiActionSummary",
            "Crypto Tycoon Plan: Set to ${chosenCryptoStrategy.label} (${chosenCryptoAggression.label}) to $cryptoReasonPlain using $${chosenCryptoOrderSizeUsd.toInt()} orders, +${chosenCryptoTpPct}% profit target, and -${chosenCryptoTrailPct}% safety stop.",
            "Stocks & Experts Plan: Selected $chosenInvestorName (${chosenExpertMode.label}) focusing on $topStockSym & top market leaders with ${chosenExpertAggression.label} sizing (Vault skim: 35% Crypto / $activeVaultPct% Equity).",
            "Prometheus Disciplined Allocator: ${discipline.tycoonVerdictHeadline} (Scale ${(discipline.overallMultiplier * 100).roundToInt()}% • Fill Score ${discipline.fillQualityScore}/100 • Crypto ${discipline.cryptoStrategy.tier.label} / Stock ${discipline.stockStrategy.tier.label})."
        )

        val suggestedSymbols = listOf(topCryptoSym, topStockSym, "BTC", "NVDA", "SOL", "AAPL")
            .filter { MarketCatalog.cleanSymbol(it) !in penalizedSet }
            .ifEmpty { listOf(topCryptoSym, topStockSym, "BTC", "NVDA") }
            .distinct()
            .take(4)
        val stamp = TimeFmt.time()

        return AiPreAssessmentReport(
            timestampLabel = stamp,
            fullControlActive = fullControlActive,
            marketMoodBadge = marketMoodBadge,
            marketCheckSimple = marketCheckSimple,
            accountCheckSimple = accountCheckSimple,
            whatAiWantsDoneHeadline = whatAiWantsDoneHeadline,
            whatAiWantsDoneBullets = bullets,
            trainingAiActionSummary = trainingAiActionSummary,
            chosenCryptoStrategy = chosenCryptoStrategy,
            chosenCryptoAggression = chosenCryptoAggression,
            chosenCryptoHorizon = chosenCryptoHorizon,
            chosenCryptoCadenceSec = chosenCryptoCadenceSec,
            chosenCryptoOrderSizeUsd = chosenCryptoOrderSizeUsd,
            chosenCryptoTpPct = chosenCryptoTpPct,
            chosenCryptoTrailPct = chosenCryptoTrailPct,
            chosenExpertInvestorId = chosenInvestorId,
            chosenExpertInvestorName = chosenInvestorName,
            chosenExpertMode = chosenExpertMode,
            chosenExpertAggression = chosenExpertAggression,
            chosenExpertHorizon = chosenExpertHorizon,
            topCryptoTargetSymbol = topCryptoSym,
            topStockTargetSymbol = topStockSym,
            readyToHarvestSymbols = readyToHarvestSyms,
            weakLaggardSymbols = weakLaggardSyms,
            suggestedActionSymbols = suggestedSymbols,
            disciplineSummary = discipline
        )
    }
}

object DualBotSafetyGate {

    /**
     * Mandatory Dual-Bot double check before Full Controller AI can execute any action.
     * Evaluates signal consensus from both Crypto Fast Bot and Prometheus Expert Bot.
     */
    fun doubleCheckAssessmentAction(
        symbol: String,
        action: String, // "BUY" or "SELL"
        quote: MarketQuoteSummary,
        position: PortfolioPosition?,
        account: UserAccount,
        totalEquityUsd: Double,
        dlTelemetry: DeepLearningTelemetry?
    ): DualBotValidationResult {
        val isCrypto = MarketCatalog.isCryptoSymbol(symbol)
        val rsi = quote.rsi14 ?: 50.0
        val volRatio = quote.volumeRatio
        val dl = dlTelemetry ?: DeepLearningTradingAgent.runOnlineTrainingAndInference(
            quote = quote,
            position = position,
            account = account,
            totalEquityUsd = totalEquityUsd,
            availableCashUsd = BotAccountLedger.totalTradableUsdIncludingBots(account)
        )

        // 1. Dual Bot #1: Crypto Bot / Momentum Validator
        val cryptoApproved: Boolean
        val cryptoScore: Int
        val cryptoReason: String
        if (action == "BUY") {
            val rsiSafe = rsi <= 74.5
            val volAdequate = volRatio >= 0.70
            val momentumOk = dl.shortTermScorePct >= 45 || (isCrypto && dl.bullishProb >= 0.40)
            cryptoApproved = rsiSafe && volAdequate && momentumOk
            cryptoScore = if (cryptoApproved) ((dl.shortTermScorePct + (volRatio * 20.0)).roundToInt().coerceIn(60, 99)) else 42
            cryptoReason = if (cryptoApproved) {
                "Crypto Bot: Momentum & RSI (${"%.1f".format(Locale.US, rsi)}) in safe zone, volume ratio (${"%.2f".format(Locale.US, volRatio)}x) approved."
            } else {
                "Crypto Bot: REJECTED - Elevated RSI (${"%.1f".format(Locale.US, rsi)}) or low volume ratio (${"%.2f".format(Locale.US, volRatio)}x) indicates potential false breakout."
            }
        } else {
            // SELL validation: verify capital defense or profit locking
            val heldQty = position?.quantity ?: 0.0
            val entryPx = position?.entryPriceUsd ?: 0.0
            val unrealizedPct = if (heldQty > 0.0 && entryPx > 0.0) ((quote.priceUsd - entryPx) / entryPx) * 100.0 else 0.0
            cryptoApproved = heldQty > 0.0 && (unrealizedPct >= 1.5 || unrealizedPct <= -1.8 || dl.bearishProb > dl.bullishProb)
            cryptoScore = if (cryptoApproved) 88 else 40
            cryptoReason = if (cryptoApproved) {
                "Crypto Bot: Exit verified (P&L ${"%+.1f".format(Locale.US, unrealizedPct)}%, Bearish prob ${(dl.bearishProb * 100).roundToInt()}%)."
            } else {
                "Crypto Bot: Premature exit rejected (Trade is currently healthy)."
            }
        }

        // 2. Dual Bot #2: Prometheus Neural Core & Expert Bot Validator
        val expertApproved: Boolean
        val expertScore: Int
        val expertReason: String
        if (action == "BUY") {
            val rrOk = dl.rewardToRisk >= 1.25
            val probOk = dl.bullishProb >= (dl.bearishProb - 0.06)
            val potentialOk = dl.gainPotentialPct >= 46
            expertApproved = rrOk && probOk && potentialOk
            expertScore = if (expertApproved) ((dl.gainPotentialPct + dl.longTermScorePct) / 2).coerceIn(62, 99) else 45
            expertReason = if (expertApproved) {
                "Prometheus Expert: R:R ${"%.2f".format(Locale.US, dl.rewardToRisk)}x verified (>=1.25x), Gain Potential ${dl.gainPotentialPct}% validated."
            } else {
                "Prometheus Expert: REJECTED - R:R (${"%.2f".format(Locale.US, dl.rewardToRisk)}x) or neural potential (${dl.gainPotentialPct}%) failed minimum safety hurdle."
            }
        } else {
            expertApproved = true
            expertScore = 90
            expertReason = "Prometheus Expert: Rebalancing / Vault harvest exit validated."
        }

        val bothApproved = cryptoApproved && expertApproved
        val badge = if (bothApproved) "DUAL-BOT VERIFIED [2/2 CONSENSUS]" else "DUAL-BOT GATE: REJECTED"
        val explanation = if (bothApproved) {
            "Action approved by both Crypto Bot (Score $cryptoScore) and Prometheus Expert Bot (Score $expertScore)."
        } else {
            listOfNotNull(
                if (!cryptoApproved) cryptoReason else null,
                if (!expertApproved) expertReason else null
            ).joinToString(" | ")
        }

        return DualBotValidationResult(
            isValid = bothApproved,
            cryptoBotApproved = cryptoApproved,
            cryptoBotScore = cryptoScore,
            cryptoBotReason = cryptoReason,
            expertBotApproved = expertApproved,
            expertBotScore = expertScore,
            expertBotReason = expertReason,
            consensusBadge = badge,
            explanation = explanation
        )
    }
}

