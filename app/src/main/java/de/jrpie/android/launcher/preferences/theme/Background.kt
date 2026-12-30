package de.jrpie.android.launcher.preferences.theme

import android.content.res.Resources
import android.os.Build
import android.view.Window
import android.view.WindowManager
import de.jrpie.android.launcher.R

@Suppress("unused")
enum class Background(val id: Int, val blur: Boolean = false) {
    TRANSPARENT(R.style.backgroundWallpaper),
    DIM(R.style.backgroundDim),
    BLUR(R.style.backgroundDim, blur = true),
    SOLID(R.style.backgroundSolid),
    ;

    fun applyToTheme(theme: Resources.Theme) {
        theme.applyStyle(id, true)
    }

    fun applyToWindow(window: Window) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return
        }
        val layoutParams = window.attributes
        if (blur) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            layoutParams.blurBehindRadius = 10
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            layoutParams.blurBehindRadius = 0
        }
        window.attributes = layoutParams
    }
}
