package ru.momento.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.momento.app.data.LocalCapsuleStore
import ru.momento.app.ui.ProfileIdentity
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LocalAccountDataTest {
    @Test fun profileDetailsBelongOnlyToTheirOwner() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        ProfileIdentity.write(context, owner, "Имя", "О себе")

        assertEquals("Имя" to "О себе", ProfileIdentity.read(context, owner))
        assertEquals("" to "", ProfileIdentity.read(context, other))
    }

    @Test fun capsuleKeepsItsMomentAndCannotOpenEarlyOrAcrossAccounts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        val momentId = UUID.randomUUID().toString()
        val locked = LocalCapsuleStore.create(context, owner, momentId, "Капсула", Long.MAX_VALUE)

        LocalCapsuleStore.markOpened(context, owner, locked.id)
        assertFalse(LocalCapsuleStore.list(context, owner).single().opened)
        assertEquals(momentId, LocalCapsuleStore.list(context, owner).single().momentId)
        assertTrue(LocalCapsuleStore.list(context, other).isEmpty())

        val ready = LocalCapsuleStore.create(context, owner, momentId, "Готова", 0L)
        LocalCapsuleStore.markOpened(context, other, ready.id)
        assertFalse(LocalCapsuleStore.list(context, owner).first { it.id == ready.id }.opened)
        LocalCapsuleStore.markOpened(context, owner, ready.id)
        assertTrue(LocalCapsuleStore.list(context, owner).first { it.id == ready.id }.opened)
    }
}
