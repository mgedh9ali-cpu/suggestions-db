package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.ExternalCommandGuard
import com.example.care.AppCacheInfo
import com.example.care.BatteryAdvisor
import com.example.care.BatteryCareReport
import com.example.care.BoostCandidate
import com.example.care.BoostResult
import com.example.care.CarePermissions
import com.example.care.JunkCategory
import com.example.care.MemoryBooster
import com.example.care.MemorySnapshot
import com.example.care.ScanReport
import com.example.care.SecurityScanner
import com.example.care.StorageCleaner
import com.example.care.StorageScanResult
import com.example.care.StorageSummary
import com.example.routines.AppRoutineHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One-off messages the screen shows once, such as how much space was freed. */
sealed interface CareMessage {
    data class Freed(val bytes: Long) : CareMessage
    data class DeleteIssues(val count: Int) : CareMessage
    object TokenRotated : CareMessage
    object Copied : CareMessage
}

data class CareUiState(
    val usageAccess: Boolean = false,
    val filesAccess: Boolean = false,
    // security
    val scanning: Boolean = false,
    val report: ScanReport? = null,
    val token: String = "",
    // cleaning
    val storage: StorageSummary? = null,
    val cleanScanning: Boolean = false,
    val cleanResult: StorageScanResult? = null,
    val selectedCategories: Set<JunkCategory> = emptySet(),
    val deleting: Boolean = false,
    val ownCacheBytes: Long = 0L,
    val appCaches: List<AppCacheInfo> = emptyList(),
    // memory
    val memory: MemorySnapshot? = null,
    val candidates: List<BoostCandidate> = emptyList(),
    val selectedPackages: Set<String> = emptySet(),
    val protectedByUser: Set<String> = emptySet(),
    val boosting: Boolean = false,
    val boostResult: BoostResult? = null,
    // battery
    val batteryLoading: Boolean = false,
    val battery: BatteryCareReport? = null,
    val message: CareMessage? = null
)

class CareViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val _state = MutableStateFlow(CareUiState())
    val state: StateFlow<CareUiState> = _state.asStateFlow()

    private var extraProtected: Set<String> = emptySet()

    private fun booster() = MemoryBooster(app) { extraProtected }
    private val cleaner by lazy { StorageCleaner(app) }

    init {
        refreshAccess()
        loadMemory()
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    /** Call when the screen resumes: the user may have just granted access in system settings. */
    fun refreshAccess() {
        _state.update {
            it.copy(
                usageAccess = CarePermissions.hasUsageAccess(app),
                filesAccess = CarePermissions.hasAllFilesAccess(app),
                token = ExternalCommandGuard.getOrCreateToken(app)
            )
        }
    }

    // ------------------------------------------------------------------ security

    fun runSecurityScan() {
        if (_state.value.scanning) return
        _state.update { it.copy(scanning = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) { SecurityScanner(app).scan() }
            _state.update { it.copy(scanning = false, report = report) }
        }
    }

    fun rotateToken() {
        val fresh = ExternalCommandGuard.rotateToken(app)
        _state.update { it.copy(token = fresh, message = CareMessage.TokenRotated) }
    }

    fun notifyCopied() = _state.update { it.copy(message = CareMessage.Copied) }

    // ------------------------------------------------------------------ cleaning

    fun refreshStorage() {
        viewModelScope.launch {
            val (summary, own, caches) = withContext(Dispatchers.IO) {
                Triple(cleaner.summary(), cleaner.ownCacheBytes(), cleaner.appCaches())
            }
            _state.update { it.copy(storage = summary, ownCacheBytes = own, appCaches = caches) }
        }
    }

    fun scanStorage() {
        if (_state.value.cleanScanning || !CarePermissions.hasAllFilesAccess(app)) return
        _state.update { it.copy(cleanScanning = true, cleanResult = null, selectedCategories = emptySet()) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { cleaner.scanSharedStorage() }
            _state.update {
                it.copy(
                    cleanScanning = false,
                    cleanResult = result,
                    // Only categories that actually have something are preselected, and none for
                    // duplicates: removing copies is the one choice the user should make on purpose.
                    selectedCategories = result.groups.values
                        .filter { g -> g.count > 0 && g.category != JunkCategory.DUPLICATES }
                        .map { g -> g.category }.toSet()
                )
            }
        }
    }

    fun toggleCategory(category: JunkCategory) {
        _state.update {
            val next = if (category in it.selectedCategories) it.selectedCategories - category
            else it.selectedCategories + category
            it.copy(selectedCategories = next)
        }
    }

    fun deleteSelected() {
        val current = _state.value
        val result = current.cleanResult ?: return
        if (current.deleting) return
        _state.update { it.copy(deleting = true) }
        viewModelScope.launch {
            var freed = 0L
            var problems = 0
            withContext(Dispatchers.IO) {
                for (category in current.selectedCategories) {
                    val items = result.group(category).items
                    if (items.isEmpty()) continue
                    val outcome = cleaner.deleteJunk(category, items)
                    freed += outcome.freedBytes
                    problems += outcome.failedPaths.size + outcome.refusedPaths.size
                }
            }
            _state.update {
                it.copy(
                    deleting = false,
                    message = if (problems > 0) CareMessage.DeleteIssues(problems) else CareMessage.Freed(freed)
                )
            }
            // Scan again so the list shows what is really left, not what used to be there.
            scanStorage()
            refreshStorage()
        }
    }

    fun clearOwnCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) { cleaner.clearOwnCache() }
            _state.update { it.copy(ownCacheBytes = 0L, message = CareMessage.Freed(freed)) }
        }
    }

    // ------------------------------------------------------------------ memory

    fun loadMemory() {
        viewModelScope.launch {
            val data = withContext(Dispatchers.Default) {
                extraProtected = runCatching { AppRoutineHost(app).protectedPackages() }.getOrDefault(emptySet())
                val b = booster()
                Triple(b.snapshot(), b.candidates(), b.whitelist())
            }
            _state.update {
                it.copy(
                    memory = data.first,
                    candidates = data.second,
                    selectedPackages = data.second.map { c -> c.packageName }.toSet(),
                    protectedByUser = data.third
                )
            }
        }
    }

    fun togglePackage(packageName: String) {
        _state.update {
            val next = if (packageName in it.selectedPackages) it.selectedPackages - packageName
            else it.selectedPackages + packageName
            it.copy(selectedPackages = next)
        }
    }

    fun selectAllPackages(all: Boolean) {
        _state.update { it.copy(selectedPackages = if (all) it.candidates.map { c -> c.packageName }.toSet() else emptySet()) }
    }

    fun setProtected(packageName: String, protect: Boolean) {
        booster().setWhitelisted(packageName, protect)
        _state.update {
            it.copy(
                protectedByUser = if (protect) it.protectedByUser + packageName else it.protectedByUser - packageName,
                candidates = if (protect) it.candidates.filterNot { c -> c.packageName == packageName } else it.candidates,
                selectedPackages = it.selectedPackages - packageName
            )
        }
        if (!protect) loadMemory()
    }

    fun boost() {
        val current = _state.value
        if (current.boosting || current.selectedPackages.isEmpty()) return
        _state.update { it.copy(boosting = true, boostResult = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { booster().boost(current.selectedPackages) }
            _state.update { it.copy(boosting = false, boostResult = result, memory = result.after) }
        }
    }

    // ------------------------------------------------------------------ battery

    fun loadBattery() {
        if (_state.value.batteryLoading) return
        _state.update { it.copy(batteryLoading = true) }
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) { BatteryAdvisor(app).analyze() }
            _state.update { it.copy(batteryLoading = false, battery = report) }
        }
    }
}
