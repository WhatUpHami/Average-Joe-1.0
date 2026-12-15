package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CombinedBrokerPortfolioSummary
import com.example.data.FormatUtils
import com.example.data.SupportedCurrency
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale

@Composable
fun UpperWalletBrokerDropdown(
    summary: CombinedBrokerPortfolioSummary,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSyncAlpaca: () -> Unit,
    onOpenWalletsHub: () -> Unit,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "broker_dropdown_chevron"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = OceanBorderSubtle.copy(alpha = 0.7f))

        // Compact Dropdown Toggle Strip (48dp accessible touch height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onToggleExpanded)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("top_broker_dropdown_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (summary.alpacaConnected) HoneyAmber else SlateTextSecondary.copy(alpha = 0.5f))
                )
                Text(
                    text = if (expanded) {
                        "ALPACA WALLET & COMBINED TOTALS"
                    } else {
                        val alpTag = when {
                            !summary.alpacaConnected -> "Alpaca Not Synced"
                            summary.alpacaIsLiveEndpoint -> "Alpaca Live ${FormatUtils.formatCurrency(summary.alpacaEquityUsd, displayCurrency, fxRates)}"
                            else -> "Alpaca Paper ${FormatUtils.formatCurrency(summary.alpacaEquityUsd, displayCurrency, fxRates)}"
                        }
                        "$alpTag • Combined ${FormatUtils.formatCurrency(summary.combinedTotalEquityUsd, displayCurrency, fxRates)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (expanded) SeafoamCyan else SnowTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (expanded) "HIDE" else "ALPACA + COMBO",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse broker dropdown" else "Expand Alpaca and combined wallet",
                    tint = SeafoamCyan,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronRotation)
                )
            }
        }

        // Slide-down Tiers 2 (Alpaca Wallet) & 3 (Combined Kraken + Alpaca Results)
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = shrinkVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .testTag("top_broker_dropdown_content"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tier 2: Live Alpaca Wallet Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgCardAlt.copy(alpha = 0.92f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (summary.alpacaIsLiveEndpoint) HoneyAmber.copy(alpha = 0.7f) else OceanBorderSubtle,
                            RoundedCornerShape(14.dp)
                        )
                        .testTag("alpaca_dropdown_card")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        !summary.alpacaConnected -> "2. ALPACA WALLET (OFFLINE)"
                                        summary.alpacaIsLiveEndpoint -> "2. ALPACA LIVE WALLET"
                                        else -> "2. ALPACA PAPER WALLET"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                if (summary.alpacaSyncedAtLabel.isNotBlank()) {
                                    Text(
                                        text = "• ${summary.alpacaSyncedAtLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(IndigoPrimary.copy(alpha = 0.25f))
                                    .border(1.dp, IndigoPrimary.copy(alpha = 0.65f), RoundedCornerShape(50))
                                    .clickable(onClick = onSyncAlpaca)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("alpaca_dropdown_sync_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Sync Alpaca wallet",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "SYNC ALPACA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (summary.alpacaConnected) {
                            val alpacaPrimaryPnl = if (summary.alpacaUnrealizedPnlUsd != 0.0) {
                                summary.alpacaUnrealizedPnlUsd
                            } else {
                                summary.alpacaDayPnlUsd
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("EQUITY", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                    Text(
                                        text = FormatUtils.formatCurrency(summary.alpacaEquityUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("CASH / BP", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                    Text(
                                        text = FormatUtils.formatCurrency(
                                            maxOf(summary.alpacaCashUsd, summary.alpacaBuyingPowerUsd),
                                            displayCurrency,
                                            fxRates
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EmeraldGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("STOCKS (${summary.alpacaPositionCount})", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                    Text(
                                        text = "${FormatUtils.formatSignedCurrency(alpacaPrimaryPnl, displayCurrency, fxRates)} (${"%+.1f".format(Locale.US, summary.alpacaDayPnlPct)}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (alpacaPrimaryPnl >= 0.0) EmeraldGreen else CoralRed,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Day Trades: ${summary.alpacaDaytradeCount}/3 • ${if (summary.alpacaEquityUsd >= 25_000.0) "PDT Exempt >= $25k" else "Below $25k PDT threshold"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        } else {
                            Text(
                                text = "Add Alpaca API credentials in System & API Keys to view live US stock equity, buying power, and P&L here.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }

                // Tier 3: Combined Kraken + Alpaca Totals Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgCardAlt.copy(alpha = 0.96f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    SeafoamCyan.copy(alpha = 0.12f),
                                    HoneyAmber.copy(alpha = 0.10f)
                                )
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenWalletsHub)
                        .testTag("combined_brokers_dropdown_card")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "3. COMBINED KRAKEN + ALPACA",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "OPEN WALLETS ->",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("NET WORTH", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = FormatUtils.formatCurrency(summary.combinedTotalEquityUsd, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("BOT USD (90%)", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = FormatUtils.formatCurrency(summary.combinedBotDeployableUsd, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("COMBINED P&L", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = "${FormatUtils.formatSignedCurrency(summary.combinedNetPnlUsd, displayCurrency, fxRates)} (${"%+.1f".format(Locale.US, summary.combinedNetPnlPct)}%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (summary.combinedNetPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Crypto vs Stocks proportional bar
                        val cryptoFrac = (summary.cryptoSharePct / 100.0).toFloat().coerceIn(0.05f, 0.95f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(OceanBgCardAlt)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(cryptoFrac)
                                    .height(6.dp)
                                    .background(SeafoamCyan)
                            )
                            Box(
                                modifier = Modifier
                                    .weight((1f - cryptoFrac).coerceAtLeast(0.05f))
                                    .height(6.dp)
                                    .background(HoneyAmber)
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Crypto ${"%.0f".format(Locale.US, summary.cryptoSharePct)}% • Stocks ${"%.0f".format(Locale.US, summary.stockSharePct)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = "10% Buffer: ${FormatUtils.formatCurrency(summary.combinedSafetyBufferUsd, displayCurrency, fxRates)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
