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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dev.hone.data.dexopt.DexoptEngine
import com.dev.hone.data.files.CodeSyntaxHighlighter
import com.dev.hone.data.files.FileBrowserTab
import com.dev.hone.data.files.FileClipboardMode
import com.dev.hone.data.files.FileEntry
import com.dev.hone.data.files.FileManagerEngine
import com.dev.hone.data.files.FileProperties
import com.dev.hone.data.files.FileSortBy
import com.dev.hone.data.files.FolderBookmark
import com.dev.hone.data.files.SortOrder
import com.dev.hone.data.files.SyntaxLanguage
import com.dev.hone.data.files.SyntaxTokenType
import com.dev.hone.data.files.TextEditorChunk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilesTab(
    state: HoneUiState,
    viewModel: HoneViewModel,
    onRequestStorageAccess: () -> Unit,
) {
    val fm by viewModel.filesState.collectAsStateWithLifecycle()
    val listing = fm.listing
    val zipCtx = fm.zipContext
    val inZip = zipCtx != null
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

    val canGoUp = inZip || (currentPath != "/" && (state.privilege.hasShell || currentPath != FileManagerEngine.INTERNAL_STORAGE_PATH))

    BackHandler(
        enabled = state.activeTab == HoneTab.FILES &&
            fm.editor == null &&
            (fm.selectedPaths.isNotEmpty() || fm.searchActive || canGoUp),
    ) {
        when {
            fm.selectedPaths.isNotEmpty() -> viewModel.clearFileSelection()
            fm.searchActive -> viewModel.setFileSearchActive(false)
            canGoUp -> viewModel.navigateUpDirectory()
        }
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var bookmarksSheetOpen by remember { mutableStateOf(false) }
    var manageBookmarkTarget by remember { mutableStateOf<FolderBookmark?>(null) }
    val breadcrumbScroll = rememberScrollState()
    val segments = remember(zipCtx, currentPath) {
        if (zipCtx != null) {
            FileManagerEngine.zipBreadcrumbSegments(zipCtx.archiveName, zipCtx.innerPath)
        } else {
            FileManagerEngine.breadcrumbSegments(currentPath)
        }
    }
    val bookmarkedPaths = remember(fm.bookmarks) { fm.bookmarks.map { it.path }.toSet() }
    val isCurrentBookmarked = !inZip && currentPath in bookmarkedPaths

    LaunchedEffect(zipCtx?.archivePath, currentPath) {
        breadcrumbScroll.scrollTo(breadcrumbScroll.maxValue)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Slim full-width Breadcrumb + Toolbar right at the top of Files
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { viewModel.navigateUpDirectory() },
                enabled = canGoUp && !fm.loading,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Parent folder", modifier = Modifier.size(20.dp))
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
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    val isLast = idx == segments.lastIndex
                    TextButton(
                        onClick = {
                            if (!isLast) {
                                if (inZip) viewModel.openZipInnerDirectory(segPath)
                                else viewModel.openDirectory(segPath)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 36.dp),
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
            IconButton(
                onClick = { bookmarksSheetOpen = true },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Places and bookmarks",
                    tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = { viewModel.setFileSearchActive(!fm.searchActive) },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (fm.searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (fm.searchActive) "Close search" else "Search files",
                    modifier = Modifier.size(20.dp),
                )
            }
            Box {
                IconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Rounded.Sort, contentDescription = "Sort and view options", modifier = Modifier.size(20.dp))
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
            if (!inZip) {
                Box {
                    IconButton(
                        onClick = { addMenuExpanded = true },
                        enabled = !fm.busy && listing.loaded,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Create file or folder", modifier = Modifier.size(20.dp))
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
        }

        // Slim 1-line storage meter when on Internal Storage root
        AnimatedVisibility(
            visible = !inZip && currentPath == FileManagerEngine.INTERNAL_STORAGE_PATH && state.storageInfo != null,
        ) {
            state.storageInfo?.let { info ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${DexoptEngine.formatBytes(info.freeBytes)} free / ${DexoptEngine.formatBytes(info.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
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
                            .height(2.5.dp)
                            .clip(CircleShape),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }

        // Archive browse bar when inspecting inside a ZIP file
        AnimatedVisibility(visible = zipCtx != null) {
            zipCtx?.let { zip ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${zip.archiveName} · Read-only",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = { viewModel.openExtractDialogForCurrentZip() },
                            enabled = !fm.busy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp),
                        ) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Extract", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = { viewModel.closeZipArchive() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close archive", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Storage permission banner when on internal storage without direct permission
        AnimatedVisibility(
            visible = !inZip && FileManagerEngine.isUnderInternalStorage(currentPath) && !state.hasStoragePermission,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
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
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Text("Grant")
                    }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        // Contextual multi-select bar
        AnimatedVisibility(visible = fm.selectedPaths.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${fm.selectedPaths.size} selected",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.selectAllVisibleFiles(visibleEntries.map { it.path }) },
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                        }
                        if (inZip) {
                            IconButton(
                                onClick = { viewModel.extractZipEntriesToArchiveFolder(fm.selectedPaths.toList()) },
                                enabled = !fm.busy,
                            ) {
                                Icon(Icons.Rounded.Unarchive, contentDescription = "Extract selected")
                            }
                        } else {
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
                        }
                        IconButton(onClick = { viewModel.clearFileSelection() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                        }
                    }
                }
            }
        }

        // Clipboard bar (Copy / Move destination action)
        AnimatedVisibility(visible = !inZip && fm.clipboard != null) {
            fm.clipboard?.let { clip ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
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
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 38.dp),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste")
                        }
                        IconButton(
                            onClick = { viewModel.clearFileClipboard() },
                            modifier = Modifier.size(38.dp),
                        ) {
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

        // Hairline divider / busy progress bar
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
                .height(2.dp),
        ) {
            if (showProgressBar) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }

        // Main directory contents with pull-to-refresh, directional slide/fade transition, and per-folder scroll restore
        var isPullRefreshing by remember { mutableStateOf(false) }
        LaunchedEffect(fm.loading) {
            if (!fm.loading) isPullRefreshing = false
        }
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = {
                isPullRefreshing = true
                viewModel.refreshCurrentDirectory()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = listing,
                contentKey = { Triple(fm.activeTabId, zipCtx?.archivePath, Triple(it.path, it.loaded, it.error.isNotBlank())) },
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
                modifier = Modifier.fillMaxSize(),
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
                    !pageListing.loaded && pageListing.error.isBlank() -> {
                        Text(
                            text = if (zipCtx != null) "Reading ${zipCtx.archiveName}..." else "Reading ${pageListing.path}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    pageListing.error.isNotBlank() -> {
                        val needsStorage = !inZip && FileManagerEngine.isUnderInternalStorage(pageListing.path) && !state.hasStoragePermission && !state.privilege.hasShell
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            EmptyStateSurface(
                                title = if (inZip) "Cannot open ZIP archive" else "Cannot open folder",
                                body = pageListing.error,
                                actionLabel = when {
                                    inZip -> "Close Archive"
                                    needsStorage -> "Grant Storage Access"
                                    else -> "Retry"
                                },
                                onAction = when {
                                    inZip -> ({ viewModel.closeZipArchive() })
                                    needsStorage -> onRequestStorageAccess
                                    else -> ({ viewModel.refreshCurrentDirectory() })
                                },
                            )
                        }
                    }
                    pageEntries.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            EmptyStateSurface(
                                title = when {
                                    fm.query.isNotBlank() -> "No matching items"
                                    inZip -> "Empty archive folder"
                                    else -> "Empty folder"
                                },
                                body = when {
                                    fm.query.isNotBlank() -> "No item here matches '${fm.query}'."
                                    !fm.showHidden && pageListing.entries.any { it.isHidden } -> "This folder only contains hidden dotfiles."
                                    inZip -> "This archive directory does not contain any entries."
                                    else -> "Create a new folder or file, or paste copied items here."
                                },
                                actionLabel = when {
                                    fm.query.isNotBlank() -> "Clear Search"
                                    !fm.showHidden && pageListing.entries.any { it.isHidden } -> "Show Hidden Files"
                                    inZip -> "Close Archive"
                                    else -> "New Folder"
                                },
                                onAction = when {
                                    fm.query.isNotBlank() -> ({ viewModel.updateFileQuery("") })
                                    !fm.showHidden && pageListing.entries.any { it.isHidden } -> ({ viewModel.toggleShowHiddenFiles() })
                                    inZip -> ({ viewModel.closeZipArchive() })
                                    else -> ({ viewModel.openCreateDialog(isDirectory = true) })
                                },
                            )
                        }
                    }
                    else -> {
                        val scrollKey = "tab:${fm.activeTabId}:" + if (zipCtx != null) "zip:${zipCtx.archivePath}:${pageListing.path}" else pageListing.path
                        val listState = remember(scrollKey) {
                            val (savedIndex, savedOffset) = viewModel.savedFolderScroll(scrollKey)
                            LazyListState(savedIndex, savedOffset)
                        }
                        DisposableEffect(scrollKey) {
                            onDispose {
                                viewModel.saveFolderScroll(
                                    scrollKey,
                                    listState.firstVisibleItemIndex,
                                    listState.firstVisibleItemScrollOffset,
                                )
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 6.dp),
                        ) {
                            items(pageEntries, key = { it.path }) { entry ->
                                val isSelected = entry.path in fm.selectedPaths
                                FileRow(
                                    entry = entry,
                                    selected = isSelected,
                                    selectionMode = fm.selectedPaths.isNotEmpty(),
                                    inZipArchive = inZip,
                                    isBookmarked = !inZip && entry.isDirectory && entry.path in bookmarkedPaths,
                                    onClick = { viewModel.onFileEntryClick(entry) },
                                    onLongClick = { viewModel.toggleFileSelection(entry.path) },
                                    onOpenExternal = {
                                        if (inZip) viewModel.openOrShareZipEntry(entry, share = false)
                                        else viewModel.openOrShareFile(entry, share = false)
                                    },
                                    onEditText = {
                                        if (inZip) viewModel.openZipTextEntry(entry)
                                        else viewModel.openTextEditor(entry)
                                    },
                                    onShare = {
                                        if (inZip) viewModel.openOrShareZipEntry(entry, share = true)
                                        else viewModel.openOrShareFile(entry, share = true)
                                    },
                                    onOpenZip = { viewModel.openZipArchive(entry) },
                                    onOpenInNewTab = { viewModel.addFileTab(entry.path) },
                                    onToggleBookmark = { viewModel.toggleBookmark(entry.path, entry.name) },
                                    onCopy = { viewModel.stageFileClipboard(FileClipboardMode.COPY, listOf(entry.path)) },
                                    onMove = { viewModel.stageFileClipboard(FileClipboardMode.MOVE, listOf(entry.path)) },
                                    onRename = { viewModel.openRenameDialog(entry) },
                                    onCompress = { viewModel.openCompressDialog(listOf(entry)) },
                                    onExtract = {
                                        if (inZip) viewModel.extractZipEntriesToArchiveFolder(listOf(entry.path))
                                        else viewModel.openExtractDialog(entry)
                                    },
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

        // Thumb-friendly multi-folder tab strip docked at the bottom of Files tab
        FolderTabStrip(
            tabs = fm.tabs,
            activeTabId = fm.activeTabId,
            onSelectTab = { viewModel.selectFileTab(it) },
            onCloseTab = { viewModel.closeFileTab(it) },
            onAddTab = { viewModel.addFileTab() },
        )
    }

    // --- File Manager Dialogs ---

    if (bookmarksSheetOpen) {
        BookmarksBottomSheet(
            bookmarks = fm.bookmarks,
            hasShell = state.privilege.hasShell,
            currentPath = if (inZip) null else currentPath,
            isCurrentBookmarked = isCurrentBookmarked,
            onToggleCurrent = {
                if (!inZip) viewModel.toggleBookmark(currentPath)
            },
            onOpenPath = { path ->
                bookmarksSheetOpen = false
                viewModel.openDirectory(path)
            },
            onEditBookmark = { bm ->
                manageBookmarkTarget = bm
            },
            onRemoveBookmark = { bm ->
                viewModel.removeBookmark(bm.path)
            },
            onDismiss = { bookmarksSheetOpen = false },
        )
    }

    manageBookmarkTarget?.let { bm ->
        ManageBookmarkDialog(
            bookmark = bm,
            onRename = { newLabel ->
                viewModel.renameBookmark(bm.path, newLabel)
                manageBookmarkTarget = null
            },
            onRemove = {
                viewModel.removeBookmark(bm.path)
                manageBookmarkTarget = null
            },
            onDismiss = { manageBookmarkTarget = null },
        )
    }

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
            fontSizeSp = fm.editorFontSizeSp,
            onFontSizeChange = { viewModel.setEditorFontSizeSp(it) },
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
    inZipArchive: Boolean,
    isBookmarked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onEditText: () -> Unit,
    onShare: () -> Unit,
    onOpenZip: () -> Unit,
    onOpenInNewTab: () -> Unit,
    onToggleBookmark: () -> Unit,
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
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                    verticalArrangement = Arrangement.spacedBy(1.dp),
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
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Actions for ${entry.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (inZipArchive) {
                        if (!entry.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("View as Text") },
                                leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onEditText() },
                            )
                            DropdownMenuItem(
                                text = { Text("Open with...") },
                                leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onOpenExternal() },
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onShare() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Extract to archive folder") },
                            leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onExtract() },
                        )
                    } else {
                        if (entry.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Open in New Tab") },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onOpenInNewTab() },
                            )
                            DropdownMenuItem(
                                text = { Text(if (isBookmarked) "Remove Bookmark" else "Bookmark Folder") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = { menuOpen = false; onToggleBookmark() },
                            )
                        }
                        if (!entry.isDirectory && entry.extension == "zip") {
                            DropdownMenuItem(
                                text = { Text("Open ZIP") },
                                leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onOpenZip() },
                            )
                            DropdownMenuItem(
                                text = { Text("Extract ZIP") },
                                leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { menuOpen = false; onExtract() },
                            )
                        }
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
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 48.dp),
            )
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
private fun FolderTabStrip(
    tabs: List<FileBrowserTab>,
    activeTabId: Long,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onAddTab: () -> Unit,
) {
    val tabScroll = rememberScrollState()
    var prevCount by remember { mutableIntStateOf(tabs.size) }
    LaunchedEffect(tabs.size) {
        if (tabs.size > prevCount) {
            tabScroll.animateScrollTo(tabScroll.maxValue)
        }
        prevCount = tabs.size
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(tabScroll),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tabs.forEach { tab ->
                        val active = tab.id == activeTabId
                        val canClose = tabs.size > 1
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectTab(tab.id) },
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 10.dp,
                                    end = if (canClose) 2.dp else 10.dp,
                                    top = 2.dp,
                                    bottom = 2.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (tab.zipContext != null) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderZip,
                                        contentDescription = null,
                                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 132.dp),
                                )
                                if (canClose) {
                                    IconButton(
                                        onClick = { onCloseTab(tab.id) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Close tab ${tab.label}",
                                            tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                IconButton(
                    onClick = onAddTab,
                    enabled = tabs.size < FileManagerEngine.MAX_FILE_TABS,
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New folder tab",
                        tint = if (tabs.size < FileManagerEngine.MAX_FILE_TABS) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksBottomSheet(
    bookmarks: List<FolderBookmark>,
    hasShell: Boolean,
    currentPath: String?,
    isCurrentBookmarked: Boolean,
    onToggleCurrent: () -> Unit,
    onOpenPath: (String) -> Unit,
    onEditBookmark: (FolderBookmark) -> Unit,
    onRemoveBookmark: (FolderBookmark) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val internalPath = FileManagerEngine.INTERNAL_STORAGE_PATH
    val quickPlaces = remember(hasShell) {
        buildList {
            add("Internal" to internalPath)
            add("Download" to "$internalPath/Download")
            add("Android/data" to "$internalPath/Android/data")
            if (hasShell) {
                add("Root /" to "/")
                add("/data" to "/data")
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Places & Bookmarks",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (currentPath != null) {
                    FilledTonalButton(
                        onClick = onToggleCurrent,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Icon(
                            imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isCurrentBookmarked) "Remove Current" else "Bookmark Here")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickPlaces.forEach { (label, targetPath) ->
                    val active = currentPath != null && currentPath == targetPath
                    FilterChip(
                        selected = active,
                        onClick = { onOpenPath(targetPath) },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 38.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (bookmarks.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No saved folder bookmarks yet. Tap 'Bookmark Here' or use a folder's menu to pin folders you open often.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(bookmarks, key = { it.path }) { bm ->
                        val active = currentPath != null && currentPath == bm.path
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPath(bm.path) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = bm.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = bm.path,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onEditBookmark(bm) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Rename bookmark ${bm.label}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(onClick = { onRemoveBookmark(bm) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove bookmark ${bm.label}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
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
private fun ManageBookmarkDialog(
    bookmark: FolderBookmark,
    onRename: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember(bookmark.path) { mutableStateOf(bookmark.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder Bookmark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = bookmark.path,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRename(label.trim()) },
                enabled = label.trim().isNotEmpty() && label.trim() != bookmark.label,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Remove")
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun TextEditorDialog(
    state: TextEditorState,
    fontSizeSp: Float,
    onFontSizeChange: (Float) -> Unit,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
) {
    val contentReady = !state.loading && !state.loadFailed
    var confirmDiscard by remember { mutableStateOf(false) }

    key(state.path, state.loadVersion, contentReady) {
        var chunks by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf<List<TextEditorChunk>>(emptyList())
        }
        var chunksReady by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf(false)
        }
        var maxLineChars by remember(state.path, state.loadVersion, contentReady) {
            mutableIntStateOf(80)
        }
        var editingChunkId by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf<Long?>(null)
        }
        var activeFieldState by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf<Pair<Long, TextFieldState>?>(null)
        }
        var wordWrap by remember(state.path, state.loadVersion, contentReady) {
            mutableStateOf(true)
        }
        val liveFontSizeState = remember { mutableFloatStateOf(fontSizeSp) }
        LaunchedEffect(fontSizeSp) { liveFontSizeState.floatValue = fontSizeSp }
        var liveFontSizeSp by liveFontSizeState
        var findVisible by remember(state.path, state.loadVersion) { mutableStateOf(false) }
        var findQuery by remember(state.path, state.loadVersion) { mutableStateOf("") }
        var lastScrolledQuery by remember(state.path, state.loadVersion) { mutableStateOf("") }
        var matchChunkIndices by remember(state.path, state.loadVersion) { mutableStateOf<List<Int>>(emptyList()) }
        var activeMatchPos by remember(state.path, state.loadVersion) { mutableIntStateOf(0) }

        var isDirty by remember(state.path, state.loadVersion, state.initialContent) { mutableStateOf(false) }
        var lineCount by remember(state.path, state.loadVersion, contentReady) { mutableIntStateOf(0) }
        var charCount by remember(state.path, state.loadVersion, contentReady) {
            mutableIntStateOf(if (contentReady) state.initialContent.length else 0)
        }

        val listState = rememberLazyListState()
        val hScroll = rememberScrollState()
        val scope = rememberCoroutineScope()

        LaunchedEffect(contentReady, state.initialContent) {
            if (!contentReady) return@LaunchedEffect
            val (split, maxLen) = withContext(Dispatchers.Default) {
                val c = FileManagerEngine.splitTextIntoChunks(state.initialContent)
                c to FileManagerEngine.maxChunkLineLength(c)
            }
            chunks = split
            maxLineChars = maxLen.coerceAtLeast(40)
            lineCount = split.lastOrNull()?.let { it.startLine + it.lineCount - 1 } ?: 1
            charCount = state.initialContent.length
            isDirty = false
            chunksReady = true
            if (!state.readOnly && state.initialContent.isEmpty() && split.isNotEmpty()) {
                editingChunkId = split.first().id
            }
        }

        LaunchedEffect(findQuery, chunks) {
            if (findQuery.isBlank() || chunks.isEmpty()) {
                matchChunkIndices = emptyList()
                activeMatchPos = 0
                lastScrolledQuery = ""
                return@LaunchedEffect
            }
            val queryChanged = findQuery != lastScrolledQuery
            delay(120L)
            val hits = withContext(Dispatchers.Default) {
                FileManagerEngine.findMatchingChunkIndices(chunks, findQuery)
            }
            matchChunkIndices = hits
            if (queryChanged) {
                lastScrolledQuery = findQuery
                activeMatchPos = 0
                if (hits.isNotEmpty()) {
                    listState.animateScrollToItem(hits.first())
                }
            } else {
                activeMatchPos = if (hits.isEmpty()) 0 else activeMatchPos.coerceAtMost(hits.lastIndex)
            }
        }

        fun mergedChunksSnapshot(): List<TextEditorChunk> {
            val active = activeFieldState ?: return chunks
            val liveText = active.second.text.toString()
            return chunks.map { c -> if (c.id == active.first && c.text != liveText) c.copy(text = liveText) else c }
        }

        fun currentFullText(): String = FileManagerEngine.joinEditorChunks(mergedChunksSnapshot())

        fun updateChunkText(chunkId: Long, newText: String) {
            val cur = chunks
            val idx = cur.indexOfFirst { it.id == chunkId }
            if (idx < 0 || cur[idx].text == newText) return
            val updated = cur.toMutableList()
            updated[idx] = updated[idx].copy(text = newText)
            val recomputed = FileManagerEngine.recomputeChunkLines(updated)
            chunks = recomputed
            lineCount = recomputed.lastOrNull()?.let { it.startLine + it.lineCount - 1 } ?: 1
            val totalChars = recomputed.sumOf { it.text.length } + recomputed.dropLast(1).count { !it.joinsNextWithoutNewline }
            charCount = totalChars
            isDirty = totalChars != state.initialContent.length || FileManagerEngine.joinEditorChunks(recomputed) != state.initialContent
        }

        val requestClose = {
            val dirtyNow = !state.readOnly && chunksReady && (isDirty || currentFullText() != state.initialContent)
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
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isDirty && !state.readOnly) "${state.fileName} *" else state.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (state.readOnly) "Read-only · ${state.path}" else state.path,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (contentReady) {
                                IconButton(
                                    onClick = {
                                        findVisible = !findVisible
                                        if (!findVisible) findQuery = ""
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Find in file",
                                        tint = if (findVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (!state.readOnly) {
                                Button(
                                    onClick = {
                                        val full = currentFullText()
                                        editingChunkId = null
                                        onSave(full)
                                    },
                                    enabled = chunksReady && !state.saving && isDirty,
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.saving) "Saving..." else "Save")
                                }
                            }
                            IconButton(onClick = requestClose) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                            }
                        }
                    }

                    if (state.loading || state.saving || (contentReady && !chunksReady)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (state.error.isNotBlank()) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    AnimatedVisibility(visible = contentReady && findVisible) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = { findQuery = it },
                                placeholder = { Text("Find in file...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (matchChunkIndices.isEmpty()) "0/0" else "${activeMatchPos + 1}/${matchChunkIndices.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = {
                                    if (matchChunkIndices.isNotEmpty()) {
                                        val prev = if (activeMatchPos <= 0) matchChunkIndices.lastIndex else activeMatchPos - 1
                                        activeMatchPos = prev
                                        scope.launch { listState.animateScrollToItem(matchChunkIndices[prev]) }
                                    }
                                },
                                enabled = matchChunkIndices.size > 1,
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                            }
                            IconButton(
                                onClick = {
                                    if (matchChunkIndices.isNotEmpty()) {
                                        val next = (activeMatchPos + 1) % matchChunkIndices.size
                                        activeMatchPos = next
                                        scope.launch { listState.animateScrollToItem(matchChunkIndices[next]) }
                                    }
                                },
                                enabled = matchChunkIndices.size > 1,
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                            }
                        }
                    }

                    if (chunksReady) {
                        // Compact status + scale (zoom) + word wrap toolbar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$lineCount ln · $charCount ch",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = (liveFontSizeSp - 1f).coerceIn(
                                            FileManagerEngine.EDITOR_MIN_FONT_SP,
                                            FileManagerEngine.EDITOR_MAX_FONT_SP,
                                        )
                                        liveFontSizeSp = next
                                        onFontSizeChange(next)
                                    },
                                    enabled = liveFontSizeSp > FileManagerEngine.EDITOR_MIN_FONT_SP,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease font size", modifier = Modifier.size(18.dp))
                                }
                                TextButton(
                                    onClick = {
                                        liveFontSizeSp = FileManagerEngine.EDITOR_DEFAULT_FONT_SP
                                        onFontSizeChange(FileManagerEngine.EDITOR_DEFAULT_FONT_SP)
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) {
                                    Text(
                                        text = "${liveFontSizeSp.roundToInt()}sp",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val next = (liveFontSizeSp + 1f).coerceIn(
                                            FileManagerEngine.EDITOR_MIN_FONT_SP,
                                            FileManagerEngine.EDITOR_MAX_FONT_SP,
                                        )
                                        liveFontSizeSp = next
                                        onFontSizeChange(next)
                                    },
                                    enabled = liveFontSizeSp < FileManagerEngine.EDITOR_MAX_FONT_SP,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase font size", modifier = Modifier.size(18.dp))
                                }
                                FilterChip(
                                    selected = wordWrap,
                                    onClick = { wordWrap = !wordWrap },
                                    label = { Text("Wrap", maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 32.dp),
                                )
                            }
                        }

                        if (!state.readOnly && editingChunkId == null && chunks.size > 1) {
                            Text(
                                text = "Tap any block to edit · Pinch or use -/+ to scale",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        val lineHeightSp = (liveFontSizeSp * 1.42f).sp
                        val codeStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = liveFontSizeSp.sp,
                            lineHeight = lineHeightSp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val gutterStyle = codeStyle.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                            textAlign = TextAlign.End,
                        )
                        val syntaxLanguage = remember(state.fileName) {
                            CodeSyntaxHighlighter.detectLanguage(state.fileName)
                        }
                        val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                        val syntaxPalette = remember(isDarkSurface) {
                            if (isDarkSurface) DarkSyntaxPalette else LightSyntaxPalette
                        }
                        val gutterWidthDp = remember(lineCount, liveFontSizeSp) {
                            val digits = lineCount.coerceAtLeast(1).toString().length.coerceAtLeast(2)
                            ((digits * liveFontSizeSp * 0.68f) + 20f).roundToInt().dp
                        }
                        val highlightBg = MaterialTheme.colorScheme.primaryContainer
                        val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        var zoomed = false
                                        do {
                                            val event = awaitPointerEvent()
                                            if (event.changes.count { it.pressed } >= 2) {
                                                val zoom = event.calculateZoom()
                                                if (abs(zoom - 1f) > 0.005f) {
                                                    zoomed = true
                                                    liveFontSizeSp = (liveFontSizeSp * zoom).coerceIn(
                                                        FileManagerEngine.EDITOR_MIN_FONT_SP,
                                                        FileManagerEngine.EDITOR_MAX_FONT_SP,
                                                    )
                                                    event.changes.forEach { if (it.pressed) it.consume() }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                        if (zoomed) {
                                            val snapped = (liveFontSizeSp * 2f).roundToInt() / 2f
                                            liveFontSizeSp = snapped
                                            onFontSizeChange(snapped)
                                        }
                                    }
                                },
                        ) {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val contentWidthDp = maxOf(
                                    maxWidth,
                                    gutterWidthDp + (minOf(maxLineChars, 400) * liveFontSizeSp * 0.66f).dp + 28.dp,
                                )
                                val listModifier = if (wordWrap) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier
                                        .width(contentWidthDp)
                                        .fillMaxHeight()
                                }
                                val listContent: @Composable () -> Unit = {
                                    LazyColumn(
                                        state = listState,
                                        modifier = listModifier,
                                        contentPadding = PaddingValues(vertical = 8.dp),
                                    ) {
                                        itemsIndexed(chunks, key = { _, chunk -> chunk.id }) { chunkIdx, chunk ->
                                            val isEditing = !state.readOnly && editingChunkId == chunk.id
                                            if (isEditing) {
                                                EditableCodeChunk(
                                                    chunk = chunk,
                                                    codeStyle = codeStyle,
                                                    enabled = !state.saving,
                                                    onBindState = { st -> activeFieldState = chunk.id to st },
                                                    onUnbindState = {
                                                        if (activeFieldState?.first == chunk.id) activeFieldState = null
                                                    },
                                                    onTextChange = { updated -> updateChunkText(chunk.id, updated) },
                                                    onDone = { editingChunkId = null },
                                                )
                                            } else {
                                                val prevJoined = chunkIdx > 0 && chunks[chunkIdx - 1].joinsNextWithoutNewline
                                                HighlightedCodeChunk(
                                                    chunk = chunk,
                                                    prevJoinedWithoutNewline = prevJoined,
                                                    language = syntaxLanguage,
                                                    palette = syntaxPalette,
                                                    findQuery = findQuery,
                                                    highlightBg = highlightBg,
                                                    highlightFg = highlightFg,
                                                    codeStyle = codeStyle,
                                                    gutterStyle = gutterStyle,
                                                    gutterWidthDp = gutterWidthDp,
                                                    readOnly = state.readOnly,
                                                    onTapChunk = { editingChunkId = chunk.id },
                                                )
                                            }
                                        }
                                    }
                                }
                                if (wordWrap) {
                                    listContent()
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .horizontalScroll(hScroll),
                                    ) {
                                        listContent()
                                    }
                                }
                            }
                        }
                    } else if (!state.loading && state.loadFailed) {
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

@Composable
private fun EditableCodeChunk(
    chunk: TextEditorChunk,
    codeStyle: androidx.compose.ui.text.TextStyle,
    enabled: Boolean,
    onBindState: (TextFieldState) -> Unit,
    onUnbindState: () -> Unit,
    onTextChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val fieldState = rememberTextFieldState(initialText = chunk.text)
    val focusRequester = remember { FocusRequester() }

    DisposableEffect(chunk.id, fieldState) {
        onBindState(fieldState)
        onDispose {
            onTextChange(fieldState.text.toString())
            onUnbindState()
        }
    }

    LaunchedEffect(chunk.id) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .collectLatest { text ->
                onTextChange(text)
            }
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val endLine = chunk.startLine + chunk.lineCount - 1
                Text(
                    text = "Editing lines ${chunk.startLine}-$endLine",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = {
                        onTextChange(fieldState.text.toString())
                        onDone()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Text("Done")
                }
            }
            BasicTextField(
                state = fieldState,
                enabled = enabled,
                textStyle = codeStyle,
                lineLimits = TextFieldLineLimits.MultiLine(),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
    }
}

private data class SyntaxColorPalette(
    val tag: Color,
    val keyword: Color,
    val attribute: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val inlineCode: Color,
    val punctuation: Color,
)

private val DarkSyntaxPalette = SyntaxColorPalette(
    tag = Color(0xFF74CBC3),
    keyword = Color(0xFFCF9FFF),
    attribute = Color(0xFF82B1FF),
    string = Color(0xFFA5D6A7),
    number = Color(0xFFFFCC80),
    comment = Color(0xFF8B9994),
    inlineCode = Color(0xFF79B8FF),
    punctuation = Color(0xFF94A39E),
)

private val LightSyntaxPalette = SyntaxColorPalette(
    tag = Color(0xFF0F6B64),
    keyword = Color(0xFF7C3AED),
    attribute = Color(0xFF1565C0),
    string = Color(0xFF2E7D32),
    number = Color(0xFFB45309),
    comment = Color(0xFF5F6B66),
    inlineCode = Color(0xFF1565C0),
    punctuation = Color(0xFF5A6661),
)

@Composable
private fun HighlightedCodeChunk(
    chunk: TextEditorChunk,
    prevJoinedWithoutNewline: Boolean,
    language: SyntaxLanguage,
    palette: SyntaxColorPalette,
    findQuery: String,
    highlightBg: Color,
    highlightFg: Color,
    codeStyle: androidx.compose.ui.text.TextStyle,
    gutterStyle: androidx.compose.ui.text.TextStyle,
    gutterWidthDp: androidx.compose.ui.unit.Dp,
    readOnly: Boolean,
    onTapChunk: () -> Unit,
) {
    val lines = remember(chunk.text) { chunk.text.split('\n') }
    val styledLines = remember(lines, language, palette, findQuery, highlightBg, highlightFg) {
        lines.map { line ->
            buildSyntaxHighlightedLine(line, language, palette, findQuery, highlightBg, highlightFg)
        }
    }
    val containerMod = if (readOnly) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapChunk)
    }
    Column(modifier = containerMod) {
        styledLines.forEachIndexed { idx, annotatedLine ->
            val lineNumLabel = if (idx == 0 && prevJoinedWithoutNewline) "" else (chunk.startLine + idx).toString()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = lineNumLabel,
                    style = gutterStyle,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .width(gutterWidthDp)
                        .padding(start = 4.dp, end = 8.dp),
                )
                if (readOnly) {
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        Text(text = annotatedLine, style = codeStyle)
                    }
                } else {
                    Text(
                        text = annotatedLine,
                        style = codeStyle,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun buildSyntaxHighlightedLine(
    line: String,
    language: SyntaxLanguage,
    palette: SyntaxColorPalette,
    query: String,
    highlightBg: Color,
    highlightFg: Color,
) = buildAnnotatedString {
    append(line)
    if (line.isEmpty()) return@buildAnnotatedString
    if (language != SyntaxLanguage.PLAIN) {
        for (tok in CodeSyntaxHighlighter.tokenizeLine(line, language)) {
            val style = when (tok.type) {
                SyntaxTokenType.TAG -> SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium)
                SyntaxTokenType.KEYWORD -> SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
                SyntaxTokenType.ATTRIBUTE -> SpanStyle(color = palette.attribute)
                SyntaxTokenType.STRING -> SpanStyle(color = palette.string)
                SyntaxTokenType.NUMBER -> SpanStyle(color = palette.number)
                SyntaxTokenType.COMMENT -> SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
                SyntaxTokenType.INLINE_CODE -> SpanStyle(color = palette.inlineCode)
                SyntaxTokenType.PUNCTUATION -> SpanStyle(color = palette.punctuation)
            }
            addStyle(style = style, start = tok.start, end = tok.end)
        }
    }
    if (query.isNotEmpty()) {
        var start = 0
        while (start < line.length) {
            val hit = line.indexOf(query, startIndex = start, ignoreCase = true)
            if (hit < 0) break
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.SemiBold,
                ),
                start = hit,
                end = hit + query.length,
            )
            start = hit + query.length
        }
    }
}
