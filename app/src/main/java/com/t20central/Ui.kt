@file:OptIn(ExperimentalMaterial3Api::class)

package com.t20central

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage

val Green = Color(0xFF0B8A47)
val Amber = Color(0xFFD97706)
val Bg = Color(0xFFF3F6F5)
val Ink = Color(0xFF1B1F1E)
val Muted = Color(0xFF6B7471)
val Mono = FontFamily.Monospace

fun photo(id: String) = "https://a.espncdn.com/combiner/i?img=/i/headshots/cricket/players/full/$id.png&w=200&h=200"

// ---------------------------------------------------------------- shared pieces

@Composable
fun App(vm: VM) {
    var tab by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = profile != null) { profile = null }
    Scaffold(containerColor = Bg, bottomBar = {
        if (profile == null) NavigationBar(containerColor = Color.White) {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Filled.Home, null) }, label = { Text("Home") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Filled.Star, null) }, label = { Text("Statistics") })
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val p = profile
            when {
                p != null -> ProfileScreen(vm, p) { profile = null }
                tab == 0 -> HomeScreen(vm) { profile = it }
                else -> StatsScreen(vm) { profile = it }
            }
        }
    }
}

@Composable
fun TopTitle(title: String, sub: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            if (sub != null) Text(sub, fontSize = 11.sp, fontFamily = Mono, color = Green)
        }
        trailing()
    }
}

@Composable
fun Avatar(id: String, name: String, size: Dp) {
    val parts = name.split(" ").filter { it.isNotBlank() }
    val initials = ((parts.firstOrNull()?.take(1) ?: "") + (if (parts.size > 1) parts.last().take(1) else "")).uppercase()
    val ph: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Color(0xFFE6F0EB)), Alignment.Center) {
            Text(initials, color = Green, fontSize = (size.value / 2.8f).sp)
        }
    }
    SubcomposeAsyncImage(
        model = photo(id), contentDescription = name,
        modifier = Modifier.size(size).clip(CircleShape).border(1.5.dp, Green, CircleShape),
        contentScale = ContentScale.Crop,
        loading = { ph() }, error = { ph() },
    )
}

@Composable
fun Tag(t: String, color: Color = Green) {
    Text(
        t, color = color, fontSize = 11.sp, fontFamily = Mono,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.1f)).padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
fun StyleTags(s: Style?, bat: Boolean, bowl: Boolean, role: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (role) Styles.roleGroup(s?.role)?.let { Tag(it, Muted) }
        if (bat) Styles.batTag(s)?.let { Tag(it) }
        if (bowl) Styles.bowlTag(s)?.let { Tag(it, Amber) }
    }
}

@Composable
fun ChipRow(
    options: List<String>, selected: String?, all: String? = "All",
    label: (String) -> String = { it }, onSelect: (String?) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        if (all != null) item { FilterChip(selected == null, { onSelect(null) }, { Text(all) }) }
        items(options) { o -> FilterChip(selected == o, { onSelect(o) }, { Text(label(o)) }) }
    }
}

@Composable
fun Label(t: String) {
    Text(t, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 2.dp))
}

@Composable
fun StyleFilters(vm: VM, bat: Boolean, bowl: Boolean) {
    Column {
        if (bat) {
            Label("Batting hand")
            ChipRow(listOf("Right", "Left"), vm.batHand, label = { "$it-handed" }) { vm.batHand = it }
        }
        if (bowl) {
            Label("Bowling arm")
            ChipRow(listOf("Right", "Left"), vm.bowlArm, label = { "$it arm" }) { vm.bowlArm = it }
            Label("Bowling type")
            ChipRow(listOf("Off spin", "Orthodox", "Wrist spin", "Fast", "Medium"), vm.bowlType) { vm.bowlType = it }
        }
        val active = vm.batHand != null || vm.bowlArm != null || vm.bowlType != null
        if (active && vm.styleDone < vm.styleTotal) {
            Text(
                "Loading playing styles ${vm.styleDone}/${vm.styleTotal} - more players appear as they load",
                fontSize = 11.sp, color = Muted, modifier = Modifier.padding(16.dp, 6.dp)
            )
        }
    }
}

@Composable
fun LoadState(vm: VM, loaded: Boolean, retry: () -> Unit) {
    if (loaded) return
    val e = vm.error
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (e != null) {
            Text(e, color = Color(0xFFB3261E), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = retry) { Text("Retry") }
        } else {
            CircularProgressIndicator(color = Green)
            Spacer(Modifier.height(8.dp))
            Text("Loading ESPN data…", color = Muted, fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------- Home

data class Entry(val id: String, val name: String, val country: String, val runs: String?, val wkts: String?, val key: Double)

fun buildEntries(fd: FormatData?): List<Entry> {
    if (fd == null) return emptyList()
    val bw = fd.bowl.associateBy { it.id }
    val out = LinkedHashMap<String, Entry>()
    for (b in fd.bat) {
        val w = bw[b.id]
        out[b.id] = Entry(b.id, b.name, b.country, b.s("runs"), w?.s("wkts"), maxOf(b.n("runs") ?: 0.0, (w?.n("wkts") ?: 0.0) * 20))
    }
    for (w in fd.bowl) if (w.id !in out) out[w.id] = Entry(w.id, w.name, w.country, null, w.s("wkts"), (w.n("wkts") ?: 0.0) * 20)
    return out.values.sortedByDescending { it.key }
}

@Composable
fun LeaderCard(title: String, color: Color, rows: List<Pair<String, String>>, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(14.dp)) {
        Text(title, fontWeight = FontWeight.Medium, color = Ink)
        Spacer(Modifier.height(6.dp))
        rows.forEachIndexed { i, (n, v) ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = color, fontFamily = Mono, modifier = Modifier.width(18.dp))
                Text(n, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(v, fontFamily = Mono, fontSize = 13.sp, color = Muted)
            }
        }
    }
}

@Composable
fun HomeScreen(vm: VM, open: (String) -> Unit) {
    val f = FORMATS[0]
    val fd = vm.data[f.key]
    var q by remember { mutableStateOf("") }
    var role by remember { mutableStateOf<String?>(null) }
    var showStyle by remember { mutableStateOf(false) }
    val entries = remember(fd) { buildEntries(fd) }
    val list = entries.filter { e ->
        (q.isBlank() || e.name.contains(q, true) || e.country.contains(q, true)) &&
            (role == null || Styles.roleGroup(vm.styles[e.id]?.role) == role) &&
            vm.passes(e.id, true, true)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            TopTitle("T20 CENTRAL", "LIVE ESPN DATA") {
                IconButton(onClick = { vm.load(f, true) }) { Icon(Icons.Filled.Refresh, "Refresh", tint = Green) }
            }
        }
        item {
            OutlinedTextField(
                q, { q = it }, singleLine = true, placeholder = { Text("Search T20 players by name or country") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 8.dp), shape = RoundedCornerShape(16.dp)
            )
        }
        item { ChipRow(listOf("Batter", "Bowler", "All-Rounder", "Keeper"), role, label = { if (it == "Keeper") "Keepers" else "${it}s" }) { role = it } }
        item {
            TextButton(onClick = { showStyle = !showStyle }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(if (showStyle) "Hide playing style filters" else "Playing style filters (batting hand, bowling arm & type)", color = Green)
            }
        }
        if (showStyle) item { StyleFilters(vm, true, true) }
        item { LoadState(vm, fd != null) { vm.load(f, true) } }
        if (fd != null) {
            item {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LeaderCard("Run Leaders", Green, fd.bat.take(4).map { it.name to it.s("runs") }, Modifier.weight(1f))
                    LeaderCard("Wicket Leaders", Amber, fd.bowl.take(4).map { it.name to it.s("wkts") }, Modifier.weight(1f))
                }
            }
            item { Text("T20 Players (${list.size})", fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) }
            items(list, key = { it.id }) { e ->
                val st = vm.styles[e.id]
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color.White)
                        .clickable { open(e.id) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(e.id, e.name, 48.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Text(e.country, fontFamily = Mono, fontSize = 12.sp, color = Muted)
                        }
                        Spacer(Modifier.height(4.dp))
                        StyleTags(st, bat = true, bowl = true, role = true)
                    }
                    val top = if (e.runs != null && e.runs != "-") "${e.runs}R" else "${e.wkts}W"
                    Text(top, color = Green, fontFamily = Mono, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Statistics

private val batSorts = listOf("Top Runs", "Highest Avg", "Strike Rate", "Most 6s")
private val bowlSorts = listOf("Top Wickets", "Best Economy", "Best Avg", "Best Figures")

private fun bbi(r: Rec): Pair<Int, Int> {
    val p = r.v["bbi"]?.split("/") ?: return 0 to 999
    return (p.getOrNull(0)?.toIntOrNull() ?: 0) to (p.getOrNull(1)?.toIntOrNull() ?: 999)
}

@Composable
fun StatsScreen(vm: VM, open: (String) -> Unit) {
    var bowling by remember { mutableStateOf(false) }
    var sort by remember { mutableIntStateOf(0) }
    var country by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val f = vm.fmt
    LaunchedEffect(f) { vm.load(f) }
    val fd = vm.data[f.key]
    val all = (if (bowling) fd?.bowl else fd?.bat).orEmpty()
    val countries = remember(all) { all.map { it.country }.filter { it.isNotBlank() }.distinct().sorted() }
    val c = country?.takeIf { it in countries }
    val base = all.filter { (c == null || it.country == c) && vm.passes(it.id, !bowling, bowling) }
    fun qual(r: Rec) = (r.n("inns") ?: 0.0) >= f.minInns
    val rows = if (!bowling) when (sort) {
        0 -> base.sortedByDescending { it.n("runs") ?: 0.0 }
        1 -> base.filter(::qual).sortedByDescending { it.n("ave") ?: 0.0 }
        2 -> base.filter(::qual).sortedByDescending { it.n("sr") ?: 0.0 }
        else -> base.sortedByDescending { it.n("6s") ?: 0.0 }
    } else when (sort) {
        0 -> base.sortedByDescending { it.n("wkts") ?: 0.0 }
        1 -> base.filter(::qual).sortedBy { it.n("econ") ?: 99.0 }
        2 -> base.filter(::qual).sortedBy { it.n("ave") ?: 999.0 }
        else -> base.sortedWith(compareByDescending<Rec> { bbi(it).first }.thenBy { bbi(it).second })
    }
    val sorts = if (bowling) bowlSorts else batSorts
    val cols = if (bowling) listOf("wkts" to "Wkts", "ave" to "Avg", "econ" to "Eco") else listOf("runs" to "Runs", "ave" to "Avg", "sr" to "SR")

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { TopTitle(if (bowling) "Bowling Statistics" else "Batting Statistics") }
        item {
            Spacer(Modifier.height(10.dp))
            ChipRow(listOf("Batting", "Bowling"), if (bowling) "Bowling" else "Batting", all = null) {
                bowling = it == "Bowling"; sort = 0
            }
        }
        item { Spacer(Modifier.height(8.dp)); ChipRow(FORMATS.map { it.label }, f.label, all = null) { l -> FORMATS.firstOrNull { it.label == l }?.let { vm.fmt = it } } }
        item {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                OutlinedButton(onClick = { menu = true }) { Text(c ?: "All Countries") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("All Countries") }, { country = null; menu = false })
                    countries.forEach { cc -> DropdownMenuItem({ Text(cc) }, { country = cc; menu = false }) }
                }
            }
        }
        item { ChipRow(sorts, sorts[sort], all = null) { s -> s?.let { sort = sorts.indexOf(it) } } }
        item { StyleFilters(vm, !bowling, bowling) }
        item { LoadState(vm, fd != null) { vm.load(f, true) } }
        if (fd != null) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp)) {
                    Text("#", color = Muted, fontSize = 12.sp, modifier = Modifier.width(28.dp))
                    Text("Player (${rows.size})", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    cols.forEach { Text(it.second, color = Muted, fontSize = 12.sp, fontFamily = Mono, modifier = Modifier.width(54.dp)) }
                }
            }
            itemsIndexed(rows, key = { _, r -> r.id }) { i, r ->
                val st = vm.styles[r.id]
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .clickable { open(r.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${i + 1}", color = Green, fontFamily = Mono, modifier = Modifier.width(28.dp))
                    Avatar(r.id, r.name, 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.country, fontFamily = Mono, fontSize = 11.sp, color = Muted)
                            StyleTags(st, !bowling, bowling)
                        }
                    }
                    cols.forEachIndexed { ci, col ->
                        Text(
                            r.s(col.first), fontFamily = Mono, fontSize = 13.sp, modifier = Modifier.width(54.dp),
                            color = if (ci == 0) (if (bowling) Amber else Green) else Ink
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Player profile

@Composable
fun InfoRow(label: String, value: String, color: Color = Ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.width(110.dp))
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
fun StatGrid(items: List<Pair<String, String>>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (l, v) ->
                    Column(Modifier.weight(1f)) {
                        Text(l, fontSize = 12.sp, color = Muted)
                        Text(v, fontSize = 20.sp, fontFamily = Mono, fontWeight = FontWeight.Medium, color = Ink)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: VM, id: String, back: () -> Unit) {
    var f by remember { mutableStateOf(FORMATS[0]) }
    var bowling by remember { mutableStateOf(false) }
    LaunchedEffect(id) { vm.ensureAthlete(id) }
    LaunchedEffect(f) { vm.load(f) }
    val fd = vm.data[f.key]
    val bat = fd?.bat?.firstOrNull { it.id == id }
    val bowl = fd?.bowl?.firstOrNull { it.id == id }
    val anyRec = vm.data.values.firstNotNullOfOrNull { d -> (d.bat + d.bowl).firstOrNull { it.id == id } }
    val det = vm.details[id].orEmpty()
    val name = det["_name"] ?: anyRec?.name ?: "Player"
    val st = vm.styles[id]
    val tried = vm.athleteTried[id] == true
    fun orNA(s: String?) = s ?: if (tried) "Not listed" else "Loading…"

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().background(Color.White).padding(4.dp)) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(id, name, 84.dp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(anyRec?.country ?: "", color = Green, fontFamily = Mono, fontSize = 12.sp)
                    Text(name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(st?.role ?: "", color = Muted, fontSize = 14.sp)
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp)) {
                Text("Playing style", fontWeight = FontWeight.Bold, color = Ink)
                InfoRow("Batting", orNA(st?.bat), Green)
                InfoRow("Bowling", orNA(st?.bowl), Amber)
                val hand = Styles.hand(st)
                val type = Styles.type(st)
                if (hand != null) InfoRow("Batter type", "$hand-handed")
                if (Styles.arm(st) != null && type != null) InfoRow("Bowler type", "${Styles.arm(st)} arm · $type")
            }
        }
        if (det.keys.any { !it.startsWith("_") }) item {
            Column(Modifier.padding(16.dp, 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp)) {
                det.filterKeys { !it.startsWith("_") }.forEach { (k, v) -> InfoRow(k, v) }
            }
        }
        item { Spacer(Modifier.height(4.dp)); ChipRow(FORMATS.map { it.label }, f.label, all = null) { l -> FORMATS.firstOrNull { it.label == l }?.let { f = it } } }
        item { Spacer(Modifier.height(8.dp)); ChipRow(listOf("Batting Stats", "Bowling Stats"), if (bowling) "Bowling Stats" else "Batting Stats", all = null) { bowling = it == "Bowling Stats" } }
        item { LoadState(vm, fd != null) { vm.load(f, true) } }
        if (fd != null) item {
            Column(Modifier.padding(16.dp)) {
                Text((if (bowling) "Bowling" else "Batting") + " Stats (${f.label})", fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
                val r = if (bowling) bowl else bat
                if (r == null) {
                    Text("No ${if (bowling) "bowling" else "batting"} stats listed for this player in ${f.label}.", color = Muted)
                } else if (bowling) {
                    StatGrid(listOf(
                        "Matches" to r.s("mat"), "Innings" to r.s("inns"), "Wickets" to r.s("wkts"),
                        "Average" to r.s("ave"), "Economy" to r.s("econ"), "Strike Rate" to r.s("sr"),
                        "Best" to r.s("bbi"), "4w" to r.s("4"), "5w" to r.s("5"),
                        "Balls" to r.s("balls"), "Runs" to r.s("runs"),
                    ))
                } else {
                    StatGrid(listOf(
                        "Matches" to r.s("mat"), "Innings" to r.s("inns"), "Runs" to r.s("runs"),
                        "Average" to r.s("ave"), "Strike Rate" to r.s("sr"), "High Score" to r.s("hs"),
                        "50s" to r.s("50"), "100s" to r.s("100"), "Not outs" to r.s("no"),
                        "4s" to r.s("4s"), "6s" to r.s("6s"),
                    ))
                }
            }
        }
    }
}
