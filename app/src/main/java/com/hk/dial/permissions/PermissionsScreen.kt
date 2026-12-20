package com.hk.dial.permissions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow

@Composable
fun PermissionsScreen(state: DialPermissionsState) {
    val colors = LocalGlassColors.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Set up Dial",
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "A quiet dialer for your calls and contacts.",
                    style = IosTypography.subheadline,
                    color = colors.secondaryContent,
                )
            }
            Column(
                Modifier
                    .size(56.dp)
                    .background(DialGreen.copy(alpha = 0.16f), CircleShape),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SfIcon("phone.fill", contentDescription = null, size = 26.dp, tint = DialGreen)
            }
        }

        Spacer(Modifier.height(24.dp))

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            GlasmioGroupedList {
                DialPermissions.forEachIndexed { index, permission ->
                    val granted = state.granted[permission.permission] == true
                    GlasmioListRow(
                        title = permission.title,
                        subtitle = permission.why,
                        systemName = permission.symbol,
                        showTopSeparator = index > 0,
                        trailing = {
                            SfIcon(
                                if (granted) "checkmark.circle.fill" else "circle",
                                contentDescription = if (granted) "Granted" else "Not granted",
                                size = 20.dp,
                                tint = if (granted) DialGreen else colors.tertiaryContent,
                            )
                        },
                    )
                }
            }
        }

        Text(
            "${state.grantedCount} of ${DialPermissions.size} granted",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        Button(
            onClick = state.request,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = DialGreen,
                contentColor = Color.White,
            ),
        ) {
            Text("Grant permissions", style = IosTypography.headline)
        }
        TextButton(
            onClick = state.openSettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open app settings", color = colors.secondaryContent)
        }
        Spacer(Modifier.height(8.dp))
    }
}
