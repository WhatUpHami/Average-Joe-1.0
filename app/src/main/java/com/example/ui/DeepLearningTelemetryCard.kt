package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DeepLearningAnalyticsExportManager
import com.example.data.DeepLearningTelemetry
import com.example.data.DeepLearningTradingAgent
import com.example.data.DlAnalyticsSnapshotMeta
import com.example.data.EquityPoint
import com.example.data.MarketQuoteSummary
import com.example.data.PortfolioPosition
import com.example.data.SyncDiagnostics
import com.example.data.TradeRecord
import com.example.data.UserAccount
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun TelemetryCountdownChip(meta: DlAnalyticsSnapshotMeta) {
    var nowMs by remember(meta.autoEvery24hEnabled, meta.lastSnapshotEpochMs) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(meta.autoEvery24hEnabled, meta.lastSnapshotEpochMs) {
        if (!meta.autoEvery24hEnabled) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val secLeft = DeepLearningAnalyticsExportManager.secondsUntilNextSnapshot(meta, nowMs)
    val hrs = secLeft / 3600
    val mins = (secLeft % 3600) / 60
    val secs = secLeft % 60
    val countdownLabel = if (meta.autoEvery24hEnabled) {
        "%02dh %02dm %02ds".format(hrs, mins, secs)
    } else {
        "PAUSED"
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(IndigoPrimary.copy(alpha = 0.25f))
            .border(1.dp, SeafoamCyan, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("dl_24h_countdown_chip")
    ) {
        Text(
            text = "NEXT 24H: $countdownLabel",
            style = MaterialTheme.typography.labelSmall,
            color = SeafoamCyan,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun DeepLearningTelemetryCard(
    account: UserAccount,
    positions: List<PortfolioPosition>,
    quotesMap: Map<String, MarketQuoteSummary>,
    trades: List<TradeRecord>,
    equityHistory: List<EquityPoint>,
    dlTelemetryMap: Map<String, DeepLearningTelemetry> = emptyMap(),
    onApplyAccountUpdates: ((Map<String, Any>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ownerUid = account.userId.takeIf { it.isNotBlank() }

    var meta by remember(ownerUid) {
        mutableStateOf(DeepLearningAnalyticsExportManager.loadMeta(context, ownerUid))
    }
    var isGenerating by remember(ownerUid) { mutableStateOf(false) }
    var isAutoTuning by remember(ownerUid) { mutableStateOf(false) }
    var statusFeedback by remember(ownerUid) { mutableStateOf<String?>(null) }
    var statusError by remember(ownerUid) { mutableStateOf(false) }
    var webhookInput by remember(ownerUid, meta.webhookUrl) { mutableStateOf(meta.webhookUrl) }

    val latestAccount by rememberUpdatedState(account)
    val latestPositions by rememberUpdatedState(positions)
    val latestQuotes by rememberUpdatedState(quotesMap)
    val latestTrades by rememberUpdatedState(trades)
    val latestEquity by rememberUpdatedState(equityHistory)
    val latestDlMap by rememberUpdatedState(dlTelemetryMap)
    val latestApplyUpdates by rememberUpdatedState(onApplyAccountUpdates)

    val hasLiveQuotes = SyncDiagnostics.hasAnyProviderQuote(quotesMap)

    LaunchedEffect(ownerUid, hasLiveQuotes) {
        if (ownerUid == null || !hasLiveQuotes) return@LaunchedEffect
        while (true) {
            val isDue = DeepLearningAnalyticsExportManager.isTwentyFourHourSnapshotDue(context, uid = ownerUid)
            if ((meta.latestAiPastePayload.isBlank() || isDue) && !isGenerating && SyncDiagnostics.hasAnyProviderQuote(latestQuotes)) {
                isGenerating = true
                try {
                    meta = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                        context = context,
                        account = latestAccount,
                        positions = latestPositions,
                        quotesMap = latestQuotes,
                        trades = latestTrades,
                        equityHistory = latestEquity,
                        dlTelemetryMap = latestDlMap,
                        triggerSource = "AUTO_24H",
                        explicitUid = ownerUid
                    )
                    statusError = false
                    statusFeedback = "Auto 24-Hour DL Snapshot & Neural Tuning Completed (${meta.lastSavedFileName})."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    statusError = true
                    statusFeedback = e.message ?: "Auto 24H telemetry export deferred."
                } finally {
                    isGenerating = false
                }
            }
            delay(30_000L)
        }
    }

    val activeTuning = DeepLearningTradingAgent.activeAutoTuningFeedback

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, SeafoamCyan.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .testTag("dl_24h_telemetry_card")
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
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = "24-Hour Deep Learning Telemetry",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "24-HOUR DEEP LEARNING TELEMETRY FEED",
                            style = MaterialTheme.typography.labelLarge,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Saves private 24h neural telemetry per account & auto-tunes bots when live quotes are active",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Switch(
                    checked = meta.autoEvery24hEnabled,
                    onCheckedChange = { enabled ->
                        meta = DeepLearningAnalyticsExportManager.setAuto24hEnabled(context, enabled, ownerUid)
                        statusError = false
                        statusFeedback = if (enabled) {
                            "24-Hour automatic DL telemetry & auto-tuning enabled."
                        } else {
                            "24-Hour automatic DL telemetry paused."
                        }
                    },
                    modifier = Modifier.testTag("dl_24h_auto_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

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
                        text = "Last 24H Cycle: ${meta.lastSnapshotTimeLabel} (${meta.totalSnapshotsGenerated} saved)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (meta.lastSavedFileName.isNotBlank()) {
                        Text(
                            text = "Latest snapshot: ${meta.lastSavedFileName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen
                        )
                    } else if (!hasLiveQuotes) {
                        Text(
                            text = "Waiting for verified live provider quotes before exporting.",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber
                        )
                    }
                }
                TelemetryCountdownChip(meta = meta)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgInput)
                    .border(1.dp, EmeraldGreen.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = "Neural Auto-Tuning",
                    tint = EmeraldGreen,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DEEP LEARNING BOTS AUTO-TUNING STATUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeTuning.statusSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary
                    )
                    Text(
                        text = "Calibrated: MinConf ${"%.2f".format(activeTuning.tunedMinConfidence)} | Trail -${"%.1f".format(activeTuning.tunedTrailingStopPct)}% | R:R ${"%.2f".format(activeTuning.tunedMinRrRatio)}x | +${activeTuning.tunedEpochsBonus} Ep",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoneyAmber
                    )
                }
            }

            val behavioralReport = remember(trades, positions, quotesMap) {
                DeepLearningTradingAgent.analyzeHumanTradingBehavior(
                    trades = trades,
                    positions = positions,
                    quotesMap = quotesMap
                )
            }
            val resourceSnapshot = DeepLearningTradingAgent.latestExternalResourceSnapshot

            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OceanBgInput)
                    .border(1.dp, SeafoamCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
                    .testTag("prometheus_behavior_and_resources_panel")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PROMETHEUS WIDENED HUMAN BEHAVIOR & ${resourceSnapshot.activeResourceCount}-RESOURCE FUSION",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "+${"%.1f".format(behavioralReport.multiResourceAccuracyBoostPct)}% Acc",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Behavioral Archetype: ${behavioralReport.primaryBehaviorTendency} (Resilience ${behavioralReport.behavioralResilienceScore}% • Crowd Regime: ${behavioralReport.crowdPsychologyRegime})",
                    style = MaterialTheme.typography.labelSmall,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Herd Risk ${behavioralReport.herdCrowdingVulnerabilityPct}% | Revenge ${behavioralReport.revengeTradingScore}% | Disposition ${"%.2f".format(behavioralReport.dispositionEffectRatio)}x | Trap Shield ${behavioralReport.stopHuntTrapResistancePct}% | Whale Edge +${behavioralReport.whaleVsRetailDivergenceEdgePct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoneyAmber
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Multi-Resource Signals: Fear/Greed ${resourceSnapshot.fearAndGreedIndex}/100 (${resourceSnapshot.fearAndGreedLabel}) • Order-Book Imbalance ${"%.2f".format(resourceSnapshot.krakenOrderBookImbalanceRatio)}x • Whale Netflow ${resourceSnapshot.institutionalWhaleNetflowScore}/100 • VIX ${"%.1f".format(resourceSnapshot.vixMacroVolatilityLevel)} • BTC Dom ${"%.1f".format(resourceSnapshot.btcDominancePct)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    behavioralReport.behavioralParameterVector.forEach { (paramName, paramVal) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(OceanBgInput)
                                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "$paramName: $paramVal%",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                    }
                }
            }

            if (meta.latestAiPastePayload.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "24-HOUR TELEMETRY PACKET (AUTO-SENT TO TUNE DEEP LEARNING BOTS):",
                    style = MaterialTheme.typography.labelSmall,
                    color = HoneyAmber,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OceanBgInput)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = meta.latestAiPastePayload,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = SnowTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeskActionButton(
                    label = if (isAutoTuning) "TUNING..." else "AUTO-TUNE BOTS NOW",
                    bgColor = EmeraldGreen,
                    onClick = {
                        if (isAutoTuning) return@DeskActionButton
                        scope.launch {
                            isAutoTuning = true
                            try {
                                if (meta.latestAiPastePayload.isBlank()) {
                                    meta = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                                        context = context,
                                        account = latestAccount,
                                        positions = latestPositions,
                                        quotesMap = latestQuotes,
                                        trades = latestTrades,
                                        equityHistory = latestEquity,
                                        dlTelemetryMap = latestDlMap,
                                        triggerSource = "MANUAL_AUTOTUNE",
                                        explicitUid = ownerUid
                                    )
                                }
                                val (feedback, updates) = DeepLearningTradingAgent.ingestAndAutoTuneFromTelemetry(
                                    meta.latestAiPastePayload,
                                    latestAccount
                                )
                                latestApplyUpdates?.invoke(updates)
                                statusError = false
                                statusFeedback = "Neural Bots Successfully Auto-Tuned! (${feedback.statusSummary})"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                statusError = true
                                statusFeedback = e.message ?: "Auto-tune blocked: live provider quotes required."
                            } finally {
                                isAutoTuning = false
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("auto_tune_dl_bots_button")
                )

                DeskActionButton(
                    label = "COPY 24H PACKET",
                    bgColor = IndigoPrimary,
                    onClick = {
                        scope.launch {
                            try {
                                if (meta.latestAiPastePayload.isBlank()) {
                                    meta = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                                        context = context,
                                        account = latestAccount,
                                        positions = latestPositions,
                                        quotesMap = latestQuotes,
                                        trades = latestTrades,
                                        equityHistory = latestEquity,
                                        dlTelemetryMap = latestDlMap,
                                        triggerSource = "MANUAL_COPY",
                                        explicitUid = ownerUid
                                    )
                                }
                                val ok = DeepLearningAnalyticsExportManager.copyLatestPayloadToClipboard(
                                    context,
                                    meta.latestAiPastePayload
                                )
                                statusError = false
                                statusFeedback = if (ok) {
                                    "Copied 24H Deep Learning packet to clipboard!"
                                } else {
                                    "Clipboard copy unavailable; private snapshot saved (${meta.lastSavedFileName})."
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                statusError = true
                                statusFeedback = e.message ?: "Cannot generate packet without live provider quotes."
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_24h_dl_payload_button")
                )

                DeskActionButton(
                    label = if (isGenerating) "SAVING..." else "DOWNLOAD 24H",
                    bgColor = SeafoamCyan,
                    textColor = Color(0xFF04141C),
                    onClick = {
                        if (isGenerating) return@DeskActionButton
                        scope.launch {
                            isGenerating = true
                            try {
                                meta = DeepLearningAnalyticsExportManager.generateAndSaveTwentyFourHourSnapshot(
                                    context = context,
                                    account = latestAccount,
                                    positions = latestPositions,
                                    quotesMap = latestQuotes,
                                    trades = latestTrades,
                                    equityHistory = latestEquity,
                                    dlTelemetryMap = latestDlMap,
                                    triggerSource = "MANUAL_DOWNLOAD",
                                    explicitUid = ownerUid
                                )
                                DeepLearningAnalyticsExportManager.copyLatestPayloadToClipboard(
                                    context,
                                    meta.latestAiPastePayload
                                )
                                statusError = false
                                statusFeedback =
                                    "Saved Downloads/${meta.lastSavedFileName} & auto-tuned deep learning bots!"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                statusError = true
                                statusFeedback = e.message ?: "Download blocked: live provider quotes required."
                            } finally {
                                isGenerating = false
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_24h_dl_now_button")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDeskInput(
                    value = webhookInput,
                    onValueChange = { webhookInput = it },
                    label = "Optional Auto-Push HTTPS Webhook URL",
                    isNumber = false,
                    modifier = Modifier.weight(1f)
                )
                DeskActionButton(
                    label = "SAVE URL",
                    bgColor = IndigoPrimary,
                    onClick = {
                        val trimmed = webhookInput.trim()
                        if (!DeepLearningAnalyticsExportManager.isValidWebhookUrl(trimmed)) {
                            statusError = true
                            statusFeedback = "Invalid webhook URL. Must be a public https:// endpoint."
                        } else {
                            meta = DeepLearningAnalyticsExportManager.setWebhookUrl(context, trimmed, ownerUid)
                            statusError = false
                            statusFeedback = if (trimmed.isBlank()) {
                                "Webhook URL cleared (private UID-scoped exports remain active)."
                            } else {
                                "HTTPS Webhook saved! Will auto-POST JSON every 24h."
                            }
                        }
                    },
                    modifier = Modifier.width(92.dp)
                )
                DeskActionButton(
                    label = "SHARE",
                    bgColor = IndigoPrimary,
                    onClick = {
                        if (meta.latestAiPastePayload.isBlank()) {
                            statusError = true
                            statusFeedback = "Generate a verified live telemetry snapshot before sharing."
                        } else {
                            DeepLearningAnalyticsExportManager.shareLatestPayload(
                                context = context,
                                payload = meta.latestAiPastePayload,
                                fileName = meta.lastSavedFileName.ifBlank { "DL_24H_Latest.txt" }
                            )
                        }
                    },
                    modifier = Modifier.width(78.dp)
                )
            }

            if (!statusFeedback.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusFeedback ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (statusError) CoralRed else EmeraldGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
