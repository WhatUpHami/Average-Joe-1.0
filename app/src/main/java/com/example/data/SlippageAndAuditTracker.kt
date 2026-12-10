package com.example.data

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class SlippageMeasurement(
    val expectedPriceUsd: Double,
    val executedPriceUsd: Double,
    val slippagePct: Double,
    val slippageUsd: Double,
    val isPriceImprovement: Boolean
)

data class PortfolioSlippageStats(
    val measuredFillCount: Int,
    val avgSlippagePct: Double,
    val avgSlippageBps: Double,
    val netSlippageUsd: Double,
    val bestFillPct: Double,
    val worstFillPct: Double
)

/**
 * Computes execution slippage (expected benchmark price vs. actual Kraken or limit fill price)
 * and builds deterministic SHA-256 hash chains for tamper-evident audit logging.
 */
object SlippageAndAuditTracker {

    fun computeSlippage(
        action: String,
        expectedPriceUsd: Double,
        executedPriceUsd: Double,
        quantity: Double
    ): SlippageMeasurement {
        if (expectedPriceUsd <= 0.0 || executedPriceUsd <= 0.0 || quantity <= 0.0) {
            return SlippageMeasurement(
                expectedPriceUsd = max(0.0, expectedPriceUsd),
                executedPriceUsd = max(0.0, executedPriceUsd),
                slippagePct = 0.0,
                slippageUsd = 0.0,
                isPriceImprovement = false
            )
        }

        val isBuy = action.uppercase(Locale.US).contains("BUY")
        // Positive slippagePct/Usd means execution cost extra; negative means price improvement
        val signedPriceDelta = if (isBuy) {
            executedPriceUsd - expectedPriceUsd
        } else {
            expectedPriceUsd - executedPriceUsd
        }
        val rawPct = ((signedPriceDelta / expectedPriceUsd) * 100.0).coerceIn(-99.0, 99.0)
        val rawUsd = (signedPriceDelta * quantity).coerceIn(-10_000_000.0, 10_000_000.0)

        return SlippageMeasurement(
            expectedPriceUsd = expectedPriceUsd,
            executedPriceUsd = executedPriceUsd,
            slippagePct = round4(rawPct),
            slippageUsd = round4(rawUsd),
            isPriceImprovement = signedPriceDelta < -1e-9
        )
    }

    fun computePortfolioSlippageStats(trades: List<TradeRecord>): PortfolioSlippageStats {
        val measured = trades.filter { it.expectedPriceUsd > 0.0 && it.priceUsd > 0.0 }
        if (measured.isEmpty()) {
            return PortfolioSlippageStats(
                measuredFillCount = 0,
                avgSlippagePct = 0.0,
                avgSlippageBps = 0.0,
                netSlippageUsd = 0.0,
                bestFillPct = 0.0,
                worstFillPct = 0.0
            )
        }
        val avgPct = measured.map { it.slippagePct }.average()
        val netUsd = measured.sumOf { it.slippageUsd }
        val best = measured.minOf { it.slippagePct }
        val worst = measured.maxOf { it.slippagePct }
        return PortfolioSlippageStats(
            measuredFillCount = measured.size,
            avgSlippagePct = round4(avgPct),
            avgSlippageBps = round2(avgPct * 100.0),
            netSlippageUsd = round2(netUsd),
            bestFillPct = round4(best),
            worstFillPct = round4(worst)
        )
    }

    fun formatSlippageLabel(slippagePct: Double): String {
        return when {
            abs(slippagePct) < 0.0005 -> "0.000% slip (exact)"
            slippagePct < 0.0 -> "${"%.3f".format(Locale.US, slippagePct)}% saved"
            else -> "+${"%.3f".format(Locale.US, slippagePct)}% slip"
        }
    }

    fun computeAuditEntryHash(
        prevHash: String,
        userId: String,
        actor: String,
        eventType: String,
        symbol: String,
        summary: String,
        exchangeTxId: String,
        timeLabel: String
    ): String {
        val canonical = listOf(
            prevHash.ifBlank { "GENESIS" },
            userId,
            actor,
            eventType,
            symbol,
            summary,
            exchangeTxId,
            timeLabel
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }.take(24)
    }

    fun verifyHashChain(entriesNewestFirst: List<AuditLogEntry>): Boolean {
        if (entriesNewestFirst.isEmpty()) return true
        // Every entry must carry a non-blank SHA-256 prefix matching its canonical content
        return entriesNewestFirst.all { entry ->
            val recomputed = computeAuditEntryHash(
                prevHash = entry.prevHash,
                userId = entry.userId,
                actor = entry.actor,
                eventType = entry.eventType,
                symbol = entry.symbol,
                summary = entry.summary,
                exchangeTxId = entry.exchangeTxId,
                timeLabel = entry.timeLabel
            )
            entry.entryHash == recomputed
        }
    }

    fun formatHeartbeatAge(heartbeatEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Pair<String, Boolean> {
        if (heartbeatEpochMs <= 0L) {
            return "OFFLINE • Waiting for first server tick" to false
        }
        val ageSec = max(0L, (nowEpochMs - heartbeatEpochMs) / 1000L)
        return when {
            ageSec < 45L -> "ONLINE • ${ageSec}s ago" to true
            ageSec < 120L -> "DELAYED • ${ageSec}s ago" to true
            else -> "STALE (${ageSec / 60L}m ago)" to false
        }
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round4(v: Double): Double = (v * 10000.0).roundToInt() / 10000.0

    data class SlippageCircuitBreakerResult(
        val tripped: Boolean,
        val spreadBps: Double,
        val ceilingBps: Double,
        val fallbackAction: String, // PASS, LIMIT_FALLBACK, BLOCKED
        val recommendedLimitPriceUsd: Double,
        val reason: String
    )

    data class TaxAndEodSummary(
        val realizedGainsUsd: Double,
        val realizedLossesUsd: Double,
        val netRealizedPnlUsd: Double,
        val unrealizedLossesUsd: Double,
        val losingPositionCount: Int,
        val estimatedTaxOffsetSavingsUsd: Double,
        val eodCheckpoints: List<EquityPoint>
    )

    fun evaluateSpreadCircuitBreaker(
        symbol: String,
        side: String,
        bidPriceUsd: Double,
        askPriceUsd: Double,
        spreadPct: Double,
        referencePriceUsd: Double,
        maxSlippageBps: Double,
        limitFallbackEnabled: Boolean
    ): SlippageCircuitBreakerResult {
        val cleanCeilingBps = maxSlippageBps.coerceIn(1.0, 500.0)
        val computedBps = when {
            bidPriceUsd > 0.0 && askPriceUsd > bidPriceUsd -> {
                val mid = (bidPriceUsd + askPriceUsd) / 2.0
                if (mid > 0.0) ((askPriceUsd - bidPriceUsd) / mid) * 10_000.0 else 0.0
            }
            spreadPct > 0.0 -> spreadPct * 100.0
            else -> 0.0
        }
        val cleanSpreadBps = round2(computedBps)
        val isBuy = side.uppercase(Locale.US).contains("BUY")
        val limitPx = if (isBuy) {
            when {
                bidPriceUsd > 0.0 -> bidPriceUsd
                referencePriceUsd > 0.0 -> referencePriceUsd * (1.0 - (cleanCeilingBps / 20_000.0))
                else -> 0.0
            }
        } else {
            when {
                askPriceUsd > 0.0 -> askPriceUsd
                referencePriceUsd > 0.0 -> referencePriceUsd * (1.0 + (cleanCeilingBps / 20_000.0))
                else -> 0.0
            }
        }

        if (cleanSpreadBps <= cleanCeilingBps) {
            return SlippageCircuitBreakerResult(
                tripped = false,
                spreadBps = cleanSpreadBps,
                ceilingBps = cleanCeilingBps,
                fallbackAction = "PASS",
                recommendedLimitPriceUsd = limitPx,
                reason = "Spread ${"%.1f".format(Locale.US, cleanSpreadBps)} bps within ${"%.0f".format(Locale.US, cleanCeilingBps)} bps limit."
            )
        }

        val fallback = if (limitFallbackEnabled && limitPx > 0.0) "LIMIT_FALLBACK" else "BLOCKED"
        val msg = if (fallback == "LIMIT_FALLBACK") {
            "Slippage Circuit Breaker ($symbol): Live spread ${"%.1f".format(Locale.US, cleanSpreadBps)} bps > ${"%.0f".format(Locale.US, cleanCeilingBps)} bps ceiling. Auto-routed $side to resting LIMIT order @ $${"%.4f".format(Locale.US, limitPx)}."
        } else {
            "Slippage Circuit Breaker ($symbol): Live spread ${"%.1f".format(Locale.US, cleanSpreadBps)} bps > ${"%.0f".format(Locale.US, cleanCeilingBps)} bps ceiling. Market $side blocked to protect execution price."
        }
        return SlippageCircuitBreakerResult(
            tripped = true,
            spreadBps = cleanSpreadBps,
            ceilingBps = cleanCeilingBps,
            fallbackAction = fallback,
            recommendedLimitPriceUsd = limitPx,
            reason = msg
        )
    }

    fun computeTaxAndEodSummary(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>
    ): TaxAndEodSummary {
        var realizedGains = 0.0
        var realizedLosses = 0.0
        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            if (tr.realizedPnlUsd >= 0.0) realizedGains += tr.realizedPnlUsd
            else realizedLosses += tr.realizedPnlUsd
        }
        val netRealized = realizedGains + realizedLosses

        var unrealizedLosses = 0.0
        var losingCount = 0
        for (pos in positions) {
            if (pos.quantity <= 0.0 || pos.entryPriceUsd <= 0.0) continue
            val curPx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            val pnl = (curPx - pos.entryPriceUsd) * pos.quantity
            if (pnl < -0.01) {
                unrealizedLosses += pnl
                losingCount++
            }
        }
        // Estimated 24% short-term tax offset on harvestable losses up to realized gains (or 24% deduction value)
        val offsetBase = if (realizedGains > 0.0) minOf(realizedGains, abs(unrealizedLosses)) else abs(unrealizedLosses)
        val estSavings = round2(offsetBase * 0.24)
        val eodPoints = equityHistory.filter { it.timeLabel.startsWith("EOD ", ignoreCase = true) }.takeLast(14)

        return TaxAndEodSummary(
            realizedGainsUsd = round2(realizedGains),
            realizedLossesUsd = round2(realizedLosses),
            netRealizedPnlUsd = round2(netRealized),
            unrealizedLossesUsd = round2(unrealizedLosses),
            losingPositionCount = losingCount,
            estimatedTaxOffsetSavingsUsd = estSavings,
            eodCheckpoints = eodPoints
        )
    }
}
