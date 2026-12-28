package ru.momento.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteCustomEmoji

@Composable
internal fun CustomEmojiManager(accessToken: String, apiClient: MomentoApiClient) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shortcode by remember { mutableStateOf("") }
    var selectedImage by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf(emptyList<RemoteCustomEmoji>()) }
    var limit by remember { mutableIntStateOf(0) }
    var used by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            runCatching { apiClient.listCustomEmojis(accessToken) }
                .onSuccess { library -> items = library.items; limit = library.limit; used = library.used }
                .onFailure { message = it.message ?: "Не удалось загрузить эмодзи" }
        }
    }
    LaunchedEffect(accessToken) { reload() }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    check(bounds.outWidth in 1..32768 && bounds.outHeight in 1..32768 &&
                        bounds.outWidth.toLong() * bounds.outHeight.toLong() <= 200_000_000L) {
                        "Недопустимый размер изображения"
                    }
                    var sample = 1
                    while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val source = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    } ?: throw IllegalArgumentException("Не удалось прочитать изображение")
                    val ratio = minOf(1f, 128f / source.width, 128f / source.height)
                    val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(source,
                        (source.width * ratio).toInt().coerceAtLeast(1),
                        (source.height * ratio).toInt().coerceAtLeast(1), true) else source
                    val output = java.io.ByteArrayOutputStream()
                    check(scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Не удалось обработать PNG" }
                    check(output.size() <= 256 * 1024) { "Файл слишком большой: максимум 256 КБ" }
                    "data:image/png;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                }
            }
            result.onSuccess { selectedImage = it; message = "Изображение подготовлено" }
                .onFailure { message = it.message ?: "Не удалось обработать изображение" }
            busy = false
        }
    }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            JournalHeading("Реакции", "Кастомные эмодзи")
            if (limit > 0) LinearProgressIndicator(progress = { (used.toFloat() / limit).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Text("Использовано: $used из $limit. Новые эмодзи появляются после проверки модератором.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = shortcode, onValueChange = { shortcode = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(32) },
                label = { Text("Название, например momo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { imagePicker.launch("image/*") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (selectedImage == null) "Выбрать изображение" else "Изображение выбрано · заменить")
            }
            Button(onClick = {
                val image = selectedImage ?: return@Button
                busy = true
                scope.launch {
                    runCatching { apiClient.createCustomEmoji(accessToken, shortcode, image) }
                        .onSuccess {
                            message = "Отправлено на модерацию"
                            shortcode = ""
                            selectedImage = null
                            reload()
                        }
                        .onFailure { message = it.message ?: "Не удалось отправить эмодзи" }
                    busy = false
                }
            }, enabled = !busy && limit > used && shortcode.matches(Regex("[a-z0-9_]{2,32}")) && selectedImage != null,
                modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Обработка…" else "Отправить на проверку") }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            items.filter { it.isMine }.forEach { emoji ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(":${emoji.shortcode}:")
                        Text(if (emoji.moderation == "VISIBLE") "Опубликован" else if (emoji.moderation == "PENDING") "На модерации" else "Недоступен",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        busy = true
                        scope.launch {
                            runCatching { apiClient.deleteCustomEmoji(accessToken, emoji.id) }
                                .onSuccess { message = "Эмодзи удалён"; reload() }
                                .onFailure { message = it.message ?: "Не удалось удалить эмодзи" }
                            busy = false
                        }
                    }, enabled = !busy) { Text("Удалить") }
                }
            }
        }
    }
}
