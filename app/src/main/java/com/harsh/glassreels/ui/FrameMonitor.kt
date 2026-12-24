package com.harsh.glassreels.ui

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Opt-in smoothness measurement for the real device (Settings > Performance). It records the platform's FrameMetrics of
 * every frame while you use the app (scroll, swipe reels, open sheets ...) and reports slow-frame statistics.
 * Nothing runs unless you start it, so it costs nothing in normal use.
 */
object FrameMonitor {
    var running by mutableStateOf(false); private set
    var result by mutableStateOf<String?>(null); private set

    private var thread: HandlerThread? = null
    private var window: Window? = null
    private var budgetNs = 16_666_667L
    private var hz = 60f
    private val frames = ArrayList<Long>(8192)

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        synchronized(frames) { frames.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION)) }
    }

    fun start(activity: Activity) {
        if (running) return
        hz = activity.display?.refreshRate?.takeIf { it > 0f } ?: 60f
        budgetNs = (1_000_000_000L / hz).toLong()
        synchronized(frames) { frames.clear() }
        val t = HandlerThread("frame-metrics").also { it.start() }
        thread = t
        window = activity.window.also { it.addOnFrameMetricsAvailableListener(listener, Handler(t.looper)) }
        result = null
        running = true
    }

    fun stop() {
        if (!running) return
        window?.removeOnFrameMetricsAvailableListener(listener)
        thread?.quitSafely()
        thread = null; window = null; running = false
        val d = synchronized(frames) { frames.sorted() }
        result = if (d.isEmpty()) "No frames were recorded (nothing was drawn)." else {
            fun p(q: Double) = d[((d.size - 1) * q).toInt()] / 1_000_000.0
            val slow = d.count { it > budgetNs }
            val frozen = d.count { it > 700_000_000L }
            "%d frames at %.0f Hz (budget %.1f ms)\nSlow frames: %d (%.1f%%), frozen (>700 ms): %d\nFrame time: median %.1f ms, 90th %.1f ms, 99th %.1f ms, worst %.1f ms".format(
                d.size, hz, budgetNs / 1_000_000.0, slow, slow * 100.0 / d.size, frozen, p(0.5), p(0.9), p(0.99), d.last() / 1_000_000.0,
            )
        }
    }
}
