package com.dev.togi

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.dev.togi.ui.TogiScreen
import com.dev.togi.ui.TogiViewModel
import com.dev.togi.ui.theme.TogiTheme

class MainActivity : ComponentActivity() {
    private val viewModel: TogiViewModel by viewModels()

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.startDexopt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsState()
            val darkTheme = state.darkTheme ?: isSystemInDarkTheme()
            TogiTheme(darkTheme = darkTheme) {
                TogiScreen(
                    state = state,
                    onToggleTheme = { viewModel.toggleTheme(it) },
                    onRefreshAccess = { viewModel.refreshAccess(forceRootProbe = true) },
                    onRequestShizuku = { viewModel.requestShizukuPermission() },
                    onSelectMode = { viewModel.selectMode(it) },
                    onSelectTarget = { viewModel.selectTarget(it) },
                    onQueryChange = { viewModel.updatePackageQuery(it) },
                    onSelectPackage = { viewModel.selectPackage(it) },
                    onReloadPackages = { viewModel.loadUserPackages() },
                    onStartDexopt = { startDexoptWithNotificationCheck() },
                    onCancelTask = { viewModel.cancelActiveTask() },
                    onRefreshDalvik = { viewModel.refreshDalvikStats() },
                    onRequestClearDalvik = { viewModel.setShowDalvikConfirm(true) },
                    onDismissClearDalvik = { viewModel.setShowDalvikConfirm(false) },
                    onConfirmClearDalvik = { viewModel.wipeDalvikCacheConfirmed() },
                    onClearLog = { viewModel.clearLog() },
                )
            }
        }
    }

    private fun startDexoptWithNotificationCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        viewModel.startDexopt()
    }
}
