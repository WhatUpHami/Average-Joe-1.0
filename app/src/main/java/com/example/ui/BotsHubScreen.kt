package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.AiBotWatchlistItem
import com.example.data.AlpacaAccountSnapshot
import com.example.data.BotAccountLedger
import com.example.data.BotAggressionLevel
import com.example.data.BotFundingSource
import com.example.data.CapitalModeSplits
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastSignal
import com.example.data.CryptoHoldMode
import com.example.data.EquityPoint
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.GrowthHorizonOption
import com.example.data.KrakenExchangeClient
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.NotificationPreferences
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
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

enum class BotsHubSubTab(val label: String) {
    CRYPTO_BOT("CRYPTO BOT"),
    EXPERTS_BOT("DL AGENT"),
    PORTFOLIO_AI("24/7 AUTO-AI"),
    AI_WATCHLIST("AI WATCHLIST"),
    CURRENT_PORTFOLIO("PORTFOLIO")
}

@Composable
fun BotsHubScreen(
    selectedSubTab: BotsHubSubTab,
    onSelectSubTab: (BotsHubSubTab) -> Unit,
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint> = emptyList(),
    totalEquityUsd: Double = 0.0,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    assetTotals: AccountAssetTotals,
    isAiBusy: Boolean,
    alwaysOnServiceEnabled: Boolean,
    isBackgroundServiceRunning: Boolean,
    serviceStatusText: String,
    // Crypto Fast Bot props
    cryptoBotConfig: CryptoFastBotConfig,
    cryptoSignals: List<CryptoFastSignal>,
    cryptoBotLogs: List<String>,
    cryptoNextTickSec: Int,
    krakenLiveMode: Boolean,
    cryptoBotPnlSummary: LiveBotPnlSummary,
    onToggleCryptoBotEnabled: () -> Unit,
    onSelectCryptoCadenceSec: (Int) -> Unit,
    onSelectCryptoStrategy: (CryptoBotStrategy) -> Unit,
    onSelectCryptoAggression: (BotAggressionLevel) -> Unit,
    onApplyCryptoBotPreset: (CryptoBotPreset) -> Unit,
    onSelectCryptoOrderSizeUsd: (Double) -> Unit,
    onSelectCryptoTargets: (tpPct: Double, trailPct: Double) -> Unit,
    onToggleCryptoPair: (String) -> Unit,
    onRunCryptoBotNow: () -> Unit,
    onQuickBuyCrypto: (String, Double) -> Unit,
    onQuickSellAllCrypto: (String) -> Unit,
    onFlattenAllCrypto: () -> Unit,
    onOpenExchangeCrypto: () -> Unit,
    // Experts Profit-First Bot props
    activeInvestorId: String,
    profitBotEnabled: Boolean,
    profitBotUnconstrained: Boolean,
    profitBotAggression: BotAggressionLevel,
    profitBotMode: ExpertBotMode,
    profitBotReport: ProfitBotReport?,
    profitBotLogs: List<String>,
    livePnlSummary: LivePnlSummary,
    expertBotPnlSummary: LiveBotPnlSummary,
    onSelectInvestor: (String) -> Unit,
    onToggleProfitBot: () -> Unit,
    onToggleProfitUnconstrained: () -> Unit,
    onSelectProfitAggression: (BotAggressionLevel) -> Unit,
    onSelectProfitMode: (ExpertBotMode) -> Unit,
    onApplyExpertPreset: (ExpertBotPreset) -> Unit,
    onClonePortfolio: (String, Double) -> Unit,
    onRunProfitBotNow: (String) -> Unit,
    // Global Auto-AI & shared callbacks
    onToggleAutoTrade: () -> Unit,
    onToggleAlwaysOnService: () -> Unit,
    onRunPortfolioAiCycle: () -> Unit,
    onRefreshLivePull: () -> Unit,
    onOpenStockDetail: (String) -> Unit,
    cryptoGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.ULTRA_SHORT_SCALP,
    onSelectCryptoGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
    expertGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.SECULAR_AI_GROWTH,
    onSelectExpertGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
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
    onRunScreenerAutoInvest: () -> Unit = {},
    onToggleAiAssessment: () -> Unit = {},
    onSetCustomAiBotStartingBalance: ((Double) -> Unit)? = null,
    onSelectCryptoHoldMode: (CryptoHoldMode) -> Unit = {},
    isResettingPortfolio: Boolean = false,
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
    capitalSplits: CapitalModeSplits? = null,
    autoCryptoToStockRotationEnabled: Boolean = true,
    onToggleAutoCryptoToStockRotation: () -> Unit = {}
) {
    val resolvedSplits = remember(
        account,
        positions,
        quotesMap,
        krakenLiveMode,
        alpacaLiveEndpointEnabled,
        alpacaAccountSnapshot,
        capitalSplits
    ) {
        capitalSplits ?: BotAccountLedger.computeCapitalModeSplits(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            krakenLiveMode = krakenLiveMode,
            liveKrakenSnapshot = if (krakenLiveMode) KrakenExchangeClient.wsLiveBalanceFlow.value else null,
            alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
            alpacaSnapshot = alpacaAccountSnapshot
        )
    }
    if (selectedSubTab != BotsHubSubTab.CRYPTO_BOT) {
        BackHandler {
            onSelectSubTab(BotsHubSubTab.CRYPTO_BOT)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Grouped Bots Top Segmented Selector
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
            for (tab in BotsHubSubTab.entries) {
                val selected = selectedSubTab == tab
                val isActiveBot = when (tab) {
                    BotsHubSubTab.CRYPTO_BOT -> cryptoBotConfig.enabled
                    BotsHubSubTab.EXPERTS_BOT -> profitBotEnabled
                    BotsHubSubTab.PORTFOLIO_AI -> account.autoTradeEnabled
                    BotsHubSubTab.AI_WATCHLIST -> aiBotWatchlist.isNotEmpty()
                    BotsHubSubTab.CURRENT_PORTFOLIO -> positions.any { it.quantity > 0.0 }
                }
                val icon = when (tab) {
                    BotsHubSubTab.CRYPTO_BOT -> Icons.Filled.CurrencyBitcoin
                    BotsHubSubTab.EXPERTS_BOT -> Icons.Filled.Groups
                    BotsHubSubTab.PORTFOLIO_AI -> Icons.Filled.AutoAwesome
                    BotsHubSubTab.AI_WATCHLIST -> Icons.Filled.Visibility
                    BotsHubSubTab.CURRENT_PORTFOLIO -> Icons.Filled.AccountBalanceWallet
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) IndigoPrimary else OceanBgCard)
                        .clickable { onSelectSubTab(tab) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("bots_hub_subtab_${tab.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) SeafoamCyan else if (isActiveBot) EmeraldGreen else SlateTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Individual Bot Controls & AI Assessment Quick Shut-Off Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 1. Crypto Bot Shut-off
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (cryptoBotConfig.enabled) EmeraldGreen.copy(alpha = 0.18f) else OceanBgCardAlt)
                    .border(1.dp, if (cryptoBotConfig.enabled) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onToggleCryptoBotEnabled() }
                    .padding(vertical = 5.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🪙 CRYPTO",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (cryptoBotConfig.enabled) "ACTIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cryptoBotConfig.enabled) EmeraldGreen else CoralRed,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 2. Deep Learning Agent Shut-off
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (profitBotEnabled) EmeraldGreen.copy(alpha = 0.18f) else OceanBgCardAlt)
                    .border(1.dp, if (profitBotEnabled) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onToggleProfitBot() }
                    .padding(vertical = 5.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🧠 DL AGENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (profitBotEnabled) "ACTIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profitBotEnabled) EmeraldGreen else CoralRed,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 3. Prometheus AI Shut-off
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (account.autoTradeEnabled) EmeraldGreen.copy(alpha = 0.18f) else OceanBgCardAlt)
                    .border(1.dp, if (account.autoTradeEnabled) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onToggleAutoTrade() }
                    .padding(vertical = 5.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🤖 24/7 AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (account.autoTradeEnabled) "ACTIVE" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (account.autoTradeEnabled) EmeraldGreen else CoralRed,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 4. AI Pre-Assessment Switch (Separate from Full Control)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (account.aiAssessmentEnabled) HoneyAmber.copy(alpha = 0.18f) else OceanBgCardAlt)
                    .border(1.dp, if (account.aiAssessmentEnabled) HoneyAmber else OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onToggleAiAssessment() }
                    .padding(vertical = 5.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "🔍 ASSESS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = if (account.aiAssessmentEnabled) "ON" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (account.aiAssessmentEnabled) HoneyAmber else SlateTextSecondary,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedSubTab) {
                BotsHubSubTab.CRYPTO_BOT -> {
                    CryptoFastBotScreen(
                        config = cryptoBotConfig,
                        signals = cryptoSignals,
                        positions = positions,
                        quotesMap = quotesMap,
                        logs = cryptoBotLogs,
                        nextTickSec = cryptoNextTickSec,
                        krakenLiveMode = krakenLiveMode,
                        availableCashUsd = account.cashUsd,
                        cryptoBotPnlSummary = cryptoBotPnlSummary,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        onToggleBotEnabled = onToggleCryptoBotEnabled,
                        onSelectCadenceSec = onSelectCryptoCadenceSec,
                        onSelectStrategy = onSelectCryptoStrategy,
                        onSelectAggression = onSelectCryptoAggression,
                        onApplyBotPreset = onApplyCryptoBotPreset,
                        onSelectOrderSizeUsd = onSelectCryptoOrderSizeUsd,
                        onSelectTargets = onSelectCryptoTargets,
                        onTogglePair = onToggleCryptoPair,
                        onRunBotNow = onRunCryptoBotNow,
                        onRefreshLivePull = onRefreshLivePull,
                        onQuickBuyCrypto = onQuickBuyCrypto,
                        onQuickSellAllCrypto = onQuickSellAllCrypto,
                        onFlattenAllCrypto = onFlattenAllCrypto,
                        onOpenCoinWindow = onOpenStockDetail,
                        assetTotals = assetTotals,
                        onOpenExchangeCrypto = onOpenExchangeCrypto,
                        cryptoGrowthHorizon = cryptoGrowthHorizon,
                        onSelectCryptoGrowthHorizon = onSelectCryptoGrowthHorizon,
                        onSelectHoldMode = onSelectCryptoHoldMode
                    )
                }

                BotsHubSubTab.EXPERTS_BOT -> {
                    InvestorPortfoliosScreen(
                        activeInvestorId = activeInvestorId,
                        profitBotEnabled = profitBotEnabled,
                        profitBotUnconstrained = profitBotUnconstrained,
                        profitBotReport = profitBotReport,
                        profitBotLogs = profitBotLogs,
                        quotesMap = quotesMap,
                        pnlSummary = livePnlSummary,
                        expertBotPnlSummary = expertBotPnlSummary,
                        trades = trades,
                        equityHistory = equityHistory,
                        totalEquityUsd = totalEquityUsd,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        availableCashUsd = account.cashUsd,
                        onSelectInvestor = onSelectInvestor,
                        onToggleProfitBot = onToggleProfitBot,
                        onToggleUnconstrained = onToggleProfitUnconstrained,
                        onClonePortfolio = onClonePortfolio,
                        onRunProfitBotNow = onRunProfitBotNow,
                        onRefreshLivePull = onRefreshLivePull,
                        onOpenStockDetail = onOpenStockDetail,
                        profitBotAggression = profitBotAggression,
                        profitBotMode = profitBotMode,
                        onSelectProfitAggression = onSelectProfitAggression,
                        onSelectProfitMode = onSelectProfitMode,
                        onApplyExpertPreset = onApplyExpertPreset,
                        expertGrowthHorizon = expertGrowthHorizon,
                        onSelectExpertGrowthHorizon = onSelectExpertGrowthHorizon,
                        positions = positions
                    )
                }

                BotsHubSubTab.PORTFOLIO_AI -> {
                    PortfolioAutoAiOverviewSection(
                        account = account,
                        assetTotals = assetTotals,
                        positions = positions,
                        quotesMap = quotesMap,
                        trades = trades,
                        equityHistory = equityHistory,
                        cryptoSignals = cryptoSignals,
                        profitBotReport = profitBotReport,
                        cryptoEnabled = cryptoBotConfig.enabled,
                        profitBotEnabled = profitBotEnabled,
                        alwaysOnServiceEnabled = alwaysOnServiceEnabled,
                        isBackgroundServiceRunning = isBackgroundServiceRunning,
                        serviceStatusText = serviceStatusText,
                        isAiBusy = isAiBusy,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        cryptoBotPnlSummary = cryptoBotPnlSummary,
                        expertBotPnlSummary = expertBotPnlSummary,
                        onToggleAutoTrade = onToggleAutoTrade,
                        onToggleAlwaysOnService = onToggleAlwaysOnService,
                        onRunPortfolioAiCycle = onRunPortfolioAiCycle,
                        onSwitchToCryptoBot = { onSelectSubTab(BotsHubSubTab.CRYPTO_BOT) },
                        onSwitchToExpertsBot = { onSelectSubTab(BotsHubSubTab.EXPERTS_BOT) },
                        onSwitchToPortfolio = { onSelectSubTab(BotsHubSubTab.CURRENT_PORTFOLIO) },
                        onOpenStockDetail = onOpenStockDetail,
                        fullAiControlEnabled = fullAiControlEnabled,
                        onToggleFullAiControl = onToggleFullAiControl,
                        onRunPreAssessmentAndExecuteNow = onRunPreAssessmentAndExecuteNow,
                        onToggleCryptoBotLiveLicense = onToggleCryptoBotLiveLicense,
                        onToggleExpertBotLiveLicense = onToggleExpertBotLiveLicense,
                        onToggleMasterLiveTrading = onToggleMasterLiveTrading,
                        onTransferToBotWallet = onTransferToBotWallet,
                        onRebalanceBotWalletsEvenly = onRebalanceBotWalletsEvenly,
                        onApplyAccountUpdates = onApplyAccountUpdates,
                        aiBotWatchlist = aiBotWatchlist,
                        onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist,
                        isUpdatingLiveMode = isUpdatingLiveMode,
                        krakenCredentialsConfigured = krakenCredentialsConfigured,
                        onSaveKrakenCredentials = onSaveKrakenCredentials,
                        alpacaCredentialsConfigured = alpacaCredentialsConfigured,
                        alpacaAccountSnapshot = alpacaAccountSnapshot,
                        alpacaPaperRoutingEnabled = alpacaPaperRoutingEnabled,
                        alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
                        lastAlpacaSyncLabel = lastAlpacaSyncLabel,
                        onSyncAlpacaBalances = onSyncAlpacaBalances,
                        onToggleAlpacaPaperRouting = onToggleAlpacaPaperRouting,
                        onToggleAlpacaLiveEndpoint = onToggleAlpacaLiveEndpoint,
                        resolvedSplits = resolvedSplits,
                        autoCryptoToStockRotationEnabled = autoCryptoToStockRotationEnabled,
                        onToggleAutoCryptoToStockRotation = onToggleAutoCryptoToStockRotation
                    )
                }

                BotsHubSubTab.AI_WATCHLIST -> {
                    PrometheusAiBotWatchlistSubTab(
                        aiBotWatchlist = aiBotWatchlist,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        onOpenStockDetail = onOpenStockDetail,
                        onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist,
                        onRunScreenerAutoInvest = onRunScreenerAutoInvest,
                        onRefreshLivePull = onRefreshLivePull
                    )
                }

                BotsHubSubTab.CURRENT_PORTFOLIO -> {
                    CurrentInvestmentsPortfolioSubTab(
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        onOpenStockDetail = onOpenStockDetail,
                        onSetCustomAiBotStartingBalance = onSetCustomAiBotStartingBalance,
                        isResettingPortfolio = isResettingPortfolio,
                        resolvedSplits = resolvedSplits
                    )
                }
            }
        }
    }
}
