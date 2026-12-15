package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared trade aggression profiles used across both the Fast Crypto Bot
 * and the Experts Profit-First Deep Learning Bot.
 */
enum class BotAggressionLevel(
    val id: String,
    val label: String,
    val subtitle: String,
    val badgeTag: String,
    val scoreThresholdOffset: Double,
    val sizeMultiplier: Double,
    val maxTradesPerSweep: Int,
    val capitalDeployPct: Double,
    val trailWidthMultiplier: Double,
    val takeProfitMultiplier: Double
) {
    CONSERVATIVE(
        id = "CONSERVATIVE",
        label = "CONSERVATIVE",
        subtitle = "Safe Shield • High certainty, tight stops",
        badgeTag = "SAFE",
        scoreThresholdOffset = 9.0,
        sizeMultiplier = 0.70,
        maxTradesPerSweep = 1,
        capitalDeployPct = 0.45,
        trailWidthMultiplier = 0.80,
        takeProfitMultiplier = 0.75
    ),
    BALANCED(
        id = "BALANCED",
        label = "BALANCED",
        subtitle = "Steady Alpha • Optimal R:R growth",
        badgeTag = "STD",
        scoreThresholdOffset = 0.0,
        sizeMultiplier = 1.00,
        maxTradesPerSweep = 1,
        capitalDeployPct = 0.72,
        trailWidthMultiplier = 1.00,
        takeProfitMultiplier = 1.00
    ),
    AGGRESSIVE(
        id = "AGGRESSIVE",
        label = "AGGRESSIVE",
        subtitle = "High Alpha • Faster entries, bigger legs",
        badgeTag = "HIGH",
        scoreThresholdOffset = -7.0,
        sizeMultiplier = 1.45,
        maxTradesPerSweep = 2,
        capitalDeployPct = 0.88,
        trailWidthMultiplier = 1.35,
        takeProfitMultiplier = 1.45
    ),
    TURBO_MAX(
        id = "TURBO_MAX",
        label = "TURBO MAX",
        subtitle = "Max Aggression • Multi-pair rapid fire",
        badgeTag = "TURBO",
        scoreThresholdOffset = -13.0,
        sizeMultiplier = 2.00,
        maxTradesPerSweep = 3,
        capitalDeployPct = 0.96,
        trailWidthMultiplier = 1.65,
        takeProfitMultiplier = 1.85
    );

    companion object {
        fun fromId(id: String?): BotAggressionLevel =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Expert Profit-First Bot tactical strategy archetypes.
 */
enum class ExpertBotMode(
    val id: String,
    val label: String,
    val description: String
) {
    ALPHA_ROTATOR(
        id = "ALPHA_ROTATOR",
        label = "ALPHA ROTATOR",
        description = "Rotates out of weak/bearish laggards into #1 DL + Profit Score leaders."
    ),
    DIP_ACCUMULATOR(
        id = "DIP_ACCUMULATOR",
        label = "DIP BUYER",
        description = "Hunts oversold RSI dips inside elite investor baskets to lower cost basis."
    ),
    MOMENTUM_SURGE(
        id = "MOMENTUM_SURGE",
        label = "SURGE RIDER",
        description = "Targets highest 1m/24h velocity & volume spikes for rapid breakout compounding."
    ),
    BASKET_REBALANCER(
        id = "BASKET_REBALANCER",
        label = "BASKET SYNC",
        description = "Rebalances proportionally to target weights while filtering negative DL signals."
    );

    companion object {
        fun fromId(id: String?): ExpertBotMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ALPHA_ROTATOR
    }
}

enum class InAppNotificationChannel(
    val title: String,
    val description: String
) {
    ASK_AI(
        title = "Ask AI & Gemini Screener Popups",
        description = "Popup reports for Ask AI ticker checks, Portfolio AI cycles, and Top 10 screener"
    ),
    ORDER_FILLS(
        title = "Order Fills, Trailing Stops & Crypto Exchange",
        description = "Popups when buys, sells, trailing stops, or cash-to-crypto exchanges fill"
    ),
    CRYPTO_BOT(
        title = "Fast Crypto Bot Popups",
        description = "In-app popups when the Crypto Bot scans or fires scalp orders"
    ),
    EXPERT_BOT(
        title = "Experts Profit Bot Popups",
        description = "In-app popups when the Profit-First Expert Bot scans or rotates assets"
    ),
    PRICE_ALERTS(
        title = "Price & RSI Alert Popups",
        description = "In-app popups when custom price or RSI crossing targets trigger"
    ),
    EX_DIVIDEND(
        title = "Dividend Ex-Date Calendar Alerts",
        description = "Automatic cutoff alerts before held & watchlist stocks go ex-dividend"
    ),
    RISK_AND_ERRORS(
        title = "Risk Guards, Order Rejects & Kraken Errors",
        description = "Security lock warnings, daily loss cap alerts, and Kraken API error notices"
    ),
    SYSTEM_SETTINGS(
        title = "System Settings, Risk Rules & 24/7 Service",
        description = "Confirmations for saved guardrails, paper account resets, and 24/7 engine toggles"
    )
}

data class NotificationPreferences(
    val masterInAppPopups: Boolean = true,
    val askAiPopups: Boolean = true,
    val orderFillPopups: Boolean = true,
    val cryptoBotPopups: Boolean = true,
    val expertBotPopups: Boolean = true,
    val priceAlertPopups: Boolean = true,
    val exDividendPopups: Boolean = true,
    val riskAndErrorPopups: Boolean = true,
    val systemAndSettingsPopups: Boolean = true,
    val topNotificationBanner: Boolean = true,
    val androidPushTradeFills: Boolean = true,
    val androidPushPriceAlerts: Boolean = true,
    val androidPushRiskGuards: Boolean = true,
    val autoExDivAlertsEnabled: Boolean = true,
    val exDivLeadWindowDays: Int = 7,
    val androidPushExDivAlerts: Boolean = true
) {
    fun enabledInAppPopupChannelCount(): Int {
        if (!masterInAppPopups) return 0
        var count = 0
        if (askAiPopups) count++
        if (orderFillPopups) count++
        if (cryptoBotPopups) count++
        if (expertBotPopups) count++
        if (priceAlertPopups) count++
        if (exDividendPopups) count++
        if (riskAndErrorPopups) count++
        if (systemAndSettingsPopups) count++
        return count
    }

    fun isChannelEnabled(channel: InAppNotificationChannel): Boolean = when (channel) {
        InAppNotificationChannel.ASK_AI -> askAiPopups
        InAppNotificationChannel.ORDER_FILLS -> orderFillPopups
        InAppNotificationChannel.CRYPTO_BOT -> cryptoBotPopups
        InAppNotificationChannel.EXPERT_BOT -> expertBotPopups
        InAppNotificationChannel.PRICE_ALERTS -> priceAlertPopups
        InAppNotificationChannel.EX_DIVIDEND -> exDividendPopups
        InAppNotificationChannel.RISK_AND_ERRORS -> riskAndErrorPopups
        InAppNotificationChannel.SYSTEM_SETTINGS -> systemAndSettingsPopups
    }

    fun withChannel(channel: InAppNotificationChannel, enabled: Boolean): NotificationPreferences =
        when (channel) {
            InAppNotificationChannel.ASK_AI -> copy(askAiPopups = enabled)
            InAppNotificationChannel.ORDER_FILLS -> copy(orderFillPopups = enabled)
            InAppNotificationChannel.CRYPTO_BOT -> copy(cryptoBotPopups = enabled)
            InAppNotificationChannel.EXPERT_BOT -> copy(expertBotPopups = enabled)
            InAppNotificationChannel.PRICE_ALERTS -> copy(priceAlertPopups = enabled)
            InAppNotificationChannel.EX_DIVIDEND -> copy(exDividendPopups = enabled)
            InAppNotificationChannel.RISK_AND_ERRORS -> copy(riskAndErrorPopups = enabled)
            InAppNotificationChannel.SYSTEM_SETTINGS -> copy(systemAndSettingsPopups = enabled)
        }
}

object NotificationPreferencesStore {
    private const val PREFS_NAME = "averagejoetrading_notification_prefs"

    private const val KEY_MASTER_POPUPS = "master_in_app_popups"
    private const val KEY_ASK_AI = "ask_ai_popups"
    private const val KEY_ORDER_FILLS = "order_fill_popups"
    private const val KEY_CRYPTO_BOT = "crypto_bot_popups"
    private const val KEY_EXPERT_BOT = "expert_bot_popups"
    private const val KEY_PRICE_ALERTS = "price_alert_popups"
    private const val KEY_EX_DIVIDEND = "ex_dividend_popups"
    private const val KEY_RISK_ERRORS = "risk_error_popups"
    private const val KEY_SYSTEM_SETTINGS = "system_settings_popups"
    private const val KEY_TOP_BANNER = "top_notification_banner"
    private const val KEY_PUSH_FILLS = "android_push_fills"
    private const val KEY_PUSH_ALERTS = "android_push_alerts"
    private const val KEY_PUSH_RISK = "android_push_risk"
    private const val KEY_AUTO_EXDIV_ENABLED = "auto_ex_div_alerts_enabled"
    private const val KEY_EXDIV_LEAD_DAYS = "ex_div_lead_window_days"
    private const val KEY_PUSH_EXDIV = "android_push_ex_div"

    private val _state = MutableStateFlow(NotificationPreferences())
    val state: StateFlow<NotificationPreferences> = _state.asStateFlow()

    fun init(context: Context): NotificationPreferences {
        val loaded = load(context)
        _state.value = loaded
        return loaded
    }

    fun load(context: Context): NotificationPreferences {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationPreferences(
            masterInAppPopups = prefs.getBoolean(KEY_MASTER_POPUPS, true),
            askAiPopups = prefs.getBoolean(KEY_ASK_AI, true),
            orderFillPopups = prefs.getBoolean(KEY_ORDER_FILLS, true),
            cryptoBotPopups = prefs.getBoolean(KEY_CRYPTO_BOT, true),
            expertBotPopups = prefs.getBoolean(KEY_EXPERT_BOT, true),
            priceAlertPopups = prefs.getBoolean(KEY_PRICE_ALERTS, true),
            exDividendPopups = prefs.getBoolean(KEY_EX_DIVIDEND, true),
            riskAndErrorPopups = prefs.getBoolean(KEY_RISK_ERRORS, true),
            systemAndSettingsPopups = prefs.getBoolean(KEY_SYSTEM_SETTINGS, true),
            topNotificationBanner = prefs.getBoolean(KEY_TOP_BANNER, true),
            androidPushTradeFills = prefs.getBoolean(KEY_PUSH_FILLS, true),
            androidPushPriceAlerts = prefs.getBoolean(KEY_PUSH_ALERTS, true),
            androidPushRiskGuards = prefs.getBoolean(KEY_PUSH_RISK, true),
            autoExDivAlertsEnabled = prefs.getBoolean(KEY_AUTO_EXDIV_ENABLED, true),
            exDivLeadWindowDays = prefs.getInt(KEY_EXDIV_LEAD_DAYS, 7).coerceIn(1, 30),
            androidPushExDivAlerts = prefs.getBoolean(KEY_PUSH_EXDIV, true)
        )
    }

    fun save(context: Context, prefsData: NotificationPreferences) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MASTER_POPUPS, prefsData.masterInAppPopups)
            .putBoolean(KEY_ASK_AI, prefsData.askAiPopups)
            .putBoolean(KEY_ORDER_FILLS, prefsData.orderFillPopups)
            .putBoolean(KEY_CRYPTO_BOT, prefsData.cryptoBotPopups)
            .putBoolean(KEY_EXPERT_BOT, prefsData.expertBotPopups)
            .putBoolean(KEY_PRICE_ALERTS, prefsData.priceAlertPopups)
            .putBoolean(KEY_EX_DIVIDEND, prefsData.exDividendPopups)
            .putBoolean(KEY_RISK_ERRORS, prefsData.riskAndErrorPopups)
            .putBoolean(KEY_SYSTEM_SETTINGS, prefsData.systemAndSettingsPopups)
            .putBoolean(KEY_TOP_BANNER, prefsData.topNotificationBanner)
            .putBoolean(KEY_PUSH_FILLS, prefsData.androidPushTradeFills)
            .putBoolean(KEY_PUSH_ALERTS, prefsData.androidPushPriceAlerts)
            .putBoolean(KEY_PUSH_RISK, prefsData.androidPushRiskGuards)
            .putBoolean(KEY_AUTO_EXDIV_ENABLED, prefsData.autoExDivAlertsEnabled)
            .putInt(KEY_EXDIV_LEAD_DAYS, prefsData.exDivLeadWindowDays.coerceIn(1, 30))
            .putBoolean(KEY_PUSH_EXDIV, prefsData.androidPushExDivAlerts)
            .apply()
        _state.value = prefsData
    }

    fun update(context: Context, transform: (NotificationPreferences) -> NotificationPreferences): NotificationPreferences {
        val current = _state.value
        val next = transform(current)
        save(context, next)
        return next
    }

    fun resolveChannel(categoryTag: String): InAppNotificationChannel {
        val tag = categoryTag.uppercase()
        return when {
            tag.contains("CRYPTO BOT") -> InAppNotificationChannel.CRYPTO_BOT
            tag.contains("PROFIT BOT") -> InAppNotificationChannel.EXPERT_BOT
            tag.contains("EX-DIVIDEND") || tag.contains("EX_DIV") || tag.contains("DIVIDEND ALERT") ->
                InAppNotificationChannel.EX_DIVIDEND
            tag.contains("PRICE ALERT") -> InAppNotificationChannel.PRICE_ALERTS
            tag.contains("GEMINI") ||
                tag.contains("ASK AI") ||
                tag.contains("PORTFOLIO AI") ||
                tag.contains("SCREENER") ||
                tag.contains("DL FALLBACK") ||
                tag.contains("AI NOTICE") -> InAppNotificationChannel.ASK_AI
            tag.contains("RISK GUARD") ||
                tag.contains("SECURITY GUARD") ||
                tag.contains("ORDER GUARD") ||
                tag.contains("ORDER NOTE") ||
                tag.contains("KRAKEN ERROR") ||
                tag.contains("KRAKEN SYNC") ||
                tag.contains("KRAKEN EXCHANGE") -> InAppNotificationChannel.RISK_AND_ERRORS
            tag.contains("SYSTEM SETTINGS") ||
                tag.contains("RISK RULES") ||
                tag.contains("PAPER ACCOUNT") ||
                tag.contains("24/7") -> InAppNotificationChannel.SYSTEM_SETTINGS
            else -> InAppNotificationChannel.ORDER_FILLS
        }
    }

    fun shouldShowPopup(prefs: NotificationPreferences, categoryTag: String): Boolean {
        if (!prefs.masterInAppPopups) return false
        val channel = resolveChannel(categoryTag)
        return prefs.isChannelEnabled(channel)
    }
}
