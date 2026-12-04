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
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import com.framebynavin.app.personal.PersonalBulkDeletePolicy
import com.framebynavin.app.personal.PersonalDeletionTicket
import com.framebynavin.app.personal.PersonalReminder
import com.framebynavin.app.personal.PersonalReminderCommands
import com.framebynavin.app.personal.PersonalReminderStore
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Selects original Personal records only; delegates all mutations and alarm cleanup to existing commands. */
@Composable
internal fun V388PersonalDeletionAction(enabled: Boolean) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<PersonalReminder>?>(null) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var review by remember { mutableStateOf<List<PersonalDeletionTicket>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    OutlinedButton(
        enabled = enabled && !busy && records == null && review == null,
        onClick = {
            busy = true
            message = null
            scope.launch {
                try {
                    records = withContext(Dispatchers.IO) {
                        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                        PersonalReminderStore(app).load()
                    }
                    selected = emptySet()
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { message = "Reminder selection is unavailable. No deletion was requested." }
                finally { busy = false }
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v388-select-personal"),
    ) { Text("Choose Personal reminders to delete") }
    Text("Only selected local Personal reminders and their completion history are removed. Group and Space links are cleaned up. Reminders with saved Space journal entries must be retained. Saved backups may still contain older records.", color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
    message?.let { Text(it, color = MutedGold, fontSize = 12.sp, modifier = Modifier.testTag("v388-result")) }

    records?.let { current ->
        AlertDialog(
            onDismissRequest = { records = null; selected = emptySet() },
            title = { Text("Select Personal reminders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${selected.size} selected. Creator projects and challenge entries are not selectable here.")
                    if (current.isEmpty()) Text("No Personal reminders found.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(current, key = { it.id }) { item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = item.id in selected,
                                    enabled = enabled && (item.id in selected || selected.size < 500),
                                    onCheckedChange = { checked ->
                                        selected = if (checked) selected + item.id else selected - item.id
                                    },
                                )
                                Column {
                                    Text(item.title)
                                    Text("${item.startDate} · ${item.time}", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && selected.isNotEmpty(), onClick = {
                    review = current.filter { it.id in selected }.map(PersonalBulkDeletePolicy::ticket)
                    records = null
                    selected = emptySet()
                }) { Text("Review deletion") }
            },
            dismissButton = { TextButton(onClick = { records = null; selected = emptySet() }) { Text("Cancel") } },
        )
    }

    review?.let { tickets ->
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text("Delete ${tickets.size} selected reminders?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This removes the selected reminders and their completion history on this phone, and cleans up their group and Space links and alerts. Spaces, notes and photos are kept. A saved Space journal entry blocks deletion. Older exported or cloud copies may retain data. This cannot be undone here.")
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                        items(tickets, key = { it.id }) { ticket -> Text(ticket.title, modifier = Modifier.padding(vertical = 4.dp)) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && !busy, onClick = {
                    review = null
                    busy = true
                    scope.launch {
                        try {
                            val outcome = withContext(Dispatchers.IO) {
                                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                                PersonalReminderCommands(app).deleteManyReviewed(tickets)
                            }
                            message = "Deleted ${outcome.deletedCount} Personal reminders. " + outcome.cleanupWarning.orEmpty()
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) {
                            message = "Deletion could not be confirmed. A saved Space journal entry or a changed selection may block deletion. Reopen the list before retrying; do not assume the records are unchanged."
                        } finally { busy = false }
                    }
                }, modifier = Modifier.testTag("v388-confirm-personal-delete")) { Text("Delete selected", color = RecRed) }
            },
            dismissButton = { TextButton(onClick = { review = null }) { Text("Cancel") } },
        )
    }
}
