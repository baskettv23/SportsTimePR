package com.baskettv23.sportstimepr

enum class Sport(val label: String, val emoji: String, val color: Int) {
    TODOS("Todos", "📺", 0xFF552583.toInt()),
    FAVORITOS("Favoritos", "★", 0xFFFDB927.toInt()),
    NBA("NBA / Baloncesto", "🏀", 0xFFC9082A.toInt()),
    MLB("MLB / Béisbol", "⚾", 0xFF002D72.toInt()),
    NFL("NFL", "🏈", 0xFF013369.toInt()),
    NHL("NHL", "🏒", 0xFF4B5563.toInt()),
    SOCCER("Soccer", "⚽", 0xFF15803D.toInt()),
    TENNIS("Tennis", "🎾", 0xFF84CC16.toInt()),
    FORMULA("Fórmula 1 / Motor", "🏎️", 0xFFE10600.toInt()),
    WWE("WWE / Lucha libre", "🤼", 0xFF9F1239.toInt()),
    UFC("UFC / MMA", "🥋", 0xFFD20A0A.toInt()),
    BOXEO("Boxeo", "🥊", 0xFFB45309.toInt()),
    GOLF("Golf", "⛳", 0xFF047857.toInt()),
    NCAA("NCAA", "🎓", 0xFF1D4ED8.toInt()),
    OTROS("Otros deportes", "🏅", 0xFF7C3AED.toInt());

    companion object {
        fun from(name: String?): Sport =
            values().firstOrNull { it.name == name } ?: OTROS
    }
}

data class Channel(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val userAgent: String?,
    val referrer: String?,
    val category: Sport,
    val source: String,
    val tvgId: String = ""
)

data class M3uList(val name: String, val url: String)
