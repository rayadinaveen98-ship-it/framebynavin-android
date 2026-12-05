package com.framebynavin.app.cloud

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.Scopes
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class V386DriveConsentRequired : IllegalStateException("Google Drive authorization requires user review.")

/** Explicit account selection, fresh server identity and Google userinfo subject proof. */
internal class V386DriveAuthorization(context: Context) {
    private val app = context.applicationContext
    private val local = CloudLocalStore(app)
    private val state = V384DriveBackupState(app)

    fun request(email: String): AuthorizationRequest {
        require(email.isNotBlank())
        return AuthorizationRequest.builder()
            .setAccount(Account(email, "com.google"))
            .setRequestedScopes(listOf(Scope(Scopes.DRIVE_APPFOLDER), Scope("openid"),
                Scope("https://www.googleapis.com/auth/userinfo.profile")))
            .build()
    }

    /** Background path NEVER launches a resolution intent. */
    suspend fun silentlyAuthorize(expected: V384DriveBackupState.Identity): AuthorizationResult {
        val result = requestGrant(expected)
        if (result.hasResolution()) throw V386DriveConsentRequired()
        return result
    }

    /** Returns resolution to the foreground UI; this method never opens it itself. */
    suspend fun requestGrant(expected: V384DriveBackupState.Identity): AuthorizationResult {
        check(state.identity() == expected)
        val email = requireNotNull(local.loadSession()).email
        val result = suspendCancellableCoroutine<AuthorizationResult> { continuation ->
            Identity.getAuthorizationClient(app).authorize(request(email))
                .addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                .addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
                .addOnCanceledListener { continuation.cancel() }
        }
        check(state.identity() == expected)
        return result
    }

    /** Must be called with a fresh authenticated session inside the shared account gate. */
    suspend fun bind(expected: V384DriveBackupState.Identity, session: CloudSession,
                     result: AuthorizationResult): V386DriveInventoryTransport {
        check(state.identity() == expected && session.userId == expected.userId)
        if (result.hasResolution()) throw V386DriveConsentRequired()
        val token = requireNotNull(result.accessToken).also { require(it.isNotBlank()) }
        val subject = CloudApiClient().verifiedGoogleSubject(session)
        check(readGoogleSubject(token) == subject) { "Drive account does not match Backlot identity" }
        check(state.identity() == expected)
        return object : V386DriveInventoryTransport {
            private val api = V383DriveBinaryApi()
            override suspend fun requireCurrentAccount(expectedUserId: String) {
                check(expectedUserId == expected.userId && state.identity() == expected)
                check(readGoogleSubject(token) == subject)
                check(state.identity() == expected)
            }
            override suspend fun listEncryptedCopies(pageToken: String?): V383DriveInventoryPage {
                requireCurrentAccount(expected.userId)
                val page = api.listEncryptedCopies(token, pageToken)
                requireCurrentAccount(expected.userId)
                return page
            }

            override suspend fun createEncryptedCopy(name: String, source: File): String {
                requireCurrentAccount(expected.userId)
                val id = api.create(token, name, source)
                requireCurrentAccount(expected.userId)
                return id
            }
            override suspend fun downloadEncryptedCopy(fileId: String, consume: suspend (InputStream) -> Unit) {
                requireCurrentAccount(expected.userId)
                api.download(token, fileId, consume)
                requireCurrentAccount(expected.userId)
            }
        }
    }

    private suspend fun readGoogleSubject(token: String): String = withContext(Dispatchers.IO) {
        require(token.none { it.isWhitespace() })
        val connection = (URL("https://www.googleapis.com/oauth2/v3/userinfo").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "GET"
            useCaches = false
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            check(connection.responseCode == 200) { "Google identity could not be verified" }
            val text = connection.inputStream.use { input ->
                val bytes = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(bytes.size() + n <= 65_536)
                    bytes.write(buffer, 0, n)
                }
                bytes.toString("UTF-8")
            }
            JSONObject(text).getString("sub").also { require(it.matches(Regex("[0-9]{1,128}"))) }
        } finally { connection.disconnect() }
    }
}
