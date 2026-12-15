package com.example.data

import com.example.util.TimeFmt
import com.google.firebase.Timestamp
import org.json.JSONObject
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kraken Spot & Ledger accounting engine:
 * - Parses `/0/private/BalanceEx`, `/0/private/TradeBalance`, `/0/private/TradesHistory`,
 *   and `/0/private/Ledgers` responses deterministically.
 * - Normalizes legacy Kraken asset and pair names (`XXBTZUSD`, `XETHZUSD`, `.F`, `.S`, `ETH2`).
 * - Walks deposits, withdrawals, instant buys/converts (`spend` + `receive`), staking/earn
 *   distributions, and spot trade fills (including fees) in strict chronological order to recover:
 *     1. True net deposited capital (`totalDepositsUsd - totalWithdrawalsUsd`)
 *     2. Weighted-average USD cost basis per held asset
 *     3. True realized closed P&L & fees paid
 *     4. Uncheatable total account return (`currentEquity + totalWithdrawals - totalDeposits`)
 */
data class KrakenBalanceExEntry(
    val rawKey: String,
    val balance: Double,
    val holdTrade: Double
) {
    val freeBalance: Double
        get() = max(0.0, balance - holdTrade)
}

data class KrakenTradeBalanceSnapshot(
    val equivalentBalanceUsd: Double = 0.0,
    val tradeBalanceUsd: Double = 0.0,
    val unrealizedPnlUsd: Double = 0.0,
    val equityUsd: Double = 0.0,
    val freeMarginUsd: Double = 0.0
)

data class KrakenTradeFill(
    val txid: String,
    val pair: String,
    val baseSymbol: String,
    val quoteSymbol: String,
    val side: String, // "buy" or "sell"
    val orderType: String,
    val priceQuote: Double,
    val volumeBase: Double,
    val costQuote: Double,
    val feeQuote: Double,
    val timeSec: Double,
    val misc: String = ""
)

data class KrakenLedgerEntry(
    val ledgerId: String,
    val refid: String,
    val timeSec: Double,
    val type: String,
    val subtype: String,
    val assetRaw: String,
    val normalizedAsset: String,
    val amount: Double,
    val fee: Double,
    val balance: Double
)

data class KrakenTrueAccountReport(
    val totalDepositsUsd: Double = 0.0,
    val totalWithdrawalsUsd: Double = 0.0,
    val netDepositedCapitalUsd: Double = 0.0,
    val depositCount: Int = 0,
    val withdrawalCount: Int = 0,
    val costBasisBySymbolUsd: Map<String, Double> = emptyMap(),
    val realizedPnlUsd: Double = 0.0,
    val totalFeesUsd: Double = 0.0,
    val unrealizedPnlUsd: Double = 0.0,
    val openHoldingsMarketUsd: Double = 0.0,
    val openHoldingsCostUsd: Double = 0.0,
    val stakedEarnTotalUsd: Double = 0.0,
    val heldInOrdersTotalUsd: Double = 0.0,
    val freeSpotTotalUsd: Double = 0.0,
    val krakenEquityUsd: Double = 0.0,
    val startingCapitalUsd: Double = 0.0,
    val trueNetPnlUsd: Double = 0.0,
    val trueNetPnlPct: Double = 0.0,
    val hasVerifiedBasis: Boolean = false,
    val historyPartialOrRestricted: Boolean = false,
    val tradeCount: Int = 0,
    val ledgerEntryCount: Int = 0,
    val statusNote: String = "",
    val recentTradeRecords: List<TradeRecord> = emptyList()
)

object KrakenAccountingEngine {

    private val UNDERLYING_ASSET_ALIASES: Map<String, String> = mapOf(
        "ZUSD" to "USD",
        "USD" to "USD",
        "ZEUR" to "EUR",
        "EUR" to "EUR",
        "ZGBP" to "GBP",
        "GBP" to "GBP",
        "ZJPY" to "JPY",
        "JPY" to "JPY",
        "ZCAD" to "CAD",
        "CAD" to "CAD",
        "USDC" to "USDC",
        "USDT" to "USDT",
        "XXBT" to "BTC",
        "XBT" to "BTC",
        "BTC" to "BTC",
        "XETH" to "ETH",
        "ETH" to "ETH",
        "ETH2" to "ETH",
        "XXRP" to "XRP",
        "XRP" to "XRP",
        "XXDG" to "DOGE",
        "XDG" to "DOGE",
        "DOGE" to "DOGE",
        "XLTC" to "LTC",
        "LTC" to "LTC",
        "XXLM" to "XLM",
        "XLM" to "XLM",
        "XZEC" to "ZEC",
        "ZEC" to "ZEC",
        "XXMR" to "XMR",
        "XMR" to "XMR",
        "XTZ" to "XTZ",
        "RNDR" to "RENDER",
        "RENDER" to "RENDER"
    )

    private val QUOTE_SUFFIXES_ORDERED: List<String> = listOf(
        "ZUSD", "ZEUR", "ZGBP", "ZCAD", "ZJPY",
        "USDC", "USDT", "XXBT", "XETH",
        "USD", "EUR", "GBP", "CAD", "JPY", "XBT", "ETH"
    )

    private val REVERSE_XSTOCKS: Map<String, String> by lazy {
        KrakenExchangeClient.KRAKEN_XSTOCKS_PAIRS.entries.associate { (sym, pair) -> pair to sym }
    }

    private val REVERSE_PAIR_BASE: Map<String, String> by lazy {
        buildMap {
            for ((sym, candidates) in KrakenExchangeClient.PAIR_OVERRIDES) {
                for (pair in candidates) {
                    put(pair.uppercase(Locale.US), sym)
                }
            }
        }
    }

    fun normalizeUnderlyingAsset(rawKey: String): String {
        val clean = rawKey.trim().uppercase(Locale.US)
        if (clean.isEmpty()) return ""
        val beforeDot = clean.substringBefore('.')
        UNDERLYING_ASSET_ALIASES[beforeDot]?.let { return it }
        return if (beforeDot.length == 4 && (beforeDot.startsWith("X") || beforeDot.startsWith("Z"))) {
            val stripped = beforeDot.substring(1)
            UNDERLYING_ASSET_ALIASES[stripped] ?: stripped
        } else {
            beforeDot
        }
    }

    fun isFiatAsset(symbol: String): Boolean {
        val norm = normalizeUnderlyingAsset(symbol)
        return norm == "USD" || norm == "EUR" || norm == "GBP" || norm == "JPY" || norm == "CAD"
    }

    fun fiatUnitUsdValue(fiatSymbol: String, fxRates: Map<String, Double>): Double {
        return when (normalizeUnderlyingAsset(fiatSymbol)) {
            "USD" -> 1.0
            "EUR" -> 1.0 / (fxRates["EUR"]?.takeIf { it > 0.0 } ?: SupportedCurrency.EUR.defaultRatePerUsd)
            "GBP" -> 1.0 / (fxRates["GBP"]?.takeIf { it > 0.0 } ?: SupportedCurrency.GBP.defaultRatePerUsd)
            "JPY" -> 1.0 / (fxRates["JPY"]?.takeIf { it > 0.0 } ?: SupportedCurrency.JPY.defaultRatePerUsd)
            "CAD" -> 1.0 / (fxRates["CAD"]?.takeIf { it > 0.0 } ?: SupportedCurrency.CAD.defaultRatePerUsd)
            else -> 0.0
        }
    }

    fun parsePairBaseAndQuote(rawPair: String): Pair<String, String> {
        val clean = rawPair.trim().uppercase(Locale.US).replace("/", "")
        if (clean.isEmpty()) return "" to "USD"

        REVERSE_XSTOCKS[clean]?.let { stockSym ->
            return stockSym to "USD"
        }

        for (suffix in QUOTE_SUFFIXES_ORDERED) {
            if (clean.length > suffix.length && clean.endsWith(suffix)) {
                val baseRaw = clean.removeSuffix(suffix)
                val baseNorm = REVERSE_PAIR_BASE[clean] ?: normalizeUnderlyingAsset(baseRaw)
                val quoteNorm = normalizeUnderlyingAsset(suffix)
                if (baseNorm.isNotBlank() && quoteNorm.isNotBlank()) {
                    return baseNorm to quoteNorm
                }
            }
        }

        REVERSE_PAIR_BASE[clean]?.let { knownBase ->
            return knownBase to "USD"
        }

        return normalizeUnderlyingAsset(clean) to "USD"
    }

    fun parseBalanceExMap(
        resultObj: JSONObject
    ): Map<String, KrakenBalanceExEntry> {
        val map = LinkedHashMap<String, KrakenBalanceExEntry>()
        val keys = resultObj.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val obj = resultObj.optJSONObject(rawKey)
            val bal: Double
            val hold: Double
            if (obj != null) {
                bal = obj.optString("balance").toDoubleOrNull()
                    ?: obj.optDouble("balance", Double.NaN).takeIf { !it.isNaN() }
                    ?: 0.0
                hold = obj.optString("hold_trade").toDoubleOrNull()
                    ?: obj.optDouble("hold_trade", Double.NaN).takeIf { !it.isNaN() }
                    ?: 0.0
            } else {
                bal = resultObj.optString(rawKey).toDoubleOrNull()
                    ?: resultObj.optDouble(rawKey, Double.NaN).takeIf { !it.isNaN() }
                    ?: 0.0
                hold = 0.0
            }
            if (bal > 0.0 || hold > 0.0) {
                map[rawKey] = KrakenBalanceExEntry(
                    rawKey = rawKey,
                    balance = max(0.0, bal),
                    holdTrade = max(0.0, hold)
                )
            }
        }
        return map
    }

    fun parseTradeBalance(resultObj: JSONObject): KrakenTradeBalanceSnapshot {
        fun readNum(key: String): Double =
            resultObj.optString(key).toDoubleOrNull()
                ?: resultObj.optDouble(key, Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0

        return KrakenTradeBalanceSnapshot(
            equivalentBalanceUsd = max(0.0, readNum("eb")),
            tradeBalanceUsd = max(0.0, readNum("tb")),
            unrealizedPnlUsd = readNum("n"),
            equityUsd = max(0.0, readNum("e")),
            freeMarginUsd = max(0.0, readNum("mf"))
        )
    }

    fun parseTradesHistory(resultObj: JSONObject): List<KrakenTradeFill> {
        val tradesObj = resultObj.optJSONObject("trades") ?: return emptyList()
        val list = ArrayList<KrakenTradeFill>(tradesObj.length())
        val keys = tradesObj.keys()
        while (keys.hasNext()) {
            val txid = keys.next()
            val row = tradesObj.optJSONObject(txid) ?: continue
            val pair = row.optString("pair", "")
            val (baseSym, quoteSym) = parsePairBaseAndQuote(pair)
            val side = row.optString("type", "").lowercase(Locale.US)
            if (side != "buy" && side != "sell") continue
            val orderType = row.optString("ordertype", "market").uppercase(Locale.US)
            val price = row.optString("price").toDoubleOrNull()
                ?: row.optDouble("price", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val vol = row.optString("vol").toDoubleOrNull()
                ?: row.optDouble("vol", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val cost = row.optString("cost").toDoubleOrNull()
                ?: row.optDouble("cost", Double.NaN).takeIf { !it.isNaN() }
                ?: (price * vol)
            val fee = row.optString("fee").toDoubleOrNull()
                ?: row.optDouble("fee", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val timeSec = row.optDouble("time", Double.NaN).takeIf { !it.isNaN() }
                ?: row.optString("time").toDoubleOrNull()
                ?: 0.0
            if (vol <= 0.0) continue
            list.add(
                KrakenTradeFill(
                    txid = txid,
                    pair = pair,
                    baseSymbol = baseSym,
                    quoteSymbol = quoteSym,
                    side = side,
                    orderType = orderType,
                    priceQuote = price,
                    volumeBase = vol,
                    costQuote = cost,
                    feeQuote = fee,
                    timeSec = timeSec,
                    misc = row.optString("misc", "")
                )
            )
        }
        return list.sortedBy { it.timeSec }
    }

    fun parseLedgers(resultObj: JSONObject): List<KrakenLedgerEntry> {
        val ledgerObj = resultObj.optJSONObject("ledger") ?: return emptyList()
        val list = ArrayList<KrakenLedgerEntry>(ledgerObj.length())
        val keys = ledgerObj.keys()
        while (keys.hasNext()) {
            val ledgerId = keys.next()
            val row = ledgerObj.optJSONObject(ledgerId) ?: continue
            val refid = row.optString("refid", "")
            val type = row.optString("type", "").lowercase(Locale.US)
            val subtype = row.optString("subtype", "").lowercase(Locale.US)
            val assetRaw = row.optString("asset", "")
            val normAsset = normalizeUnderlyingAsset(assetRaw)
            val amount = row.optString("amount").toDoubleOrNull()
                ?: row.optDouble("amount", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val fee = row.optString("fee").toDoubleOrNull()
                ?: row.optDouble("fee", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val balance = row.optString("balance").toDoubleOrNull()
                ?: row.optDouble("balance", Double.NaN).takeIf { !it.isNaN() }
                ?: 0.0
            val timeSec = row.optDouble("time", Double.NaN).takeIf { !it.isNaN() }
                ?: row.optString("time").toDoubleOrNull()
                ?: 0.0
            if (normAsset.isBlank()) continue
            list.add(
                KrakenLedgerEntry(
                    ledgerId = ledgerId,
                    refid = refid,
                    timeSec = timeSec,
                    type = type,
                    subtype = subtype,
                    assetRaw = assetRaw,
                    normalizedAsset = normAsset,
                    amount = amount,
                    fee = fee,
                    balance = balance
                )
            )
        }
        return list.sortedBy { it.timeSec }
    }

    private fun resolveAssetUsdPrice(
        symbol: String,
        timestampSec: Double,
        spotPricesUsd: Map<String, Double>,
        fxRates: Map<String, Double>,
        historicalPriceLookup: ((symbol: String, timestampSec: Long) -> Double?)?
    ): Double {
        val clean = normalizeUnderlyingAsset(symbol)
        if (clean == "USD") return 1.0
        if (isFiatAsset(clean)) return fiatUnitUsdValue(clean, fxRates)
        if (clean == "USDC" || clean == "USDT") return (spotPricesUsd[clean] ?: 1.0).coerceIn(0.95, 1.05)

        val hist = if (timestampSec > 1_000_000.0) {
            historicalPriceLookup?.invoke(clean, timestampSec.toLong())?.takeIf { it > 0.0 }
        } else null
        return hist
            ?: spotPricesUsd[clean]?.takeIf { it > 0.0 }
            ?: MarketCatalog.getBaselinePrice(clean)
    }

    private sealed class TimelineEvent(val timeSec: Double) {
        class Deposit(val entry: KrakenLedgerEntry) : TimelineEvent(entry.timeSec)
        class Withdrawal(val entry: KrakenLedgerEntry) : TimelineEvent(entry.timeSec)
        class Trade(val fill: KrakenTradeFill, val isInstantConvert: Boolean = false) : TimelineEvent(fill.timeSec)
        class EarnReward(val entry: KrakenLedgerEntry) : TimelineEvent(entry.timeSec)
        class MarginAdjustment(val entry: KrakenLedgerEntry) : TimelineEvent(entry.timeSec)
    }

    fun computeTrueAccountReport(
        balanceExEntries: Map<String, KrakenBalanceExEntry>,
        tradeBalance: KrakenTradeBalanceSnapshot?,
        trades: List<KrakenTradeFill>,
        ledgers: List<KrakenLedgerEntry>,
        spotPricesUsd: Map<String, Double>,
        fxRates: Map<String, Double>,
        historicalPriceLookup: ((symbol: String, timestampSec: Long) -> Double?)? = null,
        tradesQuerySucceeded: Boolean = true,
        ledgersQuerySucceeded: Boolean = true
    ): KrakenTrueAccountReport {
        // 1. Compute live balances breakdown (free spot vs open order holds vs earn/staked)
        var freeFiatTotalUsd = 0.0
        var freeCryptoSpotUsd = 0.0
        var heldInOrdersTotalUsd = 0.0
        var stakedEarnTotalUsd = 0.0
        val currentTotalUnitsByAsset = LinkedHashMap<String, Double>()

        for ((rawKey, entry) in balanceExEntries) {
            val isSpot = KrakenExchangeClient.normalizeSpotBalanceAsset(rawKey) != null
            val norm = normalizeUnderlyingAsset(rawKey)
            if (norm.isBlank()) continue
            val pxUsd = if (isFiatAsset(norm)) {
                fiatUnitUsdValue(norm, fxRates)
            } else if (norm == "USDC" || norm == "USDT") {
                (spotPricesUsd[norm] ?: 1.0).coerceIn(0.95, 1.05)
            } else {
                spotPricesUsd[norm]?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(norm)
            }

            if (isSpot) {
                if (isFiatAsset(norm)) {
                    freeFiatTotalUsd += entry.freeBalance * pxUsd
                } else {
                    freeCryptoSpotUsd += entry.freeBalance * pxUsd
                    currentTotalUnitsByAsset[norm] = (currentTotalUnitsByAsset[norm] ?: 0.0) + entry.balance
                }
                if (entry.holdTrade > 0.0) {
                    heldInOrdersTotalUsd += entry.holdTrade * pxUsd
                }
            } else {
                stakedEarnTotalUsd += entry.balance * pxUsd
                if (!isFiatAsset(norm)) {
                    currentTotalUnitsByAsset[norm] = (currentTotalUnitsByAsset[norm] ?: 0.0) + entry.balance
                }
            }
        }

        val freeSpotTotalUsd = freeFiatTotalUsd + freeCryptoSpotUsd
        val computedAllBalancesUsd = freeSpotTotalUsd + heldInOrdersTotalUsd + stakedEarnTotalUsd
        val krakenEquityUsd = when {
            tradeBalance != null && tradeBalance.equivalentBalanceUsd > 0.0 -> {
                max(tradeBalance.equivalentBalanceUsd, tradeBalance.equityUsd)
            }
            else -> computedAllBalancesUsd
        }

        // 2. Synthesize Kraken Instant Buy / Convert ledger pairs (`spend` + `receive` with shared refid)
        val tradeRefOrTxIds = trades.map { it.txid }.toHashSet()
        val ledgersByRefId = ledgers.groupBy { it.refid }
        val events = ArrayList<TimelineEvent>(trades.size + ledgers.size)

        for (t in trades) {
            events.add(TimelineEvent.Trade(t, isInstantConvert = false))
        }

        val consumedLedgerIds = HashSet<String>()
        for ((refId, group) in ledgersByRefId) {
            if (refId.isBlank() || refId in tradeRefOrTxIds) continue
            val spends = group.filter { it.type == "spend" }
            val receives = group.filter { it.type == "receive" }
            if (spends.isNotEmpty() && receives.isNotEmpty()) {
                val spend = spends.first()
                val receive = receives.first()
                consumedLedgerIds.add(spend.ledgerId)
                consumedLedgerIds.add(receive.ledgerId)

                val spentAbs = abs(spend.amount)
                val recvAbs = abs(receive.amount)
                if (spentAbs > 0.0 && recvAbs > 0.0) {
                    val feeInSpendQuote = abs(spend.fee) + abs(receive.fee)
                    val isBuyCrypto = isFiatAsset(spend.normalizedAsset) ||
                        spend.normalizedAsset == "USDC" ||
                        spend.normalizedAsset == "USDT"
                    val fill = if (isBuyCrypto) {
                        KrakenTradeFill(
                            txid = refId,
                            pair = "${receive.normalizedAsset}${spend.normalizedAsset}",
                            baseSymbol = receive.normalizedAsset,
                            quoteSymbol = spend.normalizedAsset,
                            side = "buy",
                            orderType = "INSTANT_BUY",
                            priceQuote = spentAbs / recvAbs,
                            volumeBase = recvAbs,
                            costQuote = spentAbs,
                            feeQuote = feeInSpendQuote,
                            timeSec = max(spend.timeSec, receive.timeSec)
                        )
                    } else {
                        KrakenTradeFill(
                            txid = refId,
                            pair = "${spend.normalizedAsset}${receive.normalizedAsset}",
                            baseSymbol = spend.normalizedAsset,
                            quoteSymbol = receive.normalizedAsset,
                            side = "sell",
                            orderType = "CONVERT",
                            priceQuote = recvAbs / spentAbs,
                            volumeBase = spentAbs,
                            costQuote = recvAbs,
                            feeQuote = feeInSpendQuote,
                            timeSec = max(spend.timeSec, receive.timeSec)
                        )
                    }
                    events.add(TimelineEvent.Trade(fill, isInstantConvert = true))
                }
            }
        }

        for (entry in ledgers) {
            if (entry.ledgerId in consumedLedgerIds) continue
            when (entry.type) {
                "deposit" -> events.add(TimelineEvent.Deposit(entry))
                "withdrawal" -> events.add(TimelineEvent.Withdrawal(entry))
                "staking", "earn", "dividend" -> events.add(TimelineEvent.EarnReward(entry))
                "margin", "rollover", "settled" -> events.add(TimelineEvent.MarginAdjustment(entry))
                // Ignore internal `transfer` (spot <-> earn / futures wallet moves) so they never double-count deposits
            }
        }

        val sortedEvents = events.sortedBy { it.timeSec }

        // 3. Walk timeline ascending for cost basis, realized P&L, fees, and external deposits/withdrawals
        var totalDepositsUsd = 0.0
        var totalWithdrawalsUsd = 0.0
        var depositCount = 0
        var withdrawalCount = 0
        var realizedPnlUsd = 0.0
        var totalFeesUsd = 0.0
        var marginOrAdjustmentPnlUsd = 0.0

        val qtyHeld = HashMap<String, Double>()
        val costBasisTotalUsd = HashMap<String, Double>()
        val recentRecords = ArrayList<TradeRecord>()

        for (ev in sortedEvents) {
            when (ev) {
                is TimelineEvent.Deposit -> {
                    val e = ev.entry
                    val amtAbs = abs(e.amount)
                    if (amtAbs <= 0.0) continue
                    val px = resolveAssetUsdPrice(e.normalizedAsset, e.timeSec, spotPricesUsd, fxRates, historicalPriceLookup)
                    val usdVal = amtAbs * px
                    val feeUsd = abs(e.fee) * px
                    totalDepositsUsd += usdVal
                    depositCount++
                    if (!isFiatAsset(e.normalizedAsset)) {
                        qtyHeld[e.normalizedAsset] = (qtyHeld[e.normalizedAsset] ?: 0.0) + amtAbs
                        costBasisTotalUsd[e.normalizedAsset] = (costBasisTotalUsd[e.normalizedAsset] ?: 0.0) + usdVal
                    }
                    totalFeesUsd += feeUsd
                }

                is TimelineEvent.Withdrawal -> {
                    val e = ev.entry
                    val amtAbs = abs(e.amount)
                    if (amtAbs <= 0.0) continue
                    val px = resolveAssetUsdPrice(e.normalizedAsset, e.timeSec, spotPricesUsd, fxRates, historicalPriceLookup)
                    val wdUsd = (amtAbs + abs(e.fee)) * px
                    totalWithdrawalsUsd += wdUsd
                    withdrawalCount++
                    if (!isFiatAsset(e.normalizedAsset)) {
                        val curQ = qtyHeld[e.normalizedAsset] ?: 0.0
                        val curCost = costBasisTotalUsd[e.normalizedAsset] ?: 0.0
                        if (curQ > 1e-12) {
                            val avg = curCost / curQ
                            val removeQ = minOf(amtAbs, curQ)
                            qtyHeld[e.normalizedAsset] = max(0.0, curQ - removeQ)
                            costBasisTotalUsd[e.normalizedAsset] = max(0.0, curCost - (removeQ * avg))
                        }
                    }
                    totalFeesUsd += abs(e.fee) * px
                }

                is TimelineEvent.EarnReward -> {
                    val e = ev.entry
                    val amtAbs = abs(e.amount)
                    if (amtAbs > 0.0 && !isFiatAsset(e.normalizedAsset)) {
                        qtyHeld[e.normalizedAsset] = (qtyHeld[e.normalizedAsset] ?: 0.0) + amtAbs
                    }
                }

                is TimelineEvent.MarginAdjustment -> {
                    val e = ev.entry
                    val px = resolveAssetUsdPrice(e.normalizedAsset, e.timeSec, spotPricesUsd, fxRates, historicalPriceLookup)
                    marginOrAdjustmentPnlUsd += (e.amount * px)
                    totalFeesUsd += abs(e.fee) * px
                }

                is TimelineEvent.Trade -> {
                    val f = ev.fill
                    val quotePxUsd = resolveAssetUsdPrice(f.quoteSymbol, f.timeSec, spotPricesUsd, fxRates, historicalPriceLookup)
                    val grossUsd = if (f.costQuote > 0.0) f.costQuote * quotePxUsd else (f.priceQuote * f.volumeBase) * quotePxUsd
                    val feeUsd = abs(f.feeQuote) * quotePxUsd
                    val unitExecPxUsd = if (f.volumeBase > 0.0) grossUsd / f.volumeBase else f.priceQuote * quotePxUsd
                    totalFeesUsd += feeUsd

                    val base = f.baseSymbol
                    if (f.side == "buy") {
                        val prevQ = qtyHeld[base] ?: 0.0
                        val prevCost = costBasisTotalUsd[base] ?: 0.0
                        qtyHeld[base] = prevQ + f.volumeBase
                        costBasisTotalUsd[base] = prevCost + grossUsd + feeUsd

                        recentRecords.add(
                            buildTradeRecordFromKrakenFill(
                                fill = f,
                                priceUsd = unitExecPxUsd,
                                valueUsd = grossUsd,
                                feeUsd = feeUsd,
                                realizedPnlUsd = 0.0
                            )
                        )
                    } else if (f.side == "sell") {
                        val prevQ = qtyHeld[base] ?: 0.0
                        val prevCost = costBasisTotalUsd[base] ?: 0.0
                        val matchedQ = minOf(f.volumeBase, prevQ)
                        val avgCost = if (prevQ > 1e-12) prevCost / prevQ else 0.0
                        val matchedCostUsd = matchedQ * avgCost
                        val netProceedsUsd = grossUsd - feeUsd

                        // For matched inventory we know true realized gain/loss; if unmatched (prior deposit unknown), fallback cleanly without inventing a gain!
                        val fillRealized = if (matchedQ > 1e-12) {
                            val proportionalProceeds = netProceedsUsd * (matchedQ / f.volumeBase)
                            proportionalProceeds - matchedCostUsd
                        } else {
                            // Unmatched sell (missing prior buy/deposit): only deduct fee, never pretend 100% of proceeds is profit
                            -feeUsd
                        }

                        qtyHeld[base] = max(0.0, prevQ - matchedQ)
                        costBasisTotalUsd[base] = max(0.0, prevCost - matchedCostUsd)
                        realizedPnlUsd += fillRealized

                        // If quote is a non-fiat crypto (crypto-to-crypto sell), credit quote lot cost basis
                        if (!isFiatAsset(f.quoteSymbol) && f.quoteSymbol != "USDC" && f.quoteSymbol != "USDT" && f.costQuote > 0.0) {
                            qtyHeld[f.quoteSymbol] = (qtyHeld[f.quoteSymbol] ?: 0.0) + f.costQuote
                            costBasisTotalUsd[f.quoteSymbol] = (costBasisTotalUsd[f.quoteSymbol] ?: 0.0) + netProceedsUsd
                        }

                        recentRecords.add(
                            buildTradeRecordFromKrakenFill(
                                fill = f,
                                priceUsd = unitExecPxUsd,
                                valueUsd = grossUsd,
                                feeUsd = feeUsd,
                                realizedPnlUsd = fillRealized
                            )
                        )
                    }
                }
            }
        }

        // Adjust realized total by margin/rollover adjustments if any
        val totalRealizedInclAdjustments = realizedPnlUsd + marginOrAdjustmentPnlUsd

        // 4. Derive weighted-average cost basis for currently held coins
        val avgCostBySymbol = LinkedHashMap<String, Double>()
        var openHoldingsMarketUsd = 0.0
        var openHoldingsCostUsd = 0.0

        for ((sym, heldQty) in currentTotalUnitsByAsset) {
            if (heldQty <= 1e-12) continue
            val livePx = if (sym == "USDC" || sym == "USDT") {
                (spotPricesUsd[sym] ?: 1.0).coerceIn(0.95, 1.05)
            } else {
                spotPricesUsd[sym]?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(sym)
            }
            val marketVal = heldQty * livePx
            openHoldingsMarketUsd += marketVal

            val trackedQty = qtyHeld[sym] ?: 0.0
            val trackedCost = costBasisTotalUsd[sym] ?: 0.0
            if (trackedQty > 1e-12 && trackedCost > 0.0) {
                val avgPx = trackedCost / trackedQty
                avgCostBySymbol[sym] = avgPx
                openHoldingsCostUsd += heldQty * avgPx
            }
        }

        val unrealizedPnlUsd = if (avgCostBySymbol.isNotEmpty()) {
            var sumU = 0.0
            for ((sym, heldQty) in currentTotalUnitsByAsset) {
                val avg = avgCostBySymbol[sym] ?: continue
                val livePx = if (sym == "USDC" || sym == "USDT") {
                    (spotPricesUsd[sym] ?: 1.0).coerceIn(0.95, 1.05)
                } else {
                    spotPricesUsd[sym]?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(sym)
                }
                sumU += (livePx - avg) * heldQty
            }
            sumU
        } else {
            tradeBalance?.unrealizedPnlUsd ?: 0.0
        }

        // 5. Reconcile authoritative funded capital & true net P&L
        val netDepositedCapital = totalDepositsUsd - totalWithdrawalsUsd
        val hasLedgerCashflows = ledgersQuerySucceeded && (depositCount > 0 || withdrawalCount > 0)
        val hasTradesData = tradesQuerySucceeded && (trades.isNotEmpty() || avgCostBySymbol.isNotEmpty())

        val startingCapitalUsd: Double
        val trueNetPnlUsd: Double
        val trueNetPnlPct: Double
        val hasVerifiedBasis: Boolean

        when {
            hasLedgerCashflows && totalDepositsUsd > 0.0 -> {
                // Exact cash-flow accounting identity: Net Gain/Loss = Equity + Withdrawals - Deposits
                hasVerifiedBasis = true
                startingCapitalUsd = if (netDepositedCapital > 0.0) netDepositedCapital else totalDepositsUsd
                trueNetPnlUsd = krakenEquityUsd + totalWithdrawalsUsd - totalDepositsUsd
                val pctDenom = max(totalDepositsUsd, netDepositedCapital)
                trueNetPnlPct = if (pctDenom > 0.001) (trueNetPnlUsd / pctDenom) * 100.0 else 0.0
            }
            hasTradesData -> {
                hasVerifiedBasis = true
                trueNetPnlUsd = totalRealizedInclAdjustments + unrealizedPnlUsd
                val inferredStart = krakenEquityUsd - trueNetPnlUsd
                startingCapitalUsd = max(0.0, inferredStart)
                val pctDenom = max(startingCapitalUsd, openHoldingsCostUsd)
                trueNetPnlPct = if (pctDenom > 0.001) (trueNetPnlUsd / pctDenom) * 100.0 else 0.0
            }
            else -> {
                hasVerifiedBasis = false
                startingCapitalUsd = 0.0
                trueNetPnlUsd = 0.0
                trueNetPnlPct = 0.0
            }
        }

        val partialOrRestricted = !tradesQuerySucceeded || !ledgersQuerySucceeded
        val statusNote = when {
            !tradesQuerySucceeded && !ledgersQuerySucceeded ->
                "Kraken balances synced; enable 'Query Closed Orders & Trades' + 'Query Ledger Entries' permissions on your Kraken API key to verify full deposit & cost basis history."
            !ledgersQuerySucceeded ->
                "Cost basis synced from TradesHistory; enable 'Query Ledger Entries' on Kraken API key for exact deposit baseline."
            !tradesQuerySucceeded ->
                "Deposits synced from Kraken Ledgers; enable 'Query Closed Orders & Trades' for per-coin cost basis."
            hasVerifiedBasis ->
                "Verified Kraken audit: ${depositCount} deposit(s) $${"%,.2f".format(Locale.US, totalDepositsUsd)}, ${trades.size} fill(s), Fees $${"%.2f".format(Locale.US, totalFeesUsd)}."
            else ->
                "Kraken account synced (no deposits or fills returned)."
        }

        return KrakenTrueAccountReport(
            totalDepositsUsd = round2(totalDepositsUsd),
            totalWithdrawalsUsd = round2(totalWithdrawalsUsd),
            netDepositedCapitalUsd = round2(netDepositedCapital),
            depositCount = depositCount,
            withdrawalCount = withdrawalCount,
            costBasisBySymbolUsd = avgCostBySymbol,
            realizedPnlUsd = round2(totalRealizedInclAdjustments),
            totalFeesUsd = round2(totalFeesUsd),
            unrealizedPnlUsd = round2(unrealizedPnlUsd),
            openHoldingsMarketUsd = round2(openHoldingsMarketUsd),
            openHoldingsCostUsd = round2(openHoldingsCostUsd),
            stakedEarnTotalUsd = round2(stakedEarnTotalUsd),
            heldInOrdersTotalUsd = round2(heldInOrdersTotalUsd),
            freeSpotTotalUsd = round2(freeSpotTotalUsd),
            krakenEquityUsd = round2(krakenEquityUsd),
            startingCapitalUsd = round2(startingCapitalUsd),
            trueNetPnlUsd = round2(trueNetPnlUsd),
            trueNetPnlPct = round2(trueNetPnlPct),
            hasVerifiedBasis = hasVerifiedBasis,
            historyPartialOrRestricted = partialOrRestricted,
            tradeCount = trades.size,
            ledgerEntryCount = ledgers.size,
            statusNote = statusNote,
            recentTradeRecords = recentRecords.sortedByDescending {
                it.createdAt?.toDate()?.time ?: 0L
            }.take(150)
        )
    }

    private fun buildTradeRecordFromKrakenFill(
        fill: KrakenTradeFill,
        priceUsd: Double,
        valueUsd: Double,
        feeUsd: Double,
        realizedPnlUsd: Double
    ): TradeRecord {
        val ms = (fill.timeSec * 1000.0).toLong().coerceAtLeast(1L)
        val dt = Date(ms)
        return TradeRecord(
            id = "kr_${fill.txid}",
            symbol = fill.baseSymbol,
            action = fill.side.uppercase(Locale.US),
            orderType = fill.orderType,
            mode = "KRAKEN_LIVE",
            priceUsd = priceUsd,
            quantity = fill.volumeBase,
            valueUsd = valueUsd,
            feeUsd = feeUsd,
            realizedPnlUsd = realizedPnlUsd,
            reason = "[KRAKEN HISTORY] ${fill.pair}",
            timeLabel = TimeFmt.dateTime(dt),
            expectedPriceUsd = priceUsd,
            slippageUsd = 0.0,
            slippagePct = 0.0,
            executionVenue = "KRAKEN",
            exchangeTxId = fill.txid,
            createdAt = Timestamp(dt)
        )
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
