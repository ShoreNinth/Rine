package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.DetailTypeEditActivityBinding
import dev.shoreninth.rine.misc.PhotoPickHelper
import kotlinx.coroutines.launch

/**
 * 账户图标选择（原版 AccountIconActivity + detail_type_edit_activity.xml +
 * account_icon_list_item.xml + detail_icon_list_group_item.xml）。
 *
 * 5 列网格，分组标题占满一行（通用 / 互联网 / 银行）；点图标回传 `result` = 图标名称，
 * 右下角「自定义图标」按钮从相册选择（回传图片文件名，原版 account.icon 支持 .jpg/.png）。
 */
class AccountIconActivity : XxActivity() {

    private lateinit var binding: DetailTypeEditActivityBinding
    private lateinit var adapter: ExtraIconAdapter
    private lateinit var photoPicker: PhotoPickHelper
    private var loadAllCustom = false
    private var customIcons: List<String> = emptyList()

    override fun initContentView() {
        binding = DetailTypeEditActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.account_icon)
        // 原版 AccountIconActivity.initView 只隐藏名称输入；rv_list 位于 layout_bg 卡片内，不能隐藏卡片
        binding.layoutName.visibility = View.GONE
        binding.tvIconOnlyTip.visibility = View.GONE
        binding.tvType.visibility = View.GONE

        photoPicker = PhotoPickHelper.create(this, square = true, onPicked = { path ->
            dev.shoreninth.rine.core.util.AccountIconBinder.importFromPath(this, path)?.let { deliver(it) }
        })

        val manager = GridLayoutManager(this, SPAN_COUNT)
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (adapter.isTitle(position)) SPAN_COUNT else 1
        }
        binding.rvList.layoutManager = manager
        rebuildAdapter()
        binding.fab.setOnClickListener { photoPicker.pickFromGallery() }
        loadCustomIcons()
    }

    /** 原版 AccountIconViewModel.getCustomFileNames：当前未删除账户用过的自定义图标（去重、文件仍存在）。 */
    private fun loadCustomIcons() {
        lifecycleScope.launch {
            val accounts = try {
                AppDatabase.get(this@AccountIconActivity).accountDao().all()
            } catch (_: Throwable) {
                emptyList()
            }
            customIcons = accounts.asSequence()
                .mapNotNull { it.icon }
                .filter { AccountIconBinder.resolveImageFile(this@AccountIconActivity, it) != null }
                .distinct()
                .toList()
            rebuildAdapter()
        }
    }

    private fun rebuildAdapter() {
        adapter = ExtraIconAdapter(
            ExtraAccountIcons.groupsWithCustom(customIcons, loadAllCustom)
        ) { icon ->
            if (icon.key == ExtraAccountIcons.BUTTON_MORE) {
                loadAllCustom = true
                rebuildAdapter()
            } else {
                deliver(icon.key)
            }
        }
        binding.rvList.adapter = adapter
    }

    private fun deliver(key: String) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESULT, key))
        finish()
    }

    companion object {
        private const val SPAN_COUNT = 5

        /** 回传键（原版 AccountEditActivity.onActivityResult 读 "result"）。 */
        const val EXTRA_RESULT = "result"

        fun createIntent(context: Context): Intent =
            Intent(context, AccountIconActivity::class.java)

        fun start(context: Context) {
            context.startActivity(createIntent(context))
        }
    }
}
