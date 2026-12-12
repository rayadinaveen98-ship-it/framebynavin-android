package com.framebynavin.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.StageEditorSession
import com.framebynavin.app.data.CreatorStageDraftStore
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Review or export retained records only. Never reapply or delete them. */
@Composable
internal fun D33EarlierStageDrafts(session: StageEditorSession) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember(session) { mutableStateOf(false) }
    var records by remember(session) { mutableStateOf(emptyList<CreatorStageDraftStore.HeldStagePreview>()) }
    var unreadable by remember(session) { mutableStateOf(0) }
    var message by remember(session) { mutableStateOf("") }
    var busy by remember(session) { mutableStateOf(false) }
    var pending by remember(session) { mutableStateOf<Pair<String, String>?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val selected = pending
        pending = null
        if (uri != null && selected != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val latest = session.journal.heldRawForExport(session.projectId, session.templateId,
                            session.stageId, selected.first)
                        check(latest == selected.second) { "Earlier draft changed. Review it again before export." }
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "Cannot open export destination." }
                            .use { it.write(selected.second.toByteArray(Charsets.UTF_8)); it.flush() }
                    }
                }
                message = if (result.isSuccess) "Original draft exported. The retained copy is unchanged."
                    else result.exceptionOrNull()?.message ?: "Export failed. The retained copy is unchanged."
                busy = false
            }
        }
    }
    TextButton(onClick = {
        open = true
        busy = true
        message = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val previews = session.journal.heldPreviews(session.projectId, session.templateId, session.stageId)
                    val total = session.journal.heldCount(session.projectId, session.templateId, session.stageId)
                    previews to (total - previews.size).coerceAtLeast(0)
                }
            }
            result.onSuccess { records = it.first; unreadable = it.second }
                .onFailure { message = it.message ?: "Could not review earlier drafts." }
            busy = false
        }
    }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).testTag("d33-review-earlier-stage")) {
        Text("REVIEW EARLIER STAGE DRAFTS", color = MutedGold)
    }
    if (open) AlertDialog(
        onDismissRequest = { if (!busy && pending == null) open = false },
        title = { Text("Earlier stage drafts") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("These are retained drafts, not the saved stage. Export or manually review them; nothing is applied or removed.")
                if (busy) CircularProgressIndicator()
                if (message.isNotBlank()) Text(message, color = MutedGold)
                if (unreadable > 0) Text("$unreadable record(s) have unreadable or mismatched identity. Original records remain retained; they cannot be displayed or exported here.", color = RecRed)
                if (!busy && records.isEmpty() && unreadable == 0) Text("No earlier drafts found.")
                records.forEachIndexed { index, record ->
                    HorizontalDivider(color = CinemaLine)
                    Text("Draft ${index + 1} · revision ${record.revision}", color = MutedGold)
                    val work = record.work
                    if (work == null) Text("Content cannot be decoded. Original owner-verified JSON can still be exported.")
                    else {
                        if (work.notes.isNotBlank()) Text(work.notes)
                        work.checklist.forEach { Text(it.title + " · " + it.status.name, fontSize = 13.sp) }
                        work.evidence.forEach {
                            Text(listOf(it.claim, it.timecode, it.notes).filter(String::isNotBlank).joinToString(" · "), fontSize = 13.sp)
                        }
                        work.decisions.forEach { Text("Decision: " + it.text, fontSize = 13.sp) }
                        Text("${work.linkedReferenceIds.size} source links · ${work.linkedAssetIds.size} asset links · ${work.linkedDeliverableIds.size} output links", color = MutedText, fontSize = 12.sp)
                    }
                    TextButton(enabled = !busy && pending == null, onClick = {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { checkNotNull(session.journal.heldRawForExport(session.projectId,
                                    session.templateId, session.stageId, record.sourceId)) { "The selected draft is no longer available." } }
                            }
                            busy = false
                            result.onSuccess {
                                pending = record.sourceId to it
                                runCatching { exporter.launch("backlot-earlier-stage-draft.json") }
                                    .onFailure { pending = null; message = "Could not open the export picker." }
                            }.onFailure { message = it.message ?: "Could not read the retained draft." }
                        }
                    }) { Text("EXPORT ORIGINAL JSON", color = MutedGold) }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy && pending == null, onClick = { open = false }) { Text("CLOSE") } },
    )
}
