package dev.shoreninth.rine.transfer.webdav

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.databinding.BackupWebLoginActivityBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 配置云盘（原版 `setting/backup/WebDavSettingActivity`，布局 backup_web_login_activity.xml）。
 *
 * 行项目与原版一致：服务器地址 / 账号 / 密码（TextInputLayout）+「如何生成应用密码？」+
 * 「注册坚果云」+「保存配置」+ 底部 WebDAV 温馨提示；坚果云场景（intent "init"=true）下
 * 标题改为「配置坚果云」、密码框提示改为「应用密码（非登录密码）」，并显示注册/帮助入口。
 */
class WebDavSettingActivity : XxSettingActivity() {

    private lateinit var binding: BackupWebLoginActivityBinding
    private var busy: Boolean = false
    private var jgy: Boolean = false

    override fun initContentView() {
        binding = BackupWebLoginActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        jgy = intent?.getBooleanExtra(EXTRA_JGY, false) ?: false
        val config = WebDavConfig.load(this)

        binding.tvUrl.setText(config.url)
        binding.tvPath.setText(config.path)
        binding.tvUsername.setText(config.username)
        binding.tvPassword.setText(config.password)
        binding.tvUsername.requestFocus()
        binding.btnSave.setOnClickListener { save() }

        if (!jgy) {
            toolbar.title = getString(R.string.backup_web_login_label)
            binding.tvWebdavTip.visibility = View.VISIBLE
            binding.btnRegisterJgy.visibility = View.GONE
            binding.tvTipJgy.visibility = View.GONE
            binding.tlPassword.setHint(R.string.backup_web_password_hint2)
            return
        }
        toolbar.title = getString(R.string.backup_login_btn_jgy)
        binding.tvWebdavTip.visibility = View.GONE
        binding.btnRegisterJgy.visibility = View.VISIBLE
        binding.btnRegisterJgy.setOnClickListener { openUrl(JGY_REGISTER_URL) }
        binding.tvTipJgy.visibility = View.VISIBLE
        binding.tvTipJgy.setOnClickListener { openUrl(JGY_HELP_URL) }
        binding.tlPassword.setHint(R.string.backup_web_password_hint2_gjy)
    }

    // ---------------- 保存 ----------------

    private fun readConfig(): WebDavConfig {
        val current = WebDavConfig.load(this)
        return current.copy(
            url = binding.tvUrl.text?.toString()?.trim().orEmpty(),
            username = binding.tvUsername.text?.toString()?.trim().orEmpty(),
            password = binding.tvPassword.text?.toString().orEmpty(),
            path = WebDavConfig.normalizePath(binding.tvPath.text?.toString())
        )
    }

    private fun validate(config: WebDavConfig): String? = when {
        config.url.isBlank() -> getString(R.string.backup_web_url_hint)
        !config.hasValidScheme() -> getString(R.string.backup_web_url_hint)
        !config.hasValidPath() -> getString(R.string.backup_web_path_invalid)
        config.username.isBlank() -> getString(R.string.backup_web_username_hint)
        config.password.isBlank() -> getString(R.string.backup_web_password_hint)
        else -> null
    }

    private fun save() {
        val config = readConfig()
        val error = validate(config)
        if (error != null) {
            toast(error)
            return
        }
        if (!config.isHttps) {
            showLedgerMessage(getText(R.string.tip),
                "自建 WebDAV 常用 http:// 地址，本应用支持直接连接。\n但 http 不会加密传输，账号密码将以 Basic Auth 明文发送，请仅在可信局域网中使用；如服务器支持 https://，建议优先使用。") { verify(config) }
            return
        }
        verify(config)
    }

    private fun verify(config: WebDavConfig) {
        if (busy) return
        busy = true
        showLoadingDialog(R.string.backup_web_logining)
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) { tryConnect(config) }
            busy = false
            dismissLoadingDialog()
            if (isFinishingOrDestroyed()) return@launch
            if (error == null) {
                WebDavConfig.save(this@WebDavSettingActivity, config)
                toast(getString(R.string.backup_web_login_save_success))
                setResult(RESULT_OK)
                finish()
            } else {
                toast(error)
            }
        }
    }

    /** 连接测试：目录不存在时先 MKCOL 再验证。返回 null 表示成功，否则为错误信息。 */
    private fun tryConnect(config: WebDavConfig): String? {
        val client = WebDavClient(config)
        return try {
            client.testConnection()
            null
        } catch (first: Exception) {
            val unauthorized = first.message?.contains("401") == true
            if (unauthorized) {
                return getString(R.string.setting_backup_web_login_failure1)
            }
            try {
                client.ensureDirectory()
                client.testConnection()
                null
            } catch (second: Exception) {
                val message = second.message
                if (message.isNullOrBlank()) {
                    getString(R.string.setting_backup_web_login_failure)
                } else {
                    getString(R.string.setting_backup_web_login_failure2, message)
                }
            }
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            // 没有可用浏览器时保持页面不动（原版同样静默忽略）
        }
    }

    private fun toast(message: CharSequence) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_JGY = "init"
        private const val JGY_REGISTER_URL = "https://www.jianguoyun.com/s/downloads"
        private const val JGY_HELP_URL = "https://help.jianguoyun.com/?p=2064"

        /** 入口：[jgy] = true 时按坚果云场景展示注册/帮助入口。 */
        fun start(context: Context, jgy: Boolean) {
            val intent = Intent(context, WebDavSettingActivity::class.java)
            intent.putExtra(EXTRA_JGY, jgy)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
