package com.harsh.glassreels.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.material3.Text
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioBottomToolbar
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.ui.AspectRatioFrameLayout
import com.harsh.glassreels.data.Flag
import com.harsh.glassreels.data.VideoItem
import com.harsh.glassreels.data.formatDuration
import com.harsh.glassreels.data.formatSize
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private val OnVideoText = TextStyle(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 10f))

// =============================== REELS ===============================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReelsPage(queue: List<VideoItem>, pager: PagerState, pb: Playback, vm: AppViewModel, bri: BrightnessState, onSource: () -> Unit) {
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                "play.rectangle", "No videos for Reels",
                "Choose which folders feed Reels, or unhide videos. Nothing is deleted.",
                action = "Choose folders", onAction = onSource,
            )
        }
        return
    }
    val current = queue.getOrNull(pager.settledPage.coerceAtMost(queue.size - 1))
    val appCtx = LocalContext.current.applicationContext
    SideEffect { pb.queue = queue }          // lets notification Next / Previous follow this list
    LaunchedEffect(current?.id) {
        current?.let {
            val sf = Subs.find(appCtx, it.uri.toString(), it.name)
            pb.play(it, vm.savedPosition(it.id), true, sf); pb.applyMuted(vm.reelMuted); if (!vm.reelAutoplay) pb.pause()
        }
    }
    // Next / Previous pressed in the notification: bring the pager to the video that is now playing.
    LaunchedEffect(pb.currentId) {
        val i = queue.indexOfFirst { it.id == pb.currentId }
        if (i >= 0 && i != pager.settledPage) pager.scrollToPage(i)
    }
    DisposableEffect(current?.id) {
        val c = current
        onDispose { c?.let { vm.savePosition(it.id, pb.positionMs, it.durationMs) } }
    }
    LaunchedEffect(Unit) { while (true) { pb.tick(); delay(250) } }

    VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { queue.getOrNull(it)?.id ?: it }) { page ->
        val v = queue.getOrNull(page) ?: return@VerticalPager
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pb.toggle() },
        ) {
            Thumb(v, Modifier.fillMaxSize(), px = 720, contentScale = if (vm.reelFill && v.height >= v.width) ContentScale.Crop else ContentScale.Fit, background = Color.Black)
            if (page == pager.settledPage) PlayerSurfaceView(pb, Modifier.fillMaxSize())
            if (page == pager.settledPage) {
                SubtitleOverlay(pb, vm, 210.dp)
                BrightnessZone(bri, Modifier.align(Alignment.CenterStart).padding(top = 40.dp))
            }
            if (page == pager.settledPage && pb.currentId == v.id && !pb.isPlaying && pb.error == null) {
                Box(
                    Modifier.align(Alignment.Center).size(96.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { SfIcon("play.fill", "Paused", tint = Color.White, size = 44.dp) }
            }
            if (page == pager.settledPage && pb.error != null) {
                Text(pb.error.orEmpty(), color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp))
            }
        }
    }
}

/** mm:ss like the reference design (00:57). */
private fun mmss(ms: Long): String { val t = (ms / 1000).coerceAtLeast(0); return "%02d:%02d".format(t / 60, t % 60) }

@Composable
private fun RailButton(label: String, backdrop: Backdrop, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlasmioIconButton(onClick = onClick, backdrop = backdrop, size = 52.dp, content = content)
        Text(label, style = OnVideoText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Seek slider + time. Own composable so only this part recomposes while the video plays; seeks once when you let go. */
@Composable
private fun RowScope.ReelProgress(pb: Playback, fallbackDur: Long, backdrop: Backdrop) {
    val dur = pb.durationMs.takeIf { it > 0 } ?: fallbackDur
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (dur > 0) (pb.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
    GlasmioSlider(
        frac, { drag = it }, Modifier.weight(1f).padding(horizontal = 6.dp), backdrop = backdrop,
        onValueChangeFinished = { drag?.let { pb.seekTo((it * dur).toLong()) }; drag = null },
    )
    Text("${mmss((frac * dur).toLong())} / ${mmss(dur)}", color = GlasmioTheme.colors.content, fontSize = 12.sp, maxLines = 1)
}

/**
 * Reel overlay in the reference layout: top bar (back, title, speed, CC, PiP, volume), right rail with labels
 * (Like, Save, Share, More), account + file name bottom-left, glass control bar (play, seek, time, full screen).
 * Hide, info, fit-to-screen, shuffle and folders live in the More menu.
 */
@Composable
fun BoxScope.ReelsControls(
    queue: List<VideoItem>,
    pager: PagerState,
    pb: Playback,
    vm: AppViewModel,
    backdrop: Backdrop,
    bottomPad: Dp,
    onInfo: (VideoItem) -> Unit,
    onSource: () -> Unit,
    onHide: (VideoItem) -> Unit,
    showShuffle: Boolean = true,
    showSource: Boolean = true,
    fullScreen: Boolean = false,
    onFullScreen: () -> Unit = {},
    onSubs: () -> Unit = {},
    onPip: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val v = queue.getOrNull(pager.settledPage.coerceAtMost((queue.size - 1).coerceAtLeast(0))) ?: return
    val ctx = LocalContext.current
    val colors = GlasmioTheme.colors
    val liked = v.id in vm.liked
    val saved = v.id in vm.saved
    var menu by remember { mutableStateOf(false) }

    // ---- top bar
    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) GlasmioIconButton(onClick = onBack, backdrop = backdrop, size = 48.dp) { SfIcon("chevron.left", "Back") }
        if (showSource) {
            // Reels tab: this chip shows which folders feed Reels; tap it to choose them (only those folders' videos play).
            val label = when (vm.reelFolders.size) {
                0 -> "All videos"
                1 -> queue.firstOrNull()?.folderName ?: "1 folder"
                else -> "${vm.reelFolders.size} folders"
            }
            Box(Modifier.weight(1f)) {
                GlasmioButton(onClick = onSource) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SfIcon("folder", "Choose Reels folders", size = 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else Text(
            "Glass Reels", style = OnVideoText, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 2.dp),
        )
        GlasmioButton(onClick = { pb.applySpeed(if (pb.speed == 1f) 2f else 1f) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SfIcon("speedometer", "Playback speed", size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(if (pb.speed == pb.speed.toInt().toFloat()) "${pb.speed.toInt()}x" else "${pb.speed}x")
            }
        }
        GlasmioIconButton(onClick = onSubs, backdrop = backdrop, size = 48.dp) {
            SfIcon(if (vm.subOn) "captions.bubble.fill" else "captions.bubble", "Subtitles")
        }
        if (PipHub.supported(ctx)) GlasmioIconButton(onClick = onPip, backdrop = backdrop, size = 48.dp) { SfIcon("pip.enter", "Picture in picture") }
        GlasmioIconButton(onClick = { vm.updateReelMuted(!vm.reelMuted); pb.applyMuted(vm.reelMuted) }, backdrop = backdrop, size = 48.dp) {
            SfIcon(if (vm.reelMuted) "speaker.slash.fill" else "speaker.wave.2.fill", if (vm.reelMuted) "Unmute" else "Mute")
        }
    }

    // ---- right rail
    Column(
        Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = bottomPad + 56.dp + 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RailButton("Like", backdrop, { vm.toggleFlag(v.id, Flag.Like) }) {
            SfIcon(if (liked) "heart.fill" else "heart", if (liked) "Unlike" else "Like", tint = if (liked) Color(0xFFFF4D6D) else colors.content)
        }
        RailButton("Save", backdrop, { vm.toggleFlag(v.id, Flag.Save) }) {
            SfIcon(if (saved) "bookmark.fill" else "bookmark", if (saved) "Unsave" else "Save", tint = if (saved) Color(0xFFFFD60A) else colors.content)
        }
        RailButton("Share", backdrop, {
            val send = Intent(Intent.ACTION_SEND).setType("video/*").putExtra(Intent.EXTRA_STREAM, v.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { SfIcon("square.and.arrow.up", "Share") }
        GlasmioMenu(
            expanded = menu, onExpandedChange = { menu = it },
            itemCount = 3 + (if (showShuffle) 1 else 0) + (if (showSource) 1 else 0),
            anchor = { toggle -> RailButton("More", backdrop, toggle) { SfIcon("ellipsis", "More options", Modifier.rotate(90f)) } },
        ) { bd, close ->
            GlasmioMenuItem("Video information", { close(); onInfo(v) }, systemName = "info.circle", backdrop = bd)
            GlasmioMenuItem("Hide video", { close(); onHide(v) }, systemName = "eye.slash", backdrop = bd)
            GlasmioMenuItem(if (fullScreen) "Back to portrait" else "Rotate to landscape", { close(); onFullScreen() }, systemName = "rotate.right", backdrop = bd)
            if (showShuffle) GlasmioMenuItem(if (vm.reelShuffle) "Shuffle: on" else "Shuffle: off", { close(); vm.toggleReelShuffle() }, systemName = "shuffle", backdrop = bd)
            if (showSource) GlasmioMenuItem("Choose folders", { close(); onSource() }, systemName = "folder", backdrop = bd)
        }
    }

    // ---- account + file name
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth(0.74f).padding(start = 16.dp, bottom = bottomPad + 56.dp + 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painterResource(com.harsh.glassreels.R.drawable.app_logo), null,
                Modifier.size(46.dp).clip(CircleShape).border(2.dp, Color.White, CircleShape),
            )
            Text(v.folderName, style = OnVideoText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(v.name, style = OnVideoText, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    // ---- glass control bar
    GlasmioBottomToolbar(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = bottomPad),
        backdrop = backdrop,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { pb.toggle() }, contentAlignment = Alignment.Center) {
            SfIcon(if (pb.isPlaying) "pause.fill" else "play.fill", if (pb.isPlaying) "Pause" else "Play", size = 22.dp)
        }
        ReelProgress(pb, v.durationMs, backdrop)
        // Fit to screen: crops portrait videos to cover the whole phone display (no black bars). Not a rotation.
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { vm.updateReelFill(!vm.reelFill) }, contentAlignment = Alignment.Center) {
            SfIcon(
                if (vm.reelFill) "arrow.down.right.and.arrow.up.left" else "arrow.up.left.and.arrow.down.right",
                if (vm.reelFill) "Show whole video" else "Fit to screen", size = 22.dp,
            )
        }
    }
}

// =============================== PLAYER ===============================

@Composable
fun PlayerPage(pb: Playback, vm: AppViewModel, bri: BrightnessState, controlsVisible: Boolean, onToggleControls: () -> Unit) {
    val view = LocalView.current
    val activity = LocalContext.current as Activity
    DisposableEffect(Unit) {
        val window = activity.window
        val ctl = WindowCompat.getInsetsController(window, view)
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        ctl.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            ctl.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(Unit) { while (true) { pb.tick(); delay(250) } }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleControls),
    ) {
        PlayerSurfaceView(pb, Modifier.fillMaxSize())
        SubtitleOverlay(pb, vm, if (controlsVisible) 210.dp else 48.dp)
        BrightnessZone(bri, Modifier.align(Alignment.CenterStart).padding(top = 40.dp))
        pb.error?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp)) }
    }
}

@Composable
fun BoxScope.PlayerControls(
    visible: Boolean,
    pb: Playback,
    vm: AppViewModel,
    video: VideoItem,
    hasPrev: Boolean,
    hasNext: Boolean,
    backdrop: Backdrop,
    onPoke: () -> Unit,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onRotate: () -> Unit,
    onTune: () -> Unit,
    onHide: () -> Unit,
    onSubs: () -> Unit,
    onPip: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlasmioIconButton(onClick = onBack, backdrop = backdrop) { SfIcon("chevron.left", "Back") }
                Text(video.name, style = OnVideoText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                GlasmioIconButton(onClick = { onPoke(); onInfo() }, backdrop = backdrop) { SfIcon("info.circle", "Video information") }
                GlasmioIconButton(onClick = { onPoke(); onShare() }, backdrop = backdrop) { SfIcon("square.and.arrow.up", "Share") }
                GlasmioIconButton(onClick = { onPoke(); onRotate() }, backdrop = backdrop) { SfIcon("rotate.right", "Rotate screen") }
            }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlasmioIconButton(onClick = { onPoke(); onPrev() }, enabled = hasPrev, backdrop = backdrop) { SfIcon("backward.end.fill", "Previous video") }
                GlasmioIconButton(onClick = { onPoke(); pb.seekBy(-10_000) }, backdrop = backdrop) { SfIcon("gobackward.10", "Back 10 seconds") }
                GlasmioIconButton(onClick = { onPoke(); pb.toggle() }, size = 72.dp, backdrop = backdrop) {
                    SfIcon(if (pb.isPlaying) "pause.fill" else "play.fill", if (pb.isPlaying) "Pause" else "Play", size = 30.dp)
                }
                GlasmioIconButton(onClick = { onPoke(); pb.seekBy(10_000) }, backdrop = backdrop) { SfIcon("goforward.10", "Forward 10 seconds") }
                GlasmioIconButton(onClick = { onPoke(); onNext() }, enabled = hasNext, backdrop = backdrop) { SfIcon("forward.end.fill", "Next video") }
            }
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)) {
                val dur = pb.durationMs.takeIf { it > 0 } ?: video.durationMs
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                    Text(formatDuration(pb.positionMs), style = OnVideoText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(formatDuration(dur), style = OnVideoText, fontSize = 12.sp)
                }
                GlasmioSlider(
                    value = if (dur > 0) (pb.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f,
                    onValueChange = { onPoke(); pb.seekTo((it * dur).toLong()) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    backdrop = backdrop,
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val liked = video.id in vm.liked
                    val saved = video.id in vm.saved
                    GlasmioIconButton(onClick = { onPoke(); vm.toggleFlag(video.id, Flag.Like) }, backdrop = backdrop) {
                        SfIcon(if (liked) "heart.fill" else "heart", "Like", tint = if (liked) Color(0xFFFF4D6D) else colors.content)
                    }
                    GlasmioIconButton(onClick = { onPoke(); vm.toggleFlag(video.id, Flag.Save) }, backdrop = backdrop) {
                        SfIcon(if (saved) "star.fill" else "star", "Save", tint = if (saved) Color(0xFFFFD60A) else colors.content)
                    }
                    GlasmioIconButton(onClick = onHide, backdrop = backdrop) { SfIcon("eye.slash", "Hide") }
                    GlasmioIconButton(onClick = { onPoke(); onSubs() }, backdrop = backdrop) {
                        SfIcon(if (vm.subOn) "captions.bubble.fill" else "captions.bubble", "Subtitles")
                    }
                    if (PipHub.supported(LocalContext.current)) GlasmioIconButton(onClick = { onPoke(); onPip() }, backdrop = backdrop) { SfIcon("pip.enter", "Picture in picture") }
                    GlasmioIconButton(onClick = { onPoke(); onTune() }, backdrop = backdrop) { SfIcon("slider.horizontal.3", "Speed, display and sound") }
                }
            }
        }
    }
}

/** Speed, fit/fill/crop, volume and brightness. */
@Composable
fun TuneSheet(visible: Boolean, pb: Playback, bri: BrightnessState, onDismiss: () -> Unit) {
    val colors = GlasmioTheme.colors
    val ctx = LocalContext.current
    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, fitContent = true, title = "Playback") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Playback", color = colors.content, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Speed", color = colors.secondaryContent, fontSize = 13.sp)
            GlasmioSegmentedControl(
                items = listOf(0.5f to "0.5×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×"),
                selected = pb.speed, onSelected = pb::applySpeed, modifier = Modifier.fillMaxWidth(),
            )
            Text("Video size", color = colors.secondaryContent, fontSize = 13.sp)
            GlasmioSegmentedControl(
                items = listOf(
                    AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
                    AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill",
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Crop",
                ),
                selected = pb.resize, onSelected = { pb.resize = it }, modifier = Modifier.fillMaxWidth(),
            )
            Text("Volume", color = colors.secondaryContent, fontSize = 13.sp)
            GlasmioSlider(pb.volume, pb::applyVolume, Modifier.fillMaxWidth())
            Text("Brightness", color = colors.secondaryContent, fontSize = 13.sp)
            GlasmioSlider(if (bri.target >= 0f) bri.level else bri.current(ctx), { bri.target = it.coerceIn(0.01f, 1f) }, Modifier.fillMaxWidth())
        }
    }
}

// =============================== SHEETS ===============================

@Composable
fun VideoInfoSheet(video: VideoItem?, onDismiss: () -> Unit) {
    var last by remember { mutableStateOf<VideoItem?>(null) }
    if (video != null) last = video
    val v = last
    GlasmioBottomSheet(visible = video != null, onDismissRequest = onDismiss, fitContent = true, title = "Video information") {
        if (v != null) Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Video information", color = GlasmioTheme.colors.content, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            GlasmioGroupedList {
                GlasmioListRow("Name", detail = v.name, showTopSeparator = false)
                GlasmioListRow("Folder", detail = v.folderName)
                GlasmioListRow("Duration", detail = formatDuration(v.durationMs))
                GlasmioListRow("Size", detail = formatSize(v.size))
                GlasmioListRow("Resolution", detail = if (v.width > 0) "${v.width}×${v.height}" else "Unknown")
                GlasmioListRow("Type", detail = v.mime.ifBlank { "Unknown" })
                GlasmioListRow("Added", detail = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(v.dateAdded * 1000)))
            }
        }
    }
}

/** Choose which folders feed Reels. Empty selection = all videos. */
@Composable
fun ReelSourceSheet(visible: Boolean, vm: AppViewModel, videos: List<VideoItem>, onDismiss: () -> Unit) {
    val folders = remember(videos) {
        videos.groupBy { it.folderKey }.map { (k, l) -> Triple(k, l.first().folderName, l.size) }.sortedBy { it.second.lowercase() }
    }
    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, title = "Reels source") {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(16.dp)) {
            item {
                Text(
                    "Reels plays only the videos from the folders you tick. Tick none to play everything.",
                    color = GlasmioTheme.colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp),
                )
                GlasmioGroupedList {
                    GlasmioListRow(
                        "Shuffle", systemName = "shuffle", showTopSeparator = false,
                        onClick = vm::toggleReelShuffle,
                        trailing = { GlasmioSwitch(vm.reelShuffle, { vm.toggleReelShuffle() }) },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            item {
                GlasmioGroupedList {
                    GlasmioListRow(
                        "All videos", systemName = "film", showTopSeparator = false,
                        onClick = { vm.updateReelFolders(emptySet()) },
                        trailing = { if (vm.reelFolders.isEmpty()) SfIcon("checkmark", "Selected") },
                    )
                    folders.forEach { (key, name, count) ->
                        GlasmioListRow(
                            name, detail = "$count", systemName = "folder",
                            onClick = { vm.updateReelFolders(if (key in vm.reelFolders) vm.reelFolders - key else vm.reelFolders + key) },
                            trailing = { if (key in vm.reelFolders) SfIcon("checkmark", "Selected") },
                        )
                    }
                }
            }
        }
    }
}

