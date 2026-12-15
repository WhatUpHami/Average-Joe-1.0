package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.FormatUtils
import com.example.data.KrakenExchangeClient
import com.example.data.SupportedCurrency
import com.example.ui.ActionToastOverlayCard
import com.example.ui.BotsHubScreen
import com.example.ui.BotsHubSubTab
import com.example.ui.BubblePillChip
import com.example.ui.BuyOrderPopupDialog
import com.example.ui.CriticalApiErrorPopupDialog
import com.example.ui.DeepOceanBubblesCanvas
import com.example.ui.DeskActionButton
import com.example.ui.DiscoverAndNewsScreen
import com.example.ui.ExchangeToCryptoModalDialog
import com.example.ui.InvestAndPerformanceScreen
import com.example.ui.NotificationSettingsDialog
import com.example.ui.PrometheusBotHubScreen
import com.example.ui.PrometheusCheckInAndDiversifySheet
import com.example.ui.PrometheusMoodBubbleBanner
import com.example.ui.StockDetailWindowDialog
import com.example.ui.SystemAndWalletScreen
import com.example.ui.SystemNoticePopupDialog
import com.example.ui.TradingViewModel
import com.example.ui.UpperWalletBrokerDropdown
import com.example.ui.VaultHubScreen
import com.example.ui.WalletsHubScreen
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgDock
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlinx.coroutines.delay

@Composable
internal fun AlphaNodeAuthenticatedTerminal(
    viewModel: TradingViewModel,
    userEmail: String,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val account by viewModel.accountState.collectAsStateWithLifecycle()
    val positions by viewModel.positionsState.collectAsStateWithLifecycle()
    val trades by viewModel.tradesState.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val alerts by viewModel.alertsState.collectAsStateWithLifecycle()
    val equityHistory by viewModel.equityHistoryState.collectAsStateWithLifecycle()
    val quotesMap by viewModel.quotesMap.collectAsStateWithLifecycle()
    val fxRates by viewModel.fxRates.collectAsStateWithLifecycle()
    val newsFeed by viewModel.newsFeed.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val advisorHeadline by viewModel.advisorHeadline.collectAsStateWithLifecycle()
    val screenerAiSummary by viewModel.screenerAiSummary.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val isRefreshingMarket by viewModel.isRefreshingMarket.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val sessionUnlocked by viewModel.sessionUnlocked.collectAsStateWithLifecycle()
    val last5mSyncEpochSec by viewModel.last5mSyncEpochSec.collectAsStateWithLifecycle()
    val krakenLiveMode by viewModel.krakenLiveMode.collectAsStateWithLifecycle()
    val dlTelemetryMap by viewModel.dlTelemetryMap.collectAsStateWithLifecycle()
    val selectedDlSymbol by viewModel.selectedDlSymbol.collectAsStateWithLifecycle()
    val next1mRefreshSec by viewModel.next1mRefreshSec.collectAsStateWithLifecycle()
    val last1mSyncLabel by viewModel.last1mSyncLabel.collectAsStateWithLifecycle()
    val detailWindowSymbol by viewModel.detailWindowSymbol.collectAsStateWithLifecycle()
    val profitBotEnabled by viewModel.profitBotEnabled.collectAsStateWithLifecycle()
    val activeInvestorId by viewModel.activeInvestorId.collectAsStateWithLifecycle()
    val profitBotUnconstrained by viewModel.profitBotUnconstrained.collectAsStateWithLifecycle()
    val profitBotAggression by viewModel.profitBotAggression.collectAsStateWithLifecycle()
    val profitBotMode by viewModel.profitBotMode.collectAsStateWithLifecycle()
    val profitBotReport by viewModel.profitBotReport.collectAsStateWithLifecycle()
    val profitBotLogs by viewModel.profitBotLogs.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val activeNoticePopup by viewModel.activeNoticePopup.collectAsStateWithLifecycle()
    val actionToast by viewModel.actionToast.collectAsStateWithLifecycle()
    val alwaysOnServiceEnabled by viewModel.alwaysOnServiceEnabled.collectAsStateWithLifecycle()
    val isBackgroundServiceRunning by viewModel.isBackgroundServiceRunning.collectAsStateWithLifecycle()
    val serviceStatusText by viewModel.serviceStatusText.collectAsStateWithLifecycle()
    val cryptoBotConfig by viewModel.cryptoBotConfig.collectAsStateWithLifecycle()
    val cryptoSignals by viewModel.cryptoSignals.collectAsStateWithLifecycle()
    val cryptoBotLogs by viewModel.cryptoBotLogs.collectAsStateWithLifecycle()
    val cryptoNextTickSec by viewModel.cryptoNextTickSec.collectAsStateWithLifecycle()
    val limitOrders by viewModel.limitOrdersState.collectAsStateWithLifecycle()
    val deskGrowthHorizon by viewModel.deskGrowthHorizon.collectAsStateWithLifecycle()
    val expertGrowthHorizon by viewModel.expertGrowthHorizon.collectAsStateWithLifecycle()
    val cryptoGrowthHorizon by viewModel.cryptoGrowthHorizon.collectAsStateWithLifecycle()
    val fullAiControlEnabled by viewModel.fullAiControlEnabled.collectAsStateWithLifecycle()
    val aiBotWatchlist by viewModel.aiBotWatchlist.collectAsStateWithLifecycle()
    val activeBuyOrderTicket by viewModel.activeBuyOrderTicket.collectAsStateWithLifecycle()
    val criticalApiErrorPopup by viewModel.criticalApiErrorPopup.collectAsStateWithLifecycle()
    val isResettingPortfolio by viewModel.isResettingPortfolio.collectAsStateWithLifecycle()
    val isUpdatingLiveMode by viewModel.isUpdatingLiveMode.collectAsStateWithLifecycle()
    val krakenCredentialsConfigured by viewModel.krakenCredentialsConfigured.collectAsStateWithLifecycle()
    val krakenTransportStatus by viewModel.krakenTransportStatus.collectAsStateWithLifecycle()
    val krakenPairSpecs by viewModel.krakenPairSpecs.collectAsStateWithLifecycle()
    val lastKrakenWalletSyncLabel by viewModel.lastKrakenWalletSyncLabel.collectAsStateWithLifecycle()
    val alpacaCredentialsConfigured by viewModel.alpacaCredentialsConfigured.collectAsStateWithLifecycle()
    val alpacaAccountSnapshot by viewModel.alpacaAccountSnapshot.collectAsStateWithLifecycle()
    val alpacaPaperRoutingEnabled by viewModel.alpacaPaperRoutingEnabled.collectAsStateWithLifecycle()
    val alpacaLiveEndpointEnabled by viewModel.alpacaLiveEndpointEnabled.collectAsStateWithLifecycle()
    val lastAlpacaSyncLabel by viewModel.lastAlpacaSyncLabel.collectAsStateWithLifecycle()
    val prometheusReportResetEpochMs by viewModel.prometheusReportResetEpochMs.collectAsStateWithLifecycle()
    val prometheusDiscipline by viewModel.prometheusDisciplineState.collectAsStateWithLifecycle()
    val prometheusPersonality by viewModel.prometheusPersonalityState.collectAsStateWithLifecycle()
    val prometheusChatMessages by viewModel.prometheusChatMessages.collectAsStateWithLifecycle()
    val isPrometheusChatStreaming by viewModel.isPrometheusChatStreaming.collectAsStateWithLifecycle()
    val prometheusChatError by viewModel.prometheusChatError.collectAsStateWithLifecycle()
    val isPrometheusResearchBusy by viewModel.isPrometheusResearchBusy.collectAsStateWithLifecycle()
    val prometheusResearchProgress by viewModel.prometheusResearchProgress.collectAsStateWithLifecycle()
    val prometheusResearchFindings by viewModel.prometheusResearchFindings.collectAsStateWithLifecycle()
    val prometheusResearchError by viewModel.prometheusResearchError.collectAsStateWithLifecycle()
    val crossBrokerAllocation by viewModel.crossBrokerAllocationState.collectAsStateWithLifecycle()
    val krakenXStocksEnabled by viewModel.krakenXStocksEnabled.collectAsStateWithLifecycle()
    val autoCryptoToStockRotationEnabled by viewModel.autoCryptoToStockRotationEnabled.collectAsStateWithLifecycle()
    val crossAssetExposure by viewModel.crossAssetExposure.collectAsStateWithLifecycle()
    val accountAvailability by viewModel.accountAvailability.collectAsStateWithLifecycle()
    val savedWorkerUrl by viewModel.savedWorkerUrl.collectAsStateWithLifecycle()
    val workerConfigProbeState by viewModel.workerConfigProbeState.collectAsStateWithLifecycle()
    val networkSweepState by viewModel.networkSweepState.collectAsStateWithLifecycle()
    val drawdownBreakerState by viewModel.drawdownBreakerState.collectAsStateWithLifecycle()
    val liveKrakenBalanceSnapshot by KrakenExchangeClient.wsLiveBalanceFlow.collectAsStateWithLifecycle()

    val capitalSplits = remember(
        account,
        positions,
        quotesMap,
        krakenLiveMode,
        liveKrakenBalanceSnapshot,
        alpacaLiveEndpointEnabled,
        alpacaAccountSnapshot,
        crossBrokerAllocation.paperKrakenShareRatio
    ) {
        BotAccountLedger.computeCapitalModeSplits(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            krakenLiveMode = krakenLiveMode,
            liveKrakenSnapshot = if (krakenLiveMode) liveKrakenBalanceSnapshot else null,
            alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
            alpacaSnapshot = alpacaAccountSnapshot,
            paperKrakenShareRatio = crossBrokerAllocation.paperKrakenShareRatio
        )
    }

    var activeTab by rememberSaveable { mutableStateOf(PrimaryNavTab.BOTS) }
    var selectedBotSubTab by rememberSaveable { mutableStateOf(BotsHubSubTab.CRYPTO_BOT) }
    var selectedDiscoverSubTab by rememberSaveable { mutableStateOf("WATCHLIST") }
    var showVaultHubScreen by rememberSaveable { mutableStateOf(false) }
    var showPrometheusBotHub by rememberSaveable { mutableStateOf(false) }
    var showWalletsHubScreen by rememberSaveable { mutableStateOf(false) }
    var showPrometheusCheckInModal by rememberSaveable { mutableStateOf(false) }
    var showTopMarketPulse by rememberSaveable { mutableStateOf(false) }

    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

    AlphaNodeSecurityAndHubGate(
        ownerUid = viewModel.boundUid ?: account.userId,
        account = account,
        accountAvailability = accountAvailability,
        sessionUnlocked = sessionUnlocked,
        showWalletsHub = showWalletsHubScreen,
        showPrometheusBotHub = showPrometheusBotHub,
        showVaultHub = showVaultHubScreen,
        onUnlocked = { viewModel.unlockSession() },
        walletsHubContent = {
            WalletsHubScreen(
                account = account,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onWithdrawCash = { amt, dest, method ->
                    viewModel.withdrawWalletCash(amt, dest, method)
                },
                onAllocateCapital = { amt, target ->
                    viewModel.allocateWalletCapital(amt, target)
                },
                onNavigateBack = {
                    showWalletsHubScreen = false
                },
                krakenLiveMode = krakenLiveMode,
                krakenTransportStatus = krakenTransportStatus,
                lastKrakenSyncLabel = lastKrakenWalletSyncLabel,
                onSyncKrakenBalances = { viewModel.syncKrakenLiveBalances() },
                pooledCryptoDollarUsd = if (krakenLiveMode) capitalSplits.krakenLiveCryptoDollarUsd else capitalSplits.paperCryptoDollarUsd,
                capitalSplits = capitalSplits,
                crossBrokerAllocation = crossBrokerAllocation,
                personalityState = prometheusPersonality,
                disciplineSnapshot = prometheusDiscipline,
                drawdownBreakerState = drawdownBreakerState,
                krakenXStocksEnabled = krakenXStocksEnabled,
                onToggleKrakenXStocks = { viewModel.toggleKrakenXStocksEnabled() },
                onExecuteCrossBrokerTransfer = { dir, rail, amt, sym, dest ->
                    viewModel.executeCrossBrokerTransfer(dir, rail, amt, sym, dest)
                }
            )
        },
        prometheusHubContent = {
            PrometheusBotHubScreen(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                trades = trades,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onNavigateBack = {
                    showPrometheusBotHub = false
                },
                onRunAiCycle = {
                    viewModel.runPortfolioAiCycle(executeTrades = account.autoTradeEnabled)
                },
                reportResetEpochMs = prometheusReportResetEpochMs,
                deepLearningAgentLogs = profitBotLogs,
                cryptoBotLogs = cryptoBotLogs,
                onResetReportCard = {
                    viewModel.resetPrometheusReportCard()
                },
                disciplineSnapshot = prometheusDiscipline,
                personalityState = prometheusPersonality,
                crossAssetExposure = crossAssetExposure,
                onOpenCheckInSheet = { showPrometheusCheckInModal = true },
                onRunReflectionCheck = { viewModel.runPrometheusReflectionAndBenchmarkCheck() },
                chatMessages = prometheusChatMessages,
                isChatStreaming = isPrometheusChatStreaming,
                chatErrorMessage = prometheusChatError,
                onSendChatMessage = { msg -> viewModel.sendPrometheusChatMessage(msg) },
                isDeepResearchRunning = isPrometheusResearchBusy,
                researchProgressText = prometheusResearchProgress,
                researchFindingsList = prometheusResearchFindings,
                researchErrorMessage = prometheusResearchError,
                onRunDeepResearch = { viewModel.runPrometheusDeepResearchNow() },
                onExecuteProposal = { sym, action, amt -> viewModel.executePrometheusTradeProposal(sym, action, amt) },
                onTriggerAutonomousLearning = { viewModel.runPrometheusAutonomousLearning() }
            )
        },
        vaultHubContent = {
            VaultHubScreen(
                account = account,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onTransferFromVault = { amt: Double, curr: SupportedCurrency, confirmed: Boolean, pin: String ->
                    viewModel.transferFromVaultToWallet(amt, curr, confirmed, pin)
                },
                onTransferWalletToVault = { amt: Double, curr: SupportedCurrency ->
                    viewModel.transferWalletToVault(amt, curr)
                },
                onTransferVaultToOutside = { amt: Double, destName: String, destMethod: String ->
                    viewModel.transferVaultToOutsideSavings(amt, destName, destMethod)
                },
                onSetVaultReservePct = { pct: Double ->
                    viewModel.setVaultReservePct(pct)
                },
                onNavigateBack = {
                    showVaultHubScreen = false
                },
                capitalSplits = capitalSplits
            )
        }
    ) {

    val krakenAccountReport by viewModel.krakenAccountReport.collectAsStateWithLifecycle()
    val totalCashUsd = remember(account, fxRates, positions, quotesMap) {
        viewModel.tradableWalletCashInUsd(account, positions, quotesMap)
    }
    val totalHoldingsUsd = remember(positions, quotesMap) {
        viewModel.totalHoldingsInUsd(positions, quotesMap)
    }
    val totalEquityUsd = remember(account, positions, quotesMap, fxRates, krakenAccountReport) {
        viewModel.totalEquityInUsd(account, positions, quotesMap)
    }

    val effectiveWalletBasisUsd = remember(capitalSplits, totalCashUsd) {
        kotlin.math.max(0.0, capitalSplits.primaryDisplayedWalletCashUsd.takeIf { it > 0.0 } ?: totalCashUsd)
    }
    LaunchedEffect(effectiveWalletBasisUsd, totalEquityUsd, account.guardrailsManuallyLocked) {
        viewModel.syncWalletAutoScaleGuardrailsIfUnlocked(
            walletBalanceUsd = effectiveWalletBasisUsd,
            equityUsd = totalEquityUsd
        )
    }

    val screenerItems = remember(quotesMap) {
        viewModel.buildScreenerItems()
    }
    val livePnlSummary = remember(account, positions, trades, equityHistory, quotesMap, totalEquityUsd, krakenAccountReport) {
        viewModel.computeLivePnlSummary(
            account = account,
            positions = positions,
            trades = trades,
            equityHistory = equityHistory,
            quotes = quotesMap,
            totalEquityUsd = totalEquityUsd
        )
    }
    val cryptoBotPnlSummary = remember(positions, trades, quotesMap) {
        viewModel.computeBotPnlSummary(
            botKey = "CRYPTO",
            botLabel = "Crypto Bot",
            positions = positions,
            trades = trades,
            quotes = quotesMap
        )
    }
    val expertBotPnlSummary = remember(positions, trades, quotesMap) {
        viewModel.computeBotPnlSummary(
            botKey = "EXPERT",
            botLabel = "Deep Learning Agent",
            positions = positions,
            trades = trades,
            quotes = quotesMap
        )
    }
    val assetTotals = remember(account, positions, trades, quotesMap, fxRates, krakenAccountReport) {
        viewModel.computeAccountAssetTotals(
            account = account,
            positions = positions,
            quotes = quotesMap,
            fxRates = fxRates,
            trades = trades
        )
    }
    val combinedBrokerSummary = remember(
        account,
        positions,
        quotesMap,
        krakenLiveMode,
        assetTotals,
        livePnlSummary,
        alpacaAccountSnapshot,
        krakenAccountReport,
        fxRates
    ) {
        BotAccountLedger.computeCombinedBrokerPortfolio(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            krakenLiveMode = krakenLiveMode,
            assetTotals = assetTotals,
            livePnlSummary = livePnlSummary,
            alpacaSnapshot = alpacaAccountSnapshot,
            krakenReport = krakenAccountReport,
            fxRates = fxRates
        )
    }
    var showTopBrokerDropdown by rememberSaveable { mutableStateOf(false) }
    var showExchangeCryptoModal by remember { mutableStateOf(false) }
    var showNotifSettingsModal by remember { mutableStateOf(false) }
    var showAiHelpModal by remember { mutableStateOf(false) }
    var showSideMenuModal by remember { mutableStateOf(false) }

    DeepOceanBubblesCanvas {
    Scaffold(
        modifier = Modifier
            .fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Transparent)
                    .statusBarsPadding()
                    .padding(top = 12.dp, bottom = 4.dp, start = 10.dp, end = 10.dp)
            ) {
                // Top Header Bar (Deep-Ocean Bubble Pill Chrome)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = OceanBgCard.copy(alpha = 0.94f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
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
                                    .clip(CircleShape)
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, OceanBorderSubtle, CircleShape)
                                    .clickable { showSideMenuModal = true }
                                    .padding(7.dp)
                                    .testTag("top_menu_hamburger_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = "Side Navigation Menu",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = "AverageJoeTrading",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (krakenLiveMode) "KRAKEN + ALPACA • LIVE" else "KRAKEN + ALPACA • DESK",
                                    fontSize = 9.sp,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(IndigoPrimary.copy(alpha = 0.25f))
                                    .border(1.dp, IndigoPrimary, RoundedCornerShape(50))
                                    .clickable {
                                        val entries = SupportedCurrency.entries
                                        val nextIdx = (entries.indexOf(displayCurrency) + 1) % entries.size
                                        viewModel.setDisplayCurrency(entries[nextIdx])
                                    }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                    .testTag("cycle_currency_badge")
                            ) {
                                Text(
                                    text = displayCurrency.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FormatUtils.formatCurrency(totalEquityUsd, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${FormatUtils.formatSignedCurrency(livePnlSummary.netTotalPnlUsd, displayCurrency, fxRates)} (${"%+.1f".format(livePnlSummary.netTotalPnlPct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (livePnlSummary.netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            val modeBadgeColor = when {
                                account.killSwitchActive -> CoralRed
                                krakenLiveMode -> EmeraldGreen
                                account.autoTradeEnabled -> EmeraldGreen
                                else -> IndigoPrimary
                            }
                            val modeLabel = when {
                                account.killSwitchActive -> "KILLED"
                                krakenLiveMode -> "KRAKEN LIVE"
                                account.autoTradeEnabled -> "AI AUTO"
                                else -> "PAPER"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(modeBadgeColor)
                                    .clickable { viewModel.toggleKrakenLiveMode() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("top_kraken_mode_badge")
                            ) {
                                Text(
                                    text = modeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (account.killSwitchActive || !account.autoTradeEnabled && !krakenLiveMode) SnowTextPrimary else Color(0xFF04141C),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (alwaysOnServiceEnabled) EmeraldGreen.copy(alpha = 0.22f)
                                        else OceanBgCardAlt
                                    )
                                    .border(
                                        1.dp,
                                        if (alwaysOnServiceEnabled) EmeraldGreen else OceanBorderSubtle,
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { viewModel.toggleAlwaysOnService() }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("top_247_service_badge")
                            ) {
                                Text(
                                    text = if (alwaysOnServiceEnabled) "24/7 ON" else "24/7 OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (alwaysOnServiceEnabled) EmeraldGreen else SlateTextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (notificationPrefs.masterInAppPopups) IndigoPrimary.copy(alpha = 0.25f)
                                        else OceanBgCardAlt
                                    )
                                    .border(
                                        1.dp,
                                        if (notificationPrefs.masterInAppPopups) SeafoamCyan.copy(alpha = 0.7f) else OceanBorderSubtle,
                                        CircleShape
                                    )
                                    .clickable { showNotifSettingsModal = true }
                                    .padding(6.dp)
                                    .testTag("top_notification_settings_button")
                            ) {
                                Icon(
                                    imageVector = if (notificationPrefs.masterInAppPopups) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                    contentDescription = "In-App Notification Settings",
                                    tint = if (notificationPrefs.masterInAppPopups) SeafoamCyan else CoralRed,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Compact Collapsible Market Pulse + Prometheus Mood Strip
                AnimatedVisibility(visible = showTopMarketPulse) {
                    Column {
                        WebullMarketTickerStrip(
                            quotesMap = quotesMap,
                            onOpenStockDetail = { sym -> viewModel.openStockDetailWindow(sym) }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                // Persistent Account Totals Strip (Unified Wallet Cash | Crypto Bot | Expert/Stocks | Net P/L | + Crypto)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OceanBgCard.copy(alpha = 0.94f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(20.dp))
                        .testTag("top_account_totals_strip")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedBotSubTab = BotsHubSubTab.CURRENT_PORTFOLIO
                                    activeTab = PrimaryNavTab.BOTS
                                }
                                .testTag("top_wallet_cash_cell")
                        ) {
                            Text(
                                text = "WALLET CASH",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatCurrency(assetTotals.cashUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (krakenLiveMode) "LIVE • Kraken ($krakenTransportStatus)" else "All Bots & Desk",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (krakenLiveMode) SeafoamCyan else SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedBotSubTab = BotsHubSubTab.CRYPTO_BOT
                                    activeTab = PrimaryNavTab.BOTS
                                }
                                .testTag("top_crypto_totals_cell")
                        ) {
                            Text(
                                text = "CRYPTO BOT (${assetTotals.cryptoHeldCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatCurrency(assetTotals.cryptoTotalUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FormatUtils.formatSignedCurrency(assetTotals.cryptoNetGainUsd, displayCurrency, fxRates)} (${"%+.1f".format(assetTotals.cryptoNetGainPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (assetTotals.cryptoNetGainUsd >= 0.0) EmeraldGreen else CoralRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedBotSubTab = BotsHubSubTab.EXPERTS_BOT
                                    activeTab = PrimaryNavTab.BOTS
                                }
                                .testTag("top_stocks_totals_cell")
                        ) {
                            Text(
                                text = "DL AGENT (${assetTotals.stockHeldCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatCurrency(assetTotals.stockTotalUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FormatUtils.formatSignedCurrency(assetTotals.stockNetGainUsd, displayCurrency, fxRates)} (${"%+.1f".format(assetTotals.stockNetGainPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (assetTotals.stockNetGainUsd >= 0.0) EmeraldGreen else CoralRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val topPnlUnverified = krakenLiveMode && !account.krakenBasisVerified && account.startingBalanceUsd <= 0.0 && livePnlSummary.netTotalPnlUsd == 0.0
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .clickable { activeTab = PrimaryNavTab.INVEST }
                                .testTag("top_net_pnl_cell")
                        ) {
                            Text(
                                text = "NET GAIN/LOSS",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    topPnlUnverified -> SeafoamCyan
                                    livePnlSummary.netTotalPnlUsd >= 0.0 -> EmeraldGreen
                                    else -> CoralRed
                                },
                                maxLines = 1
                            )
                            Text(
                                text = if (topPnlUnverified) "UNVERIFIED" else FormatUtils.formatSignedCurrency(livePnlSummary.netTotalPnlUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    topPnlUnverified -> SeafoamCyan
                                    livePnlSummary.netTotalPnlUsd >= 0.0 -> EmeraldGreen
                                    else -> CoralRed
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (topPnlUnverified) "Sync Ledger" else "Real ${FormatUtils.formatSignedCurrency(livePnlSummary.realizedPnlUsd, displayCurrency, fxRates)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SeafoamCyan)
                                .clickable { showExchangeCryptoModal = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("top_exchange_to_crypto_button")
                        ) {
                            Text(
                                text = "+ CRYPTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF04141C),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    UpperWalletBrokerDropdown(
                        summary = combinedBrokerSummary,
                        expanded = showTopBrokerDropdown,
                        onToggleExpanded = { showTopBrokerDropdown = !showTopBrokerDropdown },
                        onSyncAlpaca = { viewModel.syncAlpacaBalances(showPopup = false) },
                        onOpenWalletsHub = {
                            showTopBrokerDropdown = false
                            activeTab = PrimaryNavTab.SYSTEM
                        },
                        displayCurrency = displayCurrency,
                        fxRates = fxRates
                    )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Persistent Execution Control Bar: AUTO | RUN AI | SYNC | KILL/UNLOCK | PULSE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DeskActionButton(
                        label = if (account.autoTradeEnabled) "AUTO: ON" else "AUTO: OFF",
                        bgColor = if (account.autoTradeEnabled) EmeraldGreen else OceanBgCardAlt,
                        textColor = if (account.autoTradeEnabled) Color(0xFF04141C) else SnowTextPrimary,
                        onClick = { viewModel.toggleAutoTrade() },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("top_auto_trade_button")
                    )
                    DeskActionButton(
                        label = if (isAiBusy) "AI BUSY..." else "RUN AI",
                        bgColor = IndigoPrimary,
                        onClick = {
                            viewModel.runPortfolioAiCycle(executeTrades = account.autoTradeEnabled)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("top_run_ai_button")
                    )
                    DeskActionButton(
                        label = if (isRefreshingMarket) "SYNC..." else "SYNC",
                        bgColor = OceanBgCardAlt,
                        onClick = {
                            viewModel.refreshAllMarketQuotes(logEquity = true)
                            viewModel.refreshFxAndNews()
                        },
                        modifier = Modifier
                            .weight(0.9f)
                            .height(36.dp)
                            .testTag("top_sync_button")
                    )
                    DeskActionButton(
                        label = if (account.killSwitchActive) "TURN ON" else "KILL",
                        bgColor = if (account.killSwitchActive) EmeraldGreen else CoralRed,
                        textColor = if (account.killSwitchActive) Color(0xFF04141C) else SnowTextPrimary,
                        onClick = {
                            if (account.killSwitchActive) {
                                viewModel.resumeTradingDesk()
                            } else {
                                viewModel.toggleKillSwitch()
                            }
                        },
                        modifier = Modifier
                            .weight(0.95f)
                            .height(36.dp)
                            .testTag("top_kill_switch_button")
                    )
                    BubblePillChip(
                        label = if (showTopMarketPulse) "Hide Pulse" else "Pulse",
                        selected = showTopMarketPulse,
                        accentColor = SeafoamCyan,
                        onClick = { showTopMarketPulse = !showTopMarketPulse },
                        testTagName = "toggle_market_pulse_pill"
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                PrometheusMoodBubbleBanner(
                    personality = prometheusPersonality,
                    exposure = crossAssetExposure,
                    onOpenCheckIn = { showPrometheusCheckInModal = true }
                )

                if (account.killSwitchActive) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CoralRed.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, CoralRed, RoundedCornerShape(10.dp))
                            .testTag("kill_switch_active_recovery_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Trading Paused",
                                    tint = CoralRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "TRADING PAUSED (KILL SWITCH ACTIVE)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CoralRed,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Hit by accident? Tap to resume all trading & bots immediately",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            DeskActionButton(
                                label = "TURN BACK ON",
                                bgColor = EmeraldGreen,
                                textColor = Color(0xFF04141C),
                                onClick = { viewModel.resumeTradingDesk() },
                                modifier = Modifier.testTag("kill_switch_banner_turn_on_btn")
                            )
                        }
                    }
                }

                if (drawdownBreakerState.tripped) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CoralRed.copy(alpha = 0.20f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, CoralRed, RoundedCornerShape(10.dp))
                            .testTag("drawdown_breaker_active_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Trailing Drawdown Breaker Tripped",
                                    tint = CoralRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "DRAWDOWN BREAKER TRIPPED (-${"%.2f".format(drawdownBreakerState.drawdownPct)}% / ${"%.1f".format(drawdownBreakerState.maxDrawdownPct)}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CoralRed,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Peak HWM ${FormatUtils.formatCurrency(drawdownBreakerState.peakEquityUsd, displayCurrency, fxRates)} • Bots & buys paused",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            DeskActionButton(
                                label = "REARM",
                                bgColor = EmeraldGreen,
                                textColor = Color(0xFF04141C),
                                onClick = { viewModel.resetDrawdownCircuitBreaker(alsoResumeDesk = true) },
                                modifier = Modifier.testTag("drawdown_breaker_banner_rearm_btn")
                            )
                        }
                    }
                }

                if (notificationPrefs.topNotificationBanner) {
                    Spacer(modifier = Modifier.height(4.dp))

                    // Compact Tappable Status / Notification Ticker Bar (opens full closable window)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = OceanBgCardAlt.copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(18.dp))
                            .clickable { viewModel.openCurrentBannerAsPopup() }
                            .testTag("top_status_banner_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = statusBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = SnowTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            if (drawdownBreakerState.enabled) {
                                val ddColor = when {
                                    drawdownBreakerState.tripped -> CoralRed
                                    drawdownBreakerState.utilizationRatio >= 0.75f -> HoneyAmber
                                    else -> EmeraldGreen
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(ddColor.copy(alpha = 0.18f))
                                        .border(1.dp, ddColor.copy(alpha = 0.65f), RoundedCornerShape(50))
                                        .clickable { activeTab = PrimaryNavTab.SYSTEM }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                        .testTag("top_drawdown_guard_pill")
                                ) {
                                    Text(
                                        text = if (drawdownBreakerState.tripped) {
                                            "DD TRIP"
                                        } else {
                                            "DD -${"%.1f".format(drawdownBreakerState.drawdownPct)}%"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ddColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(IndigoPrimary.copy(alpha = 0.25f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "READ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.Filled.OpenInFull,
                                    contentDescription = "Open Full Notification Window",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                color = OceanBgDock.copy(alpha = 0.96f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        SeafoamCyan.copy(alpha = 0.28f),
                        RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(64.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (tab in PrimaryNavTab.entries) {
                        val isSelected = activeTab == tab
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { activeTab = tab }
                                .padding(vertical = 4.dp)
                                .testTag("nav_tab_${tab.routeId}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isSelected) IndigoPrimary.copy(alpha = 0.34f) else Color.Transparent)
                                    .border(
                                        width = if (isSelected) 1.dp else 0.dp,
                                        color = if (isSelected) SeafoamCyan.copy(alpha = 0.55f) else Color.Transparent,
                                        shape = RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (isSelected) SeafoamCyan else SlateTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) SnowTextPrimary else SlateTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                PrimaryNavTab.BOTS -> {
                    BotsHubScreen(
                        selectedSubTab = selectedBotSubTab,
                        onSelectSubTab = { sub -> selectedBotSubTab = sub },
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        trades = trades,
                        equityHistory = equityHistory,
                        totalEquityUsd = totalEquityUsd,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        assetTotals = assetTotals,
                        isAiBusy = isAiBusy,
                        alwaysOnServiceEnabled = alwaysOnServiceEnabled,
                        isBackgroundServiceRunning = isBackgroundServiceRunning,
                        serviceStatusText = serviceStatusText,
                        cryptoBotConfig = cryptoBotConfig,
                        cryptoSignals = cryptoSignals,
                        cryptoBotLogs = cryptoBotLogs,
                        cryptoNextTickSec = cryptoNextTickSec,
                        krakenLiveMode = krakenLiveMode,
                        cryptoBotPnlSummary = cryptoBotPnlSummary,
                        onToggleCryptoBotEnabled = { viewModel.toggleCryptoBotEnabled() },
                        onSelectCryptoCadenceSec = { sec -> viewModel.setCryptoCadenceSec(sec) },
                        onSelectCryptoStrategy = { strat -> viewModel.setCryptoStrategy(strat) },
                        onSelectCryptoAggression = { lvl -> viewModel.setCryptoAggression(lvl) },
                        onApplyCryptoBotPreset = { preset -> viewModel.applyCryptoBotPreset(preset) },
                        onSelectCryptoOrderSizeUsd = { usd -> viewModel.setCryptoOrderSizeUsd(usd) },
                        onSelectCryptoTargets = { tp, trail -> viewModel.setCryptoTargets(tp, trail) },
                        onSelectCryptoHoldMode = { mode -> viewModel.setCryptoHoldMode(mode) },
                        onToggleCryptoPair = { sym -> viewModel.toggleCryptoPair(sym) },
                        onRunCryptoBotNow = { viewModel.runCryptoFastBotCycle(fromTimer = false) },
                        onQuickBuyCrypto = { sym, usd ->
                            viewModel.openBuyOrderTicket(
                                rawSymbol = sym,
                                initialUsdAmount = usd,
                                sourceLabel = "Crypto Bot Radar",
                                fundingSource = BotFundingSource.CRYPTO_BOT
                            )
                        },
                        onQuickSellAllCrypto = { sym ->
                            viewModel.executeSellOrder(
                                rawSymbol = sym,
                                sellAll = true,
                                reason = "[CRYPTO-BOT] Manual fast close"
                            )
                        },
                        onFlattenAllCrypto = { viewModel.flattenAllCrypto() },
                        onOpenExchangeCrypto = { showExchangeCryptoModal = true },
                        activeInvestorId = activeInvestorId,
                        profitBotEnabled = profitBotEnabled,
                        profitBotUnconstrained = profitBotUnconstrained,
                        profitBotAggression = profitBotAggression,
                        profitBotMode = profitBotMode,
                        profitBotReport = profitBotReport,
                        profitBotLogs = profitBotLogs,
                        livePnlSummary = livePnlSummary,
                        expertBotPnlSummary = expertBotPnlSummary,
                        onSelectInvestor = { id -> viewModel.selectInvestorPortfolio(id) },
                        onToggleProfitBot = { viewModel.toggleProfitBotEnabled() },
                        onToggleProfitUnconstrained = { viewModel.toggleProfitBotUnconstrained() },
                        onSelectProfitAggression = { lvl -> viewModel.setProfitBotAggression(lvl) },
                        onSelectProfitMode = { mode -> viewModel.setProfitBotMode(mode) },
                        onApplyExpertPreset = { preset -> viewModel.applyExpertBotPreset(preset) },
                        onClonePortfolio = { id, budget ->
                            viewModel.cloneInvestorPortfolio(id, budget)
                        },
                        onRunProfitBotNow = { id ->
                            viewModel.runProfitFirstBotCycle(id, executeTrades = true)
                        },
                        onToggleAutoTrade = { viewModel.toggleAutoTrade() },
                        onToggleAlwaysOnService = { viewModel.toggleAlwaysOnService() },
                        onRunPortfolioAiCycle = {
                            viewModel.runPortfolioAiCycle(executeTrades = account.autoTradeEnabled)
                        },
                        onRefreshLivePull = {
                            viewModel.refreshAllMarketQuotes(logEquity = true)
                            viewModel.runCryptoFastBotCycle(fromTimer = false)
                        },
                        onOpenStockDetail = { sym -> viewModel.openStockDetailWindow(sym) },
                        cryptoGrowthHorizon = cryptoGrowthHorizon,
                        onSelectCryptoGrowthHorizon = { opt -> viewModel.setCryptoGrowthHorizon(opt) },
                        expertGrowthHorizon = expertGrowthHorizon,
                        onSelectExpertGrowthHorizon = { opt -> viewModel.setExpertGrowthHorizon(opt) },
                        fullAiControlEnabled = fullAiControlEnabled,
                        onToggleFullAiControl = { enabled -> viewModel.setFullAiControlEnabled(enabled) },
                        onRunPreAssessmentAndExecuteNow = { viewModel.runPreAssessmentFullControlSweepNow() },
                        onToggleCryptoBotLiveLicense = { viewModel.toggleCryptoBotLiveLicense() },
                        onToggleExpertBotLiveLicense = { viewModel.toggleExpertBotLiveLicense() },
                        onToggleMasterLiveTrading = { viewModel.toggleMasterLiveTrading() },
                        onTransferToBotWallet = { bot, amt -> viewModel.transferToBotWallet(bot, amt) },
                        onRebalanceBotWalletsEvenly = { viewModel.rebalanceBotWalletsEvenly() },
                        onApplyAccountUpdates = { updates -> viewModel.applyAccountUpdates(updates) },
                        aiBotWatchlist = aiBotWatchlist,
                        onFractionalBuyFromWatchlist = { sym, amt, source ->
                            viewModel.openBuyOrderTicket(
                                rawSymbol = sym,
                                initialUsdAmount = amt,
                                sourceLabel = "AI Bot Watchlist",
                                fundingSource = source
                            )
                        },
                        onRunScreenerAutoInvest = { viewModel.runScreenerAndAutoInvest() },
                        onToggleAiAssessment = { viewModel.toggleAiAssessmentEnabled() },
                        onSetCustomAiBotStartingBalance = { amt -> viewModel.setCustomAiBotStartingBalance(amt) },
                        isResettingPortfolio = isResettingPortfolio,
                        isUpdatingLiveMode = isUpdatingLiveMode,
                        krakenCredentialsConfigured = krakenCredentialsConfigured,
                        onSaveKrakenCredentials = { key, secret -> viewModel.saveKrakenApiCredentials(key, secret) },
                        alpacaCredentialsConfigured = alpacaCredentialsConfigured,
                        alpacaAccountSnapshot = alpacaAccountSnapshot,
                        alpacaPaperRoutingEnabled = alpacaPaperRoutingEnabled,
                        alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
                        lastAlpacaSyncLabel = lastAlpacaSyncLabel,
                        onSyncAlpacaBalances = { viewModel.syncAlpacaBalances(showPopup = true) },
                        onToggleAlpacaPaperRouting = { viewModel.toggleAlpacaPaperRouting() },
                        onToggleAlpacaLiveEndpoint = { viewModel.toggleAlpacaLiveEndpoint() },
                        capitalSplits = capitalSplits,
                        autoCryptoToStockRotationEnabled = autoCryptoToStockRotationEnabled,
                        onToggleAutoCryptoToStockRotation = { viewModel.toggleAutoCryptoToStockRotation() }
                    )
                }

                PrimaryNavTab.INVEST -> {
                    InvestAndPerformanceScreen(
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        trades = trades,
                        equityHistory = equityHistory,
                        livePnlSummary = livePnlSummary,
                        fxRates = fxRates,
                        last5mSyncEpochSec = last5mSyncEpochSec,
                        totalCashUsd = totalCashUsd,
                        totalHoldingsUsd = totalHoldingsUsd,
                        totalEquityUsd = totalEquityUsd,
                        onRefresh5m = { viewModel.refreshAllMarketQuotes(logEquity = true) },
                        onQuickBuy1 = { sym ->
                            viewModel.openBuyOrderTicket(
                                rawSymbol = sym,
                                initialUnits = 0.25,
                                sourceLabel = "Markets & Holdings",
                                fundingSource = BotFundingSource.DESK
                            )
                        },
                        onQuickTrailSell = { sym ->
                            viewModel.armTrailingStopOnPosition(sym)
                        },
                        onQuickSellAll = { sym ->
                            viewModel.executeSellOrder(
                                rawSymbol = sym,
                                sellAll = true,
                                reason = "1M Holdings quick sell all"
                            )
                        },
                        onOpenStockDetail = { sym ->
                            viewModel.openStockDetailWindow(sym)
                        },
                        onExportCsv = { viewModel.exportCsvReport(context) },
                        assetTotals = assetTotals,
                        onResetPortfolioAndWallet = null,
                        auditLogs = auditLogs,
                        onCaptureDailySnapshot = { viewModel.captureDailyEquitySnapshot(force = true) }
                    )
                }

                PrimaryNavTab.DISCOVER -> {
                    DiscoverAndNewsScreen(
                        quotesMap = quotesMap,
                        screenerItems = screenerItems,
                        screenerAiSummary = screenerAiSummary,
                        alerts = alerts,
                        newsFeed = newsFeed,
                        isAiBusy = isAiBusy,
                        onAddSymbol = { sym -> viewModel.addSymbolToPortfolio(sym) },
                        onBuyWithTrail = { sym ->
                            viewModel.openBuyOrderTicket(
                                rawSymbol = sym,
                                initialUsdAmount = 25.0,
                                sourceLabel = if (selectedDiscoverSubTab == "SCREENER") "Market Screener" else "Watchlist",
                                fundingSource = BotFundingSource.DESK
                            )
                        },
                        onAskAi = { sym ->
                            viewModel.askGeminiForSymbol(sym)
                        },
                        onOpenStockDetail = { sym ->
                            viewModel.openStockDetailWindow(sym)
                        },
                        onRunScreenerAiScan = { viewModel.runScreenerAiScan() },
                        onRunScreenerAutoInvest = { viewModel.runScreenerAndAutoInvest() },
                        onCreateAlert = { sym, cond, thresh, note ->
                            viewModel.createPriceAlert(sym, cond, thresh, note)
                        },
                        onToggleAlert = { alert -> viewModel.toggleAlertActive(alert) },
                        onDeleteAlert = { id -> viewModel.deleteAlert(id) },
                        onRefreshNews = { viewModel.refreshFxAndNews() },
                        positions = positions,
                        trades = trades,
                        assetTotals = assetTotals,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        last1mSyncLabel = last1mSyncLabel,
                        next1mRefreshSec = next1mRefreshSec,
                        onRemoveSymbol = { sym -> viewModel.removeSymbolFromPortfolio(sym) },
                        selectedSubTabOverride = selectedDiscoverSubTab,
                        onSubTabChanged = { sub -> selectedDiscoverSubTab = sub }
                    )
                }

                PrimaryNavTab.SYSTEM -> {
                    SystemAndWalletScreen(
                        account = account,
                        fxRates = fxRates,
                        totalCashUsd = totalCashUsd,
                        userEmail = userEmail,
                        krakenLiveMode = krakenLiveMode,
                        isKrakenConfigured = viewModel.isKrakenCredentialsConfigured,
                        onToggleKrakenLiveMode = { viewModel.toggleKrakenLiveMode() },
                        onSyncKrakenBalances = { viewModel.syncKrakenLiveBalances() },
                        onSelectDisplayCurrency = { curr -> viewModel.setDisplayCurrency(curr) },
                        onConvertCurrency = { from, to, amt ->
                            viewModel.convertCurrency(from, to, amt)
                        },
                        onSaveRiskSettings = { minConf, minRr, riskPct, feePct, maxBuy, maxSell, dailyLoss, pushEn, bioEn, maxSlipBps, limitFallback ->
                            viewModel.updateRiskAndSystemSettings(
                                minConfidence = minConf,
                                minRrRatio = minRr,
                                riskPerTradePct = riskPct,
                                feePercent = feePct,
                                maxBuyTrade = maxBuy,
                                maxSellTrade = maxSell,
                                dailyLossLimit = dailyLoss,
                                pushAlertsEnabled = pushEn,
                                biometricLockEnabled = bioEn,
                                maxSlippageBps = maxSlipBps,
                                slippageLimitFallbackEnabled = limitFallback
                            )
                        },
                        onLockDeskNow = { viewModel.lockSession() },
                        onSignOut = onSignOut,
                        onResetPaperAccount = { viewModel.resetPaperAccountTo1000() },
                        alwaysOnServiceEnabled = alwaysOnServiceEnabled,
                        isBackgroundServiceRunning = isBackgroundServiceRunning,
                        serviceStatusText = serviceStatusText,
                        onToggleAlwaysOnService = { viewModel.toggleAlwaysOnService() },
                        assetTotals = assetTotals,
                        quotesMap = quotesMap,
                        onExchangeCashToCrypto = { fromCurr, coin, amt ->
                            viewModel.exchangeCashToCrypto(fromCurr, coin, amt)
                        },
                        notificationPrefs = notificationPrefs,
                        onUpdateNotificationPrefs = { transform ->
                            viewModel.updateNotificationPreferences(transform)
                        },
                        onSetAllInAppNotifications = { enabled ->
                            viewModel.setAllInAppNotificationsEnabled(enabled)
                        },
                        onTransferFromVault = { amtUsd, curr, confirmed, pin ->
                            viewModel.transferFromVaultToWallet(amtUsd, curr, confirmed, pin)
                        },
                        cryptoBotPnlSummary = cryptoBotPnlSummary,
                        expertBotPnlSummary = expertBotPnlSummary,
                        positions = positions,
                        trades = trades,
                        equityHistory = equityHistory,
                        onTransferVaultToOutside = { amt, destName, destMethod ->
                            viewModel.transferVaultToOutsideSavings(amt, destName, destMethod)
                        },
                        onSetCustomPaperCash = { amt -> viewModel.setCustomPaperCash(amt) },
                        onSetVaultReservePct = { pct -> viewModel.setVaultReservePct(pct) },
                        onResetCryptoWalletTo50 = { viewModel.resetCryptoWalletTo50() },
                        onSetCustomAiBotStartingBalance = { amt -> viewModel.setCustomAiBotStartingBalance(amt) },
                        onResetPaperAccountToZero = { viewModel.resetPaperAccountToZero() },
                        krakenTransportStatus = krakenTransportStatus,
                        lastKrakenSyncLabel = lastKrakenWalletSyncLabel,
                        onSetExecutionMode = { mode -> viewModel.setExecutionMode(mode) },
                        savedWorkerUrl = savedWorkerUrl,
                        workerConfigProbeState = workerConfigProbeState,
                        onRunWorkerConfigCheck = { url, token -> viewModel.runWorkerConfigCheck(url, token) },
                        networkSweepState = networkSweepState,
                        onRunAllNetworkEndpointsTest = { url, token -> viewModel.runAllNetworkEndpointsTest(url, token) },
                        drawdownBreakerState = drawdownBreakerState,
                        onUpdateDrawdownBreaker = { enabled, maxPct ->
                            viewModel.setDrawdownCircuitBreakerConfig(enabled, maxPct)
                        },
                        onResetDrawdownBreaker = {
                            viewModel.resetDrawdownCircuitBreaker(alsoResumeDesk = true)
                        },
                        capitalSplits = capitalSplits,
                        crossBrokerAllocation = crossBrokerAllocation,
                        personalityState = prometheusPersonality,
                        disciplineSnapshot = prometheusDiscipline,
                        krakenXStocksEnabled = krakenXStocksEnabled,
                        onToggleKrakenXStocks = { viewModel.toggleKrakenXStocksEnabled() },
                        onExecuteCrossBrokerTransfer = { dir, rail, amt, sym, dest ->
                            viewModel.executeCrossBrokerTransfer(dir, rail, amt, sym, dest)
                        },
                        isAlpacaConfigured = alpacaCredentialsConfigured,
                        alpacaLiveEndpointEnabled = alpacaLiveEndpointEnabled,
                        alpacaPaperRoutingEnabled = alpacaPaperRoutingEnabled,
                        alpacaAccountSnapshot = alpacaAccountSnapshot,
                        lastAlpacaSyncLabel = lastAlpacaSyncLabel,
                        onToggleAlpacaLiveEndpoint = { viewModel.toggleAlpacaLiveEndpoint() },
                        onToggleAlpacaPaperRouting = { viewModel.toggleAlpacaPaperRouting() },
                        onSyncAlpacaBalances = { viewModel.syncAlpacaBalances(showPopup = true) },
                        onSaveAlpacaCredentials = { key, secret -> viewModel.saveAlpacaApiCredentials(key, secret) },
                        onAutoFitRiskGuardrails = { walletUsd, eqUsd ->
                            viewModel.unlockAndAutoFitRiskGuardrails(
                                walletBalanceUsd = walletUsd,
                                equityUsd = eqUsd,
                                showPopup = true
                            )
                        }
                    )
                }
            }

            // Live & Post-Market Stock Chart Modal Window (opened by clicking any stock)
            val modalSym = detailWindowSymbol
            if (modalSym != null) {
                StockDetailWindowDialog(
                    symbol = modalSym,
                    quote = quotesMap[modalSym],
                    position = positions.firstOrNull { it.symbol == modalSym },
                    dlTelemetry = dlTelemetryMap[modalSym],
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    nextRefreshSec = next1mRefreshSec,
                    onDismiss = { viewModel.closeStockDetailWindow() },
                    onBuyQuick = { usd ->
                        viewModel.openBuyOrderTicket(
                            rawSymbol = modalSym,
                            initialUsdAmount = usd,
                            sourceLabel = "Stock Detail Window",
                            fundingSource = BotFundingSource.DESK
                        )
                    },
                    onBuyUnits = { units ->
                        viewModel.openBuyOrderTicket(
                            rawSymbol = modalSym,
                            initialUnits = units,
                            sourceLabel = "Stock Detail Window",
                            fundingSource = BotFundingSource.DESK
                        )
                    },
                    onSellUnits = { units ->
                        viewModel.executeSellOrder(
                            rawSymbol = modalSym,
                            customUnits = units,
                            reason = "Stock Window Fractional Sell"
                        )
                    },
                    onAddWatchlist = { viewModel.addSymbolToPortfolio(modalSym) },
                    onAskAi = {
                        viewModel.closeStockDetailWindow()
                        viewModel.askGeminiForSymbol(modalSym)
                    },
                    limitOrders = limitOrders,
                    buyFillPrices = trades.filter {
                        it.symbol == modalSym &&
                            it.action.equals("BUY", ignoreCase = true) &&
                            it.priceUsd > 0.0
                    }.map { it.priceUsd },
                    onPlaceLimitOrder = { side, cond, targetPx, usd, units, sellAll ->
                        viewModel.placeTargetLimitOrder(
                            rawSymbol = modalSym,
                            side = side,
                            triggerCondition = cond,
                            targetPriceUsd = targetPx,
                            orderUsdAmount = usd,
                            orderUnits = units,
                            sellAll = sellAll
                        )
                    },
                    onSellPercentage = { pct ->
                        viewModel.executeSellPercentage(modalSym, pct)
                    },
                    onSetTargetGain = { pct ->
                        viewModel.setPositionTargetGain(modalSym, pct)
                    },
                    onArmTrailingStop = { pct ->
                        viewModel.armTrailingStopOnPosition(modalSym, pct)
                    },
                    onDisarmTrailingStop = {
                        viewModel.disarmTrailingStopOnPosition(modalSym)
                    },
                    onToggleUserManualOnly = {
                        viewModel.togglePositionUserManualOnly(modalSym)
                    },
                    onToggleAiBotWatchlist = {
                        viewModel.togglePositionAiBotWatchlist(modalSym)
                    },
                    feePercent = account.feePercent
                )
            }

            // Big Scrollable Closable Popup Window for Ask AI & System Notifications
            val noticePopup = activeNoticePopup
            if (noticePopup != null) {
                SystemNoticePopupDialog(
                    notice = noticePopup,
                    onDismiss = { viewModel.dismissNoticePopup() },
                    onOpenStockWindow = { sym -> viewModel.openStockDetailWindow(sym) },
                    onBuySuggestedUsd = { sym, usd ->
                        viewModel.dismissNoticePopup()
                        viewModel.openBuyOrderTicket(
                            rawSymbol = sym,
                            initialUsdAmount = usd,
                            sourceLabel = "Ask AI Recommendation",
                            fundingSource = BotFundingSource.DESK
                        )
                    },
                    onMuteThisCategory = { tag -> viewModel.muteNotificationChannelForTag(tag) },
                    onOpenNotificationSettings = { showNotifSettingsModal = true },
                    onTurnKillSwitchBackOn = { viewModel.resumeTradingDesk() }
                )
            }

            // Universal Buy Order Ticket Popup (triggered whenever BUY is clicked on any stock/crypto)
            val buyTicket = activeBuyOrderTicket
            if (buyTicket != null) {
                BuyOrderPopupDialog(
                    ticket = buyTicket,
                    quote = quotesMap[buyTicket.symbol],
                    availableCashUsd = totalCashUsd,
                    maxBuyLimitUsd = account.maxBuyTrade,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    onDismiss = { viewModel.dismissBuyOrderTicket() },
                    onConfirmMarketBuy = { sym, usdAmt, trailArmed, trailPct, targetGainPct, stopLossPct, holdModeLabel, isManualLock, fundingSource ->
                        viewModel.confirmBuyOrderFromPopup(
                            symbol = sym,
                            orderType = "MARKET",
                            usdAmount = usdAmt,
                            shareUnits = null,
                            limitTargetPriceUsd = null,
                            limitTriggerCondition = "AT_OR_BELOW",
                            trailingStopArmed = trailArmed,
                            trailingStopPct = trailPct,
                            targetGainPct = targetGainPct,
                            stopLossPct = stopLossPct,
                            holdHorizonTag = holdModeLabel,
                            isManualOnlyLock = isManualLock,
                            fundingSource = fundingSource,
                            reasonNote = "${buyTicket.sourceLabel} Buy Order Ticket"
                        )
                    },
                    onConfirmLimitBuy = { sym, limitPx, usdAmt, unitsAmt ->
                        viewModel.confirmBuyOrderFromPopup(
                            symbol = sym,
                            orderType = "LIMIT",
                            usdAmount = usdAmt.takeIf { it > 0.0 },
                            shareUnits = unitsAmt.takeIf { it > 0.0 },
                            limitTargetPriceUsd = limitPx,
                            limitTriggerCondition = "AT_OR_BELOW",
                            trailingStopArmed = buyTicket.defaultTrailingStopEnabled,
                            trailingStopPct = buyTicket.defaultTrailingStopPct,
                            targetGainPct = buyTicket.defaultTargetGainPct,
                            stopLossPct = buyTicket.defaultStopLossPct,
                            holdHorizonTag = buyTicket.defaultHoldMode,
                            isManualOnlyLock = false,
                            fundingSource = buyTicket.fundingSource,
                            reasonNote = "${buyTicket.sourceLabel} Limit Buy Ticket"
                        )
                    },
                    krakenLiveMode = krakenLiveMode,
                    krakenPairSpec = krakenPairSpecs[buyTicket.symbol],
                    feePercent = account.feePercent
                )
            }

            // Flashing White & Red Critical API Error Popup (Kraken API & Cloud API failures)
            val critApiErr = criticalApiErrorPopup
            if (critApiErr != null) {
                CriticalApiErrorPopupDialog(
                    errorAlert = critApiErr,
                    onDismiss = { viewModel.dismissCriticalApiError() },
                    onRetryConnection = {
                        viewModel.dismissCriticalApiError()
                        viewModel.refreshAllMarketQuotes(logEquity = false)
                    }
                )
            }

            // Direct Money -> Crypto Exchange Modal Dialog
            if (showExchangeCryptoModal) {
                ExchangeToCryptoModalDialog(
                    account = account,
                    assetTotals = assetTotals,
                    quotesMap = quotesMap,
                    fxRates = fxRates,
                    onDismiss = { showExchangeCryptoModal = false },
                    onExecuteExchange = { fromCurr, coin, amt ->
                        viewModel.exchangeCashToCrypto(fromCurr, coin, amt)
                    }
                )
            }

            // Full Per-Type In-App & Push Notification Settings Modal
            if (showNotifSettingsModal) {
                NotificationSettingsDialog(
                    prefs = notificationPrefs,
                    onUpdatePrefs = { transform -> viewModel.updateNotificationPreferences(transform) },
                    onSetAllInApp = { enabled -> viewModel.setAllInAppNotificationsEnabled(enabled) },
                    onDismiss = { showNotifSettingsModal = false }
                )
            }

            if (showAiHelpModal) {
                AiAppHelpModal(
                    onDismiss = { showAiHelpModal = false },
                    onRunFullAiScan = {
                        showAiHelpModal = false
                        viewModel.runPortfolioAiCycle(executeTrades = account.autoTradeEnabled)
                    }
                )
            }

            if (showSideMenuModal) {
                SideNavigationMenuDialog(
                    quotesMap = quotesMap,
                    onDismiss = { showSideMenuModal = false },
                    onSelectSection = { section ->
                        showSideMenuModal = false
                        when (section) {
                            "VAULT" -> {
                                showVaultHubScreen = true
                            }
                            "WALLETS_ALLOCATION" -> {
                                showWalletsHubScreen = true
                            }
                            "CRYPTO_BOT" -> {
                                activeTab = PrimaryNavTab.BOTS
                                selectedBotSubTab = BotsHubSubTab.CRYPTO_BOT
                            }
                            "EXPERTS_BOT" -> {
                                activeTab = PrimaryNavTab.BOTS
                                selectedBotSubTab = BotsHubSubTab.EXPERTS_BOT
                            }
                            "CURRENT_PORTFOLIO" -> {
                                activeTab = PrimaryNavTab.BOTS
                                selectedBotSubTab = BotsHubSubTab.CURRENT_PORTFOLIO
                            }
                            "PROMETHEUS_BOT" -> {
                                showPrometheusBotHub = true
                            }
                            "PORTFOLIO_AI" -> {
                                activeTab = PrimaryNavTab.BOTS
                                selectedBotSubTab = BotsHubSubTab.PORTFOLIO_AI
                            }
                            "AI_BOT_WATCHLIST" -> {
                                activeTab = PrimaryNavTab.BOTS
                                selectedBotSubTab = BotsHubSubTab.AI_WATCHLIST
                            }
                            "SCREENER" -> {
                                activeTab = PrimaryNavTab.DISCOVER
                                selectedDiscoverSubTab = "SCREENER"
                            }
                            "ALERTS_NEWS" -> {
                                activeTab = PrimaryNavTab.DISCOVER
                                selectedDiscoverSubTab = "ALERTS_NEWS"
                            }
                            "WATCHLIST" -> {
                                activeTab = PrimaryNavTab.DISCOVER
                                selectedDiscoverSubTab = "WATCHLIST"
                            }
                            "AI_ASSISTANT" -> {
                                showAiHelpModal = true
                            }
                            "TRADE_DESK" -> {
                                activeTab = PrimaryNavTab.INVEST
                            }
                            "MARKETS" -> {
                                activeTab = PrimaryNavTab.INVEST
                            }
                            "SYSTEM_SETTINGS" -> {
                                activeTab = PrimaryNavTab.SYSTEM
                            }
                        }
                    },
                    onQuickBuySymbol = { sym ->
                        showSideMenuModal = false
                        viewModel.openBuyOrderTicket(
                            rawSymbol = sym,
                            sourceLabel = "Hamburger Search",
                            fundingSource = BotFundingSource.DESK
                        )
                    },
                    onOpenSymbolChart = { sym ->
                        showSideMenuModal = false
                        viewModel.openStockDetailWindow(sym)
                    }
                )
            }

            if (showPrometheusCheckInModal) {
                PrometheusCheckInAndDiversifySheet(
                    personality = prometheusPersonality,
                    onRunReflectionCheck = { viewModel.runPrometheusReflectionAndBenchmarkCheck() },
                    onDismiss = { showPrometheusCheckInModal = false }
                )
            }

            // Floating Top Confirmation Notification Banner (pops up immediately on Ask AI / Run Profit Bot)
            val currentToast = actionToast
            LaunchedEffect(currentToast?.id) {
                if (currentToast != null) {
                    delay(5000L)
                    viewModel.dismissActionToast()
                }
            }
            AnimatedVisibility(
                visible = currentToast != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (currentToast != null) {
                    ActionToastOverlayCard(
                        toast = currentToast,
                        onViewDetails = { viewModel.openToastLinkedPopup() },
                        onDismiss = { viewModel.dismissActionToast() },
                        onTurnKillSwitchBackOn = { viewModel.resumeTradingDesk() }
                    )
                }
            }
        }
    }
    }
    }
}
