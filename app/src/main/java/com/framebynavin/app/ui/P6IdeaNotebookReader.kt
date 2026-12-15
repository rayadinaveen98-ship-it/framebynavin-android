package com.framebynavin.app.ui

import android.os.Build
import android.view.WindowManager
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
    val host = LocalView.current.rootView
    // A full-width dialog can retain display-height bounds even when its
    // actual origin is inset below the status bar. Compare the dialog's
    // placed bottom against the host's usable screen frame, not local bounds.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        val dialogView = LocalView.current
        val density = LocalDensity.current
        var clippedBottomPx by remember { mutableIntStateOf(0) }
        Surface(
            Modifier.fillMaxSize().testTag("p6-idea-reader").onGloballyPositioned { layout ->
                val hostOrigin = IntArray(2).also(host::getLocationOnScreen)
                val dialogOrigin = IntArray(2).also(dialogView::getLocationOnScreen)
                val bars = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                val bottomInset = ViewCompat.getRootWindowInsets(host)
                    ?.getInsetsIgnoringVisibility(bars)?.bottom ?: 0
                // The reader has no text input. A previous editor's fading
                // keyboard must not shrink its fixed footer for the first open.
                val windowBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    host.context.getSystemService(WindowManager::class.java)
                        ?.currentWindowMetrics?.bounds?.bottom ?: (hostOrigin[1] + host.height)
                } else {
                    hostOrigin[1] + host.height
                }
                val safeBottom = windowBottom - bottomInset
                if (host.height > 0 && safeBottom > dialogOrigin[1]) {
                    clippedBottomPx = (dialogOrigin[1] + layout.size.height - safeBottom)
                        .coerceIn(0, layout.size.height)
                }
            },
            color = CinemaBlack,
        ) {
            Column(Modifier.fillMaxSize().padding(bottom = with(density) { clippedBottomPx.toDp() })) {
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
