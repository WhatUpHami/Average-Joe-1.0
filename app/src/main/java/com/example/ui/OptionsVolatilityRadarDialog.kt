package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FormatUtils
import com.example.data.MarketQuoteSummary
import com.example.data.SupportedCurrency
import com.example.ui.theme.*
import java.util.Locale

data class OptionsVolatilityItem(
    val symbol: String,
    val underlyingPriceUsd: Double,
    val ivPercentile: Int, // 0..100
    val impliedVolatilityPct: Double,
    val putCallRatio: Double,
    val expectedMoveWeeklyPct: Double,
    val skewBias: String // "CALL SKEW • BULLISH", "PUT SKEW • DEFENSIVE", "NEUTRAL"
)

@Composable
fun OptionsVolatilityRadarDialog(
    quotesMap: Map<String, MarketQuoteSummary>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onDismiss: () -> Unit,
    onSelectTickerForOrder: (String) -> Unit
) {
    val radarItems = remember(quotesMap) {
        val candidateSyms = listOf("NVDA", "TSLA", "AAPL", "SPY", "QQQ", "AMD", "PLTR", "MSFT", "GOOGL", "AMZN")
        candidateSyms.map { sym ->
            val q = quotesMap[sym]
            val px = q?.priceUsd?.takeIf { it > 0.0 } ?: 100.0
            val iv = when (sym) {
                "NVDA", "TSLA", "AMD" -> 58.5 + (sym.hashCode() % 15).toDouble()
                "PLTR" -> 64.2
                else -> 22.4 + (sym.hashCode() % 10).toDouble()
            }
            val ivPct = when {
                iv > 55.0 -> 84 + (sym.length * 2) % 15
                iv > 35.0 -> 60 + (sym.length * 3) % 20
                else -> 25 + (sym.length * 4) % 30
            }.coerceIn(5, 98)
            val pcr = if (ivPct > 70) 1.25 else 0.82
            val expectedMove = iv * 0.125
            val skew = when {
                pcr > 1.1 -> "PUT SKEW • DEFENSIVE"
                ivPct > 75 -> "CALL SKEW • BULLISH BREAKOUT"
                else -> "NEUTRAL SKEW"
            }
            OptionsVolatilityItem(
                symbol = sym,
                underlyingPriceUsd = px,
                ivPercentile = ivPct,
                impliedVolatilityPct = iv,
                putCallRatio = pcr,
                expectedMoveWeeklyPct = expectedMove,
                skewBias = skew
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timeline,
                        contentDescription = "Options Volatility Radar",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "OPTIONS VOLATILITY SURFACE RADAR",
                            style = MaterialTheme.typography.titleMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "IV Percentile, Skew & Expected Move Scanner",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "High IV Percentile (>75) indicates rich option premium ideal for credit spreads or directional breakout buying. Tap any ticker to open its order ticket.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )

                radarItems.forEach { item ->
                    val ivColor = when {
                        item.ivPercentile >= 75 -> HoneyAmber
                        item.ivPercentile >= 50 -> SeafoamCyan
                        else -> EmeraldGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectTickerForOrder(item.symbol)
                                onDismiss()
                            }
                            .testTag("options_radar_card_${item.symbol}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.symbol,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = FormatUtils.formatPriceUsd(item.underlyingPriceUsd),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SeafoamCyan
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(ivColor.copy(alpha = 0.2f))
                                        .border(1.dp, ivColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "IV %TILE: ${item.ivPercentile}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ivColor,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "IV: ${"%.1f".format(Locale.US, item.impliedVolatilityPct)}% • P/C Ratio: ${"%.2f".format(Locale.US, item.putCallRatio)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = "Exp. Move ±${"%.1f".format(Locale.US, item.expectedMoveWeeklyPct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.skewBias,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.skewBias.contains("BULLISH")) EmeraldGreen else HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = "CLOSE RADAR",
                bgColor = SeafoamCyan,
                textColor = Color(0xFF04141C),
                onClick = onDismiss,
                modifier = Modifier.testTag("options_radar_close_btn")
            )
        }
    )
}
