package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*

/** Saved script only. This screen has no journal, recovery or save callback. */
@Composable
internal fun D32SavedScriptReader(task: CreatorTask, onClose: () -> Unit) {
    val studio = task.workspace.scriptStudio
    WorkspaceAdaptiveFrame {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.ArrowBack, "Close saved script", tint = ProjectorIvory)
            }
            Column(Modifier.weight(1f)) {
                Text("SCRIPT STUDIO · SAVED RECORD", color = MutedGold, fontSize = 12.sp)
                Text(task.title, color = ProjectorIvory, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = BacklotUX10Tokens.pageGutter, vertical = 12.dp)
            .testTag("d32-saved-script")) {
            Text("Read only · saved project", color = MutedGold, fontSize = 13.sp)
            Text("Your earlier drafts are not loaded or changed here.", color = MutedText, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            D32ProjectWritingContext(task)
            Spacer(Modifier.height(12.dp))
            if (studio == null) {
                D32SavedText("Saved opening", task.workspace.hook)
                D32SavedText("Saved body", task.workspace.script)
                if (task.workspace.hook.isBlank() && task.workspace.script.isBlank())
                    Text("No saved writing yet.", color = MutedText)
            } else {
                val opening = WritingStudioPolicy.opening(studio)
                val title = WritingStudioPolicy.title(studio)
                D32SavedText(if (title.explicitlySelected) "Selected title" else "Default title preview", title.text)
                D32SavedText(if (opening.explicitlySelected) "Selected opening" else "Default opening preview", opening.text)
                Text("${studio.readyBeatCount()} of ${studio.beats.size} sections marked ready or locked",
                    color = MutedText, fontSize = 13.sp)
                studio.beats.forEachIndexed { index, beat ->
                    Spacer(Modifier.height(10.dp))
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface,
                        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${index + 1}. ${beat.label.ifBlank { "Untitled section" }}",
                                color = ProjectorIvory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(beat.status.name, color = MutedGold, fontSize = 12.sp)
                            D32SavedText("Purpose", beat.purpose)
                            D32SavedText("Primary text", beat.narration)
                            D32SavedText("Visual notes", beat.visualNotes)
                            D32SavedText("Supporting cues", beat.bRollNotes)
                            D32SavedText("On-screen text", beat.onScreenText)
                            if (WritingContextPolicy.observations(task, studio.beats, beat.id).isNotEmpty())
                                D32SectionWritingContext(task, studio.beats, beat.id)
                        }
                    }
                }
                D32SavedText("Creator notes", studio.creatorNotes)
                if (studio.hooks.any { it.text.isNotBlank() }) {
                    Text("Saved opening alternatives", color = MutedGold, fontSize = 13.sp)
                    studio.hooks.forEach { D32SavedText(if (it.selected) "Selected" else "Alternative", it.text) }
                }
                if (studio.titles.any { it.text.isNotBlank() }) {
                    Text("Saved title alternatives", color = MutedGold, fontSize = 13.sp)
                    studio.titles.forEach { D32SavedText(if (it.selected) "Selected" else "Alternative", it.text) }
                }
                D32SavedText("Compiled primary text · opening shown separately", studio.compiledNarration())
                if (studio.isEmpty()) Text("No saved writing yet.", color = MutedText)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun D32SavedText(label: String, value: String) {
    if (value.isNotBlank()) {
        Spacer(Modifier.height(9.dp))
        Text(label, color = MutedGold, fontSize = 12.sp)
        Text(value, color = ProjectorIvory, fontSize = 15.sp, lineHeight = 22.sp)
    }
}
