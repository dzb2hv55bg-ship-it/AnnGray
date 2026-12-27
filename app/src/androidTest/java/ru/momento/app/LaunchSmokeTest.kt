package ru.momento.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun completesFirstRunAndShowsAppTitle() {
        composeRule.onNodeWithText("Подтверждение возраста").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performTextInput("01.01.1990")
        composeRule.onNodeWithText("Продолжить").performClick()
        composeRule.onNodeWithText("Согласие на обработку данных").assertIsDisplayed()
        composeRule.onNodeWithText("Согласен").performClick()
        composeRule.onNodeWithText("MOMENTO").assertIsDisplayed()
    }
}
