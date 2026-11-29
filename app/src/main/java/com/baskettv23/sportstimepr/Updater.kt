package com.baskettv23.sportstimepr

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.google.android.material.progressindicator.LinearProgressIndicator
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Busca la última versión en GitHub Releases y la instala. */
object Updater {

    private const val API = "https://api.github.com/repos/baskettv23/SportsTimePR/releases/latest"
    private val io = Executors.newSingleThreadExecutor()

    data class Release(val tag: String, val versionCode: Long, val apkUrl: String, val notes: String)

    fun installedVersionCode(ctx: Context): Long =
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))

    fun installedVersionName(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    private fun fetchLatest(): Release {
        val conn = URL(API).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "SportsTimePR")
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("GitHub respondió $code")
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val tag = json.getString("tag_name")
        val num = Regex("(\\d+)$").find(tag)?.value?.toLongOrNull() ?: 0L
        val assets = json.getJSONArray("assets")
        var apk = ""
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk")) apk = a.getString("browser_download_url")
        }
        if (apk.isEmpty()) throw IllegalStateException("La versión $tag no tiene APK")
        return Release(tag, num, apk, json.optString("body", ""))
    }

    /** silent = true: solo avisa si hay versión nueva (para cuando se abre la app). */
    fun check(a: Activity, silent: Boolean) {
        if (!silent) Toast.makeText(a, "Buscando actualización…", Toast.LENGTH_SHORT).show()
        io.execute {
            val result = runCatching { fetchLatest() }
            a.runOnUiThread {
                if (a.isFinishing || a.isDestroyed) return@runOnUiThread
                result.onFailure {
                    if (!silent) Toast.makeText(a, "No se pudo buscar: ${it.message}", Toast.LENGTH_LONG).show()
                }
                result.onSuccess { r ->
                    if (r.versionCode > installedVersionCode(a)) {
                        AlertDialog.Builder(a)
                            .setTitle("🆕 Nueva versión ${r.tag}")
                            .setMessage(
                                "Tienes la ${installedVersionName(a)}. ¿Quieres descargar e instalar la nueva?" +
                                    if (r.notes.isNotBlank()) "\n\n${r.notes}" else ""
                            )
                            .setPositiveButton("Actualizar") { _, _ -> download(a, r) }
                            .setNegativeButton("Luego", null)
                            .show()
                    } else if (!silent) {
                        AlertDialog.Builder(a)
                            .setTitle("✅ Estás al día")
                            .setMessage("Tienes la última versión (${installedVersionName(a)}).")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun canInstall(a: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                a,
                "Activa «Permitir de esta fuente» y vuelve a tocar Actualizar",
                Toast.LENGTH_LONG
            ).show()
            a.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))
            )
            return false
        }
        return true
    }

    private fun download(a: Activity, r: Release) {
        if (!canInstall(a)) return

        val bar = LinearProgressIndicator(a).apply { max = 100; isIndeterminate = true }
        val label = TextView(a).apply { text = "Descargando…" }
        val pad = (20 * a.resources.displayMetrics.density).toInt()
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad / 2)
            addView(label)
            addView(bar)
        }
        val dialog = AlertDialog.Builder(a)
            .setTitle("Actualizando SportsTimePR")
            .setView(box)
            .setCancelable(false)
            .show()

        io.execute {
            val out = File(File(a.cacheDir, "updates").apply { mkdirs() }, "SportsTimePR.apk")
            val res = runCatching {
                val conn = URL(r.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000
                conn.readTimeout = 60000
                conn.setRequestProperty("User-Agent", "SportsTimePR")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != last) {
                                    last = pct
                                    a.runOnUiThread {
                                        bar.isIndeterminate = false
                                        bar.progress = pct
                                        label.text = "Descargando… $pct%"
                                    }
                                }
                            }
                        }
                    }
                }
            }
            a.runOnUiThread {
                runCatching { dialog.dismiss() }
                res.onFailure {
                    Toast.makeText(a, "Falló la descarga: ${it.message}", Toast.LENGTH_LONG).show()
                }
                res.onSuccess { install(a, out) }
            }
        }
    }

    private fun install(a: Activity, file: File) {
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(i)
    }
}
