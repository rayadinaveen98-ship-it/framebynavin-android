package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.framebynavin.app.data.HardeningTestEnvironment
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Provider-shaped metadata only; the test does not contact Google. */
@RunWith(AndroidJUnit4::class)
class G3DriveInventoryDeviceTest {
    @Test fun boundedPrivateBackupInventoryParsesAndRefusesIncompletePages() {
        HardeningTestEnvironment.requireCiEmulator()
        fun row(id: String = "fixture-id") = JSONObject()
            .put("id", id).put("name", "backlot-encrypted-v1-00000000-0000-4000-8000-000000000001.backlot")
            .put("mimeType", "application/octet-stream").put("size", "2048")
            .put("createdTime", "2026-12-04T00:00:00Z")
            .put("appProperties", JSONObject().put("backlotFormat", "encrypted-unified-v1"))

        fun page(vararg rows: JSONObject) = JSONObject()
            .put("files", JSONArray(rows.toList()))

        val valid = page(row()).put("nextPageToken", "synthetic+cursor_1")
        val parsed = V383DriveBinaryApi.parseInventoryPage(valid.toString())
        assertEquals("synthetic+cursor_1", parsed.nextPageToken)
        assertEquals(2048L, parsed.entries.single().encryptedBytes)
        assertEquals("fixture-id", parsed.entries.single().fileId)
        assertTrue(V383DriveBinaryApi.parseInventoryPage(page().toString()).entries.isEmpty())
        assertEquals(null, V383DriveBinaryApi.parseInventoryPage(page(row()).toString()).nextPageToken)

        val invalid = listOf(
            page(row()).put("incompleteSearch", true),
            page(row()).put("nextPageToken", "bad cursor"),
            page(row(), row()),
            page(row().put("name", "unrelated.backlot")),
            page(row().put("size", "2600000001")),
            page(row().put("appProperties", JSONObject())),
            page(*Array(31) { row("fixture-$it") }),
        )
        invalid.forEach {
            assertTrue(runCatching { V383DriveBinaryApi.parseInventoryPage(it.toString()) }.isFailure)
        }
    }
}
