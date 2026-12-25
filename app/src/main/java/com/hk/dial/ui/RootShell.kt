package com.hk.dial.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.Contact
import com.hk.dial.ui.calls.CallsScreen
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.ui.call.CallScreen
import com.hk.dial.ui.components.GlassPillBar
import com.hk.dial.ui.components.GlassPillBarItem

import com.hk.dial.ui.contacts.ContactsScreen
import com.hk.dial.ui.favourites.FavouritesScreen
import com.hk.dial.ui.keypad.KeypadScreen
import com.hk.dial.ui.settings.SettingsScreen
import com.hk.dial.ui.detail.ContactDetailArgs
import com.hk.dial.ui.detail.ContactDetailScreen
import com.hk.dial.ui.detail.CallDetail
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import com.hk.dial.ui.scale.PerfMode
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hk.dial.ui.components.DialText
import com.hk.dial.telecom.CallNotifications
import com.hk.dial.data.calllog.CallLogRepository
import androidx.compose.runtime.collectAsState
import io.github.neoruaa.glasmio.ui.GlasmioBarButtonItemBadge
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

enum class DialTab(val label: String, val symbol: SfSymbol, val selectedSymbol: SfSymbol) {
    Favourites("Favourites", SfSymbol.Star, SfSymbol.StarFilled),
    Recents("Recents", SfSymbol.Clock, SfSymbol.ClockFilled),
    Contacts("Contacts", SfSymbol.Person2, SfSymbol.Person2Filled),
    Keypad("Keypad", SfSymbol.CircleGrid3x3, SfSymbol.CircleGrid3x3Filled),
}

data class SelectionBarState(
    val active: Boolean = false,
    val count: Int = 0,
    val canFavourite: Boolean = false,
    val favouriteLabel: String = "Favourite",
    val favouriteIcon: String = "star",
    val onFavourite: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

private const val PREFS = "dial_prefs"
private const val KEY_LAST_TAB = "last_tab"

@Composable
fun RootShell(
    openRecentsRequest: MutableState<Boolean>? = null,
    keypadNumberRequest: MutableState<String?>? = null,
) {
    val context = LocalContext.current
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        com.hk.dial.data.contacts.ContactsRepository.get(context).requestRefresh()
        com.hk.dial.data.calllog.CallLogRepository.get(context).requestRefresh()
    }
    var tab by rememberSaveable { mutableStateOf(DialTab.Keypad) }
    // One-time prompt when the OS hasn't granted full-screen intent access.
    val callPrefs = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE) }
    var showFullScreenPrompt by remember {
        mutableStateOf(
            !CallNotifications.canUseFullScreenIntent(context) &&
                !callPrefs.getBoolean("full_screen_prompt_shown", false),
        )
    }
    LaunchedEffect(openRecentsRequest?.value) {
        if (openRecentsRequest?.value == true) {
            tab = DialTab.Recents
            com.hk.dial.telecom.CallNotifications.clearMissed(context)
            openRecentsRequest.value = false
        }
    }
    var contactsSearchPrefill by remember { mutableStateOf<String?>(null) }
    var keypadPrefill by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(keypadNumberRequest?.value) {
        val number = keypadNumberRequest?.value
        if (!number.isNullOrBlank()) {
            keypadPrefill = number
            tab = DialTab.Keypad
            keypadNumberRequest.value = null
        }
    }
    var selection by remember { mutableStateOf(SelectionBarState()) }
    var clearSelectionTick by remember { mutableStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<ContactDetailArgs?>(null) }
    val contentBackdrop = rememberLayerBackdrop()

    fun selectTab(next: DialTab) {
        if (selection.active) return
        tab = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_TAB, next.name).apply()
    }

    BackHandler(enabled = detail != null || showSettings || selection.active || tab != DialTab.Keypad) {
        when {
            detail != null -> detail = null
            showSettings -> showSettings = false
            selection.active -> { selection = SelectionBarState(); clearSelectionTick++ }
            tab != DialTab.Keypad -> tab = DialTab.Keypad
        }
    }

    val callLogRepo = remember { CallLogRepository.get(context) }
    val missedNewCount by callLogRepo.missedNewCount.collectAsState()
    LaunchedEffect(tab) {
        if (tab == DialTab.Recents) {
            callLogRepo.markMissedNewAsRead()
        }
    }
    val compactProgress = remember { mutableStateOf(0f) }
    val tabItems = remember(tab, missedNewCount) {
        DialTab.entries.map {
            val badge = if (it == DialTab.Recents && missedNewCount > 0) {
                GlasmioBarButtonItemBadge.badgeWithCount(missedNewCount)
            } else null
            GlasmioTabItem(
                key = it,
                label = it.label,
                symbol = if (it == tab) it.selectedSymbol else it.symbol,
                badge = badge,
            )
        }
    }

    val colors = LocalGlassColors.current
    val gpuMode = PerfMode.effective
    val reduceEffects = gpuMode.disableBackdropCapture
    val tabStateHolder = rememberSaveableStateHolder()
    GlasmioBackdropHost(
        sampledColor = Color.Black,
        modifier = Modifier.fillMaxSize(),
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .then(if (reduceEffects) Modifier else Modifier.layerBackdrop(contentBackdrop)),
                ) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            // Direction follows the navbar order; any jump is a single slide.
                            val forward = targetState.ordinal >= initialState.ordinal
                            val duration = when {
                                gpuMode.minimalAnimations -> 0
                                gpuMode.shortTransitions -> 120
                                else -> 250
                            }
                            val easing = LinearOutSlowInEasing
                            (slideInHorizontally(
                                animationSpec = tween(duration, easing = easing),
                                initialOffsetX = { fullWidth -> if (forward) fullWidth else -fullWidth },
                            ) + fadeIn(tween(duration, easing = easing))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = tween(duration, easing = easing),
                                    targetOffsetX = { fullWidth -> if (forward) -fullWidth else fullWidth },
                                ) + fadeOut(tween(duration, easing = easing)))
                        },
                        label = "rootTab",
                    ) { current ->
                        tabStateHolder.SaveableStateProvider(current.name) {
                        when (current) {
                            DialTab.Favourites -> FavouritesScreen(
                                onSelectionChanged = { selection = it },
                                clearSelectionTick = clearSelectionTick,
                                onOpenContact = { contact -> detail = contact.toDetailArgs() },
                            )
                            DialTab.Recents -> CallsScreen(
                                onSelectionChanged = { selection = it },
                                clearSelectionTick = clearSelectionTick,
                                onOpenSettings = { showSettings = true },
                                onOpenContact = { group, _, _ ->
                                    detail = ContactDetailArgs(
                                        number = group.number,
                                        call = CallDetail(
                                            label = when {
                                                group.isMissed -> "Missed call"
                                                group.isOutgoing -> "Outgoing call"
                                                else -> "Incoming call"
                                            },
                                            date = group.date,
                                            duration = group.duration,
                                            count = group.count,
                                            entryIds = group.entryIds,
                                            countryIso = group.countryIso,
                                        ),
                                    )
                                },
                            )
                            DialTab.Contacts -> ContactsScreen(
                                prefillQuery = contactsSearchPrefill,
                                onPrefillConsumed = { contactsSearchPrefill = null },
                                onSelectionChanged = { selection = it },
                                clearSelectionTick = clearSelectionTick,
                                onOpenContact = { contact -> detail = contact.toDetailArgs() },
                            )
                            DialTab.Keypad -> KeypadScreen(
                                onOpenContactsSearch = { query ->
                                    contactsSearchPrefill = query
                                    selectTab(DialTab.Contacts)
                                },
                                onAddContact = { number ->
                                    // A saved number opens its info page; only an
                                    // unknown number opens the new-contact editor.
                                    val saved = com.hk.dial.data.directory.NumberDirectory.get(context)
                                        .snapshot.value
                                        .contactFor(number, com.hk.dial.util.phoneCountryIso(context))
                                    detail = if (saved != null) {
                                        ContactDetailArgs(contactId = saved.id, number = number)
                                    } else {
                                        ContactDetailArgs(number = number, startEditing = true)
                                    }
                                },
                                // Tapping a suggestion opens the contact's info page.
                                onOpenContact = { contactId, number ->
                                    detail = ContactDetailArgs(contactId = contactId, number = number)
                                },
                                prefillNumber = keypadPrefill,
                                onPrefillConsumed = { keypadPrefill = null },
                            )
                        }
                        }
                    }

                    // Bottom fade lives inside the sampled content layer: it both dims the
                    // page edge and gives the navigation glass a dark source plane instead
                    // of the bright keypad keys / green call button.
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(160.dp)
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color.Black.copy(alpha = 0.45f),
                                    1f to Color.Black.copy(alpha = 0.92f),
                                )
                            )
                    )
                }

                AnimatedContent(
                    targetState = selection.active && tab != DialTab.Keypad,
                    transitionSpec = {
                        when {
                            gpuMode.minimalAnimations -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            gpuMode.shortTransitions -> fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                            else -> (slideInVertically(animationSpec = tween(260)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(animationSpec = tween(220)) { it / 2 } + fadeOut(tween(140)))
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    label = "bottomBarSwap",
                ) { showActionBar ->
                    if (showActionBar) {
                        when (tab) {
                            DialTab.Contacts -> {
                                GlassSurface(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 10.dp)
                                        .navigationBarsPadding(),
                                    shape = RoundedCornerShape(999.dp),
                                    emphasis = GlassEmphasis.Regular,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        androidx.compose.foundation.layout.Box(
                                            modifier = Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(
                                                enabled = selection.count > 0,
                                                indication = null,
                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            ) { selection.onFavourite() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            io.github.neoruaa.glasmio.icons.SfIcon(selection.favouriteIcon, contentDescription = selection.favouriteLabel, size = 22.dp, tint = colors.content.copy(alpha = if (selection.count > 0) 1f else 0.35f))
                                        }
                                        androidx.compose.foundation.layout.Box(
                                            modifier = Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(
                                                enabled = selection.count > 0,
                                                indication = null,
                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            ) { selection.onShare() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            io.github.neoruaa.glasmio.icons.SfIcon("square.and.arrow.up", contentDescription = "Share", size = 22.dp, tint = colors.content.copy(alpha = if (selection.count > 0) 1f else 0.35f))
                                        }
                                        androidx.compose.foundation.layout.Box(
                                            modifier = Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(
                                                enabled = selection.count > 0,
                                                indication = null,
                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            ) { selection.onDelete() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            io.github.neoruaa.glasmio.icons.SfIcon("trash", contentDescription = "Delete", size = 24.dp, tint = Color(0xFFFF453A).copy(alpha = if (selection.count > 0) 1f else 0.35f))
                                        }
                                    }
                                }
                            }
                            DialTab.Recents -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    GlasmioButton(
                                        onClick = selection.onDelete,
                                        enabled = selection.count > 0,
                                        size = GlasmioButtonSize.Large,
                                        emphasis = GlassEmphasis.Prominent,
                                        destructive = true,
                                    ) {
                                        io.github.neoruaa.glasmio.icons.SfIcon("trash", contentDescription = "Delete", size = 24.dp, tint = Color.White)
                                    }
                                }
                            }
                            DialTab.Favourites -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    GlasmioButton(
                                        onClick = selection.onDelete,
                                        enabled = selection.count > 0,
                                        size = GlasmioButtonSize.Large,
                                        emphasis = GlassEmphasis.Prominent,
                                        destructive = true,
                                    ) {
                                        io.github.neoruaa.glasmio.icons.SfIcon("trash", contentDescription = "Remove", size = 24.dp, tint = Color.White)
                                    }
                                }
                            }
                            DialTab.Keypad -> {}
                        }
                    } else {
                        GlasmioNavigationBar(
                            items = tabItems,
                            selectedKey = tab,
                            onSelected = { selectTab(it) },
                            onExpand = {},
                            compactProgress = compactProgress,
                            compactSize = 44.dp,
                            backdrop = contentBackdrop,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                                .navigationBarsPadding(),
                        )
                    }
                }

                val layoutDirection = LocalLayoutDirection.current
                val directionSign = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
                val pageEnter = when {
                    gpuMode.minimalAnimations -> fadeIn(tween(0))
                    gpuMode.shortTransitions -> fadeIn(tween(120))
                    else -> slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 380f)) { directionSign * it } + fadeIn(tween(140))
                }
                val pageExit = when {
                    gpuMode.minimalAnimations -> fadeOut(tween(0))
                    gpuMode.shortTransitions -> fadeOut(tween(100))
                    else -> slideOutHorizontally(spring(dampingRatio = 0.9f, stiffness = 360f)) { directionSign * it } + fadeOut(tween(120))
                }

                AnimatedVisibility(
                    visible = showSettings,
                    enter = pageEnter,
                    exit = pageExit,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color.Black)) {
                        SettingsScreen(onBack = { showSettings = false })
                    }
                }

                // Keep the last page around while it slides back out, so it returns
                // exactly the way it came in instead of crossfading somewhere else.
                var shownDetail by remember { mutableStateOf<ContactDetailArgs?>(null) }
                LaunchedEffect(detail) { if (detail != null) shownDetail = detail }
                AnimatedVisibility(
                    visible = detail != null,
                    enter = pageEnter,
                    exit = pageExit,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    shownDetail?.let { d ->
                        ContactDetailScreen(args = d, onBack = { detail = null })
                    }
                }

                // In-call surface, driven by Telecom only while Dial is the default dialer.
                val activeCall = CallRegistry.displayedCall()
                var shownCall by remember { mutableStateOf<TelecomCall?>(null) }
                LaunchedEffect(activeCall) { if (activeCall != null) shownCall = activeCall }
                AnimatedVisibility(
                    visible = activeCall != null,
                    enter = when {
                        gpuMode.minimalAnimations -> fadeIn(tween(0))
                        gpuMode.shortTransitions -> fadeIn(tween(120))
                        else -> slideInVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) { it } + fadeIn(tween(180))
                    },
                    exit = when {
                        gpuMode.minimalAnimations -> fadeOut(tween(0))
                        gpuMode.shortTransitions -> fadeOut(tween(100))
                        else -> slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(tween(140))
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    shownCall?.let { call ->
                        CallScreen(call = call, onDismiss = {})
                    }
                }

                // App-open update check (when auto-check is on), same sheet as Settings.
                com.hk.dial.ui.settings.AutoUpdatePrompt()

                // Hosted here (inside GlasmioBackdropHost) so the glass alert can use the backdrop.
                if (showFullScreenPrompt) {
                    LaunchedEffect(Unit) { callPrefs.edit().putBoolean("full_screen_prompt_shown", true).apply() }
                    GlasmioAlertDialog(
                        visible = true,
                        title = "Full-screen call alerts",
                        message = "Allow Dial to show incoming calls over the lock screen? You can change this later in Settings.",
                        onDismissRequest = { showFullScreenPrompt = false },
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                "Not now",
                                onClick = { showFullScreenPrompt = false },
                                role = GlasmioAlertButtonRole.Cancel,
                            ),
                            GlasmioAlertButtonSpec(
                                "Open settings",
                                onClick = {
                                    showFullScreenPrompt = false
                                    CallNotifications.openFullScreenIntentSettings(context)
                                },
                                role = GlasmioAlertButtonRole.Default,
                            ),
                        ),
                    )
                }
            }
        },
    )
}

private fun Contact.toDetailArgs() = ContactDetailArgs(
    contactId = id,
    number = numbers.firstOrNull().orEmpty(),
)
