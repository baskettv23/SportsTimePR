package com.baskettv23.sportstimepr

import android.app.Activity
import android.content.Intent
import androidx.appcompat.app.AlertDialog

/** Busca en tus listas los canales que transmiten un juego (ESPN, TNT, NBA TV…). */
object ChannelFinder {

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun matches(channels: List<Channel>, network: String): List<Channel> {
        val n = norm(network)
        if (n.isEmpty()) return emptyList()
        val rx = Regex("(^| )" + Regex.escape(n) + "( |$)")
        return channels.filter { rx.containsMatchIn(norm(it.name)) }
    }

    fun show(a: Activity, title: String, tv: List<String>, teams: List<String>) {
        val channels = Repository(a).loadCache()
        val found = LinkedHashMap<String, Channel>()
        tv.forEach { net -> matches(channels, net).forEach { found[it.url] = it } }
        teams.forEach { team ->
            if (team.length > 3) matches(channels, team).forEach { found[it.url] = it }
        }
        val opts = found.values.toList()

        if (opts.isEmpty()) {
            AlertDialog.Builder(a)
                .setTitle(title)
                .setMessage(
                    (if (tv.isEmpty()) "Todavía no se ha anunciado el canal."
                    else "Lo transmite: ${tv.joinToString(", ")}.") +
                        "\n\nNo encontré ese canal en tus listas. Añade una lista que lo tenga con ☰ y pulsa ⟳."
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(a)
            .setTitle("📺 $title")
            .setItems(opts.map { "${it.name}  ·  ${it.source}" }.toTypedArray()) { _, i ->
                val c = opts[i]
                PlayerQueue.set(opts)
                a.startActivity(
                    Intent(a, PlayerActivity::class.java)
                        .putExtra("url", c.url)
                        .putExtra("name", c.name)
                        .putExtra("ua", c.userAgent)
                        .putExtra("ref", c.referrer)
                )
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }
}
