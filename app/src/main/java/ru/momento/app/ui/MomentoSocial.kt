package ru.momento.app.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

// ---------- 1) Invite codes ----------
object MomentoInviteCodes {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** Human-readable 6-char code, unambiguous alphabet (no 0/O, 1/I). */
    fun generate(): String {
        val rng = SecureRandom()
        return (1..6).map { ALPHABET[rng.nextInt(ALPHABET.length)] }.joinToString("")
    }

    fun valid(code: String): Boolean =
        code.length == 6 && code.all { it in ALPHABET }
}

@Composable
fun MomentoInviteCard(roomName: String, onShare: (String) -> Unit) {
    var code by remember { mutableStateOf(MomentoInviteCodes.generate()) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Приглашение в «$roomName»", style = MaterialTheme.typography.titleMedium)
            Text("Код: $code", style = MaterialTheme.typography.headlineSmall)
            Text("Друг вводит код в разделе «Комнаты → Присоединиться».", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onShare("Присоединяйся к комнате «$roomName» в MOMENTO! Код: $code") }) { Text("Поделиться") }
                OutlinedButton(onClick = { code = MomentoInviteCodes.generate() }) { Text("Новый код") }
            }
        }
    }
}

@Composable
fun MomentoJoinByCode(onJoin: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(6); error = false },
            label = { Text("Код комнаты") }, isError = error, modifier = Modifier.weight(1f))
        Button(onClick = {
            if (MomentoInviteCodes.valid(code)) onJoin(code)
            else error = true
        }) { Text("Войти") }
    }
    if (error) Text("Код из 6 символов (латиница, без 0 и 1)", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
fun MomentoExchangeCard(onAnswer: (String, String) -> Unit, partnerAnswer: String? = null) {
    val question = MomentoExchange.questionFor(java.time.LocalDate.now())
    var answer by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Обмен дня", style = MaterialTheme.typography.titleMedium)
            Text(question, style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(value = answer, onValueChange = { answer = it.take(300) },
                modifier = Modifier.fillMaxWidth(), placeholder = { Text("Твой ответ…") })
            Button(onClick = { if (answer.isNotBlank()) { onAnswer(question, answer); answer = "" } }) { Text("Ответить") }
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
enum class MomentoFilter(val label: String) {
    NONE("Без фильтра"), WARM("Тёплый"), MONO("Ч/Б"), VINTAGE("Винтаж")
}

@Composable
fun MomentoFilterChips(selected: MomentoFilter, onSelect: (MomentoFilter) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
