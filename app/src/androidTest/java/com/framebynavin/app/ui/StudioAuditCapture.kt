package com.framebynavin.app.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import java.io.File

/** Capture the rendered native Compose surface. Modal evidence uses the actual
 * composed Android display because the dialog is a separate window. */
internal object StudioAuditCapture {
    private fun anchor(name: String): SemanticsMatcher = when (name) {
        "studio-hub" -> hasText("WORKING STUDIO")
        "creative-brief" -> hasText("PLAN · CREATIVE BRIEF")
        "research-sources" -> hasText("Saved QA reference")
        "research-observations" -> hasText("Scene and craft observations")
        "script-write" -> hasTestTag("d32-write-primary")
        "preparation" -> hasTestTag("d33-preparation-desk")
        "preparation-stage" -> hasText("PREPARATION DESK · STAGE WORK")
        "preparation-tasks" -> hasText("0 to do · 1 done · 0 skipped")
        "output-craft" -> hasText("Output Craft")
        "output-saved-cut" -> hasText("QA final cut")
        "publish-studio" -> hasTestTag("publish-save-details")
        "publish-confirmation" -> hasTestTag("publish-action-url")
        "output-learning" -> hasTestTag("ux051d-save-learning")
        "learning-saved-record" -> hasText("QA result for the next creative decision")
        else -> error("Unknown visual evidence state: $name")
    }

    @OptIn(ExperimentalTestApi::class)
    fun save(name: String, compose: ComposeTestRule, expected: SemanticsMatcher = anchor(name)) {
        HardeningTestEnvironment.requireCiEmulator()
        val directory = checkNotNull(InstrumentationRegistry.getInstrumentation().targetContext
            .getExternalFilesDir("studio-audit"))
        check(directory.isDirectory || directory.mkdirs())
        val root = compose.onNode(isRoot() and hasAnyDescendant(expected), useUnmergedTree = true)
        // Existing journey assertions establish the destination; explicitly
        // verify the same visible anchor again after waiting for rendering.
        compose.waitForIdle()
        SystemClock.sleep(500)
        compose.waitForIdle()
        compose.onNode(expected, useUnmergedTree = true).assertIsDisplayed()
        root.assertExists()
        val isPublicationDialog = name == "publish-confirmation"
        val source: String
        val image: Bitmap
        if (isPublicationDialog) {
            val dialog = isDialog()
            compose.onNode(expected and hasAnyAncestor(dialog), useUnmergedTree = true)
                .assertIsDisplayed()
            compose.onNode(
                hasText("CONFIRM") and hasClickAction() and hasAnyAncestor(dialog),
                useUnmergedTree = false,
            ).assertIsDisplayed()
            image = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()) {
                "No Android display available for publication confirmation"
            }
            source = "Android display screenshot with visible dialog URL and confirmation controls"
        } else {
            image = root.captureToImage().asAndroidBitmap()
            source = "Compose root captureToImage"
        }
        check(image.width > 100 && image.height > 100) { "Invalid capture bounds for $name" }
        // Reject uniform/blank surfaces. This is a technical check only, not
        // a substitute for inspecting the captured visual hierarchy.
        val first = image.getPixel(0, 0)
        var nonUniform = false
        for (y in 0 until image.height step maxOf(1, image.height / 60)) {
            for (x in 0 until image.width step maxOf(1, image.width / 40)) {
                if (image.getPixel(x, y) != first) nonUniform = true
            }
        }
        check(nonUniform) { "Blank native root capture for $name" }
        compose.onNode(expected, useUnmergedTree = true).assertIsDisplayed()
        File(directory, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        File(directory, "$name.txt").writeText(
            "source=$source; dimensions=${image.width}x${image.height}; " +
                "anchor=$expected; scoped to this workspace state\n",
        )
        android.util.Log.i("BacklotVisualQA", "Captured native root $name (${image.width}x${image.height})")
    }
}
