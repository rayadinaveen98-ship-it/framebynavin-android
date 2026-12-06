@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.framebynavin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.data.CreatorModeRegistry
import com.framebynavin.app.data.CreatorProfile
import com.framebynavin.app.data.CreatorPlatformRegistry
import com.framebynavin.app.data.ProductionStyleRegistry
import com.framebynavin.app.ui.theme.*

// Keep in-progress choices in the Activity's saved UI state, not in the
// persisted Creator profile until the existing explicit completion succeeds.
private val creatorSetupSelectionSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

private val creatorGoals = listOf(
    "Publish consistently",
    "Grow an audience",
    "Improve content quality",
    "Build a creator business",
    "Launch a project",
    "Stay organized",
)

@Composable
internal fun V18CreatorOnboarding(
    profile: CreatorProfile,
    notificationsReady: Boolean,
    preciseTimingReady: Boolean,
    fullScreenReady: Boolean,
    batteryReady: Boolean,
    onNotifications: () -> Unit,
    onPreciseTiming: () -> Unit,
    onFullScreen: () -> Unit,
    onBattery: () -> Unit,
    onFinish: (CreatorProfile) -> Boolean,
    onClose: (() -> Unit)? = null, // Only non-destructive returning-user setup review
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    // A deliberate returning-user review can be cancelled without saving or
    // clearing onboarding/account flags. New-user setup cannot be dismissed.
    BackHandler(enabled = page > 0 || onClose != null) {
        if (page > 0) page-- else onClose?.invoke()
    }
    var isSaving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var primaryMode by rememberSaveable(profile.resolvedPrimaryCreatorMode) {
        mutableStateOf(profile.resolvedPrimaryCreatorMode)
    }
    var secondaryModes by rememberSaveable(profile.secondaryCreatorModes, stateSaver = creatorSetupSelectionSaver) {
        mutableStateOf(profile.secondaryCreatorModes)
    }
    var platforms by rememberSaveable(profile.platforms, stateSaver = creatorSetupSelectionSaver) { mutableStateOf(profile.platforms) }
    var styles by rememberSaveable(profile.productionStyles, stateSaver = creatorSetupSelectionSaver) { mutableStateOf(profile.productionStyles) }
    var selectedGoals by rememberSaveable(profile.primaryGoal, profile.secondaryGoals, stateSaver = creatorSetupSelectionSaver) {
        mutableStateOf(profile.activeGoals.toSet())
    }
    var primaryGoal by rememberSaveable(profile.primaryGoal) { mutableStateOf(profile.primaryGoal) }
    var weeklyTarget by rememberSaveable(profile.weeklyPublishingTarget) {
        mutableIntStateOf(profile.weeklyPublishingTarget.coerceIn(1, 14))
    }

    LaunchedEffect(primaryMode) {
        secondaryModes = secondaryModes - primaryMode
    }
    LaunchedEffect(selectedGoals) {
        if (primaryGoal !in selectedGoals) primaryGoal = selectedGoals.firstOrNull().orEmpty()
    }

    val canContinue = V149CreatorOnboardingPolicy.canContinue(
        page = page,
        primaryMode = primaryMode,
        platforms = platforms,
        selectedGoals = selectedGoals,
        primaryGoal = primaryGoal,
    )

    val selectedModeDefinition = CreatorModeRegistry.definition(primaryMode)
    val orderedProductionStyles = remember(primaryMode) {
        ProductionStyleRegistry.orderedForMode(primaryMode)
    }

    P6CreatorSetupSurface(
        page = page,
        primaryMode = primaryMode,
        secondaryModes = secondaryModes,
        platforms = platforms,
        styles = styles,
        selectedGoals = selectedGoals,
        primaryGoal = primaryGoal,
        weeklyTarget = weeklyTarget,
        creatorGoals = creatorGoals,
        selectedModeDefinition = selectedModeDefinition,
        orderedProductionStyles = orderedProductionStyles,
        permissionReady = listOf(notificationsReady, preciseTimingReady, fullScreenReady, batteryReady),
        permissionActions = listOf(onNotifications, onPreciseTiming, onFullScreen, onBattery),
        enabled = canContinue && !isSaving,
        saveFailed = saveFailed,
        onClose = onClose,
        onPrimaryMode = { item ->
            primaryMode = item
            secondaryModes = secondaryModes - item
        },
        onSecondaryMode = { item ->
            secondaryModes = when {
                item in secondaryModes -> secondaryModes - item
                secondaryModes.size < CreatorProfile.MAX_SECONDARY_MODES && item != primaryMode -> secondaryModes + item
                else -> secondaryModes
            }
        },
        onPlatform = { item -> platforms = if (item in platforms) platforms - item else platforms + item },
        onStyle = { item ->
            styles = when {
                item in styles -> styles - item
                styles.size < CreatorProfile.MAX_PRODUCTION_STYLES -> styles + item
                else -> styles
            }
        },
        onGoal = { item ->
            val selected = item in selectedGoals
            selectedGoals = when {
                selected && selectedGoals.size > 1 -> selectedGoals - item
                selected -> selectedGoals
                selectedGoals.size < CreatorProfile.MAX_ACTIVE_GOALS -> selectedGoals + item
                else -> selectedGoals
            }
            if (primaryGoal.isBlank() && item in selectedGoals) primaryGoal = item
        },
        onFocus = { primaryGoal = it },
        onTarget = { weeklyTarget = it },
        onBack = { if (page > 0) page-- },
        onPrimary = {
                    if (page < 4) {
                        page++
                    } else if (!isSaving) {
                        isSaving = true
                        saveFailed = false
                        val completed = runCatching {
                            onFinish(
                                profile.copy(
                                    category = primaryMode,
                                    primaryCreatorMode = primaryMode,
                                    secondaryCreatorModes = secondaryModes,
                                    platforms = platforms,
                                    productionStyles = styles,
                                    primaryGoal = primaryGoal,
                                    secondaryGoals = selectedGoals - primaryGoal,
                                    weeklyPublishingTarget = weeklyTarget,
                                    setupSchemaVersion = CreatorProfile.CURRENT_SCHEMA_VERSION,
                                ).normalized(),
                            )
                        }.getOrDefault(false)
                        if (!completed) {
                            isSaving = false
                            saveFailed = true
                        }
                    }
                },
    )
}
