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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.OhlcvCandle
import com.example.data.SupportedCurrency
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoDark
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.OceanBgApp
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

/**
 * Normalizes true OHLCV candles if present, or safely derives 1m OHLCV candles from timestamped price pairs
 * so every live ticker always supports interactive candlestick + line modes.
 */
internal fun buildRenderCandles(
    candles1m: List<OhlcvCandle>,
    oneMinBars: List<Pair<Long, Double>>,
    fallbackPriceUsd: Double
): List<OhlcvCandle> {
    if (candles1m.size >= 2) {
        return candles1m
    }
    if (oneMinBars.size >= 2) {
        return oneMinBars.mapIndexed { idx, pair ->
            val prev = if (idx == 0) pair.second else oneMinBars[idx - 1].second
            val openPx = prev.coerceAtLeast(1e-6)
            val closePx = pair.second.coerceAtLeast(1e-6)
            val spread = abs(closePx - openPx) * 0.25 + (closePx * 0.0006)
            OhlcvCandle(
                timestampSec = pair.first,
                open = openPx,
                high = max(openPx, closePx) + spread,
                low = max(1e-6, min(openPx, closePx) - spread),
                close = closePx,
                volume = 1.0
            )
        }
    }
    val nowSec = System.currentTimeMillis() / 1000L
    val base = fallbackPriceUsd.coerceAtLeast(1e-6)
    return listOf(
        OhlcvCandle(nowSec - 60L, base * 0.9985, base * 1.0005, base * 0.9975, base * 0.999, 1.0),
        OhlcvCandle(nowSec, base * 0.999, base * 1.001, base * 0.998, base, 1.0)
    )
}

internal fun DrawScope.drawHorizontalPriceBadgeLine(
    price: Double,
    minVal: Double,
    span: Double,
    padX: Float,
    padY: Float,
    plotW: Float,
    plotH: Float,
    lineColor: Color,
    labelText: String,
    textMeasurer: TextMeasurer,
    dashed: Boolean = true,
    alignRight: Boolean = true
) {
    if (price <= 0.0 || span <= 0.0) return
    val norm = ((price - minVal) / span).toFloat().coerceIn(0f, 1f)
    val y = padY + (1f - norm) * plotH

    drawLine(
        color = lineColor.copy(alpha = 0.88f),
        start = Offset(padX, y),
        end = Offset(padX + plotW, y),
        strokeWidth = 1.35.dp.toPx(),
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f) else null
    )

    val layout = textMeasurer.measure(
        text = labelText,
        style = TextStyle(
            color = OceanBgApp,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    )
    val badgeW = layout.size.width + 10.dp.toPx()
    val badgeH = layout.size.height + 4.dp.toPx()
    val badgeX = if (alignRight) {
        (padX + plotW - badgeW - 2.dp.toPx()).coerceAtLeast(padX)
    } else {
        padX + 2.dp.toPx()
    }
    val badgeY = (y - badgeH / 2f).coerceIn(padY, padY + plotH - badgeH)

    drawRoundRect(
        color = lineColor,
        topLeft = Offset(badgeX, badgeY),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(badgeX + 5.dp.toPx(), badgeY + 2.dp.toPx())
    )
}

internal fun DrawScope.drawCandlesticks(
    candles: List<OhlcvCandle>,
    minVal: Double,
    span: Double,
    padX: Float,
    padY: Float,
    plotW: Float,
    plotH: Float,
    highlightIdx: Int? = null
) {
    val count = candles.size
    if (count == 0) return

    val stepX = plotW / max(1, count).toFloat()
    val bodyW = (stepX * 0.62f).coerceIn(2.2.dp.toPx(), 11.dp.toPx())
    val wickStroke = (bodyW * 0.24f).coerceIn(1.dp.toPx(), 2.dp.toPx())

    // Subtle volume bars along bottom 16% of plot when volumes exist
    val maxVol = candles.maxOfOrNull { it.volume }?.takeIf { it > 1.5 } ?: 0.0
    val volZoneH = plotH * 0.16f

    for (i in candles.indices) {
        val c = candles[i]
        val centerX = padX + (i + 0.5f) * stepX
        val isUp = c.close >= c.open
        val candleColor = if (isUp) EmeraldGreen else CoralRed

        if (maxVol > 0.0 && c.volume > 0.0) {
            val volH = ((c.volume / maxVol).toFloat().coerceIn(0.05f, 1f)) * volZoneH
            drawRect(
                color = candleColor.copy(alpha = 0.22f),
                topLeft = Offset(centerX - bodyW * 0.45f, padY + plotH - volH),
                size = Size(bodyW * 0.9f, volH)
            )
        }

        val highNorm = ((c.high - minVal) / span).toFloat().coerceIn(0f, 1f)
        val lowNorm = ((c.low - minVal) / span).toFloat().coerceIn(0f, 1f)
        val openNorm = ((c.open - minVal) / span).toFloat().coerceIn(0f, 1f)
        val closeNorm = ((c.close - minVal) / span).toFloat().coerceIn(0f, 1f)

        val yHigh = padY + (1f - highNorm) * plotH
        val yLow = padY + (1f - lowNorm) * plotH
        val yOpen = padY + (1f - openNorm) * plotH
        val yClose = padY + (1f - closeNorm) * plotH

        // Wick
        drawLine(
            color = if (highlightIdx == i) SeafoamCyan else candleColor,
            start = Offset(centerX, yHigh),
            end = Offset(centerX, yLow),
            strokeWidth = wickStroke,
            cap = StrokeCap.Round
        )

        // Body
        val topY = min(yOpen, yClose)
        val rawH = abs(yClose - yOpen)
        val bodyH = max(rawH, 1.8.dp.toPx())
        drawRoundRect(
            color = if (highlightIdx == i) SeafoamCyan else candleColor,
            topLeft = Offset(centerX - bodyW / 2f, topY),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
        )
    }
}

@Composable
fun PortfolioEquityChart(
    equityPoints: List<EquityPoint>,
    currentEquityUsd: Double,
    startingBalanceUsd: Double,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    val values = remember(equityPoints, currentEquityUsd, startingBalanceUsd) {
        val base = equityPoints.map { it.equityUsd }
        when {
            base.size >= 2 -> base
            startingBalanceUsd > 0.0 -> listOf(startingBalanceUsd, currentEquityUsd)
            else -> listOf(currentEquityUsd, currentEquityUsd)
        }
    }

    val firstVal = values.firstOrNull() ?: currentEquityUsd
    val lastVal = values.lastOrNull() ?: currentEquityUsd
    val isGain = lastVal >= firstVal
    val lineColor = if (isGain) EmeraldGreen else CoralRed
    val minVal = if (startingBalanceUsd > 0.0) min(values.minOrNull() ?: currentEquityUsd, startingBalanceUsd) else (values.minOrNull() ?: currentEquityUsd)
    val maxVal = if (startingBalanceUsd > 0.0) max(values.maxOrNull() ?: 1.0, startingBalanceUsd) else max(values.maxOrNull() ?: 1.0, currentEquityUsd)
    val span = max(maxVal - minVal, max(lastVal * 0.005, 1.0))
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(OceanBgInput)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PORTFOLIO EQUITY CURVE (${values.size} pts)",
                style = MaterialTheme.typography.labelMedium,
                color = SeafoamCyan
            )
            val deltaUsd = lastVal - firstVal
            val deltaPct = if (firstVal > 0.0) (deltaUsd / firstVal) * 100.0 else 0.0
            Text(
                text = "${FormatUtils.formatSignedCurrency(deltaUsd, displayCurrency, fxRates)} (${"%+.2f".format(deltaPct)}%)",
                style = MaterialTheme.typography.labelMedium,
                color = lineColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(114.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val padX = 8.dp.toPx()
            val padY = 10.dp.toPx()
            val plotW = max(1f, w - padX * 2f)
            val plotH = max(1f, h - padY * 2f)

            for (frac in listOf(0.2f, 0.5f, 0.8f)) {
                val y = padY + plotH * frac
                drawLine(
                    color = Color(0x336E689A),
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (startingBalanceUsd > 0.0) {
                drawHorizontalPriceBadgeLine(
                    price = startingBalanceUsd,
                    minVal = minVal,
                    span = span,
                    padX = padX,
                    padY = padY,
                    plotW = plotW,
                    plotH = plotH,
                    lineColor = HoneyAmber,
                    labelText = "START ${FormatUtils.formatCurrency(startingBalanceUsd, displayCurrency, fxRates)}",
                    textMeasurer = textMeasurer
                )
            }

            val pts = values.mapIndexed { idx, v ->
                val x = padX + (idx.toFloat() / max(1, values.size - 1).toFloat()) * plotW
                val normY = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                val y = padY + (1f - normY) * plotH
                Offset(x, y)
            }

            if (pts.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(pts.first().x, padY + plotH)
                    pts.forEach { lineTo(it.x, it.y) }
                    lineTo(pts.last().x, padY + plotH)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                        startY = padY,
                        endY = padY + plotH
                    )
                )

                val strokePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x, pts[i].y)
                    }
                }
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )

                val lastPt = pts.last()
                drawCircle(
                    color = lineColor.copy(alpha = 0.3f),
                    radius = 6.dp.toPx(),
                    center = lastPt
                )
                drawCircle(
                    color = lineColor,
                    radius = 3.2.dp.toPx(),
                    center = lastPt
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Low: ${FormatUtils.formatCurrency(minVal, displayCurrency, fxRates)}",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
            Text(
                text = "High: ${FormatUtils.formatCurrency(maxVal, displayCurrency, fxRates)}",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }
    }
}

@Composable
fun MinuteSparklineChart(
    symbol: String,
    minuteSeries: List<Double>,
    currentPriceUsd: Double,
    marketOpen: Boolean,
    sourceName: String,
    modifier: Modifier = Modifier,
    entryPriceUsd: Double = 0.0,
    buyFillPrices: List<Double> = emptyList(),
    candles1m: List<OhlcvCandle> = emptyList(),
    compactMode: Boolean = false
) {
    var intervalMinutes by remember(symbol) { mutableIntStateOf(1) }
    var showCandles by remember(symbol) { mutableStateOf(false) }
    var showRsiOverlay by remember(symbol) { mutableStateOf(true) }
    var showVolumePanel by remember(symbol) { mutableStateOf(false) }
    val textMeasurer = rememberTextMeasurer()

    val ptsList = remember(minuteSeries, currentPriceUsd) {
        if (minuteSeries.size >= 2) minuteSeries.takeLast(60)
        else listOf(currentPriceUsd * 0.998, currentPriceUsd)
    }
    val base1mCandles = remember(candles1m, ptsList, currentPriceUsd) {
        if (candles1m.size >= 2) {
            candles1m
        } else {
            val nowSec = System.currentTimeMillis() / 1000L
            val pairs = ptsList.mapIndexed { idx, p -> (nowSec - (ptsList.size - 1 - idx) * 60L) to p }
            buildRenderCandles(emptyList(), pairs, currentPriceUsd)
        }
    }
    val candleSlice = remember(base1mCandles, intervalMinutes) {
        val series = if (intervalMinutes == 5) {
            RsiTechnicalCalculator.resampleCandles(base1mCandles, 5)
        } else {
            base1mCandles
        }
        series.takeLast(36)
    }
    val displayLinePts = remember(candleSlice, ptsList, intervalMinutes) {
        if (intervalMinutes == 5) candleSlice.map { it.close } else ptsList
    }

    val firstPx = displayLinePts.firstOrNull() ?: currentPriceUsd
    val lastPx = displayLinePts.lastOrNull() ?: currentPriceUsd
    val prevMinPx = if (displayLinePts.size >= 2) displayLinePts[displayLinePts.size - 2] else firstPx
    val chgBarPct = if (prevMinPx > 0.0) ((lastPx - prevMinPx) / prevMinPx) * 100.0 else 0.0
    val chgWindowPct = if (firstPx > 0.0) ((lastPx - firstPx) / firstPx) * 100.0 else 0.0
    val isUp = if (entryPriceUsd > 0.0) lastPx >= entryPriceUsd else lastPx >= firstPx
    val lineColor = if (isUp) EmeraldGreen else CoralRed

    val minVal = remember(displayLinePts, candleSlice, entryPriceUsd, buyFillPrices, showCandles) {
        val baseMin = if (showCandles) candleSlice.minOf { it.low } else (displayLinePts.minOrNull() ?: currentPriceUsd)
        val refs = buildList {
            if (entryPriceUsd > 0.0) add(entryPriceUsd)
            buyFillPrices.filter { it > 0.0 }.forEach { add(it) }
        }
        if (refs.isEmpty()) baseMin else min(baseMin, refs.min())
    }
    val maxVal = remember(displayLinePts, candleSlice, entryPriceUsd, buyFillPrices, showCandles) {
        val baseMax = if (showCandles) candleSlice.maxOf { it.high } else (displayLinePts.maxOrNull() ?: currentPriceUsd)
        val refs = buildList {
            if (entryPriceUsd > 0.0) add(entryPriceUsd)
            buyFillPrices.filter { it > 0.0 }.forEach { add(it) }
        }
        if (refs.isEmpty()) baseMax else max(baseMax, refs.max())
    }
    val span = max(maxVal - minVal, max(lastPx * 0.001, 1e-6))

    if (compactMode) {
        // Ultra-sleek Webull Watchlist inline sparkline with optional Buy Entry line
        Canvas(
            modifier = modifier
                .height(34.dp)
                .testTag("watchlist_spark_$symbol")
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val padX = 2.dp.toPx()
            val padY = 3.dp.toPx()
            val plotW = max(1f, w - padX * 2f)
            val plotH = max(1f, h - padY * 2f)

            if (entryPriceUsd > 0.0) {
                val entryNorm = ((entryPriceUsd - minVal) / span).toFloat().coerceIn(0f, 1f)
                val entryY = padY + (1f - entryNorm) * plotH
                drawLine(
                    color = HoneyAmber.copy(alpha = 0.85f),
                    start = Offset(padX, entryY),
                    end = Offset(padX + plotW, entryY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                )
            }

            val coords = ptsList.takeLast(32).let { sub ->
                sub.mapIndexed { idx, v ->
                    val x = padX + (idx.toFloat() / max(1, sub.size - 1).toFloat()) * plotW
                    val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                    val y = padY + (1f - norm) * plotH
                    Offset(x, y)
                }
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
                        colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                        startY = padY,
                        endY = padY + plotH
                    )
                )
                val stroke = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                }
                drawPath(
                    path = stroke,
                    color = lineColor,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sessionLabel = when {
                sourceName.contains("SIMULATED", ignoreCase = true) ||
                    sourceName.contains("NO LIVE", ignoreCase = true) ||
                    sourceName.contains("UNAVAILABLE", ignoreCase = true) ||
                    sourceName.contains("Catalog", ignoreCase = true) -> "SIMULATED / NOT LIVE"
                sourceName.contains("Kraken", ignoreCase = true) -> "KRAKEN 24/7"
                marketOpen -> "REG MKT"
                else -> "EXT/CLOSED"
            }
            val tfTag = if (intervalMinutes == 5) "5M" else "1M"
            Text(
                text = "$tfTag (${if (showCandles) candleSlice.size else displayLinePts.size}b • $sessionLabel)  ${if (intervalMinutes == 5) "5m" else "1m"} ${"%+.2f".format(chgBarPct)}% | ${"%+.2f".format(chgWindowPct)}%",
                style = MaterialTheme.typography.labelSmall,
                color = if (chgBarPct >= 0.0) EmeraldGreen else CoralRed,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.padding(horizontal = 3.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (intervalMinutes == 5) IndigoPrimary else OceanBgCardAlt)
                    .border(
                        1.dp,
                        if (intervalMinutes == 5) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(5.dp)
                    )
                    .clickable { intervalMinutes = if (intervalMinutes == 1) 5 else 1 }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("spark_tf_toggle_$symbol")
            ) {
                Text(
                    text = tfTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (showVolumePanel) IndigoSoft else OceanBgCardAlt)
                    .border(
                        1.dp,
                        if (showVolumePanel) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(5.dp)
                    )
                    .clickable { showVolumePanel = !showVolumePanel }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("spark_vol_toggle_$symbol")
            ) {
                Text(
                    text = "VOL",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showVolumePanel) SeafoamCyan else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (showRsiOverlay) IndigoDark.copy(alpha = 0.55f) else OceanBgCardAlt)
                    .border(
                        1.dp,
                        if (showRsiOverlay) SeafoamCyan else OceanBorderSubtle,
                        RoundedCornerShape(5.dp)
                    )
                    .clickable { showRsiOverlay = !showRsiOverlay }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("spark_rsi_toggle_$symbol")
            ) {
                Text(
                    text = "RSI",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showRsiOverlay) SnowTextPrimary else SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (showCandles) IndigoPrimary else OceanBgCardAlt)
                    .border(1.dp, if (showCandles) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(5.dp))
                    .clickable { showCandles = !showCandles }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("spark_candle_toggle_$symbol")
            ) {
                Text(
                    text = if (showCandles) "CANDLES" else "LINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val sparkRsiSeries = remember(displayLinePts, candleSlice, showCandles, showRsiOverlay) {
            if (!showRsiOverlay) emptyList()
            else {
                val closes = if (showCandles) candleSlice.map { it.close } else displayLinePts
                RsiTechnicalCalculator.computeRsiSeries(closes, period = 14)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .testTag("minute_chart_$symbol")
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val padX = 4.dp.toPx()
            val padY = 6.dp.toPx()
            val plotW = max(1f, w - padX * 2f)
            val plotH = max(1f, h - padY * 2f)

            val midY = padY + plotH * 0.5f
            drawLine(
                color = OceanBorderSubtle.copy(alpha = 0.45f),
                start = Offset(padX, midY),
                end = Offset(w - padX, midY),
                strokeWidth = 1.dp.toPx()
            )

            // Draw individual buy fill lines (subtle cyan)
            for (fillPx in buyFillPrices.distinct().take(3)) {
                if (fillPx > 0.0 && (entryPriceUsd <= 0.0 || abs(fillPx - entryPriceUsd) / max(1e-6, entryPriceUsd) > 0.002)) {
                    val norm = ((fillPx - minVal) / span).toFloat().coerceIn(0f, 1f)
                    val fy = padY + (1f - norm) * plotH
                    drawLine(
                        color = SeafoamCyan.copy(alpha = 0.55f),
                        start = Offset(padX, fy),
                        end = Offset(w - padX, fy),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    )
                }
            }

            if (showCandles) {
                drawCandlesticks(
                    candles = candleSlice,
                    minVal = minVal,
                    span = span,
                    padX = padX,
                    padY = padY,
                    plotW = plotW,
                    plotH = plotH
                )
            } else {
                val coords = displayLinePts.mapIndexed { idx, v ->
                    val x = padX + (idx.toFloat() / max(1, displayLinePts.size - 1).toFloat()) * plotW
                    val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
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
                            colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent),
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
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )

                    drawCircle(
                        color = lineColor,
                        radius = 3.dp.toPx(),
                        center = coords.last()
                    )
                }
            }

            if (showRsiOverlay && sparkRsiSeries.size >= 2) {
                drawRsiPriceCanvasOverlay(
                    rsiValues = sparkRsiSeries,
                    padX = padX,
                    padY = padY,
                    plotW = plotW,
                    plotH = plotH,
                    useCandleCenters = showCandles
                )
            }

            // Primary Average Buy Entry Line drawn ON TOP so it is crystal clear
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
                    labelText = "BUY ${FormatUtils.formatPriceUsd(entryPriceUsd)}",
                    textMeasurer = textMeasurer
                )
            }
        }

        if (showRsiOverlay && sparkRsiSeries.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            RsiOscillatorSubPanel(
                symbol = symbol,
                rsiSeries = sparkRsiSeries,
                scrubIndex = null,
                useCandleCenters = showCandles,
                intervalLabel = if (intervalMinutes == 5) "5M" else "1M"
            )
        }
        if (showVolumePanel && candleSlice.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            VolumeHistogramSubPanel(
                symbol = symbol,
                candles = candleSlice,
                scrubIndex = null
            )
        }
    }
}

@Composable
fun InteractiveOneMinChart(
    symbol: String,
    oneMinBars: List<Pair<Long, Double>>,
    entryPriceUsd: Double,
    heldQuantity: Double,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier,
    candles1m: List<OhlcvCandle> = emptyList(),
    buyFillPrices: List<Double> = emptyList()
) {
    var windowBarsCount by remember { mutableIntStateOf(60) } // 60=1H, 180=3H, 360=6H, 0=ALL (1m base candles)
    var intervalMinutes by remember(symbol) { mutableIntStateOf(1) }
    var useCandles by remember(symbol) { mutableStateOf(true) }
    var showRsiOverlay by remember(symbol) { mutableStateOf(true) }
    var showVolumePanel by remember(symbol) { mutableStateOf(false) }
    var scrubIndex by remember { mutableStateOf<Int?>(null) }
    val textMeasurer = rememberTextMeasurer()

    val fullCandles = remember(candles1m, oneMinBars, entryPriceUsd) {
        buildRenderCandles(
            candles1m = candles1m,
            oneMinBars = oneMinBars,
            fallbackPriceUsd = if (entryPriceUsd > 0.0) entryPriceUsd else 100.0
        )
    }

    val windowed1mCandles = remember(fullCandles, windowBarsCount) {
        if (windowBarsCount > 0 && fullCandles.size > windowBarsCount) {
            fullCandles.takeLast(windowBarsCount)
        } else {
            fullCandles
        }
    }
    val activeCandles = remember(windowed1mCandles, intervalMinutes) {
        if (intervalMinutes == 5) {
            RsiTechnicalCalculator.resampleCandles(windowed1mCandles, 5)
        } else {
            windowed1mCandles
        }
    }
    val activeRsiSeries = remember(activeCandles, showRsiOverlay) {
        if (!showRsiOverlay) emptyList()
        else RsiTechnicalCalculator.computeRsiSeries(activeCandles.map { it.close }, period = 14)
    }

    val safeScrubIdx = scrubIndex?.coerceIn(0, max(0, activeCandles.size - 1))
    val activeCandle = if (safeScrubIdx != null) activeCandles[safeScrubIdx] else activeCandles.last()
    val activeTs = activeCandle.timestampSec
    val activePrice = activeCandle.close
    val prevBarPrice = if (safeScrubIdx != null && safeScrubIdx > 0) {
        activeCandles[safeScrubIdx - 1].close
    } else if (activeCandles.size >= 2) {
        activeCandles[activeCandles.size - 2].close
    } else {
        activeCandle.open
    }

    val firstPrice = activeCandles.first().close
    val lastPrice = activeCandles.last().close
    val chg1mPct = if (prevBarPrice > 0.0) ((activePrice - prevBarPrice) / prevBarPrice) * 100.0 else 0.0
    val chgWinPct = if (firstPrice > 0.0) ((activePrice - firstPrice) / firstPrice) * 100.0 else 0.0

    val minVal = remember(activeCandles, entryPriceUsd, buyFillPrices, useCandles) {
        val cMin = if (useCandles) activeCandles.minOf { it.low } else activeCandles.minOf { it.close }
        val extras = buildList {
            if (entryPriceUsd > 0.0) add(entryPriceUsd)
            buyFillPrices.filter { it > 0.0 }.forEach { add(it) }
        }
        if (extras.isEmpty()) cMin else min(cMin, extras.min())
    }
    val maxVal = remember(activeCandles, entryPriceUsd, buyFillPrices, useCandles) {
        val cMax = if (useCandles) activeCandles.maxOf { it.high } else activeCandles.maxOf { it.close }
        val extras = buildList {
            if (entryPriceUsd > 0.0) add(entryPriceUsd)
            buyFillPrices.filter { it > 0.0 }.forEach { add(it) }
        }
        if (extras.isEmpty()) cMax else max(cMax, extras.max())
    }
    val span = max(maxVal - minVal, max(lastPrice * 0.001, 1e-6))

    val isOverallGain = if (entryPriceUsd > 0.0) lastPrice >= entryPriceUsd else lastPrice >= firstPrice
    val primaryLineColor = if (isOverallGain) EmeraldGreen else CoralRed

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OceanBgInput)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        // Timeframe Zoom Pills + LINE/CANDLES Toggle + Live Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val options = listOf(
                    60 to "1H",
                    180 to "3H",
                    360 to "6H",
                    0 to "ALL"
                )
                for ((count, label) in options) {
                    val selected = windowBarsCount == count
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                            .clickable {
                                windowBarsCount = count
                                scrubIndex = null
                            }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .testTag("chart_zoom_${symbol}_$label")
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

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                val tfLabel = if (intervalMinutes == 5) "5M" else "1M"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (intervalMinutes == 5) IndigoPrimary else OceanBgCardAlt)
                        .border(1.dp, if (intervalMinutes == 5) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable {
                            intervalMinutes = if (intervalMinutes == 1) 5 else 1
                            scrubIndex = null
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("chart_tf_toggle_$symbol")
                ) {
                    Text(
                        text = tfLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (showVolumePanel) IndigoSoft else OceanBgCardAlt)
                        .border(1.dp, if (showVolumePanel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { showVolumePanel = !showVolumePanel }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("chart_vol_toggle_$symbol")
                ) {
                    Text(
                        text = "VOL",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showVolumePanel) SeafoamCyan else SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (showRsiOverlay) IndigoDark.copy(alpha = 0.55f) else OceanBgCardAlt)
                        .border(1.dp, if (showRsiOverlay) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { showRsiOverlay = !showRsiOverlay }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("chart_rsi_toggle_$symbol")
                ) {
                    Text(
                        text = "RSI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showRsiOverlay) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (useCandles) IndigoPrimary else OceanBgCardAlt)
                        .border(1.dp, if (useCandles) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { useCandles = !useCandles }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("chart_mode_toggle_$symbol")
                ) {
                    Text(
                        text = if (useCandles) "CANDLES" else "LINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (safeScrubIdx != null) HoneyAmber.copy(alpha = 0.22f) else OceanBgCardAlt)
                        .border(
                            1.dp,
                            if (safeScrubIdx != null) HoneyAmber else OceanBorderSubtle,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { scrubIndex = null }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (safeScrubIdx != null) "RESET" else "LIVE $tfLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (safeScrubIdx != null) HoneyAmber else SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Scrub / Live Readout Row
        val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
        val timeStr = if (activeTs > 0L) timeFmt.format(Date(activeTs * 1000L)) else "LIVE"
        val barValueUsd = heldQuantity * activePrice
        val costBasisUsd = heldQuantity * (if (entryPriceUsd > 0.0) entryPriceUsd else activePrice)
        val barPnlUsd = barValueUsd - costBasisUsd
        val barPnlPct = if (entryPriceUsd > 0.0) ((activePrice - entryPriceUsd) / entryPriceUsd) * 100.0 else 0.0
        val tfReadout = if (intervalMinutes == 5) "5M" else "1M"
        val tfLower = if (intervalMinutes == 5) "5m" else "1m"

        Text(
            text = if (safeScrubIdx != null) {
                if (useCandles) {
                    "[$timeStr] O ${FormatUtils.formatPriceUsd(activeCandle.open)} H ${FormatUtils.formatPriceUsd(activeCandle.high)} L ${FormatUtils.formatPriceUsd(activeCandle.low)} C ${FormatUtils.formatPriceUsd(activePrice)} (${"%+.2f".format(barPnlPct)}% vs Buy)"
                } else {
                    "SCRUB [$timeStr] ${FormatUtils.formatPriceUsd(activePrice)} ($tfLower ${"%+.2f".format(chg1mPct)}%) • P/L ${FormatUtils.formatSignedCurrency(barPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(barPnlPct)}%)"
                }
            } else {
                "$tfReadout ${if (useCandles) "CANDLESTICKS" else "LINE"} (${activeCandles.size} bars) • $tfLower ${"%+.2f".format(chg1mPct)}% • Win ${"%+.2f".format(chgWinPct)}% • Drag to inspect"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (safeScrubIdx != null) SeafoamCyan else if (barPnlUsd >= 0.0) EmeraldGreen else CoralRed
        )

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .pointerInput(activeCandles.size, useCandles) {
                    detectTapGestures { offset ->
                        val padX = 8.dp.toPx()
                        val plotW = max(1f, size.width - padX * 2f)
                        val rel = ((offset.x - padX) / plotW).coerceIn(0f, 1f)
                        scrubIndex = (rel * max(0, activeCandles.size - 1)).roundToInt()
                    }
                }
                .pointerInput(activeCandles.size, useCandles) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val padX = 8.dp.toPx()
                            val plotW = max(1f, size.width - padX * 2f)
                            val rel = ((offset.x - padX) / plotW).coerceIn(0f, 1f)
                            scrubIndex = (rel * max(0, activeCandles.size - 1)).roundToInt()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val padX = 8.dp.toPx()
                            val plotW = max(1f, size.width - padX * 2f)
                            val rel = ((change.position.x - padX) / plotW).coerceIn(0f, 1f)
                            scrubIndex = (rel * max(0, activeCandles.size - 1)).roundToInt()
                        }
                    )
                }
                .testTag("one_min_chart_$symbol")
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val padX = 8.dp.toPx()
            val padY = 10.dp.toPx()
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

            // Plot secondary individual Buy Fill levels if distinct from average entry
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

            if (useCandles) {
                drawCandlesticks(
                    candles = activeCandles,
                    minVal = minVal,
                    span = span,
                    padX = padX,
                    padY = padY,
                    plotW = plotW,
                    plotH = plotH,
                    highlightIdx = safeScrubIdx
                )

                if (safeScrubIdx != null) {
                    val stepX = plotW / max(1, activeCandles.size).toFloat()
                    val cx = padX + (safeScrubIdx + 0.5f) * stepX
                    val cNorm = ((activePrice - minVal) / span).toFloat().coerceIn(0f, 1f)
                    val cy = padY + (1f - cNorm) * plotH
                    drawLine(
                        color = SeafoamCyan.copy(alpha = 0.75f),
                        start = Offset(cx, padY),
                        end = Offset(cx, padY + plotH),
                        strokeWidth = 1.1.dp.toPx()
                    )
                    drawLine(
                        color = SeafoamCyan.copy(alpha = 0.45f),
                        start = Offset(padX, cy),
                        end = Offset(w - padX, cy),
                        strokeWidth = 1.dp.toPx()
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
                            colors = listOf(primaryLineColor.copy(alpha = 0.25f), Color.Transparent),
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
                        color = primaryLineColor,
                        style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val highlightIdx = safeScrubIdx ?: (coords.size - 1)
                    val pt = coords[highlightIdx]

                    if (safeScrubIdx != null) {
                        drawLine(
                            color = SeafoamCyan.copy(alpha = 0.75f),
                            start = Offset(pt.x, padY),
                            end = Offset(pt.x, padY + plotH),
                            strokeWidth = 1.2.dp.toPx()
                        )
                        drawLine(
                            color = SeafoamCyan.copy(alpha = 0.45f),
                            start = Offset(padX, pt.y),
                            end = Offset(w - padX, pt.y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    drawCircle(
                        color = if (safeScrubIdx != null) SeafoamCyan.copy(alpha = 0.35f) else primaryLineColor.copy(alpha = 0.35f),
                        radius = 6.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = if (safeScrubIdx != null) SeafoamCyan else primaryLineColor,
                        radius = 3.5.dp.toPx(),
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

            // Primary Buy Entry Average Line drawn last so label pill sits cleanly over candles/line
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
                scrubIndex = safeScrubIdx,
                useCandleCenters = useCandles,
                intervalLabel = if (intervalMinutes == 5) "5M" else "1M"
            )
        }

        if (showVolumePanel && activeCandles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            VolumeHistogramSubPanel(
                symbol = symbol,
                candles = activeCandles,
                scrubIndex = safeScrubIdx
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Low ${FormatUtils.formatPriceUsd(minVal)} • High ${FormatUtils.formatPriceUsd(maxVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
            if (entryPriceUsd > 0.0) {
                Text(
                    text = "Buy Entry ${FormatUtils.formatPriceUsd(entryPriceUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Synchronized Market Volume histogram sub-panel with 20-bar average reference line,
 * spike multiplier badge, and dollar turnover readout for scrubbed or latest bar.
 */
@Composable
fun VolumeHistogramSubPanel(
    symbol: String,
    candles: List<OhlcvCandle>,
    scrubIndex: Int?,
    modifier: Modifier = Modifier
) {
    if (candles.isEmpty()) return
    val safeIdx = scrubIndex?.coerceIn(0, candles.lastIndex) ?: candles.lastIndex
    val activeBar = candles[safeIdx]
    val volValues = remember(candles) { candles.map { max(0.0, it.volume) } }
    val maxVol = remember(volValues) { volValues.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0 }
    val avg20Vol = remember(volValues) {
        val nonZero = volValues.takeLast(20).filter { it > 0.0 }
        if (nonZero.isNotEmpty()) nonZero.average() else 1.0
    }
    val spikeRatio = if (avg20Vol > 0.0) activeBar.volume / avg20Vol else 1.0
    val barTurnoverUsd = activeBar.volume * activeBar.close
    val isUpBar = activeBar.close >= activeBar.open
    val accentColor = if (isUpBar) EmeraldGreen else CoralRed

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgCardAlt)
            .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("volume_histogram_panel_$symbol")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "VOL",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${FormatUtils.formatCompactVolume(activeBar.volume)} (\$${FormatUtils.formatCompactVolume(barTurnoverUsd)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (spikeRatio >= 1.5) HoneyAmber.copy(alpha = 0.2f)
                            else accentColor.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "${"%.2fx".format(Locale.US, spikeRatio)} AVG",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (spikeRatio >= 1.5) HoneyAmber else accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = "20-bar avg ${FormatUtils.formatCompactVolume(avg20Vol)}",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("volume_histogram_canvas_$symbol")
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || candles.isEmpty()) return@Canvas

            val padX = 4.dp.toPx()
            val padY = 4.dp.toPx()
            val plotW = max(1f, w - padX * 2f)
            val plotH = max(1f, h - padY * 2f)

            val stepX = plotW / max(1, candles.size).toFloat()
            val barW = (stepX * 0.64f).coerceIn(2.dp.toPx(), 10.dp.toPx())

            for (i in candles.indices) {
                val c = candles[i]
                val cx = padX + (i + 0.5f) * stepX
                val ratio = (max(0.0, c.volume) / maxVol).toFloat().coerceIn(0.04f, 1f)
                val barH = ratio * plotH
                val topY = padY + plotH - barH
                val isSelected = scrubIndex != null && i == safeIdx
                val barColor = when {
                    isSelected -> SeafoamCyan
                    c.close >= c.open -> EmeraldGreen.copy(alpha = 0.78f)
                    else -> CoralRed.copy(alpha = 0.78f)
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx - barW / 2f, topY),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                )
            }

            // 20-bar average volume horizontal dashed guide
            val avgNorm = (avg20Vol / maxVol).toFloat().coerceIn(0f, 1f)
            val avgY = padY + (1f - avgNorm) * plotH
            drawLine(
                color = HoneyAmber.copy(alpha = 0.75f),
                start = Offset(padX, avgY),
                end = Offset(padX + plotW, avgY),
                strokeWidth = 1.1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
            )
        }
    }
}
