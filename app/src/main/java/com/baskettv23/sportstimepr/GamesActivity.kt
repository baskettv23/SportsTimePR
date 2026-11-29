package com.baskettv23.sportstimepr

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/** Calendario de juegos (datos públicos del marcador de ESPN). */
class GamesActivity : AppCompatActivity() {

    data class Team(val name: String, val abbr: String, val logo: String?, val color: Int, val score: String, val record: String)
    data class Game(val home: Team, val away: Team, val status: String, val state: String, val time: String, val tv: List<String>)

    private enum class League(val label: String, val path: String) {
        TODOS("⭐ Todos", ""),
        NBA("🏀 NBA", "basketball/nba"),
        NFL("🏈 NFL", "football/nfl"),
        MLB("⚾ MLB", "baseball/mlb"),
        NHL("🏒 NHL", "hockey/nhl"),
        NCAAB("🎓 NCAA Básquet", "basketball/mens-college-basketball"),
        NCAAF("🎓 NCAA Football", "football/college-football"),
        WNBA("🏀 WNBA", "basketball/wnba"),
        MLS("⚽ MLS", "soccer/usa.1"),
        LIGAMX("⚽ Liga MX", "soccer/mex.1"),
        EPL("⚽ Premier League", "soccer/eng.1"),
        LALIGA("⚽ LaLiga", "soccer/esp.1"),
        CHAMPIONS("⚽ Champions", "soccer/uefa.champions")
    }

    private lateinit var t: ThemeColors
    private lateinit var list: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var dayLabel: TextView
    private val io = Executors.newSingleThreadExecutor()
    private val pool = Executors.newFixedThreadPool(4)
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var reqId = 0
    private val autoRefresh = object : Runnable {
        override fun run() {
            if (dayOffset == 0) load(quiet = true)
            handler.postDelayed(this, 30_000)
        }
    }
    private var league = League.NBA
    private var dayOffset = 0
    private var channels: List<Channel> = emptyList()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        t = AppTheme.current(this)
        AppTheme.applyWindow(this, t)
        channels = Repository(this).loadCache()
        val scoresMode = intent.getBooleanExtra("scores", false)
        if (scoresMode) league = League.TODOS

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(t.bg)
            fitsSystemWindows = true
        }

        // Encabezado
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(t.header)
            setPadding(dp(8), dp(12), dp(16), dp(12))
            addView(TextView(this@GamesActivity).apply {
                text = "←"; textSize = 24f; setTextColor(t.headerText)
                setPadding(dp(10), 0, dp(14), 0)
                setOnClickListener { finish() }
            })
            addView(TextView(this@GamesActivity).apply {
                text = if (scoresMode) "📊 Scores" else "🔴 En vivo"; textSize = 22f
                setTypeface(typeface, Typeface.BOLD); setTextColor(t.headerText)
            })
        })

        // Ligas
        val group = ChipGroup(this).apply {
            isSingleSelection = true; isSelectionRequired = true; isSingleLine = true
            setPadding(dp(12), dp(8), dp(12), dp(4))
        }
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        League.values().forEach { l ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = l.label
                isCheckable = true
                isCheckedIconVisible = false
                chipStrokeWidth = 0f
                chipBackgroundColor = ColorStateList(states, intArrayOf(t.accent, t.surface))
                setTextColor(ColorStateList(states, intArrayOf(t.onAccent, Color.WHITE)))
                setOnClickListener { league = l; load() }
            }
            group.addView(chip)
            if (l == league) group.check(chip.id)
        }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(group)
        })

        // Selector de día
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
            addView(arrow("‹") { dayOffset--; load() })
            dayLabel = TextView(this@GamesActivity).apply {
                textSize = 16f; gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { dayOffset = 0; load() }
            }
            addView(dayLabel)
            addView(arrow("›") { dayOffset++; load() })
        })

        loading = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(t.accent)
            visibility = View.GONE
        }
        root.addView(loading)

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(24))
        }
        root.addView(ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(list)
        })

        setContentView(root)
        load()
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(autoRefresh, 30_000)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoRefresh)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
        pool.shutdownNow()
    }

    private fun arrow(s: String, onClick: () -> Unit) = TextView(this).apply {
        text = s; textSize = 30f; setTextColor(t.accent)
        setPadding(dp(16), 0, dp(16), dp(4))
        setOnClickListener { onClick() }
    }

    // ---------- Datos ----------

    /** quiet = true: se refresca el marcador sin borrar la pantalla (cada 30 segundos). */
    private fun load(quiet: Boolean = false) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
        val es = Locale("es")
        val name = when (dayOffset) {
            0 -> "Hoy"; -1 -> "Ayer"; 1 -> "Mañana"
            else -> SimpleDateFormat("EEEE", es).format(cal.time).replaceFirstChar { it.uppercase() }
        }
        dayLabel.text = "$name · ${SimpleDateFormat("d MMM", es).format(cal.time)}"
        val ymd = SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.time)
        val lg = league
        val token = ++reqId

        if (!quiet) {
            list.removeAllViews()
            loading.visibility = View.VISIBLE
        }
        io.execute {
            // Liga -> juegos (en "Todos" se buscan todas las ligas a la vez)
            val res: Result<List<Pair<League, List<Game>>>> = runCatching {
                if (lg == League.TODOS) {
                    val futures = League.values().filter { it != League.TODOS }
                        .map { l -> l to pool.submit<List<Game>> { runCatching { fetch(l, ymd) }.getOrDefault(emptyList()) } }
                    futures.map { (l, f) -> l to f.get() }.filter { it.second.isNotEmpty() }
                } else {
                    listOf(lg to fetch(lg, ymd))
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || token != reqId) return@runOnUiThread
                loading.visibility = View.GONE
                res.onFailure {
                    if (!quiet) message("No se pudieron cargar los juegos.\n${it.message ?: ""}")
                }
                res.onSuccess { groups ->
                    list.removeAllViews()
                    val total = groups.sumOf { it.second.size }
                    if (total == 0) {
                        message(
                            if (lg == League.TODOS) "No hay juegos este día."
                            else "No hay juegos de ${lg.label.substringAfter(' ')} este día."
                        )
                        return@onSuccess
                    }
                    if (lg == League.TODOS) {
                        val live = groups.sumOf { g -> g.second.count { it.state == "in" } }
                        list.addView(TextView(this).apply {
                            text = "$total juegos" + if (live > 0) " · 🔴 $live en vivo" else ""
                            textSize = 13f
                            setTextColor(0xFF9CA3AF.toInt())
                            setPadding(dp(16), dp(4), dp(16), 0)
                        })
                        // Ligas con juegos en vivo primero
                        groups.sortedBy { g -> if (g.second.any { it.state == "in" }) 0 else 1 }
                            .forEach { (l, games) ->
                                list.addView(leagueHeader(l))
                                games.forEach { list.addView(gameCard(it)) }
                            }
                    } else {
                        groups.first().second.forEach { list.addView(gameCard(it)) }
                    }
                    if (dayOffset == 0) list.addView(TextView(this).apply {
                        text = "Se actualiza solo cada 30 segundos"
                        textSize = 11f
                        gravity = Gravity.CENTER
                        setTextColor(0xFF6B7280.toInt())
                        setPadding(0, dp(10), 0, 0)
                    })
                }
            }
        }
    }

    private fun leagueHeader(l: League) = TextView(this).apply {
        text = l.label
        textSize = 17f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(t.accent)
        setPadding(dp(16), dp(16), dp(16), dp(4))
    }

    private fun fetch(lg: League, ymd: String): List<Game> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/${lg.path}/scoreboard?dates=$ymd&limit=200"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", Repository.UA)
        if (conn.responseCode !in 200..299) throw IllegalStateException("Error ${conn.responseCode}")
        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val events = root.optJSONArray("events") ?: return emptyList()

        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val hour = SimpleDateFormat("h:mm a", Locale("es"))

        val out = ArrayList<Game>()
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            val comp = e.getJSONArray("competitions").getJSONObject(0)
            val statusType = (comp.optJSONObject("status") ?: e.getJSONObject("status")).getJSONObject("type")
            val state = statusType.optString("state")
            var home: Team? = null
            var away: Team? = null
            val cs = comp.getJSONArray("competitors")
            for (j in 0 until cs.length()) {
                val c = cs.getJSONObject(j)
                val team = c.getJSONObject("team")
                val rec = c.optJSONArray("records")?.optJSONObject(0)?.optString("summary") ?: ""
                val color = runCatching { Color.parseColor("#" + team.optString("color", "444444")) }.getOrDefault(Color.DKGRAY)
                val tm = Team(
                    name = team.optString("shortDisplayName", team.optString("displayName")),
                    abbr = team.optString("abbreviation"),
                    logo = team.optString("logo").ifBlank { null },
                    color = color,
                    score = c.optString("score", ""),
                    record = rec
                )
                if (c.optString("homeAway") == "home") home = tm else away = tm
            }
            if (home == null || away == null) continue

            val tv = LinkedHashSet<String>()
            val b = comp.optJSONArray("broadcasts")
            if (b != null) {
                for (k in 0 until b.length()) {
                    val names = b.getJSONObject(k).optJSONArray("names")
                    if (names != null) for (m in 0 until names.length()) tv.add(names.getString(m))
                }
            }
            val geo = comp.optJSONArray("geoBroadcasts")
            if (geo != null) {
                for (k in 0 until geo.length()) {
                    val sn = geo.getJSONObject(k).optJSONObject("media")?.optString("shortName") ?: ""
                    if (sn.isNotBlank()) tv.add(sn)
                }
            }

            val time = runCatching { hour.format(iso.parse(e.getString("date"))!!) }.getOrDefault("")
            out.add(Game(home, away, statusType.optString("shortDetail"), state, time, tv.toList()))
        }
        // En vivo primero, luego por empezar, luego terminados
        return out.sortedBy { when (it.state) { "in" -> 0; "pre" -> 1; else -> 2 } }
    }

    // ---------- Interfaz ----------

    private fun message(s: String) {
        list.addView(TextView(this).apply {
            text = s; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(0xFF9CA3AF.toInt())
            setPadding(dp(32), dp(48), dp(32), dp(32))
        })
    }

    private fun gameCard(g: Game): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { setColor(t.surface); cornerRadius = dp(14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(6), dp(12), dp(6)) }
            isClickable = true
            setOnClickListener { showChannels(g) }
        }

        // Estado
        val live = g.state == "in"
        card.addView(TextView(this).apply {
            text = when (g.state) {
                "in" -> "🔴 EN VIVO · ${g.status}"
                "pre" -> "🕒 ${g.time}"
                else -> "✅ ${g.status}"
            }
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (live) 0xFFF87171.toInt() else t.accent)
        })

        val showScore = g.state != "pre"
        val awayWins = showScore && (g.away.score.toIntOrNull() ?: 0) > (g.home.score.toIntOrNull() ?: 0)
        card.addView(teamRow(g.away, showScore, g.state == "post" && awayWins))
        card.addView(teamRow(g.home, showScore, g.state == "post" && !awayWins))

        card.addView(TextView(this).apply {
            text = if (g.tv.isEmpty()) "📺 Canal no anunciado" else "📺 " + g.tv.joinToString(" · ")
            textSize = 13f
            setTextColor(0xFF9CA3AF.toInt())
            setPadding(0, dp(6), 0, 0)
        })
        return card
    }

    private fun teamRow(tm: Team, showScore: Boolean, winner: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(2))
        addView(View(this@GamesActivity).apply {
            setBackgroundColor(tm.color)
            layoutParams = LinearLayout.LayoutParams(dp(4), dp(32)).apply { marginEnd = dp(8) }
        })
        addView(ImageView(this@GamesActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(10) }
            Glide.with(this).load(tm.logo).into(this)
        })
        addView(LinearLayout(this@GamesActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@GamesActivity).apply {
                text = tm.name; textSize = 17f
                setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
            })
            if (tm.record.isNotBlank()) addView(TextView(this@GamesActivity).apply {
                text = tm.record; textSize = 12f; setTextColor(0xFF9CA3AF.toInt())
            })
        })
        if (showScore) addView(TextView(this@GamesActivity).apply {
            text = tm.score; textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (winner) t.accent else Color.WHITE)
        })
    }

    // ---------- Canales que lo transmiten ----------

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Busca en tus listas los canales con el nombre de la cadena (ESPN, TNT, NBA TV…). */
    private fun matches(network: String): List<Channel> {
        val n = norm(network)
        if (n.isEmpty()) return emptyList()
        val rx = Regex("(^| )" + Regex.escape(n) + "( |$)")
        return channels.filter { rx.containsMatchIn(norm(it.name)) }
    }

    private fun showChannels(g: Game) {
        val title = "${g.away.name} @ ${g.home.name}"
        val found = LinkedHashMap<String, Channel>()
        g.tv.forEach { net -> matches(net).forEach { found[it.url] = it } }
        // También canales con el nombre de los equipos
        listOf(g.home.name, g.away.name).forEach { team ->
            if (team.length > 3) matches(team).forEach { found[it.url] = it }
        }
        val opts = found.values.toList()

        if (opts.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(
                    (if (g.tv.isEmpty()) "Todavía no se ha anunciado el canal."
                    else "Lo transmite: ${g.tv.joinToString(", ")}.") +
                        "\n\nNo encontré ese canal en tus listas. Añade una lista que lo tenga en «Listas» y pulsa «Actualizar»."
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("📺 $title")
            .setItems(opts.map { "${it.name}  ·  ${it.source}" }.toTypedArray()) { _, i ->
                val c = opts[i]
                startActivity(
                    Intent(this, PlayerActivity::class.java)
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
