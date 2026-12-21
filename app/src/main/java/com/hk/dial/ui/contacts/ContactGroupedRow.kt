@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.contacts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.ui.components.SelectionDot
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioContextualAction
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeActions
import io.github.neoruaa.glasmio.ui.GlasmioSwipeActionsConfiguration
import io.github.neoruaa.glasmio.ui.GlasmioSwipeActionsState

/** Grouped contact row shared by Contacts and Favourites. */
@Composable
fun ContactGroupedRow(
    contact: Contact,
    showTopSeparator: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    swipeState: GlasmioSwipeActionsState,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    onToggle: () -> Unit,
    onEnterSelection: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val selectedBackground by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "contactRowSelection",
    )
    GlasmioListSwipeActions(
        state = swipeState,
        trailingSwipeActions = GlasmioSwipeActionsConfiguration(
            listOf(
                GlasmioContextualAction(
                    title = "Call",
                    systemName = "phone.fill",
                    backgroundColor = DialGreen,
                ) { onCall() },
            ),
        ),
    ) {
        GlasmioListRow(
            title = contact.name,
            subtitle = contact.numbers.firstOrNull().orEmpty(),
            showTopSeparator = showTopSeparator,
            leading = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(
                        visible = selectionMode,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            expandHorizontally(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow), expandFrom = Alignment.Start),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMediumLow)) +
                            shrinkHorizontally(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow), shrinkTowards = Alignment.Start),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SelectionDot(selected = selected)
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                    ContactAvatar(
                        name = contact.name,
                        number = contact.numbers.firstOrNull().orEmpty(),
                        photoUri = contact.photoUri,
                        size = 40.dp,
                    )
                }
            },
            modifier = Modifier
                .background(selectedBackground)
                .combinedClickable(
                    onClick = { if (selectionMode) onToggle() else onOpen() },
                    onLongClick = { if (!selectionMode) onEnterSelection() },
                ),
        )
    }
}
