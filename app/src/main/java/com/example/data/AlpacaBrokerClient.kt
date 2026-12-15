package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.util.TimeFmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class StockSessionRegime(
    val shortBadge: String,
    val displayTitle: String,
    val isOrderWindowOpen: Boolean,
    val requiresExtendedHoursFlag: Boolean
) {
    OPEN_BELL_AUCTION(
        shortBadge = "OPEN BELL LIMIT",
        displayTitle = "US Market Opening Bell (09:30-09:32 ET)",
        isOrderWindowOpen = true,
        requiresExtendedHoursFlag = false
    ),
    REGULAR_HOURS(
        shortBadge = "REGULAR MARKET",
        displayTitle = "US Regular Market Session (09:33-15:56 ET)",
        isOrderWindowOpen = true,
        requiresExtendedHoursFlag = false
    ),
    CLOSE_BELL_AUCTION(
        shortBadge = "CLOSE BELL LIMIT",
        displayTitle = "US Market Closing Bell (15:57-15:59 ET)",
        isOrderWindowOpen = true,
        requiresExtendedHoursFlag = false
    ),
    PRE_MARKET(
        shortBadge = "PRE-MARKET EXT",
        displayTitle = "US Pre-Market Extended Hours (04:00-09:29 ET)",
        isOrderWindowOpen = true,
        requiresExtendedHoursFlag = true
    ),
    AFTER_HOURS(
        shortBadge = "AFTER-HOURS EXT",
        displayTitle = "US After-Hours Extended Session (16:00-19:59 ET)",
        isOrderWindowOpen = true,
        requiresExtendedHoursFlag = true
    ),
    MARKET_CLOSED(
        shortBadge = "CLOSED • QUEUE",
        displayTitle = "US Equity Market Overnight / Weekend Closed",
        isOrderWindowOpen = false,
        requiresExtendedHoursFlag = false
    )
}

data class AlpacaMarketClock(
    val timestamp: String,
    val isOpen: Boolean,
    val nextOpen: String,
    val nextClose: String
)

data class StockExecutionPlan(
    val symbol: String,
    val side: String,
    val regime: StockSessionRegime,
    val orderType: String,
    val timeInForce: String,
    val extendedHours: Boolean,
    val supportsFractionalNotional: Boolean,
    val limitPriceUsd: Double,
    val wholeShareQty: Int,
    val shouldQueueForNextOpen: Boolean,
    val requiresRegularHoursForFractionalLot: Boolean,
    val explanation: String
)

data class AlpacaAccountSnapshot(
    val accountId: String,
    val status: String,
    val currency: String,
    val buyingPowerUsd: Double,
    val cashUsd: Double,
    val equityUsd: Double,
    val daytradeCount: Int,
    val patternDayTrader: Boolean,
    val tradingBlocked: Boolean,
    val isLiveEndpoint: Boolean,
    val positionsQtyBySymbol: Map<String, Double> = emptyMap(),
    val syncedAtLabel: String = "",
    val lastEquityUsd: Double = 0.0,
    val unrealizedPnlUsd: Double = 0.0
) {
    val dayPnlUsd: Double
        get() = if (lastEquityUsd > 0.0) equityUsd - lastEquityUsd else unrealizedPnlUsd

    val dayPnlPct: Double
        get() = if (lastEquityUsd > 0.0) ((equityUsd - lastEquityUsd) / lastEquityUsd) * 100.0 else 0.0
}

data class AlpacaOrderResult(
    val orderId: String,
    val clientOrderId: String,
    val symbol: String,
    val side: String,
    val orderType: String,
    val status: String,
    val filledQty: Double,
    val filledAvgPriceUsd: Double,
    val extendedHours: Boolean,
    val isLiveEndpoint: Boolean,
    val endpointLabel: String
) {
    val isFilled: Boolean
        get() = status.equals("filled", ignoreCase = true) && filledQty > 0.0
}

data class AlpacaOrderRecord(
    val orderId: String,
    val clientOrderId: String,
    val symbol: String,
    val side: String,
    val orderType: String,
    val status: String,
    val qty: Double,
    val filledQty: Double,
    val filledAvgPriceUsd: Double,
    val limitPriceUsd: Double,
    val extendedHours: Boolean,
    val submittedAt: String,
    val filledAt: String,
    val isLiveEndpoint: Boolean,
    val endpointLabel: String
) {
    val txKey: String
        get() = "$endpointLabel:$orderId"

    val isFilled: Boolean
        get() = status.equals("filled", ignoreCase = true) && filledQty > 0.0 && filledAvgPriceUsd > 0.0

    val isWorking: Boolean
        get() = status.lowercase(Locale.US) in setOf(
            "new", "accepted", "pending_new", "partially_filled", "accepted_for_bidding", "pending_replace"
        )

    val isTerminalUnfilled: Boolean
        get() = status.lowercase(Locale.US) in setOf("canceled", "expired", "rejected", "suspended")
}

data class AlpacaDividendActivity(
    val activityId: String,
    val symbol: String,
    val netAmountUsd: Double,
    val qty: Double,
    val perShareAmountUsd: Double,
    val date: String,
    val status: String,
    val isLiveEndpoint: Boolean,
    val endpointLabel: String
) {
    val txKey: String
        get() = "DIV:$endpointLabel:$activityId"
}

data class AlpacaReconciliationReport(
    val isLiveEndpoint: Boolean,
    val endpointLabel: String,
    val buyingPowerUsd: Double,
    val cashUsd: Double,
    val equityUsd: Double,
    val totalOrdersChecked: Int,
    val workingOrderCount: Int,
    val newlyFilledOrders: List<AlpacaOrderRecord>,
    val canceledOrExpiredCount: Int,
    val reconciledPositionsCount: Int,
    val syncedPositionMap: Map<String, Double>,
    val syncedPositionAvgEntryMap: Map<String, Double>,
    val syncedAtLabel: String,
    val summary: String,
    val recentDividendActivities: List<AlpacaDividendActivity> = emptyList()
)

class AlpacaApiException(
    val title: String,
    val detail: String,
    val endpoint: String,
    val httpCode: Int? = null
) : Exception(detail)

/**
 * Market-hours & extended-hours execution router for US equities & ETFs.
 * Enforces collared extended-hours limits with whole-share sizing and queues
 * illiquid overnight/weekend or sub-1-share extended-hours orders cleanly.
 */
object StockExecutionSessionRouter {

    private val nyTimeZone: TimeZone = TimeZone.getTimeZone("America/New_York")

    fun resolveSessionRegime(
        epochMs: Long = System.currentTimeMillis(),
        clockOverride: AlpacaMarketClock? = null
    ): StockSessionRegime {
        val cal = Calendar.getInstance(nyTimeZone).apply {
            timeInMillis = epochMs
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            return StockSessionRegime.MARKET_CLOSED
        }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when {
            minuteOfDay in 240..569 -> StockSessionRegime.PRE_MARKET       // 04:00 - 09:29 ET
            minuteOfDay in 570..572 -> StockSessionRegime.OPEN_BELL_AUCTION // 09:30 - 09:32 ET
            minuteOfDay in 573..956 -> StockSessionRegime.REGULAR_HOURS     // 09:33 - 15:56 ET
            minuteOfDay in 957..959 -> StockSessionRegime.CLOSE_BELL_AUCTION // 15:57 - 15:59 ET
            minuteOfDay in 960..1199 -> StockSessionRegime.AFTER_HOURS      // 16:00 - 19:59 ET
            clockOverride?.isOpen == true -> StockSessionRegime.REGULAR_HOURS
            else -> StockSessionRegime.MARKET_CLOSED
        }
    }

    fun buildExecutionPlan(
        symbol: String,
        side: String,
        desiredNotionalUsd: Double,
        explicitUnits: Double? = null,
        bidUsd: Double = 0.0,
        askUsd: Double = 0.0,
        refPriceUsd: Double,
        maxSlippageBps: Double = 40.0,
        epochMs: Long = System.currentTimeMillis(),
        clockOverride: AlpacaMarketClock? = null
    ): StockExecutionPlan {
        val cleanSym = MarketCatalog.cleanSymbol(symbol)
        val cleanSide = if (side.equals("SELL", ignoreCase = true)) "SELL" else "BUY"
        val regime = resolveSessionRegime(epochMs, clockOverride)
        val safeRef = refPriceUsd.coerceAtLeast(0.01)

        val anchorPx = when {
            cleanSide == "BUY" && askUsd > 0.0 -> askUsd
            cleanSide == "SELL" && bidUsd > 0.0 -> bidUsd
            else -> safeRef
        }
        // Conservative slippage collar (20..65 bps) so collared limit protects against open/close/extended ECN gaps
        val collarFraction = (maxSlippageBps / 10_000.0).coerceIn(0.0020, 0.0065)
        val rawLimit = if (cleanSide == "BUY") {
            anchorPx * (1.0 + collarFraction)
        } else {
            anchorPx * (1.0 - collarFraction)
        }
        val collaredLimitUsd = ((rawLimit * 100.0).roundToLong() / 100.0).coerceAtLeast(0.01)

        val estUnits = when {
            explicitUnits != null && explicitUnits > 0.0 -> explicitUnits
            desiredNotionalUsd > 0.0 -> desiredNotionalUsd / safeRef
            else -> 0.0
        }
        val wholeShares = floor(estUnits + 1e-9).toInt().coerceAtLeast(0)

        return when (regime) {
            StockSessionRegime.REGULAR_HOURS -> StockExecutionPlan(
                symbol = cleanSym,
                side = cleanSide,
                regime = regime,
                orderType = "market",
                timeInForce = "day",
                extendedHours = false,
                supportsFractionalNotional = true,
                limitPriceUsd = 0.0,
                wholeShareQty = wholeShares,
                shouldQueueForNextOpen = false,
                requiresRegularHoursForFractionalLot = false,
                explanation = "${regime.shortBadge}: Routing regular market order on $cleanSym (fractional enabled)."
            )

            StockSessionRegime.OPEN_BELL_AUCTION,
            StockSessionRegime.CLOSE_BELL_AUCTION -> {
                StockExecutionPlan(
                    symbol = cleanSym,
                    side = cleanSide,
                    regime = regime,
                    orderType = "limit",
                    timeInForce = "day",
                    extendedHours = false,
                    supportsFractionalNotional = true,
                    limitPriceUsd = collaredLimitUsd,
                    wholeShareQty = wholeShares,
                    shouldQueueForNextOpen = false,
                    requiresRegularHoursForFractionalLot = false,
                    explanation = "${regime.shortBadge}: Collared DAY limit @ ${FormatUtils.formatPriceUsd(collaredLimitUsd)} protects $cleanSym from bell auction spikes."
                )
            }

            StockSessionRegime.PRE_MARKET,
            StockSessionRegime.AFTER_HOURS -> {
                val subSingleShare = wholeShares < 1
                StockExecutionPlan(
                    symbol = cleanSym,
                    side = cleanSide,
                    regime = regime,
                    orderType = "limit",
                    timeInForce = "day",
                    extendedHours = true,
                    supportsFractionalNotional = false,
                    limitPriceUsd = collaredLimitUsd,
                    wholeShareQty = wholeShares,
                    shouldQueueForNextOpen = subSingleShare,
                    requiresRegularHoursForFractionalLot = subSingleShare,
                    explanation = if (subSingleShare) {
                        "${regime.shortBadge}: $cleanSym extended-hours ECNs require >= 1 whole share (${"%.3f".format(Locale.US, estUnits)} est). Queued for regular session open."
                    } else {
                        "${regime.shortBadge}: Extended-hours DAY limit for $wholeShares whole sh $cleanSym @ ${FormatUtils.formatPriceUsd(collaredLimitUsd)}."
                    }
                )
            }

            StockSessionRegime.MARKET_CLOSED -> StockExecutionPlan(
                symbol = cleanSym,
                side = cleanSide,
                regime = regime,
                orderType = "limit",
                timeInForce = "day",
                extendedHours = false,
                supportsFractionalNotional = false,
                limitPriceUsd = collaredLimitUsd,
                wholeShareQty = wholeShares,
                shouldQueueForNextOpen = true,
                requiresRegularHoursForFractionalLot = false,
                explanation = "${regime.shortBadge}: US equities closed overnight/weekend — smart limit queued @ ${FormatUtils.formatPriceUsd(collaredLimitUsd)} for next open."
            )
        }
    }
}

class AlpacaBrokerClient(
    private val httpClient: OkHttpClient = HttpClients.shared,
    private val apiKeyOverride: String? = null,
    private val apiSecretOverride: String? = null
) {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val brokerMutex = Mutex()

    private fun resolveApiKey(): String =
        (apiKeyOverride ?: resolvedGlobalApiKey()).trim()

    private fun resolveApiSecret(): String =
        (apiSecretOverride ?: resolvedGlobalApiSecret()).trim()

    fun hasValidCredentials(): Boolean =
        isValidSecretValue(resolveApiKey()) && isValidSecretValue(resolveApiSecret())

    suspend fun fetchClock(isLiveEndpoint: Boolean = false): AlpacaMarketClock = withContext(Dispatchers.IO) {
        requireConfigured("/v2/clock")
        val baseUrl = endpointBaseUrl(isLiveEndpoint)
        val req = buildAuthedRequest("$baseUrl/v2/clock").get().build()
        httpClient.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw AlpacaApiException(
                    title = "Alpaca Market Clock Error (HTTP ${res.code})",
                    detail = parseErrorMessage(raw, res.code),
                    endpoint = "/v2/clock",
                    httpCode = res.code
                )
            }
            val parsed = parseClockJson(raw)
            _lastClockFlow.value = parsed
            parsed
        }
    }

    suspend fun fetchAccountSnapshot(isLiveEndpoint: Boolean = false): AlpacaAccountSnapshot = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/account")
            val baseUrl = endpointBaseUrl(isLiveEndpoint)
            val accBody = httpClient.newCall(buildAuthedRequest("$baseUrl/v2/account").get().build()).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AlpacaApiException(
                        title = "Alpaca Account Sync Error (HTTP ${res.code})",
                        detail = parseErrorMessage(raw, res.code),
                        endpoint = "/v2/account",
                        httpCode = res.code
                    )
                }
                raw
            }
            val (posMap, _, posUnrealized) = fetchDetailedPositionsWithPnlLocked(baseUrl)

            val snapshot = parseAccountJson(
                jsonText = accBody,
                isLiveEndpoint = isLiveEndpoint,
                positionsQtyBySymbol = posMap,
                syncedAtLabel = TimeFmt.time(),
                unrealizedPnlUsd = posUnrealized
            )
            _accountSnapshotFlow.value = snapshot
            _credentialsConfiguredFlow.value = true
            snapshot
        }
    }

    suspend fun fetchRecentOrders(
        limit: Int = 50,
        isLiveEndpoint: Boolean = false
    ): List<AlpacaOrderRecord> = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/orders")
            fetchRecentOrdersLocked(endpointBaseUrl(isLiveEndpoint), limit, isLiveEndpoint)
        }
    }

    suspend fun reconcileAccountPositionsAndOrders(
        knownRecordedTxIds: Set<String> = emptySet(),
        isLiveEndpoint: Boolean = false
    ): AlpacaReconciliationReport = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/orders")
            val baseUrl = endpointBaseUrl(isLiveEndpoint)
            val accBody = httpClient.newCall(buildAuthedRequest("$baseUrl/v2/account").get().build()).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AlpacaApiException(
                        title = "Alpaca Reconciliation Error (HTTP ${res.code})",
                        detail = parseErrorMessage(raw, res.code),
                        endpoint = "/v2/account",
                        httpCode = res.code
                    )
                }
                raw
            }
            val (posQtyMap, posAvgEntryMap, posUnrealizedPnl) = fetchDetailedPositionsWithPnlLocked(baseUrl)
            val recentOrders = try {
                fetchRecentOrdersLocked(baseUrl, limit = 50, isLiveEndpoint = isLiveEndpoint)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            val recentDividends = try {
                fetchDividendActivitiesLocked(baseUrl, limit = 30, isLiveEndpoint = isLiveEndpoint)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            val stamp = TimeFmt.time()
            val snapshot = parseAccountJson(
                jsonText = accBody,
                isLiveEndpoint = isLiveEndpoint,
                positionsQtyBySymbol = posQtyMap,
                syncedAtLabel = stamp,
                unrealizedPnlUsd = posUnrealizedPnl
            )
            _accountSnapshotFlow.value = snapshot
            _credentialsConfiguredFlow.value = true

            val newlyFilled = recentOrders.filter { ord ->
                ord.isFilled && ord.txKey !in knownRecordedTxIds
            }.reversed() // oldest newly-filled first so cost-basis replay is chronological
            val workingCount = recentOrders.count { it.isWorking }
            val canceledCount = recentOrders.count { it.isTerminalUnfilled }
            val envLabel = if (isLiveEndpoint) "ALPACA_LIVE" else "ALPACA_PAPER"
            val summary = "$envLabel reconciled: ${posQtyMap.size} positions • " +
                "${newlyFilled.size} new fills • $workingCount working • ${recentDividends.size} div events"

            val report = AlpacaReconciliationReport(
                isLiveEndpoint = isLiveEndpoint,
                endpointLabel = envLabel,
                buyingPowerUsd = snapshot.buyingPowerUsd,
                cashUsd = snapshot.cashUsd,
                equityUsd = snapshot.equityUsd,
                totalOrdersChecked = recentOrders.size,
                workingOrderCount = workingCount,
                newlyFilledOrders = newlyFilled,
                canceledOrExpiredCount = canceledCount,
                reconciledPositionsCount = posQtyMap.size,
                syncedPositionMap = posQtyMap,
                syncedPositionAvgEntryMap = posAvgEntryMap,
                syncedAtLabel = stamp,
                summary = summary,
                recentDividendActivities = recentDividends
            )
            _lastReconciliationFlow.value = report
            report
        }
    }

    suspend fun fetchDividendActivities(
        limit: Int = 50,
        isLiveEndpoint: Boolean = false
    ): List<AlpacaDividendActivity> = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/account/activities/DIV")
            fetchDividendActivitiesLocked(endpointBaseUrl(isLiveEndpoint), limit, isLiveEndpoint)
        }
    }

    private fun fetchDetailedPositionsLocked(baseUrl: String): Pair<Map<String, Double>, Map<String, Double>> {
        val full = fetchDetailedPositionsWithPnlLocked(baseUrl)
        return full.first to full.second
    }

    private fun fetchDetailedPositionsWithPnlLocked(
        baseUrl: String
    ): Triple<Map<String, Double>, Map<String, Double>, Double> {
        return try {
            httpClient.newCall(buildAuthedRequest("$baseUrl/v2/positions").get().build()).execute().use { posRes ->
                if (posRes.isSuccessful) {
                    val raw = posRes.body?.string().orEmpty()
                    val (qtyMap, avgMap) = parseDetailedPositionsJson(raw)
                    val unrealized = parsePositionsUnrealizedPnlJson(raw)
                    Triple(qtyMap, avgMap, unrealized)
                } else {
                    Triple(emptyMap(), emptyMap(), 0.0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Triple(emptyMap(), emptyMap(), 0.0)
        }
    }

    private fun fetchRecentOrdersLocked(
        baseUrl: String,
        limit: Int,
        isLiveEndpoint: Boolean
    ): List<AlpacaOrderRecord> {
        val cleanLimit = limit.coerceIn(1, 100)
        val req = buildAuthedRequest("$baseUrl/v2/orders?status=all&limit=$cleanLimit&direction=desc").get().build()
        return httpClient.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw AlpacaApiException(
                    title = "Alpaca Orders Sync Error (HTTP ${res.code})",
                    detail = parseErrorMessage(raw, res.code),
                    endpoint = "/v2/orders",
                    httpCode = res.code
                )
            }
            parseOrdersJson(raw, isLiveEndpoint)
        }
    }

    private fun fetchDividendActivitiesLocked(
        baseUrl: String,
        limit: Int,
        isLiveEndpoint: Boolean
    ): List<AlpacaDividendActivity> {
        val cleanLimit = limit.coerceIn(1, 100)
        val req = buildAuthedRequest("$baseUrl/v2/account/activities/DIV?page_size=$cleanLimit&direction=desc").get().build()
        return httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val raw = res.body?.string().orEmpty()
            if (raw.isBlank()) return emptyList()
            parseDividendActivitiesJson(raw, isLiveEndpoint)
        }
    }

    suspend fun submitEquityOrder(
        symbol: String,
        side: String,
        notionalUsd: Double,
        requestedUnits: Double,
        executionPlan: StockExecutionPlan,
        isLiveEndpoint: Boolean = false
    ): AlpacaOrderResult = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            val cleanSym = MarketCatalog.cleanSymbol(symbol)
            val cleanSide = if (side.equals("SELL", ignoreCase = true)) "sell" else "buy"
            requireConfigured("/v2/orders")
            if (executionPlan.shouldQueueForNextOpen) {
                throw AlpacaApiException(
                    title = "US Stock Session Closed ($cleanSym)",
                    detail = executionPlan.explanation,
                    endpoint = "/v2/orders ($cleanSym)"
                )
            }

            val baseUrl = endpointBaseUrl(isLiveEndpoint)
            val payload = JSONObject().apply {
                put("symbol", cleanSym)
                put("side", cleanSide)
                put("type", executionPlan.orderType)
                put("time_in_force", executionPlan.timeInForce)
                if (executionPlan.extendedHours) {
                    put("extended_hours", true)
                }
                if (executionPlan.orderType == "limit") {
                    put("limit_price", formatDecimal(executionPlan.limitPriceUsd, 2))
                    if (executionPlan.extendedHours) {
                        val qtyInt = max(1, executionPlan.wholeShareQty)
                        put("qty", qtyInt.toString())
                    } else if (cleanSide == "buy" && notionalUsd >= 1.0 && requestedUnits <= 0.0) {
                        put("notional", formatDecimal(notionalUsd, 2))
                    } else {
                        val qtyVal = max(0.0001, requestedUnits.takeIf { it > 0.0 } ?: executionPlan.wholeShareQty.toDouble())
                        put("qty", formatDecimal(qtyVal, 4))
                    }
                } else {
                    if (cleanSide == "buy" && notionalUsd >= 1.0) {
                        put("notional", formatDecimal(notionalUsd, 2))
                    } else {
                        val qtyVal = max(0.0001, requestedUnits)
                        put("qty", formatDecimal(qtyVal, 4))
                    }
                }
            }

            val postReq = buildAuthedRequest("$baseUrl/v2/orders")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            val createdRaw = httpClient.newCall(postReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AlpacaApiException(
                        title = "Alpaca ${if (isLiveEndpoint) "Live" else "Paper"} Order Rejected ($cleanSym)",
                        detail = parseErrorMessage(raw, res.code),
                        endpoint = "/v2/orders ($cleanSym)",
                        httpCode = res.code
                    )
                }
                raw
            }

            var parsed = parseOrderResultJson(createdRaw, isLiveEndpoint)
            var attempts = 0
            while (!parsed.isFilled && attempts < 6 && parsed.orderId.isNotBlank()) {
                val statusLower = parsed.status.lowercase(Locale.US)
                if (statusLower in setOf("canceled", "expired", "rejected", "suspended")) break
                delay(350L)
                attempts++
                try {
                    val pollReq = buildAuthedRequest("$baseUrl/v2/orders/${parsed.orderId}").get().build()
                    httpClient.newCall(pollReq).execute().use { pollRes ->
                        if (pollRes.isSuccessful) {
                            parsed = parseOrderResultJson(pollRes.body?.string().orEmpty(), isLiveEndpoint)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    break
                }
            }
            parsed
        }
    }

    suspend fun fetchCryptoDepositAddress(
        asset: String = "USDC",
        isLiveEndpoint: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/wallets")
            val cleanAsset = MarketCatalog.cleanSymbol(asset).ifBlank { "USDC" }
            val baseUrl = endpointBaseUrl(isLiveEndpoint)
            val req = buildAuthedRequest("$baseUrl/v2/wallets?asset=$cleanAsset").get().build()
            httpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withLock null
                try {
                    val trimmed = raw.trim()
                    if (trimmed.startsWith("[")) {
                        val arr = JSONArray(trimmed)
                        arr.optJSONObject(0)?.optString("address")?.takeIf { it.isNotBlank() }
                    } else {
                        JSONObject(trimmed).optString("address").takeIf { it.isNotBlank() }
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    suspend fun submitCryptoTransfer(
        asset: String = "USDC",
        amount: Double,
        destinationAddress: String,
        isLiveEndpoint: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        brokerMutex.withLock {
            requireConfigured("/v2/wallets/transfers")
            val cleanAsset = MarketCatalog.cleanSymbol(asset).ifBlank { "USDC" }
            val cleanAddr = destinationAddress.trim()
            if (cleanAddr.isBlank()) {
                throw AlpacaApiException(
                    title = "Destination Crypto Address Required",
                    detail = "Enter your allowlisted Kraken $cleanAsset deposit address to send funds from Alpaca.",
                    endpoint = "/v2/wallets/transfers"
                )
            }
            if (amount <= 0.0) {
                throw AlpacaApiException(
                    title = "Invalid Transfer Amount",
                    detail = "Transfer amount must be greater than zero.",
                    endpoint = "/v2/wallets/transfers"
                )
            }
            val baseUrl = endpointBaseUrl(isLiveEndpoint)
            val payload = JSONObject().apply {
                put("amount", formatDecimal(amount, 6))
                put("address", cleanAddr)
                put("asset", cleanAsset)
            }
            val req = buildAuthedRequest("$baseUrl/v2/wallets/transfers")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            httpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AlpacaApiException(
                        title = "Alpaca Crypto Transfer Rejected ($cleanAsset)",
                        detail = parseErrorMessage(raw, res.code),
                        endpoint = "/v2/wallets/transfers",
                        httpCode = res.code
                    )
                }
                val id = try {
                    JSONObject(raw).optString("id", "")
                } catch (_: Exception) {
                    ""
                }
                id.ifBlank { "ALP-TR-${System.currentTimeMillis()}" }
            }
        }
    }

    private fun requireConfigured(endpoint: String) {
        if (!hasValidCredentials()) {
            throw AlpacaApiException(
                title = "Alpaca API Secrets Missing",
                detail = "Configure ALPACA_API_KEY and ALPACA_API_SECRET in the Secrets panel in AI Studio to route stock orders to Alpaca.",
                endpoint = endpoint
            )
        }
    }

    private fun buildAuthedRequest(url: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("APCA-API-KEY-ID", resolveApiKey())
            .header("APCA-API-SECRET-KEY", resolveApiSecret())
            .header("Accept", "application/json")
            .header("User-Agent", "AverageJoeTrading-Alpaca/1.0")
    }

    companion object {
        const val PAPER_BASE_URL = "https://paper-api.alpaca.markets"
        const val LIVE_BASE_URL = "https://api.alpaca.markets"

        private const val PREFS_NAME = "alphanode_alpaca_prefs"
        private const val KEY_PAPER_AUTO_ROUTING = "alpaca_paper_auto_routing"
        private const val KEY_LIVE_ENDPOINT = "alpaca_live_endpoint_enabled"
        private const val KEY_RECONCILED_IDS_PREFIX = "alpaca_reconciled_tx_ids_"
        private const val CUSTOM_API_PREFS = "alphanode_custom_apis"
        private const val CUSTOM_ALPACA_KEY = "custom_alpaca_key"
        private const val CUSTOM_ALPACA_SECRET = "custom_alpaca_secret"

        @Volatile
        private var manualApiKey: String = ""

        @Volatile
        private var manualApiSecret: String = ""

        internal fun resolvedGlobalApiKey(): String =
            manualApiKey.trim().takeIf { isValidSecretValue(it) } ?: BuildConfig.ALPACA_API_KEY.trim()

        internal fun resolvedGlobalApiSecret(): String =
            manualApiSecret.trim().takeIf { isValidSecretValue(it) } ?: BuildConfig.ALPACA_API_SECRET.trim()

        private fun checkCredentialsConfiguredNow(): Boolean =
            isValidSecretValue(resolvedGlobalApiKey()) &&
                isValidSecretValue(resolvedGlobalApiSecret())

        private val _credentialsConfiguredFlow = MutableStateFlow(checkCredentialsConfiguredNow())
        val credentialsConfiguredFlow: StateFlow<Boolean> = _credentialsConfiguredFlow.asStateFlow()

        private val _accountSnapshotFlow = MutableStateFlow<AlpacaAccountSnapshot?>(null)
        val accountSnapshotFlow: StateFlow<AlpacaAccountSnapshot?> = _accountSnapshotFlow.asStateFlow()

        private val _lastClockFlow = MutableStateFlow<AlpacaMarketClock?>(null)
        val lastClockFlow: StateFlow<AlpacaMarketClock?> = _lastClockFlow.asStateFlow()

        private val _lastReconciliationFlow = MutableStateFlow<AlpacaReconciliationReport?>(null)
        val lastReconciliationFlow: StateFlow<AlpacaReconciliationReport?> = _lastReconciliationFlow.asStateFlow()

        fun endpointBaseUrl(isLiveEndpoint: Boolean): String =
            if (isLiveEndpoint) LIVE_BASE_URL else PAPER_BASE_URL

        fun isValidSecretValue(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isNotEmpty() && !trimmed.endsWith("_DEFAULT_VALUE")
        }

        fun updateManualCredentials(apiKey: String, apiSecret: String) {
            manualApiKey = apiKey.trim()
            manualApiSecret = apiSecret.trim()
            _credentialsConfiguredFlow.value = checkCredentialsConfiguredNow()
        }

        fun saveManualCredentials(context: Context, apiKey: String, apiSecret: String) {
            val cleanKey = apiKey.trim()
            val cleanSecret = apiSecret.trim()
            context.applicationContext
                .getSharedPreferences(CUSTOM_API_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(CUSTOM_ALPACA_KEY, cleanKey)
                .putString(CUSTOM_ALPACA_SECRET, cleanSecret)
                .apply()
            updateManualCredentials(cleanKey, cleanSecret)
        }

        fun syncFromPreferences(context: Context) {
            val prefs = context.applicationContext
                .getSharedPreferences(CUSTOM_API_PREFS, Context.MODE_PRIVATE)
            manualApiKey = (prefs.getString(CUSTOM_ALPACA_KEY, "") ?: "").trim()
            manualApiSecret = (prefs.getString(CUSTOM_ALPACA_SECRET, "") ?: "").trim()
            _credentialsConfiguredFlow.value = checkCredentialsConfiguredNow()
        }

        fun hasManualCredentials(): Boolean =
            isValidSecretValue(manualApiKey) && isValidSecretValue(manualApiSecret)

        fun isCredentialsConfigured(): Boolean {
            val configured = checkCredentialsConfiguredNow()
            _credentialsConfiguredFlow.value = configured
            return configured
        }

        fun isPaperAutoRoutingEnabled(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_PAPER_AUTO_ROUTING, true)
        }

        fun setPaperAutoRoutingEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PAPER_AUTO_ROUTING, enabled)
                .apply()
        }

        fun isLiveEndpointEnabled(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LIVE_ENDPOINT, false)
        }

        fun setLiveEndpointEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LIVE_ENDPOINT, enabled)
                .apply()
        }

        private const val KEY_SWEPT_DIV_IDS_PREFIX = "alpaca_swept_div_ids_"

        fun getSweptDividendIds(context: Context, uid: String?): Set<String> {
            val scope = SyncDiagnostics.scopeKeyForUid(uid)
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet("$KEY_SWEPT_DIV_IDS_PREFIX$scope", null)
            return raw?.toSet() ?: emptySet()
        }

        fun markSweptDividendIds(context: Context, uid: String?, txKeys: Collection<String>) {
            val cleanKeys = txKeys.filter { it.isNotBlank() }
            if (cleanKeys.isEmpty()) return
            val scope = SyncDiagnostics.scopeKeyForUid(uid)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = "$KEY_SWEPT_DIV_IDS_PREFIX$scope"
            val updated = (prefs.getStringSet(key, null)?.toMutableList() ?: mutableListOf()).apply {
                for (txKey in cleanKeys) {
                    remove(txKey)
                    add(txKey)
                }
            }
            val capped = if (updated.size > 300) updated.takeLast(300).toSet() else updated.toSet()
            prefs.edit().putStringSet(key, capped).apply()
        }

        fun getReconciledOrderIds(context: Context, uid: String?): Set<String> {
            val scope = SyncDiagnostics.scopeKeyForUid(uid)
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet("$KEY_RECONCILED_IDS_PREFIX$scope", null)
            return raw?.toSet() ?: emptySet()
        }

        fun markReconciledOrderId(context: Context, uid: String?, txKey: String) {
            if (txKey.isBlank()) return
            val scope = SyncDiagnostics.scopeKeyForUid(uid)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = "$KEY_RECONCILED_IDS_PREFIX$scope"
            val updated = (prefs.getStringSet(key, null)?.toMutableList() ?: mutableListOf()).apply {
                remove(txKey)
                add(txKey)
            }
            val capped = if (updated.size > 300) updated.takeLast(300).toSet() else updated.toSet()
            prefs.edit().putStringSet(key, capped).apply()
        }

        fun parseClockJson(jsonText: String): AlpacaMarketClock {
            val obj = JSONObject(jsonText)
            return AlpacaMarketClock(
                timestamp = obj.optString("timestamp", ""),
                isOpen = obj.optBoolean("is_open", false),
                nextOpen = obj.optString("next_open", ""),
                nextClose = obj.optString("next_close", "")
            )
        }

        fun parseAccountJson(
            jsonText: String,
            isLiveEndpoint: Boolean,
            positionsQtyBySymbol: Map<String, Double> = emptyMap(),
            syncedAtLabel: String = "",
            unrealizedPnlUsd: Double = 0.0
        ): AlpacaAccountSnapshot {
            val obj = JSONObject(jsonText)
            val eq = obj.optString("equity", "0").toDoubleOrNull() ?: 0.0
            val lastEq = obj.optString("last_equity", "0").toDoubleOrNull() ?: 0.0
            return AlpacaAccountSnapshot(
                accountId = obj.optString("id", ""),
                status = obj.optString("status", "UNKNOWN"),
                currency = obj.optString("currency", "USD"),
                buyingPowerUsd = obj.optString("buying_power", "0").toDoubleOrNull() ?: 0.0,
                cashUsd = obj.optString("cash", "0").toDoubleOrNull() ?: 0.0,
                equityUsd = eq,
                daytradeCount = obj.optInt("daytrade_count", 0),
                patternDayTrader = obj.optBoolean("pattern_day_trader", false),
                tradingBlocked = obj.optBoolean("trading_blocked", false),
                isLiveEndpoint = isLiveEndpoint,
                positionsQtyBySymbol = positionsQtyBySymbol,
                syncedAtLabel = syncedAtLabel,
                lastEquityUsd = lastEq,
                unrealizedPnlUsd = unrealizedPnlUsd
            )
        }

        fun parsePositionsJson(jsonText: String): Map<String, Double> =
            parseDetailedPositionsJson(jsonText).first

        fun parseDetailedPositionsJson(jsonText: String): Pair<Map<String, Double>, Map<String, Double>> {
            val arr = JSONArray(jsonText)
            val qtyMap = LinkedHashMap<String, Double>(arr.length())
            val avgMap = LinkedHashMap<String, Double>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val sym = MarketCatalog.cleanSymbol(item.optString("symbol", ""))
                val qty = item.optString("qty", "0").toDoubleOrNull() ?: 0.0
                val avgEntry = item.optString("avg_entry_price", "0").toDoubleOrNull() ?: 0.0
                if (sym.isNotBlank() && qty > 0.0) {
                    qtyMap[sym] = qty
                    if (avgEntry > 0.0) avgMap[sym] = avgEntry
                }
            }
            return qtyMap to avgMap
        }

        fun parsePositionsUnrealizedPnlJson(jsonText: String): Double {
            return try {
                val arr = JSONArray(jsonText)
                var sum = 0.0
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val qty = item.optString("qty", "0").toDoubleOrNull() ?: 0.0
                    if (qty > 0.0) {
                        val upl = item.optString("unrealized_pl", "").toDoubleOrNull()
                            ?: item.optDouble("unrealized_pl", 0.0)
                        if (!upl.isNaN() && !upl.isInfinite()) {
                            sum += upl
                        }
                    }
                }
                sum
            } catch (_: Exception) {
                0.0
            }
        }

        fun parseOrderResultJson(jsonText: String, isLiveEndpoint: Boolean): AlpacaOrderResult {
            val obj = JSONObject(jsonText)
            return AlpacaOrderResult(
                orderId = obj.optString("id", ""),
                clientOrderId = obj.optString("client_order_id", ""),
                symbol = MarketCatalog.cleanSymbol(obj.optString("symbol", "")),
                side = obj.optString("side", ""),
                orderType = obj.optString("type", "market"),
                status = obj.optString("status", "accepted"),
                filledQty = obj.optString("filled_qty", "0").toDoubleOrNull() ?: 0.0,
                filledAvgPriceUsd = obj.optString("filled_avg_price", "0").toDoubleOrNull() ?: 0.0,
                extendedHours = obj.optBoolean("extended_hours", false),
                isLiveEndpoint = isLiveEndpoint,
                endpointLabel = if (isLiveEndpoint) "ALPACA_LIVE" else "ALPACA_PAPER"
            )
        }

        fun parseOrdersJson(jsonText: String, isLiveEndpoint: Boolean): List<AlpacaOrderRecord> {
            val arr = JSONArray(jsonText)
            val envLabel = if (isLiveEndpoint) "ALPACA_LIVE" else "ALPACA_PAPER"
            val result = ArrayList<AlpacaOrderRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val orderId = obj.optString("id", "").trim()
                val sym = MarketCatalog.cleanSymbol(obj.optString("symbol", ""))
                if (orderId.isBlank() || sym.isBlank()) continue
                result.add(
                    AlpacaOrderRecord(
                        orderId = orderId,
                        clientOrderId = obj.optString("client_order_id", ""),
                        symbol = sym,
                        side = obj.optString("side", "").lowercase(Locale.US),
                        orderType = obj.optString("type", "market").lowercase(Locale.US),
                        status = obj.optString("status", "accepted").lowercase(Locale.US),
                        qty = obj.optString("qty", "0").toDoubleOrNull() ?: 0.0,
                        filledQty = obj.optString("filled_qty", "0").toDoubleOrNull() ?: 0.0,
                        filledAvgPriceUsd = obj.optString("filled_avg_price", "0").toDoubleOrNull() ?: 0.0,
                        limitPriceUsd = obj.optString("limit_price", "0").toDoubleOrNull() ?: 0.0,
                        extendedHours = obj.optBoolean("extended_hours", false),
                        submittedAt = obj.optString("submitted_at", ""),
                        filledAt = obj.optString("filled_at", ""),
                        isLiveEndpoint = isLiveEndpoint,
                        endpointLabel = envLabel
                    )
                )
            }
            return result
        }

        fun parseDividendActivitiesJson(jsonText: String, isLiveEndpoint: Boolean): List<AlpacaDividendActivity> {
            return try {
                val arr = JSONArray(jsonText)
                val envLabel = if (isLiveEndpoint) "ALPACA_LIVE" else "ALPACA_PAPER"
                val result = ArrayList<AlpacaDividendActivity>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val sym = MarketCatalog.cleanSymbol(obj.optString("symbol", ""))
                    val netUsd = obj.optString("net_amount", "0").toDoubleOrNull() ?: 0.0
                    val qty = obj.optString("qty", "0").toDoubleOrNull() ?: 0.0
                    val perShare = obj.optString("per_share_amount", "0").toDoubleOrNull() ?: 0.0
                    val date = obj.optString("date", "")
                    val status = obj.optString("status", "executed")
                    if (id.isBlank() || sym.isBlank() || netUsd <= 0.0) continue
                    result.add(
                        AlpacaDividendActivity(
                            activityId = id,
                            symbol = sym,
                            netAmountUsd = netUsd,
                            qty = qty,
                            perShareAmountUsd = perShare,
                            date = date,
                            status = status,
                            isLiveEndpoint = isLiveEndpoint,
                            endpointLabel = envLabel
                        )
                    )
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun parseErrorMessage(rawBody: String, httpCode: Int): String {
            return try {
                val obj = JSONObject(rawBody)
                val msg = obj.optString("message", "").trim()
                if (msg.isNotBlank()) "HTTP $httpCode: $msg" else "HTTP $httpCode from Alpaca API"
            } catch (_: Exception) {
                "HTTP $httpCode from Alpaca API"
            }
        }

        private fun formatDecimal(value: Double, decimals: Int): String =
            String.format(Locale.US, "%.${decimals}f", value)
    }
}
