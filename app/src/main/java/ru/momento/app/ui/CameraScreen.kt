package ru.momento.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import android.os.StatFs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CameraScreen(
    roomNames: List<Pair<String, String>> = emptyList(),
    verifiedOwnerId: String,
    selectedRoomId: String? = null,
    onRoomSelected: (String) -> Unit = {},
    onSaved: (File, Long, String?) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasAudioPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activeCamera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    val cameraState = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val cameraInfo = activeCamera?.cameraInfo
    val zoomRange = cameraInfo?.zoomState?.value
    val minZoom = zoomRange?.minZoomRatio ?: 1f
    val maxZoom = zoomRange?.maxZoomRatio ?: 1f
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var previewStreaming by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    var activeOutput by remember { mutableStateOf<File?>(null) }
    val cancelledPaths = remember { mutableSetOf<String>() }
    var secondsLeft by remember { mutableIntStateOf(5) }
    var secondsElapsed by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        permissionDenied = !hasCameraPermission
    }
    fun requestPermissions() {
        val missing = buildList {
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasAudioPermission) add(Manifest.permission.RECORD_AUDIO)
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }
    LaunchedEffect(Unit) { requestPermissions() }
    BackHandler { if (!isBusy) onClose() }

    val screenActive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    val latestRecording = rememberUpdatedState(recording)
    val latestCameraProvider = rememberUpdatedState(cameraProvider)
    DisposableEffect(lifecycleOwner) {
        onDispose {
            // Leaving the camera finalizes a clip. Only the explicit cancel action discards it.
            screenActive.set(false)
            latestRecording.value?.stop()
            latestCameraProvider.value?.unbindAll()
        }
    }

    // Only the finalized event can commit a moment. A timer never marks recording successful.
    LaunchedEffect(isRecording, startedAt) {
        if (isRecording) {
            while (isRecording) {
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                secondsElapsed = (elapsed / 1_000).toInt().coerceAtMost(5)
                secondsLeft = (5 - secondsElapsed).coerceAtLeast(0)
                if (elapsed >= 4_800L) {
                    recording?.stop()
                    break
                }
                delay(100)
            }
        }
    }

    var roomPickerOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onClose, enabled = !isBusy) { Text("Закрыть") }
            Text(if (isRecording) "Запись: ${secondsLeft}с" else "Момент 2–5 секунд", color = Color.White)
        }

        if (!isBusy && roomNames.isNotEmpty()) {
            val chosen = roomNames.firstOrNull { it.first == selectedRoomId }?.second ?: "Выбрать комнату"
            OutlinedButton(onClick = { roomPickerOpen = !roomPickerOpen }) {
                Text("Комната: $chosen ▾")
            }
            if (roomPickerOpen) {
                roomNames.forEach { (id, title) ->
                    OutlinedButton(onClick = { onRoomSelected(id); roomPickerOpen = false }) {
                        Text(title)
                    }
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(MaterialTheme.shapes.extraLarge)
            .pointerInput(activeCamera) {
                detectTransformGestures { _, _, gesture, _ ->
                    val cam = activeCamera ?: return@detectTransformGestures
                    val current = cameraState.floatValue
                    val newZoom = (current * gesture).coerceIn(minZoom, maxZoom)
                    cameraState.floatValue = newZoom
                    cam.cameraControl.setZoomRatio(newZoom)
                }
            }) {
            when {
                hasCameraPermission -> {
                    AndroidView(
                        factory = { viewContext ->
                            PreviewView(viewContext).also { previewView ->
                                previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
                                previewView.previewStreamState.observe(lifecycleOwner) { state ->
                                    previewStreaming = state == PreviewView.StreamState.STREAMING
                                }
                                val future = ProcessCameraProvider.getInstance(viewContext)
                                future.addListener({
                                    if (!screenActive.get()) return@addListener
                                    try {
                                        val provider = future.get()
                                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                                        val recorder = Recorder.Builder()
                                            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                                            .build()
                                        val capture = VideoCapture.withOutput(recorder)
                                        provider.unbindAll()
                                        val camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                                        camera.cameraInfo.zoomState.value?.let { zoom ->
                                            camera.cameraControl.setZoomRatio(cameraState.floatValue.coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio))
                                        }
                                        videoCapture = capture
                                        cameraProvider = provider
                                        activeCamera = camera
                                    } catch (exception: Exception) {
                                        errorMessage = "Камера недоступна: ${exception.localizedMessage ?: "ошибка"}"
                                    }
                                }, mainExecutor)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = { it.previewStreamState.removeObservers(lifecycleOwner) },
                        update = {}
                    )
                    if (!previewStreaming && errorMessage == null) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (permissionDenied) "Для записи MOMENTO нужен доступ к камере." else "Запрашиваем доступ к камере…", color = Color.White)
                        if (permissionDenied) {
                            OutlinedButton(onClick = ::requestPermissions) { Text("Разрешить камеру") }
                        }
                    }
                }
            }
            if (isRecording) {
                Row(Modifier.align(Alignment.TopCenter).padding(16.dp).clip(CircleShape).background(Color.Red).padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MomentoLiveDot()
                    Text("REC  ${secondsLeft}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        errorMessage?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(8.dp)) }

        MomentoRecordingStatus(isRecording, secondsElapsed)
        Text(if (isRecording) "Не закрывай камеру до сохранения" else "Только камера · без загрузки готовых видео",
            color = Color.LightGray, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
        Box(Modifier.padding(bottom = 16.dp).size(92.dp), contentAlignment = Alignment.Center) {
            Button(
                onClick = {
                    if (isBusy || !previewStreaming) return@Button
                    val capture = videoCapture ?: return@Button
                    val directory = File(context.filesDir, "moments_${ru.momento.app.data.LocalMomentDatabase.databaseNameForAccount(verifiedOwnerId).removeSuffix(".db")}").apply { mkdirs() }
                    if (!directory.isDirectory || StatFs(directory.absolutePath).availableBytes < 30L * 1024 * 1024) {
                        errorMessage = "Недостаточно места для записи момента."
                        return@Button
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
                    val output = File(directory, "moment_$stamp.mp4")
                    val options = FileOutputOptions.Builder(output).build()
                    val destinationRoomId = selectedRoomId
                    errorMessage = null
                    secondsElapsed = 0
                    secondsLeft = 5
                    isBusy = true
                    activeOutput = output
                    try {
                    val pending = capture.output.prepareRecording(context, options)
                    if (hasAudioPermission) pending.withAudioEnabled()
                    recording = pending.start(mainExecutor) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> { startedAt = SystemClock.elapsedRealtime(); isRecording = true }
                            is VideoRecordEvent.Finalize -> {
                                isRecording = false
                                recording = null
                                val cancelled = cancelledPaths.remove(output.absolutePath)
                                activeOutput = null
                                val validEvent = !event.hasError() ||
                                    event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
                                // Complete the file check even if the camera has left composition.
                                CoroutineScope(Dispatchers.Main.immediate).launch {
                                    val duration = withContext(Dispatchers.IO) {
                                        val measured = if (!cancelled && validEvent && output.isFile && output.length() > 0) {
                                            val retriever = MediaMetadataRetriever()
                                            try {
                                                retriever.setDataSource(output.absolutePath)
                                                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                                    ?.toLongOrNull() ?: 0L
                                                duration.takeIf { duration in 2_000L..5_000L }
                                            } catch (_: Exception) {
                                                null
                                            } finally {
                                                runCatching { retriever.release() }
                                            }
                                        } else null
                                        if (measured == null) output.delete()
                                        measured
                                    }
                                    isBusy = false
                                    if (duration != null) onSaved(output, duration, destinationRoomId)
                                    else errorMessage = when {
                                        cancelled -> "Запись отменена"
                                        validEvent -> "Видео не прошло проверку длительности. Попробуй записать ещё раз."
                                        else -> "Не удалось сохранить видео. Попробуй ещё раз."
                                    }
                                }
                            }
                        }
                    }
                    } catch (e: Exception) {
                        isBusy = false
                        isRecording = false
                        recording = null
                        activeOutput = null
                        output.delete()
                        errorMessage = "Не удалось начать запись: ${e.localizedMessage ?: "ошибка камеры"}"
                    }
                },
                enabled = hasCameraPermission && previewStreaming && videoCapture != null && !isBusy,
                modifier = Modifier.size(82.dp).semantics {
                    contentDescription = "Записать момент"
                },
                shape = CircleShape,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (isBusy) 32.dp else 54.dp)
                        .background(if (isBusy) Color(0xFF8BB9FF) else Color.White,
                            if (isBusy) MaterialTheme.shapes.small else CircleShape))
                }
            }
            if (isRecording) MomentoRecordProgressRing(progress = secondsElapsed / 5f, modifier = Modifier.size(92.dp))
        }
            if (isRecording && secondsElapsed >= 2) {
                OutlinedButton(onClick = { recording?.stop() }, modifier = Modifier.padding(bottom = 8.dp)) { Text("Завершить момент") }
            }
            if (isBusy) {
                OutlinedButton(onClick = {
                    // CameraX finalize may still arrive; discard its output, never publish cancellation.
                    activeOutput?.let { cancelled ->
                        // Mark cancellation via a stable path; finalize checks this flag.
                        cancelledPaths.add(cancelled.absolutePath)
                    }
                    recording?.stop()
                }, modifier = Modifier.padding(bottom = 8.dp)) { Text("Отменить запись") }
            }
    }
}
