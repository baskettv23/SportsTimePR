package com.baskettv23.sportstimepr

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var repo: Repository
    private lateinit var adapter: ChannelAdapter
    private lateinit var catAdapter: CategoryAdapter
    private lateinit var chipGroup: ChipGroup
    private lateinit var chipsScroll: View
    private lateinit var progress: LinearProgressIndicator
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var empty: TextView
    private lateinit var search: EditText
    private lateinit var btnUpdate: TextView
    private lateinit var recycler: RecyclerView
    private lateinit var catRecycler: RecyclerView

    private var all: List<Channel> = emptyList()
    private var selected: Sport = Sport.TODOS
    private var tab = TAB_CATS
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repo = Repository(this)

        chipGroup = findViewById(R.id.chipGroup)
        chipsScroll = findViewById(R.id.chipsScroll)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)
        title = findViewById(R.id.appTitle)
        empty = findViewById(R.id.empty)
        search = findViewById(R.id.search)
        btnUpdate = findViewById(R.id.btnUpdate)
        recycler = findViewById(R.id.recycler)
        catRecycler = findViewById(R.id.catRecycler)

        adapter = ChannelAdapter(
            onClick = { play(it) },
            onLongClick = { toggleFav(it) },
            isFav = { repo.isFavorite(it.url) }
        )
        recycler.layoutManager = GridLayoutManager(this, columns())
        recycler.adapter = adapter

        catAdapter = CategoryAdapter { s ->
            selected = s
            showTab(TAB_CHANNELS)
        }
        catRecycler.layoutManager = GridLayoutManager(this, columns())
        catRecycler.adapter = catAdapter

        btnUpdate.setOnClickListener { refresh() }
        findViewById<View>(R.id.btnLists).setOnClickListener { showListsDialog() }
        findViewById<View>(R.id.btnFavs).setOnClickListener {
            selected = Sport.FAVORITOS
            showTab(TAB_CHANNELS)
        }
        findViewById<View>(R.id.btnSearch).setOnClickListener { toggleSearch() }
        search.doAfterTextChanged { if (search.visibility == View.VISIBLE) applyFilter() }

        findViewById<View>(R.id.navCats).setOnClickListener { showTab(TAB_CATS) }
        findViewById<View>(R.id.navChannels).setOnClickListener {
            if (tab != TAB_CHANNELS) selected = Sport.TODOS
            showTab(TAB_CHANNELS)
        }
        findViewById<View>(R.id.navScores).setOnClickListener {
            startActivity(Intent(this, GamesActivity::class.java).putExtra("scores", true))
        }
        findViewById<View>(R.id.navLive).setOnClickListener {
            startActivity(Intent(this, GamesActivity::class.java))
        }
        findViewById<View>(R.id.navSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        all = repo.loadCache()
        updateStatus()
        showTab(TAB_CATS)
        if (all.isEmpty()) refresh()

        CrashLog.showIfAny(this)

        val auto = getSharedPreferences("sportstimepr", MODE_PRIVATE).getBoolean("auto_update", true)
        if (auto && savedInstanceState == null) Updater.check(this, silent = true)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            search.visibility == View.VISIBLE -> toggleSearch()
            tab == TAB_CHANNELS -> showTab(TAB_CATS)
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    /** 2 columnas en el cel, más en tablet o TV. */
    private fun columns(): Int {
        val wDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        return (wDp / 180).toInt().coerceIn(2, 5)
    }

    override fun onResume() {
        super.onResume()
        applyColors()
    }

    // ---------- Pestañas ----------

    private fun showTab(t: Int) {
        tab = t
        val cats = t == TAB_CATS
        catRecycler.visibility = if (cats) View.VISIBLE else View.GONE
        recycler.visibility = if (cats) View.GONE else View.VISIBLE
        chipsScroll.visibility = if (cats) View.GONE else View.VISIBLE
        if (cats && search.visibility == View.VISIBLE) toggleSearch()
        if (cats) buildCategories() else buildChips()
        applyFilter()
        updateTitle()
        styleNav()
    }

    private fun updateTitle() {
        title.text = if (tab == TAB_CATS) "SportsTimePR" else "${selected.emoji} ${selected.label}"
    }

    private fun styleNav() {
        val t = AppTheme.current(this)
        val items = mapOf(R.id.navCats to TAB_CATS, R.id.navChannels to TAB_CHANNELS)
        listOf(R.id.navCats, R.id.navChannels, R.id.navScores, R.id.navLive, R.id.navSettings).forEach { id ->
            val v = findViewById<TextView>(id)
            val on = items[id] == tab
            v.setTextColor(if (on) t.onAccent else 0xFF9CA3AF.toInt())
            v.background = if (on) GradientDrawable().apply {
                setColor(t.accent)
                cornerRadius = dp(18).toFloat()
            } else null
        }
    }

    private fun toggleSearch() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        if (search.visibility == View.VISIBLE) {
            search.setText("")
            search.visibility = View.GONE
            imm.hideSoftInputFromWindow(search.windowToken, 0)
            applyFilter()
        } else {
            if (tab != TAB_CHANNELS) {
                selected = Sport.TODOS
                showTab(TAB_CHANNELS)
            }
            search.visibility = View.VISIBLE
            search.requestFocus()
            imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun applyColors() {
        val t = AppTheme.current(this)
        AppTheme.applyWindow(this, t)
        findViewById<View>(R.id.root).setBackgroundColor(t.bg)
        findViewById<View>(R.id.header).setBackgroundColor(t.header)
        findViewById<View>(R.id.bottomBar).setBackgroundColor(t.surface)
        title.setTextColor(t.headerText)
        listOf(R.id.btnLists, R.id.btnFavs, R.id.btnUpdate, R.id.btnSearch).forEach {
            findViewById<TextView>(it).setTextColor(t.headerText)
        }
        progress.setIndicatorColor(t.accent)
        if (adapter.surfaceColor != t.surface) {
            adapter.surfaceColor = t.surface
            catAdapter.surfaceColor = t.surface
            adapter.notifyDataSetChanged()
            catAdapter.notifyDataSetChanged()
        }
        styleNav()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    // ---------- Botón Actualizar ----------

    private var refreshing = false
    private var refreshAgain = false

    private fun refresh() {
        // Si ya está actualizando, se repite al terminar (para incluir la lista nueva)
        if (refreshing) {
            refreshAgain = true
            Toast.makeText(this, "Se actualizará de nuevo al terminar", Toast.LENGTH_SHORT).show()
            return
        }
        refreshing = true
        progress.visibility = View.VISIBLE
        btnUpdate.isEnabled = false
        btnUpdate.alpha = 0.4f
        io.execute {
            val result = try {
                repo.refresh()
            } catch (e: Throwable) {
                Repository.RefreshResult(repo.loadCache(), listOf("Error: ${e.message ?: e.javaClass.simpleName}"), false)
            }
            runOnUiThread {
                refreshing = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                try {
                    all = result.channels
                    showTab(tab)
                    updateStatus()
                    if (refreshAgain) {
                        refreshAgain = false
                        refresh()
                        return@runOnUiThread
                    }
                    progress.visibility = View.GONE
                    btnUpdate.isEnabled = true
                    btnUpdate.alpha = 1f
                    showSummary(result)
                } catch (e: Throwable) {
                    progress.visibility = View.GONE
                    btnUpdate.isEnabled = true
                    btnUpdate.alpha = 1f
                    Toast.makeText(this, "Error al mostrar canales: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showSummary(r: Repository.RefreshResult) {
        val sb = StringBuilder()
        if (r.updated) {
            sb.append("✅ ${r.channels.size} canales organizados por deporte:\n\n")
        } else {
            sb.append("⚠️ No se pudo actualizar. Se muestran los canales guardados.\n\n")
        }
        val counts = r.channels.groupingBy { it.category }.eachCount()
        Sport.values()
            .filter { it != Sport.TODOS && it != Sport.FAVORITOS }
            .forEach { s ->
                val c = counts[s] ?: 0
                if (c > 0) sb.append("${s.emoji}  ${s.label}: $c\n")
            }
        if (r.errors.isNotEmpty()) {
            sb.append("\nAvisos:\n")
            r.errors.forEach { sb.append("• $it\n") }
        }
        AlertDialog.Builder(this)
            .setTitle("Actualización")
            .setMessage(sb.toString().trim())
            .setPositiveButton("OK", null)
            .show()
    }

    // ---------- Categorías ----------

    private fun buildCategories() {
        val counts = all.groupingBy { it.category }.eachCount()
        val favCount = all.count { repo.isFavorite(it.url) }
        val items = ArrayList<Pair<Sport, Int>>()
        items.add(Sport.TODOS to all.size)
        if (favCount > 0) items.add(Sport.FAVORITOS to favCount)
        Sport.values().filter { it != Sport.TODOS && it != Sport.FAVORITOS }.forEach { s ->
            val n = counts[s] ?: 0
            if (n > 0) items.add(s to n)
        }
        catAdapter.submit(items)
    }

    private fun buildChips() {
        chipGroup.removeAllViews()
        val counts = all.groupingBy { it.category }.eachCount()
        val favCount = all.count { repo.isFavorite(it.url) }

        fun countOf(s: Sport) = when (s) {
            Sport.TODOS -> all.size
            Sport.FAVORITOS -> favCount
            else -> counts[s] ?: 0
        }
        if (selected != Sport.TODOS && countOf(selected) == 0) selected = Sport.TODOS

        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        for (s in Sport.values()) {
            val c = countOf(s)
            if (c == 0 && s != Sport.TODOS) continue
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = "${s.emoji} ${s.label} ($c)"
                isCheckable = true
                isCheckedIconVisible = false
                chipBackgroundColor = ColorStateList(states, intArrayOf(s.color, 0xFF1E2633.toInt()))
                chipStrokeWidth = 0f
                setTextColor(Color.WHITE)
                setOnClickListener {
                    selected = s
                    applyFilter()
                    updateTitle()
                }
            }
            chipGroup.addView(chip)
            if (s == selected) chipGroup.check(chip.id)
        }
    }

    private fun applyFilter() {
        val q = search.text.toString().trim().lowercase()
        var list = when (selected) {
            Sport.TODOS -> all.sortedBy { it.category.ordinal }
            Sport.FAVORITOS -> all.filter { repo.isFavorite(it.url) }
            else -> all.filter { it.category == selected }
        }
        if (q.isNotEmpty()) {
            list = list.filter { it.name.lowercase().contains(q) || it.group.lowercase().contains(q) }
        }
        adapter.submit(list)
        val nothing = if (tab == TAB_CATS) all.isEmpty() else list.isEmpty()
        empty.visibility = if (nothing) View.VISIBLE else View.GONE
        empty.text = if (all.isEmpty())
            "No hay canales todavía.\n\nToca ☰ arriba para añadir tus listas M3U y luego ⟳ para actualizar."
        else "No hay canales aquí."
    }

    private fun updateStatus() {
        val t = repo.lastUpdate
        status.text = if (t == 0L) "Sin actualizar"
        else {
            val f = SimpleDateFormat("d MMM, h:mm a", Locale("es"))
            "${all.size} canales · Actualizado ${f.format(Date(t))}"
        }
    }

    // ---------- Acciones de canal ----------

    private fun play(c: Channel) {
        PlayerQueue.set(adapter.currentItems())
        startActivity(
            Intent(this, PlayerActivity::class.java)
                .putExtra("url", c.url)
                .putExtra("name", c.name)
                .putExtra("ua", c.userAgent)
                .putExtra("ref", c.referrer)
        )
    }

    private fun toggleFav(c: Channel) {
        val added = repo.toggleFavorite(c.url)
        Toast.makeText(
            this,
            if (added) "★ ${c.name} añadido a Favoritos" else "${c.name} quitado de Favoritos",
            Toast.LENGTH_SHORT
        ).show()
        showTab(tab)
    }

    // ---------- Diálogo de listas M3U ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showListsDialog() {
        val pad = dp(20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(8), pad, 0)
        }
        val listsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun render() {
            listsBox.removeAllViews()
            val lists = repo.getLists()
            if (lists.isEmpty()) {
                listsBox.addView(TextView(this).apply {
                    text = "No tienes listas. Añade una abajo."
                    setTextColor(0xFF9CA3AF.toInt())
                })
            }
            lists.forEachIndexed { i, l ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(6), 0, dp(6))
                }
                val tv = TextView(this).apply {
                    text = "${l.name}\n${l.url}"
                    textSize = 13f
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val del = TextView(this).apply {
                    text = "✕"
                    textSize = 20f
                    setTextColor(0xFFF87171.toInt())
                    setPadding(dp(14), dp(6), dp(4), dp(6))
                    setOnClickListener {
                        repo.removeList(i)
                        render()
                    }
                }
                row.addView(tv)
                row.addView(del)
                listsBox.addView(row)
            }
        }
        render()

        val nameIn = EditText(this).apply {
            hint = "Nombre (ej. Mi lista NBA)"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val urlIn = EditText(this).apply {
            hint = "URL de la lista M3U (http…)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        val addBtn = Button(this).apply {
            text = "+ Añadir lista"
            setOnClickListener {
                val url = urlIn.text.toString().trim()
                if (!url.startsWith("http", ignoreCase = true)) {
                    Toast.makeText(this@MainActivity, "Escribe una URL válida (http o https)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val name = nameIn.text.toString().trim().ifBlank { "Lista ${repo.getLists().size + 1}" }
                repo.addList(name, url)
                nameIn.setText("")
                urlIn.setText("")
                render()
            }
        }
        val recBtn = Button(this).apply {
            text = "★ Añadir fuentes gratis de deportes"
            setOnClickListener {
                val n = repo.addRecommended()
                Toast.makeText(
                    this@MainActivity,
                    if (n > 0) "Se añadieron $n fuentes" else "Ya tienes todas las fuentes recomendadas",
                    Toast.LENGTH_SHORT
                ).show()
                render()
            }
        }
        val only = CheckBox(this).apply {
            text = "Mostrar solo canales de deportes"
            isChecked = repo.onlySports
            setOnCheckedChangeListener { _, b -> repo.onlySports = b }
        }

        root.addView(listsBox)
        root.addView(nameIn)
        root.addView(urlIn)
        root.addView(addBtn)
        root.addView(recBtn)
        root.addView(only)

        AlertDialog.Builder(this)
            .setTitle("Listas M3U")
            .setView(ScrollView(this).apply { addView(root) })
            .setPositiveButton("Guardar y actualizar") { _, _ -> refresh() }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    companion object {
        private const val TAB_CATS = 0
        private const val TAB_CHANNELS = 1
    }
}
