package io.github.jqssun.airplay.compat

import android.graphics.drawable.RippleDrawable
import android.os.Build
import java.lang.reflect.Method

/** Called from Compose ripple bytecode rewritten at build time (see buildSrc/RippleApi22Fix.kt). */
object RippleCompat {
    private var setMaxRadius: Method? = null
    private var fetched = false

    @JvmStatic
    fun getRadius(d: RippleDrawable): Int =
        if (Build.VERSION.SDK_INT >= 23) d.radius else -1 // -1: always (re)apply the radius below

    @JvmStatic
    fun setRadius(d: RippleDrawable, radius: Int) {
        if (Build.VERSION.SDK_INT >= 23) {
            d.radius = radius
            return
        }
        try {
            if (!fetched) {
                fetched = true
                setMaxRadius = RippleDrawable::class.java.getDeclaredMethod("setMaxRadius", Int::class.javaPrimitiveType)
                    .apply { isAccessible = true }
            }
            setMaxRadius?.invoke(d, radius)
        } catch (_: Throwable) {
            // ripple keeps its default radius
        }
    }
}
