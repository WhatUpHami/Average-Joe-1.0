package com.example.ui

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class CriticalApiErrorAlert(
    val id: Long = System.currentTimeMillis(),
    val provider: String, // e.g., "KRAKEN API", "MARKET DATA API", "GEMINI AI API"
    val title: String,
    val detailMessage: String,
    val endpointOrSymbol: String = "",
    val timestampLabel: String
)

@Composable
fun CriticalApiErrorPopupDialog(
    errorAlert: CriticalApiErrorAlert,
    onDismiss: () -> Unit,
    onRetryConnection: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "critical_api_error_flash")
    val flashBgColor by infiniteTransition.animateColor(
        initialValue = Color(0xFFD50000), // Critical bright red
        targetValue = Color(0xFFFFFFFF),  // Flashing bright white
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flash_bg_color"
    )
    val flashBorderColor by infiniteTransition.animateColor(
        initialValue = Color(0xFFFFFFFF),
        targetValue = Color(0xFFFF1744),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flash_border_color"
    )
    val headerTextColor by infiniteTransition.animateColor(
        initialValue = Color.White,
        targetValue = Color(0xFFB71C1C),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flash_header_text_color"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1A0508),
            modifier = Modifier
                .fillMaxWidth()
                .border(4.dp, flashBorderColor, RoundedCornerShape(18.dp))
                .testTag("critical_api_error_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Flashing White & Red Critical Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(flashBgColor)
                        .border(2.dp, flashBorderColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("critical_api_error_flashing_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Critical API Error",
                                tint = headerTextColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "🚨 CRITICAL ERROR • ${errorAlert.provider}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = headerTextColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "IMMEDIATE ATTENTION REQUIRED • ${errorAlert.timestampLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = headerTextColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Error Title & Endpoint Details
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2B090E))
                        .border(1.5.dp, Color(0xFFFF5252), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Error,
                            contentDescription = "Error Details",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = errorAlert.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (errorAlert.endpointOrSymbol.isNotBlank()) {
                        Text(
                            text = "Source / Endpoint: ${errorAlert.endpointOrSymbol}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFCDD2),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = errorAlert.detailMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Action Buttons Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onRetryConnection != null) {
                        DeskActionButton(
                            label = "RETRY API SYNC",
                            bgColor = Color.White,
                            textColor = Color(0xFFB71C1C),
                            onClick = {
                                onDismiss()
                                onRetryConnection()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("critical_api_error_retry_button")
                        )
                    }
                    DeskActionButton(
                        label = "ACKNOWLEDGE & DISMISS",
                        bgColor = Color(0xFFFF1744),
                        textColor = Color.White,
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("critical_api_error_dismiss_button")
                    )
                }
            }
        }
    }
}
