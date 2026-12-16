package com.framebynavin.app.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** D16: no manual pose controls in onboarding; no new character art or stored data. */
internal object P5LivingStudioPolicy {
    const val ENTRANCE_MS = 650
    const val POSE_CHANGE_MS = 220
    const val THINK_AFTER_MS = 8000L
    const val THINK_DURATION_MS = 2500L
    fun celebrationMs(reduced: Boolean): Long = if (reduced) 350L else 700L

    fun showGate(gate: P6aUnifiedFirstRunGate, celebrating: Boolean): Boolean =
        gate == P6aUnifiedFirstRunGate.COMPANION ||
            (gate == P6aUnifiedFirstRunGate.FIVE_PAGE_SETUP && celebrating)

    fun pose(elapsedMs: Long, confirmed: Boolean, reduced: Boolean): P5CompanionPose = when {
        confirmed -> P5CompanionPose.CELEBRATE
        !reduced && elapsedMs >= THINK_AFTER_MS &&
            elapsedMs < THINK_AFTER_MS + THINK_DURATION_MS -> P5CompanionPose.THINKING
        else -> P5CompanionPose.WELCOME
    }
}

@Composable
internal fun p5ReducedMotion(): Boolean {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

private val studioBase = P6OpeningPalette.background
private val studioText = P6OpeningPalette.foreground
private val studioMuted = P6OpeningPalette.supporting
private val studioIvory = P6OpeningPalette.foreground
private fun studioAccent(guide: V144GuideIdentity): Color = P6OpeningPalette.gold

@Composable
private fun LivingStudioLight(candidate: V144GuideIdentity, reduced: Boolean) {
    val accent by androidx.compose.animation.animateColorAsState(
        targetValue = studioAccent(candidate),
        animationSpec = if (reduced) snap() else tween(450),
        label = "p5StudioLight",
    )
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.width * .90f
        if (radius > 0f) {
            val center = Offset(size.width / 2f, size.height * .38f)
            drawCircle(brush = Brush.radialGradient(
                listOf(accent.copy(alpha = .14f), accent.copy(alpha = 0f)),
                center = center, radius = radius),
                radius = radius, center = center)
        }
    }
}

@Composable
private fun LivingStudioPortrait(
    guide: V144GuideIdentity, pose: P5CompanionPose, reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = studioAccent(guide)
    Box(modifier.testTag("p5-character-stage"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = minOf(size.width, size.height) * .46f
            if (radius > 0f) {
                // A soft, off-axis warm key keeps dark fabric readable without
                // changing either approved character's colors or face.
                val center = Offset(size.width * .44f, size.height * .38f)
                drawCircle(brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = .16f), accent.copy(alpha = .04f), accent.copy(alpha = 0f)),
                    center = center, radius = radius * 1.25f),
                    radius = radius * 1.25f, center = center)
                val apertureCenter = Offset(size.width / 2f, size.height * .47f)
                drawCircle(accent.copy(alpha = .08f), center = apertureCenter, radius = radius,
                    style = Stroke(width = 1.dp.toPx()))
                val floorSize = Size(minOf(size.width, size.height) * .75f, size.height * .07f)
                val floorCenter = Offset(size.width / 2f, size.height * .94f)
                drawOval(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = .12f), accent.copy(alpha = 0f)),
                        center = floorCenter, radius = floorSize.width * .55f,
                    ),
                    topLeft = floorCenter - Offset(floorSize.width / 2f, floorSize.height / 2f),
                    size = floorSize,
                )
            }
        }
        Crossfade(targetState = guide to pose,
            animationSpec = if (reduced) snap() else tween(P5LivingStudioPolicy.POSE_CHANGE_MS),
            modifier = Modifier.fillMaxSize().padding(8.dp).p6SharedCompanion(guide),
            label = "p5LivingPose") { (character, characterPose) ->
            // Existing original artwork and breathing renderer, never redrawn.
            V144GuideCharacter(guide = character,
                state = P5CompanionSelectionPolicy.characterState(characterPose),
                modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun P5LivingStudioContent(
    onSelect: (V144GuideIdentity) -> Unit,
    saveError: Boolean,
    confirmed: V144GuideIdentity?,
) {
    var previewName by rememberSaveable { mutableStateOf(V145SelectableGuides.first().name) }
    val candidate = confirmed ?: P5CompanionSelectionPolicy.previewable(previewName)
    val reduced = p5ReducedMotion()
    var pose by remember { mutableStateOf(P5CompanionPose.WELCOME) }
    var entered by remember { mutableStateOf(false) }
    val entrance by animateFloatAsState(
        targetValue = if (entered || reduced) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(P5LivingStudioPolicy.ENTRANCE_MS,
            easing = P4SignInMotion.easing),
        label = "p5LivingEntrance",
    )
    LaunchedEffect(Unit) { entered = true }
    LaunchedEffect(candidate, confirmed, reduced) {
        pose = P5LivingStudioPolicy.pose(0L, confirmed != null, reduced)
        if (confirmed == null && !reduced) {
            // One quiet automatic thinking moment per preview, no manual pose buttons.
            delay(P5LivingStudioPolicy.THINK_AFTER_MS)
            pose = P5LivingStudioPolicy.pose(P5LivingStudioPolicy.THINK_AFTER_MS, false, false)
            delay(P5LivingStudioPolicy.THINK_DURATION_MS)
            pose = P5CompanionPose.WELCOME
        }
    }
    val shownPose = if (confirmed != null) P5CompanionPose.CELEBRATE else pose
    val scroll = rememberScrollState()
    BackHandler(enabled = confirmed != null) { }
    Surface(Modifier.fillMaxSize().testTag("p5-first-run-companion-choice"), color = studioBase) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val portraitHeight = minOf(285.dp, maxWidth * .76f).coerceAtLeast(120.dp)
            LivingStudioLight(candidate, reduced)
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(horizontal = 24.dp, vertical = 22.dp)
                    .graphicsLayer {
                        alpha = entrance
                        translationY = (9f * (1f - entrance)).dp.toPx()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("YOUR CREATIVE COMPANION", color = P6OpeningPalette.gold,
                        fontSize = 10.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center)
                    Text(if (confirmed == null) "Meet your\ncompanion." else "Let’s create together.",
                        color = studioText, fontSize = 29.sp, lineHeight = 35.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = (-.9).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Text(if (confirmed == null) "Every creative journey deserves a little company."
                        else "Your companion is ready.",
                        color = studioMuted, fontSize = 14.sp, lineHeight = 20.sp,
                        textAlign = TextAlign.Center)
                    LivingStudioPortrait(candidate, shownPose, reduced,
                        Modifier.fillMaxWidth().height(portraitHeight))
                    Text(candidate.displayName, color = studioText, fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Text(candidate.description, color = studioMuted,
                        fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                    if (confirmed == null) {
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            V145SelectableGuides.forEach { guide ->
                                val selectedGuide = candidate == guide
                                val accent = P6OpeningPalette.red
                                Surface(
                                    onClick = { previewName = guide.name; pose = P5CompanionPose.WELCOME },
                                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                                        .testTag("v217-choice-" + guide.name)
                                        .semantics {
                                            selected = selectedGuide
                                            contentDescription = "Preview " + guide.displayName
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, if (selectedGuide) accent else P6OpeningPalette.line),
                                    color = if (selectedGuide) P6OpeningPalette.selected else P6OpeningPalette.surface,
                                ) {
                                    Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center) {
                                        Image(painterResource(v4CompanionDisplayDrawable(guide, CinePulseState.WAVE)),
                                            contentDescription = null, contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(40.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(guide.displayName, color = studioText, fontSize = 14.sp,
                                            fontWeight = if (selectedGuide) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                        Button(onClick = { onSelect(candidate) },
                            enabled = P5CompanionSelectionPolicy.canCommit(candidate),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                .testTag("v217-choose-button-" + candidate.name),
                            colors = ButtonDefaults.buttonColors(containerColor = studioIvory,
                                contentColor = P6OpeningPalette.background),
                            shape = RoundedCornerShape(14.dp)) {
                            Text("Continue with " + candidate.displayName,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center)
                        }
                        if (saveError) {
                            Text("Couldn't save this companion. Please try again.",
                                color = studioText, fontSize = 13.sp, lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("p5-save-error")
                                    .semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        Text("Change your companion anytime in Settings. Your companion does not send messages or change reminders without your action.",
                            color = studioMuted, fontSize = 12.sp, lineHeight = 17.sp,
                            textAlign = TextAlign.Center)
                    } else {
                        Text("Continuing to your creator setup…", color = studioMuted,
                            fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("p5-selection-celebration"))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
