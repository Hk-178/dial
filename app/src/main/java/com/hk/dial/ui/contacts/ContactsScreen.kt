package com.hk.dial.ui.contacts

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                controlHeight = 54.dp,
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clickable {
                                val number = contact.numbers.firstOrNull().orEmpty()
                                if (number.isNotBlank()) {
                                    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                }
                            }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
