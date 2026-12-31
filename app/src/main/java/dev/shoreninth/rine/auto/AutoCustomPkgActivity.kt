package dev.shoreninth.rine.auto

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.AutoCustomPkgActivityBinding
import dev.shoreninth.rine.extra.HelpActivity

/**
 * 自定义包名（微信分身）（原版 setting/auto/AutoCustomPkgActivity，布局 auto_custom_pkg_activity.xml）。
 *
 * 输入每行一个包名，保存前用原版同款正则校验；结果通过 setResult 返回给 AutoConfigActivity。
 */
class AutoCustomPkgActivity : XxSettingActivity() {

    private lateinit var binding: AutoCustomPkgActivityBinding

    override fun initContentView() {
        binding = AutoCustomPkgActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        val titleRes = intent.getIntExtra(EXTRA_TITLE, R.string.auto_config_wx_pkg)
        setActionBarTitle(titleRes)
        val exist = intent.getStringArrayListExtra(EXTRA_LIST)
        if (!exist.isNullOrEmpty()) {
            binding.edt.setText(exist.joinToString("\n"))
        }
        binding.btnSave.setOnClickListener { save() }
        // 原版 f.java case 0：提示行进帮助页 auto/18.html
        binding.tvTip.setOnClickListener {
            HelpActivity.start(this, "file:///android_asset/support/auto/18.html")
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_save, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_save) {
            save()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun save() {
        val lines = binding.edt.text?.toString()?.trim().orEmpty().split("\n")
        val result = ArrayList<String>()
        for (raw in lines) {
            val name = raw.trim()
            if (name.isEmpty()) continue
            if (!isValidPackageName(name)) {
                AutoStarter.toast(this, getString(R.string.auto_config_pkg_error, name))
                return
            }
            result.add(name)
        }
        val data = Intent()
        data.putStringArrayListExtra(EXTRA_RESULT, result)
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    /** 原版 AutoCustomPkgActivity.isValidPackageName */
    private fun isValidPackageName(name: String): Boolean =
        PACKAGE_PATTERN.matches(name)

    companion object {
        const val EXTRA_TITLE = "init"
        const val EXTRA_LIST = "init2"
        const val EXTRA_RESULT = "result"

        private val PACKAGE_PATTERN = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*\$")

        fun create(context: Context, titleRes: Int, list: List<String>): Intent {
            val intent = Intent(context, AutoCustomPkgActivity::class.java)
            intent.putExtra(EXTRA_TITLE, titleRes)
            intent.putStringArrayListExtra(EXTRA_LIST, ArrayList(list))
            return intent
        }
    }
}
