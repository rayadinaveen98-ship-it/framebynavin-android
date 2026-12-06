@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.framebynavin.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*
import com.framebynavin.app.voice.VoiceIdeaRecording
import com.framebynavin.app.youtube.YouTubeAnalyticsStore
import com.framebynavin.app.youtube.YouTubeOpportunityEngine
import com.framebynavin.app.widget.CreatorWidgetContract
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

@Composable
internal fun V09IdeaVaultScreen(
    ideas: List<CreatorIdea>,
    deletedIdeas: List<CreatorIdea> = emptyList(),
    onClose: (() -> Unit)?,
    onSave: (CreatorIdea) -> String?,
    onDelete: (String) -> Unit,
    onRestore: (String) -> Unit = {},
    onArchive: (String) -> Unit,
    onConvert: (String, String, String, Long) -> String?,
    onConvertDurably: (suspend (IdeaProjectConversionRequest) -> String?)? = null,
    externalIdeaId: String = "",
    externalIdeaMode: String = "",
    externalLaunchNonce: Long = 0L,
    bottomNavigationClearance: androidx.compose.ui.unit.Dp = 124.dp,
    // Root route owns New Idea, above bottom nav; standalone previews can
    // still use the same Activity-owned overlay locally.
    onCreateIdeaRequested: (() -> Unit)? = null,
    // Lab UX05G: keep a stable route to the project's canonical record.
    onOpenLinkedProject: ((String) -> Unit)? = null,
    draftRefreshKey: Boolean = false,
    onResumeCaptureDraft: (() -> Unit)? = null,
    onSaveExistingDurably: (suspend (CreatorIdea, CreatorIdea, Long) -> Boolean)? = null,
    enableNotebookReader: Boolean = false,
) {
    val context = LocalContext.current
    val creatorProfile = remember { CreatorOsSettingsStore(context.applicationContext).snapshot().creatorProfile }
    val visibleCategories = remember(creatorProfile) { IdeaVaultLabels.categoriesFor(creatorProfile) }
    var query by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf<IdeaStatus?>(null) }
    var categoryFilter by rememberSaveable { mutableStateOf<IdeaCategory?>(null) }
    var captureFilter by rememberSaveable { mutableStateOf<IdeaCaptureType?>(null) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showDeleted by rememberSaveable { mutableStateOf(false) }
    var exploring by rememberSaveable { mutableStateOf(false) }
    var vaultMenu by remember { mutableStateOf(false) }
    val resumeDraft = remember(draftRefreshKey) { QuickCaptureDraftStore(context).load()?.takeIf { it.hasContent } }
    val ideaSnapshot = ideas.toList()
    val deletedSnapshot = deletedIdeas.toList()
    var deletePending by remember { mutableStateOf<CreatorIdea?>(null) }
    var conversionFailed by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CreatorIdea?>(null) }
    var readingId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var converting by remember { mutableStateOf<CreatorIdea?>(null) }
    var handledExternalNonce by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(externalLaunchNonce, externalIdeaId, ideas.size) {
        if (externalLaunchNonce == 0L || externalLaunchNonce == handledExternalNonce || externalIdeaId.isBlank()) {
            return@LaunchedEffect
        }
        val target = ideas.firstOrNull { it.id == externalIdeaId } ?: return@LaunchedEffect
        handledExternalNonce = externalLaunchNonce
        when (externalIdeaMode) {
            CreatorWidgetContract.IDEA_MODE_CONVERT -> converting = target
            else -> editing = target
        }
    }

    val opportunityReport = YouTubeAnalyticsStore.latest24HourReport
    // Idea lists are replaced after saves. Key the match/sort snapshots to the
    // actual lists rather than capturing a first-render list in remember(Unit).
    val opportunityAlerts = remember(opportunityReport, ideaSnapshot) {
        YouTubeOpportunityEngine.build(opportunityReport, ideaSnapshot)
    }
    val opportunityIdeaIds = remember(opportunityAlerts) {
        opportunityAlerts.mapNotNull { it.ideaId }.toSet()
    }
    val voiceCount = ideaSnapshot.count { it.captureType == IdeaCaptureType.VOICE }
    val activeFilterCount by remember {
        derivedStateOf {
            listOfNotNull(
                statusFilter?.takeIf { it !in setOf(IdeaStatus.INBOX, IdeaStatus.READY_TO_PRODUCE, IdeaStatus.CONVERTED) },
                categoryFilter,
                captureFilter,
            ).size
        }
    }

    val filtered by remember(ideaSnapshot, deletedSnapshot, opportunityIdeaIds) {
        derivedStateOf {
            (if (showDeleted) deletedSnapshot else ideaSnapshot).filter { idea ->
                val textMatch = query.isBlank() || listOf(idea.title, idea.topic, idea.notes, idea.transcript)
                    .any { it.contains(query, ignoreCase = true) }
                val statusMatch = when {
                    exploring -> idea.status == IdeaStatus.WORTH_EXPLORING || idea.status == IdeaStatus.RESEARCHING
                    statusFilter != null -> idea.status == statusFilter
                    else -> idea.status != IdeaStatus.ARCHIVED
                }
                val categoryMatch = categoryFilter == null || idea.category == categoryFilter
                val captureMatch = captureFilter == null || idea.captureType == captureFilter
                textMatch && (showDeleted || (statusMatch && categoryMatch && captureMatch))
            }.sortedWith(
                compareByDescending<CreatorIdea> { showDeleted && it.isTrashed }
                    .thenByDescending { if (showDeleted) it.trashedAtMillis else 0L }
                    .thenByDescending { !showDeleted && it.id in opportunityIdeaIds }
                    .thenBy { it.status == IdeaStatus.ARCHIVED }
                    .thenByDescending { it.updatedAtMillis }
            )
        }
    }

    Surface(Modifier.fillMaxSize(), color = CinemaBlack) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Outlined.ArrowBack, "Back", tint = ProjectorIvory) }
                Column(Modifier.weight(1f)) {
                    Text(if (showDeleted) "Recently Deleted" else if (statusFilter == IdeaStatus.ARCHIVED) "Archived ideas" else "Ideas", color = ProjectorIvory, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Box {
                    IconButton(onClick = { vaultMenu = true }) { Icon(Icons.Outlined.MoreVert, "Vault options", tint = ProjectorIvory) }
                    DropdownMenu(expanded = vaultMenu, onDismissRequest = { vaultMenu = false }) {
                        DropdownMenuItem(text = { Text("All ideas") }, onClick = {
                            showDeleted = false; exploring = false; statusFilter = null; query = ""; categoryFilter = null; captureFilter = null; vaultMenu = false
                        })
                        DropdownMenuItem(text = { Text("Archived ideas") }, onClick = {
                            showDeleted = false; exploring = false; statusFilter = IdeaStatus.ARCHIVED; query = ""; categoryFilter = null; captureFilter = null; vaultMenu = false
                        })
                        DropdownMenuItem(text = { Text("Recently Deleted") }, onClick = {
                            showDeleted = true; exploring = false; statusFilter = null; query = ""; categoryFilter = null; captureFilter = null; vaultMenu = false
                        })
                    }
                }
                IconButton(onClick = { onCreateIdeaRequested?.invoke() ?: run { creating = true } }) {
                    Icon(Icons.Outlined.Add, "New idea", tint = ProjectorIvory)
                }
            }

            if (!showDeleted && resumeDraft != null && onResumeCaptureDraft != null) {
                Surface(onClick = onResumeCaptureDraft,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).testTag("p6-vault-resume-draft"),
                    color = CinemaSurface, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CinemaLine)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("UNFINISHED DRAFT", color = MutedGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(resumeDraft.title.ifBlank { "Continue your idea" }, color = ProjectorIvory, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Resume writing", color = RecRed, fontSize = 12.sp)
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                    .testTag("p8-vault-search"),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear search") } },
                placeholder = { Text("Search your ideas…") },
            )

            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = !showDeleted && !exploring && statusFilter == null, onClick = { showDeleted = false; exploring = false; statusFilter = null }, label = { Text("All", fontSize = 10.sp) })
                FilterChip(selected = !showDeleted && statusFilter == IdeaStatus.INBOX, onClick = { showDeleted = false; exploring = false; statusFilter = IdeaStatus.INBOX }, label = { Text("Inbox", fontSize = 10.sp) })
                FilterChip(selected = !showDeleted && statusFilter == IdeaStatus.READY_TO_PRODUCE, onClick = { showDeleted = false; exploring = false; statusFilter = IdeaStatus.READY_TO_PRODUCE }, label = { Text("Ready", fontSize = 10.sp) })
                FilterChip(selected = !showDeleted && statusFilter == IdeaStatus.CONVERTED, onClick = { showDeleted = false; exploring = false; statusFilter = IdeaStatus.CONVERTED }, label = { Text("Converted", fontSize = 10.sp) })
                if (!showDeleted) FilterChip(selected = exploring, onClick = { exploring = true; statusFilter = null }, label = { Text("Exploring", fontSize = 12.sp) })
                if (!showDeleted) FilterChip(
                    selected = activeFilterCount > 0,
                    onClick = { showFilters = true },
                    label = { Text(if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters", fontSize = 10.sp) },
                )
            }

            Spacer(Modifier.height(6.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    P8IdeaVaultEmptyState(
                        mode = P8IdeaVaultEmptyPolicy.mode(
                            showingDeleted = showDeleted,
                            allIdeasEmpty = ideaSnapshot.none { it.status != IdeaStatus.ARCHIVED } && statusFilter != IdeaStatus.ARCHIVED,
                            deletedIdeasEmpty = deletedIdeas.isEmpty(),
                        ),
                        onNewIdea = {
                            onCreateIdeaRequested?.invoke() ?: run { creating = true }
                        },
                        onClearFilters = {
                            exploring = false
                            query = ""
                            statusFilter = null
                            categoryFilter = null
                            captureFilter = null
                        },
                        onShowIdeas = {
                            showDeleted = false
                            exploring = false
                            query = ""
                            statusFilter = null
                            categoryFilter = null
                            captureFilter = null
                        },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomNavigationClearance),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { idea ->
                        if (showDeleted) {
                            V162DeletedIdeaCard(idea) { onRestore(idea.id) }
                        } else V09IdeaCard(
                            idea = idea,
                            isOpportunity = idea.id in opportunityIdeaIds,
                            onEdit = { editing = idea },
                            onRead = if (enableNotebookReader) ({ readingId = idea.id }) else null,
                            onConvert = { converting = idea },
                            onArchive = { onArchive(idea.id) },
                            onOpenLinkedProject = if (idea.projectTaskId.isNotBlank() &&
                                onOpenLinkedProject != null) {
                                { onOpenLinkedProject?.invoke(idea.projectTaskId) }
                            } else null,
                        )
                    }
                }
            }
        }
    }

    if (showFilters) {
        V150IdeaFilterSheet(
            visibleCategories = visibleCategories,
            statusFilter = statusFilter,
            categoryFilter = categoryFilter,
            captureFilter = captureFilter,
            voiceCount = voiceCount,
            onStatus = { exploring = false; statusFilter = it },
            onCategory = { categoryFilter = it },
            onCapture = { captureFilter = it },
            onDismiss = { showFilters = false },
        )
    }

    if (creating) {
        V09IdeaEditor(
            idea = CreatorIdea(id = "", title = ""),
            onDismiss = { creating = false },
            onSave = { draft ->
                val accepted = onSave(draft) != null
                if (accepted) { creating = false; showDeleted = false }
                accepted
            },
            existingIdeas = ideas,
            onDelete = null,
        )
    }

    if (editing == null && converting == null && deletePending == null) {
        readingId?.let { id -> ideaSnapshot.firstOrNull { it.id == id }?.let { idea ->
            P6IdeaNotebookReader(
                idea = idea,
                onDismiss = { readingId = null },
                onEdit = { editing = idea },
                onConvert = { converting = idea },
                onArchive = { onArchive(idea.id); readingId = null },
                onDelete = { deletePending = idea },
                onOpenProject = if (idea.projectTaskId.isNotBlank() && onOpenLinkedProject != null)
                    ({ onOpenLinkedProject.invoke(idea.projectTaskId) }) else null,
            )
        } }
    }

    editing?.let { idea ->
        V09IdeaEditor(
            idea = idea,
            onDismiss = { editing = null },
            onSave = { draft ->
                val accepted = onSave(draft) != null
                if (accepted) editing = null
                accepted
            },
            existingIdeas = ideas,
            onSaveDurably = onSaveExistingDurably,
            onDelete = if (enableNotebookReader) null else ({
                editing = null
                deletePending = idea
            }),
        )
    }

    deletePending?.let { idea ->
        AlertDialog(
            onDismissRequest = { deletePending = null },
            containerColor = CinemaSurfaceRaised,
            title = { Text("Move to Recently Deleted?", color = ProjectorIvory) },
            text = { Text("You can restore this idea later. Its original recording and linked project are kept.", color = MutedText) },
            confirmButton = {
                Button(
                    onClick = { onDelete(idea.id); readingId = null; deletePending = null },
                    colors = ButtonDefaults.buttonColors(containerColor = RecRed),
                ) { Text("MOVE IDEA") }
            },
            dismissButton = { TextButton(onClick = { deletePending = null }) { Text("CANCEL") } },
        )
    }

    converting?.let { idea ->
        V09ConvertIdeaDialog(
            idea = idea,
            onDismiss = { converting = null; conversionFailed = false },
            conversionFailed = conversionFailed,
            onConvert = { platform, format, due -> onConvert(idea.id, platform, format, due) },
            onConvertDurably = onConvertDurably,
            allowUnscheduled = enableNotebookReader && onConvertDurably != null,
            onConverted = { converting = null; conversionFailed = false },
        )
    }
}

@Composable
private fun V162DeletedIdeaCard(idea: CreatorIdea, onRestore: () -> Unit) {
    Surface(
        color = CinemaSurfaceRaised,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CinemaLine),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(idea.title, color = ProjectorIvory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(buildString {
                append(IdeaVaultLabels.status(idea.status))
                if (idea.hasOriginalRecording) append(" · Voice saved")
                if (idea.projectTaskId.isNotBlank()) append(" · Project linked")
            }, color = MutedText, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRestore,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = RecRed),
            ) { Text("RESTORE IDEA") }
        }
    }
}

@Composable
private fun V09IdeaCard(
    idea: CreatorIdea,
    isOpportunity: Boolean,
    onEdit: () -> Unit,
    onConvert: () -> Unit,
    onArchive: () -> Unit,
    onOpenLinkedProject: (() -> Unit)? = null,
    onRead: (() -> Unit)? = null,
) {
    var actionsOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onRead ?: onEdit),
        shape = RoundedCornerShape(17.dp),
        color = if (isOpportunity) MutedGold.copy(alpha = .07f) else CinemaSurfaceRaised,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isOpportunity) MutedGold.copy(alpha = .62f) else CinemaLine),
    ) {
        Column(Modifier.padding(14.dp)) {
            // Wrap category, status, voice and matched-opportunity labels
            // rather than squeeze or clip on narrow phones or large font scale.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MutedGold.copy(alpha = .08f),
                    border = BorderStroke(1.dp, MutedGold.copy(alpha = .22f)),
                ) {
                    Text(IdeaVaultLabels.category(idea.category),
                        color = MutedGold, fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                }
                Text(IdeaVaultLabels.status(idea.status).uppercase(),
                    color = MutedText, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 5.dp))
                if (idea.captureType == IdeaCaptureType.VOICE) {
                    Surface(shape = RoundedCornerShape(100.dp),
                        color = RecRed.copy(alpha = .12f)) {
                        Text("VOICE", color = RecRed, fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
                if (isOpportunity) {
                    Surface(shape = RoundedCornerShape(100.dp),
                        color = MutedGold.copy(alpha = .12f)) {
                        Text("OPPORTUNITY MATCH", color = MutedGold, fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                idea.title, color = ProjectorIvory, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // TalkBack speaks the complete name even when ellipsized.
                modifier = Modifier.semantics {
                    contentDescription = "Idea: " + idea.title
                },
            )
            if (idea.notes.isNotBlank() || idea.transcript.isNotBlank()) {
                Text(idea.notes.ifBlank { idea.transcript }, color = MutedText, fontSize = 13.sp,
                    lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (idea.topic.isNotBlank()) {
                Text(idea.topic, color = MutedGold, fontSize = 11.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        contentDescription = "Topic: " + idea.topic
                    })
            }
            val destination = listOf(idea.platformHint, idea.formatHint)
                .filter { it.isNotBlank() }.joinToString(" · ")
            if (destination.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(destination, color = MutedText, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (idea.projectTaskId.isNotBlank() && onOpenLinkedProject != null) {
                    TextButton(
                        onClick = onOpenLinkedProject,
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("ux05-open-linked-project"),
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = RecRed,
                            modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("OPEN PROJECT", color = RecRed, fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                Box {
                    IconButton(onClick = { actionsOpen = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.MoreVert, "Idea actions for " + idea.title, tint = MutedText)
                    }
                    DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                        DropdownMenuItem(text = { Text("Edit idea") }, onClick = { actionsOpen = false; onEdit() })
                        if (idea.status != IdeaStatus.CONVERTED && idea.status != IdeaStatus.ARCHIVED && idea.projectTaskId.isBlank()) {
                            DropdownMenuItem(text = { Text("Make a project") }, onClick = { actionsOpen = false; onConvert() })
                        }
                        if (idea.status != IdeaStatus.ARCHIVED) {
                            DropdownMenuItem(text = { Text("Archive") }, onClick = { actionsOpen = false; onArchive() })
                        }
                    }
                }
            }
        }
    }
}

/** Guidance only. Changing the prompt never mutates or classifies a saved idea. */
private enum class FC13IdeaWritingPrompt(
    val label: String, val helper: String, val placeholder: String,
) {
    IDEA("Idea", "Start with what you're imagining",
        "The idea I don't want to forget…"),
    HOOK("Hook", "Capture one memorable opening",
        "Open with a question, image or moment…"),
    SCENE("Scene", "Describe the action, space or emotion",
        "I see a scene where…"),
    TITLE("Title", "Save a working title worth exploring",
        "A title that could make someone curious…"),
    QUESTION("Question", "Write the question that starts the research",
        "What if…"),
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun V09NewIdeaCleanEditor(
    onDismiss: () -> Unit,
    onSave: (CreatorIdea) -> Boolean,
    existingIdeas: List<CreatorIdea>,
    onSaveDurably: (suspend (CreatorIdea, Long) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val creatorProfile = remember { CreatorOsSettingsStore(context.applicationContext).snapshot().creatorProfile }
    val visibleCategories = remember(creatorProfile) { IdeaVaultLabels.categoriesFor(creatorProfile) }
    val defaultPlatform = remember(creatorProfile) { CreatorPlatformRegistry.primaryPlatform(creatorProfile) }

    val draftStore = remember { QuickCaptureDraftStore(context) }
    val recovered = remember { if (onSaveDurably != null) draftStore.load() else null }
    val draftId = rememberSaveable { recovered?.id ?: UUID.randomUUID().toString() }
    val draftGeneration = rememberSaveable { recovered?.generation ?: CreatorDataGate.generation(context) }
    val scope = rememberCoroutineScope()
    var checkingRecovery by remember { mutableStateOf(recovered != null) }
    var submitting by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var journalError by remember { mutableStateOf<String?>(null) }
    val organization = recovered?.organization
    var title by rememberSaveable { mutableStateOf(recovered?.title.orEmpty()) }
    var writingPrompt by rememberSaveable {
        mutableStateOf(FC13IdeaWritingPrompt.IDEA)
    }
    var topic by rememberSaveable { mutableStateOf(organization?.topic.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(organization?.category ?: visibleCategories.firstOrNull() ?: IdeaCategory.CINEMATIC_ANALYSIS) }
    var status by rememberSaveable { mutableStateOf(organization?.status ?: IdeaStatus.INBOX) }
    var potential by rememberSaveable { mutableStateOf(organization?.potential ?: IdeaPotential.MEDIUM) }
    var platform by rememberSaveable { mutableStateOf(organization?.platform ?: defaultPlatform) }
    var format by rememberSaveable { mutableStateOf(organization?.format ?: CreatorPlatformRegistry.defaultFormat(defaultPlatform)) }
    var notes by rememberSaveable { mutableStateOf(recovered?.notes.orEmpty()) }
    var reminderAtMillis by rememberSaveable { mutableLongStateOf(organization?.reminderAtMillis ?: 0L) }
    var reminderCadence by rememberSaveable { mutableStateOf(organization?.reminderCadence ?: IdeaReminderCadence.ONCE) }
    var voiceRecording by remember { mutableStateOf(recovered?.recording) }
    var voiceMode by rememberSaveable { mutableStateOf(P8BVoiceMode.OFF) }
    var recordingActive by remember { mutableStateOf(false) }
    var captureNotice by remember { mutableStateOf<String?>(null) }
    var showNotes by rememberSaveable { mutableStateOf(recovered?.notes?.isNotBlank() == true) }
    var showReminder by rememberSaveable { mutableStateOf(false) }
    var showOrganize by rememberSaveable { mutableStateOf(false) }

    fun currentDraft() = QuickCaptureDraft(draftId, draftGeneration, title, notes, voiceRecording,
        QuickCaptureOrganization(topic, category, status, potential, platform, format, reminderAtMillis, reminderCadence))
    fun preserveDraft(): Boolean {
        if (onSaveDurably == null) return true
        return runCatching { draftStore.save(currentDraft()) }
            .onSuccess { journalError = null }.onFailure { journalError = it.message }.isSuccess
    }
    LaunchedEffect(Unit) {
        if (recovered != null) {
            try {
                val committed = withContext(Dispatchers.IO) {
                    CreatorDataGate.readyTransaction(context) {
                        IdeaVaultStore(context).load().any { it.id == draftId }
                    }
                }
                if (committed) {
                    draftStore.clear(currentDraft())
                    onDismiss()
                    return@LaunchedEffect
                }
                checkingRecovery = false
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Throwable) {
                journalError = "Could not verify this draft. Close and reopen before saving."
            }
        }
    }
    val platformOptions = remember(creatorProfile, organization) {
        CreatorPlatformRegistry.orderedSelected(creatorProfile, include = organization?.platform)
    }
    val formats = v09Formats(platform)
    LaunchedEffect(platform) {
        if (format !in formats) {
            format = formats.firstOrNull().orEmpty()
            if (!checkingRecovery && currentDraft().hasContent) preserveDraft()
        }
    }
    fun dismiss() {
        if (submitting) return
        if (recordingActive) {
            captureNotice = "Stop and keep your recording before closing."
            return
        }
        if (checkingRecovery) { onDismiss(); return }
        if (onSaveDurably != null && currentDraft().hasContent) confirmClose = true
        else {
            if (onSaveDurably == null) {
                voiceRecording?.localPath?.takeIf { it.isNotBlank() }?.let { path -> runCatching { File(path).delete() } }
            }
            onDismiss()
        }
    }

    // V220.4: NO Dialog window. Root draws this AFTER the floating bottom
    // navigation; the Activity owns edge-to-edge and the real IME/nav insets.
    // CreatorAdaptiveFullScreen consumes system insets once and provides a
    // fixed ColumnScope for the independent scrolling body and Save footer.
    CreatorAdaptiveFullScreen(
        onDismissRequest = ::dismiss,
        modifier = Modifier.testTag("v2203-new-idea-window"),
    ) {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("THE IDEA VAULT", color = RecRed, fontSize = 11.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                        Text("Catch the spark.", color = ProjectorIvory,
                            fontSize = 25.sp, lineHeight = 30.sp,
                            fontWeight = FontWeight.Black)
                        Text("Capture now. Organize when you’re ready.",
                            color = MutedText, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    IconButton(onClick = ::dismiss) {
                        Icon(Icons.Outlined.Close, "Close", tint = ProjectorIvory)
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    if (checkingRecovery) {
                        Text("Checking your unfinished idea…", color = MutedText, fontSize = 13.sp)
                    } else if (recovered != null) {
                        Text("Your unfinished idea was recovered.", color = MutedGold, fontSize = 13.sp)
                    }
                    journalError?.let { Text(it, color = RecRed, fontSize = 13.sp, lineHeight = 18.sp) }
                    Text(
                        "START WITH",
                        color = MutedText, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 3.dp, bottom = 7.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxWidth()
                            .testTag("fc13-idea-prompt-choices"),
                    ) {
                        FC13IdeaWritingPrompt.entries.forEach { option ->
                            FilterChip(
                                selected = writingPrompt == option,
                                onClick = { writingPrompt = option },
                                enabled = !submitting && !checkingRecovery,
                                label = { Text(option.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RecRed.copy(alpha = .20f),
                                    selectedLabelColor = ProjectorIvory,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // One main idea field. No extra enclosing text card or
                    // separate dictated transcript editor. Final speech edits
                    // this same durable title string.
                    Text(
                        writingPrompt.helper.uppercase(),
                        color = MutedGold, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = .5.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (!submitting && !checkingRecovery) { title = it; preserveDraft() } },
                        enabled = !submitting && !checkingRecovery,
                        modifier = Modifier.fillMaxWidth()
                            .testTag("v2203-new-idea-title"),
                        placeholder = {
                            Text(writingPrompt.placeholder,
                                fontSize = 16.sp, lineHeight = 24.sp)
                        },
                        textStyle = LocalTextStyle.current.copy(fontSize = 16.sp, lineHeight = 24.sp),
                        minLines = 3,
                        maxLines = 10,
                        shape = RoundedCornerShape(17.dp),
                    )
                    IdeaVaultGuidance.similarTitles(title, existingIdeas)
                        .firstOrNull()?.let { duplicate ->
                            Text(
                                "Similar saved idea: " + duplicate.title +
                                    ". You can still save this.",
                                color = MutedGold, fontSize = 13.sp, lineHeight = 18.sp,
                            )
                        }

                    Text(
                        "These prompts are writing guides. Your exact words are saved.",
                        color = MutedText, fontSize = 12.sp, lineHeight = 17.sp,
                        modifier = Modifier.padding(start = 3.dp, top = 8.dp),
                    )
                    Spacer(Modifier.height(13.dp))
                    Text("VOICE CAPTURE · OPTIONAL", color = MutedText,
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
                    P8BVoiceModeSwitch(
                        mode = voiceMode,
                        recordingActive = recordingActive || submitting || checkingRecovery,
                        hasSavedRecording = voiceRecording != null,
                        onModeChange = { voiceMode = it; captureNotice = null },
                        dictateTag = "p8b-new-idea-dictate",
                        recordTag = "p8b-new-idea-record",
                    )
                    captureNotice?.let {
                        Text(it, color = RecRed, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                    AnimatedVisibility(voiceMode == P8BVoiceMode.RECORD) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            VoiceIdeaRecorderInput(
                                recording = voiceRecording,
                                onRecordingChanged = { if (!submitting && !checkingRecovery) { voiceRecording = it; preserveDraft() } },
                                enabled = !submitting && !checkingRecovery,
                                onActiveChanged = { recordingActive = it },
                            )
                        }
                    }
                    AnimatedVisibility(voiceMode == P8BVoiceMode.DICTATE) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            V117VoiceIdeaInput(
                                onTranscript = { transcript ->
                                    val clean = transcript.trim()
                                    if (clean.isNotBlank() && !submitting && !checkingRecovery) {
                                        title = if (title.isBlank()) clean
                                            else title.trimEnd() + " " + clean
                                        preserveDraft()
                                    }
                                },
                            )
                        }
                    }
                    if (voiceRecording != null && voiceMode != P8BVoiceMode.RECORD) {
                        Text("Your original audio is kept with this idea.",
                            color = MutedText, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }

                    Spacer(Modifier.height(10.dp))

                    Surface(
                        onClick = { showNotes = !showNotes },
                        enabled = !submitting && !checkingRecovery,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .testTag("p6-new-idea-notes-section")
                            .semantics { stateDescription = if (showNotes) "Expanded" else "Collapsed" },
                        shape = RoundedCornerShape(16.dp),
                        color = CinemaSurface,
                        border = BorderStroke(1.dp, CinemaLine),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Notes, null, tint = MutedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (showNotes) "HIDE MORE NOTES" else "ADD MORE NOTES",
                                    color = ProjectorIvory, fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold)
                                Text(if (notes.isBlank()) "Optional context and references" else "Notes added",
                                    color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Icon(if (showNotes) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedText)
                        }
                    }
                    AnimatedVisibility(showNotes) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                notes,
                                { if (!submitting && !checkingRecovery) { notes = it; preserveDraft() } },
                                Modifier.fillMaxWidth().heightIn(min = 105.dp),
                                enabled = !submitting && !checkingRecovery,
                                label = { Text("Notes") },
                                placeholder = { Text("Add any notes you want to keep…") },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = { showReminder = !showReminder },
                        enabled = !submitting && !checkingRecovery,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .testTag("p6-new-idea-reminder-section")
                            .semantics { stateDescription = if (showReminder) "Expanded" else "Collapsed" },
                        shape = RoundedCornerShape(16.dp),
                        color = CinemaSurface,
                        border = BorderStroke(1.dp, CinemaLine),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Alarm, null, tint = MutedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("REMINDER", color = ProjectorIvory, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (reminderAtMillis > 0L) "Reminder configured" else "Optional — decide later when to revisit", color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Icon(if (showReminder) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedText)
                        }
                    }
                    AnimatedVisibility(showReminder) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            V144IdeaReminderPicker(
                                reminderAtMillis = reminderAtMillis,
                                cadence = reminderCadence,
                                enabled = !submitting && !checkingRecovery && status != IdeaStatus.CONVERTED && status != IdeaStatus.ARCHIVED,
                                onChange = { at, cadence ->
                                    if (!submitting && !checkingRecovery) {
                                        reminderAtMillis = at
                                        reminderCadence = cadence
                                        preserveDraft()
                                    }
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = { showOrganize = !showOrganize },
                        enabled = !submitting && !checkingRecovery,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .testTag("p6-new-idea-organize-section")
                            .semantics { stateDescription = if (showOrganize) "Expanded" else "Collapsed" },
                        shape = RoundedCornerShape(16.dp),
                        color = CinemaSurface,
                        border = BorderStroke(1.dp, CinemaLine),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tune, null, tint = MutedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("ORGANIZE", color = ProjectorIvory, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("Topic, status and where to post", color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Icon(if (showOrganize) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedText)
                        }
                    }

                    AnimatedVisibility(showOrganize) {
                        Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                            OutlinedTextField(topic, { if (!submitting && !checkingRecovery) { topic = it; preserveDraft() } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Topic · optional") })
                            Spacer(Modifier.height(10.dp))
                            V09VaultLabel("CATEGORY")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                visibleCategories.forEach { value ->
                                    FilterChip(category == value, { if (!submitting && !checkingRecovery) { category = value; preserveDraft() } }, { Text(IdeaVaultLabels.category(value), fontSize = 12.sp) })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            V09VaultLabel("STATUS")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(IdeaStatus.INBOX, IdeaStatus.WORTH_EXPLORING, IdeaStatus.RESEARCHING, IdeaStatus.READY_TO_PRODUCE, IdeaStatus.ARCHIVED).forEach { value ->
                                    FilterChip(status == value, { if (!submitting && !checkingRecovery) { status = value; preserveDraft() } }, { Text(IdeaVaultLabels.status(value), fontSize = 12.sp) })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            V09VaultLabel("POTENTIAL")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                IdeaPotential.entries.forEach { value ->
                                    FilterChip(potential == value, { if (!submitting && !checkingRecovery) { potential = value; preserveDraft() } }, { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.sp) })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            V09VaultLabel("LIKELY PLATFORM")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                platformOptions.forEach { value -> FilterChip(platform == value, { if (!submitting && !checkingRecovery) { platform = value; preserveDraft() } }, { Text(value, fontSize = 12.sp) }) }
                            }
                            Spacer(Modifier.height(10.dp))
                            V09VaultLabel("LIKELY FORMAT")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                formats.forEach { value -> FilterChip(format == value, { if (!submitting && !checkingRecovery) { format = value; preserveDraft() } }, { Text(value, fontSize = 12.sp) }) }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                }

                // Always keep the primary action outside the scrolling body.
                // safeDrawing above reserves status/navigation system bars,
                // imePadding reserves the soft keyboard when open.
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("v2203-new-idea-footer"),
                    color = CinemaSurfaceRaised,
                    tonalElevation = 8.dp,
                ) {
                    Button(
                        onClick = {
                            val now = System.currentTimeMillis()
                            val finalizedRecording = voiceRecording
                            val newVoiceIdea = finalizedRecording != null
                            val candidate = IdeaReminderPolicy.normalize(
                                CreatorIdea(
                                    id = draftId,
                                    title = title.trim().ifBlank { notes.trim().lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: if (newVoiceIdea) v09DefaultVoiceIdeaTitle() else "" },
                                    topic = topic.trim(),
                                    category = category,
                                    status = status,
                                    potential = potential,
                                    platformHint = platform,
                                    formatHint = format,
                                    notes = notes.trim(),
                                    reminderAtMillis = reminderAtMillis,
                                    reminderCadence = reminderCadence,
                                    captureType = if (newVoiceIdea) IdeaCaptureType.VOICE else IdeaCaptureType.TEXT,
                                    audioLocalPath = finalizedRecording?.localPath.orEmpty(),
                                    audioDurationMillis = finalizedRecording?.durationMillis ?: 0L,
                                    audioMimeType = finalizedRecording?.mimeType.orEmpty(),
                                    audioSyncState = if (newVoiceIdea) IdeaAudioSyncState.LOCAL_ONLY else IdeaAudioSyncState.NONE,
                                    createdAtMillis = now,
                                    updatedAtMillis = now,
                                )
                            )
                            if (onSaveDurably == null) {
                                if (onSave(candidate)) voiceRecording = null
                            } else if (!submitting && !checkingRecovery && preserveDraft()) {
                                val submittedDraft = currentDraft()
                                submitting = true
                                scope.launch {
                                    try {
                                        if (onSaveDurably(candidate, draftGeneration)) {
                                            draftStore.clear(submittedDraft)
                                            voiceRecording = null
                                            onDismiss()
                                        } else journalError = "Could not save yet. Your draft is kept. Try again."
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (failure: Throwable) { journalError = failure.message ?: "Could not save. Your draft is kept." }
                                    finally { submitting = false }
                                }
                            }
                        },
                        enabled = (title.isNotBlank() || notes.isNotBlank() || voiceRecording != null) &&
                            !recordingActive && !submitting && !checkingRecovery,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .heightIn(min = 52.dp)
                            .testTag("v2203-new-idea-save"),
                        colors = ButtonDefaults.buttonColors(containerColor = RecRed),
                        shape = RoundedCornerShape(15.dp),
                    ) {
                        Text(
                            if (submitting) "SAVING…" else if (voiceRecording != null) "SAVE VOICE IDEA" else "SAVE IDEA",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { if (!submitting) confirmClose = false },
            title = { Text("Keep this thought?") },
            text = { Text("Your unfinished idea and completed recording can stay on this device.") },
            confirmButton = {
                TextButton(onClick = { if (preserveDraft()) { confirmClose = false; onDismiss() } },
                    enabled = !submitting, modifier = Modifier.testTag("p6-new-idea-keep-draft")) { Text("KEEP DRAFT & CLOSE") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmClose = false }, enabled = !submitting) { Text("KEEP EDITING") }
                    TextButton(onClick = {
                        val discarded = currentDraft()
                        submitting = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    CreatorDataGate.readyTransaction(context) {
                                        val paths = IdeaVaultStore(context).load().map { it.audioLocalPath }.toSet()
                                        draftStore.discard(discarded, paths)
                                    }
                                }
                                confirmClose = false
                                onDismiss()
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Throwable) { journalError = failure.message; confirmClose = false }
                            finally { submitting = false }
                        }
                    }, enabled = !submitting) { Text("DISCARD") }
                }
            },
        )
    }

}

@Composable
private fun V09IdeaEditor(
    idea: CreatorIdea,
    onDismiss: () -> Unit,
    onSave: (CreatorIdea) -> Boolean,
    existingIdeas: List<CreatorIdea>,
    onDelete: (() -> Unit)?,
    onSaveDurably: (suspend (CreatorIdea, CreatorIdea, Long) -> Boolean)? = null,
) {
    val context = LocalContext.current
    if (idea.id.isBlank()) {
        V09NewIdeaCleanEditor(
            onDismiss = onDismiss,
            onSave = onSave,
            existingIdeas = existingIdeas,
        )
        return
    }
    val creatorProfile = remember { CreatorOsSettingsStore(context.applicationContext).snapshot().creatorProfile }
    val visibleCategories = remember(creatorProfile) { IdeaVaultLabels.categoriesFor(creatorProfile) }
    val defaultPlatform = remember(creatorProfile) { CreatorPlatformRegistry.primaryPlatform(creatorProfile) }
    val editStore = remember { SavedIdeaEditDraftStore(context) }
    val generation = rememberSaveable(idea.id) { CreatorDataGate.generation(context) }
    val baseFingerprint = remember(idea) { IdeaVaultStore(context).revisionFingerprint(idea) }
    val recovery = remember(idea.id) { runCatching { if (onSaveDurably != null) editStore.load(idea.id) else null } }
    var heldDraft by remember(idea.id) { mutableStateOf(recovery.getOrNull()?.takeIf { it.baseFingerprint != baseFingerprint }) }
    val restored = recovery.getOrNull()?.takeIf { it.baseFingerprint == baseFingerprint }
    val org = restored?.organization
    val scope = rememberCoroutineScope()
    var editError by remember { mutableStateOf(recovery.exceptionOrNull()?.message) }
    var journalUnreadable by remember { mutableStateOf(recovery.isFailure) }
    var submitting by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var confirmDiscardHeld by remember { mutableStateOf(false) }
    var title by rememberSaveable(idea.id) { mutableStateOf(restored?.title ?: idea.title) }
    var topic by rememberSaveable(idea.id) { mutableStateOf(org?.topic ?: idea.topic) }
    var category by remember(idea.id, visibleCategories) { mutableStateOf(org?.category ?: idea.category) }
    var status by remember(idea.id) { mutableStateOf(org?.status ?: idea.status) }
    var potential by remember(idea.id) { mutableStateOf(org?.potential ?: idea.potential) }
    var platform by remember(idea.id) { mutableStateOf(org?.platform ?: idea.platformHint.ifBlank { defaultPlatform }) }
    var format by remember(idea.id) { mutableStateOf(org?.format ?: idea.formatHint.ifBlank { CreatorPlatformRegistry.defaultFormat(platform) }) }
    val platformOptions = remember(creatorProfile, idea.id, idea.platformHint) {
        CreatorPlatformRegistry.orderedSelected(creatorProfile, include = if (idea.id.isBlank()) null else idea.platformHint)
    }
    var notes by rememberSaveable(idea.id) { mutableStateOf(restored?.notes ?: idea.notes) }
    // Already-saved notes stay visible. Empty notes remain optional and folded.
    var showEditNotes by rememberSaveable(idea.id) {
        mutableStateOf((restored?.notes ?: idea.notes).isNotBlank())
    }
    var showEditDictation by rememberSaveable(idea.id) { mutableStateOf(false) }
    var reminderAtMillis by remember(idea.id) { mutableLongStateOf(org?.reminderAtMillis ?: idea.reminderAtMillis) }
    var reminderCadence by remember(idea.id) { mutableStateOf(org?.reminderCadence ?: idea.reminderCadence) }
    var showOrganize by rememberSaveable(idea.id) { mutableStateOf(false) }
    var voiceRecording by remember(idea.id) { mutableStateOf<VoiceIdeaRecording?>(null) }
    fun currentEdit() = SavedIdeaEditDraft(idea.id, generation, baseFingerprint, title, notes,
        QuickCaptureOrganization(topic, category, status, potential, platform, format, reminderAtMillis, reminderCadence))
    fun canChange() = !submitting && heldDraft == null && !journalUnreadable
    fun preserveEdit(): Boolean {
        if (onSaveDurably == null) return true
        if (!canChange()) return false
        return runCatching { editStore.save(currentEdit()) }
            .onSuccess { editError = null }.onFailure { editError = it.message }.isSuccess
    }
    val formats = v09Formats(platform)
    LaunchedEffect(platform) {
        if (format !in formats && canChange()) {
            format = formats.firstOrNull().orEmpty()
            if (onSaveDurably != null && restored != null) preserveEdit()
        }
    }
    fun dismissEditor() {
        if (submitting) return
        if (onSaveDurably == null || heldDraft != null || journalUnreadable) {
            onDismiss()
        } else {
            val current = currentEdit()
            val unchanged = current.applyTo(idea) == idea
            if (unchanged && restored == null) onDismiss() else confirmClose = true
        }
    }

    // V216: an AlertDialog footer is not reliable on compact devices when
    // a tall notes/editor body and the on-screen keyboard compete for height.
    // Keep the existing save/voice/reminder model, but make the footer a fixed
    // sibling of a weighted, scrollable editor, inside safe drawing + IME insets.
    Dialog(
        onDismissRequest = ::dismissEditor,
        // A full-window Compose Dialog must opt out of platform decor-fitting
        // so the soft keyboard resizes the dialog on Android 11. Otherwise its
        // footer can be reported inside root bounds yet sit behind the IME.
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize().testTag("v216-edit-editor"), color = CinemaBlack) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("DEVELOP YOUR IDEA", modifier = Modifier.weight(1f), color = ProjectorIvory,
                        fontSize = 22.sp, fontWeight = FontWeight.Black)
                    IconButton(onClick = ::dismissEditor) {
                        Icon(Icons.Outlined.Close, "Close edit idea", tint = ProjectorIvory)
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .testTag("v216-edit-content"),
                ) {
                if (restored != null && heldDraft == null) Text("Your unfinished edit was recovered.", color = MutedGold, fontSize = 12.sp)
                editError?.let { Text(it, color = RecRed, fontSize = 13.sp) }
                heldDraft?.let { held ->
                    Surface(color = CinemaSurfaceRaised, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CinemaLine)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("An earlier edit is kept", color = MutedGold, fontWeight = FontWeight.Bold)
                            Text("The saved idea changed. This draft will not overwrite it. Copy your earlier writing or explicitly discard the draft.", color = MutedText, fontSize = 13.sp)
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(held.title + "\n\n" + held.notes, color = ProjectorIvory, fontSize = 14.sp)
                            }
                            TextButton(onClick = { confirmDiscardHeld = true }) { Text("DISCARD EARLIER EDIT", color = RecRed) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(title, { if (canChange()) { title = it; preserveEdit() } },
                    enabled = canChange(), modifier = Modifier.fillMaxWidth().testTag("v216-edit-title"),
                    minLines = 2, maxLines = 5, label = { Text("Idea title") })
                IdeaVaultGuidance.similarTitles(title, existingIdeas, excludingId = idea.id).firstOrNull()?.let { duplicate ->
                    Text("Similar saved idea: ${duplicate.title}. You can still save this.", color = MutedGold, fontSize = 11.sp)
                }

                if (idea.id.isBlank()) {
                    Spacer(Modifier.height(10.dp))
                    VoiceIdeaRecorderInput(
                        recording = voiceRecording,
                        onRecordingChanged = { voiceRecording = it },
                    )
                } else if (idea.hasOriginalRecording) {
                    Spacer(Modifier.height(10.dp))
                    VoiceIdeaPlaybackControl(idea = idea, expanded = true, allowTranscription = onSaveDurably == null)
                }

                Spacer(Modifier.height(9.dp))
                // One primary idea text field remains on screen; additional
                // saved context can be expanded without forcing a second box.
                TextButton(
                    onClick = { showEditNotes = !showEditNotes },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("p8b-edit-notes-toggle"),
                ) {
                    Text(
                        if (showEditNotes) "Hide more notes"
                        else if (notes.isNotBlank()) "Show saved notes"
                        else "Add more notes · optional",
                        color = ProjectorIvory,
                    )
                }
                AnimatedVisibility(showEditNotes) {
                    OutlinedTextField(
                        notes, { if (canChange()) { notes = it; preserveEdit() } },
                        enabled = canChange(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp)
                            .testTag("v216-edit-notes"),
                        label = { Text("Notes · optional") },
                    )
                }
                TextButton(
                    onClick = { showEditDictation = !showEditDictation },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("p8b-edit-dictate-toggle"),
                ) {
                    Text(if (showEditDictation) "Close voice input"
                        else "Speak to add notes", color = RecRed)
                }
                AnimatedVisibility(showEditDictation) {
                    V117VoiceIdeaInput(
                        onTranscript = { transcript ->
                            val clean = transcript.trim()
                            if (clean.isNotBlank() && canChange()) {
                                notes = if (notes.isBlank()) clean
                                    else notes.trimEnd() + System.lineSeparator() + clean
                                showEditNotes = true
                                preserveEdit()
                            }
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                V144IdeaReminderPicker(
                    reminderAtMillis = reminderAtMillis,
                    cadence = reminderCadence,
                    enabled = status != IdeaStatus.CONVERTED && status != IdeaStatus.ARCHIVED,
                    onChange = { atMillis, cadence ->
                        if (canChange()) { reminderAtMillis = atMillis; reminderCadence = cadence; preserveEdit() }
                    },
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    onClick = { showOrganize = !showOrganize },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CinemaSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, CinemaLine),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ORGANIZE IDEA · OPTIONAL", color = MutedGold, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = .8.sp)
                            Text("Topic, status and publishing hints", color = MutedText, fontSize = 8.5.sp)
                        }
                        Icon(if (showOrganize) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MutedGold)
                    }
                }
                AnimatedVisibility(visible = showOrganize) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(topic, { if (canChange()) { topic = it; preserveEdit() } }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Topic · optional") })
                        Spacer(Modifier.height(12.dp)); V09VaultLabel("CATEGORY")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            visibleCategories.forEach { value ->
                                FilterChip(category == value, { if (canChange()) { category = value; preserveEdit() } }, { Text(IdeaVaultLabels.category(value), fontSize = 10.sp) })
                            }
                        }
                        Spacer(Modifier.height(12.dp)); V09VaultLabel("STATUS")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            (if (idea.projectTaskId.isNotBlank()) listOf(idea.status) else listOf(IdeaStatus.INBOX, IdeaStatus.WORTH_EXPLORING, IdeaStatus.RESEARCHING, IdeaStatus.READY_TO_PRODUCE, IdeaStatus.ARCHIVED)).forEach { value ->
                                FilterChip(status == value, { if (canChange() && idea.projectTaskId.isBlank()) { status = value; preserveEdit() } }, { Text(IdeaVaultLabels.status(value), fontSize = 10.sp) })
                            }
                        }
                        Spacer(Modifier.height(12.dp)); V09VaultLabel("POTENTIAL")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IdeaPotential.entries.forEach { value ->
                                FilterChip(potential == value, { if (canChange()) { potential = value; preserveEdit() } }, { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 10.sp) })
                            }
                        }
                        Spacer(Modifier.height(12.dp)); V09VaultLabel("LIKELY PLATFORM")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            platformOptions.forEach { value -> FilterChip(platform == value, { if (canChange()) { platform = value; preserveEdit() } }, { Text(value, fontSize = 10.sp) }) }
                        }
                        Spacer(Modifier.height(10.dp)); V09VaultLabel("LIKELY FORMAT")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            formats.forEach { value -> FilterChip(format == value, { if (canChange()) { format = value; preserveEdit() } }, { Text(value, fontSize = 10.sp) }) }
                        }
                    }
                }
                if (onDelete != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Text("MOVE TO RECENTLY DELETED", color = RecRed) }
                }
                }
                // V227: safe, full-width primary on narrow phones / large fonts.
                // Preserve the exact existing data-save callback and test tags.
                V227IdeaEditorActionFooter(
                    saveEnabled = canChange() && (title.isNotBlank() || notes.isNotBlank()),
                    isVoiceIdea = idea.hasOriginalRecording,
                    onCancel = ::dismissEditor,
                    onSave = {
                        val submitted = currentEdit()
                        val candidate = submitted.applyTo(idea)
                        if (onSaveDurably == null) {
                            onSave(candidate)
                        } else if (canChange() && preserveEdit()) {
                            submitting = true
                            scope.launch {
                                try {
                                    if (onSaveDurably(idea, candidate, generation)) {
                                        editStore.clear(submitted)
                                        onDismiss()
                                    } else editError = "Could not save yet. Your edit is kept."
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (failure: Throwable) { editError = failure.message ?: "Could not save. Your edit is kept." }
                                finally { submitting = false }
                            }
                        }
                    },
                )
            }
        }
    }
    if (confirmClose) AlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text("Keep this edit?") },
        text = { Text("Your unfinished writing can stay on this device.") },
        confirmButton = { TextButton(onClick = { if (preserveEdit()) { confirmClose = false; onDismiss() } }) { Text("KEEP DRAFT & CLOSE") } },
        dismissButton = { Column {
            TextButton(onClick = { confirmClose = false }) { Text("KEEP EDITING") }
            TextButton(onClick = {
                runCatching { editStore.load(idea.id)?.let { editStore.clear(it) } }
                    .onSuccess { confirmClose = false; onDismiss() }
                    .onFailure { editError = it.message; confirmClose = false }
            }) { Text("DISCARD EDIT", color = RecRed) }
        } },
    )
    if (confirmDiscardHeld) AlertDialog(
        onDismissRequest = { confirmDiscardHeld = false },
        title = { Text("Discard the earlier edit?") },
        text = { Text("The current saved idea and original recording will stay unchanged.") },
        confirmButton = { TextButton(onClick = {
            runCatching { heldDraft?.let { editStore.clear(it) } }
                .onSuccess { heldDraft = null; confirmDiscardHeld = false; editError = null }
                .onFailure { editError = it.message; confirmDiscardHeld = false }
        }) { Text("DISCARD EDIT", color = RecRed) } },
        dismissButton = { TextButton(onClick = { confirmDiscardHeld = false }) { Text("KEEP IT") } },
    )

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V09ConvertIdeaDialog(
    idea: CreatorIdea,
    onDismiss: () -> Unit,
    conversionFailed: Boolean,
    onConvert: (String, String, Long) -> String?,
    onConvertDurably: (suspend (IdeaProjectConversionRequest) -> String?)? = null,
    onConverted: () -> Unit = {},
    allowUnscheduled: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val generation = remember { CreatorDataGate.generation(context) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var scheduled by rememberSaveable { mutableStateOf(!allowUnscheduled) }
    var plan by remember { mutableStateOf(if (allowUnscheduled) ProjectAttentionPlan.OFF else IdeaProjectConversion(context).rememberedPlan()) }
    val creatorProfile = remember { CreatorOsSettingsStore(context.applicationContext).snapshot().creatorProfile }
    val defaultPlatform = remember(creatorProfile) { CreatorPlatformRegistry.primaryPlatform(creatorProfile) }
    var platform by remember { mutableStateOf(idea.platformHint.ifBlank { defaultPlatform }) }
    var format by remember { mutableStateOf(idea.formatHint.ifBlank { CreatorPlatformRegistry.defaultFormat(platform) }) }
    val platformOptions = remember(creatorProfile, idea.platformHint) {
        CreatorPlatformRegistry.orderedSelected(creatorProfile, include = idea.platformHint.takeIf { it.isNotBlank() })
    }
    val formats = v09Formats(platform)
    LaunchedEffect(platform) { if (format !in formats) format = formats.first() }
    var chooseIdentity by rememberSaveable(idea.id) { mutableStateOf(false) }
    var creatorMode by rememberSaveable(idea.id) { mutableStateOf("") }
    var archetype by rememberSaveable(idea.id) { mutableStateOf("") }
    var allTypes by rememberSaveable(idea.id) { mutableStateOf(false) }
    var chosenStyles by rememberSaveable(idea.id) { mutableStateOf(arrayListOf<String>()) }
    val modeChoices = CreatorModeRegistry.definitions
    val suggested = if (creatorMode.isBlank()) emptyList() else ContentArchetypeRegistry.suggestedForMode(creatorMode)
    val typeChoices = if (allTypes) ContentArchetypeRegistry.definitions else suggested
    val identityReady = !chooseIdentity || (creatorMode.isNotBlank() && archetype.isNotBlank() && format in formats)
    val dna = if (chooseIdentity && onConvertDurably != null) CreatorContentDna(
        creatorModeId = creatorMode, archetypeId = archetype,
        productionStyles = chosenStyles.toSet(), platform = platform, deliveryFormat = format,
    ) else CreatorContentDna()

    val initial = remember {
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    var year by remember { mutableIntStateOf(initial.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(initial.get(Calendar.MONTH)) }
    var day by remember { mutableIntStateOf(initial.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(initial.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initial.get(Calendar.MINUTE)) }

    fun pickDate() {
        DatePickerDialog(context, { _, y, m, d -> year = y; month = m; day = d }, year, month, day).show()
    }
    fun pickTime() {
        TimePickerDialog(context, { _, h, min -> hour = h; minute = min }, hour, minute, false).show()
    }

    val due = remember(year, month, day, hour, minute) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val display = remember(due) { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(due) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = CinemaSurfaceRaised,
        title = { Text("Turn into Project", color = ProjectorIvory, fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(idea.title, color = ProjectorIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(13.dp)); V09VaultLabel("PLATFORM")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    platformOptions.forEach { value -> FilterChip(platform == value, { platform = value }, { Text(value, fontSize = 12.sp) }, enabled = !saving) }
                }
                Spacer(Modifier.height(10.dp)); V09VaultLabel("FORMAT")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    formats.forEach { value -> FilterChip(format == value, { format = value }, { Text(value, fontSize = 12.sp) }, enabled = !saving) }
                }
                if (onConvertDurably != null) {
                    Spacer(Modifier.height(14.dp))
                    Text("Creative identity", color = ProjectorIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Start freely, or choose guidance for this particular project.", color = MutedText, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!chooseIdentity, { chooseIdentity = false }, { Text("General project") },
                            enabled = !saving, modifier = Modifier.heightIn(min = 48.dp).testTag("conversion-general"))
                        FilterChip(chooseIdentity, { chooseIdentity = true }, { Text("Choose identity") },
                            enabled = !saving, modifier = Modifier.heightIn(min = 48.dp).testTag("conversion-identity"))
                    }
                    if (chooseIdentity) {
                        Text("Creator mode", color = MutedGold, fontSize = 13.sp)
                        if (creatorProfile.resolvedPrimaryCreatorMode.isNotBlank()) Text(
                            "Profile suggestion: " + creatorProfile.resolvedPrimaryCreatorMode,
                            color = MutedText, fontSize = 12.sp,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            modeChoices.forEach { mode ->
                                FilterChip(creatorMode == mode.id, {
                                    if (creatorMode != mode.id) { creatorMode = mode.id; archetype = ""; allTypes = false }
                                }, { Text(mode.label) }, enabled = !saving,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("conversion-mode-" + mode.id))
                            }
                        }
                        if (creatorMode.isNotBlank()) {
                            Text("What are you making?", color = MutedGold, fontSize = 13.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                typeChoices.forEach { type ->
                                    FilterChip(archetype == type.id, { archetype = type.id },
                                        { Text(ContentArchetypeRegistry.labelForMode(type.id, creatorMode)) },
                                        enabled = !saving, modifier = Modifier.heightIn(min = 48.dp).testTag("conversion-type-" + type.id))
                                }
                            }
                            TextButton(onClick = { allTypes = !allTypes }, enabled = !saving) {
                                Text(if (allTypes) "Show suggested types" else "Show all content types")
                            }
                            if (archetype.isNotBlank()) Text(
                                "Selected: " + ContentArchetypeRegistry.labelForMode(archetype, creatorMode),
                                color = MutedText, fontSize = 13.sp,
                            )
                            Text("Production style · optional", color = MutedGold, fontSize = 13.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ProductionStyleRegistry.orderedForMode(creatorMode).forEach { style ->
                                    val selected = style in chosenStyles
                                    FilterChip(selected, {
                                        chosenStyles = ArrayList(if (selected) chosenStyles - style
                                            else (chosenStyles + style).take(CreatorProfile.MAX_PRODUCTION_STYLES))
                                    }, { Text(style) }, enabled = !saving && (selected || chosenStyles.size < CreatorProfile.MAX_PRODUCTION_STYLES),
                                        modifier = Modifier.heightIn(min = 48.dp))
                                }
                            }
                        }
                        if (!identityReady) Text("Choose a creator mode and content type, or use General project.",
                            color = MutedText, fontSize = 13.sp)
                        else Text("Guidance adapts to this project. Specialized workflows are used where supported.",
                            color = MutedText, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp)); V09VaultLabel("PUBLISH DEADLINE · OPTIONAL")
                if (allowUnscheduled) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!scheduled, { scheduled = false; plan = ProjectAttentionPlan.OFF }, { Text("Not scheduled") }, enabled = !saving, modifier = Modifier.testTag("conversion-unscheduled"))
                    FilterChip(scheduled, { scheduled = true }, { Text("Set deadline") }, enabled = !saving, modifier = Modifier.testTag("conversion-scheduled"))
                }
                if (scheduled) {
                Text(display, color = MutedGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !saving, onClick = { pickDate() }, modifier = Modifier.weight(1f)) { Text("DATE", fontSize = 10.sp) }
                    OutlinedButton(enabled = !saving, onClick = { pickTime() }, modifier = Modifier.weight(1f)) { Text("TIME", fontSize = 10.sp) }
                }
                }
                Spacer(Modifier.height(12.dp))
                Text("Project reminders", color = ProjectorIvory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IdeaProjectConversion.supportedPlans.forEach { option ->
                        FilterChip(selected = plan == option, onClick = { plan = option }, enabled = !saving && (scheduled || option == ProjectAttentionPlan.OFF),
                            modifier = Modifier.testTag("conversion-plan-${option.name}"),
                            label = { Text(ProjectPulseEngine.planLabel(option), fontSize = 12.sp) })
                    }
                }
                Text(when (plan) {
                    ProjectAttentionPlan.OFF -> if (scheduled) "No automatic reminders. You can add them in the project." else "Set a deadline to enable automatic project reminders."
                    ProjectAttentionPlan.LIGHT -> "Quiet notifications with longer gaps between check-ins."
                    ProjectAttentionPlan.GUIDED -> "Stage check-ins; voice or alarms may be used near the deadline."
                    else -> "Closer check-ins with voice or alarms near the deadline."
                }, color = MutedText, fontSize = 13.sp, modifier = Modifier.testTag("conversion-plan-description"))
                Spacer(Modifier.height(8.dp))
                Text("Your idea and original voice note stay in Idea Vault. We'll open the project after it is saved.", color = MutedText, fontSize = 13.sp)
                if (error != null || conversionFailed) {
                    Spacer(Modifier.height(8.dp))
                    Text(error ?: "Could not finish creating the project. Your idea was kept. Try again.",
                        color = RecRed, fontSize = 13.sp, modifier = Modifier.testTag("conversion-error"))
                }
            }
        },
        confirmButton = {
            Button(enabled = !saving && identityReady, modifier = Modifier.testTag("conversion-create"), onClick = {
                if (!saving) {
                    saving = true; error = null
                    scope.launch {
                        try {
                            val id = if (onConvertDurably != null) onConvertDurably(
                                IdeaProjectConversionRequest(idea.id, platform, format, if (scheduled) due else 0L, if (scheduled) plan else ProjectAttentionPlan.OFF, generation, contentDna = dna))
                            else onConvert(platform, format, due)
                            if (id != null) onConverted()
                            else error = "Could not finish creating the project. Your idea was kept. Try again."
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (failure: Throwable) { error = failure.message ?: "Could not save. Your idea was kept. Try again." }
                        finally { saving = false }
                    }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = RecRed)) {
                Icon(Icons.Outlined.RocketLaunch, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp)); Text(if (saving) "SAVING…" else "CREATE PROJECT")
            }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss, modifier = Modifier.testTag("conversion-cancel")) { Text("CANCEL", color = MutedText) } },
    )
}

@Composable
private fun V09VaultLabel(text: String) {
    Text(text, color = MutedGold, fontSize = 8.2.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 5.dp))
}

private fun v09DefaultVoiceIdeaTitle(): String =
    "Voice idea • ${SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(System.currentTimeMillis())}"

private fun v09Formats(platform: String): List<String> = CreatorPlatformRegistry.formats(platform)