package com.hk.dial.ui.call

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.hk.dial.data.recordings.CallRecordingStore
import com.hk.dial.data.contacts.CallWallpaperStore
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.scale.PerfMode
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.DialTonePlayer
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.ui.keypad.availableCallAccounts
import com.hk.dial.ui.keypad.placeCall
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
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


