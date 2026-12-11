package app.aokuvue.android

import android.os.Build
import android.view.View
import android.view.WindowInsets

/** Preserve original padding and apply edge-to-edge system bars exactly once per dispatch. */
object ScreenInsets {
    fun attach(view: View) {
        val left = view.paddingLeft
        val top = view.paddingTop
        val right = view.paddingRight
        val bottom = view.paddingBottom
        view.setOnApplyWindowInsetsListener { target, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                target.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
            }
            insets
        }
        view.requestApplyInsets()
    }
}
