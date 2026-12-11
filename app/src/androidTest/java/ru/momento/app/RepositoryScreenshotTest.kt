package ru.momento.app

import android.Manifest
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.momento.app.network.MomentoAuthSession
import ru.momento.app.network.MomentoSessionVault
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RepositoryScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO
    )

    @Test fun offlineNavigationAndCamera() {
        assumeTrue(
            !BuildConfig.MOMENTO_API_CONFIGURED &&
                InstrumentationRegistry.getArguments().getString("momentoCaptureScreens") == "true"
        )
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = MomentoSessionVault(target)
        val output = File(target.filesDir, "qa-screens").apply { mkdirs() }
        val mode = InstrumentationRegistry.getArguments().getString("momentoTheme") ?: "light"

        vault.clear()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("MOMENTO").assertIsDisplayed()
            capture(output, mode, "01-welcome")
            tap("Войти как гость")
            compose.onNodeWithText("Жизнь в моментах").assertIsDisplayed()
            capture(output, mode, "02-guest")
            tap("Комнаты")
            compose.onNodeWithText("Открытые комнаты").assertIsDisplayed()
            capture(output, mode, "03-discovery-offline")
            back(scenario)
            tap("Войти, чтобы записать момент")
            compose.onNodeWithText("Вернуться в гостевой режим").assertIsDisplayed()
            back(scenario)
            compose.onNodeWithText("Жизнь в моментах").assertIsDisplayed()
        }

        // Test-only local identity. An offline build cannot authenticate against a live server.
        vault.save(MomentoAuthSession("qa-local-access", "qa-local-refresh", "Bearer", 3600), UUID.randomUUID().toString())
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                compose.onNodeWithText("Твой момент — сейчас").assertIsDisplayed()
                capture(output, mode, "04-home")
                tap("+ Создать")
                compose.onNodeWithText("Создать комнату").assertIsDisplayed()
                capture(output, mode, "05-room-creation")
                scrollTo("Название комнаты")
                compose.onNode(hasText("Название комнаты") and hasSetTextAction())
                    .performTextInput("Прогулка")
                scrollTo("Сохранить черновик")
                tap("Сохранить черновик")
                awaitText("Мои комнаты")
                capture(output, mode, "06-rooms")
                tap("Прогулка")
                awaitText("Назад к комнатам")
                capture(output, mode, "07-room")
                tap("Записать момент")
                compose.onNodeWithText("Момент 2–5 секунд").assertIsDisplayed()
                val record = androidx.compose.ui.test.hasContentDescription("Записать момент") and hasClickAction()
                compose.waitUntil(20_000) {
                    compose.onAllNodes(record and isEnabled()).fetchSemanticsNodes().size == 1
                }
                capture(output, mode, "08-camera")
                compose.onNodeWithContentDescription("Записать момент").performClick()
                awaitText("Отменить запись")
                capture(output, mode, "09-recording")
                val play = hasText("Смотреть") and hasClickAction() and isEnabled()
                compose.waitUntil(20_000) {
                    compose.onAllNodes(play).fetchSemanticsNodes().size == 1
                }
                compose.onNode(play).performClick()
                awaitText("Момент 1 из 1")
                compose.waitUntil(15_000) {
                    compose.onAllNodes(hasTestTag("room-video-rendered")).fetchSemanticsNodes().size == 1
                }
                capture(output, mode, "10-playback")
                awaitText("Играть")
                tap("Играть")
                compose.onNodeWithText("Пауза").assertIsDisplayed()
                back(scenario)
                tap("Профиль")
                compose.onNodeWithText("Обо мне").assertIsDisplayed()
                capture(output, mode, "11-profile")
                scrollTo("Календарь жизни")
                tap("Календарь жизни")
                compose.onNodeWithText("Моментов: 1").assertIsDisplayed()
                capture(output, mode, "12-calendar")
                tap("Смотреть день")
                awaitText("Момент 1 из 1")
                compose.waitUntil(15_000) {
                    compose.onAllNodes(hasTestTag("room-video-rendered")).fetchSemanticsNodes().size == 1
                }
                capture(output, mode, "13-day-playback")
                compose.onNodeWithContentDescription("Включить звук").performClick()
                compose.onNodeWithContentDescription("Выключить звук").assertIsDisplayed()
                back(scenario)
                compose.onNodeWithText("Моментов: 1").assertIsDisplayed()
                back(scenario)
                compose.onNodeWithText("Личные моменты и настройки").assertIsDisplayed()
            }
        } finally {
            vault.clear()
        }
    }

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun scrollTo(text: String) {
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))
    }

    private fun awaitText(text: String, timeout: Long = 10_000) {
        compose.waitUntil(timeout) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun back(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun capture(output: File, mode: String, name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        // Compose semantics can be updated before SurfaceFlinger presents the new frame.
        SystemClock.sleep(200)
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(output, "$mode-$name.png").outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
    }
}
