package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayCurrency: String = "USD",
    val cashUsd: Double = 1000.0,
    val cashEur: Double = 0.0,
    val cashGbp: Double = 0.0,
    val cashJpy: Double = 0.0,
    val cashCad: Double = 0.0,
    val lockedGainsVaultUsd: Double = 0.0,
    val startingBalanceUsd: Double = 1000.0,
    val dailyStartEquityUsd: Double = 1000.0,
    val dailyDate: String = "2026-12-04",
    val minConfidence: Double = 0.62,
    val minRrRatio: Double = 1.35,
    val riskPerTradePct: Double = 2.0,
    val stopLossPct: Double = 2.5,
    val trailingStopEnabled: Boolean = true,
    val trailingStopPct: Double = 2.0,
    val autoSellEnabled: Boolean = true,
    val autoSellTargetPct: Double = 4.0,
    val feePercent: Double = 0.10,
    val maxBuyTrade: Double = 250.0,
    val maxSellTrade: Double = 250.0,
    val dailyLossLimit: Double = 50.0,
    val autoTradeEnabled: Boolean = true,
    val killSwitchActive: Boolean = false,
    val pushAlertsEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val jointBotAccountEnabled: Boolean = false,
    val cryptoBotCashUsd: Double = 0.0,
    val expertBotCashUsd: Double = 0.0,
    val jointBotCashUsd: Double = 0.0,
    val cryptoBotIncomeUsd: Double = 0.0,
    val expertBotIncomeUsd: Double = 0.0,
    val cryptoProceedsPoolUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PortfolioPosition(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val name: String = "",
    val category: String = "TECH & AI",
    val quantity: Double = 0.0,
    val entryPriceUsd: Double = 0.0,
    val customStopLossPct: Double = 0.0,
    val customTrailingStopPct: Double = 0.0,
    val trailingArmed: Boolean = false,
    val trailingPct: Double = 2.0,
    val trailingHwmUsd: Double = 0.0,
    val trailingTriggerUsd: Double = 0.0,
    val aiAction: String = "WAIT",
    val aiConfidence: Double = 0.0,
    val aiRiskPct: Double = 2.5,
    val aiRewardPct: Double = 3.5,
    val aiRewardToRisk: Double = 1.4,
    val aiSuggestedUsd: Double = 0.0,
    val aiPlan: String = "Tap ASK AI for a deep risk/reward trade plan.",
    val aiRiskNote: String = "Not analyzed yet.",
    val aiReason: String = "Waiting for first Gemini evaluation.",
    val aiTime: String = "Never",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TradeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val action: String = "BUY",
    val orderType: String = "MARKET",
    val mode: String = "PAPER",
    val priceUsd: Double = 0.0,
    val quantity: Double = 0.0,
    val valueUsd: Double = 0.0,
    val feeUsd: Double = 0.0,
    val realizedPnlUsd: Double = 0.0,
    val trailPct: Double = 0.0,
    val confidence: Double = 0.0,
    val reason: String = "",
    val timeLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PriceAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val conditionType: String = "PRICE_ABOVE",
    val threshold: Double = 0.0,
    val active: Boolean = true,
    val triggeredCount: Int = 0,
    val lastTriggeredLabel: String = "Never",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EquityPoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val equityUsd: Double = 1000.0,
    val cashUsd: Double = 1000.0,
    val holdingsUsd: Double = 0.0,
    val timeLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LimitOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val side: String = "BUY",
    val triggerCondition: String = "AT_OR_BELOW",
    val targetPriceUsd: Double = 0.0,
    val orderUsdAmount: Double = 0.0,
    val orderUnits: Double = 0.0,
    val sellAll: Boolean = false,
    val trailingStopPct: Double = 0.0,
    val status: String = "ACTIVE",
    val note: String = "",
    val executedPriceUsd: Double = 0.0,
    val executedTimeLabel: String = "Pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class OhlcvCandle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class MarketQuoteSummary(
    val symbol: String,
    val name: String,
    val category: String,
    val priceUsd: Double,
    val prevCloseUsd: Double = priceUsd,
    val postMarketPriceUsd: Double? = null,
    val postMarketChangePct: Double? = null,
    val extendedSessionLabel: String = "Post-Market",
    val change24hPct: Double,
    val intervalMinutes: Int,
    val sourceName: String,
    val marketOpen: Boolean,
    val ema12: Double?,
    val ema26: Double?,
    val sma50: Double?,
    val rsi14: Double?,
    val macd: Double?,
    val macdSignal: Double?,
    val macdHist: Double?,
    val volumeRatio: Double,
    val dayHighUsd: Double,
    val dayLowUsd: Double,
    val recentCandles: List<OhlcvCandle>,
    val candles1m: List<OhlcvCandle> = recentCandles,
    val minuteSeries: List<Double>,
    val oneMinBars: List<Pair<Long, Double>> = emptyList(),
    val fiveMinBars: List<Pair<Long, Double>>
)

data class MarketNewsItem(
    val id: String,
    val title: String,
    val publisher: String,
    val publishedTime: String,
    val relatedSymbol: String,
    val summary: String,
    val sentimentTag: String,
    val url: String
)

data class CatalogAsset(
    val symbol: String,
    val name: String,
    val category: String,
    val note: String,
    val exchange: String = "NASDAQ"
)

data class ScreenerItem(
    val symbol: String,
    val name: String,
    val category: String,
    val priceUsd: Double,
    val change24hPct: Double,
    val volumeRatio: Double,
    val rsi14: Double,
    val momentumScore: Double,
    val exchange: String = "NASDAQ"
)

data class AiDecisionResult(
    val action: String,
    val confidence: Double,
    val riskPct: Double,
    val rewardPct: Double,
    val rewardToRisk: Double,
    val suggestedUsd: Double,
    val plan: String,
    val riskNote: String,
    val reason: String,
    val timeLabel: String,
    val shortTermOutlook: String = "",
    val longTermOutlook: String = "",
    val deepReasoningSteps: List<String> = emptyList(),
    val growthHorizonLabel: String = ""
)

enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val label: String,
    val defaultRatePerUsd: Double
) {
    USD("USD", "$", "US Dollar", 1.0),
    EUR("EUR", "€", "Euro", 0.92),
    GBP("GBP", "£", "British Pound", 0.79),
    JPY("JPY", "¥", "Japanese Yen", 151.80),
    CAD("CAD", "C$", "Canadian Dollar", 1.39);

    companion object {
        fun fromCode(code: String): SupportedCurrency =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class SystemNoticePopup(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val categoryTag: String,
    val body: String,
    val accentType: String = "INFO",
    val symbol: String? = null,
    val aiAction: String? = null,
    val confidencePct: Int? = null,
    val rewardPct: Double? = null,
    val riskPct: Double? = null,
    val rewardToRisk: Double? = null,
    val suggestedUsd: Double? = null,
    val isLoading: Boolean = false,
    val shortTermOutlook: String? = null,
    val longTermOutlook: String? = null,
    val deepReasoningSteps: List<String> = emptyList(),
    val growthHorizonLabel: String? = null
)

data class ActionToastNotification(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val message: String,
    val accentType: String = "SUCCESS", // SUCCESS, AI, INFO, WARNING, ERROR
    val linkedPopup: SystemNoticePopup? = null
)

