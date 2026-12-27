package com.huanchengfly.tieba.post

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ConfirmDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeUiSmokeInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun titleCentredToolbar_rendersTitleAndDispatchesBackNavigationClick() {
        var backClicks = 0
        composeRule.setContent {
            MaterialTheme {
                TitleCentredToolbar(
                    title = { Text(text = "TiebaLimp Smoke") },
                    insets = false,
                    navigationIcon = {
                        BackNavigationIcon(onBackPressed = { backClicks++ })
                    }
                )
            }
        }

        composeRule.onNodeWithText("TiebaLimp Smoke").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun confirmDialog_displaysContentAndTriggersConfirmCallback() {
        val dialogState = DialogState().apply { show() }
        var confirmClicks = 0
        composeRule.setContent {
            MaterialTheme {
                ConfirmDialog(
                    dialogState = dialogState,
                    onConfirm = { confirmClicks++ },
                    confirmText = "Confirm Action",
                    cancelText = "Cancel Action",
                    title = { Text(text = "Smoke Dialog Title") },
                    content = { Text(text = "Smoke Dialog Body") },
                )
            }
        }

        composeRule.onNodeWithText("Smoke Dialog Title").assertIsDisplayed()
        composeRule.onNodeWithText("Smoke Dialog Body").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm Action").performClick()

        composeRule.waitForIdle()
        assertEquals(1, confirmClicks)
        assertFalse(dialogState.show)
    }
}
