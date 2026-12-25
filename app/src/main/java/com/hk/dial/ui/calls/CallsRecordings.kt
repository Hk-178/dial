package com.hk.dial.ui.calls

import com.hk.dial.ui.components.DialText as Text
import android.media.MediaPlayer
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.recordings.CallRecordingStore
import com.hk.dial.data.recordings.Recording
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioProgressView
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sliding subpage for app-owned call recordings. One row expands into playback controls. */
@Composable
internal fun RecordingsPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var recordings by remember { mutableStateOf<List<Recording>>(emptyList()) }
    var expanded by remember { mutableStateOf<Uri?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingUri by remember { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var playerDuration by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<Recording?>(null) }

    fun reload() {
        recordings = CallRecordingStore.list(context)
    }

    LaunchedEffect(Unit) { reload() }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.stop() }
            runCatching { player?.release() }
        }
    }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            position = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            delay(200)
        }
    }

    fun play(item: Recording) {
        val existing = player
        if (playingUri == item.uri && existing != null) {
            if (isPlaying) {
                runCatching { existing.pause() }
                position = runCatching { existing.currentPosition }.getOrDefault(position)
                isPlaying = false
                return
            }
            // Paused or completed: resume/replay on the same player.
            val ended = playerDuration > 0 && position >= playerDuration - 50
            if (ended) {
                runCatching { existing.seekTo(0) }
                position = 0
            }
            val resumed = runCatching {
                existing.start()
                isPlaying = true
            }
            if (resumed.isSuccess) return
            // Fall through to recreate if resume failed.
        }
        runCatching { player?.stop() }
        runCatching { player?.release() }
        val media = MediaPlayer()
        player = media
        playingUri = item.uri
        position = 0
        playerDuration = item.durationMillis.toInt().coerceAtLeast(1)
        isPlaying = false
        val started = runCatching {
            media.setDataSource(context, item.uri)
            media.setOnPreparedListener { prepared ->
                playerDuration = prepared.duration.coerceAtLeast(1)
                prepared.start()
                isPlaying = true
            }
            media.setOnCompletionListener {
                isPlaying = false
                position = 0
                runCatching { media.seekTo(0) }
            }
            media.prepareAsync()
        }
        if (started.isFailure) {
            Toast.makeText(context, "Could not play recording", Toast.LENGTH_SHORT).show()
        }
    }

    fun seek(item: Recording, fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        val existing = player
        if (playingUri == item.uri && existing != null) {
            val dur = runCatching { existing.duration }.getOrDefault(playerDuration).coerceAtLeast(1)
            val target = (dur * f).toInt()
            runCatching { existing.seekTo(target) }
            position = target
            if (!isPlaying) {
                // Keep paused; user can press play. But if it was completed, stay paused at seek point.
            }
            return
        }
        // Not active: start this recording and seek when prepared.
        runCatching { player?.stop() }
        runCatching { player?.release() }
        val media = MediaPlayer()
        player = media
        playingUri = item.uri
        position = 0
        playerDuration = item.durationMillis.toInt().coerceAtLeast(1)
        isPlaying = false
        val started = runCatching {
            media.setDataSource(context, item.uri)
            media.setOnPreparedListener { prepared ->
                playerDuration = prepared.duration.coerceAtLeast(1)
                val target = (playerDuration * f).toInt()
                runCatching { prepared.seekTo(target) }
                position = target
                prepared.start()
                isPlaying = true
            }
            media.setOnCompletionListener {
                isPlaying = false
                position = 0
                runCatching { media.seekTo(0) }
            }
            media.prepareAsync()
        }
        if (started.isFailure) {
            Toast.makeText(context, "Could not play recording", Toast.LENGTH_SHORT).show()
        }
    }

    fun delete(item: Recording) {
        if (playingUri == item.uri) {
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
            playingUri = null
            isPlaying = false
        }
        CallRecordingStore.delete(context, item.uri)
        if (expanded == item.uri) expanded = null
        reload()
        Toast.makeText(context, "Recording deleted", Toast.LENGTH_SHORT).show()
    }

    fun share(item: Recording) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mp4"
            putExtra(Intent.EXTRA_STREAM, item.uri)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "Could not share recording", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            Text("Call recordings", style = IosTypography.title2, color = colors.content)
        }

        if (recordings.isEmpty()) {
            GlasmioContentUnavailableView(
                GlasmioContentUnavailableConfiguration.empty(
                    text = "No recordings yet",
                    secondaryText = "Tap Record during a call to save it here.",
                    systemName = "mic",
                ),
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                GlasmioGroupedList {
                    recordings.forEachIndexed { index, item ->
                        RecordingRow(
                            recording = item,
                            expanded = expanded == item.uri,
                            isPlaying = playingUri == item.uri && isPlaying,
                            progress = if (playingUri == item.uri && playerDuration > 0) {
                                position.toFloat() / playerDuration
                            } else {
                                0f
                            },
                            elapsed = if (playingUri == item.uri) position / 1000 else 0,
                            total = if (playingUri == item.uri && playerDuration > 0) playerDuration / 1000 else (item.durationMillis / 1000L).toInt(),
                            showTopSeparator = index > 0,
                            onToggle = { expanded = if (expanded == item.uri) null else item.uri },
                            onPlay = { play(item) },
                            onSeek = { seek(item, it) },
                            onShare = { share(item) },
                            onDelete = { pendingDelete = item },
                        )
                    }
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = pendingDelete != null,
        title = "Delete recording?",
        message = "This recording will be deleted.",
        onDismissRequest = { pendingDelete = null },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = { pendingDelete = null },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Delete",
                onClick = {
                    pendingDelete?.let { delete(it) }
                    pendingDelete = null
                },
                role = GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )
}

@Composable
internal fun RecordingRow(
    recording: Recording,
    expanded: Boolean,
    isPlaying: Boolean,
    progress: Float,
    elapsed: Int,
    total: Int,
    showTopSeparator: Boolean,
    onToggle: () -> Unit,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val date = remember(recording.dateMillis) {
        runCatching {
            SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(recording.dateMillis))
        }.getOrDefault("Recording")
    }
    val size = if (recording.sizeBytes >= 1024 * 1024) {
        String.format(Locale.getDefault(), "%.1f MB", recording.sizeBytes / (1024f * 1024f))
    } else {
        "${maxOf(1L, recording.sizeBytes / 1024L)} KB"
    }

    GlasmioListRow(
        title = recording.title,
        subtitle = "${formatRecordingTime(total)} · $date · $size",
        systemName = "mic.fill",
        showTopSeparator = showTopSeparator,
        onClick = onToggle,
        trailing = {
            SfIcon(
                if (expanded) "chevron.up" else "chevron.down",
                contentDescription = null,
                size = 16.dp,
                tint = colors.secondaryContent,
            )
        },
    )
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(tween(180)),
        exit = shrinkVertically() + fadeOut(tween(140)),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            RecordingSeekBar(
                progress = progress,
                onSeek = onSeek,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatRecordingTime(elapsed), style = IosTypography.footnote, color = colors.secondaryContent)
                Text(" / ${formatRecordingTime(total)}", style = IosTypography.footnote, color = colors.secondaryContent)
                Spacer(Modifier.weight(1f))
                GlasmioIconButton(onClick = onPlay) {
                    SfIcon(
                        if (isPlaying) "pause.fill" else "play.fill",
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        size = 20.dp,
                        tint = if (isPlaying) DialGreen else colors.content,
                    )
                }
                Spacer(Modifier.width(8.dp))
                GlasmioIconButton(onClick = onShare) {
                    SfIcon("square.and.arrow.up", contentDescription = "Share recording", size = 20.dp, tint = colors.content)
                }
                Spacer(Modifier.width(8.dp))
                GlasmioIconButton(onClick = onDelete) {
                    SfIcon("trash", contentDescription = "Delete recording", size = 20.dp, tint = DialCoral)
                }
            }
        }
    }
}

@Composable
private fun RecordingSeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val p = progress.coerceIn(0f, 1f)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .height(28.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    onSeek((down.position.x / w).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        onSeek((change.position.x / w).coerceIn(0f, 1f))
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(colors.separator.copy(alpha = 0.45f), CircleShape)
        )
        Box(
            Modifier
                .fillMaxWidth(p)
                .height(4.dp)
                .background(DialGreen, CircleShape)
        )
        val thumbX = (maxWidth * p) - 7.dp
        Box(
            Modifier
                .padding(start = if (thumbX < 0.dp) 0.dp else thumbX)
                .size(14.dp)
                .background(Color.White, CircleShape)
        )
    }
}

internal fun formatRecordingTime(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}
