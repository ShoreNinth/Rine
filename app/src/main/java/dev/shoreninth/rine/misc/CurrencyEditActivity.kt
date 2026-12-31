package dev.shoreninth.rine.misc

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.manage.ManageEditActivity
import dev.shoreninth.rine.manage.toast
import dev.shoreninth.rine.ui.showLedgerMessage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.SwitchPreference

/** 内置币种可切换自动汇率，自定义币种另有名称、符号和删除操作。 */
class CurrencyEditActivity : ManageEditActivity() {
    private val currencyId by lazy { intent.getLongExtra(EXTRA_ID, 0L) }
    private val creating get() = currencyId <= 0L
    private var bookCurrency = 0
    private var baseRate = 1f
    private var entity by mutableStateOf(CurrencyEntity())
    private var code by mutableStateOf("")
    private var rate by mutableStateOf("")
    private var auto by mutableStateOf(false)

    override suspend fun load(state: Bundle?) {
        val settings = Settings.get(this)
        if (settings.currentBookId <= 0L) {
            settings.currentBookId = db.accountBookDao().all().firstOrNull()?.id ?: 1L
        }
        bookCurrency = db.accountBookDao().find(bookId)?.currency ?: 0
        baseRate = CurrencySupport.baseRateOf(db, bookCurrency)
        entity = if (creating) {
            CurrencyEntity(custom = true, use = true, auto = false)
        } else {
            db.currencyDao().find(currencyId)?.takeUnless { it.isDelete } ?: return finish()
        }
        name = entity.name
        code = state?.getString("code") ?: entity.code
        auto = state?.getBoolean("auto") ?: entity.auto
        rate = state?.getString("rate") ?: if (creating) "" else {
            CurrencySupport.formatRate(CurrencySupport.netRate(entity, bookCurrency, baseRate))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("code", code)
        outState.putBoolean("auto", auto)
        outState.putString("rate", rate)
        super.onSaveInstanceState(outState)
    }

    @Composable
    override fun Content() {
        val title = when {
            creating -> getString(R.string.currency_create_label)
            entity.custom -> getString(R.string.currency_edit_label)
            else -> entity.name
        }
        Editor(title, if (creating) "添加币种" else "保存修改",
            onDelete = if (!creating && entity.custom) ::showDeleteDialog else null) {
            if (entity.custom) {
                item { NameCard(getString(R.string.currency_name), maxLength = 16) }
                item {
                    InputCard(getString(R.string.currency_code), code, onValueChange = { next ->
                        code = next.filter { it in 'A'..'Z' || it in 'a'..'z' }.take(4).uppercase()
                    }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Next))
                }
            } else {
                item {
                    Card(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SwitchPreference(title = getString(R.string.currency_auto), checked = auto,
                            onCheckedChange = { auto = it })
                    }
                }
            }
            item {
                InputCard(getString(R.string.currency_rate), rate, onValueChange = { next ->
                    val decimal = next.replace(',', '.')
                    if (decimal.length <= 30 && decimal.count { it == '.' } <= 1 &&
                        decimal.all { it in '0'..'9' || it == '.' }) rate = decimal
                }, readOnly = !entity.custom && auto,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done))
            }
        }
    }

    override suspend fun save(name: String) {
        val symbol = code.trim().uppercase()
        val netRate = rate.toFloatOrNull()
        val error = when {
            entity.custom && name.isBlank() -> R.string.currency_name_empty
            entity.custom && symbol.isBlank() -> R.string.currency_code_empty
            rate.isBlank() -> R.string.currency_rate_empty
            netRate == null || !netRate.isFinite() || netRate <= 0f || netRate > 99999f -> R.string.currency_rate_error
            else -> null
        }
        if (error != null) {
            toast(this, getString(error))
            return
        }
        val stored = CurrencySupport.storedRate(requireNotNull(netRate), bookCurrency, baseRate)
        val updated = if (entity.custom) entity.copy(name = name, code = symbol, rate = stored)
            else entity.copy(auto = auto, rate = stored)
        val conflict = db.withTransaction {
            val dao = db.currencyDao()
            val currencies = dao.all()
            if (updated.custom) {
                if (currencies.any { it.id != updated.id && it.name == name }) {
                    return@withTransaction R.string.currency_name_same
                }
                if (currencies.any { it.id != updated.id && it.code == symbol }) {
                    return@withTransaction R.string.currency_code_same
                }
            }
            if (creating) {
                // 已删除的币种仍可能关联历史明细，分配新 id 时跳过它们。
                var id = maxOf(10000L, currencies.maxOfOrNull { it.id } ?: 0L) + 1L
                while (dao.find(id) != null) id++
                dao.insert(updated.copy(id = id, order = id))
            } else {
                dao.update(updated)
            }
            null
        }
        if (conflict != null) {
            toast(this, getString(conflict))
            return
        }
        setResult(RESULT_OK)
        finish()
    }

    private fun showDeleteDialog() {
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.currency_delete)) {
            submit {
                db.currencyDao().update(entity.copy(isDelete = true))
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    companion object {
        private const val EXTRA_ID = "init"

        fun createIntent(context: Context, id: Long): Intent =
            Intent(context, CurrencyEditActivity::class.java).putExtra(EXTRA_ID, id)

        fun start(context: Context, id: Long) {
            context.startActivity(createIntent(context, id))
        }
    }
}
