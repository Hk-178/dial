package com.hk.dial.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.launch

@Composable
internal fun LogsPage(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalGlassColors.current
    var crashLog by remember { mutableStateOf(com.hk.dial.data.logs.CrashLogStore.read(context)) }
    var logcat by remember { mutableStateOf("Tap \"Load logcat\" to fetch recent logs.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun copy(text: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("Crash & logs", style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(20.dp))
        DialText("Crash log", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Copy crash log",
                subtitle = if (crashLog.isBlank()) "No crash recorded" else "Last crash saved",
                systemName = "doc.on.doc",
                showTopSeparator = false,
                onClick = { copy(crashLog.ifBlank { "No crash recorded." }, "Crash log") },
            )
            GlasmioListRow(
                title = "Clear crash log",
                systemName = "trash",
                showTopSeparator = true,
                onClick = {
                    com.hk.dial.data.logs.CrashLogStore.clear(context)
                    crashLog = ""
                    Toast.makeText(context, "Crash log cleared", Toast.LENGTH_SHORT).show()
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        TextBox(text = crashLog.ifBlank { "No crash recorded." })

        Spacer(Modifier.height(20.dp))
        DialText("Logcat", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = if (loading) "Loading logcat..." else "Load logcat",
                subtitle = "Recent device logs",
                systemName = "arrow.clockwise",
                showTopSeparator = false,
                onClick = {
                    if (loading) return@GlasmioListRow
                    loading = true
                    scope.launch {
                        logcat = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.hk.dial.data.logs.CrashLogStore.readLogcat()
                        }
                        loading = false
                    }
                },
            )
            GlasmioListRow(
                title = "Copy logcat",
                systemName = "doc.on.doc",
                showTopSeparator = true,
                onClick = { copy(logcat, "Logcat") },
            )
        }

        Spacer(Modifier.height(12.dp))
        TextBox(text = logcat)
    }
}

@Composable
internal fun TextBox(text: String) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.container.copy(alpha = 0.35f))
            .padding(12.dp),
    ) {
        DialText(
            text = text,
            style = IosTypography.footnote,
            color = colors.secondaryContent,
        )
    }
}
