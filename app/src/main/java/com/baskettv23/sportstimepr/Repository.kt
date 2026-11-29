package com.baskettv23.sportstimepr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Repository(ctx: Context) {

    data class RefreshResult(
        val channels: List<Channel>,
        val errors: List<String>,
        val updated: Boolean
    )

    private val appCtx = ctx.applicationContext
    private val prefs = appCtx.getSharedPreferences("sportstimepr", Context.MODE_PRIVATE)
    private val cacheFile = File(appCtx.filesDir, "channels.json")
    private val favs: MutableSet<String> =
        HashSet(prefs.getStringSet("favorites", emptySet()) ?: emptySet())

    // ---------- Listas M3U ----------

    fun getLists(): List<M3uList> {
        val raw = prefs.getString("lists", null) ?: return DEFAULT_LISTS
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                M3uList(o.optString("name", "Lista"), o.getString("url"))
            }
        } catch (e: Exception) {
            DEFAULT_LISTS
        }
    }

    private fun saveLists(lists: List<M3uList>) {
        val arr = JSONArray()
        lists.forEach { arr.put(JSONObject().put("name", it.name).put("url", it.url)) }
        prefs.edit().putString("lists", arr.toString()).apply()
    }

    fun addList(name: String, url: String) = saveLists(getLists() + M3uList(name, url))

    /** Añade las fuentes recomendadas que falten. Devuelve cuántas se añadieron. */
    fun addRecommended(): Int {
        val current = getLists()
        val missing = RECOMMENDED.filter { r -> current.none { it.url == r.url } }
        if (missing.isNotEmpty()) saveLists(current + missing)
        return missing.size
    }

    fun removeList(index: Int) = saveLists(getLists().filterIndexed { i, _ -> i != index })

    var onlySports: Boolean
        get() = prefs.getBoolean("only_sports", true)
        set(v) { prefs.edit().putBoolean("only_sports", v).apply() }

    val lastUpdate: Long get() = prefs.getLong("last_update", 0L)

    // ---------- Favoritos ----------

    fun isFavorite(url: String) = favs.contains(url)

    fun toggleFavorite(url: String): Boolean {
        val now = if (favs.contains(url)) { favs.remove(url); false } else { favs.add(url); true }
        prefs.edit().putStringSet("favorites", HashSet(favs)).apply()
        return now
    }

    // ---------- Actualizar ----------

    fun refresh(): RefreshResult {
        val lists = getLists()
        val errors = mutableListOf<String>()
        val result = ArrayList<Channel>()
        val seen = HashSet<String>()
        val sportsOnly = onlySports
        for (l in lists) {
            try {
                val conn = open(l.url)
                val parsed = try {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).useLines {
                        M3uParser.parseLines(it, l.name, sportsOnly)
                    }
                } finally {
                    conn.disconnect()
                }
                if (parsed.isEmpty()) errors.add("${l.name}: no se encontraron canales de deportes")
                parsed.forEach { if (seen.add(it.url)) result.add(it) }
            } catch (e: OutOfMemoryError) {
                errors.add("${l.name}: la lista es demasiado grande")
            } catch (e: Throwable) {
                errors.add("${l.name}: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        // Si todo falló (sin internet, etc.) se conserva lo que había
        if (result.isEmpty() && lists.isNotEmpty()) return RefreshResult(loadCache(), errors, false)
        try {
            saveCache(result)
        } catch (e: Throwable) {
            errors.add("No se pudo guardar la lista en el teléfono: ${e.message}")
        }
        prefs.edit().putLong("last_update", System.currentTimeMillis()).apply()
        return RefreshResult(result, errors, true)
    }

    /** Abre la conexión siguiendo redirecciones. */
    private fun open(start: String): HttpURLConnection {
        var url = start
        repeat(6) {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = 40000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", UA)
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw IOException("redirección sin destino")
                url = URL(URL(url), loc).toString()
                conn.disconnect()
                return@repeat
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IOException("error HTTP $code")
            }
            return conn
        }
        throw IOException("demasiadas redirecciones")
    }

    // ---------- Caché ----------

    private fun saveCache(list: List<Channel>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("n", it.name).put("u", it.url).put("l", it.logo ?: "")
                .put("g", it.group).put("ua", it.userAgent ?: "").put("r", it.referrer ?: "")
                .put("c", it.category.name).put("s", it.source).put("t", it.tvgId))
        }
        val tmp = File(cacheFile.parentFile, "channels.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(cacheFile)) {
            cacheFile.delete()
            tmp.renameTo(cacheFile)
        }
    }

    fun loadCache(): List<Channel> {
        if (!cacheFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(cacheFile.readText())
            val sportsOnly = onlySports
            (0 until arr.length()).mapNotNull {
                val o = arr.getJSONObject(it)
                val name = o.optString("n")
                val url = o.optString("u")
                val group = o.optString("g")
                // Se vuelve a clasificar con las reglas actuales (quita episodios, películas…)
                if (SportClassifier.isVod(group, name, url)) return@mapNotNull null
                val tvgId = o.optString("t")
                val cat = SportClassifier.classify(group, name, tvgId)
                if (cat == null && sportsOnly) return@mapNotNull null
                Channel(
                    name = name,
                    url = url,
                    logo = o.optString("l").ifBlank { null },
                    group = group,
                    userAgent = o.optString("ua").ifBlank { null },
                    referrer = o.optString("r").ifBlank { null },
                    category = cat ?: Sport.from(o.optString("c")),
                    source = o.optString("s"),
                    tvgId = tvgId
                )
            }
        } catch (e: Throwable) {
            emptyList()
        }
    }

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

        // Fuentes públicas y gratuitas. La app deja solo los canales de deportes.
        val RECOMMENDED = listOf(
            M3uList("iptv-org Deportes (mundo)", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
            M3uList("Free-TV (Pluto, Samsung TV Plus, Roku, Plex)", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"),
            M3uList("Puerto Rico", "https://iptv-org.github.io/iptv/countries/pr.m3u"),
            M3uList("Estados Unidos", "https://iptv-org.github.io/iptv/countries/us.m3u"),
            M3uList("México", "https://iptv-org.github.io/iptv/countries/mx.m3u"),
            M3uList("República Dominicana", "https://iptv-org.github.io/iptv/countries/do.m3u"),
            M3uList("España", "https://iptv-org.github.io/iptv/countries/es.m3u"),
            M3uList("Argentina", "https://iptv-org.github.io/iptv/countries/ar.m3u"),
            M3uList("Colombia", "https://iptv-org.github.io/iptv/countries/co.m3u"),
            M3uList("Reino Unido", "https://iptv-org.github.io/iptv/countries/uk.m3u")
        )
        val DEFAULT_LISTS = RECOMMENDED
    }
}
