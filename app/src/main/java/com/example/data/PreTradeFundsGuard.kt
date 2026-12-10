package com.example.data

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class BuyVerificationResult(
    val approved: Boolean,
    val requestedNotionalUsd: Double,
    val approvedNotionalUsd: Double,
    val estimatedFeeUsd: Double,
    val totalDebitUsd: Double,
    val availableFundsUsd: Double,
    val wasAutoTrimmed: Boolean,
    val wasAutoBumpedToMin: Boolean = false,
    val appliedFloorUsd: Double = 0.0,
    val trimNote: String? = null,
    val rejectionReason: String? = null
)

data class SellVerificationResult(
    val approved: Boolean,
    val requestedUnits: Double,
    val approvedUnits: Double,
    val availableUnits: Double,
    val grossProceedsUsd: Double,
    val wasAutoTrimmed: Boolean,
    val wasAutoBumpedToMin: Boolean = false,
    val appliedMinUnits: Double = 0.0,
    val trimNote: String? = null,
    val rejectionReason: String? = null
)

/**
 * Pure, deterministic pre-trade funds, Kraken minimum, and unit guardrail used across
 * manual desk orders, Limit Orders, autonomous bots, dividend reinvestment orders, and the
 * 24/7 background service.
 * - Auto-bumps undersized orders up to Kraken's exact pair minimum (`ordermin` / `costmin`)
 *   when tradable cash / available units allow; otherwise blocks cleanly with shortfall details.
 * - Auto-trims oversized orders down to the maximum affordable size after fees & 0.5% live buffer.
 */
object PreTradeFundsGuard {

    private const val LIVE_EXCHANGE_BUFFER_RATE = 0.005 // 0.5% slippage + taker cushion on live market orders

    fun floor2(value: Double): Double = floor(max(0.0, value) * 100.0 + 1e-9) / 100.0

    fun ceil2(value: Double): Double = ceil(max(0.0, value) * 100.0 - 1e-9) / 100.0

    fun ceilToLotDecimals(value: Double, lotDecimals: Int = 6): Double {
        val decimals = lotDecimals.coerceIn(0, 8)
        val scale = 10.0.pow(decimals)
        return ceil(max(0.0, value) * scale - 1e-12) / scale
    }

    fun verifyAndSizeBuyOrder(
        symbol: String,
        priceUsd: Double,
        requestedNotionalUsd: Double,
        availableCashUsd: Double,
        feePercent: Double,
        maxBuyTradeLimit: Double,
        killSwitchActive: Boolean,
        isLiveExchangeOrder: Boolean,
        lockedVaultUsd: Double = 0.0,
        krakenOrderMinUnits: Double = 0.0,
        krakenCostMinUsd: Double = 0.0,
        lotDecimals: Int = 6
    ): BuyVerificationResult {
        if (killSwitchActive) {
            return BuyVerificationResult(
                approved = false,
                requestedNotionalUsd = requestedNotionalUsd,
                approvedNotionalUsd = 0.0,
                estimatedFeeUsd = 0.0,
                totalDebitUsd = 0.0,
                availableFundsUsd = availableCashUsd,
                wasAutoTrimmed = false,
                rejectionReason = "KILL SWITCH ACTIVE: Buy order for $symbol blocked."
            )
        }
        if (priceUsd <= 0.0) {
            return BuyVerificationResult(
                approved = false,
                requestedNotionalUsd = requestedNotionalUsd,
                approvedNotionalUsd = 0.0,
                estimatedFeeUsd = 0.0,
                totalDebitUsd = 0.0,
                availableFundsUsd = availableCashUsd,
                wasAutoTrimmed = false,
                rejectionReason = "Invalid market price (\$0.00) for $symbol."
            )
        }

        val safeCash = max(0.0, availableCashUsd)
        val feeRate = (feePercent / 100.0).coerceIn(0.0, 0.25)
        val reserveRate = feeRate + if (isLiveExchangeOrder) LIVE_EXCHANGE_BUFFER_RATE else 0.0
        val maxAffordableUsd = floor2(safeCash / (1.0 + reserveRate))
        val maxTradeCapUsd = if (maxBuyTradeLimit > 0.0) floor2(maxBuyTradeLimit) else Double.MAX_VALUE
        val capByMaxTrade = min(maxAffordableUsd, maxTradeCapUsd)

        val minCostFloor = max(1.0, if (isLiveExchangeOrder) krakenCostMinUsd else 1.0)
        val requiredFloorUsd = if (isLiveExchangeOrder) {
            val minUnitsForCost = ceilToLotDecimals(minCostFloor / priceUsd, lotDecimals)
            val minRequiredUnits = max(krakenOrderMinUnits, minUnitsForCost)
            ceil2(max(minCostFloor, minRequiredUnits * priceUsd))
        } else {
            ceil2(minCostFloor)
        }

        val cleanRequested = floor2(max(0.0, requestedNotionalUsd))
        var finalNotional = cleanRequested
        var wasTrimmed = false
        var wasBumped = false

        if (cleanRequested + 1e-6 < requiredFloorUsd) {
            if (requiredFloorUsd <= capByMaxTrade + 1e-6) {
                finalNotional = requiredFloorUsd
                wasBumped = true
            } else {
                val blockedByCap = maxTradeCapUsd < maxAffordableUsd && maxTradeCapUsd + 1e-6 < requiredFloorUsd
                val vaultNote = if (lockedVaultUsd > 0.0) {
                    " (Vault Reserve \$${"%.2f".format(Locale.US, lockedVaultUsd)} is locked & excluded)"
                } else {
                    ""
                }
                val reason = if (blockedByCap) {
                    "Order auto-bump to Kraken minimum (\$${"%.2f".format(Locale.US, requiredFloorUsd)}) exceeds Max Buy Cap (\$${"%.2f".format(Locale.US, maxTradeCapUsd)}) for $symbol."
                } else {
                    val sourceDesc = if (isLiveExchangeOrder) "live Kraken spot USD" else "Wallet Cash"
                    val neededTotalCash = ceil2(requiredFloorUsd * (1.0 + reserveRate))
                    val shortfall = max(0.0, neededTotalCash - safeCash)
                    "Insufficient tradable $sourceDesc (\$${"%.2f".format(Locale.US, safeCash)} free). Kraken minimum for $symbol is \$${"%.2f".format(Locale.US, requiredFloorUsd)} (need ~\$${"%.2f".format(Locale.US, neededTotalCash)} incl. buffer/fee, shortfall \$${"%.2f".format(Locale.US, shortfall)}).$vaultNote"
                }
                return BuyVerificationResult(
                    approved = false,
                    requestedNotionalUsd = cleanRequested,
                    approvedNotionalUsd = 0.0,
                    estimatedFeeUsd = 0.0,
                    totalDebitUsd = 0.0,
                    availableFundsUsd = safeCash,
                    wasAutoTrimmed = false,
                    wasAutoBumpedToMin = false,
                    appliedFloorUsd = requiredFloorUsd,
                    rejectionReason = reason
                )
            }
        } else if (cleanRequested > capByMaxTrade + 0.01) {
            wasTrimmed = true
            finalNotional = capByMaxTrade
        }

        if (finalNotional < 1.0 || finalNotional + 1e-6 < requiredFloorUsd) {
            val vaultNote = if (lockedVaultUsd > 0.0) {
                " (Vault Reserve \$${"%.2f".format(Locale.US, lockedVaultUsd)} is locked & excluded)"
            } else {
                ""
            }
            val sourceDesc = if (isLiveExchangeOrder) "live Kraken spot USD" else "Wallet Cash"
            val shortfall = max(0.0, requiredFloorUsd - finalNotional)
            val reason = "Insufficient tradable $sourceDesc (\$${"%.2f".format(Locale.US, safeCash)} free). Minimum needed for $symbol is \$${"%.2f".format(Locale.US, requiredFloorUsd)} (shortfall \$${"%.2f".format(Locale.US, shortfall)}).$vaultNote"
            return BuyVerificationResult(
                approved = false,
                requestedNotionalUsd = cleanRequested,
                approvedNotionalUsd = 0.0,
                estimatedFeeUsd = 0.0,
                totalDebitUsd = 0.0,
                availableFundsUsd = safeCash,
                wasAutoTrimmed = false,
                wasAutoBumpedToMin = false,
                appliedFloorUsd = requiredFloorUsd,
                rejectionReason = reason
            )
        }

        val feeUsd = floor2(finalNotional * feeRate)
        val totalDebitUsd = finalNotional + feeUsd
        val note = when {
            wasBumped -> {
                val minKind = if (isLiveExchangeOrder) "Kraken pair minimum" else "minimum order"
                "Auto-bumped $symbol buy from \$${"%.2f".format(Locale.US, cleanRequested)} to $minKind \$${"%.2f".format(Locale.US, finalNotional)}."
            }
            wasTrimmed -> {
                if (maxBuyTradeLimit > 0.0 && capByMaxTrade == floor2(maxBuyTradeLimit) && maxBuyTradeLimit < maxAffordableUsd) {
                    "Auto-trimmed $symbol buy from \$${"%.2f".format(Locale.US, cleanRequested)} to Max Buy Cap \$${"%.2f".format(Locale.US, finalNotional)}."
                } else {
                    val cashLabel = if (isLiveExchangeOrder) "live Kraken balance" else "available wallet cash"
                    "Auto-trimmed $symbol buy from \$${"%.2f".format(Locale.US, cleanRequested)} to max affordable \$${"%.2f".format(Locale.US, finalNotional)} ($cashLabel \$${"%.2f".format(Locale.US, safeCash)})."
                }
            }
            else -> null
        }

        return BuyVerificationResult(
            approved = true,
            requestedNotionalUsd = cleanRequested,
            approvedNotionalUsd = finalNotional,
            estimatedFeeUsd = feeUsd,
            totalDebitUsd = totalDebitUsd,
            availableFundsUsd = safeCash,
            wasAutoTrimmed = wasTrimmed,
            wasAutoBumpedToMin = wasBumped,
            appliedFloorUsd = requiredFloorUsd,
            trimNote = note
        )
    }

    fun verifyAndSizeSellOrder(
        symbol: String,
        priceUsd: Double,
        availableUnits: Double,
        customUsdAmount: Double? = null,
        customUnits: Double? = null,
        sellAll: Boolean = false,
        maxSellTradeLimit: Double = 0.0,
        enforceMaxSellCap: Boolean = true,
        killSwitchActive: Boolean = false,
        isLiveExchangeOrder: Boolean = false,
        krakenOrderMinUnits: Double = 0.0,
        krakenCostMinUsd: Double = 0.0,
        lotDecimals: Int = 6
    ): SellVerificationResult {
        if (killSwitchActive) {
            return SellVerificationResult(
                approved = false,
                requestedUnits = 0.0,
                approvedUnits = 0.0,
                availableUnits = availableUnits,
                grossProceedsUsd = 0.0,
                wasAutoTrimmed = false,
                rejectionReason = "KILL SWITCH ACTIVE: Sell order for $symbol blocked."
            )
        }
        val safeAvail = max(0.0, availableUnits)
        if (safeAvail <= 0.0 || priceUsd <= 0.0) {
            val scopeLabel = if (isLiveExchangeOrder) "free Kraken spot balance" else "portfolio"
            return SellVerificationResult(
                approved = false,
                requestedUnits = 0.0,
                approvedUnits = 0.0,
                availableUnits = safeAvail,
                grossProceedsUsd = 0.0,
                wasAutoTrimmed = false,
                rejectionReason = "0 tradable units of $symbol available in $scopeLabel."
            )
        }

        val desiredUnits = when {
            sellAll -> safeAvail
            customUnits != null && customUnits > 0.0 -> customUnits
            customUsdAmount != null && customUsdAmount > 0.0 -> customUsdAmount / priceUsd
            else -> {
                if (maxSellTradeLimit > 0.0) min(safeAvail, maxSellTradeLimit / priceUsd) else safeAvail
            }
        }

        val maxCapUnits = if (!sellAll && enforceMaxSellCap && maxSellTradeLimit > 0.0) {
            maxSellTradeLimit / priceUsd
        } else {
            Double.MAX_VALUE
        }
        val maxPermittedUnits = min(safeAvail, maxCapUnits)

        val minCost = if (isLiveExchangeOrder) max(0.01, krakenCostMinUsd) else 0.01
        val requiredMinUnits = if (isLiveExchangeOrder) {
            val unitsForCost = ceilToLotDecimals(minCost / priceUsd, lotDecimals)
            max(krakenOrderMinUnits, unitsForCost)
        } else {
            minCost / priceUsd
        }

        var finalUnits = min(desiredUnits, maxPermittedUnits)
        var wasTrimmed = desiredUnits > finalUnits + 1e-8
        var wasBumped = false

        if (desiredUnits + 1e-12 < requiredMinUnits) {
            if (requiredMinUnits <= maxPermittedUnits + 1e-12) {
                finalUnits = min(maxPermittedUnits, ceilToLotDecimals(requiredMinUnits, lotDecimals))
                wasBumped = true
                wasTrimmed = false
            } else {
                val blockedByCap = maxCapUnits < safeAvail && maxCapUnits + 1e-12 < requiredMinUnits
                val reason = if (blockedByCap) {
                    "Sell auto-bump to Kraken minimum (${FormatUtils.formatUnits(requiredMinUnits)} $symbol) exceeds Max Sell Cap."
                } else {
                    "Available $symbol units (${FormatUtils.formatUnits(safeAvail)}) cannot satisfy Kraken minimum (${FormatUtils.formatUnits(requiredMinUnits)} $symbol / \$${"%.2f".format(Locale.US, minCost)})."
                }
                return SellVerificationResult(
                    approved = false,
                    requestedUnits = desiredUnits,
                    approvedUnits = 0.0,
                    availableUnits = safeAvail,
                    grossProceedsUsd = 0.0,
                    wasAutoTrimmed = false,
                    wasAutoBumpedToMin = false,
                    appliedMinUnits = requiredMinUnits,
                    rejectionReason = reason
                )
            }
        }

        val grossUsd = finalUnits * priceUsd
        if (finalUnits <= 0.0 || grossUsd + 1e-6 < minCost) {
            return SellVerificationResult(
                approved = false,
                requestedUnits = desiredUnits,
                approvedUnits = 0.0,
                availableUnits = safeAvail,
                grossProceedsUsd = 0.0,
                wasAutoTrimmed = false,
                appliedMinUnits = requiredMinUnits,
                rejectionReason = "Sell value \$${"%.2f".format(Locale.US, grossUsd)} for $symbol is below minimum (\$${"%.2f".format(Locale.US, minCost)})."
            )
        }
        if (isLiveExchangeOrder && krakenOrderMinUnits > 0.0 && finalUnits + 1e-12 < krakenOrderMinUnits) {
            return SellVerificationResult(
                approved = false,
                requestedUnits = desiredUnits,
                approvedUnits = 0.0,
                availableUnits = safeAvail,
                grossProceedsUsd = 0.0,
                wasAutoTrimmed = false,
                appliedMinUnits = requiredMinUnits,
                rejectionReason = "Available $symbol units (${FormatUtils.formatUnits(finalUnits)}) are below Kraken minimum volume (${FormatUtils.formatUnits(krakenOrderMinUnits)})."
            )
        }

        val note = when {
            wasBumped -> "Auto-bumped $symbol sell to Kraken minimum ${FormatUtils.formatUnits(finalUnits)} units."
            wasTrimmed -> "Auto-trimmed $symbol sell from ${FormatUtils.formatUnits(desiredUnits)} to max available ${FormatUtils.formatUnits(finalUnits)} units."
            else -> null
        }

        return SellVerificationResult(
            approved = true,
            requestedUnits = desiredUnits,
            approvedUnits = finalUnits,
            availableUnits = safeAvail,
            grossProceedsUsd = grossUsd,
            wasAutoTrimmed = wasTrimmed,
            wasAutoBumpedToMin = wasBumped,
            appliedMinUnits = requiredMinUnits,
            trimNote = note
        )
    }
}
