package com.zajetech.musicplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.session.MediaController
import kotlinx.coroutines.delay

// Línea fina de progreso. Es un composable aparte para que, al avanzar, solo se redibuje ella.
@Composable
private fun ProgresoMini(controller: MediaController?, cancion: Song, sonando: Boolean) {
    var fraccion by remember(cancion.id) { mutableStateOf(0f) }
    val lifecycle = (LocalContext.current as ComponentActivity).lifecycle

    LaunchedEffect(controller, cancion.id, sonando) {
        val c = controller ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val d = if (c.duration > 0) c.duration else cancion.durationMs
                fraccion = if (d > 0) (c.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
                if (!sonando) break
                delay(1000)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraccion)
                .height(3.dp)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
fun BarraReproduccion(
    cancion: Song,
    sonando: Boolean,
    controller: MediaController?,
    onAbrir: () -> Unit
) {
    val forma = RoundedCornerShape(18.dp)
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        // Tocar en cualquier punto de la tarjeta abre el reproductor
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(forma)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma)
                .clickable { onAbrir() }
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Caratula(cancion, 44.dp)
                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        cancion.title,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        cancion.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = {
                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                }) {
                    Icon(
                        imageVector = if (sonando) Iconos.Pausa else Iconos.Play,
                        contentDescription = if (sonando) "Pausar" else "Reproducir",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    imageVector = Iconos.Subir,
                    contentDescription = "Abrir reproductor",
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            ProgresoMini(controller, cancion, sonando)
        }
    }
}