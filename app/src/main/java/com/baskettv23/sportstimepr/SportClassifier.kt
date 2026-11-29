package com.baskettv23.sportstimepr

import java.text.Normalizer

/**
 * Decide a qué deporte pertenece un canal mirando su grupo (group-title),
 * su nombre y su tvg-id. Devuelve null si no parece un canal de deportes.
 */
object SportClassifier {

    private val accents = Regex("\\p{Mn}+")

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(accents, "").lowercase()

    private fun kw(vararg words: String): Regex {
        val alt = words.joinToString("|") { Regex.escape(it) }
        return Regex("(?<![a-z0-9])($alt)(?![a-z0-9])")
    }

    // El orden importa: de lo más específico a lo más general.
    private val rules: List<Pair<Sport, Regex>> = listOf(
        Sport.NBA to kw("nba", "wnba", "nba tv", "league pass", "basketball", "basquet",
            "basquetbol", "baloncesto", "bsn", "euroleague", "acb", "fiba", "sport basket", "basket tv"),
        Sport.NHL to kw("nhl", "hockey"),
        Sport.MLB to kw("mlb", "mlb network", "baseball", "beisbol", "lidom", "lbprc",
            "lmp", "lmb", "serie del caribe", "pelota invernal"),
        Sport.NFL to kw("nfl", "nfl network", "redzone", "red zone", "american football",
            "futbol americano", "super bowl"),
        Sport.NCAA to kw("ncaa", "college", "sec network", "acc network", "big ten", "btn",
            "pac-12", "pac 12", "longhorn"),
        Sport.TENNIS to kw("tennis", "tenis", "atp", "wta", "wimbledon", "roland garros",
            "tennis channel"),
        Sport.FORMULA to kw("formula 1", "formula1", "formula uno", "f1", "formula",
            "motogp", "moto gp", "nascar", "indycar", "indy car", "motorsport",
            "motorsports", "racing", "rally", "wrc", "speed"),
        Sport.WWE to kw("wwe", "wwe network", "raw", "smackdown", "nxt", "aew", "tna",
            "impact wrestling", "wrestling", "lucha", "lucha libre", "aaa", "cmll", "roh"),
        Sport.UFC to kw("ufc", "ufc fight pass", "mma", "bellator", "pfl", "one championship",
            "one fc", "kickboxing", "fight network", "fighting", "fight"),
        Sport.BOXEO to kw("boxing", "boxeo", "box", "top rank", "golden boy", "matchroom",
            "showtime boxing", "pbc", "premier boxing"),
        Sport.GOLF to kw("golf", "pga", "lpga"),
        Sport.SOCCER to kw("soccer", "futbol", "football", "liga", "laliga", "premier league",
            "epl", "champions", "uefa", "fifa", "mls", "liga mx", "serie a", "bundesliga",
            "ligue 1", "eredivisie", "copa", "libertadores", "concacaf", "bein", "tudn",
            "gol", "goltv", "gol tv", "real madrid", "barca", "barcelona tv")
    )

    private val generic = kw("sport", "sports", "deporte", "deportes", "deportivo",
        "espn", "fox sports", "fs1", "fs2", "tnt sports", "sky sports", "eurosport",
        "tyc", "dazn", "olympic", "olympics", "olimpico", "cricket", "rugby", "voleibol",
        "volleyball", "ciclismo", "cycling", "atletismo", "athletics", "win sports",
        "directv sports", "claro sports", "bally", "nesn", "yes network", "sportsnet",
        "tsn", "willow", "arena sport", "movistar deportes", "vix", "telemundo deportes",
        "univision deportes", "wapa deportes", "cbs sports", "nbc sports", "peacock")

    private fun specific(text: String): Sport? {
        if (text.isBlank()) return null
        for ((sport, rx) in rules) if (rx.containsMatchIn(text)) return sport
        return null
    }

    private val episode = Regex(
        "(?<![a-z0-9])(s\\d{1,2}\\s?e\\d{1,3}|s\\d{1,2}\\s*[-:]\\s*\\d{1,3}|s0\\d|\\d{1,2}x\\d{2}|temporada|capitulo|episodio|episode|season|ep\\s?\\d{1,3})(?![a-z0-9])"
    )
    private val vodGroup = Regex(
        "(?<![a-z0-9])(series?|peliculas?|movies?|films?|vod|novelas?|cine|estrenos|docuseries)(?![a-z0-9])"
    )

    /** true si parece un episodio de serie o una película (no un canal en vivo). */
    fun isVod(group: String, name: String, url: String): Boolean {
        val n = norm(name)
        val g = norm(group)
        val u = url.lowercase().substringBefore('?')
        return episode.containsMatchIn(n) ||
            vodGroup.containsMatchIn(g) ||
            u.contains("/series/") || u.contains("/movie/") || u.contains("/movies/") ||
            u.endsWith(".mkv") || u.endsWith(".avi") || u.endsWith(".mp4") ||
            u.endsWith(".mov") || u.endsWith(".m4v") || u.endsWith(".wmv")
    }

    fun classify(group: String, name: String, tvgId: String): Sport? {
        val g = norm(group)
        val n = norm(name)
        val i = norm(tvgId.replace('.', ' ').replace('_', ' '))
        // Primero el grupo de la lista, luego el nombre, luego el id
        specific(g)?.let { return it }
        specific(n)?.let { return it }
        specific(i)?.let { return it }
        if (generic.containsMatchIn("$g $n $i")) return Sport.OTROS
        return null
    }
}
