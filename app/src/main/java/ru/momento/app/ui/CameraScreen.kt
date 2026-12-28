package ru.momento.app.ui

import android.Manifest
import androidx.compose.foundation.border
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ru.momento.app.data.CaptureDuration
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CameraScreen(
    roomNames: List<Pair<String, String>> = emptyList(),
    verifiedOwnerId: String,
    selectedRoomId: String? = null,
    maxDurationMs: Long = 2000L,
    onRoomSelected: (String) -> Unit = {},
    onSaved: suspend (File, Long) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val cameraWorkScope = rememberCoroutineScope()
    val maxDurationSeconds = (maxDurationMs / 1000L).toInt().coerceIn(2, 10)
    val effectiveMaxDurationMs = maxDurationSeconds * 1000L
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasAudioPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraRequestCompleted by remember { mutableStateOf(false) }
    val shutterView = androidx.compose.ui.platform.LocalView.current
    var previewSurface by remember { mutableStateOf<PreviewView?>(null) }
    var front by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activeCamera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    val cameraState = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val cameraInfo = activeCamera?.cameraInfo
    val zoomRange = cameraInfo?.zoomState?.value
    val minZoom = zoomRange?.minZoomRatio ?: 1f
    val maxZoom = zoomRange?.maxZoomRatio ?: 1f
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    var activeOutput by remember { mutableStateOf<File?>(null) }
    val cancelledPaths = remember { mutableSetOf<String>() }
    var secondsLeft by remember { mutableIntStateOf(2) }
    var secondsElapsed by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(MomentoFilter.NONE) }

    DisposableEffect(previewSurface, selectedFilter) {
        val preview = previewSurface
        val paint = if (selectedFilter == MomentoFilter.NONE) null else android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(selectedFilter.previewMatrix())
        }
        // COMPATIBLE mode uses a TextureView. Apply grading only to that surface.
        var graded: android.view.TextureView? = null
        fun applyGrade() {
            if (preview == null) return
            val texture = (0 until preview.childCount).map { preview.getChildAt(it) }
                .filterIsInstance<android.view.TextureView>().firstOrNull()
            if (texture != null && graded !== texture) {
                texture.setLayerPaint(paint)
                graded = texture
            }
        }
        val listener = android.view.View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyGrade() }
        preview?.addOnLayoutChangeListener(listener)
        applyGrade()
        onDispose {
            preview?.removeOnLayoutChangeListener(listener)
            graded?.setLayerPaint(null)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        cameraRequestCompleted = true
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                hasAudioPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestOutput = rememberUpdatedState(activeOutput)
    val latestRecording = rememberUpdatedState(recording)
    val latestCameraProvider = rememberUpdatedState(cameraProvider)
    DisposableEffect(lifecycleOwner) {
        onDispose {
            latestOutput.value?.let { cancelledPaths.add(it.absolutePath) }
            latestRecording.value?.stop()
            latestCameraProvider.value?.unbindAll()
        }
    }

    var countdown by remember { mutableIntStateOf(0) }
    var gridVisible by remember { mutableStateOf(true) }
    var countdownEnabled by remember { mutableStateOf(false) }
    var pendingAutoStart by remember { mutableStateOf(false) }
    fun startRecording() {
        if (isBusy) return
        val capture = videoCapture ?: return
        // Freeze the selected filter for this capture; UI state may change before Finalize.
        val filterForRecording = selectedFilter
        val directory = File(context.filesDir, "moments_${ru.momento.app.data.LocalMomentDatabase.databaseNameForAccount(verifiedOwnerId).removeSuffix(".db")}").apply { mkdirs() }
        if (!directory.isDirectory || StatFs(directory.absolutePath).availableBytes < 30L * 1024 * 1024) {
            errorMessage = "Недостаточно места для записи момента."
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        // CameraX writes to a non-recoverable staging name. Only a successfully
        // finalized and duration-checked recording is atomically promoted to .mp4.
        val output = File(directory, "moment_$stamp.pending")
        val finalOutput = File(directory, "moment_$stamp.mp4")
        val options = FileOutputOptions.Builder(output)
            .setDurationLimitMillis(CaptureDuration.recorderLimit(effectiveMaxDurationMs))
            .build()
        errorMessage = null
        secondsElapsed = 0
        secondsLeft = maxDurationSeconds
        isBusy = true
        activeOutput = output
        try {
            val pending = capture.output.prepareRecording(context, options)
            if (hasAudioPermission) pending.withAudioEnabled()
            recording = pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        shutterView.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        startedAt = SystemClock.elapsedRealtime(); isRecording = true }
                    is VideoRecordEvent.Finalize -> {
                        isRecording = false
                        recording = null
                        activeOutput = null
                        if (cancelledPaths.remove(output.absolutePath)) {
                            output.delete()
                            errorMessage = "Запись отменена"
                            isBusy = false
                        } else if ((!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED) &&
                            output.isFile && output.length() > 0L
                        ) {
                            cameraWorkScope.launch {
                                try {
                                    val duration = withContext(Dispatchers.IO) {
                                        val measured = readCaptureDuration(output, effectiveMaxDurationMs)
                                        if (measured != null) {
                                            check(!finalOutput.exists())
                                            publishMomentoFileAtomically(output, finalOutput)
                                        }
                                        measured
                                    }
                                    if (duration == null) {
                                        errorMessage = "Видео не прошло проверку длительности. Попробуй записать ещё раз."
                                        return@launch
                                    }
                                    var applied = false
                                    val savedDuration = if (filterForRecording != MomentoFilter.NONE) {
                                        try {
                                            val filtered = MomentoFilterExporter.apply(context, finalOutput, filterForRecording)
                                            withContext(Dispatchers.IO) {
                                                val filteredDuration = readCaptureDuration(filtered, effectiveMaxDurationMs)
                                                try {
                                                    if (filteredDuration != null) {
                                                        preserveOriginal(finalOutput)
                                                        publishMomentoFileAtomically(filtered, finalOutput)
                                                        applied = true
                                                    }
                                                    filteredDuration ?: duration
                                                } finally {
                                                    filtered.delete()
                                                }
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            duration
                                        }
                                    } else duration
                                    if (!applied && filterForRecording != MomentoFilter.NONE) {
                                        android.widget.Toast.makeText(context, "Не удалось применить фильтр. Сохранён оригинал.", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                    onSaved(finalOutput, savedDuration)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    errorMessage = "Не удалось добавить момент в архив. Перезапусти приложение для восстановления записи."
                                } finally {
                                    isBusy = false
                                }
                            }
                        } else {
                            output.delete()
                            errorMessage = "Не удалось сохранить видео. Попробуй ещё раз."
                            isBusy = false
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
    }
    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1_000L)
            countdown--
            if (countdown == 0 && pendingAutoStart) {
                pendingAutoStart = false
                startRecording()
            }
        }
    }

    // Only the finalized event can commit a moment. A timer never marks recording successful.
    LaunchedEffect(isRecording, startedAt) {
        if (isRecording) {
            while (isRecording) {
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                secondsElapsed = (elapsed / 1_000).toInt().coerceAtMost(maxDurationSeconds)
                secondsLeft = (maxDurationSeconds - secondsElapsed).coerceAtLeast(0)
                delay(250)
            }
        }
    }

    var roomPickerOpen by remember { mutableStateOf(false) }
    var toolsVisible by remember { mutableStateOf(false) }
    val arch = remember {
        androidx.compose.foundation.shape.GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val r = minOf(w / 2f, h * .46f)
            val foot = minOf(w, h) * .09f
            moveTo(0f, r)
            cubicTo(0f, r * .448f, w * .224f, 0f, w / 2f, 0f)
            cubicTo(w * .776f, 0f, w, r * .448f, w, r)
            lineTo(w, h - foot)
            quadraticTo(w, h, w - foot, h)
            lineTo(foot, h)
            quadraticTo(0f, h, 0f, h - foot)
            close()
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().nightSky(MaterialTheme.colorScheme),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onClose, enabled = !isBusy) { Text("Закрыть", color = MaterialTheme.colorScheme.onBackground) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                val chosen = roomNames.firstOrNull { it.first == selectedRoomId }?.second
                if (!isBusy && roomNames.isNotEmpty()) {
                    OutlinedButton(onClick = { roomPickerOpen = true }) {
                        Text(chosen ?: "Выбрать комнату", color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = androidx.compose.ui.unit.Dp(0f), expanded = roomPickerOpen, onDismissRequest = { roomPickerOpen = false }) {
                        OrbitMenuHeading("Комната для записи")
                        roomNames.forEach { (id, title) ->
                            DropdownMenuItem(text = { Text(title) }, onClick = {
                                onRoomSelected(id)
                                roomPickerOpen = false
                            })
                        }
                    }
                } else {
                    Text(if (isRecording) "Запись: ${secondsLeft} с" else "До $maxDurationSeconds с",
                        color = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp).border(1.dp, MaterialTheme.colorScheme.primary, arch).padding(5.dp).clip(arch).background(MaterialTheme.colorScheme.surfaceContainer)
            .pointerInput(activeCamera, previewSurface) {
                detectTapGestures { point ->
                    val camera = activeCamera ?: return@detectTapGestures
                    val surface = previewSurface ?: return@detectTapGestures
                    val target = surface.meteringPointFactory.createPoint(point.x, point.y)
                    val action = androidx.camera.core.FocusMeteringAction.Builder(target).build()
                    if (camera.cameraInfo.isFocusMeteringSupported(action)) {
                        camera.cameraControl.startFocusAndMetering(action)
                    }
                }
            }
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
                    androidx.compose.runtime.key(front, lifecycleOwner) {
                    val alive = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
                    DisposableEffect(Unit) { onDispose { alive.set(false) } }
                    AndroidView(
                        factory = { viewContext ->
                            PreviewView(viewContext).also { previewView ->
                                previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
                                val future = ProcessCameraProvider.getInstance(viewContext)
                                future.addListener({
                                    try {
                                        if (!alive.get()) return@addListener
                                        val provider = future.get()
                                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                                        val recorder = Recorder.Builder()
                                            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                                            .build()
                                        val capture = VideoCapture.withOutput(recorder)
                                        provider.unbindAll()
                                        val camera = provider.bindToLifecycle(lifecycleOwner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                                        camera.cameraControl.setZoomRatio(cameraState.floatValue)
                                        videoCapture = capture
                                        cameraProvider = provider
                                        previewSurface = previewView
                                        activeCamera = camera
                                    } catch (exception: Exception) {
                                        errorMessage = "Камера недоступна: ${exception.localizedMessage ?: "ошибка"}"
                                    }
                                }, mainExecutor)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    }
                }
                else -> Column(
                    Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (cameraRequestCompleted) {
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Разрешить камеру")
                        }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ))
                        }) { Text("Открыть настройки") }
                    } else {
                        Text("Запрашиваем доступ к камере…", color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
            if (isRecording) {
                Row(Modifier.align(Alignment.TopCenter).padding(top = 40.dp).clip(CircleShape).background(Color.Red).padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MomentoLiveDot()
                    Text("REC  ${secondsLeft}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (gridVisible && !isRecording) {
                // Rule-of-thirds grid for framing.
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    listOf(1f / 3f, 2f / 3f).forEach { f ->
                        drawLine(Color.White.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(w * f, 0f), androidx.compose.ui.geometry.Offset(w * f, h), strokeWidth = 2f)
                        drawLine(Color.White.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, h * f), androidx.compose.ui.geometry.Offset(w, h * f), strokeWidth = 2f)
                    }
                }
            }
            if (countdown > 0) {
                Text("$countdown", color = Color.White, style = MaterialTheme.typography.displayLarge,
                    modifier = Modifier.align(Alignment.Center))
            }
        }

        errorMessage?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(8.dp)) }

        androidx.compose.animation.AnimatedVisibility(visible = toolsVisible && !isBusy) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    val other = if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                    if (remember(cameraProvider, front) { runCatching { cameraProvider?.hasCamera(other) == true }.getOrDefault(false) }) {
                        OutlinedButton(enabled = countdown == 0, onClick = {
                            activeCamera?.cameraControl?.enableTorch(false)
                            torch = false
                            activeCamera = null
                            videoCapture = null
                            cameraState.floatValue = 1f
                            front = !front
                        }) { Text(if (front) "Основная" else "Фронтальная") }
                    }
                    activeCamera?.takeIf { it.cameraInfo.hasFlashUnit() }?.let { cam ->
                        OutlinedButton(onClick = {
                            val result = cam.cameraControl.enableTorch(!torch)
                            result.addListener({
                                if (activeCamera === cam) {
                                    runCatching { result.get() }.onFailure { errorMessage = "Фонарик недоступен" }
                                    torch = cam.cameraInfo.torchState.value == androidx.camera.core.TorchState.ON
                                }
                            }, mainExecutor)
                        }) { Text(if (torch) "Погасить" else "Фонарик") }
                    }
                    OutlinedButton(onClick = { gridVisible = !gridVisible }) {
                        Text(if (gridVisible) "Сетка: вкл" else "Сетка: выкл")
                    }
                    OutlinedButton(onClick = { countdownEnabled = !countdownEnabled }) {
                        Text(if (countdownEnabled) "Таймер: 3 с" else "Без таймера")
                    }
                }
                MomentoFilterChips(selected = selectedFilter, onSelect = { selectedFilter = it })
            }
        }
            if (hasCameraPermission && !hasAudioPermission) {
                OutlinedButton(
                    onClick = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    enabled = !isBusy && countdown == 0
                ) { Text("Разрешить микрофон") }
            }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, androidx.compose.foundation.shape.RoundedCornerShape(36.dp))
            .padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.TextButton(
                onClick = { toolsVisible = !toolsVisible }, enabled = !isBusy && countdown == 0,
                modifier = Modifier.weight(1f)
            ) { Text(if (toolsVisible) "Скрыть" else "Опции") }
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                Button(
                    onClick = {
                        if (isBusy || countdown > 0) return@Button
                        if (videoCapture == null) return@Button
                        if (countdownEnabled && countdown == 0 && !isRecording) {
                            pendingAutoStart = true
                            countdown = 3
                            return@Button
                        }
                        startRecording()
                    },
                    enabled = hasCameraPermission && videoCapture != null && !isBusy && countdown == 0,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(74.dp).semantics { contentDescription = "Записать момент" },
                    shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    TactileDisc(if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        Modifier.size(if (isBusy) 28.dp else 56.dp)) {
                        if (!isBusy) StarMark(Modifier.size(26.dp),MaterialTheme.colorScheme.onPrimary)
                    }
                }
                if (isRecording) MomentoRecordProgressRing(progress = secondsElapsed.toFloat() / maxDurationSeconds)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text("${maxDurationSeconds} с", style = MaterialTheme.typography.labelLarge)
            }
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

private fun readCaptureDuration(file: File, maxDurationMs: Long): Long? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.let { CaptureDuration.canonicalDuration(it, maxDurationMs) }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
