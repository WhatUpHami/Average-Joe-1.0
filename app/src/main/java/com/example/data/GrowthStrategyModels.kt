package com.example.data

import android.content.Context

enum class GrowthTimeframeCategory(
    val id: String,
    val label: String
) {
    SHORT_TERM("SHORT_TERM", "SHORT-TERM GROWTH"),
    LONG_TERM("LONG_TERM", "LONG-TERM GROWTH")
}

enum class GrowthHorizonOption(
    val id: String,
    val label: String,
    val shortBadge: String,
    val category: GrowthTimeframeCategory,
    val mlpHorizonBars: Int,
    val epochs: Int,
    val stopMult: Double,
    val targetMult: Double,
    val shortWeight: Double,
    val longWeight: Double,
    val aiGuidance: String
) {
    ULTRA_SHORT_SCALP(
        id = "ULTRA_SHORT_SCALP",
        label = "1m-15m Turbo Scalp",
        shortBadge = "SHORT • 1m-15m",
        category = GrowthTimeframeCategory.SHORT_TERM,
        mlpHorizonBars = 2,
        epochs = 30,
        stopMult = 0.72,
        targetMult = 0.85,
        shortWeight = 0.88,
        longWeight = 0.12,
        aiGuidance = "Focus on 1m-15m microstructure, orderflow volume surge, tight stops, and rapid mean-reversion/breakout scalps."
    ),
    INTRADAY_SWING(
        id = "INTRADAY_SWING",
        label = "15m-4h Intraday Wave",
        shortBadge = "SHORT • 15m-4h",
        category = GrowthTimeframeCategory.SHORT_TERM,
        mlpHorizonBars = 4,
        epochs = 34,
        stopMult = 0.90,
        targetMult = 1.05,
        shortWeight = 0.76,
        longWeight = 0.24,
        aiGuidance = "Prioritize intraday EMA-12/26 momentum waves, RSI pullback entries, and session continuity."
    ),
    SHORT_BREAKOUT_CAPTURE(
        id = "SHORT_BREAKOUT_CAPTURE",
        label = "1-5d Catalyst Breakout",
        shortBadge = "SHORT • 1-5d",
        category = GrowthTimeframeCategory.SHORT_TERM,
        mlpHorizonBars = 6,
        epochs = 36,
        stopMult = 1.00,
        targetMult = 1.25,
        shortWeight = 0.65,
        longWeight = 0.35,
        aiGuidance = "Capture 1-to-5 day catalyst and range expansions with asymmetric reward-to-risk and trailing profit protection."
    ),
    MEDIUM_TREND_COMPOUNDER(
        id = "MEDIUM_TREND_COMPOUNDER",
        label = "2-8w Trend Expansion",
        shortBadge = "LONG • 2-8w",
        category = GrowthTimeframeCategory.LONG_TERM,
        mlpHorizonBars = 8,
        epochs = 38,
        stopMult = 1.25,
        targetMult = 1.65,
        shortWeight = 0.35,
        longWeight = 0.65,
        aiGuidance = "Ride 2-to-8 week structural uptrends anchored above SMA-50, tolerating normal pullbacks for larger swing targets."
    ),
    SECULAR_AI_GROWTH(
        id = "SECULAR_AI_GROWTH",
        label = "3-12m Secular Growth",
        shortBadge = "LONG • 3-12m",
        category = GrowthTimeframeCategory.LONG_TERM,
        mlpHorizonBars = 10,
        epochs = 40,
        stopMult = 1.45,
        targetMult = 2.10,
        shortWeight = 0.20,
        longWeight = 0.80,
        aiGuidance = "Prioritize multi-quarter secular growth leaders (AI compute, cloud moats, L1 adoption) over short-term chop."
    ),
    DEEP_VALUE_COMPOUNDER(
        id = "DEEP_VALUE_COMPOUNDER",
        label = "1-3y Value Compounder",
        shortBadge = "LONG • 1-3y",
        category = GrowthTimeframeCategory.LONG_TERM,
        mlpHorizonBars = 12,
        epochs = 44,
        stopMult = 1.65,
        targetMult = 2.65,
        shortWeight = 0.12,
        longWeight = 0.88,
        aiGuidance = "Accumulate durable moat franchises and core digital assets at attractive long-horizon asymmetry for 1-3 year compounding."
    );

    companion object {
        fun fromId(id: String?, fallback: GrowthHorizonOption = SHORT_BREAKOUT_CAPTURE): GrowthHorizonOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: fallback
    }
}

object GrowthHorizonPreferences {
    private const val PREFS_NAME = "alphanode_growth_horizon_prefs"
    private const val KEY_DESK_HORIZON = "desk_growth_horizon"
    private const val KEY_EXPERT_HORIZON = "expert_growth_horizon"
    private const val KEY_CRYPTO_HORIZON = "crypto_growth_horizon"

    fun getDeskHorizon(context: Context): GrowthHorizonOption {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DESK_HORIZON, GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE.id)
        return GrowthHorizonOption.fromId(raw, GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE)
    }

    fun setDeskHorizon(context: Context, option: GrowthHorizonOption) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DESK_HORIZON, option.id)
            .apply()
    }

    fun getExpertBotHorizon(context: Context): GrowthHorizonOption {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EXPERT_HORIZON, GrowthHorizonOption.SECULAR_AI_GROWTH.id)
        return GrowthHorizonOption.fromId(raw, GrowthHorizonOption.SECULAR_AI_GROWTH)
    }

    fun setExpertBotHorizon(context: Context, option: GrowthHorizonOption) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EXPERT_HORIZON, option.id)
            .apply()
    }

    fun getCryptoBotHorizon(context: Context): GrowthHorizonOption {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CRYPTO_HORIZON, GrowthHorizonOption.ULTRA_SHORT_SCALP.id)
        return GrowthHorizonOption.fromId(raw, GrowthHorizonOption.ULTRA_SHORT_SCALP)
    }

    fun setCryptoBotHorizon(context: Context, option: GrowthHorizonOption) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CRYPTO_HORIZON, option.id)
            .apply()
    }
}
