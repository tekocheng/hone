package com.dev.togi.ui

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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.dexopt.ThemePreference
import com.dev.togi.data.shell.ShizukuStatus
import com.dev.togi.ui.components.DropdownOption
import com.dev.togi.ui.components.TogiDropdown

@Composable
fun TogiRoot(
    state: TogiUiState,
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
    onDismissNotice: () -> Unit,
    onClearLog: () -> Unit,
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
            TogiSetupWizard(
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
            TogiMainScreen(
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
                onDismissNotice = onDismissNotice,
                onClearLog = onClearLog,
            )
        }
    }
}

@Composable
private fun TogiSetupWizard(
    state: TogiUiState,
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
                        text = "研ぎ  Togi",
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
                                    Text(
                                        text = "研",
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Sharpen ART bytecode offline",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Togi runs Android dexopt/dexoat compilation and clears /data/dalvik-cache safely with no internet permission.",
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
                                                "Use wallpaper colors on Android 12+. Turn off for Togi's sumi-jade palette."
                                            } else {
                                                "Requires Android 12+. Using Togi's sumi-jade palette."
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
                                        "Allow notifications so Togi can show live progress, a Stop button in the shade, and completion results."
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
                    Text(if (state.wizardStep < 2) "Continue" else "Open Togi")
                }
            }
        }
    }
}

@Composable
private fun TogiMainScreen(
    state: TogiUiState,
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
    onDismissNotice: () -> Unit,
    onClearLog: () -> Unit,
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
                            Text(
                                text = "研",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Togi",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (state.checkingAccess) "Checking shell access..." else state.privilege.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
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

                    TogiDropdown(
                        label = "Compilation mode",
                        options = modeOptions,
                        selectedValue = state.mode,
                        onSelect = onSelectMode,
                        enabled = !state.runtime.isRunning,
                    )

                    AnimatedVisibility(visible = state.mode != DexoptMode.BG_JOB) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            TogiDropdown(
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

            val caches = state.cacheStats
            fun formatStat(stat: com.dev.togi.data.dexopt.CacheDirStats): String = when {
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
        AlertDialog(
            onDismissRequest = onDismissPackagePicker,
            title = { Text("Choose package (${filteredPackages.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.packageQuery,
                        onValueChange = onQueryChange,
                        label = { Text("Filter package name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    when {
                        state.loadingPackages -> Text("Reading installed user packages...", style = MaterialTheme.typography.bodySmall)
                        state.packagesError.isNotBlank() -> Text(state.packagesError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        filteredPackages.isEmpty() -> Text("No packages match that filter.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        ) {
                            items(filteredPackages, key = { it }) { pkg ->
                                val selected = pkg == state.selectedPackage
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
                TextButton(onClick = onReloadPackages, enabled = !state.loadingPackages) {
                    Text("Reload")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPackagePicker) {
                    Text("Close")
                }
            },
        )
    }

    if (state.showCacheDialog) {
        var cleanDalvik by rememberSaveable { mutableStateOf(true) }
        var cleanResource by rememberSaveable { mutableStateOf(false) }
        var cleanPackage by rememberSaveable { mutableStateOf(false) }
        var showAdvanced by rememberSaveable { mutableStateOf(false) }
        val caches = state.cacheStats
        fun detailSize(stat: com.dev.togi.data.dexopt.CacheDirStats): String = when {
            state.loadingCaches -> "Scanning..."
            !caches.loaded -> "Unknown size"
            !stat.exists -> "Not present"
            !stat.readable -> "Unreadable"
            else -> DexoptEngine.formatBytes(stat.bytes)
        }
        AlertDialog(
            onDismissRequest = onDismissCacheDialog,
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
                        detail = detailSize(caches.dalvik),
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
                                detail = "RRO overlays & theme cache, ${detailSize(caches.resource)}",
                                checked = cleanResource,
                                onCheckedChange = { cleanResource = it },
                            )
                            CacheTargetCheckboxRow(
                                title = "Package Cache",
                                path = "${DexoptEngine.CACHE_PATH_PACKAGE}/",
                                detail = "Parsed APK manifest cache, ${detailSize(caches.packageCache)}",
                                checked = cleanPackage,
                                onCheckedChange = { cleanPackage = it },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmWipeCaches(cleanDalvik, cleanResource, cleanPackage) },
                    enabled = cleanDalvik || cleanResource || cleanPackage,
                ) {
                    Text("Wipe Selected")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCacheDialog) {
                    Text("Cancel")
                }
            },
        )
    }

    if (state.showPostWipeRebootDialog) {
        AlertDialog(
            onDismissRequest = onDismissRebootDialog,
            title = { Text("Reboot Recommended") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.postWipeSummary.isNotBlank()) {
                        Text(
                            text = state.postWipeSummary,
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
                Button(onClick = onConfirmReboot, enabled = !state.isRebooting) {
                    Text(if (state.isRebooting) "Rebooting..." else "Reboot Now")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRebootDialog) {
                    Text("Reboot Later")
                }
            },
        )
    }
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
