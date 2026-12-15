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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.EndpointProbeStatus
import com.example.data.FormatUtils
import com.example.data.NetworkEndpointResult
import com.example.data.NetworkSweepUiState
import com.example.data.SlippageAndAuditTracker
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.data.WorkerConfigProbeUiState
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GainsVaultReserveCard(
    lockedGainsVaultUsd: Double,
    tradableCashUsd: Double,
    activeCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    biometricLockEnabled: Boolean = false,
    onTransferFromVault: (amountUsd: Double, targetCurrency: SupportedCurrency, ownerConfirmed: Boolean, enteredPin: String) -> Unit = { _, _, _, _ -> },
    vaultReservePct: Double = 30.0,
    outsideAccountName: String = "",
    outsideMethod: String = "",
    onTransferVaultToOutside: (amountUsd: Double, destinationName: String, destinationMethod: String) -> Boolean = { _, _, _ -> false }
) {
    var transferAmtUsdInput by remember(lockedGainsVaultUsd) {
        mutableStateOf(if (lockedGainsVaultUsd >= 1.0) "%.2f".format(lockedGainsVaultUsd * 0.5) else "0.00")
    }
    var targetCurrency by remember { mutableStateOf(activeCurrency) }
    var ownerConfirmed by remember { mutableStateOf(false) }
    var ownerPinInput by remember { mutableStateOf("") }

    var transferDestMode by remember { mutableIntStateOf(0) }
    var selectedOutsideMethod by remember(outsideMethod) {
        mutableStateOf(outsideMethod.ifBlank { "Venmo" })
    }
    var outsideDestName by remember(outsideAccountName) {
        mutableStateOf(outsideAccountName.ifBlank { "@my-venmo-tag" })
    }
    var outsideExportSuccessMsg by remember { mutableStateOf<String?>(null) }

    val combinedCashAndVault = (lockedGainsVaultUsd + tradableCashUsd).coerceAtLeast(0.0)
    val vaultFraction = if (combinedCashAndVault > 0.0) {
        (lockedGainsVaultUsd / combinedCashAndVault).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoneyAmber.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .testTag("gains_vault_reserve_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked Non-Tradable Vault",
                        tint = HoneyAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${vaultReservePct.toInt()}% GAINS RESERVE VAULT",
                        style = MaterialTheme.typography.labelLarge,
                        color = HoneyAmber
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(HoneyAmber.copy(alpha = 0.16f))
                        .border(1.dp, HoneyAmber.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${vaultReservePct.toInt()}% CRYPTO & STOCK SKIM",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = FormatUtils.formatCurrency(lockedGainsVaultUsd, activeCurrency, fxRates),
                style = MaterialTheme.typography.headlineSmall,
                color = SnowTextPrimary,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.testTag("gains_vault_balance_text")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${vaultReservePct.toInt()}% of realized profit from winning trades sweeps automatically into this non-tradable Vault. Transfer funds back to your trading wallet or export out to external savings anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tradable Buying Power: ${FormatUtils.formatCurrency(tradableCashUsd, activeCurrency, fxRates)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan
                )
                Text(
                    text = "Vault Share: ${"%.1f".format(vaultFraction * 100f)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(OceanBgCardAlt)
            ) {
                val cashWeight = (1f - vaultFraction).coerceAtLeast(0.0001f)
                val vaultWeight = vaultFraction.coerceAtLeast(0.0001f)
                if (combinedCashAndVault > 0.0) {
                    Box(
                        modifier = Modifier
                            .weight(cashWeight)
                            .height(8.dp)
                            .background(SeafoamCyan.copy(alpha = 0.7f))
                    )
                    Box(
                        modifier = Modifier
                            .weight(vaultWeight)
                            .height(8.dp)
                            .background(HoneyAmber)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgCardAlt)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (transferDestMode == 0) HoneyAmber else Color.Transparent)
                        .clickable { transferDestMode = 0 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "INTERNAL WALLET",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (transferDestMode == 0) Color(0xFF140E02) else SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (transferDestMode == 1) SeafoamCyan else Color.Transparent)
                        .clickable { transferDestMode = 1 }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "OUTSIDE SAVINGS / VENMO",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (transferDestMode == 1) Color(0xFF04141C) else SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (transferDestMode == 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "OWNER-ONLY VAULT TRANSFER -> MY WALLET",
                            style = MaterialTheme.typography.labelMedium,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        CompactDeskInput(
                            value = transferAmtUsdInput,
                            onValueChange = { transferAmtUsdInput = it },
                            label = "Amount (USD)",
                            isNumber = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_transfer_amount_input")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        QuickPercentageFillRow(
                            availableUsd = lockedGainsVaultUsd,
                            accentColor = HoneyAmber,
                            testTagPrefix = "vault_pct",
                            onSelectAmount = { amt ->
                                transferAmtUsdInput = "%.2f".format(amt)
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Deposit into:",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            for (c in SupportedCurrency.entries) {
                                val selected = targetCurrency == c
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (selected) SeafoamCyan else OceanBgCard)
                                        .clickable { targetCurrency = c }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("vault_target_curr_${c.code}")
                                ) {
                                    Text(
                                        text = "${c.symbol} ${c.code}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color(0xFF04141C) else SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (biometricLockEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            CompactDeskInput(
                                value = ownerPinInput,
                                onValueChange = { ownerPinInput = it },
                                label = "Owner Desk PIN Required",
                                isNumber = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_owner_pin_input")
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ownerConfirmed = !ownerConfirmed }
                                .testTag("vault_owner_confirm_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = ownerConfirmed,
                                onCheckedChange = { ownerConfirmed = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = HoneyAmber,
                                    uncheckedColor = SlateTextSecondary,
                                    checkmarkColor = Color(0xFF140E02)
                                ),
                                modifier = Modifier.testTag("vault_owner_confirm_checkbox")
                            )
                            Text(
                                text = "I confirm I am the account owner manually unlocking Vault funds (never bots).",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        DeskActionButton(
                            label = if (lockedGainsVaultUsd < 0.01) {
                                "VAULT BALANCE $0.00"
                            } else {
                                "TRANSFER TO MY ${targetCurrency.code} WALLET"
                            },
                            bgColor = if (lockedGainsVaultUsd >= 0.01 && ownerConfirmed) EmeraldGreen else OceanBgCard,
                            textColor = if (lockedGainsVaultUsd >= 0.01 && ownerConfirmed) Color(0xFF04141C) else SlateTextSecondary,
                            onClick = {
                                val amt = transferAmtUsdInput.toDoubleOrNull() ?: 0.0
                                onTransferFromVault(amt, targetCurrency, ownerConfirmed, ownerPinInput)
                                if (ownerConfirmed && amt > 0.0 && lockedGainsVaultUsd >= 0.01) {
                                    ownerConfirmed = false
                                    ownerPinInput = ""
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_transfer_submit_button")
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "EXPORT VAULT EARNINGS -> OUTSIDE SAVINGS / VENMO",
                            style = MaterialTheme.typography.labelMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Transfer locked trade profits directly out of the app to your personal external account.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Venmo", "HYSA Savings", "Bank Account", "External Wallet").forEach { method ->
                                val isSel = selectedOutsideMethod == method
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSel) SeafoamCyan else OceanBgCard)
                                        .border(1.dp, if (isSel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { selectedOutsideMethod = method }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = method,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        CompactDeskInput(
                            value = outsideDestName,
                            onValueChange = { outsideDestName = it },
                            label = if (selectedOutsideMethod == "Venmo") "Venmo Handle (@username)" else "$selectedOutsideMethod Account / IBAN",
                            isNumber = false,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        CompactDeskInput(
                            value = transferAmtUsdInput,
                            onValueChange = { transferAmtUsdInput = it },
                            label = "Export Amount ($)",
                            isNumber = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        QuickPercentageFillRow(
                            availableUsd = lockedGainsVaultUsd,
                            accentColor = SeafoamCyan,
                            testTagPrefix = "vault_export_pct",
                            onSelectAmount = { amt ->
                                transferAmtUsdInput = "%.2f".format(amt)
                            }
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ownerConfirmed = !ownerConfirmed },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = ownerConfirmed,
                                onCheckedChange = { ownerConfirmed = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = SeafoamCyan,
                                    uncheckedColor = SlateTextSecondary,
                                    checkmarkColor = Color(0xFF04141C)
                                )
                            )
                            Text(
                                text = "I authorize external payout to $selectedOutsideMethod ($outsideDestName).",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        DeskActionButton(
                            label = if (lockedGainsVaultUsd < 0.01) {
                                "VAULT BALANCE $0.00"
                            } else {
                                "EXPORT TO $selectedOutsideMethod"
                            },
                            bgColor = if (lockedGainsVaultUsd >= 0.01 && ownerConfirmed) SeafoamCyan else OceanBgCard,
                            textColor = if (lockedGainsVaultUsd >= 0.01 && ownerConfirmed) Color(0xFF04141C) else SlateTextSecondary,
                            onClick = {
                                val amt = transferAmtUsdInput.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0 && ownerConfirmed && lockedGainsVaultUsd >= 0.01) {
                                    val ok = onTransferVaultToOutside(amt, outsideDestName, selectedOutsideMethod)
                                    if (ok) {
                                        outsideExportSuccessMsg = "Export of $${"%.2f".format(amt)} to $selectedOutsideMethod successfully initiated!"
                                        ownerConfirmed = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (outsideExportSuccessMsg != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = outsideExportSuccessMsg ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CurrencyBalancePill(
    code: String,
    symbol: String,
    balance: Double
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgCardAlt)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall,
            color = SeafoamCyan
        )
        Text(
            text = if (code == "JPY") {
                "$symbol${"%,.0f".format(balance)}"
            } else {
                "$symbol${"%,.2f".format(balance)}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = SnowTextPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun CloudExecutionAndHeartbeatCard(
    account: UserAccount,
    onSetExecutionMode: (String) -> Unit,
    savedWorkerUrl: String = "",
    workerConfigProbeState: WorkerConfigProbeUiState = WorkerConfigProbeUiState.Idle,
    onRunWorkerConfigCheck: (url: String, token: String) -> Unit = { _, _ -> },
    networkSweepState: NetworkSweepUiState = NetworkSweepUiState.Idle,
    onRunAllNetworkEndpointsTest: (url: String, token: String) -> Unit = { _, _ -> }
) {
    val isCloudMode = account.executionMode.equals("CLOUD", ignoreCase = true)
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var workerUrlInput by remember(savedWorkerUrl) { mutableStateOf(savedWorkerUrl) }
    var workerTokenInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5000L)
            nowEpochMs = System.currentTimeMillis()
        }
    }

    val (heartbeatText, isServerHealthy) = remember(account.serverHeartbeatEpochMs, nowEpochMs) {
        SlippageAndAuditTracker.formatHeartbeatAge(account.serverHeartbeatEpochMs, nowEpochMs)
    }
    val statusColor = when {
        account.serverHeartbeatEpochMs <= 0L -> SlateTextSecondary
        isServerHealthy -> EmeraldGreen
        else -> HoneyAmber
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = OceanBgCard.copy(alpha = 0.94f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isCloudMode) SeafoamCyan.copy(alpha = 0.85f) else OceanBorderSubtle,
                RoundedCornerShape(24.dp)
            )
            .testTag("cloud_execution_heartbeat_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXECUTION OWNERSHIP & CLOUD SERVER",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan
                    )
                    Text(
                        text = if (isCloudMode) {
                            "Single-Writer Active: Dedicated Cloud Server Worker"
                        } else {
                            "Single-Writer Active: On-Device Phone Engine"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.16f))
                        .border(1.dp, statusColor, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = account.serverWorkerStatus.ifBlank { "STANDBY" },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (!isCloudMode) IndigoPrimary else OceanBgCardAlt)
                        .border(
                            1.dp,
                            if (!isCloudMode) SeafoamCyan else OceanBorderSubtle,
                            RoundedCornerShape(50)
                        )
                        .clickable { onSetExecutionMode("PHONE") }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("exec_mode_phone_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Smartphone,
                        contentDescription = "Run 24/7 Trading on Phone",
                        tint = if (!isCloudMode) SeafoamCyan else SlateTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PHONE 24/7",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (!isCloudMode) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isCloudMode) EmeraldGreen else OceanBgCardAlt)
                        .border(
                            1.dp,
                            if (isCloudMode) EmeraldGreen else OceanBorderSubtle,
                            RoundedCornerShape(50)
                        )
                        .clickable { onSetExecutionMode("CLOUD") }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("exec_mode_cloud_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cloud,
                        contentDescription = "Run 24/7 Trading on Cloud Server",
                        tint = if (isCloudMode) Color(0xFF04141C) else SlateTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "CLOUD SERVER",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCloudMode) Color(0xFF04141C) else SlateTextSecondary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(OceanBgCardAlt)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Server Heartbeat: $heartbeatText",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Worker ID: ${account.serverWorkerId.ifBlank { "Not deployed yet (deploy Cloud Run worker)" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "Safety Rule: Only one writer trades at a time so phone & server never double-buy or collide on Kraken API nonces.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            BubbleExpandableDrawer(
                title = "Cloud Worker & Endpoint Diagnostics",
                subtitle = "Probe /config-check & live Kraken/Alpaca/Market endpoints",
                accentColor = SeafoamCyan,
                testTagName = "worker_diagnostics_drawer"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(OceanBgCardAlt.copy(alpha = 0.72f))
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                        .testTag("worker_config_diagnostics_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "LIVE WORKER CONFIG CHECK (/config-check)",
                        style = MaterialTheme.typography.labelMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    CompactDeskInput(
                        value = workerUrlInput,
                        onValueChange = { workerUrlInput = it },
                        label = "Cloud Run HTTPS URL (e.g. https://worker.a.run.app)",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("worker_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactDeskInput(
                            value = workerTokenInput,
                            onValueChange = { workerTokenInput = it },
                            label = "Optional Probe Bearer Token",
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("worker_token_input")
                        )
                        DeskActionButton(
                            label = if (workerConfigProbeState is WorkerConfigProbeUiState.Checking) "CHECKING..." else "CHECK CONFIG",
                            bgColor = IndigoPrimary,
                            onClick = { onRunWorkerConfigCheck(workerUrlInput, workerTokenInput) },
                            modifier = Modifier
                                .weight(0.95f)
                                .heightIn(min = 48.dp)
                                .testTag("worker_config_check_btn")
                        )
                    }

                    when (val state = workerConfigProbeState) {
                        is WorkerConfigProbeUiState.Idle -> {
                            Text(
                                text = "Verifies live Cloud Run database access, Kraken API readiness, spread ceiling, and EOD snapshot status without exposing secrets.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        is WorkerConfigProbeUiState.Checking -> {
                            Text(
                                text = "Probing Cloud Run worker config endpoint...",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        is WorkerConfigProbeUiState.Error -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        is WorkerConfigProbeUiState.Success -> {
                            val rep = state.report
                            val headlineColor = if (rep.ok) EmeraldGreen else HoneyAmber
                            Text(
                                text = if (rep.ok) {
                                    "ALL SYSTEMS READY • Worker '${rep.workerId}' (${rep.status})"
                                } else {
                                    "PARTIAL READINESS • Worker '${rep.workerId}' (${rep.status})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = headlineColor,
                                fontWeight = FontWeight.Bold
                            )
                            WorkerReadinessFlagRow("Firestore + User Doc", rep.firestoreReachable && rep.accountDocExists)
                            WorkerReadinessFlagRow("Kraken Public Feed", rep.krakenPublicReachable)
                            WorkerReadinessFlagRow(
                                if (rep.krakenConfigured) "Kraken Private Spot Auth" else "Kraken Keys (Paper Mode)",
                                if (rep.krakenConfigured) rep.krakenPrivateAuthOk else true
                            )
                            Text(
                                text = "Mode: ${rep.executionMode} • Poll: ${rep.pollIntervalMs / 1000L}s • Max Spread: ${"%.0f".format(rep.maxSlippageBps)} bps • EOD: ${rep.lastDailySnapshotDate.ifBlank { "Pending" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            if (rep.krakenCheckNote.isNotBlank()) {
                                Text(
                                    text = rep.krakenCheckNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rep.krakenPrivateAuthOk || !rep.krakenConfigured) SlateTextSecondary else CoralRed
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OceanBgCardAlt.copy(alpha = 0.72f))
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("network_endpoints_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NETWORK ENDPOINT DIAGNOSTICS",
                                style = MaterialTheme.typography.labelMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tests Market, FX, Macro, Kraken REST/WS, Firestore & Worker.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        DeskActionButton(
                            label = if (networkSweepState is NetworkSweepUiState.Running) "TESTING..." else "TEST ALL ENDPOINTS",
                            bgColor = IndigoPrimary,
                            onClick = { onRunAllNetworkEndpointsTest(workerUrlInput, workerTokenInput) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("test_all_endpoints_btn")
                        )
                    }

                    when (networkSweepState) {
                        is NetworkSweepUiState.Idle -> {
                            Text(
                                text = "Tap TEST ALL ENDPOINTS to measure live HTTP/WebSocket reachability and response latency.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        is NetworkSweepUiState.Running -> {
                            Text(
                                text = "Probing all external data feeds, Kraken REST/WS, Firestore, and Worker...",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        is NetworkSweepUiState.Complete -> {
                            val summary = networkSweepState.summary
                            val headlineColor = if (summary.failedCount == 0) EmeraldGreen else CoralRed
                            Text(
                                text = "${summary.passedCount}/${summary.totalCount} PASS • ${summary.failedCount} FAIL • ${summary.skippedCount} SKIPPED",
                                style = MaterialTheme.typography.labelSmall,
                                color = headlineColor,
                                fontWeight = FontWeight.Bold
                            )
                            summary.results.forEach { item ->
                                NetworkEndpointStatusRow(item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkEndpointStatusRow(item: NetworkEndpointResult) {
    val badgeColor = when (item.status) {
        EndpointProbeStatus.PASS -> EmeraldGreen
        EndpointProbeStatus.FAIL -> CoralRed
        EndpointProbeStatus.SKIPPED -> HoneyAmber
    }
    val statusText = when (item.status) {
        EndpointProbeStatus.PASS -> if (item.latencyMs > 0) "PASS ${item.latencyMs}ms" else "PASS"
        EndpointProbeStatus.FAIL -> "FAIL"
        EndpointProbeStatus.SKIPPED -> "SKIP"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(OceanBgCard.copy(alpha = 0.75f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "[${item.category}] ${item.name}",
                style = MaterialTheme.typography.labelSmall,
                color = SnowTextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "${item.endpointLabel} • ${item.detail}",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WorkerReadinessFlagRow(label: String, passed: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SnowTextPrimary
        )
        Text(
            text = if (passed) "READY" else "ISSUE",
            style = MaterialTheme.typography.labelSmall,
            color = if (passed) EmeraldGreen else CoralRed,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DrawdownCircuitBreakerCard(
    state: DrawdownCircuitBreakerState,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onUpdateConfig: (enabled: Boolean, maxDrawdownPct: Double) -> Unit,
    onResetAndRearm: () -> Unit
) {
    var thresholdText by remember(state.maxDrawdownPct) {
        mutableStateOf("%.1f".format(state.maxDrawdownPct))
    }

    val statusColor = when {
        state.tripped -> CoralRed
        !state.enabled -> SlateTextSecondary
        state.utilizationRatio >= 0.75f -> HoneyAmber
        else -> EmeraldGreen
    }
    val statusLabel = when {
        state.tripped -> "TRIPPED"
        !state.enabled -> "PAUSED"
        else -> "ARMED"
    }
    val borderColor = when {
        state.tripped -> CoralRed
        state.utilizationRatio >= 0.75f -> HoneyAmber.copy(alpha = 0.85f)
        else -> OceanBorderSubtle
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .testTag("drawdown_circuit_breaker_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusColor.copy(alpha = 0.16f))
                            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            imageVector = if (state.tripped) Icons.Filled.Warning else Icons.Filled.Security,
                            contentDescription = "Trailing Drawdown Circuit Breaker",
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "TRAILING DRAWDOWN BREAKER",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.tripped) CoralRed else SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tracks peak equity HWM & halts autonomous buys on breach",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.2f))
                            .border(1.dp, statusColor, RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("drawdown_cb_status_badge")
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { checked ->
                            onUpdateConfig(checked, state.maxDrawdownPct)
                        },
                        modifier = Modifier.testTag("drawdown_cb_enabled_switch")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgCardAlt)
                    .border(1.dp, OceanBorderSubtle.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PEAK HWM",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = if (state.peakEquityUsd > 0.0) {
                            FormatUtils.formatCurrency(state.peakEquityUsd, displayCurrency, fxRates)
                        } else {
                            "Syncing..."
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE EQUITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = if (state.currentEquityUsd > 0.0) {
                            FormatUtils.formatCurrency(state.currentEquityUsd, displayCurrency, fxRates)
                        } else {
                            "Syncing..."
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    modifier = Modifier.weight(1.1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "DRAWDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = "-${"%.2f".format(state.drawdownPct)}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "-${FormatUtils.formatCurrency(state.drawdownUsd, displayCurrency, fxRates)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "BREAKER UTILIZATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Text(
                        text = "${"%.2f".format(state.drawdownPct)}% / ${"%.1f".format(state.maxDrawdownPct)}% MAX",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(OceanBgCardAlt)
                        .border(1.dp, OceanBorderSubtle.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                ) {
                    val fillFraction = state.utilizationRatio.coerceIn(0f, 1f)
                    if (fillFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fillFraction)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(statusColor)
                        )
                    }
                }
            }

            if (state.tripped) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CoralRed.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CoralRed, RoundedCornerShape(10.dp))
                        .testTag("drawdown_cb_tripped_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "BREAKER TRIPPED • NEW BUYS & BOTS HALTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralRed,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (state.tripReason.isNotBlank()) {
                            Text(
                                text = state.tripReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = SnowTextPrimary
                            )
                        }
                        if (state.trippedAtLabel.isNotBlank()) {
                            Text(
                                text = "Triggered at ${state.trippedAtLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(3.0, 5.0, 8.0, 12.0, 15.0).forEach { presetPct ->
                    val isSelected = kotlin.math.abs(state.maxDrawdownPct - presetPct) < 0.05
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isSelected) IndigoPrimary else OceanBgCardAlt)
                            .border(
                                1.dp,
                                if (isSelected) SeafoamCyan else OceanBorderSubtle,
                                RoundedCornerShape(7.dp)
                            )
                            .clickable {
                                thresholdText = "%.1f".format(presetPct)
                                onUpdateConfig(state.enabled, presetPct)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("drawdown_cb_preset_${presetPct.toInt()}")
                    ) {
                        Text(
                            text = "${presetPct.toInt()}% Max DD",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) SnowTextPrimary else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = "Max DD % (2-25)",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawdown_cb_threshold_input")
                )
                DeskActionButton(
                    label = "APPLY %",
                    bgColor = IndigoPrimary,
                    onClick = {
                        val parsed = thresholdText.toDoubleOrNull() ?: state.maxDrawdownPct
                        val clamped = DrawdownCircuitBreaker.clampThresholdPct(parsed)
                        thresholdText = "%.1f".format(clamped)
                        onUpdateConfig(state.enabled, clamped)
                    },
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("drawdown_cb_apply_button")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.tripped) {
                    DeskActionButton(
                        label = "REARM & RESUME DESK",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = onResetAndRearm,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("drawdown_cb_rearm_button")
                    )
                }
                DeskActionButton(
                    label = if (state.tripped) "RESET HWM" else "RESET HWM TO CURRENT",
                    bgColor = OceanBgCardAlt,
                    textColor = SeafoamCyan,
                    onClick = onResetAndRearm,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawdown_cb_reset_hwm_button")
                )
            }
        }
    }
}
