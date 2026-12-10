package app.aokuvue.android

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Native Android entry point. Desktop JavaFX components are not compatible
 * with the Android runtime; migrate feature modules into this project.
 */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val background = Color.rgb(13, 11, 22)
        val foreground = Color.rgb(244, 241, 252)
        val secondary = Color.rgb(177, 166, 196)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(background)
        }
        root.addView(TextView(this).apply {
            text = "AOKUVUE"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(foreground)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(TextView(this).apply {
            text = "Android preview 0.1.0\\n\\nThe native Android foundation is installed. Catalog, library, reader and playback features are pending migration from the desktop application."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(secondary)
            setPadding(0, 40, 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
    }
}
