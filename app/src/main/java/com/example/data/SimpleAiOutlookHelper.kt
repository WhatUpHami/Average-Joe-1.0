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
        val modeTag = if (signal.isLongHold) "💎 LONG HOLD" else "⚡ QUICK SELL"
        val verdict = when (signal.action) {
            "LONG_HOLD_BUY", "LONG_BUY", "SWING_BUY" -> "$modeTag ACCUMULATE"
            "QUICK_SELL_BUY", "SCALP_BUY" -> "$modeTag FAST ENTRY"
            "HOLD_LONG" -> "$modeTag PATIENT HOLD"
            "LONG_TARGET_SELL" -> "$modeTag TARGET HARVEST"
            "QUICK_PROFIT_SELL", "TAKE_PROFIT" -> "$modeTag QUICK HARVEST"
            "STOP_LOSS" -> "SAFETY STOP EXIT"
            else -> "$modeTag WATCH"
        }
        val moveDesc = when {
            signal.fastMove1mPct >= 0.15 -> "climbing (+${"%.2f".format(signal.fastMove1mPct)}% in 1m)"
            signal.fastMove1mPct <= -0.15 -> "pulling back (${"%+.2f".format(signal.fastMove1mPct)}% in 1m)"
            else -> "holding steady (${"%+.2f".format(signal.fastMove1mPct)}% in 1m)"
        }
        val targetInfo = "Target +${"%.1f".format(signal.targetGainPct)}% / Trail -${"%.1f".format(signal.trailStopPct)}%"
        return "$verdict (${signal.score.roundToInt()}/100): ${signal.symbol} is $moveDesc • $targetInfo."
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
     * Converts any raw Advisor Headline + active symbol telemetry + pre-assessment state
     * into a plain-English, easy-to-understand Advisory Outlook.
     */
    fun buildEasyAdvisoryOutlook(
        rawAdvisorHeadline: String,
        activeSymbol: String,
        telemetry: DeepLearningTelemetry?,
        quote: MarketQuoteSummary?,
        preAssessment: AiPreAssessmentReport,
        account: UserAccount = UserAccount()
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

        val vaultStatusLine = if (account.lockedGainsVaultUsd >= 1.0) {
            "Locked Gains Vault: $${"%.2f".format(account.lockedGainsVaultUsd)} secured outside active risk."
        } else {
            "Execution Focus: Capital 100% focused on active alpha & trailing-stop defense."
        }

        return SimpleAdvisoryOutlookSummary(
            badgeLabel = "${assetSummary.plainVerdict} • ${preAssessment.marketMoodBadge.substringBefore(" (")}",
            headlinePlain = advisorBottomLine,
            whatToDoNextPlain = assetSummary.simplePlan,
            trainingAiActionPlain = trainingAiStatusLine,
            vaultWeeklyAdvicePlain = vaultStatusLine,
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

data class TradingQaItem(
    val question: String,
    val shortAnswer: String,
    val detailedExplanation: String,
    val keyTakeaway: String
)

object AiTradingAssistantKnowledgeBase {
    val POPULAR_QUESTIONS = listOf(
        "What is a stop loss?",
        "What is a trailing stop?",
        "What is the Locked Gains Vault?",
        "What is a limit order vs market order?",
        "What is RSI momentum?",
        "How does paper trading work?",
        "How do the dual AI bots work?"
    )

    fun answerQuestion(userQuery: String): TradingQaItem {
        val q = userQuery.lowercase().trim()
        return when {
            q.contains("stop loss") || q.contains("stop-loss") || q.contains("stoploss") -> TradingQaItem(
                question = "What is a Stop Loss?",
                shortAnswer = "A stop loss is an automatic emergency safety belt that sells your position if the price drops to a set level, capping your potential loss.",
                detailedExplanation = "Think of a stop loss as an automatic shield for your hard-earned money. If you buy a stock at $100 and set a 2.5% stop loss ($97.50), the system automatically triggers a sell if it falls to that price. This ensures a bad day in the market can never wipe out your account. Our bots also use trailing stops, which dynamically ratchets UP as the price climbs, locking in gains automatically.",
                keyTakeaway = "Rule #1 of successful trading: Always define your max loss with a stop loss before entering any trade."
            )
            q.contains("trailing stop") -> TradingQaItem(
                question = "What is a Trailing Stop?",
                shortAnswer = "A trailing stop is an intelligent safety stop that follows the price upward as it rallies, locking in your peak profits automatically.",
                detailedExplanation = "Unlike a fixed stop loss, a trailing stop stays a specific percentage below the highest price reached. If you buy at $100 with a 2% trailing stop, it starts at $98. If the stock rallies to $150, your trailing stop moves up to $147. If the stock then pulls back 2% from its peak, it sells and locks in $47 of pure profit!",
                keyTakeaway = "Trailing stops protect your upside while giving winning runners room to compound."
            )
            q.contains("limit order") -> TradingQaItem(
                question = "What is a Limit Order?",
                shortAnswer = "A limit order lets you name your exact target price to buy or sell, only executing if the market reaches that price or better.",
                detailedExplanation = "With a Limit Buy, you tell the exchange 'I only want to buy NVDA if it dips to $120 or lower.' If the price never hits $120, no trade happens. With a Limit Sell, you specify 'Sell only when price reaches my $150 target.' It gives you 100% price control without buying at overpriced peaks.",
                keyTakeaway = "Use limit orders when buying bargain dips or taking profit at exact targets."
            )
            q.contains("market order") -> TradingQaItem(
                question = "What is a Market Order?",
                shortAnswer = "A market order executes immediately at the best currently available market price.",
                detailedExplanation = "When speed matters most—such as scalping an intraday breakout or exiting an emergency move—a market order guarantees that your order fills right now on the spot.",
                keyTakeaway = "Fastest way to enter or exit a trade instantly."
            )
            q.contains("vault") -> TradingQaItem(
                question = "What is the Locked Gains Vault?",
                shortAnswer = "The Vault is your non-tradable safe harbor where a percentage of your trade profits is automatically transferred to protect gains.",
                detailedExplanation = "Whenever a bot or manual trade closes in profit, the Vault locks in a portion (configurable from 30% up to 75%) into a safe holding tank that cannot be gambled away in future trades. You can export Vault funds directly to an outside bank or Venmo account whenever you choose.",
                keyTakeaway = "The Vault breaks the cycle of giving profits back to the market."
            )
            q.contains("rsi") -> TradingQaItem(
                question = "What is RSI (Relative Strength Index)?",
                shortAnswer = "RSI measures price speed on a scale of 0 to 100 to tell if an asset is oversold (cheap bargain) or overbought (too expensive).",
                detailedExplanation = "RSI under 35-40 indicates an oversold dip where buyers often step in for a rebound. RSI above 70-75 indicates an overbought run where prices are stretched and ripe for a pullback.",
                keyTakeaway = "Buy when RSI is low/rebounding, and be cautious when RSI is above 75."
            )
            q.contains("paper") -> TradingQaItem(
                question = "What is Paper Trading?",
                shortAnswer = "Paper trading is real-time simulation with virtual funds, allowing you to practice strategies with zero financial risk.",
                detailedExplanation = "Our paper trading mode uses real live price ticks from Kraken and stock markets, simulating real fills, slippage, and fees. You can customize your paper cash starting amount ($50, $1,000, or more) to test bots before going live.",
                keyTakeaway = "Master your edge with paper trading before turning on live money."
            )
            q.contains("dual") || q.contains("bot") -> TradingQaItem(
                question = "How do the Dual AI Bots Work?",
                shortAnswer = "Every trade is cross-checked by two independent bots: the Fast Momentum Bot and the Prometheus Neural Core.",
                detailedExplanation = "The Full Controller AI will only execute when both bots reach consensus (2/2 agreement). If the Momentum Bot warns of an overbought top or Prometheus sees an insufficient Reward-to-Risk ratio, the trade is rejected, shielding your capital from impulsive entries.",
                keyTakeaway = "Dual-bot consensus prevents single-model blind spots."
            )
            else -> TradingQaItem(
                question = "AI Assistant Trading Guidance",
                shortAnswer = "AverageJoeTrading combines dual AI neural bots, automated trailing stops, and a locked profit vault to help everyday investors succeed.",
                detailedExplanation = "You can ask about stop losses, trailing stops, limit vs market orders, RSI momentum, vault earnings, or crypto vs stock strategies. Tap any common question below for an instant explanation.",
                keyTakeaway = "Disciplined risk management and profit-taking always beat emotional guesswork."
            )
        }
    }
}

