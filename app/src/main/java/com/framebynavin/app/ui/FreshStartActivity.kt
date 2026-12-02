package com.framebynavin.app.ui

import android.app.ActivityManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.framebynavin.app.ui.theme.*
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import com.framebynavin.app.data.CreatorDataGate
import com.framebynavin.app.data.TaskStore
import com.framebynavin.app.personal.PersonalReminderStore
import com.framebynavin.app.personal.StabilizationPersonalMutationGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Device-only data reset. Never deletes cloud user accounts, snapshots or media. */
internal object FreshStartPolicy {
    const val CONFIRM_PHRASE = "ERASE THIS PHONE"
    fun allowed(phrase: String, lossAcknowledged: Boolean, cloudAcknowledged: Boolean) =
        phrase.trim() == CONFIRM_PHRASE && lossAcknowledged && cloudAcknowledged
}

class FreshStartActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FrameByNavinTheme {
                var phrase by remember { mutableStateOf("") }
                var lossAcknowledged by remember { mutableStateOf(false) }
                var cloudAcknowledged by remember { mutableStateOf(false) }
                var armed by remember { mutableStateOf(false) }
                var error by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                var checking by remember { mutableStateOf(true) }
                var recoveryBlocked by remember { mutableStateOf(true) }
                suspend fun <T> withResetFence(action: () -> T): T =
                    withContext(Dispatchers.IO) {
                        StabilizationPersonalMutationGate.withOwnerMutation(this@FreshStartActivity) {
                            CreatorDataGate.transaction {
                                check(!V382RecoveryEvidenceGuard.blocksNewOperations(this@FreshStartActivity))
                                check(TaskStore(this@FreshStartActivity).pendingReviewedProjectDeletionIds().isEmpty())
                                check(PersonalReminderStore(this@FreshStartActivity).pendingDeletionCleanupIds().isEmpty())
                                action()
                            }
                        }
                    }
                suspend fun refreshResetSafety() {
                    checking = true
                    recoveryBlocked = try {
                        withResetFence { false }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { true }
                    finally { checking = false }
                }
                LaunchedEffect(Unit) { refreshResetSafety() }
                Surface(color = CinemaBlack, modifier = Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TextButton(onClick = { finish() }) { Text("BACK TO BACKUPS", color = ProjectorIvory) }
                        Text("Start fresh on this phone", color = ProjectorIvory,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                        Text(
                            "Permanently erases data inside this Android app: projects, ideas, " +
                                "Personal Reminders, progress, private recordings, Home photos, " +
                                "settings, sign-in session, and local recovery copies.",
                            color = ProjectorIvory,
                        )
                        Text(
                            "CLOUD IS NOT DELETED. Supabase accounts, cloud backups and external files " +
                                "remain. Signing in again may make previous cloud records available.",
                            color = MutedGold,
                        )
                        Text(
                            "Export Creator and Personal backups only if you want to keep any copies. " +
                                "Android closes Backlot after erasing; reopen it for fresh setup.",
                            color = MutedText,
                        )
                        Row {
                            Checkbox(checked = lossAcknowledged,
                                onCheckedChange = { lossAcknowledged = it; armed = false })
                            Text("I understand all local Creator and Personal data will be lost, including recovery copies.",
                                color = ProjectorIvory, modifier = Modifier.padding(top = 10.dp))
                        }
                        Row {
                            Checkbox(checked = cloudAcknowledged,
                                onCheckedChange = { cloudAcknowledged = it; armed = false })
                            Text("I understand this resets this phone only, not cloud data.",
                                color = ProjectorIvory, modifier = Modifier.padding(top = 10.dp))
                        }
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth().testTag("fresh-start-confirm-phrase"),
                            value = phrase,
                            onValueChange = { phrase = it; armed = false },
                            label = { Text("Type ERASE THIS PHONE") },
                            singleLine = true,
                        )
                        if (checking) {
                            Text("Checking local recovery and deletion status…", color = MutedText)
                        } else if (recoveryBlocked) {
                            Text("Reset blocked: restore recovery or deletion cleanup is unfinished, or local safety could not be verified. Keep your local data intact.", color = RecRed, modifier = Modifier.testTag("fresh-start-recovery-blocked"))
                            TextButton(onClick = { scope.launch { refreshResetSafety() } }) { Text("Check again") }
                        }
                        val enabled = !checking && !recoveryBlocked && FreshStartPolicy.allowed(phrase, lossAcknowledged, cloudAcknowledged)
                        Button(
                            enabled = enabled && !armed,
                            onClick = {
                                checking = true
                                scope.launch {
                                    refreshResetSafety()
                                    if (!recoveryBlocked && FreshStartPolicy.allowed(phrase, lossAcknowledged, cloudAcknowledged)) armed = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("fresh-start-review"),
                        ) { Text("REVIEW DEVICE RESET") }
                        if (error) {
                            Text("Android could not erase the app data; no reset was confirmed.",
                                color = RecRed)
                        }
                    }
                    if (armed) {
                        AlertDialog(
                            onDismissRequest = { armed = false },
                            title = { Text("Erase Backlot data on this phone?") },
                            text = { Text(
                                "This is irreversible. Android removes all Backlot app-private " +
                                    "data and closes the app. Your cloud account and cloud backups remain."
                            ) },
                            dismissButton = {
                                TextButton(onClick = { armed = false }) { Text("CANCEL") }
                            },
                            confirmButton = {
                                Button(
                                    modifier = Modifier.testTag("fresh-start-final-erase"),
                                    onClick = {
                                        armed = false
                                        if (checking || !FreshStartPolicy.allowed(phrase, lossAcknowledged, cloudAcknowledged)) return@Button
                                        checking = true
                                        scope.launch {
                                            try {
                                                val accepted = withResetFence {
                                                    getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
                                                }
                                                error = !accepted
                                            } catch (cancelled: CancellationException) { throw cancelled }
                                            catch (_: Exception) { recoveryBlocked = true }
                                            finally { checking = false }
                                        }
                                    },
                                ) { Text("ERASE DEVICE DATA") }
                            },
                        )
                    }
                }
            }
        }
    }
}
