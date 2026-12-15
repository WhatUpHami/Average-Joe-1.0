package com.example.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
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
    val assetBalances: Map<String, Double>,
    val lockedNonSpotUsd: Double = 0.0,
    val lockedAssetCount: Int = 0,
    val eurFree: Double = 0.0,
    val gbpFree: Double = 0.0,
    val jpyFree: Double = 0.0,
    val cadFree: Double = 0.0,
    val fetchedEpochMs: Long = System.currentTimeMillis(),
    val sourceTransport: String = "REST",
    val heldInOrdersByAsset: Map<String, Double> = emptyMap(),
    val stakedOrEarnBalances: Map<String, Double> = emptyMap(),
    val accountingReport: KrakenTrueAccountReport? = null
) {
    val pooledCryptoDollarUsd: Double
        get() = max(0.0, assetBalances["USDC"] ?: 0.0) + max(0.0, assetBalances["USDT"] ?: 0.0)

    val totalTradableDollarCashUsd: Double
        get() = max(0.0, usdFree) + pooledCryptoDollarUsd
}

data class KrakenPairSpec(
    val pairName: String,
    val wsName: String,
    val lotDecimals: Int,
    val orderMin: Double,
    val costMin: Double
)

data class KrakenTickerSnapshot(
    val symbol: String,
    val pairName: String,
    val wsName: String,
    val bidPriceUsd: Double,
    val askPriceUsd: Double,
    val lastPriceUsd: Double,
    val volume24h: Double,
    val vwap24hUsd: Double,
    val low24hUsd: Double,
    val high24hUsd: Double,
    val spreadPct: Double,
    val timestampMs: Long = System.currentTimeMillis()
)

data class KrakenWithdrawalResult(
    val refid: String,
    val asset: String,
    val amount: Double,
    val estimatedFee: Double,
    val keyName: String
)

class KrakenApiException(
    val title: String,
    val detail: String,
    val endpoint: String,
    cause: Throwable? = null
) : RuntimeException(detail, cause)

/**
 * Dual-transport Kraken Spot client supporting:
 * - Serialized private and public REST endpoints with strict Mutex + pacing
 *   so no two Kraken requests ever collide on nonces or rate limits across foreground or background.
 * - Kraken WebSocket v2 (`wss://ws.kraken.com/v2` public ticker/volume/spread and
 *   `wss://ws-auth.kraken.com/v2` private live `balances` + serialized WS order/cancel routing)
 *   with automatic reconnect and seamless REST fallback.
 */
open class KrakenExchangeClient(
    private val httpClient: OkHttpClient = HttpClients.shared
) {
    companion object {
        private const val KRAKEN_BASE_URL = "https://api.kraken.com"
        private const val KRAKEN_PUBLIC_WS_URL = "wss://ws.kraken.com/v2"
        private const val KRAKEN_PRIVATE_WS_URL = "wss://ws-auth.kraken.com/v2"
        private const val PREFS_NAME = "alphanode_kraken_prefs"
        private const val KEY_LIVE_MODE = "kraken_live_mode_enabled"

        private const val PRIVATE_REST_GAP_MS = 220L
        private const val PUBLIC_REST_GAP_MS = 110L
        private const val WS_SEND_GAP_MS = 90L
        private const val TICKER_CACHE_FRESH_MS = 4_500L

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
            "WIF" to listOf("WIFUSD"),
            "USDC" to listOf("USDCUSD"),
            "USDT" to listOf("USDTUSD")
        )

        val KRAKEN_XSTOCKS_PAIRS: Map<String, String> = mapOf(
            "AAPL" to "AAPLXUSD",
            "NVDA" to "NVDAXUSD",
            "MSFT" to "MSFTXUSD",
            "TSLA" to "TSLAXUSD",
            "AMZN" to "AMZNXUSD",
            "META" to "METAXUSD",
            "GOOGL" to "GOOGLXUSD",
            "SPY" to "SPYXUSD",
            "QQQ" to "QQQXUSD",
            "GLD" to "GLDXUSD"
        )

        fun supportsTokenizedEquity(symbol: String): Boolean =
            MarketCatalog.cleanSymbol(symbol) in KRAKEN_XSTOCKS_PAIRS

        fun isXStocksEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean("kraken_xstocks_enabled", false)

        fun setXStocksEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("kraken_xstocks_enabled", enabled)
                .apply()
        }

        private val KRAKEN_BALANCE_ASSET_MAP: Map<String, String> = mapOf(
            "ZUSD" to "USD",
            "USD" to "USD",
            "ZEUR" to "EUR",
            "EUR" to "EUR",
            "ZGBP" to "GBP",
            "GBP" to "GBP",
            "ZJPY" to "JPY",
            "JPY" to "JPY",
            "ZCAD" to "CAD",
            "CAD" to "CAD",
            "USDC" to "USDC",
            "USDT" to "USDT",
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
            "LTC" to "LTC",
            "XXLM" to "XLM",
            "XLM" to "XLM",
            "XZEC" to "ZEC",
            "ZEC" to "ZEC",
            "XXMR" to "XMR",
            "XMR" to "XMR",
            "XTZ" to "XTZ"
        )

        /**
         * Normalizes Kraken `/0/private/Balance` or WS v2 `balances` asset keys to clean spot
         * ticker symbols while strictly excluding staked (`.S`), flexible earn (`.F`), bonded (`.B`),
         * margin (`.M`), or deposit-hold (`.HOLD`) balances that cannot be spent by spot orders.
         * Prevents legacy 4-char `X`/`Z` prefix stripping from corrupting 3-letter symbols
         * like `XRP`, `XLM`, `XTZ`, and `ZEC`.
         */
        fun normalizeSpotBalanceAsset(rawKey: String): String? {
            val clean = rawKey.trim().uppercase(Locale.US)
            if (clean.isEmpty()) return null
            if (clean.contains('.')) return null
            if (clean == "ETH2" || clean.startsWith("ETH2.")) return null

            KRAKEN_BALANCE_ASSET_MAP[clean]?.let { return it }

            return if (clean.length == 4 && (clean.startsWith("X") || clean.startsWith("Z"))) {
                val stripped = clean.substring(1)
                KRAKEN_BALANCE_ASSET_MAP[stripped] ?: stripped
            } else {
                clean
            }
        }

        fun normalizeWsPairSymbol(wsSymbol: String): String {
            val base = wsSymbol.substringBefore("/").trim().uppercase(Locale.US)
            return when (base) {
                "XBT" -> "BTC"
                "XDG" -> "DOGE"
                else -> base
            }
        }

        fun toWsPairSymbol(symbol: String): String {
            val clean = MarketCatalog.cleanSymbol(symbol)
            if (clean in KRAKEN_XSTOCKS_PAIRS.values && clean.endsWith("USD")) {
                return "${clean.removeSuffix("USD")}/USD"
            }
            return "$clean/USD"
        }

        fun formatKrakenVolume(volume: Double, lotDecimals: Int = 6): String {
            val decimals = lotDecimals.coerceIn(0, 8)
            val formatted = "%.${decimals}f".format(Locale.US, max(0.0, volume))
            return if (decimals > 0) {
                formatted.trimEnd('0').trimEnd('.').ifEmpty { "0" }
            } else {
                formatted
            }
        }

        fun parseBalanceMap(
            resultObj: JSONObject,
            sourceTransport: String = "REST"
        ): KrakenBalanceSnapshot {
            val rawEntries = LinkedHashMap<String, Double>()
            val keys = resultObj.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val amount = resultObj.optString(rawKey).toDoubleOrNull()
                    ?: resultObj.optDouble(rawKey, Double.NaN).takeIf { !it.isNaN() }
                    ?: 0.0
                rawEntries[rawKey] = amount
            }
            return parseBalanceEntries(rawEntries, sourceTransport = sourceTransport)
        }

        fun parseBalanceEntries(
            rawEntries: Map<String, Double>,
            sourceTransport: String = "REST"
        ): KrakenBalanceSnapshot {
            var usdFree = 0.0
            var eurFree = 0.0
            var gbpFree = 0.0
            var jpyFree = 0.0
            var cadFree = 0.0
            var lockedNonSpotUsd = 0.0
            var lockedAssetCount = 0
            val map = mutableMapOf<String, Double>()
            val stakedOrEarnMap = mutableMapOf<String, Double>()

            for ((rawKey, amount) in rawEntries) {
                if (amount <= 0.0) continue
                val normalized = normalizeSpotBalanceAsset(rawKey)
                if (normalized == null) {
                    lockedAssetCount += 1
                    val underlying = KrakenAccountingEngine.normalizeUnderlyingAsset(rawKey)
                    if (underlying.isNotBlank()) {
                        stakedOrEarnMap[underlying] = (stakedOrEarnMap[underlying] ?: 0.0) + amount
                    }
                    val upperRaw = rawKey.trim().uppercase(Locale.US)
                    if (upperRaw.startsWith("USD") || upperRaw.startsWith("ZUSD")) {
                        lockedNonSpotUsd += amount
                    }
                    continue
                }
                when (normalized) {
                    "USD" -> usdFree += amount
                    "EUR" -> eurFree += amount
                    "GBP" -> gbpFree += amount
                    "JPY" -> jpyFree += amount
                    "CAD" -> cadFree += amount
                    else -> map[normalized] = (map[normalized] ?: 0.0) + amount
                }
            }
            return KrakenBalanceSnapshot(
                usdFree = usdFree,
                assetBalances = map,
                lockedNonSpotUsd = lockedNonSpotUsd,
                lockedAssetCount = lockedAssetCount,
                eurFree = eurFree,
                gbpFree = gbpFree,
                jpyFree = jpyFree,
                cadFree = cadFree,
                fetchedEpochMs = System.currentTimeMillis(),
                sourceTransport = sourceTransport,
                stakedOrEarnBalances = stakedOrEarnMap
            )
        }

        fun computeSpreadPct(bid: Double, ask: Double): Double {
            if (bid <= 0.0 || ask <= 0.0 || ask < bid) return 0.0
            return ((ask - bid) / ask) * 100.0
        }

        @Volatile
        private var manualApiKey: String = ""

        @Volatile
        private var manualApiSecret: String = ""

        private val lastNonce = AtomicLong(0L)
        private val wsReqIdGen = AtomicLong(100L)

        // Process-wide locks so foreground ViewModel, bots, and background service NEVER overlap requests
        private val privateRequestMutex = Mutex()
        private val publicRequestMutex = Mutex()
        private val wsCommandMutex = Mutex()
        private val wsLifecycleMutex = Mutex()

        @Volatile
        private var lastPrivateRestEndMs: Long = 0L

        @Volatile
        private var lastPublicRestEndMs: Long = 0L

        @Volatile
        private var lastWsSendMs: Long = 0L

        private val pairSpecCache = ConcurrentHashMap<String, KrakenPairSpec>()
        private val tickerCache = ConcurrentHashMap<String, KrakenTickerSnapshot>()

        private val _wsPublicConnectedFlow = MutableStateFlow(false)
        val wsPublicConnectedFlow: StateFlow<Boolean> = _wsPublicConnectedFlow.asStateFlow()

        private val _wsPrivateConnectedFlow = MutableStateFlow(false)
        val wsPrivateConnectedFlow: StateFlow<Boolean> = _wsPrivateConnectedFlow.asStateFlow()

        private val _wsTransportStatusFlow = MutableStateFlow("REST Serialized")
        val wsTransportStatusFlow: StateFlow<String> = _wsTransportStatusFlow.asStateFlow()

        private val _wsTickerSnapshotsFlow = MutableStateFlow<Map<String, KrakenTickerSnapshot>>(emptyMap())
        val wsTickerSnapshotsFlow: StateFlow<Map<String, KrakenTickerSnapshot>> = _wsTickerSnapshotsFlow.asStateFlow()

        private val _wsLiveBalanceFlow = MutableStateFlow<KrakenBalanceSnapshot?>(null)
        val wsLiveBalanceFlow: StateFlow<KrakenBalanceSnapshot?> = _wsLiveBalanceFlow.asStateFlow()

        private val _krakenAccountReportFlow = MutableStateFlow<KrakenTrueAccountReport?>(null)
        val krakenAccountReportFlow: StateFlow<KrakenTrueAccountReport?> = _krakenAccountReportFlow.asStateFlow()

        internal fun publishAccountReport(report: KrakenTrueAccountReport?) {
            if (report != null) {
                _krakenAccountReportFlow.value = report
            }
        }

        private const val ACCOUNTING_AUDIT_CACHE_MS = 180_000L

        @Volatile
        private var publicWsSocket: WebSocket? = null

        @Volatile
        private var publicWsJob: Job? = null

        @Volatile
        private var subscribedPublicSymbols: List<String> = emptyList()

        @Volatile
        private var privateWsSocket: WebSocket? = null

        @Volatile
        private var privateWsJob: Job? = null

        @Volatile
        private var currentWsAuthToken: String = ""

        @Volatile
        private var wsAuthTokenFetchedMs: Long = 0L

        private val pendingWsReplies = ConcurrentHashMap<Long, CompletableDeferred<JSONObject>>()
        private val liveWsAssetHoldings = ConcurrentHashMap<String, Double>()
        private val liveWsStakedOrEarnHoldings = ConcurrentHashMap<String, Double>()

        @Volatile
        private var cachedAuditTrades: List<KrakenTradeFill> = emptyList()

        @Volatile
        private var cachedAuditLedgers: List<KrakenLedgerEntry> = emptyList()

        @Volatile
        private var cachedTradesOk: Boolean = false

        @Volatile
        private var cachedLedgersOk: Boolean = false

        @Volatile
        private var lastFullAuditEpochMs: Long = 0L

        private val dailyOhlcCache = ConcurrentHashMap<String, List<OhlcvCandle>>()

        @Volatile
        private var liveWsUsdFree: Double = 0.0

        @Volatile
        private var liveWsEurFree: Double = 0.0

        @Volatile
        private var liveWsGbpFree: Double = 0.0

        @Volatile
        private var liveWsJpyFree: Double = 0.0

        @Volatile
        private var liveWsCadFree: Double = 0.0

        @Volatile
        private var liveWsLockedUsd: Double = 0.0

        @Volatile
        private var liveWsLockedCount: Int = 0

        private fun nextNonce(jumpOffsetMicros: Long = 0L): String {
            while (true) {
                val prev = lastNonce.get()
                val candidate = max(
                    System.currentTimeMillis() * 1000L + jumpOffsetMicros,
                    prev + 1L + jumpOffsetMicros
                )
                if (lastNonce.compareAndSet(prev, candidate)) {
                    return candidate.toString()
                }
            }
        }

        private val _credentialsConfiguredFlow = MutableStateFlow(false)
        val credentialsConfiguredFlow: StateFlow<Boolean> = _credentialsConfiguredFlow.asStateFlow()

        @Volatile
        var onKrakenApiError: ((title: String, detail: String, endpoint: String) -> Unit)? = null

        fun updateManualCredentials(apiKey: String, apiSecret: String) {
            manualApiKey = apiKey.trim()
            manualApiSecret = apiSecret.trim()
            currentWsAuthToken = ""
            wsAuthTokenFetchedMs = 0L
            lastFullAuditEpochMs = 0L
            cachedAuditTrades = emptyList()
            cachedAuditLedgers = emptyList()
            cachedTradesOk = false
            cachedLedgersOk = false
            _krakenAccountReportFlow.value = null
            _credentialsConfiguredFlow.value = isCredentialsConfigured()
        }

        fun invalidateAccountingCache() {
            lastFullAuditEpochMs = 0L
        }

        fun saveManualCredentials(context: Context, apiKey: String, apiSecret: String) {
            val cleanKey = apiKey.trim()
            val cleanSecret = apiSecret.trim()
            context.getSharedPreferences("alphanode_custom_apis", Context.MODE_PRIVATE)
                .edit()
                .putString("custom_kraken_key", cleanKey)
                .putString("custom_kraken_secret", cleanSecret)
                .apply()
            updateManualCredentials(cleanKey, cleanSecret)
        }

        fun syncFromPreferences(context: Context) {
            val prefs = context.getSharedPreferences("alphanode_custom_apis", Context.MODE_PRIVATE)
            manualApiKey = (prefs.getString("custom_kraken_key", "") ?: "").trim()
            manualApiSecret = (prefs.getString("custom_kraken_secret", "") ?: "").trim()
            _credentialsConfiguredFlow.value = isCredentialsConfigured()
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
            if (sym in KRAKEN_XSTOCKS_PAIRS.values) return listOf(sym)
            return PAIR_OVERRIDES[sym] ?: listOf("${sym}USD", "X${sym}ZUSD")
        }

        fun defaultPairSpec(symbol: String): KrakenPairSpec {
            val pair = candidatePairsForSymbol(symbol).first()
            return KrakenPairSpec(
                pairName = pair,
                wsName = "${MarketCatalog.cleanSymbol(symbol)}/USD",
                lotDecimals = 6,
                orderMin = 0.0,
                costMin = 5.0
            )
        }

        private fun updateTransportStatusLabel() {
            val pub = _wsPublicConnectedFlow.value
            val priv = _wsPrivateConnectedFlow.value
            _wsTransportStatusFlow.value = when {
                pub && priv -> "WS v2 + REST Live"
                pub -> "WS Market + REST"
                priv -> "WS Wallet + REST"
                else -> "REST Serialized"
            }
        }
    }

    /**
     * Starts or updates the Kraken public WebSocket v2 (`wss://ws.kraken.com/v2`) ticker feed
     * for live bid/ask/volume/spread telemetry, with automatic reconnection and isolated sends.
     */
    open fun ensurePublicTickerStream(symbols: List<String>, scope: CoroutineScope) {
        val cleanSymbols = symbols.map { MarketCatalog.cleanSymbol(it) }.distinct().take(25)
        if (cleanSymbols.isEmpty()) return
        val symbolsChanged = subscribedPublicSymbols != cleanSymbols
        subscribedPublicSymbols = cleanSymbols

        if (publicWsJob?.isActive == true && _wsPublicConnectedFlow.value) {
            if (symbolsChanged) {
                scope.launch(Dispatchers.IO) {
                    sendPublicTickerSubscriptions(cleanSymbols)
                }
            }
            return
        }
        if (publicWsJob?.isActive == true) return

        publicWsJob = scope.launch(Dispatchers.IO) {
            var backoffMs = 2_000L
            while (isActive) {
                val closedSignal = CompletableDeferred<Unit>()
                try {
                    val req = Request.Builder()
                        .url(KRAKEN_PUBLIC_WS_URL)
                        .header("User-Agent", "AlphaNode-Android/1.0")
                        .build()

                    val listener = object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            publicWsSocket = webSocket
                            _wsPublicConnectedFlow.value = true
                            backoffMs = 2_000L
                            updateTransportStatusLabel()
                            scope.launch(Dispatchers.IO) {
                                sendPublicTickerSubscriptions(subscribedPublicSymbols)
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            handlePublicWsMessage(text)
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            _wsPublicConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            _wsPublicConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            _wsPublicConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }
                    }

                    publicWsSocket = httpClient.newWebSocket(req, listener)
                    closedSignal.await()
                } catch (_: Exception) {
                    _wsPublicConnectedFlow.value = false
                    updateTransportStatusLabel()
                } finally {
                    publicWsSocket = null
                    _wsPublicConnectedFlow.value = false
                    updateTransportStatusLabel()
                }

                if (!isActive) break
                delay(backoffMs)
                backoffMs = min(backoffMs * 2L, 15_000L)
            }
        }
    }

    private suspend fun sendPublicTickerSubscriptions(symbols: List<String>) {
        val socket = publicWsSocket ?: return
        val wsPairs = symbols.map { toWsPairSymbol(it) }
        if (wsPairs.isEmpty()) return
        // Batch into chunks of 8 pairs so Kraken WS frames stay small and well-paced
        wsPairs.chunked(8).forEach { batch ->
            val payload = JSONObject().apply {
                put("method", "subscribe")
                put(
                    "params",
                    JSONObject().apply {
                        put("channel", "ticker")
                        put("symbol", JSONArray(batch))
                        put("event_trigger", "bbo")
                        put("snapshot", true)
                    }
                )
                put("req_id", wsReqIdGen.incrementAndGet())
            }.toString()
            wsCommandMutex.withLock {
                val gap = WS_SEND_GAP_MS - (System.currentTimeMillis() - lastWsSendMs)
                if (gap > 0L) delay(gap)
                socket.send(payload)
                lastWsSendMs = System.currentTimeMillis()
            }
        }
    }

    private fun handlePublicWsMessage(text: String) {
        try {
            val root = JSONObject(text)
            if (root.optString("channel") != "ticker") return
            val dataArr = root.optJSONArray("data") ?: return
            var updated = false
            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val wsSym = item.optString("symbol")
                if (wsSym.isBlank()) continue
                val cleanSym = normalizeWsPairSymbol(wsSym)
                val bid = item.optDouble("bid", Double.NaN).takeIf { !it.isNaN() } ?: 0.0
                val ask = item.optDouble("ask", Double.NaN).takeIf { !it.isNaN() } ?: 0.0
                val last = item.optDouble("last", Double.NaN).takeIf { !it.isNaN() } ?: ((bid + ask) / 2.0)
                val vol = item.optDouble("volume", Double.NaN).takeIf { !it.isNaN() } ?: 0.0
                val vwap = item.optDouble("vwap", Double.NaN).takeIf { !it.isNaN() } ?: last
                val low = item.optDouble("low", Double.NaN).takeIf { !it.isNaN() } ?: last
                val high = item.optDouble("high", Double.NaN).takeIf { !it.isNaN() } ?: last
                val snap = KrakenTickerSnapshot(
                    symbol = cleanSym,
                    pairName = candidatePairsForSymbol(cleanSym).first(),
                    wsName = wsSym,
                    bidPriceUsd = bid,
                    askPriceUsd = ask,
                    lastPriceUsd = last,
                    volume24h = vol,
                    vwap24hUsd = vwap,
                    low24hUsd = low,
                    high24hUsd = high,
                    spreadPct = computeSpreadPct(bid, ask),
                    timestampMs = System.currentTimeMillis()
                )
                tickerCache[cleanSym] = snap
                updated = true
            }
            if (updated) {
                _wsTickerSnapshotsFlow.value = tickerCache.toMap()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Connects to Kraken Authenticated WebSocket v2 (`wss://ws-auth.kraken.com/v2`) using a short-lived
     * token from `/0/private/GetWebSocketsToken` and subscribes to live `balances` updates so
     * every Wallet screen stays synchronized in real time.
     */
    open fun ensurePrivateWalletStream(scope: CoroutineScope) {
        if (!isCredentialsConfigured()) return
        if (privateWsJob?.isActive == true) return

        privateWsJob = scope.launch(Dispatchers.IO) {
            var backoffMs = 2_500L
            while (isActive && isCredentialsConfigured()) {
                val closedSignal = CompletableDeferred<Unit>()
                try {
                    val token = fetchWebSocketToken()
                    currentWsAuthToken = token
                    wsAuthTokenFetchedMs = System.currentTimeMillis()

                    val req = Request.Builder()
                        .url(KRAKEN_PRIVATE_WS_URL)
                        .header("User-Agent", "AlphaNode-Android/1.0")
                        .build()

                    val listener = object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            privateWsSocket = webSocket
                            _wsPrivateConnectedFlow.value = true
                            backoffMs = 2_500L
                            updateTransportStatusLabel()
                            scope.launch(Dispatchers.IO) {
                                sendPrivateBalancesSubscribe(webSocket, token)
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            handlePrivateWsMessage(text)
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            _wsPrivateConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            _wsPrivateConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            _wsPrivateConnectedFlow.value = false
                            updateTransportStatusLabel()
                            closedSignal.complete(Unit)
                        }
                    }

                    privateWsSocket = httpClient.newWebSocket(req, listener)
                    closedSignal.await()
                } catch (_: Exception) {
                    _wsPrivateConnectedFlow.value = false
                    updateTransportStatusLabel()
                } finally {
                    privateWsSocket = null
                    _wsPrivateConnectedFlow.value = false
                    updateTransportStatusLabel()
                }

                if (!isActive || !isCredentialsConfigured()) break
                delay(backoffMs)
                backoffMs = min(backoffMs * 2L, 20_000L)
            }
        }
    }

    fun stopPrivateWalletStream() {
        privateWsJob?.cancel()
        privateWsJob = null
        try {
            privateWsSocket?.close(1000, "Client stopped")
        } catch (_: Exception) {
        }
        privateWsSocket = null
        currentWsAuthToken = ""
        wsAuthTokenFetchedMs = 0L
        _wsPrivateConnectedFlow.value = false
        updateTransportStatusLabel()
    }

    private suspend fun sendPrivateBalancesSubscribe(socket: WebSocket, token: String) {
        val payload = JSONObject().apply {
            put("method", "subscribe")
            put(
                "params",
                JSONObject().apply {
                    put("channel", "balances")
                    put("token", token)
                    put("snapshot", true)
                }
            )
            put("req_id", wsReqIdGen.incrementAndGet())
        }.toString()
        wsCommandMutex.withLock {
            val gap = WS_SEND_GAP_MS - (System.currentTimeMillis() - lastWsSendMs)
            if (gap > 0L) delay(gap)
            socket.send(payload)
            lastWsSendMs = System.currentTimeMillis()
        }
    }

    private fun handlePrivateWsMessage(text: String) {
        try {
            val root = JSONObject(text)
            val reqId = root.optLong("req_id", -1L)
            if (reqId > 0L) {
                pendingWsReplies.remove(reqId)?.complete(root)
            }

            if (root.optString("channel") == "balances") {
                val msgType = root.optString("type")
                val dataArr = root.optJSONArray("data") ?: return
                if (msgType == "snapshot") {
                    liveWsAssetHoldings.clear()
                    liveWsStakedOrEarnHoldings.clear()
                    liveWsUsdFree = 0.0
                    liveWsEurFree = 0.0
                    liveWsGbpFree = 0.0
                    liveWsJpyFree = 0.0
                    liveWsCadFree = 0.0
                    liveWsLockedUsd = 0.0
                    liveWsLockedCount = 0
                }
                for (i in 0 until dataArr.length()) {
                    val entry = dataArr.optJSONObject(i) ?: continue
                    val rawAsset = entry.optString("asset")
                    val balanceVal = entry.optDouble("balance", Double.NaN)
                        .takeIf { !it.isNaN() }
                        ?: entry.optString("balance").toDoubleOrNull()
                        ?: continue
                    if (rawAsset.isBlank()) continue
                    val normalized = normalizeSpotBalanceAsset(rawAsset)
                    if (normalized == null) {
                        liveWsLockedCount += 1
                        val underlying = KrakenAccountingEngine.normalizeUnderlyingAsset(rawAsset)
                        if (underlying.isNotBlank()) {
                            if (balanceVal > 1e-10) {
                                liveWsStakedOrEarnHoldings[underlying] = max(0.0, balanceVal)
                            } else {
                                liveWsStakedOrEarnHoldings.remove(underlying)
                            }
                        }
                        val upperRaw = rawAsset.trim().uppercase(Locale.US)
                        if (upperRaw.startsWith("USD") || upperRaw.startsWith("ZUSD")) {
                            liveWsLockedUsd = max(0.0, balanceVal)
                        }
                        continue
                    }
                    when (normalized) {
                        "USD" -> liveWsUsdFree = max(0.0, balanceVal)
                        "EUR" -> liveWsEurFree = max(0.0, balanceVal)
                        "GBP" -> liveWsGbpFree = max(0.0, balanceVal)
                        "JPY" -> liveWsJpyFree = max(0.0, balanceVal)
                        "CAD" -> liveWsCadFree = max(0.0, balanceVal)
                        else -> {
                            if (balanceVal > 1e-10) {
                                liveWsAssetHoldings[normalized] = balanceVal
                            } else {
                                liveWsAssetHoldings.remove(normalized)
                            }
                        }
                    }
                }
                val prevSnap = _wsLiveBalanceFlow.value
                _wsLiveBalanceFlow.value = KrakenBalanceSnapshot(
                    usdFree = liveWsUsdFree,
                    assetBalances = liveWsAssetHoldings.toMap(),
                    lockedNonSpotUsd = prevSnap?.lockedNonSpotUsd ?: liveWsLockedUsd,
                    lockedAssetCount = liveWsLockedCount,
                    eurFree = liveWsEurFree,
                    gbpFree = liveWsGbpFree,
                    jpyFree = liveWsJpyFree,
                    cadFree = liveWsCadFree,
                    fetchedEpochMs = System.currentTimeMillis(),
                    sourceTransport = "WS v2",
                    heldInOrdersByAsset = prevSnap?.heldInOrdersByAsset ?: emptyMap(),
                    stakedOrEarnBalances = liveWsStakedOrEarnHoldings.toMap(),
                    accountingReport = prevSnap?.accountingReport ?: _krakenAccountReportFlow.value
                )
            }
        } catch (_: Exception) {
        }
    }

    suspend fun fetchWebSocketToken(): String = withContext(Dispatchers.IO) {
        val respJson = executePrivatePost(
            uriPath = "/0/private/GetWebSocketsToken",
            params = emptyMap(),
            notifyGlobalError = false
        )
        val token = respJson.optJSONObject("result")?.optString("token").orEmpty()
        if (token.isBlank()) {
            throw KrakenApiException(
                title = "Kraken WS Token Error",
                detail = "GetWebSocketsToken returned an empty token.",
                endpoint = "/0/private/GetWebSocketsToken"
            )
        }
        token
    }

    suspend fun fetchPublicOhlc(
        symbol: String,
        intervalMinutes: Int
    ): List<OhlcvCandle> = withContext(Dispatchers.IO) {
        publicRequestMutex.withLock {
            val gap = PUBLIC_REST_GAP_MS - (System.currentTimeMillis() - lastPublicRestEndMs)
            if (gap > 0L) delay(gap)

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
                            lastPublicRestEndMs = System.currentTimeMillis()
                            return@withContext candles
                        }
                    }
                } catch (e: Exception) {
                    lastError = e
                }
            }
            lastPublicRestEndMs = System.currentTimeMillis()
            throw lastError ?: RuntimeException("Unable to fetch Kraken OHLC for $symbol")
        }
    }

    suspend fun fetchPublicTicker(symbol: String): KrakenTickerSnapshot? = withContext(Dispatchers.IO) {
        val cleanSym = MarketCatalog.cleanSymbol(symbol)
        val cached = tickerCache[cleanSym]
        if (cached != null && System.currentTimeMillis() - cached.timestampMs <= TICKER_CACHE_FRESH_MS) {
            return@withContext cached
        }

        publicRequestMutex.withLock {
            // Re-check inside lock in case a concurrent caller just populated it
            val rechecked = tickerCache[cleanSym]
            if (rechecked != null && System.currentTimeMillis() - rechecked.timestampMs <= TICKER_CACHE_FRESH_MS) {
                return@withContext rechecked
            }

            val gap = PUBLIC_REST_GAP_MS - (System.currentTimeMillis() - lastPublicRestEndMs)
            if (gap > 0L) delay(gap)

            val candidates = candidatePairsForSymbol(cleanSym)
            for (pair in candidates) {
                try {
                    val url = "$KRAKEN_BASE_URL/0/public/Ticker?pair=$pair"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "AlphaNode-Android/1.0")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.string().orEmpty()
                        val root = JSONObject(body)
                        val errs = root.optJSONArray("error")
                        if (errs != null && errs.length() > 0) return@use
                        val resObj = root.optJSONObject("result") ?: return@use
                        val keys = resObj.keys()
                        if (!keys.hasNext()) return@use
                        val meta = resObj.optJSONObject(keys.next()) ?: return@use

                        val ask = meta.optJSONArray("a")?.optString(0)?.toDoubleOrNull() ?: 0.0
                        val bid = meta.optJSONArray("b")?.optString(0)?.toDoubleOrNull() ?: 0.0
                        val last = meta.optJSONArray("c")?.optString(0)?.toDoubleOrNull() ?: ((ask + bid) / 2.0)
                        val vol24h = meta.optJSONArray("v")?.optString(1)?.toDoubleOrNull() ?: 0.0
                        val vwap24h = meta.optJSONArray("p")?.optString(1)?.toDoubleOrNull() ?: last
                        val low24h = meta.optJSONArray("l")?.optString(1)?.toDoubleOrNull() ?: last
                        val high24h = meta.optJSONArray("h")?.optString(1)?.toDoubleOrNull() ?: last

                        val snap = KrakenTickerSnapshot(
                            symbol = cleanSym,
                            pairName = pair,
                            wsName = "$cleanSym/USD",
                            bidPriceUsd = bid,
                            askPriceUsd = ask,
                            lastPriceUsd = last,
                            volume24h = vol24h,
                            vwap24hUsd = vwap24h,
                            low24hUsd = low24h,
                            high24hUsd = high24h,
                            spreadPct = computeSpreadPct(bid, ask),
                            timestampMs = System.currentTimeMillis()
                        )
                        tickerCache[cleanSym] = snap
                        _wsTickerSnapshotsFlow.value = tickerCache.toMap()
                        lastPublicRestEndMs = System.currentTimeMillis()
                        return@withContext snap
                    }
                } catch (_: Exception) {
                }
            }
            lastPublicRestEndMs = System.currentTimeMillis()
            tickerCache[cleanSym]
        }
    }

    open suspend fun getOrFetchPairSpec(symbol: String): KrakenPairSpec = withContext(Dispatchers.IO) {
        val cleanSym = MarketCatalog.cleanSymbol(symbol)
        pairSpecCache[cleanSym]?.let { return@withContext it }

        publicRequestMutex.withLock {
            pairSpecCache[cleanSym]?.let { return@withContext it }
            val gap = PUBLIC_REST_GAP_MS - (System.currentTimeMillis() - lastPublicRestEndMs)
            if (gap > 0L) delay(gap)

            val candidates = candidatePairsForSymbol(cleanSym)
            for (pair in candidates) {
                try {
                    val url = "$KRAKEN_BASE_URL/0/public/AssetPairs?pair=$pair"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "AlphaNode-Android/1.0")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.string().orEmpty()
                        val root = JSONObject(body)
                        val errs = root.optJSONArray("error")
                        if (errs != null && errs.length() > 0) return@use
                        val resObj = root.optJSONObject("result") ?: return@use
                        val keys = resObj.keys()
                        if (!keys.hasNext()) return@use
                        val firstKey = keys.next()
                        val meta = resObj.optJSONObject(firstKey) ?: return@use
                        val spec = KrakenPairSpec(
                            pairName = meta.optString("altname", pair).ifBlank { pair },
                            wsName = meta.optString("wsname", "$cleanSym/USD"),
                            lotDecimals = meta.optInt("lot_decimals", 6).coerceIn(0, 8),
                            orderMin = meta.optString("ordermin").toDoubleOrNull() ?: 0.0,
                            costMin = meta.optString("costmin").toDoubleOrNull() ?: 5.0
                        )
                        pairSpecCache[cleanSym] = spec
                        lastPublicRestEndMs = System.currentTimeMillis()
                        return@withContext spec
                    }
                } catch (_: Exception) {
                }
            }
            lastPublicRestEndMs = System.currentTimeMillis()
            defaultPairSpec(cleanSym)
        }
    }

    @Volatile
    private var valuationSpotPricesUsd: Map<String, Double> = emptyMap()

    @Volatile
    private var valuationFxRates: Map<String, Double> = emptyMap()

    open fun setValuationContext(spotPricesUsd: Map<String, Double>, fxRates: Map<String, Double>) {
        valuationSpotPricesUsd = spotPricesUsd
        valuationFxRates = fxRates
    }

    open suspend fun fetchLiveBalances(): KrakenBalanceSnapshot =
        fetchLiveBalancesWithAccounting(
            forceFullAudit = false,
            spotPricesUsd = valuationSpotPricesUsd,
            fxRates = valuationFxRates
        )

    open suspend fun fetchLiveBalancesWithAccounting(
        forceFullAudit: Boolean = false,
        spotPricesUsd: Map<String, Double> = emptyMap(),
        fxRates: Map<String, Double> = emptyMap()
    ): KrakenBalanceSnapshot = withContext(Dispatchers.IO) {
        // 1. Prefer BalanceEx (exposes hold_trade open order locks); fall back seamlessly to Balance
        val balanceExEntries: Map<String, KrakenBalanceExEntry> = try {
            val exResp = executePrivatePost(
                uriPath = "/0/private/BalanceEx",
                params = emptyMap(),
                notifyGlobalError = false
            )
            KrakenAccountingEngine.parseBalanceExMap(exResp.optJSONObject("result") ?: JSONObject())
        } catch (_: Exception) {
            val balResp = executePrivatePost(
                uriPath = "/0/private/Balance",
                params = emptyMap(),
                notifyGlobalError = false
            )
            val res = balResp.optJSONObject("result") ?: JSONObject()
            val fallback = LinkedHashMap<String, KrakenBalanceExEntry>()
            val keys = res.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val amount = res.optString(rawKey).toDoubleOrNull()
                    ?: res.optDouble(rawKey, Double.NaN).takeIf { !it.isNaN() }
                    ?: 0.0
                if (amount > 0.0) {
                    fallback[rawKey] = KrakenBalanceExEntry(rawKey = rawKey, balance = amount, holdTrade = 0.0)
                }
            }
            fallback
        }

        // 2. TradeBalance gives Kraken's authoritative equivalent USD balance & equity
        val tradeBalanceSnap = try {
            val tbResp = executePrivatePost(
                uriPath = "/0/private/TradeBalance",
                params = mapOf("asset" to "ZUSD"),
                notifyGlobalError = false
            )
            tbResp.optJSONObject("result")?.let { KrakenAccountingEngine.parseTradeBalance(it) }
        } catch (_: Exception) {
            null
        }

        // 3. TradesHistory + Ledgers (cached up to 3 minutes unless forced so 20s ticks stay rate-limit friendly)
        val nowMs = System.currentTimeMillis()
        val auditDue = forceFullAudit ||
            lastFullAuditEpochMs == 0L ||
            (nowMs - lastFullAuditEpochMs) >= ACCOUNTING_AUDIT_CACHE_MS

        var trades: List<KrakenTradeFill> = cachedAuditTrades
        var ledgers: List<KrakenLedgerEntry> = cachedAuditLedgers
        var tradesOk = cachedTradesOk
        var ledgersOk = cachedLedgersOk

        if (auditDue) {
            val fetchedTrades = try {
                fetchTradesHistoryPaged(maxPages = 5) to true
            } catch (_: Exception) {
                cachedAuditTrades to false
            }
            trades = fetchedTrades.first
            tradesOk = fetchedTrades.second

            val fetchedLedgers = try {
                fetchLedgersPaged(maxPages = 5) to true
            } catch (_: Exception) {
                cachedAuditLedgers to false
            }
            ledgers = fetchedLedgers.first
            ledgersOk = fetchedLedgers.second

            if (tradesOk) cachedAuditTrades = trades
            if (ledgersOk) cachedAuditLedgers = ledgers
            cachedTradesOk = tradesOk
            cachedLedgersOk = ledgersOk
            lastFullAuditEpochMs = nowMs
        }

        // 4. Resolve spot prices map (caller quotes -> tickerCache -> public ticker fetch for held coins)
        val resolvedPrices = HashMap<String, Double>(spotPricesUsd)
        for ((sym, ticker) in tickerCache) {
            if ((resolvedPrices[sym] ?: 0.0) <= 0.0 && ticker.lastPriceUsd > 0.0) {
                resolvedPrices[sym] = ticker.lastPriceUsd
            }
        }
        val heldAssets = balanceExEntries.keys
            .map { KrakenAccountingEngine.normalizeUnderlyingAsset(it) }
            .filter { it.isNotBlank() && !KrakenAccountingEngine.isFiatAsset(it) }
            .distinct()
        for (sym in heldAssets) {
            if ((resolvedPrices[sym] ?: 0.0) <= 0.0) {
                if (sym == "USDC" || sym == "USDT") {
                    resolvedPrices[sym] = 1.0
                } else {
                    try {
                        val t = fetchPublicTicker(sym)
                        if (t != null && t.lastPriceUsd > 0.0) {
                            resolvedPrices[sym] = t.lastPriceUsd
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        // Prefetch daily historical OHLC candles for any non-fiat deposits so crypto deposits are priced at deposit date
        val depositCryptoAssets = ledgers
            .filter { it.type == "deposit" && !KrakenAccountingEngine.isFiatAsset(it.normalizedAsset) }
            .map { it.normalizedAsset }
            .distinct()
        for (sym in depositCryptoAssets) {
            if (!dailyOhlcCache.containsKey(sym)) {
                try {
                    val dailyCandles = fetchPublicOhlc(sym, intervalMinutes = 1440)
                    if (dailyCandles.isNotEmpty()) {
                        dailyOhlcCache[sym] = dailyCandles
                    }
                } catch (_: Exception) {
                }
            }
        }

        val historicalPriceLookup: (String, Long) -> Double? = { sym, tsSec ->
            val candles = dailyOhlcCache[sym]
            if (candles.isNullOrEmpty()) {
                null
            } else {
                candles.minByOrNull { kotlin.math.abs(it.timestampSec - tsSec) }?.close?.takeIf { it > 0.0 }
            }
        }

        val report = KrakenAccountingEngine.computeTrueAccountReport(
            balanceExEntries = balanceExEntries,
            tradeBalance = tradeBalanceSnap,
            trades = trades,
            ledgers = ledgers,
            spotPricesUsd = resolvedPrices,
            fxRates = fxRates,
            historicalPriceLookup = historicalPriceLookup,
            tradesQuerySucceeded = tradesOk,
            ledgersQuerySucceeded = ledgersOk
        )
        _krakenAccountReportFlow.value = report

        // 5. Build KrakenBalanceSnapshot keeping spot-available balances separate from earn/order holds
        var usdFree = 0.0
        var eurFree = 0.0
        var gbpFree = 0.0
        var jpyFree = 0.0
        var cadFree = 0.0
        var lockedNonSpotUsd = report.stakedEarnTotalUsd + report.heldInOrdersTotalUsd
        var lockedAssetCount = 0
        val spotAssetsMap = mutableMapOf<String, Double>()
        val heldInOrdersMap = mutableMapOf<String, Double>()
        val stakedEarnMap = mutableMapOf<String, Double>()

        for ((rawKey, entry) in balanceExEntries) {
            val spotNorm = normalizeSpotBalanceAsset(rawKey)
            val underlying = KrakenAccountingEngine.normalizeUnderlyingAsset(rawKey)
            if (spotNorm == null) {
                lockedAssetCount += 1
                if (underlying.isNotBlank() && entry.balance > 0.0) {
                    stakedEarnMap[underlying] = (stakedEarnMap[underlying] ?: 0.0) + entry.balance
                }
                continue
            }
            if (entry.holdTrade > 0.0) {
                lockedAssetCount += 1
                heldInOrdersMap[spotNorm] = (heldInOrdersMap[spotNorm] ?: 0.0) + entry.holdTrade
            }
            val freeBal = entry.freeBalance
            when (spotNorm) {
                "USD" -> usdFree += freeBal
                "EUR" -> eurFree += freeBal
                "GBP" -> gbpFree += freeBal
                "JPY" -> jpyFree += freeBal
                "CAD" -> cadFree += freeBal
                else -> if (freeBal > 1e-12) {
                    spotAssetsMap[spotNorm] = (spotAssetsMap[spotNorm] ?: 0.0) + freeBal
                }
            }
        }

        val parsed = KrakenBalanceSnapshot(
            usdFree = usdFree,
            assetBalances = spotAssetsMap,
            lockedNonSpotUsd = lockedNonSpotUsd,
            lockedAssetCount = lockedAssetCount,
            eurFree = eurFree,
            gbpFree = gbpFree,
            jpyFree = jpyFree,
            cadFree = cadFree,
            fetchedEpochMs = System.currentTimeMillis(),
            sourceTransport = "REST",
            heldInOrdersByAsset = heldInOrdersMap,
            stakedOrEarnBalances = stakedEarnMap,
            accountingReport = report
        )

        // Seed live WS mirror cache so future WS updates start cleanly from exact REST state
        liveWsUsdFree = parsed.usdFree
        liveWsEurFree = parsed.eurFree
        liveWsGbpFree = parsed.gbpFree
        liveWsJpyFree = parsed.jpyFree
        liveWsCadFree = parsed.cadFree
        liveWsLockedUsd = parsed.lockedNonSpotUsd
        liveWsLockedCount = parsed.lockedAssetCount
        liveWsAssetHoldings.clear()
        liveWsAssetHoldings.putAll(parsed.assetBalances)
        liveWsStakedOrEarnHoldings.clear()
        liveWsStakedOrEarnHoldings.putAll(stakedEarnMap)
        _wsLiveBalanceFlow.value = parsed
        parsed
    }

    private suspend fun fetchTradesHistoryPaged(maxPages: Int = 5): List<KrakenTradeFill> {
        val all = ArrayList<KrakenTradeFill>()
        var offset = 0
        for (page in 0 until maxPages) {
            val resp = executePrivatePost(
                uriPath = "/0/private/TradesHistory",
                params = mapOf("trades" to "true", "ofs" to offset.toString()),
                notifyGlobalError = false
            )
            val resultObj = resp.optJSONObject("result") ?: break
            val totalCount = resultObj.optInt("count", 0)
            val pageRows = KrakenAccountingEngine.parseTradesHistory(resultObj)
            if (pageRows.isEmpty()) break
            all.addAll(pageRows)
            offset += pageRows.size
            if (totalCount > 0 && offset >= totalCount) break
            if (pageRows.size < 50) break
        }
        return all.distinctBy { it.txid }.sortedBy { it.timeSec }
    }

    private suspend fun fetchLedgersPaged(maxPages: Int = 5): List<KrakenLedgerEntry> {
        val all = ArrayList<KrakenLedgerEntry>()
        var offset = 0
        for (page in 0 until maxPages) {
            val resp = executePrivatePost(
                uriPath = "/0/private/Ledgers",
                params = mapOf("ofs" to offset.toString()),
                notifyGlobalError = false
            )
            val resultObj = resp.optJSONObject("result") ?: break
            val totalCount = resultObj.optInt("count", 0)
            val pageRows = KrakenAccountingEngine.parseLedgers(resultObj)
            if (pageRows.isEmpty()) break
            all.addAll(pageRows)
            offset += pageRows.size
            if (totalCount > 0 && offset >= totalCount) break
            if (pageRows.size < 50) break
        }
        return all.distinctBy { it.ledgerId }.sortedBy { it.timeSec }
    }

    suspend fun submitMarketOrder(
        symbol: String,
        side: String,
        volume: Double,
        referencePriceUsd: Double
    ): KrakenOrderResult = withContext(Dispatchers.IO) {
        val pairSpec = getOrFetchPairSpec(symbol)
        val pair = pairSpec.pairName
        val cleanVolume = formatKrakenVolume(volume, pairSpec.lotDecimals)
        val numericVol = cleanVolume.toDoubleOrNull() ?: 0.0
        val estimatedNotionalUsd = numericVol * referencePriceUsd

        if (numericVol <= 0.0) {
            throw KrakenApiException(
                title = "Order Volume Too Small ($symbol)",
                detail = "Order volume rounded to 0 for $pair (${pairSpec.lotDecimals} decimal limit).",
                endpoint = "/0/private/AddOrder ($symbol)"
            )
        }
        if (pairSpec.orderMin > 0.0 && numericVol + 1e-12 < pairSpec.orderMin) {
            throw KrakenApiException(
                title = "Kraken Minimum Volume Not Met ($symbol)",
                detail = "Requested ${formatKrakenVolume(numericVol, pairSpec.lotDecimals)} $symbol is below Kraken's minimum order volume (${formatKrakenVolume(pairSpec.orderMin, pairSpec.lotDecimals)} $symbol).",
                endpoint = "/0/private/AddOrder ($symbol)"
            )
        }
        if (referencePriceUsd > 0.0 && pairSpec.costMin > 0.0 && estimatedNotionalUsd + 0.01 < pairSpec.costMin) {
            throw KrakenApiException(
                title = "Kraken Minimum Notional Not Met ($symbol)",
                detail = "Order value \$${"%.2f".format(Locale.US, estimatedNotionalUsd)} is below Kraken's \$${"%.2f".format(Locale.US, pairSpec.costMin)} minimum cost for $pair.",
                endpoint = "/0/private/AddOrder ($symbol)"
            )
        }

        // Try WebSocket v2 low-latency add_order only if socket + fresh token are active and serialize send.
        val wsSocket = privateWsSocket
        val token = currentWsAuthToken
        val tokenFresh = token.isNotBlank() && (System.currentTimeMillis() - wsAuthTokenFetchedMs) < 780_000L
        if (_wsPrivateConnectedFlow.value && wsSocket != null && tokenFresh) {
            val wsAttempt = trySubmitOrderViaWs(
                socket = wsSocket,
                token = token,
                wsSymbol = pairSpec.wsName.ifBlank { toWsPairSymbol(symbol) },
                side = side.lowercase(Locale.US),
                volume = numericVol
            )
            if (wsAttempt != null) {
                invalidateAccountingCache()
                return@withContext KrakenOrderResult(
                    txid = wsAttempt,
                    description = "$side $cleanVolume ${pairSpec.wsName} @ WS market",
                    filledUnits = numericVol,
                    executionPriceUsd = referencePriceUsd
                )
            }
        }

        val params = mapOf(
            "pair" to pair,
            "type" to side.lowercase(Locale.US),
            "ordertype" to "market",
            "volume" to cleanVolume
        )

        val respJson = executePrivatePost(
            uriPath = "/0/private/AddOrder",
            params = params,
            notifyGlobalError = false
        )
        val result = respJson.optJSONObject("result")
            ?: throw KrakenApiException(
                title = "Kraken Empty Order Response",
                detail = "Kraken AddOrder returned empty result for $pair.",
                endpoint = "/0/private/AddOrder ($symbol)"
            )
        val txidArr = result.optJSONArray("txid")
        val txid = if (txidArr != null && txidArr.length() > 0) txidArr.optString(0) else "KRAKEN-ORDER"
        val descr = result.optJSONObject("descr")?.optString("order") ?: "$side $cleanVolume $pair @ market"

        invalidateAccountingCache()
        KrakenOrderResult(
            txid = txid,
            description = descr,
            filledUnits = numericVol,
            executionPriceUsd = referencePriceUsd
        )
    }

    /**
     * Attempts a single serialized WS v2 `add_order`. Returns order_id on explicit ack,
     * returns `null` ONLY if transmission failed before hitting Kraken so caller can safely
     * fall back to REST `/0/private/AddOrder` without any double-fill risk.
     */
    private suspend fun trySubmitOrderViaWs(
        socket: WebSocket,
        token: String,
        wsSymbol: String,
        side: String,
        volume: Double
    ): String? {
        val reqId = wsReqIdGen.incrementAndGet()
        val reply = CompletableDeferred<JSONObject>()
        pendingWsReplies[reqId] = reply

        val payload = JSONObject().apply {
            put("method", "add_order")
            put(
                "params",
                JSONObject().apply {
                    put("token", token)
                    put("symbol", wsSymbol)
                    put("side", side)
                    put("order_type", "market")
                    put("order_qty", volume)
                }
            )
            put("req_id", reqId)
        }.toString()

        val sent = wsCommandMutex.withLock {
            val gap = WS_SEND_GAP_MS - (System.currentTimeMillis() - lastWsSendMs)
            if (gap > 0L) delay(gap)
            val ok = socket.send(payload)
            lastWsSendMs = System.currentTimeMillis()
            ok
        }
        if (!sent) {
            pendingWsReplies.remove(reqId)
            return null
        }

        val resp = withTimeoutOrNull(4_500L) { reply.await() }
        if (resp == null) {
            pendingWsReplies.remove(reqId)
            throw KrakenApiException(
                title = "Kraken WS Order Confirmation Timeout",
                detail = "Order frame for $wsSymbol was dispatched over WS v2; timed out waiting for confirmation. Verify open orders before retrying.",
                endpoint = "wss://ws-auth.kraken.com/v2 (add_order)"
            )
        }
        if (!resp.optBoolean("success", false)) {
            val errMsg = resp.optString("error").ifBlank { "Kraken WS order rejected." }
            throw KrakenApiException(
                title = "Kraken Exchange WS Order Error",
                detail = errMsg,
                endpoint = "wss://ws-auth.kraken.com/v2 (add_order)"
            )
        }
        return resp.optJSONObject("result")?.optString("order_id").orEmpty().ifBlank { "KRAKEN-WS-$reqId" }
    }

    suspend fun submitTrailingStopSellOrder(
        symbol: String,
        volume: Double,
        trailPercent: Double,
        referencePriceUsd: Double
    ): KrakenOrderResult = withContext(Dispatchers.IO) {
        val pairSpec = getOrFetchPairSpec(symbol)
        val pair = pairSpec.pairName
        val formattedVol = formatKrakenVolume(volume, pairSpec.lotDecimals)
        val numericVol = formattedVol.toDoubleOrNull() ?: 0.0
        if (numericVol <= 0.0 || (pairSpec.orderMin > 0.0 && numericVol < pairSpec.orderMin)) {
            throw KrakenApiException(
                title = "Trailing Stop Skipped ($symbol)",
                detail = "Position size is below Kraken pair minimum; local high-water-mark trailing stop remains active.",
                endpoint = "/0/private/AddOrder ($symbol)"
            )
        }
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
            params = params,
            notifyGlobalError = false,
            allowNonceRetry = true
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
            filledUnits = numericVol,
            executionPriceUsd = referencePriceUsd
        )
    }

    suspend fun cancelOrder(txid: String): Boolean = withContext(Dispatchers.IO) {
        if (txid.isBlank()) return@withContext false

        // Attempt WS v2 cancel_order first if connected, otherwise fall back to serialized REST
        val wsSocket = privateWsSocket
        val token = currentWsAuthToken
        if (_wsPrivateConnectedFlow.value && wsSocket != null && token.isNotBlank()) {
            try {
                val reqId = wsReqIdGen.incrementAndGet()
                val reply = CompletableDeferred<JSONObject>()
                pendingWsReplies[reqId] = reply
                val payload = JSONObject().apply {
                    put("method", "cancel_order")
                    put(
                        "params",
                        JSONObject().apply {
                            put("token", token)
                            put("order_id", JSONArray(listOf(txid)))
                        }
                    )
                    put("req_id", reqId)
                }.toString()
                val sent = wsCommandMutex.withLock {
                    val gap = WS_SEND_GAP_MS - (System.currentTimeMillis() - lastWsSendMs)
                    if (gap > 0L) delay(gap)
                    val ok = wsSocket.send(payload)
                    lastWsSendMs = System.currentTimeMillis()
                    ok
                }
                if (sent) {
                    val resp = withTimeoutOrNull(2_500L) { reply.await() }
                    pendingWsReplies.remove(reqId)
                    if (resp != null && resp.optBoolean("success", false)) {
                        return@withContext true
                    }
                } else {
                    pendingWsReplies.remove(reqId)
                }
            } catch (_: Exception) {
            }
        }

        try {
            executePrivatePost(
                uriPath = "/0/private/CancelOrder",
                params = mapOf("txid" to txid),
                notifyGlobalError = false
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchWithdrawalFeeEstimate(
        asset: String,
        keyName: String,
        amount: Double
    ): Double = withContext(Dispatchers.IO) {
        val cleanAsset = MarketCatalog.cleanSymbol(asset).ifBlank { "USDC" }
        val cleanKey = keyName.trim()
        if (cleanKey.isBlank() || amount <= 0.0) return@withContext 0.0
        val respJson = executePrivatePost(
            uriPath = "/0/private/WithdrawInfo",
            params = mapOf(
                "asset" to cleanAsset,
                "key" to cleanKey,
                "amount" to formatKrakenVolume(amount, 6)
            ),
            notifyGlobalError = false
        )
        val result = respJson.optJSONObject("result")
        result?.optString("fee", "0")?.toDoubleOrNull() ?: 0.0
    }

    suspend fun submitCryptoWithdrawal(
        asset: String,
        keyName: String,
        amount: Double
    ): KrakenWithdrawalResult = withContext(Dispatchers.IO) {
        val cleanAsset = MarketCatalog.cleanSymbol(asset).ifBlank { "USDC" }
        val cleanKey = keyName.trim()
        if (cleanKey.isBlank()) {
            throw KrakenApiException(
                title = "Kraken Withdrawal Key Required",
                detail = "Enter the allowlisted Kraken withdrawal address name (e.g., Alpaca-USDC) configured in your Kraken Security settings.",
                endpoint = "/0/private/Withdraw"
            )
        }
        if (amount <= 0.0) {
            throw KrakenApiException(
                title = "Invalid Transfer Amount",
                detail = "Withdrawal amount must be greater than zero.",
                endpoint = "/0/private/Withdraw"
            )
        }
        val feeEst = try {
            fetchWithdrawalFeeEstimate(cleanAsset, cleanKey, amount)
        } catch (_: Exception) {
            0.0
        }
        val respJson = executePrivatePost(
            uriPath = "/0/private/Withdraw",
            params = mapOf(
                "asset" to cleanAsset,
                "key" to cleanKey,
                "amount" to formatKrakenVolume(amount, 6)
            ),
            notifyGlobalError = false
        )
        val result = respJson.optJSONObject("result")
            ?: throw KrakenApiException(
                title = "Kraken Empty Withdraw Response",
                detail = "Kraken /0/private/Withdraw returned an empty result.",
                endpoint = "/0/private/Withdraw"
            )
        val refid = result.optString("refid", "").ifBlank { "KR-WD-${System.currentTimeMillis()}" }
        invalidateAccountingCache()
        KrakenWithdrawalResult(
            refid = refid,
            asset = cleanAsset,
            amount = amount,
            estimatedFee = feeEst,
            keyName = cleanKey
        )
    }

    private suspend fun executePrivatePost(
        uriPath: String,
        params: Map<String, String>,
        notifyGlobalError: Boolean = false,
        allowNonceRetry: Boolean = true
    ): JSONObject = privateRequestMutex.withLock {
        if (!isCredentialsConfigured()) {
            val msg = "Kraken API credentials are not configured. Enter your Kraken API Key and Secret manually in the API Keys panel."
            if (notifyGlobalError) {
                onKrakenApiError?.invoke("Kraken API Credentials Missing", msg, uriPath)
            }
            throw KrakenApiException("Kraken API Credentials Missing", msg, uriPath)
        }

        // Strict inter-request pacing so sequential requests never race nonces or rate limits
        val gap = PRIVATE_REST_GAP_MS - (System.currentTimeMillis() - lastPrivateRestEndMs)
        if (gap > 0L) delay(gap)

        val apiKey = manualApiKey.trim()
        val apiSecret = manualApiSecret.trim()

        var attempt = 0
        var lastException: Exception? = null
        try {
            while (attempt < 2) {
                val jumpMicros = if (attempt > 0) 25_000L * attempt else 0L
                val nonce = nextNonce(jumpMicros)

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
                    if (notifyGlobalError) {
                        onKrakenApiError?.invoke("Kraken API Signature Error", err, uriPath)
                    }
                    throw KrakenApiException("Kraken API Signature Error", err, uriPath, e)
                }

                val rawFormBody = postData.toRequestBody(
                    "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
                )

                val request = Request.Builder()
                    .url("$KRAKEN_BASE_URL$uriPath")
                    .header("API-Key", apiKey)
                    .header("API-Sign", signature)
                    .header("User-Agent", "AlphaNode-Android/1.0")
                    .post(rawFormBody)
                    .build()

                var shouldRetry = false
                httpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val isTransientHttp = response.code == 429 || response.code >= 500
                        val err = "Kraken HTTP ${response.code}: ${bodyStr.take(180)}"
                        lastException = KrakenApiException("Kraken HTTP ${response.code} Failure", err, uriPath)
                        if (isTransientHttp && attempt == 0) {
                            shouldRetry = true
                            return@use
                        }
                        if (notifyGlobalError) {
                            onKrakenApiError?.invoke("Kraken HTTP ${response.code} Failure", err, uriPath)
                        }
                        throw lastException!!
                    }

                    val root = JSONObject(bodyStr)
                    val errors = root.optJSONArray("error")
                    if (errors != null && errors.length() > 0) {
                        val errMsgs = (0 until errors.length()).map { errors.optString(it) }
                        val joined = errMsgs.joinToString(", ")
                        val isNonceOrRateLimit = joined.contains("Invalid nonce", ignoreCase = true) ||
                            joined.contains("Rate limit", ignoreCase = true) ||
                            joined.contains("Temporary lockout", ignoreCase = true)
                        lastException = KrakenApiException(
                            title = "Kraken Exchange API Error",
                            detail = "Kraken returned error: $joined",
                            endpoint = uriPath
                        )
                        if (allowNonceRetry && isNonceOrRateLimit && attempt == 0) {
                            shouldRetry = true
                            return@use
                        }
                        if (notifyGlobalError) {
                            onKrakenApiError?.invoke("Kraken Exchange API Error", "Kraken returned error: $joined", uriPath)
                        }
                        throw lastException!!
                    }
                    return@withLock root
                }

                if (shouldRetry) {
                    attempt += 1
                    delay(260L)
                    continue
                }
                break
            }
        } finally {
            lastPrivateRestEndMs = System.currentTimeMillis()
        }

        throw lastException ?: KrakenApiException(
            title = "Kraken Exchange API Error",
            detail = "Kraken private request failed after retry.",
            endpoint = uriPath
        )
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
}
