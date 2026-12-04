package com.framebynavin.app.cloud

import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Low-level binary Drive appDataFolder transport. No production caller yet.
 * The future account-bound adapter must verify Google identity and Backlot
 * generation before obtaining/passing tokens. Never logs tokens or URLs.
 * Uses resumable initiation + one streamed PUT; interrupted sessions are
 * NOT automatically resumed/retried until the account-bound job ledger exists.
 */
internal class V383DriveBinaryApi {
    suspend fun create(accessToken: String, name: String, source: File): String =
        withContext(Dispatchers.IO) {
            require(name.matches(Regex("backlot-encrypted-v1-[a-f0-9-]{36}\\.backlot")))
            val size = source.length()
            require(source.isFile && size in 1..V383EncryptedDriveTransfer.MAX_ENCRYPTED_BYTES)
            val metadata = JSONObject()
                .put("name", name)
                .put("parents", JSONArray().put("appDataFolder"))
                .put("mimeType", "application/octet-stream")
                .put("appProperties", JSONObject().put("backlotFormat", "encrypted-unified-v1"))
                .toString().toByteArray(StandardCharsets.UTF_8)
            val initial = connection(
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,size",
                "POST", accessToken,
            )
            val sessionUrl = try {
                initial.doOutput = true
                initial.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                initial.setRequestProperty("X-Upload-Content-Type", "application/octet-stream")
                initial.setRequestProperty("X-Upload-Content-Length", size.toString())
                initial.setFixedLengthStreamingMode(metadata.size)
                initial.outputStream.use { it.write(metadata) }
                check(initial.responseCode in 200..299) { "Drive upload initiation failed" }
                requireNotNull(initial.getHeaderField("Location"))
            } finally { initial.disconnect() }
            requireUploadLocation(sessionUrl)
            currentCoroutineContext().ensureActive()
            val upload = connection(sessionUrl, "PUT", accessToken)
            try {
                upload.doOutput = true
                upload.setRequestProperty("Content-Type", "application/octet-stream")
                upload.setFixedLengthStreamingMode(size)
                upload.outputStream.buffered().use { output ->
                    source.inputStream().buffered().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var written = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            written += n
                            check(written <= size)
                            output.write(buffer, 0, n)
                        }
                        check(written == size)
                    }
                }
                check(upload.responseCode in listOf(200, 201)) { "Drive upload not confirmed" }
                val result = upload.inputStream.use { JSONObject(readMetadata(it)) }
                val id = result.getString("id")
                require(id.matches(Regex("[A-Za-z0-9_-]{1,256}")))
                check(result.getString("name") == name && result.getString("size").toLong() == size)
                id
            } finally { upload.disconnect() }
        }

    suspend fun download(accessToken: String, fileId: String, consume: suspend (InputStream) -> Unit) =
        withContext(Dispatchers.IO) {
            require(fileId.matches(Regex("[A-Za-z0-9_-]{1,256}")))
            val conn = connection("https://www.googleapis.com/drive/v3/files/$fileId?alt=media", "GET", accessToken)
            try {
                check(conn.responseCode == 200) { "Drive download failed" }
                conn.inputStream.buffered().use { consume(it) }
            } finally { conn.disconnect() }
        }

    /** Lists metadata only. Remote entries are not proof of archive integrity. */
    suspend fun listEncryptedCopies(accessToken: String, pageToken: String?): V383DriveInventoryPage =
        withContext(Dispatchers.IO) {
            pageToken?.let(::requirePageToken)
            val fields = "nextPageToken,incompleteSearch,files(id,name,mimeType,size,createdTime,appProperties)"
            val query = "trashed = false and name contains 'backlot-encrypted-v1-' " +
                "and appProperties has { key='backlotFormat' and value='encrypted-unified-v1' }"
            val params = linkedMapOf(
                "spaces" to "appDataFolder", "corpora" to "user",
                "pageSize" to MAX_INVENTORY_PAGE.toString(), "orderBy" to "createdTime desc",
                "fields" to fields, "q" to query,
            )
            if (pageToken != null) params["pageToken"] = pageToken
            val encoded = params.entries.joinToString("&") {
                "${it.key}=${URLEncoder.encode(it.value, StandardCharsets.UTF_8.name())}"
            }
            currentCoroutineContext().ensureActive()
            val conn = connection("https://www.googleapis.com/drive/v3/files?$encoded", "GET", accessToken)
            try {
                check(conn.responseCode == 200) { "Drive backup inventory could not be loaded" }
                val result = conn.inputStream.use { parseInventoryPage(readMetadata(it)) }
                check(result.nextPageToken == null || result.nextPageToken != pageToken) {
                    "Drive inventory did not advance"
                }
                currentCoroutineContext().ensureActive()
                result
            } finally { conn.disconnect() }
        }

    private fun connection(url: String, method: String, token: String): HttpURLConnection {
        require(token.isNotBlank() && token.none { it.isWhitespace() })
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }
    }

    private fun readMetadata(input: InputStream): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            check(output.size() + n <= 65_536) { "Oversized Drive response" }
            output.write(buffer, 0, n)
        }
        return output.toString("UTF-8")
    }

    companion object {
        private const val MAX_INVENTORY_PAGE = 30
        private fun requirePageToken(token: String) {
            require(token.length in 1..2048 && token.none { it.isWhitespace() || it.isISOControl() })
        }

        internal fun parseInventoryPage(raw: String): V383DriveInventoryPage {
            check(raw.toByteArray(StandardCharsets.UTF_8).size <= 65_536) { "Oversized Drive response" }
            val json = JSONObject(raw)
            check(!json.has("incompleteSearch") || !json.getBoolean("incompleteSearch")) { "Drive backup inventory is incomplete" }
            val token = if (json.isNull("nextPageToken")) null else json.getString("nextPageToken")
            token?.let(::requirePageToken)
            val files = json.getJSONArray("files")
            check(files.length() <= MAX_INVENTORY_PAGE)
            val entries = List(files.length()) { i ->
                val file = files.getJSONObject(i)
                check(file.getString("mimeType") == "application/octet-stream")
                check(file.getJSONObject("appProperties").getString("backlotFormat") == "encrypted-unified-v1")
                val name = file.getString("name")
                val id = file.getString("id")
                check(name.matches(Regex("""backlot-encrypted-v1-[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}\.backlot""")))
                check(id.matches(Regex("[A-Za-z0-9_-]{1,256}")))
                val size = file.getString("size").toLong()
                check(size in 1..V383EncryptedDriveTransfer.MAX_ENCRYPTED_BYTES)
                val createdAt = Instant.parse(file.getString("createdTime")).toEpochMilli()
                check(createdAt > 0)
                V383DriveInventoryEntry(id, createdAt, size)
            }
            check(entries.map { it.fileId }.distinct().size == entries.size)
            return V383DriveInventoryPage(entries, token)
        }

        internal fun requireUploadLocation(raw: String) {
            val uri = URI(raw)
            require(uri.scheme == "https" && uri.host == "www.googleapis.com" &&
                uri.userInfo == null && uri.port in listOf(-1, 443) &&
                uri.fragment == null && uri.path == "/upload/drive/v3/files" &&
                !uri.rawQuery.isNullOrBlank()) { "Untrusted Drive upload location" }
        }
    }
}
