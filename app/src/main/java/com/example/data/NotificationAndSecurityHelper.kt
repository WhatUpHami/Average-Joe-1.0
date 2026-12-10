package com.example.data

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.R
import java.io.File
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

object FormatUtils {
    fun formatCurrency(amountUsd: Double, currency: SupportedCurrency, fxRates: Map<String, Double>): String {
        val rate = fxRates[currency.code] ?: currency.defaultRatePerUsd
        val converted = amountUsd * rate
        return if (currency == SupportedCurrency.JPY) {
            "${currency.symbol}${"%,.0f".format(Locale.US, converted)}"
        } else {
            "${currency.symbol}${"%,.2f".format(Locale.US, converted)}"
        }
    }

    fun formatSignedCurrency(amountUsd: Double, currency: SupportedCurrency, fxRates: Map<String, Double>): String {
        val rate = fxRates[currency.code] ?: currency.defaultRatePerUsd
        val converted = amountUsd * rate
        val sign = if (converted >= 0.0) "+" else "-"
        val absVal = abs(converted)
        return if (currency == SupportedCurrency.JPY) {
            "$sign${currency.symbol}${"%,.0f".format(Locale.US, absVal)}"
        } else {
            "$sign${currency.symbol}${"%,.2f".format(Locale.US, absVal)}"
        }
    }

    fun formatPriceUsd(price: Double): String {
        return when {
            price >= 100.0 -> "$${"%,.2f".format(Locale.US, price)}"
            price >= 1.0 -> "$${"%,.3f".format(Locale.US, price)}"
            price >= 0.01 -> "$${"%,.5f".format(Locale.US, price)}"
            else -> "$${"%,.7f".format(Locale.US, price)}"
        }
    }

    fun formatUnits(units: Double): String {
        val rounded = units.roundToLong()
        return if (abs(units - rounded) < 1e-8) {
            rounded.toString()
        } else {
            "%.6f".format(Locale.US, units).trimEnd('0').trimEnd('.')
        }
    }

    fun formatCompactVolume(volume: Double): String {
        val v = maxOf(0.0, volume)
        return when {
            v >= 1_000_000_000.0 -> "${"%.2f".format(Locale.US, v / 1_000_000_000.0)}B"
            v >= 1_000_000.0 -> "${"%.2f".format(Locale.US, v / 1_000_000.0)}M"
            v >= 1_000.0 -> "${"%.1f".format(Locale.US, v / 1_000.0)}K"
            v >= 1.0 -> "%,.0f".format(Locale.US, v)
            v > 0.0 -> "%.3f".format(Locale.US, v)
            else -> "0"
        }
    }
}

object AlertNotificationHelper {
    private const val CHANNEL_ID = "alphanode_trading_alerts"
    private const val CHANNEL_NAME = "AverageJoeTrading Alerts"
    private val nextNotificationId = java.util.concurrent.atomic.AtomicInteger(1000)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time notifications for order fills, trailing stops, and price/RSI alerts"
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendNotification(context: Context, title: String, message: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }
        builder.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(64))
            .setContentText(message.take(200))
            .setStyle(android.app.Notification.BigTextStyle().bigText(message.take(400)))
            .setAutoCancel(true)

        val notifId = nextNotificationId.getAndIncrement()
        mgr.notify(notifId, builder.build())
    }
}

object BiometricSecurityHelper {
    private const val PREFS_NAME = "alphanode_security_prefs"
    private const val KEY_PIN_PREFIX = "trading_desk_pin_"

    private fun resolvePinKey(uid: String?): String {
        val effectiveUid = uid?.takeIf { it.isNotBlank() }
            ?: runCatching { com.google.firebase.Firebase.auth.currentUser?.uid }.getOrNull()
        return KEY_PIN_PREFIX + SyncDiagnostics.scopeKeyForUid(effectiveUid)
    }

    fun isHardwareBiometricAvailable(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(BiometricManager::class.java)
                bm?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                km?.isKeyguardSecure == true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getSavedPin(context: Context, uid: String? = null): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(resolvePinKey(uid), "2468") ?: "2468"
    }

    fun savePin(context: Context, newPin: String, uid: String? = null) {
        val cleaned = newPin.filter { it.isDigit() }.take(6).ifBlank { "2468" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(resolvePinKey(uid), cleaned)
            .apply()
    }

    fun verifyPin(context: Context, entered: String, uid: String? = null): Boolean {
        val cleaned = entered.filter { it.isDigit() }
        return cleaned.isNotEmpty() && cleaned == getSavedPin(context, uid)
    }
}

object ExportReportHelper {
    fun buildCsvAndShare(
        context: Context,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>
    ): String {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = TimeFmt.fileStamp()
        val tradesFile = File(dir, "averagejoetrading_trades_$stamp.csv")

        val sb = StringBuilder()
        sb.appendLine("Time,Mode,OrderType,Action,Symbol,PriceUSD,Quantity,ValueUSD,FeeUSD,RealizedPnlUSD,TrailPct,Confidence,Reason")
        for (t in trades) {
            val safeReason = t.reason.replace("\"", "'").replace(",", ";")
            sb.appendLine(
                "${t.timeLabel},${t.mode},${t.orderType},${t.action},${t.symbol}," +
                    "${"%.4f".format(Locale.US, t.priceUsd)},${"%.4f".format(Locale.US, t.quantity)}," +
                    "${"%.2f".format(Locale.US, t.valueUsd)},${"%.2f".format(Locale.US, t.feeUsd)}," +
                    "${"%.2f".format(Locale.US, t.realizedPnlUsd)},${"%.2f".format(Locale.US, t.trailPct)}," +
                    "${"%.2f".format(Locale.US, t.confidence)},\"$safeReason\""
            )
        }
        tradesFile.writeText(sb.toString())

        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "AverageJoeTrading Performance & Trade Report ($stamp)")
                putExtra(Intent.EXTRA_TEXT, sb.toString())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export Trade CSV Report").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
            // File is still saved locally in cacheDir/exports
        }
        return tradesFile.name
    }
}
