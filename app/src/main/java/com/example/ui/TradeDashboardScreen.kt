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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PriceCheck
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.DeepLearningTelemetry
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.GrowthTimeframeCategory
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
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
import kotlin.math.roundToInt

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
    lastWeeklyVaultAssessEpochSec: Long = 0L,
    onTrainAndActOnAssessmentNow: (String) -> Unit = {},
    onRunWeeklyVaultAssessmentNow: () -> Unit = {},
    onApplyWeeklyVaultReinvestPlan: () -> Unit = {},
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
                    TradeSubTab.DESK_CHARTS -> Icons.Filled.ShowChart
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
                                                    imageVector = Icons.Filled.Sort,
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
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, EmeraldGreen.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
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
                        WeeklyGainsVaultAiAssessmentCard(
                            account = account,
                            positions = positions,
                            quotesMap = quotesMap,
                            trades = trades,
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            lastWeeklyAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                            onRunWeeklyVaultAssessmentNow = onRunWeeklyVaultAssessmentNow,
                            onApplyWeeklyVaultReinvestPlan = onApplyWeeklyVaultReinvestPlan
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
                                val netPnlUsd = totalEquityUsd - account.startingBalanceUsd
                                val netPnlPct = if (account.startingBalanceUsd > 0.0) {
                                    (netPnlUsd / account.startingBalanceUsd) * 100.0
                                } else 0.0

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

@Composable
private fun TrackedPositionCard(
    position: PortfolioPosition,
    quote: MarketQuoteSummary?,
    account: UserAccount,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    buyFillPrices: List<Double> = emptyList(),
    onSelectSymbol: () -> Unit,
    onOpenChartWindow: () -> Unit,
    onQuickBuyUnits: (units: Double, trailPct: Double?) -> Unit,
    onQuickSellUnits: (units: Double?, sellAll: Boolean) -> Unit,
    onQuickSellPercent: (Double) -> Unit = {},
    onSetTargetGain: (Double) -> Unit = {},
    onSetCustomTrail: (Double) -> Unit,
    onSetCustomStopLoss: (Double) -> Unit,
    onAskAi: () -> Unit,
    onRemove: () -> Unit
) {
    val sym = position.symbol
    val priceUsd = quote?.priceUsd ?: position.entryPriceUsd.takeIf { it > 0.0 }
        ?: MarketCatalog.getBaselinePrice(sym)
    val chg24h = quote?.change24hPct ?: 0.0
    val heldQty = position.quantity
    val heldValueUsd = heldQty * priceUsd
    val entryPx = position.entryPriceUsd

    val pnlPct = if (heldQty > 0.0 && entryPx > 0.0) {
        ((priceUsd - entryPx) / entryPx) * 100.0
    } else 0.0
    val pnlUsd = if (heldQty > 0.0 && entryPx > 0.0) {
        (priceUsd - entryPx) * heldQty
    } else 0.0

    var unitInput by remember { mutableStateOf("0.25") }
    var sellPercentInput by remember { mutableStateOf("50") }
    var targetGainInput by remember(position.targetGainPct) {
        val initial = if (position.targetGainPct > 0.0) "%.1f".format(position.targetGainPct) else "10.0"
        mutableStateOf(initial)
    }
    var trailInput by remember(position.customTrailingStopPct, account.trailingStopPct) {
        val eff = if (position.customTrailingStopPct > 0.0) position.customTrailingStopPct else account.trailingStopPct
        mutableStateOf("%.1f".format(eff))
    }
    var slInput by remember(position.customStopLossPct, account.stopLossPct) {
        val eff = if (position.customStopLossPct > 0.0) position.customStopLossPct else account.stopLossPct
        mutableStateOf("%.1f".format(eff))
    }

    val badgeColor = when (position.aiAction.uppercase()) {
        "BUY" -> EmeraldGreen
        "SELL" -> CoralRed
        "HOLD" -> IndigoPrimary
        else -> OceanBgCardAlt
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
            .clickable { onSelectSymbol() }
            .testTag("position_card_$sym")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Row: Symbol + Category + Live Price + AI Signal Badge + Ask AI + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssetLogoIcon(symbol = sym, size = 32.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = sym,
                                style = MaterialTheme.typography.titleLarge,
                                color = SnowTextPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(sym))
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(OceanBgCardAlt)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = position.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan
                                )
                            }
                        }
                        val assetName = MarketCatalog.findAsset(sym)?.name ?: position.category
                        Text(
                            text = assetName,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Webull Price & Colored Pill
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = FormatUtils.formatPriceUsd(priceUsd),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SnowTextPrimary
                        )
                        val isPos = chg24h >= 0.0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (isPos) EmeraldGreen else CoralRed)
                                .clickable { onOpenChartWindow() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${if (isPos) "+" else ""}${"%.2f".format(chg24h)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor)
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        val confPct = (position.aiConfidence * 100.0).roundToInt()
                        Text(
                            text = if (confPct > 0) "${position.aiAction} $confPct%" else position.aiAction,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SeafoamCyan)
                            .clickable { onAskAi() }
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                            .testTag("card_ask_ai_$sym")
                    ) {
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF04141C),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgCardAlt)
                            .clickable { onRemove() }
                            .padding(5.dp)
                            .testTag("card_remove_$sym")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Remove $sym",
                            tint = CoralRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Holdings & Trailing Stop Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Held: ${FormatUtils.formatUnits(heldQty)} sh (${FormatUtils.formatCurrency(heldValueUsd, displayCurrency, fxRates)}) • Avg ${FormatUtils.formatPriceUsd(entryPx)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary
                )
                Text(
                    text = if (heldQty > 0.0) {
                        "P/L ${FormatUtils.formatSignedCurrency(pnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(pnlPct)}%)"
                    } else {
                        "Watchlist (0 sh)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pnlUsd >= 0.0) EmeraldGreen else CoralRed
                )
            }

            if (position.trailingArmed && heldQty > 0.0) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HoneyAmber.copy(alpha = 0.14f))
                        .border(1.dp, HoneyAmber.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "TRAILING STOP ARMED: -${"%.2f".format(position.trailingPct)}% • High-Water ${FormatUtils.formatPriceUsd(position.trailingHwmUsd)} • Trigger ${FormatUtils.formatPriceUsd(position.trailingTriggerUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber
                    )
                }
            }

            if (position.targetGainPct > 0.0 && heldQty > 0.0) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(EmeraldGreen.copy(alpha = 0.14f))
                        .border(1.dp, EmeraldGreen.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val targetPx = if (position.targetGainTriggerUsd > 0.0) {
                        position.targetGainTriggerUsd
                    } else {
                        entryPx * (1.0 + position.targetGainPct / 100.0)
                    }
                    Text(
                        text = "🎯 TARGET GAIN ARMED: +${"%.2f".format(position.targetGainPct)}% • Target Exit ${FormatUtils.formatPriceUsd(targetPx)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 1M Live Sparkline / Candlestick Chart with Buy Entry Lines
            val hasLiveQuote = SyncDiagnostics.isProviderQuote(quote)
            MinuteSparklineChart(
                symbol = sym,
                minuteSeries = quote?.minuteSeries.orEmpty(),
                currentPriceUsd = priceUsd,
                marketOpen = if (hasLiveQuote) quote!!.marketOpen else false,
                sourceName = SyncDiagnostics.displaySourceLabel(quote),
                entryPriceUsd = if (heldQty > 0.0) entryPx else 0.0,
                buyFillPrices = buyFillPrices,
                candles1m = quote?.candles1m.orEmpty(),
                modifier = Modifier.clickable { onOpenChartWindow() }
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Simplified Plain-English AI Outlook Box
            val simplePlanText = remember(position.aiPlan, position.aiAction, sym, position.aiRewardPct, position.aiRiskPct) {
                SimpleAiOutlookHelper.simplifyRawAiText(
                    rawText = position.aiPlan,
                    action = position.aiAction,
                    symbol = sym,
                    rewardPct = position.aiRewardPct,
                    riskPct = position.aiRiskPct
                )
            }
            val simpleVerdict = SimpleAiOutlookHelper.plainActionLabel(position.aiAction)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(
                        text = "Simple AI Outlook ($simpleVerdict):",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = simplePlanText,
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Fractional Share Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fractions:",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                for (frac in listOf("0.01", "0.1", "0.25", "0.5", "1")) {
                    val activeFrac = unitInput == frac
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (activeFrac) SeafoamCyan else OceanBgCardAlt)
                            .clickable { unitInput = frac }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("card_frac_${frac}_$sym")
                    ) {
                        Text(
                            text = frac,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeFrac) Color(0xFF04141C) else SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Fractional & Full Unit Trade Row: Sh Input | BUY 0.25+TS | BUY FRAC | SELL FRAC | SELL ALL
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = unitInput,
                    onValueChange = { unitInput = it },
                    label = "Shares",
                    isNumber = true,
                    modifier = Modifier.weight(0.8f)
                )
                DeskActionButton(
                    label = "BUY 0.25",
                    bgColor = EmeraldGreen,
                    onClick = {
                        val trail = trailInput.toDoubleOrNull()
                        onQuickBuyUnits(0.25, trail)
                    },
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("buy_quarter_$sym")
                )
                DeskActionButton(
                    label = "BUY SH",
                    bgColor = EmeraldGreen.copy(alpha = 0.85f),
                    onClick = {
                        val u = unitInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.25
                        val trail = trailInput.toDoubleOrNull()
                        onQuickBuyUnits(u, trail)
                    },
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("buy_frac_$sym")
                )
                DeskActionButton(
                    label = "SELL SH",
                    bgColor = CoralRed,
                    onClick = {
                        val u = unitInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.25
                        onQuickSellUnits(u, false)
                    },
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("sell_frac_$sym")
                )
                DeskActionButton(
                    label = "SELL ALL",
                    bgColor = CoralRed.copy(alpha = 0.85f),
                    onClick = { onQuickSellUnits(null, true) },
                    modifier = Modifier.weight(0.95f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Per-Stock Custom Trailing Stop & Stop-Loss Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = trailInput,
                    onValueChange = { trailInput = it },
                    label = "Trail%",
                    isNumber = true,
                    modifier = Modifier.weight(0.9f)
                )
                DeskActionButton(
                    label = "SET TS",
                    bgColor = HoneyAmber,
                    textColor = Color(0xFF140E02),
                    onClick = {
                        val v = trailInput.toDoubleOrNull() ?: 0.0
                        onSetCustomTrail(v)
                    },
                    modifier = Modifier.weight(0.85f)
                )
                CompactDeskInput(
                    value = slInput,
                    onValueChange = { slInput = it },
                    label = "SL%",
                    isNumber = true,
                    modifier = Modifier.weight(0.9f)
                )
                DeskActionButton(
                    label = "SET SL",
                    bgColor = IndigoPrimary,
                    onClick = {
                        val v = slInput.toDoubleOrNull() ?: 0.0
                        onSetCustomStopLoss(v)
                    },
                    modifier = Modifier.weight(0.85f)
                )
                DeskActionButton(
                    label = "CLR",
                    bgColor = OceanBgCardAlt,
                    onClick = {
                        onSetCustomTrail(0.0)
                        onSetCustomStopLoss(0.0)
                    },
                    modifier = Modifier.weight(0.65f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sell % of Shares with Box to type in percent & quick presets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgCardAlt.copy(alpha = 0.65f))
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SELL % OF SHARES:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    val enteredPct = sellPercentInput.toDoubleOrNull() ?: 0.0
                    val clampedPct = enteredPct.coerceIn(0.0, 100.0)
                    val previewUnits = heldQty * (clampedPct / 100.0)
                    val previewUsd = previewUnits * priceUsd
                    if (heldQty > 0.0 && clampedPct > 0.0) {
                        Text(
                            text = "Sell ${FormatUtils.formatUnits(previewUnits)} sh (~${FormatUtils.formatCurrency(previewUsd, displayCurrency, fxRates)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Presets:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    for (pctOption in listOf("25", "50", "75", "100")) {
                        val isSelected = sellPercentInput == pctOption
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) CoralRed else OceanBgInput)
                                .clickable { sellPercentInput = pctOption }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("sell_pct_preset_${pctOption}_$sym")
                        ) {
                            Text(
                                text = "$pctOption%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Color.White else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactDeskInput(
                        value = sellPercentInput,
                        onValueChange = { sellPercentInput = it },
                        label = "Type Sell %",
                        isNumber = true,
                        modifier = Modifier.weight(1f)
                    )
                    val pctVal = sellPercentInput.toDoubleOrNull() ?: 0.0
                    val btnLabel = if (pctVal in 0.1..100.0) {
                        if (pctVal % 1.0 == 0.0) "SELL ${pctVal.toInt()}%" else "SELL ${"%.1f".format(pctVal)}%"
                    } else "SELL %"
                    DeskActionButton(
                        label = btnLabel,
                        bgColor = CoralRed,
                        onClick = {
                            val pct = sellPercentInput.toDoubleOrNull() ?: 0.0
                            if (pct > 0.0) {
                                onQuickSellPercent(pct)
                            }
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("btn_sell_pct_$sym")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Target Gain % Sell Option (Take-Profit Order)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgCardAlt.copy(alpha = 0.65f))
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TARGET GAIN % SELL:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    val enteredGain = targetGainInput.toDoubleOrNull() ?: 0.0
                    if (entryPx > 0.0 && enteredGain > 0.0) {
                        val calcTrigger = entryPx * (1.0 + enteredGain / 100.0)
                        Text(
                            text = "Exit @ ${FormatUtils.formatPriceUsd(calcTrigger)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Presets:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    for (gainOption in listOf("5", "10", "15", "25", "50")) {
                        val isSelected = targetGainInput == gainOption
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) EmeraldGreen else OceanBgInput)
                                .clickable { targetGainInput = gainOption }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("gain_preset_${gainOption}_$sym")
                        ) {
                            Text(
                                text = "+$gainOption%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactDeskInput(
                        value = targetGainInput,
                        onValueChange = { targetGainInput = it },
                        label = "Target +Gain%",
                        isNumber = true,
                        modifier = Modifier.weight(1f)
                    )
                    DeskActionButton(
                        label = "SET GAIN",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            val g = targetGainInput.toDoubleOrNull() ?: 0.0
                            onSetTargetGain(g)
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("btn_set_gain_$sym")
                    )
                    if (position.targetGainPct > 0.0) {
                        DeskActionButton(
                            label = "CLR",
                            bgColor = OceanBgCardAlt,
                            onClick = {
                                onSetTargetGain(0.0)
                                targetGainInput = "10.0"
                            },
                            modifier = Modifier.weight(0.55f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactDeskInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isNumber: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall
            )
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.labelMedium.copy(color = SnowTextPrimary),
        keyboardOptions = if (isNumber) {
            KeyboardOptions(keyboardType = KeyboardType.Decimal)
        } else {
            KeyboardOptions.Default
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = IndigoPrimary,
            unfocusedBorderColor = OceanBorderSubtle,
            focusedContainerColor = OceanBgInput,
            unfocusedContainerColor = OceanBgInput,
            focusedLabelColor = SeafoamCyan,
            unfocusedLabelColor = SlateTextSecondary
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepLearningAgentCard(
    symbol: String,
    telemetry: DeepLearningTelemetry?,
    isAiBusy: Boolean,
    deskGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE,
    onSelectDeskGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
    onTrainAndDecide: () -> Unit,
    onExecuteSignal: () -> Unit,
    onApplySuggestedOrderToDesk: (DeepLearningTelemetry) -> Unit
) {
    var showAdvancedDetails by remember { mutableStateOf(false) }

    val signal = telemetry?.neuralSignal ?: "HOLD"
    val signalColor = when (signal) {
        "BUY" -> EmeraldGreen
        "SELL" -> CoralRed
        else -> IndigoPrimary
    }

    val confPct = ((telemetry?.confidence ?: 0.5) * 100.0).roundToInt()
    val bullPct = ((telemetry?.bullishProb ?: 0.34) * 100.0).roundToInt()
    val neutPct = ((telemetry?.neutralProb ?: 0.33) * 100.0).roundToInt()
    val bearPct = ((telemetry?.bearishProb ?: 0.33) * 100.0).roundToInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("deep_learning_agent_card")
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
                    AssetLogoIcon(symbol = symbol, size = 28.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "AI & DL AGENT ($symbol)",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(symbol))
                        }
                        Text(
                            text = when (signal) {
                                "BUY" -> "Uptrend predicted • Good entry outlook"
                                "SELL" -> "Downtrend risk • Consider taking profit"
                                else -> "Sideways market • Waiting for clearer trend"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(signalColor)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "$signal ($confPct%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Short-Term vs Long-Term Growth Horizon Selector
            Text(
                text = "GROWTH STRATEGY (${deskGrowthHorizon.category.label} • ${deskGrowthHorizon.label})",
                style = MaterialTheme.typography.labelSmall,
                color = if (deskGrowthHorizon.category == GrowthTimeframeCategory.SHORT_TERM) EmeraldGreen else HoneyAmber
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (opt in GrowthHorizonOption.entries) {
                    val selected = deskGrowthHorizon == opt
                    val hColor = if (opt.category == GrowthTimeframeCategory.SHORT_TERM) SeafoamCyan else HoneyAmber
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) hColor.copy(alpha = 0.22f) else OceanBgCardAlt)
                            .border(
                                1.dp,
                                if (selected) hColor else OceanBorderSubtle,
                                RoundedCornerShape(7.dp)
                            )
                            .clickable { onSelectDeskGrowthHorizon(opt) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("desk_horizon_${opt.id.lowercase()}")
                    ) {
                        Text(
                            text = "${opt.shortBadge} • ${opt.label.substringAfter(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) hColor else SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = deskGrowthHorizon.aiGuidance,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Simple Bullish vs Bearish Sentiment Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bullish $bullPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldGreen,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Neutral $neutPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "Bearish $bearPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = CoralRed,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(OceanBgCardAlt)
            ) {
                val bullW = (telemetry?.bullishProb ?: 0.34).toFloat().coerceAtLeast(0.05f)
                val neutW = (telemetry?.neutralProb ?: 0.33).toFloat().coerceAtLeast(0.05f)
                val bearW = (telemetry?.bearishProb ?: 0.33).toFloat().coerceAtLeast(0.05f)
                Box(
                    modifier = Modifier
                        .weight(bullW)
                        .fillMaxSize()
                        .background(EmeraldGreen)
                )
                Box(
                    modifier = Modifier
                        .weight(neutW)
                        .fillMaxSize()
                        .background(IndigoPrimary)
                )
                Box(
                    modifier = Modifier
                        .weight(bearW)
                        .fillMaxSize()
                        .background(CoralRed)
                )
            }

            if (telemetry != null) {
                Spacer(modifier = Modifier.height(8.dp))

                SimpleAssetAiOutlookCard(
                    symbol = symbol,
                    telemetry = telemetry,
                    quote = null
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 3 Clean, Easy-to-Read Result Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "Est. Move",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = "${"%+.2f".format(telemetry.predictedReturnPct)}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (telemetry.predictedReturnPct >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "Suggested Size",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = if (telemetry.suggestedUsd >= 1.0) "$${"%.0f".format(telemetry.suggestedUsd)}" else "Wait",
                                style = MaterialTheme.typography.labelMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "Target / Stop",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = "+${"%.1f".format(telemetry.optimalTakeProfitPct)}% / -${"%.1f".format(telemetry.optimalTrailStopPct)}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Dual-Horizon Short-Term vs Long-Term Growth Comparison Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "SHORT-TERM GROWTH",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${telemetry.shortTermScorePct}/100 (${"%+.2f".format(telemetry.projectedShortTermPct)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (telemetry.projectedShortTermPct >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .border(1.dp, HoneyAmber.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Text(
                                text = "LONG-TERM GROWTH",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${telemetry.longTermScorePct}/100 (${"%+.1f".format(telemetry.projectedLongTermPct)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (telemetry.projectedLongTermPct >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Expandable technical details toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val topFactor = telemetry.featureAttributions.firstOrNull()?.featureName ?: "Price Trend"
                    Text(
                        text = "Main driver: $topFactor",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = if (showAdvancedDetails) "Hide details" else "Why? Deep Reasoning",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showAdvancedDetails = !showAdvancedDetails }
                    )
                }

                if (showAdvancedDetails) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${telemetry.architectureLabel} • Val Acc ${"%.1f".format(telemetry.trainingAccuracyPct)}% • Regime: ${telemetry.volatilityRegime}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber
                    )
                    if (telemetry.deepReasoningSteps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        for ((idx, step) in telemetry.deepReasoningSteps.withIndex()) {
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary
                            )
                        }
                    }
                    if (telemetry.featureAttributions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (attr in telemetry.featureAttributions) {
                                val attrColor = if (attr.impactScore >= 0.0) EmeraldGreen else CoralRed
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(OceanBgCardAlt)
                                        .border(1.dp, attrColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${attr.name}: ${attr.contributionPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DeskActionButton(
                    label = if (isAiBusy) "TRAINING..." else "TRAIN & ACT ($symbol)",
                    bgColor = IndigoPrimary,
                    onClick = onTrainAndDecide,
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("dl_train_decide_button")
                )
                if (telemetry != null) {
                    DeskActionButton(
                        label = "FILL DESK",
                        bgColor = OceanBgCardAlt,
                        onClick = { onApplySuggestedOrderToDesk(telemetry) },
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("dl_load_to_desk_button")
                    )
                }
                DeskActionButton(
                    label = when (signal) {
                        "BUY" -> "AUTO BUY+TS"
                        "SELL" -> "AUTO SELL"
                        else -> "SET TRAIL"
                    },
                    bgColor = signalColor,
                    onClick = onExecuteSignal,
                    modifier = Modifier
                        .weight(1.05f)
                        .testTag("dl_execute_signal_button")
                )
            }
        }
    }
}

@Composable
fun DeskActionButton(
    label: String,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = SnowTextPrimary
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bgColor,
            contentColor = textColor
        ),
        modifier = modifier.height(42.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
