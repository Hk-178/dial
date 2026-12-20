package com.hk.dial.ui.calls

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialCoral
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage

/** Space reserved for the floating dock so list content can scroll behind it. */
val DockClearance: Dp
    @Composable get() = 58.dp + 14.dp + 10.dp +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun CallsScreen() {
    val context = LocalContext.current
    val viewModel = remember { CallsViewModel(context) }
    DisposableEffect(viewModel) { onDispose { viewModel.clear() } }
    LaunchedEffect(viewModel) { viewModel.start() }

    val state = viewModel.state
    val groups = remember(state) { viewModel.visibleGroups() }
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

    Box {
        GlasmioPinnedListPage(
            title = if (state.selectionMode) "${state.selectedIds.size} selected" else "Calls",
            bottomPadding = DockClearance,
            showScrollBar = false,
            listState = listState,
            actions = {
                if (state.selectionMode) {
                    GlasmioIconButton(onClick = { showDeleteConfirm = true }, enabled = state.selectedIds.isNotEmpty()) {
                        SfIcon("trash", contentDescription = "Delete", size = 18.dp, tint = DialCoral)
                    }
                    Spacer(Modifier.width(6.dp))
                    GlasmioIconButton(onClick = { viewModel.clearSelection() }) {
                        SfIcon("xmark", contentDescription = "Cancel selection", size = 16.dp, tint = LocalGlassColors.current.content)
                    }
                } else {
                    GlasmioSegmentedControl(
                        items = listOf(false to "All", true to "Missed"),
                        selected = state.missedOnly,
                        onSelected = { viewModel.setMissedOnly(it) },
                        modifier = Modifier.width(150.dp),
                        height = 34.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    GlasmioIconButton(onClick = {
                        if (state.searchOpen) viewModel.closeSearch() else viewModel.openSearch()
                    }) {
                        SfIcon("magnifyingglass", contentDescription = "Search calls", size = 18.dp)
                    }
                    Spacer(Modifier.width(6.dp))
                    GlasmioMenu(
                        expanded = menuOpen,
                        onExpandedChange = { menuOpen = it },
                        itemCount = 3,
                        anchor = { open ->
                            GlasmioIconButton(onClick = open) {
                                SfIcon("ellipsis", contentDescription = "More options", size = 18.dp)
                            }
                        },
                    ) { _, close ->
                        GlasmioMenuItem("Select", { close(); if (groups.isNotEmpty()) viewModel.enterSelection(groups.first()) }, systemName = "checkmark.circle")
                        GlasmioMenuItem("Block & filter", { close() }, systemName = "hand.raised")
                        GlasmioMenuItem("Settings", { close() }, systemName = "gearshape")
                    }
                }
            },
        ) {
            if (state.searchOpen) {
                item(key = "search") {
                    SearchField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        onClear = viewModel::closeSearch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    )
                }
            }

            when {
                groups.isEmpty() && !state.loading -> {
                    item(key = "empty") {
                        GlasmioContentUnavailableView(
                            GlasmioContentUnavailableConfiguration.empty(
                                text = if (state.missedOnly) "No missed calls" else "No calls yet",
                                secondaryText = if (state.query.isNotBlank()) "Try a different name or number."
                                else "Your call history will appear here.",
                                systemName = "phone",
                            ),
                        )
                    }
                }
                else -> {
                    itemsIndexed(groups, key = { _, item -> item.key }) { index, group ->
                        Column {
                            CallRow(
                                group = group,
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
                                    // Contact detail is M5; open the dialer sheet context later.
                                    // For now, place the call details nowhere destructive.
                                },
                            )
                            if (index < groups.lastIndex) {
                                Row(Modifier.fillMaxWidth()) {
                                    Spacer(Modifier.width(72.dp))
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(0.5.dp)
                                            .background(LocalGlassColors.current.separator)
                                    )
                                }
                            }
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

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = modifier
            .height(44.dp)
            .background(colors.elevatedBackground, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon("magnifyingglass", contentDescription = null, size = 16.dp, tint = colors.secondaryContent)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text("Search name or number", style = IosTypography.body, color = colors.tertiaryContent)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = IosTypography.body.copy(color = colors.content),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            GlasmioIconButton(onClick = { onValueChange("") }, size = 28.dp) {
                SfIcon("xmark.circle.fill", contentDescription = "Clear", size = 16.dp, tint = colors.secondaryContent)
            }
        } else {
            Spacer(Modifier.width(4.dp))
        }
    }
}

private fun placeCall(context: android.content.Context, number: String) {
    val clean = number.trim()
    if (clean.isBlank()) return
    LastDialed.number = clean
    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(clean)}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
