package dev.shoreninth.rine.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.MainHomeVoiceLayoutBinding
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import android.widget.Toast

/**
 * 语音记账（原版「长按记账按钮 = 语音记账」的落地）。
 *
 * 流程与状态机对齐原版 main/home/VoiceDialog（`apktool_out/res/layout/main_home_voice_layout.xml`）：
 * 1. 录音态：标题「您可以说」+ 示例句轮播（string-array home_voice_tip 共 7 句）+ 状态「正在倾听」+ 底部「松开手指 结束说话」；
 * 2. 松手 → 状态切「识别中」，等系统识别回调；
 * 3. 识别结束 → [VoiceParser] 解析金额/收支/日期，[VoiceMatcher] 匹配分类与账户 → 带参进记一笔页；
 *    解析不出金额就进空白记一笔页（原版 home_voice_empty 的兜底）。
 *
 * 与原版的差别：原版走腾讯云 ASR（要联网 + 后台服务），这里用系统识别，
 * 离线可用但依赖设备自带识别服务。
 */
class VoiceEntryActivity : XxActivity() {

    private var recognizer: SpeechRecognizer? = null
    private var dialog: androidx.appcompat.app.AlertDialog? = null
    private var binding: MainHomeVoiceLayoutBinding? = null
    private var finished = false

    /** 已经决定跳走（防止 onResults 与超时兜底重复跳两次记账页）。 */
    private var navigating = false

    private val handler = Handler(Looper.getMainLooper())
    private var tips: List<String> = emptyList()
    private var tipIndex = 0
    private val rotateTip = object : Runnable {
        override fun run() {
            val view = binding ?: return
            if (tips.isEmpty()) return
            tipIndex = (tipIndex + 1) % tips.size
            view.tvVoiceTip.setText(tips[tipIndex])
            handler.postDelayed(this, TIP_INTERVAL_MS)
        }
    }

    private val permissionLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                // 原版授权成功后提示「授权成功，请重新长按开始语音记账」，这里沿用同一句再直接开始
                toast(getString(R.string.home_voice_permission_success))
                showDialog()
                startListening()
            } else {
                toast(getString(R.string.home_voice_permission_tip))
                openPlain()
            }
        }

    override fun initContentView() {
        setContentView(View(this))
    }

    override fun initView(savedInstanceState: Bundle?) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        showDialog()
        startListening()
    }

    private fun showDialog() {
        if (dialog != null) return
        val content = MainHomeVoiceLayoutBinding.inflate(layoutInflater)
        binding = content
        tips = resources.getStringArray(R.array.home_voice_tip).toList()
        tipIndex = 0
        content.tvVoiceTip.setText(tips.firstOrNull())
        // 录音态：状态「正在倾听」，底部按钮就是「松开手指 结束说话」（原版没有单独的取消按钮）
        content.tvState.setText(R.string.home_voice_recording)
        content.progressBar.visibility = View.VISIBLE
        content.tvCancel.setText(R.string.home_voice_cancel_tip)
        content.tvCancel.setOnClickListener { finishSpeaking() }
        dialog = MaterialAlertDialogBuilder(this)
            .setView(content.root)
            .setCancelable(false)
            .show()
        handler.removeCallbacks(rotateTip)
        handler.postDelayed(rotateTip, TIP_INTERVAL_MS)
    }

    /** 示例句轮播（原版 7 句；这里 2.5 秒换一句，纯展示不影响识别）。 */
    private fun startTipRotation() {
        handler.removeCallbacks(rotateTip)
        if (tips.size > 1) handler.postDelayed(rotateTip, TIP_INTERVAL_MS)
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast(getString(R.string.home_voice_start_error))
            openPlain()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        val created = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = created
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                startTipRotation()
                binding?.tvState?.setText(R.string.home_voice_recording)
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                showRecognizing()
            }

            override fun onError(error: Int) {
                if (finished) return
                // 原版 home_voice_empty「未识别到内容」：回到空白记一笔页
                toast(getString(R.string.home_voice_empty))
                openPlain()
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                handleText(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                // 中间结果只用来把「正在倾听」换成实时文本，不改变状态机
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { binding?.tvState?.text = it }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        runCatching { created.startListening(intent) }.onFailure {
            toast(getString(R.string.home_voice_start_error))
            openPlain()
        }
    }

    /** 「松开手指 结束说话」：停止收音，等 onResults；状态切「识别中」。 */
    private fun finishSpeaking() {
        if (finished) return
        showRecognizing()
        runCatching { recognizer?.stopListening() }
        // 部分机型 stopListening 后不回调 onResults，1.2 秒兜底按已识别文本处理
        handler.postDelayed({
            if (!finished) {
                val text = binding?.tvState?.text?.toString().orEmpty()
                handler.removeCallbacks(rotateTip)
                if (text.isEmpty() || text == getString(R.string.home_voice_recording) ||
                    text == getString(R.string.home_voice_complete)
                ) {
                    toast(getString(R.string.home_voice_empty))
                    openPlain()
                } else {
                    handleText(text)
                }
            }
        }, STOP_TIMEOUT_MS)
    }

    private fun showRecognizing() {
        handler.removeCallbacks(rotateTip)
        binding?.tvState?.setText(R.string.home_voice_complete)
        binding?.progressBar?.visibility = View.INVISIBLE
    }

    /** 解析识别结果并进记账页。 */
    private fun handleText(text: String?) {
        if (finished || navigating) return
        navigating = true
        val result = VoiceParser.parse(text)
        if (result == null) {
            if (!text.isNullOrBlank()) toast(getString(R.string.home_voice_empty))
            openPlain()
            return
        }
        // 「将语音内容作为默认备注」：开启时整句原话当备注，否则用解析后剩下的词
        // 原版 setting/voice/c5/a.java:640-723：未开启“语音备注写入备注”时不写备注
        val remark = if (dev.shoreninth.rine.core.Settings.get(this).voiceRemark) text else ""
        val intent = Intent(this, DetailCreateActivity::class.java).apply {
            putExtra(DetailCreateActivity.EXTRA_VOICE_AMOUNT, result.amount)
            putExtra(DetailCreateActivity.EXTRA_VOICE_TYPE, result.detailType)
            putExtra(DetailCreateActivity.EXTRA_VOICE_REMARK, remark)
            putExtra(
                DetailCreateActivity.EXTRA_VOICE_TIME,
                VoiceParser.resolveTime(result.dayOffset)
            )
        }
        // 原版 VoiceResultModel.c/e：语音结果自带分类与账户，这里用关键词匹配补齐
        // （要查库，异步做完再跳；匹配失败也照常跳，不影响主流程）
        lifecycleScope.launch {
            val match = runCatching { matchFromDb(text ?: "", result.detailType) }.getOrNull()
            if (match != null && !match.isEmpty) {
                intent.putExtra(DetailCreateActivity.EXTRA_VOICE_TYPE_ID, match.typeId)
                intent.putExtra(DetailCreateActivity.EXTRA_VOICE_ITEM_TYPE_ID, match.itemTypeId)
                intent.putExtra(DetailCreateActivity.EXTRA_VOICE_ACCOUNT_ID, match.accountId)
                // 原版 VoiceResultModel.f1491f：说了账本名就用那本账
                intent.putExtra(DetailCreateActivity.EXTRA_VOICE_BOOK_ID, match.bookId)
            }
            close()
            startActivity(intent)
            finish()
        }
    }

    /** 在库里按「收支类型」取分类与账户，用 [VoiceMatcher] 在整句里找名字。 */
    private suspend fun matchFromDb(text: String, detailType: Int): VoiceMatch {
        val db = AppDatabase.get(this)
        val categories = db.categoryDao().list(0) + db.categoryDao().list(1)
        val subs = db.subCategoryDao().all().filter { it.detailType == detailType }
        val accounts = db.accountDao().all()
        val books = db.accountBookDao().all()
        return VoiceMatcher.match(text, categories, subs, accounts, books)
    }

    private fun openPlain() {
        close()
        startActivity(Intent(this, DetailCreateActivity::class.java))
        finish()
    }

    private fun stopListening() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
    }

    private fun close() {
        finished = true
        handler.removeCallbacksAndMessages(null)
        stopListening()
        runCatching { recognizer?.destroy() }
        recognizer = null
        dialog?.dismiss()
        dialog = null
    }

    override fun onDestroy() {
        close()
        super.onDestroy()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 示例句轮播间隔。 */
        private const val TIP_INTERVAL_MS = 2500L

        /** stopListening 之后等 onResults 的兜底时长。 */
        private const val STOP_TIMEOUT_MS = 1200L

        fun start(context: Context) {
            val intent = Intent(context, VoiceEntryActivity::class.java)
            // 快捷入口/桌面快捷方式可能拿着非 Activity 的 Context
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
