package io.github.jqssun.airplay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.os.Process
import android.util.Log
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Fire TV build: after a crash, show what happened on the next start so it can be photographed
 * from the TV. Java crashes are written by an uncaught-exception handler; native crashes
 * ("Fatal signal") are found in this app's own logcat lines from the previous process.
 */
object CrashReport {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash_report"
    private const val SEEN = "seen_marker"
    private val CAUSE = Regex("^[EF]/|DetachCurrentThread|JNI DETECTED|Abort|art ")

    fun install(ctx: Context) {
        val f = File(ctx.filesDir, FILE)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                f.writeText("Thread: ${t.name}\n" + Log.getStackTraceString(e))
            } catch (_: Throwable) {
            }
            prev?.uncaughtException(t, e)
        }
    }

    private fun previousCrashFromLogcat(ctx: Context): String? = try {
        val myPid = Process.myPid()
        val lines = Runtime.getRuntime()
            .exec(arrayOf("logcat", "-d", "-v", "brief", "-t", "1500"))
            .inputStream.bufferedReader().readLines()
        val idx = lines.indexOfLast {
            (it.contains("FATAL EXCEPTION") || it.contains("Fatal signal") || it.contains("UnsatisfiedLinkError")) &&
                !it.contains("( $myPid)") && !it.contains("($myPid)")
        }
        if (idx < 0) null else {
            val marker = lines[idx]
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getString(SEEN, null) == marker) null else {
                prefs.edit().putString(SEEN, marker).apply()
                // most useful part first: it must be readable in one photo, without scrolling
                val before = lines.subList(maxOf(0, idx - 60), idx)
                val causes = before.filter { CAUSE.containsMatchIn(it) }.takeLast(8)
                val after = lines.subList(idx + 1, minOf(lines.size, idx + 14))
                (causes + marker + after + "---- prima ----" + before.takeLast(45)).joinToString("\n")
            }
        }
    } catch (_: Throwable) {
        null
    }

    fun showIfAny(activity: Activity) {
        val f = File(activity.filesDir, FILE)
        val java = if (f.exists()) runCatching { f.readText() }.getOrNull().also { f.delete() } else null
        val native = previousCrashFromLogcat(activity)
        if (java == null && native == null) return
        val text = buildString {
            append("v").append(activity.packageManager.getPackageInfo(activity.packageName, 0).versionName).append("\n")
            if (java != null) append(java.lines().take(40).joinToString("\n")).append("\n\n")
            if (native != null) append(native)
        }
        val tv = TextView(activity).apply {
            setText(text)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            setPadding(24, 24, 24, 24)
        }
        // the focused ScrollView scrolls with the remote's up/down keys; Back or OK closes the dialog
        val scroll = ScrollView(activity).apply { addView(tv); isFocusable = true; isFocusableInTouchMode = true }
        AlertDialog.Builder(activity)
            .setTitle("L'app si è chiusa: fai una foto (su/giù per scorrere)")
            .setView(scroll)
            .setPositiveButton("OK", null)
            .show()
        scroll.requestFocus()
    }
}
