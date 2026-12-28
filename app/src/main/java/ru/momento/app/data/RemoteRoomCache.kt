package ru.momento.app.data

import java.io.File

/** Only downloaded room media lives here. Originals use a separate directory. */
internal class RemoteRoomCache(filesDir: File, accountId: String, roomId: String) {
    private val directory: File? = if (safeSegment.matches(accountId) && safeSegment.matches(roomId)) {
        runCatching { File(File(File(filesDir.canonicalFile, "remote_moment_cache"), accountId), roomId) }
            .getOrNull()
    } else null

    fun video(momentId: String): File? {
        val room = directory ?: return null
        if (!safeSegment.matches(momentId)) return null
        val file = File(room, "$momentId.mp4")
        return runCatching { file.takeIf { it.canonicalFile == it.absoluteFile } }.getOrNull()
    }

    fun clear() {
        val room = directory ?: return
        check(room.canonicalFile == room.absoluteFile) { "Некорректный путь кеша комнаты" }
        if (!room.exists()) return
        val files = checkNotNull(room.listFiles()) { "Не удалось открыть кеш комнаты" }
        var failed = false
        for (file in files) {
            if (downloadName.matches(file.name) && !file.isDirectory && !file.delete() && file.exists()) {
                failed = true
            }
        }
        check(!failed) { "Не удалось очистить кеш комнаты" }
    }

    private companion object {
        val safeSegment = Regex("[A-Za-z0-9_-]{1,80}")
        val downloadName = Regex("[A-Za-z0-9_-]{1,80}\\.mp4(?:\\.part)?")
    }
}
