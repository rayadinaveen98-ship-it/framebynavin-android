package com.framebynavin.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import android.net.Uri
import com.framebynavin.app.data.V341UnifiedBackupManager
import com.framebynavin.app.data.V341UnifiedRestoreInspection
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only reads a selected archive. This UI cannot authorize a live restore. */
@Composable
internal fun V381UnifiedRestorePreviewAction(enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { V341UnifiedBackupManager(context.applicationContext) }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<V341UnifiedRestoreInspection?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picking = false
        passphrase = ""
        preview = null
        selected = uri?.takeIf { it.scheme == "content" }
        message = if (selected == null) "No backup selected. No restore was performed." else null
    }

    OutlinedButton(
        onClick = {
            selected = null
            preview = null
            message = null
            picking = true
            try {
                picker.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
            } catch (_: Exception) {
                picking = false
                message = "Could not open file picker. No restore was performed."
            }
        },
        enabled = enabled && !picking && !busy && selected == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v381-select-archive"),
    ) { Text("Inspect encrypted backup") }

    Text(
        "Inspection checks the file and compares supported Personal records. It does not replace, merge or schedule anything.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
    )
    message?.let {
        Text(it, color = ProjectorIvory, fontSize = 12.sp,
            modifier = Modifier.testTag("v381-inspection-message"))
    }

    preview?.let { result ->
        val creator = result.backup.creator
        val personal = result.backup.personal
        val diff = result.personalDiff
        Column(
            Modifier.fillMaxWidth().testTag("v381-inspection-preview"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Authenticated archive", color = ProjectorIvory)
            Text(
                "Creator replacement preview: ${creator.projectCount} projects, ${creator.ideaCount} ideas, " +
                    "${creator.personalFrameCount} original Best Frames. This is not a comparison of current Creator data.",
                color = MutedText, fontSize = 12.sp,
            )
            Text("Personal archive: ${personal.label}", color = MutedText, fontSize = 12.sp)
            Text(
                "Personal comparison: ${diff.proposedAdditions} proposed additions, ${diff.conflicts} conflicts.",
                color = ProjectorIvory, fontSize = 12.sp,
            )
            if (diff.needsOwnerReview) {
                Text("Some Personal records require owner review. Nothing was changed.",
                    color = MutedGold, fontSize = 12.sp)
            }
            Text(
                "External project references: ${creator.externalProjectAssetCount}. " +
                    "External file bytes and custom reminder media are not guaranteed. " +
                    "This preview is temporary and may become outdated if local data changes.",
                color = MutedText, fontSize = 12.sp,
            )
            TextButton(onClick = { preview = null; message = null }) { Text("Clear preview") }
        }
    }

    // Deliberately unconditional disabled control: no live-write callback exists.
    TextButton(
        onClick = {}, enabled = false,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v381-restore-disabled"),
    ) { Text("Restore all data — unavailable") }

    if (selected != null && !busy) {
        AlertDialog(
            onDismissRequest = { selected = null; passphrase = "" },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Unlock backup for inspection") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the original backup passphrase. Inspection does not change your data.")
                    OutlinedTextField(
                        value = passphrase, onValueChange = { passphrase = it.take(256) },
                        label = { Text("Backup passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("v381-passphrase"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = passphrase.length >= 12,
                    onClick = {
                        val uri = selected ?: return@TextButton
                        val secret = passphrase.toCharArray()
                        passphrase = ""
                        selected = null
                        preview = null
                        message = null
                        busy = true
                        scope.launch {
                            try {
                                preview = withContext(Dispatchers.IO) {
                                    check(!com.framebynavin.app.data.V382RecoveryEvidenceGuard.blocksNewOperations(context)) { "Combined recovery evidence exists" }
                                    requireNotNull(context.contentResolver.openInputStream(uri))
                                        .buffered().use { manager.inspectRestore(secret, it) }
                                }
                                message = "Inspection finished. No restore was performed."
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = "Inspection could not finish. Check the passphrase, file integrity, available storage or pending recovery. No restore was performed."
                            } finally {
                                secret.fill('\u0000')
                                busy = false
                            }
                        }
                    },
                ) { Text("Verify and inspect") }
            },
            dismissButton = {
                TextButton(onClick = { selected = null; passphrase = "" }) { Text("Cancel") }
            },
        )
    }

    if (busy) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Inspecting backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Keep Backlot open while the encrypted archive is authenticated and inspected.")
                }
            },
            confirmButton = {},
        )
    }
}
