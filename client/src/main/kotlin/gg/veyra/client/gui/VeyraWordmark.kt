@file:OptIn(ExperimentalDesignUiApi::class)

package gg.veyra.client.gui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import org.polyfrost.design.ui.ExperimentalDesignUiApi
import org.polyfrost.design.ui.components.Icon

internal const val WORDMARK_ASPECT = 113f / 20f

@Composable
internal fun VeyraWordmark(height: Dp, tint: Color, modifier: Modifier = Modifier) {
    Icon(
        name = "assets/veyra/brand/veyra.svg",
        contentDescription = "Veyra",
        tint = tint,
        modifier = modifier.size(height * WORDMARK_ASPECT, height),
    )
}
