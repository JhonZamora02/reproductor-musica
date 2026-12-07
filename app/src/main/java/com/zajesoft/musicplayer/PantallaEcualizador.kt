package com.zajesoft.musicplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun etiquetaFrecuencia(hz: Int): String =
    if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"

private fun etiquetaDb(mb: Int): String = "%+.1f dB".format(mb / 100f)

private fun descripcionBanda(hz: Int): String = when {
    hz < 120 -> "Sub-graves / Graves profundos"
    hz < 500 -> "Bajos / Graves"
    hz < 2000 -> "Medios / Voz"
    hz < 6000 -> "Medios-altos / Presencia"
    else -> "Agudos / Brillo"
}

// Curva de respuesta: se dibuja con muy pocos puntos (una por banda), es barata
@Composable
private fun CurvaRespuesta(estado: EstadoEcualizador) {
    val linea = MaterialTheme.colorScheme.primary
    val relleno = MaterialTheme.colorScheme.secondary
    val guia = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        val n = estado.bandas.size
        if (n == 0) return@Canvas

        val ancho = size.width
        val alto = size.height
        val margen = 12.dp.toPx()
        val rango = (estado.maxMb - estado.minMb).coerceAtLeast(1).toFloat()

        fun y(mb: Int): Float =
            alto - margen - ((mb - estado.minMb) / rango) * (alto - 2 * margen)

        // Línea de 0 dB
        drawLine(
            color = guia,
            start = Offset(0f, y(0)),
            end = Offset(ancho, y(0)),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
        )

        val puntos = estado.bandas.mapIndexed { i, b ->
            Offset(ancho * (i + 0.5f) / n, y(b.nivelMb))
        }

        fun ruta(cerrar: Boolean): Path = Path().apply {
            moveTo(0f, puntos.first().y)
            lineTo(puntos.first().x, puntos.first().y)
            for (i in 1 until puntos.size) {
                val a = puntos[i - 1]
                val b = puntos[i]
                val cx = (a.x + b.x) / 2f
                cubicTo(cx, a.y, cx, b.y, b.x, b.y)
            }
            lineTo(ancho, puntos.last().y)
            if (cerrar) {
                lineTo(ancho, alto)
                lineTo(0f, alto)
                close()
            }
        }

        drawPath(
            path = ruta(true),
            brush = Brush.verticalGradient(listOf(relleno.copy(alpha = 0.35f), Color.Transparent))
        )
        drawPath(
            path = ruta(false),
            color = linea,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun PantallaEcualizador() {
    val estado by Ecualizador.estado.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Sonido",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
        )

        if (!estado.disponible) {
            Tarjeta {
                Text("Este dispositivo no ofrece ecualizador para esta reproducción. Toca una canción y vuelve a entrar.")
            }
        } else {
            // Interruptor general
            Tarjeta {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Activar ecualizador",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Personaliza tu experiencia de audio",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = estado.activado, onCheckedChange = { Ecualizador.activar(it) })
                }
            }

            // Preajustes
            Text(
                "Preajustes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Ecualizador.presets.keys.forEach { nombre ->
                    FilterChip(
                        selected = estado.preset == nombre,
                        onClick = { Ecualizador.aplicarPreset(nombre) },
                        label = { Text(nombre) },
                        enabled = estado.activado
                    )
                }
                // Se marca solo cuando mueves las barras a mano
                FilterChip(
                    selected = estado.preset == Ecualizador.PERSONALIZADO,
                    onClick = { },
                    label = { Text("Personalizado") },
                    enabled = estado.activado
                )
            }

            // Curva y bandas
            Tarjeta {
                CurvaRespuesta(estado)
                estado.bandas.forEachIndexed { indice, banda ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                etiquetaFrecuencia(banda.frecuenciaHz),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                descripcionBanda(banda.frecuenciaHz),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            etiquetaDb(banda.nivelMb),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = banda.nivelMb.toFloat(),
                        onValueChange = { Ecualizador.ponerBanda(indice, it.roundToInt()) },
                        onValueChangeFinished = { Ecualizador.guardar() },
                        valueRange = estado.minMb.toFloat()..estado.maxMb.toFloat(),
                        enabled = estado.activado
                    )
                }
            }

            // Graves y volumen extra
            if (estado.gravesDisponible || estado.volumenDisponible) {
                Tarjeta {
                    if (estado.gravesDisponible) {
                        Text(
                            "Refuerzo de graves: ${estado.graves / 10}%",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Slider(
                            value = estado.graves.toFloat(),
                            onValueChange = { Ecualizador.ponerGraves(it.roundToInt()) },
                            onValueChangeFinished = { Ecualizador.guardar() },
                            valueRange = 0f..1000f,
                            enabled = estado.activado
                        )
                    }
                    if (estado.volumenDisponible) {
                        Text(
                            "Volumen extra: +${"%.1f".format(estado.volumenExtra / 100f)} dB",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = if (estado.gravesDisponible) 8.dp else 0.dp)
                        )
                        Slider(
                            value = estado.volumenExtra.toFloat(),
                            onValueChange = { Ecualizador.ponerVolumenExtra(it.roundToInt()) },
                            onValueChangeFinished = { Ecualizador.guardar() },
                            valueRange = 0f..600f,
                            enabled = estado.activado
                        )
                        Text(
                            "Con valores altos el sonido puede distorsionarse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TextButton(
                onClick = { Ecualizador.restablecer() },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text("Restablecer valores") }
        }
    }
}