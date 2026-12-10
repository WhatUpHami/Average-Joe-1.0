package com.example.data

import kotlin.math.max
import kotlin.math.roundToInt

enum class BotFundingSource(val label: String) {
    DESK("Unified Wallet"),
    CRYPTO_BOT("Crypto Bot"),
    EXPERT_BOT("Deep Learning Agent"),
    EXPERT_CRYPTO_BOT("DL Agent Crypto")
}

data class BotFundingAvailability(
    val activePoolUsd: Double,
    val nonCryptoUsd: Double,
    val cryptoBackedUsd: Double,
    val usingFallbackMainCash: Boolean,
    val sourceLabel: String
)

object BotAccountLedger {
    fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun resolveSourceBot(reason: String): BotFundingSource {
        val isCrypto = reason.contains("CRYPTO", ignoreCase = true)
        return when {
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) && isCrypto -> BotFundingSource.EXPERT_CRYPTO_BOT
            PortfolioAnalyticsEngine.isCryptoBotTradeReason(reason) -> BotFundingSource.CRYPTO_BOT
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) -> BotFundingSource.EXPERT_BOT
            else -> BotFundingSource.DESK
        }
    }

    fun totalTradableUsdIncludingBots(account: UserAccount): Double {
        return max(0.0, account.cashUsd)
    }

    fun computeFundingAvailability(
        account: UserAccount,
        source: BotFundingSource
    ): BotFundingAvailability {
        val pool = max(0.0, account.cashUsd)
        return BotFundingAvailability(
            activePoolUsd = pool,
            nonCryptoUsd = pool,
            cryptoBackedUsd = pool,
            usingFallbackMainCash = false,
            sourceLabel = "${source.label} • Wallet Cash ($${round2(pool)})"
        )
    }

    fun allowedUsdForBuy(
        account: UserAccount,
        source: BotFundingSource,
        isStockPurchase: Boolean,
        stockGainPotentialPct: Double
    ): Pair<Double, Boolean> {
        val avail = computeFundingAvailability(account, source)
        return avail.activePoolUsd to false
    }

    fun applyBuyDebit(
        account: UserAccount,
        source: BotFundingSource,
        totalDebitUsd: Double,
        isStockPurchase: Boolean
    ): Pair<UserAccount, Map<String, Any>> {
        val debit = max(0.0, totalDebitUsd)
        val newCash = round2(max(0.0, account.cashUsd - debit))
        val updates = mutableMapOf<String, Any>(
            "cashUsd" to newCash,
            "cryptoBotCashUsd" to 0.0,
            "expertBotCashUsd" to 0.0,
            "expertCryptoBotCashUsd" to 0.0,
            "jointBotCashUsd" to 0.0
        )

        val updated = account.copy(
            cashUsd = newCash,
            cryptoBotCashUsd = 0.0,
            expertBotCashUsd = 0.0,
            expertCryptoBotCashUsd = 0.0,
            jointBotCashUsd = 0.0
        )
        return updated to updates
    }

    fun applySellCredit(
        account: UserAccount,
        source: BotFundingSource,
        symbol: String,
        tradableProceedsUsd: Double,
        realizedPnlUsd: Double,
        vaultDivertUsd: Double = 0.0
    ): Pair<UserAccount, Map<String, Any>> {
        val safeTradable = max(0.0, tradableProceedsUsd)
        val safeVaultDivert = max(0.0, vaultDivertUsd)
        val newCash = round2(account.cashUsd + safeTradable)
        val newVault = round2(account.lockedGainsVaultUsd + safeVaultDivert)
        var newCryptoIncome = account.cryptoBotIncomeUsd
        var newExpertIncome = account.expertBotIncomeUsd

        when (source) {
            BotFundingSource.CRYPTO_BOT -> {
                newCryptoIncome = round2(newCryptoIncome + realizedPnlUsd)
            }
            BotFundingSource.EXPERT_BOT, BotFundingSource.EXPERT_CRYPTO_BOT -> {
                newExpertIncome = round2(newExpertIncome + realizedPnlUsd)
            }
            BotFundingSource.DESK -> {
                if (MarketCatalog.isCryptoSymbol(symbol)) {
                    newCryptoIncome = round2(newCryptoIncome + realizedPnlUsd)
                }
            }
        }

        val updates = mutableMapOf<String, Any>(
            "cashUsd" to newCash,
            "lockedGainsVaultUsd" to newVault,
            "cryptoBotIncomeUsd" to newCryptoIncome,
            "expertBotIncomeUsd" to newExpertIncome
        )

        val updated = account.copy(
            cashUsd = newCash,
            lockedGainsVaultUsd = newVault,
            cryptoBotIncomeUsd = newCryptoIncome,
            expertBotIncomeUsd = newExpertIncome
        )
        return updated to updates
    }
}
