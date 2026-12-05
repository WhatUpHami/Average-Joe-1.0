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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AccountAssetTotals
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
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
import kotlin.math.max
import kotlin.math.min

private val POPULAR_EXCHANGE_CRYPTOS = listOf("BTC", "ETH", "SOL", "XRP", "DOGE", "AVAX", "LINK", "ADA")

@Composable
fun ExchangeToCryptoModalDialog(
    account: UserAccount,
    assetTotals: AccountAssetTotals,
    quotesMap: Map<String, MarketQuoteSummary>,
    fxRates: Map<String, Double>,
    initialCryptoSymbol: String = "BTC",
    onDismiss: () -> Unit,
    onExecuteExchange: (fromCurrency: SupportedCurrency, toCryptoSymbol: String, amountInCurrency: Double) -> Unit
) {
    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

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
                .border(1.5.dp, SeafoamCyan.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .testTag("exchange_to_crypto_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.CurrencyExchange,
                            contentDescription = "Exchange Money to Crypto",
                            tint = SeafoamCyan
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "EXCHANGE MONEY TO CRYPTO",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Convert cash (USD, EUR, GBP, JPY, CAD) directly into crypto",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_exchange_crypto_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Exchange Dialog",
                            tint = SnowTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Account Totals Summary Strip inside modal
                AccountAssetSplitBanner(
                    assetTotals = assetTotals,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates
                )

                Spacer(modifier = Modifier.height(10.dp))

                ExchangeCashToCryptoCard(
                    account = account,
                    quotesMap = quotesMap,
                    fxRates = fxRates,
                    initialCryptoSymbol = initialCryptoSymbol,
                    onExecuteExchange = { fromCurr, sym, amt ->
                        onExecuteExchange(fromCurr, sym, amt)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
fun AccountAssetSplitBanner(
    assetTotals: AccountAssetTotals,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgInput,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            .testTag("account_asset_split_banner")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CRYPTO (${assetTotals.cryptoHeldCount}) • ${"%.0f".format(assetTotals.cryptoSharePct)}% wt",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(assetTotals.cryptoTotalUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.labelLarge,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.cryptoNetGainPct)}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "STOCKS (${assetTotals.stockHeldCount}) • ${"%.0f".format(assetTotals.stockSharePct)}% wt",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(assetTotals.stockTotalUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.labelLarge,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(assetTotals.stockNetGainPct)}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed
                    )
                }

                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = "TRADABLE CASH",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(assetTotals.cashUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${"%.0f".format(assetTotals.cashSharePct)}% ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }

            HorizontalDivider(color = OceanBorderSubtle, thickness = 1.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HoneyAmber.copy(alpha = 0.08f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("asset_split_vault_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked 10% Gains Vault",
                        tint = HoneyAmber,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "10% GAINS VAULT (LOCKED • NON-TRADABLE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = FormatUtils.formatCurrency(assetTotals.lockedGainsVaultUsd, displayCurrency, fxRates),
                    style = MaterialTheme.typography.labelLarge,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )
            }

            if (assetTotals.jointBotAccountEnabled ||
                assetTotals.cryptoBotCashUsd > 0.01 ||
                assetTotals.expertBotCashUsd > 0.01 ||
                assetTotals.jointBotCashUsd > 0.01
            ) {
                HorizontalDivider(color = OceanBorderSubtle, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(IndigoPrimary.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("asset_split_bot_pools_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (assetTotals.jointBotAccountEnabled) {
                            "Joint Pool ${FormatUtils.formatCurrency(assetTotals.jointBotCashUsd, displayCurrency, fxRates)} • Wallet ${FormatUtils.formatCurrency(assetTotals.mainWalletCashUsd, displayCurrency, fxRates)}"
                        } else {
                            "Crypto Pool ${FormatUtils.formatCurrency(assetTotals.cryptoBotCashUsd, displayCurrency, fxRates)} • Expert ${FormatUtils.formatCurrency(assetTotals.expertBotCashUsd, displayCurrency, fxRates)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "C:${FormatUtils.formatSignedCurrency(assetTotals.cryptoBotIncomeUsd, displayCurrency, fxRates)} E:${FormatUtils.formatSignedCurrency(assetTotals.expertBotIncomeUsd, displayCurrency, fxRates)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExchangeCashToCryptoCard(
    account: UserAccount,
    quotesMap: Map<String, MarketQuoteSummary>,
    fxRates: Map<String, Double>,
    initialCryptoSymbol: String = "BTC",
    onExecuteExchange: (fromCurrency: SupportedCurrency, toCryptoSymbol: String, amountInCurrency: Double) -> Unit
) {
    var fromCurrency by remember { mutableStateOf(SupportedCurrency.USD) }
    var targetCryptoInput by remember(initialCryptoSymbol) {
        mutableStateOf(MarketCatalog.cleanSymbol(initialCryptoSymbol).ifBlank { "BTC" })
    }
    var amountInput by remember { mutableStateOf("100") }

    val balances = mapOf(
        SupportedCurrency.USD to account.cashUsd,
        SupportedCurrency.EUR to account.cashEur,
        SupportedCurrency.GBP to account.cashGbp,
        SupportedCurrency.JPY to account.cashJpy,
        SupportedCurrency.CAD to account.cashCad
    )
    val availableFromBalance = balances[fromCurrency] ?: 0.0
    val fromRate = (fxRates[fromCurrency.code] ?: fromCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
    val cleanTarget = MarketCatalog.cleanSymbol(targetCryptoInput).ifBlank { "BTC" }
    val targetPriceUsd = quotesMap[cleanTarget]?.priceUsd ?: MarketCatalog.getBaselinePrice(cleanTarget)

    val rawAmt = amountInput.toDoubleOrNull() ?: 0.0
    val rawUsdEq = rawAmt / fromRate
    val feeRate = (account.feePercent / 100.0).coerceAtLeast(0.0)
    val maxGrossLimitUsd = if (account.maxBuyTrade > 0.0) account.maxBuyTrade * (1.0 + feeRate) else rawUsdEq
    val effGrossUsd = min(rawUsdEq, maxGrossLimitUsd)
    val netAllocUsd = effGrossUsd / (1.0 + feeRate)
    val estFeeUsd = netAllocUsd * feeRate
    val estCryptoUnits = if (targetPriceUsd > 0.0) netAllocUsd / targetPriceUsd else 0.0
    val isCappedByLimit = account.maxBuyTrade > 0.0 && rawUsdEq > maxGrossLimitUsd + 0.01

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("exchange_cash_to_crypto_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "EXCHANGE MONEY -> CRYPTO",
                style = MaterialTheme.typography.labelLarge,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Spend any wallet currency directly into live Kraken crypto pairs",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Source Money Currency Selector
            Text(
                text = "1. FROM CASH CURRENCY (Avail: ${fromCurrency.symbol}${"%,.2f".format(availableFromBalance)} ${fromCurrency.code})",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(5.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (c in SupportedCurrency.entries) {
                    val bal = balances[c] ?: 0.0
                    val selected = fromCurrency == c
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                            .border(1.dp, if (selected) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { fromCurrency = c }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                            .testTag("exchange_from_curr_${c.code}")
                    ) {
                        Column {
                            Text(
                                text = c.code,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SeafoamCyan else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${c.symbol}${"%.2f".format(bal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bal > 0.0) EmeraldGreen else SlateTextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Target Crypto Selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "2. INTO CRYPTOCURRENCY (Live: ${FormatUtils.formatPriceUsd(targetPriceUsd)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                ExchangeTagPill(exchange = "KRAKEN")
            }
            Spacer(modifier = Modifier.height(5.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (coin in POPULAR_EXCHANGE_CRYPTOS) {
                    val selected = cleanTarget.equals(coin, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) EmeraldGreen else OceanBgCardAlt)
                            .clickable { targetCryptoInput = coin }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("exchange_to_coin_$coin")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssetLogoIcon(symbol = coin, size = 18.dp)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = coin,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Amount + Custom Crypto Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactDeskInput(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = "Amount (${fromCurrency.code})",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("exchange_amount_input")
                )
                CompactDeskInput(
                    value = targetCryptoInput,
                    onValueChange = { targetCryptoInput = it.uppercase() },
                    label = "Crypto Ticker",
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("exchange_crypto_ticker_input")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Amount / Percentage Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val maxCapFromCurr = if (account.maxBuyTrade > 0.0) {
                    min(availableFromBalance, account.maxBuyTrade * (1.0 + feeRate) * fromRate)
                } else {
                    availableFromBalance
                }
                val presets = listOf(
                    "25" to (25.0 * fromRate),
                    "50" to (50.0 * fromRate),
                    "100" to (100.0 * fromRate),
                    "50%" to max(0.0, availableFromBalance * 0.5),
                    "MAX" to max(0.0, maxCapFromCurr)
                )
                for ((label, presetVal) in presets) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(OceanBgCardAlt)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(7.dp))
                            .clickable {
                                amountInput = "%.2f".format(presetVal)
                            }
                            .padding(vertical = 6.dp)
                    ) {
                        Text(
                            text = if (label == "50%" || label == "MAX") label else "${fromCurrency.symbol}${label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Conversion Preview Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "CONVERSION PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AssetLogoIcon(symbol = cleanTarget, size = 20.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${fromCurrency.symbol}${"%.2f".format(rawAmt)} ${fromCurrency.code} -> ≈ ${FormatUtils.formatUnits(estCryptoUnits)} $cleanTarget",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Est. Net: \$${"%.2f".format(netAllocUsd)} USD • Fee: \$${"%.2f".format(estFeeUsd)}${if (isCappedByLimit) " • Capped at \$${"%.0f".format(account.maxBuyTrade)} max buy" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCappedByLimit) HoneyAmber else SlateTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DeskActionButton(
                label = "EXCHANGE ${fromCurrency.code} -> $cleanTarget NOW",
                bgColor = EmeraldGreen,
                onClick = {
                    val amt = amountInput.toDoubleOrNull() ?: 0.0
                    onExecuteExchange(fromCurrency, cleanTarget, amt)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("execute_exchange_to_crypto_button")
            )
        }
    }
}
