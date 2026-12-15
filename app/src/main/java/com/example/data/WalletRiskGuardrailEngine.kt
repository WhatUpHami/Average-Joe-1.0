package com.example.data

import android.content.Context
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class WalletRiskRecommendation(
    val walletBasisUsd: Double,
    val equityBasisUsd: Double,
    val maxBuyTradeUsd: Double,
    val maxSellTradeUsd: Double,
    val dailyLossLimitUsd: Double,
    val riskPerTradePct: Double,
    val krakenMinOrderUsd: Double = WalletRiskGuardrailEngine.KRAKEN_SPOT_MIN_ORDER_USD,
    val alpacaFractionalMinUsd: Double = WalletRiskGuardrailEngine.ALPACA_FRACTIONAL_MIN_USD,
    val pdtEquityThresholdUsd: Double = WalletRiskGuardrailEngine.ALPACA_PDT_MIN_EQUITY_USD,
    val isPdtRestrictedEquity: Boolean,
    val pdtShortfallUsd: Double,
    val meetsKrakenMinFloor: Boolean,
    val meetsAlpacaFractionalFloor: Boolean,
    val tierLabel: String,
    val alignmentSummary: String
)

object WalletRiskGuardrailEngine {

    const val KRAKEN_SPOT_MIN_ORDER_USD = 10.0
    const val ALPACA_FRACTIONAL_MIN_USD = 1.0
    const val ALPACA_PDT_MIN_EQUITY_USD = 25_000.0

    val USER_LOCKED_GUARDRAIL_FIELDS: Set<String> = setOf(
        "minConfidence",
        "minRrRatio",
        "riskPerTradePct",
        "stopLossPct",
        "trailingStopEnabled",
        "trailingStopPct",
        "autoSellEnabled",
        "autoSellTargetPct",
        "feePercent",
        "maxBuyTrade",
        "maxSellTrade",
        "dailyLossLimit",
        "pushAlertsEnabled",
        "biometricLockEnabled",
        "maxSlippageBps",
        "slippageLimitFallbackEnabled"
    )

    private fun roundToStep(value: Double, step: Double): Double {
        if (step <= 0.0) return round(value)
        return round(value / step) * step
    }

    fun computeRecommendation(
        walletBalanceUsd: Double,
        equityUsd: Double = walletBalanceUsd,
        alpacaDaytradeCount: Int = 0,
        alpacaPatternDayTrader: Boolean = false
    ): WalletRiskRecommendation {
        val safeWallet = max(0.0, walletBalanceUsd)
        val effectiveEquity = max(safeWallet, max(0.0, equityUsd))

        val riskPct = when {
            effectiveEquity < 250.0 -> 2.5
            effectiveEquity < 2_500.0 -> 2.0
            effectiveEquity < 25_000.0 -> 1.5
            else -> 1.0
        }

        val maxBuy = when {
            safeWallet <= 0.0 -> KRAKEN_SPOT_MIN_ORDER_USD
            safeWallet < 100.0 -> roundToStep(
                max(KRAKEN_SPOT_MIN_ORDER_USD, min(safeWallet, max(KRAKEN_SPOT_MIN_ORDER_USD, safeWallet * 0.50))),
                1.0
            ).coerceIn(KRAKEN_SPOT_MIN_ORDER_USD, 100.0)
            safeWallet < 1_000.0 -> roundToStep(safeWallet * 0.25, 5.0)
                .coerceIn(KRAKEN_SPOT_MIN_ORDER_USD, 250.0)
            safeWallet < 25_000.0 -> roundToStep(safeWallet * 0.15, 10.0)
                .coerceIn(250.0, 2_500.0)
            else -> roundToStep(safeWallet * 0.10, 50.0)
                .coerceIn(2_500.0, 100_000.0)
        }

        val sellStep = if (maxBuy >= 1_000.0) 50.0 else if (maxBuy >= 100.0) 10.0 else 5.0
        val maxSell = roundToStep(max(maxBuy * 1.5, KRAKEN_SPOT_MIN_ORDER_USD), sellStep)
            .coerceIn(maxBuy, 1_000_000.0)

        val rawLossCap = max(KRAKEN_SPOT_MIN_ORDER_USD, effectiveEquity * 0.05)
        val lossStep = when {
            rawLossCap >= 1_000.0 -> 50.0
            rawLossCap >= 100.0 -> 10.0
            rawLossCap >= 25.0 -> 5.0
            else -> 1.0
        }
        val dailyLossCap = roundToStep(rawLossCap, lossStep)
            .coerceIn(KRAKEN_SPOT_MIN_ORDER_USD, 1_000_000.0)

        val meetsKraken = safeWallet >= KRAKEN_SPOT_MIN_ORDER_USD
        val meetsAlpaca = safeWallet >= ALPACA_FRACTIONAL_MIN_USD
        val isPdtRestricted = effectiveEquity < ALPACA_PDT_MIN_EQUITY_USD
        val pdtShortfall = max(0.0, ALPACA_PDT_MIN_EQUITY_USD - effectiveEquity)

        val tierLabel = when {
            effectiveEquity >= ALPACA_PDT_MIN_EQUITY_USD -> "PDT-Exempt Desk"
            effectiveEquity >= 2_500.0 -> "Core Multi-Venue"
            effectiveEquity >= 250.0 -> "Growth Tier"
            else -> "Micro / Starter"
        }

        val krakenTag = if (meetsKraken) {
            "Kraken >= \$10 floor OK"
        } else {
            "Kraken requires \$10+ spot cash"
        }
        val alpacaTag = if (meetsAlpaca) {
            "Alpaca \$1+ fractional OK"
        } else {
            "Alpaca requires \$1+ cash"
        }
        val pdtTag = when {
            alpacaPatternDayTrader && isPdtRestricted ->
                "PDT flagged (< \$25K equity; $alpacaDaytradeCount/3 day trades)"
            isPdtRestricted ->
                "PDT Rule (< \$25K equity: $alpacaDaytradeCount/3 day trades per 5d)"
            else ->
                "PDT Exempt (>= \$25K equity)"
        }

        return WalletRiskRecommendation(
            walletBasisUsd = safeWallet,
            equityBasisUsd = effectiveEquity,
            maxBuyTradeUsd = maxBuy,
            maxSellTradeUsd = maxSell,
            dailyLossLimitUsd = dailyLossCap,
            riskPerTradePct = riskPct,
            isPdtRestrictedEquity = isPdtRestricted,
            pdtShortfallUsd = pdtShortfall,
            meetsKrakenMinFloor = meetsKraken,
            meetsAlpacaFractionalFloor = meetsAlpaca,
            tierLabel = tierLabel,
            alignmentSummary = "$krakenTag • $alpacaTag • $pdtTag"
        )
    }

    fun filterAutomatedUpdates(
        updates: Map<String, Any>,
        isManuallyLocked: Boolean
    ): Map<String, Any> {
        if (!isManuallyLocked || updates.isEmpty()) return updates
        return updates.filterKeys { it !in USER_LOCKED_GUARDRAIL_FIELDS }
    }

    fun shouldAutoScaleAccount(
        currentAccount: UserAccount,
        recommendation: WalletRiskRecommendation,
        isManuallyLocked: Boolean
    ): Boolean {
        if (isManuallyLocked) return false
        return abs(currentAccount.maxBuyTrade - recommendation.maxBuyTradeUsd) >= 1.0 ||
            abs(currentAccount.maxSellTrade - recommendation.maxSellTradeUsd) >= 1.0 ||
            abs(currentAccount.dailyLossLimit - recommendation.dailyLossLimitUsd) >= 1.0 ||
            abs(currentAccount.riskPerTradePct - recommendation.riskPerTradePct) >= 0.05
    }

    fun buildComplianceAdvisories(
        maxBuyUsd: Double,
        maxSellUsd: Double,
        walletCashUsd: Double,
        equityUsd: Double,
        alpacaDaytradeCount: Int = 0,
        alpacaPatternDayTrader: Boolean = false
    ): List<String> {
        val list = mutableListOf<String>()
        if (maxBuyUsd < KRAKEN_SPOT_MIN_ORDER_USD || maxSellUsd < KRAKEN_SPOT_MIN_ORDER_USD) {
            list.add(
                "Manual cap below Kraken \$10.00 spot floor — Kraken crypto orders require >= \$10.00, while Alpaca US equities accept \$1.00+ fractional regular-hours orders."
            )
        }
        if (walletCashUsd in 0.01..9.99) {
            list.add(
                "Tradable cash (\$${String.format(Locale.US, "%.2f", walletCashUsd)}) clears Alpaca's \$1.00 fractional minimum but is below Kraken's \$10.00 spot order floor."
            )
        }
        if (equityUsd < ALPACA_PDT_MIN_EQUITY_USD) {
            val shortfall = String.format(Locale.US, "%,.0f", max(0.0, ALPACA_PDT_MIN_EQUITY_USD - equityUsd))
            val prefix = if (alpacaPatternDayTrader) "FINRA PDT Flag Active" else "FINRA PDT Watch"
            list.add(
                "$prefix: Equity is \$$shortfall below \$25,000. Margin Alpaca accounts are capped at 3 day trades per 5 business days ($alpacaDaytradeCount used)."
            )
        }
        return list
    }
}

object RiskGuardrailLockPreferences {
    private const val PREFS_NAME = "alphanode_risk_guardrail_lock"
    private const val KEY_LOCKED_PREFIX = "guardrails_manual_lock_"
    private const val KEY_USER_EDITED_MS_PREFIX = "guardrails_user_edited_ms_"

    fun isManuallyLocked(context: Context, uid: String?): Boolean {
        val scope = SyncDiagnostics.scopeKeyForUid(uid)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("$KEY_LOCKED_PREFIX$scope", false)
    }

    fun setManuallyLocked(context: Context, uid: String?, locked: Boolean, editedEpochMs: Long = System.currentTimeMillis()) {
        val scope = SyncDiagnostics.scopeKeyForUid(uid)
        val editor = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("$KEY_LOCKED_PREFIX$scope", locked)
        if (locked) {
            editor.putLong("$KEY_USER_EDITED_MS_PREFIX$scope", editedEpochMs)
        } else {
            editor.remove("$KEY_USER_EDITED_MS_PREFIX$scope")
        }
        editor.apply()
    }

    fun getLastUserEditedEpochMs(context: Context, uid: String?): Long {
        val scope = SyncDiagnostics.scopeKeyForUid(uid)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("$KEY_USER_EDITED_MS_PREFIX$scope", 0L)
    }

    fun isLockedForAccount(context: Context, account: UserAccount, explicitUid: String? = null): Boolean {
        val uid = explicitUid?.takeIf { it.isNotBlank() } ?: account.userId.takeIf { it.isNotBlank() }
        return account.guardrailsManuallyLocked || isManuallyLocked(context, uid)
    }
}
