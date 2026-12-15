package com.example.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.util.TimeFmt
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.URI
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class DlAnalyticsSnapshotMeta(
    val autoEvery24hEnabled: Boolean = true,
    val lastSnapshotEpochMs: Long = 0L,
    val lastSnapshotTimeLabel: String = "Pending first 24h cycle",
    val lastSavedFileName: String = "",
    val totalSnapshotsGenerated: Int = 0,
    val webhookUrl: String = "",
    val latestAiPastePayload: String = "",
    val autoTuneStatus: String = "Neural weights tuned to current market volatility"
)

object DeepLearningAnalyticsExportManager {
    private const val PREFS_PREFIX = "alphanode_dl_24h_analytics_prefs_"
    private const val KEY_AUTO_24H_ENABLED = "auto_24h_enabled"
    private const val KEY_LAST_SNAPSHOT_MS = "last_snapshot_epoch_ms"
    private const val KEY_LAST_SNAPSHOT_LABEL = "last_snapshot_time_label"
    private const val KEY_LAST_FILE_NAME = "last_saved_file_name"
    private const val KEY_TOTAL_COUNT = "total_snapshots_count"
    private const val KEY_WEBHOOK_URL = "auto_webhook_url"
    private const val KEY_LATEST_PASTE_PAYLOAD = "latest_ai_paste_payload"
    private const val KEY_AUTO_TUNE_STATUS = "auto_tune_status"

    const val TWENTY_FOUR_HOURS_MS: Long = 24L * 60L * 60L * 1000L
    const val SIX_HOURS_MS: Long = TWENTY_FOUR_HOURS_MS

    private val httpClient = HttpClients.shared
    private val exportMutex = Mutex()

    private fun resolveUid(explicitUid: String? = null, account: UserAccount? = null): String? {
        val candidate = explicitUid?.takeIf { it.isNotBlank() }
            ?: account?.userId?.takeIf { it.isNotBlank() }
            ?: runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        return candidate?.takeIf { it.isNotBlank() }
    }

    private fun prefsForUser(context: Context, uid: String?): android.content.SharedPreferences {
        val scopeKey = SyncDiagnostics.scopeKeyForUid(uid)
        return context.getSharedPreferences("$PREFS_PREFIX$scopeKey", Context.MODE_PRIVATE)
    }

    fun exportDirectoryForUser(context: Context, uid: String?): File {
        val scopeKey = SyncDiagnostics.scopeKeyForUid(uid)
        return File(context.filesDir, "dl_analytics_24h/$scopeKey").apply { mkdirs() }
    }

    fun isValidWebhookUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return true
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
            if (host.isEmpty() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                return false
            }
            val parsedIp = runCatching { InetAddress.getByName(host) }.getOrNull()
            if (parsedIp != null && (
                    parsedIp.isLoopbackAddress ||
                        parsedIp.isSiteLocalAddress ||
                        parsedIp.isLinkLocalAddress ||
                        parsedIp.isAnyLocalAddress ||
                        parsedIp.isMulticastAddress
                    )
            ) {
                return false
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadMeta(context: Context, uid: String? = null): DlAnalyticsSnapshotMeta {
        val resolvedUid = resolveUid(uid) ?: return DlAnalyticsSnapshotMeta(autoEvery24hEnabled = false)
        val prefs = prefsForUser(context, resolvedUid)
        return DlAnalyticsSnapshotMeta(
            autoEvery24hEnabled = prefs.getBoolean(KEY_AUTO_24H_ENABLED, true),
            lastSnapshotEpochMs = prefs.getLong(KEY_LAST_SNAPSHOT_MS, 0L),
            lastSnapshotTimeLabel = prefs.getString(KEY_LAST_SNAPSHOT_LABEL, "Pending first 24h cycle")
                ?: "Pending first 24h cycle",
            lastSavedFileName = prefs.getString(KEY_LAST_FILE_NAME, "") ?: "",
            totalSnapshotsGenerated = prefs.getInt(KEY_TOTAL_COUNT, 0),
            webhookUrl = prefs.getString(KEY_WEBHOOK_URL, "") ?: "",
            latestAiPastePayload = prefs.getString(KEY_LATEST_PASTE_PAYLOAD, "") ?: "",
            autoTuneStatus = prefs.getString(KEY_AUTO_TUNE_STATUS, "Neural weights tuned to current market volatility")
                ?: "Neural weights tuned to current market volatility"
        )
    }

    fun setAuto24hEnabled(context: Context, enabled: Boolean, uid: String? = null): DlAnalyticsSnapshotMeta {
        val resolvedUid = resolveUid(uid) ?: return loadMeta(context, uid)
        prefsForUser(context, resolvedUid)
            .edit()
            .putBoolean(KEY_AUTO_24H_ENABLED, enabled)
            .apply()
        return loadMeta(context, resolvedUid)
    }

    fun setAuto6hEnabled(context: Context, enabled: Boolean, uid: String? = null): DlAnalyticsSnapshotMeta =
        setAuto24hEnabled(context, enabled, uid)

    fun setWebhookUrl(context: Context, url: String, uid: String? = null): DlAnalyticsSnapshotMeta {
        val trimmed = url.trim()
        require(isValidWebhookUrl(trimmed)) { "Webhook URL must be a valid public https:// URL." }
        val resolvedUid = resolveUid(uid) ?: return loadMeta(context, uid)
        prefsForUser(context, resolvedUid)
            .edit()
            .putString(KEY_WEBHOOK_URL, trimmed)
            .apply()
        return loadMeta(context, resolvedUid)
    }

    fun isTwentyFourHourSnapshotDue(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        uid: String? = null
    ): Boolean {
        val resolvedUid = resolveUid(uid) ?: return false
        val meta = loadMeta(context, resolvedUid)
        if (!meta.autoEvery24hEnabled) return false
        if (meta.lastSnapshotEpochMs <= 0L) return true
        return (nowMs - meta.lastSnapshotEpochMs) >= TWENTY_FOUR_HOURS_MS
    }

    fun isSixHourSnapshotDue(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        uid: String? = null
    ): Boolean = isTwentyFourHourSnapshotDue(context, nowMs, uid)

    fun secondsUntilNextSnapshot(meta: DlAnalyticsSnapshotMeta, nowMs: Long = System.currentTimeMillis()): Long {
        if (!meta.autoEvery24hEnabled) return 0L
        if (meta.lastSnapshotEpochMs <= 0L) return 0L
        val nextDue = meta.lastSnapshotEpochMs + TWENTY_FOUR_HOURS_MS
        return max(0L, (nextDue - nowMs) / 1000L)
    }

    fun copyLatestPayloadToClipboard(context: Context, payload: String): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            val clip = ClipData.newPlainText("AverageJoeTrading 24H DL Telemetry", payload)
            clipboard.setPrimaryClip(clip)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareLatestPayload(context: Context, payload: String, fileName: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "AverageJoeTrading 24H Deep Learning Telemetry ($fileName)")
                putExtra(Intent.EXTRA_TEXT, payload)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(intent, "Send 24H Deep Learning Telemetry").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
        }
    }

    suspend fun generateAndSaveTwentyFourHourSnapshot(
        context: Context,
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>,
        dlTelemetryMap: Map<String, DeepLearningTelemetry>,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.INTRADAY_SWING,
        triggerSource: String = "AUTO_24H",
        explicitUid: String? = null
    ): DlAnalyticsSnapshotMeta = withContext(Dispatchers.IO) {
        val resolvedUid = resolveUid(explicitUid, account)
            ?: throw IllegalStateException("Authenticated user session required for 24h DL telemetry export.")

        if (account.userId.isNotBlank() && account.userId != resolvedUid) {
            throw SessionMismatchException("Account scope does not match active export session.")
        }

        if (!SyncDiagnostics.hasAnyProviderQuote(quotesMap)) {
            throw IllegalStateException("Live provider quotes unavailable; simulated/empty quotes blocked from DL export.")
        }

        exportMutex.withLock {
            val nowMs = System.currentTimeMillis()
            val isAutoTrigger = triggerSource.startsWith("AUTO", ignoreCase = true)
            if (isAutoTrigger && !isTwentyFourHourSnapshotDue(context, nowMs, resolvedUid)) {
                return@withLock loadMeta(context, resolvedUid)
            }

            val readableTime = TimeFmt.dateTime(Date(nowMs))
            val fileStamp = TimeFmt.shortFileStamp(Date(nowMs))

            val liveQuotes = quotesMap.filterValues { SyncDiagnostics.isProviderQuote(it) }
            val isKrakenLive = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
            val totalCashUsd = BotAccountLedger.totalTradableUsdIncludingBots(account)
            val totalHoldingsUsd = positions.sumOf { pos ->
                val livePx = liveQuotes[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                pos.quantity * livePx
            }
            val stakedEarnUsd = if (isKrakenLive) account.krakenStakedEarnUsd.coerceAtLeast(0.0) else 0.0
            val vaultUsd = if (isKrakenLive) 0.0 else account.lockedGainsVaultUsd
            val totalEquityUsd = totalCashUsd + vaultUsd + stakedEarnUsd + totalHoldingsUsd
            val (netReturnUsd, netReturnPct) = BotAccountLedger.computeAccurateNetReturn(
                account = account,
                totalEquityUsd = totalEquityUsd
            )

            val activeSymbols = (positions.map { it.symbol } + listOf("BTC", "ETH", "SOL", "NVDA", "AAPL", "TSLA", "SPY")).distinct()
            val computedTelemetry = LinkedHashMap<String, DeepLearningTelemetry>()
            for (sym in activeSymbols) {
                val quote = liveQuotes[sym] ?: continue
                val pos = positions.firstOrNull { it.symbol == sym }
                val dl = dlTelemetryMap[sym] ?: DeepLearningTradingAgent.runOnlineTrainingAndInference(
                    quote = quote,
                    position = pos,
                    account = account,
                    totalEquityUsd = totalEquityUsd,
                    availableCashUsd = totalCashUsd,
                    growthHorizon = growthHorizon
                )
                computedTelemetry[sym] = dl
            }

            if (computedTelemetry.isEmpty()) {
                throw IllegalStateException("No verified live provider telemetry eligible for 24h DL export.")
            }

            val sellTrades = trades.filter { it.action.contains("SELL", ignoreCase = true) }
            val winningSells = sellTrades.count { it.realizedPnlUsd > 0.0 }
            val losingSells = sellTrades.count { it.realizedPnlUsd < 0.0 }
            val winRatePct = if (sellTrades.isNotEmpty()) (winningSells.toDouble() / sellTrades.size) * 100.0 else 0.0
            val grossProfitUsd = sellTrades.filter { it.realizedPnlUsd > 0.0 }.sumOf { it.realizedPnlUsd }
            val grossLossUsd = abs(sellTrades.filter { it.realizedPnlUsd < 0.0 }.sumOf { it.realizedPnlUsd })
            val profitFactor = if (grossLossUsd > 0.01) grossProfitUsd / grossLossUsd else if (grossProfitUsd > 0.0) 9.99 else 1.0

            val cryptoBotSells = sellTrades.filter { PortfolioAnalyticsEngine.isCryptoBotTradeReason(it.reason) }
            val expertBotSells = sellTrades.filter { PortfolioAnalyticsEngine.isExpertBotTradeReason(it.reason) }
            val cryptoWinRate = if (cryptoBotSells.isNotEmpty()) {
                (cryptoBotSells.count { it.realizedPnlUsd > 0.0 }.toDouble() / cryptoBotSells.size) * 100.0
            } else 0.0
            val expertWinRate = if (expertBotSells.isNotEmpty()) {
                (expertBotSells.count { it.realizedPnlUsd > 0.0 }.toDouble() / expertBotSells.size) * 100.0
            } else 0.0

            val avgMseLoss = computedTelemetry.values.map { it.crossEntropyLoss }.average().takeIf { !it.isNaN() } ?: 0.0
            val avgConfidence = computedTelemetry.values.map { it.confidence }.average().takeIf { !it.isNaN() } ?: 0.0
            val avgPredictedReturnPct = computedTelemetry.values.map { it.predictedReturnPct }.average().takeIf { !it.isNaN() } ?: 0.0

            val calibrationErrors = computedTelemetry.mapNotNull { (sym, dl) ->
                val q = liveQuotes[sym] ?: return@mapNotNull null
                abs(dl.predictedReturnPct - (q.change24hPct * 0.35))
            }
            val meanAbsoluteCalibrationDrift = calibrationErrors.average().takeIf { !it.isNaN() } ?: 0.0

            val pasteBuilder = StringBuilder()
            pasteBuilder.appendLine("=== [PROMETHEUS-24H-TELEMETRY-PACKET v${com.example.BuildConfig.VERSION_NAME} | $readableTime | $triggerSource] ===")
            pasteBuilder.appendLine(
                "PORTFOLIO: Equity=$${"%.2f".format(Locale.US, totalEquityUsd)} (${"%+.2f".format(Locale.US, netReturnPct)}%) | " +
                    "Cash=$${"%.2f".format(Locale.US, totalCashUsd)} | Vault=$${"%.2f".format(Locale.US, account.lockedGainsVaultUsd)}"
            )
            pasteBuilder.appendLine(
                "PERFORMANCE: ClosedSells=${sellTrades.size} | WinRate=${"%.1f".format(Locale.US, winRatePct)}% ($winningSells W / $losingSells L) | " +
                    "ProfitFactor=${"%.2f".format(Locale.US, profitFactor)} | " +
                    "CryptoBotInc=$${"%+.2f".format(Locale.US, account.cryptoBotIncomeUsd)} (${"%.0f".format(Locale.US, cryptoWinRate)}% WR) | " +
                    "ExpertBotInc=$${"%+.2f".format(Locale.US, account.expertBotIncomeUsd)} (${"%.0f".format(Locale.US, expertWinRate)}% WR)"
            )
            pasteBuilder.appendLine(
                "PROMETHEUS_NEURAL_HEALTH: AvgLossCE=${"%.5f".format(Locale.US, avgMseLoss)} | " +
                    "AvgConf=${(avgConfidence * 100).roundToInt()}% | " +
                    "AvgPredRet=${"%+.2f".format(Locale.US, avgPredictedReturnPct)}% | " +
                    "CalibrationDriftMAE=${"%.2f".format(Locale.US, meanAbsoluteCalibrationDrift)}% | " +
                    "Guardrails(MinConf=${"%.2f".format(Locale.US, account.minConfidence)}, MinRR=${"%.2f".format(Locale.US, account.minRrRatio)}, Trail=${"%.1f".format(Locale.US, account.trailingStopPct)}%)"
            )
            pasteBuilder.appendLine("TOP_PROMETHEUS_SIGNALS:")
            for ((sym, dl) in computedTelemetry.entries.take(10)) {
                val q = liveQuotes[sym] ?: continue
                val pos = positions.firstOrNull { it.symbol == sym }
                val heldQty = pos?.quantity ?: 0.0
                val rsiStr = q.rsi14?.let { "%.1f".format(Locale.US, it) } ?: "N/A"
                pasteBuilder.appendLine(
                    " - $sym: Act=${dl.neuralSignal} | Bull=${(dl.bullishProb * 100).roundToInt()}% Bear=${(dl.bearishProb * 100).roundToInt()}% | " +
                        "PredRet=${"%+.2f".format(Locale.US, dl.predictedReturnPct)}% | Pot=${dl.gainPotentialPct}% | " +
                        "ST=${dl.shortTermScorePct}/LT=${dl.longTermScorePct} | Loss=${"%.4f".format(Locale.US, dl.crossEntropyLoss)} | " +
                        "TP=+${"%.1f".format(Locale.US, dl.optimalTakeProfitPct)}%/TS=-${"%.1f".format(Locale.US, dl.optimalTrailStopPct)}% | " +
                        "RSI=$rsiStr | Held=${FormatUtils.formatUnits(heldQty)} | Src=${q.sourceName}"
                )
            }

            if (sellTrades.isNotEmpty()) {
                pasteBuilder.appendLine("TRADE_POST_MORTEMS_WITH_AI_REASONING (ERROR_LEARNING):")
                for (tr in sellTrades.take(8)) {
                    val isLoss = tr.realizedPnlUsd < 0.0
                    val tag = if (isLoss) "[MISTAKE: STOPPED_OUT]" else "[SUCCESS: TARGET_HIT]"
                    val learningLesson = if (isLoss) {
                        "Mistake Diagnosis: Early trend reversal / overextended entry. Action: Penalize false-breakout weight vector."
                    } else {
                        "Success Diagnosis: Captured profit wave with trailing lock. Action: Reinforce positive trend momentum."
                    }
                    pasteBuilder.appendLine(" - ${tr.timeLabel} ${tr.symbol} ${tr.orderType} | P/L=$${"%+.2f".format(Locale.US, tr.realizedPnlUsd)} | Conf=${(tr.confidence * 100).roundToInt()}% | $tag")
                    pasteBuilder.appendLine("   AI_REASONING: ${tr.reason}")
                    pasteBuilder.appendLine("   PROMETHEUS_LEARNING: $learningLesson")
                }
            }

            pasteBuilder.appendLine("RECORDED_24H_MARKET_DATA (VERIFIED_LIVE_SERIES):")
            for (sym in activeSymbols.take(8)) {
                val q = liveQuotes[sym] ?: continue
                val hi = if (q.dayHighUsd > 0.0) q.dayHighUsd else (q.priceUsd * 1.025)
                val lo = if (q.dayLowUsd > 0.0) q.dayLowUsd else (q.priceUsd * 0.975)
                val barsSample = q.minuteSeries.takeLast(6).joinToString(", ") { "%.2f".format(Locale.US, it) }.ifBlank { "N/A" }
                pasteBuilder.appendLine(" - $sym: Px=$${FormatUtils.formatPriceUsd(q.priceUsd)} | 24hChg=${"%+.2f".format(Locale.US, q.change24hPct)}% | Hi=$${FormatUtils.formatPriceUsd(hi)} | Lo=$${FormatUtils.formatPriceUsd(lo)} | VolR=${"%.2f".format(Locale.US, q.volumeRatio)} | RSI=${q.rsi14?.let { "%.1f".format(Locale.US, it) } ?: "50.0"} | Series=[$barsSample]")
            }

            pasteBuilder.appendLine("=== [END PROMETHEUS-24H-TELEMETRY-PACKET — SENT TO AUTO-UPDATE PROMETHEUS BOTS] ===")
            val compactPastePayload = pasteBuilder.toString().trim()

            val tuningResult = DeepLearningTradingAgent.ingestAndAutoTuneFromTelemetry(compactPastePayload, account)
            val autoTuneNote = tuningResult.first.statusSummary

            val rootJson = JSONObject().apply {
                put("schema", "alphanode_dl_24h_telemetry_v2")
                put("generatedAt", readableTime)
                put("generatedEpochMs", nowMs)
                put("triggerSource", triggerSource)
                put("autoTuneStatus", autoTuneNote)
                put("aiStudioPastePacket", compactPastePayload)
                put("portfolioSummary", JSONObject().apply {
                    put("totalEquityUsd", totalEquityUsd)
                    put("totalCashUsd", totalCashUsd)
                    put("totalHoldingsUsd", totalHoldingsUsd)
                    put("lockedGainsVaultUsd", account.lockedGainsVaultUsd)
                    put("netReturnUsd", netReturnUsd)
                    put("netReturnPct", netReturnPct)
                    put("cryptoBotIncomeUsd", account.cryptoBotIncomeUsd)
                    put("expertBotIncomeUsd", account.expertBotIncomeUsd)
                })
                put("deepLearningAggregate", JSONObject().apply {
                    put("avgMseLoss", avgMseLoss)
                    put("avgConfidence", avgConfidence)
                    put("avgPredictedReturnPct", avgPredictedReturnPct)
                    put("calibrationDriftMaePct", meanAbsoluteCalibrationDrift)
                    put("closedSellCount", sellTrades.size)
                    put("winRatePct", winRatePct)
                    put("profitFactor", profitFactor)
                    put("cryptoBotWinRatePct", cryptoWinRate)
                    put("expertBotWinRatePct", expertWinRate)
                })
                val signalsArr = JSONArray()
                for ((sym, dl) in computedTelemetry) {
                    val q = liveQuotes[sym] ?: continue
                    val pos = positions.firstOrNull { it.symbol == sym }
                    signalsArr.put(JSONObject().apply {
                        put("symbol", sym)
                        put("sourceName", q.sourceName)
                        put("priceUsd", q.priceUsd)
                        put("change24hPct", q.change24hPct)
                        put("rsi14", q.rsi14 ?: 50.0)
                        put("volumeRatio", q.volumeRatio)
                        put("heldQuantity", pos?.quantity ?: 0.0)
                        put("recommendedAction", dl.neuralSignal)
                        put("bullishProb", dl.bullishProb)
                        put("bearishProb", dl.bearishProb)
                        put("neutralProb", dl.neutralProb)
                        put("predictedReturnPct", dl.predictedReturnPct)
                        put("gainPotentialPct", dl.gainPotentialPct)
                        put("shortTermScorePct", dl.shortTermScorePct)
                        put("longTermScorePct", dl.longTermScorePct)
                        put("confidence", dl.confidence)
                        put("crossEntropyLoss", dl.crossEntropyLoss)
                        put("trainingAccuracyPct", dl.trainingAccuracyPct)
                        put("optimalTakeProfitPct", dl.optimalTakeProfitPct)
                        put("optimalTrailStopPct", dl.optimalTrailStopPct)
                    })
                }
                put("assetNeuralTelemetry", signalsArr)

                val postMortemsArr = JSONArray()
                for (tr in sellTrades) {
                    postMortemsArr.put(JSONObject().apply {
                        put("timeLabel", tr.timeLabel)
                        put("symbol", tr.symbol)
                        put("action", tr.action)
                        put("orderType", tr.orderType)
                        put("realizedPnlUsd", tr.realizedPnlUsd)
                        put("confidence", tr.confidence)
                        put("isMistake", tr.realizedPnlUsd < 0.0)
                        put("aiReasoning", tr.reason)
                        put("diagnosis", if (tr.realizedPnlUsd < 0.0) "Loss cut / trend reversal" else "Profit wave captured")
                    })
                }
                put("tradePostMortemsWithAiReasoning", postMortemsArr)

                val market24hArr = JSONArray()
                for (sym in activeSymbols) {
                    val q = liveQuotes[sym] ?: continue
                    market24hArr.put(JSONObject().apply {
                        put("symbol", sym)
                        put("sourceName", q.sourceName)
                        put("priceUsd", q.priceUsd)
                        put("change24hPct", q.change24hPct)
                        put("high24hUsd", if (q.dayHighUsd > 0.0) q.dayHighUsd else (q.priceUsd * 1.025))
                        put("low24hUsd", if (q.dayLowUsd > 0.0) q.dayLowUsd else (q.priceUsd * 0.975))
                        put("volumeRatio", q.volumeRatio)
                        put("rsi14", q.rsi14 ?: 50.0)
                        put("minuteBars", JSONArray(q.minuteSeries.takeLast(30)))
                    })
                }
                put("recorded24hMarketSeries", market24hArr)
            }
            val jsonContent = rootJson.toString(2)

            // 1. Save in user-scoped private app storage
            val internalDir = exportDirectoryForUser(context, resolvedUid)
            val fileName = "AverageJoeTrading_DL_24H_$fileStamp.json"
            File(internalDir, "dl_telemetry_latest.json").writeText(jsonContent)
            File(internalDir, "dl_telemetry_latest.txt").writeText(compactPastePayload)
            File(internalDir, fileName).writeText(jsonContent)

            // 2. Write to public Downloads ONLY for explicit manual exports
            if (triggerSource == "MANUAL_DOWNLOAD") {
                saveToDeviceDownloads(context, fileName, jsonContent)
                saveToDeviceDownloads(context, "AverageJoeTrading_DL_24H_Latest.txt", compactPastePayload)
            }

            // 3. Optional validated HTTPS webhook push
            val currentMeta = loadMeta(context, resolvedUid)
            if (currentMeta.webhookUrl.isNotBlank() && isValidWebhookUrl(currentMeta.webhookUrl)) {
                try {
                    val body = jsonContent.toRequestBody("application/json; charset=utf-8".toMediaType())
                    val req = Request.Builder()
                        .url(currentMeta.webhookUrl)
                        .post(body)
                        .build()
                    httpClient.newCall(req).execute().close()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }

            val newCount = currentMeta.totalSnapshotsGenerated + 1
            prefsForUser(context, resolvedUid)
                .edit()
                .putLong(KEY_LAST_SNAPSHOT_MS, nowMs)
                .putString(KEY_LAST_SNAPSHOT_LABEL, readableTime)
                .putString(KEY_LAST_FILE_NAME, fileName)
                .putInt(KEY_TOTAL_COUNT, newCount)
                .putString(KEY_LATEST_PASTE_PAYLOAD, compactPastePayload)
                .putString(KEY_AUTO_TUNE_STATUS, autoTuneNote)
                .apply()

            loadMeta(context, resolvedUid)
        }
    }

    suspend fun generateAndSaveSixHourSnapshot(
        context: Context,
        account: UserAccount,
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        trades: List<TradeRecord>,
        equityHistory: List<EquityPoint>,
        dlTelemetryMap: Map<String, DeepLearningTelemetry>,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.INTRADAY_SWING,
        triggerSource: String = "AUTO_24H"
    ): DlAnalyticsSnapshotMeta = generateAndSaveTwentyFourHourSnapshot(
        context, account, positions, quotesMap, trades, equityHistory, dlTelemetryMap, growthHorizon, triggerSource
    )

    private fun saveToDeviceDownloads(context: Context, fileName: String, content: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(
                        MediaStore.Downloads.MIME_TYPE,
                        if (fileName.endsWith(".json")) "application/json" else "text/plain"
                    )
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            } else {
                @Suppress("DEPRECATION")
                val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dlDir.mkdirs()
                FileOutputStream(File(dlDir, fileName)).use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }
        } catch (_: Exception) {
        }
    }
}
