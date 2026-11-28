package com.orin.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.orin.app.data.datastore.OrinPreferencesDataStore
import com.orin.app.data.engine.WhatsAppExportParser
import com.orin.app.notification.EmbeddingTriageWorker
import com.orin.app.ui.components.OrinBottomBar
import com.orin.app.ui.components.orinTabs
import com.orin.app.ui.navigation.OrinNavGraph
import com.orin.app.ui.navigation.OrinRoutes
import com.orin.app.ui.navigation.currentRoute
import com.orin.app.ui.theme.OrinTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var prefs: OrinPreferencesDataStore

    @Inject
    lateinit var exportParser: WhatsAppExportParser

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        // Dismiss the system splash screen immediately so we can show our custom Compose one
        splashScreen.setKeepOnScreenCondition { false }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIntent(intent)

        // Determine start destination before first composition to avoid screen flash.
        // runBlocking is intentional here — we read a single DataStore value synchronously
        // during Activity.onCreate before setContent. This is the accepted pattern for
        // SplashScreen API integration and keeps the composition stateless.
        val onboardingDone = runBlocking { prefs.onboardingComplete.first() }

        val nextDestination = if (onboardingDone) OrinRoutes.HOME else OrinRoutes.ONBOARDING

        // Trigger triage on app open (deduplicated)
        if (onboardingDone) {
            val triageRequest = OneTimeWorkRequestBuilder<EmbeddingTriageWorker>().build()
            WorkManager.getInstance(this).enqueueUniqueWork(
                "app_open_triage",
                ExistingWorkPolicy.KEEP,
                triageRequest
            )
        }

        setContent {
            OrinTheme {
                OrinApp(
                    startDestination = OrinRoutes.SPLASH,
                    nextDestination = nextDestination
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (uri != null) {
                lifecycleScope.launch {
                    Toast.makeText(this@MainActivity, "Parsing WhatsApp export...", Toast.LENGTH_SHORT).show()
                    val count = exportParser.parseAndStage(uri)
                    Toast.makeText(this@MainActivity, "Staged $count messages for processing. Sync to extract.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
private fun OrinApp(startDestination: String, nextDestination: String) {
    val navController = rememberNavController()
    val currentRoute  = navController.currentRoute()

    // Bottom nav is shown only on root tabs (Home, Chat Launch, Memory)
    val showBottomBar = currentRoute in orinTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                OrinBottomBar(
                    currentRoute  = currentRoute ?: OrinRoutes.HOME,
                    onTabSelected = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(OrinRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState    = true
                        }
                    },
                )
            }
        }
    ) { innerPadding ->
        OrinNavGraph(
            navController    = navController,
            startDestination = startDestination,
            nextDestination  = nextDestination,
            modifier         = Modifier.padding(innerPadding)
        )
    }
}
