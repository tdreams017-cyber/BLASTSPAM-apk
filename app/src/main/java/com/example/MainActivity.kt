package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppLanguage
import com.example.notifications.SpamNotificationManager
import com.example.ui.BlastViewModel
import com.example.ui.components.BlastSplashOverlay
import com.example.ui.screens.BlastHomeScreen
import com.example.ui.theme.BlastSpamTheme
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: BlastViewModel by viewModels {
        val app = application as BlastSpamApplication
        BlastViewModel.Factory(app.container.repository, app.container.voiceAudioManager)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Graceful handling even if declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                delay(650L)
                showSplash = false
            }

            val baseContext = LocalContext.current
            val localizedContext = remember(settings.language, baseContext) {
                when (settings.language) {
                    AppLanguage.SYSTEM -> baseContext
                    AppLanguage.ARABIC -> {
                        val cfg = Configuration(baseContext.resources.configuration)
                        cfg.setLocale(Locale("ar"))
                        baseContext.createConfigurationContext(cfg)
                    }
                    AppLanguage.ENGLISH -> {
                        val cfg = Configuration(baseContext.resources.configuration)
                        cfg.setLocale(Locale("en"))
                        baseContext.createConfigurationContext(cfg)
                    }
                }
            }
            val layoutDir = when (settings.language) {
                AppLanguage.ARABIC -> LayoutDirection.Rtl
                AppLanguage.ENGLISH -> LayoutDirection.Ltr
                AppLanguage.SYSTEM -> LocalLayoutDirection.current
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalLayoutDirection provides layoutDir,
            ) {
                BlastSpamTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        BlastHomeScreen(viewModel = viewModel)
                        BlastSplashOverlay(visible = showSplash)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
    }

    override fun onStop() {
        viewModel.setAppForeground(false)
        super.onStop()
    }

    private fun handleIntent(intent: Intent?) {
        val dataString = intent?.dataString
        if (!dataString.isNullOrBlank()) {
            viewModel.handleIncomingDeepLink(dataString)
        }
        val roomId = intent?.getStringExtra(SpamNotificationManager.EXTRA_ROOM_ID)
        if (!roomId.isNullOrBlank()) {
            viewModel.selectRoom(roomId)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
