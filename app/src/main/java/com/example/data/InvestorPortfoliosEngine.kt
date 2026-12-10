package com.example.data

import android.content.Context
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class InvestorHoldingWeight(
    val symbol: String,
    val weightPct: Int,
    val note: String
)

data class InvestorPortfolioProfile(
    val id: String,
    val investorName: String,
    val fundTitle: String,
    val styleTag: String,
    val strategySummary: String,
    val benchmarkAnnualReturnPct: Double,
    val holdings: List<InvestorHoldingWeight>
)

data class ProfitBotTradePlan(
    val symbol: String,
    val action: String, // BUY, SELL, HOLD
    val usdAmount: Double,
    val trailStopPct: Double,
    val profitScore: Double,
    val expectedReturnPct: Double,
    val bullishProbPct: Int,
    val confidence: Double,
    val reason: String,
    val gainPotentialPct: Int = 50,
    val usedCryptoFunds: Boolean = false,
    val isOutsidePortfolioFractional: Boolean = false
)

data class ProfitBotReport(
    val investorId: String,
    val investorName: String,
    val topAlphaSymbol: String,
    val projectedPortfolioReturnPct: Double,
    val headlineSummary: String,
    val plans: List<ProfitBotTradePlan>,
    val timeLabel: String,
    val cryptoProtectedNotes: List<String> = emptyList()
)

object InvestorPortfoliosCatalog {
    val PROFILES: List<InvestorPortfolioProfile> = listOf(
        InvestorPortfolioProfile(
            id = "buffett",
            investorName = "Warren Buffett",
            fundTitle = "Berkshire Hathaway Value",
            styleTag = "VALUE & CASH MOATS",
            strategySummary = "Concentrated high-FCF leaders with durable consumer & financial moats.",
            benchmarkAnnualReturnPct = 19.8,
            holdings = listOf(
                InvestorHoldingWeight("AAPL", 38, "Core consumer hardware & services moat"),
                InvestorHoldingWeight("BRK-B", 22, "Diversified insurance & industrial compounding"),
                InvestorHoldingWeight("AMZN", 15, "AWS & e-commerce scale"),
                InvestorHoldingWeight("JPM", 15, "Fortress US banking yield"),
                InvestorHoldingWeight("XOM", 10, "Cash-rich energy & dividends")
            )
        ),
        InvestorPortfolioProfile(
            id = "wood",
            investorName = "Cathie Wood",
            fundTitle = "ARK Disruptive Innovation",
            styleTag = "HIGH-BETA AI & CRYPTO",
            strategySummary = "Aggressive exponential-tech focus spanning autonomy, AI chips, and L1 crypto.",
            benchmarkAnnualReturnPct = 34.5,
            holdings = listOf(
                InvestorHoldingWeight("TSLA", 32, "Autonomous fleet, robotics & energy AI"),
                InvestorHoldingWeight("NVDA", 24, "Data-center neural compute monopoly"),
                InvestorHoldingWeight("PLTR", 22, "Enterprise AI operating system"),
                InvestorHoldingWeight("BTC", 12, "Sovereign digital scarcity hedge"),
                InvestorHoldingWeight("SOL", 10, "High-throughput decentralized execution")
            )
        ),
        InvestorPortfolioProfile(
            id = "pelosi",
            investorName = "Nancy Pelosi",
            fundTitle = "Capitol Megacap AI Basket",
            styleTag = "MEGACAP AI MOMENTUM",
            strategySummary = "Concentrated secular megacap AI software, cloud, and semiconductor compounders.",
            benchmarkAnnualReturnPct = 41.2,
            holdings = listOf(
                InvestorHoldingWeight("NVDA", 32, "Hyperscaler GPU cycle leader"),
                InvestorHoldingWeight("MSFT", 24, "Enterprise Copilot & Azure monetization"),
                InvestorHoldingWeight("GOOGL", 20, "TPU & cloud AI infrastructure"),
                InvestorHoldingWeight("AMZN", 14, "Cloud acceleration & retail margin expansion"),
                InvestorHoldingWeight("AAPL", 10, "On-device intelligence upgrade cycle")
            )
        ),
        InvestorPortfolioProfile(
            id = "dalio",
            investorName = "Ray Dalio",
            fundTitle = "Bridgewater All-Weather",
            styleTag = "MACRO ALPHA & GOLD",
            strategySummary = "All-regime macro basket pairing index equities with hard-asset inflation protection.",
            benchmarkAnnualReturnPct = 16.4,
            holdings = listOf(
                InvestorHoldingWeight("SPY", 30, "US large-cap core equity exposure"),
                InvestorHoldingWeight("GLD", 25, "Gold monetary & geopolitical hedge"),
                InvestorHoldingWeight("QQQ", 20, "Growth & innovation factor tilt"),
                InvestorHoldingWeight("COST", 15, "Deflation-resilient membership consumer"),
                InvestorHoldingWeight("WMT", 10, "Defensive cash-flow staple")
            )
        ),
        InvestorPortfolioProfile(
            id = "saylor",
            investorName = "Michael Saylor",
            fundTitle = "Bitcoin & Compute Treasury",
            styleTag = "DIGITAL ASSET MAXIMALIST",
            strategySummary = "High-conviction asymmetric digital property & decentralized AI infrastructure.",
            benchmarkAnnualReturnPct = 58.0,
            holdings = listOf(
                InvestorHoldingWeight("BTC", 55, "Primary digital property & treasury reserve"),
                InvestorHoldingWeight("ETH", 20, "Institutional settlement & staking layer"),
                InvestorHoldingWeight("SOL", 10, "High-speed consumer & DeFi chain"),
                InvestorHoldingWeight("NVDA", 10, "AI compute hardware anchor"),
                InvestorHoldingWeight("RENDER", 5, "Decentralized GPU rendering network")
            )
        )
    )

    fun findProfile(id: String): InvestorPortfolioProfile =
        PROFILES.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PROFILES.first()
}

data class ExpertBotPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val investorId: String,
    val aggression: BotAggressionLevel,
    val botMode: ExpertBotMode,
    val allowCrossMarketAlpha: Boolean
)

object ExpertBotPresetCatalog {
    val PRESETS = listOf(
        ExpertBotPreset(
            id = "buffett_value",
            name = "Buffett Value Bot",
            subtitle = "Conservative • Quality moat dip accumulation",
            investorId = "buffett",
            aggression = BotAggressionLevel.CONSERVATIVE,
            botMode = ExpertBotMode.DIP_ACCUMULATOR,
            allowCrossMarketAlpha = false
        ),
        ExpertBotPreset(
            id = "dalio_steady",
            name = "All-Weather Steady",
            subtitle = "Balanced • Disciplined macro basket rotation",
            investorId = "dalio",
            aggression = BotAggressionLevel.BALANCED,
            botMode = ExpertBotMode.BASKET_REBALANCER,
            allowCrossMarketAlpha = true
        ),
        ExpertBotPreset(
            id = "wood_aggro",
            name = "AI Disruptor Alpha",
            subtitle = "Aggressive • Rotates fast into top AI/tech winners",
            investorId = "wood",
            aggression = BotAggressionLevel.AGGRESSIVE,
            botMode = ExpertBotMode.ALPHA_ROTATOR,
            allowCrossMarketAlpha = true
        ),
        ExpertBotPreset(
            id = "saylor_turbo",
            name = "Turbo Conviction Max",
            subtitle = "Turbo Max • Heavy surges in #1 market leaders",
            investorId = "saylor",
            aggression = BotAggressionLevel.TURBO_MAX,
            botMode = ExpertBotMode.MOMENTUM_SURGE,
            allowCrossMarketAlpha = true
        )
    )
}

object ProfitFirstBotPreferences {
    private const val PREFS_NAME = "alphanode_profit_bot_prefs"
    private const val KEY_BOT_ENABLED = "profit_bot_enabled"
    private const val KEY_ACTIVE_INVESTOR_ID = "active_investor_id"
    private const val KEY_ALLOW_UNCONSTRAINED = "allow_unconstrained_alpha"
    private const val KEY_AGGRESSION = "profit_bot_aggression"
    private const val KEY_BOT_MODE = "profit_bot_mode"

    fun isBotEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BOT_ENABLED, true)

    fun setBotEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BOT_ENABLED, enabled)
            .apply()
    }

    fun getActiveInvestorId(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_INVESTOR_ID, "buffett") ?: "buffett"

    fun setActiveInvestorId(context: Context, id: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_INVESTOR_ID, id)
            .apply()
    }

    fun isUnconstrainedMode(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALLOW_UNCONSTRAINED, true)

    fun setUnconstrainedMode(context: Context, unconstrained: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALLOW_UNCONSTRAINED, unconstrained)
            .apply()
    }

    fun getAggression(context: Context): BotAggressionLevel {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_AGGRESSION, BotAggressionLevel.BALANCED.id)
        return BotAggressionLevel.fromId(raw)
    }

    fun setAggression(context: Context, level: BotAggressionLevel) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AGGRESSION, level.id)
            .apply()
    }

    fun getBotMode(context: Context): ExpertBotMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BOT_MODE, ExpertBotMode.ALPHA_ROTATOR.id)
        return ExpertBotMode.fromId(raw)
    }

    fun setBotMode(context: Context, mode: ExpertBotMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BOT_MODE, mode.id)
            .apply()
    }
}

object ProfitFirstDlBotEngine {

    /**
     * Runs an unrestricted profit-maximizing Deep Learning sweep across the selected
     * well-known investor's portfolio + top market alpha opportunities.
     * Number-one objective: maximize net expected USD profit by rotating out of
     * weak/bearish positions and concentrating capital into the highest-profit setups.
     */
    fun generateProfitMaximizationPlan(
        profile: InvestorPortfolioProfile,
        allowCrossMarketAlpha: Boolean,
        quotesMap: Map<String, MarketQuoteSummary>,
        positions: List<PortfolioPosition>,
        account: UserAccount,
        totalEquityUsd: Double,
        availableCashUsd: Double = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd,
        aggression: BotAggressionLevel = BotAggressionLevel.BALANCED,
        botMode: ExpertBotMode = ExpertBotMode.ALPHA_ROTATOR,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.SECULAR_AI_GROWTH
    ): ProfitBotReport {
        val fundingAvail = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT)
        val basketSymbols = profile.holdings.map { it.symbol }
        // Scan high-gain long/short term leaders outside the base portfolio for fractional investments
        val opportunisticSymbols = listOf("NVDA", "PLTR", "TSLA", "AAPL", "MSFT", "AMD", "AMZN", "GOOGL", "META", "COST", "SPY", "QQQ", "BTC", "ETH", "SOL")
        val candidateSymbols = (basketSymbols + opportunisticSymbols).distinct()

        data class ScoredCandidate(
            val symbol: String,
            val quote: MarketQuoteSummary,
            val dl: DeepLearningTelemetry,
            val heldValueUsd: Double,
            val profitScore: Double,
            val inBasePortfolio: Boolean
        )

        val scored = ArrayList<ScoredCandidate>()
        for (sym in candidateSymbols) {
            val quote = quotesMap[sym] ?: continue
            val pos = positions.firstOrNull { it.symbol == sym }
            val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = account,
                totalEquityUsd = totalEquityUsd,
                availableCashUsd = availableCashUsd,
                growthHorizon = growthHorizon
            )
            val heldValue = (pos?.quantity ?: 0.0) * quote.priceUsd
            val edgeUpside = dl.predictedReturnPct + (dl.optimalTakeProfitPct * (dl.bullishProb - dl.bearishProb))
            val rsi = quote.rsi14 ?: 50.0
            val baseWeightBonus = profile.holdings.firstOrNull { it.symbol == sym }?.weightPct?.toDouble()?.div(4.0) ?: 0.0
            val horizonBoost = ((dl.shortTermScorePct * growthHorizon.shortWeight) +
                (dl.longTermScorePct * growthHorizon.longWeight) - 50.0) * 0.45

            val modeScore = when (botMode) {
                ExpertBotMode.ALPHA_ROTATOR -> {
                    (dl.bullishProb * 55.0) +
                        (edgeUpside * 9.0) +
                        (if (quote.volumeRatio > 1.1) (quote.volumeRatio - 1.0) * 12.0 else 0.0) +
                        (if (sym in basketSymbols) 4.0 else 0.0)
                }
                ExpertBotMode.DIP_ACCUMULATOR -> {
                    val dipBonus = if (rsi <= 46.0) (50.0 - rsi) * 1.4 else -(rsi - 54.0) * 0.45
                    (dl.bullishProb * 46.0) + dipBonus + (edgeUpside * 6.0) + (if (sym in basketSymbols) 7.0 else 0.0)
                }
                ExpertBotMode.MOMENTUM_SURGE -> {
                    (quote.change24hPct * 3.8) +
                        ((quote.volumeRatio - 1.0) * 18.0) +
                        (dl.bullishProb * 44.0) +
                        (edgeUpside * 10.0)
                }
                ExpertBotMode.BASKET_REBALANCER -> {
                    (dl.bullishProb * 42.0) + (baseWeightBonus * 2.5) + (edgeUpside * 5.0) +
                        (if (sym in basketSymbols) 14.0 else -8.0)
                }
            } + horizonBoost

            scored.add(
                ScoredCandidate(
                    symbol = sym,
                    quote = quote,
                    dl = dl,
                    heldValueUsd = heldValue,
                    profitScore = modeScore,
                    inBasePortfolio = sym in basketSymbols
                )
            )
        }

        val sortedByProfit = scored.sortedByDescending { it.profitScore }
        val plans = ArrayList<ProfitBotTradePlan>()

        // 1. Sell any held assets turning Bearish or trailing severely behind top profit alpha
        val topLeader = sortedByProfit.firstOrNull()
        val rotationGapRequired = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 30.0
            BotAggressionLevel.BALANCED -> 24.0
            BotAggressionLevel.AGGRESSIVE -> 15.0
            BotAggressionLevel.TURBO_MAX -> 9.0
        }
        val bearishEdgeGate = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 0.08
            BotAggressionLevel.BALANCED -> 0.04
            BotAggressionLevel.AGGRESSIVE -> 0.01
            BotAggressionLevel.TURBO_MAX -> -0.02
        }

        var reclaimedCash = 0.0
        for (cand in sortedByProfit) {
            if (cand.heldValueUsd < 5.0) continue
            val isBearish = cand.dl.bearishProb > cand.dl.bullishProb + bearishEdgeGate || cand.dl.predictedReturnPct < -0.25
            val severelyUnderperformsLeader = topLeader != null &&
                topLeader.symbol != cand.symbol &&
                (topLeader.profitScore - cand.profitScore) >= rotationGapRequired &&
                cand.dl.bullishProb < 0.46

            if (isBearish || severelyUnderperformsLeader) {
                val sellUsd = min(cand.heldValueUsd, account.maxSellTrade)
                reclaimedCash += sellUsd
                plans.add(
                    ProfitBotTradePlan(
                        symbol = cand.symbol,
                        action = "SELL",
                        usdAmount = (sellUsd * 100.0).roundToInt() / 100.0,
                        trailStopPct = (cand.dl.optimalTrailStopPct * aggression.trailWidthMultiplier).coerceIn(1.2, 8.5),
                        profitScore = (cand.profitScore * 10.0).roundToInt() / 10.0,
                        expectedReturnPct = cand.dl.predictedReturnPct,
                        bullishProbPct = (cand.dl.bullishProb * 100.0).roundToInt(),
                        confidence = cand.dl.confidence,
                        gainPotentialPct = cand.dl.gainPotentialPct,
                        reason = if (isBearish) {
                            "[${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}] Bearish DL shift (${(cand.dl.bearishProb * 100).roundToInt()}%) — harvesting capital."
                        } else {
                            "[${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}] Rotating out of laggard into ${topLeader?.symbol ?: "leader"}."
                        }
                    )
                )
            }
        }

        // 2. Deploy capital from unified Main Wallet into top Profit-Alpha leaders
        var budgetLeft = max(0.0, (availableCashUsd + reclaimedCash * 0.85) * aggression.capitalDeployPct)

        val minBullAdvantage = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 0.06
            BotAggressionLevel.BALANCED -> 0.0
            BotAggressionLevel.AGGRESSIVE -> -0.05
            BotAggressionLevel.TURBO_MAX -> -0.10
        }
        val maxBuysCount = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 2
            BotAggressionLevel.BALANCED -> 2
            BotAggressionLevel.AGGRESSIVE -> 3
            BotAggressionLevel.TURBO_MAX -> 3
        }
        // Filter with strict win-to-loss ratio criteria: high mathematical expectation & tight downside
        val topBuys = sortedByProfit
            .filter {
                val rsiVal = it.quote.rsi14 ?: 50.0
                val highWinRatioExpected = it.dl.rewardToRisk >= 1.45 &&
                    (it.dl.bullishProb >= it.dl.bearishProb + max(0.04, minBullAdvantage)) &&
                    it.dl.gainPotentialPct >= 60 &&
                    rsiVal <= 72.0 &&
                    it.dl.predictedReturnPct > 0.0
                highWinRatioExpected
            }
            .take(maxBuysCount + 2)

        val singleBuyCap = min(account.maxBuyTrade, max(10.0, account.maxBuyTrade * (if (aggression == BotAggressionLevel.CONSERVATIVE) 0.6 else 1.0)))
        var addedBuys = 0
        for ((rank, cand) in topBuys.withIndex()) {
            if (addedBuys >= maxBuysCount) break
            if (budgetLeft < 2.0) continue

            val weightShare = when {
                topBuys.size == 1 -> 1.0
                rank == 0 -> if (aggression == BotAggressionLevel.TURBO_MAX) 0.62 else 0.55
                rank == 1 -> 0.30
                else -> 0.18
            }
            val rawBuy = min(singleBuyCap, budgetLeft * weightShare)
            val buyUsd = ((rawBuy * 100.0).roundToInt() / 100.0).coerceAtLeast(0.0)
            if (buyUsd >= 2.0) {
                budgetLeft = max(0.0, budgetLeft - buyUsd)
                addedBuys++
                val isOutside = !cand.inBasePortfolio
                val sourceTag = if (cand.inBasePortfolio) profile.investorName else "Outside Portfolio Fractional Alpha"
                // Tighter trailing stop ensures high win-to-loss ratio by cutting losers fast
                val effTrail = (cand.dl.optimalTrailStopPct * aggression.trailWidthMultiplier).coerceIn(1.2, 3.8)
                plans.add(
                    ProfitBotTradePlan(
                        symbol = cand.symbol,
                        action = "BUY",
                        usdAmount = buyUsd,
                        trailStopPct = effTrail,
                        profitScore = (cand.profitScore * 10.0).roundToInt() / 10.0,
                        expectedReturnPct = cand.dl.predictedReturnPct,
                        bullishProbPct = (cand.dl.bullishProb * 100.0).roundToInt(),
                        confidence = max(cand.dl.confidence, if (aggression == BotAggressionLevel.CONSERVATIVE) 0.68 else 0.58),
                        gainPotentialPct = cand.dl.gainPotentialPct,
                        usedCryptoFunds = false,
                        isOutsidePortfolioFractional = isOutside,
                        reason = if (cand.inBasePortfolio) {
                            "#${rank + 1} [${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}] (${profile.investorName}) • Pot ${cand.dl.gainPotentialPct}% • Trail -${"%.1f".format(effTrail)}%"
                        } else {
                            "#${rank + 1} [PROMETHEUS • OUTSIDE FRACTIONAL] ($sourceTag) • Pot ${cand.dl.gainPotentialPct}% • R:R ${"%.2f".format(cand.dl.rewardToRisk)}x • Trail -${"%.1f".format(effTrail)}%"
                        }
                    )
                )
            }
        }

        val topSym = topBuys.firstOrNull()?.symbol ?: profile.holdings.first().symbol
        val projRet = ((topBuys.map { it.dl.optimalTakeProfitPct }.average().takeIf { !it.isNaN() } ?: 4.2) * aggression.takeProfitMultiplier)
        val stamp = TimeFmt.time()

        val summary = if (plans.isEmpty()) {
            "[PROMETHEUS COMMAND • DL AGENT] Reporting to Master Prometheus: ${aggression.label} (${growthHorizon.shortBadge}) neural posture is optimal under ${profile.investorName} (${botMode.label}). Holding disciplined poise."
        } else {
            val buysCount = plans.count { it.action == "BUY" }
            val sellsCount = plans.count { it.action == "SELL" }
            "[PROMETHEUS COMMAND • DL AGENT] Reporting to Master Prometheus: Targeting $topSym (${botMode.label}) — $buysCount high-conviction entries, $sellsCount disciplined rotations."
        }

        return ProfitBotReport(
            investorId = profile.id,
            investorName = profile.investorName,
            topAlphaSymbol = topSym,
            projectedPortfolioReturnPct = (projRet * 10.0).roundToInt() / 10.0,
            headlineSummary = summary,
            plans = plans,
            timeLabel = stamp,
            cryptoProtectedNotes = emptyList()
        )
    }
}
