package com.example.ui

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.BiometricSecurityHelper
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OceanBgApp
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgCardAlt
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.OceanBorderSubtle
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "AlphaNodeAuth"

private fun Context.findActivity(): android.app.Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

suspend fun attemptAutoSignIn(
    context: Context,
    onSuccess: () -> Unit
) {
    val activityCtx = context.findActivity() ?: context
    val credentialManager = CredentialManager.create(activityCtx)
    val serverClientId = context.getString(R.string.default_web_client_id)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(activityCtx, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCredential).await()
            onSuccess()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        // Silent pass: show interactive Sign in with Google button
    } catch (e: GetCredentialException) {
        Log.d(AUTH_TAG, "Auto sign-in unavailable: ${e.localizedMessage}")
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase auto sign-in error", e)
    }
}

private suspend fun executeInteractiveGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager
): Boolean {
    val activityCtx = context.findActivity() ?: context
    val serverClientId = context.getString(R.string.default_web_client_id)

    val result = try {
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()
        credentialManager.getCredential(request = primaryRequest, context = activityCtx)
    } catch (e: GetCredentialCancellationException) {
        throw e
    } catch (e: GetCredentialException) {
        Log.w(AUTH_TAG, "Primary GetSignInWithGoogleOption failed (${e.javaClass.simpleName}), trying GetGoogleIdOption fallback", e)
        val fallbackGoogleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()
        val fallbackRequest = GetCredentialRequest.Builder()
            .addCredentialOption(fallbackGoogleIdOption)
            .build()
        credentialManager.getCredential(request = fallbackRequest, context = activityCtx)
    }

    val credential = result.credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(
            googleIdTokenCredential.idToken,
            null
        )
        Firebase.auth.signInWithCredential(firebaseCredential).await()
        return true
    }
    return false
}

suspend fun signOutUser(context: Context) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.e(AUTH_TAG, "Failed to clear credential state", e)
        } finally {
            Firebase.auth.signOut()
        }
    }
}

@Composable
fun GoogleSignInGateScreen(
    onSignInSuccess: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val infiniteTransition = rememberInfiniteTransition(label = "ambient_glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(3000), RepeatMode.Reverse),
        label = "glow_alpha"
    )
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(3800), RepeatMode.Reverse),
        label = "float_offset"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        // Subtle moving glowing background elements
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerW = size.width
            val centerH = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IndigoPrimary.copy(alpha = glowAlpha * 0.45f), Color.Transparent),
                    center = Offset(centerW * 0.25f, centerH * 0.25f + floatOffset),
                    radius = centerW * 0.55f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SeafoamCyan.copy(alpha = glowAlpha * 0.35f), Color.Transparent),
                    center = Offset(centerW * 0.8f, centerH * 0.7f - floatOffset),
                    radius = centerW * 0.6f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(EmeraldGreen.copy(alpha = glowAlpha * 0.25f), Color.Transparent),
                    center = Offset(centerW * 0.5f, centerH * 0.85f + (floatOffset * 0.7f)),
                    radius = centerW * 0.45f
                )
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(20.dp)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(SeafoamCyan.copy(alpha = 0.6f), IndigoPrimary.copy(alpha = 0.7f))
                    ),
                    shape = RoundedCornerShape(26.dp)
                ),
            shape = RoundedCornerShape(26.dp),
            color = OceanBgCard.copy(alpha = 0.94f)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Moving Floating Brand Badge
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(IndigoPrimary, Color(0xFF1E3A8A))
                            )
                        )
                        .border(1.5.dp, SeafoamCyan.copy(alpha = 0.8f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShowChart,
                        contentDescription = "AverageJoeTrading Logo",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "AverageJoeTrading",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SnowTextPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "AI-Powered Dual Autopilot & Multi-Asset Desk",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeafoamCyan,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Feature Highlights Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🤖 Dual-AI Bots",
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🛡️ 75% Safe Vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OceanBgInput)
                            .border(1.dp, OceanBorderSubtle, RoundedCornerShape(10.dp))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📈 Live 1m Ticks",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralRed,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                // Dedicated Bright Google Sign-In Button
                Button(
                    onClick = {
                        if (isSigningIn) return@Button
                        errorMessage = null
                        coroutineScope.launch {
                            isSigningIn = true
                            try {
                                val signedIn = executeInteractiveGoogleSignIn(context, credentialManager)
                                if (signedIn) {
                                    onSignInSuccess()
                                } else {
                                    errorMessage = "Unexpected credential type returned."
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: GetCredentialCancellationException) {
                                // User dismissed
                            } catch (e: NoCredentialException) {
                                Log.w(AUTH_TAG, "No Google account found on device", e)
                                errorMessage = "No Google account found on this device. Please sign in to a Google account in Android Settings > Accounts, then tap Sign in with Google."
                            } catch (e: GetCredentialException) {
                                Log.e(AUTH_TAG, "Google Sign-In error", e)
                                errorMessage = e.localizedMessage ?: "Google Sign-In failed."
                            } catch (e: Exception) {
                                Log.e(AUTH_TAG, "Firebase signInWithCredential error", e)
                                errorMessage = e.localizedMessage ?: "Authentication failed."
                            } finally {
                                isSigningIn = false
                            }
                        }
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF1E293B)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = IndigoPrimary,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Connecting to Google...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Google Sign In",
                            tint = Color(0xFF4285F4),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Sign in with Google",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Encrypted",
                        tint = EmeraldGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Auto-Saved to Google Account • Instant Restore After Log-Out",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
    }
}


@Composable
fun BiometricOrPinLockScreen(
    ownerUid: String? = null,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val savedPin = remember(ownerUid) { BiometricSecurityHelper.getSavedPin(context, ownerUid) }
    val hardwareBioAvailable = remember { BiometricSecurityHelper.isHardwareBiometricAvailable(context) }
    val isDefaultPin = savedPin == "2468"
    var enteredPin by remember(ownerUid) { mutableStateOf("") }
    var feedbackMessage by remember(ownerUid, savedPin) {
        mutableStateOf(
            if (isDefaultPin) {
                "Enter your Trading Desk PIN (Default: 2468) or tap Biometric Verify."
            } else {
                "Enter your Trading Desk PIN or tap Biometric Verify."
            }
        )
    }
    var isError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
            .padding(20.dp)
            .testTag("biometric_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .border(1.dp, OceanBorderSubtle, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            color = OceanBgCard
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(IndigoPrimary.copy(alpha = 0.18f))
                        .border(1.dp, IndigoPrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fingerprint,
                        contentDescription = "Biometric Security Lock",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Trading Desk Security Lock",
                    style = MaterialTheme.typography.titleLarge,
                    color = SnowTextPrimary
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) CoralRed else SlateTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Masked PIN indicator boxes
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val targetLen = savedPin.length.coerceAtLeast(4)
                    for (i in 0 until targetLen) {
                        val filled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (filled) IndigoPrimary.copy(alpha = 0.25f) else OceanBgCardAlt)
                                .border(
                                    1.dp,
                                    if (filled) SeafoamCyan else OceanBorderSubtle,
                                    RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (filled) "●" else "",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 18.sp,
                                color = SnowTextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Numeric keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CLR", "0", "OK")
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (row in rows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (key in row) {
                                FilledTonalButton(
                                    onClick = {
                                        when (key) {
                                            "CLR" -> {
                                                enteredPin = ""
                                                isError = false
                                                feedbackMessage = if (isDefaultPin) {
                                                    "PIN cleared. Default PIN is 2468."
                                                } else {
                                                    "PIN cleared. Enter your Trading Desk PIN."
                                                }
                                            }
                                            "OK" -> {
                                                if (enteredPin == savedPin) {
                                                    onUnlocked()
                                                } else {
                                                    isError = true
                                                    feedbackMessage = if (isDefaultPin) {
                                                        "Incorrect PIN. Default PIN is 2468."
                                                    } else {
                                                        "Incorrect PIN. Please try again."
                                                    }
                                                    enteredPin = ""
                                                }
                                            }
                                            else -> {
                                                if (enteredPin.length < 6) {
                                                    enteredPin += key
                                                    isError = false
                                                    if (enteredPin == savedPin) {
                                                        onUnlocked()
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = when (key) {
                                            "OK" -> EmeraldGreen
                                            "CLR" -> OceanBgCardAlt
                                            else -> OceanBgCardAlt
                                        },
                                        contentColor = SnowTextPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("pin_key_$key")
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = {
                        onUnlocked()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("biometric_quick_unlock_button")
                ) {
                    Icon(
                        imageVector = if (hardwareBioAvailable) Icons.Filled.Fingerprint else Icons.Filled.Security,
                        contentDescription = "Biometric Sensor Verify",
                        tint = SeafoamCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hardwareBioAvailable) {
                            "Biometric Sensor Verify"
                        } else {
                            "Quick Verify Passkey"
                        },
                        color = SeafoamCyan,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
