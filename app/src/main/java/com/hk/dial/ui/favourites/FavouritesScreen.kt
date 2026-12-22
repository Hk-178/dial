package com.hk.dial.ui.favourites

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.ui.SelectionBarState
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.contacts.ContactGroupedRow
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioSwipeActionsState
import io.github.neoruaa.glasmio.ui.rememberGlasmioSwipeActionsState
import kotlinx.coroutines.launch

@Composable
fun FavouritesScreen(
    onSelectionChanged: (SelectionBarState) -> Unit = {},
    clearSelectionTick: Int = 0,
    onOpenContact: (Contact) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val swipeState = rememberGlasmioSwipeActionsState()
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<Long>()) }

    var refreshKey by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(context) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { refreshKey++ }
        }
        runCatching {
            context.contentResolver.registerContentObserver(android.provider.ContactsContract.Contacts.CONTENT_URI, true, observer)
        }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }
    LaunchedEffect(refreshKey) {
        contacts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList()).filter { it.starred }
        }
        loaded = true
    }

    LaunchedEffect(clearSelectionTick) {
        if (clearSelectionTick > 0) {
            selectionMode = false
            selectedIds = emptySet()
            onSelectionChanged(SelectionBarState())
        }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
        onSelectionChanged(SelectionBarState())
    }

    LaunchedEffect(selectionMode, selectedIds, contacts) {
        onSelectionChanged(
            SelectionBarState(
                active = selectionMode,
                count = selectedIds.size,
                onDelete = {
                    val ids = selectedIds
                    scope.launch {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ids.forEach { id -> ContactWriter(context).setStarred(id, false) }
                        }
                        contacts = contacts.filter { it.id !in ids }
                        selectionMode = false
                        selectedIds = emptySet()
                        onSelectionChanged(SelectionBarState())
                    }
                },
            )
        )
    }

    GlasmioPinnedListPage(
        title = "Favourites",
        bottomPadding = DockClearance,
        showScrollBar = false,
        listState = listState,
        verticalArrangement = Arrangement.Top,
    ) {
        when {
            !loaded -> {}
            contacts.isEmpty() -> {
                item(key = "empty") {
                    GlasmioContentUnavailableView(
                        GlasmioContentUnavailableConfiguration.empty(
                            text = "No favourites",
                            secondaryText = "Star contacts to see them here.",
                            systemName = "star",
                        )
                    )
                }
            }
            else -> {
                item(key = "favourites") {
                    GlasmioGroupedList {
                        contacts.forEachIndexed { index, contact ->
                            ContactGroupedRow(
                                contact = contact,
                                showTopSeparator = index > 0,
                                selected = contact.id in selectedIds,
                                selectionMode = selectionMode,
                                swipeState = swipeState,
                                onOpen = { onOpenContact(contact) },
                                onCall = { callContact(context, contact) },
                                onToggle = {
                                    selectedIds = if (contact.id in selectedIds) selectedIds - contact.id else selectedIds + contact.id
                                    if (selectedIds.isEmpty()) selectionMode = false
                                },
                                onEnterSelection = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIds = setOf(contact.id)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun callContact(context: Context, contact: Contact) {
    val number = contact.numbers.firstOrNull().orEmpty()
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
