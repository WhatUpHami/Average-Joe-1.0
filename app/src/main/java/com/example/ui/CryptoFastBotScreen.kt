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
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.BotAggressionLevel
import com.example.data.CryptoBotPreset
import com.example.data.CryptoBotPresetCatalog
import com.example.data.CryptoBotStrategy
import com.example.data.CryptoFastBotConfig
import com.example.data.CryptoFastSignal
import com.example.data.CryptoHoldMode
import com.example.data.FormatUtils
import com.example.data.GrowthHorizonOption
import com.example.data.GrowthTimeframeCategory
import com.example.data.LiveBotPnlSummary
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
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

private enum class CryptoBotSubTab(val label: String) {
    SIGNALS_BOT("BOT & SIGNALS"),
    GAINS_LOSSES("GAINS & LOSSES")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CryptoFastBotScreen(
    config: CryptoFastBotConfig,
    signals: List<CryptoFastSignal>,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    logs: List<String>,
    nextTickSec: Int,
    krakenLiveMode: Boolean,
    availableCashUsd: Double,
    cryptoBotPnlSummary: LiveBotPnlSummary,
    assetTotals: AccountAssetTotals,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onToggleBotEnabled: () -> Unit,
    onSelectCadenceSec: (Int) -> Unit,
    onSelectStrategy: (CryptoBotStrategy) -> Unit,
    onSelectAggression: (BotAggressionLevel) -> Unit = {},
    onApplyBotPreset: (CryptoBotPreset) -> Unit = {},
    onSelectOrderSizeUsd: (Double) -> Unit,
    onSelectTargets: (tpPct: Double, trailPct: Double) -> Unit,
    onTogglePair: (String) -> Unit,
    onRunBotNow: () -> Unit,
    onRefreshLivePull: () -> Unit,
    onOpenExchangeCrypto: () -> Unit,
    onQuickBuyCrypto: (String, Double) -> Unit,
    onQuickSellAllCrypto: (String) -> Unit,
    onFlattenAllCrypto: () -> Unit,
    onOpenCoinWindow: (String) -> Unit,
    cryptoGrowthHorizon: GrowthHorizonOption = GrowthHorizonOption.ULTRA_SHORT_SCALP,
    onSelectCryptoGrowthHorizon: (GrowthHorizonOption) -> Unit = {},
    onSelectHoldMode: (CryptoHoldMode) -> Unit = {}
) {
    var activeSubTab by remember { mutableStateOf(CryptoBotSubTab.SIGNALS_BOT) }
    var selectedPnlInterval by remember { mutableStateOf(PnlViewInterval.LIVE) }
    var signalHoldFilter by remember { mutableStateOf("ALL") } // ALL, LONG_HOLD, QUICK_SELL, HELD

    val heldCrypto = positions.filter { MarketCatalog.isCryptoSymbol(it.symbol) && it.quantity > 0.0 }
    val longHoldCount = remember(signals) { signals.count { it.isLongHold } }
    val quickSellCount = remember(signals) { signals.count { !it.isLongHold } }
    val filteredSignals = remember(signals, signalHoldFilter, positions) {
        when (signalHoldFilter) {
            "LONG_HOLD" -> signals.filter { it.isLongHold }
            "QUICK_SELL" -> signals.filter { !it.isLongHold }
            "HELD" -> signals.filter { sig -> positions.any { it.symbol == sig.symbol && it.quantity > 0.0 } }
            else -> signals
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("crypto_fast_bot_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Sub-Tab Switcher: BOT & SIGNALS | GAINS & LOSSES (LIVE LIFETIME)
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
                for (tab in CryptoBotSubTab.entries) {
                    val selected = activeSubTab == tab
                    val labelText = if (tab == CryptoBotSubTab.GAINS_LOSSES) {
                        val pnlTag = FormatUtils.formatSignedCurrency(
                            cryptoBotPnlSummary.lifetimeNetPnlUsd,
                            displayCurrency,
                            fxRates
                        )
                        "GAINS & LOSSES ($pnlTag)"
                    } else {
                        tab.label
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) IndigoPrimary else OceanBgCard)
                            .clickable { activeSubTab = tab }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("crypto_subtab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) SeafoamCyan else SlateTextSecondary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (activeSubTab == CryptoBotSubTab.GAINS_LOSSES) {
            botLifetimePnlItems(
                summary = cryptoBotPnlSummary,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                selectedInterval = selectedPnlInterval,
                onSelectInterval = { selectedPnlInterval = it },
                onOpenTickerWindow = onOpenCoinWindow,
                onRefreshLivePull = onRefreshLivePull
            )
        } else {
        // 1. Hero Fast Crypto Bot Command Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = if (config.enabled) SeafoamCyan else OceanBorderSubtle,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .testTag("crypto_bot_hero_card")
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    if (config.enabled) SeafoamCyan.copy(alpha = 0.14f) else OceanBgCard,
                                    OceanBgCard
                                )
                            )
                        )
                        .padding(14.dp)
                ) {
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
                                imageVector = Icons.Filled.CurrencyBitcoin,
                                contentDescription = "Fast Crypto Bot",
                                tint = SeafoamCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "CRYPTO BOT • LONG HOLDS & QUICK SELLS",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (config.enabled) {
                                        "ACTIVE (${config.holdMode.badge}) • $longHoldCount Long Holds / $quickSellCount Quick Sells • Next: ${nextTickSec}s"
                                    } else {
                                        "PAUSED • Toggle switch ON for Long Hold & Quick Sell crypto scans"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (config.enabled) EmeraldGreen else HoneyAmber
                                )
                            }
                        }

                        Switch(
                            checked = config.enabled,
                            onCheckedChange = { onToggleBotEnabled() },
                            modifier = Modifier.testTag("crypto_bot_master_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Hold Mode Selector: AUTO DUAL vs LONG HOLDS ONLY vs QUICK SELLS ONLY
                    Text(
                        text = "BOT HOLD MODE (LONG HOLD VS QUICK SELL ENGINE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CryptoHoldMode.entries.forEach { mode ->
                            val isSelected = config.holdMode == mode
                            val shortTitle = when (mode) {
                                CryptoHoldMode.HYBRID_AUTO -> "⚖️ AUTO DUAL"
                                CryptoHoldMode.LONG_HOLD_FOCUS -> "💎 LONG HOLDS"
                                CryptoHoldMode.QUICK_SELL_FOCUS -> "⚡ QUICK SELLS"
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) IndigoPrimary else OceanBgInput)
                                    .border(
                                        1.dp,
                                        if (isSelected) SeafoamCyan else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectHoldMode(mode) }
                                    .padding(vertical = 7.dp, horizontal = 4.dp)
                                    .testTag("crypto_hold_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = shortTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) SeafoamCyan else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = config.holdMode.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(OceanBgCardAlt)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shared Account Cash: ${FormatUtils.formatCurrency(availableCashUsd, displayCurrency, fxRates)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        val botNetColor = if (cryptoBotPnlSummary.lifetimeNetPnlUsd >= 0.0) EmeraldGreen else CoralRed
                        Text(
                            text = "Crypto Bot P&L: ${FormatUtils.formatSignedCurrency(cryptoBotPnlSummary.lifetimeNetPnlUsd, displayCurrency, fxRates)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = botNetColor,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeskActionButton(
                            label = "SCAN & FIRE",
                            bgColor = EmeraldGreen,
                            onClick = onRunBotNow,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("crypto_bot_run_now_button")
                        )
                        DeskActionButton(
                            label = "EXCHANGE $ -> CRYPTO",
                            bgColor = SeafoamCyan,
                            textColor = Color(0xFF04141C),
                            onClick = onOpenExchangeCrypto,
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("crypto_open_exchange_button")
                        )
                        DeskActionButton(
                            label = "FLATTEN (${heldCrypto.size})",
                            bgColor = CoralRed,
                            onClick = onFlattenAllCrypto,
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("crypto_bot_flatten_button")
                        )
                    }
                }
            }
        }

        // 2. Speed, Strategy, Size & Target Controls Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Bot Speed",
                            tint = HoneyAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "FAST EXECUTION TUNING",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Multiple Crypto Bot Options (1-Tap Bot Profiles)
                    Text("CRYPTO BOT OPTIONS (1-TAP BOT PROFILES)", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (preset in CryptoBotPresetCatalog.PRESETS) {
                            val activePreset = config.aggression == preset.aggression &&
                                config.strategy == preset.strategy &&
                                config.cadenceSec == preset.cadenceSec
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
                                    .clickable { onApplyBotPreset(preset) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .testTag("crypto_preset_${preset.id}")
                            ) {
                                Column {
                                    Text(
                                        text = "${preset.name} [${preset.aggression.badgeTag}]",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${preset.cadenceSec}s • $${preset.orderSizeUsd.toInt()} • +${preset.takeProfitPct}%/-${preset.trailingStopPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Trade Aggression Level Selector
                    Text(
                        text = "TRADE AGGRESSION LEVEL (${config.aggression.label} • ${config.aggression.maxTradesPerSweep}x buys/tick)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (lvl in BotAggressionLevel.entries) {
                            val selected = config.aggression == lvl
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
                                    .clickable { onSelectAggression(lvl) }
                                    .padding(vertical = 7.dp, horizontal = 3.dp)
                                    .testTag("crypto_aggression_${lvl.id.lowercase()}")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = lvl.badgeTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) lvlColor else SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${"%.2f".format(lvl.sizeMultiplier)}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = config.aggression.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Short-Term vs Long-Term Growth Horizon Selector
                    Text(
                        text = "GROWTH HORIZON (${cryptoGrowthHorizon.category.label} • ${cryptoGrowthHorizon.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cryptoGrowthHorizon.category == GrowthTimeframeCategory.SHORT_TERM) SeafoamCyan else HoneyAmber
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (opt in GrowthHorizonOption.entries) {
                            val selected = cryptoGrowthHorizon == opt
                            val hColor = if (opt.category == GrowthTimeframeCategory.SHORT_TERM) SeafoamCyan else HoneyAmber
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) hColor.copy(alpha = 0.22f) else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (selected) hColor else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectCryptoGrowthHorizon(opt) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .testTag("crypto_horizon_${opt.id.lowercase()}")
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
                        text = cryptoGrowthHorizon.aiGuidance,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Cadence Selector
                    Text("POLLING SPEED (SECONDS)", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (sec in listOf(10, 15, 30, 60)) {
                            val selected = config.cadenceSec == sec
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) SeafoamCyan else OceanBgCardAlt)
                                    .clickable { onSelectCadenceSec(sec) }
                                    .padding(vertical = 8.dp)
                                    .testTag("crypto_cadence_$sec")
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color(0xFF04141C) else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Strategy Selector
                    Text("FAST CRYPTO STRATEGY", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (strat in CryptoBotStrategy.entries) {
                            val selected = config.strategy == strat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) IndigoPrimary else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (selected) SeafoamCyan else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectStrategy(strat) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .testTag("crypto_strat_${strat.id}")
                            ) {
                                Text(
                                    text = strat.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = config.strategy.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Order Size Presets + Scalp Target Presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ORDER SIZE ($)", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (usd in listOf(15.0, 35.0, 75.0, 150.0)) {
                                    val selected = config.orderSizeUsd == usd
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (selected) EmeraldGreen else OceanBgCardAlt)
                                            .clickable { onSelectOrderSizeUsd(usd) }
                                            .padding(vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "$${usd.toInt()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SnowTextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text("SCALP TAKE-PROFIT & TRAIL STOP PRESET", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val presets = listOf(
                            Triple("TIGHT", 1.2, 0.8),
                            Triple("BALANCED", 1.8, 1.2),
                            Triple("MOMENTUM", 3.2, 1.8)
                        )
                        for ((label, tp, tr) in presets) {
                            val selected = config.takeProfitPct == tp && config.trailingStopPct == tr
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) HoneyAmber.copy(alpha = 0.22f) else OceanBgCardAlt)
                                    .border(
                                        1.dp,
                                        if (selected) HoneyAmber else OceanBorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectTargets(tp, tr) }
                                    .padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = "$label +${tp}% / -${tr}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) HoneyAmber else SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Kraken Radar Pair Selector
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
                        text = "KRAKEN FAST BOT RADAR PAIRS (TAP TO ENABLE/DISABLE)",
                        style = MaterialTheme.typography.labelMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (asset in MarketCatalog.KRAKEN_CRYPTO_CATALOG.take(14)) {
                            val active = asset.symbol in config.selectedPairs
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (active) EmeraldGreen.copy(alpha = 0.22f) else OceanBgInput)
                                    .border(
                                        1.dp,
                                        if (active) EmeraldGreen else OceanBorderSubtle,
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable { onTogglePair(asset.symbol) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .testTag("crypto_pair_toggle_${asset.symbol}")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AssetLogoIcon(symbol = asset.symbol, size = 16.dp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = asset.symbol,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) EmeraldGreen else SlateTextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Live Pair Signal Scanner Cards with Long Hold vs Quick Sell Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "LIVE CRYPTO SIGNALS • $longHoldCount LONG HOLDS • $quickSellCount QUICK SELLS",
                    style = MaterialTheme.typography.labelLarge,
                    color = SeafoamCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "ALL (${signals.size})",
                        "LONG_HOLD" to "💎 LONG HOLDS ($longHoldCount)",
                        "QUICK_SELL" to "⚡ QUICK SELLS ($quickSellCount)",
                        "HELD" to "HELD (${heldCrypto.size})"
                    ).forEach { (key, label) ->
                        val selected = signalHoldFilter == key
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) IndigoPrimary else OceanBgCard)
                                .border(
                                    1.dp,
                                    if (selected) SeafoamCyan else OceanBorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { signalHoldFilter = key }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("crypto_signal_filter_${key.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) SeafoamCyan else SlateTextSecondary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        items(filteredSignals, key = { it.symbol }) { sig ->
            val pos = positions.firstOrNull { it.symbol == sig.symbol && it.quantity > 0.0 }
            CryptoSignalCard(
                signal = sig,
                position = pos,
                orderSizeUsd = config.orderSizeUsd,
                onBuy = { onQuickBuyCrypto(sig.symbol, sig.suggestedUsd.coerceAtLeast(config.orderSizeUsd)) },
                onSellAll = { onQuickSellAllCrypto(sig.symbol) },
                onOpenChart = { onOpenCoinWindow(sig.symbol) }
            )
        }

        // 5. Fast Bot Execution Log
        if (logs.isNotEmpty()) {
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
                            text = "CRYPTO BOT EXECUTION TAPE (LONG HOLD + QUICK SELL)",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        for (line in logs.take(10)) {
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
    }
}

@Composable
private fun CryptoSignalCard(
    signal: CryptoFastSignal,
    position: PortfolioPosition?,
    orderSizeUsd: Double,
    onBuy: () -> Unit,
    onSellAll: () -> Unit,
    onOpenChart: () -> Unit
) {
    val actionColor = when (signal.action) {
        "LONG_HOLD_BUY", "QUICK_SELL_BUY", "SCALP_BUY", "SWING_BUY", "LONG_BUY" -> EmeraldGreen
        "HOLD_LONG" -> SeafoamCyan
        "LONG_TARGET_SELL", "QUICK_PROFIT_SELL", "TAKE_PROFIT", "STOP_LOSS" -> CoralRed
        else -> HoneyAmber
    }
    val holdTypeBadgeColor = if (signal.isLongHold) HoneyAmber else SeafoamCyan
    val holdTypeBadgeText = if (signal.isLongHold) "💎 LONG HOLD" else "⚡ QUICK SELL"

    val heldQty = position?.quantity ?: 0.0
    val openPnlUsd = if (heldQty > 0.0 && (position?.entryPriceUsd ?: 0.0) > 0.0) {
        (signal.priceUsd - position!!.entryPriceUsd) * heldQty
    } else {
        0.0
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, actionColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable { onOpenChart() }
            .testTag("crypto_signal_card_${signal.symbol}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssetLogoIcon(symbol = signal.symbol, size = 30.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = signal.symbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(holdTypeBadgeColor.copy(alpha = 0.22f))
                                    .border(1.dp, holdTypeBadgeColor, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = holdTypeBadgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = holdTypeBadgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(actionColor.copy(alpha = 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = signal.action.replace('_', ' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = actionColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${signal.holdDurationLabel} • Target +${signal.targetGainPct}% • Trail -${signal.trailStopPct}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatPriceUsd(signal.priceUsd),
                        style = MaterialTheme.typography.titleSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1m ${"%+.2f".format(signal.fastMove1mPct)}% • 24h ${"%+.1f".format(signal.change24hPct)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (signal.fastMove1mPct >= 0.0) EmeraldGreen else CoralRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Dual Score Comparison Bar (Long Hold Score vs Quick Sell Score)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(OceanBgCardAlt)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💎 Long Hold Score: ${signal.longHoldScore}/100",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (signal.isLongHold) HoneyAmber else SlateTextSecondary,
                    fontWeight = if (signal.isLongHold) FontWeight.Bold else FontWeight.Normal
                )
                Text(
                    text = "⚡ Quick Sell Score: ${signal.quickSellScore}/100",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!signal.isLongHold) SeafoamCyan else SlateTextSecondary,
                    fontWeight = if (!signal.isLongHold) FontWeight.Bold else FontWeight.Normal
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { (signal.score / 100.0).toFloat().coerceIn(0f, 1f) },
                color = actionColor,
                trackColor = OceanBgInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = com.example.data.SimpleAiOutlookHelper.simplifyCryptoSignal(signal),
                style = MaterialTheme.typography.bodySmall,
                color = SnowTextPrimary,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Combined ${signal.score}/100 • RSI ${"%.0f".format(signal.rsi14)} • DL Bull ${signal.dlBullishPct}% • Vol ${"%.1f".format(signal.volumeRatio)}x",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )

            if (heldQty > 0.0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Holding ${FormatUtils.formatUnits(heldQty)} ${signal.symbol} • Open P&L ${"%+.2f".format(openPnlUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (openPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DeskActionButton(
                    label = if (signal.isLongHold) {
                        "BUY LONG HOLD ($${orderSizeUsd.toInt()})"
                    } else {
                        "BUY QUICK SELL ($${orderSizeUsd.toInt()})"
                    },
                    bgColor = EmeraldGreen,
                    textColor = Color(0xFF04141C),
                    onClick = onBuy,
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("crypto_signal_buy_${signal.symbol}")
                )
                if (heldQty > 0.0) {
                    DeskActionButton(
                        label = "SELL ALL",
                        bgColor = CoralRed,
                        onClick = onSellAll,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                DeskActionButton(
                    label = "LIVE CHART",
                    bgColor = OceanBgCardAlt,
                    onClick = onOpenChart,
                    modifier = Modifier.weight(0.85f)
                )
            }
        }
    }
}
