package com.example.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class BotFundingSource(val label: String) {
    DESK("Main Wallet"),
    CRYPTO_BOT("Crypto Bot"),
    EXPERT_BOT("Expert Bot")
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
        return when {
            PortfolioAnalyticsEngine.isCryptoBotTradeReason(reason) -> BotFundingSource.CRYPTO_BOT
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) -> BotFundingSource.EXPERT_BOT
            else -> BotFundingSource.DESK
        }
    }

    fun totalTradableUsdIncludingBots(account: UserAccount): Double {
        return max(
            0.0,
            account.cashUsd + account.cryptoBotCashUsd + account.expertBotCashUsd + account.jointBotCashUsd
        )
    }

    fun computeFundingAvailability(
        account: UserAccount,
        source: BotFundingSource
    ): BotFundingAvailability {
        return when (source) {
            BotFundingSource.CRYPTO_BOT -> {
                if (account.cryptoBotCashUsd > 0.0) {
                    BotFundingAvailability(
                        activePoolUsd = account.cryptoBotCashUsd,
                        nonCryptoUsd = 0.0,
                        cryptoBackedUsd = account.cryptoBotCashUsd,
                        usingFallbackMainCash = false,
                        sourceLabel = "Crypto Bot Wallet ($${round2(account.cryptoBotCashUsd)})"
                    )
                } else {
                    // Fallback to main cash if segregated bot wallet is not yet funded
                    val fallback = account.cashUsd
                    BotFundingAvailability(
                        activePoolUsd = fallback,
                        nonCryptoUsd = fallback,
                        cryptoBackedUsd = 0.0,
                        usingFallbackMainCash = true,
                        sourceLabel = "Main Cash (Fallback)"
                    )
                }
            }
            BotFundingSource.EXPERT_BOT -> {
                if (account.expertBotCashUsd > 0.0) {
                    BotFundingAvailability(
                        activePoolUsd = account.expertBotCashUsd,
                        nonCryptoUsd = account.expertBotCashUsd,
                        cryptoBackedUsd = account.expertBotCashUsd,
                        usingFallbackMainCash = false,
                        sourceLabel = "Expert Bot Wallet ($${round2(account.expertBotCashUsd)})"
                    )
                } else {
                    // Fallback to main cash if segregated bot wallet is not yet funded
                    val fallback = account.cashUsd
                    BotFundingAvailability(
                        activePoolUsd = fallback,
                        nonCryptoUsd = fallback,
                        cryptoBackedUsd = 0.0,
                        usingFallbackMainCash = true,
                        sourceLabel = "Main Cash (Fallback)"
                    )
                }
            }
            BotFundingSource.DESK -> {
                BotFundingAvailability(
                    activePoolUsd = account.cashUsd,
                    nonCryptoUsd = account.cashUsd,
                    cryptoBackedUsd = 0.0,
                    usingFallbackMainCash = false,
                    sourceLabel = "Main Wallet ($${round2(account.cashUsd)})"
                )
            }
        }
    }

    /**
     * Segregated cash per bot pool. If the bot has dedicated funds in its wallet,
     * only that wallet's cash is tradable. If empty, falls back to main desk cash.
     */
    fun allowedUsdForBuy(
        account: UserAccount,
        source: BotFundingSource,
        isStockPurchase: Boolean,
        stockGainPotentialPct: Double
    ): Pair<Double, Boolean> {
        val avail = computeFundingAvailability(account, source)
        return avail.activePoolUsd to false
    }

    /**
     * Debits buy orders from the specific bot's segregated wallet, isolating
     * capital so Crypto Bot and Expert Bot never deplete each other's funds.
     */
    fun applyBuyDebit(
        account: UserAccount,
        source: BotFundingSource,
        totalDebitUsd: Double,
        isStockPurchase: Boolean
    ): Pair<UserAccount, Map<String, Any>> {
        val debit = max(0.0, totalDebitUsd)
        val updates = mutableMapOf<String, Any>()

        var newCash = account.cashUsd
        var newCryptoCash = account.cryptoBotCashUsd
        var newExpertCash = account.expertBotCashUsd

        when (source) {
            BotFundingSource.CRYPTO_BOT -> {
                if (newCryptoCash >= debit) {
                    newCryptoCash = round2(newCryptoCash - debit)
                } else {
                    val rem = debit - newCryptoCash
                    newCryptoCash = 0.0
                    newCash = round2(max(0.0, newCash - rem))
                }
            }
            BotFundingSource.EXPERT_BOT -> {
                if (newExpertCash >= debit) {
                    newExpertCash = round2(newExpertCash - debit)
                } else {
                    val rem = debit - newExpertCash
                    newExpertCash = 0.0
                    newCash = round2(max(0.0, newCash - rem))
                }
            }
            BotFundingSource.DESK -> {
                newCash = round2(max(0.0, newCash - debit))
            }
        }

        updates["cashUsd"] = newCash
        updates["cryptoBotCashUsd"] = newCryptoCash
        updates["expertBotCashUsd"] = newExpertCash

        val updated = account.copy(
            cashUsd = newCash,
            cryptoBotCashUsd = newCryptoCash,
            expertBotCashUsd = newExpertCash
        )
        return updated to updates
    }

    /**
     * Credits sell proceeds back to the originating bot's segregated wallet
     * and tracks individual bot income attribution.
     */
    fun applySellCredit(
        account: UserAccount,
        source: BotFundingSource,
        symbol: String,
        tradableProceedsUsd: Double,
        realizedPnlUsd: Double,
        vaultDivertUsd: Double
    ): Pair<UserAccount, Map<String, Any>> {
        val proceeds = max(0.0, tradableProceedsUsd)
        val updates = mutableMapOf<String, Any>()

        var newCash = account.cashUsd
        var newCryptoCash = account.cryptoBotCashUsd
        var newExpertCash = account.expertBotCashUsd
        var newCryptoIncome = account.cryptoBotIncomeUsd
        var newExpertIncome = account.expertBotIncomeUsd

        when (source) {
            BotFundingSource.CRYPTO_BOT -> {
                newCryptoCash = round2(newCryptoCash + proceeds)
                newCryptoIncome = round2(newCryptoIncome + realizedPnlUsd)
                updates["cryptoBotCashUsd"] = newCryptoCash
                updates["cryptoBotIncomeUsd"] = newCryptoIncome
            }
            BotFundingSource.EXPERT_BOT -> {
                newExpertCash = round2(newExpertCash + proceeds)
                newExpertIncome = round2(newExpertIncome + realizedPnlUsd)
                updates["expertBotCashUsd"] = newExpertCash
                updates["expertBotIncomeUsd"] = newExpertIncome
            }
            BotFundingSource.DESK -> {
                newCash = round2(newCash + proceeds)
                updates["cashUsd"] = newCash
            }
        }

        var updated = account.copy(
            cashUsd = newCash,
            cryptoBotCashUsd = newCryptoCash,
            expertBotCashUsd = newExpertCash,
            cryptoBotIncomeUsd = newCryptoIncome,
            expertBotIncomeUsd = newExpertIncome
        )

        if (vaultDivertUsd > 0.0) {
            val newVault = round2(account.lockedGainsVaultUsd + vaultDivertUsd)
            updated = updated.copy(lockedGainsVaultUsd = newVault)
            updates["lockedGainsVaultUsd"] = newVault
        }

        return updated to updates
    }
}
