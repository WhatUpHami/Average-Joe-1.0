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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onToggleJointBotAccount: () -> Unit = {},
    onTransferBotFunds: (target: String, amountUsd: Double) -> Unit = { _, _ -> }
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

        // Compact Separate Incomes + Separate/Joint Account Quick Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(OceanBgInput)
                .border(
                    1.dp,
                    if (account.jointBotAccountEnabled) HoneyAmber.copy(alpha = 0.65f) else OceanBorderSubtle,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Crypto Inc ${FormatUtils.formatSignedCurrency(account.cryptoBotIncomeUsd, displayCurrency, fxRates)} • Expert Inc ${FormatUtils.formatSignedCurrency(account.expertBotIncomeUsd, displayCurrency, fxRates)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (account.jointBotAccountEnabled) {
                        "JOINT POOL ${FormatUtils.formatCurrency(account.jointBotCashUsd, displayCurrency, fxRates)} • Shield >80% active"
                    } else {
                        "SEPARATE POOLS: Crypto ${FormatUtils.formatCurrency(account.cryptoBotCashUsd, displayCurrency, fxRates)} • Expert ${FormatUtils.formatCurrency(account.expertBotCashUsd, displayCurrency, fxRates)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (account.jointBotAccountEnabled) HoneyAmber else SeafoamCyan
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (account.jointBotAccountEnabled) HoneyAmber.copy(alpha = 0.22f) else IndigoPrimary.copy(alpha = 0.35f))
                    .border(
                        1.dp,
                        if (account.jointBotAccountEnabled) HoneyAmber else SeafoamCyan,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onToggleJointBotAccount() }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("bots_hub_joint_toggle_pill")
            ) {
                Text(
                    text = if (account.jointBotAccountEnabled) "JOINT ON" else "SEPARATE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (account.jointBotAccountEnabled) HoneyAmber else SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val cryptoPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.CRYPTO_BOT).activePoolUsd
        val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd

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
                        availableCashUsd = cryptoPoolUsd,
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
                        availableCashUsd = expertPoolUsd,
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
                        positions = positions,
                        quotesMap = quotesMap,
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
                        onToggleJointBotAccount = onToggleJointBotAccount,
                        onTransferBotFunds = onTransferBotFunds,
                        onToggleAutoTrade = onToggleAutoTrade,
                        onToggleAlwaysOnService = onToggleAlwaysOnService,
                        onRunPortfolioAiCycle = onRunPortfolioAiCycle,
                        onSwitchToCryptoBot = { onSelectSubTab(BotsHubSubTab.CRYPTO_BOT) },
                        onSwitchToExpertsBot = { onSelectSubTab(BotsHubSubTab.EXPERTS_BOT) },
                        onOpenStockDetail = onOpenStockDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioAutoAiOverviewSection(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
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
    onToggleJointBotAccount: () -> Unit,
    onTransferBotFunds: (target: String, amountUsd: Double) -> Unit,
    onToggleAutoTrade: () -> Unit,
    onToggleAlwaysOnService: () -> Unit,
    onRunPortfolioAiCycle: () -> Unit,
    onSwitchToCryptoBot: () -> Unit,
    onSwitchToExpertsBot: () -> Unit,
    onOpenStockDetail: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("portfolio_ai_bot_overview"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Plain English AI Advisory Card
        item {
            PlainEnglishAiAdvisoryCard(
                account = account,
                positions = positions,
                quotesMap = quotesMap
            )
        }

        // Dedicated Bot Accounts, Separate Incomes & >80% Crypto-to-Stock Shield Card
        item {
            BotAccountsLedgerCard(
                account = account,
                cryptoBotPnlSummary = cryptoBotPnlSummary,
                expertBotPnlSummary = expertBotPnlSummary,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onToggleJointBotAccount = onToggleJointBotAccount,
                onTransferBotFunds = onTransferBotFunds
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
                        text = "LATEST AI SIGNALS BY ASSET (${positions.size})",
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
                                "HOLD" -> IndigoPrimary
                                else -> SlateTextSecondary
                            }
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
                                        text = pos.aiPlan,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        maxLines = 1
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${pos.aiAction} ${(pos.aiConfidence * 100).toInt()}%",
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

@Composable
private fun PlainEnglishAiAdvisoryCard(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>
) {
    val totalEquity = account.cashUsd + positions.sumOf { p ->
        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
        p.quantity * px
    }
    val profitLoss = totalEquity - account.startingBalanceUsd
    val isProfitable = profitLoss >= 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, if (isProfitable) EmeraldGreen.copy(alpha = 0.7f) else HoneyAmber.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .testTag("plain_english_ai_advisory_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "AI Assistant",
                    tint = if (isProfitable) EmeraldGreen else HoneyAmber,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🤖 YOUR AI TRADING ASSISTANT (PLAIN ENGLISH)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Everything explained simply—no trading terms needed!",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgInput,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (isProfitable) {
                            "✨ Great news! Your portfolio is performing well with an overall profit of +$${"%.2f".format(profitLoss)}. The AI automated assistant is actively protecting your gains using automatic stop-signs and buying high-potential assets every 30 minutes."
                        } else {
                            "🛡️ Your AI assistant is actively managing risk. Even during market dips, your portfolio is protected by built-in loss limits and safe cash reserves so you never risk more than planned."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "What our simple trading terms mean for you:",
                        style = MaterialTheme.typography.labelMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Automatic Stop-Sign (Trailing Stop): Locks in your profits as prices go up and protects your money if prices drop.\n• Smart Spreading (Diversification): Spreads your money across top technology companies and crypto so you're never relying on just one investment.\n• 30-Minute Check-ins: Your portfolio is automatically scanned and optimized every 30 minutes (or instantly if your account balance swings by 20%!).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
    }
}
