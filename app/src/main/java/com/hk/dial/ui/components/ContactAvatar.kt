package com.hk.dial.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import com.hk.dial.util.avatarColorFor
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.icons.SfIcon

@Composable
fun ContactAvatar(
    name: String?,
    number: String,
    photoUri: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap = remember(photoUri) {
        if (photoUri.isNullOrBlank()) return@remember null
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeStream(stream, null, options)
            }
        }.getOrNull()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (name.isNullOrBlank() && number.isBlank()) Color(0xFF5A5A5E) else avatarColorFor(name ?: number)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (name.isNullOrBlank()) {
            SfIcon("person.fill", contentDescription = null, size = size * 0.48f, tint = Color.White.copy(alpha = 0.9f))
        } else {
            androidx.compose.material3.Text(
                text = avatarLetter(name, number),
                style = IosTypography.headline,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
