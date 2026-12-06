package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Visibility
import com.example.data.AiBotWatchlistItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.BotAccountLedger
import com.example.data.BotAggressionLevel
import com.example.data.BotFundingSource
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastSignal
import com.example.data.EquityPoint
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
import com.example.data.SimpleAiOutlookHelper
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
    EXPERTS_BOT("EXPERTS BOT"),
    PORTFOLIO_AI("24/7 AUTO-AI")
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
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)? = null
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
                }
                val icon = when (tab) {
                    BotsHubSubTab.CRYPTO_BOT -> Icons.Filled.CurrencyBitcoin
                    BotsHubSubTab.EXPERTS_BOT -> Icons.Filled.Groups
                    BotsHubSubTab.PORTFOLIO_AI -> Icons.Filled.AutoAwesome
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

        // Compact Crypto vs. Stocks Gains & Losses + Pre-Assessment Full AI Control Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(OceanBgInput)
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Crypto P/L ${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.1f".format(assetTotals.cryptoNetGainPct)}%) • Stocks P/L ${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.1f".format(assetTotals.stockNetGainPct)}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "30% Vault ${FormatUtils.formatCurrency(account.lockedGainsVaultUsd, displayCurrency, fxRates)} • Crypto Held ${FormatUtils.formatCurrency(assetTotals.cryptoTotalUsd, displayCurrency, fxRates)} • Stocks Held ${FormatUtils.formatCurrency(assetTotals.stockTotalUsd, displayCurrency, fxRates)} • Cash ${FormatUtils.formatCurrency(unifiedCashUsd, displayCurrency, fxRates)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (fullAiControlEnabled) EmeraldGreen.copy(alpha = 0.22f) else IndigoPrimary.copy(alpha = 0.30f),
                modifier = Modifier
                    .border(
                        1.dp,
                        if (fullAiControlEnabled) EmeraldGreen else SeafoamCyan,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        onRunPreAssessmentAndExecuteNow()
                    }
                    .testTag("bots_top_run_pre_assessment_btn")
            ) {
                Text(
                    text = if (fullAiControlEnabled) "AI CONTROL: ON\nRUN ASSESSMENT" else "AI CONTROL: OFF\nLET AI TAKE OVER",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (fullAiControlEnabled) EmeraldGreen else SeafoamCyan,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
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
                        availableCashUsd = unifiedCashUsd,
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
                        onSelectCryptoGrowthHorizon = onSelectCryptoGrowthHorizon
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
                        availableCashUsd = unifiedCashUsd,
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
                        onSelectExpertGrowthHorizon = onSelectExpertGrowthHorizon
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
                        onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist
                    )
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
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("portfolio_ai_bot_overview"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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

        // 30% Gains Vault & Weekly AI Reinvest-or-Save Assessment Card
        item {
            WeeklyGainsVaultAiAssessmentCard(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                trades = trades,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                lastWeeklyAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                onRunWeeklyVaultAssessmentNow = onRunWeeklyVaultAssessmentNow,
                onApplyWeeklyVaultReinvestPlan = onApplyWeeklyVaultReinvestPlan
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

        // Prometheus & Autonomous AI Bots Watchlist (Outside-Portfolio Fractional Alpha)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.5.dp,
                        SeafoamCyan.copy(alpha = 0.65f),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = "AI Bot Watchlist",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "PROMETHEUS & AI BOTS WATCHLIST",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Discovered fractional opportunities outside portfolio with high short/long gains",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IndigoPrimary.copy(alpha = 0.25f))
                                .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${aiBotWatchlist.size} DISCOVERED",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (aiBotWatchlist.isEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Prometheus, Crypto Bot & Expert Bot are analyzing outside markets. High-upside fractional candidates will appear here automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (item in aiBotWatchlist.take(8)) {
                                val isCrypto = item.category.equals("CRYPTO", ignoreCase = true)
                                val funding = if (isCrypto) BotFundingSource.CRYPTO_BOT else BotFundingSource.EXPERT_BOT
                                val isPos = item.change24hPct >= 0.0

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OceanBgInput)
                                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = item.symbol,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (isCrypto) Color(0xFF0D281E) else Color(0xFF28200D))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = item.addedByBot,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isCrypto) EmeraldGreen else HoneyAmber,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = FormatUtils.formatCurrency(item.priceUsd, displayCurrency, fxRates),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${if (isPos) "+" else ""}${"%.2f".format(item.change24hPct)}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isPos) EmeraldGreen else CoralRed,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        maxLines = 2
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Prometheus Potential: +${item.potentialPct}% | ST: ${item.shortTermScorePct} / LT: ${item.longTermScorePct}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HoneyAmber,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF0F3124))
                                                    .border(1.dp, EmeraldGreen.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                    .clickable { onFractionalBuyFromWatchlist?.invoke(item.symbol, 25.0, funding) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "+$25 Fract",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldGreen,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF132838))
                                                    .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                                    .clickable { onOpenStockDetail(item.symbol) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "L2 Depth",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SeafoamCyan,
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
            }
        }

        // Real Money Live Trading Licenses Command Card
        item {
            val masterLive = account.masterLiveRealMoney
            val cryptoLive = account.cryptoBotLiveRealMoney || masterLive
            val expertLive = account.expertBotLiveRealMoney || masterLive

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
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    text = if (masterLive)
                                        "MASTER LIVE ENGAGED • Both bots routing orders directly to Kraken"
                                    else
                                        "Independent real-money execution switches for Kraken REST API",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (masterLive) EmeraldGreen else SlateTextSecondary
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (cryptoLive) Color(0xFF07291A) else OceanBgInput)
                                .border(
                                    1.5.dp,
                                    if (cryptoLive) EmeraldGreen else OceanBorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onToggleCryptoBotLiveLicense?.invoke() }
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
                                    text = if (cryptoLive) "TAP TO REVERT TO PAPER" else "TAP TO GO LIVE",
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (expertLive) Color(0xFF07291A) else OceanBgInput)
                                .border(
                                    1.5.dp,
                                    if (expertLive) EmeraldGreen else OceanBorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onToggleExpertBotLiveLicense?.invoke() }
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
                                        text = "EXPERT BOT",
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
                                    text = if (expertLive) "Ray Dalio & Buffett LIVE on Kraken" else "Paper simulated trading",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expertLive) EmeraldGreen else SlateTextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (expertLive) "TAP TO REVERT TO PAPER" else "TAP TO GO LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expertLive) HoneyAmber else SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Button 3: Master Button for Both Bots
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (masterLive) Color(0xFF13361E) else Color(0xFF131D2A))
                            .border(
                                1.5.dp,
                                if (masterLive) EmeraldGreen else SeafoamCyan.copy(alpha = 0.7f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onToggleMasterLiveTrading?.invoke() }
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
                                        text = if (masterLive)
                                            "Crypto Bot & Expert Bot executing live real money fills on Kraken"
                                        else
                                            "Tap to simultaneously activate real money Kraken licenses for both bots",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = masterLive,
                                onCheckedChange = { onToggleMasterLiveTrading?.invoke() }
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
                onRebalanceEvenly = onRebalanceBotWalletsEvenly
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
                            name = "EXPERTS BOT",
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

