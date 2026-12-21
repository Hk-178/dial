package com.hk.dial.ui.favourites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hk.dial.ui.calls.DockClearance
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors

@Composable
fun FavouritesScreen() {
    Box(Modifier.fillMaxSize().padding(bottom = DockClearance), contentAlignment = Alignment.Center) {
        Text("No favourites yet", style = IosTypography.body, color = LocalGlassColors.current.secondaryContent)
    }
}
