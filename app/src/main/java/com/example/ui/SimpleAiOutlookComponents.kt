package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiPreAssessmentAutopilotEngine
import com.example.data.AiPreAssessmentReport
import com.example.data.CryptoFastSignal
import com.example.data.DeepLearningTelemetry
import com.example.data.FormatUtils
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.ProfitBotReport
import com.example.data.SimpleAdvisoryOutlookSummary
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SupportedCurrency
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.data.WeeklyVaultAiAssessment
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
import kotlin.math.roundToInt

@Composable
fun SimpleAssetAiOutlookCard(
    symbol: String,
    telemetry: DeepLearningTelemetry?,
    quote: MarketQuoteSummary?,
    position: PortfolioPosition? = null,
    modifier: Modifier = Modifier
) {
    val outlook = remember(symbol, telemetry, quote, position) {
        SimpleAiOutlookHelper.buildFromTelemetry(
            symbol = symbol,
            telemetry = telemetry,
            quote = quote,
            position = position
        )
    }
    var showWhyBullets by remember { mutableStateOf(false) }

    val accentColor = when (outlook.actionCode) {
        "BUY" -> EmeraldGreen
        "SELL" -> CoralRed
        else -> HoneyAmber
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OceanBgInput,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .testTag("simple_asset_ai_outlook_card_$symbol")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Simple AI Outlook",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SIMPLE AI OUTLOOK ($symbol)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.2f))
                        .border(1.dp, accentColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${outlook.plainVerdict} • ${outlook.confidencePct}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = outlook.whatAiSees,
                style = MaterialTheme.typography.bodySmall,
                color = SnowTextPrimary,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Simple Plan: ${outlook.simplePlan}",
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(7.dp)) {
                        Text(
                            text = "NEXT FEW HOURS / DAYS",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = outlook.shortTermSimple,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OceanBgCardAlt,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(7.dp)) {
                        Text(
                            text = "NEXT FEW WEEKS / MONTHS",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = outlook.longTermSimple,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Confidence: ${outlook.confidenceLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = if (showWhyBullets) "Hide Simple Reasons ▲" else "3 Simple Reasons Why ▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { showWhyBullets = !showWhyBullets }
                )
            }

            if (showWhyBullets) {
                Spacer(modifier = Modifier.height(5.dp))
                for (bullet in outlook.simpleWhyBullets) {
                    Text(
                        text = "• $bullet",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedSimpleAiOutlooksCard(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    cryptoSignals: List<CryptoFastSignal> = emptyList(),
    profitBotReport: ProfitBotReport? = null,
    displayCurrency: SupportedCurrency = SupportedCurrency.USD,
    fxRates: Map<String, Double> = emptyMap(),
    onOpenSymbol: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalEquity = account.cashUsd + positions.sumOf { p ->
        val px = quotesMap[p.symbol]?.priceUsd ?: p.entryPriceUsd
        p.quantity * px
    }
    val profitLoss = totalEquity - account.startingBalanceUsd
    val isProfitable = profitLoss >= 0.0

    val topCrypto = cryptoSignals.firstOrNull()
    val buyPositions = positions.filter { it.aiAction.equals("BUY", ignoreCase = true) }
    val sellPositions = positions.filter { it.aiAction.equals("SELL", ignoreCase = true) && it.quantity > 0.0 }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                if (isProfitable) EmeraldGreen.copy(alpha = 0.7f) else SeafoamCyan.copy(alpha = 0.7f),
                RoundedCornerShape(16.dp)
            )
            .testTag("plain_english_ai_advisory_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "All AI Outlooks Simplified",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ALL AI OUTLOOKS (SIMPLIFIED PLAIN ENGLISH)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Portfolio AI, Crypto AI, and Stocks AI explained in everyday language",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Portfolio AI Outlook
            SimpleOutlookPillarRow(
                badge = "1. PORTFOLIO AI",
                badgeColor = if (isProfitable) EmeraldGreen else HoneyAmber,
                headline = if (isProfitable) {
                    "Up ${FormatUtils.formatSignedCurrency(profitLoss, displayCurrency, fxRates)} overall • AI is protecting your gains"
                } else {
                    "Net ${FormatUtils.formatSignedCurrency(profitLoss, displayCurrency, fxRates)} • AI safety limits are guarding your cash"
                },
                explanation = buildString {
                    if (buyPositions.isNotEmpty()) {
                        append("AI sees good buying setups in ${buyPositions.take(3).joinToString(", ") { it.symbol }}. ")
                    }
                    if (sellPositions.isNotEmpty()) {
                        append("Consider locking in profit on ${sellPositions.take(2).joinToString(", ") { it.symbol }}. ")
                    }
                    if (buyPositions.isEmpty() && sellPositions.isEmpty()) {
                        append("Your current holdings look balanced — AI is holding steady and watching for the next breakout.")
                    }
                }.trim()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Crypto AI Outlook
            val cryptoHeadline = if (topCrypto != null) {
                val actionWord = SimpleAiOutlookHelper.plainActionLabel(topCrypto.action)
                "Top Coin: ${topCrypto.symbol} — $actionWord (${topCrypto.score.roundToInt()}/100 Score)"
            } else {
                "Scanning 24/7 Kraken Crypto Pairs"
            }
            val cryptoExplanation = if (topCrypto != null) {
                SimpleAiOutlookHelper.simplifyCryptoSignal(topCrypto)
            } else {
                "Crypto Bot checks 1-minute price jumps and buyer volume to catch quick crypto moves."
            }
            SimpleOutlookPillarRow(
                badge = "2. CRYPTO AI",
                badgeColor = SeafoamCyan,
                headline = cryptoHeadline,
                explanation = cryptoExplanation,
                onClick = topCrypto?.let { { onOpenSymbol(it.symbol) } }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Stocks & Experts AI Outlook
            val expertSym = profitBotReport?.topAlphaSymbol ?: positions.firstOrNull { ! it.category.equals("CRYPTO", true) }?.symbol ?: "NVDA"
            val expertHeadline = if (profitBotReport != null) {
                "Top Stock Pick: ${profitBotReport.topAlphaSymbol} (Goal +${"%.1f".format(profitBotReport.projectedPortfolioReturnPct)}%)"
            } else {
                "Top Stock Focus: $expertSym"
            }
            val expertExplanation = if (profitBotReport != null && profitBotReport.plans.isNotEmpty()) {
                SimpleAiOutlookHelper.simplifyExpertBotPlan(profitBotReport.plans.first())
            } else {
                "Follows famous investor picks (like Buffett, Wood & Dalio) and rotates into the strongest uptrends."
            }
            SimpleOutlookPillarRow(
                badge = "3. STOCKS & EXPERTS AI",
                badgeColor = IndigoPrimary,
                headline = expertHeadline,
                explanation = expertExplanation,
                onClick = { onOpenSymbol(expertSym) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = OceanBorderSubtle, thickness = 1.dp)
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Quick Key: GOOD TO BUY = Strong uptrend • WAIT & WATCH = Hold steady • TAKE PROFIT = Lock in gains • Safety Stop = Auto-sells if price drops",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }
    }
}

@Composable
private fun SimpleOutlookPillarRow(
    badge: String,
    badgeColor: Color,
    headline: String,
    explanation: String,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = OceanBgInput,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .let { mod -> if (onClick != null) mod.clickable { onClick() } else mod }
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeColor.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (badgeColor == IndigoPrimary) SeafoamCyan else badgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (onClick != null) {
                    Text(
                        text = "Tap to view →",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = headline,
                style = MaterialTheme.typography.labelLarge,
                color = SnowTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
        }
    }
}

@Composable
fun SimpleAiPreAssessmentAndControlCard(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    fullAiControlEnabled: Boolean,
    isAiBusy: Boolean = false,
    displayCurrency: SupportedCurrency = SupportedCurrency.USD,
    fxRates: Map<String, Double> = emptyMap(),
    onToggleFullAiControl: (Boolean) -> Unit,
    onRunPreAssessmentAndExecuteNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report: AiPreAssessmentReport = remember(account, positions, quotesMap, fullAiControlEnabled) {
        AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            fullControlActive = fullAiControlEnabled
        )
    }

    val moodColor = when {
        report.marketMoodBadge.contains("STRONG UPTREND") -> EmeraldGreen
        report.marketMoodBadge.contains("BARGAIN DIP") -> SeafoamCyan
        report.marketMoodBadge.contains("STEADY") -> HoneyAmber
        else -> CoralRed
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.5.dp,
                color = if (fullAiControlEnabled) EmeraldGreen.copy(alpha = 0.75f) else SeafoamCyan.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("simple_ai_pre_assessment_control_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header + Full AI Control Switch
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
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "AI Pre-Assessment & Full Control",
                        tint = if (fullAiControlEnabled) EmeraldGreen else SeafoamCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "AI PRE-ASSESSMENT & FULL CONTROL",
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (fullAiControlEnabled) {
                                "FULL AI CONTROL: ON — AI traders decide & execute everything based on this pre-assessment"
                            } else {
                                "FULL AI CONTROL: OFF — Turn ON to let AI traders take full control from this pre-assessment"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (fullAiControlEnabled) EmeraldGreen else HoneyAmber
                        )
                    }
                }
                Switch(
                    checked = fullAiControlEnabled,
                    onCheckedChange = { onToggleFullAiControl(it) },
                    modifier = Modifier.testTag("toggle_full_ai_control_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Market Mood Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(moodColor.copy(alpha = 0.2f))
                        .border(1.dp, moodColor, RoundedCornerShape(7.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "PRE-ASSESSMENT MOOD: ${report.marketMoodBadge}",
                        style = MaterialTheme.typography.labelSmall,
                        color = moodColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Updated ${report.timestampLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 1. Plain-English Market & Account Pre-Assessment Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "1. EASY PRE-ASSESSMENT (WHAT AI SEES RIGHT NOW)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Market Check: ${report.marketCheckSimple}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "• Your Account Check: ${report.accountCheckSimple}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2. What AI Traders Decided To Do Based Off That Assessment
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldGreen.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "2. WHAT AI TRADERS WANT DONE (BASED OFF PRE-ASSESSMENT)",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = report.whatAiWantsDoneHeadline,
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    for (bullet in report.whatAiWantsDoneBullets) {
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodySmall,
                            color = SnowTextPrimary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DeskActionButton(
                label = if (isAiBusy) {
                    "AI TRADERS EXECUTING PRE-ASSESSMENT..."
                } else {
                    "LET AI TAKE FULL CONTROL & EXECUTE PRE-ASSESSMENT NOW"
                },
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = onRunPreAssessmentAndExecuteNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("execute_ai_pre_assessment_full_control_button")
            )
        }
    }
}

@Composable
fun SimpleAdvisoryOutlookCard(
    rawAdvisorHeadline: String,
    activeSymbol: String,
    telemetry: DeepLearningTelemetry?,
    quote: MarketQuoteSummary?,
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    onOpenAdvisorPopup: () -> Unit,
    onTrainAndActOnAssessmentNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preAssessment = remember(account, positions, quotesMap) {
        AiPreAssessmentAutopilotEngine.evaluatePreAssessment(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            fullControlActive = true
        )
    }
    val weeklyVault = remember(account, positions, quotesMap, trades) {
        AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            trades = trades
        )
    }
    val advisory: SimpleAdvisoryOutlookSummary = remember(
        rawAdvisorHeadline,
        activeSymbol,
        telemetry,
        quote,
        preAssessment,
        weeklyVault
    ) {
        SimpleAiOutlookHelper.buildEasyAdvisoryOutlook(
            rawAdvisorHeadline = rawAdvisorHeadline,
            activeSymbol = activeSymbol,
            telemetry = telemetry,
            quote = quote,
            preAssessment = preAssessment,
            weeklyVault = weeklyVault
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCardAlt,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, IndigoPrimary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable { onOpenAdvisorPopup() }
            .testTag("advisor_headline_card")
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
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Easy Advisory Outlook",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EASY AI ADVISORY OUTLOOK",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(EmeraldGreen.copy(alpha = 0.18f))
                        .border(1.dp, EmeraldGreen, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = advisory.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = advisory.headlinePlain,
                style = MaterialTheme.typography.bodyMedium,
                color = SnowTextPrimary,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "• Simple Plan: ${advisory.whatToDoNextPlain}",
                style = MaterialTheme.typography.bodySmall,
                color = SeafoamCyan
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "• ${advisory.trainingAiActionPlain}",
                style = MaterialTheme.typography.bodySmall,
                color = SnowTextPrimary
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "• ${advisory.vaultWeeklyAdvicePlain}",
                style = MaterialTheme.typography.bodySmall,
                color = HoneyAmber
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeskActionButton(
                    label = "TRAIN AI & ACT ON ASSESSMENT",
                    bgColor = EmeraldGreen,
                    textColor = Color(0xFF04141C),
                    onClick = onTrainAndActOnAssessmentNow,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("advisor_train_and_act_btn")
                )
                DeskActionButton(
                    label = "FULL ADVISORY REPORT",
                    bgColor = IndigoPrimary,
                    textColor = SnowTextPrimary,
                    onClick = onOpenAdvisorPopup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("advisor_open_popup_btn")
                )
            }
        }
    }
}

@Composable
fun WeeklyGainsVaultAiAssessmentCard(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    displayCurrency: SupportedCurrency = SupportedCurrency.USD,
    fxRates: Map<String, Double> = emptyMap(),
    lastWeeklyAssessEpochSec: Long = 0L,
    onRunWeeklyVaultAssessmentNow: () -> Unit,
    onApplyWeeklyVaultReinvestPlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assessment: WeeklyVaultAiAssessment = remember(
        account,
        positions,
        quotesMap,
        trades,
        lastWeeklyAssessEpochSec
    ) {
        AiPreAssessmentAutopilotEngine.evaluateWeeklyVaultReinvestOrSave(
            account = account,
            positions = positions,
            quotesMap = quotesMap,
            trades = trades,
            lastAssessedEpochSec = lastWeeklyAssessEpochSec
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, HoneyAmber.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .testTag("weekly_gains_vault_ai_assessment_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "30% Gains Vault & Weekly AI Advisor",
                        tint = HoneyAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "30% GAINS VAULT • WEEKLY AI REINVEST OR SAVE",
                            style = MaterialTheme.typography.labelLarge,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "30% of every Crypto & Stock trade gain is locked here • ${assessment.nextWeeklyCheckLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Top row: Total 30% Vault + Crypto vs Stock 30% Contributions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    Column {
                        Text(
                            text = "30% Vault Balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = FormatUtils.formatCurrency(assessment.totalVaultUsd, displayCurrency, fxRates),
                            style = MaterialTheme.typography.titleMedium,
                            color = HoneyAmber,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .padding(8.dp)
                ) {
                    Column {
                        Text(
                            text = "From Crypto (30%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = FormatUtils.formatCurrency(assessment.cryptoVaultContribUsd, displayCurrency, fxRates),
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .padding(8.dp)
                ) {
                    Column {
                        Text(
                            text = "From Stocks (30%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = FormatUtils.formatCurrency(assessment.stockVaultContribUsd, displayCurrency, fxRates),
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Weekly AI Save vs Reinvest Verdict Box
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WEEKLY AI VERDICT: ${assessment.verdictBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Assessed ${assessment.assessedAtLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = assessment.plainEnglishHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = assessment.whySimpleExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    for (step in assessment.actionStepsBullets) {
                        Text(
                            text = "• $step",
                            style = MaterialTheme.typography.bodySmall,
                            color = SnowTextPrimary,
                            modifier = Modifier.padding(vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = "WEEKLY AI VAULT CHECK",
                    bgColor = HoneyAmber,
                    textColor = Color(0xFF140E02),
                    onClick = onRunWeeklyVaultAssessmentNow,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("run_weekly_vault_ai_assessment_btn")
                )
                DeskActionButton(
                    label = if (assessment.recommendedReinvestUsd >= 1.0) {
                        "REINVEST ${assessment.recommendedReinvestPct}% (${FormatUtils.formatCurrency(assessment.recommendedReinvestUsd, displayCurrency, fxRates)}) & SAVE ${assessment.recommendedSavePct}%"
                    } else {
                        "REINVEST PLAN (${assessment.recommendedReinvestPct}% / SAVE ${assessment.recommendedSavePct}%)"
                    },
                    bgColor = EmeraldGreen,
                    textColor = Color(0xFF04141C),
                    onClick = onApplyWeeklyVaultReinvestPlan,
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("apply_weekly_vault_reinvest_plan_btn")
                )
            }
        }
    }
}


