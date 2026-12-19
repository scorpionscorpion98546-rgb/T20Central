package com.t20central

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class VM(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app)

    val data = mutableStateMapOf<String, FormatData>()
    val styles = mutableStateMapOf<String, Style>()
    val details = mutableStateMapOf<String, Map<String, String>>()
    val athleteTried = mutableStateMapOf<String, Boolean>()

    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var fmt by mutableStateOf(FORMATS[0])

    // Playing-style filters (null = no filter)
    var batHand by mutableStateOf<String?>(null)
    var bowlArm by mutableStateOf<String?>(null)
    var bowlType by mutableStateOf<String?>(null)

    var styleDone by mutableIntStateOf(0)
    var styleTotal by mutableIntStateOf(0)

    private val loadingKeys = mutableSetOf<String>()
    private val tried = mutableSetOf<String>()
    private var lastSave = 0

    init {
        styles.putAll(repo.loadStyles())
        load(FORMATS[0])
    }

    fun load(f: Format, force: Boolean = false) {
        if (!loadingKeys.add(f.key)) return
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val fd = repo.loadFormat(f, force)
                data[f.key] = fd
                prefetch(fd)
            } catch (e: Exception) {
                error = "Couldn't load ${f.label}: ${e.message ?: "network error"}"
            } finally {
                loadingKeys.remove(f.key)
                loading = loadingKeys.isNotEmpty()
            }
        }
    }

    /** Fetch playing style for every listed player in the background (6 at a time) and cache it on disk. */
    private fun prefetch(fd: FormatData) {
        val ids = (fd.bat + fd.bowl).map { it.id }.distinct().filter { it !in styles && tried.add(it) }
        if (ids.isEmpty()) return
        styleTotal += ids.size
        viewModelScope.launch {
            val sem = Semaphore(6)
            ids.map { id ->
                launch {
                    sem.withPermit {
                        val j = withContext(Dispatchers.IO) { try { repo.fetchAthlete(id) } catch (e: Exception) { null } }
                        if (j != null) {
                            val s = repo.styleOf(j)
                            if (s.bat != null || s.bowl != null || s.role != null) styles[id] = s
                        }
                        styleDone++
                        if (styleDone - lastSave >= 50) {
                            lastSave = styleDone
                            repo.saveStyles(styles.toMap())
                        }
                    }
                }
            }.joinAll()
            repo.saveStyles(styles.toMap())
        }
    }

    fun ensureAthlete(id: String) {
        if (athleteTried[id] == true) return
        viewModelScope.launch {
            val j = withContext(Dispatchers.IO) { try { repo.fetchAthlete(id) } catch (e: Exception) { null } }
            if (j != null) {
                details[id] = repo.details(j)
                val s = repo.styleOf(j)
                if (s.bat != null || s.bowl != null || s.role != null) {
                    styles[id] = s
                    repo.saveStyles(styles.toMap())
                }
            }
            athleteTried[id] = true
        }
    }

    fun passes(id: String, bat: Boolean, bowl: Boolean): Boolean {
        if (bat && batHand != null && Styles.hand(styles[id]) != batHand) return false
        if (bowl && bowlArm != null && Styles.arm(styles[id]) != bowlArm) return false
        if (bowl && bowlType != null && Styles.type(styles[id]) != bowlType) return false
        return true
    }
}
