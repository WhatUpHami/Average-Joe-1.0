package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SupportedCurrency
import com.example.data.UserAccount
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OptionsArbitrageScreen(
    account: UserAccount,
    displayCurrency: SupportedCurrency,
    fxRates: Map<String, Double>,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val coroutineScope = rememberCoroutineScope()
    var volatilityMode by remember { mutableStateOf("IRON CONDOR") }
    var targetSymbol by remember { mutableStateOf("SPY") }
    var thetaDecayRate by remember { mutableStateOf(482.50) }
    var isExecutingEngine by remember { mutableStateOf(false) }
    var engineLogs by remember {
        mutableStateOf(
            listOf(
                "⚡ [09:30 EST] Prometheus Vol-Arbitrage initialized on $targetSymbol.",
                "⚡ [10:15 EST] Implied Volatility (IV) at 28.4% vs Realized Vol (RV) 19.1%. Spread premium captured.",
                "⚡ [12:00 EST] Delta-neutral rebalancing executed. Gamma risk neutralized.",
                "⚡ [14:30 EST] Theta decay collection active: +$482.50 daily payout secured."
            )
        )
    }

    Scaffold(
        modifier = Modifier.testTag("options_arbitrage_screen"),
        containerColor = OceanBgApp,
        topBar = {
            Surface(
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = SeafoamCyan
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "OPTIONS VOLATILITY & THETA ENGINE",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Institutional Options Straddle & Delta-Neutral Arbitrage",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                    }
                }
            }
        }
    ) { paddingVals ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals)
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "PORTFOLIO GREEKS TELEMETRY",
                                style = MaterialTheme.typography.labelMedium,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Target: $targetSymbol ($volatilityMode)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(EmeraldGreen.copy(alpha = 0.25f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "DELTA NEUTRAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        GreekItem("DELTA (Δ)", "+0.04", EmeraldGreen)
                        GreekItem("GAMMA (Γ)", "0.012", SeafoamCyan)
                        GreekItem("THETA (Θ)", "+$$thetaDecayRate/day", EmeraldGreen)
                        GreekItem("VEGA (ν)", "-142.80", HoneyAmber)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("IRON CONDOR", "STRADDLE", "THETA SCALP").forEach { mode ->
                    val isSel = volatilityMode == mode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSel) IndigoPrimary else OceanBgCardAlt,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (isSel) SeafoamCyan else OceanBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { volatilityMode = mode }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) SnowTextPrimary else SlateTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "AUTONOMOUS VOLATILITY HARVESTER",
                        style = MaterialTheme.typography.labelMedium,
                        color = HoneyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Prometheus continuously sells high implied volatility options premium, capturing IV-RV spread while maintaining strict delta-neutral boundaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    DeskActionButton(
                        label = if (isExecutingEngine) "HARVESTING..." else "EXECUTE VOL ARBITRAGE",
                        bgColor = EmeraldGreen,
                        textColor = Color(0xFF04141C),
                        onClick = {
                            isExecutingEngine = true
                            coroutineScope.launch {
                                delay(1200)
                                thetaDecayRate += 64.50
                                engineLogs = listOf("⚡ [${System.currentTimeMillis()}] Executed $volatilityMode order on $targetSymbol. IV spread captured: +$64.50 theta yield.") + engineLogs
                                isExecutingEngine = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OceanBgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OceanBorderSubtle, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "LIVE ARBITRAGE CONSOLE LOGS",
                        style = MaterialTheme.typography.labelMedium,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    engineLogs.forEach { log ->
                        Text(
                            text = log,
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GreekItem(label: String, valStr: String, color: Color) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(OceanBgCardAlt)
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(8.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = valStr,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
