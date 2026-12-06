package com.framebynavin.app.data

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.framebynavin.app.cloud.CreatorCloudSyncWorker
import com.framebynavin.app.reminders.IdeaReminderScheduler
import com.framebynavin.app.reminders.ReminderConstants
import com.framebynavin.app.reminders.ReminderActionSafety
import com.framebynavin.app.reminders.ReminderNotifications
import com.framebynavin.app.reminders.ReminderRecoveryEngine
import com.framebynavin.app.reminders.ReminderScheduler
import com.framebynavin.app.reminders.SmartEscalationConfigStore
import com.framebynavin.app.reminders.SmartEscalationPolicy
import com.framebynavin.app.reminders.SmartEscalationScheduler
import com.framebynavin.app.reminders.V403VoiceRepeatPolicy
import com.framebynavin.app.ui.V171ProjectEditSafety
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID

class CreatorViewModel(application: Application) : AndroidViewModel(application) {
    private val store = TaskStore(application)
    private val scheduler = ReminderScheduler(application)
    private val smartScheduler = SmartEscalationScheduler(application)
    private val smartConfigStore = SmartEscalationConfigStore(application)
    private val weeklyStore = WeeklyScheduleStore(application)
    private val ideaStore = IdeaVaultStore(application)
    private val ideaReminderScheduler = IdeaReminderScheduler(application)
    private val settingsStore = CreatorOsSettingsStore(application)
    private val postPublishStore = CreatorPostPublishStore(application)
    private val rewardStore = CreatorRewardStore(application)
    private val rewardBackfillStore = CreatorRewardBackfillStore(application)
    private val publicationRecovery = CreatorPublicationRecovery(application)
    private val publicationRecoveryReady = CompletableDeferred<Unit>()

    val tasks = mutableStateListOf<CreatorTask>()
    /** Emitted ONLY after TaskStore.applyDelta completes inside a successful transaction. */
    data class DurableProjectSave(val revision: Long, val task: CreatorTask)
    private val durableProjectSaves = mutableStateMapOf<String, DurableProjectSave>()
    fun durableProjectSave(id: String): DurableProjectSave? = durableProjectSaves[id]
    val weeklySlots = mutableStateListOf<WeeklyScheduleSlot>()
    val ideas = mutableStateListOf<CreatorIdea>()
    /** Deleted ideas remain in the same backed-up store, but are never counted as active work. */
    val deletedIdeas = mutableStateListOf<CreatorIdea>()
    val postPublishCheckpoints = mutableStateListOf<PostPublishCheckpoint>()
    val rewardLedger = mutableStateListOf<CreatorRewardLedgerEntry>()
    private val rewardFeedbackQueue = mutableStateListOf<CreatorRewardLedgerEntry>()
    val rewardFeedback: CreatorRewardLedgerEntry? get() = rewardFeedbackQueue.firstOrNull()

    val rewardSummary: CreatorRewardSummary
        get() = CreatorRewardEngine.summary(rewardLedger)

    private var weeklyAutoPlanState by mutableStateOf(settingsStore.snapshot().weeklyAutoPlanEnabled)
    val weeklyAutoPlanEnabled: Boolean get() = weeklyAutoPlanState

    private data class PendingWrite(
        val batch: Long,
        val generation: Long,
        val apply: suspend (Long) -> Unit,
    )
    private val writes = Channel<PendingWrite>(Channel.UNLIMITED)
    private var writeBatch = 0L
    private val taskEffectBuffer = ThreadLocal<MutableList<() -> Unit>?>()
    private var pendingWrites by mutableStateOf(0)
    val canRecoverWrites: Boolean get() = pendingWrites == 0
    private var optimisticTasks = emptyList<CreatorTask>()
    private var optimisticIdeas = emptyList<CreatorIdea>()

    private fun applyIdeaSnapshot(snapshot: List<CreatorIdea>) {
        optimisticIdeas = snapshot
        ideas.clear()
        ideas.addAll(snapshot.filterNot { it.isTrashed }.sortedByDescending { it.updatedAtMillis })
        deletedIdeas.clear()
        deletedIdeas.addAll(snapshot.filter { it.isTrashed }.sortedByDescending { it.trashedAtMillis })
    }
    private var optimisticWeekly = emptyList<WeeklyScheduleSlot>()
    var writeError by mutableStateOf<String?>(null)
        private set

    fun dismissWriteError() {
        viewModelScope.launch {
            if (pendingWrites != 0) return@launch
            runCatching {
                publicationRecovery.recoverAll()
                refreshCanonicalState()
            }
                .onSuccess { writeError = null }
                .onFailure { writeError = it.message ?: "Could not reload the latest data" }
        }
    }

    private fun enqueueWrite(apply: suspend (Long) -> Unit) {
        if (writeError != null) return
        val result = writes.trySend(PendingWrite(writeBatch, CreatorDataGate.generation(getApplication()), apply))
        if (result.isSuccess) pendingWrites++
        else writeError = "The save queue is unavailable. Reload saved data before editing."
    }

    private suspend fun refreshCanonicalState() {
        val latest = CreatorDataGate.transaction {
            Triple(store.load(), ideaStore.load(), weeklyStore.loadOrSeed())
        }
        optimisticTasks = latest.first
        optimisticWeekly = latest.third
        tasks.clear(); tasks.addAll(latest.first)
        applyIdeaSnapshot(latest.second)
        weeklySlots.clear(); weeklySlots.addAll(latest.third)
        tasksLoaded = true
        weeklyLoaded = true
        reconcileSnapshot(latest.first)
    }

    // Compose-observable: Home must never confuse pending DataStore recovery
    // with an authoritative empty project list on cold startup.
    var tasksLoaded by mutableStateOf(false)
        private set
    private var weeklyLoaded = false

    init {
        viewModelScope.launch {
            for (write in writes) {
                try {
                    publicationRecoveryReady.await()
                    if (writeError == null && write.batch == writeBatch && write.generation == CreatorDataGate.generation(getApplication())) {
                        CreatorDataGate.readyTransaction(getApplication()) { write.apply(write.generation) }
                    }
                } catch (error: Throwable) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    writeError = error.message ?: "A creator edit could not be saved. Review the latest data."
                    writeBatch++ // Reject dependent queued snapshots rather than apply a stale chain.
                } finally {
                    pendingWrites--
                    if (pendingWrites == 0) {
                        try {
                            refreshCanonicalState()
                            if (weeklyAutoPlanEnabled && writeError == null) syncWeeklyScheduleInternal()
                            if (writeError == null) CreatorCloudSyncWorker.enqueueSoon(getApplication())
                        } catch (error: Throwable) {
                            if (error is kotlinx.coroutines.CancellationException) throw error
                            writeError = error.message ?: "Could not reload saved creator data"
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            try {
                CreatorDataGate.readyTransaction(getApplication()) {
                    publicationRecovery.recoverAll()
                    rewardBackfillStore.runOnce(
                        rewardStore = rewardStore,
                        tasks = store.load(),
                        ideas = ideaStore.load(),
                        checkpoints = postPublishStore.load(),
                    )
                    publicationRecovery.recoverAll()
                }
                publicationRecoveryReady.complete(Unit)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                writeError = error.message ?: "Publication recovery needs attention. Your saved data was retained."
                // Keep the queue locked by writeError, but allow an explicit recovery retry.
                publicationRecoveryReady.complete(Unit)
            }
        }

        viewModelScope.launch {
            val slots = weeklyStore.loadOrSeed()
            if (pendingWrites == 0) {
                optimisticWeekly = slots
                weeklySlots.clear()
                weeklySlots.addAll(slots)
            }
            weeklyLoaded = true
            if (tasksLoaded) {
                if (weeklyAutoPlanEnabled) syncWeeklyScheduleInternal()
            }
        }

        viewModelScope.launch {
            ideaStore.ideasFlow.collectLatest { saved ->
                if (pendingWrites == 0) {
                    applyIdeaSnapshot(saved)
                }
            }
        }

        viewModelScope.launch {
            postPublishStore.checkpointsFlow.collectLatest { saved ->
                postPublishCheckpoints.clear()
                postPublishCheckpoints.addAll(saved.sortedWith(compareBy<PostPublishCheckpoint> { it.status != PostPublishCheckpointStatus.PENDING }.thenBy { it.dueAtMillis }))
            }
        }

        viewModelScope.launch {
            rewardStore.ledgerFlow.collectLatest { saved ->
                rewardLedger.clear()
                rewardLedger.addAll(saved.sortedByDescending { it.occurredAtMillis })
            }
        }

        viewModelScope.launch {
            store.tasksFlow.collectLatest { saved ->
                publicationRecoveryReady.await()
                if (pendingWrites > 0 || writeError != null) return@collectLatest
                val cleaned = saved.filterNot {
                    V230LegacyStarterProjectPolicy.isUntouchedDemo(it) ||
                        // Legacy weekly template IDs may still belong to genuine creator projects.
                        // Keep those projects; only retire the old template definitions.
                        CreatorPostPublishEngine.isLegacyTask(it)
                }.map(ProjectPulseEngine::repairFalseSurfaceCompletion)
                if (cleaned != saved) {
                    // Re-evaluate against current storage. A stale collector must not replace newer data.
                    store.mutate { current ->
                        current.filterNot {
                            V230LegacyStarterProjectPolicy.isUntouchedDemo(it) ||
                                // Legacy weekly template IDs may still belong to genuine creator projects.
                        // Keep those projects; only retire the old template definitions.
                                CreatorPostPublishEngine.isLegacyTask(it)
                        }.map(ProjectPulseEngine::repairFalseSurfaceCompletion)
                    }
                    val legacy = saved.filter(CreatorPostPublishEngine::isLegacyTask)
                    if (legacy.isNotEmpty()) postPublishStore.migrateLegacy(legacy)
                    return@collectLatest
                }
                optimisticTasks = cleaned
                tasks.clear(); tasks.addAll(cleaned)
                reconcileSnapshot(cleaned)
                tasksLoaded = true
                if (weeklyLoaded && pendingWrites == 0 && writeError == null) {
                    if (weeklyAutoPlanEnabled) syncWeeklyScheduleInternal()
                }
            }
        }
    }

    fun addTask(title: String, platform: String, contentType: String, dueLabel: String) {
        addTask(
            title = title,
            platform = platform,
            contentType = contentType,
            dueLabel = dueLabel,
            reminderEnabled = false,
            reminderAtMillis = 0L,
            priority = TaskPriority.IMPORTANT,
            notes = "",
            smartEscalationEnabled = false,
        )
    }

    fun addTask(
        title: String,
        platform: String,
        contentType: String,
        dueLabel: String,
        reminderEnabled: Boolean,
        reminderAtMillis: Long,
        priority: TaskPriority,
        notes: String,
        alertType: ReminderAlertType = ReminderAlertType.NOTIFICATION,
        alarmSoundUri: String = "",
        voiceEnabled: Boolean = false,
        smartEscalationEnabled: Boolean = false,
    ) {
        val mode = legacyMode(reminderEnabled, alertType, voiceEnabled, smartEscalationEnabled)
        val defaults = settingsStore.snapshot()
        saveTaskConfiguration(
            id = null,
            title = title,
            platform = platform,
            contentType = contentType,
            dueLabel = dueLabel,
            dueAtMillis = reminderAtMillis,
            reminderMode = mode,
            reminderAtMillis = reminderAtMillis,
            priority = priority,
            notes = notes,
            alarmSoundUri = alarmSoundUri,
            voicePersona = defaults.defaultVoicePersona,
            voiceRepeatCount = 3,
            voiceRepeatIntervalSeconds = 10,
            alarmTimeoutSeconds = defaults.defaultAlarmTimeoutSeconds,
            deliveryPreference = deliveryPreferenceFor(mode),
        )
    }

    fun saveTaskConfiguration(
        id: String?,
        title: String,
        platform: String,
        contentType: String,
        contentDna: CreatorContentDna = CreatorContentDna(),
        dueLabel: String,
        dueAtMillis: Long,
        reminderMode: ReminderMode,
        reminderAtMillis: Long,
        priority: TaskPriority,
        notes: String,
        alarmSoundUri: String,
        voicePersona: VoicePersona,
        voiceRepeatCount: Int,
        voiceRepeatIntervalSeconds: Int,
        alarmTimeoutSeconds: Int,
        snoozeMinutes: Int = 0,
        autoRetryEnabled: Boolean = false,
        autoRetryMinutes: Int = 5,
        autoRetryMaxAttempts: Int = 2,
        attentionPlan: ProjectAttentionPlan = ProjectAttentionPlan.CUSTOM,
        deliveryPreference: ReminderDeliveryPreference = ReminderDeliveryPreference.AUTO,
    ): String? {
        if (writeError != null || title.isBlank()) return null
        val normalizedDna = contentDna.normalized()
        val projectPlatform = normalizedDna.platform.ifBlank { platform }
        val projectFormat = normalizedDna.deliveryFormat.ifBlank { contentType }
        val storedDna = if (normalizedDna.isEmpty) CreatorContentDna() else normalizedDna.copy(
            platform = projectPlatform,
            deliveryFormat = projectFormat,
            inferredFromLegacy = false,
        ).normalized()
        val enabled = reminderMode != ReminderMode.NONE
        val normalizedReminderAt = if (enabled) reminderAtMillis else 0L
        val internalAlertType = if (reminderMode == ReminderMode.ALARM || reminderMode == ReminderMode.SMART)
            ReminderAlertType.ALARM else ReminderAlertType.NOTIFICATION
        val internalVoice = reminderMode == ReminderMode.VOICE || reminderMode == ReminderMode.SMART
        val internalSmart = reminderMode == ReminderMode.SMART

        if (id == null) {
            val baseTask = CreatorTask(
                id = UUID.randomUUID().toString(),
                title = title.trim(),
                platform = projectPlatform,
                contentType = projectFormat,
                contentDna = storedDna,
                dueLabel = dueLabel.ifBlank { "Today" },
                dueAtMillis = dueAtMillis,
                status = TaskStatus.PLANNED,
                progress = 0,
                workflowStageIndex = 0,
                reminderEnabled = enabled,
                reminderAtMillis = normalizedReminderAt,
                priority = priority,
                notes = notes.trim(),
                alertType = internalAlertType,
                alarmSoundUri = alarmSoundUri,
                voiceEnabled = internalVoice,
                smartEscalationEnabled = internalSmart,
                reminderMode = reminderMode,
                deliveryPreference = deliveryPreference,
                voicePersona = voicePersona,
                voiceRepeatCount = V403VoiceRepeatPolicy.count(voiceRepeatCount),
                voiceRepeatIntervalSeconds = voiceRepeatIntervalSeconds.coerceIn(5, 60),
                alarmTimeoutSeconds = alarmTimeoutSeconds.coerceIn(30, 300),
                snoozeMinutes = snoozeMinutes.takeIf { it in setOf(5, 10, 15, 30) } ?: 0,
                autoRetryEnabled = autoRetryEnabled,
                autoRetryMinutes = autoRetryMinutes.takeIf { it in setOf(5, 10, 15, 30) } ?: 5,
                autoRetryMaxAttempts = autoRetryMaxAttempts.coerceIn(1, 3),
                autoStageReminder = false,
                origin = CreatorTaskOrigin.MANUAL,
                attentionPlan = if (enabled) ProjectAttentionPlan.CUSTOM else ProjectAttentionPlan.OFF,
            )
            val task = ProjectPulseEngine.applyAttentionPlan(baseTask, attentionPlan)
            if (task.reminderMode == ReminderMode.SMART) putSmartConfig(task)
            tasks.add(0, task)
            persist(committedProjectId = task.id)
            return task.id
        }

        val index = tasks.indexOfFirst { it.id == id }
        if (index == -1) return null
        val current = tasks[index]
        val formatChanged = current.platform != projectPlatform || current.contentType != projectFormat
        val newTemplate = CreatorWorkflowEngine.templateFor(projectPlatform, projectFormat)
        val nextStageIndex = if (formatChanged) {
            CreatorWorkflowEngine.stageIndexFromProgress(current.progress, newTemplate.stages.size)
        } else {
            CreatorWorkflowEngine.stageIndex(current).coerceIn(0, newTemplate.stages.lastIndex)
        }
        val nextProgress = if (!formatChanged) current.progress
        else if (current.status == TaskStatus.DONE) 100
        else CreatorWorkflowEngine.progressForStage(nextStageIndex, newTemplate.stages.size)

        // Evaluate the creator's intent before touching live reminder state. In particular,
        // title/notes edits must not clear a snooze, working pause or acknowledged checkpoint.
        val requested = current.copy(
            title = title.trim(),
            platform = projectPlatform,
            contentType = projectFormat,
            contentDna = storedDna,
            dueLabel = if (dueAtMillis == current.dueAtMillis) current.dueLabel else dueLabel.ifBlank { current.dueLabel },
            dueAtMillis = dueAtMillis,
            progress = nextProgress,
            workflowStageIndex = nextStageIndex,
            reminderEnabled = enabled,
            reminderAtMillis = normalizedReminderAt,
            priority = priority,
            notes = notes.trim(),
            alertType = internalAlertType,
            alarmSoundUri = alarmSoundUri,
            voiceEnabled = internalVoice,
            smartEscalationEnabled = internalSmart,
            reminderMode = reminderMode,
            deliveryPreference = deliveryPreference,
            voicePersona = voicePersona,
            voiceRepeatCount = V403VoiceRepeatPolicy.count(voiceRepeatCount),
            voiceRepeatIntervalSeconds = voiceRepeatIntervalSeconds.coerceIn(5, 60),
            alarmTimeoutSeconds = alarmTimeoutSeconds.coerceIn(30, 300),
            snoozeMinutes = snoozeMinutes.takeIf { it in setOf(5, 10, 15, 30) } ?: 0,
            autoRetryEnabled = autoRetryEnabled,
            autoRetryMinutes = autoRetryMinutes.takeIf { it in setOf(5, 10, 15, 30) } ?: 5,
            autoRetryMaxAttempts = autoRetryMaxAttempts.coerceIn(1, 3),
            attentionPlan = attentionPlan,
        )
        val refreshReminders = V171ProjectEditSafety.remindersNeedRefresh(current, requested, formatChanged)
        val configured = requested.copy(
            reminderEnabled = if (refreshReminders) enabled else current.reminderEnabled,
            reminderAtMillis = if (refreshReminders) normalizedReminderAt else current.reminderAtMillis,
            alertType = if (refreshReminders) internalAlertType else current.alertType,
            voiceEnabled = if (refreshReminders) internalVoice else current.voiceEnabled,
            smartEscalationEnabled = if (refreshReminders) internalSmart else current.smartEscalationEnabled,
            reminderMode = if (refreshReminders) reminderMode else current.reminderMode,
            snoozeCount = if (refreshReminders) 0 else current.snoozeCount,
            workingUntilMillis = if (refreshReminders) 0L else current.workingUntilMillis,
            autoStageReminder = if (refreshReminders) false else current.autoStageReminder,
            attentionPlan = if (refreshReminders) {
                if (enabled) ProjectAttentionPlan.CUSTOM else ProjectAttentionPlan.OFF
            } else current.attentionPlan,
            pulseManagedReminder = if (refreshReminders) false else current.pulseManagedReminder,
            acknowledgedCheckpointStageId = if (refreshReminders) "" else current.acknowledgedCheckpointStageId,
            acknowledgedCheckpointDueAtMillis = if (refreshReminders) 0L else current.acknowledgedCheckpointDueAtMillis,
            checkpointStageId = if (refreshReminders) "" else current.checkpointStageId,
            checkpointAtMillis = if (refreshReminders) 0L else current.checkpointAtMillis,
        )
        val updated = if (refreshReminders) ProjectPulseEngine.applyAttentionPlan(configured, attentionPlan) else configured
        if (refreshReminders && updated.reminderMode == ReminderMode.SMART) putSmartConfig(updated)
        tasks[index] = updated
        persist(committedProjectId = updated.id)
        return updated.id
    }

    fun setReminder(
        id: String,
        reminderAtMillis: Long,
        priority: TaskPriority,
        notes: String,
        alertType: ReminderAlertType = ReminderAlertType.NOTIFICATION,
        alarmSoundUri: String = "",
        voiceEnabled: Boolean = false,
        smartEscalationEnabled: Boolean = false,
    ) = updateTask(id) { task ->
        val mode = legacyMode(true, alertType, voiceEnabled, smartEscalationEnabled)
        val updated = task.copy(
            reminderEnabled = true,
            reminderAtMillis = reminderAtMillis,
            priority = priority,
            notes = notes.trim(),
            alertType = if (mode == ReminderMode.ALARM || mode == ReminderMode.SMART) ReminderAlertType.ALARM else ReminderAlertType.NOTIFICATION,
            alarmSoundUri = alarmSoundUri,
            voiceEnabled = mode == ReminderMode.VOICE || mode == ReminderMode.SMART,
            smartEscalationEnabled = mode == ReminderMode.SMART,
            snoozeCount = 0,
            workingUntilMillis = 0L,
            reminderMode = mode,
            deliveryPreference = deliveryPreferenceFor(mode),
            attentionPlan = ProjectAttentionPlan.CUSTOM,
            pulseManagedReminder = false,
            acknowledgedCheckpointStageId = "",
            acknowledgedCheckpointDueAtMillis = 0L,
            checkpointStageId = "",
            checkpointAtMillis = 0L,
            autoStageReminder = false,
        )
        val managed = ProjectPulseEngine.applyAttentionPlan(updated, ProjectAttentionPlan.CUSTOM)
        scheduleTask(managed)
        managed
    }

    /**
     * All Reminder Center actions mutate only the reminder schedule, never project
     * progress, publication evidence, or completion state. A stale UI card is
     * rejected inside the serialized write after reading the authoritative task.
     */
    fun snoozeReminderFromCenter(id: String, expectedFingerprint: String, minutes: Int) = updateTask(id) { task ->
        val now = System.currentTimeMillis()
        if (!ReminderCenterPolicy.canChange(task, expectedFingerprint, now)) return@updateTask task
        val at = ReminderCenterPolicy.nextSnoozeAt(task, now, minutes) ?: return@updateTask task
        if (!ReminderCenterPolicy.validTargetWindow(task, now, at, smartConfigStore.get(task)))
            return@updateTask task
        val updated = ReminderActionSafety.snooze(task, at, now)
        if (updated != task) {
            cancelTaskAlerts(task.id)
            scheduleTask(updated)
        }
        updated
    }

    fun pauseReminderFromCenter(id: String, expectedFingerprint: String) = updateTask(id) { task ->
        val now = System.currentTimeMillis()
        if (!ReminderCenterPolicy.canChange(task, expectedFingerprint, now) ||
            !ReminderCenterPolicy.canPause(task, now)) return@updateTask task
        val until = now + ReminderCenterPolicy.PAUSE_MINUTES * 60_000L
        if (!ReminderCenterPolicy.validTargetWindow(task, now, until, smartConfigStore.get(task)))
            return@updateTask task
        val updated = ReminderActionSafety.pause(task, until, now)
        if (updated != task) {
            cancelTaskAlerts(task.id)
            scheduleTask(updated)
        }
        updated
    }

    fun rescheduleReminderFromCenter(id: String, expectedFingerprint: String, atMillis: Long) = updateTask(id) { task ->
        val now = System.currentTimeMillis()
        if (!ReminderCenterPolicy.canChange(task, expectedFingerprint, now) ||
            !ReminderCenterPolicy.validRescheduleAt(task, atMillis, now) ||
            !ReminderCenterPolicy.validTargetWindow(task, now, atMillis, smartConfigStore.get(task)))
            return@updateTask task
        val updated = if (ProjectPulseEngine.isStageCheckIn(task)) {
            ProjectPulseEngine.afterSnooze(ProjectPulseEngine.ensureStageManaged(task), atMillis, now)
                .copy(snoozeCount = 0, workingUntilMillis = 0L, autoStageReminder = false)
        } else task.copy(
            reminderEnabled = true,
            reminderAtMillis = atMillis,
            checkpointAtMillis = if (task.pulseManagedReminder) atMillis else task.checkpointAtMillis,
            snoozeCount = 0,
            workingUntilMillis = 0L,
            autoStageReminder = false,
        )
        if (updated != task) {
            cancelTaskAlerts(task.id)
            scheduleTask(updated)
        }
        updated
    }

    fun cancelReminder(id: String) = updateTask(id) { task ->
        cancelTaskAlerts(task.id)
        task.copy(
            reminderEnabled = false,
            reminderAtMillis = 0L,
            smartEscalationEnabled = false,
            voiceEnabled = false,
            snoozeCount = 0,
            workingUntilMillis = 0L,
            reminderMode = ReminderMode.NONE,
            attentionPlan = ProjectAttentionPlan.OFF,
            pulseManagedReminder = false,
            checkpointStageId = "",
            checkpointAtMillis = 0L,
            autoStageReminder = false,
        )
    }

    fun startTask(id: String) = updateTask(id) { task ->
        val isSmart = task.reminderMode == ReminderMode.SMART || task.smartEscalationEnabled
        val template = CreatorWorkflowEngine.templateFor(task)
        val stageIndex = CreatorWorkflowEngine.stageIndex(task)
        val started = task.copy(
            status = TaskStatus.WORKING,
            workflowStageIndex = stageIndex,
            progress = CreatorWorkflowEngine.progressForStage(stageIndex, template.stages.size),
            workingUntilMillis = if ((isSmart || task.pulseManagedReminder) && task.reminderEnabled)
                System.currentTimeMillis() + ReminderConstants.WORKING_QUIET_MINUTES * 60_000L
            else task.workingUntilMillis,
        )
        val updated = if (started.pulseManagedReminder) ProjectPulseEngine.refreshManagedReminder(started) else started
        scheduleTask(updated)
        updated
    }

    /**
     * Retained for old integrations; fails closed without a stage/revision approval.
     * Modern UI must supply an identity-checked explicit creator confirmation.
     */
    @Deprecated("Use advanceWorkflow(id, expectedStageId, expectedWorkspaceRevision) after explicit approval")
    fun advanceTask(id: String) = advanceWorkflow(id)

    fun advanceWorkflow(
        id: String,
        expectedStageId: String? = null,
        expectedWorkspaceRevision: Long? = null,
    ) {
        var stageReward: CreatorRewardLedgerEntry? = null
        updateTask(id, transform = { task ->
            check(!expectedStageId.isNullOrBlank() && expectedWorkspaceRevision != null) {
                "Confirm the current stage before advancing. Your project was not changed."
            }
            val now = System.currentTimeMillis()
            val stage = CreatorWorkflowEngine.currentStage(task)
            // A new stage cannot be inadvertently advanced by a stale button
            // or a second tap: the loaded stage and workspace revision must match.
            val advanced = CreatorWorkflowTransitionPolicy.approveAndAdvance(
                task, expectedStageId, expectedWorkspaceRevision, now,
            )
            stageReward = CreatorRewardEngine.stageCompleted(id, stage.id, stage.label, now)
            val updated = ProjectPulseEngine.afterWorkflowStageChanged(task, advanced, now)
            if (updated.status == TaskStatus.DONE) {
                cancelTaskAlerts(task.id)
                updated
            } else {
                val nextIndex = CreatorWorkflowEngine.stageIndex(updated)
                val scheduled = if (updated.pulseManagedReminder) updated
                else applyAutoStageReminder(updated, nextIndex)
                if (scheduled.reminderMode == ReminderMode.SMART) putSmartConfig(scheduled)
                scheduleTask(scheduled)
                scheduled
            }
        }, recoveryStage = { _, _ -> stageReward }, recoverPublication = true)
    }

    fun moveWorkflowBack(id: String) = updateTask(id) { task ->
        if (task.status == TaskStatus.DONE) return@updateTask task
        val now = System.currentTimeMillis()
        val template = CreatorWorkflowEngine.templateFor(task)
        val currentIndex = CreatorWorkflowEngine.stageIndex(task)
        val previous = (currentIndex - 1).coerceAtLeast(0)
        val moved = task.copy(
            status = TaskStatus.WORKING,
            workflowStageIndex = previous,
            progress = CreatorWorkflowEngine.progressForStage(previous, template.stages.size),
            workingUntilMillis = 0L,
        )
        var updated = if (ProjectPulseEngine.isStageCheckIn(task))
            ProjectPulseEngine.afterWorkflowStageChanged(task, moved, now)
        else applyAutoStageReminder(moved, previous)
        if (updated.reminderMode == ReminderMode.SMART) putSmartConfig(updated)
        scheduleTask(updated)
        updated
    }

    /** Finishing a project does not assert that it was published. */
    fun completeTask(id: String) = updateTask(id) { task ->
        if (task.status == TaskStatus.DONE) return@updateTask task
        cancelTaskAlerts(task.id)
        CreatorPublicationEngine.finish(task, System.currentTimeMillis())
    }

    /** Record publication independently of the remaining stages, without a duplicate reward. */
    fun markPublished(id: String, atMillis: Long = System.currentTimeMillis(), url: String = "") =
        correctPublication(id, atMillis, url)

    fun correctPublication(id: String, atMillis: Long, url: String = "") {
        updateTask(id, transform = { task ->
            CreatorPublicationEngine.correct(task, atMillis, url)
        }, recoverPublication = true)
    }

    fun skipTask(id: String) = updateTask(id) { task ->
        cancelTaskAlerts(task.id)
        task.copy(
            status = TaskStatus.SKIPPED,
            reminderEnabled = false,
            smartEscalationEnabled = false,
            voiceEnabled = false,
            reminderMode = ReminderMode.NONE,
            attentionPlan = ProjectAttentionPlan.OFF,
            pulseManagedReminder = false,
            checkpointStageId = "",
            checkpointAtMillis = 0L,
            workingUntilMillis = 0L,
            autoStageReminder = false,
        )
    }

    fun publishLate(id: String, delayMinutes: Int = 30) = updateTask(id) { task ->
        val now = System.currentTimeMillis()
        val due = now + delayMinutes.coerceIn(10, 180) * 60_000L
        val moved = task.copy(
            dueAtMillis = due,
            dueLabel = WeeklyScheduleEngine.dueLabel(due),
            reminderAtMillis = if (!task.pulseManagedReminder && task.reminderEnabled && task.reminderMode != ReminderMode.NONE) due else task.reminderAtMillis,
            snoozeCount = 0,
            workingUntilMillis = 0L,
            autoStageReminder = false,
        )
        val updated = if (moved.pulseManagedReminder) ProjectPulseEngine.refreshManagedReminder(moved) else moved
        if (updated.reminderMode == ReminderMode.SMART) putSmartConfig(updated)
        scheduleTask(updated)
        updated
    }

    fun rescheduleDeadline(id: String, atMillis: Long) = updateTask(id) { task ->
        if (atMillis <= System.currentTimeMillis()) return@updateTask task
        val rescheduled = task.copy(
            dueAtMillis = atMillis,
            dueLabel = WeeklyScheduleEngine.dueLabel(atMillis),
            reminderAtMillis = if (!task.pulseManagedReminder && task.reminderEnabled && task.reminderMode != ReminderMode.NONE) atMillis else task.reminderAtMillis,
            snoozeCount = 0,
            workingUntilMillis = 0L,
            autoStageReminder = false,
        )
        val updated = if (rescheduled.pulseManagedReminder) ProjectPulseEngine.refreshManagedReminder(rescheduled) else rescheduled
        if (updated.reminderMode == ReminderMode.SMART) putSmartConfig(updated)
        scheduleTask(updated)
        updated
    }

    /** Remove alert configuration only. Project/task data remains intact. */
    fun cancelReminders(ids: Set<String>) {
        if (ids.isEmpty()) return
        var changed = false
        tasks.indices.forEach { index ->
            val task = tasks[index]
            if (task.id in ids && task.reminderEnabled) {
                tasks[index] = task.copy(
                    reminderEnabled = false,
                    reminderAtMillis = 0L,
                    smartEscalationEnabled = false,
                    voiceEnabled = false,
                    snoozeCount = 0,
                    workingUntilMillis = 0L,
                    reminderMode = ReminderMode.NONE,
                    attentionPlan = ProjectAttentionPlan.OFF,
                    pulseManagedReminder = false,
                    checkpointStageId = "",
                    checkpointAtMillis = 0L,
                    autoStageReminder = false,
                )
                changed = true
            }
        }
        if (changed) persist()
    }

    fun archiveTasks(ids: Set<String>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        var changed = false
        tasks.indices.forEach { index ->
            val task = tasks[index]
            if (task.id in ids && task.status == TaskStatus.DONE && task.archivedAtMillis <= 0L) {
                tasks[index] = task.copy(archivedAtMillis = now)
                changed = true
            }
        }
        if (changed) persist()
    }

    fun archiveTask(id: String) = archiveTasks(setOf(id))

    fun unarchiveTask(id: String) = updateTask(id) { task ->
        task.copy(archivedAtMillis = 0L)
    }

    /**
     * Manual/release/idea projects are hard-deleted. A weekly occurrence is retained as a hidden
     * tombstone (SKIPPED + archivedAtMillis=-1) so the weekly engine cannot immediately recreate
     * the same occurrence after the creator deliberately deletes it.
     */
    fun deleteTasks(ids: Set<String>) {
        if (ids.isEmpty() || ids.size > 500 || !tasksLoaded || writeError != null) return
        if (V382RecoveryEvidenceGuard.blocksNewOperations(getApplication<Application>())) {
            // Do not invalidate earlier queued saves just because a new delete was refused.
            if (pendingWrites == 0) writeError = "Resolve pending recovery before deleting projects."
            return
        }
        val reviewed = tasks.filter { it.id in ids && it.archivedAtMillis >= 0L }
        if (reviewed.size != ids.size || reviewed.map { it.id }.toSet() != ids) {
            if (pendingWrites == 0) writeError = "A selected project is missing or already removed. Reload before deleting."
            return
        }
        val remaining = V391ReviewedCreatorDeletionPolicy.desired(tasks.toList(), ids)
        tasks.clear()
        tasks.addAll(remaining)
        // Sidecar cleanup belongs to the same guarded queue item, AFTER the
        // canonical task removal. It must never run for a rejected task save.
        persist(reviewedProjectDeletion = reviewed)
    }

    fun deleteTask(id: String) = deleteTasks(setOf(id))

    /** Quick Capture closes only after the vault has accepted the original text/audio. */
    suspend fun captureQuickIdea(idea: CreatorIdea, generation: Long): String? {
        publicationRecoveryReady.await()
        if (writeError != null || pendingWrites != 0 || idea.title.isBlank()) return null
        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CreatorDataGate.readyTransaction(getApplication()) {
                CreatorDataGate.checkGeneration(getApplication(), generation)
                val existing = ideaStore.load().firstOrNull { it.id == idea.id }
                if (existing != null) {
                    check(!existing.isTrashed && existing.title == idea.title.trim() &&
                        existing.notes == idea.notes.trim() && existing.audioLocalPath == idea.audioLocalPath) {
                        "This idea was already saved with different details. Open Idea Vault to review it."
                    }
                    existing
                } else ideaStore.capture(idea, generation)
            }
        }
        CreatorDataGate.checkGeneration(getApplication(), generation)
        if (pendingWrites == 0) refreshCanonicalState()
        if (saved.title.length >= 3) recordReward(CreatorRewardEngine.ideaDailyCapture(saved.id, saved.createdAtMillis))
        if (IdeaReminderPolicy.isActionable(saved)) ideaReminderScheduler.reconcile()
        CreatorCloudSyncWorker.enqueueSoon(getApplication())
        return saved.id
    }

    internal suspend fun saveExistingIdeaDurably(base: CreatorIdea, draft: CreatorIdea, generation: Long): Boolean {
        publicationRecoveryReady.await()
        if (writeError != null || pendingWrites != 0 || base.id != draft.id || draft.title.isBlank()) return false
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CreatorDataGate.readyTransaction(getApplication()) {
                CreatorDataGate.checkGeneration(getApplication(), generation)
                ideaStore.mutate { rows ->
                    val live = rows.firstOrNull { it.id == base.id }
                    check(live != null && !live.isTrashed && live == base) {
                        "This idea changed. Your edit draft is kept; reopen the latest idea."
                    }
                    val normalized = IdeaReminderPolicy.normalize(live.copy(
                        title = draft.title.trim(), notes = draft.notes.trim(), topic = draft.topic.trim(),
                        category = draft.category, potential = draft.potential,
                        status = if (live.projectTaskId.isNotBlank()) live.status else draft.status,
                        platformHint = draft.platformHint, formatHint = draft.formatHint,
                        reminderAtMillis = draft.reminderAtMillis, reminderCadence = draft.reminderCadence,
                        updatedAtMillis = maxOf(System.currentTimeMillis(), live.updatedAtMillis + 1),
                    ))
                    rows.map { if (it.id == live.id) normalized else it }
                }
            }
        }
        CreatorDataGate.checkGeneration(getApplication(), generation)
        if (pendingWrites == 0) refreshCanonicalState()
        ideaReminderScheduler.reconcile()
        CreatorCloudSyncWorker.enqueueSoon(getApplication())
        return true
    }

    fun saveIdea(idea: CreatorIdea): String? {
        if (writeError != null || idea.title.isBlank()) return null
        val now = System.currentTimeMillis()
        // A stale editor must not silently resurrect an item in Recently Deleted.
        if (idea.isTrashed || deletedIdeas.any { it.id == idea.id }) return null
        val isNewIdea = idea.id.isBlank() || ideas.none { it.id == idea.id }
        val normalized = IdeaReminderPolicy.normalize(
            idea.copy(
                id = idea.id.ifBlank { UUID.randomUUID().toString() },
                title = idea.title.trim(),
                topic = idea.topic.trim(),
                notes = idea.notes.trim(),
                updatedAtMillis = now,
                createdAtMillis = idea.createdAtMillis.takeIf { it > 0L } ?: now,
            ),
            now = now,
        )
        val index = ideas.indexOfFirst { it.id == normalized.id }
        if (index >= 0) ideas[index] = normalized else ideas.add(0, normalized)
        persistIdeas()
        if (isNewIdea && normalized.title.length >= 3) {
            recordReward(CreatorRewardEngine.ideaDailyCapture(normalized.id, now))
        }
        return normalized.id
    }

    /** Move to Recently Deleted; never delete an original recording or linked project. */
    fun deleteIdea(id: String) {
        if (writeError != null) return
        val record = ideas.firstOrNull { it.id == id } ?: return
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        ideas.removeAll { it.id == id }
        deletedIdeas.add(0, record.copy(
            trashedAtMillis = now,
            reminderAtMillis = 0L,
            reminderCadence = IdeaReminderCadence.ONCE,
            updatedAtMillis = now,
        ))
        persistIdeas()
    }

    /** Restores the exact idea, original voice path and prior project link. */
    fun restoreIdea(id: String) {
        if (writeError != null) return
        val record = deletedIdeas.firstOrNull { it.id == id } ?: return
        if (ideas.any { it.id == id }) return
        deletedIdeas.removeAll { it.id == id }
        ideas.add(0, record.copy(trashedAtMillis = 0L, updatedAtMillis = System.currentTimeMillis()))
        persistIdeas()
    }

    fun archiveIdea(id: String) {
        val index = ideas.indexOfFirst { it.id == id }
        if (index == -1) return
        ideas[index] = ideas[index].copy(
            status = IdeaStatus.ARCHIVED,
            reminderAtMillis = 0L,
            reminderCadence = IdeaReminderCadence.ONCE,
            updatedAtMillis = System.currentTimeMillis(),
        )
        persistIdeas()
    }

    internal suspend fun convertIdeaToProject(request: IdeaProjectConversionRequest): String? {
        publicationRecoveryReady.await()
        if (writeError != null || pendingWrites != 0) return null
        val projectId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            IdeaProjectConversion(getApplication()).convert(request)
        }
        CreatorDataGate.checkGeneration(getApplication(), request.generation)
        if (pendingWrites == 0) refreshCanonicalState()
        ideaReminderScheduler.reconcile()
        CreatorCloudSyncWorker.enqueueSoon(getApplication())
        return projectId
    }

    fun createReleaseBurst(request: ReleaseBurstRequest): ReleaseLaunchResult {
        if (request.topic.isBlank()) return ReleaseLaunchResult(0, false)
        val batchId = "release-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val created = mutableListOf<CreatorTask>()
        val defaults = settingsStore.snapshot()

        ReleaseDayEngine.specs(request).forEach { spec ->
            val due = now + spec.dueOffsetMinutes * 60_000L
            val template = CreatorWorkflowEngine.templateFor(spec.platform, spec.contentType)
            val stageIndex = spec.startStageIndex.coerceIn(0, template.stages.lastIndex)
            val requestedMode = spec.reminderMode
            val smartRequired = SmartEscalationPolicy.requiredWindowMinutes(spec.priority, SmartEscalationConfigStore.DEFAULT)
            val canFitSmart = spec.priority == TaskPriority.NORMAL || due - now > (smartRequired + 1) * 60_000L
            val mode = if (requestedMode == ReminderMode.SMART && !canFitSmart) ReminderMode.ALARM else requestedMode
            val reminderAt = if (mode == ReminderMode.SMART && smartRequired > 0) due - smartRequired * 60_000L else due
            val task = CreatorTask(
                id = UUID.randomUUID().toString(),
                title = "${request.topic} · ${spec.label}",
                platform = spec.platform,
                contentType = spec.contentType,
                dueLabel = WeeklyScheduleEngine.dueLabel(due),
                dueAtMillis = due,
                status = TaskStatus.PLANNED,
                progress = CreatorWorkflowEngine.progressForStage(stageIndex, template.stages.size),
                workflowStageIndex = stageIndex,
                reminderEnabled = mode != ReminderMode.NONE,
                reminderAtMillis = reminderAt,
                priority = spec.priority,
                notes = buildString {
                    append("Release Day · ${ReleaseDayEngine.eventLabel(request.eventType)}")
                    if (request.details.isNotBlank()) append("\n${request.details.trim()}")
                },
                alertType = if (mode == ReminderMode.ALARM || mode == ReminderMode.SMART) ReminderAlertType.ALARM else ReminderAlertType.NOTIFICATION,
                voiceEnabled = mode == ReminderMode.VOICE || mode == ReminderMode.SMART,
                smartEscalationEnabled = mode == ReminderMode.SMART,
                reminderMode = mode,
                voicePersona = defaults.defaultVoicePersona,
                voiceRepeatIntervalSeconds = 10,
                alarmTimeoutSeconds = defaults.defaultAlarmTimeoutSeconds,
                origin = CreatorTaskOrigin.RELEASE_DAY,
                sourceRefId = batchId,
            )
            if (mode == ReminderMode.SMART) putSmartConfig(task)
            created += task
        }

        created.asReversed().forEach { tasks.add(0, it) }
        if (created.isNotEmpty()) {
            persist()
        }

        var ideaSaved = false
        if (request.saveDeepDiveIdea) {
            ideas.add(
                0,
                CreatorIdea(
                    id = UUID.randomUUID().toString(),
                    title = "Deep dive · ${request.topic.trim()}",
                    topic = request.topic.trim(),
                    category = IdeaCategory.CINEMATIC_ANALYSIS,
                    status = IdeaStatus.INBOX,
                    potential = IdeaPotential.HIGH,
                    platformHint = "YouTube",
                    formatHint = "Long-form",
                    notes = buildString {
                        append("Saved from Release Day · ${ReleaseDayEngine.eventLabel(request.eventType)}")
                        if (request.details.isNotBlank()) append("\n${request.details.trim()}")
                    },
                    sourceRefId = batchId,
                )
            )
            persistIdeas()
            ideaSaved = true
        }

        return ReleaseLaunchResult(created.size, ideaSaved)
    }

    fun setWeeklyAutoPlanEnabled(enabled: Boolean) {
        weeklyAutoPlanState = enabled
        settingsStore.setWeeklyAutoPlanEnabled(enabled)
        // Disabling automatic generation is never consent to delete already-created work.
        // Generated projects remain independent snapshots; new slots are created only when enabled.
        if (enabled) syncWeeklyScheduleInternal()
    }

    fun saveWeeklySlot(slot: WeeklyScheduleSlot) {
        val normalized = slot.copy(
            id = slot.id.ifBlank { "custom-${UUID.randomUUID()}" },
            title = slot.title.trim().ifBlank { "Creator Slot" },
            hour = slot.hour.coerceIn(0, 23),
            minute = slot.minute.coerceIn(0, 59),
        )
        val index = weeklySlots.indexOfFirst { it.id == normalized.id }
        if (index >= 0) weeklySlots[index] = normalized else weeklySlots += normalized
        persistWeeklySlots()
        if (weeklyAutoPlanEnabled) syncWeeklyScheduleInternal()
    }

    fun setWeeklySlotEnabled(id: String, enabled: Boolean) {
        val index = weeklySlots.indexOfFirst { it.id == id }
        if (index == -1) return
        weeklySlots[index] = weeklySlots[index].copy(enabled = enabled)
        persistWeeklySlots()
        if (weeklyAutoPlanEnabled && enabled) syncWeeklyScheduleInternal()
    }

    fun deleteWeeklySlot(id: String) {
        weeklySlots.removeAll { it.id == id }
        persistWeeklySlots()
    }

    fun resetWeeklySchedule() {
        // Only reached after an explicit UI confirmation; existing creator-owned
        // projects are never edited or deleted by a template reset.
        val template = CreatorWeeklyPresetPolicy.previewFor(settingsStore.snapshot().creatorProfile)
        weeklySlots.clear()
        weeklySlots.addAll(template)
        persistWeeklySlots()
        if (weeklyAutoPlanEnabled) syncWeeklyScheduleInternal()
    }

    fun refreshWeeklySchedule() {
        if (weeklyAutoPlanEnabled) syncWeeklyScheduleInternal()
    }

    fun reconcileReminders() = reconcileSnapshot(tasks.toList())

    private fun ensurePostPublishCheckpoints(parent: CreatorTask) {
        if (parent.publishedAtMillis <= 0L) return
        viewModelScope.launch { postPublishStore.ensureFor(parent) }
    }

    fun completePostPublishCheckpoint(checkpointId: String) = updatePostPublishCheckpoint(checkpointId, PostPublishCheckpointStatus.DONE)

    fun skipPostPublishCheckpoint(checkpointId: String) = updatePostPublishCheckpoint(checkpointId, PostPublishCheckpointStatus.SKIPPED)

    private fun updatePostPublishCheckpoint(checkpointId: String, status: PostPublishCheckpointStatus) {
        enqueueWrite { epoch ->
            val (_, added) = publicationRecovery.updateCheckpoint(checkpointId, status, epoch)
            added.forEach(::enqueueRewardFeedback)
        }
    }

    private fun recordReward(entry: CreatorRewardLedgerEntry) {
        viewModelScope.launch {
            if (rewardStore.record(entry)) enqueueRewardFeedback(entry)
        }
    }

    private fun enqueueRewardFeedback(entry: CreatorRewardLedgerEntry) {
        if (rewardFeedbackQueue.any { it.eventKey == entry.eventKey }) return
        if (rewardFeedbackQueue.size >= 4) rewardFeedbackQueue.removeAt(0)
        rewardFeedbackQueue += entry
    }

    fun consumeRewardFeedback(eventKey: String) {
        val index = rewardFeedbackQueue.indexOfFirst { it.eventKey == eventKey }
        if (index >= 0) rewardFeedbackQueue.removeAt(index)
    }

    private fun syncWeeklyScheduleInternal() {
        if (!weeklyAutoPlanEnabled || !tasksLoaded || !weeklyLoaded || pendingWrites > 0) return
        val occurrences = WeeklyScheduleEngine.upcomingOccurrences(weeklySlots, daysAhead = CreatorAutoPlanEngine.DEFAULT_HORIZON_DAYS)
        var changed = false
        val toSchedule = mutableListOf<CreatorTask>()

        occurrences.forEach { occurrence ->
            val existingIndex = tasks.indexOfFirst { it.scheduleOccurrenceKey == occurrence.key }
            if (existingIndex == -1) {
                val created = buildScheduledTask(occurrence)
                tasks.add(0, created)
                toSchedule += created
                changed = true
            }
            // Once a weekly occurrence becomes a project, it belongs to the creator.
            // Template edits (title, day, format, priority, reminder) affect only
            // *new* occurrences, never rewrite previously generated projects.
        }

        if (changed) persist()
    }

    private fun buildScheduledTask(occurrence: ScheduleOccurrence): CreatorTask {
        val slot = occurrence.slot
        val template = CreatorWorkflowEngine.templateFor(slot.platform, slot.contentType)
        val stageIndex = WeeklyScheduleEngine.suggestedStageIndex(slot.platform, slot.contentType, occurrence.publishAtMillis)
        val progress = CreatorWorkflowEngine.progressForStage(stageIndex, template.stages.size)
        val enabled = slot.reminderMode != ReminderMode.NONE
        val internalAlert = if (slot.reminderMode == ReminderMode.ALARM || slot.reminderMode == ReminderMode.SMART) ReminderAlertType.ALARM else ReminderAlertType.NOTIFICATION
        val internalVoice = slot.reminderMode == ReminderMode.VOICE || slot.reminderMode == ReminderMode.SMART
        val internalSmart = slot.reminderMode == ReminderMode.SMART
        val defaults = settingsStore.snapshot()

        var task = CreatorTask(
            id = UUID.randomUUID().toString(),
            title = slot.title,
            platform = slot.platform,
            contentType = slot.contentType,
            dueLabel = WeeklyScheduleEngine.dueLabel(occurrence.publishAtMillis),
            dueAtMillis = occurrence.publishAtMillis,
            status = TaskStatus.PLANNED,
            progress = progress,
            workflowStageIndex = stageIndex,
            reminderEnabled = enabled,
            reminderAtMillis = 0L,
            priority = slot.priority,
            notes = "Weekly plan",
            alertType = internalAlert,
            voiceEnabled = internalVoice,
            smartEscalationEnabled = internalSmart,
            reminderMode = slot.reminderMode,
            voicePersona = defaults.defaultVoicePersona,
            voiceRepeatCount = 3,
            voiceRepeatIntervalSeconds = 10,
            alarmTimeoutSeconds = defaults.defaultAlarmTimeoutSeconds,
            scheduleSlotId = slot.id,
            scheduleOccurrenceKey = occurrence.key,
            autoStageReminder = enabled,
            origin = CreatorTaskOrigin.WEEKLY,
            sourceRefId = occurrence.key,
        )
        if (enabled) task = task.copy(reminderAtMillis = WeeklyScheduleEngine.reminderTargetForStage(task, stageIndex))
        if (task.reminderMode == ReminderMode.SMART) putSmartConfig(task)
        return task
    }

    private fun applyAutoStageReminder(task: CreatorTask, stageIndex: Int): CreatorTask {
        if (!task.autoStageReminder || task.scheduleSlotId.isBlank() || task.reminderMode == ReminderMode.NONE) return task
        return task.copy(
            reminderEnabled = true,
            reminderAtMillis = WeeklyScheduleEngine.reminderTargetForStage(task, stageIndex),
            snoozeCount = 0,
            workingUntilMillis = 0L,
        )
    }

    /** Reconciliation is recovery, not a new schedule. Boot, WorkManager and app resume share one engine. */
    private fun reconcileSnapshot(snapshot: List<CreatorTask>) {
        val now = System.currentTimeMillis()
        snapshot.forEach { task ->
            ReminderRecoveryEngine.reconcileTask(getApplication<Application>(), task, now)
        }
    }

    /** Intentional creator/project changes start a fresh schedule and therefore clear old Smart state. */
    private fun deferTaskEffect(effect: () -> Unit) {
        val buffer = taskEffectBuffer.get()
        if (buffer != null) buffer.add(effect) else effect()
    }

    private fun putSmartConfig(task: CreatorTask) = deferTaskEffect {
        smartConfigStore.put(task, SmartEscalationConfigStore.DEFAULT)
    }

    private fun scheduleTask(task: CreatorTask) = deferTaskEffect { scheduleTaskNow(task) }

    private fun scheduleTaskNow(task: CreatorTask) {
        // A new owner schedule invalidates the previous optional audible
        // retry as well as its normal alarm/Smart stage.
        com.framebynavin.app.reminders.V283CreatorAutoRetry.cancel(
            getApplication<Application>(), task.id)
        scheduler.cancel(task.id)
        smartScheduler.cancel(task.id)
        com.framebynavin.app.reminders.V179ReminderFollowUps.cancel(getApplication<Application>(), task.id)
        if (!ReminderActionSafety.isActionable(task) || task.reminderAtMillis <= System.currentTimeMillis()) return
        if (task.reminderMode == ReminderMode.SMART || task.smartEscalationEnabled) {
            smartScheduler.schedule(task.copy(
                smartEscalationEnabled = true,
                alertType = ReminderAlertType.ALARM,
                voiceEnabled = true,
            ))
        } else {
            scheduler.schedule(task)
        }
    }

    private fun cancelTaskAlerts(taskId: String) = deferTaskEffect { cancelTaskAlertsNow(taskId) }

    private fun cancelTaskAlertsNow(taskId: String) {
        com.framebynavin.app.reminders.V283CreatorAutoRetry.cancel(
            getApplication<Application>(), taskId)
        scheduler.cancel(taskId)
        smartScheduler.cancel(taskId)
        com.framebynavin.app.reminders.V179ReminderFollowUps.cancel(getApplication<Application>(), taskId)
        ReminderNotifications.cancel(getApplication<Application>(), taskId)
    }

    private fun legacyMode(
        enabled: Boolean,
        alertType: ReminderAlertType,
        voiceEnabled: Boolean,
        smart: Boolean,
    ): ReminderMode = when {
        !enabled -> ReminderMode.NONE
        smart -> ReminderMode.SMART
        alertType == ReminderAlertType.ALARM -> ReminderMode.ALARM
        voiceEnabled -> ReminderMode.VOICE
        else -> ReminderMode.SIMPLE
    }

    private fun deliveryPreferenceFor(mode: ReminderMode): ReminderDeliveryPreference = when (mode) {
        ReminderMode.NONE -> ReminderDeliveryPreference.AUTO
        ReminderMode.SIMPLE -> ReminderDeliveryPreference.NOTIFICATION
        ReminderMode.VOICE -> ReminderDeliveryPreference.VOICE
        ReminderMode.ALARM -> ReminderDeliveryPreference.ALARM
        ReminderMode.SMART -> ReminderDeliveryPreference.SMART
    }

    private fun updateTask(
        id: String,
        after: suspend (CreatorTask) -> Unit = {},
        recoverPublication: Boolean = false,
        recoveryStage: (CreatorTask, CreatorTask) -> CreatorRewardLedgerEntry? = { _, _ -> null },
        transform: (CreatorTask) -> CreatorTask,
    ) {
        enqueueWrite { epoch -> CreatorDataGate.readyTransaction(getApplication()) {
            publicationRecovery.recoverPendingUnlocked()
            CreatorDataGate.checkGeneration(getApplication(), epoch)
            val before = store.load().firstOrNull { it.id == id } ?: return@readyTransaction
            val effects = mutableListOf<() -> Unit>()
            val previous = taskEffectBuffer.get()
            taskEffectBuffer.set(effects)
            val desired = try { transform(before) } finally { taskEffectBuffer.set(previous) }
            val evidence = if (recoverPublication) recoveryStage(before, desired) else null
            if (recoverPublication && desired != before) {
                publicationRecovery.begin(epoch, id, evidence, desired.workflowStageIndex, desired.completedAtMillis,
                    CreatorWorkflowEngine.stageIndex(before), desired.status.name)
            }
            val updated = store.updateTask(id, expectedGeneration = epoch) { current ->
                check(current == before) { "The project changed during its save" }
                desired
            }
            if (updated != null) {
                effects.forEach { it() }
                if (recoverPublication && desired != before) {
                    publicationRecovery.finish(epoch).forEach(::enqueueRewardFeedback)
                }
                after(updated)
            }
        } }
    }

    private fun persistWeeklySlots() {
        val base = optimisticWeekly
        val desired = weeklySlots.toList()
        optimisticWeekly = desired
        enqueueWrite { epoch -> weeklyStore.applyDelta(base, desired, epoch) }
    }

    private fun persistIdeas() {
        val base = optimisticIdeas
        val desired = ideas.toList() + deletedIdeas.toList()
        optimisticIdeas = desired
        enqueueWrite { epoch ->
            ideaStore.applyDelta(base, desired, epoch)
            ideaReminderScheduler.reconcile()
        }
    }

    private fun persist(
        committedProjectId: String? = null,
        reviewedProjectDeletion: List<CreatorTask> = emptyList(),
    ) {
        val base = optimisticTasks
        val desired = tasks.toList()
        optimisticTasks = desired
        enqueueWrite { epoch ->
            val committedSnapshot = CreatorDataGate.transaction {
            if (reviewedProjectDeletion.isNotEmpty()) {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(getApplication<Application>()))
                val live = store.load().associateBy { it.id }
                check(reviewedProjectDeletion.all { live[it.id] == it }) {
                    "A selected project changed before deletion. Review the latest saved data."
                }
            }
            val committed = store.applyDelta(base, desired, epoch, reviewedProjectDeletion)
            val before = base.associateBy { it.id }
            val after = committed.associateBy { it.id }
            (before.keys + after.keys).forEach { id ->
                val old = before[id]
                val current = after[id]
                if (old == current) return@forEach
                if (current == null || current.status == TaskStatus.DONE || current.status == TaskStatus.SKIPPED || !current.reminderEnabled) {
                    cancelTaskAlerts(id)
                } else if (old == null || old.reminderAtMillis != current.reminderAtMillis || old.reminderMode != current.reminderMode || old.reminderEnabled != current.reminderEnabled || old.status != current.status || old.checkpointStageId != current.checkpointStageId || old.dueAtMillis != current.dueAtMillis) {
                    if (current.reminderMode == ReminderMode.SMART) putSmartConfig(current)
                    scheduleTask(current)
                }
            }
            if (reviewedProjectDeletion.isNotEmpty()) {
                V390CreatorProjectDeletionCleanup(getApplication<Application>()).reconcile()
            }
            committed
            }
            // The transaction returned successfully: this is a *durable* receipt,
            // not the optimistic editor state or a generic queue-idle observation.
            committedProjectId?.let { taskId ->
                committedSnapshot.firstOrNull { it.id == taskId }?.let { saved ->
                    val nextRevision = (durableProjectSaves[taskId]?.revision ?: 0L) + 1L
                    durableProjectSaves[taskId] = DurableProjectSave(nextRevision, saved)
                }
            }
        }
    }
}
