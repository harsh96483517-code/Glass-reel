package com.harsh.glassreels.ui

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.harsh.glassreels.PlaybackLink
import com.harsh.glassreels.PlaybackService
import com.harsh.glassreels.R
import com.harsh.glassreels.data.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The ONE ExoPlayer of the app (process-wide singleton). Reels, the feed and the full-screen player draw it,
 * PlaybackService (MediaSession) exposes the same instance to the notification / lock screen, and PiP keeps
 * showing it. Nothing else ever builds a second player.
 */
@OptIn(UnstableApi::class)
class Playback private constructor(private val app: Context) {
    companion object {
        @Volatile private var inst: Playback? = null
        fun get(ctx: Context): Playback = inst ?: synchronized(this) {
            inst ?: Playback(ctx.applicationContext).also { inst = it }
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(app)
        .setHandleAudioBecomingNoisy(true)          // headphones unplugged -> pause
        .setWakeMode(C.WAKE_MODE_LOCAL)             // keep the CPU awake while playing with the screen off
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true, // audio focus: calls / other media apps pause or duck us correctly
        ).build()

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

    // picture-in-picture aspect ratio
    var videoW by mutableIntStateOf(0); private set
    var videoH by mutableIntStateOf(0); private set

    /** The list the UI is currently swiping through; lets notification Next / Previous work without any screen. */
    var queue: List<VideoItem> = emptyList()
    private var loopOne = true

    init {
        player.addListener(object : Player.Listener {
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
        })
    }

    fun play(v: VideoItem, startMs: Long, loop: Boolean, sub: SubFile? = null) {
        error = null
        loopOne = loop
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        PlaybackLink.connect(app)               // binds the service -> media notification while playing
        if (currentId == v.id && player.mediaItemCount > 0) { player.playWhenReady = true; return }
        currentId = v.id
        cue = ""
        subLabel = sub?.label
        val base = MediaItem.Builder().setUri(v.uri).setMediaId(v.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(v.name.substringBeforeLast('.').ifBlank { v.name })
                    .setArtist(v.folderName)
                    .setArtworkUri(v.uri)               // turned into a thumbnail by ThumbBitmapLoader
                    .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO).setIsPlayable(true).build(),
            ).build()
        player.setMediaItem(if (sub != null) base.withSub(sub) else base, startMs)
        player.prepare()
        player.setPlaybackSpeed(speed)
        player.playWhenReady = true
        positionMs = startMs
        durationMs = v.durationMs
    }

    // ---- queue navigation (notification, lock screen, headset buttons)
    private fun indexInQueue() = queue.indexOfFirst { it.id == currentId }
    fun hasNext(): Boolean = indexInQueue().let { it >= 0 && it < queue.lastIndex }
    fun hasPrevious(): Boolean = indexInQueue() > 0
    fun skip(delta: Int) {
        val next = queue.getOrNull(indexInQueue() + delta) ?: return
        scope.launch {
            val sf = Subs.find(app, next.uri.toString(), next.name)
            play(next, 0L, loopOne, sf)
        }
    }

    // ---- subtitles
    fun applySubsEnabled(on: Boolean) { subsEnabled = on; Subs.setEnabled(player, on) }
    fun selectTrack(t: TrackOpt) { subsEnabled = true; Subs.select(player, t) }

    /** Attach / replace / remove the external subtitle of the playing video, keeping the position. */
    fun applySub(sf: SubFile?) {
        if (player.mediaItemCount == 0) return
        val item = player.getMediaItemAt(0)
        val pos = player.currentPosition
        val play = player.playWhenReady
        player.replaceMediaItem(0, item.withSub(sf))
        player.seekTo(0, pos)
        player.playWhenReady = play
        subLabel = sf?.label
    }

    // ---- basics
    fun toggle() {
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun tick() {
        positionMs = player.currentPosition.coerceAtLeast(0L)
        if (durationMs <= 0L) durationMs = player.duration.coerceAtLeast(0L)
    }

    fun seekTo(ms: Long) { val t = ms.coerceIn(0L, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE); player.seekTo(t); positionMs = t }
    fun seekBy(delta: Long) = seekTo(player.currentPosition + delta)
    fun applyMuted(m: Boolean) { muted = m; player.volume = if (m) 0f else volume }
    fun applyVolume(v: Float) { volume = v.coerceIn(0f, 1f); if (!muted) player.volume = volume }
    fun applySpeed(s: Float) { speed = s; player.setPlaybackSpeed(s) }
    fun pause() = player.pause()

    /** In the background only the sound is needed: stop decoding video to save battery. */
    fun applyVideoEnabled(on: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    /** Explicit stop (leaving the video screens, closing the app): sound off, notification and service gone. */
    fun stop() {
        player.pause(); player.stop(); player.clearMediaItems()
        applyVideoEnabled(true)
        currentId = -1L; isPlaying = false; cue = ""; tracks = emptyList(); subLabel = null
        PlaybackLink.disconnect()
        runCatching { app.stopService(Intent(app, PlaybackService::class.java)) }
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

