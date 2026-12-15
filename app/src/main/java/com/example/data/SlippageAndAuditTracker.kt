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

enum class ExecutionBrokerVenue(
    val id: String,
    val displayLabel: String
) {
    KRAKEN("KRAKEN", "Kraken Crypto"),
    ALPACA("ALPACA", "Alpaca Equities")
}

data class BrokerVenueAuditRow(
    val broker: ExecutionBrokerVenue,
    val fillCount: Int,
    val liveFillCount: Int,
    val paperFillCount: Int,
    val measuredSlippageCount: Int,
    val totalVolumeUsd: Double,
    val totalFeesUsd: Double,
    val avgSlippageBps: Double,
    val avgFeeBps: Double,
    val totalExecutionDragBps: Double,
    val netSlippageUsd: Double,
    val totalDragUsd: Double,
    val priceImprovedCount: Int,
    val degradedFillCount: Int
)

data class PairExecutionAuditRow(
    val symbol: String,
    val broker: ExecutionBrokerVenue,
    val fillCount: Int,
    val totalVolumeUsd: Double,
    val avgSlippageBps: Double,
    val avgFeeBps: Double,
    val totalDragBps: Double,
    val totalFeesUsd: Double,
    val netSlippageUsd: Double,
    val totalDragUsd: Double,
    val sizingMultiplier: Double,
    val recommendLimitRouting: Boolean,
    val penaltyReason: String
)

data class BrokerExecutionAuditSummary(
    val totalAuditedFills: Int = 0,
    val measuredSlippageFills: Int = 0,
    val totalFeesPaidUsd: Double = 0.0,
    val netSlippageUsd: Double = 0.0,
    val totalDragUsd: Double = 0.0,
    val avgSlippageBps: Double = 0.0,
    val avgFeeBps: Double = 0.0,
    val avgTotalDragBps: Double = 0.0,
    val venueRows: List<BrokerVenueAuditRow> = emptyList(),
    val worstPairs: List<PairExecutionAuditRow> = emptyList(),
    val penalizedPairs: List<PairExecutionAuditRow> = emptyList(),
    val bestExecutionBrokerLabel: String = "Balanced",
    val auditHeadline: String = "Clean execution print — monitoring Kraken & Alpaca fees and fill slippage."
)

/**
 * Computes execution slippage (expected benchmark price vs. actual Kraken or Alpaca fill price),
 * broker-level fee + slippage attribution audits, and deterministic SHA-256 hash chains.
 */
object SlippageAndAuditTracker {

    fun resolveBrokerVenue(trade: TradeRecord): ExecutionBrokerVenue {
        val tx = trade.exchangeTxId
        val venue = trade.executionVenue
        val reason = trade.reason
        if (tx.contains("ALPACA", ignoreCase = true) ||
            venue.contains("ALPACA", ignoreCase = true) ||
            reason.contains("Alpaca", ignoreCase = true)
        ) {
            return ExecutionBrokerVenue.ALPACA
        }
        if (tx.contains("KRAKEN", ignoreCase = true) ||
            venue.contains("KRAKEN", ignoreCase = true) ||
            MarketCatalog.isCryptoSymbol(trade.symbol)
        ) {
            return ExecutionBrokerVenue.KRAKEN
        }
        return ExecutionBrokerVenue.ALPACA
    }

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
        var count = 0
        var sumPct = 0.0
        var sumUsd = 0.0
        var best = Double.POSITIVE_INFINITY
        var worst = Double.NEGATIVE_INFINITY
        for (tr in trades) {
            if (tr.expectedPriceUsd <= 0.0 || tr.priceUsd <= 0.0) continue
            count++
            sumPct += tr.slippagePct
            sumUsd += tr.slippageUsd
            if (tr.slippagePct < best) best = tr.slippagePct
            if (tr.slippagePct > worst) worst = tr.slippagePct
        }
        if (count == 0) {
            return PortfolioSlippageStats(
                measuredFillCount = 0,
                avgSlippagePct = 0.0,
                avgSlippageBps = 0.0,
                netSlippageUsd = 0.0,
                bestFillPct = 0.0,
                worstFillPct = 0.0
            )
        }
        val avgPct = sumPct / count
        return PortfolioSlippageStats(
            measuredFillCount = count,
            avgSlippagePct = round4(avgPct),
            avgSlippageBps = round2(avgPct * 100.0),
            netSlippageUsd = round2(sumUsd),
            bestFillPct = round4(best),
            worstFillPct = round4(worst)
        )
    }

    /**
     * Evaluates per-broker (Kraken vs. Alpaca) and per-pair fee + slippage execution drag.
     * Feeds automatic position-size penalties and limit-routing recommendations back to Prometheus.
     */
    fun computeBrokerExecutionAudit(trades: List<TradeRecord>): BrokerExecutionAuditSummary {
        if (trades.isEmpty()) {
            return BrokerExecutionAuditSummary()
        }

        class VenueAccum(val broker: ExecutionBrokerVenue) {
            var fillCount = 0
            var liveCount = 0
            var paperCount = 0
            var measuredSlipCount = 0
            var volumeUsd = 0.0
            var feesUsd = 0.0
            var slipUsd = 0.0
            var slipBpsSum = 0.0
            var feeBpsSum = 0.0
            var feeBpsCount = 0
            var improvedCount = 0
            var degradedCount = 0
        }

        class PairAccum(val symbol: String, val broker: ExecutionBrokerVenue) {
            var fillCount = 0
            var measuredSlipCount = 0
            var volumeUsd = 0.0
            var feesUsd = 0.0
            var slipUsd = 0.0
            var slipBpsSum = 0.0
            var feeBpsSum = 0.0
            var feeBpsCount = 0
        }

        val venueAccums = HashMap<ExecutionBrokerVenue, VenueAccum>(2)
        val pairAccums = HashMap<String, PairAccum>(16)

        var totalFills = 0
        var measuredSlipFills = 0
        var totalFeesUsd = 0.0
        var totalSlipUsd = 0.0
        var allSlipBpsSum = 0.0
        var allFeeBpsSum = 0.0
        var allFeeBpsCount = 0

        for (tr in trades) {
            if (!tr.action.equals("BUY", ignoreCase = true) && !tr.action.equals("SELL", ignoreCase = true)) continue
            val broker = resolveBrokerVenue(tr)
            val cleanSym = MarketCatalog.cleanSymbol(tr.symbol)
            if (cleanSym.isBlank()) continue

            totalFills++
            val notionalUsd = when {
                tr.valueUsd > 0.0 -> tr.valueUsd
                tr.priceUsd > 0.0 && tr.quantity > 0.0 -> tr.priceUsd * tr.quantity
                else -> 0.0
            }
            val isLive = tr.mode.contains("LIVE", ignoreCase = true) ||
                tr.exchangeTxId.contains("_LIVE", ignoreCase = true)
            val hasSlip = tr.expectedPriceUsd > 0.0 && tr.priceUsd > 0.0
            val slipBps = if (hasSlip) tr.slippagePct * 100.0 else 0.0
            val feeBps = if (tr.feeUsd > 0.0 && notionalUsd > 0.0) (tr.feeUsd / notionalUsd) * 10_000.0 else 0.0

            val vAcc = venueAccums.getOrPut(broker) { VenueAccum(broker) }
            vAcc.fillCount++
            if (isLive) vAcc.liveCount++ else vAcc.paperCount++
            vAcc.volumeUsd += notionalUsd
            vAcc.feesUsd += tr.feeUsd
            totalFeesUsd += tr.feeUsd

            val pAcc = pairAccums.getOrPut(cleanSym) { PairAccum(cleanSym, broker) }
            pAcc.fillCount++
            pAcc.volumeUsd += notionalUsd
            pAcc.feesUsd += tr.feeUsd

            if (hasSlip) {
                measuredSlipFills++
                vAcc.measuredSlipCount++
                vAcc.slipUsd += tr.slippageUsd
                vAcc.slipBpsSum += slipBps
                if (tr.slippagePct < -0.0005) vAcc.improvedCount++
                else if (tr.slippagePct > 0.08) vAcc.degradedCount++

                pAcc.measuredSlipCount++
                pAcc.slipUsd += tr.slippageUsd
                pAcc.slipBpsSum += slipBps
                totalSlipUsd += tr.slippageUsd
                allSlipBpsSum += slipBps
            }

            if (feeBps > 0.0 || tr.feeUsd > 0.0) {
                vAcc.feeBpsSum += feeBps
                vAcc.feeBpsCount++
                pAcc.feeBpsSum += feeBps
                pAcc.feeBpsCount++
                allFeeBpsSum += feeBps
                allFeeBpsCount++
            }
        }

        if (totalFills == 0) {
            return BrokerExecutionAuditSummary()
        }

        val venueRows = venueAccums.values
            .sortedByDescending { it.fillCount }
            .map { acc ->
                val avgSlip = if (acc.measuredSlipCount > 0) acc.slipBpsSum / acc.measuredSlipCount else 0.0
                val avgFee = if (acc.feeBpsCount > 0) acc.feeBpsSum / acc.feeBpsCount else 0.0
                val dragUsd = acc.feesUsd + acc.slipUsd
                BrokerVenueAuditRow(
                    broker = acc.broker,
                    fillCount = acc.fillCount,
                    liveFillCount = acc.liveCount,
                    paperFillCount = acc.paperCount,
                    measuredSlippageCount = acc.measuredSlipCount,
                    totalVolumeUsd = round2(acc.volumeUsd),
                    totalFeesUsd = round2(acc.feesUsd),
                    avgSlippageBps = round2(avgSlip),
                    avgFeeBps = round2(avgFee),
                    totalExecutionDragBps = round2(avgSlip + avgFee),
                    netSlippageUsd = round2(acc.slipUsd),
                    totalDragUsd = round2(dragUsd),
                    priceImprovedCount = acc.improvedCount,
                    degradedFillCount = acc.degradedCount
                )
            }

        val pairRows = pairAccums.values
            .map { acc ->
                val avgSlip = if (acc.measuredSlipCount > 0) acc.slipBpsSum / acc.measuredSlipCount else 0.0
                val avgFee = if (acc.feeBpsCount > 0) acc.feeBpsSum / acc.feeBpsCount else 0.0
                val totalDragBps = avgSlip + avgFee
                val (mult, useLimit, penReason) = when {
                    acc.measuredSlipCount >= 2 && avgSlip > 65.0 ->
                        Triple(0.55, true, "Severe slippage (${round2(avgSlip)} bps) -> 0.55x + LIMIT")
                    acc.fillCount >= 2 && totalDragBps > 85.0 ->
                        Triple(0.55, true, "Severe fee+slip drag (${round2(totalDragBps)} bps) -> 0.55x + LIMIT")
                    acc.measuredSlipCount >= 2 && avgSlip > 40.0 ->
                        Triple(0.70, true, "Elevated slippage (${round2(avgSlip)} bps) -> 0.70x + LIMIT")
                    acc.fillCount >= 2 && totalDragBps > 55.0 ->
                        Triple(0.75, true, "High fee+spread erosion (${round2(totalDragBps)} bps) -> 0.75x + LIMIT")
                    acc.measuredSlipCount >= 2 && avgSlip > 22.0 ->
                        Triple(0.85, false, "Moderate slippage (${round2(avgSlip)} bps) -> 0.85x")
                    acc.fillCount >= 2 && totalDragBps > 35.0 ->
                        Triple(0.85, true, "Spread+fee friction (${round2(totalDragBps)} bps) -> 0.85x + LIMIT")
                    else ->
                        Triple(1.0, false, "Clean execution")
                }
                PairExecutionAuditRow(
                    symbol = acc.symbol,
                    broker = acc.broker,
                    fillCount = acc.fillCount,
                    totalVolumeUsd = round2(acc.volumeUsd),
                    avgSlippageBps = round2(avgSlip),
                    avgFeeBps = round2(avgFee),
                    totalDragBps = round2(totalDragBps),
                    totalFeesUsd = round2(acc.feesUsd),
                    netSlippageUsd = round2(acc.slipUsd),
                    totalDragUsd = round2(acc.feesUsd + acc.slipUsd),
                    sizingMultiplier = mult,
                    recommendLimitRouting = useLimit,
                    penaltyReason = penReason
                )
            }
            .sortedByDescending { it.totalDragBps }

        val penalized = pairRows.filter { it.sizingMultiplier < 1.0 }
        val avgSlipAll = if (measuredSlipFills > 0) allSlipBpsSum / measuredSlipFills else 0.0
        val avgFeeAll = if (allFeeBpsCount > 0) allFeeBpsSum / allFeeBpsCount else 0.0
        val avgDragAll = avgSlipAll + avgFeeAll
        val totalDragUsd = totalFeesUsd + totalSlipUsd

        val bestBrokerLabel = if (venueRows.size >= 2) {
            val best = venueRows.minByOrNull { it.totalExecutionDragBps }
            best?.let { "${it.broker.displayLabel} (${"%.1f".format(Locale.US, it.totalExecutionDragBps)} bps drag)" } ?: "Balanced"
        } else {
            venueRows.firstOrNull()?.let { "${it.broker.displayLabel} (${"%.1f".format(Locale.US, it.totalExecutionDragBps)} bps drag)" } ?: "Balanced"
        }

        val headline = when {
            penalized.isNotEmpty() -> {
                val topBad = penalized.first()
                "Spread & fee audit throttled ${penalized.joinToString(", ") { it.symbol }} (worst: ${topBad.symbol} @ ${"%.1f".format(Locale.US, topBad.totalDragBps)} bps drag on ${topBad.broker.displayLabel})."
            }
            measuredSlipFills > 0 || totalFeesUsd > 0.0 ->
                "Clean broker execution across $totalFills fills: ${"%.1f".format(Locale.US, avgDragAll)} bps avg drag (\$${"%.2f".format(Locale.US, totalDragUsd)} total fees+slip)."
            else ->
                "Clean execution print across $totalFills fills — monitoring Kraken & Alpaca fees and fill slippage."
        }

        return BrokerExecutionAuditSummary(
            totalAuditedFills = totalFills,
            measuredSlippageFills = measuredSlipFills,
            totalFeesPaidUsd = round2(totalFeesUsd),
            netSlippageUsd = round2(totalSlipUsd),
            totalDragUsd = round2(totalDragUsd),
            avgSlippageBps = round2(avgSlipAll),
            avgFeeBps = round2(avgFeeAll),
            avgTotalDragBps = round2(avgDragAll),
            venueRows = venueRows,
            worstPairs = pairRows.take(5),
            penalizedPairs = penalized,
            bestExecutionBrokerLabel = bestBrokerLabel,
            auditHeadline = headline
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
        val unrealizedPnlUsd: Double,
        val losingPositionCount: Int,
        val openPositionCount: Int,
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
        var unrealizedTotal = 0.0
        var losingCount = 0
        var openCount = 0
        for (pos in positions) {
            if (pos.quantity <= 0.0 || pos.entryPriceUsd <= 0.0) continue
            openCount++
            val curPx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            val pnl = (curPx - pos.entryPriceUsd) * pos.quantity
            unrealizedTotal += pnl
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
            unrealizedPnlUsd = round2(unrealizedTotal),
            losingPositionCount = losingCount,
            openPositionCount = openCount,
            estimatedTaxOffsetSavingsUsd = estSavings,
            eodCheckpoints = eodPoints
        )
    }
}
