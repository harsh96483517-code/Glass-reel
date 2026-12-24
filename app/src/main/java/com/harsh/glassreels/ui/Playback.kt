package com.harsh.glassreels.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.harsh.glassreels.PlaybackLink
import com.harsh.glassreels.PlaybackService
import com.harsh.glassreels.R
import com.harsh.glassreels.data.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * previous / current / next ids around [id]. The player keeps exactly this window (3 items at most) prepared, so a swipe
 * to a neighbour starts instantly, while the rest of the library is never loaded. Pure function (unit tested).
 */
internal fun neighbourIds(ids: List<Long>, id: Long): List<Long> {
    val i = ids.indexOf(id)
    if (i < 0) return emptyList()
    return ids.subList((i - 1).coerceAtLeast(0), (i + 2).coerceAtMost(ids.size))
}

/**
 * The ONE ExoPlayer of the app (process-wide singleton). Reels, the feed and the full-screen player draw it,
 * PlaybackService (MediaSession) exposes the same instance to the notification / lock screen, and PiP keeps
 * showing it. Nothing else ever builds a second player. It is created lazily (first video), not at app launch.
 */
@OptIn(UnstableApi::class)
class Playback private constructor(private val app: Context) {
    companion object {
        @Volatile private var inst: Playback? = null
        fun get(ctx: Context): Playback = inst ?: synchronized(this) {
            inst ?: Playback(ctx.applicationContext).also { inst = it }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var currentId by mutableLongStateOf(-1L); private set
    var isPlaying by mutableStateOf(false); private set
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var muted by mutableStateOf(false); private set
    var volume by mutableFloatStateOf(1f); private set
    var speed by mutableFloatStateOf(1f); private set
    var resize by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    /** Reels / feed "fit to screen": portrait videos are cropped to cover the whole display, landscape videos stay whole. */
    var smartFill by mutableStateOf(false)
    var error by mutableStateOf<String?>(null); private set

    // subtitles
    var cue by mutableStateOf(""); private set
    var tracks by mutableStateOf<List<TrackOpt>>(emptyList()); private set
    var subLabel by mutableStateOf<String?>(null); private set
    private var subsEnabled = true
    private var videoEnabled = true
    private var subJob: Job? = null

    // picture-in-picture aspect ratio
    var videoW by mutableIntStateOf(0); private set
    var videoH by mutableIntStateOf(0); private set

    /** The list the UI is currently swiping through; lets notification Next / Previous work without any screen. */
    var queue: List<VideoItem> = emptyList()
    private var loopOne = true
    /** ids currently loaded in the player's playlist (same order). Empty = single-item mode (full player). */
    private var windowIds: List<Long> = emptyList()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { this@Playback.isPlaying = isPlaying }
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0L)
        }
        override fun onPlayerError(e: PlaybackException) { error = "This video can't be played. It may be moved, deleted or unsupported." }
        override fun onCues(cueGroup: CueGroup) {
            cue = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        }
        override fun onTracksChanged(t: Tracks) {
            val opts = Subs.textTracks(t)
            tracks = opts
            if (subsEnabled && opts.isNotEmpty() && opts.none { it.selected }) {
                Subs.select(player, opts.firstOrNull { it.label == subLabel } ?: opts.first())
            }
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                videoH = videoSize.height
            }
        }
        // The player moved to another prepared item by itself (end of a video with looping off): follow it.
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            if (id == currentId) return
            currentId = id; cue = ""; subLabel = null; error = null
            slideWindow(id)
            queue.firstOrNull { it.id == id }?.let { durationMs = it.durationMs; loadSubtitleAsync(it) }
        }
    }

    private val playerLazy = lazy { buildPlayer() }
    val player: ExoPlayer get() = playerLazy.value
    private val created: Boolean get() = playerLazy.isInitialized()

    private fun buildPlayer(): ExoPlayer {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val lowRam = am.isLowRamDevice || am.memoryClass <= 128
        // Bounded buffers: ExoPlayer's default target is ~130 MB, far too much for 2-3 GB phones.
        val load = DefaultLoadControl.Builder()
            .setTargetBufferBytes((if (lowRam) 16 else 40) * 1024 * 1024)
            .setBufferDurationsMs(2_000, 25_000, 400, 1_000)
            .setBackBuffer(0, false)
            .build()
        return ExoPlayer.Builder(app, DefaultRenderersFactory(app).setEnableDecoderFallback(true))
            .setLoadControl(load)
            .setHandleAudioBecomingNoisy(true)          // headphones unplugged -> pause
            .setWakeMode(C.WAKE_MODE_LOCAL)             // keep the CPU awake while playing with the screen off
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true, // audio focus: calls / other media apps pause or duck us correctly
            ).build().also {
                it.addListener(listener)
                Subs.setEnabled(it, subsEnabled)
                if (!videoEnabled) it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
            }
    }

    private fun mediaItemFor(v: VideoItem): MediaItem = MediaItem.Builder().setUri(v.uri).setMediaId(v.id.toString())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(v.name.substringBeforeLast('.').ifBlank { v.name })
                .setArtist(v.folderName)
                .setArtworkUri(v.uri)               // turned into a thumbnail by ThumbBitmapLoader
                .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO).setIsPlayable(true).build(),
        ).build()

    /** Single video (full player). */
    fun play(v: VideoItem, startMs: Long, loop: Boolean, sub: SubFile? = null) {
        error = null
        loopOne = loop
        val p = player
        p.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        PlaybackLink.connect(app)               // binds the service -> media notification while playing
        if (currentId == v.id && p.mediaItemCount > 0 && windowIds.isEmpty()) { p.playWhenReady = true; return }
        currentId = v.id
        windowIds = emptyList()
        cue = ""
        subLabel = sub?.label
        val base = mediaItemFor(v)
        p.setMediaItem(if (sub != null) base.withSub(sub) else base, startMs)
        p.prepare()
        p.setPlaybackSpeed(speed)
        p.playWhenReady = true
        positionMs = startMs
        durationMs = v.durationMs
        if (sub == null) loadSubtitleAsync(v)
    }

    /**
     * Reels / feed: plays [v] from [list] while keeping the previous and next video prepared in the same player.
     * Swiping to a neighbour is a seek inside an already prepared playlist (no new decoder pipeline, no black frame,
     * no waiting for the file); the window then slides by one. The player is never recreated.
     */
    fun playInQueue(list: List<VideoItem>, v: VideoItem, startMs: Long, loop: Boolean) {
        val idx = list.indexOfFirst { it.id == v.id }
        if (idx < 0) { play(v, startMs, loop); return }
        queue = list
        error = null
        loopOne = loop
        val p = player
        p.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        PlaybackLink.connect(app)
        if (currentId == v.id && p.mediaItemCount > 0 && windowIds.isNotEmpty()) { p.playWhenReady = true; return }
        val at = windowIds.indexOf(v.id)
        currentId = v.id                       // set first: the transition callback then sees "nothing to do"
        cue = ""; subLabel = null
        if (at >= 0 && p.mediaItemCount == windowIds.size) {
            p.seekTo(at, startMs)              // neighbour is already prepared: instant
        } else {
            val ids = neighbourIds(list.map { it.id }, v.id)
            val byId = list.associateBy { it.id }
            windowIds = ids
            p.setMediaItems(ids.map { mediaItemFor(byId.getValue(it)) }, ids.indexOf(v.id), startMs)
            p.prepare()
        }
        p.setPlaybackSpeed(speed)
        p.playWhenReady = true
        positionMs = startMs
        durationMs = v.durationMs
        slideWindow(v.id)
        loadSubtitleAsync(v)
    }

    /** Keep [previous, current, next] in the playlist; never touches the playing item. */
    private fun slideWindow(id: Long) {
        if (windowIds.isEmpty() || !created) return
        val desired = neighbourIds(queue.map { it.id }, id)
        if (desired.isEmpty()) return
        val byId = queue.associateBy { it.id }
        val p = player
        val ids = windowIds.toMutableList()
        for (i in ids.indices.reversed()) if (ids[i] !in desired) { p.removeMediaItem(i); ids.removeAt(i) }
        desired.forEachIndexed { j, vid ->
            if (j >= ids.size || ids[j] != vid) {
                val v = byId[vid] ?: return@forEachIndexed
                p.addMediaItem(j, mediaItemFor(v)); ids.add(j, vid)
            }
        }
        windowIds = ids
    }

    // ---- queue navigation (notification, lock screen, headset buttons)
    private fun indexInQueue() = queue.indexOfFirst { it.id == currentId }
    fun hasNext(): Boolean = indexInQueue().let { it >= 0 && it < queue.lastIndex }
    fun hasPrevious(): Boolean = indexInQueue() > 0
    fun skip(delta: Int) {
        val next = queue.getOrNull(indexInQueue() + delta) ?: return
        playInQueue(queue, next, 0L, loopOne)
    }

    // ---- subtitles. Looked up AFTER playback has started, so a video never waits for a MediaStore query.
    private fun loadSubtitleAsync(v: VideoItem) {
        subJob?.cancel()
        subJob = scope.launch {
            val sf = Subs.find(app, v.uri.toString(), v.name) ?: return@launch
            if (currentId == v.id && created && player.mediaItemCount > 0) applySub(sf)
        }
    }

    fun applySubsEnabled(on: Boolean) { subsEnabled = on; if (created) Subs.setEnabled(player, on) }
    fun selectTrack(t: TrackOpt) { subsEnabled = true; Subs.select(player, t) }

    /** Attach / replace / remove the external subtitle of the playing video, keeping the position. */
    fun applySub(sf: SubFile?) {
        if (!created || player.mediaItemCount == 0) return
        val p = player
        val i = p.currentMediaItemIndex
        val item = p.getMediaItemAt(i)
        val pos = p.currentPosition
        val play = p.playWhenReady
        p.replaceMediaItem(i, item.withSub(sf))
        p.seekTo(i, pos)
        p.playWhenReady = play
        subLabel = sf?.label
    }

    // ---- basics (never create the player just to pause / measure it)
    fun toggle() {
        if (!created) return
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun tick() {
        if (!created) return
        positionMs = player.currentPosition.coerceAtLeast(0L)
        if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
    }

    fun seekTo(ms: Long) { val t = ms.coerceIn(0L, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE); player.seekTo(t); positionMs = t }
    fun seekBy(delta: Long) = seekTo(player.currentPosition + delta)
    fun applyMuted(m: Boolean) { muted = m; player.volume = if (m) 0f else volume }
    fun applyVolume(v: Float) { volume = v.coerceIn(0f, 1f); if (!muted) player.volume = volume }
    fun applySpeed(s: Float) { speed = s; if (created) player.setPlaybackSpeed(s) }
    fun pause() { if (created) player.pause() }

    /** In the background only the sound is needed: stop decoding video to save battery. */
    fun applyVideoEnabled(on: Boolean) {
        videoEnabled = on
        if (!created) return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    /** Explicit stop (leaving the video screens, closing the app): sound off, notification and service gone. */
    fun stop() {
        subJob?.cancel()
        if (created) { player.pause(); player.stop(); player.clearMediaItems() }
        applyVideoEnabled(true)
        windowIds = emptyList()
        currentId = -1L; isPlaying = false; cue = ""; tracks = emptyList(); subLabel = null
        PlaybackLink.disconnect()
        runCatching { app.stopService(Intent(app, PlaybackService::class.java)) }
    }
}

/**
 * Updates the seek bar only while a video really plays AND the app is visible. (It used to tick every 250 ms forever,
 * also while paused and in the background, which wakes the CPU for nothing.)
 */
@Composable
fun ProgressTicker(pb: Playback) {
    val lifecycle = (LocalContext.current as LifecycleOwner).lifecycle
    var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, _ -> started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }
    LaunchedEffect(pb.isPlaying, started) {
        if (started) pb.tick()
        while (started && pb.isPlaying) { pb.tick(); delay(250) }
    }
}

/** TextureView-backed PlayerView so Glasmio glass can refract the live video. */
@OptIn(UnstableApi::class)
@Composable
fun PlayerSurfaceView(pb: Playback, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView).also {
                it.player = pb.player
                it.subtitleView?.visibility = View.GONE      // subtitles are drawn by SubtitleOverlay (any script, full styling)
            }
        },
        update = {
            val portrait = pb.videoH >= pb.videoW      // unknown size (0x0) counts as portrait
            it.resizeMode = when {
                PipHub.inPip -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                pb.smartFill -> if (portrait) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                else -> pb.resize
            }
        },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}
