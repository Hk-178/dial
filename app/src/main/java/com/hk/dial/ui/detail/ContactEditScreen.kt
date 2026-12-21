package com.hk.dial.ui.detail

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.rememberContactPhoto
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen black edit sheet: photo, name, every number, and the per-contact ringtone. */
@Composable
fun ContactEditScreen(
    contactId: Long,
    initialName: String,
    initialNumbers: List<String>,
    initialPhotoUri: String?,
    onClose: () -> Unit,
    onSaved: (name: String, numbers: List<String>, photoUri: String?) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var numbers by remember { mutableStateOf(initialNumbers.ifEmpty { listOf("") }) }
    var ringtone by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var pendingPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    val storedPhoto = rememberContactPhoto(if (removePhoto) null else initialPhotoUri)
    val preview = pendingPreview ?: storedPhoto

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val encoded = withContext(Dispatchers.IO) { encodeContactPhoto(context, uri) } ?: return@launch
            pendingPhoto = encoded.first
            pendingPreview = encoded.second
            removePhoto = false
        }
    }

    LaunchedEffect(contactId) {
        ringtone = withContext(Dispatchers.IO) { ContactWriter(context).readRingtone(contactId) }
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
        val cleanName = name.trim()
        val cleanNumbers = numbers.map { it.trim() }.filter { it.isNotEmpty() }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                ContactWriter(context).save(contactId, cleanName, cleanNumbers, ringtone, pendingPhoto, removePhoto)
            }
            saving = false
            if (ok) {
                val photoUri = withContext(Dispatchers.IO) { ContactWriter(context).photoUri(contactId) }
                onSaved(cleanName, cleanNumbers, photoUri)
            } else {
                Toast.makeText(context, "Could not save contact", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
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
            DialText("Edit Contact", style = IosTypography.title2, color = colors.content)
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
                GlasmioListRow(
                    title = "Contact photo",
                    subtitle = if (preview != null) "Tap to change" else "No photo",
                    showTopSeparator = false,
                    onClick = { pickImage.launch("image/*") },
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
                        systemName = "trash",
                        onClick = {
                            pendingPhoto = null
                            pendingPreview = null
                            removePhoto = true
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    titleContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DialText("Name", style = IosTypography.body, color = colors.secondaryContent, modifier = Modifier.width(72.dp))
                            BasicTextField(
                                value = name,
                                onValueChange = { name = it },
                                singleLine = true,
                                textStyle = IosTypography.body.copy(color = colors.content),
                                cursorBrush = SolidColor(DialGreen),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    },
                    showTopSeparator = false,
                )
            }

            Spacer(Modifier.height(16.dp))
            GlasmioGroupedList {
                numbers.forEachIndexed { index, number ->
                    GlasmioListRow(
                        titleContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DialText("mobile", style = IosTypography.body, color = colors.secondaryContent, modifier = Modifier.width(72.dp))
                                BasicTextField(
                                    value = number,
                                    onValueChange = { updated ->
                                        numbers = numbers.mapIndexed { i, n -> if (i == index) updated else n }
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
                                        .clickable {
                                            numbers = numbers.filterIndexed { i, _ -> i != index }
                                        },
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
                    showTopSeparator = true,
                    onClick = { numbers = numbers + "" },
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
            Spacer(Modifier.height(40.dp))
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
