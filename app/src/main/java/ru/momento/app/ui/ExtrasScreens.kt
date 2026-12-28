package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Curated shooting tips, inspired by SoloLog's onboarding guidance. */
@Composable
fun ShootingTipsScreen(onBack: () -> Unit) {
    val tips = listOf(
        Triple("Держи телефон горизонтально устойчиво", "Два кадра в секунду дрожи портят весь момент. Обопрись на что-то или держи двумя руками.", "🎬"),
        Triple("Свет — главный герой", "Снимай окно или небо за спиной, а не перед собой. Лицо против света превращается в силуэт.", "💡"),
        Triple("Первые 2 секунды решают всё", "Начни запись за секунду до действия и останови сразу после. Момент — это не кино.", "⏱"),
        Triple("Звук важнее картинки", "Скажи одно предложение вслух: где ты и что чувствуешь. Через год это будет самое ценное.", "🎙"),
        Triple("Не переснимай", "Первый дубль живой, второй — постановка. Настоящий момент не бывает идеальным, и в этом сила.", "✨"),
        Triple("Снимай скучные дни тоже", "Именно они через год становятся самыми трогательными: кухня, дорога, дождь за окном.", "🌧")
    )
    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { TextButton(onClick = onBack) { Text("Назад") } }
            item { JournalHeading("MOMENTO", "Советы по съёмке", "Шесть правил хорошего момента") }
            items(tips.size) { i ->
                val (title, body, icon) = tips[i]
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        OrbitCover(icon, title, Modifier.size(52.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(body, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** In-app changelog, inspired by SoloLog's "What's new" transparency. */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val entries = listOf(
        "Лента комнаты, черновики ответов, видеоаватары и обновлённые меню." to "0.58.0",
        "Созвездие. Новые обложки, оформление камеры и две темы дневника." to "0.57.0",
        "Фильтры 35 мм, Холодный и Дымка. Оригинал можно посмотреть в архиве." to "0.56.0",
        "Гостевой режим: запись и архив без регистрации — моменты хранятся на устройстве" to "25.12.2026",
        "Статистика месяца в профиле: клипы, активные дни и секунды за 30 дней" to "25.12.2026",
        "Советы по съёмке: шесть правил настоящего момента" to "25.12.2026",
        "Реферальная программа: приглашай друзей в MOMENTO" to "25.12.2026",
        "Редизайн: тёплая «кофейная» палитра по макетам" to "24.12.2026",
        "Правовые документы: политика, соглашение, удаление аккаунта" to "24.12.2026",
        "Комнаты по интересам с поиском по тегам" to "23.12.2026"
    )
    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { TextButton(onClick = onBack) { Text("Назад") } }
            item { JournalHeading("MOMENTO", "Обновления", "Что изменилось в приложении") }
            items(entries.size) { i ->
                val (text, date) = entries[i]
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(date, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Referral card for the profile, inspired by SoloLog's invite friends block. */
@Composable
internal fun MomentoReferralCard() {
    Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Приглашай друзей", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Расскажи о MOMENTO тем, кто тоже хочет сохранять настоящие моменты. Чем больше друзей в комнатах — тем живее лента.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Поделиться приложением →", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}
