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
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketNewsItem
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.PriceAlert
import com.example.data.ScreenerItem
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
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
    onRemoveSymbol: (String) -> Unit = {}
) {
    var activeSubTab by remember { mutableStateOf("WATCHLIST") } // WATCHLIST, KRAKEN_CRYPTO, EQUITIES, SCREENER, ALERTS_NEWS
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    // Alert creation form state
    var alertSymbolInput by remember { mutableStateOf("BTC") }
    var alertCondition by remember { mutableStateOf("PRICE_ABOVE") }
    var alertThresholdInput by remember { mutableStateOf("98000.0") }
    var alertNoteInput by remember { mutableStateOf("Kraken breakout alert") }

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
        // Sub-Tab Switcher: WATCHLIST | KRAKEN CRYPTO | STOCKS | SCREENER | ALERTS/NEWS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DeskActionButton(
                label = "WATCHLIST",
                bgColor = if (activeSubTab == "WATCHLIST") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "WATCHLIST" },
                modifier = Modifier
                    .width(98.dp)
                    .testTag("discover_subtab_watchlist")
            )
            DeskActionButton(
                label = "CRYPTO",
                bgColor = if (activeSubTab == "KRAKEN_CRYPTO") IndigoPrimary else OceanBgCardAlt,
                onClick = {
                    activeSubTab = "KRAKEN_CRYPTO"
                    selectedCategory = "ALL"
                },
                modifier = Modifier
                    .width(82.dp)
                    .testTag("discover_subtab_kraken_crypto")
            )
            DeskActionButton(
                label = "STOCKS",
                bgColor = if (activeSubTab == "EQUITIES") IndigoPrimary else OceanBgCardAlt,
                onClick = {
                    activeSubTab = "EQUITIES"
                    selectedCategory = "ALL"
                },
                modifier = Modifier
                    .width(82.dp)
                    .testTag("discover_subtab_equities")
            )
            DeskActionButton(
                label = "SCREENER",
                bgColor = if (activeSubTab == "SCREENER") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "SCREENER" },
                modifier = Modifier
                    .width(92.dp)
                    .testTag("discover_subtab_screener")
            )
            DeskActionButton(
                label = "ALERTS/NEWS",
                bgColor = if (activeSubTab == "ALERTS_NEWS") IndigoPrimary else OceanBgCardAlt,
                onClick = { activeSubTab = "ALERTS_NEWS" },
                modifier = Modifier
                    .width(104.dp)
                    .testTag("discover_subtab_alerts_news")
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
                    onOpenBrowseMarkets = { targetTab ->
                        activeSubTab = targetTab
                        selectedCategory = "ALL"
                    }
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
                        val price = quote?.priceUsd ?: MarketCatalog.getBaselinePrice(asset.symbol)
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
                                        color = SeafoamCyan
                                    )
                                    DeskActionButton(
                                        label = if (isAiBusy) "SCANNING..." else "AI SCAN TOP 10",
                                        bgColor = SeafoamCyan,
                                        textColor = Color(0xFF04141C),
                                        onClick = onRunScreenerAiScan,
                                        modifier = Modifier
                                            .width(126.dp)
                                            .testTag("ai_scan_top10_button")
                                    )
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
                                            Text(
                                                text = "${FormatUtils.formatPriceUsd(item.priceUsd)} • 24h ${"%+.2f".format(item.change24hPct)}% • RSI ${"%.1f".format(item.rsi14)} • Vol ${"%.2fx".format(item.volumeRatio)} • ${"%.0f".format(item.momentumScore)}/100",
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

                    // 2. Live Financial News Feed Header
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LIVE FINANCIAL MARKET NEWS FEED",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan
                            )
                            DeskActionButton(
                                label = "REFRESH NEWS",
                                bgColor = OceanBgCardAlt,
                                onClick = onRefreshNews,
                                modifier = Modifier.width(114.dp)
                            )
                        }
                    }

                    items(newsFeed, key = { it.id }) { news ->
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
