package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BotAccountLedger
import com.example.data.FormatUtils
import com.example.data.LiveBotPnlSummary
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotAccountsLedgerCard(
    account: UserAccount,
    cryptoBotPnlSummary: LiveBotPnlSummary?,
    expertBotPnlSummary: LiveBotPnlSummary?,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onToggleJointBotAccount: () -> Unit,
    onTransferBotFunds: (target: String, amountUsd: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val isJoint = account.jointBotAccountEnabled
    val totalBotCash = account.cryptoBotCashUsd + account.expertBotCashUsd + account.jointBotCashUsd

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.5.dp,
                color = if (isJoint) HoneyAmber.copy(alpha = 0.75f) else SeafoamCyan.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .testTag("bot_accounts_ledger_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header + Separate vs Joint Account Switch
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
                        imageVector = Icons.Filled.AccountBalance,
                        contentDescription = "Bot Accounts & Separate Incomes",
                        tint = if (isJoint) HoneyAmber else SeafoamCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "BOT ACCOUNTS & SEPARATE INCOMES",
                            style = MaterialTheme.typography.labelLarge,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isJoint) {
                                "JOINT POOL ACTIVE • Shared capital, strictly separate incomes"
                            } else {
                                "SEPARATE ACCOUNTS • Dedicated Crypto & Expert pools"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isJoint) HoneyAmber else SeafoamCyan
                        )
                    }
                }

                Switch(
                    checked = isJoint,
                    onCheckedChange = { onToggleJointBotAccount() },
                    modifier = Modifier.testTag("joint_bot_account_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. STRICTLY SEPARATE BOT INCOMES ROW
            Text(
                text = "LIFETIME SEPARATE BOT INCOMES (NEVER MERGED)",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BotIncomeTile(
                    title = "CRYPTO BOT INCOME",
                    settledIncomeUsd = account.cryptoBotIncomeUsd,
                    liveNetPnlUsd = cryptoBotPnlSummary?.lifetimeNetPnlUsd ?: account.cryptoBotIncomeUsd,
                    tradeCount = cryptoBotPnlSummary?.totalSellCount ?: 0,
                    accentColor = SeafoamCyan,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("crypto_bot_separate_income_card")
                )
                BotIncomeTile(
                    title = "EXPERT BOT INCOME",
                    settledIncomeUsd = account.expertBotIncomeUsd,
                    liveNetPnlUsd = expertBotPnlSummary?.lifetimeNetPnlUsd ?: account.expertBotIncomeUsd,
                    tradeCount = expertBotPnlSummary?.totalSellCount ?: 0,
                    accentColor = EmeraldGreen,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expert_bot_separate_income_card")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = OceanBorderSubtle, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // 2. CAPITAL POOLS: SEPARATE OR JOINT
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isJoint) {
                    PoolBalanceCell(
                        label = "JOINT BOT POOL",
                        amountUsd = account.jointBotCashUsd,
                        accentColor = HoneyAmber,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("joint_bot_cash_value")
                    )
                } else {
                    PoolBalanceCell(
                        label = "CRYPTO BOT CASH",
                        amountUsd = account.cryptoBotCashUsd,
                        accentColor = SeafoamCyan,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("crypto_bot_cash_value")
                    )
                    PoolBalanceCell(
                        label = "EXPERT BOT CASH",
                        amountUsd = account.expertBotCashUsd,
                        accentColor = IndigoPrimary,
                        displayCurrency = displayCurrency,
                        fxRates = fxRates,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expert_bot_cash_value")
                    )
                }

                PoolBalanceCell(
                    label = "MAIN WALLET",
                    amountUsd = account.cashUsd,
                    accentColor = EmeraldGreen,
                    displayCurrency = displayCurrency,
                    fxRates = fxRates,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. >80% CRYPTO-TO-STOCK PROTECTION SHIELD BANNER
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(HoneyAmber.copy(alpha = 0.12f))
                    .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("crypto_to_stock_shield_banner")
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Crypto to Stock Protection Shield",
                    tint = HoneyAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CRYPTO -> STOCK SHIELD (> ${BotAccountLedger.CRYPTO_FOR_STOCK_MIN_GAIN_POTENTIAL_PCT.toInt()}% GAIN POTENTIAL ONLY)",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Protected Crypto Pool: ${FormatUtils.formatCurrency(account.cryptoProceedsPoolUsd, displayCurrency, fxRates)} • Crypto proceeds & Crypto Bot funds avoid buying stocks unless Deep Learning gain potential > 80%.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. WALLET <-> BOT ACCOUNT TRANSFER BUTTONS (>= 48.dp touch target)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LedgerTransferChip(
                    label = "+ $50 CRYPTO",
                    bgColor = SeafoamCyan.copy(alpha = 0.18f),
                    borderColor = SeafoamCyan,
                    textColor = SeafoamCyan,
                    onClick = { onTransferBotFunds("CRYPTO", 50.0) },
                    modifier = Modifier.testTag("fund_crypto_bot_50")
                )
                LedgerTransferChip(
                    label = "+ $50 EXPERT",
                    bgColor = EmeraldGreen.copy(alpha = 0.18f),
                    borderColor = EmeraldGreen,
                    textColor = EmeraldGreen,
                    onClick = { onTransferBotFunds("EXPERT", 50.0) },
                    modifier = Modifier.testTag("fund_expert_bot_50")
                )
                LedgerTransferChip(
                    label = "+ $100 JOINT",
                    bgColor = HoneyAmber.copy(alpha = 0.18f),
                    borderColor = HoneyAmber,
                    textColor = HoneyAmber,
                    onClick = { onTransferBotFunds("JOINT", 100.0) },
                    modifier = Modifier.testTag("fund_joint_bot_100")
                )
                if (account.expertBotCashUsd > 0.01) {
                    LedgerTransferChip(
                        label = "RECLAIM EXPERT CASH",
                        bgColor = EmeraldGreen.copy(alpha = 0.18f),
                        borderColor = EmeraldGreen,
                        textColor = EmeraldGreen,
                        onClick = { onTransferBotFunds("RECLAIM_EXPERT", 0.0) },
                        modifier = Modifier.testTag("reclaim_expert_cash_button")
                    )
                }
                if (totalBotCash > 0.01) {
                    LedgerTransferChip(
                        label = "RECLAIM TO WALLET",
                        bgColor = OceanBgCardAlt,
                        borderColor = OceanBorderSubtle,
                        textColor = SnowTextPrimary,
                        onClick = { onTransferBotFunds("RECLAIM_TO_WALLET", 0.0) },
                        modifier = Modifier.testTag("reclaim_bot_cash_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun BotIncomeTile(
    title: String,
    settledIncomeUsd: Double,
    liveNetPnlUsd: Double,
    tradeCount: Int,
    accentColor: Color,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    val incomeColor = if (settledIncomeUsd >= 0.0) EmeraldGreen else CoralRed
    val liveColor = if (liveNetPnlUsd >= 0.0) EmeraldGreen else CoralRed

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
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
            text = FormatUtils.formatSignedCurrency(settledIncomeUsd, displayCurrency, fxRates),
            style = MaterialTheme.typography.titleSmall,
            color = incomeColor,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Live MTM ${FormatUtils.formatSignedCurrency(liveNetPnlUsd, displayCurrency, fxRates)} ($tradeCount closes)",
            style = MaterialTheme.typography.labelSmall,
            color = liveColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PoolBalanceCell(
    label: String,
    amountUsd: Double,
    accentColor: Color,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = FormatUtils.formatCurrency(amountUsd, displayCurrency, fxRates),
            style = MaterialTheme.typography.titleSmall,
            color = SnowTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LedgerTransferChip(
    label: String,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Bold
        )
    }
}
