package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.OhlcvCandle
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale
import kotlin.math.max

enum class RsiSignalZone(val label: String) {
    OVERBOUGHT("OVERBOUGHT"),
    OVERSOLD("OVERSOLD"),
    NEUTRAL("NEUTRAL")
}

object RsiTechnicalCalculator {

    /**
     * Computes a Wilder-smoothed Relative Strength Index (RSI) series aligned 1-to-1
     * with [closes]. Always returns values clamped to 0.0..100.0 with no NaNs.
     */
    fun computeRsiSeries(closes: List<Double>, period: Int = 14): List<Double> {
        val n = closes.size
        if (n == 0) return emptyList()
        if (n == 1) return listOf(50.0)

        val safePeriod = period.coerceAtLeast(2)
        val result = MutableList(n) { 50.0 }

        var avgGain = 0.0
        var avgLoss = 0.0
        var gainSum = 0.0
        var lossSum = 0.0

        for (i in 1 until n) {
            val delta = closes[i] - closes[i - 1]
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0

            if (i <= safePeriod) {
                gainSum += gain
                lossSum += loss
                avgGain = gainSum / i.toDouble()
                avgLoss = lossSum / i.toDouble()
            } else {
                avgGain = ((avgGain * (safePeriod - 1)) + gain) / safePeriod.toDouble()
                avgLoss = ((avgLoss * (safePeriod - 1)) + loss) / safePeriod.toDouble()
            }

            val rsi = when {
                avgLoss == 0.0 && avgGain == 0.0 -> 50.0
                avgLoss == 0.0 -> 100.0
                avgGain == 0.0 -> 0.0
                else -> {
                    val rs = avgGain / avgLoss
                    100.0 - (100.0 / (1.0 + rs))
                }
            }
            result[i] = rsi.coerceIn(0.0, 100.0)
        }
        return result
    }

    fun classifyZone(rsiValue: Double): RsiSignalZone = when {
        rsiValue >= 70.0 -> RsiSignalZone.OVERBOUGHT
        rsiValue <= 30.0 -> RsiSignalZone.OVERSOLD
        else -> RsiSignalZone.NEUTRAL
    }

    /**
     * Aggregates 1-minute OHLCV candles into [intervalMinutes] (e.g. 5m) bars cleanly.
     * Falls back to fixed chunk grouping if timestamps are synthetic/missing so charts always render >= 2 bars.
     */
    fun resampleCandles(candles1m: List<OhlcvCandle>, intervalMinutes: Int): List<OhlcvCandle> {
        if (intervalMinutes <= 1 || candles1m.size < 2) return candles1m
        val bucketSec = intervalMinutes * 60L
        val hasValidTimestamps = candles1m.all { it.timestampSec > 0L }
        val grouped: List<List<OhlcvCandle>> = if (hasValidTimestamps) {
            val map = LinkedHashMap<Long, MutableList<OhlcvCandle>>()
            for (c in candles1m) {
                val key = (c.timestampSec / bucketSec) * bucketSec
                map.getOrPut(key) { mutableListOf() }.add(c)
            }
            map.values.toList()
        } else {
            candles1m.chunked(intervalMinutes)
        }
        val merged = grouped.mapNotNull { bucket ->
            if (bucket.isEmpty()) null
            else OhlcvCandle(
                timestampSec = bucket.first().timestampSec,
                open = bucket.first().open,
                high = bucket.maxOf { it.high },
                low = bucket.minOf { it.low },
                close = bucket.last().close,
                volume = bucket.sumOf { it.volume }
            )
        }
        return if (merged.size >= 2) merged else candles1m.chunked(2).map { chunk ->
            OhlcvCandle(
                timestampSec = chunk.first().timestampSec,
                open = chunk.first().open,
                high = chunk.maxOf { it.high },
                low = chunk.minOf { it.low },
                close = chunk.last().close,
                volume = chunk.sumOf { it.volume }
            )
        }
    }
}

/**
 * Draws a translucent RSI(14) curve directly across the price canvas (mapped 0..100
 * onto the chart height) with subtle 70/30 threshold dashed guides so the trader
 * can visually spot price-vs-momentum divergences directly on the real-time chart.
 */
internal fun DrawScope.drawRsiPriceCanvasOverlay(
    rsiValues: List<Double>,
    padX: Float,
    padY: Float,
    plotW: Float,
    plotH: Float,
    useCandleCenters: Boolean = false
) {
    if (rsiValues.size < 2) return

    val y70 = padY + (1f - 0.70f) * plotH
    val y30 = padY + (1f - 0.30f) * plotH
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

    // Subtle Overbought (70) & Oversold (30) threshold guides
    drawLine(
        color = CoralRed.copy(alpha = 0.32f),
        start = Offset(padX, y70),
        end = Offset(padX + plotW, y70),
        strokeWidth = 1.dp.toPx(),
        pathEffect = dash
    )
    drawLine(
        color = EmeraldGreen.copy(alpha = 0.32f),
        start = Offset(padX, y30),
        end = Offset(padX + plotW, y30),
        strokeWidth = 1.dp.toPx(),
        pathEffect = dash
    )

    val count = rsiValues.size
    val stepX = plotW / max(1, count).toFloat()
    val path = Path()
    rsiValues.forEachIndexed { idx, rsi ->
        val x = if (useCandleCenters) {
            padX + (idx + 0.5f) * stepX
        } else {
            padX + (idx.toFloat() / max(1, count - 1).toFloat()) * plotW
        }
        val norm = (rsi / 100.0).toFloat().coerceIn(0f, 1f)
        val y = padY + (1f - norm) * plotH
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }

    drawPath(
        path = path,
        color = Color(0xFFB388FF).copy(alpha = 0.78f),
        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * Dedicated synchronized RSI(14) Oscillator sub-panel rendered beneath interactive
 * real-time stock charts when the RSI overlay toggle is enabled.
 */
@Composable
fun RsiOscillatorSubPanel(
    symbol: String,
    rsiSeries: List<Double>,
    scrubIndex: Int?,
    useCandleCenters: Boolean = true,
    intervalLabel: String = "1M",
    modifier: Modifier = Modifier
) {
    if (rsiSeries.isEmpty()) return
    val safeIdx = scrubIndex?.coerceIn(0, rsiSeries.lastIndex) ?: rsiSeries.lastIndex
    val activeRsi = rsiSeries[safeIdx]
    val zone = remember(activeRsi) { RsiTechnicalCalculator.classifyZone(activeRsi) }
    val zoneColor = when (zone) {
        RsiSignalZone.OVERBOUGHT -> CoralRed
        RsiSignalZone.OVERSOLD -> EmeraldGreen
        RsiSignalZone.NEUTRAL -> Color(0xFFB388FF)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgCardAlt)
            .border(1.dp, zoneColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("rsi_oscillator_panel_$symbol")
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
                    text = "RSI (14) • $intervalLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB388FF),
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = String.format(Locale.US, "%.1f", activeRsi),
                    style = MaterialTheme.typography.labelMedium,
                    color = zoneColor,
                    fontWeight = FontWeight.ExtraBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(zoneColor.copy(alpha = 0.18f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = zone.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = zoneColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = "OB 70 • OS 30",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .testTag("rsi_oscillator_canvas_$symbol")
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || rsiSeries.size < 2) return@Canvas

            val padX = 4.dp.toPx()
            val padY = 4.dp.toPx()
            val plotW = max(1f, w - padX * 2f)
            val plotH = max(1f, h - padY * 2f)

            val y70 = padY + (1f - 0.70f) * plotH
            val y50 = padY + (1f - 0.50f) * plotH
            val y30 = padY + (1f - 0.30f) * plotH

            // Overbought (70..100) & Oversold (0..30) shaded zones
            drawRect(
                color = CoralRed.copy(alpha = 0.12f),
                topLeft = Offset(padX, padY),
                size = Size(plotW, y70 - padY)
            )
            drawRect(
                color = EmeraldGreen.copy(alpha = 0.12f),
                topLeft = Offset(padX, y30),
                size = Size(plotW, padY + plotH - y30)
            )

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
            drawLine(
                color = CoralRed.copy(alpha = 0.6f),
                start = Offset(padX, y70),
                end = Offset(padX + plotW, y70),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
            drawLine(
                color = OceanBorderSubtle,
                start = Offset(padX, y50),
                end = Offset(padX + plotW, y50),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = dash
            )
            drawLine(
                color = EmeraldGreen.copy(alpha = 0.6f),
                start = Offset(padX, y30),
                end = Offset(padX + plotW, y30),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )

            val count = rsiSeries.size
            val stepX = plotW / max(1, count).toFloat()
            val coords = rsiSeries.mapIndexed { idx, rsi ->
                val x = if (useCandleCenters) {
                    padX + (idx + 0.5f) * stepX
                } else {
                    padX + (idx.toFloat() / max(1, count - 1).toFloat()) * plotW
                }
                val y = padY + (1f - (rsi / 100.0).toFloat().coerceIn(0f, 1f)) * plotH
                Offset(x, y)
            }

            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(
                path = strokePath,
                color = Color(0xFFB388FF),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            val pt = coords[safeIdx]
            if (scrubIndex != null) {
                drawLine(
                    color = SeafoamCyan.copy(alpha = 0.7f),
                    start = Offset(pt.x, padY),
                    end = Offset(pt.x, padY + plotH),
                    strokeWidth = 1.dp.toPx()
                )
            }
            drawCircle(
                color = zoneColor,
                radius = 3.2.dp.toPx(),
                center = pt
            )
        }
    }
}
