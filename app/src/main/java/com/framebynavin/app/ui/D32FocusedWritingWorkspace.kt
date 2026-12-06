package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*

/** Focused view of the same parent-owned script draft. No separate journal. */
@Composable
internal fun D32FocusedWritingWorkspace(
    task: CreatorTask,
    beats: List<CreatorScriptBeat>,
    requestedBeatId: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onChange: (CreatorScriptBeat) -> Unit,
    onUnlock: (String) -> Unit,
) {
    val selectedId = WritingFocusPolicy.selectedId(beats, requestedBeatId)
    val beat = beats.singleOrNull { it.id == selectedId && selectedId.isNotBlank() }
    val guidance = remember(task.contentDna) { WritingFocusPolicy.guidance(task) }
    Text("Write", color = ProjectorIvory, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text("Develop one section at a time. Your outline and writing use the same draft.",
        color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
    Spacer(Modifier.height(12.dp))
    if (beat == null) {
        Text(if (beats.isEmpty()) "Start with one section. An outline is optional."
            else "The existing section identities need review before editing.",
            color = MutedText, fontSize = 14.sp)
        if (beats.isEmpty()) Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("Add first section") }
        return
    }
    val locked = beat.status == CreatorScriptBeatStatus.LOCKED
    val index = beats.indexOfFirst { it.id == selectedId }
    var chooseSection by rememberSaveable(task.id, selectedId) { mutableStateOf(false) }
    var showSupporting by rememberSaveable(task.id, selectedId) { mutableStateOf(false) }
    var showPrimary by rememberSaveable(task.id, selectedId) { mutableStateOf(beat.narration.isNotBlank()) }
    val previous = WritingFocusPolicy.adjacentId(beats, selectedId, -1)
    val next = WritingFocusPolicy.adjacentId(beats, selectedId, 1)
    val usage = WritingStudioPolicy.usage(task.workspace, selectedId)

    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface,
        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(14.dp)) {
            Text("SECTION ${index + 1} / ${beats.size} · ${beat.status.name}", color = MutedGold, fontSize = 11.sp)
            Text(beat.label.ifBlank { "Untitled section" }, color = ProjectorIvory, fontSize = 20.sp,
                fontWeight = FontWeight.Bold)
            TextButton(onClick = { chooseSection = !chooseSection },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d32-select-section")) {
                Text(if (chooseSection) "Hide sections" else "Choose section")
                Icon(if (chooseSection) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
            if (chooseSection) beats.forEachIndexed { position, candidate ->
                val unique = candidate.id.isNotBlank() && beats.count { it.id == candidate.id } == 1
                TextButton(onClick = { onSelect(candidate.id); chooseSection = false },
                    enabled = unique, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("${position + 1}. ${candidate.label.ifBlank { "Untitled section" }}")
                }
            }
            if (locked) {
                Text("Locked section · read only until unlocked", color = MutedGold, fontSize = 12.sp)
                TextButton(onClick = { onUnlock(selectedId) }) { Text("Unlock section") }
            }
        }
    }

    key(selectedId) {
        Spacer(Modifier.height(14.dp))
        if (guidance.emphasizeDirection) {
            D32WritingField("Creative intention", beat.purpose, !locked, "d32-write-purpose", 3) {
                onChange(beat.copy(purpose = it))
            }
            Spacer(Modifier.height(10.dp))
            D32WritingField(guidance.visualLabel, beat.visualNotes, !locked, "d32-write-visual", 4) {
                onChange(beat.copy(visualNotes = it))
            }
            Spacer(Modifier.height(10.dp))
            D32WritingField(guidance.cueLabel, beat.bRollNotes, !locked, "d32-write-cues", 4) {
                onChange(beat.copy(bRollNotes = it))
            }
            TextButton(onClick = { showPrimary = !showPrimary }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (showPrimary) "Hide optional text" else "Add or view optional text")
            }
        }
        Text(guidance.prompt, color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(8.dp))
        if (!guidance.emphasizeDirection || showPrimary) {
            D32WritingField(guidance.primaryLabel, beat.narration, !locked, "d32-write-primary", 8) {
                onChange(beat.copy(narration = it))
            }
        }
        if (usage.observations > 0) {
            Spacer(Modifier.height(10.dp))
            Text("${usage.observations} connected saved observations · ${usage.owners.size} stage owners",
                color = MutedGold, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { showSupporting = !showSupporting },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d32-write-support")) {
            Text(if (showSupporting) "Hide supporting notes" else "Supporting notes")
            Icon(if (showSupporting) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        }
        if (showSupporting) {
            Spacer(Modifier.height(8.dp))
            D32WritingField("Section name", beat.label, !locked, "d32-write-label", 1) { onChange(beat.copy(label = it)) }
            if (!guidance.emphasizeDirection) {
                Spacer(Modifier.height(8.dp))
                D32WritingField("Purpose or intention", beat.purpose, !locked, "d32-write-purpose", 2) { onChange(beat.copy(purpose = it)) }
                Spacer(Modifier.height(8.dp))
                D32WritingField(guidance.visualLabel, beat.visualNotes, !locked, "d32-write-visual", 3) { onChange(beat.copy(visualNotes = it)) }
                Spacer(Modifier.height(8.dp))
                D32WritingField(guidance.cueLabel, beat.bRollNotes, !locked, "d32-write-cues", 3) { onChange(beat.copy(bRollNotes = it)) }
            }
            Spacer(Modifier.height(8.dp))
            D32WritingField("On-screen text (optional)", beat.onScreenText, !locked, "d32-write-screen-text", 2) {
                onChange(beat.copy(onScreenText = it))
            }
        }
    }
    if (!locked) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = beat.status == CreatorScriptBeatStatus.READY,
                onClick = { onChange(beat.copy(status = if (beat.status == CreatorScriptBeatStatus.READY)
                    CreatorScriptBeatStatus.DRAFT else CreatorScriptBeatStatus.READY)) },
                label = { Text("Marked ready") }, modifier = Modifier.heightIn(min = 48.dp))
            TextButton(onClick = { onChange(beat.copy(status = CreatorScriptBeatStatus.LOCKED)) },
                modifier = Modifier.heightIn(min = 48.dp)) { Text("Lock") }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { previous?.let(onSelect) }, enabled = previous != null,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("d32-write-previous")) { Text("Previous") }
        Button(onClick = { next?.let(onSelect) }, enabled = next != null,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("d32-write-next"),
            colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("Next section") }
    }
    Spacer(Modifier.height(8.dp))
    Text("Switching sections does not save, publish or advance the workflow.", color = MutedText, fontSize = 12.sp)
}

@Composable
private fun D32WritingField(label: String, text: String, editable: Boolean, tag: String,
    minLines: Int, onChange: (String) -> Unit) {
    OutlinedTextField(value = text, onValueChange = onChange, readOnly = !editable,
        modifier = Modifier.fillMaxWidth().testTag(tag), label = { Text(label) },
        minLines = minLines, singleLine = minLines == 1, shape = RoundedCornerShape(14.dp))
}
