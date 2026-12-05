package com.zajetech.musicplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee

// En equipos de poca memoria se pide la carátula más pequeña
private fun ladoGrande(): Int = if (Dispositivo.gamaBaja) 480 else 720

private suspend fun cargarCaratulaGrande(context: Context, cancion: Song): Bitmap? =
    withContext(Dispatchers.IO) {
        val lado = ladoGrande()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(cancion.uri, Size(lado, lado), null)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, cancion.uri)
                    retriever.embeddedPicture?.let { decodificarGrande(it, lado) }
                } finally {
                    retriever.release()
                }
            }
        } catch (e: Exception) {
            null
        }
    }

private fun decodificarGrande(bytes: ByteArray, lado: Int): Bitmap? {
    val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, limites)
    var muestra = 1
    while (limites.outWidth / (muestra * 2) >= lado && limites.outHeight / (muestra * 2) >= lado) {
        muestra *= 2
    }
    val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)
}

// Color promedio de la imagen, reducida a 8x8 píxeles (64 muestras: cuesta casi nada)
private suspend fun colorPromedio(origen: Bitmap): Color? =
    withContext(Dispatchers.Default) {
        try {
            val software: Bitmap = (
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        origen.config == Bitmap.Config.HARDWARE
                    ) {
                        origen.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        origen
                    }
                    ) ?: return@withContext null
            val pequena = Bitmap.createScaledBitmap(software, 8, 8, true)
            var r = 0
            var g = 0
            var b = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val px = pequena.getPixel(x, y)
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                }
            }
            Color(r / 64, g / 64, b / 64)
        } catch (e: Exception) {
            null
        }
    }

// Mezcla el fondo con el matiz de la carátula. El tope de brillo garantiza que el texto
// claro siempre se lea, incluso con portadas blancas (el canal más alto queda en ~0,33).
private fun mezclarTinte(fondo: Color, tinte: Color): Color {
    val apagado = Color(tinte.red * 0.55f, tinte.green * 0.55f, tinte.blue * 0.55f, 1f)
    return lerp(fondo, apagado, 0.6f)
}

// Botón redondo para la cabecera: el círculo es translúcido, así se ve sobre cualquier fondo
@Composable
private fun BotonRedondo(icono: ImageVector, descripcion: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icono,
            contentDescription = descripcion,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun CaratulaGrande(cancion: Song, lado: Dp, onColor: (Color?) -> Unit) {
    val context = LocalContext.current
    var grande by remember(cancion.id) { mutableStateOf<ImageBitmap?>(null) }

    // Mientras llega la versión grande, se muestra la miniatura que ya estaba en caché
    val miniatura = remember(cancion.id) { Caratulas.enCache(cancion.id) }

    LaunchedEffect(cancion.id) {
        val bitmap = cargarCaratulaGrande(context, cancion)
        grande = bitmap?.asImageBitmap()
        onColor((bitmap ?: miniatura)?.let { colorPromedio(it) })
    }

    val imagen = grande ?: miniatura?.asImageBitmap()
    val forma = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .size(lado)
            .clip(forma)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma),
        contentAlignment = Alignment.Center
    ) {
        if (imagen != null) {
            Image(
                bitmap = imagen,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Iconos.Nota,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(lado / 3)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantallaReproductor(
    controller: MediaController?,
    cancion: Song,
    sonando: Boolean,
    aleatorio: Boolean,
    repetir: Int,
    onCerrar: () -> Unit,
    onLetra: () -> Unit,
    onRecortar: () -> Unit
) {
    val context = LocalContext.current
    var posicion by remember(cancion.id) { mutableStateOf(0L) }
    var duracion by remember(cancion.id) { mutableStateOf(cancion.durationMs) }
    var arrastrando by remember { mutableStateOf(false) }
    var valorArrastre by remember { mutableStateOf(0f) }
    var menuAbierto by remember { mutableStateOf(false) }
    var dialogoTemporizador by remember { mutableStateOf(false) }
    var tinte by remember(cancion.id) { mutableStateOf<Color?>(null) }

    val estadoTemporizador by Temporizador.estado.collectAsState()
    val lifecycle = (context as ComponentActivity).lifecycle
    val esFavorita = cancion.id in Favoritas.ids

    // El botón "atrás" del teléfono cierra el reproductor
    BackHandler(onBack = onCerrar)

    // Solo trabaja con el reproductor abierto, la música sonando y la pantalla visible
    LaunchedEffect(controller, cancion.id, sonando) {
        val c = controller ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                posicion = c.currentPosition
                duracion = if (c.duration > 0) c.duration else cancion.durationMs
                if (!sonando) break
                delay(500)
            }
        }
    }

    val maximo = duracion.coerceAtLeast(1L).toFloat()
    val activo = MaterialTheme.colorScheme.primary
    val apagado = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    // Degradado con el color de la carátula (solo en temas oscuros)
    val fondo = MaterialTheme.colorScheme.background
    val colorTinte = tinte
    val objetivo = if (fondo.luminance() < 0.5f && colorTinte != null) {
        mezclarTinte(fondo, colorTinte)
    } else {
        fondo
    }
    val colorSuperior = if (Dispositivo.gamaBaja) {
        objetivo
    } else {
        animateColorAsState(objetivo, tween(500), label = "tinte").value
    }

    // El Surface es imprescindible: fija el color del texto y los iconos, y bloquea los
    // toques para que no lleguen a la pantalla que hay debajo. Es transparente para que
    // se vea el degradado.
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colorSuperior, fondo))),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {

            // ----- Cabecera -----
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BotonRedondo(Iconos.Bajar, "Cerrar reproductor", onCerrar)
                Text(
                    "Reproduciendo ahora",
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    BotonRedondo(Iconos.MasOpciones, "Más opciones", { menuAbierto = true })
                    DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
                        DropdownMenuItem(
                            text = { Text("Letra") },
                            onClick = {
                                menuAbierto = false
                                onLetra()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (estadoTemporizador.activo) "Temporizador (activo)"
                                    else "Temporizador"
                                )
                            },
                            onClick = {
                                menuAbierto = false
                                dialogoTemporizador = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cortar fragmento") },
                            onClick = {
                                menuAbierto = false
                                onRecortar()
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            ) {
                // ----- Carátula -----
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CaratulaGrande(cancion, minOf(maxWidth, maxHeight), onColor = { tinte = it })
                }

                // ----- Título, artista y favorita -----
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            cancion.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1500,
                                velocity = 40.dp
                            )
                        )
                        Text(
                            cancion.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = activo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { Favoritas.alternar(context, cancion.id) }) {
                        Icon(
                            imageVector = if (esFavorita) Iconos.CorazonRelleno else Iconos.Corazon,
                            contentDescription = if (esFavorita) "Quitar de favoritas" else "Añadir a favoritas",
                            tint = if (esFavorita) activo else apagado
                        )
                    }
                }

                // ----- Progreso -----
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = if (arrastrando) valorArrastre else posicion.toFloat().coerceIn(0f, maximo),
                    onValueChange = {
                        arrastrando = true
                        valorArrastre = it
                    },
                    onValueChangeFinished = {
                        controller?.seekTo(valorArrastre.toLong())
                        posicion = valorArrastre.toLong()
                        arrastrando = false
                    },
                    valueRange = 0f..maximo
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatearDuracion(if (arrastrando) valorArrastre.toLong() else posicion),
                        style = MaterialTheme.typography.bodySmall,
                        color = activo
                    )
                    Text(formatearDuracion(duracion), style = MaterialTheme.typography.bodySmall)
                }

                // Cuenta atrás del temporizador (solo si está activo)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextoTemporizador()
                }

                // ----- Controles -----
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
                    }) {
                        Icon(
                            imageVector = Iconos.Aleatorio,
                            contentDescription = if (aleatorio) "Aleatorio activado" else "Aleatorio desactivado",
                            tint = if (aleatorio) activo else apagado
                        )
                    }
                    IconButton(onClick = { controller?.seekToPrevious() }) {
                        Icon(Iconos.Anterior, contentDescription = "Anterior")
                    }
                    FilledIconButton(
                        onClick = {
                            controller?.let { if (it.isPlaying) it.pause() else it.play() }
                        },
                        modifier = Modifier.size(68.dp)
                    ) {
                        Icon(
                            imageVector = if (sonando) Iconos.Pausa else Iconos.Play,
                            contentDescription = if (sonando) "Pausar" else "Reproducir",
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(onClick = { controller?.siguienteCiclico() }) {
                        Icon(Iconos.Siguiente, contentDescription = "Siguiente")
                    }
                    IconButton(onClick = {
                        controller?.let {
                            it.repeatMode = when (it.repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                        }
                    }) {
                        Icon(
                            imageVector = if (repetir == Player.REPEAT_MODE_ONE) Iconos.RepetirUna else Iconos.Repetir,
                            contentDescription = when (repetir) {
                                Player.REPEAT_MODE_ALL -> "Repetir todo"
                                Player.REPEAT_MODE_ONE -> "Repetir una"
                                else -> "Repetir desactivado"
                            },
                            tint = if (repetir == Player.REPEAT_MODE_OFF) apagado else activo
                        )
                    }
                }
            }

            // ----- Banner a ancho completo, bajo los controles -----
            BannerAnuncio()
        }
    }

    if (dialogoTemporizador) {
        DialogoTemporizador(onCerrar = { dialogoTemporizador = false })
    }
}