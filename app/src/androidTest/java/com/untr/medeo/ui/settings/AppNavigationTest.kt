package com.untr.medeo.ui.settings

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.untr.medeo.BuildConfig
import com.untr.medeo.MainActivity
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsTabOpensTheMenuDirectlyAndSubpagesReturnToIt() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("设置").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("我已了解并继续").fetchSemanticsNodes().firstOrNull()?.let {
            compose.onNodeWithText("我已了解并继续").performClick()
        }
        compose.onAllNodesWithText("我的").assertCountEquals(0)
        compose.onAllNodesWithText("规则").assertCountEquals(0)
        compose.onNodeWithContentDescription("设置").performClick()
        compose.onAllNodesWithText("设置").assertCountEquals(2)
        compose.onAllNodesWithContentDescription("返回").assertCountEquals(0)
        capture("01-settings")
        compose.onNodeWithText("规则管理").performScrollTo().performClick()
        compose.onNodeWithText("规则管理").assertIsDisplayed()
        capture("02-rules")
        compose.onNodeWithText("搜索规则名称或 ID").performTextInput("dbzy")
        compose.onNodeWithText("豆瓣资源").assertIsDisplayed()
        compose.onNodeWithText("规则仓库").performClick()
        compose.onNodeWithText("规则目录 URL").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("设置").assertCountEquals(0)
        capture("03-repository")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("dbzy").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("设置").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("返回").assertCountEquals(0)
        compose.onNodeWithText("观看记录").performScrollTo().performClick()
        compose.onNodeWithText("搜索观看记录中的片名").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("设置").assertIsDisplayed()
        compose.onNodeWithText("关于软件与更新").performScrollTo().performClick()
        compose.onNodeWithText("检查更新").assertIsDisplayed()
        compose.onNodeWithText("${BuildConfig.VERSION_NAME} · ${BuildConfig.VERSION_CODE}").assertIsDisplayed()
        compose.onNodeWithText("开源与反馈").assertIsDisplayed()
        capture("04-about")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(350)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "ui-test-screenshots")
        directory.mkdirs()
        File(directory, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }
}
