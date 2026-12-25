package com.hk.dial.ui.detail

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.ContactAccount
import com.hk.dial.data.contacts.ContactNameParts
import com.hk.dial.data.contacts.EditableNumber
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

@Composable
internal fun ContactEditForm(
    contactId: Long?,
    context: Context,
    nameParts: ContactNameParts,
    onNameParts: (ContactNameParts) -> Unit,
    nameExpanded: Boolean,
    onNameExpanded: (Boolean) -> Unit,
    contactAccounts: List<ContactAccount>,
    defaultAccount: ContactAccount,
    saveTo: ContactAccount?,
    onSaveTo: (ContactAccount?) -> Unit,
    saveToMenuExpanded: Boolean,
    onSaveToMenuExpanded: (Boolean) -> Unit,
    existingAccount: ContactAccount?,
    numbers: List<EditableNumber>,
    onNumbers: (List<EditableNumber>) -> Unit,
    emails: List<String>,
    onEmails: (List<String>) -> Unit,
    ringtone: String?,
    notes: String,
    onNotes: (String) -> Unit,
    preview: ImageBitmap?,
    syncWallpaperPhoto: Boolean,
    onSyncWallpaperPhoto: (Boolean) -> Unit,
    hasAnyWallpaper: Boolean,
    hasWallpaper: Boolean,
    pendingWallpaperPhoto: ByteArray?,
    onPickImage: () -> Unit,
    onPickWallpaper: () -> Unit,
    onRemovePhoto: () -> Unit,
    onShowSyncWarning: () -> Unit,
    onShowRemoveWallpaper: () -> Unit,
    onPickRingtone: () -> Unit,
) {
    val colors = LocalGlassColors.current
        Column(Modifier.verticalScroll(rememberScrollState())) {
            GlasmioGroupedList {
                // Same account picker as Settings, on every edit screen. A contact
                // keeps its account unless the user explicitly picks another one.
                val shownAccount = saveTo ?: existingAccount ?: defaultAccount
                GlasmioMenu(
                    expanded = saveToMenuExpanded,
                    onExpandedChange = onSaveToMenuExpanded,
                    itemCount = contactAccounts.size + if (contactId == null) 1 else 0,
                    reserveCheckmarkSpace = true,
                    menuWidth = 300.dp,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "Save to",
                            systemName = "person.crop.circle.badge.plus",
                            showTopSeparator = false,
                            showDisclosure = true,
                            onClick = open,
                            trailing = {
                                DialText(
                                    shownAccount.label,
                                    style = IosTypography.body,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 150.dp),
                                )
                            },
                        )
                    },
                ) { backdrop, close ->
                    if (contactId == null) {
                        GlasmioMenuItem(
                            title = "Default",
                            subtitle = defaultAccount.label,
                            onClick = {
                                onSaveTo(null)
                                close()
                            },
                            checked = saveTo == null,
                            backdrop = backdrop,
                        )
                    }
                    contactAccounts.forEach { account ->
                        GlasmioMenuItem(
                            title = account.label,
                            subtitle = if (account.isLocal) "Stored on this phone" else null,
                            onClick = {
                                onSaveTo(account)
                                close()
                            },
                            checked = account.key == shownAccount.key,
                            backdrop = backdrop,
                        )
                    }
                }
                GlasmioListRow(
                    title = "Contact photo",
                    subtitle = if (syncWallpaperPhoto) "Upper 60% of call wallpaper" else if (preview != null) "Tap to change" else "No photo",
                    showTopSeparator = true,
                    enabled = !syncWallpaperPhoto,
                    onClick = { if (!syncWallpaperPhoto) onPickImage() },
                    leading = {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.container),
                            contentAlignment = Alignment.Center,
                        ) {
                            val image = preview
                            if (image != null) {
                                Image(
                                    bitmap = image,
                                    contentDescription = null,
                                    modifier = Modifier.matchParentSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                SfIcon("person.fill", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
                            }
                        }
                    },
                )
                if (preview != null) {
                    GlasmioListRow(
                        title = "Remove photo",
                        subtitle = if (syncWallpaperPhoto) "Disabled while synced" else null,
                        systemName = "trash",
                        enabled = !syncWallpaperPhoto,
                        onClick = {
                            if (syncWallpaperPhoto) return@GlasmioListRow
                            onRemovePhoto()
                        },
                    )
                }
                GlasmioListRow(
                    title = "Wallpaper & profile photo",
                    subtitle = when {
                        !hasAnyWallpaper -> "Set a call wallpaper first"
                        syncWallpaperPhoto -> "Using upper 60% of wallpaper"
                        else -> "Use one image for both (upper 60% for profile)"
                    },
                    systemName = "link",
                    enabled = hasAnyWallpaper,
                    trailing = {
                        GlasmioSwitch(
                            checked = syncWallpaperPhoto,
                            enabled = hasAnyWallpaper,
                            onCheckedChange = { on ->
                                if (on) onShowSyncWarning() else onSyncWallpaperPhoto(false)
                            },
                        )
                    },
                )
                if (contactId != null || syncWallpaperPhoto) {
                    GlasmioListRow(
                        title = "Call wallpaper",
                        subtitle = if (hasWallpaper || pendingWallpaperPhoto != null) "Custom image" else "Uses contact photo",
                        systemName = "photo",
                        onClick = onPickWallpaper,
                    )
                    if (hasWallpaper || pendingWallpaperPhoto != null) {
                        GlasmioListRow(
                            title = "Remove call wallpaper",
                            systemName = "trash",
                            onClick = onShowRemoveWallpaper,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    titleContent = {
                        Column {
                            Row(
                                Modifier.fillMaxWidth().clickable { onNameExpanded(!nameExpanded) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DialText("Name", style = IosTypography.body, color = colors.secondaryContent, modifier = Modifier.width(72.dp))
                                DialText(
                                    nameParts.displayName.ifBlank { "Add name" },
                                    style = IosTypography.body,
                                    color = if (nameParts.displayName.isBlank()) colors.tertiaryContent else colors.content,
                                    modifier = Modifier.weight(1f),
                                )
                                SfIcon(if (nameExpanded) "chevron.up" else "chevron.down", contentDescription = null, size = 13.dp, tint = colors.secondaryContent)
                            }
                            AnimatedVisibility(
                                visible = nameExpanded,
                                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                                exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
                            ) {
                                Column {
                                    NameField("First", nameParts.first) { onNameParts(nameParts.copy(first = it)) }
                                    NameField("Middle", nameParts.middle) { onNameParts(nameParts.copy(middle = it)) }
                                    NameField("Last", nameParts.last) { onNameParts(nameParts.copy(last = it)) }
                                }
                            }
                        }
                    },
                    subtitleContent = {},
                    showTopSeparator = false,
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                numbers.forEachIndexed { index, entry ->
                    GlasmioListRow(
                        titleContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NumberTypeLabel(entry.type) { type ->
                                    onNumbers(numbers.mapIndexed { i, item -> if (i == index) item.copy(type = type) else item })
                                }
                                BasicTextField(
                                    value = entry.number,
                                    onValueChange = { updated ->
                                        onNumbers(numbers.mapIndexed { i, item -> if (i == index) item.copy(number = updated) else item })
                                    },
                                    singleLine = true,
                                    textStyle = IosTypography.body.copy(color = colors.content),
                                    cursorBrush = SolidColor(DialGreen),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        },
                        trailing = {
                            if (numbers.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { onNumbers(numbers.filterIndexed { i, _ -> i != index }) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon("minus.circle.fill", contentDescription = "Remove number", size = 18.dp, tint = DialCoral)
                                }
                            }
                        },
                        showTopSeparator = index > 0,
                    )
                }
                GlasmioListRow(
                    title = "Add number",
                    systemName = "plus.circle.fill",
                    showTopSeparator = numbers.isNotEmpty(),
                    onClick = { onNumbers(numbers + EditableNumber("")) },
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                emails.forEachIndexed { index, email ->
                    GlasmioListRow(
                        titleContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DialText("email", style = IosTypography.body, color = colors.secondaryContent, modifier = Modifier.width(72.dp))
                                BasicTextField(
                                    value = email,
                                    onValueChange = { updated ->
                                        onEmails(emails.mapIndexed { i, item -> if (i == index) updated else item })
                                    },
                                    singleLine = true,
                                    textStyle = IosTypography.body.copy(color = colors.content),
                                    cursorBrush = SolidColor(DialGreen),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable { onEmails(emails.filterIndexed { i, _ -> i != index }) },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("minus.circle.fill", contentDescription = "Remove email", size = 18.dp, tint = DialCoral)
                            }
                        },
                        showTopSeparator = index > 0,
                    )
                }
                GlasmioListRow(
                    title = "Add email",
                    systemName = "envelope",
                    showTopSeparator = emails.isNotEmpty(),
                    onClick = { onEmails(emails + "") },
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Ringtone",
                    detail = ringtoneLabel(context, ringtone),
                    systemName = "bell",
                    showTopSeparator = false,
onClick = onPickRingtone,
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    titleContent = {
                        Column {
                            DialText("Notes", style = IosTypography.body, color = colors.secondaryContent)
                            BasicTextField(
                                value = notes,
                                onValueChange = onNotes,
                                textStyle = IosTypography.body.copy(color = colors.content),
                                cursorBrush = SolidColor(DialGreen),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(top = 6.dp),
                            )
                        }
                    },
                    subtitleContent = {},
                    showTopSeparator = false,
                )
            }
            Spacer(Modifier.height(40.dp))
        }
}
