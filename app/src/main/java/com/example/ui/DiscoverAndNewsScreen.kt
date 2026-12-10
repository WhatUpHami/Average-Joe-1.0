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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import com.example.data.AccountAssetTotals
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketNewsItem
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.PriceAlert
import com.example.data.ScreenerItem
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.TradeArchetype
import com.example.data.TradeDiscoverySetup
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverAndNewsScreen(
    quotesMap: Map<String, MarketQuoteSummary>,
    screenerItems: List<ScreenerItem>,
    screenerAiSummary: String,
    alerts: List<PriceAlert>,
    newsFeed: List<MarketNewsItem>,
    isAiBusy: Boolean,
    onAddSymbol: (String) -> Unit,
    onBuyWithTrail: (String) -> Unit,
    onAskAi: (String) -> Unit,
    onOpenStockDetail: (String) -> Unit,
    onRunScreenerAiScan: () -> Unit,
    onCreateAlert: (symbol: String, conditionType: String, threshold: Double, note: String) -> Unit,
    onToggleAlert: (PriceAlert) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onRefreshNews: () -> Unit,
    positions: List<PortfolioPosition> = emptyList(),
    trades: List<TradeRecord> = emptyList(),
    assetTotals: AccountAssetTotals = AccountAssetTotals(
        cashUsd = 0.0,
        cryptoTotalUsd = 0.0,
        cryptoCostUsd = 0.0,
        cryptoPnlUsd = 0.0,
        cryptoHeldCount = 0,
        stockTotalUsd = 0.0,
        stockCostUsd = 0.0,
        stockPnlUsd = 0.0,
        stockHeldCount = 0,
        totalHoldingsUsd = 0.0,
        totalEquityUsd = 0.0,
        cryptoSharePct = 0.0,
        stockSharePct = 0.0,
        cashSharePct = 100.0
    ),
    displayCurrency: SupportedCurrency = SupportedCurrency.USD,
    fxRates: Map<String, Double> = emptyMap(),
    last1mSyncLabel: String = "Live 1m",
    next1mRefreshSec: Int = 60,
    onRemoveSymbol: (String) -> Unit = {},
    tradeDiscoveryList: List<TradeDiscoverySetup> = emptyList(),
    selectedSubTabOverride: String? = null,
    onSubTabChanged: (String) -> Unit = {},
    onRunScreenerAutoInvest: () -> Unit = {}
) {
    var localSubTab by rememberSaveable { mutableStateOf("WATCHLIST") } // WATCHLIST, DISCOVER_TRADES, KRAKEN_CRYPTO, EQUITIES, SCREENER, ALERTS_NEWS
    val activeSubTab = selectedSubTabOverride?.takeIf { it.isNotBlank() } ?: localSubTab
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var lastObservedSubTab by rememberSaveable { mutableStateOf(activeSubTab) }
    LaunchedEffect(activeSubTab) {
        if (lastObservedSubTab != activeSubTab) {
            selectedCategory = "ALL"
            lastObservedSubTab = activeSubTab
        }
    }
    var selectedTradeArchetypeName by rememberSaveable { mutableStateOf(TradeArchetype.ALL.name) }
    val selectedTradeArchetype = remember(selectedTradeArchetypeName) {
        TradeArchetype.entries.firstOrNull { it.name == selectedTradeArchetypeName } ?: TradeArchetype.ALL
    }
    var selectedDiscoveryMarket by rememberSaveable { mutableStateOf("ALL") } // ALL, CRYPTO, STOCK

    // Alert creation form state
    var alertSymbolInput by rememberSaveable { mutableStateOf("BTC") }
    var alertCondition by rememberSaveable { mutableStateOf("PRICE_ABOVE") }
    var alertThresholdInput by rememberSaveable { mutableStateOf("98000.0") }
    var alertNoteInput by rememberSaveable { mutableStateOf("Kraken breakout alert") }
    var selectedNewsSource by rememberSaveable { mutableStateOf("ALL") }
    var showSourcesDirectory by rememberSaveable { mutableStateOf(false) }

    val switchSubTab: (String) -> Unit = { target ->
        if (activeSubTab != target) {
            selectedCategory = "ALL"
        }
        localSubTab = target
        onSubTabChanged(target)
    }

    val filteredCatalog = remember(activeSubTab, searchQuery, selectedCategory) {
        val q = searchQuery.trim().uppercase()
        val sourceList = if (activeSubTab == "KRAKEN_CRYPTO") {
            MarketCatalog.KRAKEN_CRYPTO_CATALOG
        } else {
            MarketCatalog.STOCKS_AND_ETFS
        }
        sourceList.filter { item ->
            val catMatch = selectedCategory == "ALL" || item.category.equals(selectedCategory, ignoreCase = true)
            val queryMatch = q.isEmpty() ||
                item.symbol.uppercase().contains(q) ||
                item.name.uppercase().contains(q) ||
                item.note.uppercase().contains(q)
            catMatch && queryMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Sub-Tab Switcher: WATCHLIST | DISCOVER TRADES | CRYPTO | STOCKS
        // (SCREENER and ALERTS/NEWS are accessed via the Hamburger Menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DeskActionButton(
                label = "WATCHLIST",
                bgColor = if (activeSubTab == "WATCHLIST") IndigoPrimary else OceanBgCardAlt,
                onClick = { switchSubTab("WATCHLIST") },
                modifier = Modifier
                    .width(98.dp)
                    .testTag("discover_subtab_watchlist")
            )
            DeskActionButton(
                label = "DISCOVER TRADES",
                bgColor = if (activeSubTab == "DISCOVER_TRADES") IndigoPrimary else OceanBgCardAlt,
                onClick = { switchSubTab("DISCOVER_TRADES") },
                modifier = Modifier
                    .width(136.dp)
                    .testTag("discover_subtab_discover_trades")
            )
            DeskActionButton(
                label = "CRYPTO",
                bgColor = if (activeSubTab == "KRAKEN_CRYPTO") IndigoPrimary else OceanBgCardAlt,
                onClick = { switchSubTab("KRAKEN_CRYPTO") },
                modifier = Modifier
                    .width(82.dp)
                    .testTag("discover_subtab_kraken_crypto")
            )
            DeskActionButton(
                label = "STOCKS",
                bgColor = if (activeSubTab == "EQUITIES") IndigoPrimary else OceanBgCardAlt,
                onClick = { switchSubTab("EQUITIES") },
                modifier = Modifier
                    .width(82.dp)
                    .testTag("discover_subtab_equities")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (activeSubTab) {
            "WATCHLIST" -> {
                WebullWatchlistScreen(
                    positions = positions,
                    quotesMap = quotesMap,
                    trades = trades,
                    assetTotals = assetTotals,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    last1mSyncLabel = last1mSyncLabel,
                    next1mRefreshSec = next1mRefreshSec,
                    onOpenStockWindow = onOpenStockDetail,
                    onAddSymbol = onAddSymbol,
                    onRemoveSymbol = onRemoveSymbol,
                    onOpenBrowseMarkets = { targetTab -> switchSubTab(targetTab) },
                    onBuySymbol = onBuyWithTrail
                )
            }

            "DISCOVER_TRADES" -> {
                DiscoverTradesContent(
                    discoveryList = tradeDiscoveryList,
                    quotesMap = quotesMap,
                    selectedArchetype = selectedTradeArchetype,
                    onSelectArchetype = { selectedTradeArchetypeName = it.name },
                    selectedMarket = selectedDiscoveryMarket,
                    onSelectMarket = { selectedDiscoveryMarket = it },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onBuy = onBuyWithTrail,
                    onAskAi = onAskAi,
                    onOpenDetail = onOpenStockDetail,
                    onAddSymbol = onAddSymbol
                )
            }

            "KRAKEN_CRYPTO", "EQUITIES" -> {
                val categories = if (activeSubTab == "KRAKEN_CRYPTO") {
                    MarketCatalog.CRYPTO_CATEGORIES
                } else {
                    MarketCatalog.STOCK_CATEGORIES
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                CompactDeskInput(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = if (activeSubTab == "KRAKEN_CRYPTO") {
                                        "Search Kraken Crypto Pair (e.g. BTC, ETH, SOL, RENDER)"
                                    } else {
                                        "Search Stock / ETF Ticker, Name, or Sector"
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("discover_search_input")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (cat in categories) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selectedCategory == cat) IndigoPrimary else OceanBgCardAlt)
                                                .clickable { selectedCategory = cat }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = cat,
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

                    items(filteredCatalog, key = { it.symbol }) { asset ->
                        val quote = quotesMap[asset.symbol]
                        val isLiveProvider = SyncDiagnostics.isProviderQuote(quote)
                        val price = quote?.priceUsd ?: 0.0
                        val chg24h = quote?.change24hPct ?: 0.0

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                                .clickable { onOpenStockDetail(asset.symbol) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssetLogoIcon(symbol = asset.symbol, size = 34.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${asset.symbol} • ${asset.name}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = SnowTextPrimary
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            ExchangeTagPill(exchange = asset.exchange)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (isLiveProvider) {
                                                Text(
                                                    text = FormatUtils.formatPriceUsd(price),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SeafoamCyan
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "(${"%+.2f".format(chg24h)}%)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (chg24h >= 0.0) EmeraldGreen else CoralRed
                                                )
                                            } else if (quote != null && price > 0.0) {
                                                Text(
                                                    text = "${FormatUtils.formatPriceUsd(price)} • ${SyncDiagnostics.SIMULATED_SOURCE_LABEL}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HoneyAmber
                                                )
                                            } else {
                                                Text(
                                                    text = SyncDiagnostics.NO_LIVE_QUOTE_LABEL,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HoneyAmber
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${asset.category} • ${asset.note}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    DeskActionButton(
                                        label = "+ADD",
                                        bgColor = IndigoPrimary,
                                        onClick = { onAddSymbol(asset.symbol) },
                                        modifier = Modifier.width(56.dp)
                                    )
                                    DeskActionButton(
                                        label = "BUY+TS",
                                        bgColor = EmeraldGreen,
                                        onClick = { onBuyWithTrail(asset.symbol) },
                                        modifier = Modifier.width(66.dp)
                                    )
                                    DeskActionButton(
                                        label = "AI",
                                        bgColor = SeafoamCyan,
                                        textColor = Color(0xFF04141C),
                                        onClick = { onAskAi(asset.symbol) },
                                        modifier = Modifier.width(44.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            "SCREENER" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                        text = "TOP 10 MOMENTUM & LIQUIDITY SCREENER",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        DeskActionButton(
                                            label = "⚡ AUTO-INVEST TOP",
                                            bgColor = EmeraldGreen,
                                            textColor = Color(0xFF04141C),
                                            onClick = onRunScreenerAutoInvest,
                                            modifier = Modifier.testTag("screener_auto_invest_top_button")
                                        )
                                        DeskActionButton(
                                            label = if (isAiBusy) "SCANNING..." else "AI SCAN TOP 10",
                                            bgColor = SeafoamCyan,
                                            textColor = Color(0xFF04141C),
                                            onClick = onRunScreenerAiScan,
                                            modifier = Modifier.testTag("ai_scan_top10_button")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = OceanBgCardAlt,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, IndigoPrimary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = "Gemini Screener AI",
                                            tint = SeafoamCyan,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = screenerAiSummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SnowTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(screenerItems.take(10), key = { it.symbol }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                                .clickable { onOpenStockDetail(item.symbol) }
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
                                        AssetLogoIcon(symbol = item.symbol, size = 32.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "${item.symbol} (${item.name})",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = SnowTextPrimary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                ExchangeTagPill(exchange = item.exchange)
                                            }
                                            val spreadBadge = if (item.spreadPct > 0.0) " • Spd ${"%.2f%%".format(item.spreadPct)}" else ""
                                            val volBadge = if (item.volume24h > 0.0) " • 24h ${FormatUtils.formatCompactVolume(item.volume24h)}" else ""
                                            Text(
                                                text = "${FormatUtils.formatPriceUsd(item.priceUsd)} • ${"%+.2f".format(item.change24hPct)}% • RSI ${"%.1f".format(item.rsi14)} • ${"%.1fx".format(item.volumeRatio)}$volBadge$spreadBadge",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (item.change24hPct >= 0.0) EmeraldGreen else CoralRed
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        DeskActionButton(
                                            label = "+ADD",
                                            bgColor = IndigoPrimary,
                                            onClick = { onAddSymbol(item.symbol) },
                                            modifier = Modifier.width(56.dp)
                                        )
                                        DeskActionButton(
                                            label = "BUY+TS",
                                            bgColor = EmeraldGreen,
                                            onClick = { onBuyWithTrail(item.symbol) },
                                            modifier = Modifier.width(66.dp)
                                        )
                                        DeskActionButton(
                                            label = "AI",
                                            bgColor = SeafoamCyan,
                                            textColor = Color(0xFF04141C),
                                            onClick = { onAskAi(item.symbol) },
                                            modifier = Modifier.width(44.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = com.example.data.SimpleAiOutlookHelper.simplifyScreenerItem(item),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SeafoamCyan
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                LinearProgressIndicator(
                                    progress = { (item.momentumScore / 100.0).toFloat().coerceIn(0.05f, 1f) },
                                    color = if (item.change24hPct >= 0.0) EmeraldGreen else HoneyAmber,
                                    trackColor = OceanBgCardAlt,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // ALERTS & NEWS Sub-Tab
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Price & RSI Push Alert Builder
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = "Push Alerts",
                                        tint = HoneyAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "CUSTOM PRICE & RSI PUSH ALERTS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Condition Pills
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val conds = listOf(
                                        "PRICE_ABOVE" to "Price >= $",
                                        "PRICE_BELOW" to "Price <= $",
                                        "RSI_ABOVE" to "RSI >= ",
                                        "RSI_BELOW" to "RSI <= "
                                    )
                                    for ((code, label) in conds) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (alertCondition == code) IndigoPrimary else OceanBgCardAlt)
                                                .clickable { alertCondition = code }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactDeskInput(
                                        value = alertSymbolInput,
                                        onValueChange = { alertSymbolInput = it.uppercase() },
                                        label = "Ticker",
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    CompactDeskInput(
                                        value = alertThresholdInput,
                                        onValueChange = { alertThresholdInput = it },
                                        label = "Target",
                                        isNumber = true,
                                        modifier = Modifier.weight(0.95f)
                                    )
                                    CompactDeskInput(
                                        value = alertNoteInput,
                                        onValueChange = { alertNoteInput = it },
                                        label = "Alert Note",
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    DeskActionButton(
                                        label = "+ALERT",
                                        bgColor = EmeraldGreen,
                                        onClick = {
                                            val th = alertThresholdInput.toDoubleOrNull() ?: 0.0
                                            onCreateAlert(alertSymbolInput, alertCondition, th, alertNoteInput)
                                        },
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("create_alert_button")
                                    )
                                }
                            }
                        }
                    }

                    // Active / Triggered Alerts List
                    if (alerts.isNotEmpty()) {
                        items(alerts, key = { it.id }) { alert ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OceanBgCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${alert.symbol} • ${alert.conditionType.replace('_', ' ')} ${alert.threshold}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (alert.active) SeafoamCyan else SlateTextSecondary
                                        )
                                        Text(
                                            text = "${alert.note} • Triggered ${alert.triggeredCount}x (Last: ${alert.lastTriggeredLabel})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Switch(
                                            checked = alert.active,
                                            onCheckedChange = { onToggleAlert(alert) }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(OceanBgCardAlt)
                                                .clickable { onDeleteAlert(alert.id) }
                                                .padding(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete Alert",
                                                tint = CoralRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Live Financial News Feed Header + News Sources Access Hub
                    val sourceCounts = newsFeed.groupingBy { it.publisher }.eachCount()
                    val activePublishers = sourceCounts.keys.sorted()
                    val filteredNewsFeed = if (selectedNewsSource == "ALL") {
                        newsFeed
                    } else {
                        newsFeed.filter { it.publisher.equals(selectedNewsSource, ignoreCase = true) }
                    }
                    val totalCatalogSourcesCount = MarketDataRepository.NEWS_SOURCES_CATALOG.size
                    val combinedUniqueSourceCount = (MarketDataRepository.NEWS_SOURCES_CATALOG.map { it.publisherName } + activePublishers)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                        .size

                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .testTag("news_sources_hub_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "LIVE FINANCIAL MARKET NEWS FEED",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "$combinedUniqueSourceCount Connected News Sources • ${activePublishers.size} Publishers in Feed (${newsFeed.size} Articles)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        DeskActionButton(
                                            label = if (showSourcesDirectory) "HIDE SOURCES ($totalCatalogSourcesCount)" else "SOURCES ($totalCatalogSourcesCount)",
                                            bgColor = IndigoPrimary,
                                            onClick = { showSourcesDirectory = !showSourcesDirectory },
                                            modifier = Modifier
                                                .width(118.dp)
                                                .testTag("toggle_news_sources_button")
                                        )
                                        DeskActionButton(
                                            label = "REFRESH",
                                            bgColor = OceanBgCardAlt,
                                            onClick = onRefreshNews,
                                            modifier = Modifier.width(82.dp)
                                        )
                                    }
                                }

                                if (showSourcesDirectory) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "ACTIVE NEWS FEED SOURCES DIRECTORY ($totalCatalogSourcesCount CONFIGURED FEEDS)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    for (src in MarketDataRepository.NEWS_SOURCES_CATALOG) {
                                        val countInFeed = sourceCounts[src.publisherName] ?: 0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(OceanBgCardAlt)
                                                .clickable {
                                                    selectedNewsSource = if (selectedNewsSource.equals(src.publisherName, ignoreCase = true)) {
                                                        "ALL"
                                                    } else {
                                                        src.publisherName
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = src.publisherName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SnowTextPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${src.category} • ${src.feedType}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SlateTextSecondary
                                                )
                                            }
                                            Text(
                                                text = "$countInFeed articles",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (countInFeed > 0) EmeraldGreen else SlateTextSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Interactive Publisher Filter Chips
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val allSelected = selectedNewsSource == "ALL"
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (allSelected) SeafoamCyan else OceanBgCardAlt)
                                            .clickable { selectedNewsSource = "ALL" }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("news_source_chip_all")
                                    ) {
                                        Text(
                                            text = "ALL SOURCES (${newsFeed.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (allSelected) Color(0xFF04141C) else SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    for (publisher in activePublishers) {
                                        val isSelected = selectedNewsSource.equals(publisher, ignoreCase = true)
                                        val count = sourceCounts[publisher] ?: 0
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (isSelected) SeafoamCyan else OceanBgCardAlt)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) SeafoamCyan else OceanBorderSubtle,
                                                    RoundedCornerShape(7.dp)
                                                )
                                                .clickable {
                                                    selectedNewsSource = if (isSelected) "ALL" else publisher
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "$publisher ($count)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelected) Color(0xFF04141C) else SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(filteredNewsFeed, key = { it.id }) { news ->
                        val sentimentColor = when (news.sentimentTag.uppercase()) {
                            "BULLISH" -> EmeraldGreen
                            "RISK WATCH" -> CoralRed
                            else -> IndigoPrimary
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
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        AssetLogoIcon(symbol = news.relatedSymbol, size = 22.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(news.relatedSymbol))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(sentimentColor.copy(alpha = 0.2f))
                                                .border(1.dp, sentimentColor, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "${news.relatedSymbol} • ${news.sentimentTag}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sentimentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${news.publisher} • ${news.publishedTime}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }

                                    DeskActionButton(
                                        label = "ASK AI",
                                        bgColor = SeafoamCyan,
                                        textColor = Color(0xFF04141C),
                                        onClick = { onAskAi(news.relatedSymbol) },
                                        modifier = Modifier.width(64.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = news.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SnowTextPrimary
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = news.summary,
                                    style = MaterialTheme.typography.bodyMedium,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverTradesContent(
    discoveryList: List<TradeDiscoverySetup>,
    quotesMap: Map<String, MarketQuoteSummary>,
    selectedArchetype: TradeArchetype,
    onSelectArchetype: (TradeArchetype) -> Unit,
    selectedMarket: String,
    onSelectMarket: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onBuy: (String) -> Unit,
    onAskAi: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onAddSymbol: (String) -> Unit
) {
    val activeSetups = remember(discoveryList, quotesMap) {
        if (discoveryList.isNotEmpty()) {
            discoveryList
        } else {
            val list = mutableListOf<TradeDiscoverySetup>()
            for (asset in MarketCatalog.ALL_ASSETS) {
                val q = quotesMap[asset.symbol]
                val px = q?.priceUsd ?: MarketCatalog.getBaselinePrice(asset.symbol)
                val chg = q?.change24hPct ?: 0.5
                val rsi = q?.rsi14 ?: 50.0
                val volRatio = q?.volumeRatio ?: 1.1
                val isCrypto = MarketCatalog.isCryptoSymbol(asset.symbol)

                list.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = px,
                        change24hPct = chg,
                        archetype = TradeArchetype.SWING,
                        targetGainPct = if (isCrypto) 8.5 else 6.2,
                        stopLossPct = if (isCrypto) 2.8 else 2.1,
                        rewardToRisk = 2.4,
                        winProbabilityPct = 66,
                        potentialScorePct = 82,
                        rationale = "Multi-day swing wave with healthy RSI ${"%.1f".format(Locale.US, rsi)} and ${"%.2f".format(Locale.US, volRatio)}x volume.",
                        catalystTag = "SWING MOMENTUM",
                        volumeRatio = volRatio,
                        rsi14 = rsi
                    )
                )

                if (volRatio >= 1.05 || abs(chg) >= 1.0) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.DAY_SCALP,
                            targetGainPct = if (isCrypto) 2.5 else 1.8,
                            stopLossPct = if (isCrypto) 1.2 else 0.9,
                            rewardToRisk = 2.1,
                            winProbabilityPct = 64,
                            potentialScorePct = 78,
                            rationale = "High micro volatility and tight spreads, suitable for fast intraday profit capture.",
                            catalystTag = "DAY SCALP",
                            volumeRatio = volRatio,
                            rsi14 = rsi
                        )
                    )
                }

                if (asset.symbol in listOf("NVDA", "PLTR", "MSFT", "BTC", "SOL", "ETH", "AAPL", "AMZN", "META")) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.LONG_RUNNER,
                            targetGainPct = if (isCrypto) 24.0 else 16.0,
                            stopLossPct = if (isCrypto) 4.5 else 3.2,
                            rewardToRisk = 3.2,
                            winProbabilityPct = 74,
                            potentialScorePct = 94,
                            rationale = "Secular AI & crypto compounder with large long-term upside and low drawdown risk.",
                            catalystTag = "SECULAR LEADER",
                            volumeRatio = volRatio,
                            rsi14 = rsi
                        )
                    )
                }

                if (volRatio >= 1.15 && chg >= 0.8) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.BREAKOUT,
                            targetGainPct = if (isCrypto) 11.5 else 8.2,
                            stopLossPct = if (isCrypto) 2.9 else 2.0,
                            rewardToRisk = 2.5,
                            winProbabilityPct = 68,
                            potentialScorePct = 88,
                            rationale = "Volume surge pushing through overhead resistance with momentum confirmation.",
                            catalystTag = "VOLUME BREAKOUT",
                            volumeRatio = volRatio,
                            rsi14 = rsi
                        )
                    )
                }

                if (rsi <= 45.0 || chg <= -1.0) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.DIP_BUY,
                            targetGainPct = if (isCrypto) 7.8 else 5.4,
                            stopLossPct = if (isCrypto) 2.2 else 1.6,
                            rewardToRisk = 2.8,
                            winProbabilityPct = 70,
                            potentialScorePct = 85,
                            rationale = "Oversold condition primed for mean-reversion snapback.",
                            catalystTag = "OVERSOLD BOUNCE",
                            volumeRatio = volRatio,
                            rsi14 = rsi
                        )
                    )
                }

                if (asset.symbol in listOf("BRK-B", "COST", "JPM", "WMT", "SPY", "GLD", "V", "UNH", "BTC")) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.DEFENSIVE_VALUE,
                            targetGainPct = 5.2,
                            stopLossPct = 1.8,
                            rewardToRisk = 2.7,
                            winProbabilityPct = 76,
                            potentialScorePct = 80,
                            rationale = "Defensive anchor with pristine balance sheet and resilient cash flow.",
                            catalystTag = "FORTRESS MOAT",
                            volumeRatio = volRatio,
                            rsi14 = rsi
                        )
                    )
                }

                list.add(
                    TradeDiscoverySetup(
                        symbol = asset.symbol,
                        name = asset.name,
                        category = if (isCrypto) "CRYPTO" else "STOCK",
                        priceUsd = px,
                        change24hPct = chg,
                        archetype = TradeArchetype.FRACTIONAL,
                        targetGainPct = 7.0,
                        stopLossPct = 2.2,
                        rewardToRisk = 3.1,
                        winProbabilityPct = 65,
                        potentialScorePct = 76,
                        rationale = "Fractional share available: invest any custom dollar amount ($10-$25+).",
                        catalystTag = "FRACTIONAL SHARE",
                        volumeRatio = volRatio,
                        rsi14 = rsi
                    )
                )

                if (rsi >= 70.0 || chg >= 3.8) {
                    list.add(
                        TradeDiscoverySetup(
                            symbol = asset.symbol,
                            name = asset.name,
                            category = if (isCrypto) "CRYPTO" else "STOCK",
                            priceUsd = px,
                            change24hPct = chg,
                            archetype = TradeArchetype.SHORT_HEDGE,
                            targetGainPct = 5.5,
                            stopLossPct = 2.2,
                            rewardToRisk = 2.5,
                            winProbabilityPct = 60,
                            potentialScorePct = 70,
                            rationale = "Overextended technical setup; attractive for defensive portfolio hedging.",
                            catalystTag = "OVERBOUGHT HEDGE",
                            volumeRatio = volRatio,
                            rsi14 = rsi,
                            isFractionalAvailable = false
                        )
                    )
                }
            }
            list
        }
    }

    val filtered = remember(activeSetups, selectedArchetype, selectedMarket, searchQuery) {
        val q = searchQuery.trim().uppercase()
        activeSetups.filter { s ->
            val matchArch = selectedArchetype == TradeArchetype.ALL || s.archetype == selectedArchetype
            val matchMarket = when (selectedMarket) {
                "CRYPTO" -> s.category == "CRYPTO"
                "STOCK" -> s.category == "STOCK"
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                s.symbol.uppercase().contains(q) ||
                s.name.uppercase().contains(q) ||
                s.archetype.label.uppercase().contains(q) ||
                s.catalystTag.uppercase().contains(q)
            matchArch && matchMarket && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_trades_list"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        text = "DISCOVER TRADE OPPORTUNITIES (ALL TYPES)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Real-time AI scanner filtering setups across Swings, Scalps, Long Runners, Dips, Value, and Hedges.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CompactDeskInput(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = "Search by symbol, trade style, or catalyst",
                        modifier = Modifier.fillMaxWidth().testTag("discover_trades_search_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (mkt in listOf("ALL" to "All Markets", "CRYPTO" to "Crypto Only", "STOCK" to "Stocks & ETFs")) {
                            val selected = selectedMarket == mkt.first
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) SeafoamCyan else OceanBgCardAlt)
                                    .clickable { onSelectMarket(mkt.first) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = mkt.second,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color(0xFF04141C) else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text("SELECT TRADE ARCHETYPE / HORIZON:", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (arch in TradeArchetype.entries) {
                            val selected = selectedArchetype == arch
                            val archColor = when (arch) {
                                TradeArchetype.ALL -> SeafoamCyan
                                TradeArchetype.SWING -> IndigoPrimary
                                TradeArchetype.DAY_SCALP -> HoneyAmber
                                TradeArchetype.LONG_RUNNER -> EmeraldGreen
                                TradeArchetype.BREAKOUT -> SeafoamCyan
                                TradeArchetype.DIP_BUY -> EmeraldGreen
                                TradeArchetype.DEFENSIVE_VALUE -> HoneyAmber
                                TradeArchetype.FRACTIONAL -> IndigoPrimary
                                TradeArchetype.SHORT_HEDGE -> CoralRed
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) archColor else OceanBgCardAlt)
                                    .border(1.dp, if (selected) archColor else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onSelectArchetype(arch) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("archetype_pill_${arch.id.lowercase()}")
                            ) {
                                Text(
                                    text = arch.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) (if (archColor == SeafoamCyan || archColor == EmeraldGreen) Color(0xFF04141C) else Color.White) else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filtered.size} OPPORTUNITIES FOUND (${selectedArchetype.label.uppercase()})",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = selectedArchetype.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        items(filtered, key = { "${it.symbol}_${it.archetype.id}" }) { setup ->
            TradeDiscoveryCard(
                setup = setup,
                hasLiveQuote = SyncDiagnostics.isProviderQuote(quotesMap[setup.symbol]),
                onBuy = { onBuy(setup.symbol) },
                onAskAi = { onAskAi(setup.symbol) },
                onOpenDetail = { onOpenDetail(setup.symbol) },
                onAddSymbol = { onAddSymbol(setup.symbol) }
            )
        }
    }
}

@Composable
private fun TradeDiscoveryCard(
    setup: TradeDiscoverySetup,
    hasLiveQuote: Boolean,
    onBuy: () -> Unit,
    onAskAi: () -> Unit,
    onOpenDetail: () -> Unit,
    onAddSymbol: () -> Unit
) {
    val archColor = when (setup.archetype) {
        TradeArchetype.ALL -> SeafoamCyan
        TradeArchetype.SWING -> IndigoPrimary
        TradeArchetype.DAY_SCALP -> HoneyAmber
        TradeArchetype.LONG_RUNNER -> EmeraldGreen
        TradeArchetype.BREAKOUT -> SeafoamCyan
        TradeArchetype.DIP_BUY -> EmeraldGreen
        TradeArchetype.DEFENSIVE_VALUE -> HoneyAmber
        TradeArchetype.FRACTIONAL -> IndigoPrimary
        TradeArchetype.SHORT_HEDGE -> CoralRed
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
            .clickable { onOpenDetail() }
            .testTag("trade_discovery_card_${setup.symbol}_${setup.archetype.id.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    AssetLogoIcon(symbol = setup.symbol, size = 32.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = setup.symbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(OceanBgCardAlt)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = setup.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = setup.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(archColor.copy(alpha = 0.22f))
                        .border(1.dp, archColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "[${setup.archetype.shortBadge}]",
                        style = MaterialTheme.typography.labelSmall,
                        color = archColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(OceanBgInput)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (hasLiveQuote) FormatUtils.formatPriceUsd(setup.priceUsd) else "NO LIVE QUOTE",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (hasLiveQuote) SnowTextPrimary else HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hasLiveQuote) "${"%+.2f".format(Locale.US, setup.change24hPct)}% (24h)" else "SIMULATED / NOT LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            !hasLiveQuote -> HoneyAmber
                            setup.change24hPct >= 0.0 -> EmeraldGreen
                            else -> CoralRed
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TARGET / STOP", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Text(
                        text = "+${"%.1f".format(Locale.US, setup.targetGainPct)}% / -${"%.1f".format(Locale.US, setup.stopLossPct)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("WIN PROB / R:R", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Text(
                        text = "${setup.winProbabilityPct}% • ${"%.1f".format(Locale.US, setup.rewardToRisk)}x R:R",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "• ${setup.rationale}",
                style = MaterialTheme.typography.bodySmall,
                color = SnowTextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DeskActionButton(
                    label = "BUY + TRAIL",
                    bgColor = EmeraldGreen,
                    textColor = Color(0xFF04141C),
                    onClick = onBuy,
                    modifier = Modifier.weight(1.2f).testTag("trade_discovery_buy_${setup.symbol}")
                )
                DeskActionButton(
                    label = "ASK AI",
                    bgColor = SeafoamCyan,
                    textColor = Color(0xFF04141C),
                    onClick = onAskAi,
                    modifier = Modifier.weight(0.9f).testTag("trade_discovery_ask_ai_${setup.symbol}")
                )
                DeskActionButton(
                    label = "DETAILS",
                    bgColor = IndigoPrimary,
                    textColor = Color.White,
                    onClick = onOpenDetail,
                    modifier = Modifier.weight(0.9f).testTag("trade_discovery_detail_${setup.symbol}")
                )
                DeskActionButton(
                    label = "+ WATCH",
                    bgColor = OceanBgCardAlt,
                    textColor = SeafoamCyan,
                    onClick = onAddSymbol,
                    modifier = Modifier.weight(0.9f).testTag("trade_discovery_watch_${setup.symbol}")
                )
            }
        }
    }
}

