package dev.shoreninth.rine.extra

import android.app.Activity
import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.ui.LedgerTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * 余额提醒页面 Compose UI 与宿主 [AccountBalanceNotifyActivity] 功能一致性测试。
 *
 * 覆盖：
 * 1. `AccountBalanceNotifyContent` 开关切换、折叠显隐、状态保留、普通/信用文案、千分位与去零格式化、回调分发；
 * 2. `AccountBalanceNotifyActivity` Intent 构造、缺失账户保护、普通/信用账户默认加载、已有规则加载、保存与关闭删除持久化。
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h800dp-xxhdpi",
    application = Application::class
)
class AccountBalanceNotifyFunctionalTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var appContext: Application

    @Before
    fun setUp() {
        resetSingletons()
        appContext = ApplicationProvider.getApplicationContext()
        WidgetConfig.useSystemFont = false
    }

    @After
    fun tearDown() {
        resetSingletons()
    }

    // ---------------- Compose UI 交互与格式化测试 ----------------

    @Test
    fun switchToggle_revealsAndHidesSettings_andPreservesEditedState() {
        val toggledValues = mutableListOf<Boolean>()
        var state by mutableStateOf(
            AccountBalanceNotifyUiState(
                enabled = false,
                isCredit = false,
                isGreater = true,
                amount = 2345.67,
                accountName = "招商银行",
                amountCompact = false
            )
        )

        val controller = launchComposableHost {
            AccountBalanceNotifyContent(
                state = state,
                onEnabledChange = { checked ->
                    toggledValues.add(checked)
                    state = state.copy(enabled = checked)
                },
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }

        try {
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                .assertIsDisplayed()
                .assertIsOff()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertDoesNotExist()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.PREVIEW_CARD)
                .assertDoesNotExist()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.TYPE_ROW)
                .assertDoesNotExist()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.AMOUNT_ROW)
                .assertDoesNotExist()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON)
                .assertIsDisplayed()
                .assertIsEnabled()

            // off -> on：显示设置容器并保留原已编辑方向与金额
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            assertEquals(listOf(true), toggledValues)
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOn()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.PREVIEW_CARD)
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("当招商银行的余额高于2345.67时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.TYPE_ROW).assertIsDisplayed()
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_greater))
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.AMOUNT_ROW).assertIsDisplayed()
            composeTestRule.onNodeWithText("2345.67").assertIsDisplayed()

            // on -> off：隐藏设置容器
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            assertEquals(listOf(true, false), toggledValues)
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOff()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertDoesNotExist()

            // 再次开启：确认已编辑状态仍完整保留
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            assertEquals(listOf(true, false, true), toggledValues)
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOn()
            composeTestRule.onNodeWithText("当招商银行的余额高于2345.67时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("2345.67").assertIsDisplayed()
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun normalVsCreditAccount_displaysExpectedSubtitleAndPreview() {
        var state by mutableStateOf(
            AccountBalanceNotifyUiState(
                enabled = true,
                isCredit = false,
                isGreater = false,
                amount = 1000.0,
                accountName = "招商银行",
                amountCompact = false
            )
        )

        val controller = launchComposableHost {
            AccountBalanceNotifyContent(
                state = state,
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }

        try {
            // 普通账户文案与预览
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_open_sub))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_open_sub_credit))
                .assertDoesNotExist()
            composeTestRule.onNodeWithText("当招商银行的余额低于1000.00时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_less))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("1000").assertIsDisplayed()

            // 切换为信用账户文案与预览
            state = state.copy(
                isCredit = true,
                isGreater = true,
                amount = 5000.5,
                accountName = "招商信用卡"
            )
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_open_sub_credit))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_open_sub))
                .assertDoesNotExist()
            composeTestRule.onNodeWithText("当招商信用卡的欠款高于5000.50时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(appContext.getString(R.string.account_balance_greater))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("5000.5").assertIsDisplayed()
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun amountFormatting_respectsAmountCompactAndTrimRules() {
        var state by mutableStateOf(
            AccountBalanceNotifyUiState(
                enabled = true,
                isCredit = false,
                isGreater = true,
                amount = 12345.6,
                accountName = "工商银行",
                amountCompact = false
            )
        )

        val controller = launchComposableHost {
            AccountBalanceNotifyContent(
                state = state,
                onEnabledChange = {},
                onChooseType = {},
                onInputAmount = {},
                onSave = {}
            )
        }

        try {
            // amountCompact = false：不加千分位，金额行使用 AmountUtils.trim 去尾零
            composeTestRule.onNodeWithText("当工商银行的余额高于12345.60时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("12345.6").assertIsDisplayed()

            // amountCompact = true：预览启用千分位，金额行仍保留 AmountUtils.trim 格式
            state = state.copy(amountCompact = true)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("当工商银行的余额高于12,345.60时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("12345.6").assertIsDisplayed()

            // 超过百万时按「万」缩写，金额行展示完整整数
            state = state.copy(amount = 1500000.0)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText("当工商银行的余额高于150.00万时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("1500000").assertIsDisplayed()
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun actionRowsAndSaveButton_invokeCorrespondingCallbacks() {
        var chooseTypeCount = 0
        var inputAmountCount = 0
        var saveCount = 0

        val controller = launchComposableHost {
            AccountBalanceNotifyContent(
                state = AccountBalanceNotifyUiState(
                    enabled = true,
                    isCredit = false,
                    isGreater = false,
                    amount = 888.0,
                    accountName = "现金"
                ),
                onEnabledChange = {},
                onChooseType = { chooseTypeCount++ },
                onInputAmount = { inputAmountCount++ },
                onSave = { saveCount++ }
            )
        }

        try {
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.TYPE_ROW).performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, chooseTypeCount)
            assertEquals(0, inputAmountCount)
            assertEquals(0, saveCount)

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.AMOUNT_ROW).performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, chooseTypeCount)
            assertEquals(1, inputAmountCount)
            assertEquals(0, saveCount)

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON).performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, chooseTypeCount)
            assertEquals(1, inputAmountCount)
            assertEquals(1, saveCount)
        } finally {
            controller.destroy()
        }
    }

    // ---------------- 宿主 Activity 集成与持久化测试 ----------------

    @Test
    fun createIntent_setsExpectedComponentAndAccountIdExtra() {
        val intent = AccountBalanceNotifyActivity.create(appContext, 42L)

        assertEquals(AccountBalanceNotifyActivity::class.java.name, intent.component?.className)
        assertEquals(42L, intent.getLongExtra("init", -1L))
    }

    @Test
    fun hostActivity_missingAccount_finishesGracefully() {
        val defaultExtraController = Robolectric.buildActivity(AccountBalanceNotifyActivity::class.java).setup()
        try {
            waitUntil { defaultExtraController.get().isFinishing }
            assertTrue(defaultExtraController.get().isFinishing)
        } finally {
            defaultExtraController.destroy()
        }

        val nonExistentIntent = AccountBalanceNotifyActivity.create(appContext, 9999L)
        val missingController = Robolectric.buildActivity(
            AccountBalanceNotifyActivity::class.java,
            nonExistentIntent
        ).setup()
        try {
            waitUntil { missingController.get().isFinishing }
            assertTrue(missingController.get().isFinishing)
        } finally {
            missingController.destroy()
        }
    }

    @Test
    fun hostActivity_normalAccountWithoutSavedRule_loadsDefaultsAndPersistsOnSave() {
        val db = AppDatabase.get(appContext)
        val accountId = runBlocking {
            db.accountDao().insert(
                AccountEntity(name = "招商银行", type = AccountEntity.TYPE_DEBIT)
            )
        }

        val controller = Robolectric.buildActivity(
            AccountBalanceNotifyActivity::class.java,
            AccountBalanceNotifyActivity.create(appContext, accountId)
        ).setup()
        val activity = controller.get()

        try {
            waitForComposeTreeSettled()

            assertEquals(
                activity.getString(R.string.account_balance_notify_title),
                activity.toolbar.title.toString()
            )
            assertFalse(activity.isFinishing)

            // 确认 ComposeView 已挂载并可见（主动验证 Compose 路径已执行）
            val composeView = activity.scrollView.getChildAt(0) as? ComposeView
            assertNotNull("Expected ComposeView inside scrollView", composeView)
            assertEquals(View.VISIBLE, composeView?.visibility)

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                .assertIsDisplayed()
                .assertIsOff()
            composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_open_sub))
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertDoesNotExist()

            // 开启提醒后：普通账户默认 isGreater = false（低于）、amount = 0.0
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOn()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_less))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("0").assertIsDisplayed()
            composeTestRule.onNodeWithText("当招商银行的余额低于0.00时将发出通知提醒")
                .assertIsDisplayed()

            // 点击保存：写入 ExtraBalanceNotifyStore，设置 RESULT_OK 并关闭页面
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON).performClick()
            waitUntil { activity.isFinishing }

            assertTrue(activity.isFinishing)
            assertEquals(Activity.RESULT_OK, Shadows.shadowOf(activity).resultCode)

            val persisted = runBlocking { ExtraBalanceNotifyStore.load(db, accountId) }
            assertEquals(ExtraBalanceNotify(isGreater = false, amount = 0.0), persisted)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun hostActivity_creditAccountWithoutSavedRule_defaultsToCreditCopyAndGreater() {
        assertTrue(AccountTypes.isCredit(AccountEntity.TYPE_CREDIT))
        val db = AppDatabase.get(appContext)
        val accountId = runBlocking {
            db.accountDao().insert(
                AccountEntity(name = "招商信用卡", type = AccountEntity.TYPE_CREDIT)
            )
        }

        val controller = Robolectric.buildActivity(
            AccountBalanceNotifyActivity::class.java,
            AccountBalanceNotifyActivity.create(appContext, accountId)
        ).setup()
        val activity = controller.get()

        try {
            val creditSubTitle = activity.getString(R.string.account_balance_open_sub_credit)
            waitUntil {
                runCatching {
                    composeTestRule.onNodeWithText(creditSubTitle).assertIsDisplayed()
                }.isSuccess
            }

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW)
                .assertIsDisplayed()
                .assertIsOff()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertDoesNotExist()

            // 开启提醒后：信用账户默认 isGreater = true（高于）并显示「欠款」预览
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOn()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_greater))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("当招商信用卡的欠款高于0.00时将发出通知提醒")
                .assertIsDisplayed()

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON).performClick()
            waitUntil { activity.isFinishing }

            assertTrue(activity.isFinishing)
            assertEquals(Activity.RESULT_OK, Shadows.shadowOf(activity).resultCode)

            val persisted = runBlocking { ExtraBalanceNotifyStore.load(db, accountId) }
            assertEquals(ExtraBalanceNotify(isGreater = true, amount = 0.0), persisted)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun hostActivity_existingSavedRule_loadsPopulatedValuesAndDeletesWhenDisabled() {
        val db = AppDatabase.get(appContext)
        val accountId = runBlocking {
            val id = db.accountDao().insert(
                AccountEntity(name = "建设银行", type = AccountEntity.TYPE_DEBIT)
            )
            ExtraBalanceNotifyStore.save(
                db,
                id,
                ExtraBalanceNotify(isGreater = true, amount = 2500.5)
            )
            id
        }

        val controller = Robolectric.buildActivity(
            AccountBalanceNotifyActivity::class.java,
            AccountBalanceNotifyActivity.create(appContext, accountId)
        ).setup()
        val activity = controller.get()

        try {
            waitUntil {
                runCatching {
                    composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                        .assertIsDisplayed()
                }.isSuccess
            }

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOn()
            composeTestRule.onNodeWithText("当建设银行的余额高于2500.50时将发出通知提醒")
                .assertIsDisplayed()
            composeTestRule.onNodeWithText(activity.getString(R.string.account_balance_greater))
                .assertIsDisplayed()
            composeTestRule.onNodeWithText("2500.5").assertIsDisplayed()

            // 关闭提醒并保存：删除已存规则，设置 RESULT_OK 并退出
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SWITCH_ROW).assertIsOff()
            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SETTINGS_CONTAINER)
                .assertDoesNotExist()

            composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.SAVE_BUTTON).performClick()
            waitUntil { activity.isFinishing }

            assertTrue(activity.isFinishing)
            assertEquals(Activity.RESULT_OK, Shadows.shadowOf(activity).resultCode)

            val afterDelete = runBlocking { ExtraBalanceNotifyStore.load(db, accountId) }
            assertNull(afterDelete)
        } finally {
            controller.destroy()
        }
    }

    // ---------------- 辅助工具 ----------------

    private fun launchComposableHost(
        content: @androidx.compose.runtime.Composable () -> Unit
    ): org.robolectric.android.controller.ActivityController<ComponentActivity> {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().setContent {
            LedgerTheme {
                content()
            }
        }
        composeTestRule.waitForIdle()
        return controller
    }

    private fun waitForComposeTreeSettled() {
        waitUntil {
            runCatching {
                composeTestRule.onNodeWithTag(AccountBalanceNotifyTestTags.ROOT).assertIsDisplayed()
            }.isSuccess
        }
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(10)
        }
        ShadowLooper.idleMainLooper()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", condition())
    }

    private fun resetSingletons() {
        runCatching {
            val dbField = AppDatabase::class.java.getDeclaredField("instance")
            dbField.isAccessible = true
            (dbField.get(null) as? AppDatabase)?.close()
            dbField.set(null, null)
        }
        runCatching {
            val settingsField = Settings::class.java.getDeclaredField("instance")
            settingsField.isAccessible = true
            settingsField.set(null, null)
        }
    }
}
