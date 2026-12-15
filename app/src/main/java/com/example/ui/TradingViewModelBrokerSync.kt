package com.example.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.AlertNotificationHelper
import com.example.data.AlpacaApiException
import com.example.data.AlpacaBrokerClient
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CryptoFastBotEngine
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DeepLearningTradingAgent
import com.example.data.DrawdownCircuitBreaker
import com.example.data.DrawdownCircuitBreakerPreferences
import com.example.data.FormatUtils
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.KrakenApiException
import com.example.data.KrakenBalanceSnapshot
import com.example.data.KrakenExchangeClient
import com.example.data.LimitOrder
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.NetworkEndpointTester
import com.example.data.NetworkSweepUiState
import com.example.data.PortfolioPosition
import com.example.data.ProfitFirstBotPreferences
import com.example.data.ProfitFirstDlBotEngine
import com.example.data.PrometheusDisciplinedAllocator
import com.example.data.PrometheusTranchePreferences
import com.example.data.SlippageAndAuditTracker
import com.example.data.SupportedCurrency
import com.example.data.SyncDiagnostics
import com.example.data.SystemNoticePopup
import com.example.data.UserAccount
import com.example.data.WorkerConfigProbe
import com.example.data.WorkerConfigProbeUiState
import com.example.service.AutoTradeCoordinator
import com.example.util.TimeFmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private const val TAG_BROKER_SYNC = "TradingViewModel"

internal suspend fun TradingViewModel.applyKrakenSnapshotToWalletStateImpl(
    fetched: KrakenBalanceSnapshot,
    persistToFirestore: Boolean = true
) {
    val accNow = currentAccount()
    val isLive = _krakenLiveMode.value
    val report = fetched.accountingReport
    if (report != null) {
        KrakenExchangeClient.publishAccountReport(report)
    }
    val isWsOnlyUpdate = fetched.sourceTransport.startsWith("WS", ignoreCase = true)

    val updatedAcc = if (isLive) {
        accNow.copy(
            cashUsd = fetched.usdFree,
            cashEur = fetched.eurFree,
            cashGbp = fetched.gbpFree,
            cashJpy = fetched.jpyFree,
            cashCad = fetched.cadFree,
            cryptoBotCashUsd = 0.0,
            expertBotCashUsd = 0.0,
            expertCryptoBotCashUsd = 0.0,
            jointBotCashUsd = 0.0,
            lockedGainsVaultUsd = 0.0,
            startingBalanceUsd = when {
                report != null && report.hasVerifiedBasis -> report.startingCapitalUsd
                report != null && !report.hasVerifiedBasis -> 0.0
                else -> accNow.startingBalanceUsd
            },
            cryptoBotIncomeUsd = report?.realizedPnlUsd ?: accNow.cryptoBotIncomeUsd,
            krakenStakedEarnUsd = report?.stakedEarnTotalUsd ?: if (!isWsOnlyUpdate) fetched.lockedNonSpotUsd else accNow.krakenStakedEarnUsd,
            krakenBasisVerified = report?.hasVerifiedBasis ?: accNow.krakenBasisVerified,
            krakenTotalFeesUsd = report?.totalFeesUsd ?: accNow.krakenTotalFeesUsd,
            krakenTotalDepositsUsd = report?.totalDepositsUsd ?: accNow.krakenTotalDepositsUsd,
            krakenTotalWithdrawalsUsd = report?.totalWithdrawalsUsd ?: accNow.krakenTotalWithdrawalsUsd
        )
    } else {
        accNow.copy(
            cashUsd = fetched.usdFree,
            cashEur = fetched.eurFree,
            cashGbp = fetched.gbpFree,
            cashJpy = fetched.jpyFree,
            cashCad = fetched.cadFree
        )
    }
    lastLocalMutationEpochMs = System.currentTimeMillis()
    latestAccountSnapshot = updatedAcc

    for (existing in currentPositionsList()) {
        if (MarketCatalog.isCryptoSymbol(existing.symbol) &&
            existing.quantity > 0.0 &&
            !fetched.assetBalances.containsKey(existing.symbol)
        ) {
            latestPositionsSnapshot[existing.symbol] = existing.copy(quantity = 0.0)
            if (persistToFirestore) {
                firestoreRepo.updatePositionFields(existing.symbol, mapOf("quantity" to 0.0))
            }
        }
    }
    val verifiedBasisMap = report?.costBasisBySymbolUsd ?: emptyMap()
    for ((sym, qty) in fetched.assetBalances) {
        val asset = MarketCatalog.findAsset(sym)
        if (persistToFirestore) {
            firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
        }
        val cur = latestPositionsSnapshot[sym] ?: PortfolioPosition(sym, asset.name, asset.category)
        val verifiedEntry = verifiedBasisMap[sym]?.takeIf { it > 0.0 }
        val resolvedEntry = verifiedEntry ?: cur.entryPriceUsd
        latestPositionsSnapshot[sym] = cur.copy(quantity = qty, entryPriceUsd = resolvedEntry)
        if (persistToFirestore) {
            val posFields = mutableMapOf<String, Any>("quantity" to qty)
            if (verifiedEntry != null) {
                posFields["entryPriceUsd"] = verifiedEntry
            }
            firestoreRepo.updatePositionFields(sym, posFields)
        }
    }

    _lastKrakenWalletSyncLabel.value = "${TimeFmt.time()} (${fetched.sourceTransport})"
    _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L

    if (persistToFirestore) {
        val accUpdates = mutableMapOf<String, Any>(
            "cashUsd" to updatedAcc.cashUsd,
            "cashEur" to updatedAcc.cashEur,
            "cashGbp" to updatedAcc.cashGbp,
            "cashJpy" to updatedAcc.cashJpy,
            "cashCad" to updatedAcc.cashCad
        )
        if (isLive) {
            accUpdates["cryptoBotCashUsd"] = 0.0
            accUpdates["expertBotCashUsd"] = 0.0
            accUpdates["expertCryptoBotCashUsd"] = 0.0
            accUpdates["lockedGainsVaultUsd"] = 0.0
            if (report != null || !isWsOnlyUpdate) {
                accUpdates["startingBalanceUsd"] = updatedAcc.startingBalanceUsd
                accUpdates["cryptoBotIncomeUsd"] = updatedAcc.cryptoBotIncomeUsd
                accUpdates["krakenStakedEarnUsd"] = updatedAcc.krakenStakedEarnUsd
                accUpdates["krakenBasisVerified"] = updatedAcc.krakenBasisVerified
                accUpdates["krakenTotalFeesUsd"] = updatedAcc.krakenTotalFeesUsd
                accUpdates["krakenTotalDepositsUsd"] = updatedAcc.krakenTotalDepositsUsd
                accUpdates["krakenTotalWithdrawalsUsd"] = updatedAcc.krakenTotalWithdrawalsUsd
            }
        }
        firestoreRepo.updateAccountFields(accUpdates)
    }
}

internal fun TradingViewModel.toggleKrakenLiveModeImpl() {
    KrakenExchangeClient.syncFromPreferences(appContext)
    val next = !_krakenLiveMode.value
    if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
        val msg = "Enter your Kraken API Key and Secret to enable Kraken Live order execution."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Kraken Live Keys Required",
            categoryTag = "KRAKEN EXCHANGE",
            body = msg,
            accentType = "WARNING",
            bypassFilter = true
        )
        return
    }
    toggleMasterLiveTrading(purgePaperData = true, forceTargetState = next)
}

internal fun TradingViewModel.toggleCryptoBotLiveLicenseImpl(purgePaperData: Boolean = true) {
    if (_isUpdatingLiveMode.value) return
    KrakenExchangeClient.syncFromPreferences(appContext)
    val acc = currentAccount()
    val currentlyLive = acc.cryptoBotLiveRealMoney || acc.masterLiveRealMoney
    val next = !currentlyLive
    if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
        val msg = "Enter your Kraken API Key and Secret to execute real-money Crypto Bot trades."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Kraken Live Keys Required",
            categoryTag = "KRAKEN EXCHANGE",
            body = msg,
            accentType = "WARNING",
            bypassFilter = true
        )
        return
    }
    val nextCrypto = next
    val nextExpert = acc.expertBotLiveRealMoney || acc.masterLiveRealMoney
    val nextMaster = if (next) (nextCrypto && nextExpert) else false
    applyLiveLicenseTransitionImpl(
        targetLabel = "Crypto Bot",
        enabling = next,
        nextCrypto = nextCrypto,
        nextExpert = nextExpert,
        nextMaster = nextMaster,
        purgePaperData = purgePaperData
    )
}

internal fun TradingViewModel.toggleExpertBotLiveLicenseImpl(purgePaperData: Boolean = true) {
    if (_isUpdatingLiveMode.value) return
    KrakenExchangeClient.syncFromPreferences(appContext)
    val acc = currentAccount()
    val currentlyLive = acc.expertBotLiveRealMoney || acc.masterLiveRealMoney
    val next = !currentlyLive
    val hasBrokerForExpert = KrakenExchangeClient.isCredentialsConfigured() ||
        (AlpacaBrokerClient.isCredentialsConfigured() && _alpacaLiveEndpointEnabled.value)
    if (next && !hasBrokerForExpert) {
        val msg = "Enter your Kraken API Key and Secret (or configure ALPACA_API_KEY & ALPACA_API_SECRET in AI Studio Secrets with Live Endpoint enabled) to execute real-money Deep Learning Agent trades."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Live Brokerage Keys Required",
            categoryTag = "BROKERAGE LICENSE",
            body = msg,
            accentType = "WARNING",
            bypassFilter = true
        )
        return
    }
    val nextExpert = next
    val nextCrypto = acc.cryptoBotLiveRealMoney || acc.masterLiveRealMoney
    val nextMaster = if (next) (nextCrypto && nextExpert) else false
    applyLiveLicenseTransitionImpl(
        targetLabel = "Expert Bot",
        enabling = next,
        nextCrypto = nextCrypto,
        nextExpert = nextExpert,
        nextMaster = nextMaster,
        purgePaperData = purgePaperData
    )
}

internal fun TradingViewModel.toggleMasterLiveTradingImpl(
    purgePaperData: Boolean = true,
    forceTargetState: Boolean? = null
) {
    if (_isUpdatingLiveMode.value) return
    KrakenExchangeClient.syncFromPreferences(appContext)
    val acc = currentAccount()
    val currentlyLive = acc.masterLiveRealMoney || (acc.cryptoBotLiveRealMoney && acc.expertBotLiveRealMoney)
    val next = forceTargetState ?: !currentlyLive
    if (next && !KrakenExchangeClient.isCredentialsConfigured()) {
        val msg = "Enter your Kraken API Key and Secret to activate master real-money execution."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Kraken Live Keys Required",
            categoryTag = "MASTER LIVE SWITCH",
            body = msg,
            accentType = "WARNING",
            bypassFilter = true
        )
        return
    }
    applyLiveLicenseTransitionImpl(
        targetLabel = "Master Live Switch",
        enabling = next,
        nextCrypto = next,
        nextExpert = next,
        nextMaster = next,
        purgePaperData = purgePaperData
    )
}

internal fun TradingViewModel.applyLiveLicenseTransitionImpl(
    targetLabel: String,
    enabling: Boolean,
    nextCrypto: Boolean,
    nextExpert: Boolean,
    nextMaster: Boolean,
    purgePaperData: Boolean
) {
    viewModelScope.launch {
        _isUpdatingLiveMode.value = true
        val prevAccount = currentAccount()
        val prevKrakenLive = _krakenLiveMode.value
        val anyNextLive = nextMaster || nextCrypto || nextExpert
        try {
            AutoTradeCoordinator.tradeMutex.withLock {
                val now = System.currentTimeMillis()
                lastLocalMutationEpochMs = now
                AutoTradeCoordinator.lastAutoCycleEpochMs = now

                val optimisticAcc = if (enabling && purgePaperData) {
                    prevAccount.copy(
                        masterLiveRealMoney = nextMaster,
                        cryptoBotLiveRealMoney = nextCrypto,
                        expertBotLiveRealMoney = nextExpert,
                        cashUsd = 0.0,
                        cashEur = 0.0,
                        cashGbp = 0.0,
                        cashJpy = 0.0,
                        cashCad = 0.0,
                        lockedGainsVaultUsd = 0.0,
                        cryptoBotCashUsd = 0.0,
                        expertBotCashUsd = 0.0,
                        expertCryptoBotCashUsd = 0.0,
                        jointBotCashUsd = 0.0,
                        cryptoBotIncomeUsd = 0.0,
                        expertBotIncomeUsd = 0.0,
                        cryptoProceedsPoolUsd = 0.0,
                        startingBalanceUsd = 0.0,
                        dailyStartEquityUsd = 0.0
                    )
                } else {
                    prevAccount.copy(
                        masterLiveRealMoney = nextMaster,
                        cryptoBotLiveRealMoney = nextCrypto,
                        expertBotLiveRealMoney = nextExpert
                    )
                }
                latestAccountSnapshot = optimisticAcc
                _localAccountOverride.value = optimisticAcc
                KrakenExchangeClient.setLiveModeEnabled(appContext, anyNextLive)
                _krakenLiveMode.value = anyNextLive

                if (!hasLoadedCloudAccount) {
                    firestoreRepo.ensureDefaultAccountAndPositions(TimeFmt.date())
                }

                val updates = mapOf<String, Any>(
                    "masterLiveRealMoney" to nextMaster,
                    "cryptoBotLiveRealMoney" to nextCrypto,
                    "expertBotLiveRealMoney" to nextExpert
                )
                val writeResult = firestoreRepo.updateAccountFields(updates)
                if (writeResult.isFailure) {
                    latestAccountSnapshot = prevAccount
                    _localAccountOverride.value = null
                    KrakenExchangeClient.setLiveModeEnabled(appContext, prevKrakenLive)
                    _krakenLiveMode.value = prevKrakenLive
                    val errMsg = writeResult.exceptionOrNull()?.localizedMessage ?: "Cloud account update rejected."
                    val fullMsg = "Could not update $targetLabel: $errMsg"
                    _statusBanner.value = fullMsg
                    showNoticePopup(
                        title = "$targetLabel Update Failed",
                        categoryTag = "KRAKEN EXCHANGE",
                        body = fullMsg,
                        accentType = "ERROR",
                        bypassFilter = true
                    )
                    return@withLock
                }

                if (enabling && purgePaperData) {
                    val zeroed = currentPositionsList().map { p ->
                        p.copy(
                            quantity = 0.0,
                            entryPriceUsd = 0.0,
                            trailingArmed = false,
                            trailingHwmUsd = 0.0,
                            trailingTriggerUsd = 0.0
                        )
                    }
                    zeroed.forEach { latestPositionsSnapshot[it.symbol] = it }
                    _localPositionsOverride.value = zeroed
                    firestoreRepo.purgePaperDataForLiveMode()
                }

                if (enabling) {
                    resetPrometheusReportCard(System.currentTimeMillis())
                }

                lastLocalMutationEpochMs = System.currentTimeMillis()
                _localAccountOverride.value = null
                _localPositionsOverride.value = null
            }

            if (enabling) {
                krakenClient.ensurePrivateWalletStream(viewModelScope)
                performKrakenLiveSyncNow(showPopup = true, forceFullAudit = true)
            } else {
                krakenClient.stopPrivateWalletStream()
            }

            val msg = if (enabling) {
                if (purgePaperData) {
                    "$targetLabel LIVE ACTIVATED • Paper balances cleared and synced live with Kraken."
                } else {
                    "$targetLabel LIVE ACTIVATED • Routing real-money orders to Kraken."
                }
            } else {
                "$targetLabel REVERTED TO PAPER • Real-money execution paused for $targetLabel."
            }
            _statusBanner.value = msg
            showNoticePopup(
                title = if (enabling) "$targetLabel: Real Money Live" else "$targetLabel: Paper Mode",
                categoryTag = if (targetLabel == "Master Live Switch") "MASTER LIVE SWITCH" else "BOT LICENSE",
                body = msg,
                accentType = if (enabling) "SUCCESS" else "INFO",
                bypassFilter = true
            )
        } finally {
            _localAccountOverride.value = null
            _localPositionsOverride.value = null
            _stateRefreshTrigger.value = _stateRefreshTrigger.value + 1L
            _isUpdatingLiveMode.value = false
        }
    }
}

internal fun TradingViewModel.syncKrakenLiveBalancesImpl(showPopup: Boolean = true) {
    KrakenExchangeClient.syncFromPreferences(appContext)
    if (!KrakenExchangeClient.isCredentialsConfigured()) {
        if (showPopup) {
            val msg = "Enter your Kraken API Key and Secret in the API Keys panel before syncing Kraken balances."
            _statusBanner.value = msg
            reportCriticalApiError(
                provider = "KRAKEN EXCHANGE API",
                title = "Kraken API Keys Missing",
                detailMessage = msg,
                endpointOrSymbol = "/0/private/Balance"
            )
        }
        return
    }
    viewModelScope.launch {
        if (showPopup) {
            _statusBanner.value = "Syncing live balances, deposits, and trade cost basis from Kraken..."
        }
        if (_krakenLiveMode.value) {
            krakenClient.ensurePrivateWalletStream(viewModelScope)
        }
        performKrakenLiveSyncNow(showPopup = showPopup, forceFullAudit = showPopup)
    }
}

internal suspend fun TradingViewModel.performKrakenLiveSyncNow(
    showPopup: Boolean,
    forceFullAudit: Boolean
) {
    try {
        lastSilentKrakenSyncMs = System.currentTimeMillis()
        krakenClient.setValuationContext(
            spotPricesUsd = _quotesMap.value.mapValues { it.value.priceUsd },
            fxRates = _fxRates.value
        )
        if (forceFullAudit) {
            KrakenExchangeClient.invalidateAccountingCache()
        }
        val snapshot = AutoTradeCoordinator.tradeMutex.withLock {
            val fetched = krakenClient.fetchLiveBalances()
            applyKrakenSnapshotToWalletState(fetched, persistToFirestore = true)
            fetched
        }
        val report = snapshot.accountingReport
        val lockedNote = if (snapshot.lockedAssetCount > 0) {
            "\n\nEarn/Order Holds: ${snapshot.lockedAssetCount} non-spot/hold item(s) (\$${"%,.2f".format(snapshot.lockedNonSpotUsd)} included in Total Equity, kept separate from market order cash)."
        } else {
            ""
        }
        val accountingNote = if (report != null) {
            if (report.hasVerifiedBasis) {
                val pnlStr = FormatUtils.formatSignedCurrency(report.trueNetPnlUsd, SupportedCurrency.USD, emptyMap())
                "\n\nTrue Kraken P&L: $pnlStr (${"%+.2f".format(report.trueNetPnlPct)}%) • Net Deposits: \$${"%,.2f".format(report.startingCapitalUsd)} • Fees Paid: \$${"%.2f".format(report.totalFeesUsd)}"
            } else {
                "\n\nNote: ${report.statusNote}"
            }
        } else {
            ""
        }
        val poolSuffix = if (snapshot.pooledCryptoDollarUsd > 0.0) {
            " + Crypto USD (USDC/USDT): \$${"%,.2f".format(snapshot.pooledCryptoDollarUsd)} = \$${"%,.2f".format(snapshot.totalTradableDollarCashUsd)} Tradable"
        } else {
            ""
        }
        val msg = "Synced Kraken live balances (Free USD: \$${"%,.2f".format(snapshot.usdFree)}$poolSuffix, ${snapshot.assetBalances.size} spot assets)."
        if (showPopup) {
            _statusBanner.value = msg
            showNoticePopup(
                title = "Kraken Balance & P&L Sync Complete",
                categoryTag = "KRAKEN SYNC",
                body = "$msg$accountingNote$lockedNote",
                accentType = if ((report?.trueNetPnlUsd ?: 0.0) < 0.0) "WARNING" else "SUCCESS"
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG_BROKER_SYNC, "Kraken balance sync failed", e)
        if (showPopup) {
            val krakenErr = e as? KrakenApiException
            val title = krakenErr?.title ?: "Kraken Balance Sync Critical Error"
            val msg = krakenErr?.detail ?: "Kraken sync error: ${e.localizedMessage ?: "Check API key permissions"}"
            val endpoint = krakenErr?.endpoint ?: "/0/private/Balance"
            _statusBanner.value = msg
            reportCriticalApiError(
                provider = "KRAKEN EXCHANGE API",
                title = title,
                detailMessage = msg,
                endpointOrSymbol = endpoint
            )
        }
    }
}

internal fun TradingViewModel.toggleAlpacaLiveEndpointImpl() {
    AlpacaBrokerClient.syncFromPreferences(appContext)
    val next = !_alpacaLiveEndpointEnabled.value
    if (next && !AlpacaBrokerClient.isCredentialsConfigured()) {
        val msg = "Enter your Alpaca API Key and Secret in the System / API Keys section (or configure AI Studio Secrets) before switching Alpaca to Live Brokerage."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Alpaca Keys Required",
            categoryTag = "ALPACA BROKERAGE",
            body = msg,
            accentType = "WARNING",
            bypassFilter = true
        )
        return
    }
    AlpacaBrokerClient.setLiveEndpointEnabled(appContext, next)
    _alpacaLiveEndpointEnabled.value = next
    _statusBanner.value = if (next) {
        "Alpaca Endpoint switched to LIVE BROKERAGE (api.alpaca.markets) for live-licensed stock trades."
    } else {
        "Alpaca Endpoint switched to PAPER BROKERAGE (paper-api.alpaca.markets)."
    }
    if (AlpacaBrokerClient.isCredentialsConfigured()) {
        syncAlpacaBalances(showPopup = false)
    }
}

internal fun TradingViewModel.syncAlpacaBalancesImpl(showPopup: Boolean = true) {
    AlpacaBrokerClient.syncFromPreferences(appContext)
    if (!AlpacaBrokerClient.isCredentialsConfigured()) {
        if (showPopup) {
            val msg = "Enter your Alpaca API Key and Secret in the System / API Keys panel (or AI Studio Secrets) before syncing Alpaca Brokerage."
            _statusBanner.value = msg
            showNoticePopup(
                title = "Alpaca Keys Not Configured",
                categoryTag = "ALPACA BROKERAGE",
                body = msg,
                accentType = "WARNING",
                bypassFilter = true
            )
        }
        return
    }
    val isLive = _alpacaLiveEndpointEnabled.value
    viewModelScope.launch {
        if (showPopup) {
            _statusBanner.value = "Syncing & reconciling ${if (isLive) "Live" else "Paper"} US stock orders & positions from Alpaca..."
        }
        reconcileAlpacaPortfolioAndOrders(showPopup = showPopup)
    }
}

internal suspend fun TradingViewModel.reconcileAlpacaPortfolioAndOrdersImpl(showPopup: Boolean = false) {
    if (!firestoreRepo.isSessionCurrent()) return
    AlpacaBrokerClient.syncFromPreferences(appContext)
    if (!AlpacaBrokerClient.isCredentialsConfigured()) return
    val isLive = _alpacaLiveEndpointEnabled.value
    val activeUid = firestoreRepo.boundUid
    try {
        lastSilentAlpacaSyncMs = System.currentTimeMillis()
        val clock = alpacaClient.fetchClock(isLive)
        val report = AutoTradeCoordinator.tradeMutex.withLock {
            val knownTxIds = tradesState.value
                .mapNotNull { it.exchangeTxId.takeIf { id -> id.isNotBlank() } }
                .toSet() + AlpacaBrokerClient.getReconciledOrderIds(appContext, activeUid)
            val rec = alpacaClient.reconcileAccountPositionsAndOrders(
                knownRecordedTxIds = knownTxIds,
                isLiveEndpoint = isLive
            )
            val curAccount = currentAccount()
            var workingAcc = curAccount
            var reconciledPosChanges = 0

            for (ord in rec.newlyFilledOrders) {
                val fillQty = ord.filledQty
                val fillPx = ord.filledAvgPriceUsd
                if (fillQty <= 0.0 || fillPx <= 0.0) {
                    AlpacaBrokerClient.markReconciledOrderId(appContext, activeUid, ord.txKey)
                    continue
                }
                val sym = ord.symbol
                val asset = MarketCatalog.findAsset(sym)
                firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                val existingPos = currentPosition(sym)
                val stamp = TimeFmt.dateTime()
                val recMode = if (rec.isLiveEndpoint) "KRAKEN_LIVE" else "PAPER"

                if (ord.side == "buy") {
                    val allocUsd = fillQty * fillPx
                    val (debitedAcc, accUpdates) = BotAccountLedger.applyBuyDebit(
                        account = workingAcc,
                        source = BotFundingSource.EXPERT_BOT,
                        totalDebitUsd = allocUsd,
                        isStockPurchase = true
                    )
                    workingAcc = debitedAcc
                    latestAccountSnapshot = workingAcc
                    firestoreRepo.updateAccountFields(accUpdates)

                    val prevQty = existingPos?.quantity ?: 0.0
                    val prevEntry = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: fillPx
                    val newQty = prevQty + fillQty
                    val newEntry = ((prevQty * prevEntry) + allocUsd) / newQty
                    val effTrail = when {
                        (existingPos?.customTrailingStopPct ?: 0.0) > 0.0 -> existingPos!!.customTrailingStopPct
                        workingAcc.trailingStopEnabled -> workingAcc.trailingStopPct
                        else -> 0.0
                    }
                    val trailArmed = effTrail > 0.0
                    val newHwm = if (trailArmed) max(existingPos?.trailingHwmUsd ?: 0.0, fillPx) else 0.0
                    val newTrigger = if (trailArmed) newHwm * (1.0 - effTrail / 100.0) else 0.0

                    latestPositionsSnapshot[sym] = (existingPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = newQty,
                        entryPriceUsd = newEntry,
                        trailingArmed = trailArmed,
                        trailingPct = effTrail,
                        trailingHwmUsd = newHwm,
                        trailingTriggerUsd = newTrigger
                    )
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "quantity" to newQty,
                            "entryPriceUsd" to newEntry,
                            "trailingArmed" to trailArmed,
                            "trailingPct" to effTrail,
                            "trailingHwmUsd" to newHwm,
                            "trailingTriggerUsd" to newTrigger
                        )
                    )
                    firestoreRepo.recordTrade(
                        symbol = sym,
                        action = "BUY",
                        orderType = ord.orderType.uppercase(Locale.US),
                        priceUsd = fillPx,
                        quantity = fillQty,
                        valueUsd = allocUsd,
                        feeUsd = 0.0,
                        realizedPnlUsd = 0.0,
                        trailPct = effTrail,
                        confidence = 0.0,
                        reason = "[ALPACA RECONCILED] ${rec.endpointLabel} working BUY fill",
                        timeLabel = stamp,
                        mode = recMode,
                        executionVenue = "ALPACA",
                        exchangeTxId = ord.txKey
                    )
                } else if (ord.side == "sell") {
                    val proceedsUsd = fillQty * fillPx
                    val entryBasis = existingPos?.entryPriceUsd?.takeIf { it > 0.0 } ?: fillPx
                    val realizedPnl = (fillPx - entryBasis) * fillQty
                    val (creditedAcc, accUpdates) = BotAccountLedger.applySellCredit(
                        account = workingAcc,
                        source = BotFundingSource.EXPERT_BOT,
                        symbol = sym,
                        tradableProceedsUsd = proceedsUsd,
                        realizedPnlUsd = realizedPnl,
                        vaultDivertUsd = 0.0
                    )
                    workingAcc = creditedAcc
                    latestAccountSnapshot = workingAcc
                    firestoreRepo.updateAccountFields(accUpdates)

                    val remQty = max(0.0, (existingPos?.quantity ?: fillQty) - fillQty)
                    val cleanQty = if (remQty * fillPx < 0.01) 0.0 else remQty
                    latestPositionsSnapshot[sym] = (existingPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = cleanQty,
                        entryPriceUsd = if (cleanQty > 0.0) entryBasis else 0.0,
                        trailingArmed = if (cleanQty > 0.0) existingPos?.trailingArmed ?: false else false
                    )
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "quantity" to cleanQty,
                            "entryPriceUsd" to if (cleanQty > 0.0) entryBasis else 0.0,
                            "trailingArmed" to (cleanQty > 0.0 && (existingPos?.trailingArmed == true))
                        )
                    )
                    firestoreRepo.recordTrade(
                        symbol = sym,
                        action = "SELL",
                        orderType = ord.orderType.uppercase(Locale.US),
                        priceUsd = fillPx,
                        quantity = fillQty,
                        valueUsd = proceedsUsd,
                        feeUsd = 0.0,
                        realizedPnlUsd = realizedPnl,
                        trailPct = 0.0,
                        confidence = 0.0,
                        reason = "[ALPACA RECONCILED] ${rec.endpointLabel} working SELL fill",
                        timeLabel = stamp,
                        mode = recMode,
                        executionVenue = "ALPACA",
                        exchangeTxId = ord.txKey
                    )
                }
                firestoreRepo.logAuditEvent(
                    eventType = "BROKER_RECONCILED",
                    actor = "ALPACA_RECONCILER",
                    symbol = sym,
                    summary = "${rec.endpointLabel} reconciled ${ord.side.uppercase(Locale.US)} ${FormatUtils.formatUnits(fillQty)} $sym @ ${FormatUtils.formatPriceUsd(fillPx)}",
                    detail = "Order ${ord.orderId} synced cleanly from Alpaca /v2/orders.",
                    timeLabel = stamp,
                    executedPriceUsd = fillPx,
                    exchangeTxId = ord.txKey
                )
                AlpacaBrokerClient.markReconciledOrderId(appContext, activeUid, ord.txKey)
            }

            for ((sym, brokerQty) in rec.syncedPositionMap) {
                if (brokerQty <= 0.0) continue
                val curPos = currentPosition(sym)
                val brokerEntry = rec.syncedPositionAvgEntryMap[sym] ?: curPos?.entryPriceUsd ?: MarketCatalog.getBaselinePrice(sym)
                val qtyDrift = curPos == null || abs(curPos.quantity - brokerQty) > 0.0005
                val entryDrift = curPos != null && brokerEntry > 0.0 && abs(curPos.entryPriceUsd - brokerEntry) > 0.01
                if (qtyDrift || entryDrift) {
                    val asset = MarketCatalog.findAsset(sym)
                    firestoreRepo.upsertPositionIfAbsent(sym, asset.name, asset.category)
                    latestPositionsSnapshot[sym] = (curPos ?: PortfolioPosition(sym, asset.name, asset.category)).copy(
                        quantity = brokerQty,
                        entryPriceUsd = brokerEntry
                    )
                    firestoreRepo.updatePositionFields(
                        sym,
                        mapOf(
                            "quantity" to brokerQty,
                            "entryPriceUsd" to brokerEntry
                        )
                    )
                    reconciledPosChanges++
                }
            }

            val endpointPrefix = "${rec.endpointLabel}:"
            for (pos in currentPositionsList()) {
                if (pos.quantity <= 0.0 || MarketCatalog.isCryptoSymbol(pos.symbol)) continue
                if (pos.symbol in rec.syncedPositionMap) continue
                val trackedByThisEndpoint = tradesState.value.any { tr ->
                    MarketCatalog.cleanSymbol(tr.symbol) == pos.symbol &&
                        tr.exchangeTxId.startsWith(endpointPrefix)
                }
                if (trackedByThisEndpoint) {
                    latestPositionsSnapshot[pos.symbol] = pos.copy(quantity = 0.0, trailingArmed = false)
                    firestoreRepo.updatePositionFields(
                        pos.symbol,
                        mapOf("quantity" to 0.0, "trailingArmed" to false)
                    )
                    reconciledPosChanges++
                }
            }

            rec.copy(reconciledPositionsCount = max(rec.reconciledPositionsCount, reconciledPosChanges))
        }

        val envShort = if (report.isLiveEndpoint) "LIVE" else "PAPER"
        _lastAlpacaSyncLabel.value = "${report.syncedAtLabel} • $envShort (\$${"%,.2f".format(Locale.US, report.buyingPowerUsd)} BP • ${report.newlyFilledOrders.size} new)"
        val msg = "Reconciled Alpaca $envShort: Equity \$${"%,.2f".format(Locale.US, report.equityUsd)}, Buying Power \$${"%,.2f".format(Locale.US, report.buyingPowerUsd)}, ${report.syncedPositionMap.size} stock/ETF positions, ${report.newlyFilledOrders.size} new fills synced, ${report.workingOrderCount} working (Market ${if (clock.isOpen) "OPEN" else "CLOSED"})."
        if (showPopup) {
            _statusBanner.value = msg
            showNoticePopup(
                title = "Alpaca Reconciliation Complete",
                categoryTag = report.endpointLabel,
                body = msg,
                accentType = "SUCCESS"
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG_BROKER_SYNC, "Alpaca reconciliation failed", e)
        if (showPopup) {
            val alpacaErr = e as? AlpacaApiException
            val title = alpacaErr?.title ?: "Alpaca Reconciliation Error"
            val msg = alpacaErr?.detail ?: "Alpaca sync failed: ${e.localizedMessage ?: "Check AI Studio Secrets"}"
            val endpoint = alpacaErr?.endpoint ?: "/v2/account"
            _statusBanner.value = msg
            reportCriticalApiError(
                provider = "ALPACA BROKERAGE API",
                title = title,
                detailMessage = msg,
                endpointOrSymbol = endpoint
            )
        }
    }
}

internal fun TradingViewModel.refreshAllMarketQuotesImpl(logEquity: Boolean = false) {
    if (!firestoreRepo.isSessionCurrent()) return
    if (!isRefreshingMarketAtomic.compareAndSet(false, true)) return
    val myGeneration = refreshGenerationCounter.incrementAndGet()
    _isRefreshingMarket.value = true
    viewModelScope.launch {
        try {
            val trackedSymbols = positionsState.value.map { it.symbol }
            val limitOrderSymbols = limitOrdersState.value
                .filter { it.status == "ACTIVE" }
                .map { it.symbol }
            val activePortfolioSymbols = InvestorPortfoliosCatalog
                .findProfile(_activeInvestorId.value)
                .holdings
                .map { it.symbol }
            val krakenDefaults = MarketCatalog.KRAKEN_CRYPTO_CATALOG.take(8).map { it.symbol }
            val cryptoRadar = _cryptoBotConfig.value.selectedPairs.toList()
            val stockDefaults = MarketCatalog.STOCKS_AND_ETFS.take(8).map { it.symbol }
            val allSymbols = (trackedSymbols + limitOrderSymbols + activePortfolioSymbols + cryptoRadar + krakenDefaults + stockDefaults).distinct()

            val wsCryptoTargets = allSymbols.filter { MarketCatalog.isCryptoSymbol(it) }.distinct()
            if (wsCryptoTargets.isNotEmpty()) {
                krakenClient.ensurePublicTickerStream(wsCryptoTargets, viewModelScope)
            }

            val updatedMap = _quotesMap.value.toMutableMap()
            val wsSnapMap = KrakenExchangeClient.wsTickerSnapshotsFlow.value
            var failedSymbols = 0
            for (sym in allSymbols) {
                val summary = try {
                    marketRepo.fetchQuoteAndCharts(sym)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failedSymbols += 1
                    null
                } ?: continue

                val wsSnap = wsSnapMap[sym]
                updatedMap[sym] = if (SyncDiagnostics.isProviderQuote(summary) &&
                    wsSnap != null && wsSnap.lastPriceUsd > 0.0 && wsSnap.volume24h > 0.0
                ) {
                    summary.copy(
                        bidPriceUsd = wsSnap.bidPriceUsd.takeIf { it > 0.0 } ?: summary.bidPriceUsd,
                        askPriceUsd = wsSnap.askPriceUsd.takeIf { it > 0.0 } ?: summary.askPriceUsd,
                        spreadPct = wsSnap.spreadPct.takeIf { it > 0.0 } ?: summary.spreadPct,
                        volume24h = max(summary.volume24h, wsSnap.volume24h),
                        vwap24hUsd = wsSnap.vwap24hUsd.takeIf { it > 0.0 } ?: summary.vwap24hUsd
                    )
                } else {
                    summary
                }
            }
            if (!firestoreRepo.isSessionCurrent() || refreshGenerationCounter.get() != myGeneration) {
                return@launch
            }

            val incomplete = failedSymbols > 0 || allSymbols.any { sym -> !SyncDiagnostics.isProviderQuote(updatedMap[sym]) }
            _marketRefreshIncomplete.value = incomplete
            _quotesMap.value = updatedMap
            _last5mSyncEpochSec.value = System.currentTimeMillis() / 1000L
            _last1mSyncLabel.value = if (incomplete) {
                "Partial / Simulated (${TimeFmt.time()})"
            } else {
                TimeFmt.time()
            }
            _next1mRefreshSec.value = 30

            val nowSyncMs = System.currentTimeMillis()
            if (_krakenLiveMode.value &&
                KrakenExchangeClient.isCredentialsConfigured() &&
                !AutoTradeCoordinator.tradeMutex.isLocked &&
                nowSyncMs - lastSilentKrakenSyncMs >= 20_000L
            ) {
                syncKrakenLiveBalances(showPopup = false)
            }
            if (AlpacaBrokerClient.isCredentialsConfigured() &&
                (_alpacaPaperRoutingEnabled.value || _alpacaLiveEndpointEnabled.value) &&
                !AutoTradeCoordinator.tradeMutex.isLocked &&
                nowSyncMs - lastSilentAlpacaSyncMs >= 45_000L
            ) {
                reconcileAlpacaPortfolioAndOrders(showPopup = false)
            }

            evaluateLimitOrders(updatedMap)
            evaluateTrailingStopsAndExits(updatedMap)
            evaluatePriceAndRsiAlerts(updatedMap)

            val account = accountState.value
            val equityUsd = totalEquityInUsd(account, positionsState.value, updatedMap)
            val holdingsUsd = totalHoldingsInUsd(positionsState.value, updatedMap)
            val cashUsd = totalCashInUsd(account)

            try {
                marketRepo.refreshPrometheusMultiResourceIntelligence(updatedMap, _newsFeed.value)
            } catch (_: Exception) {
            }

            val updatedDlMap = _dlTelemetryMap.value.toMutableMap()
            for ((sym, quote) in updatedMap) {
                if (!SyncDiagnostics.isProviderQuote(quote)) continue
                val pos = positionsState.value.firstOrNull { it.symbol == sym }
                updatedDlMap[sym] = DeepLearningTradingAgent.runOnlineTrainingAndInference(
                    quote = quote,
                    position = pos,
                    account = account,
                    totalEquityUsd = equityUsd,
                    availableCashUsd = account.cashUsd,
                    growthHorizon = _deskGrowthHorizon.value
                )
            }
            _dlTelemetryMap.value = updatedDlMap

            val activeProfile = InvestorPortfoliosCatalog.findProfile(_activeInvestorId.value)
            val expertPoolUsd = BotAccountLedger.computeFundingAvailability(account, BotFundingSource.EXPERT_BOT).activePoolUsd
            _profitBotReport.value = ProfitFirstDlBotEngine.generateProfitMaximizationPlan(
                profile = activeProfile,
                allowCrossMarketAlpha = _profitBotUnconstrained.value,
                quotesMap = updatedMap,
                positions = positionsState.value,
                account = account,
                totalEquityUsd = equityUsd,
                availableCashUsd = expertPoolUsd,
                aggression = _profitBotAggression.value,
                botMode = _profitBotMode.value,
                growthHorizon = _expertGrowthHorizon.value,
                trades = tradesState.value
            )

            _cryptoSignals.value = CryptoFastBotEngine.evaluatePairs(
                config = _cryptoBotConfig.value,
                quotesMap = updatedMap,
                positions = positionsState.value,
                account = account,
                totalEquityUsd = equityUsd,
                growthHorizon = _cryptoGrowthHorizon.value,
                trades = tradesState.value
            )

            refreshAiBotWatchlist()
            refreshTradeDiscoverySetups()

            checkDailyBaselineAndLossGuardrail(account, equityUsd)
            if (hasLoadedCloudAccount && equityUsd > 0.0) {
                evaluateTrailingDrawdownBreaker(currentAccount(), equityUsd)
            }

            if (logEquity && positionsState.value.isNotEmpty() && SyncDiagnostics.hasAnyProviderQuote(updatedMap)) {
                val stamp = TimeFmt.time()
                firestoreRepo.logEquityPoint(
                    equityUsd = equityUsd,
                    cashUsd = cashUsd,
                    holdingsUsd = holdingsUsd,
                    timeLabel = stamp
                )
            }
            if (account.lastDailySnapshotDate != TimeFmt.date() && positionsState.value.isNotEmpty() && SyncDiagnostics.hasAnyProviderQuote(updatedMap)) {
                captureDailyEquitySnapshotInternal(
                    account = account,
                    cashUsd = cashUsd,
                    holdingsUsd = holdingsUsd,
                    quotes = updatedMap,
                    force = false
                )
            }

            if (SyncDiagnostics.hasAnyProviderQuote(updatedMap) &&
                DeepLearningAnalyticsExportManager.isTwentyFourHourSnapshotDue(
                    context = appContext,
                    uid = firestoreRepo.boundUid
                )
            ) {
                try {
                    DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                        context = appContext,
                        account = account,
                        positions = positionsState.value,
                        quotesMap = updatedMap,
                        trades = tradesState.value,
                        equityHistory = equityHistoryState.value,
                        dlTelemetryMap = _dlTelemetryMap.value,
                        growthHorizon = _deskGrowthHorizon.value,
                        triggerSource = "AUTO_24H",
                        explicitUid = firestoreRepo.boundUid
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }

            if (!_isAiBusy.value) {
                val activeTrails = positionsState.value.count { it.trailingArmed && it.quantity > 0.0 }
                val modeTag = if (_krakenLiveMode.value) "KRAKEN LIVE" else "KRAKEN + EQUITY PAPER"
                val botTag = if (_profitBotEnabled.value) " • PROFIT BOT ON" else ""
                val feedWarn = if (incomplete) " • FEED PARTIAL/SIMULATED" else ""
                _statusBanner.value =
                    "$modeTag$botTag • ${positionsState.value.size} tracked • $activeTrails trailing stops armed$feedWarn"
            }

            if (!account.killSwitchActive && !_isAiBusy.value && !AutoTradeCoordinator.tradeMutex.isLocked && hasLoadedCloudAccount) {
                val nowMs = System.currentTimeMillis()
                if (nowMs - AutoTradeCoordinator.lastAutoCycleEpochMs >= 30_000L) {
                    AutoTradeCoordinator.lastAutoCycleEpochMs = nowMs
                    if (_profitBotEnabled.value) {
                        runProfitFirstBotCycle(_activeInvestorId.value, executeTrades = true, fromBackgroundTimer = true)
                    } else if (account.autoTradeEnabled) {
                        runPortfolioAiCycle(executeTrades = true, fromBackgroundTimer = true)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG_BROKER_SYNC, "Market refresh error", e)
            _marketRefreshIncomplete.value = true
            _statusBanner.value = "Market sync note: ${e.localizedMessage ?: "Retry shortly"}"
        } finally {
            isRefreshingMarketAtomic.set(false)
            _isRefreshingMarket.value = false
        }
    }
}

internal suspend fun TradingViewModel.checkDailyBaselineAndLossGuardrailImpl(account: UserAccount, currentEquityUsd: Double) {
    val today = TimeFmt.date()
    if (account.dailyDate != today) {
        firestoreRepo.updateAccountFields(
            mapOf(
                "dailyDate" to today,
                "dailyStartEquityUsd" to currentEquityUsd
            )
        )
        return
    }
    val lossUsd = max(0.0, account.dailyStartEquityUsd - currentEquityUsd)
    if (account.autoTradeEnabled && lossUsd >= account.dailyLossLimit) {
        firestoreRepo.updateAccountFields(mapOf("autoTradeEnabled" to false))
        val msg = "DAILY LOSS LIMIT REACHED (-\$${"%.2f".format(lossUsd)}): Auto-trading paused."
        _statusBanner.value = msg
        showNoticePopup(
            title = "Daily Loss Guardrail Triggered",
            categoryTag = "RISK GUARD",
            body = "$msg\n\nDaily Start Equity: \$${"%.2f".format(account.dailyStartEquityUsd)}\nCurrent Equity: \$${"%.2f".format(currentEquityUsd)}\nConfigured Daily Loss Limit: \$${"%.2f".format(account.dailyLossLimit)}",
            accentType = "WARNING"
        )
        if (account.pushAlertsEnabled && notificationPrefs.value.androidPushRiskGuards) {
            AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Risk Guard", msg)
        }
    }
}

internal suspend fun TradingViewModel.evaluateTrailingDrawdownBreakerImpl(account: UserAccount, currentEquityUsd: Double) {
    val currentState = DrawdownCircuitBreakerPreferences.load(appContext, firestoreRepo.boundUid)
    val outcome = DrawdownCircuitBreaker.evaluateEquity(
        current = currentState,
        equityUsd = currentEquityUsd,
        nowEpochMs = System.currentTimeMillis(),
        nowLabel = TimeFmt.dateTime()
    )
    val saved = DrawdownCircuitBreakerPreferences.save(appContext, firestoreRepo.boundUid, outcome.state)
    _drawdownBreakerState.value = saved

    if (outcome.newlyTripped) {
        firestoreRepo.updateAccountFields(
            mapOf(
                "autoTradeEnabled" to false,
                "killSwitchActive" to true
            )
        )
        ProfitFirstBotPreferences.setBotEnabled(appContext, false, firestoreRepo.boundUid)
        _profitBotEnabled.value = false
        evolvePrometheusPersonalityAfterActivity(breakerTripped = true)

        firestoreRepo.logAuditEvent(
            eventType = "KILL_SWITCH",
            actor = "PHONE_DESK",
            symbol = "PORTFOLIO",
            summary = "DRAWDOWN CIRCUIT BREAKER TRIPPED (-${"%.2f".format(Locale.US, saved.drawdownPct)}%)",
            detail = saved.tripReason,
            timeLabel = TimeFmt.dateTime()
        )
        val msg = "DRAWDOWN CIRCUIT BREAKER TRIPPED (-${"%.2f".format(Locale.US, saved.drawdownPct)}% from \$${"%.2f".format(Locale.US, saved.peakEquityUsd)} HWM): All buys & bots halted."
        _statusBanner.value = msg
        val popup = SystemNoticePopup(
            title = "Drawdown Circuit Breaker Tripped",
            categoryTag = "DRAWDOWN CIRCUIT BREAKER",
            body = "${saved.tripReason}\n\nHigh-Water Mark: \$${"%.2f".format(Locale.US, saved.peakEquityUsd)}\nCurrent Equity: \$${"%.2f".format(Locale.US, saved.currentEquityUsd)}\n\nAutonomous bots and new buy orders have been frozen. Tap 'TURN BACK ON NOW' or 'RESET & REARM' in 24/7 & Risk when ready to set a new HWM.",
            accentType = "WARNING"
        )
        showNoticePopup(
            title = popup.title,
            categoryTag = popup.categoryTag,
            body = popup.body,
            accentType = popup.accentType,
            bypassFilter = true
        )
        showActionToast(
            title = "Drawdown Breaker Tripped (-${"%.1f".format(Locale.US, saved.drawdownPct)}%)",
            message = "Bots halted to protect capital. Tap to inspect or rearm.",
            accentType = "WARNING",
            linkedPopup = popup
        )
        if (account.pushAlertsEnabled && notificationPrefs.value.androidPushRiskGuards) {
            AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Drawdown Breaker", msg)
        }
    }
}

internal suspend fun TradingViewModel.evaluateTrailingStopsAndExitsImpl(quotes: Map<String, MarketQuoteSummary>) {
    if (!firestoreRepo.isSessionCurrent()) return
    val account = accountState.value
    if (account.killSwitchActive) return

    for (pos in positionsState.value) {
        if (pos.quantity <= 0.0) continue
        val quote = quotes[pos.symbol] ?: continue
        if (!SyncDiagnostics.isProviderQuote(quote)) continue
        val curPrice = quote.priceUsd

        var activePos = pos
        if (pos.trailingArmed && pos.trailingPct > 0.0) {
            val adaptiveDecision = PrometheusDisciplinedAllocator.evaluateAdaptiveTrailingStop(
                pos = pos,
                currentPriceUsd = curPrice,
                quote = quote,
                account = account
            )
            if (adaptiveDecision.didUpdateFields) {
                activePos = pos.copy(
                    trailingPct = adaptiveDecision.effectiveTrailPct,
                    trailingHwmUsd = adaptiveDecision.newHwmUsd,
                    trailingTriggerUsd = adaptiveDecision.newTriggerUsd
                )
                latestPositionsSnapshot[pos.symbol] = activePos
                firestoreRepo.updatePositionFields(
                    pos.symbol,
                    mapOf(
                        "trailingPct" to adaptiveDecision.effectiveTrailPct,
                        "trailingHwmUsd" to adaptiveDecision.newHwmUsd,
                        "trailingTriggerUsd" to adaptiveDecision.newTriggerUsd
                    )
                )
            }

            if (adaptiveDecision.shouldTriggerSell) {
                executeSellOrderInternal(
                    symbol = pos.symbol,
                    priceUsd = curPrice,
                    sellAll = true,
                    orderType = "TRAILING_STOP",
                    confidence = pos.aiConfidence,
                    reason = adaptiveDecision.reason
                )
                continue
            }
        }

        if (pos.entryPriceUsd <= 0.0) continue
        val pnlPct = ((curPrice - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0
        val uidNow = firestoreRepo.boundUid
        val trancheTaken = PrometheusTranchePreferences.isTrancheTakenForEntry(
            appContext,
            uidNow,
            pos.symbol,
            pos.entryPriceUsd
        ) || PrometheusDisciplinedAllocator.hasTakenStagedTrancheInTrades(pos.symbol, tradesState.value)
        val isLiveTrancheSymbol = (_krakenLiveMode.value || account.masterLiveRealMoney || account.cryptoBotLiveRealMoney) &&
            MarketCatalog.isCryptoSymbol(pos.symbol)
        val livePairSpec = _krakenPairSpecs.value[pos.symbol]
        val trancheDecision = PrometheusDisciplinedAllocator.evaluateStagedProfitTranche(
            pos = activePos,
            currentPriceUsd = curPrice,
            account = account,
            trancheAlreadyTaken = trancheTaken,
            isLiveExchangeOrder = isLiveTrancheSymbol,
            krakenOrderMinUnits = livePairSpec?.orderMin ?: 0.0,
            krakenCostMinUsd = livePairSpec?.costMin ?: 0.0
        )
        if (trancheDecision.shouldExecuteTrancheSell) {
            val trancheSold = executeSellOrderInternal(
                symbol = pos.symbol,
                priceUsd = curPrice,
                customUnits = trancheDecision.sellUnits,
                sellAll = false,
                orderType = "TAKE_PROFIT",
                confidence = pos.aiConfidence,
                reason = trancheDecision.reason
            )
            if (trancheSold) {
                PrometheusTranchePreferences.markTrancheTaken(appContext, uidNow, pos.symbol, pos.entryPriceUsd)
                val remainingRunner = currentPosition(pos.symbol)
                if (remainingRunner != null && remainingRunner.quantity > 0.0) {
                    val updatedRunner = remainingRunner.copy(
                        trailingArmed = true,
                        trailingPct = trancheDecision.recommendedRunnerTrailPct,
                        trailingHwmUsd = trancheDecision.recommendedRunnerHwmUsd,
                        trailingTriggerUsd = trancheDecision.recommendedRunnerTriggerUsd
                    )
                    latestPositionsSnapshot[pos.symbol] = updatedRunner
                    firestoreRepo.updatePositionFields(
                        pos.symbol,
                        mapOf(
                            "trailingArmed" to true,
                            "trailingPct" to updatedRunner.trailingPct,
                            "trailingHwmUsd" to updatedRunner.trailingHwmUsd,
                            "trailingTriggerUsd" to updatedRunner.trailingTriggerUsd
                        )
                    )
                }
                continue
            }
        } else if (trancheDecision.armRunnerStopOnly) {
            PrometheusTranchePreferences.markTrancheTaken(appContext, uidNow, pos.symbol, pos.entryPriceUsd)
            val updatedRunner = activePos.copy(
                trailingArmed = true,
                trailingPct = trancheDecision.recommendedRunnerTrailPct,
                trailingHwmUsd = trancheDecision.recommendedRunnerHwmUsd,
                trailingTriggerUsd = trancheDecision.recommendedRunnerTriggerUsd
            )
            latestPositionsSnapshot[pos.symbol] = updatedRunner
            firestoreRepo.updatePositionFields(
                pos.symbol,
                mapOf(
                    "trailingArmed" to true,
                    "trailingPct" to updatedRunner.trailingPct,
                    "trailingHwmUsd" to updatedRunner.trailingHwmUsd,
                    "trailingTriggerUsd" to updatedRunner.trailingTriggerUsd
                )
            )
        }

        val effTargetGainPct = when {
            pos.targetGainPct > 0.0 -> pos.targetGainPct
            account.autoSellEnabled && account.autoSellTargetPct > 0.0 -> account.autoSellTargetPct
            else -> 0.0
        }

        if (effTargetGainPct > 0.0 && pnlPct >= effTargetGainPct) {
            executeSellOrderInternal(
                symbol = pos.symbol,
                priceUsd = curPrice,
                sellAll = true,
                orderType = "TARGET_GAIN",
                confidence = pos.aiConfidence,
                reason = "Target Gain Sell Triggered (${"%+.2f".format(pnlPct)}% >= +${"%.2f".format(effTargetGainPct)}%)"
            )
            continue
        }

        if (!account.autoSellEnabled) continue
        val effStopPct = if (pos.customStopLossPct > 0.0) pos.customStopLossPct else account.stopLossPct

        if (pnlPct <= -abs(effStopPct)) {
            executeSellOrderInternal(
                symbol = pos.symbol,
                priceUsd = curPrice,
                sellAll = true,
                orderType = "STOP_LOSS",
                confidence = pos.aiConfidence,
                reason = "Auto-Sell Stop-Loss (${"%+.2f".format(pnlPct)}% <= -${"%.2f".format(effStopPct)}%)"
            )
        }
    }
}

internal suspend fun TradingViewModel.evaluatePriceAndRsiAlertsImpl(quotes: Map<String, MarketQuoteSummary>) {
    if (!firestoreRepo.isSessionCurrent()) return
    val account = accountState.value
    for (alert in alertsState.value) {
        if (!alert.active) continue
        val quote = quotes[alert.symbol] ?: continue
        if (!SyncDiagnostics.isProviderQuote(quote)) continue
        val price = quote.priceUsd
        val rsi = quote.rsi14 ?: 50.0

        val triggered = when (alert.conditionType) {
            "PRICE_ABOVE" -> price >= alert.threshold
            "PRICE_BELOW" -> price <= alert.threshold
            "RSI_ABOVE" -> rsi >= alert.threshold
            "RSI_BELOW" -> rsi <= alert.threshold
            else -> false
        }

        if (triggered) {
            val stamp = TimeFmt.time()
            firestoreRepo.updatePriceAlert(
                alert.id,
                mapOf(
                    "active" to false,
                    "triggeredCount" to (alert.triggeredCount + 1),
                    "lastTriggeredLabel" to stamp
                )
            )
            val msg = "${alert.symbol} crossed ${alert.conditionType.replace('_', ' ')} ${alert.threshold} (Now ${FormatUtils.formatPriceUsd(price)}, RSI ${"%.1f".format(rsi)})"
            _statusBanner.value = "ALERT FIRED: $msg"
            showNoticePopup(
                title = "Price / RSI Alert Triggered (${alert.symbol})",
                categoryTag = "PRICE ALERT",
                body = "$msg\n\nNote: ${alert.note.ifBlank { "None" }}\nTriggered at: $stamp",
                accentType = "WARNING",
                symbol = alert.symbol
            )
            if (account.pushAlertsEnabled && notificationPrefs.value.androidPushPriceAlerts) {
                AlertNotificationHelper.sendNotification(appContext, "AverageJoeTrading Alert: ${alert.symbol}", msg)
            }
        }
    }
}

internal suspend fun TradingViewModel.captureDailyEquitySnapshotInternalImpl(
    account: UserAccount,
    cashUsd: Double,
    holdingsUsd: Double,
    quotes: Map<String, MarketQuoteSummary>,
    force: Boolean
) {
    val today = TimeFmt.date()
    if (!force && account.lastDailySnapshotDate == today) return

    val equityUsd = cashUsd + holdingsUsd
    val nowMs = System.currentTimeMillis()
    val eodSummary = SlippageAndAuditTracker.computeTaxAndEodSummary(
        positions = positionsState.value,
        quotesMap = quotes,
        trades = tradesState.value,
        equityHistory = equityHistoryState.value
    )
    firestoreRepo.logEquityPoint(
        equityUsd = equityUsd,
        cashUsd = cashUsd,
        holdingsUsd = holdingsUsd,
        timeLabel = "EOD $today (PHONE)"
    )
    firestoreRepo.updateAccountFields(
        mapOf(
            "lastDailySnapshotDate" to today,
            "lastDailySnapshotEpochMs" to nowMs,
            "lastDailySnapshotSource" to "PHONE_DESK",
            "lastRealizedGainsYtdUsd" to eodSummary.netRealizedPnlUsd
        )
    )
    latestAccountSnapshot = account.copy(
        lastDailySnapshotDate = today,
        lastDailySnapshotEpochMs = nowMs,
        lastDailySnapshotSource = "PHONE_DESK",
        lastRealizedGainsYtdUsd = eodSummary.netRealizedPnlUsd
    )
    val stamp = TimeFmt.dateTime()
    firestoreRepo.logAuditEvent(
        eventType = "DAILY_SNAPSHOT",
        actor = "PHONE_DESK",
        symbol = "EOD",
        summary = "EOD Equity $${"%.2f".format(equityUsd)} • Open P/L ${FormatUtils.formatSignedCurrency(eodSummary.unrealizedPnlUsd, SupportedCurrency.USD, emptyMap())}",
        detail = "Net Realized ${FormatUtils.formatSignedCurrency(eodSummary.netRealizedPnlUsd, SupportedCurrency.USD, emptyMap())} • ${eodSummary.openPositionCount} open positions",
        timeLabel = stamp
    )
    if (force) {
        val msg = "Captured Daily Equity ($today): $${"%.2f".format(equityUsd)}\nRealized P/L: ${FormatUtils.formatSignedCurrency(eodSummary.netRealizedPnlUsd, SupportedCurrency.USD, emptyMap())}\nUnrealized P/L: ${FormatUtils.formatSignedCurrency(eodSummary.unrealizedPnlUsd, SupportedCurrency.USD, emptyMap())}"
        _statusBanner.value = "Daily EOD equity & P&L snapshot saved ($today)."
        showNoticePopup("Daily Equity & P&L Snapshot", "EOD TELEMETRY", msg, accentType = "SUCCESS")
    }
}

internal suspend fun TradingViewModel.evaluateLimitOrdersImpl(quotes: Map<String, MarketQuoteSummary>) {
    if (!firestoreRepo.isSessionCurrent()) return
    val activeOrders = firestoreRepo.fetchActiveLimitOrdersOnceStrict().getOrElse { err ->
        Log.w(TAG_BROKER_SYNC, "Skipping limit evaluation due to strict cloud fetch error", err)
        return
    }
    evaluateSpecificLimitOrders(activeOrders, quotes)
}

internal suspend fun TradingViewModel.evaluateSpecificLimitOrdersImpl(
    orders: List<LimitOrder>,
    quotes: Map<String, MarketQuoteSummary>
) {
    if (!firestoreRepo.isSessionCurrent()) return
    val account = accountState.value
    if (account.killSwitchActive || orders.isEmpty()) return

    limitOrderMutex.withLock {
        for (order in orders) {
            if (!firestoreRepo.isSessionCurrent()) break
            if (order.status != "ACTIVE" || order.id.isBlank()) continue
            if (order.id in inFlightLimitOrderIds) continue
            val quote = quotes[order.symbol] ?: continue
            if (!SyncDiagnostics.isProviderQuote(quote)) continue
            val price = quote.priceUsd

            val triggered = when (order.triggerCondition) {
                "AT_OR_ABOVE" -> price >= order.targetPriceUsd
                "AT_OR_BELOW" -> price <= order.targetPriceUsd
                else -> false
            }
            if (!triggered) continue

            inFlightLimitOrderIds.add(order.id)
            try {
                val condText = if (order.triggerCondition == "AT_OR_ABOVE") ">=" else "<="
                val reasonText = "Target ${order.side} triggered ($condText ${FormatUtils.formatPriceUsd(order.targetPriceUsd)})"
                val filled = if (order.side == "BUY") {
                    val asset = MarketCatalog.findAsset(order.symbol)
                    firestoreRepo.upsertPositionIfAbsent(order.symbol, asset.name, asset.category)
                    executeBuyOrderInternal(
                        symbol = order.symbol,
                        priceUsd = price,
                        customUsdAmount = order.orderUsdAmount.takeIf { it > 0.0 },
                        customUnits = order.orderUnits.takeIf { it > 0.0 },
                        trailingStopPctOverride = order.trailingStopPct.takeIf { it > 0.0 },
                        confidence = 0.0,
                        reason = reasonText,
                        orderTypeOverride = "LIMIT_BUY"
                    )
                } else {
                    executeSellOrderInternal(
                        symbol = order.symbol,
                        priceUsd = price,
                        customUsdAmount = order.orderUsdAmount.takeIf { it > 0.0 },
                        customUnits = order.orderUnits.takeIf { it > 0.0 },
                        sellAll = order.sellAll,
                        orderType = "LIMIT_SELL",
                        confidence = 0.0,
                        reason = reasonText
                    )
                }
                if (filled) {
                    val stamp = TimeFmt.dateTime()
                    firestoreRepo.updateLimitOrder(
                        order.id,
                        mapOf(
                            "status" to "FILLED",
                            "executedPriceUsd" to price,
                            "executedTimeLabel" to stamp
                        )
                    )
                }
            } finally {
                inFlightLimitOrderIds.remove(order.id)
            }
        }
    }
}

internal fun TradingViewModel.runWorkerConfigCheckImpl(rawWorkerUrl: String, optionalBearerToken: String = "") {
    val cleanUrl = rawWorkerUrl.trim()
    WorkerConfigProbe.saveWorkerUrl(appContext, cleanUrl)
    _savedWorkerUrl.value = cleanUrl
    viewModelScope.launch {
        _workerConfigProbeState.value = WorkerConfigProbeUiState.Checking
        val result = WorkerConfigProbe.probeConfigEndpoint(
            rawBaseUrl = cleanUrl,
            bearerToken = optionalBearerToken
        )
        _workerConfigProbeState.value = result
        when (result) {
            is WorkerConfigProbeUiState.Success -> {
                _statusBanner.value = if (result.report.ok) {
                    "Cloud worker '${result.report.workerId}' passed all config & Kraken checks."
                } else {
                    "Cloud worker responded with warnings — inspect readiness flags in 24/7 & RISK."
                }
            }
            is WorkerConfigProbeUiState.Error -> {
                _statusBanner.value = result.message
            }
            else -> {}
        }
    }
}

internal fun TradingViewModel.runAllNetworkEndpointsTestImpl(
    rawWorkerUrl: String = _savedWorkerUrl.value,
    optionalBearerToken: String = ""
) {
    val cleanUrl = rawWorkerUrl.trim()
    if (cleanUrl.isNotBlank()) {
        WorkerConfigProbe.saveWorkerUrl(appContext, cleanUrl)
        _savedWorkerUrl.value = cleanUrl
    }
    viewModelScope.launch {
        _networkSweepState.value = NetworkSweepUiState.Running
        val summary = NetworkEndpointTester.runFullSweep(
            workerBaseUrl = cleanUrl,
            workerBearerToken = optionalBearerToken,
            krakenClient = krakenClient,
            isKrakenKeysConfigured = KrakenExchangeClient.isCredentialsConfigured(),
            alpacaClient = alpacaClient,
            isAlpacaKeysConfigured = AlpacaBrokerClient.isCredentialsConfigured(),
            isAlpacaLiveEndpoint = _alpacaLiveEndpointEnabled.value,
            firestoreConnectedCheck = {
                val acc = firestoreRepo.fetchAccountOnce()
                if (acc != null) {
                    true to "Live sync OK (mode=${acc.executionMode})"
                } else {
                    false to "Account doc unreachable or signed out"
                }
            }
        )
        _networkSweepState.value = NetworkSweepUiState.Complete(summary)
        _statusBanner.value = "Network Sweep: ${summary.passedCount}/${summary.totalCount} passed, ${summary.failedCount} failed, ${summary.skippedCount} skipped."
    }
}
