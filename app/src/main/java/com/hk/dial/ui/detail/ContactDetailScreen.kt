package com.hk.dial.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.hk.dial.data.calllog.CallLogEntry
import com.hk.dial.data.blocking.BlockedNumberStore
import com.hk.dial.data.contacts.ContactTrashStore
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGold
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.ui.scale.PerfMode
import com.hk.dial.ui.keypad.placeCall
import com.hk.dial.util.avatarLetter
import com.hk.dial.util.phoneMatchKey
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.createProgressiveBackdropBlurRenderEffect
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Call metadata shown when the info page is opened from Recents. */
data class CallDetail(
    val label: String,
    val date: Long,
    val duration: Long,
    val count: Int,
    val entryIds: List<Long> = emptyList(),
    /** Country of the SIM that handled the call, used to match its number formats. */
    val countryIso: String = "",
)

data class ContactDetailArgs(
    val contactId: Long? = null,
    val number: String = "",
    val call: CallDetail? = null,
    val startEditing: Boolean = false,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactDetailScreen(args: ContactDetailArgs, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    val gpuMode = PerfMode.effective
    val directory by NumberDirectory.get(context).snapshot.collectAsState()
    val targetNumber = args.number
    // The call's SIM decides how its number is read; fall back to the device default.
    val countryIso = args.call?.countryIso?.takeIf { it.isNotBlank() } ?: directory.defaultCountryIso
    val contact = remember(args.contactId, targetNumber, directory, countryIso) {
        when {
            args.contactId != null -> directory.contacts.firstOrNull { it.id == args.contactId }
            targetNumber.isNotBlank() -> directory.contactFor(targetNumber, countryIso)
            else -> null
        }
    }
    val resolvedId = contact?.id ?: args.contactId
    val identity = directory.identityFor(targetNumber, countryIso, fallbackName = contact?.name)
    val displayName = identity.name ?: targetNumber.ifBlank { "Unknown" }
    // The tapped number stays primary; the contact's other numbers follow.
    val displayNumbers = remember(contact, targetNumber, countryIso) {
        (listOf(targetNumber) + contact?.numbers.orEmpty())
            .filter { it.isNotBlank() }
            .distinctBy { phoneMatchKey(it, countryIso) }
    }
    val displayPhotoUri = identity.photoUri
    val starred = contact?.starred ?: false
    var editing by remember(args) { mutableStateOf(args.startEditing) }
    var emails by remember { mutableStateOf<List<String>>(emptyList()) }
    var notes by remember { mutableStateOf("") }
    var source by remember { mutableStateOf<String?>(null) }
    var whatsApp by remember { mutableStateOf<String?>(null) }
    var callHistory by remember(args) { mutableStateOf<List<CallLogEntry>>(emptyList()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    val primaryNumber = displayNumbers.firstOrNull().orEmpty()
    var blocked by remember(primaryNumber) { mutableStateOf(false) }
    LaunchedEffect(primaryNumber) {
        blocked = primaryNumber.isNotBlank() && withContext(Dispatchers.IO) {
            BlockedNumberStore.isBlocked(context, primaryNumber)
        }
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    fun toggleFavourite() {
        val id = resolvedId ?: return
        val target = !starred
        scope.launch {
            withContext(Dispatchers.IO) { ContactWriter(context).setStarred(id, target) }
            com.hk.dial.data.contacts.ContactsRepository.get(context).requestRefresh()
        }
    }

    fun deleteContact() {
        val id = resolvedId ?: return
        scope.launch {
            // Keep the whole contact in Trash first; nothing is deleted if the backup fails.
            val trashId = withContext(Dispatchers.IO) { ContactTrashStore.trash(context, id) }
            if (trashId == null) {
                android.widget.Toast.makeText(context, "Could not back up contact; nothing was deleted", android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            val deleted = withContext(Dispatchers.IO) { ContactWriter(context).deleteContact(id) }
            if (deleted) {
                com.hk.dial.data.contacts.ContactsRepository.get(context).requestRefresh()
                onBack()
            } else {
                // The contact survived, so drop the copy to avoid a duplicate in Trash.
                withContext(Dispatchers.IO) { ContactTrashStore.deleteForever(context, trashId) }
                android.widget.Toast.makeText(context, "Could not delete contact", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Extended contact data (emails, notes, source, WhatsApp) and previous calls.
    LaunchedEffect(resolvedId, refreshKey, directory.contacts) {
        val id = resolvedId ?: return@LaunchedEffect
        val data = withContext(Dispatchers.IO) { ContactWriter(context).readEditData(id) }
        if (data != null) {
            emails = data.emails
            notes = data.notes
            source = data.source
            whatsApp = data.whatsApp
        }
    }

    // Only the Recents call-details page shows call history: the five most
    // recent calls across every number of the contact, including the tapped
    // call. The limit is applied while reading the call log on IO, before any
    // rows are composed on the main thread.
    LaunchedEffect(args.call, displayNumbers, countryIso, directory.entries) {
        val tapped = args.call
        if (tapped == null || displayNumbers.isEmpty()) {
            callHistory = emptyList()
            return@LaunchedEffect
        }
        callHistory = withContext(Dispatchers.IO) {
            NumberDirectory.get(context).recentHistoryFor(
                numbers = displayNumbers,
                countryIso = countryIso,
                // The tapped call occupies one of the five rows.
                limit = 4,
                excludeIds = tapped.entryIds.toSet(),
            )
        }
    }

    fun copyNumber(number: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText("Phone number", number))
        android.widget.Toast.makeText(context, "Number copied", android.widget.Toast.LENGTH_SHORT).show()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val heroHeight = (maxHeight * 0.6f).coerceAtLeast(280.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ContactHero(
                    name = displayName,
                    number = primaryNumber,
                    photoUri = displayPhotoUri,
                    height = heroHeight,
                    starred = starred,
                    onToggleFavourite = if (resolvedId != null) ({ toggleFavourite() }) else null,
                    onDelete = if (resolvedId != null) ({ showDeleteConfirm = true }) else null,
                    onBack = onBack,
                )

                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        DetailAction("Call", "phone.fill") { placeCall(context, primaryNumber) }
                        DetailAction("Message", "message.fill") { messageNumber(context, primaryNumber) }
                        DetailAction("Share", "square.and.arrow.up") { shareVCard(context, displayName, displayNumbers) }
                        if (resolvedId != null) {
                            DetailAction("Edit", "pencil") { editing = true }
                        } else {
                            DetailAction("Add to contacts", "person.crop.circle.badge.plus") { editing = true }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    if (args.call != null || callHistory.isNotEmpty()) {
                        GlasmioGroupedList {
                            args.call?.let { call ->
                                GlasmioListRow(
                                    title = call.label,
                                    subtitle = formatCallTimestamp(call.date),
                                    systemName = "phone",
                                    titleColor = if (call.label.startsWith("Missed")) DialCoral else Color.Unspecified,
                                    showTopSeparator = false,
                                )
                                if (call.duration > 0) {
                                    GlasmioListRow(
                                        title = "Duration",
                                        detail = formatCallDuration(call.duration),
                                        systemName = "clock",
                                    )
                                }
                                if (call.count > 1) {
                                    GlasmioListRow(
                                        title = "History",
                                        detail = "${call.count} calls",
                                        systemName = "clock.arrow.circlepath",
                                    )
                                }
                            }
                            callHistory.forEachIndexed { index, entry ->
                                val entryNumber = entry.number.takeIf {
                                    phoneMatchKey(it, countryIso) != phoneMatchKey(primaryNumber, countryIso)
                                }
                                GlasmioListRow(
                                    title = when {
                                        entry.isMissed -> "Missed call"
                                        entry.isOutgoing -> "Outgoing call"
                                        else -> "Incoming call"
                                    },
                                    subtitle = buildString {
                                        append(formatCallTimestamp(entry.date))
                                        if (entry.duration > 0) append(" · ${formatCallDuration(entry.duration)}")
                                        if (!entryNumber.isNullOrBlank()) append(" · $entryNumber")
                                    },
                                    systemName = if (entry.isOutgoing) "arrow.up.right" else "arrow.down.left",
                                    titleColor = if (entry.isMissed) DialCoral else Color.Unspecified,
                                    showTopSeparator = args.call != null || index > 0,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    GlasmioGroupedList {
                        displayNumbers.forEachIndexed { index, number ->
                            GlasmioListRow(
                                title = number,
                                systemName = "phone",
                                showTopSeparator = index > 0,
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        NumberAction("phone.fill", "Call $number") { placeCall(context, number) }
                                        NumberAction("message.fill", "Message $number") { messageNumber(context, number) }
                                    }
                                },
                                modifier = Modifier.combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {},
                                    onLongClick = { copyNumber(number) },
                                ),
                            )
                        }
                    }

                    if (primaryNumber.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = if (blocked) "Unblock number" else "Block number",
                                subtitle = primaryNumber,
                                systemName = if (blocked) "hand.raised.slash" else "hand.raised",
                                titleColor = if (blocked) Color.Unspecified else DialCoral,
                                showTopSeparator = false,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            if (blocked) BlockedNumberStore.unblock(context, primaryNumber)
                                            else BlockedNumberStore.block(context, primaryNumber)
                                        }
                                        blocked = !blocked
                                    }
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    if (emails.isNotEmpty()) {
                        GlasmioGroupedList {
                            emails.forEachIndexed { index, email ->
                                GlasmioListRow(
                                    title = email,
                                    systemName = "envelope",
                                    showTopSeparator = index > 0,
                                    onClick = { openEmail(context, email) },
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    whatsApp?.let { wa ->
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = "WhatsApp",
                                subtitle = wa,
                                systemName = "message.fill",
                                showTopSeparator = false,
                                onClick = { openWhatsApp(context, wa) },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    source?.let { src ->
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = "Source",
                                detail = src,
                                systemName = "square.stack.3d.up",
                                showTopSeparator = false,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Notes",
                            subtitle = notes.ifBlank { "No notes" },
                            systemName = "note.text",
                            showTopSeparator = false,
                            onClick = if (resolvedId != null) ({ editing = true }) else null,
                        )
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }

        AnimatedVisibility(
            visible = editing,
            enter = when {
                gpuMode.minimalAnimations -> fadeIn(tween(0))
                gpuMode.shortTransitions -> fadeIn(tween(120))
                else -> slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(tween(140))
            },
            exit = when {
                gpuMode.minimalAnimations -> fadeOut(tween(0))
                gpuMode.shortTransitions -> fadeOut(tween(90))
                else -> slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(tween(120))
            },
        ) {
            if (editing) {
                ContactEditScreen(
                    contactId = resolvedId,
                    initialName = if (resolvedId == null) "" else displayName,
                    initialNumbers = displayNumbers,
                    initialPhotoUri = displayPhotoUri,
                    onClose = { editing = false },
                    onSaved = { _, _, _ ->
                        editing = false
                        refreshKey++
                        com.hk.dial.data.contacts.ContactsRepository.get(context).requestRefresh()
                    },
                )
            }
        }

        GlasmioAlertDialog(
            visible = showDeleteConfirm,
            title = "Delete contact?",
            onDismissRequest = { showDeleteConfirm = false },
            buttons = listOf(
                GlasmioAlertButtonSpec("Cancel", { showDeleteConfirm = false }, GlasmioAlertButtonRole.Cancel),
                GlasmioAlertButtonSpec("Delete", { showDeleteConfirm = false; deleteContact() }, GlasmioAlertButtonRole.Destructive),
            ),
        )
    }
}

@Composable
private fun ContactHero(
    name: String,
    number: String,
    photoUri: String?,
    height: Dp,
    starred: Boolean,
    onToggleFavourite: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val photo = rememberContactPhoto(photoUri, targetPx = 900)
    // Only a real, reasonably large photo gets the full header. Small synced
    // thumbnails fall back to the neutral circle so they are not stretched.
    val hasLargePhoto = photo != null && photo.width >= 512
    var layerSize by remember { mutableStateOf(IntSize.Zero) }

    if (hasLargePhoto) {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { layerSize = it }
                    .graphicsLayer {
                        if (layerSize.width > 0 && layerSize.height > 0) {
                            renderEffect = createProgressiveBackdropBlurRenderEffect(
                                size = Size(layerSize.width.toFloat(), layerSize.height.toFloat()),
                                maxRadius = 18.dp.toPx(),
                                startYFraction = 0.72f,
                                endYFraction = 1f,
                                startIntensity = 0f,
                                endIntensity = 1f,
                            )
                        }
                    },
            )

            // Progressive fade into the black page for legibility over the image.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.2f),
                        0.45f to Color.Transparent,
                        0.8f to Color.Black.copy(alpha = 0.5f),
                        1f to Color.Black,
                    )
                )
            )

            ContactTopBar(starred, onToggleFavourite, onDelete, onBack)

            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 18.dp)) {
                DialText(
                    text = name.ifBlank { number },
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (number.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DialText(number, style = IosTypography.subheadline, color = colors.secondaryContent)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().background(Color.Black)) {
            ContactTopBar(starred, onToggleFavourite, onDelete, onBack)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) {
                        Image(
                            bitmap = photo,
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        DialText(
                            text = avatarLetter(name, number),
                            style = IosTypography.largeTitle,
                            color = colors.secondaryContent,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                DialText(
                    text = name.ifBlank { number },
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (number.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DialText(number, style = IosTypography.subheadline, color = colors.secondaryContent)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ContactTopBar(
    starred: Boolean,
    onToggleFavourite: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onBack) {
            SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
        }
        Spacer(Modifier.weight(1f))
        if (onToggleFavourite != null) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onToggleFavourite) {
                SfIcon(
                    if (starred) "star.fill" else "star",
                    contentDescription = if (starred) "Remove from favourites" else "Add to favourites",
                    size = 18.dp,
                    tint = if (starred) DialGold else colors.content,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        if (onDelete != null) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onDelete) {
                SfIcon("trash", contentDescription = "Delete contact", size = 18.dp, tint = DialCoral)
            }
        }
    }
}

@Composable
private fun DetailAction(label: String, icon: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassSurface(modifier = Modifier.size(56.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClick) {
            SfIcon(icon, contentDescription = label, size = 22.dp, tint = DialGreen)
        }
        Spacer(Modifier.height(6.dp))
        DialText(label, style = IosTypography.caption2, color = DialGreen)
    }
}

@Composable
private fun NumberAction(icon: String, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(icon, contentDescription = contentDescription, size = 17.dp, tint = DialGreen)
    }
}

private fun messageNumber(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun addToContacts(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(ContactsContract.Intents.Insert.ACTION)
        .setType(ContactsContract.RawContacts.CONTENT_TYPE)
        .putExtra(ContactsContract.Intents.Insert.PHONE, number)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** Shares a real .vcf attachment through the app's FileProvider (plus text fallback). */
private fun shareVCard(context: Context, name: String, numbers: List<String>) {
    if (numbers.isEmpty()) return
    val vcard = buildString {
        appendLine("BEGIN:VCARD")
        appendLine("VERSION:3.0")
        appendLine("N:${name.replace(";", "")};;;;")
        appendLine("FN:$name")
        numbers.forEach { appendLine("TEL;TYPE=CELL:$it") }
        append("END:VCARD")
    }
    val safeName = name.ifBlank { "contact" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val file = runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, "$safeName.vcf").apply { writeText(vcard) }
    }.getOrNull()
    val uri = file?.let {
        runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }.getOrNull()
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_TEXT, vcard)
        putExtra(Intent.EXTRA_SUBJECT, name)
        if (uri != null) {
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, "Share contact").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun openEmail(context: Context, address: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(address)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openWhatsApp(context: Context, number: String) {
    val digits = number.filter { it.isDigit() || it == '+' }.trimStart('+')
    if (digits.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun formatCallTimestamp(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val pattern = when {
        time.toLocalDate() == today -> "h:mm a"
        time.year == today.year -> "d MMM, h:mm a"
        else -> "d MMM yyyy, h:mm a"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(time)
}

private fun formatCallDuration(seconds: Long): String {
    if (seconds <= 0) return "0 s"
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return buildString {
        if (hours > 0) append("${hours} h ")
        if (minutes > 0 || hours > 0) append("${minutes} min ")
        append("${secs} s")
    }.trim()
}
