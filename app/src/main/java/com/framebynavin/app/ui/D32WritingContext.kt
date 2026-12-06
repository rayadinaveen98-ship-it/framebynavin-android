package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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

/** In-place saved context. Never mounts a Plan/Stage editor or its journal. */
@Composable
internal fun D32ProjectWritingContext(task: CreatorTask) {
    var open by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .testTag("d32-project-context")) { Text("Creative context · saved project") }
    if (open) {
        var tab by rememberSaveable(task.id, task.workspace.revision) { mutableStateOf("Brief") }
        AlertDialog(onDismissRequest = { open = false }, containerColor = CinemaSurfaceRaised,
            title = { Text("Creative context", color = ProjectorIvory) },
            text = {
                Column {
                    Text("Saved records · read only", color = MutedGold, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Brief", "Sources", "Materials").forEach { item ->
                            FilterChip(selected = tab == item, onClick = { tab = item },
                                label = { Text(item) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    key(tab) {
                        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                            when (tab) {
                                "Sources" -> {
                                    if (task.workspace.references.isEmpty()) Text("No saved sources yet.", color = MutedText)
                                    task.workspace.references.forEach { source ->
                                        val unique = WritingContextPolicy.source(task.workspace, source.id)
                                        D32ContextSource(unique, if (unique == null) "Ambiguous source record" else "")
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                                "Materials" -> {
                                    if (task.workspace.assets.isEmpty()) Text("No saved materials yet.", color = MutedText)
                                    task.workspace.assets.forEach { asset ->
                                        val unique = WritingContextPolicy.material(task.workspace, asset.id)
                                        D32ContextMaterial(unique, if (unique == null) "Ambiguous material record" else "")
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                                else -> {
                                    val fields = WritingContextPolicy.brief(task)
                                    if (fields.isEmpty()) Text("No saved creative brief yet.", color = MutedText)
                                    fields.forEach { D32ContextText(it.label, it.value) }
                                    val saved = task.workspace.scriptStudio
                                    if (saved != null) {
                                        val opening = WritingStudioPolicy.opening(saved)
                                        D32ContextText(if (opening.explicitlySelected) "Saved selected opening"
                                            else "Saved default opening preview", opening.text)
                                    } else D32ContextText("Saved legacy opening", task.workspace.hook)
                                }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } })
    }
}

@Composable
internal fun D32SectionWritingContext(task: CreatorTask, beats: List<CreatorScriptBeat>, beatId: String) {
    val records = WritingContextPolicy.observations(task, beats, beatId)
    var open by rememberSaveable(task.id, task.workspace.revision, beatId) { mutableStateOf(false) }
    if (records.isEmpty()) {
        Text("No linked saved observations for this section.", color = MutedText, fontSize = 12.sp)
        return
    }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .testTag("d32-section-context")) { Text("Research context · ${records.size} observations") }
    if (open) AlertDialog(onDismissRequest = { open = false }, containerColor = CinemaSurfaceRaised,
        title = { Text("Linked research", color = ProjectorIvory) },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text("Saved observations · not independently verified", color = MutedGold, fontSize = 12.sp)
                records.forEach { linked ->
                    val item = linked.record.evidence
                    Spacer(Modifier.height(12.dp))
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = CinemaSurface,
                        border = BacklotUX10Tokens.quietBorder(CinemaLine)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(linked.ownerLabel, color = MutedGold, fontSize = 12.sp)
                            if (!linked.identityAvailable)
                                Text("Record identity needs review · no editing destination", color = MutedText, fontSize = 12.sp)
                            Text(item.claim, color = ProjectorIvory, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            D32ContextText("Context and notes", item.notes)
                            D32ContextText("Timecode / version", item.timecode)
                            D32ContextSource(linked.source, if (item.referenceId.isBlank()) "Not linked"
                                else "Unavailable · original pointer retained")
                            D32ContextMaterial(linked.material, if (item.assetId.isBlank()) "Not linked"
                                else "Unavailable · original pointer retained")
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } })
}

@Composable
private fun D32ContextText(label: String, value: String) {
    if (value.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(label, color = MutedGold, fontSize = 12.sp)
        Text(value, color = ProjectorIvory, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun D32ContextSource(source: CreatorProjectReference?, missing: String) {
    val context = LocalContext.current
    var error by remember(source) { mutableStateOf<String?>(null) }
    D32ContextText("Source", source?.let { it.label.ifBlank { it.url } } ?: missing)
    if (source != null) {
        D32ContextText("Saved URL", source.url)
        if (CreatorWorkspaceLinkRules.isWebUrl(source.url))
            TextButton(onClick = { error = CreatorWorkspaceExternalOpen.openSource(context, source.url) }) { Text("Open source") }
        else Text("Saved link cannot be opened safely.", color = MutedText, fontSize = 12.sp)
    }
    error?.let { Text(it, color = RecRed, fontSize = 12.sp) }
}

@Composable
private fun D32ContextMaterial(asset: CreatorProjectAsset?, missing: String) {
    val context = LocalContext.current
    var error by remember(asset) { mutableStateOf<String?>(null) }
    D32ContextText("Material", asset?.let { it.label.ifBlank { it.location } } ?: missing)
    if (asset != null) {
        D32ContextText("Type", asset.kind.name)
        D32ContextText("Saved notes", asset.notes)
        if (CreatorWorkspaceLinkRules.isAssetLocation(asset.location))
            TextButton(onClick = { error = CreatorWorkspaceExternalOpen.openAsset(context, asset.location) }) { Text("Open material") }
        else Text("Saved material location is unavailable or unsupported.", color = MutedText, fontSize = 12.sp)
    }
    error?.let { Text(it, color = RecRed, fontSize = 12.sp) }
}
