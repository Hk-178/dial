package com.hk.dial.ui.calls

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.data.calllog.CallGroup
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor
import com.hk.dial.data.recordings.CallRecordingStore
import com.hk.dial.data.recordings.Recording
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.ui.keypad.T9Match
import com.hk.dial.ui.keypad.placeCall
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
    LaunchedEffect(Unit) {
        com.hk.dial.telecom.CallNotifications.clearMissed(context)
        com.hk.dial.data.calllog.CallLogRepository.get(context).markMissedNewAsRead()
    }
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
    // Source of truth: the shared number directory (contacts + call log, matched by number).
    val directory by NumberDirectory.get(context).snapshot.collectAsState()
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
    var showDeleteAllConfirm by rememberSaveable { mutableStateOf(false) }
    var showRecordings by rememberSaveable { mutableStateOf(false) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var showBlocked by rememberSaveable { mutableStateOf(false) }
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            showRecordings = true
        } else {
            Toast.makeText(context, "Storage permission is needed to list recordings", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(enabled = showRecordings) { showRecordings = false }
    BackHandler(enabled = showTrash) { showTrash = false }
    BackHandler(enabled = showBlocked) { showBlocked = false }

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
            dialNumber.isNotEmpty() -> "dial"
            else -> "list"
        },
        animationSpec = tween(200),
        label = "callsMode",
    ) { mode ->
        when (mode) {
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
                                itemCount = 6,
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
                                GlasmioMenuItem("Blocked numbers", { close(); showBlocked = true }, systemName = "hand.raised")
                                GlasmioMenuItem("Trash", { close(); showTrash = true }, systemName = "trash")
                                GlasmioMenuItem("Delete call history", { close(); showDeleteAllConfirm = true }, systemName = "trash", destructive = true)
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
                                            val identity = directory.identityFor(group.number, group.countryIso)
                                            CallRow(
                                                group = group,
                                                showTopSeparator = index > 0,
                                                resolvedPhotoUri = identity.photoUri,
                                                resolvedName = identity.name,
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
                                                    onOpenContact(group, identity.photoUri, identity.name)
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
                    visible = showDeleteAllConfirm,
                    title = "Delete call history?",
                    message = "Every call log entry will be deleted. This cannot be undone.",
                    onDismissRequest = { showDeleteAllConfirm = false },
                    buttons = listOf(
                        GlasmioAlertButtonSpec(
                            "Cancel",
                            onClick = { showDeleteAllConfirm = false },
                            role = GlasmioAlertButtonRole.Cancel,
                        ),
                        GlasmioAlertButtonSpec(
                            "Delete",
                            onClick = {
                                showDeleteAllConfirm = false
                                viewModel.deleteAllHistory()
                                com.hk.dial.telecom.CallNotifications.clearMissed(context)
                            },
                            role = GlasmioAlertButtonRole.Destructive,
                        ),
                    ),
                )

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
        AnimatedVisibility(
            visible = showTrash,
            enter = slideInHorizontally { it } + fadeIn(tween(240)),
            exit = slideOutHorizontally { it } + fadeOut(tween(200)),
        ) {
            com.hk.dial.ui.detail.TrashScreen(onClose = { showTrash = false })
        }
        AnimatedVisibility(
            visible = showBlocked,
            enter = slideInHorizontally { it } + fadeIn(tween(240)),
            exit = slideOutHorizontally { it } + fadeOut(tween(200)),
        ) {
            com.hk.dial.ui.detail.BlockedNumbersPage(onClose = { showBlocked = false })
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
