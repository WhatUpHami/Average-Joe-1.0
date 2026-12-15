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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.BiometricSecurityHelper
import com.example.data.BotAccountLedger
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.NetworkSweepUiState
import com.example.data.NotificationPreferences
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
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
        biometricLockEnabled: Boolean,
        maxSlippageBps: Double,
        slippageLimitFallbackEnabled: Boolean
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
    onTransferVaultToOutside: (amountUsd: Double, destinationName: String, destinationMethod: String) -> Boolean = { _, _, _ -> false },
    onSetCustomPaperCash: (amountUsd: Double) -> Unit = {},
    onSetVaultReservePct: (pct: Double) -> Unit = {},
    onResetCryptoWalletTo50: () -> Unit = {},
    onSetCustomAiBotStartingBalance: (amountUsd: Double) -> Unit = {},
    onResetPaperAccountToZero: () -> Unit = {},
    krakenTransportStatus: String = "REST Ready",
    lastKrakenSyncLabel: String = "—",
    onSetExecutionMode: (String) -> Unit = {},
    savedWorkerUrl: String = "",
    workerConfigProbeState: WorkerConfigProbeUiState = WorkerConfigProbeUiState.Idle,
    onRunWorkerConfigCheck: (url: String, token: String) -> Unit = { _, _ -> },
    networkSweepState: NetworkSweepUiState = NetworkSweepUiState.Idle,
    onRunAllNetworkEndpointsTest: (url: String, token: String) -> Unit = { _, _ -> },
    drawdownBreakerState: DrawdownCircuitBreakerState = DrawdownCircuitBreakerState(),
    onUpdateDrawdownBreaker: (enabled: Boolean, maxDrawdownPct: Double) -> Unit = { _, _ -> },
    onResetDrawdownBreaker: () -> Unit = {},
    capitalSplits: com.example.data.CapitalModeSplits? = null,
    crossBrokerAllocation: com.example.data.CrossBrokerAllocationState = com.example.data.CrossBrokerAllocationState(),
    personalityState: com.example.data.PrometheusPersonalityState = com.example.data.PrometheusPersonalityState(),
    disciplineSnapshot: com.example.data.PrometheusDisciplineSnapshot = com.example.data.PrometheusDisciplineSnapshot(),
    krakenXStocksEnabled: Boolean = false,
    onToggleKrakenXStocks: () -> Unit = {},
    onExecuteCrossBrokerTransfer: (
        direction: com.example.data.CrossBrokerTransferDirection,
        rail: com.example.data.CrossBrokerTransferRail,
        amountUsd: Double,
        assetSymbol: String,
        destinationOrKey: String
    ) -> Unit = { _, _, _, _, _ -> },
    isAlpacaConfigured: Boolean = AlpacaBrokerClient.isCredentialsConfigured(),
    alpacaLiveEndpointEnabled: Boolean = false,
    alpacaPaperRoutingEnabled: Boolean = true,
    alpacaAccountSnapshot: AlpacaAccountSnapshot? = null,
    lastAlpacaSyncLabel: String = "—",
    onToggleAlpacaLiveEndpoint: () -> Unit = {},
    onToggleAlpacaPaperRouting: () -> Unit = {},
    onSyncAlpacaBalances: () -> Unit = {},
    onSaveAlpacaCredentials: (key: String, secret: String) -> Boolean = { _, _ -> false },
    onAutoFitRiskGuardrails: (walletBalanceUsd: Double, equityUsd: Double) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val activeCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }
    val resolvedSplits = remember(account, positions, quotesMap, krakenLiveMode, capitalSplits) {
        capitalSplits ?: BotAccountLedger.computeCapitalModeSplits(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            krakenLiveMode = krakenLiveMode
        )
    }
    val walletBasisUsd = remember(resolvedSplits, totalCashUsd) {
        kotlin.math.max(0.0, resolvedSplits.primaryDisplayedWalletCashUsd.takeIf { it > 0.0 } ?: totalCashUsd)
    }
    val equityBasisUsd = remember(assetTotals, totalCashUsd, positions, quotesMap, walletBasisUsd) {
        val holdingsFallback = positions.sumOf { p ->
            val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
            kotlin.math.max(0.0, p.quantity) * kotlin.math.max(0.0, px)
        }
        kotlin.math.max(walletBasisUsd, assetTotals?.totalEquityUsd ?: (totalCashUsd + holdingsFallback))
    }

    // FX Converter State
    var fromCurrency by remember { mutableStateOf(SupportedCurrency.USD) }
    var toCurrency by remember { mutableStateOf(SupportedCurrency.EUR) }
    var convertAmountInput by remember { mutableStateOf("100") }

    var customPinInput by remember(account.userId) {
        mutableStateOf(BiometricSecurityHelper.getSavedPin(context, account.userId))
    }
    var pinFeedback by remember { mutableStateOf<String?>(null) }
    var selectedSubTab by rememberSaveable { mutableStateOf(WalletSubTab.ACCOUNTS_FX) }

    if (selectedSubTab != WalletSubTab.ACCOUNTS_FX) {
        BackHandler {
            selectedSubTab = WalletSubTab.ACCOUNTS_FX
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Grouped Wallet & Settings Sub-Tab Pill Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(50))
                .background(OceanBgCard.copy(alpha = 0.92f))
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(50))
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
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) IndigoPrimary else Color.Transparent)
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
                    DrawdownCircuitBreakerCard(
                        state = drawdownBreakerState,
                        displayCurrency = activeCurrency,
                        fxRates = fxRates,
                        onUpdateConfig = onUpdateDrawdownBreaker,
                        onResetAndRearm = onResetDrawdownBreaker
                    )
                }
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
                    CloudExecutionAndHeartbeatCard(
                        account = account,
                        onSetExecutionMode = onSetExecutionMode,
                        savedWorkerUrl = savedWorkerUrl,
                        workerConfigProbeState = workerConfigProbeState,
                        onRunWorkerConfigCheck = onRunWorkerConfigCheck,
                        networkSweepState = networkSweepState,
                        onRunAllNetworkEndpointsTest = onRunAllNetworkEndpointsTest
                    )
                }
                item {
                    CustomApiKeysCard(
                        alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
                        onToggleAlpacaLiveEndpoint = onToggleAlpacaLiveEndpoint,
                        onSaveAlpacaCredentials = onSaveAlpacaCredentials
                    )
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
                                    text = "KRAKEN EXCHANGE ($krakenTransportStatus)",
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

                // 0.5 Alpaca Brokerage Integration Card in System section
                item {
                    SystemAlpacaBrokerageCard(
                        isAlpacaConfigured = isAlpacaConfigured,
                        alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
                        alpacaPaperRoutingEnabled = alpacaPaperRoutingEnabled,
                        alpacaAccountSnapshot = alpacaAccountSnapshot,
                        lastAlpacaSyncLabel = lastAlpacaSyncLabel,
                        onToggleAlpacaLiveEndpoint = onToggleAlpacaLiveEndpoint,
                        onToggleAlpacaPaperRouting = onToggleAlpacaPaperRouting,
                        onSyncAlpacaBalances = onSyncAlpacaBalances,
                        onSaveAlpacaCredentials = { key, secret ->
                            AlpacaBrokerClient.saveManualCredentials(context, key, secret)
                            onSaveAlpacaCredentials(key, secret)
                        }
                    )
                }

                // 2. Gemini AI Risk & Execution Guardrails Card (Wallet Auto-Scaled + Sticky Manual Lock)
                item {
                    SystemRiskGuardrailsCard(
                        account = account,
                        activeCurrency = activeCurrency,
                        fxRates = fxRates,
                        walletBasisUsd = walletBasisUsd,
                        equityBasisUsd = equityBasisUsd,
                        alpacaAccountSnapshot = alpacaAccountSnapshot,
                        onSaveRiskSettings = onSaveRiskSettings,
                        onAutoFitRiskGuardrails = onAutoFitRiskGuardrails
                    )
                }
            }

            if (selectedSubTab == WalletSubTab.ACCOUNTS_FX) {
                // 1. Live Kraken Balance Sync Status Bar
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = OceanBgCard.copy(alpha = 0.94f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (krakenLiveMode) EmeraldGreen.copy(alpha = 0.75f) else OceanBorderSubtle,
                                RoundedCornerShape(22.dp)
                            )
                            .testTag("wallet_fx_kraken_live_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (krakenLiveMode) {
                                        "KRAKEN LIVE WALLET ($krakenTransportStatus)"
                                    } else {
                                        "KRAKEN SPOT WALLET SYNC ($krakenTransportStatus)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (krakenLiveMode) EmeraldGreen else SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Last Sync: $lastKrakenSyncLabel • Live Cash: ${FormatUtils.formatCurrency(totalCashUsd, activeCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SeafoamCyan)
                                    .clickable { onSyncKrakenBalances() }
                                    .padding(horizontal = 12.dp)
                                    .testTag("wallet_fx_sync_kraken_btn")
                            ) {
                                Text(
                                    text = "SYNC LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF04141C),
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // 1.5 Cross-Broker Kraken <-> Alpaca Bridge & xStocks Toggle
                item {
                    KrakenAlpacaTransferBubbleCard(
                        splits = resolvedSplits,
                        allocationState = crossBrokerAllocation,
                        personality = personalityState,
                        discipline = disciplineSnapshot,
                        drawdownBreaker = drawdownBreakerState,
                        krakenXStocksEnabled = krakenXStocksEnabled,
                        displayCurrency = activeCurrency,
                        fxRates = fxRates,
                        onToggleKrakenXStocks = onToggleKrakenXStocks,
                        onExecuteTransfer = onExecuteCrossBrokerTransfer
                    )
                }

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
                        onSetCustomAiBotStartingBalance = null,
                        capitalSplits = resolvedSplits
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
                                text = "${resolvedSplits.activeRealmLabel} Cash: ${FormatUtils.formatCurrency(resolvedSplits.primaryDisplayedWalletCashUsd, activeCurrency, fxRates)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            ModeIsolatedBalancesStrip(
                                splits = resolvedSplits,
                                displayCurrency = activeCurrency,
                                fxRates = fxRates,
                                includeVaultInPaper = true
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
                                        BiometricSecurityHelper.savePin(context, customPinInput, account.userId)
                                        pinFeedback = "Trading Desk PIN updated for this account."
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
