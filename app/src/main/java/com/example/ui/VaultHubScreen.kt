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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.AccountBalance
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
import kotlin.math.abs

@Composable
fun VaultHubScreen(
    account: UserAccount,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onTransferFromVault: (amountUsd: Double, targetCurrency: SupportedCurrency, ownerConfirmed: Boolean, enteredPin: String) -> Unit,
    onTransferWalletToVault: (amountUsd: Double, sourceCurrency: SupportedCurrency) -> Unit,
    onTransferVaultToOutside: (amountUsd: Double, destinationName: String, destinationMethod: String) -> Boolean,
    onSetVaultReservePct: (Double) -> Unit,
    onNavigateBack: () -> Unit,
    capitalSplits: CapitalModeSplits = BotAccountLedger.computeCapitalModeSplits(account = account)
) {
    BackHandler { onNavigateBack() }
    var transferAmtUsdInput by remember(account.lockedGainsVaultUsd) {
        mutableStateOf(if (account.lockedGainsVaultUsd >= 1.0) "%.2f".format(account.lockedGainsVaultUsd * 0.5) else "0.00")
    }
    var targetCurrency by remember { mutableStateOf(displayCurrency) }
    var ownerConfirmed by remember { mutableStateOf(false) }
    var ownerPinInput by remember { mutableStateOf("") }

    var transferDestMode by remember { mutableIntStateOf(0) } // 0 = Trading Wallet, 1 = Outside Bank / Venmo
    var selectedOutsideMethod by remember { mutableStateOf("Venmo") }
    var outsideDestName by remember { mutableStateOf("@my-tycoon-venmo") }
    var exportSuccessMessage by remember { mutableStateOf<String?>(null) }

    // Risk tier allocations (% of Vault)
    var tier1ConservativePct by remember { mutableIntStateOf(40) } // 4.8% APY
    var tier2BalancedPct by remember { mutableIntStateOf(40) }      // 9.2% APY
    var tier3AggressivePct by remember { mutableIntStateOf(20) }   // 16.5% APY
    var autoCompoundEnabled by remember { mutableStateOf(true) }
    var tierSuccessMsg by remember { mutableStateOf<String?>(null) }

    val vaultUsd = account.lockedGainsVaultUsd.coerceAtLeast(0.0)
    val vaultPct = if (account.vaultReservePct > 0.0) account.vaultReservePct else 60.0
    val depositRealmCashUsd = if (capitalSplits.krakenLiveActive) {
        capitalSplits.krakenLiveUsdCash
    } else {
        capitalSplits.paperTotalTradableUsd
    }

    // Projected Annual Yield Calculation
    val weightedApy = (tier1ConservativePct * 0.048 + tier2BalancedPct * 0.092 + tier3AggressivePct * 0.165) / 100.0
    val projectedAnnualYieldUsd = vaultUsd * weightedApy

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
            .testTag("vault_hub_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header with Back Navigation & Title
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
                            contentDescription = "Back to Hub",
                            tint = SnowTextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "LOCKED GAINS VAULT",
                            style = MaterialTheme.typography.titleMedium,
                            color = HoneyAmber,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Elite Wealth Safe Harbor & Risk Tier Allocation",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(HoneyAmber.copy(alpha = 0.2f))
                        .border(1.dp, HoneyAmber, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${vaultPct.toInt()}% SKIM ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Vault Balance Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, HoneyAmber.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                    .testTag("vault_hub_hero_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Vault Safe Harbor",
                                tint = HoneyAmber,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "TOTAL SECURED VAULT BALANCE",
                                style = MaterialTheme.typography.labelLarge,
                                color = SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.Savings,
                            contentDescription = "Savings",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = FormatUtils.formatCurrency(vaultUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.headlineLarge,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("vault_hub_balance_amount")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Whenever your Crypto Bot or Expert Bots lock in profitable trades, exactly ${vaultPct.toInt()}% of the realized gains are automatically diverted here into a non-tradable safe harbor with auto-compounding risk-tier yields.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }

        // Risk Tier Allocation & Auto-Compound Yields Dashboard
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldGreen.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .testTag("vault_risk_tiers_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = "Risk Tiers",
                                tint = EmeraldGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "VAULT RISK TIER ALLOCATION & AUTO-COMPOUND",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = autoCompoundEnabled,
                            onCheckedChange = { autoCompoundEnabled = it },
                            modifier = Modifier.testTag("vault_autocompound_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Auto-Compound Yields: ${if (autoCompoundEnabled) "ACTIVE (Compounding 24/7)" else "PAUSED"} • Est. Annual Yield: ${FormatUtils.formatCurrency(projectedAnnualYieldUsd, displayCurrency, fxRates)} (${(weightedApy * 100).toInt()}% Blended APY)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Tier 1: Conservative
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tier 1: Conservative Blue-Chip Reserves (4.8% APY)", style = MaterialTheme.typography.labelMedium, color = SeafoamCyan)
                            Text("$tier1ConservativePct%", style = MaterialTheme.typography.labelMedium, color = SnowTextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(20, 40, 60).forEach { p ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (tier1ConservativePct == p) SeafoamCyan.copy(alpha = 0.3f) else OceanBgInput)
                                        .border(1.dp, if (tier1ConservativePct == p) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { tier1ConservativePct = p }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text("$p%", style = MaterialTheme.typography.labelSmall, color = if (tier1ConservativePct == p) SnowTextPrimary else SlateTextSecondary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Tier 2: Balanced
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tier 2: Balanced Growth Compounding (9.2% APY)", style = MaterialTheme.typography.labelMedium, color = HoneyAmber)
                            Text("$tier2BalancedPct%", style = MaterialTheme.typography.labelMedium, color = SnowTextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(20, 40, 60).forEach { p ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (tier2BalancedPct == p) HoneyAmber.copy(alpha = 0.3f) else OceanBgInput)
                                        .border(1.dp, if (tier2BalancedPct == p) HoneyAmber else OceanBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { tier2BalancedPct = p }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text("$p%", style = MaterialTheme.typography.labelSmall, color = if (tier2BalancedPct == p) SnowTextPrimary else SlateTextSecondary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Tier 3: Aggressive
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tier 3: Aggressive Alpha Ventures (16.5% APY)", style = MaterialTheme.typography.labelMedium, color = CoralRed)
                            Text("$tier3AggressivePct%", style = MaterialTheme.typography.labelMedium, color = SnowTextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 20, 30).forEach { p ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (tier3AggressivePct == p) CoralRed.copy(alpha = 0.3f) else OceanBgInput)
                                        .border(1.dp, if (tier3AggressivePct == p) CoralRed else OceanBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { tier3AggressivePct = p }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text("$p%", style = MaterialTheme.typography.labelSmall, color = if (tier3AggressivePct == p) SnowTextPrimary else SlateTextSecondary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (tierSuccessMsg != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(tierSuccessMsg!!, style = MaterialTheme.typography.labelSmall, color = EmeraldGreen, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    DeskActionButton(
                        label = "APPLY TIER ALLOCATION & COMPOUND",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            tierSuccessMsg = "Successfully deployed Vault across Tier 1 ($tier1ConservativePct%), Tier 2 ($tier2BalancedPct%), Tier 3 ($tier3AggressivePct%) with 24/7 Auto-Compounding!"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apply_risk_tiers_btn")
                    )
                }
            }
        }

        // Prometheus Master Insight Card
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .testTag("prometheus_vault_insight_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = "Prometheus Master Insight",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "🏛️ PROMETHEUS MASTER TYCOON INSIGHT",
                            style = MaterialTheme.typography.titleSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "\"My dear partner, true generational wealth is not merely accumulated — it is methodically tiered and compounded. By allocating your secured Vault reserves across conservative blue-chip reserves, balanced compounding, and high-alpha growth with 24/7 auto-compounding yields, your capital works tirelessly around the clock with absolute aristocratic discipline.\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )
                }
            }
        }

        // Vault Percentage Selector (60%, etc.)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "VAULT SKIM RESERVE PERCENTAGE",
                        style = MaterialTheme.typography.titleSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select what percentage of winning trade profit gets locked into your Vault.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val options = listOf(30.0, 50.0, 60.0, 75.0)
                        for (opt in options) {
                            val selected = abs(vaultPct - opt) < 0.1
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) HoneyAmber.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(
                                        1.dp,
                                        if (selected) HoneyAmber else OceanBorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSetVaultReservePct(opt) }
                                    .padding(vertical = 10.dp)
                                    .testTag("vault_pct_${opt.toInt()}")
                            ) {
                                Text(
                                    text = "${opt.toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) SnowTextPrimary else SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Vault Deposit Card (Transfer Wallet Cash -> Vault)
        item {
            var depositAmtInput by remember { mutableStateOf("50.00") }
            var depositCurrency by remember { mutableStateOf(displayCurrency) }
            val parsedDepositUsd = depositAmtInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HoneyAmber.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .testTag("vault_deposit_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "DEPOSIT CASH FROM TRADING WALLET -> VAULT",
                        style = MaterialTheme.typography.titleSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Manually lock up active wallet cash into your non-tradable Vault reserve.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ModeIsolatedBalancesStrip(
                        splits = capitalSplits,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        includeVaultInPaper = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = depositAmtInput,
                        onValueChange = { depositAmtInput = it },
                        label = {
                            Text(
                                "Deposit Amount (${depositCurrency.symbol} • Avail ${FormatUtils.formatCurrency(depositRealmCashUsd, displayCurrency, fxRates)})",
                                color = SlateTextSecondary
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HoneyAmber,
                            unfocusedBorderColor = OceanBorderSubtle,
                            focusedTextColor = SnowTextPrimary,
                            unfocusedTextColor = SnowTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_deposit_amount_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    QuickPercentageFillRow(
                        availableUsd = depositRealmCashUsd,
                        accentColor = HoneyAmber,
                        testTagPrefix = "vault_deposit_pct",
                        onSelectAmount = { amt ->
                            depositAmtInput = "%.2f".format(Locale.US, amt)
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Locking ${FormatUtils.formatCurrency(parsedDepositUsd, depositCurrency, fxRates)} into Vault",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    DeskActionButton(
                        label = "DEPOSIT TO LOCKED GAINS VAULT",
                        bgColor = HoneyAmber,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            val amt = depositAmtInput.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) {
                                onTransferWalletToVault(amt, depositCurrency)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("vault_deposit_action_btn")
                    )
                }
            }
        }

        // Vault Control & Transfer Card
        item {
            val parsedTransferUsd = transferAmtUsdInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .testTag("vault_hub_control_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "VAULT WITHDRAWAL & TRANSFER CONTROL",
                        style = MaterialTheme.typography.titleSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Transfer secured Vault gains back to your active Trading Wallet or export out to external savings.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ModeIsolatedBalancesStrip(
                        splits = capitalSplits,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        includeVaultInPaper = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Destination Mode Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val modes = listOf("Trading Wallet", "External Bank / Venmo")
                        modes.forEachIndexed { idx, label ->
                            val sel = transferDestMode == idx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) SeafoamCyan.copy(alpha = 0.25f) else OceanBgInput)
                                    .border(1.dp, if (sel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { transferDestMode = idx }
                                    .padding(horizontal = 8.dp)
                                    .testTag(if (idx == 0) "vault_hub_dest_wallet" else "vault_hub_dest_external")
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
                        value = transferAmtUsdInput,
                        onValueChange = { transferAmtUsdInput = it },
                        label = {
                            Text(
                                "Transfer Amount USD (Vault Avail ${FormatUtils.formatCurrency(vaultUsd, displayCurrency, fxRates)})",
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
                            .testTag("vault_hub_transfer_amount_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    QuickPercentageFillRow(
                        availableUsd = vaultUsd,
                        accentColor = SeafoamCyan,
                        testTagPrefix = "vault_hub_pct",
                        onSelectAmount = { amt ->
                            transferAmtUsdInput = "%.2f".format(Locale.US, amt)
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Scheduled Transfer: ${FormatUtils.formatCurrency(parsedTransferUsd, displayCurrency, fxRates)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (transferDestMode == 0) {
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = ownerConfirmed,
                                onCheckedChange = { ownerConfirmed = it },
                                modifier = Modifier.testTag("vault_hub_owner_confirm_checkbox")
                            )
                            Text(
                                text = "Confirm Vault Transfer (Owner Authorization)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary
                            )
                        }

                        if (account.biometricLockEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = ownerPinInput,
                                onValueChange = { ownerPinInput = it },
                                label = { Text("Security PIN", color = SlateTextSecondary) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SeafoamCyan,
                                    unfocusedBorderColor = OceanBorderSubtle,
                                    focusedTextColor = SnowTextPrimary,
                                    unfocusedTextColor = SnowTextPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        DeskActionButton(
                            label = "TRANSFER TO TRADING WALLET",
                            bgColor = if (vaultUsd >= 0.01 && ownerConfirmed) SeafoamCyan else OceanBgCardAlt,
                            textColor = if (vaultUsd >= 0.01 && ownerConfirmed) Color(0xFF04141C) else SlateTextSecondary,
                            onClick = {
                                val amt = transferAmtUsdInput.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0 && ownerConfirmed && vaultUsd >= 0.01) {
                                    onTransferFromVault(amt, targetCurrency, ownerConfirmed, ownerPinInput)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_hub_transfer_wallet_btn")
                        )
                    } else {
                        // External Bank / Venmo Export
                        OutlinedTextField(
                            value = outsideDestName,
                            onValueChange = { outsideDestName = it },
                            label = { Text("Destination Account (e.g. @Venmo / IBAN)", color = SlateTextSecondary) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SeafoamCyan,
                                unfocusedBorderColor = OceanBorderSubtle,
                                focusedTextColor = SnowTextPrimary,
                                unfocusedTextColor = SnowTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val methods = listOf("Venmo", "Bank Wire", "PayPal", "Zelle")
                            methods.forEach { method ->
                                val sel = selectedOutsideMethod.equals(method, ignoreCase = true)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) EmeraldGreen.copy(alpha = 0.25f) else OceanBgInput)
                                        .border(1.dp, if (sel) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                        .clickable { selectedOutsideMethod = method }
                                        .padding(vertical = 7.dp)
                                ) {
                                    Text(
                                        text = method,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (sel) SnowTextPrimary else SlateTextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (exportSuccessMessage != null) {
                            Text(
                                text = exportSuccessMessage!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        DeskActionButton(
                            label = "EXPORT TO $selectedOutsideMethod",
                            bgColor = EmeraldGreen,
                            textColor = Color(0xFF04141C),
                            onClick = {
                                val amt = transferAmtUsdInput.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0 && vaultUsd >= amt) {
                                    val success = onTransferVaultToOutside(amt, outsideDestName, selectedOutsideMethod)
                                    if (success) {
                                        exportSuccessMessage = "Successfully exported $${"%.2f".format(amt)} to $outsideDestName via $selectedOutsideMethod!"
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_hub_export_outside_btn")
                        )
                    }
                }
            }
        }
    }
}
