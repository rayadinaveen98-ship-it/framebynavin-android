package com.framebynavin.app.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.framebynavin.app.ui.theme.BacklotBackground
import com.framebynavin.app.widget.CreatorWidgetLaunch
import com.framebynavin.app.data.CreatorOsSettingsStore
import com.framebynavin.app.cloud.CloudSyncManager

internal object V151LaunchPolicy {
    /** Normal launches show the minimal 3-panel signature; widget/deep-link launches remain instant. */
    fun shouldShowCinematicIdent(externalLaunch: Boolean): Boolean = !externalLaunch
}

internal object V151SetupPolicy {
    /** Guide choice is a separate gate; once selected, incomplete creator setup must remain visible. */
    fun needsCreatorSetup(
        onboardingComplete: Boolean,
        profileComplete: Boolean,
    ): Boolean = !onboardingComplete || !profileComplete
}

/**
 * The P3 vector signature plays for normal Backlot launches. Widget/deep-link launches
 * stay instant so a targeted action is never blocked by branding.
 *
 * Guide identity is intentionally handled separately by V144GuideChoiceGate.
 */
@Composable
fun V131LaunchGate(externalLaunch: CreatorWidgetLaunch?) {
    val context = LocalContext.current
    // A single native composition owns both assemblies on a fresh, local
    // first-run account-choice path. Never speculate about a signed-in identity.
    // Keep the composition path stable across Activity recreation so the
    // in-progress Creator setup can restore its saveable state. A new task still
    // evaluates the persisted gates and external intent from scratch.
    val continuousEntry = rememberSaveable {
        if (externalLaunch != null) false else runCatching {
            val settings = CreatorOsSettingsStore(context.applicationContext).snapshot()
            P4LivingContinuityPolicy.eligible(
                externalLaunch = false,
                accountComplete = settings.accountOnboardingComplete,
                setupComplete = settings.onboardingComplete,
                profileComplete = settings.creatorProfile.isComplete,
                hasSession = CloudSyncManager(context.applicationContext).localState().session != null,
            )
        }.getOrDefault(false)
    }
    if (continuousEntry) {
        CompositionLocalProvider(LocalP4LivingEntrance provides (externalLaunch == null)) {
            FrameByNavinV101BApp(externalLaunch = externalLaunch)
        }
        return
    }
    // D18: only an already-completed profile can use the returning handoff.
    // Fresh/incomplete and recovery routes retain their original entrance.
    val returningReady = remember {
        runCatching {
            val settings = CreatorOsSettingsStore(context.applicationContext).snapshot()
            P6CreatorEntryPolicy.returningEligible(
                setupComplete = settings.onboardingComplete,
                profileComplete = settings.creatorProfile.isComplete,
                hasExternalLaunch = externalLaunch != null,
            )
        }.getOrDefault(false)
    }
    if (returningReady) {
        P6ReturningLaunch(externalLaunch)
        return
    }
    val shouldShowIdent = remember(externalLaunch?.nonce) {
        V151LaunchPolicy.shouldShowCinematicIdent(externalLaunch = externalLaunch != null)
    }
    var welcomeDone by remember(shouldShowIdent) { mutableStateOf(!shouldShowIdent) }

    LaunchedEffect(externalLaunch?.nonce) {
        if (externalLaunch != null) welcomeDone = true
    }

    Surface(modifier = Modifier.fillMaxSize(), color = BacklotBackground) {
        AnimatedContent(
            targetState = welcomeDone,
            transitionSpec = {
                fadeIn(tween(240)) togetherWith fadeOut(tween(180))
            },
            label = "launchGate",
        ) { ready ->
            if (ready) {
                FrameByNavinV101BApp(externalLaunch = externalLaunch)
            } else {
                P3BacklotSignatureWelcome(
                    onFinished = { welcomeDone = true },
                )
            }
        }
    }
}

/** Same native Home composition, mounted beneath the existing signature for
 * its final 350 ms. Normal Activity resume never remounts this gate.
 * Configuration recreation after entry does not replay the ident. */
@Composable
private fun P6ReturningLaunch(externalLaunch: CreatorWidgetLaunch?) {
    var done by rememberSaveable { mutableStateOf(false) }
    var handoff by remember { mutableStateOf(false) }
    val ready = done || externalLaunch != null
    LaunchedEffect(externalLaunch?.nonce) {
        if (externalLaunch != null) done = true
    }
    Surface(Modifier.fillMaxSize(), color = BacklotBackground) {
        Box(Modifier.fillMaxSize()) {
            if (ready || handoff) {
                Box(Modifier.fillMaxSize().then(
                    if (ready) Modifier else Modifier.clearAndSetSemantics {}
                )) {
                    FrameByNavinV101BApp(externalLaunch = externalLaunch)
                }
            }
            if (!ready) {
                P3BacklotSignatureWelcome(
                    onReturningHandoff = { handoff = true },
                    onFinished = { done = true },
                )
                // Only the already-approved welcome duration owns touch.
                // No tap is required and no new screen is introduced.
                if (handoff) Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                })
            }
        }
    }
}
