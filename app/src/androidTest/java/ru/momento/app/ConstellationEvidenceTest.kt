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
            captureDesign("constellation-$name.png")
        }

        ui.onNode(hasSetTextAction()).performTextInput("01.01.1990")
        tap("Продолжить")
        tap("Согласен")
        tap("Продолжить на устройстве")
        for (name in listOf("Семья", "Кофе", "В горах", "Выходные")) {
            tab("Создать")
            ui.onAllNodes(hasSetTextAction())[0].performTextInput(name)
            ui.onNode(hasScrollAction() and hasAnyDescendant(hasText("Создать комнату")))
                .performScrollToNode(hasText("Сохранить черновик"))
            tap("Сохранить черновик")
            ui.waitUntil(60_000) {
                ui.onAllNodesWithText("Снять момент").fetchSemanticsNodes().isNotEmpty()
            }
        }
        save("mine")
        tab("Создать")
        save("create")
        tab("Поиск")
        save("search")
        tab("Профиль")
        save("profile")
        tab("Комнаты")
        save("rooms")
        tap("Записать момент")
        ui.onNodeWithText("Закрыть").assertIsDisplayed()
        ui.waitUntil(60_000) {
            ui.onAllNodes(hasContentDescription("Записать момент") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        save("camera")
    }
}
