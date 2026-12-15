package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AssetPnlBreakdown
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlin.math.abs
import kotlin.math.max

enum class PnlViewInterval(val label: String, val durationMs: Long?) {
    LIVE("LIVE", null),
    MIN_1("1m", 60 * 1000L),
    MIN_5("5m", 5 * 60 * 1000L),
    MIN_30("30m", 30 * 60 * 1000L),
    HR_4("4H", 4 * 60 * 60 * 1000L),
    HR_12("12H", 12 * 60 * 60 * 1000L),
    DAY_1("1D", 24 * 60 * 60 * 1000L),
    WEEK_1("1W", 7 * 24 * 60 * 60 * 1000L),
    MONTH_1("1MO", 30 * 24 * 60 * 60 * 1000L),
    YEAR_1("1Y", 365 * 24 * 60 * 60 * 1000L)
}

fun filterSummaryForInterval(
    baseSummary: LivePnlSummary,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint>,
    interval: PnlViewInterval,
    totalEquityUsd: Double
): LivePnlSummary {
    if (interval == PnlViewInterval.LIVE || interval.durationMs == null) {
        return baseSummary
    }
    val now = System.currentTimeMillis()
    val cutoff = now - interval.durationMs

    val filteredTrades = trades.filter { t ->
        val tMs = t.createdAt?.toDate()?.time ?: (now - 1000L)
        tMs >= cutoff
    }

    val closedSells = filteredTrades.filter { it.action == "SELL" }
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

    val totalClosed = winCount + lossCount
    val winRatePct = if (totalClosed > 0) (winCount.toDouble() / totalClosed.toDouble()) * 100.0 else 0.0
    val profitFactor = when {
        grossLosses > 0.001 -> grossWins / grossLosses
        grossWins > 0.0 -> 9.99
        else -> 1.0
    }

    val matchingEq = equityHistory.minByOrNull { abs((it.createdAt?.toDate()?.time ?: 0L) - cutoff) }
    val hasValidMatchingEq = equityHistory.size >= 2 && matchingEq != null && matchingEq.equityUsd > 0.0
    val netPnl = if (hasValidMatchingEq) {
        totalEquityUsd - matchingEq!!.equityUsd
    } else {
        realizedSum + baseSummary.unrealizedPnlUsd
    }
    val startEq = if (hasValidMatchingEq) {
        matchingEq!!.equityUsd
    } else {
        (totalEquityUsd - netPnl).takeIf { it > 0.0 } ?: 0.0
    }
    val netPct = if (startEq > 0.001) (netPnl / startEq) * 100.0 else 0.0

    return baseSummary.copy(
        netTotalPnlUsd = netPnl,
        netTotalPnlPct = netPct,
        realizedPnlUsd = realizedSum,
        unrealizedPnlUsd = baseSummary.unrealizedPnlUsd,
        grossGainsUsd = grossWins + max(0.0, baseSummary.unrealizedPnlUsd),
        grossLossesUsd = grossLosses + max(0.0, -baseSummary.unrealizedPnlUsd),
        winCount = winCount,
        lossCount = lossCount,
        winRatePct = winRatePct,
        profitFactor = profitFactor,
        bestTradeSymbol = bestSym,
        bestTradePnlUsd = bestPnl,
        worstTradeSymbol = worstSym,
        worstTradePnlUsd = worstPnl,
        updatedTimeLabel = "Interval: ${interval.label}"
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.livePnlSummaryItems(
    summary: LivePnlSummary,
    trades: List<TradeRecord>,
    positions: List<PortfolioPosition> = emptyList(),
    quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
    account: UserAccount = UserAccount(),
    equityHistory: List<EquityPoint> = emptyList(),
    totalEquityUsd: Double = 0.0,
    selectedInterval: PnlViewInterval = PnlViewInterval.LIVE,
    onSelectInterval: (PnlViewInterval) -> Unit = {},
    selectedFilter: String,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onSelectFilter: (String) -> Unit,
    onOpenTickerWindow: (String) -> Unit
) {
    val activeSummary = filterSummaryForInterval(summary, trades, equityHistory, selectedInterval, totalEquityUsd)
    // 1. Live Net P&L Hero Summary Card
    item {
        val netColor = if (activeSummary.netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed
        val totalMagnitude = (activeSummary.grossGainsUsd + activeSummary.grossLossesUsd).coerceAtLeast(0.01)
        val gainFraction = (activeSummary.grossGainsUsd / totalMagnitude).toFloat().coerceIn(0.04f, 0.96f)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, netColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .testTag("live_pnl_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(netColor.copy(alpha = 0.14f), OceanBgCard)
                        )
                    )
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GAINS & LOSSES SUMMARY",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeSummary.updatedTimeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Interval Selection Pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    for (interval in PnlViewInterval.entries) {
                        val selected = selectedInterval == interval
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                .clickable { onSelectInterval(interval) }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .testTag("pnl_interval_${interval.name.lowercase()}")
                        ) {
                            Text(
                                text = interval.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SnowTextPrimary else SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = "${FormatUtils.formatSignedCurrency(activeSummary.netTotalPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(activeSummary.netTotalPnlPct)}%)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = netColor,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Realized vs Unrealized Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "REALIZED P&L",
                        value = FormatUtils.formatSignedCurrency(activeSummary.realizedPnlUsd, displayCurrency, fxRates),
                        color = if (activeSummary.realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "UNREALIZED OPEN",
                        value = FormatUtils.formatSignedCurrency(activeSummary.unrealizedPnlUsd, displayCurrency, fxRates),
                        color = if (activeSummary.unrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "FEES PAID",
                        value = "-$${"%.2f".format(activeSummary.totalFeesUsd)}",
                        color = HoneyAmber
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "STOCKS NET P&L",
                        value = "${FormatUtils.formatSignedCurrency(activeSummary.stockNetPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(activeSummary.stockNetPnlPct)}%)",
                        color = if (activeSummary.stockNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "CRYPTO NET P&L",
                        value = "${FormatUtils.formatSignedCurrency(activeSummary.cryptoNetPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(activeSummary.cryptoNetPnlPct)}%)",
                        color = if (activeSummary.cryptoNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Visual Gross Gains vs Gross Losses Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "GROSS GAINS +$${"%,.2f".format(activeSummary.grossGainsUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "GROSS LOSSES -$${"%,.2f".format(activeSummary.grossLossesUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CoralRed.copy(alpha = 0.78f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(gainFraction)
                            .height(9.dp)
                            .background(EmeraldGreen)
                    )
                }
            }
        }
    }

    // 1B. Interactive Crypto vs. Stocks Losses Chart (1m up to 1Y)
    item {
        CryptoVsStockLossesChart(
            trades = trades,
            positions = positions,
            quotesMap = quotesMap,
            account = account,
            displayCurrency = displayCurrency,
            fxRates = fxRates,
            equityHistory = equityHistory,
            initialTimeframe = LossChartTimeframe.MIN_1,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // 2. Pro Quant Edge Telemetry Card (Features often missing from retail trading apps)
    item {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                .testTag("quant_edge_telemetry_card")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "PRO QUANT EDGE & BOT ATTRIBUTION",
                    style = MaterialTheme.typography.labelLarge,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "WIN RATE",
                        value = "${"%.0f".format(summary.winRatePct)}% (${summary.winCount}W-${summary.lossCount}L)",
                        color = if (summary.winRatePct >= 50.0) EmeraldGreen else HoneyAmber
                    )
                    PnlMiniMetric(
                        label = "PROFIT FACTOR",
                        value = "${"%.2f".format(summary.profitFactor)}x",
                        color = if (summary.profitFactor >= 1.25) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "EXPECTANCY",
                        value = FormatUtils.formatSignedCurrency(summary.expectancyPerTradeUsd, displayCurrency, fxRates),
                        color = if (summary.expectancyPerTradeUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "MAX DRAWDOWN",
                        value = "-${"%.2f".format(summary.maxDrawdownPct)}%",
                        color = CoralRed
                    )
                    PnlMiniMetric(
                        label = "PROFIT BOT P&L",
                        value = FormatUtils.formatSignedCurrency(summary.profitBotNetPnlUsd, displayCurrency, fxRates),
                        color = if (summary.profitBotNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "CRYPTO BOT P&L",
                        value = FormatUtils.formatSignedCurrency(summary.cryptoBotNetPnlUsd, displayCurrency, fxRates),
                        color = if (summary.cryptoBotNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Best: ${summary.bestTradeSymbol} (${"%+.2f".format(summary.bestTradePnlUsd)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen
                    )
                    Text(
                        text = "Worst: ${summary.worstTradeSymbol} (${"%+.2f".format(summary.worstTradePnlUsd)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed
                    )
                }
            }
        }
    }

    // 3. Per-Asset P&L Breakdown
    item {
        Text(
            text = "LIVE P&L BY ASSET (${summary.assetBreakdowns.size})",
            style = MaterialTheme.typography.labelLarge,
            color = SeafoamCyan,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }

    if (summary.assetBreakdowns.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = OceanBgCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No open holdings or filled trades yet. Bots will populate live P&L rows here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(summary.assetBreakdowns, key = { "pnl_${it.symbol}" }) { row ->
            AssetPnlRowCard(row = row, onOpenTicker = { onOpenTickerWindow(row.symbol) })
        }
    }

    // 4. Realized Trade Gains & Losses Filter + Log
    item {
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CLOSED TRADES P&L",
                style = MaterialTheme.typography.labelLarge,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (tag in listOf("ALL", "PROFIT-BOT", "CRYPTO-BOT")) {
                    val selected = selectedFilter == tag
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                            .clickable { onSelectFilter(tag) }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    val closedTrades = trades
        .filter { it.action == "SELL" }
        .filter { selectedFilter == "ALL" || it.reason.contains(selectedFilter, ignoreCase = true) }
        .take(20)

    if (closedTrades.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCardAlt,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No closed sell trades match filter ($selectedFilter) yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        items(closedTrades, key = { it.id.ifBlank { "${it.symbol}_${it.timeLabel}_${it.valueUsd}" } }) { trade ->
            val pnlColor = if (trade.realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, pnlColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .clickable { onOpenTickerWindow(trade.symbol) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${trade.symbol} • ${trade.orderType} (${trade.timeLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = trade.reason.ifBlank { "Executed @ ${FormatUtils.formatPriceUsd(trade.priceUsd)}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${if (trade.realizedPnlUsd >= 0.0) "+" else "-"}$${"%.2f".format(abs(trade.realizedPnlUsd))}",
                        style = MaterialTheme.typography.titleSmall,
                        color = pnlColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PnlMiniMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AssetPnlRowCard(
    row: AssetPnlBreakdown,
    onOpenTicker: () -> Unit
) {
    val netColor = if (row.netPnlUsd >= 0.0) EmeraldGreen else CoralRed
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            .clickable { onOpenTicker() }
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = row.symbol,
                        style = MaterialTheme.typography.titleSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (row.heldQty > 0.0) {
                            "${FormatUtils.formatUnits(row.heldQty)} sh @ ${FormatUtils.formatPriceUsd(row.currentPriceUsd)}"
                        } else {
                            "Closed • W:${row.winTrades} / L:${row.lossTrades}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Net ${if (row.netPnlUsd >= 0.0) "+" else "-"}$${"%.2f".format(abs(row.netPnlUsd))} (${"%+.2f".format(row.roiPct)}%)",
                        style = MaterialTheme.typography.titleSmall,
                        color = netColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Open ${"%+.2f".format(row.unrealizedUsd)} • Closed ${"%+.2f".format(row.realizedUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
    }
}

fun filterBotSummaryForInterval(
    baseSummary: LiveBotPnlSummary,
    interval: PnlViewInterval
): LiveBotPnlSummary {
    if (interval == PnlViewInterval.LIVE || interval.durationMs == null) {
        return baseSummary
    }
    val now = System.currentTimeMillis()
    val cutoff = now - interval.durationMs

    val filteredClosed = baseSummary.closedBotTrades.filter { t ->
        val tMs = t.createdAt?.toDate()?.time ?: (now - 1000L)
        tMs >= cutoff
    }

    var realizedSum = 0.0
    var grossWins = 0.0
    var grossLosses = 0.0
    var winCount = 0
    var lossCount = 0
    var bestSym = "—"
    var bestPnl = 0.0
    var worstSym = "—"
    var worstPnl = 0.0

    for (t in filteredClosed) {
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

    val totalClosed = winCount + lossCount
    val winRatePct = if (totalClosed > 0) (winCount.toDouble() / totalClosed.toDouble()) * 100.0 else 0.0
    val profitFactor = when {
        grossLosses > 0.001 -> grossWins / grossLosses
        grossWins > 0.0 -> 9.99
        else -> 1.0
    }
    val netPnl = realizedSum + baseSummary.liveUnrealizedPnlUsd

    return baseSummary.copy(
        lifetimeNetPnlUsd = netPnl,
        lifetimeRealizedPnlUsd = realizedSum,
        lifetimeGrossGainsUsd = grossWins + max(0.0, baseSummary.liveUnrealizedPnlUsd),
        lifetimeGrossLossesUsd = grossLosses + max(0.0, -baseSummary.liveUnrealizedPnlUsd),
        winCount = winCount,
        lossCount = lossCount,
        winRatePct = winRatePct,
        profitFactor = profitFactor,
        bestSymbol = bestSym,
        bestPnlUsd = bestPnl,
        worstSymbol = worstSym,
        worstPnlUsd = worstPnl,
        closedBotTrades = filteredClosed,
        updatedTimeLabel = "Interval: ${interval.label}"
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.botLifetimePnlItems(
    summary: LiveBotPnlSummary,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    selectedInterval: PnlViewInterval = PnlViewInterval.LIVE,
    onSelectInterval: (PnlViewInterval) -> Unit = {},
    onOpenTickerWindow: (String) -> Unit,
    onRefreshLivePull: () -> Unit
) {
    val activeSummary = filterBotSummaryForInterval(summary, selectedInterval)
    // 1. Live Pull + Lifetime Hero Card
    item {
        val netColor = if (activeSummary.lifetimeNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
        val totalMagnitude = (activeSummary.lifetimeGrossGainsUsd + activeSummary.lifetimeGrossLossesUsd).coerceAtLeast(0.01)
        val gainFraction = (activeSummary.lifetimeGrossGainsUsd / totalMagnitude).toFloat().coerceIn(0.04f, 0.96f)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, netColor.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                .testTag("bot_lifetime_pnl_hero_${activeSummary.botKey.lowercase()}")
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(netColor.copy(alpha = 0.14f), OceanBgCard)
                        )
                    )
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeSummary.botLabel.uppercase()} • GAINS & LOSSES",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "1M DESK SYNC • ${activeSummary.updatedTimeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan
                        )
                    }
                    DeskActionButton(
                        label = "LIVE PULL",
                        bgColor = IndigoPrimary,
                        onClick = onRefreshLivePull,
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("bot_pnl_live_pull_${activeSummary.botKey.lowercase()}")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Interval Selection Pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    for (interval in PnlViewInterval.entries) {
                        val selected = selectedInterval == interval
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                .clickable { onSelectInterval(interval) }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .testTag("bot_pnl_interval_${activeSummary.botKey.lowercase()}_${interval.name.lowercase()}")
                        ) {
                            Text(
                                text = interval.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SnowTextPrimary else SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = FormatUtils.formatSignedCurrency(activeSummary.lifetimeNetPnlUsd, displayCurrency, fxRates),
                    style = MaterialTheme.typography.headlineSmall,
                    color = netColor,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "REALIZED P&L",
                        value = FormatUtils.formatSignedCurrency(activeSummary.lifetimeRealizedPnlUsd, displayCurrency, fxRates),
                        color = if (activeSummary.lifetimeRealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "LIVE OPEN P&L",
                        value = FormatUtils.formatSignedCurrency(activeSummary.liveUnrealizedPnlUsd, displayCurrency, fxRates),
                        color = if (activeSummary.liveUnrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "FEES PAID",
                        value = "-$${"%.2f".format(activeSummary.totalFeesUsd)}",
                        color = HoneyAmber
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "GAINS +$${"%,.2f".format(activeSummary.lifetimeGrossGainsUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "LOSSES -$${"%,.2f".format(activeSummary.lifetimeGrossLossesUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CoralRed.copy(alpha = 0.78f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(gainFraction)
                            .height(9.dp)
                            .background(EmeraldGreen)
                    )
                }
            }
        }
    }

    // 2. Lifetime Bot Telemetry Card
    item {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "LIFETIME EXECUTION & RISK METRICS",
                    style = MaterialTheme.typography.labelLarge,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "WIN RATE",
                        value = "${"%.0f".format(summary.winRatePct)}% (${summary.winCount}W-${summary.lossCount}L)",
                        color = if (summary.winRatePct >= 50.0) EmeraldGreen else HoneyAmber
                    )
                    PnlMiniMetric(
                        label = "PROFIT FACTOR",
                        value = "${"%.2f".format(summary.profitFactor)}x",
                        color = if (summary.profitFactor >= 1.25) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "EXPECTANCY",
                        value = FormatUtils.formatSignedCurrency(summary.expectancyPerTradeUsd, displayCurrency, fxRates),
                        color = if (summary.expectancyPerTradeUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PnlMiniMetric(
                        label = "LIFETIME FILLS",
                        value = "${summary.totalBuyCount}B / ${summary.totalSellCount}S",
                        color = SnowTextPrimary
                    )
                    PnlMiniMetric(
                        label = "TRADED VOLUME",
                        value = FormatUtils.formatCurrency(summary.totalVolumeUsd, displayCurrency, fxRates),
                        color = SeafoamCyan
                    )
                    PnlMiniMetric(
                        label = "OPEN EXPOSURE",
                        value = FormatUtils.formatCurrency(summary.openValueUsd, displayCurrency, fxRates),
                        color = HoneyAmber
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Best: ${summary.bestSymbol} (${"%+.2f".format(summary.bestPnlUsd)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen
                    )
                    Text(
                        text = "Worst: ${summary.worstSymbol} (${"%+.2f".format(summary.worstPnlUsd)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed
                    )
                }
            }
        }
    }

    // 3. Per-Asset Lifetime & Live Open Breakdown
    item {
        Text(
            text = "${summary.botLabel.uppercase()} BY ASSET (${summary.perAssetRows.size})",
            style = MaterialTheme.typography.labelLarge,
            color = SeafoamCyan,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }

    if (summary.perAssetRows.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = OceanBgCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No ${summary.botLabel} trades recorded yet. Once this bot buys or closes positions, lifetime gains, losses, and live 1m open P&L appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(summary.perAssetRows, key = { "${summary.botKey}_asset_${it.symbol}" }) { row ->
            AssetPnlRowCard(row = row, onOpenTicker = { onOpenTickerWindow(row.symbol) })
        }
    }

    // 4. Closed Lifetime Bot Trades Tape
    item {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "LIFETIME CLOSED ${summary.botLabel.uppercase()} TRADES (${summary.closedBotTrades.size})",
            style = MaterialTheme.typography.labelLarge,
            color = SeafoamCyan,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }

    if (summary.closedBotTrades.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCardAlt,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No closed ${summary.botLabel} exits recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    } else {
        items(
            summary.closedBotTrades.take(100),
            key = { "${summary.botKey}_closed_${it.id.ifBlank { "${it.symbol}_${it.timeLabel}_${it.valueUsd}_${it.realizedPnlUsd}" }}" }
        ) { trade ->
            val pnlColor = if (trade.realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, pnlColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .clickable { onOpenTickerWindow(trade.symbol) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${trade.symbol} • ${trade.orderType} (${trade.timeLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = trade.reason.ifBlank { "Closed @ ${FormatUtils.formatPriceUsd(trade.priceUsd)}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${if (trade.realizedPnlUsd >= 0.0) "+" else "-"}$${"%.2f".format(abs(trade.realizedPnlUsd))}",
                        style = MaterialTheme.typography.titleSmall,
                        color = pnlColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

