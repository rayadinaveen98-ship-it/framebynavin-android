package com.framebynavin.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.framebynavin.app.cloud.V384DriveBackupState
import com.framebynavin.app.cloud.V385DrivePassphraseVault
import com.framebynavin.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun V385DriveKeyEnrollment(identity: V384DriveBackupState.Identity, enabled: Boolean, canEnroll: Boolean) {
    val context = LocalContext.current
    val vault = remember(context) { V385DrivePassphraseVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var ready by remember(identity) { mutableStateOf<Boolean?>(null) }
    var show by remember(identity) { mutableStateOf(false) }
    var forget by remember(identity) { mutableStateOf(false) }
    var password by remember(identity) { mutableStateOf("") }
    var confirm by remember(identity) { mutableStateOf("") }
    var consent by remember(identity) { mutableStateOf(false) }
    var busy by remember(identity) { mutableStateOf(false) }
    var message by remember(identity) { mutableStateOf<String?>(null) }
    LaunchedEffect(identity) {
        ready = withContext(Dispatchers.IO) { vault.isReady(identity) }
    }
    Text(
        when (ready) {
            true -> "Device-local backup passphrase protected"
            false -> "Device-local passphrase not ready"
            null -> "Checking device-local passphrase"
        }, color = ProjectorIvory, fontSize = 12.sp, modifier = Modifier.testTag("v385-key-status"),
    )
    Text("Key setup alone does not activate automatic backup.", color = MutedText, fontSize = 12.sp)
    OutlinedButton(
        enabled = enabled && canEnroll && !busy && ready == false,
        onClick = { password = ""; confirm = ""; consent = false; show = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v385-enroll"),
    ) { Text("Set up backup passphrase") }
    TextButton(
        enabled = enabled && !busy && ready != null,
        onClick = { forget = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v385-forget"),
    ) { Text("Remove device-local passphrase") }
    message?.let { Text(it, color = MutedGold, fontSize = 12.sp) }

    fun close() { show = false; password = ""; confirm = ""; consent = false }
    if (show) {
        AlertDialog(
            onDismissRequest = { close() },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Protect automatic backups") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose a unique passphrase of at least 12 characters. Keep a separate copy; Backlot cannot recover it if this device is lost.")
                    OutlinedTextField(value = password, onValueChange = { password = it.take(256) },
                        label = { Text("Passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = confirm, onValueChange = { confirm = it.take(256) },
                        label = { Text("Confirm passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it })
                        Text("I allow Backlot to store this passphrase encrypted on this device and use it for future background backups without asking every time.")
                    }
                    Text("A compromised app or device could misuse the key. No passphrase is sent to Backlot servers. Automatic uploads remain off.")
                }
            },
            confirmButton = {
                TextButton(enabled = enabled && canEnroll && consent && password.length >= 12 &&
                    password.any { !it.isWhitespace() } && password == confirm && !busy,
                    onClick = {
                        val secret = password.toCharArray()
                        val approved = consent
                        close()
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { vault.enroll(identity, secret, approved) }
                                ready = true
                                message = "Passphrase protected on this device. Automatic backup is still off."
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) {
                                ready = false
                                message = "Key setup could not be verified. Remove any incomplete setup before retrying."
                            } finally { secret.fill('\u0000'); busy = false }
                        }
                    }) { Text("Protect on this device") }
            },
            dismissButton = { TextButton(onClick = { close() }) { Text("Cancel") } },
        )
    }
    if (forget) {
        AlertDialog(
            onDismissRequest = { forget = false },
            title = { Text("Remove stored passphrase?") },
            text = { Text("This removes only the device-local enrollment. Existing backup files remain encrypted and still need their original passphrase.") },
            confirmButton = {
                TextButton(enabled = !busy && enabled, onClick = {
                    forget = false
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { vault.forget(identity) }
                            ready = false
                            message = "Device-local passphrase removed. Backup files were not deleted."
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { message = "Could not verify removal. Reopen this screen." }
                        finally { busy = false }
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { forget = false }) { Text("Cancel") } },
        )
    }
}
