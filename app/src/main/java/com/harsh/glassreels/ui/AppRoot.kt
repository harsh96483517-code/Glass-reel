package com.harsh.glassreels.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import android.content.pm.ActivityInfo
import kotlinx.coroutines.delay
import com.harsh.glassreels.data.sortedByMode
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.glassreels.data.Flag
import com.harsh.glassreels.data.VideoItem
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.glasmioColorScheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioFloatingSearchButton
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.ui.CompactBottomControlIconSize
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.AspectRatioFrameLayout
import com.harsh.glassreels.data.formatSize
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.icons.SfIcon
import androidx.compose.foundation.layout.statusBarsPadding
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight

enum class Tab { Home, Folders, Reels, Liked, Saved, Search }

private enum class AuthFlow { None, Setup, Unlock }

private data class PageKey(val tab: Tab, val folder: String?, val collection: Long?)

/** Reel / player controls always use the dark glass look (white icons on the dark video), like the reference design. */
@Composable
private fun GlassTheme(dark: Boolean, vm: AppViewModel, content: @Composable () -> Unit) {
    val scheme = remember(dark, vm.accent) { glasmioColorScheme(dark).copy(primary = AccentColors[vm.accent.coerceIn(0, AccentColors.lastIndex)]) }
    val appearance = remember(vm.glassIntensity) { GlassAppearance(glassDiffusion = vm.glassIntensity) }
    GlasmioTheme(isDark = dark, colorScheme = scheme, appearance = appearance, content = content)
}

@Composable
fun AppRoot(vm: AppViewModel, requestPermission: () -> Unit, requestDelete: (List<Long>) -> Unit) {
    val context = LocalContext.current
    val dark = when (vm.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

    val scheme = remember(dark, vm.accent) { glasmioColorScheme(dark).copy(primary = AccentColors[vm.accent.coerceIn(0, AccentColors.lastIndex)]) }
    val appearance = remember(vm.glassIntensity) { GlassAppearance(glassDiffusion = vm.glassIntensity) }
    GlasmioTheme(isDark = dark, colorScheme = scheme, appearance = appearance) {
        val colors = GlasmioTheme.colors
        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var folderKey by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionId by rememberSaveable { mutableStateOf<Long?>(null) }
        var vault by remember { mutableStateOf(false) }
        var settings by remember { mutableStateOf(false) }
        var locked by remember { mutableStateOf(vm.appLock && vm.auth.configured) }
        var lastStop by remember { mutableLongStateOf(0L) }
        var searchOpen by remember { mutableStateOf(false) }
        var collectionSheet by remember { mutableStateOf(false) }
        var moreSheet by remember { mutableStateOf(false) }
        var newCollection by remember { mutableStateOf(false) }
        var deleteConfirm by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf<VideoItem?>(null) }
        var sourceSheet by remember { mutableStateOf(false) }
        var tuneSheet by remember { mutableStateOf(false) }
        var authFlow by remember { mutableStateOf(AuthFlow.None) }
        var pendingAuth by remember { mutableStateOf<(() -> Unit)?>(null) }
        val compact = remember { mutableFloatStateOf(0f) }
        val visible = remember(vm.all, vm.hidden, vm.hiddenFolders) { vm.all.filter { it.id !in vm.hidden && it.folderKey !in vm.hiddenFolders } }
        val hiddenVideos = remember(vm.all, vm.hidden) { vm.all.filter { it.id in vm.hidden } }
        val selecting = vm.selection.isNotEmpty()

        // ---- playback engine (single ExoPlayer, released with the app root)
        val activity = context as Activity
        val scope = rememberCoroutineScope()
        val pb = remember { Playback.get(context) }          // process-wide singleton, never released here
        val bri = remember { BrightnessState() }
        bri.window = activity.window
        bri.Apply()
        DisposableEffect(context) {
            val owner = context as? LifecycleOwner
            val obs = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_STOP) {
                    // Minimized / screen locked / another app: keep the sound (background audio) and drop video decoding.
                    // If the PiP window itself was dismissed (screen still on), the user is done with it: pause.
                    val interactive = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
                    when {
                        activity.isInPictureInPictureMode && interactive -> pb.pause()
                        !vm.bgAudio -> pb.pause()
                        else -> pb.applyVideoEnabled(false)
                    }
                    lastStop = System.currentTimeMillis()
                }
                if (e == Lifecycle.Event.ON_START) pb.applyVideoEnabled(true)
                if (e == Lifecycle.Event.ON_START && vm.appLock && vm.auth.configured && lastStop > 0 &&
                    System.currentTimeMillis() - lastStop >= vm.autoLockSec * 1000L) locked = true
            }
            owner?.lifecycle?.addObserver(obs)
            onDispose { owner?.lifecycle?.removeObserver(obs) }
        }

        // ---- Reels-style feed opened from Home / Folders / Liked / Saved / Search
        var feedList by remember { mutableStateOf<List<VideoItem>?>(null) }
        var feedStartId by remember { mutableLongStateOf(-1L) }
        val feedOpen = feedList != null
        val feedQueue = remember(feedList, vm.hidden) { feedList.orEmpty().filter { it.id !in vm.hidden } }
        val feedPager = rememberPagerState(pageCount = { feedQueue.size })
        LaunchedEffect(feedList) {
            val i = feedQueue.indexOfFirst { it.id == feedStartId }
            if (i >= 0) feedPager.scrollToPage(i)
        }
        LaunchedEffect(feedOpen, feedQueue.isEmpty()) { if (feedOpen && feedQueue.isEmpty()) feedList = null }
        fun closeFeed() {
            feedQueue.getOrNull(feedPager.settledPage)?.let { vm.savePosition(it.id, pb.positionMs, it.durationMs) }
            feedList = null
        }

        LaunchedEffect(locked) { if (locked) pb.pause() }
        val secure = vm.appLock && vm.auth.configured
        LaunchedEffect(secure) {
            val w = (context as Activity).window
            if (secure) w.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }

        // ---- in-app player state
        var playerList by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
        var playerId by remember { mutableLongStateOf(-1L) }
        var controlsVisible by remember { mutableStateOf(true) }
        var pokes by remember { mutableIntStateOf(0) }
        var landscape by remember { mutableStateOf(false) }
        val plist = remember(playerList, vm.hidden) { playerList.filter { it.id !in vm.hidden } }
        val playing: VideoItem? = if (playerId >= 0) plist.firstOrNull { it.id == playerId } else null
        val playerOpen = playerId >= 0
        val playerIdx = plist.indexOfFirst { it.id == playerId }

        fun closePlayer() {
            vm.savePosition(playerId, pb.positionMs, pb.durationMs)
            playerId = -1L; landscape = false
            if (tab != Tab.Reels && !feedOpen) pb.stop()
        }
        SideEffect { if (playerOpen) pb.queue = plist }
        LaunchedEffect(playing?.id) {
            playing?.let {
                pb.play(it, vm.savedPosition(it.id), false); pb.applyMuted(false); controlsVisible = true   // subtitle is attached right after start
            }
        }
        // Next / Previous pressed in the notification while the full player is open
        LaunchedEffect(pb.currentId) { if (playerOpen && pb.currentId >= 0 && pb.currentId != playerId && plist.any { it.id == pb.currentId }) playerId = pb.currentId }
        LaunchedEffect(vm.subOn) { pb.applySubsEnabled(vm.subOn) }

        // ---- subtitles: sheet + manual file picker
        var subSheet by remember { mutableStateOf(false) }
        var subMsg by remember { mutableStateOf<String?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val v = vm.all.firstOrNull { it.id == pb.currentId } ?: return@launch
                val name = Subs.displayName(context, uri) ?: "subtitle"
                try {
                    val sf = Subs.importFile(context, v.uri.toString(), uri, name)
                    pb.applySub(sf); vm.updateSubOn(true); pb.applySubsEnabled(true); subMsg = null
                } catch (e: Exception) { subMsg = e.message ?: "Couldn't load that subtitle file." }
            }
        }

        // ---- picture-in-picture + brightness lifetime + notification permission
        val videoScreen = playerOpen || feedOpen || tab == Tab.Reels
        LaunchedEffect(videoScreen, pb.isPlaying, pb.videoW, pb.videoH, vm.autoPip) {
            PipHub.enabled = videoScreen; PipHub.autoPip = vm.autoPip
            if (videoScreen) PipHub.update(activity, pb.isPlaying, pb.videoW, pb.videoH) else PipHub.clear(activity)
        }
        LaunchedEffect(videoScreen) { if (!videoScreen) bri.reset() }

        // ---- full screen: landscape option + true edge-to-edge (draws under the camera cut-out, e.g. Galaxy A16 5G)
        var reelFull by remember { mutableStateOf(false) }
        LaunchedEffect(videoScreen) { if (!videoScreen) reelFull = false }
        LaunchedEffect(reelFull) {
            activity.requestedOrientation = if (reelFull) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val rootView = LocalView.current
        LaunchedEffect(videoScreen, playerOpen) {
            val w = activity.window
            val ctl = WindowCompat.getInsetsController(w, rootView)
            if (videoScreen) {
                ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctl.hide(WindowInsetsCompat.Type.systemBars())
                w.attributes = w.attributes.also { it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
            } else {
                ctl.show(WindowInsetsCompat.Type.systemBars())
                w.attributes = w.attributes.also { it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT }
            }
        }
        // "Fit to screen": portrait videos cover the whole display (A16 5G 20:9), landscape videos stay whole.
        LaunchedEffect(vm.reelFill, playerOpen) {
            pb.smartFill = vm.reelFill && !playerOpen
            if (!playerOpen) pb.resize = AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

        // ---- app updates (GitHub Releases)
        LaunchedEffect(Unit) { if (vm.autoUpdate) vm.checkUpdate(false) }
        val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(videoScreen) {
            if (videoScreen && vm.bgAudio && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
                if (!sp.getBoolean("notif_asked", false)) { sp.edit().putBoolean("notif_asked", true).apply(); notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
        LaunchedEffect(playerOpen && playing == null) { if (playerOpen && playing == null) closePlayer() }
        LaunchedEffect(controlsVisible, pokes, pb.isPlaying, playerOpen) {
            if (playerOpen && controlsVisible && pb.isPlaying) { delay(3000); controlsVisible = false }
        }
        LaunchedEffect(tab, playerOpen, feedOpen) { if (tab != Tab.Reels && !playerOpen && !feedOpen) pb.stop() }

        // ---- Reels queue (stable order; hiding only removes the item)
        var reelSeed by remember { mutableIntStateOf(0) }
        val byId = remember(vm.all) { vm.all.associateBy { it.id } }
        val reelOrder = remember(vm.all, vm.hiddenFolders, vm.reelFolders, vm.reelShuffle, reelSeed) {
            val src = vm.all.filter { it.id !in vm.hidden && it.folderKey !in vm.hiddenFolders && (vm.reelFolders.isEmpty() || it.folderKey in vm.reelFolders) }
            (if (vm.reelShuffle) src.shuffled() else src.sortedByDescending { it.dateAdded }).map { it.id }
        }
        val reelQueue = remember(reelOrder, vm.hidden, byId) { reelOrder.mapNotNull { byId[it] }.filter { it.id !in vm.hidden } }
        val reelsPager = rememberPagerState(pageCount = { reelQueue.size })
        LaunchedEffect(reelSeed, vm.reelFolders, vm.reelShuffle) { if (reelQueue.isNotEmpty()) reelsPager.scrollToPage(0) }

        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val dockHeight = navInset + NavigationBarSurfaceHeight + 8.dp
        val contentBottom = dockHeight + 28.dp + if (selecting) 68.dp else 0.dp

        var collectionIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        LaunchedEffect(collectionId, vm.collections) { collectionIds = collectionId?.let { vm.collectionItems(it) } ?: emptySet() }

        // Back is always one step: Reels / Liked / Saved / Folders -> Home (leaving Reels also stops the video).
        BackHandler(enabled = tab != Tab.Home && !selecting && !playerOpen && !feedOpen && !vault && !settings && folderKey == null && collectionId == null) { tab = Tab.Home }
        BackHandler(enabled = !selecting && !playerOpen && (folderKey != null || collectionId != null)) { folderKey = null; collectionId = null }
        BackHandler(enabled = !selecting && !playerOpen && vault) { vault = false }
        BackHandler(enabled = !selecting && !playerOpen && settings) { settings = false }
        BackHandler(enabled = selecting) { vm.clearSelection() }
        BackHandler(enabled = feedOpen && !playerOpen && !selecting) { closeFeed() }
        BackHandler(enabled = playerOpen) { closePlayer() }
        BackHandler(enabled = reelFull && !playerOpen) { reelFull = false }

        fun openVideo(v: VideoItem, list: List<VideoItem>) {
            playerList = list.ifEmpty { listOf(v) }
            playerId = v.id
        }
        // Each page swipes through ITS OWN videos (a folder opens only that folder, Liked only liked, ...), in the grid's order.
        val feedFrom: (List<VideoItem>) -> (VideoItem) -> Unit = { list -> { v -> feedStartId = v.id; feedList = list.sortedByMode(vm.sort) } }
        val openFromVault: (VideoItem) -> Unit = { v -> openVideo(v, hiddenVideos) }
        val openSettings = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        val selectedVideos = vm.all.filter { it.id in vm.selection }

        fun shareVideos(list: List<VideoItem>) {
            val uris = ArrayList<Uri>(list.map { it.uri })
            if (uris.isEmpty()) return
            val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            send.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, "Share"))
        }

        /** Hiding needs a PIN/pattern first so hidden videos can always be recovered. */
        fun hideWithAuth(ids: List<Long>, after: () -> Unit = {}) {
            val act = { vm.setFlag(ids, Flag.Hidden, true); after() }
            if (vm.auth.configured) act() else { pendingAuth = act; authFlow = AuthFlow.Setup }
        }
        fun openVault() {
            if (vm.auth.configured) { pendingAuth = { vault = true; vm.clearSelection() }; authFlow = AuthFlow.Unlock }
            else { pendingAuth = { vault = true }; authFlow = AuthFlow.Setup }
        }

        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = { _ ->
                Box(Modifier.fillMaxSize().background(if (playerOpen || feedOpen || tab == Tab.Reels) Color.Black else colors.groupedBackground)) {
                    // Pages hold glass controls (buttons, sliders, switches). They must not be recorded into the
                    // backdrop they sample, so every page gets its own host over a flat color.
                    GlasmioBackdropHost(
                        sampledColor = if (playerOpen || feedOpen || tab == Tab.Reels) Color.Black else colors.groupedBackground,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    when {
                        playerOpen -> PlayerPage(pb, vm, bri, controlsVisible) { controlsVisible = !controlsVisible; pokes++ }
                        feedOpen -> ReelsPage(feedQueue, feedPager, pb, vm, bri, onSource = {})
                        vm.perm == Perm.Denied -> PermissionPage(false, requestPermission, openSettings)
                        vm.loading && vm.all.isEmpty() ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlasmioProgressIndicator() }
                        settings -> SettingsPage(
                            vm, contentBottom, onBack = { settings = false },
                            onSourceFolders = { sourceSheet = true },
                            onEnableAppLock = {
                                if (vm.auth.configured) vm.updateAppLock(true)
                                else { pendingAuth = { vm.updateAppLock(true) }; authFlow = AuthFlow.Setup }
                            },
                            onDisableAppLock = { pendingAuth = { vm.updateAppLock(false) }; authFlow = AuthFlow.Unlock },
                            onChangeSecret = {
                                if (vm.auth.configured) { pendingAuth = { authFlow = AuthFlow.Setup }; authFlow = AuthFlow.Unlock }
                                else authFlow = AuthFlow.Setup
                            },
                            onRemoveSecret = { pendingAuth = { vm.disableLock() }; authFlow = AuthFlow.Unlock },
                        )
                        vault -> VideoGridPage(
                            "Hidden", hiddenVideos, vm, contentBottom, "eye.slash", "Nothing hidden",
                            "Videos you hide are kept here. Originals are never deleted.", openFromVault,
                            onBack = { vault = false },
                        )
                        tab == Tab.Reels -> ReelsPage(reelQueue, reelsPager, pb, vm, bri, onSource = { sourceSheet = true })
                        else -> Crossfade(PageKey(tab, folderKey, collectionId), animationSpec = tween(if (vm.reduceMotion) 0 else 220), label = "page") { page ->
                            when (page.tab) {
                                Tab.Home -> VideoGridPage(
                                    "Videos", visible, vm, contentBottom, "film", "No videos found",
                                    "Videos stored on this phone appear here automatically.", feedFrom(visible),
                                    onVault = ::openVault,
                                    onSettings = { settings = true },
                                    banner = if (vm.perm == Perm.Partial) ({
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Showing only the videos you selected.", color = colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            GlasmioButton(onClick = requestPermission) { Text("Select more") }
                                        }
                                    }) else null,
                                )
                                Tab.Folders -> when {
                                    page.collection != null -> {
                                        // Lists are built once per change (not on every recomposition of the whole screen).
                                        val list = remember(visible, collectionIds) { visible.filter { it.id in collectionIds } }
                                        VideoGridPage(
                                            vm.collections.firstOrNull { it.id == page.collection }?.name ?: "Collection",
                                            list, vm, contentBottom, "rectangle.stack",
                                            "Empty collection", "Select videos anywhere and choose Collection to add them here.",
                                            feedFrom(list), onBack = { collectionId = null },
                                        )
                                    }
                                    page.folder != null -> {
                                        val list = remember(visible, page.folder) { visible.filter { it.folderKey == page.folder } }
                                        VideoGridPage(
                                            list.firstOrNull()?.folderName ?: "Folder",
                                            list, vm, contentBottom, "folder",
                                            "Folder is empty", "No visible videos in this folder.",
                                            feedFrom(list), onBack = { folderKey = null },
                                        )
                                    }
                                    else -> FoldersPage(vm, visible, contentBottom, onOpenFolder = { folderKey = it }, onOpenCollection = { collectionId = it.id })
                                }
                                Tab.Liked -> {
                                    val list = remember(visible, vm.liked) { visible.filter { it.id in vm.liked } }
                                    VideoGridPage(
                                        "Liked", list, vm, contentBottom, "heart",
                                        "No liked videos", "Long-press videos and tap Like to collect them here.", feedFrom(list),
                                    )
                                }
                                Tab.Saved -> {
                                    val list = remember(visible, vm.saved) { visible.filter { it.id in vm.saved } }
                                    VideoGridPage(
                                        "Saved", list, vm, contentBottom, "star",
                                        "No saved videos", "Saved videos are kept separately from Liked. Nothing is duplicated.", feedFrom(list),
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                    }
                }
            },
            overlayContent = { backdrop ->
                if (PipHub.inPip) return@GlasmioBackdropHost      // floating window shows only the video
                BrightnessIndicator(bri, backdrop, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp))
                val tabs = remember(tab) {
                    listOf(
                        GlasmioTabItem(Tab.Home, "Home", if (tab == Tab.Home) SfSymbol.HouseFilled else SfSymbol.House),
                        GlasmioTabItem(Tab.Folders, "Folders", if (tab == Tab.Folders) SfSymbol.SquareStackFilled else SfSymbol.SquareStack),
                        GlasmioTabItem(Tab.Liked, "Liked", SfSymbol.Heart),
                        GlasmioTabItem(Tab.Saved, "Saved", if (tab == Tab.Saved) SfSymbol.StarFilled else SfSymbol.Star),
                    )
                }

                if (!playerOpen && feedOpen) {
GlassTheme(true, vm) {
                    ReelsControls(
                        feedQueue, feedPager, pb, vm, backdrop, navInset + 8.dp,
                        onInfo = { info = it }, onSource = {},
                        onHide = { v -> hideWithAuth(listOf(v.id)) },
                        showShuffle = false, showSource = false,
                        fullScreen = reelFull, onFullScreen = { reelFull = !reelFull },
                        onBack = { closeFeed() },
                        onSubs = { subSheet = true },
                        onPip = { PipHub.enter(activity, pb.isPlaying, pb.videoW, pb.videoH) },
                    )
}
                }
                if (!playerOpen && !feedOpen) {
                    if (tab == Tab.Reels && !vault) {
GlassTheme(true, vm) {
                        ReelsControls(
                            reelQueue, reelsPager, pb, vm, backdrop, navInset + 14.dp,
                            onBack = { tab = Tab.Home },
                            onInfo = { info = it }, onSource = { sourceSheet = true },
                            onHide = { v -> hideWithAuth(listOf(v.id)) },
                            fullScreen = reelFull, onFullScreen = { reelFull = !reelFull },
                            onSubs = { subSheet = true },
                            onPip = { PipHub.enter(activity, pb.isPlaying, pb.videoW, pb.videoH) },
                        )
}
                    }
                    if (tab != Tab.Reels) {
                    AnimatedVisibility(
                        visible = selecting,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dockHeight + 10.dp).padding(horizontal = 20.dp),
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                    ) {
                        val allLiked = selectedVideos.isNotEmpty() && selectedVideos.all { it.id in vm.liked }
                        val allSaved = selectedVideos.isNotEmpty() && selectedVideos.all { it.id in vm.saved }
                        val actions = if (vault) listOf(
                            DockAction("trash", "Delete", colors.destructive) { deleteConfirm = true },
                            DockAction("eye", "Unhide") { vm.setFlag(vm.selection, Flag.Hidden, false); vm.clearSelection() },
                            DockAction("square.and.arrow.up", "Share") { shareVideos(selectedVideos) },
                        ) else listOf(
                            DockAction("trash", "Delete", colors.destructive) { deleteConfirm = true },
                            DockAction("eye.slash", "Hide") { hideWithAuth(vm.selection.toList()) { vm.clearSelection() } },
                            DockAction(if (allSaved) "star.fill" else "star", if (allSaved) "Unsave" else "Save") {
                                vm.setFlag(vm.selection, Flag.Save, !allSaved); vm.clearSelection()
                            },
                            DockAction(if (allLiked) "heart.fill" else "heart", if (allLiked) "Unlike" else "Like") {
                                vm.setFlag(vm.selection, Flag.Like, !allLiked); vm.clearSelection()
                            },
                            DockAction("rectangle.stack.badge.plus", "Collection") { collectionSheet = true },
                            DockAction("ellipsis", "More") { moreSheet = true },
                        )
                        SelectionDock(actions = actions, backdrop = backdrop)
                    }

                    // Dock = capsule (Home, Folders, Liked, Saved) + two round glass buttons: Reels, then Search.
GlassTheme(dark || videoScreen, vm) {
                    Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(horizontal = 12.dp).padding(bottom = 8.dp).padding(bottom = navInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlasmioNavigationBar(
                            items = tabs,
                            selectedKey = tab,
                            onSelected = { t ->
                                if (t != tab) { folderKey = null; collectionId = null; vault = false; settings = false; vm.clearSelection() }
                                tab = t
                            },
                            onReselect = { t ->
                                if (t == Tab.Folders) { folderKey = null; collectionId = null }
                                vault = false; settings = false
                            },
                            onExpand = {},
                            compactProgress = compact,
                            compactSize = CompactBottomControlSize,
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f).height(NavigationBarSurfaceHeight),
                        )
                        GlasmioIconButton(
                            onClick = {
                                if (tab != Tab.Reels) { folderKey = null; collectionId = null; vault = false; settings = false; vm.clearSelection() }
                                reelSeed++
                                tab = Tab.Reels
                            },
                            backdrop = backdrop,
                            style = GlassSurfaceStyle.Navigation,
                            nativeNavigationFlex = true,
                            modifier = Modifier.size(NavigationBarSurfaceHeight),
                        ) {
                            SfIcon(
                                SfSymbol.PlayFilled, contentDescription = "Reels", size = CompactBottomControlIconSize,
                                tint = if (tab == Tab.Reels) colors.accent else colors.content,
                            )
                        }
                        GlasmioFloatingSearchButton(
                            compactProgress = compact, onClick = { searchOpen = true },
                            contentDescription = "Search", backdrop = backdrop,
                        )
                    }
}
                    }
                } else if (playing != null) {
GlassTheme(true, vm) {
                    PlayerControls(
                        visible = controlsVisible, pb = pb, vm = vm, video = playing,
                        hasPrev = playerIdx > 0, hasNext = playerIdx in 0 until plist.lastIndex, backdrop = backdrop,
                        onPoke = { pokes++ },
                        onBack = { closePlayer() },
                        onPrev = { plist.getOrNull(playerIdx - 1)?.let { playerId = it.id } },
                        onNext = { plist.getOrNull(playerIdx + 1)?.let { playerId = it.id } },
                        onInfo = { info = playing },
                        onShare = { shareVideos(listOf(playing)) },
                        onRotate = {
                            landscape = !landscape
                            activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        },
                        onTune = { tuneSheet = true },
                        onSubs = { subSheet = true },
                        onPip = { PipHub.enter(activity, pb.isPlaying, pb.videoW, pb.videoH) },
                        onHide = {
                            val next = plist.getOrNull(playerIdx + 1) ?: plist.getOrNull(playerIdx - 1)
                            hideWithAuth(listOf(playing.id)) { if (next != null) playerId = next.id }
                        },
                    )
}
                }

GlassTheme(dark || videoScreen, vm) {
                SearchSheet(searchOpen, vm, visible, onDismiss = { searchOpen = false }, onOpen = feedFrom(visible))
                CollectionSheet(
                    visible = collectionSheet, vm = vm, onDismiss = { collectionSheet = false },
                    onPicked = { id -> vm.addToCollection(id, vm.selection); collectionSheet = false; vm.clearSelection() },
                    onNew = { collectionSheet = false; newCollection = true },
                )
                VideoInfoSheet(info, onDismiss = { info = null })
                ReelSourceSheet(sourceSheet, vm, visible, onDismiss = { sourceSheet = false })
                TuneSheet(tuneSheet, pb, bri, onDismiss = { tuneSheet = false })
                SubtitleSheet(
                    visible = subSheet, pb = pb, vm = vm, message = subMsg,
                    onLoadFile = { picker.launch(arrayOf("*/*")) },
                    onRemove = {
                        scope.launch {
                            val v = vm.all.firstOrNull { it.id == pb.currentId } ?: return@launch
                            Subs.remove(context, v.uri.toString())
                            pb.applySub(Subs.find(context, v.uri.toString(), v.name))
                        }
                    },
                    onDismiss = { subSheet = false; subMsg = null },
                )
}

                GlasmioBottomSheet(visible = moreSheet, onDismissRequest = { moreSheet = false }, fitContent = true, title = "More") {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) {
                        GlasmioGroupedList {
                            GlasmioListRow("Share", systemName = "square.and.arrow.up", showTopSeparator = false, onClick = { moreSheet = false; shareVideos(selectedVideos) })
                            GlasmioListRow("Remove from Liked", systemName = "heart.slash", onClick = { vm.setFlag(vm.selection, Flag.Like, false); moreSheet = false; vm.clearSelection() })
                            GlasmioListRow("Remove from Saved", systemName = "star.slash", onClick = { vm.setFlag(vm.selection, Flag.Save, false); moreSheet = false; vm.clearSelection() })
                        }
                    }
                }

                var newName by remember(newCollection) { mutableStateOf(TextFieldValue("")) }
                GlasmioAlertDialog(
                    visible = newCollection, onDismissRequest = { newCollection = false },
                    title = "New collection", message = "Videos are only referenced. Files are never moved or copied.",
                    buttons = listOf(
                        GlasmioAlertButtonSpec("Cancel", { newCollection = false }, role = GlasmioAlertButtonRole.Cancel),
                        GlasmioAlertButtonSpec("Create", { vm.createCollection(newName.text, vm.selection); newCollection = false; vm.clearSelection() }, enabled = newName.text.isNotBlank()),
                    ),
                ) { GlasmioAlertFieldGroup { GlasmioAlertTextField(newName, { newName = it }, placeholder = "Collection name") } }

                val n = vm.selection.size
                GlasmioAlertDialog(
                    visible = deleteConfirm, onDismissRequest = { deleteConfirm = false },
                    title = if (n == 1) "Delete 1 video?" else "Delete $n videos?",
                    message = "This permanently deletes the original video file${if (n == 1) "" else "s"} from your phone. Android will ask you to confirm once more. To keep a video but remove it from view, use Hide instead.",
                    buttons = listOf(
                        GlasmioAlertButtonSpec("Cancel", { deleteConfirm = false }, role = GlasmioAlertButtonRole.Cancel),
                        GlasmioAlertButtonSpec("Delete", { deleteConfirm = false; requestDelete(vm.selection.toList()) }, role = GlasmioAlertButtonRole.Destructive),
                    ),
                )

                // ---- authentication overlays (above everything)
                if (authFlow != AuthFlow.None) {
                    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                        if (authFlow == AuthFlow.Setup) {
                            SecretSetup(
                                vm.auth,
                                onDone = { authFlow = AuthFlow.None; pendingAuth?.invoke(); pendingAuth = null },
                                onCancel = { authFlow = AuthFlow.None; pendingAuth = null },
                            )
                        } else {
                            LockScreen(
                                vm.auth, "Hidden videos",
                                onSuccess = { authFlow = AuthFlow.None; pendingAuth?.invoke(); pendingAuth = null },
                                onCancel = { authFlow = AuthFlow.None; pendingAuth = null },
                            )
                        }
                    }
                }
                GlasmioAlertDialog(
                    visible = vm.updateDialog && vm.update != null,
                    onDismissRequest = { vm.hideUpdateDialog() },
                    title = "Update available",
                    message = vm.update?.let { u ->
                        "Glass Reels ${u.tag} is ready (${formatSize(u.size)})." +
                            (if (u.notes.isNotBlank()) "\n\n" + u.notes.take(280) else "") +
                            (if (vm.updateProgress >= 0f) "\n\nDownloading… ${(vm.updateProgress * 100).toInt()}%" else "") +
                            (vm.updateStatus?.let { "\n\n$it" } ?: "")
                    } ?: "",
                    buttons = listOf(
                        GlasmioAlertButtonSpec("Later", { vm.hideUpdateDialog() }, role = GlasmioAlertButtonRole.Cancel),
                        GlasmioAlertButtonSpec(if (vm.updateProgress >= 0f) "Downloading…" else "Update now", { vm.downloadUpdate() }, enabled = vm.updateProgress < 0f),
                    ),
                )

                if (locked) {
                    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                        LockScreen(vm.auth, "Glass Reels is locked", onSuccess = { locked = false }, onCancel = null)
                    }
                }
            },
        )
    }
}
