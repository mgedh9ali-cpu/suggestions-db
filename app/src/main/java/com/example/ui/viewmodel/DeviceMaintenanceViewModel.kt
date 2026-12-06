package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.maintenance.CleanupResult
import com.example.data.maintenance.DeviceMaintenance
import com.example.data.maintenance.DeviceReview
import com.example.data.maintenance.StorageSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MaintenanceState(
    val review: DeviceReview? = null,
    val storage: StorageSummary? = null,
    val cleanup: CleanupResult? = null,
    val progress: Pair<Int, Int>? = null,
    val cleaning: Boolean = false,
    val failed: Boolean = false
)

@HiltViewModel
class DeviceMaintenanceViewModel @Inject constructor(@ApplicationContext context: Context) : ViewModel() {
    private val tools = DeviceMaintenance(context)
    private val mutableState = MutableStateFlow(MaintenanceState())
    val state = mutableState.asStateFlow()
    private var operation: Job? = null

    init {
        runOperation {
            val storage = tools.inspectStorage()
            mutableState.update { it.copy(storage = storage) }
        }
    }

    fun scan() = runOperation {
        mutableState.update { it.copy(progress = 0 to 0) }
        val report = tools.inspectApps { done, total ->
            mutableState.update { it.copy(progress = done to total) }
        }
        mutableState.update { it.copy(review = report) }
    }

    fun clean() = runOperation {
        mutableState.update { it.copy(cleaning = true, cleanup = null) }
        val result = tools.cleanCache()
        mutableState.update { it.copy(cleanup = result) }
        val storage = tools.inspectStorage()
        mutableState.update { it.copy(storage = storage) }
    }

    private fun runOperation(block: suspend () -> Unit) {
        if (operation?.isActive == true) return
        operation = viewModelScope.launch {
            mutableState.update { it.copy(failed = false) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(failed = true) }
            } finally {
                mutableState.update { it.copy(progress = null, cleaning = false) }
            }
        }
    }
}
