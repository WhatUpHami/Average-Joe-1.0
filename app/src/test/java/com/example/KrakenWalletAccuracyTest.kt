package com.example

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.BotAccountLedger
import com.example.data.CloudAvailability
import com.example.data.EquityPoint
import com.example.data.KrakenAccountingEngine
import com.example.data.KrakenBalanceExEntry
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.KrakenLedgerEntry
import com.example.data.KrakenTradeBalanceSnapshot
import com.example.data.KrakenTradeFill
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioAnalyticsEngine
import com.example.data.PortfolioPosition
import com.example.data.PrometheusExternalResourceSnapshot
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.ui.CustomApiPreferences
import com.example.ui.TradingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KrakenWalletAccuracyTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        CustomApiPreferences.clearAllManualKeys(context)
        KrakenExchangeClient.setLiveModeEnabled(context, false)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        CustomApiPreferences.clearAllManualKeys(context)
        KrakenExchangeClient.setLiveModeEnabled(context, false)
    }

    @Test
    fun losingKrakenAccount_computesExactNegativeNetReturnAndCostBasis() {
        // User deposited $2,000, withdrew $200 => Net Invested = $1,800, Gross Deposits = $2,000
        // Bought 0.01 BTC @ $95,000 ($950 + $2.47 fee => avg cost = $95,247 / BTC)
        // Sold 0.005 BTC @ $70,000 ($350 - $0.91 fee => realized loss = (70000 - 95247) * 0.005 - 0.91 = -$127.145)
        // Current live BTC price crashed to $60,000 -> remaining 0.005 BTC = $300 market value; free cash = $500 => equity = $800
        val balanceEx = mapOf(
            "ZUSD" to KrakenBalanceExEntry(rawKey = "ZUSD", balance = 500.0, holdTrade = 0.0),
            "XXBT" to KrakenBalanceExEntry(rawKey = "XXBT", balance = 0.005, holdTrade = 0.0)
        )
        val ledgers = listOf(
            KrakenLedgerEntry("L1", "R_DEP", 1_700_000_000.0, "deposit", "", "ZUSD", "USD", 2000.0, 0.0, 2000.0),
            KrakenLedgerEntry("L2", "R_WDR", 1_700_010_000.0, "withdrawal", "", "ZUSD", "USD", -200.0, 0.0, 1800.0)
        )
        val trades = listOf(
            KrakenTradeFill(
                txid = "TX_BUY_1",
                pair = "XXBTZUSD",
                baseSymbol = "BTC",
                quoteSymbol = "USD",
                side = "buy",
                orderType = "market",
                priceQuote = 95_000.0,
                volumeBase = 0.01,
                costQuote = 950.0,
                feeQuote = 2.47,
                timeSec = 1_700_020_000.0
            ),
            KrakenTradeFill(
                txid = "TX_SELL_1",
                pair = "XXBTZUSD",
                baseSymbol = "BTC",
                quoteSymbol = "USD",
                side = "sell",
                orderType = "market",
                priceQuote = 70_000.0,
                volumeBase = 0.005,
                costQuote = 350.0,
                feeQuote = 0.91,
                timeSec = 1_700_030_000.0
            )
        )

        val report = KrakenAccountingEngine.computeTrueAccountReport(
            balanceExEntries = balanceEx,
            tradeBalance = KrakenTradeBalanceSnapshot(equivalentBalanceUsd = 800.0, equityUsd = 800.0),
            trades = trades,
            ledgers = ledgers,
            spotPricesUsd = mapOf("BTC" to 60_000.0),
            fxRates = emptyMap()
        )

        assertTrue(report.hasVerifiedBasis)
        assertEquals(2000.0, report.totalDepositsUsd, 0.01)
        assertEquals(200.0, report.totalWithdrawalsUsd, 0.01)
        assertEquals(1800.0, report.netDepositedCapitalUsd, 0.01)
        assertEquals(800.0, report.krakenEquityUsd, 0.01)
        // True Net P&L = Equity ($800) + Withdrawals ($200) - Deposits ($2,000) = -$1,000 (-50.0%)
        assertEquals(-1000.0, report.trueNetPnlUsd, 0.01)
        assertEquals(-50.0, report.trueNetPnlPct, 0.01)
        assertTrue("Realized PnL must be negative", report.realizedPnlUsd < -120.0)
        assertTrue("Unrealized PnL must be negative", report.unrealizedPnlUsd < -170.0)
        assertEquals(95_247.0, report.costBasisBySymbolUsd["BTC"] ?: 0.0, 1.0)
        assertEquals(2, report.recentTradeRecords.size)
        assertEquals("KRAKEN_LIVE", report.recentTradeRecords.first().mode)
    }

    @Test
    fun balanceExHoldsStakedEarnInstantConvertAndCryptoDeposit_preventFalseGain() {
        val rawBalanceJson = JSONObject(
            """
            {
              "ZUSD": {"balance": "200.0", "hold_trade": "50.0"},
              "XETH": {"balance": "0.5", "hold_trade": "0.1"},
              "ETH.F": {"balance": "0.5", "hold_trade": "0.0"},
              "SOL.S": {"balance": "4.0", "hold_trade": "0.0"}
            }
            """.trimIndent()
        )
        val entries = KrakenAccountingEngine.parseBalanceExMap(rawBalanceJson)
        assertEquals(150.0, entries["ZUSD"]?.freeBalance ?: 0.0, 0.01)
        assertEquals(0.4, entries["XETH"]?.freeBalance ?: 0.0, 0.001)

        // Ledger shows:
        // 1) Deposited 1.0 ETH when ETH was worth $3,600 (via historicalPriceLookup -> $3,600 deposit!)
        // 2) Instant Convert spend $500 USD -> receive 4.0 SOL (avg cost = $125/SOL)
        // 3) Earn reward +0.02 ETH worth $40 at spot crash -> zero extra deposit basis!
        // Now ETH crashed to $2,000 and SOL crashed to $70:
        // Total ETH held = 0.5 (spot inc 0.1 hold) + 0.5 (ETH.F earn) = 1.0 ETH -> $2,000
        // SOL.S = 4.0 SOL -> $280
        // ZUSD = $200 ($150 free + $50 held)
        // Total Equity = $2,480 vs Deposits ($3,600 ETH + $500 implied instant buy? Wait: only external USD/crypto deposits add to totalDepositsUsd -> $3,600 external ETH deposit).
        // Let's include an external $600 USD deposit that funded the instant convert -> total deposits = $4,200!
        val ledgers = listOf(
            KrakenLedgerEntry("LD1", "DEP_ETH", 1_700_000_000.0, "deposit", "", "XETH", "ETH", 1.0, 0.0, 1.0),
            KrakenLedgerEntry("LD2", "DEP_USD", 1_700_001_000.0, "deposit", "", "ZUSD", "USD", 600.0, 0.0, 600.0),
            KrakenLedgerEntry("LD3", "CONV_1", 1_700_002_000.0, "spend", "instant", "ZUSD", "USD", -495.0, 5.0, 100.0),
            KrakenLedgerEntry("LD4", "CONV_1", 1_700_002_000.0, "receive", "instant", "SOL", "SOL", 4.0, 0.0, 4.0)
        )

        val report = KrakenAccountingEngine.computeTrueAccountReport(
            balanceExEntries = entries,
            tradeBalance = null,
            trades = emptyList(),
            ledgers = ledgers,
            spotPricesUsd = mapOf("ETH" to 2_000.0, "SOL" to 70.0),
            fxRates = emptyMap(),
            historicalPriceLookup = { sym, _ -> if (sym == "ETH") 3_600.0 else null }
        )

        // Earn staked = 0.5 ETH ($1000) + 4.0 SOL ($280) = $1,280
        assertEquals(1280.0, report.stakedEarnTotalUsd, 0.01)
        // Open order holds = $50 USD + 0.1 ETH ($200) = $250
        assertEquals(250.0, report.heldInOrdersTotalUsd, 0.01)
        // Equity = $200 USD + $2,000 ETH + $280 SOL = $2,480
        assertEquals(2480.0, report.krakenEquityUsd, 0.01)
        // External Deposits = $3,600 (ETH) + $600 (USD) = $4,200
        assertEquals(4200.0, report.totalDepositsUsd, 0.01)
        // True Net P&L = $2,480 - $4,200 = -$1,720 (clearly negative!)
        assertEquals(-1720.0, report.trueNetPnlUsd, 0.01)
        assertTrue(report.trueNetPnlPct < -40.0)
        // SOL instant buy cost basis = ($495 + $5 fee) / 4.0 = $125
        assertEquals(125.0, report.costBasisBySymbolUsd["SOL"] ?: 0.0, 0.5)
    }

    @Test
    fun multiCurrencyCash_eurAndGbpConvertProperlyToUsdInSplitsAndLedger() {
        // Default EUR per USD = 0.92 => 92 EUR = $100 USD; GBP per USD = 0.79 => 79 GBP = $100 USD
        val account = UserAccount(
            userId = "u_fx",
            cashUsd = 50.0,
            cashEur = 92.0,
            cashGbp = 79.0,
            masterLiveRealMoney = true
        )
        val totalCash = BotAccountLedger.totalCashInUsdWithFx(account, emptyMap())
        assertEquals(250.0, totalCash, 0.5)

        val snapshot = KrakenBalanceSnapshot(
            usdFree = 50.0,
            assetBalances = mapOf("USDC" to 100.0),
            eurFree = 92.0,
            gbpFree = 79.0
        )
        val splits = BotAccountLedger.computeCapitalModeSplits(
            account = account,
            krakenLiveMode = true,
            liveKrakenSnapshot = snapshot,
            fxRates = emptyMap()
        )
        assertEquals(250.0, splits.krakenLiveUsdCash, 0.5)
        assertEquals(100.0, splits.krakenLiveCryptoDollarUsd, 0.01)
        assertEquals(350.0, splits.krakenLiveTotalCashUsd, 0.5)
    }

    @Test
    fun unverifiedRestrictedApiKey_neverFabricatesPositiveGainsOrThousandDollarBaseline() {
        val balanceEx = mapOf(
            "ZUSD" to KrakenBalanceExEntry("ZUSD", 420.0, 0.0),
            "XXBT" to KrakenBalanceExEntry("XXBT", 0.01, 0.0)
        )
        // Restricted key fails both TradesHistory & Ledgers queries
        val report = KrakenAccountingEngine.computeTrueAccountReport(
            balanceExEntries = balanceEx,
            tradeBalance = null,
            trades = emptyList(),
            ledgers = emptyList(),
            spotPricesUsd = mapOf("BTC" to 60_000.0),
            fxRates = emptyMap(),
            tradesQuerySucceeded = false,
            ledgersQuerySucceeded = false
        )

        assertFalse(report.hasVerifiedBasis)
        assertTrue(report.historyPartialOrRestricted)
        assertEquals(0.0, report.startingCapitalUsd, 0.001)
        assertEquals(0.0, report.trueNetPnlUsd, 0.001)
        assertEquals(1020.0, report.krakenEquityUsd, 0.01)

        val account = UserAccount(
            userId = "u_unverified",
            cashUsd = 420.0,
            startingBalanceUsd = 0.0,
            masterLiveRealMoney = true,
            krakenBasisVerified = false
        )
        val positions = listOf(
            PortfolioPosition(symbol = "BTC", name = "Bitcoin", category = "CRYPTO", quantity = 0.01, entryPriceUsd = 0.0)
        )
        val quotes = mapOf("BTC" to fakeQuote("BTC", 60_000.0))

        val (accurateNet, accuratePct) = BotAccountLedger.computeAccurateNetReturn(
            account = account,
            totalEquityUsd = 1020.0,
            krakenReport = report
        )
        assertEquals("Never treat unverified equity minus $0 as +$1020 gain", 0.0, accurateNet, 0.01)
        assertEquals(0.0, accuratePct, 0.01)

        val liveSummary = PortfolioAnalyticsEngine.computeLivePnlSummary(
            account = account,
            positions = positions,
            trades = emptyList(),
            equityHistory = emptyList<EquityPoint>(),
            quotesMap = quotes,
            totalEquityUsd = 1020.0,
            krakenReport = report
        )
        assertEquals(0.0, liveSummary.unrealizedPnlUsd, 0.01)
        assertEquals(0.0, liveSummary.netTotalPnlUsd, 0.01)

        val totals = PortfolioAnalyticsEngine.computeAccountAssetTotals(
            cashUsd = account.cashUsd,
            positions = positions,
            quotesMap = quotes,
            account = account,
            krakenReport = report
        )
        assertEquals(0.0, totals.cryptoNetGainUsd, 0.01)
    }

    @Test
    fun viewModelLiveKrakenSync_populatesVerifiedBasisNegativePnlAndMergedTrades() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)

        val losingReport = KrakenAccountingEngine.computeTrueAccountReport(
            balanceExEntries = mapOf(
                "ZUSD" to KrakenBalanceExEntry("ZUSD", 500.0, 0.0),
                "XXBT" to KrakenBalanceExEntry("XXBT", 0.005, 0.0),
                "ETH.F" to KrakenBalanceExEntry("ETH.F", 0.1, 0.0)
            ),
            tradeBalance = null,
            trades = listOf(
                KrakenTradeFill("TX1", "XXBTZUSD", "BTC", "USD", "buy", "market", 95_000.0, 0.01, 950.0, 2.47, 1_700_020_000.0),
                KrakenTradeFill("TX2", "XXBTZUSD", "BTC", "USD", "sell", "market", 70_000.0, 0.005, 350.0, 0.91, 1_700_030_000.0)
            ),
            ledgers = listOf(
                KrakenLedgerEntry("L1", "D1", 1_700_000_000.0, "deposit", "", "ZUSD", "USD", 2200.0, 0.0, 2200.0),
                KrakenLedgerEntry("L2", "W1", 1_700_010_000.0, "withdrawal", "", "ZUSD", "USD", -200.0, 0.0, 2000.0)
            ),
            spotPricesUsd = mapOf("BTC" to 60_000.0, "ETH" to 2_000.0),
            fxRates = emptyMap()
        )
        // Equity = $500 cash + $300 BTC + $200 ETH.F earn = $1,000 vs $2,000 net deposits ($2,200 - $200) -> True Net = -$1,000

        val repo = FakeTradingCloudRepository(boundUid = "uid_kraken_loss").apply {
            strictAccountResult = Result.success(
                UserAccount(userId = "uid_kraken_loss", cashUsd = 1000.0, startingBalanceUsd = 1000.0)
            )
        }
        val fakeMarketRepo = object : MarketDataRepository() {
            override suspend fun fetchQuoteAndCharts(symbol: String): MarketQuoteSummary {
                delay(5)
                val px = when (symbol) {
                    "BTC" -> 60_000.0
                    "ETH" -> 2_000.0
                    else -> MarketCatalog.getBaselinePrice(symbol)
                }
                return fakeQuote(symbol, px)
            }

            override suspend fun fetchFxRates(): Map<String, Double> =
                SupportedCurrency.entries.associate { it.code to it.defaultRatePerUsd }

            override suspend fun refreshPrometheusMultiResourceIntelligence(
                quotesMap: Map<String, MarketQuoteSummary>,
                newsFeed: List<com.example.data.MarketNewsItem>
            ): PrometheusExternalResourceSnapshot = PrometheusExternalResourceSnapshot()

            override suspend fun fetchMarketNews(symbols: List<String>): List<com.example.data.MarketNewsItem> = emptyList()
        }

        val fakeKraken = object : KrakenExchangeClient() {
            override suspend fun fetchLiveBalances(): KrakenBalanceSnapshot {
                return KrakenBalanceSnapshot(
                    usdFree = 500.0,
                    assetBalances = mapOf("BTC" to 0.005),
                    lockedNonSpotUsd = losingReport.stakedEarnTotalUsd,
                    lockedAssetCount = 1,
                    stakedOrEarnBalances = mapOf("ETH" to 0.1),
                    accountingReport = losingReport
                )
            }
        }

        val store = ViewModelStore()
        val vm = TradingViewModel(
            appContext = context,
            firestoreRepo = repo,
            marketRepo = fakeMarketRepo,
            krakenClient = fakeKraken
        )
        store.put("kraken_loss_session", vm)

        fun drainUntil(timeoutMs: Long = 4_000L, predicate: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!predicate() && System.currentTimeMillis() < deadline) {
                dispatcher.scheduler.advanceTimeBy(50)
                dispatcher.scheduler.runCurrent()
                if (!predicate()) Thread.sleep(10)
            }
            dispatcher.scheduler.runCurrent()
        }

        drainUntil { vm.accountAvailability.value == CloudAvailability.READY && !vm.isRefreshingMarket.value }

        assertTrue(vm.saveKrakenApiCredentials("KRAKEN_KEY_1234567890", "dGVzdF9zZWNyZXRfYmFzZTY0X3ZhbGlkXzEyMzQ="))
        vm.toggleKrakenLiveMode()

        drainUntil {
            vm.krakenLiveMode.value &&
                !vm.isUpdatingLiveMode.value &&
                vm.accountState.value.krakenBasisVerified &&
                vm.positionsState.value.any { it.symbol == "BTC" && it.quantity > 0.0 } &&
                vm.tradesState.value.any { it.exchangeTxId == "TX1" }
        }

        val liveAcc = vm.accountState.value
        assertTrue(liveAcc.krakenBasisVerified)
        assertEquals(2000.0, liveAcc.startingBalanceUsd, 0.01)
        assertEquals(2200.0, liveAcc.krakenTotalDepositsUsd, 0.01)
        assertEquals(200.0, liveAcc.krakenTotalWithdrawalsUsd, 0.01)
        assertEquals(200.0, liveAcc.krakenStakedEarnUsd, 0.01)

        val btcPos = vm.positionsState.value.first { it.symbol == "BTC" }
        assertEquals(0.005, btcPos.quantity, 0.0001)
        assertEquals(95_247.0, btcPos.entryPriceUsd, 1.0)

        // Merged trades include Kraken fills!
        assertTrue(vm.tradesState.value.any { it.exchangeTxId == "TX1" })
        assertTrue(vm.tradesState.value.any { it.exchangeTxId == "TX2" })

        val equity = vm.totalEquityInUsd(liveAcc, vm.positionsState.value, vm.quotesMap.value)
        // $500 cash + 0.005 BTC * $60,000 ($300) + $200 staked ETH = $1,000
        assertEquals(1000.0, equity, 0.5)

        val summary = vm.computeLivePnlSummary(
            account = liveAcc,
            positions = vm.positionsState.value,
            trades = vm.tradesState.value,
            equityHistory = emptyList(),
            quotes = vm.quotesMap.value,
            totalEquityUsd = equity
        )
        assertTrue("Net total P&L must be negative (-$1000), was ${summary.netTotalPnlUsd}", summary.netTotalPnlUsd <= -999.0)
        assertTrue("Realized P&L must be negative, was ${summary.realizedPnlUsd}", summary.realizedPnlUsd < -120.0)
    }
}
