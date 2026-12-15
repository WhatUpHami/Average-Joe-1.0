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

    private fun scopedKey(base: String, uid: String?): String =
        if (uid.isNullOrBlank()) base else "${base}_${uid}"

    fun isBotEnabled(context: Context, uid: String? = null): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_BOT_ENABLED, uid).takeIf { prefs.contains(it) } ?: KEY_BOT_ENABLED
        return prefs.getBoolean(key, true)
    }

    fun setBotEnabled(context: Context, enabled: Boolean, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(scopedKey(KEY_BOT_ENABLED, uid), enabled)
            .apply()
    }

    fun getActiveInvestorId(context: Context, uid: String? = null): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_ACTIVE_INVESTOR_ID, uid).takeIf { prefs.contains(it) } ?: KEY_ACTIVE_INVESTOR_ID
        return prefs.getString(key, "buffett") ?: "buffett"
    }

    fun setActiveInvestorId(context: Context, id: String, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(scopedKey(KEY_ACTIVE_INVESTOR_ID, uid), id)
            .apply()
    }

    fun isUnconstrainedMode(context: Context, uid: String? = null): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_ALLOW_UNCONSTRAINED, uid).takeIf { prefs.contains(it) } ?: KEY_ALLOW_UNCONSTRAINED
        return prefs.getBoolean(key, true)
    }

    fun setUnconstrainedMode(context: Context, unconstrained: Boolean, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(scopedKey(KEY_ALLOW_UNCONSTRAINED, uid), unconstrained)
            .apply()
    }

    fun getAggression(context: Context, uid: String? = null): BotAggressionLevel {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_AGGRESSION, uid).takeIf { prefs.contains(it) } ?: KEY_AGGRESSION
        val raw = prefs.getString(key, BotAggressionLevel.BALANCED.id)
        return BotAggressionLevel.fromId(raw)
    }

    fun setAggression(context: Context, level: BotAggressionLevel, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(scopedKey(KEY_AGGRESSION, uid), level.id)
            .apply()
    }

    fun getBotMode(context: Context, uid: String? = null): ExpertBotMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_BOT_MODE, uid).takeIf { prefs.contains(it) } ?: KEY_BOT_MODE
        val raw = prefs.getString(key, ExpertBotMode.ALPHA_ROTATOR.id)
        return ExpertBotMode.fromId(raw)
    }

    fun setBotMode(context: Context, mode: ExpertBotMode, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(scopedKey(KEY_BOT_MODE, uid), mode.id)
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
        availableCashUsd: Double = -1.0,
        aggression: BotAggressionLevel = BotAggressionLevel.BALANCED,
        botMode: ExpertBotMode = ExpertBotMode.ALPHA_ROTATOR,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.SECULAR_AI_GROWTH,
        trades: List<TradeRecord> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): ProfitBotReport {
        val resolvedAvailCash = if (availableCashUsd >= 0.0) {
            availableCashUsd
        } else {
            BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT, positions, quotesMap).activePoolUsd
        }
        val basketSymbols = profile.holdings.map { it.symbol }
        val basketSet = HashSet<String>(basketSymbols)
        // Scan high-gain long/short term leaders outside the base portfolio for fractional investments
        val opportunisticSymbols = listOf("NVDA", "PLTR", "TSLA", "AAPL", "MSFT", "AMD", "AMZN", "GOOGL", "META", "COST", "SPY", "QQQ", "BTC", "ETH", "SOL")
        val candidateSymbols = LinkedHashSet<String>(basketSymbols.size + opportunisticSymbols.size).apply {
            addAll(basketSymbols)
            addAll(opportunisticSymbols)
        }
        val crossPosture = PrometheusDisciplinedAllocator.evaluateCrossMarketSynergy(nowEpochMs = nowEpochMs)
        val fomcStatus = PrometheusDisciplinedAllocator.evaluateFomcWindow(nowEpochMs = nowEpochMs)
        val hasCryptoQuoteInUniverse = candidateSymbols.any { sym ->
            MarketCatalog.isCryptoSymbol(sym) && !MarketCatalog.isStablecoinSymbol(sym) && MarketCatalog.resolveQuote(quotesMap, sym) != null
        }

        val tradesBySym = if (trades.isEmpty()) emptyMap() else {
            HashMap<String, ArrayList<TradeRecord>>(16).also { map ->
                for (tr in trades) {
                    val c = MarketCatalog.cleanSymbol(tr.symbol)
                    if (c.isNotBlank()) map.getOrPut(c) { ArrayList(6) }.add(tr)
                }
            }
        }

        data class ScoredCandidate(
            val symbol: String,
            val quote: MarketQuoteSummary,
            val dl: DeepLearningTelemetry,
            val heldValueUsd: Double,
            val profitScore: Double,
            val inBasePortfolio: Boolean,
            val eventEval: EventRiskEvaluation,
            val mtfEval: MtfVwapGateEvaluation,
            val blockedByOvernightStockClose: Boolean
        )

        val posBySym = positions.associateBy { it.symbol }
        val sectorUsdMap = PrometheusDisciplinedAllocator.computeSectorUsdMap(positions, quotesMap)
        val effEquity = max(totalEquityUsd, max(0.0, account.cashUsd) + positions.sumOf { p ->
            max(0.0, p.quantity * MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd))
        })
        val crossVolEval = PrometheusDisciplinedAllocator.evaluateCrossAssetVolatility(quotesMap, positions)
        val selfChallenge = PrometheusDisciplinedAllocator.evaluateSelfChallenge(trades, effEquity, account)
        val kellyEval = PrometheusDisciplinedAllocator.evaluateStrategyKellySizing(trades, selfChallenge, crossVolEval)
        val brokerAudit = SlippageAndAuditTracker.computeBrokerExecutionAudit(trades)
        val pairAuditMap = brokerAudit.worstPairs.associateBy { it.symbol }
        val volCapEqUsd = if (effEquity >= 50.0) effEquity * (kellyEval.maxPositionCapPctOfEquity / 100.0) else Double.MAX_VALUE
        val scored = ArrayList<ScoredCandidate>(candidateSymbols.size)
        for (sym in candidateSymbols) {
            if (MarketCatalog.isStablecoinSymbol(sym)) continue
            val quote = MarketCatalog.resolveQuote(quotesMap, sym) ?: continue
            val pos = posBySym[sym] ?: posBySym[quote.symbol]
            val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = account,
                totalEquityUsd = totalEquityUsd,
                availableCashUsd = resolvedAvailCash,
                growthHorizon = growthHorizon
            )
            val heldValue = (pos?.quantity ?: 0.0) * quote.priceUsd
            val edgeUpside = dl.predictedReturnPct + (dl.optimalTakeProfitPct * (dl.bullishProb - dl.bearishProb))
            val rsi = quote.rsi14 ?: 50.0
            val inBasket = sym in basketSet
            val baseWeightBonus = if (inBasket) profile.holdings.firstOrNull { it.symbol == sym }?.weightPct?.toDouble()?.div(4.0) ?: 0.0 else 0.0
            val horizonBoost = ((dl.shortTermScorePct * growthHorizon.shortWeight) +
                (dl.longTermScorePct * growthHorizon.longWeight) - 50.0) * 0.45
            val netEvBonus = (dl.netExpectedValuePct * 12.0).coerceIn(-12.0, 28.0)
            val spreadPenalty = (quote.spreadPct.coerceAtLeast(0.0) * 14.0)

            val mtfEval = PrometheusDisciplinedAllocator.evaluateMtfVwapGate(sym, quote)
            val mtfScoreAdj = when (mtfEval.regime) {
                MtfVwapRegime.CONFIRMED -> 6.0
                MtfVwapRegime.CONFLICT_THROTTLED -> -8.0
                MtfVwapRegime.COUNTER_TREND_BLOCKED -> -28.0
                MtfVwapRegime.NEUTRAL -> 0.0
            }

            val isCrypto = MarketCatalog.isCryptoSymbol(sym)
            val cleanSymKey = MarketCatalog.cleanSymbol(sym)
            val eventEval = PrometheusDisciplinedAllocator.evaluateEventRisk(cleanSymKey, quote, nowEpochMs, fomcOverride = fomcStatus)
            val blockedByOvernightStockClose = !isCrypto &&
                crossPosture.isOvernightCryptoPivot &&
                (hasCryptoQuoteInUniverse || !quote.marketOpen)

            val crossMarketAdj = when {
                eventEval.shouldBlockAutonomousBuy -> -7_800.0
                blockedByOvernightStockClose -> -7_500.0
                isCrypto && crossPosture.isOvernightCryptoPivot -> 8.0
                eventEval.regime != EventRiskRegime.NONE -> -5.0
                else -> 0.0
            }

            val pairDragPenalty = pairAuditMap[cleanSymKey]?.let { max(0.0, it.totalDragBps - 28.0) * 0.14 } ?: 0.0
            val modeScore = when (botMode) {
                ExpertBotMode.ALPHA_ROTATOR -> {
                    (dl.bullishProb * 55.0) +
                        (edgeUpside * 9.0) +
                        (if (quote.volumeRatio > 1.1) (quote.volumeRatio - 1.0) * 12.0 else 0.0) +
                        (if (inBasket) 4.0 else 0.0)
                }
                ExpertBotMode.DIP_ACCUMULATOR -> {
                    val dipBonus = if (rsi <= 46.0) (50.0 - rsi) * 1.4 else -(rsi - 54.0) * 0.45
                    (dl.bullishProb * 46.0) + dipBonus + (edgeUpside * 6.0) + (if (inBasket) 7.0 else 0.0)
                }
                ExpertBotMode.MOMENTUM_SURGE -> {
                    (quote.change24hPct * 3.8) +
                        ((quote.volumeRatio - 1.0) * 18.0) +
                        (dl.bullishProb * 44.0) +
                        (edgeUpside * 10.0)
                }
                ExpertBotMode.BASKET_REBALANCER -> {
                    (dl.bullishProb * 42.0) + (baseWeightBonus * 2.5) + (edgeUpside * 5.0) +
                        (if (inBasket) 14.0 else -8.0)
                }
            } + horizonBoost + netEvBonus + mtfScoreAdj + crossMarketAdj - spreadPenalty - pairDragPenalty

            scored.add(
                ScoredCandidate(
                    symbol = sym,
                    quote = quote,
                    dl = dl,
                    heldValueUsd = heldValue,
                    profitScore = modeScore,
                    inBasePortfolio = inBasket,
                    eventEval = eventEval,
                    mtfEval = mtfEval,
                    blockedByOvernightStockClose = blockedByOvernightStockClose
                )
            )
        }

        val sortedByProfit = scored.sortedByDescending { it.profitScore }
        val plans = ArrayList<ProfitBotTradePlan>()

        // 1. Rotate out of genuinely weakening assets without whipsawing healthy trend winners on 1-bar dips
        val topLeader = sortedByProfit.firstOrNull { cand ->
            val sec = PrometheusDisciplinedAllocator.resolveSectorCategory(cand.symbol, posBySym[cand.symbol])
            (effEquity <= 0.0 || ((sectorUsdMap[sec] ?: 0.0) / effEquity) < PrometheusDisciplinedAllocator.SECTOR_CAP_RATIO - 0.001) &&
                !cand.eventEval.shouldBlockAutonomousBuy &&
                !cand.blockedByOvernightStockClose
        } ?: sortedByProfit.firstOrNull()
        val rotationGapRequired = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 36.0
            BotAggressionLevel.BALANCED -> 30.0
            BotAggressionLevel.AGGRESSIVE -> 22.0
            BotAggressionLevel.TURBO_MAX -> 14.0
        }
        val bearishEdgeGate = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 0.12
            BotAggressionLevel.BALANCED -> 0.09
            BotAggressionLevel.AGGRESSIVE -> 0.05
            BotAggressionLevel.TURBO_MAX -> 0.02
        }

        var reclaimedCash = 0.0
        for (cand in sortedByProfit) {
            if (cand.heldValueUsd < 5.0) continue
            // Do not auto-sell US equities when US stock exchanges are closed overnight/weekend
            if (cand.blockedByOvernightStockClose) continue
            val isConfirmedDowntrend = cand.dl.bearishProb > cand.dl.bullishProb + bearishEdgeGate &&
                cand.dl.predictedReturnPct < -0.55 &&
                cand.dl.longTermScorePct < 54
            val severelyUnderperformsLeader = topLeader != null &&
                topLeader.symbol != cand.symbol &&
                (topLeader.profitScore - cand.profitScore) >= rotationGapRequired &&
                cand.dl.bullishProb < 0.42 &&
                cand.dl.longTermScorePct < 50 &&
                cand.dl.netExpectedValuePct <= 0.0

            if (isConfirmedDowntrend || severelyUnderperformsLeader) {
                val sellUsd = min(cand.heldValueUsd, account.maxSellTrade)
                reclaimedCash += sellUsd
                plans.add(
                    ProfitBotTradePlan(
                        symbol = cand.symbol,
                        action = "SELL",
                        usdAmount = (sellUsd * 100.0).roundToInt() / 100.0,
                        trailStopPct = (cand.dl.optimalTrailStopPct * aggression.trailWidthMultiplier).coerceIn(2.2, 8.5),
                        profitScore = (cand.profitScore * 10.0).roundToInt() / 10.0,
                        expectedReturnPct = cand.dl.predictedReturnPct,
                        bullishProbPct = (cand.dl.bullishProb * 100.0).roundToInt(),
                        confidence = cand.dl.confidence,
                        gainPotentialPct = cand.dl.gainPotentialPct,
                        usedCryptoFunds = MarketCatalog.isCryptoSymbol(cand.symbol),
                        reason = if (isConfirmedDowntrend) {
                            "[${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}] Bearish DL shift (${(cand.dl.bearishProb * 100).roundToInt()}%) — harvesting capital."
                        } else {
                            "[${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}] Rotating out of negative-EV laggard into ${topLeader?.symbol ?: "leader"}."
                        }
                    )
                )
            }
        }

        // 2. Deploy capital from unified Main Wallet into top Net-EV Profit-Alpha leaders inside under-cap sectors
        var budgetLeft = max(0.0, (resolvedAvailCash + reclaimedCash * 0.85) * aggression.capitalDeployPct)

        val minBullAdvantage = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 0.05
            BotAggressionLevel.BALANCED -> 0.01
            BotAggressionLevel.AGGRESSIVE -> -0.04
            BotAggressionLevel.TURBO_MAX -> -0.08
        }
        val maxBuysCount = when (aggression) {
            BotAggressionLevel.CONSERVATIVE -> 2
            BotAggressionLevel.BALANCED -> 3
            BotAggressionLevel.AGGRESSIVE -> 3
            BotAggressionLevel.TURBO_MAX -> 3
        }
        val topBuys = sortedByProfit
            .filter { cand ->
                val rsiVal = cand.quote.rsi14 ?: 50.0
                val sector = PrometheusDisciplinedAllocator.resolveSectorCategory(cand.symbol, posBySym[cand.symbol])
                val sectorAtCap = effEquity > 0.0 &&
                    ((sectorUsdMap[sector] ?: 0.0) / effEquity) >= PrometheusDisciplinedAllocator.SECTOR_CAP_RATIO - 0.001
                val cleanCand = MarketCatalog.cleanSymbol(cand.symbol)
                val symTrades = tradesBySym[cleanCand].orEmpty()
                val inCooldown = if (symTrades.isEmpty()) false else {
                    PrometheusDisciplinedAllocator.evaluateSymbolLossCooldown(cleanCand, symTrades, nowEpochMs).isBlocked
                }
                val mtfBlocked = cand.mtfEval.shouldBlockAutonomousBuy
                val highWinRatioExpected = !sectorAtCap &&
                    !inCooldown &&
                    !cand.eventEval.shouldBlockAutonomousBuy &&
                    !cand.blockedByOvernightStockClose &&
                    !mtfBlocked &&
                    cand.quote.spreadPct <= 0.85 &&
                    cand.dl.netExpectedValuePct >= 0.08 &&
                    cand.dl.rewardToRisk >= 1.35 &&
                    (cand.dl.bullishProb >= cand.dl.bearishProb + max(0.03, minBullAdvantage)) &&
                    cand.dl.gainPotentialPct >= 52 &&
                    rsiVal <= 73.0 &&
                    cand.dl.predictedReturnPct > 0.0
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
                rank == 0 -> if (aggression == BotAggressionLevel.TURBO_MAX) 0.65 else 0.58
                rank == 1 -> 0.34
                else -> 0.22
            }
            val pairAudit = pairAuditMap[MarketCatalog.cleanSymbol(cand.symbol)]
            val auditMult = pairAudit?.sizingMultiplier ?: 1.0
            val rawBuy = min(
                min(singleBuyCap, volCapEqUsd),
                budgetLeft * weightShare * kellyEval.sizingMultiplier * crossVolEval.volCapMultiplier * auditMult
            )
            val buyUsd = ((rawBuy * 100.0).roundToInt() / 100.0).coerceAtLeast(0.0)
            if (buyUsd >= 2.0) {
                budgetLeft = max(0.0, budgetLeft - buyUsd)
                addedBuys++
                val isOutside = !cand.inBasePortfolio
                val isCrypto = MarketCatalog.isCryptoSymbol(cand.symbol)
                val sourceTag = if (cand.inBasePortfolio) profile.investorName else "Outside Portfolio Fractional Alpha"
                val baseTrail = (max(cand.dl.optimalTrailStopPct * 1.25, 2.4) * aggression.trailWidthMultiplier).coerceIn(2.2, 4.4)
                val effTrail = if (cand.eventEval.shouldTightenTrailingStop) {
                    min(baseTrail, cand.eventEval.maxRecommendedTrailPct)
                } else {
                    baseTrail
                }
                val venueTag = buildString {
                    if (isCrypto && crossPosture.isOvernightCryptoPivot) append(" • 24/7 KRAKEN PIVOT")
                    if (cand.eventEval.regime != EventRiskRegime.NONE) append(" • ${cand.eventEval.regime.label}")
                    append(" • ${kellyEval.fractionMode}")
                    if (crossVolEval.regime != CrossAssetVolRegime.CALM) append(" • ${crossVolEval.regime.id} CAP")
                    if (auditMult < 0.99) append(" • DRAG ${"%.0f".format(Locale.US, pairAudit?.totalDragBps ?: 0.0)}bps")
                }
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
                        usedCryptoFunds = isCrypto,
                        isOutsidePortfolioFractional = isOutside,
                        reason = if (cand.inBasePortfolio) {
                            "#${rank + 1} [${aggression.badgeTag} • ${botMode.label} • ${growthHorizon.shortBadge}$venueTag] (${profile.investorName}) • Pot ${cand.dl.gainPotentialPct}% • Trail -${"%.1f".format(effTrail)}%"
                        } else {
                            "#${rank + 1} [PROMETHEUS • OUTSIDE FRACTIONAL$venueTag] ($sourceTag) • Pot ${cand.dl.gainPotentialPct}% • R:R ${"%.2f".format(cand.dl.rewardToRisk)}x • Trail -${"%.1f".format(effTrail)}%"
                        }
                    )
                )
            }
        }

        val topSym = topBuys.firstOrNull()?.symbol ?: topLeader?.symbol ?: profile.holdings.first().symbol
        val projRet = ((topBuys.map { it.dl.optimalTakeProfitPct }.average().takeIf { !it.isNaN() } ?: 4.2) * aggression.takeProfitMultiplier)
        val stamp = TimeFmt.time()

        val summary = if (plans.isEmpty()) {
            if (crossPosture.isOvernightCryptoPivot) {
                "[PROMETHEUS COMMAND • 24/7 KRAKEN PIVOT] US stock exchanges closed — scanning 24/7 Kraken crypto liquidity under ${profile.investorName} posture."
            } else {
                "[PROMETHEUS COMMAND • DL AGENT] Reporting to Master Prometheus: ${aggression.label} (${growthHorizon.shortBadge}) neural posture is optimal under ${profile.investorName} (${botMode.label}). Holding disciplined poise."
            }
        } else {
            val buysCount = plans.count { it.action == "BUY" }
            val sellsCount = plans.count { it.action == "SELL" }
            val pivotNote = if (crossPosture.isOvernightCryptoPivot) " [OVER-NIGHT 24/7 KRAKEN PIVOT]" else ""
            "[PROMETHEUS COMMAND • DL AGENT]$pivotNote Reporting to Master Prometheus: Targeting $topSym (${botMode.label}) — $buysCount high-conviction entries, $sellsCount disciplined rotations."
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
