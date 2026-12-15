package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.AlpacaAccountSnapshot
import com.example.data.AlpacaBrokerClient
import com.example.data.DeepLearningTradingAgent
import com.example.data.RiskGuardrailLockPreferences
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.data.WalletRiskGuardrailEngine
import com.example.ui.CustomApiKeysCard
import com.example.ui.CustomApiPreferences
import com.example.ui.SystemAlpacaBrokerageCard
import com.example.ui.SystemRiskGuardrailsCard
import com.example.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RiskGuardrailsAndAlpacaKeysRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        CustomApiPreferences.clearAllManualKeys(context)
        AlpacaBrokerClient.setLiveEndpointEnabled(context, false)
        RiskGuardrailLockPreferences.setManuallyLocked(context, "test_uid", false)
    }

    @After
    fun tearDown() {
        CustomApiPreferences.clearAllManualKeys(context)
        AlpacaBrokerClient.setLiveEndpointEnabled(context, false)
        RiskGuardrailLockPreferences.setManuallyLocked(context, "test_uid", false)
    }

    @Test
    fun walletRiskScaling_enforcesKrakenFloorAlpacaFractionalAndPdtThreshold() {
        val microRec = WalletRiskGuardrailEngine.computeRecommendation(
            walletBalanceUsd = 40.0,
            equityUsd = 40.0,
            alpacaDaytradeCount = 1
        )
        assertTrue(microRec.maxBuyTradeUsd >= 10.0)
        assertTrue(microRec.maxSellTradeUsd >= 10.0)
        assertTrue(microRec.dailyLossLimitUsd >= 10.0)
        assertTrue(microRec.meetsKrakenMinFloor)
        assertTrue(microRec.meetsAlpacaFractionalFloor)
        assertTrue(microRec.isPdtRestrictedEquity)
        assertEquals(24_960.0, microRec.pdtShortfallUsd, 0.01)

        val fractionalOnlyRec = WalletRiskGuardrailEngine.computeRecommendation(
            walletBalanceUsd = 5.0,
            equityUsd = 5.0
        )
        assertEquals(10.0, fractionalOnlyRec.maxBuyTradeUsd, 0.01)
        assertFalse(fractionalOnlyRec.meetsKrakenMinFloor)
        assertTrue(fractionalOnlyRec.meetsAlpacaFractionalFloor)

        val growthRec = WalletRiskGuardrailEngine.computeRecommendation(walletBalanceUsd = 500.0, equityUsd = 500.0)
        val coreRec = WalletRiskGuardrailEngine.computeRecommendation(walletBalanceUsd = 5_000.0, equityUsd = 5_000.0)
        val exemptRec = WalletRiskGuardrailEngine.computeRecommendation(walletBalanceUsd = 30_000.0, equityUsd = 30_000.0)

        assertTrue(coreRec.maxBuyTradeUsd > growthRec.maxBuyTradeUsd)
        assertTrue(exemptRec.maxBuyTradeUsd > coreRec.maxBuyTradeUsd)
        assertFalse(exemptRec.isPdtRestrictedEquity)
        assertEquals(0.0, exemptRec.pdtShortfallUsd, 0.01)
    }

    @Test
    fun manualGuardrailLock_blocksDeepLearningAutoTuningAndBotUpdates() {
        val samplePayload = "WinRate=45.0% ProfitFactor=1.1 AvgLossCE=0.88 CalibrationDriftMAE=6.2% [MISTAKE: STOPPED_OUT]"

        val unlockedAcc = UserAccount(userId = "u1", guardrailsManuallyLocked = false, minConfidence = 0.62)
        val (_, unlockedUpdates) = DeepLearningTradingAgent.ingestAndAutoTuneFromTelemetry(samplePayload, unlockedAcc)
        assertTrue(unlockedUpdates.containsKey("minConfidence"))
        assertTrue(unlockedUpdates.containsKey("minRrRatio"))

        val lockedAcc = UserAccount(userId = "u1", guardrailsManuallyLocked = true, minConfidence = 0.77, maxBuyTrade = 888.0)
        val (lockedFeedback, lockedUpdates) = DeepLearningTradingAgent.ingestAndAutoTuneFromTelemetry(samplePayload, lockedAcc)
        assertTrue(lockedUpdates.isEmpty())
        assertTrue(lockedFeedback.statusSummary.contains("LOCKED BY USER"))

        val botMutation = mapOf<String, Any>(
            "minConfidence" to 0.60,
            "maxBuyTrade" to 250.0,
            "dailyLossLimit" to 50.0,
            "serverHeartbeatEpochMs" to 123456L
        )
        val filteredWhenLocked = WalletRiskGuardrailEngine.filterAutomatedUpdates(botMutation, isManuallyLocked = true)
        assertFalse(filteredWhenLocked.containsKey("minConfidence"))
        assertFalse(filteredWhenLocked.containsKey("maxBuyTrade"))
        assertFalse(filteredWhenLocked.containsKey("dailyLossLimit"))
        assertEquals(123456L, filteredWhenLocked["serverHeartbeatEpochMs"])

        val rec = WalletRiskGuardrailEngine.computeRecommendation(5_000.0, 5_000.0)
        assertFalse(WalletRiskGuardrailEngine.shouldAutoScaleAccount(lockedAcc, rec, isManuallyLocked = true))
        assertTrue(WalletRiskGuardrailEngine.shouldAutoScaleAccount(unlockedAcc, rec, isManuallyLocked = false))
    }

    @Test
    fun alpacaManualKeysAndEndpoint_persistAcrossPreferencesAndSync() {
        AlpacaBrokerClient.saveManualCredentials(context, "PK_USER_MANUAL_999", "SK_USER_SECRET_XYZ")
        assertTrue(AlpacaBrokerClient.hasManualCredentials())
        assertTrue(AlpacaBrokerClient.isCredentialsConfigured())
        assertEquals("PK_USER_MANUAL_999", CustomApiPreferences.getAlpacaKey(context))
        assertEquals("SK_USER_SECRET_XYZ", CustomApiPreferences.getAlpacaSecret(context))

        AlpacaBrokerClient.updateManualCredentials("", "")
        AlpacaBrokerClient.syncFromPreferences(context)
        assertTrue(AlpacaBrokerClient.hasManualCredentials())

        AlpacaBrokerClient.setLiveEndpointEnabled(context, true)
        assertTrue(AlpacaBrokerClient.isLiveEndpointEnabled(context))
        assertEquals("https://api.alpaca.markets", AlpacaBrokerClient.endpointBaseUrl(true))

        CustomApiPreferences.clearAllManualKeys(context)
        assertFalse(AlpacaBrokerClient.hasManualCredentials())
        assertEquals("", CustomApiPreferences.getAlpacaKey(context))
    }

    @Test
    fun riskGuardrailsUi_autoScalesWhenUnlocked_andLocksManualEditsAgainstBotChanges() {
        var accountState by mutableStateOf(
            UserAccount(
                userId = "test_uid",
                cashUsd = 500.0,
                maxBuyTrade = 125.0,
                maxSellTrade = 190.0,
                dailyLossLimit = 25.0,
                guardrailsManuallyLocked = false
            )
        )
        var walletState by mutableDoubleStateOf(500.0)
        var equityState by mutableDoubleStateOf(500.0)
        var autoFitInvoked by mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SystemRiskGuardrailsCard(
                        account = accountState,
                        activeCurrency = SupportedCurrency.USD,
                        fxRates = mapOf("USD" to 1.0),
                        walletBasisUsd = walletState,
                        equityBasisUsd = equityState,
                        alpacaAccountSnapshot = AlpacaAccountSnapshot(
                            accountId = "acct_test",
                            status = "ACTIVE",
                            currency = "USD",
                            buyingPowerUsd = equityState,
                            cashUsd = walletState,
                            equityUsd = equityState,
                            daytradeCount = 2,
                            patternDayTrader = false,
                            tradingBlocked = false,
                            isLiveEndpoint = false
                        ),
                        onSaveRiskSettings = { minConf, minRr, riskPct, feePct, maxBuy, maxSell, dailyLoss, pushEn, bioEn, slipBps, fallback ->
                            RiskGuardrailLockPreferences.setManuallyLocked(context, "test_uid", true)
                            accountState = accountState.copy(
                                minConfidence = minConf,
                                minRrRatio = minRr,
                                riskPerTradePct = riskPct,
                                feePercent = feePct,
                                maxBuyTrade = maxBuy,
                                maxSellTrade = maxSell,
                                dailyLossLimit = dailyLoss,
                                pushAlertsEnabled = pushEn,
                                biometricLockEnabled = bioEn,
                                maxSlippageBps = slipBps,
                                slippageLimitFallbackEnabled = fallback,
                                guardrailsManuallyLocked = true
                            )
                        },
                        onAutoFitRiskGuardrails = { w, e ->
                            autoFitInvoked = true
                            val rec = WalletRiskGuardrailEngine.computeRecommendation(w, e)
                            RiskGuardrailLockPreferences.setManuallyLocked(context, "test_uid", false)
                            accountState = accountState.copy(
                                maxBuyTrade = rec.maxBuyTradeUsd,
                                maxSellTrade = rec.maxSellTradeUsd,
                                dailyLossLimit = rec.dailyLossLimitUsd,
                                riskPerTradePct = rec.riskPerTradePct,
                                guardrailsManuallyLocked = false
                            )
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("risk_guardrail_lock_badge").assertTextContains("AUTO-FIT TO WALLET")
        composeRule.onNodeWithText("PDT Watch < $25K (2/3)").assertIsDisplayed()
        composeRule.onNodeWithTag("risk_max_buy_input").assertTextContains("125")

        // Grow wallet above $25K -> unlocked UI updates dynamically & PDT badge flips to Exempt
        walletState = 30_000.0
        equityState = 30_000.0
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PDT Exempt >= $25K").assertIsDisplayed()
        composeRule.onNodeWithTag("risk_max_buy_input").assertTextContains("3000")

        // User edits Max Buy to 777 & saves -> locks guardrails cleanly
        composeRule.onNodeWithTag("risk_max_buy_input").performScrollTo().performTextReplacement("777")
        composeRule.onNodeWithTag("save_risk_settings_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(777.0, accountState.maxBuyTrade, 0.01)
        assertTrue(accountState.guardrailsManuallyLocked)
        composeRule.onNodeWithTag("risk_guardrail_lock_badge").assertTextContains("LOCKED BY YOU")

        // Wallet shifts sharply while user is locked -> manual setting stays 777!
        walletState = 100_000.0
        equityState = 100_000.0
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("risk_max_buy_input").assertTextContains("777")

        // Explicit AUTO-FIT WALLET unlocks & re-scales to $100K recommendation ($10,000)
        composeRule.onNodeWithTag("autofit_risk_guardrails_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(autoFitInvoked)
        assertFalse(accountState.guardrailsManuallyLocked)
        composeRule.onNodeWithTag("risk_max_buy_input").assertTextContains("10000")
    }

    @Test
    fun systemAndApiCards_renderAlpacaKeyInputsAndEndpointToggle() {
        var liveEndpoint by mutableStateOf(false)
        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SystemAlpacaBrokerageCard(
                        isAlpacaConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
                        alpacaLiveEndpointEnabled = liveEndpoint,
                        alpacaPaperRoutingEnabled = true,
                        alpacaAccountSnapshot = null,
                        lastAlpacaSyncLabel = "Now",
                        onToggleAlpacaLiveEndpoint = {
                            liveEndpoint = !liveEndpoint
                            AlpacaBrokerClient.setLiveEndpointEnabled(context, liveEndpoint)
                        },
                        onToggleAlpacaPaperRouting = {},
                        onSyncAlpacaBalances = {},
                        onSaveAlpacaCredentials = { key, secret ->
                            AlpacaBrokerClient.saveManualCredentials(context, key, secret)
                            AlpacaBrokerClient.isCredentialsConfigured()
                        }
                    )
                    CustomApiKeysCard(
                        alpacaLiveEndpointEnabled = liveEndpoint,
                        onToggleAlpacaLiveEndpoint = {
                            liveEndpoint = !liveEndpoint
                            AlpacaBrokerClient.setLiveEndpointEnabled(context, liveEndpoint)
                        },
                        onSaveAlpacaCredentials = { key, secret ->
                            AlpacaBrokerClient.saveManualCredentials(context, key, secret)
                            AlpacaBrokerClient.isCredentialsConfigured()
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("system_alpaca_key_input").performScrollTo().performTextReplacement("PK_SYS_123")
        composeRule.onNodeWithTag("system_alpaca_secret_input").performScrollTo().performTextReplacement("SK_SYS_456")
        composeRule.onNodeWithTag("system_save_alpaca_keys_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("PK_SYS_123", CustomApiPreferences.getAlpacaKey(context))
        assertEquals("SK_SYS_456", CustomApiPreferences.getAlpacaSecret(context))
        assertTrue(AlpacaBrokerClient.isCredentialsConfigured())

        // Switch endpoint via API Keys card LIVE chip
        composeRule.onNodeWithTag("alpaca_endpoint_live_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(liveEndpoint)
        assertTrue(AlpacaBrokerClient.isLiveEndpointEnabled(context))
    }
}
