package com.zajesoft.musicplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.CancellationSignal
import android.os.Process
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.graphics.painter.Painter

// La caché usa 1/16 de la memoria máxima de la app (entre 6 y 20 MB)
private fun tamanoCacheKb(): Int {
    val kb = (Runtime.getRuntime().maxMemory() / 1024 / 16).toInt()
    return kb.coerceIn(6 * 1024, 20 * 1024)
}

object Caratulas {
    // 96 px bastan para una miniatura de 48 dp
    private const val TAMANO_PX = 96

    // Las canciones sin carátula se vuelven a intentar pasados 7 días
    private const val VIGENCIA_SIN_CARATULA_MS = 7L * 24 * 3600 * 1000

    private val cache = object : LruCache<Long, Bitmap>(tamanoCacheKb()) {
        override fun sizeOf(key: Long, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    // Canciones sin carátula: no se vuelve a intentar en esta sesión
    private val sinCaratula: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    // Lecturas lentas desde el archivo de audio (filas visibles)
    private val limite = Semaphore(3)

    // Lecturas rápidas de la miniatura guardada en disco
    private val limiteDisco = Semaphore(2)

    // Precarga en segundo plano: de una en una
    private val limitePrecarga = Semaphore(1)

    @Volatile
    private var carpetaCache: File? = null

    private fun dirCache(context: Context): File =
        carpetaCache ?: File(context.applicationContext.cacheDir, "caratulas").also {
            it.mkdirs()
            carpetaCache = it
        }

    // Una marca ".none" indica que esa canción no tiene carátula (vale 7 días)
    private fun marcaSinVigente(dir: File, id: Long): Boolean {
        val marca = File(dir, "$id.none")
        if (!marca.exists()) return false
        if (System.currentTimeMillis() - marca.lastModified() < VIGENCIA_SIN_CARATULA_MS) return true
        marca.delete()
        return false
    }

    fun enCache(id: Long): Bitmap? = cache.get(id)

    fun sabidaSinCaratula(id: Long): Boolean = id in sinCaratula

    // RÁPIDA: lee la miniatura ya guardada en disco (unos pocos milisegundos)
    suspend fun deDisco(context: Context, cancion: Song): Bitmap? {
        cache.get(cancion.id)?.let { return it }
        if (cancion.id in sinCaratula) return null

        return limiteDisco.withPermit {
            withContext(Dispatchers.IO) {
                val dir = dirCache(context)
                if (marcaSinVigente(dir, cancion.id)) {
                    sinCaratula.add(cancion.id)
                    return@withContext null
                }
                val archivo = File(dir, "${cancion.id}.jpg")
                if (!archivo.exists()) return@withContext null
                val opciones = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = BitmapFactory.decodeFile(archivo.path, opciones)
                if (bmp != null) cache.put(cancion.id, bmp) else archivo.delete()
                bmp
            }
        }
    }

    // LENTA: primero el disco; si no está, se lee del archivo de audio y se guarda
    suspend fun cargar(context: Context, cancion: Song): Bitmap? {
        deDisco(context, cancion)?.let { return it }
        if (cancion.id in sinCaratula) return null
        return limite.withPermit { leerYGuardar(context, cancion, enMemoria = true) }
    }

    // Guarda en disco las miniaturas que falten, solo cuando la lista está quieta
    suspend fun precargar(
        context: Context,
        canciones: List<Song>,
        puedeTrabajar: () -> Boolean
    ) {
        delay(3000) // deja que la pantalla se asiente antes de empezar
        for (c in canciones) {
            yield()
            while (!puedeTrabajar()) delay(300)
            if (c.id in sinCaratula) continue
            val yaResuelta = withContext(Dispatchers.IO) {
                val dir = dirCache(context)
                File(dir, "${c.id}.jpg").exists() || marcaSinVigente(dir, c.id)
            }
            if (yaResuelta) continue
            limitePrecarga.withPermit { leerYGuardar(context, c, enMemoria = false) }
            delay(40)
        }
    }

    private suspend fun leerYGuardar(
        context: Context,
        cancion: Song,
        enMemoria: Boolean
    ): Bitmap? = withContext(Dispatchers.IO) {
        // Trabajo de fondo: que no le quite procesador a la pantalla
        val prioridadAnterior = Process.getThreadPriority(Process.myTid())
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        val senal = CancellationSignal()
        // Si la fila sale de pantalla, la lectura en curso se aborta
        val aviso = coroutineContext[Job]?.invokeOnCompletion { causa ->
            if (causa != null) senal.cancel()
        }
        try {
            val bitmap = leer(context.applicationContext, cancion, senal)
            ensureActive() // si se canceló, no guardamos nada
            if (bitmap != null) {
                if (enMemoria) cache.put(cancion.id, bitmap)
                guardar(context, cancion.id, bitmap)
            } else {
                sinCaratula.add(cancion.id)
                marcarSin(context, cancion.id)
            }
            bitmap
        } finally {
            aviso?.dispose()
            Process.setThreadPriority(prioridadAnterior)
        }
    }

    private fun guardar(context: Context, id: Long, bitmap: Bitmap) {
        try {
            val dir = dirCache(context)
            val visible: Bitmap = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                bitmap.config == Bitmap.Config.HARDWARE
            ) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
            } else {
                bitmap
            }
            val temporal = File(dir, "$id.tmp")
            FileOutputStream(temporal).use { visible.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            temporal.renameTo(File(dir, "$id.jpg"))
        } catch (e: Exception) {
            // si no se puede guardar, se seguirá leyendo del audio
        }
    }

    private fun marcarSin(context: Context, id: Long) {
        try {
            File(dirCache(context), "$id.none").createNewFile()
        } catch (e: Exception) {
        }
    }

    private fun leer(context: Context, cancion: Song, senal: CancellationSignal): Bitmap? =
        try {
            val original: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(
                    cancion.uri, Size(TAMANO_PX, TAMANO_PX), senal
                )
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, cancion.uri)
                    retriever.embeddedPicture?.let { decodificar(it) }
                } finally {
                    retriever.release()
                }
            }
            original?.let { reducir(it) }
        } catch (e: Exception) {
            null
        }

    // Si el sistema devuelve una imagen mucho mayor de lo pedido, la reducimos
    private fun reducir(b: Bitmap): Bitmap {
        val mayor = maxOf(b.width, b.height)
        if (mayor <= TAMANO_PX * 3 / 2) return b
        return try {
            val f = TAMANO_PX.toFloat() / mayor
            Bitmap.createScaledBitmap(
                b,
                (b.width * f).toInt().coerceAtLeast(1),
                (b.height * f).toInt().coerceAtLeast(1),
                true
            )
        } catch (e: Exception) {
            b
        }
    }

    // Reduce la imagen al leerla, para no cargar una portada enorme en memoria
    private fun decodificar(bytes: ByteArray): Bitmap? {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, limites)
        var muestra = 1
        while (limites.outWidth / (muestra * 2) >= TAMANO_PX &&
            limites.outHeight / (muestra * 2) >= TAMANO_PX
        ) {
            muestra *= 2
        }
        val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)
    }
}

// permitirCarga: en las listas es "la lista no se está moviendo".
// Solo la lectura LENTA (del archivo de audio) espera a que la lista pare;
// la miniatura guardada en disco se muestra enseguida.
@Composable
fun Caratula(
    cancion: Song,
    tamano: Dp,
    modifier: Modifier = Modifier,
    placeholder: Painter? = null,
    permitirCarga: () -> Boolean = { true }
) {
    val context = LocalContext.current
    var imagen by remember(cancion.id) {
        mutableStateOf(Caratulas.enCache(cancion.id)?.asImageBitmap())
    }

    LaunchedEffect(cancion.id) {
        if (imagen == null && !Caratulas.sabidaSinCaratula(cancion.id)) {
            // Nada de disco ni de audio mientras la lista se mueve
            snapshotFlow { permitirCarga() }.first { it }
            imagen = Caratulas.deDisco(context, cancion)?.asImageBitmap()
            if (imagen == null && !Caratulas.sabidaSinCaratula(cancion.id)) {
                delay(40)
                imagen = Caratulas.cargar(context, cancion)?.asImageBitmap()
            }
        }
    }

    Box(
        modifier = modifier
            .size(tamano)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val img = imagen
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (placeholder != null) {
            Icon(
                painter = placeholder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Icon(
                imageVector = Iconos.Nota,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}