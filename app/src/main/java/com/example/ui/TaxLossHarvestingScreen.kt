package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FormatUtils
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SlippageAndAuditTracker
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TaxLossHarvestingScreen(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onHarvestLosses: () -> Unit,
    onNavigateBack: () -> Unit,
    trades: List<TradeRecord> = emptyList(),
    onCaptureDailySnapshot: () -> Unit = {}
) {
    BackHandler { onNavigateBack() }
    val coroutineScope = rememberCoroutineScope()
    var isHarvesting by remember { mutableStateOf(false) }
    var harvestSuccessMsg by remember { mutableStateOf<String?>(null) }

    val losingPositions = remember(positions, quotesMap) {
        positions.filter { pos ->
            val quote = quotesMap[pos.symbol]
            if (!SyncDiagnostics.isProviderQuote(quote)) return@filter false
            val curPx = quote!!.priceUsd
            val pnl = (curPx - pos.entryPriceUsd) * pos.quantity
            pnl < 0.0
        }
    }
    val totalUnrealizedLossUsd = losingPositions.sumOf { pos ->
        val curPx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
        (curPx - pos.entryPriceUsd) * pos.quantity
    }
    val taxSummary = remember(positions, quotesMap, trades) {
        SlippageAndAuditTracker.computeTaxAndEodSummary(
            positions = positions,
            quotesMap = quotesMap,
            trades = trades,
            equityHistory = emptyList()
        )
    }

    Scaffold(
        modifier = Modifier.testTag("tax_loss_harvesting_screen"),
        containerColor = OceanBgApp,
        topBar = {
            Surface(
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = SeafoamCyan
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "AUTONOMOUS TAX-LOSS HARVESTING",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Offset Capital Gains & Reallocate to Yield Vault",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralRed
                            )
                        }
                    }
                }
            }
        }
    ) { paddingVals ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals)
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CoralRed.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "TAX-LOSS SUMMARY & OFFSET POTENTIAL",
                        style = MaterialTheme.typography.labelMedium,
                        color = CoralRed,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Total Unrealized Losses Identified: ${FormatUtils.formatSignedCurrency(totalUnrealizedLossUsd, displayCurrency, fxRates)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Harvesting these positions locks in tax deductions to offset capital gains, automatically sweeping freed principal into your 60% Vault reserves.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DeskActionButton(
                        label = if (isHarvesting) "HARVESTING LOSSES..." else "EXECUTE TAX-LOSS HARVEST",
                        bgColor = CoralRed,
                        textColor = SnowTextPrimary,
                        onClick = {
                            isHarvesting = true
                            coroutineScope.launch {
                                delay(1000)
                                onHarvestLosses()
                                harvestSuccessMsg = "Successfully harvested ${losingPositions.size} losing positions! Offset realized."
                                isHarvesting = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("execute_tax_harvest_btn")
                    )
                    if (harvestSuccessMsg != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = harvestSuccessMsg!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .testTag("tax_eod_snapshot_card")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CLOUD / EOD REALIZED GAINS & TAX OFFSET",
                                style = MaterialTheme.typography.labelMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Last EOD Snapshot: ${account.lastDailySnapshotDate.ifBlank { "Pending" }} (${account.lastDailySnapshotSource.ifBlank { "Auto" }})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        DeskActionButton(
                            label = "REFRESH EOD",
                            bgColor = SeafoamCyan,
                            textColor = Color(0xFF04141C),
                            onClick = onCaptureDailySnapshot,
                            modifier = Modifier
                                .width(116.dp)
                                .heightIn(min = 48.dp)
                                .testTag("tax_refresh_eod_snapshot_btn")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Realized Net P/L", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatSignedCurrency(taxSummary.netRealizedPnlUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (taxSummary.netRealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Est. 24% Tax Savings", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(taxSummary.estimatedTaxOffsetSavingsUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Text(
                text = "IDENTIFIED LOSING POSITIONS (${losingPositions.size})",
                style = MaterialTheme.typography.labelMedium,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )

            if (losingPositions.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No losing positions currently in portfolio. Your alpha is pristine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                losingPositions.forEach { pos ->
                    val curPx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                    val pnl = (curPx - pos.entryPriceUsd) * pos.quantity
                    val pnlPct = if (pos.entryPriceUsd > 0.0) ((curPx - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0 else 0.0
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${pos.symbol} (${pos.quantity} shares)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Entry: ${FormatUtils.formatPriceUsd(pos.entryPriceUsd)} • Current: ${FormatUtils.formatPriceUsd(curPx)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FormatUtils.formatSignedCurrency(pnl, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${"%+.1f".format(pnlPct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
