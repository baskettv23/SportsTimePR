package com.baskettv23.sportstimepr

import android.app.Activity
import android.content.Context

data class ThemeColors(
    val id: String,
    val name: String,
    val header: Int,
    val accent: Int,
    val onAccent: Int,
    val bg: Int,
    val surface: Int,
    val headerText: Int = accent
)

object AppTheme {

    private fun c(hex: Long) = hex.toInt()

    val PRESETS = listOf(
        ThemeColors("lakers", "Lakers (morado y oro)", c(0xFF552583), c(0xFFFDB927), c(0xFF000000), c(0xFF0B0F17), c(0xFF151B26)),
        ThemeColors("pr", "Puerto Rico 🇵🇷 (azul y rojo)", c(0xFF0050F0), c(0xFFED0000), c(0xFFFFFFFF), c(0xFF0A0F1C), c(0xFF141B2E), c(0xFFFFFFFF)),
        ThemeColors("celtics", "Celtics (verde)", c(0xFF007A33), c(0xFFBA9653), c(0xFF000000), c(0xFF08130D), c(0xFF13201A)),
        ThemeColors("bulls", "Bulls (rojo y negro)", c(0xFFCE1141), c(0xFFFFFFFF), c(0xFF000000), c(0xFF0F0A0B), c(0xFF1C1416)),
        ThemeColors("heat", "Heat (vino y naranja)", c(0xFF98002E), c(0xFFF9A01B), c(0xFF000000), c(0xFF0E0A0B), c(0xFF1D1416)),
        ThemeColors("warriors", "Warriors (azul y amarillo)", c(0xFF1D428A), c(0xFFFFC72C), c(0xFF000000), c(0xFF0A0F1A), c(0xFF141C2C)),
        ThemeColors("yankees", "Yankees (azul marino y plata)", c(0xFF0C2340), c(0xFFC4CED4), c(0xFF000000), c(0xFF070D17), c(0xFF111B2B)),
        ThemeColors("knicks", "Knicks (azul y naranja)", c(0xFF006BB6), c(0xFFF58426), c(0xFF000000), c(0xFF0A1018), c(0xFF141D2A)),
        ThemeColors("oscuro", "Oscuro (gris y celeste)", c(0xFF1F2937), c(0xFF38BDF8), c(0xFF000000), c(0xFF0B0F17), c(0xFF151B26))
    )

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("sportstimepr", Context.MODE_PRIVATE)

    fun current(ctx: Context): ThemeColors {
        val id = prefs(ctx).getString("theme", "lakers")
        return PRESETS.firstOrNull { it.id == id } ?: PRESETS[0]
    }

    fun set(ctx: Context, id: String) {
        prefs(ctx).edit().putString("theme", id).apply()
    }

    @Suppress("DEPRECATION")
    fun applyWindow(a: Activity, t: ThemeColors) {
        a.window.statusBarColor = t.header
        a.window.navigationBarColor = t.bg
        a.window.decorView.setBackgroundColor(t.bg)
    }
}
