package com.zajesoft.musicplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.Normalizer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter

// ---------- Utilidades ----------

private val regexAcentos = Regex("\\p{M}+")

// Minúsculas y sin tildes, para que "cancion" encuentre "Canción"
fun normalizar(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD)
        .replace(regexAcentos, "")
        .lowercase()

private fun textoCanciones(n: Int) = if (n == 1) "1 canción" else "$n canciones"

private val coloresListas = listOf(
    Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFFDB2777),
    Color(0xFFEA580C), Color(0xFF059669), Color(0xFF0891B2)
)

private fun ordenar(lista: List<Song>, orden: OrdenCanciones): List<Song> =
    when (orden) {
        OrdenCanciones.TITULO_ASC -> lista.sortedBy { it.claveTitulo }
        OrdenCanciones.TITULO_DESC -> lista.sortedByDescending { it.claveTitulo }
        OrdenCanciones.ARTISTA_ASC ->
            lista.sortedWith(compareBy({ it.claveArtista }, { it.claveTitulo }))
        OrdenCanciones.ARTISTA_DESC ->
            lista.sortedWith(compareByDescending<Song> { it.claveArtista }.thenBy { it.claveTitulo })
        OrdenCanciones.DURACION_ASC -> lista.sortedBy { it.durationMs }
        OrdenCanciones.DURACION_DESC -> lista.sortedByDescending { it.durationMs }
        OrdenCanciones.RECIENTES -> lista.sortedByDescending { it.fecha }
        OrdenCanciones.ANTIGUAS -> lista.sortedBy { it.fecha }
    }

// ---------- Componentes reutilizables ----------

@Composable
private fun OpcionMenu(
    texto: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Text(
        texto,
        color = color,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)
    )
}

@Composable
private fun IconoLista(lista: ListaConConteo, tamano: Dp) {
    val color = coloresListas[(lista.id % coloresListas.size).toInt()]
    Box(
        modifier = Modifier.size(tamano).clip(RoundedCornerShape(14.dp)).background(color),
        contentAlignment = Alignment.Center
    ) {
        Icon(Iconos.Lista, contentDescription = null, tint = Color.White, modifier = Modifier.size(tamano / 2))
    }
}

// Fila con botón de acción a la derecha (se usa dentro de las listas de reproducción)
@Composable
fun FilaCancion(
    cancion: Song,
    icono: ImageVector,
    descripcionAccion: String,
    onClick: () -> Unit,
    onAccion: () -> Unit,
    permitirCarga: () -> Boolean = { true }
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Caratula(cancion, 52.dp, permitirCarga = permitirCarga)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                cancion.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                cancion.detalle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onAccion) {
            Icon(imageVector = icono, contentDescription = descripcionAccion)
        }
    }
}

// Fila de la biblioteca: toque = reproducir, pulsación larga = seleccionar, ⋮ = menú
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaCancionSeleccion(
    cancion: Song,
    seleccionada: Boolean,
    modoSeleccion: Boolean,
    esActual: Boolean,
    permitirCarga: () -> Boolean,
    iconoMenu: Painter,
    iconoNota: Painter,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit
) {
    val fondo = if (seleccionada) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(fondo)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (modoSeleccion) {
            Checkbox(checked = seleccionada, onCheckedChange = null)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Caratula(cancion, 52.dp, placeholder = iconoNota, permitirCarga = permitirCarga)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                cancion.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (esActual) FontWeight.Bold else FontWeight.Medium,
                color = if (esActual) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                cancion.detalle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!modoSeleccion) {
            if (esActual) {
                Icon(
                    Iconos.Ecualizador,
                    contentDescription = "Reproduciendo",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onMenu) {
                Icon(painter = iconoMenu, contentDescription = "Más opciones de la canción")
            }
        }
    }
}

@Composable
fun DialogoNombre(
    titulo: String,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit
) {
    var texto by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it },
                singleLine = true,
                label = { Text("Nombre") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmar(texto.trim()) },
                enabled = texto.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } }
    )
}

// Barra que sustituye a la cabecera mientras hay canciones seleccionadas
@Composable
private fun BarraSeleccion(
    total: Int,
    onCerrar: () -> Unit,
    onTodas: () -> Unit,
    onAgregar: () -> Unit,
    onCompartir: () -> Unit,
    onEliminar: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCerrar) {
                Icon(Iconos.Cerrar, contentDescription = "Cancelar selección")
            }
            Text(
                if (total == 1) "1 seleccionada" else "$total seleccionadas",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onTodas) { Text("Todas") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = onAgregar) { Text("A una lista") }
            TextButton(onClick = onCompartir) { Text("Compartir") }
            TextButton(
                onClick = onEliminar,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Eliminar") }
        }
    }
}

// ---------- Pestaña Canciones ----------

@Composable
fun PantallaCanciones(
    canciones: List<Song>,
    cargado: Boolean,
    listas: List<ListaConConteo>,
    idActual: Long?,
    onReproducir: (List<Song>, Int) -> Unit,
    onAgregarALista: (List<Song>, Long) -> Unit,
    onCrearListaConCanciones: (String, List<Song>) -> Unit,
    onCompartir: (List<Song>) -> Unit,
    onEliminar: (List<Song>) -> Unit,
    onActualizar: () -> Unit
) {
    val context = LocalContext.current
    val foco = LocalFocusManager.current
    val vibracion = LocalHapticFeedback.current
    val iconoMenu = rememberVectorPainter(Iconos.MasOpciones)
    val iconoNota = rememberVectorPainter(Iconos.Nota)

    var busqueda by rememberSaveable { mutableStateOf("") }
    var filtro by rememberSaveable { mutableStateOf(0) } // 0 Todas, 1 Recientes, 2 Favoritas
    var seleccion by remember { mutableStateOf(setOf<Long>()) }
    var objetivo by remember { mutableStateOf<List<Song>>(emptyList()) }
    var menuDe by remember { mutableStateOf<Song?>(null) }
    var dialogoLista by remember { mutableStateOf(false) }
    var dialogoNueva by remember { mutableStateOf(false) }
    var confirmarEliminar by remember { mutableStateOf(false) }
    var menuOrden by remember { mutableStateOf(false) }

    val orden = Ajustes.orden
    val favoritas = Favoritas.ids
    var barraActiva by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    // Las carátulas solo se cargan cuando la lista deja de moverse
    val permitirCarga: () -> Boolean = remember(listState) { { !listState.isScrollInProgress && !barraActiva } }
    LaunchedEffect(canciones) { Caratulas.precargar(context, canciones, permitirCarga) }

    // Al cambiar el orden o el filtro, la lista vuelve al principio
    LaunchedEffect(orden, filtro) { listState.scrollToItem(0) }

    val ordenadas = remember(canciones, orden, filtro, favoritas) {
        when (filtro) {
            1 -> {
                val limite = System.currentTimeMillis() / 1000 - 30L * 24 * 3600
                canciones.filter { it.fecha >= limite }.sortedByDescending { it.fecha }
            }
            2 -> ordenar(canciones.filter { it.id in favoritas }, orden)
            else -> ordenar(canciones, orden)
        }
    }

    // Texto normalizado de cada canción, calculado una sola vez por lista
    val indice = remember(ordenadas) {
        ordenadas.map { it to normalizar("${it.title} ${it.artist}") }
    }
    val filtradas = remember(indice, busqueda) {
        val q = normalizar(busqueda.trim())
        if (q.isEmpty()) ordenadas else indice.filter { it.second.contains(q) }.map { it.first }
    }
    val seleccionadas = remember(seleccion, canciones) {
        canciones.filter { it.id in seleccion }
    }

    // "Atrás" cancela la selección
    BackHandler(enabled = seleccion.isNotEmpty()) { seleccion = emptySet() }

    Column(modifier = Modifier.fillMaxSize()) {
        if (seleccion.isEmpty()) {
            // ----- Cabecera -----
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (busqueda.isBlank() && filtro == 0) "${canciones.size} canciones"
                        else "${filtradas.size} de ${canciones.size}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Biblioteca de música",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    BotonCircular(Iconos.Ordenar, "Ordenar canciones", { menuOrden = true })
                    DropdownMenu(expanded = menuOrden, onDismissRequest = { menuOrden = false }) {
                        OrdenCanciones.entries.forEach { opcion ->
                            DropdownMenuItem(
                                text = {
                                    Text((if (opcion == orden) "✓  " else "     ") + opcion.etiqueta)
                                },
                                onClick = {
                                    Ajustes.ponerOrden(context, opcion)
                                    menuOrden = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                BotonCircular(Iconos.Actualizar, "Actualizar biblioteca", onActualizar)
            }

            OutlinedTextField(
                value = busqueda,
                onValueChange = { busqueda = it },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Buscar canción o artista") },
                leadingIcon = { Icon(Iconos.Buscar, contentDescription = null) },
                trailingIcon = {
                    if (busqueda.isNotEmpty()) {
                        IconButton(onClick = { busqueda = "" }) {
                            Icon(Iconos.Cerrar, contentDescription = "Borrar búsqueda")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Todas", "Recientes", "Favoritas").forEachIndexed { i, texto ->
                    FilterChip(
                        selected = filtro == i,
                        onClick = { filtro = i },
                        label = { Text(texto) }
                    )
                }
            }
            Spacer(modifier = Modifier.size(4.dp))
        } else {
            BarraSeleccion(
                total = seleccion.size,
                onCerrar = { seleccion = emptySet() },
                onTodas = { seleccion = filtradas.map { it.id }.toSet() },
                onAgregar = {
                    objetivo = seleccionadas
                    dialogoLista = true
                },
                onCompartir = {
                    onCompartir(seleccionadas)
                    seleccion = emptySet()
                },
                onEliminar = {
                    objetivo = seleccionadas
                    confirmarEliminar = true
                }
            )
        }

        when {
            cargado && canciones.isEmpty() -> {
                Text(
                    "No se encontraron canciones. Copia música al teléfono y pulsa Actualizar.",
                    modifier = Modifier.padding(24.dp)
                )
            }
            filtradas.isEmpty() && busqueda.isNotBlank() -> {
                Text("Sin resultados.", modifier = Modifier.padding(24.dp))
            }
            filtradas.isEmpty() && filtro == 2 -> {
                Text(
                    "Aún no tienes favoritas. Toca el corazón en el reproductor o usa el menú ⋮ de una canción.",
                    modifier = Modifier.padding(24.dp)
                )
            }
            filtradas.isEmpty() && filtro == 1 -> {
                Text(
                    "No hay canciones añadidas en los últimos 30 días.",
                    modifier = Modifier.padding(24.dp)
                )
            }
            else -> {
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(
                            filtradas,
                            key = { _, c -> c.id },
                            contentType = { _, _ -> "cancion" }
                        ) { posicion, cancion ->
                            FilaCancionSeleccion(
                                cancion = cancion,
                                seleccionada = cancion.id in seleccion,
                                modoSeleccion = seleccion.isNotEmpty(),
                                esActual = cancion.id == idActual,
                                permitirCarga = permitirCarga,
                                iconoMenu = iconoMenu,
                                iconoNota = iconoNota,
                                onClick = {
                                    if (seleccion.isNotEmpty()) {
                                        seleccion = if (cancion.id in seleccion) {
                                            seleccion - cancion.id
                                        } else {
                                            seleccion + cancion.id
                                        }
                                    } else {
                                        foco.clearFocus()
                                        onReproducir(filtradas, posicion)
                                    }
                                },
                                onLongClick = {
                                    vibracion.performHapticFeedback(HapticFeedbackType.LongPress)
                                    seleccion = if (cancion.id in seleccion) {
                                        seleccion - cancion.id
                                    } else {
                                        seleccion + cancion.id
                                    }
                                },
                                onMenu = { menuDe = cancion }
                            )
                        }
                    }
                    // En orden alfabético la burbuja muestra la letra; en los demás, la posición
                    BarraRapida(
                        listState = listState,
                        total = filtradas.size,
                        onArrastre = { barraActiva = it },
                        etiqueta = { i ->
                            when (orden) {
                                OrdenCanciones.TITULO_ASC, OrdenCanciones.TITULO_DESC ->
                                    letraDe(filtradas.getOrNull(i)?.title ?: "")
                                OrdenCanciones.ARTISTA_ASC, OrdenCanciones.ARTISTA_DESC ->
                                    letraDe(filtradas.getOrNull(i)?.artist ?: "")
                                else -> (i + 1).toString()
                            }
                        }
                    )
                }
            }
        }
    }

    // ----- Menú ⋮ de una canción -----
    menuDe?.let { c ->
        val esFavorita = c.id in favoritas
        AlertDialog(
            onDismissRequest = { menuDe = null },
            title = { Text(c.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    OpcionMenu(if (esFavorita) "Quitar de favoritas" else "Añadir a favoritas") {
                        Favoritas.alternar(context, c.id)
                        menuDe = null
                    }
                    OpcionMenu("Añadir a una lista") {
                        objetivo = listOf(c)
                        menuDe = null
                        dialogoLista = true
                    }
                    OpcionMenu("Compartir") {
                        onCompartir(listOf(c))
                        menuDe = null
                    }
                    OpcionMenu("Seleccionar varias") {
                        seleccion = setOf(c.id)
                        menuDe = null
                    }
                    OpcionMenu("Eliminar", MaterialTheme.colorScheme.error) {
                        objetivo = listOf(c)
                        menuDe = null
                        confirmarEliminar = true
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuDe = null }) { Text("Cerrar") } }
        )
    }

    // ----- Diálogo: elegir lista -----
    if (dialogoLista) {
        AlertDialog(
            onDismissRequest = { dialogoLista = false },
            title = {
                Text(
                    if (objetivo.size == 1) "Añadir 1 canción a una lista"
                    else "Añadir ${objetivo.size} canciones a una lista"
                )
            },
            text = {
                LazyColumn {
                    item {
                        TextButton(
                            onClick = {
                                dialogoLista = false
                                dialogoNueva = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("+ Nueva lista…") }
                    }
                    items(listas, key = { it.id }) { lista ->
                        TextButton(
                            onClick = {
                                onAgregarALista(objetivo, lista.id)
                                Toast.makeText(
                                    context,
                                    "Añadidas a \"${lista.nombre}\"",
                                    Toast.LENGTH_SHORT
                                ).show()
                                seleccion = emptySet()
                                dialogoLista = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("${lista.nombre} (${lista.total})") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { dialogoLista = false }) { Text("Cancelar") }
            }
        )
    }

    // ----- Diálogo: nueva lista con las canciones elegidas -----
    if (dialogoNueva) {
        DialogoNombre(
            titulo = "Nueva lista",
            onConfirmar = { nombre ->
                onCrearListaConCanciones(nombre, objetivo)
                Toast.makeText(context, "Lista \"$nombre\" creada", Toast.LENGTH_SHORT).show()
                seleccion = emptySet()
                dialogoNueva = false
            },
            onCancelar = { dialogoNueva = false }
        )
    }

    // ----- Confirmación de borrado -----
    if (confirmarEliminar) {
        AlertDialog(
            onDismissRequest = { confirmarEliminar = false },
            title = {
                Text(
                    if (objetivo.size == 1) "¿Eliminar 1 canción?"
                    else "¿Eliminar ${objetivo.size} canciones?"
                )
            },
            text = { Text("Se borrarán los archivos del teléfono. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmarEliminar = false
                        onEliminar(objetivo)
                        seleccion = emptySet()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarEliminar = false }) { Text("Cancelar") }
            }
        )
    }
}

// ---------- Pestaña Listas ----------

@Composable
fun PantallaListas(
    dao: ListasDao,
    listas: List<ListaConConteo>,
    canciones: List<Song>,
    onReproducir: (List<Song>, Int) -> Unit
) {
    var abiertaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var dialogoNueva by remember { mutableStateOf(false) }
    var busqueda by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val abierta = listas.find { it.id == abiertaId }

    // El botón "atrás" del teléfono vuelve de la lista abierta a la lista de listas
    BackHandler(enabled = abiertaId != null) { abiertaId = null }

    val filtradas = remember(listas, busqueda) {
        val q = normalizar(busqueda.trim())
        if (q.isEmpty()) listas else listas.filter { normalizar(it.nombre).contains(q) }
    }

    if (abierta != null) {
        DetalleLista(
            dao = dao,
            lista = abierta,
            canciones = canciones,
            onVolver = { abiertaId = null },
            onReproducir = onReproducir
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (listas.size == 1) "1 lista" else "${listas.size} listas",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Tus listas de reproducción",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { dialogoNueva = true }) {
                    Icon(Iconos.Agregar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nueva lista")
                }
            }

            OutlinedTextField(
                value = busqueda,
                onValueChange = { busqueda = it },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Buscar en tus listas…") },
                leadingIcon = { Icon(Iconos.Buscar, contentDescription = null) },
                trailingIcon = {
                    if (busqueda.isNotEmpty()) {
                        IconButton(onClick = { busqueda = "" }) {
                            Icon(Iconos.Cerrar, contentDescription = "Borrar búsqueda")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            )

            when {
                listas.isEmpty() -> {
                    Text(
                        "Crea tu primera lista con el botón de arriba, o mantén pulsada una canción en la pestaña Canciones para añadirla a una lista.",
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                filtradas.isEmpty() -> {
                    Text("Sin resultados.", modifier = Modifier.padding(horizontal = 20.dp))
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtradas, key = { it.id }, contentType = { "lista" }) { lista ->
                            Tarjeta(onClick = { abiertaId = lista.id }, relleno = 12.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconoLista(lista, 52.dp)
                                    Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                        Text(
                                            lista.nombre,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            textoCanciones(lista.total),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Iconos.Derecha,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (dialogoNueva) {
        DialogoNombre(
            titulo = "Nueva lista",
            onConfirmar = { nombre ->
                scope.launch { dao.crearLista(ListaEntity(nombre = nombre)) }
                dialogoNueva = false
            },
            onCancelar = { dialogoNueva = false }
        )
    }
}

@Composable
fun DetalleLista(
    dao: ListasDao,
    lista: ListaConConteo,
    canciones: List<Song>,
    onVolver: () -> Unit,
    onReproducir: (List<Song>, Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    var confirmarEliminar by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val permitirCarga: () -> Boolean = remember(listState) { { !listState.isScrollInProgress } }

    // IDs guardados en la base de datos, siempre actualizados
    val ids by remember(lista.id) { dao.observarIdsDeLista(lista.id) }
        .collectAsState(initial = emptyList<Long>())

    // Cruzamos los IDs con las canciones que existen ahora en el teléfono.
    // Si alguna se borró del dispositivo, simplemente no aparece.
    val porId = remember(canciones) { canciones.associateBy { it.id } }
    val cola = remember(ids, porId) { ids.mapNotNull { porId[it] } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onVolver) { Text("← Listas") }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = { confirmarEliminar = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Eliminar lista") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconoLista(lista, 72.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    lista.nombre,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    textoCanciones(cola.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = { onReproducir(cola, 0) },
            enabled = cola.isNotEmpty(),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Icon(Iconos.Play, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Reproducir lista")
        }

        if (cola.isEmpty()) {
            Text(
                "Esta lista está vacía. Mantén pulsada una canción en la pestaña Canciones o usa su menú ⋮ para añadirla.",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        } else {
            LazyColumn(state = listState) {
                itemsIndexed(
                    cola,
                    key = { _, c -> c.id },
                    contentType = { _, _ -> "cancion" }
                ) { posicion, cancion ->
                    FilaCancion(
                        cancion = cancion,
                        icono = Iconos.Cerrar,
                        descripcionAccion = "Quitar de la lista",
                        onClick = { onReproducir(cola, posicion) },
                        onAccion = {
                            scope.launch { dao.quitarCancion(lista.id, cancion.id) }
                        },
                        permitirCarga = permitirCarga
                    )
                }
            }
        }
    }

    if (confirmarEliminar) {
        AlertDialog(
            onDismissRequest = { confirmarEliminar = false },
            title = { Text("¿Eliminar \"${lista.nombre}\"?") },
            text = { Text("Las canciones no se borran del teléfono, solo la lista.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { dao.eliminarLista(lista.id) }
                    confirmarEliminar = false
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarEliminar = false }) { Text("Cancelar") }
            }
        )
    }
}