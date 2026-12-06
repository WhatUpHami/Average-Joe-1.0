package com.example.data

import kotlin.math.abs
import kotlin.math.roundToInt

data class SimpleAiOutlookSummary(
    val symbol: String,
    val actionCode: String, // BUY, SELL, HOLD
    val plainVerdict: String, // e.g., "GOOD TIME TO BUY", "TAKE PROFIT / SELL", "WAIT & WATCH"
    val confidencePct: Int,
    val confidenceLabel: String, // e.g., "High Confidence (78%)"
    val whatAiSees: String,
    val simplePlan: String,
    val shortTermSimple: String,
    val longTermSimple: String,
    val simpleWhyBullets: List<String>
)

object SimpleAiOutlookHelper {

    fun plainActionLabel(action: String): String {
        return when (action.uppercase().trim()) {
            "BUY", "SCALP_BUY" -> "GOOD TO BUY"
            "SELL", "TAKE_PROFIT" -> "TAKE PROFIT / SELL"
            else -> "WAIT & WATCH"
        }
    }

    fun confidenceWord(confPct: Int): String {
        return when {
            confPct >= 75 -> "Very Strong ($confPct%)"
            confPct >= 60 -> "Solid ($confPct%)"
            confPct >= 50 -> "Moderate ($confPct%)"
            else -> "Cautious ($confPct%)"
        }
    }

    /**
     * Converts any raw AI plan/reason string (which may contain RSI, EMA, MLP, R:R, Half-Kelly jargon)
     * into a clean, easy-to-read plain-English sentence.
     */
    fun simplifyRawAiText(
        rawText: String,
        action: String = "HOLD",
        symbol: String = "",
        rewardPct: Double = 0.0,
        riskPct: Double = 0.0
    ): String {
        val clean = rawText.trim()
        if (clean.isBlank() || clean.equals("Tap Ask AI for an instant risk/reward plan.", ignoreCase = true)) {
            return "Tap the AI button to get a simple plain-English buy, sell, or hold plan."
        }

        val actUpper = action.uppercase().trim()
        val hasHeavyJargon = clean.contains("MLP", ignoreCase = true) ||
            clean.contains("Half-Kelly", ignoreCase = true) ||
            clean.contains("SGD", ignoreCase = true) ||
            clean.contains("OHLCV", ignoreCase = true) ||
            clean.contains("P(Bull)", ignoreCase = true) ||
            clean.contains("EMA-12/26", ignoreCase = true)

        if (!hasHeavyJargon && clean.length <= 160) {
            return clean
                .replace("R:R", "Reward-to-Risk")
                .replace("TP ", "Profit Target ")
                .replace("Trail ", "Safety Stop ")
        }

        val targetNote = if (rewardPct > 0.0 && riskPct > 0.0) {
            " Target gain is +${"%.1f".format(rewardPct)}% with an automatic safety stop at -${"%.1f".format(riskPct)}%."
        } else {
            ""
        }

        val symPrefix = if (symbol.isNotBlank()) "$symbol: " else ""
        return when (actUpper) {
            "BUY", "SCALP_BUY" ->
                "${symPrefix}AI sees an upward trend with healthy buyer demand — good setup to buy.$targetNote"
            "SELL", "TAKE_PROFIT" ->
                "${symPrefix}AI sees momentum slowing down or a profit target reached — good time to lock in gains.$targetNote"
            else ->
                "${symPrefix}Price is moving sideways right now — AI recommends holding steady and waiting for a clearer trend.$targetNote"
        }
    }

    /**
     * Builds a complete, beginner-friendly plain-English outlook from DeepLearningTelemetry & MarketQuoteSummary.
     */
    fun buildFromTelemetry(
        symbol: String,
        telemetry: DeepLearningTelemetry?,
        quote: MarketQuoteSummary?,
        position: PortfolioPosition? = null
    ): SimpleAiOutlookSummary {
        val action = (telemetry?.neuralSignal ?: position?.aiAction ?: "HOLD").uppercase()
        val confPct = ((telemetry?.confidence ?: position?.aiConfidence ?: 0.55) * 100.0).roundToInt().coerceIn(35, 99)
        val verdict = plainActionLabel(action)
        val confLabel = confidenceWord(confPct)

        val estMove = telemetry?.predictedReturnPct ?: 0.0
        val tpPct = telemetry?.optimalTakeProfitPct ?: position?.aiRewardPct?.takeIf { it > 0.0 } ?: 3.5
        val stopPct = telemetry?.optimalTrailStopPct ?: position?.aiRiskPct?.takeIf { it > 0.0 } ?: 1.8
        val sugUsd = telemetry?.suggestedUsd ?: position?.aiSuggestedUsd ?: 0.0
        val stScore = telemetry?.shortTermScorePct ?: 55
        val ltScore = telemetry?.longTermScorePct ?: 55
        val stProj = telemetry?.projectedShortTermPct ?: estMove
        val ltProj = telemetry?.projectedLongTermPct ?: (estMove * 2.5)
        val rsi = quote?.rsi14 ?: 52.0
        val chg24h = quote?.change24hPct ?: 0.0
        val volRatio = quote?.volumeRatio ?: 1.0

        val whatAiSees = when (action) {
            "BUY" -> {
                val demandDesc = if (volRatio >= 1.15) "strong buyer activity" else "steady upward momentum"
                "$symbol looks ready to climb (+${"%.1f".format(abs(estMove).coerceAtLeast(0.4))}% expected near-term move) backed by $demandDesc."
            }
            "SELL" -> {
                "$symbol shows signs of cooling off or dipping (${"%+.1f".format(estMove)}% near-term outlook). Protecting your profit comes first."
            }
            else -> {
                "$symbol is in a wait-and-see zone right now. The AI doesn't see a big enough edge to risk new cash yet."
            }
        }

        val simplePlan = when (action) {
            "BUY" -> {
                val sizeStr = if (sugUsd >= 1.0) "Buy about $${"%.0f".format(sugUsd)}" else "Buy a small starter amount"
                "$sizeStr • Aim for +${"%.1f".format(tpPct)}% profit • Set Auto Safety Stop at -${"%.1f".format(stopPct)}%"
            }
            "SELL" -> {
                val heldQty = position?.quantity ?: 0.0
                if (heldQty > 0.0) {
                    "Sell part or all of your $symbol shares to lock in money, or tighten your safety stop to -${"%.1f".format(stopPct)}%."
                } else {
                    "Hold off on buying $symbol until the price stabilizes and starts trending back up."
                }
            }
            else -> {
                "No trade needed right now • Keep watching $symbol or keep your safety stop active at -${"%.1f".format(stopPct)}%."
            }
        }

        val shortTermSimple = when {
            stScore >= 62 -> "Positive ($stScore/100): Good chance of a quick bounce or climb (${"%+.1f".format(stProj)}%) over the next few hours to days."
            stScore <= 42 -> "Cautious ($stScore/100): Price could dip or chop around (${"%+.1f".format(stProj)}%) in the very short term."
            else -> "Steady ($stScore/100): Likely to trade mostly sideways (${"%+.1f".format(stProj)}%) in the near term."
        }

        val longTermSimple = when {
            ltScore >= 62 -> "Strong Growth ($ltScore/100): Larger multi-week trend points upward (${"%+.1f".format(ltProj)}% estimated potential)."
            ltScore <= 42 -> "Weak Trend ($ltScore/100): Longer-term trend is lagging behind top market leaders."
            else -> "Balanced ($ltScore/100): Holding its broader range (${"%+.1f".format(ltProj)}% multi-week outlook)."
        }

        val priceMoodBullet = when {
            chg24h >= 1.5 -> "24h Price Trend: Up ${"%+.1f".format(chg24h)}% today — buyers are in control."
            chg24h <= -1.5 -> "24h Price Trend: Down ${"%+.1f".format(chg24h)}% today — sellers are putting pressure on price."
            else -> "24h Price Trend: Quietly moving (${"%+.1f".format(chg24h)}%) without wild swings."
        }

        val priceLevelBullet = when {
            rsi <= 38.0 -> "Bargain Meter (RSI ${"%.0f".format(rsi)}): Oversold dip — recently dropped fast and could bounce back."
            rsi >= 70.0 -> "Bargain Meter (RSI ${"%.0f".format(rsi)}): Running hot — rose quickly, so watch out for a pullback."
            else -> "Bargain Meter (RSI ${"%.0f".format(rsi)}): Healthy middle zone — neither overheated nor panic-sold."
        }

        val activityBullet = when {
            volRatio >= 1.25 -> "Trading Activity: High (${"%.1f".format(volRatio)}x normal volume) — lots of traders are active right now."
            volRatio <= 0.8 -> "Trading Activity: Quiet (${"%.1f".format(volRatio)}x normal volume) — slower trading pace right now."
            else -> "Trading Activity: Normal (${"%.1f".format(volRatio)}x average volume) — steady everyday trading flow."
        }

        return SimpleAiOutlookSummary(
            symbol = symbol,
            actionCode = action,
            plainVerdict = verdict,
            confidencePct = confPct,
            confidenceLabel = confLabel,
            whatAiSees = whatAiSees,
            simplePlan = simplePlan,
            shortTermSimple = shortTermSimple,
            longTermSimple = longTermSimple,
            simpleWhyBullets = listOf(priceMoodBullet, priceLevelBullet, activityBullet)
        )
    }

    /**
     * Simplifies a Fast Crypto Bot signal into 1 crystal-clear plain-English explanation.
     */
    fun simplifyCryptoSignal(signal: CryptoFastSignal): String {
        val verdict = when (signal.action) {
            "SCALP_BUY" -> "GOOD BUY SETUP"
            "TAKE_PROFIT" -> "LOCK IN PROFIT"
            else -> "WAITING FOR SETUP"
        }
        val moveDesc = when {
            signal.fastMove1mPct >= 0.15 -> "climbing fast (+${"%.2f".format(signal.fastMove1mPct)}% in 1 min)"
            signal.fastMove1mPct <= -0.15 -> "dipping (${"%+.2f".format(signal.fastMove1mPct)}% in 1 min)"
            else -> "holding steady (${"%+.2f".format(signal.fastMove1mPct)}% in 1 min)"
        }
        val rsiNote = when {
            signal.rsi14 <= 40.0 -> "at a discount dip price"
            signal.rsi14 >= 70.0 -> "after a hot rally"
            else -> "with ${signal.dlBullishPct}% upward AI score"
        }
        return "$verdict (${signal.score.roundToInt()}/100): ${signal.symbol} is $moveDesc $rsiNote."
    }

    /**
     * Simplifies an Expert Bot trade plan into plain English.
     */
    fun simplifyExpertBotPlan(plan: ProfitBotTradePlan): String {
        return if (plan.action.equals("BUY", ignoreCase = true)) {
            "BUY $${"%.0f".format(plan.usdAmount)} of ${plan.symbol}: Strong growth score (${plan.gainPotentialPct}% upside rating) with an automatic -${"%.1f".format(plan.trailStopPct)}% safety stop."
        } else {
            "SELL $${"%.0f".format(plan.usdAmount)} of ${plan.symbol}: Trend is slowing down — moving cash into stronger winners."
        }
    }

    /**
     * Simplifies a Market Screener item into a 1-line beginner-friendly outlook.
     */
    fun simplifyScreenerItem(item: ScreenerItem): String {
        val score = item.momentumScore.roundToInt()
        val strength = when {
            score >= 78 -> "Top-Rated Leader ($score/100)"
            score >= 62 -> "Strong Uptrend ($score/100)"
            score >= 48 -> "Steady Mover ($score/100)"
            else -> "Cooling Off ($score/100)"
        }
        val reason = when {
            item.change24hPct >= 2.0 && item.volumeRatio >= 1.15 ->
                "Climbing ${"%+.1f".format(item.change24hPct)}% today with high buyer demand (${"%.1f".format(item.volumeRatio)}x volume)."
            item.rsi14 <= 40.0 ->
                "On sale after a pullback (Bargain RSI ${"%.0f".format(item.rsi14)}) — watch for a rebound."
            item.change24hPct >= 0.0 ->
                "Up ${"%+.1f".format(item.change24hPct)}% in 24h with balanced trading activity."
            else ->
                "Down ${"%+.1f".format(item.change24hPct)}% today — wait for buyers to step back in."
        }
        return "Simple AI Outlook — $strength: $reason"
    }

    /**
     * Simplifies a Notice Popup (such as Ask AI results or Portfolio AI cycle results) into an easy-to-read summary.
     */
    fun simplifyNoticePopup(notice: SystemNoticePopup): Triple<String, String, String> {
        val sym = notice.symbol ?: "Portfolio"
        val action = (notice.aiAction ?: "HOLD").uppercase()
        val conf = notice.confidencePct ?: 65
        val target = notice.rewardPct ?: 3.5
        val stop = notice.riskPct ?: 1.8
        val sugUsd = notice.suggestedUsd ?: 0.0

        val bottomLine = when (action) {
            "BUY" -> {
                val amtText = if (sugUsd >= 1.0) " around $${"%.0f".format(sugUsd)}" else ""
                "Bottom Line: $sym looks good to BUY$amtText ($conf% AI confidence). Aim for +${"%.1f".format(target)}% profit and protect yourself with a -${"%.1f".format(stop)}% automatic safety stop."
            }
            "SELL" -> {
                "Bottom Line: AI recommends SELLING or taking profit on $sym ($conf% confidence) because downward risk outweighs near-term upside."
            }
            else -> {
                "Bottom Line: WAIT & WATCH $sym ($conf% confidence). Hold your current position or cash until a clearer upward trend appears."
            }
        }

        val simpleShort = notice.shortTermOutlook?.let { raw ->
            if (raw.contains("Short-Term Score", ignoreCase = true)) {
                "Next Few Hours/Days: AI rates short-term momentum and buyer demand to spot quick swings."
            } else {
                raw
            }
        } ?: "Next Few Hours/Days: Watching live 1-minute price and volume trends for a clean breakout."

        val simpleLong = notice.longTermOutlook?.let { raw ->
            if (raw.contains("Long-Term Score", ignoreCase = true)) {
                "Next Few Weeks/Months: AI checks the bigger 50-bar trend to confirm lasting growth."
            } else {
                raw
            }
        } ?: "Next Few Weeks/Months: Focusing on steady trend strength and downside protection."

        return Triple(bottomLine, simpleShort, simpleLong)
    }

    /**
     * Converts any raw Advisor Headline + active symbol telemetry + pre-assessment + 30% Vault state
     * into a plain-English, easy-to-understand Advisory Outlook.
     */
    fun buildEasyAdvisoryOutlook(
        rawAdvisorHeadline: String,
        activeSymbol: String,
        telemetry: DeepLearningTelemetry?,
        quote: MarketQuoteSummary?,
        preAssessment: AiPreAssessmentReport,
        weeklyVault: WeeklyVaultAiAssessment
    ): SimpleAdvisoryOutlookSummary {
        val sym = activeSymbol.ifBlank { preAssessment.topCryptoTargetSymbol }
        val assetSummary = buildFromTelemetry(
            symbol = sym,
            telemetry = telemetry,
            quote = quote,
            position = null
        )

        val cleanedRaw = rawAdvisorHeadline
            .replace("2-layer MLP trains online on 15m/1D OHLCV bars via SGD backprop.", "Training AI learns live from 1-minute and daily price charts.")
            .replace("MLP", "Training AI")
            .replace("SGD backprop", "live pattern learning")
            .replace("OHLCV", "price & volume")
            .replace("R:R", "Reward-to-Risk")
            .trim()

        val advisorBottomLine = when (assetSummary.actionCode) {
            "BUY" ->
                "Advisor Verdict on $sym: GOOD TO BUY (${assetSummary.confidencePct}% confidence). ${assetSummary.whatAiSees}"
            "SELL" ->
                "Advisor Verdict on $sym: LOCK IN PROFIT / SELL (${assetSummary.confidencePct}% confidence). ${assetSummary.whatAiSees}"
            else ->
                "Advisor Verdict on $sym: WAIT & WATCH (${assetSummary.confidencePct}% confidence). Best current market leaders are ${preAssessment.topCryptoTargetSymbol} (Crypto) and ${preAssessment.topStockTargetSymbol} (Stock)."
        }

        val trainingAiStatusLine =
            "What Training AI is Doing: ${preAssessment.trainingAiActionSummary}"

        val weeklyVaultStatusLine =
            "30% Gains Vault & Weekly Plan: ${weeklyVault.plainEnglishHeadline}"

        return SimpleAdvisoryOutlookSummary(
            badgeLabel = "${assetSummary.plainVerdict} • ${preAssessment.marketMoodBadge.substringBefore(" (")}",
            headlinePlain = advisorBottomLine,
            whatToDoNextPlain = assetSummary.simplePlan,
            trainingAiActionPlain = trainingAiStatusLine,
            vaultWeeklyAdvicePlain = weeklyVaultStatusLine,
            cleanedAdvisorNote = if (cleanedRaw.isNotBlank()) cleanedRaw.lines().lastOrNull().orEmpty() else assetSummary.whatAiSees
        )
    }
}

data class SimpleAdvisoryOutlookSummary(
    val badgeLabel: String,
    val headlinePlain: String,
    val whatToDoNextPlain: String,
    val trainingAiActionPlain: String,
    val vaultWeeklyAdvicePlain: String,
    val cleanedAdvisorNote: String
)

