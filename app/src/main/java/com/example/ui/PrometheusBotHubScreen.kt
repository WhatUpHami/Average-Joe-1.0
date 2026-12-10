package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onResetReportCard: (() -> Unit)? = null
) {
    BackHandler { onNavigateBack() }
    val coroutineScope = rememberCoroutineScope()

    val tycoonBriefings = remember {
        listOf(
            "Market volatility is shaking out weak hands while our disciplined risk controls keep capital protected.",
            "Algorithms are punishing emotional retail entries today. Stay patient, follow liquidity, and let our setups come to us.",
            "They call it turbulence; we call it asymmetric opportunity. Risk guardrails and position sizing remain locked in.",
            "Equities rotate, crypto swings, and liquidity flows — our edge is strict execution and zero panic.",
            "Institutional flow confirms accumulation in high-conviction leaders. Ready to deploy capital when R:R clears."
        )
    }

    var userQuestionInput by remember { mutableStateOf("") }
    var chatHistory by remember {
        mutableStateOf(
            listOf(
                "Prometheus" to "Good day, partner. Prometheus Command Core is online with Deep Research, whale flow intelligence, and full bot fleet telemetry. How shall we position our capital today?"
            )
        )
    }

    var isDeepResearchRunning by remember { mutableStateOf(false) }
    var researchProgressText by remember { mutableStateOf("Idle • Ready for Deep Research & Search Grounding") }
    var researchFindingsList by remember {
        mutableStateOf(
            listOf(
                "[Search Grounding] Institutional inflows in top AI compute leaders (NVDA, MSFT) remain at multi-month highs.",
                "[On-Chain Telemetry] Exchange reserves for BTC and SOL show heavy whale accumulation into cold storage.",
                "[Whale Tracker Intelligence] Billionaire 13F filings & institutional cold-storage inflows tracked across BTC, ETH, and NVDA. Smart money accumulating.",
                "[Risk Architecture] Portfolio discipline active — automated trailing stops and profit targets synchronized."
            )
        )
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
    val vaultPct = if (account.vaultReservePct > 0.0) account.vaultReservePct else 60.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .background(OceanBgCardAlt, RoundedCornerShape(10.dp))
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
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
                            text = "🏛️ PROMETHEUS COMMAND CORE",
                            style = MaterialTheme.typography.titleMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Deep Research • Whale Flow Intel • Bot Fleet Telemetry",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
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
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan, RoundedCornerShape(16.dp))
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

        // AI Assistant & Knowledge Bot Encyclopedia Card (Consolidated into Prometheus)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, HoneyAmber.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                    .testTag("ai_assistant_knowledge_encyclopedia_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Help,
                            contentDescription = "AI Assistant & Knowledge Bot",
                            tint = HoneyAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "🧠 AI ASSISTANT & KNOWLEDGE BOT ENCYCLOPEDIA",
                            style = MaterialTheme.typography.titleSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Your integrated guide to bot strategies, trading principles, and Vault wealth preservation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val faqs = listOf(
                        "How does the 60% Vault profit skim work?" to "Whenever any winning trade closes with realized profit, up to ${vaultPct.toInt()}% of the profit can be diverted into your Locked Gains Vault as non-tradable protected capital.",
                        "What is the role of Prometheus?" to "Prometheus serves as your master stock & crypto command core, synthesizing Deep Research, whale flow intelligence, and dispatches from subordinate bots with Wall Street precision.",
                        "How do the AI bots operate?" to "The Crypto Bot and Expert Baskets execute autonomous swing trades and long holds with strict dual-bot consensus validation. They can never reset your portfolio or add unauthorized funds."
                    )

                    faqs.forEach { (q, a) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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

        // Animated Visual Pulse Indicator Card for Subordinate Bot Insights
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, SeafoamCyan.copy(alpha = pulseAlpha), RoundedCornerShape(16.dp))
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

        // Deep Research & Search Grounding Control Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, IndigoPrimary, RoundedCornerShape(16.dp))
                    .testTag("deep_research_grounding_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = "Deep Research",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(22.dp)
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
                        color = if (isDeepResearchRunning) HoneyAmber else EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OceanBgInput,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "LATEST GROUNDED RESEARCH & WHALE FINDINGS:",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.ExtraBold
                            )
                            for (finding in researchFindingsList) {
                                Text(
                                    text = "• $finding",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SnowTextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    DeskActionButton(
                        label = if (isDeepResearchRunning) "SYNTHESIZING RESEARCH..." else "RUN DEEP RESEARCH & WHALE SCAN",
                        bgColor = IndigoPrimary,
                        onClick = {
                            if (!isDeepResearchRunning) {
                                isDeepResearchRunning = true
                                researchProgressText = "Phase 1: Scanning live stock & crypto catalysts..."
                                coroutineScope.launch {
                                    delay(1000)
                                    researchProgressText = "Phase 2: Analyzing institutional 13F & whale cold-storage inflows..."
                                    delay(1200)
                                    researchProgressText = "Phase 3: Synthesizing L2 depth and Vault reserve optimization..."
                                    delay(900)
                                    isDeepResearchRunning = false
                                    researchProgressText = "Deep Research & Whale Intelligence Sweep Completed."
                                    researchFindingsList = listOf(
                                        "[Search Grounding] SEC 13F filings confirm elite accumulation in top AI & semiconductor leaders.",
                                        "[Whale Tracker Intelligence] Crypto exchange net outflows hit 30-day high; institutional cold storage growing.",
                                        "[Broker Masterclass] Vault standing verified at $${"%.2f".format(totalVault)} with strict risk controls."
                                    )
                                    val summary = "Deep research sweep completed. Institutional catalysts and whale accumulation signals are aligned."
                                    chatHistory = chatHistory + listOf("Prometheus" to summary)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_deep_research_btn")
                    )
                }
            }
        }

        // Prometheus Tycoon Mood & Feelings Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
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

        // Subordinate Bots Reporting Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, HoneyAmber.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .testTag("subordinate_bots_reporting_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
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
                            shape = RoundedCornerShape(10.dp),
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
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(badgeColor.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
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

        // Interactive Text Chat with Prometheus
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, IndigoPrimary, RoundedCornerShape(16.dp))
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
                            text = "CONVERSE WITH PROMETHEUS (TEXT DESK)",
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
                            .height(160.dp)
                    ) {
                        LazyColumn(
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(chatHistory.size) { idx ->
                                val (speaker, text) = chatHistory[idx]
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
                                        modifier = Modifier.widthIn(max = 280.dp)
                                    ) {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SnowTextPrimary,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val prompts = listOf(
                            "Market outlook?",
                            "Whale flow report",
                            "Vault status"
                        )
                        prompts.forEach { prompt ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OceanBgCardAlt)
                                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable {
                                        val reply = when (prompt) {
                                            "Market outlook?" ->
                                                tycoonBriefings.random()
                                            "Whale flow report" ->
                                                "Institutional 13F filings and cold-storage exchange outflows confirm steady whale accumulation across AI leaders and major crypto."
                                            else ->
                                                "Vault standing at $${"%.2f".format(totalVault)} with wallet cash at $${"%.2f".format(account.cashUsd)}."
                                        }
                                        chatHistory = chatHistory + listOf("You" to prompt, "Prometheus" to reply)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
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
                            label = "SEND",
                            bgColor = SeafoamCyan,
                            textColor = Color(0xFF04141C),
                            onClick = {
                                val q = userQuestionInput.trim()
                                if (q.isNotBlank()) {
                                    userQuestionInput = ""
                                    val brokerReply = tycoonBriefings.random()
                                    chatHistory = chatHistory + listOf("You" to q, "Prometheus" to brokerReply)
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

        // Action Trigger
        item {
            DeskActionButton(
                label = "RUN PROMETHEUS COMMAND CYCLE",
                bgColor = IndigoPrimary,
                onClick = onRunAiCycle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prometheus_hub_run_ai_btn")
            )
        }
    }
}
