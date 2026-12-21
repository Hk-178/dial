package com.hk.dial.ui.favourites

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioIconButton

@Composable
fun FavouritesScreen(
    onSelectionChanged: (com.hk.dial.ui.SelectionBarState) -> Unit = {},
    onOpenContact: (name: String, number: String, photoUri: String?) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        contacts = runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList()).filter { it.starred }
    }
    val colors = LocalGlassColors.current

    GlasmioPinnedListPage(
        title = "Favourites",
        bottomPadding = DockClearance,
        showScrollBar = false,
        listState = listState,
    ) {
        if (contacts.isEmpty()) {
            item("empty") {
                GlasmioContentUnavailableView(
                    GlasmioContentUnavailableConfiguration.empty(
                        text = "No favourites",
                        secondaryText = "Star contacts to see them here.",
                        systemName = "star",
                    )
                )
            }
        } else {
            items(contacts, key = { it.id }) { contact ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clickable {
                            val number = contact.numbers.firstOrNull().orEmpty()
                            if (number.isNotBlank()) {
                                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(intent) }
                            }
                        }
                        .padding(start = 16.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ContactAvatar(name = contact.name, number = contact.numbers.firstOrNull().orEmpty(), photoUri = contact.photoUri, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(contact.name, style = IosTypography.body, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(contact.numbers.firstOrNull().orEmpty(), style = IosTypography.subheadline, color = colors.secondaryContent, maxLines = 1)
                    }
                    GlasmioIconButton(onClick = { onOpenContact(contact.name, contact.numbers.firstOrNull().orEmpty(), contact.photoUri) }, size = 32.dp) {
                        SfIcon("info.circle", contentDescription = "Contact details", size = 20.dp, tint = colors.secondaryContent)
                    }
                }
            }
        }
    }
}
