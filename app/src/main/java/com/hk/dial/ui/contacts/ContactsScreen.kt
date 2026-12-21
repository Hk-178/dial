package com.hk.dial.ui.contacts

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import java.util.Locale

@Composable
fun ContactsScreen(
    prefillQuery: String? = null,
    onPrefillConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        contacts = runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList())
    }
    LaunchedEffect(prefillQuery) {
        if (!prefillQuery.isNullOrBlank()) {
            query = prefillQuery
            searchActive = true
            onPrefillConsumed()
        }
    }

    val filtered = remember(query, contacts, searchActive) {
        val q = query.trim()
        val base = if (!searchActive || q.isEmpty()) contacts else contacts.filter { c ->
            c.name.contains(q, ignoreCase = true) || c.numbers.any { n ->
                n.contains(q) || normalizePhoneNumber(n).contains(normalizePhoneNumber(q))
            }
        }
        base
    }

    GlasmioPinnedListPage(
        title = "Contacts",
        bottomPadding = DockClearance,
        showScrollBar = false,
        listState = listState,
    ) {
        item(key = "search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clickable { searchActive = true }
                        .padding(horizontal = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SfIcon("magnifyingglass", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search contacts", style = IosTypography.body, color = colors.tertiaryContent)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it; searchActive = true },
                            singleLine = true,
                            textStyle = IosTypography.body.copy(color = colors.content),
                            cursorBrush = SolidColor(DialGreen),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Text("Cancel", color = colors.content, modifier = Modifier.clickable { query = ""; searchActive = false })
                    }
                }
            }
        }

        if (filtered.isEmpty() && query.isNotBlank()) {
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
            items(filtered, key = { it.id }) { contact ->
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
                    val name = contact.name
                    Text(
                        text = highlight(name, query),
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
