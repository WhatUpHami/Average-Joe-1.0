package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.ActionToastNotification
import com.example.data.SimpleAiOutlookHelper
import com.example.data.SystemNoticePopup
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
fun SystemNoticePopupDialog(
    notice: SystemNoticePopup,
    onDismiss: () -> Unit,
    onOpenStockWindow: ((String) -> Unit)? = null,
    onBuySuggestedUsd: ((symbol: String, usdAmount: Double) -> Unit)? = null,
    onMuteThisCategory: ((String) -> Unit)? = null,
    onOpenNotificationSettings: (() -> Unit)? = null,
    onTurnKillSwitchBackOn: (() -> Unit)? = null
) {
    val accentColor = when (notice.accentType.uppercase()) {
        "AI" -> SeafoamCyan
        "SUCCESS" -> EmeraldGreen
        "WARNING" -> HoneyAmber
        "ERROR" -> CoralRed
        else -> IndigoPrimary
    }

    val headerIcon = when (notice.accentType.uppercase()) {
        "AI" -> Icons.Filled.AutoAwesome
        "SUCCESS" -> Icons.Filled.CheckCircle
        "WARNING" -> Icons.Filled.Warning
        "ERROR" -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.NotificationsActive
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = OceanBgCard,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(min = 240.dp, max = 660.dp)
                .border(1.5.dp, accentColor.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
                .testTag("system_notice_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header with Category Pill + Title + Top-Right Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accentColor.copy(alpha = 0.16f))
                                .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = headerIcon,
                                contentDescription = notice.categoryTag,
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accentColor.copy(alpha = 0.18f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = notice.categoryTag.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = notice.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_system_notice_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Window",
                            tint = SnowTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // AI Quick Metrics Strip (when Ask AI result is populated)
                if (notice.aiAction != null && !notice.isLoading) {
                    val actionBg = when (notice.aiAction.uppercase()) {
                        "BUY" -> EmeraldGreen
                        "SELL" -> CoralRed
                        else -> IndigoPrimary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NoticeMetricTile(
                            label = "SIGNAL",
                            value = notice.aiAction,
                            valueColor = Color.White,
                            bgColor = actionBg,
                            modifier = Modifier.weight(1f)
                        )
                        NoticeMetricTile(
                            label = "CONFIDENCE",
                            value = "${notice.confidencePct ?: 0}%",
                            valueColor = SeafoamCyan,
                            bgColor = OceanBgInput,
                            modifier = Modifier.weight(1f)
                        )
                        NoticeMetricTile(
                            label = "TARGET / STOP",
                            value = "+${"%.1f".format(notice.rewardPct ?: 0.0)}% / -${"%.1f".format(notice.riskPct ?: 0.0)}%",
                            valueColor = SnowTextPrimary,
                            bgColor = OceanBgInput,
                            modifier = Modifier.weight(1.3f)
                        )
                        NoticeMetricTile(
                            label = "SUGGESTED",
                            value = "\$${"%.0f".format(notice.suggestedUsd ?: 0.0)}",
                            valueColor = HoneyAmber,
                            bgColor = OceanBgInput,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Simplified Plain-English AI Summary Banner (when AI result is shown)
                val isAiPopup = notice.aiAction != null || notice.shortTermOutlook != null || notice.accentType.equals("AI", ignoreCase = true)
                if (!notice.isLoading && isAiPopup && notice.aiAction != null) {
                    val (bottomLine, simpleShort, simpleLong) = remember(notice) {
                        SimpleAiOutlookHelper.simplifyNoticePopup(notice)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgCardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldGreen.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .testTag("notice_simple_ai_summary_card")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "PLAIN-ENGLISH AI SUMMARY (EASY TO READ)",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bottomLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "• $simpleShort\n• $simpleLong",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Dual-Horizon Growth Outlook Strip (when populated by Deep Thinking AI)
                if (!notice.isLoading && (notice.shortTermOutlook != null || notice.longTermOutlook != null)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OceanBgCardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SeafoamCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .testTag("notice_dual_horizon_panel")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "DUAL-HORIZON GROWTH OUTLOOK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeafoamCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!notice.growthHorizonLabel.isNullOrBlank()) {
                                    Text(
                                        text = notice.growthHorizonLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoneyAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!notice.shortTermOutlook.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = OceanBgInput,
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, EmeraldGreen.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(7.dp)) {
                                            Text(
                                                text = "SHORT-TERM GROWTH",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = notice.shortTermOutlook,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SnowTextPrimary
                                            )
                                        }
                                    }
                                }
                                if (!notice.longTermOutlook.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = OceanBgInput,
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, HoneyAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(7.dp)) {
                                            Text(
                                                text = "LONG-TERM GROWTH",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = HoneyAmber,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = notice.longTermOutlook,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SnowTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Full Scrollable Body (never truncated)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OceanBgInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 110.dp, max = 380.dp)
                        .border(1.dp, OceanBorderSubtle, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        if (notice.isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Deep-thinking neural model & Gemini multi-horizon analysis...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (!notice.isLoading && notice.deepReasoningSteps.isNotEmpty()) {
                            Text(
                                text = "DEEP REASONING CHAIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeafoamCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            for ((idx, step) in notice.deepReasoningSteps.withIndex()) {
                                Text(
                                    text = "${idx + 1}. $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Text(
                            text = notice.body,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            ),
                            color = SnowTextPrimary,
                            modifier = Modifier.testTag("system_notice_popup_body")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (onMuteThisCategory != null || onOpenNotificationSettings != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onMuteThisCategory != null && !notice.categoryTag.equals("SYSTEM STATUS", ignoreCase = true)) {
                            DeskActionButton(
                                label = "MUTE ${notice.categoryTag.take(14)}",
                                bgColor = OceanBgCardAlt,
                                onClick = { onMuteThisCategory(notice.categoryTag) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mute_this_notice_type_button")
                            )
                        }
                        if (onOpenNotificationSettings != null) {
                            DeskActionButton(
                                label = "NOTIFICATION SETTINGS",
                                bgColor = OceanBgCardAlt,
                                onClick = {
                                    onDismiss()
                                    onOpenNotificationSettings()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_notif_settings_from_popup_button")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Bottom Action Buttons + Large Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sym = notice.symbol
                    val sugUsd = notice.suggestedUsd ?: 0.0
                    val isKillSwitchNotice = (notice.categoryTag.contains("SECURITY", ignoreCase = true) ||
                        notice.categoryTag.contains("KILL", ignoreCase = true)) &&
                        (notice.title.contains("Kill Switch", ignoreCase = true) ||
                        notice.body.contains("Kill Switch", ignoreCase = true))

                    if (isKillSwitchNotice && onTurnKillSwitchBackOn != null) {
                        DeskActionButton(
                            label = "TURN BACK ON NOW",
                            bgColor = EmeraldGreen,
                            textColor = Color(0xFF04141C),
                            onClick = {
                                onTurnKillSwitchBackOn()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("kill_switch_turn_back_on_button")
                        )
                    } else if (!notice.isLoading && sym != null && notice.aiAction == "BUY" && sugUsd >= 1.0 && onBuySuggestedUsd != null) {
                        DeskActionButton(
                            label = "BUY \$${"%.0f".format(sugUsd)} $sym",
                            bgColor = EmeraldGreen,
                            onClick = {
                                onDismiss()
                                onBuySuggestedUsd(sym, sugUsd)
                            },
                            modifier = Modifier.weight(1.1f)
                        )
                    } else if (!notice.isLoading && sym != null && onOpenStockWindow != null) {
                        DeskActionButton(
                            label = "VIEW $sym CHART",
                            bgColor = OceanBgCardAlt,
                            onClick = {
                                onDismiss()
                                onOpenStockWindow(sym)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DeskActionButton(
                        label = "CLOSE WINDOW",
                        bgColor = IndigoPrimary,
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("close_system_notice_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = modifier.border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (bgColor == OceanBgInput) SlateTextSecondary else Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ActionToastOverlayCard(
    toast: ActionToastNotification,
    onViewDetails: () -> Unit,
    onDismiss: () -> Unit,
    onTurnKillSwitchBackOn: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accentColor = when (toast.accentType.uppercase()) {
        "SUCCESS" -> EmeraldGreen
        "AI" -> SeafoamCyan
        "WARNING" -> HoneyAmber
        "ERROR" -> CoralRed
        else -> IndigoPrimary
    }
    val icon = when (toast.accentType.uppercase()) {
        "SUCCESS" -> Icons.Filled.CheckCircle
        "AI" -> Icons.Filled.AutoAwesome
        "WARNING" -> Icons.Filled.Warning
        "ERROR" -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.NotificationsActive
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = OceanBgCard,
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, accentColor, RoundedCornerShape(14.dp))
            .clickable {
                if (toast.linkedPopup != null) {
                    onViewDetails()
                } else {
                    onDismiss()
                }
            }
            .testTag("action_toast_notification_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accentColor.copy(alpha = 0.18f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = toast.title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = toast.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = toast.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val isKillToast = toast.title.contains("Kill Switch", ignoreCase = true)
            if (isKillToast && onTurnKillSwitchBackOn != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(EmeraldGreen)
                        .clickable {
                            onTurnKillSwitchBackOn()
                            onDismiss()
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                        .testTag("action_toast_turn_back_on_button")
                ) {
                    Text(
                        text = "TURN ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF04141C),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else if (toast.linkedPopup != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(accentColor)
                        .clickable { onViewDetails() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("action_toast_view_button")
                ) {
                    Text(
                        text = "VIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF04141C),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("action_toast_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss notification",
                    tint = SlateTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

