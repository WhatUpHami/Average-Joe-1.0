package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.util.Locale

data class WorkerConfigCheckReport(
    val ok: Boolean,
    val workerId: String,
    val status: String,
    val authProtected: Boolean,
    val firestoreReachable: Boolean,
    val accountDocExists: Boolean,
    val executionMode: String,
    val autoTradeEnabled: Boolean,
    val killSwitchActive: Boolean,
    val krakenConfigured: Boolean,
    val krakenPublicReachable: Boolean,
    val krakenPrivateAuthOk: Boolean,
    val krakenCheckNote: String,
    val pollIntervalMs: Long,
    val maxSlippageBps: Double,
    val slippageLimitFallbackEnabled: Boolean,
    val lastDailySnapshotDate: String,
    val lastDailySnapshotSource: String,
    val lastTickEpochMs: Long,
    val uptimeSec: Long,
    val serverTimeUtc: String,
    val lastError: String
)

sealed interface WorkerConfigProbeUiState {
    data object Idle : WorkerConfigProbeUiState
    data object Checking : WorkerConfigProbeUiState
    data class Success(val report: WorkerConfigCheckReport, val checkedAtEpochMs: Long) : WorkerConfigProbeUiState
    data class Error(val message: String) : WorkerConfigProbeUiState
}

object WorkerConfigProbe {
    private const val PREFS_NAME = "averagejoetrading_cloud_worker_prefs"
    private const val KEY_WORKER_URL = "cloud_worker_base_url"

    fun loadSavedWorkerUrl(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WORKER_URL, "")
            .orEmpty()
    }

    fun saveWorkerUrl(context: Context, cleanBaseUrl: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WORKER_URL, cleanBaseUrl)
            .apply()
    }

    /**
     * Validates that the worker URL uses HTTPS and points to a public remote host
     * (blocking loopback, link-local metadata endpoints, and private RFC-1918 ranges).
     */
    fun validateAndBuildConfigCheckUrl(rawBaseUrl: String): Result<String> {
        val trimmed = rawBaseUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your deployed Cloud Run HTTPS URL first."))
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS URL (for example https://worker-xyz.a.run.app)."))
        }
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https") {
            return Result.failure(IllegalArgumentException("Only HTTPS Cloud Run URLs are allowed."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URL credentials are not allowed."))
        }
        val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (host.isBlank() || isBlockedInternalHost(host)) {
            return Result.failure(IllegalArgumentException("Worker URL must point to a public Cloud Run host, not a local or private network address."))
        }
        val portSuffix = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
        val cleanPath = uri.path.orEmpty()
            .removeSuffix("/config-check")
            .removeSuffix("/health")
            .trimEnd('/')
        return Result.success("https://$host$portSuffix$cleanPath/config-check")
    }

    private fun isBlockedInternalHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            return true
        }
        if (host == "::1" || host == "[::1]" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80")) {
            return true
        }
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 127 || a == 10 || a == 0) return true
            if (a == 169 && b == 254) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
            if (a == 100 && b in 64..127) return true
        }
        return try {
            val resolved = InetAddress.getByName(host)
            resolved.isAnyLocalAddress ||
                resolved.isLoopbackAddress ||
                resolved.isLinkLocalAddress ||
                resolved.isSiteLocalAddress
        } catch (_: Exception) {
            false
        }
    }

    fun parseConfigCheckJson(jsonText: String): WorkerConfigCheckReport {
        val fields = parseFlatJsonObject(jsonText)
        fun optBoolean(key: String, default: Boolean = false): Boolean {
            return when (val v = fields[key]) {
                is Boolean -> v
                is String -> v.equals("true", ignoreCase = true)
                else -> default
            }
        }
        fun optString(key: String, default: String = ""): String {
            return when (val v = fields[key]) {
                null -> default
                is String -> v
                else -> v.toString()
            }
        }
        fun optLong(key: String, default: Long = 0L): Long {
            return when (val v = fields[key]) {
                is Number -> v.toLong()
                is String -> v.toDoubleOrNull()?.toLong() ?: default
                else -> default
            }
        }
        fun optDouble(key: String, default: Double = 0.0): Double {
            return when (val v = fields[key]) {
                is Number -> v.toDouble()
                is String -> v.toDoubleOrNull() ?: default
                else -> default
            }
        }

        return WorkerConfigCheckReport(
            ok = optBoolean("ok", false),
            workerId = optString("workerId", ""),
            status = optString("status", "UNKNOWN"),
            authProtected = optBoolean("authProtected", false),
            firestoreReachable = optBoolean("firestoreReachable", false),
            accountDocExists = optBoolean("accountDocExists", false),
            executionMode = optString("executionMode", "PHONE"),
            autoTradeEnabled = optBoolean("autoTradeEnabled", false),
            killSwitchActive = optBoolean("killSwitchActive", false),
            krakenConfigured = optBoolean("krakenConfigured", false),
            krakenPublicReachable = optBoolean("krakenPublicReachable", false),
            krakenPrivateAuthOk = optBoolean("krakenPrivateAuthOk", false),
            krakenCheckNote = optString("krakenCheckNote", ""),
            pollIntervalMs = optLong("pollIntervalMs", 15000L),
            maxSlippageBps = optDouble("maxSlippageBps", 35.0),
            slippageLimitFallbackEnabled = optBoolean("slippageLimitFallbackEnabled", true),
            lastDailySnapshotDate = optString("lastDailySnapshotDate", ""),
            lastDailySnapshotSource = optString("lastDailySnapshotSource", ""),
            lastTickEpochMs = optLong("lastTickEpochMs", 0L),
            uptimeSec = optLong("uptimeSec", 0L),
            serverTimeUtc = optString("serverTimeUtc", ""),
            lastError = optString("lastError", "")
        )
    }

    private fun parseFlatJsonObject(raw: String): Map<String, Any?> {
        val text = raw.trim()
        require(text.startsWith("{") && text.endsWith("}")) { "Invalid JSON object" }
        val result = LinkedHashMap<String, Any?>()
        var idx = 1
        val len = text.length

        fun skipWhitespace() {
            while (idx < len && text[idx].isWhitespace()) idx++
        }

        fun readString(): String {
            require(idx < len && text[idx] == '"') { "Expected JSON string" }
            idx++ // opening quote
            val sb = StringBuilder()
            while (idx < len) {
                val c = text[idx++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= len) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = text[idx++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (idx + 4 <= len) {
                                    val hex = text.substring(idx, idx + 4)
                                    sb.append(hex.toInt(16).toChar())
                                    idx += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        fun skipComposite(openChar: Char, closeChar: Char): String {
            val start = idx
            var depth = 0
            var inStr = false
            while (idx < len) {
                val c = text[idx++]
                if (inStr) {
                    if (c == '\\' && idx < len) {
                        idx++
                    } else if (c == '"') {
                        inStr = false
                    }
                } else {
                    when (c) {
                        '"' -> inStr = true
                        openChar -> depth++
                        closeChar -> {
                            depth--
                            if (depth == 0) return text.substring(start, idx)
                        }
                    }
                }
            }
            throw IllegalArgumentException("Unterminated composite JSON value")
        }

        skipWhitespace()
        if (idx < len && text[idx] == '}') return result

        while (idx < len) {
            skipWhitespace()
            if (idx >= len || text[idx] == '}') break
            val key = readString()
            skipWhitespace()
            require(idx < len && text[idx] == ':') { "Expected ':' after JSON key" }
            idx++
            skipWhitespace()
            val value: Any? = when {
                idx >= len -> null
                text[idx] == '"' -> readString()
                text[idx] == '{' -> skipComposite('{', '}')
                text[idx] == '[' -> skipComposite('[', ']')
                else -> {
                    val start = idx
                    while (idx < len && text[idx] != ',' && text[idx] != '}' && !text[idx].isWhitespace()) {
                        idx++
                    }
                    val token = text.substring(start, idx)
                    when {
                        token == "true" -> true
                        token == "false" -> false
                        token == "null" -> null
                        else -> token.toDoubleOrNull() ?: token
                    }
                }
            }
            result[key] = value
            skipWhitespace()
            if (idx < len && text[idx] == ',') {
                idx++
            } else if (idx < len && text[idx] == '}') {
                break
            }
        }
        return result
    }

    suspend fun probeConfigEndpoint(
        rawBaseUrl: String,
        bearerToken: String = "",
        client: OkHttpClient = HttpClients.shared
    ): WorkerConfigProbeUiState = withContext(Dispatchers.IO) {
        val validatedUrl = validateAndBuildConfigCheckUrl(rawBaseUrl).getOrElse { err ->
            return@withContext WorkerConfigProbeUiState.Error(err.message ?: "Invalid worker URL.")
        }
        val reqBuilder = Request.Builder()
            .url(validatedUrl)
            .get()
            .header("Accept", "application/json")
        val cleanToken = bearerToken.trim()
        if (cleanToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $cleanToken")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (res.code == 401 || res.code == 403) {
                    return@withContext WorkerConfigProbeUiState.Error(
                        "Worker rejected unauthenticated probe (HTTP ${res.code}). Supply your probe bearer token or rely on live Firestore heartbeat."
                    )
                }
                if (!res.isSuccessful) {
                    return@withContext WorkerConfigProbeUiState.Error(
                        "Worker check returned HTTP ${res.code}. Verify Cloud Run deployment status."
                    )
                }
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext WorkerConfigProbeUiState.Error("Empty response from worker config endpoint.")
                }
                val report = parseConfigCheckJson(body)
                WorkerConfigProbeUiState.Success(
                    report = report,
                    checkedAtEpochMs = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            WorkerConfigProbeUiState.Error(
                "Unable to reach worker endpoint: ${e.localizedMessage ?: "Connection failed"}"
            )
        }
    }
}
