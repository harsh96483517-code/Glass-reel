package com.harsh.glassreels.ui

import android.content.Context
import android.view.LayoutInflater
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.harsh.glassreels.R
import com.harsh.glassreels.data.VideoItem

/** One ExoPlayer shared by Reels and the full-screen player. Released with the app root. */
@OptIn(UnstableApi::class)
class Playback(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true, // proper audio focus handling
        ).build()

    var currentId by mutableLongStateOf(-1L); private set
    var isPlaying by mutableStateOf(false); private set
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var muted by mutableStateOf(false); private set
    var volume by mutableFloatStateOf(1f); private set
    var speed by mutableFloatStateOf(1f); private set
    var resize by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    var error by mutableStateOf<String?>(null); private set

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { this@Playback.isPlaying = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0L)
            }
            override fun onPlayerError(e: PlaybackException) { error = "This video can't be played. It may be moved, deleted or unsupported." }
        })
    }

    fun play(v: VideoItem, startMs: Long, loop: Boolean) {
        error = null
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        if (currentId == v.id && player.mediaItemCount > 0) { player.playWhenReady = true; return }
        currentId = v.id
        player.setMediaItem(MediaItem.fromUri(v.uri), startMs)
        player.prepare()
        player.setPlaybackSpeed(speed)
        player.playWhenReady = true
        positionMs = startMs
        durationMs = v.durationMs
    }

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
    fun stop() { player.pause(); player.stop(); player.clearMediaItems(); currentId = -1L; isPlaying = false }
    fun release() = player.release()
}

/** TextureView-backed PlayerView so Glasmio glass can refract the live video. */
@OptIn(UnstableApi::class)
@Composable
fun PlayerSurfaceView(pb: Playback, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView).also { it.player = pb.player }
        },
        update = { it.resizeMode = pb.resize },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}
