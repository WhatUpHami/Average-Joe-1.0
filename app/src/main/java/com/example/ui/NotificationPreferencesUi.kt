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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.InAppNotificationChannel
import com.example.data.NotificationPreferences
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
fun NotificationSettingsDialog(
    prefs: NotificationPreferences,
    onUpdatePrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onSetAllInApp: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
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
                .fillMaxWidth(0.95f)
                .heightIn(min = 260.dp, max = 700.dp)
                .border(1.5.dp, SeafoamCyan.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                .testTag("notification_settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                            imageVector = if (prefs.masterInAppPopups) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                            contentDescription = "Notification Controls",
                            tint = if (prefs.masterInAppPopups) SeafoamCyan else HoneyAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "IN-APP NOTIFICATION CENTER",
                                style = MaterialTheme.typography.titleMedium,
                                color = SnowTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Turn ON or OFF every popup, banner, and alert type",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_notif_settings_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Notification Controls",
                            tint = SnowTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    NotificationSettingsCard(
                        prefs = prefs,
                        onUpdatePrefs = onUpdatePrefs,
                        onSetAllInApp = onSetAllInApp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                DeskActionButton(
                    label = "DONE",
                    bgColor = IndigoPrimary,
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("done_notif_settings_button")
                )
            }
        }
    }
}

@Composable
fun NotificationSettingsCard(
    prefs: NotificationPreferences,
    onUpdatePrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onSetAllInApp: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(16.dp))
            .testTag("notification_settings_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = "Notifications",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "IN-APP & PUSH NOTIFICATIONS",
                        style = MaterialTheme.typography.labelLarge,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (prefs.masterInAppPopups) EmeraldGreen.copy(alpha = 0.18f)
                            else CoralRed.copy(alpha = 0.18f)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${prefs.enabledInAppPopupChannelCount()}/${InAppNotificationChannel.entries.size} POPUPS ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (prefs.masterInAppPopups) EmeraldGreen else CoralRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Batch Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DeskActionButton(
                    label = "ALL ON",
                    bgColor = EmeraldGreen,
                    onClick = { onSetAllInApp(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("notif_all_on_button")
                )
                DeskActionButton(
                    label = "RISK + AI ONLY",
                    bgColor = IndigoPrimary,
                    onClick = {
                        onUpdatePrefs {
                            it.copy(
                                masterInAppPopups = true,
                                askAiPopups = true,
                                orderFillPopups = false,
                                cryptoBotPopups = false,
                                expertBotPopups = false,
                                priceAlertPopups = true,
                                riskAndErrorPopups = true,
                                systemAndSettingsPopups = false
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("notif_quiet_mode_button")
                )
                DeskActionButton(
                    label = "MUTE ALL",
                    bgColor = CoralRed,
                    onClick = { onSetAllInApp(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("notif_mute_all_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Master In-App Popups Switch
            NotificationToggleRow(
                title = "Master In-App Popup Windows",
                subtitle = "Global ON/OFF switch for automatic modal popup alerts inside the app",
                checked = prefs.masterInAppPopups,
                onCheckedChange = { enabled ->
                    onUpdatePrefs { it.copy(masterInAppPopups = enabled) }
                },
                accent = if (prefs.masterInAppPopups) EmeraldGreen else HoneyAmber,
                tag = "notif_switch_master_popups"
            )

            // Top Notification Banner Switch
            NotificationToggleRow(
                title = "Top Live Status Notification Banner",
                subtitle = "Show/hide the live scrollable status banner below the account strip",
                checked = prefs.topNotificationBanner,
                onCheckedChange = { enabled ->
                    onUpdatePrefs { it.copy(topNotificationBanner = enabled) }
                },
                accent = SeafoamCyan,
                tag = "notif_switch_top_banner"
            )

            HorizontalDivider(
                color = OceanBorderSubtle,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                text = "INDIVIDUAL IN-APP POPUP TYPES",
                style = MaterialTheme.typography.labelMedium,
                color = SeafoamCyan,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            for (channel in InAppNotificationChannel.entries) {
                val enabled = prefs.isChannelEnabled(channel)
                NotificationToggleRow(
                    title = channel.title,
                    subtitle = channel.description,
                    checked = enabled,
                    enabled = prefs.masterInAppPopups,
                    onCheckedChange = { next ->
                        onUpdatePrefs { it.withChannel(channel, next) }
                    },
                    accent = IndigoPrimary,
                    tag = "notif_switch_${channel.name.lowercase()}"
                )
            }

            HorizontalDivider(
                color = OceanBorderSubtle,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                text = "ANDROID SYSTEM TRAY PUSH TYPES",
                style = MaterialTheme.typography.labelMedium,
                color = HoneyAmber,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            NotificationToggleRow(
                title = "Push: Buy, Sell & Trailing Stop Fills",
                subtitle = "Android status bar alert when 24/7 bots or desk execute orders",
                checked = prefs.androidPushTradeFills,
                onCheckedChange = { next ->
                    onUpdatePrefs { it.copy(androidPushTradeFills = next) }
                },
                accent = EmeraldGreen,
                tag = "notif_push_trade_fills"
            )
            NotificationToggleRow(
                title = "Push: Price & RSI Alert Triggers",
                subtitle = "Android status bar alert when custom target triggers hit",
                checked = prefs.androidPushPriceAlerts,
                onCheckedChange = { next ->
                    onUpdatePrefs { it.copy(androidPushPriceAlerts = next) }
                },
                accent = HoneyAmber,
                tag = "notif_push_price_alerts"
            )
            NotificationToggleRow(
                title = "Push: Daily Loss & Risk Guard Alerts",
                subtitle = "Android status bar alert if daily loss guardrail pauses bots",
                checked = prefs.androidPushRiskGuards,
                onCheckedChange = { next ->
                    onUpdatePrefs { it.copy(androidPushRiskGuards = next) }
                },
                accent = CoralRed,
                tag = "notif_push_risk_guards"
            )
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
    tag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(OceanBgInput)
            .border(
                1.dp,
                if (checked && enabled) accent.copy(alpha = 0.35f) else OceanBorderSubtle,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) SnowTextPrimary else SlateTextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
