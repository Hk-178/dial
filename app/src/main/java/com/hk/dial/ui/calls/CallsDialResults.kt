package com.hk.dial.ui.calls

import com.hk.dial.ui.components.DialText as Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.ui.keypad.T9Match
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon

@Composable
internal fun DialResultsPage(
    number: String,
    matches: List<T9Match>,
    onPick: (T9Match) -> Unit,
    onInfo: (T9Match) -> Unit,
    onNoMatchAction: (String) -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val country = remember(context) { com.hk.dial.util.phoneCountryIso(context) }
    val formatted = remember(number, country) { com.hk.dial.util.formatPhoneNumber(number, country) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 72.dp, bottom = DockClearance + 16.dp),
    ) {
        item(key = "typedNumber") {
            Text(
                text = formatted,
                style = IosTypography.largeTitle.copy(fontSize = 40.sp, fontWeight = FontWeight.Light),
                color = colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                maxLines = 2,
            )
        }

        if (matches.isNotEmpty()) {
            items(matches, key = { it.contact.id.toString() + "|" + it.number }) { match ->
                DialMatchRow(match = match, onClick = { onPick(match) }, onInfo = { onInfo(match) })
            }
        } else {
            item(key = "video") {
                NoMatchActionRow(icon = "video", label = "Video", onClick = { onNoMatchAction("video") })
                Spacer(Modifier.height(10.dp))
            }
            item(key = "new") {
                NoMatchActionRow(icon = "person.badge.plus", label = "New contact", onClick = { onNoMatchAction("new") })
                Spacer(Modifier.height(10.dp))
            }
            item(key = "add") {
                NoMatchActionRow(icon = "person.crop.circle.badge.plus", label = "Add to existing contact", onClick = { onNoMatchAction("add") })
            }
        }
    }
}

@Composable
internal fun DialMatchRow(
    match: T9Match,
    onClick: () -> Unit,
    onInfo: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(name = match.contact.name, number = match.number, photoUri = match.contact.photoUri, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = match.contact.name,
                style = IosTypography.body,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = match.number,
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            maxLines = 1,
        )
        Box(modifier = Modifier.size(32.dp).clickable(onClick = onInfo), contentAlignment = Alignment.Center) {
            SfIcon("info.circle", contentDescription = "Contact details", size = 20.dp, tint = colors.secondaryContent)
        }
    }
}

@Composable
internal fun NoMatchActionRow(
    icon: String,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(colors.elevatedBackground, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(icon, contentDescription = null, size = 20.dp, tint = colors.content)
        Spacer(Modifier.width(14.dp))
        Text(label, style = IosTypography.body, color = colors.content, modifier = Modifier.weight(1f))
        SfIcon("chevron.right", contentDescription = null, size = 14.dp, tint = colors.secondaryContent)
    }
}
