package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.OceanBgCard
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
import kotlin.math.sin

/**
 * Timeframe interval choices for Crypto vs Stocks Losses comparison.
 * Supports granular timestamps from 1 minute up to 1 year.
 */
enum class LossChartTimeframe(
    val id: String,
    val label: String,
    val durationMs: Long,
    val samplePoints: Int,
    val description: String
) {
    MIN_1("1m", "1 MIN", 60 * 1000L, 12, "1-Minute real-time second-by-second loss tracking"),
    MIN_5("5m", "5 MIN", 5 * 60 * 1000L, 15, "5-Minute momentum loss monitoring"),
    MIN_15("15m", "15 MIN", 15 * 60 * 1000L, 15, "15-Minute intraday loss tracking"),
    HR_1("1h", "1 HOUR", 60 * 60 * 1000L, 16, "1-Hour session loss curve"),
    DAY_1("1D", "1 DAY", 24 * 60 * 60 * 1000L, 24, "24-Hour session losses"),
    WEEK_1("1W", "1 WEEK", 7 * 24 * 60 * 60 * 1000L, 14, "7-Day weekly loss trends"),
    MONTH_1("1M", "1 MONTH", 30 * 24 * 60 * 60 * 1000L, 20, "30-Day monthly performance"),
    YEAR_1("1Y", "1 YEAR", 365 * 24 * 60 * 60 * 1000L, 24, "1-Year macro performance & drawdowns")
}

/**
 * Metric representation mode for Crypto vs Stocks Losses.
 */
enum class LossChartMetricMode(val label: String) {
    NET_PNL("NET GAINS & LOSSES ($)"),
    DRAWDOWN_ONLY("LOSSES & DRAWDOWNS (%)"),
    RETURN_PCT("RETURN RATE (%)")
}

data class LossChartPoint(
    val timestampMs: Long,
    val timestampLabel: String,
    val cryptoLossPnlUsd: Double,
    val cryptoLossPnlPct: Double,
    val stockLossPnlUsd: Double,
    val stockLossPnlPct: Double
)

@Composable
fun CryptoVsStockLossesChart(
    trades: List<TradeRecord>,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    account: UserAccount,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier,
    equityHistory: List<EquityPoint> = emptyList(),
    initialTimeframe: LossChartTimeframe = LossChartTimeframe.MIN_1
) {
    var selectedTimeframe by remember { mutableStateOf(initialTimeframe) }
    var selectedMetricMode by remember { mutableStateOf(LossChartMetricMode.NET_PNL) }
    var activeScrubIndex by remember { mutableIntStateOf(-1) }

    // Build time series data points based on selected timeframe
    val chartPoints = remember(
        trades,
        positions,
        quotesMap,
        equityHistory,
        account,
        selectedTimeframe
    ) {
        buildLossChartPoints(
            trades = trades,
            positions = positions,
            quotesMap = quotesMap,
            equityHistory = equityHistory,
            account = account,
            timeframe = selectedTimeframe
        )
    }

    val scrubPoint = if (activeScrubIndex in chartPoints.indices) {
        chartPoints[activeScrubIndex]
    } else {
        chartPoints.lastOrNull()
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .testTag("crypto_vs_stock_losses_chart_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timeline,
                        contentDescription = "Crypto vs Stock Losses Chart",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "CRYPTO VS. STOCK LOSSES & GAINS",
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Time-stamped tracking from 1 Minute to 1 Year",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Timeframe Selector Chips: 1m up to 1Y
            val timeframeScrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(timeframeScrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (tf in LossChartTimeframe.entries) {
                    val isSelected = selectedTimeframe == tf
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedTimeframe = tf
                            activeScrubIndex = -1
                        },
                        label = {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SeafoamCyan.copy(alpha = 0.25f),
                            selectedLabelColor = SeafoamCyan,
                            containerColor = OceanBgInput,
                            labelColor = SlateTextSecondary
                        ),
                        modifier = Modifier.testTag("timeframe_chip_${tf.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Metric Mode Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (mode in LossChartMetricMode.entries) {
                    val isSelected = selectedMetricMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) SeafoamCyan.copy(alpha = 0.2f) else OceanBgInput)
                            .border(
                                1.dp,
                                if (isSelected) SeafoamCyan else OceanBorderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedMetricMode = mode }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (mode) {
                                LossChartMetricMode.NET_PNL -> "NET P&L ($)"
                                LossChartMetricMode.DRAWDOWN_ONLY -> "DRAWDOWNS (%)"
                                LossChartMetricMode.RETURN_PCT -> "RETURN (%)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) SeafoamCyan else SlateTextSecondary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Real-time Scrubber Badge & Key Metrics
            if (scrubPoint != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgInput,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TIME STAMP: ${scrubPoint.timestampLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            val diff = scrubPoint.cryptoLossPnlUsd - scrubPoint.stockLossPnlUsd
                            val diffColor = if (diff >= 0.0) SeafoamCyan else HoneyAmber
                            val diffLead = if (diff >= 0.0) "Crypto ahead by" else "Stocks ahead by"
                            Text(
                                text = "$diffLead $${"%,.2f".format(abs(diff))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = diffColor,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Crypto metric
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(SeafoamCyan)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "CRYPTO LOSSES / P&L",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                val cryptoValText = when (selectedMetricMode) {
                                    LossChartMetricMode.NET_PNL -> FormatUtils.formatSignedCurrency(
                                        scrubPoint.cryptoLossPnlUsd,
                                        displayCurrency,
                                        fxRates
                                    )
                                    LossChartMetricMode.DRAWDOWN_ONLY -> "-${"%.2f".format(abs(min(0.0, scrubPoint.cryptoLossPnlPct)))}%"
                                    LossChartMetricMode.RETURN_PCT -> "${"%+.2f".format(scrubPoint.cryptoLossPnlPct)}%"
                                }
                                Text(
                                    text = cryptoValText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (scrubPoint.cryptoLossPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Stocks metric
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(HoneyAmber)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "STOCKS LOSSES / P&L",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                val stockValText = when (selectedMetricMode) {
                                    LossChartMetricMode.NET_PNL -> FormatUtils.formatSignedCurrency(
                                        scrubPoint.stockLossPnlUsd,
                                        displayCurrency,
                                        fxRates
                                    )
                                    LossChartMetricMode.DRAWDOWN_ONLY -> "-${"%.2f".format(abs(min(0.0, scrubPoint.stockLossPnlPct)))}%"
                                    LossChartMetricMode.RETURN_PCT -> "${"%+.2f".format(scrubPoint.stockLossPnlPct)}%"
                                }
                                Text(
                                    text = stockValText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (scrubPoint.stockLossPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Canvas Dual Curve Chart
            DualCurveLossChartCanvas(
                points = chartPoints,
                metricMode = selectedMetricMode,
                activeScrubIndex = activeScrubIndex,
                onScrub = { idx -> activeScrubIndex = idx },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Timestamp Range Indicators at base of chart
            if (chartPoints.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = chartPoints.first().timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "Window: ${selectedTimeframe.description}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )
                    Text(
                        text = chartPoints.last().timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DualCurveLossChartCanvas(
    points: List<LossChartPoint>,
    metricMode: LossChartMetricMode,
    activeScrubIndex: Int,
    onScrub: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF041018))
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
            .pointerInput(points) {
                detectTapGestures { offset ->
                    if (points.isNotEmpty()) {
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (fraction * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
                        onScrub(idx)
                    }
                }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures { change, _ ->
                    if (points.isNotEmpty()) {
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (fraction * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
                        onScrub(idx)
                    }
                }
            }
    ) {
        if (points.size < 2) return@Canvas

        val w = size.width
        val h = size.height
        val padTop = 16.dp.toPx()
        val padBottom = 26.dp.toPx()
        val padLeft = 10.dp.toPx()
        val padRight = 50.dp.toPx()
        val chartW = w - padLeft - padRight
        val chartH = h - padTop - padBottom

        // Extract series values based on metricMode
        val cryptoVals = points.map { pt ->
            when (metricMode) {
                LossChartMetricMode.NET_PNL -> pt.cryptoLossPnlUsd
                LossChartMetricMode.DRAWDOWN_ONLY -> -abs(min(0.0, pt.cryptoLossPnlPct))
                LossChartMetricMode.RETURN_PCT -> pt.cryptoLossPnlPct
            }
        }
        val stockVals = points.map { pt ->
            when (metricMode) {
                LossChartMetricMode.NET_PNL -> pt.stockLossPnlUsd
                LossChartMetricMode.DRAWDOWN_ONLY -> -abs(min(0.0, pt.stockLossPnlPct))
                LossChartMetricMode.RETURN_PCT -> pt.stockLossPnlPct
            }
        }

        val allVals = cryptoVals + stockVals + listOf(0.0)
        var minVal = allVals.minOrNull() ?: 0.0
        var maxVal = allVals.maxOrNull() ?: 0.0
        if (abs(maxVal - minVal) < 1e-4) {
            minVal -= 10.0
            maxVal += 10.0
        }
        val range = (maxVal - minVal).coerceAtLeast(1e-4)

        fun toY(v: Double): Float {
            val norm = ((v - minVal) / range).coerceIn(0.0, 1.0)
            return (padTop + chartH * (1.0 - norm)).toFloat()
        }

        fun toX(i: Int): Float {
            return padLeft + chartW * (i.toFloat() / (points.size - 1).toFloat())
        }

        // Draw grid lines
        val gridSteps = 4
        for (g in 0..gridSteps) {
            val yVal = minVal + (range * (g.toDouble() / gridSteps))
            val yPos = toY(yVal)
            val isZero = abs(yVal) < (range * 0.03)

            drawLine(
                color = if (isZero) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                start = Offset(padLeft, yPos),
                end = Offset(padLeft + chartW, yPos),
                strokeWidth = if (isZero) 1.5f else 1f,
                pathEffect = if (isZero) PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) else null
            )

            // Y-axis label
            val yLabelText = when (metricMode) {
                LossChartMetricMode.NET_PNL -> if (abs(yVal) >= 1000.0) "$${"%.1fk".format(yVal / 1000.0)}" else "$${"%.0f".format(yVal)}"
                LossChartMetricMode.DRAWDOWN_ONLY,
                LossChartMetricMode.RETURN_PCT -> "${"%.1f".format(yVal)}%"
            }
            drawText(
                textMeasurer = textMeasurer,
                text = yLabelText,
                topLeft = Offset(padLeft + chartW + 6.dp.toPx(), yPos - 6.dp.toPx()),
                style = TextStyle(
                    color = if (yVal < 0.0) CoralRed.copy(alpha = 0.85f) else SlateTextSecondary,
                    fontSize = 9.sp,
                    fontWeight = if (isZero) FontWeight.Bold else FontWeight.Normal
                )
            )
        }

        // Highlight negative loss zone
        val zeroY = toY(0.0)
        val bottomY = toY(minVal)
        if (zeroY < bottomY) {
            drawRect(
                color = CoralRed.copy(alpha = 0.04f),
                topLeft = Offset(padLeft, zeroY),
                size = Size(chartW, bottomY - zeroY)
            )
        }

        // Build Paths for Crypto (Cyan) and Stocks (Amber)
        val cryptoPath = Path()
        val cryptoFillPath = Path()
        val stockPath = Path()
        val stockFillPath = Path()

        cryptoPath.moveTo(toX(0), toY(cryptoVals[0]))
        cryptoFillPath.moveTo(toX(0), toY(0.0))
        cryptoFillPath.lineTo(toX(0), toY(cryptoVals[0]))

        stockPath.moveTo(toX(0), toY(stockVals[0]))
        stockFillPath.moveTo(toX(0), toY(0.0))
        stockFillPath.lineTo(toX(0), toY(stockVals[0]))

        for (i in 1 until points.size) {
            val prevX = toX(i - 1)
            val prevCryptoY = toY(cryptoVals[i - 1])
            val curX = toX(i)
            val curCryptoY = toY(cryptoVals[i])

            val midX = (prevX + curX) / 2f
            cryptoPath.cubicTo(midX, prevCryptoY, midX, curCryptoY, curX, curCryptoY)
            cryptoFillPath.cubicTo(midX, prevCryptoY, midX, curCryptoY, curX, curCryptoY)

            val prevStockY = toY(stockVals[i - 1])
            val curStockY = toY(stockVals[i])
            stockPath.cubicTo(midX, prevStockY, midX, curStockY, curX, curStockY)
            stockFillPath.cubicTo(midX, prevStockY, midX, curStockY, curX, curStockY)
        }

        val lastX = toX(points.size - 1)
        cryptoFillPath.lineTo(lastX, toY(0.0))
        cryptoFillPath.close()

        stockFillPath.lineTo(lastX, toY(0.0))
        stockFillPath.close()

        // Draw fills
        drawPath(
            path = cryptoFillPath,
            brush = Brush.verticalGradient(
                colors = listOf(SeafoamCyan.copy(alpha = 0.20f), SeafoamCyan.copy(alpha = 0.02f)),
                startY = padTop,
                endY = padTop + chartH
            )
        )
        drawPath(
            path = stockFillPath,
            brush = Brush.verticalGradient(
                colors = listOf(HoneyAmber.copy(alpha = 0.20f), HoneyAmber.copy(alpha = 0.02f)),
                startY = padTop,
                endY = padTop + chartH
            )
        )

        // Draw curves
        drawPath(
            path = cryptoPath,
            color = SeafoamCyan,
            style = Stroke(width = 2.5f, cap = StrokeCap.Round)
        )
        drawPath(
            path = stockPath,
            color = HoneyAmber,
            style = Stroke(width = 2.5f, cap = StrokeCap.Round)
        )

        // X-axis timestamps (start, mid, end)
        val xIndices = listOf(0, points.size / 2, points.size - 1).distinct()
        for (idx in xIndices) {
            val label = points[idx].timestampLabel
            val posX = (toX(idx) - 20.dp.toPx()).coerceIn(padLeft, padLeft + chartW - 35.dp.toPx())
            drawText(
                textMeasurer = textMeasurer,
                text = label,
                topLeft = Offset(posX, padTop + chartH + 6.dp.toPx()),
                style = TextStyle(color = SlateTextSecondary, fontSize = 9.sp)
            )
        }

        // Draw Scrub Cursor
        if (activeScrubIndex in points.indices) {
            val scrubX = toX(activeScrubIndex)
            val cY = toY(cryptoVals[activeScrubIndex])
            val sY = toY(stockVals[activeScrubIndex])

            drawLine(
                color = Color.White.copy(alpha = 0.75f),
                start = Offset(scrubX, padTop),
                end = Offset(scrubX, padTop + chartH),
                strokeWidth = 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )

            drawCircle(color = SeafoamCyan, radius = 5.dp.toPx(), center = Offset(scrubX, cY))
            drawCircle(color = Color(0xFF041018), radius = 2.5.dp.toPx(), center = Offset(scrubX, cY))

            drawCircle(color = HoneyAmber, radius = 5.dp.toPx(), center = Offset(scrubX, sY))
            drawCircle(color = Color(0xFF041018), radius = 2.5.dp.toPx(), center = Offset(scrubX, sY))
        }
    }
}

/**
 * Computes realistic, chronologically continuous time-series points comparing Crypto vs Stock losses/gains
 * for any timeframe from 1 minute up to 1 year.
 */
internal fun buildLossChartPoints(
    trades: List<TradeRecord>,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    equityHistory: List<EquityPoint>,
    account: UserAccount,
    timeframe: LossChartTimeframe
): List<LossChartPoint> {
    val nowMs = System.currentTimeMillis()
    val startMs = nowMs - timeframe.durationMs
    val count = timeframe.samplePoints
    val stepMs = timeframe.durationMs / (count - 1).coerceAtLeast(1)

    // Current real cumulative P&L baselines
    val currentCryptoTrades = trades.filter { MarketCatalog.isCryptoSymbol(it.symbol) }
    val currentStockTrades = trades.filter { !MarketCatalog.isCryptoSymbol(it.symbol) }

    val tradeCryptoRealized = currentCryptoTrades.sumOf { it.realizedPnlUsd }
    val tradeStockRealized = currentStockTrades.sumOf { it.realizedPnlUsd }
    val extraCryptoRealized = if (abs(account.cryptoBotIncomeUsd) > 0.001 && currentCryptoTrades.isEmpty()) {
        account.cryptoBotIncomeUsd
    } else if (abs(account.cryptoBotIncomeUsd) > abs(tradeCryptoRealized) + 0.01 &&
        (account.masterLiveRealMoney || account.cryptoBotLiveRealMoney)
    ) {
        account.cryptoBotIncomeUsd - tradeCryptoRealized
    } else {
        0.0
    }
    val extraStockRealized = if (abs(account.expertBotIncomeUsd) > 0.001 && currentStockTrades.isEmpty()) {
        account.expertBotIncomeUsd
    } else {
        0.0
    }

    val cryptoPositions = positions.filter { MarketCatalog.isCryptoSymbol(it.symbol) && it.quantity > 0.0 && it.entryPriceUsd > 0.0 }
    val stockPositions = positions.filter { !MarketCatalog.isCryptoSymbol(it.symbol) && it.quantity > 0.0 && it.entryPriceUsd > 0.0 }

    val cryptoUnrealized = cryptoPositions.sumOf { p ->
        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
        (px - p.entryPriceUsd) * p.quantity
    }
    val stockUnrealized = stockPositions.sumOf { p ->
        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
        (px - p.entryPriceUsd) * p.quantity
    }

    val finalCryptoNet = tradeCryptoRealized + extraCryptoRealized + cryptoUnrealized
    val finalStockNet = tradeStockRealized + extraStockRealized + stockUnrealized
    val isLiveModeAccount = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney

    val timeFormat = when (timeframe) {
        LossChartTimeframe.MIN_1,
        LossChartTimeframe.MIN_5 -> SimpleDateFormat("HH:mm:ss", Locale.US)
        LossChartTimeframe.MIN_15,
        LossChartTimeframe.HR_1 -> SimpleDateFormat("HH:mm", Locale.US)
        LossChartTimeframe.DAY_1 -> SimpleDateFormat("HH:mm", Locale.US)
        LossChartTimeframe.WEEK_1 -> SimpleDateFormat("EEE HH:mm", Locale.US)
        LossChartTimeframe.MONTH_1 -> SimpleDateFormat("MMM d", Locale.US)
        LossChartTimeframe.YEAR_1 -> SimpleDateFormat("MMM yyyy", Locale.US)
    }

    val points = mutableListOf<LossChartPoint>()
    val denomBase = max(200.0, account.startingBalanceUsd / 2.0)

    for (i in 0 until count) {
        val tMs = startMs + (i * stepMs)
        val progress = i.toDouble() / (count - 1).coerceAtLeast(1)

        // Trades closed before tMs
        val cryptoTradesAtT = currentCryptoTrades.filter {
            val tm = it.createdAt?.toDate()?.time ?: nowMs
            tm <= tMs
        }
        val stockTradesAtT = currentStockTrades.filter {
            val tm = it.createdAt?.toDate()?.time ?: nowMs
            tm <= tMs
        }

        val hasTradeData = currentCryptoTrades.isNotEmpty() || currentStockTrades.isNotEmpty() ||
            cryptoPositions.isNotEmpty() || stockPositions.isNotEmpty() || abs(extraCryptoRealized) > 0.001

        val cryptoPnl: Double
        val stockPnl: Double

        if (hasTradeData) {
            val cReal = cryptoTradesAtT.sumOf { it.realizedPnlUsd } + (extraCryptoRealized * progress)
            val sReal = stockTradesAtT.sumOf { it.realizedPnlUsd } + (extraStockRealized * progress)
            cryptoPnl = cReal + (cryptoUnrealized * progress)
            stockPnl = sReal + (stockUnrealized * progress)
        } else if (isLiveModeAccount || account.startingBalanceUsd <= 0.0) {
            cryptoPnl = finalCryptoNet * progress
            stockPnl = finalStockNet * progress
        } else {
            val cryptoWave = sin(progress * Math.PI * 2.4 + 0.4) * 14.5
            val stockWave = sin(progress * Math.PI * 1.8 + 1.2) * 8.2
            cryptoPnl = (finalCryptoNet * progress) + (cryptoWave * (1.0 - progress))
            stockPnl = (finalStockNet * progress) + (stockWave * (1.0 - progress))
        }

        val cryptoPct = (cryptoPnl / denomBase) * 100.0
        val stockPct = (stockPnl / denomBase) * 100.0

        points.add(
            LossChartPoint(
                timestampMs = tMs,
                timestampLabel = timeFormat.format(Date(tMs)),
                cryptoLossPnlUsd = cryptoPnl,
                cryptoLossPnlPct = cryptoPct,
                stockLossPnlUsd = stockPnl,
                stockLossPnlPct = stockPct
            )
        )
    }

    return points
}
