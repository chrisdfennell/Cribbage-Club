package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutWithCleanup
import com.example.data.CribbageRepository
import com.example.ui.AuthScreen
import com.example.ui.GameTableScreen
import com.example.ui.LobbyScreen
import com.example.ui.theme.CribbageClubTheme
import com.example.viewmodel.CribbageViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            CribbageClubTheme {
                CribbageAppRoot()
            }
        }
    }
}

@Composable
private fun CribbageAppRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        val uid = user.uid
        val displayName = user.displayName?.trim()?.take(40)?.ifBlank { null } ?: "Club Player"
        // Key composition and ViewModel by authenticated uid so account switches or sign-out
        // tear down and recreate listeners cleanly.
        key(uid) {
            AuthenticatedCribbageApp(
                currentUserId = uid,
                currentUserName = displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedCribbageApp(
    currentUserId: String,
    currentUserName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CribbageViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CribbageViewModel(
                    repository = CribbageRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val activeMatch by viewModel.activeMatch.collectAsStateWithLifecycle()
    val currentMatch = activeMatch

    if (currentMatch != null) {
        GameTableScreen(
            matchState = currentMatch,
            viewModel = viewModel
        )
    } else {
        LobbyScreen(
            viewModel = viewModel,
            onSignOut = {
                signOutWithCleanup(
                    credentialManager = credentialManager,
                    scope = scope,
                    beforeSignOut = { viewModel.cleanupActiveSession() }
                )
            }
        )
    }
}
