package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val TAG = "DiscordWebhookClient"
private const val PREFS_NAME = "alphanode_discord_prefs"
private const val KEY_WEBHOOK_URL = "discord_webhook_url"

object DiscordWebhookClient {

    fun getWebhookUrl(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_WEBHOOK_URL, "") ?: ""
    }

    fun setWebhookUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_WEBHOOK_URL, url.trim()).apply()
    }

    suspend fun postAlert(context: Context, title: String, message: String, accentColor: Int = 0x00FF88) = withContext(Dispatchers.IO) {
        val url = getWebhookUrl(context)
        if (url.isBlank()) return@withContext false

        try {
            val client = HttpClients.shared
            val mediaType = "application/json; charset=utf-8".toMediaType()

            val embed = JSONObject().apply {
                put("title", "🤖 Prometheus Desk Alert: $title")
                put("description", message)
                put("color", accentColor)
                put("footer", JSONObject().apply {
                    put("text", "AverageJoeTrading • 24/7 Autonomous AI Terminal")
                })
            }

            val payload = JSONObject().apply {
                put("username", "Prometheus AI Strategist")
                put("embeds", org.json.JSONArray().apply { put(embed) })
            }

            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(mediaType))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Log.d(TAG, "Successfully posted Discord webhook alert: $title")
                    return@withContext true
                } else {
                    Log.w(TAG, "Discord webhook post failed with HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post Discord webhook alert", e)
        }
        return@withContext false
    }
}
