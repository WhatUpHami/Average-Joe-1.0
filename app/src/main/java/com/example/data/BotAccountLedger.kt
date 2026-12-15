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
    val sourceLabel: String,
    val reservedUsdBuffer: Double = 0.0
)

data class CombinedBrokerPortfolioSummary(
    val krakenLiveActive: Boolean,
    val krakenEquityUsd: Double,
    val krakenCashUsd: Double,
    val krakenHoldingsUsd: Double,
    val krakenNetPnlUsd: Double,
    val krakenNetPnlPct: Double,
    val krakenBasisVerified: Boolean,
    val alpacaConnected: Boolean,
    val alpacaIsLiveEndpoint: Boolean,
    val alpacaEquityUsd: Double,
    val alpacaCashUsd: Double,
    val alpacaBuyingPowerUsd: Double,
    val alpacaDayPnlUsd: Double,
    val alpacaDayPnlPct: Double,
    val alpacaUnrealizedPnlUsd: Double,
    val alpacaPositionCount: Int,
    val alpacaDaytradeCount: Int,
    val alpacaPatternDayTrader: Boolean,
    val alpacaSyncedAtLabel: String,
    val combinedTotalEquityUsd: Double,
    val combinedTotalCashUsd: Double,
    val combinedBotDeployableUsd: Double,
    val combinedSafetyBufferUsd: Double,
    val combinedNetPnlUsd: Double,
    val combinedNetPnlPct: Double,
    val cryptoSharePct: Double,
    val stockSharePct: Double
)

data class CapitalModeSplits(
    val krakenLiveActive: Boolean = false,
    val alpacaLiveActive: Boolean = false,
    val paperTradingActive: Boolean = true,
    val krakenLiveUsdCash: Double = 0.0,
    val krakenLiveCryptoDollarUsd: Double = 0.0,
    val alpacaLiveCashUsd: Double = 0.0,
    val alpacaLiveBuyingPowerUsd: Double = 0.0,
    val alpacaLiveEquityUsd: Double = 0.0,
    val paperWalletUsdCash: Double = 0.0,
    val paperCryptoDollarUsd: Double = 0.0,
    val paperVaultUsd: Double = 0.0,
    val paperKrakenShareRatio: Double = 0.50
) {
    val krakenLiveTotalCashUsd: Double
        get() = BotAccountLedger.round2(max(0.0, krakenLiveUsdCash) + max(0.0, krakenLiveCryptoDollarUsd))

    val alpacaLiveTradableUsd: Double
        get() = BotAccountLedger.round2(max(0.0, max(alpacaLiveBuyingPowerUsd, alpacaLiveCashUsd)))

    val paperTotalTradableUsd: Double
        get() = BotAccountLedger.round2(max(0.0, paperWalletUsdCash) + max(0.0, paperCryptoDollarUsd))

    val paperKrakenSplitUsd: Double
        get() = BotAccountLedger.round2(paperTotalTradableUsd * paperKrakenShareRatio.coerceIn(0.05, 0.95))

    val paperAlpacaSplitUsd: Double
        get() = BotAccountLedger.round2(max(0.0, paperTotalTradableUsd - paperKrakenSplitUsd))

    val activeVenueTransferCapUsd: Double
        get() = when {
            krakenLiveActive && alpacaLiveActive -> BotAccountLedger.round2(krakenLiveTotalCashUsd + alpacaLiveTradableUsd)
            krakenLiveActive -> krakenLiveTotalCashUsd
            alpacaLiveActive -> alpacaLiveTradableUsd
            else -> paperTotalTradableUsd
        }

    val primaryDisplayedWalletCashUsd: Double
        get() = when {
            krakenLiveActive -> krakenLiveTotalCashUsd
            alpacaLiveActive -> alpacaLiveTradableUsd
            else -> paperTotalTradableUsd
        }

    val activeRealmLabel: String
        get() = buildList {
            if (krakenLiveActive) add("KRAKEN LIVE")
            if (alpacaLiveActive) add("ALPACA LIVE")
            if (paperTradingActive) add("PAPER TRADING")
        }.joinToString(" • ").ifEmpty { "PAPER TRADING" }
}

object BotAccountLedger {
    const val BOT_USD_SAFETY_RESERVE_RATIO = 0.10

    fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun computeDeployableFreeUsdWithBuffer(
        freeUsd: Double,
        applyBuffer: Boolean = true
    ): Pair<Double, Double> {
        val safeFree = max(0.0, freeUsd)
        if (!applyBuffer || safeFree <= 0.0) return round2(safeFree) to 0.0
        val buffer = round2(safeFree * BOT_USD_SAFETY_RESERVE_RATIO)
        val deployable = round2(max(0.0, safeFree - buffer))
        return deployable to buffer
    }

    fun computeCombinedBrokerPortfolio(
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        krakenLiveMode: Boolean,
        assetTotals: AccountAssetTotals,
        livePnlSummary: LivePnlSummary,
        alpacaSnapshot: AlpacaAccountSnapshot?,
        krakenReport: KrakenTrueAccountReport? = null,
        fxRates: Map<String, Double> = emptyMap()
    ): CombinedBrokerPortfolioSummary {
        val krakenLive = krakenLiveMode || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney
        val krakenCash = max(0.0, totalCashInUsdWithFx(account, fxRates))
        val stakedEarn = if (krakenLive) max(0.0, account.krakenStakedEarnUsd) else 0.0
        val krakenCryptoHoldings = max(0.0, assetTotals.cryptoTotalUsd) + stakedEarn
        val paperStockHoldings = if (alpacaSnapshot?.isLiveEndpoint == true) 0.0 else max(0.0, assetTotals.stockTotalUsd)
        val krakenEq = round2(krakenCash + krakenCryptoHoldings + paperStockHoldings + if (!krakenLive) max(0.0, account.lockedGainsVaultUsd) else 0.0)
        val (krakenNet, krakenPct) = computeAccurateNetReturn(
            account = account,
            totalEquityUsd = krakenEq,
            livePnlSummary = livePnlSummary,
            krakenReport = krakenReport
        )
        val krakenVerified = !krakenLive || account.krakenBasisVerified || account.startingBalanceUsd > 0.0

        val alpacaConnected = alpacaSnapshot != null
        val alpacaLive = alpacaSnapshot?.isLiveEndpoint == true
        val alpacaEq = round2(max(0.0, alpacaSnapshot?.equityUsd ?: 0.0))
        val alpacaCash = round2(max(0.0, alpacaSnapshot?.cashUsd ?: 0.0))
        val alpacaBp = round2(max(0.0, alpacaSnapshot?.buyingPowerUsd ?: 0.0))
        val alpacaDayPnl = round2(alpacaSnapshot?.dayPnlUsd ?: 0.0)
        val alpacaDayPct = round2(alpacaSnapshot?.dayPnlPct ?: 0.0)
        val alpacaUnrealized = round2(alpacaSnapshot?.unrealizedPnlUsd ?: 0.0)
        val alpacaCount = alpacaSnapshot?.positionsQtyBySymbol?.count { it.value > 0.0 } ?: 0

        // Avoid double-counting Alpaca equity when Paper mirror stocks already sit in krakenEq
        val addedAlpacaEquity = if (alpacaConnected && alpacaLive) alpacaEq else if (alpacaConnected && !krakenLive) 0.0 else alpacaEq
        val addedAlpacaCash = if (alpacaConnected && alpacaLive) max(alpacaCash, alpacaBp) else 0.0
        val addedAlpacaPnl = if (alpacaConnected && alpacaLive) {
            if (alpacaUnrealized != 0.0) alpacaUnrealized else alpacaDayPnl
        } else {
            0.0
        }

        val combinedEq = round2(krakenEq + addedAlpacaEquity)
        val krakenStable = computePooledCryptoDollarsUsd(positions, quotesMap)
        val combinedCash = round2(krakenCash + krakenStable + addedAlpacaCash)
        val (deployablePrimaryUsd, usdBuffer) = computeDeployableFreeUsdWithBuffer(
            freeUsd = krakenCash + (if (alpacaLive) alpacaCash else 0.0),
            applyBuffer = true
        )
        val combinedDeployable = round2(deployablePrimaryUsd + krakenStable + if (alpacaLive) max(0.0, alpacaBp - alpacaCash) else 0.0)
        val combinedNetPnl = round2((if (krakenVerified) krakenNet else 0.0) + addedAlpacaPnl)
        val combinedCostBasis = max(0.0, combinedEq - combinedNetPnl)
        val combinedNetPct = if (combinedCostBasis > 0.01) round2((combinedNetPnl / combinedCostBasis) * 100.0) else 0.0

        val totalInvested = max(0.0, krakenCryptoHoldings + if (alpacaLive) max(0.0, alpacaEq - alpacaCash) else assetTotals.stockTotalUsd)
        val cryptoShare = if (totalInvested > 0.01) round2((krakenCryptoHoldings / totalInvested) * 100.0) else 50.0
        val stockShare = round2(max(0.0, 100.0 - cryptoShare))

        return CombinedBrokerPortfolioSummary(
            krakenLiveActive = krakenLive,
            krakenEquityUsd = krakenEq,
            krakenCashUsd = round2(krakenCash + krakenStable),
            krakenHoldingsUsd = round2(krakenCryptoHoldings),
            krakenNetPnlUsd = round2(if (krakenVerified) krakenNet else 0.0),
            krakenNetPnlPct = round2(if (krakenVerified) krakenPct else 0.0),
            krakenBasisVerified = krakenVerified,
            alpacaConnected = alpacaConnected,
            alpacaIsLiveEndpoint = alpacaLive,
            alpacaEquityUsd = alpacaEq,
            alpacaCashUsd = alpacaCash,
            alpacaBuyingPowerUsd = alpacaBp,
            alpacaDayPnlUsd = alpacaDayPnl,
            alpacaDayPnlPct = alpacaDayPct,
            alpacaUnrealizedPnlUsd = alpacaUnrealized,
            alpacaPositionCount = alpacaCount,
            alpacaDaytradeCount = alpacaSnapshot?.daytradeCount ?: 0,
            alpacaPatternDayTrader = alpacaSnapshot?.patternDayTrader ?: false,
            alpacaSyncedAtLabel = alpacaSnapshot?.syncedAtLabel.orEmpty(),
            combinedTotalEquityUsd = combinedEq,
            combinedTotalCashUsd = combinedCash,
            combinedBotDeployableUsd = combinedDeployable,
            combinedSafetyBufferUsd = usdBuffer,
            combinedNetPnlUsd = combinedNetPnl,
            combinedNetPnlPct = combinedNetPct,
            cryptoSharePct = cryptoShare,
            stockSharePct = stockShare
        )
    }

    fun computeCapitalModeSplits(
        account: UserAccount,
        positions: List<PortfolioPosition> = emptyList(),
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        krakenLiveMode: Boolean = false,
        liveKrakenSnapshot: KrakenBalanceSnapshot? = null,
        alpacaLiveEndpointEnabled: Boolean = false,
        alpacaSnapshot: AlpacaAccountSnapshot? = null,
        paperKrakenShareRatio: Double = 0.50,
        fxRates: Map<String, Double> = emptyMap()
    ): CapitalModeSplits {
        val krakenLive = krakenLiveMode || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney
        val alpacaLive = alpacaLiveEndpointEnabled
        val paperActive = !krakenLive || !alpacaLive

        val krakenUsd = if (krakenLive) {
            if (liveKrakenSnapshot != null) {
                val fxNonUsd =
                    max(0.0, liveKrakenSnapshot.eurFree) * KrakenAccountingEngine.fiatUnitUsdValue("EUR", fxRates) +
                        max(0.0, liveKrakenSnapshot.gbpFree) * KrakenAccountingEngine.fiatUnitUsdValue("GBP", fxRates) +
                        max(0.0, liveKrakenSnapshot.jpyFree) * KrakenAccountingEngine.fiatUnitUsdValue("JPY", fxRates) +
                        max(0.0, liveKrakenSnapshot.cadFree) * KrakenAccountingEngine.fiatUnitUsdValue("CAD", fxRates)
                max(0.0, liveKrakenSnapshot.usdFree) + fxNonUsd
            } else {
                totalCashInUsdWithFx(account, fxRates)
            }
        } else {
            0.0
        }
        val krakenStable = if (krakenLive) {
            if (liveKrakenSnapshot != null) {
                round2(liveKrakenSnapshot.pooledCryptoDollarUsd)
            } else {
                computePooledCryptoDollarsUsd(positions, quotesMap)
            }
        } else {
            0.0
        }

        val liveAlpacaSnap = alpacaSnapshot?.takeIf { it.isLiveEndpoint }
        val alpacaCash = if (alpacaLive) max(0.0, liveAlpacaSnap?.cashUsd ?: 0.0) else 0.0
        val alpacaBp = if (alpacaLive) max(0.0, liveAlpacaSnap?.buyingPowerUsd ?: 0.0) else 0.0
        val alpacaEq = if (alpacaLive) max(0.0, liveAlpacaSnap?.equityUsd ?: 0.0) else 0.0

        val paperAlpacaSnap = alpacaSnapshot?.takeIf { !it.isLiveEndpoint }
        val paperBaseCash = when {
            !krakenLive -> max(0.0, account.cashUsd)
            !alpacaLive -> max(
                0.0,
                paperAlpacaSnap?.buyingPowerUsd ?: account.customPaperCashUsd
            )
            else -> 0.0
        }
        val paperStable = if (!krakenLive) {
            computePooledCryptoDollarsUsd(positions, quotesMap)
        } else {
            0.0
        }
        val paperVault = if (paperActive) max(0.0, account.lockedGainsVaultUsd) else 0.0

        return CapitalModeSplits(
            krakenLiveActive = krakenLive,
            alpacaLiveActive = alpacaLive,
            paperTradingActive = paperActive,
            krakenLiveUsdCash = round2(krakenUsd),
            krakenLiveCryptoDollarUsd = round2(krakenStable),
            alpacaLiveCashUsd = round2(alpacaCash),
            alpacaLiveBuyingPowerUsd = round2(alpacaBp),
            alpacaLiveEquityUsd = round2(alpacaEq),
            paperWalletUsdCash = round2(paperBaseCash),
            paperCryptoDollarUsd = round2(paperStable),
            paperVaultUsd = round2(paperVault),
            paperKrakenShareRatio = paperKrakenShareRatio.coerceIn(0.05, 0.95)
        )
    }

    fun resolveSourceBot(reason: String): BotFundingSource {
        val isCrypto = reason.contains("CRYPTO", ignoreCase = true)
        return when {
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) && isCrypto -> BotFundingSource.EXPERT_CRYPTO_BOT
            PortfolioAnalyticsEngine.isCryptoBotTradeReason(reason) -> BotFundingSource.CRYPTO_BOT
            PortfolioAnalyticsEngine.isExpertBotTradeReason(reason) -> BotFundingSource.EXPERT_BOT
            else -> BotFundingSource.DESK
        }
    }

    fun computePooledCryptoDollarsUsd(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        excludeSymbol: String? = null
    ): Double {
        if (positions.isEmpty()) return 0.0
        val excluded = excludeSymbol?.let { MarketCatalog.cleanSymbol(it) }
        var sum = 0.0
        for (pos in positions) {
            if (pos.quantity <= 0.0) continue
            val clean = MarketCatalog.cleanSymbol(pos.symbol)
            if (excluded != null && clean == excluded) continue
            if (MarketCatalog.isCryptoDollarSymbol(clean)) {
                val px = MarketCatalog.resolveQuotePrice(quotesMap, clean, pos.entryPriceUsd.takeIf { it > 0.0 } ?: 1.0)
                    .coerceIn(0.95, 1.05)
                sum += pos.quantity * px
            }
        }
        return round2(sum)
    }

    fun totalCashInUsdWithFx(
        account: UserAccount,
        fxRates: Map<String, Double> = emptyMap()
    ): Double {
        val usd = max(0.0, account.cashUsd)
        val eurUsd = max(0.0, account.cashEur) * KrakenAccountingEngine.fiatUnitUsdValue("EUR", fxRates)
        val gbpUsd = max(0.0, account.cashGbp) * KrakenAccountingEngine.fiatUnitUsdValue("GBP", fxRates)
        val jpyUsd = max(0.0, account.cashJpy) * KrakenAccountingEngine.fiatUnitUsdValue("JPY", fxRates)
        val cadUsd = max(0.0, account.cashCad) * KrakenAccountingEngine.fiatUnitUsdValue("CAD", fxRates)
        return round2(usd + eurUsd + gbpUsd + jpyUsd + cadUsd)
    }

    fun computeAccurateNetReturn(
        account: UserAccount,
        totalEquityUsd: Double,
        livePnlSummary: LivePnlSummary? = null,
        krakenReport: KrakenTrueAccountReport? = null
    ): Pair<Double, Double> {
        val isKrakenLive = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
        if (isKrakenLive) {
            if (krakenReport != null) {
                return if (krakenReport.hasVerifiedBasis) {
                    krakenReport.trueNetPnlUsd to krakenReport.trueNetPnlPct
                } else {
                    (livePnlSummary?.netTotalPnlUsd ?: 0.0) to (livePnlSummary?.netTotalPnlPct ?: 0.0)
                }
            }
            if (account.krakenBasisVerified || account.startingBalanceUsd > 0.0) {
                val deposits = account.krakenTotalDepositsUsd.takeIf { it > 0.0 } ?: account.startingBalanceUsd
                val withdrawals = max(0.0, account.krakenTotalWithdrawalsUsd)
                val net = if (deposits > 0.0) {
                    totalEquityUsd + withdrawals - deposits
                } else {
                    totalEquityUsd - account.startingBalanceUsd
                }
                val denom = max(deposits, account.startingBalanceUsd)
                val pct = if (denom > 0.001) (net / denom) * 100.0 else 0.0
                return round2(net) to round2(pct)
            }
            return (livePnlSummary?.netTotalPnlUsd ?: 0.0) to (livePnlSummary?.netTotalPnlPct ?: 0.0)
        }

        if (account.startingBalanceUsd > 0.0) {
            val net = totalEquityUsd - account.startingBalanceUsd
            val pct = (net / account.startingBalanceUsd) * 100.0
            return round2(net) to round2(pct)
        }
        return (livePnlSummary?.netTotalPnlUsd ?: 0.0) to (livePnlSummary?.netTotalPnlPct ?: 0.0)
    }

    fun totalTradableUsdIncludingBots(
        account: UserAccount,
        positions: List<PortfolioPosition> = emptyList(),
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        excludeSymbol: String? = null,
        fxRates: Map<String, Double> = emptyMap()
    ): Double {
        val baseCash = totalCashInUsdWithFx(account, fxRates)
        val cryptoDollars = computePooledCryptoDollarsUsd(positions, quotesMap, excludeSymbol = excludeSymbol)
        return round2(baseCash + cryptoDollars)
    }

    fun computeFundingAvailability(
        account: UserAccount,
        source: BotFundingSource,
        positions: List<PortfolioPosition> = emptyList(),
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        excludeSymbol: String? = null,
        reserveUsdBuffer: Boolean = (source != BotFundingSource.DESK),
        fxRates: Map<String, Double> = emptyMap(),
        alpacaSnapshot: AlpacaAccountSnapshot? = null
    ): BotFundingAvailability {
        val rawFiatUsd = totalCashInUsdWithFx(account, fxRates)
        val (deployableFreeUsd, reservedBuffer) = computeDeployableFreeUsdWithBuffer(
            freeUsd = rawFiatUsd,
            applyBuffer = reserveUsdBuffer
        )
        val cryptoDollars = computePooledCryptoDollarsUsd(positions, quotesMap, excludeSymbol = excludeSymbol)
        val isStockSource = source == BotFundingSource.EXPERT_BOT
        val alpacaLiveBp = if (isStockSource && alpacaSnapshot?.isLiveEndpoint == true) {
            max(alpacaSnapshot.buyingPowerUsd, alpacaSnapshot.cashUsd).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val primaryNonCryptoUsd = if (alpacaLiveBp > 0.0) round2(alpacaLiveBp) else deployableFreeUsd
        val pool = round2(primaryNonCryptoUsd + cryptoDollars)
        val detail = buildString {
            append("${source.label} • Free USD $${round2(primaryNonCryptoUsd)}")
            if (reservedBuffer > 0.0) append(" (10% reserve $${round2(reservedBuffer)})")
            if (cryptoDollars > 0.0) append(" + $${round2(cryptoDollars)} USDC/USDT")
        }
        return BotFundingAvailability(
            activePoolUsd = pool,
            nonCryptoUsd = primaryNonCryptoUsd,
            cryptoBackedUsd = cryptoDollars,
            usingFallbackMainCash = cryptoDollars > 0.0,
            sourceLabel = detail,
            reservedUsdBuffer = reservedBuffer
        )
    }

    fun computeBrokerExecutionCashCap(
        account: UserAccount,
        source: BotFundingSource,
        symbol: String,
        isKrakenLiveCrypto: Boolean,
        liveKrakenSnapshot: KrakenBalanceSnapshot?,
        isAlpacaLiveStock: Boolean,
        alpacaLiveSnap: AlpacaAccountSnapshot?,
        positions: List<PortfolioPosition> = emptyList(),
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        fxRates: Map<String, Double> = emptyMap()
    ): Double {
        val applyBuffer = source != BotFundingSource.DESK
        val cleanSym = MarketCatalog.cleanSymbol(symbol)
        return when {
            isKrakenLiveCrypto && liveKrakenSnapshot != null -> {
                val (deployableFreeUsd, _) = computeDeployableFreeUsdWithBuffer(liveKrakenSnapshot.usdFree, applyBuffer)
                val excludedSelf = if (MarketCatalog.isCryptoDollarSymbol(cleanSym)) {
                    max(0.0, liveKrakenSnapshot.assetBalances[cleanSym] ?: 0.0)
                } else {
                    0.0
                }
                val usableStable = max(0.0, liveKrakenSnapshot.pooledCryptoDollarUsd - excludedSelf)
                round2(deployableFreeUsd + usableStable)
            }
            isKrakenLiveCrypto -> {
                val rawFiat = totalCashInUsdWithFx(account, fxRates)
                computeDeployableFreeUsdWithBuffer(rawFiat, applyBuffer).first
            }
            isAlpacaLiveStock && alpacaLiveSnap != null -> {
                val rawCash = max(0.0, alpacaLiveSnap.cashUsd)
                val (_, cashReserve) = computeDeployableFreeUsdWithBuffer(rawCash, applyBuffer)
                val rawBp = max(alpacaLiveSnap.buyingPowerUsd, rawCash).coerceAtLeast(0.0)
                round2(max(0.0, rawBp - cashReserve))
            }
            isAlpacaLiveStock -> {
                val rawFiat = totalCashInUsdWithFx(account, fxRates)
                computeDeployableFreeUsdWithBuffer(rawFiat, applyBuffer).first
            }
            else -> computeFundingAvailability(
                account = account,
                source = source,
                positions = positions,
                quotesMap = quotesMap,
                excludeSymbol = symbol,
                reserveUsdBuffer = applyBuffer,
                fxRates = fxRates,
                alpacaSnapshot = alpacaLiveSnap
            ).activePoolUsd
        }
    }

    fun allowedUsdForBuy(
        account: UserAccount,
        source: BotFundingSource,
        isStockPurchase: Boolean,
        stockGainPotentialPct: Double,
        positions: List<PortfolioPosition> = emptyList(),
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
        excludeSymbol: String? = null
    ): Pair<Double, Boolean> {
        val avail = computeFundingAvailability(account, source, positions, quotesMap, excludeSymbol)
        return avail.activePoolUsd to avail.usingFallbackMainCash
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

    data class CryptoDollarPoolDebitResult(
        val updatedAccount: UserAccount,
        val accountUpdates: Map<String, Any>,
        val stablecoinUnitUpdates: Map<String, Double>
    )

    fun applyBuyDebitWithCryptoDollarPool(
        account: UserAccount,
        source: BotFundingSource,
        totalDebitUsd: Double,
        isStockPurchase: Boolean,
        targetBuySymbol: String,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary> = emptyMap()
    ): CryptoDollarPoolDebitResult {
        val debit = max(0.0, totalDebitUsd)
        val baseCash = max(0.0, account.cashUsd)
        val targetClean = MarketCatalog.cleanSymbol(targetBuySymbol)
        val stableUpdates = linkedMapOf<String, Double>()

        val newBaseCash = if (debit <= baseCash + 1e-6) {
            round2(max(0.0, baseCash - debit))
        } else {
            var remainingShortfall = debit - baseCash
            for (stableSym in listOf("USDC", "USDT")) {
                if (remainingShortfall <= 0.005) break
                if (stableSym == targetClean) continue
                val pos = positions.firstOrNull { MarketCatalog.cleanSymbol(it.symbol) == stableSym && it.quantity > 0.0 }
                    ?: continue
                val px = MarketCatalog.resolveQuotePrice(quotesMap, stableSym, pos.entryPriceUsd.takeIf { it > 0.0 } ?: 1.0)
                    .coerceIn(0.95, 1.05)
                val availUsd = pos.quantity * px
                val consumeUsd = minOf(availUsd, remainingShortfall)
                val consumeUnits = consumeUsd / px
                val newQty = max(0.0, pos.quantity - consumeUnits)
                stableUpdates[pos.symbol] = if (newQty < 1e-6) 0.0 else newQty
                remainingShortfall = max(0.0, remainingShortfall - consumeUsd)
            }
            0.0
        }

        val updates = mutableMapOf<String, Any>(
            "cashUsd" to newBaseCash,
            "cryptoBotCashUsd" to 0.0,
            "expertBotCashUsd" to 0.0,
            "expertCryptoBotCashUsd" to 0.0,
            "jointBotCashUsd" to 0.0
        )
        val updated = account.copy(
            cashUsd = newBaseCash,
            cryptoBotCashUsd = 0.0,
            expertBotCashUsd = 0.0,
            expertCryptoBotCashUsd = 0.0,
            jointBotCashUsd = 0.0
        )
        return CryptoDollarPoolDebitResult(
            updatedAccount = updated,
            accountUpdates = updates,
            stablecoinUnitUpdates = stableUpdates
        )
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
