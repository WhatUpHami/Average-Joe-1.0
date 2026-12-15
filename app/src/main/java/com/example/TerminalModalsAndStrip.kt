package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiTradingAssistantKnowledgeBase
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.SyncDiagnostics
import com.example.ui.CompactDeskInput
import com.example.ui.DeskActionButton
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiAppHelpModal(
    onDismiss: () -> Unit,
    onRunFullAiScan: () -> Unit
) {
    var selectedQuestion by remember { mutableStateOf("What is a stop loss?") }
    var currentAnswer by remember(selectedQuestion) {
        mutableStateOf(AiTradingAssistantKnowledgeBase.answerQuestion(selectedQuestion))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = "All-In-One AI Assistant",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "AI Assistant & App Knowledge Base",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "WHAT THE AI BOTS DO:",
                    style = MaterialTheme.typography.labelLarge,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• Crypto Bot (Dual Long Holds & Quick Sells): Autonomous scalping, swing trading, and long-hold crypto execution reporting directly to Master Prometheus.\n• Deep Learning Agent: Autonomous equities & ETF neural strategist with institutional Wall Street discipline reporting live telemetry to Master Prometheus.\n• 24/7 Auto-AI & Prometheus Core: 16-feature Deep Learning behavior analysis (12 widened human psychology parameters) + 20 external intelligence resources, dual-bot consensus validation, and automated portfolio cycles. AI bots can never reset your portfolio or add money to your account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "APP TRADING Q&A (TAP TO LEARN):",
                    style = MaterialTheme.typography.labelLarge,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AiTradingAssistantKnowledgeBase.POPULAR_QUESTIONS.forEach { qText ->
                        val isSel = selectedQuestion == qText
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) SeafoamCyan else OceanBgCardAlt)
                                .border(1.dp, if (isSel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedQuestion = qText
                                    currentAnswer = AiTradingAssistantKnowledgeBase.answerQuestion(qText)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = qText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) Color(0xFF04141C) else SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = currentAnswer.question,
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "⚡ ${currentAnswer.shortAnswer}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentAnswer.detailedExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "💡 Takeaway: ${currentAnswer.keyTakeaway}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = "RUN AI SCAN NOW",
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = onRunFullAiScan,
                modifier = Modifier.testTag("ai_help_run_scan_button")
            )
        },
        dismissButton = {
            DeskActionButton(
                label = "GOT IT",
                bgColor = IndigoPrimary,
                onClick = onDismiss,
                modifier = Modifier.testTag("ai_help_close_button")
            )
        }
    )
}

private data class HamburgerMenuEntry(
    val sectionKey: String,
    val label: String,
    val subtitle: String,
    val keywords: String,
    val bgColor: Color,
    val textColor: Color,
    val testTagId: String,
    val isIndentedUnderAiControl: Boolean = false
)

@Composable
internal fun SideNavigationMenuDialog(
    quotesMap: Map<String, MarketQuoteSummary>,
    onDismiss: () -> Unit,
    onSelectSection: (String) -> Unit,
    onQuickBuySymbol: (String) -> Unit,
    onOpenSymbolChart: (String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var aiControlExpanded by rememberSaveable { mutableStateOf(true) }

    val allMenuEntries = remember {
        listOf(
            HamburgerMenuEntry(
                sectionKey = "PROMETHEUS_BOT",
                label = "🏛️ PROMETHEUS BOT (Elite Stock & Crypto Investor)",
                subtitle = "Ray Dalio, Buffett & Crypto Whale Wisdom • Elite Multi-Asset Tycoon Core",
                keywords = "prometheus bot elite investor stock crypto dalio buffett tycoon",
                bgColor = IndigoPrimary,
                textColor = SeafoamCyan,
                testTagId = "side_menu_prometheus_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "VAULT",
                label = "🔒 LOCKED GAINS VAULT (Protected Reserves)",
                subtitle = "Non-Tradable Safe Harbor • 35% Crypto Sweep & Skim",
                keywords = "vault savings locked gains 35 60 skim reserve protect profit",
                bgColor = OceanBgCardAlt,
                textColor = EmeraldGreen,
                testTagId = "side_menu_vault"
            ),
            HamburgerMenuEntry(
                sectionKey = "PORTFOLIO_AI",
                label = "🤖 ALL AI CONTROL",
                subtitle = "24/7 Autopilot, Prometheus Behavior & Portfolio Hub",
                keywords = "ai control autopilot prometheus full control neural",
                bgColor = IndigoPrimary,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_ai_control"
            ),
            HamburgerMenuEntry(
                sectionKey = "CURRENT_PORTFOLIO",
                label = "↳ 📊 PORTFOLIO (Wallet Control & Reset Portfolio)",
                subtitle = "Only UI for Wallet Control, Starting Balance & Fresh Start Reset",
                keywords = "portfolio wallet control reset fresh start cash balance money",
                bgColor = OceanBgCardAlt,
                textColor = EmeraldGreen,
                testTagId = "side_menu_portfolio",
                isIndentedUnderAiControl = true
            ),
            HamburgerMenuEntry(
                sectionKey = "AI_BOT_WATCHLIST",
                label = "👁️ PROMETHEUS & AI BOT WATCHLIST",
                subtitle = "Mainstream AI Discovery Table • High-Upside Stocks & Crypto (30s Updates)",
                keywords = "prometheus ai bot watchlist table discovery fractional upside candidates",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_ai_bot_watchlist"
            ),
            HamburgerMenuEntry(
                sectionKey = "SCREENER",
                label = "🔍 MARKET SCREENER & AUTO-INVEST",
                subtitle = "Momentum Screener, Top 10 AI Scan & Dual-Bot Auto-Invest",
                keywords = "screener market scan top 10 momentum auto invest buy",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_screener"
            ),
            HamburgerMenuEntry(
                sectionKey = "ALERTS_NEWS",
                label = "📰 ALERTS & NEWS",
                subtitle = "Price/RSI Alerts & 20-Source Real-Time Market News Feed",
                keywords = "alerts news headlines price rsi notifications",
                bgColor = OceanBgCardAlt,
                textColor = HoneyAmber,
                testTagId = "side_menu_alerts_news"
            ),
            HamburgerMenuEntry(
                sectionKey = "CRYPTO_BOT",
                label = "🪙 CRYPTO BOT (Long Holds & Quick Sells)",
                subtitle = "Dual Long-Hold & Quick-Sell Kraken Autonomous Crypto Engine",
                keywords = "crypto bot long hold quick sell scalp swing kraken bitcoin",
                bgColor = OceanBgCardAlt,
                textColor = SeafoamCyan,
                testTagId = "side_menu_crypto_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "EXPERTS_BOT",
                label = "🧠 DEEP LEARNING AGENT",
                subtitle = "Autonomous Equities & ETF Neural Agent Reporting to Prometheus",
                keywords = "deep learning agent dl bot stocks etf prometheus neural",
                bgColor = OceanBgCardAlt,
                textColor = HoneyAmber,
                testTagId = "side_menu_expert_bot"
            ),
            HamburgerMenuEntry(
                sectionKey = "WATCHLIST",
                label = "⭐ WATCHLIST",
                subtitle = "Live 1-Minute Watchlist with One-Tap Buy Popup",
                keywords = "watchlist favorites tracked stocks crypto",
                bgColor = OceanBgCardAlt,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_watchlist"
            ),
            HamburgerMenuEntry(
                sectionKey = "TRADE_DESK",
                label = "⚡ TRADING DESK",
                subtitle = "Main Order Execution, Trailing Stops & Prometheus Neural Card",
                keywords = "trade desk buy sell limit trailing stop",
                bgColor = OceanBgCardAlt,
                textColor = SnowTextPrimary,
                testTagId = "side_menu_trade_desk"
            ),
            HamburgerMenuEntry(
                sectionKey = "SYSTEM_SETTINGS",
                label = "⚙️ SYSTEM & API KEYS",
                subtitle = "Kraken Live Keys, FX Currency Converter & Risk Guardrails",
                keywords = "system settings api keys kraken risk security",
                bgColor = OceanBgCardAlt,
                textColor = SlateTextSecondary,
                testTagId = "side_menu_system"
            )
        )
    }

    val cleanQuery = searchQuery.trim()
    val filteredEntries = remember(cleanQuery, aiControlExpanded) {
        if (cleanQuery.isBlank()) {
            allMenuEntries.filter { !it.isIndentedUnderAiControl || aiControlExpanded }
        } else {
            allMenuEntries.filter { entry ->
                entry.label.contains(cleanQuery, ignoreCase = true) ||
                    entry.subtitle.contains(cleanQuery, ignoreCase = true) ||
                    entry.keywords.contains(cleanQuery, ignoreCase = true)
            }
        }
    }

    val matchingAssets = remember(cleanQuery) {
        if (cleanQuery.isBlank()) {
            emptyList()
        } else {
            MarketCatalog.ALL_ASSETS.filter { asset ->
                asset.symbol.contains(cleanQuery, ignoreCase = true) ||
                    asset.name.contains(cleanQuery, ignoreCase = true) ||
                    asset.category.contains(cleanQuery, ignoreCase = true)
            }.take(5)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OceanBgCard,
        titleContentColor = SnowTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Navigation Menu",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Hamburger Menu & Search",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactDeskInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search features, wallet reset, screener, news, or tickers...",
                    isNumber = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hamburger_search_input")
                )

                if (matchingAssets.isNotEmpty()) {
                    Text(
                        text = "MATCHING STOCKS & CRYPTO:",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    matchingAssets.forEach { asset ->
                        val quote = quotesMap[asset.symbol]
                        val hasLive = SyncDiagnostics.isProviderQuote(quote)
                        val pxLabel = if (hasLive) {
                            FormatUtils.formatPriceUsd(quote!!.priceUsd)
                        } else {
                            "NO LIVE QUOTE"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OceanBgCardAlt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${asset.symbol} • ${asset.name}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${asset.category} • $pxLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasLive) SeafoamCyan else HoneyAmber
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DeskActionButton(
                                        label = "BUY",
                                        bgColor = EmeraldGreen,
                                        textColor = Color(0xFF04141C),
                                        onClick = { onQuickBuySymbol(asset.symbol) },
                                        modifier = Modifier.testTag("hamburger_buy_${asset.symbol}")
                                    )
                                    DeskActionButton(
                                        label = "CHART",
                                        bgColor = IndigoPrimary,
                                        onClick = { onOpenSymbolChart(asset.symbol) },
                                        modifier = Modifier.testTag("hamburger_chart_${asset.symbol}")
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }

                Text(
                    text = "APP SECTIONS (Portfolio under AI Control is the only Wallet/Reset UI):",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )

                filteredEntries.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (entry.isIndentedUnderAiControl) 14.dp else 0.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(entry.bgColor)
                            .border(
                                width = if (entry.isIndentedUnderAiControl) 1.5.dp else 1.dp,
                                color = if (entry.isIndentedUnderAiControl) EmeraldGreen else OceanBorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (entry.sectionKey == "PORTFOLIO_AI") {
                                    aiControlExpanded = true
                                }
                                onSelectSection(entry.sectionKey)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag(entry.testTagId)
                    ) {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = entry.textColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = entry.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.bgColor == IndigoPrimary) SnowTextPrimary.copy(alpha = 0.85f) else SlateTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            DeskActionButton(
                label = "CLOSE",
                bgColor = IndigoPrimary,
                onClick = onDismiss,
                modifier = Modifier.testTag("side_menu_close_button")
            )
        },
        dismissButton = {}
    )
}

@Composable
fun WebullMarketTickerStrip(
    quotesMap: Map<String, MarketQuoteSummary>,
    onOpenStockDetail: (String) -> Unit
) {
    val benchmarks = listOf(
        Pair("SPY", "S&P 500"),
        Pair("QQQ", "NASDAQ"),
        Pair("IWM", "Russell 2K"),
        Pair("BTC", "Bitcoin"),
        Pair("ETH", "Ethereum"),
        Pair("NVDA", "NVIDIA")
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((sym, name) in benchmarks) {
            val q = quotesMap[sym]
            val hasLive = SyncDiagnostics.isProviderQuote(q)
            val chg = q?.change24hPct ?: 0.0
            val isPos = chg >= 0.0
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onOpenStockDetail(sym) }
                    .testTag("ticker_strip_$sym")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (sym == "BTC" || sym == "ETH") "$sym/USD" else sym,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SnowTextPrimary
                        )
                        Text(
                            text = name,
                            fontSize = 9.sp,
                            color = SlateTextSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (hasLive) FormatUtils.formatPriceUsd(q!!.priceUsd) else "NO LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasLive) SnowTextPrimary else HoneyAmber
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        !hasLive -> HoneyAmber.copy(alpha = 0.28f)
                                        isPos -> EmeraldGreen
                                        else -> CoralRed
                                    }
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (hasLive) "${if (isPos) "+" else ""}${"%.2f".format(chg)}%" else "SIM/UNPRICED",
                                fontSize = 9.sp,
                                color = when {
                                    !hasLive -> HoneyAmber
                                    isPos -> Color(0xFF04141C)
                                    else -> Color.White
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
