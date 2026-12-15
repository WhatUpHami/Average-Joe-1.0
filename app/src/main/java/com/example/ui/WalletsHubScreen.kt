package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BotAccountLedger
import com.example.data.CapitalModeSplits
import com.example.data.FormatUtils
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.ui.theme.*
import java.util.Locale

import androidx.compose.foundation.shape.CircleShape
import com.example.data.CrossBrokerAllocationState
import com.example.data.CrossBrokerTransferDirection
import com.example.data.CrossBrokerTransferRail
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.PrometheusDisciplineSnapshot
import com.example.data.PrometheusPersonalityState

@Composable
fun WalletsHubScreen(
    account: UserAccount,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onWithdrawCash: (amountUsd: Double, destinationAddress: String, method: String) -> Unit,
    onAllocateCapital: (amountUsd: Double, targetType: String) -> Unit,
    onNavigateBack: () -> Unit,
    krakenLiveMode: Boolean = false,
    krakenTransportStatus: String = "REST Ready",
    lastKrakenSyncLabel: String = "Not synced",
    onSyncKrakenBalances: () -> Unit = {},
    pooledCryptoDollarUsd: Double = 0.0,
    capitalSplits: CapitalModeSplits? = null,
    crossBrokerAllocation: CrossBrokerAllocationState = CrossBrokerAllocationState(),
    personalityState: PrometheusPersonalityState = PrometheusPersonalityState(),
    disciplineSnapshot: PrometheusDisciplineSnapshot = PrometheusDisciplineSnapshot(),
    drawdownBreakerState: DrawdownCircuitBreakerState = DrawdownCircuitBreakerState(),
    krakenXStocksEnabled: Boolean = false,
    onToggleKrakenXStocks: () -> Unit = {},
    onExecuteCrossBrokerTransfer: (
        direction: CrossBrokerTransferDirection,
        rail: CrossBrokerTransferRail,
        amountUsd: Double,
        assetSymbol: String,
        destinationOrKey: String
    ) -> Unit = { _, _, _, _, _ -> }
) {
    BackHandler { onNavigateBack() }
    val resolvedSplits = remember(account, krakenLiveMode, pooledCryptoDollarUsd, capitalSplits) {
        if (capitalSplits != null) {
            capitalSplits
        } else {
            val baseSplits = BotAccountLedger.computeCapitalModeSplits(
                account = account,
                krakenLiveMode = krakenLiveMode
            )
            if (!baseSplits.krakenLiveActive && baseSplits.paperCryptoDollarUsd <= 0.0 && pooledCryptoDollarUsd > 0.0) {
                baseSplits.copy(paperCryptoDollarUsd = pooledCryptoDollarUsd.coerceAtLeast(0.0))
            } else {
                baseSplits
            }
        }
    }

    var allocationAmtInput by remember { mutableStateOf("100.00") }
    var allocationTarget by remember { mutableStateOf("SAVINGS_VAULT") } // "SAVINGS_VAULT" or "CRYPTO_STOCKS"

    var withdrawAmtInput by remember { mutableStateOf("250.00") }
    var withdrawalMethod by remember { mutableStateOf("Venmo") } // "Venmo" or "Crypto Wallet"
    var destinationInput by remember { mutableStateOf("@my-tycoon-venmo") }

    val baseCashUsd = if (resolvedSplits.krakenLiveActive) {
        resolvedSplits.krakenLiveUsdCash
    } else {
        resolvedSplits.paperWalletUsdCash
    }
    val pooledStableUsd = if (resolvedSplits.krakenLiveActive) {
        resolvedSplits.krakenLiveCryptoDollarUsd
    } else {
        resolvedSplits.paperCryptoDollarUsd
    }
    val cashUsd = resolvedSplits.primaryDisplayedWalletCashUsd
    val withdrawableCashUsd = if (resolvedSplits.krakenLiveActive) {
        resolvedSplits.krakenLiveUsdCash
    } else {
        resolvedSplits.paperTotalTradableUsd
    }
    val vaultUsd = account.lockedGainsVaultUsd.coerceAtLeast(0.0)

    DeepOceanBubblesCanvas {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("wallets_hub_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(OceanBgCardAlt)
                                .border(1.dp, OceanBorderSubtle, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = SnowTextPrimary
                            )
                        }
                    Column {
                        Text(
                            text = "WALLETS & CAPITAL ALLOCATION",
                            style = MaterialTheme.typography.titleMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Manage Isolated Live/Paper Balances, Vault & Payouts",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }
        }

        // Wallet Overview Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .testTag("wallet_overview_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalanceWallet,
                                contentDescription = "Wallet Balance",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "TRADING WALLET & VAULT",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (resolvedSplits.krakenLiveActive) {
                                        "KRAKEN LIVE ($krakenTransportStatus) • Synced $lastKrakenSyncLabel"
                                    } else {
                                        "${resolvedSplits.activeRealmLabel} • Sync $lastKrakenSyncLabel"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (resolvedSplits.krakenLiveActive) EmeraldGreen else SlateTextSecondary
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SeafoamCyan)
                                .clickable { onSyncKrakenBalances() }
                                .padding(horizontal = 12.dp)
                                .testTag("wallets_hub_sync_kraken_btn")
                        ) {
                            Text(
                                text = "SYNC LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF04141C),
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (resolvedSplits.krakenLiveActive) "KRAKEN LIVE SPOT CASH" else "TRADABLE PAPER CASH",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = FormatUtils.formatCurrency(cashUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("wallets_hub_cash_value")
                            )
                            if (pooledStableUsd > 0.0) {
                                Text(
                                    text = "USD ${FormatUtils.formatCurrency(baseCashUsd, displayCurrency, fxRates)} + Crypto USD (USDC/USDT) ${FormatUtils.formatCurrency(pooledStableUsd, displayCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "SAVINGS VAULT", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(text = FormatUtils.formatCurrency(vaultUsd, displayCurrency, fxRates), style = MaterialTheme.typography.titleMedium, color = HoneyAmber, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ModeIsolatedBalancesStrip(
                        splits = resolvedSplits,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        includeVaultInPaper = true
                    )

                    if (account.cashEur > 0.0 || account.cashGbp > 0.0 || account.cashJpy > 0.0 || account.cashCad > 0.0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Spot FX: EUR €${"%.2f".format(account.cashEur)} • GBP £${"%.2f".format(account.cashGbp)} • JPY ¥${"%.0f".format(account.cashJpy)} • CAD C$${"%.2f".format(account.cashCad)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan
                        )
                    }
                }
            }
        }

        // Kraken <-> Alpaca Cross-Broker Transfer & xStocks Bridge Card
        item {
            KrakenAlpacaTransferBubbleCard(
                splits = resolvedSplits,
                allocationState = crossBrokerAllocation,
                personality = personalityState,
                discipline = disciplineSnapshot,
                drawdownBreaker = drawdownBreakerState,
                krakenXStocksEnabled = krakenXStocksEnabled,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onToggleKrakenXStocks = onToggleKrakenXStocks,
                onExecuteTransfer = onExecuteCrossBrokerTransfer
            )
        }

        // Capital Allocation Card
        item {
            val parsedAllocUsd = allocationAmtInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, IndigoPrimary.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                    .testTag("capital_allocation_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Allocate Capital",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "ALLOCATE WALLET CAPITAL",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Deploy active capital into Savings Vault or Crypto & Stock bots strictly within its active realm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ModeIsolatedBalancesStrip(
                        splits = resolvedSplits,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val targets = listOf("SAVINGS_VAULT" to "Savings Vault", "CRYPTO_STOCKS" to "Crypto / Stocks")
                        targets.forEach { (key, label) ->
                            val sel = allocationTarget == key
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) SeafoamCyan.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(1.dp, if (sel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { allocationTarget = key }
                                    .padding(horizontal = 8.dp)
                                    .testTag("wallets_alloc_target_${key.lowercase()}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) SnowTextPrimary else SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = allocationAmtInput,
                        onValueChange = { allocationAmtInput = it },
                        label = {
                            Text(
                                "Allocation Amount (USD • Avail ${FormatUtils.formatCurrency(cashUsd, displayCurrency, fxRates)})",
                                color = SlateTextSecondary
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SeafoamCyan,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallets_alloc_amount_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    QuickPercentageFillRow(
                        availableUsd = cashUsd,
                        accentColor = SeafoamCyan,
                        testTagPrefix = "wallets_alloc_pct",
                        onSelectAmount = { amt ->
                            allocationAmtInput = "%.2f".format(Locale.US, amt)
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Allocating ${FormatUtils.formatCurrency(parsedAllocUsd, displayCurrency, fxRates)} -> ${if (allocationTarget == "SAVINGS_VAULT") "Savings Vault" else "Crypto & Stocks"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    DeskActionButton(
                        label = "EXECUTE CAPITAL ALLOCATION",
                        bgColor = SeafoamCyan,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            val amt = allocationAmtInput.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) {
                                onAllocateCapital(amt, allocationTarget)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("execute_allocation_btn")
                    )
                }
            }
        }

        // Crypto Wallet & Venmo Withdrawal Card (No Banks)
        item {
            val parsedWithdrawUsd = withdrawAmtInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldGreen.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .testTag("crypto_venmo_withdrawal_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Savings,
                            contentDescription = "Withdraw Cash",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "WITHDRAW TO CRYPTO WALLET OR VENMO",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Transfer settled cash directly out to Venmo or an external Crypto Wallet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ModeIsolatedBalancesStrip(
                        splits = resolvedSplits,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val methods = listOf("Venmo", "Crypto Wallet")
                        methods.forEach { m ->
                            val sel = withdrawalMethod == m
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) EmeraldGreen.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(1.dp, if (sel) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        withdrawalMethod = m
                                        destinationInput = if (m == "Venmo") "@my-tycoon-venmo" else "0x71C...CryptoWallet"
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("wallets_withdraw_method_${m.lowercase().replace(" ", "_")}")
                            ) {
                                Text(
                                    text = m,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) SnowTextPrimary else SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = withdrawAmtInput,
                        onValueChange = { withdrawAmtInput = it },
                        label = {
                            Text(
                                "Withdrawal Amount (USD • Avail ${FormatUtils.formatCurrency(withdrawableCashUsd, displayCurrency, fxRates)})",
                                color = SlateTextSecondary
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallets_withdraw_amount_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    QuickPercentageFillRow(
                        availableUsd = withdrawableCashUsd,
                        accentColor = EmeraldGreen,
                        testTagPrefix = "wallets_withdraw_pct",
                        onSelectAmount = { amt ->
                            withdrawAmtInput = "%.2f".format(Locale.US, amt)
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Payout Preview: ${FormatUtils.formatCurrency(parsedWithdrawUsd, displayCurrency, fxRates)} via $withdrawalMethod",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = destinationInput,
                        onValueChange = { destinationInput = it },
                        label = { Text(if (withdrawalMethod == "Venmo") "Venmo Username (e.g. @handle)" else "Crypto Wallet Address (BTC/ETH/SOL)", color = SlateTextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    DeskActionButton(
                        label = "TRANSFER TO $withdrawalMethod",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            val amt = withdrawAmtInput.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0 && destinationInput.isNotBlank()) {
                                onWithdrawCash(amt, destinationInput, withdrawalMethod)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("withdraw_crypto_venmo_btn")
                    )
                }
            }
        }
    }
    }
}
