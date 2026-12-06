package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*
import java.util.UUID

/** Shared library view. Edits are staged in the existing Plan draft, not committed here. */
@Composable
internal fun D31SourceLibrary(
    task: CreatorTask,
    references: List<CreatorProjectReference>,
    onChange: (List<CreatorProjectReference>) -> Unit,
    savedOnly: Boolean = false,
) {
    val context = LocalContext.current
    val editable = !savedOnly && ResearchDeskPolicy.editable(task)
    val sources = if (editable) references else task.workspace.references
    val revision = task.workspace.revision
    var query by rememberSaveable(task.id, revision) { mutableStateOf("") }
    var detailId by rememberSaveable(task.id, revision) { mutableStateOf<String?>(null) }
    var editId by rememberSaveable(task.id, revision) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(task.id, revision) { mutableStateOf(false) }
    var label by rememberSaveable(task.id, revision) { mutableStateOf("") }
    var url by rememberSaveable(task.id, revision) { mutableStateOf("") }
    var originalLabel by rememberSaveable(task.id, revision) { mutableStateOf("") }
    var originalUrl by rememberSaveable(task.id, revision) { mutableStateOf("") }
    var discardPrompt by rememberSaveable(task.id, revision) { mutableStateOf(false) }
    var removeId by rememberSaveable(task.id, revision) { mutableStateOf<String?>(null) }
    var openError by remember(task.id, revision) { mutableStateOf<String?>(null) }
    val visible = remember(sources, query) { ResearchDeskPolicy.searchSources(sources, query) }
    val template = remember(task) { CreatorWorkflowEngine.templateFor(task) }
    val observations = remember(task) { ResearchDeskPolicy.observations(task) }
    val ambiguous = sources.any { it.id.isBlank() } || sources.map { it.id }.distinct().size != sources.size
    val canChange = editable && !ambiguous

    fun beginEdit(source: CreatorProjectReference?) {
        editId = source?.id
        label = source?.label.orEmpty()
        url = source?.url.orEmpty()
        originalLabel = label
        originalUrl = url
        discardPrompt = false
        editing = true
        detailId = null
    }

    fun closeEditor() {
        if (label != originalLabel || url != originalUrl) discardPrompt = true
        else editing = false
    }

    Text("Research Desk", color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Text("Sources · your shared project library", color = MutedGold, fontSize = 14.sp)
    Text(if (editable) "Collect useful links, then connect them to your creative work. Links are not independently verified."
        else "Saved sources · read only. Links are not independently verified.",
        color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("d31-source-search"),
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        label = { Text("Find a source") }, singleLine = true,
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                Icon(Icons.Outlined.Close, "Clear search")
            }
        })
    Spacer(Modifier.height(12.dp))
    if (canChange) {
        Button(onClick = { beginEdit(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("d31-add-source"), colors = ButtonDefaults.buttonColors(containerColor = RecRed)) {
            Icon(Icons.Outlined.AddLink, null)
            Spacer(Modifier.width(8.dp))
            Text("Add source")
        }
        Spacer(Modifier.height(8.dp))
        Text("Add or edit here, then save the Plan to commit changes.", color = MutedText, fontSize = 12.sp)
    }
    if (ambiguous) Text("Some saved source identities need review. Editing is unavailable; original records are retained.",
        color = MutedGold, fontSize = 13.sp)
    openError?.let { Text(it, color = RecRed, fontSize = 13.sp) }
    Spacer(Modifier.height(12.dp))
    Text("${visible.size} of ${sources.size} sources", color = MutedText, fontSize = 12.sp)
    if (visible.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(if (sources.isEmpty()) "No sources collected yet. Start with one useful link."
            else "No matching sources. Try a different search.", color = MutedText, fontSize = 14.sp)
    }
    visible.forEach { source ->
        val usage = ResearchDeskPolicy.sourceUsage(task.workspace, source.id)
        Spacer(Modifier.height(8.dp))
        Surface(onClick = {
            if (!ambiguous) { detailId = source.id; openError = null }
        }, enabled = !ambiguous, modifier = Modifier.fillMaxWidth().testTag("d31-source-" + source.id),
            shape = RoundedCornerShape(16.dp), color = CinemaSurface,
            border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
            Column(Modifier.padding(14.dp)) {
                Text(source.label.ifBlank { source.url.ifBlank { "Untitled source" } },
                    color = ProjectorIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(source.url.ifBlank { "Missing URL · needs correction" }, color = MutedText, fontSize = 12.sp,
                    maxLines = 2)
                Text(if (usage.stages.isEmpty()) "Not linked yet"
                    else "${usage.observationCount} observations · ${usage.stages.size} linked stages",
                    color = MutedGold, fontSize = 12.sp)
                if (!CreatorWorkspaceLinkRules.isWebUrl(source.url)) Text("Link unavailable · review URL",
                    color = MutedGold, fontSize = 12.sp)
            }
        }
    }

    val detail = sources.singleOrNull { it.id == detailId }
    if (detail != null && !editing && removeId == null) {
        val usage = ResearchDeskPolicy.sourceUsage(task.workspace, detail.id)
        AlertDialog(onDismissRequest = { detailId = null }, containerColor = CinemaSurfaceRaised,
            title = { Text(detail.label.ifBlank { "Source details" }, color = ProjectorIvory) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(detail.url.ifBlank { "No URL recorded" }, color = MutedText)
                    if (CreatorWorkspaceLinkRules.isWebUrl(detail.url)) {
                        TextButton(onClick = { openError = CreatorWorkspaceExternalOpen.openSource(context, detail.url) }) {
                            Text("Open original link")
                        }
                    } else Text("This link cannot be opened. Correct it to use it.", color = MutedGold)
                    openError?.let { Text(it, color = RecRed, fontSize = 13.sp) }
                    Spacer(Modifier.height(12.dp))
                    Text("Connected work", color = ProjectorIvory, fontWeight = FontWeight.Bold)
                    Text("${usage.observationCount} saved observations · ${usage.stages.size} linked stages",
                        color = MutedGold, fontSize = 13.sp)
                    usage.stages.forEach { key ->
                        val stage = template.stages.firstOrNull { it.id == key.stageId && key.templateId == template.id }
                        Text(stage?.label ?: "Historical stage · ${key.stageId}", color = MutedText, fontSize = 13.sp)
                    }
                    observations.filter { it.evidence.referenceId == detail.id }.forEach { record ->
                        Spacer(Modifier.height(8.dp))
                        Text(record.evidence.claim, color = ProjectorIvory, fontSize = 14.sp)
                        if (!record.stageAvailable) Text("Historical observation", color = MutedGold, fontSize = 12.sp)
                    }
                    if (canChange) {
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { removeId = detail.id; detailId = null }) { Text("Remove source", color = RecRed) }
                    }
                }
            },
            confirmButton = {
                if (canChange) TextButton(onClick = { beginEdit(detail) }) { Text("Edit source") }
                else TextButton(onClick = { detailId = null }) { Text("Close") }
            },
            dismissButton = { if (canChange) TextButton(onClick = { detailId = null }) { Text("Close") } })
    }

    if (editing && canChange) {
        val exists = editId == null || sources.count { it.id == editId } == 1
        val valid = exists && CreatorWorkspaceLinkRules.isWebUrl(url)
        AlertDialog(onDismissRequest = { closeEditor() }, containerColor = CinemaSurfaceRaised,
            title = { Text(if (editId == null) "Add source" else "Edit source", color = ProjectorIvory) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth().testTag("d31-source-label"),
                        label = { Text("Label (optional)") })
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth().testTag("d31-source-url"),
                        label = { Text("HTTP or HTTPS URL") }, isError = url.isNotBlank() && !valid)
                    if (!valid) Text(if (!exists) "Source changed. Close and reopen it."
                        else "A valid web link is required. For notes without a link, use an observation.",
                        color = MutedText, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(enabled = valid && !discardPrompt, onClick = {
                val id = editId ?: UUID.randomUUID().toString()
                val item = CreatorProjectReference(id = id, label = label.trim(), url = url.trim())
                onChange(if (editId == null) sources + item else sources.map { if (it.id == id) item else it })
                editing = false
                openError = null
            }, modifier = Modifier.testTag("d31-source-apply")) { Text("Apply to draft") } },
            dismissButton = { TextButton(onClick = { closeEditor() }) { Text("Cancel") } })
        if (discardPrompt) AlertDialog(onDismissRequest = { discardPrompt = false },
            title = { Text("Discard source input?") },
            text = { Text("Your previous Plan draft is unchanged.") },
            confirmButton = { TextButton(onClick = { discardPrompt = false; editing = false }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { discardPrompt = false }) { Text("Keep editing") } })
    }

    val removing = sources.singleOrNull { it.id == removeId }
    if (removing != null && canChange) {
        val usage = ResearchDeskPolicy.sourceUsage(task.workspace, removing.id)
        AlertDialog(onDismissRequest = { removeId = null }, containerColor = CinemaSurfaceRaised,
            title = { Text("Remove this source?") },
            text = { Text("This source is linked to ${usage.observationCount} saved observations and ${usage.stages.size} stages. Removing it from the Plan draft keeps the observations and their historical pointers. The links will be unavailable after saving.") },
            confirmButton = { TextButton(onClick = {
                onChange(sources.filterNot { it.id == removing.id })
                removeId = null
            }, modifier = Modifier.testTag("d31-confirm-remove")) { Text("Remove from draft", color = RecRed) } },
            dismissButton = { TextButton(onClick = { removeId = null }) { Text("Cancel") } })
    }
}
