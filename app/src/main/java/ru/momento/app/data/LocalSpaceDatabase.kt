package ru.momento.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** Offline-first room index. Invite links are deliberately not fabricated before a server exists. */
data class LocalSpace(
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val syncState: String,
    val description: String = "",
    val visibility: String = "PRIVATE",
    val status: String = "DRAFT",
    val topic: String = "Другое",
    val remoteId: String? = null,
    val publicationRequested: Boolean = false,
    val iconEmoji: String = ""
)

data class RoomMomentLink(val momentId: String, val series: String, val position: Int)
data class CachedRemoteMoment(val id: String, val ownerId: String, val capturedAt: String, val durationMs: Int, val caption: String?, val authorDisplayName: String)

class LocalSpaceDatabase(context: Context, accountId: String) : SQLiteOpenHelper(
    context.applicationContext,
    "spaces_${LocalMomentDatabase.databaseNameForAccount(accountId)}",
    null,
    DATABASE_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE spaces (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL CHECK(length(name) BETWEEN 1 AND 60),
                created_at_ms INTEGER NOT NULL,
                sync_state TEXT NOT NULL DEFAULT 'LOCAL_ONLY'
                    CHECK(sync_state IN ('LOCAL_ONLY', 'SYNC_PENDING', 'SYNCED', 'FAILED'))
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX index_spaces_created_at ON spaces(created_at_ms DESC)")
        addRoomColumns(db)
        addRoomMomentTable(db)
        addRemoteMapping(db)
        addPublishIntent(db)
        addRoomIcon(db)
        addSocial(db)
        addSocialV2(db)
        addRemoteTimelineCache(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) addRoomColumns(db)
        if (oldVersion < 3) addRoomMomentTable(db)
        if (oldVersion < 4) addRemoteMapping(db)
        if (oldVersion < 5) addPublishIntent(db)
        if (oldVersion < 6) addRoomIcon(db)
        if (oldVersion < 7) addSocial(db)
        if (oldVersion < 8) addSocialV2(db)
        if (oldVersion < 9) addRemoteTimelineCache(db)
    }

    private fun addRemoteTimelineCache(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS remote_room_moments (
            room_id TEXT NOT NULL,
            remote_moment_id TEXT NOT NULL,
            owner_id TEXT NOT NULL,
            captured_at TEXT NOT NULL,
            duration_ms INTEGER NOT NULL CHECK(duration_ms BETWEEN 2000 AND 10000),
            caption TEXT,
            author_display_name TEXT NOT NULL,
            cached_at_ms INTEGER NOT NULL,
            PRIMARY KEY(room_id, remote_moment_id),
            FOREIGN KEY(room_id) REFERENCES spaces(id) ON DELETE CASCADE
        )""".trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_remote_room_moments_order ON remote_room_moments(room_id, captured_at DESC)")
    }

    @Synchronized
    fun cacheRemoteMoments(roomId: String, moments: List<CachedRemoteMoment>, replace: Boolean = false) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val exists = db.rawQuery("SELECT 1 FROM spaces WHERE id=?", arrayOf(roomId)).use { it.moveToFirst() }
            require(exists) { "Room not found" }
            if (replace) db.delete("remote_room_moments", "room_id=?", arrayOf(roomId))
            moments.forEach { moment ->
                require(UUID.fromString(moment.id).toString().equals(moment.id, true))
                require(moment.durationMs in 2000..10000)
                db.insertWithOnConflict("remote_room_moments", null, ContentValues().apply {
                    put("room_id", roomId)
                    put("remote_moment_id", moment.id)
                    put("owner_id", moment.ownerId)
                    put("captured_at", moment.capturedAt)
                    put("duration_ms", moment.durationMs)
                    put("caption", moment.caption)
                    put("author_display_name", moment.authorDisplayName)
                    put("cached_at_ms", System.currentTimeMillis())
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    @Synchronized
    fun clearCachedRemoteMoments(roomId: String) {
        writableDatabase.delete("remote_room_moments", "room_id=?", arrayOf(roomId))
    }

    @Synchronized
    fun cachedRemoteMoments(roomId: String, limit: Int = 200): List<CachedRemoteMoment> {
        require(limit in 1..500)
        val result = mutableListOf<CachedRemoteMoment>()
        readableDatabase.rawQuery(
            "SELECT remote_moment_id,owner_id,captured_at,duration_ms,caption,author_display_name FROM remote_room_moments WHERE room_id=? ORDER BY captured_at DESC LIMIT ?",
            arrayOf(roomId, limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += CachedRemoteMoment(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getInt(3), if (cursor.isNull(4)) null else cursor.getString(4), cursor.getString(5)
                )
            }
        }
        return result
    }

    private fun addSocialV2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE spaces ADD COLUMN co_authors TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS room_pins (room_id TEXT NOT NULL, moment_id TEXT NOT NULL, PRIMARY KEY(room_id, moment_id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS moment_comments (id INTEGER PRIMARY KEY AUTOINCREMENT, moment_id TEXT NOT NULL, text TEXT NOT NULL CHECK(length(text) BETWEEN 1 AND 500), created_at_ms INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS invites (code TEXT NOT NULL PRIMARY KEY, room_id TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('QR','LINK')), created_at_ms INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS capsules (id TEXT NOT NULL PRIMARY KEY, room_id TEXT NOT NULL, moment_id TEXT NOT NULL, open_at_ms INTEGER NOT NULL, created_at_ms INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS challenges (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, day TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS challenge_joins (challenge_id TEXT NOT NULL, room_id TEXT NOT NULL, joined_at_ms INTEGER NOT NULL, PRIMARY KEY(challenge_id, room_id))")
        db.execSQL("CREATE TABLE IF NOT EXISTS view_events (moment_id TEXT NOT NULL, viewed_at_ms INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_view_events ON view_events(moment_id)")
    }

    private fun addSocial(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS moment_reactions (moment_id TEXT NOT NULL, emoji TEXT NOT NULL, PRIMARY KEY(moment_id, emoji))")
        db.execSQL("CREATE TABLE IF NOT EXISTS room_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, room_id TEXT NOT NULL, text TEXT NOT NULL CHECK(length(text) BETWEEN 1 AND 500), created_at_ms INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_room_chat_room ON room_chat(room_id, id)")
    }

    private fun addRoomIcon(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE spaces ADD COLUMN icon_emoji TEXT NOT NULL DEFAULT ''")
    }

    private fun addRoomColumns(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE spaces ADD COLUMN description TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE spaces ADD COLUMN visibility TEXT NOT NULL DEFAULT 'PRIVATE'")
        db.execSQL("ALTER TABLE spaces ADD COLUMN status TEXT NOT NULL DEFAULT 'DRAFT'")
        db.execSQL("ALTER TABLE spaces ADD COLUMN topic TEXT NOT NULL DEFAULT 'Другое'")
    }

    private fun addRoomMomentTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS room_moments (
            room_id TEXT NOT NULL,
            moment_id TEXT NOT NULL UNIQUE,
            series TEXT NOT NULL DEFAULT 'День 1',
            position INTEGER NOT NULL,
            PRIMARY KEY(room_id, moment_id),
            FOREIGN KEY(room_id) REFERENCES spaces(id) ON DELETE CASCADE
        )""".trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_room_moments_order ON room_moments(room_id, position)")
    }

    private fun addRemoteMapping(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE spaces ADD COLUMN remote_id TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS spaces_remote_id_idx ON spaces(remote_id)")
    }

    private fun addPublishIntent(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE spaces ADD COLUMN publication_requested INTEGER NOT NULL DEFAULT 0")
    }

    @Synchronized
    fun requestPublication(roomId: String) {
        val room = roomById(roomId) ?: error("Room not found")
        require(room.visibility == "PUBLIC" && room.status != "COMPLETED")
        require(momentsForRoom(roomId).isNotEmpty()) { "Cannot publish empty room" }
        check(writableDatabase.update("spaces",ContentValues().apply { put("publication_requested",1) },"id=?",arrayOf(roomId)) == 1)
    }

    @Synchronized
    fun markPublished(roomId: String) {
        check(writableDatabase.update("spaces",ContentValues().apply { put("status","PUBLISHED");put("sync_state",SYNC_SYNCED);put("publication_requested",0) },"id=? AND publication_requested=1",arrayOf(roomId)) == 1)
    }

    @Synchronized
    fun roomById(id: String): LocalSpace? = getSpaces().firstOrNull { it.id == id }

    @Synchronized
    fun saveRemoteId(roomId: String, remoteId: String) {
        require(UUID.fromString(remoteId).toString().equals(remoteId, true))
        val changed = writableDatabase.update("spaces", ContentValues().apply {
            put("remote_id", remoteId); put("sync_state", SYNC_SYNCED)
        }, "id = ? AND (remote_id IS NULL OR remote_id = ?)", arrayOf(roomId,remoteId))
        check(changed == 1) { "Room mapping changed or room deleted" }
    }

    /** Room ownership is account-scoped; moment IDs are checked by the caller's archive. */
    @Synchronized
    fun addMoment(roomId: String, momentId: String, series: String = "День 1") {
        require(series.isNotBlank() && series.length <= 80)
        writableDatabase.beginTransaction()
        try {
            val roomExists = readableDatabase.rawQuery("SELECT 1 FROM spaces WHERE id = ?", arrayOf(roomId)).use { it.moveToFirst() }
            require(roomExists) { "Room not found" }
            val next = readableDatabase.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM room_moments WHERE room_id = ?", arrayOf(roomId)).use {
                it.moveToFirst(); it.getInt(0)
            }
            writableDatabase.insertWithOnConflict("room_moments", null, ContentValues().apply {
                put("room_id", roomId); put("moment_id", momentId); put("series", series); put("position", next)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }

    @Synchronized
    fun momentsForRoom(roomId: String): List<RoomMomentLink> {
        val links = mutableListOf<RoomMomentLink>()
        readableDatabase.query("room_moments", arrayOf("moment_id", "series", "position"),
            "room_id = ?", arrayOf(roomId), null, null, "position ASC, moment_id ASC").use { cursor ->
            while (cursor.moveToNext()) links += RoomMomentLink(cursor.getString(0), cursor.getString(1), cursor.getInt(2))
        }
        return links
    }

    @Synchronized
    fun removeMoment(roomId: String, momentId: String) {
        writableDatabase.delete("room_moments", "room_id = ? AND moment_id = ?", arrayOf(roomId, momentId))
    }

    @Synchronized
    fun setSeries(roomId: String, momentId: String, series: String) {
        require(series.isNotBlank() && series.length <= 80)
        writableDatabase.update("room_moments", ContentValues().apply { put("series", series) },
            "room_id = ? AND moment_id = ?", arrayOf(roomId, momentId))
    }

    @Synchronized
    fun setRoomStatus(roomId: String, status: String) {
        require(status in setOf("DRAFT", "PUBLISHED", "COMPLETED"))
        if (status == "PUBLISHED") {
            val count = readableDatabase.rawQuery("SELECT COUNT(*) FROM room_moments WHERE room_id = ?", arrayOf(roomId)).use {
                it.moveToFirst(); it.getInt(0)
            }
            require(count > 0) { "Cannot publish an empty room" }
        }
        writableDatabase.update("spaces", ContentValues().apply { put("status", status) }, "id = ?", arrayOf(roomId))
    }

    @Synchronized
    fun createSpace(name: String): LocalSpace = createRoom(name, "", "PRIVATE", "Другое")

    @Synchronized
    fun toggleReaction(momentId: String, emoji: String) {
        require(emoji.length <= 8)
        val exists = readableDatabase.rawQuery("SELECT 1 FROM moment_reactions WHERE moment_id = ? AND emoji = ?", arrayOf(momentId, emoji)).use { it.moveToFirst() }
        if (exists) writableDatabase.delete("moment_reactions", "moment_id = ? AND emoji = ?", arrayOf(momentId, emoji))
        else writableDatabase.insertOrThrow("moment_reactions", null, ContentValues().apply { put("moment_id", momentId); put("emoji", emoji) })
    }

    @Synchronized
    fun reactionsFor(momentIds: List<String>): Map<String, List<String>> {
        if (momentIds.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, MutableList<String>>()
        val placeholders = momentIds.joinToString(",") { "?" }
        readableDatabase.rawQuery("SELECT moment_id, emoji FROM moment_reactions WHERE moment_id IN ($placeholders)", momentIds.toTypedArray()).use {
            while (it.moveToNext()) result.getOrPut(it.getString(0)) { mutableListOf() }.add(it.getString(1))
        }
        return result
    }

    @Synchronized
    fun postChatMessage(roomId: String, text: String) {
        val clean = text.trim()
        require(clean.length in 1..500)
        writableDatabase.insertOrThrow("room_chat", null, ContentValues().apply { put("room_id", roomId); put("text", clean); put("created_at_ms", System.currentTimeMillis()) })
    }

    @Synchronized
    fun chatFor(roomId: String, limit: Int = 100): List<Pair<String, Long>> {
        val result = mutableListOf<Pair<String, Long>>()
        readableDatabase.rawQuery("SELECT text, created_at_ms FROM room_chat WHERE room_id = ? ORDER BY id DESC LIMIT ?", arrayOf(roomId, limit.toString())).use {
            while (it.moveToNext()) result.add(it.getString(0) to it.getLong(1))
        }
        return result.asReversed()
    }

    @Synchronized
    fun setCoAuthors(roomId: String, coAuthors: String) {
        require(coAuthors.length <= 2000)
        writableDatabase.update("spaces", ContentValues().apply { put("co_authors", coAuthors) }, "id = ?", arrayOf(roomId))
    }

    @Synchronized
    fun togglePin(roomId: String, momentId: String) {
        val exists = readableDatabase.rawQuery("SELECT 1 FROM room_pins WHERE room_id = ? AND moment_id = ?", arrayOf(roomId, momentId)).use { it.moveToFirst() }
        if (exists) writableDatabase.delete("room_pins", "room_id = ? AND moment_id = ?", arrayOf(roomId, momentId))
        else writableDatabase.insertOrThrow("room_pins", null, ContentValues().apply { put("room_id", roomId); put("moment_id", momentId) })
    }

    @Synchronized
    fun pinnedMoments(roomId: String): List<String> {
        val result = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT moment_id FROM room_pins WHERE room_id = ? ORDER BY rowid", arrayOf(roomId)).use {
            while (it.moveToNext()) result.add(it.getString(0))
        }
        return result
    }

    @Synchronized
    fun addComment(momentId: String, text: String) {
        val clean = text.trim()
        require(clean.length in 1..500)
        writableDatabase.insertOrThrow("moment_comments", null, ContentValues().apply { put("moment_id", momentId); put("text", clean); put("created_at_ms", System.currentTimeMillis()) })
    }

    @Synchronized
    fun commentsFor(momentId: String): List<String> {
        val result = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT text FROM moment_comments WHERE moment_id = ? ORDER BY id", arrayOf(momentId)).use {
            while (it.moveToNext()) result.add(it.getString(0))
        }
        return result
    }

    @Synchronized
    fun createInvite(roomId: String, kind: String): String {
        require(kind in setOf("QR", "LINK"))
        val alphabet = ('A'..'Z') + ('0'..'9')
        val code = (1..8).map { alphabet.random() }.joinToString("")
        writableDatabase.insertOrThrow("invites", null, ContentValues().apply { put("code", code); put("room_id", roomId); put("kind", kind); put("created_at_ms", System.currentTimeMillis()) })
        return code
    }

    @Synchronized
    fun createCapsule(roomId: String, momentId: String, openAtMs: Long): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("capsules", null, ContentValues().apply { put("id", id); put("room_id", roomId); put("moment_id", momentId); put("open_at_ms", openAtMs); put("created_at_ms", System.currentTimeMillis()) })
        return id
    }

    @Synchronized
    fun capsulesFor(roomId: String): List<Triple<String, String, Long>> {
        val result = mutableListOf<Triple<String, String, Long>>()
        readableDatabase.rawQuery("SELECT id, moment_id, open_at_ms FROM capsules WHERE room_id = ?", arrayOf(roomId)).use {
            while (it.moveToNext()) result.add(Triple(it.getString(0), it.getString(1), it.getLong(2)))
        }
        return result
    }

    @Synchronized
    fun logView(momentId: String) {
        writableDatabase.insertOrThrow("view_events", null, ContentValues().apply { put("moment_id", momentId); put("viewed_at_ms", System.currentTimeMillis()) })
    }

    @Synchronized
    fun engagementScore(roomId: String): Int {
        val moments = readableDatabase.rawQuery("SELECT moment_id FROM room_moments WHERE room_id = ?", arrayOf(roomId)).use { c ->
            val ids = mutableListOf<String>(); while (c.moveToNext()) ids.add(c.getString(0)); ids
        }
        if (moments.isEmpty()) return 0
        val placeholders = moments.joinToString(",") { "?" }
        val views = readableDatabase.rawQuery("SELECT COUNT(*) FROM view_events WHERE moment_id IN ($placeholders)", moments.toTypedArray()).use { it.moveToFirst(); it.getInt(0) }
        val reactions = readableDatabase.rawQuery("SELECT COUNT(*) FROM moment_reactions WHERE moment_id IN ($placeholders)", moments.toTypedArray()).use { it.moveToFirst(); it.getInt(0) }
        val comments = readableDatabase.rawQuery("SELECT COUNT(*) FROM moment_comments WHERE moment_id IN ($placeholders)", moments.toTypedArray()).use { it.moveToFirst(); it.getInt(0) }
        return views + reactions * 3 + comments * 5
    }

    @Synchronized
    fun authorLevel(momentCount: Int, streakDays: Int): String = when {
        momentCount >= 200 -> "Хроникёр"
        momentCount >= 100 -> "Летописец"
        momentCount >= 50 -> "Рассказчик"
        momentCount >= 20 -> "Наблюдатель"
        momentCount >= 5 || streakDays >= 7 -> "Искатель"
        else -> "Новичок"
    }

    @Synchronized
    fun updateRoomIcon(roomId: String, iconEmoji: String) {
        require(iconEmoji.length <= 8)
        writableDatabase.update("spaces", ContentValues().apply { put("icon_emoji", iconEmoji) }, "id = ?", arrayOf(roomId))
    }

    @Synchronized
    fun createRoom(name: String, description: String, visibility: String, topic: String, iconEmoji: String = ""): LocalSpace {
        val cleanName = name.trim()
        require(cleanName.length in 1..60) { "Room name must contain 1–60 characters" }
        require(visibility in setOf("PRIVATE", "PUBLIC", "LINK"))
        require(description.length <= 500)
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("id", id)
            put("name", cleanName)
            put("created_at_ms", now)
            put("sync_state", SYNC_LOCAL_ONLY)
            put("description", description.trim())
            put("visibility", visibility)
            put("topic", topic)
            put("status", "DRAFT")
            put("icon_emoji", iconEmoji)
        }
        writableDatabase.insertOrThrow("spaces", null, values)
        return LocalSpace(id, cleanName, now, SYNC_LOCAL_ONLY, description.trim(), visibility, "DRAFT", topic, null, false, iconEmoji)
    }

    /** Imports a server room into the local index without duplicating an existing remote mapping. */
    @Synchronized
    fun importRemoteRoom(remoteId: String, name: String, description: String, visibility: String): LocalSpace {
        require(UUID.fromString(remoteId).toString().equals(remoteId, true))
        require(visibility in setOf("PRIVATE", "PUBLIC"))
        getSpaces().firstOrNull { it.remoteId == remoteId }?.let { return it }
        val created = createRoom(name, description, visibility, "Другое")
        saveRemoteId(created.id, remoteId)
        return roomById(created.id) ?: created.copy(remoteId = remoteId, syncState = SYNC_SYNCED)
    }

    @Synchronized
    fun getSpaces(): List<LocalSpace> {
        val result = mutableListOf<LocalSpace>()
        readableDatabase.query(
            "spaces", arrayOf("id", "name", "created_at_ms", "sync_state", "description", "visibility", "status", "topic", "remote_id", "publication_requested", "icon_emoji"),
            null, null, null, null, "created_at_ms DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += LocalSpace(cursor.getString(0), cursor.getString(1), cursor.getLong(2), cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6), cursor.getString(7), if (cursor.isNull(8)) null else cursor.getString(8), cursor.getInt(9) == 1, cursor.getString(10) ?: "")
            }
        }
        return result
    }

    companion object {
        const val SYNC_LOCAL_ONLY = "LOCAL_ONLY"
        private const val SYNC_SYNCED = "SYNCED"
        // Legacy unscoped rooms remain quarantined until ownership can be verified.
        private const val DATABASE_VERSION = 9
    }

    /** Local moderation: counts complaints per moment and hides it after 3 reports. */
    fun fileComplaint(momentId: String, reason: String): Boolean = runCatching {
        writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS moment_complaints (moment_id TEXT NOT NULL, reason TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        writableDatabase.execSQL(
            "INSERT INTO moment_complaints (moment_id, reason, created_at) VALUES (?, ?, ?)",
            arrayOf(momentId, reason, System.currentTimeMillis().toString())
        )
        val count = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM moment_complaints WHERE moment_id = ?", arrayOf(momentId)
        ).use { c -> c.moveToFirst(); c.getInt(0) }
        if (count >= 3) hideMoment(momentId)
        true
    }.getOrDefault(false)

    /** Hides a moment from room views (moderation by complaint threshold). */
    fun hideMoment(momentId: String) {
        writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS hidden_moments (moment_id TEXT PRIMARY KEY, hidden_at INTEGER NOT NULL)"
        )
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO hidden_moments (moment_id, hidden_at) VALUES (?, ?)",
            arrayOf(momentId, System.currentTimeMillis().toString())
        )
    }

    fun isHidden(momentId: String): Boolean = runCatching {
        readableDatabase.rawQuery("SELECT 1 FROM hidden_moments WHERE moment_id = ?", arrayOf(momentId)).use { it.moveToFirst() }
    }.getOrDefault(false)
}