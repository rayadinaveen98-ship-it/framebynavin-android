package com.framebynavin.app.cloud

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.personal.*
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.LinkOption

/** Local routing only; a decoded mode is not a recovery authorization. */
internal object CoveredCloudRecoveryRoute {
    fun pending(context: Context): Boolean = mode(context) != null

    fun mode(context: Context): Phase1V2RestoreMode? {
        val root = Phase1V2RecoveryRoots.alongsideLegacy(
            StabilizationPersonalMutationGate.journalRootFor(context.applicationContext))
        if (Files.notExists(root.toPath(), LinkOption.NOFOLLOW_LINKS)) return null
        return runCatching {
            Phase1V2RestoreWriteAheadJournal(root).inspectAfterRestart()?.mode?.takeIf {
                it == Phase1V2RestoreMode.COVERED_CLOUD_REPLACEMENT ||
                    it == Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK
            }
        }.getOrNull()
    }
}

/** Review state and passwords are process-memory only, never saved in Bundle,
 * preferences or WorkManager. The manager revalidates every reviewed digest. */
@Composable
internal fun CoveredCloudReplacementAction(
    enabled: Boolean,
    recoveryOnly: Boolean,
    onBusyChanged: (Boolean) -> Unit,
    onStateChanged: () -> Unit,
) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val account = remember(app) { CloudSyncManager(app) }
    val manager = remember(app) { PersonalCloudV2SyncManager(app) }
    var recoveryMode by remember { mutableStateOf(CoveredCloudRecoveryRoute.mode(app)) }
    val pending = recoveryMode != null
    var chooseOriginal by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<PersonalCloudV2SyncManager.ReviewedReplacement?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var showConfirmation by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    var scopeConfirmed by remember { mutableStateOf(false) }
    var deviceConfirmed by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passwordAgain by remember { mutableStateOf("") }

    fun clearConsent() {
        password = ""
        passwordAgain = ""
        confirmed = false
        scopeConfirmed = false
        deviceConfirmed = false
        showConfirmation = false
        chooseOriginal = false
    }

    fun finishOperation() {
        review = null
        clearConsent()
        recoveryMode = CoveredCloudRecoveryRoute.mode(app)
        onStateChanged()
        busy = false
        onBusyChanged(false)
    }

    if (!pending && (recoveryOnly || !PersonalCloudV2ReleaseGate.CERTIFIED)) return

    Column(Modifier.fillMaxWidth().testTag("covered-cloud-review"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pending) {
            Text("Interrupted Personal cloud replacement", color = ProjectorIvory)
            Text("The original and approved target are retained locally. Resume uses those encrypted copies, not a newer cloud download. Do not uninstall or clear app storage.", color = MutedText, fontSize = 12.sp)
            if (recoveryMode == Phase1V2RestoreMode.COVERED_CLOUD_REPLACEMENT) {
                Button(onClick = { clearConsent(); showConfirmation = true },
                    enabled = enabled && !busy,
                    modifier = Modifier.fillMaxWidth().testTag("covered-cloud-resume")) { Text("RESUME CLOUD TARGET") }
            }
            OutlinedButton(onClick = { clearConsent(); chooseOriginal = true; showConfirmation = true },
                enabled = enabled && !busy,
                modifier = Modifier.fillMaxWidth().testTag("covered-cloud-original")) {
                Text(if (recoveryMode == Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK)
                    "CONTINUE ORIGINAL RECOVERY" else "RESTORE ORIGINAL PHONE COPY")
            }
            if (recoveryMode == Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK) {
                Text("Original recovery has already been chosen. The cloud target cannot be resumed.", color = MutedGold, fontSize = 12.sp)
            }
        } else {
            Text("Review Personal cloud copy", color = ProjectorIvory)
            Text("Compare reminders, exact Done history and single-activity challenges. Spaces, Groups, journals, photos and other unsupported domains are not replaced.", color = MutedText, fontSize = 12.sp)
            OutlinedButton(onClick = {
                clearConsent()
                review = null
                status = null
                val identity = account.workIdentity()
                if (identity == null) {
                    status = "Sign in again before reviewing."
                } else {
                    busy = true
                    onBusyChanged(true)
                    scope.launch {
                        try {
                            review = manager.reviewReplacement(identity)
                            status = null
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            review = null
                            status = "Could not confirm a safe replacement. Review account, connection and linked records."
                        } finally {
                            busy = false
                            onBusyChanged(false)
                        }
                    }
                }
            }, enabled = enabled && !busy, modifier = Modifier.fillMaxWidth().testTag("covered-cloud-inspect")) { Text("REVIEW CLOUD COPY") }

            review?.let { selected ->
                val changes = selected.nativeReview
                fun summary(value: PersonalCloudV2ReplacementPolicy.ChangeCounts) =
                    "${value.added} added · ${value.edited} changed · ${value.removed} removed"
                Text("Reviewed cloud revision ${selected.remoteRevision}", color = MutedGold, fontSize = 12.sp)
                Text("Reminders: ${summary(changes.reminders)}", color = ProjectorIvory, fontSize = 12.sp)
                Text("Completion receipts: ${summary(changes.completions)}", color = ProjectorIvory, fontSize = 12.sp)
                Text("21-day challenges: ${summary(changes.challenges)}", color = ProjectorIvory, fontSize = 12.sp)
                Button(onClick = { clearConsent(); showConfirmation = true },
                    enabled = enabled && !busy && changes.originalDigest != changes.targetDigest,
                    modifier = Modifier.fillMaxWidth().testTag("covered-cloud-choose")) { Text("REPLACE COVERED RECORDS") }
            }
        }
        status?.let { Text(it, color = MutedGold, fontSize = 12.sp) }
    }

    if (showConfirmation) {
        val resume = pending
        val returnOriginal = resume && chooseOriginal
        val selected = review
        AlertDialog(
            onDismissRequest = { if (!busy) clearConsent() },
            containerColor = CinemaSurfaceRaised,
            title = { Text(if (returnOriginal) "Restore original phone copy?"
                else if (resume) "Resume approved replacement?" else "Replace phone records?", color = ProjectorIvory) },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (returnOriginal) "Restore the authenticated original phone records. This direction cannot switch back to the interrupted cloud target. The cloud copy itself is not changed."
                        else if (resume) "Use the recovery passphrase you created for the interrupted transaction."
                        else "Changed and removed records will be replaced by the reviewed cloud copy. Keep this new recovery passphrase; Backlot cannot recover it for you.", color = MutedText, fontSize = 12.sp)
                    OutlinedTextField(value = password, onValueChange = { if (it.length <= 1024) password = it },
                        enabled = !busy, singleLine = true, label = { Text("Recovery passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("covered-cloud-password"))
                    if (!resume) {
                        OutlinedTextField(value = passwordAgain, onValueChange = { if (it.length <= 1024) passwordAgain = it },
                            enabled = !busy, singleLine = true, label = { Text("Repeat passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = scopeConfirmed, onCheckedChange = { scopeConfirmed = it }, enabled = !busy)
                            Text("I understand this is not a complete backup.", color = MutedText, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = deviceConfirmed, onCheckedChange = { deviceConfirmed = it }, enabled = !busy)
                            Text("Changed records may need new alarm and music settings.", color = MutedText, fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmed, onCheckedChange = { confirmed = it }, enabled = !busy)
                        Text(if (returnOriginal) "I approve restoring the exact original phone copy."
                            else if (resume) "Resume the already approved target." else "I approve these additions, edits and removals.", color = MutedText, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && !busy && confirmed && password.length >= 12 &&
                    (resume || (selected != null && password == passwordAgain && scopeConfirmed && deviceConfirmed)),
                    onClick = {
                        if (!resume && selected == null) return@TextButton
                        val secret = password.toCharArray()
                        clearConsent()
                        busy = true
                        onBusyChanged(true)
                        scope.launch {
                            try {
                                status = if (resume) {
                                    val coordinator = Phase1V2OwnerRestoreCoordinator(app)
                                    val done = if (returnOriginal) coordinator.rollbackCoveredCloudReplacement(secret, true)
                                        else coordinator.resumeCoveredCloudReplacement(secret, true)
                                    if (done.deliveryAttentionNeeded) "Local recovery finished. Check alarm delivery."
                                    else if (returnOriginal) "Original phone copy restored. Cloud copy unchanged; review before syncing."
                                    else "Local recovery finished. Sync again to confirm the cloud copy."
                                } else {
                                    when (val result = manager.replaceReviewed(requireNotNull(selected), secret, true, true, true)) {
                                        is PersonalCloudResult.Restored -> if (result.needsAttention)
                                            "Reviewed records restored. Check alarm delivery." else "Reviewed records restored and cloud copy confirmed."
                                        is PersonalCloudResult.Failure -> result.message
                                        else -> "Review synchronization status again."
                                    }
                                }
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                status = "Replacement not confirmed. If recovery is pending, use the retained copies; do not repeat the import."
                            } finally {
                                secret.fill('\u0000')
                                finishOperation()
                            }
                        }
                    }, modifier = Modifier.testTag("covered-cloud-confirm")) { Text(if (returnOriginal) "RESTORE ORIGINAL" else if (resume) "RESUME" else "REPLACE", color = RecRed) }
            },
            dismissButton = { TextButton(onClick = { clearConsent() }, enabled = !busy) { Text("CANCEL") } },
        )
    }
}
