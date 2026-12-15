package com.framebynavin.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.framebynavin.app.data.CreatorIdea
import com.framebynavin.app.data.IdeaStatus
import com.framebynavin.app.data.IdeaVaultLabels
import com.framebynavin.app.data.WeeklyScheduleEngine
import com.framebynavin.app.ui.theme.*

@Composable
internal fun P6IdeaNotebookReader(
    idea: CreatorIdea,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onConvert: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onOpenProject: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    // Let the dialog decor bound the content to the usable window. An
    // edge-to-edge dialog was measured at display height but drawn below
    // the status bar, putting the fixed project action beyond the nav bar.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        Surface(Modifier.fillMaxSize().testTag("p6-idea-reader"), color = CinemaBlack) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.ArrowBack, "Back to ideas", tint = ProjectorIvory) }
                    Text("Idea", modifier = Modifier.weight(1f), color = ProjectorIvory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Idea options", tint = ProjectorIvory) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit idea") }, onClick = { menu = false; onEdit() })
                            if (idea.status != IdeaStatus.ARCHIVED)
                                DropdownMenuItem(text = { Text("Archive") }, onClick = { menu = false; onArchive() })
                            DropdownMenuItem(text = { Text("Move to Recently Deleted", color = RecRed) }, onClick = { menu = false; onDelete() })
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(IdeaVaultLabels.status(idea.status), color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text(idea.title, color = ProjectorIvory, fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                                if (idea.notes.isNotBlank()) Text(idea.notes, color = ProjectorIvory, fontSize = 16.sp, lineHeight = 25.sp)
                            }
                        }
                        if (idea.hasOriginalRecording) VoiceIdeaPlaybackControl(idea = idea, expanded = true)
                        Surface(color = CinemaSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CinemaLine)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(IdeaVaultLabels.category(idea.category), color = MutedGold, fontSize = 12.sp)
                                if (idea.topic.isNotBlank()) Text(idea.topic, color = MutedText, fontSize = 13.sp)
                                Text(listOf(idea.platformHint, idea.formatHint).filter { it.isNotBlank() }.joinToString(" · "), color = MutedText, fontSize = 13.sp)
                                if (idea.reminderAtMillis > 0L) Text("Revisit reminder · " + WeeklyScheduleEngine.dueLabel(idea.reminderAtMillis), color = MutedGold, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("p6-idea-reader-edit"),
                            shape = RoundedCornerShape(12.dp)) { Text("Edit idea") }
                    }
                }
                if (onOpenProject != null || (idea.status != IdeaStatus.ARCHIVED && idea.status != IdeaStatus.CONVERTED && idea.projectTaskId.isBlank())) {
                    Surface(color = CinemaSurfaceRaised) {
                        Button(onClick = onOpenProject ?: onConvert,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 52.dp).testTag("p6-idea-reader-project"),
                            colors = ButtonDefaults.buttonColors(containerColor = RecRed, contentColor = CinemaBlack), shape = RoundedCornerShape(14.dp)) {
                            Text(if (onOpenProject != null) "OPEN PROJECT" else "MAKE A PROJECT", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
