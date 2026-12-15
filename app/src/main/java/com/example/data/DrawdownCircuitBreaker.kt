package com.example.data

import android.content.Context
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class DrawdownCircuitBreakerState(
    val enabled: Boolean = true,
    val maxDrawdownPct: Double = 8.0,
    val peakEquityUsd: Double = 0.0,
    val currentEquityUsd: Double = 0.0,
    val drawdownUsd: Double = 0.0,
    val drawdownPct: Double = 0.0,
    val tripped: Boolean = false,
    val trippedAtEpochMs: Long = 0L,
    val trippedAtLabel: String = "",
    val tripReason: String = ""
) {
    val utilizationRatio: Float
        get() {
            val ceiling = maxDrawdownPct.coerceIn(2.0, 25.0)
            return if (ceiling <= 0.0) 0f else (drawdownPct / ceiling).toFloat().coerceIn(0f, 1f)
        }
}

data class DrawdownEvaluationOutcome(
    val state: DrawdownCircuitBreakerState,
    val newlyTripped: Boolean
)

/**
 * Institutional Trailing Equity Drawdown Circuit Breaker.
 * Tracks high-water mark (HWM) equity, computes real-time peak-to-trough drawdown,
 * and halts autonomous bot execution & new buys whenever drawdown breaches the configured limit.
 */
object DrawdownCircuitBreaker {

    const val MIN_DRAWDOWN_PCT = 2.0
    const val MAX_DRAWDOWN_PCT = 25.0
    const val DEFAULT_DRAWDOWN_PCT = 8.0

    fun clampThresholdPct(rawPct: Double): Double {
        if (rawPct.isNaN() || rawPct.isInfinite()) return DEFAULT_DRAWDOWN_PCT
        return rawPct.coerceIn(MIN_DRAWDOWN_PCT, MAX_DRAWDOWN_PCT)
    }

    fun evaluateEquity(
        current: DrawdownCircuitBreakerState,
        equityUsd: Double,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowLabel: String = ""
    ): DrawdownEvaluationOutcome {
        val cleanThreshold = clampThresholdPct(current.maxDrawdownPct)
        if (equityUsd <= 0.0 || equityUsd.isNaN() || equityUsd.isInfinite()) {
            return DrawdownEvaluationOutcome(
                state = current.copy(maxDrawdownPct = cleanThreshold),
                newlyTripped = false
            )
        }

        // While tripped, freeze peakEquityUsd at the trip HWM until explicitly rearmed/reset
        val nextPeak = if (current.tripped) {
            max(current.peakEquityUsd, equityUsd)
        } else {
            max(current.peakEquityUsd, equityUsd)
        }
        val effectivePeak = if (current.tripped && current.peakEquityUsd > 0.0) {
            current.peakEquityUsd
        } else {
            nextPeak
        }

        val ddUsd = round2(max(0.0, effectivePeak - equityUsd))
        val ddPct = if (effectivePeak > 0.0) round2((ddUsd / effectivePeak) * 100.0) else 0.0

        val shouldTripNow = current.enabled &&
            !current.tripped &&
            effectivePeak > 0.0 &&
            ddPct >= cleanThreshold

        val updated = if (shouldTripNow) {
            val reason = "Trailing equity drawdown -${"%.2f".format(Locale.US, ddPct)}% " +
                "(-\$${"%.2f".format(Locale.US, ddUsd)} from HWM \$${"%.2f".format(Locale.US, effectivePeak)}) " +
                "breached ${"%.1f".format(Locale.US, cleanThreshold)}% circuit breaker limit."
            current.copy(
                maxDrawdownPct = cleanThreshold,
                peakEquityUsd = effectivePeak,
                currentEquityUsd = round2(equityUsd),
                drawdownUsd = ddUsd,
                drawdownPct = ddPct,
                tripped = true,
                trippedAtEpochMs = nowEpochMs,
                trippedAtLabel = nowLabel,
                tripReason = reason
            )
        } else {
            current.copy(
                maxDrawdownPct = cleanThreshold,
                peakEquityUsd = effectivePeak,
                currentEquityUsd = round2(equityUsd),
                drawdownUsd = ddUsd,
                drawdownPct = ddPct
            )
        }

        return DrawdownEvaluationOutcome(
            state = updated,
            newlyTripped = shouldTripNow
        )
    }

    fun resetAndRearm(
        current: DrawdownCircuitBreakerState,
        newBaselineEquityUsd: Double
    ): DrawdownCircuitBreakerState {
        val cleanEq = if (newBaselineEquityUsd > 0.0 && !newBaselineEquityUsd.isNaN() && !newBaselineEquityUsd.isInfinite()) {
            round2(newBaselineEquityUsd)
        } else {
            0.0
        }
        return current.copy(
            maxDrawdownPct = clampThresholdPct(current.maxDrawdownPct),
            peakEquityUsd = cleanEq,
            currentEquityUsd = cleanEq,
            drawdownUsd = 0.0,
            drawdownPct = 0.0,
            tripped = false,
            trippedAtEpochMs = 0L,
            trippedAtLabel = "",
            tripReason = ""
        )
    }

    fun blocksBuyOrders(state: DrawdownCircuitBreakerState): Boolean =
        state.enabled && state.tripped

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}

/**
 * UID-scoped SharedPreferences persistence for Trailing Drawdown Circuit Breaker state & config.
 * Guarantees strict isolation across Firebase accounts without requiring Firestore rule changes.
 */
object DrawdownCircuitBreakerPreferences {
    private const val PREFS_NAME = "alphanode_drawdown_cb_prefs"

    private fun keyPrefix(uid: String?): String = "dd_${SyncDiagnostics.scopeKeyForUid(uid)}_"

    fun load(context: Context, uid: String?): DrawdownCircuitBreakerState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = keyPrefix(uid)
        val enabled = prefs.getBoolean("${p}enabled", true)
        val maxPct = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}max_pct_bits", java.lang.Double.doubleToRawLongBits(DrawdownCircuitBreaker.DEFAULT_DRAWDOWN_PCT))
        )
        val peak = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}peak_eq_bits", java.lang.Double.doubleToRawLongBits(0.0))
        )
        val cur = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}cur_eq_bits", java.lang.Double.doubleToRawLongBits(0.0))
        )
        val ddUsd = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}dd_usd_bits", java.lang.Double.doubleToRawLongBits(0.0))
        )
        val ddPct = java.lang.Double.longBitsToDouble(
            prefs.getLong("${p}dd_pct_bits", java.lang.Double.doubleToRawLongBits(0.0))
        )
        val tripped = prefs.getBoolean("${p}tripped", false)
        val trippedAtMs = prefs.getLong("${p}tripped_ms", 0L)
        val trippedLabel = prefs.getString("${p}tripped_label", "") ?: ""
        val reason = prefs.getString("${p}trip_reason", "") ?: ""

        return DrawdownCircuitBreakerState(
            enabled = enabled,
            maxDrawdownPct = DrawdownCircuitBreaker.clampThresholdPct(maxPct),
            peakEquityUsd = if (peak.isNaN() || peak < 0.0) 0.0 else peak,
            currentEquityUsd = if (cur.isNaN() || cur < 0.0) 0.0 else cur,
            drawdownUsd = if (ddUsd.isNaN() || ddUsd < 0.0) 0.0 else ddUsd,
            drawdownPct = if (ddPct.isNaN() || ddPct < 0.0) 0.0 else ddPct,
            tripped = tripped,
            trippedAtEpochMs = trippedAtMs,
            trippedAtLabel = trippedLabel,
            tripReason = reason
        )
    }

    fun save(context: Context, uid: String?, state: DrawdownCircuitBreakerState): DrawdownCircuitBreakerState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = keyPrefix(uid)
        val clean = state.copy(maxDrawdownPct = DrawdownCircuitBreaker.clampThresholdPct(state.maxDrawdownPct))
        prefs.edit()
            .putBoolean("${p}enabled", clean.enabled)
            .putLong("${p}max_pct_bits", java.lang.Double.doubleToRawLongBits(clean.maxDrawdownPct))
            .putLong("${p}peak_eq_bits", java.lang.Double.doubleToRawLongBits(clean.peakEquityUsd))
            .putLong("${p}cur_eq_bits", java.lang.Double.doubleToRawLongBits(clean.currentEquityUsd))
            .putLong("${p}dd_usd_bits", java.lang.Double.doubleToRawLongBits(clean.drawdownUsd))
            .putLong("${p}dd_pct_bits", java.lang.Double.doubleToRawLongBits(clean.drawdownPct))
            .putBoolean("${p}tripped", clean.tripped)
            .putLong("${p}tripped_ms", clean.trippedAtEpochMs)
            .putString("${p}tripped_label", clean.trippedAtLabel)
            .putString("${p}trip_reason", clean.tripReason)
            .apply()
        return clean
    }

    fun resetAndRearm(context: Context, uid: String?, newBaselineEquityUsd: Double): DrawdownCircuitBreakerState {
        val cur = load(context, uid)
        val rearmed = DrawdownCircuitBreaker.resetAndRearm(cur, newBaselineEquityUsd)
        return save(context, uid, rearmed)
    }
}
