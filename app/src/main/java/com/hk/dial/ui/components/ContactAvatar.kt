package com.hk.dial.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hk.dial.util.avatarColorFor
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Byte-bounded photo cache: scrolling back never re-decodes a contact photo. */
private val AvatarBitmaps = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

/** Default decode edge, crisp for list avatars up to 96dp at 3.5x density. */
const val AvatarTargetPx = 320

private fun decodeAvatar(context: Context, uri: String, targetPx: Int): ImageBitmap? {
    val resolver = context.contentResolver
    val parsed = Uri.parse(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val probe = resolver.openInputStream(parsed) ?: return null
    probe.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
}

/** Shared, sampled, cached contact photo loader for avatars and the large header image. */
@Composable
fun rememberContactPhoto(photoUri: String?, targetPx: Int = AvatarTargetPx): ImageBitmap? {
    val context = LocalContext.current
    val key = photoUri?.takeIf { it.isNotBlank() }
    val cacheKey = key?.let { "$it@$targetPx" }
    var bitmap by remember(cacheKey) { mutableStateOf(cacheKey?.let { AvatarBitmaps.get(it) }) }
    LaunchedEffect(cacheKey) {
        val uri = key ?: return@LaunchedEffect
        val ck = cacheKey ?: return@LaunchedEffect
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { runCatching { decodeAvatar(context, uri, targetPx) }.getOrNull() }
        if (decoded != null) {
            AvatarBitmaps.put(ck, decoded)
            bitmap = decoded
        }
    }
    return bitmap
}

@Composable
fun ContactAvatar(
    name: String?,
    number: String,
    photoUri: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberContactPhoto(photoUri)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (name.isNullOrBlank() && number.isBlank()) Color(0xFF5A5A5E) else avatarColorFor(name ?: number)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (name.isNullOrBlank()) {
            SfIcon("person.fill", contentDescription = null, size = size * 0.48f, tint = Color.White.copy(alpha = 0.9f))
        } else {
            DialText(
                text = avatarLetter(name, number),
                style = IosTypography.headline,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
