package com.framebynavin.app.ui

import android.os.Bundle
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Alpha6WorkspaceMode { HUB, BLUEPRINT, PROJECT, SCRIPT, PUBLISH, STAGE, OUTPUT, BOARD, LEARN, PREPARATION }

private data class V211HistoricalPlanFieldRequest(
    val sourceId: String,
    val label: String,
    val text: String,
    val projectId: String,
    val workspaceRevision: Long,
)


private data class V211HistoricalScriptNotesRequest(
    val sourceId: String,
    val label: String,
    val text: String,
    val projectId: String,
    val workspaceRevision: Long,
    val studioRevision: Long,
)

private data class V211HistoricalPublishDescriptionRequest(
    val sourceId: String,
    val projectId: String,
    val workspaceRevision: Long,
    val deliverableId: String,
    val platform: String,
    val format: String,
    val text: String,
)

class ContentWorkspaceActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PROJECT_ID = "project_id"
        /** One-shot Home navigation hint. Validated again against loaded task/stage. */
        const val EXTRA_HOME_CONTINUE_STAGE_ID = "home_continue_stage_id"
        private const val STATE_EDITOR_MODE = "content_project_editor_mode"
        private const val STATE_PLAN_BRIEF = "d30_plan_brief"
        private const val STATE_PREPARATION_TASKS = "d33_preparation_tasks"
        private const val STATE_PREPARATION_STAGE_TEMPLATE = "d33_preparation_stage_template"
        private const val STATE_PLAN_SECTION = "d30_plan_section"
        private const val STATE_STAGE_ID = "cw3_selected_stage_id"
        private const val STATE_OBSERVATION_ID = "d31_selected_observation_id"
        private const val STATE_RESEARCH_TEMPLATE = "d31_selected_research_template"
        private const val STATE_RESEARCH_COLLECTION = "d31_plan_collection"
        private const val STATE_OUTPUT_ID = "cw4_selected_output_id"
        private const val STATE_LEARNING_OUTPUT_ID = "ux051e_selected_learning_output_id"
    }

    private val store by lazy { TaskStore(applicationContext) }
    /** Alpha4/5 compatibility source only. Alpha6+ saves structured scripts inside the project workspace. */
    private val legacyScriptStore by lazy { ScriptStudioStore(applicationContext) }
    private val publicationRecovery by lazy { CreatorPublicationRecovery(applicationContext) }
    private lateinit var editorDrafts: CreatorEditorDraftStore
    private var loadedGeneration: Long = -1L
    private val saveGate = CreatorWorkspaceSaveGate()
    private var task by mutableStateOf<CreatorTask?>(null)
    private var scriptStudio by mutableStateOf<CreatorScriptStudio?>(null)
    private var scriptSession by mutableStateOf(ScriptEditorSession())
    private var planSession by mutableStateOf<PlanEditorSession?>(null)
    private var publishSession by mutableStateOf<PublishEditorSession?>(null)
    private var publishSaveInFlight by mutableStateOf(false)
    private var stageSession by mutableStateOf<StageEditorSession?>(null)
    private var scriptSaveInFlight by mutableStateOf(false)
    private var mode by mutableStateOf(Alpha6WorkspaceMode.HUB)
    private var selectedStageId by mutableStateOf("")
    private var selectedObservationId by mutableStateOf("")
    private var selectedResearchTemplate by mutableStateOf("")
    private var researchSwitchInFlight by mutableStateOf(false)
    private var selectedOutputCraftId by mutableStateOf("")
    private var selectedLearningOutputId by mutableStateOf("")
    private var learningSaveInFlight by mutableStateOf(false)
    private var learningSaveError by mutableStateOf<String?>(null)
    private var outputSaveInFlight by mutableStateOf(false)
    private var outputSession: ScopedOutputEditorSession<CreatorOutputCraftDraft>? = null
    private var learningSession: ScopedOutputEditorSession<CreatorOutputLearningDraft>? = null
    private var error by mutableStateOf<String?>(null)
    private var confirmEditorClose by mutableStateOf(false)
    private var draftBlocker by mutableStateOf<WorkspaceDraftConflictPolicy.Blocked?>(null)
    /** A stage-tool switch is only performed after the existing discard confirmation. */
    private var planOpenBrief by mutableStateOf(false)
    private var preparationTasks by mutableStateOf(false)
    private var preparationSection by mutableStateOf(0)
    private var preparationStageTemplate by mutableStateOf("")
    private var restoredPreparationTasks = false
    private var restoredPreparationStageTemplate = ""
    private var planOpenSection by mutableStateOf("")
    private var planResearchCollection by mutableStateOf("Sources")
    private var pendingStageToolMode by mutableStateOf<Alpha6WorkspaceMode?>(null)
    /** Captured at the tool-switch tap; saved only after a successful revision-gated write. */
    private var pendingStageToolDraft by mutableStateOf<Pair<Long, CreatorStageWork>?>(null)
    private var stageSwitchSaveInFlight by mutableStateOf(false)
    private var heldDraftReviews by mutableStateOf<List<CreatorEditorDraftStore.HeldDraftPreview>?>(null)
    private var pendingHeldField by mutableStateOf<V211HistoricalPlanFieldRequest?>(null)
    private var planRecoveredField by mutableStateOf<V211PlanFieldRecovery?>(null)
    private var planRecoveryNonce = 0L
    private var pendingHistoricalScriptNotes by mutableStateOf<V211HistoricalScriptNotesRequest?>(null)
    private var scriptRecoveredNotes by mutableStateOf<V211ScriptNotesRecovery?>(null)
    private var scriptNotesRecoveryNonce = 0L
    private var pendingHistoricalPublishDescription by
        mutableStateOf<V211HistoricalPublishDescriptionRequest?>(null)
    private var recoveredPublishDescription by mutableStateOf<V211PublishDescriptionRecovery?>(null)
    private var publishDescriptionRecoveryNonce = 0L
    private var restoreModeAfterLoad: Alpha6WorkspaceMode? = null
    private var restorePlanBrief = false
    private var restorePlanSection = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        VisualExperiencePrefs.initialize(applicationContext)
        editorDrafts = CreatorEditorDraftStore(applicationContext)
        window.setBackgroundDrawable(ColorDrawable(BacklotBackground.toArgb()))
        selectedStageId = savedInstanceState?.getString(STATE_STAGE_ID).orEmpty()
        selectedObservationId = savedInstanceState?.getString(STATE_OBSERVATION_ID).orEmpty()
        selectedResearchTemplate = savedInstanceState?.getString(STATE_RESEARCH_TEMPLATE).orEmpty()
        selectedOutputCraftId = savedInstanceState?.getString(STATE_OUTPUT_ID).orEmpty()
        selectedLearningOutputId =
            savedInstanceState?.getString(STATE_LEARNING_OUTPUT_ID).orEmpty()
        restoreModeAfterLoad = savedInstanceState?.getString(STATE_EDITOR_MODE)?.let { saved ->
            runCatching { Alpha6WorkspaceMode.valueOf(saved) }.getOrNull()
        }?.takeUnless { it == Alpha6WorkspaceMode.HUB }
        restorePlanBrief = savedInstanceState?.getBoolean(STATE_PLAN_BRIEF) == true
        restorePlanSection = savedInstanceState?.getString(STATE_PLAN_SECTION).orEmpty()
        restoredPreparationTasks = savedInstanceState?.getBoolean(STATE_PREPARATION_TASKS) == true
        restoredPreparationStageTemplate = savedInstanceState?.getString(STATE_PREPARATION_STAGE_TEMPLATE).orEmpty()
        planResearchCollection = savedInstanceState?.getString(STATE_RESEARCH_COLLECTION)?.takeIf { it in setOf("Sources", "Materials", "Observations") } ?: "Sources"
        val projectId = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        setContent {
            FrameByNavinTheme {
                LaunchedEffect(mode) { if (mode == Alpha6WorkspaceMode.HUB) { preparationTasks = false; preparationStageTemplate = "" } }
                val planTask = task?.takeIf { mode == Alpha6WorkspaceMode.PROJECT && !AdaptiveCreativeBrief.readOnly(it) }
                LaunchedEffect(planTask?.id, planTask?.workspace?.revision, loadedGeneration) {
                    if (planTask == null) {
                        planSession = null
                    } else if (planSession?.matches(planTask, loadedGeneration) != true) {
                        val generation = loadedGeneration
                        val opened = withContext(Dispatchers.IO) {
                            runCatching { PlanEditorSession.open(applicationContext, planTask, generation) }
                        }
                        if (mode == Alpha6WorkspaceMode.PROJECT && task?.id == planTask.id &&
                            task?.workspace?.revision == planTask.workspace.revision && loadedGeneration == generation) {
                            opened.onSuccess { openedSession ->
                                if (preparationTasks && openedSession.recovered?.let { !PreparationTaskPolicy.taskOnly(planTask.workspace, it) } == true) {
                                    // Do not mount a restricted editor over a mixed Plan draft.
                                    preparationTasks = false
                                    planOpenSection = "PRODUCTION"
                                    planSession = openedSession
                                    android.widget.Toast.makeText(applicationContext,
                                        "Earlier Plan changes include other sections. Review the full Plan before saving.",
                                        android.widget.Toast.LENGTH_LONG).show()
                                } else planSession = openedSession
                            }.onFailure {
                                error = it.message ?: "Could not open the Plan draft safely."
                            }
                        }
                    }
                }
                val publishTask = task?.takeIf { mode == Alpha6WorkspaceMode.PUBLISH &&
                    it.archivedAtMillis == 0L && it.status != TaskStatus.SKIPPED }
                LaunchedEffect(publishTask?.id, publishTask?.workspace?.revision, loadedGeneration) {
                    if (publishTask == null) publishSession = null
                    else if (publishSession?.matches(publishTask, loadedGeneration) != true) {
                        val generation = loadedGeneration
                        val opened = withContext(Dispatchers.IO) {
                            runCatching { PublishEditorSession.open(applicationContext, publishTask, generation) }
                        }
                        if (mode == Alpha6WorkspaceMode.PUBLISH && task?.id == publishTask.id &&
                            task?.workspace?.revision == publishTask.workspace.revision && loadedGeneration == generation) {
                            opened.onSuccess { publishSession = it }.onFailure {
                                error = it.message ?: "Could not safely open publication details."
                            }
                        }
                    }
                }
                val stageTask = task?.takeIf { mode == Alpha6WorkspaceMode.STAGE && !AdaptiveCreativeBrief.readOnly(it) }
                LaunchedEffect(stageTask?.id, stageTask?.workspace?.revision, selectedStageId, loadedGeneration) {
                    if (stageTask == null) stageSession = null
                    else if (stageSession?.matches(stageTask, selectedStageId, loadedGeneration) != true) {
                        val stageId = selectedStageId
                        val generation = loadedGeneration
                        val opened = withContext(Dispatchers.IO) {
                            runCatching { StageEditorSession.open(applicationContext, stageTask, stageId, generation) }
                        }
                        if (mode == Alpha6WorkspaceMode.STAGE && task?.id == stageTask.id &&
                            task?.workspace?.revision == stageTask.workspace.revision &&
                            selectedStageId == stageId && loadedGeneration == generation) {
                            opened.onSuccess { stageSession = it }.onFailure {
                                error = it.message ?: "Could not safely open this stage draft."
                            }
                        }
                    }
                }
                // The editors are Activity-owned screens now. Keep the same unsaved-draft
                // confirmation on system Back that the previous Dialog window provided.
                BackHandler(enabled = outputSaveInFlight || learningSaveInFlight || publishSaveInFlight || scriptSaveInFlight || researchSwitchInFlight || stageSwitchSaveInFlight) { /* Keep the current script session until the operation finishes. */ }
                BackHandler(enabled = !outputSaveInFlight && !learningSaveInFlight && !publishSaveInFlight && !scriptSaveInFlight && !researchSwitchInFlight && !stageSwitchSaveInFlight && !confirmEditorClose && error == null && mode != Alpha6WorkspaceMode.HUB) {
                    if (mode == Alpha6WorkspaceMode.PROJECT && task?.let { current ->
                            AdaptiveCreativeBrief.readOnly(current) || planSession == null
                        } == true) {
                        mode = Alpha6WorkspaceMode.HUB
                    } else if (mode == Alpha6WorkspaceMode.STAGE && (stageSession == null || task?.let { AdaptiveCreativeBrief.readOnly(it) } == true)) {
                        mode = Alpha6WorkspaceMode.HUB
                    } else if (mode == Alpha6WorkspaceMode.SCRIPT &&
                        task?.let { !WritingStudioPolicy.editable(it) } == true) {
                        mode = Alpha6WorkspaceMode.HUB
                    } else if (mode == Alpha6WorkspaceMode.PUBLISH && (publishSession == null ||
                            task?.let { it.archivedAtMillis != 0L || it.status == TaskStatus.SKIPPED } == true)) {
                        mode = Alpha6WorkspaceMode.HUB
                    } else if (mode == Alpha6WorkspaceMode.BLUEPRINT || mode == Alpha6WorkspaceMode.BOARD || mode == Alpha6WorkspaceMode.PREPARATION) {
                        mode = Alpha6WorkspaceMode.HUB
                    } else if (mode == Alpha6WorkspaceMode.LEARN && learningSaveInFlight) {
                        android.widget.Toast.makeText(
                            applicationContext, "Finish saving the reflection before leaving.",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        pendingStageToolMode = null
                        pendingStageToolDraft = null
                        confirmEditorClose = true
                    }
                }
                Box(Modifier.fillMaxSize().background(BacklotBackground)) {
                    when {
                        error != null -> Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
                            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                                Text("Workspace needs attention", color = ProjectorIvory)
                                Spacer(Modifier.height(8.dp))
                                Text(error.orEmpty(), color = MutedText)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { load(projectId) }) { Text("RELOAD PROJECT") }
                                TextButton(onClick = { error = null; mode = Alpha6WorkspaceMode.HUB }) { Text("BACK TO HUB") }
                                TextButton(onClick = { finish() }) { Text("CLOSE") }
                            }
                        }
                        task == null -> Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        mode == Alpha6WorkspaceMode.HUB -> V19ContentWorkspaceAlpha6Hub(
                            task = task!!,
                            blueprint = CreatorContentBlueprintEngine.forTask(
                                task = task!!,
                                profile = CreatorOsSettingsStore(applicationContext).snapshot().creatorProfile,
                            ),
                            onDismiss = { finish() },
                            onOpenBlueprint = { mode = Alpha6WorkspaceMode.BLUEPRINT },
                            onOpenProject = {
                                planOpenBrief = false
                                planOpenSection = ""
                                mode = Alpha6WorkspaceMode.PROJECT
                            },
                            onOpenBrief = {
                                planOpenBrief = true
                                planOpenSection = ""
                                mode = Alpha6WorkspaceMode.PROJECT
                            },
                            onOpenPlanSection = { target ->
                                planOpenBrief = false
                                planResearchCollection = "Sources"
                                planOpenSection = target.takeIf {
                                    it in setOf("RESEARCH", "ASSETS", "PRODUCTION", "DELIVERABLES")
                                }.orEmpty()
                                mode = Alpha6WorkspaceMode.PROJECT
                            },
                            onOpenScript = { openScriptStudio(task!!) },
                            onOpenPublish = { mode = Alpha6WorkspaceMode.PUBLISH },
                            onOpenStage = { stageId -> openStage(stageId) },
                            onOpenOutputCraft = { mode = Alpha6WorkspaceMode.OUTPUT },
                            onOpenBoard = { mode = Alpha6WorkspaceMode.BOARD },
                            onOpenLearning = { mode = Alpha6WorkspaceMode.LEARN },
                            onOpenPreparation = { preparationSection = 0; mode = Alpha6WorkspaceMode.PREPARATION },
                        )
                        mode == Alpha6WorkspaceMode.PREPARATION -> D33PreparationDesk(task!!,
                            onClose = { mode = Alpha6WorkspaceMode.HUB },
                            initialSection = preparationSection,
                            onEditStage = { key -> openPreparationStage(key) },
                            onEditTasks = {
                                if (!AdaptiveCreativeBrief.readOnly(task!!)) {
                                    preparationTasks = true
                                    planOpenBrief = false
                                    planOpenSection = "PRODUCTION"
                                    mode = Alpha6WorkspaceMode.PROJECT
                                }
                            })
                        mode == Alpha6WorkspaceMode.LEARN -> CW52OutputLearningDesk(
                            task = task!!,
                            onBack = { outputId, editorRevision ->
                                selectedLearningOutputId = outputId
                                if (!learningSaveInFlight &&
                                    editorRevision == task!!.workspace.revision) {
                                    confirmEditorClose = true
                                }
                            },
                            onOpenPublish = {
                                confirmEditorClose = false
                                mode = Alpha6WorkspaceMode.PUBLISH
                            },
                            onSelectedOutput = { selectedLearningOutputId = it },
                            onDiscardDraft = { outputId, expectedRevision ->
                                discardLearningDraft(task!!.id, outputId, expectedRevision)
                            },
                            saving = learningSaveInFlight,
                            generation = loadedGeneration,
                            onSessionChanged = {
                                if (learningSession !== it) learningSaveError = null
                                learningSession = it
                            },
                            saveError = learningSaveError,
                            onClaimedSave = { session, draft ->
                                appendOutputLearning(session.projectId, session.revision, draft, session)
                            },
                            initialSelectedOutputId = selectedLearningOutputId,
                            onOpenPlanOutputs = {
                                planOpenBrief = false
                                planOpenSection = "DELIVERABLES"
                                confirmEditorClose = false
                                mode = Alpha6WorkspaceMode.PROJECT
                            },
                            onSave = { expectedRevision, draft ->
                                appendOutputLearning(task!!.id, expectedRevision, draft)
                            },
                        )
                        mode == Alpha6WorkspaceMode.BOARD -> CW51CreativeBoard(
                            task = task!!,
                            onBack = { mode = Alpha6WorkspaceMode.HUB },
                            onOpenPlanSection = { target ->
                                planOpenBrief = false
                                planResearchCollection = "Sources"
                                planOpenSection = target.takeIf {
                                    it in setOf("RESEARCH", "ASSETS", "PRODUCTION", "DELIVERABLES")
                                }.orEmpty()
                                mode = Alpha6WorkspaceMode.PROJECT
                            },
                            onOpenStage = { id -> openStage(id) },
                            onOpenScript = { openScriptStudio(task!!) },
                            onOpenPublish = { mode = Alpha6WorkspaceMode.PUBLISH },
                            onOpenOutputCraft = { mode = Alpha6WorkspaceMode.OUTPUT },
                        )
                        mode == Alpha6WorkspaceMode.OUTPUT -> CW4OutputCraftDesk(
                            task = task!!,
                            onBack = { if (!outputSaveInFlight) confirmEditorClose = true },
                            onOpenMainScript = { if (!outputSaveInFlight) openScriptStudio(task!!) },
                            saving = outputSaveInFlight,
                            generation = loadedGeneration,
                            onSessionChanged = { outputSession = it },
                            onSelectedOutput = { selectedOutputCraftId = it },
                            initialSelectedOutputId = selectedOutputCraftId,
                            onSaveDerivativeScript = { expectedRev, script ->
                                saveOutputScript(task!!.id, expectedRev, script)
                            },
                            onAddEditVersion = { expectedRev, outputId, label, link, notes ->
                                addOutputCut(task!!.id, expectedRev, outputId, label, link, notes)
                            },
                            onReviewEditVersion = { expectedRev, versionId, status ->
                                reviewOutputCut(task!!.id, expectedRev, versionId, status)
                            },
                        )
                        mode == Alpha6WorkspaceMode.STAGE && !AdaptiveCreativeBrief.readOnly(task!!) &&
                            stageSession?.matches(task!!, selectedStageId, loadedGeneration) != true ->
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
                        mode == Alpha6WorkspaceMode.STAGE -> CW3StageDesk(
                            task = task!!,
                            stage = CreatorWorkflowEngine.templateFor(task!!).stages.firstOrNull {
                                it.id == selectedStageId
                            } ?: CreatorWorkflowEngine.currentStage(task!!),
                            session = stageSession,
                            onBack = {
                                if (AdaptiveCreativeBrief.readOnly(task!!)) mode = Alpha6WorkspaceMode.HUB
                                else {
                                pendingStageToolMode = null
                                pendingStageToolDraft = null
                                confirmEditorClose = true
                                }
                            },
                            requestedObservationId = selectedObservationId,
                            researchOrigin = selectedResearchTemplate.isNotBlank(),
                            preparationOrigin = preparationStageTemplate.isNotBlank(),
                            onReturnPreparation = { revision, edited ->
                                val current = task!!
                                val persisted = CreatorStageWorkPolicy.find(current.workspace, edited.workflowTemplateId, edited.stageId)
                                    ?: CreatorStageWork(edited.workflowTemplateId, edited.stageId)
                                pendingStageToolDraft = revision to edited
                                pendingStageToolMode = Alpha6WorkspaceMode.PREPARATION
                                if (edited == persisted) discardStageEditor() else confirmEditorClose = true
                            },
                            researchNavigationPending = confirmEditorClose || stageSwitchSaveInFlight,
                            onReturnResearch = { revision, edited ->
                                pendingStageToolDraft = revision to edited
                                pendingStageToolMode = Alpha6WorkspaceMode.PROJECT
                                confirmEditorClose = true
                            },
                            onSave = { revision, edited ->
                                saveStageWork(task!!.id, revision, edited,
                                    nextMode = if (preparationStageTemplate.isNotBlank()) Alpha6WorkspaceMode.PREPARATION
                                    else if (selectedResearchTemplate.isNotBlank()) Alpha6WorkspaceMode.PROJECT else Alpha6WorkspaceMode.HUB)
                            },
                            onOpenMainTool = { destination, revision, edited ->
                                pendingStageToolDraft = revision to edited
                                pendingStageToolMode = when (destination) {
                                    StageWorkspaceDestination.SCRIPT -> Alpha6WorkspaceMode.SCRIPT
                                    StageWorkspaceDestination.PUBLISH -> Alpha6WorkspaceMode.PUBLISH
                                    StageWorkspaceDestination.PLAN,
                                    StageWorkspaceDestination.HUB -> Alpha6WorkspaceMode.PROJECT
                                }
                                confirmEditorClose = true
                            },
                            onOpenOutputCraft = { revision, edited ->
                                pendingStageToolDraft = revision to edited
                                pendingStageToolMode = Alpha6WorkspaceMode.OUTPUT
                                confirmEditorClose = true
                            },
                        )
                        mode == Alpha6WorkspaceMode.BLUEPRINT -> V20ContentBlueprintDialog(
                            task = task!!,
                            blueprint = CreatorContentBlueprintEngine.forTask(
                                task = task!!,
                                profile = CreatorOsSettingsStore(applicationContext).snapshot().creatorProfile,
                            ),
                            onDismiss = { mode = Alpha6WorkspaceMode.HUB },
                        )
                        mode == Alpha6WorkspaceMode.PROJECT && ResearchDeskPolicy.savedCollection(task!!, planOpenSection) != null ->
                            D31SavedResearchDesk(task!!, initialCollection = ResearchDeskPolicy.savedCollection(task!!, planOpenSection)!!,
                                onClose = { mode = Alpha6WorkspaceMode.HUB })
                        mode == Alpha6WorkspaceMode.PROJECT && planOpenBrief && AdaptiveCreativeBrief.readOnly(task!!) ->
                            D30SavedCreativeBrief(task!!, onClose = { mode = Alpha6WorkspaceMode.HUB })
                        mode == Alpha6WorkspaceMode.PROJECT && AdaptiveCreativeBrief.readOnly(task!!) ->
                            D33PreparationDesk(task!!, onClose = { mode = Alpha6WorkspaceMode.HUB })
                        mode == Alpha6WorkspaceMode.PROJECT && planSession?.matches(task!!, loadedGeneration) != true ->
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        mode == Alpha6WorkspaceMode.PROJECT -> V19ContentWorkspaceAlpha3Dialog(
                            task = task!!,
                            session = checkNotNull(planSession),
                            onDismiss = { confirmEditorClose = true },
                            onSave = { id, revision, workspace ->
                                saveProject(id, revision, workspace, Alpha6WorkspaceMode.PROJECT)
                            },
                            researchSwitchInFlight = researchSwitchInFlight,
                            initialResearchCollection = planResearchCollection,
                            onResearchSwitch = { target, revision, workspace, save ->
                                switchToObservation(target, revision, workspace, save)
                            },
                            onSaveBrief = { id, revision, workspace ->
                                saveProject(id, revision, workspace, Alpha6WorkspaceMode.PROJECT, requireEditableBrief = true)
                            },
                            hasHeldDraft = editorDrafts.hasHeldDraftForEditor(task!!.id, "project"),
                            onReviewHeld = { openHeldDraftReviews(task!!.id, "project") },
                            pendingFieldRecovery = planRecoveredField,
                            startOnBrief = planOpenBrief,
                            startSectionName = planOpenSection,
                            tasksOnly = preparationTasks,
                            onFieldRecoveryHandled = { nonce ->
                                if (planRecoveredField?.nonce == nonce) planRecoveredField = null
                            },
                            onSaveAndScript = { id, revision, workspace ->
                                saveProject(
                                    id, revision, workspace, Alpha6WorkspaceMode.PROJECT,
                                    nextMode = Alpha6WorkspaceMode.SCRIPT,
                                )
                            },
                        )
                        mode == Alpha6WorkspaceMode.SCRIPT && !WritingStudioPolicy.editable(task!!) ->
                            D32SavedScriptReader(task!!, onClose = { mode = Alpha6WorkspaceMode.HUB })
                        mode == Alpha6WorkspaceMode.SCRIPT && scriptStudio != null -> V19ScriptStudioAlpha4Dialog(
                            task = task!!,
                            studio = scriptStudio!!,
                            onDismiss = { if (!scriptSaveInFlight) confirmEditorClose = true },
                            session = scriptSession,
                            draftStore = editorDrafts,
                            saveInFlight = scriptSaveInFlight,
                            onAuthorizedSave = { studioRevision, workspaceRevision, draft, authorization, publish ->
                                saveScriptStudio(task!!.id, studioRevision, workspaceRevision, draft,
                                    nextMode = if (publish) Alpha6WorkspaceMode.PUBLISH else Alpha6WorkspaceMode.HUB,
                                    authorization = authorization)
                            },
                            hasHeldDraft = editorDrafts.hasHeldDraftForEditor(task!!.id, "script"),
                            onReviewHeld = { openHeldDraftReviews(task!!.id, "script") },
                            pendingNotesRecovery = scriptRecoveredNotes,
                            onNotesRecoveryHandled = { nonce ->
                                if (scriptRecoveredNotes?.nonce == nonce) scriptRecoveredNotes = null
                            },
                        )
                        mode == Alpha6WorkspaceMode.PUBLISH && (task!!.archivedAtMillis != 0L || task!!.status == TaskStatus.SKIPPED) ->
                            SavedPublishReader(task!!, onClose = { mode = Alpha6WorkspaceMode.HUB })
                        mode == Alpha6WorkspaceMode.PUBLISH && publishSession?.matches(task!!, loadedGeneration) != true ->
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        mode == Alpha6WorkspaceMode.PUBLISH -> V19PublishStudioAlpha5Dialog(
                            task = task!!,
                            session = checkNotNull(publishSession),
                            saveInFlight = publishSaveInFlight,
                            onDismiss = { if (!publishSaveInFlight) confirmEditorClose = true },
                            hasHeldDraft = editorDrafts.hasHeldDraftForEditor(task!!.id, "publish"),
                            onReviewHeld = { openHeldDraftReviews(task!!.id, "publish") },
                            pendingDescriptionRecovery = recoveredPublishDescription,
                            onDescriptionRecoveryHandled = { nonce ->
                                if (recoveredPublishDescription?.nonce == nonce)
                                    recoveredPublishDescription = null
                            },
                            onSave = { id, revision, workspace -> saveProject(id, revision, workspace, Alpha6WorkspaceMode.PUBLISH) },
                        )
                        else -> Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    heldDraftReviews?.let { previews ->
                        V211HeldDraftReviewDialog(
                            drafts = previews,
                            onDismiss = { heldDraftReviews = null },
                            projectId = task!!.id,
                            onHistoricalDraftDiscarded = { heldDraftReviews = null },
                            allowPlanFieldStaging = mode == Alpha6WorkspaceMode.PROJECT,
                            allowScriptNotesStaging = mode == Alpha6WorkspaceMode.SCRIPT,
                            eligiblePublishOutputIds =
                                if (mode == Alpha6WorkspaceMode.PUBLISH && publishSession != null && !publishSaveInFlight)
                                    task!!.workspace.deliverables
                                        .filter { it.status == CreatorDeliverableStatus.PLANNED }
                                        .map { it.id }.toSet()
                                else emptySet(),
                            onStagePublishDescription = { sourceId, outputId, platform, format, text ->
                                val current = task
                                if (mode == Alpha6WorkspaceMode.PUBLISH && publishSession != null && !publishSaveInFlight && current != null &&
                                    V211CanStageHistoricalPublishDescription(
                                        current.workspace.deliverables, outputId, platform, format,
                                    )
                                ) {
                                    pendingHistoricalPublishDescription =
                                        V211HistoricalPublishDescriptionRequest(
                                            sourceId = sourceId, projectId = current.id,
                                            workspaceRevision = current.workspace.revision,
                                            deliverableId = outputId, platform = platform,
                                            format = format, text = text,
                                        )
                                    heldDraftReviews = null
                                }
                            },
                            onStageScriptNotes = { sourceId, label, text ->
                                val current = task
                                val studio = scriptStudio
                                if (mode == Alpha6WorkspaceMode.SCRIPT && current != null &&
                                    studio != null && label == "Creator notes") {
                                    pendingHistoricalScriptNotes = V211HistoricalScriptNotesRequest(
                                        sourceId, label, text, current.id,
                                        current.workspace.revision, studio.revision,
                                    )
                                    heldDraftReviews = null
                                }
                            },
                            onStagePlanField = { sourceId, label, text ->
                                val current = task
                                if (mode == Alpha6WorkspaceMode.PROJECT && current != null) {
                                    pendingHeldField = V211HistoricalPlanFieldRequest(
                                        sourceId, label, text, current.id, current.workspace.revision,
                                    )
                                    heldDraftReviews = null
                                }
                            },
                        )
                    }

                    pendingHeldField?.let { request ->
                        AlertDialog(
                            onDismissRequest = { pendingHeldField = null },
                            title = { Text("Use earlier Plan text?") },
                            text = {
                                Text("Replace only the unsaved ${request.label} field with earlier text? " +
                                    "Your current project will not change until you review and choose Save.")
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    pendingHeldField = null
                                    stageHistoricalPlanField(request)
                                }) { Text("USE FIELD") }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingHeldField = null }) { Text("CANCEL") }
                            },
                        )
                    }

                    pendingHistoricalScriptNotes?.let { request ->
                        AlertDialog(
                            onDismissRequest = { pendingHistoricalScriptNotes = null },
                            title = { Text("Use earlier Script notes?") },
                            text = {
                                Text("Replace only the unsaved Creator notes in Script Studio? " +
                                    "The saved script, beats and publishing state will not change " +
                                    "unless you review and choose Save.")
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    pendingHistoricalScriptNotes = null
                                    stageHistoricalScriptNotes(request)
                                }) { Text("USE NOTES") }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingHistoricalScriptNotes = null }) {
                                    Text("CANCEL")
                                }
                            },
                        )
                    }

                    pendingHistoricalPublishDescription?.let { request ->
                        AlertDialog(
                            onDismissRequest = { pendingHistoricalPublishDescription = null },
                            title = { Text("Use earlier Publish description?") },
                            text = {
                                Text(
                                    "Replace only the unsaved description for the existing " +
                                        "${request.platform} · ${request.format} output? " +
                                        "This does not publish, restore old status, or change history. " +
                                        "You must review the text and choose Save."
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    pendingHistoricalPublishDescription = null
                                    stageHistoricalPublishDescription(request)
                                }) { Text("USE DESCRIPTION") }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingHistoricalPublishDescription = null }) {
                                    Text("CANCEL")
                                }
                            },
                        )
                    }

                    draftBlocker?.let { blocker ->
                        val busy = researchSwitchInFlight || stageSwitchSaveInFlight || publishSaveInFlight || outputSaveInFlight || learningSaveInFlight
                        val canHoldDraft = mode == Alpha6WorkspaceMode.PROJECT || mode == Alpha6WorkspaceMode.STAGE || mode == Alpha6WorkspaceMode.PUBLISH || mode == Alpha6WorkspaceMode.OUTPUT || mode == Alpha6WorkspaceMode.LEARN
                        AlertDialog(
                            onDismissRequest = { if (!busy) draftBlocker = null },
                            title = { Text("Review other unsaved work") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Your submitted draft is retained. Another workspace has a pending or unreadable draft; the project was not changed.")
                                    blocker.conflicts.forEach { conflict ->
                                        Text(conflict.owner.label + " · " + conflict.detail, color = MutedGold)
                                    }
                                    Text(if (canHoldDraft)
                                        "Keep this draft active, or explicitly move it to Earlier drafts so the other workspace can be reviewed. Earlier drafts are not automatically reapplied; review or export the retained copy."
                                        else "You can leave this submitted draft active and review the other workspace. Keeping both active may still prevent either from saving.")
                                }
                            },
                            confirmButton = {
                                TextButton(enabled = !busy, onClick = { leaveBlockedEditor(holdDraft = false) }) {
                                    Text("KEEP DRAFT & CLOSE")
                                }
                            },
                            dismissButton = {
                                Column {
                                    if (canHoldDraft) TextButton(enabled = !busy, onClick = { leaveBlockedEditor(holdDraft = true) }) {
                                        Text("MOVE TO EARLIER DRAFTS & CLOSE")
                                    }
                                    TextButton(enabled = !busy, onClick = { draftBlocker = null }) { Text("KEEP EDITING") }
                                }
                            },
                        )
                    }

                    if (stageSwitchSaveInFlight && mode == Alpha6WorkspaceMode.STAGE && !confirmEditorClose && draftBlocker == null) {
                        AlertDialog(
                            onDismissRequest = {},
                            properties = androidx.compose.ui.window.DialogProperties(
                                dismissOnBackPress = false, dismissOnClickOutside = false,
                            ),
                            title = { Text("Saving stage work") },
                            text = { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                CircularProgressIndicator()
                                Spacer(Modifier.width(14.dp))
                                Text("Keeping your submitted work safe.")
                            } },
                            confirmButton = {},
                        )
                    }

                    if (confirmEditorClose && mode != Alpha6WorkspaceMode.HUB && draftBlocker == null) {
                        val stageSwitch = mode == Alpha6WorkspaceMode.STAGE &&
                            pendingStageToolMode != null
                        val pendingStage = if (stageSwitch) pendingStageToolDraft else null
                        val unsavedStageSwitch = pendingStage?.second?.let { edited ->
                            val current = task?.workspace?.let {
                                CreatorStageWorkPolicy.find(
                                    it, edited.workflowTemplateId, edited.stageId,
                                )
                            } ?: CreatorStageWork(
                                workflowTemplateId = edited.workflowTemplateId,
                                stageId = edited.stageId,
                            )
                            edited != current
                        } == true
                        AlertDialog(
                            onDismissRequest = {
                                if (!stageSwitchSaveInFlight && !scriptSaveInFlight && !publishSaveInFlight && !outputSaveInFlight && !learningSaveInFlight) {
                                    confirmEditorClose = false
                                    pendingStageToolMode = null
                                    pendingStageToolDraft = null
                                }
                            },
                            title = {
                                Text(if (pendingStageToolMode != null)
                                    "Switch workspace tools?" else "Close this editor?")
                            },
                            text = {
                                Text(
                                    if (stageSwitch) {
                                        if (unsavedStageSwitch)
                                            "This stage contains unsaved changes. Save & Open keeps them; " +
                                                "Discard & Open loses only those unsaved changes. " +
                                                "Keep Editing returns without saving or switching."
                                        else
                                            "Your stage is saved. Open the selected tool or keep editing. " +
                                                "No workflow stage will advance."
                                    } else {
                                        "Unsaved editor changes will be discarded. " +
                                            "Your previously saved project data stays safe."
                                    }
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    if (mode == Alpha6WorkspaceMode.SCRIPT) {
                                        discardScriptEditor()
                                        return@TextButton
                                    }
                                    if (mode == Alpha6WorkspaceMode.PROJECT) {
                                        discardPlanEditor()
                                        return@TextButton
                                    }
                                    if (mode == Alpha6WorkspaceMode.STAGE) {
                                        discardStageEditor()
                                        return@TextButton
                                    }
                                    if (mode == Alpha6WorkspaceMode.PUBLISH) {
                                        discardPublishEditor()
                                        return@TextButton
                                    }
                                    if (CreatorDataGate.generation(applicationContext) != loadedGeneration) {
                                        confirmEditorClose = false
                                        pendingStageToolMode = null
                                        pendingStageToolDraft = null
                                        error = "Project data changed while this editor was open. Reload the latest workspace."
                                        return@TextButton
                                    }
                                    var stageDraftClearFailure: Throwable? = null
                                    task?.id?.let { projectId ->
                                        when (mode) {
                                            Alpha6WorkspaceMode.PROJECT -> Unit // handled by discardPlanEditor
                                            Alpha6WorkspaceMode.SCRIPT -> Unit // handled by discardScriptEditor above
                                            Alpha6WorkspaceMode.PUBLISH -> Unit // handled by discardPublishEditor
                                            Alpha6WorkspaceMode.OUTPUT -> {
                                                stageDraftClearFailure = runCatching {
                                                    val current = checkNotNull(task)
                                                    val session = outputSession
                                                    if (session != null) {
                                                        check(session.matches(current, selectedOutputCraftId, loadedGeneration) && session.tryDiscard()) {
                                                            "Output draft changed or autosave is busy. Retry before leaving."
                                                        }
                                                    }
                                                }.exceptionOrNull()
                                            }
                                            Alpha6WorkspaceMode.STAGE -> Unit // handled by discardStageEditor
                                            Alpha6WorkspaceMode.LEARN -> {
                                                stageDraftClearFailure = runCatching {
                                                    val id = selectedLearningOutputId.ifBlank {
                                                        task!!.workspace.deliverables.firstOrNull()?.id.orEmpty()
                                                    }
                                                    check(discardLearningDraft(
                                                        projectId, id, task!!.workspace.revision,
                                                    )) { "Cannot discard learning draft" }
                                                }.exceptionOrNull()
                                            }
                                            Alpha6WorkspaceMode.BLUEPRINT, Alpha6WorkspaceMode.HUB,
                                            Alpha6WorkspaceMode.BOARD, Alpha6WorkspaceMode.PREPARATION -> Unit
                                        }
                                    }
                                    if (stageDraftClearFailure != null) {
                                        confirmEditorClose = false
                                        pendingStageToolMode = null
                                        pendingStageToolDraft = null
                                        android.widget.Toast.makeText(
                                            applicationContext,
                                            "Could not discard the editor draft. Your changes are kept; try again.",
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                        return@TextButton
                                    }
                                    val nextMode = pendingStageToolMode
                                    pendingStageToolMode = null
                                    pendingStageToolDraft = null
                                    confirmEditorClose = false
                                    scriptStudio = null
                                    if (mode == Alpha6WorkspaceMode.STAGE && nextMode == Alpha6WorkspaceMode.PROJECT && selectedResearchTemplate.isNotBlank()) {
                                        returnToResearch()
                                    } else if (nextMode == Alpha6WorkspaceMode.SCRIPT) {
                                        task?.let { openScriptStudio(it) }
                                            ?: run { mode = Alpha6WorkspaceMode.HUB }
                                    } else {
                                        mode = nextMode ?: Alpha6WorkspaceMode.HUB
                                    }
                                }, enabled = !stageSwitchSaveInFlight && !learningSaveInFlight && !scriptSaveInFlight && !publishSaveInFlight && !outputSaveInFlight) {
                                    Text(
                                        if (stageSwitch && !unsavedStageSwitch) "OPEN"
                                        else if (pendingStageToolMode != null) "DISCARD & OPEN"
                                        else "DISCARD & CLOSE"
                                    )
                                }
                            },
                            dismissButton = {
                                Column {
                                    if (stageSwitch && unsavedStageSwitch && pendingStage != null) {
                                        Button(
                                            onClick = {
                                                val next = pendingStageToolMode
                                                val current = task
                                                if (next != null && current != null) {
                                                    saveStageWork(
                                                        current.id, pendingStage.first,
                                                        pendingStage.second, nextMode = next,
                                                    )
                                                }
                                            },
                                            enabled = !stageSwitchSaveInFlight,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) { Text(if (stageSwitchSaveInFlight) "SAVING…" else "SAVE & OPEN") }
                                    }
                                    TextButton(
                                        onClick = {
                                            pendingStageToolMode = null
                                            pendingStageToolDraft = null
                                            confirmEditorClose = false
                                        },
                                        enabled = !stageSwitchSaveInFlight && !scriptSaveInFlight && !publishSaveInFlight,
                                    ) { Text("KEEP EDITING") }
                                }
                            },
                        )
                    }
                }
            }
        }
        load(projectId)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_EDITOR_MODE, mode.name)
        outState.putBoolean(STATE_PLAN_BRIEF, planOpenBrief)
        outState.putBoolean(STATE_PREPARATION_TASKS, preparationTasks)
        outState.putString(STATE_PREPARATION_STAGE_TEMPLATE, preparationStageTemplate)
        outState.putString(STATE_PLAN_SECTION, planOpenSection)
        outState.putString(STATE_RESEARCH_COLLECTION, planResearchCollection)
        outState.putString(STATE_STAGE_ID, selectedStageId)
        outState.putString(STATE_OBSERVATION_ID, selectedObservationId)
        outState.putString(STATE_RESEARCH_TEMPLATE, selectedResearchTemplate)
        outState.putString(STATE_OUTPUT_ID, selectedOutputCraftId)
        outState.putString(STATE_LEARNING_OUTPUT_ID, selectedLearningOutputId)
        super.onSaveInstanceState(outState)
    }

    private fun load(projectId: String) {
        error = null
        scriptStudio = null
        planSession = null
        publishSession = null
        stageSession = null
        preparationTasks = false
        preparationStageTemplate = ""
        draftBlocker = null
        mode = Alpha6WorkspaceMode.HUB
        confirmEditorClose = false
        pendingStageToolMode = null
        pendingStageToolDraft = null
        planOpenBrief = false
        planOpenSection = ""
        stageSwitchSaveInFlight = false
        learningSaveInFlight = false
        learningSaveError = null
        outputSaveInFlight = false
        outputSession = null
        learningSession = null
        heldDraftReviews = null
        pendingHeldField = null
        planRecoveredField = null
        pendingHistoricalScriptNotes = null
        scriptRecoveredNotes = null
        pendingHistoricalPublishDescription = null
        recoveredPublishDescription = null
        if (projectId.isBlank()) {
            error = "Project id is missing."
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val (loaded, openEpoch) = CreatorDataGate.readyTransaction(applicationContext) {
                    val openedEpoch = CreatorDataGate.generation(applicationContext)
                    val project = store.load().firstOrNull { it.id == projectId }
                        ?: error("This project no longer exists.")
                    project to openedEpoch
                }
                val migrated = migrateLegacyScriptIfNeeded(loaded)
                val stabilized = stabilizeLoadedProject(migrated)
                publicationRecovery.recoverAll()
                // If a restore occurred during loading, don't open an editor
                // with data from one epoch and writes authorized in another.
                CreatorDataGate.checkGeneration(applicationContext, openEpoch)
                stabilized to openEpoch
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { (loaded, openEpoch) ->
                    if (CreatorDataGate.generation(applicationContext) != openEpoch) {
                        error = "Your project was restored while loading. Reload the latest version."
                        return@onSuccess
                    }
                    loadedGeneration = openEpoch
                    editorDrafts = CreatorEditorDraftStore(applicationContext)
                    task = loaded
                    val restore = restoreModeAfterLoad
                    restoreModeAfterLoad = null
                    // Restore the exact editor after configuration/process recreation.
                    // Otherwise honor Home's initial hint only if loaded workflow state
                    // still matches; older intents without a hint always open HUB.
                    val destination = if (restore != null) {
                        restore
                    } else if (intent.hasExtra(EXTRA_HOME_CONTINUE_STAGE_ID)) {
                        when (HomeContinueRoutingPolicy.validatedWorkspaceDestination(
                            loaded, intent.getStringExtra(EXTRA_HOME_CONTINUE_STAGE_ID)
                        )) {
                            HomeContinueDestination.STAGE_DESK -> Alpha6WorkspaceMode.STAGE
                            HomeContinueDestination.PROJECT_PLAN -> Alpha6WorkspaceMode.PROJECT
                            HomeContinueDestination.SCRIPT_STUDIO -> Alpha6WorkspaceMode.SCRIPT
                            HomeContinueDestination.PUBLISH_STUDIO -> Alpha6WorkspaceMode.PUBLISH
                            HomeContinueDestination.PROJECT_OVERVIEW,
                            HomeContinueDestination.WORKSPACE_HUB -> Alpha6WorkspaceMode.HUB
                        }
                    } else {
                        Alpha6WorkspaceMode.HUB
                    }
                    when (destination) {
                        Alpha6WorkspaceMode.OUTPUT -> mode = Alpha6WorkspaceMode.OUTPUT
                        Alpha6WorkspaceMode.STAGE -> {
                            val savedId = selectedStageId.takeIf { restore == Alpha6WorkspaceMode.STAGE }
                            if (restore == Alpha6WorkspaceMode.STAGE && restoredPreparationStageTemplate.isNotBlank()) {
                                val key = ResearchDeskPolicy.StageKey(restoredPreparationStageTemplate, savedId.orEmpty())
                                restoredPreparationStageTemplate = ""
                                openPreparationStage(key)
                            } else if (restore == Alpha6WorkspaceMode.STAGE && selectedResearchTemplate.isNotBlank()) {
                                openResearchObservation(loaded, ResearchDeskPolicy.ObservationTarget(
                                    ResearchDeskPolicy.StageKey(selectedResearchTemplate, savedId.orEmpty()), selectedObservationId))
                            } else openStage(savedId ?: CreatorWorkflowEngine.currentStage(loaded).id)
                        }
                        Alpha6WorkspaceMode.BLUEPRINT -> mode = Alpha6WorkspaceMode.BLUEPRINT
                        Alpha6WorkspaceMode.BOARD -> mode = Alpha6WorkspaceMode.BOARD
                        Alpha6WorkspaceMode.PREPARATION -> mode = Alpha6WorkspaceMode.PREPARATION
                        Alpha6WorkspaceMode.LEARN -> mode = Alpha6WorkspaceMode.LEARN
                        Alpha6WorkspaceMode.PROJECT -> {
                            if (restore == Alpha6WorkspaceMode.PROJECT) {
                                preparationTasks = restoredPreparationTasks && !AdaptiveCreativeBrief.readOnly(loaded)
                                restoredPreparationTasks = false
                                planOpenBrief = restorePlanBrief
                                planOpenSection = restorePlanSection.takeIf {
                                    it in setOf("OVERVIEW", "BRIEF", "RESEARCH", "ASSETS", "PRODUCTION", "DELIVERABLES", "LEARN")
                                }.orEmpty()
                            }
                            mode = Alpha6WorkspaceMode.PROJECT
                        }
                        Alpha6WorkspaceMode.PUBLISH -> mode = Alpha6WorkspaceMode.PUBLISH
                        Alpha6WorkspaceMode.SCRIPT -> openScriptStudio(loaded)
                        Alpha6WorkspaceMode.HUB -> mode = Alpha6WorkspaceMode.HUB
                    }
                }.onFailure { error = it.message ?: "Could not open the latest project workspace." }
            }
        }
    }

    /** One-way Alpha4/5 migration. Existing sidecar data never overwrites an embedded script. */
    private suspend fun migrateLegacyScriptIfNeeded(project: CreatorTask): CreatorTask {
        if (project.workspace.scriptStudio != null) return project
        val legacy = legacyScriptStore.load(
            projectId = project.id,
            legacyHook = project.workspace.hook,
            legacyScript = project.workspace.script,
        ).normalized(projectId = project.id)
        if (legacy.isEmpty()) return project
        val expectedGeneration = CreatorDataGate.generation(applicationContext)
        return store.updateTask(project.id, expectedGeneration = expectedGeneration) { current ->
            if (current.workspace.scriptStudio != null) current
            else current.copy(
                workspace = current.workspace.copy(
                    revision = current.workspace.revision + 1L,
                    hook = current.workspace.hook.ifBlank { legacy.selectedHook() },
                    script = current.workspace.script.ifBlank { legacy.compiledNarration() },
                    scriptStudio = legacy,
                )
            )
        } ?: error("This project no longer exists.")
    }

    /** Repair RC1-era derivative links and derive parent publication from live deliverables. */
    private suspend fun stabilizeLoadedProject(project: CreatorTask): CreatorTask {
        if (project.workspace.deliverables.isEmpty()) return project
        val expectedGeneration = CreatorDataGate.generation(applicationContext)
        return store.updateTask(project.id, expectedGeneration = expectedGeneration) { current ->
            val repairedWorkspace = current.workspace.copy(
                deliverables = CreatorContentStabilization.sanitizeDeliverableGraph(current.workspace.deliverables),
            )
            CreatorContentStabilization.syncParentPublication(current, repairedWorkspace)
        } ?: error("This project no longer exists.")
    }

    private fun openScriptStudio(project: CreatorTask) {
        error = null
        scriptStudio = null
        confirmEditorClose = false
        mode = Alpha6WorkspaceMode.SCRIPT
        scriptSession = ScriptEditorSession()
        val session = scriptSession
        if (!WritingStudioPolicy.editable(project)) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                // Preserve canonical IDs and fields as-is; normalization belongs to commit.
                val saved = project.workspace.scriptStudio
                    ?: legacyScriptStore.load(
                        projectId = project.id,
                        legacyHook = project.workspace.hook,
                        legacyScript = project.workspace.script,
                    ).normalized(projectId = project.id)
                editorDrafts.prepareScriptJournal(project.id, project.workspace.revision, saved.revision)
                saved
            }
            withContext(Dispatchers.Main) {
                if (scriptSession === session && mode == Alpha6WorkspaceMode.SCRIPT && task?.id == project.id &&
                    task?.workspace?.revision == project.workspace.revision) {
                    result.onSuccess { scriptStudio = it }
                        .onFailure { error = it.message ?: "Could not open Script Studio." }
                }
            }
        }
    }

    private fun openHeldDraftReviews(projectId: String, editor: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                CreatorDataGate.checkGeneration(applicationContext, loadedGeneration)
                editorDrafts.heldDrafts(projectId, editor)
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { heldDraftReviews = it }
                    .onFailure {
                        android.widget.Toast.makeText(
                            applicationContext,
                            "Project changed during recovery. Reopen the latest workspace.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
            }
        }
    }

    private fun stageHistoricalPlanField(request: V211HistoricalPlanFieldRequest) {
        val supported = setOf(
            "Audience", "Viewer problem", "Promise", "Angle",
            "Objective", "Success criteria", "Constraints", "Learnings",
        )
        if (request.label !in supported || mode != Alpha6WorkspaceMode.PROJECT) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                CreatorDataGate.readyTransaction(applicationContext) {
                    CreatorDataGate.checkGeneration(applicationContext, loadedGeneration)
                    val current = store.load().firstOrNull { it.id == request.projectId }
                        ?: error("Project no longer exists")
                    check(current.workspace.revision == request.workspaceRevision) {
                        "This project changed since the earlier draft was opened"
                    }
                    val match = editorDrafts.verifiedHistoricalPlanText(
                        request.projectId, request.sourceId, request.label, request.text,
                    )
                    check(match) { "Earlier draft is no longer available for safe recovery" }
                }
            }
            withContext(Dispatchers.Main) {
                result.onSuccess {
                    val current = task
                    val stillCurrent = current?.id == request.projectId &&
                        current.workspace.revision == request.workspaceRevision &&
                        mode == Alpha6WorkspaceMode.PROJECT &&
                        CreatorDataGate.generation(applicationContext) == loadedGeneration
                    if (stillCurrent) {
                        planRecoveryNonce += 1L
                        planRecoveredField = V211PlanFieldRecovery(
                            nonce = planRecoveryNonce,
                            projectId = request.projectId,
                            workspaceRevision = request.workspaceRevision,
                            label = request.label,
                            text = request.text,
                        )
                    } else {
                        android.widget.Toast.makeText(
                            applicationContext, "Workspace changed. Reopen the latest project.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure {
                    android.widget.Toast.makeText(
                        applicationContext,
                        "Earlier text was not applied. Reopen the project or review the saved copy.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    /**
     * Read-only authorization: never applies old notes to canonical storage.
     * The currently opened editor and saved revisions must match exactly.
     */
    private fun stageHistoricalScriptNotes(request: V211HistoricalScriptNotesRequest) {
        if (request.label != "Creator notes" || mode != Alpha6WorkspaceMode.SCRIPT) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                CreatorDataGate.readyTransaction(applicationContext) {
                    CreatorDataGate.checkGeneration(applicationContext, loadedGeneration)
                    val current = store.load().firstOrNull { it.id == request.projectId }
                        ?: error("Project no longer exists")
                    check(current.workspace.revision == request.workspaceRevision) {
                        "Project changed since earlier notes were opened"
                    }
                    check((current.workspace.scriptStudio?.revision ?: 0L) == request.studioRevision) {
                        "Script changed since earlier notes were opened"
                    }
                    check(editorDrafts.verifiedHistoricalScriptNotes(
                        request.projectId, request.sourceId, request.label, request.text,
                    )) { "Earlier Script notes are no longer available for safe recovery" }
                }
            }
            withContext(Dispatchers.Main) {
                result.onSuccess {
                    val current = task
                    val studio = scriptStudio
                    val stillCurrent = current?.id == request.projectId &&
                        current.workspace.revision == request.workspaceRevision &&
                        studio?.revision == request.studioRevision &&
                        mode == Alpha6WorkspaceMode.SCRIPT &&
                        CreatorDataGate.generation(applicationContext) == loadedGeneration
                    if (stillCurrent) {
                        scriptNotesRecoveryNonce += 1L
                        scriptRecoveredNotes = V211ScriptNotesRecovery(
                            nonce = scriptNotesRecoveryNonce,
                            projectId = request.projectId,
                            workspaceRevision = request.workspaceRevision,
                            studioRevision = request.studioRevision,
                            text = request.text,
                        )
                    } else {
                        android.widget.Toast.makeText(
                            applicationContext, "Script changed. Reopen the latest version.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure {
                    android.widget.Toast.makeText(
                        applicationContext,
                        "Earlier notes were not applied. Reopen the script or copy the saved text.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    /**
     * C3 P5 guards exact saved output identity + history source + restore epoch.
     * Review-only stage: saved project changes exclusively through explicit Save.
     */
    private fun stageHistoricalPublishDescription(request: V211HistoricalPublishDescriptionRequest) {
        if (mode != Alpha6WorkspaceMode.PUBLISH || publishSaveInFlight || publishSession == null) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                CreatorDataGate.readyTransaction(applicationContext) {
                    CreatorDataGate.checkGeneration(applicationContext, loadedGeneration)
                    val current = store.load().firstOrNull { it.id == request.projectId }
                        ?: error("Project no longer exists")
                    check(current.workspace.revision == request.workspaceRevision) {
                        "Project changed since historical description was selected"
                    }
                    check(V211CanStageHistoricalPublishDescription(
                        current.workspace.deliverables, request.deliverableId,
                        request.platform, request.format,
                    )) { "Output is missing, already ready, published, or changed identity" }
                    check(editorDrafts.verifiedHistoricalPublishDescription(
                        request.projectId, request.sourceId, request.deliverableId,
                        request.platform, request.format, request.text,
                    )) { "Earlier description is unavailable or its output identity is ambiguous" }
                }
            }
            withContext(Dispatchers.Main) {
                result.onSuccess {
                    val current = task
                    val stillCurrent = current?.id == request.projectId &&
                        current.workspace.revision == request.workspaceRevision &&
                        mode == Alpha6WorkspaceMode.PUBLISH && publishSession != null && !publishSaveInFlight &&
                        CreatorDataGate.generation(applicationContext) == loadedGeneration &&
                        V211CanStageHistoricalPublishDescription(
                            current.workspace.deliverables, request.deliverableId,
                            request.platform, request.format,
                        )
                    if (stillCurrent) {
                        publishDescriptionRecoveryNonce += 1L
                        recoveredPublishDescription = V211PublishDescriptionRecovery(
                            nonce = publishDescriptionRecoveryNonce,
                            projectId = request.projectId,
                            workspaceRevision = request.workspaceRevision,
                            deliverableId = request.deliverableId,
                            platform = request.platform,
                            format = request.format,
                            text = request.text,
                        )
                    } else {
                        android.widget.Toast.makeText(
                            applicationContext, "Publish output changed. Reopen the latest project.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }.onFailure {
                    android.widget.Toast.makeText(
                        applicationContext,
                        "Earlier description was not applied. Copy or export the original text.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun saveProject(
        projectId: String,
        expectedRevision: Long,
        draft: CreatorContentWorkspace,
        editorMode: Alpha6WorkspaceMode,
        nextMode: Alpha6WorkspaceMode = Alpha6WorkspaceMode.HUB,
        requireEditableBrief: Boolean = false,
        researchTarget: ResearchDeskPolicy.ObservationTarget? = null,
    ) {
        val isPlan = editorMode == Alpha6WorkspaceMode.PROJECT
        val isPublish = editorMode == Alpha6WorkspaceMode.PUBLISH
        val publishing = if (isPublish) publishSession else null
        val taskOnlySave = isPlan && preparationTasks
        val session = if (isPlan) planSession else null
        if (isPlan && (session == null || session.projectId != projectId || session.revision != expectedRevision ||
                session.journal.openedGeneration != loadedGeneration || researchSwitchInFlight)) return
        if (isPublish && (publishing == null || publishing.projectId != projectId ||
                publishing.revision != expectedRevision || publishing.journal.openedGeneration != loadedGeneration ||
                publishSaveInFlight || mode != Alpha6WorkspaceMode.PUBLISH)) return
        if (!saveGate.tryBegin()) return
        if (isPublish) publishSaveInFlight = true
        if (isPlan || researchTarget != null) researchSwitchInFlight = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
            val result = runCatching {
                val expectedGeneration = loadedGeneration
                suspend fun commitPlanOrPublish(): CreatorTask {
                CreatorDataGate.checkGeneration(applicationContext, expectedGeneration)
                if (session != null) session.journal.saveClaimedProject(projectId, expectedRevision, draft)
                if (publishing != null) publishing.journal.saveClaimedPublish(projectId, expectedRevision, draft.deliverables)
                val updated = store.updateTask(projectId, expectedGeneration = expectedGeneration) { current ->
                    check(current.workspace.revision == expectedRevision) {
                        "This workspace changed while you were editing. Reopen it to keep the newest version."
                    }
                    check(researchTarget == null || ResearchDeskPolicy.canOpenObservation(current, researchTarget)) {
                        "The selected research stage or observation is no longer available."
                    }
                    check(!(isPlan || requireEditableBrief) || !AdaptiveCreativeBrief.readOnly(current)) {
                        "This project is now read only. Reopen its saved project."
                    }
                    if (session != null) session.journal.requireClaimedProject(projectId, expectedRevision)
                    if (publishing != null) {
                        check(current.archivedAtMillis == 0L && current.status != TaskStatus.SKIPPED) {
                            "This publication record is now read only. Your draft is retained."
                        }
                        publishing.journal.requireClaimedPublish(projectId, expectedRevision)
                        // Publish only owns output records. Preserve all other canonical fields.
                        if (draft.deliverables == current.workspace.deliverables) return@updateTask current
                        check(draft.deliverables.all { it.id.isNotBlank() } &&
                            draft.deliverables.distinctBy { it.id }.size == draft.deliverables.size &&
                            current.workspace.deliverables.all { saved -> draft.deliverables.any { it.id == saved.id } }) {
                            "Publication output identity changed. Your draft is retained."
                        }
                        WorkspaceDraftConflictPolicy.requireClear(applicationContext, current, expectedGeneration,
                            WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.PUBLISH))
                        val savedById = current.workspace.deliverables.associateBy { it.id }
                        draft.deliverables.forEach { output ->
                            val earlier = savedById[output.id]?.publicationHistory.orEmpty()
                            check(output.publicationHistory.take(earlier.size) == earlier) {
                                "Existing publication history cannot be changed. Your draft is retained."
                            }
                            val appended = output.publicationHistory.drop(earlier.size)
                            check(appended.all { it.id.isNotBlank() && it.atMillis > 0L } &&
                                appended.map { it.id }.distinct().size == appended.size &&
                                appended.none { event -> earlier.any { it.id == event.id } }) {
                                "New publication history has an invalid identity. Your draft is retained."
                            }
                        }
                        val outputs = CreatorContentStabilization.sanitizeDeliverableGraph(
                            normalizeWorkspace(current.workspace.copy(deliverables = draft.deliverables),
                                expectedRevision + 1L).deliverables)
                            .map { normalized ->
                                val submitted = draft.deliverables.single { it.id == normalized.id }
                                // A publication event is an immutable historical snapshot, not an editable field.
                                normalized.copy(publicationHistory = submitted.publicationHistory)
                            }
                        check(outputs.map { it.id } == draft.deliverables.map { it.id }) {
                            "Publication output normalization would lose a record. Your draft is retained."
                        }
                        val updatedWorkspace = current.workspace.copy(
                            revision = expectedRevision + 1L, deliverables = outputs)
                        return@updateTask CreatorContentStabilization.syncParentPublication(current, updatedWorkspace)
                    }
                    if (taskOnlySave) {
                        val updated = PreparationTaskPolicy.commitTasks(current, draft)
                        if (updated != current) WorkspaceDraftConflictPolicy.requireClear(applicationContext, current, expectedGeneration,
                            WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.PLAN))
                        return@updateTask updated
                    }
                    if (isPlan && draft == current.workspace) return@updateTask current
                    if (isPlan) WorkspaceDraftConflictPolicy.requireClear(applicationContext, current, expectedGeneration,
                        WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.PLAN))
                    // Existing Plan/Publish editors are not stage-work writers. Reattach
                    // the authoritative stage records rather than accepting an old local draft.
                    // Validate checklist edits before generic normalization can drop blank/duplicate records.
                    // Publish does not own the project checklist.
                    val preparedChecklist = if (editorMode == Alpha6WorkspaceMode.PROJECT)
                        PreparationTaskPolicy.prepare(current, draft.checklist)
                    else current.workspace.checklist
                    var normalized = normalizeWorkspace(draft, expectedRevision + 1L)
                        .copy(
                            checklist = preparedChecklist,
                            assets = if (isPlan) PreparationMaterialPolicy.prepareAssets(current, draft.assets)
                                else current.workspace.assets,
                            stageWork = current.workspace.stageWork,
                            outputScripts = current.workspace.outputScripts,
                            editVersions = current.workspace.editVersions,
                            stageTransitions = current.workspace.stageTransitions,
                            // Outcome snapshots have a distinct writer; Plan and Publish
                            // drafts must never erase them while saving unrelated fields.
                            outputLearnings = current.workspace.outputLearnings,
                        )
                    // Plan owns sources. Validate changed links before commit, and keep
                    // historical invalid/blank records exactly when they were not edited.
                    normalized = normalized.copy(references = when (editorMode) {
                        Alpha6WorkspaceMode.PROJECT -> ResearchDeskPolicy.prepareSources(current, draft.references)
                        else -> current.workspace.references
                    })
                    normalized = when (editorMode) {
                        Alpha6WorkspaceMode.PROJECT -> CreatorContentStabilization.prepareProjectEditorSave(
                            current = current.workspace,
                            draft = normalized,
                        )
                        Alpha6WorkspaceMode.PUBLISH -> normalized.copy(
                            // Publish Studio owns publication state, but never the brief or script.
                            objective = current.workspace.objective,
                            successCriteria = current.workspace.successCriteria,
                            constraints = current.workspace.constraints,
                            hook = current.workspace.hook,
                            script = current.workspace.script,
                            scriptStudio = current.workspace.scriptStudio,
                            deliverables = CreatorContentStabilization.sanitizeDeliverableGraph(normalized.deliverables),
                        )
                        else -> normalized.copy(scriptStudio = current.workspace.scriptStudio)
                    }
                    CreatorContentStabilization.syncParentPublication(current, normalized)
                } ?: error("This project no longer exists.")

                // Parent publication is compatibility state for the existing reward/review engine.
                // Reconciliation is idempotent and does not complete the project.
                // These are retryable post-commit side effects. Failure must not pretend the
                // already-durable project transaction was rolled back.
                if (!taskOnlySave) runCatching { publicationRecovery.recoverAll() }.onFailure {
                    android.util.Log.w("BacklotWorkspace", "Publication reconciliation deferred", it)
                }
                runCatching {
                    when (editorMode) {
                        Alpha6WorkspaceMode.PROJECT -> checkNotNull(session).journal.clearClaimedProject(projectId, expectedRevision)
                        Alpha6WorkspaceMode.PUBLISH -> checkNotNull(publishing).journal.clearClaimedPublish(projectId, expectedRevision)
                        else -> Unit
                    }
                }.onFailure {
                    android.util.Log.w("BacklotWorkspace", "Stale editor draft cleanup deferred", it)
                }
                return updated
                }
                if (session != null) session.finish { commitPlanOrPublish() }
                else if (publishing != null) publishing.finish { commitPlanOrPublish() }
                else commitPlanOrPublish()
            }
            withContext(Dispatchers.Main) {
                researchSwitchInFlight = false
                publishSaveInFlight = false
                result.onSuccess { saved ->
                    if (isPlan) planSession = null
                    if (isPublish) publishSession = null
                    task = saved
                    confirmEditorClose = false
                    // Navigation follows successful durable persistence, never a pending editor draft.
                    if (researchTarget != null) openResearchObservation(saved, researchTarget)
                    else if (taskOnlySave) {
                        preparationTasks = false
                        preparationSection = 1
                        mode = Alpha6WorkspaceMode.PREPARATION
                    } else if (nextMode == Alpha6WorkspaceMode.SCRIPT) openScriptStudio(saved)
                    else mode = Alpha6WorkspaceMode.HUB
                }.onFailure {
                    if ((isPlan || isPublish) && it is WorkspaceDraftConflictPolicy.Blocked) {
                        confirmEditorClose = false
                        draftBlocker = it
                    } else if (isPlan || isPublish) android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not save this editor. Your draft is kept.", android.widget.Toast.LENGTH_LONG).show()
                    else error = it.message ?: "Could not save the workspace. Your previous project data was retained."
                }
            }
            } finally {
                saveGate.end()
            }
        }
    }

    private fun switchToObservation(target: ResearchDeskPolicy.ObservationTarget, revision: Long,
        draft: CreatorContentWorkspace, save: Boolean) {
        val current = task ?: return
        if (researchSwitchInFlight || mode != Alpha6WorkspaceMode.PROJECT) return
        if (CreatorDataGate.generation(applicationContext) != loadedGeneration ||
            current.workspace.revision != revision || !ResearchDeskPolicy.canOpenObservation(current, target)) {
            android.widget.Toast.makeText(applicationContext, "Research destination changed. Reopen the latest project.",
                android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (save) {
            saveProject(current.id, revision, draft, Alpha6WorkspaceMode.PROJECT, researchTarget = target)
        } else discardPlanEditor(target)
    }

    private fun discardPlanEditor(target: ResearchDeskPolicy.ObservationTarget? = null) {
        val current = task ?: return
        val session = planSession ?: return
        if (researchSwitchInFlight || !session.matches(current, loadedGeneration) || !saveGate.tryBegin()) return
        val generation = loadedGeneration
        researchSwitchInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            CreatorDataGate.checkGeneration(applicationContext, generation)
                            session.journal.clearClaimedProject(current.id, current.workspace.revision)
                        }
                    }
                }
                if (planSession === session) result.onSuccess {
                    planSession = null
                    confirmEditorClose = false
                    if (target != null) openResearchObservation(current, target)
                    else if (preparationTasks) {
                        preparationTasks = false
                        preparationSection = 1
                        mode = Alpha6WorkspaceMode.PREPARATION
                    } else mode = Alpha6WorkspaceMode.HUB
                }.onFailure {
                    confirmEditorClose = false
                    android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not discard Plan draft. Your editor remains open.",
                        android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                researchSwitchInFlight = false
                saveGate.end()
            }
        }
    }

    private fun discardPublishEditor() {
        val current = task ?: return
        val session = publishSession ?: return
        if (publishSaveInFlight || !session.matches(current, loadedGeneration) || !saveGate.tryBegin()) return
        publishSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            session.journal.clearClaimedPublish(session.projectId, session.revision)
                        }
                    }
                }
                if (publishSession === session) result.onSuccess {
                    publishSession = null
                    confirmEditorClose = false
                    mode = Alpha6WorkspaceMode.HUB
                }.onFailure {
                    confirmEditorClose = false
                    android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not discard Publish draft. Your editor remains open.",
                        android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                publishSaveInFlight = false
                saveGate.end()
            }
        }
    }

    /** Only offered after a submitted draft has already been journaled and
     * canonical save rejected for an independent draft. Never silently rebase. */
    private fun leaveBlockedEditor(holdDraft: Boolean) {
        val current = task ?: return
        if (draftBlocker == null || researchSwitchInFlight || stageSwitchSaveInFlight || publishSaveInFlight || outputSaveInFlight || learningSaveInFlight) return
        val plan = planSession.takeIf { mode == Alpha6WorkspaceMode.PROJECT }
        val stage = stageSession.takeIf { mode == Alpha6WorkspaceMode.STAGE }
        val publish = publishSession.takeIf { mode == Alpha6WorkspaceMode.PUBLISH }
        val scoped: ScopedOutputEditorSession<*>? = when (mode) {
            Alpha6WorkspaceMode.OUTPUT -> outputSession
            Alpha6WorkspaceMode.LEARN -> learningSession
            else -> null
        }
        if (plan == null && stage == null && publish == null && scoped == null) return
        if (scoped != null && !scoped.matches(current, scoped.outputId, loadedGeneration)) return
        if (publish != null && !publish.matches(current, loadedGeneration)) return
        if (plan != null && !plan.matches(current, loadedGeneration)) return
        if (stage != null && !stage.matches(current, selectedStageId, loadedGeneration)) return
        if (!saveGate.tryBegin()) return
        if (plan != null) researchSwitchInFlight = true
        else if (publish != null) publishSaveInFlight = true
        else if (scoped != null) {
            if (mode == Alpha6WorkspaceMode.OUTPUT) outputSaveInFlight = true else learningSaveInFlight = true
        } else stageSwitchSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        if (plan != null) plan.finish {
                            if (holdDraft) plan.journal.holdClaimedProject(plan.projectId, plan.revision)
                            else plan.journal.requireClaimedProject(plan.projectId, plan.revision)
                        } else if (publish != null) publish.finish {
                            if (holdDraft) publish.journal.holdClaimedPublish(publish.projectId, publish.revision)
                            else publish.journal.requireClaimedPublish(publish.projectId, publish.revision)
                        } else if (scoped != null) scoped.finish {
                            if (holdDraft) scoped.holdSubmitted() else scoped.requireSubmitted()
                        } else checkNotNull(stage).finish {
                            if (holdDraft) stage.journal.holdClaimed(stage.projectId, stage.revision, stage.templateId, stage.stageId)
                            else stage.journal.requireClaimed(stage.projectId, stage.revision, stage.templateId, stage.stageId)
                        }
                    }
                }
                result.onSuccess {
                    draftBlocker = null
                    confirmEditorClose = false
                    pendingStageToolMode = null
                    pendingStageToolDraft = null
                    planSession = null
                    stageSession = null
                    publishSession = null
                    mode = Alpha6WorkspaceMode.HUB
                }.onFailure {
                    android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not retain the exact draft. Keep this editor open.",
                        android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                researchSwitchInFlight = false
                stageSwitchSaveInFlight = false
                publishSaveInFlight = false
                outputSaveInFlight = false
                learningSaveInFlight = false
                saveGate.end()
            }
        }
    }

    private fun returnToResearch() {
        selectedObservationId = ""
        selectedResearchTemplate = ""
        planOpenBrief = false
        planOpenSection = "RESEARCH"
        planResearchCollection = "Observations"
        mode = Alpha6WorkspaceMode.PROJECT
    }

    private fun openResearchObservation(current: CreatorTask, target: ResearchDeskPolicy.ObservationTarget) {
        if (!ResearchDeskPolicy.canOpenObservation(current, target)) {
            mode = Alpha6WorkspaceMode.HUB
            android.widget.Toast.makeText(applicationContext, "The selected observation is unavailable.",
                android.widget.Toast.LENGTH_LONG).show()
            return
        }
        preparationStageTemplate = ""
        selectedStageId = target.owner.stageId
        selectedObservationId = target.evidenceId
        selectedResearchTemplate = target.owner.templateId
        mode = Alpha6WorkspaceMode.STAGE
    }

    private fun discardScriptEditor() {
        val current = task ?: return
        if (scriptSaveInFlight || !saveGate.tryBegin()) return
        val session = scriptSession
        val journal = editorDrafts
        val revision = scriptStudio?.revision ?: current.workspace.scriptStudio?.revision ?: 0L
        val generation = loadedGeneration
        scriptSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            CreatorDataGate.checkGeneration(applicationContext, generation)
                            if (WritingStudioPolicy.editable(current))
                                journal.clearScript(current.id, current.workspace.revision, revision)
                        }
                    }
                }
                if (scriptSession === session) result.onSuccess {
                    confirmEditorClose = false
                    scriptStudio = null
                    mode = Alpha6WorkspaceMode.HUB
                }.onFailure {
                    confirmEditorClose = false
                    android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not discard this script draft. Your editor remains open.",
                        android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                scriptSaveInFlight = false
                saveGate.end()
            }
        }
    }

    private fun saveScriptStudio(
        projectId: String,
        expectedStudioRevision: Long,
        expectedWorkspaceRevision: Long,
        draft: CreatorScriptStudio,
        nextMode: Alpha6WorkspaceMode = Alpha6WorkspaceMode.HUB,
        authorization: WritingStudioPolicy.EditAuthorization? = null,
    ) {
        if (scriptSaveInFlight || !saveGate.tryBegin()) return
        val session = scriptSession
        val journal = editorDrafts
        val expectedGeneration = loadedGeneration
        scriptSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            CreatorDataGate.checkGeneration(applicationContext, expectedGeneration)
                            // Keep the exact submitted draft recoverable even if validation or the write fails.
                            journal.saveScript(projectId, expectedWorkspaceRevision, expectedStudioRevision, draft)
                            val updatedProject = store.updateTask(projectId, expectedGeneration = expectedGeneration) { current ->
                                check(current.workspace.revision == expectedWorkspaceRevision) {
                                    "The project changed while Script Studio was open. Reopen it to keep the newest project state."
                                }
                                check(WritingStudioPolicy.editable(current)) { "This project's saved script is read only." }
                                check(draft.projectId == current.id && draft.revision == expectedStudioRevision) {
                                    "Script draft identity changed. Reopen the latest script."
                                }
                                val actualStudioRevision = current.workspace.scriptStudio?.revision ?: 0L
                                check(actualStudioRevision == expectedStudioRevision) {
                                    "This structured script changed while you were editing. Reopen Script Studio to keep the newest version."
                                }
                                val savedStudio = WritingStudioPolicy.prepareSave(current, draft, authorization)
                                current.copy(workspace = current.workspace.copy(
                                    revision = current.workspace.revision + 1L,
                                    hook = savedStudio.selectedHook(), script = savedStudio.compiledNarration(),
                                    scriptStudio = savedStudio,
                                ))
                            } ?: error("This project no longer exists.")
                            runCatching { journal.clearScript(projectId, expectedWorkspaceRevision, expectedStudioRevision) }
                                .onFailure { android.util.Log.w("BacklotWorkspace", "Script draft cleanup deferred", it) }
                            checkNotNull(updatedProject.workspace.scriptStudio) to updatedProject
                        }
                    }
                }
                if (scriptSession === session) result.onSuccess { (saved, updated) ->
                    scriptStudio = saved
                    task = updated
                    confirmEditorClose = false
                    mode = if (nextMode == Alpha6WorkspaceMode.PUBLISH) Alpha6WorkspaceMode.PUBLISH else Alpha6WorkspaceMode.HUB
                }.onFailure {
                    android.widget.Toast.makeText(applicationContext,
                        it.message ?: "Could not save Script Studio. Your editor remains open.",
                        android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                scriptSaveInFlight = false
                saveGate.end()
            }
        }
    }

    /**
     * CW3 Stage Desk saves only its exact project + stage identity. No unrelated
     * workspace editors, workflow progress, reminders, or publication changes.
     */
    private fun openPreparationStage(key: ResearchDeskPolicy.StageKey) {
        val current = task ?: return
        if (!PreparationDeskPolicy.canEditStage(current, key)) {
            preparationStageTemplate = ""
            preparationSection = 0
            mode = Alpha6WorkspaceMode.PREPARATION
            android.widget.Toast.makeText(applicationContext, "This preparation stage is no longer editable.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        openStage(key.stageId)
        preparationStageTemplate = key.templateId
    }

    private fun openStage(stageId: String) {
        val current = task ?: return
        val exists = CreatorWorkflowEngine.templateFor(current).stages.any { it.id == stageId }
        if (!exists) {
            android.widget.Toast.makeText(applicationContext, "The selected stage is unavailable.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        preparationStageTemplate = ""
        selectedStageId = stageId
        selectedObservationId = ""
        selectedResearchTemplate = ""
        mode = Alpha6WorkspaceMode.STAGE
    }

    private fun finishStageNavigation(nextMode: Alpha6WorkspaceMode, current: CreatorTask) {
        stageSession = null
        preparationStageTemplate = ""
        if (nextMode == Alpha6WorkspaceMode.PREPARATION) preparationSection = 0
        confirmEditorClose = false
        pendingStageToolMode = null
        pendingStageToolDraft = null
        if (nextMode == Alpha6WorkspaceMode.PROJECT && selectedResearchTemplate.isNotBlank()) returnToResearch()
        else if (nextMode == Alpha6WorkspaceMode.SCRIPT) openScriptStudio(current)
        else mode = nextMode
    }

    private fun discardStageEditor() {
        val current = task ?: return
        val next = pendingStageToolMode ?: Alpha6WorkspaceMode.HUB
        if (AdaptiveCreativeBrief.readOnly(current)) {
            finishStageNavigation(next, current)
            return
        }
        val session = stageSession ?: return
        if (stageSwitchSaveInFlight || !session.matches(current, selectedStageId, loadedGeneration) || !saveGate.tryBegin()) return
        stageSwitchSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            session.journal.clearClaimed(session.projectId, session.revision, session.templateId, session.stageId)
                        }
                    }
                }
                if (stageSession === session) result.onSuccess {
                    finishStageNavigation(next, current)
                }.onFailure {
                    confirmEditorClose = false
                    pendingStageToolMode = null
                    pendingStageToolDraft = null
                    android.widget.Toast.makeText(applicationContext, it.message ?: "Could not discard stage draft. Your editor remains open.", android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                stageSwitchSaveInFlight = false
                saveGate.end()
            }
        }
    }

    private fun saveStageWork(
        projectId: String,
        expectedWorkspaceRevision: Long,
        edited: CreatorStageWork,
        nextMode: Alpha6WorkspaceMode = Alpha6WorkspaceMode.HUB,
    ) {
        val current = task ?: return
        val session = stageSession ?: return
        if (stageSwitchSaveInFlight || projectId != session.projectId || expectedWorkspaceRevision != session.revision ||
            edited.workflowTemplateId != session.templateId || edited.stageId != session.stageId ||
            !session.matches(current, selectedStageId, loadedGeneration) || !saveGate.tryBegin()) return
        val expectedEpoch = loadedGeneration
        stageSwitchSaveInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        session.finish {
                            CreatorDataGate.checkGeneration(applicationContext, expectedEpoch)
                            session.journal.saveClaimed(projectId, expectedWorkspaceRevision, edited)
                            val saved = store.updateTask(projectId, expectedGeneration = expectedEpoch) { latest ->
                                check(latest.workspace.revision == expectedWorkspaceRevision) {
                                    "This workspace changed while you were editing the stage. Reload before saving."
                                }
                                session.journal.requireClaimed(projectId, expectedWorkspaceRevision,
                                    session.templateId, session.stageId)
                                if (nextMode == Alpha6WorkspaceMode.PREPARATION) check(
                                    PreparationDeskPolicy.canEditStage(latest, ResearchDeskPolicy.StageKey(session.templateId, session.stageId))) {
                                    "This preparation stage is no longer editable. Your draft is retained."
                                }
                                val updated = CreatorStageWorkPolicy.put(latest, edited)
                                if (updated == latest.workspace) latest
                                else {
                                    WorkspaceDraftConflictPolicy.requireClear(applicationContext, latest, expectedEpoch,
                                        WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.STAGE,
                                            session.templateId, session.stageId))
                                    latest.copy(workspace = updated.copy(revision = latest.workspace.revision + 1L))
                                }
                            } ?: error("The project no longer exists")
                            runCatching {
                                session.journal.clearClaimed(projectId, expectedWorkspaceRevision, edited.workflowTemplateId, edited.stageId)
                            }.onFailure {
                                android.util.Log.w("BacklotWorkspace", "Stage draft cleanup deferred", it)
                            }
                            saved
                        }
                    }
                }
                if (stageSession === session) result.onSuccess { saved ->
                    task = saved
                    finishStageNavigation(nextMode, saved)
                }.onFailure {
                    confirmEditorClose = false
                    pendingStageToolMode = null
                    pendingStageToolDraft = null
                    if (it is WorkspaceDraftConflictPolicy.Blocked) draftBlocker = it
                    else android.widget.Toast.makeText(applicationContext, it.message ?: "Could not save the stage. Your draft is kept.", android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                stageSwitchSaveInFlight = false
                saveGate.end()
            }
        }
    }

    private fun writeOutputCraft(
        projectId: String,
        expectedRevision: Long,
        outputId: String,
        edit: (CreatorTask) -> CreatorContentWorkspace,
    ) {
        val session = outputSession
        val current = task
        val epoch = loadedGeneration
        if (mode != Alpha6WorkspaceMode.OUTPUT || outputSaveInFlight) return
        if (session == null || current == null || projectId != session.projectId ||
            expectedRevision != session.revision || !session.matches(current, outputId, epoch)) {
            android.util.Log.w("BacklotOutputCraft", "Save rejected because the selected editor changed")
            android.widget.Toast.makeText(applicationContext,
                "The selected output changed. Reopen it before saving.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (!saveGate.tryBegin()) {
            android.util.Log.w("BacklotOutputCraft", "Save deferred because another workspace save is in progress")
            android.widget.Toast.makeText(applicationContext,
                "Another workspace save is in progress. Try again in a moment.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        outputSaveInFlight = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result = runCatching {
                    session.finish {
                        CreatorDataGate.checkGeneration(applicationContext, epoch)
                        session.flushSubmitted()
                        val saved = store.updateTask(projectId, expectedGeneration = epoch) { live ->
                            check(live.workspace.revision == expectedRevision &&
                                !AdaptiveCreativeBrief.readOnly(live) &&
                                live.workspace.deliverables.any { it.id == outputId }) {
                                "Output work changed while editing. Your draft is retained."
                            }
                            session.requireSubmitted()
                            WorkspaceDraftConflictPolicy.requireClear(applicationContext, live, epoch,
                                WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.OUTPUT, outputId = outputId))
                            live.copy(workspace = edit(live).copy(revision = expectedRevision + 1L))
                        } ?: error("This project no longer exists")
                        runCatching { session.clearSubmitted() }.onFailure {
                            android.util.Log.w("BacklotOutputCraft", "Draft cleanup deferred", it)
                        }
                        saved
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess { updated ->
                        task = updated
                        confirmEditorClose = false
                        mode = Alpha6WorkspaceMode.OUTPUT
                    }.onFailure {
                        // A category only, never project IDs, draft text or URIs.
                        android.util.Log.w("BacklotOutputCraft", "Save failed: " + it.javaClass.simpleName)
                        if (it is WorkspaceDraftConflictPolicy.Blocked) draftBlocker = it
                        else android.widget.Toast.makeText(applicationContext,
                            it.message ?: "Output work was not saved. Your draft is retained.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                saveGate.end()
                withContext(Dispatchers.Main) { outputSaveInFlight = false }
            }
        }
    }

    /** Only the active editor can discard its exact claim; saved readers do not write. */
    private fun discardLearningDraft(projectId: String, outputId: String, revision: Long): Boolean =
        runCatching {
            CreatorDataGate.checkGeneration(applicationContext, loadedGeneration)
            val current = checkNotNull(task)
            check(current.id == projectId && current.workspace.revision == revision)
            val session = learningSession
            if (session == null) true
            else session.matches(current, outputId, loadedGeneration) && session.tryDiscard()
        }.getOrDefault(false)

    /** Learning may continue after a completed project, but never alters publication. */
    private fun appendOutputLearning(
        projectId: String,
        expectedRevision: Long,
        draft: CreatorOutputLearning,
        submittedSession: ScopedOutputEditorSession<CreatorOutputLearningDraft>? = learningSession,
    ) {
        val session = submittedSession
        val current = task
        val epoch = loadedGeneration
        if (learningSaveInFlight) return
        if (session == null || current == null || mode != Alpha6WorkspaceMode.LEARN ||
            session !== learningSession || projectId != session.projectId ||
            expectedRevision != session.revision || !session.matches(current, draft.deliverableId, epoch)) {
            learningSaveError = "This reflection editor changed. Your draft remains available; reopen the latest output."
            return
        }
        if (!saveGate.tryBegin()) {
            learningSaveError = "Another save is in progress. Your reflection is retained; retry."
            return
        }
        learningSaveError = null
        learningSaveInFlight = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result = runCatching {
                    session.finish {
                        CreatorDataGate.checkGeneration(applicationContext, epoch)
                        session.flushSubmitted()
                        val saved = store.updateTask(projectId, expectedGeneration = epoch) { live ->
                            check(live.workspace.revision == expectedRevision) {
                                "Project changed before the reflection saved. Your draft is retained."
                            }
                            session.requireSubmitted()
                            WorkspaceDraftConflictPolicy.requireClear(applicationContext, live, epoch,
                                WorkspaceDraftConflictPolicy.Editor(WorkspaceDraftConflictPolicy.Owner.LEARNING, outputId = draft.deliverableId))
                            val updated = CreatorOutputLearningPolicy.append(live, draft)
                            live.copy(workspace = updated.copy(revision = expectedRevision + 1L))
                        } ?: error("This project was removed. No learning was saved.")
                        runCatching { session.clearSubmitted() }.onFailure {
                            android.util.Log.w("BacklotWorkspace", "Learning draft cleanup deferred", it)
                        }
                        saved
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess { saved ->
                        task = saved
                        confirmEditorClose = false
                        mode = Alpha6WorkspaceMode.LEARN
                        android.widget.Toast.makeText(applicationContext, "Learning recorded for this output.",
                            android.widget.Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        if (it is WorkspaceDraftConflictPolicy.Blocked) draftBlocker = it
                        else {
                            learningSaveError = it.message ?: "Learning was not saved. Review and retry."
                            android.util.Log.w("BacklotWorkspace", "Learning submission failed: " + it.javaClass.simpleName)
                        }
                    }
                }
            } finally {
                saveGate.end()
                withContext(Dispatchers.Main) { learningSaveInFlight = false }
            }
        }
    }

    private fun saveOutputScript(
        projectId: String, expectedRev: Long, draft: CreatorOutputScript,
    ) = writeOutputCraft(projectId, expectedRev, draft.deliverableId) { current ->
        CreatorOutputCraftPolicy.saveScript(current, draft, System.currentTimeMillis())
    }

    private fun addOutputCut(
        projectId: String, expectedRev: Long, outputId: String,
        label: String, link: String, notes: String,
    ) = writeOutputCraft(projectId, expectedRev, outputId) { current ->
        CreatorOutputCraftPolicy.appendEditVersion(current, outputId, label, link, notes, System.currentTimeMillis())
    }

    private fun reviewOutputCut(
        projectId: String, expectedRev: Long, versionId: String,
        target: CreatorEditReviewStatus,
    ) {
        val outputId = task?.workspace?.editVersions?.firstOrNull { it.id == versionId }
            ?.deliverableId.orEmpty()
        writeOutputCraft(projectId, expectedRev, outputId) { current ->
            CreatorOutputCraftPolicy.reviewVersion(current, versionId, target, System.currentTimeMillis())
        }
    }

    private fun normalizeWorkspace(draft: CreatorContentWorkspace, revision: Long): CreatorContentWorkspace = draft.copy(
        revision = revision,
        audience = draft.audience.trim(),
        viewerProblem = draft.viewerProblem.trim(),
        promise = draft.promise.trim(),
        angle = draft.angle.trim(),
        objective = draft.objective.trim(),
        successCriteria = draft.successCriteria.trim(),
        constraints = draft.constraints.trim(),
        hook = draft.hook.trim(),
        script = draft.script.trimEnd(),
        references = draft.references
            .map { it.copy(label = it.label.trim(), url = it.url.trim()) }
            .filter { it.url.isNotBlank() }
            .distinctBy { it.id },
        checklist = draft.checklist
            .map { it.copy(title = it.title.trim()) }
            .filter { it.title.isNotBlank() }
            .distinctBy { it.id },
        assets = draft.assets
            .map { it.copy(label = it.label.trim(), location = it.location.trim(), notes = it.notes.trim()) }
            .filter { it.location.isNotBlank() }
            .distinctBy { it.id },
        deliverables = draft.deliverables
            .map {
                it.copy(
                    platform = it.platform.trim(),
                    format = it.format.trim(),
                    title = it.title.trim(),
                    deadlineLabel = it.deadlineLabel.trim(),
                    description = it.description.trimEnd(),
                    tags = it.tags.trim(),
                    thumbnailConcept = it.thumbnailConcept.trim(),
                    parentDeliverableId = it.parentDeliverableId.trim(),
                    publishedUrl = it.publishedUrl.trim(),
                    titleVariants = it.titleVariants
                        .map { variant -> variant.copy(text = variant.text.trim()) }
                        .filter { variant -> variant.text.isNotBlank() }
                        .distinctBy { variant -> variant.id },
                    thumbnailVariants = it.thumbnailVariants
                        .map { variant -> variant.copy(text = variant.text.trim()) }
                        .filter { variant -> variant.text.isNotBlank() }
                        .distinctBy { variant -> variant.id },
                    publishGate = it.publishGate
                        .map { gate -> gate.copy(title = gate.title.trim()) }
                        .filter { gate -> gate.title.isNotBlank() }
                        .distinctBy { gate -> gate.id },
                    publicationHistory = it.publicationHistory
                        .map { event ->
                            event.copy(
                                titleSnapshot = event.titleSnapshot.trim(),
                                thumbnailSnapshot = event.thumbnailSnapshot.trim(),
                                descriptionSnapshot = event.descriptionSnapshot.trimEnd(),
                                tagsSnapshot = event.tagsSnapshot.trim(),
                                url = event.url.trim(),
                                note = event.note.trim(),
                            )
                        }
                        .filter { event -> event.atMillis > 0L }
                        .distinctBy { event -> event.id },
                )
            }
            .filter { it.platform.isNotBlank() && it.format.isNotBlank() }
            .distinctBy { it.id },
        learnings = draft.learnings.trimEnd(),
        scriptStudio = draft.scriptStudio?.normalized(),
    )
}
