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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import com.example.data.AiBotWatchlistItem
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.BotAccountLedger
import com.example.data.BotAggressionLevel
import com.example.data.BotFundingSource
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastSignal
import com.example.data.CryptoHoldMode
import com.example.data.DividendReinvestmentPlan
import com.example.data.EquityPoint
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
import com.example.data.AiTradingAssistantKnowledgeBase
import com.example.data.SimpleAiOutlookHelper
import com.example.data.TradingQaItem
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
    lastWeeklyVaultAssessEpochSec: Long = 0L,
    onRunWeeklyVaultAssessmentNow: () -> Unit = {},
    onApplyWeeklyVaultReinvestPlan: () -> Unit = {},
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
    onExecuteDividendReinvestmentPlan: (DividendReinvestmentPlan) -> Unit = {}
) {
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

        val unifiedCashUsd = BotAccountLedger.totalTradableUsdIncludingBots(account)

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
                        lastWeeklyVaultAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                        onRunWeeklyVaultAssessmentNow = onRunWeeklyVaultAssessmentNow,
                        onApplyWeeklyVaultReinvestPlan = onApplyWeeklyVaultReinvestPlan,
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
                        onSaveKrakenCredentials = onSaveKrakenCredentials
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
                        onExecuteDividendReinvestmentPlan = onExecuteDividendReinvestmentPlan
                    )
                }
            }
        }
    }
}

@Composable
private fun PrometheusAiBotWatchlistSubTab(
    aiBotWatchlist: List<AiBotWatchlistItem>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)?,
    onRunScreenerAutoInvest: () -> Unit,
    onRefreshLivePull: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("prometheus_ai_watchlist_subtab_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PrometheusAiBotWatchlistTableCard(
                aiBotWatchlist = aiBotWatchlist,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onOpenStockDetail = onOpenStockDetail,
                onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist,
                onRunScreenerAutoInvest = onRunScreenerAutoInvest,
                onRefreshLivePull = onRefreshLivePull,
                maxRows = 25,
                showActionHeader = true
            )
        }
    }
}

@Composable
fun PrometheusAiBotWatchlistTableCard(
    aiBotWatchlist: List<AiBotWatchlistItem>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)?,
    onRunScreenerAutoInvest: (() -> Unit)? = null,
    onRefreshLivePull: (() -> Unit)? = null,
    maxRows: Int = 12,
    showActionHeader: Boolean = false
) {
    var filterTab by remember { mutableStateOf("ALL") }
    val cryptoCount = remember(aiBotWatchlist) {
        aiBotWatchlist.count { it.category.equals("CRYPTO", ignoreCase = true) }
    }
    val stockCount = remember(aiBotWatchlist) {
        aiBotWatchlist.size - cryptoCount
    }
    val filteredItems = remember(aiBotWatchlist, filterTab) {
        when (filterTab) {
            "CRYPTO" -> aiBotWatchlist.filter { it.category.equals("CRYPTO", ignoreCase = true) }
            "STOCKS" -> aiBotWatchlist.filter { !it.category.equals("CRYPTO", ignoreCase = true) }
            else -> aiBotWatchlist
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                SeafoamCyan.copy(alpha = 0.7f),
                RoundedCornerShape(16.dp)
            )
            .testTag("ai_bot_watchlist_card")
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
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = "Prometheus & AI Bot Watchlist",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "PROMETHEUS & AI BOT WATCHLIST",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Mainstream AI Discovery Table • Auto-updates every 30s",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(IndigoPrimary.copy(alpha = 0.3f))
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${aiBotWatchlist.size} TOP PICKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Mainstream Category Filter Bar (All / Crypto / Stocks & ETFs)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    Triple("ALL", "All (${aiBotWatchlist.size})", SeafoamCyan),
                    Triple("CRYPTO", "Crypto ($cryptoCount)", EmeraldGreen),
                    Triple("STOCKS", "Stocks ($stockCount)", HoneyAmber)
                )
                tabs.forEach { (key, label, accent) ->
                    val isSel = filterTab == key
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) accent.copy(alpha = 0.25f) else OceanBgInput)
                            .border(
                                1.dp,
                                if (isSel) accent else OceanBorderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { filterTab = key }
                            .padding(vertical = 6.dp)
                            .testTag("ai_watchlist_filter_${key.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSel) SnowTextPrimary else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (showActionHeader && (onRunScreenerAutoInvest != null || onRefreshLivePull != null)) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRunScreenerAutoInvest != null) {
                        DeskActionButton(
                            label = "AUTO-INVEST TOP PICKS",
                            bgColor = EmeraldGreen,
                            textColor = Color(0xFF04141C),
                            onClick = onRunScreenerAutoInvest,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("ai_watchlist_auto_invest_btn")
                        )
                    }
                    if (onRefreshLivePull != null) {
                        DeskActionButton(
                            label = "REFRESH 30S FEED",
                            bgColor = IndigoPrimary,
                            onClick = onRefreshLivePull,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_watchlist_refresh_btn")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Prometheus, Crypto Bot & Deep Learning Agent are scanning live 30-second feeds. High-conviction opportunities will populate this table automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            } else {
                // Mainstream Financial Table Container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    // Mainstream Table Column Headers
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(OceanBgCardAlt)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ASSET / BOT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "PRICE / 24H",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.05f)
                        )
                        Text(
                            text = "AI RATING / TARGET",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.15f)
                        )
                        Text(
                            text = "TRADE",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.width(64.dp)
                        )
                    }

                    filteredItems.take(maxRows).forEachIndexed { idx, item ->
                        val isCrypto = item.category.equals("CRYPTO", ignoreCase = true)
                        val funding = if (isCrypto) BotFundingSource.CRYPTO_BOT else BotFundingSource.EXPERT_BOT
                        val isPos = item.change24hPct >= 0.0
                        val rowBg = if (idx % 2 == 0) OceanBgInput else OceanBgCardAlt.copy(alpha = 0.65f)
                        val ratingLabel = when {
                            item.potentialPct >= 18 -> "STRONG BUY"
                            item.potentialPct >= 10 -> "HIGH UPSIDE"
                            else -> "ACCUMULATE"
                        }
                        val ratingColor = when {
                            item.potentialPct >= 18 -> EmeraldGreen
                            item.potentialPct >= 10 -> SeafoamCyan
                            else -> HoneyAmber
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .clickable { onOpenStockDetail(item.symbol) }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                                .testTag("ai_watchlist_table_row_${item.symbol}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Column 1: Asset Logo + Ticker + Name + Bot Badge
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1.25f)
                                ) {
                                    AssetLogoIcon(symbol = item.symbol, size = 28.dp)
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = item.symbol,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        if (isCrypto) EmeraldGreen.copy(alpha = 0.2f)
                                                        else HoneyAmber.copy(alpha = 0.2f)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = if (isCrypto) "CRYPTO" else "STOCK",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isCrypto) EmeraldGreen else HoneyAmber,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.addedByBot,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SeafoamCyan,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Column 2: Last Price + Mainstream 24h % Pill
                                Column(
                                    modifier = Modifier.weight(1.05f),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = FormatUtils.formatCurrency(item.priceUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (isPos) EmeraldGreen.copy(alpha = 0.22f)
                                                else CoralRed.copy(alpha = 0.22f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${if (isPos) "+" else ""}${"%.2f".format(item.change24hPct)}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPos) EmeraldGreen else CoralRed,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }

                                // Column 3: Mainstream AI Rating + Upside Target
                                Column(
                                    modifier = Modifier.weight(1.15f),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = ratingLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ratingColor,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Target +${item.potentialPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Score ${item.shortTermScorePct}/100",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }

                                // Column 4: Mainstream One-Tap Buy Action
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldGreen)
                                        .clickable {
                                            onFractionalBuyFromWatchlist?.invoke(item.symbol, 25.0, funding)
                                        }
                                        .padding(vertical = 7.dp)
                                        .testTag("ai_watchlist_buy_${item.symbol}")
                                ) {
                                    Text(
                                        text = "BUY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF04141C),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentInvestmentsPortfolioSubTab(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onSetCustomAiBotStartingBalance: ((Double) -> Unit)? = null,
    isResettingPortfolio: Boolean = false,
    onExecuteDividendReinvestmentPlan: (DividendReinvestmentPlan) -> Unit = {}
) {
    var customFreshStartInput by remember { mutableStateOf("") }
    var customFreshStartError by remember { mutableStateOf<String?>(null) }
    val activeHoldings = remember(positions) {
        positions.filter { it.quantity > 0.0 }
    }
    var filterMode by remember { mutableStateOf("ALL") }
    val filteredHoldings = remember(activeHoldings, filterMode) {
        when (filterMode) {
            "AI_BOT" -> activeHoldings.filter { !it.isUserManualOnly }
            "PERSONAL" -> activeHoldings.filter { it.isUserManualOnly }
            "CRYPTO" -> activeHoldings.filter { MarketCatalog.isCryptoSymbol(it.symbol) }
            "STOCKS" -> activeHoldings.filter { !MarketCatalog.isCryptoSymbol(it.symbol) }
            else -> activeHoldings
        }
    }

    val totalInvestedUsd = remember(activeHoldings) {
        activeHoldings.sumOf { it.quantity * it.entryPriceUsd }
    }
    val totalMarketValUsd = remember(activeHoldings, quotesMap) {
        activeHoldings.sumOf { pos ->
            val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            pos.quantity * px
        }
    }
    val totalPnlUsd = totalMarketValUsd - totalInvestedUsd
    val totalPnlPct = if (totalInvestedUsd > 0.0) (totalPnlUsd / totalInvestedUsd) * 100.0 else 0.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bots_current_portfolio_tab"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CURRENT INVESTMENTS PORTFOLIO (${activeHoldings.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Unified Account shared by Crypto Bot, Deep Learning Agent & Manual Desk (Cash: ${FormatUtils.formatCurrency(account.cashUsd, displayCurrency, fxRates)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (totalPnlUsd >= 0.0) EmeraldGreen.copy(alpha = 0.2f) else CoralRed.copy(alpha = 0.2f))
                                .border(1.dp, if (totalPnlUsd >= 0.0) EmeraldGreen else CoralRed, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${FormatUtils.formatSignedCurrency(totalPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(totalPnlPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (totalPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("CURRENT VALUE", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(totalMarketValUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("COST BASIS", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(totalInvestedUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.titleMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("WALLET CASH", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(
                                    account.cashUsd,
                                    displayCurrency,
                                    fxRates
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (onSetCustomAiBotStartingBalance != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FRESH START — RESET PORTFOLIO & WALLET",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                            if (isResettingPortfolio) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = SeafoamCyan
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "RESETTING...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Clears all holdings, trades, charts, limit orders & bot P/L instantly:",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val presetRows = listOf(
                            listOf(0.0, 25.0, 50.0, 100.0),
                            listOf(250.0, 500.0, 1000.0)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            presetRows.forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPresets.forEach { preset ->
                                        val isSelected = kotlin.math.abs(account.cashUsd - preset) < 0.01 && activeHoldings.isEmpty()
                                        val isZero = preset == 0.0
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    when {
                                                        isSelected -> EmeraldGreen
                                                        isZero -> CoralRed.copy(alpha = 0.22f)
                                                        else -> OceanBgInput
                                                    }
                                                )
                                                .border(
                                                    1.dp,
                                                    when {
                                                        isSelected -> EmeraldGreen
                                                        isZero -> CoralRed
                                                        else -> OceanBorderSubtle
                                                    },
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable(enabled = !isResettingPortfolio) {
                                                    customFreshStartError = null
                                                    onSetCustomAiBotStartingBalance(preset)
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                                .testTag("combined_portfolio_fresh_start_${preset.toInt()}_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isZero) "$0 WIPE" else "$${preset.toInt()}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when {
                                                    isSelected -> Color(0xFF04141C)
                                                    isZero -> CoralRed
                                                    else -> SnowTextPrimary
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customFreshStartInput,
                                onValueChange = {
                                    customFreshStartInput = it.filter { ch -> ch.isDigit() || ch == '.' }
                                    customFreshStartError = null
                                },
                                label = { Text("Custom USD") },
                                placeholder = { Text("e.g. 2500") },
                                singleLine = true,
                                enabled = !isResettingPortfolio,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("combined_portfolio_custom_fresh_start_input")
                            )
                            Button(
                                onClick = {
                                    val parsed = customFreshStartInput.trim().toDoubleOrNull()
                                    if (parsed == null || parsed < 0.0 || parsed > 10_000_000.0) {
                                        customFreshStartError = "Enter a valid amount between 0 and 10,000,000."
                                    } else {
                                        customFreshStartError = null
                                        customFreshStartInput = ""
                                        onSetCustomAiBotStartingBalance(parsed)
                                    }
                                },
                                enabled = !isResettingPortfolio && customFreshStartInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SeafoamCyan,
                                    contentColor = Color(0xFF04141C)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("combined_portfolio_custom_fresh_start_btn")
                            ) {
                                Text(
                                    text = "RESET & SET",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (customFreshStartError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = customFreshStartError.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralRed
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "ALL" to "ALL (${activeHoldings.size})",
                            "AI_BOT" to "AI BOT (${activeHoldings.count { !it.isUserManualOnly }})",
                            "PERSONAL" to "PERSONAL (${activeHoldings.count { it.isUserManualOnly }})",
                            "CRYPTO" to "CRYPTO",
                            "STOCKS" to "STOCKS"
                        ).forEach { (key, label) ->
                            val selected = filterMode == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) IndigoPrimary else OceanBgInput)
                                    .clickable { filterMode = key }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dividend Yield & Payout Schedule Calculator (Stocks & ETFs)
        item(key = "dividend_yield_payout_calculator") {
            DividendCalculatorCard(
                positions = positions,
                quotesMap = quotesMap,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onOpenStockDetail = onOpenStockDetail,
                availableCashUsd = account.cashUsd,
                onExecuteReinvestmentPlan = onExecuteDividendReinvestmentPlan
            )
        }

        if (filteredHoldings.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "No active investments match the current filter. When you or your AI bots open positions, they appear here with live P&L.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            for (pos in filteredHoldings) {
                item(key = "bot_port_${pos.symbol}") {
                    val livePx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                    val mktVal = pos.quantity * livePx
                    val cost = pos.quantity * pos.entryPriceUsd
                    val pnlUsd = mktVal - cost
                    val pnlPct = if (pos.entryPriceUsd > 0.0) ((livePx - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0 else 0.0
                    val isCrypto = MarketCatalog.isCryptoSymbol(pos.symbol)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (pnlUsd >= 0.0) EmeraldGreen.copy(alpha = 0.45f) else CoralRed.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onOpenStockDetail(pos.symbol) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pos.symbol,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (pos.isUserManualOnly) HoneyAmber.copy(alpha = 0.2f) else IndigoPrimary.copy(alpha = 0.25f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (pos.isUserManualOnly) "PERSONAL" else "AI BOT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pos.isUserManualOnly) HoneyAmber else SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(OceanBgInput)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isCrypto) "CRYPTO" else "STOCK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${"%.4f".format(pos.quantity)} units @ avg ${FormatUtils.formatCurrency(pos.entryPriceUsd, displayCurrency, fxRates)} • Now ${FormatUtils.formatCurrency(livePx, displayCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FormatUtils.formatCurrency(mktVal, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${FormatUtils.formatSignedCurrency(pnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(pnlPct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioAutoAiOverviewSection(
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
    lastWeeklyVaultAssessEpochSec: Long = 0L,
    onRunWeeklyVaultAssessmentNow: () -> Unit = {},
    onApplyWeeklyVaultReinvestPlan: () -> Unit = {},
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
    onSaveKrakenCredentials: ((String, String) -> Boolean)? = null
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
            // Reverting to Paper requires no Kraken keys or paper-wipe confirmation
            executeLiveToggleForTarget(target)
            return
        }
        val hasKeysNow = krakenCredentialsConfigured || com.example.data.KrakenExchangeClient.isCredentialsConfigured()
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
                            com.example.data.KrakenExchangeClient.saveManualCredentials(context, k, s)
                            com.example.data.KrakenExchangeClient.isCredentialsConfigured()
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
        // Direct Entry to PORTFOLIO (Sole Wallet Control & Reset Portfolio UI under AI Control)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, EmeraldGreen, RoundedCornerShape(16.dp))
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

        // Easy Pre-Assessment & Full AI Trader Control Card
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

        // Unified Simple AI Outlooks Card (Portfolio AI + Crypto AI + Stocks/Experts AI)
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

        // Prometheus & Autonomous AI Bots Watchlist (Mainstream Table)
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

        // Real Money Live Trading Licenses Command Card
        item {
            val masterLive = account.masterLiveRealMoney || (account.cryptoBotLiveRealMoney && account.expertBotLiveRealMoney)
            val cryptoLive = account.cryptoBotLiveRealMoney || account.masterLiveRealMoney
            val expertLive = account.expertBotLiveRealMoney || account.masterLiveRealMoney
            val keysReady = krakenCredentialsConfigured || com.example.data.KrakenExchangeClient.isCredentialsConfigured()

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = if (masterLive || cryptoLive || expertLive) EmeraldGreen.copy(alpha = 0.85f) else SeafoamCyan.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp)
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

                    // Separate toggle buttons for each bot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Button 1: Crypto Bot Live License
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (cryptoLive) Color(0xFF07291A) else OceanBgInput)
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
                                            .background(if (cryptoLive) EmeraldGreen else Color(0xFF233547))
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

                        // Button 2: Expert Bot Live License
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (expertLive) Color(0xFF07291A) else OceanBgInput)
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
                                            .background(if (expertLive) EmeraldGreen else Color(0xFF233547))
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

                    // Button 3: Master Button for Both Bots (single unified click target; Switch is non-overlapping)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (masterLive) Color(0xFF13361E) else Color(0xFF131D2A))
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

        // Crypto vs. Stocks Gains & Losses & Segregated Wallets Card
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
                onSetCustomAiBotStartingBalance = null
            )
        }

        // 24-Hour Auto Deep Learning Telemetry Feed & Auto-Tuning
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

        // Grouped Bot Status Matrix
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

                    // Quick 3-bot status summary row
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

        // Latest Per-Asset AI Signals Snapshot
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

