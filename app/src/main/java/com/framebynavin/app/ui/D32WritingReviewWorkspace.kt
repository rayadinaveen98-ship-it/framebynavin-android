package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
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

/** Read-first projection of the current shared draft, not a second editor. */
@Composable
internal fun D32WritingReviewWorkspace(
    task: CreatorTask,
    studio: CreatorScriptStudio,
    unsaved: Boolean,
    onOpenSection: (String) -> Unit,
    onOpenWritingTools: () -> Unit,
    onOpenStructure: () -> Unit,
) {
    val guidance = WritingFocusPolicy.guidance(task)
    val readiness = WritingReviewPolicy.readiness(studio)
    val opening = WritingStudioPolicy.opening(studio)
    val title = WritingStudioPolicy.title(studio)
    val body = WritingReviewPolicy.body(studio)

    Text("Review", color = ProjectorIvory, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text(if (unsaved) "Current working draft · includes unsaved edits" else "Current saved writing",
        color = MutedGold, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
    Text("Read your work in sequence and decide what needs refinement.",
        color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)

    Spacer(Modifier.height(12.dp))
    D32ReviewCard {
        Text("Creative readiness", color = ProjectorIvory, fontWeight = FontWeight.SemiBold)
        Text(WritingReviewPolicy.statusLabel(task, studio.status), color = MutedGold, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Text("${readiness.total} sections · ${readiness.draft} draft · ${readiness.ready} ready · ${readiness.locked} locked",
            color = ProjectorIvory, fontSize = 14.sp, lineHeight = 21.sp)
        if (readiness.total > 0) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { readiness.markedReadyOrLocked.toFloat() / readiness.total },
                modifier = Modifier.fillMaxWidth(), color = MutedGold, trackColor = CinemaLine)
            Spacer(Modifier.height(6.dp))
            Text("${readiness.markedReadyOrLocked} of ${readiness.total} marked ready or locked",
                color = MutedText, fontSize = 12.sp)
        }
        Text("These are creator-declared states, not a quality check or project completion.",
            color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
    }

    Spacer(Modifier.height(12.dp))
    D32ReviewCard {
        Text("Title and opening", color = ProjectorIvory, fontWeight = FontWeight.SemiBold)
        D32ReviewText(if (title.explicitlySelected) "Selected title" else "Default title preview", title.text)
        D32ReviewText(if (opening.explicitlySelected) "Selected opening" else "Default opening preview", opening.text)
        if (title.text.isBlank() && opening.text.isBlank())
            Text("No title or opening is needed unless it serves this work.", color = MutedText, fontSize = 13.sp)
        if ((title.text.isNotBlank() && !title.explicitlySelected) || (opening.text.isNotBlank() && !opening.explicitlySelected))
            Text("Default previews use the existing fallback alternative, not an explicit selection.", color = MutedText, fontSize = 12.sp)
        TextButton(onClick = onOpenWritingTools, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Openings and title alternatives")
        }
    }

    Spacer(Modifier.height(12.dp))
    D32ReviewCard {
        Text("Primary text", color = ProjectorIvory, fontWeight = FontWeight.SemiBold)
        Text("Opening is shown separately and is not automatically included in this body.",
            color = MutedText, fontSize = 12.sp)
        if (body.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(body, color = ProjectorIvory, fontSize = 16.sp, lineHeight = 26.sp,
                modifier = Modifier.testTag("d32-review-body"))
            Spacer(Modifier.height(8.dp))
            Text("Approx. ${studio.wordCount()} whitespace-separated words", color = MutedText, fontSize = 12.sp)
        } else Text("No primary text. A section may consist entirely of creative direction or notes.",
            color = MutedText, fontSize = 13.sp)
    }

    Spacer(Modifier.height(18.dp))
    Text("Section flow", color = ProjectorIvory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (studio.beats.isEmpty()) {
        Text("No sections yet. Start with Structure, or leave writing empty if it is not needed.",
            color = MutedText, fontSize = 13.sp)
        TextButton(onClick = onOpenStructure) { Text("Open Structure") }
    }
    studio.beats.forEachIndexed { index, beat ->
        val unique = WritingReviewPolicy.canOpenSection(studio, beat.id)
        key(beat.id, index.takeUnless { unique }) {
            var expanded by rememberSaveable(task.id, beat.id, index.takeUnless { unique }) {
                mutableStateOf(guidance.emphasizeDirection || (beat.narration.isBlank() && WritingReviewPolicy.hasDirection(beat)))
            }
            Spacer(Modifier.height(10.dp))
            D32ReviewCard {
                Text("SECTION ${index + 1} · ${beat.status.name}", color = MutedGold, fontSize = 11.sp)
                Text(beat.label.ifBlank { "Untitled section" }, color = ProjectorIvory, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold)
                D32ReviewText("Purpose or intention", beat.purpose)
                if (beat.narration.isBlank() && !WritingReviewPolicy.hasDirection(beat))
                    Text("Outline only", color = MutedText, fontSize = 12.sp)
                val usage = WritingStudioPolicy.usage(task.workspace, beat.id)
                if (unique && usage.observations > 0)
                    Text("${usage.observations} linked saved observations", color = MutedGold, fontSize = 12.sp)
                if (beat.narration.isNotBlank() || beat.visualNotes.isNotBlank() || beat.bRollNotes.isNotBlank() || beat.onScreenText.isNotBlank()) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (expanded) "Hide section details" else "View section details")
                        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    if (expanded) {
                        D32ReviewText(guidance.primaryLabel, beat.narration)
                        D32ReviewText(guidance.visualLabel, beat.visualNotes)
                        D32ReviewText(guidance.cueLabel, beat.bRollNotes)
                        D32ReviewText("On-screen text", beat.onScreenText)
                    }
                }
                if (unique) TextButton(onClick = { onOpenSection(beat.id) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (beat.status == CreatorScriptBeatStatus.LOCKED) "Read section" else "Refine section")
                } else Text("Section identity needs review. Editing destination unavailable.",
                    color = MutedText, fontSize = 12.sp)
            }
        }
    }
    if (studio.creatorNotes.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        D32ReviewCard { D32ReviewText("Creator notes", studio.creatorNotes) }
    }
    Spacer(Modifier.height(10.dp))
    Text("Reviewing does not commit the script, change its status or advance the project. Local draft recovery remains active.",
        color = MutedText, fontSize = 12.sp)
}

@Composable
private fun D32ReviewCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface,
        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun D32ReviewText(label: String, value: String) {
    if (value.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(label, color = MutedGold, fontSize = 12.sp)
        Text(value, color = ProjectorIvory, fontSize = 15.sp, lineHeight = 22.sp)
    }
}
