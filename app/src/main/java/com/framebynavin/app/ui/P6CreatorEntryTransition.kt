package com.framebynavin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

internal enum class P6CreatorEntryDestination { TODAY }

/** D18: pure visual handoff policy. Durable eligibility and routing are unchanged. */
internal object P6CreatorEntryPolicy {
    const val DURATION_MS = 480L
    const val REDUCED_MOTION_MS = 0L
    const val RETURNING_OVERLAP_MS = 350L
    const val RETURNING_START_MS = P3SignatureTimeline.DURATION_MS - RETURNING_OVERLAP_MS

    fun eligible(
        saveSucceeded: Boolean,
        setupComplete: Boolean,
        profileComplete: Boolean,
        hasExternalLaunch: Boolean,
    ): Boolean = saveSucceeded && setupComplete && profileComplete && !hasExternalLaunch

    fun returningEligible(
        setupComplete: Boolean,
        profileComplete: Boolean,
        hasExternalLaunch: Boolean,
    ): Boolean = setupComplete && profileComplete && !hasExternalLaunch

    fun returningWelcomeAlpha(ms: Long): Float =
        1f - P3SignatureTimeline.smooth(ms, RETURNING_START_MS, P3SignatureTimeline.DURATION_MS)
}

/**
 * The setup content stays in the same composition while it fades away over
 * the live Creator shell. No synthetic title, copied dashboard or extra page.
 * The transparent touch layer prevents duplicate actions and supports skip.
 */
@Composable
internal fun P6CreatorEntryTransition(
    finishing: Boolean,
    onFinished: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduced = p5ReducedMotion()
    val progress = remember { Animatable(0f) }
    val latestFinished by rememberUpdatedState(onFinished)
    var finished by remember { mutableStateOf(false) }

    fun finishOnce() {
        if (finishing && !finished) {
            finished = true
            latestFinished()
        }
    }

    LaunchedEffect(finishing, reduced) {
        if (finishing) {
            if (!reduced) progress.animateTo(
                1f, tween(P6CreatorEntryPolicy.DURATION_MS.toInt(), easing = P6OpeningMotion.ease)
            )
            finishOnce()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .then(if (finishing) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer {
                    alpha = if (finishing) 1f - progress.value else 1f
                    translationY = if (finishing) -5.dp.toPx() * progress.value else 0f
                }
        ) { content() }

        if (finishing) {
            Box(
                Modifier.fillMaxSize()
                    .testTag("p6-creator-entry-transition")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Skip studio transition",
                        onClick = ::finishOnce,
                    )
            )
            BackHandler { finishOnce() }
        }
    }
}
