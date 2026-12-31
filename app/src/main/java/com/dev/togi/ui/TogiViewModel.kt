package com.dev.togi.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.dev.togi.service.DexoptForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val localNotice: String = "",
    val localNoticeIsError: Boolean = false,
    val runtime: DexoptRuntimeState = DexoptRuntimeState(),
)

class TogiViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var accessJob: Job? = null
    private var accessSeq: Long = 0L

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
        ),
    )
    val state: StateFlow<TogiUiState> = _state.asStateFlow()

    init {
        DexoptForegroundService.ensureChannels(application)
        viewModelScope.launch {
            DexoptForegroundService.runtimeState.collect { rt ->
                _state.update { it.copy(runtime = rt) }
            }
        }
        ShizukuBridge.setOnStateChangedListener {
            refreshAccess(forceRootProbe = false)
        }
        refreshAccess(forceRootProbe = true)
    }

    override fun onCleared() {
        ShizukuBridge.setOnStateChangedListener(null)
        super.onCleared()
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
        val seq = ++accessSeq
        accessJob?.cancel()
        accessJob = viewModelScope.launch {
            _state.update { it.copy(checkingAccess = true, localNotice = "") }
            val (priv, shz) = withContext(Dispatchers.IO) {
                ShellRunner.detectPrivilegeMode(forceRootProbe = forceRootProbe) to ShizukuBridge.status.value
            }
            if (seq != accessSeq) return@launch
            _state.update {
                it.copy(
                    privilege = priv,
                    shizukuStatus = shz,
                    checkingAccess = false,
                    notificationsAllowed = isNotificationPermissionGranted(getApplication()),
                )
            }
            if (priv.hasRoot) refreshCacheStats()
            if (priv.hasShell && _state.value.target == DexoptTarget.SINGLE_APP && _state.value.packages.isEmpty()) {
                loadUserPackages()
            }
        }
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
        viewModelScope.launch {
            _state.update { it.copy(loadingPackages = true, packagesError = "") }
            val result = DexoptEngine.listInstalledUserPackagesChecked()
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
        viewModelScope.launch {
            _state.update { it.copy(loadingCaches = true) }
            val stats = DexoptEngine.readSystemCacheStats()
            _state.update { it.copy(cacheStats = stats, loadingCaches = false) }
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
        _state.update { it.copy(showPostWipeRebootDialog = false, postWipeSummary = "") }
        viewModelScope.launch {
            DexoptEngine.rebootSystem().onFailure { err ->
                _state.update {
                    it.copy(
                        localNotice = err.message ?: "Reboot failed.",
                        localNoticeIsError = true,
                    )
                }
            }
        }
    }

    fun wipeSystemCachesConfirmed(dalvik: Boolean, resource: Boolean, packageCache: Boolean) {
        _state.update { it.copy(showCacheDialog = false, localNotice = "") }
        if (!dalvik && !resource && !packageCache) {
            _state.update { it.copy(localNotice = "Select at least one cache target.", localNoticeIsError = true) }
            return
        }
        if (!_state.value.privilege.hasRoot) {
            _state.update { it.copy(localNotice = "Root access is required to clear system caches.", localNoticeIsError = true) }
            return
        }
        val targetsLabel = listOfNotNull(
            if (dalvik) "Dalvik/ART" else null,
            if (resource) "Resource" else null,
            if (packageCache) "Package" else null,
        ).joinToString(", ")
        if (!DexoptForegroundService.beginMaintenance("Clean System Caches ($targetsLabel)")) return
        viewModelScope.launch {
            var rc = 1
            try {
                rc = DexoptEngine.wipeSystemCaches(
                    dalvik = dalvik,
                    resource = resource,
                    packageCache = packageCache,
                    activeProcessRef = DexoptForegroundService.activeProcessRef(),
                    isCancelled = DexoptForegroundService::isCancelled,
                ) { line ->
                    DexoptForegroundService.appendLine(line)
                }
            } finally {
                val cancelled = DexoptForegroundService.isCancelled() || rc == 130
                val title = when {
                    cancelled -> "Cache cleanup cancelled"
                    rc == 0 -> "System caches cleared"
                    else -> "Cache cleanup finished with warning"
                }
                val body = when {
                    cancelled -> "Cancelled by user."
                    rc == 0 -> "Cleared: $targetsLabel. Reboot to rebuild cleanly."
                    else -> "Exited with code $rc ($targetsLabel)."
                }
                DexoptForegroundService.finishMaintenance("$title: $body", isError = !cancelled && rc != 0)
                DexoptForegroundService.postCompletionNotification(getApplication(), title, body)
                if (!cancelled && rc == 0) {
                    _state.update {
                        it.copy(
                            showPostWipeRebootDialog = true,
                            postWipeSummary = "Cleared: $targetsLabel.",
                        )
                    }
                }
                refreshCacheStats()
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

        fun isNotificationPermissionGranted(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}
