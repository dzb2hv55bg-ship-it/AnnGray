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

/**
 * "Фильм дня": stitches today's moments into one clip with media3 Transformer
 * (approach borrowed from the open-source Video Diary app, no FFmpeg needed).
 */
@OptIn(UnstableApi::class)
class DayMovieExporter(private val context: Context) {
    private var isComplete = false
    private var failure: Exception? = null
    private val listener = object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) { isComplete = true }
        override fun onError(composition: Composition, exportResult: ExportResult, exception: ExportException) { failure = exception }
    }
    private val transformer = Transformer.Builder(context).build().also { it.addListener(listener) }

    suspend fun export(moments: List<LocalMoment>, outputFile: File): File = withContext(Dispatchers.IO) {
        outputFile.delete()
        isComplete = false; failure = null
        val items = moments.map { EditedMediaItem.Builder(MediaItem.fromUri(android.net.Uri.fromFile(File(it.localPath)))).build() }
        val composition = Composition.Builder(EditedMediaItemSequence.Builder(*items.toTypedArray()).build()).build()
        transformer.start(composition, outputFile.absolutePath)
        while (!isComplete && failure == null) Thread.sleep(200)
        failure?.let { throw it }
        outputFile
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
            if (done) Text("Фильм сохранён: Movies/momento_day.mp4",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            error?.let { Text("Не удалось склеить: ${it}", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall) }
            Button(onClick = {
                if (exporting) return@Button
                exporting = true; error = null; done = false
                scope.launch {
                    try {
                        val dir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: context.filesDir, "Movies").apply { mkdirs() }
                        DayMovieExporter(context).export(todayMoments, File(dir, "momento_day.mp4"))
                        done = true
                    } catch (e: Exception) { error = e.message ?: "ошибка экспорта" }
                    finally { exporting = false }
                }
            }, enabled = !exporting) { Text(if (exporting) "Склеиваю…" else "Собрать фильм дня") }
        }
    }
}
