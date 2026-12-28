package ru.momento.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.momento.app.data.LocalSpace
import ru.momento.app.ui.RoomCarousel
import ru.momento.app.ui.theme.MomentoTheme

@OptIn(ExperimentalTestApi::class)
class RoomCarouselTest {
    @get:Rule val composeRule = createComposeRule()

    private val rooms = (1..3).map {
        LocalSpace(id = "$it", name = "Комната $it", createdAtMillis = 0, syncState = "LOCAL")
    }

    @Test fun smallDragReturnsAndSwipeCentersNextRoom() {
        var opened: String? = null
        composeRule.setContent {
            MomentoTheme { RoomCarousel(rooms, null, onOpen = { opened = it }, reduceMotion = false) }
        }
        val pager = composeRule.onNodeWithTag("room-carousel")
        pager.performTouchInput {
            swipe(center, center - Offset(width * 0.1f, 0f), durationMillis = 600)
        }
        assertPage(1)
        // A quick flick that starts and ends inside the current card.
        pager.performTouchInput {
            swipe(center + Offset(width * 0.15f, 0f), center - Offset(width * 0.18f, 0f), durationMillis = 85)
        }
        assertPage(2)

        val pagerCenter = pager.fetchSemanticsNode().boundsInRoot.center.x
        val cardCenter = composeRule.onNodeWithTag("room-card-2", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.center.x
        assertEquals(pagerCenter, cardCenter, 1f)
        assertEquals(null, opened)
        composeRule.onNodeWithText("Комната 2").performClick()
        composeRule.runOnIdle { assertEquals("2", opened) }
    }

    @Test fun keyboardAndButtonsSelectRoomsWithMotionDisabled() {
        composeRule.setContent {
            MomentoTheme { RoomCarousel(rooms, null, onOpen = {}, reduceMotion = true) }
        }
        val pager = composeRule.onNodeWithTag("room-carousel")
        pager.performSemanticsAction(SemanticsActions.RequestFocus)
        pager.performKeyInput { pressKey(Key.DirectionLeft) }
        assertPage(1)
        pager.performKeyInput { pressKey(Key.DirectionRight) }
        assertPage(2)
        composeRule.onNodeWithText("Следующая").performClick()
        assertPage(3)
    }

    private fun assertPage(number: Int) {
        composeRule.onNodeWithTag("room-carousel").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$number из 3")
        )
    }
}
