package com.framebynavin.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.CreatorGuidedTourStep
import com.framebynavin.app.data.CreatorWorkflowEngine
import com.framebynavin.app.ui.theme.*

private data class StudioTourCopy(val label: String, val title: String, val body: String, val secondary: String? = null, val pose: FrameGuidePose = FrameGuidePose.PRESENT)

/** Non-modal one-time offer, inside Home. Nothing auto-starts. */
@Composable
internal fun P6StudioTourInvitation(onStart: () -> Unit, onLater: () -> Unit) {
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.padding(bottom = 88.dp).widthIn(max = 470.dp).fillMaxWidth()
                .testTag("p6-studio-tour-invitation"),
            shape = RoundedCornerShape(18.dp),
            color = CinemaSurfaceRaised,
            border = BorderStroke(1.dp, MutedGold.copy(alpha = .55f)),
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("YOUR STUDIO · FIRST LOOK", color = MutedGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onLater) { Text("Dismiss", color = MutedText, fontSize = 12.sp) }
                }
                Text("Make yourself at home.", color = ProjectorIvory, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Text("Discover how Backlot helps you take an idea from your imagination to your audience.", color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(9.dp))
                Text("About one minute · 6 steps · Exit anytime", color = MutedGold, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text("Explore your studio") }
                TextButton(onClick = onLater, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("p6-tour-maybe-later")) { Text("Maybe later", color = MutedText) }
            }
        }
    }
}

/** Real measured spotlight; compact coach goes to the side with more room.
 * Existing six IDs, selected companion and optional session-only narration. */
@Composable
internal fun V20GuidedFirstRunCoach(
    step: CreatorGuidedTourStep,
    hasProjects: Boolean,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    onSkip: () -> Unit,
    targetBounds: Rect? = null,
    onPrevious: () -> Unit = {},
) {
    var voiceEnabled by remember { mutableStateOf(false) }
    val reduced = p5ReducedMotion()
    val copy = studioTourCopy(step, hasProjects)
    V402TourNarration(enabled = voiceEnabled, spokenCopy = copy.body)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val heightPx = with(density) { maxHeight.toPx() }
        val abovePx = targetBounds?.top?.coerceIn(0f, heightPx) ?: heightPx
        val belowPx = targetBounds?.let { (heightPx - it.bottom).coerceAtLeast(0f) } ?: 0f
        val atTop = abovePx >= belowPx
        val available = with(density) { maxOf(abovePx, belowPx).toDp() }
        // Very short viewports keep an accessible scrollable panel rather than
        // clipping exit or navigation. If no target is measured, no hole exists.
        val panelLimit = (available - 44.dp).coerceAtLeast(180.dp).coerceAtMost(maxHeight - 36.dp)
        AnimatedContent(
            targetState = step,
            modifier = Modifier.align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if (atTop) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                .padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 470.dp)
                .fillMaxWidth().heightIn(max = panelLimit),
            transitionSpec = {
                if (reduced) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(240)) togetherWith fadeOut(tween(160))
            },
            label = "studioTourCoach",
        ) { current ->
            val currentCopy = studioTourCopy(current, hasProjects)
            val index = V207GuidedTourPolicy.indexOf(current)
            val total = V207GuidedTourPolicy.lessons.size
            Surface(
                shape = RoundedCornerShape(18.dp), color = CinemaSurfaceRaised,
                border = BorderStroke(1.dp, MutedGold.copy(alpha = .55f)), shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth().testTag("p6-studio-tour-coach"),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${currentCopy.label} · ${index + 1}/$total", color = MutedGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text("EXIT GUIDE", color = MutedText, fontSize = 11.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(total) { i ->
                            Box(Modifier.weight(1f).height(3.dp).background(
                                when { i < index -> MutedGold; i == index -> RecRed; else -> CinemaLine },
                                RoundedCornerShape(100.dp)))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(currentCopy.title, color = ProjectorIvory, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                            Spacer(Modifier.height(5.dp))
                            Text(currentCopy.body, color = MutedText, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Spacer(Modifier.width(6.dp))
                        FrameGuideCompanion(pose = currentCopy.pose, modifier = Modifier.size(width = 55.dp, height = 66.dp), pointRight = false)
                    }
                    TextButton(onClick = { voiceEnabled = !voiceEnabled }, contentPadding = PaddingValues(horizontal = 2.dp)) {
                        Text(if (voiceEnabled) "VOICE GUIDE ON" else "VOICE GUIDE OFF", color = MutedGold, fontSize = 11.sp)
                    }
                    currentCopy.secondary?.let { label ->
                        OutlinedButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) { Text(label, fontSize = 12.sp) }
                        Spacer(Modifier.height(7.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPrevious, enabled = index > 0, modifier = Modifier.weight(.8f).heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) { Text("BACK", fontSize = 12.sp) }
                        Button(onClick = onPrimary, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = RecRed)) { Text(if (index == total - 1) "FINISH TOUR" else "NEXT", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

/** In-memory examples only. No project, idea, reminders or permissions are written. */
@Composable
internal fun P6StudioTourExample(step: CreatorGuidedTourStep, onClose: () -> Unit) {
    var idea by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (step == CreatorGuidedTourStep.IDEAS) "Catch the spark." else "Content workspace") },
        text = {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step == CreatorGuidedTourStep.IDEAS) {
                    Text("Try typing a thought. This example never saves a record.")
                    OutlinedTextField(value = idea, onValueChange = { idea = it.take(500) }, modifier = Modifier.fillMaxWidth(), label = { Text("Sample idea") }, minLines = 3)
                } else {
                    Text("YouTube Long-form example. Other formats have their own workflow.")
                    CreatorWorkflowEngine.templateFor("YouTube", "Long-form").stages.forEachIndexed { index, stage ->
                        Text("${index + 1}. ${stage.label}", fontWeight = FontWeight.SemiBold)
                    }
                    Text("Your actual content workspace organizes the brief, research, script, production and publishing work.")
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Return to tour") } },
    )
}

private fun studioTourCopy(step: CreatorGuidedTourStep, hasProjects: Boolean): StudioTourCopy = when (step) {
    CreatorGuidedTourStep.TODAY -> StudioTourCopy("HOME", "Your creative headquarters", "Home brings today’s priorities, next project actions and weekly goals together.")
    CreatorGuidedTourStep.IDEAS -> StudioTourCopy("IDEAS VAULT", "Capture the spark", "Save ideas as they come. Organize them and turn the best ones into projects when ready.", "TRY CAPTURE", FrameGuidePose.POINT)
    CreatorGuidedTourStep.PROJECT -> StudioTourCopy("CONTENT WORKSPACES", "From idea to audience", if (hasProjects) "Your projects follow a workflow tailored to your content. Research, script, produce and publish without losing your next step." else "Start with an idea, then use a workflow tailored to your content. Explore an example without creating a project.", "SEE THE WORKFLOW")
    CreatorGuidedTourStep.WORKSPACE -> StudioTourCopy("REMINDER HUB", "Stay on track. Take care.", "Keep creator deadlines and personal reminders in one hub. Personal and Creator are always available.", "OPEN REMINDER HUB", FrameGuidePose.POINT)
    CreatorGuidedTourStep.INSIGHTS -> StudioTourCopy("INSIGHTS", "Learn from your work", "Review creative progress and connect YouTube if you want channel insights. Connection is optional.", pose = FrameGuidePose.THINK)
    CreatorGuidedTourStep.CONTROL -> StudioTourCopy("QUICK ACTIONS", "Everything within reach", "Start a project, capture a thought, open Daily Brief or plan your Content Calendar from one place.", "OPEN QUICK ACTIONS", FrameGuidePose.POINT)
}
