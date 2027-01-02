package dev.shoreninth.rine.transfer.lch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.appwidget.AppWidget
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.MemberNamesCache
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.main.MainActivity
import dev.shoreninth.rine.transfer.ExportImportActivity
import dev.shoreninth.rine.transfer.backup.LocalBackupStore
import dev.shoreninth.rine.transfer.import.TableReader
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

class LchImportActivity : LedgerPage() {
    private var uri: Uri? = null
    private var name by mutableStateOf("")
    private var preview by mutableStateOf<LchPreview?>(null)
    private var busy by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var encrypted by mutableStateOf(false)
    private var enterPassword by mutableStateOf(false)
    private val password = TextFieldState()
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) select(picked)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selected = savedInstanceState?.getString("uri")?.let { Uri.parse(it) } ?: intent.data
        if (selected != null) {
            select(selected)
        } else {
            name = intent.getStringExtra(LOCAL).orEmpty()
            if (name.isNotBlank()) submit(null)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("uri", uri?.toString())
        super.onSaveInstanceState(outState)
    }

    private fun select(picked: Uri) {
        password.edit { replace(0, length, "") }
        preview = null
        encrypted = false
        enterPassword = false
        error = null
        uri = picked
        name = if (picked.scheme == "content") TableReader.displayName(this, picked, "备份.lch") else ""
        if (!name.endsWith(".lch", true)) {
            uri = null
            name = ""
            error = "请选择 .lch 备份文件。"
        } else {
            submit(null)
        }
    }

    @Composable
    override fun Content() {
        val data = preview
        val colors = MaterialTheme.colorScheme
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        Page(getString(dev.shoreninth.rine.R.string.import_lch)) {
            item {
                LedgerCard(Modifier.padding(12.dp)) {
                    ArrowPreference(title = if (name.isBlank()) "选择备份文件" else "重新选择文件",
                        summary = name.ifBlank { "从本机或云盘选取 .lch 文件" }, enabled = !busy,
                        onClick = { picker.launch(arrayOf("*/*")) })
                    if (enterPassword && data == null) {
                        Column(Modifier.padding(16.dp)) {
                            Text("备份密码", fontSize = 17.sp)
                            BasicSecureTextField(state = password, enabled = !busy,
                                textObfuscationMode = TextObfuscationMode.Hidden,
                                textStyle = TextStyle(fontSize = 17.sp, color = colors.onSurface),
                                cursorBrush = SolidColor(colors.primary),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                                    .background(colors.surface, RoundedCornerShape(14.dp)).padding(16.dp)
                                    .semantics { contentDescription = "备份密码" })
                            Text("仅当备份使用了其他密码时需要填写。",
                                modifier = Modifier.padding(top = 8.dp),
                                color = colors.onSurfaceVariant, fontSize = 14.sp)
                        }
                    }
                }
            }
            if (data != null) {
                item {
                    SmallTitle("将新增 "+ data.books.size + " 个账本，共 " + data.count + " 笔")
                    LedgerCard(group) {
                        for ((id, rows) in data.books) {
                            Row(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(data.name(id), Modifier.weight(1f))
                                Text(rows.size.toString() + " 笔", color = colors.primary)
                            }
                        }
                    }
                    if (data.deleted > 0) {
                        Text("已跳过回收站中的 " + data.deleted + " 笔记录", group.padding(6.dp),
                            color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
            item {
                if (data != null) {
                    Text("账单、分类和关联账户将写入新账本。已有账本会保留。图片、短信、预算和周期规则需另行迁移。",
                        group.padding(horizontal = 8.dp), color = colors.onSurfaceVariant, fontSize = 14.sp)
                }
                error?.let { Text(it, group.padding(horizontal = 8.dp),
                    color = if (encrypted && !enterPassword) colors.onSurfaceVariant else colors.error) }
                if (encrypted && data == null && !busy) {
                    val openXls = {
                        startActivity(Intent(this@LchImportActivity, ExportImportActivity::class.java)
                            .putExtra(ExportImportActivity.EXTRA_XLS, true))
                        finish()
                    }
                    if (enterPassword) {
                        FilledTonalButton(onClick = openXls, modifier = group.fillMaxWidth()) {
                            Text("改用小星记账 .xls 导入")
                        }
                    } else {
                        Button(onClick = openXls, modifier = group.fillMaxWidth()) {
                            Text("改用小星记账 .xls 导入")
                        }
                    }
                    if (!enterPassword) {
                        FilledTonalButton(onClick = {
                            error = null
                            enterPassword = true
                        }, modifier = group.fillMaxWidth()) {
                            Text("我有备份密码")
                        }
                    }
                }
                if (name.isNotBlank() && (busy || data != null || !encrypted || enterPassword)) {
                    Button(
                        onClick = { submit(data) },
                        modifier = group.fillMaxWidth(),
                        enabled = !busy && (data != null || !enterPassword || password.text.isNotEmpty())
                    ) {
                        Text(when {
                            busy && data != null -> "正在导入…"
                            busy -> "正在读取…"
                            data == null -> "读取并预览"
                            else -> "确认导入 " + data.count + " 笔"
                        }, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    private fun submit(data: LchPreview?) {
        if (busy) return
        busy = true
        error = null
        val selected = uri
        val fileName = name
        val key = CharArray(password.text.length) { password.text[it] }
        password.edit { replace(0, length, "") }
        lifecycleScope.launch {
            try {
                val db = AppDatabase.get(applicationContext)
                if (data == null) {
                    preview = withContext(Dispatchers.IO) {
                        val stream = if (selected != null) contentResolver.openInputStream(selected)
                            else LocalBackupStore.openInput(applicationContext, fileName)
                        if (stream == null) throw ImportProblem("无法打开文件，请重新选择。")
                        val parsed = stream.use { LchArchive.read(cacheDir, it, key) }
                        LchImporter(db, parsed).ensureNew()
                        parsed
                    }
                } else {
                    val id = withContext(Dispatchers.IO) { LchImporter(db, data).save() }
                    Settings.get(this@LchImportActivity).currentBookId = id
                    MemberNamesCache.refreshAsync(applicationContext)
                    runCatching { AppWidget.refresh(applicationContext) }
                    Toast.makeText(this@LchImportActivity, "已导入 " + data.count + " 笔账单", Toast.LENGTH_LONG).show()
                    startActivity(Intent(this@LchImportActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_IMPORTED_BOOK, true))
                    finish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImportProblem) {
                if (e.encrypted) encrypted = true
                error = e.message
            } catch (e: Exception) {
                error = if (data == null) "读取备份失败，请检查文件和授权。" else "导入失败，请检查剩余存储空间。"
            } finally {
                key.fill(0.toChar())
                busy = false
            }
        }
    }

    companion object {
        private const val LOCAL = "localBackup"
        fun start(context: Context, uri: Uri? = null, local: String? = null) {
            val intent = Intent(context, LchImportActivity::class.java).apply {
                if (uri != null) {
                    data = uri
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (local != null) putExtra(LOCAL, local)
            }
            context.startActivity(intent)
        }
    }
}
