package com.hk.dial.ui.settings

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.MutableState
import android.app.role.RoleManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.ContactAccounts
import com.hk.dial.data.update.UpdateChecker
import com.hk.dial.telecom.CallNotifications
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.launch
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import android.content.Context
import com.hk.dial.data.contacts.ContactAccount
import io.github.neoruaa.glasmio.core.LocalGlassColors

@Composable
internal fun ColumnScope.SettingsSections(
    context: Context,
    prefs: SharedPreferences,
    keypadTones: MutableState<Boolean>,
    haptics: MutableState<Boolean>,
    autoRecord: MutableState<Boolean>,
    autoCheckUpdates: MutableState<Boolean>,
    sortOrder: MutableState<String>,
    nameFormat: MutableState<String>,
    contactAccounts: List<ContactAccount>,
    defaultAccount: ContactAccount,
    localContactCount: Int,
    isDefaultDialer: Boolean,
    roleManager: RoleManager?,
    roleLauncher: ActivityResultLauncher<Intent>,
    notificationPriority: String,
    canUseFullScreenIntent: Boolean,
    defaultWallpaper: Boolean,
    onDefaultAccountChange: (ContactAccount) -> Unit,
    onShowGpuMode: () -> Unit,
    onShowMoveConfirm: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onPickWallpaper: () -> Unit,
    onShowRemoveDefaultWallpaper: () -> Unit,
    onShowRingtones: () -> Unit,
    onShowPermissions: () -> Unit,
    onShowAbout: () -> Unit,
    onShowLogs: () -> Unit,
) {
    val colors = LocalGlassColors.current
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var formatMenuExpanded by remember { mutableStateOf(false) }
            Spacer(Modifier.height(20.dp))
            DialText("Sounds & Haptics", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Keypad tones",
                    showTopSeparator = false,
                    trailing = {
                        GlasmioSwitch(checked = keypadTones.value, onCheckedChange = {
                            keypadTones.value = it
                            prefs.edit().putBoolean("keypad_tones", it).apply()
                        })
                    },
                )
                GlasmioListRow(
                    title = "Haptic feedback",
                    trailing = {
                        GlasmioSwitch(checked = haptics.value, onCheckedChange = {
                            haptics.value = it
                            prefs.edit().putBoolean("haptics", it).apply()
                        })
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Performance", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "GPU compatibility mode",
                    subtitle = if (com.hk.dial.ui.scale.PerfMode.enabled) com.hk.dial.ui.scale.PerfMode.mode.label else "Off",
                    systemName = "speedometer",
                    showTopSeparator = false,
                    onClick = onShowGpuMode,
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Contacts", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioMenu(
                    expanded = accountMenuExpanded,
                    onExpandedChange = { accountMenuExpanded = it },
                    itemCount = contactAccounts.size,
                    reserveCheckmarkSpace = true,
                    menuWidth = 300.dp,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "New contacts save to",
                            systemName = "person.crop.circle.badge.plus",
                            showTopSeparator = false,
                            showDisclosure = true,
                            onClick = open,
                            trailing = {
                                // Only the email ellipsizes; the option name keeps its space.
                                DialText(
                                    defaultAccount.label,
                                    style = IosTypography.body,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 150.dp),
                                )
                            },
                        )
                    },
                ) { backdrop, close ->
                    contactAccounts.forEach { account ->
                        GlasmioMenuItem(
                            title = account.label,
                            subtitle = if (account.isLocal) "Stored on this phone" else null,
                            onClick = {
                                onDefaultAccountChange(account)
                                ContactAccounts.saveDefault(context, account)
                                close()
                            },
                            checked = account.key == defaultAccount.key,
                            backdrop = backdrop,
                        )
                    }
                }
                if (!defaultAccount.isLocal && localContactCount > 0) {
                    GlasmioListRow(
                        title = "Move local contacts",
                        subtitle = "$localContactCount on this phone · duplicates are skipped",
                        systemName = "arrow.right.circle",
                        onClick = onShowMoveConfirm,
                    )
                }
                GlasmioMenu(
                    expanded = sortMenuExpanded,
                    onExpandedChange = { sortMenuExpanded = it },
                    itemCount = 2,
                    reserveCheckmarkSpace = true,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "Contact sort order",
                            detail = sortOrder.value,
                            onClick = open,
                        )
                    },
                ) { backdrop, close ->
                    listOf("First name", "Last name").forEach { option ->
                        GlasmioMenuItem(
                            title = option,
                            onClick = {
                                sortOrder.value = option
                                prefs.edit().putString("sort_order", option).apply()
                                close()
                            },
                            checked = sortOrder.value == option,
                            backdrop = backdrop,
                        )
                    }
                }
                GlasmioMenu(
                    expanded = formatMenuExpanded,
                    onExpandedChange = { formatMenuExpanded = it },
                    itemCount = 2,
                    reserveCheckmarkSpace = true,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "Name display format",
                            detail = nameFormat.value,
                            onClick = open,
                        )
                    },
                ) { backdrop, close ->
                    listOf("First name first", "Last name first").forEach { option ->
                        GlasmioMenuItem(
                            title = option,
                            onClick = {
                                nameFormat.value = option
                                prefs.edit().putString("name_format", option).apply()
                                close()
                            },
                            checked = nameFormat.value == option,
                            backdrop = backdrop,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            DialText("Calling", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Default dialer",
                    subtitle = if (isDefaultDialer) "Dial handles your calls" else "Set Dial as your phone app",
                    systemName = "phone.fill",
                    detail = if (isDefaultDialer) "On" else "Off",
                    showTopSeparator = false,
                    onClick = if (isDefaultDialer) null else ({
                        val manager = roleManager
                        if (manager != null) {
                            runCatching { roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                        }
                    }),
                )
                GlasmioListRow(
                    title = "Call notification priority",
                    subtitle = "Heads-up and full-screen incoming alerts",
                    systemName = "bell.badge",
                    detail = notificationPriority,
                    showTopSeparator = true,
                    onClick = { CallNotifications.openSettings(context) },
                )
                if (!canUseFullScreenIntent) {
                    GlasmioListRow(
                        title = "Full-screen call alerts",
                        subtitle = "Show incoming calls over the lock screen",
                        systemName = "phone.fill",
                        detail = "Off",
                        showTopSeparator = true,
                        onClick = { CallNotifications.openFullScreenIntentSettings(context) },
                    )
                }
                GlasmioListRow(
                    title = "Auto record calls",
                    subtitle = "Start recording when a call connects",
                    systemName = "record.circle",
                    showTopSeparator = true,
                    trailing = {
                        GlasmioSwitch(checked = autoRecord.value, onCheckedChange = {
                            autoRecord.value = it
                            prefs.edit().putBoolean("auto_record_calls", it).apply()
                        })
                    },
                )
                GlasmioListRow(
                    title = "Call recording access",
                    subtitle = "Enable Dial accessibility for better recording",
                    systemName = "mic.fill",
                    showTopSeparator = true,
                    onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Updates", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Auto-check for updates",
                    subtitle = "Check GitHub releases when opening settings",
                    showTopSeparator = false,
                    trailing = {
                        GlasmioSwitch(checked = autoCheckUpdates.value, onCheckedChange = {
                            autoCheckUpdates.value = it
                            UpdateChecker.setAutoCheck(context, it)
                        })
                    },
                )
                GlasmioListRow(
                    title = "Check for updates",
                    subtitle = "See the latest release on GitHub",
                    systemName = "arrow.down.circle",
                    showTopSeparator = true,
                    onClick = onCheckForUpdates,
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Ringtone", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "System ringtone",
                    subtitle = "Open system sound settings",
                    systemName = "speaker.wave.2",
                    showTopSeparator = false,
                    onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                )
                GlasmioListRow(
                    title = "Custom contact ringtones",
                    subtitle = "Contacts with a custom ringtone",
                    systemName = "music.note",
                    showTopSeparator = true,
                    onClick = onShowRingtones,
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Wallpaper", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Default call wallpaper",
                    subtitle = if (defaultWallpaper) "Applied to contacts without custom wallpaper" else "Choose a wallpaper for calls",
                    systemName = "photo",
                    showTopSeparator = false,
                    onClick = onPickWallpaper,
                )
                if (defaultWallpaper) {
                    GlasmioListRow(
                        title = "Remove default wallpaper",
                        systemName = "trash",
                        showTopSeparator = true,
                        onClick = onShowRemoveDefaultWallpaper,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            DialText("Permissions", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "App permissions",
                    subtitle = "Check required permissions and access",
                    systemName = "checkmark.shield",
                    showTopSeparator = false,
                    onClick = onShowPermissions,
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("About", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "About",
                    subtitle = "Version, credits, and licences",
                    systemName = "info.circle",
                    showTopSeparator = false,
                    onClick = onShowAbout,
                )
                GlasmioListRow(
                    title = "Crash & logs",
                    subtitle = "Copy crash log or logcat",
                    systemName = "doc.text.magnifyingglass",
                    showTopSeparator = true,
                    onClick = onShowLogs,
                )
            }
}
