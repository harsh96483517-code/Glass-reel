package com.harsh.glassreels.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.harsh.glassreels.data.sortedByMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.glassreels.data.FolderInfo
import com.harsh.glassreels.data.SortMode
import com.harsh.glassreels.data.VideoCollection
import com.harsh.glassreels.data.VideoItem
import com.harsh.glassreels.data.formatSize
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioTextField

@Composable
private fun SortMenu(vm: AppViewModel) {
    var open by remember { mutableStateOf(false) }
    GlasmioMenu(
        expanded = open,
        onExpandedChange = { open = it },
        itemCount = SortMode.entries.size,
        anchor = { toggle -> GlasmioIconButton(onClick = toggle) { SfIcon("arrow.up.arrow.down", "Sort videos") } },
    ) { backdrop, close ->
        SortMode.entries.forEach { m ->
            GlasmioMenuItem(m.label, { vm.updateSort(m); close() }, systemName = if (m == vm.sort) "checkmark" else null, backdrop = backdrop)
        }
    }
}

/** Library grid / list used by Home, Folder detail, Liked, Saved and Collections. */
@Composable
fun VideoGridPage(
    title: String,
    videos: List<VideoItem>,
    vm: AppViewModel,
    bottomPadding: Dp,
    emptyIcon: String,
    emptyTitle: String,
    emptyText: String,
    onOpen: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onVault: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    banner: (@Composable () -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val selecting = vm.selection.isNotEmpty()
    val sorted = remember(videos, vm.sort) { videos.sortedByMode(vm.sort) }
    val columns = if (vm.listMode) 1 else vm.columns
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val totalSize = remember(videos) { videos.sumOf { it.size } }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onBack != null && !selecting) {
                        GlasmioIconButton(onClick = onBack) { SfIcon("chevron.left", "Back") }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (selecting) "${vm.selection.size} selected" else title,
                            color = colors.content, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                        if (!selecting) {
                            Text(
                                "${videos.size} video${if (videos.size == 1) "" else "s"} · ${formatSize(totalSize)}",
                                color = colors.secondaryContent, fontSize = 13.sp,
                            )
                        }
                    }
                    if (selecting) {
                        val allSelected = sorted.isNotEmpty() && vm.selection.size >= sorted.size
                        GlasmioButton(onClick = { if (allSelected) vm.clearSelection() else vm.selectAll(sorted.map { it.id }) }) {
                            Text(if (allSelected) "Deselect all" else "Select all")
                        }
                        GlasmioIconButton(onClick = vm::clearSelection) { SfIcon("xmark", "Cancel selection") }
                    }
                }
                if (!selecting) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        if (onVault != null) GlasmioIconButton(onClick = onVault) { SfIcon("lock.fill", "Hidden videos vault") }
                        if (onSettings != null) GlasmioIconButton(onClick = onSettings) { SfIcon("gearshape", "Settings") }
                        SortMenu(vm)
                        GlasmioIconButton(onClick = vm::toggleList) {
                            SfIcon(if (vm.listMode) "square.grid.2x2" else "list.bullet", if (vm.listMode) "Grid layout" else "List layout")
                        }
                        if (!vm.listMode) {
                            GlasmioButton(onClick = vm::toggleColumns) { Text("${vm.columns}×") }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (banner != null) item(span = { GridItemSpan(maxLineSpan) }, key = "banner") { banner() }
        if (sorted.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty") { EmptyState(emptyIcon, emptyTitle, emptyText) }
        } else if (vm.listMode) {
            items(sorted, key = { it.id }, contentType = { "row" }) { v ->
                VideoRow(
                    v, v.id in vm.selection, selecting,
                    onClick = { if (selecting) vm.toggleSelect(v.id) else onOpen(v) },
                    onLongClick = { vm.toggleSelect(v.id) },
                )
            }
        } else {
            items(sorted, key = { it.id }, contentType = { "cell" }) { v ->
                VideoCell(
                    v, v.id in vm.selection, selecting, v.id in vm.liked, v.id in vm.saved,
                    onClick = { if (selecting) vm.toggleSelect(v.id) else onOpen(v) },
                    onLongClick = { vm.toggleSelect(v.id) },
                )
            }
        }
    }
}

@Composable
fun FoldersPage(
    vm: AppViewModel,
    videos: List<VideoItem>,
    bottomPadding: Dp,
    onOpenFolder: (String) -> Unit,
    onOpenCollection: (VideoCollection) -> Unit,
) {
    val colors = GlasmioTheme.colors
    var byCount by remember { mutableStateOf(false) }
    var newDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<VideoCollection?>(null) }
    val folders = remember(videos, byCount) {
        videos.groupBy { it.folderKey }.map { (key, list) ->
            FolderInfo(key, list.first().folderName, list.size, list.maxByOrNull { it.dateAdded }!!)
        }.let { if (byCount) it.sortedByDescending { f -> f.count } else it.sortedBy { f -> f.name.lowercase() } }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Folders", color = colors.content, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("${folders.size} folder${if (folders.size == 1) "" else "s"}", color = colors.secondaryContent, fontSize = 13.sp)
                }
                GlasmioButton(onClick = { byCount = !byCount }) { Text(if (byCount) "Most videos" else "A–Z") }
            }
        }
        if (folders.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyState("folder", "No folders yet", "Folders that contain videos will appear here automatically.") }
        }
        items(folders, key = { "f:" + it.key }) { f -> FolderCard(f, onClick = { onOpenFolder(f.key) }) }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Collections", color = colors.content, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                GlasmioIconButton(onClick = { newDialog = true }) { SfIcon("plus", "New collection") }
            }
        }
        if (vm.collections.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Create a collection to group videos without moving or copying any file. Select videos, then use Collection in the action dock.",
                    color = colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        items(vm.collections, key = { "c:" + it.id }) { c ->
            CollectionCard(c, onClick = { onOpenCollection(c) }, onLongClick = { deleteTarget = c })
        }
    }

    var name by remember(newDialog) { mutableStateOf(TextFieldValue("")) }
    GlasmioAlertDialog(
        visible = newDialog,
        onDismissRequest = { newDialog = false },
        title = "New collection",
        message = "Collections only reference your videos. Files are never moved or copied.",
        buttons = listOf(
            GlasmioAlertButtonSpec("Cancel", { newDialog = false }, role = GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec("Create", { vm.createCollection(name.text); newDialog = false }, enabled = name.text.isNotBlank()),
        ),
    ) {
        GlasmioAlertFieldGroup { GlasmioAlertTextField(name, { name = it }, placeholder = "Collection name") }
    }
    val target = deleteTarget
    GlasmioAlertDialog(
        visible = target != null,
        onDismissRequest = { deleteTarget = null },
        title = "Delete collection?",
        message = "Only the collection \"${target?.name.orEmpty()}\" is removed. Your videos stay where they are.",
        buttons = listOf(
            GlasmioAlertButtonSpec("Cancel", { deleteTarget = null }, role = GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec("Delete collection", { target?.let { vm.deleteCollection(it.id) }; deleteTarget = null }, role = GlasmioAlertButtonRole.Destructive),
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionCard(c: VideoCollection, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = GlasmioTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.elevatedBackground)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SfIcon("rectangle.stack", null, tint = colors.accent, size = 24.dp)
        Column {
            Text(c.name, color = colors.content, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("${c.count} video${if (c.count == 1) "" else "s"}", color = colors.secondaryContent, fontSize = 11.sp)
        }
    }
}

@Composable
fun PermissionPage(partial: Boolean, onRequest: () -> Unit, onSettings: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AppLogo(84.dp, Modifier.align(Alignment.TopCenter).padding(top = 120.dp))
        EmptyState(
            icon = "video.badge.checkmark",
            title = if (partial) "Limited access" else "Allow video access",
            text = "Glass Reels reads the videos stored on this phone to build your library. Everything stays on the device; nothing is uploaded and no internet is used.",
            action = "Allow access",
            onAction = onRequest,
        )
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp)) {
            GlasmioButton(onClick = onSettings) { Text("Open app settings") }
        }
    }
}

/** Bottom-rising search sheet. Works fully offline over the scanned library. */
@Composable
fun SearchSheet(
    visible: Boolean,
    vm: AppViewModel,
    videos: List<VideoItem>,
    onDismiss: () -> Unit,
    onOpen: (VideoItem) -> Unit,
) {
    val colors = GlasmioTheme.colors
    var query by remember(visible) { mutableStateOf("") }
    // Search text is lower-cased ONCE per library change (not once per video per key press), and the filtering runs on a
    // background thread after a short pause, so typing stays smooth with thousands of videos.
    val index by produceState(emptyList<Pair<VideoItem, String>>(), videos, visible) {
        value = if (!visible) emptyList() else withContext(Dispatchers.Default) {
            videos.map { v ->
                v to buildString {
                    append(v.name.lowercase()); append('\u0000'); append(v.folderName.lowercase()); append('\u0000')
                    append(v.mime.lowercase()); append('\u0000'); append(v.width).append('x').append(v.height)
                    if (v.height >= 2160) append(" 4k")
                    if (v.height in 1080..2159) append(" 1080p")
                }
            }
        }
    }
    var results by remember { mutableStateOf(emptyList<VideoItem>()) }
    LaunchedEffect(query, index) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) { results = emptyList(); return@LaunchedEffect }
        delay(90)                                           // restarts on every key press
        results = withContext(Dispatchers.Default) { index.filter { it.second.contains(q) }.map { it.first } }
    }

    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, title = "Search videos") {
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp).padding(top = 12.dp)) {
            GlasmioTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = "Search name, folder or details",
                trailing = if (query.isNotEmpty()) ({
                    Box(Modifier.clickable { query = "" }) { SfIcon("xmark.circle.fill", "Clear search", tint = colors.tertiaryContent, size = 20.dp) }
                }) else null,
            )
            Spacer(Modifier.height(12.dp))
            if (query.isBlank()) {
                if (vm.history.isEmpty()) {
                    EmptyState("magnifyingglass", "Search your library", "Find videos by name, folder or resolution. Works offline.")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent", color = colors.secondaryContent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        GlasmioButton(onClick = vm::clearHistory) { Text("Clear history") }
                    }
                    Spacer(Modifier.height(8.dp))
                    GlasmioGroupedList {
                        vm.history.forEachIndexed { i, h ->
                            GlasmioListRow(h, systemName = "clock", showTopSeparator = i > 0, onClick = { query = h })
                        }
                    }
                }
            } else if (results.isEmpty()) {
                EmptyState("magnifyingglass", "No results", "Nothing matches \"$query\".")
            } else {
                Text("${results.size} result${if (results.size == 1) "" else "s"}", color = colors.secondaryContent, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(results, key = { it.id }) { v ->
                        VideoRow(v, false, false, onClick = { vm.commitSearch(query); onDismiss(); onOpen(v) }, onLongClick = {})
                    }
                }
            }
        }
    }
}

/** Pick a collection (or create one) for the current selection. */
@Composable
fun CollectionSheet(visible: Boolean, vm: AppViewModel, onDismiss: () -> Unit, onPicked: (Long) -> Unit, onNew: () -> Unit) {
    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, fitContent = true, title = "Add to collection") {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Add to collection", color = GlasmioTheme.colors.content, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            GlasmioGroupedList {
                GlasmioListRow("New collection…", systemName = "plus", showTopSeparator = false, onClick = onNew)
                vm.collections.forEach { c ->
                    GlasmioListRow(c.name, detail = "${c.count}", systemName = "rectangle.stack", onClick = { onPicked(c.id) })
                }
            }
        }
    }
}
