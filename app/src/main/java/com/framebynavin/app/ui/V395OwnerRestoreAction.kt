package com.framebynavin.app.ui

import android.content.Context
import android.net.Uri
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
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class RestoreAction {
    REVIEW_FILE, REVIEW_RETAINED, RESERVE, EXECUTE, CONTINUE, ORIGINAL, FINALIZE, CANCEL, DISCARD
}

private data class RestoreState(
    val checkpoint: V344UnifiedRestoreCheckpoint?,
    val prepared: Boolean,
    val stagedCopies: Boolean,
    val blocked: Boolean,
    val proof: V377UnifiedFinalReadOnlyProof?,
    val release: V379UnifiedReleaseRecord?,
    val direction: V347OwnerRecoveryChoice?,
    val directionUnknown: Boolean,
    val unreadable: Boolean = false,
)

private suspend fun readRestoreState(app: Context): RestoreState = withContext(Dispatchers.IO) {
    val journal = V344UnifiedRestoreJournal(app)
    val inspection = journal.inspectAfterRestart()
    val cp = if (inspection is V344UnifiedRestoreJournal.Inspection.OwnerRecoveryRequired)
        journal.requireCheckpointReadOnly() else null
    val preparation = V342UnifiedRestorePreparationStore(app).status()
    val escrow = V343UnifiedRecoveryEscrow(app).status()
    val proof = V378UnifiedVerifiedEvidenceJournal(app).inspect()
    val release = V379UnifiedReleaseJournal(app).inspect()
    val decision = if (cp != null && proof == null)
        V347OwnerRecoveryDecisionJournal(app).readOnlyStatus() else
        V347OwnerRecoveryDecisionJournal.ReadState.None
    val direction = when (decision) {
        is V347OwnerRecoveryDecisionJournal.ReadState.Recorded -> decision.choice.choice
        is V347OwnerRecoveryDecisionJournal.ReadState.CreatorWrittenRetained -> decision.choice.choice
        else -> null
    }
    RestoreState(cp, preparation is V342UnifiedRestorePreparationStore.Status.ChecksumMatched,
        preparation != V342UnifiedRestorePreparationStore.Status.None ||
            escrow != V343UnifiedRecoveryEscrow.Status.None,
        V382RecoveryEvidenceGuard.blocksNewOperations(app), proof, release, direction,
        decision == V347OwnerRecoveryDecisionJournal.ReadState.NeedsOwnerReview,
        inspection == V344UnifiedRestoreJournal.Inspection.UnreadableRecoveryEvidence)
}

private fun RestoreAction.requiresConsent(): Boolean =
    this in setOf(RestoreAction.RESERVE, RestoreAction.EXECUTE, RestoreAction.CONTINUE)

/** Lab-only integration candidate. Existing controller and journals remain the
 * authority; no UI state or password is persisted. Production stays disabled
 * until the exact integrated source passes acceptance.
 */
@Composable
internal fun V395OwnerRestoreAction(enabled: Boolean, onStateChanged: () -> Unit, onBusyChanged: (Boolean) -> Unit = {}) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val flow = remember(app) { V392OwnerRestoreFlow(app) }
    var state by remember { mutableStateOf<RestoreState?>(null) }
    var review by remember { mutableStateOf<V392OwnerRestoreFlow.Review?>(null) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var action by remember { mutableStateOf<RestoreAction?>(null) }
    var password by remember { mutableStateOf("") }
    var approvals by remember { mutableStateOf(List(4) { false }) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    fun ask(next: RestoreAction) {
        if (!enabled || busy || picking) return
        password = ""
        approvals = List(4) { false }
        action = next
    }
    LaunchedEffect(refresh) {
        state = null
        state = try {
            readRestoreState(app)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            RestoreState(null, false, false, true, null, null, null, true, true)
        }
        onStateChanged()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        picking = false
        uri = selected?.takeIf { it.scheme == "content" }
        if (uri != null) ask(RestoreAction.REVIEW_FILE)
        else message = "No backup selected."
    }
    val current = state
    val available = enabled && !busy && !picking && action == null && current != null
    val cp = current?.checkpoint
    val proof = current?.proof
    val release = current?.release
    val terminal = release?.step == V379ReleaseStep.ALARMS_RECONCILED
    val canSelect = current != null && !current.unreadable && !current.blocked &&
        cp == null && (proof == null && release == null || terminal)
    val canDiscard = current != null && !current.unreadable && cp == null &&
        current.stagedCopies && proof == null && release == null

    Column(Modifier.fillMaxWidth().testTag("v395-restore-root"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Restore supported data from one encrypted Backlot backup. Creator records are replaced; compatible Personal records are added. Original external files and custom reminder media are not guaranteed.",
            color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
        message?.let { Text(it, color = ProjectorIvory, fontSize = 12.sp,
            modifier = Modifier.testTag("v395-message")) }
        when {
            current == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            current.unreadable || current.directionUnknown ->
                Text("Recovery evidence needs review. Do not clear app storage or uninstall. No automatic repair is available.",
                    color = MutedGold, fontSize = 12.sp)
            release != null && release.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal -> {
                Text(if (terminal) "Recovery verified and reminder reconciliation recorded."
                    else "Data verified. Reminder reconciliation is pending.",
                    color = ProjectorIvory, fontSize = 12.sp)
            }
            proof != null -> {
                Text(if (proof.outcome == V377VerifiedOwnerOutcome.ORIGINAL_RESTORED)
                    "Original data verified. Finalization required."
                    else "Restored data verified. Finalization required.",
                    color = ProjectorIvory, fontSize = 12.sp)
                RestoreButton("Finalize verified recovery", "v395-finalize", available) {
                    ask(RestoreAction.FINALIZE)
                }
            }
            cp != null -> {
                Text("Unfinished restoration. Review the retained recovery before continuing.",
                    color = MutedGold, fontSize = 12.sp)
                if (cp.step == V344UnifiedRestoreStep.PREPARED_NO_WRITES) {
                    RestoreButton("Start prepared restoration", "v395-execute", available) {
                        ask(RestoreAction.EXECUTE)
                    }
                    RestoreButton("Cancel unwritten restoration", "v395-cancel", available) {
                        ask(RestoreAction.CANCEL)
                    }
                } else {
                    if (cp.step != V344UnifiedRestoreStep.BEFORE_CREATOR &&
                        current.direction != V347OwnerRecoveryChoice.REQUEST_REVERSE_ORIGINAL) {
                        RestoreButton("Continue selected restoration", "v395-continue", available) {
                            ask(RestoreAction.CONTINUE)
                        }
                    }
                    if (current.direction != V347OwnerRecoveryChoice.REQUEST_FORWARD_TARGET) {
                        RestoreButton("Recover original data", "v395-original", available) {
                            ask(RestoreAction.ORIGINAL)
                        }
                    }
                    Text("Only supported recovery checkpoints can proceed. If recovery is rejected, keep the retained files.",
                        color = MutedText, fontSize = 12.sp)
                }
            }
            current.prepared -> {
                val inspected = review
                if (inspected == null) {
                    RestoreButton("Review retained backup", "v395-review-retained", available) {
                        ask(RestoreAction.REVIEW_RETAINED)
                    }
                } else {
                    val creator = inspected.inspection.backup.creator
                    val diff = inspected.inspection.personalDiff
                    Text("Authenticated backup: ${creator.projectCount} projects, ${creator.ideaCount} ideas, ${creator.personalFrameCount} Best Frames.",
                        color = ProjectorIvory, fontSize = 12.sp,
                        modifier = Modifier.testTag("v395-reviewed"))
                    Text("Personal: ${diff.proposedAdditions} additions, ${diff.conflicts} conflicts. External project references: ${creator.externalProjectAssetCount}.",
                        color = MutedText, fontSize = 12.sp)
                    RestoreButton("Protect original and prepare restore", "v395-reserve",
                        available && diff.eligibleForOwnerReviewedAdditivePlanning) {
                        ask(RestoreAction.RESERVE)
                    }
                }
            }
            current.blocked -> Text("Existing staged or recovery evidence needs attention.",
                color = MutedGold, fontSize = 12.sp)
        }
        if (canSelect) {
            RestoreButton("Choose encrypted backup", "v395-select", available) {
                review = null
                message = null
                picking = true
                try { picker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) }
                catch (_: Exception) { picking = false; message = "Could not open file picker." }
            }
        }
        if (canDiscard) {
            RestoreButton("Discard unwritten staged copies", "v395-discard", available) {
                ask(RestoreAction.DISCARD)
            }
        }
        TextButton(onClick = { review = null; state = null; refresh++ }, enabled = available,
            modifier = Modifier.testTag("v395-refresh")) { Text("Refresh recovery status") }
    }

    action?.let { requested ->
        val consentNeeded = requested.requiresConsent()
        val needsPassword = requested != RestoreAction.DISCARD
        val title = when (requested) {
            RestoreAction.REVIEW_FILE, RestoreAction.REVIEW_RETAINED -> "Unlock and review backup"
            RestoreAction.RESERVE -> "Protect original data"
            RestoreAction.EXECUTE -> "Approve restoration"
            RestoreAction.CONTINUE -> "Continue interrupted restoration"
            RestoreAction.ORIGINAL -> "Recover original data"
            RestoreAction.FINALIZE -> "Finalize verified recovery"
            RestoreAction.CANCEL -> "Cancel before live writes"
            RestoreAction.DISCARD -> "Discard staged copies?"
        }
        AlertDialog(
            onDismissRequest = { action = null; password = ""; uri = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when (requested) {
                        RestoreAction.DISCARD -> "Discard only the temporary selected backup and original escrow on this phone. Live data and your external backup are not deleted. Active written recovery cannot be discarded."
                        RestoreAction.CANCEL -> "Cancel only if no live writes began. Encrypted copies remain for separate review or discard."
                        RestoreAction.FINALIZE -> "Keep the verified data, retain recovery archives and reconcile reminders."
                        RestoreAction.ORIGINAL -> "Use the retained encrypted original to recover the earlier data. This may replace partially restored records."
                        else -> "Use the passphrase of this restoration's encrypted backup. Older unsupported recordings may block restoration before live writes."
                    })
                    if (needsPassword) OutlinedTextField(
                        value = password, onValueChange = { password = it.take(256) },
                        label = { Text("Backup passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("v395-password"))
                    if (consentNeeded) {
                        listOf("Replace supported Creator records", "Add compatible Personal records",
                            "I understand external media limitations", "Retain encrypted original recovery copy")
                            .forEachIndexed { i, label ->
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Checkbox(checked = approvals[i], onCheckedChange = { checked ->
                                        approvals = approvals.mapIndexed { index, old -> if (index == i) checked else old }
                                    }, modifier = Modifier.testTag("v395-consent-$i"))
                                    Text(label, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                }
                            }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && (!needsPassword || password.length >= 12) &&
                    (!consentNeeded || approvals.all { it }),
                    modifier = Modifier.testTag("v395-confirm"),
                    onClick = {
                        val secret = password.toCharArray()
                        val consent = V392OwnerRestoreFlow.Consent(
                            approvals[0], approvals[1], approvals[2], approvals[3])
                        val selected = uri
                        val reviewed = review
                        password = ""; uri = null; action = null; busy = true; onBusyChanged(true); message = null
                        scope.launch {
                            try {
                                message = when (requested) {
                                    RestoreAction.REVIEW_FILE -> {
                                        review = flow.prepareForReview(requireNotNull(selected), secret, true)
                                        "Backup authenticated. No live data changed."
                                    }
                                    RestoreAction.REVIEW_RETAINED -> {
                                        review = flow.reviewPrepared(secret)
                                        "Retained backup authenticated. No live data changed."
                                    }
                                    RestoreAction.RESERVE -> {
                                        flow.protectOriginalAndReserve(requireNotNull(reviewed).source, secret, consent)
                                        review = null
                                        "Original protected. Restoration has not started."
                                    }
                                    RestoreAction.EXECUTE -> {
                                        flow.executeReserved(requireNotNull(cp), secret, consent)
                                        "Data verified. Finalize to complete recovery."
                                    }
                                    RestoreAction.CONTINUE -> {
                                        flow.recoverInterrupted(requireNotNull(cp), secret,
                                            V392OwnerRestoreFlow.RecoveryDirection.CONTINUE_SELECTED, true, consent)
                                        "Data verified. Finalize to complete recovery."
                                    }
                                    RestoreAction.ORIGINAL -> {
                                        flow.recoverInterrupted(requireNotNull(cp), secret,
                                            V392OwnerRestoreFlow.RecoveryDirection.RESTORE_ORIGINAL, true)
                                        "Original data verified. Finalize to complete recovery."
                                    }
                                    RestoreAction.FINALIZE -> {
                                        val result = flow.finalizeVerified(requireNotNull(proof).transactionId, secret, true)
                                        if (result.step == V379ReleaseStep.ALARMS_RECONCILED)
                                            "Verified recovery finalized and reminder reconciliation recorded."
                                        else "Finalization recorded. Check recovery status for reminder reconciliation."
                                    }
                                    RestoreAction.CANCEL -> {
                                        flow.cancelUnwritten(requireNotNull(cp), secret, true)
                                        "Unwritten restoration cancelled. Encrypted copies remain."
                                    }
                                    RestoreAction.DISCARD -> {
                                        flow.discardUnwrittenCopies(true); review = null
                                        "Unwritten staged copies discarded."
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                review = null
                                message = if (requested == RestoreAction.RESERVE &&
                                    failure.message.orEmpty().contains("Unknown, altered or partial Voice Idea copy"))
                                    "Older or unverified recordings prevented restoration before live writes. Your data is preserved. Review or discard the unwritten staged copies."
                                else "The requested step could not finish. Check the passphrase, backup integrity, storage and recovery status. Do not uninstall or clear app storage."
                            } finally {
                                secret.fill('\u0000')
                                state = null
                                onStateChanged()
                                refresh++
                                busy = false
                                onBusyChanged(false)
                            }
                        }
                    }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { action = null; password = ""; uri = null }) {
                Text("Cancel")
            } },
        )
    }
    if (busy) AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false,
            securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Working on recovery") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Keep Backlot open. Recovery status is retained if restoration is interrupted.")
        } }, confirmButton = {},
    )
}

@Composable
private fun RestoreButton(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) { Text(label) }
}
