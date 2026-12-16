package com.framebynavin.app.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.framebynavin.app.BuildConfig
import com.framebynavin.app.cloud.CloudSyncActivity
import com.framebynavin.app.cloud.CloudSyncManager
import com.framebynavin.app.cloud.DriveVaultLocalStore
import com.framebynavin.app.data.*
import com.framebynavin.app.reminders.ReminderActionSafety
import com.framebynavin.app.reminders.ReminderScheduler
import com.framebynavin.app.reminders.V280ReminderSnoozePolicy
import com.framebynavin.app.reminders.SmartEscalationConfigStore
import com.framebynavin.app.reminders.VoicePersonaEngine
import com.framebynavin.app.ui.theme.*
import com.framebynavin.app.widget.CreatorWidgetContract
import com.framebynavin.app.widget.CreatorWidgetLaunch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

internal enum class PTab { TODAY, IDEAS, CREATE, CALENDAR, INSIGHTS }
private enum class POverlay { NONE, WEEK, RELEASE, DAILY_BRIEF, CALENDAR, AUTOMATION, SETTINGS, PROFILE, CREATOR_SETUP, CREATOR_PROGRESS, PROGRESS_JOURNEY }

/** In-memory only: a restored Activity cannot auto-confirm an earlier stage. */
private data class CW5PendingStageApproval(
    val projectId: String,
    val stageId: String,
    val workspaceRevision: Long,
)

/**
 * CW6: only a genuinely persisted new stage receipt may unlock the next
 * journey screen. A queued write or a stale UI click is not success.
 */
private data class CW6PendingCommittedStageJourney(
    val request: CW5PendingStageApproval,
    val previousReceiptIds: Set<String>,
    val destination: V18JourneyDestination?,
)

private data class PPermissions(
    val notifications: Boolean,
    val preciseTiming: Boolean,
    val fullScreen: Boolean,
    val batteryAccess: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameByNavinV101BApp(vm: CreatorViewModel = viewModel(), externalLaunch: CreatorWidgetLaunch? = null) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val settingsStore = remember { CreatorOsSettingsStore(context.applicationContext) }
    val driveVaultLocalStore = remember { DriveVaultLocalStore(context.applicationContext) }
    // The Activity owns the preference so the REAL Settings screen can silence
    // a still-composed Home card in the very same frame after a successful save.
    val companionPrefStore = remember(context) { V221CompanionDismissalStore(context.applicationContext) }
    var companionEnabled by remember(companionPrefStore) { mutableStateOf(companionPrefStore.enabled()) }
    var driveRecoveryRevision by rememberSaveable { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(settingsStore.snapshot()) }
    var permissions by remember { mutableStateOf(pPermissions(context)) }
    var tab by rememberSaveable { mutableStateOf(PTab.TODAY) }
    var homeSlideshowRequestNonce by remember { mutableLongStateOf(0L) }
    var v402WeeklyFocusRequestNonce by remember { mutableLongStateOf(0L) }
    var v402AccountIdentityRevision by remember { mutableIntStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf(POverlay.NONE) }
    var v402ProfileFromHome by rememberSaveable { mutableStateOf(false) }
    var showControl by rememberSaveable { mutableStateOf(false) }
    var controlExpanded by rememberSaveable { mutableStateOf(false) }
    var showReminders by rememberSaveable { mutableStateOf(false) }
    var activityCenterOpen by rememberSaveable { mutableStateOf(false) }
    var creatorActivityFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    var personalActivityFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    var personalChallengeFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    // A Home Space route opens the original Personal workspace, not a new
    // Room database or a duplicate direct Activity. An explicit revision
    // refreshes Home when the owner returns from Personal edits.
    var homeSpacesRequested by rememberSaveable { mutableStateOf(false) }
    var homeSpaceFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    var homeSpacesRevision by remember { mutableIntStateOf(0) }
    // V223.2 remembers the chosen Reminders space; never translates Personal into CreatorTask.
    var personalReminderSpace by rememberSaveable { mutableStateOf(true) }
    var showQuickCapture by rememberSaveable { mutableStateOf(false) }
    var showNewIdeaEditor by rememberSaveable { mutableStateOf(false) }
    var editTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var showComposer by rememberSaveable { mutableStateOf(false) }
    // D18: retain the actual final setup composition only after a durable save.
    // Not saveable: interrupted process restarts go directly to the saved app.
    var creatorEntryDestination by remember {
        mutableStateOf<P6CreatorEntryDestination?>(null)
    }
    var creatorEntryProfile by remember { mutableStateOf<CreatorProfile?>(null) }
    val reducedEntryMotion = p5ReducedMotion()
    var quickCreateRequested by rememberSaveable { mutableStateOf(false) }
    var composerSession by rememberSaveable { mutableIntStateOf(0) }
    var composerDismissRequest by rememberSaveable { mutableIntStateOf(0) }
    var returnToComposerFromSettings by rememberSaveable { mutableStateOf(false) }
    var composerCleanupKey by remember { mutableStateOf<String?>(null) }
    val composerStateHolder = rememberSaveableStateHolder()
    val homeContinuityStateHolder = rememberSaveableStateHolder()
    val ideaContinuityStateHolder = rememberSaveableStateHolder()
    var publicationTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingWorkflowApproval by remember { mutableStateOf<CW5PendingStageApproval?>(null) }
    var pendingCommittedStageJourney by remember {
        mutableStateOf<CW6PendingCommittedStageJourney?>(null)
    }
    var focusTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var externalStudioId by rememberSaveable { mutableStateOf<String?>(null) }
    var externalStudioNonce by rememberSaveable { mutableLongStateOf(0L) }
    // D19: invitation and tour are session-only; never replay on process restoration.
    var guidedTourStepName by remember { mutableStateOf<String?>(null) }
    var studioTourInvitation by remember { mutableStateOf(false) }
    var studioTourExample by remember { mutableStateOf<CreatorGuidedTourStep?>(null) }
    val guideTargets = remember { mutableStateMapOf<CreatorGuidedTourStep, Rect>() }
    var pendingReminderConfirmation by remember { mutableStateOf<V203PendingReminderConfirmation?>(null) }
    var savedReminderConfirmation by remember { mutableStateOf<String?>(null) }

    // Return a success notification only after the optimistic task was saved durably.
    LaunchedEffect(pendingReminderConfirmation) {
        val pending = pendingReminderConfirmation ?: return@LaunchedEffect
        val result = snapshotFlow {
            vm.durableProjectSave(pending.taskId) to vm.writeError
        }.first { (receipt, error) ->
            error != null || (receipt != null && receipt.revision > pending.baselineRevision)
        }
        if (result.second == null) {
            result.first?.task?.let { committed ->
                savedReminderConfirmation = V203ReminderSetFeedback.message(
                    active = committed.reminderEnabled,
                    nextAtMillis = committed.reminderAtMillis,
                    nowMillis = System.currentTimeMillis(),
                    editedExisting = pending.editedExisting,
                )
            }
        }
        pendingReminderConfirmation = null
    }
    LaunchedEffect(savedReminderConfirmation) {
        if (savedReminderConfirmation != null) {
            delay(3_000L)
            savedReminderConfirmation = null
        }
    }

    fun finishComposerSession() {
        composerCleanupKey = "project-composer-$composerSession"
        showComposer = false
        editTaskId = null
        quickCreateRequested = false
        returnToComposerFromSettings = false
    }
    fun leaveOverlay() {
        when (overlay) {
            POverlay.CREATOR_SETUP -> overlay = POverlay.PROFILE
            POverlay.PROFILE -> overlay = if (v402ProfileFromHome) POverlay.NONE else POverlay.SETTINGS
            POverlay.SETTINGS -> {
                overlay = POverlay.NONE
                if (returnToComposerFromSettings) {
                    returnToComposerFromSettings = false
                    showComposer = true
                }
            }
            POverlay.WEEK, POverlay.AUTOMATION -> {
                overlay = if (returnToComposerFromSettings) POverlay.SETTINGS else POverlay.NONE
            }
            else -> overlay = POverlay.NONE
        }
    }
    // A disposed editor keeps its saveable fields only during the explicit Settings detour.
    LaunchedEffect(showComposer, composerCleanupKey) {
        val key = composerCleanupKey
        if (key != null && (!showComposer || key != "project-composer-$composerSession")) {
            composerStateHolder.removeState(key)
            composerCleanupKey = null
        }
    }

    // A global Back, project jump or deep link may bypass Personal's own
    // onClose callback. Clear Home-only focus when its host is gone so a later
    // ordinary Personal visit cannot unexpectedly reopen an old Space.
    LaunchedEffect(showReminders) {
        if (!showReminders && homeSpacesRequested) {
            homeSpacesRequested = false
            homeSpaceFocusId = null
            homeSpacesRevision++
        }
    }
    fun dismissStudioInvitation() {
        studioTourInvitation = false
        settingsStore.markGuidedTourComplete()
        settings = settingsStore.snapshot()
    }
    fun moveStudioTour(step: CreatorGuidedTourStep) {
        studioTourExample = null
        externalStudioId = null
        tab = when (step) {
            CreatorGuidedTourStep.TODAY, CreatorGuidedTourStep.WORKSPACE, CreatorGuidedTourStep.CONTROL -> PTab.TODAY
            CreatorGuidedTourStep.IDEAS -> PTab.IDEAS
            CreatorGuidedTourStep.PROJECT -> PTab.CREATE
            CreatorGuidedTourStep.INSIGHTS -> PTab.INSIGHTS
        }
        guidedTourStepName = step.name
    }
    fun closeStudioTour() {
        studioTourExample = null
        guidedTourStepName = null
        tab = PTab.TODAY
        externalStudioId = null
        settingsStore.markGuidedTourComplete()
        settings = settingsStore.snapshot()
    }
    LaunchedEffect(tab, overlay, showComposer, showQuickCapture, showReminders, showControl, focusTaskId, externalLaunch?.nonce) {
        if (studioTourInvitation && (tab != PTab.TODAY || overlay != POverlay.NONE || showComposer || showQuickCapture || showReminders || showControl || focusTaskId != null || externalLaunch != null)) {
            dismissStudioInvitation()
        }
        if (tab != PTab.TODAY) guideTargets.remove(CreatorGuidedTourStep.WORKSPACE)
    }
    BackHandler(enabled = studioTourInvitation || guidedTourStepName != null || focusTaskId != null || showComposer || showQuickCapture || showReminders || showControl || overlay != POverlay.NONE || tab != PTab.TODAY) {
        when {
            // Real surfaces always get first chance to close. A Back press inside Quick Capture or
            // New Project must not silently count as skipping the entire guided journey.
            focusTaskId != null -> focusTaskId = null
            showComposer -> composerDismissRequest += 1
            showQuickCapture -> showQuickCapture = false
            showReminders -> showReminders = false
            showControl -> { showControl = false; controlExpanded = false }
            overlay != POverlay.NONE -> leaveOverlay()
            studioTourInvitation -> dismissStudioInvitation()
            guidedTourStepName != null -> {
                val current = CreatorGuidedTourStep.entries.firstOrNull { it.name == guidedTourStepName }
                val previous = current?.let(V207GuidedTourPolicy::previous)
                if (previous == null) closeStudioTour() else moveStudioTour(previous)
            }
            else -> {
                externalStudioId = null
                tab = PTab.TODAY
            }
        }
    }

    publicationTaskId?.let { id ->
        vm.tasks.firstOrNull { it.id == id }?.let { task ->
            V181PublicationDialog(
                task = task,
                onDismiss = { publicationTaskId = null },
                onSave = { at, url -> vm.correctPublication(id, at, url); publicationTaskId = null },
            )
        }
    }

    vm.writeError?.let { error ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = CinemaSurfaceRaised,
            title = { Text("Your changes need attention", color = ProjectorIvory, fontWeight = FontWeight.Bold) },
            text = { Text("A change could not be saved. The latest saved data is still available. Do not keep editing until the app reloads it.\n\n$error", color = MutedText, fontSize = 14.sp, lineHeight = 20.sp) },
            confirmButton = {
                Button(onClick = vm::dismissWriteError, enabled = vm.canRecoverWrites) {
                    Text(if (vm.canRecoverWrites) "RELOAD SAVED DATA" else "FINISHING SAVES")
                }
            },
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissions = pPermissions(context)
    }

    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = pPermissions(context)
                settings = settingsStore.snapshot()
                v402AccountIdentityRevision++
                vm.reconcileReminders()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun requestPreciseTiming() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply { data = Uri.parse("package:${context.packageName}") })
        }
    }
    fun requestFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply { data = Uri.parse("package:${context.packageName}") })
        }
    }
    fun openBatterySettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            .onFailure { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:${context.packageName}") }) }
    }
    fun openComposer(id: String? = null, quick: Boolean = false) {
        composerSession += 1
        composerDismissRequest = 0
        returnToComposerFromSettings = false
        editTaskId = id
        quickCreateRequested = id == null && quick
        showComposer = true
    }
    fun openProject(id: String) {
        overlay = POverlay.NONE
        showControl = false
        showReminders = false
        tab = PTab.CREATE
        externalStudioId = id
        externalStudioNonce += 1L
    }

    // Phase 3B: only the selected WORKING project's real stage gets an editor.
    // Planned/archived/completed projects still open the existing overview,
    // where Begin Project remains an explicit action. Never call startTask here.
    fun continueProject(id: String) {
        val current = vm.tasks.firstOrNull { it.id == id }
        if (current == null) {
            openProject(id)
            return
        }
        val route = HomeContinueRoutingPolicy.destination(current)
        if (route == HomeContinueDestination.PROJECT_OVERVIEW) {
            openProject(id)
            return
        }
        val stageId = CreatorWorkflowEngine.currentStage(current).id
        runCatching {
            context.startActivity(
                Intent(context, ContentWorkspaceActivity::class.java)
                    .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, id)
                    .putExtra(ContentWorkspaceActivity.EXTRA_HOME_CONTINUE_STAGE_ID, stageId)
            )
        }.onFailure { openProject(id) }
    }
    fun routeJourney(destination: V18JourneyDestination?) {
        when (destination) {
            V18JourneyDestination.IDEAS -> tab = PTab.IDEAS
            V18JourneyDestination.CREATE -> tab = PTab.CREATE
            V18JourneyDestination.INSIGHTS -> tab = PTab.INSIGHTS
            null -> Unit
        }
        if (destination != V18JourneyDestination.CREATE) externalStudioId = null
        if (destination != null) overlay = POverlay.NONE
    }
    fun advanceWorkflowWithJourney(id: String) {
        // Do not queue a second approval while the previous one has no
        // durable result; the receipt identity must remain unambiguous.
        if (pendingCommittedStageJourney != null) return
        val current = vm.tasks.firstOrNull { it.id == id } ?: return
        // CW5 makes every stage advance a deliberate, creator-confirmed action.
        // Capture exact stage and revision; reject stale approvals after a restore
        // or another editor save instead of moving an unintended next stage.
        pendingWorkflowApproval = CW5PendingStageApproval(
            projectId = current.id,
            stageId = CreatorWorkflowEngine.currentStage(current).id,
            workspaceRevision = current.workspace.revision,
        )
    }

    LaunchedEffect(pendingCommittedStageJourney, vm) {
        val pending = pendingCommittedStageJourney ?: return@LaunchedEffect
        // vm.tasks is refreshed only from canonical TaskStore records after
        // the transaction. Inspect the receipt, not an optimistic button tap.
        val result = snapshotFlow {
            val committed = vm.tasks.firstOrNull { it.id == pending.request.projectId }
            val recorded = committed?.workspace?.stageTransitions?.any { receipt ->
                receipt.id !in pending.previousReceiptIds &&
                    receipt.stageId == pending.request.stageId &&
                    receipt.workspaceRevisionBefore == pending.request.workspaceRevision
            } == true
            recorded to vm.writeError
        }.first { (recorded, error) -> recorded || error != null }
        if (result.first) routeJourney(pending.destination)
        pendingCommittedStageJourney = null
    }

    pendingWorkflowApproval?.let { request ->
        var warningAcknowledged by remember(
            request.projectId, request.stageId, request.workspaceRevision,
        ) { mutableStateOf(false) }
        val current = vm.tasks.firstOrNull { it.id == request.projectId }
        val isCurrent = current != null &&
            CreatorWorkflowEngine.currentStage(current).id == request.stageId &&
            current.workspace.revision == request.workspaceRevision
        val assessment = current?.let(CreatorWorkflowTransitionPolicy::assess)
        val publishMissing = assessment?.blockers?.any {
            it.code == "live_publication_missing"
        } == true

        AlertDialog(
            onDismissRequest = { pendingWorkflowApproval = null },
            containerColor = CinemaSurfaceRaised,
            title = {
                Text(
                    when {
                        !isCurrent -> "Stage changed"
                        assessment?.willFinishProject == true -> "Approve and finish this project?"
                        else -> "Approve ${assessment?.stageLabel.orEmpty()} stage?"
                    },
                    color = ProjectorIvory, fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    if (!isCurrent) {
                        Text("Your project changed while this approval was open. Close this dialog and review the latest stage.",
                            color = MutedText, fontSize = 13.sp)
                    } else {
                        val stageNumber = current?.let {
                            CreatorWorkflowEngine.stageIndex(it) + 1
                        } ?: 0
                        val stageCount = current?.let {
                            CreatorWorkflowEngine.templateFor(it).stages.size
                        } ?: 0
                        Text(
                            "STAGE $stageNumber / $stageCount · ${assessment?.stageLabel.orEmpty()}",
                            color = MutedGold, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("ux05-approval-stage-identity"),
                        )
                        Text(
                            if (assessment?.willFinishProject == true)
                                "This confirms the final workflow stage. It does not publish an output."
                            else "Approval records only this workflow step; saved notes, scripts, cut decisions and publication remain separate.",
                            color = MutedText, fontSize = 13.sp, lineHeight = 19.sp,
                        )
                        assessment?.blockers?.forEach { notice ->
                            Text("Needs action: ${notice.message}",
                                color = RecRed, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        assessment?.warnings?.forEach { notice ->
                            Text("Review before proceeding: ${notice.message}",
                                color = MutedGold, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                        if (assessment?.allowed == true && assessment.warnings.isEmpty()) {
                            Text("This project stage is ready for your confirmation.",
                                color = ProjectorIvory, fontSize = 13.sp)
                        }
                        if (assessment?.warnings?.isNotEmpty() == true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("ux05-acknowledge-stage-warnings"),
                            ) {
                                Checkbox(
                                    checked = warningAcknowledged,
                                    onCheckedChange = { warningAcknowledged = it },
                                )
                                Text(
                                    "I reviewed these warnings and choose to advance this stage. " +
                                        "The warnings will be recorded in its approval receipt.",
                                    color = ProjectorIvory, fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when {
                    !isCurrent -> Button(onClick = { pendingWorkflowApproval = null }) {
                        Text("REVIEW LATEST")
                    }
                    publishMissing && current != null -> Button(onClick = {
                        pendingWorkflowApproval = null
                        if (CreatorPublicationEngine.usesDeliverablePublication(current)) {
                            context.startActivity(
                                Intent(context, ContentWorkspaceActivity::class.java)
                                    .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, current.id)
                                    .putExtra(
                                        ContentWorkspaceActivity.EXTRA_HOME_CONTINUE_STAGE_ID,
                                        request.stageId,
                                    )
                            )
                        } else {
                            publicationTaskId = current.id
                        }
                    }) {
                        Text("RECORD PUBLICATION")
                    }
                    current != null -> Button(
                        enabled = assessment?.allowed == true && vm.writeError == null &&
                            (assessment.warnings.isEmpty() || warningAcknowledged),
                        onClick = {
                            val destination = V18CreatorJourney.afterWorkflowAdvance(current)
                            pendingCommittedStageJourney = CW6PendingCommittedStageJourney(
                                request = request,
                                previousReceiptIds = current.workspace.stageTransitions
                                    .mapTo(mutableSetOf()) { it.id },
                                destination = destination,
                            )
                            vm.advanceWorkflow(
                                current.id,
                                expectedStageId = request.stageId,
                                expectedWorkspaceRevision = request.workspaceRevision,
                            )
                            pendingWorkflowApproval = null
                        },
                    ) {
                        Text(if (assessment?.willFinishProject == true)
                            "APPROVE & FINISH" else "APPROVE STEP")
                    }
                    else -> TextButton(onClick = { pendingWorkflowApproval = null }) {
                        Text("CLOSE")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWorkflowApproval = null }) { Text("CANCEL") }
            },
        )
    }

    LaunchedEffect(controlExpanded) {
        if (controlExpanded) {
            delay(180L)
            showControl = true
            controlExpanded = false
        }
    }

    LaunchedEffect(vm) {
        snapshotFlow { vm.tasks.toList() }.collectLatest { currentTasks ->
            if (CreatorCalendarSync.isEnabled(context)) {
                // Observe actual list edits, not its stable Compose list identity.
                // Calendar provider errors must not crash the creator workspace.
                withContext(Dispatchers.IO) {
                    runCatching { CreatorCalendarSync.syncIfEnabled(context.applicationContext, currentTasks) }
                }
            }
        }
    }

    LaunchedEffect(externalLaunch?.nonce) {
        val launch = externalLaunch ?: return@LaunchedEffect
        // Deep links and widgets must stay instant. A normal launch can resume the tour later.
        creatorEntryDestination = null
        creatorEntryProfile = null
        studioTourInvitation = false
        studioTourExample = null
        guidedTourStepName = null
        showControl = false
        showReminders = false
        when (launch.action) {
            CreatorWidgetContract.ACTION_OPEN_TODAY -> { overlay = POverlay.NONE; tab = PTab.TODAY }
            CreatorWidgetContract.ACTION_OPEN_STUDIO -> {
                overlay = POverlay.NONE
                tab = PTab.CREATE
                externalStudioId = launch.taskId.ifBlank { null }
                externalStudioNonce = launch.nonce
            }
            CreatorWidgetContract.ACTION_NEW_PROJECT -> { overlay = POverlay.NONE; openComposer() }
            CreatorWidgetContract.ACTION_RELEASE_DAY -> overlay = POverlay.RELEASE
            CreatorWidgetContract.ACTION_DAILY_BRIEF -> overlay = POverlay.DAILY_BRIEF
            CreatorWidgetContract.ACTION_CONTENT_CALENDAR -> overlay = POverlay.CALENDAR
            CreatorWidgetContract.ACTION_IDEA_VAULT -> { overlay = POverlay.NONE; tab = PTab.IDEAS }
            CreatorWidgetContract.ACTION_OPEN_INSIGHTS -> { overlay = POverlay.NONE; tab = PTab.INSIGHTS }
            CreatorWidgetContract.ACTION_AUTOMATION_CENTER -> overlay = POverlay.AUTOMATION
            CreatorWidgetContract.ACTION_OPEN_REMINDERS -> { overlay = POverlay.NONE; showReminders = true }
            com.framebynavin.app.personal.PersonalDeliveryContract.ACTION_OPEN_PERSONAL -> {
                overlay = POverlay.NONE
                personalReminderSpace = true
                personalActivityFocusId = null
                personalChallengeFocusId = launch.taskId
                    .takeIf { it.startsWith("challenge:") }
                    ?.removePrefix("challenge:")
                showReminders = true
            }
        }
    }

    // D19: only a committed first setup can offer the optional invitation.
    // Returning users and Settings replay do not trigger an automatic tour.

    val guidedTourStep = guidedTourStepName?.let { saved ->
        CreatorGuidedTourStep.entries.firstOrNull { it.name == saved }
    }
    val v137GuideLayer = rememberV137GuideLayer()
    val focusTaskState = remember { derivedStateOf { vm.tasks.firstOrNull { it.id == focusTaskId } } }
    val focusTask = focusTaskState.value
    val bottomNavDensity = androidx.compose.ui.platform.LocalDensity.current.density
    var bottomNavClearanceDp by remember { mutableFloatStateOf(V197BottomNavigationClearance.MINIMUM_DP) }
    val displayQuickActions = overlay == POverlay.NONE && settings.onboardingComplete && !showControl
    val appNavigation: @Composable (Modifier) -> Unit = { modifier ->
        PBottomNav(
            selected = tab,
            onSelect = { destination ->
                externalStudioId = null
                tab = destination
            },
            onCapture = { openComposer() },
            onGuideTarget = { destination, bounds ->
                val key = when (destination) {
                    PTab.TODAY -> CreatorGuidedTourStep.TODAY
                    PTab.IDEAS -> CreatorGuidedTourStep.IDEAS
                    PTab.CREATE -> CreatorGuidedTourStep.PROJECT
                    PTab.INSIGHTS -> CreatorGuidedTourStep.INSIGHTS
                    PTab.CALENDAR -> null
                }
                if (key != null && guideTargets[key] != bounds) guideTargets[key] = bounds
            },
            modifier = modifier,
        )
    }
    val quickActions: @Composable (Modifier) -> Unit = { modifier ->
        Surface(
            onClick = { if (!controlExpanded) controlExpanded = true },
            modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("p4-quick-actions")
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    if (guideTargets[CreatorGuidedTourStep.CONTROL] != bounds) guideTargets[CreatorGuidedTourStep.CONTROL] = bounds
                },
            shape = RoundedCornerShape(18.dp),
            color = RecRed,
            shadowElevation = 10.dp,
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.GridView, "Quick Actions", tint = ProjectorIvory, modifier = Modifier.size(19.dp))
                AnimatedVisibility(visible = controlExpanded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(7.dp))
                        Text("QUICK ACTIONS", color = ProjectorIvory, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(CinemaBlack).v137GuideCaptureAndBlur(v137GuideLayer, guidedTourStep != null)) {
        V129ThemeBackdrop(Modifier.matchParentSize())
        if (focusTask != null) {
            CreatorFocusSessionScreen(
                task = focusTask,
                onClose = { focusTaskId = null },
            )
        } else {
            when (tab) {
                PTab.TODAY -> Column(
                    Modifier.fillMaxSize().windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    ),
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("p4-home-viewport")) {
                        homeContinuityStateHolder.SaveableStateProvider("creator-home-continuity") {
                            PTodayScreen(
                                creatorProfile = settings.creatorProfile,
                                tasks = vm.tasks,
                                projectsLoaded = vm.tasksLoaded,
                                ideas = vm.ideas,
                                onAdd = { openComposer() },
                                onStart = vm::startTask,
                                onAdvance = ::advanceWorkflowWithJourney,
                                onViewAllReminders = { showReminders = true },
                                revealReminderGuideTarget = guidedTourStep == CreatorGuidedTourStep.WORKSPACE && !showReminders,
                                onReminderGuideTarget = { bounds ->
                                    if (bounds.width > 4f && bounds.height > 4f) {
                                        if (guideTargets[CreatorGuidedTourStep.WORKSPACE] != bounds) guideTargets[CreatorGuidedTourStep.WORKSPACE] = bounds
                                    } else guideTargets.remove(CreatorGuidedTourStep.WORKSPACE)
                                },
                                onOpenPersonalSpace = { requestedSpaceId ->
                                    // Routing to a Personal Space never changes Creator
                                    // tasks, acknowledgement tokens or active alerts.
                                    personalReminderSpace = true
                                    activityCenterOpen = false
                                    personalActivityFocusId = null
                                    personalChallengeFocusId = null
                                    creatorActivityFocusId = null
                                    homeSpacesRequested = true
                                    homeSpaceFocusId = requestedSpaceId
                                    showReminders = true
                                },
                                homeSpacesRevision = homeSpacesRevision,
                                homeGreetingName = remember(settings.creatorProfile, overlay, v402AccountIdentityRevision) {
                                    val cloud = CloudSyncManager(context.applicationContext)
                                    val accountName = cloud.cachedCreatorProfile()?.username.orEmpty().trim()
                                    when {
                                        accountName.isNotBlank() -> accountName
                                        cloud.localState().session != null -> "Creator"
                                        else -> settings.creatorProfile.safeDisplayName
                                    }
                                },
                                weeklyFocusRequestNonce = v402WeeklyFocusRequestNonce,
                                onFocus = { focusTaskId = it },
                                onOpenIdeaVault = { tab = PTab.IDEAS },
                                onCaptureIdea = { showQuickCapture = true },
                                onOpenCompletedProjects = { tab = PTab.CREATE },
                                onOpenInsights = { tab = PTab.INSIGHTS },
                                onOpenProgressJourney = { overlay = POverlay.PROGRESS_JOURNEY },
                                onOpenProject = ::openProject,
                                onContinueWork = ::continueProject,
                                bottomNavigationClearance = 12.dp,
                                homeSlideshowRequestNonce = homeSlideshowRequestNonce,
                                onHomeSlideshowRequestHandled = { homeSlideshowRequestNonce = 0L },
                                homeHeaderOverflowMenu = true,
                                companionAvatar = {
                                    V2214HomeCompanion(
                                        tasks = vm.tasks,
                                        ideas = vm.ideas,
                                        onOpenReminders = { showReminders = true },
                                        onOpenActivity = {
                                            personalReminderSpace = false
                                            activityCenterOpen = true
                                            showReminders = true
                                        },
                                        onOpenPersonal = {
                                            personalReminderSpace = true
                                            activityCenterOpen = false
                                            showReminders = true
                                        },
                                        onOpenGallery = {
                                            // Existing Home slideshow editor owns photo intake,
                                            // persistence, selection and removal. No new Gallery store.
                                            homeSlideshowRequestNonce += 1L
                                        },
                                        onOpenProject = ::openProject,
                                        onOpenIdeas = { overlay = POverlay.NONE; tab = PTab.IDEAS },
                                        onOpenProfile = {
                                            v402ProfileFromHome = true
                                            overlay = POverlay.PROFILE
                                        },
                                        onOpenSettings = { overlay = POverlay.SETTINGS },
                                        onOpenSpaces = {
                                            personalReminderSpace = true
                                            activityCenterOpen = false
                                            homeSpacesRequested = true
                                            homeSpaceFocusId = null
                                            showReminders = true
                                        },
                                        onOpenWeeklyFocus = { v402WeeklyFocusRequestNonce += 1L },
                                        onOpenCreatorReminders = {
                                            personalReminderSpace = false
                                            activityCenterOpen = false
                                            showReminders = true
                                        },
                                        onOpenPersonalReminders = {
                                            personalReminderSpace = true
                                            activityCenterOpen = false
                                            showReminders = true
                                        },
                                        enabled = companionEnabled,
                                    )
                                },
                            )
                        }
                    }
                    // Reserve a real sibling band: no Home card can draw or
                    // receive a tap behind either Quick Actions or navigation.
                    Column(
                        Modifier.fillMaxWidth().background(CinemaBlack).navigationBarsPadding()
                            .testTag("p4-home-controls"),
                    ) {
                        if (displayQuickActions) {
                            quickActions(Modifier.align(Alignment.End).padding(end = 24.dp, top = 4.dp))
                        }
                        appNavigation(Modifier.align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                PTab.IDEAS -> ideaContinuityStateHolder.SaveableStateProvider("creator-ideas-continuity") {
                    V09IdeaVaultScreen(
                    ideas = vm.ideas,
                    deletedIdeas = vm.deletedIdeas,
                    onClose = null,
                    onSave = vm::saveIdea,
                    // Draw New Idea in the app root AFTER floating bottom nav,
                    // rather than within the Ideas tab below the navigation.
                    onCreateIdeaRequested = { showNewIdeaEditor = true },
                    onDelete = vm::deleteIdea,
                    onRestore = vm::restoreIdea,
                    onArchive = vm::archiveIdea,
                    onConvert = { _, _, _, _ -> null },
                    onOpenLinkedProject = { projectId ->
                        if (vm.tasks.none { it.id == projectId }) {
                            Toast.makeText(
                                context,
                                "The linked project is unavailable. Your idea was kept.",
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(context, ContentWorkspaceActivity::class.java)
                                        .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, projectId)
                                )
                            }.onFailure { openProject(projectId) }
                        }
                    },
                    onConvertDurably = { request ->
                        val projectId = vm.convertIdeaToProject(request)
                        if (projectId != null) {
                            runCatching {
                                context.startActivity(Intent(context, ContentWorkspaceActivity::class.java)
                                    .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, projectId))
                            }.onFailure { openProject(projectId) }
                        }
                        projectId
                    },
                    externalIdeaId = externalLaunch?.ideaId.orEmpty(),
                    externalIdeaMode = externalLaunch?.ideaMode.orEmpty(),
                    externalLaunchNonce = externalLaunch?.nonce ?: 0L,
                    bottomNavigationClearance = bottomNavClearanceDp.dp,
                    draftRefreshKey = showNewIdeaEditor || showQuickCapture,
                    onResumeCaptureDraft = { showNewIdeaEditor = true },
                    enableNotebookReader = true,
                    onSaveExistingDurably = vm::saveExistingIdeaDurably,
                    )
                }
                PTab.CREATE -> V131StudioScreen(
                    onQuickCreate = { openComposer(quick = true) },
                    onStart = vm::startTask,
                    tasks = vm.tasks,
                    postPublishCheckpoints = vm.postPublishCheckpoints,
                    onAdd = { openComposer() },
                    onAdvance = ::advanceWorkflowWithJourney,
                    onBack = vm::moveWorkflowBack,
                    onFocus = { focusTaskId = it },
                    onArchive = vm::archiveTask,
                    onArchiveSelected = vm::archiveTasks,
                    onUnarchive = vm::unarchiveTask,
                    onDelete = vm::deleteTask,
                    onDeleteSelected = vm::deleteTasks,
                    onEdit = ::openComposer,
                    onEditPublication = { publicationTaskId = it },
                    onCompletePostPublish = vm::completePostPublishCheckpoint,
                    onSkipPostPublish = vm::skipPostPublishCheckpoint,
                    externalExpandId = externalStudioId,
                    externalExpandNonce = externalStudioNonce,
                )
                PTab.CALENDAR -> V15ContentCalendarScreen(
                    tasks = vm.tasks,
                    weeklySlots = vm.weeklySlots,
                    projectsLoaded = vm.tasksLoaded,
                    onClose = null,
                    onOpenProject = ::openProject,
                    onOpenWeeklyPlan = { overlay = POverlay.WEEK },
                    bottomNavigationClearance = bottomNavClearanceDp.dp,
                )
                PTab.INSIGHTS -> V11InsightsScreen(
                    creatorProfile = settings.creatorProfile,
                    tasks = vm.tasks,
                    ideas = vm.ideas,
                    onAdd = { openComposer() },
                    onOpenProgressJourney = { overlay = POverlay.PROGRESS_JOURNEY },
                    bottomNavigationClearance = bottomNavClearanceDp.dp,
                )
            }

            if (tab != PTab.TODAY) {
                appNavigation(
                    Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .onGloballyPositioned { coordinates ->
                            val neededDp = V197BottomNavigationClearance.calculate(
                                rootHeightPx = coordinates.findRootCoordinates().size.height,
                                navigationTopPx = coordinates.positionInRoot().y,
                                density = bottomNavDensity,
                            )
                            if (bottomNavClearanceDp != neededDp) bottomNavClearanceDp = neededDp
                        },
                )
                if (displayQuickActions) {
                    quickActions(Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                        .padding(end = 24.dp, bottom = 98.dp))
                }
            }
        }

        when (overlay) {
            POverlay.NONE -> Unit
            POverlay.WEEK -> PWeekScreen(
                autoPlanEnabled = vm.weeklyAutoPlanEnabled,
                slots = vm.weeklySlots,
                tasks = vm.tasks,
                onAutoPlanChange = vm::setWeeklyAutoPlanEnabled,
                onClose = ::leaveOverlay,
                onToggle = vm::setWeeklySlotEnabled,
                onSave = vm::saveWeeklySlot,
                onDelete = vm::deleteWeeklySlot,
                onRefresh = vm::refreshWeeklySchedule,
                onReset = vm::resetWeeklySchedule,
            )
            POverlay.RELEASE -> V09ReleaseDayScreen(
                onClose = { overlay = POverlay.NONE },
                onLaunch = vm::createReleaseBurst,
            )
            POverlay.DAILY_BRIEF -> V15DailyBriefScreen(
                tasks = vm.tasks,
                weeklySlots = vm.weeklySlots,
                // Prevent an uninitialized project store from looking like
                // a successful empty Daily Brief on the first app launch.
                projectsLoaded = vm.tasksLoaded,
                onClose = { overlay = POverlay.NONE },
                onOpenProject = ::openProject,
                onOpenWeeklyPlan = { overlay = POverlay.WEEK },
                onOpenCalendar = { overlay = POverlay.CALENDAR },
            )
            POverlay.CALENDAR -> V15ContentCalendarScreen(
                tasks = vm.tasks,
                weeklySlots = vm.weeklySlots,
                projectsLoaded = vm.tasksLoaded,
                onClose = { overlay = POverlay.NONE },
                onOpenProject = ::openProject,
                onOpenWeeklyPlan = { overlay = POverlay.WEEK },
                bottomNavigationClearance = 36.dp,
            )
            POverlay.AUTOMATION -> V17AutomationCenterScreen(
                tasks = vm.tasks,
                postPublishCheckpoints = vm.postPublishCheckpoints,
                weeklySlots = vm.weeklySlots,
                weeklyAutoPlanEnabled = vm.weeklyAutoPlanEnabled,
                contextNudgesEnabled = settings.contextNudgesEnabled,
                onClose = ::leaveOverlay,
                onWeeklyAutoPlanChange = vm::setWeeklyAutoPlanEnabled,
            )
            POverlay.PROFILE -> V23ProfileAccountScreen(
                creatorProfile = settings.creatorProfile,
                onClose = {
                    overlay = if (v402ProfileFromHome) POverlay.NONE else POverlay.SETTINGS
                },
                onEditCreatorSetup = {
                    // Only a deliberate Profile action opens a REVIEW copy of
                    // the original five-page setup. First-run flags are untouched.
                    if (settings.onboardingComplete && settings.creatorProfile.isComplete) {
                        overlay = POverlay.CREATOR_SETUP
                    }
                },
                onOpenYouTube = { overlay = POverlay.NONE; tab = PTab.INSIGHTS },
                onSaveCreatorProfile = { revised ->
                    val saved = settingsStore.saveCreatorProfileEdits(revised)
                    if (saved) settings = settingsStore.snapshot()
                    saved
                },
            )
            POverlay.CREATOR_SETUP -> V18CreatorOnboarding(
                profile = settings.creatorProfile,
                notificationsReady = permissions.notifications,
                preciseTimingReady = permissions.preciseTiming,
                fullScreenReady = permissions.fullScreen,
                batteryReady = permissions.batteryAccess,
                onNotifications = ::requestNotifications,
                onPreciseTiming = ::requestPreciseTiming,
                onFullScreen = ::requestFullScreen,
                onBattery = ::openBatterySettings,
                onClose = { overlay = POverlay.PROFILE },
                onFinish = { revised ->
                    // This is NOT first-run onboarding. Save only updated
                    // Creator profile fields. No account/setup flags, welcome
                    // transition, project/reminder migration or cloud action.
                    val saved = settingsStore.saveCreatorProfileEdits(revised)
                    if (saved) {
                        settings = settingsStore.snapshot()
                        overlay = POverlay.PROFILE
                    }
                    saved
                },
            )
            POverlay.PROGRESS_JOURNEY -> V282ProgressJourneyScreen(
                tasks = vm.tasks.toList(),
                ideas = vm.ideas.toList(),
                onClose = { overlay = POverlay.NONE },
                onOpenProject = ::openProject,
                onOpenIdeas = { overlay = POverlay.NONE; tab = PTab.IDEAS },
            )
            POverlay.CREATOR_PROGRESS -> V23CreatorProgressScreen(
                snapshot = CreatorRewardsV22Engine.snapshot(vm.rewardLedger),
                onClose = { overlay = POverlay.NONE },
                onOpenIdeas = { overlay = POverlay.NONE; tab = PTab.IDEAS },
                onOpenProjects = { overlay = POverlay.NONE; tab = PTab.CREATE },
            )
            POverlay.SETTINGS -> V144SettingsHub(
                settings = settings,
                tasks = vm.tasks,
                weeklySlots = vm.weeklySlots,
                weeklyAutoPlanEnabled = vm.weeklyAutoPlanEnabled,
                notificationsReady = permissions.notifications,
      preciseTimingReady = permissions.preciseTiming,
      fullScreenReady = permissions.fullScreen,
      batteryReady = permissions.batteryAccess,
                onClose = ::leaveOverlay,
                onProfile = {
                    v402ProfileFromHome = false
                    overlay = POverlay.PROFILE
                },
                onVoice = { settingsStore.setDefaultVoicePersona(it); settings = settingsStore.snapshot() },
                onAlarmTimeout = { settingsStore.setDefaultAlarmTimeoutSeconds(it); settings = settingsStore.snapshot() },
                onSnooze = { settingsStore.setSnoozeMinutes(it); settings = settingsStore.snapshot() },
                onUnansweredFollowUps = { enabled ->
                    settingsStore.setUnansweredFollowUpsEnabled(enabled)
                    settings = settingsStore.snapshot()
                    if (!enabled) com.framebynavin.app.reminders.V179ReminderFollowUps.cancelAll(context)
                },
                onWeeklyAutoPlan = vm::setWeeklyAutoPlanEnabled,
                onContextNudges = {
                    settingsStore.setContextNudgesEnabled(it)
                    settings = settingsStore.snapshot()
                },
                onQuietHoursEnabled = {
                    settingsStore.setQuietHoursEnabled(it)
                    settings = settingsStore.snapshot()
                },
                onQuietHoursWindow = { from, until ->
                    settingsStore.setQuietHoursWindow(from, until)
                    settings = settingsStore.snapshot()
                },
                onNotifications = ::requestNotifications,
                onPreciseTiming = ::requestPreciseTiming,
                onFullScreen = ::requestFullScreen,
                onBattery = ::openBatterySettings,
                onReplayTour = {
                    studioTourInvitation = false
                    studioTourExample = null
                    overlay = POverlay.NONE
                    showControl = false
                    showQuickCapture = false
                    showReminders = false
                    if (showComposer || returnToComposerFromSettings) finishComposerSession()
                    focusTaskId = null
                    externalStudioId = null
                    tab = PTab.TODAY
                    guidedTourStepName = CreatorGuidedTourStep.TODAY.name
                },
                onCloudSync = { context.startActivity(Intent(context, CloudSyncActivity::class.java)) },
                onYouTube = { overlay = POverlay.NONE; tab = PTab.INSIGHTS },
                onOpenWeeklyPlan = { overlay = POverlay.WEEK },
                onOpenAutomation = { overlay = POverlay.AUTOMATION },
                companionEnabled = companionEnabled,
                onCompanionEnabledChange = { requested ->
                    if (companionPrefStore.setEnabled(requested)) companionEnabled = requested
                },
                onOpenHomeSlideshow = {
                    // Reuse the existing editor so Settings and Home share
                    // one persisted photo collection and source of truth.
                    overlay = POverlay.NONE
                    tab = PTab.TODAY
                    homeSlideshowRequestNonce += 1L
                },
            )
        }

        savedReminderConfirmation?.let { message ->
            V203ReminderSavedChip(
                message = message,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp, start = 18.dp, end = 18.dp),
            )
        }
        // Only the live newly-credited feedback queue may cause celebratory
        // effects. Imported and historical reward-ledger entries are never
        // passed to the celebration renderer or used to mint extra XP.
        val ux08cFeedback = vm.rewardFeedback
        val ux08cFreshReward = ux08cFeedback?.takeIf {
            UX08CCelebrationPolicy.verifiedFeedback(it, System.currentTimeMillis())
        }
        V127StageCompletionPulse(
            eventKey = V2284StageCelebrationPolicy.confirmedStageKey(ux08cFreshReward),
            modifier = Modifier.align(Alignment.Center),
        )
        UX08CCompanionCelebration(
            creditedFeedback = ux08cFeedback,
            // Never compete with owner-confirmed reminder responses, the
            // Quick Actions sheet, or the guided first-run navigation.
            suppress = showReminders || showControl || guidedTourStepName != null,
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 123.dp, start = 18.dp, end = 18.dp),
        )

        ux08cFeedback?.let { reward ->
            LaunchedEffect(reward.eventKey) {
                // The original single queue serializes short feedback.
                // Keep its slot open until the ~3-second companion has
                // completed its fade, without adding another event owner.
                delay(UX08CCelebrationPolicy.FEEDBACK_QUEUE_SLOT_MS)
                vm.consumeRewardFeedback(reward.eventKey)
            }
            V127RewardAura(
                eventKey = reward.eventKey,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 0.dp).size(190.dp),
            )
            V22RewardToast(
                entry = reward,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 10.dp, start = 20.dp, end = 20.dp),
            )
        }
    }

    if (showControl) {
        // Open Quick Actions fully on compact phones; a half-height sheet hides
        // the primary Quick Capture control below the initially visible fold.
        val quickActionsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showControl = false },
            sheetState = quickActionsSheetState,
            containerColor = CinemaSurfaceRaised,
            dragHandle = { BottomSheetDefaults.DragHandle(color = MutedText) },
        ) {
            PControlCenter(
                tasks = vm.tasks,
                ideas = vm.ideas,
                weeklyAutoPlanEnabled = vm.weeklyAutoPlanEnabled,
                creatorProgress = CreatorRewardsV22Engine.snapshot(vm.rewardLedger),
                projectsLoaded = vm.tasksLoaded,
                onNewProject = { showControl = false; openComposer() },
                onQuickCapture = { showControl = false; showQuickCapture = true },
                onDailyBrief = { showControl = false; overlay = POverlay.DAILY_BRIEF },
                onCalendar = { showControl = false; overlay = POverlay.CALENDAR },
                onRelease = { showControl = false; overlay = POverlay.RELEASE },
                onIdeas = { showControl = false; overlay = POverlay.NONE; tab = PTab.IDEAS },
                onWeek = { showControl = false; overlay = POverlay.WEEK },
                onReminders = { showControl = false; showReminders = true },
                onAutomation = { showControl = false; overlay = POverlay.AUTOMATION },
                onCreatorProgress = { showControl = false; overlay = POverlay.CREATOR_PROGRESS },
                onProgressJourney = { showControl = false; overlay = POverlay.PROGRESS_JOURNEY },
                onSettings = { showControl = false; overlay = POverlay.SETTINGS },
                onPublishLate = vm::publishLate,
                onReschedule = { id -> pPickDateTime(context, vm.tasks.firstOrNull { it.id == id }?.dueAtMillis ?: 0L) { vm.rescheduleDeadline(id, it) } },
                onSkip = vm::skipTask,
            )
        }
    }

    if (showReminders) {
        if (activityCenterOpen) {
            V306ActivityCenterScreen(
                tasks = vm.tasks,
                nowMillis = System.currentTimeMillis(),
                onClose = { activityCenterOpen = false },
                onOpenCreator = { id ->
                    // Open the existing Creator reminder response hub with
                    // this task focused instead of jumping into its editor.
                    creatorActivityFocusId = id
                    personalReminderSpace = false
                    activityCenterOpen = false
                },
                onOpenPersonal = {
                    personalActivityFocusId = null
                    personalChallengeFocusId = null
                    activityCenterOpen = false
                    personalReminderSpace = true
                },
                onOpenPersonalItem = { id ->
                    personalActivityFocusId = id
                    personalChallengeFocusId = null
                    activityCenterOpen = false
                    personalReminderSpace = true
                },
            )
        } else if (personalReminderSpace) {
            V2232PersonalReminderHub(
                onClose = {
                    personalActivityFocusId = null
                    personalChallengeFocusId = null
                    homeSpacesRequested = false
                    homeSpaceFocusId = null
                    homeSpacesRevision++
                    showReminders = false
                },
                onCreator = {
                    personalReminderSpace = false
                    personalChallengeFocusId = null
                    homeSpacesRequested = false
                    homeSpaceFocusId = null
                    homeSpacesRevision++
                },
                onOpenActivity = { activityCenterOpen = true },
                initialFocusReminderId = personalActivityFocusId,
                initialFocusChallengeId = personalChallengeFocusId,
                initialOpenSpaces = homeSpacesRequested,
                initialFocusSpaceId = homeSpaceFocusId,
            )
        } else {
        V131ReminderCenter(
            tasks = vm.tasks,
            onDismiss = { creatorActivityFocusId = null; showReminders = false },
            onNew = { creatorActivityFocusId = null; showReminders = false; openComposer() },
            onQuickNew = {
                creatorActivityFocusId = null
                showReminders = false
                openComposer(quick = true)
            },
            onEdit = { id -> showReminders = false; openComposer(id) },
            onDeleteReminders = vm::cancelReminders,
            initialFocusTaskId = creatorActivityFocusId,
            onOpenReminderSettings = { showReminders = false; overlay = POverlay.SETTINGS },
            onSnoozeReminder = { task, minutes ->
                vm.snoozeReminderFromCenter(task.id, ReminderActionSafety.fingerprint(task), minutes)
            },
            onPauseReminder = { task ->
                vm.pauseReminderFromCenter(task.id, ReminderActionSafety.fingerprint(task))
            },
            onRescheduleReminder = { task ->
                val fingerprint = ReminderActionSafety.fingerprint(task)
                val initial = task.reminderAtMillis.takeIf { it > System.currentTimeMillis() }
                    ?: (System.currentTimeMillis() + 15 * 60_000L)
                pPickDateTime(context, initial) { picked ->
                    val now = System.currentTimeMillis()
                    if (!ReminderCenterPolicy.validRescheduleAt(task, picked, now)) {
                        Toast.makeText(context, "Choose a time after now and before your project deadline.", Toast.LENGTH_LONG).show()
                    } else if (!ReminderCenterPolicy.validTargetWindow(
                            task, now, picked, SmartEscalationConfigStore(context).get(task)
                        )) {
                        Toast.makeText(context, "Choose a later time so Smart reminders have enough time to escalate.", Toast.LENGTH_LONG).show()
                    } else {
                        vm.rescheduleReminderFromCenter(task.id, fingerprint, picked)
                    }
                }
            },
            snoozeMinutes = settings.snoozeMinutes,
            onAcknowledgeReminder = { task, token, action ->
                // The receiver revalidates current task, generation and one-use occurrence.
                // No direct task writes or inferred acknowledgements from the UI.
                context.sendBroadcast(
                    Intent(context, com.framebynavin.app.reminders.ReminderActionReceiver::class.java)
                        .setAction(action)
                        .putExtra(com.framebynavin.app.reminders.ReminderConstants.EXTRA_TASK_ID, task.id)
                        .putExtra(com.framebynavin.app.reminders.ReminderConstants.EXTRA_OCCURRENCE_ID, token)
                )
            },
            onPersonal = {
                personalActivityFocusId = null
                personalChallengeFocusId = null
                personalReminderSpace = true
            },
            onPersonalItem = { id ->
                personalActivityFocusId = id
                personalChallengeFocusId = null
                personalReminderSpace = true
            },
        )
        }
    }

    // V220.4 owner RCA: this Activity-owned overlay is composed AFTER the
    // app shell, its floating nav and all in-shell panels. It never creates a
    // separate Android Dialog window, and it retains the existing save path.
    if (showNewIdeaEditor) {
        V09NewIdeaCleanEditor(
            onDismiss = { showNewIdeaEditor = false },
            onSave = { draft ->
                val accepted = vm.saveIdea(draft) != null
                if (accepted) showNewIdeaEditor = false
                accepted
            },
            existingIdeas = vm.ideas,
            onSaveDurably = { candidate, generation -> vm.captureQuickIdea(candidate, generation) != null },
        )
    }

    if (showQuickCapture) {
        V14QuickCaptureDialog(
            onDismiss = { showQuickCapture = false },
            onSave = { false },
            onSaveDurably = { idea, generation ->
                vm.captureQuickIdea(idea, generation) != null
            },
            // Route only after the capture surface clears its accepted journal.
            onSaved = {
                showQuickCapture = false
                routeJourney(V18CreatorJourney.afterCapture())
                Toast.makeText(context, "Saved to Idea Vault", Toast.LENGTH_SHORT).show()
                if (guidedTourStepName == CreatorGuidedTourStep.IDEAS.name) {
                    externalStudioId = null
                    tab = PTab.CREATE
                    guidedTourStepName = CreatorGuidedTourStep.PROJECT.name
                }
            },
        )
    }

    if (showComposer) {
        composerStateHolder.SaveableStateProvider("project-composer-$composerSession") {
        val task = editTaskId?.let { id -> vm.tasks.firstOrNull { it.id == id } }
        if (editTaskId != null && task == null) {
            AlertDialog(
                onDismissRequest = ::finishComposerSession,
                title = { Text("Project unavailable") },
                text = { Text("This project is no longer available. No new project was created.") },
                confirmButton = {
                    TextButton(onClick = ::finishComposerSession) {
                        Text("CLOSE")
                    }
                },
            )
        } else {
        PProjectComposer(
            task = task,
            startWithQuickCreate = quickCreateRequested && task == null,
            dismissRequestToken = composerDismissRequest,
            reminderSetupReady = permissions.notifications && permissions.preciseTiming && permissions.fullScreen,
            onDismiss = ::finishComposerSession,
            onOpenSettings = {
                returnToComposerFromSettings = true
                showComposer = false
                overlay = POverlay.SETTINGS
            },
            onSave = { draft ->
                val previousRevision = task?.id?.let { vm.durableProjectSave(it)?.revision } ?: 0L
                val savedTaskId = vm.saveTaskConfiguration(
                    id = task?.id,
                    title = draft.title,
                    platform = draft.platform,
                    contentType = draft.contentType,
                    contentDna = draft.contentDna,
                    dueLabel = pDueLabel(draft.dueAtMillis),
                    dueAtMillis = draft.dueAtMillis,
                    reminderMode = draft.mode,
                    reminderAtMillis = draft.reminderAtMillis,
                    priority = draft.priority,
                    notes = draft.notes,
                    alarmSoundUri = draft.alarmSoundUri,
                    voicePersona = draft.voicePersona,
                    voiceRepeatCount = draft.voiceRepeatCount,
                    voiceRepeatIntervalSeconds = draft.voiceRepeatIntervalSeconds,
                    alarmTimeoutSeconds = draft.alarmTimeoutSeconds,
                    snoozeMinutes = draft.snoozeMinutes,
                    autoRetryEnabled = draft.autoRetryEnabled,
                    autoRetryMinutes = draft.autoRetryMinutes,
                    autoRetryMaxAttempts = draft.autoRetryMaxAttempts,
                    attentionPlan = draft.attentionPlan,
                    deliveryPreference = draft.deliveryPreference,
                )
                if (savedTaskId != null) {
                    runCatching {
                        com.framebynavin.app.reminders.CreatorMusicLocalStore(context).put(
                            savedTaskId,
                            com.framebynavin.app.reminders.ReminderMusicChoice(
                                draft.voiceMusicMode, draft.voiceMusicUri),
                        )
                    }.onFailure {
                        android.util.Log.w("BacklotMusic", "Creator music selection not saved", it)
                        Toast.makeText(context, "Project saved, but music selection could not be saved.", Toast.LENGTH_LONG).show()
                    }
                }
                if (savedTaskId == null) {
                    Toast.makeText(context, "Could not save the project. Your form is still open.", Toast.LENGTH_LONG).show()
                } else {
                // Saving queues a disk write; the countdown only appears after that write.
                // Managed LIGHT/GUIDED/URGENT plans compute their reminder AFTER
                // saving, even though their draft mode is NONE. Track every
                // successful project write, then inspect the actual committed
                // reminder and silently skip if alerts are disabled.
                pendingReminderConfirmation = V203PendingReminderConfirmation(
                    taskId = savedTaskId, editedExisting = task != null,
                    baselineRevision = previousRevision,
                )
                finishComposerSession()
                if (task == null && guidedTourStepName == CreatorGuidedTourStep.PROJECT.name) {
                    guidedTourStepName = CreatorGuidedTourStep.INSIGHTS.name
                }
                if (task == null && V18CreatorJourney.afterProjectCreated(savedTaskId) == V18JourneyDestination.CREATE) {
                    externalStudioId = savedTaskId
                    externalStudioNonce += 1L
                    routeJourney(V18JourneyDestination.CREATE)
                }
                }
            },
            onRemoveReminder = {
                task?.let { vm.cancelReminder(it.id) }
                finishComposerSession()
            },
        )
        }
        }
    }

    // One unified Creator OS. Personal OS is a feature, never a separate mode.
    // Retired focus/quick setup preferences remain on disk for compatibility
    // but are no longer read, written or used to influence screen navigation.
    // D16: retain the companion surface briefly AFTER a successful durable save.
    // This is transient presentation state only; process recreation resumes the saved route.
    var p5CelebrationActive by remember { mutableStateOf(false) }
    val gate = P6aUnifiedFirstRunPolicy.route(
        accountComplete = settings.accountOnboardingComplete,
        setupComplete = settings.onboardingComplete,
        profileComplete = settings.creatorProfile.isComplete,
        companionSelected = V144GuidePrefs.hasSelection,
    )
    // Legacy returning users who already finished Creator setup must never be
    // forced through a fresh account choice because of an old/missing flag.
    if (!settings.accountOnboardingComplete &&
        settings.onboardingComplete && settings.creatorProfile.isComplete) {
        LaunchedEffect(settings.accountOnboardingComplete) {
            runCatching {
                settingsStore.setAccountOnboardingComplete(true)
                settings = settingsStore.snapshot()
            }
        }
    } else if (gate == P6aUnifiedFirstRunGate.ACCOUNT_CHOICE) {
        // P4 one-time choice follows P3 welcome and precedes companion
        // selection and the original five-page Creator setup.
        V23AccountOnboarding(
            onComplete = { displayName ->
                runCatching {
                    if (displayName.isNotBlank()) {
                        settingsStore.setCreatorProfile(
                            settings.creatorProfile.copy(displayName = displayName))
                    }
                    settingsStore.setAccountOnboardingComplete(true)
                    settings = settingsStore.snapshot()
                }.onFailure {
                    Toast.makeText(context,
                        "Account saved, but app setup couldn't continue. Retry.",
                        Toast.LENGTH_LONG).show()
                }
            },
            onContinueLocally = {
                runCatching {
                    settingsStore.setAccountOnboardingComplete(true)
                    settings = settingsStore.snapshot()
                }.onFailure {
                    Toast.makeText(context,
                        "Could not save your local choice. Try again.",
                        Toast.LENGTH_LONG).show()
                }
            },
        )
    } else if (gate != P6aUnifiedFirstRunGate.READY &&
        CloudSyncManager(context.applicationContext).localState().session?.let { session ->
            // Read revision so marking recovery reviewed causes this gate to be re-evaluated immediately.
            driveRecoveryRevision
            !driveVaultLocalStore.recoveryReviewed(session.email)
        } == true
    ) {
        val connected = CloudSyncManager(context.applicationContext).localState().session!!
        V20DriveRecoveryGate(
            session = connected,
            onRecovered = {
                driveRecoveryRevision += 1
                settings = settingsStore.snapshot()
            },
            onStartNew = {
                driveRecoveryRevision += 1
                settings = settingsStore.snapshot()
            },
        )
    } else if (P5LivingStudioPolicy.showGate(gate, p5CelebrationActive) ||
        gate == P6aUnifiedFirstRunGate.FIVE_PAGE_SETUP ||
        (creatorEntryDestination != null && externalLaunch == null)) {
        // Keep the same host mounted during the successful-save exit. Home is
        // already composed below it; no new destination or title card exists.
        P6CreatorEntryTransition(
            finishing = creatorEntryDestination != null,
            onFinished = {
                creatorEntryDestination = null
                creatorEntryProfile = null
            },
        ) {
        P6OpeningActHost(
            showCompanion = P5LivingStudioPolicy.showGate(gate, p5CelebrationActive),
            onCelebrationActive = { p5CelebrationActive = it },
        ) {
        V18CreatorOnboarding(
            profile = creatorEntryProfile ?: settings.creatorProfile,
            notificationsReady = permissions.notifications,
            preciseTimingReady = permissions.preciseTiming,
            fullScreenReady = permissions.fullScreen,
            batteryReady = permissions.batteryAccess,
            onNotifications = ::requestNotifications,
            onPreciseTiming = ::requestPreciseTiming,
            onFullScreen = ::requestFullScreen,
            onBattery = ::openBatterySettings,
            onFinish = { profile ->
                val previousProfile = settings.creatorProfile
                val wasSetupComplete = settings.onboardingComplete
                val previousTourVersion = settings.guidedTourVersion
                val saved = settingsStore.completeCreatorSetup(profile)
                settings = settingsStore.snapshot()
                val completed = saved && settings.onboardingComplete &&
                    settings.creatorProfile.isComplete
                if (completed) {
                    studioTourInvitation = V207GuidedTourPolicy.offerAfterSetup(
                        wasSetupComplete = wasSetupComplete,
                        saved = completed,
                        accountComplete = settings.accountOnboardingComplete,
                        previousTourVersion = previousTourVersion,
                        externalLaunch = externalLaunch != null,
                    )
                    overlay = POverlay.NONE
                    // Keep targeted external/widget route intact; for a normal
                    // first launch the destination is the unified Creator Home.
                    if (externalLaunch == null) {
                        tab = PTab.TODAY
                        showReminders = false
                        showControl = false
                    }
                    if (!reducedEntryMotion && P6CreatorEntryPolicy.eligible(
                            saveSucceeded = saved,
                            setupComplete = settings.onboardingComplete,
                            profileComplete = settings.creatorProfile.isComplete,
                            hasExternalLaunch = externalLaunch != null,
                        )) {
                        creatorEntryProfile = previousProfile
                        creatorEntryDestination = P6CreatorEntryDestination.TODAY
                    }
                }
                completed
            },
        )
        }
        }
    }

    val studioTourSurfaceReady = creatorEntryDestination == null &&
        settings.accountOnboardingComplete && settings.onboardingComplete &&
        settings.creatorProfile.isComplete && !showComposer && !showQuickCapture &&
        !showReminders && !showControl && focusTaskId == null && overlay == POverlay.NONE
    if (studioTourSurfaceReady && studioTourInvitation && guidedTourStep == null && tab == PTab.TODAY) {
        P6StudioTourInvitation(
            onStart = {
                dismissStudioInvitation()
                moveStudioTour(CreatorGuidedTourStep.TODAY)
            },
            onLater = ::dismissStudioInvitation,
        )
    }
    if (studioTourSurfaceReady && guidedTourStep != null) {
        val target = guideTargets[guidedTourStep]
        V137GuideSharpWindow(
            layer = v137GuideLayer,
            step = guidedTourStep,
            modifier = Modifier.fillMaxSize(),
            targetBounds = target,
        )
        // The guide owns taps while visible. Real actions are offered explicitly.
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent().changes.forEach { it.consume() }
            }
        })
        V20GuidedFirstRunCoach(
            step = guidedTourStep,
            hasProjects = vm.tasksLoaded && vm.tasks.any { it.archivedAtMillis == 0L },
            targetBounds = target,
            onPrevious = { V207GuidedTourPolicy.previous(guidedTourStep)?.let(::moveStudioTour) },
            onPrimary = {
                val next = V207GuidedTourPolicy.next(guidedTourStep)
                if (next == null) closeStudioTour() else moveStudioTour(next)
            },
            onSecondary = {
                when (guidedTourStep) {
                    CreatorGuidedTourStep.IDEAS, CreatorGuidedTourStep.PROJECT -> studioTourExample = guidedTourStep
                    CreatorGuidedTourStep.WORKSPACE -> {
                        personalReminderSpace = true
                        activityCenterOpen = false
                        showReminders = true
                    }
                    CreatorGuidedTourStep.CONTROL -> showControl = true
                    else -> Unit
                }
            },
            onSkip = ::closeStudioTour,
        )
        studioTourExample?.let { example ->
            P6StudioTourExample(step = example, onClose = { studioTourExample = null })
        }
    }


}

@Composable
private fun PControlCenter(
    tasks: List<CreatorTask>,
    ideas: List<CreatorIdea>,
    weeklyAutoPlanEnabled: Boolean,
    creatorProgress: CreatorRewardProgressSnapshot,
    projectsLoaded: Boolean,
    onNewProject: () -> Unit,
    onQuickCapture: () -> Unit,
    onDailyBrief: () -> Unit,
    onCalendar: () -> Unit,
    onRelease: () -> Unit,
    onIdeas: () -> Unit,
    onWeek: () -> Unit,
    onReminders: () -> Unit,
    onAutomation: () -> Unit,
    onCreatorProgress: () -> Unit,
    onProgressJourney: () -> Unit,
    onSettings: () -> Unit,
    onPublishLate: (String) -> Unit,
    onReschedule: (String) -> Unit,
    onSkip: (String) -> Unit,
) {
    V161QuickActionsHub(
        tasks = tasks,
        ideas = ideas,
        weeklyAutoPlanEnabled = weeklyAutoPlanEnabled,
        creatorProgress = creatorProgress,
        projectsLoaded = projectsLoaded,
        onNewProject = onNewProject,
        onQuickCapture = onQuickCapture,
        onDailyBrief = onDailyBrief,
        onCalendar = onCalendar,
        onRelease = onRelease,
        onIdeas = onIdeas,
        onWeek = onWeek,
        onReminders = onReminders,
        onAutomation = onAutomation,
        onCreatorProgress = onCreatorProgress,
        onProgressJourney = onProgressJourney,
        onSettings = onSettings,
        onPublishLate = onPublishLate,
        onReschedule = onReschedule,
        onSkip = onSkip,
    )
}

@Composable
private fun PWeekScreen(
    autoPlanEnabled: Boolean,
    slots: List<WeeklyScheduleSlot>,
    tasks: List<CreatorTask>,
    onAutoPlanChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onSave: (WeeklyScheduleSlot) -> Unit,
    onDelete: (String) -> Unit,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
) {
    var editSchedule by rememberSaveable { mutableStateOf(false) }
    var confirmAutoPlan by remember { mutableStateOf(false) }
    val preview = CreatorWeeklyPlanPreviewEngine.build(slots, tasks)
    if (editSchedule) {
        V08WeeklyScheduleScreen(slots, tasks, { editSchedule = false }, onToggle, onSave, onDelete, onRefresh, onReset, autoPlanEnabled = autoPlanEnabled)
        return
    }
    val next = remember(slots.toList()) { WeeklyScheduleEngine.nextOccurrence(slots) }
    val enabledSlots = slots.filter { it.enabled }
    Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 36.dp)) {
            PBackHeader("WEEKLY PLAN", "Your recurring rhythm", onClose)
            Spacer(Modifier.height(18.dp))
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp), if (autoPlanEnabled) BacklotSurfaceSelected else CinemaSurface, border = BorderStroke(1.dp, if (autoPlanEnabled) MutedGold.copy(alpha = .45f) else CinemaLine)) {
                Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(MutedGold.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AutoAwesome, null, tint = MutedGold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Weekly Auto Plan", color = ProjectorIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(if (autoPlanEnabled) "Your schedule can create upcoming projects." else "Auto Plan off · future projects are not added. Your existing projects stay saved.", color = MutedText, fontSize = 9.3.sp, lineHeight = 13.sp)
                    }
                    Switch(checked = autoPlanEnabled, onCheckedChange = { enabled ->
                        if (enabled) confirmAutoPlan = true else onAutoPlanChange(false)
                    }, colors = SwitchDefaults.colors(checkedTrackColor = RecRed))
                }
            }

            next?.let {
                Spacer(Modifier.height(13.dp))
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), CinemaSurfaceRaised, border = BorderStroke(1.dp, CinemaLine)) {
                    Column(Modifier.padding(15.dp)) {
                        Text(if (autoPlanEnabled) "NEXT UP" else "NEXT TEMPLATE · AUTO PLAN OFF", color = RecRed, fontSize = 8.5.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(it.slot.title, color = ProjectorIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(WeeklyScheduleEngine.formatOccurrence(it.publishAtMillis), color = MutedGold, fontSize = 9.5.sp)
                    }
                }
            }

            Spacer(Modifier.height(7.dp))
            Text("${preview.missing.size} missing future project(s) · ${preview.alreadyCreated} already planned", color = MutedText, fontSize = 10.sp)
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("YOUR WEEK", color = ProjectorIvory, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                Text("${enabledSlots.size} active", color = MutedText, fontSize = 9.sp)
            }
            Spacer(Modifier.height(9.dp))
            enabledSlots.take(7).forEach { slot ->
                Surface(Modifier.fillMaxWidth().padding(bottom = 7.dp), RoundedCornerShape(16.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(RecRed, CircleShape))
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(slot.title, color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            Text("${slot.dayOfWeek.name.lowercase().replaceFirstChar { c -> c.uppercase() }} · ${pSlotTime(slot)}", color = MutedText, fontSize = 8.8.sp)
                        }
                        Text(slot.platform, color = MutedGold, fontSize = 8.5.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { editSchedule = true }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = CinemaLine), shape = RoundedCornerShape(15.dp)) {
                Icon(Icons.Outlined.EditCalendar, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text("EDIT SCHEDULE", fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
        }
    }
    if (confirmAutoPlan) {
        AlertDialog(
            onDismissRequest = { confirmAutoPlan = false },
            containerColor = CinemaSurfaceRaised,
            title = { Text("Turn on automatic planning?", color = ProjectorIvory) },
            text = { Text("Backlot may create ${preview.missing.size} missing projects over the next 14 days from your active templates. It never publishes posts or rewrites existing projects.", color = MutedText) },
            confirmButton = {
                Button(onClick = { confirmAutoPlan = false; onAutoPlanChange(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("TURN ON AUTO PLAN") }
            },
            dismissButton = { TextButton(onClick = { confirmAutoPlan = false }) { Text("CANCEL") } },
        )
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PSettingsScreen(
    settings: CreatorOsSettings,
    tasks: List<CreatorTask>,
    weeklyAutoPlanEnabled: Boolean,
    permissions: PPermissions,
    onClose: () -> Unit,
    onProfile: () -> Unit,
    onVoice: (VoicePersona) -> Unit,
    onAlarmTimeout: (Int) -> Unit,
    onSnooze: (Int) -> Unit,
    onWeeklyAutoPlan: (Boolean) -> Unit,
    onContextNudges: (Boolean) -> Unit,
    onNotifications: () -> Unit,
    onPreciseTiming: () -> Unit,
    onFullScreen: () -> Unit,
    onBattery: () -> Unit,
    onReplayTour: () -> Unit,
    onCloudSync: () -> Unit,
    onYouTube: () -> Unit,
) {
    val context = LocalContext.current
    val reminderSetupReady = permissions.notifications && permissions.preciseTiming && permissions.fullScreen && permissions.batteryAccess
    var showReminderSetup by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp).padding(bottom = 44.dp)) {
            PBackHeader("SETTINGS", "Keep the app working your way", onClose)

            Spacer(Modifier.height(20.dp))
            PSettingsHeading("PROFILE & ACCOUNT", "Your creator profile and account.")
            Spacer(Modifier.height(8.dp))
            Surface(onClick = onProfile, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).background(MutedGold.copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Person, null, tint = MutedGold, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(settings.creatorProfile.safeDisplayName, color = ProjectorIvory, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text(
                            listOf(settings.creatorProfile.category, settings.creatorProfile.platforms.sorted().joinToString()).filter { it.isNotBlank() }.joinToString(" · "),
                            color = MutedText,
                            fontSize = 8.6.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = MutedText, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("REMINDER SETUP", "Permissions used by project reminders.")
            Spacer(Modifier.height(9.dp))
            Surface(
                onClick = { showReminderSetup = !showReminderSetup },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CinemaSurface,
                border = BorderStroke(1.dp, if (reminderSetupReady) CinemaLine else MutedGold.copy(alpha = .35f)),
            ) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (reminderSetupReady) Icons.Outlined.CheckCircle else Icons.Outlined.NotificationsActive,
                        null,
                        tint = if (reminderSetupReady) SuccessGreen else MutedGold,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Project reminders", color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (reminderSetupReady) "Ready" else "Needs setup", color = if (reminderSetupReady) SuccessGreen else MutedGold, fontSize = 8.8.sp)
                    }
                    Icon(if (showReminderSetup) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedText)
                }
            }
            AnimatedVisibility(visible = showReminderSetup) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    PPermissionRow("Notifications", permissions.notifications, onNotifications)
                    PPermissionRow("Exact reminder timing", permissions.preciseTiming, onPreciseTiming)
                    PPermissionRow("Full-screen alerts", permissions.fullScreen, onFullScreen)
                    PPermissionRow("Allow background reminders", permissions.batteryAccess, onBattery)
                }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("REMINDER DEFAULTS", "These choices are reused automatically.")
            Spacer(Modifier.height(9.dp))
            Text("Snooze", color = ProjectorIvory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 7.dp)) {
                V280ReminderSnoozePolicy.CHOICES.sorted().forEach { value ->
                    FilterChip(
                        selected = settings.snoozeMinutes == value,
                        onClick = { onSnooze(value) },
                        label = { Text("${value}m", fontSize = 10.sp) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Alarm auto-stop", color = ProjectorIvory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 7.dp)) {
                listOf(30 to "30s", 60 to "1m", 120 to "2m", 300 to "5m").forEach { (value, label) -> FilterChip(settings.defaultAlarmTimeoutSeconds == value, { onAlarmTimeout(value) }, { Text(label, fontSize = 10.sp) }) }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("HELPFUL REMINDERS", "Get alerts when a project needs attention.")
            Spacer(Modifier.height(8.dp))
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Extra project reminders", color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                !permissions.notifications -> "Enable notification permission above first."
                                settings.contextNudgesEnabled -> "On · warns you when active work may need attention."
                                else -> "Off · your normal reminders still work."
                            },
                            color = MutedText,
                            fontSize = 8.8.sp,
                        )
                    }
                    Switch(
                        checked = settings.contextNudgesEnabled,
                        onCheckedChange = onContextNudges,
                        enabled = permissions.notifications,
                        colors = SwitchDefaults.colors(checkedTrackColor = RecRed),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("VOICE", "Your default voice for every new project.")
            Spacer(Modifier.height(8.dp))
            V140VoiceStudioPicker(
                selected = settings.defaultVoicePersona,
                onSelected = onVoice,
                onPreview = { pPreviewVoice(context, it) },
            )
            Text(
                "New projects use this voice. You can change it per project.",
                color = MutedText,
                fontSize = 8.2.sp,
                lineHeight = 11.5.sp,
                modifier = Modifier.padding(top = 2.dp),
            )

            Spacer(Modifier.height(20.dp))
            PSettingsHeading("PLANNING", "Automatic planning is always optional.")
            Spacer(Modifier.height(8.dp))
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Weekly Auto Plan", color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (weeklyAutoPlanEnabled) "Recurring projects may be added automatically." else "Nothing is added automatically.", color = MutedText, fontSize = 8.8.sp)
                    }
                    Switch(weeklyAutoPlanEnabled, onWeeklyAutoPlan, colors = SwitchDefaults.colors(checkedTrackColor = RecRed))
                }
            }

            Spacer(Modifier.height(22.dp))
            V129GoogleCalendarSettings(tasks)

            Spacer(Modifier.height(22.dp))
            V127AppearanceSettings()
            Spacer(Modifier.height(22.dp))
            PSettingsHeading("GUIDED TOUR", "Replay the creator journey whenever you want.")
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = onReplayTour,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CinemaSurface,
                border = BorderStroke(1.dp, CinemaLine),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(MutedGold.copy(alpha = .10f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.School, null, tint = MutedGold, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Replay guided first run", color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text("Today → Ideas → Project → Workspace → Insights → Control", color = MutedText, fontSize = 8.7.sp)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = MutedText, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("YOUTUBE CONNECTION", "See how your YouTube videos are doing.")
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = onYouTube,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CinemaSurface,
                border = BorderStroke(1.dp, CinemaLine),
            ) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).background(RecRed.copy(alpha = .10f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.SmartDisplay, null, tint = RecRed, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("YouTube Analytics", color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text("Connect YouTube and match published videos to projects", color = MutedText, fontSize = 8.7.sp)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = MutedText, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(22.dp))
            PSettingsHeading("APP", "A few things you may need occasionally.")
            Spacer(Modifier.height(8.dp))
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
                Column(Modifier.padding(13.dp)) {
                    Row { Text("Version", color = MutedText, fontSize = 9.5.sp); Spacer(Modifier.weight(1f)); Text(BuildConfig.VERSION_NAME, color = ProjectorIvory, fontSize = 9.5.sp) }
                    Spacer(Modifier.height(9.dp))
                    Text("Backlot · Built for Creators", color = Color(0xFFB596F8), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
internal fun PBottomNav(
    selected: PTab,
    onSelect: (PTab) -> Unit,
    onCapture: () -> Unit = {},
    modifier: Modifier = Modifier,
    onGuideTarget: (PTab, Rect) -> Unit = { _, _ -> },
) {
    Surface(
        modifier,
        RoundedCornerShape(24.dp),
        // Fully opaque: full-screen Home cards must never ghost through the
        // floating navigation background, especially on compact devices.
        BacklotNavigationSurface,
        border = BorderStroke(1.dp, CinemaLine),
        shadowElevation = 12.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PBottomNavItem(PTab.TODAY, Icons.Outlined.Home, "Home", selected == PTab.TODAY, onSelect, Modifier.weight(1f), onPositioned = { onGuideTarget(PTab.TODAY, it) })
            PBottomNavItem(PTab.IDEAS, Icons.Outlined.Lightbulb, "Ideas", selected == PTab.IDEAS, onSelect, Modifier.weight(1f), onPositioned = { onGuideTarget(PTab.IDEAS, it) })
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Surface(
                    onClick = onCapture,
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = RecRed,
                    shadowElevation = 9.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = "Create project",
                            tint = ProjectorIvory,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            PBottomNavItem(PTab.CREATE, Icons.Outlined.MovieEdit, "Projects", selected == PTab.CREATE, onSelect, Modifier.weight(1f), onPositioned = { onGuideTarget(PTab.CREATE, it) })
            PBottomNavItem(PTab.INSIGHTS, Icons.Outlined.Insights, "Insights", selected == PTab.INSIGHTS, onSelect, Modifier.weight(1f), onPositioned = { onGuideTarget(PTab.INSIGHTS, it) })
        }
    }
}

@Composable
private fun PBottomNavItem(
    tab: PTab,
    icon: ImageVector,
    label: String,
    active: Boolean,
    onSelect: (PTab) -> Unit,
    modifier: Modifier = Modifier,
    onPositioned: (Rect) -> Unit = {},
) {
    Surface(
        onClick = { onSelect(tab) },
        shape = RoundedCornerShape(16.dp),
        color = if (active) { if (VisualExperiencePrefs.isLumen) FrameTertiary.copy(alpha=.16f) else CinemaSurfaceRaised } else Color.Transparent,
        modifier = modifier.heightIn(min = BacklotUX10Tokens.rowTarget)
            .semantics {
                contentDescription = label
                selected = active
            }
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep visible text readable. Extremely narrow/high-font layouts
            // switch to icon-only tabs with a COMPLETE TalkBack label instead
            // of shrinking words to 6.5sp or clipping Projects/Insights.
            val showVisibleLabel = UX10BPresentationPolicy.showBottomNavigationText(
                itemWidthDp = maxWidth.value,
                fontScale = LocalDensity.current.fontScale,
                label = label,
            )
            Column(
                Modifier.fillMaxWidth().padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (active) RecRed else MutedText,
                    modifier = Modifier.size(22.dp),
                )
                if (showVisibleLabel) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        color = if (active) ProjectorIvory else MutedText,
                        fontSize = BacklotUX10Tokens.eyebrow,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PHomeGreetingHeader(creatorName: String, onAdd: () -> Unit) {
    val hour = remember { java.time.ZonedDateTime.now().hour }
    val name = creatorName.trim().ifBlank { "Creator" }
    val greeting = when (hour) {
        in 5..11 -> "Good Morning, $name"
        in 12..16 -> "Good Afternoon, $name"
        in 17..20 -> "Good Evening, $name"
        else -> "Good Night, $name"
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("BACKLOT", color = RecRed, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text(greeting, color = ProjectorIvory, fontSize = 19.sp, fontWeight = FontWeight.Black)
        }
        Surface(onClick = onAdd, shape = CircleShape, color = CinemaSurfaceRaised, border = BorderStroke(1.dp, CinemaLine), modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, "Create project", tint = ProjectorIvory, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
internal fun PTopBar(label: String, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("BACKLOT", color = RecRed, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text(label, color = ProjectorIvory, fontSize = 19.sp, fontWeight = FontWeight.Black)
        }
        Surface(onClick = onAdd, shape = CircleShape, color = CinemaSurfaceRaised, border = BorderStroke(1.dp, CinemaLine), modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, "Create project", tint = ProjectorIvory, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun PBackHeader(kicker: String, title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Back", tint = ProjectorIvory) }
        Spacer(Modifier.width(4.dp))
        Column {
            Text(kicker, color = RecRed, fontSize = BacklotUX10Tokens.eyebrow, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text(title, color = ProjectorIvory, fontSize = 23.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
internal fun PEmptyState(icon: ImageVector, title: String, body: String, button: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).background(RecRed.copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, tint = RecRed, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.height(11.dp)); Text(title, color = ProjectorIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp)); Text(body, color = MutedText, fontSize = BacklotUX10Tokens.supporting, lineHeight = 16.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(13.dp)); Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = RecRed), shape = RoundedCornerShape(14.dp)) { Text(button, fontSize = 10.sp, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
internal fun PStageRail(task: CreatorTask) {
    val template = CreatorWorkflowEngine.templateFor(task)
    val current = CreatorWorkflowEngine.stageIndex(task)
    val done = task.status == TaskStatus.DONE
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        template.stages.forEachIndexed { i, _ ->
            Box(Modifier.weight(1f).height(if (!done && i == current) 5.dp else 3.dp).background(when { done || i < current -> SuccessGreen.copy(alpha = .75f); i == current -> RecRed; else -> CinemaLine }, RoundedCornerShape(100.dp)))
        }
    }
}

@Composable
internal fun PQueueDots(index: Int, size: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(size.coerceAtMost(10)) { i -> Box(Modifier.padding(horizontal = 2.dp).size(if (i == index) 18.dp else 5.dp, 5.dp).background(if (i == index) RecRed else MutedText.copy(alpha = .42f), RoundedCornerShape(100.dp))) }
    }
}

@Composable
internal fun PMetric(label: String, value: String, accent: Color, modifier: Modifier) {
    Surface(modifier, RoundedCornerShape(18.dp), CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
        Column(Modifier.padding(14.dp)) { Text(label, color = MutedText, fontSize = 12.sp, letterSpacing = .3.sp); Spacer(Modifier.height(4.dp)); Text(value, color = accent, fontSize = 25.sp, fontWeight = FontWeight.Black) }
    }
}

@Composable
internal fun PSmallStat(label: String, value: String, modifier: Modifier) {
    Surface(modifier, RoundedCornerShape(15.dp), CinemaSurfaceRaised, border = BorderStroke(1.dp, CinemaLine)) {
        Column(Modifier.padding(11.dp)) { Text(value, color = ProjectorIvory, fontSize = 18.sp, fontWeight = FontWeight.Black); Text(label, color = MutedText, fontSize = 12.sp, lineHeight = 16.sp) }
    }
}

@Composable
private fun PBigAction(title: String, subtitle: String, icon: ImageVector, accent: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, modifier = modifier.height(118.dp), shape = RoundedCornerShape(21.dp), color = CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
        Column(Modifier.padding(15.dp)) {
            Box(Modifier.size(38.dp).background(accent.copy(alpha = .12f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f)); Text(title, color = ProjectorIvory, fontSize = 10.sp, fontWeight = FontWeight.Black); Text(subtitle, color = MutedText, fontSize = 8.5.sp)
        }
    }
}

@Composable
private fun PControlRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp), shape = RoundedCornerShape(17.dp), color = CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(CinemaSurfaceRaised, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = MutedGold, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { Text(title, color = ProjectorIvory, fontSize = 11.5.sp, fontWeight = FontWeight.Bold); Text(subtitle, color = MutedText, fontSize = 12.sp) }
            Icon(Icons.Outlined.ChevronRight, null, tint = MutedText, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun PPermissionRow(label: String, ready: Boolean, onClick: () -> Unit) {
    Surface(onClick = if (ready) ({}) else onClick, modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp), shape = RoundedCornerShape(15.dp), color = CinemaSurface, border = BorderStroke(1.dp, CinemaLine)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber, null, tint = if (ready) SuccessGreen else MutedGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp)); Text(label, color = ProjectorIvory, fontSize = 10.5.sp, modifier = Modifier.weight(1f)); Text(if (ready) "READY" else "SET UP", color = if (ready) SuccessGreen else RecRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PSettingsHeading(title: String, subtitle: String) {
    Text(title, color = ProjectorIvory, fontSize = 14.sp, fontWeight = FontWeight.Black)
    Text(subtitle, color = MutedText, fontSize = 12.sp)
}

internal fun pActiveQueue(tasks: List<CreatorTask>): List<CreatorTask> =
    CreatorPriorityEngine.rankActive(tasks)

internal fun pDate(millis: Long): LocalDate? = if (millis <= 0L) null else Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun pPermissions(context: Context): PPermissions {
    val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val precise = ReminderScheduler(context.applicationContext).canScheduleExact()
    val nm = context.getSystemService(NotificationManager::class.java)
    val full = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()
    val power = context.getSystemService(PowerManager::class.java)
    val battery = power?.isIgnoringBatteryOptimizations(context.packageName) == true
    return PPermissions(notifications, precise, full, battery)
}

private fun pPickDateTime(context: Context, currentMillis: Long, onPicked: (Long) -> Unit) {
    val initial = Calendar.getInstance().apply { timeInMillis = currentMillis.takeIf { it > System.currentTimeMillis() } ?: (System.currentTimeMillis() + 60 * 60_000L) }
    val dialogTheme = if (VisualExperiencePrefs.isLight) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert
    DatePickerDialog(context, dialogTheme, { _, year, month, day ->
        TimePickerDialog(context, dialogTheme, { _, hour, minute ->
            val value = Calendar.getInstance().apply { set(year, month, day, hour, minute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            if (value > System.currentTimeMillis()) onPicked(value)
        }, initial.get(Calendar.HOUR_OF_DAY), initial.get(Calendar.MINUTE), false).show()
    }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show()
}

internal fun pDueLabel(millis: Long): String {
    if (millis <= 0L) return "No deadline"
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val prefix = when (dateTime.toLocalDate()) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> dateTime.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } }
    return "$prefix · ${dateTime.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))}"
}

private fun pSlotTime(slot: WeeklyScheduleSlot): String {
    val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, slot.hour); set(Calendar.MINUTE, slot.minute) }
    return java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
}

private fun pPreviewVoice(context: Context, persona: VoicePersona) {
    V403VoicePreviewPlayer.play(context, persona)
}
