package com.example.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URI
import java.util.Locale

enum class EndpointProbeStatus {
    PASS,
    FAIL,
    SKIPPED
}

data class NetworkEndpointResult(
    val id: String,
    val name: String,
    val category: String,
    val endpointLabel: String,
    val status: EndpointProbeStatus,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val detail: String = ""
)

data class NetworkSweepSummary(
    val ranAtEpochMs: Long,
    val totalCount: Int,
    val passedCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
    val results: List<NetworkEndpointResult>
)

sealed interface NetworkSweepUiState {
    data object Idle : NetworkSweepUiState
    data object Running : NetworkSweepUiState
    data class Complete(val summary: NetworkSweepSummary) : NetworkSweepUiState
}

object NetworkEndpointTester {

    private data class PublicHttpSpec(
        val id: String,
        val name: String,
        val category: String,
        val url: String,
        val endpointLabel: String,
        val requiredSubstring: String
    )

    private val PUBLIC_HTTP_ENDPOINTS = listOf(
        PublicHttpSpec(
            id = "yahoo_chart",
            name = "Equities Chart Feed",
            category = "MARKET",
            url = "https://query1.finance.yahoo.com/v8/finance/chart/AAPL?interval=1d&range=5d",
            endpointLabel = "query1.finance.yahoo.com/v8/finance/chart",
            requiredSubstring = "\"chart\""
        ),
        PublicHttpSpec(
            id = "yahoo_news",
            name = "Market News Search",
            category = "MARKET",
            url = "https://query2.finance.yahoo.com/v1/finance/search?q=AAPL&newsCount=2",
            endpointLabel = "query2.finance.yahoo.com/v1/finance/search",
            requiredSubstring = "\"news\""
        ),
        PublicHttpSpec(
            id = "fx_rates",
            name = "FX Currency Rates",
            category = "FX",
            url = "https://open.er-api.com/v6/latest/USD",
            endpointLabel = "open.er-api.com/v6/latest/USD",
            requiredSubstring = "\"rates\""
        ),
        PublicHttpSpec(
            id = "fear_greed",
            name = "Fear & Greed Index",
            category = "MACRO",
            url = "https://api.alternative.me/fng/?limit=1",
            endpointLabel = "api.alternative.me/fng/",
            requiredSubstring = "\"data\""
        ),
        PublicHttpSpec(
            id = "coingecko_global",
            name = "Crypto Global Cap",
            category = "MACRO",
            url = "https://api.coingecko.com/api/v3/global",
            endpointLabel = "api.coingecko.com/api/v3/global",
            requiredSubstring = "\"data\""
        ),
        PublicHttpSpec(
            id = "kraken_time",
            name = "Kraken Server Time",
            category = "EXCHANGE",
            url = "https://api.kraken.com/0/public/Time",
            endpointLabel = "api.kraken.com/0/public/Time",
            requiredSubstring = "\"unixtime\""
        ),
        PublicHttpSpec(
            id = "kraken_depth",
            name = "Kraken BTC Orderbook",
            category = "EXCHANGE",
            url = "https://api.kraken.com/0/public/Depth?pair=XBTUSD&count=5",
            endpointLabel = "api.kraken.com/0/public/Depth",
            requiredSubstring = "\"asks\""
        )
    )

    fun sanitizeMessage(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("(key|secret|token|signature|private_key)=[^\\s&]+", RegexOption.IGNORE_CASE), "$1=[REDACTED]")
            .take(140)
    }

    fun validateAndBuildHealthUrl(rawBaseUrl: String): Result<String> {
        val configUrl = WorkerConfigProbe.validateAndBuildConfigCheckUrl(rawBaseUrl)
        return configUrl.map { url ->
            url.removeSuffix("/config-check") + "/health"
        }
    }

    fun summarizeResults(results: List<NetworkEndpointResult>, nowEpochMs: Long = System.currentTimeMillis()): NetworkSweepSummary {
        return NetworkSweepSummary(
            ranAtEpochMs = nowEpochMs,
            totalCount = results.size,
            passedCount = results.count { it.status == EndpointProbeStatus.PASS },
            failedCount = results.count { it.status == EndpointProbeStatus.FAIL },
            skippedCount = results.count { it.status == EndpointProbeStatus.SKIPPED },
            results = results
        )
    }

    suspend fun runFullSweep(
        workerBaseUrl: String,
        workerBearerToken: String = "",
        krakenClient: KrakenExchangeClient? = null,
        isKrakenKeysConfigured: Boolean = false,
        alpacaClient: AlpacaBrokerClient? = null,
        isAlpacaKeysConfigured: Boolean = false,
        isAlpacaLiveEndpoint: Boolean = false,
        firestoreConnectedCheck: (suspend () -> Pair<Boolean, String>)? = null,
        client: OkHttpClient = HttpClients.shared
    ): NetworkSweepSummary = withContext(Dispatchers.IO) {
        val allResults = coroutineScope {
            val publicJobs = PUBLIC_HTTP_ENDPOINTS.map { spec ->
                async { probeHttpGet(spec, client) }
            }
            val krakenWsJob = async { probeKrakenPublicWebSocket(client) }
            val krakenPrivJob = async {
                probeKrakenPrivate(krakenClient, isKrakenKeysConfigured)
            }
            val alpacaJob = async {
                probeAlpacaBroker(alpacaClient, isAlpacaKeysConfigured, isAlpacaLiveEndpoint)
            }
            val firestoreJob = async {
                probeFirestore(firestoreConnectedCheck)
            }
            val workerHealthJob = async {
                probeWorkerHealth(workerBaseUrl, client)
            }
            val workerConfigJob = async {
                probeWorkerConfigCheck(workerBaseUrl, workerBearerToken, client)
            }

            publicJobs.awaitAll() + listOf(
                krakenWsJob.await(),
                krakenPrivJob.await(),
                alpacaJob.await(),
                firestoreJob.await(),
                workerHealthJob.await(),
                workerConfigJob.await()
            )
        }
        summarizeResults(allResults)
    }

    private suspend fun probeAlpacaBroker(
        alpacaClient: AlpacaBrokerClient?,
        isAlpacaKeysConfigured: Boolean,
        isLiveEndpoint: Boolean
    ): NetworkEndpointResult {
        val hostLabel = if (isLiveEndpoint) "api.alpaca.markets/v2/account" else "paper-api.alpaca.markets/v2/account"
        if (!isAlpacaKeysConfigured || alpacaClient == null) {
            return NetworkEndpointResult(
                id = "alpaca_broker",
                name = "Alpaca US Equities Broker",
                category = "EXCHANGE",
                endpointLabel = hostLabel,
                status = EndpointProbeStatus.SKIPPED,
                detail = "Configure ALPACA_API_KEY & ALPACA_API_SECRET in AI Studio Secrets"
            )
        }
        val t0 = System.nanoTime()
        return try {
            val clock = alpacaClient.fetchClock(isLiveEndpoint)
            val snap = alpacaClient.fetchAccountSnapshot(isLiveEndpoint)
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "alpaca_broker",
                name = "Alpaca US Equities Broker",
                category = "EXCHANGE",
                endpointLabel = hostLabel,
                status = EndpointProbeStatus.PASS,
                httpCode = 200,
                latencyMs = ms,
                detail = "${if (snap.isLiveEndpoint) "Live" else "Paper"} (${snap.status}) • \$${"%,.2f".format(Locale.US, snap.buyingPowerUsd)} BP • Market ${if (clock.isOpen) "OPEN" else "CLOSED"}"
            )
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "alpaca_broker",
                name = "Alpaca US Equities Broker",
                category = "EXCHANGE",
                endpointLabel = hostLabel,
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "Alpaca auth failed")
            )
        }
    }

    private fun probeHttpGet(spec: PublicHttpSpec, client: OkHttpClient): NetworkEndpointResult {
        val t0 = System.nanoTime()
        return try {
            val req = Request.Builder()
                .url(spec.url)
                .get()
                .header("Accept", "application/json")
                .header("User-Agent", "AverageJoeTrading-Diagnostics/1.0")
                .build()
            client.newCall(req).execute().use { res ->
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val body = res.body?.string().orEmpty()
                val bodyValid = body.contains(spec.requiredSubstring)
                if (res.isSuccessful && bodyValid) {
                    NetworkEndpointResult(
                        id = spec.id,
                        name = spec.name,
                        category = spec.category,
                        endpointLabel = spec.endpointLabel,
                        status = EndpointProbeStatus.PASS,
                        httpCode = res.code,
                        latencyMs = ms,
                        detail = "HTTP ${res.code} • Valid payload"
                    )
                } else {
                    NetworkEndpointResult(
                        id = spec.id,
                        name = spec.name,
                        category = spec.category,
                        endpointLabel = spec.endpointLabel,
                        status = EndpointProbeStatus.FAIL,
                        httpCode = res.code,
                        latencyMs = ms,
                        detail = if (!res.isSuccessful) "HTTP ${res.code}" else "Unexpected JSON payload"
                    )
                }
            }
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = spec.id,
                name = spec.name,
                category = spec.category,
                endpointLabel = spec.endpointLabel,
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "Request failed")
            )
        }
    }

    private suspend fun probeKrakenPublicWebSocket(client: OkHttpClient): NetworkEndpointResult {
        val t0 = System.nanoTime()
        val deferred = CompletableDeferred<NetworkEndpointResult>()
        var socket: WebSocket? = null
        return try {
            val req = Request.Builder()
                .url("wss://ws.kraken.com/v2")
                .build()
            socket = client.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    if (!deferred.isCompleted) {
                        deferred.complete(
                            NetworkEndpointResult(
                                id = "kraken_ws",
                                name = "Kraken Public WS v2",
                                category = "STREAM",
                                endpointLabel = "wss://ws.kraken.com/v2",
                                status = EndpointProbeStatus.PASS,
                                httpCode = response.code,
                                latencyMs = ms,
                                detail = "Handshake OK (HTTP ${response.code})"
                            )
                        )
                    }
                    webSocket.close(1000, "diag")
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    if (!deferred.isCompleted) {
                        deferred.complete(
                            NetworkEndpointResult(
                                id = "kraken_ws",
                                name = "Kraken Public WS v2",
                                category = "STREAM",
                                endpointLabel = "wss://ws.kraken.com/v2",
                                status = EndpointProbeStatus.FAIL,
                                httpCode = response?.code,
                                latencyMs = ms,
                                detail = sanitizeMessage(t.localizedMessage ?: "WebSocket failure")
                            )
                        )
                    }
                }
            })
            val result = withTimeoutOrNull(8_000L) { deferred.await() }
                ?: NetworkEndpointResult(
                    id = "kraken_ws",
                    name = "Kraken Public WS v2",
                    category = "STREAM",
                    endpointLabel = "wss://ws.kraken.com/v2",
                    status = EndpointProbeStatus.FAIL,
                    latencyMs = 8_000L,
                    detail = "WebSocket handshake timed out"
                )
            result
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "kraken_ws",
                name = "Kraken Public WS v2",
                category = "STREAM",
                endpointLabel = "wss://ws.kraken.com/v2",
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "WebSocket error")
            )
        } finally {
            socket?.close(1000, "diag_done")
        }
    }

    private suspend fun probeKrakenPrivate(
        krakenClient: KrakenExchangeClient?,
        isKrakenKeysConfigured: Boolean
    ): NetworkEndpointResult {
        if (!isKrakenKeysConfigured || krakenClient == null) {
            return NetworkEndpointResult(
                id = "kraken_private",
                name = "Kraken Private Spot Auth",
                category = "EXCHANGE",
                endpointLabel = "api.kraken.com/0/private/Balance",
                status = EndpointProbeStatus.SKIPPED,
                detail = "Paper Mode — no Kraken API keys configured"
            )
        }
        val t0 = System.nanoTime()
        return try {
            val snap = krakenClient.fetchLiveBalances()
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "kraken_private",
                name = "Kraken Private Spot Auth",
                category = "EXCHANGE",
                endpointLabel = "api.kraken.com/0/private/Balance",
                status = EndpointProbeStatus.PASS,
                httpCode = 200,
                latencyMs = ms,
                detail = "Authenticated (${snap.assetBalances.size} spot assets)"
            )
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "kraken_private",
                name = "Kraken Private Spot Auth",
                category = "EXCHANGE",
                endpointLabel = "api.kraken.com/0/private/Balance",
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "Auth failed")
            )
        }
    }

    private suspend fun probeFirestore(
        check: (suspend () -> Pair<Boolean, String>)?
    ): NetworkEndpointResult {
        if (check == null) {
            return NetworkEndpointResult(
                id = "firestore",
                name = "Firebase Firestore Account Sync",
                category = "CLOUD",
                endpointLabel = "firestore.googleapis.com",
                status = EndpointProbeStatus.SKIPPED,
                detail = "No active authenticated user session"
            )
        }
        val t0 = System.nanoTime()
        return try {
            val (ok, info) = check()
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "firestore",
                name = "Firebase Firestore Account Sync",
                category = "CLOUD",
                endpointLabel = "firestore.googleapis.com",
                status = if (ok) EndpointProbeStatus.PASS else EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(info)
            )
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "firestore",
                name = "Firebase Firestore Account Sync",
                category = "CLOUD",
                endpointLabel = "firestore.googleapis.com",
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "Firestore check failed")
            )
        }
    }

    private fun probeWorkerHealth(rawBaseUrl: String, client: OkHttpClient): NetworkEndpointResult {
        if (rawBaseUrl.isBlank()) {
            return NetworkEndpointResult(
                id = "worker_health",
                name = "Cloud Worker /health",
                category = "WORKER",
                endpointLabel = "Cloud Run /health",
                status = EndpointProbeStatus.SKIPPED,
                detail = "Enter Cloud Run URL above to test"
            )
        }
        val validated = validateAndBuildHealthUrl(rawBaseUrl).getOrElse { err ->
            return NetworkEndpointResult(
                id = "worker_health",
                name = "Cloud Worker /health",
                category = "WORKER",
                endpointLabel = "Cloud Run /health",
                status = EndpointProbeStatus.FAIL,
                detail = sanitizeMessage(err.message ?: "Blocked URL")
            )
        }
        val host = runCatching { URI(validated).host.orEmpty() }.getOrDefault("")
        val t0 = System.nanoTime()
        return try {
            val req = Request.Builder().url(validated).get().header("Accept", "application/json").build()
            client.newCall(req).execute().use { res ->
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val body = res.body?.string().orEmpty()
                val ok = res.isSuccessful && body.contains("\"ok\"")
                NetworkEndpointResult(
                    id = "worker_health",
                    name = "Cloud Worker /health",
                    category = "WORKER",
                    endpointLabel = "$host/health",
                    status = if (ok) EndpointProbeStatus.PASS else EndpointProbeStatus.FAIL,
                    httpCode = res.code,
                    latencyMs = ms,
                    detail = if (ok) "HTTP ${res.code} • Heartbeat responding" else "HTTP ${res.code}"
                )
            }
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            NetworkEndpointResult(
                id = "worker_health",
                name = "Cloud Worker /health",
                category = "WORKER",
                endpointLabel = "$host/health",
                status = EndpointProbeStatus.FAIL,
                latencyMs = ms,
                detail = sanitizeMessage(e.localizedMessage ?: "Unreachable")
            )
        }
    }

    private suspend fun probeWorkerConfigCheck(
        rawBaseUrl: String,
        bearerToken: String,
        client: OkHttpClient
    ): NetworkEndpointResult {
        if (rawBaseUrl.isBlank()) {
            return NetworkEndpointResult(
                id = "worker_config",
                name = "Cloud Worker /config-check",
                category = "WORKER",
                endpointLabel = "Cloud Run /config-check",
                status = EndpointProbeStatus.SKIPPED,
                detail = "Enter Cloud Run URL above to test"
            )
        }
        val t0 = System.nanoTime()
        return when (val probe = WorkerConfigProbe.probeConfigEndpoint(rawBaseUrl, bearerToken, client)) {
            is WorkerConfigProbeUiState.Success -> {
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                NetworkEndpointResult(
                    id = "worker_config",
                    name = "Cloud Worker /config-check",
                    category = "WORKER",
                    endpointLabel = "/config-check",
                    status = if (probe.report.ok) EndpointProbeStatus.PASS else EndpointProbeStatus.FAIL,
                    httpCode = 200,
                    latencyMs = ms,
                    detail = if (probe.report.ok) {
                        "Ready (${probe.report.status})"
                    } else {
                        "Warnings (${probe.report.status})"
                    }
                )
            }
            is WorkerConfigProbeUiState.Error -> {
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                NetworkEndpointResult(
                    id = "worker_config",
                    name = "Cloud Worker /config-check",
                    category = "WORKER",
                    endpointLabel = "/config-check",
                    status = EndpointProbeStatus.FAIL,
                    latencyMs = ms,
                    detail = sanitizeMessage(probe.message)
                )
            }
            else -> NetworkEndpointResult(
                id = "worker_config",
                name = "Cloud Worker /config-check",
                category = "WORKER",
                endpointLabel = "/config-check",
                status = EndpointProbeStatus.SKIPPED,
                detail = "Not run"
            )
        }
    }
}
