@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.framebynavin.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.CreatorModeRegistry
import com.framebynavin.app.data.CreatorModeDefinition
import com.framebynavin.app.data.CreatorPlatformRegistry
import com.framebynavin.app.data.CreatorProfile
import com.framebynavin.app.data.ProductionStyleRegistry
import com.framebynavin.app.ui.theme.*

private val titles = listOf("What do you create?", "Where do you publish?",
    "How do you create?", "What are your goals?", "Reminders & alerts")
private val tips = listOf("Pick your main type of work.",
    "Choose at least one. This doesn't connect any accounts.",
    "Choose up to six methods, or skip.",
    "Pick up to three goals and a weekly target.",
    "All permissions are optional.")
private val setupPoses = listOf(CinePulseState.PRESENT, CinePulseState.LISTEN,
    CinePulseState.POINT, CinePulseState.THINK, CinePulseState.PRESENT)
private val permissionLabels = listOf("Notifications", "Exact timing",
    "Full-screen alerts", "Battery settings")
private val permissionDetails = listOf("Show reminder notifications.",
    "Allow Android to schedule reminders exactly.", "Show supported reminders full screen.",
    "Review restrictions on background reminders.")

@Composable
private fun setupSupporting() = if (VisualExperiencePrefs.isLight) BacklotSecondaryText else P6OpeningPalette.supporting

private fun modeIcon(id: String): ImageVector = when (id) {
    "film_entertainment" -> Icons.Outlined.MovieCreation
    "gaming" -> Icons.Outlined.SportsEsports
    "education" -> Icons.Outlined.MenuBook
    "tech" -> Icons.Outlined.Computer
    "lifestyle" -> Icons.Outlined.FavoriteBorder
    "business_career" -> Icons.Outlined.WorkOutline
    "music_audio" -> Icons.Outlined.MusicNote
    "art_design" -> Icons.Outlined.Palette
    "news_commentary" -> Icons.Outlined.Article
    "food" -> Icons.Outlined.Restaurant
    "travel_outdoors" -> Icons.Outlined.Landscape
    "health_fitness" -> Icons.Outlined.FitnessCenter
    else -> Icons.Outlined.Dashboard
}

@Composable
private fun SetupSectionTitle(title: String, hint: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.weight(1f), color = BacklotPrimaryText,
            fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
        if (hint.isNotEmpty()) Text(hint, color = setupSupporting(), fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun SetupHint(text: String) {
    Text(text, color = setupSupporting(), fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
private fun SetupChoice(
    title: String, detail: String? = null, selected: Boolean, enabled: Boolean,
    onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
) {
    Surface(onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = if (detail.isNullOrBlank()) 48.dp else 56.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BacklotSurfaceSelected else BacklotSurface,
        border = BorderStroke(1.dp, if (selected) BacklotAccent else BacklotBorder),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null,
                tint = if (selected) BacklotAccent else BacklotSecondaryAccent,
                modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = BacklotPrimaryText, fontSize = 14.sp,
                    lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(detail, color = setupSupporting(), fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null,
                tint = BacklotSecondaryAccent, modifier = Modifier.size(18.dp))
            else if (icon == null) Icon(Icons.Outlined.CheckBoxOutlineBlank, null,
                tint = setupSupporting(), modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun SetupChip(title: String, selected: Boolean, enabled: Boolean = true,
    onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp).semantics { this.selected = selected },
        shape = RoundedCornerShape(10.dp), color = if (selected) BacklotSurfaceSelected else BacklotSurface,
        border = BorderStroke(1.dp, if (selected) BacklotAccent else BacklotBorder)) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Outlined.Check, null, tint = BacklotSecondaryAccent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(title, color = BacklotPrimaryText, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SetupReviewLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = BacklotSecondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(value.ifBlank { "Not selected" }, color = BacklotPrimaryText, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
internal fun P6CreatorSetupSurface(
    page: Int, primaryMode: String, secondaryModes: Set<String>, platforms: Set<String>,
    styles: Set<String>, selectedGoals: Set<String>, primaryGoal: String, weeklyTarget: Int,
    creatorGoals: List<String>, selectedModeDefinition: CreatorModeDefinition,
    orderedProductionStyles: List<String>, permissionReady: List<Boolean>,
    permissionActions: List<() -> Unit>, enabled: Boolean, saveFailed: Boolean,
    onClose: (() -> Unit)?, onPrimaryMode: (String) -> Unit, onSecondaryMode: (String) -> Unit,
    onPlatform: (String) -> Unit, onStyle: (String) -> Unit, onGoal: (String) -> Unit,
    onFocus: (String) -> Unit, onTarget: (Int) -> Unit, onBack: () -> Unit, onPrimary: () -> Unit,
) {
    val reduced = p5ReducedMotion()
    val transition = updateTransition(page, label = "directorCutSetupPage")
    val density = LocalDensity.current
    val guide = V144GuidePrefs.currentGuide
    val interactive = !transition.isRunning
    val oneColumn = density.fontScale >= 1.35f || LocalConfiguration.current.screenWidthDp < 340
    val header: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(BacklotAccent, RoundedCornerShape(50)))
                Spacer(Modifier.width(7.dp))
                Text(if (onClose != null) "REVIEW CREATOR SETUP" else "CREATOR SETUP",
                    color = BacklotSecondaryAccent, fontSize = 11.sp, letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(P6OpeningMotion.stepLabel(page), color = BacklotSecondaryAccent,
                    fontSize = 12.sp, modifier = Modifier.testTag("p6-setup-step"))
            }
            Spacer(Modifier.height(13.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(5) { index ->
                    val color by animateColorAsState(
                        targetValue = if (index < page) BacklotSecondaryAccent
                            else if (index == page) BacklotAccent else BacklotBorder,
                        animationSpec = if (reduced) snap() else tween(P6OpeningMotion.PROGRESS_MS),
                        label = "setupProgress" + index,
                    )
                    Box(Modifier.weight(1f).height(3.dp).background(color, RoundedCornerShape(3.dp)))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().heightIn(min = 96.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                transition.AnimatedContent(
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        if (reduced) (EnterTransition.None togetherWith ExitTransition.None)
                            .using(SizeTransform(clip = false) { _, _ -> tween(0) })
                        else (fadeIn(tween(320, delayMillis = P6OpeningMotion.PAGE_OUT_MS,
                            easing = P6OpeningMotion.ease)) +
                            slideInVertically(tween(320, delayMillis = P6OpeningMotion.PAGE_OUT_MS,
                                easing = P6OpeningMotion.ease)) { with(density) { 7.dp.roundToPx() } } togetherWith
                            (fadeOut(tween(P6OpeningMotion.PAGE_OUT_MS)) +
                                slideOutVertically(tween(P6OpeningMotion.PAGE_OUT_MS)) {
                                    with(density) { (-5).dp.roundToPx() }
                                })).using(SizeTransform(clip = false))
                    },
                ) { shown ->
                    Column {
                        Text(titles[shown], color = BacklotPrimaryText, fontSize = 27.sp,
                            lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.7).sp)
                        Spacer(Modifier.height(9.dp))
                        Text(tips[shown], color = setupSupporting(), fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
                // This companion slot never leaves composition during page changes.
                // The first-run host matches it with the selection screen portrait.
                Box(Modifier.size(width = if (oneColumn) 68.dp else 94.dp,
                    height = if (oneColumn) 78.dp else 96.dp)
                    .p6SharedCompanion(guide), contentAlignment = Alignment.Center) {
                    Crossfade(targetState = setupPoses[page],
                        animationSpec = if (reduced) snap() else tween(220),
                        label = "setupCompanionPose") { pose ->
                        V144GuideCharacter(guide, pose, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
    val body: @Composable (Int) -> Unit = { shown ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val active = interactive && page == shown
            when (shown) {
                0 -> {
                    SetupSectionTitle("Primary creator mode", "Choose one")
                    if (oneColumn) {
                        CreatorModeRegistry.definitions.forEach { mode ->
                            SetupChoice(mode.label, selected = primaryMode == mode.label, enabled = active,
                                onClick = { onPrimaryMode(mode.label) }, modifier = Modifier.fillMaxWidth(),
                                icon = modeIcon(mode.id))
                        }
                    } else {
                        CreatorModeRegistry.definitions.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { mode ->
                                    SetupChoice(mode.label, selected = primaryMode == mode.label, enabled = active,
                                        onClick = { onPrimaryMode(mode.label) },
                                        modifier = Modifier.weight(1f), icon = modeIcon(mode.id))
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (primaryMode.isNotBlank()) {
                        Surface(Modifier.fillMaxWidth(), color = BacklotSurface,
                            shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BacklotBorder)) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.width(2.dp).height(54.dp).background(BacklotSecondaryAccent))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("TAILORED TO YOUR CRAFT", color = BacklotSecondaryAccent,
                                        fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
                                    SetupHint(selectedModeDefinition.description)
                                    SetupHint("Guides suggestions. It won’t limit your projects.")
                                }
                            }
                        }
                        HorizontalDivider(color = BacklotBorder)
                        SetupSectionTitle("Secondary modes", "${secondaryModes.size} / 3")
                        SetupHint("Optional. Pick up to three.")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            CreatorModeRegistry.labels.filter { it != primaryMode }.forEach { item ->
                                val selected = item in secondaryModes
                                SetupChip(item, selected, active && (selected ||
                                    secondaryModes.size < CreatorProfile.MAX_SECONDARY_MODES)) { onSecondaryMode(item) }
                            }
                        }
                    }
                }
                1 -> {
                    SetupSectionTitle("Publishing platforms", "Choose one or more")
                    CreatorPlatformRegistry.definitions.forEach { platform ->
                        SetupChoice(platform.name, platform.formats.joinToString(" · "),
                            platform.name in platforms, active, { onPlatform(platform.name) },
                            Modifier.fillMaxWidth())
                    }
                }
                2 -> {
                    SetupSectionTitle("Production styles", "${styles.size} / 6")
                    SetupHint("Suggested methods come first; pick any.")
                    val recommended = CreatorModeRegistry.suggestedProductionStyles(primaryMode)
                    orderedProductionStyles.forEach { item ->
                        val selected = item in styles
                        val description = when (ProductionStyleRegistry.definition(item)?.id) {
                            "voiceover" -> "Narration over visuals."
                            "talking_head" -> "Speak directly to camera."
                            "gameplay_capture" -> "Record game footage."
                            "screen_recording" -> "Record an app or screen."
                            "camera_broll" -> "Film original footage or B-roll."
                            "livestream" -> "Create around a live broadcast."
                            "audio_only" -> "Make audio-first work."
                            "animation_motion" -> "Use animation or motion graphics."
                            "writing" -> "Create text-led work."
                            "mixed_hybrid" -> "Combine two or more methods."
                            else -> ""
                        }
                        SetupChoice(item, (if (item in recommended) "Recommended · " else "") + description,
                            selected, active && (selected || styles.size < CreatorProfile.MAX_PRODUCTION_STYLES),
                            { onStyle(item) }, Modifier.fillMaxWidth())
                    }
                }
                3 -> {
                    SetupSectionTitle("Creator goals", "${selectedGoals.size} / 3")
                    creatorGoals.forEach { item ->
                        val selected = item in selectedGoals
                        SetupChoice(item, selected = selected,
                            enabled = active && (selected || selectedGoals.size < CreatorProfile.MAX_ACTIVE_GOALS),
                            onClick = { onGoal(item) }, modifier = Modifier.fillMaxWidth())
                    }
                    if (selectedGoals.size > 1) {
                        Surface(Modifier.fillMaxWidth(), color = BacklotSurface,
                            shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, BacklotSecondaryAccent.copy(alpha = .55f))) {
                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("PRIMARY FOCUS", color = BacklotSecondaryAccent,
                                    fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
                                SetupHint("Choose your main goal.")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    selectedGoals.sorted().forEach { item ->
                                        SetupChip(item, primaryGoal == item, active) { onFocus(item) }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = BacklotBorder)
                    SetupSectionTitle("Weekly publishing target", "Pieces per week")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 5, 7).forEach { value ->
                            SetupChip(value.toString(), weeklyTarget == value, active) { onTarget(value) }
                        }
                    }
                    SetupHint("Change this later in settings.")
                }
                else -> {
                    SetupSectionTitle("Reminder permissions", "Optional")
                    permissionLabels.forEachIndexed { index, label ->
                        Surface(onClick = permissionActions[index], enabled = active,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("p4-setup-permission-$index"),
                            shape = RoundedCornerShape(13.dp), color = BacklotSurface,
                            border = BorderStroke(1.dp, BacklotBorder)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(label, color = BacklotPrimaryText, fontSize = 14.sp,
                                        lineHeight = 19.sp, fontWeight = FontWeight.Medium)
                                    Text(permissionDetails[index], color = setupSupporting(), fontSize = 12.sp, lineHeight = 17.sp)
                                }
                                Text(if (permissionReady[index]) "READY" else "SET UP",
                                    color = if (permissionReady[index]) BacklotSuccess else BacklotSecondaryAccent,
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    SetupHint("Skip all permissions if you prefer. Delivery depends on Android and device settings.")
                    Surface(Modifier.fillMaxWidth(), color = BacklotSurface,
                        shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, BacklotBorder)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("YOUR CREATIVE PROFILE", color = BacklotSecondaryAccent,
                                fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold)
                            val rows = listOf("Companion" to guide.displayName,
                                "Primary mode" to primaryMode,
                                "Secondary modes" to secondaryModes.sorted().joinToString().ifBlank { "None" },
                                "Platforms" to platforms.sorted().joinToString(),
                                "Production styles" to styles.sorted().joinToString().ifBlank { "Add later" },
                                "Primary goal" to primaryGoal,
                                "Other goals" to (selectedGoals - primaryGoal).sorted().joinToString().ifBlank { "None" },
                                "Weekly target" to "$weeklyTarget / week")
                            rows.forEachIndexed { i, (label, value) ->
                                SetupReviewLine(label, value)
                                if (i < rows.lastIndex) HorizontalDivider(color = BacklotBorder)
                            }
                        }
                    }
                    if (saveFailed) Text("Could not save creator setup. Please try again.",
                        color = BacklotError, fontSize = 13.sp, lineHeight = 19.sp,
                        modifier = Modifier.testTag("p6-setup-save-error").semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    val footer: @Composable () -> Unit = {
        val summary = when (page) {
            0 -> primaryMode.ifBlank { "Choose your primary mode." } +
                if (secondaryModes.isEmpty()) "" else " · ${secondaryModes.size} secondary"
            1 -> if (platforms.size == 1) "1 platform selected" else "${platforms.size} platforms selected"
            2 -> "${styles.size} / 6 production styles"
            3 -> if (primaryGoal.isBlank()) "Choose at least one goal." else "Primary focus · $primaryGoal"
            else -> "${permissionReady.count { it }} / 4 permissions ready · optional"
        }
        Surface(color = BacklotSurface) {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(color = BacklotBorder)
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary, color = setupSupporting(), fontSize = 12.sp, lineHeight = 17.sp)
                    val primary: @Composable (Modifier) -> Unit = { m ->
                        Button(onClick = onPrimary, enabled = enabled && interactive,
                            modifier = m.heightIn(min = 52.dp).testTag("v197-onboarding-primary"),
                            colors = ButtonDefaults.buttonColors(containerColor = BacklotAccent,
                                contentColor = if (VisualExperiencePrefs.isLight) Color.White else P6OpeningPalette.background,
                                disabledContainerColor = BacklotSurfaceRaised, disabledContentColor = BacklotSecondaryText),
                            shape = RoundedCornerShape(13.dp)) {
                            Text(when {
                                page == 4 && onClose != null -> "Save preferences"
                                page == 4 -> "Enter Creator OS"
                                page == 2 && styles.isEmpty() -> "Skip for now"
                                else -> "Continue"
                            }, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Outlined.ArrowForward, null, modifier = Modifier.size(18.dp))
                        }
                    }
                    val back: @Composable (Modifier) -> Unit = { m ->
                        OutlinedButton(onClick = onBack, enabled = interactive,
                            modifier = m.heightIn(min = 48.dp).testTag("v197-onboarding-back"),
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, BacklotBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BacklotPrimaryText)) {
                            Icon(Icons.Outlined.ArrowBack, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(text = androidx.compose.ui.text.AnnotatedString("Back"),
                                fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (page > 0 && (oneColumn || maxWidth < 304.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                primary(Modifier.fillMaxWidth())
                                back(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (page > 0) back(Modifier.widthIn(min = 120.dp))
                                primary(Modifier.weight(1f))
                            }
                        }
                    }
                    if (onClose != null) TextButton(onClick = onClose, enabled = interactive,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("p10q-close-creator-setup-review")) {
                        Text("Close without saving", color = BacklotPrimaryText, fontSize = 13.sp)
                    }
                    if (saveFailed) Text("Could not save creator setup. Please try again.", color = BacklotError,
                        fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
    }
    Surface(Modifier.fillMaxSize().testTag("p6-director-cut-setup"), color = BacklotBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            val compact = maxHeight < 470.dp || LocalDensity.current.fontScale >= 1.5f
            // Extreme font/height mode keeps every question and action reachable rather
            // than pinning a header/footer that can consume the whole viewport.
            if (compact) {
                val scroll = rememberScrollState()
                LaunchedEffect(page) { scroll.scrollTo(0) }
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    header()
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) { body(page) }
                    footer()
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    header()
                    transition.AnimatedContent(
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("p6-setup-working-content"),
                        transitionSpec = {
                            if (reduced) (EnterTransition.None togetherWith ExitTransition.None)
                                .using(SizeTransform(clip = false) { _, _ -> tween(0) })
                            else {
                                val direction = P6OpeningMotion.direction(initialState, targetState)
                                val enter = fadeIn(tween(P6OpeningMotion.PAGE_IN_MS,
                                    delayMillis = P6OpeningMotion.PAGE_OUT_MS, easing = P6OpeningMotion.ease)) +
                                    slideInHorizontally(tween(P6OpeningMotion.PAGE_IN_MS,
                                        delayMillis = P6OpeningMotion.PAGE_OUT_MS, easing = P6OpeningMotion.ease)) {
                                        with(density) { (24 * direction).dp.roundToPx() }
                                    }
                                val exit = fadeOut(tween(P6OpeningMotion.PAGE_OUT_MS)) +
                                    slideOutHorizontally(tween(P6OpeningMotion.PAGE_OUT_MS)) {
                                        with(density) { (-22 * direction).dp.roundToPx() }
                                    }
                                (enter togetherWith exit).using(SizeTransform(clip = true) { _, _ ->
                                    tween(P6OpeningMotion.PAGE_MS)
                                })
                            }
                        },
                    ) { shown ->
                        val scroll = rememberScrollState()
                        Column(Modifier.fillMaxSize().verticalScroll(scroll)
                            .padding(horizontal = 20.dp, vertical = 4.dp)) { body(shown) }
                    }
                    footer()
                }
            }
        }
    }
}
