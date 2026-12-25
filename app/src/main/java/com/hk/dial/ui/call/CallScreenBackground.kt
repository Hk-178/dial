package com.hk.dial.ui.call

import androidx.compose.runtime.getValue
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.ui.scale.PerfMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

@Composable
internal fun CallBackground(
    wallpaper: ImageBitmap?,
    photo: ImageBitmap?,
    number: String,
    modifier: Modifier = Modifier,
) {
    val mode = PerfMode.effective
    Box(modifier.background(Color.Black)) {
        when {
            wallpaper != null -> {
                Image(
                    bitmap = wallpaper,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Only a light gradient for text/button readability; no blur or texture.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.28f),
                            0.3f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.38f),
                        )
                    )
                )
            }
            photo != null && photo.width >= 512 -> {
                if (mode.preRenderedBackground) {
                    // Minimum: no live blur, just an opaque surface.
                    Box(Modifier.fillMaxSize().background(Color(0xFF121214)))
                } else {
                    Image(
                        bitmap = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(if (mode.shortTransitions) 45.dp else 60.dp),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
                }
            }
            else -> {
                val texture by rememberGeneratedCallTexture(number)
                val loadedTexture = texture
                if (loadedTexture != null) {
                    Image(
                        bitmap = loadedTexture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private val callTextureCache = LruCache<String, ImageBitmap>(6)

@Composable
internal fun rememberGeneratedCallTexture(number: String): androidx.compose.runtime.State<ImageBitmap?> {
    val key = number.ifBlank { "unknown" }
    return produceState(initialValue = callTextureCache.get(key), key1 = key) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                generateCallTexture(key).also { callTextureCache.put(key, it) }
            }
        }
    }
}

/** 5-7 soft colour blobs, heavily blurred, faint grain and a 35% black overlay. */
internal fun generateCallTexture(
    seed: String,
    width: Int = 540,
    height: Int = 1170,
): ImageBitmap {
    val random = Random(seed.hashCode().toLong())
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.rgb(16, 16, 18))
    val palette = intArrayOf(
        android.graphics.Color.rgb(40, 40, 44),   // dark charcoal
        android.graphics.Color.rgb(24, 34, 52),   // navy
        android.graphics.Color.rgb(50, 38, 30),   // brown
        android.graphics.Color.rgb(46, 30, 40),   // muted plum
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(width * 0.18f, BlurMaskFilter.Blur.NORMAL)
    }
    repeat(5 + random.nextInt(3)) {
        paint.color = palette[random.nextInt(palette.size)]
        paint.alpha = 170 + random.nextInt(70)
        canvas.drawCircle(
            random.nextFloat() * width,
            random.nextFloat() * height,
            width * (0.22f + random.nextFloat() * 0.28f),
            paint,
        )
    }
    val grain = Paint().apply {
        color = android.graphics.Color.WHITE
        alpha = 10
    }
    repeat(width * height / 1200) {
        canvas.drawPoint(random.nextFloat() * width, random.nextFloat() * height, grain)
    }
    canvas.drawColor(android.graphics.Color.argb((255 * 0.35f).toInt(), 0, 0, 0))
    return bitmap.asImageBitmap()
}
