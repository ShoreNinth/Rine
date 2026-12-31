package dev.shoreninth.rine.core.util

import android.content.Context
import android.content.res.Configuration
import dev.shoreninth.rine.core.Settings

/** 字体缩放：按设置生成新的 Context（跟随系统或 0.9~1.3 自定义）。 */
object FontScaleHelper {

    fun wrap(base: Context): Context {
        val config = base.resources.configuration
        val settings = Settings.get(base)
        val target = if (settings.fontFollowSystem) config.fontScale else settings.fontScale
        if (kotlin.math.abs(target - config.fontScale) < 0.001f) return base
        val newConfig = Configuration(config)
        newConfig.fontScale = target
        return base.createConfigurationContext(newConfig)
    }
}
