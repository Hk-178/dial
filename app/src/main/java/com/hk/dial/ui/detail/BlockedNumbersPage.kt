package com.hk.dial.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hk.dial.data.blocking.BlockedNumberStore
import com.hk.dial.theme.DialCoral
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow

/** Numbers Dial rejects on arrival: add, review and unblock them here. */
@Composable
fun BlockedNumbersPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var numbers by remember { mutableStateOf(BlockedNumberStore.blockedNumbers(context)) }
    var input by remember { mutableStateOf("") }

    fun reload() {
        numbers = BlockedNumberStore.blockedNumbers(context)
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                emphasis = GlassEmphasis.Regular,
                onClick = onClose,
            ) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(10.dp))
            DialText("Blocked numbers", style = IosTypography.headline, color = colors.content)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.container.copy(alpha = 0.32f))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SfIcon("phone", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = IosTypography.body.copy(color = colors.content),
                    cursorBrush = SolidColor(DialGreen),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (input.isBlank()) {
                            DialText("Number to block", style = IosTypography.body, color = colors.tertiaryContent)
                        }
                        inner()
                    },
                )
                DialText(
                    "Block",
                    style = IosTypography.body,
                    color = if (input.isBlank()) colors.tertiaryContent else DialCoral,
                    modifier = Modifier
                        .clickable(enabled = input.isNotBlank()) {
                            if (BlockedNumberStore.block(context, input)) {
                                input = ""
                                reload()
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            if (numbers.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SfIcon("hand.raised", contentDescription = null, size = 34.dp, tint = colors.secondaryContent)
                        Spacer(Modifier.height(12.dp))
                        DialText("No blocked numbers", style = IosTypography.headline, color = colors.content)
                        Spacer(Modifier.height(6.dp))
                        DialText(
                            "Calls from these numbers are rejected automatically.",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                        )
                    }
                }
            } else {
                GlasmioGroupedList {
                    numbers.forEachIndexed { index, number ->
                        GlasmioListRow(
                            title = number,
                            systemName = "hand.raised.fill",
                            showTopSeparator = index > 0,
                            trailing = {
                                DialText(
                                    "Unblock",
                                    style = IosTypography.body,
                                    color = DialGreen,
                                    modifier = Modifier
                                        .clickable {
                                            BlockedNumberStore.unblock(context, number)
                                            reload()
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                )
                            },
                        )
                    }
                }
                DialText(
                    "Blocked callers are rejected and never ring Dial.",
                    style = IosTypography.footnote,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        }
    }
}
