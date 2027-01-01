package dev.shoreninth.rine.main.entry

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.CategoryCircleIcon
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.manage.CategoryEditActivity
import dev.shoreninth.rine.manage.CategoryManageActivity

/** 确认悬浮窗没有 Activity 窗口令牌，直接挂载与记账页相同的分类面板。 */
internal class EntryCategoryPicker(
    context: Context,
    private val type: Int,
    private val categories: List<CategoryEntity>,
    subs: List<SubCategoryEntity>,
    private val categoryId: Long,
    private val subId: Long,
    private val onPick: (CategoryEntity, SubCategoryEntity?) -> Unit,
    private val managementBook: Long? = null,
    private val launchEditor: (Intent) -> Unit = context::startActivity,
    private val clearDefault: (() -> Unit)? = null,
    private val onClose: (() -> Unit)? = null,
    private val excluded: Boolean = false
) : LinearLayout(context) {
    private val groups = subs.groupBy { it.categoryId }
    private val primary = WidgetUtils.colorPrimary(context)
    private val normal = WidgetUtils.colorOnSurface(context)
    private val muted = WidgetUtils.colorOnSurfaceVariant(context)
    private val grouped = type == DetailEntity.TYPE_SPEEDING ||
        (type == DetailEntity.TYPE_INCOME && Settings.get(context).showIncomeBig)
    private var current = categories.find { it.id == categoryId } ?: categories.firstOrNull()
    private val left = LinearLayout(context).apply { orientation = VERTICAL }
    private val right = LinearLayout(context).apply { orientation = VERTICAL }
    private val rail = scroll(left)
    private val results = scroll(right)
    private var dialog: BottomSheetDialog? = null
    private val search = EditText(context)
    private val panelHeight = (resources.displayMetrics.heightPixels * .79f).toInt()

    init {
        orientation = VERTICAL
        isClickable = true
        isFocusableInTouchMode = true
        setBackgroundResource(R.drawable.bg_auto_confirm_panel)
        setPadding(dp(12), dp(6), dp(12), dp(12))
        val toolbar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        toolbar.addView(button(R.drawable.ic_ui_back, "返回", ::close))
        val title = when (type) {
            1 -> "收入分类"
            2 -> "转账分类"
            3 -> "借贷分类"
            else -> "支出分类"
        }
        toolbar.addView(label(title, normal, 19f), LayoutParams(0, WRAP_CONTENT, 1f))
        if (managementBook != null) {
            toolbar.addView(button(R.drawable.ic_ui_add, "新增类别", ::addCategory))
            toolbar.addView(button(R.drawable.ic_ui_tune, "管理分类") {
                close()
                launchEditor(CategoryManageActivity.create(context, type, managementBook))
            })
        }
        addView(toolbar, LayoutParams(MATCH_PARENT, dp(56)))
        search.apply {
            hint = "搜索分类"
            textSize = 15f
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(normal)
            setHintTextColor(muted)
            background = rounded(WidgetUtils.colorSurfaceContainer(context), 16)
            setPadding(dp(14), 0, dp(14), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(WidgetUtils.tintedDrawable(context, R.drawable.ic_ui_search, muted), null, null, null)
            compoundDrawablePadding = dp(8)
            doAfterTextChanged { renderResults() }
        }
        addView(search, LayoutParams(MATCH_PARENT, dp(44)).apply { bottomMargin = dp(10) })
        val body = LinearLayout(context)
        body.addView(rail, LayoutParams(dp(102), MATCH_PARENT))
        body.addView(results, LayoutParams(0, MATCH_PARENT, 1f))
        addView(body, LayoutParams(MATCH_PARENT, 0, 1f))
        if (clearDefault != null) {
            val clear = label("清除默认分类", primary, 15f).apply {
                gravity = Gravity.CENTER
                setOnClickListener {
                    close()
                    clearDefault.invoke()
                }
            }
            addView(clear, LayoutParams(MATCH_PARENT, dp(48)))
        }
        if (grouped) renderGroups()
        renderResults()
    }

    // 悬浮窗会随输入法缩小，固定高度的底部面板会把搜索框和首行结果挤出屏幕。
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(heightMeasureSpec)
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) panelHeight
            else minOf(panelHeight, available)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }

    fun show() {
        val sheet = BottomSheetDialog(context)
        dialog = sheet
        sheet.setContentView(this, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        sheet.behavior.skipCollapsed = true
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.show()
        requestFocus()
    }

    private fun close() {
        if (search.hasFocus()) context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        dialog?.dismiss()
        onClose?.invoke()
    }

    private fun renderGroups() {
        left.removeAllViews()
        categories.forEach { category ->
            val active = current?.id == category.id
            val view = label(category.name, if (active) primary else normal, 15f).apply {
                setPadding(dp(12), 0, dp(8), 0)
                isSelected = active
                if (active) background = rounded(WidgetUtils.colorSurfaceContainer(context), 15)
                setOnClickListener {
                    current = category
                    renderGroups()
                    renderResults()
                }
            }
            left.addView(view, LayoutParams(MATCH_PARENT, dp(50)))
            if (active) rail.post { reveal(rail, view) }
        }
        if (managementBook != null) left.addView(addRow("大类", ::addCategory))
    }

    private fun renderResults() {
        val query = search.text.toString().trim()
        rail.isVisible = grouped && query.isEmpty()
        right.removeAllViews()
        results.scrollTo(0, 0)
        for (category in categories) {
            if (rail.isVisible && category.id != current?.id) continue
            val children = groups[category.id].orEmpty()
            val matchesGroup = category.name.contains(query, ignoreCase = true)
            if (children.isEmpty() && matchesGroup && clearDefault == null) {
                addChoice(category, null)
            }
            for (sub in children) {
                if (matchesGroup || sub.name.contains(query, ignoreCase = true)) addChoice(category, sub)
            }
        }
        if (right.childCount == 0) {
            val empty = if (query.isEmpty()) "暂无可选分类" else "未找到匹配的分类"
            right.addView(label(empty, muted, 14f).apply { gravity = Gravity.CENTER }, LayoutParams(MATCH_PARENT, dp(72)))
        }
        if (managementBook != null && query.isEmpty()) {
            val parent = current
            if (grouped && parent != null) {
                right.addView(addRow(context.getString(R.string.detail_select_type_add_item)) {
                    close()
                    launchEditor(CategoryEditActivity.createSub(context, parent.id, type, managementBook))
                })
            } else right.addView(addRow(context.getString(R.string.detail_select_type_add_item2), ::addCategory))
        }
    }

    private fun addChoice(category: CategoryEntity, sub: SubCategoryEntity?) {
        val selected = category.id == categoryId && (sub?.id ?: 0L) == subId
        val name = sub?.name ?: category.name
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(10), 0)
            isSelected = selected
            setBackgroundResource(R.drawable.common_selectable_item_background)
            setOnClickListener {
                close()
                onPick(category, sub)
            }
        }
        val icon = ImageView(context)
        val key = if (sub != null) sub.icon else category.icon
        CategoryCircleIcon.apply(icon, key ?: name, type, DetailEntity.BX_NONE, excluded, sub?.tint ?: category.tint)
        row.addView(icon, LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(12) })
        row.addView(label(name, if (selected) primary else normal, 15f), LayoutParams(0, WRAP_CONTENT, 1f))
        if (selected) {
            row.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_ui_check)
                imageTintList = ColorStateList.valueOf(primary)
            }, LayoutParams(dp(20), dp(20)))
            if (search.text.isEmpty()) results.post { reveal(results, row) }
        }
        right.addView(row, LayoutParams(MATCH_PARENT, dp(54)))
    }

    private fun addCategory() {
        val book = managementBook ?: return
        close()
        launchEditor(CategoryEditActivity.createCategory(context, type, book))
    }

    private fun addRow(name: String, action: () -> Unit) = label(name, primary, 15f).apply {
        minimumHeight = dp(50)
        setPadding(dp(12), 0, 0, 0)
        setCompoundDrawablesRelativeWithIntrinsicBounds(WidgetUtils.tintedDrawable(context, R.drawable.ic_ui_add, primary), null, null, null)
        compoundDrawablePadding = dp(6)
        setOnClickListener { action() }
    }

    private fun scroll(content: View) = object : ScrollView(context) {
        init {
            isNestedScrollingEnabled = false
            isVerticalScrollBarEnabled = true
            addView(content, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        // BottomSheet 只能跟踪一个嵌套滚动目标。两列各自处理手势，标题栏仍可下拉关闭。
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                parent.requestDisallowInterceptTouchEvent(true)
            }
            return super.dispatchTouchEvent(event)
        }
    }

    private fun reveal(scroll: ScrollView, item: View) {
        if (item.parent != scroll.getChildAt(0) || scroll.height == 0) return
        if (item.bottom > scroll.scrollY + scroll.height) scroll.scrollTo(0, item.bottom - scroll.height)
        if (item.top < scroll.scrollY) scroll.scrollTo(0, item.top)
    }

    private fun label(name: String, color: Int, size: Float) = TextView(context).apply {
        text = name
        textSize = size
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(color)
    }

    private fun button(icon: Int, title: String, action: () -> Unit) = ImageView(context).apply {
        contentDescription = title
        layoutParams = LayoutParams(dp(46), dp(46))
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(normal)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = WidgetUtils.dp(context, value.toFloat())
}
