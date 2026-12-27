package ru.momento.app

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import ru.momento.app.data.LocalSpace
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.ui.AgeGateScreen
import ru.momento.app.ui.ConsentScreen
import ru.momento.app.ui.LifeCalendarScreen
import ru.momento.app.ui.CreateRoomScreen
import ru.momento.app.ui.LiveHomeScreen
import ru.momento.app.ui.MyRoomsScreen
import ru.momento.app.ui.RoomSearchScreen
import ru.momento.app.ui.theme.MomentoTheme
import java.io.File

class DesignEvidenceTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun renderRoomDestinationsInBothThemes() {
        val exampleRooms = listOf(
            LocalSpace("trip", "Выходные", 0L, "LOCAL", "Поездка за город", topic = "Путешествие"),
            LocalSpace("family", "Семья", 0L, "LOCAL", "Моменты дома", topic = "Семья")
        )
        var screen by mutableStateOf("rooms")
        var dark by mutableStateOf(false)
        composeRule.setContent {
            MomentoTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    when (screen) {
                        "rooms" -> LiveHomeScreen(exampleRooms, "trip", {}, {}, {}, {})
                        "empty" -> LiveHomeScreen(emptyList(), null, {}, {}, {}, {})
                        "create" -> CreateRoomScreen({ _, _, _, _, _ -> }, {})
                        "mine" -> MyRoomsScreen(exampleRooms, {}, {})
                        "search" -> RoomSearchScreen(exampleRooms, {})
                        "age" -> AgeGateScreen({}, {})
                        "consent" -> ConsentScreen({}, {})
                        else -> LifeCalendarScreen(emptyList(), api = MomentoApiClient())
                    }
                }
            }
        }
        val screens = mapOf(
            "rooms" to "Комнаты",
            "empty" to "Комнат пока нет",
            "create" to "Создать комнату",
            "mine" to "Мои комнаты",
            "search" to "Поиск",
            "age" to "Подтверждение возраста",
            "consent" to "Согласие на обработку данных",
            "calendar" to "Календарь жизни"
        )
        for (isDark in listOf(false, true)) {
            for ((route, heading) in screens) {
                composeRule.runOnIdle {
                    screen = route
                    dark = isDark
                }
                composeRule.onNodeWithText(heading).assertIsDisplayed()
                capture("$route-${if (isDark) "dark" else "light"}.png")
            }
        }
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val directory = File(instrumentation.targetContext.filesDir, "design-audit")
        check(directory.isDirectory || directory.mkdir())
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(directory, name).outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
        // A Gradle test run may uninstall the target APK before the host collects artifacts.
        val command = "mkdir -p /data/local/tmp/momento-design-audit && " +
            "run-as ru.momento.app cat files/design-audit/$name > /data/local/tmp/momento-design-audit/$name"
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }
}
