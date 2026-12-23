package com.hk.dial.ui.detail

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.CallWallpaperStore
import com.hk.dial.data.contacts.ContactAccount
import com.hk.dial.data.contacts.ContactAccounts
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.data.contacts.ContactEditData
import com.hk.dial.data.contacts.ContactNameParts
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.EditableNumber
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.ImageCropScreen
import com.hk.dial.ui.components.decodePickedImage
import com.hk.dial.ui.components.rememberContactPhoto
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
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NumberTypes = listOf(
    Phone.TYPE_MOBILE to ("Mobile" to "phone"),
    Phone.TYPE_HOME to ("Home" to "house"),
    Phone.TYPE_WORK to ("Work" to "briefcase"),
    Phone.TYPE_MAIN to ("Main" to "star"),
    Phone.TYPE_OTHER to ("Other" to "ellipsis"),
)

private fun numberTypeLabel(type: Int): String = when (type) {
    Phone.TYPE_HOME -> "home"
    Phone.TYPE_WORK -> "work"
    Phone.TYPE_MAIN -> "main"
    Phone.TYPE_OTHER -> "other"
    else -> "mobile"
}

/** Full-screen black edit sheet: photo, structured name, numbers, emails, ringtone, notes. */
@Composable
fun ContactEditScreen(
    contactId: Long?,
    initialName: String,
    initialNumbers: List<String>,
    initialPhotoUri: String?,
    onClose: () -> Unit,
    onSaved: (name: String, numbers: List<String>, photoUri: String?) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var nameParts by remember { mutableStateOf(ContactNameParts(first = initialName)) }
    var nameExpanded by remember { mutableStateOf(false) }
    // New contacts are written into the chosen account; the default comes from
    // Settings and an explicit pick is a one-off choice that does not change it.
    val contactAccounts = remember(context) { ContactAccounts.available(context) }
    val defaultAccount = remember(context) { ContactAccounts.defaultOrFirst(context) }
    var saveTo by remember(context) { mutableStateOf<ContactAccount?>(null) }
    var saveToMenuExpanded by remember { mutableStateOf(false) }
    // Existing contacts keep living in their own account; it is shown, not changed.
    val existingAccount by produceState<ContactAccount?>(null, contactId) {
        value = contactId?.let { withContext(Dispatchers.IO) { ContactAccounts.accountFor(context, it) } }
    }
    var numbers by remember { mutableStateOf(initialNumbers.map { EditableNumber(it) }) }
    var emails by remember { mutableStateOf<List<String>>(emptyList()) }
    var ringtone by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var showRemoveWallpaper by remember { mutableStateOf(false) }
    var showSyncWarning by remember { mutableStateOf(false) }
    var syncWallpaperPhoto by rememberSaveable { mutableStateOf(contactId?.let { CallWallpaperStore.isSynced(context, it) } == true) }
    var pendingWallpaperPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    var cropSource by remember { mutableStateOf<ImageBitmap?>(null) }
    var cropForWallpaper by remember { mutableStateOf(false) }
    var hasWallpaper by remember { mutableStateOf(contactId?.let { CallWallpaperStore.has(context, it) } == true) }
    var hasDefaultWallpaper by remember { mutableStateOf(CallWallpaperStore.hasDefault(context)) }
    var wallpaperVersion by remember { mutableStateOf(0) }
    val hasAnyWallpaper = hasWallpaper || pendingWallpaperPhoto != null || hasDefaultWallpaper
    val screenAspect = LocalConfiguration.current.let { it.screenWidthDp.toFloat() / it.screenHeightDp.toFloat() }
    val storedPhoto = rememberContactPhoto(if (removePhoto) null else initialPhotoUri)
    val syncedPreview = remember(contactId, syncWallpaperPhoto, wallpaperVersion, pendingWallpaperPhoto) {
        if (!syncWallpaperPhoto) null else {
            val wp = pendingWallpaperPhoto ?: CallWallpaperStore.readForContact(context, contactId)
            wp?.let { CallWallpaperStore.profileFromWallpaper(it) }
                ?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    }
    val preview = pendingPreview ?: syncedPreview ?: storedPhoto

    /** Applies the upper-60% wallpaper crop as the contact's circular profile photo. */
    fun applySyncedProfile(wallpaperBytes: ByteArray? = null) {
        val bytes = wallpaperBytes ?: pendingWallpaperPhoto ?: CallWallpaperStore.readForContact(context, contactId)
        if (bytes == null) return
        val profile = CallWallpaperStore.profileFromWallpaper(bytes)
        pendingPhoto = profile
        pendingPreview = BitmapFactory.decodeByteArray(profile, 0, profile.size)?.asImageBitmap()
        removePhoto = false
        val id = contactId
        if (id != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { ContactWriter(context).setPhoto(id, profile) }
                if (ok) ContactsRepository.get(context).requestRefresh()
            }
        }
    }

    // If sync was enabled when only a wallpaper existed (or an older profile
    // photo was kept), derive the profile circle from the current wallpaper.
    LaunchedEffect(contactId, syncWallpaperPhoto) {
        if (!syncWallpaperPhoto || contactId == null) return@LaunchedEffect
        val wp = withContext(Dispatchers.IO) { CallWallpaperStore.readForContact(context, contactId) }
        if (wp != null) applySyncedProfile(wp)
    }

    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(contactId) {
        if (loaded) return@LaunchedEffect
        val id = contactId
        if (id != null) {
            val data = withContext(Dispatchers.IO) { ContactWriter(context).readEditData(id) }
            if (data != null) {
                nameParts = if (data.nameParts.displayName.isBlank()) nameParts else data.nameParts
                numbers = data.numbers.ifEmpty { numbers }
                emails = data.emails
                ringtone = data.ringtone
                notes = data.notes
            }
        }
        loaded = true
    }

    fun openCrop(uri: Uri?, wallpaper: Boolean) {
        if (uri == null) return
        scope.launch {
            val decoded = decodePickedImage(context, uri) ?: return@launch
            cropForWallpaper = wallpaper
            cropSource = decoded
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        openCrop(uri, wallpaper = syncWallpaperPhoto)
    }
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        openCrop(uri, wallpaper = true)
    }

    val pickRingtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val data = result.data ?: return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val picked: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        ringtone = when (picked) {
            null -> "" // silent
            Settings.System.DEFAULT_RINGTONE_URI -> null // default
            else -> picked.toString()
        }
    }

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            val writer = ContactWriter(context)
            val resultId: Long? = withContext(Dispatchers.IO) {
                val id = contactId
                if (id == null) {
                    writer.create(
                        nameParts = nameParts,
                        numbers = numbers,
                        emails = emails,
                        ringtone = ringtone,
                        notes = notes,
                        photo = pendingPhoto,
                        accountName = (saveTo ?: defaultAccount).name,
                        accountType = (saveTo ?: defaultAccount).type,
                    )
                } else {
                    val ok = writer.save(
                        contactId = id,
                        nameParts = nameParts,
                        numbers = numbers,
                        emails = emails,
                        ringtone = ringtone,
                        notes = notes,
                        photo = pendingPhoto,
                        removePhoto = removePhoto,
                    )
                    // Only an explicitly picked, different account moves the contact.
                    val target = saveTo
                    if (ok && target != null && target.key != existingAccount?.key) {
                        writer.moveContact(id, target.name.orEmpty(), target.type.orEmpty())
                    }
                    if (ok) id else null
                }
            }
            saving = false
            if (resultId != null) {
                val pendingWp = pendingWallpaperPhoto
                withContext(Dispatchers.IO) {
                    if (pendingWp != null) CallWallpaperStore.save(context, resultId, pendingWp)
                    CallWallpaperStore.setSynced(context, resultId, syncWallpaperPhoto)
                }
                val photoUri = withContext(Dispatchers.IO) { ContactWriter(context).photoUri(resultId) }
                onSaved(nameParts.displayName, numbers.map { it.number }, photoUri)
            } else {
                Toast.makeText(context, "Could not save contact", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClose) {
                SfIcon("xmark", contentDescription = "Cancel", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText(if (contactId == null) "New contact" else "Edit Contact", style = IosTypography.title2, color = colors.content)
            Spacer(Modifier.weight(1f))
            DialText(
                text = if (saving) "Saving…" else "Done",
                style = IosTypography.body,
                color = DialGreen.copy(alpha = if (saving) 0.4f else 1f),
                modifier = Modifier
                    .clickable(enabled = !saving) { save() }
                    .padding(8.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            GlasmioGroupedList {
                // Same account picker as Settings, on every edit screen. A contact
                // keeps its account unless the user explicitly picks another one.
                val shownAccount = saveTo ?: existingAccount ?: defaultAccount
                GlasmioMenu(
                    expanded = saveToMenuExpanded,
                    onExpandedChange = { saveToMenuExpanded = it },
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
                                saveTo = null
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
                                saveTo = account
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
                    onClick = { if (!syncWallpaperPhoto) pickImage.launch("image/*") },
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
                            pendingPhoto = null
                            pendingPreview = null
                            removePhoto = true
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
                                if (on) showSyncWarning = true else syncWallpaperPhoto = false
                            },
                        )
                    },
                )
                if (contactId != null || syncWallpaperPhoto) {
                    GlasmioListRow(
                        title = "Call wallpaper",
                        subtitle = if (hasWallpaper || pendingWallpaperPhoto != null) "Custom image" else "Uses contact photo",
                        systemName = "photo",
                        onClick = { pickWallpaper.launch("image/*") },
                    )
                    if (hasWallpaper || pendingWallpaperPhoto != null) {
                        GlasmioListRow(
                            title = "Remove call wallpaper",
                            systemName = "trash",
                            onClick = { showRemoveWallpaper = true },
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
                                Modifier.fillMaxWidth().clickable { nameExpanded = !nameExpanded },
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
                                    NameField("First", nameParts.first) { nameParts = nameParts.copy(first = it) }
                                    NameField("Middle", nameParts.middle) { nameParts = nameParts.copy(middle = it) }
                                    NameField("Last", nameParts.last) { nameParts = nameParts.copy(last = it) }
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
                                    numbers = numbers.mapIndexed { i, item -> if (i == index) item.copy(type = type) else item }
                                }
                                BasicTextField(
                                    value = entry.number,
                                    onValueChange = { updated ->
                                        numbers = numbers.mapIndexed { i, item -> if (i == index) item.copy(number = updated) else item }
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
                                        .clickable { numbers = numbers.filterIndexed { i, _ -> i != index } },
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
                    onClick = { numbers = numbers + EditableNumber("") },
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
                                        emails = emails.mapIndexed { i, item -> if (i == index) updated else item }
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
                                    .clickable { emails = emails.filterIndexed { i, _ -> i != index } },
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
                    onClick = { emails = emails + "" },
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Ringtone",
                    detail = ringtoneLabel(context, ringtone),
                    systemName = "bell",
                    showTopSeparator = false,
                    onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Ringtone")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_RINGTONE_URI)
                            putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                ringtone?.takeIf { it.isNotEmpty() }?.let(Uri::parse),
                            )
                        }
                        runCatching { pickRingtone.launch(intent) }
                    },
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
                                onValueChange = { notes = it },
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

        GlasmioAlertDialog(
            visible = showSyncWarning,
            title = "Sync wallpaper to profile photo?",
            message = "The contact's profile photo will be replaced with the upper 60% of the call wallpaper.",
            onDismissRequest = { showSyncWarning = false },
            buttons = listOf(
                GlasmioAlertButtonSpec(
                    label = "Cancel",
                    onClick = { showSyncWarning = false },
                    role = GlasmioAlertButtonRole.Cancel,
                ),
                GlasmioAlertButtonSpec(
                    label = "Sync",
                    onClick = {
                        showSyncWarning = false
                        syncWallpaperPhoto = true
                        applySyncedProfile()
                    },
                    role = GlasmioAlertButtonRole.Default,
                ),
            ),
        )

        GlasmioAlertDialog(
            visible = showRemoveWallpaper,
            title = "Remove call wallpaper?",
            message = "This contact will use the default wallpaper.",
            onDismissRequest = { showRemoveWallpaper = false },
            buttons = listOf(
                GlasmioAlertButtonSpec(
                    label = "Cancel",
                    onClick = { showRemoveWallpaper = false },
                    role = GlasmioAlertButtonRole.Cancel,
                ),
                GlasmioAlertButtonSpec(
                    label = "Remove",
                    onClick = {
                        val id = contactId
                        if (id != null) {
                            CallWallpaperStore.remove(context, id)
                            CallWallpaperStore.setSynced(context, id, false)
                        }
                        pendingWallpaperPhoto = null
                        hasWallpaper = false
                        hasDefaultWallpaper = CallWallpaperStore.hasDefault(context)
                        wallpaperVersion++
                        syncWallpaperPhoto = false
                        showRemoveWallpaper = false
                    },
                    role = GlasmioAlertButtonRole.Destructive,
                ),
            ),
        )

        AnimatedVisibility(
            visible = cropSource != null,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(tween(140)),
            exit = slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(tween(120)),
        ) {
            val source = cropSource
            if (source != null) {
                ImageCropScreen(
                    source = source,
                    aspectRatio = if (cropForWallpaper || syncWallpaperPhoto) screenAspect else 1f,
                    onCancel = { cropSource = null },
                    onDone = { bytes ->
                        if (syncWallpaperPhoto) {
                            val id = contactId
                            if (id != null) {
                                CallWallpaperStore.save(context, id, bytes)
                            } else {
                                pendingWallpaperPhoto = bytes
                            }
                            hasWallpaper = true
                            wallpaperVersion++
                            applySyncedProfile(bytes)
                        } else if (cropForWallpaper) {
                            val id = contactId
                            if (id != null) {
                                CallWallpaperStore.save(context, id, bytes)
                                hasWallpaper = true
                            } else {
                                pendingWallpaperPhoto = bytes
                                hasWallpaper = true
                            }
                            wallpaperVersion++
                        } else {
                            pendingPhoto = bytes
                            pendingPreview = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            removePhoto = false
                        }
                        cropSource = null
                    },
                )
            }
        }
    }
}

@Composable
private fun NameField(label: String, value: String, onValueChange: (String) -> Unit) {
    val colors = LocalGlassColors.current
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        DialText(label, style = IosTypography.subheadline, color = colors.secondaryContent, modifier = Modifier.width(72.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = IosTypography.body.copy(color = colors.content),
            cursorBrush = SolidColor(DialGreen),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NumberTypeLabel(type: Int, onType: (Int) -> Unit) {
    val colors = LocalGlassColors.current
    var open by remember { mutableStateOf(false) }
    GlasmioPopover(
        visible = open,
        onDismissRequest = { open = false },
        adaptToSheet = false,
        maxWidth = 200.dp,
        anchor = {
            DialText(
                text = numberTypeLabel(type),
                style = IosTypography.body,
                color = DialGreen,
                modifier = Modifier
                    .width(72.dp)
                    .clickable { open = true },
            )
        },
    ) {
        NumberTypes.forEach { (value, spec) ->
            val (label, icon) = spec
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        open = false
                        onType(value)
                    }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SfIcon(icon, contentDescription = null, size = 16.dp, tint = DialGreen)
                Spacer(Modifier.width(10.dp))
                DialText(label, style = IosTypography.body, color = if (value == type) DialGreen else colors.content)
            }
        }
    }
}

private fun ringtoneLabel(context: Context, uri: String?): String = when {
    uri == null -> "Default"
    uri.isEmpty() -> "Silent"
    else -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context) }
        .getOrNull() ?: "Custom"
}

/** Downscales and re-encodes a picked image so the contact photo row stays small. */
private fun encodeContactPhoto(context: Context, uri: Uri): Pair<ByteArray, ImageBitmap>? = runCatching {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 720) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return@runCatching null
    val bytes = java.io.ByteArrayOutputStream().use { stream ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        stream.toByteArray()
    }
    bytes to bitmap.asImageBitmap()
}.getOrNull()

