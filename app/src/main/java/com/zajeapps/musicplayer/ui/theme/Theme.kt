package com.zajeapps.musicplayer.ui.theme

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.zajeapps.musicplayer.ModoTema

private val EsquemaClaro = lightColorScheme(
    primary = Color(0xFF0369A1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3ECFF),
    onPrimaryContainer = Color(0xFF00243A),
    secondary = Color(0xFF5B4BD6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E0FF),
    onSecondaryContainer = Color(0xFF1B1066),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF131722),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF131722),
    surfaceVariant = Color(0xFFE3E7F0),
    onSurfaceVariant = Color(0xFF444B5C),
    outline = Color(0xFF788096),
    outlineVariant = Color(0xFFD0D6E3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F3F9),
    surfaceContainer = Color(0xFFEAEEF6),
    surfaceContainerHigh = Color(0xFFE3E8F2),
    surfaceContainerHighest = Color(0xFFDCE2EE)
)

private val EsquemaOscuro = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF00283D),
    primaryContainer = Color(0xFF0B4A6F),
    onPrimaryContainer = Color(0xFFCDEBFF),
    secondary = Color(0xFF8B7CF6),
    onSecondary = Color(0xFF1E1553),
    secondaryContainer = Color(0xFF3B2F8F),
    onSecondaryContainer = Color(0xFFE5DEFF),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFE6E9F0),
    surface = Color(0xFF0B0F17),
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = Color(0xFF1E2535),
    onSurfaceVariant = Color(0xFFB4BBCB),
    outline = Color(0xFF7C849A),
    outlineVariant = Color(0xFF263046),
    surfaceContainerLowest = Color(0xFF070A10),
    surfaceContainerLow = Color(0xFF0F141E),
    surfaceContainer = Color(0xFF141A26),
    surfaceContainerHigh = Color(0xFF1B2232),
    surfaceContainerHighest = Color(0xFF232B3D)
)

// Convierte un esquema oscuro en AMOLED: fondos negros puros
private fun aAmoled(base: ColorScheme): ColorScheme = base.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF151B28),
    outlineVariant = Color(0xFF1F2738),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF06080C),
    surfaceContainer = Color(0xFF0C1018),
    surfaceContainerHigh = Color(0xFF131925),
    surfaceContainerHighest = Color(0xFF1A2130)
)

@Composable
fun ReproductorMusicaTheme(
    modo: ModoTema = ModoTema.SISTEMA,
    dinamico: Boolean = false,
    content: @Composable () -> Unit
) {
    val contexto = LocalContext.current
    val sistemaOscuro = isSystemInDarkTheme()

    val oscuro = when (modo) {
        ModoTema.SISTEMA -> sistemaOscuro
        ModoTema.CLARO -> false
        ModoTema.OSCURO, ModoTema.AMOLED -> true
    }

    val base = when {
        dinamico && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
        oscuro -> EsquemaOscuro
        else -> EsquemaClaro
    }
    val esquema = if (modo == ModoTema.AMOLED) aAmoled(base) else base

    // Los iconos de la barra de estado deben leerse sobre el tema elegido
    val actividad = contexto as? ComponentActivity
    DisposableEffect(oscuro) {
        val transparente = android.graphics.Color.TRANSPARENT
        val estilo = if (oscuro) {
            SystemBarStyle.dark(transparente)
        } else {
            SystemBarStyle.light(transparente, transparente)
        }
        actividad?.enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
        onDispose { }
    }

    MaterialTheme(colorScheme = esquema, content = content)
}