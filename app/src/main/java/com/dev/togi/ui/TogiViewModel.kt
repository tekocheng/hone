package com.dev.togi.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dev.togi.data.dexopt.DalvikCacheStats
import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptRuntimeState
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.shell.PrivilegeMode
import com.dev.togi.data.shell.ShellRunner
import com.dev.togi.data.shell.ShizukuBridge
import com.dev.togi.data.shell.ShizukuStatus
import com.dev.togi.service.DexoptForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TogiUiState(
    val privilege: PrivilegeMode = PrivilegeMode.NONE,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val checkingAccess: Boolean = true,
    val darkTheme: Boolean? = null,
    val mode: DexoptMode = DexoptMode.SPEED_PROFILE,
    val target: DexoptTarget = DexoptTarget.USER_APPS,
    val selectedPackage: String = "",
    val packageQuery: String = "",
    val packages: List<String> = emptyList(),
    val loadingPackages: Boolean = false,
    val packagesError: String = "",
    val dalvikStats: DalvikCacheStats = DalvikCacheStats(),
    val loadingDalvik: Boolean = false,
    val showDalvikConfirm: Boolean = false,
    val localError: String = "",
    val runtime: DexoptRuntimeState = DexoptRuntimeState(),
)

class TogiViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        TogiUiState(
            darkTheme = if (prefs.contains(KEY_DARK_THEME)) prefs.getBoolean(KEY_DARK_THEME, true) else null,
        ),
    )
    val state: StateFlow<TogiUiState> = _state.asStateFlow()

    init {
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

    fun toggleTheme(currentlyDark: Boolean) {
        val next = !currentlyDark
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
        _state.update { it.copy(darkTheme = next) }
    }

    fun refreshAccess(forceRootProbe: Boolean = true) {
        viewModelScope.launch {
            _state.update { it.copy(checkingAccess = true, localError = "") }
            val (priv, shz) = withContext(Dispatchers.IO) {
                ShellRunner.detectPrivilegeMode(forceRootProbe = forceRootProbe) to ShizukuBridge.status.value
            }
            _state.update { it.copy(privilege = priv, shizukuStatus = shz, checkingAccess = false) }
            if (priv.hasRoot) refreshDalvikStats()
            if (priv.hasShell && _state.value.target == DexoptTarget.SINGLE_APP && _state.value.packages.isEmpty()) {
                loadUserPackages()
            }
        }
    }

    fun requestShizukuPermission() {
        val requested = ShizukuBridge.requestPermission()
        if (!requested) {
            _state.update { it.copy(localError = "Open Shizuku and start the service first.") }
        }
    }

    fun selectMode(mode: DexoptMode) {
        _state.update { it.copy(mode = mode, localError = "") }
    }

    fun selectTarget(target: DexoptTarget) {
        _state.update { it.copy(target = target, localError = "") }
        if (target == DexoptTarget.SINGLE_APP && _state.value.privilege.hasShell && _state.value.packages.isEmpty()) {
            loadUserPackages()
        }
    }

    fun updatePackageQuery(query: String) {
        _state.update { it.copy(packageQuery = query) }
    }

    fun selectPackage(pkg: String) {
        _state.update { it.copy(selectedPackage = pkg, localError = "") }
    }

    fun loadUserPackages() {
        if (!_state.value.privilege.hasShell || _state.value.loadingPackages) return
        viewModelScope.launch {
            _state.update { it.copy(loadingPackages = true, packagesError = "") }
            val pkgs = DexoptEngine.listInstalledUserPackages()
            _state.update { st ->
                val kept = st.selectedPackage.takeIf { it in pkgs } ?: pkgs.firstOrNull().orEmpty()
                st.copy(
                    packages = pkgs,
                    selectedPackage = kept,
                    loadingPackages = false,
                    packagesError = if (pkgs.isEmpty()) "No user packages returned by package manager." else "",
                )
            }
        }
    }

    fun refreshDalvikStats() {
        if (_state.value.loadingDalvik) return
        viewModelScope.launch {
            _state.update { it.copy(loadingDalvik = true) }
            val stats = DexoptEngine.readDalvikCacheStats()
            _state.update { it.copy(dalvikStats = stats, loadingDalvik = false) }
        }
    }

    fun startDexopt() {
        val cur = _state.value
        if (cur.runtime.isRunning) return
        if (!cur.privilege.hasShell) {
            _state.update { it.copy(localError = "Root or Shizuku is required to run ART Dexopt.") }
            return
        }
        if (cur.mode != DexoptMode.BG_JOB && cur.target == DexoptTarget.SINGLE_APP && cur.selectedPackage.isBlank()) {
            _state.update { it.copy(localError = "Select a target app first.") }
            return
        }
        _state.update { it.copy(localError = "") }
        val started = DexoptForegroundService.startDexopt(
            context = getApplication(),
            mode = cur.mode,
            target = cur.target,
            packageName = cur.selectedPackage,
        )
        if (started.isFailure) {
            _state.update {
                it.copy(localError = "Failed to start Dexopt service: ${started.exceptionOrNull()?.message ?: "unknown error"}")
            }
        }
    }

    fun cancelActiveTask() {
        DexoptForegroundService.cancelDexopt(getApplication())
    }

    fun setShowDalvikConfirm(show: Boolean) {
        _state.update { it.copy(showDalvikConfirm = show) }
    }

    fun wipeDalvikCacheConfirmed() {
        _state.update { it.copy(showDalvikConfirm = false, localError = "") }
        if (!_state.value.privilege.hasRoot) {
            _state.update { it.copy(localError = "Root access is required to clear /data/dalvik-cache.") }
            return
        }
        if (!DexoptForegroundService.beginMaintenance("Clear Dalvik Cache")) return
        viewModelScope.launch {
            var rc = 1
            try {
                rc = DexoptEngine.wipeDalvikCache(DexoptForegroundService.activeProcessRef()) { line ->
                    DexoptForegroundService.appendLine(line)
                }
            } finally {
                val msg = if (rc == 0) {
                    "Dalvik cache cleared. Reboot to rebuild cleanly."
                } else {
                    "Dalvik cache wipe exited with code $rc."
                }
                DexoptForegroundService.finishMaintenance(msg, isError = rc != 0)
                refreshDalvikStats()
            }
        }
    }

    fun clearLog() {
        DexoptForegroundService.clearLog()
        _state.update { it.copy(localError = "") }
    }

    private companion object {
        const val PREFS_NAME = "togi_prefs"
        const val KEY_DARK_THEME = "dark_theme"
    }
}
