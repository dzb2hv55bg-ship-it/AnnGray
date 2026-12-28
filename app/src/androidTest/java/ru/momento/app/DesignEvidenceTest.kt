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
import ru.momento.app.ui.ProfileBirthDate
import ru.momento.app.ui.ConsentScreen
import ru.momento.app.ui.LifeCalendarScreen
import ru.momento.app.ui.CreateRoomScreen
import ru.momento.app.ui.LiveHomeScreen
import ru.momento.app.ui.MyRoomsScreen
import ru.momento.app.ui.RoomSearchScreen
import ru.momento.app.ui.theme.MomentoTheme

@androidx.test.filters.SdkSuppress(minSdkVersion = 31)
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
                        "birthday" -> ProfileBirthDate("example")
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
            "birthday" to "Дата рождения",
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
                composeRule.waitForIdle()
                android.os.SystemClock.sleep(300)
                captureDesign("$route-${if (isDark) "dark" else "light"}.png")
            }
        }
    }
}

internal fun captureDesign(name: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val directory = "/data/local/tmp/momento-design-audit"
    val output = "$directory/$name"
    // Transfer directly to shell-owned storage before Gradle tears down the test app.
    val automation = instrumentation.uiAutomation
    fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
    shell("mkdir -p $directory")
    val (stdout, stdin) = automation.executeShellCommandRw("dd of=$output")
    val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
    try {
        ParcelFileDescriptor.AutoCloseOutputStream(stdin).use {
            check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        ParcelFileDescriptor.AutoCloseInputStream(stdout).use { it.readBytes() }
        val bytes = shell("stat -c %s $output").toLongOrNull() ?: 0
        check(bytes > 0) { "Screenshot transfer failed: $name" }
    } finally {
        screenshot.recycle()
    }
}
