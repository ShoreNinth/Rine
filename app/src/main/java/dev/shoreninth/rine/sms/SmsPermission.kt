package dev.shoreninth.rine.sms

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * 短信权限工具（对应原版 setting/auto/AutoSettingActivity 申请 RECEIVE_SMS 的那段）。
 *
 * 开关「短信识别」时先调用 [granted]，没有权限就调用 [request]；
 * 授权结果回到 Activity 的 onRequestPermissionsResult（[REQUEST_CODE]）。
 */
object SmsPermission {

    /** 申请码（Activity 里判断 requestCode 用）。 */
    const val REQUEST_CODE = 0x5A31

    /** 是否已授予接收短信权限（广播接收的必要条件）。 */
    fun granted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /** 是否已授予读取短信权限（「已接收短信」列表从系统短信库补录时用，可选）。 */
    fun readGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /** 申请短信权限（未授予过则弹系统对话框）。 */
    fun request(activity: Activity, requestCode: Int = REQUEST_CODE) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS),
            requestCode
        )
    }

    /** 本次授权结果里短信权限是否通过。 */
    fun isGrantedResult(requestCode: Int, grantResults: IntArray): Boolean =
        requestCode == REQUEST_CODE &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
}
