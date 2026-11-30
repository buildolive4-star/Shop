package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.SmartShopAiService
import com.example.data.PreferencesManager
import com.example.data.ShopRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainShopShell
import com.example.ui.theme.SmartShopTheme
import com.example.ui.theme.ThemeMode
import com.example.util.AppLanguage
import com.example.util.LocalAppLanguage
import com.example.viewmodel.SmartShopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE setContent, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SmartShopAppRoot()
        }
    }
}

@Composable
fun SmartShopAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesManager(context.applicationContext) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val language by prefs.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.HINDI)
    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.LIGHT)

    val auth = remember { Firebase.auth }
    val authFlow = remember(auth) { auth.authStateFlow() }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    LaunchedEffect(authFlow) {
        authFlow.collect { user ->
            currentUser = user
        }
    }

    SmartShopTheme(themeMode = themeMode) {
        CompositionLocalProvider(LocalAppLanguage provides language) {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    onAuthSuccess = { signedInUser ->
                        currentUser = signedInUser
                    },
                    onLanguageChange = { lang -> scope.launch { prefs.setLanguage(lang) } }
                )
            } else {
                key(user.uid) {
                    val vm: SmartShopViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                SmartShopViewModel(
                                    repository = ShopRepository(db),
                                    aiService = SmartShopAiService(),
                                    prefs = PreferencesManager(app),
                                    currentUserId = user.uid,
                                    currentUserEmail = user.email.orEmpty(),
                                    currentUserName = user.displayName.orEmpty()
                                )
                            }
                        }
                    )
                    MainShopShell(
                        viewModel = vm,
                        onSignOut = {
                            signOutUser(credentialManager, scope) {
                                currentUser = null
                            }
                        }
                    )
                }
            }
        }
    }
}
