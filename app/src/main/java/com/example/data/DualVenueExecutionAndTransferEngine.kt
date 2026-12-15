package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CrossBrokerTransferDirection(val label: String, val shortBadge: String) {
    KRAKEN_TO_ALPACA("Kraken → Alpaca", "KR → ALP"),
    ALPACA_TO_KRAKEN("Alpaca → Kraken", "ALP → KR");

    fun flipped(): CrossBrokerTransferDirection =
        if (this == KRAKEN_TO_ALPACA) ALPACA_TO_KRAKEN else KRAKEN_TO_ALPACA
}

enum class CrossBrokerTransferRail(val label: String, val badge: String) {
    PAPER_CAPITAL_SPLIT("Paper Capital Split", "PAPER SPLIT"),
    STABLECOIN_USDC_BRIDGE("Live USDC Bridge", "USDC RAIL"),
    GUIDED_ACH_REBALANCE("Tracked Live USD Sweep", "USD SWEEP")
}

data class CrossBrokerTransferPreFlight(
    val approved: Boolean,
    val direction: CrossBrokerTransferDirection,
    val rail: CrossBrokerTransferRail,
    val assetSymbol: String,
    val requestedUsd: Double,
    val estimatedFeeUsd: Double,
    val maxTransferableUsd: Double,
    val prometheusVerdict: String,
    val rejectionReason: String? = null
)

data class CrossBrokerTransferRecord(
    val id: String,
    val timestampMs: Long,
    val timeLabel: String,
    val direction: CrossBrokerTransferDirection,
    val rail: CrossBrokerTransferRail,
    val assetSymbol: String,
    val amountUsd: Double,
    val feeUsd: Double,
    val txReference: String,
    val status: String,
    val prometheusVerdict: String
)

data class CrossBrokerAllocationState(
    val paperKrakenShareRatio: Double = 0.50, // 0.10..0.90 split of Paper tradable wallet cash
    val totalKrakenToAlpacaUsd: Double = 0.0,
    val totalAlpacaToKrakenUsd: Double = 0.0,
    val transferHistory: List<CrossBrokerTransferRecord> = emptyList()
) {
    val paperAlpacaShareRatio: Double
        get() = (1.0 - paperKrakenShareRatio).coerceIn(0.10, 0.90)
}

data class DualVenueRouteDecision(
    val symbol: String,
    val assetClassLabel: String, // "CRYPTO", "STOCK", or "ETF"
    val selectedVenue: ExecutionBrokerVenue,
    val alternateVenue: ExecutionBrokerVenue?,
    val executionTicker: String,
    val estimatedDragBps: Double,
    val routeReason: String
)

/**
 * Coordinates bidirectional capital transfers between Kraken and Alpaca alongside
 * best-execution multi-asset routing across Crypto, Stocks, and ETFs.
 */
object DualVenueExecutionAndTransferEngine {

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    fun classifyAssetClass(symbol: String): String {
        val clean = MarketCatalog.cleanSymbol(symbol)
        return when {
            MarketCatalog.isCryptoSymbol(clean) -> "CRYPTO"
            MarketCatalog.isEtfSymbol(clean) -> "ETF"
            else -> "STOCK"
        }
    }

    /**
     * Selects optimal execution venue between Kraken and Alpaca for Crypto, Stocks, and ETFs
     * based on asset availability, live/paper configuration, market hours, and measured broker drag.
     */
    fun selectBestExecutionVenue(
        symbol: String,
        quote: MarketQuoteSummary?,
        krakenLiveMode: Boolean,
        krakenConfigured: Boolean,
        alpacaConfigured: Boolean,
        alpacaLiveEnabled: Boolean,
        krakenXStocksEnabled: Boolean = false,
        brokerAudit: BrokerExecutionAuditSummary? = null,
        stockSessionRegime: StockSessionRegime = StockExecutionSessionRouter.resolveSessionRegime(
            clockOverride = AlpacaBrokerClient.lastClockFlow.value
        )
    ): DualVenueRouteDecision {
        val clean = MarketCatalog.cleanSymbol(symbol)
        val assetClass = classifyAssetClass(clean)
        val krakenStat = brokerAudit?.venueRows?.firstOrNull { it.broker == ExecutionBrokerVenue.KRAKEN }
        val alpacaStat = brokerAudit?.venueRows?.firstOrNull { it.broker == ExecutionBrokerVenue.ALPACA }

        val krakenDrag = krakenStat?.totalExecutionDragBps?.takeIf { krakenStat.fillCount > 0 } ?: 16.0
        val alpacaDrag = alpacaStat?.totalExecutionDragBps?.takeIf { alpacaStat.fillCount > 0 } ?: 6.0

        if (assetClass == "CRYPTO") {
            val useAlpacaCrypto = !krakenLiveMode && !krakenConfigured && alpacaConfigured &&
                alpacaDrag < krakenDrag && clean in setOf("BTC", "ETH", "SOL", "USDC", "USDT", "DOGE", "AVAX", "LINK")
            val chosen = if (useAlpacaCrypto) ExecutionBrokerVenue.ALPACA else ExecutionBrokerVenue.KRAKEN
            val alt = if (alpacaConfigured) ExecutionBrokerVenue.ALPACA else null
            return DualVenueRouteDecision(
                symbol = clean,
                assetClassLabel = "CRYPTO",
                selectedVenue = chosen,
                alternateVenue = if (chosen == ExecutionBrokerVenue.KRAKEN) alt else ExecutionBrokerVenue.KRAKEN,
                executionTicker = if (chosen == ExecutionBrokerVenue.KRAKEN) {
                    KrakenExchangeClient.toWsPairSymbol(clean)
                } else {
                    "$clean/USD"
                },
                estimatedDragBps = if (chosen == ExecutionBrokerVenue.KRAKEN) krakenDrag else alpacaDrag,
                routeReason = if (chosen == ExecutionBrokerVenue.KRAKEN) {
                    "24/7 Kraken Spot (${"%.1f".format(Locale.US, krakenDrag)} bps est. drag)"
                } else {
                    "Alpaca Crypto Fallback (${"%.1f".format(Locale.US, alpacaDrag)} bps est. drag)"
                }
            )
        }

        // STOCK or ETF: Alpaca handles regular/extended US market hours directly;
        // Kraken xStocks tokenized equities can execute 24/7 when user opts into eligible non-U.S. xStocks.
        val xStockPair = KrakenExchangeClient.KRAKEN_XSTOCKS_PAIRS[clean]
        val preferKrakenXStock = krakenXStocksEnabled &&
            xStockPair != null &&
            (!stockSessionRegime.isOrderWindowOpen || (!alpacaConfigured && krakenConfigured))

        val selected = if (preferKrakenXStock) ExecutionBrokerVenue.KRAKEN else ExecutionBrokerVenue.ALPACA
        val alt = when {
            selected == ExecutionBrokerVenue.ALPACA && krakenXStocksEnabled && xStockPair != null -> ExecutionBrokerVenue.KRAKEN
            selected == ExecutionBrokerVenue.KRAKEN && alpacaConfigured -> ExecutionBrokerVenue.ALPACA
            else -> null
        }
        val ticker = if (selected == ExecutionBrokerVenue.KRAKEN && xStockPair != null) xStockPair else clean
        val drag = if (selected == ExecutionBrokerVenue.KRAKEN) krakenDrag else alpacaDrag
        val reason = if (selected == ExecutionBrokerVenue.KRAKEN) {
            "Kraken xStocks ($xStockPair • overnight/eligible routing)"
        } else {
            val envTag = if (alpacaLiveEnabled) "Alpaca Live" else "Alpaca"
            "$envTag ${stockSessionRegime.shortBadge} (${"%.1f".format(Locale.US, drag)} bps est. drag)"
        }

        return DualVenueRouteDecision(
            symbol = clean,
            assetClassLabel = assetClass,
            selectedVenue = selected,
            alternateVenue = alt,
            executionTicker = ticker,
            estimatedDragBps = drag,
            routeReason = reason
        )
    }

    /**
     * Prometheus evaluates every Kraken <-> Alpaca transfer request before execution to protect
     * liquidity cash cushions, enforce Live vs. Paper segregation, and validate destination details.
     */
    fun evaluateTransferPreFlight(
        direction: CrossBrokerTransferDirection,
        rail: CrossBrokerTransferRail,
        requestedUsd: Double,
        assetSymbol: String,
        destinationOrKey: String,
        capitalSplits: CapitalModeSplits,
        allocationState: CrossBrokerAllocationState,
        personalityState: PrometheusPersonalityState,
        disciplineSnapshot: PrometheusDisciplineSnapshot,
        drawdownBreaker: DrawdownCircuitBreakerState? = null
    ): CrossBrokerTransferPreFlight {
        val cleanAmt = round2(max(0.0, requestedUsd))
        val cleanAsset = MarketCatalog.cleanSymbol(assetSymbol).ifBlank {
            if (rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE) "USDC" else "USD"
        }

        if (cleanAmt < 1.0) {
            return CrossBrokerTransferPreFlight(
                approved = false,
                direction = direction,
                rail = rail,
                assetSymbol = cleanAsset,
                requestedUsd = cleanAmt,
                estimatedFeeUsd = 0.0,
                maxTransferableUsd = 0.0,
                prometheusVerdict = "${personalityState.mood.emoji} Hold: transfer must be at least \$1.00.",
                rejectionReason = "Enter a transfer amount of \$1.00 or higher."
            )
        }

        if (drawdownBreaker != null && DrawdownCircuitBreaker.blocksBuyOrders(drawdownBreaker) &&
            rail != CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT
        ) {
            return CrossBrokerTransferPreFlight(
                approved = false,
                direction = direction,
                rail = rail,
                assetSymbol = cleanAsset,
                requestedUsd = cleanAmt,
                estimatedFeeUsd = 0.0,
                maxTransferableUsd = 0.0,
                prometheusVerdict = "🛡️ Prometheus Guardrail: Drawdown Breaker active — holding live cross-venue sweep.",
                rejectionReason = "Drawdown Circuit Breaker is tripped; pause live transfers until capital shield resets."
            )
        }

        val sourceCapUsd = when (rail) {
            CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT -> {
                val totalPaper = capitalSplits.paperTotalTradableUsd.coerceAtLeast(0.0)
                if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                    round2(totalPaper * allocationState.paperKrakenShareRatio)
                } else {
                    round2(totalPaper * allocationState.paperAlpacaShareRatio)
                }
            }
            CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE -> {
                if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                    capitalSplits.krakenLiveCryptoDollarUsd.takeIf { it > 0.0 }
                        ?: capitalSplits.krakenLiveTotalCashUsd
                } else {
                    capitalSplits.alpacaLiveTradableUsd
                }
            }
            CrossBrokerTransferRail.GUIDED_ACH_REBALANCE -> {
                if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                    capitalSplits.krakenLiveTotalCashUsd.takeIf { capitalSplits.krakenLiveActive }
                        ?: capitalSplits.paperTotalTradableUsd
                } else {
                    capitalSplits.alpacaLiveTradableUsd.takeIf { capitalSplits.alpacaLiveActive }
                        ?: capitalSplits.paperTotalTradableUsd
                }
            }
        }

        if (rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE && destinationOrKey.isBlank()) {
            val neededLabel = if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                "allowlisted Kraken withdrawal key name (e.g. Alpaca-USDC)"
            } else {
                "Kraken $cleanAsset deposit address"
            }
            return CrossBrokerTransferPreFlight(
                approved = false,
                direction = direction,
                rail = rail,
                assetSymbol = cleanAsset,
                requestedUsd = cleanAmt,
                estimatedFeeUsd = 0.0,
                maxTransferableUsd = sourceCapUsd,
                prometheusVerdict = "${personalityState.mood.emoji} Missing destination address/key for live bridge.",
                rejectionReason = "Provide your $neededLabel for live $cleanAsset bridge settlement."
            )
        }

        val feeUsd = when (rail) {
            CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT -> 0.0
            CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE -> round2(min(4.50, max(0.35, cleanAmt * 0.001)))
            CrossBrokerTransferRail.GUIDED_ACH_REBALANCE -> 0.0
        }

        if (cleanAmt + feeUsd > sourceCapUsd + 0.01) {
            return CrossBrokerTransferPreFlight(
                approved = false,
                direction = direction,
                rail = rail,
                assetSymbol = cleanAsset,
                requestedUsd = cleanAmt,
                estimatedFeeUsd = feeUsd,
                maxTransferableUsd = sourceCapUsd,
                prometheusVerdict = "${personalityState.mood.emoji} Source pool cap (\$${"%.2f".format(Locale.US, sourceCapUsd)}) exceeded.",
                rejectionReason = "Source venue (${direction.label.substringBefore(" →")}) has \$${"%.2f".format(Locale.US, sourceCapUsd)} available for ${rail.label}."
            )
        }

        val defensiveNote = if (personalityState.mood.isDefensive && direction == CrossBrokerTransferDirection.ALPACA_TO_KRAKEN) {
            "Mood note: ${personalityState.mood.displayTitle} prefers keeping balanced ETF liquidity on Alpaca; transfer approved within guardrails."
        } else {
            "${personalityState.mood.emoji} Prometheus approved ${direction.label} (\$${"%.2f".format(Locale.US, cleanAmt)} via ${rail.badge})."
        }

        return CrossBrokerTransferPreFlight(
            approved = true,
            direction = direction,
            rail = rail,
            assetSymbol = cleanAsset,
            requestedUsd = cleanAmt,
            estimatedFeeUsd = feeUsd,
            maxTransferableUsd = sourceCapUsd,
            prometheusVerdict = defensiveNote
        )
    }

    fun applyPaperSplitTransfer(
        current: CrossBrokerAllocationState,
        direction: CrossBrokerTransferDirection,
        amountUsd: Double,
        totalPaperPoolUsd: Double,
        timeLabel: String,
        prometheusVerdict: String
    ): Pair<CrossBrokerAllocationState, CrossBrokerTransferRecord> {
        val safeTotal = max(1.0, totalPaperPoolUsd)
        val currentKrakenUsd = safeTotal * current.paperKrakenShareRatio
        val delta = if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) -amountUsd else amountUsd
        val nextKrakenUsd = (currentKrakenUsd + delta).coerceIn(safeTotal * 0.05, safeTotal * 0.95)
        val nextRatio = (nextKrakenUsd / safeTotal).coerceIn(0.05, 0.95)

        val record = CrossBrokerTransferRecord(
            id = "xbr_${System.currentTimeMillis()}",
            timestampMs = System.currentTimeMillis(),
            timeLabel = timeLabel,
            direction = direction,
            rail = CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT,
            assetSymbol = "USD",
            amountUsd = round2(amountUsd),
            feeUsd = 0.0,
            txReference = "PAPER-SPLIT-${direction.shortBadge}",
            status = "COMPLETED",
            prometheusVerdict = prometheusVerdict
        )
        val nextState = current.copy(
            paperKrakenShareRatio = nextRatio,
            totalKrakenToAlpacaUsd = round2(
                current.totalKrakenToAlpacaUsd + if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) amountUsd else 0.0
            ),
            totalAlpacaToKrakenUsd = round2(
                current.totalAlpacaToKrakenUsd + if (direction == CrossBrokerTransferDirection.ALPACA_TO_KRAKEN) amountUsd else 0.0
            ),
            transferHistory = (listOf(record) + current.transferHistory).take(20)
        )
        return nextState to record
    }
}

object CrossBrokerTransferStore {
    private const val PREFS_NAME = "alphanode_cross_broker_transfer_prefs"
    private val cache = ConcurrentHashMap<String, CrossBrokerAllocationState>()

    private fun keyFor(uid: String?): String = "xbroker_${SyncDiagnostics.scopeKeyForUid(uid)}"

    fun load(context: Context, uid: String?): CrossBrokerAllocationState {
        val key = keyFor(uid)
        cache[key]?.let { return it }

        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null)
        val parsed = if (raw.isNullOrBlank()) CrossBrokerAllocationState() else decode(raw)
        cache[key] = parsed
        return parsed
    }

    fun save(context: Context, state: CrossBrokerAllocationState, uid: String?) {
        val key = keyFor(uid)
        cache[key] = state
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, encode(state))
            .apply()
    }

    fun clearCacheForTest(uid: String? = null) {
        if (uid == null) cache.clear() else cache.remove(keyFor(uid))
    }

    private fun encode(s: CrossBrokerAllocationState): String {
        val obj = JSONObject()
        obj.put("krakenRatio", s.paperKrakenShareRatio)
        obj.put("totK2A", s.totalKrakenToAlpacaUsd)
        obj.put("totA2K", s.totalAlpacaToKrakenUsd)
        val arr = JSONArray()
        for (r in s.transferHistory.take(20)) {
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("ts", r.timestampMs)
                put("tl", r.timeLabel)
                put("dir", r.direction.name)
                put("rail", r.rail.name)
                put("asset", r.assetSymbol)
                put("amt", r.amountUsd)
                put("fee", r.feeUsd)
                put("ref", r.txReference)
                put("st", r.status)
                put("pv", r.prometheusVerdict)
            })
        }
        obj.put("history", arr)
        return obj.toString()
    }

    private fun decode(raw: String): CrossBrokerAllocationState {
        return try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("history")
            val history = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val dir = runCatching { CrossBrokerTransferDirection.valueOf(item.optString("dir")) }
                            .getOrDefault(CrossBrokerTransferDirection.KRAKEN_TO_ALPACA)
                        val rail = runCatching { CrossBrokerTransferRail.valueOf(item.optString("rail")) }
                            .getOrDefault(CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT)
                        add(
                            CrossBrokerTransferRecord(
                                id = item.optString("id", ""),
                                timestampMs = item.optLong("ts", 0L),
                                timeLabel = item.optString("tl", ""),
                                direction = dir,
                                rail = rail,
                                assetSymbol = item.optString("asset", "USD"),
                                amountUsd = item.optDouble("amt", 0.0),
                                feeUsd = item.optDouble("fee", 0.0),
                                txReference = item.optString("ref", ""),
                                status = item.optString("st", "COMPLETED"),
                                prometheusVerdict = item.optString("pv", "")
                            )
                        )
                    }
                }
            }
            CrossBrokerAllocationState(
                paperKrakenShareRatio = obj.optDouble("krakenRatio", 0.50).coerceIn(0.05, 0.95),
                totalKrakenToAlpacaUsd = obj.optDouble("totK2A", 0.0),
                totalAlpacaToKrakenUsd = obj.optDouble("totA2K", 0.0),
                transferHistory = history
            )
        } catch (_: Exception) {
            CrossBrokerAllocationState()
        }
    }
}
