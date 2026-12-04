package com.framebynavin.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.cloud.CloudSyncManager
import com.framebynavin.app.cloud.V384DriveBackupState
import com.framebynavin.app.cloud.V386DriveAuthorization
import com.framebynavin.app.ui.theme.*
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Foreground consent and read-only identity proof. No schedule or upload starts. */
@Composable
internal fun V386DriveConsentAction(expected: V384DriveBackupState.Identity, enabled: Boolean) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val auth = remember(app) { V386DriveAuthorization(app) }
    val store = remember(app) { V384DriveBackupState(app) }
    var pending by remember(expected) { mutableStateOf<V384DriveBackupState.Identity?>(null) }
    var busy by remember(expected) { mutableStateOf(false) }
    var message by remember(expected) { mutableStateOf<String?>(null) }

    suspend fun verify(grant: AuthorizationResult, initiating: V384DriveBackupState.Identity) {
        check(store.identity() == initiating)
        CloudSyncManager(app).withFreshSession { session ->
            auth.bind(initiating, session, grant)
            check(store.identity() == initiating)
        }
        message = "Drive identity verified for this session. Automatic uploads remain off."
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val initiating = pending
        pending = null
        if (initiating == null || initiating != expected || result.resultCode != Activity.RESULT_OK || result.data == null) {
            busy = false
            message = "Drive authorization was not verified. No backup was started."
        } else {
            scope.launch {
                try {
                    val grant = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data!!)
                    verify(grant, initiating)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { message = "Drive account could not be verified. No backup was started." }
                finally { busy = false }
            }
        }
    }

    OutlinedButton(
        enabled = enabled && !busy,
        onClick = {
            busy = true
            message = null
            scope.launch {
                try {
                    val grant = auth.requestGrant(expected)
                    if (grant.hasResolution()) {
                        check(store.identity() == expected)
                        pending = expected
                        launcher.launch(IntentSenderRequest.Builder(requireNotNull(grant.pendingIntent).intentSender).build())
                    } else {
                        verify(grant, expected)
                        busy = false
                    }
                } catch (cancelled: CancellationException) { busy = false; pending = null; throw cancelled }
                catch (_: Exception) {
                    busy = false
                    pending = null
                    message = "Drive authorization could not be verified. No backup was started."
                }
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v386-review-drive-access"),
    ) { Text(if (busy) "Checking Drive access…" else "Review Google Drive access") }
    Text("Google may ask for app-private Drive and basic identity access. This step does not start backups.", color = MutedText, fontSize = 12.sp)
    message?.let { Text(it, color = MutedGold, fontSize = 12.sp, modifier = Modifier.testTag("v386-drive-consent-result")) }
}
