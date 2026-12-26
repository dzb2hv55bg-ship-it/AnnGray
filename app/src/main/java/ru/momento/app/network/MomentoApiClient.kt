package ru.momento.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import ru.momento.app.BuildConfig
import java.io.IOException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.net.HttpURLConnection
import java.net.URL

/** Server room DTO. Room metadata is reconciled locally; remote video metadata and bytes are cached on demand. */
data class RemoteSpace(
    val id: String,
    val name: String,
    val description: String,
    val kind: String,
    val visibility: String,
    val joinPolicy: String,
    val memberCount: Int,
    val createdAt: String
)

data class RemoteAuthor(val id: String, val displayName: String, val publicRoomCount: Int)
data class CreatedInvite(val inviteId: String, val inviteUrl: String, val expiresAt: String)
data class RemoteCustomEmojiLibrary(val items: List<RemoteCustomEmoji>, val limit: Int, val used: Int)
data class RemoteReactionCount(val reaction: String?, val customEmojiId: String?, val shortcode: String?, val count: Int)
data class RemoteSpaceReactionData(val mine: Map<String, String>, val summary: Map<String, List<RemoteReactionCount>>)
data class RemoteCustomEmoji(
    val id: String,
    val shortcode: String,
    val mimeType: String,
    val moderation: String,
    val imageUrl: String?,
    val isMine: Boolean
)
data class RemoteRoomChatMessage(val id: String, val spaceId: String, val authorId: String, val displayName: String, val body: String, val createdAt: String)
data class RemoteMomentComment(
    val id: String,
    val momentId: String,
    val authorId: String,
    val displayName: String,
    val body: String,
    val createdAt: String
)
data class RemoteSpaceRole(
    val id: String,
    val name: String,
    val roleKey: String?,
    val permissions: List<String>,
    val isSystem: Boolean
)
data class RemoteSpaceMember(
    val userId: String,
    val displayName: String,
    val roleId: String,
    val roleName: String,
    val roleKey: String?,
    val isSelf: Boolean
)
data class RemoteRoomFilmProject(
    val id: String,
    val spaceId: String,
    val title: String,
    val style: String,
    val musicMode: String,
    val musicTrackId: String?,
    val revision: Int
)
data class RemoteRoomFilmClip(
    val id: String,
    val momentId: String,
    val position: Int,
    val trackIndex: Int,
    val trimStartMs: Int,
    val trimEndMs: Int,
    val transitionAfter: String,
    val durationMs: Int,
    val capturedAt: String,
    val ownerId: String,
    val authorDisplayName: String
)
data class RemoteRoomFilm(
    val project: RemoteRoomFilmProject?,
    val clips: List<RemoteRoomFilmClip>,
    val canEdit: Boolean
)
data class RoomFilmClipDraft(
    val momentId: String,
    val position: Int,
    val trackIndex: Int = 0,
    val trimStartMs: Int = 0,
    val trimEndMs: Int,
    val transitionAfter: String = "CUT"
)
data class RoomFilmDraft(
    val expectedRevision: Int,
    val title: String,
    val style: String,
    val musicMode: String = "AUTO",
    val musicTrackId: String? = null,
    val clips: List<RoomFilmClipDraft>
)

data class RemoteSpaceRolesResult(
    val items: List<RemoteSpaceRole>,
    val canManage: Boolean
)
data class RemotePinnedMomentsResult(val ids: Set<String>, val canPin: Boolean)

data class RemoteSpaceMembersResult(
    val items: List<RemoteSpaceMember>,
    val canManage: Boolean,
    val canRemoveMembers: Boolean
)

data class JoinRequest(
    val id: String,
    val userId: String,
    val displayName: String,
    val status: String,
    val createdAt: String
)

data class RemoteCapsule(
    val id: String,
    val releaseAt: String,
    val createdAt: String,
    val unlocked: Boolean,
    val momentId: String?
)

data class RemoteMoment(
    val id: String,
    val ownerId: String,
    val capturedAt: String,
    val durationMs: Int,
    val caption: String?,
    val authorDisplayName: String
)

data class TimelineCursor(
    val before: String,
    val beforeId: String
)

data class RemoteTimelinePage(
    val items: List<RemoteMoment>,
    val nextCursor: TimelineCursor?
)

class MomentoApiException(
    val statusCode: Int,
    val errorCode: String,
    message: String
) : IOException(message)

/**
 * Minimal authenticated API client for room operations.
 * The caller must provide a valid OIDC access token; this class never stores tokens.
 * The placeholder API URL intentionally fails until a real HTTPS endpoint is configured.
 */
class MomentoApiClient(
    private val baseUrl: String = BuildConfig.MOMENTO_API_BASE_URL
) {
    private companion object {
        const val MAX_UPLOAD_BYTES = 25L * 1024 * 1024
        val UUID_REGEX = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}")
    }
    suspend fun getMyProfile(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/profile", accessToken).optJSONObject("profile") ?: JSONObject()
    }

    suspend fun updateMyProfile(
        accessToken: String,
        displayName: String,
        bio: String,
        profileVisibility: String,
        dmPolicy: String
    ): JSONObject = withContext(Dispatchers.IO) {
        require(displayName.length in 1..60 && bio.length <= 160)
        require(profileVisibility in setOf("PUBLIC", "FRIENDS", "PRIVATE"))
        require(dmPolicy in setOf("EVERYONE", "FRIENDS", "NOBODY"))
        requestWithRetry("PATCH", "/v1/me/profile", accessToken,
            JSONObject().put("displayName", displayName).put("bio", bio)
                .put("profileVisibility", profileVisibility).put("dmPolicy", dmPolicy))
    }

    suspend fun getUserProfile(accessToken: String, userId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/users/${userId.asUuidPathSegment()}/profile", accessToken)
            .optJSONObject("profile") ?: JSONObject()
    }

    suspend fun blockUser(accessToken: String, userId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/users/${userId.asUuidPathSegment()}/block", accessToken)
    }

    suspend fun unblockUser(accessToken: String, userId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/users/${userId.asUuidPathSegment()}/block", accessToken)
    }

    suspend fun getBlockedUsers(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/blocks", accessToken)
    }

    suspend fun reportSafetyIssue(accessToken: String, targetType: String, targetId: String, reason: String, details: String = ""): JSONObject = withContext(Dispatchers.IO) {
        require(targetType in setOf("targetUserId", "targetSpaceId", "targetMomentId"))
        require(reason in setOf("SPAM", "HARASSMENT", "INAPPROPRIATE", "CHILD_SAFETY", "IMPERSONATION", "OTHER"))
        require(details.length <= 1000)
        requestWithRetry("POST", "/v1/safety/reports", accessToken, JSONObject().put(targetType, targetId.asUuidPathSegment())
            .put("reason", reason).put("details", details))
    }

    suspend fun getSafetyModerationQueue(accessToken: String, limit: Int = 50): JSONObject = withContext(Dispatchers.IO) {
        require(limit in 1..100)
        requestWithRetry("GET", "/v1/moderation/safety-reports?limit=$limit", accessToken)
    }

    suspend fun reviewSafetyReport(accessToken: String, reportId: String, decision: String, note: String = ""): JSONObject = withContext(Dispatchers.IO) {
        require(UUID_REGEX.matches(reportId))
        require(decision in setOf("RESOLVED", "DISMISSED") && note.length <= 500)
        requestWithRetry("POST", "/v1/moderation/safety-reports/${reportId.asUuidPathSegment()}", accessToken,
            JSONObject().put("decision", decision).put("note", note))
    }

    suspend fun getPushSettings(accessToken: String): Boolean = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/push-settings", accessToken).optBoolean("enabled", true)
    }

    suspend fun setPushSettings(accessToken: String, enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        requestWithRetry("PUT", "/v1/me/push-settings", accessToken, JSONObject().put("enabled", enabled))
            .optBoolean("enabled", enabled)
    }

    suspend fun getMyEntitlement(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/entitlement", accessToken).optJSONObject("entitlement") ?: JSONObject()
    }

    suspend fun validateRustoreSubscription(accessToken: String, productId: String, purchaseId: String): JSONObject = withContext(Dispatchers.IO) {
        require(productId.length in 1..128)
        require(UUID_REGEX.matches(purchaseId))
        requestWithRetry("POST", "/v1/me/subscriptions/rustore/validate", accessToken,
            JSONObject().put("productId", productId).put("purchaseId", purchaseId))
    }

    /** Read server-authoritative video entitlement; invalid responses fail closed to Free. */
    suspend fun getMaxMomentDurationMs(accessToken: String): Int = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/me/entitlement", accessToken)
        val duration = response.optJSONObject("entitlement")?.optInt("maxDurationMs", 2000) ?: 2000
        if (duration in setOf(2000, 5000, 7000, 10000)) duration else 2000
    }

    /** All subscription data comes from the server; never fabricate a local subscription. */
    /** Registers this device's FCM token so the server can push room updates. */
    suspend fun registerPushToken(accessToken: String, deviceId: String, fcmToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("PUT", "/v1/me/push-token", accessToken,
            JSONObject().put("device_id", deviceId).put("fcm_token", fcmToken))
    }

    suspend fun unregisterPushToken(accessToken: String, deviceId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/me/push-token/" + java.net.URLEncoder.encode(deviceId, Charsets.UTF_8.name()), accessToken)
    }

    suspend fun getPrivateCalendar(accessToken: String, period: String, offsetMinutes: Int): JSONObject = withContext(Dispatchers.IO) {
        require(period in setOf("week", "month", "all"))
        require(offsetMinutes in -840..840)
        requestWithRetry("GET", "/v1/me/calendar?period=$period&offsetMinutes=$offsetMinutes", accessToken)
    }

    suspend fun getSubscriptions(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/subscriptions", accessToken)
    }

    suspend fun setRoomNotifications(accessToken: String, roomId: String, enabled: Boolean): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("PATCH", "/v1/spaces/${roomId.asUuidPathSegment()}/subscription", accessToken,
            JSONObject().put("notify", enabled))
    }

    suspend fun setAuthorNotifications(accessToken: String, authorId: String, enabled: Boolean): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("PATCH", "/v1/authors/${authorId.asUuidPathSegment()}/subscription", accessToken,
            JSONObject().put("notify", enabled))
    }

    suspend fun searchPeople(accessToken: String, query: String = ""): JSONObject = withContext(Dispatchers.IO) {
        require(query.length <= 120) { "Слишком длинный поисковый запрос" }
        val encoded = java.net.URLEncoder.encode(query, Charsets.UTF_8.name())
        requestWithRetry("GET", "/v1/discovery/people?q=$encoded", accessToken)
    }

    suspend fun getFriendGraph(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/friends", accessToken)
    }

    suspend fun sendFriendRequest(accessToken: String, recipientId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/me/friend-requests", accessToken, JSONObject().put("recipientId", recipientId.asUuidPathSegment()))
    }

    suspend fun respondFriendRequest(accessToken: String, requestId: String, accept: Boolean): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/me/friend-requests/${requestId.asUuidPathSegment()}/respond", accessToken,
            JSONObject().put("action", if (accept) "ACCEPT" else "DECLINE"))
    }

    suspend fun cancelFriendRequest(accessToken: String, requestId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/me/friend-requests/${requestId.asUuidPathSegment()}", accessToken)
    }

    suspend fun getSubscriptionUpdates(accessToken: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/me/subscription-updates", accessToken)
    }

    suspend fun discoverAuthors(accessToken: String, query: String = ""): List<RemoteAuthor> = withContext(Dispatchers.IO) {
        require(query.length <= 120) { "Слишком длинный поисковый запрос" }
        val encoded = java.net.URLEncoder.encode(query, Charsets.UTF_8.name())
        val response = requestWithRetry("GET", "/v1/discovery/authors?q=$encoded", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteAuthor(
                    id = item.getString("id"),
                    displayName = item.optString("display_name", "Автор MOMENTO"),
                    publicRoomCount = item.optInt("public_room_count", 0)
                ))
            }
        }
    }

    suspend fun setRoomFollow(accessToken: String, roomId: String, follow: Boolean): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry(if (follow) "PUT" else "DELETE", "/v1/spaces/${roomId.asUuidPathSegment()}/subscription", accessToken)
    }

    suspend fun setAuthorFollow(accessToken: String, authorId: String, follow: Boolean): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry(if (follow) "PUT" else "DELETE", "/v1/authors/${authorId.asUuidPathSegment()}/subscription", accessToken)
    }

    suspend fun publishRoom(accessToken: String, roomId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/spaces/${roomId.asUuidPathSegment()}/publish", accessToken, JSONObject())
    }

    suspend fun attachUploadedMoment(accessToken: String, roomId: String, momentId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/spaces/${roomId.asUuidPathSegment()}/moments", accessToken,
            JSONObject().put("momentId", momentId.asUuidPathSegment()))
    }

    /** Authenticated private video retrieval with retry and progress. Cache files remain inside app-private storage. */
    suspend fun downloadMomentVideo(accessToken: String, momentId: String, target: File,
                                    onProgress: (suspend (Int) -> Unit)? = null): File = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                return@withContext downloadMomentVideoOnce(accessToken, momentId, target, onProgress)
            } catch (e: MomentoApiException) {
                if (e.statusCode !in listOf(408, 429, 500, 502, 503, 504)) throw e
                lastError = e
            } catch (e: IOException) {
                lastError = e
            }
            if (attempt < 2) delay(1000L * (attempt + 1) * (attempt + 1))
        }
        throw lastError ?: IOException("Сеть недоступна")
    }

    private suspend fun downloadMomentVideoOnce(accessToken: String, momentId: String, target: File,
                                                 onProgress: (suspend (Int) -> Unit)?): File = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        require(base.startsWith("https://")) { "Для видео требуется HTTPS" }
        val connection = (URL("$base/v1/moments/${momentId.asUuidPathSegment()}/video")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 30_000
            if (accessToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            if (connection.responseCode != 200) {
                val status = connection.responseCode
                throw MomentoApiException(status, "VIDEO_UNAVAILABLE", when (status) {
                    401 -> "Сессия истекла. Войди снова"
                    403, 404 -> "Нет доступа к этому моменту"
                    else -> "Видео недоступно: HTTP $status"
                })
            }
            val size = connection.contentLengthLong
            if (size < 1 || size > MAX_UPLOAD_BYTES) throw IOException("Недопустимый размер видео")
            val temporary = File(target.parentFile, target.name + ".part")
            try {
                connection.inputStream.use { input -> temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val percent = if (size > 0) (copied * 100 / size).toInt().coerceIn(0, 100) else 0
                        if (percent != lastReported) { lastReported = percent; onProgress?.invoke(percent) }
                    }
                } }
                if (temporary.length() != size) throw IOException("Видео получено не полностью")
                if (!temporary.renameTo(target)) throw IOException("Не удалось сохранить видео")
                target
            } finally { temporary.delete() }
        } finally { connection.disconnect() }
    }

    suspend fun listSpaces(accessToken: String): List<RemoteSpace> = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(item.toRemoteSpace())
            }
        }
    }

    suspend fun discoverSpaces(accessToken: String, query: String = ""): List<RemoteSpace> = withContext(Dispatchers.IO) {
        require(query.length <= 120) { "Слишком длинный поисковый запрос" }
        val encoded = java.net.URLEncoder.encode(query, Charsets.UTF_8.name())
        val response = requestWithRetry("GET", "/v1/discovery/spaces?q=$encoded", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) add(items.getJSONObject(index).toRemoteSpace())
        }
    }

    suspend fun listSpaceRoles(accessToken: String, spaceId: String): RemoteSpaceRolesResult = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/roles", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        val roles = buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val rawPermissions = item.optJSONArray("permissions") ?: JSONArray()
                add(RemoteSpaceRole(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    roleKey = if (item.isNull("role_key")) null else item.optString("role_key"),
                    permissions = buildList(rawPermissions.length()) { for (i in 0 until rawPermissions.length()) add(rawPermissions.getString(i)) },
                    isSystem = item.optBoolean("is_system", false)
                ))
            }
        }
        RemoteSpaceRolesResult(roles, response.optBoolean("canManage", false))
    }

    suspend fun listSpaceMembers(accessToken: String, spaceId: String): RemoteSpaceMembersResult = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/members", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        val members = buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteSpaceMember(
                    userId = item.getString("user_id"),
                    displayName = item.optString("display_name", "Участник"),
                    roleId = item.getString("role_id"),
                    roleName = item.optString("role_name", "Участник"),
                    roleKey = if (item.isNull("role_key")) null else item.optString("role_key"),
                    isSelf = item.optBoolean("is_self",false)
                ))
            }
        }
        RemoteSpaceMembersResult(members, response.optBoolean("canManage", false), response.optBoolean("canRemoveMembers", false))
    }

    /** Lists server-pinned moments for a room. */
    suspend fun listPinnedRoomMomentIds(accessToken: String, spaceId: String): RemotePinnedMomentsResult = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/pinned-moments", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        val ids = buildSet {
            for (index in 0 until items.length()) add(items.getJSONObject(index).getString("id"))
        }
        RemotePinnedMomentsResult(ids,response.optBoolean("canPin",false))
    }

    /** Pin or unpin a moment in this room; authorization is enforced by the server. */
    suspend fun setRoomMomentPinned(accessToken: String, spaceId: String, momentId: String, pinned: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val path = "/v1/spaces/${spaceId.asUuidPathSegment()}/moments/${momentId.asUuidPathSegment()}/pin"
        requestWithRetry(if (pinned) "PUT" else "DELETE", path, accessToken)
    }

    /** Current user's reactions and aggregate counts from one room API request. */
    suspend fun listSpaceReactionData(accessToken: String, spaceId: String): RemoteSpaceReactionData = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/reactions", accessToken)
        val mineItems = response.optJSONArray("items") ?: JSONArray()
        val mine = buildMap {
            for (index in 0 until mineItems.length()) {
                val item = mineItems.getJSONObject(index)
                put(item.getString("moment_id"), if (item.isNull("custom_emoji_id")) item.optString("reaction") else "CUSTOM:" + item.getString("custom_emoji_id"))
            }
        }
        val summaryItems = response.optJSONArray("summary") ?: JSONArray()
        val summary = buildMap<String, List<RemoteReactionCount>> {
            for (index in 0 until summaryItems.length()) {
                val item = summaryItems.getJSONObject(index)
                val momentId = item.getString("moment_id")
                val count = RemoteReactionCount(
                    reaction = item.optString("reaction").takeIf { it.isNotBlank() && it != "null" },
                    customEmojiId = item.optString("custom_emoji_id").takeIf { !item.isNull("custom_emoji_id") && it.isNotBlank() },
                    shortcode = item.optString("shortcode").takeIf { !item.isNull("shortcode") && it.isNotBlank() },
                    count = item.optInt("count", 0)
                )
                if (count.count > 0) put(momentId, get(momentId).orEmpty() + count)
            }
        }
        RemoteSpaceReactionData(mine, summary)
    }

    suspend fun listSpaceReactions(accessToken: String, spaceId: String): Map<String, String> =
        listSpaceReactionData(accessToken, spaceId).mine

    suspend fun listSpaceReactionSummary(accessToken: String, spaceId: String): Map<String, List<RemoteReactionCount>> =
        listSpaceReactionData(accessToken, spaceId).summary

    /** Approved custom emojis visible to the authenticated user plus owned pending submissions. */
    suspend fun listCustomEmojis(accessToken: String): RemoteCustomEmojiLibrary = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/custom-emojis", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        val parsed = buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteCustomEmoji(
                    id = item.getString("id"),
                    shortcode = item.getString("shortcode"),
                    mimeType = item.optString("mime_type", ""),
                    moderation = item.optString("moderation", "PENDING"),
                    imageUrl = item.optString("imageUrl").takeIf { it.isNotBlank() },
                    isMine = item.optBoolean("isMine", false)
                ))
            }
        }
        RemoteCustomEmojiLibrary(parsed, response.optInt("limit", 0), response.optInt("used", 0))
    }

    suspend fun createCustomEmoji(accessToken: String, shortcode: String, imageDataUri: String): JSONObject = withContext(Dispatchers.IO) {
        require(shortcode.matches(Regex("[a-zA-Z0-9_]{2,32}")))
        require(imageDataUri.length <= 350_000)
        requestWithRetry("POST", "/v1/custom-emojis", accessToken,
            JSONObject().put("shortcode", shortcode).put("imageData", imageDataUri))
    }

    suspend fun deleteCustomEmoji(accessToken: String, emojiId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/custom-emojis/${emojiId.asUuidPathSegment()}", accessToken)
    }

    /** Download a server-approved custom emoji using the current authenticated session. */
    suspend fun downloadCustomEmojiImage(accessToken: String, emojiId: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        require(base.startsWith("https://")) { "Для эмодзи требуется HTTPS" }
        val connection = (URL("$base/v1/custom-emojis/${emojiId.asUuidPathSegment()}/image")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            if (connection.responseCode != 200) return@withContext null
            val size = connection.contentLengthLong
            if (size !in 1..(256L * 1024L)) return@withContext null
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 256 * 1024) return@withContext null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (bytes.size.toLong() != size) return@withContext null
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.takeIf {
                it.width in 1..128 && it.height in 1..128
            }
        } finally { connection.disconnect() }
    }

    /** Set an approved custom emoji reaction; server enforces plan and room access. */
    suspend fun setMomentCustomReaction(accessToken: String, momentId: String, emojiId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("PUT", "/v1/moments/${momentId.asUuidPathSegment()}/reaction", accessToken,
            JSONObject().put("customEmojiId", emojiId))
    }

    /** Replace the authenticated user's reaction on a moment. */
    suspend fun setMomentReaction(accessToken: String, momentId: String, reaction: String): JSONObject = withContext(Dispatchers.IO) {
        require(reaction in setOf("HEART", "SMILE", "WOW"))
        requestWithRetry("PUT", "/v1/moments/${momentId.asUuidPathSegment()}/reaction", accessToken,
            JSONObject().put("reaction", reaction))
    }

    /** Remove the authenticated user's reaction from a moment. */
    suspend fun removeMomentReaction(accessToken: String, momentId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/moments/${momentId.asUuidPathSegment()}/reaction", accessToken)
    }

    /** Loads persisted room chat messages. The server requires active room membership. */
    suspend fun listRoomChatMessages(accessToken: String, spaceId: String, limit: Int = 100): List<RemoteRoomChatMessage> = withContext(Dispatchers.IO) {
        require(limit in 1..100)
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/chat?limit=$limit", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteRoomChatMessage(
                    id = item.getString("id"),
                    spaceId = item.getString("space_id"),
                    authorId = item.getString("author_id"),
                    displayName = item.optString("display_name", "Участник"),
                    body = item.getString("body"),
                    createdAt = item.getString("created_at")
                ))
            }
        }
    }

    /** Sends a room chat message; server applies membership, block and rate-limit checks. */
    suspend fun sendRoomChatMessage(accessToken: String, spaceId: String, body: String): RemoteRoomChatMessage = withContext(Dispatchers.IO) {
        require(body.trim().isNotEmpty() && body.trim().length <= 500)
        val item = requestWithRetry(
            "POST",
            "/v1/spaces/${spaceId.asUuidPathSegment()}/chat",
            accessToken,
            JSONObject().put("body", body.trim())
        ).getJSONObject("message")
        RemoteRoomChatMessage(
            id = item.getString("id"),
            spaceId = item.getString("space_id"),
            authorId = item.getString("author_id"),
            displayName = item.optString("display_name", "Вы"),
            body = item.getString("body"),
            createdAt = item.getString("created_at")
        )
    }

    suspend fun deleteRoomChatMessage(accessToken: String, messageId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/room-chat-messages/${messageId.asUuidPathSegment()}", accessToken)
    }

    /** Lists visible comments for all moments attached to a room. */
    suspend fun listSpaceComments(accessToken: String, spaceId: String, limit: Int = 500): List<RemoteMomentComment> = withContext(Dispatchers.IO) {
        require(limit in 1..500)
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/comments?limit=$limit", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteMomentComment(
                    id = item.getString("id"),
                    momentId = item.getString("moment_id"),
                    authorId = item.getString("author_id"),
                    displayName = item.optString("display_name", "Участник"),
                    body = item.getString("body"),
                    createdAt = item.getString("created_at")
                ))
            }
        }
    }

    /** Lists comments only when the viewer can currently access the moment. */
    suspend fun listMomentComments(accessToken: String, momentId: String, limit: Int = 100): List<RemoteMomentComment> = withContext(Dispatchers.IO) {
        require(limit in 1..100)
        val response = requestWithRetry("GET", "/v1/moments/${momentId.asUuidPathSegment()}/comments?limit=$limit", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteMomentComment(
                    id = item.getString("id"),
                    momentId = item.getString("moment_id"),
                    authorId = item.getString("author_id"),
                    displayName = item.optString("display_name", "Участник"),
                    body = item.getString("body"),
                    createdAt = item.getString("created_at")
                ))
            }
        }
    }

    /** Create a server-authorized comment; room membership permissions are checked by the API. */
    suspend fun createMomentComment(accessToken: String, momentId: String, body: String): RemoteMomentComment = withContext(Dispatchers.IO) {
        val response = requestWithRetry(
            "POST",
            "/v1/moments/${momentId.asUuidPathSegment()}/comments",
            accessToken,
            JSONObject().put("body", body)
        ).getJSONObject("comment")
        RemoteMomentComment(
            id = response.getString("id"),
            momentId = response.getString("moment_id"),
            authorId = response.getString("author_id"),
            displayName = response.optString("display_name", "Вы"),
            body = response.getString("body"),
            createdAt = response.getString("created_at")
        )
    }

    suspend fun deleteMomentComment(accessToken: String, commentId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/comments/${commentId.asUuidPathSegment()}", accessToken)
    }

    /** Remove membership only; the server protects the room owner and the caller. */
    suspend fun removeSpaceMember(accessToken: String, spaceId: String, userId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/spaces/${spaceId.asUuidPathSegment()}/members/${userId.asUuidPathSegment()}", accessToken)
    }

    suspend fun createSpaceRole(accessToken: String, spaceId: String, name: String, permissions: List<String>): RemoteSpaceRole = withContext(Dispatchers.IO) {
        val body = JSONObject().put("name", name).put("permissions", JSONArray(permissions))
        requestWithRetry("POST", "/v1/spaces/${spaceId.asUuidPathSegment()}/roles", accessToken, body).toRemoteSpaceRole()
    }

    suspend fun updateSpaceRole(accessToken: String, spaceId: String, roleId: String, name: String, permissions: List<String>): RemoteSpaceRole = withContext(Dispatchers.IO) {
        val body = JSONObject().put("name", name).put("permissions", JSONArray(permissions))
        requestWithRetry("PATCH", "/v1/spaces/${spaceId.asUuidPathSegment()}/roles/${roleId.asUuidPathSegment()}", accessToken, body).toRemoteSpaceRole()
    }

    suspend fun deleteSpaceRole(accessToken: String, spaceId: String, roleId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/spaces/${spaceId.asUuidPathSegment()}/roles/${roleId.asUuidPathSegment()}", accessToken)
    }

    suspend fun assignSpaceRole(accessToken: String, spaceId: String, userId: String, roleId: String): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("roleId", roleId)
        requestWithRetry("PUT", "/v1/spaces/${spaceId.asUuidPathSegment()}/members/${userId.asUuidPathSegment()}/role", accessToken, body)
    }

    suspend fun getRoomFilm(accessToken: String, spaceId: String): RemoteRoomFilm = withContext(Dispatchers.IO) {
        requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/film", accessToken).toRemoteRoomFilm()
    }

    suspend fun saveRoomFilm(accessToken: String, spaceId: String, draft: RoomFilmDraft): RemoteRoomFilm = withContext(Dispatchers.IO) {
        val clips = JSONArray()
        draft.clips.forEach { clip ->
            clips.put(JSONObject()
                .put("momentId",clip.momentId)
                .put("position",clip.position)
                .put("trackIndex",clip.trackIndex)
                .put("trimStartMs",clip.trimStartMs)
                .put("trimEndMs",clip.trimEndMs)
                .put("transitionAfter",clip.transitionAfter))
        }
        val body = JSONObject()
            .put("expectedRevision",draft.expectedRevision)
            .put("title",draft.title)
            .put("style",draft.style)
            .put("musicMode",draft.musicMode)
            .put("musicTrackId",draft.musicTrackId ?: JSONObject.NULL)
            .put("clips",clips)
        requestWithRetry("PUT", "/v1/spaces/${spaceId.asUuidPathSegment()}/film", accessToken, body).toRemoteRoomFilm()
    }

    suspend fun joinPublicSpace(accessToken: String, spaceId: String): JSONObject = withContext(Dispatchers.IO) {
        requestWithRetry("POST", "/v1/spaces/${spaceId.asUuidPathSegment()}/join", accessToken, JSONObject())
    }

    suspend fun listJoinRequests(accessToken: String, spaceId: String): List<JoinRequest> = withContext(Dispatchers.IO) {
        val response = requestWithRetry("GET", "/v1/spaces/${spaceId.asUuidPathSegment()}/join-requests", accessToken)
        val items = response.optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(JoinRequest(item.getString("id"), item.getString("user_id"), item.optString("display_name"), item.getString("status"), item.getString("created_at")))
            }
        }
    }

    suspend fun reviewJoinRequest(accessToken: String, spaceId: String, requestId: String, approve: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("decision", if (approve) "APPROVED" else "REJECTED")
        requestWithRetry("POST", "/v1/spaces/${spaceId.asUuidPathSegment()}/join-requests/${requestId.asUuidPathSegment()}/review", accessToken, body)
    }

    suspend fun createSyncedRoom(accessToken: String, localId: String, name: String, description: String, visibility: String): String = withContext(Dispatchers.IO) {
        require(visibility == "PUBLIC" || visibility == "PRIVATE")
        val body = JSONObject().put("clientRoomId", localId.asUuidPathSegment())            .put("name",name).put("description",description).put("kind","CIRCLE")
            .put("visibility",visibility)
            .put("joinPolicy",if (visibility == "PUBLIC") "OPEN" else "INVITE_ONLY")
        requestWithRetry("POST","/v1/spaces",accessToken,body).getString("id")
    }

    suspend fun createPrivateCircle(accessToken: String, name: String): RemoteSpace = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        require(cleanName.length in 2..60) { "Название комнаты должно содержать от 2 до 60 символов" }
        val body = JSONObject()
            .put("name", cleanName)
            .put("description", "")
            .put("kind", "CIRCLE")
            .put("visibility", "PRIVATE")
            .put("joinPolicy", "INVITE_ONLY")
        requestWithRetry("POST", "/v1/spaces", accessToken, body).toRemoteSpace()
    }

    suspend fun createInvite(
        accessToken: String,
        spaceId: String,
        expiresInHours: Int = 168,
        maxUses: Int? = null
    ): CreatedInvite = withContext(Dispatchers.IO) {
        require(expiresInHours in 1..720)
        require(maxUses == null || maxUses in 1..500)
        val body = JSONObject().put("expiresInHours", expiresInHours)
        if (maxUses != null) body.put("maxUses", maxUses)
        val response = requestWithRetry("POST", "/v1/spaces/${spaceId.asPathSegment()}/invites", accessToken, body)
        CreatedInvite(response.getString("inviteId"), response.getString("inviteUrl"), response.getString("expiresAt"))
    }

    suspend fun revokeInvite(accessToken: String, spaceId: String, inviteId: String) = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/spaces/${spaceId.asUuidPathSegment()}/invites/${inviteId.asUuidPathSegment()}", accessToken)
    }

    suspend fun acceptInvite(accessToken: String, token: String): String = withContext(Dispatchers.IO) {
        require(token.matches(Regex("[A-Za-z0-9_-]{40,64}"))) { "Некорректное приглашение" }
        requestWithRetry("POST", "/v1/invites/${token.asPathSegment()}/accept", accessToken, JSONObject())
            .getString("spaceId")
    }

    /** Loads one page of the shared room timeline. The server enforces membership and visibility. */
    suspend fun getSpaceTimeline(
        accessToken: String,
        spaceId: String,
        cursor: TimelineCursor? = null,
        limit: Int = 20
    ): RemoteTimelinePage = withContext(Dispatchers.IO) {
        require(limit in 1..50) { "Размер страницы должен быть от 1 до 50" }
        val id = spaceId.asUuidPathSegment()
        val query = buildString {
            append("?limit=").append(limit)
            if (cursor != null) {
                require(cursor.before.isNotBlank()) { "Не задано время курсора" }
                append("&before=").append(java.net.URLEncoder.encode(cursor.before, Charsets.UTF_8.name()))
                append("&beforeId=").append(cursor.beforeId.asUuidPathSegment())
            }
        }
        val response = requestWithRetry("GET", "/v1/spaces/$id/moments$query", accessToken)
        val array = response.optJSONArray("items") ?: JSONArray()
        val items = buildList(array.length()) {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    RemoteMoment(
                        id = item.getString("id"),
                        ownerId = item.getString("owner_id"),
                        capturedAt = item.getString("captured_at"),
                        durationMs = item.getInt("duration_ms"),
                        caption = if (item.isNull("caption")) null else item.optString("caption"),
                        authorDisplayName = item.optString("display_name", "MOMENTO user")
                    )
                )
            }
        }
        val rawCursor = response.optJSONObject("nextCursor")
        val nextCursor = if (rawCursor == null) null else {
            TimelineCursor(
                before = rawCursor.getString("before"),
                beforeId = rawCursor.getString("beforeId")
            )
        }
        RemoteTimelinePage(items, nextCursor)
    }

    /** Server-side capsules only; local moments have no server UUID until uploaded. */
    suspend fun listCapsules(accessToken: String): List<RemoteCapsule> = withContext(Dispatchers.IO) {
        val items = requestWithRetry("GET", "/v1/me/capsules", accessToken).optJSONArray("items") ?: JSONArray()
        buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(RemoteCapsule(
                    id = item.getString("id"),
                    releaseAt = item.getString("release_at"),
                    createdAt = item.getString("created_at"),
                    unlocked = item.getBoolean("unlocked"),
                    momentId = if (item.isNull("moment_id")) null else item.optString("moment_id")
                ))
            }
        }
    }

    suspend fun createCapsule(accessToken: String, remoteMomentId: String, releaseAtIso: String): JSONObject = withContext(Dispatchers.IO) {
        require(releaseAtIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?Z"))) { "Некорректная дата открытия" }
        requestWithRetry("POST", "/v1/me/capsules", accessToken,
            JSONObject().put("momentId", remoteMomentId.asUuidPathSegment()).put("releaseAt", releaseAtIso))
    }

    suspend fun cancelCapsule(accessToken: String, capsuleId: String): Unit = withContext(Dispatchers.IO) {
        requestWithRetry("DELETE", "/v1/me/capsules/${capsuleId.asUuidPathSegment()}", accessToken)
    }

    /** Upload a locally recorded MP4; only successful server acknowledgement returns an ID.
     * Do not delete local files on failure. Automatic retry requires idempotency support.
     */
    suspend fun uploadMoment(accessToken: String, file: File, capturedAtMillis: Long, clientRequestId: String): String = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "Требуется авторизация" }
        require(file.isFile && file.length() in 1L..MAX_UPLOAD_BYTES) { "Недопустимый размер видео" }
        require(capturedAtMillis > 0 && capturedAtMillis <= System.currentTimeMillis() + 300_000) { "Некорректная дата записи" }
        require(clientRequestId.matches(UUID_REGEX)) { "Некорректный идентификатор загрузки" }
        val normalizedBase = baseUrl.trimEnd('/')
        require(normalizedBase.startsWith("https://")) { "Для API разрешён только HTTPS" }
        val connection = (URL(normalizedBase + "/v1/me/moments/upload").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 45_000
            useCaches = false
            doOutput = true
            setFixedLengthStreamingMode(file.length())
            setRequestProperty("Content-Type", "video/mp4")
            setRequestProperty("Accept", "application/json")
            if (accessToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("X-Momento-Captured-At", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(capturedAtMillis)))
            setRequestProperty("X-Momento-Request-Id", clientRequestId)
        }
        try {
            file.inputStream().use { input -> connection.outputStream.use { output -> input.copyTo(output) } }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
            if (status !in 200..299) {
                val code = json.optString("error", "HTTP_ERROR")
                throw MomentoApiException(status, code, code)
            }
            val momentId = json.getJSONObject("moment").getString("id")
            require(momentId.matches(UUID_REGEX)) { "Некорректный ответ сервера" }
            momentId
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun requestWithRetry(
        method: String,
        path: String,
        accessToken: String,
        body: JSONObject? = null
    ): JSONObject {
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                return request(method, path, accessToken, body)
            } catch (e: MomentoApiException) {
                // Retry only transient server/network failures; 4xx are the caller's problem.
                if (e.statusCode !in listOf(408, 429, 500, 502, 503, 504)) throw e
                lastError = e
            } catch (e: java.io.IOException) {
                lastError = e
            }
            if (attempt < 2) delay(1000L * (attempt + 1) * (attempt + 1))
        }
        throw lastError ?: java.io.IOException("Сеть недоступна")
    }

    private fun request(
        method: String,
        path: String,
        accessToken: String,
        body: JSONObject? = null
    ): JSONObject {
        val publicRead = method == "GET" && (path.startsWith("/v1/discovery/spaces?") ||
            Regex("^/v1/spaces/[0-9a-f-]{36}/moments\\?").containsMatchIn(path))
        require(accessToken.isNotBlank() || publicRead) { "Требуется авторизация" }
        val normalizedBase = baseUrl.trimEnd('/')
        require(normalizedBase.startsWith("https://")) { "Для API разрешён только HTTPS" }
        val connection = (URL(normalizedBase + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            if (accessToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $accessToken")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
            if (status !in 200..299) {
                val code = json.optString("error", "HTTP_ERROR")
                val message = json.optString("message", code)
                throw MomentoApiException(status, code, message)
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toRemoteRoomFilm(): RemoteRoomFilm {
        val rawProject = optJSONObject("project")
        val project = rawProject?.let {
            RemoteRoomFilmProject(
                id = it.getString("id"),
                spaceId = it.getString("space_id"),
                title = it.getString("title"),
                style = it.getString("style"),
                musicMode = it.getString("music_mode"),
                musicTrackId = if (it.isNull("music_track_id")) null else it.optString("music_track_id"),
                revision = it.getInt("revision")
            )
        }
        val rawClips = optJSONArray("clips") ?: JSONArray()
        val clips = buildList(rawClips.length()) {
            for (index in 0 until rawClips.length()) {
                val clip = rawClips.getJSONObject(index)
                add(RemoteRoomFilmClip(
                    id = clip.getString("id"),
                    momentId = clip.getString("moment_id"),
                    position = clip.getInt("position"),
                    trackIndex = clip.optInt("track_index",0),
                    trimStartMs = clip.getInt("trim_start_ms"),
                    trimEndMs = clip.getInt("trim_end_ms"),
                    transitionAfter = clip.optString("transition_after","CUT"),
                    durationMs = clip.getInt("duration_ms"),
                    capturedAt = clip.getString("captured_at"),
                    ownerId = clip.getString("owner_id"),
                    authorDisplayName = clip.optString("display_name","MOMENTO user")
                ))
            }
        }
        return RemoteRoomFilm(project,clips,optBoolean("canEdit",false))
    }

    private fun JSONObject.toRemoteSpaceRole(): RemoteSpaceRole {
        val rawPermissions = optJSONArray("permissions") ?: JSONArray()
        return RemoteSpaceRole(
            id = getString("id"),
            name = getString("name"),
            roleKey = if (isNull("role_key")) null else optString("role_key"),
            permissions = buildList(rawPermissions.length()) {
                for (index in 0 until rawPermissions.length()) add(rawPermissions.getString(index))
            },
            isSystem = optBoolean("is_system", false)
        )
    }

    private fun JSONObject.toRemoteSpace() = RemoteSpace(
        id = getString("id"),
        name = getString("name"),
        description = optString("description", ""),
        kind = getString("kind"),
        visibility = getString("visibility"),
        joinPolicy = if (has("join_policy")) getString("join_policy") else getString("joinPolicy"),
        memberCount = optInt("memberCount", optInt("member_count", 1)),
        createdAt = optString("created_at", optString("createdAt"))
    )

    private fun String.asPathSegment(): String {
        require(matches(Regex("[A-Za-z0-9_-]{1,64}"))) { "Некорректный идентификатор" }
        return this
    }

    private fun String.asUuidPathSegment(): String {
        require(matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"))) {
            "Некорректный идентификатор комнаты или приглашения"
        }
        return this
    }

    /** Reports a moment or room: POST /complaints. Moderation hides content after a threshold. */
    suspend fun fileComplaint(accessToken: String, targetType: String, targetId: String, reason: String): Boolean =
        runCatching {
            val body = buildString {
                append("{\"targetType\":\"").append(targetType).append("\",\"targetId\":\"").append(targetId)
                append("\",\"reason\":\"").append(reason.replace("\"", "'")).append("\"}")
            }
            val request = java.net.URL(baseUrl.trimEnd('/') + "/complaints").openConnection() as java.net.HttpURLConnection
            request.requestMethod = "POST"
            request.doOutput = true
            request.setRequestProperty("Authorization", "Bearer $accessToken")
            request.setRequestProperty("Content-Type", "application/json")
            request.outputStream.use { it.write(body.toByteArray()) }
            request.responseCode in 200..299
        }.getOrDefault(false)
}