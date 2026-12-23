package com.hk.dial.ui.calls

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hk.dial.data.calllog.CallGroup
import com.hk.dial.data.calllog.CallLogEntry
import com.hk.dial.data.calllog.CallLogRepository
import com.hk.dial.data.calllog.groupCalls
import com.hk.dial.util.sameNumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class CallsUiState(
    val loading: Boolean = true,
    val entries: List<CallLogEntry> = emptyList(),
    val groups: List<CallGroup> = emptyList(),
    val missedOnly: Boolean = false,
    val query: String = "",
    val searchOpen: Boolean = false,
    val selectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val endReached: Boolean = false,
)

class CallsViewModel(context: Context) {
    private val appContext = context.applicationContext
    private val repository = CallLogRepository.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null

    var state by mutableStateOf(
        CallsUiState(
            loading = repository.entries.value.isEmpty(),
            entries = repository.entries.value,
            groups = groupCalls(repository.entries.value),
            endReached = repository.endReached.value,
        )
    )
        private set

    fun start() {
        if (observeJob != null) return
        observeJob = scope.launch {
            repository.entries.collectLatest { entries ->
                state = state.copy(
                    loading = false,
                    entries = entries,
                    groups = groupCalls(entries),
                    endReached = repository.endReached.value,
                )
            }
        }
        scope.launch {
            repository.loading.collectLatest { loading ->
                state = state.copy(loading = loading && state.entries.isEmpty())
            }
        }
        scope.launch {
            repository.endReached.collectLatest { endReached ->
                state = state.copy(endReached = endReached)
            }
        }
        repository.requestRefresh()
    }

    fun refresh() {
        repository.requestRefresh()
    }

    fun loadMore() {
        val current = state
        if (current.loading || current.endReached || current.query.isNotBlank()) return
        scope.launch { repository.loadMore() }
    }

    fun toggleMissed() {
        state = state.copy(missedOnly = !state.missedOnly)
    }

    fun setMissedOnly(value: Boolean) {
        state = state.copy(missedOnly = value)
    }

    fun openSearch() {
        state = state.copy(searchOpen = true)
    }

    fun closeSearch() {
        state = state.copy(searchOpen = false, query = "")
    }

    fun setQuery(value: String) {
        state = state.copy(query = value)
    }

    fun enterSelection(group: CallGroup) {
        state = state.copy(selectionMode = true, selectedIds = setOf(group.key))
    }

    fun toggleSelection(group: CallGroup) {
        if (!state.selectionMode) return
        val next = state.selectedIds.toMutableSet().apply {
            if (!add(group.key)) remove(group.key)
        }
        state = state.copy(
            selectedIds = next,
            selectionMode = next.isNotEmpty(),
        )
    }

    fun clearSelection() {
        state = state.copy(selectionMode = false, selectedIds = emptySet())
    }

    fun deleteSelected() {
        val selected = state.selectedIds
        if (selected.isEmpty()) return
        val ids = state.groups.filter { it.key in selected }.flatMap { it.entryIds }
        scope.launch {
            repository.deleteByIds(ids)
            clearSelection()
        }
    }

    /** Deletes the whole call log, then clears any selection. */
    fun deleteAllHistory() {
        scope.launch {
            repository.deleteAll()
            clearSelection()
        }
    }

    fun visibleGroups(): List<CallGroup> {
        val q = state.query.trim()
        return state.groups.asSequence()
            .filter { !state.missedOnly || it.isMissed }
            .filter { group ->
                if (q.isBlank()) return@filter true
                val nameMatch = group.name?.contains(q, ignoreCase = true) == true
                val numberMatch = group.number.contains(q) ||
                    sameNumber(q, group.number, group.countryIso)
                nameMatch || numberMatch
            }
            .toList()
    }

    fun clear() {
        scope.cancel()
    }
}
