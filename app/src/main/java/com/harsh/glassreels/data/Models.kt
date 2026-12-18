package com.harsh.glassreels.data

import android.net.Uri

/** A real video row from MediaStore. [id] is the stable MediaStore id. */
data class VideoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val folderName: String,
    val folderKey: String,
    val durationMs: Long,
    val size: Long,
    val dateAdded: Long,
    val width: Int,
    val height: Int,
    val mime: String,
)

data class FolderInfo(
    val key: String,
    val name: String,
    val count: Int,
    val cover: VideoItem,
)

data class VideoCollection(val id: Long, val name: String, val count: Int)

enum class SortMode(val label: String) {
    Newest("Newest"), Oldest("Oldest"), Name("Name"), Duration("Duration"), Size("Size")
}

enum class Flag(val db: String) { Like("like"), Save("save"), Hidden("hidden") }

fun List<VideoItem>.sortedByMode(mode: SortMode): List<VideoItem> = when (mode) {
    SortMode.Newest -> sortedByDescending { it.dateAdded }
    SortMode.Oldest -> sortedBy { it.dateAdded }
    SortMode.Name -> sortedBy { it.name.lowercase() }
    SortMode.Duration -> sortedByDescending { it.durationMs }
    SortMode.Size -> sortedByDescending { it.size }
}

fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%d KB".format(bytes / 1024)
}
