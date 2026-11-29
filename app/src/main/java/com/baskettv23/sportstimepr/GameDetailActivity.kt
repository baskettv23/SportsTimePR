package com.baskettv23.sportstimepr

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Datos de un juego: marcador por periodo, récords, estadísticas, líderes y últimos juegos. */
class GameDetailActivity : AppCompatActivity() {

    private data class Side(
        val id: String,
        val name: String,
        val abbr: String,
        val logo: String?,
        val color: Int,
        val score: String,
        val records: List<Pair<String, String>>,
        val lines: List<String>
    )

    private lateinit var t: ThemeColors
    private lateinit var body: LinearLayout
    private lateinit var loading: ProgressBar
    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var live = false

    private val tick = object : Runnable {
        override fun run() {
            if (live) load(quiet = true)
            handler.postDelayed(this, 30_000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = AppTheme.current(this)
        AppTheme.applyWindow(this, t)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(t.bg)
            fitsSystemWindows = true
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(t.header)
            setPadding(dp(8), dp(12), dp(16), dp(12))
            addView(TextView(this@GameDetailActivity).apply {
                text = "←"; textSize = 24f; setTextColor(t.headerText)
                setPadding(dp(10), 0, dp(14), 0)
                setOnClickListener { finish() }
            })
            addView(TextView(this@GameDetailActivity).apply {
                text = "${intent.getStringExtra("away") ?: ""} @ ${intent.getStringExtra("home") ?: ""}"
                textSize = 18f
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(t.headerText)
            })
        })
        loading = ProgressBar(this).apply { indeterminateTintList = ColorStateList.valueOf(t.accent) }
        root.addView(loading)
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(32))
        }
        root.addView(ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(body)
        })
        setContentView(root)
        load(quiet = false)
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(tick, 30_000)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    // ---------- Datos ----------

    private fun load(quiet: Boolean) {
        val path = intent.getStringExtra("path") ?: return
        val id = intent.getStringExtra("id") ?: return
        if (!quiet) loading.visibility = View.VISIBLE
        io.execute {
            val res = runCatching {
                val url = "https://site.api.espn.com/apis/site/v2/sports/$path/summary?event=$id"
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", Repository.UA)
                if (conn.responseCode !in 200..299) throw IllegalStateException("Error ${conn.responseCode}")
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                loading.visibility = View.GONE
                res.onFailure {
                    if (!quiet) note("No se pudieron cargar los datos del juego.\n${it.message ?: ""}")
                }
                res.onSuccess { json ->
                    try {
                        render(json)
                    } catch (e: Throwable) {
                        if (!quiet) note("No hay datos para este juego todavía.")
                    }
                }
            }
        }
    }

    private fun color(hex: String?): Int =
        runCatching { Color.parseColor("#" + (hex ?: "444444")) }.getOrDefault(Color.DKGRAY)

    private fun render(json: JSONObject) {
        body.removeAllViews()
        val comp = json.getJSONObject("header").getJSONArray("competitions").getJSONObject(0)
        val statusType = comp.optJSONObject("status")?.optJSONObject("type")
        val state = statusType?.optString("state") ?: ""
        live = state == "in"

        var homeOrNull: Side? = null
        var awayOrNull: Side? = null
        val cs = comp.getJSONArray("competitors")
        for (i in 0 until cs.length()) {
            val c = cs.getJSONObject(i)
            val team = c.getJSONObject("team")
            val logo = team.optJSONArray("logos")?.optJSONObject(0)?.optString("href")
                ?: team.optString("logo").ifBlank { null }
            val recs = ArrayList<Pair<String, String>>()
            c.optJSONArray("record")?.let { arr ->
                for (k in 0 until arr.length()) {
                    val r = arr.getJSONObject(k)
                    val type = when (r.optString("type")) {
                        "total" -> "Total"; "home" -> "En casa"; "road", "away" -> "Visitante"
                        else -> r.optString("type")
                    }
                    recs.add(type to r.optString("summary"))
                }
            }
            val lines = ArrayList<String>()
            c.optJSONArray("linescores")?.let { arr ->
                for (k in 0 until arr.length()) {
                    val o = arr.getJSONObject(k)
                    lines.add(o.optString("displayValue", o.optString("value")))
                }
            }
            val side = Side(
                id = team.optString("id"),
                name = team.optString("displayName"),
                abbr = team.optString("abbreviation"),
                logo = logo,
                color = color(team.optString("color")),
                score = c.optString("score", ""),
                records = recs,
                lines = lines
            )
            if (c.optString("homeAway") == "home") homeOrNull = side else awayOrNull = side
        }
        val home: Side = homeOrNull ?: throw IllegalStateException("sin equipos")
        val away: Side = awayOrNull ?: throw IllegalStateException("sin equipos")

        // ----- Marcador grande -----
        body.addView(scoreboard(away, home, statusType?.optString("detail") ?: "", state))

        // ----- Ver en mis canales -----
        val tv = intent.getStringArrayListExtra("tv") ?: arrayListOf()
        body.addView(MaterialButton(this).apply {
            text = if (tv.isEmpty()) "📺 Buscar en mis canales" else "📺 Ver en mis canales (${tv.joinToString(", ")})"
            backgroundTintList = ColorStateList.valueOf(t.accent)
            setTextColor(t.onAccent)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(4), dp(12), dp(4)) }
            setOnClickListener {
                ChannelFinder.show(this@GameDetailActivity, "${away.name} @ ${home.name}", tv, listOf(away.name, home.name))
            }
        })

        // ----- Marcador por periodo -----
        if (away.lines.isNotEmpty() || home.lines.isNotEmpty()) {
            section("🧮 Marcador por periodo")
            card().apply { addView(lineScore(away, home)) }
        }

        // ----- Récords -----
        if (away.records.isNotEmpty() || home.records.isNotEmpty()) {
            section("📋 Récord de los equipos")
            val c = card()
            c.addView(compareRow("", away.abbr, home.abbr, bold = true))
            val types = (away.records.map { it.first } + home.records.map { it.first }).distinct()
            types.forEach { ty ->
                c.addView(compareRow(
                    ty,
                    away.records.firstOrNull { it.first == ty }?.second ?: "-",
                    home.records.firstOrNull { it.first == ty }?.second ?: "-"
                ))
            }
        }

        // ----- Estadísticas de equipo -----
        val teams = json.optJSONObject("boxscore")?.optJSONArray("teams")
        if (teams != null && teams.length() >= 2) {
            val statsBy = HashMap<String, JSONArray>()
            for (i in 0 until teams.length()) {
                val o = teams.getJSONObject(i)
                val tid = o.optJSONObject("team")?.optString("id") ?: ""
                o.optJSONArray("statistics")?.let { statsBy[tid] = it }
            }
            val sa = statsBy[away.id]
            val sh = statsBy[home.id]
            if (sa != null && sh != null && sa.length() > 0) {
                section("📊 Estadísticas de equipo")
                val c = card()
                c.addView(compareRow("", away.abbr, home.abbr, bold = true))
                val homeMap = HashMap<String, String>()
                for (i in 0 until sh.length()) {
                    val o = sh.getJSONObject(i)
                    homeMap[o.optString("name", o.optString("label"))] = o.optString("displayValue")
                }
                for (i in 0 until sa.length()) {
                    val o = sa.getJSONObject(i)
                    val key = o.optString("name", o.optString("label"))
                    val label = translate(o.optString("label", key))
                    val av = o.optString("displayValue")
                    val hv = homeMap[key] ?: continue
                    c.addView(statBar(label, av, hv, away.color, home.color))
                }
            }
        }

        // ----- Líderes -----
        val leaders = json.optJSONArray("leaders")
        if (leaders != null && leaders.length() > 0) {
            section("⭐ Líderes")
            for (i in 0 until leaders.length()) {
                val tl = leaders.getJSONObject(i)
                val tid = tl.optJSONObject("team")?.optString("id") ?: ""
                val side = if (tid == home.id) home else if (tid == away.id) away else null
                val cats = tl.optJSONArray("leaders") ?: continue
                if (cats.length() == 0) continue
                val c = card()
                c.addView(teamTitle(side?.name ?: tl.optJSONObject("team")?.optString("displayName") ?: "", side?.logo, side?.color ?: t.accent))
                for (k in 0 until cats.length()) {
                    val cat = cats.getJSONObject(k)
                    val top = cat.optJSONArray("leaders")?.optJSONObject(0) ?: continue
                    val ath = top.optJSONObject("athlete")
                    c.addView(leaderRow(
                        translate(cat.optString("displayName")),
                        ath?.optString("displayName") ?: "",
                        ath?.optJSONObject("headshot")?.optString("href"),
                        top.optString("displayValue")
                    ))
                }
            }
        }

        // ----- Últimos 5 juegos -----
        val last = json.optJSONArray("lastFiveGames")
        if (last != null && last.length() > 0) {
            section("🔁 Últimos 5 juegos")
            for (i in 0 until last.length()) {
                val tl = last.getJSONObject(i)
                val tid = tl.optJSONObject("team")?.optString("id") ?: ""
                val side = if (tid == home.id) home else if (tid == away.id) away else null
                val evs = tl.optJSONArray("events") ?: continue
                val c = card()
                c.addView(teamTitle(side?.name ?: tl.optJSONObject("team")?.optString("displayName") ?: "", side?.logo, side?.color ?: t.accent))
                for (k in 0 until evs.length()) {
                    val ev = evs.getJSONObject(k)
                    val result = ev.optString("gameResult")
                    val opp = ev.optJSONObject("opponent")?.optString("abbreviation") ?: ""
                    val at = if (ev.optString("atVs") == "@") "@" else "vs"
                    val badge = when (result) { "W" -> "🟢 G"; "L" -> "🔴 P"; "D", "T" -> "⚪ E"; else -> "•" }
                    c.addView(compareRow("$badge  $at $opp", ev.optString("score"), "", bold = false))
                }
            }
        }

        if (state == "pre" && body.childCount <= 3) {
            note("El juego no ha empezado. Las estadísticas salen cuando arranque.")
        }
        if (live) {
            body.addView(TextView(this).apply {
                text = "🔴 En vivo · se actualiza cada 30 segundos"
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(0xFF6B7280.toInt())
                setPadding(0, dp(14), 0, 0)
            })
        }
    }

    /** Traduce las estadísticas más comunes al español. */
    private fun translate(s: String): String = when (s.trim().lowercase()) {
        "points" -> "Puntos"
        "rebounds" -> "Rebotes"
        "assists" -> "Asistencias"
        "steals" -> "Robos"
        "blocks" -> "Tapones"
        "turnovers" -> "Pérdidas"
        "fg", "field goals" -> "Tiros de campo"
        "field goal %", "fg%" -> "% Tiros de campo"
        "3pt", "3-pt", "three point" -> "Triples"
        "three point %", "3p%", "3pt%" -> "% Triples"
        "ft", "free throws" -> "Tiros libres"
        "free throw %", "ft%" -> "% Tiros libres"
        "offensive rebounds" -> "Rebotes ofensivos"
        "defensive rebounds" -> "Rebotes defensivos"
        "fouls", "personal fouls" -> "Faltas"
        "largest lead" -> "Mayor ventaja"
        "fast break points" -> "Puntos de contraataque"
        "points in paint" -> "Puntos en la pintura"
        "points off turnovers" -> "Puntos tras pérdidas"
        "technical fouls" -> "Faltas técnicas"
        "flagrant fouls" -> "Faltas flagrantes"
        "rating" -> "Valoración"
        "passing yards" -> "Yardas por pase"
        "rushing yards" -> "Yardas por tierra"
        "receiving yards" -> "Yardas recibidas"
        "total yards" -> "Yardas totales"
        "1st downs", "first downs" -> "Primeros downs"
        "possession" -> "Posesión"
        "shots", "shots on goal" -> "Tiros"
        "on goal", "on target" -> "Tiros a puerta"
        "corner kicks" -> "Córners"
        "saves" -> "Atajadas"
        "hits" -> "Hits"
        "runs" -> "Carreras"
        "errors" -> "Errores"
        "home runs" -> "Jonrones"
        "batting average" -> "Promedio de bateo"
        "goals" -> "Goles"
        "shots on net" -> "Tiros a portería"
        "power play goals" -> "Goles en power play"
        "penalty minutes" -> "Minutos de castigo"
        else -> s
    }

    // ---------- Piezas de la interfaz ----------

    private fun note(s: String) {
        body.addView(TextView(this).apply {
            text = s; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(0xFF9CA3AF.toInt())
            setPadding(dp(32), dp(32), dp(32), dp(16))
        })
    }

    private fun section(title: String) {
        body.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(t.accent)
            setPadding(dp(16), dp(18), dp(16), dp(6))
        })
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply { setColor(t.surface); cornerRadius = dp(14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(4), dp(12), dp(4)) }
        }
        body.addView(c)
        return c
    }

    private fun logoView(url: String?, size: Int) = ImageView(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        Glide.with(this).load(url).into(this)
    }

    private fun scoreboard(away: Side, home: Side, detail: String, state: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(8))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun teamCol(s: Side) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(logoView(s.logo, 64))
            addView(TextView(this@GameDetailActivity).apply {
                text = s.name; textSize = 14f; gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
            })
            s.records.firstOrNull()?.let { r ->
                addView(TextView(this@GameDetailActivity).apply {
                    text = r.second; textSize = 12f; setTextColor(0xFF9CA3AF.toInt())
                })
            }
        }
        val showScore = state != "pre"
        row.addView(teamCol(away))
        row.addView(TextView(this).apply {
            text = if (showScore) "${away.score} - ${home.score}" else "VS"
            textSize = 34f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(8), 0)
        })
        row.addView(teamCol(home))
        box.addView(row)
        box.addView(TextView(this).apply {
            text = (if (state == "in") "🔴 EN VIVO · " else "") + detail
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (state == "in") 0xFFF87171.toInt() else t.accent)
            setPadding(0, dp(10), 0, 0)
        })
        return box
    }

    private fun cell(s: String, weight: Float, bold: Boolean, color: Int = Color.WHITE, center: Boolean = true) =
        TextView(this).apply {
            text = s
            textSize = 14f
            gravity = if (center) Gravity.CENTER else Gravity.START
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setTextColor(color)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }

    private fun lineScore(away: Side, home: Side): View {
        val n = maxOf(away.lines.size, home.lines.size)
        val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun row(label: String, values: List<String>, total: String, bold: Boolean, color: Int) =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(4), 0, dp(4))
                addView(cell(label, 1.6f, true, color, center = false))
                for (i in 0 until n) addView(cell(values.getOrElse(i) { "-" }, 1f, bold))
                addView(cell(total, 1.2f, true, t.accent))
            }
        val header = (1..n).map { if (it <= 4) "$it" else "E${it - 4}" }
        table.addView(row("", header, "T", false, 0xFF9CA3AF.toInt()))
        table.addView(row(away.abbr, away.lines, away.score, false, away.color.lighten()))
        table.addView(row(home.abbr, home.lines, home.score, false, home.color.lighten()))
        return table
    }

    /** Aclara colores de equipo muy oscuros para que se lean sobre fondo oscuro. */
    private fun Int.lighten(): Int {
        val r = Color.red(this); val g = Color.green(this); val b = Color.blue(this)
        val lum = 0.299 * r + 0.587 * g + 0.114 * b
        return if (lum < 90) Color.WHITE else this
    }

    private fun compareRow(label: String, a: String, h: String, bold: Boolean = false) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(5), 0, dp(5))
            addView(cell(label, 2f, bold, 0xFFD1D5DB.toInt(), center = false))
            addView(cell(a, 1f, bold))
            addView(cell(h, 1f, bold))
        }

    private fun num(s: String): Double? =
        Regex("-?\\d+(\\.\\d+)?").find(s)?.value?.toDoubleOrNull()

    private fun statBar(label: String, a: String, h: String, ca: Int, ch: Int): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        box.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(cell(a, 1f, true, center = false))
            addView(cell(label, 2f, false, 0xFFD1D5DB.toInt()))
            addView(TextView(this@GameDetailActivity).apply {
                text = h; textSize = 14f; gravity = Gravity.END
                setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        })
        val av = num(a)
        val hv = num(h)
        if (av != null && hv != null && av >= 0 && hv >= 0 && av + hv > 0) {
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6))
                    .apply { topMargin = dp(4) }
            }
            fun piece(w: Double, c: Int) = View(this).apply {
                background = GradientDrawable().apply { setColor(c.lighten()); cornerRadius = dp(3).toFloat() }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w.toFloat())
                    .apply { marginEnd = dp(2) }
            }
            bar.addView(piece(av, ca))
            bar.addView(piece(hv, if (ch == ca) 0xFF9CA3AF.toInt() else ch))
            box.addView(bar)
        }
        return box
    }

    private fun teamTitle(name: String, logo: String?, color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(6))
        addView(logoView(logo, 28))
        addView(TextView(this@GameDetailActivity).apply {
            text = name; textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(color.lighten())
            setPadding(dp(8), 0, 0, 0)
        })
    }

    private fun leaderRow(category: String, player: String, photo: String?, value: String) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(5))
            addView(ImageView(this@GameDetailActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) }
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF2A3344.toInt()) }
                clipToOutline = true
                Glide.with(this).load(photo).circleCrop().into(this)
            })
            addView(LinearLayout(this@GameDetailActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@GameDetailActivity).apply {
                    text = player; textSize = 14f
                    setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
                })
                addView(TextView(this@GameDetailActivity).apply {
                    text = category; textSize = 12f; setTextColor(0xFF9CA3AF.toInt())
                })
            })
            addView(TextView(this@GameDetailActivity).apply {
                text = value; textSize = 13f
                gravity = Gravity.END
                setTextColor(t.accent)
                maxWidth = dp(150)
            })
        }
}
