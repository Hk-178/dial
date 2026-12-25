package com.hk.dial.ui.detail

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.CallWallpaperStore
import com.hk.dial.data.contacts.ContactAccount
import com.hk.dial.data.contacts.ContactAccounts
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.data.contacts.ContactNameParts
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.contacts.EditableNumber
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.decodePickedImage
import com.hk.dial.ui.components.rememberContactPhoto
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        ContactEditForm(
            contactId = contactId,
            context = context,
            nameParts = nameParts,
            onNameParts = { nameParts = it },
            nameExpanded = nameExpanded,
            onNameExpanded = { nameExpanded = it },
            contactAccounts = contactAccounts,
            defaultAccount = defaultAccount,
            saveTo = saveTo,
            onSaveTo = { saveTo = it },
            saveToMenuExpanded = saveToMenuExpanded,
            onSaveToMenuExpanded = { saveToMenuExpanded = it },
            existingAccount = existingAccount,
            numbers = numbers,
            onNumbers = { numbers = it },
            emails = emails,
            onEmails = { emails = it },
            ringtone = ringtone,
            notes = notes,
            onNotes = { notes = it },
            preview = preview,
            syncWallpaperPhoto = syncWallpaperPhoto,
            onSyncWallpaperPhoto = { syncWallpaperPhoto = it },
            hasAnyWallpaper = hasAnyWallpaper,
            hasWallpaper = hasWallpaper,
            pendingWallpaperPhoto = pendingWallpaperPhoto,
            onPickImage = { pickImage.launch("image/*") },
            onPickWallpaper = { pickWallpaper.launch("image/*") },
            onRemovePhoto = {
                pendingPhoto = null
                pendingPreview = null
                removePhoto = true
            },
            onShowSyncWarning = { showSyncWarning = true },
            onShowRemoveWallpaper = { showRemoveWallpaper = true },
            onPickRingtone = {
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

        ContactEditOverlays(
            context = context,
            contactId = contactId,
            screenAspect = screenAspect,
            showSyncWarning = showSyncWarning,
            onDismissSyncWarning = { showSyncWarning = false },
            onConfirmSync = {
                showSyncWarning = false
                syncWallpaperPhoto = true
                applySyncedProfile()
            },
            showRemoveWallpaper = showRemoveWallpaper,
            onDismissRemoveWallpaper = { showRemoveWallpaper = false },
            onConfirmRemoveWallpaper = {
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
            cropSource = cropSource,
            cropForWallpaper = cropForWallpaper,
            syncWallpaperPhoto = syncWallpaperPhoto,
            onCancelCrop = { cropSource = null },
            onCropped = { bytes ->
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
