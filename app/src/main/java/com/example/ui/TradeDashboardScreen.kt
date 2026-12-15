package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PriceCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.example.data.AccountAssetTotals
import com.example.data.DeepLearningTelemetry
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.KrakenExchangeClient
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.TradeRecord
import com.example.data.UserAccount
import java.util.Locale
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

enum class TradeSubTab(val label: String) {
    DESK_CHARTS("DESK & CHARTS"),
    TARGET_ORDERS("BUY/SELL TARGETS"),
    AI_RULES("AI & EXIT RULES")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeDashboardScreen(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    dlTelemetryMap: Map<String, DeepLearningTelemetry>,
    selectedDlSymbol: String,
    next1mRefreshSec: Int,
    last1mSyncLabel: String,
    equityHistory: List<EquityPoint>,
    fxRates: Map<String, Double>,
    advisorHeadline: String,
    sortMode: PortfolioSortMode,
    isAiBusy: Boolean,
    totalCashUsd: Double,
    totalHoldingsUsd: Double,
    totalEquityUsd: Double,
    onCycleSort: () -> Unit,
    onAddSymbol: (String) -> Unit,
    onRemoveSymbol: (String) -> Unit,
    onExecuteBuy: (symbol: String, usd: Double?, units: Double?, trailPct: Double?) -> Unit,
    onExecuteSell: (symbol: String, usd: Double?, units: Double?, sellAll: Boolean) -> Unit,
    onArmTrailingStop: (symbol: String, trailPct: Double?) -> Unit,
    onAskAi: (symbol: String) -> Unit,
    onSelectDlSymbol: (symbol: String) -> Unit,
    onTrainAndDecideDl: (symbol: String) -> Unit,
    onExecuteDlSignal: (symbol: String) -> Unit,
    onOpenStockDetail: (symbol: String) -> Unit,
    onApplyExitRules: (
        trailingEnabled: Boolean,
        trailingPct: Double,
        stopLossPct: Double,
        autoSellEnabled: Boolean,
        autoSellTargetPct: Double
    ) -> Unit,
    onSetCustomTrail: (symbol: String, pct: Double) -> Unit,
    onSetCustomStopLoss: (symbol: String, pct: Double) -> Unit,
    onOpenAdvisorPopup: () -> Unit = {},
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
    onOpenExchangeCrypto: () -> Unit = {},
    limitOrders: List<LimitOrder> = emptyList(),
    onPlaceLimitOrder: (
        symbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        usdAmount: Double?,
        units: Double?,
        sellAll: Boolean,
        trailPct: Double
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleLimitOrder: (LimitOrder) -> Unit = {},
    onDeleteLimitOrder: (String) -> Unit = {},
    deskGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE,
    onSelectDeskGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
    trades: List<TradeRecord> = emptyList(),
    onOpenWatchlistTab: () -> Unit = {},
    fullAiControlEnabled: Boolean = true,
    onToggleFullAiControl: (Boolean) -> Unit = {},
    onRunPreAssessmentAndExecuteNow: () -> Unit = {},
    onTrainAndActOnAssessmentNow: (String) -> Unit = {},
    onSellPercentage: (symbol: String, percent: Double) -> Unit = { _, _ -> },
    onSetTargetGain: (symbol: String, pct: Double) -> Unit = { _, _ -> }
) {
    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }
    var selectedTradeSubTab by remember { mutableStateOf(TradeSubTab.DESK_CHARTS) }
    if (selectedTradeSubTab != TradeSubTab.DESK_CHARTS) {
        BackHandler {
            selectedTradeSubTab = TradeSubTab.DESK_CHARTS
        }
    }

    var deskSymbolInput by remember { mutableStateOf("BTC") }
    var deskUsdInput by remember { mutableStateOf("100") }
    var deskUnitsInput by remember { mutableStateOf("") }
    var deskTrailPctInput by remember(account.trailingStopPct) {
        mutableStateOf("%.1f".format(account.trailingStopPct))
    }

    var exitTrailEnabled by remember(account.trailingStopEnabled) {
        mutableStateOf(account.trailingStopEnabled)
    }
    var exitAutoSellEnabled by remember(account.autoSellEnabled) {
        mutableStateOf(account.autoSellEnabled)
    }
    var exitTrailPctText by remember(account.trailingStopPct) {
        mutableStateOf("%.1f".format(account.trailingStopPct))
    }
    var exitStopLossText by remember(account.stopLossPct) {
        mutableStateOf("%.1f".format(account.stopLossPct))
    }
    var exitTakeProfitText by remember(account.autoSellTargetPct) {
        mutableStateOf("%.1f".format(account.autoSellTargetPct))
    }

    val sortedPositions = remember(positions, quotesMap, sortMode) {
        when (sortMode) {
            PortfolioSortMode.DEFAULT -> positions
            PortfolioSortMode.VALUE_USD -> positions.sortedByDescending { pos ->
                val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                pos.quantity * px
            }
            PortfolioSortMode.UNITS -> positions.sortedByDescending { it.quantity }
            PortfolioSortMode.CHANGE_1M -> positions.sortedByDescending { pos ->
                val series = quotesMap[pos.symbol]?.minuteSeries.orEmpty()
                if (series.size >= 2 && series[series.size - 2] > 0.0) {
                    ((series.last() - series[series.size - 2]) / series[series.size - 2]) * 100.0
                } else {
                    quotesMap[pos.symbol]?.change24hPct ?: 0.0
                }
            }
        }
    }

    val activeLimitCount = remember(limitOrders) {
        limitOrders.count { it.status == "ACTIVE" }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Grouped Trade Sub-Tab Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OceanBgCard)
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (tab in TradeSubTab.entries) {
                val selected = selectedTradeSubTab == tab
                val labelText = if (tab == TradeSubTab.TARGET_ORDERS && activeLimitCount > 0) {
                    "TARGETS ($activeLimitCount)"
                } else {
                    tab.label
                }
                val icon = when (tab) {
                    TradeSubTab.DESK_CHARTS -> Icons.AutoMirrored.Filled.ShowChart
                    TradeSubTab.TARGET_ORDERS -> Icons.Filled.PriceCheck
                    TradeSubTab.AI_RULES -> Icons.Filled.AutoAwesome
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) IndigoPrimary else OceanBgCard)
                        .clickable { selectedTradeSubTab = tab }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("trade_subtab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = labelText,
                        tint = if (selected) SeafoamCyan else SlateTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("trade_dashboard_list"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTradeSubTab) {
                TradeSubTab.DESK_CHARTS -> {
                    // 1. Market Order + Trailing Stop Desk Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "MARKET ORDER + TRAILING STOP DESK",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = IndigoPrimary.copy(alpha = 0.25f),
                                            modifier = Modifier
                                                .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                                .clickable { selectedTradeSubTab = TradeSubTab.TARGET_ORDERS }
                                                .testTag("jump_target_orders_btn")
                                        ) {
                                            Text(
                                                text = "TARGET $",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SeafoamCyan,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = OceanBgCardAlt,
                                            modifier = Modifier
                                                .clickable { onCycleSort() }
                                                .testTag("sort_mode_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                                    contentDescription = "Cycle Sort Mode",
                                                    tint = SnowTextPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = sortMode.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SnowTextPrimary
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    for (sym in MarketCatalog.QUICK_PRESETS) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (deskSymbolInput.equals(sym, ignoreCase = true)) {
                                                        IndigoPrimary
                                                    } else {
                                                        OceanBgCardAlt
                                                    }
                                                )
                                                .clickable {
                                                    deskSymbolInput = sym
                                                    onSelectDlSymbol(sym)
                                                    onAddSymbol(sym)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                                .testTag("preset_chip_$sym")
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                AssetLogoIcon(symbol = sym, size = 16.dp)
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "+$sym",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SnowTextPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CompactDeskInput(
                                        value = deskSymbolInput,
                                        onValueChange = { deskSymbolInput = it.uppercase() },
                                        label = "Ticker",
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .testTag("desk_ticker_input")
                                    )
                                    CompactDeskInput(
                                        value = deskUsdInput,
                                        onValueChange = { deskUsdInput = it },
                                        label = "USD $",
                                        isNumber = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("desk_usd_input")
                                    )
                                    CompactDeskInput(
                                        value = deskUnitsInput,
                                        onValueChange = { deskUnitsInput = it },
                                        label = "Shares",
                                        isNumber = true,
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .testTag("desk_units_input")
                                    )
                                    CompactDeskInput(
                                        value = deskTrailPctInput,
                                        onValueChange = { deskTrailPctInput = it },
                                        label = "Trail%",
                                        isNumber = true,
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .testTag("desk_trail_input")
                                    )
                                }

                                val cleanDeskSym = MarketCatalog.cleanSymbol(deskSymbolInput).ifBlank { "NVDA" }
                                val deskQuote = quotesMap[cleanDeskSym]
                                val deskLivePx = deskQuote?.priceUsd?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(cleanDeskSym)
                                val deskIsCrypto = MarketCatalog.isCryptoSymbol(cleanDeskSym)
                                val deskBid = deskQuote?.bidPriceUsd?.takeIf { it > 0.0 } ?: (deskLivePx * if (deskIsCrypto) 0.9994 else 0.9996)
                                val deskAsk = deskQuote?.askPriceUsd?.takeIf { it > 0.0 } ?: (deskLivePx * if (deskIsCrypto) 1.0006 else 1.0004)
                                val deskMid = ((deskBid + deskAsk) / 2.0).takeIf { it > 0.0 } ?: deskLivePx
                                val deskSpreadBps = when {
                                    deskQuote != null && deskQuote.bidPriceUsd > 0.0 && deskQuote.askPriceUsd > deskQuote.bidPriceUsd ->
                                        ((deskQuote.askPriceUsd - deskQuote.bidPriceUsd) / ((deskQuote.bidPriceUsd + deskQuote.askPriceUsd) / 2.0)) * 10_000.0
                                    deskQuote != null && deskQuote.spreadPct > 0.0 -> deskQuote.spreadPct * 100.0
                                    deskMid > 0.0 -> ((deskAsk - deskBid) / deskMid) * 10_000.0
                                    else -> 0.0
                                }.coerceAtLeast(0.0)
                                val deskSpreadColor = when {
                                    deskSpreadBps <= 15.0 -> EmeraldGreen
                                    deskSpreadBps <= 45.0 -> HoneyAmber
                                    else -> CoralRed
                                }
                                val deskVenue = when {
                                    deskIsCrypto -> "Kraken Spot"
                                    KrakenExchangeClient.supportsTokenizedEquity(cleanDeskSym) -> "xStocks / Alpaca"
                                    else -> "Alpaca"
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OceanBgCardAlt)
                                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                        .testTag("desk_live_spread_pill"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$cleanDeskSym ${FormatUtils.formatPriceUsd(deskLivePx)} • B ${FormatUtils.formatPriceUsd(deskBid)} / A ${FormatUtils.formatPriceUsd(deskAsk)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary
                                    )
                                    Text(
                                        text = "${"%.1f".format(Locale.US, deskSpreadBps)} bps • $deskVenue",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = deskSpreadColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Frac:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                    for (frac in listOf("0.01", "0.1", "0.25", "0.5", "1")) {
                                        val selectedFrac = deskUnitsInput == frac
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (selectedFrac) SeafoamCyan else OceanBgCardAlt)
                                                .clickable {
                                                    deskUnitsInput = frac
                                                    deskUsdInput = ""
                                                }
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                .testTag("desk_frac_chip_$frac")
                                        ) {
                                            Text(
                                                text = "$frac sh",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selectedFrac) Color(0xFF04141C) else SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DeskActionButton(
                                        label = "+ADD",
                                        bgColor = IndigoPrimary,
                                        onClick = { onAddSymbol(deskSymbolInput) },
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("desk_add_button")
                                    )
                                    DeskActionButton(
                                        label = "BUY+TS",
                                        bgColor = EmeraldGreen,
                                        textColor = Color(0xFF04141C),
                                        onClick = {
                                            val usd = deskUsdInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            val units = deskUnitsInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            val trail = deskTrailPctInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            onExecuteBuy(deskSymbolInput, usd, units, trail)
                                        },
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .testTag("desk_buy_button")
                                    )
                                    DeskActionButton(
                                        label = "MKT SELL",
                                        bgColor = CoralRed,
                                        onClick = {
                                            val usd = deskUsdInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            val units = deskUnitsInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            val sellAll = usd == null && units == null
                                            onExecuteSell(deskSymbolInput, usd, units, sellAll)
                                        },
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .testTag("desk_sell_button")
                                    )
                                    DeskActionButton(
                                        label = "TRAIL",
                                        bgColor = HoneyAmber,
                                        textColor = Color(0xFF140E02),
                                        onClick = {
                                            val trail = deskTrailPctInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                            onArmTrailingStop(deskSymbolInput, trail)
                                        },
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .testTag("desk_trail_sell_button")
                                    )
                                    DeskActionButton(
                                        label = if (isAiBusy) "AI..." else "ASK AI",
                                        bgColor = SeafoamCyan,
                                        textColor = Color(0xFF04141C),
                                        onClick = { onAskAi(deskSymbolInput) },
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .testTag("desk_ask_ai_button")
                                    )
                                }
                            }
                        }
                    }

                    // 2. My Stocks & Crypto • Live 1M Charts Header
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, EmeraldGreen.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .testTag("my_stocks_live_header")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val liveCount = sortedPositions.count { SyncDiagnostics.isProviderQuote(quotesMap[it.symbol]) }
                                    val headerTitle = when {
                                        sortedPositions.isEmpty() -> "MY STOCKS & CRYPTO • LIVE 1M (0)"
                                        liveCount == sortedPositions.size -> "MY STOCKS & CRYPTO • LIVE 1M (${sortedPositions.size})"
                                        liveCount == 0 -> "MY STOCKS & CRYPTO • NO LIVE QUOTES (${sortedPositions.size})"
                                        else -> "MY STOCKS & CRYPTO • LIVE $liveCount/${sortedPositions.size}"
                                    }
                                    Text(
                                        text = headerTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (liveCount == sortedPositions.size) EmeraldGreen else HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Tap any card for Live & Post-Market charts + target price orders",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(IndigoPrimary.copy(alpha = 0.28f))
                                            .border(1.dp, IndigoPrimary, RoundedCornerShape(8.dp))
                                            .clickable { onOpenWatchlistTab() }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("open_webull_watchlist_shortcut")
                                    ) {
                                        Text(
                                            text = "WEBULL LIST",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EmeraldGreen.copy(alpha = 0.16f))
                                            .border(1.dp, EmeraldGreen.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$last1mSyncLabel • ${next1mRefreshSec}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Tracked Position Cards
                    items(sortedPositions, key = { it.symbol }) { pos ->
                        val quote = quotesMap[pos.symbol]
                        val buyFills = remember(trades, pos.symbol) {
                            trades.filter {
                                it.symbol == pos.symbol &&
                                    it.action.equals("BUY", ignoreCase = true) &&
                                    it.priceUsd > 0.0
                            }.map { it.priceUsd }
                        }
                        TrackedPositionCard(
                            position = pos,
                            quote = quote,
                            account = account,
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            buyFillPrices = buyFills,
                            onSelectSymbol = {
                                deskSymbolInput = pos.symbol
                                onSelectDlSymbol(pos.symbol)
                                onOpenStockDetail(pos.symbol)
                            },
                            onOpenChartWindow = { onOpenStockDetail(pos.symbol) },
                            onQuickBuyUnits = { units, trailPct ->
                                onExecuteBuy(pos.symbol, null, units, trailPct)
                            },
                            onQuickSellUnits = { units, sellAll ->
                                onExecuteSell(pos.symbol, null, units, sellAll)
                            },
                            onQuickSellPercent = { pct -> onSellPercentage(pos.symbol, pct) },
                            onSetTargetGain = { pct -> onSetTargetGain(pos.symbol, pct) },
                            onSetCustomTrail = { pct -> onSetCustomTrail(pos.symbol, pct) },
                            onSetCustomStopLoss = { pct -> onSetCustomStopLoss(pos.symbol, pct) },
                            onAskAi = { onAskAi(pos.symbol) },
                            onRemove = { onRemoveSymbol(pos.symbol) }
                        )
                    }
                }

                TradeSubTab.TARGET_ORDERS -> {
                    item {
                        TargetPriceOrderBuilderCard(
                            initialSymbol = deskSymbolInput,
                            quotesMap = quotesMap,
                            positions = positions,
                            account = account,
                            onPlaceLimitOrder = onPlaceLimitOrder
                        )
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TARGET BUY / SELL ORDERS (${limitOrders.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Checked every 1m + 24/7",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen
                                )
                            }
                        }
                    }

                    if (limitOrders.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OceanBgCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                            ) {
                                Text(
                                    text = "No target-price orders yet. Pick a stock above, set your exact buy or sell price, and arm an automatic order.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(limitOrders, key = { it.id }) { order ->
                            LimitOrderRowCard(
                                order = order,
                                quote = quotesMap[order.symbol],
                                onToggleActive = { onToggleLimitOrder(order) },
                                onDelete = { onDeleteLimitOrder(order.id) },
                                onOpenStockWindow = { onOpenStockDetail(order.symbol) }
                            )
                        }
                    }
                }

                TradeSubTab.AI_RULES -> {
                    item {
                        SimpleAiPreAssessmentAndControlCard(
                            account = account,
                            positions = positions,
                            quotesMap = quotesMap,
                            fullAiControlEnabled = fullAiControlEnabled,
                            isAiBusy = isAiBusy,
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            onToggleFullAiControl = onToggleFullAiControl,
                            onRunPreAssessmentAndExecuteNow = onRunPreAssessmentAndExecuteNow
                        )
                    }

                    item {
                        val activeDlSym = MarketCatalog.cleanSymbol(deskSymbolInput).ifBlank { selectedDlSymbol }
                        val activeDl = dlTelemetryMap[activeDlSym]
                            ?: dlTelemetryMap[selectedDlSymbol]
                            ?: dlTelemetryMap.values.firstOrNull()
                        SimpleAdvisoryOutlookCard(
                            rawAdvisorHeadline = advisorHeadline,
                            activeSymbol = activeDlSym,
                            telemetry = activeDl,
                            quote = quotesMap[activeDlSym],
                            account = account,
                            positions = positions,
                            quotesMap = quotesMap,
                            trades = trades,
                            onOpenAdvisorPopup = onOpenAdvisorPopup,
                            onTrainAndActOnAssessmentNow = { onTrainAndActOnAssessmentNow(activeDlSym) }
                        )
                    }

                    item {
                        val activeDlSym = MarketCatalog.cleanSymbol(deskSymbolInput).ifBlank { selectedDlSymbol }
                        val activeDl = dlTelemetryMap[activeDlSym]
                            ?: dlTelemetryMap[selectedDlSymbol]
                            ?: dlTelemetryMap.values.firstOrNull()
                        DeepLearningAgentCard(
                            symbol = activeDlSym,
                            telemetry = activeDl,
                            isAiBusy = isAiBusy,
                            deskGrowthHorizon = deskGrowthHorizon,
                            onSelectDeskGrowthHorizon = onSelectDeskGrowthHorizon,
                            onTrainAndDecide = { onTrainAndDecideDl(activeDlSym) },
                            onExecuteSignal = { onExecuteDlSignal(activeDlSym) },
                            onApplySuggestedOrderToDesk = { dl ->
                                if (dl.suggestedUsd >= 1.0) {
                                    deskUsdInput = "%.2f".format(dl.suggestedUsd)
                                }
                                deskTrailPctInput = "%.2f".format(dl.optimalTrailStopPct)
                                selectedTradeSubTab = TradeSubTab.DESK_CHARTS
                            }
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
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "GLOBAL TRAILING STOP & AUTO-EXIT RULES",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DeskActionButton(
                                        label = if (exitTrailEnabled) "TRAIL: ON" else "TRAIL: OFF",
                                        bgColor = if (exitTrailEnabled) EmeraldGreen else OceanBgCardAlt,
                                        onClick = { exitTrailEnabled = !exitTrailEnabled },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("toggle_trail_enabled_button")
                                    )
                                    DeskActionButton(
                                        label = if (exitAutoSellEnabled) "AUTO-SELL: ON" else "AUTO-SELL: OFF",
                                        bgColor = if (exitAutoSellEnabled) EmeraldGreen else OceanBgCardAlt,
                                        onClick = { exitAutoSellEnabled = !exitAutoSellEnabled },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("toggle_autosell_enabled_button")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactDeskInput(
                                        value = exitTrailPctText,
                                        onValueChange = { exitTrailPctText = it },
                                        label = "Trail%",
                                        isNumber = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactDeskInput(
                                        value = exitStopLossText,
                                        onValueChange = { exitStopLossText = it },
                                        label = "Stop-Loss%",
                                        isNumber = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactDeskInput(
                                        value = exitTakeProfitText,
                                        onValueChange = { exitTakeProfitText = it },
                                        label = "Target TP%",
                                        isNumber = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeskActionButton(
                                        label = "APPLY",
                                        bgColor = IndigoPrimary,
                                        onClick = {
                                            val ts = exitTrailPctText.toDoubleOrNull() ?: account.trailingStopPct
                                            val sl = exitStopLossText.toDoubleOrNull() ?: account.stopLossPct
                                            val tp = exitTakeProfitText.toDoubleOrNull() ?: account.autoSellTargetPct
                                            onApplyExitRules(exitTrailEnabled, ts, sl, exitAutoSellEnabled, tp)
                                        },
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .testTag("apply_exit_rules_button")
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Limits: Max Buy $${"%.0f".format(account.maxBuyTrade)} • Max Sell $${"%.0f".format(account.maxSellTrade)} • Daily Loss Cap $${"%.0f".format(account.dailyLossLimit)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                val fallbackSummary = remember(account, positions, trades, equityHistory, quotesMap, totalEquityUsd) {
                                    com.example.data.PortfolioAnalyticsEngine.computeLivePnlSummary(
                                        account = account,
                                        positions = positions,
                                        trades = trades,
                                        equityHistory = equityHistory,
                                        quotesMap = quotesMap,
                                        totalEquityUsd = totalEquityUsd
                                    )
                                }
                                val (netPnlUsd, netPnlPct) = com.example.data.BotAccountLedger.computeAccurateNetReturn(
                                    account = account,
                                    totalEquityUsd = totalEquityUsd,
                                    livePnlSummary = fallbackSummary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ACCOUNT TOTALS (${displayCurrency.code})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateTextSecondary
                                        )
                                        Text(
                                            text = "Total ${FormatUtils.formatCurrency(totalEquityUsd, displayCurrency, fxRates)} (${FormatUtils.formatSignedCurrency(netPnlUsd, displayCurrency, fxRates)} / ${"%+.2f".format(netPnlPct)}%)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (netPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SeafoamCyan)
                                            .clickable { onOpenExchangeCrypto() }
                                            .padding(horizontal = 9.dp, vertical = 6.dp)
                                            .testTag("trade_overview_exchange_crypto_btn")
                                    ) {
                                        Text(
                                            text = "$ -> CRYPTO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF04141C),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OceanBgCardAlt)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Stocks Gain: ${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.stockNetGainPct)}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Crypto Gain: ${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.cryptoNetGainPct)}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                PortfolioEquityChart(
                                    equityPoints = equityHistory,
                                    currentEquityUsd = totalEquityUsd,
                                    startingBalanceUsd = account.startingBalanceUsd,
                                    displayCurrency = displayCurrency,
                                    fxRates = fxRates
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
