package com.example

import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastBotEngine
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.OhlcvCandle
import com.example.data.PortfolioPosition
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.UserAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ExampleUnitTest {

    private fun simulateBotBuy(
        account: UserAccount,
        positions: MutableMap<String, PortfolioPosition>,
        symbol: String,
        priceUsd: Double,
        desiredUsd: Double,
        source: BotFundingSource
    ): Pair<Boolean, UserAccount> {
        val feeRate = account.feePercent / 100.0
        val (allowedUsd, usingFallback) = BotAccountLedger.allowedUsdForBuy(
            account = account,
            source = source,
            isStockPurchase = symbol != "BTC" && symbol != "ETH" && symbol != "SOL",
            stockGainPotentialPct = 85.0
        )
        assertFalse("AI bots must never fall back to main wallet cash", usingFallback)

        val maxAffordable = max(0.0, allowedUsd / (1.0 + feeRate))
        val allocationUsd = min(desiredUsd, min(account.maxBuyTrade, maxAffordable))
        if (allocationUsd < 1.0) {
            return false to account
        }

        val feeUsd = allocationUsd * feeRate
        val totalDebitUsd = allocationUsd + feeUsd
        val filledUnits = allocationUsd / priceUsd

        val existing = positions[symbol]
        val prevQty = existing?.quantity ?: 0.0
        val prevEntry = existing?.entryPriceUsd?.takeIf { it > 0.0 } ?: priceUsd
        val newTotalQty = prevQty + filledUnits
        val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * priceUsd)) / newTotalQty

        val (debitedAccount, _) = BotAccountLedger.applyBuyDebit(
            account = account,
            source = source,
            totalDebitUsd = totalDebitUsd,
            isStockPurchase = symbol != "BTC" && symbol != "ETH" && symbol != "SOL"
        )
        positions[symbol] = PortfolioPosition(
            symbol = symbol,
            name = symbol,
            category = if (symbol in listOf("BTC", "ETH", "SOL")) "Crypto" else "Stock",
            quantity = newTotalQty,
            entryPriceUsd = newAvgEntry
        )
        return true to debitedAccount
    }

    private fun simulateBotSell(
        account: UserAccount,
        positions: MutableMap<String, PortfolioPosition>,
        symbol: String,
        priceUsd: Double,
        sellFraction: Double = 1.0,
        reason: String
    ): Pair<Boolean, UserAccount> {
        val pos = positions[symbol] ?: return false to account
        if (pos.quantity <= 0.0) return false to account

        val qtyToSell = pos.quantity * sellFraction.coerceIn(0.0, 1.0)
        val grossUsd = qtyToSell * priceUsd
        if (grossUsd < 0.01) return false to account

        val feeRate = account.feePercent / 100.0
        val feeUsd = grossUsd * feeRate
        val netProceedsUsd = max(0.0, grossUsd - feeUsd)
        val realizedPnlUsd = (priceUsd - pos.entryPriceUsd) * qtyToSell - feeUsd
        val vaultDivertUsd = 0.0
        val tradableProceedsUsd = netProceedsUsd
        val sourceBot = BotAccountLedger.resolveSourceBot(reason)

        val (creditedAccount, _) = BotAccountLedger.applySellCredit(
            account = account,
            source = sourceBot,
            symbol = symbol,
            tradableProceedsUsd = tradableProceedsUsd,
            realizedPnlUsd = realizedPnlUsd,
            vaultDivertUsd = vaultDivertUsd
        )
        val remainingQty = max(0.0, pos.quantity - qtyToSell)
        val cleanedQty = if (remainingQty * priceUsd < 0.01) 0.0 else remainingQty
        positions[symbol] = pos.copy(
            quantity = cleanedQty,
            entryPriceUsd = if (cleanedQty > 0.0) pos.entryPriceUsd else 0.0
        )
        return true to creditedAccount
    }

    @Test
    fun simulatedBotTradesAndSales_conserveUnifiedWalletWithoutPhantomMoneyOrVault() {
        // 1. Fresh account with $75.00 unified wallet cash (no phantom segregated wallets, no vault)
        var account = UserAccount(
            cashUsd = 75.0,
            cryptoBotCashUsd = 0.0,
            expertBotCashUsd = 0.0,
            expertCryptoBotCashUsd = 0.0,
            aiBotStartingBalanceUsd = 75.0,
            lockedGainsVaultUsd = 0.0,
            feePercent = 0.10,
            vaultReservePct = 0.0,
            maxBuyTrade = 250.0,
            maxSellTrade = 250.0
        )
        assertEquals(75.0, BotAccountLedger.totalTradableUsdIncludingBots(account), 0.001)
        val positions = mutableMapOf<String, PortfolioPosition>()

        // 2. Simulate 3 rapid consecutive Crypto Bot BUY orders ($30 each) against $75 unified wallet
        // Trade 1: BTC $30 (+ $0.03 fee = $30.03 debit) -> remaining $44.97
        val (buy1Ok, accAfterBuy1) = simulateBotBuy(
            account = account,
            positions = positions,
            symbol = "BTC",
            priceUsd = 90000.0,
            desiredUsd = 30.0,
            source = BotFundingSource.CRYPTO_BOT
        )
        assertTrue(buy1Ok)
        account = accAfterBuy1
        assertEquals(44.97, account.cashUsd, 0.01)
        assertEquals(0.0, account.cryptoBotCashUsd, 0.001)

        // Trade 2: SOL $30 (+ $0.03 fee = $30.03 debit) -> remaining $14.94
        val (buy2Ok, accAfterBuy2) = simulateBotBuy(
            account = account,
            positions = positions,
            symbol = "SOL",
            priceUsd = 180.0,
            desiredUsd = 30.0,
            source = BotFundingSource.CRYPTO_BOT
        )
        assertTrue(buy2Ok)
        account = accAfterBuy2
        assertEquals(14.94, account.cashUsd, 0.01)

        // Trade 3: ETH desired $30, but only $14.94 left in unified wallet -> auto-caps to ~$14.93
        val (buy3Ok, accAfterBuy3) = simulateBotBuy(
            account = account,
            positions = positions,
            symbol = "ETH",
            priceUsd = 3000.0,
            desiredUsd = 30.0,
            source = BotFundingSource.CRYPTO_BOT
        )
        assertTrue(buy3Ok)
        account = accAfterBuy3
        assertEquals(0.0, account.cashUsd, 0.02)

        // Trade 4: Attempting another Crypto Bot buy when unified wallet is $0.00 MUST be rejected
        val (buy4Ok, accAfterBuy4) = simulateBotBuy(
            account = account,
            positions = positions,
            symbol = "BTC",
            priceUsd = 90000.0,
            desiredUsd = 20.0,
            source = BotFundingSource.CRYPTO_BOT
        )
        assertFalse("Crypto bot must reject buys when unified wallet cash is exhausted", buy4Ok)
        account = accAfterBuy4

        // 3. Simulate profitable Crypto Bot sale on BTC (+20% gain: $90,000 -> $108,000)
        // 100% of net proceeds ($35.96) return straight to unified cashUsd (no safety vault skim!)
        val (sell1Ok, accAfterSell1) = simulateBotSell(
            account = account,
            positions = positions,
            symbol = "BTC",
            priceUsd = 108000.0,
            sellFraction = 1.0,
            reason = "[CRYPTO-BOT • Momentum Scalp] Take profit hit"
        )
        assertTrue(sell1Ok)
        account = accAfterSell1
        assertEquals(0.0, positions["BTC"]?.quantity ?: 0.0, 1e-8)
        assertEquals(0.0, account.lockedGainsVaultUsd, 0.001)
        assertEquals(35.96, account.cashUsd, 0.03)
        assertEquals(5.96, account.cryptoBotIncomeUsd, 0.03)

        // 4. Simulate losing Crypto Bot sale on SOL (-10% stop loss: $180 -> $162)
        val (sell2Ok, accAfterSell2) = simulateBotSell(
            account = account,
            positions = positions,
            symbol = "SOL",
            priceUsd = 162.0,
            sellFraction = 1.0,
            reason = "[CRYPTO-BOT • Momentum Scalp] Trailing stop exit"
        )
        assertTrue(sell2Ok)
        account = accAfterSell2
        assertEquals(0.0, account.lockedGainsVaultUsd, 0.001)
        assertEquals(62.93, account.cashUsd, 0.04)

        // 5. Simulate Expert Bot stock buy (NVDA $40) and profitable sale (+15%) from unified wallet
        val (expertBuyOk, accAfterExpertBuy) = simulateBotBuy(
            account = account,
            positions = positions,
            symbol = "NVDA",
            priceUsd = 120.0,
            desiredUsd = 40.0,
            source = BotFundingSource.EXPERT_BOT
        )
        assertTrue(expertBuyOk)
        account = accAfterExpertBuy
        assertEquals(22.89, account.cashUsd, 0.04)

        val (expertSellOk, accAfterExpertSell) = simulateBotSell(
            account = account,
            positions = positions,
            symbol = "NVDA",
            priceUsd = 138.0,
            sellFraction = 1.0,
            reason = "[PROFIT-BOT • Nancy Pelosi Tracker] Target rotation"
        )
        assertTrue(expertSellOk)
        account = accAfterExpertSell
        assertEquals(0.0, account.lockedGainsVaultUsd, 0.001)
        assertTrue("Unified wallet cash should reflect 100% of net sale proceeds", account.cashUsd > 68.0)
        assertTrue("Expert Bot income should reflect realized gain", account.expertBotIncomeUsd > 5.0)
    }

    @Test
    fun botEngines_generateValidTradeAndExitSignals() {
        val account = UserAccount(
            cashUsd = 1000.0,
            cryptoBotCashUsd = 100.0,
            expertBotCashUsd = 100.0
        )
        val sampleCandles = List(30) { i ->
            val close = 100.0 + i * 0.5
            OhlcvCandle(
                timestampSec = 1700000000L + i * 60L,
                open = close - 0.2,
                high = close + 0.4,
                low = close - 0.4,
                close = close,
                volume = 1000.0 + i * 25.0
            )
        }
        val quotes = mapOf(
            "BTC" to MarketQuoteSummary(
                symbol = "BTC",
                name = "Bitcoin",
                category = "Crypto",
                priceUsd = 92500.0,
                change24hPct = 4.8,
                intervalMinutes = 1,
                sourceName = "Kraken",
                marketOpen = true,
                ema12 = 92100.0,
                ema26 = 91500.0,
                sma50 = 90800.0,
                rsi14 = 61.5,
                macd = 340.0,
                macdSignal = 220.0,
                macdHist = 120.0,
                volumeRatio = 1.65,
                dayHighUsd = 93000.0,
                dayLowUsd = 88000.0,
                recentCandles = sampleCandles,
                minuteSeries = List(30) { i -> 91000.0 + i * 55.0 },
                fiveMinBars = emptyList()
            ),
            "NVDA" to MarketQuoteSummary(
                symbol = "NVDA",
                name = "NVIDIA",
                category = "Stock",
                priceUsd = 135.0,
                change24hPct = 3.6,
                intervalMinutes = 1,
                sourceName = "Yahoo",
                marketOpen = true,
                ema12 = 134.2,
                ema26 = 132.8,
                sma50 = 130.5,
                rsi14 = 59.0,
                macd = 1.4,
                macdSignal = 0.9,
                macdHist = 0.5,
                volumeRatio = 1.42,
                dayHighUsd = 136.5,
                dayLowUsd = 129.0,
                recentCandles = sampleCandles,
                minuteSeries = List(30) { i -> 130.0 + i * 0.18 },
                fiveMinBars = emptyList()
            )
        )
        val cryptoSignals = CryptoFastBotEngine.evaluatePairs(
            config = CryptoFastBotConfig(enabled = true, orderSizeUsd = 25.0),
            quotesMap = quotes,
            positions = emptyList(),
            account = account,
            totalEquityUsd = 1000.0
        )
        assertTrue("Crypto bot engine should evaluate pairs", cryptoSignals.isNotEmpty())
        assertTrue(
            "Crypto bot engine must produce at least one actionable buy signal when unified cash is available",
            cryptoSignals.any { it.action in listOf("LONG_HOLD_BUY", "QUICK_SELL_BUY", "SCALP_BUY", "SWING_BUY", "LONG_BUY") }
        )

        val expertReport = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
            profile = InvestorPortfoliosCatalog.PROFILES.first(),
            allowCrossMarketAlpha = true,
            quotesMap = quotes,
            positions = emptyList(),
            account = account,
            totalEquityUsd = 1000.0,
            availableCashUsd = account.cashUsd
        )
        assertTrue("Expert bot engine should generate a valid plan", expertReport.topAlphaSymbol.isNotBlank())
        assertTrue(
            "Deep Learning Agent summary must report to Master Prometheus",
            expertReport.headlineSummary.contains("Reporting to Master Prometheus")
        )
        assertEquals(
            BotFundingSource.EXPERT_BOT,
            BotAccountLedger.resolveSourceBot("[DL AGENT • Warren Buffett] Buying AAPL")
        )
    }

    @Test
    fun dividendCalculator_computesWeightedYieldPayoutScheduleAndExcludesCrypto() {
        val positions = listOf(
            PortfolioPosition(symbol = "XOM", name = "Exxon Mobil Corp.", category = "ENERGY", quantity = 100.0, entryPriceUsd = 100.0),
            PortfolioPosition(symbol = "JPM", name = "JPMorgan Chase", category = "FINANCE", quantity = 50.0, entryPriceUsd = 200.0),
            PortfolioPosition(symbol = "TSLA", name = "Tesla Inc.", category = "TECH", quantity = 20.0, entryPriceUsd = 250.0),
            // Crypto must be excluded from stock/ETF dividend calculator
            PortfolioPosition(symbol = "BTC", name = "Bitcoin", category = "CRYPTO", quantity = 1.0, entryPriceUsd = 90000.0)
        )
        fun quote(sym: String, px: Double) = MarketQuoteSummary(
            symbol = sym,
            name = sym,
            category = if (sym == "BTC") "CRYPTO" else "STOCK",
            priceUsd = px,
            change24hPct = 0.0,
            intervalMinutes = 1,
            sourceName = "Test",
            marketOpen = true,
            ema12 = px,
            ema26 = px,
            sma50 = px,
            rsi14 = 50.0,
            macd = 0.0,
            macdSignal = 0.0,
            macdHist = 0.0,
            volumeRatio = 1.0,
            dayHighUsd = px,
            dayLowUsd = px,
            recentCandles = emptyList(),
            minuteSeries = emptyList(),
            fiveMinBars = emptyList()
        )
        val quotes = mapOf(
            "XOM" to quote("XOM", 100.0),   // $10,000 @ 3.35% = $335.00/yr
            "JPM" to quote("JPM", 200.0),   // $10,000 @ 2.15% = $215.00/yr
            "TSLA" to quote("TSLA", 250.0), // $5,000  @ 0.00% = $0.00/yr
            "BTC" to quote("BTC", 90000.0)  // Excluded
        )

        val summary = com.example.data.DividendCalculatorEngine.calculatePortfolioDividends(
            positions = positions,
            quotesMap = quotes,
            dripHorizonYears = 10
        )

        // Held equities = $25,000 (BTC excluded)
        assertEquals(3, summary.heldStockEtfCount)
        assertEquals(2, summary.dividendPayerCount)
        assertEquals(25000.0, summary.totalHeldEquitiesValueUsd, 0.01)
        assertEquals(20000.0, summary.dividendPayingValueUsd, 0.01)
        // Total annual dividend = $335 + $215 = $550 -> weighted yield = 2.20%
        assertEquals(550.0, summary.totalAnnualDividendUsd, 0.05)
        assertEquals(2.20, summary.weightedYieldPct, 0.02)
        assertEquals(12, summary.monthlySchedule.size)
        // Sum of 12-month payout bars should match annual dividend
        val scheduleSum = summary.monthlySchedule.sumOf { it.totalPayoutUsd }
        assertEquals(550.0, scheduleSum, 0.10)
        // Upcoming payout must exist
        assertTrue("Expected at least one upcoming dividend payout", summary.nextPayoutEvent != null)
        // DRIP over 10 years must exceed non-DRIP balance & income
        assertTrue(
            "DRIP balance must exceed non-DRIP balance",
            summary.dripProjection.projectedEndBalanceDripUsd > summary.dripProjection.projectedEndBalanceNoDripUsd
        )
        assertTrue(
            "DRIP annual income must exceed non-DRIP annual income",
            summary.dripProjection.projectedAnnualIncomeDripUsd > summary.dripProjection.projectedAnnualIncomeNoDripUsd
        )

        // Sector & Dividend Concentration Heatmap checks
        assertEquals(3, summary.sectorSlices.size)
        val totalSectorWeight = summary.sectorSlices.sumOf { it.weightPct }
        assertEquals(100.0, totalSectorWeight, 0.2)
        val totalDivShare = summary.sectorSlices.sumOf { it.dividendSharePct }
        assertEquals(100.0, totalDivShare, 0.2)
        val energySlice = summary.sectorSlices.first { it.sector == "Energy" }
        assertEquals(40.0, energySlice.weightPct, 0.1)
        assertEquals(com.example.data.SectorRiskLevel.CONCENTRATED, energySlice.riskLevel)
        assertTrue("Expected concentration warning when Energy is 40%", summary.concentrationWarning != null)
        assertTrue("Diversification score should be within 10..100", summary.diversificationScore in 10..100)

        // Ex-Dividend Cutoff Alert Banner checks
        assertEquals(2, summary.exDividendAlerts.size)
        assertTrue(
            "Ex-dividend alerts must be sorted by soonest cutoff first",
            summary.exDividendAlerts[0].daysUntilExDiv <= summary.exDividendAlerts[1].daysUntilExDiv
        )
        val marketAlerts = com.example.data.DividendCalculatorEngine.upcomingMarketExDividendAlerts(
            positions = positions,
            quotesMap = quotes,
            limit = 6
        )
        assertEquals(6, marketAlerts.size)
    }

    @Test
    fun rsiTechnicalCalculator_detectsOverboughtOversoldAndFlatNeutral() {
        val rising = List(25) { i -> 100.0 + i * 2.5 }
        val risingRsi = com.example.ui.RsiTechnicalCalculator.computeRsiSeries(rising, period = 14)
        assertEquals(rising.size, risingRsi.size)
        assertTrue("Steadily rising closes should be overbought (>=70)", risingRsi.last() >= 70.0)
        assertEquals(
            com.example.ui.RsiSignalZone.OVERBOUGHT,
            com.example.ui.RsiTechnicalCalculator.classifyZone(risingRsi.last())
        )

        val falling = List(25) { i -> 200.0 - i * 2.5 }
        val fallingRsi = com.example.ui.RsiTechnicalCalculator.computeRsiSeries(falling, period = 14)
        assertTrue("Steadily falling closes should be oversold (<=30)", fallingRsi.last() <= 30.0)
        assertEquals(
            com.example.ui.RsiSignalZone.OVERSOLD,
            com.example.ui.RsiTechnicalCalculator.classifyZone(fallingRsi.last())
        )

        val flat = List(20) { 100.0 }
        val flatRsi = com.example.ui.RsiTechnicalCalculator.computeRsiSeries(flat, period = 14)
        assertEquals(50.0, flatRsi.last(), 0.01)
    }

    @Test
    fun apiErrorDiagnostics_explainsRootCauseForCommonApiFailures() {
        val missingKeyAlert = com.example.ui.CriticalApiErrorAlert(
            provider = "KRAKEN EXCHANGE API",
            title = "Kraken API Keys Missing",
            detailMessage = "Set KRAKEN_API_KEY & KRAKEN_API_SECRET",
            endpointOrSymbol = "/0/private/Balance",
            timestampLabel = "Now"
        )
        val missingDiag = com.example.ui.ApiErrorDiagnostics.diagnose(missingKeyAlert)
        assertTrue(missingDiag.causeCategory.contains("CREDENTIALS"))
        assertTrue(missingDiag.whyItHappened.isNotBlank())

        val rateLimitAlert = com.example.ui.CriticalApiErrorAlert(
            provider = "MARKET DATA API",
            title = "HTTP 429 Too Many Requests",
            detailMessage = "Rate limit exceeded",
            endpointOrSymbol = "NVDA",
            timestampLabel = "Now"
        )
        val rateDiag = com.example.ui.ApiErrorDiagnostics.diagnose(rateLimitAlert)
        assertTrue(rateDiag.causeCategory.contains("RATE LIMIT"))

        val fundsAlert = com.example.ui.CriticalApiErrorAlert(
            provider = "KRAKEN EXCHANGE API",
            title = "Kraken Live Buy Order Failed (BTC)",
            detailMessage = "EOrder:Insufficient funds",
            endpointOrSymbol = "/0/private/AddOrder (BTC)",
            timestampLabel = "Now"
        )
        val fundsDiag = com.example.ui.ApiErrorDiagnostics.diagnose(fundsAlert)
        assertTrue(fundsDiag.causeCategory.contains("BALANCE"))
    }

    @Test
    fun preTradeFundsGuard_autoBumpsUnderMinToKrakenFloorOrBlocksWhenShort() {
        // 1. Undersized $5 live BTC buy auto-bumps to $10 Kraken floor when cash ($20) allows
        val bumpedBuy = com.example.data.PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            requestedNotionalUsd = 5.0,
            availableCashUsd = 20.0,
            feePercent = 0.10,
            maxBuyTradeLimit = 250.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertTrue(bumpedBuy.approved)
        assertTrue(bumpedBuy.wasAutoBumpedToMin)
        assertFalse(bumpedBuy.wasAutoTrimmed)
        assertEquals(10.0, bumpedBuy.approvedNotionalUsd, 0.01)

        // 2. Undersized $5 live buy BLOCKED when free cash ($8) cannot cover min + fee/buffer
        val blockedInsufficient = com.example.data.PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            requestedNotionalUsd = 5.0,
            availableCashUsd = 8.0,
            feePercent = 0.10,
            maxBuyTradeLimit = 250.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertFalse(blockedInsufficient.approved)
        assertTrue(blockedInsufficient.rejectionReason?.contains("shortfall", ignoreCase = true) == true)

        // 3. Undersized $5 live buy BLOCKED when maxBuyTradeLimit ($8) is below Kraken floor
        val blockedByCap = com.example.data.PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            requestedNotionalUsd = 5.0,
            availableCashUsd = 50.0,
            feePercent = 0.10,
            maxBuyTradeLimit = 8.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertFalse(blockedByCap.approved)
        assertTrue(blockedByCap.rejectionReason?.contains("Max Buy Cap", ignoreCase = true) == true)

        // 4. Oversized $100 buy auto-trims to max affordable under $40 cash after fee + 0.5% live buffer
        val trimmedBuy = com.example.data.PreTradeFundsGuard.verifyAndSizeBuyOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            requestedNotionalUsd = 100.0,
            availableCashUsd = 40.0,
            feePercent = 0.10,
            maxBuyTradeLimit = 250.0,
            killSwitchActive = false,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertTrue(trimmedBuy.approved)
        assertTrue(trimmedBuy.wasAutoTrimmed)
        assertFalse(trimmedBuy.wasAutoBumpedToMin)
        assertTrue(trimmedBuy.approvedNotionalUsd in 39.0..39.85)

        // 5. Undersized sell auto-bumps when holdings cover Kraken min, or blocks if holdings too small
        val bumpedSell = com.example.data.PreTradeFundsGuard.verifyAndSizeSellOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            availableUnits = 0.0003,
            customUsdAmount = 4.0,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertTrue(bumpedSell.approved)
        assertTrue(bumpedSell.wasAutoBumpedToMin)
        assertTrue(bumpedSell.approvedUnits >= 0.0001 - 1e-12)

        val blockedSell = com.example.data.PreTradeFundsGuard.verifyAndSizeSellOrder(
            symbol = "BTC",
            priceUsd = 100000.0,
            availableUnits = 0.00005,
            sellAll = true,
            isLiveExchangeOrder = true,
            krakenOrderMinUnits = 0.0001,
            krakenCostMinUsd = 10.0,
            lotDecimals = 8
        )
        assertFalse(blockedSell.approved)
    }

    @Test
    fun krakenExchangeClient_normalizesSpotAssetsComputesSpreadAndFormatsVolume() {
        assertEquals("XRP", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XXRP"))
        assertEquals("XRP", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XRP"))
        assertEquals("XLM", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XLM"))
        assertEquals("XTZ", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XTZ"))
        assertEquals("ZEC", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("ZEC"))
        assertEquals("BTC", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XXBT"))
        assertEquals("USD", com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("ZUSD"))
        assertEquals(null, com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("XETH.S"))
        assertEquals(null, com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("USD.F"))
        assertEquals(null, com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("ETH2"))
        assertEquals(null, com.example.data.KrakenExchangeClient.normalizeSpotBalanceAsset("BTC.HOLD"))

        val spreadPct = com.example.data.KrakenExchangeClient.computeSpreadPct(99950.0, 100050.0)
        assertEquals(0.09995, spreadPct, 0.001)
        assertEquals(0.0, com.example.data.KrakenExchangeClient.computeSpreadPct(0.0, 100.0), 0.0)

        assertEquals("0.00125", com.example.data.KrakenExchangeClient.formatKrakenVolume(0.00125000, lotDecimals = 8))
        assertEquals("12.34", com.example.data.KrakenExchangeClient.formatKrakenVolume(12.3400, lotDecimals = 4))

        val snapshot = com.example.data.KrakenExchangeClient.parseBalanceEntries(
            rawEntries = mapOf(
                "ZUSD" to 125.50,
                "ZEUR" to 40.25,
                "ZGBP" to 15.00,
                "ZJPY" to 2000.0,
                "ZCAD" to 30.75,
                "XXBT" to 0.015,
                "XXRP" to 100.0,
                "XETH.S" to 0.5,
                "USD.F" to 25.0,
                "ETH2" to 0.25,
                "BTC.HOLD" to 0.10
            ),
            sourceTransport = "WS"
        )
        assertEquals(125.50, snapshot.usdFree, 0.001)
        assertEquals(40.25, snapshot.eurFree, 0.001)
        assertEquals(15.00, snapshot.gbpFree, 0.001)
        assertEquals(2000.0, snapshot.jpyFree, 0.001)
        assertEquals(30.75, snapshot.cadFree, 0.001)
        assertEquals(0.015, snapshot.assetBalances["BTC"] ?: 0.0, 1e-6)
        assertEquals(100.0, snapshot.assetBalances["XRP"] ?: 0.0, 1e-6)
        assertFalse(snapshot.assetBalances.containsKey("ETH"))
        assertEquals(25.0, snapshot.lockedNonSpotUsd, 0.001)
        assertEquals(4, snapshot.lockedAssetCount)
        assertEquals("WS", snapshot.sourceTransport)
    }

    @Test
    fun dividendReinvestmentAllocator_targetsUnderweightSectorsAndRespectsOverrides() {
        val positions = listOf(
            PortfolioPosition(symbol = "AAPL", name = "Apple Inc.", category = "TECH", quantity = 40.0, entryPriceUsd = 200.0),
            PortfolioPosition(symbol = "MSFT", name = "Microsoft Corp.", category = "TECH", quantity = 5.0, entryPriceUsd = 400.0)
        )
        fun quote(sym: String, px: Double) = MarketQuoteSummary(
            symbol = sym,
            name = sym,
            category = "STOCK",
            priceUsd = px,
            change24hPct = 0.0,
            intervalMinutes = 1,
            sourceName = "Test",
            marketOpen = true,
            ema12 = px,
            ema26 = px,
            sma50 = px,
            rsi14 = 50.0,
            macd = 0.0,
            macdSignal = 0.0,
            macdHist = 0.0,
            volumeRatio = 1.0,
            dayHighUsd = px,
            dayLowUsd = px,
            recentCandles = emptyList(),
            minuteSeries = emptyList(),
            fiveMinBars = emptyList()
        )
        val quotes = mapOf(
            "AAPL" to quote("AAPL", 200.0), // $8,000 Tech
            "MSFT" to quote("MSFT", 400.0)  // $2,000 Tech -> 100% Tech portfolio
        )

        val autoPlan = com.example.data.DividendCalculatorEngine.computeDividendReinvestmentPlan(
            positions = positions,
            quotesMap = quotes,
            totalReinvestUsd = 2000.0,
            strategyMode = com.example.data.AllocatorStrategyMode.AUTO_UNDERWEIGHT
        )
        assertTrue(autoPlan.allocations.isNotEmpty())
        assertEquals(100.0, autoPlan.allocations.sumOf { it.targetWeightPct }, 0.05)
        assertEquals(2000.0, autoPlan.allocations.sumOf { it.allocatedUsd }, 0.05)
        assertTrue(
            "Auto-underweight allocator must steer away from 100% Technology concentration",
            autoPlan.allocations.none { it.sector == "Technology" }
        )
        assertTrue(
            "Reinvesting $2k into underweight income sectors must raise diversification score",
            autoPlan.afterDiversificationScore > autoPlan.beforeDiversificationScore
        )
        assertTrue(
            "Reinvesting into dividend payers must lift projected annual income",
            autoPlan.projectedAnnualIncomeLiftUsd > 0.0
        )

        val customPlan = com.example.data.DividendCalculatorEngine.computeDividendReinvestmentPlan(
            positions = positions,
            quotesMap = quotes,
            totalReinvestUsd = 1000.0,
            strategyMode = com.example.data.AllocatorStrategyMode.CUSTOM_OVERRIDES,
            customWeightOverrides = mapOf("SCHD" to 60.0, "O" to 60.0)
        )
        assertEquals(100.0, customPlan.allocations.sumOf { it.targetWeightPct }, 0.05)
        assertEquals(1000.0, customPlan.allocations.sumOf { it.allocatedUsd }, 0.05)
        val schdAlloc = customPlan.allocations.first { it.symbol == "SCHD" }
        val oAlloc = customPlan.allocations.first { it.symbol == "O" }
        assertEquals(schdAlloc.targetWeightPct, oAlloc.targetWeightPct, 0.5)
    }

    @Test
    fun slippageAndAuditTracker_computesBuySellSlippageAndVerifiesHashChain() {
        // 1. Buy filled slightly above benchmark price -> positive slippage cost
        val buySlip = com.example.data.SlippageAndAuditTracker.computeSlippage(
            action = "BUY",
            expectedPriceUsd = 100.0,
            executedPriceUsd = 100.25,
            quantity = 4.0
        )
        assertEquals(0.25, buySlip.slippagePct, 0.001)
        assertEquals(1.00, buySlip.slippageUsd, 0.01)
        assertFalse(buySlip.isPriceImprovement)

        // 2. Sell filled above benchmark price -> negative slippage (price improvement)
        val sellImprovement = com.example.data.SlippageAndAuditTracker.computeSlippage(
            action = "SELL",
            expectedPriceUsd = 100.0,
            executedPriceUsd = 100.50,
            quantity = 2.0
        )
        assertEquals(-0.50, sellImprovement.slippagePct, 0.001)
        assertEquals(-1.00, sellImprovement.slippageUsd, 0.01)
        assertTrue(sellImprovement.isPriceImprovement)

        // 3. Portfolio stats aggregate measured trades accurately
        val stats = com.example.data.SlippageAndAuditTracker.computePortfolioSlippageStats(
            listOf(
                com.example.data.TradeRecord(
                    symbol = "BTC",
                    action = "BUY",
                    priceUsd = 100.25,
                    expectedPriceUsd = 100.0,
                    slippagePct = buySlip.slippagePct,
                    slippageUsd = buySlip.slippageUsd
                ),
                com.example.data.TradeRecord(
                    symbol = "BTC",
                    action = "SELL",
                    priceUsd = 100.50,
                    expectedPriceUsd = 100.0,
                    slippagePct = sellImprovement.slippagePct,
                    slippageUsd = sellImprovement.slippageUsd
                )
            )
        )
        assertEquals(2, stats.measuredFillCount)
        assertEquals(-0.125, stats.avgSlippagePct, 0.001)
        assertEquals(0.0, stats.netSlippageUsd, 0.01)

        // 4. SHA-256 hash chain verifies authentic sequence & rejects tampering
        val h1 = com.example.data.SlippageAndAuditTracker.computeAuditEntryHash(
            prevHash = "GENESIS",
            userId = "uid-123",
            actor = "CLOUD_WORKER",
            eventType = "ORDER_FILLED",
            symbol = "BTC",
            summary = "Bought BTC",
            exchangeTxId = "OX1234",
            timeLabel = "2026-12-10 09:00:00"
        )
        val h2 = com.example.data.SlippageAndAuditTracker.computeAuditEntryHash(
            prevHash = h1,
            userId = "uid-123",
            actor = "PHONE_DESK",
            eventType = "MODE_SWITCH",
            symbol = "SYSTEM",
            summary = "Switched to CLOUD",
            exchangeTxId = "",
            timeLabel = "2026-12-10 09:05:00"
        )
        val entry1 = com.example.data.AuditLogEntry(
            userId = "uid-123",
            actor = "CLOUD_WORKER",
            eventType = "ORDER_FILLED",
            symbol = "BTC",
            summary = "Bought BTC",
            exchangeTxId = "OX1234",
            timeLabel = "2026-12-10 09:00:00",
            prevHash = "GENESIS",
            entryHash = h1
        )
        val entry2 = com.example.data.AuditLogEntry(
            userId = "uid-123",
            actor = "PHONE_DESK",
            eventType = "MODE_SWITCH",
            symbol = "SYSTEM",
            summary = "Switched to CLOUD",
            exchangeTxId = "",
            timeLabel = "2026-12-10 09:05:00",
            prevHash = h1,
            entryHash = h2
        )
        assertTrue(com.example.data.SlippageAndAuditTracker.verifyHashChain(listOf(entry2, entry1)))
        assertFalse(
            com.example.data.SlippageAndAuditTracker.verifyHashChain(
                listOf(entry2, entry1.copy(summary = "Tampered summary"))
            )
        )

        // 5. Heartbeat age status transitions cleanly
        val (offlineLabel, offlineOk) = com.example.data.SlippageAndAuditTracker.formatHeartbeatAge(0L, 1_000_000L)
        assertFalse(offlineOk)
        assertTrue(offlineLabel.contains("OFFLINE"))

        val (onlineLabel, onlineOk) = com.example.data.SlippageAndAuditTracker.formatHeartbeatAge(990_000L, 1_000_000L)
        assertTrue(onlineOk)
        assertTrue(onlineLabel.contains("ONLINE"))

        val (staleLabel, staleOk) = com.example.data.SlippageAndAuditTracker.formatHeartbeatAge(700_000L, 1_000_000L)
        assertFalse(staleOk)
        assertTrue(staleLabel.contains("STALE"))
    }

    @Test
    fun slippageCircuitBreaker_passesTightSpreadsAndRoutesOrBlocksWideSpreads() {
        // 1. Tight spread (10 bps) within 35 bps limit -> PASS
        val pass = com.example.data.SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
            symbol = "BTC",
            side = "BUY",
            bidPriceUsd = 99950.0,
            askPriceUsd = 100050.0,
            spreadPct = 0.0,
            referencePriceUsd = 100000.0,
            maxSlippageBps = 35.0,
            limitFallbackEnabled = true
        )
        assertFalse(pass.tripped)
        assertEquals("PASS", pass.fallbackAction)
        assertTrue(pass.spreadBps in 9.5..10.5)

        // 2. Wide spread (80 bps) above 35 bps ceiling with fallback enabled -> LIMIT_FALLBACK @ bid
        val fallback = com.example.data.SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
            symbol = "SOL",
            side = "BUY",
            bidPriceUsd = 99.60,
            askPriceUsd = 100.40,
            spreadPct = 0.0,
            referencePriceUsd = 100.0,
            maxSlippageBps = 35.0,
            limitFallbackEnabled = true
        )
        assertTrue(fallback.tripped)
        assertEquals("LIMIT_FALLBACK", fallback.fallbackAction)
        assertEquals(99.60, fallback.recommendedLimitPriceUsd, 0.01)

        // 3. Wide spread on SELL with fallback disabled -> BLOCKED
        val blocked = com.example.data.SlippageAndAuditTracker.evaluateSpreadCircuitBreaker(
            symbol = "ETH",
            side = "SELL",
            bidPriceUsd = 2970.0,
            askPriceUsd = 3030.0,
            spreadPct = 0.0,
            referencePriceUsd = 3000.0,
            maxSlippageBps = 35.0,
            limitFallbackEnabled = false
        )
        assertTrue(blocked.tripped)
        assertEquals("BLOCKED", blocked.fallbackAction)
    }

    @Test
    fun taxAndEodSummary_aggregatesRealizedGainsHarvestableLossesAndCheckpoints() {
        val positions = listOf(
            PortfolioPosition(symbol = "NVDA", name = "NVIDIA", category = "TECH", quantity = 10.0, entryPriceUsd = 150.0),
            PortfolioPosition(symbol = "AAPL", name = "Apple", category = "TECH", quantity = 5.0, entryPriceUsd = 200.0)
        )
        fun quote(sym: String, px: Double) = MarketQuoteSummary(
            symbol = sym,
            name = sym,
            category = "TECH",
            priceUsd = px,
            change24hPct = 0.0,
            intervalMinutes = 1,
            sourceName = "Test",
            marketOpen = true,
            ema12 = px,
            ema26 = px,
            sma50 = px,
            rsi14 = 50.0,
            macd = 0.0,
            macdSignal = 0.0,
            macdHist = 0.0,
            volumeRatio = 1.0,
            dayHighUsd = px,
            dayLowUsd = px,
            recentCandles = emptyList(),
            minuteSeries = emptyList(),
            fiveMinBars = emptyList()
        )
        val quotes = mapOf(
            "NVDA" to quote("NVDA", 120.0), // -$300 unrealized loss
            "AAPL" to quote("AAPL", 220.0)  // +$100 unrealized gain (excluded from losses)
        )
        val trades = listOf(
            com.example.data.TradeRecord(symbol = "BTC", action = "SELL", realizedPnlUsd = 500.0),
            com.example.data.TradeRecord(symbol = "SOL", action = "SELL", realizedPnlUsd = -100.0),
            com.example.data.TradeRecord(symbol = "ETH", action = "BUY", realizedPnlUsd = 0.0)
        )
        val equityHistory = listOf(
            com.example.data.EquityPoint(equityUsd = 1000.0, timeLabel = "10:00"),
            com.example.data.EquityPoint(equityUsd = 1250.0, timeLabel = "EOD 2026-12-09 (CLOUD)"),
            com.example.data.EquityPoint(equityUsd = 1320.0, timeLabel = "EOD 2026-12-10 (PHONE)")
        )
        val summary = com.example.data.SlippageAndAuditTracker.computeTaxAndEodSummary(
            positions = positions,
            quotesMap = quotes,
            trades = trades,
            equityHistory = equityHistory
        )
        assertEquals(500.0, summary.realizedGainsUsd, 0.01)
        assertEquals(-100.0, summary.realizedLossesUsd, 0.01)
        assertEquals(400.0, summary.netRealizedPnlUsd, 0.01)
        assertEquals(-300.0, summary.unrealizedLossesUsd, 0.01)
        assertEquals(1, summary.losingPositionCount)
        assertEquals(72.0, summary.estimatedTaxOffsetSavingsUsd, 0.01)
        assertEquals(2, summary.eodCheckpoints.size)
    }

    @Test
    fun workerConfigProbe_enforcesHttpsPublicHostsAndParsesReport() {
        // 1. Valid Cloud Run HTTPS URL normalizes cleanly
        val ok = com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://worker-abc-ue.a.run.app/health")
        assertTrue(ok.isSuccess)
        assertEquals("https://worker-abc-ue.a.run.app/config-check", ok.getOrNull())

        // 2. Rejects insecure HTTP and internal/metadata hosts
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("http://worker-abc-ue.a.run.app").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://localhost:8080").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://127.0.0.1").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://169.254.169.254").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://10.0.0.5").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://192.168.1.10").isFailure)
        assertTrue(com.example.data.WorkerConfigProbe.validateAndBuildConfigCheckUrl("https://user:pass@worker.a.run.app").isFailure)

        // 3. Parses /config-check JSON payload safely
        val parsed = com.example.data.WorkerConfigProbe.parseConfigCheckJson(
            """
            {
              "ok": true,
              "workerId": "cloud-worker-01",
              "status": "CLOUD_TRADING",
              "authProtected": true,
              "firestoreReachable": true,
              "accountDocExists": true,
              "executionMode": "CLOUD",
              "autoTradeEnabled": true,
              "killSwitchActive": false,
              "krakenConfigured": true,
              "krakenPublicReachable": true,
              "krakenPrivateAuthOk": true,
              "krakenCheckNote": "Kraken private spot auth verified",
              "pollIntervalMs": 15000,
              "maxSlippageBps": 35,
              "slippageLimitFallbackEnabled": true,
              "lastDailySnapshotDate": "2026-12-10",
              "lastDailySnapshotSource": "CLOUD_WORKER",
              "lastTickEpochMs": 1700000000000,
              "uptimeSec": 420
            }
            """.trimIndent()
        )
        assertTrue(parsed.ok)
        assertEquals("cloud-worker-01", parsed.workerId)
        assertEquals("CLOUD", parsed.executionMode)
        assertTrue(parsed.krakenPrivateAuthOk)
        assertEquals(35.0, parsed.maxSlippageBps, 0.01)
    }

    @Test
    fun networkEndpointTester_validatesHealthUrlSanitizesAndSummarizes() {
        val healthUrl = com.example.data.NetworkEndpointTester.validateAndBuildHealthUrl("https://worker-abc-ue.a.run.app/config-check")
        assertTrue(healthUrl.isSuccess)
        assertEquals("https://worker-abc-ue.a.run.app/health", healthUrl.getOrNull())

        assertTrue(com.example.data.NetworkEndpointTester.validateAndBuildHealthUrl("http://worker.a.run.app").isFailure)
        assertTrue(com.example.data.NetworkEndpointTester.validateAndBuildHealthUrl("https://169.254.169.254").isFailure)

        val scrubbed = com.example.data.NetworkEndpointTester.sanitizeMessage("Auth failed key=supersecret123&token=abc999")
        assertFalse(scrubbed.contains("supersecret123"))
        assertFalse(scrubbed.contains("abc999"))
        assertTrue(scrubbed.contains("[REDACTED]"))

        val summary = com.example.data.NetworkEndpointTester.summarizeResults(
            listOf(
                com.example.data.NetworkEndpointResult(
                    id = "yahoo_chart",
                    name = "Equities Chart Feed",
                    category = "MARKET",
                    endpointLabel = "query1.finance.yahoo.com",
                    status = com.example.data.EndpointProbeStatus.PASS,
                    httpCode = 200,
                    latencyMs = 120L,
                    detail = "HTTP 200"
                ),
                com.example.data.NetworkEndpointResult(
                    id = "kraken_private",
                    name = "Kraken Private Spot Auth",
                    category = "EXCHANGE",
                    endpointLabel = "api.kraken.com",
                    status = com.example.data.EndpointProbeStatus.SKIPPED,
                    detail = "Paper Mode"
                ),
                com.example.data.NetworkEndpointResult(
                    id = "worker_health",
                    name = "Cloud Worker /health",
                    category = "WORKER",
                    endpointLabel = "Cloud Run /health",
                    status = com.example.data.EndpointProbeStatus.FAIL,
                    detail = "HTTP 503"
                )
            )
        )
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.passedCount)
        assertEquals(1, summary.failedCount)
        assertEquals(1, summary.skippedCount)
    }

    @Test
    fun rsiCalculator_resamples1mTo5mOhlcvAndComputesRsi() {
        val baseTs = 1_700_000_100L // aligned to 300s boundary (1700000100 % 300 == 0)
        val candles1m = List(15) { i ->
            val px = 100.0 + i.toDouble()
            OhlcvCandle(
                timestampSec = baseTs + i * 60L,
                open = px,
                high = px + 1.5,
                low = px - 0.5,
                close = px + 0.5,
                volume = 10.0
            )
        }
        val bars5m = com.example.ui.RsiTechnicalCalculator.resampleCandles(candles1m, intervalMinutes = 5)
        assertEquals(3, bars5m.size)
        // First 5m bar spans i=0..4 -> open=100.0, high=105.5, low=99.5, close=104.5, volume=50.0
        assertEquals(100.0, bars5m[0].open, 0.001)
        assertEquals(105.5, bars5m[0].high, 0.001)
        assertEquals(99.5, bars5m[0].low, 0.001)
        assertEquals(104.5, bars5m[0].close, 0.001)
        assertEquals(50.0, bars5m[0].volume, 0.001)

        val rsi5m = com.example.ui.RsiTechnicalCalculator.computeRsiSeries(bars5m.map { it.close }, period = 14)
        assertEquals(3, rsi5m.size)
        assertTrue("Steadily rising 5m closes must yield bullish RSI > 70", rsi5m.last() >= 70.0)
    }
}



