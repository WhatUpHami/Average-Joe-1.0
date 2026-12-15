package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AiBotWatchlistItem
import com.example.data.BotAccountLedger
import com.example.data.BotFundingSource
import com.example.data.CapitalModeSplits
import com.example.data.FormatUtils
import com.example.data.MarketCatalog
import com.example.data.MarketQuoteSummary
import com.example.data.NotificationPreferences
import com.example.data.PortfolioPosition
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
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

@Composable
internal fun PrometheusAiBotWatchlistSubTab(
    aiBotWatchlist: List<AiBotWatchlistItem>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)?,
    onRunScreenerAutoInvest: () -> Unit,
    onRefreshLivePull: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("prometheus_ai_watchlist_subtab_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            PrometheusAiBotWatchlistTableCard(
                aiBotWatchlist = aiBotWatchlist,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                onOpenStockDetail = onOpenStockDetail,
                onFractionalBuyFromWatchlist = onFractionalBuyFromWatchlist,
                onRunScreenerAutoInvest = onRunScreenerAutoInvest,
                onRefreshLivePull = onRefreshLivePull,
                maxRows = 25,
                showActionHeader = true
            )
        }
    }
}

@Composable
fun PrometheusAiBotWatchlistTableCard(
    aiBotWatchlist: List<AiBotWatchlistItem>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onFractionalBuyFromWatchlist: ((String, Double, BotFundingSource) -> Unit)?,
    onRunScreenerAutoInvest: (() -> Unit)? = null,
    onRefreshLivePull: (() -> Unit)? = null,
    maxRows: Int = 12,
    showActionHeader: Boolean = false
) {
    var filterTab by remember { mutableStateOf("ALL") }
    val cryptoCount = remember(aiBotWatchlist) {
        aiBotWatchlist.count { it.category.equals("CRYPTO", ignoreCase = true) }
    }
    val stockCount = remember(aiBotWatchlist) {
        aiBotWatchlist.size - cryptoCount
    }
    val filteredItems = remember(aiBotWatchlist, filterTab) {
        when (filterTab) {
            "CRYPTO" -> aiBotWatchlist.filter { it.category.equals("CRYPTO", ignoreCase = true) }
            "STOCKS" -> aiBotWatchlist.filter { !it.category.equals("CRYPTO", ignoreCase = true) }
            else -> aiBotWatchlist
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                SeafoamCyan.copy(alpha = 0.7f),
                RoundedCornerShape(16.dp)
            )
            .testTag("ai_bot_watchlist_card")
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
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = "Prometheus & AI Bot Watchlist",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "PROMETHEUS & AI BOT WATCHLIST",
                            style = MaterialTheme.typography.titleSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Mainstream AI Discovery Table • Auto-updates every 30s",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(IndigoPrimary.copy(alpha = 0.3f))
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${aiBotWatchlist.size} TOP PICKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    Triple("ALL", "All (${aiBotWatchlist.size})", SeafoamCyan),
                    Triple("CRYPTO", "Crypto ($cryptoCount)", EmeraldGreen),
                    Triple("STOCKS", "Stocks ($stockCount)", HoneyAmber)
                )
                tabs.forEach { (key, label, accent) ->
                    val isSel = filterTab == key
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) accent.copy(alpha = 0.25f) else OceanBgInput)
                            .border(
                                1.dp,
                                if (isSel) accent else OceanBorderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { filterTab = key }
                            .padding(vertical = 6.dp)
                            .testTag("ai_watchlist_filter_${key.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSel) SnowTextPrimary else SlateTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (showActionHeader && (onRunScreenerAutoInvest != null || onRefreshLivePull != null)) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRunScreenerAutoInvest != null) {
                        DeskActionButton(
                            label = "AUTO-INVEST TOP PICKS",
                            bgColor = EmeraldGreen,
                            textColor = Color(0xFF04141C),
                            onClick = onRunScreenerAutoInvest,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("ai_watchlist_auto_invest_btn")
                        )
                    }
                    if (onRefreshLivePull != null) {
                        DeskActionButton(
                            label = "REFRESH 30S FEED",
                            bgColor = IndigoPrimary,
                            onClick = onRefreshLivePull,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_watchlist_refresh_btn")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Prometheus, Crypto Bot & Deep Learning Agent are scanning live 30-second feeds. High-conviction opportunities will populate this table automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(OceanBgCardAlt)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ASSET / BOT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "PRICE / 24H",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.05f)
                        )
                        Text(
                            text = "AI RATING / TARGET",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1.15f)
                        )
                        Text(
                            text = "TRADE",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.width(64.dp)
                        )
                    }

                    filteredItems.take(maxRows).forEachIndexed { idx, item ->
                        val isCrypto = item.category.equals("CRYPTO", ignoreCase = true)
                        val funding = if (isCrypto) BotFundingSource.CRYPTO_BOT else BotFundingSource.EXPERT_BOT
                        val isPos = item.change24hPct >= 0.0
                        val rowBg = if (idx % 2 == 0) OceanBgInput else OceanBgCardAlt.copy(alpha = 0.65f)
                        val ratingLabel = when {
                            item.potentialPct >= 18 -> "STRONG BUY"
                            item.potentialPct >= 10 -> "HIGH UPSIDE"
                            else -> "ACCUMULATE"
                        }
                        val ratingColor = when {
                            item.potentialPct >= 18 -> EmeraldGreen
                            item.potentialPct >= 10 -> SeafoamCyan
                            else -> HoneyAmber
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .clickable { onOpenStockDetail(item.symbol) }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                                .testTag("ai_watchlist_table_row_${item.symbol}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1.25f)
                                ) {
                                    AssetLogoIcon(symbol = item.symbol, size = 28.dp)
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = item.symbol,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SnowTextPrimary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        if (isCrypto) EmeraldGreen.copy(alpha = 0.2f)
                                                        else HoneyAmber.copy(alpha = 0.2f)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = if (isCrypto) "CRYPTO" else "STOCK",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isCrypto) EmeraldGreen else HoneyAmber,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.addedByBot,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SeafoamCyan,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1.05f),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = FormatUtils.formatCurrency(item.priceUsd, displayCurrency, fxRates),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (isPos) EmeraldGreen.copy(alpha = 0.22f)
                                                else CoralRed.copy(alpha = 0.22f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${if (isPos) "+" else ""}${"%.2f".format(item.change24hPct)}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPos) EmeraldGreen else CoralRed,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1.15f),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        text = ratingLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ratingColor,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Target +${item.potentialPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Score ${item.shortTermScorePct}/100",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary
                                    )
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EmeraldGreen)
                                        .clickable {
                                            onFractionalBuyFromWatchlist?.invoke(item.symbol, 25.0, funding)
                                        }
                                        .padding(vertical = 7.dp)
                                        .testTag("ai_watchlist_buy_${item.symbol}")
                                ) {
                                    Text(
                                        text = "BUY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF04141C),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CurrentInvestmentsPortfolioSubTab(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onOpenStockDetail: (String) -> Unit,
    onSetCustomAiBotStartingBalance: ((Double) -> Unit)? = null,
    isResettingPortfolio: Boolean = false,
    resolvedSplits: CapitalModeSplits = BotAccountLedger.computeCapitalModeSplits(account = account)
) {
    var customFreshStartInput by remember { mutableStateOf("") }
    var customFreshStartError by remember { mutableStateOf<String?>(null) }
    val activeHoldings = remember(positions) {
        positions.filter { it.quantity > 0.0 }
    }
    var filterMode by remember { mutableStateOf("ALL") }
    val filteredHoldings = remember(activeHoldings, filterMode) {
        when (filterMode) {
            "AI_BOT" -> activeHoldings.filter { !it.isUserManualOnly }
            "PERSONAL" -> activeHoldings.filter { it.isUserManualOnly }
            "CRYPTO" -> activeHoldings.filter { MarketCatalog.isCryptoSymbol(it.symbol) }
            "STOCKS" -> activeHoldings.filter { !MarketCatalog.isCryptoSymbol(it.symbol) }
            else -> activeHoldings
        }
    }

    val totalInvestedUsd = remember(activeHoldings) {
        activeHoldings.sumOf { it.quantity * it.entryPriceUsd }
    }
    val totalMarketValUsd = remember(activeHoldings, quotesMap) {
        activeHoldings.sumOf { pos ->
            val px = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
            pos.quantity * px
        }
    }
    val totalPnlUsd = totalMarketValUsd - totalInvestedUsd
    val totalPnlPct = if (totalInvestedUsd > 0.0) (totalPnlUsd / totalInvestedUsd) * 100.0 else 0.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bots_current_portfolio_tab"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, SeafoamCyan.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CURRENT INVESTMENTS PORTFOLIO (${activeHoldings.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Unified Account shared by Crypto Bot, Deep Learning Agent & Manual Desk (Cash: ${FormatUtils.formatCurrency(account.cashUsd, displayCurrency, fxRates)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (totalPnlUsd >= 0.0) EmeraldGreen.copy(alpha = 0.2f) else CoralRed.copy(alpha = 0.2f))
                                .border(1.dp, if (totalPnlUsd >= 0.0) EmeraldGreen else CoralRed, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${FormatUtils.formatSignedCurrency(totalPnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(totalPnlPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (totalPnlUsd >= 0.0) EmeraldGreen else CoralRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("CURRENT VALUE", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(totalMarketValUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("COST BASIS", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(totalInvestedUsd, displayCurrency, fxRates),
                                style = MaterialTheme.typography.titleMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("WALLET CASH", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                            Text(
                                text = FormatUtils.formatCurrency(
                                    account.cashUsd,
                                    displayCurrency,
                                    fxRates
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (onSetCustomAiBotStartingBalance != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FRESH START — RESET PORTFOLIO & WALLET",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoneyAmber,
                                fontWeight = FontWeight.Bold
                            )
                            if (isResettingPortfolio) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = SeafoamCyan
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "RESETTING...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeafoamCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Clears all holdings, trades, charts, limit orders & bot P/L instantly:",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val presetRows = listOf(
                            listOf(0.0, 25.0, 50.0, 100.0),
                            listOf(250.0, 500.0, 1000.0)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            presetRows.forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPresets.forEach { preset ->
                                        val isSelected = kotlin.math.abs(account.cashUsd - preset) < 0.01 && activeHoldings.isEmpty()
                                        val isZero = preset == 0.0
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    when {
                                                        isSelected -> EmeraldGreen
                                                        isZero -> CoralRed.copy(alpha = 0.22f)
                                                        else -> OceanBgInput
                                                    }
                                                )
                                                .border(
                                                    1.dp,
                                                    when {
                                                        isSelected -> EmeraldGreen
                                                        isZero -> CoralRed
                                                        else -> OceanBorderSubtle
                                                    },
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable(enabled = !isResettingPortfolio) {
                                                    customFreshStartError = null
                                                    onSetCustomAiBotStartingBalance(preset)
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                                .testTag("combined_portfolio_fresh_start_${preset.toInt()}_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isZero) "$0 WIPE" else "$${preset.toInt()}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = when {
                                                    isSelected -> Color(0xFF04141C)
                                                    isZero -> CoralRed
                                                    else -> SnowTextPrimary
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customFreshStartInput,
                                onValueChange = {
                                    customFreshStartInput = it.filter { ch -> ch.isDigit() || ch == '.' }
                                    customFreshStartError = null
                                },
                                label = { Text("Custom USD") },
                                placeholder = { Text("e.g. 2500") },
                                singleLine = true,
                                enabled = !isResettingPortfolio,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("combined_portfolio_custom_fresh_start_input")
                            )
                            Button(
                                onClick = {
                                    val parsed = customFreshStartInput.trim().toDoubleOrNull()
                                    if (parsed == null || parsed < 0.0 || parsed > 10_000_000.0) {
                                        customFreshStartError = "Enter a valid amount between 0 and 10,000,000."
                                    } else {
                                        customFreshStartError = null
                                        customFreshStartInput = ""
                                        onSetCustomAiBotStartingBalance(parsed)
                                    }
                                },
                                enabled = !isResettingPortfolio && customFreshStartInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SeafoamCyan,
                                    contentColor = Color(0xFF04141C)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("combined_portfolio_custom_fresh_start_btn")
                            ) {
                                Text(
                                    text = "RESET & SET",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (customFreshStartError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = customFreshStartError.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralRed
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "ALL" to "ALL (${activeHoldings.size})",
                            "AI_BOT" to "AI BOT (${activeHoldings.count { !it.isUserManualOnly }})",
                            "PERSONAL" to "PERSONAL (${activeHoldings.count { it.isUserManualOnly }})",
                            "CRYPTO" to "CRYPTO",
                            "STOCKS" to "STOCKS"
                        ).forEach { (key, label) ->
                            val selected = filterMode == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) IndigoPrimary else OceanBgInput)
                                    .clickable { filterMode = key }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredHoldings.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "No active investments match the current filter. When you or your AI bots open positions, they appear here with live P&L.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            for (pos in filteredHoldings) {
                item(key = "bot_port_${pos.symbol}") {
                    val livePx = quotesMap[pos.symbol]?.priceUsd ?: pos.entryPriceUsd
                    val mktVal = pos.quantity * livePx
                    val cost = pos.quantity * pos.entryPriceUsd
                    val pnlUsd = mktVal - cost
                    val pnlPct = if (pos.entryPriceUsd > 0.0) ((livePx - pos.entryPriceUsd) / pos.entryPriceUsd) * 100.0 else 0.0
                    val isCrypto = MarketCatalog.isCryptoSymbol(pos.symbol)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OceanBgCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (pnlUsd >= 0.0) EmeraldGreen.copy(alpha = 0.45f) else CoralRed.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onOpenStockDetail(pos.symbol) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pos.symbol,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SnowTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (pos.isUserManualOnly) HoneyAmber.copy(alpha = 0.2f) else IndigoPrimary.copy(alpha = 0.25f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (pos.isUserManualOnly) "PERSONAL" else "AI BOT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pos.isUserManualOnly) HoneyAmber else SeafoamCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(OceanBgInput)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isCrypto) "CRYPTO" else "STOCK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${"%.4f".format(pos.quantity)} units @ avg ${FormatUtils.formatCurrency(pos.entryPriceUsd, displayCurrency, fxRates)} • Now ${FormatUtils.formatCurrency(livePx, displayCurrency, fxRates)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FormatUtils.formatCurrency(mktVal, displayCurrency, fxRates),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SnowTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${FormatUtils.formatSignedCurrency(pnlUsd, displayCurrency, fxRates)} (${"%+.2f".format(pnlPct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pnlUsd >= 0.0) EmeraldGreen else CoralRed,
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
