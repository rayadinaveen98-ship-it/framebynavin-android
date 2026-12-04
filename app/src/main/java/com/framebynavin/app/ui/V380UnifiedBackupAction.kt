package com.framebynavin.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.framebynavin.app.data.V380VerifiedBackupExport
import com.framebynavin.app.ui.theme.*
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Foreground manual export. No passphrase or destination is saved in instance state. */
@Composable
internal fun V380UnifiedBackupAction(enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exporter = remember(context) { V380VerifiedBackupExport(context.applicationContext) }
    var showPassphrase by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var awaitingPicker by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val chosen = pending
        pending = ""
        awaitingPicker = false
        if (uri == null) {
            message = "Backup cancelled. No verified copy was created."
        } else if (chosen.length < 12) {
            message = "Backup session ended. The selected file may be empty; start again with a new file."
        } else {
            busy = true
            message = null
            scope.launch {
                val secret = chosen.toCharArray()
                try {
                    val result = exporter.save(uri, secret)
                    detail = "Creator: ${result.creator.projectCount} projects, " +
                        "${result.creator.ideaCount} ideas, " +
                        "${result.creator.personalFrameCount} original Best Frames. " +
                        "External asset references: ${result.creator.externalProjectAssetCount}. " +
                        "Personal: ${result.personal.label}"
                    message = "Encrypted file saved and verified at " +
                        DateFormat.getDateTimeInstance().format(Date()) + "."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = "Backup not verified. The selected file may be incomplete. " +
                        "Check available storage and access, then retry with a new file. " +
                        "Do not use the unverified file for recovery."
                } finally {
                    secret.fill('\u0000')
                    busy = false
                }
            }
        }
    }

    Button(
        onClick = {
            message = null
            detail = null
            showPassphrase = true
        },
        enabled = enabled && !busy && !awaitingPicker,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("v380-create-backup"),
    ) { Text("Create encrypted backup") }

    Text(
        "Available without an account. Keep the passphrase separately: Backlot cannot recover it. " +
            "Combined restore is not available yet.",
        color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
    )
    message?.let {
        Text(it, color = ProjectorIvory, fontSize = 12.sp,
            modifier = Modifier.testTag("v380-export-result"))
    }
    detail?.let {
        Text(it, color = MutedText, fontSize = 12.sp, lineHeight = 18.sp,
            modifier = Modifier.testTag("v380-export-coverage"))
    }

    if (showPassphrase) {
        AlertDialog(
            onDismissRequest = {
                password = ""
                confirmation = ""
                showPassphrase = false
            },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Protect your backup") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose a unique passphrase of at least 12 characters. You will need it to open the encrypted file.")
                    OutlinedTextField(
                        value = password, onValueChange = { password = it.take(256) },
                        label = { Text("Passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("v380-passphrase"),
                    )
                    OutlinedTextField(
                        value = confirmation, onValueChange = { confirmation = it.take(256) },
                        label = { Text("Confirm passphrase") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = confirmation.isNotEmpty() && password != confirmation,
                        modifier = Modifier.fillMaxWidth().testTag("v380-confirm-passphrase"),
                    )
                    Text("The archive includes supported Creator and Personal records. External project files, custom reminder media and account credentials are not guaranteed to be included.")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = password.length >= 12 && password.any { !it.isWhitespace() } && password == confirmation,
                    onClick = {
                        pending = password
                        password = ""
                        confirmation = ""
                        showPassphrase = false
                        awaitingPicker = true
                        val name = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                        try {
                            picker.launch("Backlot-Encrypted-$name.backlot")
                        } catch (_: Exception) {
                            pending = ""
                            awaitingPicker = false
                            message = "Could not open the file picker. No verified backup was created."
                        }
                    },
                ) { Text("Choose save location") }
            },
            dismissButton = {
                TextButton(onClick = {
                    password = ""
                    confirmation = ""
                    showPassphrase = false
                }) { Text("Cancel") }
            },
        )
    }

    if (busy) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Creating and verifying backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Keep Backlot open until verification finishes. A file is not a confirmed backup until the saved copy passes verification.")
                }
            },
            confirmButton = {},
        )
    }
}
