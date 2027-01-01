package com.dev.hone

import android.Manifest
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
import com.dev.hone.data.dexopt.AppCacheConfirmMode
import com.dev.hone.data.dexopt.ThemePreference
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startAfterNotifPrompt = savedInstanceState?.getBoolean(KEY_START_AFTER_NOTIF) == true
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
                    onSetTheme = { viewModel.setThemePreference(it) },
                    onSetDynamicColor = { viewModel.setDynamicColor(it) },
                    onCycleTheme = { viewModel.cycleTheme(it) },
                    onSetWizardStep = { viewModel.setWizardStep(it) },
                    onOpenWizard = { viewModel.openSetupWizard() },
                    onCompleteWizard = { viewModel.completeSetupWizard() },
                    onRequestNotifications = { requestNotifPermission(startAfter = false) },
                    onRefreshAccess = { viewModel.refreshAccess(forceRootProbe = true) },
                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                    onSelectMode = { viewModel.selectMode(it) },
                    onSelectTarget = { viewModel.selectTarget(it) },
                    onOpenPackagePicker = { viewModel.setShowPackagePicker(true) },
                    onDismissPackagePicker = { viewModel.setShowPackagePicker(false) },
                    onQueryChange = { viewModel.updatePackageQuery(it) },
                    onSelectPackage = { viewModel.selectPackage(it) },
                    onReloadPackages = { viewModel.loadUserPackages() },
                    onStartDexopt = { startDexoptWithNotificationCheck() },
                    onCancelTask = { viewModel.cancelActiveTask() },
                    onRefreshCaches = { viewModel.refreshCacheStats() },
                    onOpenCacheDialog = { viewModel.setShowCacheDialog(true) },
                    onDismissCacheDialog = { viewModel.setShowCacheDialog(false) },
                    onConfirmWipeCaches = { d, r, p -> viewModel.wipeSystemCachesConfirmed(d, r, p) },
                    onDismissRebootDialog = { viewModel.dismissPostWipeRebootDialog() },
                    onConfirmReboot = { viewModel.rebootSystemNow() },
                    onRefreshAppCaches = { viewModel.refreshAppCaches() },
                    onOpenAppCacheDialog = { viewModel.setShowAppCacheDialog(true) },
                    onDismissAppCacheDialog = { viewModel.setShowAppCacheDialog(false) },
                    onAppCacheQueryChange = { viewModel.updateAppCacheQuery(it) },
                    onSetIncludeCodeCache = { viewModel.setIncludeCodeCache(it) },
                    onToggleCacheSelection = { viewModel.toggleCacheSelection(it) },
                    onClearCacheSelection = { viewModel.clearCacheSelection() },
                    onToggleExcludeCachePkg = { viewModel.toggleExcludeCachePackage(it) },
                    onRequestCleanAllAppCaches = { viewModel.requestCleanAppCaches(AppCacheConfirmMode.ALL) },
                    onRequestCleanSelectedAppCaches = { viewModel.requestCleanAppCaches(AppCacheConfirmMode.SELECTED) },
                    onDismissAppCacheConfirm = { viewModel.dismissAppCacheConfirm() },
                    onConfirmCleanAppCaches = { viewModel.confirmCleanAppCaches() },
                    onDismissNotice = { viewModel.dismissNotice() },
                    onClearLog = { viewModel.clearLog() },
                    onOpenUpdateDialog = { viewModel.setShowUpdateDialog(true) },
                    onDismissUpdateDialog = { viewModel.setShowUpdateDialog(false) },
                    onSelectUpdateChannel = { viewModel.selectUpdateChannel(it) },
                    onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                    onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                    onDownloadUpdate = { viewModel.downloadAvailableUpdate() },
                    onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                    onGrantInstallPermission = { viewModel.openInstallPermissionSettings() },
                    onInstallVerifiedUpdate = { viewModel.installVerifiedUpdate() },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_START_AFTER_NOTIF, startAfterNotifPrompt)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNotificationStatus()
        viewModel.refreshInstallPermission()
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
