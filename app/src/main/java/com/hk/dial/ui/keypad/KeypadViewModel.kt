package com.hk.dial.ui.keypad

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.util.phoneCountryIso
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class KeypadUiState(
    val number: String = "",
    val matches: List<T9Match> = emptyList(),
    val contactsReady: Boolean = false,
)

class KeypadViewModel(context: Context) {
    private val appContext = context.applicationContext
    private val directory = NumberDirectory.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var index: T9Index? = null
    private var searchJob: Job? = null
    private var observeJob: Job? = null

    var state by mutableStateOf(KeypadUiState())
        private set

    fun start() {
        if (observeJob != null) return
        observeJob = scope.launch {
            directory.snapshot.map { it.contacts }.distinctUntilChanged().collectLatest { contacts ->
                index = withContext(Dispatchers.Default) {
                    T9Index(contacts, phoneCountryIso(appContext))
                }
                state = state.copy(contactsReady = true, matches = withContext(Dispatchers.Default) { currentMatches(state.number) })
            }
        }
    }

    fun appendDigit(digit: String) {
        updateNumber(state.number + digit)
    }

    fun backspace() {
        if (state.number.isEmpty()) return
        updateNumber(state.number.dropLast(1))
    }

    fun clear() {
        updateNumber("")
    }

    fun setNumber(number: String) {
        updateNumber(number)
    }

    private fun updateNumber(number: String) {
        state = state.copy(number = number)
        searchJob?.cancel()
        searchJob = scope.launch {
            val matches = withContext(Dispatchers.Default) { currentMatches(number) }
            state = state.copy(matches = matches)
        }
    }

    private fun currentMatches(number: String): List<T9Match> {
        val idx = index ?: return emptyList()
        return idx.search(number)
    }

    fun dispose() {
        scope.cancel()
    }
}
