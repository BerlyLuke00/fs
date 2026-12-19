package io.github.jqssun.airplay

import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display

// physical panel resolution (Display.Mode needs API 23; Fire OS 5 is API 22)
fun Context.realDisplaySize(): Pair<Int, Int> {
    val display = (getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
        ?.getDisplay(Display.DEFAULT_DISPLAY)
    if (display != null) {
        if (Build.VERSION.SDK_INT >= 23) {
            val mode = display.mode
            return mode.physicalWidth to mode.physicalHeight
        }
        val p = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(p)
        if (p.x > 0 && p.y > 0) return p.x to p.y
    }
    return resources.displayMetrics.let { it.widthPixels to it.heightPixels }
}
