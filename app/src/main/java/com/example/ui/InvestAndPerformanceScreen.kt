package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.AuditLogEntry
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.LivePnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SlippageAndAuditTracker
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestAndPerformanceScreen(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint> = emptyList(),
    livePnlSummary: LivePnlSummary? = null,
    fxRates: Map<String, Double>,
    last5mSyncEpochSec: Long,
    totalCashUsd: Double,
    totalHoldingsUsd: Double,
    totalEquityUsd: Double,
    onRefresh5m: () -> Unit,
    onQuickBuy1: (symbol: String) -> Unit,
    onQuickTrailSell: (symbol: String) -> Unit,
    onQuickSellAll: (symbol: String) -> Unit,
    onOpenStockDetail: (symbol: String) -> Unit,
    onExportCsv: () -> Unit,
    assetTotals: AccountAssetTotals = AccountAssetTotals(
        cashUsd = totalCashUsd,
        cryptoTotalUsd = 0.0,
        cryptoCostUsd = 0.0,
        cryptoPnlUsd = 0.0,
        cryptoHeldCount = 0,
        stockTotalUsd = totalHoldingsUsd,
        stockCostUsd = totalHoldingsUsd,
        stockPnlUsd = 0.0,
        stockHeldCount = 0,
        totalHoldingsUsd = totalHoldingsUsd,
        totalEquityUsd = totalEquityUsd,
        cryptoSharePct = 0.0,
        stockSharePct = 0.0,
        cashSharePct = 100.0
    ),
    onResetPortfolioAndWallet: ((Double) -> Unit)? = null,
    auditLogs: List<AuditLogEntry> = emptyList(),
    onCaptureDailySnapshot: () -> Unit = {}
) {
    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

    var activeSubTab by remember { mutableStateOf("CURRENT_INVESTMENTS") } // CURRENT_INVESTMENTS, HOLDINGS, or PERF
    var holdingsFilter by remember { mutableStateOf("ALL") } // ALL, AI BOT, PERSONAL, CRYPTO, STOCKS, GAINS, LOSSES, TECH & AI, ETFS
    var selectedPnlInterval by remember { mutableStateOf(PnlViewInterval.LIVE) }
    var selectedPnlFilter by remember { mutableStateOf("ALL") }
    var nowEpochSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowEpochSec = System.currentTimeMillis() / 1000L
        }
    }

    val heldPositions = remember(positions) {
        positions.filter { it.quantity > 0.0 }
    }

    val filteredHeldPositions = remember(heldPositions, quotesMap, holdingsFilter) {
        heldPositions.filter { pos ->
            val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            val pnl = (px - pos.entryPriceUsd) * pos.quantity
            when (holdingsFilter) {
                "AI BOT" -> !pos.isUserManualOnly
                "PERSONAL" -> pos.isUserManualOnly
                "CRYPTO" -> MarketCatalog.isCryptoSymbol(pos.symbol)
                "STOCKS" -> !MarketCatalog.isCryptoSymbol(pos.symbol)
                "GAINS" -> pnl >= 0.0
                "LOSSES" -> pnl < 0.0
                "TECH & AI" -> pos.category.equals("TECH & AI", ignoreCase = true)
                "ETFS" -> pos.category.equals("ETFS", ignoreCase = true)
                else -> true
            }
        }
    }

    val totalCostBasisUsd = remember(heldPositions) {
        heldPositions.sumOf { pos ->
            pos.quantity * (pos.entryPriceUsd.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(pos.symbol))
        }
    }
    val totalInvestGainUsd = totalHoldingsUsd - totalCostBasisUsd
    val totalInvestGainPct = if (totalCostBasisUsd > 0.0) {
        (totalInvestGainUsd / totalCostBasisUsd) * 100.0
    } else 0.0

    val elapsedSec = max(0L, nowEpochSec - last5mSyncEpochSec)
    val remainingSec = max(0L, 60L - (elapsedSec % 60L))
    val minsLeft = remainingSec / 60L
    val secsLeft = remainingSec % 60L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Sub-tab switcher: CURRENT INVESTMENTS | 1M HOLDINGS | PERF & LOGS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DeskActionButton(
                label = "CURRENT (${heldPositions.size})",
                bgColor = if (activeSubTab == "CURRENT_INVESTMENTS") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "CURRENT_INVESTMENTS" },
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("invest_subtab_current_investments")
            )
            DeskActionButton(
                label = "1M HOLDINGS (${heldPositions.size})",
                bgColor = if (activeSubTab == "HOLDINGS") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "HOLDINGS" },
                modifier = Modifier
                    .weight(1f)
                    .testTag("invest_subtab_holdings")
            )
            DeskActionButton(
                label = "PERF & LOGS (${trades.size})",
                bgColor = if (activeSubTab == "PERF") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "PERF" },
                modifier = Modifier
                    .weight(1f)
                    .testTag("invest_subtab_perf")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeSubTab == "CURRENT_INVESTMENTS" || activeSubTab == "HOLDINGS") {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Summary Banner + 1M Candle Sync Timer
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (activeSubTab == "CURRENT_INVESTMENTS") {
                                            "CURRENT INVESTMENTS PORTFOLIO • LIVE POSITIONS"
                                        } else {
                                            "MY INVESTMENTS • 1-MIN CANDLE TRACKER"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan
                                    )
                                    Text(
                                        text = "Unified Account Cash: ${FormatUtils.formatCurrency(account.cashUsd, displayCurrency, fxRates)} • Next 1m candle in %02d:%02d".format(minsLeft, secsLeft),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                                DeskActionButton(
                                    label = "SYNC 1M",
                                    bgColor = IndigoPrimary,
                                    onClick = onRefresh5m,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .testTag("sync_1m_button")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumnItem(
                                    label = "Total Holdings",
                                    value = FormatUtils.formatCurrency(totalHoldingsUsd, displayCurrency, fxRates),
                                    valueColor = SnowTextPrimary
                                )
                                MetricColumnItem(
                                    label = "Cost Basis",
                                    value = FormatUtils.formatCurrency(totalCostBasisUsd, displayCurrency, fxRates),
                                    valueColor = SlateTextSecondary
                                )
                                MetricColumnItem(
                                    label = "Open Gain/Loss",
                                    value = "${FormatUtils.formatSignedCurrency(totalInvestGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(totalInvestGainPct)}%)",
                                    valueColor = if (totalInvestGainUsd >= 0.0) EmeraldGreen else CoralRed
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OceanBgCardAlt)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumnItem(
                                    label = "STOCKS GAIN ($ & %)",
                                    value = "${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.stockNetGainPct)}%)",
                                    valueColor = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                                )
                                MetricColumnItem(
                                    label = "CRYPTO GAIN ($ & %)",
                                    value = "${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.cryptoNetGainPct)}%)",
                                    valueColor = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Filter Chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val filters = listOf("ALL", "AI BOT", "PERSONAL", "CRYPTO", "STOCKS", "GAINS", "LOSSES", "TECH & AI", "ETFS")
                                for (f in filters) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (holdingsFilter == f) IndigoPrimary else OceanBgCardAlt)
                                            .clickable { holdingsFilter = f }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                            .testTag("holdings_filter_$f")
                                    ) {
                                        Text(
                                            text = f,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredHeldPositions.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                        ) {
                            Text(
                                text = "No held positions match filter '$holdingsFilter'. Use the TRADE tab to buy shares with an automatic trailing stop.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateTextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredHeldPositions, key = { it.symbol }) { pos ->
                        val quote = quotesMap[pos.symbol]
                        val priceUsd = quote?.priceUsd ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                            ?: MarketCatalog.getBaselinePrice(pos.symbol)
                        val curValUsd = pos.quantity * priceUsd
                        val basisUsd = pos.quantity * (pos.entryPriceUsd.takeIf { it > 0.0 } ?: priceUsd)
                        val gainUsd = curValUsd - basisUsd
                        val gainPct = if (basisUsd > 0.0) (gainUsd / basisUsd) * 100.0 else 0.0

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                                .clickable { onOpenStockDetail(pos.symbol) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AssetLogoIcon(symbol = pos.symbol, size = 30.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "${pos.symbol} • ${pos.name}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = SnowTextPrimary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(pos.symbol))
                                            }
                                            Text(
                                                text = "${FormatUtils.formatUnits(pos.quantity)} shares @ ${FormatUtils.formatPriceUsd(priceUsd)} (Avg ${FormatUtils.formatPriceUsd(pos.entryPriceUsd)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextSecondary
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = FormatUtils.formatCurrency(curValUsd, displayCurrency, fxRates),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SnowTextPrimary
                                        )
                                        Text(
                                            text = "${FormatUtils.formatSignedCurrency(gainUsd, displayCurrency, fxRates)} (${"%+.2f".format(gainPct)}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (gainUsd >= 0.0) EmeraldGreen else CoralRed
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                val buyFills = remember(trades, pos.symbol) {
                                    trades.filter {
                                        it.symbol == pos.symbol &&
                                            it.action.equals("BUY", ignoreCase = true) &&
                                            it.priceUsd > 0.0
                                    }.map { it.priceUsd }
                                }
                                InteractiveOneMinChart(
                                    symbol = pos.symbol,
                                    oneMinBars = quote?.oneMinBars.orEmpty(),
                                    entryPriceUsd = pos.entryPriceUsd,
                                    heldQuantity = pos.quantity,
                                    displayCurrency = displayCurrency,
                                    fxRates = fxRates,
                                    candles1m = quote?.candles1m.orEmpty(),
                                    buyFillPrices = buyFills
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DeskActionButton(
                                        label = "+BUY 0.25+TS",
                                        bgColor = EmeraldGreen,
                                        onClick = { onQuickBuy1(pos.symbol) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeskActionButton(
                                        label = "TRAIL SELL",
                                        bgColor = HoneyAmber,
                                        textColor = Color(0xFF140E02),
                                        onClick = { onQuickTrailSell(pos.symbol) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeskActionButton(
                                        label = "MKT SELL ALL",
                                        bgColor = CoralRed,
                                        onClick = { onQuickSellAll(pos.symbol) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // PERF & LOGS Sub-tab
            val totalBuys = trades.count { it.action.equals("BUY", ignoreCase = true) }
            val totalSells = trades.count { it.action.equals("SELL", ignoreCase = true) }
            val totalTrails = trades.count { it.orderType.contains("TRAIL", ignoreCase = true) }
            val totalFeesUsd = max(trades.sumOf { it.feeUsd }, livePnlSummary?.totalFeesUsd ?: account.krakenTotalFeesUsd)
            val realizedPnlUsd = livePnlSummary?.realizedPnlUsd
                ?: trades.filter { it.action.equals("SELL", ignoreCase = true) }.sumOf { it.realizedPnlUsd }
            val winningSells = trades.count { it.action.equals("SELL", ignoreCase = true) && it.realizedPnlUsd > 0.0 }
            val winRatePct = if (totalSells > 0) (winningSells.toDouble() / totalSells.toDouble()) * 100.0 else 0.0
            val (netTotalPnlUsd, netTotalPnlPct) = com.example.data.BotAccountLedger.computeAccurateNetReturn(
                account = account,
                totalEquityUsd = totalEquityUsd,
                livePnlSummary = livePnlSummary
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (livePnlSummary != null) {
                    livePnlSummaryItems(
                        summary = livePnlSummary,
                        trades = trades,
                        positions = positions,
                        quotesMap = quotesMap,
                        account = account,
                        equityHistory = equityHistory,
                        totalEquityUsd = totalEquityUsd,
                        selectedInterval = selectedPnlInterval,
                        onSelectInterval = { selectedPnlInterval = it },
                        selectedFilter = selectedPnlFilter,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        onSelectFilter = { selectedPnlFilter = it },
                        onOpenTickerWindow = onOpenStockDetail
                    )
                }

                item {
                    val slippageStats = remember(trades) {
                        SlippageAndAuditTracker.computePortfolioSlippageStats(trades)
                    }
                    val brokerAudit = remember(trades) {
                        SlippageAndAuditTracker.computeBrokerExecutionAudit(trades)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                            .testTag("live_slippage_telemetry_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LIVE EXECUTION SLIPPAGE TELEMETRY",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan
                                )
                                Text(
                                    text = "${slippageStats.measuredFillCount} measured • ${brokerAudit.totalAuditedFills} audited",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumnItem(
                                    label = "Avg Slippage",
                                    value = if (slippageStats.measuredFillCount == 0) "0.00 bps"
                                    else "${"%+.2f".format(slippageStats.avgSlippagePct)}% (${"%+.1f".format(slippageStats.avgSlippageBps)} bps)",
                                    valueColor = if (slippageStats.avgSlippagePct <= 0.05) EmeraldGreen else HoneyAmber
                                )
                                MetricColumnItem(
                                    label = "Fees + Slip Drag",
                                    value = "${FormatUtils.formatCurrency(brokerAudit.totalDragUsd, displayCurrency, fxRates)} (${"%.1f".format(brokerAudit.avgTotalDragBps)} bps)",
                                    valueColor = if (brokerAudit.avgTotalDragBps <= 28.0) EmeraldGreen else HoneyAmber
                                )
                                MetricColumnItem(
                                    label = "Best / Worst",
                                    value = "${"%+.2f".format(slippageStats.bestFillPct)}% / ${"%+.2f".format(slippageStats.worstFillPct)}%",
                                    valueColor = SnowTextPrimary
                                )
                            }
                            if (brokerAudit.venueRows.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OceanBgCardAlt)
                                        .padding(10.dp)
                                        .testTag("broker_fee_slippage_attribution_section"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "BROKER FEE & SLIPPAGE ATTRIBUTION (BEST: ${brokerAudit.bestExecutionBrokerLabel})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    brokerAudit.venueRows.forEach { venue ->
                                        PerformanceStatRow(
                                            label = "${venue.broker.displayLabel} (${venue.fillCount} fills • ${venue.liveFillCount} live)",
                                            value = "${"%.1f".format(venue.totalExecutionDragBps)} bps (${FormatUtils.formatCurrency(venue.totalDragUsd, displayCurrency, fxRates)})",
                                            valueColor = if (venue.totalExecutionDragBps <= 28.0) EmeraldGreen else HoneyAmber
                                        )
                                    }
                                    if (brokerAudit.penalizedPairs.isNotEmpty()) {
                                        Text(
                                            text = "Prometheus Auto-Penalty: ${brokerAudit.penalizedPairs.joinToString(", ") { "${it.symbol} (${"%.0f".format(it.sizingMultiplier * 100)}%)" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HoneyAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    val eodSummary = remember(positions, quotesMap, trades, equityHistory) {
                        SlippageAndAuditTracker.computeTaxAndEodSummary(
                            positions = positions,
                            quotesMap = quotesMap,
                            trades = trades,
                            equityHistory = equityHistory
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, IndigoPrimary.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .testTag("daily_equity_eod_snapshot_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SCHEDULED DAILY EQUITY & P&L SNAPSHOT",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan
                                    )
                                    Text(
                                        text = "Last EOD: ${account.lastDailySnapshotDate.ifBlank { "Pending today" }} • Source: ${account.lastDailySnapshotSource.ifBlank { "Auto" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                DeskActionButton(
                                    label = "SNAPSHOT NOW",
                                    bgColor = SeafoamCyan,
                                    textColor = Color(0xFF04141C),
                                    onClick = onCaptureDailySnapshot,
                                    modifier = Modifier
                                        .width(126.dp)
                                        .heightIn(min = 48.dp)
                                        .testTag("capture_daily_snapshot_btn")
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                MetricColumnItem(
                                    label = "Net Realized P/L",
                                    value = FormatUtils.formatSignedCurrency(eodSummary.netRealizedPnlUsd, displayCurrency, fxRates),
                                    valueColor = if (eodSummary.netRealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                                )
                                MetricColumnItem(
                                    label = "Open Unrealized P/L",
                                    value = FormatUtils.formatSignedCurrency(eodSummary.unrealizedPnlUsd, displayCurrency, fxRates),
                                    valueColor = if (eodSummary.unrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                                )
                                MetricColumnItem(
                                    label = "Open Positions",
                                    value = "${eodSummary.openPositionCount}",
                                    valueColor = SeafoamCyan
                                )
                            }
                            if (eodSummary.eodCheckpoints.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Recent EOD Checkpoints",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                eodSummary.eodCheckpoints.takeLast(5).reversed().forEach { pt ->
                                    PerformanceStatRow(
                                        label = pt.timeLabel,
                                        value = FormatUtils.formatCurrency(pt.equityUsd, displayCurrency, fxRates),
                                        valueColor = SeafoamCyan
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    DeepLearningTelemetryCard(
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        trades = trades,
                        equityHistory = equityHistory
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HISTORICAL PERFORMANCE REPORT",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan
                                )
                                DeskActionButton(
                                    label = "EXPORT CSV",
                                    bgColor = IndigoPrimary,
                                    onClick = onExportCsv,
                                    modifier = Modifier
                                        .width(110.dp)
                                        .testTag("export_csv_button")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            val isKrakenLiveAccount = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
                            PerformanceStatRow(
                                label = if (isKrakenLiveAccount) "Funded Capital (Net Deposits)" else "Starting Balance",
                                value = if (account.startingBalanceUsd > 0.0) {
                                    FormatUtils.formatCurrency(account.startingBalanceUsd, displayCurrency, fxRates)
                                } else if (isKrakenLiveAccount) {
                                    "Unverified (Sync Trades & Ledgers)"
                                } else {
                                    FormatUtils.formatCurrency(0.0, displayCurrency, fxRates)
                                },
                                valueColor = if (isKrakenLiveAccount && account.startingBalanceUsd <= 0.0) HoneyAmber else SnowTextPrimary
                            )
                            PerformanceStatRow(
                                label = "Total Multi-Currency Cash",
                                value = FormatUtils.formatCurrency(totalCashUsd, displayCurrency, fxRates)
                            )
                            PerformanceStatRow(
                                label = "Crypto Holdings (${assetTotals.cryptoHeldCount} coins)",
                                value = "${FormatUtils.formatCurrency(assetTotals.cryptoTotalUsd, displayCurrency, fxRates)} (${FormatUtils.formatSignedCurrency(assetTotals.cryptoPnlUsd, displayCurrency, fxRates)} / ${"%+.2f".format(assetTotals.cryptoPnlPct)}%)",
                                valueColor = SeafoamCyan
                            )
                            PerformanceStatRow(
                                label = "Crypto Lifetime Net Gain (Open + Closed)",
                                value = "${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.cryptoNetGainPct)}%)",
                                valueColor = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                            )
                            PerformanceStatRow(
                                label = "Normal Stocks & ETFs (${assetTotals.stockHeldCount} pos)",
                                value = "${FormatUtils.formatCurrency(assetTotals.stockTotalUsd, displayCurrency, fxRates)} (${FormatUtils.formatSignedCurrency(assetTotals.stockPnlUsd, displayCurrency, fxRates)} / ${"%+.2f".format(assetTotals.stockPnlPct)}%)",
                                valueColor = HoneyAmber
                            )
                            PerformanceStatRow(
                                label = "Normal Stocks Net Gain (Open + Closed)",
                                value = "${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.stockNetGainPct)}%)",
                                valueColor = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                            )
                            PerformanceStatRow(
                                label = "Total Combined Holdings",
                                value = FormatUtils.formatCurrency(totalHoldingsUsd, displayCurrency, fxRates)
                            )
                            PerformanceStatRow(
                                label = "Total Account Equity",
                                value = FormatUtils.formatCurrency(totalEquityUsd, displayCurrency, fxRates),
                                valueColor = SeafoamCyan
                            )
                            PerformanceStatRow(
                                label = "Net Total Return (P/L)",
                                value = "${FormatUtils.formatSignedCurrency(netTotalPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(netTotalPnlPct)}%)",
                                valueColor = if (netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed
                            )
                            PerformanceStatRow(
                                label = "Realized Closed Trade P/L",
                                value = FormatUtils.formatSignedCurrency(realizedPnlUsd, displayCurrency, fxRates),
                                valueColor = if (realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                            )
                            PerformanceStatRow(
                                label = "Closed Trade Win Rate",
                                value = "${"%.1f".format(winRatePct)}% ($winningSells / $totalSells sells)"
                            )
                            PerformanceStatRow(
                                label = "Order Fills & Trailing Stops",
                                value = "Buys: $totalBuys | Sells: $totalSells | Trail Orders: $totalTrails"
                            )
                            PerformanceStatRow(
                                label = "Cumulative Trading Fees (${"%.2f".format(account.feePercent)}%)",
                                value = FormatUtils.formatCurrency(totalFeesUsd, displayCurrency, fxRates)
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "EXECUTION FILL & TRAILING-STOP ORDER LOG",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (trades.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                        ) {
                            Text(
                                text = "No market or trailing-stop fills executed yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateTextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(trades, key = { it.id.ifBlank { it.timeLabel + it.symbol + it.action } }) { tr ->
                        val actionColor = when {
                            tr.action.contains("BUY", ignoreCase = true) -> EmeraldGreen
                            tr.action.contains("SELL", ignoreCase = true) -> CoralRed
                            else -> HoneyAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AssetLogoIcon(symbol = tr.symbol, size = 22.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${tr.action} (${tr.orderType}) • ${tr.symbol}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = actionColor
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(tr.symbol))
                                    }
                                    Text(
                                        text = tr.timeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${FormatUtils.formatUnits(tr.quantity)} sh @ ${FormatUtils.formatPriceUsd(tr.priceUsd)} • Value ${FormatUtils.formatCurrency(tr.valueUsd, displayCurrency, fxRates)} • Fee ${FormatUtils.formatCurrency(tr.feeUsd, displayCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary
                                )
                                if (tr.realizedPnlUsd != 0.0) {
                                    Text(
                                        text = "Realized P/L: ${FormatUtils.formatSignedCurrency(tr.realizedPnlUsd, displayCurrency, fxRates)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (tr.realizedPnlUsd >= 0.0) EmeraldGreen else CoralRed
                                    )
                                }
                                if (tr.expectedPriceUsd > 0.0 || tr.executionVenue.isNotBlank() || tr.exchangeTxId.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val venueLabel = tr.executionVenue.ifBlank { "PHONE" }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (venueLabel.equals("CLOUD", ignoreCase = true)) SeafoamCyan.copy(alpha = 0.2f) else IndigoPrimary.copy(alpha = 0.25f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "VENUE: $venueLabel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (venueLabel.equals("CLOUD", ignoreCase = true)) SeafoamCyan else SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (tr.expectedPriceUsd > 0.0) {
                                            val slipColor = when {
                                                tr.slippagePct <= 0.0 -> EmeraldGreen
                                                abs(tr.slippagePct) <= 0.15 -> HoneyAmber
                                                else -> CoralRed
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(slipColor.copy(alpha = 0.16f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = SlippageAndAuditTracker.formatSlippageLabel(tr.slippagePct),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = slipColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (tr.exchangeTxId.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(OceanBgCardAlt)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "TX: ${tr.exchangeTxId.take(16)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SlateTextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                                if (tr.reason.isNotBlank()) {
                                    Text(
                                        text = tr.reason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val chainVerified = remember(auditLogs) {
                        SlippageAndAuditTracker.verifyHashChain(auditLogs)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (chainVerified) EmeraldGreen.copy(alpha = 0.65f) else CoralRed,
                                RoundedCornerShape(16.dp)
                            )
                            .testTag("verified_audit_log_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "IMMUTABLE AUDIT LOG (SHA-256)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background((if (chainVerified) EmeraldGreen else CoralRed).copy(alpha = 0.18f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (chainVerified) "CHAIN VERIFIED (${auditLogs.size})" else "HASH CHECK FAILED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chainVerified) EmeraldGreen else CoralRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (auditLogs.isEmpty()) {
                                Text(
                                    text = "No immutable audit records logged yet. Trades, mode switches, and kill-switch actions are cryptographically chained here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            } else {
                                auditLogs.take(20).forEach { entry ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(OceanBgCardAlt)
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${entry.eventType} • ${entry.actor}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SeafoamCyan,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = entry.timeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextSecondary
                                            )
                                        }
                                        Text(
                                            text = entry.summary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary
                                        )
                                        Text(
                                            text = "Hash: ${entry.entryHash.take(12)} ← ${entry.prevHash.ifBlank { "GENESIS" }.take(12)}${if (entry.exchangeTxId.isNotBlank()) " • TX: ${entry.exchangeTxId.take(12)}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumnItem(
    label: String,
    value: String,
    valueColor: Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor
        )
    }
}

@Composable
private fun PerformanceStatRow(
    label: String,
    value: String,
    valueColor: Color = SnowTextPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SlateTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor
        )
    }
}
