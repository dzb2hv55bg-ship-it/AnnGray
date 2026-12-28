package ru.momento.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.momento.app.data.LocalSpace
import ru.momento.app.ui.LiveHomeScreen
import ru.momento.app.ui.theme.MomentoTheme

class RoomsHomeTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun primaryAndSecondaryActionsFitOnCompactScreen() {
        val actions = mutableListOf<String>()
        val room = LocalSpace("room", "Поездка", 0L, "LOCAL")
        composeRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                MomentoTheme {
                    Box(Modifier.width(320.dp)) {
                        LiveHomeScreen(
                            rooms = listOf(room),
                            activeRoomId = room.id,
                            onRecord = { actions += "record" },
                            onCreate = { actions += "create" },
                            onMine = { actions += "mine" },
                            onOpen = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Запись в комнату «Поездка»").assertIsDisplayed()
        for (label in listOf("Записать момент", "Создать комнату", "Мои комнаты")) {
            composeRule.onNodeWithText(label).assertIsDisplayed().performClick()
        }
        composeRule.runOnIdle { assertEquals(listOf("record", "create", "mine"), actions) }
    }
}
