package com.zajeapps.musicplayer

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun Seccion(titulo: String) {
    Text(
        titulo,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )
}

@Composable
private fun FilaOpcion(texto: String, seleccionada: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = seleccionada, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = seleccionada, onClick = null)
        Text(texto, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun PantallaAjustes() {
    val context = LocalContext.current
    val actividad = context as? Activity

    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Ajustes",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
        )

        Seccion("Tema")
        Tarjeta {
            ModoTema.entries.forEach { modo ->
                FilaOpcion(
                    texto = modo.etiqueta,
                    seleccionada = Ajustes.modoTema == modo,
                    onClick = { Ajustes.ponerModoTema(context, modo) }
                )
            }

            // Los colores dinámicos solo existen desde Android 12
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Colores del sistema")
                        Text(
                            "Usa los colores de tu fondo de pantalla",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = Ajustes.colorDinamico,
                        onCheckedChange = { Ajustes.ponerColorDinamico(context, it) }
                    )
                }
            }
        }

        Seccion("Biblioteca")
        Tarjeta {
            Text(
                "Ignorar audios cortos (tonos, notas de voz)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            listOf(
                0 to "No ignorar ninguno",
                30 to "Menos de 30 segundos",
                60 to "Menos de 60 segundos"
            ).forEach { (segundos, etiqueta) ->
                FilaOpcion(
                    texto = etiqueta,
                    seleccionada = Ajustes.duracionMinimaSeg == segundos,
                    onClick = { Ajustes.ponerDuracionMinima(context, segundos) }
                )
            }
        }

        // Solo se muestra si hay algo que ofrecer en esta versión
        if (Anuncios.opcionesPrivacidad || Anuncios.esDebug(context)) {
            Seccion("Anuncios")
            Tarjeta {
                // Obligatorio en las regiones donde la ley exige poder cambiar el consentimiento
                if (Anuncios.opcionesPrivacidad) {
                    TextButton(onClick = { actividad?.let { Anuncios.mostrarOpcionesPrivacidad(it) } }) {
                        Text("Privacidad de anuncios")
                    }
                }

                // Herramienta de pruebas: no existe en la versión que publicarás
                if (Anuncios.esDebug(context)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Simular versión sin anuncios")
                            Text(
                                "Solo visible en pruebas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = Anuncios.sinAnuncios,
                            onCheckedChange = { valor ->
                                actividad?.let { Anuncios.ponerSinAnuncios(it, valor) }
                            }
                        )
                    }
                }
            }
        }

        Seccion("Acerca de")
        Tarjeta {
            Text("Reproductor de música offline")
            Text(
                "ZAJE Soft",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (version.isNotEmpty()) {
                Text(
                    "Versión $version",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}