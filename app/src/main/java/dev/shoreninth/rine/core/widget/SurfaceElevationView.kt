package dev.shoreninth.rine.core.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.google.android.material.elevation.SurfaceColors

/**
 * 纯色 surface 占位 View（原版 com.cxincx.base.widget.SurfaceElevationView）。
 */
open class SurfaceElevationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    init {
        setBackgroundColor(SurfaceColors.SURFACE_1.getColor(context))
    }
}
