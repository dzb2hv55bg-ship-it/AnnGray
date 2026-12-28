package ru.momento.app.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.dp
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Remaining competitive-report features: invite codes, pair exchange, gallery import,
 *  camera filters, and passphrase-based local encryption for room content. */

// ---------- 1) Server-backed room invitations ----------
/**
 * Invitation links are minted by the backend and contain an unguessable token.
 * Never display a locally generated short code: it cannot be redeemed by the API.
 */
@Composable
fun MomentoInviteCard(roomName: String, onShare: (String) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Приглашение в «$roomName»", style = MaterialTheme.typography.titleMedium)
            Text(
                "Создадим защищённую ссылку-приглашение. Её можно отправить близким — доступ проверит сервер.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(onClick = { onShare("Присоединяйся к комнате «$roomName» в MOMENTO!") }) {
                Text("Создать ссылку и поделиться")
            }
        }
    }
}

/** Accepts a backend invitation token or a MOMENTO invitation URL pasted by the user. */
@Composable
fun MomentoJoinByCode(onJoin: (String) -> Unit) {
    var invitation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    fun extractToken(value: String): String? {
        val candidate = value.trim()
        val token = if (candidate.startsWith("momento://") || candidate.startsWith("https://")) {
            runCatching {
                val uri = Uri.parse(candidate)
                if (uri.scheme == "momento" && uri.host == "invite") uri.lastPathSegment
                else uri.pathSegments.lastOrNull()
            }.getOrNull()
        } else candidate
        return token?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{40,64}")) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(
                value = invitation,
                onValueChange = { invitation = it.take(2048); error = false },
                label = { Text("Ссылка-приглашение") },
                placeholder = { Text("Вставь ссылку из MOMENTO") },
                isError = error,
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = {
                val token = extractToken(invitation)
                if (token != null) onJoin(token) else error = true
            }) { Text("Войти") }
        }
        if (error) Text(
            "Вставь действительную ссылку-приглашение MOMENTO или её токен.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// ---------- 2) Pair exchange: daily question both partners answer ----------
object MomentoExchange {
    private val questions = listOf(
        "Что сегодня было самым тёплым?",
        "За что ты сегодня благодарен?",
        "Какой момент дня хочется запомнить?",
        "Что сегодня тебя удивило?",
        "Чем сегодня гордился?",
        "Что сегодня было смешным?",
        "О чём мечтал сегодня?"
    )

    fun questionFor(date: java.time.LocalDate): String =
        questions[Math.floorMod(date.toEpochDay().toInt(), questions.size)]
}

@Composable
fun MomentoExchangeCard(onAnswer: (String, String) -> Unit, partnerAnswer: String? = null, draftLength: Int = 0) {
    val question = MomentoExchange.questionFor(java.time.LocalDate.now())
    var answer by androidx.compose.runtime.saveable.rememberSaveable(question) { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Обмен дня", style = MaterialTheme.typography.titleMedium)
            Text(question, style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(value = answer, onValueChange = { answer = it.take(300) },
                modifier = Modifier.fillMaxWidth(), placeholder = { Text("Твой ответ…") })
            val fits = draftLength + question.length + answer.length + (if (draftLength > 0) 2 else 1) <= 500
            if (!fits) Text("Сократи ответ или черновик в чате", color = MaterialTheme.colorScheme.error)
            Button(enabled = fits && answer.isNotBlank(), onClick = {
                onAnswer(question, answer)
                answer = ""
            }) { Text("В черновик чата") }
            partnerAnswer?.let {
                Text("Партнёр ответил: $it", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ---------- 3) Gallery import (opt-in, marked as imported) ----------
object MomentoGalleryImport {
    /** Copies a picked video into the momento storage, marked as imported in the name. */
    fun import(context: Context, uri: Uri, targetDir: File): File? = try {
        val dir = targetDir.apply { mkdirs() }
        val out = File(dir, "imported_${System.currentTimeMillis()}.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { input.copyTo(it) }
        } ?: return null
        out
    } catch (e: Exception) { null }
}

// ---------- 4) Camera filters ----------

@Composable
fun MomentoFilterChips(selected: MomentoFilter, onSelect: (MomentoFilter) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MomentoFilter.entries.forEach { f ->
            FilterChip(selected = selected == f, onClick = { onSelect(f) }, label = { Text(f.label) })
        }
    }
}

// ---------- 5) Passphrase-based local encryption ----------
object MomentoCrypto {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun deriveKey(passphrase: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)).encoded

    fun encrypt(data: ByteArray, passphrase: String): Pair<ByteArray, ByteArray> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = SecretKeySpec(deriveKey(passphrase, salt), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        return cipher.doFinal(data) to (salt + iv)
    }

    fun decrypt(dataAndMeta: Pair<ByteArray, ByteArray>, passphrase: String): ByteArray? = try {
        val (data, meta) = dataAndMeta
        val salt = meta.copyOfRange(0, 16)
        val iv = meta.copyOfRange(16, meta.size)
        val key = SecretKeySpec(deriveKey(passphrase, salt), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.doFinal(data)
    } catch (e: Exception) { null }
}
