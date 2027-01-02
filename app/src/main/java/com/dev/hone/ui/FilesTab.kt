package com.dev.hone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dev.hone.data.dexopt.DexoptEngine
import com.dev.hone.data.files.FileClipboardMode
import com.dev.hone.data.files.FileEntry
import com.dev.hone.data.files.FileManagerEngine
import com.dev.hone.data.files.FileProperties
import com.dev.hone.data.files.FileSortBy
import com.dev.hone.data.files.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesTab(
    state: HoneUiState,
    viewModel: HoneViewModel,
    onRequestStorageAccess: () -> Unit,
) {
    val fm by viewModel.filesState.collectAsStateWithLifecycle()
    val listing = fm.listing
    val currentPath = listing.path

    val visibleEntries = remember(listing.entries, fm.showHidden, fm.query) {
        val q = fm.query.trim()
        listing.entries.filter { entry ->
            (fm.showHidden || !entry.isHidden) &&
                (q.isEmpty() || entry.name.contains(q, ignoreCase = true))
        }
    }

    val selectedEntries = remember(visibleEntries, fm.selectedPaths) {
        visibleEntries.filter { it.path in fm.selectedPaths }
    }

    val canGoUp = currentPath != "/" && (state.privilege.hasShell || currentPath != FileManagerEngine.INTERNAL_STORAGE_PATH)

    BackHandler(enabled = fm.editor == null && (fm.selectedPaths.isNotEmpty() || fm.searchActive || canGoUp)) {
        when {
            fm.selectedPaths.isNotEmpty() -> viewModel.clearFileSelection()
            fm.searchActive -> viewModel.setFileSearchActive(false)
            canGoUp -> viewModel.navigateUpDirectory()
        }
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    val breadcrumbScroll = rememberScrollState()
    val segments = remember(currentPath) { FileManagerEngine.breadcrumbSegments(currentPath) }

    LaunchedEffect(currentPath) {
        breadcrumbScroll.scrollTo(breadcrumbScroll.maxValue)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Quick bookmarks row (Internal, Download, Android/data, Root /)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val bookmarks = buildList {
                add("Internal" to FileManagerEngine.INTERNAL_STORAGE_PATH)
                add("Download" to "${FileManagerEngine.INTERNAL_STORAGE_PATH}/Download")
                add("Android/data" to "${FileManagerEngine.INTERNAL_STORAGE_PATH}/Android/data")
                if (state.privilege.hasShell) {
                    add("Root /" to "/")
                    add("/data" to "/data")
                }
            }
            bookmarks.forEach { (label, targetPath) ->
                val active = currentPath == targetPath
                FilterChip(
                    selected = active,
                    onClick = { viewModel.openDirectory(targetPath) },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 40.dp),
                )
            }
        }

        // Compact storage meter when on Internal Storage root
        AnimatedVisibility(
            visible = currentPath == FileManagerEngine.INTERNAL_STORAGE_PATH && state.storageInfo != null,
        ) {
            state.storageInfo?.let { info ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${DexoptEngine.formatBytes(info.freeBytes)} free · ${DexoptEngine.formatBytes(info.totalBytes)} total",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = listing.backend.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { info.usedFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                }
            }
        }

        // Storage permission banner when on internal storage without direct permission
        AnimatedVisibility(
            visible = FileManagerEngine.isUnderInternalStorage(currentPath) && !state.hasStoragePermission,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (state.privilege.hasShell) {
                            "Using shell backend. Grant All Files Access for faster native I/O."
                        } else {
                            "All Files Access is needed to browse internal storage."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = onRequestStorageAccess,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Grant")
                    }
                }
            }
        }

        // Breadcrumb bar + Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { viewModel.navigateUpDirectory() },
                enabled = canGoUp && !fm.loading,
            ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Parent folder")
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(breadcrumbScroll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segments.forEachIndexed { idx, (label, segPath) ->
                    if (idx > 0) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    val isLast = idx == segments.lastIndex
                    TextButton(
                        onClick = { if (!isLast) viewModel.openDirectory(segPath) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            IconButton(onClick = { viewModel.setFileSearchActive(!fm.searchActive) }) {
                Icon(
                    imageVector = if (fm.searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (fm.searchActive) "Close search" else "Search files",
                )
            }
            Box {
                IconButton(onClick = { sortMenuExpanded = true }) {
                    Icon(Icons.Rounded.Sort, contentDescription = "Sort and view options")
                }
                DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                    FileSortBy.entries.forEach { sortBy ->
                        val selected = fm.sortBy == sortBy
                        DropdownMenuItem(
                            text = {
                                val orderTag = if (selected) " (${if (fm.sortOrder == SortOrder.ASC) "Asc" else "Desc"})" else ""
                                Text("Sort by ${sortBy.label}$orderTag")
                            },
                            trailingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                            onClick = {
                                sortMenuExpanded = false
                                val nextOrder = if (selected && fm.sortOrder == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC
                                viewModel.setFileSort(sortBy, nextOrder)
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (fm.showHidden) "Hide dotfiles" else "Show hidden files") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (fm.showHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            viewModel.toggleShowHiddenFiles()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Refresh") },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            sortMenuExpanded = false
                            viewModel.refreshCurrentDirectory()
                        },
                    )
                }
            }
            Box {
                IconButton(onClick = { addMenuExpanded = true }, enabled = !fm.busy && listing.loaded) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Create file or folder")
                }
                DropdownMenu(expanded = addMenuExpanded, onDismissRequest = { addMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("New Folder") },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            addMenuExpanded = false
                            viewModel.openCreateDialog(isDirectory = true)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("New File") },
                        leadingIcon = { Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            addMenuExpanded = false
                            viewModel.openCreateDialog(isDirectory = false)
                        },
                    )
                }
            }
        }

        AnimatedVisibility(visible = fm.searchActive) {
            OutlinedTextField(
                value = fm.query,
                onValueChange = { viewModel.updateFileQuery(it) },
                label = { Text("Filter items in this folder") },
                singleLine = true,
                trailingIcon = if (fm.query.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.updateFileQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Contextual multi-select bar
        AnimatedVisibility(visible = fm.selectedPaths.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${fm.selectedPaths.size} selected",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.selectAllVisibleFiles(visibleEntries.map { it.path }) },
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(
                            onClick = { viewModel.stageFileClipboard(FileClipboardMode.COPY, fm.selectedPaths.toList()) },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy selected")
                        }
                        IconButton(
                            onClick = { viewModel.stageFileClipboard(FileClipboardMode.MOVE, fm.selectedPaths.toList()) },
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = "Move selected")
                        }
                        IconButton(
                            onClick = { viewModel.openCompressDialog(selectedEntries) },
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = "Compress to ZIP")
                        }
                        IconButton(
                            onClick = { viewModel.requestDeleteEntries(selectedEntries) },
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete selected",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        IconButton(onClick = { viewModel.clearFileSelection() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                        }
                    }
                }
            }
        }

        // Clipboard bar (Copy / Move destination action)
        AnimatedVisibility(visible = fm.clipboard != null) {
            fm.clipboard?.let { clip ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${clip.mode.label}: ${clip.sourcePaths.size} item(s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Button(
                            onClick = { viewModel.pasteClipboardHere() },
                            enabled = !fm.busy && listing.loaded,
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste")
                        }
                        IconButton(onClick = { viewModel.clearFileClipboard() }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Cancel clipboard",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }

        // Reserve fixed 3dp slot and delay loading indicator so fast local folders never blink or shift layout.
        var showProgressBar by remember { mutableStateOf(false) }
        LaunchedEffect(fm.busy, fm.loading) {
            if (fm.busy) {
                showProgressBar = true
            } else if (fm.loading) {
                delay(120L)
                showProgressBar = true
            } else {
                showProgressBar = false
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
        ) {
            if (showProgressBar) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                )
            }
        }

        // Main directory contents with directional slide/fade transition and per-folder scroll restore
        AnimatedContent(
            targetState = listing,
            contentKey = { Triple(it.path, it.loaded, it.error.isNotBlank()) },
            transitionSpec = {
                val dir = fm.navigationDirection
                val enterSpec = tween<androidx.compose.ui.unit.IntOffset>(180, easing = FastOutSlowInEasing)
                val exitSpec = tween<androidx.compose.ui.unit.IntOffset>(120, easing = FastOutSlowInEasing)
                if (dir > 0) {
                    (fadeIn(tween(160)) + slideInHorizontally(enterSpec) { it / 10 })
                        .togetherWith(fadeOut(tween(110)) + slideOutHorizontally(exitSpec) { -it / 12 })
                } else if (dir < 0) {
                    (fadeIn(tween(160)) + slideInHorizontally(enterSpec) { -it / 10 })
                        .togetherWith(fadeOut(tween(110)) + slideOutHorizontally(exitSpec) { it / 12 })
                } else {
                    fadeIn(tween(130)).togetherWith(fadeOut(tween(90)))
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "fm_directory_listing",
        ) { pageListing ->
            val pageEntries = remember(pageListing.entries, fm.showHidden, fm.query) {
                val q = fm.query.trim()
                pageListing.entries.filter { entry ->
                    (fm.showHidden || !entry.isHidden) &&
                        (q.isEmpty() || entry.name.contains(q, ignoreCase = true))
                }
            }
            when {
                fm.loading && !pageListing.loaded -> {
                    Text(
                        text = "Reading ${pageListing.path}...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                pageListing.error.isNotBlank() -> {
                    val needsStorage = FileManagerEngine.isUnderInternalStorage(pageListing.path) && !state.hasStoragePermission && !state.privilege.hasShell
                    EmptyStateSurface(
                        title = "Cannot open folder",
                        body = pageListing.error,
                        actionLabel = if (needsStorage) "Grant Storage Access" else "Retry",
                        onAction = if (needsStorage) onRequestStorageAccess else ({ viewModel.refreshCurrentDirectory() }),
                    )
                }
                pageEntries.isEmpty() -> {
                    EmptyStateSurface(
                        title = if (fm.query.isNotBlank()) "No matching items" else "Empty folder",
                        body = if (fm.query.isNotBlank()) {
                            "No item in this directory matches '${fm.query}'."
                        } else if (!fm.showHidden && pageListing.entries.any { it.isHidden }) {
                            "This folder only contains hidden dotfiles."
                        } else {
                            "Create a new folder or file, or paste copied items here."
                        },
                        actionLabel = when {
                            fm.query.isNotBlank() -> "Clear Search"
                            !fm.showHidden && pageListing.entries.any { it.isHidden } -> "Show Hidden Files"
                            else -> "New Folder"
                        },
                        onAction = when {
                            fm.query.isNotBlank() -> ({ viewModel.updateFileQuery("") })
                            !fm.showHidden && pageListing.entries.any { it.isHidden } -> ({ viewModel.toggleShowHiddenFiles() })
                            else -> ({ viewModel.openCreateDialog(isDirectory = true) })
                        },
                    )
                }
                else -> {
                    val listState = remember(pageListing.path) {
                        val (savedIndex, savedOffset) = viewModel.savedFolderScroll(pageListing.path)
                        LazyListState(savedIndex, savedOffset)
                    }
                    DisposableEffect(pageListing.path) {
                        onDispose {
                            viewModel.saveFolderScroll(
                                pageListing.path,
                                listState.firstVisibleItemIndex,
                                listState.firstVisibleItemScrollOffset,
                            )
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 14.dp),
                    ) {
                        items(pageEntries, key = { it.path }) { entry ->
                            val isSelected = entry.path in fm.selectedPaths
                            FileRow(
                                entry = entry,
                                selected = isSelected,
                                selectionMode = fm.selectedPaths.isNotEmpty(),
                                onClick = { viewModel.onFileEntryClick(entry) },
                                onLongClick = { viewModel.toggleFileSelection(entry.path) },
                                onOpenExternal = { viewModel.openOrShareFile(entry, share = false) },
                                onEditText = { viewModel.openTextEditor(entry) },
                                onShare = { viewModel.openOrShareFile(entry, share = true) },
                                onCopy = { viewModel.stageFileClipboard(FileClipboardMode.COPY, listOf(entry.path)) },
                                onMove = { viewModel.stageFileClipboard(FileClipboardMode.MOVE, listOf(entry.path)) },
                                onRename = { viewModel.openRenameDialog(entry) },
                                onCompress = { viewModel.openCompressDialog(listOf(entry)) },
                                onExtract = { viewModel.openExtractDialog(entry) },
                                onChmod = { viewModel.openChmodDialog(entry) },
                                onProperties = { viewModel.openPropertiesDialog(entry) },
                                onDelete = { viewModel.requestDeleteEntries(listOf(entry)) },
                            )
                        }
                    }
                }
            }
        }
    }

    // --- File Manager Dialogs ---

    if (fm.showCreateDialog) {
        CreateEntryDialog(
            initialIsDirectory = fm.createIsDirectory,
            onConfirm = { name, isDir -> viewModel.confirmCreateEntry(name, isDir) },
            onDismiss = { viewModel.dismissCreateDialog() },
        )
    }

    fm.renameTarget?.let { target ->
        RenameEntryDialog(
            entry = target,
            onConfirm = { viewModel.confirmRenameEntry(it) },
            onDismiss = { viewModel.dismissRenameDialog() },
        )
    }

    if (fm.deleteTargets.isNotEmpty()) {
        DeleteConfirmDialog(
            targets = fm.deleteTargets,
            onConfirm = { viewModel.confirmDeleteEntries() },
            onDismiss = { viewModel.dismissDeleteDialog() },
        )
    }

    fm.propertiesTarget?.let { props ->
        PropertiesDialog(
            properties = props,
            loading = fm.loadingProperties,
            onEditPermissions = {
                viewModel.dismissPropertiesDialog()
                viewModel.openChmodDialog(props.entry)
            },
            onDismiss = { viewModel.dismissPropertiesDialog() },
        )
    }

    fm.chmodTarget?.let { target ->
        ChmodDialog(
            entry = target,
            onConfirm = { viewModel.confirmChmod(it) },
            onDismiss = { viewModel.dismissChmodDialog() },
        )
    }

    if (fm.compressTargets.isNotEmpty()) {
        CompressZipDialog(
            targets = fm.compressTargets,
            onConfirm = { viewModel.confirmCompressToZip(it) },
            onDismiss = { viewModel.dismissCompressDialog() },
        )
    }

    fm.extractTarget?.let { target ->
        ExtractZipDialog(
            entry = target,
            onExtractHere = { viewModel.confirmExtractZip(extractToSubfolder = false) },
            onExtractToFolder = { viewModel.confirmExtractZip(extractToSubfolder = true) },
            onOpenExternal = {
                viewModel.dismissExtractDialog()
                viewModel.openOrShareFile(target, share = false)
            },
            onDismiss = { viewModel.dismissExtractDialog() },
        )
    }

    fm.editor?.let { editorState ->
        TextEditorDialog(
            state = editorState,
            onSave = { content -> viewModel.saveTextEditor(content) },
            onClose = { viewModel.closeTextEditor() },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    entry: FileEntry,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onEditText: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
    onChmod: () -> Unit,
    onProperties: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val subtitle = remember(entry) {
        buildList {
            if (!entry.isDirectory) add(DexoptEngine.formatBytes(entry.sizeBytes))
            if (entry.isSymlink) add(if (entry.symlinkTarget.isNotBlank()) "-> ${entry.symlinkTarget}" else "symlink")
            val ts = FileManagerEngine.formatTimestamp(entry.lastModifiedMs)
            if (ts.isNotBlank()) add(ts)
            if (entry.octalMode.isNotBlank()) add(entry.octalMode)
            else if (entry.permissions.isNotBlank()) add(entry.permissions)
        }.joinToString(" · ")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                Icon(
                    imageVector = fileEntryIcon(entry),
                    contentDescription = null,
                    tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Actions for ${entry.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (!entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text("Open with...") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onOpenExternal() },
                        )
                        DropdownMenuItem(
                            text = { Text("Edit as Text") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onEditText() },
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onShare() },
                        )
                    }
                    if (!entry.isDirectory && entry.extension == "zip") {
                        DropdownMenuItem(
                            text = { Text("Extract ZIP") },
                            leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onExtract() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onCopy() },
                    )
                    DropdownMenuItem(
                        text = { Text("Move") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onMove() },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Compress to ZIP") },
                        leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onCompress() },
                    )
                    DropdownMenuItem(
                        text = { Text("Permissions (chmod)") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onChmod() },
                    )
                    DropdownMenuItem(
                        text = { Text("Properties") },
                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onProperties() },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

private val ARCHIVE_EXTENSIONS = setOf("zip", "tar", "gz", "xz")
private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "svg")
private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "flac", "ogg", "opus", "m4a", "aac")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi")

private fun fileEntryIcon(entry: FileEntry): ImageVector = when {
    entry.isDirectory -> Icons.Rounded.Folder
    entry.isSymlink -> Icons.Rounded.Link
    entry.extension in ARCHIVE_EXTENSIONS -> Icons.Rounded.FolderZip
    entry.extension == "apk" -> Icons.Rounded.Android
    entry.extension in IMAGE_EXTENSIONS -> Icons.Rounded.Image
    entry.extension in AUDIO_EXTENSIONS -> Icons.Rounded.AudioFile
    entry.extension in VIDEO_EXTENSIONS -> Icons.Rounded.VideoFile
    FileManagerEngine.isLikelyTextFile(entry) -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}

@Composable
private fun CreateEntryDialog(
    initialIsDirectory: Boolean,
    onConfirm: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var isDir by remember { mutableStateOf(initialIsDirectory) }
    val valid = FileManagerEngine.isValidEntryName(name.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isDir) "New Folder" else "New File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isDir,
                        onClick = { isDir = true },
                        label = { Text("Folder") },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = !isDir,
                        onClick = { isDir = false },
                        label = { Text("File") },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isDir) "Folder name" else "File name") },
                    singleLine = true,
                    isError = name.isNotBlank() && !valid,
                    supportingText = if (name.isNotBlank() && !valid) {
                        { Text("Name cannot be '.', '..', or contain '/'.") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name.trim(), isDir) }, enabled = valid) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RenameEntryDialog(
    entry: FileEntry,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(entry.path) { mutableStateOf(entry.name) }
    val valid = FileManagerEngine.isValidEntryName(name.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("New name") },
                singleLine = true,
                isError = name.isNotBlank() && !valid,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(name.trim()) }, enabled = valid && name.trim() != entry.name) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DeleteConfirmDialog(
    targets: List<FileEntry>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val label = if (targets.size == 1) "'${targets.first().name}'" else "${targets.size} selected items"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete permanently?") },
        text = {
            Text(
                text = "Delete $label? This removes files and subfolders permanently without a recycle bin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun PropertiesDialog(
    properties: FileProperties,
    loading: Boolean,
    onEditPermissions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val entry = properties.entry
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                PropRow("Path", entry.path)
                PropRow(
                    "Type",
                    when {
                        entry.isSymlink -> "Symbolic link"
                        entry.isDirectory -> "Directory"
                        else -> "File"
                    },
                )
                if (entry.symlinkTarget.isNotBlank()) {
                    PropRow("Target", entry.symlinkTarget)
                }
                if (entry.isDirectory && properties.itemCount != null) {
                    PropRow("Contents", "${properties.itemCount} item(s)")
                } else if (!entry.isDirectory) {
                    PropRow("Size", "${DexoptEngine.formatBytes(entry.sizeBytes)} (${entry.sizeBytes} bytes)")
                }
                val ts = FileManagerEngine.formatTimestamp(entry.lastModifiedMs)
                if (ts.isNotBlank()) PropRow("Modified", ts)
                if (entry.permissions.isNotBlank() || entry.octalMode.isNotBlank()) {
                    PropRow("Permissions", "${entry.permissions} (${entry.octalMode})".trim())
                }
                if (entry.owner.isNotBlank() || entry.group.isNotBlank()) {
                    PropRow("Owner : Group", "${entry.owner}:${entry.group}")
                }
                if (properties.seLinuxContext.isNotBlank()) {
                    PropRow("SELinux", properties.seLinuxContext)
                }
                PropRow("Backend", properties.backend.label)
            }
        },
        confirmButton = {
            TextButton(onClick = onEditPermissions) { Text("Edit Permissions") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun PropRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ChmodDialog(
    entry: FileEntry,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMode = remember(entry.path, entry.octalMode) {
        FileManagerEngine.parseOctalMode(entry.octalMode) ?: if (entry.isDirectory) 0x1ED else 0x1A4 // 0755 or 0644
    }
    var modeBits by remember(entry.path) { mutableIntStateOf(initialMode and 0xFFF) }
    val octal = FileManagerEngine.formatOctalMode(modeBits)
    val symbolic = FileManagerEngine.octalToSymbolic(modeBits, entry.isDirectory)

    fun toggleBit(mask: Int) {
        modeBits = modeBits xor mask
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions (chmod)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${entry.name}\n$symbolic · $octal",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Scope", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.2f))
                    Text("Read", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("Write", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("Exec", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                }
                ChmodRow("Owner", modeBits, 0x100, 0x080, 0x040, ::toggleBit)
                ChmodRow("Group", modeBits, 0x020, 0x010, 0x008, ::toggleBit)
                ChmodRow("Other", modeBits, 0x004, 0x002, 0x001, ::toggleBit)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = (modeBits and 0x800) != 0,
                        onClick = { toggleBit(0x800) },
                        label = { Text("SUID", maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = (modeBits and 0x400) != 0,
                        onClick = { toggleBit(0x400) },
                        label = { Text("SGID", maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = (modeBits and 0x200) != 0,
                        onClick = { toggleBit(0x200) },
                        label = { Text("Sticky", maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { modeBits = 0x1A4 }, modifier = Modifier.weight(1f)) {
                        Text("0644")
                    }
                    OutlinedButton(onClick = { modeBits = 0x1ED }, modifier = Modifier.weight(1f)) {
                        Text("0755")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(octal) }) {
                Text("Apply $octal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ChmodRow(
    label: String,
    bits: Int,
    rMask: Int,
    wMask: Int,
    xMask: Int,
    onToggle: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.2f))
        Box(modifier = Modifier.weight(1f)) {
            Checkbox(checked = (bits and rMask) != 0, onCheckedChange = { onToggle(rMask) })
        }
        Box(modifier = Modifier.weight(1f)) {
            Checkbox(checked = (bits and wMask) != 0, onCheckedChange = { onToggle(wMask) })
        }
        Box(modifier = Modifier.weight(1f)) {
            Checkbox(checked = (bits and xMask) != 0, onCheckedChange = { onToggle(xMask) })
        }
    }
}

@Composable
private fun CompressZipDialog(
    targets: List<FileEntry>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultName = remember(targets) {
        if (targets.size == 1) "${targets.first().name}.zip" else "archive.zip"
    }
    var name by remember(targets) { mutableStateOf(defaultName) }
    val valid = FileManagerEngine.isValidEntryName(name.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress to ZIP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Compressing ${targets.size} item(s) into the current directory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Archive name") },
                    singleLine = true,
                    isError = name.isNotBlank() && !valid,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name.trim()) }, enabled = valid) {
                Text("Compress")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ExtractZipDialog(
    entry: FileEntry,
    onExtractHere: () -> Unit,
    onExtractToFolder: () -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val folderName = entry.name.removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { "extracted" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extract ZIP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Choose where to extract this archive. Unsafe traversal paths (../) are blocked automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onExtractToFolder,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Extract to '$folderName/'", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onExtractHere,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Extract Here")
                }
                TextButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open with another app")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun TextEditorDialog(
    state: TextEditorState,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
) {
    val contentReady = !state.loading && !state.loadFailed
    var confirmDiscard by remember { mutableStateOf(false) }

    key(state.path, state.loadVersion, contentReady) {
        val textFieldState = rememberTextFieldState(initialText = if (contentReady) state.initialContent else "")
        var wordWrap by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf(!contentReady || state.initialContent.length <= 16_384)
        }
        var isDirty by remember(state.path, state.loadVersion, state.initialContent) { mutableStateOf(false) }
        var lineCount by remember(state.path, state.loadVersion, contentReady) {
            mutableIntStateOf(if (contentReady) 1 else 0)
        }
        var charCount by remember(state.path, state.loadVersion, contentReady) {
            mutableIntStateOf(if (contentReady) state.initialContent.length else 0)
        }

        if (contentReady) {
            LaunchedEffect(textFieldState, state.initialContent) {
                var initialPass = true
                snapshotFlow { textFieldState.text }
                    .collectLatest { chars ->
                        val len = chars.length
                        charCount = len
                        val lenDiff = len != state.initialContent.length
                        if (lenDiff) isDirty = true
                        if (initialPass) {
                            initialPass = false
                        } else {
                            delay(180L)
                        }
                        val text = chars.toString()
                        val (lines, dirty) = withContext(Dispatchers.Default) {
                            var nl = 1
                            for (i in 0 until text.length) {
                                if (text[i] == '\n') nl++
                            }
                            nl to (lenDiff || text != state.initialContent)
                        }
                        lineCount = lines
                        isDirty = dirty
                    }
            }
        }

        val requestClose = {
            val dirtyNow = contentReady && (isDirty || textFieldState.text.toString() != state.initialContent)
            if (dirtyNow) confirmDiscard = true else onClose()
        }

        Dialog(
            onDismissRequest = requestClose,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isDirty) "${state.fileName} *" else state.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = state.path,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(
                                onClick = { onSave(textFieldState.text.toString()) },
                                enabled = contentReady && !state.saving && isDirty,
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.saving) "Saving..." else "Save")
                            }
                            IconButton(onClick = requestClose) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                            }
                        }
                    }

                    if (state.loading || state.saving) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (state.error.isNotBlank()) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (contentReady) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$lineCount line(s) · $charCount chars · UTF-8",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            FilterChip(
                                selected = wordWrap,
                                onClick = { wordWrap = !wordWrap },
                                label = { Text("Wrap", maxLines = 1) },
                                modifier = Modifier.heightIn(min = 32.dp),
                            )
                        }
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            val fieldMod = if (wordWrap) {
                                Modifier
                                    .fillMaxSize()
                                    .padding(12.dp)
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(hScroll)
                                    .widthIn(min = 320.dp)
                                    .padding(12.dp)
                            }
                            BasicTextField(
                                state = textFieldState,
                                enabled = !state.saving,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                lineLimits = TextFieldLineLimits.MultiLine(),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                scrollState = vScroll,
                                modifier = fieldMod,
                            )
                        }
                    } else if (!state.loading) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("Your edits to '${state.fileName}' have not been saved yet.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDiscard = false
                        onClose()
                    },
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep Editing") }
            },
        )
    }
}
