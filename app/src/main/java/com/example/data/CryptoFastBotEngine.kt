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

data class CryptoFastBotConfig(
    val enabled: Boolean = true,
    val cadenceSec: Int = 15,
    val strategy: CryptoBotStrategy = CryptoBotStrategy.SCALP_BREAKOUT,
    val aggression: BotAggressionLevel = BotAggressionLevel.BALANCED,
    val tradeHorizon: CryptoTradeHorizon = CryptoTradeHorizon.INSTANT_SCALP,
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
    val action: String, // SCALP_BUY, SWING_BUY, LONG_BUY, TAKE_PROFIT, WAIT
    val score: Double,
    val suggestedUsd: Double,
    val reason: String
)

object CryptoFastBotPreferences {
    private const val PREFS_NAME = "averagejoetrading_crypto_fast_bot"
    private const val KEY_ENABLED = "crypto_bot_enabled"
    private const val KEY_CADENCE_SEC = "crypto_bot_cadence_sec"
    private const val KEY_STRATEGY = "crypto_bot_strategy"
    private const val KEY_HORIZON = "crypto_bot_trade_horizon"
    private const val KEY_ALLOW_LONG = "crypto_bot_allow_long_trades"
    private const val KEY_ORDER_SIZE = "crypto_bot_order_size_usd"
    private const val KEY_TP_PCT = "crypto_bot_tp_pct"
    private const val KEY_TRAIL_PCT = "crypto_bot_trail_pct"
    private const val KEY_PAIRS = "crypto_bot_pairs_csv"
    private const val KEY_AGGRESSION = "crypto_bot_aggression"

    fun load(context: Context): CryptoFastBotConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawCsv = prefs.getString(KEY_PAIRS, null)
        val pairs = if (rawCsv.isNullOrBlank()) {
            CryptoFastBotConfig.DEFAULT_PAIRS
        } else {
            rawCsv.split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }.toSet()
                .ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
        }
        return CryptoFastBotConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            cadenceSec = prefs.getInt(KEY_CADENCE_SEC, 15).coerceIn(10, 60),
            strategy = CryptoBotStrategy.fromId(prefs.getString(KEY_STRATEGY, CryptoBotStrategy.SCALP_BREAKOUT.id) ?: ""),
            aggression = BotAggressionLevel.fromId(prefs.getString(KEY_AGGRESSION, BotAggressionLevel.BALANCED.id)),
            tradeHorizon = CryptoTradeHorizon.fromId(prefs.getString(KEY_HORIZON, CryptoTradeHorizon.INSTANT_SCALP.id) ?: ""),
            allowLongTrades = prefs.getBoolean(KEY_ALLOW_LONG, true),
            orderSizeUsd = prefs.getFloat(KEY_ORDER_SIZE, 35.0f).toDouble().coerceIn(5.0, 1000.0),
            takeProfitPct = prefs.getFloat(KEY_TP_PCT, 1.8f).toDouble().coerceIn(0.4, 25.0),
            trailingStopPct = prefs.getFloat(KEY_TRAIL_PCT, 1.2f).toDouble().coerceIn(0.3, 15.0),
            selectedPairs = pairs
        )
    }

    fun save(context: Context, config: CryptoFastBotConfig) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_CADENCE_SEC, config.cadenceSec.coerceIn(10, 60))
            .putString(KEY_STRATEGY, config.strategy.id)
            .putString(KEY_AGGRESSION, config.aggression.id)
            .putString(KEY_HORIZON, config.tradeHorizon.id)
            .putBoolean(KEY_ALLOW_LONG, config.allowLongTrades)
            .putFloat(KEY_ORDER_SIZE, config.orderSizeUsd.toFloat())
            .putFloat(KEY_TP_PCT, config.takeProfitPct.toFloat())
            .putFloat(KEY_TRAIL_PCT, config.trailingStopPct.toFloat())
            .putString(KEY_PAIRS, config.selectedPairs.joinToString(","))
            .apply()
    }
}

object CryptoFastBotEngine {

    fun evaluatePairs(
        config: CryptoFastBotConfig,
        quotesMap: Map<String, MarketQuoteSummary>,
        positions: List<PortfolioPosition>,
        account: UserAccount,
        totalEquityUsd: Double,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.ULTRA_SHORT_SCALP
    ): List<CryptoFastSignal> {
        val pairs = config.selectedPairs.ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
        val results = ArrayList<CryptoFastSignal>(pairs.size)
        val cryptoBotCashAvail = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.CRYPTO_BOT).activePoolUsd

        for (sym in pairs) {
            val quote = quotesMap[sym] ?: continue
            val pos = positions.firstOrNull { it.symbol == sym }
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

            val horizonAffinity = ((dl.shortTermScorePct * growthHorizon.shortWeight) +
                (dl.longTermScorePct * growthHorizon.longWeight) - 50.0) * 0.35

            // Compute strategy score (0..100)
            val rawScore = (when (config.strategy) {
                CryptoBotStrategy.SCALP_BREAKOUT -> {
                    44.0 +
                        (fastMove1mPct * 26.0) +
                        ((volRatio - 1.0) * 18.0) +
                        (dl.bullishProb * 24.0) -
                        (if (rsi > 74.0) 18.0 else 0.0)
                }

                CryptoBotStrategy.EMA_MOMENTUM -> {
                    45.0 +
                        (emaSpreadPct * 22.0) +
                        (quote.change24hPct * 2.5) +
                        ((volRatio - 1.0) * 12.0) +
                        (dl.bullishProb * 22.0)
                }

                CryptoBotStrategy.RSI_MEAN_REVERT -> {
                    val oversoldBonus = if (rsi <= 42.0) (46.0 - rsi) * 2.3 else -(rsi - 50.0) * 0.7
                    42.0 + oversoldBonus + (dl.bullishProb * 20.0) + (fastMove1mPct * 8.0)
                }

                CryptoBotStrategy.DL_NEURAL_ALPHA -> {
                    35.0 +
                        (dl.bullishProb * 55.0) +
                        (dl.predictedReturnPct * 8.0) +
                        ((volRatio - 1.0) * 10.0)
                }

                CryptoBotStrategy.TREND_RUNNER -> {
                    48.0 +
                        (dl.longTermScorePct * 0.35) +
                        (emaSpreadPct * 20.0) +
                        (quote.change24hPct * 3.0) +
                        ((volRatio - 1.0) * 14.0) +
                        (dl.bullishProb * 25.0)
                }

                CryptoBotStrategy.MACRO_ACCUMULATION -> {
                    46.0 +
                        (dl.longTermScorePct * 0.45) +
                        (dl.gainPotentialPct * 0.20) +
                        (dl.bullishProb * 30.0) +
                        (if (rsi in 35.0..62.0) 10.0 else -10.0)
                }
            } + horizonAffinity).coerceIn(5.0, 99.0)

            val isLongTradeMode = (config.tradeHorizon != CryptoTradeHorizon.INSTANT_SCALP && config.allowLongTrades) ||
                config.strategy == CryptoBotStrategy.TREND_RUNNER ||
                config.strategy == CryptoBotStrategy.MACRO_ACCUMULATION

            // Dynamic gain expansion: let high-momentum and long-trend winners run for significantly larger gains
            val momentumGainMultiplier = if (dl.bullishProb >= 0.52 && volRatio >= 1.15) 1.35 else 1.10
            val horizonTpFactor = (0.95 + 0.25 * growthHorizon.targetMult).coerceIn(0.85, 2.20) *
                momentumGainMultiplier * config.tradeHorizon.targetMult
            val effTpPct = (config.takeProfitPct * config.aggression.takeProfitMultiplier * horizonTpFactor).coerceIn(1.2, 50.0)

            // Strict loss prevention: tight on instant scalps, patient and trend-accommodating on long trades
            val horizonStopFactor = (0.80 + 0.10 * growthHorizon.stopMult).coerceIn(0.65, 1.20)
            val effTrailPct = (config.trailingStopPct * config.aggression.trailWidthMultiplier * horizonStopFactor * config.tradeHorizon.trailMult).coerceIn(0.4, 15.0)
            val maxLossAllowedPct = if (isLongTradeMode) {
                (effTrailPct * 1.5).coerceIn(2.0, 7.5)
            } else {
                min(effTrailPct, 1.65) // tight scalping loss guard
            }

            // Exit triggers: profit capture or capital defense (long trades are NOT flipped on minor micro-dips)
            val isTakeProfitHit = unrealizedPct >= effTpPct
            val isStopLossHit = unrealizedPct <= -maxLossAllowedPct
            val isEarlyProtectionExit = !isLongTradeMode && (
                (unrealizedPct <= -0.95 && dl.bearishProb > dl.bullishProb + 0.08) ||
                (unrealizedPct >= 0.40 && dl.bearishProb > dl.bullishProb + 0.15 && fastMove1mPct < -0.10)
            )

            val shouldExitFast = heldQty > 0.0 && entryPx > 0.0 && (isTakeProfitHit || isStopLossHit || isEarlyProtectionExit)

            val offset = config.aggression.scoreThresholdOffset
            val minBullProb = when (config.aggression) {
                BotAggressionLevel.CONSERVATIVE -> 0.56
                BotAggressionLevel.BALANCED -> 0.46
                BotAggressionLevel.AGGRESSIVE -> 0.40
                BotAggressionLevel.TURBO_MAX -> 0.35
            }
            // Strict entry filters to ensure high win probability and prevent bad entries
            val entryQualityOk = rsi <= 71.0 && volRatio >= 0.80 && dl.shortTermScorePct >= 50
            val canEnterFast = entryQualityOk && when (config.strategy) {
                CryptoBotStrategy.SCALP_BREAKOUT -> rawScore >= (62.0 + offset) && dl.bullishProb >= minBullProb && fastMove1mPct >= 0.05
                CryptoBotStrategy.EMA_MOMENTUM -> rawScore >= (60.0 + offset) && emaSpreadPct >= -0.04 && dl.bullishProb >= minBullProb
                CryptoBotStrategy.RSI_MEAN_REVERT -> rawScore >= (60.0 + offset) && rsi <= (if (config.aggression == BotAggressionLevel.CONSERVATIVE) 40.0 else 48.0) && dl.bullishProb >= 0.45
                CryptoBotStrategy.DL_NEURAL_ALPHA -> rawScore >= (62.0 + offset) && (dl.bullishProb > dl.bearishProb + 0.05) && dl.gainPotentialPct >= 65
                CryptoBotStrategy.TREND_RUNNER -> rawScore >= (58.0 + offset) && dl.bullishProb >= minBullProb && dl.longTermScorePct >= 50
                CryptoBotStrategy.MACRO_ACCUMULATION -> rawScore >= (56.0 + offset) && dl.bullishProb >= 0.42 && dl.gainPotentialPct >= 52
            }

            val maxPosCap = account.maxBuyTrade * (if (config.aggression == BotAggressionLevel.TURBO_MAX) 1.6 else 1.2)
            val buyActionLabel = if (isLongTradeMode) {
                if (config.tradeHorizon == CryptoTradeHorizon.LONG_INVESTMENT || config.strategy == CryptoBotStrategy.MACRO_ACCUMULATION) "LONG_BUY" else "SWING_BUY"
            } else {
                "SCALP_BUY"
            }
            val action = when {
                shouldExitFast -> if (unrealizedPct >= 0.0) "TAKE_PROFIT" else "STOP_LOSS"
                canEnterFast && (heldQty * quote.priceUsd) < maxPosCap -> buyActionLabel
                else -> "WAIT"
            }

            val scaledOrder = config.orderSizeUsd * config.aggression.sizeMultiplier
            val cappedOrderUsd = min(scaledOrder, account.maxBuyTrade)
            val reason = when (action) {
                "TAKE_PROFIT" -> "[PROMETHEUS • GAIN-LOCK] ${config.aggression.label} profit exit: open P&L ${"%+.2f".format(Locale.US, unrealizedPct)}% (Target +${"%.1f".format(Locale.US, effTpPct)}%, Trail ${"%.1f".format(Locale.US, effTrailPct)}%)."
                "STOP_LOSS" -> "[PROMETHEUS • LOSS-CUT] Protected capital: exit at ${"%+.2f".format(Locale.US, unrealizedPct)}% (Loss guard -${"%.1f".format(Locale.US, maxLossAllowedPct)}%)."
                "SWING_BUY" -> "Crypto Swing Runner [${config.tradeHorizon.shortBadge} • ${config.aggression.badgeTag}] (${rawScore.roundToInt()}/100): Multi-hour trend entry, ST ${dl.shortTermScorePct}/LT ${dl.longTermScorePct}, Target +${"%.1f".format(Locale.US, effTpPct)}%."
                "LONG_BUY" -> "Crypto Long Investment [${config.tradeHorizon.shortBadge} • ${config.aggression.badgeTag}] (${rawScore.roundToInt()}/100): Patient multi-day macro position, Pot ${dl.gainPotentialPct}%, Target +${"%.1f".format(Locale.US, effTpPct)}%."
                "SCALP_BUY" -> "${config.strategy.label} [${config.aggression.badgeTag} • ${growthHorizon.shortBadge}] (${rawScore.roundToInt()}/100): 1m ${"%+.2f".format(Locale.US, fastMove1mPct)}%, ST ${dl.shortTermScorePct}/LT ${dl.longTermScorePct}, Pot ${dl.gainPotentialPct}%."
                else -> "[${config.tradeHorizon.shortBadge} • ${config.aggression.badgeTag}] Monitoring: Score ${rawScore.roundToInt()}/100 • 1m ${"%+.2f".format(Locale.US, fastMove1mPct)}% • ST ${dl.shortTermScorePct}/LT ${dl.longTermScorePct}."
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
                    reason = reason
                )
            )
        }
        return results.sortedByDescending { it.score }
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
    val cryptoProceedsPoolUsd: Double = 0.0
)

object PortfolioAnalyticsEngine {

    fun computeAccountAssetTotals(
        cashUsd: Double,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        lockedGainsVaultUsd: Double = 0.0,
        trades: List<TradeRecord> = emptyList(),
        account: UserAccount? = null
    ): AccountAssetTotals {
        // Reconstruct fallback cost basis and realized gains separately for crypto vs stocks
        val chronological = trades.sortedWith(
            compareBy<TradeRecord> { it.createdAt?.seconds ?: 0L }.thenBy { it.createdAt?.nanoseconds ?: 0 }
        )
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

        for (pos in positions) {
            if (pos.quantity <= 0.0) continue
            val q = quotesMap[pos.symbol]
            val livePx = q?.priceUsd
                ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(pos.symbol)
            val entryPx = pos.entryPriceUsd.takeIf { it > 0.0 }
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

        val cryptoOpenPnl = cryptoVal - cryptoCost
        val cryptoPnlPct = if (cryptoCost > 0.001) (cryptoOpenPnl / cryptoCost) * 100.0 else 0.0
        val cryptoNetGain = cryptoOpenPnl + cryptoRealized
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
            val stockQuotes = MarketCatalog.STOCKS_AND_ETFS.mapNotNull { quotesMap[it.symbol]?.change24hPct }
            if (stockQuotes.isNotEmpty()) stockQuotes.average() else 0.0
        }
        val cryptoDayPct = if (cryptoVal > 0.001) {
            cryptoWeightedChg / cryptoVal
        } else {
            val cryptoQuotes = MarketCatalog.KRAKEN_CRYPTO_CATALOG.mapNotNull { quotesMap[it.symbol]?.change24hPct }
            if (cryptoQuotes.isNotEmpty()) cryptoQuotes.average() else 0.0
        }

        val holdings = cryptoVal + stockVal
        val equity = cashUsd + lockedGainsVaultUsd + holdings
        val safeEq = equity.coerceAtLeast(0.01)

        return AccountAssetTotals(
            cashUsd = cashUsd,
            cryptoTotalUsd = cryptoVal,
            cryptoCostUsd = cryptoCost,
            cryptoPnlUsd = cryptoOpenPnl,
            cryptoHeldCount = cryptoCount,
            stockTotalUsd = stockVal,
            stockCostUsd = stockCost,
            stockPnlUsd = stockOpenPnl,
            stockHeldCount = stockCount,
            totalHoldingsUsd = holdings,
            totalEquityUsd = equity,
            cryptoSharePct = (cryptoVal / safeEq) * 100.0,
            stockSharePct = (stockVal / safeEq) * 100.0,
            cashSharePct = (cashUsd / safeEq) * 100.0,
            lockedGainsVaultUsd = lockedGainsVaultUsd,
            cryptoPnlPct = cryptoPnlPct,
            cryptoRealizedPnlUsd = cryptoRealized,
            cryptoNetGainUsd = cryptoNetGain,
            cryptoNetGainPct = cryptoNetPct,
            stockPnlPct = stockPnlPct,
            stockRealizedPnlUsd = stockRealized,
            stockNetGainUsd = stockNetGain,
            stockNetGainPct = stockNetPct,
            stockDayChangePct = stockDayPct,
            cryptoDayChangePct = cryptoDayPct,
            mainWalletCashUsd = account?.cashUsd ?: cashUsd,
            cryptoBotCashUsd = account?.cryptoBotCashUsd ?: 0.0,
            expertBotCashUsd = account?.expertBotCashUsd ?: 0.0,
            jointBotCashUsd = account?.jointBotCashUsd ?: 0.0,
            jointBotAccountEnabled = account?.jointBotAccountEnabled ?: false,
            cryptoBotIncomeUsd = account?.cryptoBotIncomeUsd ?: 0.0,
            expertBotIncomeUsd = account?.expertBotIncomeUsd ?: 0.0,
            cryptoProceedsPoolUsd = account?.cryptoProceedsPoolUsd ?: 0.0
        )
    }

    fun isCryptoBotTradeReason(reason: String): Boolean {
        return reason.contains("CRYPTO-BOT", ignoreCase = true)
    }

    fun isExpertBotTradeReason(reason: String): Boolean {
        return reason.contains("PROFIT-BOT", ignoreCase = true) ||
            reason.contains("PROFIT BOT", ignoreCase = true) ||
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

    fun computeBotPnlSummary(
        botKey: String,
        botLabel: String,
        trades: List<TradeRecord>,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>
    ): LiveBotPnlSummary {
        val isTargetBot: (String) -> Boolean = if (botKey == "CRYPTO") {
            ::isCryptoBotTradeReason
        } else {
            ::isExpertBotTradeReason
        }
        val isOtherBot: (String) -> Boolean = if (botKey == "CRYPTO") {
            ::isExpertBotTradeReason
        } else {
            ::isCryptoBotTradeReason
        }

        val chronological = trades.sortedWith(
            compareBy<TradeRecord> { it.createdAt?.seconds ?: 0L }.thenBy { it.createdAt?.nanoseconds ?: 0 }
        )

        val openQtyBySym = mutableMapOf<String, Double>()
        val avgCostBySym = mutableMapOf<String, Double>()
        val realizedBySym = mutableMapOf<String, Double>()
        val feesBySym = mutableMapOf<String, Double>()
        val winsBySym = mutableMapOf<String, Int>()
        val lossesBySym = mutableMapOf<String, Int>()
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
            val explicitTarget = isTargetBot(t.reason)
            val explicitOther = isOtherBot(t.reason)

            if (t.action.equals("BUY", ignoreCase = true)) {
                if (explicitTarget) {
                    touchedSymbols.add(sym)
                    val prevQty = openQtyBySym[sym] ?: 0.0
                    val prevAvg = avgCostBySym[sym] ?: 0.0
                    val newQty = prevQty + t.quantity
                    val newAvg = if (newQty > 0.0) {
                        ((prevQty * prevAvg) + (t.quantity * t.priceUsd)) / newQty
                    } else {
                        t.priceUsd
                    }
                    openQtyBySym[sym] = newQty
                    avgCostBySym[sym] = newAvg
                    totalBuys++
                    totalVolume += t.valueUsd
                    totalFees += t.feeUsd
                    feesBySym[sym] = (feesBySym[sym] ?: 0.0) + t.feeUsd
                }
            } else if (t.action.equals("SELL", ignoreCase = true)) {
                val trackedOpen = openQtyBySym[sym] ?: 0.0
                val isAttributedRiskExit = !explicitOther && isAutoRiskExitReason(t.reason) && trackedOpen > 0.000001
                if (explicitTarget || isAttributedRiskExit) {
                    touchedSymbols.add(sym)
                    val ratio = if (!explicitTarget && t.quantity > 0.0) {
                        (min(trackedOpen, t.quantity) / t.quantity).coerceIn(0.0, 1.0)
                    } else {
                        1.0
                    }
                    val closedQty = min(trackedOpen, t.quantity * ratio)
                    openQtyBySym[sym] = max(0.0, trackedOpen - closedQty)

                    val pnl = t.realizedPnlUsd * ratio
                    val fee = t.feeUsd * ratio
                    lifetimeRealized += pnl
                    totalFees += fee
                    totalVolume += t.valueUsd * ratio
                    totalSells++

                    realizedBySym[sym] = (realizedBySym[sym] ?: 0.0) + pnl
                    feesBySym[sym] = (feesBySym[sym] ?: 0.0) + fee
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
                    matchedClosedTrades.add(t.copy(realizedPnlUsd = pnl, feeUsd = fee))
                }
            }
        }

        // Pull live unrealized open P&L from live 1m quotes on every active bot position
        var liveUnrealized = 0.0
        var openVal = 0.0
        var openWinsUsd = 0.0
        var openLossesUsd = 0.0
        val assetRows = ArrayList<AssetPnlBreakdown>(touchedSymbols.size)

        for (sym in touchedSymbols) {
            val pos = positions.firstOrNull { it.symbol == sym }
            val actualHeld = pos?.quantity ?: 0.0
            val botOpen = min(openQtyBySym[sym] ?: 0.0, actualHeld)
            val entryPx = avgCostBySym[sym]?.takeIf { it > 0.0 }
                ?: pos?.entryPriceUsd?.takeIf { it > 0.0 }
                ?: 0.0
            val livePx = quotesMap[sym]?.priceUsd
                ?: pos?.entryPriceUsd?.takeIf { it > 0.0 }
                ?: MarketCatalog.getBaselinePrice(sym)
            val unreal = if (botOpen > 0.000001 && entryPx > 0.0) {
                (livePx - entryPx) * botOpen
            } else {
                0.0
            }
            if (botOpen > 0.000001) {
                liveUnrealized += unreal
                openVal += botOpen * livePx
                if (unreal >= 0.0) openWinsUsd += unreal else openLossesUsd += abs(unreal)
            }
            val symRealized = realizedBySym[sym] ?: 0.0
            val openCostBasis = if (botOpen > 0.000001 && entryPx > 0.0) botOpen * entryPx else 0.0
            val symNet = unreal + symRealized
            val symBoughtUsd = matchedClosedTrades.filter { it.symbol == sym }.sumOf { it.valueUsd }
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
            updatedTimeLabel = TimeFmt.time()
        )
    }

    fun computeLivePnlSummary(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>,
        quotesMap: Map<String, MarketQuoteSummary>,
        totalEquityUsd: Double
    ): LivePnlSummary {
        val startingBase = account.startingBalanceUsd.takeIf { it > 0.0 } ?: 1000.0
        val closedSells = trades.filter { it.action == "SELL" }

        var realizedSum = 0.0
        var grossWins = 0.0
        var grossLosses = 0.0
        var winCount = 0
        var lossCount = 0
        var bestSym = "—"
        var bestPnl = 0.0
        var worstSym = "—"
        var worstPnl = 0.0

        for (t in closedSells) {
            val pnl = t.realizedPnlUsd
            realizedSum += pnl
            if (pnl >= 0.0) {
                grossWins += pnl
                winCount++
            } else {
                grossLosses += abs(pnl)
                lossCount++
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

        val expertBotSummary = computeBotPnlSummary(
            botKey = "EXPERT",
            botLabel = "Expert Bot",
            trades = trades,
            positions = positions,
            quotesMap = quotesMap
        )
        val cryptoBotSummary = computeBotPnlSummary(
            botKey = "CRYPTO",
            botLabel = "Crypto Bot",
            trades = trades,
            positions = positions,
            quotesMap = quotesMap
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
        val symbolsSet = (positions.map { it.symbol } + trades.map { it.symbol }).distinct()
        val breakdowns = ArrayList<AssetPnlBreakdown>(symbolsSet.size)

        for (sym in symbolsSet) {
            val isCrypto = MarketCatalog.isCryptoSymbol(sym)
            val pos = positions.firstOrNull { it.symbol == sym }
            val qty = pos?.quantity ?: 0.0
            val entry = pos?.entryPriceUsd ?: 0.0
            val curPx = quotesMap[sym]?.priceUsd ?: entry.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(sym)
            val unreal = if (qty > 0.0 && entry > 0.0) (curPx - entry) * qty else 0.0
            if (qty > 0.0) unrealizedSum += unreal

            val symTrades = trades.filter { it.symbol == sym }
            val symSells = symTrades.filter { it.action == "SELL" }
            val symBuysCost = symTrades.filter { it.action == "BUY" }.sumOf { it.valueUsd }
            val symRealized = symSells.sumOf { it.realizedPnlUsd }
            val symFees = symTrades.sumOf { it.feeUsd }
            val symWins = symSells.count { it.realizedPnlUsd >= 0.0 }
            val symLosses = symSells.count { it.realizedPnlUsd < 0.0 }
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

            if (qty > 0.0 || symTrades.isNotEmpty()) {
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

        val totalFees = trades.sumOf { it.feeUsd }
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

        // Max Peak-to-Trough Drawdown across equity curve
        var peakEq = startingBase
        var maxDdPct = 0.0
        val curveValues = equityHistory.map { it.equityUsd } + totalEquityUsd
        for (eq in curveValues) {
            if (eq > peakEq) peakEq = eq
            if (peakEq > 0.0) {
                val dd = ((peakEq - eq) / peakEq) * 100.0
                if (dd > maxDdPct) maxDdPct = dd
            }
        }

        // Add open unrealized gains/losses to gross buckets for live view clarity
        val netTotalPnl = totalEquityUsd - startingBase
        val netTotalPct = (netTotalPnl / startingBase) * 100.0

        val stockNetPnl = stockUnreal + stockRealized
        val stockDenom = max(stockOpenCost, stockBuyCost)
        val stockNetPct = if (stockDenom > 0.001) (stockNetPnl / stockDenom) * 100.0 else 0.0

        val cryptoNetPnl = cryptoUnreal + cryptoRealized
        val cryptoDenom = max(cryptoOpenCost, cryptoBuyCost)
        val cryptoNetPct = if (cryptoDenom > 0.001) (cryptoNetPnl / cryptoDenom) * 100.0 else 0.0

        return LivePnlSummary(
            netTotalPnlUsd = netTotalPnl,
            netTotalPnlPct = netTotalPct,
            realizedPnlUsd = realizedSum,
            unrealizedPnlUsd = unrealizedSum,
            grossGainsUsd = grossWins + max(0.0, unrealizedSum),
            grossLossesUsd = grossLosses + max(0.0, -unrealizedSum),
            totalFeesUsd = totalFees,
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
            updatedTimeLabel = TimeFmt.time(),
            stockNetPnlUsd = stockNetPnl,
            stockNetPnlPct = stockNetPct,
            cryptoNetPnlUsd = cryptoNetPnl,
            cryptoNetPnlPct = cryptoNetPct
        )
    }
}
