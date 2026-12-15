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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CapitalModeSplits
import com.example.data.FormatUtils
import com.example.data.SupportedCurrency
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveModeBadgesRow(
    splits: CapitalModeSplits,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (splits.krakenLiveActive) {
            VenueModeBadge(
                label = "KRAKEN LIVE",
                color = EmeraldGreen,
                tag = "mode_badge_kraken_live"
            )
        }
        if (splits.alpacaLiveActive) {
            VenueModeBadge(
                label = "ALPACA LIVE",
                color = SeafoamCyan,
                tag = "mode_badge_alpaca_live"
            )
        }
        if (splits.paperTradingActive) {
            VenueModeBadge(
                label = "PAPER TRADING",
                color = HoneyAmber,
                tag = "mode_badge_paper"
            )
        }
    }
}

@Composable
private fun VenueModeBadge(
    label: String,
    color: Color,
    tag: String
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.72f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
fun ModeIsolatedBalancesStrip(
    splits: CapitalModeSplits,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    includeVaultInPaper: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(OceanBgCardAlt, OceanBgCardAlt.copy(alpha = 0.85f))
                )
            )
            .border(1.dp, OceanBorderSubtle, cardShape)
            .padding(12.dp)
            .testTag("mode_isolated_balances_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ActiveModeBadgesRow(splits = splits)

        if (splits.krakenLiveActive) {
            IsolatedSplitRow(
                venueLabel = "Live Kraken Crypto & xStocks",
                primaryAmount = FormatUtils.formatCurrency(splits.krakenLiveTotalCashUsd, displayCurrency, fxRates),
                detail = if (splits.krakenLiveCryptoDollarUsd > 0.0) {
                    "USD ${FormatUtils.formatCurrency(splits.krakenLiveUsdCash, displayCurrency, fxRates)} + Live USDC/USDT ${FormatUtils.formatCurrency(splits.krakenLiveCryptoDollarUsd, displayCurrency, fxRates)}"
                } else {
                    "Spot USD Free (${FormatUtils.formatCurrency(splits.krakenLiveUsdCash, displayCurrency, fxRates)})"
                },
                accent = EmeraldGreen,
                tag = "split_row_kraken_live"
            )
        }

        if (splits.alpacaLiveActive) {
            IsolatedSplitRow(
                venueLabel = "Live Alpaca Stocks & ETFs",
                primaryAmount = FormatUtils.formatCurrency(splits.alpacaLiveTradableUsd, displayCurrency, fxRates),
                detail = "Buying Power ${FormatUtils.formatCurrency(splits.alpacaLiveBuyingPowerUsd, displayCurrency, fxRates)} • Cash ${FormatUtils.formatCurrency(splits.alpacaLiveCashUsd, displayCurrency, fxRates)}",
                accent = SeafoamCyan,
                tag = "split_row_alpaca_live"
            )
        }

        if (splits.paperTradingActive) {
            val paperTotalWithOptionalVault = if (includeVaultInPaper) {
                splits.paperTotalTradableUsd + splits.paperVaultUsd
            } else {
                splits.paperTotalTradableUsd
            }
            val krPct = (splits.paperKrakenShareRatio * 100.0).roundToInt()
            val alPct = 100 - krPct
            val paperDetail = buildString {
                append("Kraken $krPct% (${FormatUtils.formatCurrency(splits.paperKrakenSplitUsd, displayCurrency, fxRates)}) • Alpaca $alPct% (${FormatUtils.formatCurrency(splits.paperAlpacaSplitUsd, displayCurrency, fxRates)})")
                if (splits.paperCryptoDollarUsd > 0.0) {
                    append(" • Stables ${FormatUtils.formatCurrency(splits.paperCryptoDollarUsd, displayCurrency, fxRates)}")
                }
                if (includeVaultInPaper && splits.paperVaultUsd > 0.0) {
                    append(" • Vault ${FormatUtils.formatCurrency(splits.paperVaultUsd, displayCurrency, fxRates)}")
                }
            }
            IsolatedSplitRow(
                venueLabel = if (splits.krakenLiveActive || splits.alpacaLiveActive) "Isolated Paper Reserve" else "Paper Trading Balance",
                primaryAmount = FormatUtils.formatCurrency(paperTotalWithOptionalVault, displayCurrency, fxRates),
                detail = paperDetail,
                accent = HoneyAmber,
                tag = "split_row_paper"
            )
        }

        Text(
            text = "Strict Segregation • Paper cash never pools with Live Kraken or Alpaca",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary
        )
    }
}

@Composable
private fun IsolatedSplitRow(
    venueLabel: String,
    primaryAmount: String,
    detail: String,
    accent: Color,
    tag: String
) {
    val rowShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(OceanBgInput.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = 0.38f), rowShape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = venueLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            text = primaryAmount,
            style = MaterialTheme.typography.labelMedium,
            color = SnowTextPrimary,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
fun QuickPercentageFillRow(
    availableUsd: Double,
    accentColor: Color,
    testTagPrefix: String,
    onSelectAmount: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val cleanAvail = max(0.0, availableUsd)
    val tiers = listOf(
        "25%" to 0.25 to "25",
        "50%" to 0.50 to "50",
        "75%" to 0.75 to "75",
        "MAX" to 1.00 to "max"
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tiers.forEach { (pair, suffix) ->
            val (label, frac) = pair
            val targetAmt = ((cleanAvail * frac) * 100.0).toLong() / 100.0
            val pillShape = RoundedCornerShape(50)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(pillShape)
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(1.dp, accentColor.copy(alpha = 0.60f), pillShape)
                    .clickable { onSelectAmount(targetAmt) }
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .testTag("${testTagPrefix}_$suffix")
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}
