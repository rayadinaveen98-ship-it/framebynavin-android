@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
package com.framebynavin.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.framebynavin.app.ui.theme.FrameTheme

/** D17: only the existing Director's Cut palette governs the branded entrance.
 * The original logo and character art are content, never recolored. */
internal object P6OpeningPalette {
    private val palette = FrameTheme.DIRECTORS_CUT.palette
    val background = palette.background
    val surface = palette.surface
    val raised = palette.surfaceRaised
    val line = palette.line
    val foreground = palette.foreground
    val red = palette.primary
    val gold = palette.secondary
    val supporting = Color(0xFFB5AFA4)
    val selected = Color(0xFF241615)
}

internal object P6OpeningMotion {
    const val HANDOFF_MS = 700
    const val PAGE_OUT_MS = 135
    const val PAGE_IN_MS = 330
    const val PAGE_MS = PAGE_OUT_MS + PAGE_IN_MS
    const val PROGRESS_MS = 350
    val ease = CubicBezierEasing(.22f, .8f, .2f, 1f)
    fun direction(from: Int, to: Int) = if (to >= from) 1 else -1
    fun stepLabel(page: Int) = "0${page.coerceIn(0, 4) + 1} / 05"
}

@Composable
internal fun P6OpeningAtmosphere(centerFraction: Float, strength: Float) {
    Canvas(Modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val center = Offset(size.width * .5f, size.height * centerFraction)
        val radius = size.width * .72f
        drawCircle(brush = Brush.radialGradient(
            listOf(P6OpeningPalette.gold.copy(alpha = .13f * strength),
                P6OpeningPalette.gold.copy(alpha = .035f * strength),
                P6OpeningPalette.gold.copy(alpha = 0f)),
            center = center, radius = radius), radius = radius, center = center)
        val warm = Offset(size.width * .65f, center.y + size.height * .05f)
        val redRadius = size.width * .48f
        drawCircle(brush = Brush.radialGradient(
            listOf(P6OpeningPalette.red.copy(alpha = .065f * strength),
                P6OpeningPalette.red.copy(alpha = 0f)),
            center = warm, radius = redRadius), radius = redRadius, center = warm)
    }
}

private val LocalOpeningShared = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalOpeningVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Scoped to the first-run gate only; normal Home and Settings never join the handoff. */
@Composable
internal fun P6OpeningActHost(
    showCompanion: Boolean,
    onCelebrationActive: (Boolean) -> Unit,
    creatorSetup: @Composable () -> Unit,
) {
    val reduced = p5ReducedMotion()
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val sharedScope = this
        AnimatedContent(
            targetState = showCompanion,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (reduced) (EnterTransition.None togetherWith ExitTransition.None)
                    .using(SizeTransform(clip = false) { _, _ -> tween(0) })
                else (fadeIn(tween(P6OpeningMotion.HANDOFF_MS, easing = P6OpeningMotion.ease)) togetherWith
                    fadeOut(tween(P6OpeningMotion.HANDOFF_MS, easing = P6OpeningMotion.ease)))
                    .using(SizeTransform(clip = false))
            },
            label = "openingActCompanionToSetup",
        ) { companion ->
            CompositionLocalProvider(
                LocalOpeningShared provides (if (reduced) null else sharedScope),
                LocalOpeningVisibility provides this,
            ) {
                if (companion) P5LivingCompanionGate(
                    onCelebrationActive = onCelebrationActive,
                    holdUntilDisposed = true,
                ) else creatorSetup()
            }
        }
    }
}

/** Same selected identity on both sides. Different original pose artwork can
 * crossfade within the moving bounds; no synthetic rig or image deformation. */
@Composable
internal fun Modifier.p6SharedCompanion(guide: V144GuideIdentity): Modifier {
    val shared = LocalOpeningShared.current ?: return this
    val visible = LocalOpeningVisibility.current ?: return this
    return with(shared) {
        this@p6SharedCompanion.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "p6-opening-companion-" + guide.name),
            animatedVisibilityScope = visible,
            boundsTransform = { _, _ -> tween(P6OpeningMotion.HANDOFF_MS, easing = P6OpeningMotion.ease) },
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220)),
        )
    }
}
