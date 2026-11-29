package com.baskettv23.sportstimepr

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {

    private lateinit var root: LinearLayout
    private val prefs by lazy { getSharedPreferences("sportstimepr", MODE_PRIVATE) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(root)
        })
        render()
    }

    private fun render() {
        val t = AppTheme.current(this)
        AppTheme.applyWindow(this, t)
        root.removeAllViews()
        root.setBackgroundColor(t.bg)

        // Encabezado
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(t.header)
            setPadding(dp(8), dp(14), dp(16), dp(14))
            addView(TextView(this@SettingsActivity).apply {
                text = "←"
                textSize = 24f
                setTextColor(t.headerText)
                setPadding(dp(10), 0, dp(14), 0)
                setOnClickListener { finish() }
            })
            addView(TextView(this@SettingsActivity).apply {
                text = "⚙ Ajustes"
                textSize = 22f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(t.headerText)
            })
        })

        // ----- Actualización de la app -----
        section("📲 Actualización de la app", t)
        card(t).apply {
            addView(text("Versión instalada: ${Updater.installedVersionName(this@SettingsActivity)}", 15f, Color.WHITE))
            addView(text("Cada vez que se cambia algo en GitHub, sale una versión nueva. Aquí la bajas e instalas sin desinstalar.", 13f, 0xFF9CA3AF.toInt()))
            addView(button("⟳ Buscar actualización", t).apply {
                setOnClickListener { Updater.check(this@SettingsActivity, silent = false) }
            })
            addView(MaterialSwitch(this@SettingsActivity).apply {
                text = "Avisarme al abrir la app si hay versión nueva"
                setTextColor(Color.WHITE)
                isChecked = prefs.getBoolean("auto_update", true)
                thumbTintList = ColorStateList.valueOf(t.accent)
                setOnCheckedChangeListener { _, b -> prefs.edit().putBoolean("auto_update", b).apply() }
            })
        }

        // ----- Colores -----
        section("🎨 Colores de la app", t)
        val colors = card(t)
        AppTheme.PRESETS.forEach { p ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(10), dp(4), dp(10))
                isClickable = true
                setOnClickListener {
                    AppTheme.set(this@SettingsActivity, p.id)
                    render()
                }
            }
            row.addView(swatch(p.header))
            row.addView(swatch(p.accent))
            row.addView(TextView(this).apply {
                text = p.name
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(dp(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = if (p.id == t.id) "✓" else ""
                textSize = 20f
                setTextColor(t.accent)
            })
            colors.addView(row)
        }

        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, dp(32))
        })
    }

    // ---------- piezas de la interfaz ----------

    private fun section(title: String, t: ThemeColors) {
        root.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(t.accent)
            setPadding(dp(18), dp(20), dp(18), dp(8))
        })
    }

    private fun card(t: ThemeColors): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(t.surface)
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), 0, dp(12), 0) }
        }
        root.addView(c)
        return c
    }

    private fun text(s: String, size: Float, color: Int) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(s: String, t: ThemeColors) = MaterialButton(this).apply {
        text = s
        backgroundTintList = ColorStateList.valueOf(t.accent)
        setTextColor(t.onAccent)
    }

    private fun swatch(color: Int) = View(this).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(dp(1), 0x55FFFFFF)
        }
        layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(6) }
    }
}
