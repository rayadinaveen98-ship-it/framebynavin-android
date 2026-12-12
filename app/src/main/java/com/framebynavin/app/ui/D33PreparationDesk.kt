package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*

/** First D33 increment: saved records only. No editable journal is mounted. */
@Composable
internal fun D33PreparationDesk(task: CreatorTask, onClose: () -> Unit,
    onEditTasks: (() -> Unit)? = null, initialSection: Int = 0,
    onEditStage: ((ResearchDeskPolicy.StageKey) -> Unit)? = null) {
    val workspace = task.workspace
    val stages = PreparationDeskPolicy.stages(task)
    val historical = PreparationDeskPolicy.historical(task)
    val counts = PreparationDeskPolicy.counts(workspace.checklist.map { it.status })
    val context = LocalContext.current
    var section by rememberSaveable(task.id, initialSection) { mutableStateOf(initialSection.coerceIn(0, 2)) }
    var expandedStage by rememberSaveable(task.id) { mutableStateOf("") }
    var openError by remember(task.id) { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(section) { scroll.scrollTo(0) }
    WorkspaceAdaptiveFrame {
        Column(Modifier.fillMaxSize().padding(horizontal = BacklotUX10Tokens.pageGutter)
            .testTag("d33-preparation-desk")) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.ArrowBack, "Back to project", tint = ProjectorIvory)
                }
                Column(Modifier.weight(1f)) {
                    Text("WORKING STUDIO", color = MutedGold, fontSize = 12.sp)
                    Text("Preparation Desk", color = ProjectorIvory, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
            Text(task.title, color = ProjectorIvory, fontSize = 17.sp)
            Text(if (AdaptiveCreativeBrief.readOnly(task)) "Read only · closed project"
                else "Saved overview · edit in the existing working tools",
                color = MutedText, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            TabRow(selectedTabIndex = section, containerColor = CinemaSurface, contentColor = ProjectorIvory) {
                listOf("Overview", "Tasks", "Materials").forEachIndexed { index, title ->
                    Tab(selected = section == index, onClick = { section = index; openError = null },
                        text = { Text(title, color = if (section == index) MutedGold else MutedText) })
                }
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (section) {
                    0 -> {
                        D33Panel("Creative intention") {
                            val intention = workspace.promise.ifBlank { workspace.objective }
                            Text(intention.ifBlank { "No saved intention yet." }, color = ProjectorIvory)
                            D33Value("Objective", workspace.objective.takeUnless { it == intention }.orEmpty())
                            D33Value("Constraints", workspace.constraints)
                            D33Value("Success criteria", workspace.successCriteria)
                            if (workspace.deliverables.isNotEmpty()) {
                                Text("Intended outputs", color = MutedGold, fontSize = 12.sp)
                                workspace.deliverables.forEach { output ->
                                    Text(listOf(output.platform, output.format, output.title).filter { it.isNotBlank() }
                                        .joinToString(" · "), color = ProjectorIvory)
                                }
                            }
                        }
                        D33Panel("Project-wide tasks") {
                            D33Counts(counts)
                            Text("Separate from workflow progress and stage-owned tasks.",
                                color = MutedText, fontSize = 13.sp)
                            TextButton(onClick = { section = 1 }) { Text("VIEW SAVED TASKS", color = MutedGold) }
                        }
                        D33Panel("Actual workflow") {
                            val current = CreatorWorkflowEngine.currentStage(task)
                            Text("Current workflow step: " + current.label, color = ProjectorIvory)
                            if (stages.none { it.preparationFocus })
                                Text("No dedicated preparation step in this workflow. Shared tasks and materials remain available.",
                                    color = MutedText, fontSize = 13.sp)
                            Text("Preparation focus and related creative context are not new workflow steps.",
                                color = MutedText, fontSize = 13.sp)
                        }
                        stages.forEach { stage ->
                            val open = expandedStage == stage.key.stageId
                            D33Panel(stage.stage.label) {
                                Text(if (stage.preparationFocus) "Preparation focus" else "Related workflow context",
                                    color = MutedGold, fontSize = 12.sp)
                                Text(stage.stage.action, color = MutedText)
                                if (stage.ambiguous) {
                                    Text("More than one saved record has this identity. No record selected.",
                                        color = RecRed, fontSize = 13.sp)
                                } else if (stage.work == null) {
                                    Text("No saved stage work yet.", color = MutedText, fontSize = 13.sp)
                                } else {
                                    D33Counts(PreparationDeskPolicy.counts(stage.work.checklist.map { it.status }))
                                    TextButton(onClick = { expandedStage = if (open) "" else stage.key.stageId }) {
                                        Text(if (open) "HIDE SAVED DETAILS" else "VIEW SAVED DETAILS", color = MutedGold)
                                    }
                                    if (open) D33StageDetails(workspace, stage.work)
                                }
                                if (onEditStage != null && PreparationDeskPolicy.canEditStage(task, stage.key)) {
                                    TextButton(onClick = { onEditStage(stage.key) }, modifier = Modifier.heightIn(min = 48.dp)
                                        .testTag("d33-edit-stage-" + stage.key.stageId)) { Text("OPEN PREPARATION STAGE", color = MutedGold) }
                                }
                            }
                        }
                        if (historical.isNotEmpty()) D33Panel("Historical stage records") {
                            Text("Saved under earlier or unavailable workflow identities. Read only.",
                                color = MutedText, fontSize = 13.sp)
                            historical.forEach { work ->
                                Text(work.workflowTemplateId + " / " + work.stageId,
                                    color = MutedGold, fontSize = 13.sp)
                                D33StageDetails(workspace, work)
                            }
                        }
                        D33Panel("Materials") {
                            Text("${workspace.references.size} sources · ${workspace.assets.size} assets",
                                color = ProjectorIvory)
                            TextButton(onClick = { section = 2 }) { Text("VIEW MATERIALS", color = MutedGold) }
                        }
                    }
                    1 -> {
                        D33Panel("Saved project-wide tasks") {
                            D33Counts(counts)
                            if (!AdaptiveCreativeBrief.readOnly(task) && onEditTasks != null) {
                                Button(onClick = onEditTasks, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d33-edit-tasks")) { Text("EDIT TASKS") }
                            }
                            if (workspace.checklist.isEmpty()) Text("No saved tasks yet.", color = MutedText)
                            workspace.checklist.forEach { item ->
                                HorizontalDivider(color = CinemaLine)
                                D33Task(item.title, item.status)
                            }
                        }
                        Text("These tasks may cover the full project, not only preparation.",
                            color = MutedText, fontSize = 13.sp)
                    }
                    2 -> {
                        openError?.let { Text(it, color = RecRed, fontSize = 13.sp) }
                        D33Panel("Saved sources") {
                            if (workspace.references.isEmpty()) Text("No saved sources.", color = MutedText)
                            workspace.references.forEach { source ->
                                HorizontalDivider(color = CinemaLine)
                                val state = PreparationDeskPolicy.sourceState(workspace, source.id)
                                Text(source.label.ifBlank { "Untitled source" }, color = ProjectorIvory)
                                Text(source.url, color = MutedText, fontSize = 12.sp)
                                Text(stateLabel(state), color = MutedGold, fontSize = 12.sp)
                                if (state == PreparationDeskPolicy.LinkState.RESOLVED)
                                    TextButton(onClick = { openError = CreatorWorkspaceExternalOpen.openSource(context, source.url) }) {
                                        Text("OPEN SOURCE", color = MutedGold)
                                    }
                            }
                        }
                        D33Panel("Saved assets") {
                            if (workspace.assets.isEmpty()) Text("No saved assets.", color = MutedText)
                            workspace.assets.forEach { asset ->
                                HorizontalDivider(color = CinemaLine)
                                val state = PreparationDeskPolicy.assetState(workspace, asset.id)
                                Text(asset.label.ifBlank { "Untitled material" }, color = ProjectorIvory)
                                Text(asset.kind.name, color = MutedText, fontSize = 12.sp)
                                D33Value("Notes", asset.notes)
                                Text(stateLabel(state), color = MutedGold, fontSize = 12.sp)
                                if (state == PreparationDeskPolicy.LinkState.RESOLVED)
                                    TextButton(onClick = { openError = CreatorWorkspaceExternalOpen.openAsset(context, asset.location) }) {
                                        Text("OPEN MATERIAL", color = MutedGold)
                                    }
                            }
                        }
                        Text("Saved references do not establish file availability or usage permissions.",
                            color = MutedText, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun D33Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface,
        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = ProjectorIvory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun D33Counts(counts: PreparationDeskPolicy.Counts) {
    Text("${counts.todo} to do · ${counts.done} done · ${counts.skipped} skipped",
        color = MutedGold, fontSize = 14.sp)
}

@Composable
private fun D33Task(title: String, status: CreatorChecklistStatus) {
    Text(title.ifBlank { "Untitled saved task" }, color = ProjectorIvory)
    Text(when (status) {
        CreatorChecklistStatus.TODO -> "To do"
        CreatorChecklistStatus.DONE -> "Done"
        CreatorChecklistStatus.SKIPPED -> "Skipped"
    }, color = if (status == CreatorChecklistStatus.DONE) SuccessGreen else MutedGold, fontSize = 13.sp)
}

@Composable
private fun D33Value(label: String, value: String) {
    if (value.isNotBlank()) {
        Text(label, color = MutedGold, fontSize = 12.sp)
        Text(value, color = ProjectorIvory)
    }
}

private fun stateLabel(state: PreparationDeskPolicy.LinkState): String = when (state) {
    PreparationDeskPolicy.LinkState.RESOLVED -> "Saved link · access not checked"
    PreparationDeskPolicy.LinkState.MISSING -> "Missing saved identity"
    PreparationDeskPolicy.LinkState.AMBIGUOUS -> "Ambiguous saved identity"
    PreparationDeskPolicy.LinkState.UNSUPPORTED -> "Unsupported link"
}

@Composable
private fun D33StageDetails(workspace: CreatorContentWorkspace, work: CreatorStageWork) {
    D33Value("Stage notes", work.notes)
    work.checklist.forEach { D33Task(it.title, it.status) }
    work.decisions.forEach { D33Value("Decision", it.text) }
    if (work.reviewedAtMillis > 0L) Text("Creator reviewed saved stage work", color = MutedGold, fontSize = 12.sp)
    work.linkedReferenceIds.forEach { id ->
        val state = PreparationDeskPolicy.sourceState(workspace, id)
        val label = workspace.references.singleOrNull { it.id == id }?.label.orEmpty()
        Text("Source: " + label.ifBlank { id.ifBlank { "No identity" } } + " · " + stateLabel(state),
            color = MutedText, fontSize = 13.sp)
    }
    work.linkedAssetIds.forEach { id ->
        val state = PreparationDeskPolicy.assetState(workspace, id)
        val label = workspace.assets.singleOrNull { it.id == id }?.label.orEmpty()
        Text("Asset: " + label.ifBlank { id.ifBlank { "No identity" } } + " · " + stateLabel(state),
            color = MutedText, fontSize = 13.sp)
    }
}
