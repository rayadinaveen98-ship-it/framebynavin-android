package com.framebynavin.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.cloud.CloudOperationResult
import com.framebynavin.app.cloud.CloudSyncActivity
import com.framebynavin.app.cloud.CloudSyncManager
import com.framebynavin.app.cloud.CreatorCloudSyncManager
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import java.text.DateFormat
import java.util.Date
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Build269 owner-preview privacy hub. This does NOT submit an account-deletion
 * request: the verified server-side auth/storage deletion pipeline and public
 * request webpage are not live. No unverified privacy-policy link is shown.
 */
class V269DataPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FrameByNavinTheme { V269DataPrivacyScreen(onClose = ::finish) }
        }
    }
}

internal object V269DataPrivacyPolicy {
    const val CREATOR_SCOPE = "Creator exports cover supported projects and app-owned recordings. Keep original project files and external media separately."
    const val PERSONAL_SCOPE = "Personal Reminders use a separate backup. The exported JSON contains reminder names and notes and is not encrypted."
    const val CLOUD_SCOPE = "Cloud sync uses separate account-private Creator and Personal records. Single-activity challenge progress is not supported by Personal cloud sync; it blocks that operation. Original Best Frames, custom music files and device-only alarm tokens do not sync. Android permissions must be granted per phone. Signing out does not erase cloud or phone data."
    const val DELETION_STATUS = "Full Backlot account deletion is not available in this preview. No deletion request can be submitted here. Signing out or deleting a Creator backup is not the same as deleting an account."
    const val NO_DELETION_SENT = "No account deletion request was sent."
}

@Composable
internal fun V269DataPrivacyScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { CloudSyncManager(context.applicationContext) }
    var session by remember { mutableStateOf(manager.localState().session) }
    val cloud = remember(context) { CreatorCloudSyncManager(context.applicationContext) }
    var cloudStatus by remember { mutableStateOf(cloud.status()) }
    var recoveryBlocked by remember { mutableStateOf(V382RecoveryEvidenceGuard.blocksNewOperations(context)) }
    var signingOut by remember { mutableStateOf(false) }
    var restoreBusy by remember { mutableStateOf(false) }
    var coveredRecovery by remember { mutableStateOf(com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(context)) }
    androidx.activity.compose.BackHandler(enabled = restoreBusy) { /* preserve active recovery */ }
    var showSignOutConfirmation by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // Re-read the encrypted local session when returning from the account manager.
    // remember { ... } alone would leave this screen showing the previous account.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, manager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val refreshed = manager.localState().session
                if (refreshed?.userId != session?.userId) {
                    // Never keep a confirmation or success message for a different account.
                    showSignOutConfirmation = false
                    message = null
                }
                session = refreshed
                cloudStatus = cloud.status()
                recoveryBlocked = V382RecoveryEvidenceGuard.blocksNewOperations(context)
                coveredRecovery = com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(Modifier.fillMaxSize().testTag("v269-privacy-root"), color = CinemaBlack) {
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, enabled = !restoreBusy) {
                    Icon(Icons.Outlined.ArrowBack, "Back to Backlot", tint = ProjectorIvory)
                }
                Column(Modifier.weight(1f)) {
                    Text("YOUR DATA", color = MutedGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Data & Privacy", color = ProjectorIvory, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Outlined.Shield, null, tint = MutedGold)
            }

            V269PrivacyCard("Your data stays yours") {
                Text(
                    "Backlot keeps your projects and personal reminders on this device. Optional connected features may send Creator information to their providers.",
                    color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                )
            }

            if (recoveryBlocked) {
                V269PrivacyCard("Recovery needs attention") {
                    Text(
                        "Unfinished restore recovery evidence exists. New unified backup, inspection and in-app device reset are blocked to protect the retained data. Do not clear app storage or uninstall while recovery is unresolved.",
                        color = MutedGold, fontSize = 12.sp, lineHeight = 18.sp,
                        modifier = Modifier.testTag("v382-recovery-blocked"),
                    )
                }
            }

            V269PrivacyCard("Connected account & cloud") {
                Text(
                    session?.let { "Saved account: ${it.email}" } ?: "No Creator cloud account is connected.",
                    color = ProjectorIvory, fontSize = 12.sp,
                )
                Text(V269DataPrivacyPolicy.CLOUD_SCOPE, color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
                if (session != null && cloudStatus.signedIn && cloudStatus.email == session?.email) {
                    val statusText = when {
                        cloudStatus.needsResolution -> "Creator sync needs your review."
                        !cloudStatus.lastError.isNullOrBlank() -> "Creator sync needs attention."
                        cloudStatus.lastSuccessMillis > 0L -> "Last recorded Creator sync: " +
                            DateFormat.getDateTimeInstance().format(Date(cloudStatus.lastSuccessMillis))
                        else -> "No confirmed Creator sync recorded on this phone."
                    }
                    Text(statusText, color = ProjectorIvory, fontSize = 12.sp,
                        modifier = Modifier.testTag("v269-creator-sync-status"))
                }
                Text("This is local account status, not verification of a complete backup.", color = MutedText, fontSize = 12.sp)
                OutlinedButton(
                    onClick = { context.startActivity(Intent(context, CloudSyncActivity::class.java)) },
                    enabled = !signingOut && !restoreBusy && !recoveryBlocked,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v269-open-cloud"),
                ) { Text("Open existing backup & sync") }
                if (session != null) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { showSignOutConfirmation = true },
                        enabled = !signingOut && !restoreBusy && !recoveryBlocked,
                        modifier = Modifier.fillMaxWidth().testTag("v269-sign-out"),
                    ) {
                        Icon(Icons.Outlined.Logout, null)
                        Spacer(Modifier.width(8.dp))
                        Text("SIGN OUT (KEEP LOCAL DATA)")
                    }
                }
            }

            V269PrivacyCard("Back up your data") {
                Text(
                    "Create one encrypted portable copy of supported Creator and Personal data. Keep original external project files and custom reminder media separately. The two domains are captured sequentially.",
                    color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                )
                V380UnifiedBackupAction(enabled = !signingOut && !recoveryBlocked && !restoreBusy)
                V384DriveBackupPreferences(accountUserId = session?.userId, enabled = !signingOut && !recoveryBlocked && !restoreBusy)
            }

            V269PrivacyCard("Restore your data") {
                if (coveredRecovery) {
                    com.framebynavin.app.cloud.CoveredCloudReplacementAction(
                        enabled = !signingOut && !restoreBusy,
                        recoveryOnly = true,
                        onBusyChanged = { restoreBusy = it },
                        onStateChanged = {
                            recoveryBlocked = V382RecoveryEvidenceGuard.blocksNewOperations(context)
                            coveredRecovery = com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(context)
                            if (!recoveryBlocked) message = "Local recovery completed. Check reminder delivery and sync again before assuming the cloud is current."
                        },
                    )
                } else if (context.packageName == "com.framebynavin.app.lab") {
                    V395OwnerRestoreAction(
                        enabled = !signingOut,
                        onStateChanged = {
                            recoveryBlocked = V382RecoveryEvidenceGuard.blocksNewOperations(context)
                        },
                        onBusyChanged = { restoreBusy = it },
                    )
                } else {
                    Text(
                        "Inspect an encrypted backup before recovery. Actual combined restore remains unavailable until integrated safety checks pass.",
                        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                    )
                    V381UnifiedRestorePreviewAction(enabled = !signingOut && !recoveryBlocked && !restoreBusy)
                }
            }

            V269PrivacyCard("Manage backups") {
                Text(
                    "Review retained local Creator recovery copies. These are separate from encrypted unified exports and Google Drive copies.",
                    color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                )
                OutlinedButton(
                    onClick = { context.startActivity(Intent(context, RecoveryCopiesActivity::class.java)) },
                    enabled = !signingOut && !recoveryBlocked && !restoreBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v387-manage-local-recovery"),
                ) { Text("Manage local Creator recovery copies") }
                V269UnavailableAction("Manage encrypted Drive copies", "Remote listing and deletion are not available yet.", "v269-manage-backups-unavailable")
                Text("Use your file manager to review separately exported backup files.", color = MutedText, fontSize = 12.sp)
            }

            V269PrivacyCard("Delete data on this phone") {
                Text(
                    "For a device-only reset, use Settings > Advanced > Start fresh on this phone. This does not delete cloud data or your Backlot account.",
                    color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                )
                OutlinedButton(
                    onClick = { context.startActivity(Intent(context, FreshStartActivity::class.java)) },
                    enabled = !signingOut && !recoveryBlocked && !restoreBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v269-open-device-reset"),
                ) { Text("Review device-only reset") }
                V388PersonalDeletionAction(enabled = !signingOut && !recoveryBlocked && !restoreBusy)
                V391CreatorDeletionAction(enabled = !signingOut && !recoveryBlocked && !restoreBusy)
            }

            V269PrivacyCard("Delete Backlot account") {
                Text(
                    V269DataPrivacyPolicy.DELETION_STATUS,
                    color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
                    modifier = Modifier.testTag("v269-deletion-unavailable"),
                )
                Text(
                    "The planned account deletion covers Creator and Personal cloud records and owned server media. Your Google account is separate. Local phone data and independently exported or Drive files require separate review.",
                    color = MutedGold, fontSize = 11.sp, lineHeight = 16.sp,
                )
            }

            if (message != null) {
                Text(message.orEmpty(), color = ProjectorIvory, fontSize = 12.sp,
                    modifier = Modifier.testTag("v269-privacy-message"))
            }
        }
    }

    if (showSignOutConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!signingOut) showSignOutConfirmation = false },
            containerColor = CinemaSurfaceRaised,
            title = { Text("Sign out of Creator cloud?", color = ProjectorIvory) },
            text = {
                Text(
                    "Your local Creator work and Personal Reminders remain. Signing out does not delete the account, cloud backups, or Google account.",
                    color = MutedText,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !signingOut && !restoreBusy && !recoveryBlocked,
                    onClick = {
                        if (signingOut) return@TextButton
                        signingOut = true
                        scope.launch {
                            val result = manager.signOut()
                            message = when (result) {
                                is CloudOperationResult.Success -> result.message
                                is CloudOperationResult.Failure -> result.message
                                is CloudOperationResult.Skipped -> result.message
                            }
                            session = manager.localState().session
                            cloudStatus = cloud.status()
                            showSignOutConfirmation = false
                            signingOut = false
                        }
                    },
                ) { Text("SIGN OUT", color = RecRed) }
            },
            dismissButton = {
                TextButton(enabled = !signingOut && !restoreBusy && !recoveryBlocked, onClick = { showSignOutConfirmation = false }) {
                    Text("CANCEL", color = MutedText)
                }
            },
        )
    }
}

@Composable
private fun V269PrivacyCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        color = CinemaSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CinemaLine),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = ProjectorIvory, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

/** A truthful placeholder, deliberately without an operation or navigation callback. */
@Composable
private fun V269UnavailableAction(title: String, status: String, tag: String) {
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TextButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(title)
        }
        Text(status, color = MutedText, fontSize = 11.sp, lineHeight = 16.sp)
    }
}
