package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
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

fun LazyListScope.livePnlSummaryItems(
    summary: LivePnlSummary,
    trades: List<TradeRecord>,
    selectedFilter: String,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onSelectFilter: (String) -> Unit,
    onOpenTickerWindow: (String) -> Unit
) {
    // 1. Live Net P&L Hero Summary Card
    item {
        val netColor = if (summary.netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed
        val totalMagnitude = (summary.grossGainsUsd + summary.grossLossesUsd).coerceAtLeast(0.01)
        val gainFraction = (summary.grossGainsUsd / totalMagnitude).toFloat().coerceIn(0.04f, 0.96f)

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
                        text = "LIVE GAINS & LOSSES SUMMARY",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Live 1m • ${summary.updatedTimeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${FormatUtils.formatSignedCurrency(summary.netTotalPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(summary.netTotalPnlPct)}%)",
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
                        value = FormatUtils.formatSignedCurrency(summary.realizedPnlUsd, displayCurrency, fxRates),
                        color = if (summary.realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "UNREALIZED OPEN",
                        value = FormatUtils.formatSignedCurrency(summary.unrealizedPnlUsd, displayCurrency, fxRates),
                        color = if (summary.unrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "FEES PAID",
                        value = "-$${"%.2f".format(summary.totalFeesUsd)}",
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
                        value = "${FormatUtils.formatSignedCurrency(summary.stockNetPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(summary.stockNetPnlPct)}%)",
                        color = if (summary.stockNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "CRYPTO NET P&L",
                        value = "${FormatUtils.formatSignedCurrency(summary.cryptoNetPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(summary.cryptoNetPnlPct)}%)",
                        color = if (summary.cryptoNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Visual Gross Gains vs Gross Losses Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "GROSS GAINS +$${"%,.2f".format(summary.grossGainsUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "GROSS LOSSES -$${"%,.2f".format(summary.grossLossesUsd)}",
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

fun LazyListScope.botLifetimePnlItems(
    summary: LiveBotPnlSummary,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenTickerWindow: (String) -> Unit,
    onRefreshLivePull: () -> Unit
) {
    // 1. Live Pull + Lifetime Hero Card
    item {
        val netColor = if (summary.lifetimeNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
        val totalMagnitude = (summary.lifetimeGrossGainsUsd + summary.lifetimeGrossLossesUsd).coerceAtLeast(0.01)
        val gainFraction = (summary.lifetimeGrossGainsUsd / totalMagnitude).toFloat().coerceIn(0.04f, 0.96f)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, netColor.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                .testTag("bot_lifetime_pnl_hero_${summary.botKey.lowercase()}")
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
                            text = "${summary.botLabel.uppercase()} • LIFETIME P&L",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "LIVE 1M PULL • Synced ${summary.updatedTimeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen
                        )
                    }
                    DeskActionButton(
                        label = "LIVE PULL",
                        bgColor = IndigoPrimary,
                        onClick = onRefreshLivePull,
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("bot_pnl_live_pull_${summary.botKey.lowercase()}")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = FormatUtils.formatSignedCurrency(summary.lifetimeNetPnlUsd, displayCurrency, fxRates),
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
                        label = "LIFETIME REALIZED",
                        value = FormatUtils.formatSignedCurrency(summary.lifetimeRealizedPnlUsd, displayCurrency, fxRates),
                        color = if (summary.lifetimeRealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "LIVE OPEN P&L",
                        value = FormatUtils.formatSignedCurrency(summary.liveUnrealizedPnlUsd, displayCurrency, fxRates),
                        color = if (summary.liveUnrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                    PnlMiniMetric(
                        label = "LIFETIME FEES",
                        value = "-$${"%.2f".format(summary.totalFeesUsd)}",
                        color = HoneyAmber
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LIFETIME GAINS +$${"%,.2f".format(summary.lifetimeGrossGainsUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "LIFETIME LOSSES -$${"%,.2f".format(summary.lifetimeGrossLossesUsd)}",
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

