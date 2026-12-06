package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*

/** Read-only projections over saved project data. Canonical editors remain the writers. */
@Composable
internal fun D31ResearchCollections(
    task: CreatorTask,
    references: List<CreatorProjectReference>,
    onSourcesChanged: (List<CreatorProjectReference>) -> Unit,
    onManageAssets: () -> Unit,
    onOpenObservation: (ResearchDeskPolicy.ObservationTarget) -> Unit = {},
    initialCollection: String = "Sources",
    savedOnly: Boolean = false,
) {
    var collection by rememberSaveable(task.id, task.workspace.revision, initialCollection, savedOnly) { mutableStateOf(initialCollection) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Sources", "Materials", "Observations").forEach { label ->
            FilterChip(selected = collection == label, onClick = { collection = label },
                label = { Text(label, fontSize = 12.sp) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("d31-collection-" + label.lowercase()))
        }
    }
    Spacer(Modifier.height(12.dp))
    when (collection) {
        "Materials" -> D31MaterialsCollection(task, onManageAssets, savedOnly)
        "Observations" -> D31ObservationCollection(task, onOpenObservation, savedOnly)
        else -> D31SourceLibrary(task, references, onSourcesChanged, savedOnly = savedOnly)
    }
}

@Composable
private fun D31MaterialsCollection(task: CreatorTask, onManageAssets: () -> Unit, savedOnly: Boolean) {
    val context = LocalContext.current
    var query by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var selectedId by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val assets = task.workspace.assets
    val visible = remember(assets, query) { ResearchDeskPolicy.searchMaterials(assets, query) }
    val editable = !savedOnly && ResearchDeskPolicy.editable(task)
    Text("Materials", color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    Text("Saved files and references from your project. File access depends on the original device and permissions.",
        color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
    Spacer(Modifier.height(12.dp))
    if (editable) {
        OutlinedButton(onClick = onManageAssets, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Manage materials in Assets")
        }
        Text("Pending asset edits appear here after saving the Plan.", color = MutedText, fontSize = 12.sp)
    }
    Spacer(Modifier.height(8.dp))
    D31CollectionSearch(query, { query = it }, "Find material", "d31-material-search")
    if (visible.isEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(if (assets.isEmpty()) "No saved materials yet." else "No matching materials.", color = MutedText)
    }
    visible.forEach { asset ->
        val unique = asset.id.isNotBlank() && assets.count { it.id == asset.id } == 1
        val usage = ResearchDeskPolicy.assetUsage(task.workspace, asset.id)
        D31CollectionCard(asset.label.ifBlank { "Unnamed material" }, asset.kind.name,
            "${usage.observationCount} observations · ${usage.stages.size} linked stages",
            enabled = unique, onClick = { selectedId = asset.id; error = null })
    }
    val selected = assets.singleOrNull { it.id == selectedId }
    if (selected != null) {
        val usage = ResearchDeskPolicy.assetUsage(task.workspace, selected.id)
        AlertDialog(onDismissRequest = { selectedId = null }, containerColor = CinemaSurfaceRaised,
            title = { Text(selected.label.ifBlank { "Material details" }, color = ProjectorIvory) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(selected.kind.name, color = MutedGold)
                    Text(selected.location.ifBlank { "No location recorded" }, color = MutedText)
                    if (selected.notes.isNotBlank()) Text(selected.notes, color = ProjectorIvory)
                    if (CreatorWorkspaceLinkRules.isAssetLocation(selected.location)) {
                        TextButton(onClick = { error = CreatorWorkspaceExternalOpen.openAsset(context, selected.location) }) {
                            Text("Open original material")
                        }
                    } else Text("Location cannot be opened from this device.", color = MutedGold)
                    error?.let { Text(it, color = RecRed) }
                    Spacer(Modifier.height(10.dp))
                    Text("${usage.observationCount} saved observations · ${usage.stages.size} linked stages", color = MutedGold)
                    ResearchDeskPolicy.observations(task).filter { it.evidence.assetId == selected.id }.forEach { record ->
                        Spacer(Modifier.height(8.dp))
                        Text(record.evidence.claim, color = ProjectorIvory)
                        if (!record.stageAvailable) Text("Historical observation", color = MutedText, fontSize = 12.sp)
                    }
                }
            }, confirmButton = { TextButton(onClick = { selectedId = null }) { Text("Close") } })
    }
}

@Composable
private fun D31ObservationCollection(task: CreatorTask, onOpenObservation: (ResearchDeskPolicy.ObservationTarget) -> Unit, savedOnly: Boolean) {
    val context = LocalContext.current
    val template = remember(task) { CreatorWorkflowEngine.templateFor(task) }
    val all = remember(task) { ResearchDeskPolicy.observations(task) }
    var query by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var stageFilter by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var filterOpen by remember { mutableStateOf(false) }
    var chooseStage by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf(false) }
    var selectedTemplate by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var selectedStage by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var selectedEvidence by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val visible = remember(task, query, stageFilter) {
        ResearchDeskPolicy.searchObservations(task, query).filter {
            when (stageFilter) {
                "" -> true
                "#historical" -> !it.stageAvailable
                else -> it.stageAvailable && it.owner.stageId == stageFilter
            }
        }
    }
    Text("Observations", color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    val guidance = remember(task.contentDna) { AdaptiveResearchGuidance.forTask(task) }
    Text(guidance.heading, color = MutedGold, fontSize = 14.sp)
    Text(guidance.prompt, color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
    Text("Saved discoveries from your working stages · not independently verified.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
    Spacer(Modifier.height(8.dp))
    val editable = !savedOnly && ResearchDeskPolicy.editable(task)
    Text(if (editable) "Add or edit observations in their owning Stage Desk."
        else "Saved observations · read only.", color = MutedGold, fontSize = 12.sp)
    Spacer(Modifier.height(10.dp))
    if (editable) {
        Button(onClick = { chooseStage = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d31-add-observation"),
            colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("Add observation") }
        if (chooseStage) AlertDialog(onDismissRequest = { chooseStage = false },
            title = { Text("Choose a working stage") },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    Text("Choose where this discovery belongs. Your current workflow stage will not change.", color = MutedText)
                    template.stages.forEach { stage ->
                        val target = ResearchDeskPolicy.ObservationTarget(ResearchDeskPolicy.StageKey(template.id, stage.id))
                        TextButton(onClick = { chooseStage = false; onOpenObservation(target) },
                            enabled = ResearchDeskPolicy.canOpenObservation(task, target),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stage.label) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { chooseStage = false }) { Text("Cancel") } })
    }
    D31CollectionSearch(query, { query = it }, "Find an observation", "d31-observation-search")
    Box {
        OutlinedButton(onClick = { filterOpen = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(when (stageFilter) {
                "" -> "All stages"
                "#historical" -> "Historical stages"
                else -> template.stages.firstOrNull { it.id == stageFilter }?.label ?: "Unavailable stage"
            })
        }
        DropdownMenu(expanded = filterOpen, onDismissRequest = { filterOpen = false }) {
            DropdownMenuItem(text = { Text("All stages") }, onClick = { stageFilter = ""; filterOpen = false })
            template.stages.forEach { stage ->
                DropdownMenuItem(text = { Text(stage.label) }, onClick = { stageFilter = stage.id; filterOpen = false })
            }
            if (all.any { !it.stageAvailable }) DropdownMenuItem(text = { Text("Historical stages") },
                onClick = { stageFilter = "#historical"; filterOpen = false })
        }
    }
    Text("${visible.size} of ${all.size} saved observations", color = MutedText, fontSize = 12.sp)
    if (visible.isEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(if (all.isEmpty()) "No saved observations yet. Capture a discovery in any relevant working stage."
            else "No observations match this search.", color = MutedText)
    }
    visible.forEach { record ->
        val evidence = record.evidence
        val stageLabel = if (record.stageAvailable) template.stages.firstOrNull { it.id == record.owner.stageId }?.label.orEmpty()
            else "Historical stage · ${record.owner.stageId}"
        val exact = ResearchDeskPolicy.findObservation(task, record.owner, evidence.id)
        D31CollectionCard(evidence.claim.ifBlank { "Untitled observation" }, stageLabel,
            evidence.timecode.ifBlank { evidence.notes.ifBlank { "Saved observation" } },
            enabled = exact != null, onClick = {
                selectedTemplate = record.owner.templateId; selectedStage = record.owner.stageId
                selectedEvidence = evidence.id; error = null
            })
    }
    val selected = ResearchDeskPolicy.findObservation(task,
        ResearchDeskPolicy.StageKey(selectedTemplate, selectedStage), selectedEvidence)
    if (selected != null) {
        val item = selected.evidence
        val source = task.workspace.references.singleOrNull { it.id == item.referenceId }
        val asset = task.workspace.assets.singleOrNull { it.id == item.assetId }
        val beat = task.workspace.scriptStudio?.beats.orEmpty().singleOrNull { it.id == item.scriptBeatId }
        AlertDialog(onDismissRequest = { selectedEvidence = "" }, containerColor = CinemaSurfaceRaised,
            title = { Text("Observation", color = ProjectorIvory) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(if (selected.stageAvailable) template.stages.firstOrNull { it.id == selected.owner.stageId }?.label.orEmpty()
                        else "Historical stage · unavailable for editing", color = MutedGold)
                    Spacer(Modifier.height(8.dp))
                    Text(item.claim, color = ProjectorIvory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (item.notes.isNotBlank()) Text(item.notes, color = MutedText, fontSize = 14.sp)
                    if (item.timecode.isNotBlank()) Text("Timecode / version: " + item.timecode, color = MutedGold)
                    Spacer(Modifier.height(12.dp))
                    Text("Creative connections", color = ProjectorIvory, fontWeight = FontWeight.Bold)
                    Text("Source: " + (source?.let { it.label.ifBlank { it.url } }
                        ?: if (item.referenceId.isBlank()) "Not linked" else "Unavailable · original pointer retained"), color = MutedText)
                    if (source != null && CreatorWorkspaceLinkRules.isWebUrl(source.url)) {
                        TextButton(onClick = { error = CreatorWorkspaceExternalOpen.openSource(context, source.url) }) { Text("Open source") }
                    }
                    Text("Material: " + (asset?.label?.ifBlank { asset.location }
                        ?: if (item.assetId.isBlank()) "Not linked" else "Unavailable · original pointer retained"), color = MutedText)
                    if (asset != null && CreatorWorkspaceLinkRules.isAssetLocation(asset.location)) {
                        TextButton(onClick = { error = CreatorWorkspaceExternalOpen.openAsset(context, asset.location) }) { Text("Open material") }
                    }
                    Text("Script beat: " + (beat?.label?.ifBlank { beat.purpose.ifBlank { "Untitled beat" } }
                        ?: if (item.scriptBeatId.isBlank()) "Not linked" else "Unavailable · original pointer retained"), color = MutedText)
                    error?.let { Text(it, color = RecRed) }
                    Spacer(Modifier.height(8.dp))
                    Text("Saved record · not independently verified", color = MutedGold, fontSize = 12.sp)
                }
            }, confirmButton = {
                val target = ResearchDeskPolicy.ObservationTarget(selected.owner, item.id)
                if (editable && ResearchDeskPolicy.canOpenObservation(task, target)) TextButton(onClick = {
                    selectedEvidence = ""; onOpenObservation(target)
                }, modifier = Modifier.testTag("d31-edit-observation")) { Text("Edit in Stage Desk") }
                else TextButton(onClick = { selectedEvidence = "" }) { Text("Close") }
            }, dismissButton = {
                if (editable && ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(selected.owner, item.id)))
                    TextButton(onClick = { selectedEvidence = "" }) { Text("Close") }
            })
    }
}

@Composable
private fun D31CollectionSearch(query: String, onChange: (String) -> Unit, label: String, tag: String) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth().testTag(tag),
        leadingIcon = { Icon(Icons.Outlined.Search, null) }, label = { Text(label) },
        singleLine = true, trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, "Clear search") }
        })
}

@Composable
private fun D31CollectionCard(title: String, context: String, summary: String, enabled: Boolean, onClick: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), color = CinemaSurface,
        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(14.dp)) {
            Text(context, color = MutedGold, fontSize = 12.sp)
            Text(title, color = ProjectorIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(summary, color = MutedText, fontSize = 13.sp, maxLines = 3)
            if (!enabled) Text("Record identity needs review", color = MutedGold, fontSize = 12.sp)
        }
    }
}


/** Dedicated saved-record screen: no Plan or stage journal is opened here. */
@Composable
internal fun D31SavedResearchDesk(task: CreatorTask, initialCollection: String, onClose: () -> Unit) {
    WorkspaceAdaptiveFrame {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, "Close research", tint = ProjectorIvory) }
            Column(Modifier.weight(1f)) {
                Text("RESEARCH DESK · SAVED RECORD", color = MutedGold, fontSize = 12.sp)
                Text(task.title, color = ProjectorIvory, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp)
            .testTag("d31-saved-research")) {
            Text("Saved research · read only", color = MutedGold, fontSize = 13.sp)
            Text("Browse the saved project collection without opening or modifying an editor draft.",
                color = MutedText, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            D31ResearchCollections(task, task.workspace.references,
                onSourcesChanged = {}, onManageAssets = {}, initialCollection = initialCollection, savedOnly = true)
        }
    }
}
