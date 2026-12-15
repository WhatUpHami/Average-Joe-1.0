package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.FormatUtils
import com.example.data.RiskGuardrailLockPreferences
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.data.WalletRiskGuardrailEngine
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale

@Composable
fun SystemAlpacaBrokerageCard(
    isAlpacaConfigured: Boolean,
    alpacaLiveEndpointEnabled: Boolean,
    alpacaPaperRoutingEnabled: Boolean,
    alpacaAccountSnapshot: AlpacaAccountSnapshot?,
    lastAlpacaSyncLabel: String,
    onToggleAlpacaLiveEndpoint: () -> Unit,
    onToggleAlpacaPaperRouting: () -> Unit,
    onSyncAlpacaBalances: () -> Unit,
    onSaveAlpacaCredentials: (apiKey: String, apiSecret: String) -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var alpacaKeyInput by remember { mutableStateOf(CustomApiPreferences.getAlpacaKey(context)) }
    var alpacaSecretInput by remember { mutableStateOf(CustomApiPreferences.getAlpacaSecret(context)) }
    var keysSavedFeedback by remember { mutableStateOf(false) }

    val configuredNow = isAlpacaConfigured || AlpacaBrokerClient.isCredentialsConfigured()
    val statusBadgeText = when {
        !configuredNow -> "KEYS NEEDED"
        alpacaLiveEndpointEnabled -> "LIVE READY"
        else -> "PAPER READY"
    }
    val statusBadgeColor = when {
        !configuredNow -> HoneyAmber
        alpacaLiveEndpointEnabled -> EmeraldGreen
        else -> SeafoamCyan
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (alpacaLiveEndpointEnabled && configuredNow) EmeraldGreen else IndigoPrimary.copy(alpha = 0.65f),
                RoundedCornerShape(16.dp)
            )
            .testTag("system_alpaca_brokerage_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ALPACA US EQUITIES BROKERAGE",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (alpacaLiveEndpointEnabled) {
                            "Endpoint: LIVE (api.alpaca.markets) • Sync: $lastAlpacaSyncLabel"
                        } else {
                            "Endpoint: PAPER (paper-api.alpaca.markets) • Sync: $lastAlpacaSyncLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusBadgeColor.copy(alpha = 0.2f))
                        .border(1.dp, statusBadgeColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("system_alpaca_status_badge")
                ) {
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusBadgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (alpacaAccountSnapshot != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Equity: \$${"%,.2f".format(Locale.US, alpacaAccountSnapshot.equityUsd)} • Buying Power: \$${"%,.2f".format(Locale.US, alpacaAccountSnapshot.buyingPowerUsd)} • Day Trades: ${alpacaAccountSnapshot.daytradeCount}/3${if (alpacaAccountSnapshot.patternDayTrader) " (PDT Flag)" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alpacaAccountSnapshot.equityUsd < WalletRiskGuardrailEngine.ALPACA_PDT_MIN_EQUITY_USD) {
                        HoneyAmber
                    } else {
                        EmeraldGreen
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !alpacaLiveEndpointEnabled,
                    onClick = { if (alpacaLiveEndpointEnabled) onToggleAlpacaLiveEndpoint() },
                    label = {
                        Text(
                            text = "PAPER ENDPOINT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SeafoamCyan.copy(alpha = 0.25f),
                        selectedLabelColor = SeafoamCyan,
                        containerColor = OceanBgInput,
                        labelColor = SlateTextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("system_alpaca_paper_chip")
                )
                FilterChip(
                    selected = alpacaLiveEndpointEnabled,
                    onClick = {
                        if (!alpacaLiveEndpointEnabled) {
                            if (alpacaKeyInput.isNotBlank() && alpacaSecretInput.isNotBlank()) {
                                onSaveAlpacaCredentials(alpacaKeyInput, alpacaSecretInput)
                            }
                            onToggleAlpacaLiveEndpoint()
                        }
                    },
                    label = {
                        Text(
                            text = "LIVE ENDPOINT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldGreen.copy(alpha = 0.25f),
                        selectedLabelColor = EmeraldGreen,
                        containerColor = OceanBgInput,
                        labelColor = SlateTextSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("system_alpaca_live_chip")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Route US Stock Paper Orders to Alpaca",
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "\$1.00+ fractional regular hours • Whole-share limits extended hours",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Switch(
                    checked = alpacaPaperRoutingEnabled,
                    onCheckedChange = { onToggleAlpacaPaperRouting() },
                    modifier = Modifier.testTag("system_alpaca_paper_route_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            CompactDeskInput(
                value = alpacaKeyInput,
                onValueChange = {
                    alpacaKeyInput = it
                    keysSavedFeedback = false
                },
                label = "Alpaca API Key ID",
                isNumber = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("system_alpaca_key_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            CompactDeskInput(
                value = alpacaSecretInput,
                onValueChange = {
                    alpacaSecretInput = it
                    keysSavedFeedback = false
                },
                label = "Alpaca API Secret Key",
                isNumber = false,
                isSecret = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("system_alpaca_secret_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = if (keysSavedFeedback) "ALPACA KEYS SAVED ✓" else "SAVE ALPACA KEYS",
                    bgColor = if (keysSavedFeedback) EmeraldGreen else IndigoPrimary,
                    onClick = {
                        onSaveAlpacaCredentials(alpacaKeyInput, alpacaSecretInput)
                        keysSavedFeedback = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("system_save_alpaca_keys_button")
                )
                DeskActionButton(
                    label = "SYNC ALPACA",
                    bgColor = SeafoamCyan,
                    textColor = Color(0xFF04141C),
                    onClick = onSyncAlpacaBalances,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("system_sync_alpaca_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemRiskGuardrailsCard(
    account: UserAccount,
    activeCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    walletBasisUsd: Double,
    equityBasisUsd: Double,
    alpacaAccountSnapshot: AlpacaAccountSnapshot?,
    onSaveRiskSettings: (
        minConfidence: Double,
        minRrRatio: Double,
        riskPerTradePct: Double,
        feePercent: Double,
        maxBuyTrade: Double,
        maxSellTrade: Double,
        dailyLossLimit: Double,
        pushAlertsEnabled: Boolean,
        biometricLockEnabled: Boolean,
        maxSlippageBps: Double,
        slippageLimitFallbackEnabled: Boolean
    ) -> Unit,
    onAutoFitRiskGuardrails: (walletBalanceUsd: Double, equityUsd: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ownerUid = account.userId.takeIf { it.isNotBlank() }
    val isManuallyLocked = RiskGuardrailLockPreferences.isLockedForAccount(context, account, ownerUid)
    val daytradesUsed = alpacaAccountSnapshot?.daytradeCount ?: 0
    val isPdtFlagged = alpacaAccountSnapshot?.patternDayTrader ?: false

    val recommendation = remember(walletBasisUsd, equityBasisUsd, daytradesUsed, isPdtFlagged) {
        WalletRiskGuardrailEngine.computeRecommendation(
            walletBalanceUsd = walletBasisUsd,
            equityUsd = equityBasisUsd,
            alpacaDaytradeCount = daytradesUsed,
            alpacaPatternDayTrader = isPdtFlagged
        )
    }

    var hasUnsavedEdits by remember(ownerUid) { mutableStateOf(false) }

    val activeMaxBuyDefault = if (isManuallyLocked) account.maxBuyTrade else recommendation.maxBuyTradeUsd
    val activeMaxSellDefault = if (isManuallyLocked) account.maxSellTrade else recommendation.maxSellTradeUsd
    val activeDailyLossDefault = if (isManuallyLocked) account.dailyLossLimit else recommendation.dailyLossLimitUsd
    val activeRiskPctDefault = if (isManuallyLocked) account.riskPerTradePct else recommendation.riskPerTradePct

    var minConfText by remember(ownerUid) { mutableStateOf("%.2f".format(Locale.US, account.minConfidence)) }
    var minRrText by remember(ownerUid) { mutableStateOf("%.2f".format(Locale.US, account.minRrRatio)) }
    var riskPctText by remember(ownerUid) { mutableStateOf("%.1f".format(Locale.US, activeRiskPctDefault)) }
    var feePctText by remember(ownerUid) { mutableStateOf("%.2f".format(Locale.US, account.feePercent)) }
    var maxBuyText by remember(ownerUid) { mutableStateOf("%.0f".format(Locale.US, activeMaxBuyDefault)) }
    var maxSellText by remember(ownerUid) { mutableStateOf("%.0f".format(Locale.US, activeMaxSellDefault)) }
    var dailyLossText by remember(ownerUid) { mutableStateOf("%.0f".format(Locale.US, activeDailyLossDefault)) }
    var pushAlertsEnabled by remember(ownerUid) { mutableStateOf(account.pushAlertsEnabled) }
    var biometricLockEnabled by remember(ownerUid) { mutableStateOf(account.biometricLockEnabled) }
    var maxSlippageBpsText by remember(ownerUid) { mutableStateOf("%.0f".format(Locale.US, account.maxSlippageBps)) }
    var slippageLimitFallback by remember(ownerUid) { mutableStateOf(account.slippageLimitFallbackEnabled) }

    LaunchedEffect(
        account.minConfidence,
        account.minRrRatio,
        account.riskPerTradePct,
        account.feePercent,
        account.maxBuyTrade,
        account.maxSellTrade,
        account.dailyLossLimit,
        account.pushAlertsEnabled,
        account.biometricLockEnabled,
        account.maxSlippageBps,
        account.slippageLimitFallbackEnabled,
        account.guardrailsManuallyLocked,
        isManuallyLocked,
        recommendation.maxBuyTradeUsd,
        recommendation.maxSellTradeUsd,
        recommendation.dailyLossLimitUsd,
        recommendation.riskPerTradePct,
        hasUnsavedEdits
    ) {
        if (!hasUnsavedEdits) {
            minConfText = "%.2f".format(Locale.US, account.minConfidence)
            minRrText = "%.2f".format(Locale.US, account.minRrRatio)
            riskPctText = "%.1f".format(Locale.US, activeRiskPctDefault)
            feePctText = "%.2f".format(Locale.US, account.feePercent)
            maxBuyText = "%.0f".format(Locale.US, activeMaxBuyDefault)
            maxSellText = "%.0f".format(Locale.US, activeMaxSellDefault)
            dailyLossText = "%.0f".format(Locale.US, activeDailyLossDefault)
            pushAlertsEnabled = account.pushAlertsEnabled
            biometricLockEnabled = account.biometricLockEnabled
            maxSlippageBpsText = "%.0f".format(Locale.US, account.maxSlippageBps)
            slippageLimitFallback = account.slippageLimitFallbackEnabled
        }
    }

    val draftMaxBuy = maxBuyText.toDoubleOrNull() ?: activeMaxBuyDefault
    val draftMaxSell = maxSellText.toDoubleOrNull() ?: activeMaxSellDefault
    val complianceAdvisories = remember(
        draftMaxBuy,
        draftMaxSell,
        walletBasisUsd,
        equityBasisUsd,
        daytradesUsed,
        isPdtFlagged
    ) {
        WalletRiskGuardrailEngine.buildComplianceAdvisories(
            maxBuyUsd = draftMaxBuy,
            maxSellUsd = draftMaxSell,
            walletCashUsd = walletBasisUsd,
            equityUsd = equityBasisUsd,
            alpacaDaytradeCount = daytradesUsed,
            alpacaPatternDayTrader = isPdtFlagged
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.2.dp,
                if (isManuallyLocked) EmeraldGreen.copy(alpha = 0.65f) else SeafoamCyan.copy(alpha = 0.55f),
                RoundedCornerShape(16.dp)
            )
            .testTag("risk_guardrails_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isManuallyLocked) Icons.Filled.Lock else Icons.Filled.Shield,
                        contentDescription = "Risk Guardrail Mode",
                        tint = if (isManuallyLocked) EmeraldGreen else SeafoamCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GEMINI AI RISK & EXECUTION GUARDRAILS",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isManuallyLocked) EmeraldGreen.copy(alpha = 0.18f)
                            else SeafoamCyan.copy(alpha = 0.18f)
                        )
                        .border(
                            1.dp,
                            if (isManuallyLocked) EmeraldGreen else SeafoamCyan,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("risk_guardrail_lock_badge")
                ) {
                    Text(
                        text = if (isManuallyLocked) "LOCKED BY YOU" else "AUTO-FIT TO WALLET",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isManuallyLocked) EmeraldGreen else SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Wallet Auto-Scale & Broker Requirements Summary Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .testTag("risk_guardrail_wallet_summary")
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Wallet (${recommendation.tierLabel}): ${FormatUtils.formatCurrency(walletBasisUsd, activeCurrency, fxRates)} • Fit Caps: Buy \$${"%.0f".format(Locale.US, recommendation.maxBuyTradeUsd)} / Sell \$${"%.0f".format(Locale.US, recommendation.maxSellTradeUsd)} / Loss \$${"%.0f".format(Locale.US, recommendation.dailyLossLimitUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isManuallyLocked) {
                            "Manual lock active: Auto-bots & background cycles cannot overwrite your settings."
                        } else {
                            "Auto-scales cleanly with wallet balance until you edit & save a custom value."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isManuallyLocked) EmeraldGreen else SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val krakenOk = draftMaxBuy >= 10.0 && draftMaxSell >= 10.0 && recommendation.meetsKrakenMinFloor
                        GuardrailComplianceChip(
                            label = if (krakenOk) "Kraken >= \$10 OK" else "Kraken \$10 Min Floor",
                            color = if (krakenOk) EmeraldGreen else HoneyAmber
                        )
                        GuardrailComplianceChip(
                            label = if (recommendation.meetsAlpacaFractionalFloor) "Alpaca \$1+ Fract OK" else "Alpaca \$1 Min",
                            color = if (recommendation.meetsAlpacaFractionalFloor) EmeraldGreen else HoneyAmber
                        )
                        GuardrailComplianceChip(
                            label = if (recommendation.isPdtRestrictedEquity) {
                                "PDT Watch < \$25K ($daytradesUsed/3)"
                            } else {
                                "PDT Exempt >= \$25K"
                            },
                            color = if (recommendation.isPdtRestrictedEquity) HoneyAmber else EmeraldGreen
                        )
                    }
                }
            }

            if (complianceAdvisories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = HoneyAmber.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .testTag("risk_guardrail_broker_advisory")
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (adv in complianceAdvisories) {
                            Text(
                                text = "• $adv",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactDeskInput(
                    value = minConfText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        minConfText = it
                    },
                    label = "Min AI Conf (0-1)",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_min_conf_input")
                )
                CompactDeskInput(
                    value = minRrText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        minRrText = it
                    },
                    label = "Min R:R Ratio",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_min_rr_input")
                )
                CompactDeskInput(
                    value = riskPctText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        riskPctText = it
                    },
                    label = "Risk/Trade %",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_pct_input")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactDeskInput(
                    value = maxBuyText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        maxBuyText = it
                    },
                    label = "Max Buy $",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_max_buy_input")
                )
                CompactDeskInput(
                    value = maxSellText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        maxSellText = it
                    },
                    label = "Max Sell $",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_max_sell_input")
                )
                CompactDeskInput(
                    value = dailyLossText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        dailyLossText = it
                    },
                    label = "Daily Loss Cap $",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("risk_daily_loss_input")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Push Notifications for Order Fills & Alerts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary
                    )
                    Text(
                        text = "Dispatches instant Android alerts on trailing stops and price crossings",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Switch(
                    checked = pushAlertsEnabled,
                    onCheckedChange = {
                        hasUnsavedEdits = true
                        pushAlertsEnabled = it
                    },
                    modifier = Modifier.testTag("risk_push_alerts_switch")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Require Biometric / PIN Lock on Launch",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary
                    )
                    Text(
                        text = "Protects portfolio & trading desk behind biometric sensor or PIN",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Switch(
                    checked = biometricLockEnabled,
                    onCheckedChange = {
                        hasUnsavedEdits = true
                        biometricLockEnabled = it
                    },
                    modifier = Modifier.testTag("risk_biometric_lock_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = maxSlippageBpsText,
                    onValueChange = {
                        hasUnsavedEdits = true
                        maxSlippageBpsText = it
                    },
                    label = "Max Spread (bps)",
                    isNumber = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("max_slippage_bps_input")
                )
                Column(modifier = Modifier.weight(1.6f)) {
                    Text(
                        text = "Slippage Circuit Breaker",
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (slippageLimitFallback) {
                            "Auto-routes wide spreads to resting LIMIT order"
                        } else {
                            "Strictly blocks market orders above ceiling"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
                Switch(
                    checked = slippageLimitFallback,
                    onCheckedChange = {
                        hasUnsavedEdits = true
                        slippageLimitFallback = it
                    },
                    modifier = Modifier.testTag("slippage_limit_fallback_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = if (hasUnsavedEdits) "SAVE & LOCK EDITS" else if (isManuallyLocked) "UPDATE LOCKED SETTINGS" else "SAVE & LOCK GUARDRAILS",
                    bgColor = EmeraldGreen,
                    onClick = {
                        hasUnsavedEdits = false
                        onSaveRiskSettings(
                            minConfText.toDoubleOrNull() ?: account.minConfidence,
                            minRrText.toDoubleOrNull() ?: account.minRrRatio,
                            riskPctText.toDoubleOrNull() ?: activeRiskPctDefault,
                            feePctText.toDoubleOrNull() ?: account.feePercent,
                            maxBuyText.toDoubleOrNull() ?: activeMaxBuyDefault,
                            maxSellText.toDoubleOrNull() ?: activeMaxSellDefault,
                            dailyLossText.toDoubleOrNull() ?: activeDailyLossDefault,
                            pushAlertsEnabled,
                            biometricLockEnabled,
                            (maxSlippageBpsText.toDoubleOrNull() ?: account.maxSlippageBps).coerceIn(1.0, 500.0),
                            slippageLimitFallback
                        )
                    },
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("save_risk_settings_button")
                )

                if (isManuallyLocked || hasUnsavedEdits) {
                    DeskActionButton(
                        label = "AUTO-FIT WALLET",
                        bgColor = IndigoPrimary,
                        onClick = {
                            hasUnsavedEdits = false
                            onAutoFitRiskGuardrails(walletBasisUsd, equityBasisUsd)
                        },
                        modifier = Modifier
                            .weight(0.95f)
                            .heightIn(min = 48.dp)
                            .testTag("autofit_risk_guardrails_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Wallet Control & Portfolio Reset Location: Open the Hamburger Menu (☰) → All AI Control → Portfolio.",
                style = MaterialTheme.typography.labelSmall,
                color = SeafoamCyan
            )
        }
    }
}

@Composable
private fun GuardrailComplianceChip(
    label: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
