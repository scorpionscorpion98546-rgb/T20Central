package com.t20central

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

fun JSONObject.str(k: String): String? = optString(k, "").takeIf { it.isNotBlank() && it != "null" }

class Repo(private val ctx: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()
    private val ua = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", ua).header("Accept-Language", "en").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            return r.body?.string() ?: throw IOException("Empty response")
        }
    }

    // ---------- Leaderboards (ESPN Cricinfo Statsguru) ----------

    private fun parse(html: String): List<Rec> {
        val doc = Jsoup.parse(html)
        val table = doc.select("table.engineTable").firstOrNull {
            it.select("tr.head").isNotEmpty() && it.select("tr.data1").isNotEmpty()
        } ?: return emptyList()
        val heads = table.select("tr.head th").map { it.text().trim().lowercase() }
        val pi = heads.indexOf("player")
        if (pi < 0) return emptyList()
        val nameRe = Regex("^(.*?)\\s*\\(([^)]*)\\)$")
        val idRe = Regex("/player/(\\d+)")
        return table.select("tr.data1").mapNotNull { tr ->
            val tds = tr.select("td")
            if (tds.size <= pi) return@mapNotNull null
            val cell = tds[pi]
            val href = cell.selectFirst("a")?.attr("href") ?: return@mapNotNull null
            val id = idRe.find(href)?.groupValues?.get(1) ?: return@mapNotNull null
            val txt = cell.text().trim()
            val m = nameRe.find(txt)
            val name = m?.groupValues?.get(1) ?: txt
            val country = (m?.groupValues?.get(2) ?: "").split("/").first().trim()
            val v = HashMap<String, String>()
            heads.forEachIndexed { i, h -> if (h.isNotEmpty() && i < tds.size) v[h] = tds[i].text().trim() }
            Rec(id, name, country, v)
        }
    }

    private fun pages(cls: Int, type: String, max: Int): List<Rec> {
        val out = LinkedHashMap<String, Rec>()
        val order = if (type == "batting") "runs" else "wickets"
        for (p in 1..max) {
            val html = get("https://stats.espncricinfo.com/ci/engine/stats/index.html?class=$cls;page=$p;size=200;template=results;type=$type;orderby=$order")
            val rows = parse(html)
            rows.forEach { out.putIfAbsent(it.id, it) }
            if (rows.size < 200) break
        }
        return out.values.toList()
    }

    private fun toJson(rows: List<Rec>): JSONArray {
        val a = JSONArray()
        rows.forEach { r ->
            a.put(JSONObject().apply {
                put("id", r.id); put("name", r.name); put("country", r.country); put("v", JSONObject(r.v))
            })
        }
        return a
    }

    private fun fromJson(a: JSONArray): List<Rec> = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val vo = o.getJSONObject("v")
        Rec(o.getString("id"), o.getString("name"), o.getString("country"),
            vo.keys().asSequence().associateWith { vo.getString(it) })
    }

    suspend fun loadFormat(f: Format, force: Boolean = false): FormatData = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "fmt_${f.key}.json")
        var cachedAt = 0L
        var cached: FormatData? = null
        try {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                cachedAt = o.getLong("t")
                cached = FormatData(fromJson(o.getJSONArray("bat")), fromJson(o.getJSONArray("bowl")))
            }
        } catch (e: Exception) { cached = null }
        if (cached != null && !force && System.currentTimeMillis() - cachedAt < 12 * 3600_000L) return@withContext cached
        try {
            coroutineScope {
                val b = async { pages(f.cls, "batting", 5) }
                val w = async { pages(f.cls, "bowling", 4) }
                val fd = FormatData(b.await(), w.await())
                if (fd.bat.isEmpty() && fd.bowl.isEmpty()) throw IOException("No data returned")
                try {
                    file.writeText(JSONObject().apply {
                        put("t", System.currentTimeMillis()); put("bat", toJson(fd.bat)); put("bowl", toJson(fd.bowl))
                    }.toString())
                } catch (e: Exception) { }
                fd
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached ?: throw e
        }
    }

    // ---------- Player details + playing style (ESPN athlete API) ----------

    fun fetchAthlete(id: String): JSONObject? {
        val urls = listOf(
            "https://new.core.espnuk.org/v2/sports/cricket/athletes/$id",
            "http://new.core.espnuk.org/v2/sports/cricket/athletes/$id",
            "https://site.web.api.espn.com/apis/common/v3/sports/cricket/athletes/$id",
        )
        for (u in urls) {
            try {
                val j = JSONObject(get(u))
                return j.optJSONObject("athlete") ?: j
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { }
        }
        return null
    }

    fun styleOf(a: JSONObject): Style {
        fun list(key: String): String? {
            val arr = a.optJSONArray(key) ?: return null
            val parts = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i)
                o?.str("description") ?: o?.str("type") ?: o?.str("shortDescription")
                    ?: arr.optString(i, "").takeIf { it.isNotBlank() && it != "null" && !it.startsWith("{") }
            }
            return parts.joinToString(", ").ifBlank { null }
        }
        val pos = a.optJSONObject("position")
        val role = pos?.str("displayName") ?: pos?.str("name") ?: a.str("playingRole")
        return Style(
            list("battingStyles") ?: a.str("battingStyle"),
            list("bowlingStyles") ?: a.str("bowlingStyle"),
            role,
        )
    }

    fun details(a: JSONObject): Map<String, String> {
        val m = linkedMapOf<String, String>()
        (a.str("fullName") ?: a.str("displayName"))?.let { m["_name"] = it }
        val dob = a.str("displayDOB") ?: a.str("dateOfBirth")?.take(10)
        val age = a.str("age")
        if (dob != null) m["Born"] = if (age != null) "$dob · $age yrs" else dob
        val bp = a.optJSONObject("birthPlace")
        val place = bp?.str("displayText")
            ?: listOfNotNull(bp?.str("city"), bp?.str("state"), bp?.str("country")).joinToString(", ").ifBlank { null }
        if (place != null) m["Birth place"] = place
        a.str("displayHeight")?.let { m["Height"] = it }
        return m
    }

    fun loadStyles(): Map<String, Style> {
        val f = File(ctx.filesDir, "styles.json")
        if (!f.exists()) return emptyMap()
        return try {
            val o = JSONObject(f.readText())
            o.keys().asSequence().associateWith { k ->
                val s = o.getJSONObject(k)
                Style(s.str("b"), s.str("w"), s.str("r"))
            }
        } catch (e: Exception) { emptyMap() }
    }

    fun saveStyles(m: Map<String, Style>) {
        try {
            val o = JSONObject()
            m.forEach { (k, s) ->
                val so = JSONObject()
                s.bat?.let { so.put("b", it) }
                s.bowl?.let { so.put("w", it) }
                s.role?.let { so.put("r", it) }
                o.put(k, so)
            }
            File(ctx.filesDir, "styles.json").writeText(o.toString())
        } catch (e: Exception) { }
    }
}
