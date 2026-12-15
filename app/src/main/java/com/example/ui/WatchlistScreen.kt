package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountAssetTotals
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import java.util.Locale
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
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

private enum class WatchlistSegment(val label: String) {
    ALL_SPLIT("ALL (SPLIT)"),
    CRYPTO("CRYPTO"),
    STOCKS("STOCKS & ETFS")
}

private enum class WatchlistSortOption(val label: String) {
    DEFAULT("DEFAULT"),
    CHANGE_PCT("% CHG"),
    PRICE("PRICE"),
    HELD_VALUE("HELD")
}

@Composable
fun WebullWatchlistScreen(
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    assetTotals: AccountAssetTotals,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    last1mSyncLabel: String,
    next1mRefreshSec: Int,
    onOpenStockWindow: (String) -> Unit,
    onAddSymbol: (String) -> Unit,
    onRemoveSymbol: (String) -> Unit,
    onOpenBrowseMarkets: (String) -> Unit = {},
    onBuySymbol: (String) -> Unit = {}
) {
    var segment by remember { mutableStateOf(WatchlistSegment.ALL_SPLIT) }
    var sortOption by remember { mutableStateOf(WatchlistSortOption.DEFAULT) }
    var quickTickerInput by remember { mutableStateOf("") }

    val buyFillsBySymbol = remember(trades) {
        trades
            .filter { it.action.equals("BUY", ignoreCase = true) && it.priceUsd > 0.0 }
            .groupBy({ it.symbol }, { it.priceUsd })
    }

    val sortedAllPositions = remember(positions, quotesMap, sortOption) {
        when (sortOption) {
            WatchlistSortOption.DEFAULT -> positions
            WatchlistSortOption.CHANGE_PCT -> positions.sortedByDescending { pos ->
                quotesMap[pos.symbol]?.change24hPct ?: 0.0
            }
            WatchlistSortOption.PRICE -> positions.sortedByDescending { pos ->
                quotesMap[pos.symbol]?.priceUsd ?: MarketCatalog.getBaselinePrice(pos.symbol)
            }
            WatchlistSortOption.HELD_VALUE -> positions.sortedByDescending { pos ->
                val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                pos.quantity * px
            }
        }
    }

    val cryptoWatchlist = remember(sortedAllPositions) {
        sortedAllPositions.filter { MarketCatalog.isCryptoSymbol(it.symbol) }
    }
    val stockWatchlist = remember(sortedAllPositions) {
        sortedAllPositions.filter { !MarketCatalog.isCryptoSymbol(it.symbol) }
    }

    val existingSymbols = remember(positions) {
        positions.map { it.symbol.uppercase() }.toSet()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Webull-Style Watchlist Top Header & Quick Add Bar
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                    contentDescription = "Live Watchlist",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "WATCHLIST • LIVE 30S",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(EmeraldGreen.copy(alpha = 0.16f))
                                    .border(1.dp, EmeraldGreen.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "$last1mSyncLabel • ${next1mRefreshSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Split Crypto / Stocks Summary Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OceanBgCardAlt,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { segment = WatchlistSegment.CRYPTO }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(
                                        text = "CRYPTO (${cryptoWatchlist.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(assetTotals.cryptoTotalUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.cryptoNetGainPct)}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OceanBgCardAlt,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { segment = WatchlistSegment.STOCKS }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(
                                        text = "STOCKS & ETFS (${stockWatchlist.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = FormatUtils.formatCurrency(assetTotals.stockTotalUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.stockNetGainPct)}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Quick Add Symbol Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactDeskInput(
                                value = quickTickerInput,
                                onValueChange = { quickTickerInput = it.uppercase() },
                                label = "Add Ticker (BTC, NVDA, SPY...)",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("watchlist_add_input")
                            )
                            DeskActionButton(
                                label = "+WATCH",
                                bgColor = IndigoPrimary,
                                onClick = {
                                    val clean = quickTickerInput.trim().uppercase()
                                    if (clean.isNotEmpty()) {
                                        onAddSymbol(clean)
                                        quickTickerInput = ""
                                    }
                                },
                                modifier = Modifier
                                    .width(86.dp)
                                    .testTag("watchlist_add_button")
                            )
                        }

                        // Quick preset chips for tickers not yet in watchlist
                        val suggestions = listOf("BTC", "ETH", "SOL", "NVDA", "AAPL", "TSLA", "SPY", "QQQ")
                            .filter { it !in existingSymbols }
                        if (suggestions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Quick Add:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                for (sym in suggestions) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(OceanBgInput)
                                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                                            .clickable { onAddSymbol(sym) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("watchlist_quick_add_$sym")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Add $sym",
                                            tint = SeafoamCyan,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = sym,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Segmented Filter: ALL (SPLIT) | CRYPTO | STOCKS & ETFS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (seg in WatchlistSegment.entries) {
                                val selected = segment == seg
                                val countSuffix = when (seg) {
                                    WatchlistSegment.ALL_SPLIT -> ""
                                    WatchlistSegment.CRYPTO -> " (${cryptoWatchlist.size})"
                                    WatchlistSegment.STOCKS -> " (${stockWatchlist.size})"
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) IndigoPrimary else Color.Transparent)
                                        .clickable { segment = seg }
                                        .padding(vertical = 7.dp, horizontal = 4.dp)
                                        .testTag("watchlist_segment_${seg.name.lowercase()}")
                                ) {
                                    Text(
                                        text = "${seg.label}$countSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) SnowTextPrimary else SlateTextSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Sort Pills + Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (opt in WatchlistSortOption.entries) {
                                    val selected = sortOption == opt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) SeafoamCyan.copy(alpha = 0.22f) else OceanBgInput)
                                            .border(
                                                1.dp,
                                                if (selected) SeafoamCyan else OceanBorderSubtle,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable { sortOption = opt }
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                            .testTag("watchlist_sort_${opt.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) SeafoamCyan else SlateTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Amber line = Buy @",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 2. CRYPTO WATCHLIST SECTION (Shown in ALL_SPLIT or CRYPTO)
            if (segment == WatchlistSegment.ALL_SPLIT || segment == WatchlistSegment.CRYPTO) {
                item {
                    WebullSectionHeader(
                        title = "CRYPTO WATCHLIST",
                        subtitle = "Kraken 24/7 • ${cryptoWatchlist.size} pairs",
                        accentColor = SeafoamCyan,
                        onExploreClick = { onOpenBrowseMarkets("KRAKEN_CRYPTO") },
                        exploreLabel = "+ CRYPTO CATALOG"
                    )
                }

                if (cryptoWatchlist.isEmpty()) {
                    item {
                        WebullEmptyWatchlistCard(
                            message = "No crypto pairs in your watchlist yet.",
                            quickSymbols = listOf("BTC", "ETH", "SOL"),
                            onAddSymbol = onAddSymbol
                        )
                    }
                } else {
                    item {
                        WebullWatchlistTableHeader()
                    }
                    items(cryptoWatchlist, key = { "crypto_${it.symbol}" }) { pos ->
                        WebullWatchlistRow(
                            position = pos,
                            quote = quotesMap[pos.symbol],
                            buyFillPrices = buyFillsBySymbol[pos.symbol].orEmpty(),
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            onClick = { onOpenStockWindow(pos.symbol) },
                            onBuy = { onBuySymbol(pos.symbol) },
                            onRemove = { onRemoveSymbol(pos.symbol) }
                        )
                    }
                }
            }

            // 3. STOCKS & ETFS WATCHLIST SECTION (Shown in ALL_SPLIT or STOCKS)
            if (segment == WatchlistSegment.ALL_SPLIT || segment == WatchlistSegment.STOCKS) {
                item {
                    WebullSectionHeader(
                        title = "STOCKS & ETFS WATCHLIST",
                        subtitle = "NASDAQ / NYSE / ARCA • ${stockWatchlist.size} tickers",
                        accentColor = HoneyAmber,
                        onExploreClick = { onOpenBrowseMarkets("EQUITIES") },
                        exploreLabel = "+ STOCKS CATALOG"
                    )
                }

                if (stockWatchlist.isEmpty()) {
                    item {
                        WebullEmptyWatchlistCard(
                            message = "No stocks or ETFs in your watchlist yet.",
                            quickSymbols = listOf("NVDA", "AAPL", "SPY"),
                            onAddSymbol = onAddSymbol
                        )
                    }
                } else {
                    item {
                        WebullWatchlistTableHeader()
                    }
                    items(stockWatchlist, key = { "stock_${it.symbol}" }) { pos ->
                        WebullWatchlistRow(
                            position = pos,
                            quote = quotesMap[pos.symbol],
                            buyFillPrices = buyFillsBySymbol[pos.symbol].orEmpty(),
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            onClick = { onOpenStockWindow(pos.symbol) },
                            onBuy = { onBuySymbol(pos.symbol) },
                            onRemove = { onRemoveSymbol(pos.symbol) }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun WebullSectionHeader(
    title: String,
    subtitle: String,
    accentColor: Color,
    onExploreClick: () -> Unit,
    exploreLabel: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(OceanBgCard)
                .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                .clickable { onExploreClick() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Explore,
                contentDescription = exploreLabel,
                tint = accentColor,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = exploreLabel,
                style = MaterialTheme.typography.labelSmall,
                color = SnowTextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WebullWatchlistTableHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(OceanBgCardAlt)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "ASSET",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1.35f)
        )
        Text(
            text = "TREND (30S)",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(0.9f)
        )
        Text(
            text = "PRICE / 24H % • TRADE",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f)
        )
    }
}

@Composable
private fun WebullWatchlistRow(
    position: PortfolioPosition,
    quote: MarketQuoteSummary?,
    buyFillPrices: List<Double>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onClick: () -> Unit,
    onBuy: () -> Unit = {},
    onRemove: () -> Unit
) {
    val sym = position.symbol
    val priceUsd = quote?.priceUsd ?: position.entryPriceUsd.takeIf { it > 0.0 }
        ?: MarketCatalog.getBaselinePrice(sym)
    val chg24h = quote?.change24hPct ?: 0.0
    val isUp = chg24h >= 0.0
    val chgColor = if (isUp) EmeraldGreen else CoralRed
    val heldQty = position.quantity
    val entryPx = if (heldQty > 0.0) position.entryPriceUsd else 0.0
    val pnlPct = if (heldQty > 0.0 && entryPx > 0.0) ((priceUsd - entryPx) / entryPx) * 100.0 else 0.0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("watchlist_row_$sym")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Column: Logo + Symbol + Exchange + Held / Name
                Row(
                    modifier = Modifier.weight(1.35f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssetLogoIcon(symbol = sym, size = 30.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = sym,
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(sym))
                        }
                        if (heldQty > 0.0 && entryPx > 0.0) {
                            Text(
                                text = "Held ${FormatUtils.formatUnits(heldQty)} • Buy ${FormatUtils.formatPriceUsd(entryPx)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = HoneyAmber,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = position.name.ifBlank { MarketCatalog.findAsset(sym).name },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (quote != null && quote.volume24h > 0.0) {
                            Text(
                                text = "Vol ${FormatUtils.formatCompactVolume(quote.volume24h)} (${"%.1fx".format(Locale.US, quote.volumeRatio)})",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (quote.volumeRatio >= 1.4) SeafoamCyan else SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val hasLiveQuote = SyncDiagnostics.isProviderQuote(quote)
                // Middle Column: Compact Webull 1m Sparkline with Amber Buy-In Reference Line
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .padding(horizontal = 4.dp)
                ) {
                    MinuteSparklineChart(
                        symbol = sym,
                        minuteSeries = quote?.minuteSeries.orEmpty(),
                        currentPriceUsd = priceUsd,
                        marketOpen = if (hasLiveQuote) quote!!.marketOpen else false,
                        sourceName = SyncDiagnostics.displaySourceLabel(quote),
                        entryPriceUsd = entryPx,
                        buyFillPrices = buyFillPrices,
                        candles1m = quote?.candles1m.orEmpty(),
                        compactMode = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Right Column: Live Price + Webull % Chg Pill + Quick Remove
                Row(
                    modifier = Modifier.weight(1.1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (hasLiveQuote) FormatUtils.formatPriceUsd(priceUsd) else "NO LIVE QUOTE",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hasLiveQuote) SnowTextPrimary else HoneyAmber,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (hasLiveQuote) chgColor else HoneyAmber.copy(alpha = 0.25f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (hasLiveQuote) "%+.2f%%".format(chg24h) else "SIM / NOT LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = if (hasLiveQuote) Color(0xFF04141C) else HoneyAmber,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        if (heldQty > 0.0 && entryPx > 0.0) {
                            if (hasLiveQuote) {
                                val heldVal = heldQty * priceUsd
                                Text(
                                    text = "${FormatUtils.formatCurrency(heldVal, displayCurrency, fxRates)} (${"%+.1f".format(pnlPct)}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = if (pnlPct >= 0.0) EmeraldGreen else CoralRed,
                                    maxLines = 1
                                )
                            } else {
                                Text(
                                    text = "Held ${FormatUtils.formatUnits(heldQty)} • Awaiting Live",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = HoneyAmber,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(EmeraldGreen)
                            .clickable { onBuy() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("watchlist_buy_$sym")
                    ) {
                        Text(
                            text = "BUY",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color(0xFF04141C),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("watchlist_remove_$sym")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove $sym from watchlist",
                            tint = SlateTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = OceanBorderSubtle.copy(alpha = 0.25f), thickness = 0.5.dp)
        }
    }
}

@Composable
private fun WebullEmptyWatchlistCard(
    message: String,
    quickSymbols: List<String>,
    onAddSymbol: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateTextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (sym in quickSymbols) {
                    DeskActionButton(
                        label = "+$sym",
                        bgColor = IndigoPrimary,
                        onClick = { onAddSymbol(sym) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
