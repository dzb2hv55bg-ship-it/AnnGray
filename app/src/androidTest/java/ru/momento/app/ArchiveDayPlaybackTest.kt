package ru.momento.app

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import ru.momento.app.data.LocalMoment
import ru.momento.app.ui.ArchiveScreen
import ru.momento.app.ui.theme.MomentoTheme

class ArchiveDayPlaybackTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun watchDayStartsFromOldestMomentAndAdvances() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val timestamp = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val files = List(2) { File(instrument.targetContext.cacheDir, "${UUID.randomUUID()}.mp4") }
        try {
            for (file in files) {
                instrument.context.assets.open("archive-test.mp4").use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
            }
            val moments = files.mapIndexed { index, file ->
                LocalMoment("$index", file.absolutePath, timestamp + index * 3_000,
                    2_000, file.length(), "LOCAL_ONLY", null, null)
            }
            composeRule.setContent {
                MomentoTheme { ArchiveScreen(PaddingValues(0.dp), moments.asReversed(), null) {} }
            }

            composeRule.onNodeWithText("Смотреть день").performClick()
            composeRule.onNodeWithText("1/2", substring = true).assertIsDisplayed()
            composeRule.waitUntil(timeoutMillis = 15_000) {
                composeRule.onAllNodesWithText("2/2", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("2/2", substring = true).assertIsDisplayed()
            composeRule.onNodeWithText("Закрыть").performClick()
            composeRule.onNodeWithText("Смотреть день").assertIsDisplayed()
        } finally {
            files.forEach { it.delete() }
        }
    }
}
