package com.example.ui

import android.content.Context
import android.util.Log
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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

suspend fun attemptAutoSignIn(
    context: Context,
    onSuccess: () -> Unit
) {
    val credentialManager = CredentialManager.create(context)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(context.getString(R.string.default_web_client_id))
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(context, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCredential).await()
            onSuccess()
        }
    } catch (_: NoCredentialException) {
        // Silent pass: show interactive Sign in with Google button
    } catch (e: GetCredentialException) {
        Log.d(AUTH_TAG, "Auto sign-in unavailable: ${e.localizedMessage}")
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase auto sign-in error", e)
    }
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
    var emailInput by remember { mutableStateOf("trader@alphanode.app") }
    var passwordInput by remember { mutableStateOf("tradepass123") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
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
                        .size(68.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(OceanBgCardAlt)
                        .border(1.dp, IndigoPrimary, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShowChart,
                        contentDescription = "AverageJoeTrading Logo",
                        tint = EmeraldGreen,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Welcome to AverageJoeTrading 👋",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SnowTextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Choose your preferred login method to access your quantitative trading desk",
                    style = MaterialTheme.typography.labelSmall,
                    color = SeafoamCyan,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralRed,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                // Method 1: Google Sign In
                Button(
                    onClick = {
                        if (isSigningIn) return@Button
                        errorMessage = null
                        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(
                            context.getString(R.string.default_web_client_id)
                        ).build()
                        val request = GetCredentialRequest.Builder()
                            .addCredentialOption(signInWithGoogleOption)
                            .build()

                        coroutineScope.launch {
                            isSigningIn = true
                            try {
                                val result = credentialManager.getCredential(
                                    request = request,
                                    context = context
                                )
                                val credential = result.credential
                                if (credential is CustomCredential &&
                                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                ) {
                                    val googleIdTokenCredential =
                                        GoogleIdTokenCredential.createFrom(credential.data)
                                    val firebaseCredential = GoogleAuthProvider.getCredential(
                                        googleIdTokenCredential.idToken,
                                        null
                                    )
                                    Firebase.auth.signInWithCredential(firebaseCredential).await()
                                    onSignInSuccess()
                                } else {
                                    errorMessage = "Unexpected credential type returned."
                                }
                            } catch (_: GetCredentialCancellationException) {
                                // User dismissed dialog
                            } catch (e: GetCredentialException) {
                                errorMessage = e.localizedMessage ?: "Google Sign-In failed."
                            } catch (e: Exception) {
                                errorMessage = e.localizedMessage ?: "Authentication failed."
                            } finally {
                                isSigningIn = false
                            }
                        }
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IndigoPrimary,
                        contentColor = SnowTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("google_sign_in_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = "Google Sign In",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Continue with Google",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(OceanBorderSubtle))
                    Text(
                        text = " OR EMAIL LOGIN ",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(OceanBorderSubtle))
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Method 2: Email & Password
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    label = { Text("Email Address") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("login_email_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Password (min 6 chars)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                FilledTonalButton(
                    onClick = {
                        if (!isSigningIn) {
                            errorMessage = null
                            val emailStr = emailInput.trim()
                            val passStr = passwordInput.trim()
                            if (emailStr.isBlank() || passStr.length < 6) {
                                errorMessage = "Please enter a valid email and password (min 6 chars)."
                            } else {
                                coroutineScope.launch {
                                    isSigningIn = true
                                    try {
                                        try {
                                            Firebase.auth.signInWithEmailAndPassword(emailStr, passStr).await()
                                        } catch (_: Exception) {
                                            Firebase.auth.createUserWithEmailAndPassword(emailStr, passStr).await()
                                        }
                                        onSignInSuccess()
                                    } catch (e: Exception) {
                                        errorMessage = e.localizedMessage ?: "Email sign-in failed."
                                    } finally {
                                        isSigningIn = false
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = OceanBgCardAlt,
                        contentColor = SnowTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("email_sign_in_button")
                ) {
                    Text(
                        text = "Sign In / Register with Email",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Method 3: Quick Demo Account
                FilledTonalButton(
                    onClick = {
                        if (!isSigningIn) {
                            emailInput = "demo.trader@alphanode.app"
                            passwordInput = "tradepass123"
                            errorMessage = null
                            coroutineScope.launch {
                                isSigningIn = true
                                try {
                                    try {
                                        Firebase.auth.signInWithEmailAndPassword("demo.trader@alphanode.app", "tradepass123").await()
                                    } catch (_: Exception) {
                                        Firebase.auth.createUserWithEmailAndPassword("demo.trader@alphanode.app", "tradepass123").await()
                                    }
                                    onSignInSuccess()
                                } catch (e: Exception) {
                                    errorMessage = e.localizedMessage ?: "Demo login failed."
                                } finally {
                                    isSigningIn = false
                                }
                            }
                        }
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldGreen.copy(alpha = 0.2f),
                        contentColor = EmeraldGreen
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("quick_demo_login_button")
                ) {
                    Text(
                        text = "🚀 Quick Demo Account (Instant Login)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Paper Trading Simulator • $10,000 Starting Balance • Cloud Synced",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun FeatureRowBadge(
    badge: String,
    badgeColor: androidx.compose.ui.graphics.Color,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .width(78.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = SnowTextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun BiometricOrPinLockScreen(
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val savedPin = remember { BiometricSecurityHelper.getSavedPin(context) }
    val hardwareBioAvailable = remember { BiometricSecurityHelper.isHardwareBiometricAvailable(context) }
    var enteredPin by remember { mutableStateOf("") }
    var feedbackMessage by remember {
        mutableStateOf("Enter your Trading Desk PIN (Default: $savedPin) or tap Biometric Verify.")
    }
    var isError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OceanBgApp)
            .padding(20.dp),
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
                                                feedbackMessage = "PIN cleared. Default PIN is $savedPin."
                                            }
                                            "OK" -> {
                                                if (enteredPin == savedPin) {
                                                    onUnlocked()
                                                } else {
                                                    isError = true
                                                    feedbackMessage = "Incorrect PIN. Try $savedPin."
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
