package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExDividendAlertEvent
import com.example.data.FormatUtils
import com.example.data.SectorConcentrationSlice
import com.example.data.SectorRiskLevel
import com.example.data.SupportedCurrency
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale

/**
 * Ex-Dividend Date Alert Banner displaying imminent dividend cutoff windows
 * across held stocks/ETFs or top market dividend payers.
 */
@Composable
fun ExDividendDateAlertBanner(
    heldAlerts: List<ExDividendAlertEvent>,
    marketAlerts: List<ExDividendAlertEvent>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit
) {
    val hasHeldAlerts = heldAlerts.isNotEmpty()
    var showMarketRadar by remember(hasHeldAlerts) { mutableStateOf(!hasHeldAlerts) }
    val activeList = if (showMarketRadar) marketAlerts else heldAlerts
    val soonest = activeList.firstOrNull()
    val bannerAccent = when {
        soonest == null -> SeafoamCyan
        soonest.daysUntilExDiv <= 7 -> CoralRed
        soonest.daysUntilExDiv <= 14 -> HoneyAmber
        else -> SeafoamCyan
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bannerAccent.copy(alpha = 0.10f))
            .border(1.dp, bannerAccent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("ex_dividend_alert_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Ex-Dividend Cutoff Alert",
                    tint = bannerAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "EX-DIVIDEND CUTOFF ALERT BANNER",
                        style = MaterialTheme.typography.labelSmall,
                        color = bannerAccent,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (soonest != null) {
                            "Buy before ${soonest.exDivDateLabel} for ${soonest.symbol} (${soonest.urgencyLabel})"
                        } else {
                            "Tracking ex-dividend cutoff dates before payouts lock in"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Held vs Market Radar Filter Pills (48dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (!showMarketRadar) IndigoPrimary else OceanBgInput)
                    .border(
                        1.dp,
                        if (!showMarketRadar) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { showMarketRadar = false }
                    .testTag("ex_div_scope_held_btn")
            ) {
                Text(
                    text = "HELD CUTOFFS (${heldAlerts.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!showMarketRadar) SnowTextPrimary else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (showMarketRadar) IndigoPrimary else OceanBgInput)
                    .border(
                        1.dp,
                        if (showMarketRadar) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { showMarketRadar = true }
                    .testTag("ex_div_scope_market_btn")
            ) {
                Text(
                    text = "MARKET RADAR (${marketAlerts.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showMarketRadar) SnowTextPrimary else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (activeList.isEmpty()) {
            Text(
                text = "No dividend-paying equities currently held. Tap MARKET RADAR above to inspect upcoming ex-dividend cutoffs across top stocks & ETFs.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activeList.take(8).forEach { evt ->
                    val urgencyColor = when {
                        evt.daysUntilExDiv <= 7 -> CoralRed
                        evt.daysUntilExDiv <= 14 -> HoneyAmber
                        else -> EmeraldGreen
                    }
                    Column(
                        modifier = Modifier
                            .width(156.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, urgencyColor.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickable { onOpenStockDetail(evt.symbol) }
                            .padding(9.dp)
                            .testTag("ex_div_alert_tile_${evt.symbol.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = evt.symbol,
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(urgencyColor.copy(alpha = 0.2f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = evt.urgencyLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = urgencyColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ex-Div: ${evt.exDivDateLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pays: ${evt.payoutDateLabel} • ${String.format(Locale.US, "%.2f", evt.annualYieldPct)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (evt.isHeldPosition && evt.estimatedPayoutUsd > 0.0) {
                                "Est: ${FormatUtils.formatCurrency(evt.estimatedPayoutUsd, displayCurrency, fxRates)} • HELD"
                            } else if (evt.isHeldPosition) {
                                "HELD • ${evt.sector}"
                            } else {
                                "${evt.frequencyLabel} • ${evt.sector}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (evt.isHeldPosition) EmeraldGreen else HoneyAmber,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive Sector & Dividend Concentration Heatmap showing capital weight vs.
 * dividend income share across sectors with HHI diversification scoring and
 * over-concentration risk guardrails.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectorDividendConcentrationHeatmapCard(
    sectorSlices: List<SectorConcentrationSlice>,
    diversificationScore: Int,
    concentrationWarning: String?,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit
) {
    var rankByDividendShare by remember { mutableStateOf(false) }
    var selectedSectorName by remember { mutableStateOf<String?>(null) }

    val orderedSlices = remember(sectorSlices, rankByDividendShare) {
        if (rankByDividendShare) {
            sectorSlices.sortedByDescending { it.dividendSharePct }
        } else {
            sectorSlices.sortedByDescending { it.weightPct }
        }
    }
    val selectedSlice = remember(orderedSlices, selectedSectorName) {
        orderedSlices.firstOrNull { it.sector == selectedSectorName }
    }
    val scoreColor = when {
        diversificationScore >= 70 -> EmeraldGreen
        diversificationScore >= 45 -> HoneyAmber
        else -> CoralRed
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OceanBgCardAlt)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("sector_concentration_heatmap_card")
    ) {
        // Header + Diversification Score Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.GridView,
                    contentDescription = "Sector Concentration Heatmap",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "SECTOR & DIVIDEND HEATMAP",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Tap any sector tile to inspect holdings & risk balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(scoreColor.copy(alpha = 0.2f))
                    .border(1.dp, scoreColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "SCORE $diversificationScore/100",
                    style = MaterialTheme.typography.labelSmall,
                    color = scoreColor,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Capital Weight vs Dividend Share View Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (!rankByDividendShare) IndigoPrimary else OceanBgInput)
                    .border(
                        1.dp,
                        if (!rankByDividendShare) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { rankByDividendShare = false }
                    .testTag("heatmap_mode_capital_btn")
            ) {
                Text(
                    text = "CAPITAL WEIGHT",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!rankByDividendShare) SnowTextPrimary else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (rankByDividendShare) IndigoPrimary else OceanBgInput)
                    .border(
                        1.dp,
                        if (rankByDividendShare) EmeraldGreen else OceanBorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { rankByDividendShare = true }
                    .testTag("heatmap_mode_dividend_btn")
            ) {
                Text(
                    text = "DIVIDEND SHARE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rankByDividendShare) SnowTextPrimary else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Concentration Guardrail Banner
        if (!concentrationWarning.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            val isSevere = sectorSlices.any { it.riskLevel == SectorRiskLevel.CONCENTRATED }
            val warnColor = if (isSevere) CoralRed else HoneyAmber
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(warnColor.copy(alpha = 0.14f))
                    .border(1.dp, warnColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Concentration Warning",
                    tint = warnColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = concentrationWarning,
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (orderedSlices.isEmpty()) {
            Text(
                text = "Hold stocks or ETFs (or run What-If Simulator above) to visualize your sector and dividend concentration heatmap.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
        } else {
            // 2-Column Interactive Heat Grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                orderedSlices.chunked(2).forEach { rowSlices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowSlices.forEach { slice ->
                            val primaryPct = if (rankByDividendShare) slice.dividendSharePct else slice.weightPct
                            val secondaryLabel = if (rankByDividendShare) {
                                "Cap ${String.format(Locale.US, "%.1f", slice.weightPct)}%"
                            } else {
                                "Div ${String.format(Locale.US, "%.1f", slice.dividendSharePct)}%"
                            }
                            val heatColor = when {
                                primaryPct >= 40.0 || slice.riskLevel == SectorRiskLevel.CONCENTRATED -> CoralRed
                                primaryPct >= 25.0 || slice.riskLevel == SectorRiskLevel.ELEVATED -> HoneyAmber
                                else -> EmeraldGreen
                            }
                            val fillAlpha = (0.14f + (primaryPct.toFloat() / 100f) * 0.28f).coerceIn(0.14f, 0.42f)
                            val isSelected = selectedSectorName == slice.sector

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 78.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(heatColor.copy(alpha = fillAlpha))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) SnowTextPrimary else heatColor.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        selectedSectorName = if (isSelected) null else slice.sector
                                    }
                                    .padding(9.dp)
                                    .testTag("heatmap_tile_${slice.sector.lowercase(Locale.US).replace(" ", "_")}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = slice.sector,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = slice.riskLevel.label.take(4),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = heatColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", primaryPct)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "$secondaryLabel • Yld ${String.format(Locale.US, "%.2f", slice.weightedYieldPct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                // Proportional Heat Bar
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(OceanBgInput)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((primaryPct.toFloat() / 100f).coerceIn(0.06f, 1f))
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(heatColor)
                                    )
                                }
                            }
                        }
                        if (rowSlices.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Expanded Sector Constituent Detail Strip
            if (selectedSlice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${selectedSlice.sector.uppercase(Locale.US)} BREAKDOWN • ${FormatUtils.formatCurrency(selectedSlice.valueUsd, displayCurrency, fxRates)} (${FormatUtils.formatCurrency(selectedSlice.annualDividendUsd, displayCurrency, fxRates)}/yr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        selectedSlice.symbols.forEach { sym ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, EmeraldGreen.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .clickable { onOpenStockDetail(sym) }
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = sym,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Ex-Dividend Cutoff Radar strip for the Deep Learning Agent desk
 * so the agent and user always see the soonest ex-dividend cutoffs before payouts lock in.
 */
@Composable
fun DeepLearningAgentExDivStrip(
    alerts: List<ExDividendAlertEvent>,
    onOpenStockDetail: (String) -> Unit
) {
    if (alerts.isEmpty()) return
    val topAlert = alerts.first()
    val accent = when {
        topAlert.daysUntilExDiv <= 7 -> CoralRed
        topAlert.daysUntilExDiv <= 14 -> HoneyAmber
        else -> EmeraldGreen
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(9.dp)
            .testTag("dl_agent_ex_div_radar_strip")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "DL Agent Ex-Dividend Radar",
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "EX-DIVIDEND CUTOFF RADAR",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Text(
                text = "Lock payout before cutoff",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            alerts.take(5).forEach { evt ->
                val chipAccent = when {
                    evt.daysUntilExDiv <= 7 -> CoralRed
                    evt.daysUntilExDiv <= 14 -> HoneyAmber
                    else -> SeafoamCyan
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OceanBgInput)
                        .border(1.dp, chipAccent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { onOpenStockDetail(evt.symbol) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Column {
                        Text(
                            text = "${evt.symbol} • Ex ${evt.exDivDateLabel} (${evt.daysUntilExDiv}d)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.2f", evt.annualYieldPct)}% yld • Pays ${evt.payoutDateLabel}" +
                                if (evt.isHeldPosition) " • HELD" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (evt.isHeldPosition) EmeraldGreen else chipAccent
                        )
                    }
                }
            }
        }
    }
}
