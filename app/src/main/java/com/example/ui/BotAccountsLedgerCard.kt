package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountAssetTotals
import com.example.data.BotAccountLedger
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary

import com.example.data.PortfolioPosition
import com.example.data.TradeRecord
import com.example.data.EquityPoint
import com.example.data.MarketQuoteSummary
import com.example.data.BotFundingSource
import androidx.compose.foundation.clickable

@Composable
fun BotAccountsLedgerCard(
    account: UserAccount,
    cryptoBotPnlSummary: LiveBotPnlSummary?,
    expertBotPnlSummary: LiveBotPnlSummary?,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    assetTotals: AccountAssetTotals? = null,
    trades: List<TradeRecord> = emptyList(),
    positions: List<PortfolioPosition> = emptyList(),
    quotesMap: Map<String, MarketQuoteSummary> = emptyMap(),
    equityHistory: List<EquityPoint> = emptyList(),
    onTransferToBot: ((BotFundingSource, Double) -> Unit)? = null,
    onRebalanceEvenly: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tradableCashUsd = assetTotals?.cashUsd ?: BotAccountLedger.totalTradableUsdIncludingBots(account)

    val cryptoNetGainUsd = assetTotals?.cryptoNetGainUsd
        ?: cryptoBotPnlSummary?.lifetimeNetPnlUsd
        ?: account.cryptoBotIncomeUsd
    val cryptoNetGainPct = assetTotals?.cryptoNetGainPct ?: 0.0
    val cryptoOpenPnlUsd = assetTotals?.cryptoPnlUsd
        ?: cryptoBotPnlSummary?.liveUnrealizedPnlUsd
        ?: 0.0
    val cryptoRealizedUsd = assetTotals?.cryptoRealizedPnlUsd
        ?: cryptoBotPnlSummary?.lifetimeRealizedPnlUsd
        ?: account.cryptoBotIncomeUsd
    val cryptoHoldingsUsd = assetTotals?.cryptoTotalUsd
        ?: cryptoBotPnlSummary?.openValueUsd
        ?: 0.0

    val stockNetGainUsd = assetTotals?.stockNetGainUsd
        ?: expertBotPnlSummary?.lifetimeNetPnlUsd
        ?: account.expertBotIncomeUsd
    val stockNetGainPct = assetTotals?.stockNetGainPct ?: 0.0
    val stockOpenPnlUsd = assetTotals?.stockPnlUsd
        ?: expertBotPnlSummary?.liveUnrealizedPnlUsd
        ?: 0.0
    val stockRealizedUsd = assetTotals?.stockRealizedPnlUsd
        ?: expertBotPnlSummary?.lifetimeRealizedPnlUsd
        ?: account.expertBotIncomeUsd
    val stockHoldingsUsd = assetTotals?.stockTotalUsd
        ?: expertBotPnlSummary?.openValueUsd
        ?: 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.5.dp,
                color = SeafoamCyan.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("bot_accounts_ledger_card")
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
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = "Crypto vs Stocks Gains & Losses",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "CRYPTO VS. STOCKS GAINS & LOSSES",
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Separate gain & loss tracking for Crypto and Stocks from a single cash balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssetClassGainLossTile(
                    title = "CRYPTO GAINS / LOSSES",
                    netGainUsd = cryptoNetGainUsd,
                    netGainPct = cryptoNetGainPct,
                    openPnlUsd = cryptoOpenPnlUsd,
                    realizedPnlUsd = cryptoRealizedUsd,
                    holdingsUsd = cryptoHoldingsUsd,
                    accentColor = SeafoamCyan,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("crypto_gains_losses_card")
                )
                AssetClassGainLossTile(
                    title = "STOCKS GAINS / LOSSES",
                    netGainUsd = stockNetGainUsd,
                    netGainPct = stockNetGainPct,
                    openPnlUsd = stockOpenPnlUsd,
                    realizedPnlUsd = stockRealizedUsd,
                    holdingsUsd = stockHoldingsUsd,
                    accentColor = HoneyAmber,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stocks_gains_losses_card")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Crypto vs. Stocks Losses Chart (1 Minute up to 1 Year)
            CryptoVsStockLossesChart(
                trades = trades,
                positions = positions,
                quotesMap = quotesMap,
                account = account,
                displayCurrency = displayCurrency,
                fxRates = fxRates,
                equityHistory = equityHistory,
                initialTimeframe = LossChartTimeframe.MIN_1,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = OceanBorderSubtle, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Total available tradable cash
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOTAL TRADABLE CASH POOL",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = FormatUtils.formatCurrency(tradableCashUsd, displayCurrency, fxRates),
                    style = MaterialTheme.typography.titleMedium,
                    color = EmeraldGreen,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3 Segregated Bot Wallets
            Text(
                text = "SEGREGATED BOT WALLETS (ISOLATED CAPITAL PER BOT):",
                style = MaterialTheme.typography.labelSmall,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Main Desk Wallet
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        text = "MAIN DESK",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(account.cashUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Crypto Bot Wallet
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF071C26))
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        text = "CRYPTO BOT",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(account.cryptoBotCashUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Expert Bot Wallet
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1C1808))
                        .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        text = "EXPERT BOT",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FormatUtils.formatCurrency(account.expertBotCashUsd, displayCurrency, fxRates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (onTransferToBot != null || onRebalanceEvenly != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Rebalance 33/33/33
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF142436))
                            .border(1.dp, SeafoamCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable { onRebalanceEvenly?.invoke() }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SPLIT 33% EVENLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // +$100 to Crypto Bot
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0B2B20))
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable { onTransferToBot?.invoke(BotFundingSource.CRYPTO_BOT, 100.0) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+$100 CRYPTO",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // +$100 to Expert Bot
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF2B220B))
                            .border(1.dp, HoneyAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable { onTransferToBot?.invoke(BotFundingSource.EXPERT_BOT, 100.0) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+$100 EXPERT",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetClassGainLossTile(
    title: String,
    netGainUsd: Double,
    netGainPct: Double,
    openPnlUsd: Double,
    realizedPnlUsd: Double,
    holdingsUsd: Double,
    accentColor: Color,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    val netColor = if (netGainUsd >= 0.0) EmeraldGreen else CoralRed
    val openColor = if (openPnlUsd >= 0.0) EmeraldGreen else CoralRed

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${FormatUtils.formatSignedCurrency(netGainUsd, displayCurrency, fxRates)} (${"%+.2f".format(netGainPct)}%)",
            style = MaterialTheme.typography.titleSmall,
            color = netColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Open ${FormatUtils.formatSignedCurrency(openPnlUsd, displayCurrency, fxRates)} • Closed ${FormatUtils.formatSignedCurrency(realizedPnlUsd, displayCurrency, fxRates)}",
            style = MaterialTheme.typography.labelSmall,
            color = openColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Holdings ${FormatUtils.formatCurrency(holdingsUsd, displayCurrency, fxRates)}",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
