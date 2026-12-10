package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DividendCalculatorEngine
import com.example.data.DividendFrequency
import com.example.data.DividendReinvestmentPlan
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.MonthlyPayoutPoint
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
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
import java.util.Locale

@Composable
fun DividendCalculatorCard(
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    availableCashUsd: Double = 0.0,
    onExecuteReinvestmentPlan: (DividendReinvestmentPlan) -> Unit = {}
) {
    val heldStocksEtfs = remember(positions) {
        positions.filter { it.quantity > 0.0 && !MarketCatalog.isCryptoSymbol(it.symbol) }
    }
    val hasHeldStocks = heldStocksEtfs.isNotEmpty()

    var expanded by remember { mutableStateOf(true) }
    var useWhatIfMode by remember(hasHeldStocks) { mutableStateOf(!hasHeldStocks) }
    var dripEnabled by remember { mutableStateOf(true) }
    var dripHorizonYears by remember { mutableStateOf(5) }
    var extraCapitalText by remember { mutableStateOf("") }
    var whatIfSymbol by remember { mutableStateOf("SCHD") }
    var whatIfAmountText by remember { mutableStateOf("10000") }
    var editingYieldSymbol by remember { mutableStateOf<String?>(null) }
    var editingYieldInput by remember { mutableStateOf("") }
    val customYieldOverrides = remember { mutableStateMapOf<String, Double>() }

    val extraCapitalUsd = extraCapitalText.toDoubleOrNull()?.coerceIn(0.0, 10_000_000.0) ?: 0.0
    val whatIfAmountUsd = whatIfAmountText.toDoubleOrNull()?.coerceIn(0.0, 10_000_000.0) ?: 0.0

    val summary = remember(
        positions,
        quotesMap,
        customYieldOverrides.toMap(),
        extraCapitalUsd,
        dripHorizonYears,
        useWhatIfMode,
        whatIfSymbol,
        whatIfAmountUsd
    ) {
        if (useWhatIfMode) {
            val quotePx = quotesMap[whatIfSymbol]?.priceUsd ?: 100.0
            DividendCalculatorEngine.simulateWhatIfStock(
                symbol = whatIfSymbol,
                investmentUsd = whatIfAmountUsd,
                priceUsd = quotePx,
                customYieldPct = customYieldOverrides[whatIfSymbol],
                dripHorizonYears = dripHorizonYears
            )
        } else {
            DividendCalculatorEngine.calculatePortfolioDividends(
                positions = positions,
                quotesMap = quotesMap,
                customYieldOverrides = customYieldOverrides.toMap(),
                extraInvestmentUsd = extraCapitalUsd,
                dripHorizonYears = dripHorizonYears
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, EmeraldGreen.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .testTag("dividend_calculator_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .testTag("dividend_calculator_toggle_btn"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldGreen.copy(alpha = 0.18f))
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachMoney,
                            contentDescription = "Dividend Yield Calculator",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "DIVIDEND YIELD & PAYOUT SCHEDULE",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (useWhatIfMode) {
                                "What-If Income Simulator • Stocks & ETFs"
                            } else {
                                "${summary.dividendPayerCount}/${summary.heldStockEtfCount} held equities paying • Crypto excluded"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse dividend calculator" else "Expand dividend calculator",
                    tint = SeafoamCyan,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Mode Switcher Pill (Held Portfolio vs What-If Simulator)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgInput)
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val heldSelected = !useWhatIfMode
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (heldSelected) IndigoPrimary else Color.Transparent)
                        .clickable { useWhatIfMode = false }
                        .testTag("dividend_mode_portfolio_btn")
                ) {
                    Text(
                        text = "HELD STOCKS/ETFS (${heldStocksEtfs.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (heldSelected) SnowTextPrimary else SlateTextSecondary,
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
                        .background(if (useWhatIfMode) IndigoPrimary else Color.Transparent)
                        .clickable { useWhatIfMode = true }
                        .testTag("dividend_mode_whatif_btn")
                ) {
                    Text(
                        text = "WHAT-IF SIMULATOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (useWhatIfMode) SnowTextPrimary else SlateTextSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))

                // KPI Summary Strip (4 metrics)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DividendKpiBox(
                        label = "WEIGHTED YIELD",
                        value = "${String.format(Locale.US, "%.2f", summary.weightedYieldPct)}%",
                        accent = EmeraldGreen,
                        modifier = Modifier.weight(1f)
                    )
                    DividendKpiBox(
                        label = "EST. ANNUAL",
                        value = FormatUtils.formatCurrency(summary.totalAnnualDividendUsd, displayCurrency, fxRates),
                        accent = SeafoamCyan,
                        modifier = Modifier.weight(1f)
                    )
                    DividendKpiBox(
                        label = "MONTHLY AVG",
                        value = FormatUtils.formatCurrency(summary.totalMonthlyAvgUsd, displayCurrency, fxRates),
                        accent = HoneyAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DividendKpiBox(
                        label = "QUARTERLY AVG",
                        value = FormatUtils.formatCurrency(summary.totalQuarterlyAvgUsd, displayCurrency, fxRates),
                        accent = SnowTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    val nextEvt = summary.nextPayoutEvent
                    DividendKpiBox(
                        label = "NEXT PAYOUT",
                        value = if (nextEvt != null) {
                            "${nextEvt.symbol} • ${nextEvt.dateLabel}"
                        } else {
                            "No Payouts"
                        },
                        subValue = if (nextEvt != null) {
                            "${FormatUtils.formatCurrency(nextEvt.estimatedPayoutUsd, displayCurrency, fxRates)} (${nextEvt.daysAway}d)"
                        } else null,
                        accent = if (nextEvt != null) EmeraldGreen else SlateTextSecondary,
                        modifier = Modifier.weight(1.4f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Ex-Dividend Cutoff Alert Banner (Held Cutoffs + Market Radar)
                val marketExDivAlerts = remember(positions, quotesMap) {
                    DividendCalculatorEngine.upcomingMarketExDividendAlerts(
                        positions = positions,
                        quotesMap = quotesMap,
                        limit = 8
                    )
                }
                ExDividendDateAlertBanner(
                    heldAlerts = summary.exDividendAlerts,
                    marketAlerts = marketExDivAlerts,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    onOpenStockDetail = onOpenStockDetail
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (useWhatIfMode) {
                    // What-If Ticker & Capital Controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(OceanBgCardAlt)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "MODEL A DIVIDEND STOCK OR ETF",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DividendCalculatorEngine.WHAT_IF_PRESET_SYMBOLS.forEach { sym ->
                                val prof = DividendCalculatorEngine.lookupProfile(sym)
                                val selected = whatIfSymbol == sym
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) EmeraldGreen.copy(alpha = 0.22f) else OceanBgInput)
                                        .border(
                                            1.dp,
                                            if (selected) EmeraldGreen else OceanBorderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { whatIfSymbol = sym }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("dividend_whatif_sym_${sym.lowercase()}")
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = sym,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) EmeraldGreen else SnowTextPrimary,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.2f", prof.annualYieldPct)}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = whatIfAmountText,
                            onValueChange = { whatIfAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Hypothetical Position Size (USD)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dividend_whatif_amount_input")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                } else if (!hasHeldStocks) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "You currently hold 0 stocks or ETFs. Buy dividend-paying equities (such as SPY, JPM, XOM, AAPL, MSFT, or SCHD) or switch to What-If Simulator above to project dividend income.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // 12-Month Payout Schedule Bar Chart
                if (summary.monthlySchedule.any { it.totalPayoutUsd > 0.0 }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(OceanBgCardAlt)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "12-Month Payout Calendar",
                                    tint = SeafoamCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "12-MONTH PAYOUT CALENDAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            val peakMonth = summary.monthlySchedule.maxByOrNull { it.totalPayoutUsd }
                            if (peakMonth != null && peakMonth.totalPayoutUsd > 0.0) {
                                Text(
                                    text = "Peak: ${peakMonth.monthShortLabel} (${FormatUtils.formatCurrency(peakMonth.totalPayoutUsd, displayCurrency, fxRates)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        MonthlyDividendBarChart(
                            monthlyPoints = summary.monthlySchedule,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(82.dp)
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            summary.monthlySchedule.forEach { pt ->
                                Text(
                                    text = pt.monthShortLabel.take(1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pt.totalPayoutUsd > 0.0) SnowTextPrimary else SlateTextSecondary,
                                    fontWeight = if (pt.totalPayoutUsd > 0.0) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Sector & Dividend Concentration Heatmap
                SectorDividendConcentrationHeatmapCard(
                    sectorSlices = summary.sectorSlices,
                    diversificationScore = summary.diversificationScore,
                    concentrationWarning = summary.concentrationWarning,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    onOpenStockDetail = onOpenStockDetail
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Dividend Reinvestment Target Allocator
                DividendReinvestmentAllocatorCard(
                    positions = positions,
                    quotesMap = quotesMap,
                    annualProjectedDividendUsd = summary.totalAnnualDividendUsd,
                    availableCashUsd = availableCashUsd,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    onOpenStockDetail = onOpenStockDetail,
                    onExecutePlan = onExecuteReinvestmentPlan
                )

                Spacer(modifier = Modifier.height(10.dp))

                // DRIP Compounding & Extra Capital Calculator
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OceanBgCardAlt)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DRIP REINVESTMENT COMPOUNDER",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (dripEnabled) {
                                    "Auto-reinvesting dividends quarterly over $dripHorizonYears yrs"
                                } else {
                                    "Taking cash payouts (no reinvestment) over $dripHorizonYears yrs"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Switch(
                            checked = dripEnabled,
                            onCheckedChange = { dripEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF04141C),
                                checkedTrackColor = EmeraldGreen
                            ),
                            modifier = Modifier.testTag("dividend_drip_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1, 5, 10, 20).forEach { yr ->
                            val selected = dripHorizonYears == yr
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) IndigoPrimary else OceanBgInput)
                                    .border(
                                        1.dp,
                                        if (selected) SeafoamCyan else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { dripHorizonYears = yr }
                                    .testTag("dividend_horizon_${yr}y_btn")
                            ) {
                                Text(
                                    text = "${yr}Y",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (!useWhatIfMode && hasHeldStocks) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = extraCapitalText,
                            onValueChange = { extraCapitalText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Add What-If Extra Equity Capital (USD)") },
                            placeholder = { Text("e.g. 5000") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dividend_extra_capital_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val proj = summary.dripProjection
                    val endBalance = if (dripEnabled) proj.projectedEndBalanceDripUsd else proj.projectedEndBalanceNoDripUsd
                    val endIncome = if (dripEnabled) proj.projectedAnnualIncomeDripUsd else proj.projectedAnnualIncomeNoDripUsd
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DividendKpiBox(
                            label = "${proj.horizonYears}Y PROJECTED VALUE",
                            value = FormatUtils.formatCurrency(endBalance, displayCurrency, fxRates),
                            subValue = if (dripEnabled && proj.cumulativeDividendsDripUsd > 0.0) {
                                "+${FormatUtils.formatCurrency(proj.cumulativeDividendsDripUsd, displayCurrency, fxRates)} reinvested"
                            } else null,
                            accent = SeafoamCyan,
                            modifier = Modifier.weight(1f)
                        )
                        DividendKpiBox(
                            label = "YEAR ${proj.horizonYears} ANNUAL DIV",
                            value = FormatUtils.formatCurrency(endIncome, displayCurrency, fxRates),
                            subValue = "${FormatUtils.formatCurrency(endIncome / 12.0, displayCurrency, fxRates)}/mo",
                            accent = EmeraldGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Per-Holding Payout Schedule Breakdown + Custom Yield Override
                if (summary.holdings.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "HOLDING PAYOUT SCHEDULE (TAP YIELD TO ADJUST)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        summary.holdings.forEach { item ->
                            val isEditingThis = editingYieldSymbol == item.symbol
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OceanBgInput)
                                    .border(
                                        1.dp,
                                        if (item.annualYieldPct > 0.0) EmeraldGreen.copy(alpha = 0.45f) else OceanBorderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onOpenStockDetail(item.symbol) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = item.symbol,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(
                                                        if (item.frequency == DividendFrequency.NONE) OceanBgCardAlt
                                                        else EmeraldGreen.copy(alpha = 0.18f)
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = item.frequency.label.uppercase(Locale.US),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (item.frequency == DividendFrequency.NONE) SlateTextSecondary else EmeraldGreen,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${String.format(Locale.US, "%.3f", item.shares)} sh • ${FormatUtils.formatCurrency(item.positionValueUsd, displayCurrency, fxRates)} • ${item.sector}" +
                                                if (item.nextExDivDaysAway >= 0) "\nEx-Div: ${item.nextExDivDateLabel} (${item.nextExDivDaysAway}d) • Pays: ${item.nextPayoutDateLabel}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${FormatUtils.formatCurrency(item.estimatedAnnualUsd, displayCurrency, fxRates)}/yr",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (item.estimatedAnnualUsd > 0.0) EmeraldGreen else SlateTextSecondary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (item.estimatedPerPayoutUsd > 0.0) {
                                                Text(
                                                    text = "${FormatUtils.formatCurrency(item.estimatedPerPayoutUsd, displayCurrency, fxRates)}/pay",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SeafoamCyan
                                                )
                                            }
                                        }

                                        // Tap-to-adjust Yield Pill (48dp height target)
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (item.isCustomYield) HoneyAmber.copy(alpha = 0.22f) else OceanBgCardAlt)
                                                .border(
                                                    1.dp,
                                                    if (item.isCustomYield) HoneyAmber else OceanBorderSubtle,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    if (isEditingThis) {
                                                        editingYieldSymbol = null
                                                    } else {
                                                        editingYieldSymbol = item.symbol
                                                        editingYieldInput = String.format(Locale.US, "%.2f", item.annualYieldPct)
                                                    }
                                                }
                                                .padding(horizontal = 8.dp)
                                                .testTag("dividend_edit_yield_${item.symbol.lowercase()}")
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Filled.Tune,
                                                    contentDescription = "Edit ${item.symbol} dividend yield",
                                                    tint = if (item.isCustomYield) HoneyAmber else SeafoamCyan,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${String.format(Locale.US, "%.2f", item.annualYieldPct)}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SnowTextPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isEditingThis) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = editingYieldInput,
                                            onValueChange = { editingYieldInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            label = { Text("Custom Yield % (${item.symbol})") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("dividend_custom_yield_input")
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(EmeraldGreen)
                                                .clickable {
                                                    val parsed = editingYieldInput.toDoubleOrNull()
                                                    if (parsed != null && parsed in 0.0..50.0) {
                                                        customYieldOverrides[item.symbol] = parsed
                                                    }
                                                    editingYieldSymbol = null
                                                }
                                                .padding(horizontal = 12.dp)
                                                .testTag("dividend_custom_yield_apply_btn")
                                        ) {
                                            Text(
                                                text = "APPLY",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFF04141C),
                                                fontWeight = FontWeight.ExtraBold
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
    }
}

@Composable
private fun DividendKpiBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    subValue: String? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = accent,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subValue.isNullOrBlank()) {
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MonthlyDividendBarChart(
    monthlyPoints: List<MonthlyPayoutPoint>,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(monthlyPoints) {
        (monthlyPoints.maxOfOrNull { it.totalPayoutUsd } ?: 1.0).coerceAtLeast(1.0)
    }
    Canvas(modifier = modifier) {
        if (monthlyPoints.isEmpty()) return@Canvas
        val count = monthlyPoints.size
        val gapPx = 6.dp.toPx()
        val barWidth = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(4f)
        val baselineY = size.height - 2.dp.toPx()
        val usableH = (size.height - 8.dp.toPx()).coerceAtLeast(10f)

        // Subtle horizontal baseline
        drawLine(
            color = OceanBorderSubtle,
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.dp.toPx()
        )

        monthlyPoints.forEachIndexed { idx, pt ->
            val left = idx * (barWidth + gapPx)
            val ratio = (pt.totalPayoutUsd / maxVal).toFloat().coerceIn(0f, 1f)
            val barH = if (pt.totalPayoutUsd > 0.0) (usableH * ratio).coerceAtLeast(6.dp.toPx()) else 2.dp.toPx()
            val top = baselineY - barH
            val barColor = when {
                pt.totalPayoutUsd <= 0.0 -> OceanBorderSubtle.copy(alpha = 0.45f)
                ratio >= 0.75f -> EmeraldGreen
                else -> SeafoamCyan
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }
    }
}
