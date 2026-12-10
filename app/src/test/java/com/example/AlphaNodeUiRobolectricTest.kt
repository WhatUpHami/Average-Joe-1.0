package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountAssetTotals
import com.example.data.BiometricSecurityHelper
import com.example.data.CloudAvailability
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.KrakenExchangeClient
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketQuoteSummary
import com.example.data.PrometheusExternalResourceSnapshot
import com.example.data.QuoteProvenanceStatus
import com.example.data.SessionMismatchException
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.UserAccount
import com.example.ui.DeepLearningTelemetryCard
import com.example.ui.DiscoverAndNewsScreen
import com.example.ui.OptionsArbitrageScreen
import com.example.ui.PrometheusBotHubScreen
import com.example.ui.StockDetailWindowDialog
import com.example.ui.TaxLossHarvestingScreen
import com.example.ui.TradingViewModel
import com.example.ui.VaultHubScreen
import com.example.ui.WalletsHubScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlphaNodeUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val fakeKraken = object : KrakenExchangeClient() {
        override fun ensurePublicTickerStream(symbols: List<String>, scope: kotlinx.coroutines.CoroutineScope) {}
        override fun ensurePrivateWalletStream(scope: kotlinx.coroutines.CoroutineScope) {}
    }

    @After
    fun tearDown() {
        KrakenExchangeClient.onKrakenApiError = null
        Dispatchers.resetMain()
    }

    @Before
    fun clearTestPrefs() {
        context.getSharedPreferences("alphanode_security_prefs", Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences("alphanode_dl_24h_analytics_prefs_${SyncDiagnostics.scopeKeyForUid("uid_a")}", Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences("alphanode_dl_24h_analytics_prefs_${SyncDiagnostics.scopeKeyForUid("uid_b")}", Context.MODE_PRIVATE).edit().clear().apply()
    }

    @Test
    fun t02_discoverAndNewsScreenFollowsSingleAuthoritativeParentSubTabAndRestoresState() {
        val restorationTester = StateRestorationTester(composeRule)
        var parentSubTab = "WATCHLIST"

        restorationTester.setContent {
            var controlledSubTab by rememberSaveable { mutableStateOf("WATCHLIST") }
            parentSubTab = controlledSubTab
            MyApplicationTheme {
                DiscoverAndNewsScreen(
                    quotesMap = emptyMap(),
                    screenerItems = emptyList(),
                    screenerAiSummary = "Ready",
                    alerts = emptyList(),
                    newsFeed = emptyList(),
                    isAiBusy = false,
                    onAddSymbol = {},
                    onBuyWithTrail = {},
                    onAskAi = {},
                    onOpenStockDetail = {},
                    onRunScreenerAiScan = {},
                    onRunScreenerAutoInvest = {},
                    onCreateAlert = { _, _, _, _ -> },
                    onToggleAlert = {},
                    onDeleteAlert = {},
                    onRefreshNews = {},
                    selectedSubTabOverride = controlledSubTab,
                    onSubTabChanged = { next ->
                        controlledSubTab = next
                        parentSubTab = next
                    }
                )
            }
        }

        composeRule.onNodeWithTag("discover_subtab_watchlist").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_subtab_discover_trades").performClick()
        composeRule.waitForIdle()
        assertEquals("DISCOVER_TRADES", parentSubTab)
        composeRule.onNodeWithTag("discover_trades_search_input").assertIsDisplayed()

        // Recreate activity/state — selected sub-tab must survive state restoration
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertEquals("DISCOVER_TRADES", parentSubTab)
        composeRule.onNodeWithTag("discover_trades_search_input").assertIsDisplayed()

        // Switch to Kraken Crypto tab
        composeRule.onNodeWithTag("discover_subtab_kraken_crypto").performClick()
        composeRule.waitForIdle()
        assertEquals("KRAKEN_CRYPTO", parentSubTab)
        composeRule.onNodeWithTag("discover_search_input").assertIsDisplayed()
    }

    @Test
    fun t03_securityLockGateBlocksAllFiveSecondaryHubsAndNeverLeaksPin() {
        val accountUid = "uid_lock_test"
        BiometricSecurityHelper.savePin(context, "7391", uid = accountUid)
        BiometricSecurityHelper.savePin(context, "9999", uid = "uid_other_user")
        assertEquals("7391", BiometricSecurityHelper.getSavedPin(context, accountUid))
        assertEquals("9999", BiometricSecurityHelper.getSavedPin(context, "uid_other_user"))

        var unlockedState by mutableStateOf(false)
        var availabilityState by mutableStateOf(CloudAvailability.LOADING)
        val lockedAccount = UserAccount(userId = accountUid, biometricLockEnabled = true, cashUsd = 1500.0)
        var showVault by mutableStateOf(true)
        var showOptions by mutableStateOf(false)
        var showTax by mutableStateOf(false)
        var showWallets by mutableStateOf(false)
        var showPrometheus by mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                AlphaNodeSecurityAndHubGate(
                    ownerUid = accountUid,
                    account = lockedAccount.copy(biometricLockEnabled = availabilityState == CloudAvailability.READY),
                    accountAvailability = availabilityState,
                    sessionUnlocked = unlockedState,
                    showOptionsArbitrage = showOptions,
                    showTaxLossHarvesting = showTax,
                    showWalletsHub = showWallets,
                    showPrometheusBotHub = showPrometheus,
                    showVaultHub = showVault,
                    onUnlocked = { unlockedState = true },
                    optionsHubContent = {
                        OptionsArbitrageScreen(lockedAccount, SupportedCurrency.USD, emptyMap(), onNavigateBack = { showOptions = false })
                    },
                    taxHubContent = {
                        TaxLossHarvestingScreen(lockedAccount, emptyList(), emptyMap(), SupportedCurrency.USD, emptyMap(), onHarvestLosses = {}, onNavigateBack = { showTax = false })
                    },
                    walletsHubContent = {
                        WalletsHubScreen(lockedAccount, SupportedCurrency.USD, emptyMap(), { _, _, _ -> }, { _, _ -> }, onNavigateBack = { showWallets = false })
                    },
                    prometheusHubContent = {
                        PrometheusBotHubScreen(lockedAccount, emptyList(), emptyMap(), emptyList(), SupportedCurrency.USD, emptyMap(), onNavigateBack = { showPrometheus = false }, onRunAiCycle = {})
                    },
                    vaultHubContent = {
                        VaultHubScreen(
                            account = lockedAccount,
                            displayCurrency = SupportedCurrency.USD,
                            fxRates = emptyMap(),
                            weeklyVaultAssessment = null,
                            onTransferFromVault = { _, _, _, _ -> },
                            onTransferWalletToVault = { _, _ -> },
                            onTransferVaultToOutside = { _, _, _ -> false },
                            onRunWeeklyVaultAssessmentNow = {},
                            onApplyWeeklyVaultReinvestPlan = {},
                            onSetVaultReservePct = {},
                            onNavigateBack = { showVault = false }
                        )
                    },
                    mainContent = {}
                )
            }
        }

        // 1. Fail-closed while account availability is LOADING even before biometric flag arrives
        composeRule.onNodeWithTag("security_loading_gate").assertIsDisplayed()
        composeRule.onAllNodesWithText("LOCKED GAINS VAULT", substring = true).fetchSemanticsNodes().let {
            assertTrue("Vault hub must not leak during security loading gate", it.isEmpty())
        }

        // 2. Once READY & biometricLockEnabled=true, lock screen precedes every single hub
        availabilityState = CloudAvailability.READY
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()
        // Saved PIN digits must never appear in UI copy
        composeRule.onAllNodesWithText("7391", substring = true).fetchSemanticsNodes().let {
            assertTrue("Lock screen must never display saved PIN", it.isEmpty())
        }

        // Verify lock holds across all remaining 4 hubs too
        showVault = false; showOptions = true; composeRule.waitForIdle()
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()
        showOptions = false; showTax = true; composeRule.waitForIdle()
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()
        showTax = false; showWallets = true; composeRule.waitForIdle()
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()
        showWallets = false; showPrometheus = true; composeRule.waitForIdle()
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()

        // Wrong PIN fails via numeric keypad + OK
        repeat(4) { composeRule.onNodeWithTag("pin_key_0").performClick() }
        composeRule.onNodeWithTag("pin_key_OK").performClick()
        composeRule.waitForIdle()
        assertFalse(unlockedState)
        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()

        // Correct UID-scoped PIN (7391) unlocks into the intended hub
        listOf("7", "3", "9", "1").forEach { digit ->
            composeRule.onNodeWithTag("pin_key_$digit").performClick()
        }
        composeRule.waitForIdle()
        assertTrue(unlockedState)
        composeRule.onNodeWithTag("prometheus_bot_hub_screen").assertIsDisplayed()
    }

    @Test
    fun t03_t02_unlockRevealsSecondaryHubAndBackNavigatesCleanly() {
        val accountUid = "uid_hub_back_test"
        BiometricSecurityHelper.savePin(context, "4321", uid = accountUid)
        var unlockedState by mutableStateOf(false)
        var showOptions by mutableStateOf(true)
        val account = UserAccount(userId = accountUid, biometricLockEnabled = true, cashUsd = 2000.0)

        composeRule.setContent {
            MyApplicationTheme {
                AlphaNodeSecurityAndHubGate(
                    ownerUid = accountUid,
                    account = account,
                    accountAvailability = CloudAvailability.READY,
                    sessionUnlocked = unlockedState,
                    showOptionsArbitrage = showOptions,
                    showTaxLossHarvesting = false,
                    showWalletsHub = false,
                    showPrometheusBotHub = false,
                    showVaultHub = false,
                    onUnlocked = { unlockedState = true },
                    optionsHubContent = {
                        OptionsArbitrageScreen(account, SupportedCurrency.USD, emptyMap(), onNavigateBack = { showOptions = false })
                    },
                    taxHubContent = {},
                    walletsHubContent = {},
                    prometheusHubContent = {},
                    vaultHubContent = {},
                    mainContent = {}
                )
            }
        }

        composeRule.onNodeWithTag("biometric_lock_screen").assertIsDisplayed()
        listOf("4", "3", "2", "1").forEach { digit ->
            composeRule.onNodeWithTag("pin_key_$digit").performClick()
        }
        composeRule.waitForIdle()
        assertTrue(unlockedState)
        composeRule.onNodeWithTag("options_arbitrage_screen").assertIsDisplayed()

        // T02/T04: Click top back button -> returns cleanly
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        assertFalse(showOptions)
    }

    @Test
    fun t08_t15_perUserDlExportIsolationAndPublicHttpsValidation() = runBlocking {
        val fakeQuoteBtc = fakeQuote("BTC", 92000.0, sourceName = "Kraken 1m")
        val simulatedBtc = fakeQuote(
            "BTC",
            96450.0,
            sourceName = SyncDiagnostics.SIMULATED_SOURCE_LABEL,
            provenanceStatus = QuoteProvenanceStatus.SIMULATED,
            isSimulated = true
        )
        val accA = UserAccount(userId = "uid_a", cashUsd = 1000.0, startingBalanceUsd = 1000.0)

        // Simulated quotes are rejected from 24h DL export
        try {
            DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                context = context,
                account = accA,
                positions = emptyList(),
                quotesMap = mapOf("BTC" to simulatedBtc),
                trades = emptyList(),
                equityHistory = emptyList(),
                dlTelemetryMap = emptyMap(),
                triggerSource = "MANUAL_LOCAL",
                explicitUid = "uid_a"
            )
            fail("Expected IllegalStateException when only simulated quotes are provided")
        } catch (_: IllegalStateException) {
            // expected
        }

        // Cross-user mismatch is rejected
        try {
            DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                context = context,
                account = accA,
                positions = emptyList(),
                quotesMap = mapOf("BTC" to fakeQuoteBtc),
                trades = emptyList(),
                equityHistory = emptyList(),
                dlTelemetryMap = emptyMap(),
                triggerSource = "MANUAL_LOCAL",
                explicitUid = "uid_b"
            )
            fail("Expected SessionMismatchException when account UID != session UID")
        } catch (_: SessionMismatchException) {
            // expected
        }

        // Valid UID-A export stays completely invisible to UID-B
        val metaA = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
            context = context,
            account = accA,
            positions = emptyList(),
            quotesMap = mapOf("BTC" to fakeQuoteBtc),
            trades = emptyList(),
            equityHistory = emptyList(),
            dlTelemetryMap = emptyMap(),
            triggerSource = "MANUAL_LOCAL",
            explicitUid = "uid_a"
        )
        assertEquals(1, metaA.totalSnapshotsGenerated)
        assertTrue(metaA.lastSavedFileName.isNotBlank())

        val loadedB = DeepLearningAnalyticsExportManager.loadMeta(context, uid = "uid_b")
        assertEquals(0, loadedB.totalSnapshotsGenerated)
        assertEquals("", loadedB.lastSavedFileName)
        assertNotEquals(
            DeepLearningAnalyticsExportManager.exportDirectoryForUser(context, "uid_a").absolutePath,
            DeepLearningAnalyticsExportManager.exportDirectoryForUser(context, "uid_b").absolutePath
        )
    }

    @Test
    fun t08_t10_t11_t06_viewModelSessionCleanupSingleFlightRefreshAndFailClosedTrading() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)

        val repo = FakeTradingCloudRepository(boundUid = "uid_vm_1").apply {
            strictAccountResult = Result.success(UserAccount(userId = "uid_vm_1", cashUsd = 1000.0, startingBalanceUsd = 1000.0))
        }
        val quoteFetchCalls = AtomicInteger(0)
        var failNextQuote = false
        var emitSimulatedQuote = true

        val fakeMarketRepo = object : MarketDataRepository() {
            override suspend fun fetchQuoteAndCharts(symbol: String): MarketQuoteSummary {
                quoteFetchCalls.incrementAndGet()
                delay(10)
                if (failNextQuote) throw RuntimeException("Simulated timeout")
                return if (emitSimulatedQuote) {
                    fakeQuote(
                        symbol,
                        MarketCatalog.getBaselinePrice(symbol),
                        sourceName = SyncDiagnostics.SIMULATED_SOURCE_LABEL,
                        provenanceStatus = QuoteProvenanceStatus.SIMULATED,
                        isSimulated = true,
                        marketOpen = false
                    )
                } else {
                    fakeQuote(symbol, 150.0)
                }
            }

            override suspend fun fetchFxRates(): Map<String, Double> =
                SupportedCurrency.entries.associate { it.code to it.defaultRatePerUsd }

            override suspend fun refreshPrometheusMultiResourceIntelligence(
                quotesMap: Map<String, MarketQuoteSummary>,
                newsFeed: List<com.example.data.MarketNewsItem>
            ): PrometheusExternalResourceSnapshot = PrometheusExternalResourceSnapshot()

            override suspend fun fetchMarketNews(symbols: List<String>): List<com.example.data.MarketNewsItem> = emptyList()
        }

        val store = ViewModelStore()
        val vm = TradingViewModel(
            appContext = context,
            firestoreRepo = repo,
            marketRepo = fakeMarketRepo,
            krakenClient = fakeKraken
        )
        store.put("session_1", vm)

        fun drainMainAndIoUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!predicate() && System.currentTimeMillis() < deadline) {
                dispatcher.scheduler.advanceTimeBy(50)
                dispatcher.scheduler.runCurrent()
                if (!predicate()) Thread.sleep(10)
            }
            dispatcher.scheduler.runCurrent()
        }

        // Wait for init + initial refresh to finish without tripping infinite background ticker
        drainMainAndIoUntil {
            vm.accountAvailability.value == CloudAvailability.READY &&
                !vm.isRefreshingMarket.value &&
                vm.quotesMap.value.isNotEmpty()
        }

        assertEquals(CloudAvailability.READY, vm.accountAvailability.value)
        assertFalse(vm.isRefreshingMarket.value)
        // Simulated quotes mark marketRefreshIncomplete=true and block trades
        assertTrue(vm.marketRefreshIncomplete.value)

        // T11: Buy order with simulated quote must be blocked without recording any trade
        vm.executeBuyOrder("BTC", customUsdAmount = 50.0)
        drainMainAndIoUntil(timeoutMs = 500) { false }
        assertTrue("Simulated quotes must block real/paper trade execution", repo.recordedTrades.isEmpty())

        // T10: Overlapping concurrent refresh calls -> single-flight guard deduplicates
        emitSimulatedQuote = false
        val beforeCalls = quoteFetchCalls.get()
        vm.refreshAllMarketQuotes(logEquity = false)
        assertTrue(vm.isRefreshingMarket.value)
        vm.refreshAllMarketQuotes(logEquity = false)
        drainMainAndIoUntil { !vm.isRefreshingMarket.value }
        val callsFromDoubleTap = quoteFetchCalls.get() - beforeCalls
        assertFalse(vm.isRefreshingMarket.value)
        assertFalse(
            "Expected complete provider batch; banner='${vm.statusBanner.value}', syncLabel='${vm.last1mSyncLabel.value}', calls=$callsFromDoubleTap",
            vm.marketRefreshIncomplete.value
        )
        assertTrue("Expected exactly one batch of symbol fetches ($callsFromDoubleTap)", callsFromDoubleTap in 10..40)

        // T10: Failure releases single-flight lock so next refresh works
        failNextQuote = true
        vm.refreshAllMarketQuotes(logEquity = false)
        drainMainAndIoUntil { !vm.isRefreshingMarket.value }
        assertFalse(vm.isRefreshingMarket.value)
        failNextQuote = false

        // T11: Valid provider quote unlocks fake trade recording cleanly
        vm.executeBuyOrder("NVDA", customUsdAmount = 100.0)
        drainMainAndIoUntil { repo.recordedTrades.any { it.contains("BUY:NVDA") } }
        assertTrue("Provider quote must allow recorded trade", repo.recordedTrades.any { it.contains("BUY:NVDA") })

        // T08: Disposing ViewModelStore clears Kraken error callback cleanly without throwing
        assertTrue(KrakenExchangeClient.onKrakenApiError != null)
        store.clear()
        assertNull("Disposing ViewModelStore must clear its owned Kraken API error handler", KrakenExchangeClient.onKrakenApiError)
    }

    @Test
    fun t11_t12_stockDetailAndTelemetryCardDisplayHonestProvenanceAndIndependentCountdown() {
        val simulatedQuote = fakeQuote(
            "AAPL",
            228.40,
            sourceName = SyncDiagnostics.SIMULATED_SOURCE_LABEL,
            provenanceStatus = QuoteProvenanceStatus.SIMULATED,
            isSimulated = true,
            marketOpen = false
        )
        val futureMeta = DeepLearningAnalyticsExportManager.loadMeta(context, "uid_card_test")

        composeRule.setContent {
            MyApplicationTheme {
                StockDetailWindowDialog(
                    symbol = "AAPL",
                    quote = simulatedQuote,
                    position = null,
                    dlTelemetry = null,
                    displayCurrency = SupportedCurrency.USD,
                    fxRates = mapOf("USD" to 1.0),
                    nextRefreshSec = 15,
                    onDismiss = {},
                    onBuyQuick = {},
                    onBuyUnits = {},
                    onSellUnits = {},
                    onAddWatchlist = {},
                    onAskAi = {}
                )
            }
        }
        composeRule.onNodeWithText("SIMULATED / NOT LIVE • 15s", substring = false).assertIsDisplayed()
        composeRule.onAllNodesWithText("LIVE 1M", substring = true).fetchSemanticsNodes().let {
            assertTrue("Simulated quote must never display LIVE 1M badge", it.isEmpty())
        }
    }

    @Test
    fun t12_deepLearningTelemetryCardRendersCountdownAndDisablesAutoSwitchRejectionSafety() {
        composeRule.setContent {
            MyApplicationTheme {
                DeepLearningTelemetryCard(
                    account = UserAccount(userId = "uid_tele", cashUsd = 1000.0),
                    positions = emptyList(),
                    quotesMap = emptyMap(),
                    trades = emptyList(),
                    equityHistory = emptyList(),
                    dlTelemetryMap = emptyMap(),
                    onApplyAccountUpdates = {}
                )
            }
        }
        composeRule.onNodeWithTag("dl_24h_countdown_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("dl_24h_auto_switch").assertIsDisplayed()
    }
}
