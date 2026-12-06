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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
    TRADE("trade", "Trade", Icons.Filled.ShowChart),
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
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(currentUser) {
        if (currentUser == null) {
            attemptAutoSignIn(context) {
                currentUser = Firebase.auth.currentUser
            }
        }
    }

    val user = currentUser
    if (user == null) {
        GoogleSignInGateScreen(
            onSignInSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            val viewModel: TradingViewModel = viewModel(
                key = user.uid,
                factory = TradingViewModel.provideFactory(context)
            )
            AlphaNodeAuthenticatedTerminal(
                viewModel = viewModel,
                userEmail = user.email ?: user.displayName ?: "Cloud Trader",
                onSignOut = {
                    coroutineScope.launch {
                        signOutUser(context)
                        currentUser = null
                    }
                }
            )
        }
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

    var activeTab by remember { mutableStateOf(PrimaryNavTab.TRADE) }
    var selectedBotSubTab by remember { mutableStateOf(BotsHubSubTab.CRYPTO_BOT) }

    if (account.biometricLockEnabled && !sessionUnlocked) {
        BiometricOrPinLockScreen(
            onUnlocked = { viewModel.unlockSession() }
        )
        return
    }

    if (activeTab != PrimaryNavTab.TRADE) {
        BackHandler {
            activeTab = PrimaryNavTab.TRADE
        }
    }

    val displayCurrency = remember(account.displayCurrency) {
        SupportedCurrency.fromCode(account.displayCurrency)
    }

    val totalCashUsd = remember(account, fxRates) {
        viewModel.totalCashInUsd(account, fxRates)
    }
    val totalHoldingsUsd = remember(positions, quotesMap) {
        viewModel.totalHoldingsInUsd(positions, quotesMap)
    }
    val totalEquityUsd = totalCashUsd + account.lockedGainsVaultUsd + totalHoldingsUsd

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
            botLabel = "Expert Bot",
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
                            Text(
                                text = FormatUtils.formatCurrency(totalEquityUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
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
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(SeafoamCyan.copy(alpha = 0.2f))
                                    .border(
                                        1.dp,
                                        SeafoamCyan,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { showAiHelpModal = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("top_ai_help_assistant_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SmartToy,
                                    contentDescription = "AI Assistant Help Guide",
                                    tint = SeafoamCyan,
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

                // Persistent Account Totals Strip (Crypto | Normal Stocks | Cash | + Crypto)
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
                                    selectedBotSubTab = BotsHubSubTab.CRYPTO_BOT
                                    activeTab = PrimaryNavTab.BOTS
                                }
                                .testTag("top_crypto_totals_cell")
                        ) {
                            Text(
                                text = "CRYPTO (${assetTotals.cryptoHeldCount})",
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
                                .clickable { activeTab = PrimaryNavTab.INVEST }
                                .testTag("top_stocks_totals_cell")
                        ) {
                            Text(
                                text = "STOCKS (${assetTotals.stockHeldCount})",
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
                                .weight(0.9f)
                                .clickable { activeTab = PrimaryNavTab.SYSTEM }
                        ) {
                            Text(
                                text = "CASH",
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
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.85f)
                                .clickable { activeTab = PrimaryNavTab.SYSTEM }
                                .testTag("top_locked_vault_cell")
                        ) {
                            Text(
                                text = "30% VAULT",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatCurrency(account.lockedGainsVaultUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.labelMedium,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold,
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
                        if (tab == PrimaryNavTab.TRADE) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 6.dp)
                                    .testTag("nav_tab_trade")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                colors = if (isSelected) {
                                                    listOf(IndigoPrimary, Color(0xFF0052E0))
                                                } else {
                                                    listOf(IndigoPrimary.copy(alpha = 0.85f), OceanBgCardAlt)
                                                }
                                            )
                                        )
                                        .border(
                                            1.5.dp,
                                            if (isSelected) SeafoamCyan else IndigoPrimary.copy(alpha = 0.6f),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = "Trade",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = "Trade",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) IndigoPrimary else SnowTextPrimary
                                )
                            }
                        } else {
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                PrimaryNavTab.TRADE -> {
                    TradeDashboardScreen(
                        account = account,
                        positions = positions,
                        quotesMap = quotesMap,
                        dlTelemetryMap = dlTelemetryMap,
                        selectedDlSymbol = selectedDlSymbol,
                        next1mRefreshSec = next1mRefreshSec,
                        last1mSyncLabel = last1mSyncLabel,
                        equityHistory = equityHistory,
                        fxRates = fxRates,
                        advisorHeadline = advisorHeadline,
                        sortMode = sortMode,
                        isAiBusy = isAiBusy,
                        totalCashUsd = totalCashUsd,
                        totalHoldingsUsd = totalHoldingsUsd,
                        totalEquityUsd = totalEquityUsd,
                        onCycleSort = { viewModel.cycleSortMode() },
                        onAddSymbol = { sym -> viewModel.addSymbolToPortfolio(sym) },
                        onRemoveSymbol = { sym -> viewModel.removeSymbolFromPortfolio(sym) },
                        onExecuteBuy = { sym, usd, units, trail ->
                            viewModel.executeBuyOrder(
                                rawSymbol = sym,
                                customUsdAmount = usd,
                                customUnits = units,
                                trailingStopPctOverride = trail
                            )
                        },
                        onExecuteSell = { sym, usd, units, sellAll ->
                            viewModel.executeSellOrder(
                                rawSymbol = sym,
                                customUsdAmount = usd,
                                customUnits = units,
                                sellAll = sellAll
                            )
                        },
                        onArmTrailingStop = { sym, trail ->
                            viewModel.armTrailingStopOnPosition(sym, trail)
                        },
                        onAskAi = { sym -> viewModel.askGeminiForSymbol(sym) },
                        onSelectDlSymbol = { sym -> viewModel.selectDlSymbol(sym) },
                        onTrainAndDecideDl = { sym ->
                            viewModel.runDeepLearningAgentForSymbol(sym, fuseWithGemini = true)
                        },
                        onExecuteDlSignal = { sym ->
                            viewModel.executeDeepLearningAgentSignal(sym)
                        },
                        onOpenStockDetail = { sym ->
                            viewModel.openStockDetailWindow(sym)
                        },
                        onApplyExitRules = { trailEn, trailPct, slPct, autoSellEn, tpPct ->
                            viewModel.applyExitRules(trailEn, trailPct, slPct, autoSellEn, tpPct)
                        },
                        onSetCustomTrail = { sym, pct ->
                            viewModel.setPositionTrailingStop(sym, pct)
                        },
                        onSetCustomStopLoss = { sym, pct ->
                            viewModel.setPositionStopLoss(sym, pct)
                        },
                        onOpenAdvisorPopup = { viewModel.openCurrentBannerAsPopup() },
                        assetTotals = assetTotals,
                        onOpenExchangeCrypto = { showExchangeCryptoModal = true },
                        limitOrders = limitOrders,
                        onPlaceLimitOrder = { sym, side, cond, targetPx, usd, units, sellAll, trailPct ->
                            viewModel.placeTargetLimitOrder(
                                rawSymbol = sym,
                                side = side,
                                triggerCondition = cond,
                                targetPriceUsd = targetPx,
                                orderUsdAmount = usd,
                                orderUnits = units,
                                sellAll = sellAll,
                                trailingStopPct = trailPct
                            )
                        },
                        onToggleLimitOrder = { order -> viewModel.toggleLimitOrderStatus(order) },
                        onDeleteLimitOrder = { id -> viewModel.deleteLimitOrder(id) },
                        deskGrowthHorizon = deskGrowthHorizon,
                        onSelectDeskGrowthHorizon = { opt -> viewModel.setDeskGrowthHorizon(opt) },
                        trades = trades,
                        onOpenWatchlistTab = { activeTab = PrimaryNavTab.DISCOVER },
                        fullAiControlEnabled = fullAiControlEnabled,
                        onToggleFullAiControl = { enabled -> viewModel.setFullAiControlEnabled(enabled) },
                        onRunPreAssessmentAndExecuteNow = { viewModel.runPreAssessmentFullControlSweepNow() },
                        lastWeeklyVaultAssessEpochSec = lastWeeklyVaultAssessEpochSec,
                        onTrainAndActOnAssessmentNow = { sym -> viewModel.runTrainingAiAndActOnAssessmentNow(sym) },
                        onRunWeeklyVaultAssessmentNow = { viewModel.runWeeklyVaultAiAssessment(fromAutoSchedule = false) },
                        onApplyWeeklyVaultReinvestPlan = { viewModel.applyWeeklyVaultAiReinvestPlan() },
                        onSellPercentage = { sym, pct ->
                            viewModel.executeSellPercentage(sym, pct)
                        },
                        onSetTargetGain = { sym, pct ->
                            viewModel.setPositionTargetGain(sym, pct)
                        }
                    )
                }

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
                        onToggleCryptoPair = { sym -> viewModel.toggleCryptoPair(sym) },
                        onRunCryptoBotNow = { viewModel.runCryptoFastBotCycle(fromTimer = false) },
                        onQuickBuyCrypto = { sym, usd ->
                            viewModel.executeBuyOrder(
                                rawSymbol = sym,
                                customUsdAmount = usd,
                                trailingStopPctOverride = cryptoBotConfig.trailingStopPct,
                                reason = "[CRYPTO-BOT] Manual fast scalp buy"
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
                            viewModel.executeFractionalBuyFromWatchlist(sym, amt, source)
                        }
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
                            viewModel.executeBuyOrder(
                                rawSymbol = sym,
                                customUnits = 0.25,
                                reason = "1M Holdings quick +0.25 fractional buy"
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
                        assetTotals = assetTotals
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
                            viewModel.executeBuyOrder(
                                rawSymbol = sym,
                                customUnits = 0.25,
                                reason = "Watchlist quick 0.25 share buy + trailing stop"
                            )
                        },
                        onAskAi = { sym ->
                            viewModel.askGeminiForSymbol(sym)
                        },
                        onOpenStockDetail = { sym ->
                            viewModel.openStockDetailWindow(sym)
                        },
                        onRunScreenerAiScan = { viewModel.runScreenerAiScan() },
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
                        onRemoveSymbol = { sym -> viewModel.removeSymbolFromPortfolio(sym) }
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
                        onSaveRiskSettings = { minConf, minRr, riskPct, feePct, maxBuy, maxSell, dailyLoss, pushEn, bioEn ->
                            viewModel.updateRiskAndSystemSettings(
                                minConfidence = minConf,
                                minRrRatio = minRr,
                                riskPerTradePct = riskPct,
                                feePercent = feePct,
                                maxBuyTrade = maxBuy,
                                maxSellTrade = maxSell,
                                dailyLossLimit = dailyLoss,
                                pushAlertsEnabled = pushEn,
                                biometricLockEnabled = bioEn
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
                        onApplyWeeklyVaultReinvestPlan = { viewModel.applyWeeklyVaultAiReinvestPlan() }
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
                        viewModel.executeBuyOrder(
                            rawSymbol = modalSym,
                            customUsdAmount = usd,
                            reason = "Stock Window Quick Buy +TS"
                        )
                    },
                    onBuyUnits = { units ->
                        viewModel.executeBuyOrder(
                            rawSymbol = modalSym,
                            customUnits = units,
                            reason = "Stock Window Fractional Buy +TS"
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
                        viewModel.executeBuyOrder(
                            rawSymbol = sym,
                            customUsdAmount = usd,
                            reason = "Ask AI Recommended Buy +TS"
                        )
                    },
                    onMuteThisCategory = { tag -> viewModel.muteNotificationChannelForTag(tag) },
                    onOpenNotificationSettings = { showNotifSettingsModal = true },
                    onTurnKillSwitchBackOn = { viewModel.resumeTradingDesk() }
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

@Composable
private fun AiAppHelpModal(
    onDismiss: () -> Unit,
    onRunFullAiScan: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = "AI Help Assistant",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "AI Trading Assistant & App Guide",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Welcome! Here is how to get the most out of AverageJoeTrading:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• Multi-Model AI Debate: In WALLET -> 24/7 & RISK, you can connect Google Gemini, OpenAI GPT-4o, Claude 3.5, or DeepSeek and enable Dual-Model Debate so two AI models review every trade together.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "• Time Interval Gains & Losses: Switch between LIVE, 5M, 30M, 4H, 12H, 1D, 1W, 1M, and 1Y intervals inside the PORTFOLIO and BOTS tabs to track performance over any window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "• 30-Min Cycles & 20% Equity Trigger: Your portfolio runs an automatic AI & Deep Learning cycle every 30 minutes—or immediately whenever your account equity moves by 20% or more.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = "• In-App APK Installer: In the WALLET tab, tap 'DOWNLOAD & INSTALL APK IN-APP' to save a local copy of the APK directly on your device and launch the Android installer without opening a browser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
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
            val price = q?.priceUsd ?: MarketCatalog.getBaselinePrice(sym)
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
                            text = FormatUtils.formatPriceUsd(price),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SnowTextPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isPos) EmeraldGreen else CoralRed)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${if (isPos) "+" else ""}${"%.2f".format(chg)}%",
                                fontSize = 9.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

