package ru.momento.app.data

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RemoteRoomCacheTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun clearingOneRoomPreservesOriginalsAndOtherCaches() {
        val root = folder.root
        val cache = RemoteRoomCache(root, "first", "room")
        val downloaded = requireNotNull(cache.video("moment"))
        val partial = File(downloaded.parentFile, "pending.mp4.part")
        val anotherRoom = requireNotNull(RemoteRoomCache(root, "first", "other").video("moment"))
        val anotherAccount = requireNotNull(RemoteRoomCache(root, "second", "room").video("moment"))
        val original = File(root, "originals/moment.mp4")
        for (file in listOf(downloaded, partial, anotherRoom, anotherAccount, original)) {
            file.parentFile?.mkdirs()
            file.writeText("test")
        }

        cache.clear()
        cache.clear()

        assertFalse(downloaded.exists())
        assertFalse(partial.exists())
        assertTrue(anotherRoom.exists())
        assertTrue(anotherAccount.exists())
        assertTrue(original.exists())
    }

    @Test
    fun rejectsIdentifiersWithPathSeparators() {
        val root = folder.root
        assertNull(RemoteRoomCache(root, "../other", "room").video("moment"))
        assertNull(RemoteRoomCache(root, "account", "../room").video("moment"))
        assertNull(RemoteRoomCache(root, "account", "room").video("../moment"))
    }
}
