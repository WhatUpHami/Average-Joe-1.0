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
    /**
     * Crypto proceeds / Crypto Bot funds must NOT be used to buy stocks unless
     * the target stock's evaluated Gain Potential strictly exceeds 80%.
     */
    const val CRYPTO_FOR_STOCK_MIN_GAIN_POTENTIAL_PCT = 80.0

    fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun resolveSourceBot(reason: String): BotFundingSource {
        return when {
            PortfolioAnalyticsEngine.isCryptoBotTradeReason(reason) -> BotFundingSource.CRYPTO_BOT
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) -> BotFundingSource.EXPERT_BOT
            else -> BotFundingSource.DESK
        }
    }

    fun hasDedicatedBotPools(account: UserAccount): Boolean {
        return account.jointBotAccountEnabled ||
            account.cryptoBotCashUsd > 0.005 ||
            account.expertBotCashUsd > 0.005 ||
            account.jointBotCashUsd > 0.005
    }

    fun totalTradableUsdIncludingBots(account: UserAccount): Double {
        return account.cashUsd + account.cryptoBotCashUsd + account.expertBotCashUsd + account.jointBotCashUsd
    }

    fun computeFundingAvailability(
        account: UserAccount,
        source: BotFundingSource
    ): BotFundingAvailability {
        val dedicatedPoolsExist = hasDedicatedBotPools(account)
        if (!dedicatedPoolsExist) {
            // Backwards-compatible fallback for pre-split accounts
            val pool = max(0.0, account.cashUsd)
            val cryptoBacked = if (source == BotFundingSource.CRYPTO_BOT) {
                pool
            } else {
                min(pool, max(0.0, account.cryptoProceedsPoolUsd))
            }
            val nonCrypto = max(0.0, pool - cryptoBacked)
            return BotFundingAvailability(
                activePoolUsd = pool,
                nonCryptoUsd = nonCrypto,
                cryptoBackedUsd = cryptoBacked,
                usingFallbackMainCash = true,
                sourceLabel = if (source == BotFundingSource.DESK) "Main Wallet" else "Main Wallet (Legacy Fallback)"
            )
        }

        return when (source) {
            BotFundingSource.DESK -> {
                val pool = max(0.0, account.cashUsd)
                // Crypto proceeds beyond dedicated Crypto Bot / Joint pools sit in Main Wallet
                val shieldedInBots = if (account.jointBotAccountEnabled) {
                    min(account.jointBotCashUsd, account.cryptoProceedsPoolUsd)
                } else {
                    account.cryptoBotCashUsd
                }
                val deskCryptoProceeds = min(pool, max(0.0, account.cryptoProceedsPoolUsd - shieldedInBots))
                val nonCrypto = max(0.0, pool - deskCryptoProceeds)
                BotFundingAvailability(
                    activePoolUsd = pool,
                    nonCryptoUsd = nonCrypto,
                    cryptoBackedUsd = deskCryptoProceeds,
                    usingFallbackMainCash = false,
                    sourceLabel = "Main Wallet"
                )
            }

            BotFundingSource.CRYPTO_BOT -> {
                val pool = if (account.jointBotAccountEnabled) {
                    max(0.0, account.jointBotCashUsd)
                } else {
                    max(0.0, account.cryptoBotCashUsd)
                }
                val label = if (account.jointBotAccountEnabled) "Joint Bot Account" else "Crypto Bot Account"
                val cryptoBacked = if (account.jointBotAccountEnabled) {
                    min(pool, max(0.0, account.cryptoProceedsPoolUsd))
                } else {
                    pool
                }
                val nonCrypto = max(0.0, pool - cryptoBacked)
                BotFundingAvailability(
                    activePoolUsd = pool,
                    nonCryptoUsd = nonCrypto,
                    cryptoBackedUsd = cryptoBacked,
                    usingFallbackMainCash = false,
                    sourceLabel = label
                )
            }

            BotFundingSource.EXPERT_BOT -> {
                val pool = if (account.jointBotAccountEnabled) {
                    max(0.0, account.jointBotCashUsd)
                } else {
                    max(0.0, account.expertBotCashUsd)
                }
                val label = if (account.jointBotAccountEnabled) "Joint Bot Account" else "Expert Bot Account"
                val cryptoBacked = if (account.jointBotAccountEnabled) {
                    min(pool, max(0.0, account.cryptoProceedsPoolUsd))
                } else {
                    // Separate Expert Bot cash is non-crypto unless excess crypto proceeds spilled over
                    val cryptoCoveredElsewhere = account.cryptoBotCashUsd + account.cashUsd
                    val spillover = max(0.0, account.cryptoProceedsPoolUsd - cryptoCoveredElsewhere)
                    min(pool, spillover)
                }
                val nonCrypto = max(0.0, pool - cryptoBacked)
                BotFundingAvailability(
                    activePoolUsd = pool,
                    nonCryptoUsd = nonCrypto,
                    cryptoBackedUsd = cryptoBacked,
                    usingFallbackMainCash = false,
                    sourceLabel = label
                )
            }
        }
    }

    /**
     * Computes max USD cash allowed for a BUY order. When buying a stock (!isCrypto),
     * crypto-backed cash cannot be used unless stockGainPotentialPct > 80.0.
     */
    fun allowedUsdForBuy(
        account: UserAccount,
        source: BotFundingSource,
        isStockPurchase: Boolean,
        stockGainPotentialPct: Double
    ): Pair<Double, Boolean> {
        val avail = computeFundingAvailability(account, source)
        if (!isStockPurchase) {
            return avail.activePoolUsd to false
        }
        val highPotentialUnlocked = stockGainPotentialPct > CRYPTO_FOR_STOCK_MIN_GAIN_POTENTIAL_PCT
        if (highPotentialUnlocked) {
            return avail.activePoolUsd to false
        }
        // Only non-crypto cash may be deployed when potential <= 80%
        val restricted = avail.cryptoBackedUsd > 0.01
        return avail.nonCryptoUsd to restricted
    }

    fun applyBuyDebit(
        account: UserAccount,
        source: BotFundingSource,
        totalDebitUsd: Double,
        isStockPurchase: Boolean
    ): Pair<UserAccount, Map<String, Any>> {
        val debit = max(0.0, totalDebitUsd)
        val avail = computeFundingAvailability(account, source)
        val updates = mutableMapOf<String, Any>()

        var updated = account
        val useMainCash = avail.usingFallbackMainCash || source == BotFundingSource.DESK
        if (useMainCash) {
            val newMain = max(0.0, account.cashUsd - debit)
            updated = updated.copy(cashUsd = newMain)
            updates["cashUsd"] = newMain
        } else if (account.jointBotAccountEnabled) {
            val newJoint = max(0.0, account.jointBotCashUsd - debit)
            updated = updated.copy(jointBotCashUsd = newJoint)
            updates["jointBotCashUsd"] = newJoint
        } else if (source == BotFundingSource.CRYPTO_BOT) {
            val newCrypto = max(0.0, account.cryptoBotCashUsd - debit)
            updated = updated.copy(cryptoBotCashUsd = newCrypto)
            updates["cryptoBotCashUsd"] = newCrypto
        } else {
            val newExpert = max(0.0, account.expertBotCashUsd - debit)
            updated = updated.copy(expertBotCashUsd = newExpert)
            updates["expertBotCashUsd"] = newExpert
        }

        // Reduce cryptoProceedsPoolUsd only if crypto-backed cash in that bucket was spent
        val spentCryptoPortion = if (isStockPurchase) {
            max(0.0, debit - avail.nonCryptoUsd)
        } else {
            min(debit, avail.cryptoBackedUsd)
        }
        if (spentCryptoPortion > 0.001 && account.cryptoProceedsPoolUsd > 0.0) {
            val newPool = max(0.0, account.cryptoProceedsPoolUsd - spentCryptoPortion)
            updated = updated.copy(cryptoProceedsPoolUsd = newPool)
            updates["cryptoProceedsPoolUsd"] = newPool
        }

        return updated to updates
    }

    fun applySellCredit(
        account: UserAccount,
        source: BotFundingSource,
        symbol: String,
        tradableProceedsUsd: Double,
        realizedPnlUsd: Double,
        vaultDivertUsd: Double
    ): Pair<UserAccount, Map<String, Any>> {
        val updates = mutableMapOf<String, Any>()
        var updated = account

        val dedicatedPoolsExist = hasDedicatedBotPools(account)
        if (!dedicatedPoolsExist || source == BotFundingSource.DESK) {
            val newMain = account.cashUsd + tradableProceedsUsd
            updated = updated.copy(cashUsd = newMain)
            updates["cashUsd"] = newMain
        } else if (account.jointBotAccountEnabled) {
            val newJoint = account.jointBotCashUsd + tradableProceedsUsd
            updated = updated.copy(jointBotCashUsd = newJoint)
            updates["jointBotCashUsd"] = newJoint
        } else if (source == BotFundingSource.CRYPTO_BOT) {
            val newCrypto = account.cryptoBotCashUsd + tradableProceedsUsd
            updated = updated.copy(cryptoBotCashUsd = newCrypto)
            updates["cryptoBotCashUsd"] = newCrypto
        } else {
            val newExpert = account.expertBotCashUsd + tradableProceedsUsd
            updated = updated.copy(expertBotCashUsd = newExpert)
            updates["expertBotCashUsd"] = newExpert
        }

        // Strict separate income tracking regardless of Separate vs Joint mode
        if (source == BotFundingSource.CRYPTO_BOT) {
            val newIncome = account.cryptoBotIncomeUsd + realizedPnlUsd
            updated = updated.copy(cryptoBotIncomeUsd = newIncome)
            updates["cryptoBotIncomeUsd"] = newIncome
        } else if (source == BotFundingSource.EXPERT_BOT) {
            val newIncome = account.expertBotIncomeUsd + realizedPnlUsd
            updated = updated.copy(expertBotIncomeUsd = newIncome)
            updates["expertBotIncomeUsd"] = newIncome
        }

        // Any crypto sale proceeds go into the protected crypto proceeds pool
        if (MarketCatalog.isCryptoSymbol(symbol) && tradableProceedsUsd > 0.0) {
            val newCryptoProceeds = account.cryptoProceedsPoolUsd + tradableProceedsUsd
            updated = updated.copy(cryptoProceedsPoolUsd = newCryptoProceeds)
            updates["cryptoProceedsPoolUsd"] = newCryptoProceeds
        }

        if (vaultDivertUsd > 0.0) {
            val newVault = account.lockedGainsVaultUsd + vaultDivertUsd
            updated = updated.copy(lockedGainsVaultUsd = newVault)
            updates["lockedGainsVaultUsd"] = newVault
        }

        return updated to updates
    }
}
