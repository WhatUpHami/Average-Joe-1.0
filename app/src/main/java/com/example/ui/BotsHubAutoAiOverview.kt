package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.AiBotWatchlistItem
import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CapitalModeSplits
import com.example.data.CryptoFastSignal
import com.example.data.EquityPoint
import com.example.data.FormatUtils
import com.example.data.KrakenExchangeClient
import com.example.data.LiveBotPnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
import com.example.data.SimpleAiOutlookHelper
import com.example.data.StockExecutionSessionRouter
import com.example.data.StockSessionRegime
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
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

@Composable
internal fun PortfolioAutoAiOverviewSection(
    account: UserAccount,
    assetTotals: AccountAssetTotals,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint>,
    cryptoSignals: List<CryptoFastSignal>,
    profitBotReport: ProfitBotReport?,
    cryptoEnabled: Boolean,
    profitBotEnabled: Boolean,
    alwaysOnServiceEnabled: Boolean,
    isBackgroundServiceRunning: Boolean,
    serviceStatusText: String,
    isAiBusy: Boolean,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    cryptoBotPnlSummary: LiveBotPnlSummary,
    expertBotPnlSummary: LiveBotPnlSummary,
    onToggleAutoTrade: () -> Unit,
    onToggleAlwaysOnService: () -> Unit,
    onRunPortfolioAiCycle: () -> Unit,
    onSwitchToCryptoBot: () -> Unit,
    onSwitchToExpertsBot: () -> Unit,
    onSwitchToPortfolio: () -> Unit = {},
    onOpenStockDetail: (String) -> Unit,
    fullAiControlEnabled: Boolean = true,
    onToggleFullAiControl: (Boolean) -> Unit = {},
    onRunPreAssessmentAndExecuteNow: () -> Unit = {},
    onToggleCryptoBotLiveLicense: (() -> Unit)? = null,
    onToggleExpertBotLiveLicense: (() -> Unit)? = null,
    onToggleMasterLiveTrading: (() -> Unit)? = null,
    onTransferToBotWallet: ((BotFundingSource, Double) -> Unit)? = null,
    onRebalanceBotWalletsEvenly: (() -> Unit)? = null,
    onApplyAccountUpdates: ((Map<String, Any>) -> Unit)? = null,
    aiBotWatchlist: List<AiBotWatchlistItem> = emptyList(),
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)? = null,
    isUpdatingLiveMode: Boolean = false,
    krakenCredentialsConfigured: Boolean = false,
    onSaveKrakenCredentials: ((String, String) -> Boolean)? = null,
    alpacaCredentialsConfigured: Boolean = false,
    alpacaAccountSnapshot: AlpacaAccountSnapshot? = null,
    alpacaPaperRoutingEnabled: Boolean = true,
    alpacaLiveEndpointEnabled: Boolean = false,
    lastAlpacaSyncLabel: String = "Not synced",
    onSyncAlpacaBalances: () -> Unit = {},
    onToggleAlpacaPaperRouting: () -> Unit = {},
    onToggleAlpacaLiveEndpoint: () -> Unit = {},
    resolvedSplits: CapitalModeSplits = BotAccountLedger.computeCapitalModeSplits(account = account),
    autoCryptoToStockRotationEnabled: Boolean = true,
    onToggleAutoCryptoToStockRotation: () -> Unit = {}
) {
    val context = LocalContext.current
    var showKrakenKeysDialog by remember { mutableStateOf(false) }
    var pendingTargetAfterKeySave by remember { mutableStateOf<String?>(null) }
    var pendingLiveConfirmTarget by remember { mutableStateOf<String?>(null) }

    fun executeLiveToggleForTarget(target: String) {
        when (target) {
            "CRYPTO" -> onToggleCryptoBotLiveLicense?.invoke()
            "EXPERT" -> onToggleExpertBotLiveLicense?.invoke()
            "MASTER" -> onToggleMasterLiveTrading?.invoke()
        }
    }

    fun requestLiveToggle(target: String, currentlyLive: Boolean) {
        if (isUpdatingLiveMode) return
        if (currentlyLive) {
            executeLiveToggleForTarget(target)
            return
        }
        val hasKeysNow = krakenCredentialsConfigured || KrakenExchangeClient.isCredentialsConfigured()
        if (!hasKeysNow) {
            pendingTargetAfterKeySave = target
            showKrakenKeysDialog = true
        } else {
            pendingLiveConfirmTarget = target
        }
    }

    if (showKrakenKeysDialog) {
        var apiKeyInput by remember { mutableStateOf(CustomApiPreferences.getKrakenKey(context)) }
        var apiSecretInput by remember { mutableStateOf(CustomApiPreferences.getKrakenSecret(context)) }
        var keyValidationError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = {
                showKrakenKeysDialog = false
                pendingTargetAfterKeySave = null
            },
            containerColor = OceanBgCard,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = "Kraken API Keys",
                        tint = HoneyAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Kraken API Keys Required",
                        style = MaterialTheme.typography.titleMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your Kraken API Key and Private Secret to unlock real-money live trading. Keys are stored locally on this device only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = {
                            apiKeyInput = it
                            keyValidationError = null
                        },
                        label = { Text("Kraken API Key") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kraken_dialog_api_key_input")
                    )
                    OutlinedTextField(
                        value = apiSecretInput,
                        onValueChange = {
                            apiSecretInput = it
                            keyValidationError = null
                        },
                        label = { Text("Kraken Private Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kraken_dialog_api_secret_input")
                    )
                    if (keyValidationError != null) {
                        Text(
                            text = keyValidationError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val k = apiKeyInput.trim()
                        val s = apiSecretInput.trim()
                        if (k.isEmpty() || s.isEmpty()) {
                            keyValidationError = "Both Kraken API Key and Private Secret are required."
                            return@Button
                        }
                        val saved = onSaveKrakenCredentials?.invoke(k, s) ?: run {
                            KrakenExchangeClient.saveManualCredentials(context, k, s)
                            KrakenExchangeClient.isCredentialsConfigured()
                        }
                        if (saved) {
                            val nextTarget = pendingTargetAfterKeySave
                            showKrakenKeysDialog = false
                            pendingTargetAfterKeySave = null
                            if (nextTarget != null) {
                                pendingLiveConfirmTarget = nextTarget
                            }
                        } else {
                            keyValidationError = "Could not save credentials. Check both fields and try again."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldGreen,
                        contentColor = Color(0xFF04141C)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("kraken_dialog_save_btn")
                ) {
                    Text("Save & Continue", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showKrakenKeysDialog = false
                        pendingTargetAfterKeySave = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = SlateTextSecondary)
                }
            }
        )
    }

    val activeConfirmTarget = pendingLiveConfirmTarget
    if (activeConfirmTarget != null) {
        val targetDisplayName = when (activeConfirmTarget) {
            "CRYPTO" -> "Crypto Bot Live License"
            "EXPERT" -> "Deep Learning Agent Live License"
            else -> "Master Live Switch (All Bots)"
        }
        AlertDialog(
            onDismissRequest = { pendingLiveConfirmTarget = null },
            containerColor = OceanBgCard,
            title = {
                Text(
                    text = "Confirm Real-Money Live Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmeraldGreen,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "You are activating $targetDisplayName on Kraken.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Before real-money orders begin, existing simulated Paper balances, holdings, and Paper trade history will be cleared in a fast cloud batch and replaced with your live Kraken balances.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingLiveConfirmTarget = null
                        executeLiveToggleForTarget(activeConfirmTarget)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldGreen,
                        contentColor = Color(0xFF04141C)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_go_live_btn")
                ) {
                    Text("Confirm & Go Live", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingLiveConfirmTarget = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_go_live_btn")
                ) {
                    Text("Stay in Paper", color = HoneyAmber)
                }
            }
        )
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("portfolio_ai_bot_overview"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, EmeraldGreen, RoundedCornerShape(12.dp))
                    .clickable { onSwitchToPortfolio() }
                    .testTag("ai_control_open_portfolio_wallet_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "📊 PORTFOLIO • WALLET CONTROL & RESET PORTFOLIO",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Only UI for Wallet Control & Resetting Portfolio Balance (AI bots are strictly blocked from adding cash or resetting your portfolio).",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    DeskActionButton(
                        label = "OPEN PORTFOLIO",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = onSwitchToPortfolio,
                        modifier = Modifier.testTag("ai_control_open_portfolio_button")
                    )
                }
            }
        }

        item {
            SimpleAiPreAssessmentAndControlCard(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                fullAiControlEnabled = fullAiControlEnabled,
                isAiBusy = isAiBusy,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onToggleFullAiControl = onToggleFullAiControl,
                onRunPreAssessmentAndExecuteNow = onRunPreAssessmentAndExecuteNow
            )
        }

        item {
            UnifiedSimpleAiOutlooksCard(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                cryptoSignals = cryptoSignals,
                profitBotReport = profitBotReport,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onOpenSymbol = onOpenStockDetail
            )
        }

        item {
            PrometheusAiBotWatchlistTableCard(
                aiBotWatchlist = aiBotWatchlist,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onOpenStockDetail = onOpenStockDetail,
                onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist,
                maxRows = 10,
                showActionHeader = false
            )
        }

        item {
            val masterLive = account.masterLiveRealMoney || (account.cryptoBotLiveRealMoney && account.expertBotLiveRealMoney)
            val cryptoLive = account.cryptoBotLiveRealMoney || account.masterLiveRealMoney
            val expertLive = account.expertBotLiveRealMoney || account.masterLiveRealMoney
            val keysReady = krakenCredentialsConfigured || KrakenExchangeClient.isCredentialsConfigured()

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = if (masterLive || cryptoLive || expertLive) EmeraldGreen.copy(alpha = 0.85f) else SeafoamCyan.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .testTag("real_money_licenses_card")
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
                                imageVector = Icons.Filled.AccountBalanceWallet,
                                contentDescription = "Real Money Bot Licenses",
                                tint = if (masterLive || cryptoLive || expertLive) EmeraldGreen else SeafoamCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "REAL MONEY LIVE TRADING LICENSES",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isUpdatingLiveMode -> "Syncing live trading license & cloud ledger..."
                                        masterLive -> "MASTER LIVE ENGAGED • Both bots routing orders directly to Kraken"
                                        !keysReady -> "Kraken API keys not saved yet — tap any button to configure"
                                        else -> "Kraken keys verified • Independent real-money execution switches"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isUpdatingLiveMode -> SeafoamCyan
                                        masterLive -> EmeraldGreen
                                        !keysReady -> HoneyAmber
                                        else -> SlateTextSecondary
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (isUpdatingLiveMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SeafoamCyan.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = SeafoamCyan
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "SYNCING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (keysReady) EmeraldGreen.copy(alpha = 0.16f)
                                        else HoneyAmber.copy(alpha = 0.2f)
                                    )
                                    .border(
                                        1.dp,
                                        if (keysReady) EmeraldGreen else HoneyAmber,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        pendingTargetAfterKeySave = null
                                        showKrakenKeysDialog = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("kraken_keys_setup_badge"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (keysReady) "KEYS READY" else "SETUP KEYS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (keysReady) EmeraldGreen else HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (cryptoLive) EmeraldGreen.copy(alpha = 0.14f) else OceanBgInput)
                                .border(
                                    1.5.dp,
                                    if (cryptoLive) EmeraldGreen else OceanBorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isUpdatingLiveMode) {
                                    requestLiveToggle("CRYPTO", cryptoLive)
                                }
                                .padding(10.dp)
                                .testTag("toggle_crypto_bot_live_license_button")
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "CRYPTO BOT",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (cryptoLive) EmeraldGreen else OceanBgCardAlt)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (cryptoLive) "LIVE" else "PAPER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cryptoLive) Color(0xFF04141C) else SlateTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (cryptoLive) "Executing REAL MONEY on Kraken" else "Paper simulated trading",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cryptoLive) EmeraldGreen else SlateTextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = when {
                                        isUpdatingLiveMode -> "UPDATING..."
                                        cryptoLive -> "TAP TO REVERT TO PAPER"
                                        !keysReady -> "TAP TO ADD KEYS & GO LIVE"
                                        else -> "TAP TO GO LIVE"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cryptoLive) HoneyAmber else SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (expertLive) EmeraldGreen.copy(alpha = 0.14f) else OceanBgInput)
                                .border(
                                    1.5.dp,
                                    if (expertLive) EmeraldGreen else OceanBorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isUpdatingLiveMode) {
                                    requestLiveToggle("EXPERT", expertLive)
                                }
                                .padding(10.dp)
                                .testTag("toggle_expert_bot_live_license_button")
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "DL AGENT",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (expertLive) EmeraldGreen else OceanBgCardAlt)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (expertLive) "LIVE" else "PAPER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (expertLive) Color(0xFF04141C) else SlateTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (expertLive) "Deep Learning Agent LIVE (Prometheus Fleet)" else "Paper simulated trading",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expertLive) EmeraldGreen else SlateTextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = when {
                                        isUpdatingLiveMode -> "UPDATING..."
                                        expertLive -> "TAP TO REVERT TO PAPER"
                                        !keysReady -> "TAP TO ADD KEYS & GO LIVE"
                                        else -> "TAP TO GO LIVE"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expertLive) HoneyAmber else SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (masterLive) EmeraldGreen.copy(alpha = 0.16f) else OceanBgCardAlt)
                            .border(
                                1.5.dp,
                                if (masterLive) EmeraldGreen else SeafoamCyan.copy(alpha = 0.7f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !isUpdatingLiveMode) {
                                requestLiveToggle("MASTER", masterLive)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("toggle_master_live_switch_button")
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
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = "Master Switch",
                                    tint = if (masterLive) EmeraldGreen else SeafoamCyan,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (masterLive)
                                            "MASTER LIVE SWITCH: ALL BOTS LIVE (REAL MONEY)"
                                        else
                                            "MASTER LIVE SWITCH: TURN ON BOTH BOTS LIVE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (masterLive) EmeraldGreen else SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isUpdatingLiveMode -> "Updating cloud live licenses..."
                                            masterLive -> "Crypto Bot & Deep Learning Agent executing live fills on Kraken"
                                            !keysReady -> "Tap to enter Kraken API keys and engage both bots live"
                                            else -> "Tap to simultaneously activate real money Kraken licenses for both bots"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = masterLive,
                                onCheckedChange = null,
                                enabled = !isUpdatingLiveMode
                            )
                        }
                    }
                }
            }
        }

        item {
            val stockSession = StockExecutionSessionRouter.resolveSessionRegime(
                clockOverride = AlpacaBrokerClient.lastClockFlow.value
            )
            val alpacaReady = alpacaCredentialsConfigured || AlpacaBrokerClient.isCredentialsConfigured()
            val krakenReady = krakenCredentialsConfigured || KrakenExchangeClient.isCredentialsConfigured()
            val lastAlpacaRec by AlpacaBrokerClient.lastReconciliationFlow.collectAsState()
            val sessionBadgeColor = when (stockSession) {
                StockSessionRegime.REGULAR_HOURS -> EmeraldGreen
                StockSessionRegime.OPEN_BELL_AUCTION,
                StockSessionRegime.CLOSE_BELL_AUCTION,
                StockSessionRegime.PRE_MARKET,
                StockSessionRegime.AFTER_HOURS -> HoneyAmber
                StockSessionRegime.MARKET_CLOSED -> SeafoamCyan
            }
            val alpacaRouteLabel = when {
                !alpacaReady -> "SECRETS NEEDED"
                alpacaLiveEndpointEnabled -> "ALPACA LIVE"
                alpacaPaperRoutingEnabled -> "ALPACA PAPER"
                else -> "LOCAL PAPER"
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = if (alpacaReady) EmeraldGreen.copy(alpha = 0.7f) else SeafoamCyan.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .testTag("cross_market_broker_routing_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UNIFIED CROSS-MARKET BROKER ROUTING",
                                style = MaterialTheme.typography.labelLarge,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (stockSession == StockSessionRegime.MARKET_CLOSED) {
                                    "${stockSession.displayTitle} • Overnight 24/7 Kraken Pivot Active"
                                } else {
                                    "${stockSession.displayTitle} • Dynamic EV Competition Active"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(sessionBadgeColor.copy(alpha = 0.18f))
                                .border(1.dp, sessionBadgeColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("stock_session_regime_badge")
                        ) {
                            Text(
                                text = if (stockSession == StockSessionRegime.MARKET_CLOSED) "24/7 KRAKEN PIVOT" else stockSession.shortBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = sessionBadgeColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgInput,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "CRYPTO (24/7)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (account.cryptoBotLiveRealMoney || account.masterLiveRealMoney) "KRAKEN LIVE" else if (krakenReady) "KRAKEN PAPER" else "PAPER LEDGER",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (stockSession == StockSessionRegime.MARKET_CLOSED) "Primary Overnight Venue" else "24/7 Spot & Margin",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgInput,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "US STOCKS & ETFS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = alpacaRouteLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = alpacaAccountSnapshot?.let { snap ->
                                        "Eq \$${"%,.0f".format(snap.equityUsd)} • ${snap.positionsQtyBySymbol.size} pos"
                                    } ?: if (alpacaReady) "Ready to sync" else "AI Studio Secrets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }

                    lastAlpacaRec?.let { rec ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = OceanBgInput,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Reconciler: ${rec.summary} (${rec.syncedAtLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!alpacaReady) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = HoneyAmber.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, HoneyAmber.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        ) {
                            Text(
                                text = "Enter your Alpaca API Key & Secret in System → 24/7 & Risk (API Keys) or configure AI Studio Secrets to route stock & ETF orders directly to Alpaca Paper or Live brokerage.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Route Paper Stock Orders to Alpaca",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Sync: $lastAlpacaSyncLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Switch(
                                checked = alpacaPaperRoutingEnabled,
                                onCheckedChange = { onToggleAlpacaPaperRouting() }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (alpacaLiveEndpointEnabled) "Alpaca Endpoint: LIVE (api.alpaca.markets)" else "Alpaca Endpoint: PAPER (paper-api.alpaca.markets)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (alpacaLiveEndpointEnabled) EmeraldGreen else SeafoamCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Independent of Kraken Live/Paper toggle — routes US stock/ETF orders",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Switch(
                                checked = alpacaLiveEndpointEnabled,
                                onCheckedChange = { onToggleAlpacaLiveEndpoint() }
                            )
                        }

                        DeskActionButton(
                            label = "RECONCILE ALPACA ORDERS, POSITIONS & CLOCK",
                            bgColor = IndigoPrimary,
                            onClick = onSyncAlpacaBalances,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_alpaca_account_button")
                        )
                    }
                }
            }
        }

        item {
            BotAccountsLedgerCard(
                account = account,
                cryptoBotPnlSummary = cryptoBotPnlSummary,
                expertBotPnlSummary = expertBotPnlSummary,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                assetTotals = assetTotals,
                trades = trades,
                positions = positions,
                quotesMap = quotesMap,
                equityHistory = equityHistory,
                onTransferToBot = onTransferToBotWallet,
                onRebalanceEvenly = onRebalanceBotWalletsEvenly,
                onSetCustomAiBotStartingBalance = null,
                capitalSplits = resolvedSplits
            )
        }

        item {
            DeepLearningTelemetryCard(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                trades = trades,
                equityHistory = equityHistory,
                onApplyAccountUpdates = onApplyAccountUpdates
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = "All Autonomous Bots",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "AUTONOMOUS BOTS COMMAND CENTER",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BotMiniTile(
                            name = "CRYPTO BOT",
                            active = cryptoEnabled,
                            onClick = onSwitchToCryptoBot,
                            modifier = Modifier.weight(1f)
                        )
                        BotMiniTile(
                            name = "DL AGENT",
                            active = profitBotEnabled,
                            onClick = onSwitchToExpertsBot,
                            modifier = Modifier.weight(1f)
                        )
                        BotMiniTile(
                            name = "PORTFOLIO AI",
                            active = account.autoTradeEnabled,
                            onClick = onToggleAutoTrade,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini + Deep Learning Portfolio Auto-Trader",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Min Conf ${(account.minConfidence * 100).toInt()}% • Min R:R ${"%.2f".format(account.minRrRatio)}x • Trailing -${"%.1f".format(account.trailingStopPct)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Switch(
                            checked = account.autoTradeEnabled,
                            onCheckedChange = { onToggleAutoTrade() }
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
                                text = "24/7 Always-On Background Engine",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBackgroundServiceRunning) serviceStatusText.ifBlank { "Running 24/7" } else "Tap switch to run when app is minimized",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (alwaysOnServiceEnabled) EmeraldGreen else HoneyAmber
                            )
                        }
                        Switch(
                            checked = alwaysOnServiceEnabled,
                            onCheckedChange = { onToggleAlwaysOnService() }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, SeafoamCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("hifo_wash_guard_status_card"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto Crypto → Stock Rotation (xStocks & Alpaca)",
                                style = MaterialTheme.typography.bodySmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Pure Alpha Edge • 10% Free-USD Reserve • 5m Adaptive Cooldown",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                        Switch(
                            checked = autoCryptoToStockRotationEnabled,
                            onCheckedChange = { onToggleAutoCryptoToStockRotation() },
                            modifier = Modifier.testTag("toggle_crypto_to_stock_rotation")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    DeskActionButton(
                        label = if (isAiBusy) "RUNNING AI PORTFOLIO SCAN..." else "RUN FULL PORTFOLIO AI CYCLE NOW",
                        bgColor = IndigoPrimary,
                        onClick = onRunPortfolioAiCycle,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "SIMPLE AI OUTLOOKS BY ASSET (${positions.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (positions.isEmpty()) {
                        Text(
                            text = "Track stocks or crypto on the Trade tab to see live AI signals.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    } else {
                        for (pos in positions.take(12)) {
                            val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                            val actColor = when (pos.aiAction.uppercase()) {
                                "BUY" -> EmeraldGreen
                                "SELL" -> CoralRed
                                "HOLD" -> HoneyAmber
                                else -> SlateTextSecondary
                            }
                            val plainLabel = SimpleAiOutlookHelper.plainActionLabel(pos.aiAction)
                            val simpleLine = SimpleAiOutlookHelper.simplifyRawAiText(
                                rawText = pos.aiPlan,
                                action = pos.aiAction,
                                symbol = pos.symbol,
                                rewardPct = pos.aiRewardPct,
                                riskPct = pos.aiRiskPct
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OceanBgInput)
                                    .clickable { onOpenStockDetail(pos.symbol) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${pos.symbol} • ${FormatUtils.formatPriceUsd(px)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = simpleLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        maxLines = 2
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "$plainLabel (${(pos.aiConfidence * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = actColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (pos.quantity > 0.0) {
                                        Text(
                                            text = FormatUtils.formatCurrency(pos.quantity * px, displayCurrency, fxRates),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SeafoamCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotMiniTile(
    name: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(
                1.dp,
                if (active) EmeraldGreen.copy(alpha = 0.65f) else OceanBorderSubtle,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 6.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = SnowTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = if (active) "RUNNING" else "PAUSED",
            style = MaterialTheme.typography.labelSmall,
            color = if (active) EmeraldGreen else HoneyAmber,
            fontWeight = FontWeight.Bold
        )
    }
}
