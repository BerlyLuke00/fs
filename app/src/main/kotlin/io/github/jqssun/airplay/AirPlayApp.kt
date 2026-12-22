package io.github.jqssun.airplay

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.jqssun.airplay.net.ModernRoots
import java.net.CookieHandler
import java.net.CookieManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AirPlayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        ModernRoots.install(this)
        // sites that set a cookie on the playlist expect it back on the video segments
        if (CookieHandler.getDefault() == null) CookieHandler.setDefault(CookieManager())
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { visible = true }
            override fun onActivityPaused(activity: Activity) { visible = false }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    companion object {
        @Volatile var visible = false
            private set
    }
}
