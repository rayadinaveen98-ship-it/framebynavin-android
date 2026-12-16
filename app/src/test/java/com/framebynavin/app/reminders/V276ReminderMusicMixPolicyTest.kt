package com.framebynavin.app.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression for the R2 voice-first calibration (e1997466); gains are app-local. */
class V276ReminderMusicMixPolicyTest {
    @Test fun audibleBaselineAndStrongNonMutedDuckingDuringEverySpeech() {
        val before = ReminderMusicMixPolicy.level(speaking = false, hasSpoken = false)
        assertEquals(0.68f, before, .00001f)
        for (hasSpoken in listOf(false, true)) {
            val during = ReminderMusicMixPolicy.level(speaking = true, hasSpoken = hasSpoken)
            assertEquals(0.18f, during, .00001f)
            assertTrue(during > 0f && during < before * 0.30f)
        }
    }

    @Test fun afterVoiceReturnsToBaselineWithoutOvershootAndFadesWithinTail() {
        val before = ReminderMusicMixPolicy.level(speaking = false, hasSpoken = false)
        val during = ReminderMusicMixPolicy.level(speaking = true, hasSpoken = true)
        val after = ReminderMusicMixPolicy.level(speaking = false, hasSpoken = true)
        assertEquals(0.68f, after, .00001f)
        assertEquals(before, after, .00001f)
        assertTrue(after > during && after <= 1f)
        val midway = ReminderMusicMixPolicy.interpolatedGain(during, after, 0.5f)
        assertTrue(midway > during && midway < after)
        val tail = ReminderMusicMixPolicy.RETURN_TAIL_MILLIS
        assertTrue(tail >= 1_500L)
        val fade = ReminderMusicMixPolicy.FINAL_FADE_MILLIS
        assertTrue(fade in 1L..tail)
        assertEquals(tail - fade, ReminderMusicMixPolicy.tailFadeDelay(tail))
    }
}
