package com.example.data

import android.content.Context
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class StrategyPromotionTier(
    val id: String,
    val label: String,
    val multiplier: Double
) {
    SCALING(id = "SCALING", label = "FULL SCALE", multiplier = 1.05),
    WARMUP(id = "WARMUP", label = "WARMUP", multiplier = 0.95),
    PROVISIONAL(id = "PROVISIONAL", label = "PROVISIONAL", multiplier = 0.80),
    CAPITAL_SHIELD(id = "CAPITAL_SHIELD", label = "CAPITAL SHIELD", multiplier = 0.65)
}

data class SymbolSlippageScore(
    val symbol: String,
    val fillCount: Int,
    val avgSlippageBps: Double,
    val sizingMultiplier: Double,
    val recommendLimitRouting: Boolean,
    val avgFeeBps: Double = 0.0,
    val totalDragBps: Double = avgSlippageBps,
    val brokerLabel: String = "",
    val penaltyReason: String = ""
)

enum class CrossAssetVolRegime(val id: String, val label: String) {
    CALM("CALM", "CALM LIQUIDITY"),
    ELEVATED("ELEVATED", "ELEVATED CROSS-VOL"),
    MACRO_SHOCK("MACRO_SHOCK", "MACRO VOL SHOCK")
}

data class CrossAssetVolatilityAssessment(
    val regime: CrossAssetVolRegime = CrossAssetVolRegime.CALM,
    val cryptoVolIndexPct: Double = 0.0,
    val highBetaTechVolIndexPct: Double = 0.0,
    val blendedCrossVolPct: Double = 0.0,
    val volCapMultiplier: Double = 1.0,
    val maxPositionCapPctOfEquity: Double = 22.0,
    val reason: String = "Cross-asset realized volatility calm — 22% baseline position cap."
)

data class KellySizingEvaluation(
    val fractionMode: String = "HALF-KELLY (WARMUP)",
    val winRateUsedPct: Double = 55.0,
    val rewardToRiskUsed: Double = 1.60,
    val rawKellyPct: Double = 26.88,
    val fractionalKellyPct: Double = 13.44,
    val sizingMultiplier: Double = 0.95,
    val maxPositionCapPctOfEquity: Double = 22.0
)

data class StrategyPromotionEvaluation(
    val botLabel: String,
    val closedTrades: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val tier: StrategyPromotionTier
)

data class PrometheusSelfChallengeState(
    val alphaChallengeScore: Int = 78,
    val winRatePct: Double = 0.0,
    val nextWinRateTargetPct: Double = 60.0,
    val profitFactor: Double = 1.0,
    val nextProfitFactorTarget: Double = 1.60,
    val beatYesterdayProgressPct: Double = 100.0,
    val consecutiveLossCount: Int = 0,
    val recalibrationPosture: String = "PRECISION ACCUMULATION",
    val challengeHeadline: String = "Challenging next Alpha Benchmark — sharpening confluence & asymmetry.",
    val confluenceBoostPct: Double = 0.0,
    val spreadTighteningActive: Boolean = false
)

data class PrometheusDisciplineSnapshot(
    val overallMultiplier: Double = 1.0,
    val correlationRegimeLabel: String = "UNCORRELATED / DIVERSIFIED",
    val avgCrossCorrelation: Double = 0.0,
    val correlatedClusterPct: Double = 0.0,
    val correlationMultiplier: Double = 1.0,
    val fillQualityScore: Int = 100,
    val measuredFillCount: Int = 0,
    val avgSlippageBps: Double = 0.0,
    val penalizedSymbols: List<String> = emptyList(),
    val symbolSlippageMap: Map<String, SymbolSlippageScore> = emptyMap(),
    val cryptoStrategy: StrategyPromotionEvaluation = StrategyPromotionEvaluation(
        botLabel = "Crypto Bot",
        closedTrades = 0,
        winRatePct = 0.0,
        profitFactor = 1.0,
        tier = StrategyPromotionTier.WARMUP
    ),
    val stockStrategy: StrategyPromotionEvaluation = StrategyPromotionEvaluation(
        botLabel = "DL Stock Agent",
        closedTrades = 0,
        winRatePct = 0.0,
        profitFactor = 1.0,
        tier = StrategyPromotionTier.WARMUP
    ),
    val activeEquityUsd: Double = 0.0,
    val currentCashUsd: Double = 0.0,
    val requiredCashBufferPct: Double = 10.0,
    val requiredCashBufferUsd: Double = 0.0,
    val deployableCashAboveFloorUsd: Double = 0.0,
    val cashFloorReason: String = "10% baseline liquidity cushion",
    val isLiveTradingActive: Boolean = false,
    val liveCleanFillCount: Int = 0,
    val liveProbationRequiredFills: Int = 5,
    val inLiveProbation: Boolean = false,
    val liveMaxOrderCapUsd: Double = Double.MAX_VALUE,
    val sectorCapPct: Double = 35.0,
    val topSectorName: String = "DIVERSIFIED",
    val topSectorExposurePct: Double = 0.0,
    val cappedSectors: List<String> = emptyList(),
    val sectorExposurePctMap: Map<String, Double> = emptyMap(),
    val stagedTrancheSymbols: List<String> = emptyList(),
    val stagedTranchesTakenCount: Int = 0,
    val adaptiveTrailWidenedCount: Int = 0,
    val adaptiveTrailRatchetedCount: Int = 0,
    val adaptiveTrailSymbols: List<String> = emptyList(),
    val cooledDownSymbols: List<String> = emptyList(),
    val cooledDownRawSymbols: Set<String> = emptySet(),
    val mtfVwapAlignedCount: Int = 0,
    val mtfVwapBlockedCount: Int = 0,
    val isStockExchangeOpen: Boolean = true,
    val isOvernightCryptoPivot: Boolean = false,
    val crossMarketPostureLabel: String = "DUAL VENUE EV",
    val fomcWindowActive: Boolean = false,
    val nextFomcLabel: String = "",
    val eventShieldedSymbols: List<String> = emptyList(),
    val eventShieldedRawSymbols: Set<String> = emptySet(),
    val washSaleLockedSymbols: List<String> = emptyList(),
    val washSaleLockedRawSymbols: Set<String> = emptySet(),
    val selfChallenge: PrometheusSelfChallengeState = PrometheusSelfChallengeState(),
    val crossAssetVolRegime: CrossAssetVolRegime = CrossAssetVolRegime.CALM,
    val crossAssetVolPct: Double = 0.0,
    val cryptoVolIndexPct: Double = 0.0,
    val highBetaTechVolIndexPct: Double = 0.0,
    val volCapMultiplier: Double = 1.0,
    val maxPositionCapPctOfEquity: Double = 22.0,
    val kellyFractionMode: String = "HALF-KELLY (WARMUP)",
    val portfolioKellyPct: Double = 13.44,
    val kellyMultiplier: Double = 0.95,
    val brokerAttributionAudit: BrokerExecutionAuditSummary = BrokerExecutionAuditSummary(),
    val activeGuardrails: List<String> = emptyList(),
    val tycoonVerdictHeadline: String = "Prometheus Allocator calibrated — clean fill quality and balanced correlation.",
    val personalityMood: PrometheusMood = PrometheusMood.SERENE_STRATEGIST,
    val personalityHeadline: String = "",
    val preferredAssetMix: AssetClassMixTarget = AssetClassMixTarget()
) {
    val cryptoAllocationMultiplier: Double
        get() = (correlationMultiplier * cryptoStrategy.tier.multiplier).coerceIn(0.45, 1.10)

    val stockAllocationMultiplier: Double
        get() = (correlationMultiplier * stockStrategy.tier.multiplier).coerceIn(0.45, 1.10)
}

data class PrometheusOrderAllocation(
    val symbol: String,
    val baseDesiredUsd: Double,
    val adjustedUsd: Double,
    val combinedMultiplier: Double,
    val volatilityMultiplier: Double,
    val correlationMultiplier: Double,
    val slippageMultiplier: Double,
    val promotionMultiplier: Double,
    val summaryTag: String,
    val explanation: String,
    val recommendLimitRouting: Boolean,
    val requiredCashBufferPct: Double = 10.0,
    val requiredCashBufferUsd: Double = 0.0,
    val maxDeployableAboveBufferUsd: Double = Double.MAX_VALUE,
    val blockedByCashBuffer: Boolean = false,
    val inLiveProbation: Boolean = false,
    val liveCleanFillCount: Int = 0,
    val probationCapUsd: Double = Double.MAX_VALUE,
    val sectorName: String = "",
    val sectorCapPct: Double = 35.0,
    val sectorExposurePctBefore: Double = 0.0,
    val sectorRemainingHeadroomUsd: Double = Double.MAX_VALUE,
    val blockedBySectorCap: Boolean = false,
    val blockedByLossCooldown: Boolean = false,
    val lossCooldownRemainingMinutes: Int = 0,
    val mtfVwapRegime: MtfVwapRegime = MtfVwapRegime.NEUTRAL,
    val mtfVwapMultiplier: Double = 1.0,
    val blockedByMtfVwapGate: Boolean = false,
    val eventRiskRegime: EventRiskRegime = EventRiskRegime.NONE,
    val eventRiskMultiplier: Double = 1.0,
    val blockedByEventShield: Boolean = false,
    val blockedByWashSaleGuard: Boolean = false,
    val washSaleRemainingDays: Int = 0,
    val kellyMultiplier: Double = 1.0,
    val kellyAllocatedPct: Double = 0.0,
    val volCapMultiplier: Double = 1.0,
    val crossAssetVolRegime: CrossAssetVolRegime = CrossAssetVolRegime.CALM,
    val volatilityCapUsd: Double = Double.MAX_VALUE,
    val totalExecutionDragBps: Double = 0.0,
    val attributedBrokerLabel: String = "",
    val personalityMood: PrometheusMood = PrometheusMood.SERENE_STRATEGIST,
    val personalityMoodMultiplier: Double = 1.0,
    val blockedByPrometheusPersonality: Boolean = false,
    val personalityReason: String = ""
) {
    val isBlockedAny: Boolean
        get() = blockedByCashBuffer ||
            blockedBySectorCap ||
            blockedByLossCooldown ||
            blockedByWashSaleGuard ||
            blockedByEventShield ||
            blockedByMtfVwapGate ||
            blockedByPrometheusPersonality
}

data class StagedTrancheDecision(
    val shouldExecuteTrancheSell: Boolean,
    val armRunnerStopOnly: Boolean = false,
    val sellUnits: Double = 0.0,
    val sellNotionalUsd: Double = 0.0,
    val pnlPct: Double = 0.0,
    val triggerTargetPct: Double = 0.0,
    val recommendedRunnerTrailPct: Double = 1.5,
    val recommendedRunnerHwmUsd: Double = 0.0,
    val recommendedRunnerTriggerUsd: Double = 0.0,
    val reason: String = ""
)

enum class AdaptiveTrailRegime(val label: String) {
    MANUAL_FIXED("MANUAL FIXED"),
    BASELINE("BASELINE"),
    VOLATILITY_WIDENED("BREAKOUT BUFFER"),
    PROFIT_RATCHET("PROFIT RATCHET")
}

data class AdaptiveTrailingStopDecision(
    val isActive: Boolean,
    val regime: AdaptiveTrailRegime,
    val baseTrailPct: Double,
    val effectiveTrailPct: Double,
    val newHwmUsd: Double,
    val newTriggerUsd: Double,
    val shouldTriggerSell: Boolean,
    val didUpdateFields: Boolean,
    val realizedBarVolPct: Double = 0.0,
    val pnlPct: Double = 0.0,
    val reason: String = ""
)

data class LossCooldownEvaluation(
    val symbol: String,
    val isBlocked: Boolean,
    val consecutiveLosses: Int,
    val remainingMinutes: Int,
    val cooldownWindowMinutes: Int,
    val reason: String = ""
)

enum class MtfVwapRegime(val label: String) {
    CONFIRMED("5M + VWAP CONFIRMED"),
    NEUTRAL("NEUTRAL"),
    CONFLICT_THROTTLED("MTF / VWAP CONFLICT"),
    COUNTER_TREND_BLOCKED("COUNTER-TREND BLOCKED")
}

data class MtfVwapGateEvaluation(
    val symbol: String,
    val regime: MtfVwapRegime,
    val sizingMultiplier: Double,
    val shouldBlockAutonomousBuy: Boolean,
    val vwapDiffPct: Double = 0.0,
    val fiveMinSlopePct: Double = 0.0,
    val reason: String = ""
)

enum class EventRiskRegime(val label: String) {
    NONE("CLEAR"),
    PRE_EARNINGS_SHIELD("PRE-EARNINGS 50% SHIELD"),
    FOMC_MACRO_SHIELD("FOMC MACRO 50% SHIELD"),
    DUAL_EVENT_SHIELD("EARNINGS + FOMC SHIELD")
}

data class FomcWindowStatus(
    val isWindowActive: Boolean,
    val activeDecisionLabel: String,
    val nextDecisionLabel: String,
    val hoursUntilDecision: Double
)

data class EventRiskEvaluation(
    val symbol: String,
    val regime: EventRiskRegime,
    val sizingMultiplier: Double,
    val shouldBlockAutonomousBuy: Boolean,
    val shouldTightenTrailingStop: Boolean,
    val maxRecommendedTrailPct: Double = 35.0,
    val reason: String = ""
)

data class WashSaleGuardEvaluation(
    val symbol: String,
    val isBlocked: Boolean,
    val daysElapsed: Int,
    val remainingDays: Int,
    val harvestedLossUsd: Double,
    val reason: String = "",
    val isAdvisoryOnly: Boolean = false
)

data class CrossMarketSynergyPosture(
    val stockSessionRegime: StockSessionRegime,
    val isStockSessionTradable: Boolean,
    val isOvernightCryptoPivot: Boolean,
    val postureLabel: String,
    val summary: String
)

/**
 * UID-scoped persistence preventing double-trimming of the same active swing lot
 * across fast foreground ticks and background worker cycles before Firestore echoes back.
 */
object PrometheusTranchePreferences {
    private const val PREFS_NAME = "alphanode_prometheus_tranche_prefs"

    private fun prefix(uid: String?): String = "tr_${SyncDiagnostics.scopeKeyForUid(uid)}_"

    fun isTrancheTakenForEntry(
        context: Context,
        uid: String?,
        symbol: String,
        currentEntryPriceUsd: Double
    ): Boolean {
        if (currentEntryPriceUsd <= 0.0) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = prefix(uid)
        val clean = MarketCatalog.cleanSymbol(symbol)
        val taken = prefs.getBoolean("${p}taken_$clean", false)
        if (!taken) return false
        val markedEntry = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}entry_$clean", java.lang.Double.doubleToRawLongBits(0.0))
        )
        if (markedEntry <= 0.0 || markedEntry.isNaN()) return false
        val driftRatio = abs(currentEntryPriceUsd - markedEntry) / markedEntry
        return driftRatio <= 0.015
    }

    fun markTrancheTaken(
        context: Context,
        uid: String?,
        symbol: String,
        entryPriceUsd: Double
    ) {
        if (entryPriceUsd <= 0.0) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = prefix(uid)
        val clean = MarketCatalog.cleanSymbol(symbol)
        prefs.edit()
            .putBoolean("${p}taken_$clean", true)
            .putLong("${p}entry_$clean", java.lang.Double.doubleToRawLongBits(entryPriceUsd))
            .apply()
    }

    fun clearSymbol(context: Context, uid: String?, symbol: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = prefix(uid)
        val clean = MarketCatalog.cleanSymbol(symbol)
        prefs.edit()
            .remove("${p}taken_$clean")
            .remove("${p}entry_$clean")
            .apply()
    }
}

/**
 * Autonomous capital discipline engine controlled by Prometheus Core.
 * Enforces ten institutional allocation rules across autopilot tuning, BUY sizing, and profit protection:
 * 1) Execution Slippage & Fill-Quality Scorecard (de-weights chronic high-slippage pairs)
 * 2) Macro Regime Correlation Guard (reduces size when portfolio cluster correlation + vol spike converge)
 * 3) Strategy Promotion & Profit-Factor Gate (scales winning strategies and shields drawdowns)
 * 4) Liquidity-Tiered Cash Buffer Floor (protects 10% baseline -> 18% -> 25% cash cushion on risk spikes)
 * 5) Real-Money Probation Cap (caps live orders at 25% of maxBuyTrade until 5 verified clean live fills)
 * 6) Staged Profit-Taking Tranches (trims 50% at first return target & locks runner stop above entry)
 * 7) Sector & Concentration Cap (caps total deployed equity per sector/industry at 35%)
 * 8) Adaptive Volatility Trailing Stops (buffers high-beta breakouts from chop & tightens stops as gains compound)
 * 9) Anti-Whipsaw Post-Loss Cooldown (prevents revenge re-entries for 20m/45m after losing stop-outs)
 * 10) 5m + VWAP Institutional Confirmation Gate (verifies 5-min trend + 24h VWAP alignment before buying)
 */
object PrometheusDisciplinedAllocator {

    private const val MIN_CORR_SAMPLES = 12
    const val LIVE_PROBATION_REQUIRED_FILLS = 5
    const val LIVE_PROBATION_CAP_RATIO = 0.25
    const val LIVE_CLEAN_FILL_MAX_SLIPPAGE_PCT = 0.35
    const val SECTOR_CAP_PCT = 35.0
    const val SECTOR_CAP_RATIO = 0.35
    const val STAGED_TRANCHE_SELL_RATIO = 0.50
    const val STAGED_TRANCHE_BREAKEVEN_BUFFER = 1.003 // +0.30% above cost basis covers fees
    const val TRANCHE_REASON_TAG = "[PROMETHEUS TRANCHE]"
    const val SINGLE_LOSS_COOLDOWN_MINUTES = 20
    const val MULTI_LOSS_COOLDOWN_MINUTES = 45
    const val WASH_SALE_WINDOW_DAYS = 30
    const val WASH_SALE_WINDOW_MS = 30L * 86_400_000L
    const val TAX_HARVEST_TAG = "[TAX-LOSS HARVEST]"

    private val nyTimeZone: TimeZone = TimeZone.getTimeZone("America/New_York")

    private data class FomcDecision(val epochMs: Long, val label: String)

    // Scheduled Federal Reserve FOMC announcement dates (14:00 ET) precomputed once at class load (0 hot-loop Calendar allocs)
    private val fomcDecisions: List<FomcDecision> by lazy {
        val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val dates = listOf(
            // 2025
            Triple(2025, Calendar.JANUARY, 29),
            Triple(2025, Calendar.MARCH, 19),
            Triple(2025, Calendar.MAY, 7),
            Triple(2025, Calendar.JUNE, 18),
            Triple(2025, Calendar.JULY, 30),
            Triple(2025, Calendar.SEPTEMBER, 17),
            Triple(2025, Calendar.OCTOBER, 29),
            Triple(2025, Calendar.DECEMBER, 10),
            // 2026
            Triple(2026, Calendar.JANUARY, 28),
            Triple(2026, Calendar.MARCH, 18),
            Triple(2026, Calendar.APRIL, 29),
            Triple(2026, Calendar.JUNE, 17),
            Triple(2026, Calendar.JULY, 29),
            Triple(2026, Calendar.SEPTEMBER, 16),
            Triple(2026, Calendar.OCTOBER, 28),
            Triple(2026, Calendar.DECEMBER, 9),
            // 2027
            Triple(2027, Calendar.JANUARY, 27),
            Triple(2027, Calendar.MARCH, 17),
            Triple(2027, Calendar.APRIL, 28),
            Triple(2027, Calendar.JUNE, 9),
            Triple(2027, Calendar.JULY, 28),
            Triple(2027, Calendar.SEPTEMBER, 15),
            Triple(2027, Calendar.OCTOBER, 27),
            Triple(2027, Calendar.DECEMBER, 8)
        )
        val cal = Calendar.getInstance(nyTimeZone)
        dates.map { (yr, mo, day) ->
            cal.set(yr, mo, day, 14, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            FomcDecision(cal.timeInMillis, "${monthNames[mo]} $day FOMC")
        }
    }

    fun evaluatePortfolioDiscipline(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        drawdownBreaker: DrawdownCircuitBreakerState? = null,
        isLiveMode: Boolean = false,
        liveSessionResetEpochMs: Long = 0L,
        nowEpochMs: Long = System.currentTimeMillis(),
        personalityState: PrometheusPersonalityState? = null
    ): PrometheusDisciplineSnapshot {
        // 1. Execution Slippage, Broker Fee Attribution & Fill-Quality Scorecard
        val portfolioSlip = SlippageAndAuditTracker.computePortfolioSlippageStats(trades)
        val brokerAudit = SlippageAndAuditTracker.computeBrokerExecutionAudit(trades)
        val symbolSlipMap = buildSymbolSlippageScores(trades, brokerAudit)
        val penalized = symbolSlipMap.values
            .filter { it.sizingMultiplier < 1.0 }
            .sortedByDescending { max(it.totalDragBps, it.avgSlippageBps) }
            .map { it.symbol }

        val fillScore = if (portfolioSlip.measuredFillCount == 0 && brokerAudit.totalAuditedFills == 0) {
            100
        } else {
            val dragPenaltyBasis = max(portfolioSlip.avgSlippageBps, brokerAudit.avgTotalDragBps * 0.65)
            val penaltyPts = max(0.0, dragPenaltyBasis) * 1.15 + penalized.size * 6.0
            (100.0 - penaltyPts).roundToInt().coerceIn(25, 100)
        }

        // 2. Macro Regime Correlation Guard across open holdings
        val openPositions = positions.filter { it.quantity > 0.0 }
        val corrMetrics = evaluatePortfolioCorrelation(openPositions, quotesMap, account)
        val crossVolEval = evaluateCrossAssetVolatility(quotesMap, openPositions)

        // 3. Strategy Promotion & Profit-Factor Gate (Crypto vs DL Stock Agent) — computed in a single pass
        val breakerTripped = drawdownBreaker?.let { DrawdownCircuitBreaker.blocksBuyOrders(it) } ?: false
        var cClosed = 0
        var cWins = 0
        var cGrossWin = 0.0
        var cGrossLoss = 0.0
        var sClosed = 0
        var sWins = 0
        var sGrossWin = 0.0
        var sGrossLoss = 0.0
        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            val isCryptoReason = PortfolioAnalyticsEngine.isCryptoBotTradeReason(tr.reason)
            val isExpertReason = PortfolioAnalyticsEngine.isExpertBotTradeReason(tr.reason) ||
                tr.reason.contains("DL AGENT", ignoreCase = true)
            val isSymCrypto = MarketCatalog.isCryptoSymbol(tr.symbol)
            if (isCryptoReason || (isSymCrypto && !isExpertReason)) {
                cClosed++
                if (tr.realizedPnlUsd >= 0.0) {
                    cWins++
                    cGrossWin += tr.realizedPnlUsd
                } else {
                    cGrossLoss += abs(tr.realizedPnlUsd)
                }
            }
            if (isExpertReason || (!isSymCrypto && !isCryptoReason)) {
                sClosed++
                if (tr.realizedPnlUsd >= 0.0) {
                    sWins++
                    sGrossWin += tr.realizedPnlUsd
                } else {
                    sGrossLoss += abs(tr.realizedPnlUsd)
                }
            }
        }
        fun buildPromoEval(label: String, closed: Int, wins: Int, gWin: Double, gLoss: Double): StrategyPromotionEvaluation {
            val wr = if (closed > 0) (wins * 100.0) / closed else 0.0
            val pf = when {
                gLoss > 0.0 -> (gWin / gLoss).coerceAtMost(9.99)
                gWin > 0.0 -> 9.99
                else -> 1.0
            }
            val tier = when {
                breakerTripped -> StrategyPromotionTier.CAPITAL_SHIELD
                closed < 3 -> StrategyPromotionTier.WARMUP
                pf < 0.90 || (closed >= 5 && wr < 35.0) -> StrategyPromotionTier.CAPITAL_SHIELD
                pf >= 1.45 && wr >= 50.0 -> StrategyPromotionTier.SCALING
                else -> StrategyPromotionTier.PROVISIONAL
            }
            return StrategyPromotionEvaluation(label, closed, round2(wr), round2(pf), tier)
        }
        val cryptoEval = buildPromoEval("Crypto Bot", cClosed, cWins, cGrossWin, cGrossLoss)
        val stockEval = buildPromoEval("DL Stock Agent", sClosed, sWins, sGrossWin, sGrossLoss)

        // 4. Liquidity-Tiered Cash Buffer Floor (10% baseline -> 18% elevated -> 25% high defense)
        // Counts USD + USDC + USDT as tradable wallet cash while excluding USDC/USDT from risk holdings so equity is never double-counted.
        val currentCashUsd = round2(max(0.0, BotAccountLedger.totalTradableUsdIncludingBots(account, openPositions, quotesMap)))
        val nonStableHoldingsUsd = openPositions
            .filter { !MarketCatalog.isCryptoDollarSymbol(it.symbol) }
            .sumOf { p ->
                val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
                max(0.0, p.quantity * px)
            }
        val activeEquityUsd = round2(currentCashUsd + nonStableHoldingsUsd)
        val drawdownRatio = if (drawdownBreaker != null && drawdownBreaker.enabled) {
            drawdownBreaker.utilizationRatio.toDouble()
        } else {
            0.0
        }
        val highCorrCluster = corrMetrics.avgCorrelation >= 0.78 || corrMetrics.clusterExposurePct >= 50.0
        val (bufferPct, bufferReason) = when {
            breakerTripped ->
                25.0 to "25% capital-shield floor (Drawdown Breaker tripped)"
            drawdownRatio >= 0.50 ->
                25.0 to "25% drawdown-defense floor (${(drawdownRatio * 100).roundToInt()}% of breaker limit)"
            highCorrCluster ->
                25.0 to "25% correlation-spike floor (${(corrMetrics.avgCorrelation * 100).roundToInt()}% corr)"
            corrMetrics.multiplier < 0.99 ||
                drawdownRatio >= 0.25 ||
                cryptoEval.tier == StrategyPromotionTier.CAPITAL_SHIELD ||
                stockEval.tier == StrategyPromotionTier.CAPITAL_SHIELD ->
                18.0 to "18% defensive volatility/correlation cushion"
            else ->
                10.0 to "10% baseline liquidity cushion"
        }
        val reqBufferUsd = if (activeEquityUsd > 0.0) round2(activeEquityUsd * (bufferPct / 100.0)) else 0.0
        val deployableCashAboveFloor = if (activeEquityUsd > 0.0) {
            round2(max(0.0, currentCashUsd - reqBufferUsd))
        } else {
            0.0
        }

        // 5. Real-Money Probation Gate & Single-Pass Trade Symbol Index (eliminates O(U*T) cooldown/wash/tranche rescans)
        val effectiveLiveActive = isLiveMode ||
            account.masterLiveRealMoney ||
            account.cryptoBotLiveRealMoney ||
            account.expertBotLiveRealMoney
        var liveCleanFills = 0
        var trancheCount = 0
        val tradesByCleanSym = HashMap<String, ArrayList<TradeRecord>>(16)
        for (tr in trades) {
            val cleanSym = MarketCatalog.cleanSymbol(tr.symbol)
            if (cleanSym.isNotBlank()) {
                tradesByCleanSym.getOrPut(cleanSym) { ArrayList(8) }.add(tr)
            }
            val isBuy = tr.action.equals("BUY", ignoreCase = true)
            val isSell = !isBuy && tr.action.equals("SELL", ignoreCase = true)
            if (isSell && tr.reason.contains(TRANCHE_REASON_TAG, ignoreCase = true)) {
                trancheCount++
            }
            if ((isBuy || isSell) &&
                tr.mode.contains("LIVE", ignoreCase = true) &&
                tr.priceUsd > 0.0 &&
                abs(tr.slippagePct) <= LIVE_CLEAN_FILL_MAX_SLIPPAGE_PCT &&
                (liveSessionResetEpochMs <= 0L || (tr.createdAt?.toDate()?.time?.let { it >= liveSessionResetEpochMs } ?: true))
            ) {
                liveCleanFills++
            }
        }
        val inProbation = effectiveLiveActive && liveCleanFills < LIVE_PROBATION_REQUIRED_FILLS
        val liveMaxCapUsd = if (inProbation && account.maxBuyTrade > 0.0) {
            max(1.0, round2(account.maxBuyTrade * LIVE_PROBATION_CAP_RATIO))
        } else if (account.maxBuyTrade > 0.0) {
            account.maxBuyTrade
        } else {
            Double.MAX_VALUE
        }

        // 6 & 7. Sector & Concentration Cap (35% max per risk sector; USD STABLE exempt as pooled cash) + Staged Tranche summary
        val sectorUsdMap = HashMap<String, Double>()
        for (p in openPositions) {
            if (MarketCatalog.isCryptoDollarSymbol(p.symbol)) continue
            val sector = resolveSectorCategory(p.symbol, p)
            val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
            sectorUsdMap[sector] = (sectorUsdMap[sector] ?: 0.0) + max(0.0, p.quantity * px)
        }
        val sectorPctMap = if (activeEquityUsd > 0.0) {
            sectorUsdMap.mapValues { (_, usd) -> round2((usd / activeEquityUsd) * 100.0) }
        } else {
            emptyMap()
        }
        val topSectorEntry = sectorPctMap.maxByOrNull { it.value }
        val topSectorName = topSectorEntry?.key ?: "DIVERSIFIED"
        val topSectorPct = topSectorEntry?.value ?: 0.0
        val cappedSectors = sectorPctMap
            .filter { it.value >= SECTOR_CAP_PCT - 0.01 }
            .keys
            .sorted()

        val activeRunnerSyms = ArrayList<String>()
        for (p in openPositions) {
            val cSym = MarketCatalog.cleanSymbol(p.symbol)
            val symTrades = tradesByCleanSym[cSym] ?: continue
            if (hasTakenStagedTrancheInTrades(cSym, symTrades)) {
                activeRunnerSyms.add(cSym)
            }
        }

        // 8. Adaptive Volatility Trailing Stops summary across open positions
        var trailWidenedCount = 0
        var trailRatchetedCount = 0
        val adaptiveSyms = mutableListOf<String>()
        for (p in openPositions) {
            if (!p.trailingArmed || p.trailingPct <= 0.0) continue
            val q = MarketCatalog.resolveQuote(quotesMap, p.symbol)
            val px = q?.priceUsd?.takeIf { it > 0.0 } ?: p.entryPriceUsd
            if (px <= 0.0) continue
            val eval = evaluateAdaptiveTrailingStop(
                pos = p,
                currentPriceUsd = px,
                quote = q,
                account = account
            )
            when (eval.regime) {
                AdaptiveTrailRegime.VOLATILITY_WIDENED -> {
                    trailWidenedCount++
                    adaptiveSyms.add("${MarketCatalog.cleanSymbol(p.symbol)}:${"%.1f".format(Locale.US, eval.effectiveTrailPct)}%")
                }
                AdaptiveTrailRegime.PROFIT_RATCHET -> {
                    trailRatchetedCount++
                    adaptiveSyms.add("${MarketCatalog.cleanSymbol(p.symbol)}:${"%.1f".format(Locale.US, eval.effectiveTrailPct)}%")
                }
                else -> Unit
            }
        }

        // 9. Anti-Whipsaw Post-Loss Cooldown + 13/14 Event & Wash-Sale summary over O(U) universe
        val universeSet = LinkedHashSet<String>(quotesMap.size + openPositions.size + tradesByCleanSym.size)
        for (k in quotesMap.keys) {
            val c = MarketCatalog.cleanSymbol(k)
            if (c.isNotBlank()) universeSet.add(c)
        }
        for (p in openPositions) {
            val c = MarketCatalog.cleanSymbol(p.symbol)
            if (c.isNotBlank()) universeSet.add(c)
        }
        universeSet.addAll(tradesByCleanSym.keys)

        // 10. 5m + VWAP Institutional Confirmation summary across active quotes
        var mtfAligned = 0
        var mtfBlocked = 0
        for ((sym, q) in quotesMap) {
            val mtf = evaluateMtfVwapGate(sym, q)
            when (mtf.regime) {
                MtfVwapRegime.CONFIRMED -> mtfAligned++
                MtfVwapRegime.COUNTER_TREND_BLOCKED -> mtfBlocked++
                else -> Unit
            }
        }

        // 11 & 12 & 13 & 14. Cross-Market Synergy, Pre-Earnings/FOMC Event Shield, and IRS 30-Day Wash-Sale Guard
        val crossPosture = evaluateCrossMarketSynergy(nowEpochMs = nowEpochMs)
        val fomcStatus = evaluateFomcWindow(nowEpochMs = nowEpochMs)
        val cooledSyms = mutableListOf<String>()
        val cooledRaw = mutableSetOf<String>()
        val eventShieldSyms = mutableListOf<String>()
        val eventShieldRaw = mutableSetOf<String>()
        val washLockedSyms = mutableListOf<String>()
        val washLockedRaw = mutableSetOf<String>()

        for (sym in universeSet) {
            val symTrades = tradesByCleanSym[sym]
            if (!symTrades.isNullOrEmpty()) {
                val cd = evaluateSymbolLossCooldown(sym, symTrades, nowEpochMs)
                if (cd.isBlocked) {
                    cooledRaw.add(sym)
                    cooledSyms.add("$sym (${cd.remainingMinutes}m)")
                }
                val ws = evaluateWashSaleGuard(sym, symTrades, nowEpochMs)
                if (ws.isBlocked) {
                    washLockedRaw.add(sym)
                    washLockedSyms.add("$sym (${ws.remainingDays}d)")
                }
            }
            val q = MarketCatalog.resolveQuote(quotesMap, sym)
            if (q != null || fomcStatus.isWindowActive) {
                val ev = evaluateEventRisk(sym, q, nowEpochMs, fomcOverride = fomcStatus)
                if (ev.regime == EventRiskRegime.PRE_EARNINGS_SHIELD || ev.regime == EventRiskRegime.DUAL_EVENT_SHIELD) {
                    eventShieldRaw.add(sym)
                    eventShieldSyms.add(sym)
                }
            }
        }

        val selfChallenge = evaluateSelfChallenge(
            trades = trades,
            activeEquityUsd = activeEquityUsd,
            account = account,
            breakerTripped = breakerTripped
        )
        val kellyEval = evaluateStrategyKellySizing(
            trades = trades,
            selfChallenge = selfChallenge,
            crossVol = crossVolEval
        )

        val avgTierMult = (cryptoEval.tier.multiplier + stockEval.tier.multiplier) / 2.0
        val avgSlipMult = if (penalized.isEmpty()) 1.0 else 0.90
        val overallMult = (corrMetrics.multiplier * avgTierMult * avgSlipMult * crossVolEval.volCapMultiplier * kellyEval.sizingMultiplier).coerceIn(0.35, 1.12)

        val guardrails = buildList {
            if (breakerTripped) add("DRAWDOWN BREAKER SHIELD")
            if (crossVolEval.regime != CrossAssetVolRegime.CALM) {
                add("${crossVolEval.regime.label} (${crossVolEval.maxPositionCapPctOfEquity.roundToInt()}% CAP)")
            }
            add("${kellyEval.fractionMode} (${"%.1f".format(Locale.US, kellyEval.fractionalKellyPct)}%)")
            if (brokerAudit.penalizedPairs.isNotEmpty()) {
                add("BROKER DRAG THROTTLE (${brokerAudit.penalizedPairs.size})")
            }
            if (selfChallenge.spreadTighteningActive) add("SETUP CONFLUENCE +${selfChallenge.confluenceBoostPct.roundToInt()}%")
            if (crossPosture.isOvernightCryptoPivot) add("24/7 KRAKEN OVERNIGHT PIVOT")
            if (fomcStatus.isWindowActive) add("FOMC EVENT SHIELD 0.5x")
            if (eventShieldSyms.isNotEmpty()) add("PRE-EARNINGS SHIELD (${eventShieldSyms.size})")
            if (washLockedSyms.isNotEmpty()) add("WASH-SALE LOCK (${washLockedSyms.size})")
            if (cappedSectors.isNotEmpty()) add("SECTOR CAP 35% (${cappedSectors.first()})")
            if (bufferPct > 10.0) add("CASH FLOOR ${bufferPct.roundToInt()}%")
            if (activeEquityUsd > 0.0 && deployableCashAboveFloor < 1.0) add("CASH BUFFER LOCKED")
            if (inProbation) add("LIVE PROBATION $liveCleanFills/$LIVE_PROBATION_REQUIRED_FILLS")
            if (activeRunnerSyms.isNotEmpty()) add("RUNNERS ACTIVE (${activeRunnerSyms.size})")
            if (trailRatchetedCount > 0) add("PROFIT RATCHET ($trailRatchetedCount)")
            if (trailWidenedCount > 0) add("BREAKOUT TRAIL ($trailWidenedCount)")
            if (cooledSyms.isNotEmpty()) add("ANTI-WHIPSAW COOLDOWN (${cooledSyms.size})")
            if (mtfBlocked > 0) add("MTF+VWAP GATED ($mtfBlocked)")
            else if (mtfAligned > 0) add("MTF+VWAP CONFIRMED ($mtfAligned)")
            if (corrMetrics.multiplier < 0.99) add("CORR CLUSTER ${(corrMetrics.multiplier * 100).roundToInt()}%")
            if (penalized.isNotEmpty()) add("SLIPPAGE PENALTY (${penalized.take(2).joinToString(",")})")
            if (cryptoEval.tier == StrategyPromotionTier.CAPITAL_SHIELD ||
                stockEval.tier == StrategyPromotionTier.CAPITAL_SHIELD
            ) {
                add("CAPITAL SHIELD ACTIVE")
            } else if (cryptoEval.tier == StrategyPromotionTier.SCALING ||
                stockEval.tier == StrategyPromotionTier.SCALING
            ) {
                add("ALPHA TIER SCALING")
            }
        }

        val verdict = when {
            breakerTripped ->
                "Capital Shield composed: holding fresh entries cleanly while recalibrating setups toward the next high-PF benchmark."
            activeEquityUsd > 0.0 && deployableCashAboveFloor < 1.0 ->
                "Liquidity Floor (${bufferPct.roundToInt()}% / \$${"%.0f".format(Locale.US, reqBufferUsd)}) active: preserving \$${"%.2f".format(Locale.US, currentCashUsd)} dry powder for asymmetric entries."
            fomcStatus.isWindowActive ->
                "FOMC Event Shield active (${fomcStatus.activeDecisionLabel}): throttling autonomous risk to 50% and tightening stops cleanly."
            washLockedSyms.isNotEmpty() ->
                "IRS Wash-Sale Shield protecting ${washLockedSyms.joinToString(", ")} while cross-market EV rotates into non-conflicting leaders."
            cappedSectors.isNotEmpty() ->
                "Sector Cap (35%): ${cappedSectors.joinToString(", ")} reached concentration limit — routing dry powder into underweight sectors."
            inProbation ->
                "Real-Money Probation ($liveCleanFills/$LIVE_PROBATION_REQUIRED_FILLS clean fills): live orders capped at \$${"%.0f".format(Locale.US, liveMaxCapUsd)} with ${bufferPct.roundToInt()}% cash cushion."
            corrMetrics.multiplier < 0.88 && penalized.isNotEmpty() ->
                "High cross-asset correlation (${(corrMetrics.avgCorrelation * 100).roundToInt()}%) & elevated slippage on ${penalized.first()}: Prometheus stepped down sizing cleanly."
            corrMetrics.multiplier < 0.88 ->
                "Macro Correlation Guard active (${(corrMetrics.avgCorrelation * 100).roundToInt()}% cluster sync): tapering stacked entries to protect compounding."
            penalized.isNotEmpty() ->
                "Slippage Scorecard throttling ${penalized.joinToString(", ")} (${"%.1f".format(Locale.US, portfolioSlip.avgSlippageBps)} bps avg slip) until spreads normalize."
            crossPosture.isOvernightCryptoPivot ->
                "US stock exchanges closed — Prometheus pivoted capital competition into 24/7 Kraken setups (${fillScore}/100 fills) targeting ${"%.2f".format(Locale.US, selfChallenge.nextProfitFactorTarget)}x PF."
            cryptoEval.tier == StrategyPromotionTier.CAPITAL_SHIELD ||
                stockEval.tier == StrategyPromotionTier.CAPITAL_SHIELD ->
                "Composed Recalibration active: tightening setup confluence (+${selfChallenge.confluenceBoostPct.roundToInt()}%) and sizing at ${(overallMult * 100).roundToInt()}% while advancing toward ${"%.2f".format(Locale.US, selfChallenge.nextProfitFactorTarget)}x PF."
            overallMult >= 1.0 ->
                "Prometheus Allocator green-lit: dual-venue Kraken + Alpaca EV rotation active, ${fillScore}/100 fills, pushing toward ${"%.0f".format(Locale.US, selfChallenge.nextWinRateTargetPct)}% win goal."
            else ->
                "Prometheus Allocator calibrated at ${(overallMult * 100).roundToInt()}% risk deployment targeting ${"%.2f".format(Locale.US, selfChallenge.nextProfitFactorTarget)}x PF."
        }

        return PrometheusDisciplineSnapshot(
            overallMultiplier = round3(overallMult),
            correlationRegimeLabel = corrMetrics.regimeLabel,
            avgCrossCorrelation = round3(corrMetrics.avgCorrelation),
            correlatedClusterPct = round2(corrMetrics.clusterExposurePct),
            correlationMultiplier = round3(corrMetrics.multiplier),
            fillQualityScore = fillScore,
            measuredFillCount = portfolioSlip.measuredFillCount,
            avgSlippageBps = portfolioSlip.avgSlippageBps,
            penalizedSymbols = penalized,
            symbolSlippageMap = symbolSlipMap,
            cryptoStrategy = cryptoEval,
            stockStrategy = stockEval,
            activeEquityUsd = activeEquityUsd,
            currentCashUsd = currentCashUsd,
            requiredCashBufferPct = bufferPct,
            requiredCashBufferUsd = reqBufferUsd,
            deployableCashAboveFloorUsd = deployableCashAboveFloor,
            cashFloorReason = bufferReason,
            isLiveTradingActive = effectiveLiveActive,
            liveCleanFillCount = liveCleanFills,
            liveProbationRequiredFills = LIVE_PROBATION_REQUIRED_FILLS,
            inLiveProbation = inProbation,
            liveMaxOrderCapUsd = liveMaxCapUsd,
            sectorCapPct = SECTOR_CAP_PCT,
            topSectorName = topSectorName,
            topSectorExposurePct = topSectorPct,
            cappedSectors = cappedSectors,
            sectorExposurePctMap = sectorPctMap,
            stagedTrancheSymbols = activeRunnerSyms,
            stagedTranchesTakenCount = trancheCount,
            adaptiveTrailWidenedCount = trailWidenedCount,
            adaptiveTrailRatchetedCount = trailRatchetedCount,
            adaptiveTrailSymbols = adaptiveSyms.take(4),
            cooledDownSymbols = cooledSyms.take(4),
            cooledDownRawSymbols = cooledRaw,
            mtfVwapAlignedCount = mtfAligned,
            mtfVwapBlockedCount = mtfBlocked,
            isStockExchangeOpen = crossPosture.isStockSessionTradable,
            isOvernightCryptoPivot = crossPosture.isOvernightCryptoPivot,
            crossMarketPostureLabel = crossPosture.postureLabel,
            fomcWindowActive = fomcStatus.isWindowActive,
            nextFomcLabel = fomcStatus.nextDecisionLabel,
            eventShieldedSymbols = eventShieldSyms.take(4),
            eventShieldedRawSymbols = eventShieldRaw,
            washSaleLockedSymbols = washLockedSyms.take(4),
            washSaleLockedRawSymbols = washLockedRaw,
            selfChallenge = selfChallenge,
            crossAssetVolRegime = crossVolEval.regime,
            crossAssetVolPct = crossVolEval.blendedCrossVolPct,
            cryptoVolIndexPct = crossVolEval.cryptoVolIndexPct,
            highBetaTechVolIndexPct = crossVolEval.highBetaTechVolIndexPct,
            volCapMultiplier = crossVolEval.volCapMultiplier,
            maxPositionCapPctOfEquity = kellyEval.maxPositionCapPctOfEquity,
            kellyFractionMode = kellyEval.fractionMode,
            portfolioKellyPct = kellyEval.fractionalKellyPct,
            kellyMultiplier = kellyEval.sizingMultiplier,
            brokerAttributionAudit = brokerAudit,
            activeGuardrails = guardrails,
            tycoonVerdictHeadline = verdict,
            personalityMood = personalityState?.mood ?: PrometheusMood.SERENE_STRATEGIST,
            personalityHeadline = personalityState?.alterationHeadline ?: "",
            preferredAssetMix = personalityState?.preferredAssetMix ?: AssetClassMixTarget()
        )
    }

    /**
     * Automatically sizes a specific BUY order using all Prometheus discipline layers,
     * including automatic Liquidity-Tiered Cash Buffer Floors and Real-Money Probation Caps.
     */
    fun evaluateOrderAllocation(
        symbol: String,
        baseDesiredUsd: Double,
        fundingSource: BotFundingSource,
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        drawdownBreaker: DrawdownCircuitBreakerState? = null,
        snapshotOverride: PrometheusDisciplineSnapshot? = null,
        isLiveOrder: Boolean = false,
        liveSessionResetEpochMs: Long = 0L,
        nowEpochMs: Long = System.currentTimeMillis(),
        personalityState: PrometheusPersonalityState? = null,
        confidence: Double = 0.68
    ): PrometheusOrderAllocation {
        val cleanBase = max(0.0, baseDesiredUsd)
        if (cleanBase <= 0.0) {
            return PrometheusOrderAllocation(
                symbol = symbol,
                baseDesiredUsd = 0.0,
                adjustedUsd = 0.0,
                combinedMultiplier = 1.0,
                volatilityMultiplier = 1.0,
                correlationMultiplier = 1.0,
                slippageMultiplier = 1.0,
                promotionMultiplier = 1.0,
                summaryTag = "ZERO_BASE",
                explanation = "No notional requested.",
                recommendLimitRouting = false
            )
        }

        val snap = snapshotOverride ?: evaluatePortfolioDiscipline(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            trades = trades,
            drawdownBreaker = drawdownBreaker,
            isLiveMode = isLiveOrder,
            liveSessionResetEpochMs = liveSessionResetEpochMs,
            nowEpochMs = nowEpochMs,
            personalityState = personalityState
        )

        // 1. Single-asset volatility spike reduction (strict 25% cut during elevated beta/volume spikes)
        val quote = MarketCatalog.resolveQuote(quotesMap, symbol)
        val isVolSpike = quote != null && (abs(quote.change24hPct) >= 4.0 || quote.volumeRatio >= 2.0)
        val volMult = if (isVolSpike) 0.75 else 1.0

        // 2. Target-specific pairwise correlation against currently held positions
        val openPositions = positions.filter {
            it.quantity > 0.0 && !it.symbol.equals(symbol, ignoreCase = true)
        }
        val targetMaxPairCorr = maxPairwiseCorrelationToHoldings(symbol, openPositions, quotesMap)
        val corrMult = when {
            targetMaxPairCorr >= 0.82 && openPositions.size >= 2 -> 0.75
            targetMaxPairCorr >= 0.70 && openPositions.isNotEmpty() -> 0.85
            else -> snap.correlationMultiplier
        }

        // 3. Per-symbol slippage & fill quality scorecard penalty
        val symKey = MarketCatalog.cleanSymbol(symbol)
        val symSlip = snap.symbolSlippageMap[symKey] ?: snap.symbolSlippageMap[symbol]
        val slipMult = symSlip?.sizingMultiplier ?: 1.0
        val recommendLimit = symSlip?.recommendLimitRouting == true

        // 4. Promotion / Profit-Factor tier scaling (applies to autonomous bots; manual DESK keeps 1.0x promotion tier)
        val isCrypto = MarketCatalog.isCryptoSymbol(symbol)
        val promoTier = if (isCrypto) snap.cryptoStrategy.tier else snap.stockStrategy.tier
        val promoMult = if (fundingSource == BotFundingSource.DESK) 1.0 else promoTier.multiplier

        // 10. 5m + VWAP Institutional Confirmation Gate
        val mtfVwapEval = evaluateMtfVwapGate(symbol, quote)
        val mtfMult = if (mtfVwapEval.sizingMultiplier > 0.0) mtfVwapEval.sizingMultiplier else 1.0

        // 13. Pre-Earnings & FOMC Event Risk Shield (50% sizing on autonomous entries inside binary windows)
        val eventEval = evaluateEventRisk(symbol, quote, nowEpochMs)
        val eventMult = if (fundingSource != BotFundingSource.DESK && eventEval.eventRiskMultiplierApplicable()) {
            eventEval.sizingMultiplier
        } else {
            1.0
        }

        // 15. Kelly-Scaled Position Sizing & Cross-Asset Volatility Cap
        val kellyEval = evaluateStrategyKellySizing(
            trades = trades,
            selfChallenge = snap.selfChallenge,
            crossVol = CrossAssetVolatilityAssessment(
                regime = snap.crossAssetVolRegime,
                cryptoVolIndexPct = snap.cryptoVolIndexPct,
                highBetaTechVolIndexPct = snap.highBetaTechVolIndexPct,
                blendedCrossVolPct = snap.crossAssetVolPct,
                volCapMultiplier = snap.volCapMultiplier,
                maxPositionCapPctOfEquity = snap.maxPositionCapPctOfEquity
            )
        )
        val kellyMult = if (fundingSource == BotFundingSource.DESK) 1.0 else kellyEval.sizingMultiplier
        val volCapMult = if (fundingSource == BotFundingSource.DESK && snap.crossAssetVolRegime != CrossAssetVolRegime.MACRO_SHOCK) {
            1.0
        } else {
            snap.volCapMultiplier
        }
        val volatilityCapUsd = if (
            fundingSource != BotFundingSource.DESK &&
            snap.activeEquityUsd >= 50.0 &&
            kellyEval.maxPositionCapPctOfEquity in 1.0..99.0
        ) {
            round2(max(1.0, snap.activeEquityUsd * (kellyEval.maxPositionCapPctOfEquity / 100.0)))
        } else {
            Double.MAX_VALUE
        }

        val resolvedPersonality = personalityState ?: PrometheusPersonalityState(
            mood = snap.personalityMood,
            preferredAssetMix = snap.preferredAssetMix
        )
        val personalityGate = PrometheusPersonalityEngine.evaluatePersonalityOrderAuthority(
            symbol = symbol,
            fundingSource = fundingSource,
            personality = resolvedPersonality,
            volRegime = snap.crossAssetVolRegime,
            confidence = confidence
        )
        val moodMult = personalityGate.personalityMultiplier

        val combinedMult = (volMult * corrMult * slipMult * promoMult * mtfMult * eventMult * kellyMult * volCapMult * moodMult).coerceIn(0.20, 1.15)
        var workingUsd = (cleanBase * combinedMult).coerceAtLeast(min(cleanBase, 1.0))

        val tags = buildList {
            if (moodMult < 0.96 || moodMult > 1.04) add("MOOD-${personalityGate.mood.shortBadge}")
            if (volMult < 0.99) add("VOL-25%")
            if (volCapMult < 0.99) add("VOLCAP-${snap.crossAssetVolRegime.id}")
            if (kellyMult != 1.0 && fundingSource != BotFundingSource.DESK) {
                add("KELLY-${"%.0f".format(Locale.US, kellyEval.fractionalKellyPct)}%")
            }
            if (corrMult < 0.99) add("CORR-${((1.0 - corrMult) * 100).roundToInt()}%")
            if (slipMult < 0.99) {
                add("SLIP-${((1.0 - slipMult) * 100).roundToInt()}%")
                if ((symSlip?.totalDragBps ?: 0.0) > 35.0) {
                    add("DRAG-${symSlip?.totalDragBps?.roundToInt() ?: 0}BPS")
                }
            }
            if (promoMult != 1.0 && fundingSource != BotFundingSource.DESK) add(promoTier.id)
            if (mtfVwapEval.regime == MtfVwapRegime.CONFLICT_THROTTLED) add("MTF_VWAP_THROTTLE")
            if (eventMult < 0.99) add(eventEval.regime.name)
        }.toMutableList()

        if (volatilityCapUsd < Double.MAX_VALUE && workingUsd > volatilityCapUsd) {
            workingUsd = volatilityCapUsd
            tags.add("EQ_CAP_${kellyEval.maxPositionCapPctOfEquity.roundToInt()}%")
        }

        // 5. Real-Money Probation Gate (cap live buys to 25% of maxBuyTrade until 5 verified clean fills)
        val effectiveLive = isLiveOrder || snap.isLiveTradingActive
        val probationActiveForOrder = effectiveLive && snap.inLiveProbation
        val probationCap = snap.liveMaxOrderCapUsd
        if (probationActiveForOrder && probationCap < Double.MAX_VALUE && workingUsd > probationCap) {
            workingUsd = probationCap
            tags.add("LIVE_PROB_${snap.liveCleanFillCount}/$LIVE_PROBATION_REQUIRED_FILLS")
        }

        // 6. Liquidity-Tiered Cash Buffer Floor (preserve protected cash cushion above active equity tier)
        val maxDeployable = if (snap.activeEquityUsd > 0.0) snap.deployableCashAboveFloorUsd else Double.MAX_VALUE
        var blockedByFloor = false
        if (snap.activeEquityUsd > 0.0) {
            if (maxDeployable < 1.0) {
                workingUsd = 0.0
                blockedByFloor = true
                tags.add("CASH_FLOOR_${snap.requiredCashBufferPct.roundToInt()}%")
            } else if (workingUsd > maxDeployable) {
                workingUsd = maxDeployable
                tags.add("CASH_FLOOR_${snap.requiredCashBufferPct.roundToInt()}%")
            }
        }

        // 7. Sector & Concentration Cap (never deploy > 35% of active equity into one risk sector; stablecoins exempt)
        val targetIsStable = MarketCatalog.isStablecoinSymbol(symbol)
        val targetPos = positions.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
        val targetSector = resolveSectorCategory(symbol, targetPos)
        val sectorCurrentUsd = if (targetIsStable) 0.0 else positions
            .filter { it.quantity > 0.0 && !MarketCatalog.isCryptoDollarSymbol(it.symbol) && resolveSectorCategory(it.symbol, it) == targetSector }
            .sumOf { p ->
                max(0.0, p.quantity * MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd))
            }
        val sectorPctBefore = if (snap.activeEquityUsd > 0.0 && !targetIsStable) {
            round2((sectorCurrentUsd / snap.activeEquityUsd) * 100.0)
        } else {
            0.0
        }
        val sectorHeadroomUsd = if (snap.activeEquityUsd > 0.0 && !targetIsStable) {
            round2(max(0.0, (snap.activeEquityUsd * SECTOR_CAP_RATIO) - sectorCurrentUsd))
        } else {
            Double.MAX_VALUE
        }
        var blockedBySector = false
        if (snap.activeEquityUsd > 0.0 && !blockedByFloor && !targetIsStable) {
            if (sectorHeadroomUsd < 1.0) {
                workingUsd = 0.0
                blockedBySector = true
                tags.add("SECTOR_CAP_35%")
            } else if (workingUsd > sectorHeadroomUsd) {
                workingUsd = sectorHeadroomUsd
                tags.add("SECTOR_CAP_35%")
            }
        }

        // 9. Anti-Whipsaw Post-Loss Cooldown (blocks autonomous revenge entries after losing exits)
        val cooldownEval = evaluateSymbolLossCooldown(symbol, trades, nowEpochMs)
        var blockedByCooldown = false
        if (fundingSource != BotFundingSource.DESK && cooldownEval.isBlocked && !blockedByFloor && !blockedBySector) {
            workingUsd = 0.0
            blockedByCooldown = true
            tags.add("COOLDOWN_${cooldownEval.remainingMinutes}M")
        }

        // 14. IRS 30-Day Wash-Sale & Short-Term Tax-Lot Guard (Hard block stocks, advisory warn on crypto lots)
        val washSaleEval = evaluateWashSaleGuard(symbol, trades, nowEpochMs)
        var blockedByWashSale = false
        if (fundingSource != BotFundingSource.DESK && washSaleEval.isBlocked &&
            !blockedByFloor && !blockedBySector && !blockedByCooldown
        ) {
            workingUsd = 0.0
            blockedByWashSale = true
            tags.add("WASH_SALE_${washSaleEval.remainingDays}D")
        } else if (washSaleEval.isAdvisoryOnly) {
            tags.add("CRYPTO_WASH_${washSaleEval.remainingDays}D_WARN")
        } else if (fundingSource == BotFundingSource.DESK && washSaleEval.isBlocked) {
            tags.add("WASH_SALE_${washSaleEval.remainingDays}D_WARN")
        }

        // 13b. Binary Pre-Earnings / Elevated-Spread FOMC chase block for autonomous entries
        var blockedByEvent = false
        if (fundingSource != BotFundingSource.DESK && eventEval.shouldBlockAutonomousBuy &&
            !blockedByFloor && !blockedBySector && !blockedByCooldown && !blockedByWashSale
        ) {
            workingUsd = 0.0
            blockedByEvent = true
            tags.add("EVENT_SHIELD_HOLD")
        }

        // 10b. 5m + VWAP Bearish Block for autonomous entries fighting both 5m downtrend and below-VWAP distribution
        var blockedByMtfVwap = false
        if (fundingSource != BotFundingSource.DESK && mtfVwapEval.shouldBlockAutonomousBuy &&
            !blockedByFloor && !blockedBySector && !blockedByCooldown && !blockedByWashSale && !blockedByEvent
        ) {
            workingUsd = 0.0
            blockedByMtfVwap = true
            tags.add("MTF_VWAP_BEAR")
        }

        var blockedByPersonality = false
        if (personalityGate.shouldVetoMarginalTrade &&
            !blockedByFloor && !blockedBySector && !blockedByCooldown && !blockedByWashSale && !blockedByEvent && !blockedByMtfVwap
        ) {
            workingUsd = 0.0
            blockedByPersonality = true
            tags.add("PROMETHEUS_VETO_${personalityGate.mood.shortBadge}")
        }

        val summaryTag = if (tags.isEmpty()) "PROMETHEUS_CLEAR" else tags.joinToString("+")
        val explanation = when {
            blockedByFloor ->
                "Liquidity Buffer Floor (${snap.requiredCashBufferPct.roundToInt()}% / \$${"%.2f".format(Locale.US, snap.requiredCashBufferUsd)}) protected: only \$${"%.2f".format(Locale.US, snap.currentCashUsd)} cash available — $symKey buy held back."
            blockedBySector ->
                "Sector Cap (35% max): $targetSector already at ${"%.1f".format(Locale.US, sectorPctBefore)}% (\$${"%.0f".format(Locale.US, sectorCurrentUsd)}) — $symKey buy held back to keep diversification balanced."
            blockedByCooldown ->
                cooldownEval.reason
            blockedByWashSale ->
                washSaleEval.reason
            blockedByEvent ->
                eventEval.reason
            blockedByMtfVwap ->
                mtfVwapEval.reason
            blockedByPersonality ->
                personalityGate.reason
            tags.isEmpty() ->
                "Prometheus Allocator cleared 100% sizing on $symKey ($targetSector at ${"%.1f".format(Locale.US, sectorPctBefore)}%)."
            else ->
                "Prometheus Auto-Allocation ($summaryTag): \$${"%.2f".format(Locale.US, cleanBase)} -> \$${"%.2f".format(Locale.US, workingUsd)} (${((workingUsd / cleanBase) * 100).roundToInt()}%)"
        }

        return PrometheusOrderAllocation(
            symbol = symbol,
            baseDesiredUsd = cleanBase,
            adjustedUsd = round2(workingUsd),
            combinedMultiplier = round3(combinedMult),
            volatilityMultiplier = volMult,
            correlationMultiplier = round3(corrMult),
            slippageMultiplier = slipMult,
            promotionMultiplier = promoMult,
            summaryTag = summaryTag,
            explanation = explanation,
            recommendLimitRouting = recommendLimit,
            requiredCashBufferPct = snap.requiredCashBufferPct,
            requiredCashBufferUsd = snap.requiredCashBufferUsd,
            maxDeployableAboveBufferUsd = maxDeployable,
            blockedByCashBuffer = blockedByFloor,
            inLiveProbation = probationActiveForOrder,
            liveCleanFillCount = snap.liveCleanFillCount,
            probationCapUsd = probationCap,
            sectorName = targetSector,
            sectorCapPct = SECTOR_CAP_PCT,
            sectorExposurePctBefore = sectorPctBefore,
            sectorRemainingHeadroomUsd = sectorHeadroomUsd,
            blockedBySectorCap = blockedBySector,
            blockedByLossCooldown = blockedByCooldown,
            lossCooldownRemainingMinutes = if (cooldownEval.isBlocked) cooldownEval.remainingMinutes else 0,
            mtfVwapRegime = mtfVwapEval.regime,
            mtfVwapMultiplier = round2(mtfMult),
            blockedByMtfVwapGate = blockedByMtfVwap,
            eventRiskRegime = eventEval.regime,
            eventRiskMultiplier = round2(eventMult),
            blockedByEventShield = blockedByEvent,
            blockedByWashSaleGuard = blockedByWashSale,
            washSaleRemainingDays = if (washSaleEval.isBlocked) washSaleEval.remainingDays else 0,
            kellyMultiplier = round3(kellyMult),
            kellyAllocatedPct = kellyEval.fractionalKellyPct,
            volCapMultiplier = round3(volCapMult),
            crossAssetVolRegime = snap.crossAssetVolRegime,
            volatilityCapUsd = volatilityCapUsd,
            totalExecutionDragBps = symSlip?.totalDragBps ?: 0.0,
            attributedBrokerLabel = symSlip?.brokerLabel?.ifBlank {
                if (isCrypto) ExecutionBrokerVenue.KRAKEN.displayLabel else ExecutionBrokerVenue.ALPACA.displayLabel
            } ?: if (isCrypto) ExecutionBrokerVenue.KRAKEN.displayLabel else ExecutionBrokerVenue.ALPACA.displayLabel,
            personalityMood = personalityGate.mood,
            personalityMoodMultiplier = moodMult,
            blockedByPrometheusPersonality = blockedByPersonality,
            personalityReason = personalityGate.reason
        )
    }

    /**
     * Evaluates Staged Profit-Taking Tranches:
     * When a non-manual winning position hits its first return target (before any final target-gain exit),
     * Prometheus automatically trims 50% into strength and arms a zero-risk runner trailing stop
     * above entry cost basis so the remaining half can compound risk-free.
     */
    fun evaluateStagedProfitTranche(
        pos: PortfolioPosition,
        currentPriceUsd: Double,
        account: UserAccount,
        trancheAlreadyTaken: Boolean,
        isLiveExchangeOrder: Boolean = false,
        krakenOrderMinUnits: Double = 0.0,
        krakenCostMinUsd: Double = 0.0
    ): StagedTrancheDecision {
        if (pos.quantity <= 0.0 || pos.entryPriceUsd <= 0.0 || currentPriceUsd <= 0.0 || pos.isUserManualOnly) {
            return StagedTrancheDecision(shouldExecuteTrancheSell = false)
        }
        val pnlPct = ((currentPriceUsd - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0
        val effFinalTarget = when {
            pos.targetGainPct > 0.0 -> pos.targetGainPct
            account.autoSellEnabled && account.autoSellTargetPct > 0.0 -> account.autoSellTargetPct
            else -> 0.0
        }
        val isCrypto = MarketCatalog.isCryptoSymbol(pos.symbol)
        val defaultFirstTarget = if (isCrypto) 3.5 else 3.0
        val firstTargetPct = if (effFinalTarget > 0.0) {
            min(defaultFirstTarget, effFinalTarget * 0.55).coerceAtLeast(1.2)
        } else {
            defaultFirstTarget
        }

        // Only stage-trim before full target-gain threshold; full TARGET_GAIN exits 100% cleanly at effFinalTarget
        if (pnlPct < firstTargetPct || (effFinalTarget > 0.0 && pnlPct >= effFinalTarget)) {
            return StagedTrancheDecision(
                shouldExecuteTrancheSell = false,
                pnlPct = round2(pnlPct),
                triggerTargetPct = round2(firstTargetPct)
            )
        }
        if (trancheAlreadyTaken) {
            return StagedTrancheDecision(
                shouldExecuteTrancheSell = false,
                pnlPct = round2(pnlPct),
                triggerTargetPct = round2(firstTargetPct)
            )
        }

        val baseTrailPct = when {
            pos.customTrailingStopPct > 0.0 -> pos.customTrailingStopPct
            pos.trailingPct > 0.0 -> pos.trailingPct
            account.trailingStopPct > 0.0 -> account.trailingStopPct
            else -> 2.0
        }.coerceIn(0.6, 5.0)
        val breakEvenFloor = pos.entryPriceUsd * STAGED_TRANCHE_BREAKEVEN_BUFFER
        val maxSafeTrailPct = ((currentPriceUsd - breakEvenFloor) / currentPriceUsd) * 100.0
        val runnerTrailPct = if (maxSafeTrailPct >= 0.6) {
            round2(min(baseTrailPct, maxSafeTrailPct).coerceAtLeast(0.6))
        } else {
            round2(baseTrailPct.coerceAtLeast(0.6))
        }
        val runnerHwm = max(pos.trailingHwmUsd, currentPriceUsd)
        val runnerTrigger = max(
            breakEvenFloor,
            runnerHwm * (1.0 - (runnerTrailPct / 100.0))
        ).coerceAtMost(currentPriceUsd * 0.996)

        val trimUnits = pos.quantity * STAGED_TRANCHE_SELL_RATIO
        val remainingUnits = pos.quantity - trimUnits
        val minSliceCostUsd = max(1.0, if (isLiveExchangeOrder) krakenCostMinUsd else 1.0)
        val minSliceUnits = if (isLiveExchangeOrder) krakenOrderMinUnits else 0.0
        val canTrimHalfSafely =
            (trimUnits * currentPriceUsd) >= minSliceCostUsd &&
                (remainingUnits * currentPriceUsd) >= minSliceCostUsd &&
                (minSliceUnits <= 0.0 || (trimUnits >= minSliceUnits && remainingUnits >= minSliceUnits))

        val cleanSym = MarketCatalog.cleanSymbol(pos.symbol)
        if (!canTrimHalfSafely) {
            // Position is too small to split cleanly into two above-minimum halves -> lock cost-basis runner stop without selling
            val shouldArmOnly = !pos.trailingArmed || pos.trailingTriggerUsd < breakEvenFloor
            return StagedTrancheDecision(
                shouldExecuteTrancheSell = false,
                armRunnerStopOnly = shouldArmOnly,
                pnlPct = round2(pnlPct),
                triggerTargetPct = round2(firstTargetPct),
                recommendedRunnerTrailPct = runnerTrailPct,
                recommendedRunnerHwmUsd = runnerHwm,
                recommendedRunnerTriggerUsd = runnerTrigger,
                reason = "$TRANCHE_REASON_TAG Position too small to split 50%: cost-basis runner stop armed at ${FormatUtils.formatPriceUsd(runnerTrigger)} (+${"%.2f".format(Locale.US, pnlPct)}%)."
            )
        }

        val trimNotional = round2(trimUnits * currentPriceUsd)
        return StagedTrancheDecision(
            shouldExecuteTrancheSell = true,
            armRunnerStopOnly = false,
            sellUnits = trimUnits,
            sellNotionalUsd = trimNotional,
            pnlPct = round2(pnlPct),
            triggerTargetPct = round2(firstTargetPct),
            recommendedRunnerTrailPct = runnerTrailPct,
            recommendedRunnerHwmUsd = runnerHwm,
            recommendedRunnerTriggerUsd = runnerTrigger,
            reason = "$TRANCHE_REASON_TAG Staged 50% harvest on $cleanSym (+${"%.2f".format(Locale.US, pnlPct)}% >= +${"%.2f".format(Locale.US, firstTargetPct)}%): locking zero-risk runner stop above entry."
        )
    }

    /**
     * Checks recent trades for whether a staged profit tranche has already been harvested since
     * the latest BUY entry on [symbol]. Works cleanly with both timestamped Firestore histories
     * (newest-first or oldest-first) and in-memory unit test lists.
     */
    fun hasTakenStagedTrancheInTrades(symbol: String, trades: List<TradeRecord>): Boolean {
        val cleanTarget = MarketCatalog.cleanSymbol(symbol)
        var latestBuyEpoch = Long.MIN_VALUE
        var latestTrancheEpoch = Long.MIN_VALUE
        var foundTrancheNoTs = false
        var sawBuyBeforeTrancheInDesc = false

        for (tr in trades) {
            if (!MarketCatalog.cleanSymbol(tr.symbol).equals(cleanTarget, ignoreCase = true)) continue
            val ts = tr.createdAt?.toDate()?.time
            if (tr.action.equals("SELL", ignoreCase = true) &&
                tr.reason.contains(TRANCHE_REASON_TAG, ignoreCase = true)
            ) {
                if (ts != null) {
                    if (ts > latestTrancheEpoch) latestTrancheEpoch = ts
                } else if (!sawBuyBeforeTrancheInDesc) {
                    foundTrancheNoTs = true
                }
            } else if (tr.action.equals("BUY", ignoreCase = true)) {
                if (ts != null) {
                    if (ts > latestBuyEpoch) latestBuyEpoch = ts
                } else {
                    if (latestTrancheEpoch == Long.MIN_VALUE && !foundTrancheNoTs) {
                        sawBuyBeforeTrancheInDesc = true
                    }
                }
            }
        }
        return when {
            latestTrancheEpoch != Long.MIN_VALUE -> latestTrancheEpoch >= latestBuyEpoch
            else -> foundTrancheNoTs
        }
    }

    /**
     * Rule #8: Adaptive Volatility Trailing Stops.
     * - Respects manual user-pinned positions (isUserManualOnly or customTrailingStopPct > 0).
     * - Never loosens an already-breached stop (currentPrice <= existing trigger).
     * - During high-beta breakouts near cost basis (< +2.5% gain & unratcheted), widens the
     *   trailing buffer slightly (+20% to +30%, capped at 3.8%-4.5% stocks / 5.5%-6.5% crypto)
     *   so normal chop does not trigger premature shakeouts.
     * - Once unrealized gains clear +3%, +6%, and +12%, ratchets the trailing stop progressively
     *   tighter and enforces a strictly non-decreasing profit-lock trigger above entry basis.
     */
    fun evaluateAdaptiveTrailingStop(
        pos: PortfolioPosition,
        currentPriceUsd: Double,
        quote: MarketQuoteSummary?,
        account: UserAccount,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AdaptiveTrailingStopDecision {
        if (pos.quantity <= 0.0 || !pos.trailingArmed || pos.trailingPct <= 0.0 || currentPriceUsd <= 0.0) {
            return AdaptiveTrailingStopDecision(
                isActive = false,
                regime = AdaptiveTrailRegime.BASELINE,
                baseTrailPct = pos.trailingPct,
                effectiveTrailPct = pos.trailingPct,
                newHwmUsd = pos.trailingHwmUsd,
                newTriggerUsd = pos.trailingTriggerUsd,
                shouldTriggerSell = false,
                didUpdateFields = false
            )
        }

        val entry = pos.entryPriceUsd
        val pnlPct = if (entry > 0.0) ((currentPriceUsd - entry) / entry) * 100.0 else 0.0
        val prevHwm = pos.trailingHwmUsd.takeIf { it > 0.0 } ?: currentPriceUsd
        val prevTrigger = pos.trailingTriggerUsd
        val basePct = if (pos.customTrailingStopPct > 0.0) {
            pos.customTrailingStopPct
        } else if (account.trailingStopPct > 0.0) {
            account.trailingStopPct
        } else {
            pos.trailingPct
        }.coerceIn(0.5, 35.0)

        // Safety invariant: never widen out of a stop that has already been breached on this tick.
        if (prevTrigger > 0.0 && currentPriceUsd <= prevTrigger) {
            val trigReason = "Trailing Stop Triggered (-${"%.2f".format(Locale.US, pos.trailingPct)}% from HWM ${FormatUtils.formatPriceUsd(prevHwm)})"
            return AdaptiveTrailingStopDecision(
                isActive = true,
                regime = AdaptiveTrailRegime.BASELINE,
                baseTrailPct = round2(basePct),
                effectiveTrailPct = round2(pos.trailingPct),
                newHwmUsd = prevHwm,
                newTriggerUsd = prevTrigger,
                shouldTriggerSell = true,
                didUpdateFields = false,
                pnlPct = round2(pnlPct),
                reason = trigReason
            )
        }

        // Manual / custom-pinned stops keep fixed trailing percentage with standard HWM ratchet.
        if (pos.isUserManualOnly || pos.customTrailingStopPct > 0.0) {
            val fixedPct = pos.customTrailingStopPct.takeIf { it > 0.0 } ?: pos.trailingPct
            val hwm = max(prevHwm, currentPriceUsd)
            val rawTrigger = hwm * (1.0 - (fixedPct / 100.0))
            val trigger = if (prevTrigger > 0.0) max(prevTrigger, rawTrigger) else rawTrigger
            val changed = abs(hwm - pos.trailingHwmUsd) > 1e-6 || abs(trigger - pos.trailingTriggerUsd) > 1e-6
            val hit = trigger > 0.0 && currentPriceUsd <= trigger
            return AdaptiveTrailingStopDecision(
                isActive = true,
                regime = AdaptiveTrailRegime.MANUAL_FIXED,
                baseTrailPct = round2(fixedPct),
                effectiveTrailPct = round2(fixedPct),
                newHwmUsd = hwm,
                newTriggerUsd = trigger,
                shouldTriggerSell = hit,
                didUpdateFields = changed,
                pnlPct = round2(pnlPct),
                reason = if (hit) "Trailing Stop Triggered (-${"%.2f".format(Locale.US, fixedPct)}% from HWM ${FormatUtils.formatPriceUsd(hwm)})" else ""
            )
        }

        val isCrypto = MarketCatalog.isCryptoSymbol(pos.symbol)
        val realizedVolPct = computeRecentBarVolatilityPct(quote?.minuteSeries.orEmpty())
        val isExtremeVol = (quote != null && (abs(quote.change24hPct) >= (if (isCrypto) 10.0 else 6.5) || quote.volumeRatio >= 2.4)) ||
            realizedVolPct >= (if (isCrypto) 1.50 else 0.95)
        val isHighBetaBreakout = (quote != null && (abs(quote.change24hPct) >= (if (isCrypto) 5.0 else 3.5) || quote.volumeRatio >= 1.65)) ||
            realizedVolPct >= (if (isCrypto) 0.85 else 0.55)

        val hwm = max(prevHwm, currentPriceUsd)
        val hwmGainPct = if (entry > 0.0) ((hwm - entry) / entry) * 100.0 else pnlPct
        val effectiveGainPct = max(pnlPct, hwmGainPct)
        val alreadyLockedAboveCost = entry > 0.0 && prevTrigger >= (entry * 1.001)

        var regime = AdaptiveTrailRegime.BASELINE
        var minProfitLockTrigger = 0.0
        var candidatePct = when {
            effectiveGainPct >= 12.0 -> {
                regime = AdaptiveTrailRegime.PROFIT_RATCHET
                if (entry > 0.0) minProfitLockTrigger = entry * 1.075
                val floorPct = if (isCrypto) 1.10 else 0.80
                min(basePct, max(floorPct, basePct * 0.55))
            }
            effectiveGainPct >= 6.0 -> {
                regime = AdaptiveTrailRegime.PROFIT_RATCHET
                if (entry > 0.0) minProfitLockTrigger = entry * 1.032
                val floorPct = if (isCrypto) 1.25 else 0.95
                min(basePct, max(floorPct, basePct * 0.72))
            }
            effectiveGainPct >= 3.0 -> {
                regime = AdaptiveTrailRegime.PROFIT_RATCHET
                if (entry > 0.0) minProfitLockTrigger = entry * 1.004
                val floorPct = if (isCrypto) 1.35 else 1.00
                min(basePct, max(floorPct, basePct * 0.85))
            }
            !alreadyLockedAboveCost && effectiveGainPct < 2.5 && isExtremeVol -> {
                regime = AdaptiveTrailRegime.VOLATILITY_WIDENED
                val maxCap = if (isCrypto) 6.5 else 4.5
                min(maxCap, max(basePct, basePct * 1.30))
            }
            !alreadyLockedAboveCost && effectiveGainPct < 2.5 && isHighBetaBreakout -> {
                regime = AdaptiveTrailRegime.VOLATILITY_WIDENED
                val maxCap = if (isCrypto) 5.5 else 3.8
                min(maxCap, max(basePct, basePct * 1.20))
            }
            else -> basePct
        }

        // Preserve any prior runner ratchet tighter than basePct once already tightened in profit.
        if (regime == AdaptiveTrailRegime.PROFIT_RATCHET && pos.trailingPct > 0.0 && pos.trailingPct < basePct) {
            candidatePct = min(candidatePct, pos.trailingPct)
        } else if (regime == AdaptiveTrailRegime.BASELINE && pos.trailingPct > 0.0 && pos.trailingPct < basePct && alreadyLockedAboveCost) {
            candidatePct = pos.trailingPct
            regime = AdaptiveTrailRegime.PROFIT_RATCHET
        }

        // Event Risk Shield tightening: protect gains heading into Earnings or FOMC announcements.
        val eventRisk = evaluateEventRisk(pos.symbol, quote, nowEpochMs)
        var tightenedForEvent = false
        if (eventRisk.shouldTightenTrailingStop && candidatePct > eventRisk.maxRecommendedTrailPct) {
            candidatePct = eventRisk.maxRecommendedTrailPct
            regime = AdaptiveTrailRegime.PROFIT_RATCHET
            tightenedForEvent = true
        }

        val finalTrailPct = round2(candidatePct.coerceIn(0.5, 35.0))
        val rawTrigger = hwm * (1.0 - (finalTrailPct / 100.0))
        val flooredTrigger = max(rawTrigger, minProfitLockTrigger)
        // Monotonic profit lock: once in profit or already locked above cost, never move trigger downward.
        val newTrigger = if ((effectiveGainPct >= 2.5 || alreadyLockedAboveCost || tightenedForEvent) && prevTrigger > 0.0) {
            max(prevTrigger, flooredTrigger)
        } else {
            flooredTrigger
        }

        val didUpdate = abs(finalTrailPct - pos.trailingPct) >= 0.02 ||
            abs(hwm - pos.trailingHwmUsd) > 1e-6 ||
            abs(newTrigger - pos.trailingTriggerUsd) > 1e-6
        val hit = newTrigger > 0.0 && currentPriceUsd <= newTrigger

        val reason = when {
            hit -> "[PROMETHEUS ADAPTIVE TRAIL ${regime.label}] Trailing Stop triggered (-${"%.2f".format(Locale.US, finalTrailPct)}% from HWM ${FormatUtils.formatPriceUsd(hwm)})"
            tightenedForEvent ->
                "[EVENT SHIELD TIGHTENED] ${eventRisk.regime.label}: trail capped at -${"%.2f".format(Locale.US, finalTrailPct)}%"
            regime == AdaptiveTrailRegime.VOLATILITY_WIDENED ->
                "Breakout chop buffer active (-${"%.2f".format(Locale.US, finalTrailPct)}% vs ${"%.2f".format(Locale.US, basePct)}% base)"
            regime == AdaptiveTrailRegime.PROFIT_RATCHET ->
                "Profit ratchet tightened to -${"%.2f".format(Locale.US, finalTrailPct)}% at ${"%+.1f".format(Locale.US, effectiveGainPct)}% peak"
            else -> "Baseline trail -${"%.2f".format(Locale.US, finalTrailPct)}%"
        }

        return AdaptiveTrailingStopDecision(
            isActive = true,
            regime = regime,
            baseTrailPct = round2(basePct),
            effectiveTrailPct = finalTrailPct,
            newHwmUsd = hwm,
            newTriggerUsd = newTrigger,
            shouldTriggerSell = hit,
            didUpdateFields = didUpdate,
            realizedBarVolPct = round2(realizedVolPct),
            pnlPct = round2(pnlPct),
            reason = reason
        )
    }

    private fun computeRecentBarVolatilityPct(prices: List<Double>): Double {
        if (prices.size < 8) return 0.0
        val start = max(1, prices.size - 16)
        var absRetSum = 0.0
        var count = 0
        for (i in start until prices.size) {
            val prev = prices[i - 1]
            val cur = prices[i]
            if (prev > 0.0 && cur > 0.0) {
                absRetSum += abs((cur - prev) / prev) * 100.0
                count++
            }
        }
        return if (count > 0) absRetSum / count else 0.0
    }

    /**
     * Rule #9: Anti-Whipsaw Post-Loss Cooldown.
     * Prevents immediate revenge re-entries on the same ticker after a losing exit:
     * - 1 recent losing exit -> 20 minute cooldown
     * - 2+ consecutive losing exits -> 45 minute cooldown
     */
    fun evaluateSymbolLossCooldown(
        symbol: String,
        trades: List<TradeRecord>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): LossCooldownEvaluation {
        val clean = MarketCatalog.cleanSymbol(symbol)
        if (clean.isBlank() || trades.isEmpty()) {
            return LossCooldownEvaluation(clean, isBlocked = false, consecutiveLosses = 0, remainingMinutes = 0, cooldownWindowMinutes = 0)
        }

        var symbolSells: MutableList<TradeRecord>? = null
        for (tr in trades) {
            if (tr.createdAt != null &&
                tr.action.equals("SELL", ignoreCase = true) &&
                MarketCatalog.cleanSymbol(tr.symbol).equals(clean, ignoreCase = true)
            ) {
                val list = symbolSells ?: ArrayList<TradeRecord>(4).also { symbolSells = it }
                list.add(tr)
            }
        }
        val sells = symbolSells
        if (sells == null || sells.isEmpty()) {
            return LossCooldownEvaluation(clean, isBlocked = false, consecutiveLosses = 0, remainingMinutes = 0, cooldownWindowMinutes = 0)
        }
        if (sells.size > 1) {
            sells.sortWith { a, b ->
                val secCmp = b.createdAt!!.seconds.compareTo(a.createdAt!!.seconds)
                if (secCmp != 0) secCmp else b.createdAt.nanoseconds.compareTo(a.createdAt.nanoseconds)
            }
        }

        var consecutiveLosses = 0
        var latestLossMs = 0L
        for (sell in sells) {
            val isLossExit = sell.realizedPnlUsd < -1e-6 ||
                ((sell.orderType.equals("STOP_LOSS", ignoreCase = true) ||
                    sell.orderType.equals("TRAILING_STOP", ignoreCase = true)) && sell.realizedPnlUsd <= 0.0)
            if (!isLossExit) break
            if (consecutiveLosses == 0) {
                val ts = sell.createdAt!!
                latestLossMs = ts.seconds * 1000L + (ts.nanoseconds / 1_000_000L)
            }
            consecutiveLosses++
        }

        if (consecutiveLosses == 0 || latestLossMs <= 0L) {
            return LossCooldownEvaluation(clean, isBlocked = false, consecutiveLosses = 0, remainingMinutes = 0, cooldownWindowMinutes = 0)
        }

        val windowMinutes = if (consecutiveLosses >= 2) MULTI_LOSS_COOLDOWN_MINUTES else SINGLE_LOSS_COOLDOWN_MINUTES
        val windowMs = windowMinutes * 60_000L
        val elapsedMs = nowEpochMs - latestLossMs
        if (elapsedMs !in 0L until windowMs) {
            return LossCooldownEvaluation(clean, isBlocked = false, consecutiveLosses = consecutiveLosses, remainingMinutes = 0, cooldownWindowMinutes = windowMinutes)
        }

        val remainingMins = ((windowMs - elapsedMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val reason = "Anti-Whipsaw Cooldown ($clean): $consecutiveLosses recent losing exit(s) — pausing autonomous buys for ${remainingMins}m/${windowMinutes}m."
        return LossCooldownEvaluation(
            symbol = clean,
            isBlocked = true,
            consecutiveLosses = consecutiveLosses,
            remainingMinutes = remainingMins,
            cooldownWindowMinutes = windowMinutes,
            reason = reason
        )
    }

    /**
     * Rule #10: 5m + VWAP Institutional Confirmation Gate.
     * Aligns 1m execution signals with higher-timeframe 5-minute trend slope and 24h institutional VWAP:
     * - Neutral when neither 5m bars nor VWAP are populated.
     * - Blocks autonomous entries fighting both negative 5m slope AND below-VWAP distribution.
     * - Throttles size to 65% on mixed/counter-VWAP setups.
     */
    fun evaluateMtfVwapGate(
        symbol: String,
        quote: MarketQuoteSummary?
    ): MtfVwapGateEvaluation {
        val clean = MarketCatalog.cleanSymbol(symbol)
        if (quote == null || quote.priceUsd <= 0.0) {
            return MtfVwapGateEvaluation(clean, MtfVwapRegime.NEUTRAL, sizingMultiplier = 1.0, shouldBlockAutonomousBuy = false)
        }

        val hasVwap = quote.vwap24hUsd > 0.0
        val vwapDiffPct = if (hasVwap) ((quote.priceUsd - quote.vwap24hUsd) / quote.vwap24hUsd) * 100.0 else 0.0

        val bars = quote.fiveMinBars
        val has5m = bars.size >= 4
        val fiveMinSlopePct = if (has5m) {
            val wStart = bars.size - min(8, bars.size)
            val startPx = bars[wStart].second
            val endPx = bars[bars.size - 1].second
            if (startPx > 0.0) ((endPx - startPx) / startPx) * 100.0 else 0.0
        } else {
            0.0
        }

        if (!hasVwap && !has5m) {
            return MtfVwapGateEvaluation(clean, MtfVwapRegime.NEUTRAL, sizingMultiplier = 1.0, shouldBlockAutonomousBuy = false)
        }

        val aboveOrAtVwap = vwapDiffPct >= -0.05
        val deepBelowVwap = vwapDiffPct <= -0.40
        val fiveMinConstructive = fiveMinSlopePct >= -0.05
        val fiveMinBearish = fiveMinSlopePct <= -0.25

        return when {
            hasVwap && has5m && deepBelowVwap && fiveMinBearish -> {
                MtfVwapGateEvaluation(
                    symbol = clean,
                    regime = MtfVwapRegime.COUNTER_TREND_BLOCKED,
                    sizingMultiplier = 0.0,
                    shouldBlockAutonomousBuy = true,
                    vwapDiffPct = round2(vwapDiffPct),
                    fiveMinSlopePct = round2(fiveMinSlopePct),
                    reason = "5m + VWAP Gate blocked $clean BUY: trading ${"%.2f".format(Locale.US, vwapDiffPct)}% below 24h VWAP with ${"%.2f".format(Locale.US, fiveMinSlopePct)}% 5m downtrend."
                )
            }
            (hasVwap && !aboveOrAtVwap && fiveMinBearish) ||
                (has5m && !hasVwap && fiveMinSlopePct <= -0.45) ||
                (hasVwap && !has5m && vwapDiffPct <= -1.10) -> {
                MtfVwapGateEvaluation(
                    symbol = clean,
                    regime = MtfVwapRegime.CONFLICT_THROTTLED,
                    sizingMultiplier = 0.65,
                    shouldBlockAutonomousBuy = false,
                    vwapDiffPct = round2(vwapDiffPct),
                    fiveMinSlopePct = round2(fiveMinSlopePct),
                    reason = "5m + VWAP Conflict ($clean): cutting size to 65% into overhead resistance (VWAP ${"%+.2f".format(Locale.US, vwapDiffPct)}%, 5m ${"%+.2f".format(Locale.US, fiveMinSlopePct)}%)."
                )
            }
            (!hasVwap || aboveOrAtVwap) && (!has5m || fiveMinConstructive) &&
                ((hasVwap && vwapDiffPct >= 0.04) || (has5m && fiveMinSlopePct >= 0.06)) -> {
                MtfVwapGateEvaluation(
                    symbol = clean,
                    regime = MtfVwapRegime.CONFIRMED,
                    sizingMultiplier = 1.0,
                    shouldBlockAutonomousBuy = false,
                    vwapDiffPct = round2(vwapDiffPct),
                    fiveMinSlopePct = round2(fiveMinSlopePct),
                    reason = "5m + VWAP Confirmed ($clean): price ${"%+.2f".format(Locale.US, vwapDiffPct)}% vs VWAP, 5m slope ${"%+.2f".format(Locale.US, fiveMinSlopePct)}%."
                )
            }
            else -> {
                MtfVwapGateEvaluation(
                    symbol = clean,
                    regime = MtfVwapRegime.NEUTRAL,
                    sizingMultiplier = 1.0,
                    shouldBlockAutonomousBuy = false,
                    vwapDiffPct = round2(vwapDiffPct),
                    fiveMinSlopePct = round2(fiveMinSlopePct)
                )
            }
        }
    }

    fun resolveSectorCategory(symbol: String, pos: PortfolioPosition? = null): String {
        val raw = pos?.category?.takeIf { it.isNotBlank() } ?: MarketCatalog.findAsset(symbol).category
        return raw.uppercase(Locale.US).trim().ifBlank { "OTHER" }
    }

    fun computeSectorUsdMap(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>
    ): Map<String, Double> {
        val sectorUsdMap = HashMap<String, Double>()
        for (p in positions) {
            if (p.quantity <= 0.0) continue
            val sector = resolveSectorCategory(p.symbol, p)
            val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
            sectorUsdMap[sector] = (sectorUsdMap[sector] ?: 0.0) + max(0.0, p.quantity * px)
        }
        return sectorUsdMap
    }

    /**
     * Cross-Market Kraken + Alpaca Synergy Evaluator:
     * During Regular / Bell / Extended equity sessions both markets compete on EV.
     * Overnight and on weekends (MARKET_CLOSED), pivots idle autonomous focus into 24/7 Kraken setups.
     */
    fun evaluateCrossMarketSynergy(
        nowEpochMs: Long = System.currentTimeMillis(),
        clockOverride: AlpacaMarketClock? = AlpacaBrokerClient.lastClockFlow.value
    ): CrossMarketSynergyPosture {
        val regime = StockExecutionSessionRouter.resolveSessionRegime(
            epochMs = nowEpochMs,
            clockOverride = clockOverride
        )
        val stockTradable = regime.isOrderWindowOpen
        val overnightCrypto = !stockTradable
        val postureLabel = when {
            overnightCrypto -> "24/7 KRAKEN OVERNIGHT"
            regime == StockSessionRegime.PRE_MARKET || regime == StockSessionRegime.AFTER_HOURS ->
                "EXTENDED + 24/7 KRAKEN"
            else -> "DUAL VENUE EV TOURNAMENT"
        }
        val summary = if (overnightCrypto) {
            "US stock exchanges closed — Prometheus rotated idle focus into 24/7 Kraken crypto setups."
        } else {
            "${regime.displayTitle} — Kraken crypto & Alpaca US equities competing dynamically on net EV."
        }
        return CrossMarketSynergyPosture(
            stockSessionRegime = regime,
            isStockSessionTradable = stockTradable,
            isOvernightCryptoPivot = overnightCrypto,
            postureLabel = postureLabel,
            summary = summary
        )
    }

    /**
     * Checks scheduled Federal Reserve FOMC decision windows (+/- 24h before, +4h after 14:00 ET).
     */
    fun evaluateFomcWindow(nowEpochMs: Long = System.currentTimeMillis()): FomcWindowStatus {
        var bestUpcomingLabel = "Scheduled FOMC"
        var bestUpcomingHours = Double.MAX_VALUE
        for (decision in fomcDecisions) {
            val diffHours = (decision.epochMs - nowEpochMs) / 3_600_000.0
            if (diffHours in -4.0..24.0) {
                return FomcWindowStatus(
                    isWindowActive = true,
                    activeDecisionLabel = decision.label,
                    nextDecisionLabel = decision.label,
                    hoursUntilDecision = round2(diffHours)
                )
            }
            if (diffHours > 0.0 && diffHours < bestUpcomingHours) {
                bestUpcomingHours = diffHours
                bestUpcomingLabel = "${decision.label} (${max(1, (diffHours / 24.0).roundToInt())}d)"
            }
        }
        return FomcWindowStatus(
            isWindowActive = false,
            activeDecisionLabel = "",
            nextDecisionLabel = bestUpcomingLabel,
            hoursUntilDecision = if (bestUpcomingHours < Double.MAX_VALUE) round2(bestUpcomingHours) else -1.0
        )
    }

    /**
     * Rule #13: Pre-Earnings & Macro Event Risk Shield.
     * - Detects individual equity earnings within [-6h, +48h] (or live earnings headline catalyst) and FOMC windows.
     * - Halves autonomous buy sizes (0.50x) inside active binary event windows.
     * - Blocks fresh autonomous equity buys inside 24h before earnings OR high-spread spikes inside FOMC.
     * - Tightens non-manual trailing stops across open positions to lock gains before announcement gaps.
     */
    fun evaluateEventRisk(
        symbol: String,
        quote: MarketQuoteSummary?,
        nowEpochMs: Long = System.currentTimeMillis(),
        fomcOverride: FomcWindowStatus? = null
    ): EventRiskEvaluation {
        val clean = MarketCatalog.cleanSymbol(symbol)
        val isCrypto = MarketCatalog.isCryptoSymbol(clean)
        val fomc = fomcOverride ?: evaluateFomcWindow(nowEpochMs)
        val fomcActive = fomc.isWindowActive

        val earnHours = if (!isCrypto && quote != null && quote.nextEarningsEpochMs > 0L) {
            (quote.nextEarningsEpochMs - nowEpochMs) / 3_600_000.0
        } else {
            Double.MAX_VALUE
        }
        val earningsImminent = !isCrypto && (
            (earnHours in -6.0..48.0) || (quote?.hasImminentEventHeadline == true)
        )
        val earningsWithin24h = !isCrypto && (earnHours in 0.0..24.0)

        val regime = when {
            earningsImminent && fomcActive -> EventRiskRegime.DUAL_EVENT_SHIELD
            earningsImminent -> EventRiskRegime.PRE_EARNINGS_SHIELD
            fomcActive -> EventRiskRegime.FOMC_MACRO_SHIELD
            else -> EventRiskRegime.NONE
        }
        if (regime == EventRiskRegime.NONE) {
            return EventRiskEvaluation(
                symbol = clean,
                regime = EventRiskRegime.NONE,
                sizingMultiplier = 1.0,
                shouldBlockAutonomousBuy = false,
                shouldTightenTrailingStop = false
            )
        }

        val spreadHigh = (quote?.spreadPct ?: 0.0) >= 0.40
        val chaseExtended = abs(quote?.change24hPct ?: 0.0) >= 4.0
        val blockBuy = earningsWithin24h || (fomcActive && (spreadHigh || chaseExtended))
        val maxTrail = if (isCrypto) 2.25 else 1.50
        val reason = when {
            earningsWithin24h ->
                "Pre-Earnings Shield ($clean): earnings inside 24h (${"%.0f".format(Locale.US, max(0.5, earnHours))}h) — holding new autonomous entries & tightening stop <= 1.50%."
            earningsImminent ->
                "Pre-Earnings Shield ($clean): cutting autonomous size to 50% and capping trailing stop at 1.50% ahead of earnings."
            blockBuy ->
                "FOMC Event Shield ($clean): elevated spread/momentum into ${fomc.activeDecisionLabel} — holding chase buy."
            else ->
                "FOMC Event Shield (${fomc.activeDecisionLabel}): throttling autonomous $clean sizing to 50% & tightening trail <= $maxTrail%."
        }
        return EventRiskEvaluation(
            symbol = clean,
            regime = regime,
            sizingMultiplier = 0.50,
            shouldBlockAutonomousBuy = blockBuy,
            shouldTightenTrailingStop = true,
            maxRecommendedTrailPct = maxTrail,
            reason = reason
        )
    }

    private fun EventRiskEvaluation.eventRiskMultiplierApplicable(): Boolean =
        regime != EventRiskRegime.NONE && !shouldBlockAutonomousBuy

    /**
     * Rule #14: IRS 30-Day Wash-Sale & Short-Term Tax-Lot Guard.
     * - Prevents autonomous bots from repurchasing US stocks/ETFs within 30 days after a losing sale (>= $0.50 loss)
     *   or any ticker explicitly tagged [TAX-LOSS HARVEST], protecting realized tax deductions.
     */
    fun evaluateWashSaleGuard(
        symbol: String,
        trades: List<TradeRecord>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): WashSaleGuardEvaluation {
        val clean = MarketCatalog.cleanSymbol(symbol)
        if (clean.isBlank() || trades.isEmpty()) {
            return WashSaleGuardEvaluation(clean, isBlocked = false, daysElapsed = 0, remainingDays = 0, harvestedLossUsd = 0.0)
        }
        val isCrypto = MarketCatalog.isCryptoSymbol(clean)
        var latestQualifyingLossMs = Long.MIN_VALUE
        var lossAmountUsd = 0.0

        var hasExplicitHarvest = false
        for (tr in trades) {
            if (!MarketCatalog.cleanSymbol(tr.symbol).equals(clean, ignoreCase = true)) continue
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            val isExplicitHarvest = tr.reason.contains("TAX-LOSS HARVEST", ignoreCase = true) ||
                tr.reason.contains("TAX_HARVEST", ignoreCase = true)
            val isLossSell = tr.realizedPnlUsd <= -0.50
            if (!isExplicitHarvest && !isLossSell) continue

            val tsMs = tr.createdAt?.toDate()?.time
            if (tsMs == null && !isExplicitHarvest) continue
            val effectiveTs = tsMs ?: nowEpochMs
            if (effectiveTs > latestQualifyingLossMs) {
                latestQualifyingLossMs = effectiveTs
                lossAmountUsd = abs(tr.realizedPnlUsd)
                hasExplicitHarvest = isExplicitHarvest
            }
        }

        if (latestQualifyingLossMs == Long.MIN_VALUE) {
            return WashSaleGuardEvaluation(clean, isBlocked = false, daysElapsed = 0, remainingDays = 0, harvestedLossUsd = 0.0)
        }
        val elapsedMs = nowEpochMs - latestQualifyingLossMs
        if (elapsedMs !in 0L until WASH_SALE_WINDOW_MS) {
            val days = ((elapsedMs.coerceAtLeast(0L)) / 86_400_000L).toInt()
            return WashSaleGuardEvaluation(clean, isBlocked = false, daysElapsed = days, remainingDays = 0, harvestedLossUsd = lossAmountUsd)
        }

        val elapsedDays = (elapsedMs / 86_400_000L).toInt().coerceIn(0, WASH_SALE_WINDOW_DAYS - 1)
        val remainingDays = (WASH_SALE_WINDOW_DAYS - elapsedDays).coerceIn(1, WASH_SALE_WINDOW_DAYS)
        val advisoryCryptoOnly = isCrypto && !hasExplicitHarvest
        return WashSaleGuardEvaluation(
            symbol = clean,
            isBlocked = !advisoryCryptoOnly,
            daysElapsed = elapsedDays,
            remainingDays = remainingDays,
            harvestedLossUsd = round2(lossAmountUsd),
            reason = if (advisoryCryptoOnly) {
                "Crypto 30-day wash-lot advisory ($clean): prior -\$${"%.2f".format(Locale.US, lossAmountUsd)} loss (${remainingDays}d window) — execution allowed with HIFO lot tracking."
            } else {
                "IRS 30-Day Wash-Sale Shield ($clean): harvested \$${"%.2f".format(Locale.US, lossAmountUsd)} loss (${remainingDays}d left) — blocking stocks & rotating to peers."
            },
            isAdvisoryOnly = advisoryCryptoOnly
        )
    }

    /**
     * Canonical millionaire opportunity-cost ranking metric used across engines to route scarce
     * cash into highest net expected value (post-fee, post-spread) setups inside under-cap sectors.
     * Supports 24/7 Kraken overnight pivot when US stock exchanges are closed.
     */
    fun computeOpportunityRankScore(
        symbol: String,
        dl: DeepLearningTelemetry,
        quote: MarketQuoteSummary?,
        discipline: PrometheusDisciplineSnapshot? = null,
        sectorUsdMap: Map<String, Double> = emptyMap(),
        activeEquityUsd: Double = 0.0,
        pos: PortfolioPosition? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Double {
        val clean = MarketCatalog.cleanSymbol(symbol)
        if (MarketCatalog.isStablecoinSymbol(clean)) {
            return -16_000.0
        }
        val isCrypto = MarketCatalog.isCryptoSymbol(clean)
        val sector = resolveSectorCategory(clean, pos)
        val sectorAtCap = if (discipline != null) {
            sector in discipline.cappedSectors
        } else if (activeEquityUsd > 0.0) {
            ((sectorUsdMap[sector] ?: 0.0) / activeEquityUsd) >= SECTOR_CAP_RATIO - 0.001
        } else {
            false
        }
        if (sectorAtCap) return -15_000.0 + dl.netExpectedValuePct
        if (discipline != null && clean in discipline.washSaleLockedRawSymbols) {
            return -11_000.0 + dl.netExpectedValuePct
        }
        if (discipline != null && clean in discipline.cooledDownRawSymbols) {
            return -9_000.0 + dl.netExpectedValuePct
        }
        val mtfEval = evaluateMtfVwapGate(clean, quote)
        if (mtfEval.shouldBlockAutonomousBuy) {
            return -8_000.0 + dl.netExpectedValuePct
        }
        val eventEval = evaluateEventRisk(clean, quote, nowEpochMs)
        if (eventEval.shouldBlockAutonomousBuy) {
            return -7_800.0 + dl.netExpectedValuePct
        }
        val crossPosture = evaluateCrossMarketSynergy(nowEpochMs = nowEpochMs)
        if (!isCrypto && crossPosture.isOvernightCryptoPivot) {
            // US equities closed -> automatically pivot EV focus to 24/7 Kraken opportunities
            return -7_500.0 + dl.netExpectedValuePct
        }

        val symSlip = discipline?.symbolSlippageMap?.get(clean)
        val slipPen = symSlip?.let {
            val baseSlip = max(0.0, it.avgSlippageBps - 15.0) * 0.25
            val totalDrag = max(0.0, it.totalDragBps - 28.0) * 0.14
            baseSlip + totalDrag
        } ?: 0.0
        val spreadPen = (quote?.spreadPct ?: 0.0).coerceAtLeast(0.0) * 14.0
        val directionalEdge = (dl.bullishProb - dl.bearishProb) * 32.0
        val rrEdge = ((dl.rewardToRisk - 1.35) * 14.0).coerceIn(-10.0, 22.0)
        val mtfBonus = when (mtfEval.regime) {
            MtfVwapRegime.CONFIRMED -> 6.0
            MtfVwapRegime.CONFLICT_THROTTLED -> -8.0
            else -> 0.0
        }
        val overnightCryptoBonus = if (isCrypto && crossPosture.isOvernightCryptoPivot) 8.0 else 0.0
        val eventMultPen = if (eventEval.regime != EventRiskRegime.NONE) -5.0 else 0.0
        return (dl.netExpectedValuePct * 18.0) + directionalEdge + rrEdge + (dl.gainPotentialPct * 0.28) +
            mtfBonus + overnightCryptoBonus + eventMultPen - slipPen - spreadPen
    }

    /**
     * Rule #15: Cross-Asset Volatility Cap across crypto leaders (BTC/ETH/SOL) and high-beta tech equities
     * (NVDA/TSLA/AMD/META/QQQ/MSFT/AAPL). Automatically trims sizing and equity position ceilings when
     * macro turbulence spikes simultaneously across both sleeves.
     */
    fun evaluateCrossAssetVolatility(
        quotesMap: Map<String, MarketQuoteSummary>,
        openPositions: List<PortfolioPosition> = emptyList()
    ): CrossAssetVolatilityAssessment {
        fun quoteVolPct(q: MarketQuoteSummary): Double {
            val absChg = abs(q.change24hPct)
            val rangePct = if (q.dayLowUsd > 0.0 && q.dayHighUsd > q.dayLowUsd && q.priceUsd > 0.0) {
                ((q.dayHighUsd - q.dayLowUsd) / q.priceUsd) * 100.0
            } else {
                0.0
            }
            val barVolPct = if (q.minuteSeries.size >= 8) {
                val rets = computeReturns(q.minuteSeries, 24)
                if (rets.size >= 4) {
                    val mean = rets.average()
                    val variance = rets.sumOf { (it - mean) * (it - mean) } / rets.size
                    (sqrt(variance) * sqrt(45.0) * 100.0).coerceIn(0.0, 14.0)
                } else {
                    0.0
                }
            } else {
                0.0
            }
            return max(absChg, max(rangePct * 0.85, barVolPct))
        }

        val cryptoBellwethers = listOf("BTC", "ETH", "SOL")
        val techBellwethers = listOf("NVDA", "TSLA", "AMD", "META", "QQQ", "PLTR", "MSFT", "AAPL")

        val cryptoSamples = mutableListOf<Double>()
        for (sym in cryptoBellwethers) {
            MarketCatalog.resolveQuote(quotesMap, sym)?.let { cryptoSamples.add(quoteVolPct(it)) }
        }
        if (cryptoSamples.isEmpty()) {
            for (p in openPositions) {
                if (!MarketCatalog.isCryptoSymbol(p.symbol) || MarketCatalog.isCryptoDollarSymbol(p.symbol)) continue
                MarketCatalog.resolveQuote(quotesMap, p.symbol)?.let { cryptoSamples.add(quoteVolPct(it)) }
            }
        }

        val techSamples = mutableListOf<Double>()
        for (sym in techBellwethers) {
            MarketCatalog.resolveQuote(quotesMap, sym)?.let { techSamples.add(quoteVolPct(it)) }
        }
        if (techSamples.isEmpty()) {
            for (p in openPositions) {
                if (MarketCatalog.isCryptoSymbol(p.symbol)) continue
                MarketCatalog.resolveQuote(quotesMap, p.symbol)?.let { techSamples.add(quoteVolPct(it)) }
            }
        }

        val cryptoVol = if (cryptoSamples.isNotEmpty()) cryptoSamples.average() else 0.0
        val techVol = if (techSamples.isNotEmpty()) techSamples.average() else 0.0
        val blendedVol = when {
            cryptoSamples.isNotEmpty() && techSamples.isNotEmpty() -> (cryptoVol * 0.50) + (techVol * 0.50)
            cryptoSamples.isNotEmpty() -> cryptoVol
            techSamples.isNotEmpty() -> techVol
            else -> 0.0
        }
        val dualSpike = cryptoSamples.isNotEmpty() && techSamples.isNotEmpty() &&
            cryptoVol >= 4.2 && techVol >= 3.2

        val (regime, capMult, eqCapPct, reason) = when {
            blendedVol >= 5.2 || (cryptoVol >= 5.5 && techVol >= 4.0) -> Quad(
                CrossAssetVolRegime.MACRO_SHOCK,
                0.65,
                10.0,
                "Macro Vol Shock (${"%.1f".format(Locale.US, blendedVol)}% blended vol: Crypto ${"%.1f".format(Locale.US, cryptoVol)}% / Tech ${"%.1f".format(Locale.US, techVol)}%): trimming autonomous entries 0.65x & capping position <= 10% equity."
            )
            blendedVol >= 3.6 || dualSpike -> Quad(
                CrossAssetVolRegime.ELEVATED,
                0.80,
                15.0,
                "Elevated Cross-Asset Volatility (${"%.1f".format(Locale.US, blendedVol)}% blended vol): dampening autonomous entries 0.80x & capping position <= 15% equity."
            )
            else -> Quad(
                CrossAssetVolRegime.CALM,
                1.00,
                22.0,
                "Cross-asset volatility calm (${"%.1f".format(Locale.US, blendedVol)}% blended) — standard 22% position ceiling active."
            )
        }
        return CrossAssetVolatilityAssessment(
            regime = regime,
            cryptoVolIndexPct = round2(cryptoVol),
            highBetaTechVolIndexPct = round2(techVol),
            blendedCrossVolPct = round2(blendedVol),
            volCapMultiplier = capMult,
            maxPositionCapPctOfEquity = eqCapPct,
            reason = reason
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    /**
     * Rule #15b: Kelly-Scaled Position Sizing (Half-Kelly in constructive regimes; Quarter-Kelly Shield
     * during macro vol shocks or calm recalibration drawdowns).
     */
    fun evaluateStrategyKellySizing(
        trades: List<TradeRecord>,
        selfChallenge: PrometheusSelfChallengeState,
        crossVol: CrossAssetVolatilityAssessment,
        dlWinProbOverride: Double? = null,
        dlRewardToRiskOverride: Double? = null
    ): KellySizingEvaluation {
        var closed = 0
        var wins = 0
        var winSum = 0.0
        var lossSum = 0.0
        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            closed++
            if (tr.realizedPnlUsd >= 0.0) {
                wins++
                winSum += tr.realizedPnlUsd
            } else {
                lossSum += abs(tr.realizedPnlUsd)
            }
        }

        val useQuarterShield = selfChallenge.spreadTighteningActive || crossVol.regime == CrossAssetVolRegime.MACRO_SHOCK
        val kellyFraction = if (useQuarterShield) 0.25 else 0.50

        if (closed < 3 && dlWinProbOverride == null) {
            val defaultWinPct = 55.0
            val defaultRr = 1.60
            val p = defaultWinPct / 100.0
            val rawKelly = ((p - (1.0 - p) / defaultRr) * 100.0).coerceIn(0.0, 55.0)
            val fracPct = rawKelly * kellyFraction
            val mult = if (useQuarterShield) 0.72 else 0.95
            val modeName = if (useQuarterShield) "QUARTER-KELLY SHIELD" else "HALF-KELLY (WARMUP)"
            val capPct = if (useQuarterShield) min(crossVol.maxPositionCapPctOfEquity, 12.0) else crossVol.maxPositionCapPctOfEquity
            return KellySizingEvaluation(
                fractionMode = modeName,
                winRateUsedPct = defaultWinPct,
                rewardToRiskUsed = defaultRr,
                rawKellyPct = round2(rawKelly),
                fractionalKellyPct = round2(fracPct),
                sizingMultiplier = mult,
                maxPositionCapPctOfEquity = capPct
            )
        }

        val winProb = when {
            closed >= 3 -> ((wins.toDouble() / closed.toDouble()).coerceIn(0.20, 0.88))
            dlWinProbOverride != null -> dlWinProbOverride.coerceIn(0.25, 0.85)
            else -> 0.55
        }
        val avgWin = if (wins > 0) winSum / wins else 0.0
        val losses = closed - wins
        val avgLoss = if (losses > 0) lossSum / losses else 0.0
        val rrRatio = when {
            dlRewardToRiskOverride != null -> dlRewardToRiskOverride.coerceIn(0.50, 4.50)
            avgWin > 0.0 && avgLoss > 0.0 -> (avgWin / avgLoss).coerceIn(0.50, 4.50)
            avgWin > 0.0 && avgLoss == 0.0 -> 2.20
            else -> 1.50
        }
        val rawKellyRatio = (winProb - ((1.0 - winProb) / rrRatio)).coerceIn(0.0, 0.55)
        val rawKellyPct = rawKellyRatio * 100.0
        val fractionalPct = rawKellyPct * kellyFraction

        val sizingMult = when {
            rawKellyPct <= 0.5 -> 0.60
            useQuarterShield -> (0.55 + (fractionalPct / 24.0)).coerceIn(0.60, 0.85)
            else -> (fractionalPct / 12.0).coerceIn(0.65, 1.15)
        }
        val modeLabel = if (useQuarterShield) "QUARTER-KELLY SHIELD" else "HALF-KELLY"
        val effectiveCapPct = if (useQuarterShield) {
            min(crossVol.maxPositionCapPctOfEquity, 12.0)
        } else {
            min(crossVol.maxPositionCapPctOfEquity, max(10.0, fractionalPct.coerceAtLeast(10.0)))
        }

        return KellySizingEvaluation(
            fractionMode = modeLabel,
            winRateUsedPct = round2(winProb * 100.0),
            rewardToRiskUsed = round2(rrRatio),
            rawKellyPct = round2(rawKellyPct),
            fractionalKellyPct = round2(fractionalPct),
            sizingMultiplier = round3(sizingMult),
            maxPositionCapPctOfEquity = round2(effectiveCapPct)
        )
    }

    private fun buildSymbolSlippageScores(
        trades: List<TradeRecord>,
        brokerAudit: BrokerExecutionAuditSummary = SlippageAndAuditTracker.computeBrokerExecutionAudit(trades)
    ): Map<String, SymbolSlippageScore> {
        class SlipAccum(var count: Int = 0, var sumBps: Double = 0.0)
        val grouped = HashMap<String, SlipAccum>(16)
        for (tr in trades) {
            if (tr.expectedPriceUsd <= 0.0 || tr.priceUsd <= 0.0) continue
            val clean = MarketCatalog.cleanSymbol(tr.symbol)
            val acc = grouped.getOrPut(clean) { SlipAccum() }
            acc.count++
            acc.sumBps += tr.slippagePct * 100.0
        }
        val out = HashMap<String, SymbolSlippageScore>(max(8, grouped.size))

        // Seed from broker fee + slippage attribution audit first so chronic fee+spread drag pairs are penalized too
        for (row in brokerAudit.worstPairs) {
            out[row.symbol] = SymbolSlippageScore(
                symbol = row.symbol,
                fillCount = row.fillCount,
                avgSlippageBps = row.avgSlippageBps,
                sizingMultiplier = row.sizingMultiplier,
                recommendLimitRouting = row.recommendLimitRouting,
                avgFeeBps = row.avgFeeBps,
                totalDragBps = row.totalDragBps,
                brokerLabel = row.broker.displayLabel,
                penaltyReason = row.penaltyReason
            )
        }

        // Also cover any pairs beyond top 5 in brokerAudit
        for ((sym, acc) in grouped) {
            val avgBps = if (acc.count > 0) acc.sumBps / acc.count else 0.0
            val (mult, useLimit) = when {
                acc.count >= 2 && avgBps > 65.0 -> 0.55 to true
                acc.count >= 2 && avgBps > 40.0 -> 0.70 to true
                acc.count >= 2 && avgBps > 22.0 -> 0.85 to false
                else -> 1.0 to false
            }
            val existing = out[sym]
            if (existing == null || mult < existing.sizingMultiplier) {
                out[sym] = SymbolSlippageScore(
                    symbol = sym,
                    fillCount = max(acc.count, existing?.fillCount ?: 0),
                    avgSlippageBps = round2(avgBps),
                    sizingMultiplier = min(mult, existing?.sizingMultiplier ?: 1.0),
                    recommendLimitRouting = useLimit || (existing?.recommendLimitRouting == true),
                    avgFeeBps = existing?.avgFeeBps ?: 0.0,
                    totalDragBps = max(round2(avgBps), existing?.totalDragBps ?: round2(avgBps)),
                    brokerLabel = existing?.brokerLabel ?: "",
                    penaltyReason = existing?.penaltyReason ?: ""
                )
            }
        }
        return out
    }

    private data class CorrMetrics(
        val avgCorrelation: Double,
        val clusterExposurePct: Double,
        val multiplier: Double,
        val regimeLabel: String
    )

    private fun evaluatePortfolioCorrelation(
        openPositions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        account: UserAccount
    ): CorrMetrics {
        if (openPositions.size < 2) {
            return CorrMetrics(
                avgCorrelation = 0.0,
                clusterExposurePct = 0.0,
                multiplier = 1.0,
                regimeLabel = "DIVERSIFIED / LOW CLUSTER"
            )
        }

        val capped = openPositions.take(8)
        val totalHoldingsUsd = capped
            .filter { !MarketCatalog.isCryptoDollarSymbol(it.symbol) }
            .sumOf { p ->
                val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
                max(0.0, p.quantity * px)
            }
        val totalEquity = max(1.0, totalHoldingsUsd + BotAccountLedger.totalTradableUsdIncludingBots(account, openPositions, quotesMap))

        val returnSeries = HashMap<String, DoubleArray>(capped.size)
        for (p in capped) {
            val q = MarketCatalog.resolveQuote(quotesMap, p.symbol) ?: continue
            val pts = q.minuteSeries
            if (pts.size >= MIN_CORR_SAMPLES) {
                returnSeries[p.symbol] = computeReturns(pts, 36)
            }
        }

        if (returnSeries.size < 2) {
            // Structural fallback by same asset-class clustering if live 1m series aren't populated yet
            val cryptoWeightPct = (capped.filter { MarketCatalog.isCryptoSymbol(it.symbol) }.sumOf { p ->
                max(0.0, p.quantity * MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd))
            } / totalEquity) * 100.0
            val mult = if (cryptoWeightPct >= 55.0) 0.85 else 1.0
            val regime = if (cryptoWeightPct >= 55.0) "CRYPTO CLUSTERED" else "BALANCED MIX"
            return CorrMetrics(0.0, cryptoWeightPct, mult, regime)
        }

        val syms = returnSeries.keys.toList()
        var corrSum = 0.0
        var pairCount = 0
        val highCorrSyms = HashSet<String>()
        for (i in syms.indices) {
            for (j in (i + 1) until syms.size) {
                val c = pearsonCorrelation(returnSeries.getValue(syms[i]), returnSeries.getValue(syms[j]))
                corrSum += c
                pairCount++
                if (c >= 0.72) {
                    highCorrSyms.add(syms[i])
                    highCorrSyms.add(syms[j])
                }
            }
        }
        val avgCorr = if (pairCount > 0) corrSum / pairCount else 0.0
        val clusteredUsd = capped.filter { it.symbol in highCorrSyms }.sumOf { p ->
            max(0.0, p.quantity * MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd))
        }
        val clusterPct = (clusteredUsd / totalEquity) * 100.0

        val (mult, regime) = when {
            avgCorr >= 0.78 && clusterPct >= 40.0 -> 0.75 to "HIGH CORRELATION CLUSTER"
            avgCorr >= 0.65 || clusterPct >= 50.0 -> 0.85 to "ELEVATED BETA SYNC"
            avgCorr <= 0.25 -> 1.00 to "DECORRELATED / OPTIMAL"
            else -> 1.00 to "BALANCED CORRELATION"
        }
        return CorrMetrics(avgCorr, clusterPct, mult, regime)
    }

    private fun maxPairwiseCorrelationToHoldings(
        targetSymbol: String,
        otherHoldings: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>
    ): Double {
        if (otherHoldings.isEmpty()) return 0.0
        val targetPts = MarketCatalog.resolveQuote(quotesMap, targetSymbol)?.minuteSeries ?: return 0.0
        if (targetPts.size < MIN_CORR_SAMPLES) return 0.0
        val targetRet = computeReturns(targetPts, 36)
        var maxCorr = 0.0
        for (pos in otherHoldings.take(8)) {
            val pts = MarketCatalog.resolveQuote(quotesMap, pos.symbol)?.minuteSeries ?: continue
            if (pts.size < MIN_CORR_SAMPLES) continue
            val c = pearsonCorrelation(targetRet, computeReturns(pts, 36))
            if (c > maxCorr) maxCorr = c
        }
        return maxCorr
    }

    private fun evaluateBotPromotion(
        botLabel: String,
        trades: List<TradeRecord>,
        isTargetBot: (TradeRecord) -> Boolean,
        breakerTripped: Boolean
    ): StrategyPromotionEvaluation {
        var closed = 0
        var wins = 0
        var grossWins = 0.0
        var grossLoss = 0.0
        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true) || !isTargetBot(tr)) continue
            closed++
            if (tr.realizedPnlUsd >= 0.0) {
                wins++
                grossWins += tr.realizedPnlUsd
            } else {
                grossLoss += abs(tr.realizedPnlUsd)
            }
        }
        val winRate = if (closed > 0) (wins * 100.0) / closed else 0.0
        val pf = when {
            grossLoss > 0.0 -> (grossWins / grossLoss).coerceAtMost(9.99)
            grossWins > 0.0 -> 9.99
            else -> 1.0
        }
        val tier = when {
            breakerTripped -> StrategyPromotionTier.CAPITAL_SHIELD
            closed < 3 -> StrategyPromotionTier.WARMUP
            pf < 0.90 || (closed >= 5 && winRate < 35.0) -> StrategyPromotionTier.CAPITAL_SHIELD
            pf >= 1.45 && winRate >= 50.0 -> StrategyPromotionTier.SCALING
            else -> StrategyPromotionTier.PROVISIONAL
        }
        return StrategyPromotionEvaluation(
            botLabel = botLabel,
            closedTrades = closed,
            winRatePct = round2(winRate),
            profitFactor = round2(pf),
            tier = tier
        )
    }

    fun evaluateSelfChallenge(
        trades: List<TradeRecord>,
        activeEquityUsd: Double,
        account: UserAccount,
        breakerTripped: Boolean = false
    ): PrometheusSelfChallengeState {
        var closed = 0
        var wins = 0
        var grossWins = 0.0
        var grossLoss = 0.0
        var recentLossStreak = 0

        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            closed++
            if (tr.realizedPnlUsd >= 0.0) {
                wins++
                grossWins += tr.realizedPnlUsd
                recentLossStreak = 0
            } else {
                grossLoss += abs(tr.realizedPnlUsd)
                recentLossStreak++
            }
        }
        val winRate = if (closed > 0) (wins * 100.0) / closed else 0.0
        val pf = when {
            grossLoss > 0.0 -> (grossWins / grossLoss).coerceAtMost(9.99)
            grossWins > 0.0 -> 9.99
            else -> 1.0
        }
        val nextWinGoal = when {
            winRate < 55.0 -> 60.0
            winRate < 65.0 -> 68.0
            else -> (winRate + 4.0).coerceAtMost(85.0)
        }
        val nextPfGoal = when {
            pf < 1.50 -> 1.65
            pf < 2.10 -> 2.25
            else -> round2((pf + 0.30).coerceAtMost(12.0))
        }
        val isLiveMode = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
        val baselineEq = account.dailyStartEquityUsd.takeIf { it > 0.0 }
            ?: account.startingBalanceUsd.takeIf { it > 0.0 }
            ?: if (isLiveMode && activeEquityUsd > 0.0) activeEquityUsd else 1000.0
        val dailyTargetEq = baselineEq * 1.01
        val beatYesterdayProgressPct = if (dailyTargetEq > 0.0) {
            round2(((activeEquityUsd / dailyTargetEq) * 100.0).coerceIn(50.0, 200.0))
        } else {
            100.0
        }

        val isRecalibrating = breakerTripped || recentLossStreak >= 2 || (closed >= 3 && pf < 1.0)
        val confluenceBoost = when {
            breakerTripped || recentLossStreak >= 3 -> 8.0
            isRecalibrating -> 5.0
            closed >= 3 && pf < 1.35 -> 3.0
            else -> 0.0
        }
        val scoreBase = when {
            closed == 0 -> 78
            isRecalibrating -> (58 + min(18, wins * 3)).coerceIn(52, 79)
            else -> (64.0 + min(20.0, pf * 9.0) + ((winRate - 50.0) * 0.28)).roundToInt().coerceIn(56, 98)
        }
        val posture = when {
            isRecalibrating -> "CALM RECALIBRATION"
            closed >= 3 && pf >= 1.60 && winRate >= 55.0 -> "PRESSING EDGE"
            else -> "PRECISION CLIMB"
        }
        val headline = when {
            isRecalibrating ->
                "Variance absorbed calmly ($recentLossStreak loss check): Prometheus raised setup confluence +${confluenceBoost.toInt()}% and tightened spread filters to hunt our ${"%.2f".format(Locale.US, nextPfGoal)}x PF benchmark."
            closed >= 3 && pf >= 1.60 && winRate >= 55.0 ->
                "Outperforming baseline (${"%.1f".format(Locale.US, winRate)}% win, ${"%.2f".format(Locale.US, pf)}x PF) — challenging the desk toward ${"%.0f".format(Locale.US, nextWinGoal)}% win & ${"%.2f".format(Locale.US, nextPfGoal)}x PF."
            else ->
                "Disciplined accumulation active — raising selectivity cleanly to beat yesterday's high-water mark and reach ${"%.2f".format(Locale.US, nextPfGoal)}x PF."
        }

        return PrometheusSelfChallengeState(
            alphaChallengeScore = scoreBase,
            winRatePct = round2(winRate),
            nextWinRateTargetPct = round2(nextWinGoal),
            profitFactor = round2(pf),
            nextProfitFactorTarget = round2(nextPfGoal),
            beatYesterdayProgressPct = beatYesterdayProgressPct,
            consecutiveLossCount = recentLossStreak,
            recalibrationPosture = posture,
            challengeHeadline = headline,
            confluenceBoostPct = confluenceBoost,
            spreadTighteningActive = isRecalibrating
        )
    }

    private fun computeReturns(prices: List<Double>, maxPoints: Int): DoubleArray {
        val count = min(prices.size, maxPoints)
        val start = prices.size - count
        val len = max(0, count - 1)
        val out = DoubleArray(len)
        for (i in 0 until len) {
            val prev = prices[start + i]
            val cur = prices[start + i + 1]
            out[i] = if (prev > 0.0) (cur - prev) / prev else 0.0
        }
        return out
    }

    private fun pearsonCorrelation(a: DoubleArray, b: DoubleArray): Double {
        val n = min(a.size, b.size)
        if (n < 6) return 0.0
        val aOff = a.size - n
        val bOff = b.size - n
        var sumA = 0.0
        var sumB = 0.0
        for (i in 0 until n) {
            sumA += a[aOff + i]
            sumB += b[bOff + i]
        }
        val meanA = sumA / n
        val meanB = sumB / n
        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in 0 until n) {
            val da = a[aOff + i] - meanA
            val db = b[bOff + i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val denom = sqrt(denA * denB)
        return if (denom > 1e-12) (num / denom).coerceIn(-1.0, 1.0) else 0.0
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round3(v: Double): Double = (v * 1000.0).roundToInt() / 1000.0
}
