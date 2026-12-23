package com.hk.dial.ui.detail

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.ContactTrashStore
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.data.contacts.TrashEntry
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Recently deleted contacts: restore them or delete them for good. */
@Composable
fun TrashScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableStateOf(0) }
    var pendingDelete by remember { mutableStateOf<TrashEntry?>(null) }
    val entries by produceState<List<TrashEntry>>(emptyList(), reload) {
        value = withContext(Dispatchers.IO) { ContactTrashStore.entries(context) }
    }

    fun restore(entry: TrashEntry) {
        scope.launch {
            val newId = withContext(Dispatchers.IO) { ContactTrashStore.restore(context, entry.id) }
            if (newId != null) {
                ContactsRepository.get(context).requestRefresh()
                Toast.makeText(context, "Contact restored", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not restore contact", Toast.LENGTH_SHORT).show()
            }
            reload++
        }
    }

    fun deleteForever(entry: TrashEntry) {
        scope.launch {
            withContext(Dispatchers.IO) { ContactTrashStore.deleteForever(context, entry.id) }
            reload++
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                emphasis = GlassEmphasis.Regular,
                onClick = onClose,
            ) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(10.dp))
            DialText("Trash", style = IosTypography.headline, color = colors.content)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (entries.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SfIcon("trash", contentDescription = null, size = 34.dp, tint = colors.secondaryContent)
                        Spacer(Modifier.height(12.dp))
                        DialText("Trash is empty", style = IosTypography.headline, color = colors.content)
                        Spacer(Modifier.height(6.dp))
                        DialText(
                            "Deleted contacts stay here for 30 days.",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                        )
                    }
                }
            } else {
                GlasmioGroupedList {
                    entries.forEachIndexed { index, entry ->
                        TrashRow(
                            entry = entry,
                            showTopSeparator = index > 0,
                            onRestore = { restore(entry) },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
                DialText(
                    "Items are permanently deleted after 30 days.",
                    style = IosTypography.footnote,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        }
    }

    GlasmioAlertDialog(
        visible = pendingDelete != null,
        title = "Delete forever?",
        message = "This contact will be permanently deleted and cannot be restored.",
        onDismissRequest = { pendingDelete = null },
        buttons = listOf(
            GlasmioAlertButtonSpec("Cancel", { pendingDelete = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(
                "Delete",
                {
                    pendingDelete?.let { deleteForever(it) }
                    pendingDelete = null
                },
                GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )
}

@Composable
private fun TrashRow(
    entry: TrashEntry,
    showTopSeparator: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val photo by produceState<ImageBitmap?>(null, entry.photoFile?.path) {
        value = entry.photoFile?.let { file ->
            withContext(Dispatchers.IO) {
                runCatching {
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    GlasmioListRow(
        title = entry.name.ifBlank { entry.number.ifBlank { "Unknown contact" } },
        subtitle = buildString {
            if (entry.number.isNotBlank()) append(entry.number)
            if (entry.number.isNotBlank()) append(" · ")
            append("Deleted ")
            append(DateUtils.getRelativeTimeSpanString(entry.deletedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
        },
        showTopSeparator = showTopSeparator,
        leading = {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(colors.container),
                contentAlignment = Alignment.Center,
            ) {
                val image = photo
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    DialText(
                        avatarLetter(entry.name, entry.number),
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                    )
                }
            }
        },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                DialText(
                    "Restore",
                    style = IosTypography.body,
                    color = DialGreen,
                    modifier = Modifier.clickable(onClick = onRestore).padding(vertical = 6.dp),
                )
                SfIcon(
                    "trash",
                    contentDescription = "Delete forever",
                    size = 20.dp,
                    tint = DialCoral,
                    modifier = Modifier.clickable(onClick = onDelete).padding(6.dp),
                )
            }
        },
    )
}
