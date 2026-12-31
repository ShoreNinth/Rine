package dev.shoreninth.rine.core

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity

/**
 * 桌面长按图标快捷方式（对齐原版 4.0.8 动态快捷方式）。
 *
 * 原版 `main/vm/MainViewModel.java:79-143 setupShortcuts` 在 `MainActivity.onCreate`（:226）
 * 通过 ShortcutManager.setDynamicShortcuts 设置三个动态快捷方式：
 * - `create`   记一笔 → DetailCreateActivity（ACTION_VIEW）
 * - `template` 模板   → DetailCreateActivity + INIT_TEMPLATE=true（ACTION_VIEW）
 * - `search`   搜索   → detail/search/SearchActivity（ACTION_VIEW）
 * 非华为设备（原版 `f1.b.p()` 为 false）intent 追加 FLAG_ACTIVITY_NEW_TASK。
 *
 * 另：设置页「添加桌面快捷方式」固定快捷方式（原版 `setting/c1.java` + `detail/widget/c.java`）：
 * id `xxjz_detail_create`、图标 `ic_detail_create_shortcut`、记一笔 ACTION_VIEW。
 */
object AppShortcuts {

    const val PINNED_ID = "xxjz_detail_create"
    const val EXTRA_INIT_TEMPLATE = "INIT_TEMPLATE"

    /** 原版 `f1.b.p()`：华为设备不加 NEW_TASK。 */
    private fun isHuawei(): Boolean = try {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        m.contains("huawei") || b.contains("huawei")
    } catch (e: Exception) {
        false
    }

    private fun detailCreateIntent(context: Context, template: Boolean = false): Intent {
        val intent = Intent(context, DetailCreateActivity::class.java).setAction(Intent.ACTION_VIEW)
        if (template) intent.putExtra(EXTRA_INIT_TEMPLATE, true)
        if (!isHuawei()) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent
    }

    /** 原版 `MainViewModel.setupShortcuts`；API >= 25 才生效（原版 `b.s(25)`）。 */
    fun setupDynamic(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        try {
            val list = listOf(
                ShortcutInfoCompat.Builder(context, "create")
                    .setShortLabel(context.getString(R.string.shortcut_create))
                    .setLongLabel(context.getString(R.string.shortcut_create))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_create))
                    .setIntent(detailCreateIntent(context, template = false))
                    .build(),
                ShortcutInfoCompat.Builder(context, "template")
                    .setShortLabel(context.getString(R.string.template_title))
                    .setLongLabel(context.getString(R.string.template_title))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_template))
                    .setIntent(detailCreateIntent(context, template = true))
                    .build(),
                ShortcutInfoCompat.Builder(context, "search")
                    .setShortLabel(context.getString(R.string.action_search))
                    .setLongLabel(context.getString(R.string.action_search))
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_search))
                    .setIntent(
                        Intent(context, SearchActivity::class.java).setAction(Intent.ACTION_VIEW).apply {
                            if (!isHuawei()) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    .build()
            )
            ShortcutManagerCompat.setDynamicShortcuts(context, list)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 原版升级路径（StartupActivity 版本迁移 case23 → `setting/recycle/j.java:710-722`）：
     * 已固定 `xxjz_detail_create` 快捷方式时用最新 intent/图标刷新一次。
     */
    fun refreshPinned(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return
            val pinned = ShortcutManagerCompat.getShortcuts(context, 4)
            if (pinned.any { it.id == PINNED_ID }) {
                ShortcutManagerCompat.updateShortcuts(context, listOf(pinnedDetailCreate(context)))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** 原版 `detail/widget/c.java`：设置页固定「记一笔」桌面快捷方式。 */
    fun pinnedDetailCreate(context: Context): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, PINNED_ID)
            .setShortLabel(context.getString(R.string.shortcut_create))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_detail_create_shortcut))
            .setIntent(detailCreateIntent(context))
            .build()
}
