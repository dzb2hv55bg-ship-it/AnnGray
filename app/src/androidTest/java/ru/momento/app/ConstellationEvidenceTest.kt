package ru.momento.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Optional capture on a fresh offline emulator with camera and microphone granted. */
class ConstellationEvidenceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun sixDestinations() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("constellation") == "true")
        fun tap(label: String) = ui.onNodeWithText(label).performClick()
        fun tab(label: String) = ui.onNode(hasText(label) and hasAnyAncestor(hasTestTag("main-tabs"))).performClick()
        fun save(name: String) {
            ui.waitForIdle()
            // UiAutomation captures the display compositor, one frame behind Compose.
            android.os.SystemClock.sleep(if (name == "camera") 2000L else 600L)
            captureDesign("constellation-$name.png")
        }

        tap("Согласен")
        ui.waitUntil(15_000L) { ui.onAllNodesWithText("Войти как гость").fetchSemanticsNodes().isNotEmpty() }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val owner = ru.momento.app.data.LocalAccountStore.ensure(context)
        ru.momento.app.data.LocalSpaceDatabase(context, owner).use { rooms ->
            for ((name, icon) in listOf("Семья" to "🌙", "Кофе" to "☕", "В горах" to "🏔", "Выходные" to "🌲")) {
                rooms.createRoom(name, "", "PRIVATE", "День", icon)
            }
        }
        tap("Продолжить на устройстве")
        ui.waitUntil(60_000) {
            ui.onAllNodesWithText("Выходные").fetchSemanticsNodes().isNotEmpty()
        }
        tab("Мои комнаты")
        save("mine")
        tab("Создать")
        save("create")
        tab("Поиск")
        save("search")
        tab("Профиль")
        save("profile")
        tab("Комнаты")
        save("rooms")
        val start = android.os.SystemClock.elapsedRealtime()
        tap("Записать момент")
        ui.onNodeWithText("Закрыть").assertIsDisplayed()
        ui.waitUntil(60_000) {
            ui.onAllNodes(hasContentDescription("Записать момент") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        val ready = android.os.SystemClock.elapsedRealtime() - start
        save("camera")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val metrics = android.os.Bundle()
        metrics.putString("stream", "Camera button ready ms=$ready, PSS KiB=" + android.os.Debug.getPss() + "\n")
        instrumentation.sendStatus(0, metrics)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("dumpsys gfxinfo ru.momento.app")
        ).bufferedReader().useLines { lines ->
            for (line in lines.filter { it.startsWith("Total frames") || it.contains("percentile:") || it.startsWith("Janky frames") }) {
                metrics.putString("stream", "$line\n")
                instrumentation.sendStatus(0, metrics)
            }
        }
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        check(ru.momento.app.data.RoomAlarmReceiver().post(context, test = true))
        ui.waitUntil(10_000) {
            manager.activeNotifications.any { it.id == 84133 && it.notification.channelId == "momento_record" }
        }
        manager.cancel(84133)
        val scheduler = ru.momento.app.data.RoomAlarmScheduler
        val prefs = context.getSharedPreferences("momento_account_alarms", 0)
        scheduler.setAccount(context, owner)
        scheduler.updateSettings(context, 7, 480, 1320, 30)
        scheduler.setEnabled(context, true)
        val state = org.json.JSONObject(prefs.getString("state", "{}")!!)
        check(state.getLong("pending") > 0)
        // Controlled local clock, sixth reminder outside the former 09–21 window.
        val time = java.time.ZonedDateTime.now().withHour(21).withMinute(15)
        val epoch = time.toInstant().toEpochMilli()
        state.put("pending", epoch).put("deliveredCount", 5).put("deliveredDay", time.toLocalDate().toString())
        check(prefs.edit().putString("state", state.toString()).commit())
        check(scheduler.consume(context, epoch, time) { ru.momento.app.data.RoomAlarmReceiver().post(context) })
        check(!scheduler.consume(context, epoch, time) { error("Repeated slot") })
        ui.waitUntil(10_000) { manager.activeNotifications.any { it.id == 84132 } }
        manager.cancel(84132)
        scheduler.setEnabled(context, false)
    }
}
