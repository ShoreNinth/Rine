package dev.shoreninth.rine.setting

import dev.shoreninth.rine.ui.Choice
import dev.shoreninth.rine.ui.ChoicePanel
import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dev.shoreninth.rine.R

/**
 * 设置模块的跳转与弹窗小工具。
 *
 * 弹窗全部复刻原版 com.cxincx.xxjz.widget.dialog.d 的用法：
 * [list] / [listRes] / [listArray] 对应 d.m / d.k / d.n（普通条目列表，点一条即回调，不是单选圆点）。
 *
 * 设置各页的目标页面分布在不同模块（备份、导入导出、类别管理等），[open] 按候选类名依次尝试，
 * 目标页启动异常时记录日志而不崩溃。
 */
object SettingNav {

    /** 依次尝试候选类名，成功打开返回 true。 */
    fun open(context: Context, vararg candidates: String): Boolean {
        for (name in candidates) {
            if (name.isEmpty()) continue
            try {
                val intent = Intent().setClassName(context.packageName, name)
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // 目标页面还没实现，继续尝试下一个候选
            } catch (e: Exception) {
                // 启动失败（导出/权限等），继续尝试下一个候选
            }
        }
        android.util.Log.w("SettingNav", "无法打开页面: ${candidates.joinToString()}")
        return false
    }

    /** 带 Intent 参数的跳转（候选类名同上）。 */
    fun openWith(context: Context, extras: android.os.Bundle?, vararg candidates: String): Boolean {
        for (name in candidates) {
            if (name.isEmpty()) continue
            try {
                val intent = Intent().setClassName(context.packageName, name)
                if (extras != null) intent.putExtras(extras)
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // 目标页面还没实现，继续尝试下一个候选
            } catch (e: Exception) {
                // 启动失败，继续尝试下一个候选
            }
        }
        android.util.Log.w("SettingNav", "无法打开页面: ${candidates.joinToString()}")
        return false
    }

    fun toast(context: Context?, message: CharSequence?) {
        if (context == null || message.isNullOrEmpty()) return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun toast(context: Context?, resId: Int) {
        if (context == null) return
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    // ---------------- 原版 dialog.d 的列表弹窗 ----------------

    /**
     * 普通条目列表（原版 d.m / d.l）：
     * [cancelable] 为 true 时追加「取消」按钮，其余情况点空白关闭。
     */
    fun list(
        context: Context,
        title: CharSequence?,
        items: Array<String>,
        cancelable: Boolean = false,
        onCancel: (() -> Unit)? = null,
        onPick: (Int) -> Unit
    ) {
        showItems(context, title, items, cancelable, onCancel, onPick)
    }

    /** 带标题 + 取消按钮（原版 d.m 传 true）。 */
    fun listRes(
        context: Context,
        titleRes: Int,
        items: Array<String>,
        cancelable: Boolean = true,
        onCancel: (() -> Unit)? = null,
        onPick: (Int) -> Unit
    ) {
        showItems(context, context.getString(titleRes), items, cancelable, onCancel, onPick)
    }

    /** 无标题列表（原版 d.k：直接 setItems(arrayRes)）。 */
    fun listArray(context: Context, arrayRes: Int, onPick: (Int) -> Unit) {
        listArray(context, null, arrayRes, onPick = onPick)
    }

    /** 带标题的数组列表。 */
    fun listArray(
        context: Context,
        title: CharSequence?,
        arrayRes: Int,
        cancelable: Boolean = false,
        onCancel: (() -> Unit)? = null,
        onPick: (Int) -> Unit
    ) {
        val items = context.resources.getStringArray(arrayRes)
        showItems(context, title, items, cancelable, onCancel, onPick)
    }

    /**
     * 贴在某个 View 上的弹出菜单（原版 dialog.d.q：PopupMenu + view/gravity，点一条即回调）。
     * 原版用于首页「最近明细条数」和偏好设置「按键大小」。
     */
    fun popup(
        view: android.view.View,
        items: Array<String>,
        gravity: Int = 0,
        onPick: (Int) -> Unit
    ) {
        try {
            val menu = androidx.appcompat.widget.PopupMenu(view.context, view, gravity)
            for (index in items.indices) {
                menu.menu.add(0, index + 1000, index, items[index])
            }
            menu.setOnMenuItemClickListener { item ->
                onPick(item.order)
                true
            }
            menu.show()
        } catch (e: Exception) {
            // 与原版一样静默忽略弹窗失败
        }
    }

    private fun showItems(
        context: Context,
        title: CharSequence?,
        items: Array<String>,
        cancelable: Boolean,
        onCancel: (() -> Unit)? = null,
        onPick: (Int) -> Unit
    ) {
        val cancel = onCancel.takeIf { cancelable }
        val choices = items.mapIndexed { index, name -> Choice(index.toLong(), name) }
        context.showLedgerPicker(onCancel = cancel) { close ->
            ChoicePanel(title?.toString() ?: "请选择", choices, emptyList(), close, onCancel = cancel,
                onPick = { ids, _ -> onPick(ids.single().toInt()) })
        }
    }

    fun multiChoice(
        context: Context,
        title: CharSequence?,
        items: Array<String>,
        checked: BooleanArray,
        onChanged: (Int, Boolean) -> Unit
    ) {
        val choices = items.mapIndexed { index, name -> Choice(index.toLong(), name) }
        val initial = checked.indices.filter { checked[it] }.map { it.toLong() }
        context.showLedgerPicker { close ->
            ChoicePanel(title?.toString() ?: "请选择", choices, initial, close, multi = true, onDraft = { ids ->
                for (index in checked.indices) {
                    val selected = index.toLong() in ids
                    if (selected != checked[index]) {
                        checked[index] = selected
                        onChanged(index, selected)
                    }
                }
            }) { _, _ -> }
        }
    }

    fun message(context: Context, title: CharSequence?, message: CharSequence?) {
        context.showLedgerMessage(title, message)
    }

    fun confirm(
        context: Context,
        title: CharSequence?,
        message: CharSequence?,
        positiveRes: Int = R.string.action_confirm,
        onConfirm: () -> Unit
    ) {
        context.showLedgerMessage(title, message, context.getText(positiveRes), onConfirm = onConfirm)
    }
}
