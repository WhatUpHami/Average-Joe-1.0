package com.example.data

import android.content.Context
import android.util.Log
import com.example.ui.CustomApiPreferences
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import com.example.util.TimeFmt
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "AiTradingRepo"
private const val PRIMARY_TIMEOUT_MS = 35_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiTradingRepository {

    private val tradeDecisionSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = listOf("BUY", "SELL", "HOLD"),
                description = "Recommended trading action based on risk-to-reward, selected growth horizon, and technical indicators"
            ),
            "confidence" to Schema.double(
                description = "Confidence score between 0.0 and 1.0"
            ),
            "risk_pct" to Schema.double(
                description = "Realistic stop-loss distance in percent calibrated to the growth horizon (e.g. 1.2 to 10.0)"
            ),
            "reward_pct" to Schema.double(
                description = "Realistic upside target in percent calibrated to the growth horizon (e.g. 2.2 to 25.0)"
            ),
            "plan" to Schema.string(
                description = "Concise tactical trade execution plan under 200 characters"
            ),
            "risk" to Schema.string(
                description = "Primary downside or volatility risk note under 200 characters"
            ),
            "reason" to Schema.string(
                description = "Deep multi-factor rationale referencing RSI, MACD, EMA/SMA, volume, and neural probabilities"
            ),
            "short_term_outlook" to Schema.string(
                description = "Dedicated short-term growth thesis (minutes to 5 days: entry timing, catalyst/scalp zones, resistance/support) under 240 chars"
            ),
            "long_term_outlook" to Schema.string(
                description = "Dedicated long-term growth thesis (weeks to 3 years: structural trend, SMA-50 posture, compounding moat/cycle) under 240 chars"
            ),
            "deep_thesis_steps" to Schema.array(
                items = Schema.string(description = "One concise quantitative reasoning step"),
                description = "3 to 4 ordered analytical reasoning steps backing the verdict"
            )
        )
    )

    private val systemPromptText =
        "You are an institutional quantitative risk/reward and Deep Learning ensemble trading strategist for a crypto & equity trading desk. " +
            "You receive live OHLCV technical indicators AND the forward-pass output of an online-trained 2-layer Momentum Deep Learning MLP neural network " +
            "(10 features including SMA-50 structural trend and Risk-Adjusted Trend Stability). " +
            "Think deeply about BOTH (A) Short-Term Growth opportunity (1m-5d micro-momentum, volume surge, RSI inflection) AND " +
            "(B) Long-Term Growth durability (2w-3y structural trend above SMA-50, EMA-12/26 regime, secular compounding potential), while tailoring final execution thresholds and stop/target sizing to 'selected_growth_horizon'. " +
            "Rules: " +
            "1) Choose HOLD if setups are choppy or reward_pct / max(risk_pct, 0.1) < min_reward_to_risk. " +
            "2) Calibrate risk_pct and reward_pct cleanly to 'selected_growth_horizon' (tighter for Ultra-Short/Intraday; wider for Secular/Value Compounder). " +
            "3) Never recommend SELL if held_value_usd < 1.00. Never recommend BUY if available_cash_usd < 1.00. " +
            "4) Always populate short_term_outlook, long_term_outlook, and 3-4 deep_thesis_steps referencing neural telemetry & indicators, returning strict JSON."

    private fun createStructuredDecisionModel(modelName: String, level: ThinkingLevel, maxTokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPromptText) },
            generationConfig = generationConfig {
                temperature = 0.35f
                responseMimeType = "application/json"
                responseSchema = tradeDecisionSchema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createScreenerTextModel(modelName: String, level: ThinkingLevel, maxTokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "You are a quantitative multi-horizon growth screener. Given ranked stocks, ETFs, and crypto pairs plus the user's selected growth horizon, " +
                        "analyze deeply and output: (1) TOP SHORT-TERM GROWTH PICKS (1m-5d breakout/scalp leaders) and " +
                        "(2) TOP LONG-TERM GROWTH PICKS (weeks-years structural trend/compounders), each with setup, R:R outlook, and key risk. Plain text under 900 chars."
                )
            },
            generationConfig = generationConfig {
                temperature = 0.35f
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDecisionModel by lazy {
        createStructuredDecisionModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM, maxTokens = 6144)
    }

    private val fallbackDecisionModel by lazy {
        createStructuredDecisionModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.LOW, maxTokens = 4096)
    }

    private val primaryScreenerModel by lazy {
        createScreenerTextModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM, maxTokens = 4096)
    }

    private val fallbackScreenerModel by lazy {
        createScreenerTextModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.LOW, maxTokens = 2048)
    }

    private val challengerCriticModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = content {
                text(
                    "You are Model B (Adversarial Risk Critic & Quantitative Co-Strategist). " +
                        "You receive the raw market indicators, the 2-layer Deep Learning MLP neural telemetry, AND Model A's proposed trade JSON. " +
                        "Critically stress-test Model A's proposal for false breakouts, RSI exhaustion, weak volume, or poor reward-to-risk. " +
                        "Confirm the trade if indicators and neural probabilities align, or downgrade/adjust confidence and stop/target levels if risks are elevated. " +
                        "Return strict JSON matching the trade decision schema."
                )
            },
            generationConfig = generationConfig {
                temperature = 0.25f
                responseMimeType = "application/json"
                responseSchema = tradeDecisionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private suspend fun callSpecificAiProvider(
        context: Context?,
        provider: String,
        systemPrompt: String,
        userPrompt: String,
        isCriticPass: Boolean = false
    ): String? {
        if (context == null) return null
        if (provider == "gemini" || provider == "gemini_critic") {
            val targetModel = if (isCriticPass || provider == "gemini_critic") {
                challengerCriticModel
            } else {
                primaryDecisionModel
            }
            val buffer = StringBuilder()
            try {
                targetModel.generateContentStream(userPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                return buffer.toString().takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                Log.w(TAG, "Gemini ($provider) call failed", e)
                return null
            }
        }

        val client = HttpClients.shared
        val mediaType = "application/json; charset=utf-8".toMediaType()

        try {
            when (provider) {
                "openai" -> {
                    val apiKey = CustomApiPreferences.getOpenAiKey(context)
                    if (apiKey.isBlank()) return null
                    val jsonBody = JSONObject().apply {
                        put("model", "gpt-4o")
                        put(
                            "messages",
                            JSONArray().apply {
                                put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                            }
                        )
                        put("response_format", JSONObject().apply { put("type", "json_object") })
                        put("temperature", 0.35)
                    }
                    val request = Request.Builder()
                        .url("https://api.openai.com/v1/chat/completions")
                        .addHeader("Authorization", "Bearer $apiKey")
                        .post(jsonBody.toString().toRequestBody(mediaType))
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return null
                        val bodyStr = response.body?.string().orEmpty()
                        val root = JSONObject(bodyStr)
                        return root.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                    }
                }
                "anthropic" -> {
                    val apiKey = CustomApiPreferences.getAnthropicKey(context)
                    if (apiKey.isBlank()) return null
                    val jsonBody = JSONObject().apply {
                        put("model", "claude-3-5-sonnet-20241022")
                        put("system", systemPrompt)
                        put(
                            "messages",
                            JSONArray().apply {
                                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                            }
                        )
                        put("max_tokens", 4096)
                    }
                    val request = Request.Builder()
                        .url("https://api.anthropic.com/v1/messages")
                        .addHeader("x-api-key", apiKey)
                        .addHeader("anthropic-version", "2023-06-01")
                        .post(jsonBody.toString().toRequestBody(mediaType))
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return null
                        val bodyStr = response.body?.string().orEmpty()
                        val root = JSONObject(bodyStr)
                        return root.getJSONArray("content").getJSONObject(0).getString("text")
                    }
                }
                "deepseek" -> {
                    val apiKey = CustomApiPreferences.getDeepSeekKey(context)
                    if (apiKey.isBlank()) return null
                    val jsonBody = JSONObject().apply {
                        put("model", "deepseek-chat")
                        put(
                            "messages",
                            JSONArray().apply {
                                put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                            }
                        )
                        put("response_format", JSONObject().apply { put("type", "json_object") })
                        put("temperature", 0.35)
                    }
                    val request = Request.Builder()
                        .url("https://api.deepseek.com/v1/chat/completions")
                        .addHeader("Authorization", "Bearer $apiKey")
                        .post(jsonBody.toString().toRequestBody(mediaType))
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return null
                        val bodyStr = response.body?.string().orEmpty()
                        val root = JSONObject(bodyStr)
                        return root.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                    }
                }
                "custom" -> {
                    val url = CustomApiPreferences.getCustomAiUrl(context)
                    val apiKey = CustomApiPreferences.getCustomAiKey(context)
                    val modelName = CustomApiPreferences.getCustomAiModel(context)
                    if (url.isBlank()) return null
                    val jsonBody = JSONObject().apply {
                        put("model", modelName.ifBlank { "gpt-4o" })
                        put(
                            "messages",
                            JSONArray().apply {
                                put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                            }
                        )
                        put("temperature", 0.35)
                    }
                    val reqBuilder = Request.Builder().url(url)
                    if (apiKey.isNotBlank()) {
                        reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                    }
                    val request = reqBuilder.post(jsonBody.toString().toRequestBody(mediaType)).build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return null
                        val bodyStr = response.body?.string().orEmpty()
                        val root = JSONObject(bodyStr)
                        return root.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Provider $provider call failed", e)
        }
        return null
    }

    private suspend fun callThirdPartyOrDualModel(
        context: Context?,
        systemPrompt: String,
        userPrompt: String
    ): String? {
        if (context == null) return null
        val primaryProvider = CustomApiPreferences.getActiveAiProvider(context)
        val dualEnabled = CustomApiPreferences.isDualModelEnabled(context)
        val secondaryProvider = CustomApiPreferences.getSecondaryAiProvider(context)

        var effectiveModelALabel = primaryProvider.uppercase()
        val jsonA = callSpecificAiProvider(context, primaryProvider, systemPrompt, userPrompt, isCriticPass = false) ?: run {
            effectiveModelALabel = "GEMINI-4-HYDROGEN"
            try {
                runWithFallback(primaryDecisionModel, fallbackDecisionModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(userPrompt).collect { buffer.append(it.text.orEmpty()) }
                    buffer.toString()
                }
            } catch (_: Exception) {
                null
            }
        } ?: return null

        if (!dualEnabled) {
            return jsonA
        }

        val critiquePrompt =
            "You are Model B (Challenger & Risk Critic AI). Model A ($effectiveModelALabel) evaluated the market & Deep Learning MLP telemetry below and proposed this trade decision:\n" +
                "MODEL_A_PROPOSAL:\n$jsonA\n\n" +
                "MARKET_AND_DEEP_LEARNING_TELEMETRY:\n$userPrompt\n\n" +
                "Cross-examine Model A's proposal against the RSI, MACD, volume ratio, and Deep Learning neural probabilities. " +
                "Return strict JSON matching the exact same schema (action, confidence, risk_pct, reward_pct, plan, risk, reason, short_term_outlook, long_term_outlook, deep_thesis_steps)."

        var effectiveModelBLabel = secondaryProvider.uppercase()
        val jsonB = callSpecificAiProvider(
            context = context,
            provider = secondaryProvider,
            systemPrompt = "You are Model B, an adversarial quantitative risk-critic co-strategist. Return strict JSON.",
            userPrompt = critiquePrompt,
            isCriticPass = true
        ) ?: run {
            effectiveModelBLabel = "GEMINI-3.5-CRITIC"
            callSpecificAiProvider(
                context = context,
                provider = "gemini_critic",
                systemPrompt = systemPrompt,
                userPrompt = critiquePrompt,
                isCriticPass = true
            )
        } ?: return jsonA

        try {
            val rootA = JSONObject(jsonA)
            val rootB = JSONObject(jsonB)

            val actionA = rootA.optString("action", "HOLD").uppercase().trim()
            val actionB = rootB.optString("action", "HOLD").uppercase().trim()
            val confA = rootA.optDouble("confidence", 0.5).coerceIn(0.0, 1.0)
            val confB = rootB.optDouble("confidence", 0.5).coerceIn(0.0, 1.0)

            val finalAction = when {
                actionA == actionB -> actionA
                actionA in listOf("BUY", "SELL") && actionB == "HOLD" && confA >= 0.72 && confB <= 0.58 -> actionA
                actionB in listOf("BUY", "SELL") && actionA == "HOLD" && confB >= 0.75 && confA <= 0.55 -> actionB
                else -> "HOLD"
            }
            val blendedConf = if (actionA == actionB) {
                (((confA + confB) / 2.0) + 0.04).coerceIn(0.0, 0.99)
            } else {
                ((confA + confB) / 2.0).coerceIn(0.0, 0.95)
            }

            val riskA = rootA.optDouble("risk_pct", 2.0)
            val riskB = rootB.optDouble("risk_pct", riskA)
            val rewardA = rootA.optDouble("reward_pct", 4.0)
            val rewardB = rootB.optDouble("reward_pct", rewardA)

            val reasonA = rootA.optString("reason", "").take(150)
            val reasonB = rootB.optString("reason", "").take(150)
            val consensusTag = if (actionA == actionB) "CONSENSUS $finalAction" else "SPLIT -> $finalAction"
            val blendedReason =
                "[Dual-AI Debate ($consensusTag): Model A ($effectiveModelALabel)=$actionA ${(confA * 100).roundToInt()}% vs Model B ($effectiveModelBLabel)=$actionB ${(confB * 100).roundToInt()}%] " +
                    "A: $reasonA | B: $reasonB"

            rootA.put("action", finalAction)
            rootA.put("confidence", blendedConf)
            rootA.put("risk_pct", (riskA + riskB) / 2.0)
            rootA.put("reward_pct", (rewardA + rewardB) / 2.0)
            rootA.put("reason", blendedReason)
            return rootA.toString()
        } catch (_: Exception) {
            return jsonA
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun computeRiskSizedUsd(
        action: String,
        equityUsd: Double,
        cashUsd: Double,
        heldValueUsd: Double,
        riskPct: Double,
        account: UserAccount
    ): Double {
        if (action == "HOLD") return 0.0
        val riskBudgetFraction = account.riskPerTradePct / 100.0
        val stopFraction = max(0.1, riskPct) / 100.0
        val rawPositionUsd = (max(0.0, equityUsd) * riskBudgetFraction) / stopFraction

        if (action == "BUY") {
            val feeRate = account.feePercent / 100.0
            val maxCashSpend = max(0.0, cashUsd / (1.0 + feeRate))
            val sized = min(rawPositionUsd, min(account.maxBuyTrade, maxCashSpend))
            return if (sized >= 1.0) (sized * 100.0).roundToInt() / 100.0 else 0.0
        }

        if (action == "SELL") {
            val sized = min(rawPositionUsd, min(account.maxSellTrade, max(0.0, heldValueUsd)))
            return if (sized >= 1.0) (sized * 100.0).roundToInt() / 100.0 else 0.0
        }

        return 0.0
    }

    suspend fun evaluateAssetDecision(
        quote: MarketQuoteSummary,
        position: PortfolioPosition?,
        account: UserAccount,
        totalEquityUsd: Double,
        availableCashUsd: Double,
        dlTelemetryOverride: DeepLearningTelemetry? = null,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE,
        context: Context? = null
    ): AiDecisionResult {
        val dlTelemetry = dlTelemetryOverride ?: DeepLearningTradingAgent.runOnlineTrainingAndInference(
            quote = quote,
            position = position,
            account = account,
            totalEquityUsd = totalEquityUsd,
            availableCashUsd = availableCashUsd,
            growthHorizon = growthHorizon
        )

        val heldQty = position?.quantity ?: 0.0
        val heldValueUsd = heldQty * quote.priceUsd
        val stopLossPct = if ((position?.customStopLossPct ?: 0.0) > 0.0) {
            position!!.customStopLossPct
        } else {
            account.stopLossPct
        }
        val trailPct = if ((position?.customTrailingStopPct ?: 0.0) > 0.0) {
            position!!.customTrailingStopPct
        } else {
            account.trailingStopPct
        }

        val candlesJson = JSONArray()
        for (c in quote.recentCandles) {
            candlesJson.put(
                JSONObject().apply {
                    put("o", (c.open * 1000.0).roundToInt() / 1000.0)
                    put("h", (c.high * 1000.0).roundToInt() / 1000.0)
                    put("l", (c.low * 1000.0).roundToInt() / 1000.0)
                    put("c", (c.close * 1000.0).roundToInt() / 1000.0)
                    put("v", c.volume.roundToInt())
                }
            )
        }

        val attributionsJson = JSONArray()
        for (attr in dlTelemetry.featureAttributions) {
            attributionsJson.put(
                JSONObject().apply {
                    put("feature", attr.name)
                    put("norm_val", attr.normalizedValue)
                    put("impact", attr.impactScore)
                }
            )
        }

        val payloadJson = JSONObject().apply {
            put("asset", quote.symbol)
            put("name", quote.name)
            put("data_source", quote.sourceName)
            put("candle_interval_minutes", quote.intervalMinutes)
            put("current_price_usd", quote.priceUsd)
            put("change_24h_percent", quote.change24hPct)
            put(
                "indicators",
                JSONObject().apply {
                    put("ema_12", quote.ema12)
                    put("ema_26", quote.ema26)
                    put("sma_50", quote.sma50)
                    put("rsi_14", quote.rsi14)
                    put("macd", quote.macd)
                    put("macd_signal", quote.macdSignal)
                    put("macd_histogram", quote.macdHist)
                    put("volume_ratio_vs_20_avg", quote.volumeRatio)
                }
            )
            put("selected_growth_horizon", growthHorizon.label)
            put("growth_strategy_category", growthHorizon.category.label)
            put("growth_horizon_guidance", growthHorizon.aiGuidance)
            put(
                "deep_learning_neural_agent",
                JSONObject().apply {
                    put("architecture", dlTelemetry.architectureLabel)
                    put("neural_signal", dlTelemetry.neuralSignal)
                    put("bullish_prob", dlTelemetry.bullishProb)
                    put("neutral_prob", dlTelemetry.neutralProb)
                    put("bearish_prob", dlTelemetry.bearishProb)
                    put("short_term_score_pct", dlTelemetry.shortTermScorePct)
                    put("long_term_score_pct", dlTelemetry.longTermScorePct)
                    put("projected_short_term_pct", dlTelemetry.projectedShortTermPct)
                    put("projected_long_term_pct", dlTelemetry.projectedLongTermPct)
                    put("predicted_next_return_pct", dlTelemetry.predictedReturnPct)
                    put("volatility_regime", dlTelemetry.volatilityRegime)
                    put("optimal_trail_stop_pct", dlTelemetry.optimalTrailStopPct)
                    put("optimal_take_profit_pct", dlTelemetry.optimalTakeProfitPct)
                    put("half_kelly_allocation_pct", dlTelemetry.kellyAllocationPct)
                    put("sgd_training_accuracy_pct", dlTelemetry.trainingAccuracyPct)
                    put("top_feature_attributions", attributionsJson)
                }
            )
            put("last_10_closed_candles", candlesJson)
            put(
                "account",
                JSONObject().apply {
                    put("total_equity_usd", totalEquityUsd)
                    put("available_cash_usd", availableCashUsd)
                    put("held_quantity", heldQty)
                    put("held_value_usd", heldValueUsd)
                    put("risk_per_trade_pct", account.riskPerTradePct)
                    put("stop_loss_pct", stopLossPct)
                    put("trailing_stop_pct", trailPct)
                    put("auto_sell_target_pct", account.autoSellTargetPct)
                    put("max_buy_usd", account.maxBuyTrade)
                    put("max_sell_usd", account.maxSellTrade)
                    put("fee_percent", account.feePercent)
                    put("min_reward_to_risk", account.minRrRatio)
                }
            )
        }

        val prompt =
            "Think deeply about both short-term growth (${dlTelemetry.shortTermScorePct}/100) and long-term growth (${dlTelemetry.longTermScorePct}/100) for '${growthHorizon.label}', and synthesize the Momentum Deep Learning neural telemetry with OHLCV indicators into an ensemble trade decision:\n$payloadJson"

        val fallbackShortOutlook = "Short-Term Score ${dlTelemetry.shortTermScorePct}/100 (est. ${"%+.2f".format(dlTelemetry.projectedShortTermPct)}%). RSI=${"%.1f".format(quote.rsi14 ?: 50.0)}, Vol=${"%.2fx".format(quote.volumeRatio)}."
        val fallbackLongOutlook = "Long-Term Score ${dlTelemetry.longTermScorePct}/100 (est. ${"%+.1f".format(dlTelemetry.projectedLongTermPct)}%). Regime: ${dlTelemetry.volatilityRegime}."

        val jsonString = callThirdPartyOrDualModel(context, systemPromptText, prompt) ?: try {
            runWithFallback(
                primary = primaryDecisionModel,
                fallback = fallbackDecisionModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud AI ensemble fallback to on-device Deep Learning MLP agent", e)
            return AiDecisionResult(
                action = dlTelemetry.neuralSignal,
                confidence = dlTelemetry.confidence,
                riskPct = dlTelemetry.optimalTrailStopPct,
                rewardPct = dlTelemetry.optimalTakeProfitPct,
                rewardToRisk = dlTelemetry.rewardToRisk,
                suggestedUsd = dlTelemetry.suggestedUsd,
                plan = dlTelemetry.tacticalSummary,
                riskNote = "Vol Regime: ${dlTelemetry.volatilityRegime} (${"%.2f".format(dlTelemetry.annualizedVolPct)}% ann. vol) • Half-Kelly ${"%.1f".format(dlTelemetry.kellyAllocationPct)}%",
                reason = "DL MLP (${"%.1f".format(dlTelemetry.trainingAccuracyPct)}% acc): P(Bull)=${(dlTelemetry.bullishProb * 100).roundToInt()}%, P(Bear)=${(dlTelemetry.bearishProb * 100).roundToInt()}%, E[Ret]=${"%+.2f".format(dlTelemetry.predictedReturnPct)}%.",
                timeLabel = dlTelemetry.timeLabel,
                shortTermOutlook = fallbackShortOutlook,
                longTermOutlook = fallbackLongOutlook,
                deepReasoningSteps = dlTelemetry.deepReasoningSteps,
                growthHorizonLabel = growthHorizon.label
            )
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }

        val parsed = JSONObject(jsonString)
        var action = parsed.optString("action", dlTelemetry.neuralSignal).uppercase().trim()
        if (action !in listOf("BUY", "SELL", "HOLD")) {
            action = dlTelemetry.neuralSignal
        }

        val geminiConf = parsed.optDouble("confidence", dlTelemetry.confidence).coerceIn(0.0, 1.0)
        val blendedConfidence = ((geminiConf * 0.55 + dlTelemetry.confidence * 0.45) * 100.0).roundToInt() / 100.0
        val riskPct = parsed.optDouble("risk_pct", dlTelemetry.optimalTrailStopPct).coerceIn(0.25, 50.0)
        val rewardPct = parsed.optDouble("reward_pct", dlTelemetry.optimalTakeProfitPct).coerceIn(0.0, 100.0)
        val rrRatio = if (riskPct > 0.0) ((rewardPct / riskPct) * 100.0).roundToInt() / 100.0 else 0.0

        val plan = parsed.optString("plan", dlTelemetry.tacticalSummary).trim().take(240)
        val riskNote = parsed.optString(
            "risk",
            "Vol Regime: ${dlTelemetry.volatilityRegime} • Half-Kelly ${"%.1f".format(dlTelemetry.kellyAllocationPct)}%"
        ).trim().take(240)
        var reason = parsed.optString("reason", "Evaluated Momentum DL MLP + technical indicators.").trim().take(380)
        val shortOutlook = parsed.optString("short_term_outlook", "").trim().ifBlank { fallbackShortOutlook }.take(260)
        val longOutlook = parsed.optString("long_term_outlook", "").trim().ifBlank { fallbackLongOutlook }.take(260)

        val stepsArray = parsed.optJSONArray("deep_thesis_steps")
        val parsedSteps = if (stepsArray != null) {
            (0 until stepsArray.length())
                .mapNotNull { idx -> stepsArray.optString(idx)?.trim()?.takeIf { it.isNotBlank() } }
                .ifEmpty { dlTelemetry.deepReasoningSteps }
        } else {
            dlTelemetry.deepReasoningSteps
        }

        if (action in listOf("BUY", "SELL") && rrRatio < account.minRrRatio) {
            reason = "R:R ${"%.2f".format(rrRatio)} < min ${"%.2f".format(account.minRrRatio)} " +
                "(Risk -${"%.1f".format(riskPct)}% / Reward +${"%.1f".format(rewardPct)}%). $reason"
            action = "HOLD"
        }

        val suggestedUsd = if (action in listOf("BUY", "SELL")) {
            val sized = computeRiskSizedUsd(
                action = action,
                equityUsd = totalEquityUsd,
                cashUsd = availableCashUsd,
                heldValueUsd = heldValueUsd,
                riskPct = riskPct,
                account = account
            )
            if (sized <= 0.0) {
                action = "HOLD"
                reason = "Risk-sized notional < $1.00 (Risk -${"%.1f".format(riskPct)}%, R:R ${"%.2f".format(rrRatio)}x). $reason"
            }
            sized
        } else {
            0.0
        }

        val timeStamp = TimeFmt.time()

        return AiDecisionResult(
            action = action,
            confidence = blendedConfidence,
            riskPct = (riskPct * 100.0).roundToInt() / 100.0,
            rewardPct = (rewardPct * 100.0).roundToInt() / 100.0,
            rewardToRisk = rrRatio,
            suggestedUsd = suggestedUsd,
            plan = plan,
            riskNote = riskNote,
            reason = "[${growthHorizon.shortBadge} • DL ${(dlTelemetry.bullishProb * 100).roundToInt()}%B] $reason".take(400),
            timeLabel = timeStamp,
            shortTermOutlook = shortOutlook,
            longTermOutlook = longOutlook,
            deepReasoningSteps = parsedSteps,
            growthHorizonLabel = growthHorizon.label
        )
    }

    suspend fun analyzeMarketScreener(
        screenerList: List<ScreenerItem>,
        growthHorizon: GrowthHorizonOption = GrowthHorizonOption.SHORT_BREAKOUT_CAPTURE,
        context: Context? = null
    ): String {
        val root = JSONObject().apply {
            put("selected_growth_horizon", growthHorizon.label)
            put("growth_category", growthHorizon.category.label)
            val array = JSONArray()
            for (item in screenerList.take(10)) {
                array.put(
                    JSONObject().apply {
                        put("symbol", item.symbol)
                        put("name", item.name)
                        put("exchange", item.exchange)
                        put("category", item.category)
                        put("price", (item.priceUsd * 100.0).roundToInt() / 100.0)
                        put("chg_24h_pct", (item.change24hPct * 100.0).roundToInt() / 100.0)
                        put("rsi_14", (item.rsi14 * 10.0).roundToInt() / 10.0)
                        put("vol_ratio", (item.volumeRatio * 100.0).roundToInt() / 100.0)
                        put("momentum_score", item.momentumScore)
                    }
                )
            }
            put("candidates", array)
        }

        val rootStr = root.toString()
        val screenerSystemPrompt = "You are a beginner-friendly AI market guide. Given the top ranked stocks, ETFs, and crypto pairs plus the user's selected growth horizon, write a simple, easy-to-understand summary in plain everyday English (avoid dense wall-of-jargon): (1) MARKET MOOD TODAY in 1 short sentence, (2) BEST QUICK-GAIN PICKS (next few hours/days) and why in plain words, and (3) BEST LONG-TERM STEADY GROWTH PICKS (weeks to months) and why in plain words. Plain text under 850 chars."

        val text = callThirdPartyOrDualModel(context, screenerSystemPrompt, rootStr) ?: runWithFallback(
            primary = primaryScreenerModel,
            fallback = fallbackScreenerModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(rootStr).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (text.isBlank()) {
            throw IllegalStateException("AI screener returned an empty response.")
        }
        return text.trim().take(1000)
    }
}
