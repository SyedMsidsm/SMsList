package com.smlist.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.ui.debug.Block1DebugScreen
import com.smlist.app.ui.logo.SmOpeningScreen
import com.smlist.app.ui.theme.SmsListTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val shouldPlayOpening = savedInstanceState == null && !hasPlayedOpeningThisLaunch
        hasPlayedOpeningThisLaunch = true
        val db = SmsListDatabase.getInstance(applicationContext)

        setContent {
            SmsListTheme {
                var showOpening by rememberSaveable { mutableStateOf(shouldPlayOpening) }
                val taskDao = remember { db.taskDao() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    if (showOpening) {
                        SmOpeningScreen(onFinished = { showOpening = false })
                    } else {
                        Block1DebugScreen(taskDao = taskDao)
                    }
                }
            }
        }
    }

    companion object {
        // Cold-start-only gate: never replay the opening animation on rotation or resume.
        private var hasPlayedOpeningThisLaunch: Boolean = false
    }
}
