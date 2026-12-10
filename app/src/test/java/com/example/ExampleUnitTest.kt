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
            cryptoSignals.any { it.action in listOf("SCALP_BUY", "SWING_BUY", "LONG_BUY") }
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
    }
}
