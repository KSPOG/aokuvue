package app.aokuvue.android

/** Layout decisions independent of Android views so boundary cases can be tested. */
object ResponsiveLayout {
    fun useRail(widthDp: Int, fontScale: Float): Boolean = widthDp >= 720 && fontScale <= 1.3f
    fun catalogColumns(widthDp: Int, compact: Boolean, fontScale: Float): Int {
        val content = (widthDp - if (useRail(widthDp, fontScale)) 148 else 24).coerceAtLeast(1)
        val target = ((if (compact) 120 else 170) * fontScale.coerceAtLeast(1f)).toInt()
        return (content / target).coerceIn(1, if (compact) 8 else 6)
    }
    fun stackedControls(widthDp: Int, fontScale: Float): Boolean = widthDp < 360 || fontScale > 1.3f
}
