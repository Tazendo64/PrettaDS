package com.prettads.emu

import android.content.Context
import android.content.Intent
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

                // Si ocurre en hilo secundario, absorber sin cerrar la app
                if (thread != Looper.getMainLooper().thread) {
                    return@setDefaultUncaughtExceptionHandler
                }
                // Si ocurre en hilo UI, reiniciar limpiamente a MainActivity
                val restart = Intent(appCtx, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra("recovered_from_crash", true)
                }
                appCtx.startActivity(restart)
                Runtime.getRuntime().exit(0)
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
