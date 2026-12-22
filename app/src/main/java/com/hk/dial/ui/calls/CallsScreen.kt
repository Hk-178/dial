package com.hk.dial.ui.calls

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import com.hk.dial.ui.components.DialText as Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.data.calllog.CallGroup
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.recordings.CallRecordingStore
import com.hk.dial.data.recordings.Recording
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.ui.keypad.T9Match
import com.hk.dial.util.normalizePhoneNumber
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioProgressView
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Space reserved for the floating dock so list content can scroll behind it. */
val DockClearance: Dp
    @Composable get() = 58.dp + 14.dp + 10.dp +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun CallsScreen(
    dialNumber: String = "",
    dialMatches: List<T9Match> = emptyList(),
    onDialPick: (T9Match) -> Unit = {},
    onDialInfo: (T9Match) -> Unit = {},
    onNoMatchAction: (String) -> Unit = {},
    onSelectionChanged: (com.hk.dial.ui.SelectionBarState) -> Unit = {},
    clearSelectionTick: Int = 0,
    onOpenSettings: () -> Unit = {},
    onOpenContact: (CallGroup, String?, String?) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    // Opening Recents acknowledges any missed-call notifications.
    LaunchedEffect(Unit) { com.hk.dial.telecom.CallNotifications.clearMissed(context) }
    val viewModel = remember { CallsViewModel(context) }
    DisposableEffect(viewModel) { onDispose { viewModel.clear() } }
    LaunchedEffect(viewModel) { viewModel.start() }

    val state = viewModel.state
    LaunchedEffect(clearSelectionTick) {
        if (clearSelectionTick > 0) viewModel.clearSelection()
    }
    BackHandler(enabled = state.selectedIds.isNotEmpty()) {
        viewModel.clearSelection()
    }
    val groups = remember(state) { viewModel.visibleGroups() }
    val sections = remember(groups) { buildCallSections(groups) }
    // Source of truth: live contacts from app-wide repository.
    val contacts by ContactsRepository.get(context).contacts.collectAsState(initial = emptyList())
    val contactPhotos = remember(contacts) {
        contacts.flatMap { contact ->
            val photo = contact.photoUri ?: return@flatMap emptyList()
            contact.numbers.map { normalizePhoneNumber(it) to photo }
        }.toMap()
    }
    val contactNames = remember(contacts) {
        contacts.flatMap { contact ->
            contact.numbers.map { normalizePhoneNumber(it) to contact.name }
        }.filter { it.second.isNotBlank() }.toMap()
    }
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= (listState.layoutInfo.totalItemsCount - 6).coerceAtLeast(0)
        }
    }
    LaunchedEffect(nearEnd, state.endReached, state.loading, state.query) {
        if (nearEnd) viewModel.loadMore()
    }

    var menuOpen by remember { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var searchPageOpen by rememberSaveable { mutableStateOf(false) }
    var showRecordings by rememberSaveable { mutableStateOf(false) }
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            showRecordings = true
        } else {
            Toast.makeText(context, "Storage permission is needed to list recordings", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(enabled = showRecordings) { showRecordings = false }

    LaunchedEffect(state.selectionMode, state.selectedIds.size) {
        onSelectionChanged(
            com.hk.dial.ui.SelectionBarState(
                active = state.selectionMode,
                count = state.selectedIds.size,
                onDelete = { if (state.selectedIds.isNotEmpty()) showDeleteConfirm = true },
            )
        )
    }

    Box(Modifier.fillMaxSize()) {
        Crossfade(
            targetState = when {
            searchPageOpen -> "search"
            dialNumber.isNotEmpty() -> "dial"
            else -> "list"
        },
        animationSpec = tween(200),
        label = "callsMode",
    ) { mode ->
        when (mode) {
            "search" -> CallSearchPage(
                onBack = { searchPageOpen = false },
                onContactClick = { number ->
                    searchPageOpen = false
                    placeCall(context, number)
                },
            )
            "dial" -> DialResultsPage(
                number = dialNumber,
                matches = dialMatches,
                onPick = onDialPick,
                onInfo = onDialInfo,
                onNoMatchAction = onNoMatchAction,
            )
            else -> Box {
                GlasmioPinnedListPage(
                    title = if (state.selectionMode) "${state.selectedIds.size} selected" else "Recents",
                    bottomPadding = DockClearance,
                    showScrollBar = false,
                    listState = listState,
                    verticalArrangement = Arrangement.Top,
                    actions = {
                        if (state.selectionMode) {
                            Text("Select all", color = LocalGlassColors.current.content, modifier = Modifier.clickable {
                                groups.forEach { if (it.key !in state.selectedIds) viewModel.toggleSelection(it) }
                                if (state.selectedIds.isEmpty()) groups.firstOrNull()?.let { viewModel.enterSelection(it) }
                            }.padding(horizontal = 8.dp, vertical = 8.dp))
                            Text("Cancel", color = LocalGlassColors.current.content, modifier = Modifier.clickable {
                                viewModel.clearSelection()
                                onSelectionChanged(com.hk.dial.ui.SelectionBarState())
                            }.padding(horizontal = 8.dp, vertical = 8.dp))
                        } else {
                            GlasmioMenu(
                                expanded = menuOpen,
                                onExpandedChange = { menuOpen = it },
                                itemCount = 4,
                                anchor = { open ->
                                    GlasmioIconButton(onClick = open) {
                                        SfIcon("ellipsis", contentDescription = "More options", size = 18.dp)
                                    }
                                },
                            ) { _, close ->
                                GlasmioMenuItem("Select", { close(); if (groups.isNotEmpty()) viewModel.enterSelection(groups.first()) }, systemName = "checkmark.circle")
                                GlasmioMenuItem(
                                    "Call recordings",
                                    {
                                        close()
                                        if (CallRecordingStore.hasStoragePermission(context)) {
                                            showRecordings = true
                                        } else {
                                            Toast.makeText(context, "Storage permission is needed to list recordings", Toast.LENGTH_SHORT).show()
                                            storageLauncher.launch(CallRecordingStore.storagePermissions().first())
                                        }
                                    },
                                    systemName = "mic.fill",
                                )
                                GlasmioMenuItem("Delete call history", { close(); /* V4b */ }, systemName = "trash", destructive = true)
                                GlasmioMenuItem("Settings", { close(); onOpenSettings() }, systemName = "gearshape")
                            }
                        }
                    },
                ) {
                    if (!state.selectionMode) {
                        item(key = "filter") {
                            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                GlasmioSegmentedControl(
                                    items = listOf(false to "All", true to "Missed"),
                                    selected = state.missedOnly,
                                    onSelected = { viewModel.setMissedOnly(it) },
                                    modifier = Modifier.width(170.dp),
                                    height = 34.dp,
                                )
                            }
                        }
                    }
                    when {
                        groups.isEmpty() && !state.loading -> {
                            item(key = "empty") {
                                GlasmioContentUnavailableView(
                                    GlasmioContentUnavailableConfiguration.empty(
                                        text = if (state.missedOnly) "No missed calls" else "No calls yet",
                                        secondaryText = "Your call history will appear here.",
                                        systemName = "phone",
                                    ),
                                )
                            }
                        }
                        else -> {
                            items(
                                items = sections,
                                key = { "callSection_${it.key}" },
                                contentType = { "callSection" },
                            ) { section ->
                                Column {
                                    Text(
                                        text = section.label,
                                        style = IosTypography.caption1,
                                        color = LocalGlassColors.current.secondaryContent,
                                        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 6.dp),
                                    )
                                    GlasmioGroupedList {
                                        section.groups.forEachIndexed { index, group ->
                                            CallRow(
                                                group = group,
                                                showTopSeparator = index > 0,
                                                resolvedPhotoUri = contactPhotos[normalizePhoneNumber(group.number)],
                                                resolvedName = contactNames[normalizePhoneNumber(group.number)],
                                                selected = group.key in state.selectedIds,
                                                selectionMode = state.selectionMode,
                                                onClick = {
                                                    if (state.selectionMode) viewModel.toggleSelection(group)
                                                    else placeCall(context, group.number)
                                                },
                                                onLongClick = {
                                                    if (!state.selectionMode) viewModel.enterSelection(group)
                                                    else viewModel.toggleSelection(group)
                                                },
                                                onInfoClick = {
                                                    onOpenContact(group, contactPhotos[normalizePhoneNumber(group.number)], contactNames[normalizePhoneNumber(group.number)])
                                                },
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }

                GlasmioAlertDialog(
                    visible = showDeleteConfirm,
                    title = "Delete selected calls?",
                    onDismissRequest = { showDeleteConfirm = false },
                    buttons = listOf(
                        GlasmioAlertButtonSpec(
                            "Cancel",
                            onClick = { showDeleteConfirm = false },
                            role = GlasmioAlertButtonRole.Cancel,
                        ),
                        GlasmioAlertButtonSpec(
                            "Delete",
                            onClick = {
                                showDeleteConfirm = false
                                viewModel.deleteSelected()
                            },
                            role = GlasmioAlertButtonRole.Destructive,
                        ),
                    ),
                )
            }
        }
        }
        AnimatedVisibility(
            visible = showRecordings,
            enter = slideInHorizontally { it } + fadeIn(tween(240)),
            exit = slideOutHorizontally { it } + fadeOut(tween(200)),
        ) {
            RecordingsPage(onClose = { showRecordings = false })
        }
    }
}

@Composable
private fun DialResultsPage(
    number: String,
    matches: List<T9Match>,
    onPick: (T9Match) -> Unit,
    onInfo: (T9Match) -> Unit,
    onNoMatchAction: (String) -> Unit,
) {
    val colors = LocalGlassColors.current
    val formatted = remember(number) { formatDialNumber(number) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 72.dp, bottom = DockClearance + 16.dp),
    ) {
        item(key = "typedNumber") {
            Text(
                text = formatted,
                style = IosTypography.largeTitle.copy(fontSize = 40.sp, fontWeight = FontWeight.Light),
                color = colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                maxLines = 2,
            )
        }

        if (matches.isNotEmpty()) {
            items(matches, key = { it.contact.id.toString() + "|" + it.number }) { match ->
                DialMatchRow(match = match, onClick = { onPick(match) }, onInfo = { onInfo(match) })
            }
        } else {
            item(key = "video") {
                NoMatchActionRow(icon = "video", label = "Video", onClick = { onNoMatchAction("video") })
                Spacer(Modifier.height(10.dp))
            }
            item(key = "new") {
                NoMatchActionRow(icon = "person.badge.plus", label = "New contact", onClick = { onNoMatchAction("new") })
                Spacer(Modifier.height(10.dp))
            }
            item(key = "add") {
                NoMatchActionRow(icon = "person.crop.circle.badge.plus", label = "Add to existing contact", onClick = { onNoMatchAction("add") })
            }
        }
    }
}

@Composable
private fun DialMatchRow(
    match: T9Match,
    onClick: () -> Unit,
    onInfo: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(name = match.contact.name, number = match.number, photoUri = match.contact.photoUri, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = match.contact.name,
                style = IosTypography.body,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = match.number,
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            maxLines = 1,
        )
        Box(modifier = Modifier.size(32.dp).clickable(onClick = onInfo), contentAlignment = Alignment.Center) {
            SfIcon("info.circle", contentDescription = "Contact details", size = 20.dp, tint = colors.secondaryContent)
        }
    }
}

@Composable
private fun NoMatchActionRow(
    icon: String,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(colors.elevatedBackground, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(icon, contentDescription = null, size = 20.dp, tint = colors.content)
        Spacer(Modifier.width(14.dp))
        Text(label, style = IosTypography.body, color = colors.content, modifier = Modifier.weight(1f))
        SfIcon("chevron.right", contentDescription = null, size = 14.dp, tint = colors.secondaryContent)
    }
}

@Composable
private fun CallSearchPage(
    onBack: () -> Unit,
    onContactClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val contacts by ContactsRepository.get(context).contacts.collectAsState(initial = emptyList())
    val loaded = true

    val filtered = remember(query, contacts) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else contacts.filter { contact ->
            contact.name.contains(q, ignoreCase = true) ||
                contact.numbers.any { it.contains(q) || normalizePhoneNumber(it).contains(normalizePhoneNumber(q)) }
        }.take(100)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(colors.elevatedBackground, RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SfIcon("magnifyingglass", contentDescription = null, size = 16.dp, tint = colors.secondaryContent)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search contacts", style = IosTypography.body, color = colors.tertiaryContent)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = IosTypography.body.copy(color = colors.content),
                        cursorBrush = SolidColor(DialGreen),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    GlasmioIconButton(onClick = { query = "" }, size = 28.dp) {
                        SfIcon("xmark.circle.fill", contentDescription = "Clear", size = 16.dp, tint = colors.secondaryContent)
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Cancel",
                style = IosTypography.body,
                color = colors.content,
                modifier = Modifier.clickable(onClick = onBack),
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "${contacts.size} contacts",
            style = IosTypography.subheadline,
            color = colors.secondaryContent,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))

        when {
            !loaded -> {}
            query.isNotBlank() && filtered.isEmpty() -> {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SfIcon("magnifyingglass", contentDescription = null, size = 72.dp, tint = colors.secondaryContent.copy(alpha = 0.45f))
                        Spacer(Modifier.height(14.dp))
                        Text("No results", style = IosTypography.title3, color = colors.secondaryContent)
                    }
                }
            }
            query.isNotBlank() -> {
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = DockClearance)) {
                    items(filtered, key = { it.id }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .clickable { onContactClick(contact.numbers.firstOrNull().orEmpty()) }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ContactAvatar(name = contact.name, number = contact.numbers.firstOrNull().orEmpty(), photoUri = contact.photoUri, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = highlightMatch(contact.name, query),
                                style = IosTypography.body,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            else -> {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun highlightMatch(name: String, query: String) = buildAnnotatedString {
    append(name)
    val q = query.trim()
    if (q.isEmpty()) return@buildAnnotatedString
    val lower = name.lowercase(Locale.getDefault())
    val needle = q.lowercase(Locale.getDefault())
    var start = lower.indexOf(needle)
    while (start >= 0) {
        addStyle(SpanStyle(color = DialGreen, fontWeight = FontWeight.SemiBold), start, (start + needle.length).coerceAtMost(name.length))
        start = lower.indexOf(needle, start + needle.length)
    }
}

private fun formatDialNumber(raw: String): String {
    val country = Locale.getDefault().country.ifBlank { "US" }
    val formatted = runCatching {
        android.telephony.PhoneNumberUtils.formatNumber(raw, country)
    }.getOrNull()
    return formatted?.takeIf { it.isNotBlank() } ?: raw
}

private fun placeCall(context: Context, number: String) {
    val clean = number.trim()
    if (clean.isBlank()) return
    LastDialed.number = clean
    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(clean)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val started = runCatching { context.startActivity(intent) }.isSuccess
    if (!started) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

private data class CallSection(val key: String, val label: String, val groups: List<CallGroup>)

/** One grouped card per day, mirroring the Contacts alphabet sections. */
private fun buildCallSections(groups: List<CallGroup>): List<CallSection> {
    if (groups.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val thisYear = DateTimeFormatter.ofPattern("d MMM")
    val older = DateTimeFormatter.ofPattern("d MMM yyyy")
    val byDay = linkedMapOf<LocalDate, MutableList<CallGroup>>()
    groups.forEach { group ->
        val day = Instant.ofEpochMilli(group.date).atZone(zone).toLocalDate()
        byDay.getOrPut(day) { mutableListOf() } += group
    }
    return byDay.map { (day, dayGroups) ->
        val label = when (day) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> if (day.year == today.year) thisYear.format(day) else older.format(day)
        }
        CallSection(key = day.toString(), label = label, groups = dayGroups)
    }
}

/** Sliding subpage for app-owned call recordings. One row expands into playback controls. */
@Composable
private fun RecordingsPage(onClose: () -> Unit) {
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
                            total = (item.durationMillis / 1000L).toInt(),
                            showTopSeparator = index > 0,
                            onToggle = { expanded = if (expanded == item.uri) null else item.uri },
                            onPlay = { play(item) },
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
private fun RecordingRow(
    recording: Recording,
    expanded: Boolean,
    isPlaying: Boolean,
    progress: Float,
    elapsed: Int,
    total: Int,
    showTopSeparator: Boolean,
    onToggle: () -> Unit,
    onPlay: () -> Unit,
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
            GlasmioProgressView(
                progress = progress,
                modifier = Modifier.fillMaxWidth(),
                animated = false,
                progressTintColor = DialGreen,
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
                GlasmioIconButton(onClick = onDelete) {
                    SfIcon("trash", contentDescription = "Delete recording", size = 20.dp, tint = DialCoral)
                }
            }
        }
    }
}

private fun formatRecordingTime(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}
