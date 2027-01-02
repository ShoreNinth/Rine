package dev.shoreninth.rine.extra

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.ui.ledgerContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/**
 * 余额提醒页面 Compose 迁移版截图测试。
 *
 * 覆盖 3 个核心视觉状态：
 * 1. 关闭态（`disabledState_compose`）
 * 2. 普通账户开启态（`enabledNormalAccountState_compose`）
 * 3. 信用账户开启态（`enabledCreditAccountState_compose`）
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h800dp-xxhdpi",
    application = Application::class
)
class AccountBalanceNotifyScreenshotTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    companion object {
        @JvmStatic
        @BeforeClass
        fun clearScreenshotOutputDir() {
            ShadowLog.stream = System.out
            val localDir = File("build/outputs/screenshots/${AccountBalanceNotifyScreenshotTest::class.java.simpleName}")
            if (localDir.exists()) {
                localDir.deleteRecursively()
            }
        }
    }

    @Test
    fun disabledState_compose() {
        renderComposeLayout(
            fileName = "disabledState_01_initial",
            state = AccountBalanceNotifyUiState(
                enabled = false,
                isCredit = false,
                isGreater = false,
                amount = 0.0,
                accountName = "",
                amountCompact = false,
                useSystemFont = false
            ),
            verify = { activity ->
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                    .assertIsDisplayed()
                    .assertIsOff()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_open))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_open_sub))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                    .assertDoesNotExist()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON)
                    .assertIsDisplayed()
                    .assertIsEnabled()
                composeTestRule.onNodeWithText(activity.getString(R.string.action_save))
                    .assertIsDisplayed()
            }
        )
    }

    @Test
    fun enabledNormalAccountState_compose() {
        renderComposeLayout(
            fileName = "enabledNormalAccountState_01_populated",
            state = AccountBalanceNotifyUiState(
                enabled = true,
                isCredit = false,
                isGreater = false,
                amount = 1000.0,
                accountName = "招商银行",
                amountCompact = false,
                useSystemFont = false
            ),
            verify = { activity ->
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                    .assertIsDisplayed()
                    .assertIsOn()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_open_sub))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.PREVIEW_CARD)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText("当招商银行的余额低于1000.00时将发出通知提醒")
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.TYPE_ROW)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_less))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.AMOUNT_ROW)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText("1000")
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON)
                    .assertIsDisplayed()
                    .assertIsEnabled()
            }
        )
    }

    @Test
    fun enabledCreditAccountState_compose() {
        renderComposeLayout(
            fileName = "enabledCreditAccountState_01_populated",
            state = AccountBalanceNotifyUiState(
                enabled = true,
                isCredit = true,
                isGreater = true,
                amount = 5000.0,
                accountName = "招商信用卡",
                amountCompact = false,
                useSystemFont = false
            ),
            verify = { activity ->
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                    .assertIsDisplayed()
                    .assertIsOn()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_open_sub_credit))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.PREVIEW_CARD)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText("当招商信用卡的欠款高于5000.00时将发出通知提醒")
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.TYPE_ROW)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_greater))
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.AMOUNT_ROW)
                    .assertIsDisplayed()
                composeTestRule.onNodeWithText("5000")
                    .assertIsDisplayed()
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON)
                    .assertIsDisplayed()
                    .assertIsEnabled()
            }
        )
    }

    private fun renderComposeLayout(
        fileName: String,
        state: AccountBalanceNotifyUiState,
        verify: (AppCompatActivity) -> Unit
    ) {
        WidgetConfig.useSystemFont = state.useSystemFont
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        controller.get().setTheme(R.style.Theme_OenTap)
        val activity = controller.setup().get()

        val composeView = ComposeView(activity).apply {
            ledgerContent {
                AccountBalanceNotifyContent(
                    state = state,
                    onEnabledChange = {},
                    onChooseType = {},
                    onInputAmount = {},
                    onSave = {}
                )
            }
        }
        activity.setContentView(composeView)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
        ShadowLooper.idleMainLooper()

        assertTrue("Expected ComposeView attached to window", composeView.isAttachedToWindow)
        assertEquals("Expected ComposeView visible", View.VISIBLE, composeView.visibility)
        verify(activity)

        val root = activity.window.decorView.rootView
        assertTrue("Expected laid-out root view width > 0", root.width > 0)
        assertTrue("Expected laid-out root view height > 0", root.height > 0)

        val bgColor = MaterialColors.getColor(activity, android.R.attr.colorBackground, Color.WHITE)
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)
        root.draw(canvas)

        saveScreenshot(bitmap, fileName)
        controller.pause().stop().destroy()
    }

    private fun saveScreenshot(bitmap: Bitmap, fileName: String) {
        val localDir = File("build/outputs/screenshots/${this::class.java.simpleName}/compose")
        if (!localDir.exists()) {
            localDir.mkdirs()
        }
        val file = File(localDir, "$fileName.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("SCREENSHOT_DIR: ${localDir.absolutePath}")
        println("SCREENSHOT_SAVED: ${file.absolutePath} (${bitmap.width}x${bitmap.height}, ${file.length()} bytes)")
    }
}
