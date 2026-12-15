package com.example.data

import android.content.Context
import com.example.util.TimeFmt
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

data class GoogleAccountBackupStatus(
    val userId: String,
    val userEmail: String,
    val lastSavedLabel: String,
    val lastSavedEpochMs: Long,
    val totalBackupsCount: Int
)

object GoogleAccountBackupManager {
    private const val PREF_PREFIX = "google_account_backup_vault_"

    private fun prefsForUid(context: Context, uid: String) =
        context.applicationContext.getSharedPreferences("$PREF_PREFIX${uid.ifBlank { "default" }}", Context.MODE_PRIVATE)

    fun saveAllSettingsForCurrentGoogleAccount(
        context: Context,
        cryptoConfig: CryptoFastBotConfig,
        profitBotEnabled: Boolean,
        activeInvestorId: String,
        profitBotUnconstrained: Boolean,
        profitBotAggression: BotAggressionLevel,
        profitBotMode: ExpertBotMode,
        deskGrowthHorizon: GrowthHorizonOption,
        expertGrowthHorizon: GrowthHorizonOption,
        cryptoGrowthHorizon: GrowthHorizonOption,
        fullAiControlEnabled: Boolean
    ): GoogleAccountBackupStatus {
        val currentUser = Firebase.auth.currentUser
        val uid = currentUser?.uid ?: "default_user"
        val email = currentUser?.email ?: currentUser?.displayName ?: "Google Cloud Account"
        val prefs = prefsForUid(context, uid)
        val nowMs = System.currentTimeMillis()
        val timeLabel = "${TimeFmt.date()} ${TimeFmt.time()}"
        val nextCount = prefs.getInt("backup_count", 0) + 1

        prefs.edit()
            .putBoolean("has_saved_backup", true)
            .putString("user_id", uid)
            .putString("user_email", email)
            .putString("last_saved_label", timeLabel)
            .putLong("last_saved_epoch_ms", nowMs)
            .putInt("backup_count", nextCount)
            // Crypto Bot config
            .putBoolean("crypto_enabled", cryptoConfig.enabled)
            .putInt("crypto_cadence_sec", cryptoConfig.cadenceSec)
            .putString("crypto_strategy", cryptoConfig.strategy.id)
            .putString("crypto_aggression", cryptoConfig.aggression.id)
            .putString("crypto_horizon", cryptoConfig.tradeHorizon.id)
            .putString("crypto_hold_mode", cryptoConfig.holdMode.id)
            .putBoolean("crypto_allow_long", cryptoConfig.allowLongTrades)
            .putFloat("crypto_order_size_usd", cryptoConfig.orderSizeUsd.toFloat())
            .putFloat("crypto_tp_pct", cryptoConfig.takeProfitPct.toFloat())
            .putFloat("crypto_trail_pct", cryptoConfig.trailingStopPct.toFloat())
            .putString("crypto_pairs_csv", cryptoConfig.selectedPairs.joinToString(","))
            // Expert Profit Bot config
            .putBoolean("profit_bot_enabled", profitBotEnabled)
            .putString("active_investor_id", activeInvestorId)
            .putBoolean("profit_bot_unconstrained", profitBotUnconstrained)
            .putString("profit_bot_aggression", profitBotAggression.id)
            .putString("profit_bot_mode", profitBotMode.id)
            // Growth Horizons & AI Control
            .putString("desk_growth_horizon", deskGrowthHorizon.id)
            .putString("expert_growth_horizon", expertGrowthHorizon.id)
            .putString("crypto_growth_horizon", cryptoGrowthHorizon.id)
            .putBoolean("full_ai_control_enabled", fullAiControlEnabled)
            .apply()

        // Also keep active device preferences in sync (scoped per Google UID)
        CryptoFastBotPreferences.save(context, cryptoConfig, uid)
        ProfitFirstBotPreferences.setBotEnabled(context, profitBotEnabled, uid)
        ProfitFirstBotPreferences.setActiveInvestorId(context, activeInvestorId, uid)
        ProfitFirstBotPreferences.setUnconstrainedMode(context, profitBotUnconstrained, uid)
        ProfitFirstBotPreferences.setAggression(context, profitBotAggression, uid)
        ProfitFirstBotPreferences.setBotMode(context, profitBotMode, uid)
        AiFullControlPreferences.setFullControlEnabled(context, fullAiControlEnabled, uid)

        return GoogleAccountBackupStatus(
            userId = uid,
            userEmail = email,
            lastSavedLabel = timeLabel,
            lastSavedEpochMs = nowMs,
            totalBackupsCount = nextCount
        )
    }

    fun restoreSettingsForCurrentGoogleAccount(context: Context): Boolean {
        val currentUser = Firebase.auth.currentUser ?: return false
        val uid = currentUser.uid
        val prefs = prefsForUid(context, uid)
        if (!prefs.getBoolean("has_saved_backup", false)) return false

        val rawCsv = prefs.getString("crypto_pairs_csv", null)
        val pairs = if (rawCsv.isNullOrBlank()) {
            CryptoFastBotConfig.DEFAULT_PAIRS
        } else {
            rawCsv.split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }.toSet()
                .ifEmpty { CryptoFastBotConfig.DEFAULT_PAIRS }
        }

        val restoredCryptoConfig = CryptoFastBotConfig(
            enabled = prefs.getBoolean("crypto_enabled", true),
            cadenceSec = prefs.getInt("crypto_cadence_sec", 30).coerceIn(10, 60),
            strategy = CryptoBotStrategy.fromId(prefs.getString("crypto_strategy", CryptoBotStrategy.SCALP_BREAKOUT.id) ?: ""),
            aggression = BotAggressionLevel.fromId(prefs.getString("crypto_aggression", BotAggressionLevel.BALANCED.id)),
            tradeHorizon = CryptoTradeHorizon.fromId(prefs.getString("crypto_horizon", CryptoTradeHorizon.INSTANT_SCALP.id) ?: ""),
            holdMode = CryptoHoldMode.fromId(prefs.getString("crypto_hold_mode", CryptoHoldMode.HYBRID_AUTO.id)),
            allowLongTrades = prefs.getBoolean("crypto_allow_long", true),
            orderSizeUsd = prefs.getFloat("crypto_order_size_usd", 35.0f).toDouble().coerceIn(5.0, 1000.0),
            takeProfitPct = prefs.getFloat("crypto_tp_pct", 1.8f).toDouble().coerceIn(0.4, 25.0),
            trailingStopPct = prefs.getFloat("crypto_trail_pct", 1.2f).toDouble().coerceIn(0.3, 15.0),
            selectedPairs = pairs
        )
        CryptoFastBotPreferences.save(context, restoredCryptoConfig, uid)

        ProfitFirstBotPreferences.setBotEnabled(context, prefs.getBoolean("profit_bot_enabled", true), uid)
        prefs.getString("active_investor_id", null)?.let {
            ProfitFirstBotPreferences.setActiveInvestorId(context, it, uid)
        }
        ProfitFirstBotPreferences.setUnconstrainedMode(context, prefs.getBoolean("profit_bot_unconstrained", true), uid)
        ProfitFirstBotPreferences.setAggression(
            context,
            BotAggressionLevel.fromId(prefs.getString("profit_bot_aggression", BotAggressionLevel.BALANCED.id)),
            uid
        )
        ProfitFirstBotPreferences.setBotMode(
            context,
            ExpertBotMode.fromId(prefs.getString("profit_bot_mode", ExpertBotMode.ALPHA_ROTATOR.id)),
            uid
        )
        AiFullControlPreferences.setFullControlEnabled(context, prefs.getBoolean("full_ai_control_enabled", true), uid)
        return true
    }

    fun getLatestBackupStatus(context: Context): GoogleAccountBackupStatus {
        val currentUser = Firebase.auth.currentUser
        val uid = currentUser?.uid ?: "default_user"
        val email = currentUser?.email ?: currentUser?.displayName ?: "Google Cloud Account"
        val prefs = prefsForUid(context, uid)
        return GoogleAccountBackupStatus(
            userId = uid,
            userEmail = prefs.getString("user_email", email) ?: email,
            lastSavedLabel = prefs.getString("last_saved_label", "Auto-Synced to Google Cloud") ?: "Auto-Synced to Google Cloud",
            lastSavedEpochMs = prefs.getLong("last_saved_epoch_ms", System.currentTimeMillis()),
            totalBackupsCount = prefs.getInt("backup_count", 1)
        )
    }
}
