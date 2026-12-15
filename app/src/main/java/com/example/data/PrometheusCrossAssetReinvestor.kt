package com.example.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AssetClassBucket(val label: String) {
    CRYPTO("Crypto"),
    STOCK("Stocks"),
    ETF("ETFs")
}

data class AssetClassExposureSnapshot(
    val totalHoldingsUsd: Double,
    val cryptoUsd: Double,
    val stocksUsd: Double,
    val etfsUsd: Double,
    val cryptoPct: Double,
    val stocksPct: Double,
    val etfsPct: Double,
    val diversificationScore: Int
)

/**
 * Computes real-time portfolio allocation exposure across Crypto, Stocks, and ETFs.
 */
object PrometheusCrossAssetReinvestor {

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    fun computeExposureSnapshot(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>
    ): AssetClassExposureSnapshot {
        var cryptoUsd = 0.0
        var stocksUsd = 0.0
        var etfsUsd = 0.0

        for (pos in positions) {
            if (pos.quantity <= 0.0 || MarketCatalog.isCryptoDollarSymbol(pos.symbol)) continue
            val px = MarketCatalog.resolveQuotePrice(quotesMap, pos.symbol, pos.entryPriceUsd)
            val usd = max(0.0, pos.quantity * px)
            when {
                MarketCatalog.isCryptoSymbol(pos.symbol) -> cryptoUsd += usd
                MarketCatalog.isEtfSymbol(pos.symbol) -> etfsUsd += usd
                else -> stocksUsd += usd
            }
        }

        val total = cryptoUsd + stocksUsd + etfsUsd
        val cPct = if (total > 0.0) round2((cryptoUsd / total) * 100.0) else 0.0
        val sPct = if (total > 0.0) round2((stocksUsd / total) * 100.0) else 0.0
        val ePct = if (total > 0.0) round2((etfsUsd / total) * 100.0) else 0.0

        val divScore = if (total <= 0.0) {
            40
        } else {
            val activeBuckets = (if (cPct >= 5.0) 1 else 0) +
                (if (sPct >= 5.0) 1 else 0) +
                (if (ePct >= 5.0) 1 else 0)
            val ideal = 33.3
            val deviation = (abs(cPct - ideal) + abs(sPct - ideal) + abs(ePct - ideal)) / 2.0
            (45.0 + activeBuckets * 14.0 - deviation * 0.45).roundToInt().coerceIn(20, 99)
        }

        return AssetClassExposureSnapshot(
            totalHoldingsUsd = round2(total),
            cryptoUsd = round2(cryptoUsd),
            stocksUsd = round2(stocksUsd),
            etfsUsd = round2(etfsUsd),
            cryptoPct = cPct,
            stocksPct = sPct,
            etfsPct = ePct,
            diversificationScore = divScore
        )
    }
}
