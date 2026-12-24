package com.harsh.glassreels.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.glassreels.data.FolderInfo
import com.harsh.glassreels.data.VideoItem
import com.harsh.glassreels.data.formatDuration
import com.harsh.glassreels.data.formatSize
import com.harsh.glassreels.data.rememberThumb
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.systemGray5
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioBottomToolbar
import io.github.neoruaa.glasmio.glass.render.Backdrop

/** Allocated once; they used to be rebuilt for every grid cell on every recomposition. */
private val CellShape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
private val CellScrim = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))

@Composable
fun Thumb(video: VideoItem, modifier: Modifier = Modifier, px: Int = 360, contentScale: ContentScale = ContentScale.Crop, background: Color? = null) {
    val bmp = rememberThumb(video, px)
    val colors = GlasmioTheme.colors
    Box(modifier.background(background ?: colors.systemGray5)) {
        if (bmp != null) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale)
        } else {
            SfIcon("film", null, Modifier.align(Alignment.Center), tint = colors.tertiaryContent, size = 28.dp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoCell(
    video: VideoItem,
    selected: Boolean,
    selecting: Boolean,
    liked: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    Box(
        modifier
            .aspectRatio(0.8f)
            .clip(CellShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Thumb(video, Modifier.fillMaxSize())
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(CellScrim)
                .padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 8.dp),
        ) {
            Column {
                Text(video.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatSize(video.size)} · ${video.folderName}", color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            formatDuration(video.durationMs),
            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (liked) SfIcon("heart.fill", "Liked", tint = Color(0xFFFF4D6D), size = 16.dp)
            if (saved) SfIcon("star.fill", "Saved", tint = Color(0xFFFFD60A), size = 16.dp)
        }
        if (selecting) {
            if (selected) Box(Modifier.fillMaxSize().background(colors.accent.copy(alpha = 0.28f)))
            Box(
                Modifier.align(Alignment.TopStart).padding(top = 30.dp, start = 8.dp).size(26.dp).clip(CircleShape)
                    .background(if (selected) colors.accent else Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) SfIcon("checkmark", "Selected", tint = Color.White, size = 14.dp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(
    video: VideoItem,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.18f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Thumb(video, Modifier.size(width = 104.dp, height = 70.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)), px = 240)
            Text(
                formatDuration(video.durationMs), color = Color.White, fontSize = 10.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.name, color = colors.content, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${video.folderName} · ${formatSize(video.size)}", color = colors.secondaryContent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (video.width > 0) Text("${video.width}×${video.height}", color = colors.tertiaryContent, fontSize = 11.sp)
        }
        if (selecting) {
            Box(
                Modifier.padding(start = 8.dp, end = 6.dp).size(24.dp).clip(CircleShape)
                    .background(if (selected) colors.accent else colors.systemGray5),
                contentAlignment = Alignment.Center,
            ) { if (selected) SfIcon("checkmark", "Selected", tint = Color.White, size = 13.dp) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderCard(folder: FolderInfo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = GlasmioTheme.colors
    Box(
        modifier.aspectRatio(1.1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).clickable(onClick = onClick),
    ) {
        Thumb(folder.cover, Modifier.fillMaxSize())
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                .padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 10.dp),
        ) {
            Column {
                Text(folder.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${folder.count} video${if (folder.count == 1) "" else "s"}", color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp)
            }
        }
        SfIcon("folder.fill", null, Modifier.align(Alignment.TopStart).padding(10.dp), tint = Color.White.copy(alpha = 0.9f), size = 18.dp)
    }
}

@Composable
fun EmptyState(icon: String, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val colors = GlasmioTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SfIcon(icon, null, tint = colors.tertiaryContent, size = 56.dp)
        Spacer(Modifier.height(6.dp))
        Text(title, color = colors.content, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(text, color = colors.secondaryContent, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(8.dp))
            GlasmioButton(onClick = onAction) { Text(action) }
        }
    }
}

/** Floating glass action dock shown above the main dock while selecting. */
data class DockAction(val icon: String, val label: String, val tint: Color? = null, val onClick: () -> Unit)

@Composable
fun SelectionDock(actions: List<DockAction>, backdrop: Backdrop, modifier: Modifier = Modifier) {
    val colors = GlasmioTheme.colors
    GlasmioBottomToolbar(modifier = modifier, backdrop = backdrop) {
        actions.forEach { a ->
            Column(
                Modifier.weight(1f).clip(CircleShape).clickable(onClick = a.onClick).padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SfIcon(a.icon, a.label, tint = a.tint ?: colors.content, size = 22.dp)
                Text(a.label, color = a.tint ?: colors.secondaryContent, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

/** The Glass Reels emblem (same artwork as the launcher icon). */
@Composable
fun AppLogo(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Image(
        androidx.compose.ui.res.painterResource(com.harsh.glassreels.R.drawable.app_logo), "Glass Reels",
        modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.24f)),
    )
}
