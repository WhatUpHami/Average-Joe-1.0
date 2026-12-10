package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.BiometricSecurityHelper
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.NotificationPreferences
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.data.UserAccount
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

enum class WalletSubTab(val label: String) {
    ACCOUNTS_FX("WALLET & FX"),
    BOTS_RISK("24/7 & RISK"),
    ALERTS_SECURITY("NOTIFS & PIN")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemAndWalletScreen(
    account: UserAccount,
    fxRates: Map<String, Double>,
    totalCashUsd: Double,
    userEmail: String,
    krakenLiveMode: Boolean,
    isKrakenConfigured: Boolean,
    onToggleKrakenLiveMode: () -> Unit,
    onSyncKrakenBalances: () -> Unit,
    onSelectDisplayCurrency: (SupportedCurrency) -> Unit,
    onConvertCurrency: (from: SupportedCurrency, to: SupportedCurrency, amount: Double) -> Unit,
    onSaveRiskSettings: (
        minConfidence: Double,
        minRrRatio: Double,
        riskPerTradePct: Double,
        feePercent: Double,
        maxBuyTrade: Double,
        maxSellTrade: Double,
        dailyLossLimit: Double,
        pushAlertsEnabled: Boolean,
        biometricLockEnabled: Boolean
    ) -> Unit,
    onLockDeskNow: () -> Unit,
    onSignOut: () -> Unit,
    onResetPaperAccount: () -> Unit = {},
    alwaysOnServiceEnabled: Boolean = true,
    isBackgroundServiceRunning: Boolean = false,
    serviceStatusText: String = "",
    onToggleAlwaysOnService: () -> Unit = {},
    assetTotals: AccountAssetTotals? = null,
    quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
    onExchangeCashToCrypto: (fromCurrency: SupportedCurrency, toCryptoSymbol: String, amountInCurrency: Double) -> Unit = { _, _, _ -> },
    notificationPrefs: NotificationPreferences = NotificationPreferences(),
    onUpdateNotificationPrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit = {},
    onSetAllInAppNotifications: (Boolean) -> Unit = {},
    onTransferFromVault: (amountUsd: Double, targetCurrency: SupportedCurrency, ownerConfirmed: Boolean, enteredPin: String) -> Unit = { _, _, _, _ -> },
    cryptoBotPnlSummary: LiveBotPnlSummary? = null,
    expertBotPnlSummary: LiveBotPnlSummary? = null,
    positions: List<PortfolioPosition> = emptyList(),
    trades: List<TradeRecord> = emptyList(),
    equityHistory: List<EquityPoint> = emptyList(),
    lastWeeklyVaultAssessEpochSec: Long = 0L,
    onRunWeeklyVaultAssessmentNow: () -> Unit = {},
    onApplyWeeklyVaultReinvestPlan: () -> Unit = {},
    onTransferVaultToOutside: (amountUsd: Double, destinationName: String, destinationMethod: String) -> Boolean = { _, _, _ -> false },
    onSetCustomPaperCash: (amountUsd: Double) -> Unit = {},
    onSetVaultReservePct: (pct: Double) -> Unit = {},
    onResetCryptoWalletTo50: () -> Unit = {},
    onSetCustomAiBotStartingBalance: (amountUsd: Double) -> Unit = {},
    onResetPaperAccountToZero: () -> Unit = {}
) {
    val context = LocalContext.current
    val activeCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

    // FX Converter State
    var fromCurrency by remember { mutableStateOf(SupportedCurrency.USD) }
    var toCurrency by remember { mutableStateOf(SupportedCurrency.EUR) }
    var convertAmountInput by remember { mutableStateOf("100") }

    // Risk & Guardrail State
    var minConfText by remember(account.minConfidence) {
        mutableStateOf("%.2f".format(account.minConfidence))
    }
    var minRrText by remember(account.minRrRatio) {
        mutableStateOf("%.2f".format(account.minRrRatio))
    }
    var riskPctText by remember(account.riskPerTradePct) {
        mutableStateOf("%.1f".format(account.riskPerTradePct))
    }
    var feePctText by remember(account.feePercent) {
        mutableStateOf("%.2f".format(account.feePercent))
    }
    var maxBuyText by remember(account.maxBuyTrade) {
        mutableStateOf("%.0f".format(account.maxBuyTrade))
    }
    var maxSellText by remember(account.maxSellTrade) {
        mutableStateOf("%.0f".format(account.maxSellTrade))
    }
    var dailyLossText by remember(account.dailyLossLimit) {
        mutableStateOf("%.0f".format(account.dailyLossLimit))
    }
    var pushAlertsEnabled by remember(account.pushAlertsEnabled) {
        mutableStateOf(account.pushAlertsEnabled)
    }
    var biometricLockEnabled by remember(account.biometricLockEnabled) {
        mutableStateOf(account.biometricLockEnabled)
    }
    var customPinInput by remember {
        mutableStateOf(BiometricSecurityHelper.getSavedPin(context))
    }
    var pinFeedback by remember { mutableStateOf<String?>(null) }
    var selectedSubTab by remember { mutableStateOf(WalletSubTab.ACCOUNTS_FX) }

    if (selectedSubTab != WalletSubTab.ACCOUNTS_FX) {
        BackHandler {
            selectedSubTab = WalletSubTab.ACCOUNTS_FX
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Grouped Wallet & Settings Sub-Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OceanBgCard)
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (tab in WalletSubTab.entries) {
                val selected = selectedSubTab == tab
                val icon = when (tab) {
                    WalletSubTab.ACCOUNTS_FX -> Icons.Filled.AccountBalanceWallet
                    WalletSubTab.BOTS_RISK -> Icons.Filled.Bolt
                    WalletSubTab.ALERTS_SECURITY -> Icons.Filled.Notifications
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) IndigoPrimary else OceanBgCard)
                        .clickable { selectedSubTab = tab }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("wallet_subtab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) SeafoamCyan else SlateTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("system_wallet_list"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedSubTab == WalletSubTab.BOTS_RISK) {
                item {
                    DeepLearningTelemetryCard(
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        trades = trades,
                        equityHistory = equityHistory
                    )
                }
                item {
                    CustomApiKeysCard()
                }
                // 0A. 24/7 Always-On Auto-Trade Bots Service Card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (alwaysOnServiceEnabled) EmeraldGreen else OceanBorderSubtle,
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "24/7 ALWAYS-ON AUTO-TRADE BOTS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SeafoamCyan
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isBackgroundServiceRunning) {
                                            "LIVE BACKGROUND ENGINE • Running continuously via persistent Android notification"
                                        } else if (alwaysOnServiceEnabled) {
                                            "ENABLED • Starting persistent background cycle"
                                        } else {
                                            "PAUSED • Bots run only while app is open"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isBackgroundServiceRunning || alwaysOnServiceEnabled) EmeraldGreen else HoneyAmber
                                    )
                                }
                                Switch(
                                    checked = alwaysOnServiceEnabled,
                                    onCheckedChange = { onToggleAlwaysOnService() },
                                    modifier = Modifier.testTag("always_on_247_switch")
                                )
                            }
                            if (serviceStatusText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = serviceStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }

                // 0. Kraken Exchange Integration Card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (krakenLiveMode) EmeraldGreen else IndigoPrimary.copy(alpha = 0.65f),
                                RoundedCornerShape(16.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "KRAKEN EXCHANGE INTEGRATION (REST + OHLC)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isKrakenConfigured) EmeraldGreen.copy(alpha = 0.2f)
                                            else HoneyAmber.copy(alpha = 0.2f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isKrakenConfigured) EmeraldGreen else HoneyAmber,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (isKrakenConfigured) "KEYS READY" else "PUBLIC OHLC ONLY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isKrakenConfigured) EmeraldGreen else HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = if (isKrakenConfigured) {
                                    "Manual Kraken API credentials configured. You can execute live signed Kraken market & trailing-stop orders or sync live Kraken balances."
                                } else {
                                    "Live 1m Kraken OHLC candle feeds are active for all 20 crypto pairs (BTC, ETH, SOL, etc.). To enable live Kraken order execution and balance sync, enter your Kraken API Key and Secret manually in the API Keys panel below."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DeskActionButton(
                                    label = if (krakenLiveMode) "MODE: KRAKEN LIVE" else "MODE: KRAKEN PAPER",
                                    bgColor = if (krakenLiveMode) EmeraldGreen else IndigoPrimary,
                                    onClick = onToggleKrakenLiveMode,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("toggle_kraken_live_button")
                                )
                                DeskActionButton(
                                    label = "SYNC KRAKEN BALANCES",
                                    bgColor = SeafoamCyan,
                                    textColor = Color(0xFF04141C),
                                    onClick = onSyncKrakenBalances,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sync_kraken_balances_button")
                                )
                            }
                        }
                    }
                }

                // 2. Gemini AI Risk & Execution Guardrails Card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "GEMINI AI RISK & EXECUTION GUARDRAILS",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactDeskInput(
                                    value = minConfText,
                                    onValueChange = { minConfText = it },
                                    label = "Min AI Conf (0-1)",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactDeskInput(
                                    value = minRrText,
                                    onValueChange = { minRrText = it },
                                    label = "Min R:R Ratio",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactDeskInput(
                                    value = riskPctText,
                                    onValueChange = { riskPctText = it },
                                    label = "Risk/Trade %",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactDeskInput(
                                    value = maxBuyText,
                                    onValueChange = { maxBuyText = it },
                                    label = "Max Buy $",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactDeskInput(
                                    value = maxSellText,
                                    onValueChange = { maxSellText = it },
                                    label = "Max Sell $",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactDeskInput(
                                    value = dailyLossText,
                                    onValueChange = { dailyLossText = it },
                                    label = "Daily Loss Cap $",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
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
                                    onCheckedChange = { pushAlertsEnabled = it }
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
                                    onCheckedChange = { biometricLockEnabled = it }
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            DeskActionButton(
                                label = "SAVE RISK GUARDRAILS & PREFERENCES",
                                bgColor = EmeraldGreen,
                                onClick = {
                                    onSaveRiskSettings(
                                        minConfText.toDoubleOrNull() ?: account.minConfidence,
                                        minRrText.toDoubleOrNull() ?: account.minRrRatio,
                                        riskPctText.toDoubleOrNull() ?: account.riskPerTradePct,
                                        feePctText.toDoubleOrNull() ?: account.feePercent,
                                        maxBuyText.toDoubleOrNull() ?: account.maxBuyTrade,
                                        maxSellText.toDoubleOrNull() ?: account.maxSellTrade,
                                        dailyLossText.toDoubleOrNull() ?: account.dailyLossLimit,
                                        pushAlertsEnabled,
                                        biometricLockEnabled
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_risk_settings_button")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Wallet Control & Portfolio Reset Location: Open the Hamburger Menu (☰) → All AI Control → Portfolio.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                    }
                }
            }

            if (selectedSubTab == WalletSubTab.ACCOUNTS_FX) {
                // 1A. Unified Account Crypto vs. Stocks Gains & Losses Monitor (read-only here; Wallet Control is strictly in Portfolio)
                item {
                    BotAccountsLedgerCard(
                        account = account,
                        cryptoBotPnlSummary = cryptoBotPnlSummary,
                        expertBotPnlSummary = expertBotPnlSummary,
                        displayCurrency = activeCurrency,
                        fxRates = fxRates,
                        assetTotals = assetTotals,
                        trades = trades,
                        positions = positions,
                        quotesMap = quotesMap,
                        equityHistory = equityHistory,
                        onSetCustomAiBotStartingBalance = null
                    )
                }

                // 1B. Direct Exchange Money -> Crypto Card
                item {
                    ExchangeCashToCryptoCard(
                        account = account,
                        quotesMap = quotesMap,
                        fxRates = fxRates,
                        onExecuteExchange = onExchangeCashToCrypto
                    )
                }

                // 0. App APK Download Card
                item {
                    AppApkDownloadCard()
                }

                // 1. Multi-Currency Account & FX Conversion Desk
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "MULTI-CURRENCY FX WALLET & DISPLAY CURRENCY",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Total Cash Value: ${FormatUtils.formatCurrency(totalCashUsd, activeCurrency, fxRates)} (Active Display: ${activeCurrency.code})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SnowTextPrimary
                            )
                            Text(
                                text = "USD Cash Balance: ${FormatUtils.formatCurrency(account.cashUsd + account.cryptoBotCashUsd + account.expertBotCashUsd, activeCurrency, fxRates)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Display Currency Selector Pills
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (curr in SupportedCurrency.entries) {
                                    val selected = curr == activeCurrency
                                    val rate = fxRates[curr.code] ?: curr.defaultRatePerUsd
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                            .clickable { onSelectDisplayCurrency(curr) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("display_currency_${curr.code}")
                                    ) {
                                        Text(
                                            text = "${curr.symbol} ${curr.code} (${"%.2f".format(rate)})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Individual Currency Balances Grid
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CurrencyBalancePill("USD", "$", account.cashUsd)
                                CurrencyBalancePill("EUR", "€", account.cashEur)
                                CurrencyBalancePill("GBP", "£", account.cashGbp)
                                CurrencyBalancePill("JPY", "¥", account.cashJpy)
                                CurrencyBalancePill("CAD", "C$", account.cashCad)
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Instant FX Cash Conversion (From -> To)",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            // From Currency Pills
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "FROM:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.width(42.dp)
                                )
                                for (c in SupportedCurrency.entries) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (fromCurrency == c) EmeraldGreen else OceanBgCardAlt)
                                            .clickable { fromCurrency = c }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = c.code,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // To Currency Pills
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "TO:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.width(42.dp)
                                )
                                for (c in SupportedCurrency.entries) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (toCurrency == c) SeafoamCyan else OceanBgCardAlt)
                                            .clickable { toCurrency = c }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = c.code,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (toCurrency == c) Color(0xFF04141C) else SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactDeskInput(
                                    value = convertAmountInput,
                                    onValueChange = { convertAmountInput = it },
                                    label = "Amount (${fromCurrency.code})",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                DeskActionButton(
                                    label = "CONVERT ${fromCurrency.code} -> ${toCurrency.code}",
                                    bgColor = IndigoPrimary,
                                    onClick = {
                                        val amt = convertAmountInput.toDoubleOrNull() ?: 0.0
                                        onConvertCurrency(fromCurrency, toCurrency, amt)
                                    },
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("convert_fx_button")
                                )
                            }
                        }
                    }
                }
            }

            if (selectedSubTab == WalletSubTab.ALERTS_SECURITY) {
                // 2B. Granular In-App & System Push Notification Controls
                item {
                    NotificationSettingsCard(
                        prefs = notificationPrefs,
                        onUpdatePrefs = onUpdateNotificationPrefs,
                        onSetAllInApp = onSetAllInAppNotifications
                    )
                }

                // 3. Security PIN & Session Controls Card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "SECURITY PIN & CLOUD ACCOUNT",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Signed in as: ${userEmail.ifBlank { "Google Cloud Trader" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactDeskInput(
                                    value = customPinInput,
                                    onValueChange = { customPinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                    label = "Trading Desk PIN (4-6 digits)",
                                    isNumber = true,
                                    modifier = Modifier.weight(1f)
                                )
                                DeskActionButton(
                                    label = "UPDATE PIN",
                                    bgColor = IndigoPrimary,
                                    onClick = {
                                        BiometricSecurityHelper.savePin(context, customPinInput)
                                        pinFeedback = "PIN updated to ${BiometricSecurityHelper.getSavedPin(context)}."
                                    },
                                    modifier = Modifier.width(110.dp)
                                )
                            }

                            if (pinFeedback != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = pinFeedback ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DeskActionButton(
                                    label = "LOCK DESK NOW",
                                    bgColor = HoneyAmber,
                                    textColor = Color(0xFF140E02),
                                    onClick = onLockDeskNow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("lock_desk_now_button")
                                )
                                DeskActionButton(
                                    label = "SIGN OUT GOOGLE",
                                    bgColor = CoralRed,
                                    onClick = onSignOut,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sign_out_button")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GainsVaultReserveCard(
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
                text = "${vaultReservePct.toInt()}% of realized profit from every winning Crypto and Stock trade sweeps automatically into this Vault. Once a week, the AI assesses how you can reinvest or save it — or you can transfer funds to your trading wallet or export out to external savings.",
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

            // Mode Toggle: Internal Trading Wallet vs Outside Savings / Venmo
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
                // Owner-Only Manual Transfer Section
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactDeskInput(
                                value = transferAmtUsdInput,
                                onValueChange = { transferAmtUsdInput = it },
                                label = "Amount (USD)",
                                isNumber = true,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("vault_transfer_amount_input")
                            )
                            for ((label, frac) in listOf("25%" to 0.25, "50%" to 0.50, "100%" to 1.0)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(0.6f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OceanBgCard)
                                        .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            transferAmtUsdInput = "%.2f".format(lockedGainsVaultUsd * frac)
                                        }
                                        .padding(vertical = 10.dp)
                                        .testTag("vault_pct_${label.replace("%", "")}")
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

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
                // Outside Savings / Venmo Export Section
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactDeskInput(
                                value = transferAmtUsdInput,
                                onValueChange = { transferAmtUsdInput = it },
                                label = "Export Amount ($)",
                                isNumber = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            for ((label, frac) in listOf("25%" to 0.25, "50%" to 0.50, "100%" to 1.0)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(0.6f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OceanBgCard)
                                        .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            transferAmtUsdInput = "%.2f".format(lockedGainsVaultUsd * frac)
                                        }
                                        .padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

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
private fun CurrencyBalancePill(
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
