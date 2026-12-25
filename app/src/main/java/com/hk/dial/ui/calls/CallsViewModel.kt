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
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CallSection(val key: String, val label: String, val groups: List<CallGroup>)

data class CallsUiState(
    val loading: Boolean = true,
    val entries: List<CallLogEntry> = emptyList(),
    val groups: List<CallGroup> = emptyList(),
    val sections: List<CallSection> = emptyList(),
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

    var state by mutableStateOf(cachedState ?: seedState(repository))
        private set

    fun start() {
        if (observeJob != null) return
        observeJob = scope.launch {
            repository.entries.collectLatest { entries ->
                val groups = withContext(Dispatchers.Default) { groupCalls(entries) }
                val sections = withContext(Dispatchers.Default) {
                    buildCallSections(filterGroups(groups, state.missedOnly, state.query))
                }
                val next = state.copy(
                    loading = false,
                    entries = entries,
                    groups = groups,
                    sections = sections,
                    endReached = repository.endReached.value,
                )
                state = next
                cachedState = next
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
        setMissedOnly(!state.missedOnly)
    }

    fun setMissedOnly(value: Boolean) {
        updateFilters(missedOnly = value, query = state.query)
    }

    fun openSearch() {
        state = state.copy(searchOpen = true)
    }

    fun closeSearch() {
        updateFilters(missedOnly = state.missedOnly, query = "")
        state = state.copy(searchOpen = false)
    }

    fun setQuery(value: String) {
        updateFilters(missedOnly = state.missedOnly, query = value)
    }

    private fun updateFilters(missedOnly: Boolean, query: String) {
        val groups = state.groups
        scope.launch {
            val sections = withContext(Dispatchers.Default) {
                buildCallSections(filterGroups(groups, missedOnly, query))
            }
            val next = state.copy(missedOnly = missedOnly, query = query, sections = sections)
            state = next
            cachedState = next
        }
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

    fun visibleGroups(): List<CallGroup> = filterGroups(state.groups, state.missedOnly, state.query)

    fun clear() {
        scope.cancel()
    }

    companion object {
        @Volatile
        private var cachedState: CallsUiState? = null

        private fun seedState(repository: CallLogRepository): CallsUiState {
            val entries = repository.entries.value
            val groups = groupCalls(entries)
            return CallsUiState(
                loading = entries.isEmpty(),
                entries = entries,
                groups = groups,
                sections = buildCallSections(groups),
                endReached = repository.endReached.value,
            )
        }

        private fun filterGroups(groups: List<CallGroup>, missedOnly: Boolean, query: String): List<CallGroup> {
            val q = query.trim()
            return groups.asSequence()
                .filter { !missedOnly || it.isMissed }
                .filter { group ->
                    if (q.isBlank()) return@filter true
                    val nameMatch = group.name?.contains(q, ignoreCase = true) == true
                    val numberMatch = group.number.contains(q) ||
                        sameNumber(q, group.number, group.countryIso)
                    nameMatch || numberMatch
                }
                .toList()
        }

        private fun buildCallSections(groups: List<CallGroup>): List<CallSection> {
            if (groups.isEmpty()) return emptyList()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val thisYear = DateTimeFormatter.ofPattern("d MMM")
            val older = DateTimeFormatter.ofPattern("d MMM yyyy")
            val byDay = linkedMapOf<LocalDate, MutableList<CallGroup>>()
            groups.forEach { group ->
                val day = Instant.ofEpochMilli(group.date).atZone(zone).toLocalDate()
                byDay.getOrPut(day) { mutableListOf() } += group
            }
            return byDay.map { (day, dayGroups) ->
                val label = when (day) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> if (day.year == today.year) thisYear.format(day) else older.format(day)
                }
                CallSection(key = day.toString(), label = label, groups = dayGroups)
            }
        }
    }
}
