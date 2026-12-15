package com.example.data

import android.content.Context
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CryptoBotStrategy(
    val id: String,
    val label: String,
    val description: String
) {
    SCALP_BREAKOUT(
        id = "SCALP_BREAKOUT",
        label = "SCALP BREAKOUT",
        description = "Targets 1m micro-breakouts with tight take-profit and fast trailing stops."
    ),
    EMA_MOMENTUM(
        id = "EMA_MOMENTUM",
        label = "EMA MOMENTUM",
        description = "Rides EMA-12 / EMA-26 acceleration waves with volume confirmation."
    ),
    RSI_MEAN_REVERT(
        id = "RSI_MEAN_REVERT",
        label = "RSI SNAPBACK",
        description = "Buys oversold crypto dips (RSI <= 38) and harvests quick rebounds."
    ),
    DL_NEURAL_ALPHA(
        id = "DL_NEURAL_ALPHA",
        label = "DL NEURAL ALPHA",
        description = "Fuses 2-layer Deep Learning MLP bullish probabilities with 1m volatility."
    ),
    TREND_RUNNER(
        id = "TREND_RUNNER",
        label = "TREND RUNNER (LONG SWING)",
        description = "Rides high-conviction crypto trends over multiple hours/days without instant closures."
    ),
    MACRO_ACCUMULATION(
        id = "MACRO_ACCUMULATION",
        label = "MACRO ACCUMULATION",
        description = "Patient multi-day accumulation of top crypto leaders (BTC, ETH, SOL) for large trend gains."
    );

    companion object {
        fun fromId(id: String): CryptoBotStrategy =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SCALP_BREAKOUT
    }
}

enum class CryptoTradeHorizon(
    val id: String,
    val label: String,
    val shortBadge: String,
    val targetMult: Double,
    val trailMult: Double,
    val allowLongRuns: Boolean,
    val description: String
) {
    INSTANT_SCALP(
        id = "INSTANT_SCALP",
        label = "Instant Scalp (10s-1m)",
        shortBadge = "SCALP",
        targetMult = 1.0,
        trailMult = 1.0,
        allowLongRuns = false,
        description = "High-frequency micro scalping with quick profit locks and instant tick exits."
    ),
    HOURLY_SWING(
        id = "HOURLY_SWING",
        label = "Hourly Swing (1h-6h)",
        shortBadge = "SWING",
        targetMult = 2.4,
        trailMult = 1.6,
        allowLongRuns = true,
        description = "Patient multi-hour swing trades riding hourly waves without instant premature closures."
    ),
    DAILY_TREND(
        id = "DAILY_TREND",
        label = "Daily Trend Runner (24h+)",
        shortBadge = "DAILY RUNNER",
        targetMult = 4.2,
        trailMult = 2.2,
        allowLongRuns = true,
        description = "Extended trend runners that capture full multi-day bull runs with wide trailing stops."
    ),
    LONG_INVESTMENT(
        id = "LONG_INVESTMENT",
        label = "Long Crypto Investment",
        shortBadge = "LONG INVEST",
        targetMult = 6.5,
        trailMult = 3.0,
        allowLongRuns = true,
        description = "Long-term position building on major cryptos, letting positions breathe through micro dips."
    );

    companion object {
        fun fromId(id: String): CryptoTradeHorizon =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: INSTANT_SCALP
    }
}

data class CryptoBotPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val aggression: BotAggressionLevel,
    val strategy: CryptoBotStrategy,
    val cadenceSec: Int,
    val orderSizeUsd: Double,
    val takeProfitPct: Double,
    val trailingStopPct: Double,
    val tradeHorizon: CryptoTradeHorizon = CryptoTradeHorizon.INSTANT_SCALP
)

object CryptoBotPresetCatalog {
    val PRESETS = listOf(
        CryptoBotPreset(
            id = "dip_accumulator",
            name = "Dip Accumulator Bot",
            subtitle = "Buys oversold dips with tight stops",
            aggression = BotAggressionLevel.CONSERVATIVE,
            strategy = CryptoBotStrategy.RSI_MEAN_REVERT,
            cadenceSec = 30,
            orderSizeUsd = 20.0,
            takeProfitPct = 1.2,
            trailingStopPct = 0.8,
            tradeHorizon = CryptoTradeHorizon.INSTANT_SCALP
        ),
        CryptoBotPreset(
            id = "steady_scalper",
            name = "Steady Scalper Bot",
            subtitle = "Balanced 1m breakout & trail captures",
            aggression = BotAggressionLevel.BALANCED,
            strategy = CryptoBotStrategy.SCALP_BREAKOUT,
            cadenceSec = 15,
            orderSizeUsd = 35.0,
            takeProfitPct = 1.8,
            trailingStopPct = 1.2,
            tradeHorizon = CryptoTradeHorizon.INSTANT_SCALP
        ),
        CryptoBotPreset(
            id = "momentum_hunter",
            name = "Momentum Hunter",
            subtitle = "Aggressive EMA wave surfer (2 legs)",
            aggression = BotAggressionLevel.AGGRESSIVE,
            strategy = CryptoBotStrategy.EMA_MOMENTUM,
            cadenceSec = 10,
            orderSizeUsd = 75.0,
            takeProfitPct = 3.2,
            trailingStopPct = 1.8,
            tradeHorizon = CryptoTradeHorizon.INSTANT_SCALP
        ),
        CryptoBotPreset(
            id = "swing_trend_runner",
            name = "Swing Trend Runner",
            subtitle = "Patient multi-hour swing runner (not instant)",
            aggression = BotAggressionLevel.BALANCED,
            strategy = CryptoBotStrategy.TREND_RUNNER,
            cadenceSec = 30,
            orderSizeUsd = 50.0,
            takeProfitPct = 6.5,
            trailingStopPct = 2.4,
            tradeHorizon = CryptoTradeHorizon.HOURLY_SWING
        ),
        CryptoBotPreset(
            id = "long_macro_investor",
            name = "Long-Term Crypto Investor",
            subtitle = "Multi-day macro accumulation with wide targets",
            aggression = BotAggressionLevel.AGGRESSIVE,
            strategy = CryptoBotStrategy.MACRO_ACCUMULATION,
            cadenceSec = 60,
            orderSizeUsd = 100.0,
            takeProfitPct = 12.0,
            trailingStopPct = 3.6,
            tradeHorizon = CryptoTradeHorizon.DAILY_TREND
        ),
        CryptoBotPreset(
            id = "turbo_alpha",
            name = "Turbo Max Alpha",
            subtitle = "Max speed neural multi-pair sweep (3 legs)",
            aggression = BotAggressionLevel.TURBO_MAX,
            strategy = CryptoBotStrategy.DL_NEURAL_ALPHA,
            cadenceSec = 10,
            orderSizeUsd = 150.0,
            takeProfitPct = 4.5,
            trailingStopPct = 2.4,
            tradeHorizon = CryptoTradeHorizon.INSTANT_SCALP
        )
    )
}

enum class CryptoHoldMode(
    val id: String,
    val label: String,
    val badge: String,
    val subtitle: String
) {
    HYBRID_AUTO(
        id = "HYBRID_AUTO",
        label = "AUTO DUAL (LONG HOLD + QUICK SELL)",
        badge = "DUAL ENGINE",
        subtitle = "Automatically differentiates each coin into Long Hold accumulation or Quick Sell scalps."
    ),
    LONG_HOLD_FOCUS(
        id = "LONG_HOLD_FOCUS",
        label = "LONG HOLDS ONLY (MULTI-DAY ACCUMULATION)",
        badge = "LONG HOLD",
        subtitle = "Focuses on multi-day macro accumulation with wide trailing stops and patient hold rules."
    ),
    QUICK_SELL_FOCUS(
        id = "QUICK_SELL_FOCUS",
        label = "QUICK SELLS ONLY (FAST SCALP & FLIP)",
        badge = "QUICK SELL",
        subtitle = "Fast 1m-1h momentum scalps that harvest rapid gains and rotate capital quickly."
    );

    companion object {
        fun fromId(id: String?): CryptoHoldMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HYBRID_AUTO
    }
}

data class CryptoFastBotConfig(
    val enabled: Boolean = true,
    val cadenceSec: Int = 30,
    val strategy: CryptoBotStrategy = CryptoBotStrategy.SCALP_BREAKOUT,
    val aggression: BotAggressionLevel = BotAggressionLevel.BALANCED,
    val tradeHorizon: CryptoTradeHorizon = CryptoTradeHorizon.INSTANT_SCALP,
    val holdMode: CryptoHoldMode = CryptoHoldMode.HYBRID_AUTO,
    val allowLongTrades: Boolean = true,
    val orderSizeUsd: Double = 35.0,
    val takeProfitPct: Double = 1.8,
    val trailingStopPct: Double = 1.2,
    val selectedPairs: Set<String> = DEFAULT_PAIRS
) {
    companion object {
        val DEFAULT_PAIRS = setOf("BTC", "ETH", "SOL", "XRP", "DOGE", "AVAX", "LINK", "ADA")
    }
}

data class CryptoFastSignal(
    val symbol: String,
    val priceUsd: Double,
    val change24hPct: Double,
    val fastMove1mPct: Double,
    val rsi14: Double,
    val volumeRatio: Double,
    val dlBullishPct: Int,
    val action: String, // LONG_HOLD_BUY, QUICK_SELL_BUY, HOLD_LONG, LONG_TARGET_SELL, QUICK_PROFIT_SELL, TAKE_PROFIT, STOP_LOSS, WAIT
    val score: Double,
    val suggestedUsd: Double,
    val reason: String,
    val holdType: String = "QUICK_SELL", // "LONG_HOLD" or "QUICK_SELL"
    val longHoldScore: Double = 50.0,
    val quickSellScore: Double = 50.0,
    val targetGainPct: Double = 2.0,
    val trailStopPct: Double = 1.2,
    val holdDurationLabel: String = "1m-1h Quick Scalp",
    val isLongHold: Boolean = false
)

object CryptoFastBotPreferences {
    private const val PREFS_NAME = "averagejoetrading_crypto_fast_bot"
    private const val KEY_ENABLED = "crypto_bot_enabled"
    private const val KEY_CADENCE_SEC = "crypto_bot_cadence_sec"
    private const val KEY_STRATEGY = "crypto_bot_strategy"
    private const val KEY_HORIZON = "crypto_bot_trade_horizon"
    private const val KEY_HOLD_MODE = "crypto_bot_hold_mode"
    private const val KEY_ALLOW_LONG = "crypto_bot_allow_long_trades"
    private const val KEY_ORDER_SIZE = "crypto_bot_order_size_usd"
    private const val KEY_TP_PCT = "crypto_bot_tp_pct"
    private const val KEY_TRAIL_PCT = "crypto_bot_trail_pct"
    private const val KEY_PAIRS = "crypto_bot_pairs_csv"
    private const val KEY_AGGRESSION = "crypto_bot_aggression"

    private fun scopedKey(base: String, uid: String?): String =
        if (uid.isNullOrBlank()) base else "${base}_${uid}"

    fun load(context: Context, uid: String? = null): CryptoFastBotConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawCsv = prefs.getString(scopedKey(KEY_PAIRS, uid), null) ?: prefs.getString(KEY_PAIRS, null)
        val pairs = if (rawCsv.isNullOrBlank()) {
            CryptoFastBotConfig.DEFAULT_PAIRS
        } else {
            rawCsv.split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }.toSet()
                .ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
        }
        val kEnabled = scopedKey(KEY_ENABLED, uid).takeIf { prefs.contains(it) } ?: KEY_ENABLED
        val kCadence = scopedKey(KEY_CADENCE_SEC, uid).takeIf { prefs.contains(it) } ?: KEY_CADENCE_SEC
        val kStrat = scopedKey(KEY_STRATEGY, uid).takeIf { prefs.contains(it) } ?: KEY_STRATEGY
        val kAgg = scopedKey(KEY_AGGRESSION, uid).takeIf { prefs.contains(it) } ?: KEY_AGGRESSION
        val kHoriz = scopedKey(KEY_HORIZON, uid).takeIf { prefs.contains(it) } ?: KEY_HORIZON
        val kHold = scopedKey(KEY_HOLD_MODE, uid).takeIf { prefs.contains(it) } ?: KEY_HOLD_MODE
        val kLong = scopedKey(KEY_ALLOW_LONG, uid).takeIf { prefs.contains(it) } ?: KEY_ALLOW_LONG
        val kSize = scopedKey(KEY_ORDER_SIZE, uid).takeIf { prefs.contains(it) } ?: KEY_ORDER_SIZE
        val kTp = scopedKey(KEY_TP_PCT, uid).takeIf { prefs.contains(it) } ?: KEY_TP_PCT
        val kTrail = scopedKey(KEY_TRAIL_PCT, uid).takeIf { prefs.contains(it) } ?: KEY_TRAIL_PCT

        return CryptoFastBotConfig(
            enabled = prefs.getBoolean(kEnabled, true),
            cadenceSec = prefs.getInt(kCadence, 30).coerceIn(10, 60),
            strategy = CryptoBotStrategy.fromId(prefs.getString(kStrat, CryptoBotStrategy.SCALP_BREAKOUT.id) ?: ""),
            aggression = BotAggressionLevel.fromId(prefs.getString(kAgg, BotAggressionLevel.BALANCED.id)),
            tradeHorizon = CryptoTradeHorizon.fromId(prefs.getString(kHoriz, CryptoTradeHorizon.INSTANT_SCALP.id) ?: ""),
            holdMode = CryptoHoldMode.fromId(prefs.getString(kHold, CryptoHoldMode.HYBRID_AUTO.id)),
            allowLongTrades = prefs.getBoolean(kLong, true),
            orderSizeUsd = prefs.getFloat(kSize, 35.0f).toDouble().coerceIn(5.0, 1000.0),
            takeProfitPct = prefs.getFloat(kTp, 1.8f).toDouble().coerceIn(0.4, 25.0),
            trailingStopPct = prefs.getFloat(kTrail, 1.2f).toDouble().coerceIn(0.3, 15.0),
            selectedPairs = pairs
        )
    }

    fun save(context: Context, config: CryptoFastBotConfig, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(scopedKey(KEY_ENABLED, uid), config.enabled)
            .putInt(scopedKey(KEY_CADENCE_SEC, uid), config.cadenceSec.coerceIn(10, 60))
            .putString(scopedKey(KEY_STRATEGY, uid), config.strategy.id)
            .putString(scopedKey(KEY_AGGRESSION, uid), config.aggression.id)
            .putString(scopedKey(KEY_HORIZON, uid), config.tradeHorizon.id)
            .putString(scopedKey(KEY_HOLD_MODE, uid), config.holdMode.id)
            .putBoolean(scopedKey(KEY_ALLOW_LONG, uid), config.allowLongTrades)
            .putFloat(scopedKey(KEY_ORDER_SIZE, uid), config.orderSizeUsd.toFloat())
            .putFloat(scopedKey(KEY_TP_PCT, uid), config.takeProfitPct.toFloat())
            .putFloat(scopedKey(KEY_TRAIL_PCT, uid), config.trailingStopPct.toFloat())
            .putString(scopedKey(KEY_PAIRS, uid), config.selectedPairs.joinToString(","))
            .apply()
    }
}

object CryptoFastBotEngine {

    private val CORE_LONG_HOLD_MAJORS = setOf("BTC", "ETH", "SOL", "LINK", "AVAX", "ADA", "SUI")

    fun evaluatePairs(
        config: CryptoFastBotConfig,
        quotesMap: Map<String, MarketQuoteSummary>,
        positions: List<PortfolioPosition>,
        account: UserAccount,
        totalEquityUsd: Double,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.ULTRA_SHORT_SCALP,
        trades: List<TradeRecord> = emptyList()
    ): List<CryptoFastSignal> {
        val pairs = config.selectedPairs.ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
        val results = ArrayList<CryptoFastSignal>(pairs.size)
        val cryptoBotCashAvail = BotAccountLedger.computeFundingAvailability(
            account = account,
            source = BotFundingSource.CRYPTO_BOT,
            positions = positions,
            quotesMap = quotesMap
        ).activePoolUsd

        val positionBySym = HashMap<String, PortfolioPosition>(positions.size * 2)
        for (p in positions) {
            positionBySym[p.symbol] = p
            positionBySym[MarketCatalog.cleanSymbol(p.symbol)] = p
        }
        val tradesBySym = if (trades.isEmpty()) emptyMap() else {
            HashMap<String, ArrayList<TradeRecord>>(16).also { map ->
                for (tr in trades) {
                    val c = MarketCatalog.cleanSymbol(tr.symbol)
                    if (c.isNotBlank()) map.getOrPut(c) { ArrayList(6) }.add(tr)
                }
            }
        }
        val sectorUsdMap = PrometheusDisciplinedAllocator.computeSectorUsdMap(positions, quotesMap)
        val effEquity = max(totalEquityUsd, account.cashUsd.coerceAtLeast(0.0) + positions.sumOf { p ->
            max(0.0, p.quantity * MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd))
        })
        val crossVolEval = PrometheusDisciplinedAllocator.evaluateCrossAssetVolatility(quotesMap, positions)
        val selfChallenge = PrometheusDisciplinedAllocator.evaluateSelfChallenge(trades, effEquity, account)
        val kellyEval = PrometheusDisciplinedAllocator.evaluateStrategyKellySizing(trades, selfChallenge, crossVolEval)
        val brokerAudit = SlippageAndAuditTracker.computeBrokerExecutionAudit(trades)
        val pairAuditMap = brokerAudit.worstPairs.associateBy { it.symbol }
        val volCapEqUsd = if (effEquity >= 50.0) effEquity * (kellyEval.maxPositionCapPctOfEquity / 100.0) else Double.MAX_VALUE
        val activeCryptoVaultPct = if (account.vaultReservePct > 0.0) 35 else 0
        val vaultNote = if (activeCryptoVaultPct > 0) "$activeCryptoVaultPct% Vault sweep active" else "100% net profit retained"
        val netEvBySym = HashMap<String, Double>(pairs.size)
        val sectorBlockedBySym = HashMap<String, Boolean>(pairs.size)
        val gateBlockedBySym = HashMap<String, Boolean>(pairs.size)
        val spreadBySym = HashMap<String, Double>(pairs.size)
        val erBySym = HashMap<String, Double>(pairs.size)

        for (sym in pairs) {
            if (MarketCatalog.isStablecoinSymbol(sym)) continue
            val quote = MarketCatalog.resolveQuote(quotesMap, sym) ?: continue
            val pos = positionBySym[sym] ?: positionBySym[quote.symbol]
            val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                quote = quote,
                position = pos,
                account = account,
                totalEquityUsd = totalEquityUsd,
                availableCashUsd = cryptoBotCashAvail,
                growthHorizon = growthHorizon
            )
            val minutePts = quote.minuteSeries
            val fastMove1mPct = if (minutePts.size >= 3) {
                val prev = minutePts[minutePts.size - 3]
                if (prev > 0.0) ((quote.priceUsd - prev) / prev) * 100.0 else 0.0
            } else {
                0.0
            }
            val rsi = quote.rsi14 ?: 50.0
            val emaFast = quote.ema12 ?: quote.priceUsd
            val emaSlow = quote.ema26 ?: quote.priceUsd
            val emaSpreadPct = if (emaSlow > 0.0) ((emaFast - emaSlow) / emaSlow) * 100.0 else 0.0
            val volRatio = quote.volumeRatio
            val heldQty = pos?.quantity ?: 0.0
            val entryPx = pos?.entryPriceUsd ?: 0.0
            val unrealizedPct = if (heldQty > 0.0 && entryPx > 0.0) {
                ((quote.priceUsd - entryPx) / entryPx) * 100.0
            } else {
                0.0
            }

            // 1. Compute dedicated LONG HOLD Score vs QUICK SELL Score for this coin
            val isCoreMajor = sym.uppercase() in CORE_LONG_HOLD_MAJORS
            val majorBonus = if (isCoreMajor) 10.0 else 0.0
            val healthyRsiBonus = if (rsi in 34.0..63.0) 10.0 else if (rsi < 34.0) 14.0 else -12.0
            val longHoldScore = (
                32.0 +
                    majorBonus +
                    (dl.longTermScorePct * 0.42) +
                    (dl.gainPotentialPct * 0.22) +
                    (dl.bullishProb * 24.0) +
                    (emaSpreadPct * 14.0) +
                    (quote.change24hPct.coerceIn(-6.0, 12.0) * 1.4) +
                    healthyRsiBonus
            ).coerceIn(5.0, 99.0)

            val quickSellScore = (
                38.0 +
                    (fastMove1mPct * 24.0) +
                    ((volRatio - 1.0) * 18.0) +
                    (dl.shortTermScorePct * 0.36) +
                    (dl.bullishProb * 22.0) +
                    (emaSpreadPct * 10.0) +
                    (if (rsi <= 42.0) (45.0 - rsi) * 1.8 else 0.0) -
                    (if (rsi > 74.0) 18.0 else 0.0)
            ).coerceIn(5.0, 99.0)

            // 2. Differentiate whether this signal is classified as a LONG HOLD or a QUICK SELL
            val classifyAsLongHold = when (config.holdMode) {
                CryptoHoldMode.LONG_HOLD_FOCUS -> true
                CryptoHoldMode.QUICK_SELL_FOCUS -> false
                CryptoHoldMode.HYBRID_AUTO -> {
                    when {
                        config.strategy in listOf(CryptoBotStrategy.TREND_RUNNER, CryptoBotStrategy.MACRO_ACCUMULATION) &&
                            longHoldScore >= quickSellScore - 8.0 -> true
                        config.tradeHorizon in listOf(CryptoTradeHorizon.DAILY_TREND, CryptoTradeHorizon.LONG_INVESTMENT) &&
                            longHoldScore >= quickSellScore - 8.0 -> true
                        isCoreMajor && longHoldScore >= quickSellScore - 3.0 && rsi <= 65.0 -> true
                        longHoldScore >= quickSellScore + 3.0 -> true
                        else -> false
                    }
                }
            }

            val holdType = if (classifyAsLongHold) "LONG_HOLD" else "QUICK_SELL"
            val holdDurationLabel = if (classifyAsLongHold) {
                if (isCoreMajor) "Multi-Day / Macro Core Hold" else "24h-7d Trend Runner Hold"
            } else {
                "1m-1h Fast Quick-Sell Flip"
            }

            val horizonAffinity = ((dl.shortTermScorePct * growthHorizon.shortWeight) +
                (dl.longTermScorePct * growthHorizon.longWeight) - 50.0) * 0.25 +
                (dl.netExpectedValuePct * 4.5).coerceIn(-10.0, 18.0) -
                (quote.spreadPct.coerceAtLeast(0.0) * 10.0)

            val baseStrategyScore = when (config.strategy) {
                CryptoBotStrategy.SCALP_BREAKOUT -> 0.65 * quickSellScore + 0.35 * longHoldScore
                CryptoBotStrategy.EMA_MOMENTUM -> 0.50 * quickSellScore + 0.50 * longHoldScore
                CryptoBotStrategy.RSI_MEAN_REVERT -> 0.55 * quickSellScore + 0.45 * longHoldScore
                CryptoBotStrategy.DL_NEURAL_ALPHA -> 0.45 * quickSellScore + 0.55 * longHoldScore
                CryptoBotStrategy.TREND_RUNNER -> 0.30 * quickSellScore + 0.70 * longHoldScore
                CryptoBotStrategy.MACRO_ACCUMULATION -> 0.20 * quickSellScore + 0.80 * longHoldScore
            }
            val mtfEval = PrometheusDisciplinedAllocator.evaluateMtfVwapGate(sym, quote)
            val mtfScoreAdj = when (mtfEval.regime) {
                MtfVwapRegime.CONFIRMED -> 5.0
                MtfVwapRegime.CONFLICT_THROTTLED -> -6.0
                MtfVwapRegime.COUNTER_TREND_BLOCKED -> -20.0
                MtfVwapRegime.NEUTRAL -> 0.0
            }
            val cleanSymKey = MarketCatalog.cleanSymbol(sym)
            val pairAudit = pairAuditMap[cleanSymKey]
            val dragScorePenalty = pairAudit?.let { max(0.0, it.totalDragBps - 28.0) * 0.14 } ?: 0.0
            val rawScore = (
                if (classifyAsLongHold) {
                    0.65 * longHoldScore + 0.35 * baseStrategyScore + horizonAffinity + mtfScoreAdj - dragScorePenalty
                } else {
                    0.65 * quickSellScore + 0.35 * baseStrategyScore + horizonAffinity + mtfScoreAdj - dragScorePenalty
                }
            ).coerceIn(5.0, 99.0)

            // 3. Volatility-calibrated targets & trailing stops so winners run and noise doesn't whipsaw
            val momentumGainMultiplier = if (dl.bullishProb >= 0.50 && volRatio >= 1.10) 1.38 else 1.12
            val effTpPct = if (classifyAsLongHold) {
                val baseLongTp = max(config.takeProfitPct * 3.4, 8.5)
                (baseLongTp * config.aggression.takeProfitMultiplier * momentumGainMultiplier).coerceIn(7.0, 45.0)
            } else {
                (config.takeProfitPct * 1.45 * config.aggression.takeProfitMultiplier).coerceIn(2.2, 8.5)
            }

            val effTrailPct = if (classifyAsLongHold) {
                val baseLongTrail = if (dl.bullishProb >= 0.54) 3.45 else 3.25
                max(config.trailingStopPct * 2.35, baseLongTrail).coerceIn(3.0, 12.0)
            } else {
                max(config.trailingStopPct * 1.35 * config.aggression.trailWidthMultiplier, 2.0).coerceIn(1.8, 4.2)
            }

            val maxLossAllowedPct = if (classifyAsLongHold) {
                (effTrailPct * 1.35).coerceIn(3.5, 8.5)
            } else {
                (effTrailPct * 1.25).coerceIn(2.2, 3.8)
            }

            // 4. Exit logic: let profitable waves breathe before taking profit
            val isTakeProfitHit = unrealizedPct >= effTpPct
            val isStopLossHit = unrealizedPct <= -maxLossAllowedPct
            val isQuickSellMomentumFade = !classifyAsLongHold && (
                (unrealizedPct >= 2.0 && ((fastMove1mPct <= -0.30 && dl.bearishProb > dl.bullishProb) || rsi >= 76.0)) ||
                    (unrealizedPct <= -1.90 && dl.bearishProb > dl.bullishProb + 0.12 && emaSpreadPct < -0.05)
                )

            val shouldExitPosition = heldQty > 0.0 && entryPx > 0.0 &&
                (isTakeProfitHit || isStopLossHit || isQuickSellMomentumFade)

            val secCat = PrometheusDisciplinedAllocator.resolveSectorCategory(sym, pos)
            val sectorAtCap = effEquity > 0.0 &&
                ((sectorUsdMap[secCat] ?: 0.0) / effEquity) >= PrometheusDisciplinedAllocator.SECTOR_CAP_RATIO - 0.001
            val symTradeSlice = tradesBySym[cleanSymKey].orEmpty()
            val inCooldown = if (symTradeSlice.isEmpty()) false else {
                PrometheusDisciplinedAllocator.evaluateSymbolLossCooldown(cleanSymKey, symTradeSlice).isBlocked
            }
            val entryGateBlocked = inCooldown || mtfEval.shouldBlockAutonomousBuy
            val quickEr = computeQuickEfficiencyRatio(minutePts)
            netEvBySym[sym] = dl.netExpectedValuePct
            sectorBlockedBySym[sym] = sectorAtCap
            gateBlockedBySym[sym] = entryGateBlocked
            spreadBySym[sym] = quote.spreadPct
            erBySym[sym] = quickEr

            val offset = config.aggression.scoreThresholdOffset
            val trendAligned = emaSpreadPct >= -0.15 || rsi <= 42.0 || dl.bullishProb >= 0.50
            val constructiveEfficiency = quickEr >= 0.13 || rsi <= 42.0 || dl.bullishProb >= 0.50
            val entryQualityOk = !sectorAtCap &&
                !entryGateBlocked &&
                quote.spreadPct <= 0.85 &&
                dl.netExpectedValuePct >= 0.10 &&
                rsi <= 72.0 &&
                volRatio >= 0.50 &&
                trendAligned &&
                constructiveEfficiency
            val canEnterPosition = entryQualityOk && if (classifyAsLongHold) {
                longHoldScore >= (52.0 + offset * 0.35) && dl.bullishProb >= 0.44 && rsi <= 68.0
            } else {
                quickSellScore >= (51.0 + offset * 0.35) && dl.bullishProb >= 0.42 && fastMove1mPct >= -0.35
            }

            val maxPosCap = account.maxBuyTrade * (if (classifyAsLongHold) 1.65 else 1.25)
            val heldValueUsd = heldQty * quote.priceUsd

            val action = when {
                shouldExitPosition -> {
                    when {
                        unrealizedPct < 0.0 -> "STOP_LOSS"
                        classifyAsLongHold -> "LONG_TARGET_SELL"
                        else -> "QUICK_PROFIT_SELL"
                    }
                }
                heldQty > 0.0 && classifyAsLongHold && unrealizedPct in -2.5..effTpPct && heldValueUsd >= maxPosCap * 0.45 -> {
                    "HOLD_LONG"
                }
                canEnterPosition && heldValueUsd < maxPosCap -> {
                    if (classifyAsLongHold) "LONG_HOLD_BUY" else "QUICK_SELL_BUY"
                }
                else -> "WAIT"
            }

            val sizeFactor = (if (classifyAsLongHold) 1.42 else 1.15) * (if (rawScore >= 70.0 && dl.bullishProb >= 0.52) 1.18 else 1.0)
            val auditMult = pairAudit?.sizingMultiplier ?: 1.0
            val scaledOrder = config.orderSizeUsd * config.aggression.sizeMultiplier * sizeFactor *
                kellyEval.sizingMultiplier * crossVolEval.volCapMultiplier * auditMult
            val cappedOrderUsd = min(scaledOrder, min(account.maxBuyTrade, volCapEqUsd))
            val promSizingTag = buildString {
                append(" • ${kellyEval.fractionMode}")
                if (crossVolEval.regime != CrossAssetVolRegime.CALM) {
                    append(" • ${crossVolEval.regime.id} CAP")
                }
                if (auditMult < 0.99) {
                    append(" • DRAG ${"%.0f".format(Locale.US, pairAudit?.totalDragBps ?: 0.0)}bps")
                }
            }

            val reason = when (action) {
                "LONG_HOLD_BUY" ->
                    "[PROMETHEUS COMMAND • CRYPTO ACCUMULATION] Reporting to Master Prometheus: Initiating elite multi-day position in $sym • Target +${"%.1f".format(Locale.US, effTpPct)}% • $vaultNote$promSizingTag."
                "QUICK_SELL_BUY" ->
                    "[PROMETHEUS COMMAND • SCALP MASTER] Reporting to Master Prometheus: Exquisite momentum flip captured on $sym • Target +${"%.1f".format(Locale.US, effTpPct)}%$promSizingTag."
                "HOLD_LONG" ->
                    "[PROMETHEUS COMMAND • ARISTOCRATIC POISE] Reporting to Master Prometheus: Holding $sym (${"%+.2f".format(Locale.US, unrealizedPct)}%) with absolute broker calm while our vault swells."
                "LONG_TARGET_SELL" ->
                    "[PROMETHEUS COMMAND • TRIUMPHANT HARVEST] Reporting to Master Prometheus: Magnificent target reached at ${"%+.2f".format(Locale.US, unrealizedPct)}%! $vaultNote."
                "QUICK_PROFIT_SELL", "TAKE_PROFIT" ->
                    "[PROMETHEUS COMMAND • PROFIT HARVEST] Reporting to Master Prometheus: Flawless scalp profit locked at ${"%+.2f".format(Locale.US, unrealizedPct)}%. $vaultNote."
                "STOP_LOSS" ->
                    "[PROMETHEUS COMMAND • COMPOUNDING POISE] Reporting to Master Prometheus: Minor market tremor managed with total broker composure."
                else ->
                    "[PROMETHEUS COMMAND • TYCOON WATCH] Monitoring $sym • Long ${longHoldScore.roundToInt()} • Quick ${quickSellScore.roundToInt()} • RSI ${"%.0f".format(Locale.US, rsi)}."
            }

            results.add(
                CryptoFastSignal(
                    symbol = sym,
                    priceUsd = quote.priceUsd,
                    change24hPct = quote.change24hPct,
                    fastMove1mPct = fastMove1mPct,
                    rsi14 = rsi,
                    volumeRatio = volRatio,
                    dlBullishPct = (dl.bullishProb * 100.0).roundToInt(),
                    action = action,
                    score = (rawScore * 10.0).roundToInt() / 10.0,
                    suggestedUsd = cappedOrderUsd,
                    reason = reason,
                    holdType = holdType,
                    longHoldScore = (longHoldScore * 10.0).roundToInt() / 10.0,
                    quickSellScore = (quickSellScore * 10.0).roundToInt() / 10.0,
                    targetGainPct = (effTpPct * 10.0).roundToInt() / 10.0,
                    trailStopPct = (effTrailPct * 10.0).roundToInt() / 10.0,
                    holdDurationLabel = holdDurationLabel,
                    isLongHold = classifyAsLongHold
                )
            )
        }

        val sorted = results.sortedByDescending { it.score }.toMutableList()
        val hasActiveSignal = sorted.any {
            it.action in listOf(
                "LONG_HOLD_BUY",
                "QUICK_SELL_BUY",
                "SCALP_BUY",
                "SWING_BUY",
                "LONG_BUY",
                "LONG_TARGET_SELL",
                "QUICK_PROFIT_SELL",
                "TAKE_PROFIT",
                "STOP_LOSS"
            )
        }
        if (!hasActiveSignal && cryptoBotCashAvail >= 1.0 && sorted.isNotEmpty()) {
            val maxPosCap = account.maxBuyTrade * 1.4
            val candidateIdx = sorted.indexOfFirst { sig ->
                val pos = positionBySym[sig.symbol] ?: positionBySym[MarketCatalog.cleanSymbol(sig.symbol)]
                val posVal = (pos?.quantity ?: 0.0) * sig.priceUsd
                val evOk = (netEvBySym[sig.symbol] ?: 0.0) > 0.12
                val erOk = (erBySym[sig.symbol] ?: 0.5) >= 0.13 || sig.rsi14 <= 42.0 || sig.dlBullishPct >= 50
                val bullOk = sig.dlBullishPct >= 44 || sig.rsi14 <= 42.0
                val notSectorCapped = sectorBlockedBySym[sig.symbol] != true
                val notGateBlocked = gateBlockedBySym[sig.symbol] != true
                val spreadOk = (spreadBySym[sig.symbol] ?: 0.0) <= 0.85
                evOk && erOk && bullOk && notSectorCapped && notGateBlocked && spreadOk && posVal < maxPosCap && sig.rsi14 <= 72.0 && (pos?.isUserManualOnly != true)
            }
            if (candidateIdx >= 0) {
                val top = sorted[candidateIdx]
                val buyLabel = if (top.isLongHold) "LONG_HOLD_BUY" else "QUICK_SELL_BUY"
                val rawAlloc = config.orderSizeUsd * config.aggression.sizeMultiplier *
                    kellyEval.sizingMultiplier * crossVolEval.volCapMultiplier
                val allocUsd = min(
                    rawAlloc,
                    min(min(account.maxBuyTrade, cryptoBotCashAvail), volCapEqUsd)
                ).coerceAtLeast(min(5.0, cryptoBotCashAvail))
                if (allocUsd >= 1.0) {
                    sorted[candidateIdx] = top.copy(
                        action = buyLabel,
                        suggestedUsd = allocUsd,
                        reason = if (top.isLongHold) {
                            "[LONG HOLD • LEADER ENTRY] Deploying $${"%.2f".format(Locale.US, allocUsd)} into positive-EV Long Hold setup (${top.symbol} • Long Score ${top.longHoldScore.roundToInt()}/100, Target +${top.targetGainPct}% • ${kellyEval.fractionMode})"
                        } else {
                            "[QUICK SELL • LEADER ENTRY] Deploying $${"%.2f".format(Locale.US, allocUsd)} into positive-EV Quick Sell scalp (${top.symbol} • Quick Score ${top.quickSellScore.roundToInt()}/100, Target +${top.targetGainPct}% • ${kellyEval.fractionMode})"
                        }
                    )
                }
            }
        }
        return sorted
    }

    private fun computeQuickEfficiencyRatio(series: List<Double>, window: Int = 15): Double {
        val sz = series.size
        if (sz < 4) return 0.5
        val endIdx = sz - 1
        val startIdx = max(0, endIdx - window)
        val netMove = abs(series[endIdx] - series[startIdx])
        var pathSum = 0.0
        var prev = series[startIdx]
        for (i in (startIdx + 1)..endIdx) {
            val cur = series[i]
            pathSum += abs(cur - prev)
            prev = cur
        }
        return if (pathSum > 1e-9) (netMove / pathSum).coerceIn(0.0, 1.0) else 0.5
    }
}

data class AssetPnlBreakdown(
    val symbol: String,
    val heldQty: Double,
    val currentPriceUsd: Double,
    val entryPriceUsd: Double,
    val unrealizedUsd: Double,
    val realizedUsd: Double,
    val netPnlUsd: Double,
    val totalFeesUsd: Double,
    val winTrades: Int,
    val lossTrades: Int,
    val costBasisUsd: Double = 0.0,
    val roiPct: Double = 0.0
)

data class LivePnlSummary(
    val netTotalPnlUsd: Double,
    val netTotalPnlPct: Double,
    val realizedPnlUsd: Double,
    val unrealizedPnlUsd: Double,
    val grossGainsUsd: Double,
    val grossLossesUsd: Double,
    val totalFeesUsd: Double,
    val winCount: Int,
    val lossCount: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val avgWinUsd: Double,
    val avgLossUsd: Double,
    val expectancyPerTradeUsd: Double,
    val maxDrawdownPct: Double,
    val bestTradeSymbol: String,
    val bestTradePnlUsd: Double,
    val worstTradeSymbol: String,
    val worstTradePnlUsd: Double,
    val profitBotNetPnlUsd: Double,
    val cryptoBotNetPnlUsd: Double,
    val assetBreakdowns: List<AssetPnlBreakdown>,
    val updatedTimeLabel: String,
    val stockNetPnlUsd: Double = 0.0,
    val stockNetPnlPct: Double = 0.0,
    val cryptoNetPnlUsd: Double = 0.0,
    val cryptoNetPnlPct: Double = 0.0
)

data class LiveBotPnlSummary(
    val botKey: String,
    val botLabel: String,
    val lifetimeNetPnlUsd: Double,
    val lifetimeRealizedPnlUsd: Double,
    val liveUnrealizedPnlUsd: Double,
    val lifetimeGrossGainsUsd: Double,
    val lifetimeGrossLossesUsd: Double,
    val totalFeesUsd: Double,
    val totalBuyCount: Int,
    val totalSellCount: Int,
    val totalVolumeUsd: Double,
    val winCount: Int,
    val lossCount: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val expectancyPerTradeUsd: Double,
    val bestSymbol: String,
    val bestPnlUsd: Double,
    val worstSymbol: String,
    val worstPnlUsd: Double,
    val openValueUsd: Double,
    val perAssetRows: List<AssetPnlBreakdown>,
    val closedBotTrades: List<TradeRecord>,
    val updatedTimeLabel: String
)

data class AccountAssetTotals(
    val cashUsd: Double,
    val cryptoTotalUsd: Double,
    val cryptoCostUsd: Double,
    val cryptoPnlUsd: Double,
    val cryptoHeldCount: Int,
    val stockTotalUsd: Double,
    val stockCostUsd: Double,
    val stockPnlUsd: Double,
    val stockHeldCount: Int,
    val totalHoldingsUsd: Double,
    val totalEquityUsd: Double,
    val cryptoSharePct: Double,
    val stockSharePct: Double,
    val cashSharePct: Double,
    val lockedGainsVaultUsd: Double = 0.0,
    val cryptoPnlPct: Double = 0.0,
    val cryptoRealizedPnlUsd: Double = 0.0,
    val cryptoNetGainUsd: Double = 0.0,
    val cryptoNetGainPct: Double = 0.0,
    val stockPnlPct: Double = 0.0,
    val stockRealizedPnlUsd: Double = 0.0,
    val stockNetGainUsd: Double = 0.0,
    val stockNetGainPct: Double = 0.0,
    val stockDayChangePct: Double = 0.0,
    val cryptoDayChangePct: Double = 0.0,
    val mainWalletCashUsd: Double = cashUsd,
    val cryptoBotCashUsd: Double = 0.0,
    val expertBotCashUsd: Double = 0.0,
    val jointBotCashUsd: Double = 0.0,
    val jointBotAccountEnabled: Boolean = false,
    val cryptoBotIncomeUsd: Double = 0.0,
    val expertBotIncomeUsd: Double = 0.0,
    val cryptoProceedsPoolUsd: Double = 0.0,
    val expertCryptoBotCashUsd: Double = 0.0,
    val pooledCryptoDollarUsd: Double = 0.0,
    val tradableWalletCashUsd: Double = cashUsd
) {
    val cryptoCombinedWalletUsd: Double get() = cryptoBotCashUsd + cryptoTotalUsd
}

object PortfolioAnalyticsEngine {

    fun computeAccountAssetTotals(
        cashUsd: Double,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        lockedGainsVaultUsd: Double = 0.0,
        trades: List<TradeRecord> = emptyList(),
        account: UserAccount? = null,
        krakenReport: KrakenTrueAccountReport? = null
    ): AccountAssetTotals {
        // Reconstruct fallback cost basis and realized gains separately for crypto vs stocks
        val chronological = ensureChronologicalTrades(trades)
        val openQtyFromTrades = mutableMapOf<String, Double>()
        val avgCostFromTrades = mutableMapOf<String, Double>()
        var stockRealized = 0.0
        var stockBuyVolumeCost = 0.0
        var cryptoRealized = 0.0
        var cryptoBuyVolumeCost = 0.0

        for (t in chronological) {
            val isCrypto = MarketCatalog.isCryptoSymbol(t.symbol)
            if (t.action.equals("BUY", ignoreCase = true) && t.quantity > 0.0) {
                val prevQty = openQtyFromTrades[t.symbol] ?: 0.0
                val prevAvg = avgCostFromTrades[t.symbol] ?: 0.0
                val newQty = prevQty + t.quantity
                val px = if (t.priceUsd > 0.0) t.priceUsd else MarketCatalog.getBaselinePrice(t.symbol)
                val newAvg = if (newQty > 0.0) ((prevQty * prevAvg) + (t.quantity * px)) / newQty else px
                openQtyFromTrades[t.symbol] = newQty
                avgCostFromTrades[t.symbol] = newAvg
                val costAdded = if (t.valueUsd > 0.0) t.valueUsd else t.quantity * px
                if (isCrypto) cryptoBuyVolumeCost += costAdded else stockBuyVolumeCost += costAdded
            } else if (t.action.equals("SELL", ignoreCase = true)) {
                val prevQty = openQtyFromTrades[t.symbol] ?: 0.0
                openQtyFromTrades[t.symbol] = max(0.0, prevQty - t.quantity)
                if (isCrypto) cryptoRealized += t.realizedPnlUsd else stockRealized += t.realizedPnlUsd
            }
        }

        var cryptoVal = 0.0
        var cryptoCost = 0.0
        var cryptoCount = 0
        var cryptoWeightedChg = 0.0
        var stockVal = 0.0
        var stockCost = 0.0
        var stockCount = 0
        var stockWeightedChg = 0.0

        val krakenBasis = krakenReport?.costBasisBySymbolUsd ?: emptyMap()
        for (pos in positions) {
            if (pos.quantity <= 0.0) continue
            val q = MarketCatalog.resolveQuote(quotesMap, pos.symbol)
            val livePx = q?.priceUsd
                ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(pos.symbol)
            val entryPx = pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: krakenBasis[pos.symbol]?.takeIf { it > 0.0 }
                ?: avgCostFromTrades[pos.symbol]?.takeIf { it > 0.0 }
                ?: livePx
            val marketVal = pos.quantity * livePx
            val costVal = pos.quantity * entryPx
            val dayChg = q?.change24hPct ?: 0.0
            if (MarketCatalog.isCryptoSymbol(pos.symbol)) {
                cryptoVal += marketVal
                cryptoCost += costVal
                cryptoWeightedChg += marketVal * dayChg
                cryptoCount++
            } else {
                stockVal += marketVal
                stockCost += costVal
                stockWeightedChg += marketVal * dayChg
                stockCount++
            }
        }

        val krakenEarnUsd = if (account != null && (account.masterLiveRealMoney || account.cryptoBotLiveRealMoney)) {
            max(0.0, krakenReport?.stakedEarnTotalUsd ?: account.krakenStakedEarnUsd)
        } else 0.0
        val effectiveCryptoRealized = if (krakenReport != null && krakenReport.hasVerifiedBasis && krakenReport.tradeCount > 0) {
            krakenReport.realizedPnlUsd
        } else {
            cryptoRealized
        }
        val cryptoOpenPnl = if (krakenReport != null && krakenReport.hasVerifiedBasis && krakenReport.costBasisBySymbolUsd.isNotEmpty()) {
            krakenReport.unrealizedPnlUsd
        } else {
            cryptoVal - cryptoCost
        }
        val cryptoPnlPct = if (cryptoCost > 0.001) (cryptoOpenPnl / cryptoCost) * 100.0 else 0.0
        val cryptoNetGain = cryptoOpenPnl + effectiveCryptoRealized
        val cryptoNetDenom = max(cryptoCost, cryptoBuyVolumeCost)
        val cryptoNetPct = if (cryptoNetDenom > 0.001) (cryptoNetGain / cryptoNetDenom) * 100.0 else 0.0

        val stockOpenPnl = stockVal - stockCost
        val stockPnlPct = if (stockCost > 0.001) (stockOpenPnl / stockCost) * 100.0 else 0.0
        val stockNetGain = stockOpenPnl + stockRealized
        val stockNetDenom = max(stockCost, stockBuyVolumeCost)
        val stockNetPct = if (stockNetDenom > 0.001) (stockNetGain / stockNetDenom) * 100.0 else 0.0

        val stockDayPct = if (stockVal > 0.001) {
            stockWeightedChg / stockVal
        } else {
            var sSum = 0.0
            var sCnt = 0
            for (item in MarketCatalog.STOCKS_AND_ETFS) {
                val q = quotesMap[item.symbol] ?: continue
                sSum += q.change24hPct
                sCnt++
            }
            if (sCnt > 0) sSum / sCnt else 0.0
        }
        val cryptoDayPct = if (cryptoVal > 0.001) {
            cryptoWeightedChg / cryptoVal
        } else {
            var cSum = 0.0
            var cCnt = 0
            for (item in MarketCatalog.KRAKEN_CRYPTO_CATALOG) {
                val q = quotesMap[item.symbol] ?: continue
                cSum += q.change24hPct
                cCnt++
            }
            if (cCnt > 0) cSum / cCnt else 0.0
        }

        val holdings = cryptoVal + stockVal + krakenEarnUsd
        val equity = cashUsd + holdings
        val safeEq = equity.coerceAtLeast(0.01)
        val unifiedBaseCash = max(0.0, account?.cashUsd ?: cashUsd)
        val pooledCryptoDollars = BotAccountLedger.computePooledCryptoDollarsUsd(positions, quotesMap)
        val tradableWalletCash = BotAccountLedger.round2(unifiedBaseCash + pooledCryptoDollars)

        return AccountAssetTotals(
            cashUsd = cashUsd,
            cryptoTotalUsd = cryptoVal + krakenEarnUsd,
            cryptoCostUsd = cryptoCost,
            cryptoPnlUsd = cryptoOpenPnl,
            cryptoHeldCount = cryptoCount,
            stockTotalUsd = stockVal,
            stockCostUsd = stockCost,
            stockPnlUsd = stockOpenPnl,
            stockHeldCount = stockCount,
            totalHoldingsUsd = holdings,
            totalEquityUsd = equity,
            cryptoSharePct = ((cryptoVal + krakenEarnUsd) / safeEq) * 100.0,
            stockSharePct = (stockVal / safeEq) * 100.0,
            cashSharePct = (cashUsd / safeEq) * 100.0,
            lockedGainsVaultUsd = 0.0,
            cryptoPnlPct = cryptoPnlPct,
            cryptoRealizedPnlUsd = effectiveCryptoRealized,
            cryptoNetGainUsd = cryptoNetGain,
            cryptoNetGainPct = cryptoNetPct,
            stockPnlPct = stockPnlPct,
            stockRealizedPnlUsd = stockRealized,
            stockNetGainUsd = stockNetGain,
            stockNetGainPct = stockNetPct,
            stockDayChangePct = stockDayPct,
            cryptoDayChangePct = cryptoDayPct,
            mainWalletCashUsd = tradableWalletCash,
            cryptoBotCashUsd = tradableWalletCash,
            expertBotCashUsd = tradableWalletCash,
            jointBotCashUsd = 0.0,
            jointBotAccountEnabled = false,
            cryptoBotIncomeUsd = account?.cryptoBotIncomeUsd ?: 0.0,
            expertBotIncomeUsd = account?.expertBotIncomeUsd ?: 0.0,
            cryptoProceedsPoolUsd = 0.0,
            expertCryptoBotCashUsd = tradableWalletCash,
            pooledCryptoDollarUsd = pooledCryptoDollars,
            tradableWalletCashUsd = tradableWalletCash
        )
    }

    fun isCryptoBotTradeReason(reason: String): Boolean {
        return reason.contains("CRYPTO-BOT", ignoreCase = true)
    }

    fun isExpertBotTradeReason(reason: String): Boolean {
        return reason.contains("PROFIT-BOT", ignoreCase = true) ||
            reason.contains("PROFIT BOT", ignoreCase = true) ||
            reason.contains("DL AGENT", ignoreCase = true) ||
            reason.contains("DEEP LEARNING AGENT", ignoreCase = true) ||
            reason.contains("AUTO-BOT", ignoreCase = true) ||
            reason.contains("Cloned ", ignoreCase = true) ||
            reason.contains("AI Auto-", ignoreCase = true) ||
            reason.contains("DL Neural Agent", ignoreCase = true)
    }

    fun isAutoRiskExitReason(reason: String): Boolean {
        return reason.contains("Trailing Stop", ignoreCase = true) ||
            reason.contains("Stop-Loss", ignoreCase = true) ||
            reason.contains("Auto-Sell", ignoreCase = true) ||
            reason.contains("Take-Profit", ignoreCase = true)
    }

    private val CHRONO_ORDER =
        compareBy<TradeRecord> { it.createdAt?.seconds ?: 0L }.thenBy { it.createdAt?.nanoseconds ?: 0 }

    private fun ensureChronologicalTrades(trades: List<TradeRecord>): List<TradeRecord> {
        val sz = trades.size
        if (sz <= 1) return trades
        var prevSec = trades[0].createdAt?.seconds ?: 0L
        var prevNano = trades[0].createdAt?.nanoseconds ?: 0
        for (i in 1 until sz) {
            val ts = trades[i].createdAt
            val sec = ts?.seconds ?: 0L
            val nano = ts?.nanoseconds ?: 0
            if (sec < prevSec || (sec == prevSec && nano < prevNano)) {
                return trades.sortedWith(CHRONO_ORDER)
            }
            prevSec = sec
            prevNano = nano
        }
        return trades
    }

    fun computeBotPnlSummary(
        botKey: String,
        botLabel: String,
        trades: List<TradeRecord>,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        preSortedTrades: List<TradeRecord>? = null,
        posBySymOverride: Map<String, PortfolioPosition>? = null,
        stampOverride: String? = null
    ): LiveBotPnlSummary {
        val isCryptoBot = botKey == "CRYPTO"
        val chronological = preSortedTrades ?: ensureChronologicalTrades(trades)
        val posBySym = posBySymOverride ?: positions.associateBy { it.symbol }

        val openQtyBySym = HashMap<String, Double>()
        val avgCostBySym = HashMap<String, Double>()
        val realizedBySym = HashMap<String, Double>()
        val feesBySym = HashMap<String, Double>()
        val closedValueBySym = HashMap<String, Double>()
        val winsBySym = HashMap<String, Int>()
        val lossesBySym = HashMap<String, Int>()
        val touchedSymbols = LinkedHashSet<String>()
        val matchedClosedTrades = ArrayList<TradeRecord>()

        var lifetimeRealized = 0.0
        var realizedWinsUsd = 0.0
        var realizedLossesUsd = 0.0
        var totalFees = 0.0
        var totalBuys = 0
        var totalSells = 0
        var totalVolume = 0.0
        var winCount = 0
        var lossCount = 0
        var bestSym = "—"
        var bestPnl = 0.0
        var worstSym = "—"
        var worstPnl = 0.0

        for (t in chronological) {
            val sym = t.symbol
            val symIsCrypto = MarketCatalog.isCryptoSymbol(sym)
            val belongsToBot = if (isCryptoBot) {
                symIsCrypto || isCryptoBotTradeReason(t.reason)
            } else {
                !symIsCrypto || isExpertBotTradeReason(t.reason)
            }
            if (!belongsToBot) continue

            if (t.action.equals("BUY", ignoreCase = true)) {
                touchedSymbols.add(sym)
                val prevQty = openQtyBySym[sym] ?: 0.0
                val prevAvg = avgCostBySym[sym] ?: 0.0
                val newQty = prevQty + t.quantity
                val px = if (t.priceUsd > 0.0) t.priceUsd else MarketCatalog.getBaselinePrice(sym)
                val newAvg = if (newQty > 0.0) ((prevQty * prevAvg) + (t.quantity * px)) / newQty else px
                openQtyBySym[sym] = newQty
                avgCostBySym[sym] = newAvg
                totalBuys++
                totalVolume += t.valueUsd
                totalFees += t.feeUsd
                feesBySym[sym] = (feesBySym[sym] ?: 0.0) + t.feeUsd
            } else if (t.action.equals("SELL", ignoreCase = true)) {
                touchedSymbols.add(sym)
                val trackedOpen = openQtyBySym[sym] ?: 0.0
                openQtyBySym[sym] = max(0.0, trackedOpen - t.quantity)

                val pnl = t.realizedPnlUsd
                val fee = t.feeUsd
                lifetimeRealized += pnl
                totalFees += fee
                totalVolume += t.valueUsd
                totalSells++

                realizedBySym[sym] = (realizedBySym[sym] ?: 0.0) + pnl
                feesBySym[sym] = (feesBySym[sym] ?: 0.0) + fee
                closedValueBySym[sym] = (closedValueBySym[sym] ?: 0.0) + t.valueUsd
                if (pnl >= 0.0) {
                    realizedWinsUsd += pnl
                    winCount++
                    winsBySym[sym] = (winsBySym[sym] ?: 0) + 1
                } else {
                    realizedLossesUsd += abs(pnl)
                    lossCount++
                    lossesBySym[sym] = (lossesBySym[sym] ?: 0) + 1
                }
                if (bestSym == "—" || pnl > bestPnl) {
                    bestSym = sym
                    bestPnl = pnl
                }
                if (worstSym == "—" || pnl < worstPnl) {
                    worstSym = sym
                    worstPnl = pnl
                }
                matchedClosedTrades.add(t)
            }
        }

        for (pos in positions) {
            if (pos.quantity > 0.0 && MarketCatalog.isCryptoSymbol(pos.symbol) == isCryptoBot) {
                touchedSymbols.add(pos.symbol)
            }
        }

        var liveUnrealized = 0.0
        var openVal = 0.0
        var openWinsUsd = 0.0
        var openLossesUsd = 0.0
        val assetRows = ArrayList<AssetPnlBreakdown>(touchedSymbols.size)

        for (sym in touchedSymbols) {
            val pos = posBySym[sym]
            val actualHeld = if (pos != null && MarketCatalog.isCryptoSymbol(sym) == isCryptoBot) pos.quantity else 0.0
            val botOpen = actualHeld
            val q = MarketCatalog.resolveQuote(quotesMap, sym)
            val livePx = q?.priceUsd
                ?: pos?.entryPriceUsd?.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(sym)
            val entryPx = pos?.entryPriceUsd?.takeIf { it > 0.0 }
                ?: avgCostBySym[sym]?.takeIf { it > 0.0 }
                ?: livePx
            val unreal = if (botOpen > 0.000001 && entryPx > 0.0) (livePx - entryPx) * botOpen else 0.0
            if (botOpen > 0.000001) {
                liveUnrealized += unreal
                openVal += botOpen * livePx
                if (unreal >= 0.0) openWinsUsd += unreal else openLossesUsd += abs(unreal)
            }
            val symRealized = realizedBySym[sym] ?: 0.0
            val openCostBasis = if (botOpen > 0.000001 && entryPx > 0.0) botOpen * entryPx else 0.0
            val symNet = unreal + symRealized
            val symBoughtUsd = closedValueBySym[sym] ?: 0.0
            val symRoiDenom = max(openCostBasis, symBoughtUsd)
            val symRoiPct = if (symRoiDenom > 0.001) (symNet / symRoiDenom) * 100.0 else 0.0
            assetRows.add(
                AssetPnlBreakdown(
                    symbol = sym,
                    heldQty = botOpen,
                    currentPriceUsd = livePx,
                    entryPriceUsd = entryPx,
                    unrealizedUsd = unreal,
                    realizedUsd = symRealized,
                    netPnlUsd = symNet,
                    totalFeesUsd = feesBySym[sym] ?: 0.0,
                    winTrades = winsBySym[sym] ?: 0,
                    lossTrades = lossesBySym[sym] ?: 0,
                    costBasisUsd = openCostBasis,
                    roiPct = symRoiPct
                )
            )
        }

        val totalClosed = winCount + lossCount
        val winRate = if (totalClosed > 0) (winCount.toDouble() / totalClosed.toDouble()) * 100.0 else 0.0
        val grossGains = realizedWinsUsd + openWinsUsd
        val grossLosses = realizedLossesUsd + openLossesUsd
        val profitFactor = when {
            grossLosses > 0.001 -> grossGains / grossLosses
            grossGains > 0.0 -> 9.99
            else -> 1.0
        }
        val expectancy = if (totalClosed > 0) lifetimeRealized / totalClosed else 0.0

        return LiveBotPnlSummary(
            botKey = botKey,
            botLabel = botLabel,
            lifetimeNetPnlUsd = lifetimeRealized + liveUnrealized,
            lifetimeRealizedPnlUsd = lifetimeRealized,
            liveUnrealizedPnlUsd = liveUnrealized,
            lifetimeGrossGainsUsd = grossGains,
            lifetimeGrossLossesUsd = grossLosses,
            totalFeesUsd = totalFees,
            totalBuyCount = totalBuys,
            totalSellCount = totalSells,
            totalVolumeUsd = totalVolume,
            winCount = winCount,
            lossCount = lossCount,
            winRatePct = winRate,
            profitFactor = profitFactor,
            expectancyPerTradeUsd = expectancy,
            bestSymbol = bestSym,
            bestPnlUsd = bestPnl,
            worstSymbol = worstSym,
            worstPnlUsd = worstPnl,
            openValueUsd = openVal,
            perAssetRows = assetRows.sortedByDescending { abs(it.netPnlUsd) },
            closedBotTrades = matchedClosedTrades.reversed(),
            updatedTimeLabel = stampOverride ?: TimeFmt.time()
        )
    }

    fun computeLivePnlSummary(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>,
        quotesMap: Map<String, MarketQuoteSummary>,
        totalEquityUsd: Double,
        krakenReport: KrakenTrueAccountReport? = null
    ): LivePnlSummary {
        val stamp = TimeFmt.time()
        val isLiveAccount = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
        val startingBase = account.startingBalanceUsd.takeIf { it > 0.0 }
            ?: krakenReport?.startingCapitalUsd?.takeIf { it > 0.0 }
            ?: if (isLiveAccount) totalEquityUsd else 1000.0
        val sortedTrades = ensureChronologicalTrades(trades)
        val posBySym = positions.associateBy { it.symbol }

        var realizedSum = 0.0
        var grossWins = 0.0
        var grossLosses = 0.0
        var winCount = 0
        var lossCount = 0
        var bestSym = "—"
        var bestPnl = 0.0
        var worstSym = "—"
        var worstPnl = 0.0
        var totalFees = 0.0

        val symBuysCostMap = HashMap<String, Double>()
        val symRealizedMap = HashMap<String, Double>()
        val symFeesMap = HashMap<String, Double>()
        val symWinsMap = HashMap<String, Int>()
        val symLossesMap = HashMap<String, Int>()
        val symbolsSet = LinkedHashSet<String>()

        for (t in sortedTrades) {
            symbolsSet.add(t.symbol)
            totalFees += t.feeUsd
            symFeesMap[t.symbol] = (symFeesMap[t.symbol] ?: 0.0) + t.feeUsd
            if (t.action.equals("BUY", ignoreCase = true)) {
                symBuysCostMap[t.symbol] = (symBuysCostMap[t.symbol] ?: 0.0) + t.valueUsd
            } else if (t.action.equals("SELL", ignoreCase = true)) {
                val pnl = t.realizedPnlUsd
                realizedSum += pnl
                symRealizedMap[t.symbol] = (symRealizedMap[t.symbol] ?: 0.0) + pnl
                if (pnl >= 0.0) {
                    grossWins += pnl
                    winCount++
                    symWinsMap[t.symbol] = (symWinsMap[t.symbol] ?: 0) + 1
                } else {
                    grossLosses += abs(pnl)
                    lossCount++
                    symLossesMap[t.symbol] = (symLossesMap[t.symbol] ?: 0) + 1
                }
                if (bestSym == "—" || pnl > bestPnl) {
                    bestSym = t.symbol
                    bestPnl = pnl
                }
                if (worstSym == "—" || pnl < worstPnl) {
                    worstSym = t.symbol
                    worstPnl = pnl
                }
            }
        }
        for (p in positions) {
            symbolsSet.add(p.symbol)
        }

        val expertBotSummary = computeBotPnlSummary(
            botKey = "EXPERT",
            botLabel = "Deep Learning Agent",
            trades = trades,
            positions = positions,
            quotesMap = quotesMap,
            preSortedTrades = sortedTrades,
            posBySymOverride = posBySym,
            stampOverride = stamp
        )
        val cryptoBotSummary = computeBotPnlSummary(
            botKey = "CRYPTO",
            botLabel = "Crypto Bot",
            trades = trades,
            positions = positions,
            quotesMap = quotesMap,
            preSortedTrades = sortedTrades,
            posBySymOverride = posBySym,
            stampOverride = stamp
        )

        var unrealizedSum = 0.0
        var stockUnreal = 0.0
        var stockRealized = 0.0
        var stockOpenCost = 0.0
        var stockBuyCost = 0.0
        var cryptoUnreal = 0.0
        var cryptoRealized = 0.0
        var cryptoOpenCost = 0.0
        var cryptoBuyCost = 0.0
        val breakdowns = ArrayList<AssetPnlBreakdown>(symbolsSet.size)

        val krakenBasis = krakenReport?.costBasisBySymbolUsd ?: emptyMap()
        for (sym in symbolsSet) {
            val isCrypto = MarketCatalog.isCryptoSymbol(sym)
            val pos = posBySym[sym]
            val qty = pos?.quantity ?: 0.0
            val entry = pos?.entryPriceUsd?.takeIf { it > 0.0 } ?: (krakenBasis[sym] ?: 0.0)
            val curPx = MarketCatalog.resolveQuotePrice(quotesMap, sym, fallbackPrice = entry)
            val unreal = if (qty > 0.0 && entry > 0.0) (curPx - entry) * qty else 0.0
            if (qty > 0.0) unrealizedSum += unreal

            val symBuysCost = symBuysCostMap[sym] ?: 0.0
            val symRealized = symRealizedMap[sym] ?: 0.0
            val symFees = symFeesMap[sym] ?: 0.0
            val symWins = symWinsMap[sym] ?: 0
            val symLosses = symLossesMap[sym] ?: 0
            val openBasis = if (qty > 0.0 && entry > 0.0) qty * entry else 0.0
            val roiDenom = max(openBasis, symBuysCost)
            val netSym = unreal + symRealized
            val roiPct = if (roiDenom > 0.001) (netSym / roiDenom) * 100.0 else 0.0

            if (isCrypto) {
                cryptoUnreal += unreal
                cryptoRealized += symRealized
                cryptoOpenCost += openBasis
                cryptoBuyCost += symBuysCost
            } else {
                stockUnreal += unreal
                stockRealized += symRealized
                stockOpenCost += openBasis
                stockBuyCost += symBuysCost
            }

            if (qty > 0.0 || symFees > 0.0 || symBuysCost > 0.0 || symWins > 0 || symLosses > 0) {
                breakdowns.add(
                    AssetPnlBreakdown(
                        symbol = sym,
                        heldQty = qty,
                        currentPriceUsd = curPx,
                        entryPriceUsd = entry,
                        unrealizedUsd = unreal,
                        realizedUsd = symRealized,
                        netPnlUsd = netSym,
                        totalFeesUsd = symFees,
                        winTrades = symWins,
                        lossTrades = symLosses,
                        costBasisUsd = openBasis,
                        roiPct = roiPct
                    )
                )
            }
        }
        val totalClosed = winCount + lossCount
        val winRatePct = if (totalClosed > 0) (winCount.toDouble() / totalClosed.toDouble()) * 100.0 else 0.0
        val profitFactor = when {
            grossLosses > 0.001 -> grossWins / grossLosses
            grossWins > 0.0 -> 9.99
            else -> 1.0
        }
        val avgWin = if (winCount > 0) grossWins / winCount else 0.0
        val avgLoss = if (lossCount > 0) grossLosses / lossCount else 0.0
        val expectancy = if (totalClosed > 0) realizedSum / totalClosed else 0.0

        // Max Peak-to-Trough Drawdown across equity curve (zero intermediate allocations)
        var peakEq = startingBase
        var maxDdPct = 0.0
        for (i in equityHistory.indices) {
            val eq = equityHistory[i].equityUsd
            if (eq > peakEq) peakEq = eq
            if (peakEq > 0.0) {
                val dd = ((peakEq - eq) / peakEq) * 100.0
                if (dd > maxDdPct) maxDdPct = dd
            }
        }
        if (totalEquityUsd > peakEq) peakEq = totalEquityUsd
        if (peakEq > 0.0) {
            val dd = ((peakEq - totalEquityUsd) / peakEq) * 100.0
            if (dd > maxDdPct) maxDdPct = dd
        }

        // True net P/L from Kraken ledger+trades audit when live & verified, else closed trades + open unrealized P/L (zero phantom gains)
        val effectiveRealizedSum = if (krakenReport != null && krakenReport.hasVerifiedBasis) {
            // Reconcile net P/L = True Net P/L - Unrealized (captures pre-pagination history, fees, rollovers, and instant converts)
            krakenReport.trueNetPnlUsd - unrealizedSum
        } else if (isLiveAccount && account.krakenBasisVerified && account.krakenTotalDepositsUsd > 0.0) {
            (totalEquityUsd + max(0.0, account.krakenTotalWithdrawalsUsd) - account.krakenTotalDepositsUsd) - unrealizedSum
        } else {
            realizedSum
        }
        val effectiveFees = max(totalFees, max(krakenReport?.totalFeesUsd ?: 0.0, account.krakenTotalFeesUsd))
        val (netTotalPnl, netTotalPct) = if (krakenReport != null && krakenReport.hasVerifiedBasis) {
            krakenReport.trueNetPnlUsd to krakenReport.trueNetPnlPct
        } else {
            val tradeNet = effectiveRealizedSum + unrealizedSum
            val effectiveBase = account.startingBalanceUsd.takeIf { it > 0.0 }
                ?: (totalEquityUsd - tradeNet).takeIf { !isLiveAccount && it > 0.0 }
                ?: 0.0
            val pct = if (effectiveBase > 0.001) (tradeNet / effectiveBase) * 100.0 else 0.0
            tradeNet to pct
        }

        val stockNetPnl = stockUnreal + stockRealized
        val stockDenom = max(stockOpenCost, stockBuyCost)
        val stockNetPct = if (stockDenom > 0.001) (stockNetPnl / stockDenom) * 100.0 else 0.0

        val effectiveCryptoRealized = if (krakenReport != null && krakenReport.hasVerifiedBasis) {
            effectiveRealizedSum - stockRealized
        } else {
            cryptoRealized
        }
        val effectiveCryptoUnreal = if (krakenReport != null && krakenReport.hasVerifiedBasis && krakenReport.costBasisBySymbolUsd.isNotEmpty()) {
            krakenReport.unrealizedPnlUsd - stockUnreal
        } else {
            cryptoUnreal
        }
        val cryptoNetPnl = effectiveCryptoUnreal + effectiveCryptoRealized
        val cryptoDenom = max(max(cryptoOpenCost, cryptoBuyCost), krakenReport?.startingCapitalUsd ?: 0.0)
        val cryptoNetPct = if (cryptoDenom > 0.001) (cryptoNetPnl / cryptoDenom) * 100.0 else 0.0

        return LivePnlSummary(
            netTotalPnlUsd = netTotalPnl,
            netTotalPnlPct = netTotalPct,
            realizedPnlUsd = effectiveRealizedSum,
            unrealizedPnlUsd = unrealizedSum,
            grossGainsUsd = grossWins + max(0.0, unrealizedSum),
            grossLossesUsd = grossLosses + max(0.0, -unrealizedSum),
            totalFeesUsd = effectiveFees,
            winCount = winCount,
            lossCount = lossCount,
            winRatePct = winRatePct,
            profitFactor = profitFactor,
            avgWinUsd = avgWin,
            avgLossUsd = avgLoss,
            expectancyPerTradeUsd = expectancy,
            maxDrawdownPct = maxDdPct,
            bestTradeSymbol = bestSym,
            bestTradePnlUsd = bestPnl,
            worstTradeSymbol = worstSym,
            worstTradePnlUsd = worstPnl,
            profitBotNetPnlUsd = expertBotSummary.lifetimeNetPnlUsd,
            cryptoBotNetPnlUsd = cryptoBotSummary.lifetimeNetPnlUsd,
            assetBreakdowns = breakdowns.sortedByDescending { abs(it.netPnlUsd) },
            updatedTimeLabel = stamp,
            stockNetPnlUsd = stockNetPnl,
            stockNetPnlPct = stockNetPct,
            cryptoNetPnlUsd = cryptoNetPnl,
            cryptoNetPnlPct = cryptoNetPct
        )
    }
}
