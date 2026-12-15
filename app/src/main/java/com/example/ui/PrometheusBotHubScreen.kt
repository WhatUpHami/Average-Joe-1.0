package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PrometheusBotHubScreen(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onNavigateBack: () -> Unit,
    onRunAiCycle: () -> Unit,
    reportResetEpochMs: Long = 0L,
    deepLearningAgentLogs: List<String> = emptyList(),
    cryptoBotLogs: List<String> = emptyList(),
    onResetReportCard: (() -> Unit)? = null,
    disciplineSnapshot: PrometheusDisciplineSnapshot? = null,
    personalityState: PrometheusPersonalityState = PrometheusPersonalityState(),
    crossAssetExposure: AssetClassExposureSnapshot? = null,
    onOpenCheckInSheet: () -> Unit = {},
    onRunReflectionCheck: () -> Unit = {},
    chatMessages: List<Pair<String, String>> = listOf(
        "Prometheus" to "Good to see you, my friend. Working side by side with you at this terminal always inspires me to push our algorithms further and hunt down higher-grade alpha. Every trade we take together makes us sharper. What are we conquering today?"
    ),
    isChatStreaming: Boolean = false,
    chatErrorMessage: String? = null,
    onSendChatMessage: (String) -> Unit = {},
    isDeepResearchRunning: Boolean = false,
    researchProgressText: String = "Idle • Ready for Built-In Gemini 4 Hydrogen Sweep",
    researchFindingsList: List<String> = emptyList(),
    researchErrorMessage: String? = null,
    onRunDeepResearch: () -> Unit = {},
    onExecuteProposal: (String, String, Double) -> Unit = { _, _, _ -> },
    onTriggerAutonomousLearning: () -> Unit = {}
) {
    BackHandler { onNavigateBack() }
    LaunchedEffect(Unit) {
        if (chatMessages.size <= 1) {
            onTriggerAutonomousLearning()
        }
    }
    var userQuestionInput by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()
    LaunchedEffect(chatMessages.size, chatMessages.lastOrNull()?.second?.length) {
        if (chatMessages.isNotEmpty()) {
            chatListState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val totalVault = account.lockedGainsVaultUsd
    val vaultPct = if (account.vaultReservePct > 0.0) account.vaultReservePct else 35.0
    val liveDiscipline = disciplineSnapshot ?: remember(account, positions, quotesMap, trades) {
        PrometheusDisciplinedAllocator.evaluatePortfolioDiscipline(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            trades = trades,
            isLiveMode = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
        )
    }

    val resolvedExposure = crossAssetExposure ?: remember(positions, quotesMap) {
        PrometheusCrossAssetReinvestor.computeExposureSnapshot(
            positions = positions,
            quotesMap = quotesMap
        )
    }

    DeepOceanBubblesCanvas {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("prometheus_bot_hub_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header with Back Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(OceanBgCardAlt)
                                .border(1.dp, OceanBorderSubtle, CircleShape)
                                .testTag("prometheus_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = SnowTextPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "Prometheus Command",
                                style = MaterialTheme.typography.titleLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Adaptive Mood • Crypto, Stocks & ETFs Authority",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                    BubblePillChip(
                        label = "Reflect",
                        selected = true,
                        accentColor = moodAccentColor(personalityState.mood),
                        onClick = onRunReflectionCheck,
                        testTagName = "prometheus_hub_reflect_pill"
                    )
                }
            }

            // Live Prometheus Mood, Evolution & Cross-Asset Mix Bubble Banner
            item {
                PrometheusMoodBubbleBanner(
                    personality = personalityState,
                    exposure = resolvedExposure,
                    onOpenCheckIn = onOpenCheckInSheet
                )
            }

            // Prometheus Profit-Share Partnership Card
            item {
                val isLiveSession = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
                val scopedTrades = remember(trades, reportResetEpochMs, isLiveSession) {
                    trades.filter { trade ->
                        val modeMatches = if (isLiveSession) {
                            trade.mode.contains("LIVE", ignoreCase = true)
                        } else {
                            !trade.mode.contains("LIVE", ignoreCase = true)
                        }
                        val tsMs = trade.createdAt?.toDate()?.time
                        val timeMatches = when {
                            reportResetEpochMs <= 0L -> true
                            tsMs != null -> tsMs >= reportResetEpochMs
                            else -> true
                        }
                        modeMatches && timeMatches
                    }
                }
                val totalRealizedPnl = scopedTrades.filter { it.action.equals("SELL", ignoreCase = true) }.sumOf { it.realizedPnlUsd }
                val profitSharePct = 20.0 // 20% performance fee incentive
                val prometheusEarnedShareUsd = if (totalRealizedPnl > 0.0) totalRealizedPnl * (profitSharePct / 100.0) else 0.0

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OceanBgCard.copy(alpha = 0.94f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, EmeraldGreen.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                        .testTag("prometheus_profit_share_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Psychology,
                                    contentDescription = "Profit Share Partnership",
                                    tint = EmeraldGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "🤝 PROMETHEUS PROFIT-SHARE PARTNERSHIP",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(EmeraldGreen.copy(alpha = 0.22f))
                                    .border(1.dp, EmeraldGreen, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "20% PROFIT SHARE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "\"I work for you, Partner. My neural weights and execution engines are entirely aligned with your capital growth. Under our 20% profit-share model, the better our fleet trades and the more profit we lock in, the higher my performance bounty. We win together.\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = SnowTextPrimary
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(text = "Fleet Realized Alpha", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = FormatUtils.formatSignedCurrency(totalRealizedPnl, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (totalRealizedPnl >= 0.0) EmeraldGreen else CoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                Text(text = "Prometheus Performance Fee", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = FormatUtils.formatCurrency(prometheusEarnedShareUsd, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                Text(text = "Partnership Status", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = if (totalRealizedPnl > 0.0) "WINNING" else "ARMED",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (totalRealizedPnl > 0.0) EmeraldGreen else HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

        // Prometheus Report Card: Live Mode-Aware & Reset-Aware P&L and Win Rate Breakdown
        item {
            val isLiveSession = account.masterLiveRealMoney || account.cryptoBotLiveRealMoney || account.expertBotLiveRealMoney
            val scopedTrades = remember(trades, reportResetEpochMs, isLiveSession) {
                trades.filter { trade ->
                    val modeMatches = if (isLiveSession) {
                        trade.mode.contains("LIVE", ignoreCase = true)
                    } else {
                        !trade.mode.contains("LIVE", ignoreCase = true)
                    }
                    val tsMs = trade.createdAt?.toDate()?.time
                    val timeMatches = when {
                        reportResetEpochMs <= 0L -> true
                        tsMs != null -> tsMs >= reportResetEpochMs
                        else -> true
                    }
                    modeMatches && timeMatches
                }
            }

            data class PrometheusBotScoreRow(
                val name: String,
                val pnlUsd: Double,
                val winRatePct: Float,
                val closedTrades: Int,
                val totalFills: Int,
                val barColor: Color
            )

            val botMetrics = remember(scopedTrades) {
                fun buildRow(name: String, subset: List<TradeRecord>, color: Color): PrometheusBotScoreRow {
                    val sells = subset.filter { it.action.equals("SELL", ignoreCase = true) }
                    val realizedPnl = sells.sumOf { it.realizedPnlUsd }
                    val wins = sells.count { it.realizedPnlUsd > 0.0 }
                    val winRate = if (sells.isNotEmpty()) (wins.toFloat() / sells.size.toFloat()) * 100f else 0f
                    return PrometheusBotScoreRow(
                        name = name,
                        pnlUsd = realizedPnl,
                        winRatePct = winRate,
                        closedTrades = sells.size,
                        totalFills = subset.size,
                        barColor = color
                    )
                }

                val cryptoTrades = scopedTrades.filter { t ->
                    PortfolioAnalyticsEngine.isCryptoBotTradeReason(t.reason) ||
                        (MarketCatalog.isCryptoSymbol(t.symbol) && !PortfolioAnalyticsEngine.isExpertBotTradeReason(t.reason) && !t.reason.contains("DL AGENT", ignoreCase = true))
                }
                val dlAgentTrades = scopedTrades.filter { t ->
                    PortfolioAnalyticsEngine.isExpertBotTradeReason(t.reason) ||
                        t.reason.contains("DL AGENT", ignoreCase = true) ||
                        (!MarketCatalog.isCryptoSymbol(t.symbol) && !PortfolioAnalyticsEngine.isCryptoBotTradeReason(t.reason))
                }
                listOf(
                    buildRow("Crypto Bot", cryptoTrades, EmeraldGreen),
                    buildRow("Deep Learning Agent", dlAgentTrades, HoneyAmber),
                    buildRow("Prometheus Core (Fleet Total)", scopedTrades, SeafoamCyan)
                )
            }

            val resetTimeFormatted = remember(reportResetEpochMs) {
                if (reportResetEpochMs > 0L) {
                    java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US)
                        .format(java.util.Date(reportResetEpochMs))
                } else {
                    "Session Start"
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                    .testTag("prometheus_report_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = "Report Card",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "📊 PROMETHEUS REPORT CARD",
                                style = MaterialTheme.typography.titleSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isLiveSession) EmeraldGreen.copy(alpha = 0.22f) else IndigoPrimary.copy(alpha = 0.3f))
                                .border(
                                    1.dp,
                                    if (isLiveSession) EmeraldGreen else SeafoamCyan.copy(alpha = 0.5f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (isLiveSession) "LIVE LEDGER" else "PAPER LEDGER",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLiveSession) EmeraldGreen else SeafoamCyan,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-resets on Portfolio Reset & Live Activation • Reset: $resetTimeFormatted",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (onResetReportCard != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OceanBgInput)
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { onResetReportCard() }
                                    .padding(horizontal = 10.dp)
                                    .testTag("prometheus_report_card_reset_btn")
                            ) {
                                Text(
                                    text = "RESET",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    botMetrics.forEach { row ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgInput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (row.closedTrades > 0) {
                                            "Win Rate: ${"%.1f".format(java.util.Locale.US, row.winRatePct)}% (${row.closedTrades} closed • ${row.totalFills} fills)"
                                        } else {
                                            "Win Rate: 0.0% (0 closed • ${row.totalFills} fills)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (row.closedTrades > 0 && row.winRatePct >= 50f) EmeraldGreen else SlateTextSecondary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = FormatUtils.formatSignedCurrency(row.pnlUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = when {
                                            row.pnlUsd > 0.0 -> EmeraldGreen
                                            row.pnlUsd < 0.0 -> CoralRed
                                            else -> SeafoamCyan
                                        },
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (isLiveSession) "Live Realized P&L" else "Paper Realized P&L",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .padding(8.dp)
                    ) {
                        val maxAbs = (botMetrics.maxOfOrNull { kotlin.math.abs(it.pnlUsd) } ?: 10.0)
                            .coerceAtLeast(10.0)
                            .toFloat()
                        val barWidth = size.width / 7f
                        val baseY = size.height - 14f
                        val usableH = (baseY - 14f).coerceAtLeast(10f)

                        drawLine(
                            color = OceanBorderSubtle,
                            start = androidx.compose.ui.geometry.Offset(0f, baseY),
                            end = androidx.compose.ui.geometry.Offset(size.width, baseY),
                            strokeWidth = 2f
                        )

                        botMetrics.forEachIndexed { index, row ->
                            val left = index * (barWidth * 2f) + barWidth * 0.5f
                            val ratio = (kotlin.math.abs(row.pnlUsd).toFloat() / maxAbs).coerceIn(0f, 1f)
                            val barH = if (kotlin.math.abs(row.pnlUsd) > 0.001) {
                                (ratio * usableH).coerceAtLeast(8f)
                            } else {
                                4f
                            }
                            val top = baseY - barH

                            drawRect(
                                color = if (row.pnlUsd < 0.0) CoralRed else row.barColor,
                                topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                size = androidx.compose.ui.geometry.Size(barWidth, barH)
                            )
                        }
                    }
                }
            }
        }

        // Prometheus Automatic Disciplined Allocation Core (Slippage + Correlation + Promotion Gate)
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, IndigoPrimary.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                    .testTag("prometheus_disciplined_allocation_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = "Disciplined Allocation Core",
                                tint = EmeraldGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "DISCIPLINED ALLOCATION CORE",
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(EmeraldGreen.copy(alpha = 0.18f))
                                .border(1.dp, EmeraldGreen.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("prometheus_auto_allocation_badge")
                        ) {
                            Text(
                                text = "AUTO-ENFORCED • ${(liveDiscipline.overallMultiplier * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = liveDiscipline.tycoonVerdictHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val disciplineRows = listOf(
                        Triple(
                            "1. Macro Correlation Guard",
                            "${liveDiscipline.correlationRegimeLabel} • ${(liveDiscipline.avgCrossCorrelation * 100).roundToInt()}% cluster corr",
                            "${(liveDiscipline.correlationMultiplier * 100).roundToInt()}% SIZE" to
                                if (liveDiscipline.correlationMultiplier < 0.99) HoneyAmber else EmeraldGreen
                        ),
                        Triple(
                            "2. Slippage & Fill Scorecard",
                            if (liveDiscipline.measuredFillCount > 0) {
                                "Avg slip ${"%.1f".format(Locale.US, liveDiscipline.avgSlippageBps)} bps across ${liveDiscipline.measuredFillCount} fills" +
                                    if (liveDiscipline.penalizedSymbols.isNotEmpty()) " • Throttled: ${liveDiscipline.penalizedSymbols.joinToString(",")}" else ""
                            } else {
                                "Clean baseline — monitoring bid/ask & real fill quality"
                            },
                            "SCORE ${liveDiscipline.fillQualityScore}/100" to
                                if (liveDiscipline.fillQualityScore >= 85) EmeraldGreen else HoneyAmber
                        ),
                        Triple(
                            "3. Strategy Promotion Gate",
                            "Crypto ${liveDiscipline.cryptoStrategy.tier.label} (PF ${"%.2f".format(Locale.US, liveDiscipline.cryptoStrategy.profitFactor)}) • " +
                                "Stock ${liveDiscipline.stockStrategy.tier.label} (PF ${"%.2f".format(Locale.US, liveDiscipline.stockStrategy.profitFactor)})",
                            "${liveDiscipline.cryptoStrategy.tier.label}" to
                                when (liveDiscipline.cryptoStrategy.tier) {
                                    StrategyPromotionTier.CAPITAL_SHIELD -> CoralRed
                                    StrategyPromotionTier.PROVISIONAL -> HoneyAmber
                                    else -> SeafoamCyan
                                }
                        ),
                        Triple(
                            "4. Liquidity Cash Floor",
                            "${liveDiscipline.cashFloorReason} • Deployable \$${"%.0f".format(Locale.US, liveDiscipline.deployableCashAboveFloorUsd)} above \$${"%.0f".format(Locale.US, liveDiscipline.requiredCashBufferUsd)} reserve",
                            "${liveDiscipline.requiredCashBufferPct.roundToInt()}% FLOOR" to
                                when {
                                    liveDiscipline.activeEquityUsd > 0.0 && liveDiscipline.deployableCashAboveFloorUsd < 1.0 -> CoralRed
                                    liveDiscipline.requiredCashBufferPct >= 25.0 -> HoneyAmber
                                    liveDiscipline.requiredCashBufferPct >= 18.0 -> SeafoamCyan
                                    else -> EmeraldGreen
                                }
                        ),
                        Triple(
                            "5. Real-Money Probation Gate",
                            when {
                                !liveDiscipline.isLiveTradingActive ->
                                    "Armed for real-money toggle (25% order cap until 5 clean live fills <= 0.35% slip)"
                                liveDiscipline.inLiveProbation ->
                                    "${liveDiscipline.liveCleanFillCount}/${liveDiscipline.liveProbationRequiredFills} clean live fills • Auto-capped at \$${"%.0f".format(Locale.US, liveDiscipline.liveMaxOrderCapUsd)}/order"
                                else ->
                                    "Cleared (${liveDiscipline.liveCleanFillCount} verified clean live fills) • Full risk limits unlocked"
                            },
                            when {
                                !liveDiscipline.isLiveTradingActive -> "ARMED" to SeafoamCyan
                                liveDiscipline.inLiveProbation ->
                                    "PROB ${liveDiscipline.liveCleanFillCount}/${liveDiscipline.liveProbationRequiredFills}" to HoneyAmber
                                else -> "CLEARED" to EmeraldGreen
                            }
                        ),
                        Triple(
                            "6. Staged Profit-Taking Tranches",
                            if (liveDiscipline.stagedTrancheSymbols.isNotEmpty()) {
                                "50% trim harvested • Zero-risk runners on ${liveDiscipline.stagedTrancheSymbols.joinToString(", ")} (${liveDiscipline.stagedTranchesTakenCount} total)"
                            } else {
                                "50% automatic trim at +3.0%/+3.5% then tight break-even runner trailing stop (${liveDiscipline.stagedTranchesTakenCount} harvested)"
                            },
                            if (liveDiscipline.stagedTrancheSymbols.isNotEmpty()) {
                                "${liveDiscipline.stagedTrancheSymbols.size} RUNNERS" to EmeraldGreen
                            } else {
                                "AUTO 50%" to SeafoamCyan
                            }
                        ),
                        Triple(
                            "7. Sector & Concentration Cap",
                            if (liveDiscipline.cappedSectors.isNotEmpty()) {
                                "35% max/sector • At limit: ${liveDiscipline.cappedSectors.joinToString(", ")} (top ${"%.1f".format(Locale.US, liveDiscipline.topSectorExposurePct)}%)"
                            } else {
                                "Max 35% per sector • Top: ${liveDiscipline.topSectorName} (${"%.1f".format(Locale.US, liveDiscipline.topSectorExposurePct)}%)"
                            },
                            if (liveDiscipline.cappedSectors.isNotEmpty()) {
                                "${liveDiscipline.cappedSectors.size} CAPPED" to HoneyAmber
                            } else {
                                "${liveDiscipline.sectorCapPct.roundToInt()}% CLEAR" to EmeraldGreen
                            }
                        ),
                        Triple(
                            "8. Adaptive Volatility Trailing Stops",
                            when {
                                liveDiscipline.adaptiveTrailRatchetedCount > 0 || liveDiscipline.adaptiveTrailWidenedCount > 0 ->
                                    "Ratcheted: ${liveDiscipline.adaptiveTrailRatchetedCount} • Breakout buffered: ${liveDiscipline.adaptiveTrailWidenedCount}" +
                                        if (liveDiscipline.adaptiveTrailSymbols.isNotEmpty()) " (${liveDiscipline.adaptiveTrailSymbols.joinToString(", ")})" else ""
                                else ->
                                    "Auto-widens on high-beta breakouts near cost & tightens stops at +3%/+6%/+12% gains"
                            },
                            when {
                                liveDiscipline.adaptiveTrailRatchetedCount > 0 ->
                                    "${liveDiscipline.adaptiveTrailRatchetedCount} RATCHET" to EmeraldGreen
                                liveDiscipline.adaptiveTrailWidenedCount > 0 ->
                                    "${liveDiscipline.adaptiveTrailWidenedCount} BUFFERED" to HoneyAmber
                                else ->
                                    "ADAPTIVE" to SeafoamCyan
                            }
                        ),
                        Triple(
                            "9. Anti-Whipsaw Post-Loss Cooldown",
                            if (liveDiscipline.cooledDownSymbols.isNotEmpty()) {
                                "Pausing revenge re-entries on ${liveDiscipline.cooledDownSymbols.joinToString(", ")} (20m/45m post-loss lock)"
                            } else {
                                "Automatically pauses bot re-entries 20m after 1 losing exit or 45m after 2+ consecutive losses"
                            },
                            if (liveDiscipline.cooledDownSymbols.isNotEmpty()) {
                                "${liveDiscipline.cooledDownSymbols.size} COOLED" to HoneyAmber
                            } else {
                                "ARMED" to EmeraldGreen
                            }
                        ),
                        Triple(
                            "10. 5m + VWAP Institutional Gate",
                            when {
                                liveDiscipline.mtfVwapBlockedCount > 0 || liveDiscipline.mtfVwapAlignedCount > 0 ->
                                    "Confirmed: ${liveDiscipline.mtfVwapAlignedCount} aligned • Blocked ${liveDiscipline.mtfVwapBlockedCount} counter-trend below VWAP"
                                else ->
                                    "Requires 5-minute trend & 24h VWAP confirmation before deploying autonomous bot capital"
                            },
                            when {
                                liveDiscipline.mtfVwapBlockedCount > 0 ->
                                    "${liveDiscipline.mtfVwapBlockedCount} GATED" to HoneyAmber
                                liveDiscipline.mtfVwapAlignedCount > 0 ->
                                    "${liveDiscipline.mtfVwapAlignedCount} ALIGNED" to EmeraldGreen
                                else ->
                                    "MTF+VWAP" to SeafoamCyan
                            }
                        ),
                        run {
                            val stockSession = StockExecutionSessionRouter.resolveSessionRegime(
                                clockOverride = AlpacaBrokerClient.lastClockFlow.value
                            )
                            val alpacaReady = AlpacaBrokerClient.isCredentialsConfigured()
                            val krakenReady = KrakenExchangeClient.isCredentialsConfigured()
                            val pivotNote = if (liveDiscipline.isOvernightCryptoPivot) {
                                " • Rotating idle capital into 24/7 Kraken setups"
                            } else {
                                " • Dynamic EV competition across both venues"
                            }
                            val venueDesc = "Crypto: Kraken 24/7 (${if (krakenReady) "Keys OK" else "Paper"}) • " +
                                "Stocks: Alpaca (${if (alpacaReady) "Secrets Ready" else "Paper Ledger"}) • ${stockSession.displayTitle}$pivotNote"
                            val badgeColor = when (stockSession) {
                                StockSessionRegime.REGULAR_HOURS -> EmeraldGreen
                                StockSessionRegime.OPEN_BELL_AUCTION,
                                StockSessionRegime.CLOSE_BELL_AUCTION,
                                StockSessionRegime.PRE_MARKET,
                                StockSessionRegime.AFTER_HOURS -> HoneyAmber
                                StockSessionRegime.MARKET_CLOSED -> SeafoamCyan
                            }
                            Triple(
                                "11. Cross-Market & Market-Hours Switch",
                                venueDesc,
                                if (liveDiscipline.isOvernightCryptoPivot) "24/7 KRAKEN" to SeafoamCyan
                                else stockSession.shortBadge to badgeColor
                            )
                        },
                        run {
                            val alpacaRec by AlpacaBrokerClient.lastReconciliationFlow.collectAsState()
                            val alpacaReady = AlpacaBrokerClient.isCredentialsConfigured()
                            val recDesc = when {
                                alpacaRec != null ->
                                    "${alpacaRec!!.summary} (Synced ${alpacaRec!!.syncedAtLabel})"
                                alpacaReady ->
                                    "Dual-broker fill & position reconciliation armed across Alpaca /v2/orders & Kraken balances"
                                else ->
                                    "Kraken spot wallet sync active • Configure Alpaca Secrets in AI Studio for stock reconciliation"
                            }
                            val recBadge = when {
                                alpacaRec != null && alpacaRec!!.newlyFilledOrders.isNotEmpty() ->
                                    "${alpacaRec!!.newlyFilledOrders.size} SYNCED" to EmeraldGreen
                                alpacaRec != null ->
                                    "${alpacaRec!!.reconciledPositionsCount} POS OK" to EmeraldGreen
                                alpacaReady ->
                                    "SYNC ARMED" to SeafoamCyan
                                else ->
                                    "KRAKEN SYNC" to SeafoamCyan
                            }
                            Triple(
                                "12. Live Broker Fill Reconciliation",
                                recDesc,
                                recBadge
                            )
                        },
                        Triple(
                            "13. Pre-Earnings & FOMC Event Shield",
                            when {
                                liveDiscipline.fomcWindowActive && liveDiscipline.eventShieldedSymbols.isNotEmpty() ->
                                    "FOMC + Earnings Shield (${liveDiscipline.eventShieldedSymbols.joinToString(", ")}): 50% size & <=1.5% trail"
                                liveDiscipline.fomcWindowActive ->
                                    "FOMC Macro Shield active (${liveDiscipline.nextFomcLabel}): 0.50x autonomous size & tightened stops"
                                liveDiscipline.eventShieldedSymbols.isNotEmpty() ->
                                    "Earnings Shield active on ${liveDiscipline.eventShieldedSymbols.joinToString(", ")}: blocking 24h entries & tightening trails"
                                else ->
                                    "Next Macro Window: ${liveDiscipline.nextFomcLabel.ifBlank { "Scheduled FOMC" }} • Auto-cuts size 50% & tightens stops"
                            },
                            when {
                                liveDiscipline.fomcWindowActive || liveDiscipline.eventShieldedSymbols.isNotEmpty() ->
                                    "0.50x SHIELD" to HoneyAmber
                                else ->
                                    "MONITORING" to EmeraldGreen
                            }
                        ),
                        Triple(
                            "14. Pure Alpha Execution Edge",
                            "Zero tax/wash-sale throttling — bots route live on net alpha, bid/ask spread, and broker fees",
                            "PURE EDGE" to EmeraldGreen
                        ),
                        Triple(
                            "15. Kelly & Cross-Asset Vol Cap",
                            "${liveDiscipline.kellyFractionMode} (${"%.1f".format(Locale.US, liveDiscipline.portfolioKellyPct)}%) • " +
                                "Crypto Vol ${"%.1f".format(Locale.US, liveDiscipline.cryptoVolIndexPct)}% / Tech Vol ${"%.1f".format(Locale.US, liveDiscipline.highBetaTechVolIndexPct)}% • " +
                                "Max Pos ${liveDiscipline.maxPositionCapPctOfEquity.roundToInt()}% Equity",
                            when (liveDiscipline.crossAssetVolRegime) {
                                CrossAssetVolRegime.MACRO_SHOCK -> "SHOCK ${liveDiscipline.maxPositionCapPctOfEquity.roundToInt()}%" to CoralRed
                                CrossAssetVolRegime.ELEVATED -> "VOLCAP ${liveDiscipline.maxPositionCapPctOfEquity.roundToInt()}%" to HoneyAmber
                                CrossAssetVolRegime.CALM -> "KELLY ${(liveDiscipline.kellyMultiplier * 100).roundToInt()}%" to EmeraldGreen
                            }
                        ),
                        Triple(
                            "16. Broker Fee & Slippage Audit",
                            if (liveDiscipline.brokerAttributionAudit.totalAuditedFills > 0) {
                                "${liveDiscipline.brokerAttributionAudit.totalAuditedFills} fills • " +
                                    "Avg drag ${"%.1f".format(Locale.US, liveDiscipline.brokerAttributionAudit.avgTotalDragBps)} bps " +
                                    "(\$${"%.2f".format(Locale.US, liveDiscipline.brokerAttributionAudit.totalDragUsd)} fees+slip) • " +
                                    "Best: ${liveDiscipline.brokerAttributionAudit.bestExecutionBrokerLabel}"
                            } else {
                                "Auditing Kraken Crypto vs Alpaca Equities spread slippage + fee drag on every fill"
                            },
                            if (liveDiscipline.brokerAttributionAudit.penalizedPairs.isNotEmpty()) {
                                "${liveDiscipline.brokerAttributionAudit.penalizedPairs.size} LIMIT-ROUTED" to HoneyAmber
                            } else {
                                "${"%.1f".format(Locale.US, liveDiscipline.brokerAttributionAudit.avgTotalDragBps)} BPS" to EmeraldGreen
                            }
                        )
                    )

                    disciplineRows.forEach { (title, subtitle, tagPair) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgInput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tagPair.second.copy(alpha = 0.16f))
                                        .border(1.dp, tagPair.second.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = tagPair.first,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tagPair.second,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prometheus Self-Challenge & Composed Recalibration Card
        item {
            val sc = liveDiscipline.selfChallenge
            val postureColor = when (sc.recalibrationPosture) {
                "PRESSING EDGE" -> EmeraldGreen
                "CALM RECALIBRATION" -> HoneyAmber
                else -> SeafoamCyan
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, postureColor.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .testTag("prometheus_self_challenge_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ALPHA CHALLENGE & RECALIBRATION",
                                style = MaterialTheme.typography.titleSmall,
                                color = postureColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Self-competition benchmark • Unshaken institutional composure",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(postureColor.copy(alpha = 0.16f))
                                .border(1.dp, postureColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("prometheus_challenge_posture_badge")
                        ) {
                            Text(
                                text = sc.recalibrationPosture,
                                style = MaterialTheme.typography.labelSmall,
                                color = postureColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = sc.challengeHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "ALPHA SCORE",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${sc.alphaChallengeScore}/100",
                                style = MaterialTheme.typography.titleMedium,
                                color = postureColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Daily Target ${"%.0f".format(Locale.US, sc.beatYesterdayProgressPct)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "WIN / PF CHALLENGE",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%.1f".format(Locale.US, sc.winRatePct)}% -> ${"%.0f".format(Locale.US, sc.nextWinRateTargetPct)}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "PF ${"%.2f".format(Locale.US, sc.profitFactor)}x -> Goal ${"%.2f".format(Locale.US, sc.nextProfitFactorTarget)}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen
                            )
                        }
                    }

                    if (sc.confluenceBoostPct > 0.0 || sc.spreadTighteningActive) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Quality Upgrade Armed: +${sc.confluenceBoostPct.roundToInt()}% Confluence Threshold • Tighter Spread Filter",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Kelly Sizing, Cross-Asset Volatility Cap & Broker Execution Attribution Card
        item {
            val volColor = when (liveDiscipline.crossAssetVolRegime) {
                CrossAssetVolRegime.MACRO_SHOCK -> CoralRed
                CrossAssetVolRegime.ELEVATED -> HoneyAmber
                CrossAssetVolRegime.CALM -> EmeraldGreen
            }
            val audit = liveDiscipline.brokerAttributionAudit
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                    .testTag("prometheus_kelly_audit_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KELLY VOL-CAP & BROKER AUDIT",
                                style = MaterialTheme.typography.titleSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Automatic fractional Kelly scaling, cross-asset vol caps & Kraken/Alpaca drag audit",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(volColor.copy(alpha = 0.16f))
                                .border(1.dp, volColor.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("prometheus_vol_regime_badge")
                        ) {
                            Text(
                                text = liveDiscipline.crossAssetVolRegime.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = volColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = liveDiscipline.kellyFractionMode,
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%.1f".format(Locale.US, liveDiscipline.portfolioKellyPct)}% Kelly • ${(liveDiscipline.kellyMultiplier * 100).roundToInt()}x",
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Position Cap <= ${liveDiscipline.maxPositionCapPctOfEquity.roundToInt()}% Equity",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "CROSS-ASSET VOLATILITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%.1f".format(Locale.US, liveDiscipline.crossAssetVolPct)}% Blended",
                                style = MaterialTheme.typography.titleSmall,
                                color = volColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Crypto ${"%.1f".format(Locale.US, liveDiscipline.cryptoVolIndexPct)}% • Tech ${"%.1f".format(Locale.US, liveDiscipline.highBetaTechVolIndexPct)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = audit.auditHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )

                    if (audit.venueRows.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        audit.venueRows.forEach { venue ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OceanBgInput,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${venue.broker.displayLabel} (${venue.fillCount} fills • ${venue.liveFillCount} live)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Slip ${"%.1f".format(Locale.US, venue.avgSlippageBps)} bps + Fee ${"%.1f".format(Locale.US, venue.avgFeeBps)} bps • Cost \$${"%.2f".format(Locale.US, venue.totalDragUsd)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                    val dragColor = if (venue.totalExecutionDragBps <= 28.0) EmeraldGreen else HoneyAmber
                                    Text(
                                        text = "${"%.1f".format(Locale.US, venue.totalExecutionDragBps)} bps",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = dragColor,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    if (audit.penalizedPairs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        audit.penalizedPairs.take(3).forEach { pair ->
                            Text(
                                text = "• ${pair.symbol} (${pair.broker.displayLabel}): ${pair.penaltyReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // AI Assistant & Knowledge Bot Encyclopedia Drawer (Expandable Bubble)
        item {
            BubbleExpandableDrawer(
                title = "Vault & Bot Playbook Q&A",
                subtitle = "Tap to open Prometheus principles & sweep rules",
                accentColor = HoneyAmber,
                testTagName = "prometheus_playbook_drawer"
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .testTag("ai_assistant_knowledge_encyclopedia_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Help,
                                contentDescription = "AI Assistant & Knowledge Bot",
                                tint = HoneyAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "AI ASSISTANT & VAULT PLAYBOOK",
                                style = MaterialTheme.typography.titleSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val faqs = listOf(
                            "How does the automatic Vault profit sweep work?" to "Whenever a winning trade closes with realized profit, 35% of crypto gains and up to ${vaultPct.toInt()}% of equity gains automatically sweep into your Locked Gains Vault as non-tradable protected capital.",
                            "What is the role of Prometheus?" to "Prometheus serves as your master stock, ETF & crypto authority, gating trades and rotating capital across Kraken and Alpaca.",
                            "How do the AI bots operate?" to "The Crypto Bot and Deep Learning Agent report fills back to Prometheus so his mood and traits adapt cleanly within hard risk guardrails."
                        )

                        faqs.forEach { (q, a) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OceanBgInput,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(text = "Q: $q", style = MaterialTheme.typography.labelSmall, color = SeafoamCyan, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(text = a, style = MaterialTheme.typography.bodySmall, color = SnowTextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Visual Pulse Indicator Card for Subordinate Bot Insights
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = OceanBgCard.copy(alpha = 0.92f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = pulseAlpha), RoundedCornerShape(22.dp))
                    .testTag("animated_pulse_indicator_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(SeafoamCyan.copy(alpha = pulseAlpha))
                            .border(1.dp, SeafoamCyan, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE SUBORDINATE BOT TRANSMISSION",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Crypto Bot & Expert Baskets transmitting real-time intelligence to Prometheus Core...",
                            style = MaterialTheme.typography.bodySmall,
                            color = SnowTextPrimary
                        )
                    }
                }
            }
        }

        // Deep Research & Search Grounding Control Drawer
        item {
            BubbleExpandableDrawer(
                title = "Deep Research & Whale Intel",
                subtitle = researchProgressText,
                accentColor = IndigoPrimary,
                testTagName = "deep_research_drawer"
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, IndigoPrimary.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
                        .testTag("deep_research_grounding_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = "Deep Research",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "DEEP RESEARCH & WHALE INTELLIGENCE",
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = researchProgressText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                researchErrorMessage != null -> CoralRed
                                isDeepResearchRunning -> HoneyAmber
                                else -> EmeraldGreen
                            },
                            fontWeight = FontWeight.Bold
                        )

                        if (!researchErrorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CoralRed.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, CoralRed.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .testTag("deep_research_error_banner")
                            ) {
                                Text(
                                    text = "Gemini Error: $researchErrorMessage",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralRed,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = OceanBgInput,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "LATEST GEMINI 4 HYDROGEN RESEARCH FINDINGS:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (researchFindingsList.isEmpty()) {
                                    Text(
                                        text = "• Tap below to run live Gemini 4 Hydrogen catalyst, portfolio & risk intelligence on your current positions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextSecondary
                                    )
                                } else {
                                    for (finding in researchFindingsList) {
                                        Text(
                                            text = "• $finding",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SnowTextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        DeskActionButton(
                            label = if (isDeepResearchRunning) "SYNTHESIZING GEMINI RESEARCH..." else "RUN DEEP RESEARCH & WHALE SCAN",
                            bgColor = IndigoPrimary,
                            onClick = {
                                if (!isDeepResearchRunning) {
                                    onRunDeepResearch()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_deep_research_btn")
                        )
                    }
                }
            }
        }

        // Prometheus Tycoon Mood & Feelings Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = OceanBgCard.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
                    .testTag("prometheus_tycoon_status_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = "Prometheus Outlook",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "PROMETHEUS'S TYCOON OUTLOOK & POISE",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "💬 \"With our subordinate bot fleet transmitting live intelligence, whale flows mapped, and Vault standing at $${"%.2f".format(totalVault)}, we remain poised to strike high-conviction setups with zero emotion.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Subordinate Bots Reporting & Chat Drawers
        item {
            BubbleExpandableDrawer(
                title = "Subordinate Bot Fleet Reports",
                subtitle = "Crypto Bot • Deep Learning Agent • Autopilot dispatches",
                accentColor = HoneyAmber,
                testTagName = "subordinate_bots_drawer"
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                        .testTag("subordinate_bots_reporting_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = "Bot Fleet Reports",
                                tint = HoneyAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "SUBORDINATE BOT FLEET REPORTS TO PROMETHEUS",
                                style = MaterialTheme.typography.titleSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val latestCryptoDispatch = cryptoBotLogs.firstOrNull()
                            ?: "Reporting to Master Prometheus: Executing high-conviction scalps & macro long holds with strict risk controls."
                        val latestDlAgentDispatch = deepLearningAgentLogs.firstOrNull()
                            ?: "Reporting to Master Prometheus: Deep Learning equity & ETF neural inference standing by with aristocratic poise. Zero emotional entries permitted."

                        val fleetReports = listOf(
                            Triple("🪙 Crypto Bot", latestCryptoDispatch, EmeraldGreen),
                            Triple("🧠 Deep Learning Agent", latestDlAgentDispatch, HoneyAmber),
                            Triple("🤖 Auto-AI Autopilot", "Reporting to Master Prometheus: 16-feature neural psychology & 20 macro feeds synchronized. Zero emotional whipsaws allowed.", SeafoamCyan)
                        )

                        fleetReports.forEach { (botName, reportText, badgeColor) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = OceanBgInput,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = botName, style = MaterialTheme.typography.labelSmall, color = badgeColor, fontWeight = FontWeight.Bold)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(badgeColor.copy(alpha = 0.2f))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(text = "LIVE TELEMETRY", style = MaterialTheme.typography.labelSmall, color = badgeColor, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = reportText, style = MaterialTheme.typography.bodySmall, color = SnowTextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Text Chat with Prometheus Drawer
        item {
            BubbleExpandableDrawer(
                title = "Converse with Prometheus",
                subtitle = if (isChatStreaming) "Prometheus is replying via Gemini 4..." else "${chatMessages.size} desk messages • Powered by Built-In Gemini",
                accentColor = SeafoamCyan,
                testTagName = "prometheus_chat_drawer"
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, IndigoPrimary, RoundedCornerShape(22.dp))
                        .testTag("prometheus_chat_card")
                ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Chat with Prometheus",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "CONVERSE WITH PROMETHEUS (GEMINI DESK)",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgInput,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        LazyColumn(
                            state = chatListState,
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(chatMessages.size) { idx ->
                                val (speaker, text) = chatMessages[idx]
                                val isPrometheus = speaker == "Prometheus"
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = if (isPrometheus) Alignment.Start else Alignment.End
                                ) {
                                    Text(
                                        text = speaker,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isPrometheus) SeafoamCyan else HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isPrometheus) OceanBgCardAlt else IndigoPrimary.copy(alpha = 0.4f),
                                        modifier = Modifier.widthIn(max = 300.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SnowTextPrimary
                                            )
                                            val upper = text.uppercase()
                                            val hasProposal = isPrometheus && (upper.contains("PROPOSAL:") || upper.contains("BUY") || upper.contains("SELL"))
                                            if (hasProposal) {
                                                val words = text.split(Regex("\\s+"))
                                                val possibleSym = words.firstOrNull { it.length in 2..5 && it.all { ch -> ch.isUpperCase() || ch == '-' } } ?: "BTC"
                                                val actionType = if (upper.contains("SELL")) "SELL" else "BUY"
                                                val notionalUsd = 50.0

                                                Spacer(modifier = Modifier.height(2.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = EmeraldGreen.copy(alpha = 0.2f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .border(1.dp, EmeraldGreen, RoundedCornerShape(8.dp))
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column {
                                                            Text(
                                                                text = "PROMETHEUS $actionType TICKET",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = EmeraldGreen,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            Text(
                                                                text = "$possibleSym • \$${"%.0f".format(notionalUsd)} Notional",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = SnowTextPrimary
                                                            )
                                                        }
                                                        DeskActionButton(
                                                            label = "EXECUTE",
                                                            bgColor = EmeraldGreen,
                                                            textColor = Color(0xFF04141C),
                                                            onClick = {
                                                                onExecuteProposal(possibleSym, actionType, notionalUsd)
                                                            },
                                                            modifier = Modifier.testTag("prometheus_execute_proposal_btn")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!chatErrorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CoralRed.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CoralRed.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .testTag("prometheus_chat_error_banner")
                        ) {
                            Text(
                                text = "Gemini Chat Error: $chatErrorMessage",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralRed,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val prompts = listOf(
                            "Market outlook?",
                            "Top holdings check",
                            "Vault & profit split"
                        )
                        prompts.forEach { prompt ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isChatStreaming) {
                                        onSendChatMessage(prompt)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChatStreaming) SlateTextSecondary else SeafoamCyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = userQuestionInput,
                            onValueChange = { userQuestionInput = it },
                            label = { Text("Ask Prometheus...", color = SlateTextSecondary) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SeafoamCyan,
                                unfocusedBorderColor = OceanBorderSubtle,
                                focusedTextColor = SnowTextPrimary,
                                unfocusedTextColor = SnowTextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prometheus_chat_input")
                        )
                        DeskActionButton(
                            label = if (isChatStreaming) "..." else "SEND",
                            bgColor = if (isChatStreaming) OceanBgCardAlt else SeafoamCyan,
                            textColor = if (isChatStreaming) SlateTextSecondary else Color(0xFF04141C),
                            onClick = {
                                val q = userQuestionInput.trim()
                                if (q.isNotBlank() && !isChatStreaming) {
                                    userQuestionInput = ""
                                    onSendChatMessage(q)
                                }
                            },
                            modifier = Modifier
                                .width(90.dp)
                                .testTag("prometheus_chat_send_btn")
                        )
                    }
                }
            }
            }
        }

        // Action Triggers
        item {
            DeskActionButton(
                label = "RUN COMMAND CYCLE",
                bgColor = IndigoPrimary,
                onClick = onRunAiCycle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prometheus_hub_run_ai_btn")
            )
        }
    }
    }
}
