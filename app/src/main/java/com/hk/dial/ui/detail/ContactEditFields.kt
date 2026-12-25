package com.hk.dial.ui.detail

import android.provider.ContactsContract.CommonDataKinds.Phone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioPopover

@Composable
internal fun NameField(label: String, value: String, onValueChange: (String) -> Unit) {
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
internal fun NumberTypeLabel(type: Int, onType: (Int) -> Unit) {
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

internal fun ringtoneLabel(context: Context, uri: String?): String = when {
    uri == null -> "Default"
    uri.isEmpty() -> "Silent"
    else -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context) }
        .getOrNull() ?: "Custom"
}

/** Downscales and re-encodes a picked image so the contact photo row stays small. */
internal fun encodeContactPhoto(context: Context, uri: Uri): Pair<ByteArray, ImageBitmap>? = runCatching {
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

internal fun numberTypeLabel(type: Int): String = when (type) {
    Phone.TYPE_HOME -> "home"
    Phone.TYPE_WORK -> "work"
    Phone.TYPE_MAIN -> "main"
    Phone.TYPE_OTHER -> "other"
    else -> "mobile"
}

/** Full-screen black edit sheet: photo, structured name, numbers, emails, ringtone, notes. */

internal val NumberTypes = listOf(
    Phone.TYPE_MOBILE to ("Mobile" to "phone"),
    Phone.TYPE_HOME to ("Home" to "house"),
    Phone.TYPE_WORK to ("Work" to "briefcase"),
    Phone.TYPE_MAIN to ("Main" to "star"),
    Phone.TYPE_OTHER to ("Other" to "ellipsis"),
)

