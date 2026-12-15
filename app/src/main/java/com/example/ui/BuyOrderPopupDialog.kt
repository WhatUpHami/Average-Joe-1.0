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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BotFundingSource
import com.example.data.FormatUtils
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenPairSpec
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.SupportedCurrency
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
import java.util.Locale

data class BuyOrderTicketRequest(
    val symbol: String,
    val initialUsdAmount: Double = 50.0,
    val sourceLabel: String = "Trading Desk",
    val fundingSource: BotFundingSource = BotFundingSource.DESK,
    val defaultTrailingStopEnabled: Boolean = true,
    val defaultTrailingStopPct: Double = 2.0,
    val defaultTargetGainPct: Double = 4.5,
    val defaultStopLossPct: Double = 2.5,
    val defaultHoldMode: String = "AUTO" // "QUICK_SELL", "SWING", "LONG_HOLD", "AUTO"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuyOrderPopupDialog(
    ticket: BuyOrderTicketRequest,
    quote: MarketQuoteSummary?,
    availableCashUsd: Double,
    maxBuyLimitUsd: Double,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onDismiss: () -> Unit,
    onConfirmMarketBuy: (
        symbol: String,
        usdAmount: Double,
        armTrailingStop: Boolean,
        trailingStopPct: Double,
        targetGainPct: Double,
        stopLossPct: Double,
        holdModeLabel: String,
        manualOnlyLock: Boolean,
        fundingSource: BotFundingSource
    ) -> Unit,
    onConfirmLimitBuy: (
        symbol: String,
        limitPriceUsd: Double,
        usdAmount: Double,
        unitsAmount: Double
    ) -> Unit,
    krakenLiveMode: Boolean = false,
    krakenPairSpec: KrakenPairSpec? = null,
    feePercent: Double = 0.0
) {
    val cleanSym = MarketCatalog.cleanSymbol(ticket.symbol)
    val isCrypto = MarketCatalog.isCryptoSymbol(cleanSym)
    val livePrice = quote?.priceUsd?.takeIf { it > 0.0 } ?: MarketCatalog.getBaselinePrice(cleanSym)
    val bidPx = quote?.bidPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCrypto) 0.9994 else 0.9996)
    val askPx = quote?.askPriceUsd?.takeIf { it > 0.0 } ?: (livePrice * if (isCrypto) 1.0006 else 1.0004)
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
    val venueLabel = when {
        isCrypto && krakenLiveMode -> "Kraken Live Spot"
        isCrypto -> "Kraken Paper Spot"
        KrakenExchangeClient.supportsTokenizedEquity(cleanSym) -> "Kraken xStocks / Alpaca"
        else -> "Alpaca Equities"
    }

    var orderType by remember(ticket) { mutableStateOf("MARKET") } // MARKET or LIMIT
    var sizingMode by remember(ticket) { mutableStateOf("USD") } // USD or UNITS
    var usdInput by remember(ticket) {
        mutableStateOf("%.2f".format(Locale.US, ticket.initialUsdAmount.coerceAtLeast(1.0)))
    }
    var unitsInput by remember(ticket) {
        val initUnits = if (livePrice > 0.0) ticket.initialUsdAmount / livePrice else 1.0
        mutableStateOf("%.4f".format(Locale.US, initUnits))
    }
    var limitPriceInput by remember(ticket) {
        mutableStateOf("%.2f".format(Locale.US, livePrice * 0.99))
    }

    var selectedHoldHorizon by remember(ticket) {
        mutableStateOf(
            when (ticket.defaultHoldMode) {
                "LONG_HOLD" -> "LONG_HOLD"
                "QUICK_SELL" -> "QUICK_SELL"
                else -> if (isCrypto) "QUICK_SELL" else "SWING"
            }
        )
    }

    var armTrailingStop by remember(ticket) { mutableStateOf(ticket.defaultTrailingStopEnabled) }
    var trailingPctInput by remember(ticket) {
        mutableStateOf("%.1f".format(Locale.US, ticket.defaultTrailingStopPct))
    }
    var enableTakeProfit by remember(ticket) { mutableStateOf(true) }
    var targetGainPctInput by remember(ticket) {
        mutableStateOf("%.1f".format(Locale.US, ticket.defaultTargetGainPct))
    }
    var stopLossPctInput by remember(ticket) {
        mutableStateOf("%.1f".format(Locale.US, ticket.defaultStopLossPct))
    }
    var lockManualOnly by remember(ticket) { mutableStateOf(false) }

    val parsedUsd = usdInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedUnits = unitsInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val effectiveUsd = if (sizingMode == "USD") parsedUsd else (parsedUnits * livePrice)
    val effectiveUnits = if (sizingMode == "UNITS") parsedUnits else if (livePrice > 0.0) parsedUsd / livePrice else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingCartCheckout,
                        contentDescription = "Buy Order Options",
                        tint = EmeraldGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "BUY ORDER TICKET • $cleanSym",
                            style = MaterialTheme.typography.titleMedium,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${ticket.sourceLabel} • Live Price: ${FormatUtils.formatPriceUsd(livePrice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Available Cash & Live Quote Strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isCrypto && krakenLiveMode) "Kraken Live Spot Cash" else "Available Wallet Cash",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = FormatUtils.formatCurrency(availableCashUsd, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isCrypto) "Kraken Crypto Pair" else "Stock / ETF Asset",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = "Max Trade Cap: $${"%.0f".format(Locale.US, maxBuyLimitUsd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bid ${FormatUtils.formatPriceUsd(bidPx)} • Ask ${FormatUtils.formatPriceUsd(askPx)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = "Spread ${"%.1f".format(Locale.US, spreadBps)} bps • $venueLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = spreadColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("buy_popup_spread_badge")
                            )
                        }
                        if (isCrypto && krakenLiveMode) {
                            val minUsd = maxOf(1.0, krakenPairSpec?.costMin ?: 0.0, (krakenPairSpec?.orderMin ?: 0.0) * livePrice)
                            val minUnitText = if ((krakenPairSpec?.orderMin ?: 0.0) > 0.0) {
                                " • ${FormatUtils.formatUnits(krakenPairSpec!!.orderMin)} $cleanSym"
                            } else {
                                ""
                            }
                            Text(
                                text = "Kraken Min: ~$${"%.2f".format(Locale.US, minUsd)}$minUnitText • Auto-bumps if cash allows, else blocks",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                modifier = Modifier
                                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                                    .testTag("buy_popup_kraken_min_info")
                            )
                        }
                    }
                }

                // 1. Order Execution Type: Market vs Limit
                Text(
                    text = "1. ORDER EXECUTION TYPE",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("MARKET" to "⚡ MARKET BUY (Instant)", "LIMIT" to "🎯 LIMIT ORDER (Target Price)").forEach { (key, label) ->
                        val selected = orderType == key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) EmeraldGreen else OceanBgInput)
                                .border(1.dp, if (selected) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { orderType = key }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                                .testTag("buy_popup_type_${key.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (orderType == "LIMIT") {
                    OutlinedTextField(
                        value = limitPriceInput,
                        onValueChange = { limitPriceInput = it },
                        label = { Text("Limit Trigger Price (USD)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SeafoamCyan,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary,
                            focusedContainerColor = OceanBgInput,
                            unfocusedContainerColor = OceanBgInput
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("buy_popup_limit_price_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Snap:",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        listOf(
                            Triple("BID", bidPx, EmeraldGreen),
                            Triple("MID", midPx, SeafoamCyan),
                            Triple("ASK", askPx, HoneyAmber)
                        ).forEach { (snapLabel, snapPrice, snapColor) ->
                            val decimals = if (snapPrice < 1.0) 4 else 2
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, snapColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .clickable {
                                        limitPriceInput = "%.${decimals}f".format(Locale.US, snapPrice)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("buy_popup_snap_${snapLabel.lowercase()}")
                            ) {
                                Text(
                                    text = "$snapLabel ${FormatUtils.formatPriceUsd(snapPrice)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = snapColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 2. Trade Sizing Mode (Dollars vs Shares/Coins) & Quick Presets
                Text(
                    text = "2. POSITION SIZE & ALLOCATION",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "USD" to "💵 BY DOLLAR AMOUNT ($)",
                        "UNITS" to if (isCrypto) "🪙 BY COIN UNITS" else "📈 BY SHARE COUNT"
                    ).forEach { (mode, label) ->
                        val selected = sizingMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) IndigoPrimary else OceanBgInput)
                                .border(1.dp, if (selected) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { sizingMode = mode }
                                .padding(vertical = 7.dp, horizontal = 6.dp)
                                .testTag("buy_popup_sizing_${mode.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SeafoamCyan else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (sizingMode == "USD") {
                    OutlinedTextField(
                        value = usdInput,
                        onValueChange = {
                            usdInput = it
                            val v = it.toDoubleOrNull() ?: 0.0
                            if (livePrice > 0.0) {
                                unitsInput = "%.4f".format(Locale.US, v / livePrice)
                            }
                        },
                        label = { Text("Buy Amount in USD ($)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary,
                            focusedContainerColor = OceanBgInput,
                            unfocusedContainerColor = OceanBgInput
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("buy_popup_usd_input")
                    )
                } else {
                    OutlinedTextField(
                        value = unitsInput,
                        onValueChange = {
                            unitsInput = it
                            val u = it.toDoubleOrNull() ?: 0.0
                            usdInput = "%.2f".format(Locale.US, u * livePrice)
                        },
                        label = { Text("Quantity (${if (isCrypto) "Coins" else "Shares"})", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary,
                            focusedContainerColor = OceanBgInput,
                            unfocusedContainerColor = OceanBgInput
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("buy_popup_units_input")
                    )
                }

                // Quick Dollar & % of Cash chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "$10" to 10.0,
                        "$25" to 25.0,
                        "$50" to 50.0,
                        "$100" to 100.0,
                        "$250" to 250.0,
                        "25% Cash" to (availableCashUsd * 0.25).coerceAtLeast(5.0),
                        "50% Cash" to (availableCashUsd * 0.50).coerceAtLeast(5.0),
                        "Max Cap" to minOf(availableCashUsd, maxBuyLimitUsd).coerceAtLeast(5.0)
                    )
                    presets.forEach { (chipLabel, amt) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(OceanBgCardAlt)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(7.dp))
                                .clickable {
                                    sizingMode = "USD"
                                    usdInput = "%.2f".format(Locale.US, amt)
                                    if (livePrice > 0.0) {
                                        unitsInput = "%.4f".format(Locale.US, amt / livePrice)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                val estFeeRate = feePercent.coerceAtLeast(0.0) / 100.0
                val halfSpreadRate = spreadBps / 20_000.0
                val estFeeUsd = effectiveUsd * estFeeRate
                val estHalfSpreadUsd = if (orderType == "LIMIT") 0.0 else effectiveUsd * halfSpreadRate
                val estFrictionUsd = estFeeUsd + estHalfSpreadUsd
                val refFillPx = if (orderType == "LIMIT") {
                    limitPriceInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: midPx
                } else {
                    askPx
                }
                val breakEvenPx = refFillPx * (1.0 + estFeeRate + if (orderType == "LIMIT") 0.0 else halfSpreadRate)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldGreen.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .testTag("buy_popup_net_fill_preview")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Est. Net Fill: $${"%.2f".format(Locale.US, effectiveUsd)} ≈ ${FormatUtils.formatUnits(effectiveUnits)} $cleanSym",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Est. Friction (Fee + Slippage): -$${"%.2f".format(Locale.US, estFrictionUsd)} • Break-Even: ${FormatUtils.formatPriceUsd(breakEvenPx)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                // 3. Trade Strategy Horizon (Quick Sell vs Swing vs Long Hold)
                Text(
                    text = "3. HOLD STRATEGY & EXIT HORIZON",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("QUICK_SELL", "⚡ QUICK SELL", Pair(1.8, 1.0)),
                        Triple("SWING", "🌊 SWING HOLD", Pair(5.0, 2.0)),
                        Triple("LONG_HOLD", "💎 LONG HOLD", Pair(14.0, 3.8))
                    ).forEach { (key, label, defaults) ->
                        val selected = selectedHoldHorizon == key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) IndigoPrimary else OceanBgInput)
                                .border(
                                    1.dp,
                                    if (selected) HoneyAmber else OceanBorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    selectedHoldHorizon = key
                                    targetGainPctInput = "%.1f".format(Locale.US, defaults.first)
                                    trailingPctInput = "%.1f".format(Locale.US, defaults.second)
                                    stopLossPctInput = "%.1f".format(Locale.US, (defaults.second * 1.25).coerceAtLeast(1.2))
                                }
                                .padding(vertical = 7.dp, horizontal = 4.dp)
                                .testTag("buy_popup_horizon_${key.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) HoneyAmber else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 4. Risk & Profit Protection Options
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "4. RISK & PROFIT PROTECTION OPTIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Arm Auto Trailing Stop-Loss",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Automatically follows new price highs and locks profit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Switch(
                                checked = armTrailingStop,
                                onCheckedChange = { armTrailingStop = it },
                                modifier = Modifier.testTag("buy_popup_trailing_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = trailingPctInput,
                                onValueChange = { trailingPctInput = it },
                                label = { Text("Trail Stop %", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                enabled = armTrailingStop,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SeafoamCyan,
                                    unfocusedBorderColor = OceanBorderSubtle,
                                    focusedTextColor = SnowTextPrimary,
                                    unfocusedTextColor = SnowTextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("buy_popup_trail_pct_input")
                            )
                            OutlinedTextField(
                                value = targetGainPctInput,
                                onValueChange = { targetGainPctInput = it },
                                label = { Text("Take-Profit %", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                enabled = enableTakeProfit,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldGreen,
                                    unfocusedBorderColor = OceanBorderSubtle,
                                    focusedTextColor = SnowTextPrimary,
                                    unfocusedTextColor = SnowTextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("buy_popup_tp_pct_input")
                            )
                            OutlinedTextField(
                                value = stopLossPctInput,
                                onValueChange = { stopLossPctInput = it },
                                label = { Text("Stop-Loss %", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CoralRed,
                                    unfocusedBorderColor = OceanBorderSubtle,
                                    focusedTextColor = SnowTextPrimary,
                                    unfocusedTextColor = SnowTextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("buy_popup_sl_pct_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Manual-Only Position Lock (Block AI Auto-Sell)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "When ON, 24/7 AI bots cannot sell this position without you",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Switch(
                                checked = lockManualOnly,
                                onCheckedChange = { lockManualOnly = it },
                                modifier = Modifier.testTag("buy_popup_manual_lock_switch")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = if (orderType == "LIMIT") {
                    "PLACE LIMIT BUY ($${"%.2f".format(Locale.US, effectiveUsd)})"
                } else {
                    "CONFIRM BUY ($${"%.2f".format(Locale.US, effectiveUsd)})"
                },
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = {
                    val finalUsd = effectiveUsd.coerceAtLeast(1.0)
                    val trailPct = (trailingPctInput.toDoubleOrNull() ?: ticket.defaultTrailingStopPct).coerceIn(0.3, 35.0)
                    val tpPct = if (enableTakeProfit) {
                        (targetGainPctInput.toDoubleOrNull() ?: ticket.defaultTargetGainPct).coerceIn(0.4, 200.0)
                    } else {
                        0.0
                    }
                    val slPct = (stopLossPctInput.toDoubleOrNull() ?: ticket.defaultStopLossPct).coerceIn(0.4, 50.0)
                    if (orderType == "LIMIT") {
                        val limPx = (limitPriceInput.toDoubleOrNull() ?: livePrice).coerceAtLeast(0.0001)
                        onConfirmLimitBuy(cleanSym, limPx, finalUsd, effectiveUnits.coerceAtLeast(0.0001))
                    } else {
                        onConfirmMarketBuy(
                            cleanSym,
                            finalUsd,
                            armTrailingStop,
                            trailPct,
                            tpPct,
                            slPct,
                            selectedHoldHorizon,
                            lockManualOnly,
                            ticket.fundingSource
                        )
                    }
                },
                modifier = Modifier.testTag("buy_popup_confirm_button")
            )
        },
        dismissButton = {
            DeskActionButton(
                label = "CANCEL",
                bgColor = OceanBgCardAlt,
                textColor = SnowTextPrimary,
                onClick = onDismiss,
                modifier = Modifier.testTag("buy_popup_cancel_button")
            )
        }
    )
}
