package com.framebynavin.app.ui

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V145GuideAssetDecodeTest {

    @Test
    @SdkSuppress(minSdkVersion = 28)
    fun everyActiveGuidePose_decodesOnAndroid() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resources = context.resources

        V145SelectableGuides.forEach { guide ->
            CinePulseState.entries.forEach { state ->
                val drawableId = v144GuideDrawable(guide, state)
                val bytes = resources.openRawResource(drawableId).use { it.readBytes() }
                val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                val drawable = ImageDecoder.decodeDrawable(source)
                assertTrue("$guide / $state has invalid width", drawable.intrinsicWidth > 0)
                assertTrue("$guide / $state has invalid height", drawable.intrinsicHeight > 0)
            }
        }
    }
    @Test
    @SdkSuppress(minSdkVersion = 28)
    fun phase4DisplayPosesKeepDistinctIdentityAndTransparentFullSize() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val states = listOf(
            CinePulseState.WAVE, CinePulseState.PRESENT, CinePulseState.POINT,
            CinePulseState.THINK, CinePulseState.LISTEN, CinePulseState.CELEBRATE,
        )
        val packs = mapOf(
            V144GuideIdentity.FUNNY to listOf(
                R.drawable.guide_p4_spark_welcome, R.drawable.guide_p4_spark_present,
                R.drawable.guide_p4_spark_point, R.drawable.guide_p4_spark_think,
                R.drawable.guide_p4_spark_listen, R.drawable.guide_p4_spark_celebrate,
            ),
            V144GuideIdentity.MIRA to listOf(
                R.drawable.guide_p4_mira_welcome, R.drawable.guide_p4_mira_present,
                R.drawable.guide_p4_mira_point, R.drawable.guide_p4_mira_think,
                R.drawable.guide_p4_mira_listen, R.drawable.guide_p4_mira_celebrate,
            ),
        )
        assertEquals(12, packs.values.flatten().distinct().size)
        packs.forEach { (guide, poses) ->
            assertEquals(poses, states.map { v4CompanionDisplayDrawable(guide, it) })
            CinePulseState.entries.forEach { state ->
                val resourceId = v4CompanionDisplayDrawable(guide, state)
                assertTrue("$guide / $state escapes its own pack", resourceId in poses)
                assertNotEquals(v144GuideDrawable(guide, state), resourceId)
            }
            poses.forEach { resourceId ->
                val bitmap = requireNotNull(BitmapFactory.decodeResource(resources, resourceId))
                try {
                    assertEquals(480, bitmap.width)
                    assertEquals(480, bitmap.height)
                    assertTrue(bitmap.hasAlpha())
                    listOf(0 to 0, 479 to 0, 0 to 479, 479 to 479).forEach { (x, y) ->
                        assertEquals(0, bitmap.getPixel(x, y) ushr 24)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
        assertEquals(R.drawable.guide_cute_welcome,
            v4CompanionDisplayDrawable(V144GuideIdentity.CUTE, CinePulseState.THINK))
    }
}
