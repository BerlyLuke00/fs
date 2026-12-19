package io.github.jqssun.airplay.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun AirPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        // Fire TV build colours: blue #0000AA, orange #FF5000 for main actions
        darkTheme -> darkColorScheme(primary = Color(0xFFFF5000), onPrimary = Color.White,
            secondary = Color(0xFF6B6BFF), primaryContainer = Color(0xFF0000AA), onPrimaryContainer = Color.White)
        else -> lightColorScheme(primary = Color(0xFF0000AA), onPrimary = Color.White,
            secondary = Color(0xFFFF5000), onSecondary = Color.White)
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}
