package ru.momento.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun consentThenGuestCanExploreWithoutJoiningOrCreatingRooms() {
        fun tap(label: String) = ui.onNodeWithText(label).performClick()
        fun tab(label: String) = ui.onNode(hasText(label) and hasAnyAncestor(hasTestTag("main-tabs"))).performClick()
        fun capture(name: String) {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                ui.waitForIdle()
                android.os.SystemClock.sleep(600)
                captureDesign("guest-$name.png")
            }
        }

        ui.onNodeWithText("Дата рождения").assertDoesNotExist()
        ui.onNodeWithText("Согласие на обработку данных").assertIsDisplayed()
        capture("consent")
        tap("Согласен")
        ui.waitUntil(15_000L) { ui.onAllNodesWithText("Войти как гость").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("MOMENTO").assertIsDisplayed()
        tap("Войти как гость")
        ui.onNodeWithText("Записать личный момент").assertIsDisplayed()
        if (!BuildConfig.MOMENTO_API_CONFIGURED) {
            tap("Утро Москвы")
            ui.onNodeWithText("Вход в комнату").assertIsDisplayed()
            capture("restricted")
            tap("Остаться гостем")
            tab("Поиск")
            tap("Утро Москвы")
            tap("Остаться гостем")
        }
        tab("Создать")
        ui.onNodeWithText("Предпросмотр для гостя", substring = true).assertIsDisplayed()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Войти для создания комнаты"))
        ui.onNodeWithText("Сохранить черновик").assertDoesNotExist()
        tab("Мои комнаты")
        tap("Личный архив (0)")
        ui.onNodeWithText("Мой архив").assertIsDisplayed()
        tab("Профиль")
        capture("profile")
        tap("Дата рождения")
        ui.onNode(hasSetTextAction()).performTextInput("01.01.1990")
        tap("Сохранить дату")
        tab("Комнаты")
        tab("Профиль")
        ui.onNodeWithText("Дата рождения · 01.01.1990").assertIsDisplayed()
        tap("Настройки")
        ui.onNodeWithText("Перейти ко входу").assertIsDisplayed()
        capture("settings")
        tap("Перейти ко входу")
        tap("Продолжить на устройстве")
        tab("Профиль")
        ui.onNodeWithText("Дата рождения").assertIsDisplayed()
        ui.onNodeWithText("Дата рождения · 01.01.1990").assertDoesNotExist()
    }
}
