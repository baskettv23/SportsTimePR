package com.baskettv23.sportstimepr

object M3uParser {

    private val attrRegex = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")

    /** Busca la coma que separa los atributos del nombre (fuera de comillas). */
    private fun nameComma(line: String): Int {
        var inQuote = false
        for (idx in line.indices) {
            val c = line[idx]
            if (c == '"') inQuote = !inQuote
            else if (c == ',' && !inQuote) return idx
        }
        return -1
    }

    fun parse(text: String, source: String, onlySports: Boolean): List<Channel> =
        parseLines(text.lineSequence(), source, onlySports)

    fun parseLines(lines: Sequence<String>, source: String, onlySports: Boolean): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo: String? = null
        var group = ""
        var tvgId = ""
        var ua: String? = null
        var ref: String? = null

        for (raw in lines) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val comma = nameComma(line)
                    name = if (comma >= 0) line.substring(comma + 1).trim() else null
                    if (name.isNullOrBlank()) name = attrs["tvg-name"]
                    logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    group = attrs["group-title"] ?: ""
                    tvgId = attrs["tvg-id"] ?: ""
                    ua = attrs["user-agent"] ?: attrs["http-user-agent"]
                    ref = attrs["referrer"] ?: attrs["http-referrer"] ?: attrs["referer"]
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    if (group.isBlank()) group = line.substringAfter(':').trim()
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':')
                    val key = opt.substringBefore('=').trim().lowercase()
                    val value = opt.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent" -> ua = value
                        "http-referrer", "http-referer" -> ref = value
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    var url = line
                    // Formato url|User-Agent=...&Referer=...
                    if (url.contains('|')) {
                        val parts = url.split('|', limit = 2)
                        url = parts[0]
                        parts[1].split('&').forEach { kv ->
                            val k = kv.substringBefore('=').trim().lowercase()
                            val v = kv.substringAfter('=', "").trim()
                            if (k == "user-agent") ua = v
                            if (k == "referer" || k == "referrer") ref = v
                        }
                    }
                    val lower = url.lowercase()
                    if (lower.startsWith("http") || lower.startsWith("rtsp") || lower.startsWith("rtmp")) {
                        val n = name?.takeIf { it.isNotBlank() } ?: url.substringAfterLast('/')
                        val vod = SportClassifier.isVod(group, n, url)
                        val cat = if (vod) null else SportClassifier.classify(group, n, tvgId)
                        if (cat != null || !onlySports) {
                            out.add(Channel(n, url, logo, group, ua, ref, cat ?: Sport.OTROS, source, tvgId))
                        }
                    }
                    name = null; logo = null; group = ""; tvgId = ""; ua = null; ref = null
                }
            }
        }
        return out
    }
}
