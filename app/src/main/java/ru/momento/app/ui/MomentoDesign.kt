package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared, dependency-free MOMENTO visual language. */
@Composable
internal fun MomentoNavigationBar(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("Комнаты", "Создать", "Мои комнаты", "Поиск", "Профиль")
    val icons = listOf(
        Icons.Default.VideoLibrary,
        Icons.Default.AddCircleOutline,
        Icons.Default.CollectionsBookmark,
        Icons.Default.Search,
        Icons.Default.PersonOutline
    )
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val select = androidx.compose.runtime.rememberUpdatedState(onSelect)
    fun step(delta: Int) {
        val next = selectedIndex + delta * direction
        if (next in labels.indices) select.value(next)
    }
    val colors = MaterialTheme.colorScheme
    val reduced = carouselMotionReduced()
    val marker = androidx.compose.animation.core.animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(240),
        label = "Active room tab"
    )
    Box(
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp))
            .testTag("main-tabs")
            .onPreviewKeyEvent { event ->
                val delta = when (event.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) step(delta)
                true
            }
            .focusable()
            .pointerInput(selectedIndex, direction) {
                var distance = 0f
                val threshold = 42.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { distance = 0f },
                    onDragEnd = {
                        if (distance < -threshold) step(1)
                        if (distance > threshold) step(-1)
                    }
                ) { _, delta -> distance += delta }
            }
            .selectableGroup()
            .background(colors.surfaceContainerLow)
    ) {
        // Only the small marker moves. The icons and labels stay in their display lists.
        Box(Modifier.fillMaxWidth(1f / labels.size).height(4.dp).graphicsLayer {
            translationX = direction * marker.value * size.width
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth(.44f).height(3.dp).background(colors.primary, CircleShape))
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                val active = selectedIndex == index
                val tint = if (active) colors.primary else colors.onSurfaceVariant
                Column(
                    Modifier.weight(1f).heightIn(min = 70.dp).selectable(selected = active, role = Role.Tab,
                        onClick = { select.value(index) }).padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(Modifier.size(36.dp).background(if (active) colors.primary else Color.Transparent,CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(icons[index], contentDescription = null, modifier = Modifier.size(21.dp),
                            tint = if (active) colors.onPrimary else tint)
                        if (active) StarMark(Modifier.align(Alignment.TopEnd).offset(7.dp, 0.dp).size(10.dp))
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                        color = tint, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
internal fun MomentoSectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun MomentoInfoCard(title: String, message: String, action: String? = null,
                            onAction: (() -> Unit)? = null) {
    Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            if (action != null && onAction != null) {
                TextButton(onClick = onAction) { Text(action) }
            }
        }
    }
}


/** Single source of spacing, corner radii and motion-independent UI primitives. */
internal object MomentoTokens {
    val screenPadding = 20.dp
    val cardRadius = 22.dp
    val controlRadius = 18.dp
    val sectionGap = 16.dp
    val contentGap = 8.dp
}

@Composable
internal fun MomentoPrimaryAction(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(18.dp)
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
internal fun MomentoStatePanel(
    title: String, detail: String, actionLabel: String? = null, onAction: (() -> Unit)? = null,
    isError: Boolean = false
) {
    val palette = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(MomentoTokens.cardRadius),
        colors = CardDefaults.cardColors(containerColor = if (isError) palette.errorContainer else palette.surfaceContainerLow)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = if (isError) palette.onErrorContainer else palette.onSurface)
            Text(detail, style = MaterialTheme.typography.bodyMedium,
                color = if (isError) palette.onErrorContainer else palette.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
internal fun MomentoRoomTile(
    title: String, description: String, metadata: String, onClick: () -> Unit,
    footer: String? = null, iconEmoji: String = ""
) {
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            OrbitCover(iconEmoji, title)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(metadata, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                if (footer != null) Text(footer, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

/** Recording progress is derived from CameraX state, not a decorative success animation. */
@Composable
internal fun MomentoRecordingStatus(isRecording: Boolean, secondsElapsed: Int) {
    val progress = (secondsElapsed.coerceIn(0, 5) / 5f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (isRecording) "● ИДЁТ ЗАПИСЬ" else "ЖИВОЙ МОМЕНТ",
                color = if (isRecording) Color(0xFFFF8C86) else Color.White,
                style = MaterialTheme.typography.labelMedium)
            Text(if (isRecording) "${secondsElapsed.coerceIn(0,5)} / 5 с" else "2–5 секунд",
                color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp),
            color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.outline)
    }
}


/** Account-wide reminder policy; no per-room hour/count controls are exposed. */
@Composable
internal fun MomentoReminderPolicyCard(enabled: Boolean, onToggle: (Boolean) -> Unit, permissionGranted: Boolean) {
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Напоминания о моменте", style = MaterialTheme.typography.titleMedium)
                    Text("По умолчанию до 5 раз с 09:00 до 21:00. Расписание можно изменить.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = enabled, onCheckedChange = onToggle, modifier = Modifier.semantics {
                    contentDescription = "Включить или отключить напоминания"
                })
            }
            if (!permissionGranted) Text("Для доставки уведомлений разреши их в настройках Android.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun MomentoReminderSettingsCard(
    count: Int, startMinute: Int, endMinute: Int, minGap: Int,
    onChange: (Int, Int, Int, Int) -> Unit
) {
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Настройки напоминаний", style = MaterialTheme.typography.titleMedium)
            Text("Количество в день: $count", style = MaterialTheme.typography.bodyMedium)
            Slider(value = count.toFloat(), onValueChange = { onChange(it.toInt().coerceIn(1, 8), startMinute, endMinute, minGap) },
                valueRange = 1f..8f, steps = 6)
            val fmt = { m: Int -> "%02d:%02d".format(m / 60, m % 60) }
            Text("Окно: ${fmt(startMinute)} – ${fmt(endMinute)}", style = MaterialTheme.typography.bodyMedium)
            Slider(value = startMinute.toFloat(), onValueChange = { onChange(count, it.toInt().coerceIn(5 * 60, 12 * 60), endMinute, minGap) },
                valueRange = 300f..720f)
            Slider(value = endMinute.toFloat(), onValueChange = { onChange(count, startMinute, it.toInt().coerceIn(18 * 60, 23 * 60), minGap) },
                valueRange = 1080f..1380f)
            Text("Минимальный интервал: $minGap мин", style = MaterialTheme.typography.bodyMedium)
            Slider(value = minGap.toFloat(), onValueChange = { onChange(count, startMinute, endMinute, it.toInt().coerceIn(15, 180)) },
                valueRange = 15f..180f)
        }
    }
}

@Composable
internal fun MomentoScreenHeading(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = MomentoTokens.sectionGap),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, Modifier.weight(1f, fill=false).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            StarMark(Modifier.size(16.dp))
        }
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


@Composable
internal fun MomentoStoryRing(active: Boolean, hasNew: Boolean = active, content: @Composable () -> Unit) {
    val ring = if (hasNew) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .size(72.dp)
            .background(ring, CircleShape)
            .padding(3.dp)
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface, CircleShape).padding(3.dp)) {
            content()
        }
    }
}

@Composable
internal fun MomentoSimpleEmptyState(emoji: String, title: String, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(emoji, style = MaterialTheme.typography.displayMedium)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) OutlinedButton(onClick = onAction) { Text(actionLabel) }
    }
}


/** Curated interest tags for room discovery, shared by guest and authorized flows. */
val momentoInterests = listOf("Аниме", "Кино", "Бизнес", "Европа", "Мир", "Спорт", "Музыка", "Путешествия", "Еда", "Крипта", "Игры", "Искусство", "Мода", "Технологии", "Наука", "Авто", "Природа", "Книги", "Танцы", "Животные")

@Composable
fun MomentoInterestChips(selected: String?, onSelect: (String?) -> Unit) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        modifier = androidx.compose.ui.Modifier.horizontalScroll(rememberScrollState())
    ) {
        momentoInterests.forEach { interest ->
            val isSelected = interest == selected
            androidx.compose.material3.FilterChip(
                selected = isSelected,
                onClick = { onSelect(if (isSelected) null else interest) },
                label = { androidx.compose.material3.Text(interest) }
            )
        }
    }
}

@Composable
internal fun OrbitCover(emoji: String, title: String, modifier: Modifier = Modifier) {
    RoomCoverArtwork(
        modifier.size(64.dp).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .padding(5.dp).clip(CircleShape), title.hashCode()
    ) {
        Text(emoji.ifBlank { title.trim().take(1).uppercase() }, style = MaterialTheme.typography.titleLarge)
    }
}

/** Section label remains readable without artwork, colour or motion. */
@Composable
internal fun JournalHeading(section: String, title: String, detail: String? = null) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StarMark(Modifier.size(16.dp))
            Text(section, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
        Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
    }
}

@Composable
internal fun OrbitMenuHeading(label: String) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StarMark(Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun JournalDialogLabel(label: String, destructive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tint = if (destructive) colors.onErrorContainer else colors.onPrimaryContainer
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().clip(shape)
        .then(if (destructive) Modifier.background(colors.errorContainer) else Modifier.nightSky(colors, label.hashCode(), true))
        .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).border(1.dp, tint.copy(alpha = .55f), CircleShape), contentAlignment = Alignment.Center) {
            if (destructive) Text("!", color = tint, style = MaterialTheme.typography.titleLarge)
            else StarMark(Modifier.size(20.dp), tint)
        }
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}
