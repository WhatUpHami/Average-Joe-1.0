package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AlertNotificationHelper
import com.example.data.CloudAvailability
import com.example.data.UserAccount
import com.example.data.configureAppCheck
import com.example.service.AutoTradeCoordinator
import com.example.ui.BiometricOrPinLockScreen
import com.example.ui.GoogleSignInGateScreen
import com.example.ui.TradingViewModel
import com.example.ui.attemptAutoSignIn
import com.example.ui.signOutUser
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.OceanBgApp
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class PrimaryNavTab(
    val routeId: String,
    val label: String,
    val icon: ImageVector
) {
    DISCOVER("discover", "Watchlist", Icons.Filled.Bookmarks),
    INVEST("invest", "Markets", Icons.Filled.PieChart),
    BOTS("bots", "AI Bots", Icons.Filled.Bolt),
    SYSTEM("system", "Assets", Icons.Filled.AccountBalanceWallet)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        AlertNotificationHelper.ensureChannel(this)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AlphaNodeRootApp()
            }
        }
    }
}

@Composable
fun AlphaNodeRootApp() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var manualSignOutRequested by rememberSaveable { mutableStateOf(false) }
    var sessionCounter by rememberSaveable { mutableIntStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Handled gracefully through AlertNotificationHelper.hasNotificationPermission(context)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AlertNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (nextUser != null) {
                manualSignOutRequested = false
            }
            if (nextUser?.uid != currentUser?.uid) {
                sessionCounter++
            }
            currentUser = nextUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(currentUser, manualSignOutRequested) {
        if (currentUser == null && !manualSignOutRequested) {
            attemptAutoSignIn(context) {
                manualSignOutRequested = false
                currentUser = Firebase.auth.currentUser
            }
        }
    }

    val user = currentUser
    if (user == null) {
        GoogleSignInGateScreen(
            onSignInSuccess = {
                manualSignOutRequested = false
                sessionCounter++
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid, sessionCounter) {
            val sessionStoreOwner = remember(user.uid, sessionCounter) {
                object : ViewModelStoreOwner {
                    override val viewModelStore: ViewModelStore = ViewModelStore()
                }
            }
            DisposableEffect(sessionStoreOwner) {
                onDispose {
                    sessionStoreOwner.viewModelStore.clear()
                }
            }
            CompositionLocalProvider(LocalViewModelStoreOwner provides sessionStoreOwner) {
                val viewModel: TradingViewModel = viewModel(
                    viewModelStoreOwner = sessionStoreOwner,
                    key = "${user.uid}_$sessionCounter",
                    factory = TradingViewModel.provideFactory(context)
                )
                AlphaNodeAuthenticatedTerminal(
                    viewModel = viewModel,
                    userEmail = user.email ?: user.displayName ?: "Cloud Trader",
                    onSignOut = {
                        manualSignOutRequested = true
                        AutoTradeCoordinator.stopService(context)
                        coroutineScope.launch {
                            signOutUser(context)
                            currentUser = null
                            sessionCounter++
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun AlphaNodeSecurityAndHubGate(
    ownerUid: String?,
    account: UserAccount,
    accountAvailability: CloudAvailability,
    sessionUnlocked: Boolean,
    showWalletsHub: Boolean,
    showPrometheusBotHub: Boolean,
    showVaultHub: Boolean,
    onUnlocked: () -> Unit,
    walletsHubContent: @Composable () -> Unit,
    prometheusHubContent: @Composable () -> Unit,
    vaultHubContent: @Composable () -> Unit,
    mainContent: @Composable () -> Unit
) {
    val anySecondaryHubOpen = showWalletsHub ||
        showPrometheusBotHub ||
        showVaultHub

    if (account.biometricLockEnabled && !sessionUnlocked) {
        BiometricOrPinLockScreen(
            ownerUid = ownerUid,
            onUnlocked = onUnlocked
        )
        return
    }

    if (!sessionUnlocked && accountAvailability == CloudAvailability.LOADING && anySecondaryHubOpen) {
        Surface(
            color = OceanBgApp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("security_loading_gate")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = SeafoamCyan)
                    Text(
                        text = "Verifying Desk Security...",
                        style = MaterialTheme.typography.titleMedium,
                        color = SnowTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Checking lock state before opening protected hubs",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
        return
    }

    when {
        showWalletsHub -> walletsHubContent()
        showPrometheusBotHub -> prometheusHubContent()
        showVaultHub -> vaultHubContent()
        else -> mainContent()
    }
}
