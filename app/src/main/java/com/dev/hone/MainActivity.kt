package com.dev.hone

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dev.hone.data.dexopt.ThemePreference
import com.dev.hone.data.updater.PushManager
import com.dev.hone.ui.HoneRoot
import com.dev.hone.ui.HoneViewModel
import com.dev.hone.ui.theme.HoneTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HoneViewModel by viewModels()
    private var startAfterNotifPrompt = false

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshNotificationStatus()
        if (startAfterNotifPrompt) {
            startAfterNotifPrompt = false
            viewModel.startDexopt(notificationsDeniedNotice = !granted)
        }
    }

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshStorageInfo()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startAfterNotifPrompt = savedInstanceState?.getBoolean(KEY_START_AFTER_NOTIF) == true
        handleUpdateIntent(intent)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val darkTheme = when (state.themePref) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }
            HoneTheme(darkTheme = darkTheme, dynamicColor = state.dynamicColor) {
                HoneRoot(
                    state = state,
                    viewModel = viewModel,
                    onRequestNotifications = { requestNotifPermission(startAfter = false) },
                    onStartDexopt = { startDexoptWithNotificationCheck() },
                    onRequestStorageAccess = { requestStorageAccess() },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_START_AFTER_NOTIF, startAfterNotifPrompt)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PushManager.EXTRA_OPEN_UPDATE, false) == true) {
            intent.removeExtra(PushManager.EXTRA_OPEN_UPDATE)
            viewModel.openUpdatesFromNotification()
        }
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            viewModel.openAllFilesAccessSettings()
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
            )
        }
    }

    private fun requestNotifPermission(startAfter: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (startAfter) viewModel.startDexopt()
            return
        }
        viewModel.markAskedNotificationPermission()
        startAfterNotifPrompt = startAfter
        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun startDexoptWithNotificationCheck() {
        val granted = HoneViewModel.isNotificationPermissionGranted(this)
        if (!granted && !viewModel.hasAskedNotificationPermission()) {
            requestNotifPermission(startAfter = true)
            return
        }
        viewModel.startDexopt(notificationsDeniedNotice = !granted)
    }

    private companion object {
        const val KEY_START_AFTER_NOTIF = "start_after_notif_prompt"
    }
}
