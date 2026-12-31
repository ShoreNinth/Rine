package dev.shoreninth.rine.misc

import dev.shoreninth.rine.ui.showLedgerMessage
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import com.yalantis.ucrop.UCrop
import java.io.File
import java.io.FileOutputStream

/**
 * 账单图片选择：拍照 / 相册 + UCrop 裁剪，输出到 getExternalFilesDir/photo。
 *
 * 用法（必须在 Activity/Fragment 进入 STARTED 之前创建，例如 onCreate/initView 里）：
 * - Activity：PhotoPickHelper(this, this, onPicked, onError)
 * - Fragment：PhotoPickHelper(fragment, onPicked, onError)
 * 然后调用 [takePhoto] / [pickFromGallery]，[onPicked] 返回裁剪后的绝对路径（取消为 null）。
 *
 * 相机说明：优先用 FileProvider 生成 content:// Uri 走系统相机（原图），再进 UCrop 裁剪。
 * 当前工程的 FileProvider（authority = 包名 + ".fileprovider"）由 Lead 在 Manifest 注册，
 * 路径表用已有的 res/xml/transfer_file_paths.xml（其 cache-path 覆盖 cache 根目录）。
 * 若该 Provider 尚未注册/未覆盖 cache，则退化为系统相机缩略图（直接保存，不裁剪），保证不崩溃。
 */
class PhotoPickHelper(
    private val activity: FragmentActivity,
    private val caller: ActivityResultCaller,
    private val onPicked: (String?) -> Unit,
    private val onError: (Int) -> Unit = {},
    /** 头像/分类图标等方形用途：裁剪结果再做居中正方裁切并缩到 200×200 PNG。 */
    private val square: Boolean = false
) {

    private var pendingCameraFile: File? = null
    private var pendingCropDestination: File? = null

    /** 相册来源 Uri：用于「添加后删除原图」（原版 imageAutoDelete）。 */
    private var pendingGalleryUri: Uri? = null

    private val deleteSourceLauncher = caller.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) {
        // 用户在系统确认框里同意/拒绝都算处理完毕，不打扰主流程
    }

    /** 自研裁剪页（替代 UCrop）的回调。 */
    private val customCropLauncher = caller.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val path = result.data?.getStringExtra(PhotoCropActivity.EXTRA_OUTPUT_PATH)
        val ok = result.resultCode == Activity.RESULT_OK && !path.isNullOrEmpty()
        if (ok && path != null) {
            val source = pendingGalleryUri
            pendingGalleryUri = null
            pendingCropDestination = null
            cleanupCameraFile()
            onPicked(if (square) squareIcon(path) ?: path else path)
            if (source != null && Settings.get(activity).imageAutoDelete) {
                askDeleteSource(source)
            }
        } else if (result.resultCode == Activity.RESULT_FIRST_USER) {
            // 裁剪页解码失败：回退到「直接导入」，保证加图这条路一定可用
            pendingCropDestination?.delete()
            pendingCropDestination = null
            val source = pendingGalleryUri
            if (source != null) {
                importImage(source)
            } else {
                cleanupCameraFile()
                onError(R.string.detail_photo_alarm_error)
                onPicked(null)
            }
        } else {
            pendingCropDestination?.delete()
            pendingCropDestination = null
            cleanupCameraFile()
            onPicked(null)
        }
    }

    private val cropLauncher = caller.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        handleCropResult(result.resultCode, result.data)
    }

    private val galleryLauncher = caller.registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) {
            onPicked(null)
        } else {
            pendingGalleryUri = uri
            try {
                startCrop(uri)
            } catch (e: Exception) {
                pendingCropDestination?.delete()
                pendingCropDestination = null
                onError(R.string.detail_photo_alarm_error)
                onPicked(null)
            }
        }
    }

    private val cameraLauncher = caller.registerForActivityResult(
        // 必须显式授予相机应用写 FileProvider Uri 的权限
        object : ActivityResultContracts.TakePicture() {
            override fun createIntent(context: android.content.Context, input: Uri): Intent =
                super.createIntent(context, input).apply {
                    addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
        }
    ) { success ->
        val file = pendingCameraFile
        if (!success || file == null || !file.exists() || file.length() <= 0L) {
            cleanupCameraFile()
            onPicked(null)
        } else {
            try {
                startCrop(Uri.fromFile(file))
            } catch (e: Exception) {
                cleanupCameraFile()
                onError(R.string.detail_photo_take_photo_error)
                onPicked(null)
            }
        }
    }

    private val previewLauncher = caller.registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) {
            onError(R.string.detail_photo_take_photo_error)
            onPicked(null)
        } else {
            val dest = DetailPhotoStore.newPhotoFile(activity)
            try {
                FileOutputStream(dest).use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality(), output)
                }
                bitmap.recycle()
                onPicked(dest.absolutePath)
            } catch (e: Exception) {
                dest.delete()
                bitmap.recycle()
                onError(R.string.detail_photo_take_photo_error)
                onPicked(null)
            }
        }
    }

    private val cameraPermissionLauncher = caller.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            takePhotoInternal()
        } else {
            onError(R.string.permission_camera_denied_never)
            onPicked(null)
        }
    }

    /** 拍照（如果 Manifest 声明了相机权限且未授权，先申请权限）。 */
    fun takePhoto() {
        if (needsCameraPermission()) {
            try {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            } catch (e: Exception) {
                onError(R.string.permission_camera_request_failure)
                onPicked(null)
            }
            return
        }
        takePhotoInternal()
    }

    private fun needsCameraPermission(): Boolean {
        if (!declaresCameraPermission()) return false
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
    }

    private fun declaresCameraPermission(): Boolean = try {
        val info = activity.packageManager.getPackageInfo(
            activity.packageName,
            PackageManager.GET_PERMISSIONS
        )
        info.requestedPermissions?.contains(Manifest.permission.CAMERA) == true
    } catch (e: Exception) {
        false
    }

    private fun takePhotoInternal() {
        pendingCropDestination?.delete()
        pendingCropDestination = null
        val authority = activity.packageName + ".fileprovider"
        if (activity.packageManager.resolveContentProvider(authority, 0) != null) {
            val file = File(activity.cacheDir, "misc_camera_${System.currentTimeMillis()}.jpg")
            try {
                val uri = FileProvider.getUriForFile(activity, authority, file)
                pendingCameraFile = file
                cameraLauncher.launch(uri)
                return
            } catch (ignored: Exception) {
                // FileProvider 路径表未覆盖 cache 根目录等情况，退化为缩略图
            }
        }
        try {
            previewLauncher.launch(null)
        } catch (e: Exception) {
            onError(R.string.detail_photo_take_photo_error)
            onPicked(null)
        }
    }

    /** 从相册选择。 */
    fun pickFromGallery() {
        pendingCropDestination?.delete()
        pendingCropDestination = null
        try {
            galleryLauncher.launch(
                PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    .build()
            )
        } catch (e: Exception) {
            onError(R.string.detail_photo_alarm_error)
            onPicked(null)
        }
    }

    /**
     * 把选中的图片直接导入应用目录（压缩 + 限制长边）。
     *
     * 背景：本工程内嵌的 UCrop 资源不完整（缺 menu/provider），裁剪界面按钮点不动，
     * 导致「相册选图」整条链路不可用。这里先用「直接导入」保证功能可用，
     * 裁剪能力等 UCrop 资源补齐后再接回来。
     */
    private fun importImage(uri: Uri) {
        val dest = DetailPhotoStore.newPhotoFile(activity)
        try {
            val bytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                dest.delete()
                onError(R.string.detail_photo_alarm_error)
                onPicked(null)
                return
            }
            // 先只读尺寸，再按长边 1600 采样解码，避免大图 OOM
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            var width = bounds.outWidth
            var height = bounds.outHeight
            while (width / (sample * 2) >= 1600 && height / (sample * 2) >= 1600) sample *= 2
            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: run {
                    dest.delete()
                    onError(R.string.detail_photo_alarm_error)
                    onPicked(null)
                    return
                }
            FileOutputStream(dest).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality(), output)
            }
            bitmap.recycle()
            cleanupCameraFile()
            val source = pendingGalleryUri
            pendingGalleryUri = null
            onPicked(dest.absolutePath)
            if (source != null && Settings.get(activity).imageAutoDelete) {
                askDeleteSource(source)
            }
        } catch (e: Exception) {
            dest.delete()
            onError(R.string.detail_photo_alarm_error)
            onPicked(null)
        }
    }

    private fun startCrop(source: Uri) {
        val destination = DetailPhotoStore.newPhotoFile(activity)
        pendingCropDestination = destination
        // 自研裁剪页：UCrop 在这个工程里按钮无响应，改用自己实现的裁剪视图
        customCropLauncher.launch(PhotoCropActivity.intent(activity, source, destination.absolutePath))
    }

    private fun handleCropResult(resultCode: Int, data: Intent?) {
        val destination = pendingCropDestination
        pendingCropDestination = null
        cleanupCameraFile()
        if (resultCode != Activity.RESULT_OK || data == null) {
            destination?.delete()
            onPicked(null)
            return
        }
        val output = UCrop.getOutput(data)
        val file = destination?.takeIf { it.exists() && it.length() > 0L }
            ?: output?.path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file != null) {
            val source = pendingGalleryUri
            pendingGalleryUri = null
            onPicked(file.absolutePath)
            // 「从相册添加图片后自动删除原图」：仅在开关打开且来源是相册时询问
            if (source != null && Settings.get(activity).imageAutoDelete) {
                askDeleteSource(source)
            }
        } else {
            destination?.delete()
            onError(R.string.detail_photo_alarm_error)
            onPicked(null)
        }
    }

    /**
     * 询问是否删除相册原图。
     *
     * Android 10 及以下直接 `ContentResolver.delete`；Android 11+ 必须走
     * `MediaStore.createDeleteRequest`（系统弹确认框），否则会抛 RecoverableSecurityException。
     * 图片已复制到应用私有目录，删原图不影响账单上的图。
     */
    private fun askDeleteSource(uri: Uri) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching {
            activity.showLedgerMessage(activity.getText(R.string.detail_photo_delete_source_title),
                activity.getText(R.string.detail_photo_delete_source_msg),
                activity.getText(R.string.detail_photo_delete_source_ok)) {
                deleteSource(uri)
            }
        }
    }

    private fun deleteSource(uri: Uri) {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val request = android.provider.MediaStore.createDeleteRequest(
                    activity.contentResolver,
                    listOf(uri)
                )
                deleteSourceLauncher.launch(
                    androidx.activity.result.IntentSenderRequest.Builder(
                        request.intentSender
                    ).build()
                )
            } else {
                activity.contentResolver.delete(uri, null, null)
            }
        }.onFailure {
            // 无权限/文件已不存在等：静默失败，不影响已保存的图片
        }
    }

    private fun cleanupCameraFile() {
        pendingCameraFile?.delete()
        pendingCameraFile = null
    }

    /**
     * 把裁剪结果居中裁成正方形并缩到 200×200 PNG，供头像 / 分类 / 商家 / 账户等方形图标使用。
     *
     * 原版会员头像走 h1.a.v(..., 200, 200, PNG, ..., 1, null)（200×200 正方形输出），
     * 我方自研裁剪页是自由裁剪，故收尾这里统一裁成 1:1，避免图标显示成细长条。
     */
    private fun squareIcon(path: String): String? {
        return try {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            if (bounds.outWidth > 0) {
                while (bounds.outWidth / (sample * 2) >= 400 && bounds.outHeight / (sample * 2) >= 400) {
                    sample *= 2
                }
            }
            val decoded = android.graphics.BitmapFactory.decodeFile(
                path,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            )
            if (decoded == null) null else {
                val side = minOf(decoded.width, decoded.height)
                if (side <= 0) {
                    decoded.recycle()
                    null
                } else {
                    val cropped = android.graphics.Bitmap.createBitmap(
                        decoded,
                        (decoded.width - side) / 2,
                        (decoded.height - side) / 2,
                        side,
                        side
                    )
                    val scaled = android.graphics.Bitmap.createScaledBitmap(cropped, ICON_SIZE, ICON_SIZE, true)
                    val dir = File(activity.filesDir, "category_icons").apply { mkdirs() }
                    val out = File(dir, "icon_" + System.currentTimeMillis() + ".png")
                    FileOutputStream(out).use { stream ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }
                    if (scaled !== cropped) scaled.recycle()
                    cropped.recycle()
                    decoded.recycle()
                    File(path).delete()
                    out.absolutePath
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** 图片质量设置：0 标清 / 1 高清（原版 Settings.imageQuality）。 */
    private fun quality(): Int = if (Settings.get(activity).imageQuality == 0) 80 else 92

    companion object {

        /** 方形图标输出边长，对齐原版会员头像的 200×200。 */
        private const val ICON_SIZE = 200

        fun create(
            activity: FragmentActivity,
            onPicked: (String?) -> Unit,
            onError: (Int) -> Unit = {},
            square: Boolean = false
        ): PhotoPickHelper = PhotoPickHelper(activity, activity, onPicked, onError, square)

        fun create(
            fragment: Fragment,
            onPicked: (String?) -> Unit,
            onError: (Int) -> Unit = {},
            square: Boolean = false
        ): PhotoPickHelper =
            PhotoPickHelper(fragment.requireActivity(), fragment, onPicked, onError, square)
    }
}
