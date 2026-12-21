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
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGold
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.util.avatarColorFor
import com.hk.dial.util.normalizePhoneNumber
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.createProgressiveBackdropBlurRenderEffect
import io.github.neoruaa.glasmio.icons.SfIcon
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
)

data class ContactDetailArgs(
    val name: String,
    val number: String,
    val photoUri: String? = null,
    /** Every number this contact has, primary first. */
    val numbers: List<String> = emptyList(),
    val contactId: Long? = null,
    val lookupKey: String? = null,
    val starred: Boolean? = null,
    val call: CallDetail? = null,
) {
    val allNumbers: List<String>
        get() = (listOf(number) + numbers)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactDetailScreen(args: ContactDetailArgs, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var displayName by remember(args) { mutableStateOf(args.name) }
    var displayNumbers by remember(args) { mutableStateOf(args.allNumbers) }
    var displayPhotoUri by remember(args) { mutableStateOf(args.photoUri) }
    var resolvedId by remember(args) { mutableStateOf(args.contactId) }
    var starred by remember(args) { mutableStateOf(args.starred ?: false) }
    var editing by remember { mutableStateOf(false) }
    val primaryNumber = displayNumbers.firstOrNull().orEmpty()
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    // Recents info pages have no contact id: resolve the aggregate contact by number so
    // favourite/edit/photo work there too.
    LaunchedEffect(args) {
        if (args.contactId == null) {
            val target = normalizePhoneNumber(args.number)
            val match = withContext(Dispatchers.IO) {
                ContactsRepository(context).loadAll().firstOrNull { contact ->
                    contact.numbers.any { normalizePhoneNumber(it) == target }
                }
            }
            if (match != null) {
                resolvedId = match.id
                starred = match.starred
                if (displayPhotoUri == null) displayPhotoUri = match.photoUri
                displayNumbers = (displayNumbers + match.numbers).distinct()
            }
        } else {
            starred = args.starred ?: starred
        }
    }

    fun toggleFavourite() {
        val id = resolvedId ?: return
        val target = !starred
        scope.launch {
            withContext(Dispatchers.IO) { ContactWriter(context).setStarred(id, target) }
            starred = target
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
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                    args.call?.let { call ->
                        GlasmioGroupedList {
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

                    Spacer(Modifier.height(16.dp))
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Notes",
                            subtitle = "No notes",
                            systemName = "note.text",
                            showTopSeparator = false,
                        )
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }

        AnimatedVisibility(
            visible = editing,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(tween(140)),
            exit = slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(tween(120)),
        ) {
            resolvedId?.let { contactId ->
                ContactEditScreen(
                    contactId = contactId,
                    initialName = displayName,
                    initialNumbers = displayNumbers,
                    initialPhotoUri = displayPhotoUri,
                    onClose = { editing = false },
                    onSaved = { newName, newNumbers, newPhotoUri ->
                        displayName = newName
                        displayNumbers = newNumbers
                        displayPhotoUri = newPhotoUri
                        editing = false
                    },
                )
            }
        }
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
    onBack: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val photo = rememberContactPhoto(photoUri, targetPx = 900)
    var layerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        if (photo != null) {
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
        } else {
            // Placeholder image when the contact has no photo at all.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(avatarColorFor(name).copy(alpha = 0.9f), Color.Black)
                    )
                ),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    "person.fill",
                    contentDescription = null,
                    size = height * 0.45f,
                    tint = Color.White.copy(alpha = 0.16f),
                )
            }
        }

        // Progressive fade into the black page for legibility over any image.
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
            }
        }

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

private fun placeCall(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun messageNumber(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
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
