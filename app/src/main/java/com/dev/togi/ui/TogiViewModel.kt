package com.dev.togi.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dev.togi.data.dexopt.AppCacheConfirmMode
import com.dev.togi.data.dexopt.AppCacheEngine
import com.dev.togi.data.dexopt.AppCacheScanResult
import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptRuntimeState
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.dexopt.SystemCacheStats
import com.dev.togi.data.dexopt.ThemePreference
import com.dev.togi.data.shell.PrivilegeMode
import com.dev.togi.data.shell.ShellRunner
import com.dev.togi.data.shell.ShizukuBridge
import com.dev.togi.data.shell.ShizukuStatus
import com.dev.togi.data.updater.AppUpdater
import com.dev.togi.data.updater.AvailableUpdate
import com.dev.togi.data.updater.UpdateChannel
import com.dev.togi.service.DexoptForegroundService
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

data class TogiUiState(
    val setupCompleted: Boolean = false,
    val wizardStep: Int = 0,
    val privilege: PrivilegeMode = PrivilegeMode.NONE,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val checkingAccess: Boolean = true,
    val notificationsAllowed: Boolean = true,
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
    val showCacheDialog: Boolean = false,
    val showPostWipeRebootDialog: Boolean = false,
    val postWipeSummary: String = "",
    val isRebooting: Boolean = false,
    val appCacheScan: AppCacheScanResult = AppCacheScanResult(),
    val scanningAppCaches: Boolean = false,
    val excludedCachePackages: Set<String> = emptySet(),
    val selectedCachePackages: Set<String> = emptySet(),
    val includeCodeCache: Boolean = false,
    val appCacheQuery: String = "",
    val showAppCacheDialog: Boolean = false,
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

class TogiViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val accessJobRef = AtomicReference<Job?>(null)
    private val accessSeq = AtomicLong(0L)
    private var lastHandledWipeSeq: Long = DexoptForegroundService.runtimeState.value.wipeSuccessSeq
    private var lastHandledAppCacheSeq: Long = DexoptForegroundService.runtimeState.value.appCacheCleanSeq
    private val updateCheckGen = AtomicLong(0L)
    private val updateDownloadGen = AtomicLong(0L)
    private val downloadCancelled = AtomicBoolean(false)
    private val activeCheckConnRef = AtomicReference<HttpURLConnection?>(null)
    private val activeUpdateConnRef = AtomicReference<HttpURLConnection?>(null)
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null

    private val _state = MutableStateFlow(
        TogiUiState(
            setupCompleted = prefs.getBoolean(KEY_SETUP_DONE, false),
            themePref = readThemePref(),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            notificationsAllowed = isNotificationPermissionGranted(application),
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
    val state: StateFlow<TogiUiState> = _state.asStateFlow()

    init {
        DexoptForegroundService.ensureChannels(application)
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdater.cleanupStaleUpdates(application, deleteVerifiedApk = false)
        }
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
                if (showReboot && _state.value.privilege.hasRoot) refreshCacheStats()
                if (appCacheDone && _state.value.privilege.hasShell) refreshAppCaches()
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
        AppUpdater.disconnectActive(activeCheckConnRef)
        updateCheckJob?.cancel()
        downloadCancelled.set(true)
        AppUpdater.disconnectActive(activeUpdateConnRef)
        updateDownloadJob?.cancel()
        super.onCleared()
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
                    cacheStats = if (priv.hasRoot) it.cacheStats else SystemCacheStats(),
                    appCacheScan = if (priv.hasShell && it.appCacheScan.rootScanned == priv.hasRoot) it.appCacheScan else AppCacheScanResult(),
                    selectedCachePackages = if (priv.hasShell && it.appCacheScan.rootScanned == priv.hasRoot) it.selectedCachePackages else emptySet(),
                    packages = if (priv.hasShell) it.packages else emptyList(),
                    packagesError = if (priv.hasShell) it.packagesError else "",
                )
            }
            if (priv.hasRoot) refreshCacheStats()
            if (priv.hasShell && _state.value.target == DexoptTarget.SINGLE_APP && _state.value.packages.isEmpty()) {
                loadUserPackages()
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

    fun setShowAppCacheDialog(show: Boolean) {
        _state.update { it.copy(showAppCacheDialog = show) }
        if (show && _state.value.privilege.hasShell && !_state.value.appCacheScan.loaded && !_state.value.scanningAppCaches) {
            refreshAppCaches()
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
        _state.update { it.copy(pendingAppCacheConfirm = null, showAppCacheDialog = false, localNotice = "") }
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
                localNotice = if (notificationsDeniedNotice) "Notifications are blocked; progress stays visible here inside Togi." else "",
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

    fun setShowCacheDialog(show: Boolean) {
        _state.update { it.copy(showCacheDialog = show) }
        if (show && _state.value.privilege.hasRoot && !_state.value.cacheStats.loaded) {
            refreshCacheStats()
        }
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

    fun wipeSystemCachesConfirmed(dalvik: Boolean, resource: Boolean, packageCache: Boolean) {
        _state.update { it.copy(showCacheDialog = false, localNotice = "") }
        if (_state.value.runtime.isRunning) return
        if (!dalvik && !resource && !packageCache) {
            _state.update { it.copy(localNotice = "Select at least one cache target.", localNoticeIsError = true) }
            return
        }
        if (!_state.value.privilege.hasRoot) {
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

    companion object {
        private const val PREFS_NAME = "togi_prefs"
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

        fun isNotificationPermissionGranted(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}
