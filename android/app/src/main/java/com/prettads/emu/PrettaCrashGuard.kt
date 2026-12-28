package com.prettads.emu

import android.content.Context
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

object PrettaCrashGuard {
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appCtx = context.applicationContext
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val logFile = File(appCtx.filesDir, "crash_guard.log")
                logFile.writeText("Thread: ${thread.name}\n$sw")
                Log.e("PrettaCrashGuard", "Excepcion interceptada en ${thread.name}", throwable)

                if (thread != Looper.getMainLooper().thread) {
                    return@setDefaultUncaughtExceptionHandler
                }
                prevHandler?.uncaughtException(thread, throwable)
            } catch (_: Throwable) {
                prevHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    inline fun <T> runSafe(tag: String, fallback: T, block: () -> T): T {
        return try {
            block()
        } catch (t: Throwable) {
            Log.w("PrettaCrashGuard", "Recuperado en $tag: ${t.message}")
            fallback
        }
    }
}
