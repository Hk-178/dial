package com.hk.dial.ui.calls

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hk.dial.data.calllog.CallGroup
import com.hk.dial.data.calllog.CallLogEntry
import com.hk.dial.data.calllog.CallLogRepository
import com.hk.dial.data.calllog.groupCalls
import com.hk.dial.util.normalizePhoneNumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private val repository = CallLogRepository(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null

    private val pageSize = 100
    private val cachedFirstPage = CallLogRepository.cachedFirstPage()

    // Seed from the last first page so switching back to Recents paints immediately;
    // the content observer then refreshes it in the background.
    var state by mutableStateOf(
        if (cachedFirstPage.isNullOrEmpty()) {
            CallsUiState()
        } else {
            CallsUiState(
                loading = false,
                entries = cachedFirstPage,
                groups = groupCalls(cachedFirstPage),
                endReached = cachedFirstPage.size < pageSize,
            )
        }
    )
        private set

    fun start() {
        if (observeJob != null) return
        observeJob = scope.launch {
            repository.observeChanges().collectLatest {
                refresh()
            }
        }
    }

    fun refresh() {
        scope.launch {
            state = state.copy(loading = state.entries.isEmpty())
            val loaded = runCatching { repository.query(limit = pageSize, offset = 0) }.getOrDefault(emptyList())
            state = state.copy(
                loading = false,
                entries = loaded,
                groups = groupCalls(loaded),
                endReached = loaded.size < pageSize,
            )
        }
    }

    fun loadMore() {
        val current = state
        if (current.loading || current.endReached || current.query.isNotBlank()) return
        scope.launch {
            val more = repository.query(limit = pageSize, offset = current.entries.size)
            if (more.isEmpty()) {
                state = state.copy(endReached = true)
            } else {
                val merged = current.entries + more
                state = state.copy(
                    entries = merged,
                    groups = groupCalls(merged),
                    endReached = more.size < pageSize,
                )
            }
        }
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
            refresh()
        }
    }

    fun visibleGroups(): List<CallGroup> {
        val q = state.query.trim()
        return state.groups.asSequence()
            .filter { !state.missedOnly || it.isMissed }
            .filter { group ->
                if (q.isBlank()) return@filter true
                val qNorm = normalizePhoneNumber(q)
                val nameMatch = group.name?.contains(q, ignoreCase = true) == true
                val numberMatch = group.number.contains(q) ||
                    (qNorm.isNotBlank() && group.number.filter { it.isDigit() || it == '+' }.contains(qNorm))
                nameMatch || numberMatch
            }
            .toList()
    }

    fun clear() {
        scope.cancel()
    }
}
