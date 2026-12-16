package com.framebynavin.app.ui

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import com.framebynavin.app.R

/**
 * Premium V144 guides use the approved transparent WebP artwork directly.
 * Compose only adds restrained motion/mirroring; it never redraws or approximates the artwork.
 */
@Composable
internal fun V144RasterGuideCharacter(
    guide: V144GuideIdentity,
    state: CinePulseState,
    modifier: Modifier = Modifier,
    pointRight: Boolean = true,
) {
    val context = LocalContext.current.applicationContext
    val settingsReducedMotion = p5ReducedMotion()
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    val reducedMotion = settingsReducedMotion || !ValueAnimator.areAnimatorsEnabled() ||
        powerManager?.isPowerSaveMode == true
    val direction = if (pointRight) 1f else -1f
    // Static mode must not allocate or tick an infinite animator.
    val poseModifier = if (reducedMotion) modifier.graphicsLayer { scaleX = direction }
    else modifier.v144PortraitMotion(direction, state)

    Image(
        painter = painterResource(v4CompanionDisplayDrawable(guide, state)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = poseModifier,
    )
}

@Composable
private fun Modifier.v144PortraitMotion(direction: Float, state: CinePulseState): Modifier {
    val motion = rememberInfiniteTransition(label = "v144RasterGuideMotion")
    val breathe by motion.animateFloat(
        initialValue = .992f,
        targetValue = 1.008f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "v144RasterGuideBreath",
    )
    val sway = if (state == CinePulseState.WALK || state == CinePulseState.CELEBRATE ||
        state == CinePulseState.SUCCESS) {
        motion.animateFloat(
            initialValue = -.55f,
            targetValue = .55f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (state == CinePulseState.WALK) 900 else 2600,
                    easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "v144RasterGuideSway",
        )
    } else null
    return graphicsLayer {
        scaleX = direction * breathe
        scaleY = breathe
        rotationZ = (sway?.value ?: 0f) * if (state == CinePulseState.WALK) 1f else .45f
    }
}

@DrawableRes
internal fun v144GuideDrawable(guide: V144GuideIdentity, state: CinePulseState): Int = when (guide) {
    V144GuideIdentity.FUNNY -> when (state) {
        CinePulseState.PRESENT -> R.drawable.guide_funny_present
        CinePulseState.POINT, CinePulseState.WALK, CinePulseState.NOD -> R.drawable.guide_funny_point
        CinePulseState.THINK -> R.drawable.guide_funny_thinking
        CinePulseState.SUCCESS, CinePulseState.CELEBRATE -> R.drawable.guide_funny_celebrate
        CinePulseState.IDLE, CinePulseState.LOOK, CinePulseState.WAVE,
        CinePulseState.LISTEN, CinePulseState.REST -> R.drawable.guide_funny_welcome
    }

    V144GuideIdentity.MIRA -> when (state) {
        CinePulseState.PRESENT -> R.drawable.guide_mira_present
        CinePulseState.POINT, CinePulseState.WALK -> R.drawable.guide_mira_point
        CinePulseState.THINK, CinePulseState.LOOK -> R.drawable.guide_mira_think
        CinePulseState.LISTEN, CinePulseState.NOD -> R.drawable.guide_mira_listen
        CinePulseState.SUCCESS, CinePulseState.CELEBRATE -> R.drawable.guide_mira_celebrate
        CinePulseState.IDLE, CinePulseState.WAVE, CinePulseState.REST -> R.drawable.guide_mira_welcome
    }

    // Safety-critical existing rule: only the undistorted kitten welcome master is approved.
    // Legacy thinking/celebrate WebPs contain corrupted image regions; do not route to them.
    V144GuideIdentity.CUTE -> R.drawable.guide_cute_welcome

    // Defensive fallback; Frame/Navi normally stay on their vector renderer.
    V144GuideIdentity.FRAME, V144GuideIdentity.NAVI -> R.drawable.guide_funny_welcome
}

/** Phase 4 portraits for active UI. The original v144 map is retained for legacy/reference checks. */
@DrawableRes
internal fun v4CompanionDisplayDrawable(guide: V144GuideIdentity, state: CinePulseState): Int =
    when (guide) {
        V144GuideIdentity.FUNNY -> when (state) {
            CinePulseState.PRESENT -> R.drawable.guide_p4_spark_present
            CinePulseState.POINT, CinePulseState.WALK, CinePulseState.NOD -> R.drawable.guide_p4_spark_point
            CinePulseState.THINK -> R.drawable.guide_p4_spark_think
            CinePulseState.LISTEN -> R.drawable.guide_p4_spark_listen
            CinePulseState.SUCCESS, CinePulseState.CELEBRATE -> R.drawable.guide_p4_spark_celebrate
            CinePulseState.IDLE, CinePulseState.LOOK, CinePulseState.WAVE,
            CinePulseState.REST -> R.drawable.guide_p4_spark_welcome
        }
        V144GuideIdentity.MIRA -> when (state) {
            CinePulseState.PRESENT -> R.drawable.guide_p4_mira_present
            CinePulseState.POINT, CinePulseState.WALK -> R.drawable.guide_p4_mira_point
            CinePulseState.THINK, CinePulseState.LOOK -> R.drawable.guide_p4_mira_think
            CinePulseState.LISTEN, CinePulseState.NOD -> R.drawable.guide_p4_mira_listen
            CinePulseState.SUCCESS, CinePulseState.CELEBRATE -> R.drawable.guide_p4_mira_celebrate
            CinePulseState.IDLE, CinePulseState.WAVE, CinePulseState.REST -> R.drawable.guide_p4_mira_welcome
        }
        else -> v144GuideDrawable(guide, state)
    }
