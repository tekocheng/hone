package com.dev.hone.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dev.hone.BuildConfig
import com.dev.hone.R
import com.dev.hone.data.dexopt.AppCacheConfirmMode
import com.dev.hone.data.dexopt.AppCacheEngine
import com.dev.hone.data.dexopt.DexoptEngine
import com.dev.hone.data.dexopt.DexoptMode
import com.dev.hone.data.dexopt.DexoptTarget
import com.dev.hone.data.dexopt.ThemePreference
import com.dev.hone.data.shell.ShizukuStatus
import com.dev.hone.data.updater.UpdateChannel
import com.dev.hone.ui.components.DropdownOption
import com.dev.hone.ui.components.HoneDropdown

@Composable
fun HoneRoot(
    state: HoneUiState,
    onSetTheme: (ThemePreference) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onCycleTheme: (Boolean) -> Unit,
    onSetWizardStep: (Int) -> Unit,
    onOpenWizard: () -> Unit,
    onCompleteWizard: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRefreshAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onSelectMode: (DexoptMode) -> Unit,
    onSelectTarget: (DexoptTarget) -> Unit,
    onOpenPackagePicker: () -> Unit,
    onDismissPackagePicker: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onReloadPackages: () -> Unit,
    onStartDexopt: () -> Unit,
    onCancelTask: () -> Unit,
    onRefreshCaches: () -> Unit,
    onOpenCacheDialog: () -> Unit,
    onDismissCacheDialog: () -> Unit,
    onConfirmWipeCaches: (Boolean, Boolean, Boolean) -> Unit,
    onDismissRebootDialog: () -> Unit,
    onConfirmReboot: () -> Unit,
    onRefreshAppCaches: () -> Unit,
    onOpenAppCacheDialog: () -> Unit,
    onDismissAppCacheDialog: () -> Unit,
    onAppCacheQueryChange: (String) -> Unit,
    onSetIncludeCodeCache: (Boolean) -> Unit,
    onToggleCacheSelection: (String) -> Unit,
    onClearCacheSelection: () -> Unit,
    onToggleExcludeCachePkg: (String) -> Unit,
    onRequestCleanAllAppCaches: () -> Unit,
    onRequestCleanSelectedAppCaches: () -> Unit,
    onDismissAppCacheConfirm: () -> Unit,
    onConfirmCleanAppCaches: () -> Unit,
    onDismissNotice: () -> Unit,
    onClearLog: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onSelectUpdateChannel: (UpdateChannel) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onInstallVerifiedUpdate: () -> Unit,
) {
    AnimatedContent(
        targetState = state.setupCompleted,
        transitionSpec = {
            (fadeIn(tween(240)) + slideInHorizontally(tween(280)) { if (targetState) it / 8 else -it / 8 })
                .togetherWith(fadeOut(tween(180)))
        },
        label = "setup_or_main",
    ) { setupDone ->
        if (!setupDone) {
            HoneSetupWizard(
                state = state,
                onSetTheme = onSetTheme,
                onSetDynamicColor = onSetDynamicColor,
                onStepChange = onSetWizardStep,
                onRefreshAccess = onRefreshAccess,
                onRequestShizuku = onRequestShizuku,
                onRequestNotifications = onRequestNotifications,
                onFinish = onCompleteWizard,
            )
        } else {
            HoneMainScreen(
                state = state,
                onCycleTheme = onCycleTheme,
                onOpenWizard = onOpenWizard,
                onRequestNotifications = onRequestNotifications,
                onRefreshAccess = onRefreshAccess,
                onRequestShizuku = onRequestShizuku,
                onSelectMode = onSelectMode,
                onSelectTarget = onSelectTarget,
                onOpenPackagePicker = onOpenPackagePicker,
                onDismissPackagePicker = onDismissPackagePicker,
                onQueryChange = onQueryChange,
                onSelectPackage = onSelectPackage,
                onReloadPackages = onReloadPackages,
                onStartDexopt = onStartDexopt,
                onCancelTask = onCancelTask,
                onRefreshCaches = onRefreshCaches,
                onOpenCacheDialog = onOpenCacheDialog,
                onDismissCacheDialog = onDismissCacheDialog,
                onConfirmWipeCaches = onConfirmWipeCaches,
                onDismissRebootDialog = onDismissRebootDialog,
                onConfirmReboot = onConfirmReboot,
                onRefreshAppCaches = onRefreshAppCaches,
                onOpenAppCacheDialog = onOpenAppCacheDialog,
                onDismissAppCacheDialog = onDismissAppCacheDialog,
                onAppCacheQueryChange = onAppCacheQueryChange,
                onSetIncludeCodeCache = onSetIncludeCodeCache,
                onToggleCacheSelection = onToggleCacheSelection,
                onClearCacheSelection = onClearCacheSelection,
                onToggleExcludeCachePkg = onToggleExcludeCachePkg,
                onRequestCleanAllAppCaches = onRequestCleanAllAppCaches,
                onRequestCleanSelectedAppCaches = onRequestCleanSelectedAppCaches,
                onDismissAppCacheConfirm = onDismissAppCacheConfirm,
                onConfirmCleanAppCaches = onConfirmCleanAppCaches,
                onDismissNotice = onDismissNotice,
                onClearLog = onClearLog,
                onOpenUpdateDialog = onOpenUpdateDialog,
                onDismissUpdateDialog = onDismissUpdateDialog,
                onSelectUpdateChannel = onSelectUpdateChannel,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onCancelUpdateDownload = onCancelUpdateDownload,
                onGrantInstallPermission = onGrantInstallPermission,
                onInstallVerifiedUpdate = onInstallVerifiedUpdate,
            )
        }
    }
}

@Composable
private fun HoneSetupWizard(
    state: HoneUiState,
    onSetTheme: (ThemePreference) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onStepChange: (Int) -> Unit,
    onRefreshAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRequestNotifications: () -> Unit,
    onFinish: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Hone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Step ${state.wizardStep + 1} of 3",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { (state.wizardStep + 1) / 3f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )
            }

            AnimatedContent(
                targetState = state.wizardStep,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 })
                        .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(220)) { if (forward) -it / 4 else it / 4 })
                        .using(SizeTransform(clip = false))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                label = "wizard_step",
            ) { step ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    when (step) {
                        0 -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_notification),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Sharpen ART bytecode locally",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Hone runs Android dexopt/dexoat compilation and clears system caches safely. Internet access is used only for optional GitHub update checks.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Appearance",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ThemePreference.entries.forEach { pref ->
                                        val selected = state.themePref == pref
                                        if (selected) {
                                            Button(
                                                onClick = { onSetTheme(pref) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text(pref.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { onSetTheme(pref) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text(pref.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .toggleable(
                                            value = supportsDynamic && state.dynamicColor,
                                            enabled = supportsDynamic,
                                            role = Role.Switch,
                                            onValueChange = onSetDynamicColor,
                                        )
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Material You (Dynamic color)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (supportsDynamic) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                            },
                                        )
                                        Text(
                                            text = if (supportsDynamic) {
                                                "Use wallpaper colors on Android 12+. Turn off for Hone's sumi-jade palette."
                                            } else {
                                                "Requires Android 12+. Using Hone's sumi-jade palette."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (supportsDynamic) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                            },
                                        )
                                    }
                                    Switch(
                                        checked = supportsDynamic && state.dynamicColor,
                                        enabled = supportsDynamic,
                                        onCheckedChange = null,
                                    )
                                }
                            }
                        }
                        1 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Connect Root or Shizuku",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Dexopt works on both Root and Shizuku. Inspecting and wiping /data/dalvik-cache requires Root.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = if (state.checkingAccess) "Checking shell access..." else "Active backend: ${state.privilege.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (state.privilege.hasShell) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Shizuku: ${state.shizukuStatus.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (state.shizukuStatus == ShizukuStatus.UNAUTHORIZED) {
                                            Button(
                                                onClick = onRequestShizuku,
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Authorize Shizuku")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onRefreshAccess,
                                            enabled = !state.checkingAccess,
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(if (state.checkingAccess) "Checking..." else "Recheck")
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (state.notificationsAllowed) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Dexopt status notifications",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (state.notificationsAllowed) {
                                        "Notifications are allowed. You will see an ongoing elapsed timer, percentage, Stop action, and completion summary."
                                    } else {
                                        "Allow notifications so Hone can show live progress, a Stop button in the shade, and completion results."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!state.notificationsAllowed) {
                                Button(
                                    onClick = onRequestNotifications,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Allow Notifications")
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.wizardStep > 0) {
                    OutlinedButton(
                        onClick = { onStepChange(state.wizardStep - 1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (state.wizardStep < 2) onStepChange(state.wizardStep + 1) else onFinish()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(if (state.wizardStep < 2) "Continue" else "Open Hone")
                }
            }
        }
    }
}

@Composable
private fun HoneMainScreen(
    state: HoneUiState,
    onCycleTheme: (Boolean) -> Unit,
    onOpenWizard: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRefreshAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onSelectMode: (DexoptMode) -> Unit,
    onSelectTarget: (DexoptTarget) -> Unit,
    onOpenPackagePicker: () -> Unit,
    onDismissPackagePicker: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onReloadPackages: () -> Unit,
    onStartDexopt: () -> Unit,
    onCancelTask: () -> Unit,
    onRefreshCaches: () -> Unit,
    onOpenCacheDialog: () -> Unit,
    onDismissCacheDialog: () -> Unit,
    onConfirmWipeCaches: (Boolean, Boolean, Boolean) -> Unit,
    onDismissRebootDialog: () -> Unit,
    onConfirmReboot: () -> Unit,
    onRefreshAppCaches: () -> Unit,
    onOpenAppCacheDialog: () -> Unit,
    onDismissAppCacheDialog: () -> Unit,
    onAppCacheQueryChange: (String) -> Unit,
    onSetIncludeCodeCache: (Boolean) -> Unit,
    onToggleCacheSelection: (String) -> Unit,
    onClearCacheSelection: () -> Unit,
    onToggleExcludeCachePkg: (String) -> Unit,
    onRequestCleanAllAppCaches: () -> Unit,
    onRequestCleanSelectedAppCaches: () -> Unit,
    onDismissAppCacheConfirm: () -> Unit,
    onConfirmCleanAppCaches: () -> Unit,
    onDismissNotice: () -> Unit,
    onClearLog: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onSelectUpdateChannel: (UpdateChannel) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onInstallVerifiedUpdate: () -> Unit,
) {
    val isDark = when (state.themePref) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    var logExpanded by remember { mutableStateOf(true) }
    val scroll = rememberScrollState()

    val modeOptions = remember {
        DexoptMode.entries.map { DropdownOption(it, it.label, it.summary) }
    }
    val targetOptions = remember {
        DexoptTarget.entries.map { DropdownOption(it, it.label) }
    }
    val filteredPackages = remember(state.packages, state.packageQuery) {
        val q = state.packageQuery.trim().lowercase()
        if (q.isEmpty()) state.packages else state.packages.filter { it.lowercase().contains(q) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_notification),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hone",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.checkingAccess) "Checking shell access..." else state.privilege.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenUpdateDialog) {
                        BadgedBox(
                            badge = {
                                if (state.availableUpdate != null) {
                                    Badge()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = if (state.availableUpdate != null) "App updates, update available" else "App updates",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshAccess,
                        enabled = !state.checkingAccess && !state.runtime.isRunning,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Recheck shell access", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onOpenWizard, enabled = !state.runtime.isRunning) {
                        Icon(Icons.Rounded.SettingsSuggest, contentDescription = "Open setup wizard", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onCycleTheme(isDark) }) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDark) "Switch to light theme" else "Switch to dark theme",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !state.checkingAccess && !state.privilege.hasShell) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Shell access needed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Shizuku: ${state.shizukuStatus.label}. Grant Root for Dexopt and Dalvik cache, or authorize Shizuku for Dexopt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.shizukuStatus == ShizukuStatus.UNAUTHORIZED) {
                                Button(onClick = onRequestShizuku, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Authorize Shizuku")
                                }
                            }
                            OutlinedButton(onClick = onRefreshAccess, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Recheck")
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !state.notificationsAllowed) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Notifications disabled (progress alerts hidden).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRequestNotifications) {
                            Text("Enable")
                        }
                    }
                }
            }

            val bannerText = state.localNotice.ifBlank { state.runtime.statusBanner.orEmpty() }
            AnimatedVisibility(
                visible = bannerText.isNotBlank(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically(),
            ) {
                val isErr = if (state.localNotice.isNotBlank()) state.localNoticeIsError else state.runtime.isBannerError
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp),
                        )
                        if (state.localNotice.isNotBlank()) {
                            IconButton(onClick = onDismissNotice) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Primary focal card: ART Dexopt / Dexoat
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ART Dexopt / Dexoat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Runs cmd package compile with ongoing progress notifications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HoneDropdown(
                        label = "Compilation mode",
                        options = modeOptions,
                        selectedValue = state.mode,
                        onSelect = onSelectMode,
                        enabled = !state.runtime.isRunning,
                    )

                    AnimatedVisibility(visible = state.mode != DexoptMode.BG_JOB) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            HoneDropdown(
                                label = "Target packages",
                                options = targetOptions,
                                selectedValue = state.target,
                                onSelect = onSelectTarget,
                                enabled = !state.runtime.isRunning,
                            )

                            AnimatedVisibility(visible = state.target == DexoptTarget.SINGLE_APP) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Selected package",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !state.runtime.isRunning && state.privilege.hasShell, role = Role.Button) {
                                                onOpenPackagePicker()
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = state.selectedPackage.ifBlank {
                                                    if (state.packages.isEmpty()) "Tap to load apps..." else "Choose an app (${state.packages.size})"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    if (state.packagesError.isNotBlank()) {
                                        Text(state.packagesError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.runtime.isRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val total = state.runtime.total
                            val done = state.runtime.done
                            if (total > 0) {
                                LinearProgressIndicator(
                                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            }
                            Text(
                                text = if (total > 0) {
                                    "${state.runtime.activeLabel}: $done / $total · ${state.runtime.currentPkg}"
                                } else {
                                    "${state.runtime.activeLabel}: ${state.runtime.currentPkg.ifBlank { "Running..." }}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (state.runtime.isRunning) {
                        OutlinedButton(
                            onClick = onCancelTask,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Stop running task")
                        }
                    } else {
                        Button(
                            onClick = onStartDexopt,
                            enabled = state.privilege.hasShell && !state.checkingAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Run ${state.mode.label}")
                        }
                    }
                }
            }

            val appScan = state.appCacheScan
            val appReclaimable = remember(appScan, state.includeCodeCache, state.excludedCachePackages) {
                appScan.reclaimableBytes(state.includeCodeCache, state.excludedCachePackages)
            }
            val appCleanableCount = remember(appScan, state.includeCodeCache, state.excludedCachePackages) {
                appScan.cleanableCount(state.includeCodeCache, state.excludedCachePackages)
            }
            val appSummaryLine = when {
                !state.privilege.hasShell -> "Root or Shizuku required"
                state.scanningAppCaches -> "Scanning app cache folders..."
                appScan.error.isNotBlank() -> appScan.error
                !appScan.loaded -> "Tap Scan to inspect app cache sizes (> 16 KiB)"
                else -> {
                    val exclSuffix = if (state.excludedCachePackages.isNotEmpty()) {
                        ", ${state.excludedCachePackages.size} excluded"
                    } else {
                        ""
                    }
                    val scopeTag = if (appScan.rootScanned) "Internal + external" else "External only"
                    "$scopeTag: ${DexoptEngine.formatBytes(appReclaimable)} across $appCleanableCount app(s)$exclSuffix"
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Caches", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (state.privilege.hasRoot) {
                                "Contents-only cleanup (data & logins untouched)"
                            } else {
                                "External cache + pm trim-caches (internal needs Root)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefreshAppCaches,
                        enabled = state.privilege.hasShell && !state.scanningAppCaches && !state.runtime.isRunning,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan app caches", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = appSummaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (appScan.error.isNotBlank() && state.privilege.hasShell && !state.scanningAppCaches) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenAppCacheDialog,
                        enabled = state.privilege.hasShell && !state.runtime.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Manage Apps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = onRequestCleanAllAppCaches,
                        enabled = state.privilege.hasShell && !state.runtime.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clean All", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            val caches = state.cacheStats
            fun formatStat(stat: com.dev.hone.data.dexopt.CacheDirStats): String = when {
                !state.privilege.hasRoot -> "Root required"
                state.loadingCaches -> "Scanning..."
                !caches.loaded -> "Tap rescan"
                !stat.exists -> "Not present"
                !stat.readable -> "Unreadable (${stat.files} files)"
                else -> "${DexoptEngine.formatBytes(stat.bytes)} (${stat.files} files)"
            }
            val dalvikLabel = formatStat(caches.dalvik)
            val resourceLabel = formatStat(caches.resource)
            val packageLabel = formatStat(caches.packageCache)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("System Caches", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Dalvik/ART, Resource, and Package (Root only; preserves SELinux labels)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = onRefreshCaches,
                        enabled = state.privilege.hasRoot && !state.loadingCaches && !state.runtime.isRunning,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan system caches", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${DexoptEngine.CACHE_PATH_DALVIK}: $dalvikLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${DexoptEngine.CACHE_PATH_RESOURCE}: $resourceLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${DexoptEngine.CACHE_PATH_PACKAGE}: $packageLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (caches.error.isNotBlank() && state.privilege.hasRoot && !state.loadingCaches) {
                    Text(caches.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                OutlinedButton(
                    onClick = onOpenCacheDialog,
                    enabled = state.privilege.hasRoot && !state.runtime.isRunning,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clean Caches")
                }
            }

            if (state.runtime.lines.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val totalLines = state.runtime.lines.size
                    val headerLabel = if (totalLines > 60) "Output log (last 60 of $totalLines)" else "Output log ($totalLines)"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .semantics { stateDescription = if (logExpanded) "Expanded" else "Collapsed" }
                            .clickable(role = Role.Button) { logExpanded = !logExpanded }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(headerLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!state.runtime.isRunning) {
                                TextButton(onClick = onClearLog) { Text("Clear") }
                            }
                            Icon(
                                imageVector = if (logExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AnimatedVisibility(visible = logExpanded) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = state.runtime.lines.takeLast(60).joinToString("\n"),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (state.showPackagePicker) {
        PackagePickerDialog(
            filteredPackages = filteredPackages,
            query = state.packageQuery,
            selectedPackage = state.selectedPackage,
            loadingPackages = state.loadingPackages,
            packagesError = state.packagesError,
            onQueryChange = onQueryChange,
            onSelectPackage = onSelectPackage,
            onReloadPackages = onReloadPackages,
            onDismiss = onDismissPackagePicker,
        )
    }

    if (state.showCacheDialog) {
        SystemCacheDialog(
            cacheStats = state.cacheStats,
            loadingCaches = state.loadingCaches,
            onConfirm = onConfirmWipeCaches,
            onDismiss = onDismissCacheDialog,
        )
    }

    if (state.showAppCacheDialog) {
        AppCacheManagerDialog(
            state = state,
            onAppCacheQueryChange = onAppCacheQueryChange,
            onSetIncludeCodeCache = onSetIncludeCodeCache,
            onToggleCacheSelection = onToggleCacheSelection,
            onClearCacheSelection = onClearCacheSelection,
            onToggleExcludeCachePkg = onToggleExcludeCachePkg,
            onRefreshAppCaches = onRefreshAppCaches,
            onRequestCleanAllAppCaches = onRequestCleanAllAppCaches,
            onRequestCleanSelectedAppCaches = onRequestCleanSelectedAppCaches,
            onDismiss = onDismissAppCacheDialog,
        )
    }

    state.pendingAppCacheConfirm?.let { mode ->
        AppCacheConfirmDialog(
            mode = mode,
            state = state,
            onConfirm = onConfirmCleanAppCaches,
            onDismiss = onDismissAppCacheConfirm,
        )
    }

    if (state.showPostWipeRebootDialog) {
        PostWipeRebootDialog(
            summary = state.postWipeSummary,
            isRebooting = state.isRebooting,
            onConfirm = onConfirmReboot,
            onDismiss = onDismissRebootDialog,
        )
    }

    if (state.showUpdateDialog) {
        UpdateDialog(
            state = state,
            onSelectUpdateChannel = onSelectUpdateChannel,
            onSetAutoCheckUpdates = onSetAutoCheckUpdates,
            onCheckForUpdates = onCheckForUpdates,
            onDownloadUpdate = onDownloadUpdate,
            onCancelUpdateDownload = onCancelUpdateDownload,
            onGrantInstallPermission = onGrantInstallPermission,
            onInstallVerifiedUpdate = onInstallVerifiedUpdate,
            onDismiss = onDismissUpdateDialog,
        )
    }
}

@Composable
private fun PackagePickerDialog(
    filteredPackages: List<String>,
    query: String,
    selectedPackage: String,
    loadingPackages: Boolean,
    packagesError: String,
    onQueryChange: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onReloadPackages: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose package (${filteredPackages.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("Filter package name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    loadingPackages -> Text("Reading installed user packages...", style = MaterialTheme.typography.bodySmall)
                    packagesError.isNotBlank() -> Text(packagesError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    filteredPackages.isEmpty() -> Text("No packages match that filter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(filteredPackages, key = { it }) { pkg ->
                            val selected = pkg == selectedPackage
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onSelectPackage(pkg) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = pkg,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onReloadPackages, enabled = !loadingPackages) {
                Text("Reload")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun SystemCacheDialog(
    cacheStats: com.dev.hone.data.dexopt.SystemCacheStats,
    loadingCaches: Boolean,
    onConfirm: (Boolean, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var cleanDalvik by rememberSaveable { mutableStateOf(true) }
    var cleanResource by rememberSaveable { mutableStateOf(false) }
    var cleanPackage by rememberSaveable { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    fun detailSize(stat: com.dev.hone.data.dexopt.CacheDirStats): String = when {
        loadingCaches -> "Scanning..."
        !cacheStats.loaded -> "Unknown size"
        !stat.exists -> "Not present"
        !stat.readable -> "Unreadable"
        else -> DexoptEngine.formatBytes(stat.bytes)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clean System Caches") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Only files inside each folder are removed so directory permissions and SELinux contexts stay intact. Reboot afterward so Android rebuilds these caches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CacheTargetCheckboxRow(
                    title = "Dalvik / ART Cache",
                    path = "${DexoptEngine.CACHE_PATH_DALVIK}/",
                    detail = detailSize(cacheStats.dalvik),
                    checked = cleanDalvik,
                    onCheckedChange = { cleanDalvik = it },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics { stateDescription = if (showAdvanced) "Expanded" else "Collapsed" }
                        .clickable(role = Role.Button) { showAdvanced = !showAdvanced }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Advanced Options (Resource & Package)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CacheTargetCheckboxRow(
                            title = "Resource Cache",
                            path = "${DexoptEngine.CACHE_PATH_RESOURCE}/",
                            detail = "RRO overlays & theme cache, ${detailSize(cacheStats.resource)}",
                            checked = cleanResource,
                            onCheckedChange = { cleanResource = it },
                        )
                        CacheTargetCheckboxRow(
                            title = "Package Cache",
                            path = "${DexoptEngine.CACHE_PATH_PACKAGE}/",
                            detail = "Parsed APK manifest cache, ${detailSize(cacheStats.packageCache)}",
                            checked = cleanPackage,
                            onCheckedChange = { cleanPackage = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(cleanDalvik, cleanResource, cleanPackage) },
                enabled = cleanDalvik || cleanResource || cleanPackage,
            ) {
                Text("Wipe Selected")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun AppCacheManagerDialog(
    state: HoneUiState,
    onAppCacheQueryChange: (String) -> Unit,
    onSetIncludeCodeCache: (Boolean) -> Unit,
    onToggleCacheSelection: (String) -> Unit,
    onClearCacheSelection: () -> Unit,
    onToggleExcludeCachePkg: (String) -> Unit,
    onRefreshAppCaches: () -> Unit,
    onRequestCleanAllAppCaches: () -> Unit,
    onRequestCleanSelectedAppCaches: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scan = state.appCacheScan
    val query = state.appCacheQuery.trim().lowercase()
    val filteredEntries = remember(scan.entries, query) {
        if (query.isEmpty()) scan.entries else scan.entries.filter { it.packageName.lowercase().contains(query) }
    }
    val globalTrimWillRun = AppCacheEngine.shouldRunGlobalTrim(
        hasRoot = state.privilege.hasRoot,
        includeCodeCache = state.includeCodeCache,
        targetPackages = if (state.selectedCachePackages.isNotEmpty()) state.selectedCachePackages else null,
        excludedPackages = state.excludedCachePackages,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App Caches (${filteredEntries.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.appCacheQuery,
                    onValueChange = onAppCacheQueryChange,
                    label = { Text("Filter package name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val codeEnabled = state.privilege.hasRoot
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = codeEnabled && state.includeCodeCache,
                            enabled = codeEnabled,
                            role = Role.Switch,
                            onValueChange = onSetIncludeCodeCache,
                        )
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Include code_cache",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (codeEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        )
                        Text(
                            text = if (codeEnabled) {
                                "Clears shader and WebView compiled cache (rebuilt on next open)."
                            } else {
                                "Root required to inspect or preserve code_cache."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (codeEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        )
                    }
                    Switch(checked = codeEnabled && state.includeCodeCache, enabled = codeEnabled, onCheckedChange = null)
                }
                if (!globalTrimWillRun) {
                    val reason = when {
                        state.selectedCachePackages.isNotEmpty() -> "selected apps only"
                        state.excludedCachePackages.isNotEmpty() -> "${state.excludedCachePackages.size} excluded app(s)"
                        else -> "code_cache is off"
                    }
                    Text(
                        text = "Global pm trim-caches will be skipped ($reason).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.selectedCachePackages.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${state.selectedCachePackages.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = onClearCacheSelection) { Text("Clear selection") }
                    }
                }
                when {
                    state.scanningAppCaches -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Scanning app cache directories...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    scan.error.isNotBlank() -> Text(scan.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    !scan.loaded -> Text("Tap Rescan to inspect app cache sizes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    filteredEntries.isEmpty() -> Text(
                        text = if (scan.entries.isEmpty()) "No app caches above 16 KiB found." else "No packages match that filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                    ) {
                        items(filteredEntries, key = { it.packageName }) { entry ->
                            val isExcluded = entry.packageName in state.excludedCachePackages
                            val isSelected = entry.packageName in state.selectedCachePackages
                            val breakdown = buildList {
                                if (scan.rootScanned) {
                                    add("Int ${DexoptEngine.formatBytes(entry.internalCacheBytes)}")
                                    if (entry.codeCacheBytes > 0L) {
                                        add("Code ${DexoptEngine.formatBytes(entry.codeCacheBytes)}")
                                    }
                                }
                                if (entry.externalCacheBytes > 0L || !scan.rootScanned) {
                                    add("Ext ${DexoptEngine.formatBytes(entry.externalCacheBytes)}")
                                }
                            }.joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isExcluded, role = Role.Checkbox) {
                                        onToggleCacheSelection(entry.packageName)
                                    }
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    enabled = !isExcluded,
                                    onCheckedChange = null,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = entry.packageName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isExcluded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (isExcluded) "Excluded · $breakdown" else breakdown,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = { onToggleExcludeCachePkg(entry.packageName) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(if (isExcluded) "Kept" else "Keep")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state.selectedCachePackages.isNotEmpty()) {
                Button(
                    onClick = onRequestCleanSelectedAppCaches,
                    enabled = !state.runtime.isRunning,
                ) {
                    Text("Clean Selected (${state.selectedCachePackages.size})")
                }
            } else {
                Button(
                    onClick = onRequestCleanAllAppCaches,
                    enabled = !state.runtime.isRunning,
                ) {
                    Text("Clean All")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onRefreshAppCaches,
                    enabled = !state.scanningAppCaches && !state.runtime.isRunning,
                ) {
                    Text("Rescan")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}

@Composable
private fun AppCacheConfirmDialog(
    mode: AppCacheConfirmMode,
    state: HoneUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedSet = if (mode == AppCacheConfirmMode.SELECTED) state.selectedCachePackages else null
    val runGlobalTrim = AppCacheEngine.shouldRunGlobalTrim(
        hasRoot = state.privilege.hasRoot,
        includeCodeCache = state.includeCodeCache,
        targetPackages = selectedSet,
        excludedPackages = state.excludedCachePackages,
    )
    val scopeText = if (mode == AppCacheConfirmMode.SELECTED) {
        "Clean cache contents for ${state.selectedCachePackages.size} selected app(s)."
    } else if (state.excludedCachePackages.isNotEmpty()) {
        "Clean cache contents for all apps except ${state.excludedCachePackages.size} excluded app(s)."
    } else {
        "Clean cache contents for all apps."
    }
    val trimNote = if (runGlobalTrim) {
        "Android pm trim-caches will run first."
    } else {
        "Global pm trim-caches will be skipped."
    }
    val codeNote = if (state.privilege.hasRoot) {
        if (state.includeCodeCache) "code_cache is included." else "code_cache is preserved."
    } else {
        "Internal /data/user/0 cache requires Root."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == AppCacheConfirmMode.SELECTED) "Clean Selected App Caches?" else "Clean All App Caches?") },
        text = {
            Text(
                text = "$scopeText $codeNote $trimNote User data, databases, shared_prefs, and logins are never touched. No reboot is required.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Clean Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun PostWipeRebootDialog(
    summary: String,
    isRebooting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reboot Recommended") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "Android rebuilds Dalvik/ART, overlay, and package caches on boot. Continuing without rebooting may cause temporary app lag or resource glitches. First boot after wipe takes 1-3 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !isRebooting) {
                Text(if (isRebooting) "Rebooting..." else "Reboot Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Reboot Later")
            }
        },
    )
}

@Composable
private fun UpdateDialog(
    state: HoneUiState,
    onSelectUpdateChannel: (UpdateChannel) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onInstallVerifiedUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val update = state.availableUpdate
    val hasVerifiedApk = state.verifiedUpdateApk != null && !state.downloadingUpdate
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App Updates") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Installed: v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Release channel", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UpdateChannel.entries.forEach { ch ->
                            val selected = state.updateChannel == ch
                            if (selected) {
                                Button(
                                    onClick = { onSelectUpdateChannel(ch) },
                                    enabled = !state.downloadingUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(ch.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectUpdateChannel(ch) },
                                    enabled = !state.downloadingUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(ch.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Text(
                        text = if (state.updateChannel == UpdateChannel.STABLE) {
                            "Offers tagged Stable releases only."
                        } else {
                            "Offers CI pre-releases and newer Stable releases."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .toggleable(
                            value = state.autoCheckUpdates,
                            role = Role.Switch,
                            onValueChange = onSetAutoCheckUpdates,
                        )
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Check automatically on launch", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Checks GitHub Releases silently in the background.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.autoCheckUpdates, onCheckedChange = null)
                }
                if (state.checkingUpdate) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Checking GitHub Releases...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.updateError.isNotBlank()) {
                    Text(
                        text = state.updateError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (update != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = update.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${update.tagName} (${if (update.isPrerelease) "CI pre-release" else "Stable"})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (update.notes.isNotBlank()) {
                                Text(
                                    text = update.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 120.dp)
                                        .verticalScroll(rememberScrollState()),
                                )
                            }
                            if (state.downloadingUpdate) {
                                if (state.downloadProgress < 0) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Downloading and verifying SHA-256...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        progress = { (state.downloadProgress / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = "Downloading and verifying SHA-256 (${state.downloadProgress}%)...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else if (hasVerifiedApk && !state.canInstallPackages) {
                                Text(
                                    text = "Allow Hone to install unknown apps in Android settings before installing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (!state.downloadingUpdate) {
                        TextButton(
                            onClick = onCheckForUpdates,
                            enabled = !state.checkingUpdate,
                        ) {
                            Text("Check Again")
                        }
                    }
                }
                if (state.updateStatus.isNotBlank() && !state.downloadingUpdate) {
                    Text(
                        text = state.updateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            when {
                state.downloadingUpdate -> TextButton(onClick = onCancelUpdateDownload) {
                    Text("Cancel Download")
                }
                hasVerifiedApk && !state.canInstallPackages -> Button(onClick = onGrantInstallPermission) {
                    Text("Allow Install")
                }
                hasVerifiedApk -> Button(onClick = onInstallVerifiedUpdate) {
                    Text("Install Update")
                }
                update != null -> Button(onClick = onDownloadUpdate) {
                    Text("Download & Verify")
                }
                else -> Button(
                    onClick = onCheckForUpdates,
                    enabled = !state.checkingUpdate,
                ) {
                    Text("Check Now")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (state.downloadingUpdate) "Hide" else "Close")
            }
        },
    )
}

@Composable
private fun CacheTargetCheckboxRow(
    title: String,
    path: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                path,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
