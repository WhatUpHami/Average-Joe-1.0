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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.SeafoamCyan

data class CriticalApiErrorAlert(
    val id: Long = System.currentTimeMillis(),
    val provider: String, // e.g., "KRAKEN EXCHANGE API", "MARKET DATA API", "GEMINI AI / ENSEMBLE API"
    val title: String,
    val detailMessage: String,
    val endpointOrSymbol: String = "",
    val timestampLabel: String
)

data class ApiErrorDiagnosis(
    val causeCategory: String,
    val whyItHappened: String,
    val recommendedFix: String
)

object ApiErrorDiagnostics {

    /**
     * Translates raw exchange, market data, or AI API exceptions into a clear
     * plain-English explanation of WHY the popup fired and HOW to resolve it.
     */
    fun diagnose(alert: CriticalApiErrorAlert): ApiErrorDiagnosis {
        val blob = "${alert.provider} ${alert.title} ${alert.detailMessage} ${alert.endpointOrSymbol}"
            .lowercase()

        return when {
            blob.contains("keys missing") ||
                blob.contains("invalid key") ||
                blob.contains("kraken_api_key") ||
                blob.contains("api key") && (blob.contains("missing") || blob.contains("invalid") || blob.contains("empty")) ||
                blob.contains("401") -> ApiErrorDiagnosis(
                causeCategory = "MISSING OR INVALID API CREDENTIALS",
                whyItHappened = "The live exchange or API provider rejected authentication because your API Key or Private Secret is missing, mistyped, expired, or revoked.",
                recommendedFix = "Open Settings → Kraken API Keys (or AI Studio Secrets) to re-enter your active key & secret, or switch live trading back to Paper mode."
            )

            blob.contains("permission denied") ||
                blob.contains("invalid signature") ||
                blob.contains("invalid nonce") ||
                blob.contains("403") -> ApiErrorDiagnosis(
                causeCategory = "API PERMISSION OR SIGNATURE MISMATCH",
                whyItHappened = "Kraken blocked the call either because the API key lacks required permissions (Query Funds / Create & Modify Orders) or two rapid requests collided on the cryptographic nonce.",
                recommendedFix = "In your Kraken account API settings, confirm Query Funds and Create & Modify Orders are checked, then tap RETRY API SYNC."
            )

            blob.contains("insufficient funds") ||
                blob.contains("order minimum") ||
                blob.contains("eorder:") ||
                blob.contains("volume minimum") -> ApiErrorDiagnosis(
                causeCategory = "EXCHANGE BALANCE OR MINIMUM ORDER RULE",
                whyItHappened = "Your live Kraken account either does not have enough available USD/crypto balance for this fill, or the order dollar size is below Kraken's minimum lot requirement.",
                recommendedFix = "Check your synced Kraken USD balance, lower your bot order size, or increase order size above Kraken's minimum trade threshold."
            )

            blob.contains("429") ||
                blob.contains("rate limit") ||
                blob.contains("too many requests") ||
                blob.contains("quota") ||
                blob.contains("resource_exhausted") ||
                blob.contains("temporarily locked") -> ApiErrorDiagnosis(
                causeCategory = "PROVIDER RATE LIMIT / THROTTLING",
                whyItHappened = "Too many live quotes, balance syncs, or AI requests were sent inside a short window, so the external provider temporarily paused incoming calls.",
                recommendedFix = "Wait 15–30 seconds for the rate-limit window to clear, then tap RETRY API SYNC."
            )

            blob.contains("timeout") ||
                blob.contains("timed out") ||
                blob.contains("unknownhost") ||
                blob.contains("unable to resolve host") ||
                blob.contains("connectexception") ||
                blob.contains("socket") ||
                blob.contains("network") ||
                blob.contains("eof") -> ApiErrorDiagnosis(
                causeCategory = "NETWORK OR SERVER TIMEOUT",
                whyItHappened = "Your connection to the external server dropped momentarily or the remote provider took too long to reply before the request safety timeout expired.",
                recommendedFix = "Verify internet connectivity and tap RETRY API SYNC—your local positions and settings remain untouched."
            )

            blob.contains("gemini") ||
                blob.contains("ai advisor") ||
                blob.contains("screener") ||
                blob.contains("ensemble") -> ApiErrorDiagnosis(
                causeCategory = "AI ANALYSIS BACKEND INTERRUPTION",
                whyItHappened = "The cloud AI model could not finish scoring this ticker—typically caused by a temporary upstream outage, strict JSON timeout, or missing AI key/quota.",
                recommendedFix = "Tap RETRY API SYNC in a few seconds; your on-device Deep Learning Agent and technical charts continue operating normally."
            )

            blob.contains("500") ||
                blob.contains("502") ||
                blob.contains("503") ||
                blob.contains("504") ||
                blob.contains("service:unavailable") -> ApiErrorDiagnosis(
                causeCategory = "UPSTREAM EXCHANGE / SERVER OUTAGE",
                whyItHappened = "The external exchange or market data provider returned a server-side outage error (5xx). This is an issue on their end, not your account.",
                recommendedFix = "Give the provider a brief moment to recover and tap RETRY API SYNC."
            )

            else -> ApiErrorDiagnosis(
                causeCategory = "EXTERNAL API REQUEST REJECTED",
                whyItHappened = "An external exchange, market data, or AI service returned an unexpected rejection during a live sync or order attempt. This alert surfaces immediately so no trade or balance error fails silently.",
                recommendedFix = "Review the endpoint message above, confirm your API keys and network connection, and tap RETRY API SYNC."
            )
        }
    }
}

@Composable
fun CriticalApiErrorPopupDialog(
    errorAlert: CriticalApiErrorAlert,
    onDismiss: () -> Unit,
    onRetryConnection: (() -> Unit)? = null
) {
    val diagnosis = remember(errorAlert.id, errorAlert.detailMessage, errorAlert.title) {
        ApiErrorDiagnostics.diagnose(errorAlert)
    }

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
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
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
                        .padding(12.dp),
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

                // Plain-English Root Cause & Recommended Fix Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF101F2E))
                        .border(1.2.dp, HoneyAmber.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .testTag("critical_api_error_why_card"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Why this API error occurred",
                            tint = HoneyAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "WHY THIS POPPED UP • ${diagnosis.causeCategory}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Text(
                        text = diagnosis.whyItHappened,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )

                    Text(
                        text = "HOW TO FIX: ${diagnosis.recommendedFix}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeafoamCyan,
                        fontWeight = FontWeight.SemiBold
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
                                .heightIn(min = 48.dp)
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
                            .heightIn(min = 48.dp)
                            .testTag("critical_api_error_dismiss_button")
                    )
                }
            }
        }
    }
}
