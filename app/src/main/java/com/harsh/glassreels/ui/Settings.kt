package com.harsh.glassreels.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.harsh.glassreels.data.LockMethod
import com.harsh.glassreels.data.SortMode
import com.harsh.glassreels.data.formatSize
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

val AccentColors = listOf(0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F, 0xFFFF9F0A, 0xFF30D158, 0xFF64D2FF).map { Color(it) }

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), color = GlasmioTheme.colors.secondaryContent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 6.dp))
}

@Composable
private fun SwitchRow(title: String, icon: String, checked: Boolean, first: Boolean = false, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    GlasmioListRow(
        title, systemName = icon, showTopSeparator = !first,
        onClick = { if (enabled) onChange(!checked) },
        trailing = { GlasmioSwitch(checked, onChange, enabled = enabled) },
    )
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = GlasmioTheme.colors.content, fontSize = 15.sp)
        content()
    }
}

@Composable
fun SettingsPage(
    vm: AppViewModel,
    bottomPad: Dp,
    onBack: () -> Unit,
    onSourceFolders: () -> Unit,
    onEnableAppLock: () -> Unit,
    onDisableAppLock: () -> Unit,
    onChangeSecret: () -> Unit,
    onRemoveSecret: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var licenses by remember { mutableStateOf(false) }
    var privacy by remember { mutableStateOf(false) }
    var folderSheet by remember { mutableStateOf(false) }
    var removeConfirm by remember { mutableStateOf(false) }
    val bioAvail = remember { biometricAvailable(activity) }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0.1.0" }
    val hiddenCount = vm.hidden.size
    val totalSize = remember(vm.all) { vm.all.sumOf { it.size } }
    var cache by remember { mutableStateOf(vm.cacheBytes()) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 8.dp, bottom = bottomPad)) {
        item {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlasmioIconButton(onClick = onBack) { SfIcon("chevron.left", "Back") }
                Text("Settings", color = colors.content, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }

        // ---------------- Appearance
        item { SectionTitle("Appearance") }
        item {
            Labeled("Theme") {
                GlasmioSegmentedControl(listOf(0 to "System", 1 to "Light", 2 to "Dark"), vm.themeMode, vm::updateTheme, Modifier.fillMaxWidth())
            }
            Labeled("Accent color") {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AccentColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(c).clickable { vm.updateAccent(i) },
                            contentAlignment = Alignment.Center,
                        ) { if (vm.accent == i) SfIcon("checkmark", "Selected accent", tint = Color.White, size = 16.dp) }
                    }
                }
            }
            Labeled("Glass intensity (clear to frosted)") { GlasmioSlider(vm.glassIntensity, vm::updateGlass, Modifier.fillMaxWidth()) }
            Labeled("Grid columns (thumbnail size)") {
                GlasmioSegmentedControl(listOf(2 to "2 per row", 3 to "3 per row"), vm.columns, vm::updateColumns, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList { SwitchRow("Reduce motion", "figure.walk.motion", vm.reduceMotion, first = true, onChange = vm::updateReduceMotion) }
            }
        }

        // ---------------- Library
        item { SectionTitle("Library") }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    GlasmioListRow("Rescan videos", detail = "${vm.all.size}", systemName = "arrow.clockwise", showTopSeparator = false, onClick = vm::refresh)
                    GlasmioListRow("Folder visibility", detail = if (vm.hiddenFolders.isEmpty()) "All shown" else "${vm.hiddenFolders.size} hidden", systemName = "folder", onClick = { folderSheet = true })
                    GlasmioListRow("Clear thumbnail cache", detail = formatSize(cache), systemName = "trash", onClick = { vm.clearThumbCache(); cache = vm.cacheBytes() })
                }
            }
            Labeled("Default sorting") {
                Column {
                    GlasmioGroupedList {
                        SortMode.entries.forEachIndexed { i, m ->
                            GlasmioListRow(m.label, showTopSeparator = i > 0, onClick = { vm.updateSort(m) }, trailing = { if (vm.sort == m) SfIcon("checkmark", "Selected") })
                        }
                    }
                }
            }
        }

        // ---------------- Reels
        item { SectionTitle("Reels") }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    SwitchRow("Shuffle playback", "shuffle", vm.reelShuffle, first = true) { vm.toggleReelShuffle() }
                    SwitchRow("Autoplay", "play.fill", vm.reelAutoplay, onChange = vm::updateReelAutoplay)
                    SwitchRow("Start muted", "speaker.slash.fill", vm.reelMuted, onChange = vm::updateReelMuted)
                    SwitchRow("Remember playback position", "clock", vm.rememberPos, onChange = vm::updateRememberPos)
                    SwitchRow("Subtitles", "captions.bubble", vm.subOn, onChange = vm::updateSubOn)
                    SwitchRow("Background audio", "headphones", vm.bgAudio, onChange = vm::updateBgAudio)
                    SwitchRow("Auto picture-in-picture", "pip.enter", vm.autoPip, onChange = vm::updateAutoPip)
                    GlasmioListRow("Source folders", detail = if (vm.reelFolders.isEmpty()) "All videos" else "${vm.reelFolders.size} selected", systemName = "folder", onClick = onSourceFolders)
                }
            }
        }

        // ---------------- Privacy & Security
        item { SectionTitle("Privacy & Security") }
        item {
            val configured = vm.auth.configured
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    SwitchRow("App lock", "lock.fill", vm.appLock && configured, first = true) { on -> if (on) onEnableAppLock() else onDisableAppLock() }
                    SwitchRow("Fingerprint", "touchid", vm.auth.biometric && configured, enabled = configured && bioAvail) { vm.auth.updateBiometric(it) }
                    GlasmioListRow(
                        "Hidden videos protection",
                        detail = when (vm.auth.method) { LockMethod.Pin -> "PIN"; LockMethod.Pattern -> "Pattern"; LockMethod.None -> "Not set" },
                        systemName = "lock.shield", onClick = onChangeSecret,
                    )
                }
            }
            if (vm.appLock && configured) {
                Labeled("Lock the app when I come back after") {
                    GlasmioSegmentedControl(listOf(0 to "Immediately", 30 to "30 sec", 300 to "5 min"), vm.autoLockSec, vm::updateAutoLock, Modifier.fillMaxWidth())
                }
            }
            if (configured) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    GlasmioGroupedList { GlasmioListRow("Remove PIN / pattern", systemName = "lock.open", showTopSeparator = false, onClick = { removeConfirm = true }) }
                }
            }
        }

        // ---------------- Performance (opt-in measurement on this phone)
        item { SectionTitle("Performance") }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    GlasmioListRow(
                        "Measure smoothness", detail = if (FrameMonitor.running) "Tap to stop" else "Tap to start",
                        systemName = "speedometer", showTopSeparator = false,
                        onClick = { if (FrameMonitor.running) FrameMonitor.stop() else FrameMonitor.start(activity) },
                    )
                }
            }
            Text(
                FrameMonitor.result ?: if (FrameMonitor.running) "Measuring... use the app (scroll, swipe reels, open sheets), then come back here and tap Stop." else "Start, use the app for a minute, then stop to see slow-frame statistics for this device.",
                color = colors.secondaryContent, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        // ---------------- Storage
        item { SectionTitle("Storage") }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    GlasmioListRow("Videos discovered", detail = "${vm.all.size}", systemName = "film", showTopSeparator = false)
                    GlasmioListRow("Hidden videos", detail = "$hiddenCount", systemName = "eye.slash")
                    GlasmioListRow("Library size", detail = formatSize(totalSize), systemName = "internaldrive")
                    GlasmioListRow("Thumbnail cache", detail = formatSize(cache), systemName = "photo")
                    GlasmioListRow("Refresh library", systemName = "arrow.clockwise", onClick = vm::refresh)
                }
            }
        }

        // ---------------- About
        item { SectionTitle("About") }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppLogo(76.dp)
                Spacer(Modifier.height(8.dp))
                Text("Glass Reels", color = colors.content, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Box(Modifier.padding(horizontal = 16.dp)) {
                GlasmioGroupedList {
                    GlasmioListRow("Glass Reels", detail = version, showTopSeparator = false)
                    GlasmioListRow("Check for updates", detail = vm.updateStatus ?: "", systemName = "arrow.triangle.2.circlepath", onClick = { vm.checkUpdate(true) })
                    SwitchRow("Auto-check on launch", "arrow.down.circle", vm.autoUpdate, onChange = vm::updateAutoUpdate)
                    GlasmioListRow("Glasmio framework", detail = "0.1.6", systemName = "sparkles")
                    GlasmioListRow("Privacy policy", systemName = "hand.raised", onClick = { privacy = true })
                    GlasmioListRow("Open-source licenses", systemName = "doc.text", onClick = { licenses = true })
                }
            }
        }
    }

    FolderVisibilitySheet(folderSheet, vm, onDismiss = { folderSheet = false })

    GlasmioAlertDialog(
        visible = privacy, onDismissRequest = { privacy = false }, title = "Privacy policy",
        message = "Glass Reels works offline. The only time it uses the internet is to ask GitHub whether a newer version exists and, when you tap Update, to download it. It has no account, no analytics and never uploads your videos or their metadata. Likes, saves, hidden status and collections are stored only on this phone. PINs and patterns are stored only as salted hashes.",
        buttons = listOf(GlasmioAlertButtonSpec("OK", { privacy = false })),
    )
    GlasmioAlertDialog(
        visible = licenses, onDismissRequest = { licenses = false }, title = "Open-source licenses",
        message = "Glasmio 0.1.6 (Apache License 2.0). AndroidX, Jetpack Compose, Media3 ExoPlayer and Biometric (Apache License 2.0). Full texts are in the project's licenses folder and THIRD_PARTY_NOTICES.md.",
        buttons = listOf(GlasmioAlertButtonSpec("OK", { licenses = false })),
    )
    GlasmioAlertDialog(
        visible = removeConfirm, onDismissRequest = { removeConfirm = false }, title = "Remove PIN / pattern?",
        message = "App lock will turn off. Hidden videos stay hidden; you will need to set a new PIN or pattern to open the vault again. You must unlock first.",
        buttons = listOf(
            GlasmioAlertButtonSpec("Cancel", { removeConfirm = false }, role = GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec("Continue", { removeConfirm = false; onRemoveSecret() }, role = GlasmioAlertButtonRole.Destructive),
        ),
    )
}

/** Choose which folders are excluded from the library, folders page and Reels (files are untouched). */
@Composable
private fun FolderVisibilitySheet(visible: Boolean, vm: AppViewModel, onDismiss: () -> Unit) {
    val folders = remember(vm.all) {
        vm.all.groupBy { it.folderKey }.map { (k, l) -> Triple(k, l.first().folderName, l.size) }.sortedBy { it.second.lowercase() }
    }
    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, title = "Folder visibility") {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(16.dp)) {
            item {
                if (folders.isEmpty()) EmptyState("folder", "No folders", "Folders appear after videos are scanned.")
                else GlasmioGroupedList {
                    folders.forEachIndexed { i, (key, name, count) ->
                        val shown = key !in vm.hiddenFolders
                        GlasmioListRow(
                            name, detail = "$count", systemName = "folder", showTopSeparator = i > 0,
                            onClick = { vm.updateHiddenFolders(if (shown) vm.hiddenFolders + key else vm.hiddenFolders - key) },
                            trailing = { GlasmioSwitch(shown, { vm.updateHiddenFolders(if (it) vm.hiddenFolders - key else vm.hiddenFolders + key) }) },
                        )
                    }
                }
            }
        }
    }
}

