package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.CloudAvailability
import com.example.data.SyncDiagnostics
import com.example.data.UserAccount
import com.example.service.AutoTradeCoordinator
import com.example.ui.VaultHubScreen
import com.example.ui.PrometheusBotHubScreen
import com.example.ui.WalletsHubScreen
import com.example.ui.OptionsArbitrageScreen
import com.example.ui.TaxLossHarvestingScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AiTradingAssistantKnowledgeBase
import com.example.data.AlertNotificationHelper
import com.example.data.BotFundingSource
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.SupportedCurrency
import com.example.data.configureAppCheck
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.ui.ActionToastOverlayCard
import com.example.ui.BiometricOrPinLockScreen
import com.example.ui.BotsHubScreen
import com.example.ui.BotsHubSubTab
import com.example.ui.BuyOrderPopupDialog
import com.example.ui.CompactDeskInput
import com.example.ui.CriticalApiErrorPopupDialog
import com.example.ui.DeskActionButton
import com.example.ui.DiscoverAndNewsScreen
import com.example.ui.ExchangeToCryptoModalDialog
import com.example.ui.GoogleSignInGateScreen
import com.example.ui.SystemNoticePopupDialog
import com.example.ui.InvestAndPerformanceScreen
import com.example.ui.NotificationSettingsDialog
import com.example.ui.StockDetailWindowDialog
import com.example.ui.SystemAndWalletScreen
import com.example.ui.TradeDashboardScreen
import com.example.ui.TradingViewModel
import com.example.ui.attemptAutoSignIn
import com.example.ui.signOutUser
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.OceanBgApp
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgDock
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PrimaryNavTab(
    val routeId: String,
    val label: String,
    val icon: ImageVector
) {
    DISCOVER("discover", "Watchlist", Icons.Filled.Bookmarks),
    INVEST("invest", "Markets", Icons.Filled.PieChart),
    BOTS("bots", "AI Bots", Icons.Filled.Bolt),
    SYSTEM("system", "Assets", Icons.Filled.AccountBalanceWallet)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        AlertNotificationHelper.ensureChannel(this)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AlphaNodeRootApp()
            }
        }
    }
}

@Composable
fun AlphaNodeRootApp() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var manualSignOutRequested by rememberSaveable { mutableStateOf(false) }
    var sessionCounter by rememberSaveable { mutableIntStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Handled gracefully through AlertNotificationHelper.hasNotificationPermission(context)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AlertNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (nextUser != null) {
                manualSignOutRequested = false
            }
            if (nextUser?.uid != currentUser?.uid) {
                sessionCounter++
            }
            currentUser = nextUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(currentUser, manualSignOutRequested) {
        if (currentUser == null && !manualSignOutRequested) {
            attemptAutoSignIn(context) {
                manualSignOutRequested = false
                currentUser = Firebase.auth.currentUser
            }
        }
    }

    val user = currentUser
    if (user == null) {
        GoogleSignInGateScreen(
            onSignInSuccess = {
                manualSignOutRequested = false
                sessionCounter++
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid, sessionCounter) {
            val sessionStoreOwner = remember(user.uid, sessionCounter) {
                object : ViewModelStoreOwner {
                    override val viewModelStore: ViewModelStore = ViewModelStore()
                }
            }
            DisposableEffect(sessionStoreOwner) {
                onDispose {
                    sessionStoreOwner.viewModelStore.clear()
                }
            }
            CompositionLocalProvider(LocalViewModelStoreOwner provides sessionStoreOwner) {
                val viewModel: TradingViewModel = viewModel(
                    viewModelStoreOwner = sessionStoreOwner,
                    key = "${user.uid}_$sessionCounter",
                    factory = TradingViewModel.provideFactory(context)
                )
                AlphaNodeAuthenticatedTerminal(
                    viewModel = viewModel,
                    userEmail = user.email ?: user.displayName ?: "Cloud Trader",
                    onSignOut = {
                        manualSignOutRequested = true
                        AutoTradeCoordinator.stopService(context)
                        coroutineScope.launch {
                            signOutUser(context)
                            currentUser = null
                            sessionCounter++
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun AlphaNodeSecurityAndHubGate(
    ownerUid: String?,
    account: UserAccount,
    accountAvailability: CloudAvailability,
    sessionUnlocked: Boolean,
    showOptionsArbitrage: Boolean,
    showTaxLossHarvesting: Boolean,
    showWalletsHub: Boolean,
    showPrometheusBotHub: Boolean,
    showVaultHub: Boolean,
    onUnlocked: () -> Unit,
    optionsHubContent: @Composable () -> Unit,
    taxHubContent: @Composable () -> Unit,
    walletsHubContent: @Composable () -> Unit,
    prometheusHubContent: @Composable () -> Unit,
    vaultHubContent: @Composable () -> Unit,
    mainContent: @Composable () -> Unit
) {
    val anySecondaryHubOpen = showOptionsArbitrage ||
        showTaxLossHarvesting ||
        showWalletsHub ||
        showPrometheusBotHub ||
        showVaultHub

    if (account.biometricLockEnabled && !sessionUnlocked) {
        BiometricOrPinLockScreen(
            ownerUid = ownerUid,
            onUnlocked = onUnlocked
        )
        return
    }

    if (!sessionUnlocked && accountAvailability == CloudAvailability.LOADING && anySecondaryHubOpen) {
        Surface(
            color = OceanBgApp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("security_loading_gate")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = SeafoamCyan)
                    Text(
                        text = "Verifying Desk Security...",
                        style = MaterialTheme.typography.titleMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Checking lock state before opening protected hubs",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
        return
    }

    when {
        showOptionsArbitrage -> optionsHubContent()
        showTaxLossHarvesting -> taxHubContent()
        showWalletsHub -> walletsHubContent()
        showPrometheusBotHub -> prometheusHubContent()
        showVaultHub -> vaultHubContent()
        else -> mainContent()
    }
}

@Composable
private fun AlphaNodeAuthenticatedTerminal(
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
    val lastWeeklyVaultAssessEpochSec by viewModel.lastWeeklyVaultAssessEpochSec.collectAsStateWithLifecycle()
    val aiBotWatchlist by viewModel.aiBotWatchlist.collectAsStateWithLifecycle()
    val activeBuyOrderTicket by viewModel.activeBuyOrderTicket.collectAsStateWithLifecycle()
    val criticalApiErrorPopup by viewModel.criticalApiErrorPopup.collectAsStateWithLifecycle()
    val isResettingPortfolio by viewModel.isResettingPortfolio.collectAsStateWithLifecycle()
    val isUpdatingLiveMode by viewModel.isUpdatingLiveMode.collectAsStateWithLifecycle()
    val krakenCredentialsConfigured by viewModel.krakenCredentialsConfigured.collectAsStateWithLifecycle()
    val krakenTransportStatus by viewModel.krakenTransportStatus.collectAsStateWithLifecycle()
    val krakenPairSpecs by viewModel.krakenPairSpecs.collectAsStateWithLifecycle()
    val lastKrakenWalletSyncLabel by viewModel.lastKrakenWalletSyncLabel.collectAsStateWithLifecycle()
    val prometheusReportResetEpochMs by viewModel.prometheusReportResetEpochMs.collectAsStateWithLifecycle()
    val accountAvailability by viewModel.accountAvailability.collectAsStateWithLifecycle()
    val savedWorkerUrl by viewModel.savedWorkerUrl.collectAsStateWithLifecycle()
    val workerConfigProbeState by viewModel.workerConfigProbeState.collectAsStateWithLifecycle()
    val networkSweepState by viewModel.networkSweepState.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(PrimaryNavTab.BOTS) }
    var selectedBotSubTab by rememberSaveable { mutableStateOf(BotsHubSubTab.CRYPTO_BOT) }
    var selectedDiscoverSubTab by rememberSaveable { mutableStateOf("WATCHLIST") }
    var showVaultHubScreen by rememberSaveable { mutableStateOf(false) }
    var showPrometheusBotHub by rememberSaveable { mutableStateOf(false) }
    var showWalletsHubScreen by rememberSaveable { mutableStateOf(false) }
    var showOptionsArbitrageScreen by rememberSaveable { mutableStateOf(false) }
    var showTaxLossHarvestingScreen by rememberSaveable { mutableStateOf(false) }

    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

    AlphaNodeSecurityAndHubGate(
        ownerUid = viewModel.boundUid ?: account.userId,
        account = account,
        accountAvailability = accountAvailability,
        sessionUnlocked = sessionUnlocked,
        showOptionsArbitrage = showOptionsArbitrageScreen,
        showTaxLossHarvesting = showTaxLossHarvestingScreen,
        showWalletsHub = showWalletsHubScreen,
        showPrometheusBotHub = showPrometheusBotHub,
        showVaultHub = showVaultHubScreen,
        onUnlocked = { viewModel.unlockSession() },
        optionsHubContent = {
            OptionsArbitrageScreen(
                account = account,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onNavigateBack = { showOptionsArbitrageScreen = false }
            )
        },
        taxHubContent = {
            TaxLossHarvestingScreen(
                account = account,
                positions = positions,
                quotesMap = quotesMap,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onHarvestLosses = {
                    positions.filter { pos ->
                        val quote = quotesMap[pos.symbol]
                        SyncDiagnostics.isProviderQuote(quote) &&
                            (quote!!.priceUsd - pos.entryPriceUsd) * pos.quantity < 0.0
                    }.forEach { pos ->
                        viewModel.executeSellPercentage(pos.symbol, 100.0)
                    }
                },
                onNavigateBack = { showTaxLossHarvestingScreen = false },
                trades = trades,
                onCaptureDailySnapshot = { viewModel.captureDailyEquityAndTaxSnapshot(force = true) }
            )
        },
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
                onSyncKrakenBalances = { viewModel.syncKrakenLiveBalances() }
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
                }
            )
        },
        vaultHubContent = {
            VaultHubScreen(
                account = account,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                weeklyVaultAssessment = AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
                    account = account,
                    positions = positions,
                    quotesMap = quotesMap,
                    trades = trades,
                    lastAssessedEpochSec = lastWeeklyVaultAssessEpochSec
                ),
                onTransferFromVault = { amt: Double, curr: SupportedCurrency, confirmed: Boolean, pin: String ->
                    viewModel.transferFromVaultToWallet(amt, curr, confirmed, pin)
                },
                onTransferWalletToVault = { amt: Double, curr: SupportedCurrency ->
                    viewModel.transferWalletToVault(amt, curr)
                },
                onTransferVaultToOutside = { amt: Double, destName: String, destMethod: String ->
                    viewModel.transferVaultToOutsideSavings(amt, destName, destMethod)
                },
                onRunWeeklyVaultAssessmentNow = {
                    viewModel.runWeeklyVaultAiAssessment(fromAutoSchedule = false)
                },
                onApplyWeeklyVaultReinvestPlan = {
                    viewModel.applyWeeklyVaultAiReinvestPlan()
                },
                onSetVaultReservePct = { pct: Double ->
                    viewModel.setVaultReservePct(pct)
                },
                onNavigateBack = {
                    showVaultHubScreen = false
                }
            )
        }
    ) {

    val totalCashUsd = remember(account, fxRates) {
        viewModel.totalCashInUsd(account, fxRates)
    }
    val totalHoldingsUsd = remember(positions, quotesMap) {
        viewModel.totalHoldingsInUsd(positions, quotesMap)
    }
    val totalEquityUsd = totalCashUsd + totalHoldingsUsd

    val screenerItems = remember(quotesMap) {
        viewModel.buildScreenerItems()
    }
    val livePnlSummary = remember(account, positions, trades, equityHistory, quotesMap, totalEquityUsd) {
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
    val assetTotals = remember(account, positions, trades, quotesMap, fxRates) {
        viewModel.computeAccountAssetTotals(
            account = account,
            positions = positions,
            quotes = quotesMap,
            fxRates = fxRates,
            trades = trades
        )
    }
    var showExchangeCryptoModal by remember { mutableStateOf(false) }
    var showNotifSettingsModal by remember { mutableStateOf(false) }
    var showAiHelpModal by remember { mutableStateOf(false) }
    var showSideMenuModal by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp),
        containerColor = OceanBgApp,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OceanBgApp)
                    .statusBarsPadding()
                    .padding(top = 18.dp, bottom = 4.dp, start = 10.dp, end = 10.dp)
            ) {
                // Top Header Bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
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
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { showSideMenuModal = true }
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                                    .testTag("top_menu_hamburger_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = "Side Navigation Menu",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "AverageJoeTrading",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(IndigoPrimary.copy(alpha = 0.25f))
                                    .border(1.dp, IndigoPrimary, RoundedCornerShape(6.dp))
                                    .clickable {
                                        val entries = SupportedCurrency.entries
                                        val nextIdx = (entries.indexOf(displayCurrency) + 1) % entries.size
                                        viewModel.setDisplayCurrency(entries[nextIdx])
                                    }
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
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
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(modeBadgeColor)
                                    .clickable { viewModel.toggleKrakenLiveMode() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("top_kraken_mode_badge")
                            ) {
                                Text(
                                    text = modeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (alwaysOnServiceEnabled) EmeraldGreen.copy(alpha = 0.22f)
                                        else OceanBgCardAlt
                                    )
                                    .border(
                                        1.dp,
                                        if (alwaysOnServiceEnabled) EmeraldGreen else OceanBorderSubtle,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { viewModel.toggleAlwaysOnService() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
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
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (notificationPrefs.masterInAppPopups) IndigoPrimary.copy(alpha = 0.25f)
                                        else OceanBgCardAlt
                                    )
                                    .border(
                                        1.dp,
                                        if (notificationPrefs.masterInAppPopups) SeafoamCyan.copy(alpha = 0.7f) else OceanBorderSubtle,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { showNotifSettingsModal = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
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

                Spacer(modifier = Modifier.height(4.dp))

                // Webull Live Benchmark Indices Ticker Strip (S&P 500, NASDAQ, Russell 2K, BTC, ETH, NVDA)
                WebullMarketTickerStrip(
                    quotesMap = quotesMap,
                    onOpenStockDetail = { sym -> viewModel.openStockDetailWindow(sym) }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Persistent Account Totals Strip (Unified Wallet Cash | Crypto Bot | Expert/Stocks | Net P/L | + Crypto)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        .testTag("top_account_totals_strip")
                ) {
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

                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .clickable { activeTab = PrimaryNavTab.INVEST }
                                .testTag("top_net_pnl_cell")
                        ) {
                            Text(
                                text = "NET GAIN/LOSS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (livePnlSummary.netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatSignedCurrency(livePnlSummary.netTotalPnlUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (livePnlSummary.netTotalPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Real ${FormatUtils.formatSignedCurrency(livePnlSummary.realizedPnlUsd, displayCurrency, fxRates)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SeafoamCyan)
                                .clickable { showExchangeCryptoModal = true }
                                .padding(horizontal = 7.dp, vertical = 6.dp)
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
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Persistent Execution Control Bar: AUTO | RUN AI | SYNC | KILL/UNLOCK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DeskActionButton(
                        label = if (account.autoTradeEnabled) "AUTO: ON" else "AUTO: OFF",
                        bgColor = if (account.autoTradeEnabled) EmeraldGreen else OceanBgCardAlt,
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
                }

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

                if (notificationPrefs.topNotificationBanner) {
                    Spacer(modifier = Modifier.height(4.dp))

                    // Compact Tappable Status / Notification Ticker Bar (opens full closable window)
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = OceanBgCardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(9.dp))
                            .clickable { viewModel.openCurrentBannerAsPopup() }
                            .testTag("top_status_banner_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 5.dp),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(IndigoPrimary.copy(alpha = 0.25f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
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
                color = OceanBgDock,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(58.dp),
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
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (isSelected) IndigoPrimary else SlateTextSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) IndigoPrimary else SlateTextSecondary,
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
                        lastWeeklyVaultAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                        onRunWeeklyVaultAssessmentNow = { viewModel.runWeeklyVaultAiAssessment(fromAutoSchedule = false) },
                        onApplyWeeklyVaultReinvestPlan = { viewModel.applyWeeklyVaultAiReinvestPlan() },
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
                        onExecuteDividendReinvestmentPlan = { plan -> viewModel.executeDividendReinvestmentPlan(plan) }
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
                        onCaptureDailySnapshot = { viewModel.captureDailyEquityAndTaxSnapshot(force = true) }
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
                        lastWeeklyVaultAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                        onRunWeeklyVaultAssessmentNow = { viewModel.runWeeklyVaultAiAssessment(fromAutoSchedule = false) },
                        onApplyWeeklyVaultReinvestPlan = { viewModel.applyWeeklyVaultAiReinvestPlan() },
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
                        onRunAllNetworkEndpointsTest = { url, token -> viewModel.runAllNetworkEndpointsTest(url, token) }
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
                    }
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
                    krakenPairSpec = krakenPairSpecs[buyTicket.symbol]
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
                            "OPTIONS_ARBITRAGE" -> {
                                showOptionsArbitrageScreen = true
                            }
                            "TAX_LOSS_HARVESTING" -> {
                                showTaxLossHarvestingScreen = true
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiAppHelpModal(
    onDismiss: () -> Unit,
    onRunFullAiScan: () -> Unit
) {
    var selectedQuestion by remember { mutableStateOf("What is a stop loss?") }
    var currentAnswer by remember(selectedQuestion) {
        mutableStateOf(AiTradingAssistantKnowledgeBase.answerQuestion(selectedQuestion))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = "All-In-One AI Assistant",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "AI Assistant & App Knowledge Base",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "WHAT THE AI BOTS DO:",
                    style = MaterialTheme.typography.labelLarge,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• Crypto Bot (Dual Long Holds & Quick Sells): Autonomous scalping, swing trading, and long-hold crypto execution reporting directly to Master Prometheus.\n• Deep Learning Agent: Autonomous equities & ETF neural strategist with institutional Wall Street discipline reporting live telemetry to Master Prometheus.\n• 24/7 Auto-AI & Prometheus Core: 16-feature Deep Learning behavior analysis (12 widened human psychology parameters) + 20 external intelligence resources, dual-bot consensus validation, and automated portfolio cycles. AI bots can never reset your portfolio or add money to your account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "APP TRADING Q&A (TAP TO LEARN):",
                    style = MaterialTheme.typography.labelLarge,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AiTradingAssistantKnowledgeBase.POPULAR_QUESTIONS.forEach { qText ->
                        val isSel = selectedQuestion == qText
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) SeafoamCyan else OceanBgCardAlt)
                                .border(1.dp, if (isSel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedQuestion = qText
                                    currentAnswer = AiTradingAssistantKnowledgeBase.answerQuestion(qText)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = qText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = currentAnswer.question,
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "⚡ ${currentAnswer.shortAnswer}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentAnswer.detailedExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "💡 Takeaway: ${currentAnswer.keyTakeaway}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = "RUN AI SCAN NOW",
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = onRunFullAiScan,
                modifier = Modifier.testTag("ai_help_run_scan_button")
            )
        },
        dismissButton = {
            DeskActionButton(
                label = "GOT IT",
                bgColor = IndigoPrimary,
                onClick = onDismiss,
                modifier = Modifier.testTag("ai_help_close_button")
            )
        }
    )
}

private data class HamburgerMenuEntry(
    val sectionKey: String,
    val label: String,
    val subtitle: String,
    val keywords: String,
    val bgColor: Color,
    val textColor: Color,
    val testTagId: String,
    val isIndentedUnderAiControl: Boolean = false
)

@Composable
private fun SideNavigationMenuDialog(
    quotesMap: Map<String, MarketQuoteSummary>,
    onDismiss: () -> Unit,
    onSelectSection: (String) -> Unit,
    onQuickBuySymbol: (String) -> Unit,
    onOpenSymbolChart: (String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var aiControlExpanded by rememberSaveable { mutableStateOf(true) }

    val allMenuEntries = remember {
        listOf(
            HamburgerMenuEntry(
                sectionKey = "PROMETHEUS_BOT",
                label = "🏛️ PROMETHEUS BOT (Elite Stock & Crypto Investor)",
                subtitle = "Ray Dalio, Buffett & Crypto Whale Wisdom • Elite Multi-Asset Tycoon Core",
                keywords = "prometheus bot elite investor stock crypto dalio buffett tycoon",
                bgColor = IndigoPrimary,
                textColor = SeafoamCyan,
                testTagId = "side_menu_prometheus_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "VAULT",
                label = "🔒 LOCKED GAINS VAULT (60% Savings)",
                subtitle = "Non-Tradable Safe Harbor & 60% Trade Profit Skim",
                keywords = "vault savings locked gains 60 skimreserve protect profit",
                bgColor = OceanBgCardAlt,
                textColor = EmeraldGreen,
                testTagId = "side_menu_vault"
            ),
            HamburgerMenuEntry(
                sectionKey = "PORTFOLIO_AI",
                label = "🤖 ALL AI CONTROL",
                subtitle = "24/7 Autopilot, Prometheus Behavior & Portfolio Hub",
                keywords = "ai control autopilot prometheus full control neural",
                bgColor = IndigoPrimary,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_ai_control"
            ),
            HamburgerMenuEntry(
                sectionKey = "CURRENT_PORTFOLIO",
                label = "↳ 📊 PORTFOLIO (Wallet Control & Reset Portfolio)",
                subtitle = "Only UI for Wallet Control, Starting Balance & Fresh Start Reset",
                keywords = "portfolio wallet control reset fresh start cash balance money",
                bgColor = OceanBgCardAlt,
                textColor = EmeraldGreen,
                testTagId = "side_menu_portfolio",
                isIndentedUnderAiControl = true
            ),
            HamburgerMenuEntry(
                sectionKey = "AI_BOT_WATCHLIST",
                label = "👁️ PROMETHEUS & AI BOT WATCHLIST",
                subtitle = "Mainstream AI Discovery Table • High-Upside Stocks & Crypto (30s Updates)",
                keywords = "prometheus ai bot watchlist table discovery fractional upside candidates",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_ai_bot_watchlist"
            ),

            HamburgerMenuEntry(
                sectionKey = "SCREENER",
                label = "🔍 MARKET SCREENER & AUTO-INVEST",
                subtitle = "Momentum Screener, Top 10 AI Scan & Dual-Bot Auto-Invest",
                keywords = "screener market scan top 10 momentum auto invest buy",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_screener"
            ),
            HamburgerMenuEntry(
                sectionKey = "ALERTS_NEWS",
                label = "📰 ALERTS & NEWS",
                subtitle = "Price/RSI Alerts & 20-Source Real-Time Market News Feed",
                keywords = "alerts news headlines price rsi notifications",
                bgColor = OceanBgCardAlt,
                textColor = HoneyAmber,
                testTagId = "side_menu_alerts_news"
            ),
            HamburgerMenuEntry(
                sectionKey = "CRYPTO_BOT",
                label = "🪙 CRYPTO BOT (Long Holds & Quick Sells)",
                subtitle = "Dual Long-Hold & Quick-Sell Kraken Autonomous Crypto Engine",
                keywords = "crypto bot long hold quick sell scalp swing kraken bitcoin",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_crypto_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "EXPERTS_BOT",
                label = "🧠 DEEP LEARNING AGENT",
                subtitle = "Autonomous Equities & ETF Neural Agent Reporting to Prometheus",
                keywords = "deep learning agent dl bot stocks etf prometheus neural",
                bgColor = OceanBgCardAlt,
                textColor = HoneyAmber,
                testTagId = "side_menu_expert_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "WATCHLIST",
                label = "⭐ WATCHLIST",
                subtitle = "Live 1-Minute Watchlist with One-Tap Buy Popup",
                keywords = "watchlist favorites tracked stocks crypto",
                bgColor = OceanBgCardAlt,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_watchlist"
            ),
            HamburgerMenuEntry(
                sectionKey = "TRADE_DESK",
                label = "⚡ TRADING DESK",
                subtitle = "Main Order Execution, Trailing Stops & Prometheus Neural Card",
                keywords = "trade desk buy sell limit trailing stop",
                bgColor = OceanBgCardAlt,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_trade_desk"
            ),
            HamburgerMenuEntry(
                sectionKey = "OPTIONS_ARBITRAGE",
                label = "📈 OPTIONS VOLATILITY & THETA ENGINE",
                subtitle = "Institutional Straddles, Iron Condors & Delta-Neutral Arbitrage",
                keywords = "options volatility theta arbitrage straddle iron condor delta neutral",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_options_arbitrage"
            ),
            HamburgerMenuEntry(
                sectionKey = "TAX_LOSS_HARVESTING",
                label = "📉 AUTONOMOUS TAX-LOSS HARVESTING",
                subtitle = "Offset Capital Gains & Automatically Sweep Freed Principal to Vault",
                keywords = "tax loss harvesting offset capital gains losses vault",
                bgColor = OceanBgCardAlt,
                textColor = CoralRed,
                testTagId = "side_menu_tax_loss_harvesting"
            ),

            HamburgerMenuEntry(
                sectionKey = "SYSTEM_SETTINGS",
                label = "⚙️ SYSTEM & API KEYS",
                subtitle = "Kraken Live Keys, FX Currency Converter & Risk Guardrails",
                keywords = "system settings api keys kraken risk security",
                bgColor = OceanBgCardAlt,
                textColor = SlateTextSecondary,
                testTagId = "side_menu_system"
            )
        )
    }

    val cleanQuery = searchQuery.trim()
    val filteredEntries = remember(cleanQuery, aiControlExpanded) {
        if (cleanQuery.isBlank()) {
            allMenuEntries.filter { !it.isIndentedUnderAiControl || aiControlExpanded }
        } else {
            allMenuEntries.filter { entry ->
                entry.label.contains(cleanQuery, ignoreCase = true) ||
                    entry.subtitle.contains(cleanQuery, ignoreCase = true) ||
                    entry.keywords.contains(cleanQuery, ignoreCase = true)
            }
        }
    }

    val matchingAssets = remember(cleanQuery) {
        if (cleanQuery.isBlank()) {
            emptyList()
        } else {
            MarketCatalog.ALL_ASSETS.filter { asset ->
                asset.symbol.contains(cleanQuery, ignoreCase = true) ||
                    asset.name.contains(cleanQuery, ignoreCase = true) ||
                    asset.category.contains(cleanQuery, ignoreCase = true)
            }.take(5)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Navigation Menu",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Hamburger Menu & Search",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactDeskInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search features, wallet reset, screener, news, or tickers...",
                    isNumber = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hamburger_search_input")
                )

                if (matchingAssets.isNotEmpty()) {
                    Text(
                        text = "MATCHING STOCKS & CRYPTO:",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    matchingAssets.forEach { asset ->
                        val quote = quotesMap[asset.symbol]
                        val hasLive = SyncDiagnostics.isProviderQuote(quote)
                        val pxLabel = if (hasLive) {
                            FormatUtils.formatPriceUsd(quote!!.priceUsd)
                        } else {
                            "NO LIVE QUOTE"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgCardAlt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${asset.symbol} • ${asset.name}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${asset.category} • $pxLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasLive) SeafoamCyan else HoneyAmber
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DeskActionButton(
                                        label = "BUY",
                                        bgColor = EmeraldGreen,
                                        textColor = Color(0xFF04141C),
                                        onClick = { onQuickBuySymbol(asset.symbol) },
                                        modifier = Modifier.testTag("hamburger_buy_${asset.symbol}")
                                    )
                                    DeskActionButton(
                                        label = "CHART",
                                        bgColor = IndigoPrimary,
                                        onClick = { onOpenSymbolChart(asset.symbol) },
                                        modifier = Modifier.testTag("hamburger_chart_${asset.symbol}")
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }

                Text(
                    text = "APP SECTIONS (Portfolio under AI Control is the only Wallet/Reset UI):",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )

                filteredEntries.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (entry.isIndentedUnderAiControl) 14.dp else 0.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(entry.bgColor)
                            .border(
                                width = if (entry.isIndentedUnderAiControl) 1.5.dp else 1.dp,
                                color = if (entry.isIndentedUnderAiControl) EmeraldGreen else OceanBorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (entry.sectionKey == "PORTFOLIO_AI") {
                                    aiControlExpanded = true
                                }
                                onSelectSection(entry.sectionKey)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag(entry.testTagId)
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = entry.textColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = entry.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.bgColor == IndigoPrimary) SnowTextPrimary.copy(alpha = 0.85f) else SlateTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = "CLOSE",
                bgColor = IndigoPrimary,
                onClick = onDismiss,
                modifier = Modifier.testTag("side_menu_close_button")
            )
        },
        dismissButton = {}
    )
}

@Composable
fun WebullMarketTickerStrip(
    quotesMap: Map<String, MarketQuoteSummary>,
    onOpenStockDetail: (String) -> Unit
) {
    val benchmarks = listOf(
        Pair("SPY", "S&P 500"),
        Pair("QQQ", "NASDAQ"),
        Pair("IWM", "Russell 2K"),
        Pair("BTC", "Bitcoin"),
        Pair("ETH", "Ethereum"),
        Pair("NVDA", "NVIDIA")
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((sym, name) in benchmarks) {
            val q = quotesMap[sym]
            val hasLive = SyncDiagnostics.isProviderQuote(q)
            val chg = q?.change24hPct ?: 0.0
            val isPos = chg >= 0.0
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onOpenStockDetail(sym) }
                    .testTag("ticker_strip_$sym")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = sym,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SnowTextPrimary
                        )
                        Text(
                            text = name,
                            fontSize = 9.sp,
                            color = SlateTextSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (hasLive) FormatUtils.formatPriceUsd(q!!.priceUsd) else "NO LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasLive) SnowTextPrimary else HoneyAmber
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        !hasLive -> HoneyAmber.copy(alpha = 0.28f)
                                        isPos -> EmeraldGreen
                                        else -> CoralRed
                                    }
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (hasLive) "${if (isPos) "+" else ""}${"%.2f".format(chg)}%" else "SIM/UNPRICED",
                                fontSize = 9.sp,
                                color = if (hasLive) Color.White else HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

