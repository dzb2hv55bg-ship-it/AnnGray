package ru.momento.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import ru.momento.app.ui.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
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
                val colors = androidx.compose.material3.MaterialTheme.colorScheme
                androidx.compose.runtime.SideEffect {
                    check(colors.background.blue > colors.background.red)
                    for ((ink, paper) in listOf(
                        colors.onBackground to colors.background, colors.onPrimary to colors.primary,
                        colors.onSurfaceVariant to colors.surfaceContainerLow,
                        colors.primary to colors.surfaceContainerLow,
                        colors.onPrimaryContainer to colors.primaryContainer
                    )) {
                        val a = ink.luminance()
                        val b = paper.luminance()
                        check((maxOf(a,b)+.05f)/(minOf(a,b)+.05f) >= 4.5f) { "Insufficient contrast: $ink on $paper" }
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    when (screen) {
                        "detail" -> RoomMomentsScreen(exampleRooms.first(), emptyList(), emptyList(),
                            {}, { _, _ -> }, {}, {}, {}, {})
                        "avatar" -> VideoAvatarSection(emptyList())
                        "rooms" -> LiveHomeScreen(exampleRooms, "trip", {}, {}, {}, {})
                        "empty" -> LiveHomeScreen(emptyList(), null, {}, {}, {}, {})
                        "create" -> CreateRoomScreen({ _, _, _, _, _ -> }, {})
                        "mine" -> MyRoomsScreen(exampleRooms, {}, {})
                        "search" -> RoomSearchScreen(exampleRooms, {})
                        "birthday" -> ProfileBirthDate("example")
                        "consent" -> ConsentScreen({}, {})
                        "archive" -> ArchiveScreen(PaddingValues(0.dp), emptyList(), null) {}
                        "capsules" -> CapsulesScreen("", MomentoApiClient(), true)
                        "tips" -> ShootingTipsScreen {}
                        "changes" -> ChangelogScreen {}
                        "plans" -> RuStoreSubscriptionScreen("", "isolated", MomentoApiClient()) {}
                        "grades" -> MomentoFilterChips(MomentoFilter.FILM) {}
                        else -> LifeCalendarScreen(emptyList(), api = MomentoApiClient())
                    }
                }
            }
        }
        val screens = mapOf(
            "detail" to "Выходные",
            "avatar" to "Живой видеоаватар",
            "rooms" to "Комнаты",
            "empty" to "Комнат пока нет",
            "create" to "Создать комнату",
            "mine" to "Мои комнаты",
            "search" to "Поиск",
            "birthday" to "Дата рождения",
            "consent" to "Согласие на обработку данных",
            "archive" to "Мой архив",
            "capsules" to "Капсулы времени",
            "tips" to "Советы по съёмке",
            "changes" to "Обновления",
            "plans" to "Подписки MOMENTO",
            "grades" to "Без фильтра",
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
                captureDesign("$route-${if (isDark) "dark" else "light"}.png", composeRule.onRoot().captureToImage().asAndroidBitmap())
            }
        }
    }
}

internal fun captureDesign(name: String, frame: Bitmap? = null) {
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
    val screenshot = frame ?: checkNotNull(instrumentation.uiAutomation.takeScreenshot())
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
