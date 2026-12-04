package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.V391CreatorDeletionSelection
import com.framebynavin.app.data.V391ReviewedCreatorDeletion
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Explicit review of current, durable Creator records only. */
@Composable
internal fun V391CreatorDeletionAction(enabled: Boolean) {
    val app = LocalContext.current.applicationContext
    val service = remember(app) { V391ReviewedCreatorDeletion(app) }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Int?>(null) }
    var selection by remember { mutableStateOf<V391CreatorDeletionSelection?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var review by remember { mutableStateOf<V391CreatorDeletionSelection?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun refreshPending() {
        pending = try {
            withContext(Dispatchers.IO) { service.pendingCount() }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    LaunchedEffect(service, enabled) {
        if (!enabled) { selection = null; review = null; selected = emptySet() }
        refreshPending()
    }

    Text(
        "Remove selected projects from this phone. Original ideas, recordings and external files are kept. Earlier backups and historical activity may retain project information.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
    )
    if (pending == null) {
        Text("Project cleanup status could not be confirmed.", color = MutedGold, fontSize = 12.sp)
        TextButton(enabled = enabled && !busy, onClick = {
            busy = true
            scope.launch { try { refreshPending() } finally { busy = false } }
        }) { Text("Check cleanup status") }
    } else if ((pending ?: 0) > 0) {
        Text("Project deletion cleanup is unfinished. Complete it before starting another deletion or backup.", color = MutedGold, fontSize = 12.sp,
            modifier = Modifier.testTag("v391-cleanup-pending"))
        OutlinedButton(enabled = enabled && !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    val remaining = withContext(Dispatchers.IO) { service.retryPendingCleanup() }
                    message = if (remaining == 0) "Pending project cleanup completed." else "Cleanup still needs attention."
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { message = "Cleanup is still unfinished. Saved deletion evidence was retained." }
                finally { busy = false }
                refreshPending()
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v391-retry-cleanup")) {
            Text("Finish pending project cleanup")
        }
    }
    OutlinedButton(
        enabled = enabled && !busy && pending == 0 && selection == null && review == null,
        onClick = {
            busy = true
            message = null
            scope.launch {
                try {
                    selection = withContext(Dispatchers.IO) { service.selection() }
                    selected = emptySet()
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { message = "Project selection is unavailable. No deletion was requested." }
                finally { busy = false }
                refreshPending()
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v391-select-creator"),
    ) { Text("Choose Creator projects to delete") }
    message?.let { Text(it, color = MutedGold, fontSize = 12.sp, modifier = Modifier.testTag("v391-result")) }

    selection?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { selection = null; selected = emptySet() },
            title = { Text("Select Creator projects") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${selected.size} selected. Personal reminders and challenges are not included.")
                    if (snapshot.projects.isEmpty()) Text("No Creator projects found.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(snapshot.projects, key = { it.id }) { project ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = project.id in selected,
                                    enabled = enabled && (project.id in selected || selected.size < 500),
                                    onCheckedChange = { checked ->
                                        selected = if (checked) selected + project.id else selected - project.id
                                    },
                                    modifier = Modifier.testTag("v391-project-" + project.id),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(project.title)
                                    Text(project.platform + " · " + project.contentType, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && selected.isNotEmpty(), onClick = {
                    review = snapshot.copy(projects = snapshot.projects.filter { it.id in selected })
                    selection = null
                    selected = emptySet()
                }, modifier = Modifier.testTag("v391-review-creator")) { Text("Review deletion") }
            },
            dismissButton = { TextButton(onClick = { selection = null; selected = emptySet() }) { Text("Cancel") } },
        )
    }

    review?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text("Delete ${snapshot.projects.size} selected projects?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selected projects and their workspace content are removed from the active list. Related scripts, checkpoints and alerts are cleaned up. Original ideas and media are kept. Weekly occurrence markers, historical records and older backups may remain. This does not erase your account or remote copies.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                        items(snapshot.projects, key = { it.id }) { project ->
                            Text(project.title, modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && !busy, onClick = {
                    review = null
                    busy = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) { service.deleteReviewed(snapshot, true) }
                            message = if (result.cleanupPending) {
                                "Removed ${result.removedCount} projects. Related cleanup still needs attention."
                            } else {
                                "Removed ${result.removedCount} projects. Supported local cleanup completed."
                            }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            message = "Deletion outcome could not be confirmed. Reload the saved project list before retrying."
                        } finally { busy = false }
                        refreshPending()
                    }
                }, modifier = Modifier.testTag("v391-confirm-creator-delete")) {
                    Text("Delete selected", color = RecRed)
                }
            },
            dismissButton = { TextButton(onClick = { review = null }) { Text("Cancel") } },
        )
    }
}
