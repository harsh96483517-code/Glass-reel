package com.harsh.glassreels.ui

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.harsh.glassreels.R

/** Picture-in-Picture helper (minSdk 31, so auto-enter is always available). The video keeps drawing from the shared player. */
object PipHub {
    const val ACTION = "com.harsh.glassreels.PIP_TOGGLE"

    /** True while the activity is shown in the floating window (all app chrome is hidden then). */
    var inPip by mutableStateOf(false)
    @Volatile var enabled = false     // a video screen is on
    @Volatile var autoPip = true

    fun supported(ctx: Context): Boolean = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /** Android only accepts ratios between 1:2.39 and 2.39:1. */
    private fun ratio(w: Int, h: Int): Rational {
        if (w <= 0 || h <= 0) return Rational(9, 16)
        val r = w.toFloat() / h
        return when {
            r > 2.39f -> Rational(239, 100)
            r < 1f / 2.39f -> Rational(100, 239)
            else -> Rational(w, h)
        }
    }

    private fun params(ctx: Context, playing: Boolean, w: Int, h: Int): PictureInPictureParams {
        val label = if (playing) "Pause" else "Play"
        val icon = Icon.createWithResource(ctx, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play)
        val pi = PendingIntent.getBroadcast(
            ctx, 7, Intent(ACTION).setPackage(ctx.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio(w, h))
            .setActions(listOf(RemoteAction(icon, label, label, pi)))
            .setAutoEnterEnabled(enabled && autoPip && playing)   // Home gesture floats the video by itself
            .setSeamlessResizeEnabled(false)
            .build()
    }

    fun update(a: Activity, playing: Boolean, w: Int, h: Int) {
        if (!supported(a)) return
        runCatching { a.setPictureInPictureParams(params(a, playing, w, h)) }
    }

    fun enter(a: Activity, playing: Boolean, w: Int, h: Int): Boolean {
        if (!supported(a)) return false
        return runCatching { a.enterPictureInPictureMode(params(a, playing, w, h)) }.getOrDefault(false)
    }

    fun clear(a: Activity) {
        runCatching { a.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
    }
}
