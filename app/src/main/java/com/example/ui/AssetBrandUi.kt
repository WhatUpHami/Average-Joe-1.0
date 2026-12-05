package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketCatalog
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SnowTextPrimary
import kotlin.math.abs

private data class BrandPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val accent: Color,
    val border: Color,
    val glyphText: String
)

private fun resolveBrandPalette(cleanSym: String): BrandPalette {
    return when (cleanSym) {
        // Major US Equities & ETFs
        "AAPL" -> BrandPalette(Color(0xFF2B3240), Color(0xFF12161F), Color(0xFFF5F7FA), Color(0xFF9AA7B8), "AP")
        "NVDA" -> BrandPalette(Color(0xFF1F4E1B), Color(0xFF0E260C), Color(0xFF76B900), Color(0xFF8CE000), "NV")
        "MSFT" -> BrandPalette(Color(0xFF1A3452), Color(0xFF0D1B2E), Color(0xFF00A4EF), Color(0xFF3CC2FF), "MS")
        "GOOGL" -> BrandPalette(Color(0xFF1F3B6E), Color(0xFF132240), Color(0xFF4285F4), Color(0xFFFBBC05), "G")
        "AMZN" -> BrandPalette(Color(0xFF332613), Color(0xFF181209), Color(0xFFFF9900), Color(0xFFFFB84D), "a")
        "META" -> BrandPalette(Color(0xFF143C78), Color(0xFF0A2044), Color(0xFF0081FB), Color(0xFF54B0FF), "M")
        "TSLA" -> BrandPalette(Color(0xFF5A1621), Color(0xFF28090F), Color(0xFFE82127), Color(0xFFFF5960), "T")
        "AMD" -> BrandPalette(Color(0xFF133A3B), Color(0xFF091B1C), Color(0xFF00C2A8), Color(0xFF43E8D1), "AMD")
        "PLTR" -> BrandPalette(Color(0xFF282C3C), Color(0xFF12151E), Color(0xFFD0D8FF), Color(0xFF7D8FFF), "PL")
        "JPM" -> BrandPalette(Color(0xFF382D22), Color(0xFF1B1510), Color(0xFFD7A86E), Color(0xFFE7C18E), "JP")
        "V" -> BrandPalette(Color(0xFF1A2A6C), Color(0xFF0D1742), Color(0xFFF7B600), Color(0xFF6384FF), "V")
        "UNH" -> BrandPalette(Color(0xFF123866), Color(0xFF081D36), Color(0xFF3E92FF), Color(0xFF75B5FF), "UNH")
        "BRK-B" -> BrandPalette(Color(0xFF2A264A), Color(0xFF141226), Color(0xFFCBB8FF), Color(0xFF8C74E8), "BRK")
        "XOM" -> BrandPalette(Color(0xFF541821), Color(0xFF270B10), Color(0xFFFF4D5A), Color(0xFFFF7A84), "XOM")
        "COST" -> BrandPalette(Color(0xFF1A3A59), Color(0xFF0C1E30), Color(0xFFE31837), Color(0xFF3FA0FF), "CST")
        "WMT" -> BrandPalette(Color(0xFF113F78), Color(0xFF082245), Color(0xFFFFC220), Color(0xFF4CA3FF), "WMT")
        "SPY" -> BrandPalette(Color(0xFF134538), Color(0xFF08211A), Color(0xFF28E09B), Color(0xFF66F2BA), "SPY")
        "QQQ" -> BrandPalette(Color(0xFF183668), Color(0xFF0B1936), Color(0xFF38BDF8), Color(0xFF7DD3FC), "QQQ")
        "IWM" -> BrandPalette(Color(0xFF342759), Color(0xFF19122E), Color(0xFFA78BFA), Color(0xFFC4B5FD), "IWM")
        "GLD" -> BrandPalette(Color(0xFF4D3809), Color(0xFF261B04), Color(0xFFFFD147), Color(0xFFFFDF7D), "Au")
        // Major Cryptocurrencies
        "BTC" -> BrandPalette(Color(0xFF5C3608), Color(0xFF2E1A03), Color(0xFFF7931A), Color(0xFFFFB547), "₿")
        "ETH" -> BrandPalette(Color(0xFF262F59), Color(0xFF121730), Color(0xFF8EA5FF), Color(0xFFB3C3FF), "Ξ")
        "SOL" -> BrandPalette(Color(0xFF163D49), Color(0xFF1B1940), Color(0xFF14F195), Color(0xFF9945FF), "S")
        "AVAX" -> BrandPalette(Color(0xFF59161F), Color(0xFF2B0A0F), Color(0xFFE84142), Color(0xFFFF6E6F), "A")
        "SUI" -> BrandPalette(Color(0xFF0F3D5E), Color(0xFF071F33), Color(0xFF4DA2FF), Color(0xFF88C3FF), "SUI")
        "ADA" -> BrandPalette(Color(0xFF10326B), Color(0xFF07193B), Color(0xFF3B82F6), Color(0xFF7BB2FF), "₳")
        "XRP" -> BrandPalette(Color(0xFF1D2C3A), Color(0xFF0D141C), Color(0xFF38BDF8), Color(0xFF94DFFF), "X")
        "LINK" -> BrandPalette(Color(0xFF183B7A), Color(0xFF0C1E42), Color(0xFF375BD2), Color(0xFF6B93FF), "⬡")
        "AAVE" -> BrandPalette(Color(0xFF27345E), Color(0xFF1D1B3B), Color(0xFFB6509E), Color(0xFF2EBAC6), "AA")
        "UNI" -> BrandPalette(Color(0xFF591844), Color(0xFF2E0B23), Color(0xFFFF007A), Color(0xFFFF6BB5), "UNI")
        "ARB" -> BrandPalette(Color(0xFF163554), Color(0xFF0B1C2E), Color(0xFF28A0F0), Color(0xFF72C5FF), "ARB")
        "OP" -> BrandPalette(Color(0xFF59121B), Color(0xFF2E080E), Color(0xFFFF0420), Color(0xFFFF6678), "OP")
        "RENDER" -> BrandPalette(Color(0xFF2C264A), Color(0xFF151226), Color(0xFFE11D48), Color(0xFFFB7185), "RN")
        "NEAR" -> BrandPalette(Color(0xFF153833), Color(0xFF0A1D1A), Color(0xFF00EC97), Color(0xFF6BF5C2), "N")
        "FET" -> BrandPalette(Color(0xFF192B59), Color(0xFF0B1530), Color(0xFF60A5FA), Color(0xFF93C5FD), "FET")
        "GRT" -> BrandPalette(Color(0xFF352463), Color(0xFF1A1136), Color(0xFF8B5CF6), Color(0xFFB794F4), "GRT")
        "DOGE" -> BrandPalette(Color(0xFF4F3E12), Color(0xFF292008), Color(0xFFC2A633), Color(0xFFF3D458), "Ð")
        "SHIB" -> BrandPalette(Color(0xFF5C2314), Color(0xFF2E1008), Color(0xFFFF5E2B), Color(0xFFFF926B), "SHB")
        "PEPE" -> BrandPalette(Color(0xFF184D1F), Color(0xFF0B290F), Color(0xFF4ADE80), Color(0xFF86EFAC), "PP")
        "WIF" -> BrandPalette(Color(0xFF4A3123), Color(0xFF261811), Color(0xFFD97757), Color(0xFFF5A78C), "WIF")
        else -> {
            val hash = abs(cleanSym.hashCode())
            val accents = listOf(
                Color(0xFF38BDF8),
                Color(0xFF28E09B),
                Color(0xFFF59E0B),
                Color(0xFFA78BFA),
                Color(0xFFF472B6)
            )
            val accent = accents[hash % accents.size]
            BrandPalette(
                bgTop = accent.copy(alpha = 0.28f),
                bgBottom = Color(0xFF0E1726),
                accent = accent,
                border = accent.copy(alpha = 0.72f),
                glyphText = cleanSym.take(3)
            )
        }
    }
}

@Composable
fun AssetLogoIcon(
    symbol: String,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val cleanSym = remember(symbol) { MarketCatalog.cleanSymbol(symbol).ifBlank { "EQ" } }
    val isCrypto = remember(cleanSym) { MarketCatalog.isCryptoSymbol(cleanSym) }
    val palette = remember(cleanSym) { resolveBrandPalette(cleanSym) }
    val badgeShape = if (isCrypto) CircleShape else RoundedCornerShape((size.value * 0.28f).dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(
                Brush.linearGradient(
                    listOf(palette.bgTop, palette.bgBottom)
                )
            )
            .border(1.2.dp, palette.border.copy(alpha = 0.85f), badgeShape)
            .semantics { contentDescription = "$cleanSym logo" }
    ) {
        // Custom Canvas geometric motif for iconic stocks & coins
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            when (cleanSym) {
                "BTC" -> {
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.22f),
                        radius = w * 0.36f,
                        style = Stroke(width = w * 0.06f)
                    )
                }
                "ETH" -> {
                    val path = Path().apply {
                        moveTo(w * 0.5f, h * 0.16f)
                        lineTo(w * 0.76f, h * 0.50f)
                        lineTo(w * 0.5f, h * 0.84f)
                        lineTo(w * 0.24f, h * 0.50f)
                        close()
                    }
                    drawPath(path, color = palette.accent.copy(alpha = 0.26f))
                    drawPath(path, color = palette.accent, style = Stroke(width = w * 0.055f))
                }
                "SOL" -> {
                    val stroke = w * 0.085f
                    drawLine(palette.accent, Offset(w * 0.24f, h * 0.34f), Offset(w * 0.76f, h * 0.28f), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(Color(0xFF9945FF), Offset(w * 0.24f, h * 0.52f), Offset(w * 0.76f, h * 0.52f), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(palette.accent, Offset(w * 0.24f, h * 0.72f), Offset(w * 0.76f, h * 0.66f), strokeWidth = stroke, cap = StrokeCap.Round)
                }
                "NVDA" -> {
                    val arcPath = Path().apply {
                        moveTo(w * 0.20f, h * 0.52f)
                        quadraticTo(w * 0.50f, h * 0.18f, w * 0.80f, h * 0.52f)
                        quadraticTo(w * 0.50f, h * 0.82f, w * 0.20f, h * 0.52f)
                        close()
                    }
                    drawPath(arcPath, color = palette.accent.copy(alpha = 0.25f))
                    drawPath(arcPath, color = palette.accent, style = Stroke(width = w * 0.06f))
                }
                "TSLA" -> {
                    val s = w * 0.08f
                    drawLine(palette.accent, Offset(w * 0.24f, h * 0.28f), Offset(w * 0.76f, h * 0.28f), strokeWidth = s, cap = StrokeCap.Round)
                    drawLine(palette.accent, Offset(w * 0.50f, h * 0.28f), Offset(w * 0.50f, h * 0.78f), strokeWidth = s, cap = StrokeCap.Round)
                }
                "AAPL" -> {
                    drawCircle(color = palette.accent.copy(alpha = 0.22f), radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.56f))
                    drawOval(color = Color(0xFF76B900), topLeft = Offset(w * 0.48f, h * 0.14f), size = Size(w * 0.18f, h * 0.14f))
                }
                "MSFT" -> {
                    val boxW = w * 0.21f
                    drawRect(Color(0xFFF25022), Offset(w * 0.25f, h * 0.25f), Size(boxW, boxW))
                    drawRect(Color(0xFF7FBA00), Offset(w * 0.54f, h * 0.25f), Size(boxW, boxW))
                    drawRect(Color(0xFF00A4EF), Offset(w * 0.25f, h * 0.54f), Size(boxW, boxW))
                    drawRect(Color(0xFFFFB900), Offset(w * 0.54f, h * 0.54f), Size(boxW, boxW))
                }
                "GOOGL" -> {
                    drawArc(Color(0xFFEA4335), startAngle = -140f, sweepAngle = 95f, useCenter = false, style = Stroke(w * 0.08f))
                    drawArc(Color(0xFF4285F4), startAngle = -45f, sweepAngle = 95f, useCenter = false, style = Stroke(w * 0.08f))
                    drawArc(Color(0xFF34A853), startAngle = 50f, sweepAngle = 95f, useCenter = false, style = Stroke(w * 0.08f))
                    drawArc(Color(0xFFFBBC05), startAngle = 145f, sweepAngle = 75f, useCenter = false, style = Stroke(w * 0.08f))
                }
                "SPY", "QQQ", "IWM", "GLD" -> {
                    val p = Path().apply {
                        moveTo(w * 0.20f, h * 0.70f)
                        lineTo(w * 0.42f, h * 0.46f)
                        lineTo(w * 0.58f, h * 0.56f)
                        lineTo(w * 0.80f, h * 0.26f)
                    }
                    drawPath(p, color = palette.accent.copy(alpha = 0.45f), style = Stroke(width = w * 0.07f, cap = StrokeCap.Round))
                }
                else -> {
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.14f),
                        radius = w * 0.34f
                    )
                }
            }
        }

        // Crisp monogram overlay (hidden only on 4-quadrant MSFT mark where monogram isn't needed cleanly, or shown subtly)
        if (cleanSym != "MSFT" && cleanSym != "SOL" && cleanSym != "ETH" && cleanSym != "TSLA") {
            val fontSizeSp = when {
                palette.glyphText.length >= 3 -> (size.value * 0.28f).sp
                palette.glyphText.length == 2 -> (size.value * 0.34f).sp
                else -> (size.value * 0.44f).sp
            }
            Text(
                text = palette.glyphText,
                color = if (cleanSym == "AAPL") SnowTextPrimary else palette.accent,
                fontSize = fontSizeSp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ExchangeTagPill(
    exchange: String,
    modifier: Modifier = Modifier
) {
    val cleanExch = remember(exchange) { exchange.uppercase().trim().ifBlank { "NASDAQ" } }
    val tagColor = when {
        cleanExch.contains("KRAKEN") -> SeafoamCyan
        cleanExch.contains("ARCA") -> HoneyAmber
        cleanExch.contains("NYSE") -> EmeraldGreen
        else -> IndigoPrimary
    }
    val textColor = when {
        cleanExch.contains("KRAKEN") -> SeafoamCyan
        cleanExch.contains("ARCA") -> HoneyAmber
        cleanExch.contains("NYSE") -> EmeraldGreen
        else -> Color(0xFF9BB4FF)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(tagColor.copy(alpha = 0.16f))
            .border(1.dp, tagColor.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
            .semantics { contentDescription = "Exchange $cleanExch" }
    ) {
        Text(
            text = cleanExch,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = textColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
