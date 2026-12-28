package ru.momento.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import ru.momento.app.data.LocalSpace
import ru.momento.app.ui.MomentoExchangeCard
import ru.momento.app.ui.RoomMomentsScreen
import ru.momento.app.ui.theme.MomentoTheme

class RoomWorkflowTest {
    @get:Rule val ui = createComposeRule()

    @Test fun exchangeCreatesDraftOnlyWhenValid() {
        val drafts = mutableListOf<String>()
        ui.setContent {
            MomentoTheme {
                MomentoExchangeCard(onAnswer = { _, answer -> drafts += answer })
            }
        }
        ui.onNodeWithText("В черновик чата").assertIsNotEnabled()
        ui.onNode(hasSetTextAction()).performTextInput("test")
        ui.onNodeWithText("В черновик чата").performClick()
        ui.onNodeWithText("В черновик чата").assertIsNotEnabled()
        ui.runOnIdle { check(drafts == listOf("test")) }
    }

    @Test fun roomToolsReachableBelowEmptyTimeline() {
        ui.setContent {
            MomentoTheme {
                Box(Modifier.size(320.dp, 440.dp)) {
                    RoomMomentsScreen(LocalSpace("room", "Семья", 0L, "LOCAL", ""),
                        emptyList(), emptyList(), {}, { _, _ -> }, {}, {}, {}, {})
                }
            }
        }
        val list = ui.onAllNodes(hasScrollToIndexAction(), useUnmergedTree = true).onFirst()
        list.performScrollToNode(hasText("Назад к комнатам"))
        ui.onNodeWithText("Назад к комнатам").assertIsDisplayed()
    }
}
