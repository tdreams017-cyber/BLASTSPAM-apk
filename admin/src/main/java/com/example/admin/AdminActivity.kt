package com.example.admin

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.admin.data.local.AdminLanguage
import com.example.admin.ui.AdminDashboardScreen
import com.example.admin.ui.AdminViewModel
import com.example.admin.ui.theme.BlastAdminTheme
import java.util.Locale

class AdminActivity : ComponentActivity() {
    private val viewModel: AdminViewModel by viewModels {
        val app = application as BlastAdminApplication
        AdminViewModel.Factory(app.container.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val localizedContext = remember(settings.language, baseContext) {
                when (settings.language) {
                    AdminLanguage.SYSTEM -> baseContext
                    AdminLanguage.ARABIC -> {
                        val cfg = Configuration(baseContext.resources.configuration)
                        cfg.setLocale(Locale("ar"))
                        baseContext.createConfigurationContext(cfg)
                    }
                    AdminLanguage.ENGLISH -> {
                        val cfg = Configuration(baseContext.resources.configuration)
                        cfg.setLocale(Locale("en"))
                        baseContext.createConfigurationContext(cfg)
                    }
                }
            }
            val layoutDir = when (settings.language) {
                AdminLanguage.ARABIC -> LayoutDirection.Rtl
                AdminLanguage.ENGLISH -> LayoutDirection.Ltr
                AdminLanguage.SYSTEM -> LocalLayoutDirection.current
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalLayoutDirection provides layoutDir,
            ) {
                BlastAdminTheme {
                    AdminDashboardScreen(viewModel = viewModel)
                }
            }
        }
    }
}
