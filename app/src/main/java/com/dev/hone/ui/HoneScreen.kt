package com.dev.hone.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dev.hone.BuildConfig
import com.dev.hone.R
import com.dev.hone.data.dexopt.AppCacheConfirmMode
import com.dev.hone.data.dexopt.ThemePreference
import com.dev.hone.data.shell.ShizukuStatus
import com.dev.hone.data.updater.AppChangelog
import com.dev.hone.data.updater.ChangelogRelease
import com.dev.hone.data.updater.UpdateChannel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun HoneRoot(
    state: HoneUiState,
    viewModel: HoneViewModel,
    onRequestNotifications: () -> Unit,
    onStartDexopt: () -> Unit,
    onRequestStorageAccess: () -> Unit,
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
                onSetTheme = { viewModel.setThemePreference(it) },
                onSetDynamicColor = { viewModel.setDynamicColor(it) },
                onStepChange = { viewModel.setWizardStep(it) },
                onRefreshAccess = { viewModel.refreshAccess(forceRootProbe = true) },
                onRequestShizuku = { viewModel.requestShizukuPermission() },
                onRequestNotifications = onRequestNotifications,
                onFinish = { viewModel.completeSetupWizard() },
            )
        } else {
            HoneAppShell(
                state = state,
                viewModel = viewModel,
                onRequestNotifications = onRequestNotifications,
                onStartDexopt = onStartDexopt,
                onRequestStorageAccess = onRequestStorageAccess,
            )
        }
    }
}

@Composable
private fun HoneAppShell(
    state: HoneUiState,
    viewModel: HoneViewModel,
    onRequestNotifications: () -> Unit,
    onStartDexopt: () -> Unit,
    onRequestStorageAccess: () -> Unit,
) {
    val isDark = when (state.themePref) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    val filteredPackages = remember(state.packages, state.packageQuery) {
        val q = state.packageQuery.trim().lowercase()
        if (q.isEmpty()) state.packages else state.packages.filter { it.lowercase().contains(q) }
    }
    var appMenuExpanded by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }
    val tabs = HoneTab.entries
    val pagerState = rememberPagerState(
        initialPage = state.activeTab.ordinal,
        pageCount = { tabs.size },
    )
    val pagerScope = rememberCoroutineScope()
    val selectedPage by remember(pagerState) { derivedStateOf { pagerState.targetPage } }

    val currentActiveTab by rememberUpdatedState(state.activeTab)

    LaunchedEffect(state.activeTab) {
        val target = state.activeTab.ordinal
        if (pagerState.targetPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val tab = tabs.getOrNull(page) ?: return@collect
                if (tab != currentActiveTab) {
                    viewModel.selectTab(tab)
                }
            }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_notification),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hone",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (state.checkingAccess) "Checking shell access..." else state.privilege.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.privilege.hasShell) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.refreshActiveWorkspace() },
                                enabled = !state.checkingAccess && !state.runtime.isRunning,
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Refresh access and current view",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                IconButton(onClick = { appMenuExpanded = true }) {
                                    BadgedBox(
                                        badge = {
                                            if (state.availableUpdate != null) {
                                                Badge()
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = if (state.availableUpdate != null) "Menu, update available" else "Menu",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = appMenuExpanded,
                                    onDismissRequest = { appMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (state.availableUpdate != null) "App Updates (New)" else "App Updates")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.SystemUpdate,
                                                contentDescription = null,
                                                tint = if (state.availableUpdate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            appMenuExpanded = false
                                            viewModel.setShowUpdateDialog(true)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Changelog") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.History,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            appMenuExpanded = false
                                            showChangelogDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isDark) "Switch to Light Theme" else "Switch to Dark Theme") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            appMenuExpanded = false
                                            viewModel.cycleTheme(isDark)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Setup Wizard") },
                                        enabled = !state.runtime.isRunning,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.SettingsSuggest,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            appMenuExpanded = false
                                            viewModel.openSetupWizard()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                HoneTab.entries.forEach { tab ->
                    // derivedStateOf avoids recomposing NavigationBar on every fractional swipe frame.
                    val selected = selectedPage == tab.ordinal
                    val icon = when (tab) {
                        HoneTab.OPTIMIZE -> if (selected) Icons.Rounded.Speed else Icons.Outlined.Speed
                        HoneTab.CACHES -> if (selected) Icons.Rounded.CleaningServices else Icons.Outlined.CleaningServices
                        HoneTab.FILES -> if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            viewModel.selectTab(tab)
                            if (pagerState.targetPage != tab.ordinal) {
                                pagerScope.launch { pagerState.animateScrollToPage(tab.ordinal) }
                            }
                        },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Persistent mini-bar when a background task runs while browsing another tab.
            AnimatedVisibility(visible = state.runtime.isRunning && state.activeTab != HoneTab.OPTIMIZE) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val rt = state.runtime
                        Text(
                            text = if (rt.total > 0) {
                                "${rt.activeLabel}: ${rt.done}/${rt.total}"
                            } else {
                                "${rt.activeLabel}: running..."
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { viewModel.cancelActiveTask() }) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Stop")
                        }
                    }
                }
            }

            // Shared status / feedback banner
            val bannerText = state.localNotice.ifBlank { state.runtime.statusBanner.orEmpty() }
            AnimatedVisibility(
                visible = bannerText.isNotBlank(),
                enter = fadeIn(tween(180)) + expandVertically(),
                exit = fadeOut(tween(140)) + shrinkVertically(),
            ) {
                val isErr = if (state.localNotice.isNotBlank()) state.localNoticeIsError else state.runtime.isBannerError
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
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
                            IconButton(onClick = { viewModel.dismissNotice() }) {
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

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                when (tabs[page]) {
                    HoneTab.OPTIMIZE -> OptimizeTab(
                        state = state,
                        onRefreshAccess = { viewModel.refreshAccess(forceRootProbe = true) },
                        onRequestShizuku = { viewModel.requestShizukuPermission() },
                        onRequestNotifications = onRequestNotifications,
                        onSelectMode = { viewModel.selectMode(it) },
                        onSelectTarget = { viewModel.selectTarget(it) },
                        onOpenPackagePicker = { viewModel.setShowPackagePicker(true) },
                        onStartDexopt = onStartDexopt,
                        onCancelTask = { viewModel.cancelActiveTask() },
                        onClearLog = { viewModel.clearLog() },
                        onJumpToCaches = { viewModel.selectTab(HoneTab.CACHES) },
                        onJumpToFiles = { viewModel.selectTab(HoneTab.FILES) },
                    )
                    HoneTab.CACHES -> CachesTab(
                        state = state,
                        onSelectSubTab = { viewModel.selectCachesSubTab(it) },
                        onRefreshAppCaches = { viewModel.refreshAppCaches() },
                        onAppCacheQueryChange = { viewModel.updateAppCacheQuery(it) },
                        onSetIncludeCodeCache = { viewModel.setIncludeCodeCache(it) },
                        onToggleCacheSelection = { viewModel.toggleCacheSelection(it) },
                        onClearCacheSelection = { viewModel.clearCacheSelection() },
                        onToggleExcludeCachePkg = { viewModel.toggleExcludeCachePackage(it) },
                        onRequestCleanAllAppCaches = { viewModel.requestCleanAppCaches(AppCacheConfirmMode.ALL) },
                        onRequestCleanSelectedAppCaches = { viewModel.requestCleanAppCaches(AppCacheConfirmMode.SELECTED) },
                        onDismissAppCacheConfirm = { viewModel.dismissAppCacheConfirm() },
                        onConfirmCleanAppCaches = { viewModel.confirmCleanAppCaches() },
                        onRefreshSystemCaches = { viewModel.refreshCacheStats() },
                        onSetSystemTargets = { d, r, p -> viewModel.setSystemCacheTargets(d, r, p) },
                        onOpenSystemCacheConfirm = { viewModel.setShowSystemCacheConfirm(true) },
                        onDismissSystemCacheConfirm = { viewModel.setShowSystemCacheConfirm(false) },
                        onConfirmWipeSystemCaches = { viewModel.wipeSystemCachesConfirmed() },
                    )
                    HoneTab.FILES -> FilesTab(
                        state = state,
                        viewModel = viewModel,
                        onRequestStorageAccess = onRequestStorageAccess,
                    )
                }
            }
        }
    }

    if (state.showPackagePicker) {
        PackagePickerDialog(
            filteredPackages = filteredPackages,
            query = state.packageQuery,
            selectedPackage = state.selectedPackage,
            loadingPackages = state.loadingPackages,
            packagesError = state.packagesError,
            onQueryChange = { viewModel.updatePackageQuery(it) },
            onSelectPackage = { viewModel.selectPackage(it) },
            onReloadPackages = { viewModel.loadUserPackages() },
            onDismiss = { viewModel.setShowPackagePicker(false) },
        )
    }

    if (state.showPostWipeRebootDialog) {
        PostWipeRebootDialog(
            summary = state.postWipeSummary,
            isRebooting = state.isRebooting,
            onConfirm = { viewModel.rebootSystemNow() },
            onDismiss = { viewModel.dismissPostWipeRebootDialog() },
        )
    }

    if (state.showUpdateDialog) {
        UpdateDialog(
            state = state,
            onSelectUpdateChannel = { viewModel.selectUpdateChannel(it) },
            onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
            onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
            onDownloadUpdate = { viewModel.downloadAvailableUpdate() },
            onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
            onGrantInstallPermission = { viewModel.openInstallPermissionSettings() },
            onInstallVerifiedUpdate = { viewModel.installVerifiedUpdate() },
            onOpenChangelog = {
                viewModel.setShowUpdateDialog(false)
                showChangelogDialog = true
            },
            onDismiss = { viewModel.setShowUpdateDialog(false) },
        )
    }

    if (showChangelogDialog) {
        ChangelogDialog(
            releases = AppChangelog.releases,
            installedVersion = BuildConfig.VERSION_NAME,
            onDismiss = { showChangelogDialog = false },
        )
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
                                    text = "Optimize, clean, and manage files",
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    text = "Hone compiles ART bytecode, cleans app and system caches safely, and includes a hybrid local/root file manager.",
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
                                )
                                Text(
                                    text = "Dexopt and app caches work on both Root and Shizuku. System caches and root file browsing require Root.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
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
                                    text = "Task progress notifications",
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    text = if (state.notificationsAllowed) {
                                        "Notifications are allowed. You will see elapsed time, percentage, a Stop button, and completion results."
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
    onOpenChangelog: () -> Unit,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Installed: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = onOpenChangelog) {
                        Text("Changelog")
                    }
                }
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
                        Text("Automatic update alerts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Checks on launch and receives push alerts when a new release is published.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun ChangelogDialog(
    releases: List<ChangelogRelease>,
    installedVersion: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Changelog")
                Text(
                    text = "Installed: v$installedVersion",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(releases, key = { it.version }) { release ->
                    val isCurrent = installedVersion == release.version ||
                        installedVersion.startsWith("${release.version}-")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isCurrent) "v${release.version} (Current)" else "v${release.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = release.date,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            release.changes.forEach { item ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        text = "•",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
