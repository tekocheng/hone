package com.dev.hone.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dev.hone.data.dexopt.AppCacheConfirmMode
import com.dev.hone.data.dexopt.AppCacheEngine
import com.dev.hone.data.dexopt.CacheDirStats
import com.dev.hone.data.dexopt.DexoptEngine

@Composable
fun CachesTab(
    state: HoneUiState,
    onSelectSubTab: (CachesSubTab) -> Unit,
    onRefreshAppCaches: () -> Unit,
    onAppCacheQueryChange: (String) -> Unit,
    onSetIncludeCodeCache: (Boolean) -> Unit,
    onToggleCacheSelection: (String) -> Unit,
    onClearCacheSelection: () -> Unit,
    onToggleExcludeCachePkg: (String) -> Unit,
    onRequestCleanAllAppCaches: () -> Unit,
    onRequestCleanSelectedAppCaches: () -> Unit,
    onDismissAppCacheConfirm: () -> Unit,
    onConfirmCleanAppCaches: () -> Unit,
    onRefreshSystemCaches: () -> Unit,
    onSetSystemTargets: (Boolean, Boolean, Boolean) -> Unit,
    onOpenSystemCacheConfirm: () -> Unit,
    onDismissSystemCacheConfirm: () -> Unit,
    onConfirmWipeSystemCaches: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Segmented switcher: App Caches vs System Caches
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CachesSubTab.entries.forEach { sub ->
                    val selected = state.cachesSubTab == sub
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Tab) { onSelectSubTab(sub) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sub.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        when (state.cachesSubTab) {
            CachesSubTab.APP_CACHES -> AppCachesPane(
                state = state,
                onRefreshAppCaches = onRefreshAppCaches,
                onAppCacheQueryChange = onAppCacheQueryChange,
                onSetIncludeCodeCache = onSetIncludeCodeCache,
                onToggleCacheSelection = onToggleCacheSelection,
                onClearCacheSelection = onClearCacheSelection,
                onToggleExcludeCachePkg = onToggleExcludeCachePkg,
                onRequestCleanAllAppCaches = onRequestCleanAllAppCaches,
                onRequestCleanSelectedAppCaches = onRequestCleanSelectedAppCaches,
            )
            CachesSubTab.SYSTEM_CACHES -> SystemCachesPane(
                state = state,
                onRefreshSystemCaches = onRefreshSystemCaches,
                onSetSystemTargets = onSetSystemTargets,
                onOpenSystemCacheConfirm = onOpenSystemCacheConfirm,
            )
        }
    }

    state.pendingAppCacheConfirm?.let { mode ->
        AppCacheConfirmDialog(
            mode = mode,
            state = state,
            onConfirm = onConfirmCleanAppCaches,
            onDismiss = onDismissAppCacheConfirm,
        )
    }

    if (state.showSystemCacheConfirm) {
        SystemCacheConfirmDialog(
            dalvik = state.cleanDalvikSelected,
            resource = state.cleanResourceSelected,
            packageCache = state.cleanPackageSelected,
            onConfirm = onConfirmWipeSystemCaches,
            onDismiss = onDismissSystemCacheConfirm,
        )
    }
}

@Composable
private fun AppCachesPane(
    state: HoneUiState,
    onRefreshAppCaches: () -> Unit,
    onAppCacheQueryChange: (String) -> Unit,
    onSetIncludeCodeCache: (Boolean) -> Unit,
    onToggleCacheSelection: (String) -> Unit,
    onClearCacheSelection: () -> Unit,
    onToggleExcludeCachePkg: (String) -> Unit,
    onRequestCleanAllAppCaches: () -> Unit,
    onRequestCleanSelectedAppCaches: () -> Unit,
) {
    val scan = state.appCacheScan
    val query = state.appCacheQuery.trim().lowercase()
    val filteredEntries = remember(scan.entries, query) {
        if (query.isEmpty()) scan.entries else scan.entries.filter { it.packageName.lowercase().contains(query) }
    }
    val reclaimable = remember(scan, state.includeCodeCache, state.excludedCachePackages) {
        scan.reclaimableBytes(state.includeCodeCache, state.excludedCachePackages)
    }
    val cleanableCount = remember(scan, state.includeCodeCache, state.excludedCachePackages) {
        scan.cleanableCount(state.includeCodeCache, state.excludedCachePackages)
    }
    val globalTrimWillRun = AppCacheEngine.shouldRunGlobalTrim(
        hasRoot = state.privilege.hasRoot,
        includeCodeCache = state.includeCodeCache,
        targetPackages = if (state.selectedCachePackages.isNotEmpty()) state.selectedCachePackages else null,
        excludedPackages = state.excludedCachePackages,
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Summary hero surface
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                !state.privilege.hasShell -> "Shell access needed"
                                state.scanningAppCaches -> "Scanning..."
                                !scan.loaded -> "Ready to scan"
                                else -> DexoptEngine.formatBytes(reclaimable)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                !state.privilege.hasShell -> "Connect Root or Shizuku to inspect app caches."
                                state.scanningAppCaches -> "Inspecting app cache folders (> 16 KiB)..."
                                scan.error.isNotBlank() -> scan.error
                                !scan.loaded -> "Contents-only wipe; logins and databases stay intact."
                                else -> {
                                    val scopeTag = if (scan.rootScanned) "Internal + external" else "External only"
                                    val exclTag = if (state.excludedCachePackages.isNotEmpty()) " · ${state.excludedCachePackages.size} kept" else ""
                                    "$scopeTag · $cleanableCount app(s)$exclTag"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (scan.error.isNotBlank() && state.privilege.hasShell && !state.scanningAppCaches) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    IconButton(
                        onClick = onRefreshAppCaches,
                        enabled = state.privilege.hasShell && !state.scanningAppCaches && !state.runtime.isRunning,
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Scan app caches",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.selectedCachePackages.isNotEmpty()) {
                        Button(
                            onClick = onRequestCleanSelectedAppCaches,
                            enabled = state.privilege.hasShell && !state.runtime.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clean Selected (${state.selectedCachePackages.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onClearCacheSelection,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Clear")
                        }
                    } else {
                        Button(
                            onClick = onRequestCleanAllAppCaches,
                            enabled = state.privilege.hasShell && !state.runtime.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Clean All App Caches")
                        }
                    }
                }
            }
        }

        // Search & code_cache filter bar
        if (state.privilege.hasShell) {
            OutlinedTextField(
                value = state.appCacheQuery,
                onValueChange = onAppCacheQueryChange,
                label = { Text("Filter package name") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (state.appCacheQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onAppCacheQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            val codeEnabled = state.privilege.hasRoot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .toggleable(
                        value = codeEnabled && state.includeCodeCache,
                        enabled = codeEnabled,
                        role = Role.Switch,
                        onValueChange = onSetIncludeCodeCache,
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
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
                        text = if (!globalTrimWillRun) {
                            val reason = when {
                                state.selectedCachePackages.isNotEmpty() -> "selected apps only"
                                state.excludedCachePackages.isNotEmpty() -> "${state.excludedCachePackages.size} kept app(s)"
                                else -> "code_cache preserved"
                            }
                            "Global pm trim-caches skipped ($reason)."
                        } else if (codeEnabled) {
                            "Shader & WebView cache included; global pm trim-caches active."
                        } else {
                            "Root required to inspect or preserve code_cache."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (codeEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    )
                }
                Switch(checked = codeEnabled && state.includeCodeCache, enabled = codeEnabled, onCheckedChange = null)
            }
        }

        // List / Empty / Loading / Error states (R-27)
        when {
            !state.privilege.hasShell -> {
                EmptyStateSurface(
                    title = "Root or Shizuku required",
                    body = "Authorize Shizuku or grant Root access in Optimize or Setup Wizard to inspect per-app caches.",
                )
            }
            state.scanningAppCaches -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Scanning app cache directories...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            scan.error.isNotBlank() -> {
                EmptyStateSurface(
                    title = "Scan failed",
                    body = scan.error,
                    actionLabel = "Retry Scan",
                    onAction = onRefreshAppCaches,
                )
            }
            !scan.loaded -> {
                EmptyStateSurface(
                    title = "No scan results yet",
                    body = "Tap Scan Now to list apps with more than 16 KiB of cache.",
                    actionLabel = "Scan Now",
                    onAction = onRefreshAppCaches,
                )
            }
            filteredEntries.isEmpty() -> {
                EmptyStateSurface(
                    title = if (scan.entries.isEmpty()) "All caches look clean" else "No matching apps",
                    body = if (scan.entries.isEmpty()) {
                        "No app cache folders above 16 KiB were found."
                    } else {
                        "No scanned package matches '${state.appCacheQuery}'."
                    },
                    actionLabel = if (state.appCacheQuery.isNotEmpty()) "Clear Filter" else "Rescan",
                    onAction = if (state.appCacheQuery.isNotEmpty()) ({ onAppCacheQueryChange("") }) else onRefreshAppCaches,
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(filteredEntries, key = { it.packageName }) { entry ->
                        val isExcluded = entry.packageName in state.excludedCachePackages
                        val isSelected = entry.packageName in state.selectedCachePackages
                        val entrySize = entry.reclaimableBytes(state.includeCodeCache)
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isExcluded, role = Role.Checkbox) {
                                    onToggleCacheSelection(entry.packageName)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    enabled = !isExcluded,
                                    onCheckedChange = null,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = entry.packageName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.Medium,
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
                                Text(
                                    text = DexoptEngine.formatBytes(entrySize),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = if (isExcluded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                )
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
        }
    }
}

@Composable
private fun SystemCachesPane(
    state: HoneUiState,
    onRefreshSystemCaches: () -> Unit,
    onSetSystemTargets: (Boolean, Boolean, Boolean) -> Unit,
    onOpenSystemCacheConfirm: () -> Unit,
) {
    val caches = state.cacheStats
    val scroll = rememberScrollState()
    fun formatStat(stat: CacheDirStats): String = when {
        !state.privilege.hasRoot -> "Root required"
        state.loadingCaches -> "Scanning..."
        !caches.loaded -> "Tap rescan"
        !stat.exists -> "Not present"
        !stat.readable -> "Unreadable (${stat.files} files)"
        else -> "${DexoptEngine.formatBytes(stat.bytes)} · ${stat.files} files"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("System Caches", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Root only. Only files inside each folder are removed so directory permissions and SELinux labels stay intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefreshSystemCaches,
                    enabled = state.privilege.hasRoot && !state.loadingCaches && !state.runtime.isRunning,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Rescan system caches",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (!state.privilege.hasRoot) {
            EmptyStateSurface(
                title = "Root access required",
                body = "Inspecting and wiping /data/dalvik-cache, /data/resource-cache, and /data/system/package_cache requires Root (su).",
            )
        } else {
            if (state.loadingCaches) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (caches.error.isNotBlank() && !state.loadingCaches) {
                Text(
                    text = caches.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SystemCacheOptionRow(
                        title = "Dalvik / ART Cache",
                        path = "${DexoptEngine.CACHE_PATH_DALVIK}/",
                        detail = formatStat(caches.dalvik),
                        checked = state.cleanDalvikSelected,
                        onCheckedChange = { onSetSystemTargets(it, state.cleanResourceSelected, state.cleanPackageSelected) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SystemCacheOptionRow(
                        title = "Resource Cache",
                        path = "${DexoptEngine.CACHE_PATH_RESOURCE}/",
                        detail = "RRO overlays & theme cache · ${formatStat(caches.resource)}",
                        checked = state.cleanResourceSelected,
                        onCheckedChange = { onSetSystemTargets(state.cleanDalvikSelected, it, state.cleanPackageSelected) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SystemCacheOptionRow(
                        title = "Package Cache",
                        path = "${DexoptEngine.CACHE_PATH_PACKAGE}/",
                        detail = "Parsed APK manifest cache · ${formatStat(caches.packageCache)}",
                        checked = state.cleanPackageSelected,
                        onCheckedChange = { onSetSystemTargets(state.cleanDalvikSelected, state.cleanResourceSelected, it) },
                    )
                }
            }

            val anySelected = state.cleanDalvikSelected || state.cleanResourceSelected || state.cleanPackageSelected
            Button(
                onClick = onOpenSystemCacheConfirm,
                enabled = anySelected && !state.runtime.isRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Wipe Selected System Caches")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SystemCacheOptionRow(
    title: String,
    path: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                path,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun EmptyStateSurface(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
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
private fun SystemCacheConfirmDialog(
    dalvik: Boolean,
    resource: Boolean,
    packageCache: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedNames = buildList {
        if (dalvik) add("Dalvik / ART")
        if (resource) add("Resource")
        if (packageCache) add("Package")
    }.joinToString(", ")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wipe Selected System Caches?") },
        text = {
            Text(
                text = "Targets: $selectedNames. Only files inside each directory are removed so permissions and SELinux labels stay intact. Reboot afterward so Android rebuilds these caches.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Wipe Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
