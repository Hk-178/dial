package com.hk.dial.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.ui.GlasmioButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Loads a picked image, sampled for on-screen editing. */
suspend fun decodePickedImage(context: Context, uri: Uri, maxEdge: Int = 2048): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }?.asImageBitmap()
    }.getOrNull()
}

/**
 * Two-finger pan + pinch zoom inside a framed crop box. Save rasterizes exactly
 * what is visible in the frame to a JPEG.
 */
@Composable
fun ImageCropScreen(
    source: ImageBitmap,
    aspectRatio: Float,
    title: String = "Move and Scale",
    onCancel: () -> Unit,
    onDone: (ByteArray) -> Unit,
) {
    val colors = LocalGlassColors.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(candidate: Offset, currentScale: Float): Offset {
        if (viewport.width == 0 || viewport.height == 0) return Offset.Zero
        val base = maxOf(viewport.width / source.width.toFloat(), viewport.height / source.height.toFloat())
        val displayW = source.width * base * currentScale
        val displayH = source.height * base * currentScale
        val maxX = ((displayW - viewport.width) / 2f).coerceAtLeast(0f)
        val maxY = ((displayH - viewport.height) / 2f).coerceAtLeast(0f)
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DialText(title, style = IosTypography.headline, color = colors.content)
            DialText(
                "Drag to move · Pinch to zoom",
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            // Match the height of the full-bleed contact hero (~60% of the editor area).
            val cropHeight = minOf(maxHeight * 0.6f, maxWidth / aspectRatio)
            val cropWidth = cropHeight * aspectRatio
            Box(
                Modifier
                    .size(width = cropWidth, height = cropHeight)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0B0B0B))
                    .border(1.dp, colors.container, RoundedCornerShape(24.dp))
                    .onSizeChanged { viewport = it }
                    .clipToBounds()
                    .pointerInput(source) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 8f)
                            val k = nextScale / scale
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val focal = centroid - center
                            val candidate = focal * (1 - k) + offset * k + pan
                            scale = nextScale
                            offset = clampOffset(candidate, nextScale)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (viewport.width == 0) return@Canvas
                    val base = maxOf(size.width / source.width.toFloat(), size.height / source.height.toFloat())
                    val finalScale = base * scale
                    val width = source.width * finalScale
                    val height = source.height * finalScale
                    drawImage(
                        image = source,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(source.width, source.height),
                        dstOffset = IntOffset(
                            (size.width / 2f + offset.x - width / 2f).roundToInt(),
                            (size.height / 2f + offset.y - height / 2f).roundToInt(),
                        ),
                        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    DialText(
                        "Drag to move · Pinch to zoom",
                        style = IosTypography.caption2,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlasmioButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(52.dp),
                emphasis = GlassEmphasis.Regular,
            ) {
                DialText("Cancel", style = IosTypography.headline, color = colors.content)
            }
            GlasmioButton(
                onClick = { onDone(renderCrop(source, viewport, scale, offset, aspectRatio)) },
                modifier = Modifier.weight(1f).height(52.dp),
                emphasis = GlassEmphasis.Prominent,
                navigationSurfaceColor = DialGreen,
            ) {
                DialText("Save", style = IosTypography.headline, color = Color.White)
            }
        }
    }
}

private fun renderCrop(
    source: ImageBitmap,
    viewport: IntSize,
    scale: Float,
    offset: Offset,
    aspectRatio: Float,
): ByteArray {
    val outWidth = 1080
    val outHeight = (outWidth / aspectRatio).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val base = maxOf(viewport.width / source.width.toFloat(), viewport.height / source.height.toFloat())
    val finalScale = base * scale
    val displayedW = source.width * finalScale
    val displayedH = source.height * finalScale
    val left = viewport.width / 2f + offset.x - displayedW / 2f
    val top = viewport.height / 2f + offset.y - displayedH / 2f
    val k = outWidth / viewport.width.toFloat()
    canvas.drawBitmap(
        source.asAndroidBitmap(),
        null,
        RectF(left * k, top * k, (left + displayedW) * k, (top + displayedH) * k),
        paint,
    )
    return ByteArrayOutputStream().use { stream ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
        bitmap.recycle()
        stream.toByteArray()
    }
}
