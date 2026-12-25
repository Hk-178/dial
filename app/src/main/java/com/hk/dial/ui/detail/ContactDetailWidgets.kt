package com.hk.dial.ui.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGold
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.createProgressiveBackdropBlurRenderEffect
import io.github.neoruaa.glasmio.icons.SfIcon
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ContactHero(
    name: String,
    number: String,
    photoUri: String?,
    height: Dp,
    starred: Boolean,
    onToggleFavourite: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val photo = rememberContactPhoto(photoUri, targetPx = 900)
    // Only a real, reasonably large photo gets the full header. Small synced
    // thumbnails fall back to the neutral circle so they are not stretched.
    val hasLargePhoto = photo != null && photo.width >= 512
    var layerSize by remember { mutableStateOf(IntSize.Zero) }

    if (hasLargePhoto) {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { layerSize = it }
                    .graphicsLayer {
                        if (layerSize.width > 0 && layerSize.height > 0) {
                            renderEffect = createProgressiveBackdropBlurRenderEffect(
                                size = Size(layerSize.width.toFloat(), layerSize.height.toFloat()),
                                maxRadius = 18.dp.toPx(),
                                startYFraction = 0.72f,
                                endYFraction = 1f,
                                startIntensity = 0f,
                                endIntensity = 1f,
                            )
                        }
                    },
            )

            // Progressive fade into the black page for legibility over the image.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.2f),
                        0.45f to Color.Transparent,
                        0.8f to Color.Black.copy(alpha = 0.5f),
                        1f to Color.Black,
                    )
                )
            )

            ContactTopBar(starred, onToggleFavourite, onDelete, onBack)

            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 18.dp)) {
                DialText(
                    text = name.ifBlank { number },
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (number.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DialText(number, style = IosTypography.subheadline, color = colors.secondaryContent)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().background(Color.Black)) {
            ContactTopBar(starred, onToggleFavourite, onDelete, onBack)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) {
                        Image(
                            bitmap = photo,
                            contentDescription = null,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        DialText(
                            text = avatarLetter(name, number),
                            style = IosTypography.largeTitle,
                            color = colors.secondaryContent,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                DialText(
                    text = name.ifBlank { number },
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (number.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    DialText(number, style = IosTypography.subheadline, color = colors.secondaryContent)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
internal fun ContactTopBar(
    starred: Boolean,
    onToggleFavourite: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onBack) {
            SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
        }
        Spacer(Modifier.weight(1f))
        if (onToggleFavourite != null) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onToggleFavourite) {
                SfIcon(
                    if (starred) "star.fill" else "star",
                    contentDescription = if (starred) "Remove from favourites" else "Add to favourites",
                    size = 18.dp,
                    tint = if (starred) DialGold else colors.content,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        if (onDelete != null) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onDelete) {
                SfIcon("trash", contentDescription = "Delete contact", size = 18.dp, tint = DialCoral)
            }
        }
    }
}

@Composable
internal fun DetailAction(label: String, icon: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassSurface(modifier = Modifier.size(56.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClick) {
            SfIcon(icon, contentDescription = label, size = 22.dp, tint = DialGreen)
        }
        Spacer(Modifier.height(6.dp))
        DialText(label, style = IosTypography.caption2, color = DialGreen)
    }
}

@Composable
internal fun NumberAction(icon: String, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(icon, contentDescription = contentDescription, size = 17.dp, tint = DialGreen)
    }
}

internal fun messageNumber(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

internal fun addToContacts(context: Context, number: String) {
    com.hk.dial.util.openAddContact(context, number)
}

/** Shares a real .vcf attachment through the app's FileProvider (plus text fallback). */
internal fun shareVCard(context: Context, name: String, numbers: List<String>) {
    if (numbers.isEmpty()) return
    val vcard = buildString {
        appendLine("BEGIN:VCARD")
        appendLine("VERSION:3.0")
        appendLine("N:${name.replace(";", "")};;;;")
        appendLine("FN:$name")
        numbers.forEach { appendLine("TEL;TYPE=CELL:$it") }
        append("END:VCARD")
    }
    val safeName = name.ifBlank { "contact" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val file = runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, "$safeName.vcf").apply { writeText(vcard) }
    }.getOrNull()
    val uri = file?.let {
        runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }.getOrNull()
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_TEXT, vcard)
        putExtra(Intent.EXTRA_SUBJECT, name)
        if (uri != null) {
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, "Share contact").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

internal fun openEmail(context: Context, address: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(address)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

internal fun openWhatsApp(context: Context, number: String) {
    val digits = number.filter { it.isDigit() || it == '+' }.trimStart('+')
    if (digits.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

internal fun formatCallTimestamp(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val pattern = when {
        time.toLocalDate() == today -> "h:mm a"
        time.year == today.year -> "d MMM, h:mm a"
        else -> "d MMM yyyy, h:mm a"
    }
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(time)
}

internal fun formatCallDuration(seconds: Long): String {
    if (seconds <= 0) return "0 s"
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return buildString {
        if (hours > 0) append("${hours} h ")
        if (minutes > 0 || hours > 0) append("${minutes} min ")
        append("${secs} s")
    }.trim()
}
