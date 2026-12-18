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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.glassreels.data.Flag
import com.harsh.glassreels.data.VideoItem
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationBarWithTrailingItem
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight

enum class Tab { Home, Folders, Liked, Saved, Search }

private data class PageKey(val tab: Tab, val folder: String?, val collection: Long?)

@Composable
fun AppRoot(vm: AppViewModel, requestPermission: () -> Unit, requestDelete: (List<Long>) -> Unit) {
    val context = LocalContext.current
    val dark = when (vm.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

    GlasmioTheme(isDark = dark) {
        val colors = GlasmioTheme.colors
        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var folderKey by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionId by rememberSaveable { mutableStateOf<Long?>(null) }
        var searchOpen by remember { mutableStateOf(false) }
        var collectionSheet by remember { mutableStateOf(false) }
        var moreSheet by remember { mutableStateOf(false) }
        var newCollection by remember { mutableStateOf(false) }
        var deleteConfirm by remember { mutableStateOf(false) }
        val compact = remember { mutableFloatStateOf(0f) }
        val visible = remember(vm.all, vm.hidden) { vm.all.filter { it.id !in vm.hidden } }
        val selecting = vm.selection.isNotEmpty()
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val dockHeight = navInset + NavigationBarSurfaceHeight + 8.dp
        val contentBottom = dockHeight + 28.dp + if (selecting) 68.dp else 0.dp

        var collectionIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        LaunchedEffect(collectionId, vm.collections) {
            collectionIds = collectionId?.let { vm.collectionItems(it) } ?: emptySet()
        }

        BackHandler(enabled = !selecting && (folderKey != null || collectionId != null)) { folderKey = null; collectionId = null }
        BackHandler(enabled = selecting) { vm.clearSelection() }

        // Interim opener until the in-app Media3 player lands in the next phase.
        val openVideo: (VideoItem) -> Unit = { v ->
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(v.uri, "video/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No video player app found", Toast.LENGTH_SHORT).show()
            }
        }
        val openSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        }
        val selectedVideos = vm.all.filter { it.id in vm.selection }

        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = { _ ->
                Box(Modifier.fillMaxSize().background(colors.groupedBackground)) {
                    when {
                        vm.perm == Perm.Denied ->
                            PermissionPage(false, requestPermission, openSettings)
                        vm.loading && vm.all.isEmpty() ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlasmioProgressIndicator() }
                        else -> Crossfade(PageKey(tab, folderKey, collectionId), animationSpec = tween(220), label = "page") { page ->
                            when (page.tab) {
                                Tab.Home -> VideoGridPage(
                                    "Videos", visible, vm, contentBottom, "film", "No videos found",
                                    "Videos stored on this phone appear here automatically.", openVideo,
                                    banner = if (vm.perm == Perm.Partial) ({
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Showing only the videos you selected.", color = colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            GlasmioButton(onClick = requestPermission) { Text("Select more") }
                                        }
                                    }) else null,
                                )
                                Tab.Folders -> when {
                                    page.collection != null -> VideoGridPage(
                                        vm.collections.firstOrNull { it.id == page.collection }?.name ?: "Collection",
                                        visible.filter { it.id in collectionIds }, vm, contentBottom, "rectangle.stack",
                                        "Empty collection", "Select videos anywhere and choose Collection to add them here.",
                                        openVideo, onBack = { collectionId = null },
                                    )
                                    page.folder != null -> VideoGridPage(
                                        visible.firstOrNull { it.folderKey == page.folder }?.folderName ?: "Folder",
                                        visible.filter { it.folderKey == page.folder }, vm, contentBottom, "folder",
                                        "Folder is empty", "No visible videos in this folder.",
                                        openVideo, onBack = { folderKey = null },
                                    )
                                    else -> FoldersPage(
                                        vm, visible, contentBottom,
                                        onOpenFolder = { folderKey = it },
                                        onOpenCollection = { collectionId = it.id },
                                    )
                                }
                                Tab.Liked -> VideoGridPage(
                                    "Liked", visible.filter { it.id in vm.liked }, vm, contentBottom, "heart",
                                    "No liked videos", "Long-press videos and tap Like to collect them here.", openVideo,
                                )
                                Tab.Saved -> VideoGridPage(
                                    "Saved", visible.filter { it.id in vm.saved }, vm, contentBottom, "star",
                                    "No saved videos", "Saved videos are kept separately from Liked. Nothing is duplicated.", openVideo,
                                )
                                Tab.Search -> Unit
                            }
                        }
                    }
                }
            },
            overlayContent = { backdrop ->
                val tabs = remember(tab) {
                    listOf(
                        GlasmioTabItem(Tab.Home, "Home", if (tab == Tab.Home) SfSymbol.HouseFilled else SfSymbol.House),
                        GlasmioTabItem(Tab.Folders, "Folders", if (tab == Tab.Folders) SfSymbol.SquareStackFilled else SfSymbol.SquareStack),
                        GlasmioTabItem(Tab.Liked, "Liked", SfSymbol.Heart),
                        GlasmioTabItem(Tab.Saved, "Saved", if (tab == Tab.Saved) SfSymbol.StarFilled else SfSymbol.Star),
                    )
                }
                AnimatedVisibility(
                    visible = selecting,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dockHeight + 10.dp).padding(horizontal = 20.dp),
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    val allLiked = selectedVideos.isNotEmpty() && selectedVideos.all { it.id in vm.liked }
                    val allSaved = selectedVideos.isNotEmpty() && selectedVideos.all { it.id in vm.saved }
                    SelectionDock(
                        actions = listOf(
                            DockAction("trash", "Delete", colors.destructive) { deleteConfirm = true },
                            DockAction(if (allSaved) "star.fill" else "star", if (allSaved) "Unsave" else "Save") {
                                vm.setFlag(vm.selection, Flag.Save, !allSaved); vm.clearSelection()
                            },
                            DockAction(if (allLiked) "heart.fill" else "heart", if (allLiked) "Unlike" else "Like") {
                                vm.setFlag(vm.selection, Flag.Like, !allLiked); vm.clearSelection()
                            },
                            DockAction("rectangle.stack.badge.plus", "Collection") { collectionSheet = true },
                            DockAction("ellipsis", "More") { moreSheet = true },
                        ),
                        backdrop = backdrop,
                    )
                }

                GlasmioNavigationBarWithTrailingItem(
                    items = tabs,
                    trailingItem = GlasmioTabItem(Tab.Search, "Search", SfSymbol.Search),
                    selectedKey = tab,
                    onSelected = { t ->
                        if (t == Tab.Search) searchOpen = true else {
                            if (t != tab) { folderKey = null; collectionId = null }
                            tab = t
                        }
                    },
                    onReselect = { t -> if (t == Tab.Folders) { folderKey = null; collectionId = null } },
                    onExpand = {},
                    compactProgress = compact,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(horizontal = 20.dp).padding(bottom = 8.dp)
                        .padding(bottom = navInset),
                    backdrop = backdrop,
                )

                SearchSheet(searchOpen, vm, visible, onDismiss = { searchOpen = false }, onOpen = openVideo)

                CollectionSheet(
                    visible = collectionSheet, vm = vm,
                    onDismiss = { collectionSheet = false },
                    onPicked = { id -> vm.addToCollection(id, vm.selection); collectionSheet = false; vm.clearSelection() },
                    onNew = { collectionSheet = false; newCollection = true },
                )

                GlasmioBottomSheet(visible = moreSheet, onDismissRequest = { moreSheet = false }, fitContent = true, title = "More") {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) {
                        GlasmioGroupedList {
                            GlasmioListRow("Share", systemName = "square.and.arrow.up", showTopSeparator = false, onClick = {
                                moreSheet = false
                                val uris = ArrayList<Uri>(selectedVideos.map { it.uri })
                                if (uris.isNotEmpty()) {
                                    val send = if (uris.size == 1)
                                        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
                                    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                    send.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    context.startActivity(Intent.createChooser(send, "Share videos"))
                                }
                            })
                            GlasmioListRow("Remove from Liked", systemName = "heart.slash", onClick = {
                                vm.setFlag(vm.selection, Flag.Like, false); moreSheet = false; vm.clearSelection()
                            })
                            GlasmioListRow("Remove from Saved", systemName = "star.slash", onClick = {
                                vm.setFlag(vm.selection, Flag.Save, false); moreSheet = false; vm.clearSelection()
                            })
                        }
                    }
                }

                var newName by remember(newCollection) { mutableStateOf(TextFieldValue("")) }
                GlasmioAlertDialog(
                    visible = newCollection,
                    onDismissRequest = { newCollection = false },
                    title = "New collection",
                    message = "Videos are only referenced. Files are never moved or copied.",
                    buttons = listOf(
                        GlasmioAlertButtonSpec("Cancel", { newCollection = false }, role = GlasmioAlertButtonRole.Cancel),
                        GlasmioAlertButtonSpec("Create", {
                            vm.createCollection(newName.text, vm.selection); newCollection = false; vm.clearSelection()
                        }, enabled = newName.text.isNotBlank()),
                    ),
                ) { GlasmioAlertFieldGroup { GlasmioAlertTextField(newName, { newName = it }, placeholder = "Collection name") } }

                val n = vm.selection.size
                GlasmioAlertDialog(
                    visible = deleteConfirm,
                    onDismissRequest = { deleteConfirm = false },
                    title = if (n == 1) "Delete 1 video?" else "Delete $n videos?",
                    message = "This permanently deletes the original video file${if (n == 1) "" else "s"} from your phone. Android will ask you to confirm once more. To keep a video but remove it from view, use Hide instead.",
                    buttons = listOf(
                        GlasmioAlertButtonSpec("Cancel", { deleteConfirm = false }, role = GlasmioAlertButtonRole.Cancel),
                        GlasmioAlertButtonSpec("Delete", { deleteConfirm = false; requestDelete(vm.selection.toList()) }, role = GlasmioAlertButtonRole.Destructive),
                    ),
                )
            },
        )
    }
}
