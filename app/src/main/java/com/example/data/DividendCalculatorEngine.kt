package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class DividendFrequency(val label: String, val payoutsPerYear: Int) {
    MONTHLY("Monthly", 12),
    QUARTERLY("Quarterly", 4),
    SEMI_ANNUAL("Semi-Annual", 2),
    ANNUAL("Annual", 1),
    NONE("No Dividend", 0)
}

enum class SectorRiskLevel(val label: String) {
    BALANCED("BALANCED"),
    ELEVATED("ELEVATED"),
    CONCENTRATED("CONCENTRATED")
}

data class DividendProfile(
    val symbol: String,
    val name: String,
    val annualYieldPct: Double,
    val frequency: DividendFrequency,
    /** 1-based calendar months (1 = Jan .. 12 = Dec) when dividends typically pay out. */
    val payoutMonths: List<Int>,
    /** Typical calendar day of month for payout (1..28). */
    val typicalPayDay: Int = 15,
    val dividendGrowth5YrPct: Double = 5.0,
    /** Primary GICS/asset sector for concentration analysis. */
    val sector: String = "Equities",
    /** Typical number of calendar days before pay date that shares trade ex-dividend. */
    val exDivLeadDays: Int = 18
)

data class HeldDividendProjection(
    val symbol: String,
    val name: String,
    val sector: String,
    val shares: Double,
    val currentPriceUsd: Double,
    val positionValueUsd: Double,
    val annualYieldPct: Double,
    val annualDividendPerShareUsd: Double,
    val frequency: DividendFrequency,
    val payoutMonths: List<Int>,
    val estimatedAnnualUsd: Double,
    val estimatedPerPayoutUsd: Double,
    val nextPayoutDateLabel: String,
    val nextPayoutDaysAway: Int,
    val nextExDivDateLabel: String,
    val nextExDivDaysAway: Int,
    val isCustomYield: Boolean = false
)

data class MonthlyPayoutPoint(
    val calendarMonth: Int, // 1..12
    val calendarYear: Int,
    val monthShortLabel: String, // e.g. "Jan"
    val totalPayoutUsd: Double,
    val payingSymbols: List<String>
)

data class UpcomingPayoutEvent(
    val symbol: String,
    val name: String,
    val dateLabel: String, // e.g. "Jun 15"
    val daysAway: Int,
    val frequencyLabel: String,
    val estimatedPayoutUsd: Double,
    val annualYieldPct: Double
)

data class ExDividendAlertEvent(
    val symbol: String,
    val name: String,
    val sector: String,
    val exDivDateLabel: String, // e.g. "May 28"
    val daysUntilExDiv: Int,
    val payoutDateLabel: String, // e.g. "Jun 15"
    val estimatedPayoutUsd: Double,
    val annualYieldPct: Double,
    val frequencyLabel: String,
    val isHeldPosition: Boolean,
    val urgencyLabel: String
)

data class SectorConcentrationSlice(
    val sector: String,
    val valueUsd: Double,
    val weightPct: Double,
    val annualDividendUsd: Double,
    val dividendSharePct: Double,
    val weightedYieldPct: Double,
    val symbols: List<String>,
    val riskLevel: SectorRiskLevel
)

data class DripProjectionSummary(
    val horizonYears: Int,
    val startingCapitalUsd: Double,
    val extraContributionUsd: Double,
    val projectedEndBalanceDripUsd: Double,
    val projectedEndBalanceNoDripUsd: Double,
    val projectedAnnualIncomeDripUsd: Double,
    val projectedAnnualIncomeNoDripUsd: Double,
    val cumulativeDividendsDripUsd: Double
)

data class PortfolioDividendSummary(
    val totalHeldEquitiesValueUsd: Double,
    val dividendPayingValueUsd: Double,
    val heldStockEtfCount: Int,
    val dividendPayerCount: Int,
    val weightedYieldPct: Double,
    val payingOnlyYieldPct: Double,
    val totalAnnualDividendUsd: Double,
    val totalQuarterlyAvgUsd: Double,
    val totalMonthlyAvgUsd: Double,
    val totalDailyAvgUsd: Double,
    val holdings: List<HeldDividendProjection>,
    val monthlySchedule: List<MonthlyPayoutPoint>,
    val upcomingPayouts: List<UpcomingPayoutEvent>,
    val nextPayoutEvent: UpcomingPayoutEvent?,
    val exDividendAlerts: List<ExDividendAlertEvent>,
    val sectorSlices: List<SectorConcentrationSlice>,
    val diversificationScore: Int,
    val concentrationWarning: String?,
    val dripProjection: DripProjectionSummary
)

enum class AllocatorStrategyMode(val label: String) {
    AUTO_UNDERWEIGHT("Auto-Target Underweight"),
    CUSTOM_OVERRIDES("Custom Overrides")
}

data class SectorTargetGap(
    val sector: String,
    val currentWeightPct: Double,
    val targetWeightPct: Double,
    val gapPct: Double,
    val recommendedSymbol: String,
    val recommendedName: String,
    val estimatedYieldPct: Double
)

data class ReinvestmentTargetAllocation(
    val symbol: String,
    val name: String,
    val sector: String,
    val targetWeightPct: Double,
    val allocatedUsd: Double,
    val estimatedPriceUsd: Double,
    val estimatedShares: Double,
    val annualYieldPct: Double,
    val projectedAnnualDividendUsd: Double,
    val currentSectorWeightPct: Double,
    val projectedSectorWeightPct: Double,
    val rationale: String
)

data class DividendReinvestmentPlan(
    val strategyMode: AllocatorStrategyMode,
    val totalReinvestUsd: Double,
    val allocations: List<ReinvestmentTargetAllocation>,
    val sectorGaps: List<SectorTargetGap>,
    val beforeDiversificationScore: Int,
    val afterDiversificationScore: Int,
    val diversificationDelta: Int,
    val projectedAnnualIncomeLiftUsd: Double,
    val postReinvestWeightedYieldPct: Double
)

object DividendCalculatorEngine {

    private val QUARTERLY_JAJO = listOf(1, 4, 7, 10)
    private val QUARTERLY_FMAN = listOf(2, 5, 8, 11)
    private val QUARTERLY_MJSD = listOf(3, 6, 9, 12)
    private val ALL_MONTHS = (1..12).toList()

    /**
     * Curated dividend yield, sector, ex-dividend lead time & payout calendar catalog
     * for all built-in stocks/ETFs plus popular income equities and ETFs.
     */
    val PROFILES: Map<String, DividendProfile> = listOf(
        // Built-in MarketCatalog Stocks & ETFs
        DividendProfile("AAPL", "Apple Inc.", 0.48, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 15, 4.5, "Technology", 10),
        DividendProfile("NVDA", "NVIDIA Corp.", 0.03, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 26, 12.0, "Technology", 18),
        DividendProfile("MSFT", "Microsoft Corp.", 0.78, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 12, 10.0, "Technology", 22),
        DividendProfile("GOOGL", "Alphabet Inc.", 0.46, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 16, 6.0, "Technology", 10),
        DividendProfile("AMZN", "Amazon.com Inc.", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Consumer Discretionary", 15),
        DividendProfile("META", "Meta Platforms", 0.34, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 26, 6.0, "Technology", 12),
        DividendProfile("TSLA", "Tesla Inc.", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Consumer Discretionary", 15),
        DividendProfile("AMD", "Advanced Micro Devices", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Technology", 15),
        DividendProfile("PLTR", "Palantir Technologies", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Technology", 15),
        DividendProfile("JPM", "JPMorgan Chase", 2.15, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 30, 8.2, "Financials", 24),
        DividendProfile("V", "Visa Inc.", 0.76, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 3, 14.5, "Financials", 20),
        DividendProfile("UNH", "UnitedHealth Group", 1.58, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 18, 12.8, "Healthcare", 11),
        DividendProfile("BRK-B", "Berkshire Hathaway", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Financials", 15),
        DividendProfile("XOM", "Exxon Mobil Corp.", 3.35, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 10, 3.8, "Energy", 25),
        DividendProfile("COST", "Costco Wholesale", 0.52, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 16, 11.5, "Consumer Staples", 14),
        DividendProfile("WMT", "Walmart Inc.", 0.96, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 6, 5.2, "Consumer Staples", 21),
        DividendProfile("SPY", "SPDR S&P 500 ETF", 1.24, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 28, 6.1, "Broad Market ETF", 38),
        DividendProfile("QQQ", "Invesco QQQ Trust", 0.60, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 28, 7.5, "Broad Market ETF", 35),
        DividendProfile("IWM", "iShares Russell 2000", 1.18, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 24, 4.4, "Broad Market ETF", 7),
        DividendProfile("GLD", "SPDR Gold Shares", 0.0, DividendFrequency.NONE, emptyList(), 15, 0.0, "Commodities", 15),

        // Popular Income Stocks & ETFs
        DividendProfile("SCHD", "Schwab US Dividend Equity ETF", 3.55, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 25, 10.5, "Dividend ETF", 6),
        DividendProfile("VOO", "Vanguard S&P 500 ETF", 1.28, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 28, 6.2, "Broad Market ETF", 5),
        DividendProfile("VTI", "Vanguard Total Stock Market", 1.32, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 28, 6.0, "Broad Market ETF", 5),
        DividendProfile("VYM", "Vanguard High Dividend Yield", 2.85, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 24, 5.8, "Dividend ETF", 5),
        DividendProfile("JEPI", "JPMorgan Equity Premium Income", 7.40, DividendFrequency.MONTHLY, ALL_MONTHS, 5, 2.5, "Income ETF", 4),
        DividendProfile("JEPQ", "JPMorgan Nasdaq Equity Premium", 9.10, DividendFrequency.MONTHLY, ALL_MONTHS, 5, 2.5, "Income ETF", 4),
        DividendProfile("O", "Realty Income Corp.", 5.65, DividendFrequency.MONTHLY, ALL_MONTHS, 15, 3.6, "Real Estate", 14),
        DividendProfile("KO", "Coca-Cola Co.", 3.05, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 1, 4.2, "Consumer Staples", 16),
        DividendProfile("PG", "Procter & Gamble", 2.40, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 15, 5.8, "Consumer Staples", 24),
        DividendProfile("JNJ", "Johnson & Johnson", 3.15, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 10, 5.5, "Healthcare", 14),
        DividendProfile("ABBV", "AbbVie Inc.", 3.45, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 15, 7.2, "Healthcare", 30),
        DividendProfile("CVX", "Chevron Corp.", 4.25, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 10, 6.0, "Energy", 22),
        DividendProfile("HD", "Home Depot Inc.", 2.35, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 20, 9.5, "Consumer Discretionary", 14),
        DividendProfile("PEP", "PepsiCo Inc.", 3.35, DividendFrequency.QUARTERLY, QUARTERLY_JAJO, 7, 7.0, "Consumer Staples", 28),
        DividendProfile("T", "AT&T Inc.", 5.10, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 1, 1.0, "Telecom", 21),
        DividendProfile("VZ", "Verizon Communications", 6.25, DividendFrequency.QUARTERLY, QUARTERLY_FMAN, 1, 2.0, "Telecom", 21),
        DividendProfile("AVGO", "Broadcom Inc.", 1.35, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 28, 12.0, "Technology", 9),
        DividendProfile("MCD", "McDonald's Corp.", 2.30, DividendFrequency.QUARTERLY, QUARTERLY_MJSD, 16, 7.5, "Consumer Discretionary", 14),
        DividendProfile("TLT", "iShares 20+ Year Treasury ETF", 4.10, DividendFrequency.MONTHLY, ALL_MONTHS, 6, 1.0, "Fixed Income", 5),
        DividendProfile("BND", "Vanguard Total Bond Market ETF", 3.85, DividendFrequency.MONTHLY, ALL_MONTHS, 5, 1.0, "Fixed Income", 4)
    ).associateBy { it.symbol }

    val WHAT_IF_PRESET_SYMBOLS = listOf("SPY", "SCHD", "JPM", "XOM", "O", "JEPI", "AAPL", "MSFT")

    fun lookupProfile(symbol: String, fallbackName: String = symbol, fallbackSector: String = "Equities"): DividendProfile {
        val clean = symbol.trim().uppercase(Locale.US)
        PROFILES[clean]?.let { return it }
        val normalizedSector = normalizeSectorLabel(fallbackSector)
        return DividendProfile(
            symbol = clean,
            name = fallbackName.ifBlank { clean },
            annualYieldPct = 0.0,
            frequency = DividendFrequency.NONE,
            payoutMonths = emptyList(),
            typicalPayDay = 15,
            dividendGrowth5YrPct = 4.0,
            sector = normalizedSector,
            exDivLeadDays = 18
        )
    }

    private fun normalizeSectorLabel(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return "Equities"
        return when {
            clean.contains("TECH", ignoreCase = true) || clean.contains("AI", ignoreCase = true) -> "Technology"
            clean.contains("ETF", ignoreCase = true) -> "Broad Market ETF"
            clean.contains("FIN", ignoreCase = true) || clean.contains("BANK", ignoreCase = true) -> "Financials"
            clean.contains("HEALTH", ignoreCase = true) -> "Healthcare"
            clean.contains("ENERGY", ignoreCase = true) -> "Energy"
            clean.contains("REIT", ignoreCase = true) || clean.contains("REAL ESTATE", ignoreCase = true) -> "Real Estate"
            clean.contains("CONSUMER", ignoreCase = true) -> "Consumer Staples"
            else -> clean.lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    /**
     * Calculates the portfolio dividend yield, annual/quarterly/monthly income,
     * 12-month payout calendar, upcoming payout events, ex-dividend cutoff alerts,
     * sector & dividend concentration heatmap slices, and DRIP projection for
     * held stocks and ETFs (crypto positions are excluded).
     */
    fun calculatePortfolioDividends(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        customYieldOverrides: Map<String, Double> = emptyMap(),
        extraInvestmentUsd: Double = 0.0,
        dripHorizonYears: Int = 5,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PortfolioDividendSummary {
        val heldEquities = positions.filter { pos ->
            pos.quantity > 0.0 && !MarketCatalog.isCryptoSymbol(pos.symbol)
        }

        val calNow = Calendar.getInstance(Locale.US).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthShortFmt = SimpleDateFormat("MMM", Locale.US)
        val dateShortFmt = SimpleDateFormat("MMM d", Locale.US)

        val projections = mutableListOf<HeldDividendProjection>()
        val exDivAlerts = mutableListOf<ExDividendAlertEvent>()
        var totalEquitiesValue = 0.0
        var dividendPayingValue = 0.0
        var totalAnnualDividend = 0.0
        var weightedGrowthSum = 0.0

        for (pos in heldEquities) {
            val sym = pos.symbol.trim().uppercase(Locale.US)
            val livePrice = quotesMap[sym]?.priceUsd?.takeIf { it > 0.0 }
                ?: pos.entryPriceUsd.takeIf { it > 0.0 }
                ?: 0.0
            if (livePrice <= 0.0) continue

            val positionValue = pos.quantity * livePrice
            totalEquitiesValue += positionValue

            val baseProfile = lookupProfile(sym, pos.name, pos.category)
            val customOverride = customYieldOverrides[sym]
            val effectiveYieldPct = (customOverride ?: baseProfile.annualYieldPct).coerceIn(0.0, 50.0)
            val effectiveFrequency = when {
                effectiveYieldPct <= 0.0 -> DividendFrequency.NONE
                baseProfile.frequency != DividendFrequency.NONE -> baseProfile.frequency
                else -> DividendFrequency.QUARTERLY
            }
            val effectiveMonths = when {
                effectiveYieldPct <= 0.0 -> emptyList()
                baseProfile.payoutMonths.isNotEmpty() -> baseProfile.payoutMonths
                else -> QUARTERLY_MJSD
            }

            val annualDivUsd = positionValue * (effectiveYieldPct / 100.0)
            val annualDivPerShare = livePrice * (effectiveYieldPct / 100.0)
            val payoutsCount = max(1, effectiveFrequency.payoutsPerYear)
            val perPayoutUsd = if (effectiveYieldPct > 0.0) annualDivUsd / payoutsCount else 0.0

            if (effectiveYieldPct > 0.0) {
                dividendPayingValue += positionValue
                totalAnnualDividend += annualDivUsd
                weightedGrowthSum += annualDivUsd * baseProfile.dividendGrowth5YrPct
            }

            val nextDateInfo = computeNextPayoutDate(
                nowCal = calNow,
                payoutMonths = effectiveMonths,
                typicalPayDay = baseProfile.typicalPayDay,
                dateFmt = dateShortFmt
            )
            val nextExDivInfo = computeNextExDividendDate(
                nowCal = calNow,
                payoutMonths = effectiveMonths,
                typicalPayDay = baseProfile.typicalPayDay,
                exDivLeadDays = baseProfile.exDivLeadDays,
                dateFmt = dateShortFmt
            )

            if (effectiveYieldPct > 0.0 && nextExDivInfo.exDivDaysAway >= 0) {
                exDivAlerts.add(
                    ExDividendAlertEvent(
                        symbol = sym,
                        name = pos.name.ifBlank { baseProfile.name },
                        sector = baseProfile.sector,
                        exDivDateLabel = nextExDivInfo.exDivDateLabel,
                        daysUntilExDiv = nextExDivInfo.exDivDaysAway,
                        payoutDateLabel = nextExDivInfo.linkedPayoutDateLabel,
                        estimatedPayoutUsd = round2(perPayoutUsd),
                        annualYieldPct = round2(effectiveYieldPct),
                        frequencyLabel = effectiveFrequency.label,
                        isHeldPosition = true,
                        urgencyLabel = classifyExDivUrgency(nextExDivInfo.exDivDaysAway)
                    )
                )
            }

            projections.add(
                HeldDividendProjection(
                    symbol = sym,
                    name = pos.name.ifBlank { baseProfile.name },
                    sector = baseProfile.sector,
                    shares = pos.quantity,
                    currentPriceUsd = livePrice,
                    positionValueUsd = round2(positionValue),
                    annualYieldPct = round2(effectiveYieldPct),
                    annualDividendPerShareUsd = round4(annualDivPerShare),
                    frequency = effectiveFrequency,
                    payoutMonths = effectiveMonths,
                    estimatedAnnualUsd = round2(annualDivUsd),
                    estimatedPerPayoutUsd = round2(perPayoutUsd),
                    nextPayoutDateLabel = nextDateInfo.first,
                    nextPayoutDaysAway = nextDateInfo.second,
                    nextExDivDateLabel = nextExDivInfo.exDivDateLabel,
                    nextExDivDaysAway = nextExDivInfo.exDivDaysAway,
                    isCustomYield = customOverride != null
                )
            )
        }

        // Build 12-month forward payout calendar starting from current calendar month
        val startYear = calNow.get(Calendar.YEAR)
        val startMonth0 = calNow.get(Calendar.MONTH) // 0..11
        val monthlyPoints = (0 until 12).map { offset ->
            val iterCal = Calendar.getInstance(Locale.US).apply {
                clear()
                set(Calendar.YEAR, startYear)
                set(Calendar.MONTH, startMonth0 + offset)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val calMonth1 = iterCal.get(Calendar.MONTH) + 1 // 1..12
            val calYear = iterCal.get(Calendar.YEAR)
            var monthTotal = 0.0
            val payers = mutableListOf<String>()
            for (proj in projections) {
                if (proj.estimatedPerPayoutUsd > 0.0 && calMonth1 in proj.payoutMonths) {
                    monthTotal += proj.estimatedPerPayoutUsd
                    payers.add(proj.symbol)
                }
            }
            MonthlyPayoutPoint(
                calendarMonth = calMonth1,
                calendarYear = calYear,
                monthShortLabel = monthShortFmt.format(iterCal.time),
                totalPayoutUsd = round2(monthTotal),
                payingSymbols = payers
            )
        }

        val upcomingEvents = projections
            .filter { it.estimatedPerPayoutUsd > 0.0 && it.nextPayoutDaysAway >= 0 }
            .sortedBy { it.nextPayoutDaysAway }
            .map { proj ->
                UpcomingPayoutEvent(
                    symbol = proj.symbol,
                    name = proj.name,
                    dateLabel = proj.nextPayoutDateLabel,
                    daysAway = proj.nextPayoutDaysAway,
                    frequencyLabel = proj.frequency.label,
                    estimatedPayoutUsd = proj.estimatedPerPayoutUsd,
                    annualYieldPct = proj.annualYieldPct
                )
            }

        // Build Sector & Dividend Concentration Heatmap Slices
        val sectorGrouped = projections.groupBy { it.sector }
        val sectorSlices = sectorGrouped.map { (sectorName, items) ->
            val secValue = items.sumOf { it.positionValueUsd }
            val secDiv = items.sumOf { it.estimatedAnnualUsd }
            val weightPct = if (totalEquitiesValue > 0.0) (secValue / totalEquitiesValue) * 100.0 else 0.0
            val divSharePct = if (totalAnnualDividend > 0.0) (secDiv / totalAnnualDividend) * 100.0 else 0.0
            val secYieldPct = if (secValue > 0.0) (secDiv / secValue) * 100.0 else 0.0
            val riskLevel = when {
                weightPct >= 40.0 || (totalAnnualDividend > 0.0 && divSharePct >= 50.0) -> SectorRiskLevel.CONCENTRATED
                weightPct >= 25.0 || (totalAnnualDividend > 0.0 && divSharePct >= 35.0) -> SectorRiskLevel.ELEVATED
                else -> SectorRiskLevel.BALANCED
            }
            SectorConcentrationSlice(
                sector = sectorName,
                valueUsd = round2(secValue),
                weightPct = round2(weightPct),
                annualDividendUsd = round2(secDiv),
                dividendSharePct = round2(divSharePct),
                weightedYieldPct = round2(secYieldPct),
                symbols = items.sortedByDescending { it.positionValueUsd }.map { it.symbol },
                riskLevel = riskLevel
            )
        }.sortedByDescending { it.weightPct }

        val diversificationScore = computeDiversificationScore(sectorSlices)
        val concentrationWarning = buildConcentrationWarning(sectorSlices, totalAnnualDividend)

        val weightedYieldPct = if (totalEquitiesValue > 0.0) {
            (totalAnnualDividend / totalEquitiesValue) * 100.0
        } else 0.0
        val payingOnlyYieldPct = if (dividendPayingValue > 0.0) {
            (totalAnnualDividend / dividendPayingValue) * 100.0
        } else 0.0

        val avgDivGrowthPct = if (totalAnnualDividend > 0.0) {
            (weightedGrowthSum / totalAnnualDividend).coerceIn(0.0, 15.0)
        } else 5.0

        val dripSummary = computeDripProjection(
            startingCapitalUsd = totalEquitiesValue,
            extraContributionUsd = max(0.0, extraInvestmentUsd),
            annualYieldPct = weightedYieldPct,
            dividendGrowthRatePct = avgDivGrowthPct,
            horizonYears = dripHorizonYears.coerceIn(1, 30)
        )

        val sortedHoldings = projections.sortedWith(
            compareByDescending<HeldDividendProjection> { it.estimatedAnnualUsd }
                .thenByDescending { it.positionValueUsd }
        )

        val sortedExDivAlerts = exDivAlerts.sortedBy { it.daysUntilExDiv }

        return PortfolioDividendSummary(
            totalHeldEquitiesValueUsd = round2(totalEquitiesValue),
            dividendPayingValueUsd = round2(dividendPayingValue),
            heldStockEtfCount = projections.size,
            dividendPayerCount = projections.count { it.annualYieldPct > 0.0 },
            weightedYieldPct = round2(weightedYieldPct),
            payingOnlyYieldPct = round2(payingOnlyYieldPct),
            totalAnnualDividendUsd = round2(totalAnnualDividend),
            totalQuarterlyAvgUsd = round2(totalAnnualDividend / 4.0),
            totalMonthlyAvgUsd = round2(totalAnnualDividend / 12.0),
            totalDailyAvgUsd = round2(totalAnnualDividend / 365.0),
            holdings = sortedHoldings,
            monthlySchedule = monthlyPoints,
            upcomingPayouts = upcomingEvents,
            nextPayoutEvent = upcomingEvents.firstOrNull(),
            exDividendAlerts = sortedExDivAlerts,
            sectorSlices = sectorSlices,
            diversificationScore = diversificationScore,
            concentrationWarning = concentrationWarning,
            dripProjection = dripSummary
        )
    }

    /**
     * Scans all catalog dividend payers (marking currently held positions) and returns
     * the soonest upcoming Ex-Dividend cutoff dates so both the Portfolio tab and
     * Deep Learning Agent radar always know upcoming cutoff windows.
     */
    fun upcomingMarketExDividendAlerts(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        limit: Int = 8,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<ExDividendAlertEvent> {
        val calNow = Calendar.getInstance(Locale.US).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dateShortFmt = SimpleDateFormat("MMM d", Locale.US)
        val heldMap = positions
            .filter { it.quantity > 0.0 && !MarketCatalog.isCryptoSymbol(it.symbol) }
            .associateBy { it.symbol.trim().uppercase(Locale.US) }

        val events = mutableListOf<ExDividendAlertEvent>()
        for (profile in PROFILES.values) {
            if (profile.annualYieldPct <= 0.0 || profile.payoutMonths.isEmpty()) continue
            val exInfo = computeNextExDividendDate(
                nowCal = calNow,
                payoutMonths = profile.payoutMonths,
                typicalPayDay = profile.typicalPayDay,
                exDivLeadDays = profile.exDivLeadDays,
                dateFmt = dateShortFmt
            )
            if (exInfo.exDivDaysAway < 0) continue

            val heldPos = heldMap[profile.symbol]
            val livePx = quotesMap[profile.symbol]?.priceUsd?.takeIf { it > 0.0 }
                ?: heldPos?.entryPriceUsd?.takeIf { it > 0.0 }
                ?: 0.0
            val estPerPayout = if (heldPos != null && livePx > 0.0) {
                val annualUsd = (heldPos.quantity * livePx) * (profile.annualYieldPct / 100.0)
                annualUsd / max(1, profile.frequency.payoutsPerYear)
            } else {
                0.0
            }

            events.add(
                ExDividendAlertEvent(
                    symbol = profile.symbol,
                    name = profile.name,
                    sector = profile.sector,
                    exDivDateLabel = exInfo.exDivDateLabel,
                    daysUntilExDiv = exInfo.exDivDaysAway,
                    payoutDateLabel = exInfo.linkedPayoutDateLabel,
                    estimatedPayoutUsd = round2(estPerPayout),
                    annualYieldPct = round2(profile.annualYieldPct),
                    frequencyLabel = profile.frequency.label,
                    isHeldPosition = heldPos != null,
                    urgencyLabel = classifyExDivUrgency(exInfo.exDivDaysAway)
                )
            )
        }

        return events
            .sortedWith(
                compareBy<ExDividendAlertEvent> { it.daysUntilExDiv }
                    .thenByDescending { it.isHeldPosition }
                    .thenByDescending { it.annualYieldPct }
            )
            .take(limit)
    }

    /**
     * Simulates a single-stock/ETF dividend projection (used for What-If mode or when
     * no stocks/ETFs are currently held).
     */
    fun simulateWhatIfStock(
        symbol: String,
        investmentUsd: Double,
        priceUsd: Double,
        customYieldPct: Double? = null,
        dripHorizonYears: Int = 5,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PortfolioDividendSummary {
        val cleanSym = symbol.trim().uppercase(Locale.US)
        val profile = lookupProfile(cleanSym)
        val safePrice = priceUsd.takeIf { it > 0.0 } ?: 100.0
        val safeInvest = max(0.0, investmentUsd)
        val syntheticPos = PortfolioPosition(
            symbol = cleanSym,
            name = profile.name,
            category = profile.sector,
            quantity = if (safePrice > 0.0) safeInvest / safePrice else 0.0,
            entryPriceUsd = safePrice
        )
        val syntheticQuotes = mapOf(
            cleanSym to MarketQuoteSummary(
                symbol = cleanSym,
                name = profile.name,
                category = profile.sector,
                priceUsd = safePrice,
                change24hPct = 0.0,
                intervalMinutes = 1,
                sourceName = "Catalog",
                marketOpen = true,
                ema12 = safePrice,
                ema26 = safePrice,
                sma50 = safePrice,
                rsi14 = 50.0,
                macd = 0.0,
                macdSignal = 0.0,
                macdHist = 0.0,
                volumeRatio = 1.0,
                dayHighUsd = safePrice,
                dayLowUsd = safePrice,
                recentCandles = emptyList(),
                minuteSeries = emptyList(),
                fiveMinBars = emptyList(),
                provenanceStatus = QuoteProvenanceStatus.SIMULATED,
                isSimulated = true
            )
        )
        val overrides = if (customYieldPct != null) mapOf(cleanSym to customYieldPct) else emptyMap()
        return calculatePortfolioDividends(
            positions = listOf(syntheticPos),
            quotesMap = syntheticQuotes,
            customYieldOverrides = overrides,
            extraInvestmentUsd = 0.0,
            dripHorizonYears = dripHorizonYears,
            nowEpochMs = nowEpochMs
        )
    }

    /**
     * Computes quarterly-compounded DRIP vs cash-payout projection over [horizonYears].
     */
    fun computeDripProjection(
        startingCapitalUsd: Double,
        extraContributionUsd: Double,
        annualYieldPct: Double,
        dividendGrowthRatePct: Double = 5.0,
        horizonYears: Int = 5
    ): DripProjectionSummary {
        val baseCap = max(0.0, startingCapitalUsd + extraContributionUsd)
        val safeYieldRate = (annualYieldPct / 100.0).coerceIn(0.0, 0.50)
        val safeGrowthRate = (dividendGrowthRatePct / 100.0).coerceIn(0.0, 0.20)
        val years = horizonYears.coerceIn(1, 30)

        if (baseCap <= 0.0 || safeYieldRate <= 0.0) {
            return DripProjectionSummary(
                horizonYears = years,
                startingCapitalUsd = round2(startingCapitalUsd),
                extraContributionUsd = round2(extraContributionUsd),
                projectedEndBalanceDripUsd = round2(baseCap),
                projectedEndBalanceNoDripUsd = round2(baseCap),
                projectedAnnualIncomeDripUsd = 0.0,
                projectedAnnualIncomeNoDripUsd = 0.0,
                cumulativeDividendsDripUsd = 0.0
            )
        }

        // Quarterly compounding with modest dividend-per-share growth
        var dripCapital = baseCap
        var cumulativeDripDivs = 0.0
        for (yr in 0 until years) {
            val yearYield = (safeYieldRate * (1.0 + safeGrowthRate).pow(yr.toDouble())).coerceAtMost(0.50)
            val quarterlyRate = yearYield / 4.0
            repeat(4) {
                val qDiv = dripCapital * quarterlyRate
                cumulativeDripDivs += qDiv
                dripCapital += qDiv
            }
        }
        val finalYieldRate = (safeYieldRate * (1.0 + safeGrowthRate).pow(years.toDouble())).coerceAtMost(0.50)
        val annualIncomeDrip = dripCapital * finalYieldRate
        val annualIncomeNoDrip = baseCap * finalYieldRate

        return DripProjectionSummary(
            horizonYears = years,
            startingCapitalUsd = round2(startingCapitalUsd),
            extraContributionUsd = round2(extraContributionUsd),
            projectedEndBalanceDripUsd = round2(dripCapital),
            projectedEndBalanceNoDripUsd = round2(baseCap),
            projectedAnnualIncomeDripUsd = round2(annualIncomeDrip),
            projectedAnnualIncomeNoDripUsd = round2(annualIncomeNoDrip),
            cumulativeDividendsDripUsd = round2(cumulativeDripDivs)
        )
    }

    private fun computeDiversificationScore(slices: List<SectorConcentrationSlice>): Int {
        if (slices.isEmpty()) return 0
        if (slices.size == 1) return 20
        // Herfindahl-Hirschman Index (HHI) on weight fractions (0..1)
        val hhi = slices.sumOf { (it.weightPct / 100.0).pow(2.0) }
        // Effective number of sectors = 1 / HHI; scale cleanly to 0..100
        val normalized = ((1.0 - hhi) / 0.85).coerceIn(0.0, 1.0)
        return (normalized * 100.0).roundToInt().coerceIn(10, 100)
    }

    private fun buildConcentrationWarning(
        slices: List<SectorConcentrationSlice>,
        totalAnnualDividendUsd: Double
    ): String? {
        if (slices.isEmpty()) return null
        val topByWeight = slices.maxByOrNull { it.weightPct }
        val topByDiv = if (totalAnnualDividendUsd > 0.0) slices.maxByOrNull { it.dividendSharePct } else null
        return when {
            topByWeight != null && topByWeight.weightPct >= 40.0 ->
                "High Sector Concentration: ${topByWeight.sector} represents ${String.format(Locale.US, "%.1f", topByWeight.weightPct)}% of equity capital. Consider diversifying across additional sectors."
            topByDiv != null && topByDiv.dividendSharePct >= 50.0 ->
                "Dividend Concentration Alert: ${topByDiv.sector} generates ${String.format(Locale.US, "%.1f", topByDiv.dividendSharePct)}% of your dividend stream."
            topByWeight != null && topByWeight.weightPct >= 25.0 ->
                "Elevated Exposure: ${topByWeight.sector} is ${String.format(Locale.US, "%.1f", topByWeight.weightPct)}% of held equities — monitor balance."
            else -> null
        }
    }

    private fun classifyExDivUrgency(daysUntilExDiv: Int): String = when {
        daysUntilExDiv == 0 -> "CUTOFF TODAY"
        daysUntilExDiv <= 7 -> "URGENT (${daysUntilExDiv}D)"
        daysUntilExDiv <= 14 -> "SOON (${daysUntilExDiv}D)"
        else -> "IN ${daysUntilExDiv}D"
    }

    private data class ExDivDateCalc(
        val exDivDateLabel: String,
        val exDivDaysAway: Int,
        val linkedPayoutDateLabel: String
    )

    private fun computeNextExDividendDate(
        nowCal: Calendar,
        payoutMonths: List<Int>,
        typicalPayDay: Int,
        exDivLeadDays: Int,
        dateFmt: SimpleDateFormat
    ): ExDivDateCalc {
        if (payoutMonths.isEmpty()) return ExDivDateCalc("None", -1, "None")
        val nowMs = nowCal.timeInMillis
        val curYear = nowCal.get(Calendar.YEAR)
        val safeDay = typicalPayDay.coerceIn(1, 28)
        val safeLead = exDivLeadDays.coerceIn(3, 45)

        var bestExCal: Calendar? = null
        var bestPayCal: Calendar? = null
        var bestDiffDays = Int.MAX_VALUE

        for (yearOffset in 0..1) {
            val yr = curYear + yearOffset
            for (m in payoutMonths) {
                val payCal = Calendar.getInstance(Locale.US).apply {
                    clear()
                    set(Calendar.YEAR, yr)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, safeDay)
                }
                val exCal = (payCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -safeLead)
                }
                val diffMs = exCal.timeInMillis - nowMs
                if (diffMs >= 0L) {
                    val diffDays = (diffMs / 86_400_000L).toInt()
                    if (diffDays < bestDiffDays) {
                        bestDiffDays = diffDays
                        bestExCal = exCal
                        bestPayCal = payCal
                    }
                }
            }
        }

        return if (bestExCal != null && bestPayCal != null) {
            ExDivDateCalc(
                exDivDateLabel = dateFmt.format(bestExCal.time),
                exDivDaysAway = bestDiffDays,
                linkedPayoutDateLabel = dateFmt.format(bestPayCal.time)
            )
        } else {
            ExDivDateCalc("TBD", -1, "TBD")
        }
    }

    private fun computeNextPayoutDate(
        nowCal: Calendar,
        payoutMonths: List<Int>,
        typicalPayDay: Int,
        dateFmt: SimpleDateFormat
    ): Pair<String, Int> {
        if (payoutMonths.isEmpty()) return "None" to -1
        val nowMs = nowCal.timeInMillis
        val curYear = nowCal.get(Calendar.YEAR)
        val safeDay = typicalPayDay.coerceIn(1, 28)

        var bestCal: Calendar? = null
        var bestDiffDays = Int.MAX_VALUE

        for (yearOffset in 0..1) {
            val yr = curYear + yearOffset
            for (m in payoutMonths) {
                val cand = Calendar.getInstance(Locale.US).apply {
                    clear()
                    set(Calendar.YEAR, yr)
                    set(Calendar.MONTH, m - 1)
                    set(Calendar.DAY_OF_MONTH, safeDay)
                }
                val diffMs = cand.timeInMillis - nowMs
                if (diffMs >= 0L) {
                    val diffDays = (diffMs / 86_400_000L).toInt()
                    if (diffDays < bestDiffDays) {
                        bestDiffDays = diffDays
                        bestCal = cand
                    }
                }
            }
        }
        return if (bestCal != null) {
            dateFmt.format(bestCal.time) to bestDiffDays
        } else {
            "TBD" to -1
        }
    }

    private val CORE_DIVIDEND_SECTOR_TARGETS: List<Pair<String, String>> = listOf(
        "Dividend ETF" to "SCHD",
        "Real Estate" to "O",
        "Healthcare" to "ABBV",
        "Consumer Staples" to "KO",
        "Energy" to "XOM",
        "Financials" to "JPM",
        "Fixed Income" to "BND",
        "Technology" to "MSFT"
    )

    private val REFERENCE_INCOME_PRICES_USD: Map<String, Double> = mapOf(
        "SCHD" to 82.0,
        "O" to 56.0,
        "ABBV" to 192.0,
        "KO" to 68.0,
        "BND" to 73.0,
        "VYM" to 128.0,
        "JEPI" to 57.0,
        "JEPQ" to 54.0,
        "VZ" to 41.0,
        "CVX" to 156.0,
        "PG" to 168.0,
        "JNJ" to 155.0
    )

    private fun resolveReferencePriceUsd(
        symbol: String,
        quotesMap: Map<String, MarketQuoteSummary>,
        positions: List<PortfolioPosition>
    ): Double {
        val clean = symbol.trim().uppercase(Locale.US)
        quotesMap[clean]?.priceUsd?.takeIf { it > 0.0 }?.let { return it }
        positions.firstOrNull { it.symbol.equals(clean, ignoreCase = true) }
            ?.entryPriceUsd?.takeIf { it > 0.0 }?.let { return it }
        REFERENCE_INCOME_PRICES_USD[clean]?.let { return it }
        return MarketCatalog.getBaselinePrice(clean).takeIf { it > 0.0 } ?: 100.0
    }

    /**
     * Computes a Dividend Reinvestment Target Allocation Plan that either automatically targets
     * underweight portfolio sectors (ranked by target gap vs. equal diversification + dividend yield)
     * or normalizes user-specified sector/ticker custom percentage overrides to 100%.
     */
    fun computeDividendReinvestmentPlan(
        positions: List<PortfolioPosition>,
        quotesMap: Map<String, MarketQuoteSummary>,
        totalReinvestUsd: Double,
        strategyMode: AllocatorStrategyMode = AllocatorStrategyMode.AUTO_UNDERWEIGHT,
        customWeightOverrides: Map<String, Double> = emptyMap(),
        customYieldOverrides: Map<String, Double> = emptyMap()
    ): DividendReinvestmentPlan {
        val safeReinvest = max(0.0, totalReinvestUsd)
        val beforeSummary = calculatePortfolioDividends(
            positions = positions,
            quotesMap = quotesMap,
            customYieldOverrides = customYieldOverrides
        )
        val beforeSliceBySector = beforeSummary.sectorSlices.associateBy { it.sector }
        val targetEqualPct = 100.0 / CORE_DIVIDEND_SECTOR_TARGETS.size.toDouble()

        val sectorGaps = CORE_DIVIDEND_SECTOR_TARGETS.map { (sector, defaultSym) ->
            val slice = beforeSliceBySector[sector]
            val currentPct = slice?.weightPct ?: 0.0
            val gapPct = round2(targetEqualPct - currentPct)

            // Prefer an already-held dividend payer in that sector if one yields >= 2%, else canonical anchor
            val heldDividendLeader = beforeSummary.holdings
                .filter { it.sector == sector && it.annualYieldPct >= 2.0 }
                .maxByOrNull { it.annualYieldPct }
            val chosenSym = heldDividendLeader?.symbol ?: defaultSym
            val profile = lookupProfile(chosenSym)
            val effYield = customYieldOverrides[chosenSym] ?: profile.annualYieldPct

            SectorTargetGap(
                sector = sector,
                currentWeightPct = round2(currentPct),
                targetWeightPct = round2(targetEqualPct),
                gapPct = gapPct,
                recommendedSymbol = chosenSym,
                recommendedName = profile.name,
                estimatedYieldPct = round2(effYield)
            )
        }.sortedWith(
            compareByDescending<SectorTargetGap> { it.gapPct }
                .thenByDescending { it.estimatedYieldPct }
        )

        val candidateGaps = sectorGaps
            .filter { it.gapPct > 0.0 }
            .ifEmpty { sectorGaps }
            .take(5)

        val rawWeightsBySymbol = linkedMapOf<String, Double>()
        when (strategyMode) {
            AllocatorStrategyMode.AUTO_UNDERWEIGHT -> {
                for (gap in candidateGaps) {
                    val yieldBoost = 1.0 + (gap.estimatedYieldPct.coerceIn(0.0, 10.0) * 0.05)
                    val score = max(1.0, gap.gapPct) * yieldBoost
                    rawWeightsBySymbol[gap.recommendedSymbol] = score
                }
            }
            AllocatorStrategyMode.CUSTOM_OVERRIDES -> {
                for (gap in candidateGaps) {
                    val overrideVal = customWeightOverrides[gap.recommendedSymbol]
                    rawWeightsBySymbol[gap.recommendedSymbol] = max(0.0, overrideVal ?: max(1.0, gap.gapPct))
                }
                for ((sym, w) in customWeightOverrides) {
                    val cleanSym = sym.trim().uppercase(Locale.US)
                    if (cleanSym.isNotBlank() && cleanSym !in rawWeightsBySymbol && w > 0.0) {
                        rawWeightsBySymbol[cleanSym] = w
                    }
                }
                if (rawWeightsBySymbol.values.sum() <= 0.0) {
                    for (gap in candidateGaps) {
                        rawWeightsBySymbol[gap.recommendedSymbol] = 1.0
                    }
                }
            }
        }

        val totalRawWeight = rawWeightsBySymbol.values.sum().coerceAtLeast(1e-6)
        val activeSymbols = rawWeightsBySymbol.entries
            .filter { it.value > 0.0 }
            .ifEmpty { rawWeightsBySymbol.entries.take(1) }

        val allocationsDraft = mutableListOf<ReinvestmentTargetAllocation>()
        var remainingWeightPct = 100.0
        var remainingUsd = safeReinvest

        activeSymbols.forEachIndexed { idx, (sym, rawW) ->
            val isLast = idx == activeSymbols.lastIndex
            val pct = if (isLast) {
                round2(max(0.0, remainingWeightPct))
            } else {
                val p = round2((rawW / totalRawWeight) * 100.0)
                remainingWeightPct -= p
                p
            }
            val allocUsd = if (isLast) {
                round2(max(0.0, remainingUsd))
            } else {
                val u = round2(safeReinvest * (pct / 100.0))
                remainingUsd -= u
                u
            }
            val priceUsd = resolveReferencePriceUsd(sym, quotesMap, positions)
            val estShares = if (priceUsd > 0.0) round4(allocUsd / priceUsd) else 0.0
            val prof = lookupProfile(sym)
            val effYieldPct = customYieldOverrides[sym] ?: prof.annualYieldPct
            val annualDiv = round2(allocUsd * (effYieldPct / 100.0))
            val curSectorPct = beforeSliceBySector[prof.sector]?.weightPct ?: 0.0
            val gapInfo = sectorGaps.firstOrNull { it.sector == prof.sector }
            val rationale = if (strategyMode == AllocatorStrategyMode.AUTO_UNDERWEIGHT) {
                if ((gapInfo?.gapPct ?: 0.0) > 0.0) {
                    "Underweight ${prof.sector} (${"%.1f".format(Locale.US, curSectorPct)}% vs ${"%.1f".format(Locale.US, targetEqualPct)}% target)"
                } else {
                    "Yield-weighted ${prof.sector} anchor"
                }
            } else {
                "Custom target weight ${"%.0f".format(Locale.US, pct)}% in ${prof.sector}"
            }

            allocationsDraft.add(
                ReinvestmentTargetAllocation(
                    symbol = sym,
                    name = prof.name,
                    sector = prof.sector,
                    targetWeightPct = pct,
                    allocatedUsd = allocUsd,
                    estimatedPriceUsd = priceUsd,
                    estimatedShares = estShares,
                    annualYieldPct = round2(effYieldPct),
                    projectedAnnualDividendUsd = annualDiv,
                    currentSectorWeightPct = round2(curSectorPct),
                    projectedSectorWeightPct = round2(curSectorPct),
                    rationale = rationale
                )
            )
        }

        // Simulate post-reinvestment portfolio to measure diversification improvement & income lift
        val simulatedPosMap = positions
            .filter { it.quantity > 0.0 && !MarketCatalog.isCryptoSymbol(it.symbol) }
            .associateBy { it.symbol.trim().uppercase(Locale.US) }
            .toMutableMap()
        val simulatedQuotesMap = quotesMap.toMutableMap()

        for (alloc in allocationsDraft) {
            if (alloc.allocatedUsd <= 0.0 || alloc.estimatedShares <= 0.0) continue
            val existing = simulatedPosMap[alloc.symbol]
            val prevQty = existing?.quantity ?: 0.0
            val prevEntry = existing?.entryPriceUsd?.takeIf { it > 0.0 } ?: alloc.estimatedPriceUsd
            val newQty = prevQty + alloc.estimatedShares
            val avgEntry = ((prevQty * prevEntry) + (alloc.estimatedShares * alloc.estimatedPriceUsd)) / max(1e-8, newQty)
            simulatedPosMap[alloc.symbol] = (existing ?: PortfolioPosition(
                symbol = alloc.symbol,
                name = alloc.name,
                category = alloc.sector
            )).copy(quantity = newQty, entryPriceUsd = avgEntry)

            if (!simulatedQuotesMap.containsKey(alloc.symbol)) {
                simulatedQuotesMap[alloc.symbol] = MarketQuoteSummary(
                    symbol = alloc.symbol,
                    name = alloc.name,
                    category = alloc.sector,
                    priceUsd = alloc.estimatedPriceUsd,
                    change24hPct = 0.0,
                    intervalMinutes = 1,
                    sourceName = "Catalog",
                    marketOpen = true,
                    ema12 = alloc.estimatedPriceUsd,
                    ema26 = alloc.estimatedPriceUsd,
                    sma50 = alloc.estimatedPriceUsd,
                    rsi14 = 50.0,
                    macd = 0.0,
                    macdSignal = 0.0,
                    macdHist = 0.0,
                    volumeRatio = 1.0,
                    dayHighUsd = alloc.estimatedPriceUsd,
                    dayLowUsd = alloc.estimatedPriceUsd,
                    recentCandles = emptyList(),
                    minuteSeries = emptyList(),
                    fiveMinBars = emptyList(),
                    provenanceStatus = QuoteProvenanceStatus.SIMULATED,
                    isSimulated = true
                )
            }
        }

        val afterSummary = calculatePortfolioDividends(
            positions = simulatedPosMap.values.toList(),
            quotesMap = simulatedQuotesMap,
            customYieldOverrides = customYieldOverrides
        )
        val afterSliceBySector = afterSummary.sectorSlices.associateBy { it.sector }
        val finalAllocations = allocationsDraft.map { alloc ->
            alloc.copy(
                projectedSectorWeightPct = round2(afterSliceBySector[alloc.sector]?.weightPct ?: alloc.projectedSectorWeightPct)
            )
        }

        return DividendReinvestmentPlan(
            strategyMode = strategyMode,
            totalReinvestUsd = round2(safeReinvest),
            allocations = finalAllocations,
            sectorGaps = sectorGaps,
            beforeDiversificationScore = beforeSummary.diversificationScore,
            afterDiversificationScore = afterSummary.diversificationScore,
            diversificationDelta = afterSummary.diversificationScore - beforeSummary.diversificationScore,
            projectedAnnualIncomeLiftUsd = round2(afterSummary.totalAnnualDividendUsd - beforeSummary.totalAnnualDividendUsd),
            postReinvestWeightedYieldPct = afterSummary.weightedYieldPct
        )
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round4(v: Double): Double = (v * 10000.0).roundToInt() / 10000.0
}
