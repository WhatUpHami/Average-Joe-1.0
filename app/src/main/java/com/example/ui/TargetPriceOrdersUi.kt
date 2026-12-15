package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PriceCheck
import androidx.compose.material3.Icon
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
import com.example.data.FormatUtils
import com.example.data.KrakenExchangeClient
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.UserAccount
import java.util.Locale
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
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetPriceOrderBuilderCard(
    initialSymbol: String,
    quotesMap: Map<String, MarketQuoteSummary>,
    positions: List<PortfolioPosition>,
    account: UserAccount,
    onPlaceLimitOrder: (
        symbol: String,
        side: String,
        triggerCondition: String,
        targetPriceUsd: Double,
        usdAmount: Double?,
        units: Double?,
        sellAll: Boolean,
        trailPct: Double
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var symbolInput by remember(initialSymbol) {
        mutableStateOf(initialSymbol.ifBlank { "NVDA" }.uppercase())
    }
    var side by remember { mutableStateOf("BUY") } // BUY or SELL
    var triggerCondition by remember { mutableStateOf("AT_OR_BELOW") } // AT_OR_BELOW or AT_OR_ABOVE

    val cleanSym = MarketCatalog.cleanSymbol(symbolInput).ifBlank { "NVDA" }
    val quote = quotesMap[cleanSym]
    val livePrice = quote?.priceUsd?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(cleanSym)
    val isCryptoSym = MarketCatalog.isCryptoSymbol(cleanSym)
    val bidPx = quote?.bidPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCryptoSym) 0.9994 else 0.9996)
    val askPx = quote?.askPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCryptoSym) 1.0006 else 1.0004)
    val midPx = ((bidPx + askPx) / 2.0).takeIf { it > 0.0 } ?: livePrice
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
    val venueTag = when {
        isCryptoSym -> "Kraken Spot"
        KrakenExchangeClient.supportsTokenizedEquity(cleanSym) -> "xStocks / Alpaca"
        else -> "Alpaca"
    }
    val heldPos = positions.firstOrNull { it.symbol == cleanSym }

    var targetPriceInput by remember(cleanSym) {
        val suggested = if (side == "BUY") livePrice * 0.97 else livePrice * 1.05
        mutableStateOf(formatEditablePrice(suggested))
    }
    var usdAmountInput by remember { mutableStateOf("100") }
    var unitsInput by remember { mutableStateOf("") }
    var sellAllSelected by remember { mutableStateOf(true) }
    var trailPctInput by remember(account.trailingStopPct) {
        mutableStateOf("%.1f".format(account.trailingStopPct))
    }

    val accentColor = if (side == "BUY") EmeraldGreen else CoralRed

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("target_price_order_builder_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.PriceCheck,
                        contentDescription = "Target-Price Auto Order",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AUTO BUY / SELL AT TARGET PRICE",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Live $cleanSym: ${FormatUtils.formatPriceUsd(livePrice)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bid ${FormatUtils.formatPriceUsd(bidPx)} • Ask ${FormatUtils.formatPriceUsd(askPx)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "Spread ${"%.1f".format(Locale.US, spreadBps)} bps • $venueTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = spreadColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("limit_builder_spread_badge")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Side Switcher: BUY AT PRICE vs SELL AT PRICE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = "BUY AT TARGET PRICE",
                    bgColor = if (side == "BUY") EmeraldGreen else OceanBgCardAlt,
                    onClick = {
                        side = "BUY"
                        triggerCondition = "AT_OR_BELOW"
                        targetPriceInput = formatEditablePrice(livePrice * 0.97)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("limit_side_buy_button")
                )
                DeskActionButton(
                    label = "SELL AT TARGET PRICE",
                    bgColor = if (side == "SELL") CoralRed else OceanBgCardAlt,
                    onClick = {
                        side = "SELL"
                        triggerCondition = "AT_OR_ABOVE"
                        targetPriceInput = formatEditablePrice(livePrice * 1.05)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("limit_side_sell_button")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Condition Mode Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val belowLabel = if (side == "BUY") "PRICE <= TARGET (DIP BUY)" else "PRICE <= TARGET (STOP SELL)"
                val aboveLabel = if (side == "BUY") "PRICE >= TARGET (BREAKOUT)" else "PRICE >= TARGET (TAKE PROFIT)"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (triggerCondition == "AT_OR_BELOW") IndigoPrimary else OceanBgInput)
                        .border(
                            1.dp,
                            if (triggerCondition == "AT_OR_BELOW") SeafoamCyan else OceanBorderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            triggerCondition = "AT_OR_BELOW"
                            targetPriceInput = formatEditablePrice(livePrice * 0.97)
                        }
                        .padding(horizontal = 6.dp, vertical = 7.dp)
                        .testTag("limit_cond_below_button")
                ) {
                    Text(
                        text = belowLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (triggerCondition == "AT_OR_ABOVE") IndigoPrimary else OceanBgInput)
                        .border(
                            1.dp,
                            if (triggerCondition == "AT_OR_ABOVE") SeafoamCyan else OceanBorderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            triggerCondition = "AT_OR_ABOVE"
                            targetPriceInput = formatEditablePrice(livePrice * 1.05)
                        }
                        .padding(horizontal = 6.dp, vertical = 7.dp)
                        .testTag("limit_cond_above_button")
                ) {
                    Text(
                        text = aboveLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Ticker Chips + Price Offset Presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (sym in MarketCatalog.QUICK_PRESETS.take(6)) {
                    val isSel = cleanSym.equals(sym, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) IndigoPrimary else OceanBgCardAlt)
                            .clickable {
                                symbolInput = sym
                                val px = quotesMap[sym]?.priceUsd ?: MarketCatalog.getBaselinePrice(sym)
                                val factor = if (triggerCondition == "AT_OR_ABOVE") 1.05 else 0.97
                                targetPriceInput = formatEditablePrice(px * factor)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = sym,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Book Snap (BID / MID / ASK) + % Target Offset Pills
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
                    Triple("BID", bidPx, EmeraldGreen),
                    Triple("MID", midPx, SeafoamCyan),
                    Triple("ASK", askPx, HoneyAmber)
                ).forEach { (snapLabel, snapPx, snapColor) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(OceanBgCardAlt)
                            .border(1.dp, snapColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickable {
                                targetPriceInput = formatEditablePrice(snapPx)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("limit_snap_${snapLabel.lowercase()}_chip")
                    ) {
                        Text(
                            text = snapLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = snapColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            val offsetPcts = if (triggerCondition == "AT_OR_ABOVE") {
                listOf(1.0, 2.0, 5.0, 10.0)
            } else {
                listOf(-1.0, -2.0, -5.0, -10.0)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Target %:",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                for (pct in offsetPcts) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(OceanBgCardAlt)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable {
                                val nextTarget = livePrice * (1.0 + (pct / 100.0))
                                targetPriceInput = formatEditablePrice(nextTarget)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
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

            Spacer(modifier = Modifier.height(8.dp))

            // Primary Inputs Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = symbolInput,
                    onValueChange = { symbolInput = it.uppercase() },
                    label = "Ticker",
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("limit_ticker_input")
                )
                CompactDeskInput(
                    value = targetPriceInput,
                    onValueChange = { targetPriceInput = it },
                    label = "Target $",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("limit_target_price_input")
                )
                if (side == "BUY") {
                    CompactDeskInput(
                        value = usdAmountInput,
                        onValueChange = {
                            usdAmountInput = it
                            if (it.isNotBlank()) unitsInput = ""
                        },
                        label = "USD $",
                        isNumber = true,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("limit_usd_input")
                    )
                    CompactDeskInput(
                        value = trailPctInput,
                        onValueChange = { trailPctInput = it },
                        label = "Trail%",
                        isNumber = true,
                        modifier = Modifier.weight(0.75f)
                    )
                } else {
                    CompactDeskInput(
                        value = unitsInput,
                        onValueChange = {
                            unitsInput = it
                            if (it.isNotBlank()) sellAllSelected = false
                        },
                        label = "Shares",
                        isNumber = true,
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("limit_units_input")
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sellAllSelected) CoralRed else OceanBgInput)
                            .border(
                                1.dp,
                                if (sellAllSelected) CoralRed else OceanBorderSubtle,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                sellAllSelected = !sellAllSelected
                                if (sellAllSelected) {
                                    unitsInput = ""
                                    usdAmountInput = ""
                                }
                            }
                            .testTag("limit_sell_all_toggle")
                    ) {
                        Text(
                            text = if (sellAllSelected) "SELL 100%" else "PARTIAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (side == "SELL") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if ((heldPos?.quantity ?: 0.0) > 0.0) {
                        "Held $cleanSym: ${FormatUtils.formatUnits(heldPos!!.quantity)} sh (Avg ${FormatUtils.formatPriceUsd(heldPos.entryPriceUsd)})"
                    } else {
                        "Tip: You currently hold 0 sh of $cleanSym (sell executes once shares are held)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val parsedTarget = targetPriceInput.toDoubleOrNull() ?: 0.0
            val condArrow = if (triggerCondition == "AT_OR_ABOVE") ">=" else "<="
            DeskActionButton(
                label = if (parsedTarget > 0.0) {
                    "ARM $side $cleanSym @ $condArrow ${FormatUtils.formatPriceUsd(parsedTarget)}"
                } else {
                    "ARM TARGET $side ORDER"
                },
                bgColor = accentColor,
                onClick = {
                    val targetPx = targetPriceInput.toDoubleOrNull() ?: 0.0
                    val usd = usdAmountInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                    val units = unitsInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                    val trail = trailPctInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
                    onPlaceLimitOrder(
                        cleanSym,
                        side,
                        triggerCondition,
                        targetPx,
                        usd,
                        units,
                        side == "SELL" && sellAllSelected && units == null && usd == null,
                        trail
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("arm_limit_order_button")
            )
        }
    }
}

@Composable
fun LimitOrderRowCard(
    order: LimitOrder,
    quote: MarketQuoteSummary?,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onOpenStockWindow: () -> Unit
) {
    val livePx = quote?.priceUsd ?: MarketCatalog.getBaselinePrice(order.symbol)
    val distPct = if (livePx > 0.0 && order.targetPriceUsd > 0.0) {
        ((order.targetPriceUsd - livePx) / livePx) * 100.0
    } else 0.0

    val sideColor = if (order.side == "BUY") EmeraldGreen else CoralRed
    val statusColor = when (order.status) {
        "ACTIVE" -> SeafoamCyan
        "FILLED" -> EmeraldGreen
        else -> SlateTextSecondary
    }
    val condSym = if (order.triggerCondition == "AT_OR_ABOVE") ">=" else "<="

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (order.status == "ACTIVE") sideColor.copy(alpha = 0.45f) else OceanBorderSubtle,
                RoundedCornerShape(14.dp)
            )
            .clickable { onOpenStockWindow() }
            .testTag("limit_order_row_${order.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetLogoIcon(symbol = order.symbol, size = 26.dp)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(sideColor.copy(alpha = 0.2f))
                            .border(1.dp, sideColor, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${order.side} LIMIT",
                            style = MaterialTheme.typography.labelSmall,
                            color = sideColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${order.symbol} @ $condSym ${FormatUtils.formatPriceUsd(order.targetPriceUsd)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(order.symbol))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(OceanBgCardAlt)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = order.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val sizeText = when {
                    order.sellAll -> "100% Position"
                    order.orderUnits > 0.0 -> "${FormatUtils.formatUnits(order.orderUnits)} sh"
                    else -> "$${"%.2f".format(order.orderUsdAmount)}"
                }
                val liveInfo = if (order.status == "FILLED" && order.executedPriceUsd > 0.0) {
                    "Filled @ ${FormatUtils.formatPriceUsd(order.executedPriceUsd)} (${order.executedTimeLabel})"
                } else {
                    "Live ${FormatUtils.formatPriceUsd(livePx)} (${"%+.2f".format(distPct)}% from target • ${abs(distPct).let { "%.2f".format(it) }}% gap)"
                }
                Text(
                    text = "Size: $sizeText • $liveInfo",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (order.status != "FILLED") {
                    Switch(
                        checked = order.status == "ACTIVE",
                        onCheckedChange = { onToggleActive() }
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OceanBgCardAlt)
                        .clickable { onDelete() }
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete Target Order",
                        tint = CoralRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

fun formatEditablePrice(price: Double): String {
    return when {
        price <= 0.0 -> "100.00"
        price < 0.1 -> "%.4f".format(price)
        price < 2.0 -> "%.3f".format(price)
        else -> "%.2f".format(price)
    }
}
