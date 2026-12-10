package com.example.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max
import kotlin.math.min

data class KrakenOrderResult(
    val txid: String,
    val description: String,
    val filledUnits: Double,
    val executionPriceUsd: Double
)

data class KrakenBalanceSnapshot(
    val usdFree: Double,
    val assetBalances: Map<String, Double>
)

class KrakenExchangeClient(
    private val httpClient: OkHttpClient = HttpClients.shared
) {
    companion object {
        private const val KRAKEN_BASE_URL = "https://api.kraken.com"
        private const val PREFS_NAME = "alphanode_kraken_prefs"
        private const val KEY_LIVE_MODE = "kraken_live_mode_enabled"

        val PAIR_OVERRIDES: Map<String, List<String>> = mapOf(
            "BTC" to listOf("XBTUSD", "XXBTZUSD", "BTCUSD"),
            "ETH" to listOf("ETHUSD", "XETHZUSD"),
            "DOGE" to listOf("XDGUSD", "DOGEUSD"),
            "XRP" to listOf("XRPUSD", "XXRPZUSD"),
            "SOL" to listOf("SOLUSD"),
            "ADA" to listOf("ADAUSD"),
            "AVAX" to listOf("AVAXUSD"),
            "LINK" to listOf("LINKUSD"),
            "DOT" to listOf("DOTUSD"),
            "LTC" to listOf("LTCUSD", "XLTCZUSD"),
            "SUI" to listOf("SUIUSD"),
            "UNI" to listOf("UNIUSD"),
            "AAVE" to listOf("AAVEUSD"),
            "NEAR" to listOf("NEARUSD"),
            "ATOM" to listOf("ATOMUSD"),
            "ARB" to listOf("ARBUSD"),
            "OP" to listOf("OPUSD"),
            "RENDER" to listOf("RENDERUSD", "RNDRUSD"),
            "FET" to listOf("FETUSD"),
            "GRT" to listOf("GRTUSD"),
            "SHIB" to listOf("SHIBUSD"),
            "PEPE" to listOf("PEPEUSD"),
            "WIF" to listOf("WIFUSD")
        )

        private val KRAKEN_BALANCE_ASSET_MAP: Map<String, String> = mapOf(
            "ZUSD" to "USD",
            "USD" to "USD",
            "XXBT" to "BTC",
            "XBT" to "BTC",
            "BTC" to "BTC",
            "XETH" to "ETH",
            "ETH" to "ETH",
            "XXRP" to "XRP",
            "XRP" to "XRP",
            "XXDG" to "DOGE",
            "XDG" to "DOGE",
            "DOGE" to "DOGE",
            "XLTC" to "LTC",
            "LTC" to "LTC"
        )

        @Volatile
        private var manualApiKey: String = ""

        @Volatile
        private var manualApiSecret: String = ""

        @Volatile
        var onKrakenApiError: ((title: String, detail: String, endpoint: String) -> Unit)? = null

        fun updateManualCredentials(apiKey: String, apiSecret: String) {
            manualApiKey = apiKey.trim()
            manualApiSecret = apiSecret.trim()
        }

        fun syncFromPreferences(context: Context) {
            val prefs = context.getSharedPreferences("alphanode_custom_apis", Context.MODE_PRIVATE)
            manualApiKey = (prefs.getString("custom_kraken_key", "") ?: "").trim()
            manualApiSecret = (prefs.getString("custom_kraken_secret", "") ?: "").trim()
        }

        fun isCredentialsConfigured(): Boolean {
            val key = manualApiKey.trim()
            val secret = manualApiSecret.trim()
            return key.isNotEmpty() && secret.isNotEmpty()
        }

        fun isLiveModeEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LIVE_MODE, false)
        }

        fun setLiveModeEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LIVE_MODE, enabled)
                .apply()
        }

        fun candidatePairsForSymbol(symbol: String): List<String> {
            val sym = MarketCatalog.cleanSymbol(symbol)
            return PAIR_OVERRIDES[sym] ?: listOf("${sym}USD", "X${sym}ZUSD")
        }
    }

    suspend fun fetchPublicOhlc(
        symbol: String,
        intervalMinutes: Int
    ): List<OhlcvCandle> = withContext(Dispatchers.IO) {
        val candidates = candidatePairsForSymbol(symbol)
        var lastError: Exception? = null

        for (pair in candidates) {
            try {
                val url = "$KRAKEN_BASE_URL/0/public/OHLC?pair=$pair&interval=$intervalMinutes"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AlphaNode-Android/1.0")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw RuntimeException("Kraken HTTP ${response.code}")
                    }
                    val bodyStr = response.body?.string().orEmpty()
                    val root = JSONObject(bodyStr)
                    val errors = root.optJSONArray("error")
                    if (errors != null && errors.length() > 0) {
                        val errMsgs = (0 until errors.length()).map { errors.optString(it) }
                        throw RuntimeException("Kraken error: ${errMsgs.joinToString(", ")}")
                    }

                    val resultObj = root.optJSONObject("result")
                        ?: throw RuntimeException("Missing Kraken result object")

                    var candleArray: JSONArray? = null
                    val keys = resultObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k != "last") {
                            candleArray = resultObj.optJSONArray(k)
                            if (candleArray != null) break
                        }
                    }

                    if (candleArray == null || candleArray.length() < 5) {
                        throw RuntimeException("Insufficient Kraken OHLC rows for $pair")
                    }

                    val candles = ArrayList<OhlcvCandle>(candleArray.length())
                    for (i in 0 until candleArray.length()) {
                        val row = candleArray.optJSONArray(i) ?: continue
                        val ts = row.optLong(0, 0L)
                        val open = row.optString(1).toDoubleOrNull() ?: continue
                        val high = row.optString(2).toDoubleOrNull() ?: open
                        val low = row.optString(3).toDoubleOrNull() ?: open
                        val close = row.optString(4).toDoubleOrNull() ?: continue
                        val vol = row.optString(6).toDoubleOrNull() ?: 0.0
                        if (close > 0.0) {
                            candles.add(
                                OhlcvCandle(
                                    timestampSec = ts,
                                    open = open,
                                    high = max(high, close),
                                    low = min(low, close),
                                    close = close,
                                    volume = vol
                                )
                            )
                        }
                    }
                    if (candles.size >= 5) {
                        return@withContext candles
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: RuntimeException("Unable to fetch Kraken OHLC for $symbol")
    }

    suspend fun fetchLiveBalances(): KrakenBalanceSnapshot = withContext(Dispatchers.IO) {
        val respJson = executePrivatePost(
            uriPath = "/0/private/Balance",
            params = emptyMap()
        )
        val result = respJson.optJSONObject("result") ?: JSONObject()
        var usdFree = 0.0
        val map = mutableMapOf<String, Double>()

        val keys = result.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val amount = result.optString(rawKey).toDoubleOrNull() ?: 0.0
            val normalized = KRAKEN_BALANCE_ASSET_MAP[rawKey]
                ?: rawKey.removePrefix("X").removePrefix("Z")
            if (normalized == "USD") {
                usdFree += amount
            } else if (amount > 0.0) {
                map[normalized] = (map[normalized] ?: 0.0) + amount
            }
        }
        KrakenBalanceSnapshot(
            usdFree = usdFree,
            assetBalances = map
        )
    }

    suspend fun submitMarketOrder(
        symbol: String,
        side: String,
        volume: Double,
        referencePriceUsd: Double
    ): KrakenOrderResult = withContext(Dispatchers.IO) {
        val pair = candidatePairsForSymbol(symbol).first()
        val formattedVol = formatKrakenVolume(volume)
        if (formattedVol.toDoubleOrNull() == null || formattedVol.toDouble() <= 0.0) {
            throw IllegalArgumentException("Order volume too small for Kraken precision ($volume $symbol).")
        }

        val params = mapOf(
            "pair" to pair,
            "type" to side.lowercase(Locale.US),
            "ordertype" to "market",
            "volume" to formattedVol
        )

        val respJson = executePrivatePost(
            uriPath = "/0/private/AddOrder",
            params = params
        )
        val result = respJson.optJSONObject("result")
            ?: throw RuntimeException("Kraken AddOrder returned empty result.")
        val txidArr = result.optJSONArray("txid")
        val txid = if (txidArr != null && txidArr.length() > 0) txidArr.optString(0) else "KRAKEN-ORDER"
        val descr = result.optJSONObject("descr")?.optString("order") ?: "$side $formattedVol $pair @ market"

        KrakenOrderResult(
            txid = txid,
            description = descr,
            filledUnits = formattedVol.toDouble(),
            executionPriceUsd = referencePriceUsd
        )
    }

    suspend fun submitTrailingStopSellOrder(
        symbol: String,
        volume: Double,
        trailPercent: Double,
        referencePriceUsd: Double
    ): KrakenOrderResult = withContext(Dispatchers.IO) {
        val pair = candidatePairsForSymbol(symbol).first()
        val formattedVol = formatKrakenVolume(volume)
        val cleanTrail = "%.2f".format(Locale.US, trailPercent.coerceIn(0.1, 90.0))

        val params = mapOf(
            "pair" to pair,
            "type" to "sell",
            "ordertype" to "trailing-stop",
            "price" to "+$cleanTrail%",
            "volume" to formattedVol
        )

        val respJson = executePrivatePost(
            uriPath = "/0/private/AddOrder",
            params = params
        )
        val result = respJson.optJSONObject("result")
            ?: throw RuntimeException("Kraken trailing-stop returned empty result.")
        val txidArr = result.optJSONArray("txid")
        val txid = if (txidArr != null && txidArr.length() > 0) txidArr.optString(0) else "KRAKEN-TS"
        val descr = result.optJSONObject("descr")?.optString("order")
            ?: "sell $formattedVol $pair trailing-stop +$cleanTrail%"

        KrakenOrderResult(
            txid = txid,
            description = descr,
            filledUnits = formattedVol.toDouble(),
            executionPriceUsd = referencePriceUsd
        )
    }

    suspend fun cancelOrder(txid: String): Boolean = withContext(Dispatchers.IO) {
        if (txid.isBlank()) return@withContext false
        try {
            executePrivatePost(
                uriPath = "/0/private/CancelOrder",
                params = mapOf("txid" to txid)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun executePrivatePost(
        uriPath: String,
        params: Map<String, String>
    ): JSONObject {
        if (!isCredentialsConfigured()) {
            val msg = "Kraken API credentials are not configured. Enter your Kraken API Key and Secret manually in the API Keys panel."
            onKrakenApiError?.invoke("Kraken API Credentials Missing", msg, uriPath)
            throw IllegalStateException(msg)
        }
        val apiKey = manualApiKey.trim()
        val apiSecret = manualApiSecret.trim()
        val nonce = System.currentTimeMillis().toString()

        val orderedParams = LinkedHashMap<String, String>()
        orderedParams["nonce"] = nonce
        orderedParams.putAll(params)

        val postData = orderedParams.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        val signature = try {
            computeKrakenSignature(
                uriPath = uriPath,
                nonce = nonce,
                postData = postData,
                base64Secret = apiSecret
            )
        } catch (e: Exception) {
            val err = "Invalid Kraken API Secret (Base64 HMAC-SHA512 failure): ${e.message}"
            onKrakenApiError?.invoke("Kraken API Signature Error", err, uriPath)
            throw IllegalStateException(err, e)
        }

        val formBuilder = FormBody.Builder()
        for ((k, v) in orderedParams) {
            formBuilder.add(k, v)
        }

        val request = Request.Builder()
            .url("$KRAKEN_BASE_URL$uriPath")
            .header("API-Key", apiKey)
            .header("API-Sign", signature)
            .header("User-Agent", "AlphaNode-Android/1.0")
            .post(formBuilder.build())
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val err = "Kraken HTTP ${response.code}: ${bodyStr.take(180)}"
                onKrakenApiError?.invoke("Kraken HTTP ${response.code} Failure", err, uriPath)
                throw RuntimeException(err)
            }
            val root = JSONObject(bodyStr)
            val errors = root.optJSONArray("error")
            if (errors != null && errors.length() > 0) {
                val errMsgs = (0 until errors.length()).map { errors.optString(it) }
                val joined = errMsgs.joinToString(", ")
                onKrakenApiError?.invoke("Kraken Exchange API Error", "Kraken returned error: $joined", uriPath)
                throw RuntimeException("Kraken API: $joined")
            }
            return root
        }
    }

    private fun computeKrakenSignature(
        uriPath: String,
        nonce: String,
        postData: String,
        base64Secret: String
    ): String {
        val sha256 = MessageDigest.getInstance("SHA-256")
        val sha256Digest = sha256.digest((nonce + postData).toByteArray(Charsets.UTF_8))

        val pathBytes = uriPath.toByteArray(Charsets.UTF_8)
        val hmacInput = ByteArray(pathBytes.size + sha256Digest.size)
        System.arraycopy(pathBytes, 0, hmacInput, 0, pathBytes.size)
        System.arraycopy(sha256Digest, 0, hmacInput, pathBytes.size, sha256Digest.size)

        val secretBytes = Base64.decode(base64Secret, Base64.DEFAULT)
        val mac = Mac.getInstance("HmacSHA512")
        mac.init(SecretKeySpec(secretBytes, "HmacSHA512"))
        val macBytes = mac.doFinal(hmacInput)
        return Base64.encodeToString(macBytes, Base64.NO_WRAP)
    }

    private fun formatKrakenVolume(volume: Double): String {
        return "%.6f".format(Locale.US, volume).trimEnd('0').trimEnd('.')
    }
}
