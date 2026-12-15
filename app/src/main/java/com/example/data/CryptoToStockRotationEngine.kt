package com.example.data

import android.content.Context
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CryptoToStockRotationPlan(
    val sourceCryptoSymbol: String,
    val sourcePositionUsd: Double,
    val sellUnits: Double,
    val sellUsd: Double,
    val targetStockSymbol: String,
    val targetExecutionTicker: String,
    val targetVenueLabel: String, // "KRAKEN_XSTOCKS" or "ALPACA"
    val routeDecision: DualVenueRouteDecision,
    val sourceExpectedGainPct: Double,
    val targetExpectedGainPct: Double,
    val totalFrictionAndTaxPct: Double,
    val netAlphaAdvantagePct: Double,
    val hifoTaxPreview: PreTradeSellTaxPreview,
    val cryptoWashAdvisory: String?,
    val targetBuyUsd: Double,
    val rationale: String
)

data class PreTradeSellTaxPreview(
    val estimatedFeeUsd: Double,
    val estimatedTaxImpactUsd: Double = 0.0,
    val washSaleOverlapWarning: String? = null,
    val netAfterTaxProceedsUsd: Double
)

object CryptoToStockRotationPreferences {
    private const val PREFS_NAME = "alphanode_crypto_stock_rotation_prefs"
    private const val KEY_ENABLED = "auto_crypto_to_stock_rotation_enabled"
    private const val KEY_LAST_ROTATION_MS = "last_crypto_to_stock_rotation_ms"
    const val ROTATION_COOLDOWN_MS = 15L * 60_000L

    private fun scopedKey(base: String, uid: String?): String =
        if (uid.isNullOrBlank()) base else "${base}_$uid"

    fun isRotationEnabled(context: Context, uid: String? = null): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_ENABLED, uid).takeIf { prefs.contains(it) } ?: KEY_ENABLED
        return prefs.getBoolean(key, true)
    }

    fun setRotationEnabled(context: Context, enabled: Boolean, uid: String? = null) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(scopedKey(KEY_ENABLED, uid), enabled)
            .apply()
    }

    fun getLastRotationEpochMs(context: Context, uid: String? = null): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = scopedKey(KEY_LAST_ROTATION_MS, uid).takeIf { prefs.contains(it) } ?: KEY_LAST_ROTATION_MS
        return prefs.getLong(key, 0L)
    }

    fun markRotationExecuted(
        context: Context,
        epochMs: Long = System.currentTimeMillis(),
        uid: String? = null
    ) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(scopedKey(KEY_LAST_ROTATION_MS, uid), epochMs)
            .apply()
    }

    fun isCooldownActive(
        context: Context,
        uid: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val last = getLastRotationEpochMs(context, uid)
        if (last <= 0L) return false
        return (nowEpochMs - last) in 0L until ROTATION_COOLDOWN_MS
    }
}

/**
 * Autonomous capital-rotation engine converting lower-momentum or lagging Crypto holdings into
 * higher-conviction US Stocks/ETFs via Kraken xStocks (24/7 tokenized equities) or Alpaca
 * Brokerage whenever expected alpha clears round-trip fees, slippage, while
 * strictly enforcing the IRS 30-day Wash-Sale hard lock on Stocks and advisory tracking on Crypto.
 */
object CryptoToStockRotationEngine {

    val DEFAULT_STOCK_CANDIDATES: List<String> = listOf(
        "NVDA", "AAPL", "MSFT", "GOOGL", "AMZN", "META", "TSLA", "PLTR", "SPY", "QQQ"
    )

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    fun evaluateBestRotation(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        dlTelemetryMap: Map<String, DeepLearningTelemetry> = emptyMap(),
        expectedGainOverrides: Map<String, Double> = emptyMap(),
        stockCandidates: List<String> = DEFAULT_STOCK_CANDIDATES,
        krakenLiveMode: Boolean = false,
        krakenConfigured: Boolean = false,
        alpacaConfigured: Boolean = false,
        alpacaLiveEnabled: Boolean = false,
        krakenXStocksEnabled: Boolean = false,
        stockSessionRegime: StockSessionRegime = StockExecutionSessionRouter.resolveSessionRegime(
            clockOverride = AlpacaBrokerClient.lastClockFlow.value
        ),
        brokerAudit: BrokerExecutionAuditSummary? = null,
        minNetAlphaHurdlePct: Double = 2.0,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CryptoToStockRotationPlan? {
        if (positions.isEmpty() || stockCandidates.isEmpty()) return null

        val cryptoSources = positions.filter { pos ->
            val sym = MarketCatalog.cleanSymbol(pos.symbol)
            MarketCatalog.isCryptoSymbol(sym) &&
                !MarketCatalog.isCryptoDollarSymbol(sym) &&
                pos.quantity > 0.0 &&
                !pos.isUserManualOnly
        }
        if (cryptoSources.isEmpty()) return null

        val totalEqUsd = max(
            100.0,
            BotAccountLedger.totalTradableUsdIncludingBots(account, positions, quotesMap) +
                positions.sumOf { pos ->
                    val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                    max(0.0, pos.quantity * px)
                }
        )

        fun estimateExpectedGainPct(symbol: String, quote: MarketQuoteSummary, pos: PortfolioPosition?): Double {
            expectedGainOverrides[symbol]?.let { return it }
            dlTelemetryMap[symbol]?.let { tel ->
                return if (tel.predictedReturnPct != 0.0) tel.predictedReturnPct else tel.netExpectedValuePct
            }
            if (quote.recentCandles.size >= 6) {
                val dl = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                    quote = quote,
                    position = pos,
                    account = account,
                    totalEquityUsd = totalEqUsd,
                    availableCashUsd = max(10.0, account.cashUsd)
                )
                return max(dl.predictedReturnPct, dl.netExpectedValuePct)
            }
            val rsiBonus = when {
                (quote.rsi14 ?: 50.0) in 42.0..62.0 -> 1.2
                (quote.rsi14 ?: 50.0) > 74.0 -> -1.5
                else -> 0.4
            }
            return (quote.change24hPct * 0.45) + ((quote.volumeRatio - 1.0) * 1.1) + rsiBonus
        }

        var bestPlan: CryptoToStockRotationPlan? = null
        var bestEdge = Double.NEGATIVE_INFINITY

        for (sourcePos in cryptoSources) {
            val sourceSym = MarketCatalog.cleanSymbol(sourcePos.symbol)
            val sourceQuote = quotesMap[sourceSym] ?: continue
            val sourcePrice = sourceQuote.priceUsd
            if (sourcePrice <= 0.0) continue

            val sourcePosUsd = sourcePos.quantity * sourcePrice
            if (sourcePosUsd < 12.0) continue // Protect against sub-$10 Kraken dust churn

            val halfSlice = sourcePosUsd * 0.50
            val targetSliceUsd = when {
                halfSlice < 10.50 -> min(sourcePosUsd, max(12.0, account.maxBuyTrade))
                else -> min(sourcePosUsd, min(max(12.0, account.maxBuyTrade), halfSlice))
            }
            if (targetSliceUsd < 10.0) continue

            val sellUnits = (targetSliceUsd / sourcePrice).coerceAtMost(sourcePos.quantity)
            val actualSellUsd = sellUnits * sourcePrice

            val feeUsd = round2(actualSellUsd * (account.feePercent / 100.0).coerceIn(0.0001, 0.01))
            val netProceeds = round2(actualSellUsd - feeUsd)
            val hifoPreview = PreTradeSellTaxPreview(
                estimatedFeeUsd = feeUsd,
                estimatedTaxImpactUsd = 0.0,
                washSaleOverlapWarning = null,
                netAfterTaxProceedsUsd = netProceeds
            )

            // Advisory wash check on crypto (warn only, never blocks 24/7 execution)
            val cryptoWashEval = PrometheusDisciplinedAllocator.evaluateWashSaleGuard(
                symbol = sourceSym,
                trades = trades,
                nowEpochMs = nowEpochMs
            )
            val cryptoWashNote = hifoPreview.washSaleOverlapWarning
                ?: cryptoWashEval.reason.takeIf { cryptoWashEval.isAdvisoryOnly && it.isNotBlank() }

            val sourceExpPct = estimateExpectedGainPct(sourceSym, sourceQuote, sourcePos)

            for (rawTarget in stockCandidates) {
                val targetSym = MarketCatalog.cleanSymbol(rawTarget)
                if (targetSym.isBlank() || MarketCatalog.isCryptoSymbol(targetSym)) continue
                val targetQuote = quotesMap[targetSym] ?: continue
                if (targetQuote.priceUsd <= 0.0) continue

                // Rule: Hard block 30-day Wash-Sale Guard on Stock/ETF targets
                val stockWashEval = PrometheusDisciplinedAllocator.evaluateWashSaleGuard(
                    symbol = targetSym,
                    trades = trades,
                    nowEpochMs = nowEpochMs
                )
                if (stockWashEval.isBlocked) continue

                val route = DualVenueExecutionAndTransferEngine.selectBestExecutionVenue(
                    symbol = targetSym,
                    quote = targetQuote,
                    krakenLiveMode = krakenLiveMode,
                    krakenConfigured = krakenConfigured,
                    alpacaConfigured = alpacaConfigured,
                    alpacaLiveEnabled = alpacaLiveEnabled,
                    krakenXStocksEnabled = krakenXStocksEnabled,
                    brokerAudit = brokerAudit,
                    stockSessionRegime = stockSessionRegime
                )

                val canRouteKrakenXStock = route.selectedVenue == ExecutionBrokerVenue.KRAKEN &&
                    KrakenExchangeClient.supportsTokenizedEquity(targetSym)
                val canRouteAlpaca = route.selectedVenue == ExecutionBrokerVenue.ALPACA &&
                    stockSessionRegime.isOrderWindowOpen &&
                    (!krakenLiveMode || alpacaConfigured)

                if (!canRouteKrakenXStock && !canRouteAlpaca) continue

                val targetPos = positions.firstOrNull { MarketCatalog.cleanSymbol(it.symbol) == targetSym }
                val targetExpPct = estimateExpectedGainPct(targetSym, targetQuote, targetPos)

                val roundTripFeeUsd = hifoPreview.estimatedFeeUsd * 2.0
                val feeAndSlipPct = ((roundTripFeeUsd / max(1.0, actualSellUsd)) * 100.0) +
                    (route.estimatedDragBps / 100.0)
                val taxOwedUsd = max(0.0, hifoPreview.estimatedTaxImpactUsd)
                val taxDragPct = (taxOwedUsd / max(1.0, actualSellUsd)) * 100.0
                val totalFrictionPct = round2(feeAndSlipPct + taxDragPct)

                val rawSpreadPct = targetExpPct - sourceExpPct
                val netEdgePct = round2(rawSpreadPct - totalFrictionPct)
                if (netEdgePct < minNetAlphaHurdlePct) continue

                val buyBudgetUsd = round2(
                    min(
                        hifoPreview.netAfterTaxProceedsUsd.takeIf { it >= 1.0 } ?: (actualSellUsd - hifoPreview.estimatedFeeUsd),
                        actualSellUsd * 0.98
                    )
                )
                if (buyBudgetUsd < 1.0) continue
                if (canRouteKrakenXStock && buyBudgetUsd < 10.0) continue

                if (netEdgePct > bestEdge) {
                    bestEdge = netEdgePct
                    val venueLabel = if (canRouteKrakenXStock) "KRAKEN_XSTOCKS" else "ALPACA"
                    val rationale = buildString {
                        append("Rotate $sourceSym -> $targetSym via $venueLabel ")
                        append("(${route.executionTicker}): ")
                        append("Target +${"%.2f".format(Locale.US, targetExpPct)}% vs ")
                        append("Crypto ${"%+.2f".format(Locale.US, sourceExpPct)}% ")
                        append("= Net Alpha +${"%.2f".format(Locale.US, netEdgePct)}% ")
                        append("after ${"%.2f".format(Locale.US, totalFrictionPct)}% fee+HIFO tax drag")
                        if (!cryptoWashNote.isNullOrBlank()) {
                            append(" • Advisory: Crypto wash tracked")
                        }
                    }
                    bestPlan = CryptoToStockRotationPlan(
                        sourceCryptoSymbol = sourceSym,
                        sourcePositionUsd = round2(sourcePosUsd),
                        sellUnits = sellUnits,
                        sellUsd = round2(actualSellUsd),
                        targetStockSymbol = targetSym,
                        targetExecutionTicker = route.executionTicker,
                        targetVenueLabel = venueLabel,
                        routeDecision = route,
                        sourceExpectedGainPct = round2(sourceExpPct),
                        targetExpectedGainPct = round2(targetExpPct),
                        totalFrictionAndTaxPct = totalFrictionPct,
                        netAlphaAdvantagePct = netEdgePct,
                        hifoTaxPreview = hifoPreview,
                        cryptoWashAdvisory = cryptoWashNote,
                        targetBuyUsd = buyBudgetUsd,
                        rationale = rationale
                    )
                }
            }
        }
        return bestPlan
    }
}
