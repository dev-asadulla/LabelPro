package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.signOutSafely
import com.example.data.repository.AdminRepository
import com.example.data.repository.LabelProRepository
import com.example.data.repository.ReviewRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainShell
import com.example.ui.state.AppViewModel
import com.example.ui.theme.LabelProTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LabelProAppRoot(activity = this)
        }
    }
}

@Composable
private fun LabelProAppRoot(activity: ComponentActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    val systemDark = isSystemInDarkTheme()
    var userDarkTheme by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val effectiveDarkTheme = userDarkTheme ?: systemDark

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        DisposableEffect(effectiveDarkTheme) {
            activity.enableEdgeToEdge(
                statusBarStyle = if (effectiveDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                },
                navigationBarStyle = if (effectiveDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
            )
            onDispose {}
        }
        LabelProTheme(darkTheme = effectiveDarkTheme, language = "en") {
            AuthScreen(
                darkTheme = effectiveDarkTheme,
                onToggleTheme = { userDarkTheme = !effectiveDarkTheme },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        key(user.uid) {
            val vm: AppViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        AppViewModel(
                            repo = LabelProRepository(db),
                            adminRepo = AdminRepository(db),
                            reviewRepo = ReviewRepository(db),
                            currentUserId = user.uid,
                            currentUserEmail = user.email.orEmpty(),
                            currentUserDisplayName = user.displayName.orEmpty(),
                            currentUserPhotoUrl = user.photoUrl?.toString().orEmpty(),
                            initialDarkTheme = effectiveDarkTheme
                        )
                    }
                }
            )
            val darkTheme by vm.darkTheme.collectAsStateWithLifecycle()
            val language by vm.language.collectAsStateWithLifecycle()
            LaunchedEffect(darkTheme) {
                userDarkTheme = darkTheme
            }
            DisposableEffect(darkTheme) {
                activity.enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }
            LabelProTheme(darkTheme = darkTheme, language = language) {
                MainShell(
                    viewModel = vm,
                    onSignOut = {
                        signOutSafely(
                            credentialManager = credentialManager,
                            scope = scope,
                            onComplete = { currentUser = null }
                        )
                    }
                )
            }
        }
    }
}
