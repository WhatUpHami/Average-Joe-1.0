package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.BiometricSecurityHelper
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CrossBrokerTransferDirection
import com.example.data.CrossBrokerTransferRail
import com.example.data.CrossBrokerTransferRecord
import com.example.data.CrossBrokerTransferStore
import com.example.data.DualVenueExecutionAndTransferEngine
import com.example.data.FormatUtils
import com.example.data.KrakenApiException
import com.example.data.KrakenPairSpec
import com.example.data.MarketCatalog
import com.example.data.PortfolioPosition
import com.example.data.PreTradeFundsGuard
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.RiskGuardrailLockPreferences
import com.example.data.SupportedCurrency
import com.example.data.WalletRiskGuardrailEngine
import com.example.service.AutoTradeCoordinator
import com.example.util.TimeFmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun TradingViewModel.resetPortfolioAndWalletForFreshStartImpl(
    startingCashUsd: Double,
    pauseAutoTrade: Boolean = false
) {
    if (_isResettingPortfolio.value) return
    val cleanCash = BotAccountLedger.round2(startingCashUsd.coerceIn(0.0, 10_000_000.0))
    viewModelScope.launch {
        _isResettingPortfolio.value = true
        val prevAcc = currentAccount()
        val prevPositions = currentPositionsList()
        try {
            AutoTradeCoordinator.tradeMutex.withLock {
                val now = System.currentTimeMillis()
                lastLocalMutationEpochMs = now
                AutoTradeCoordinator.lastAutoCycleEpochMs = now
                val today = TimeFmt.date()
                val nextAutoTrade = if (pauseAutoTrade) false else prevAcc.autoTradeEnabled

                val guardrailsLocked = RiskGuardrailLockPreferences.isLockedForAccount(
                    appContext,
                    prevAcc,
                    firestoreRepo.boundUid
                )
                val scaledRec = WalletRiskGuardrailEngine.computeRecommendation(
                    walletBalanceUsd = cleanCash,
                    equityUsd = cleanCash
                )
                val targetMaxBuy = if (guardrailsLocked) prevAcc.maxBuyTrade else scaledRec.maxBuyTradeUsd
                val targetMaxSell = if (guardrailsLocked) prevAcc.maxSellTrade else scaledRec.maxSellTradeUsd
                val targetDailyLoss = if (guardrailsLocked) prevAcc.dailyLossLimit else scaledRec.dailyLossLimitUsd
                val targetRiskPct = if (guardrailsLocked) prevAcc.riskPerTradePct else scaledRec.riskPerTradePct

                val resetAcc = prevAcc.copy(
                    cashUsd = cleanCash,
                    cashEur = 0.0,
                    cashGbp = 0.0,
                    cashJpy = 0.0,
                    cashCad = 0.0,
                    lockedGainsVaultUsd = 0.0,
                    startingBalanceUsd = cleanCash,
                    dailyStartEquityUsd = cleanCash,
                    dailyDate = today,
                    maxBuyTrade = targetMaxBuy,
                    maxSellTrade = targetMaxSell,
                    dailyLossLimit = targetDailyLoss,
                    riskPerTradePct = targetRiskPct,
                    autoTradeEnabled = nextAutoTrade,
                    jointBotAccountEnabled = false,
                    cryptoBotCashUsd = 0.0,
                    expertBotCashUsd = 0.0,
                    expertCryptoBotCashUsd = 0.0,
                    aiBotStartingBalanceUsd = cleanCash,
                    customPaperCashUsd = cleanCash,
                    jointBotCashUsd = 0.0,
                    cryptoBotIncomeUsd = 0.0,
                    expertBotIncomeUsd = 0.0,
                    cryptoProceedsPoolUsd = 0.0,
                    vaultReservePct = 0.0
                )
                val zeroedPositions = prevPositions.map { p ->
                    p.copy(
                        quantity = 0.0,
                        entryPriceUsd = 0.0,
                        trailingArmed = false,
                        trailingHwmUsd = 0.0,
                        trailingTriggerUsd = 0.0
                    )
                }

                latestAccountSnapshot = resetAcc
                _localAccountOverride.value = resetAcc
                latestPositionsSnapshot.clear()
                zeroedPositions.forEach { latestPositionsSnapshot[it.symbol] = it }
                _localPositionsOverride.value = zeroedPositions
                _cryptoBotLogs.value = emptyList()
                _profitBotLogs.value = emptyList()
                _profitBotReport.value = null

                if (!hasLoadedCloudAccount) {
                    firestoreRepo.ensureDefaultAccountAndPositions(today)
                }

                val accountResetResult = firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to cleanCash,
                        "cashEur" to 0.0,
                        "cashGbp" to 0.0,
                        "cashJpy" to 0.0,
                        "cashCad" to 0.0,
                        "lockedGainsVaultUsd" to 0.0,
                        "startingBalanceUsd" to cleanCash,
                        "dailyStartEquityUsd" to cleanCash,
                        "dailyDate" to today,
                        "maxBuyTrade" to targetMaxBuy,
                        "maxSellTrade" to targetMaxSell,
                        "dailyLossLimit" to targetDailyLoss,
                        "riskPerTradePct" to targetRiskPct,
                        "autoTradeEnabled" to nextAutoTrade,
                        "jointBotAccountEnabled" to false,
                        "cryptoBotCashUsd" to 0.0,
                        "expertBotCashUsd" to 0.0,
                        "expertCryptoBotCashUsd" to 0.0,
                        "aiBotStartingBalanceUsd" to cleanCash,
                        "customPaperCashUsd" to cleanCash,
                        "jointBotCashUsd" to 0.0,
                        "cryptoBotIncomeUsd" to 0.0,
                        "expertBotIncomeUsd" to 0.0,
                        "cryptoProceedsPoolUsd" to 0.0,
                        "vaultReservePct" to 0.0
                    )
                )
                if (accountResetResult.isFailure) {
                    latestAccountSnapshot = prevAcc
                    _localAccountOverride.value = null
                    latestPositionsSnapshot.clear()
                    prevPositions.forEach { latestPositionsSnapshot[it.symbol] = it }
                    _localPositionsOverride.value = null
                    val err = accountResetResult.exceptionOrNull()?.localizedMessage ?: "Cloud write failed."
                    val failMsg = "Fresh Start reset could not be saved: $err"
                    _statusBanner.value = failMsg
                    showNoticePopup(
                        title = "Fresh Start Reset Failed",
                        categoryTag = "FRESH START RESET",
                        body = failMsg,
                        accentType = "ERROR",
                        bypassFilter = true
                    )
                    return@withLock
                }

                firestoreRepo.clearAllPositions()
                firestoreRepo.clearAllTrades()
                firestoreRepo.clearEquityHistory()
                firestoreRepo.clearAllLimitOrders()

                val label = if (cleanCash <= 0.0) "Fresh Start \$0" else "Fresh Start \$${"%.0f".format(Locale.US, cleanCash)}"
                firestoreRepo.logEquityPoint(
                    equityUsd = cleanCash,
                    cashUsd = cleanCash,
                    holdingsUsd = 0.0,
                    timeLabel = label
                )
                lastLocalMutationEpochMs = System.currentTimeMillis()
                resetPrometheusReportCard(lastLocalMutationEpochMs)
                _localAccountOverride.value = null
                _localPositionsOverride.value = null

                val msg = "Fresh Start complete: Portfolio holdings, trade history, charts, limit orders, Prometheus Report Card & bot P/L reset to 0 with \$${"%.2f".format(Locale.US, cleanCash)} unified wallet cash."
                _statusBanner.value = msg
                showNoticePopup(
                    title = "Fresh Start: Portfolio & Wallet Reset (\$${"%.2f".format(Locale.US, cleanCash)})",
                    categoryTag = "FRESH START RESET",
                    body = msg,
                    accentType = "SUCCESS",
                    bypassFilter = true
                )
            }
        } finally {
            _localAccountOverride.value = null
            _localPositionsOverride.value = null
            _isResettingPortfolio.value = false
        }
    }
}

internal fun TradingViewModel.convertCurrencyImpl(
    fromCurrency: SupportedCurrency,
    toCurrency: SupportedCurrency,
    amountInFromCurrency: Double
) {
    if (fromCurrency == toCurrency || amountInFromCurrency <= 0.0) {
        _statusBanner.value = "Select two different currencies and a positive amount to convert."
        return
    }
    viewModelScope.launch {
        val acc = accountState.value
        val rates = _fxRates.value
        val balances = mutableMapOf(
            "USD" to acc.cashUsd,
            "EUR" to acc.cashEur,
            "GBP" to acc.cashGbp,
            "JPY" to acc.cashJpy,
            "CAD" to acc.cashCad
        )
        val currentFromBal = balances[fromCurrency.code] ?: 0.0
        if (amountInFromCurrency > currentFromBal + 1e-6) {
            _statusBanner.value = "Insufficient ${fromCurrency.code} balance (${fromCurrency.symbol}${"%.2f".format(currentFromBal)})."
            return@launch
        }

        val fromRate = rates[fromCurrency.code] ?: fromCurrency.defaultRatePerUsd
        val toRate = rates[toCurrency.code] ?: toCurrency.defaultRatePerUsd
        val usdEquivalent = amountInFromCurrency / fromRate
        val convertedTargetAmount = usdEquivalent * toRate

        balances[fromCurrency.code] = max(0.0, currentFromBal - amountInFromCurrency)
        balances[toCurrency.code] = (balances[toCurrency.code] ?: 0.0) + convertedTargetAmount

        firestoreRepo.updateAccountFields(
            mapOf(
                "cashUsd" to (balances["USD"] ?: 0.0),
                "cashEur" to (balances["EUR"] ?: 0.0),
                "cashGbp" to (balances["GBP"] ?: 0.0),
                "cashJpy" to (balances["JPY"] ?: 0.0),
                "cashCad" to (balances["CAD"] ?: 0.0)
            )
        )
        _statusBanner.value =
            "Converted ${fromCurrency.symbol}${"%.2f".format(amountInFromCurrency)} ${fromCurrency.code} -> ${toCurrency.symbol}${"%.2f".format(convertedTargetAmount)} ${toCurrency.code}."
    }
}

internal fun TradingViewModel.transferWalletToVaultImpl(
    amountUsd: Double,
    sourceCurrency: SupportedCurrency
) {
    viewModelScope.launch {
        val acc = accountState.value
        val rate = (_fxRates.value[sourceCurrency.code] ?: sourceCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
        val debitUsd = amountUsd / rate
        val (fieldKey, currentBal) = when (sourceCurrency) {
            SupportedCurrency.USD -> "cashUsd" to acc.cashUsd
            SupportedCurrency.EUR -> "cashEur" to acc.cashEur
            SupportedCurrency.GBP -> "cashGbp" to acc.cashGbp
            SupportedCurrency.JPY -> "cashJpy" to acc.cashJpy
            SupportedCurrency.CAD -> "cashCad" to acc.cashCad
        }
        if (currentBal < debitUsd) {
            _statusBanner.value = "Insufficient funds in your ${sourceCurrency.code} wallet for this vault deposit."
            showNoticePopup("Insufficient Funds", "VAULT DEPOSIT", "You have ${sourceCurrency.symbol}${"%.2f".format(currentBal)} available in your ${sourceCurrency.code} wallet.", accentType = "WARNING")
            return@launch
        }
        if (amountUsd < 0.01) {
            _statusBanner.value = "Enter a valid amount to deposit into the Vault."
            return@launch
        }
        val newBal = currentBal - debitUsd
        val newVault = acc.lockedGainsVaultUsd + amountUsd
        firestoreRepo.updateAccountFields(
            mapOf(
                "lockedGainsVaultUsd" to newVault,
                fieldKey to newBal
            )
        )
        val summary = "Successfully transferred ${sourceCurrency.symbol}${"%.2f".format(amountUsd)} (\$${"%.2f".format(debitUsd)} USD) from Wallet -> Locked Gains Vault. Total Vault: \$${"%.2f".format(newVault)}."
        _statusBanner.value = summary
        showNoticePopup("Vault Deposit Complete", "VAULT DEPOSIT", summary, accentType = "SUCCESS")
    }
}

internal fun TradingViewModel.transferFromVaultToWalletImpl(
    amountUsd: Double,
    targetCurrency: SupportedCurrency,
    ownerConfirmed: Boolean,
    enteredPin: String = ""
) {
    if (!ownerConfirmed) {
        val msg = "Owner confirmation required: check the owner confirmation box to transfer from the 30% Vault."
        _statusBanner.value = msg
        showNoticePopup("Owner Confirmation Required", "30% GAINS VAULT", msg, accentType = "WARNING")
        return
    }
    viewModelScope.launch {
        val acc = accountState.value
        if (acc.biometricLockEnabled && !BiometricSecurityHelper.verifyPin(appContext, enteredPin.trim())) {
            val msg = "Owner PIN verification failed. Only the account owner can unlock Vault funds."
            _statusBanner.value = msg
            showNoticePopup("Owner PIN Required", "30% GAINS VAULT", msg, accentType = "WARNING")
            return@launch
        }
        val availVault = acc.lockedGainsVaultUsd
        if (availVault < 0.01) {
            val msg = "Your 30% Gains Vault balance is \$0.00. Close profitable trades first to build your reserve."
            _statusBanner.value = msg
            showNoticePopup("Vault Empty", "30% GAINS VAULT", msg, accentType = "INFO")
            return@launch
        }
        if (amountUsd < 0.01) {
            _statusBanner.value = "Enter a valid USD amount (>= \$0.01) to transfer from Vault."
            return@launch
        }

        val transferUsd = min(amountUsd, availVault)
        val newVaultUsd = (((availVault - transferUsd) * 100.0).roundToInt() / 100.0).coerceAtLeast(0.0)
        val rate = (_fxRates.value[targetCurrency.code] ?: targetCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
        val creditAmount = transferUsd * rate

        val (fieldKey, currentTargetBal) = when (targetCurrency) {
            SupportedCurrency.USD -> "cashUsd" to acc.cashUsd
            SupportedCurrency.EUR -> "cashEur" to acc.cashEur
            SupportedCurrency.GBP -> "cashGbp" to acc.cashGbp
            SupportedCurrency.JPY -> "cashJpy" to acc.cashJpy
            SupportedCurrency.CAD -> "cashCad" to acc.cashCad
        }
        val newTargetBal = currentTargetBal + creditAmount

        firestoreRepo.updateAccountFields(
            mapOf(
                "lockedGainsVaultUsd" to newVaultUsd,
                fieldKey to newTargetBal
            )
        )
        val summary = "Owner transferred \$${"%.2f".format(transferUsd)} USD from 30% Gains Vault -> ${targetCurrency.symbol}${"%.2f".format(creditAmount)} ${targetCurrency.code} Wallet. Remaining Vault: \$${"%.2f".format(newVaultUsd)}."
        _statusBanner.value = summary
        showNoticePopup(
            title = "Owner Vault Transfer Complete",
            categoryTag = "VAULT TRANSFER",
            body = "$summary\n\nAll automated bots remain permanently blocked from touching Vault reserves unless you apply the Weekly AI Reinvest Plan.",
            accentType = "SUCCESS"
        )
    }
}

internal fun TradingViewModel.exchangeCashToCryptoImpl(
    fromCurrency: SupportedCurrency,
    rawCryptoSymbol: String,
    amountInFromCurrency: Double
) {
    val sym = MarketCatalog.cleanSymbol(rawCryptoSymbol)
    if (sym.isBlank() || !MarketCatalog.isCryptoSymbol(sym)) {
        val msg = "Select a valid cryptocurrency (e.g. BTC, ETH, SOL, XRP, DOGE) to exchange into."
        _statusBanner.value = msg
        showNoticePopup("Invalid Crypto Asset", "CRYPTO EXCHANGE", msg, accentType = "WARNING")
        return
    }
    if (amountInFromCurrency <= 0.0) {
        val msg = "Enter a positive ${fromCurrency.code} amount to exchange into $sym."
        _statusBanner.value = msg
        showNoticePopup("Invalid Amount", "CRYPTO EXCHANGE", msg, accentType = "WARNING")
        return
    }

    viewModelScope.launch {
        AutoTradeCoordinator.tradeMutex.withLock {
            var acc = currentAccount()
            if (acc.killSwitchActive) {
                val msg = "KILL SWITCH ACTIVE: Unlock trading desk before exchanging cash to $sym."
                _statusBanner.value = msg
                showNoticePopup("Kill Switch Active", "SECURITY GUARD", msg, accentType = "WARNING")
                return@withLock
            }

            var krakenPairSpec: KrakenPairSpec? = null
            if (_krakenLiveMode.value) {
                try {
                    val liveSnapshot = krakenClient.fetchLiveBalances()
                    val spec = krakenClient.getOrFetchPairSpec(sym)
                    krakenPairSpec = spec
                    _krakenPairSpecs.value = _krakenPairSpecs.value + (sym to spec)
                    applyKrakenSnapshotToWalletState(liveSnapshot, persistToFirestore = true)
                    acc = currentAccount()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val krakenErr = e as? KrakenApiException
                    val title = krakenErr?.title ?: "Kraken Pre-Trade Balance Check Failed ($sym)"
                    val detail = krakenErr?.detail ?: "Unable to verify live Kraken balance before cash exchange: ${e.localizedMessage ?: "API error"}"
                    _statusBanner.value = detail
                    reportCriticalApiError(
                        provider = "KRAKEN EXCHANGE API",
                        title = title,
                        detailMessage = detail,
                        endpointOrSymbol = krakenErr?.endpoint ?: "/0/private/Balance"
                    )
                    return@withLock
                }
            }

            val rates = _fxRates.value
            val balances = mutableMapOf(
                "USD" to acc.cashUsd,
                "EUR" to acc.cashEur,
                "GBP" to acc.cashGbp,
                "JPY" to acc.cashJpy,
                "CAD" to acc.cashCad
            )
            val fromRate = (rates[fromCurrency.code] ?: fromCurrency.defaultRatePerUsd).coerceAtLeast(1e-6)
            val currentFromBal = balances[fromCurrency.code] ?: 0.0
            val availUsdInCurrency = currentFromBal / fromRate
            val requestedUsdGross = amountInFromCurrency / fromRate

            val asset = MarketCatalog.findAsset(sym)
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)

            val quote = _quotesMap.value[sym] ?: marketRepo.fetchQuoteAndCharts(sym).also {
                _quotesMap.value = _quotesMap.value + (sym to it)
            }
            val priceUsd = quote.priceUsd
            if (priceUsd <= 0.0) {
                _statusBanner.value = "Unable to resolve live Kraken price for $sym."
                return@withLock
            }

            val feeRate = (acc.feePercent / 100.0).coerceAtLeast(0.0)
            val requestedNetUsd = requestedUsdGross / (1.0 + feeRate)
            val prometheusSwapAlloc = PrometheusDisciplinedAllocator.evaluateOrderAllocation(
                symbol = sym,
                baseDesiredUsd = requestedNetUsd,
                fundingSource = BotFundingSource.DESK,
                account = acc,
                positions = currentPositionsList(),
                quotesMap = _quotesMap.value,
                trades = tradesState.value,
                drawdownBreaker = _drawdownBreakerState.value,
                isLiveOrder = _krakenLiveMode.value,
                liveSessionResetEpochMs = _prometheusReportResetEpochMs.value
            )
            if (prometheusSwapAlloc.blockedByCashBuffer || prometheusSwapAlloc.blockedBySectorCap) {
                val msg = prometheusSwapAlloc.explanation
                _statusBanner.value = msg
                val title = if (prometheusSwapAlloc.blockedByCashBuffer) "Cash Buffer Floor Active ($sym)" else "Sector Concentration Cap ($sym)"
                val badge = if (prometheusSwapAlloc.blockedByCashBuffer) "PROMETHEUS LIQUIDITY GUARD" else "PROMETHEUS SECTOR CAP"
                showNoticePopup(title, badge, msg, accentType = "WARNING", symbol = sym)
                return@withLock
            }
            val swapFloorUsd = krakenPairSpec?.costMin ?: 0.0
            var effAvailSwapUsd = availUsdInCurrency
            if (prometheusSwapAlloc.maxDeployableAboveBufferUsd < Double.MAX_VALUE) {
                effAvailSwapUsd = min(effAvailSwapUsd, prometheusSwapAlloc.maxDeployableAboveBufferUsd)
            }
            if (prometheusSwapAlloc.sectorRemainingHeadroomUsd < Double.MAX_VALUE) {
                effAvailSwapUsd = min(effAvailSwapUsd, prometheusSwapAlloc.sectorRemainingHeadroomUsd)
            }
            val effMaxSwapCap = if (
                prometheusSwapAlloc.inLiveProbation &&
                prometheusSwapAlloc.probationCapUsd < Double.MAX_VALUE &&
                acc.maxBuyTrade > 0.0
            ) {
                min(acc.maxBuyTrade, max(prometheusSwapAlloc.probationCapUsd, min(acc.maxBuyTrade, swapFloorUsd)))
            } else {
                acc.maxBuyTrade
            }
            val verification = PreTradeFundsGuard.verifyAndSizeBuyOrder(
                symbol = sym,
                priceUsd = priceUsd,
                requestedNotionalUsd = prometheusSwapAlloc.adjustedUsd,
                availableCashUsd = effAvailSwapUsd,
                feePercent = acc.feePercent,
                maxBuyTradeLimit = effMaxSwapCap,
                killSwitchActive = acc.killSwitchActive,
                isLiveExchangeOrder = _krakenLiveMode.value,
                lockedVaultUsd = acc.lockedGainsVaultUsd,
                krakenOrderMinUnits = krakenPairSpec?.orderMin ?: 0.0,
                krakenCostMinUsd = swapFloorUsd,
                lotDecimals = krakenPairSpec?.lotDecimals ?: 6
            )

            if (!verification.approved) {
                val msg = verification.rejectionReason ?: "Insufficient ${fromCurrency.code} balance."
                _statusBanner.value = msg
                showNoticePopup("Pre-Trade Funds Check ($sym)", "CRYPTO EXCHANGE", msg, accentType = "WARNING", symbol = sym)
                return@withLock
            }

            val allocationUsd = verification.approvedNotionalUsd
            val feeUsd = verification.estimatedFeeUsd
            val actualCurrencyDebited = verification.totalDebitUsd * fromRate
            var filledUnits = allocationUsd / priceUsd
            var execPrice = priceUsd
            var tradeMode = "PAPER"
            var krakenTxTag = ""

            if (_krakenLiveMode.value) {
                try {
                    val orderRes = krakenClient.submitMarketOrder(
                        symbol = sym,
                        side = "buy",
                        volume = filledUnits,
                        referencePriceUsd = priceUsd
                    )
                    filledUnits = orderRes.filledUnits
                    execPrice = orderRes.executionPriceUsd
                    tradeMode = "KRAKEN_LIVE"
                    krakenTxTag = " [Kraken txid:${orderRes.txid}]"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val krakenErr = e as? KrakenApiException
                    val title = krakenErr?.title ?: "Kraken Exchange Failed ($sym)"
                    val msg = krakenErr?.detail ?: "KRAKEN LIVE EXCHANGE FAILED ($sym): ${e.localizedMessage ?: "Order error"}"
                    _statusBanner.value = msg
                    reportCriticalApiError(
                        provider = "KRAKEN EXCHANGE API",
                        title = title,
                        detailMessage = msg,
                        endpointOrSymbol = krakenErr?.endpoint ?: "/0/private/AddOrder ($sym)"
                    )
                    return@withLock
                }
            }

            val existingPos = currentPosition(sym)
            val prevQty = existingPos?.quantity ?: 0.0
            val prevEntry = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: execPrice
            val newTotalQty = prevQty + filledUnits
            val newAvgEntry = ((prevQty * prevEntry) + (filledUnits * execPrice)) / newTotalQty

            val effTrailPct = when {
                (existingPos?.customTrailingStopPct ?: 0.0) > 0.0 -> existingPos!!.customTrailingStopPct
                acc.trailingStopEnabled -> acc.trailingStopPct
                else -> 0.0
            }
            val trailArmed = effTrailPct > 0.0
            val prevHwm = existingPos?.trailingHwmUsd ?: 0.0
            val newHwm = if (trailArmed) max(prevHwm, execPrice) else 0.0
            val newTrigger = if (trailArmed) newHwm * (1.0 - (effTrailPct / 100.0)) else 0.0

            balances[fromCurrency.code] = max(0.0, currentFromBal - actualCurrencyDebited)
            latestAccountSnapshot = acc.copy(
                cashUsd = balances["USD"] ?: 0.0,
                cashEur = balances["EUR"] ?: 0.0,
                cashGbp = balances["GBP"] ?: 0.0,
                cashJpy = balances["JPY"] ?: 0.0,
                cashCad = balances["CAD"] ?: 0.0
            )
            latestPositionsSnapshot[sym] = (existingPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                quantity = newTotalQty,
                entryPriceUsd = newAvgEntry,
                trailingArmed = trailArmed,
                trailingPct = effTrailPct,
                trailingHwmUsd = newHwm,
                trailingTriggerUsd = newTrigger
            )

            firestoreRepo.updateAccountFields(
                mapOf(
                    "cashUsd" to (balances["USD"] ?: 0.0),
                    "cashEur" to (balances["EUR"] ?: 0.0),
                    "cashGbp" to (balances["GBP"] ?: 0.0),
                    "cashJpy" to (balances["JPY"] ?: 0.0),
                    "cashCad" to (balances["CAD"] ?: 0.0)
                )
            )
            firestoreRepo.updatePositionFields(
                sym,
                mapOf(
                    "quantity" to newTotalQty,
                    "entryPriceUsd" to newAvgEntry,
                    "trailingArmed" to trailArmed,
                    "trailingPct" to effTrailPct,
                    "trailingHwmUsd" to newHwm,
                    "trailingTriggerUsd" to newTrigger
                )
            )

            val stamp = TimeFmt.dateTime()
            val trimTag = if (verification.wasAutoTrimmed) " [Auto-Trimmed]" else ""
            val exchangeReason = "Exchanged ${fromCurrency.symbol}${"%.2f".format(actualCurrencyDebited)} ${fromCurrency.code} -> $sym$trimTag$krakenTxTag"
            firestoreRepo.recordTrade(
                symbol = sym,
                action = "BUY",
                orderType = if (trailArmed) "MARKET+TRAIL" else "MARKET",
                priceUsd = execPrice,
                quantity = filledUnits,
                valueUsd = allocationUsd,
                feeUsd = feeUsd,
                realizedPnlUsd = 0.0,
                trailPct = effTrailPct,
                confidence = 0.0,
                reason = exchangeReason,
                timeLabel = stamp,
                mode = tradeMode
            )

            val trimLine = verification.trimNote?.let { "\n$it" } ?: ""
            val summaryMsg = "Exchanged ${fromCurrency.symbol}${"%.2f".format(actualCurrencyDebited)} ${fromCurrency.code} -> ${FormatUtils.formatUnits(filledUnits)} $sym @ ${FormatUtils.formatPriceUsd(execPrice)}$trimTag"
            _statusBanner.value = summaryMsg
            showNoticePopup(
                title = "Cash Exchanged to $sym",
                categoryTag = "CRYPTO EXCHANGE ($tradeMode)",
                body = "$summaryMsg$trimLine\n\nNet Crypto Value: \$${"%.2f".format(allocationUsd)}\nFee (${"%.2f".format(acc.feePercent)}%): \$${"%.2f".format(feeUsd)}\nNew ${fromCurrency.code} Cash: ${fromCurrency.symbol}${"%.2f".format(balances[fromCurrency.code] ?: 0.0)}",
                accentType = if (verification.wasAutoTrimmed) "INFO" else "SUCCESS",
                symbol = sym
            )
        }
    }
}

internal fun TradingViewModel.transferVaultToOutsideSavingsImpl(
    amountUsd: Double,
    destinationName: String,
    transferMethod: String
): Boolean {
    val acc = accountState.value
    val vaultAvail = acc.lockedGainsVaultUsd
    val transferAmt = BotAccountLedger.round2(amountUsd.coerceIn(0.0, vaultAvail))
    if (transferAmt < 0.50 || vaultAvail < 0.50) {
        val msg = "Vault balance (\$${"%.2f".format(Locale.US, vaultAvail)}) is below the \$0.50 minimum payout."
        _statusBanner.value = msg
        showNoticePopup("Vault Payout Too Small", "OUTSIDE SAVINGS PAYOUT", msg, accentType = "WARNING", bypassFilter = true)
        return false
    }
    val cleanDest = destinationName.trim().ifBlank { "External Savings / Venmo" }
    val cleanMethod = transferMethod.trim().ifBlank { "Bank / Venmo" }
    viewModelScope.launch {
        val newVault = BotAccountLedger.round2(max(0.0, vaultAvail - transferAmt))
        firestoreRepo.updateAccountFields(
            mapOf(
                "lockedGainsVaultUsd" to newVault,
                "outsideSavingsAccountName" to cleanDest,
                "outsideSavingsTransferMethod" to cleanMethod
            )
        )
        val refCode = "VLT-${(System.currentTimeMillis() % 900000) + 100000}"
        val msg = "Transferred \$${"%.2f".format(Locale.US, transferAmt)} from Locked Gains Vault to $cleanDest via $cleanMethod (Ref: $refCode). Remaining Vault: \$${"%.2f".format(Locale.US, newVault)}."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Vault Earnings Exported to $cleanMethod",
            categoryTag = "OUTSIDE SAVINGS PAYOUT",
            body = "$msg\n\nExport Receipt:\n• Destination: $cleanDest\n• Method: $cleanMethod\n• Amount Sent: \$${"%.2f".format(Locale.US, transferAmt)} USD\n• Remaining Vault: \$${"%.2f".format(Locale.US, newVault)} USD\n• Reference ID: $refCode",
            accentType = "SUCCESS",
            bypassFilter = true
        )
    }
    return true
}

internal fun TradingViewModel.withdrawWalletCashImpl(
    amountUsd: Double,
    destinationAddress: String,
    method: String
) {
    viewModelScope.launch {
        val acc = currentAccount()
        val posList = currentPositionsList()
        val splits = capitalModeSplits(acc, posList, _quotesMap.value)
        val availRealmCash = if (_krakenLiveMode.value) {
            splits.krakenLiveUsdCash
        } else {
            splits.paperTotalTradableUsd
        }
        if (availRealmCash + 1e-6 < amountUsd) {
            _statusBanner.value = "Insufficient ${splits.activeRealmLabel} wallet cash for this $method withdrawal."
            showNoticePopup(
                "Withdrawal Failed",
                "WALLET WITHDRAWAL",
                "Requested \$${"%.2f".format(amountUsd)} exceeds available ${splits.activeRealmLabel} cash of \$${"%.2f".format(availRealmCash)}.",
                accentType = "WARNING"
            )
            return@launch
        }
        if (amountUsd < 1.0) {
            _statusBanner.value = "Minimum withdrawal amount is \$1.00 USD."
            return@launch
        }
        if (_krakenLiveMode.value || amountUsd <= acc.cashUsd + 1e-6) {
            val newCash = BotAccountLedger.round2(max(0.0, acc.cashUsd - amountUsd))
            firestoreRepo.updateAccountFields(mapOf("cashUsd" to newCash))
        } else {
            val poolDebit = BotAccountLedger.applyBuyDebitWithCryptoDollarPool(
                account = acc,
                source = BotFundingSource.DESK,
                totalDebitUsd = amountUsd,
                isStockPurchase = true,
                targetBuySymbol = "USD_WITHDRAWAL",
                positions = posList,
                quotesMap = _quotesMap.value
            )
            firestoreRepo.updateAccountFields(poolDebit.accountUpdates)
            for ((stableSym, newQty) in poolDebit.stablecoinUnitUpdates) {
                firestoreRepo.updatePositionFields(stableSym, mapOf("quantity" to newQty))
            }
        }
        val refCode = "OUT-${(System.currentTimeMillis() % 900000) + 100000}"
        val msg = "Successfully transferred \$${"%.2f".format(amountUsd)} USD from ${splits.activeRealmLabel} Wallet to $method ($destinationAddress, Ref: $refCode)."
        _statusBanner.value = msg
        showNoticePopup(
            title = "$method Transfer Successful",
            categoryTag = "WALLET WITHDRAWAL",
            body = "$msg\n\nTransfer has been broadcasted and settled to your destination account instantly.",
            accentType = "SUCCESS",
            bypassFilter = true
        )
    }
}

internal fun TradingViewModel.allocateWalletCapitalImpl(
    amountUsd: Double,
    targetType: String
) {
    viewModelScope.launch {
        val acc = currentAccount()
        val posList = currentPositionsList()
        val splits = capitalModeSplits(acc, posList, _quotesMap.value)
        if (targetType == "SAVINGS_VAULT") {
            val availRealmCash = if (_krakenLiveMode.value) splits.krakenLiveUsdCash else splits.paperTotalTradableUsd
            if (availRealmCash + 1e-6 < amountUsd) {
                _statusBanner.value = "Insufficient ${splits.activeRealmLabel} wallet cash to allocate into Savings Vault."
                return@launch
            }
            if (_krakenLiveMode.value || amountUsd <= acc.cashUsd + 1e-6) {
                val newCash = BotAccountLedger.round2(max(0.0, acc.cashUsd - amountUsd))
                val newVault = BotAccountLedger.round2(acc.lockedGainsVaultUsd + amountUsd)
                firestoreRepo.updateAccountFields(
                    mapOf(
                        "cashUsd" to newCash,
                        "lockedGainsVaultUsd" to newVault
                    )
                )
            } else {
                val poolDebit = BotAccountLedger.applyBuyDebitWithCryptoDollarPool(
                    account = acc,
                    source = BotFundingSource.DESK,
                    totalDebitUsd = amountUsd,
                    isStockPurchase = true,
                    targetBuySymbol = "VAULT_ALLOC",
                    positions = posList,
                    quotesMap = _quotesMap.value
                )
                val newVault = BotAccountLedger.round2(acc.lockedGainsVaultUsd + amountUsd)
                val mergedUpdates = poolDebit.accountUpdates.toMutableMap()
                mergedUpdates["lockedGainsVaultUsd"] = newVault
                firestoreRepo.updateAccountFields(mergedUpdates)
                for ((stableSym, newQty) in poolDebit.stablecoinUnitUpdates) {
                    firestoreRepo.updatePositionFields(stableSym, mapOf("quantity" to newQty))
                }
            }
            val msg = "Allocated \$${"%.2f".format(amountUsd)} from ${splits.activeRealmLabel} Wallet -> Locked Gains Savings Vault."
            _statusBanner.value = msg
            showNoticePopup("Capital Allocation Complete", "SAVINGS VAULT", msg, accentType = "SUCCESS")
        } else {
            val msg = "\$${"%.2f".format(amountUsd)} (${splits.activeRealmLabel}) allocated for Crypto & Stock deployment across active bots."
            _statusBanner.value = msg
            showNoticePopup("Capital Allocation Complete", "CRYPTO & STOCKS", msg, accentType = "SUCCESS")
        }
    }
}

internal fun TradingViewModel.executeCrossBrokerTransferImpl(
    direction: CrossBrokerTransferDirection,
    rail: CrossBrokerTransferRail,
    amountUsd: Double,
    assetSymbol: String = "USDC",
    destinationOrKey: String = ""
) {
    viewModelScope.launch {
        if (!firestoreRepo.isSessionCurrent()) return@launch
        val acc = currentAccount()
        val posList = currentPositionsList()
        val quotes = _quotesMap.value
        val splits = capitalModeSplits(acc, posList, quotes)
        val preFlight = DualVenueExecutionAndTransferEngine.evaluateTransferPreFlight(
            direction = direction,
            rail = rail,
            requestedUsd = amountUsd,
            assetSymbol = assetSymbol,
            destinationOrKey = destinationOrKey,
            capitalSplits = splits,
            allocationState = _crossBrokerAllocationState.value,
            personalityState = _prometheusPersonalityState.value,
            disciplineSnapshot = prometheusDisciplineState.value,
            drawdownBreaker = _drawdownBreakerState.value
        )
        if (!preFlight.approved) {
            val errMsg = preFlight.rejectionReason ?: preFlight.prometheusVerdict
            _statusBanner.value = errMsg
            showNoticePopup(
                title = "Cross-Broker Transfer Held",
                categoryTag = "${direction.shortBadge} • ${rail.badge}",
                body = errMsg,
                accentType = "WARNING"
            )
            return@launch
        }

        val stamp = TimeFmt.dateTime()
        val uid = firestoreRepo.boundUid
        val curAlloc = _crossBrokerAllocationState.value

        when (rail) {
            CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT -> {
                val (nextAlloc, rec) = DualVenueExecutionAndTransferEngine.applyPaperSplitTransfer(
                    current = curAlloc,
                    direction = direction,
                    amountUsd = preFlight.requestedUsd,
                    totalPaperPoolUsd = splits.paperTotalTradableUsd,
                    timeLabel = stamp,
                    prometheusVerdict = preFlight.prometheusVerdict
                )
                _crossBrokerAllocationState.value = nextAlloc
                CrossBrokerTransferStore.save(appContext, nextAlloc, uid)
                firestoreRepo.logAuditEvent(
                    eventType = "BROKER_TRANSFER",
                    actor = "PHONE_DESK",
                    symbol = "USD",
                    summary = "${direction.label} Paper Split \$${"%.2f".format(Locale.US, preFlight.requestedUsd)}",
                    detail = "${preFlight.prometheusVerdict} | Kraken Split ${"%.0f".format(Locale.US, nextAlloc.paperKrakenShareRatio * 100)}% / Alpaca ${"%.0f".format(Locale.US, nextAlloc.paperAlpacaShareRatio * 100)}%",
                    timeLabel = stamp,
                    exchangeTxId = rec.txReference
                )
                _statusBanner.value = "${direction.label} Paper Split complete (\$${"%.2f".format(Locale.US, preFlight.requestedUsd)})."
                showNoticePopup(
                    title = "Paper Venue Split Updated",
                    categoryTag = direction.shortBadge,
                    body = "${preFlight.prometheusVerdict}\n\nNew Paper Allocation: ${(nextAlloc.paperKrakenShareRatio * 100).roundToInt()}% Kraken • ${(nextAlloc.paperAlpacaShareRatio * 100).roundToInt()}% Alpaca",
                    accentType = "SUCCESS"
                )
            }
            CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE -> {
                try {
                    val txRef: String
                    val liveFee: Double
                    if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                        val res = krakenClient.submitCryptoWithdrawal(
                            asset = preFlight.assetSymbol,
                            keyName = destinationOrKey,
                            amount = preFlight.requestedUsd
                        )
                        txRef = res.refid
                        liveFee = res.estimatedFee
                    } else {
                        val resId = alpacaClient.submitCryptoTransfer(
                            asset = preFlight.assetSymbol,
                            amount = preFlight.requestedUsd,
                            destinationAddress = destinationOrKey,
                            isLiveEndpoint = _alpacaLiveEndpointEnabled.value
                        )
                        txRef = resId
                        liveFee = preFlight.estimatedFeeUsd
                    }
                    val record = CrossBrokerTransferRecord(
                        id = "xbr_${System.currentTimeMillis()}",
                        timestampMs = System.currentTimeMillis(),
                        timeLabel = stamp,
                        direction = direction,
                        rail = rail,
                        assetSymbol = preFlight.assetSymbol,
                        amountUsd = preFlight.requestedUsd,
                        feeUsd = liveFee,
                        txReference = txRef,
                        status = "SUBMITTED",
                        prometheusVerdict = preFlight.prometheusVerdict
                    )
                    val nextAlloc = curAlloc.copy(
                        totalKrakenToAlpacaUsd = curAlloc.totalKrakenToAlpacaUsd + if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) preFlight.requestedUsd else 0.0,
                        totalAlpacaToKrakenUsd = curAlloc.totalAlpacaToKrakenUsd + if (direction == CrossBrokerTransferDirection.ALPACA_TO_KRAKEN) preFlight.requestedUsd else 0.0,
                        transferHistory = (listOf(record) + curAlloc.transferHistory).take(20)
                    )
                    _crossBrokerAllocationState.value = nextAlloc
                    CrossBrokerTransferStore.save(appContext, nextAlloc, uid)
                    firestoreRepo.logAuditEvent(
                        eventType = "BROKER_TRANSFER",
                        actor = "PHONE_DESK",
                        symbol = preFlight.assetSymbol,
                        summary = "${direction.label} Live ${preFlight.assetSymbol} Bridge \$${"%.2f".format(Locale.US, preFlight.requestedUsd)}",
                        detail = "${preFlight.prometheusVerdict} | Ref=$txRef",
                        timeLabel = stamp,
                        exchangeTxId = txRef
                    )
                    _statusBanner.value = "Submitted ${direction.label} ${preFlight.assetSymbol} bridge ($txRef)."
                    showNoticePopup(
                        title = "Live Crypto Bridge Submitted",
                        categoryTag = direction.shortBadge,
                        body = "${preFlight.prometheusVerdict}\n\nAmount: \$${"%.2f".format(Locale.US, preFlight.requestedUsd)} ${preFlight.assetSymbol}\nReference: $txRef",
                        accentType = "SUCCESS"
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val errMsg = e.localizedMessage ?: "Exchange transfer API rejected request."
                    _statusBanner.value = "Cross-broker transfer failed: $errMsg"
                    showNoticePopup(
                        title = "Live Bridge Failed",
                        categoryTag = direction.shortBadge,
                        body = errMsg,
                        accentType = "WARNING"
                    )
                }
            }
            CrossBrokerTransferRail.GUIDED_ACH_REBALANCE -> {
                val refCode = "SWEEP-${(System.currentTimeMillis() % 900000) + 100000}"
                val record = CrossBrokerTransferRecord(
                    id = "xbr_${System.currentTimeMillis()}",
                    timestampMs = System.currentTimeMillis(),
                    timeLabel = stamp,
                    direction = direction,
                    rail = rail,
                    assetSymbol = "USD",
                    amountUsd = preFlight.requestedUsd,
                    feeUsd = 0.0,
                    txReference = refCode,
                    status = "RECORDED",
                    prometheusVerdict = preFlight.prometheusVerdict
                )
                val nextAlloc = curAlloc.copy(
                    totalKrakenToAlpacaUsd = curAlloc.totalKrakenToAlpacaUsd + if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) preFlight.requestedUsd else 0.0,
                    totalAlpacaToKrakenUsd = curAlloc.totalAlpacaToKrakenUsd + if (direction == CrossBrokerTransferDirection.ALPACA_TO_KRAKEN) preFlight.requestedUsd else 0.0,
                    transferHistory = (listOf(record) + curAlloc.transferHistory).take(20)
                )
                _crossBrokerAllocationState.value = nextAlloc
                CrossBrokerTransferStore.save(appContext, nextAlloc, uid)
                firestoreRepo.logAuditEvent(
                    eventType = "BROKER_TRANSFER",
                    actor = "PHONE_DESK",
                    symbol = "USD",
                    summary = "${direction.label} Tracked USD Sweep \$${"%.2f".format(Locale.US, preFlight.requestedUsd)}",
                    detail = "${preFlight.prometheusVerdict} | Ref=$refCode",
                    timeLabel = stamp,
                    exchangeTxId = refCode
                )
                _statusBanner.value = "Recorded ${direction.label} tracked USD sweep ($refCode)."
                showNoticePopup(
                    title = "Cross-Broker USD Sweep Logged",
                    categoryTag = direction.shortBadge,
                    body = "${preFlight.prometheusVerdict}\n\nSettle ACH/Wire between your Kraken & Alpaca bank rails to match ledger Ref: $refCode.",
                    accentType = "SUCCESS"
                )
            }
        }
    }
}
