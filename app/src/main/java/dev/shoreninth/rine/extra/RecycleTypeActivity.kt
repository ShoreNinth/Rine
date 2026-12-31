package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.RecycleTypeActivityBinding
import dev.shoreninth.rine.detail.RecycleActivity

/**
 * 回收站（原版 setting/recycle/RecycleTypeActivity，布局 recycle_type_activity.xml）。
 *
 * 三类已删除数据入口 + 数量角标：已删除账本 / 已删除账户 / 已删除明细。
 * 「已删除明细」复用已经实现的 detail.RecycleActivity。
 */
class RecycleTypeActivity : XxSettingActivity() {

    private lateinit var binding: RecycleTypeActivityBinding

    override fun initContentView() {
        binding = RecycleTypeActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.menu_recycle)

        binding.layoutBook.setOnClickListener { RecycleForBookActivity.start(this) }
        binding.layoutAccount.setOnClickListener { RecycleForAccountActivity.start(this) }
        binding.layoutDetail.setOnClickListener { RecycleActivity.start(this) }

        refreshCounts()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) refreshCounts()
    }

    private fun refreshCounts() {
        val counts = ExtraRaw.deletedCounts(this)
        binding.tvCountAccount.text = counts[0].toString()
        binding.tvCountDetail.text = counts[1].toString()
        binding.tvCountBook.text = counts[2].toString()
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, RecycleTypeActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
