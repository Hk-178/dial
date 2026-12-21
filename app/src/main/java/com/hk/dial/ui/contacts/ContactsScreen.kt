package com.hk.dial.ui.contacts

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.util.normalizePhoneNumber
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioSearchBar
import java.util.Locale

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen(
    prefillQuery: String? = null,
    onPrefillConsumed: () -> Unit = {},
    onSelectionChanged: (com.hk.dial.ui.SelectionBarState) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var active by rememberSaveable { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    val listState = rememberLazyListState()
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<Long>()) }

    LaunchedEffect(Unit) {
        contacts = runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList())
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
                    contacts = contacts.map { if (it.id in ids) it.copy(starred = !allFav) else it }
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

    GlasmioPinnedListPage(
        title = "Contacts",
        bottomPadding = DockClearance,
        showScrollBar = false,
        listState = listState,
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

        if (filtered.isEmpty() && q.isNotBlank()) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SfIcon("magnifyingglass", contentDescription = null, size = 64.dp, tint = colors.secondaryContent.copy(alpha = 0.45f))
                        Spacer(Modifier.height(12.dp))
                        Text("No results", style = IosTypography.title3, color = colors.secondaryContent)
                    }
                }
            }
        } else {
            itemsIndexed(filtered, key = { _, c -> c.id }) { index, contact ->
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 }),
                ) {
                    val selected = contact.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (selected) selectedIds - contact.id else selectedIds + contact.id
                                        if (selectedIds.isEmpty()) { selectionMode = false; onSelectionChanged(com.hk.dial.ui.SelectionBarState()) }
                                    } else {
                                        val number = contact.numbers.firstOrNull().orEmpty()
                                        if (number.isNotBlank()) {
                                            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            runCatching { context.startActivity(intent) }
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIds = setOf(contact.id)
                                    }
                                },
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selectionMode) {
                            SelectionDot(selected = selected)
                            Spacer(Modifier.width(10.dp))
                        }
                        ContactAvatar(name = contact.name, number = contact.numbers.firstOrNull().orEmpty(), photoUri = contact.photoUri, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = highlight(contact.name, q),
                            style = IosTypography.body,
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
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

@Composable
private fun SelectionDot(selected: Boolean) {
    val colors = io.github.neoruaa.glasmio.core.LocalGlassColors.current
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(24.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (selected) com.hk.dial.theme.DialGreen else colors.container),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            SfIcon("checkmark", contentDescription = null, size = 12.dp, tint = androidx.compose.ui.graphics.Color.White)
        }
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
