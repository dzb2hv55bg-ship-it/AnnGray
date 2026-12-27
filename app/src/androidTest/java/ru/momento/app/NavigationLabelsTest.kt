package ru.momento.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.momento.app.ui.MomentoNavigationBar
import ru.momento.app.ui.theme.MomentoTheme

class NavigationLabelsTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun roomLabelFitsCompactNavigationAtLargerFontScale() {
        composeRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                MomentoTheme {
                    Box(Modifier.width(320.dp)) {
                        MomentoNavigationBar(selectedIndex = 0, onSelect = {})
                    }
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Мои комнаты", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.isNotEmpty())
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun tabsRespondToSwipeKeyboardAndTapWithoutWrapping() {
        val selected = androidx.compose.runtime.mutableStateOf(0)
        composeRule.setContent {
            MomentoTheme { MomentoNavigationBar(selected.value) { selected.value = it } }
        }
        val bar = composeRule.onNodeWithTag("main-tabs")
        bar.performTouchInput { swipeRight() }
        composeRule.runOnIdle { org.junit.Assert.assertEquals(0, selected.value) }
        bar.performTouchInput { swipeLeft() }
        composeRule.runOnIdle { org.junit.Assert.assertEquals(1, selected.value) }
        val create = composeRule.onNodeWithText("Создать")
        create.performSemanticsAction(SemanticsActions.RequestFocus)
        create.performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { org.junit.Assert.assertEquals(2, selected.value) }
        composeRule.onNodeWithText("Профиль").performClick()
        bar.performTouchInput { swipeLeft() }
        composeRule.runOnIdle { org.junit.Assert.assertEquals(4, selected.value) }
    }
}
