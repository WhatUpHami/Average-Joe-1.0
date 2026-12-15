package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AssetClassExposureSnapshot
import com.example.data.CapitalModeSplits
import com.example.data.CrossBrokerAllocationState
import com.example.data.CrossBrokerTransferDirection
import com.example.data.CrossBrokerTransferRail
import com.example.data.DrawdownCircuitBreakerState
import com.example.data.DualVenueExecutionAndTransferEngine
import com.example.data.FormatUtils
import com.example.data.PrometheusDisciplineSnapshot
import com.example.data.PrometheusMood
import com.example.data.PrometheusPersonalityState
import com.example.data.SupportedCurrency
import com.example.ui.theme.BubblePearlHighlight
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgApp
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

fun moodAccentColor(mood: PrometheusMood): Color = when (mood) {
    PrometheusMood.SERENE_STRATEGIST -> SeafoamCyan
    PrometheusMood.FOCUSED_ACCUMULATOR -> EmeraldGreen
    PrometheusMood.HIGH_CONVICTION_HUNTER -> IndigoPrimary
    PrometheusMood.WARY_SKEPTIC -> HoneyAmber
    PrometheusMood.DEFENSIVE_GUARDIAN -> CoralRed
}

@Composable
fun DeepOceanBubblesCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val transition = rememberInfiniteTransition(label = "ocean_bubble_ambient")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF060B17),
                        OceanBgApp,
                        Color(0xFF0A162B)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SeafoamCyan.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(w * (0.20f + drift * 0.08f), h * 0.12f),
                    radius = w * 0.55f
                ),
                center = Offset(w * (0.20f + drift * 0.08f), h * 0.12f),
                radius = w * 0.55f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IndigoPrimary.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(w * (0.85f - drift * 0.07f), h * 0.42f),
                    radius = w * 0.60f
                ),
                center = Offset(w * (0.85f - drift * 0.07f), h * 0.42f),
                radius = w * 0.60f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(EmeraldGreen.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(w * 0.32f, h * (0.88f - drift * 0.05f)),
                    radius = w * 0.48f
                ),
                center = Offset(w * 0.32f, h * (0.88f - drift * 0.05f)),
                radius = w * 0.48f
            )
        }
        content()
    }
}

@Composable
fun BubbleCard(
    modifier: Modifier = Modifier,
    glowColor: Color = OceanBorderSubtle,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    OceanBgCard.copy(alpha = 0.96f),
                    OceanBgCardAlt.copy(alpha = 0.72f)
                )
            )
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.58f),
                    BubblePearlHighlight,
                    glowColor.copy(alpha = 0.20f)
                )
            ),
            shape = shape
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(16.dp)

    Column(
        modifier = baseModifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun BubblePillChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String? = null
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.24f) else OceanBgInput.copy(alpha = 0.85f),
        animationSpec = tween(220),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.85f) else accentColor.copy(alpha = 0.30f),
        animationSpec = tween(220),
        label = "chip_border"
    )
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) SnowTextPrimary else accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BubbleExpandableDrawer(
    title: String,
    subtitle: String,
    accentColor: Color = SeafoamCyan,
    initiallyExpanded: Boolean = false,
    testTagName: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(OceanBgCardAlt.copy(alpha = 0.56f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = accentColor
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun PrometheusMoodBubbleBanner(
    personality: PrometheusPersonalityState,
    exposure: AssetClassExposureSnapshot,
    onOpenCheckIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moodColor = moodAccentColor(personality.mood)
    val driftBadge = if (personality.hasPersonalityAltered) {
        "SHIFTED +${personality.totalDriftPct}%"
    } else {
        "STEADY"
    }
    BubbleCard(
        modifier = modifier.testTag("prometheus_mood_bubble_banner"),
        glowColor = moodColor,
        cornerRadius = 24.dp,
        onClick = onOpenCheckIn
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(moodColor.copy(alpha = 0.42f), OceanBgInput)
                        )
                    )
                    .border(1.5.dp, moodColor.copy(alpha = 0.85f), CircleShape)
            ) {
                Text(text = personality.mood.emoji, fontSize = 22.sp)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Prometheus • ${personality.mood.displayTitle}",
                        style = MaterialTheme.typography.titleSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(moodColor.copy(alpha = 0.18f))
                            .border(1.dp, moodColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = driftBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = moodColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    text = personality.feelingReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Mix ${exposure.cryptoPct.roundToInt()}% Crypto • ${exposure.stocksPct.roundToInt()}% Stocks • ${exposure.etfsPct.roundToInt()}% ETFs | Tap for Personality Check-In",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrometheusCheckInAndDiversifySheet(
    personality: PrometheusPersonalityState,
    onRunReflectionCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val moodColor = moodAccentColor(personality.mood)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .padding(14.dp)
        ) {
            BubbleCard(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .testTag("prometheus_checkin_sheet"),
                glowColor = moodColor,
                cornerRadius = 28.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(moodColor.copy(alpha = 0.22f))
                                .border(1.5.dp, moodColor, CircleShape)
                        ) {
                            Text(text = personality.mood.emoji, fontSize = 24.sp)
                        }
                        Column {
                            Text(
                                text = "How Prometheus Is Doing",
                                style = MaterialTheme.typography.titleLarge,
                                color = SnowTextPrimary
                            )
                            Text(
                                text = "${personality.mood.displayTitle} • ${personality.moodIntensity}% Intensity • ${personality.lastBenchmarkedScore}/100 Efficiency",
                                style = MaterialTheme.typography.labelSmall,
                                color = moodColor
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_prometheus_checkin_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close check-in",
                            tint = SnowTextPrimary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Wealthy-investor voice reflection card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(OceanBgInput)
                            .border(1.dp, moodColor.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (personality.hasPersonalityAltered) {
                                "PERSONALITY ALTERED (${personality.totalDriftPct}% DRIFT)"
                            } else {
                                "BASELINE TEMPERAMENT ACTIVE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (personality.hasPersonalityAltered) HoneyAmber else EmeraldGreen,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = personality.feelingReason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SnowTextPrimary
                        )
                        Text(
                            text = personality.alterationHeadline,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = personality.benchmarkNotes,
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan
                        )
                    }

                    // 5 Personality trait bars
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(OceanBgCardAlt.copy(alpha = 0.65f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Evolving Traits (Final Authority)",
                                style = MaterialTheme.typography.titleSmall,
                                color = SnowTextPrimary
                            )
                            Text(
                                text = "Cycles: ${personality.evolutionCycles}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        TraitProgressBubbleRow("Boldness", personality.traits.boldness, personality.baselineTraits.boldness, IndigoPrimary)
                        TraitProgressBubbleRow("Patience", personality.traits.patience, personality.baselineTraits.patience, SeafoamCyan)
                        TraitProgressBubbleRow("Diversification", personality.traits.diversificationDrive, personality.baselineTraits.diversificationDrive, EmeraldGreen)
                        TraitProgressBubbleRow("Loss Aversion", personality.traits.lossAversion, personality.baselineTraits.lossAversion, HoneyAmber)
                        TraitProgressBubbleRow("Momentum Trust", personality.traits.momentumTrust, personality.baselineTraits.momentumTrust, Color(0xFF9F8CFF))

                        Button(
                            onClick = onRunReflectionCheck,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = moodColor.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("prometheus_reflect_benchmark_btn")
                        ) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = moodColor)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reflect & Run Self-Benchmark", color = SnowTextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (personality.shiftHistory.isNotEmpty()) {
                        BubbleExpandableDrawer(
                            title = "Mood & Personality Shift Log",
                            subtitle = "${personality.shiftHistory.size} recorded shifts",
                            accentColor = IndigoPrimary
                        ) {
                            personality.shiftHistory.take(6).forEach { ev ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(OceanBgInput)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${ev.fromMood.emoji} ${ev.fromMood.shortBadge} → ${ev.toMood.emoji} ${ev.toMood.shortBadge}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SnowTextPrimary
                                    )
                                    Text(
                                        text = "${ev.triggerSummary} • ${ev.traitDeltaSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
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

@Composable
private fun TraitProgressBubbleRow(
    label: String,
    value: Double,
    baseline: Double,
    accent: Color
) {
    val animatedFrac by animateFloatAsState(
        targetValue = value.toFloat().coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "trait_$label"
    )
    val deltaPct = ((value - baseline) * 100.0).roundToInt()
    val deltaTag = if (deltaPct == 0) "baseline" else if (deltaPct > 0) "+$deltaPct%" else "$deltaPct%"
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = SnowTextPrimary)
            Text(
                text = "${(value * 100).roundToInt()}% ($deltaTag)",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(OceanBgInput)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFrac)
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KrakenAlpacaTransferBubbleCard(
    splits: CapitalModeSplits,
    allocationState: CrossBrokerAllocationState,
    personality: PrometheusPersonalityState,
    discipline: PrometheusDisciplineSnapshot,
    drawdownBreaker: DrawdownCircuitBreakerState,
    krakenXStocksEnabled: Boolean,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onToggleKrakenXStocks: () -> Unit,
    onExecuteTransfer: (
        direction: CrossBrokerTransferDirection,
        rail: CrossBrokerTransferRail,
        amountUsd: Double,
        assetSymbol: String,
        destinationOrKey: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var direction by remember { mutableStateOf(CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) }
    var rail by remember { mutableStateOf(CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT) }
    var amountText by remember { mutableStateOf("100.00") }
    var destinationOrKey by remember { mutableStateOf("") }

    val cleanAmt = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val preFlight = remember(direction, rail, cleanAmt, destinationOrKey, splits, allocationState, personality, drawdownBreaker) {
        DualVenueExecutionAndTransferEngine.evaluateTransferPreFlight(
            direction = direction,
            rail = rail,
            requestedUsd = cleanAmt,
            assetSymbol = if (rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE) "USDC" else "USD",
            destinationOrKey = destinationOrKey,
            capitalSplits = splits,
            allocationState = allocationState,
            personalityState = personality,
            disciplineSnapshot = discipline,
            drawdownBreaker = drawdownBreaker
        )
    }

    BubbleCard(
        modifier = modifier.testTag("kraken_alpaca_transfer_bubble_card"),
        glowColor = SeafoamCyan,
        cornerRadius = 24.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kraken ⇄ Alpaca Capital Bridge",
                    style = MaterialTheme.typography.titleMedium,
                    color = SnowTextPrimary
                )
                Text(
                    text = "Paper Split: ${(allocationState.paperKrakenShareRatio * 100).roundToInt()}% Kraken • ${(allocationState.paperAlpacaShareRatio * 100).roundToInt()}% Alpaca",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan
                )
            }
            BubblePillChip(
                label = direction.label,
                selected = true,
                accentColor = IndigoPrimary,
                onClick = { direction = direction.flipped() },
                testTagName = "transfer_direction_flip_btn"
            )
        }

        // Rail selection pills
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BubblePillChip(
                label = "Paper Split",
                selected = rail == CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT,
                accentColor = HoneyAmber,
                onClick = { rail = CrossBrokerTransferRail.PAPER_CAPITAL_SPLIT },
                testTagName = "transfer_rail_paper_split"
            )
            BubblePillChip(
                label = "Live USDC Bridge",
                selected = rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE,
                accentColor = EmeraldGreen,
                onClick = { rail = CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE },
                testTagName = "transfer_rail_usdc_bridge"
            )
            BubblePillChip(
                label = "Tracked USD Sweep",
                selected = rail == CrossBrokerTransferRail.GUIDED_ACH_REBALANCE,
                accentColor = SeafoamCyan,
                onClick = { rail = CrossBrokerTransferRail.GUIDED_ACH_REBALANCE },
                testTagName = "transfer_rail_usd_sweep"
            )
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
            label = { Text("Transfer Amount (${displayCurrency.code} equiv. USD)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SeafoamCyan,
                unfocusedBorderColor = OceanBorderSubtle,
                focusedTextColor = SnowTextPrimary,
                unfocusedTextColor = SnowTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cross_broker_transfer_amount_input")
        )

        QuickPercentageFillRow(
            availableUsd = preFlight.maxTransferableUsd,
            accentColor = SeafoamCyan,
            testTagPrefix = "transfer_pct",
            onSelectAmount = { amountText = "%.2f".format(Locale.US, max(1.0, it)) }
        )

        if (rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE) {
            OutlinedTextField(
                value = destinationOrKey,
                onValueChange = { destinationOrKey = it },
                label = {
                    Text(
                        if (direction == CrossBrokerTransferDirection.KRAKEN_TO_ALPACA) {
                            "Kraken Allowlisted Withdrawal Key Name"
                        } else {
                            "Kraken USDC Deposit Address"
                        }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldGreen,
                    unfocusedBorderColor = OceanBorderSubtle,
                    focusedTextColor = SnowTextPrimary,
                    unfocusedTextColor = SnowTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cross_broker_destination_input")
            )
        }

        Text(
            text = "${preFlight.prometheusVerdict} • Max pool: ${FormatUtils.formatCurrency(preFlight.maxTransferableUsd, displayCurrency, fxRates)}",
            style = MaterialTheme.typography.labelSmall,
            color = if (preFlight.approved) EmeraldGreen else HoneyAmber
        )

        Button(
            onClick = {
                onExecuteTransfer(
                    direction,
                    rail,
                    cleanAmt,
                    if (rail == CrossBrokerTransferRail.STABLECOIN_USDC_BRIDGE) "USDC" else "USD",
                    destinationOrKey.trim()
                )
            },
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("execute_cross_broker_transfer_btn")
        ) {
            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = SnowTextPrimary)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Transfer ${direction.label}", color = SnowTextPrimary, fontWeight = FontWeight.Bold)
        }

        // Kraken xStocks + Alpaca Dual-Venue Routing toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(OceanBgInput)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kraken xStocks (24/7 Eligible Equities)",
                    style = MaterialTheme.typography.labelMedium,
                    color = SnowTextPrimary
                )
                Text(
                    text = if (krakenXStocksEnabled) {
                        "ON • AAPL/NVDA/SPY route to Kraken after hours & Alpaca during US sessions"
                    } else {
                        "OFF • Stocks & ETFs execute exclusively through Alpaca Brokerage"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }
            Switch(
                checked = krakenXStocksEnabled,
                onCheckedChange = { onToggleKrakenXStocks() },
                modifier = Modifier.testTag("toggle_kraken_xstocks_btn")
            )
        }

        if (allocationState.transferHistory.isNotEmpty()) {
            BubbleExpandableDrawer(
                title = "Recent Kraken ⇄ Alpaca Transfers",
                subtitle = "${allocationState.transferHistory.size} settled / recorded",
                accentColor = SeafoamCyan
            ) {
                allocationState.transferHistory.take(5).forEach { rec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(OceanBgInput)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${rec.direction.label} (${rec.rail.badge})",
                                style = MaterialTheme.typography.labelMedium,
                                color = SnowTextPrimary
                            )
                            Text(
                                text = "${rec.timeLabel} • ${rec.txReference}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = FormatUtils.formatCurrency(rec.amountUsd, displayCurrency, fxRates),
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldGreen
                        )
                    }
                }
            }
        }
    }
}
