package com.dev.togi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.shell.ShizukuStatus
import com.dev.togi.ui.components.DropdownOption
import com.dev.togi.ui.components.TogiDropdown

@Composable
fun TogiScreen(
    state: TogiUiState,
    onToggleTheme: (Boolean) -> Unit,
    onRefreshAccess: () -> Unit,
    onRequestShizuku: () -> Unit,
    onSelectMode: (DexoptMode) -> Unit,
    onSelectTarget: (DexoptTarget) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onReloadPackages: () -> Unit,
    onStartDexopt: () -> Unit,
    onCancelTask: () -> Unit,
    onRefreshDalvik: () -> Unit,
    onRequestClearDalvik: () -> Unit,
    onDismissClearDalvik: () -> Unit,
    onConfirmClearDalvik: () -> Unit,
    onClearLog: () -> Unit,
) {
    val isDark = state.darkTheme ?: isSystemInDarkTheme()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Togi",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (state.checkingAccess) "Checking shell access..." else "Access: ${state.privilege.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshAccess,
                        enabled = !state.checkingAccess && !state.runtime.isRunning,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recheck shell access",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onToggleTheme(isDark) }) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDark) "Switch to light theme" else "Switch to dark theme",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!state.checkingAccess && !state.privilege.hasShell) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Shell access needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Grant Root for both ART Dexopt and Dalvik cache cleanup, or authorize Shizuku for Dexopt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.shizukuStatus == ShizukuStatus.UNAUTHORIZED) {
                                Button(onClick = onRequestShizuku) {
                                    Text("Authorize Shizuku")
                                }
                            }
                            OutlinedButton(onClick = onRefreshAccess) {
                                Text("Recheck")
                            }
                        }
                    }
                }
            }

            val bannerText = state.localError.ifBlank { state.runtime.statusBanner.orEmpty() }
            if (bannerText.isNotBlank()) {
                val isErr = state.localError.isNotBlank() || state.runtime.isBannerError
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            // Primary focal card: ART Dexopt / Dexoat
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ART Dexopt / Dexoat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Compiles installed app bytecode via cmd package compile (Root or Shizuku).",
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

                    if (state.mode != DexoptMode.BG_JOB) {
                        TogiDropdown(
                            label = "Target packages",
                            options = targetOptions,
                            selectedValue = state.target,
                            onSelect = onSelectTarget,
                            enabled = !state.runtime.isRunning,
                        )

                        if (state.target == DexoptTarget.SINGLE_APP) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Package (${filteredPackages.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        onClick = onReloadPackages,
                                        enabled = state.privilege.hasShell && !state.loadingPackages && !state.runtime.isRunning,
                                    ) {
                                        Text(if (state.loadingPackages) "Loading..." else "Reload")
                                    }
                                }
                                OutlinedTextField(
                                    value = state.packageQuery,
                                    onValueChange = onQueryChange,
                                    label = { Text("Filter package name") },
                                    singleLine = true,
                                    enabled = !state.runtime.isRunning,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                when {
                                    state.loadingPackages -> Text(
                                        text = "Reading installed user packages...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    state.packagesError.isNotBlank() -> Text(
                                        text = state.packagesError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    filteredPackages.isEmpty() -> Text(
                                        text = "No installed packages match that filter.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    else -> {
                                        val pkgOptions = filteredPackages.take(80).map { DropdownOption(it, it) }
                                        TogiDropdown(
                                            label = "Selected package",
                                            options = pkgOptions,
                                            selectedValue = state.selectedPackage.takeIf { it in filteredPackages },
                                            onSelect = onSelectPackage,
                                            placeholder = "Choose a package",
                                            enabled = !state.runtime.isRunning,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.runtime.isRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val total = state.runtime.total
                            val done = state.runtime.done
                            if (total > 0) {
                                LinearProgressIndicator(
                                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Text(
                                text = if (total > 0) {
                                    "${state.runtime.activeLabel}: $done / $total  ${state.runtime.currentPkg}"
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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
                                enabled = state.privilege.hasShell,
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
            }

            // Secondary section separated by whitespace & single hairline (avoids stacked identical card boxes).
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dalvik Cache",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "/data/dalvik-cache (Root only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefreshDalvik,
                        enabled = state.privilege.hasRoot && !state.loadingDalvik && !state.runtime.isRunning,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan Dalvik cache",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val statsText = when {
                    !state.privilege.hasRoot -> "Root access is required to inspect or clear /data/dalvik-cache."
                    state.loadingDalvik -> "Measuring /data/dalvik-cache..."
                    !state.dalvikStats.loaded -> state.dalvikStats.error.ifBlank { "Tap refresh to measure /data/dalvik-cache." }
                    !state.dalvikStats.exists -> "Directory /data/dalvik-cache does not exist on this device."
                    else -> "${DexoptEngine.formatBytes(state.dalvikStats.bytes)} across ${state.dalvikStats.files} files. Arch and profile folders are preserved."
                }
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.dalvikStats.error.isNotBlank() && state.privilege.hasRoot && !state.loadingDalvik) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )

                OutlinedButton(
                    onClick = onRequestClearDalvik,
                    enabled = state.privilege.hasRoot && !state.runtime.isRunning,
                    modifier = Modifier.heightIn(min = 46.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Dalvik Cache")
                }
            }

            if (state.runtime.lines.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { logExpanded = !logExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Output log (${state.runtime.lines.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!state.runtime.isRunning) {
                                TextButton(onClick = onClearLog) {
                                    Text("Clear")
                                }
                            }
                            Icon(
                                imageVector = if (logExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (logExpanded) "Collapse log" else "Expand log",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AnimatedVisibility(visible = logExpanded) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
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

            Spacer(Modifier.height(12.dp))
        }
    }

    if (state.showDalvikConfirm) {
        AlertDialog(
            onDismissRequest = onDismissClearDalvik,
            title = { Text("Clear Dalvik Cache?") },
            text = {
                Text(
                    "This deletes files inside /data/dalvik-cache while keeping arch and profile directories intact. " +
                        "The next reboot will take longer while Android rebuilds compiled artifacts.",
                )
            },
            confirmButton = {
                Button(onClick = onConfirmClearDalvik) {
                    Text("Clear cache")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearDalvik) {
                    Text("Cancel")
                }
            },
        )
    }
}
