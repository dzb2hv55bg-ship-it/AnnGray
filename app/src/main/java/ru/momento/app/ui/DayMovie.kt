package ru.momento.app.ui

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.momento.app.data.LocalMoment
import java.io.File

/** Persistent app-owned folder for generated MOMENTO films (not the evictable cache directory). */
internal fun momentoMovieDirectory(context: Context): File {
    val root = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES)
        ?: File(context.filesDir, "Movies")
    return File(root, "MOMENTO").apply {
        if (!isDirectory && !mkdirs()) throw java.io.IOException("Cannot create MOMENTO movie folder")
    }
}
/**
 * "Фильм дня": stitches today's moments into one clip with media3 Transformer
 * AndroidX Media3 Transformer API; no FFmpeg or third-party editor code is used.
 */
@OptIn(UnstableApi::class)
class DayMovieExporter(private val context: Context) {
    suspend fun export(moments: List<LocalMoment>, outputFile: File): File = withContext(Dispatchers.IO) {
        require(moments.size >= 2) { "At least two moments are required to make a film" }
        val inputFiles = moments.sortedBy { it.capturedAtMillis }.map { File(it.localPath) }
        require(inputFiles.all { it.isFile && it.length() > 0L }) {
            "One or more source moments are missing"
        }

        val parent = outputFile.absoluteFile.parentFile
            ?: throw java.io.IOException("Export directory is unavailable")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw java.io.IOException("Cannot create export directory")
        }
        // Keep the staging file beside the destination so promotion is a same-volume rename.
        val stagingFile = File(
            parent,
            ".${outputFile.nameWithoutExtension}.${java.util.UUID.randomUUID()}.pending.mp4"
        )

        try {
            val items = inputFiles.map { file ->
                EditedMediaItem.Builder(MediaItem.fromUri(android.net.Uri.fromFile(file))).build()
            }
            val composition = Composition.Builder(EditedMediaItemSequence.Builder(items).build()).build()

            // Media3 Transformer must be created, used and cancelled on the application thread.
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                kotlinx.coroutines.withTimeout(300_000L) {
                    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { continuation ->
                        val transformer = Transformer.Builder(context.applicationContext).build()
                        transformer.addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (continuation.isActive) {
                                    continuation.resumeWith(Result.success(Unit))
                                }
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exception: ExportException
                            ) {
                                if (continuation.isActive) {
                                    continuation.resumeWith(Result.failure(exception))
                                }
                            }
                        })
                        continuation.invokeOnCancellation {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                runCatching { transformer.cancel() }
                            }
                        }
                        try {
                            transformer.start(composition, stagingFile.absolutePath)
                        } catch (exception: Exception) {
                            if (continuation.isActive) {
                                continuation.resumeWith(Result.failure(exception))
                            }
                        }
                    }
                }
            }

            if (!stagingFile.isFile || stagingFile.length() == 0L) {
                throw java.io.IOException("Media3 completed without producing a valid film")
            }
            publishMomentoFileAtomically(stagingFile, outputFile)
            outputFile
        } catch (exception: Exception) {
            stagingFile.delete()
            throw exception
        }
    }
}

@Composable
fun DayMovieCard(moments: List<LocalMoment>, context: Context) {
    val todayStart = remember { java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis }
    val todayMoments = remember(moments) { moments.filter { it.capturedAtMillis >= todayStart } }
    if (todayMoments.size < 2) return
    var exporting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Фильм дня", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Сегодня снято ${todayMoments.size} моментов — склей их в один ролик.",
                style = MaterialTheme.typography.bodyMedium)
            if (done) Text("Фильм сохранён в папке MOMENTO на устройстве",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            error?.let { Text("Не удалось склеить: ${it}", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                if (exporting) return@Button
                exporting = true; error = null; done = false
                scope.launch {
                    try {
                        val dir = momentoMovieDirectory(context)
                        DayMovieExporter(context).export(todayMoments, File(dir, "momento_day.mp4"))
                        done = true
                    } catch (e: Exception) { error = e.message ?: "ошибка экспорта" }
                    finally { exporting = false }
                }
            }, enabled = !exporting) { Text(if (exporting) "Склеиваю…" else "Собрать фильм дня") }
        }
    }
}
