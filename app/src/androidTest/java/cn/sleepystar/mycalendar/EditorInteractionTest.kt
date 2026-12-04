package cn.sleepystar.mycalendar

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun unsavedTitleRequiresDiscardAndCanContinueEditing() {
        compose.onNodeWithText("新增").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("标题").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("标题").performTextInput("交互测试：不要保存")
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        compose.onNodeWithText("继续编辑").performClick()
        compose.onNodeWithText("交互测试：不要保存").assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText("放弃修改").performClick()
        compose.onNodeWithText("今天").assertIsDisplayed()
    }
}
