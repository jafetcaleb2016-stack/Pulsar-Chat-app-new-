package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.crypto.E2eeCryptoManager
import com.example.data.media.SoundStickerAudioEngine
import com.example.data.model.DarkModeOption
import com.example.data.notifications.PulsarNotificationManager
import com.example.data.preferences.ThemePreferences
import com.example.data.repository.ChatRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.MainAppHost
import com.example.ui.theme.PulsarChatTheme
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
    }
}

@Composable
fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val themePrefs = remember(context) { ThemePreferences(context) }
    val darkMode by themePrefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = DarkModeOption.DARK)

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    PulsarChatTheme(darkModeOption = darkMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { currentUser = auth.currentUser })
        } else {
            val uid = user.uid
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { }
            )
            LaunchedEffect(uid) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            key(uid) {
                val mainViewModel: MainViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            val repo = ChatRepository(
                                db = db,
                                crypto = E2eeCryptoManager(app)
                            )
                            MainViewModel(
                                repository = repo,
                                audioEngine = SoundStickerAudioEngine(app),
                                notificationManager = PulsarNotificationManager(app),
                                themePreferences = themePrefs,
                                currentUserId = uid
                            )
                        }
                    }
                )
                MainAppHost(viewModel = mainViewModel)
            }
        }
    }
}
