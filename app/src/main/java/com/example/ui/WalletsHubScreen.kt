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
import com.example.data.FormatUtils
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.ui.theme.*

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
    onSyncKrakenBalances: () -> Unit = {}
) {
    BackHandler { onNavigateBack() }
    var allocationAmtInput by remember { mutableStateOf("100.00") }
    var allocationTarget by remember { mutableStateOf("SAVINGS_VAULT") } // "SAVINGS_VAULT" or "CRYPTO_STOCKS"

    var withdrawAmtInput by remember { mutableStateOf("250.00") }
    var withdrawalMethod by remember { mutableStateOf("Venmo") } // "Venmo" or "Crypto Wallet"
    var destinationInput by remember { mutableStateOf("@my-tycoon-venmo") }

    val cashUsd = account.cashUsd.coerceAtLeast(0.0)
    val vaultUsd = account.lockedGainsVaultUsd.coerceAtLeast(0.0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(40.dp)
                            .background(OceanBgCardAlt, RoundedCornerShape(10.dp))
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = SnowTextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "🏦 WALLETS & CAPITAL ALLOCATION",
                            style = MaterialTheme.typography.titleMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Manage Cash, Savings Vault & Crypto/Venmo Payouts",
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
                shape = RoundedCornerShape(18.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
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
                                    text = "UNIFIED TRADING WALLET & VAULT",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (krakenLiveMode) {
                                        "KRAKEN LIVE ($krakenTransportStatus) • Synced $lastKrakenSyncLabel"
                                    } else {
                                        "PAPER WALLET • Sync $lastKrakenSyncLabel"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (krakenLiveMode) EmeraldGreen else SlateTextSecondary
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
                        Column {
                            Text(
                                text = if (krakenLiveMode) "KRAKEN SPOT CASH" else "AVAILABLE CASH",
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
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "SAVINGS VAULT", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(text = FormatUtils.formatCurrency(vaultUsd, displayCurrency, fxRates), style = MaterialTheme.typography.titleMedium, color = HoneyAmber, fontWeight = FontWeight.Bold)
                        }
                    }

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

        // Capital Allocation Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, IndigoPrimary, RoundedCornerShape(16.dp))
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
                        text = "Transfer cash from wallet to Savings Vault or deploy into Crypto & Stocks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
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
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) SeafoamCyan.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(1.dp, if (sel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { allocationTarget = key }
                                    .padding(vertical = 10.dp)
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
                        label = { Text("Allocation Amount (USD)", color = SlateTextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SeafoamCyan,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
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
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldGreen.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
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
                        text = "Transfer cash out of your trading wallet directly to your Venmo handle or external Crypto Wallet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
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
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) EmeraldGreen.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(1.dp, if (sel) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        withdrawalMethod = m
                                        destinationInput = if (m == "Venmo") "@my-tycoon-venmo" else "0x71C...CryptoWallet"
                                    }
                                    .padding(vertical = 9.dp)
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
                        label = { Text("Withdrawal Amount (USD)", color = SlateTextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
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
