package com.harsh.glassreels.ui

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Locale

/** A subtitle file converted to UTF-8 and stored in the app's private storage. */
data class SubFile(val file: File, val mime: String, val label: String)

/** One selectable text track (embedded in the video, or the external file we attached). */
data class TrackOpt(val label: String, val selected: Boolean, val group: Tracks.Group)

fun MediaItem.withSub(sf: SubFile?): MediaItem = buildUpon().setSubtitleConfigurations(
    if (sf == null) emptyList() else listOf(
        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(sf.file)).setMimeType(sf.mime)
            .setLabel(sf.label).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build(),
    ),
).build()

/**
 * External subtitles: SRT, ASS / SSA and VTT. Files are decoded once (UTF-8 / UTF-16 / BOM, falling back to
 * Windows-1252) and saved as UTF-8, so every script displays correctly and no storage permission is needed
 * afterwards. They are given to ExoPlayer as MediaItem.SubtitleConfiguration (a sideloaded text track).
 */
object Subs {
    private val exts = listOf("srt", "ass", "ssa", "vtt")
    private const val MAX_BYTES = 8 * 1024 * 1024

    private fun dir(ctx: Context) = File(ctx.filesDir, "subs").apply { mkdirs() }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("gr_subs", Context.MODE_PRIVATE)
    private fun key(videoUri: String): String =
        MessageDigest.getInstance("SHA-1").digest(videoUri.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    fun mimeFor(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
        "srt" -> MimeTypes.APPLICATION_SUBRIP
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "vtt" -> MimeTypes.TEXT_VTT
        else -> null
    }

    fun displayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    // ---- the subtitle the user loaded for a video (remembered)
    private fun saved(ctx: Context, videoUri: String): SubFile? {
        val v = sp(ctx).getString("v:${key(videoUri)}", null) ?: return null
        val ext = v.substringBefore('|')
        val f = File(dir(ctx), "m_${key(videoUri)}.$ext")
        if (!f.isFile) return null
        return SubFile(f, mimeFor("x.$ext") ?: return null, v.substringAfter('|'))
    }

    fun remove(ctx: Context, videoUri: String) {
        val v = sp(ctx).getString("v:${key(videoUri)}", null)
        if (v != null) File(dir(ctx), "m_${key(videoUri)}.${v.substringBefore('|')}").delete()
        sp(ctx).edit().remove("v:${key(videoUri)}").apply()
    }

    suspend fun importFile(ctx: Context, videoUri: String, src: Uri, name: String): SubFile = withContext(Dispatchers.IO) {
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = mimeFor(name) ?: throw IllegalArgumentException("Pick an .srt, .ass, .ssa or .vtt file.")
        remove(ctx, videoUri)
        val f = convert(ctx, src, File(dir(ctx), "m_${key(videoUri)}.$ext"))
        sp(ctx).edit().putString("v:${key(videoUri)}", "$ext|$name").apply()
        SubFile(f, mime, name)
    }

    private fun convert(ctx: Context, src: Uri, out: File): File {
        val bytes = ctx.contentResolver.openInputStream(src)?.use { it.readBytes() }
            ?: throw IllegalStateException("Couldn't open the subtitle file.")
        if (bytes.isEmpty()) throw IllegalStateException("The subtitle file is empty.")
        if (bytes.size > MAX_BYTES) throw IllegalStateException("The subtitle file is too large.")
        out.writeText(decode(bytes), Charsets.UTF_8)
        return out
    }

    private fun decode(b: ByteArray): String {
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) return String(b, 3, b.size - 3, Charsets.UTF_8)
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
        } catch (_: CharacterCodingException) {
            String(b, Charset.forName("windows-1252"))
        }
    }

    // ---- automatic detection: same folder, same name
    // Videos already searched without result: no second MediaStore query for them in this session.
    private val noSubtitle = java.util.Collections.synchronizedSet(HashSet<String>())

    suspend fun find(ctx: Context, videoUri: String, videoName: String?): SubFile? {
        saved(ctx, videoUri)?.let { return it }
        if (videoUri in noSubtitle) return null
        val found = detect(ctx, videoUri, videoName)
        if (found == null) { if (noSubtitle.size > 2000) noSubtitle.clear(); noSubtitle.add(videoUri) }
        return found
    }

    private suspend fun detect(ctx: Context, videoUri: String, videoName: String?): SubFile? = withContext(Dispatchers.IO) {
        runCatching {
            val base = videoName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val best = siblings(ctx, Uri.parse(videoUri), base)
                .filter { (_, n) -> n.lowercase().startsWith(base.lowercase()) && n.substringAfterLast('.', "").lowercase() in exts }
                .sortedWith(compareBy({ !it.second.substringBeforeLast('.').equals(base, true) }, { exts.indexOf(it.second.substringAfterLast('.').lowercase()) }, { it.second.length }))
                .firstOrNull() ?: return@runCatching null
            val ext = best.second.substringAfterLast('.').lowercase()
            val out = convert(ctx, best.first, File(dir(ctx), "a_${key(videoUri)}.$ext"))
            SubFile(out, mimeFor(best.second) ?: return@runCatching null, best.second)
        }.getOrNull()
    }

    /** Neighbouring files in the same MediaStore folder (only what Android lets the app see; otherwise use Load file). */
    private fun siblings(ctx: Context, video: Uri, base: String): List<Pair<Uri, String>> {
        val out = ArrayList<Pair<Uri, String>>()
        var rel: String? = null
        var vol: String? = null
        ctx.contentResolver.query(video, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME), null, null, null)?.use {
            if (it.moveToFirst()) { rel = it.getString(0); vol = it.getString(1) }
        }
        val r = rel ?: return out
        val files = MediaStore.Files.getContentUri(vol ?: MediaStore.VOLUME_EXTERNAL)
        ctx.contentResolver.query(
            files, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf(r, base.replace("%", "").replace("_", "") + "%"), null,
        )?.use { while (it.moveToNext()) out += ContentUris.withAppendedId(files, it.getLong(0)) to (it.getString(1) ?: "") }
        return out
    }

    // ---- tracks
    fun textTracks(t: Tracks): List<TrackOpt> = t.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        .mapIndexed { i, g ->
            val f = g.getTrackFormat(0)
            val lang = f.language?.takeIf { it != "und" }?.let { code -> Locale.forLanguageTag(code).displayLanguage.ifBlank { code } }
            TrackOpt(f.label ?: lang ?: "Track ${i + 1}", g.isSelected, g)
        }

    fun setEnabled(p: Player, on: Boolean) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !on).build()
    }

    fun select(p: Player, opt: TrackOpt) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(opt.group.mediaTrackGroup, 0)).build()
    }
}
