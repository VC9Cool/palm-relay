package io.vc9.palmrelay.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun PalmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Pine, onPrimary = Color.White,
            background = Paper, onBackground = Pine,
            surface = Paper, onSurface = Pine,
            outline = Muted, error = Warning,
        ),
        content = content
    )
}
