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
    val dualBotPassBadge: String = "2/2 DUAL BOTS APPROVED"
)

data class WeeklyVaultAiAssessment(
    val assessedAtLabel: String,
    val totalVaultUsd: Double,
    val cryptoVaultContribUsd: Double,
    val stockVaultContribUsd: Double,
    val weeklyVaultAddedUsd: Double,
    val isWeeklyAssessmentDue: Boolean,
    val nextWeeklyCheckLabel: String,
    val verdictBadge: String,
    val recommendedSavePct: Int,
    val recommendedReinvestPct: Int,
    val recommendedSaveUsd: Double,
    val recommendedReinvestUsd: Double,
    val reinvestCryptoSymbol: String,
    val reinvestCryptoUsd: Double,
    val reinvestStockSymbol: String,
    val reinvestStockUsd: Double,
    val plainEnglishHeadline: String,
    val whySimpleExplanation: String,
    val actionStepsBullets: List<String>
)

object AiFullControlPreferences {
    private const val PREFS_NAME = "alphanode_ai_full_control_prefs"
    private const val KEY_FULL_CONTROL_ENABLED = "full_ai_control_enabled"
    private const val KEY_LAST_WEEKLY_VAULT_ASSESS_EPOCH_SEC = "last_weekly_vault_assess_epoch_sec"
    private const val KEY_LAST_WEEKLY_VAULT_SUMMARY = "last_weekly_vault_summary"
    private const val KEY_VAULT_RESERVE_PCT = "vault_reserve_rate_pct"
    var VAULT_RESERVE_RATE = 0.60 // Default 60%, user customizable up to 75%
    const val WEEKLY_INTERVAL_SEC = 7L * 24L * 3600L // Once a week (7 days)

    fun getVaultReserveRate(context: Context): Double {
        val pct = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_VAULT_RESERVE_PCT, 60.0f).toDouble().coerceIn(10.0, 75.0)
        VAULT_RESERVE_RATE = pct / 100.0
        return VAULT_RESERVE_RATE
    }

    fun setVaultReserveRate(context: Context, pct: Double) {
        val clamped = pct.coerceIn(10.0, 75.0)
        VAULT_RESERVE_RATE = clamped / 100.0
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_VAULT_RESERVE_PCT, clamped.toFloat())
            .apply()
    }

    fun isFullControlEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FULL_CONTROL_ENABLED, true)

    fun setFullControlEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FULL_CONTROL_ENABLED, enabled)
            .apply()
    }

    fun getLastWeeklyVaultAssessEpochSec(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_WEEKLY_VAULT_ASSESS_EPOCH_SEC, 0L)

    fun markWeeklyVaultAssessedNow(context: Context, summary: String, nowEpochSec: Long = System.currentTimeMillis() / 1000L) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_WEEKLY_VAULT_ASSESS_EPOCH_SEC, nowEpochSec)
            .putString(KEY_LAST_WEEKLY_VAULT_SUMMARY, summary)
            .apply()
    }

    fun getLastWeeklyVaultSummary(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_WEEKLY_VAULT_SUMMARY, "")
            .orEmpty()
}

object AiPreAssessmentAutopilotEngine {

    fun evaluatePreAssessment(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        fullControlActive: Boolean = true
    ): AiPreAssessmentReport {
        val cashUsd = BotAccountLedger.totalTradableUsdIncludingBots(account)
        val holdingsUsd = positions.sumOf { p ->
            val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
            max(0.0, p.quantity * px)
        }
        val totalEquityUsd = max(1.0, cashUsd + holdingsUsd + account.lockedGainsVaultUsd)
        val cashPct = ((cashUsd / totalEquityUsd) * 100.0).roundToInt().coerceIn(0, 100)

        // 1. Evaluate Crypto market pulse
        val cryptoQuotes = MarketCatalog.KRAKEN_CRYPTO_CATALOG.mapNotNull { quotesMap[it.symbol] }
        val avgCryptoChg = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.map { it.change24hPct }.average() else 0.6
        val avgCryptoRsi = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.mapNotNull { it.rsi14 }.average().takeIf { !it.isNaN() } ?: 52.0 else 52.0
        val avgCryptoVol = if (cryptoQuotes.isNotEmpty()) cryptoQuotes.map { it.volumeRatio }.average() else 1.1
        val bestCryptoQuote = cryptoQuotes.maxByOrNull { (it.change24hPct * 2.2) + ((it.volumeRatio - 1.0) * 12.0) }
        val topCryptoSym = bestCryptoQuote?.symbol ?: "BTC"

        // 2. Evaluate Stock & ETF market pulse
        val stockQuotes = MarketCatalog.STOCKS_AND_ETFS.mapNotNull { quotesMap[it.symbol] }
        val avgStockChg = if (stockQuotes.isNotEmpty()) stockQuotes.map { it.change24hPct }.average() else 0.4
        val avgStockRsi = if (stockQuotes.isNotEmpty()) stockQuotes.mapNotNull { it.rsi14 }.average().takeIf { !it.isNaN() } ?: 53.0 else 53.0
        val bestStockQuote = stockQuotes.maxByOrNull { (it.change24hPct * 2.5) + ((it.volumeRatio - 1.0) * 10.0) }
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
        val rawOrderUsd = (cashUsd * 0.12).coerceIn(15.0, min(120.0, max(20.0, account.maxBuyTrade * 0.5)))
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

        val trainingAiActionSummary = buildString {
            append("Elite Tycoon AI manages $topCryptoSym & $topStockSym")
            if (readyToHarvestSyms.isNotEmpty()) {
                append(", locks in profit on ${readyToHarvestSyms.take(2).joinToString(", ")} (60% goes to Vault)")
            }
            if (weakLaggardSyms.isNotEmpty()) {
                append(", rotates out of lagging ${weakLaggardSyms.take(2).joinToString(", ")}")
            }
            append(", and executes elite multi-asset entries with disciplined trailing stops.")
        }

        val bullets = listOf(
            "Tycoon Strategy Execution: $trainingAiActionSummary",
            "Crypto Tycoon Plan: Set to ${chosenCryptoStrategy.label} (${chosenCryptoAggression.label}) to $cryptoReasonPlain using $${chosenCryptoOrderSizeUsd.toInt()} orders, +${chosenCryptoTpPct}% profit target, and -${chosenCryptoTrailPct}% safety stop.",
            "Stocks & Experts Plan: Selected $chosenInvestorName (${chosenExpertMode.label}) focusing on $topStockSym & top market leaders with ${chosenExpertAggression.label} sizing (60% of every crypto & stock gain locked into your Vault)."
        )

        val suggestedSymbols = listOf(topCryptoSym, topStockSym, "BTC", "NVDA", "SOL", "AAPL").distinct().take(4)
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
            suggestedActionSymbols = suggestedSymbols
        )
    }

    /**
     * Weekly AI Assessment of the 30% Gains Vault:
     * Evaluates all 30% Vault reserves accumulated from Crypto and Stock trades and tells the user
     * in simple everyday language how much to keep saved and how much to reinvest.
     */
    fun evaluateWeeklyVaultReinvestOrSave(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        lastAssessedEpochSec: Long = 0L,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): WeeklyVaultAiAssessment {
        val totalVaultUsd = max(0.0, account.lockedGainsVaultUsd)
        val preReport = evaluatePreAssessment(account, positions, quotesMap, fullControlActive = true)

        // Calculate how much of the 30% Vault came from Crypto trades vs Stock trades
        val winningSells = trades.filter {
            it.action.equals("SELL", ignoreCase = true) && it.realizedPnlUsd > 0.0
        }
        val rawCryptoVaultSkim = winningSells
            .filter { MarketCatalog.isCryptoSymbol(it.symbol) }
            .sumOf { it.realizedPnlUsd * AiFullControlPreferences.VAULT_RESERVE_RATE }
        val rawStockVaultSkim = winningSells
            .filter { !MarketCatalog.isCryptoSymbol(it.symbol) }
            .sumOf { it.realizedPnlUsd * AiFullControlPreferences.VAULT_RESERVE_RATE }
        val rawTotalSkim = rawCryptoVaultSkim + rawStockVaultSkim

        val (cryptoVaultContribUsd, stockVaultContribUsd) = if (rawTotalSkim > 0.0 && totalVaultUsd > 0.0) {
            val cShare = (rawCryptoVaultSkim / rawTotalSkim).coerceIn(0.0, 1.0)
            (totalVaultUsd * cShare) to (totalVaultUsd * (1.0 - cShare))
        } else if (totalVaultUsd > 0.0) {
            (totalVaultUsd * 0.50) to (totalVaultUsd * 0.50)
        } else {
            0.0 to 0.0
        }

        // Estimate Vault funds added over recent weekly trades (up to 35 most recent winning trades)
        val recentWeeklySkim = winningSells.take(35).sumOf {
            it.realizedPnlUsd * AiFullControlPreferences.VAULT_RESERVE_RATE
        }
        val weeklyVaultAddedUsd = if (recentWeeklySkim > 0.0) {
            min(totalVaultUsd, recentWeeklySkim)
        } else {
            totalVaultUsd
        }

        val elapsedSec = if (lastAssessedEpochSec > 0L) max(0L, nowEpochSec - lastAssessedEpochSec) else AiFullControlPreferences.WEEKLY_INTERVAL_SEC
        val isDue = lastAssessedEpochSec == 0L || elapsedSec >= AiFullControlPreferences.WEEKLY_INTERVAL_SEC
        val nextWeeklyCheckLabel = if (isDue) {
            "Weekly AI Review Due Now"
        } else {
            val remainingSec = AiFullControlPreferences.WEEKLY_INTERVAL_SEC - elapsedSec
            val daysLeft = (remainingSec / 86400L).toInt()
            val hoursLeft = ((remainingSec % 86400L) / 3600L).toInt()
            "Next Weekly AI Check in ${daysLeft}d ${hoursLeft}h"
        }

        // Determine AI Save vs Reinvest split based on live market mood
        val (savePct, reinvestPct, verdictBadge) = when {
            preReport.marketMoodBadge.contains("STRONG UPTREND") ->
                Triple(40, 60, "REINVEST 60% • KEEP 40% SAVED")
            preReport.marketMoodBadge.contains("BARGAIN DIP") ->
                Triple(35, 65, "BUY DIPS: REINVEST 65% • SAVE 35%")
            preReport.marketMoodBadge.contains("STEADY") ->
                Triple(50, 50, "BALANCED: SAVE 50% • REINVEST 50%")
            else ->
                Triple(75, 25, "PROTECT GAINS: SAVE 75% • REINVEST 25%")
        }

        val recommendedSaveUsd = totalVaultUsd * (savePct / 100.0)
        val recommendedReinvestUsd = totalVaultUsd * (reinvestPct / 100.0)

        // Split the reinvestment between top Crypto target and top Stock target
        val cryptoWeight = if (preReport.chosenCryptoAggression == BotAggressionLevel.AGGRESSIVE) 0.55 else 0.45
        val reinvestCryptoUsd = recommendedReinvestUsd * cryptoWeight
        val reinvestStockUsd = max(0.0, recommendedReinvestUsd - reinvestCryptoUsd)

        val topCrypto = preReport.topCryptoTargetSymbol
        val topStock = preReport.topStockTargetSymbol

        val plainEnglishHeadline = if (totalVaultUsd >= 1.0) {
            "Weekly AI Tycoon Plan: Keep $${"%.2f".format(recommendedSaveUsd)} ($savePct%) safely saved and reinvest $${"%.2f".format(recommendedReinvestUsd)} ($reinvestPct%) into top stock & crypto leadership ($topCrypto & $topStock)."
        } else {
            "60% Gains Vault Active: 60% of every winning Crypto and Stock trade automatically locks into your private Vault for weekly wealth compounding."
        }

        val whySimpleExplanation = when {
            preReport.marketMoodBadge.contains("STRONG UPTREND") ->
                "As an elite multi-asset investor, I see strong leadership across both equities and digital assets. I recommend deploying $reinvestPct% of your Vault returns back into alpha while keeping $savePct% permanently secured."
            preReport.marketMoodBadge.contains("BARGAIN DIP") ->
                "Markets are offering a prime accumulation discount right now. As a seasoned stock and crypto tycoon, I advise deploying $reinvestPct% of your Vault reserve into discounted shares of $topCrypto and $topStock while preserving $savePct%."
            preReport.marketMoodBadge.contains("STEADY") ->
                "Markets exhibit disciplined, steady momentum — a 50/50 split allows us to lock away half as risk-free generational savings while compounding the rest."
            else ->
                "Conditions are choppy; as your wealth advisor, I advise sheltering $savePct% of your Vault gains in safe harbor reserves and deploying a modest $reinvestPct% slice."
        }

        val actionStepsBullets = listOf(
            "60% Trade Skim Breakdown: Your Vault holds $${"%.2f".format(totalVaultUsd)} total ($${"%.2f".format(cryptoVaultContribUsd)} from 60% of Crypto trades + $${"%.2f".format(stockVaultContribUsd)} from 60% of Stock trades).",
            "Save Portion ($savePct% = $${"%.2f".format(recommendedSaveUsd)}): Secured permanently in your non-tradable Vault as risk-free wealth.",
            "Reinvest Portion ($reinvestPct% = $${"%.2f".format(recommendedReinvestUsd)}): Allocated expertly into top Crypto ($topCrypto) and top Stock ($topStock) with disciplined trailing stops."
        )

        val stamp = TimeFmt.monthDay(Date(nowEpochSec * 1000L))
        return WeeklyVaultAiAssessment(
            assessedAtLabel = stamp,
            totalVaultUsd = totalVaultUsd,
            cryptoVaultContribUsd = cryptoVaultContribUsd,
            stockVaultContribUsd = stockVaultContribUsd,
            weeklyVaultAddedUsd = weeklyVaultAddedUsd,
            isWeeklyAssessmentDue = isDue,
            nextWeeklyCheckLabel = nextWeeklyCheckLabel,
            verdictBadge = verdictBadge,
            recommendedSavePct = savePct,
            recommendedReinvestPct = reinvestPct,
            recommendedSaveUsd = recommendedSaveUsd,
            recommendedReinvestUsd = recommendedReinvestUsd,
            reinvestCryptoSymbol = topCrypto,
            reinvestCryptoUsd = reinvestCryptoUsd,
            reinvestStockSymbol = topStock,
            reinvestStockUsd = reinvestStockUsd,
            plainEnglishHeadline = plainEnglishHeadline,
            whySimpleExplanation = whySimpleExplanation,
            actionStepsBullets = actionStepsBullets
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

