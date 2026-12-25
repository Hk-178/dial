package com.hk.dial.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hk.dial.data.update.UpdateChecker
import com.hk.dial.data.update.UpdateInfo
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioProgressView
import java.io.File

internal sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data class UpToDate(val current: String) : UpdateState()
    data class Available(val info: UpdateInfo, val current: String) : UpdateState()
    data class Error(val message: String) : UpdateState()
}
@Composable
internal fun AboutPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val version = remember { UpdateChecker.currentVersionName(context) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("About", style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(28.dp))
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val iconBitmap = remember(context) {
                runCatching {
                    val d = context.packageManager.getApplicationIcon(context.packageName)
                    val size = 256
                    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(bmp)
                    d.setBounds(0, 0, size, size)
                    d.draw(canvas)
                    bmp.asImageBitmap()
                }.getOrNull()
            }
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = "Dial app icon",
                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)),
                )
            } else {
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)).background(DialGreen.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("phone.fill", contentDescription = null, size = 40.dp, tint = DialGreen)
                }
            }
            Spacer(Modifier.height(14.dp))
            DialText("Dial", style = IosTypography.title2, color = colors.content)
            Spacer(Modifier.height(4.dp))
            DialText("Version $version", style = IosTypography.subheadline, color = colors.secondaryContent)

        }

        Spacer(Modifier.height(24.dp))
        DialText("Credits", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Made by",
                detail = "HK-178",
                systemName = "link",
                showTopSeparator = false,
                onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Hk-178")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
            GlasmioListRow(
                title = "Built with",
                subtitle = "Kotlin, Jetpack Compose, and Glasmio",
                systemName = "hammer",
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Source code", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "GitHub",
                subtitle = "github.com/Hk-178/dial",
                systemName = "chevron.left.forwardslash.chevron.right",
                showTopSeparator = false,
                onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Hk-178/dial")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Open source licences", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Glasmio",
                subtitle = "github.com/neoruaa/Glasmio · Apache-2.0",
                showTopSeparator = false,
            )
            GlasmioListRow(
                title = "Jetpack Compose",
                subtitle = "Android Open Source Project · Apache-2.0",
            )
            GlasmioListRow(
                title = "SF Symbols",
                subtitle = "Apple SF Symbols assets bundled by Glasmio",
            )
        }
    }
}

@Composable
internal fun UpdateSheet(
    state: UpdateState,
    downloading: Boolean,
    downloadProgress: Float,
    downloadedApk: File?,
    onDismiss: () -> Unit,
    onDownload: (UpdateInfo) -> Unit,
    onInstall: (File) -> Unit,
) {
    val colors = LocalGlassColors.current
    val updateInfo = (state as? UpdateState.Available)?.info

    GlasmioBottomSheet(
        onDismissRequest = onDismiss,
        fitContent = true,
        title = when (state) {
            is UpdateState.Checking -> "Checking for updates"
            is UpdateState.UpToDate -> "You're up to date"
            is UpdateState.Available -> "Update available"
            is UpdateState.Error -> "Update check failed"
            is UpdateState.Idle -> "Updates"
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            when (state) {
                is UpdateState.Checking -> {
                    DialText("Checking GitHub releases...", style = IosTypography.body, color = colors.secondaryContent)
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.UpToDate -> {
                    DialText(
                        "Dial ${state.current} is the latest version.",
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                    )
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.Error -> {
                    DialText(state.message, style = IosTypography.body, color = colors.secondaryContent)
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.Available -> {
                    DialText(
                        "Dial ${state.info.latestVersion}",
                        style = IosTypography.title1,
                        color = colors.content,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                    DialText(
                        "Current version: ${state.current}",
                        style = IosTypography.footnote,
                        color = colors.secondaryContent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    DialText("Release notes", style = IosTypography.subheadline, color = colors.content)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.container.copy(alpha = 0.35f))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        ReleaseNotesText(state.info.releaseNotes)
                    }
                    Spacer(Modifier.height(16.dp))
                    AnimatedVisibility(visible = downloading || downloadedApk != null) {
                        Column(Modifier.fillMaxWidth()) {
                            GlasmioProgressView(
                                progress = downloadProgress,
                                modifier = Modifier.fillMaxWidth(),
                                animated = false,
                                progressTintColor = DialGreen,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
                is UpdateState.Idle -> {
                    Spacer(Modifier.height(8.dp))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlasmioButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    size = GlasmioButtonSize.Large,
                    emphasis = GlassEmphasis.Regular,
                    enabled = !downloading,
                ) {
                    DialText("Cancel", style = IosTypography.headline, color = colors.content)
                }
                if (state is UpdateState.Available) {
                    val apk = downloadedApk
                    if (apk != null) {
                        GlasmioButton(
                            onClick = { onInstall(apk) },
                            modifier = Modifier.weight(1f),
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            navigationSurfaceColor = DialGreen,
                        ) {
                            DialText("Install", style = IosTypography.headline, color = Color.White)
                        }
                    } else {
                        GlasmioButton(
                            onClick = { updateInfo?.let(onDownload) },
                            modifier = Modifier.weight(1f),
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            navigationSurfaceColor = DialGreen,
                            enabled = !downloading && updateInfo?.downloadUrl != null,
                        ) {
                            DialText(
                                if (downloading) "Downloading..." else "Download",
                                style = IosTypography.headline,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
internal fun ReleaseNotesText(markdown: String) {
    val colors = LocalGlassColors.current
    val lines = markdown.replace("\r\n", "\n").split('\n')
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { raw ->
            val line = raw.trimEnd()
            val trimmed = line.trimStart()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("# ") -> DialText(
                    inlineMarkdown(line.removePrefix("# ").trim()),
                    style = IosTypography.title2,
                    color = colors.content,
                )
                line.startsWith("## ") -> DialText(
                    inlineMarkdown(line.removePrefix("## ").trim()),
                    style = IosTypography.headline,
                    color = colors.content,
                )
                line.startsWith("### ") -> DialText(
                    inlineMarkdown(line.removePrefix("### ").trim()),
                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.content,
                )
                trimmed.startsWith(">") -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 2.dp),
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.secondaryContent.copy(alpha = 0.6f)),
                        )
                        Spacer(Modifier.width(10.dp))
                        DialText(
                            inlineMarkdown(trimmed.removePrefix(">").trim()),
                            style = IosTypography.body,
                            color = colors.secondaryContent,
                        )
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val body = trimmed.removePrefix("- ").removePrefix("* ").trim()
                    Row(Modifier.fillMaxWidth()) {
                        DialText("•", style = IosTypography.body, color = colors.secondaryContent)
                        Spacer(Modifier.width(8.dp))
                        DialText(inlineMarkdown(body), style = IosTypography.body, color = colors.secondaryContent)
                    }
                }
                else -> DialText(
                    inlineMarkdown(line),
                    style = IosTypography.body,
                    color = colors.secondaryContent,
                )
            }
        }
    }
}

/** Renders `**bold**` spans and leaves the rest of the text as-is. */
internal fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) }
        } else {
            append(part)
        }
    }
}
