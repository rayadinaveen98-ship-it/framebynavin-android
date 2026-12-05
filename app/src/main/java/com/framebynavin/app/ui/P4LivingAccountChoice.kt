package com.framebynavin.app.ui

import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

internal val LocalP4LivingEntrance = compositionLocalOf { false }

internal object P4LivingContinuityPolicy {
    fun eligible(
        externalLaunch: Boolean, accountComplete: Boolean,
        setupComplete: Boolean, profileComplete: Boolean, hasSession: Boolean,
    ): Boolean = !externalLaunch && !hasSession &&
        P4AccountEntryPolicy.shouldShowChoice(accountComplete, setupComplete, profileComplete)
}

/** D13: one set of panels, independent curved journeys, no complete-logo swap. */
internal object P4ContinuityTimeline {
    const val TOTAL_MS = 5650L
    const val TRANSFER_START_MS = 4000L
    const val SETTLED_MS = 5440L
    data class Spec(val start: Long, val end: Long, val side: Float, val lift: Float, val tilt: Float)
    data class Frame(val progress: Float, val x: Float, val y: Float,
        val rotation: Float, val scale: Float, val highlight: Float)
    val specs = listOf(
        Spec(4000L, 5210L, -39f, -18f, -9f),
        Spec(4080L, 5340L, 47f, 6f, 8f),
        Spec(4160L, 5440L, -30f, 24f, -7f),
    )
    fun smooth(ms: Long, start: Long, end: Long) = P3SignatureTimeline.smooth(ms, start, end)
    fun panel(ms: Long, index: Int): Frame {
        val s = specs[index]
        val u = smooth(ms, s.start, s.end)
        val arc = if (u == 0f || u == 1f) 0f else sin(PI * u).toFloat()
        return if (arc == 0f) Frame(u, 0f, 0f, 0f, 1f, 0f)
        else Frame(u, s.side * arc, s.lift * arc, s.tilt * arc, 1f + .06f * arc, .27f * arc)
    }
    fun progress(ms: Long) = smooth(ms, TRANSFER_START_MS, SETTLED_MS)
    fun spine(ms: Long) = P3SignatureTimeline.spine(ms) *
        (1f - .92f * smooth(ms, 4000L, 4410L) * (1f - smooth(ms, 4900L, 5440L)))
    fun wordmark(ms: Long) = P3SignatureTimeline.wordmark(ms) * (1f - smooth(ms, 4000L, 4470L))
    fun tagline(ms: Long) = P3SignatureTimeline.tagline(ms) * (1f - smooth(ms, 4000L, 4340L))
    fun headline(ms: Long) = smooth(ms, 4600L, 5380L)
    fun actions(ms: Long) = smooth(ms, 4820L, TOTAL_MS)
}

private val entryBase = Color(0xFF0C0D11)
private val entryIvory = Color(0xFFF1EDE5)
private val entryText = Color(0xFFF6F4F2)
private val entryMuted = Color(0xFFAAA7AF)

@Composable
private fun P4LivingAtmosphere(ms: Long) {
    val base = remember {
        Brush.radialGradient(0f to Color(0xFF202235), .48f to Color(0xFF14151E),
            1f to entryBase, center = Offset.Zero, radius = 1f)
    }
    val blue = remember {
        Brush.radialGradient(listOf(Color(0xFF687BFF).copy(alpha = .22f),
            Color(0xFF687BFF).copy(alpha = 0f)), center = Offset.Zero, radius = 1f)
    }
    val warm = remember {
        Brush.radialGradient(listOf(Color(0xFFEAA18A).copy(alpha = .16f),
            Color(0xFFEAA18A).copy(alpha = 0f)), center = Offset.Zero, radius = 1f)
    }
    val violet = remember {
        Brush.radialGradient(listOf(Color(0xFF9780CC).copy(alpha = .10f),
            Color(0xFF9780CC).copy(alpha = 0f)), center = Offset.Zero, radius = 1f)
    }
    Canvas(Modifier.fillMaxSize()) {
        val unit = minOf(size.width / 360f, 1.dp.toPx())
        val h = P4ContinuityTimeline.progress(ms)
        val uy = size.height / 780f
        fun at(x: Float, y: Float) = Offset(size.width / 2f + (x - 180f) * unit, y * uy)
        val top = P3SignatureTimeline.panel(ms, 0)
        val lower = P3SignatureTimeline.panel(ms, 2)
        val t = P4ContinuityTimeline.panel(ms, 0)
        val b = P4ContinuityTimeline.panel(ms, 2)
        val light = P3SignatureTimeline.light(ms)
        livingGlow(at(180f, 360f - 177f * h), (216f + 25f * h) * unit,
            (230f + 45f * h) * unit, base, P3SignatureTimeline.atmosphere(ms) + .15f * h)
        livingGlow(at(157f + top.x * .7f + t.x + 5f * h,
            337f + top.y * .7f - 158f * t.progress + t.y + 14f * h),
            115f * unit, 105f * unit, blue, light * .9f + .15f * h)
        livingGlow(at(190f + lower.x * .7f + b.x,
            380f + lower.y * .7f - 158f * b.progress + b.y + 26f * h),
            100f * unit, 100f * unit, warm, light * .73f * (1f - .6f * h))
        livingGlow(at(180f, 165f), 198f * unit, 195f * unit, violet, .8f * h)
    }
}

/**
 * The first-run account surface owns the intro and destination simultaneously.
 * It invokes the original V23 callbacks; no credentials, persistence or routing
 * are implemented here. Subsequent Back returns render the settled surface.
 */
@Composable
internal fun P4LivingAccountChoice(
    playEntrance: Boolean,
    onEntranceFinished: () -> Unit,
    onCreate: () -> Unit,
    onSignIn: () -> Unit,
    onContinueLocally: () -> Unit,
    error: String?,
    screen: P4AccountEntryStep = P4AccountEntryStep.CHOICE,
    busy: Boolean = false,
    verifying: Boolean = false,
    onGoogleSignIn: () -> Unit = {},
    onBack: () -> Unit = {},
    onGoogleSignUp: () -> Unit = {},
    onReviewCreate: () -> Unit = {},
    displayName: String = "",
    username: String = "",
    hasSession: Boolean = false,
    onDisplayNameChange: (String) -> Unit = {},
    onUsernameChange: (String) -> Unit = {},
    onClaimCreatorId: () -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val reduced = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val finishedCallback by rememberUpdatedState(onEntranceFinished)
    var elapsed by remember { mutableLongStateOf(if (playEntrance) 0L else P4ContinuityTimeline.TOTAL_MS) }
    LaunchedEffect(playEntrance, reduced) {
        if (!playEntrance) {
            elapsed = P4ContinuityTimeline.TOTAL_MS
            return@LaunchedEffect
        }
        if (reduced) {
            elapsed = P4ContinuityTimeline.TRANSFER_START_MS
            delay(P3SignatureTimeline.REDUCED_DURATION_MS)
            elapsed = P4ContinuityTimeline.TOTAL_MS
            finishedCallback()
            return@LaunchedEffect
        }
        elapsed = 0L
        val track = withContext(Dispatchers.Default) {
            runCatching { V199WelcomeSound.prepare(context) }.getOrNull()
        }
        val started = SystemClock.elapsedRealtimeNanos()
        try {
            runCatching { track?.play() }
            while (elapsed < P4ContinuityTimeline.TOTAL_MS) {
                withFrameNanos {
                    elapsed = ((SystemClock.elapsedRealtimeNanos() - started) / 1_000_000L)
                        .coerceAtMost(P4ContinuityTimeline.TOTAL_MS)
                }
            }
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
        }
        finishedCallback()
    }
    val ms = if (!playEntrance) P4ContinuityTimeline.TOTAL_MS
        else if (reduced && elapsed < P4ContinuityTimeline.TOTAL_MS) 4000L else elapsed
    val ready = ms >= P4ContinuityTimeline.TOTAL_MS
    val h = P4ContinuityTimeline.progress(ms)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    // Back during the noninteractive ident must not reveal the underlying OS.
    BackHandler(enabled = !ready || (screen != P4AccountEntryStep.CHOICE && busy)) { }
    LaunchedEffect(screen) { scroll.scrollTo(0) }
    val compact by animateFloatAsState(
        targetValue = if (screen == P4AccountEntryStep.CREATOR_ID) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(P4SignInMotion.DURATION_MS, easing = P4SignInMotion.easing),
        label = "p4-identity-header",
    )
    BoxWithConstraints(Modifier.fillMaxSize().testTag("p4-account-entry")
        .background(entryBase).statusBarsPadding().navigationBarsPadding().imePadding()) {
        val safeHeight = maxHeight
        val referenceUnit = minOf(maxWidth / 360f, 1.dp)
        // Adapt the approved 360x780 layout to usable viewport, with a minimum
        // logo/header gap and scrollable actions on compact or large-text devices.
        val geometry = P4StudioIdentityPolicy.geometry(compact)
        val markSize = (geometry.markDp * 152f / 130f).dp * referenceUnit.value
        val finalScale = 130f / 152f
        val destinationY = maxOf(markSize / 2f + 12.dp, safeHeight * (geometry.centerY / 780f))
        val startY = maxOf(markSize / 2f + 12.dp, safeHeight * (351f / 780f))
        val travel = startY - destinationY
        val headerY = maxOf(safeHeight * geometry.headerFraction,
            destinationY + markSize / 2f + (24f - 12f * compact).dp)
        P4LivingAtmosphere(ms)
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll, enabled = ready)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height((destinationY - markSize / 2f).coerceAtLeast(0.dp)))
            Box(Modifier.size(markSize).testTag("p4-brand-mark")) {
                // Same four persistent vector layers from the first frame to
                // the account surface. The final transform is exactly aligned.
                Image(painterResource(R.drawable.p3_backlot_spine), contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val z = P3SignatureTimeline.markScale(ms) +
                            (finalScale - P3SignatureTimeline.markScale(ms)) * h
                        scaleX = z
                        scaleY = z
                        translationY = (travel * (1f - h) + P3SignatureTimeline.compositionY(ms).dp).toPx()
                        alpha = P4ContinuityTimeline.spine(ms)
                    })
                for (index in P4ContinuityTimeline.specs.indices) {
                    val frame = P4ContinuityTimeline.panel(ms, index)
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val z = P3SignatureTimeline.markScale(ms) +
                            (finalScale - P3SignatureTimeline.markScale(ms)) * frame.progress
                        scaleX = z
                        scaleY = z
                        translationX = (referenceUnit * frame.x).toPx()
                        translationY = (travel * (1f - frame.progress) +
                            referenceUnit * frame.y + P3SignatureTimeline.compositionY(ms).dp).toPx()
                    }) {
                        LivingPanel(index, ms, frame.rotation, frame.scale, frame.highlight)
                    }
                }
            }
            Spacer(Modifier.height((headerY - destinationY - markSize / 2f).coerceAtLeast(0.dp)))
            // Screen 02 and 03 share the SAME mark, atmosphere and scroll container.
            // Only the interactive content is animated; no splash replay or logo replacement.
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = {
                    if (reduced) {
                        (EnterTransition.None togetherWith ExitTransition.None)
                            .using(SizeTransform(clip = false) { _, _ -> tween(0) })
                    } else {
                        val forward = targetState != P4AccountEntryStep.CHOICE &&
                            initialState != P4AccountEntryStep.CREATOR_ID
                        val easing = P4SignInMotion.easing
                        val enter = fadeIn(tween(P4SignInMotion.IN_MS,
                            delayMillis = P4SignInMotion.IN_DELAY_MS, easing = easing)) +
                            slideInVertically(tween(P4SignInMotion.IN_MS,
                                delayMillis = P4SignInMotion.IN_DELAY_MS, easing = easing)) {
                                with(density) { (if (forward) 14.dp else -12.dp).roundToPx() }
                            }
                        val exit = fadeOut(tween(P4SignInMotion.OUT_MS, easing = easing)) +
                            slideOutVertically(tween(P4SignInMotion.OUT_MS, easing = easing)) {
                                with(density) { (if (forward) -12.dp else 14.dp).roundToPx() }
                            }
                        (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ ->
                            tween(P4SignInMotion.DURATION_MS, easing = LinearEasing)
                        })
                    }
                },
                label = "p4-pure-continuity",
            ) { shown ->
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()) {
                    if (shown == P4AccountEntryStep.SIGN_IN) {
                        P4PureSignInContent(
                            busy = busy, verifying = verifying, reduced = reduced,
                            enabled = ready && screen == shown,
                            error = error, onGoogle = onGoogleSignIn,
                        )
                    } else if (shown != P4AccountEntryStep.CHOICE) {
                        P4StudioIdentityContent(
                            screen = shown, enabled = ready && screen == shown,
                            busy = busy, verifying = verifying, reduced = reduced, error = error,
                            displayName = displayName, username = username, hasSession = hasSession,
                            onDisplayNameChange = onDisplayNameChange,
                            onUsernameChange = onUsernameChange,
                            onGoogle = onGoogleSignUp, onReviewCreate = onReviewCreate,
                            onClaimCreatorId = onClaimCreatorId,
                        )
                    } else {
                        if (ms >= 4600L) {
                            val textIn = P4ContinuityTimeline.headline(ms)
                            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer {
                                alpha = textIn
                                translationY = (18f * (1f - textIn)).dp.toPx()
                            }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Your creative\nspace awaits.", color = entryText, fontSize = 30.sp,
                                    lineHeight = 37.sp, fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-1.2).sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(15.dp))
                                Text("Choose how you'd like to begin.", color = entryMuted,
                                    fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                            }
                        }
                        if (ms >= 4820L) {
                            val buttonsIn = P4ContinuityTimeline.actions(ms)
                            Spacer(Modifier.height(34.dp))
                            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer {
                                alpha = buttonsIn
                                translationY = (15f * (1f - buttonsIn)).dp.toPx()
                            }, horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = onCreate, enabled = ready && screen == P4AccountEntryStep.CHOICE,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("p4-open-sign-up"),
                                    colors = ButtonDefaults.buttonColors(containerColor = entryIvory,
                                        contentColor = Color(0xFF191719), disabledContainerColor = entryIvory,
                                        disabledContentColor = Color(0xFF191719)),
                                    shape = RoundedCornerShape(14.dp)) {
                                    Text("Create account", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                                OutlinedButton(onClick = onSignIn, enabled = ready && screen == P4AccountEntryStep.CHOICE,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("p4-open-sign-in"),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE9E5DF),
                                        disabledContentColor = Color(0xFFE9E5DF)),
                                    border = BorderStroke(1.dp, Color(0xFF4B4853)), shape = RoundedCornerShape(14.dp)) {
                                    Text("Sign in", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HorizontalDivider(Modifier.weight(1f), color = Color.White.copy(alpha = .07f))
                                    Text("OR", color = Color(0xFFAAA7AF), fontSize = 10.sp, letterSpacing = 1.4.sp)
                                    HorizontalDivider(Modifier.weight(1f), color = Color.White.copy(alpha = .07f))
                                }
                                TextButton(onClick = onContinueLocally, enabled = ready && screen == P4AccountEntryStep.CHOICE,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("p4-continue-without-account"),
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFBFBAC3),
                                        disabledContentColor = Color(0xFFBFBAC3))) {
                                    Text("Continue without account", fontSize = 14.sp, textAlign = TextAlign.Center)
                                }
                                if (!error.isNullOrBlank()) {
                                    Text(error, color = entryText, fontSize = 12.sp, lineHeight = 18.sp,
                                        modifier = Modifier.testTag("p4-account-error"))
                                }
                            }
                        }
            
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        if (screen != P4AccountEntryStep.CHOICE) {
            TextButton(
                onClick = onBack, enabled = ready && !busy,
                modifier = Modifier.align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 8.dp).heightIn(min = 48.dp)
                    .testTag("p4-back"),
                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDDD9E2)),
            ) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("Back", fontSize = 14.sp)
            }
        }
        // Welcome typography is separate from the account layout and completely
        // removed after its dissolve. It never appears below the settled mark.
        if (ms < 4470L) {
            val w = P3SignatureTimeline.wordmark(ms)
            val g = P3SignatureTimeline.tagline(ms)
            Column(Modifier.align(Alignment.TopCenter)
                .offset(y = startY + markSize / 2f + 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Backlot", color = entryText, fontSize = 32.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-.75f + 1.5f * (1f - w)).sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = P4ContinuityTimeline.wordmark(ms)
                        translationY = (9f * (1f - w) - 10f * h).dp.toPx()
                    })
                Spacer(Modifier.height(11.dp))
                Text("BUILT FOR CREATORS", color = entryMuted, fontSize = 10.sp,
                    fontWeight = FontWeight.Medium, letterSpacing = (2.4f + 1.25f * (1f - g)).sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = P4ContinuityTimeline.tagline(ms)
                        translationY = (4f * (1f - g) - 5f * h).dp.toPx()
                    })
            }
        }
    }
}
