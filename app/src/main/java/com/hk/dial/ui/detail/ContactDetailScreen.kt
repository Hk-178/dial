package com.hk.dial.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon

data class ContactDetailArgs(
    val name: String,
    val number: String,
    val photoUri: String? = null,
)

@Composable
fun ContactDetailScreen(args: ContactDetailArgs, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onBack) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.weight(1f))
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = { /* edit */ }) {
                SfIcon("pencil", contentDescription = "Edit", size = 18.dp, tint = colors.content)
            }
        }

        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ContactAvatar(name = args.name, number = args.number, photoUri = args.photoUri, size = 96.dp)
            Spacer(Modifier.height(14.dp))
            Text(args.name.ifBlank { args.number }, style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            DetailAction("Call", "phone.fill") {
                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(args.number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }
            DetailAction("Message", "message.fill") {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(args.number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }
            DetailAction("Video", "video.fill") {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(args.number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
            }
        }

        Spacer(Modifier.height(24.dp))
        GlassInfoCard {
            Text("mobile", style = IosTypography.footnote, color = colors.secondaryContent)
            Spacer(Modifier.height(4.dp))
            Text(args.number, style = IosTypography.body, color = DialGreen)
        }

        Spacer(Modifier.height(16.dp))
        GlassInfoCard {
            Text("Notes", style = IosTypography.footnote, color = colors.secondaryContent)
            Spacer(Modifier.height(4.dp))
            Text("No notes", style = IosTypography.body, color = colors.secondaryContent)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun DetailAction(label: String, icon: String, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassSurface(modifier = Modifier.size(56.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClick) {
            SfIcon(icon, contentDescription = label, size = 22.dp, tint = DialGreen)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = IosTypography.caption2, color = DialGreen)
    }
}

@Composable
private fun GlassInfoCard(content: @Composable () -> Unit) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        emphasis = GlassEmphasis.Regular,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}
