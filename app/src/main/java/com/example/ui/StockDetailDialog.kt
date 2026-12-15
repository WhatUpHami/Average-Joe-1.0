package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DeepLearningTelemetry
import com.example.data.FormatUtils
import com.example.data.KrakenExchangeClient
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.OhlcvCandle
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun StockDetailWindowDialog(
    symbol: String,
    quote: MarketQuoteSummary?,
    position: PortfolioPosition?,
    dlTelemetry: DeepLearningTelemetry?,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    nextRefreshSec: Int,
    onDismiss: () -> Unit,
    onBuyQuick: (usdAmount: Double) -> Unit,
    onBuyUnits: (units: Double) -> Unit,
    onSellUnits: (units: Double) -> Unit,
    onAddWatchlist: () -> Unit,
    onAskAi: () -> Unit,
    limitOrders: List<LimitOrder> = emptyList(),
    buyFillPrices: List<Double> = emptyList(),
    onPlaceLimitOrder: ((
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        usdAmount: Double?,
        units: Double?,
        sellAll: Boolean
    ) -> Unit)? = null,
    onSellPercentage: ((percent: Double) -> Unit)? = null,
    onSetTargetGain: ((pct: Double) -> Unit)? = null,
    onArmTrailingStop: ((Double) -> Unit)? = null,
    onDisarmTrailingStop: (() -> Unit)? = null,
    onToggleUserManualOnly: (() -> Unit)? = null,
    onToggleAiBotWatchlist: (() -> Unit)? = null,
    feePercent: Double = 0.0
) {
    val asset = remember(symbol) { MarketCatalog.findAsset(symbol) }
    val hasLiveQuote = SyncDiagnostics.isProviderQuote(quote)
    val provenanceLabel = SyncDiagnostics.displaySourceLabel(quote)
    val livePrice = quote?.priceUsd ?: position?.entryPriceUsd?.takeIf { it > 0.0 }
        ?: MarketCatalog.getBaselinePrice(symbol)
    val prevClose = quote?.prevCloseUsd?.takeIf { it > 0.0 } ?: livePrice
    val dayChangePct = quote?.change24hPct ?: 0.0
    val postPrice = quote?.postMarketPriceUsd
    val postChgPct = quote?.postMarketChangePct ?: 0.0
    val sessionLabel = quote?.extendedSessionLabel ?: "Post-Market"
    val entryPriceUsd = if ((position?.quantity ?: 0.0) > 0.0) (position?.entryPriceUsd ?: 0.0) else 0.0
    val textMeasurer = rememberTextMeasurer()

    var activeSubpageTab by remember { mutableIntStateOf(0) } // 0 = Chart & AI, 1 = Buy & Sell Desk
    var chartMode by remember { mutableIntStateOf(0) }
    var intervalMinutes by remember(symbol) { mutableIntStateOf(1) }
    var useCandles by remember(symbol) { mutableStateOf(true) }
    var showRsiOverlay by remember(symbol) { mutableStateOf(true) }
    var showVolumePanel by remember(symbol) { mutableStateOf(false) }
    var scrubIdx by remember { mutableStateOf<Int?>(null) }
    var selectedFracStr by remember { mutableStateOf("0.25") }
    var customBuyCashInput by remember { mutableStateOf("50") }
    var sellPercentInput by remember { mutableStateOf("50") }
    var trailingPctInput by remember(position?.trailingPct) {
        val initial = if ((position?.trailingPct ?: 0.0) > 0.0) "%.1f".format(position?.trailingPct ?: 0.0) else "2.0"
        mutableStateOf(initial)
    }
    var targetGainInput by remember(position?.targetGainPct) {
        val initial = if ((position?.targetGainPct ?: 0.0) > 0.0) {
            "%.1f".format(position?.targetGainPct ?: 0.0)
        } else "10.0"
        mutableStateOf(initial)
    }
    var showTargetOrderPanel by remember { mutableStateOf(false) }
    var targetSide by remember { mutableStateOf("BUY") }
    var targetPriceInput by remember(symbol) {
        mutableStateOf(formatEditablePrice(livePrice * 0.97))
    }
    var targetUsdInput by remember { mutableStateOf("100") }

    val fullOneMinCandles = remember(quote, livePrice) {
        buildRenderCandles(
            candles1m = quote?.candles1m.orEmpty(),
            oneMinBars = quote?.oneMinBars.orEmpty(),
            fallbackPriceUsd = livePrice
        )
    }

    val liveZoom1mCandles = remember(fullOneMinCandles) {
        fullOneMinCandles.takeLast(60)
    }

    val postAndFullDay1mCandles = remember(fullOneMinCandles, postPrice) {
        val base = fullOneMinCandles.toMutableList()
        if (postPrice != null && postPrice > 0.0 && base.isNotEmpty()) {
            val prevC = base.last()
            val openPx = prevC.close
            base.add(
                OhlcvCandle(
                    timestampSec = prevC.timestampSec + 60L,
                    open = openPx,
                    high = max(openPx, postPrice),
                    low = min(openPx, postPrice),
                    close = postPrice,
                    volume = prevC.volume
                )
            )
        }
        base
    }

    val symActiveLimits = remember(limitOrders, symbol) {
        limitOrders.filter { it.symbol == symbol && it.status == "ACTIVE" && it.targetPriceUsd > 0.0 }
    }

    val baseWindow1mCandles = if (chartMode == 0) liveZoom1mCandles else postAndFullDay1mCandles
    val activeCandles = remember(baseWindow1mCandles, intervalMinutes) {
        if (intervalMinutes == 5) {
            RsiTechnicalCalculator.resampleCandles(baseWindow1mCandles, 5)
        } else {
            baseWindow1mCandles
        }
    }
    val activeRsiSeries = remember(activeCandles, showRsiOverlay) {
        if (!showRsiOverlay) emptyList()
        else RsiTechnicalCalculator.computeRsiSeries(activeCandles.map { it.close }, period = 14)
    }
    val safeScrub = scrubIdx?.coerceIn(0, max(0, activeCandles.size - 1))
    val activeCandle = if (safeScrub != null) activeCandles[safeScrub] else activeCandles.last()
    val firstVal = activeCandles.first().close

    val minVal = remember(activeCandles, prevClose, entryPriceUsd, buyFillPrices, symActiveLimits, useCandles) {
        val candleMin = if (useCandles) activeCandles.minOf { it.low } else activeCandles.minOf { it.close }
        var low = min(candleMin, prevClose)
        if (entryPriceUsd > 0.0) low = min(low, entryPriceUsd)
        for (fp in buyFillPrices) if (fp > 0.0) low = min(low, fp)
        for (ord in symActiveLimits) low = min(low, ord.targetPriceUsd)
        low
    }
    val maxVal = remember(activeCandles, prevClose, entryPriceUsd, buyFillPrices, symActiveLimits, useCandles) {
        val candleMax = if (useCandles) activeCandles.maxOf { it.high } else activeCandles.maxOf { it.close }
        var high = max(candleMax, prevClose)
        if (entryPriceUsd > 0.0) high = max(high, entryPriceUsd)
        for (fp in buyFillPrices) if (fp > 0.0) high = max(high, fp)
        for (ord in symActiveLimits) high = max(high, ord.targetPriceUsd)
        high
    }
    val span = max(maxVal - minVal, max(livePrice * 0.001, 1e-6))

    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .border(1.5.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                .testTag("stock_detail_window_$symbol")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                // Header: Symbol + Name + Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssetLogoIcon(symbol = symbol, size = 38.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = symbol,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                ExchangeTagPill(exchange = asset.exchange)
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background((if (hasLiveQuote) EmeraldGreen else HoneyAmber).copy(alpha = 0.18f))
                                        .border(1.dp, (if (hasLiveQuote) EmeraldGreen else HoneyAmber).copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (hasLiveQuote) "LIVE 1M • ${nextRefreshSec}s" else "$provenanceLabel • ${nextRefreshSec}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasLiveQuote) EmeraldGreen else HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = "${asset.name} • ${asset.category} • $provenanceLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_stock_detail_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Stock Window",
                            tint = SnowTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1. Noticeable Shares Owned Card (Immediately reveals exact share count or 0)
                val heldShares = position?.quantity ?: 0.0
                val isHoldingShares = heldShares > 0.000001
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isHoldingShares) EmeraldGreen.copy(alpha = 0.16f) else OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (isHoldingShares) EmeraldGreen.copy(alpha = 0.8f) else OceanBorderSubtle,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .testTag("stock_detail_shares_owned_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val unitWord = if (MarketCatalog.isCryptoSymbol(symbol)) "UNITS" else "SHARES"
                            Text(
                                text = if (isHoldingShares) "YOU OWN: ${FormatUtils.formatUnits(heldShares)} $unitWord" else "YOU OWN: NONE (0 $unitWord)",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isHoldingShares) EmeraldGreen else SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            if (isHoldingShares) {
                                val curVal = heldShares * livePrice
                                val pnlUsd = (livePrice - entryPriceUsd) * heldShares
                                val pnlPct = if (entryPriceUsd > 0.0) ((livePrice - entryPriceUsd) / entryPriceUsd) * 100.0 else 0.0
                                Text(
                                    text = "Value: ${FormatUtils.formatCurrency(curVal, displayCurrency, fxRates)} • Avg Cost: ${FormatUtils.formatPriceUsd(entryPriceUsd)} • P/L: ${"%+.2f".format(pnlUsd)} (${"%+.1f".format(pnlPct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pnlUsd >= 0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    text = "0 shares currently held • Switch to Buy & Sell Desk to enter",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Subpage Tabs (Clean separation between Chart View and Dedicated Buy & Sell Desk)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (activeSubpageTab == 0) IndigoPrimary else OceanBgInput)
                            .clickable { activeSubpageTab = 0 }
                            .padding(vertical = 8.dp)
                            .testTag("stock_tab_chart_ai"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📊 LIVE CHART & AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activeSubpageTab == 0) SnowTextPrimary else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (activeSubpageTab == 1) IndigoPrimary else OceanBgInput)
                            .clickable { activeSubpageTab = 1 }
                            .padding(vertical = 8.dp)
                            .testTag("stock_tab_buy_sell_desk"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "⚡ BUY & SELL DESK",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activeSubpageTab == 1) SeafoamCyan else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (activeSubpageTab == 0) {
                    // Live Price vs Post / Past Reference Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Live Regular / Spot Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (hasLiveQuote) {
                                    "LIVE PRICE (${if (quote?.marketOpen != false) "ACTIVE" else "REGULAR"})"
                                } else {
                                    "$provenanceLabel PRICE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasLiveQuote) SeafoamCyan else HoneyAmber
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = FormatUtils.formatPriceUsd(livePrice),
                                style = MaterialTheme.typography.titleLarge,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%+.2f".format(dayChangePct)}% vs Prev Close (${FormatUtils.formatPriceUsd(prevClose)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dayChangePct >= 0.0) EmeraldGreen else CoralRed
                            )
                        }
                    }

                    // Post-Market / Extended / Past Session Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = sessionLabel.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            if (postPrice != null && postPrice > 0.0) {
                                Text(
                                    text = FormatUtils.formatPriceUsd(postPrice),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${"%+.2f".format(postChgPct)}% after-hours vs Close",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (postChgPct >= 0.0) EmeraldGreen else CoralRed
                                )
                            } else {
                                Text(
                                    text = FormatUtils.formatPriceUsd(prevClose),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "24/7 Past Open • H ${FormatUtils.formatPriceUsd(quote?.dayHighUsd ?: livePrice)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Market Volume, Bid/Ask Spread & VWAP Liquidity Strip
                val vol24h = quote?.volume24h?.takeIf { it > 0.0 }
                    ?: activeCandles.sumOf { it.volume }
                val volRatio = quote?.volumeRatio ?: 1.0
                val bidPx = quote?.bidPriceUsd?.takeIf { it > 0.0 } ?: livePrice
                val askPx = quote?.askPriceUsd?.takeIf { it > 0.0 } ?: livePrice
                val spreadPct = quote?.spreadPct ?: 0.0
                val vwapPx = quote?.vwap24hUsd?.takeIf { it > 0.0 } ?: livePrice
                val turnover24h = quote?.turnover24hUsd?.takeIf { it > 0.0 } ?: (vol24h * vwapPx)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        .testTag("stock_detail_volume_spread_card")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MARKET VOLUME & LIQUIDITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "24H VWAP ${FormatUtils.formatPriceUsd(vwapPx)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "24H VOL (${"%.2fx".format(Locale.US, volRatio)} AVG)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = "${FormatUtils.formatCompactVolume(vol24h)} (\$${FormatUtils.formatCompactVolume(turnover24h)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "BID / ASK • SPREAD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = "${FormatUtils.formatPriceUsd(bidPx)} / ${FormatUtils.formatPriceUsd(askPx)} (${"%.2f%%".format(Locale.US, spreadPct)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (spreadPct > 0.5) HoneyAmber else EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Chart Container: Switch between LIVE 1M and FULL DAY + POST 1M
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(0.9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (chartMode == 0) IndigoPrimary else OceanBgCardAlt)
                                    .clickable {
                                        chartMode = 0
                                        scrubIdx = null
                                    }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_tab_live_1m"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when {
                                        !hasLiveQuote && intervalMinutes == 5 -> "SIM 5M"
                                        !hasLiveQuote -> "SIM 1M"
                                        intervalMinutes == 5 -> "LIVE 5M"
                                        else -> "LIVE 1M"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.6f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (intervalMinutes == 5) IndigoPrimary else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (intervalMinutes == 5) SeafoamCyan else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        intervalMinutes = if (intervalMinutes == 1) 5 else 1
                                        scrubIdx = null
                                    }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_chart_tf_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (intervalMinutes == 5) "5M" else "1M",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (chartMode == 1) IndigoPrimary else OceanBgCardAlt)
                                    .clickable {
                                        chartMode = 1
                                        scrubIdx = null
                                    }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_tab_post_past"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "FULL+EXT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.75f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (useCandles) EmeraldGreen else OceanBgCardAlt)
                                    .clickable { useCandles = !useCandles }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_chart_candle_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (useCandles) "CANDLE" else "LINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (useCandles) Color(0xFF04141C) else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.6f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (showRsiOverlay) Color(0xFF3E2468) else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (showRsiOverlay) Color(0xFFB388FF) else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { showRsiOverlay = !showRsiOverlay }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_chart_rsi_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showRsiOverlay) "RSI+" else "RSI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (showRsiOverlay) Color(0xFFE1C4FF) else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(0.6f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (showVolumePanel) IndigoSoft else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (showVolumePanel) SeafoamCyan else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { showVolumePanel = !showVolumePanel }
                                    .padding(vertical = 7.dp)
                                    .testTag("window_chart_vol_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showVolumePanel) "VOL+" else "VOL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (showVolumePanel) SeafoamCyan else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val ptChangePct = if (firstVal > 0.0) ((activeCandle.close - firstVal) / firstVal) * 100.0 else 0.0
                        val ptTimeLabel = if (activeCandle.timestampSec > 0L) timeFmt.format(Date(activeCandle.timestampSec * 1000L)) else "Now"
                        val lineColor = if (activeCandles.last().close >= firstVal) EmeraldGreen else CoralRed
                        val vsEntryPct = if (entryPriceUsd > 0.0) ((activeCandle.close - entryPriceUsd) / entryPriceUsd) * 100.0 else null
                        val tfLower = if (intervalMinutes == 5) "5m" else "1m"

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (safeScrub != null) {
                                    val entryNote = vsEntryPct?.let { " • ${"%+.2f".format(it)}% vs Buy" }.orEmpty()
                                    if (useCandles) {
                                        "[$ptTimeLabel] O ${FormatUtils.formatPriceUsd(activeCandle.open)} H ${FormatUtils.formatPriceUsd(activeCandle.high)} L ${FormatUtils.formatPriceUsd(activeCandle.low)} C ${FormatUtils.formatPriceUsd(activeCandle.close)}$entryNote"
                                    } else {
                                        "[$ptTimeLabel] ${FormatUtils.formatPriceUsd(activeCandle.close)} (${"%+.2f".format(ptChangePct)}%)$entryNote"
                                    }
                                } else {
                                    "${if (useCandles) "$tfLower Candles" else "$tfLower Line"} (${activeCandles.size} bars) • Drag crosshair"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (safeScrub != null) SeafoamCyan else lineColor,
                                modifier = Modifier.weight(1f)
                            )
                            if (safeScrub != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "RESET",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { scrubIdx = null }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .pointerInput(activeCandles.size, chartMode, useCandles) {
                                    detectTapGestures { offset ->
                                        val padX = 8.dp.toPx()
                                        val plotW = max(1f, size.width - padX * 2f)
                                        val rel = ((offset.x - padX) / plotW).coerceIn(0f, 1f)
                                        scrubIdx = (rel * max(0, activeCandles.size - 1)).roundToInt()
                                    }
                                }
                                .pointerInput(activeCandles.size, chartMode, useCandles) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            val padX = 8.dp.toPx()
                                            val plotW = max(1f, size.width - padX * 2f)
                                            val rel = ((offset.x - padX) / plotW).coerceIn(0f, 1f)
                                            scrubIdx = (rel * max(0, activeCandles.size - 1)).roundToInt()
                                        },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            val padX = 8.dp.toPx()
                                            val plotW = max(1f, size.width - padX * 2f)
                                            val rel = ((change.position.x - padX) / plotW).coerceIn(0f, 1f)
                                            scrubIndex@ run {
                                                scrubIdx = (rel * max(0, activeCandles.size - 1)).roundToInt()
                                            }
                                        }
                                    )
                                }
                                .testTag("stock_detail_chart_canvas")
                        ) {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f) return@Canvas

                            val padX = 8.dp.toPx()
                            val padY = 12.dp.toPx()
                            val plotW = max(1f, w - padX * 2f)
                            val plotH = max(1f, h - padY * 2f)

                            for (frac in listOf(0.25f, 0.5f, 0.75f)) {
                                val y = padY + plotH * frac
                                drawLine(
                                    color = OceanBorderSubtle.copy(alpha = 0.45f),
                                    start = Offset(padX, y),
                                    end = Offset(w - padX, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Previous Close subtle reference line
                            val prevNorm = ((prevClose - minVal) / span).toFloat().coerceIn(0f, 1f)
                            val prevY = padY + (1f - prevNorm) * plotH
                            drawLine(
                                color = SlateTextSecondary.copy(alpha = 0.55f),
                                start = Offset(padX, prevY),
                                end = Offset(w - padX, prevY),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )

                            // Recent Buy Fills lines (subtle mint)
                            for (fillPx in buyFillPrices.distinct().take(4)) {
                                if (fillPx > 0.0 && (entryPriceUsd <= 0.0 || abs(fillPx - entryPriceUsd) / max(1e-6, entryPriceUsd) > 0.002)) {
                                    drawHorizontalPriceBadgeLine(
                                        price = fillPx,
                                        minVal = minVal,
                                        span = span,
                                        padX = padX,
                                        padY = padY,
                                        plotW = plotW,
                                        plotH = plotH,
                                        lineColor = SeafoamCyan,
                                        labelText = "FILL ${FormatUtils.formatPriceUsd(fillPx)}",
                                        textMeasurer = textMeasurer,
                                        alignRight = false
                                    )
                                }
                            }

                            // Active Target Buy/Sell lines
                            for (ord in symActiveLimits.take(3)) {
                                val ordColor = if (ord.side == "BUY") EmeraldGreen else CoralRed
                                drawHorizontalPriceBadgeLine(
                                    price = ord.targetPriceUsd,
                                    minVal = minVal,
                                    span = span,
                                    padX = padX,
                                    padY = padY,
                                    plotW = plotW,
                                    plotH = plotH,
                                    lineColor = ordColor,
                                    labelText = "${ord.side} @ ${FormatUtils.formatPriceUsd(ord.targetPriceUsd)}",
                                    textMeasurer = textMeasurer,
                                    alignRight = false
                                )
                            }

                            if (useCandles) {
                                drawCandlesticks(
                                    candles = activeCandles,
                                    minVal = minVal,
                                    span = span,
                                    padX = padX,
                                    padY = padY,
                                    plotW = plotW,
                                    plotH = plotH,
                                    highlightIdx = safeScrub
                                )
                                if (safeScrub != null) {
                                    val stepX = plotW / max(1, activeCandles.size).toFloat()
                                    val cx = padX + (safeScrub + 0.5f) * stepX
                                    drawLine(
                                        color = SeafoamCyan.copy(alpha = 0.7f),
                                        start = Offset(cx, padY),
                                        end = Offset(cx, padY + plotH),
                                        strokeWidth = 1.2.dp.toPx()
                                    )
                                }
                            } else {
                                val coords = activeCandles.mapIndexed { idx, c ->
                                    val x = padX + (idx.toFloat() / max(1, activeCandles.size - 1).toFloat()) * plotW
                                    val norm = ((c.close - minVal) / span).toFloat().coerceIn(0f, 1f)
                                    val y = padY + (1f - norm) * plotH
                                    Offset(x, y)
                                }

                                if (coords.size >= 2) {
                                    val fill = Path().apply {
                                        moveTo(coords.first().x, padY + plotH)
                                        coords.forEach { lineTo(it.x, it.y) }
                                        lineTo(coords.last().x, padY + plotH)
                                        close()
                                    }
                                    drawPath(
                                        path = fill,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                                            startY = padY,
                                            endY = padY + plotH
                                        )
                                    )

                                    val stroke = Path().apply {
                                        moveTo(coords.first().x, coords.first().y)
                                        for (i in 1 until coords.size) {
                                            lineTo(coords[i].x, coords[i].y)
                                        }
                                    }
                                    drawPath(
                                        path = stroke,
                                        color = lineColor,
                                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                    )

                                    val hlIdx = safeScrub ?: (coords.size - 1)
                                    val pt = coords[hlIdx]
                                    if (safeScrub != null) {
                                        drawLine(
                                            color = SeafoamCyan.copy(alpha = 0.7f),
                                            start = Offset(pt.x, padY),
                                            end = Offset(pt.x, padY + plotH),
                                            strokeWidth = 1.2.dp.toPx()
                                        )
                                    }
                                    drawCircle(
                                        color = if (safeScrub != null) SeafoamCyan else lineColor,
                                        radius = 4.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }

                            if (showRsiOverlay && activeRsiSeries.size >= 2) {
                                drawRsiPriceCanvasOverlay(
                                    rsiValues = activeRsiSeries,
                                    padX = padX,
                                    padY = padY,
                                    plotW = plotW,
                                    plotH = plotH,
                                    useCandleCenters = useCandles
                                )
                            }

                            // Average Buy-In Entry Line drawn prominently on top
                            if (entryPriceUsd > 0.0) {
                                drawHorizontalPriceBadgeLine(
                                    price = entryPriceUsd,
                                    minVal = minVal,
                                    span = span,
                                    padX = padX,
                                    padY = padY,
                                    plotW = plotW,
                                    plotH = plotH,
                                    lineColor = HoneyAmber,
                                    labelText = "BOUGHT @ ${FormatUtils.formatPriceUsd(entryPriceUsd)}",
                                    textMeasurer = textMeasurer
                                )
                            }
                        }

                        if (showRsiOverlay && activeRsiSeries.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            RsiOscillatorSubPanel(
                                symbol = symbol,
                                rsiSeries = activeRsiSeries,
                                scrubIndex = safeScrub,
                                useCandleCenters = useCandles,
                                intervalLabel = if (intervalMinutes == 5) "5M" else "1M"
                            )
                        }

                        if (showVolumePanel && activeCandles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            VolumeHistogramSubPanel(
                                symbol = symbol,
                                candles = activeCandles,
                                scrubIndex = safeScrub
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Low ${FormatUtils.formatPriceUsd(minVal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = if (entryPriceUsd > 0.0) {
                                    "Buy Entry ${FormatUtils.formatPriceUsd(entryPriceUsd)}"
                                } else {
                                    "Prev Close ${FormatUtils.formatPriceUsd(prevClose)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = if (entryPriceUsd > 0.0) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = "High ${FormatUtils.formatPriceUsd(maxVal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }

                // Simplified Plain-English AI & Deep Learning Outlook Card
                Spacer(modifier = Modifier.height(10.dp))
                SimpleAssetAiOutlookCard(
                    symbol = symbol,
                    telemetry = dlTelemetry,
                    quote = quote,
                    position = position
                )

                Spacer(modifier = Modifier.height(12.dp))
                DeskActionButton(
                    label = "⚡ OPEN BUY & SELL DESK",
                    bgColor = SeafoamCyan,
                    textColor = Color(0xFF04141C),
                    onClick = { activeSubpageTab = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                )
            } else {
                // TAB 1: DEDICATED CLUTTER-FREE BUY & SELL DESK

                // 1. User-Owned Portfolio Guard Toggle (Untracked by AI)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "USER-OWNED PORTFOLIO (AI HANDS-OFF)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (position?.isUserManualOnly == true) EmeraldGreen else SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (position?.isUserManualOnly == true)
                                    "Protected: AI bots CANNOT trade or sell this holding (analyzed only)."
                                else
                                    "Standard: AI bots and auto-trading can manage positions on this asset.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        if (onToggleUserManualOnly != null) {
                            androidx.compose.material3.Switch(
                                checked = position?.isUserManualOnly ?: false,
                                onCheckedChange = { onToggleUserManualOnly() }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Watchlist Auto-Trade Toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI BOTS WATCHLIST AUTO-TRADE",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (position?.aiBotWatchlistEnabled == true)
                                    "Active: AI bots prioritize auto buying & selling setups on this asset."
                                else
                                    "Inactive: AI bots do not automatically target this symbol from watchlist.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        if (onToggleAiBotWatchlist != null) {
                            androidx.compose.material3.Switch(
                                checked = position?.aiBotWatchlistEnabled ?: false,
                                onCheckedChange = { onToggleAiBotWatchlist() }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3. Trailing Stops Desk Under Individual Stock
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (position?.trailingArmed == true) SeafoamCyan else OceanBorderSubtle,
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TRAILING STOPS DESK",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            val isArmed = position?.trailingArmed == true
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isArmed) SeafoamCyan.copy(alpha = 0.2f) else OceanBgCardAlt)
                                    .border(1.dp, if (isArmed) SeafoamCyan else SlateTextSecondary, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isArmed) "ARMED (-${"%.1f".format(position.trailingPct)}%)" else "UNARMED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isArmed) SeafoamCyan else SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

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
                            for (trailOpt in listOf("1.0", "1.5", "2.0", "3.0", "5.0")) {
                                val isSel = trailingPctInput == trailOpt
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSel) SeafoamCyan else OceanBgCardAlt)
                                        .clickable { trailingPctInput = trailOpt }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "-$trailOpt%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val effTrailPct = trailingPctInput.toDoubleOrNull() ?: 2.0
                        val trigPrice = livePrice * (1.0 - (effTrailPct / 100.0))
                        Text(
                            text = "Current Trigger Price: ${FormatUtils.formatPriceUsd(trigPrice)} (Ratchet up with new highs)",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DeskActionButton(
                                label = "ARM TRAILING STOP (-${trailingPctInput}%)",
                                bgColor = SeafoamCyan,
                                textColor = Color(0xFF04141C),
                                onClick = {
                                    val p = trailingPctInput.toDoubleOrNull() ?: 2.0
                                    onArmTrailingStop?.invoke(p)
                                },
                                modifier = Modifier.weight(1.5f)
                            )
                            if (position?.trailingArmed == true) {
                                DeskActionButton(
                                    label = "DISARM",
                                    bgColor = CoralRed.copy(alpha = 0.85f),
                                    onClick = { onDisarmTrailingStop?.invoke() },
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Fractional Share Selector Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frac Sh:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    for (frac in listOf("0.01", "0.1", "0.25", "0.5", "1")) {
                        val isSel = selectedFracStr == frac
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) SeafoamCyan else OceanBgCardAlt)
                                .clickable { selectedFracStr = frac }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$frac sh",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val chosenUnits = selectedFracStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.25
                // Quick Window Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    DeskActionButton(
                        label = "+WATCH",
                        bgColor = IndigoPrimary,
                        onClick = onAddWatchlist,
                        modifier = Modifier.weight(0.85f)
                    )
                    DeskActionButton(
                        label = "BUY $selectedFracStr",
                        bgColor = EmeraldGreen,
                        onClick = { onBuyUnits(chosenUnits) },
                        modifier = Modifier.weight(1f)
                    )
                    DeskActionButton(
                        label = "BUY \$100",
                        bgColor = EmeraldGreen.copy(alpha = 0.85f),
                        onClick = { onBuyQuick(100.0) },
                        modifier = Modifier.weight(0.9f)
                    )
                    DeskActionButton(
                        label = "SELL $selectedFracStr",
                        bgColor = CoralRed,
                        onClick = { onSellUnits(chosenUnits) },
                        modifier = Modifier.weight(1f)
                    )
                    DeskActionButton(
                        label = "AI",
                        bgColor = SeafoamCyan,
                        textColor = Color(0xFF04141C),
                        onClick = onAskAi,
                        modifier = Modifier.weight(0.65f)
                    )
                }

                if ((position?.targetGainPct ?: 0.0) > 0.0 && (position?.quantity ?: 0.0) > 0.0) {
                    val exitPx = if ((position?.targetGainTriggerUsd ?: 0.0) > 0.0) {
                        position?.targetGainTriggerUsd ?: 0.0
                    } else {
                        entryPriceUsd * (1.0 + (position?.targetGainPct ?: 0.0) / 100.0)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldGreen.copy(alpha = 0.14f))
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "🎯 TARGET GAIN ARMED: +${"%.2f".format(position?.targetGainPct ?: 0.0)}% • Target Exit ${FormatUtils.formatPriceUsd(exitPx)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (onSellPercentage != null && (position?.quantity ?: 0.0) > 0.0) {
                    val heldUnits = position?.quantity ?: 0.0
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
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
                                val previewUnits = heldUnits * (clampedPct / 100.0)
                                val previewUsd = previewUnits * livePrice
                                if (clampedPct > 0.0) {
                                    Text(
                                        text = "Sell ${FormatUtils.formatUnits(previewUnits)} sh (~${FormatUtils.formatCurrency(previewUsd, displayCurrency, fxRates)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CoralRed,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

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
                                for (pctOpt in listOf("25", "50", "75", "100")) {
                                    val isSel = sellPercentInput == pctOpt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) CoralRed else OceanBgCardAlt)
                                            .clickable { sellPercentInput = pctOpt }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("dialog_sell_pct_$pctOpt")
                                    ) {
                                        Text(
                                            text = "$pctOpt%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSel) Color.White else SnowTextPrimary,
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
                                            onSellPercentage(pct)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("dialog_execute_sell_pct")
                                )
                            }
                        }
                    }
                    val enteredSellPct = (sellPercentInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
                    val unitsToPreview = if (enteredSellPct > 0.0) {
                        heldUnits * (enteredSellPct / 100.0)
                    } else {
                        min(heldUnits, chosenUnits)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ExecutionEdgeNetProceedsCard(
                        symbol = symbol,
                        sellUnits = unitsToPreview,
                        livePriceUsd = livePrice,
                        quote = quote,
                        entryPriceUsd = entryPriceUsd,
                        feePercent = feePercent,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates
                    )
                } else if (heldShares > 0.0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExecutionEdgeNetProceedsCard(
                        symbol = symbol,
                        sellUnits = min(heldShares, chosenUnits),
                        livePriceUsd = livePrice,
                        quote = quote,
                        entryPriceUsd = entryPriceUsd,
                        feePercent = feePercent,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates
                    )
                }

                if (onSetTargetGain != null && (position?.quantity ?: 0.0) > 0.0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TARGET GAIN % SELL (TAKE-PROFIT):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                val enteredGain = targetGainInput.toDoubleOrNull() ?: 0.0
                                if (entryPriceUsd > 0.0 && enteredGain > 0.0) {
                                    val calcTrigger = entryPriceUsd * (1.0 + enteredGain / 100.0)
                                    Text(
                                        text = "Exit @ ${FormatUtils.formatPriceUsd(calcTrigger)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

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
                                for (gainOpt in listOf("5", "10", "15", "25", "50")) {
                                    val isSel = targetGainInput == gainOpt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) EmeraldGreen else OceanBgCardAlt)
                                            .clickable { targetGainInput = gainOpt }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("dialog_gain_preset_$gainOpt")
                                    ) {
                                        Text(
                                            text = "+$gainOpt%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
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
                                        .testTag("dialog_btn_set_gain")
                                )
                                if ((position?.targetGainPct ?: 0.0) > 0.0) {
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

                Spacer(modifier = Modifier.height(8.dp))
                WebullLevel2DepthWidget(currentPrice = livePrice)

                if (onPlaceLimitOrder != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val symActiveOrders = remember(limitOrders, symbol) {
                        limitOrders.filter { it.symbol == symbol && it.status == "ACTIVE" }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (showTargetOrderPanel || symActiveOrders.isNotEmpty()) SeafoamCyan.copy(alpha = 0.55f) else OceanBorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showTargetOrderPanel = !showTargetOrderPanel },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (symActiveOrders.isNotEmpty()) {
                                        "BUY / SELL AT TARGET PRICE (${symActiveOrders.size} ACTIVE)"
                                    } else {
                                        "BUY / SELL AT TARGET PRICE"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (showTargetOrderPanel) "HIDE" else "SET PRICE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (symActiveOrders.isNotEmpty() && !showTargetOrderPanel) {
                                Spacer(modifier = Modifier.height(4.dp))
                                for (ord in symActiveOrders.take(3)) {
                                    val arrow = if (ord.triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                                    Text(
                                        text = "• ${ord.side} @ $arrow ${FormatUtils.formatPriceUsd(ord.targetPriceUsd)} (${ord.note})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ord.side == "BUY") EmeraldGreen else CoralRed
                                    )
                                }
                            }

                            if (showTargetOrderPanel) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DeskActionButton(
                                        label = "AUTO BUY @ <=",
                                        bgColor = if (targetSide == "BUY") EmeraldGreen else OceanBgCardAlt,
                                        onClick = {
                                            targetSide = "BUY"
                                            targetPriceInput = formatEditablePrice(livePrice * 0.97)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeskActionButton(
                                        label = "AUTO SELL @ >=",
                                        bgColor = if (targetSide == "SELL") CoralRed else OceanBgCardAlt,
                                        onClick = {
                                            targetSide = "SELL"
                                            targetPriceInput = formatEditablePrice(livePrice * 1.05)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                val isCryptoBook = MarketCatalog.isCryptoSymbol(symbol)
                                val bookBid = quote?.bidPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCryptoBook) 0.9994 else 0.9996)
                                val bookAsk = quote?.askPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCryptoBook) 1.0006 else 1.0004)
                                val bookMid = ((bookBid + bookAsk) / 2.0).takeIf { it > 0.0 } ?: livePrice
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Book:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                    listOf(
                                        Triple("BID", bookBid, EmeraldGreen),
                                        Triple("MID", bookMid, SeafoamCyan),
                                        Triple("ASK", bookAsk, HoneyAmber)
                                    ).forEach { (snapLbl, snapPx, snapCol) ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(OceanBgCardAlt)
                                                .border(1.dp, snapCol.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                                .clickable {
                                                    targetPriceInput = formatEditablePrice(snapPx)
                                                }
                                                .padding(horizontal = 7.dp, vertical = 4.dp)
                                                .testTag("dialog_target_snap_${snapLbl.lowercase()}")
                                        ) {
                                            Text(
                                                text = snapLbl,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = snapCol,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(5.dp))

                                val offsets = if (targetSide == "BUY") listOf(-10.0, -5.0, -2.0, -1.0) else listOf(1.0, 2.0, 5.0, 10.0)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Preset:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                    for (pct in offsets) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(OceanBgCardAlt)
                                                .clickable {
                                                    targetPriceInput = formatEditablePrice(livePrice * (1.0 + pct / 100.0))
                                                }
                                                .padding(horizontal = 7.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "${"%+.0f".format(pct)}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pct >= 0) EmeraldGreen else HoneyAmber,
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
                                        value = targetPriceInput,
                                        onValueChange = { targetPriceInput = it },
                                        label = "Target $",
                                        isNumber = true,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    if (targetSide == "BUY") {
                                        CompactDeskInput(
                                            value = targetUsdInput,
                                            onValueChange = { targetUsdInput = it },
                                            label = "Buy USD $",
                                            isNumber = true,
                                            modifier = Modifier.weight(0.95f)
                                        )
                                    }
                                    val px = targetPriceInput.toDoubleOrNull() ?: 0.0
                                    DeskActionButton(
                                        label = if (targetSide == "BUY") "ARM BUY" else "ARM SELL ALL",
                                        bgColor = if (targetSide == "BUY") EmeraldGreen else CoralRed,
                                        onClick = {
                                            val cond = if (targetSide == "BUY") "AT_OR_BELOW" else "AT_OR_ABOVE"
                                            val usd = if (targetSide == "BUY") targetUsdInput.toDoubleOrNull() else null
                                            onPlaceLimitOrder(
                                                targetSide,
                                                cond,
                                                px,
                                                usd,
                                                null,
                                                targetSide == "SELL"
                                            )
                                            showTargetOrderPanel = false
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("dialog_arm_target_order_button")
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
fun WebullLevel2DepthWidget(
    currentPrice: Double
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgInput,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LEVEL 2 ORDER BOOK DEPTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "BIDS (54%) vs ASKS (46%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary,
                    fontSize = 9.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Bid Size", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, fontSize = 9.sp, modifier = Modifier.weight(1f))
                Text("Bid Px", style = MaterialTheme.typography.labelSmall, color = EmeraldGreen, fontSize = 9.sp, modifier = Modifier.weight(1.2f))
                Text("Ask Px", style = MaterialTheme.typography.labelSmall, color = CoralRed, fontSize = 9.sp, modifier = Modifier.weight(1.2f))
                Text("Ask Size", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, fontSize = 9.sp, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(4.dp))
            val bidOffsets = listOf(0.0005, 0.0012, 0.0020, 0.0035, 0.0050)
            val askOffsets = listOf(0.0006, 0.0014, 0.0022, 0.0038, 0.0055)
            val bidSizes = listOf(420, 850, 1200, 310, 640)
            val askSizes = listOf(380, 920, 710, 540, 480)
            for (idx in 0 until 5) {
                val bidPx = currentPrice * (1.0 - bidOffsets[idx])
                val askPx = currentPrice * (1.0 + askOffsets[idx])
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${bidSizes[idx]}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = FormatUtils.formatPriceUsd(bidPx),
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1.2f)
                    )
                    Text(
                        text = FormatUtils.formatPriceUsd(askPx),
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralRed,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1.2f)
                    )
                    Text(
                        text = "${askSizes[idx]}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutionEdgeNetProceedsCard(
    symbol: String,
    sellUnits: Double,
    livePriceUsd: Double,
    quote: MarketQuoteSummary?,
    entryPriceUsd: Double,
    feePercent: Double,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>
) {
    val cleanSym = MarketCatalog.cleanSymbol(symbol)
    val isCrypto = MarketCatalog.isCryptoSymbol(cleanSym)
    val bidPx = quote?.bidPriceUsd?.takeIf { it > 0.0 } ?: (livePriceUsd * if (isCrypto) 0.9994 else 0.9996)
    val askPx = quote?.askPriceUsd?.takeIf { it > 0.0 } ?: (livePriceUsd * if (isCrypto) 1.0006 else 1.0004)
    val midPx = ((bidPx + askPx) / 2.0).takeIf { it > 0.0 } ?: livePriceUsd
    val spreadBps = when {
        quote != null && quote.bidPriceUsd > 0.0 && quote.askPriceUsd > quote.bidPriceUsd ->
            ((quote.askPriceUsd - quote.bidPriceUsd) / ((quote.bidPriceUsd + quote.askPriceUsd) / 2.0)) * 10_000.0
        quote != null && quote.spreadPct > 0.0 -> quote.spreadPct * 100.0
        midPx > 0.0 -> ((askPx - bidPx) / midPx) * 10_000.0
        else -> 0.0
    }.coerceAtLeast(0.0)
    val spreadColor = when {
        spreadBps <= 15.0 -> EmeraldGreen
        spreadBps <= 45.0 -> HoneyAmber
        else -> CoralRed
    }
    val venueLabel = when {
        isCrypto -> "Kraken Spot"
        KrakenExchangeClient.supportsTokenizedEquity(cleanSym) -> "xStocks / Alpaca"
        else -> "Alpaca Equities"
    }
    val grossUsd = sellUnits.coerceAtLeast(0.0) * bidPx
    val feeUsd = grossUsd * (feePercent.coerceAtLeast(0.0) / 100.0)
    val halfSpreadUsd = grossUsd * (spreadBps / 20_000.0)
    val netProceedsUsd = (grossUsd - feeUsd).coerceAtLeast(0.0)
    val unrealizedPnlUsd = if (entryPriceUsd > 0.0) {
        ((bidPx - entryPriceUsd) * sellUnits.coerceAtLeast(0.0)) - feeUsd
    } else 0.0
    val pnlColor = if (unrealizedPnlUsd >= 0.0) EmeraldGreen else CoralRed

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgInput,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .testTag("execution_edge_net_proceeds_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EXECUTION EDGE & NET PROCEEDS ($cleanSym)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${"%.1f".format(Locale.US, spreadBps)} bps • $venueLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = spreadColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bid ${FormatUtils.formatPriceUsd(bidPx)} • Ask ${FormatUtils.formatPriceUsd(askPx)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "Slice: ${FormatUtils.formatUnits(sellUnits)} $cleanSym",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Est. Net Proceeds",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = FormatUtils.formatCurrency(netProceedsUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Fee + ½Spread",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = "-${FormatUtils.formatCurrency(feeUsd + halfSpreadUsd, displayCurrency, fxRates)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Est. Slice P&L",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = FormatUtils.formatSignedCurrency(unrealizedPnlUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.titleSmall,
                        color = pnlColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
