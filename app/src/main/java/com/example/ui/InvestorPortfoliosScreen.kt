package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BotAggressionLevel
import com.example.data.DividendCalculatorEngine
import com.example.data.ExpertBotMode
import com.example.data.ExpertBotPreset
import com.example.data.EquityPoint
import com.example.data.ExpertBotPresetCatalog
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.GrowthTimeframeCategory
import com.example.data.InvestorPortfolioProfile
import com.example.data.InvestorPortfoliosCatalog
import com.example.data.LiveBotPnlSummary
import com.example.data.LivePnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary

private enum class ExpertsSubTab(val label: String) {
    DL_AGENT("DL AGENT"),
    PNL_SUMMARY("AGENT P&L"),
    GURU_BASKETS("STRATEGIES")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestorPortfoliosScreen(
    activeInvestorId: String,
    profitBotEnabled: Boolean,
    profitBotUnconstrained: Boolean,
    profitBotReport: ProfitBotReport?,
    profitBotLogs: List<String>,
    quotesMap: Map<String, MarketQuoteSummary>,
    pnlSummary: LivePnlSummary,
    expertBotPnlSummary: LiveBotPnlSummary,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint> = emptyList(),
    totalEquityUsd: Double = 0.0,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    availableCashUsd: Double,
    onSelectInvestor: (String) -> Unit,
    onToggleProfitBot: () -> Unit,
    onToggleUnconstrained: () -> Unit,
    onClonePortfolio: (investorId: String, budgetUsd: Double) -> Unit,
    onRunProfitBotNow: (investorId: String) -> Unit,
    onRefreshLivePull: () -> Unit,
    onOpenStockDetail: (String) -> Unit,
    profitBotAggression: BotAggressionLevel = BotAggressionLevel.BALANCED,
    profitBotMode: ExpertBotMode = ExpertBotMode.ALPHA_ROTATOR,
    onSelectProfitAggression: (BotAggressionLevel) -> Unit = {},
    onSelectProfitMode: (ExpertBotMode) -> Unit = {},
    onApplyExpertPreset: (ExpertBotPreset) -> Unit = {},
    expertGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.SECULAR_AI_GROWTH,
    onSelectExpertGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
    positions: List<PortfolioPosition> = emptyList()
) {
    var activeSubTab by remember { mutableStateOf(ExpertsSubTab.DL_AGENT) }
    var cloneBudgetText by remember { mutableStateOf("250") }
    var pnlTradeFilter by remember { mutableStateOf("ALL") }
    var showFullDeskPnl by remember { mutableStateOf(false) }
    var selectedPnlInterval by remember { mutableStateOf(PnlViewInterval.LIVE) }

    val activeProfile = remember(activeInvestorId) {
        InvestorPortfoliosCatalog.findProfile(activeInvestorId)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("investor_portfolios_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dedicated 3-Section Switcher: PROFIT BOT | GAINS & LOSSES | GURU BASKETS
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(OceanBgCard)
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (tab in ExpertsSubTab.entries) {
                    val selected = activeSubTab == tab
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) IndigoPrimary else OceanBgCard)
                            .clickable { activeSubTab = tab }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("experts_subtab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) SeafoamCyan else SlateTextSecondary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        when (activeSubTab) {
            ExpertsSubTab.DL_AGENT -> {
                // Dedicated Deep Learning Agent Desk Reporting to Master Prometheus
                item {
                    val dlPersonalityQuote = remember(activeProfile.id, profitBotAggression, profitBotMode) {
                        when (profitBotAggression) {
                            BotAggressionLevel.CONSERVATIVE ->
                                "Reporting to Master Prometheus: Patience compounds dynasties. Protecting principal first and accumulating institutional quality under ${activeProfile.investorName} discipline."
                            BotAggressionLevel.BALANCED ->
                                "Reporting to Master Prometheus: Emotional retail chases noise while our neural layers quietly harvest asymmetric ${profitBotMode.label.lowercase()} alpha."
                            BotAggressionLevel.AGGRESSIVE ->
                                "Reporting to Master Prometheus: Institutional order flow is tilting decisively. Concentrating capital into our highest-conviction equity & ETF leaders with tight trailing stops."
                            BotAggressionLevel.TURBO_MAX ->
                                "Reporting to Master Prometheus: Maximum conviction engaged. Rotating laggards out ruthlessly and riding peak neural momentum with strict downside guardrails."
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.5.dp,
                                color = if (profitBotEnabled) EmeraldGreen else SeafoamCyan.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .testTag("profit_first_bot_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = "Deep Learning Agent",
                                        tint = if (profitBotEnabled) EmeraldGreen else HoneyAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = "DEEP LEARNING AGENT",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (profitBotEnabled) EmeraldGreen else SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Model Lens: ${activeProfile.investorName} • Net P&L ${FormatUtils.formatSignedCurrency(pnlSummary.profitBotNetPnlUsd, displayCurrency, fxRates)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary
                                        )
                                    }
                                }

                                Switch(
                                    checked = profitBotEnabled,
                                    onCheckedChange = { onToggleProfitBot() },
                                    modifier = Modifier.testTag("profit_bot_master_switch")
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Prometheus Command Link & Wall Street Personality Dispatch Banner
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OceanBgInput)
                                    .border(1.dp, SeafoamCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("dl_agent_prometheus_dispatch_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "🏛️ REPORTING TO MASTER PROMETHEUS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (profitBotEnabled) EmeraldGreen.copy(alpha = 0.2f) else HoneyAmber.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (profitBotEnabled) "FLEET LINKED" else "STANDBY",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (profitBotEnabled) EmeraldGreen else HoneyAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "💬 \"$dlPersonalityQuote\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SnowTextPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Ex-Dividend Cutoff Radar for Deep Learning Agent
                            val dlExDivAlerts = remember(positions, quotesMap) {
                                DividendCalculatorEngine.upcomingMarketExDividendAlerts(
                                    positions = positions,
                                    quotesMap = quotesMap,
                                    limit = 6
                                )
                            }
                            DeepLearningAgentExDivStrip(
                                alerts = dlExDivAlerts,
                                onOpenStockDetail = onOpenStockDetail
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Deep Learning Agent Ready-Made Personality Profiles
                            Text("DL AGENT PERSONALITY PROFILES (1-TAP PRESETS)", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (preset in ExpertBotPresetCatalog.PRESETS) {
                                    val activePreset = activeInvestorId.equals(preset.investorId, ignoreCase = true) &&
                                        profitBotAggression == preset.aggression &&
                                        profitBotMode == preset.botMode
                                    val pColor = when (preset.aggression) {
                                        BotAggressionLevel.CONSERVATIVE -> EmeraldGreen
                                        BotAggressionLevel.BALANCED -> SeafoamCyan
                                        BotAggressionLevel.AGGRESSIVE -> HoneyAmber
                                        BotAggressionLevel.TURBO_MAX -> CoralRed
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (activePreset) pColor.copy(alpha = 0.2f) else OceanBgInput)
                                            .border(
                                                1.dp,
                                                if (activePreset) pColor else OceanBorderSubtle,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { onApplyExpertPreset(preset) }
                                            .padding(horizontal = 9.dp, vertical = 6.dp)
                                            .testTag("expert_preset_${preset.id}")
                                    ) {
                                        Column {
                                            Text(
                                                text = "${preset.name} [${preset.aggression.badgeTag}]",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = pColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = preset.botMode.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Deep Learning Agent Aggression Level
                            Text(
                                text = "DL AGENT AGGRESSION (${profitBotAggression.label} • ${(profitBotAggression.capitalDeployPct * 100).toInt()}% deploy)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                for (lvl in BotAggressionLevel.entries) {
                                    val selected = profitBotAggression == lvl
                                    val lvlColor = when (lvl) {
                                        BotAggressionLevel.CONSERVATIVE -> EmeraldGreen
                                        BotAggressionLevel.BALANCED -> SeafoamCyan
                                        BotAggressionLevel.AGGRESSIVE -> HoneyAmber
                                        BotAggressionLevel.TURBO_MAX -> CoralRed
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) lvlColor.copy(alpha = 0.25f) else OceanBgCardAlt)
                                            .border(
                                                1.dp,
                                                if (selected) lvlColor else OceanBorderSubtle,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onSelectProfitAggression(lvl) }
                                            .padding(vertical = 7.dp, horizontal = 3.dp)
                                            .testTag("expert_aggression_${lvl.id.lowercase()}")
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = lvl.badgeTag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) lvlColor else SnowTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${(lvl.capitalDeployPct * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Deep Learning Agent Tactical Mode
                            Text("DL AGENT TACTICAL MODE", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (mode in ExpertBotMode.entries) {
                                    val selected = profitBotMode == mode
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                            .border(
                                                1.dp,
                                                if (selected) SeafoamCyan else OceanBorderSubtle,
                                                RoundedCornerShape(7.dp)
                                            )
                                            .clickable { onSelectProfitMode(mode) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .testTag("expert_mode_${mode.id.lowercase()}")
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) SeafoamCyan else SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = profitBotMode.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Short-Term vs Long-Term Growth Horizon Selector
                            Text(
                                text = "GROWTH TIMEFRAME (${expertGrowthHorizon.category.label} • ${expertGrowthHorizon.label})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (expertGrowthHorizon.category == GrowthTimeframeCategory.SHORT_TERM) EmeraldGreen else HoneyAmber
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (opt in GrowthHorizonOption.entries) {
                                    val selected = expertGrowthHorizon == opt
                                    val hColor = if (opt.category == GrowthTimeframeCategory.SHORT_TERM) SeafoamCyan else HoneyAmber
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (selected) hColor.copy(alpha = 0.22f) else OceanBgCardAlt)
                                            .border(
                                                1.dp,
                                                if (selected) hColor else OceanBorderSubtle,
                                                RoundedCornerShape(7.dp)
                                            )
                                            .clickable { onSelectExpertGrowthHorizon(opt) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .testTag("expert_horizon_${opt.id.lowercase()}")
                                    ) {
                                        Text(
                                            text = "${opt.shortBadge} • ${opt.label.substringAfter(" ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) hColor else SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = expertGrowthHorizon.aiGuidance,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick Switcher of Expert Strategy Base for Bot
                            Text("BASE EXPERT STRATEGY FOR BOT", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (profile in InvestorPortfoliosCatalog.PROFILES) {
                                    val selected = profile.id.equals(activeInvestorId, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                            .border(
                                                1.dp,
                                                if (selected) SeafoamCyan else OceanBorderSubtle,
                                                RoundedCornerShape(7.dp)
                                            )
                                            .clickable { onSelectInvestor(profile.id) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = profile.investorName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) SeafoamCyan else SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Freedom Mode Toggle + Clone $ Input
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (profitBotUnconstrained) IndigoPrimary.copy(alpha = 0.35f) else OceanBgCardAlt)
                                        .border(
                                            1.dp,
                                            if (profitBotUnconstrained) IndigoPrimary else OceanBorderSubtle,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onToggleUnconstrained() }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("profit_bot_freedom_toggle")
                                ) {
                                    Column {
                                        Text(
                                            text = if (profitBotUnconstrained) "BOT FREEDOM: FULL MARKET" else "BOT FREEDOM: PORTFOLIO ONLY",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (profitBotUnconstrained) {
                                                "Can rotate into ANY top profit stock/crypto"
                                            } else {
                                                "Rebalances strictly inside ${activeProfile.investorName} picks"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }

                                CompactDeskInput(
                                    value = cloneBudgetText,
                                    onValueChange = { cloneBudgetText = it },
                                    label = "Clone $",
                                    isNumber = true,
                                    modifier = Modifier.weight(0.75f)
                                )
                            }

                            if (profitBotReport != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = OceanBgInput,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Top Profit Alpha: ${profitBotReport.topAlphaSymbol}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Est. Target +${"%.1f".format(profitBotReport.projectedPortfolioReturnPct)}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = HoneyAmber
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = profitBotReport.headlineSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SnowTextPrimary
                                        )
                                        if (profitBotReport.plans.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "SIMPLE AI OUTLOOK (WHAT THE BOT WILL DO):",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SeafoamCyan,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            for (plan in profitBotReport.plans.take(3)) {
                                                Text(
                                                    text = "• ${com.example.data.SimpleAiOutlookHelper.simplifyExpertBotPlan(plan)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SnowTextPrimary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                for (plan in profitBotReport.plans) {
                                                    val pillColor = if (plan.action == "BUY") EmeraldGreen else CoralRed
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(pillColor.copy(alpha = 0.16f))
                                                            .border(1.dp, pillColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                            .clickable { onOpenStockDetail(plan.symbol) }
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            AssetLogoIcon(symbol = plan.symbol, size = 14.dp)
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "${plan.action} ${plan.symbol} $${"%.0f".format(plan.usdAmount)} • Pot ${plan.gainPotentialPct}%",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = pillColor,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DeskActionButton(
                                    label = "RUN DL AGENT NOW",
                                    bgColor = EmeraldGreen,
                                    onClick = { onRunProfitBotNow(activeProfile.id) },
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("run_profit_bot_now_button")
                                )
                                DeskActionButton(
                                    label = if (profitBotEnabled) "AGENT AUTO: ON" else "ENABLE DL AGENT",
                                    bgColor = if (profitBotEnabled) IndigoPrimary else OceanBgCardAlt,
                                    onClick = onToggleProfitBot,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("toggle_profit_bot_button")
                                )
                            }
                        }
                    }
                }

                // Decision & Prometheus Dispatch Log inside Deep Learning Agent Desk
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "DEEP LEARNING AGENT → PROMETHEUS DISPATCH LOG",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (profitBotLogs.isEmpty()) {
                                Text(
                                    text = "Deep Learning Agent is scanning ${activeProfile.investorName} + market leaders every 60s and reporting telemetry to Master Prometheus. Tap 'RUN DL AGENT NOW' for an instant sweep.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            } else {
                                for (line in profitBotLogs.take(12)) {
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExpertsSubTab.PNL_SUMMARY -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeskActionButton(
                            label = "DL AGENT LIFETIME",
                            bgColor = if (!showFullDeskPnl) IndigoPrimary else OceanBgCardAlt,
                            onClick = { showFullDeskPnl = false },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expert_pnl_scope_bot")
                        )
                        DeskActionButton(
                            label = "FULL ACCOUNT P&L",
                            bgColor = if (showFullDeskPnl) IndigoPrimary else OceanBgCardAlt,
                            onClick = { showFullDeskPnl = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expert_pnl_scope_all")
                        )
                    }
                }
                if (!showFullDeskPnl) {
                    botLifetimePnlItems(
                        summary = expertBotPnlSummary,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        selectedInterval = selectedPnlInterval,
                        onSelectInterval = { selectedPnlInterval = it },
                        onOpenTickerWindow = onOpenStockDetail,
                        onRefreshLivePull = onRefreshLivePull
                    )
                } else {
                    livePnlSummaryItems(
                        summary = pnlSummary,
                        trades = trades,
                        equityHistory = equityHistory,
                        totalEquityUsd = totalEquityUsd,
                        selectedInterval = selectedPnlInterval,
                        onSelectInterval = { selectedPnlInterval = it },
                        selectedFilter = pnlTradeFilter,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        onSelectFilter = { pnlTradeFilter = it },
                        onOpenTickerWindow = onOpenStockDetail
                    )
                }
            }

            ExpertsSubTab.GURU_BASKETS -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.TrendingUp,
                                contentDescription = "Popular Investor Portfolios",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "FAMOUS INVESTOR BASKETS",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Clone: $${cloneBudgetText} • Cash: $${"%,.0f".format(availableCashUsd)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                items(InvestorPortfoliosCatalog.PROFILES, key = { it.id }) { profile ->
                    val isSelected = profile.id.equals(activeInvestorId, ignoreCase = true)
                    InvestorPortfolioCard(
                        profile = profile,
                        isSelected = isSelected,
                        quotesMap = quotesMap,
                        onSelectForBot = { onSelectInvestor(profile.id) },
                        onClone = {
                            val budget = cloneBudgetText.toDoubleOrNull()?.takeIf { it >= 10.0 } ?: 250.0
                            onClonePortfolio(profile.id, budget)
                        },
                        onDeployWithProfitBot = { onRunProfitBotNow(profile.id) },
                        onOpenTickerWindow = onOpenStockDetail
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvestorPortfolioCard(
    profile: InvestorPortfolioProfile,
    isSelected: Boolean,
    quotesMap: Map<String, MarketQuoteSummary>,
    onSelectForBot: () -> Unit,
    onClone: () -> Unit,
    onDeployWithProfitBot: () -> Unit,
    onOpenTickerWindow: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) SeafoamCyan else OceanBorderSubtle,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onSelectForBot() }
            .testTag("investor_card_${profile.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.investorName,
                            style = MaterialTheme.typography.titleMedium,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(OceanBgCardAlt)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = profile.styleTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                    }
                    Text(
                        text = profile.fundTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(EmeraldGreen.copy(alpha = 0.16f))
                        .border(1.dp, EmeraldGreen.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "+${"%.1f".format(profile.benchmarkAnnualReturnPct)}%/yr",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = profile.strategySummary,
                style = MaterialTheme.typography.bodySmall,
                color = SnowTextPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (h in profile.holdings) {
                    val q = quotesMap[h.symbol]
                    val px = q?.priceUsd ?: MarketCatalog.getBaselinePrice(h.symbol)
                    val chg = q?.change24hPct ?: 0.0
                    val chgColor = if (chg >= 0.0) EmeraldGreen else CoralRed

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onOpenTickerWindow(h.symbol) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssetLogoIcon(symbol = h.symbol, size = 20.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${h.symbol} ${h.weightPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    ExchangeTagPill(exchange = MarketCatalog.getExchangeLabel(h.symbol))
                                }
                                Text(
                                    text = "${FormatUtils.formatPriceUsd(px)} (${"%+.1f".format(chg)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chgColor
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
                DeskActionButton(
                    label = if (isSelected) "SELECTED FOR BOT" else "SELECT BASKET",
                    bgColor = if (isSelected) IndigoPrimary else OceanBgCardAlt,
                    onClick = onSelectForBot,
                    modifier = Modifier.weight(1f)
                )
                DeskActionButton(
                    label = "CLONE EXACT",
                    bgColor = OceanBgCardAlt,
                    onClick = onClone,
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("clone_investor_${profile.id}")
                )
                DeskActionButton(
                    label = "LET BOT TRADE",
                    bgColor = EmeraldGreen,
                    onClick = onDeployWithProfitBot,
                    modifier = Modifier
                        .weight(1.05f)
                        .testTag("bot_manage_investor_${profile.id}")
                )
            }
        }
    }
}
