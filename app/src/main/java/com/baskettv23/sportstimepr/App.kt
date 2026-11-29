package com.baskettv23.sportstimepr

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}

/** Guarda el error si la app se cierra, y lo muestra la próxima vez que se abre. */
object CrashLog {

    private fun file(ctx: Context) = File(ctx.filesDir, "ultimo_error.txt")

    fun install(ctx: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val version = try {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                } catch (x: Throwable) { "?" }
                file(ctx).writeText(
                    "SportsTimePR $version · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}\n" +
                        "Hilo: ${thread.name}\n\n$sw"
                )
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun showIfAny(a: Activity) {
        val f = file(a)
        if (!f.exists()) return
        val text = try { f.readText() } catch (e: Throwable) { "" }
        f.delete()
        if (text.isBlank()) return
        AlertDialog.Builder(a)
            .setTitle("⚠️ La app se cerró la última vez")
            .setMessage("Copia este error y envíaselo a Claude para arreglarlo:\n\n" + text.take(3000))
            .setPositiveButton("Copiar error") { _, _ ->
                val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("error", text))
                Toast.makeText(a, "Error copiado", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }
}
