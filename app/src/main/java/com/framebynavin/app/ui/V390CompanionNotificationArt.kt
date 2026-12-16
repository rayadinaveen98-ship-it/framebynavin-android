package com.framebynavin.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Companion artwork for PRIVATE expanded Android notifications.
 *
 * A foreground receiver can run before MainActivity initializes Compose state,
 * so always read the historical persisted guide key directly. The status-bar
 * small icon remains Android's required monochrome icon.
 *
 * This is decorative only: never changes notification permissions, timings,
 * Snooze, Done, or activity routing. Fail safely if resources are unavailable.
 */
internal object V390CompanionNotificationArt {
    fun selectedIcon(context: Context): Bitmap? = runCatching {
        val saved = context.applicationContext.getSharedPreferences(
            "backlot_character_identity_v151", Context.MODE_PRIVATE,
        ).getString("selected_character", null)
        val guide = if (saved == V144GuideIdentity.MIRA.name) {
            V144GuideIdentity.MIRA
        } else {
            V144GuideIdentity.FUNNY
        }
        val drawable = v4CompanionDisplayDrawable(guide, CinePulseState.WAVE)
        // Notifications do not need the full portrait resolution. Decode at 240 px,
        // preserving the prior memory footprint and the existing monochrome small icon.
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeResource(context.resources, drawable, options)
    }.getOrNull()
}
