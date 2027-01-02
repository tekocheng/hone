package com.dev.hone.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dev.hone.data.dexopt.AppCacheConfirmMode
import com.dev.hone.data.dexopt.AppCacheEngine
import com.dev.hone.data.dexopt.AppCacheScanResult
import com.dev.hone.data.dexopt.DexoptEngine
import com.dev.hone.data.dexopt.DexoptMode
import com.dev.hone.data.dexopt.DexoptRuntimeState
import com.dev.hone.data.dexopt.DexoptTarget
import com.dev.hone.data.dexopt.SystemCacheStats
import com.dev.hone.data.dexopt.ThemePreference
import com.dev.hone.data.files.DirectoryListing
import com.dev.hone.data.files.FileAccessBackend
import com.dev.hone.data.files.FileBrowserTab
import com.dev.hone.data.files.FileClipboard
import com.dev.hone.data.files.FileClipboardMode
import com.dev.hone.data.files.FileEntry
import com.dev.hone.data.files.FileManagerEngine
import com.dev.hone.data.files.FileProperties
import com.dev.hone.data.files.FileSortBy
import com.dev.hone.data.files.FolderBookmark
import com.dev.hone.data.files.SortOrder
import com.dev.hone.data.files.StorageVolumeInfo
import com.dev.hone.data.files.ZipBrowseContext
import com.dev.hone.data.shell.PrivilegeMode
import com.dev.hone.data.shell.ShellRunner
import com.dev.hone.data.shell.ShizukuBridge
import com.dev.hone.data.shell.ShizukuStatus
import com.dev.hone.data.updater.AppUpdater
import com.dev.hone.data.updater.AvailableUpdate
import com.dev.hone.data.updater.UpdateChannel
import com.dev.hone.service.DexoptForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class HoneTab(val label: String) {
    OPTIMIZE("Optimize"),
    CACHES("Caches"),
    FILES("Files"),
}

enum class CachesSubTab(val label: String) {
    APP_CACHES("App Caches"),
    SYSTEM_CACHES("System Caches"),
}

@Immutable
data class TextEditorState(
    val path: String,
    val fileName: String,
    val initialContent: String = "",
    val loadVersion: Long = 0L,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val saving: Boolean = false,
    val error: String = "",
    val useShell: Boolean = false,
    val readOnly: Boolean = false,
)

@Immutable
data class FileManagerUiState(
    val tabs: List<FileBrowserTab> = listOf(FileBrowserTab(id = 1L)),
    val activeTabId: Long = 1L,
    val listing: DirectoryListing = DirectoryListing(),
    val zipContext: ZipBrowseContext? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val navigationDirection: Int = 0,
    val query: String = "",
    val searchActive: Boolean = false,
    val sortBy: FileSortBy = FileSortBy.NAME,
    val sortOrder: SortOrder = SortOrder.ASC,
    val showHidden: Boolean = false,
    val bookmarks: List<FolderBookmark> = emptyList(),
    val editorFontSizeSp: Float = FileManagerEngine.EDITOR_DEFAULT_FONT_SP,
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: FileClipboard? = null,
    val propertiesTarget: FileProperties? = null,
    val loadingProperties: Boolean = false,
    val chmodTarget: FileEntry? = null,
    val renameTarget: FileEntry? = null,
    val deleteTargets: List<FileEntry> = emptyList(),
    val showCreateDialog: Boolean = false,
    val createIsDirectory: Boolean = true,
    val compressTargets: List<FileEntry> = emptyList(),
    val extractTarget: FileEntry? = null,
    val editor: TextEditorState? = null,
)

@Immutable
data class HoneUiState(
    val setupCompleted: Boolean = false,
    val wizardStep: Int = 0,
    val activeTab: HoneTab = HoneTab.OPTIMIZE,
    val cachesSubTab: CachesSubTab = CachesSubTab.APP_CACHES,
    val privilege: PrivilegeMode = PrivilegeMode.NONE,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val checkingAccess: Boolean = true,
    val notificationsAllowed: Boolean = true,
    val hasStoragePermission: Boolean = false,
    val storageInfo: StorageVolumeInfo? = null,
    val themePref: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = true,
    val mode: DexoptMode = DexoptMode.SPEED_PROFILE,
    val target: DexoptTarget = DexoptTarget.USER_APPS,
    val selectedPackage: String = "",
    val packageQuery: String = "",
    val packages: List<String> = emptyList(),
    val loadingPackages: Boolean = false,
    val packagesError: String = "",
    val showPackagePicker: Boolean = false,
    val cacheStats: SystemCacheStats = SystemCacheStats(),
    val loadingCaches: Boolean = false,
    val cleanDalvikSelected: Boolean = true,
    val cleanResourceSelected: Boolean = false,
    val cleanPackageSelected: Boolean = false,
    val showSystemCacheConfirm: Boolean = false,
    val showPostWipeRebootDialog: Boolean = false,
    val postWipeSummary: String = "",
    val isRebooting: Boolean = false,
    val appCacheScan: AppCacheScanResult = AppCacheScanResult(),
    val scanningAppCaches: Boolean = false,
    val excludedCachePackages: Set<String> = emptySet(),
    val selectedCachePackages: Set<String> = emptySet(),
    val includeCodeCache: Boolean = false,
    val appCacheQuery: String = "",
    val pendingAppCacheConfirm: AppCacheConfirmMode? = null,
    val localNotice: String = "",
    val localNoticeIsError: Boolean = false,
    val runtime: DexoptRuntimeState = DexoptRuntimeState(),
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val autoCheckUpdates: Boolean = true,
    val showUpdateDialog: Boolean = false,
    val checkingUpdate: Boolean = false,
    val downloadingUpdate: Boolean = false,
    val downloadProgress: Int = 0,
    val availableUpdate: AvailableUpdate? = null,
    val verifiedUpdateApk: File? = null,
    val updateError: String = "",
    val updateStatus: String = "",
    val canInstallPackages: Boolean = false,
)

class HoneViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val accessJobRef = AtomicReference<Job?>(null)
    private val accessSeq = AtomicLong(0L)
    private val dirJobRef = AtomicReference<Job?>(null)
    private val dirSeq = AtomicLong(0L)
    private val tabIdGen = AtomicLong(1L)
    private val editorLoadSeq = AtomicLong(0L)
    private val folderScrollPositions = LinkedHashMap<String, Pair<Int, Int>>(32, 0.75f, true)
    private var lastHandledWipeSeq: Long = DexoptForegroundService.runtimeState.value.wipeSuccessSeq
    private var lastHandledAppCacheSeq: Long = DexoptForegroundService.runtimeState.value.appCacheCleanSeq
    private val updateCheckGen = AtomicLong(0L)
    private val updateDownloadGen = AtomicLong(0L)
    private val downloadCancelled = AtomicBoolean(false)
    private val activeCheckConnRef = AtomicReference<HttpURLConnection?>(null)
    private val activeUpdateConnRef = AtomicReference<HttpURLConnection?>(null)
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null

    private val _filesState = MutableStateFlow(
        FileManagerUiState(
            showHidden = prefs.getBoolean(KEY_FM_SHOW_HIDDEN, false),
            sortBy = FileSortBy.entries.firstOrNull { it.name == prefs.getString(KEY_FM_SORT_BY, null) }
                ?: FileSortBy.NAME,
            sortOrder = SortOrder.entries.firstOrNull { it.name == prefs.getString(KEY_FM_SORT_ORDER, null) }
                ?: SortOrder.ASC,
            bookmarks = FileManagerEngine.decodeBookmarks(prefs.getString(KEY_FM_BOOKMARKS, "").orEmpty()),
            editorFontSizeSp = prefs.getFloat(KEY_FM_EDITOR_FONT_SP, FileManagerEngine.EDITOR_DEFAULT_FONT_SP)
                .coerceIn(FileManagerEngine.EDITOR_MIN_FONT_SP, FileManagerEngine.EDITOR_MAX_FONT_SP),
        ),
    )
    val filesState: StateFlow<FileManagerUiState> = _filesState.asStateFlow()

    private val _state = MutableStateFlow(
        HoneUiState(
            setupCompleted = prefs.getBoolean(KEY_SETUP_DONE, false),
            themePref = readThemePref(),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            notificationsAllowed = isNotificationPermissionGranted(application),
            hasStoragePermission = FileManagerEngine.hasDirectStoragePermission(application),
            mode = DexoptMode.entries.firstOrNull { it.name == prefs.getString(KEY_LAST_MODE, null) }
                ?: DexoptMode.SPEED_PROFILE,
            target = DexoptTarget.entries.firstOrNull { it.name == prefs.getString(KEY_LAST_TARGET, null) }
                ?: DexoptTarget.USER_APPS,
            selectedPackage = prefs.getString(KEY_LAST_PKG, "").orEmpty(),
            excludedCachePackages = readExcludedCachePackages(),
            includeCodeCache = prefs.getBoolean(KEY_APP_CACHE_INCLUDE_CODE, false),
            updateChannel = readUpdateChannel(),
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            canInstallPackages = AppUpdater.canInstallPackages(application),
        ),
    )
    val state: StateFlow<HoneUiState> = _state.asStateFlow()

    init {
        DexoptForegroundService.ensureChannels(application)
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdater.cleanupStaleUpdates(application, deleteVerifiedApk = false)
        }
        refreshStorageInfo()
        viewModelScope.launch {
            DexoptForegroundService.runtimeState.collect { rt ->
                val showReboot = rt.wipeSuccessSeq > lastHandledWipeSeq
                if (showReboot) lastHandledWipeSeq = rt.wipeSuccessSeq
                val appCacheDone = rt.appCacheCleanSeq > lastHandledAppCacheSeq
                if (appCacheDone) lastHandledAppCacheSeq = rt.appCacheCleanSeq
                // Commit runtime first so refreshAppCaches observes isRunning=false.
                _state.update {
                    it.copy(
                        runtime = rt,
                        showPostWipeRebootDialog = if (showReboot) true else it.showPostWipeRebootDialog,
                        postWipeSummary = if (showReboot) rt.wipeSuccessSummary else it.postWipeSummary,
                    )
                }
                if (showReboot && _state.value.privilege.hasRoot) {
                    refreshCacheStats()
                    refreshStorageInfo()
                }
                if (appCacheDone && _state.value.privilege.hasShell) {
                    refreshAppCaches()
                    refreshStorageInfo()
                }
            }
        }
        ShizukuBridge.setOnStateChangedListener {
            refreshAccess(forceRootProbe = false)
        }
        refreshAccess(forceRootProbe = true)
        if (_state.value.autoCheckUpdates) {
            checkForUpdates(silent = true)
        }
    }

    override fun onCleared() {
        ShizukuBridge.setOnStateChangedListener(null)
        accessJobRef.getAndSet(null)?.cancel()
        dirJobRef.getAndSet(null)?.cancel()
        AppUpdater.disconnectActive(activeCheckConnRef)
        updateCheckJob?.cancel()
        downloadCancelled.set(true)
        AppUpdater.disconnectActive(activeUpdateConnRef)
        updateDownloadJob?.cancel()
        val fmSnap = _filesState.value
        cleanupStagedZipIfUnused(fmSnap.zipContext, emptyList())
        fmSnap.tabs.forEach { tab -> cleanupStagedZipIfUnused(tab.zipContext, emptyList()) }
        super.onCleared()
    }

    fun selectTab(tab: HoneTab) {
        _state.update { it.copy(activeTab = tab) }
        when (tab) {
            HoneTab.OPTIMIZE -> refreshStorageInfo()
            HoneTab.CACHES -> {
                val cur = _state.value
                if (cur.cachesSubTab == CachesSubTab.APP_CACHES &&
                    cur.privilege.hasShell &&
                    !cur.appCacheScan.loaded &&
                    !cur.scanningAppCaches
                ) {
                    refreshAppCaches()
                } else if (cur.cachesSubTab == CachesSubTab.SYSTEM_CACHES &&
                    cur.privilege.hasRoot &&
                    !cur.cacheStats.loaded &&
                    !cur.loadingCaches
                ) {
                    refreshCacheStats()
                }
            }
            HoneTab.FILES -> {
                refreshStorageInfo()
                val fm = _filesState.value
                if (!fm.listing.loaded && !fm.loading) {
                    openDirectory(fm.listing.path, clearSelection = false)
                }
            }
        }
    }

    fun selectCachesSubTab(sub: CachesSubTab) {
        _state.update { it.copy(cachesSubTab = sub) }
        val cur = _state.value
        if (sub == CachesSubTab.APP_CACHES && cur.privilege.hasShell && !cur.appCacheScan.loaded && !cur.scanningAppCaches) {
            refreshAppCaches()
        } else if (sub == CachesSubTab.SYSTEM_CACHES && cur.privilege.hasRoot && !cur.cacheStats.loaded && !cur.loadingCaches) {
            refreshCacheStats()
        }
    }

    fun refreshStorageInfo() {
        val granted = FileManagerEngine.hasDirectStoragePermission(getApplication())
        val prevGranted = _state.value.hasStoragePermission
        _state.update { it.copy(hasStoragePermission = granted) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { FileManagerEngine.readInternalStorageInfo() }
            _state.update { it.copy(storageInfo = info) }
            if (granted && !prevGranted && _state.value.activeTab == HoneTab.FILES) {
                openDirectory(_filesState.value.listing.path, clearSelection = false)
            }
        }
    }

    private fun readExcludedCachePackages(): Set<String> =
        prefs.getStringSet(KEY_APP_CACHE_EXCLUDED, null)
            ?.filter { DexoptEngine.isValidPackageName(it) }
            ?.toSet()
            .orEmpty()

    private fun readUpdateChannel(): UpdateChannel =
        UpdateChannel.entries.firstOrNull { it.name == prefs.getString(KEY_UPDATE_CHANNEL, null) }
            ?: UpdateChannel.STABLE

    fun refreshInstallPermission() {
        _state.update { it.copy(canInstallPackages = AppUpdater.canInstallPackages(getApplication())) }
    }

    fun setShowUpdateDialog(show: Boolean) {
        _state.update {
            it.copy(
                showUpdateDialog = show,
                canInstallPackages = if (show) AppUpdater.canInstallPackages(getApplication()) else it.canInstallPackages,
            )
        }
    }

    fun selectUpdateChannel(channel: UpdateChannel) {
        if (_state.value.updateChannel == channel) return
        prefs.edit().putString(KEY_UPDATE_CHANNEL, channel.name).apply()
        cancelUpdateDownload(silent = true)
        _state.update {
            it.copy(
                updateChannel = channel,
                availableUpdate = null,
                verifiedUpdateApk = null,
                updateError = "",
                updateStatus = "",
            )
        }
        checkForUpdates(silent = false)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
        _state.update { it.copy(autoCheckUpdates = enabled) }
    }

    fun checkForUpdates(silent: Boolean) {
        val gen = updateCheckGen.incrementAndGet()
        AppUpdater.disconnectActive(activeCheckConnRef)
        updateCheckJob?.cancel()
        val channel = _state.value.updateChannel
        if (!silent) {
            _state.update {
                it.copy(
                    checkingUpdate = true,
                    updateError = "",
                    updateStatus = "",
                    verifiedUpdateApk = null,
                )
            }
        }
        updateCheckJob = viewModelScope.launch {
            val result = AppUpdater.checkForUpdate(
                channel = channel,
                activeConnRef = activeCheckConnRef,
                isCancelled = { updateCheckGen.get() != gen },
            )
            if (updateCheckGen.get() != gen) return@launch
            result.onSuccess { update ->
                if (update == null && !_state.value.downloadingUpdate) {
                    viewModelScope.launch(Dispatchers.IO) {
                        AppUpdater.cleanupStaleUpdates(getApplication(), deleteVerifiedApk = true)
                    }
                }
                _state.update {
                    val staleApk = if (update != null && update.tagName == it.availableUpdate?.tagName) it.verifiedUpdateApk else null
                    it.copy(
                        checkingUpdate = false,
                        availableUpdate = update,
                        verifiedUpdateApk = staleApk,
                        updateError = "",
                        updateStatus = if (!silent && update == null) "You are up to date on ${channel.label}." else "",
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        checkingUpdate = false,
                        updateError = if (silent) it.updateError else (err.message ?: "Update check failed."),
                        updateStatus = if (silent) it.updateStatus else "",
                    )
                }
            }
        }
    }

    fun downloadAvailableUpdate() {
        val update = _state.value.availableUpdate ?: return
        if (_state.value.downloadingUpdate) return
        val gen = updateDownloadGen.incrementAndGet()
        downloadCancelled.set(false)
        _state.update {
            it.copy(
                downloadingUpdate = true,
                downloadProgress = 0,
                verifiedUpdateApk = null,
                updateError = "",
                updateStatus = "Preparing download...",
            )
        }
        updateDownloadJob = viewModelScope.launch {
            val result = try {
                AppUpdater.downloadAndVerifyUpdate(
                    context = getApplication(),
                    update = update,
                    activeConnRef = activeUpdateConnRef,
                    onProgress = { pct ->
                        if (updateDownloadGen.get() == gen && !downloadCancelled.get()) {
                            _state.update { it.copy(downloadProgress = pct, updateStatus = "") }
                        }
                    },
                    isCancelled = { downloadCancelled.get() || updateDownloadGen.get() != gen },
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                if (updateDownloadGen.get() == gen) {
                    _state.update {
                        it.copy(downloadingUpdate = false, downloadProgress = 0, updateError = "", updateStatus = "Download cancelled.")
                    }
                }
                return@launch
            }
            if (updateDownloadGen.get() != gen) return@launch
            result.onSuccess { apkFile ->
                _state.update {
                    it.copy(
                        downloadingUpdate = false,
                        downloadProgress = 100,
                        verifiedUpdateApk = apkFile,
                        updateError = "",
                        updateStatus = "SHA-256 verified. Ready to install.",
                        canInstallPackages = AppUpdater.canInstallPackages(getApplication()),
                    )
                }
            }.onFailure { err ->
                val wasCancelled = downloadCancelled.get()
                _state.update {
                    it.copy(
                        downloadingUpdate = false,
                        downloadProgress = 0,
                        updateError = if (wasCancelled) "" else (err.message ?: "Download failed."),
                        updateStatus = if (wasCancelled) "Download cancelled." else "",
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload(silent: Boolean = false) {
        downloadCancelled.set(true)
        updateDownloadGen.incrementAndGet()
        AppUpdater.disconnectActive(activeUpdateConnRef)
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _state.update {
            it.copy(
                downloadingUpdate = false,
                downloadProgress = 0,
                updateStatus = if (silent) "" else "Download cancelled.",
            )
        }
    }

    fun openInstallPermissionSettings() {
        runCatching { AppUpdater.launchInstallPermissionSettings(getApplication()) }
            .onFailure { err ->
                _state.update { it.copy(updateError = err.message ?: "Could not open install permission settings.") }
            }
    }

    fun installVerifiedUpdate() {
        val apk = _state.value.verifiedUpdateApk ?: return
        if (!apk.isFile) {
            _state.update {
                it.copy(
                    verifiedUpdateApk = null,
                    updateError = "Downloaded APK is missing. Download it again.",
                    updateStatus = "",
                )
            }
            return
        }
        val app = getApplication<Application>()
        if (!AppUpdater.canInstallPackages(app)) {
            _state.update { it.copy(canInstallPackages = false) }
            openInstallPermissionSettings()
            return
        }
        AppUpdater.launchApkInstaller(app, apk).onFailure { err ->
            _state.update { it.copy(updateError = err.message ?: "Could not open package installer.") }
        }
    }

    private fun readThemePref(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, null)
        if (raw != null) {
            return ThemePreference.entries.firstOrNull { it.name == raw } ?: ThemePreference.SYSTEM
        }
        return if (prefs.contains(KEY_DARK_LEGACY)) {
            if (prefs.getBoolean(KEY_DARK_LEGACY, false)) ThemePreference.DARK else ThemePreference.LIGHT
        } else {
            ThemePreference.SYSTEM
        }
    }

    fun hasAskedNotificationPermission(): Boolean = prefs.getBoolean(KEY_ASKED_NOTIF, false)

    fun markAskedNotificationPermission() {
        prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply()
    }

    fun refreshNotificationStatus() {
        _state.update { it.copy(notificationsAllowed = isNotificationPermissionGranted(getApplication())) }
    }

    fun setThemePreference(pref: ThemePreference) {
        prefs.edit().putString(KEY_THEME, pref.name).remove(KEY_DARK_LEGACY).apply()
        _state.update { it.copy(themePref = pref) }
    }

    fun cycleTheme(currentlyDark: Boolean) {
        setThemePreference(if (currentlyDark) ThemePreference.LIGHT else ThemePreference.DARK)
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _state.update { it.copy(dynamicColor = enabled) }
    }

    fun setWizardStep(step: Int) {
        _state.update { it.copy(wizardStep = step.coerceIn(0, 2)) }
    }

    fun openSetupWizard() {
        _state.update { it.copy(setupCompleted = false, wizardStep = 0) }
    }

    fun completeSetupWizard() {
        prefs.edit().putBoolean(KEY_SETUP_DONE, true).apply()
        _state.update { it.copy(setupCompleted = true, wizardStep = 0) }
        refreshAccess(forceRootProbe = false)
    }

    fun refreshAccess(forceRootProbe: Boolean = true) {
        val seq = accessSeq.incrementAndGet()
        val job = viewModelScope.launch {
            _state.update { it.copy(checkingAccess = true, localNotice = "") }
            val (priv, shz) = withContext(Dispatchers.IO) {
                ShellRunner.detectPrivilegeMode(forceRootProbe = forceRootProbe) to ShizukuBridge.status.value
            }
            if (seq != accessSeq.get()) return@launch
            _state.update {
                it.copy(
                    privilege = priv,
                    shizukuStatus = shz,
                    checkingAccess = false,
                    notificationsAllowed = isNotificationPermissionGranted(getApplication()),
                    hasStoragePermission = FileManagerEngine.hasDirectStoragePermission(getApplication()),
                    cacheStats = if (priv.hasRoot) it.cacheStats else SystemCacheStats(),
                    appCacheScan = if (priv.hasShell && it.appCacheScan.rootScanned == priv.hasRoot) it.appCacheScan else AppCacheScanResult(),
                    selectedCachePackages = if (priv.hasShell && it.appCacheScan.rootScanned == priv.hasRoot) it.selectedCachePackages else emptySet(),
                    packages = if (priv.hasShell) it.packages else emptyList(),
                    packagesError = if (priv.hasShell) it.packagesError else "",
                )
            }
            if (priv.hasRoot) refreshCacheStats()
            if (priv.hasShell && _state.value.activeTab == HoneTab.CACHES && _state.value.cachesSubTab == CachesSubTab.APP_CACHES) {
                refreshAppCaches()
            }
            if (priv.hasShell && _state.value.target == DexoptTarget.SINGLE_APP && _state.value.packages.isEmpty()) {
                loadUserPackages()
            }
            if (_state.value.activeTab == HoneTab.FILES) {
                refreshCurrentDirectory()
            }
        }
        accessJobRef.getAndSet(job)?.cancel()
    }

    fun requestShizukuPermission() {
        val requested = ShizukuBridge.requestPermission()
        if (!requested) {
            _state.update { it.copy(localNotice = "Open Shizuku and start the service first.", localNoticeIsError = true) }
        } else {
            refreshAccess(forceRootProbe = false)
        }
    }

    fun selectMode(mode: DexoptMode) {
        prefs.edit().putString(KEY_LAST_MODE, mode.name).apply()
        _state.update { it.copy(mode = mode, localNotice = "") }
    }

    fun selectTarget(target: DexoptTarget) {
        prefs.edit().putString(KEY_LAST_TARGET, target.name).apply()
        _state.update { it.copy(target = target, localNotice = "") }
        if (target == DexoptTarget.SINGLE_APP && _state.value.privilege.hasShell && _state.value.packages.isEmpty()) {
            loadUserPackages()
        }
    }

    fun setShowPackagePicker(show: Boolean) {
        _state.update { it.copy(showPackagePicker = show) }
        if (show && _state.value.privilege.hasShell && _state.value.packages.isEmpty()) {
            loadUserPackages()
        }
    }

    fun updatePackageQuery(query: String) {
        _state.update { it.copy(packageQuery = query) }
    }

    fun selectPackage(pkg: String) {
        prefs.edit().putString(KEY_LAST_PKG, pkg).apply()
        _state.update { it.copy(selectedPackage = pkg, showPackagePicker = false, localNotice = "") }
    }

    fun loadUserPackages() {
        if (!_state.value.privilege.hasShell || _state.value.loadingPackages) return
        val seq = accessSeq.get()
        viewModelScope.launch {
            _state.update { it.copy(loadingPackages = true, packagesError = "") }
            val result = DexoptEngine.listInstalledUserPackagesChecked()
            if (seq != accessSeq.get() || !_state.value.privilege.hasShell) {
                _state.update { it.copy(loadingPackages = false) }
                return@launch
            }
            result.onSuccess { pkgs ->
                _state.update { st ->
                    val kept = st.selectedPackage.takeIf { it in pkgs } ?: pkgs.firstOrNull().orEmpty()
                    st.copy(
                        packages = pkgs,
                        selectedPackage = kept,
                        loadingPackages = false,
                        packagesError = if (pkgs.isEmpty()) "No user packages found." else "",
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        loadingPackages = false,
                        packagesError = err.message ?: "Failed to read packages.",
                    )
                }
            }
        }
    }

    fun refreshCacheStats() {
        if (_state.value.loadingCaches) return
        val seq = accessSeq.get()
        viewModelScope.launch {
            _state.update { it.copy(loadingCaches = true) }
            val stats = DexoptEngine.readSystemCacheStats()
            if (seq != accessSeq.get() || !_state.value.privilege.hasRoot) {
                _state.update { it.copy(loadingCaches = false) }
                return@launch
            }
            _state.update { it.copy(cacheStats = stats, loadingCaches = false) }
        }
    }

    fun setSystemCacheTargets(dalvik: Boolean, resource: Boolean, packageCache: Boolean) {
        _state.update {
            it.copy(
                cleanDalvikSelected = dalvik,
                cleanResourceSelected = resource,
                cleanPackageSelected = packageCache,
            )
        }
    }

    fun setShowSystemCacheConfirm(show: Boolean) {
        _state.update { it.copy(showSystemCacheConfirm = show) }
    }

    fun refreshAppCaches() {
        val cur = _state.value
        if (cur.scanningAppCaches || cur.runtime.isRunning) return
        val priv = cur.privilege
        if (!priv.hasShell) {
            _state.update {
                it.copy(
                    appCacheScan = AppCacheScanResult(loaded = false, error = "Root or Shizuku is required to scan app caches."),
                    scanningAppCaches = false,
                )
            }
            return
        }
        val seq = accessSeq.get()
        viewModelScope.launch {
            _state.update { it.copy(scanningAppCaches = true) }
            val res = AppCacheEngine.scanAppCaches(
                hasRoot = priv.hasRoot,
                hasShell = priv.hasShell,
                ownPackageName = getApplication<Application>().packageName,
            )
            if (seq != accessSeq.get()) {
                _state.update { it.copy(scanningAppCaches = false) }
                return@launch
            }
            _state.update { st ->
                val validPkgs = res.entries.map { it.packageName }.toSet()
                val keptSelection = if (res.loaded) st.selectedCachePackages.intersect(validPkgs) else st.selectedCachePackages
                st.copy(
                    appCacheScan = res,
                    selectedCachePackages = keptSelection,
                    scanningAppCaches = false,
                )
            }
        }
    }

    fun updateAppCacheQuery(query: String) {
        _state.update { it.copy(appCacheQuery = query) }
    }

    fun setIncludeCodeCache(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_CACHE_INCLUDE_CODE, enabled).apply()
        _state.update { it.copy(includeCodeCache = enabled) }
    }

    fun toggleCacheSelection(pkg: String) {
        if (!DexoptEngine.isValidPackageName(pkg)) return
        _state.update { st ->
            if (pkg in st.excludedCachePackages) return@update st
            val next = if (pkg in st.selectedCachePackages) {
                st.selectedCachePackages - pkg
            } else {
                st.selectedCachePackages + pkg
            }
            st.copy(selectedCachePackages = next)
        }
    }

    fun clearCacheSelection() {
        _state.update { it.copy(selectedCachePackages = emptySet()) }
    }

    fun toggleExcludeCachePackage(pkg: String) {
        if (!DexoptEngine.isValidPackageName(pkg)) return
        val nextExcluded = if (pkg in _state.value.excludedCachePackages) {
            _state.value.excludedCachePackages - pkg
        } else {
            _state.value.excludedCachePackages + pkg
        }
        prefs.edit().putStringSet(KEY_APP_CACHE_EXCLUDED, HashSet(nextExcluded)).apply()
        _state.update { st ->
            st.copy(
                excludedCachePackages = nextExcluded,
                selectedCachePackages = st.selectedCachePackages - pkg,
            )
        }
    }

    fun requestCleanAppCaches(mode: AppCacheConfirmMode) {
        val cur = _state.value
        if (cur.runtime.isRunning) return
        if (!cur.privilege.hasShell) {
            _state.update { it.copy(localNotice = "Root or Shizuku is required to clean app caches.", localNoticeIsError = true) }
            return
        }
        if (mode == AppCacheConfirmMode.SELECTED && cur.selectedCachePackages.isEmpty()) {
            _state.update { it.copy(localNotice = "Select at least one app first.", localNoticeIsError = true) }
            return
        }
        _state.update { it.copy(pendingAppCacheConfirm = mode, localNotice = "") }
    }

    fun dismissAppCacheConfirm() {
        _state.update { it.copy(pendingAppCacheConfirm = null) }
    }

    fun confirmCleanAppCaches() {
        val cur = _state.value
        val mode = cur.pendingAppCacheConfirm ?: return
        _state.update { it.copy(pendingAppCacheConfirm = null, localNotice = "") }
        if (cur.runtime.isRunning) return
        if (!cur.privilege.hasShell) {
            _state.update { it.copy(localNotice = "Root or Shizuku is required to clean app caches.", localNoticeIsError = true) }
            return
        }
        val targets = if (mode == AppCacheConfirmMode.SELECTED) {
            cur.selectedCachePackages.filter { DexoptEngine.isValidPackageName(it) && it !in cur.excludedCachePackages }.toSet()
        } else {
            null
        }
        if (targets != null && targets.isEmpty()) {
            _state.update { it.copy(localNotice = "No eligible apps selected.", localNoticeIsError = true) }
            return
        }
        val started = DexoptForegroundService.startCleanAppCaches(
            context = getApplication(),
            hasRoot = cur.privilege.hasRoot,
            includeCodeCache = cur.includeCodeCache,
            targetPackages = targets,
            excludedPackages = cur.excludedCachePackages,
        )
        if (started.isFailure) {
            _state.update {
                it.copy(
                    localNotice = "Failed to start app cache cleanup: ${started.exceptionOrNull()?.message ?: "unknown error"}",
                    localNoticeIsError = true,
                )
            }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(localNotice = "") }
    }

    fun startDexopt(notificationsDeniedNotice: Boolean = false) {
        val cur = _state.value
        if (cur.runtime.isRunning) return
        if (cur.checkingAccess) {
            _state.update { it.copy(localNotice = "Still checking shell access. Try again in a moment.", localNoticeIsError = false) }
            return
        }
        if (!cur.privilege.hasShell) {
            _state.update { it.copy(localNotice = "Root or Shizuku is required to run ART Dexopt.", localNoticeIsError = true) }
            return
        }
        if (cur.mode != DexoptMode.BG_JOB && cur.target == DexoptTarget.SINGLE_APP && !DexoptEngine.isValidPackageName(cur.selectedPackage)) {
            _state.update { it.copy(localNotice = "Select a valid target app first.", localNoticeIsError = true) }
            return
        }
        _state.update {
            it.copy(
                localNotice = if (notificationsDeniedNotice) "Notifications are blocked; progress stays visible here inside Hone." else "",
                localNoticeIsError = false,
            )
        }
        val started = DexoptForegroundService.startDexopt(
            context = getApplication(),
            mode = cur.mode,
            target = cur.target,
            packageName = cur.selectedPackage,
        )
        if (started.isFailure) {
            _state.update {
                it.copy(
                    localNotice = "Failed to start Dexopt service: ${started.exceptionOrNull()?.message ?: "unknown error"}",
                    localNoticeIsError = true,
                )
            }
        }
    }

    fun cancelActiveTask() {
        DexoptForegroundService.cancelDexopt(getApplication())
    }

    fun dismissPostWipeRebootDialog() {
        _state.update { it.copy(showPostWipeRebootDialog = false, postWipeSummary = "") }
    }

    fun rebootSystemNow() {
        if (_state.value.isRebooting) return
        _state.update { it.copy(showPostWipeRebootDialog = false, postWipeSummary = "", isRebooting = true) }
        viewModelScope.launch {
            DexoptEngine.rebootSystem().onFailure { err ->
                _state.update {
                    it.copy(
                        isRebooting = false,
                        localNotice = err.message ?: "Reboot failed.",
                        localNoticeIsError = true,
                    )
                }
            }.onSuccess {
                _state.update { it.copy(isRebooting = false) }
            }
        }
    }

    fun wipeSystemCachesConfirmed() {
        val cur = _state.value
        val dalvik = cur.cleanDalvikSelected
        val resource = cur.cleanResourceSelected
        val packageCache = cur.cleanPackageSelected
        _state.update { it.copy(showSystemCacheConfirm = false, localNotice = "") }
        if (cur.runtime.isRunning) return
        if (!dalvik && !resource && !packageCache) {
            _state.update { it.copy(localNotice = "Select at least one cache target.", localNoticeIsError = true) }
            return
        }
        if (!cur.privilege.hasRoot) {
            _state.update { it.copy(localNotice = "Root access is required to clear system caches.", localNoticeIsError = true) }
            return
        }
        val started = DexoptForegroundService.startWipeCaches(getApplication(), dalvik, resource, packageCache)
        if (started.isFailure) {
            _state.update {
                it.copy(
                    localNotice = "Failed to start cache cleanup service: ${started.exceptionOrNull()?.message ?: "unknown error"}",
                    localNoticeIsError = true,
                )
            }
        }
    }

    fun clearLog() {
        DexoptForegroundService.clearLog()
        _state.update { it.copy(localNotice = "") }
    }

    // --- File Manager ---

    private fun useShellForCurrentDir(): Boolean {
        val cur = _state.value
        val fm = _filesState.value
        return fm.listing.backend == FileAccessBackend.SHELL ||
            FileManagerEngine.isRestrictedInternalSubdir(fm.listing.path) ||
            (!FileManagerEngine.isUnderInternalStorage(fm.listing.path) && cur.privilege.hasShell) ||
            (!cur.hasStoragePermission && cur.privilege.hasShell)
    }

    fun saveFolderScroll(path: String, index: Int, offset: Int) {
        synchronized(folderScrollPositions) {
            folderScrollPositions[path] = index to offset
            if (folderScrollPositions.size > 64) {
                val eldest = folderScrollPositions.entries.iterator().next().key
                folderScrollPositions.remove(eldest)
            }
        }
    }

    fun savedFolderScroll(path: String): Pair<Int, Int> = synchronized(folderScrollPositions) {
        folderScrollPositions[path] ?: (0 to 0)
    }

    private fun inferNavDirection(fromPath: String, toPath: String): Int {
        if (fromPath == toPath) return 0
        val fromPrefix = if (fromPath == "/") "/" else "$fromPath/"
        val toPrefix = if (toPath == "/") "/" else "$toPath/"
        return when {
            toPath.startsWith(fromPrefix) -> 1
            fromPath.startsWith(toPrefix) -> -1
            else -> 0
        }
    }

    private fun cleanupStagedZipIfUnused(ctx: ZipBrowseContext?, remainingTabs: List<FileBrowserTab>) {
        if (ctx == null || !ctx.isStagedCopy || ctx.resolvedLocalPath.isNullOrBlank()) return
        if (remainingTabs.none { it.zipContext?.resolvedLocalPath == ctx.resolvedLocalPath }) {
            runCatching { File(ctx.resolvedLocalPath).delete() }
        }
    }

    private fun updateActiveTab(
        tabs: List<FileBrowserTab>,
        activeTabId: Long,
        path: String,
        zipContext: ZipBrowseContext?,
    ): List<FileBrowserTab> = tabs.map { tab ->
        if (tab.id == activeTabId) tab.copy(path = path, zipContext = zipContext) else tab
    }

    fun addFileTab(initialPath: String? = null) {
        val fm = _filesState.value
        if (fm.tabs.size >= FileManagerEngine.MAX_FILE_TABS) {
            _state.update {
                it.copy(
                    localNotice = "Maximum ${FileManagerEngine.MAX_FILE_TABS} folder tabs open.",
                    localNoticeIsError = false,
                )
            }
            return
        }
        val fallbackPath = fm.zipContext?.let { FileManagerEngine.parentPath(it.archivePath) }
            ?: fm.listing.path
        val targetPath = runCatching {
            FileManagerEngine.normalizePath(initialPath ?: fallbackPath)
        }.getOrDefault(FileManagerEngine.INTERNAL_STORAGE_PATH)
        val newTab = FileBrowserTab(id = tabIdGen.incrementAndGet(), path = targetPath)
        _filesState.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
            )
        }
        openDirectory(targetPath, clearSelection = true, navDirection = 0, switchingTab = true)
    }

    private fun loadTabContent(tab: FileBrowserTab) {
        val zip = tab.zipContext
        if (zip != null) {
            openZipDirectoryInternal(
                archivePath = zip.archivePath,
                archiveName = zip.archiveName,
                innerPath = zip.innerPath,
                useShell = zip.useShell,
                existingLocalPath = zip.resolvedLocalPath,
                existingIsStaged = zip.isStagedCopy,
                clearSelection = true,
                navDirection = 0,
                switchingTab = true,
            )
        } else {
            openDirectory(tab.path, clearSelection = true, navDirection = 0, switchingTab = true)
        }
    }

    fun selectFileTab(tabId: Long) {
        val fm = _filesState.value
        if (tabId == fm.activeTabId) return
        val target = fm.tabs.firstOrNull { it.id == tabId } ?: return
        _filesState.update {
            it.copy(
                activeTabId = target.id,
                selectedPaths = emptySet(),
                query = "",
                searchActive = false,
            )
        }
        loadTabContent(target)
    }

    fun closeFileTab(tabId: Long) {
        val fm = _filesState.value
        if (fm.tabs.size <= 1) return
        val idx = fm.tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return
        val closing = fm.tabs[idx]
        val remaining = fm.tabs.filterNot { it.id == tabId }
        cleanupStagedZipIfUnused(closing.zipContext, remaining)
        if (tabId != fm.activeTabId) {
            _filesState.update { it.copy(tabs = remaining) }
            return
        }
        val nextTab = remaining[(idx - 1).coerceAtLeast(0)]
        _filesState.update {
            it.copy(
                tabs = remaining,
                activeTabId = nextTab.id,
                selectedPaths = emptySet(),
                query = "",
                searchActive = false,
            )
        }
        loadTabContent(nextTab)
    }

    fun openDirectory(
        path: String,
        clearSelection: Boolean = true,
        navDirection: Int? = null,
        switchingTab: Boolean = false,
    ) {
        val target = runCatching { FileManagerEngine.normalizePath(path) }.getOrDefault(FileManagerEngine.INTERNAL_STORAGE_PATH)
        val snapBefore = _filesState.value
        val activeId = snapBefore.activeTabId
        val prevZip = snapBefore.zipContext
        if (!switchingTab && prevZip != null) {
            val otherTabs = snapBefore.tabs.filterNot { it.id == activeId }
            cleanupStagedZipIfUnused(prevZip, otherTabs)
        }
        val prevPath = if (prevZip != null) FileManagerEngine.parentPath(prevZip.archivePath) else snapBefore.listing.path
        val dir = navDirection ?: if (prevZip != null) -1 else inferNavDirection(prevPath, target)
        val seq = dirSeq.incrementAndGet()
        val job = viewModelScope.launch {
            if (seq != dirSeq.get()) return@launch
            _filesState.update {
                it.copy(
                    tabs = updateActiveTab(it.tabs, activeId, target, zipContext = null),
                    zipContext = null,
                    listing = if (switchingTab) DirectoryListing(path = target, loaded = false) else it.listing,
                    loading = true,
                    selectedPaths = if (clearSelection) emptySet() else it.selectedPaths,
                    query = if (clearSelection) "" else it.query,
                    searchActive = if (clearSelection) false else it.searchActive,
                )
            }
            val cur = _state.value
            val fmSnap = _filesState.value
            val rawListing = FileManagerEngine.listDirectory(
                path = target,
                hasShell = cur.privilege.hasShell,
                hasDirectStorage = FileManagerEngine.hasDirectStoragePermission(getApplication()),
            )
            val sortedEntries = if (rawListing.loaded && rawListing.entries.size > 1) {
                withContext(Dispatchers.Default) {
                    FileManagerEngine.sortEntries(rawListing.entries, fmSnap.sortBy, fmSnap.sortOrder)
                }
            } else {
                rawListing.entries
            }
            val listing = rawListing.copy(entries = sortedEntries)
            if (seq != dirSeq.get()) return@launch
            _filesState.update {
                it.copy(
                    tabs = updateActiveTab(it.tabs, activeId, listing.path, zipContext = null),
                    zipContext = null,
                    listing = listing,
                    loading = false,
                    navigationDirection = dir,
                    selectedPaths = if (clearSelection) emptySet() else it.selectedPaths.intersect(listing.entries.map { e -> e.path }.toSet()),
                )
            }
        }
        dirJobRef.getAndSet(job)?.cancel()
    }

    fun openZipArchive(entry: FileEntry) {
        val useShell = useShellForCurrentDir() ||
            !FileManagerEngine.isUnderInternalStorage(entry.path) ||
            FileManagerEngine.isRestrictedInternalSubdir(entry.path)
        openZipDirectoryInternal(
            archivePath = FileManagerEngine.normalizePath(entry.path),
            archiveName = entry.name,
            innerPath = "",
            useShell = useShell,
            existingLocalPath = null,
            existingIsStaged = false,
            clearSelection = true,
            navDirection = 1,
        )
    }

    fun openZipInnerDirectory(innerPath: String, navDirection: Int? = null) {
        val zip = _filesState.value.zipContext ?: return
        val cleanTarget = FileManagerEngine.sanitizeZipEntryPath(innerPath).orEmpty()
        val dir = navDirection ?: when {
            cleanTarget == zip.innerPath -> 0
            zip.innerPath.isEmpty() && cleanTarget.isNotEmpty() -> 1
            cleanTarget.isEmpty() && zip.innerPath.isNotEmpty() -> -1
            cleanTarget.startsWith("${zip.innerPath}/") -> 1
            zip.innerPath.startsWith("$cleanTarget/") -> -1
            else -> 0
        }
        openZipDirectoryInternal(
            archivePath = zip.archivePath,
            archiveName = zip.archiveName,
            innerPath = cleanTarget,
            useShell = zip.useShell,
            existingLocalPath = zip.resolvedLocalPath,
            existingIsStaged = zip.isStagedCopy,
            clearSelection = true,
            navDirection = dir,
        )
    }

    private fun openZipDirectoryInternal(
        archivePath: String,
        archiveName: String,
        innerPath: String,
        useShell: Boolean,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        clearSelection: Boolean,
        navDirection: Int,
        switchingTab: Boolean = false,
    ) {
        val snapBefore = _filesState.value
        val activeId = snapBefore.activeTabId
        val prevZip = snapBefore.zipContext
        if (!switchingTab && prevZip != null && prevZip.archivePath != archivePath) {
            val otherTabs = snapBefore.tabs.filterNot { it.id == activeId }
            cleanupStagedZipIfUnused(prevZip, otherTabs)
        }
        val parentFolder = FileManagerEngine.parentPath(archivePath)
        val seq = dirSeq.incrementAndGet()
        val job = viewModelScope.launch {
            if (seq != dirSeq.get()) return@launch
            val nextCtx = ZipBrowseContext(
                archivePath = archivePath,
                archiveName = archiveName,
                innerPath = innerPath,
                useShell = useShell,
                resolvedLocalPath = existingLocalPath,
                isStagedCopy = existingIsStaged,
            )
            _filesState.update {
                it.copy(
                    tabs = updateActiveTab(it.tabs, activeId, parentFolder, zipContext = nextCtx),
                    zipContext = nextCtx,
                    listing = if (switchingTab) DirectoryListing(path = innerPath, loaded = false) else it.listing,
                    loading = true,
                    selectedPaths = if (clearSelection) emptySet() else it.selectedPaths,
                    query = if (clearSelection) "" else it.query,
                    searchActive = if (clearSelection) false else it.searchActive,
                )
            }
            val cur = _state.value
            val fmSnap = _filesState.value
            val (rawListing, localPath, isStaged) = FileManagerEngine.listZipDirectory(
                context = getApplication(),
                zipPath = archivePath,
                innerPath = innerPath,
                existingLocalPath = existingLocalPath,
                existingIsStaged = existingIsStaged,
                useShell = useShell,
                hasShell = cur.privilege.hasShell,
            )
            val sortedEntries = if (rawListing.loaded && rawListing.entries.size > 1) {
                withContext(Dispatchers.Default) {
                    FileManagerEngine.sortEntries(rawListing.entries, fmSnap.sortBy, fmSnap.sortOrder)
                }
            } else {
                rawListing.entries
            }
            val listing = rawListing.copy(entries = sortedEntries)
            if (seq != dirSeq.get()) {
                if (isStaged && localPath != null && localPath != existingLocalPath) {
                    runCatching { File(localPath).delete() }
                }
                return@launch
            }
            val resolvedCtx = nextCtx.copy(resolvedLocalPath = localPath, isStagedCopy = isStaged)
            _filesState.update {
                it.copy(
                    tabs = updateActiveTab(it.tabs, activeId, parentFolder, zipContext = resolvedCtx),
                    zipContext = resolvedCtx,
                    listing = listing,
                    loading = false,
                    navigationDirection = navDirection,
                    selectedPaths = if (clearSelection) emptySet() else it.selectedPaths.intersect(listing.entries.map { e -> e.path }.toSet()),
                )
            }
        }
        dirJobRef.getAndSet(job)?.cancel()
    }

    fun closeZipArchive() {
        val zip = _filesState.value.zipContext ?: return
        openDirectory(FileManagerEngine.parentPath(zip.archivePath), clearSelection = true, navDirection = -1)
    }

    fun refreshActiveWorkspace() {
        refreshAccess(forceRootProbe = true)
        if (_state.value.activeTab == HoneTab.OPTIMIZE) {
            refreshStorageInfo()
        }
    }

    fun onAppResumed() {
        refreshNotificationStatus()
        refreshInstallPermission()
        refreshStorageInfo()
        val fm = _filesState.value
        if (_state.value.activeTab == HoneTab.FILES &&
            fm.listing.loaded &&
            fm.zipContext == null &&
            fm.editor == null &&
            !fm.loading &&
            !fm.busy
        ) {
            openDirectory(fm.listing.path, clearSelection = false, navDirection = 0)
        }
    }

    fun refreshCurrentDirectory() {
        refreshStorageInfo()
        val zip = _filesState.value.zipContext
        if (zip != null) {
            openZipDirectoryInternal(
                archivePath = zip.archivePath,
                archiveName = zip.archiveName,
                innerPath = zip.innerPath,
                useShell = zip.useShell,
                existingLocalPath = zip.resolvedLocalPath,
                existingIsStaged = zip.isStagedCopy,
                clearSelection = false,
                navDirection = 0,
            )
        } else {
            openDirectory(_filesState.value.listing.path, clearSelection = false, navDirection = 0)
        }
    }

    fun navigateUpDirectory(): Boolean {
        val zip = _filesState.value.zipContext
        if (zip != null) {
            if (zip.innerPath.isEmpty()) {
                closeZipArchive()
            } else {
                val parentInner = zip.innerPath.substringBeforeLast('/', "")
                openZipInnerDirectory(parentInner, navDirection = -1)
            }
            return true
        }
        val cur = _state.value
        val path = FileManagerEngine.normalizePath(_filesState.value.listing.path)
        if (path == "/") return false
        if (!cur.privilege.hasShell && path == FileManagerEngine.INTERNAL_STORAGE_PATH) return false
        openDirectory(FileManagerEngine.parentPath(path), navDirection = -1)
        return true
    }

    fun onFileEntryClick(entry: FileEntry) {
        val fm = _filesState.value
        if (fm.selectedPaths.isNotEmpty()) {
            toggleFileSelection(entry.path)
            return
        }
        if (fm.zipContext != null) {
            if (entry.isDirectory) {
                openZipInnerDirectory(entry.path, navDirection = 1)
            } else if (FileManagerEngine.isLikelyTextFile(entry)) {
                openZipTextEntry(entry)
            } else {
                openOrShareZipEntry(entry, share = false)
            }
            return
        }
        if (entry.isDirectory) {
            openDirectory(entry.path, navDirection = 1)
            return
        }
        if (entry.isSymlink) {
            val useShell = useShellForCurrentDir()
            viewModelScope.launch {
                val isDir = FileManagerEngine.resolvesToDirectory(entry.path, useShell)
                if (isDir) {
                    openDirectory(entry.path, navDirection = 1)
                } else {
                    openRegularFile(entry)
                }
            }
            return
        }
        openRegularFile(entry)
    }

    private fun openRegularFile(entry: FileEntry) {
        when {
            entry.extension == "zip" -> openZipArchive(entry)
            FileManagerEngine.isLikelyTextFile(entry) -> openTextEditor(entry)
            else -> openOrShareFile(entry, share = false)
        }
    }

    fun openExtractDialogForCurrentZip() {
        val zip = _filesState.value.zipContext ?: return
        openExtractDialog(
            FileEntry(
                name = zip.archiveName,
                path = zip.archivePath,
                isDirectory = false,
            ),
        )
    }

    fun extractZipEntriesToArchiveFolder(entryPaths: List<String>) {
        val zip = _filesState.value.zipContext ?: return
        if (entryPaths.isEmpty()) return
        val cur = _state.value
        val destDir = FileManagerEngine.parentPath(zip.archivePath)
        val useShell = zip.useShell ||
            !FileManagerEngine.isUnderInternalStorage(destDir) ||
            FileManagerEngine.isRestrictedInternalSubdir(destDir)
        runFileOp(
            defaultError = "Extraction failed.",
            action = {
                FileManagerEngine.extractZipEntries(
                    context = getApplication(),
                    zipPath = zip.archivePath,
                    entryPaths = entryPaths,
                    destDir = destDir,
                    existingLocalPath = zip.resolvedLocalPath,
                    existingIsStaged = zip.isStagedCopy,
                    useShell = useShell,
                    hasShell = cur.privilege.hasShell,
                )
            },
            onSuccess = { st, count ->
                st.copy(selectedPaths = emptySet()) to "Extracted $count item(s) to '${FileManagerEngine.defaultBookmarkLabel(destDir)}'."
            },
        )
    }

    fun openZipTextEntry(entry: FileEntry) {
        val zip = _filesState.value.zipContext ?: return
        val cur = _state.value
        val rev = editorLoadSeq.incrementAndGet()
        val displayPath = "${zip.archiveName}/${entry.path}"
        _filesState.update {
            it.copy(
                editor = TextEditorState(
                    path = displayPath,
                    fileName = entry.name,
                    loadVersion = rev,
                    loading = true,
                    loadFailed = false,
                    useShell = zip.useShell,
                    readOnly = true,
                ),
            )
        }
        viewModelScope.launch {
            val res = FileManagerEngine.readZipEntryText(
                context = getApplication(),
                zipPath = zip.archivePath,
                entryPath = entry.path,
                existingLocalPath = zip.resolvedLocalPath,
                existingIsStaged = zip.isStagedCopy,
                useShell = zip.useShell,
                hasShell = cur.privilege.hasShell,
            )
            res.onSuccess { text ->
                _filesState.update { fm ->
                    val ed = fm.editor ?: return@update fm
                    if (ed.path != displayPath || ed.loadVersion != rev) return@update fm
                    fm.copy(
                        editor = ed.copy(
                            initialContent = text,
                            loading = false,
                            loadFailed = false,
                            error = "",
                        ),
                    )
                }
            }.onFailure { err ->
                _filesState.update { fm ->
                    val ed = fm.editor ?: return@update fm
                    if (ed.path != displayPath || ed.loadVersion != rev) return@update fm
                    fm.copy(
                        editor = ed.copy(
                            loading = false,
                            loadFailed = true,
                            error = err.message ?: "Could not open archive entry.",
                        ),
                    )
                }
            }
        }
    }

    fun openOrShareZipEntry(entry: FileEntry, share: Boolean) {
        val zip = _filesState.value.zipContext ?: return
        val cur = _state.value
        viewModelScope.launch {
            val res = FileManagerEngine.launchOpenOrShareZipEntry(
                context = getApplication(),
                zipPath = zip.archivePath,
                entryPath = entry.path,
                existingLocalPath = zip.resolvedLocalPath,
                existingIsStaged = zip.isStagedCopy,
                share = share,
                useShell = zip.useShell,
                hasShell = cur.privilege.hasShell,
            )
            res.onFailure { err ->
                _state.update {
                    it.copy(
                        localNotice = err.message ?: if (share) "Could not share entry." else "No app available to open this file.",
                        localNoticeIsError = true,
                    )
                }
            }
        }
    }

    fun toggleBookmark(path: String, label: String? = null) {
        val norm = runCatching { FileManagerEngine.normalizePath(path) }.getOrNull() ?: return
        val existing = _filesState.value.bookmarks
        val already = existing.any { it.path == norm }
        val next = if (already) {
            existing.filterNot { it.path == norm }
        } else {
            val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: FileManagerEngine.defaultBookmarkLabel(norm)
            existing + FolderBookmark(label = cleanLabel, path = norm)
        }
        prefs.edit().putString(KEY_FM_BOOKMARKS, FileManagerEngine.encodeBookmarks(next)).apply()
        _filesState.update { it.copy(bookmarks = next) }
        val shownLabel = existing.firstOrNull { it.path == norm }?.label
            ?: label?.trim()?.takeIf { it.isNotEmpty() }
            ?: FileManagerEngine.defaultBookmarkLabel(norm)
        _state.update {
            it.copy(
                localNotice = if (already) "Removed bookmark '$shownLabel'." else "Bookmarked '$shownLabel'.",
                localNoticeIsError = false,
            )
        }
    }

    fun renameBookmark(path: String, newLabel: String) {
        val norm = runCatching { FileManagerEngine.normalizePath(path) }.getOrNull() ?: return
        val cleanLabel = newLabel.trim()
        if (cleanLabel.isEmpty()) return
        val next = _filesState.value.bookmarks.map { bm ->
            if (bm.path == norm) bm.copy(label = cleanLabel) else bm
        }
        prefs.edit().putString(KEY_FM_BOOKMARKS, FileManagerEngine.encodeBookmarks(next)).apply()
        _filesState.update { it.copy(bookmarks = next) }
    }

    fun removeBookmark(path: String) {
        val norm = runCatching { FileManagerEngine.normalizePath(path) }.getOrNull() ?: return
        val removed = _filesState.value.bookmarks.firstOrNull { it.path == norm } ?: return
        val next = _filesState.value.bookmarks.filterNot { it.path == norm }
        prefs.edit().putString(KEY_FM_BOOKMARKS, FileManagerEngine.encodeBookmarks(next)).apply()
        _filesState.update { it.copy(bookmarks = next) }
        _state.update {
            it.copy(
                localNotice = "Removed bookmark '${removed.label}'.",
                localNoticeIsError = false,
            )
        }
    }

    fun setEditorFontSizeSp(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(FileManagerEngine.EDITOR_MIN_FONT_SP, FileManagerEngine.EDITOR_MAX_FONT_SP)
        prefs.edit().putFloat(KEY_FM_EDITOR_FONT_SP, clamped).apply()
        _filesState.update { it.copy(editorFontSizeSp = clamped) }
    }

    fun toggleFileSelection(path: String) {
        _filesState.update { fm ->
            val cur = fm.selectedPaths
            val next = if (path in cur) cur - path else cur + path
            fm.copy(selectedPaths = next)
        }
    }

    fun selectAllVisibleFiles(paths: List<String>) {
        _filesState.update { it.copy(selectedPaths = paths.toSet()) }
    }

    fun clearFileSelection() {
        _filesState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun setFileSearchActive(active: Boolean) {
        _filesState.update { fm ->
            fm.copy(searchActive = active, query = if (active) fm.query else "")
        }
    }

    fun updateFileQuery(query: String) {
        _filesState.update { it.copy(query = query) }
    }

    fun setFileSort(sortBy: FileSortBy, order: SortOrder) {
        prefs.edit()
            .putString(KEY_FM_SORT_BY, sortBy.name)
            .putString(KEY_FM_SORT_ORDER, order.name)
            .apply()
        val entries = _filesState.value.listing.entries
        val pathSnap = _filesState.value.listing.path
        val zipSnap = _filesState.value.zipContext?.archivePath
        val tabSnap = _filesState.value.activeTabId
        _filesState.update { it.copy(sortBy = sortBy, sortOrder = order) }
        if (entries.size > 1) {
            viewModelScope.launch {
                val sorted = withContext(Dispatchers.Default) {
                    FileManagerEngine.sortEntries(entries, sortBy, order)
                }
                _filesState.update { fm ->
                    if (fm.activeTabId == tabSnap &&
                        fm.listing.path == pathSnap &&
                        fm.zipContext?.archivePath == zipSnap &&
                        fm.sortBy == sortBy &&
                        fm.sortOrder == order
                    ) {
                        fm.copy(listing = fm.listing.copy(entries = sorted))
                    } else {
                        fm
                    }
                }
            }
        }
    }

    fun toggleShowHiddenFiles() {
        val next = !_filesState.value.showHidden
        prefs.edit().putBoolean(KEY_FM_SHOW_HIDDEN, next).apply()
        _filesState.update { it.copy(showHidden = next) }
    }

    fun stageFileClipboard(mode: FileClipboardMode, paths: List<String>) {
        if (paths.isEmpty()) return
        _filesState.update { fm ->
            fm.copy(
                clipboard = FileClipboard(mode = mode, sourcePaths = paths),
                selectedPaths = emptySet(),
            )
        }
        _state.update { st ->
            st.copy(
                localNotice = "${paths.size} item(s) ready to ${mode.label.lowercase()}. Navigate to destination and tap Paste.",
                localNoticeIsError = false,
            )
        }
    }

    fun clearFileClipboard() {
        _filesState.update { it.copy(clipboard = null) }
    }

    private fun <T> runFileOp(
        defaultError: String,
        beforeStart: (FileManagerUiState) -> FileManagerUiState = { it },
        action: suspend () -> Result<T>,
        onSuccess: (FileManagerUiState, T) -> Pair<FileManagerUiState, String>,
    ) {
        if (_filesState.value.busy) return
        _filesState.update { beforeStart(it).copy(busy = true) }
        _state.update { it.copy(localNotice = "") }
        viewModelScope.launch {
            action().onSuccess { value ->
                var notice = ""
                _filesState.update { fm ->
                    val (nextFm, msg) = onSuccess(fm, value)
                    notice = msg
                    nextFm.copy(busy = false)
                }
                _state.update { it.copy(localNotice = notice, localNoticeIsError = false) }
                refreshCurrentDirectory()
            }.onFailure { err ->
                _filesState.update { it.copy(busy = false) }
                _state.update {
                    it.copy(
                        localNotice = err.message ?: defaultError,
                        localNoticeIsError = true,
                    )
                }
            }
        }
    }

    fun pasteClipboardHere() {
        val cur = _state.value
        val fm = _filesState.value
        val clip = fm.clipboard ?: return
        val destDir = fm.listing.path
        val useShell = useShellForCurrentDir() ||
            FileManagerEngine.isRestrictedInternalSubdir(destDir) ||
            clip.sourcePaths.any { !FileManagerEngine.isUnderInternalStorage(it) || FileManagerEngine.isRestrictedInternalSubdir(it) }
        val isMove = clip.mode == FileClipboardMode.MOVE
        runFileOp(
            defaultError = "Transfer failed.",
            action = {
                FileManagerEngine.copyOrMoveEntries(
                    sourcePaths = clip.sourcePaths,
                    destDir = destDir,
                    move = isMove,
                    useShell = useShell,
                    hasShell = cur.privilege.hasShell,
                )
            },
            onSuccess = { st, count ->
                st.copy(clipboard = null) to "${if (isMove) "Moved" else "Copied"} $count item(s)."
            },
        )
    }

    fun openCreateDialog(isDirectory: Boolean) {
        _filesState.update { it.copy(showCreateDialog = true, createIsDirectory = isDirectory) }
    }

    fun dismissCreateDialog() {
        _filesState.update { it.copy(showCreateDialog = false) }
    }

    fun confirmCreateEntry(name: String, isDirectory: Boolean) {
        val cur = _state.value
        val cleanName = name.trim()
        val parentDir = _filesState.value.listing.path
        val useShell = useShellForCurrentDir()
        runFileOp(
            defaultError = "Create failed.",
            beforeStart = { it.copy(showCreateDialog = false) },
            action = { FileManagerEngine.createEntry(parentDir, cleanName, isDirectory, useShell, hasShell = cur.privilege.hasShell) },
            onSuccess = { st, _ ->
                st to "Created ${if (isDirectory) "folder" else "file"} '$cleanName'."
            },
        )
    }

    fun openRenameDialog(entry: FileEntry) {
        _filesState.update { it.copy(renameTarget = entry) }
    }

    fun dismissRenameDialog() {
        _filesState.update { it.copy(renameTarget = null) }
    }

    fun confirmRenameEntry(newName: String) {
        val cur = _state.value
        val target = _filesState.value.renameTarget ?: return
        val cleanName = newName.trim()
        val useShell = useShellForCurrentDir()
        runFileOp(
            defaultError = "Rename failed.",
            beforeStart = { it.copy(renameTarget = null) },
            action = { FileManagerEngine.renameEntry(target.path, cleanName, useShell, hasShell = cur.privilege.hasShell) },
            onSuccess = { st, _ ->
                st to "Renamed to '$cleanName'."
            },
        )
    }

    fun requestDeleteEntries(entries: List<FileEntry>) {
        if (entries.isEmpty()) return
        _filesState.update { it.copy(deleteTargets = entries) }
    }

    fun dismissDeleteDialog() {
        _filesState.update { it.copy(deleteTargets = emptyList()) }
    }

    fun confirmDeleteEntries() {
        val cur = _state.value
        val targets = _filesState.value.deleteTargets
        if (targets.isEmpty()) return
        val useShell = useShellForCurrentDir()
        val deletedSet = targets.map { it.path }.toSet()
        runFileOp(
            defaultError = "Delete failed.",
            beforeStart = { it.copy(deleteTargets = emptyList()) },
            action = { FileManagerEngine.deleteEntries(targets.map { it.path }, useShell, hasShell = cur.privilege.hasShell) },
            onSuccess = { st, count ->
                val nextClip = st.clipboard?.let { clip ->
                    val rem = clip.sourcePaths.filterNot { it in deletedSet }
                    if (rem.isEmpty()) null else clip.copy(sourcePaths = rem)
                }
                st.copy(selectedPaths = emptySet(), clipboard = nextClip) to "Deleted $count item(s)."
            },
        )
    }

    fun openPropertiesDialog(entry: FileEntry) {
        _filesState.update {
            it.copy(
                propertiesTarget = FileProperties(entry = entry, backend = it.listing.backend),
                loadingProperties = true,
            )
        }
        viewModelScope.launch {
            val props = FileManagerEngine.readProperties(entry, hasShell = _state.value.privilege.hasShell)
            _filesState.update {
                if (it.propertiesTarget?.entry?.path == entry.path) {
                    it.copy(propertiesTarget = props, loadingProperties = false)
                } else {
                    it
                }
            }
        }
    }

    fun dismissPropertiesDialog() {
        _filesState.update { it.copy(propertiesTarget = null, loadingProperties = false) }
    }

    fun openChmodDialog(entry: FileEntry) {
        _filesState.update { it.copy(chmodTarget = entry) }
    }

    fun dismissChmodDialog() {
        _filesState.update { it.copy(chmodTarget = null) }
    }

    fun confirmChmod(octalMode: String) {
        val cur = _state.value
        val target = _filesState.value.chmodTarget ?: return
        val useShell = cur.privilege.hasShell
        runFileOp(
            defaultError = "chmod failed.",
            beforeStart = { it.copy(chmodTarget = null) },
            action = { FileManagerEngine.chmodEntry(target.path, octalMode, useShell) },
            onSuccess = { st, _ ->
                st to "Permissions for '${target.name}' updated to $octalMode."
            },
        )
    }

    fun openCompressDialog(entries: List<FileEntry>) {
        if (entries.isEmpty()) return
        _filesState.update { it.copy(compressTargets = entries) }
    }

    fun dismissCompressDialog() {
        _filesState.update { it.copy(compressTargets = emptyList()) }
    }

    fun confirmCompressToZip(archiveName: String) {
        val fm = _filesState.value
        val targets = fm.compressTargets
        if (targets.isEmpty()) return
        val destDir = fm.listing.path
        val useShell = useShellForCurrentDir()
        runFileOp(
            defaultError = "Compression failed.",
            beforeStart = { it.copy(compressTargets = emptyList()) },
            action = {
                FileManagerEngine.compressToZip(
                    context = getApplication(),
                    sourcePaths = targets.map { it.path },
                    destDir = destDir,
                    archiveName = archiveName.trim(),
                    useShell = useShell,
                )
            },
            onSuccess = { st, outPath ->
                st.copy(selectedPaths = emptySet()) to "Created archive '${outPath.substringAfterLast('/')}'."
            },
        )
    }

    fun openExtractDialog(entry: FileEntry) {
        _filesState.update { it.copy(extractTarget = entry) }
    }

    fun dismissExtractDialog() {
        _filesState.update { it.copy(extractTarget = null) }
    }

    fun confirmExtractZip(extractToSubfolder: Boolean) {
        val fm = _filesState.value
        val target = fm.extractTarget ?: return
        val parentDir = FileManagerEngine.parentPath(target.path)
        val destDir = if (extractToSubfolder) {
            val rawFolder = target.name.removeSuffix(".zip").removeSuffix(".ZIP")
            val folderName = rawFolder.takeIf { FileManagerEngine.isValidEntryName(it) } ?: "extracted"
            FileManagerEngine.childPath(parentDir, folderName)
        } else {
            parentDir
        }
        val useShell = fm.zipContext?.useShell ?: useShellForCurrentDir()
        runFileOp(
            defaultError = "Extraction failed.",
            beforeStart = { it.copy(extractTarget = null) },
            action = {
                FileManagerEngine.extractZip(
                    context = getApplication(),
                    zipPath = target.path,
                    destDir = destDir,
                    useShell = useShell,
                )
            },
            onSuccess = { st, count ->
                st to "Extracted $count entry(s) from '${target.name}'."
            },
        )
    }

    fun openTextEditor(entry: FileEntry) {
        val cur = _state.value
        val useShell = useShellForCurrentDir()
        val rev = editorLoadSeq.incrementAndGet()
        _filesState.update {
            it.copy(
                editor = TextEditorState(
                    path = entry.path,
                    fileName = entry.name,
                    loadVersion = rev,
                    loading = true,
                    loadFailed = false,
                    useShell = useShell,
                ),
            )
        }
        viewModelScope.launch {
            val res = FileManagerEngine.readTextFile(entry.path, useShell, hasShell = cur.privilege.hasShell)
            res.onSuccess { text ->
                _filesState.update { fm ->
                    val ed = fm.editor ?: return@update fm
                    if (ed.path != entry.path || ed.loadVersion != rev) return@update fm
                    fm.copy(
                        editor = ed.copy(
                            initialContent = text,
                            loading = false,
                            loadFailed = false,
                            error = "",
                        ),
                    )
                }
            }.onFailure { err ->
                _filesState.update { fm ->
                    val ed = fm.editor ?: return@update fm
                    if (ed.path != entry.path || ed.loadVersion != rev) return@update fm
                    fm.copy(
                        editor = ed.copy(
                            loading = false,
                            loadFailed = true,
                            error = err.message ?: "Could not open file.",
                        ),
                    )
                }
            }
        }
    }

    fun saveTextEditor(content: String) {
        val ed = _filesState.value.editor ?: return
        if (ed.readOnly || ed.loading || ed.loadFailed || ed.saving) return
        val hasShell = _state.value.privilege.hasShell
        _filesState.update { fm ->
            fm.copy(editor = ed.copy(saving = true, error = ""))
        }
        viewModelScope.launch {
            val res = FileManagerEngine.writeTextFile(
                context = getApplication(),
                path = ed.path,
                content = content,
                useShell = ed.useShell,
                hasShell = hasShell,
            )
            res.onSuccess {
                _filesState.update { fm ->
                    val curEd = fm.editor ?: return@update fm
                    if (curEd.path != ed.path || curEd.loadVersion != ed.loadVersion) return@update fm
                    fm.copy(
                        editor = curEd.copy(
                            initialContent = content,
                            saving = false,
                            error = "",
                        ),
                    )
                }
                _state.update {
                    it.copy(
                        localNotice = "Saved '${ed.fileName}'.",
                        localNoticeIsError = false,
                    )
                }
                refreshCurrentDirectory()
            }.onFailure { err ->
                _filesState.update { fm ->
                    val curEd = fm.editor ?: return@update fm
                    if (curEd.path != ed.path || curEd.loadVersion != ed.loadVersion) return@update fm
                    fm.copy(
                        editor = curEd.copy(
                            saving = false,
                            error = err.message ?: "Could not save file.",
                        ),
                    )
                }
            }
        }
    }

    fun closeTextEditor() {
        _filesState.update { it.copy(editor = null) }
    }

    fun openOrShareFile(entry: FileEntry, share: Boolean) {
        val cur = _state.value
        val useShell = useShellForCurrentDir() ||
            !FileManagerEngine.isUnderInternalStorage(entry.path) ||
            FileManagerEngine.isRestrictedInternalSubdir(entry.path)
        viewModelScope.launch {
            val res = FileManagerEngine.launchOpenOrShare(
                context = getApplication(),
                path = entry.path,
                share = share,
                useShell = useShell,
                hasShell = cur.privilege.hasShell,
            )
            res.onFailure { err ->
                _state.update {
                    it.copy(
                        localNotice = err.message ?: if (share) "Could not share file." else "No app available to open this file.",
                        localNoticeIsError = true,
                    )
                }
            }
        }
    }

    fun openAllFilesAccessSettings() {
        runCatching {
            getApplication<Application>().startActivity(FileManagerEngine.buildManageAllFilesIntent(getApplication()))
        }.onFailure { err ->
            _state.update {
                it.copy(
                    localNotice = err.message ?: "Could not open storage permission settings.",
                    localNoticeIsError = true,
                )
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "hone_prefs"
        private const val KEY_SETUP_DONE = "setup_completed"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_DARK_LEGACY = "dark_theme"
        private const val KEY_ASKED_NOTIF = "asked_notifications"
        private const val KEY_LAST_MODE = "last_mode"
        private const val KEY_LAST_TARGET = "last_target"
        private const val KEY_LAST_PKG = "last_pkg"
        private const val KEY_APP_CACHE_EXCLUDED = "app_cache_excluded"
        private const val KEY_APP_CACHE_INCLUDE_CODE = "app_cache_include_code"
        private const val KEY_UPDATE_CHANNEL = "update_channel"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_FM_SHOW_HIDDEN = "fm_show_hidden"
        private const val KEY_FM_SORT_BY = "fm_sort_by"
        private const val KEY_FM_SORT_ORDER = "fm_sort_order"
        private const val KEY_FM_BOOKMARKS = "fm_bookmarks"
        private const val KEY_FM_EDITOR_FONT_SP = "fm_editor_font_sp"

        fun isNotificationPermissionGranted(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}
