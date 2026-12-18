package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import com.example.data.CloudRepository
import com.example.data.LocalPreferencesRepository
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.onGoogleSignInClicked
import com.example.data.signOutFromFirebase
import com.example.ui.components.CustomHudEditorScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GamePlayScreen
import com.example.ui.screens.HomeTab
import com.example.ui.screens.MainMenuScreen
import com.example.ui.theme.SumbalBattleRoyaleTheme
import com.example.viewmodel.SumbalViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private enum class AppDestination {
    MENU, IN_GAME, HUD_EDITOR
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val credentialManager = CredentialManager.create(this)
        val prefsRepository = LocalPreferencesRepository(applicationContext)
        val cloudRepository = runCatching { CloudRepository(applicationContext) }.getOrNull()

        setContent {
            SumbalBattleRoyaleTheme {
                val scope = rememberCoroutineScope()
                val firebaseUser by Firebase.auth.authStateFlow().collectAsState(initial = Firebase.auth.currentUser)

                var guestModeActive by remember { mutableStateOf(false) }
                var isSigningIn by remember { mutableStateOf(false) }
                var authError by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    if (firebaseUser == null) {
                        attemptAutoSignIn(
                            context = this@MainActivity,
                            credentialManager = credentialManager,
                            onAuthSuccess = { guestModeActive = false },
                            onUnauthenticated = { /* Wait for explicit Sign-In or Guest Mode choice */ },
                            scope = scope
                        )
                    }
                }

                if (firebaseUser == null && !guestModeActive) {
                    AuthScreen(
                        isSigningIn = isSigningIn,
                        authError = authError,
                        onGoogleSignIn = {
                            isSigningIn = true
                            authError = null
                            onGoogleSignInClicked(
                                context = this@MainActivity,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    guestModeActive = false
                                },
                                onAuthError = { msg ->
                                    isSigningIn = false
                                    authError = msg
                                },
                                scope = scope,
                                onAuthCancelled = { isSigningIn = false }
                            )
                        },
                        onContinueOfflineGuest = { guestModeActive = true }
                    )
                } else {
                    val activeUid = firebaseUser?.uid
                    key(activeUid ?: "guest") {
                        val viewModel = remember(activeUid) {
                            SumbalViewModel(
                                appContext = applicationContext,
                                cloudRepository = if (activeUid != null) cloudRepository else null,
                                prefsRepository = prefsRepository,
                                currentUserId = activeUid,
                                initialDisplayName = firebaseUser?.displayName ?: "SumbalRanger"
                            )
                        }
                        var destination by remember { mutableStateOf(AppDestination.MENU) }
                        var currentTab by remember { mutableStateOf(HomeTab.PLAY) }
                        val settings by viewModel.settings.collectAsState()

                        when (destination) {
                            AppDestination.MENU -> MainMenuScreen(
                                viewModel = viewModel,
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it },
                                onLaunchMatch = { destination = AppDestination.IN_GAME },
                                onOpenHudEditor = { destination = AppDestination.HUD_EDITOR },
                                onSignOutOrSwitchAccount = {
                                    if (activeUid != null) {
                                        signOutFromFirebase(credentialManager, scope)
                                    } else {
                                        guestModeActive = false
                                    }
                                }
                            )
                            AppDestination.HUD_EDITOR -> CustomHudEditorScreen(
                                initialOffsets = settings.hudOffsets,
                                onSave = { newOffsets -> viewModel.saveSettings(settings.copy(hudOffsets = newOffsets)) },
                                onBack = { destination = AppDestination.MENU }
                            )
                            AppDestination.IN_GAME -> GamePlayScreen(
                                viewModel = viewModel,
                                onMatchFinished = { summary ->
                                    viewModel.recordMatchResult(summary)
                                    destination = AppDestination.MENU
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
