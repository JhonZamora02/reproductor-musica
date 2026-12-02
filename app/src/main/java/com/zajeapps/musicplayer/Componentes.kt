package com.zajeapps.musicplayer

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Detecta si el teléfono es de poca memoria para activar un perfil más ligero
object Dispositivo {
    var gamaBaja = false
        private set

    fun iniciar(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val gb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
        // Un teléfono de "2 GB" suele informar unos 1,8 GB; uno de "3 GB", unos 2,8 GB
        gamaBaja = am.isLowRamDevice || gb < 2.6
    }
}

// Canciones favoritas: se guardan en el teléfono como una lista de IDs
object Favoritas {
    private const val PREFS = "favoritas"

    var ids by mutableStateOf(setOf<Long>())
        private set

    fun cargar(context: Context) {
        val texto = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("ids", "") ?: ""
        ids = texto.split(",").mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun alternar(context: Context, id: Long) {
        ids = if (id in ids) ids - id else ids + id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("ids", ids.joinToString(",")).apply()
    }
}

// Tarjeta de color sólido con borde fino (sin sombras: dibujarlas cuesta GPU)
@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    relleno: Dp = 16.dp,
    contenido: @Composable ColumnScope.() -> Unit
) {
    val forma = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(forma)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma)
            .padding(relleno),
        content = contenido
    )
}

// Botón redondo con icono, como los de la cabecera de los bocetos
@Composable
fun BotonCircular(
    icono: ImageVector,
    descripcion: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tinte: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icono,
            contentDescription = descripcion,
            tint = tinte,
            modifier = Modifier.size(22.dp)
        )
    }
}