package dev.shoreninth.rine.transfer.backup

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.databinding.BackupWebItemBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 备份文件列表（原版 backup_web_item.xml / BackupFragment 列表项）：
 * 每行「图标 + 文件名 + 时间」，点击=恢复，长按=删除（无删除回调时不可长按）。
 *
 * 备份页与首页「备份与恢复」弹窗共用同一份实现。
 */
internal class BackupFileAdapter(
    private val items: List<BackupFileItem>,
    private val onRestore: (BackupFileItem) -> Unit,
    private val onDelete: ((BackupFileItem) -> Unit)?
) : RecyclerView.Adapter<BackupFileAdapter.Holder>() {

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(BackupWebItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val binding = holder.binding
        binding.imgIcon.setImageResource(
            if (item.local) R.drawable.ic_ui_archive else R.drawable.ic_ui_cloud
        )
        binding.tvName.text = item.name
        binding.tvTime.text = if (item.time > 0) timeText(item.time) else item.sizeText()
        binding.root.setOnClickListener { onRestore(item) }
        if (onDelete != null) {
            binding.root.setOnLongClickListener {
                onDelete.invoke(item)
                true
            }
        }
    }

    private fun timeText(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

    class Holder(val binding: BackupWebItemBinding) : RecyclerView.ViewHolder(binding.root)
}
