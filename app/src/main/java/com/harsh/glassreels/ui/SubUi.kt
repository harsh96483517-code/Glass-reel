package com.harsh.glassreels.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

val SubColors = listOf(0xFFFFFFFF, 0xFFFFEB3B, 0xFF80DEEA, 0xFFA5D6A7, 0xFFFFB74D, 0xFFCFCFCF).map { it.toInt() }

/** Subtitles drawn as Compose text from the player's cues: full control of size, colour, background and position, any script. */
@Composable
fun SubtitleOverlay(pb: Playback, vm: AppViewModel, bottomPad: Dp, modifier: Modifier = Modifier) {
    if (!vm.subOn || pb.cue.isBlank()) return
    val align = when (vm.subPos) { 0 -> Alignment.TopCenter; 1 -> Alignment.Center; else -> Alignment.BottomCenter }
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp), contentAlignment = align) {
        Text(
            pb.cue,
            color = Color(vm.subColor), fontSize = vm.subSize.sp, lineHeight = (vm.subSize * 1.3f).sp,
            textAlign = TextAlign.Center, fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 8f)),
            modifier = Modifier
                .padding(top = if (vm.subPos == 0) 96.dp else 0.dp, bottom = if (vm.subPos == 2) bottomPad else 0.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = vm.subBg))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun SubtitleSheet(
    visible: Boolean, pb: Playback, vm: AppViewModel, message: String?,
    onLoadFile: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    GlasmioBottomSheet(visible = visible, onDismissRequest = onDismiss, title = "Subtitles") {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                GlasmioGroupedList {
                    GlasmioListRow(
                        "Subtitles", systemName = "captions.bubble", showTopSeparator = false,
                        onClick = { vm.updateSubOn(!vm.subOn) },
                        trailing = { GlasmioSwitch(vm.subOn, vm::updateSubOn) },
                    )
                }
            }
            item {
                Text(
                    message ?: pb.subLabel?.let { "Loaded: $it" } ?: if (pb.tracks.isEmpty()) "No subtitle found for this video." else "Subtitle tracks found.",
                    color = colors.secondaryContent, fontSize = 13.sp,
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlasmioButton(onClick = onLoadFile) { Text("Load file (SRT / ASS)") }
                    if (pb.subLabel != null) GlasmioButton(onClick = onRemove) { Text("Remove") }
                }
            }
            if (pb.tracks.isNotEmpty()) item {
                GlasmioGroupedList {
                    pb.tracks.forEachIndexed { i, t ->
                        GlasmioListRow(
                            t.label, showTopSeparator = i > 0,
                            onClick = { pb.selectTrack(t); vm.updateSubOn(true) },
                            trailing = { if (t.selected && vm.subOn) SfIcon("checkmark", "Selected") },
                        )
                    }
                }
            }
            item {
                Text("Text size  ${vm.subSize.toInt()}", color = colors.content, fontSize = 14.sp)
                GlasmioSlider((vm.subSize - 12f) / 28f, { vm.updateSubSize(12f + it.coerceIn(0f, 1f) * 28f) }, Modifier.fillMaxWidth())
            }
            item {
                Text("Colour", color = colors.content, fontSize = 14.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SubColors.forEach { c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(c)).clickable { vm.updateSubColor(c) },
                            contentAlignment = Alignment.Center,
                        ) { if (vm.subColor == c) SfIcon("checkmark", "Selected colour", tint = Color.Black, size = 16.dp) }
                    }
                }
            }
            item {
                Text("Background  ${(vm.subBg * 100).toInt()}%", color = colors.content, fontSize = 14.sp)
                GlasmioSlider(vm.subBg, { vm.updateSubBg(it.coerceIn(0f, 1f)) }, Modifier.fillMaxWidth())
            }
            item {
                Text("Position", color = colors.content, fontSize = 14.sp)
                GlasmioSegmentedControl(
                    listOf(0 to "Top", 1 to "Center", 2 to "Bottom"), vm.subPos, vm::updateSubPos,
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            item {
                Text(
                    "Subtitle preview · उपशीर्षक · العربية · 字幕",
                    color = Color(vm.subColor), fontSize = vm.subSize.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = maxOf(vm.subBg, 0.35f))).padding(12.dp),
                )
            }
        }
    }
}
