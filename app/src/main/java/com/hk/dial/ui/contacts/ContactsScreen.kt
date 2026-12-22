@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.contacts

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.util.normalizePhoneNumber
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioSearchBar
import io.github.neoruaa.glasmio.ui.GlasmioSwipeActionsState
import io.github.neoruaa.glasmio.ui.rememberGlasmioSwipeActionsState
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ContactsScreen(
    prefillQuery: String? = null,
    onPrefillConsumed: () -> Unit = {},
    onSelectionChanged: (com.hk.dial.ui.SelectionBarState) -> Unit = {},
    clearSelectionTick: Int = 0,
    onOpenContact: (Contact) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var active by rememberSaveable { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<Long>()) }
    // One swipe state for every section group so only one row can be open at a time.
    val swipeState = rememberGlasmioSwipeActionsState()

    LaunchedEffect(clearSelectionTick) {
        if (clearSelectionTick > 0) {
            selectionMode = false
            selectedIds = emptySet()
            onSelectionChanged(com.hk.dial.ui.SelectionBarState())
        }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
        onSelectionChanged(com.hk.dial.ui.SelectionBarState())
    }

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
            runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList())
        }
        loaded = true
    }
    LaunchedEffect(prefillQuery) {
        if (!prefillQuery.isNullOrBlank()) {
            query = TextFieldValue(prefillQuery, selection = androidx.compose.ui.text.TextRange(prefillQuery.length))
            active = true
            onPrefillConsumed()
        }
    }

    val q = query.text.trim()
    val filtered = remember(q, contacts, active) {
        if (!active || q.isEmpty()) contacts else contacts.filter { c ->
            c.name.contains(q, ignoreCase = true) || c.numbers.any { n ->
                n.contains(q) || normalizePhoneNumber(n).contains(normalizePhoneNumber(q))
            }
        }
    }

    // Sections are grouped off the main thread; the lazy list keeps stable keys and content types.
    var sections by remember { mutableStateOf<List<ContactSection>>(emptyList()) }
    LaunchedEffect(filtered) {
        sections = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            filtered.groupBy { c ->
                val ch = c.name.trim().firstOrNull()?.uppercaseChar()
                if (ch != null && ch.isLetter()) ch.toString() else "#"
            }.entries
                .sortedWith(compareBy<Map.Entry<String, List<Contact>>> { it.key == "#" }.thenBy { it.key })
                .map { ContactSection(it.key, it.value) }
        }
    }

    LaunchedEffect(selectionMode, selectedIds, contacts) {
        val selectedContacts = contacts.filter { it.id in selectedIds }
        val allFav = selectedContacts.isNotEmpty() && selectedContacts.all { it.starred }
        onSelectionChanged(
            com.hk.dial.ui.SelectionBarState(
                active = selectionMode,
                count = selectedIds.size,
                favouriteLabel = if (allFav) "Unfavourite" else "Favourite",
                favouriteIcon = if (allFav) "star.fill" else "star",
                onFavourite = {
                    val ids = selectedIds
                    val target = !allFav
                    scope.launch {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            ids.forEach { id -> ContactWriter(context).setStarred(id, target) }
                        }
                        contacts = contacts.map { if (it.id in ids) it.copy(starred = target) else it }
                    }
                },
                onShare = { shareContacts(context, contacts.filter { it.id in selectedIds }) },
                onDelete = {
                    val ids = selectedIds
                    contacts = contacts.filter { it.id !in ids }
                    selectionMode = false
                    selectedIds = emptySet()
                    onSelectionChanged(com.hk.dial.ui.SelectionBarState())
                },
            )
        )
    }

    fun callContact(contact: Contact) {
        val number = contact.numbers.firstOrNull().orEmpty()
        if (number.isBlank()) return
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun toggleContact(contact: Contact) {
        selectedIds = if (contact.id in selectedIds) selectedIds - contact.id else selectedIds + contact.id
        if (selectedIds.isEmpty()) {
            selectionMode = false
            onSelectionChanged(com.hk.dial.ui.SelectionBarState())
        }
    }

    GlasmioPinnedListPage(
        title = "Contacts",
        bottomPadding = DockClearance,
        showScrollBar = false,
        listState = listState,
        verticalArrangement = Arrangement.Top,
    ) {
        item(key = "search") {
            GlasmioSearchBar(
                query = query,
                onQueryChange = { query = it; active = true },
                active = active,
                onActiveChange = { active = it },
                onClose = { query = TextFieldValue(""); active = false },
                placeholder = "Search contacts",
                closeContentDescription = "Cancel",
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                controlHeight = 56.dp,
                searchIconSize = 20.dp,
            )
        }

        when {
            filtered.isEmpty() && q.isNotBlank() -> {
                item(key = "emptySearch") {
                    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SfIcon("magnifyingglass", contentDescription = null, size = 64.dp, tint = colors.secondaryContent.copy(alpha = 0.45f))
                            Spacer(Modifier.height(12.dp))
                            Text("No results", style = IosTypography.title3, color = colors.secondaryContent)
                        }
                    }
                }
            }
            loaded && contacts.isEmpty() -> {
                item(key = "emptyContacts") {
                    GlasmioContentUnavailableView(
                        GlasmioContentUnavailableConfiguration.empty(
                            text = "No contacts",
                            secondaryText = "Contacts you save will appear here.",
                            systemName = "person.badge.plus",
                        ),
                    )
                }
            }
            else -> {
                items(
                    items = sections,
                    key = { "section_${it.letter}" },
                    contentType = { "contactSection" },
                ) { section ->
                    ContactSectionBlock(
                        section = section,
                        selectionMode = selectionMode,
                        selectedIds = selectedIds,
                        swipeState = swipeState,
                        onOpen = { contact -> onOpenContact(contact) },
                        onCall = { contact -> callContact(contact) },
                        onToggle = { contact -> toggleContact(contact) },
                        onEnterSelection = { contact ->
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

private data class ContactSection(val letter: String, val contacts: List<Contact>)

@Composable
private fun ContactSectionBlock(
    section: ContactSection,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    swipeState: GlasmioSwipeActionsState,
    onOpen: (Contact) -> Unit,
    onCall: (Contact) -> Unit,
    onToggle: (Contact) -> Unit,
    onEnterSelection: (Contact) -> Unit,
) {
    val colors = LocalGlassColors.current
    Column {
        Text(
            text = section.letter,
            style = IosTypography.caption1,
            color = colors.secondaryContent,
            modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 6.dp),
        )
        GlasmioGroupedList {
            section.contacts.forEachIndexed { index, contact ->
                ContactGroupedRow(
                    contact = contact,
                    showTopSeparator = index > 0,
                    selected = contact.id in selectedIds,
                    selectionMode = selectionMode,
                    swipeState = swipeState,
                    onOpen = { onOpen(contact) },
                    onCall = { onCall(contact) },
                    onToggle = { onToggle(contact) },
                    onEnterSelection = { onEnterSelection(contact) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

private fun highlight(name: String, query: String) = buildAnnotatedString {
    append(name)
    val q = query.trim()
    if (q.isEmpty()) return@buildAnnotatedString
    val lower = name.lowercase(Locale.getDefault())
    val needle = q.lowercase(Locale.getDefault())
    var start = lower.indexOf(needle)
    while (start >= 0) {
        addStyle(SpanStyle(color = DialGreen, fontWeight = FontWeight.SemiBold), start, (start + needle.length).coerceAtMost(name.length))
        start = lower.indexOf(needle, start + needle.length)
    }
}

private fun shareContacts(context: android.content.Context, contacts: List<Contact>) {
    if (contacts.isEmpty()) return
    val text = contacts.joinToString("\n\n") { c ->
        buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            appendLine("FN:${c.name}")
            c.numbers.forEach { appendLine("TEL:$it") }
            append("END:VCARD")
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share contacts").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
