package com.t20central

data class Format(val key: String, val label: String, val cls: Int, val minInns: Int)

val FORMATS = listOf(
    Format("t20", "Overall T20", 6, 20),
    Format("t20i", "T20I", 3, 20),
    Format("wt20i", "Women's T20I", 10, 10),
)

/** One leaderboard record from ESPN Cricinfo Statsguru. */
data class Rec(val id: String, val name: String, val country: String, val v: Map<String, String>) {
    fun n(k: String): Double? = v[k]?.replace("*", "")?.replace(",", "")?.toDoubleOrNull()
    fun s(k: String): String = v[k]?.takeIf { it.isNotBlank() } ?: "-"
}

data class FormatData(val bat: List<Rec>, val bowl: List<Rec>)

data class Style(val bat: String?, val bowl: String?, val role: String?)

object Styles {
    fun hand(s: Style?): String? {
        val b = s?.bat?.lowercase() ?: return null
        return when {
            b.contains("left") -> "Left"
            b.contains("right") -> "Right"
            else -> null
        }
    }

    fun arm(s: Style?): String? {
        val b = s?.bowl?.lowercase() ?: return null
        return when {
            b.contains("left") -> "Left"
            b.contains("right") -> "Right"
            else -> null
        }
    }

    fun type(s: Style?): String? {
        val b = s?.bowl?.lowercase() ?: return null
        return when {
            listOf("legbreak", "leg break", "leg-break", "googly", "chinaman", "wrist", "unorthodox").any { b.contains(it) } -> "Wrist spin"
            b.contains("orthodox") -> "Orthodox"
            listOf("offbreak", "off break", "off-break", "offspin", "off spin", "off-spin").any { b.contains(it) } -> "Off spin"
            b.contains("fast") -> "Fast"
            b.contains("medium") -> "Medium"
            else -> "Other"
        }
    }

    fun batTag(s: Style?): String? = when (hand(s)) {
        "Left" -> "LHB"
        "Right" -> "RHB"
        else -> null
    }

    fun bowlTag(s: Style?): String? {
        val a = arm(s) ?: return null
        val t = type(s) ?: return null
        return (if (a == "Left") "LA " else "RA ") + t
    }

    fun roleGroup(role: String?): String? {
        val r = role?.lowercase() ?: return null
        return when {
            r.contains("keeper") -> "Keeper"
            r.contains("all") -> "All-Rounder"
            r.contains("bowl") -> "Bowler"
            r.contains("bat") -> "Batter"
            else -> null
        }
    }
}
