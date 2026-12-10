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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AllocatorStrategyMode
import com.example.data.DividendCalculatorEngine
import com.example.data.DividendReinvestmentPlan
import com.example.data.FormatUtils
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import java.util.Locale
import kotlin.math.max

@Composable
fun DividendReinvestmentAllocatorCard(
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    annualProjectedDividendUsd: Double,
    availableCashUsd: Double,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onExecutePlan: (DividendReinvestmentPlan) -> Unit,
    modifier: Modifier = Modifier
) {
    var strategyMode by remember { mutableStateOf(AllocatorStrategyMode.AUTO_UNDERWEIGHT) }
    var budgetSource by remember { mutableStateOf("DIVIDEND") } // "DIVIDEND" or "WALLET"
    val defaultBudget = remember(annualProjectedDividendUsd, availableCashUsd, budgetSource) {
        when (budgetSource) {
            "WALLET" -> availableCashUsd.coerceAtLeast(100.0)
            else -> annualProjectedDividendUsd.takeIf { it >= 25.0 } ?: availableCashUsd.coerceIn(50.0, 500.0)
        }
    }
    var customBudgetInput by remember(budgetSource, defaultBudget) {
        mutableStateOf("%.2f".format(Locale.US, defaultBudget))
    }
    val customWeights = remember { mutableStateMapOf<String, Double>() }

    val reinvestBudgetUsd = (customBudgetInput.toDoubleOrNull() ?: defaultBudget).coerceIn(0.0, 5_000_000.0)

    val plan = remember(
        positions,
        quotesMap,
        reinvestBudgetUsd,
        strategyMode,
        customWeights.toMap()
    ) {
        DividendCalculatorEngine.computeDividendReinvestmentPlan(
            positions = positions,
            quotesMap = quotesMap,
            totalReinvestUsd = reinvestBudgetUsd,
            strategyMode = strategyMode,
            customWeightOverrides = customWeights.toMap()
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCardAlt,
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, SeafoamCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .testTag("dividend_reinvestment_allocator_card")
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
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = "Dividend Reinvestment Target Allocator",
                        tint = EmeraldGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "DIVIDEND REINVESTMENT TARGET ALLOCATOR",
                            style = MaterialTheme.typography.labelMedium,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Routes payouts into underweight sectors with optional custom overrides",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Strategy Toggle (Auto-Target Underweight vs Custom Overrides)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgInput)
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val autoSelected = strategyMode == AllocatorStrategyMode.AUTO_UNDERWEIGHT
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (autoSelected) IndigoPrimary else Color.Transparent)
                        .clickable { strategyMode = AllocatorStrategyMode.AUTO_UNDERWEIGHT }
                        .testTag("allocator_mode_auto_btn")
                ) {
                    Text(
                        text = "AUTO-UNDERWEIGHT",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (autoSelected) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!autoSelected) IndigoPrimary else Color.Transparent)
                        .clickable {
                            if (customWeights.isEmpty()) {
                                plan.allocations.forEach { a ->
                                    customWeights[a.symbol] = a.targetWeightPct
                                }
                            }
                            strategyMode = AllocatorStrategyMode.CUSTOM_OVERRIDES
                        }
                        .testTag("allocator_mode_custom_btn")
                ) {
                    Text(
                        text = "CUSTOM OVERRIDES",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!autoSelected) HoneyAmber else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Source & Reinvestment Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "DIVIDEND" to "12M DIVIDENDS",
                    "WALLET" to "WALLET CASH"
                ).forEach { (key, label) ->
                    val sel = budgetSource == key
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) EmeraldGreen.copy(alpha = 0.2f) else OceanBgInput)
                            .border(1.dp, if (sel) EmeraldGreen else OceanBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { budgetSource = key }
                            .testTag("allocator_source_${key.lowercase()}_btn")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sel) EmeraldGreen else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = customBudgetInput,
                onValueChange = { customBudgetInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Reinvestment Budget (USD • Avail ${FormatUtils.formatCurrency(availableCashUsd, displayCurrency, fxRates)})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("allocator_budget_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Diversification Score Lift & Annual Income Delta Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgInput)
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DIVERSIFICATION SCORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    val deltaSign = if (plan.diversificationDelta >= 0) "+" else ""
                    Text(
                        text = "${plan.beforeDiversificationScore} → ${plan.afterDiversificationScore}/100 ($deltaSign${plan.diversificationDelta})",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (plan.diversificationDelta >= 0) EmeraldGreen else HoneyAmber,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "EST. INCOME LIFT",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "+${FormatUtils.formatCurrency(plan.projectedAnnualIncomeLiftUsd, displayCurrency, fxRates)}/yr",
                        style = MaterialTheme.typography.labelMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Target Allocation Legs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.allocations.forEach { alloc ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("allocator_leg_${alloc.symbol.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenStockDetail(alloc.symbol) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${alloc.symbol} • ${alloc.sector}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${"%.2f".format(Locale.US, alloc.annualYieldPct)}% yld",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = alloc.rationale,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${"%.0f".format(Locale.US, alloc.targetWeightPct)}% • ${FormatUtils.formatCurrency(alloc.allocatedUsd, displayCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "≈ ${"%.3f".format(Locale.US, alloc.estimatedShares)} sh • Sector ${"%.1f".format(Locale.US, alloc.currentSectorWeightPct)}%→${"%.1f".format(Locale.US, alloc.projectedSectorWeightPct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (alloc.targetWeightPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = EmeraldGreen,
                            trackColor = OceanBgCardAlt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )

                        if (strategyMode == AllocatorStrategyMode.CUSTOM_OVERRIDES) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val currentW = customWeights[alloc.symbol] ?: alloc.targetWeightPct
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 64.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CoralRed.copy(alpha = 0.16f))
                                        .border(1.dp, CoralRed.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            customWeights[alloc.symbol] = max(0.0, currentW - 5.0)
                                        }
                                        .testTag("allocator_minus_${alloc.symbol.lowercase()}")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "Decrease ${alloc.symbol} weight by 5%",
                                            tint = CoralRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("5%", style = MaterialTheme.typography.labelSmall, color = CoralRed, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Text(
                                    text = "Target Weight ${"%.0f".format(Locale.US, alloc.targetWeightPct)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HoneyAmber,
                                    fontWeight = FontWeight.Bold
                                )

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 64.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldGreen.copy(alpha = 0.18f))
                                        .border(1.dp, EmeraldGreen.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            customWeights[alloc.symbol] = (currentW + 5.0).coerceAtMost(100.0)
                                        }
                                        .testTag("allocator_plus_${alloc.symbol.lowercase()}")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Increase ${alloc.symbol} weight by 5%",
                                            tint = EmeraldGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("5%", style = MaterialTheme.typography.labelSmall, color = EmeraldGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            DeskActionButton(
                label = "REINVEST ALLOCATION NOW (${FormatUtils.formatCurrency(plan.totalReinvestUsd, displayCurrency, fxRates)})",
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = { onExecutePlan(plan) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("dividend_reinvest_execute_button")
            )
        }
    }
}
