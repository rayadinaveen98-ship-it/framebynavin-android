package com.framebynavin.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private enum class Alpha3Section(val label: String) {
    OVERVIEW("Overview"), BRIEF("Brief"), RESEARCH("Sources"), ASSETS("Assets"),
    PRODUCTION("Tasks"), DELIVERABLES("Outputs"), LEARN("Notes")
}

/**
 * Only one owner-approved, validated historical text field is staged at a
 * time. This changes an unsaved editor field, not canonical project data.
 */
internal data class V211PlanFieldRecovery(
    val nonce: Long,
    val projectId: String,
    val workspaceRevision: Long,
    val label: String,
    val text: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun V19ContentWorkspaceAlpha3Dialog(
    task: CreatorTask,
    session: PlanEditorSession,
    onDismiss: () -> Unit,
    onSave: (String, Long, CreatorContentWorkspace) -> Unit,
    onSaveAndScript: (String, Long, CreatorContentWorkspace) -> Unit,
    hasHeldDraft: Boolean = false,
    onReviewHeld: () -> Unit = {},
    pendingFieldRecovery: V211PlanFieldRecovery? = null,
    onFieldRecoveryHandled: (Long) -> Unit = {},
    startOnBrief: Boolean = false,
    startSectionName: String = "",
    tasksOnly: Boolean = false,
    onSaveBrief: (String, Long, CreatorContentWorkspace) -> Unit = onSave,
    researchSwitchInFlight: Boolean = false,
    initialResearchCollection: String = "Sources",
    onResearchSwitch: (ResearchDeskPolicy.ObservationTarget, Long, CreatorContentWorkspace, Boolean) -> Unit = { _, _, _, _ -> },
) {
    val context = LocalContext.current
    val originalRevision = task.workspace.revision
    val briefReadOnly = AdaptiveCreativeBrief.readOnly(task)
    val guidance = remember(task.contentDna) { AdaptiveCreativeBrief.forTask(task) }
    val recovered = session.recovered
    val initial = recovered ?: task.workspace
    var section by rememberSaveable(task.id, originalRevision, startOnBrief, startSectionName, tasksOnly) {
        mutableStateOf(
            if (tasksOnly) Alpha3Section.PRODUCTION else (Alpha3Section.entries.firstOrNull { it.name == startSectionName }
                ?: if (startOnBrief) Alpha3Section.BRIEF else Alpha3Section.OVERVIEW)
        )
    }
    var audience by remember(task.id, originalRevision) { mutableStateOf(initial.audience) }
    var viewerProblem by remember(task.id, originalRevision) { mutableStateOf(initial.viewerProblem) }
    var promise by remember(task.id, originalRevision) { mutableStateOf(initial.promise) }
    var angle by remember(task.id, originalRevision) { mutableStateOf(initial.angle) }
    var objective by remember(task.id, originalRevision) { mutableStateOf(initial.objective) }
    var successCriteria by remember(task.id, originalRevision) { mutableStateOf(initial.successCriteria) }
    var constraints by remember(task.id, originalRevision) { mutableStateOf(initial.constraints) }
    var showDirection by rememberSaveable(task.id, originalRevision) {
        mutableStateOf(initial.viewerProblem.isNotBlank() || initial.angle.isNotBlank())
    }
    var showAdvancedBrief by rememberSaveable(task.id, originalRevision) {
        mutableStateOf(
            initial.objective.isNotBlank() ||
                initial.successCriteria.isNotBlank() ||
                initial.constraints.isNotBlank()
        )
    }
    val hook = task.workspace.hook
    val script = task.workspace.script
    var references by remember(task.id, originalRevision) { mutableStateOf(initial.references) }
    var checklist by remember(task.id, originalRevision) { mutableStateOf(initial.checklist) }
    var assets by remember(task.id, originalRevision) { mutableStateOf(initial.assets) }
    var deliverables by remember(task.id, originalRevision) { mutableStateOf(initial.deliverables) }
    var learnings by remember(task.id, originalRevision) { mutableStateOf(initial.learnings) }

    // A direct field recovery never writes canonical content. Existing 350ms
    // local draft autosave and explicit Save both retain C2 epoch/revision gates.
    LaunchedEffect(pendingFieldRecovery?.nonce) {
        val selection = pendingFieldRecovery ?: return@LaunchedEffect
        if (selection.projectId != task.id || selection.workspaceRevision != originalRevision) {
            onFieldRecoveryHandled(selection.nonce)
            return@LaunchedEffect
        }
        when (selection.label) {
            "Audience" -> audience = selection.text
            "Viewer problem" -> { viewerProblem = selection.text; showDirection = true }
            "Promise" -> promise = selection.text
            "Angle" -> { angle = selection.text; showDirection = true }
            "Objective" -> { objective = selection.text; showAdvancedBrief = true }
            "Success criteria" -> { successCriteria = selection.text; showAdvancedBrief = true }
            "Constraints" -> { constraints = selection.text; showAdvancedBrief = true }
            "Learnings" -> learnings = selection.text
        }
        // Consuming prevents a later tab switch or editor remount from
        // re-applying a historical field over more recent unsaved work.
        onFieldRecoveryHandled(selection.nonce)
    }
    var researchTarget by remember(task.id, originalRevision) { mutableStateOf<ResearchDeskPolicy.ObservationTarget?>(null) }
    val journalLock = remember(task.id, originalRevision) { Mutex() }
    val researchScope = rememberCoroutineScope()
    var dispatchingResearch by remember(task.id, originalRevision) { mutableStateOf(false) }
    var appliedTemplate by remember { mutableStateOf("") }
    var showPreparationSuggestions by remember(task.id, originalRevision) { mutableStateOf(false) }
    var pendingTaskRemoval by remember(task.id, originalRevision) { mutableStateOf<CreatorChecklistItem?>(null) }
    var pendingAssetRemoval by remember(task.id, originalRevision) { mutableStateOf<CreatorProjectAsset?>(null) }
    var pendingRemovalId by remember(task.id, originalRevision) { mutableStateOf<String?>(null) }
    var assetError by remember(task.id, originalRevision) { mutableStateOf<String?>(null) }
    var openError by remember(task.id, originalRevision) { mutableStateOf<String?>(null) }

    fun draft() = CreatorContentWorkspace(
        revision = originalRevision,
        audience = audience,
        viewerProblem = viewerProblem,
        promise = promise,
        angle = angle,
        objective = objective,
        successCriteria = successCriteria,
        constraints = constraints,
        hook = hook,
        script = script,
        references = references,
        checklist = checklist,
        assets = assets,
        deliverables = deliverables,
        learnings = learnings,
        scriptStudio = task.workspace.scriptStudio,
        // Stage records remain authoritative even in a recovered Plan draft.
        stageWork = task.workspace.stageWork,
        outputScripts = task.workspace.outputScripts,
        editVersions = task.workspace.editVersions,
        stageTransitions = task.workspace.stageTransitions,
        outputLearnings = task.workspace.outputLearnings,
    )

    fun dispatchResearch(target: ResearchDeskPolicy.ObservationTarget, save: Boolean) {
        if (dispatchingResearch || researchSwitchInFlight) return
        dispatchingResearch = true
        val snapshot = draft()
        researchScope.launch {
            try {
                // Wait for any in-flight local journal write before the activity
                // clears the draft or commits the canonical Plan.
                journalLock.withLock { onResearchSwitch(target, originalRevision, snapshot, save) }
            } finally { dispatchingResearch = false }
        }
    }

    researchTarget?.let { target ->
        val busy = dispatchingResearch || researchSwitchInFlight
        val dirty = draft() != task.workspace
        AlertDialog(
            onDismissRequest = { if (!busy) researchTarget = null },
            title = { Text("Open observation workspace?") },
            text = { Text(if (dirty)
                "Your shared Plan has unsaved changes. Save & Open keeps them; Discard & Open discards this Plan draft. No workflow stage will advance."
                else "Open the selected working stage. No workflow stage will advance.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    dispatchResearch(target, false)
                }) { Text(if (dirty) "Discard & Open" else "Open") }
            },
            dismissButton = {
                Column {
                    if (dirty) TextButton(enabled = !busy, onClick = {
                        dispatchResearch(target, true)
                    }) { Text(if (busy) "Saving…" else "Save & Open") }
                    TextButton(enabled = !busy, onClick = { researchTarget = null }) { Text("Keep editing") }
                }
            },
        )
    }

    var draftWarningShown by remember(task.id, originalRevision) { mutableStateOf(false) }
    LaunchedEffect(
        session, audience, viewerProblem, promise, angle, objective, successCriteria,
        constraints, references, checklist, assets, deliverables, learnings,
        dispatchingResearch, researchSwitchInFlight,
    ) {
        if (dispatchingResearch || researchSwitchInFlight) return@LaunchedEffect
        delay(350)
        val snapshot = draft()
        val saveError = journalLock.withLock {
            if (dispatchingResearch || researchSwitchInFlight) return@withLock null
            withContext(Dispatchers.IO) {
                runCatching {
                    session.autosave(snapshot, task.workspace)
                }.exceptionOrNull()
            }
        }
        if (saveError != null && !draftWarningShown) {
            draftWarningShown = true
            android.widget.Toast.makeText(
                context,
                "Could not save this draft. Reopen the project if a backup was restored.",
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun moveChecklist(index: Int, delta: Int) {
        val target = index + delta
        if (index !in checklist.indices || target !in checklist.indices) return
        checklist = checklist.toMutableList().also { list ->
            val item = list.removeAt(index)
            list.add(target, item)
        }
    }

    fun moveDeliverable(index: Int, delta: Int) {
        val target = index + delta
        if (index !in deliverables.indices || target !in deliverables.indices) return
        deliverables = deliverables.toMutableList().also { list ->
            val item = list.removeAt(index)
            list.add(target, item)
        }
    }

    fun addDeliverable(platform: String, format: String, parentId: String = "") {
        deliverables = deliverables + CreatorDeliverable(
            id = UUID.randomUUID().toString(),
            platform = platform,
            format = format,
            title = task.title,
            parentDeliverableId = parentId,
        )
    }

    val assetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val persisted = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)
            if (!persisted) {
                assetError = "This file provider did not grant durable read access. Choose the file from another provider so the project does not keep a broken asset link."
            } else {
                assetError = null
                val mime = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
                val label = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "Picked asset" } }
                val kind = when {
                    mime.startsWith("image/") -> CreatorAssetKind.IMAGE
                    mime.startsWith("video/") -> CreatorAssetKind.VIDEO
                    mime.startsWith("audio/") -> CreatorAssetKind.AUDIO
                    mime.isNotBlank() -> CreatorAssetKind.DOCUMENT
                    else -> CreatorAssetKind.OTHER
                }
                assets = assets + CreatorProjectAsset(
                    id = UUID.randomUUID().toString(),
                    label = label,
                    location = uri.toString(),
                    kind = kind,
                )
            }
        }
    }

    WorkspaceAdaptiveFrame {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.ArrowBack, "Close", tint = ProjectorIvory) }
                    Column(Modifier.weight(1f)) {
                        Text(if (section == Alpha3Section.BRIEF) "PLAN · CREATIVE BRIEF" else "PLAN", color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(task.title, color = ProjectorIvory, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (hasHeldDraft) {
                        TextButton(onClick = onReviewHeld) {
                            Text("EARLIER DRAFT", color = MutedGold, fontSize = 10.sp)
                        }
                    }
                }

                if (recovered != null) {
                    Surface(Modifier.fillMaxWidth(), color = MutedGold.copy(alpha = .08f)) {
                        Text("Your unsaved plan was recovered", color = MutedGold, fontSize = BacklotUX10Tokens.eyebrow, modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp))
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = if (tasksOnly) 0 else section.ordinal,
                    modifier = Modifier.fillMaxWidth(),
                    edgePadding = 12.dp,
                    containerColor = CinemaBlack,
                    divider = {},
                    indicator = {},
                ) {
                    Alpha3Section.entries.filter { !tasksOnly || it == Alpha3Section.PRODUCTION }.forEach { item ->
                        FilterChip(
                            selected = section == item,
                            onClick = { section = item; openError = null },
                            label = { Text(item.label, fontSize = 12.sp) },
                            modifier = Modifier.heightIn(min = 48.dp).padding(end = 7.dp),
                        )
                    }
                }

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp).padding(bottom = 24.dp),
                ) {
                    when (section) {
                        Alpha3Section.OVERVIEW -> Alpha3Overview(
                            workspace = draft(),
                            appliedTemplate = appliedTemplate,
                            onApplyTemplate = { template ->
                                val merged = CreatorProjectTemplates.applyContentTemplate(draft(), template, task.title)
                                checklist = merged.checklist
                                deliverables = merged.deliverables
                                appliedTemplate = template.name
                            },
                        )
                        Alpha3Section.BRIEF -> {
                            val saved = task.workspace
                            Text(guidance.identity, color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(10.dp))
                            Text(if (briefReadOnly) "Your saved creative direction" else "Start with what matters",
                                color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text(if (briefReadOnly) "Saved record · read only" else "A creative compass, not a checklist. Every field is optional.",
                                color = MutedText, fontSize = 14.sp, lineHeight = 20.sp)
                            if (task.origin == CreatorTaskOrigin.IDEA_VAULT && task.sourceRefId.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text("From Idea Vault · original idea remains in your notebook.", color = MutedGold, fontSize = 12.sp)
                                if (task.notes.isNotBlank()) A3ReadOnly("Project notes", task.notes)
                            }
                            Spacer(Modifier.height(16.dp))
                            D30BriefField("promise", guidance.intention.label, guidance.intention.prompt,
                                if (briefReadOnly) saved.promise else promise, briefReadOnly) { promise = it }
                            D30BriefField("audience", guidance.audience.label, guidance.audience.prompt,
                                if (briefReadOnly) saved.audience else audience, briefReadOnly) { audience = it }
                            D30BriefDisclosure("Explore creative direction", "Context and your approach", showDirection,
                                "brief-direction") { showDirection = !showDirection }
                            if (showDirection) {
                                D30BriefField("viewerProblem", guidance.context.label, guidance.context.prompt,
                                    if (briefReadOnly) saved.viewerProblem else viewerProblem, briefReadOnly) { viewerProblem = it }
                                D30BriefField("angle", guidance.approach.label, guidance.approach.prompt,
                                    if (briefReadOnly) saved.angle else angle, briefReadOnly) { angle = it }
                            }
                            D30BriefDisclosure("Deeper planning", "Objectives, success criteria and constraints", showAdvancedBrief,
                                "brief-depth") { showAdvancedBrief = !showAdvancedBrief }
                            if (showAdvancedBrief) {
                                D30BriefField("objective", "Objective", "What outcome would be meaningful?",
                                    if (briefReadOnly) saved.objective else objective, briefReadOnly) { objective = it }
                                D30BriefField("successCriteria", "Success criteria", "How will you know the work is ready or satisfying?",
                                    if (briefReadOnly) saved.successCriteria else successCriteria, briefReadOnly) { successCriteria = it }
                                D30BriefField("constraints", "Constraints", "What boundaries, resources or limitations matter?",
                                    if (briefReadOnly) saved.constraints else constraints, briefReadOnly) { constraints = it }
                            }
                        }
                        Alpha3Section.RESEARCH -> {
                            D31ResearchCollections(
                                task = task,
                                references = references,
                                onSourcesChanged = { references = it },
                                onManageAssets = { section = Alpha3Section.ASSETS; openError = null },
                                onOpenObservation = { target -> researchTarget = target },
                                initialCollection = initialResearchCollection,
                            )
                        }
                        Alpha3Section.ASSETS -> {
                            A3Title("ASSETS", "")
                            openError?.let { Text(it, color = RecRed, fontSize = 12.sp); Spacer(Modifier.height(8.dp)) }
                            Button(onClick = { assetPicker.launch(arrayOf("image/*", "video/*", "audio/*", "application/pdf", "text/*")) }) {
                                Icon(Icons.Outlined.AttachFile, null); Spacer(Modifier.width(5.dp)); Text("PICK FROM DEVICE")
                            }
                            assetError?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(it, color = RecRed, fontSize = BacklotUX10Tokens.eyebrow)
                            }
                            Spacer(Modifier.height(10.dp))
                            assets.forEach { asset ->
                                A3AssetCard(
                                    asset = asset,
                                    onChange = { changed ->
                                        openError = null
                                        assets = assets.map { if (it.id == changed.id) changed else it }
                                    },
                                    onOpen = { openError = CreatorWorkspaceExternalOpen.openAsset(context, asset.location) },
                                    onRemove = {
                                        openError = null
                                        pendingAssetRemoval = asset
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            if (assets.isEmpty()) A3Empty("No assets linked yet.")
                        }
                        Alpha3Section.PRODUCTION -> {
                            A3Title("PROJECT TASKS", "")
                            Text("Optional work across this project. Task status does not advance the workflow.",
                                color = MutedText, fontSize = 13.sp)
                            val counts = PreparationDeskPolicy.counts(checklist.map { it.status })
                            Text("${counts.todo} to do · ${counts.done} done · ${counts.skipped} skipped",
                                color = MutedGold, fontSize = 14.sp)
                            val editableTasks = !briefReadOnly && checklist.all { it.id.isNotBlank() } &&
                                checklist.distinctBy { it.id }.size == checklist.size
                            if (editableTasks) {
                                Button(onClick = { checklist = checklist + CreatorChecklistItem(id = UUID.randomUUID().toString(), title = "") },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("ADD TASK") }
                                OutlinedButton(onClick = { showPreparationSuggestions = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d33-suggestions")) { Text("PREPARATION SUGGESTIONS") }
                            } else Text("Saved tasks · editing unavailable", color = MutedText, fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                            checklist.forEachIndexed { index, item ->
                                if (editableTasks) A3ChecklistCard(
                                    item = item,
                                    canUp = index > 0,
                                    canDown = index < checklist.lastIndex,
                                    onUp = { moveChecklist(index, -1) },
                                    onDown = { moveChecklist(index, 1) },
                                    onChange = { changed -> checklist = checklist.map { if (it.id == changed.id) changed else it } },
                                    onRemove = { pendingTaskRemoval = item },
                                ) else {
                                    Text(item.title.ifBlank { "Untitled saved task" }, color = ProjectorIvory)
                                    Text(item.status.name, color = MutedText, fontSize = 13.sp)
                                }
                                Spacer(Modifier.height(7.dp))
                            }
                            if (checklist.isEmpty()) A3Empty("No saved tasks. Add your own or choose optional suggestions.")
                        }
                        Alpha3Section.DELIVERABLES -> {
                            A3Title("DELIVERABLES", "Plan your posts here. Track what goes live in Prepare to Publish.")
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                OutlinedButton(onClick = { addDeliverable("YouTube", "Long video") }) { Text("+ YT") }
                                OutlinedButton(onClick = { addDeliverable("Instagram", "Reel") }) { Text("+ IG") }
                                OutlinedButton(onClick = { addDeliverable("Other", "Custom") }) { Text("+ CUSTOM") }
                            }
                            Spacer(Modifier.height(10.dp))
                            deliverables.forEachIndexed { index, d ->
                                val parent = deliverables.firstOrNull { it.id == d.parentDeliverableId }
                                A3DeliverableCard(
                                    deliverable = d,
                                    parentTitle = parent?.title?.ifBlank { parent.format },
                                    canUp = index > 0,
                                    canDown = index < deliverables.lastIndex,
                                    onUp = { moveDeliverable(index, -1) },
                                    onDown = { moveDeliverable(index, 1) },
                                    onChange = { changed -> deliverables = deliverables.map { if (it.id == changed.id) changed else it } },
                                    onDerivative = { addDeliverable(if (d.platform.equals("Instagram", true)) "YouTube" else "Instagram", if (d.platform.equals("Instagram", true)) "Short" else "Reel", d.id) },
                                    onRemove = { pendingRemovalId = d.id },
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            if (deliverables.isEmpty()) A3Empty("No deliverables yet. Apply a template or add one manually.")
                        }
                        Alpha3Section.LEARN -> {
                            A3Title("LEARN", "Keep what should carry into the next project.")
                            A3Field("PROJECT LEARNINGS", learnings, { learnings = it }, "What worked? What should change next time?", 10)
                        }
                    }
                }

                Surface(color = CinemaSurfaceRaised, tonalElevation = 8.dp) {
                    if (tasksOnly) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Button(onClick = { onSave(task.id, originalRevision, draft()) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d33-save-tasks"),
                                colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("Save tasks") }
                            Text("Only project-wide tasks will change.", color = MutedText, fontSize = 12.sp)
                        }
                    } else if (section == Alpha3Section.BRIEF) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            if (!briefReadOnly) {
                                Button(onClick = { onSaveBrief(task.id, originalRevision, draft()) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("brief-save"),
                                    colors = ButtonDefaults.buttonColors(containerColor = RecRed)) {
                                    Text("Save creative brief", fontWeight = FontWeight.Bold)
                                }
                                Text("Saving does not advance the project.", color = MutedText, fontSize = 12.sp)
                            } else Text("Saved brief · changes unavailable", color = MutedText, fontSize = 13.sp)
                        }
                    } else if (section == Alpha3Section.RESEARCH) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            if (ResearchDeskPolicy.editable(task)) {
                                Button(onClick = { onSave(task.id, originalRevision, draft()) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("d31-save-sources"),
                                    colors = ButtonDefaults.buttonColors(containerColor = RecRed)) {
                                    Text("Save Plan changes", fontWeight = FontWeight.Bold)
                                }
                                Text("Saves your shared Plan draft. The workflow stage stays unchanged.",
                                    color = MutedText, fontSize = 12.sp)
                            } else Text("Saved sources · read only", color = MutedText, fontSize = 13.sp)
                        }
                    } else WorkspaceAdaptiveSaveActions(
                        primaryLabel = "SAVE & SCRIPT",
                        onPrimary = { onSaveAndScript(task.id, originalRevision, draft()) },
                        onSecondary = { onSave(task.id, originalRevision, draft()) },
                    )
                }
    }

    if (researchSwitchInFlight) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(
            dismissOnBackPress = false, dismissOnClickOutside = false,
        )) {
            Surface(shape = RoundedCornerShape(18.dp), color = CinemaSurfaceRaised) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator()
                    Text("Finishing Plan changes…", color = ProjectorIvory)
                }
            }
        }
    }

    if (showPreparationSuggestions && !briefReadOnly && !researchSwitchInFlight) {
        val options = PreparationTaskPolicy.available(task, checklist)
        var selected by remember(task.id, originalRevision) { mutableStateOf(emptySet<String>()) }
        AlertDialog(
            onDismissRequest = { showPreparationSuggestions = false },
            title = { Text("Preparation suggestions") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Select only the tasks useful to this project.", color = MutedText)
                    if (options.isEmpty()) Text("All current suggestions are already in your task list.")
                    options.forEach { option ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = option in selected, onCheckedChange = { checked ->
                                selected = if (checked) selected + option else selected - option
                            })
                            Text(option, color = ProjectorIvory, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = options.any { it in selected }, onClick = {
                    checklist = PreparationTaskPolicy.insert(task, checklist, selected)
                    showPreparationSuggestions = false
                }) { Text("ADD SELECTED") }
            },
            dismissButton = { TextButton(onClick = { showPreparationSuggestions = false }) { Text("CANCEL") } },
        )
    }

    pendingAssetRemoval?.let { asset ->
        val usage = ResearchDeskPolicy.assetUsage(task.workspace, asset.id)
        val unique = assets.count { it.id == asset.id } == 1 && assets.singleOrNull { it.id == asset.id } == asset
        AlertDialog(
            onDismissRequest = { pendingAssetRemoval = null },
            title = { Text("Remove material reference?") },
            text = { Text(if (!unique) "The material identity is ambiguous or changed. Review the collection before removing it."
                else "Remove this reference from the Plan draft? The original file is not deleted. " +
                    "Saved links in ${usage.stages.size} stage(s) and ${usage.observationCount} observation(s) will remain as historical pointers. Save Plan to commit.") },
            confirmButton = { TextButton(enabled = unique && !briefReadOnly, onClick = {
                if (assets.singleOrNull { it.id == asset.id } == asset) assets = assets.filterNot { it.id == asset.id }
                pendingAssetRemoval = null
            }) { Text("REMOVE REFERENCE") } },
            dismissButton = { TextButton(onClick = { pendingAssetRemoval = null }) { Text("CANCEL") } },
        )
    }

    pendingTaskRemoval?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingTaskRemoval = null },
            title = { Text("Remove task?") },
            text = { Text("Remove " + item.title.ifBlank { "this untitled task" } + " from this Plan draft? Save to commit the change.") },
            confirmButton = { TextButton(onClick = {
                if (checklist.count { it.id == item.id } == 1 && checklist.single { it.id == item.id } == item)
                    checklist = checklist.filterNot { it.id == item.id }
                pendingTaskRemoval = null
            }) { Text("REMOVE") } },
            dismissButton = { TextButton(onClick = { pendingTaskRemoval = null }) { Text("CANCEL") } },
        )
    }

    pendingRemovalId?.let { rootId ->
        val affectedIds = CreatorContentStabilization.descendantIds(deliverables, setOf(rootId))
        val protectedIds = CreatorContentStabilization.protectedRemovalIds(deliverables, setOf(rootId))
        val count = affectedIds.size
        AlertDialog(
            onDismissRequest = { pendingRemovalId = null },
            title = { Text(if (protectedIds.isNotEmpty()) "Cannot remove published work" else "Remove output?") },
            text = {
                Text(
                    if (protectedIds.isNotEmpty())
                        "This output or a linked output has a publication record. It cannot be removed from the plan."
                    else if (count > 1)
                        "This will remove $count linked outputs from your draft plan. Save Plan to make the removal permanent."
                    else
                        "This will remove the output from your draft plan. Save Plan to make the removal permanent."
                )
            },
            confirmButton = {
                if (protectedIds.isEmpty()) {
                    TextButton(onClick = {
                        deliverables = deliverables.filterNot { it.id in affectedIds }
                        pendingRemovalId = null
                    }) { Text("REMOVE") }
                } else {
                    TextButton(onClick = { pendingRemovalId = null }) { Text("OK") }
                }
            },
            dismissButton = {
                if (protectedIds.isEmpty()) TextButton(onClick = { pendingRemovalId = null }) { Text("CANCEL") }
            },
        )
    }
}

@Composable
private fun Alpha3Overview(
    workspace: CreatorContentWorkspace,
    appliedTemplate: String,
    onApplyTemplate: (CreatorContentTemplate) -> Unit,
) {
    val progress = workspace.productionProgressPercent()
    val next = workspace.nextProductionStep()?.title ?: "No checklist step queued"
    val published = workspace.deliverables.count { it.status == CreatorDeliverableStatus.PUBLISHED }
    val pending = workspace.deliverables.size - published
    A3Title("OVERVIEW", "")
    if (appliedTemplate.isNotBlank()) Text("Template merged: $appliedTemplate", color = SuccessGreen, fontSize = BacklotUX10Tokens.eyebrow)
    Spacer(Modifier.height(8.dp))
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(16.dp)) {
            Text("TASKS $progress%", color = ProjectorIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(7.dp)); LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            if (workspace.nextProductionStep() != null) {
                Spacer(Modifier.height(10.dp))
                Text("Next · $next", color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(10.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 350.dp || LocalDensity.current.fontScale >= 1.3f
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            A3Metric("Sources", workspace.references.size.toString())
                            A3Metric("Assets", workspace.assets.size.toString())
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            A3Metric("Pending", pending.toString())
                            A3Metric("Published", published.toString())
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        A3Metric("Sources", workspace.references.size.toString())
                        A3Metric("Assets", workspace.assets.size.toString())
                        A3Metric("Pending", pending.toString())
                        A3Metric("Published", published.toString())
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    Text("TEMPLATES", color = MutedGold, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Black)
    Spacer(Modifier.height(6.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 350.dp || LocalDensity.current.fontScale >= 1.3f
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            CreatorProjectTemplates.contentTemplates.chunked(if (narrow) 1 else 2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    row.forEach { template ->
                        OutlinedButton(
                            onClick = { onApplyTemplate(template) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(template.name, fontSize = 12.sp) }
                    }
                    if (row.size == 1 && !narrow) Spacer(Modifier.weight(1f))
                }
            }
        }
    }

}

@Composable private fun A3Metric(label: String, value: String) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(value, color = ProjectorIvory, fontWeight = FontWeight.Bold, fontSize = 18.sp); Text(label, color = MutedText, fontSize = 11.sp) } }
@Composable private fun A3Title(title: String, @Suppress("UNUSED_PARAMETER") subtitle: String) { Text(title, color = ProjectorIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp)) }
@Composable private fun A3Empty(text: String) { Surface(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) { Text(text, color = MutedText, fontSize = 12.sp, modifier = Modifier.padding(14.dp)) } }

@Composable
private fun A3ReadOnly(label: String, value: String) {
    Text(label, color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Text(value, color = ProjectorIvory, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(13.dp))
    }
}

@Composable
private fun A3Field(label: String, value: String, onChange: (String) -> Unit, placeholder: String, minLines: Int = 1) {
    Text(label, color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), placeholder = { Text(placeholder) }, minLines = minLines, shape = RoundedCornerShape(14.dp))
    Spacer(Modifier.height(11.dp))
}

/** Saved brief reader has no editor journal, autosave or mutation callbacks. */
@Composable
internal fun D30SavedCreativeBrief(task: CreatorTask, onClose: () -> Unit) {
    val guidance = remember(task.contentDna) { AdaptiveCreativeBrief.forTask(task) }
    val saved = task.workspace
    var direction by rememberSaveable(task.id) { mutableStateOf(saved.viewerProblem.isNotBlank() || saved.angle.isNotBlank()) }
    var deeper by rememberSaveable(task.id) { mutableStateOf(saved.objective.isNotBlank() || saved.successCriteria.isNotBlank() || saved.constraints.isNotBlank()) }
    WorkspaceAdaptiveFrame {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, "Close brief", tint = ProjectorIvory) }
            Column(Modifier.weight(1f)) {
                Text("CREATIVE BRIEF · SAVED RECORD", color = MutedGold, fontSize = 12.sp)
                Text(task.title, color = ProjectorIvory, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text(guidance.identity, color = MutedGold, fontSize = 13.sp)
            Text("Your saved creative direction", color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("This brief is read only.", color = MutedText, fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            D30BriefField("promise", guidance.intention.label, "", saved.promise, true) {}
            D30BriefField("audience", guidance.audience.label, "", saved.audience, true) {}
            D30BriefDisclosure("Explore creative direction", "Context and your approach", direction, "brief-direction") { direction = !direction }
            if (direction) {
                D30BriefField("viewerProblem", guidance.context.label, "", saved.viewerProblem, true) {}
                D30BriefField("angle", guidance.approach.label, "", saved.angle, true) {}
            }
            D30BriefDisclosure("Deeper planning", "Objectives, success criteria and constraints", deeper, "brief-depth") { deeper = !deeper }
            if (deeper) {
                D30BriefField("objective", "Objective", "", saved.objective, true) {}
                D30BriefField("successCriteria", "Success criteria", "", saved.successCriteria, true) {}
                D30BriefField("constraints", "Constraints", "", saved.constraints, true) {}
            }
        }
    }
}

@Composable
private fun D30BriefField(key: String, label: String, prompt: String, value: String,
    readOnly: Boolean, onChange: (String) -> Unit) {
    Text(label, color = MutedGold, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(5.dp))
    if (readOnly) {
        Text(value.ifBlank { "Not recorded" }, color = ProjectorIvory, fontSize = 16.sp,
            lineHeight = 24.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp).testTag("brief-" + key))
    } else {
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth().testTag("brief-" + key),
            placeholder = { Text(prompt, fontSize = 14.sp) },
            textStyle = LocalTextStyle.current.copy(fontSize = 16.sp, lineHeight = 24.sp),
            minLines = 2, shape = RoundedCornerShape(14.dp))
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun D30BriefDisclosure(title: String, subtitle: String, expanded: Boolean, tag: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .testTag(tag).semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
        shape = RoundedCornerShape(14.dp), color = CinemaSurface,
        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = ProjectorIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedGold)
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun A3ReferenceCard(
    ref: CreatorProjectReference,
    onChange: (CreatorProjectReference) -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(15.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(12.dp)) {
            OutlinedTextField(ref.label, { onChange(ref.copy(label = it)) }, Modifier.fillMaxWidth(), label = { Text("Label") }, singleLine = true)
            Spacer(Modifier.height(6.dp)); OutlinedTextField(ref.url, { onChange(ref.copy(url = it)) }, Modifier.fillMaxWidth(), label = { Text("URL") }, singleLine = true)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (CreatorWorkspaceLinkRules.isWebUrl(ref.url)) {
                    TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("OPEN")
                    }
                }
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text("REMOVE") }
            }
        }
    }
}

@Composable
private fun A3AssetCard(
    asset: CreatorProjectAsset,
    onChange: (CreatorProjectAsset) -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(15.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.AttachFile, null, tint = MutedGold); Spacer(Modifier.width(6.dp)); Text(asset.kind.name, color = MutedGold, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(6.dp)); OutlinedTextField(asset.label, { onChange(asset.copy(label = it)) }, Modifier.fillMaxWidth(), label = { Text("Label") }, singleLine = true)
            Spacer(Modifier.height(6.dp)); Text(asset.location, color = MutedText, fontSize = BacklotUX10Tokens.eyebrow, maxLines = 2)
            Spacer(Modifier.height(6.dp)); OutlinedTextField(asset.notes, { onChange(asset.copy(notes = it)) }, Modifier.fillMaxWidth(), label = { Text("Notes") }, minLines = 2)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (CreatorWorkspaceLinkRules.isAssetLocation(asset.location)) {
                    TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("OPEN")
                    }
                }
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text("REMOVE") }
            }
        }
    }
}

@Composable
private fun A3ChecklistCard(
    item: CreatorChecklistItem,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onChange: (CreatorChecklistItem) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp), CinemaSurface, border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(item.title, { onChange(item.copy(title = it)) }, Modifier.fillMaxWidth(),
                label = { Text("Task title") }, singleLine = true)
            val statusLabel = when (item.status) {
                CreatorChecklistStatus.TODO -> "To do"
                CreatorChecklistStatus.DONE -> "Done"
                CreatorChecklistStatus.SKIPPED -> "Skipped"
            }
            TextButton(onClick = {
                val next = when (item.status) {
                    CreatorChecklistStatus.TODO -> CreatorChecklistStatus.DONE
                    CreatorChecklistStatus.DONE -> CreatorChecklistStatus.SKIPPED
                    CreatorChecklistStatus.SKIPPED -> CreatorChecklistStatus.TODO
                }
                onChange(item.copy(status = next))
            }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Status: " + statusLabel + " · change", color = if (item.status == CreatorChecklistStatus.DONE) SuccessGreen else MutedGold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, "Remove task") }
            }
        }
    }
}

@Composable
private fun A3DeliverableCard(
    deliverable: CreatorDeliverable,
    parentTitle: String?,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onChange: (CreatorDeliverable) -> Unit,
    onDerivative: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember(deliverable.id) { mutableStateOf(false) }
    val published = deliverable.status == CreatorDeliverableStatus.PUBLISHED
    val accent = when (deliverable.status) { CreatorDeliverableStatus.PLANNED -> MutedText; CreatorDeliverableStatus.READY -> MutedGold; CreatorDeliverableStatus.PUBLISHED -> SuccessGreen }
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), CinemaSurface, border = BorderStroke(1.dp, accent.copy(alpha = .55f))) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${deliverable.platform} · ${deliverable.format}", color = ProjectorIvory, fontWeight = FontWeight.Black, fontSize = 10.sp)
                    if (!parentTitle.isNullOrBlank()) Text("Derived from $parentTitle", color = MutedGold, fontSize = BacklotUX10Tokens.eyebrow)
                    if (deliverable.deadlineLabel.isNotBlank()) Text("Target ${deliverable.deadlineLabel}", color = MutedText, fontSize = BacklotUX10Tokens.eyebrow)
                }
                Text(deliverable.status.name, color = accent, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Black)
                IconButton(onClick = { expanded = !expanded }) { Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "Details") }
            }
            OutlinedTextField(
                deliverable.title,
                { onChange(deliverable.copy(title = it)) },
                Modifier.fillMaxWidth(),
                label = { Text("Title") },
                singleLine = true,
                enabled = !published,
            )
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickDateTime(context) { label -> onChange(deliverable.copy(deadlineLabel = label)) } }, enabled = !published) { Text(if (deliverable.deadlineLabel.isBlank()) "SET TARGET" else "CHANGE TARGET", fontSize = BacklotUX10Tokens.eyebrow) }
                IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, "Remove") }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (published) "Live metadata and reopen actions are locked to Publish Studio so history stays complete."
                else "Readiness and publication are managed in Publish Studio.",
                color = if (published) SuccessGreen else MutedGold,
                fontSize = BacklotUX10Tokens.eyebrow,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onDerivative) { Text("DERIVE") }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(deliverable.platform, { onChange(deliverable.copy(platform = it)) }, Modifier.weight(1f), label = { Text("Platform") }, singleLine = true, enabled = !published)
                    OutlinedTextField(deliverable.format, { onChange(deliverable.copy(format = it)) }, Modifier.weight(1f), label = { Text("Format") }, singleLine = true, enabled = !published)
                }
                Spacer(Modifier.height(6.dp)); OutlinedTextField(deliverable.description, { onChange(deliverable.copy(description = it)) }, Modifier.fillMaxWidth(), label = { Text("Caption / description") }, minLines = 3, enabled = !published)
                Spacer(Modifier.height(6.dp)); OutlinedTextField(deliverable.tags, { onChange(deliverable.copy(tags = it)) }, Modifier.fillMaxWidth(), label = { Text("Tags / hashtags") }, minLines = 2, enabled = !published)
                Spacer(Modifier.height(6.dp)); OutlinedTextField(deliverable.thumbnailConcept, { onChange(deliverable.copy(thumbnailConcept = it)) }, Modifier.fillMaxWidth(), label = { Text("Thumbnail / cover concept") }, minLines = 2, enabled = !published)
                if (deliverable.publishedUrl.isNotBlank()) {
                    Spacer(Modifier.height(6.dp)); A3ReadOnly("LIVE URL", deliverable.publishedUrl)
                }
            }
        }
    }
}

private fun pickDateTime(context: android.content.Context, onPicked: (String) -> Unit) {
    val calendar = Calendar.getInstance()
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            calendar.set(year, month, day, hour, minute, 0)
            val formatter = SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault())
            onPicked(formatter.format(calendar.time))
        }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
    }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
}
