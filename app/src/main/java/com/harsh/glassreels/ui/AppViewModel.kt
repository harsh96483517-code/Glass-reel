package com.harsh.glassreels.ui

import android.app.Application
import android.content.Context
import android.content.IntentSender
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.glassreels.data.FlagStore
import com.harsh.glassreels.data.Flag
import com.harsh.glassreels.data.MediaStoreSource
import com.harsh.glassreels.data.SortMode
import com.harsh.glassreels.data.ThumbLoader
import com.harsh.glassreels.data.VideoCollection
import com.harsh.glassreels.data.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Perm { Unknown, Granted, Partial, Denied }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = FlagStore(app)
    private val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var all by mutableStateOf<List<VideoItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var perm by mutableStateOf(Perm.Unknown)
    var liked by mutableStateOf<Set<Long>>(emptySet()); private set
    var saved by mutableStateOf<Set<Long>>(emptySet()); private set
    var hidden by mutableStateOf<Set<Long>>(emptySet()); private set
    var selection by mutableStateOf<Set<Long>>(emptySet()); private set
    var history by mutableStateOf<List<String>>(emptyList()); private set
    var collections by mutableStateOf<List<VideoCollection>>(emptyList()); private set

    var sort by mutableStateOf(SortMode.entries.getOrElse(prefs.getInt("sort", 0)) { SortMode.Newest }); private set
    var columns by mutableIntStateOf(prefs.getInt("columns", 2).coerceIn(2, 3)); private set
    var listMode by mutableStateOf(prefs.getBoolean("list", false)); private set
    var themeMode by mutableIntStateOf(prefs.getInt("theme", 0)); private set // 0 system, 1 light, 2 dark

    private var pendingDelete: List<Long> = emptyList()

    init {
        liked = store.load(Flag.Like)
        saved = store.load(Flag.Save)
        hidden = store.load(Flag.Hidden)
        history = store.history()
        collections = store.collections()
    }

    /** Videos visible in normal listings: hidden ones are excluded everywhere. */
    val visible: List<VideoItem> get() = all.filter { it.id !in hidden }

    fun refresh() {
        if (perm == Perm.Denied || perm == Perm.Unknown) return
        loading = true
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { MediaStoreSource.query(getApplication()) }
            all = list
            val present = list.mapTo(HashSet()) { it.id }
            selection = selection.filterTo(HashSet()) { it in present } // drop moved/deleted
            loading = false
        }
    }

    // ---- selection
    fun toggleSelect(id: Long) { selection = if (id in selection) selection - id else selection + id }
    fun selectAll(ids: Collection<Long>) { selection = ids.toSet() }
    fun clearSelection() { selection = emptySet() }

    // ---- flags (like / save / hidden). Original files are never touched.
    fun setFlag(ids: Collection<Long>, flag: Flag, on: Boolean) {
        val ids = ids.toList()
        when (flag) {
            Flag.Like -> liked = if (on) liked + ids else liked - ids.toSet()
            Flag.Save -> saved = if (on) saved + ids else saved - ids.toSet()
            Flag.Hidden -> hidden = if (on) hidden + ids else hidden - ids.toSet()
        }
        viewModelScope.launch(Dispatchers.IO) { store.set(ids, flag, on) }
    }

    fun toggleFlag(id: Long, flag: Flag) {
        val has = when (flag) { Flag.Like -> id in liked; Flag.Save -> id in saved; Flag.Hidden -> id in hidden }
        setFlag(listOf(id), flag, !has)
    }

    // ---- delete (MediaStore system confirmation; never silent)
    fun createDeleteRequest(ids: List<Long>): IntentSender? {
        val uris = all.filter { it.id in ids }.map { it.uri }
        if (uris.isEmpty()) return null
        pendingDelete = ids
        return MediaStore.createDeleteRequest(getApplication<Application>().contentResolver, uris).intentSender
    }

    fun onDeleteResult(ok: Boolean) {
        if (ok) {
            val ids = pendingDelete
            all = all.filter { it.id !in ids }
            selection = selection - ids.toSet()
            liked = liked - ids.toSet(); saved = saved - ids.toSet(); hidden = hidden - ids.toSet()
            viewModelScope.launch(Dispatchers.IO) { store.removeEverywhere(ids) }
            collections = store.collections()
        }
        pendingDelete = emptyList()
    }

    // ---- search history
    fun commitSearch(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { store.addHistory(t); history = store.history() }
    }
    fun clearHistory() { viewModelScope.launch(Dispatchers.IO) { store.clearHistory(); history = emptyList() } }

    // ---- collections
    fun createCollection(name: String, ids: Collection<Long> = emptyList()) {
        val n = name.trim(); if (n.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = store.createCollection(n)
            if (ids.isNotEmpty()) store.addToCollection(id, ids)
            collections = store.collections()
        }
    }
    fun addToCollection(cid: Long, ids: Collection<Long>) {
        viewModelScope.launch(Dispatchers.IO) { store.addToCollection(cid, ids); collections = store.collections() }
    }
    fun deleteCollection(cid: Long) {
        viewModelScope.launch(Dispatchers.IO) { store.deleteCollection(cid); collections = store.collections() }
    }
    suspend fun collectionItems(cid: Long): Set<Long> = withContext(Dispatchers.IO) { store.collectionItems(cid) }

    // ---- view prefs
    fun updateSort(s: SortMode) { sort = s; prefs.edit().putInt("sort", s.ordinal).apply() }
    fun toggleColumns() { columns = if (columns == 2) 3 else 2; prefs.edit().putInt("columns", columns).apply() }
    fun toggleList() { listMode = !listMode; prefs.edit().putBoolean("list", listMode).apply() }
    fun updateTheme(mode: Int) { themeMode = mode; prefs.edit().putInt("theme", mode).apply() }
    fun clearThumbCache() = ThumbLoader.clear()
}
