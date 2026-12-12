package com.framebynavin.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.ScopedOutputEditorSession
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Only owner-verified earlier drafts; never apply or delete on review/export. */
@Composable
internal fun EarlierOutputDrafts(session: ScopedOutputEditorSession<*>, enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember(session) { mutableStateOf(false) }
    var records by remember(session) { mutableStateOf(emptyMap<String, String>()) }
    var busy by remember(session) { mutableStateOf(false) }
    var message by remember(session) { mutableStateOf("") }
    var pending by remember(session) { mutableStateOf<Pair<String, String>?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val selected = pending
        pending = null
        if (uri != null && selected != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        check(session.heldRecords()[selected.first] == selected.second) {
                            "Earlier draft changed. Review it again."
                        }
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) {
                            "Cannot open export destination."
                        }.use { it.write(selected.second.toByteArray(Charsets.UTF_8)); it.flush() }
                    }
                }
                message = if (result.isSuccess) "Original draft exported. Retained copy unchanged."
                    else result.exceptionOrNull()?.message ?: "Export failed. Retained copy unchanged."
                busy = false
            }
        }
    }
    TextButton(enabled = enabled && !busy, modifier = Modifier.heightIn(min = 48.dp)
        .testTag("review-earlier-output-drafts"), onClick = {
        open = true
        busy = true
        message = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { session.heldRecords() } }
            result.onSuccess { records = it }.onFailure { message = it.message ?: "Could not read earlier drafts." }
            busy = false
        }
    }) { Text("REVIEW EARLIER DRAFTS", color = MutedGold) }
    if (open) AlertDialog(
        onDismissRequest = { if (!busy && pending == null) open = false },
        title = { Text("Earlier output drafts") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Retained work for this output. Nothing is reapplied or removed. Records with unreadable identity cannot be displayed here.")
                if (busy) CircularProgressIndicator()
                if (message.isNotBlank()) Text(message, color = MutedGold)
                if (!busy && records.isEmpty()) Text("No readable earlier drafts found.")
                records.entries.sortedBy { it.key }.forEachIndexed { index, entry ->
                    HorizontalDivider(color = CinemaLine)
                    val root = JSONObject(entry.value)
                    Text("Draft ${index + 1} · revision ${root.optLong("revision", -1L)}", color = MutedGold)
                    val payload = root.optJSONObject("payload")
                    if (payload != null) {
                        val keys = listOf("hook" to "Opening", "narration" to "Narration", "visualNotes" to "Visual notes",
                            "creatorNotes" to "Creative notes", "versionLabel" to "Version", "versionUrl" to "Reference",
                            "versionNotes" to "Review notes", "expectation" to "Expected outcome",
                            "observedOutcome" to "Observed outcome", "whatWorked" to "What worked",
                            "improveNext" to "Improve next", "nextAction" to "Next action",
                            "metricLabel" to "Metric", "metricValue" to "Value", "metricSource" to "Source")
                        keys.forEach { (key, label) ->
                            val value = payload.optString(key)
                            if (value.isNotBlank()) {
                                Text(label, color = MutedGold, fontSize = 12.sp)
                                Text(value)
                            }
                        }
                    } else Text("Content cannot be decoded. Owner-verified original JSON may still be exported.")
                    TextButton(enabled = !busy && pending == null, onClick = {
                        pending = entry.key to entry.value
                        runCatching { exporter.launch("backlot-earlier-output-draft.json") }
                            .onFailure { pending = null; message = "Could not open export picker." }
                    }) { Text("EXPORT ORIGINAL JSON", color = MutedGold) }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy && pending == null, onClick = { open = false }) { Text("CLOSE") } },
    )
}
