package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PrometheusMood(
    val id: String,
    val displayTitle: String,
    val shortBadge: String,
    val emoji: String,
    val baseTiltMultiplier: Double,
    val isDefensive: Boolean
) {
    SERENE_STRATEGIST(
        id = "SERENE_STRATEGIST",
        displayTitle = "Serene Strategist",
        shortBadge = "SERENE",
        emoji = "🌊",
        baseTiltMultiplier = 1.00,
        isDefensive = false
    ),
    FOCUSED_ACCUMULATOR(
        id = "FOCUSED_ACCUMULATOR",
        displayTitle = "Focused Accumulator",
        shortBadge = "ACCUMULATING",
        emoji = "🫧",
        baseTiltMultiplier = 1.06,
        isDefensive = false
    ),
    HIGH_CONVICTION_HUNTER(
        id = "HIGH_CONVICTION_HUNTER",
        displayTitle = "High-Conviction Hunter",
        shortBadge = "CONVICTION",
        emoji = "⚡",
        baseTiltMultiplier = 1.12,
        isDefensive = false
    ),
    WARY_SKEPTIC(
        id = "WARY_SKEPTIC",
        displayTitle = "Wary Skeptic",
        shortBadge = "WARY",
        emoji = "🧭",
        baseTiltMultiplier = 0.86,
        isDefensive = true
    ),
    DEFENSIVE_GUARDIAN(
        id = "DEFENSIVE_GUARDIAN",
        displayTitle = "Defensive Guardian",
        shortBadge = "GUARDIAN",
        emoji = "🛡️",
        baseTiltMultiplier = 0.70,
        isDefensive = true
    );

    companion object {
        fun fromId(raw: String?): PrometheusMood =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SERENE_STRATEGIST
    }
}

data class PrometheusPersonalityTraits(
    val boldness: Double = 0.50,
    val patience: Double = 0.50,
    val diversificationDrive: Double = 0.50,
    val lossAversion: Double = 0.50,
    val momentumTrust: Double = 0.50
) {
    fun clamped(): PrometheusPersonalityTraits = PrometheusPersonalityTraits(
        boldness = boldness.coerceIn(0.15, 0.90),
        patience = patience.coerceIn(0.15, 0.90),
        diversificationDrive = diversificationDrive.coerceIn(0.15, 0.95),
        lossAversion = lossAversion.coerceIn(0.15, 0.92),
        momentumTrust = momentumTrust.coerceIn(0.15, 0.90)
    )

    fun distanceFrom(other: PrometheusPersonalityTraits): Double {
        return (abs(boldness - other.boldness) +
            abs(patience - other.patience) +
            abs(diversificationDrive - other.diversificationDrive) +
            abs(lossAversion - other.lossAversion) +
            abs(momentumTrust - other.momentumTrust)) / 5.0
    }

    fun formatDriftHighlights(baseline: PrometheusPersonalityTraits): String {
        val deltas = listOf(
            "Boldness" to (boldness - baseline.boldness),
            "Patience" to (patience - baseline.patience),
            "Diversification" to (diversificationDrive - baseline.diversificationDrive),
            "Loss Aversion" to (lossAversion - baseline.lossAversion),
            "Momentum Trust" to (momentumTrust - baseline.momentumTrust)
        ).filter { abs(it.second) >= 0.02 }
            .sortedByDescending { abs(it.second) }

        if (deltas.isEmpty()) return "Aligned with calm 50% baseline temperament"
        return deltas.take(3).joinToString(" • ") { (name, delta) ->
            val sign = if (delta >= 0.0) "+" else ""
            "$name $sign${(delta * 100.0).roundToInt()}%"
        }
    }
}

data class AssetClassMixTarget(
    val cryptoPct: Double = 34.0,
    val stocksPct: Double = 36.0,
    val etfsPct: Double = 30.0
) {
    fun normalized(): AssetClassMixTarget {
        val c = max(10.0, cryptoPct)
        val s = max(15.0, stocksPct)
        val e = max(15.0, etfsPct)
        val sum = c + s + e
        val nc = ((c / sum) * 1000.0).roundToInt() / 10.0
        val ns = ((s / sum) * 1000.0).roundToInt() / 10.0
        val ne = ((100.0 - nc - ns) * 10.0).roundToInt() / 10.0
        return AssetClassMixTarget(cryptoPct = nc, stocksPct = ns, etfsPct = max(0.0, ne))
    }
}

data class PersonalityShiftEvent(
    val timestampMs: Long,
    val fromMood: PrometheusMood,
    val toMood: PrometheusMood,
    val triggerSummary: String,
    val traitDeltaSummary: String
)

data class PrometheusPersonalityState(
    val mood: PrometheusMood = PrometheusMood.SERENE_STRATEGIST,
    val moodIntensity: Int = 62,
    val feelingReason: String = "Calm and attentive — watching cross-asset liquidity across Kraken and Alpaca.",
    val traits: PrometheusPersonalityTraits = PrometheusPersonalityTraits(),
    val baselineTraits: PrometheusPersonalityTraits = PrometheusPersonalityTraits(),
    val hasPersonalityAltered: Boolean = false,
    val alterationHeadline: String = "Steady Baseline — awaiting trade outcomes to shape personality.",
    val lastBenchmarkedScore: Int = 82,
    val benchmarkNotes: String = "Baseline risk/reward efficiency verified.",
    val evolutionCycles: Int = 0,
    val preferredAssetMix: AssetClassMixTarget = AssetClassMixTarget(),
    val shiftHistory: List<PersonalityShiftEvent> = emptyList(),
    val lastUpdatedMs: Long = 0L
) {
    val totalDriftPct: Int
        get() = (traits.distanceFrom(baselineTraits) * 100.0).roundToInt()
}

data class PrometheusPersonalityGateDecision(
    val mood: PrometheusMood,
    val personalityMultiplier: Double,
    val shouldVetoMarginalTrade: Boolean,
    val assetClassAlignmentNote: String,
    val reason: String
)

object PrometheusPersonalityEngine {

    fun computeTargetMix(
        mood: PrometheusMood,
        traits: PrometheusPersonalityTraits,
        volRegime: CrossAssetVolRegime
    ): AssetClassMixTarget {
        var crypto = 32.0 + (traits.boldness - 0.50) * 26.0 + (traits.momentumTrust - 0.50) * 10.0
        var etfs = 30.0 + (traits.lossAversion - 0.50) * 22.0 + (traits.diversificationDrive - 0.50) * 14.0
        var stocks = 38.0 + (traits.patience - 0.50) * 8.0

        when (mood) {
            PrometheusMood.DEFENSIVE_GUARDIAN -> {
                crypto -= 10.0
                etfs += 12.0
            }
            PrometheusMood.WARY_SKEPTIC -> {
                crypto -= 5.0
                etfs += 6.0
            }
            PrometheusMood.HIGH_CONVICTION_HUNTER -> {
                crypto += 6.0
                stocks += 4.0
                etfs -= 10.0
            }
            PrometheusMood.FOCUSED_ACCUMULATOR -> {
                stocks += 3.0
                etfs += 2.0
            }
            PrometheusMood.SERENE_STRATEGIST -> Unit
        }

        if (volRegime == CrossAssetVolRegime.MACRO_SHOCK) {
            crypto -= 8.0
            etfs += 10.0
        } else if (volRegime == CrossAssetVolRegime.ELEVATED) {
            crypto -= 4.0
            etfs += 5.0
        }

        return AssetClassMixTarget(crypto, stocks, etfs).normalized()
    }

    fun evolvePersonality(
        previous: PrometheusPersonalityState,
        trades: List<TradeRecord>,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        volAssessment: CrossAssetVolatilityAssessment,
        selfChallenge: PrometheusSelfChallengeState,
        breakerTripped: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PrometheusPersonalityState {
        var closedCount = 0
        var wins = 0
        var recentLossStreak = 0
        var recentWinStreak = 0
        var netRealizedUsd = 0.0
        var grossWins = 0.0
        var grossLosses = 0.0

        for (tr in trades) {
            if (!tr.action.equals("SELL", ignoreCase = true)) continue
            closedCount++
            netRealizedUsd += tr.realizedPnlUsd
            if (tr.realizedPnlUsd >= 0.0) {
                wins++
                grossWins += tr.realizedPnlUsd
                recentWinStreak++
                recentLossStreak = 0
            } else {
                grossLosses += abs(tr.realizedPnlUsd)
                recentLossStreak++
                recentWinStreak = 0
            }
        }

        var unrealizedUsd = 0.0
        var hasCrypto = false
        var hasStocks = false
        var hasEtfs = false
        for (p in positions) {
            if (p.quantity <= 0.0 || MarketCatalog.isCryptoDollarSymbol(p.symbol)) continue
            val px = MarketCatalog.resolveQuotePrice(quotesMap, p.symbol, p.entryPriceUsd)
            unrealizedUsd += (px - p.entryPriceUsd) * p.quantity
            when {
                MarketCatalog.isCryptoSymbol(p.symbol) -> hasCrypto = true
                MarketCatalog.isEtfSymbol(p.symbol) -> hasEtfs = true
                else -> hasStocks = true
            }
        }
        val heldClassCount = (if (hasCrypto) 1 else 0) + (if (hasStocks) 1 else 0) + (if (hasEtfs) 1 else 0)

        val winRate = if (closedCount > 0) wins.toDouble() / closedCount.toDouble() else 0.55
        val pf = when {
            grossLosses > 0.0 -> (grossWins / grossLosses).coerceIn(0.2, 4.0)
            grossWins > 0.0 -> 2.4
            else -> 1.15
        }

        // Damped equilibrium convergence: smoothly calibrates traits toward observed win-rate,
        // profit-factor, volatility, and diversification regime without pegging to extremes on idle ticks.
        val eqBoldness = when {
            breakerTripped || recentLossStreak >= 3 -> 0.24
            volAssessment.regime == CrossAssetVolRegime.MACRO_SHOCK || recentLossStreak >= 2 -> 0.34
            recentWinStreak >= 2 && pf >= 1.5 -> 0.72
            closedCount >= 3 && winRate >= 0.58 && pf >= 1.25 -> 0.62
            else -> 0.50
        }
        val eqPatience = when {
            breakerTripped || recentLossStreak >= 2 -> 0.68
            volAssessment.regime == CrossAssetVolRegime.ELEVATED -> 0.60
            recentWinStreak >= 3 -> 0.44
            else -> 0.54
        }
        val eqDiv = when {
            heldClassCount < 2 && positions.any { it.quantity > 0.0 } -> 0.74
            volAssessment.regime != CrossAssetVolRegime.CALM -> 0.68
            heldClassCount == 3 -> 0.58
            else -> 0.54
        }
        val eqLossAv = when {
            breakerTripped -> 0.78
            recentLossStreak >= 2 || unrealizedUsd < -25.0 -> 0.66
            recentWinStreak >= 3 && pf >= 1.6 -> 0.40
            else -> 0.50
        }
        val eqMomentum = when {
            pf >= 1.5 && winRate >= 0.55 && volAssessment.regime != CrossAssetVolRegime.MACRO_SHOCK -> 0.68
            recentLossStreak >= 2 || volAssessment.regime == CrossAssetVolRegime.MACRO_SHOCK -> 0.36
            else -> 0.50
        }

        val oldTraits = previous.traits
        val alpha = 0.36
        fun blend(cur: Double, target: Double): Double = cur + alpha * (target - cur)

        val updatedTraits = PrometheusPersonalityTraits(
            boldness = blend(oldTraits.boldness, eqBoldness),
            patience = blend(oldTraits.patience, eqPatience),
            diversificationDrive = blend(oldTraits.diversificationDrive, eqDiv),
            lossAversion = blend(oldTraits.lossAversion, eqLossAv),
            momentumTrust = blend(oldTraits.momentumTrust, eqMomentum)
        ).clamped()

        val nextMood = when {
            breakerTripped || volAssessment.regime == CrossAssetVolRegime.MACRO_SHOCK || recentLossStreak >= 3 ->
                PrometheusMood.DEFENSIVE_GUARDIAN
            recentLossStreak >= 2 || selfChallenge.spreadTighteningActive || volAssessment.regime == CrossAssetVolRegime.ELEVATED ->
                PrometheusMood.WARY_SKEPTIC
            updatedTraits.boldness >= 0.60 && recentWinStreak >= 2 && pf >= 1.5 ->
                PrometheusMood.HIGH_CONVICTION_HUNTER
            updatedTraits.patience >= 0.54 || unrealizedUsd >= 0.0 && netRealizedUsd >= 0.0 && closedCount > 0 ->
                PrometheusMood.FOCUSED_ACCUMULATOR
            else -> PrometheusMood.SERENE_STRATEGIST
        }

        val intensity = when (nextMood) {
            PrometheusMood.DEFENSIVE_GUARDIAN -> (72 + recentLossStreak * 8).coerceIn(68, 98)
            PrometheusMood.WARY_SKEPTIC -> (62 + recentLossStreak * 6).coerceIn(55, 88)
            PrometheusMood.HIGH_CONVICTION_HUNTER -> (68 + recentWinStreak * 7).coerceIn(65, 96)
            PrometheusMood.FOCUSED_ACCUMULATOR -> (60 + min(24, wins * 3)).coerceIn(58, 90)
            PrometheusMood.SERENE_STRATEGIST -> 64
        }

        val driftSummary = updatedTraits.formatDriftHighlights(previous.baselineTraits)
        val driftPct = (updatedTraits.distanceFrom(previous.baselineTraits) * 100.0).roundToInt()
        val altered = driftPct >= 3 || nextMood != PrometheusMood.SERENE_STRATEGIST

        val feeling = when (nextMood) {
            PrometheusMood.DEFENSIVE_GUARDIAN ->
                "Protective instinct heightened: ${volAssessment.regime.label} & recent variance ($recentLossStreak loss streak) — guarding cash cushion and tilting into ETF stability."
            PrometheusMood.WARY_SKEPTIC ->
                "Measured skepticism: demanding tighter confluence and higher R:R across Kraken & Alpaca until fill edge stabilizes."
            PrometheusMood.HIGH_CONVICTION_HUNTER ->
                "Sharp conviction (${(winRate * 100).roundToInt()}% win rate, ${"%.2f".format(Locale.US, pf)}x PF) — pressing asymmetric winners while keeping hard drawdown caps armed."
            PrometheusMood.FOCUSED_ACCUMULATOR ->
                "Patient and optimistic — compounding steady wins across Crypto, Stocks & ETFs with clean liquidity spacing."
            PrometheusMood.SERENE_STRATEGIST ->
                "Calm and objective — monitoring multi-asset spreads across Kraken and Alpaca for clean high-EV setups."
        }

        val alterationHeadline = if (altered) {
            "Personality Shifted ($driftPct% drift): $driftSummary"
        } else {
            "Steady Baseline ($driftPct% drift): $driftSummary"
        }

        val targetMix = computeTargetMix(nextMood, updatedTraits, volAssessment.regime)

        val nextHistory = if (nextMood != previous.mood || updatedTraits.distanceFrom(oldTraits) >= 0.035) {
            (listOf(
                PersonalityShiftEvent(
                    timestampMs = nowEpochMs,
                    fromMood = previous.mood,
                    toMood = nextMood,
                    triggerSummary = when {
                        breakerTripped -> "Drawdown Breaker engaged"
                        recentLossStreak >= 2 -> "$recentLossStreak-trade loss variance check"
                        recentWinStreak >= 2 -> "$recentWinStreak-trade winning streak"
                        volAssessment.regime != CrossAssetVolRegime.CALM -> "${volAssessment.regime.label} shift"
                        else -> "Routine trait calibration"
                    },
                    traitDeltaSummary = driftSummary
                )
            ) + previous.shiftHistory).take(14)
        } else {
            previous.shiftHistory
        }

        val rawScore = (66.0 + min(18.0, pf * 7.0) + ((winRate - 0.50) * 26.0) + (heldClassCount * 3.0) - (recentLossStreak * 5.0))
            .roundToInt()
            .coerceIn(42, 99)

        val benchNote = if (heldClassCount >= 3) {
            "Cross-asset diversification across Crypto, Stocks & ETFs active • Score $rawScore/100."
        } else {
            "Score $rawScore/100 • Holding $heldClassCount/3 asset classes — diversification upside available across Crypto/Stocks/ETFs."
        }

        return previous.copy(
            mood = nextMood,
            moodIntensity = intensity,
            feelingReason = feeling,
            traits = updatedTraits,
            hasPersonalityAltered = altered,
            alterationHeadline = alterationHeadline,
            lastBenchmarkedScore = rawScore,
            benchmarkNotes = benchNote,
            evolutionCycles = previous.evolutionCycles + 1,
            preferredAssetMix = targetMix,
            shiftHistory = nextHistory,
            lastUpdatedMs = nowEpochMs
        )
    }

    /**
     * Evaluates Prometheus's current effectiveness against recent performance benchmarks
     * and self-adjusts any extreme trait drift so his adaptive moods improve efficiency.
     */
    fun reflectAndBenchmarkCheck(
        current: PrometheusPersonalityState,
        discipline: PrometheusDisciplineSnapshot,
        trades: List<TradeRecord>,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PrometheusPersonalityState {
        val evolved = evolvePersonality(
            previous = current,
            trades = trades,
            positions = positions,
            quotesMap = quotesMap,
            volAssessment = CrossAssetVolatilityAssessment(
                regime = discipline.crossAssetVolRegime,
                cryptoVolIndexPct = discipline.cryptoVolIndexPct,
                highBetaTechVolIndexPct = discipline.highBetaTechVolIndexPct,
                blendedCrossVolPct = discipline.crossAssetVolPct,
                volCapMultiplier = discipline.volCapMultiplier,
                maxPositionCapPctOfEquity = discipline.maxPositionCapPctOfEquity
            ),
            selfChallenge = discipline.selfChallenge,
            breakerTripped = discipline.activeGuardrails.any { it.contains("DRAWDOWN BREAKER") },
            nowEpochMs = nowEpochMs
        )

        // Benchmark adjustment: if slippage or correlation is hurting efficiency, gently raise patience & diversificationDrive
        val fillPenalty = discipline.fillQualityScore < 85
        val corrPenalty = discipline.correlationMultiplier < 0.90
        val adjustedTraits = evolved.traits.copy(
            patience = evolved.traits.patience + if (fillPenalty) 0.03 else 0.0,
            diversificationDrive = evolved.traits.diversificationDrive + if (corrPenalty) 0.04 else 0.01
        ).clamped()

        val scoreBonus = (if (!fillPenalty) 3 else -2) + (if (!corrPenalty) 3 else -2)
        val newScore = (evolved.lastBenchmarkedScore + scoreBonus).coerceIn(45, 99)
        val driftSummary = adjustedTraits.formatDriftHighlights(evolved.baselineTraits)

        return evolved.copy(
            traits = adjustedTraits,
            lastBenchmarkedScore = newScore,
            alterationHeadline = if (adjustedTraits.distanceFrom(evolved.baselineTraits) >= 0.03) {
                "Personality Shifted (${(adjustedTraits.distanceFrom(evolved.baselineTraits) * 100).roundToInt()}% drift): $driftSummary"
            } else {
                evolved.alterationHeadline
            },
            benchmarkNotes = "Self-benchmark ($newScore/100): Fill ${discipline.fillQualityScore}/100, Corr ${(discipline.correlationMultiplier * 100).roundToInt()}%, Target Mix ${evolved.preferredAssetMix.cryptoPct.roundToInt()}% Crypto / ${evolved.preferredAssetMix.stocksPct.roundToInt()}% Stocks / ${evolved.preferredAssetMix.etfsPct.roundToInt()}% ETFs.",
            preferredAssetMix = computeTargetMix(evolved.mood, adjustedTraits, discipline.crossAssetVolRegime),
            lastUpdatedMs = nowEpochMs
        )
    }

    /**
     * Prometheus's final gatekeeper decision for ANY order across Crypto, Stocks, and ETFs.
     * Adaptive moods steer sizing inside [0.65, 1.15] and veto marginal autonomous entries when defensive,
     * while always remaining subordinate to hard risk guardrails.
     */
    fun evaluatePersonalityOrderAuthority(
        symbol: String,
        fundingSource: BotFundingSource,
        personality: PrometheusPersonalityState,
        volRegime: CrossAssetVolRegime,
        confidence: Double = 0.68
    ): PrometheusPersonalityGateDecision {
        val clean = MarketCatalog.cleanSymbol(symbol)
        if (MarketCatalog.isStablecoinSymbol(clean)) {
            return PrometheusPersonalityGateDecision(
                mood = personality.mood,
                personalityMultiplier = 1.0,
                shouldVetoMarginalTrade = false,
                assetClassAlignmentNote = "Stablecoin reserve neutral",
                reason = "${personality.mood.emoji} ${personality.mood.displayTitle}: stablecoin liquidity pass."
            )
        }

        val isCrypto = MarketCatalog.isCryptoSymbol(clean)
        val isEtf = MarketCatalog.isEtfSymbol(clean)
        val traits = personality.traits

        val traitBoost = when {
            isEtf -> 1.0 + (traits.diversificationDrive - 0.50) * 0.20 + (traits.lossAversion - 0.50) * 0.10
            isCrypto -> 1.0 + (traits.boldness - 0.50) * 0.24 - (traits.lossAversion - 0.50) * 0.20
            else -> 1.0 + (traits.patience - 0.50) * 0.10 + (traits.momentumTrust - 0.50) * 0.14
        }

        val rawMult = (personality.mood.baseTiltMultiplier * traitBoost).coerceIn(0.65, 1.15)
        val isAutonomous = fundingSource != BotFundingSource.DESK
        val shouldVeto = isAutonomous && (
            (personality.mood == PrometheusMood.DEFENSIVE_GUARDIAN && isCrypto && confidence < 0.72) ||
                (personality.mood == PrometheusMood.WARY_SKEPTIC && volRegime == CrossAssetVolRegime.MACRO_SHOCK && !isEtf && confidence < 0.74)
            )

        val classLabel = when {
            isCrypto -> "Crypto"
            isEtf -> "ETF"
            else -> "Stock"
        }
        val alignmentNote = when {
            shouldVeto -> "Vetoed marginal $classLabel entry in ${personality.mood.shortBadge} posture"
            isEtf && personality.mood.isDefensive -> "Favored ETF ballast (+diversification tilt)"
            isCrypto && personality.mood == PrometheusMood.HIGH_CONVICTION_HUNTER -> "Pressed high-conviction Crypto setup"
            else -> "Balanced ${classLabel} sizing (${(rawMult * 100).roundToInt()}%)"
        }

        val reason = "${personality.mood.emoji} Prometheus [${personality.mood.displayTitle}]: $alignmentNote."
        return PrometheusPersonalityGateDecision(
            mood = personality.mood,
            personalityMultiplier = (rawMult * 1000.0).roundToInt() / 1000.0,
            shouldVetoMarginalTrade = shouldVeto,
            assetClassAlignmentNote = alignmentNote,
            reason = reason
        )
    }
}

object PrometheusPersonalityStore {
    private const val PREFS_NAME = "alphanode_prometheus_personality_prefs"
    private val cache = ConcurrentHashMap<String, PrometheusPersonalityState>()

    private fun keyFor(uid: String?): String = "personality_${SyncDiagnostics.scopeKeyForUid(uid)}"

    fun load(context: Context, uid: String?): PrometheusPersonalityState {
        val key = keyFor(uid)
        cache[key]?.let { return it }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null)
        val parsed = if (raw.isNullOrBlank()) {
            PrometheusPersonalityState()
        } else {
            decode(raw)
        }
        cache[key] = parsed
        return parsed
    }

    fun save(context: Context, state: PrometheusPersonalityState, uid: String?) {
        val key = keyFor(uid)
        cache[key] = state
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, encode(state))
            .apply()
    }

    fun clearCacheForTest(uid: String? = null) {
        if (uid == null) cache.clear() else cache.remove(keyFor(uid))
    }

    private fun encode(s: PrometheusPersonalityState): String {
        val obj = JSONObject()
        obj.put("mood", s.mood.id)
        obj.put("intensity", s.moodIntensity)
        obj.put("feeling", s.feelingReason)
        obj.put("altered", s.hasPersonalityAltered)
        obj.put("altHeadline", s.alterationHeadline)
        obj.put("benchScore", s.lastBenchmarkedScore)
        obj.put("benchNotes", s.benchmarkNotes)
        obj.put("cycles", s.evolutionCycles)
        obj.put("updatedMs", s.lastUpdatedMs)

        obj.put("traits", JSONObject().apply {
            put("b", s.traits.boldness)
            put("p", s.traits.patience)
            put("d", s.traits.diversificationDrive)
            put("l", s.traits.lossAversion)
            put("m", s.traits.momentumTrust)
        })
        obj.put("baseline", JSONObject().apply {
            put("b", s.baselineTraits.boldness)
            put("p", s.baselineTraits.patience)
            put("d", s.baselineTraits.diversificationDrive)
            put("l", s.baselineTraits.lossAversion)
            put("m", s.baselineTraits.momentumTrust)
        })
        obj.put("mix", JSONObject().apply {
            put("c", s.preferredAssetMix.cryptoPct)
            put("s", s.preferredAssetMix.stocksPct)
            put("e", s.preferredAssetMix.etfsPct)
        })
        val histArr = JSONArray()
        for (ev in s.shiftHistory.take(14)) {
            histArr.put(JSONObject().apply {
                put("ts", ev.timestampMs)
                put("from", ev.fromMood.id)
                put("to", ev.toMood.id)
                put("trig", ev.triggerSummary)
                put("delta", ev.traitDeltaSummary)
            })
        }
        obj.put("history", histArr)
        return obj.toString()
    }

    private fun decode(raw: String): PrometheusPersonalityState {
        return try {
            val obj = JSONObject(raw)
            val tObj = obj.optJSONObject("traits")
            val bObj = obj.optJSONObject("baseline")
            val mObj = obj.optJSONObject("mix")
            val histArr = obj.optJSONArray("history")
            val history = buildList {
                if (histArr != null) {
                    for (i in 0 until histArr.length()) {
                        val item = histArr.optJSONObject(i) ?: continue
                        add(
                            PersonalityShiftEvent(
                                timestampMs = item.optLong("ts", 0L),
                                fromMood = PrometheusMood.fromId(item.optString("from")),
                                toMood = PrometheusMood.fromId(item.optString("to")),
                                triggerSummary = item.optString("trig", ""),
                                traitDeltaSummary = item.optString("delta", "")
                            )
                        )
                    }
                }
            }
            PrometheusPersonalityState(
                mood = PrometheusMood.fromId(obj.optString("mood")),
                moodIntensity = obj.optInt("intensity", 62),
                feelingReason = obj.optString("feeling", PrometheusPersonalityState().feelingReason),
                traits = PrometheusPersonalityTraits(
                    boldness = tObj?.optDouble("b", 0.50) ?: 0.50,
                    patience = tObj?.optDouble("p", 0.50) ?: 0.50,
                    diversificationDrive = tObj?.optDouble("d", 0.50) ?: 0.50,
                    lossAversion = tObj?.optDouble("l", 0.50) ?: 0.50,
                    momentumTrust = tObj?.optDouble("m", 0.50) ?: 0.50
                ).clamped(),
                baselineTraits = PrometheusPersonalityTraits(
                    boldness = bObj?.optDouble("b", 0.50) ?: 0.50,
                    patience = bObj?.optDouble("p", 0.50) ?: 0.50,
                    diversificationDrive = bObj?.optDouble("d", 0.50) ?: 0.50,
                    lossAversion = bObj?.optDouble("l", 0.50) ?: 0.50,
                    momentumTrust = bObj?.optDouble("m", 0.50) ?: 0.50
                ).clamped(),
                hasPersonalityAltered = obj.optBoolean("altered", false),
                alterationHeadline = obj.optString("altHeadline", PrometheusPersonalityState().alterationHeadline),
                lastBenchmarkedScore = obj.optInt("benchScore", 82),
                benchmarkNotes = obj.optString("benchNotes", PrometheusPersonalityState().benchmarkNotes),
                evolutionCycles = obj.optInt("cycles", 0),
                preferredAssetMix = AssetClassMixTarget(
                    cryptoPct = mObj?.optDouble("c", 34.0) ?: 34.0,
                    stocksPct = mObj?.optDouble("s", 36.0) ?: 36.0,
                    etfsPct = mObj?.optDouble("e", 30.0) ?: 30.0
                ).normalized(),
                shiftHistory = history,
                lastUpdatedMs = obj.optLong("updatedMs", 0L)
            )
        } catch (_: Exception) {
            PrometheusPersonalityState()
        }
    }
}
