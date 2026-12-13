package com.framebynavin.app.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import java.io.File

/** Synthetic CI-only visual evidence. Reject launcher/system overlays and
 * transitional frames instead of treating a nonempty PNG as visual approval. */
internal object StudioAuditCapture {
    private val labels = mapOf(
        "studio-hub" to "WORKING STUDIO",
        "creative-brief" to "PLAN · CREATIVE BRIEF",
        "research-sources" to "Saved QA reference",
        "research-observations" to "Scene and craft observations",
        "script-write" to "Write",
        "preparation" to "PREPARATION DESK",
        "preparation-stage" to "PREPARATION DESK · STAGE WORK",
        "preparation-tasks" to "0 to do · 1 done · 0 skipped",
        "output-craft" to "Output Craft",
        "output-saved-cut" to "QA final cut",
        "publish-studio" to "SAVE PUBLISH DETAILS",
        "publish-confirmation" to "Confirm publication",
        "output-learning" to "RECORD LEARNING",
        "learning-saved-record" to "QA result for the next creative decision",
    )

    private fun visibleText(root: AccessibilityNodeInfo?, text: String): Boolean =
        root?.findAccessibilityNodeInfosByText(text)?.any { it.isVisibleToUser } == true

    fun save(name: String) {
        HardeningTestEnvironment.requireCiEmulator()
        val expected = checkNotNull(labels[name]) { "Unknown visual evidence state." }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val directory = checkNotNull(instrumentation.targetContext.getExternalFilesDir("studio-audit"))
        check(directory.isDirectory || directory.mkdirs())
        val target = instrumentation.targetContext.packageName
        repeat(24) {
            instrumentation.waitForIdleSync()
            SystemClock.sleep(350)
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString() == "android" &&
                visibleText(root, "Quickstep isn't responding")) {
                // Only the known emulator launcher's ANR. Never dismiss an app
                // ANR or an unknown permission/error dialog.
                automation.executeShellCommand("am force-stop com.android.launcher3").use {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
                }
                android.util.Log.w("BacklotVisualQA", "Recovered observed Quickstep ANR before $name")
                return@repeat
            }
            if (root?.packageName?.toString() != target || !visibleText(root, expected)) return@repeat
            val first = automation.takeScreenshot() ?: return@repeat
            SystemClock.sleep(350)
            val second = automation.takeScreenshot()
            try {
                val current = automation.rootInActiveWindow
                if (second != null && first.sameAs(second) &&
                    current?.packageName?.toString() == target && visibleText(current, expected)) {
                    File(directory, "$name.png").outputStream().use {
                        check(second.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                    android.util.Log.i("BacklotVisualQA", "Accepted settled native frame $name")
                    return
                }
            } finally {
                first.recycle()
                second?.recycle()
            }
        }
        error("No settled, unobscured Backlot frame for $name (expected $expected)")
    }
}
