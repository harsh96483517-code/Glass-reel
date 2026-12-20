package com.harsh.glassreels

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.harsh.glassreels.ui.Playback
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * MediaSessionService around the shared ExoPlayer. Media3 turns it into a foreground service with a media
 * notification (title, thumbnail, previous / play-pause / next) while something plays.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val pb = Playback.get(this)
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, SkipPlayer(pb))
            .setBitmapLoader(ThumbBitmapLoader(this))
            .setSessionActivity(open)
            .build()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_notification)
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** App swiped away from recents = the user closed it: stop playback and remove the notification. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Playback.get(this).stop()
        stopSelf()
    }

    override fun onDestroy() {
        session?.release(); session = null      // the player itself belongs to Playback and is not released
        super.onDestroy()
    }
}

/** Player given to the session: Next / Previous move through the list the user is swiping, with no screen needed. */
@OptIn(UnstableApi::class)
private class SkipPlayer(private val pb: Playback) : ForwardingPlayer(pb.player) {
    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .addIf(Player.COMMAND_SEEK_TO_NEXT, pb.hasNext())
        .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, pb.hasNext())
        .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, pb.hasPrevious())
        .addIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, pb.hasPrevious())
        .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun hasNextMediaItem(): Boolean = pb.hasNext()
    override fun hasPreviousMediaItem(): Boolean = pb.hasPrevious()
    override fun seekToNext() = pb.skip(1)
    override fun seekToNextMediaItem() = pb.skip(1)
    override fun seekToPrevious() = pb.skip(-1)
    override fun seekToPreviousMediaItem() = pb.skip(-1)
}

/** A MediaController used only to bind the service, so Media3 shows the notification when playback starts. */
@OptIn(UnstableApi::class)
object PlaybackLink {
    private var future: ListenableFuture<MediaController>? = null

    fun connect(ctx: Context) {
        if (future != null) return
        val app = ctx.applicationContext
        future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
    }

    fun disconnect() {
        future?.let { MediaController.releaseFuture(it) }
        future = null
    }
}

/** Notification artwork = a frame of the video (the media item's artworkUri is the video itself). */
@OptIn(UnstableApi::class)
class ThumbBitmapLoader(private val ctx: Context) : BitmapLoader {
    private val exec = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = exec.submit(Callable {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw IllegalStateException("Could not decode artwork")
    })

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = exec.submit(Callable { thumbnail(uri) })

    private fun thumbnail(uri: Uri): Bitmap {
        runCatching { return ctx.contentResolver.loadThumbnail(uri, Size(512, 512), null) }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            return r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0)
                ?: throw IllegalStateException("No frame")
        } finally { runCatching { r.release() } }
    }
}
