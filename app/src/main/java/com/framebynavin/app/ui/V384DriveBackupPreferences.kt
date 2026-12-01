package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.framebynavin.app.cloud.V383DriveCadence
import com.framebynavin.app.cloud.V384DriveBackupState
import com.framebynavin.app.ui.theme.*
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Draft settings only. No authorization request, worker or upload is launched. */
@Composable
internal fun V384DriveBackupPreferences(accountUserId: String?, enabled: Boolean) {
    val context = LocalContext.current
    val store = remember(context) { V384DriveBackupState(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current
    var refresh by remember { mutableIntStateOf(0) }
    var identity by remember(accountUserId) { mutableStateOf<V384DriveBackupState.Identity?>(null) }
    var snapshot by remember(accountUserId) { mutableStateOf<V384DriveBackupState.Snapshot?>(null) }
    var busy by remember(accountUserId) { mutableStateOf(false) }
    var message by remember(accountUserId) { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(accountUserId, refresh) {
        if (accountUserId == null) return@LaunchedEffect
        try {
            val result = withContext(Dispatchers.IO) {
                val current = store.identity()?.takeIf { it.userId == accountUserId } ?: error("Account changed")
                current to store.read(current)
            }
            identity = result.first
            snapshot = result.second
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            identity = null
            snapshot = null
            message = "Backup preferences could not be read for this account."
        }
    }

    Text("Automatic Drive backup: Off", color = ProjectorIvory, fontSize = 14.sp,
        modifier = Modifier.testTag("v384-schedule-inactive"))
    Text("Save a preferred frequency for later setup. This does not authorize Drive or turn on scheduled uploads.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)

    val activeIdentity = identity
    val current = snapshot
    if (accountUserId == null) {
        Text("Connect a Backlot account before saving a Drive preference.", color = MutedText, fontSize = 12.sp)
    } else if (current != null && activeIdentity != null) {
        V383DriveCadence.values().forEach { option ->
            val label = when (option) {
                V383DriveCadence.OFF -> "Off"
                V383DriveCadence.DAILY -> "Daily (approximately 24 hours)"
                V383DriveCadence.WEEKLY -> "Weekly (approximately 7 days)"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = current.draft == option,
                    enabled = enabled && !busy,
                    onClick = {
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                val saved = withContext(Dispatchers.IO) {
                                    store.saveDraft(activeIdentity, option)
                                    store.read(activeIdentity)
                                }
                                snapshot = saved
                                message = "Preference saved. Automatic uploads remain off."
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                snapshot = null
                                identity = null
                                message = "Preference could not be confirmed. Reopen this screen."
                            } finally { busy = false }
                        }
                    },
                    modifier = Modifier.testTag("v384-draft-${option.name.lowercase()}"),
                )
                Text(label, color = ProjectorIvory, fontSize = 12.sp)
            }
        }
        V385DriveKeyEnrollment(identity = activeIdentity, enabled = enabled && !busy, canEnroll = current.draft != V383DriveCadence.OFF)
        V386DriveConsentAction(expected = activeIdentity, enabled = enabled && !busy && current.draft != V383DriveCadence.OFF)
        Text("Preferred frequency: ${current.draft.name.lowercase()}. Not an active schedule.",
            color = MutedGold, fontSize = 12.sp)
        val latest = current.receipts.firstOrNull()
        Text(
            if (latest == null) "No verified encrypted Drive copy recorded on this device."
            else "Last verified encrypted Drive copy on this device: " +
                DateFormat.getDateTimeInstance().format(Date(latest.verifiedAtMillis)),
            color = MutedText, fontSize = 12.sp, modifier = Modifier.testTag("v384-drive-last-verified"),
        )
        if (current.receipts.isNotEmpty()) {
            Text("${current.receipts.size} locally recorded verified copies. Current remote availability has not been checked.",
                color = MutedText, fontSize = 12.sp)
        }
    }
    message?.let { Text(it, color = MutedGold, fontSize = 12.sp) }
    Text("Automatic backup requires verified Google authorization, secure key setup and release certification.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp)
}
