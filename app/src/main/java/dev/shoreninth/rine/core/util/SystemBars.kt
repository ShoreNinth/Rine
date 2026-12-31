package dev.shoreninth.rine.core.util

import android.app.Activity
import android.content.res.Configuration
import androidx.core.view.WindowInsetsControllerCompat

/** 状态栏/导航栏图标深浅。 */
object SystemBars {
    fun apply(activity: Activity) {
        val night = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
    }
}
