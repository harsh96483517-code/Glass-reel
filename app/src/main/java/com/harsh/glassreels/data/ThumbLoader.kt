package com.harsh.glassreels.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** System thumbnails (small bitmaps) with an in-memory LRU. Never decodes the full video. */
object ThumbLoader {
    private val cache = object : LruCache<Long, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt().coerceAtMost(48 * 1024 * 1024),
    ) { override fun sizeOf(key: Long, value: Bitmap) = value.byteCount }

    private val gate = Semaphore(3)          // at most 3 thumbnails decode at once: keeps scrolling smooth

    fun clear() = cache.evictAll()
    fun cacheBytes(): Long = cache.size().toLong()

    suspend fun load(context: Context, video: VideoItem, px: Int): Bitmap? {
        cache.get(video.id)?.let { return it }
        return withContext(Dispatchers.IO) {
            gate.withPermit {
            cache.get(video.id)?.let { return@withPermit it }
            try {
                val bmp = context.contentResolver.loadThumbnail(video.uri, Size(px, px), null)
                cache.put(video.id, bmp)
                bmp
            } catch (_: Exception) { null } // missing/moved file: show placeholder
            }
        }
    }
}

@Composable
fun rememberThumb(video: VideoItem, px: Int = 360): Bitmap? {
    val context = LocalContext.current.applicationContext
    val state = produceState<Bitmap?>(null, video.id) { value = ThumbLoader.load(context, video, px) }
    return state.value
}
