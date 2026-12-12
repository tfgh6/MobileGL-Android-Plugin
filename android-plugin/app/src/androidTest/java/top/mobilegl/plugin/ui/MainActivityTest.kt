// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun configPageShowsFirstSectionAndReturnsToSettings() {
        composeRule.onNode(hasText("设置") and hasClickAction()).performClick()
        composeRule.onNodeWithText("全部配置").performScrollTo().performClick()

        composeRule.onNodeWithText("启动配置").assertIsDisplayed()
        composeRule.onNodeWithText("文件").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("全部配置").assertIsDisplayed()
    }

    @Test
    fun externalLibraryRoundTripKeepsComponentVisible() {
        composeRule.onNode(hasText("设置") and hasClickAction()).performClick()
        composeRule.onNodeWithText("外部库").performScrollTo().performClick()

        composeRule.onNodeWithText("外部 .so 库").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("外部库").assertIsDisplayed()
    }

    @Test
    fun navigationBarSwitchesBetweenMainPages() {
        composeRule.onNode(hasText("设置") and hasClickAction()).performClick()
        composeRule.onNodeWithText("渲染后端").assertIsDisplayed()

        composeRule.onNode(hasText("信息") and hasClickAction()).performClick()
        composeRule.onNodeWithText("GitHub 仓库").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeShowsMinecraftCompatibilityForSfpewState() {
        composeRule.onNode(hasText("适合 1.17", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("需要运行 1.16.5 及以下版本", substring = true))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun deviceSectionOpensDetailSubpageAndReturns() {
        composeRule.onNodeWithTag("device_capabilities_card").performScrollTo().performClick()
        composeRule.onNodeWithText("图形能力").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("设备能力").assertIsDisplayed()
    }

    @Test
    fun unsavedRuntimeConfigPromptsBeforeExit() {
        composeRule.onNode(hasText("设置") and hasClickAction()).performClick()
        composeRule.onNodeWithText("全部配置").performScrollTo().performClick()
        composeRule.onAllNodes(hasText("ForceOn") and hasClickAction())
            .onFirst()
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithText("保存配置修改？").assertIsDisplayed()
        composeRule.onNodeWithText("不保存退出").performClick()
        composeRule.onNodeWithText("全部配置").assertIsDisplayed()
    }
}
