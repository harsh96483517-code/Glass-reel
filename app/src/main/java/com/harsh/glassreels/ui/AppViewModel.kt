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
import com.harsh.glassreels.data.AuthManager
import com.harsh.glassreels.data.FlagStore
import com.harsh.glassreels.data.Flag
import com.harsh.glassreels.data.MediaStoreSource
import com.harsh.glassreels.data.UpdateInfo
import com.harsh.glassreels.data.Updater
import com.harsh.glassreels.data.SortMode
import com.harsh.glassreels.data.ThumbLoader
import com.harsh.glassreels.data.VideoCollection
import com.harsh.glassreels.data.VideoItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Perm { Unknown, Granted, Partial, Denied }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = FlagStore(app)
    private val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    val auth = AuthManager(app)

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

    var reelFolders by mutableStateOf<Set<String>>(prefs.getStringSet("reelFolders", emptySet())?.toSet() ?: emptySet()); private set
    var reelShuffle by mutableStateOf(prefs.getBoolean("reelShuffle", true)); private set
    var reelMuted by mutableStateOf(prefs.getBoolean("reelMuted", false)); private set

    var hiddenFolders by mutableStateOf<Set<String>>(prefs.getStringSet("hiddenFolders", emptySet())?.toSet() ?: emptySet()); private set
    var accent by mutableIntStateOf(prefs.getInt("accent", 0)); private set
    var glassIntensity by androidx.compose.runtime.mutableFloatStateOf(prefs.getFloat("glass", 0.5f)); private set
    var reduceMotion by mutableStateOf(prefs.getBoolean("reduceMotion", false)); private set
    var reelAutoplay by mutableStateOf(prefs.getBoolean("reelAutoplay", true)); private set
    var rememberPos by mutableStateOf(prefs.getBoolean("rememberPos", true)); private set
    var appLock by mutableStateOf(prefs.getBoolean("appLock", false)); private set
    var reelFill by mutableStateOf(prefs.getBoolean("reelFill", true)); private set       // crop video to fill the whole screen
    var autoUpdate by mutableStateOf(prefs.getBoolean("autoUpdate", true)); private set
    var update by mutableStateOf<UpdateInfo?>(null); private set
    var updateDialog by mutableStateOf(false); private set
    var updateStatus by mutableStateOf<String?>(null); private set
    var updateProgress by androidx.compose.runtime.mutableFloatStateOf(-1f); private set  // -1 = not downloading
    private var checking = false
    var subOn by mutableStateOf(prefs.getBoolean("subOn", true)); private set
    var subSize by androidx.compose.runtime.mutableFloatStateOf(prefs.getFloat("subSize", 18f)); private set
    var subColor by mutableIntStateOf(prefs.getInt("subColor", 0xFFFFFFFF.toInt())); private set
    var subBg by androidx.compose.runtime.mutableFloatStateOf(prefs.getFloat("subBg", 0.5f)); private set
    var subPos by mutableIntStateOf(prefs.getInt("subPos", 2)); private set          // 0 top, 1 center, 2 bottom
    var bgAudio by mutableStateOf(prefs.getBoolean("bgAudio", false)); private set    // keep playing as audio in the background
    var autoPip by mutableStateOf(prefs.getBoolean("autoPip", true)); private set    // float the video when leaving the app
    var autoLockSec by mutableIntStateOf(prefs.getInt("autoLockSec", 0)); private set

    private var pendingDelete: List<Long> = emptyList()

    /** Likes / saves / hidden are read from SQLite off the main thread (cold start used to block on 5 queries). */
    private val flagsReady = CompletableDeferred<Unit>()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val flags = store.loadAll()
            liked = flags.getValue(Flag.Like)
            saved = flags.getValue(Flag.Save)
            hidden = flags.getValue(Flag.Hidden)
            history = store.history()
            collections = store.collections()
            flagsReady.complete(Unit)
        }
    }

    /** Videos visible in normal listings: hidden ones are excluded everywhere. */
    val visible: List<VideoItem> get() = all.filter { it.id !in hidden }

    fun refresh() {
        if (perm == Perm.Denied || perm == Perm.Unknown) return
        loading = true
        refreshJob?.cancel()          // two refresh requests (resume + permission result) never run side by side
        refreshJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { MediaStoreSource.query(getApplication()) }
            flagsReady.await()        // the hidden set must be known before any video is shown (no flash of hidden videos)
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

    // ---- reels preferences
    fun updateReelFolders(s: Set<String>) { reelFolders = s; prefs.edit().putStringSet("reelFolders", s).apply() }
    fun toggleReelShuffle() { reelShuffle = !reelShuffle; prefs.edit().putBoolean("reelShuffle", reelShuffle).apply() }
    fun updateReelMuted(m: Boolean) { reelMuted = m; prefs.edit().putBoolean("reelMuted", m).apply() }

    /** Resume position, only remembered for videos longer than 2 minutes. */
    fun savedPosition(id: Long): Long = if (rememberPos) prefs.getLong("pos_$id", 0L) else 0L
    fun savePosition(id: Long, pos: Long, dur: Long) {
        if (!rememberPos) return
        val e = prefs.edit()
        if (dur > 120_000 && pos > 5_000 && pos < dur - 5_000) e.putLong("pos_$id", pos) else e.remove("pos_$id")
        e.apply()
    }

    // ---- settings
    fun updateColumns(n: Int) { columns = n.coerceIn(2, 3); prefs.edit().putInt("columns", columns).apply() }
    fun updateAccent(i: Int) { accent = i; prefs.edit().putInt("accent", i).apply() }
    fun updateGlass(v: Float) { glassIntensity = v; prefs.edit().putFloat("glass", v).apply() }
    fun updateReduceMotion(b: Boolean) { reduceMotion = b; prefs.edit().putBoolean("reduceMotion", b).apply() }
    fun updateReelAutoplay(b: Boolean) { reelAutoplay = b; prefs.edit().putBoolean("reelAutoplay", b).apply() }
    fun updateRememberPos(b: Boolean) { rememberPos = b; prefs.edit().putBoolean("rememberPos", b).apply() }
    fun updateReelFill(b: Boolean) { reelFill = b; prefs.edit().putBoolean("reelFill", b).apply() }
    fun updateAutoUpdate(b: Boolean) { autoUpdate = b; prefs.edit().putBoolean("autoUpdate", b).apply() }
    fun hideUpdateDialog() { updateDialog = false }

    /** Asks GitHub Releases for a newer build. [manual] shows the result in Settings even when nothing is new. */
    fun checkUpdate(manual: Boolean) {
        if (checking) return
        checking = true
        if (manual) updateStatus = "Checking…"
        viewModelScope.launch {
            try {
                val info = Updater.check(getApplication())
                update = info
                if (info != null) { updateDialog = true; updateStatus = "Update ${info.tag} available" }
                else if (manual) updateStatus = "You're up to date"
            } catch (e: Exception) {
                if (manual) updateStatus = "Couldn't check: ${e.message ?: "no connection"}"
            }
            checking = false
        }
    }

    /** Downloads the release APK with the system DownloadManager, then opens the installer. */
    fun downloadUpdate() {
        val info = update ?: return
        if (updateProgress >= 0f) return
        val app = getApplication<Application>()
        updateProgress = 0f; updateStatus = null
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { Updater.enqueue(app, info) }
                while (true) {
                    val (status, done, total) = withContext(Dispatchers.IO) { Updater.progress(app, id) }
                    if (total > 0) updateProgress = (done.toFloat() / total).coerceIn(0f, 1f)
                    if (status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        updateStatus = Updater.install(app, info)
                        break
                    }
                    if (status == android.app.DownloadManager.STATUS_FAILED) { updateStatus = "Download failed. Check your connection and try again."; break }
                    kotlinx.coroutines.delay(400)
                }
            } catch (e: Exception) { updateStatus = "Update failed: ${e.message}" }
            updateProgress = -1f
        }
    }

    fun updateSubOn(b: Boolean) { subOn = b; prefs.edit().putBoolean("subOn", b).apply() }
    fun updateSubSize(v: Float) { subSize = v; prefs.edit().putFloat("subSize", v).apply() }
    fun updateSubColor(c: Int) { subColor = c; prefs.edit().putInt("subColor", c).apply() }
    fun updateSubBg(v: Float) { subBg = v; prefs.edit().putFloat("subBg", v).apply() }
    fun updateSubPos(p: Int) { subPos = p; prefs.edit().putInt("subPos", p).apply() }
    fun updateBgAudio(b: Boolean) { bgAudio = b; prefs.edit().putBoolean("bgAudio", b).apply() }
    fun updateAutoPip(b: Boolean) { autoPip = b; prefs.edit().putBoolean("autoPip", b).apply() }
    fun updateAppLock(b: Boolean) { appLock = b; prefs.edit().putBoolean("appLock", b).apply() }
    fun updateAutoLock(sec: Int) { autoLockSec = sec; prefs.edit().putInt("autoLockSec", sec).apply() }
    fun disableLock() { auth.disable(); updateAppLock(false) }
    fun cacheBytes(): Long = ThumbLoader.cacheBytes()
    fun updateHiddenFolders(s: Set<String>) { hiddenFolders = s; prefs.edit().putStringSet("hiddenFolders", s).apply() }
}
