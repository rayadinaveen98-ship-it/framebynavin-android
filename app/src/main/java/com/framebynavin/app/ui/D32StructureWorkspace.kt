package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*

/** Presentation only. Parent owns the single shared script draft. */
@Composable
internal fun D32StructureWorkspace(
    task: CreatorTask,
    beats: List<CreatorScriptBeat>,
    onAdd: () -> Unit,
    onInsertStarter: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onChange: (CreatorScriptBeat) -> Unit,
    onUnlock: (String) -> Unit,
    onRemove: (String) -> Unit,
    onWrite: (String) -> Unit,
) {
    Text("Structure", color = ProjectorIvory, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text("Arrange the work in your own order. Sections can contain text, direction or notes.",
        color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
    Spacer(Modifier.height(12.dp))
    if (beats.isEmpty()) {
        val starter = remember(task.contentDna) { WritingStudioPolicy.starterSections(task) }
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), color = CinemaSurface,
            border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
            Column(Modifier.padding(14.dp)) {
                Text("Optional starting structure", color = MutedGold, fontWeight = FontWeight.SemiBold)
                starter.forEachIndexed { index, item ->
                    Spacer(Modifier.height(8.dp))
                    Text("${index + 1}. ${item.label}", color = ProjectorIvory, fontSize = 14.sp)
                    Text(item.purpose, color = MutedText, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onInsertStarter, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("d32-insert-starter")) { Text("Use this structure") }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d32-add-section"),
        colors = ButtonDefaults.buttonColors(containerColor = RecRed)) {
        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text("Add section")
    }
    beats.forEachIndexed { index, beat ->
        key(beat.id, index.takeIf { beats.count { other -> other.id == beat.id } != 1 }) {
            val locked = beat.status == CreatorScriptBeatStatus.LOCKED
            val unique = beat.id.isNotBlank() && beats.count { it.id == beat.id } == 1
            val usage = WritingStudioPolicy.usage(task.workspace, beat.id)
            Spacer(Modifier.height(10.dp))
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface,
                border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SECTION ${index + 1} · ${beat.status.name}", color = MutedGold, fontSize = 11.sp)
                            Text(beat.label.ifBlank { "Untitled section" }, color = ProjectorIvory, fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = { onMove(index, -1) }, enabled = unique && index > 0) {
                            Icon(Icons.Outlined.KeyboardArrowUp, "Move section up")
                        }
                        IconButton(onClick = { onMove(index, 1) }, enabled = unique && index < beats.lastIndex) {
                            Icon(Icons.Outlined.KeyboardArrowDown, "Move section down")
                        }
                    }
                    if (unique) {
                        OutlinedTextField(value = beat.label, onValueChange = { onChange(beat.copy(label = it)) },
                            enabled = !locked, modifier = Modifier.fillMaxWidth(), label = { Text("Section name") }, singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = beat.purpose, onValueChange = { onChange(beat.copy(purpose = it)) },
                            enabled = !locked, modifier = Modifier.fillMaxWidth(), label = { Text("Purpose or intention") }, minLines = 2)
                    } else Text("Section identity needs review. Editing is unavailable.", color = MutedGold)
                    if (usage.observations > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text("${usage.observations} saved observations · ${usage.owners.size} stage owners",
                            color = MutedGold, fontSize = 12.sp)
                    }
                    if (unique) {
                        TextButton(onClick = { onWrite(beat.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (locked) "Read section" else "Write section")
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            if (locked) TextButton(onClick = { onUnlock(beat.id) }) { Text("Unlock") }
                            else TextButton(onClick = { onChange(beat.copy(status = CreatorScriptBeatStatus.LOCKED)) }) { Text("Lock") }
                            TextButton(onClick = { onRemove(beat.id) }, enabled = !locked) { Text("Remove") }
                        }
                        if (!locked) {
                            FilterChip(selected = beat.status == CreatorScriptBeatStatus.READY,
                                onClick = { onChange(beat.copy(status = if (beat.status == CreatorScriptBeatStatus.READY)
                                    CreatorScriptBeatStatus.DRAFT else CreatorScriptBeatStatus.READY)) },
                                label = { Text("Marked ready") }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text("Readiness and locks are your own creative decisions. They do not advance the project.", color = MutedText, fontSize = 12.sp)
}
