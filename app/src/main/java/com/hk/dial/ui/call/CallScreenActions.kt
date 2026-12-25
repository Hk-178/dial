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

internal data class CallMenuAction(
    val label: String,
    val symbol: String,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * The same GlasmioMenu used in Recents, anchored to its own button. The button
 * sits near the bottom of the call screen, so the menu opens upward.
 */
@Composable
internal fun CallMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<CallMenuAction>,
    enabled: Boolean,
    symbol: String,
    label: String,
    active: Boolean = false,
) {
    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        itemCount = items.size,
        anchor = { open ->
            OngoingCallButton(
                symbol,
                label,
                active = active,
                enabled = enabled,
                onClick = open,
            )
        },
    ) { _, close ->
        items.forEach { item ->
            GlasmioMenuItem(
                title = item.label,
                onClick = {
                    close()
                    item.onClick()
                },
                systemName = item.symbol,
                checked = item.checked,
                enabled = item.enabled,
            )
        }
    }
}

@Composable
internal fun ConferenceTitle(expanded: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier.clickable(enabled = enabled, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DialText(
            text = "Conference call",
            style = IosTypography.largeTitle,
            fontSize = 38.sp,
            color = colors.content,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        SfIcon(
            if (expanded) "chevron.up" else "chevron.down",
            contentDescription = if (expanded) "Collapse conference" else "Expand conference",
            size = 18.dp,
            tint = colors.secondaryContent,
        )
    }
}

/** One line, bold, shrinking from 38sp until it fits. */
@Composable
internal fun ShrinkToFitName(name: String, modifier: Modifier = Modifier) {
    val colors = LocalGlassColors.current
    var fontSize by remember(name) { mutableStateOf(38.sp) }
    BasicText(
        text = name.ifBlank { "Unknown" },
        modifier = modifier,
        style = IosTypography.largeTitle.copy(
            color = colors.content,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Visible,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize.value > 20f) {
                fontSize = (fontSize.value - 2f).coerceAtLeast(20f).sp
            }
        },
    )
}

@Composable
internal fun VowifiBadge() {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        DialText("VoWiFi", style = IosTypography.caption2, fontSize = 10.sp, color = colors.secondaryContent)
    }
}

@Composable
internal fun OngoingCallButton(
    symbol: String,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier.width(72.dp).alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(
            modifier = Modifier.size(70.dp),
            shape = CircleShape,
            emphasis = if (active) GlassEmphasis.Prominent else GlassEmphasis.Regular,
            enabled = enabled,
            onClick = onClick,
        ) {
            SfIcon(symbol, contentDescription = label, size = 26.dp, tint = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        DialText(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            color = colors.secondaryContent,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Ongoing/incoming background: a custom wallpaper stays sharp; otherwise the
 * contact photo is heavily blurred, or a seeded blurred texture is generated.
 */
