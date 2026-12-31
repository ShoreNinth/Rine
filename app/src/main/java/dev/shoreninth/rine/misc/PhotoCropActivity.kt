package dev.shoreninth.rine.misc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.core.base.BaseActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 自研裁剪页（替代 UCrop）。
 *
 * 入参：来源 Uri + 输出文件路径；用户拖动/拉伸裁剪框后点「完成」，
 * 按裁剪区域切图并压缩写入输出文件，返回结果给调用方。
 */
class PhotoCropActivity : BaseActivity() {

    private lateinit var cropView: CropImageView
    private var outputPath: String = ""

    override fun initContentView() {
        enableEdgeToEdge(SystemBarStyle.dark(Color.BLACK), SystemBarStyle.dark(Color.BLACK))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        // 顶栏：取消 | 标题 | 完成
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val cancel = TextView(this).apply {
            text = "取消"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { finishCancelled() }
        }
        val title = TextView(this).apply {
            text = "裁剪图片"
            setTextColor(Color.WHITE)
            textSize = 17f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val done = TextView(this).apply {
            text = "完成"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { save() }
        }
        bar.addView(cancel)
        bar.addView(title)
        bar.addView(done)

        cropView = CropImageView(this)
        val cropParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        )
        cropView.layoutParams = cropParams
        cropView.setBackgroundColor(Color.BLACK)

        root.addView(bar)
        root.addView(cropView)
        setContentView(root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        outputPath = intent.getStringExtra(EXTRA_OUTPUT_PATH).orEmpty()
        val source = runCatching { intent.getStringExtra(EXTRA_SOURCE_URI)?.let { Uri.parse(it) } }.getOrNull()
        android.util.Log.i(
            "PhotoCrop",
            "src=" + intent.getStringExtra(EXTRA_SOURCE_URI) + " out=" + outputPath
        )
        if (source == null || outputPath.isEmpty()) {
            finishCancelled()
            return
        }
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { loadBitmap(source) }
            android.util.Log.i("PhotoCrop", "decoded=" + (bitmap?.width ?: -1) + "x" + (bitmap?.height ?: -1))
            if (bitmap == null) {
                // 解码失败：用 FIRST_USER 告诉调用方「失败」，让它回退到直接导入
                setResult(RESULT_FIRST_USER)
                finish()
            } else {
                cropView.setBitmap(bitmap)
            }
        }
    }

    /** 采样解码，长边不超过 2400，避免大图 OOM。 */
    private fun loadBitmap(uri: Uri): Bitmap? = runCatching {
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (w / (sample * 2) >= 2400 && h / (sample * 2) >= 2400) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()

    private fun save() {
        val cropped = cropView.cropToBitmap()
        if (cropped == null) {
            Toast.makeText(this, "请先选择裁剪区域", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val quality = if (dev.shoreninth.rine.core.Settings.get(this@PhotoCropActivity).imageQuality == 0) 80 else 92
                    FileOutputStream(File(outputPath)).use { output ->
                        cropped.compress(Bitmap.CompressFormat.JPEG, quality, output)
                    }
                    cropped.recycle()
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                setResult(RESULT_OK, Intent().putExtra(EXTRA_OUTPUT_PATH, outputPath))
            } else {
                Toast.makeText(this@PhotoCropActivity, "保存失败", Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }

    private fun finishCancelled() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_SOURCE_URI = "source_uri"
        const val EXTRA_OUTPUT_PATH = "output_path"

        fun intent(context: Context, source: Uri, outputPath: String): Intent =
            Intent(context, PhotoCropActivity::class.java)
                .putExtra(EXTRA_SOURCE_URI, source.toString())
                .putExtra(EXTRA_OUTPUT_PATH, outputPath)
    }
}
