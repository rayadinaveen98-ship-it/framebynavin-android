#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/d33/runtime
trap 'adb logcat -d > output/d33/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
ada="$(adb shell settings get global airplane_mode_on | tr -d '\r')"
test "$ada" = 1
(cd output/d33/apks && sha256sum -c SHA256SUMS)
adb install -r output/d33/apks/app.apk
adb install -r output/d33/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
adb shell pm list instrumentation | tee output/d33/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/d33/runtime/instrumentation.txt
failed=0
run_one() {
  local name="$1" cls="$2" log="output/d33/runtime/$1.txt"
  if adb shell pm clear "$pkg" | grep -Fq Success &&
    timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e class "$cls" "$runner" | tee "$log" &&
    grep -Eq '^OK \(1 test\)' "$log" &&
    ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then
    echo "PASS: $name" | tee -a output/d33/runtime/result.txt
  else
    failed=1
    echo "FAIL: $name" | tee -a output/d33/runtime/result.txt
  fi
  adb exec-out screencap -p > "output/d33/runtime/$name-post-test.png" || true
}

cold_launch() {
  local action="$1" name="$2" expected="$3"
  local xml="output/d33/runtime/route-$name.xml"
  adb shell am force-stop "$pkg"
  timeout 50s adb shell am start -W -a "$action" -n "$pkg/com.framebynavin.app.MainActivity" \
      | tee "output/d33/runtime/route-$name-launch.txt"
  grep -Fq 'Status: ok' "output/d33/runtime/route-$name-launch.txt" || return 1
  for attempt in {1..15}; do
    if timeout 12s adb shell uiautomator dump /sdcard/backlot-d33-qa.xml >> "output/d33/runtime/route-$name-uiautomator.txt" 2>&1 &&
       adb exec-out cat /sdcard/backlot-d33-qa.xml > "$xml" &&
       grep -Fiq "$expected" "$xml"; then
      if grep -Eiq 'What do you create( most)?|Continue without an account|Choose your companion' "$xml"; then
        echo "Unexpected onboarding on $name" >&2; return 1
      fi
      adb exec-out screencap -p > "output/d33/runtime/route-$name.png"
      echo "PASS: $name" | tee -a output/d33/runtime/result.txt
      return 0
    fi
    if [[ -s "$xml" ]] && grep -Fq 'Quickstep isn' "$xml"; then
      # Read coordinates only for the observed Android-system Quickstep dialog.
      point="$(python3 - "$xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if node.get("package") == "android" and node.get("resource-id") == "android:id/aerr_close":
        x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get("bounds","")))
        print((x1+x2)//2,(y1+y2)//2)
        break
PY
)"
      if [[ -n "$point" ]]; then
        read -r x y <<< "$point"
        adb shell input tap "$x" "$y"
        adb shell am start -W -a "$action" -n "$pkg/com.framebynavin.app.MainActivity" \
            >> "output/d33/runtime/route-$name-launch.txt"
      fi
    fi
    sleep 1
  done
  adb exec-out screencap -p > "output/d33/runtime/route-$name-failure.png" || true
  echo "Missing $expected on route $name" >&2
  return 1
}


warm_launch() {
  local action="$1" name="$2" before after xml log
  xml="output/d33/runtime/route-$name.xml"
  log="output/d33/runtime/route-$name-launch.txt"
  before="$(adb shell pidof "$pkg" | tr -d '\r')"
  [[ "$before" =~ ^[0-9]+$ ]] || return 1
  timeout 50s adb shell am start -W -f 0x20000000 -a "$action" \
    -n "$pkg/com.framebynavin.app.MainActivity" 2>&1 | tee "$log" || return 1
  grep -Eiq 'intent has been delivered to (currently running|the currently running) top[- ]most instance' "$log" || return 1
  for attempt in {1..15}; do
    after="$(adb shell pidof "$pkg" | tr -d '\r')"
    [[ "$after" == "$before" ]] || return 1
    if timeout 12s adb shell uiautomator dump /sdcard/backlot-d30-d32-warm.xml >/dev/null 2>&1 &&
       adb exec-out cat /sdcard/backlot-d30-d32-warm.xml > "$xml" &&
       grep -Fiq 'My day' "$xml"; then
      if grep -Eiq 'What do you create( most)?|Continue without an account|Choose your companion' "$xml"; then
        echo "Unexpected onboarding on $name" >&2; return 1
      fi
      adb exec-out screencap -p > "output/d33/runtime/route-$name.png"
      echo "PASS: $name (same app process $before, reused top Activity)" | tee -a output/d33/runtime/result.txt
      return 0
    fi
    sleep 1
  done
  adb exec-out screencap -p > "output/d33/runtime/route-$name-failure.png" || true
  return 1
}

idea_reader_journey() {
  run_one localIdeaCaptureConvertsAndReopensExactWorkingStudio 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#localIdeaCaptureConvertsAndReopensExactWorkingStudio'
  # Pull while the disposable profile still holds the live window captures.
  if grep -Fq 'PASS: localIdeaCaptureConvertsAndReopensExactWorkingStudio' output/d33/runtime/result.txt; then
    for name in idea-reader-create idea-reader-reopen; do
      adb pull "/sdcard/Android/data/$pkg/files/studio-audit/$name.png" "output/d33/runtime/$name.png" || failed=1
      test -s "output/d33/runtime/$name.png" || failed=1
    done
  else
    adb pull "/sdcard/Android/data/$pkg/files/studio-audit/idea-reader-failure.png" output/d33/runtime/idea-reader-failure.png || true
  fi
}

case "${1:-}" in
  staged)
    run_one explicitIntentSurvivesInterruptedConversionAndRetry 'com.framebynavin.app.data.V185IdeaProjectConversionTest#explicitIntentSurvivesInterruptedConversionAndRetry'
    run_one omittedIntentPreservesLegacyWorkflow 'com.framebynavin.app.data.V185IdeaProjectConversionTest#omittedIntentPreservesLegacyWorkflow'
    run_one mismatchedExplicitIdentityCannotCreateProject 'com.framebynavin.app.data.V185IdeaProjectConversionTest#mismatchedExplicitIdentityCannotCreateProject'
    run_one matchingBaseRemainsRecoverableWithoutHolding 'com.framebynavin.app.data.D32ScriptJournalTest#matchingBaseRemainsRecoverableWithoutHolding'
    run_one oldSameGenerationBaseIsHeldBeforeNewEditorOpens 'com.framebynavin.app.data.D32ScriptJournalTest#oldSameGenerationBaseIsHeldBeforeNewEditorOpens'
    run_one staleWriterCannotReplaceNewerBaseAndStaleCleanupCannotEraseIt 'com.framebynavin.app.data.D32ScriptJournalTest#staleWriterCannotReplaceNewerBaseAndStaleCleanupCannotEraseIt'
    run_one directNewBaseWritePreservesPreviousRawJournal 'com.framebynavin.app.data.D32ScriptJournalTest#directNewBaseWritePreservesPreviousRawJournal'
    ;;
  entry)
    run_one localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding'
    run_one signedSetupAndSixChapterTourReplayWorkOffline 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#signedSetupAndSixChapterTourReplayWorkOffline'
    run_one widgetAndReminderIntentsReachExistingLabActivity 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#widgetAndReminderIntentsReachExistingLabActivity'
    run_one coldStartMutableTaskListLoadsHomeWithoutSwitchingTabs 'com.framebynavin.app.ui.V222ColdStartProjectsUiTest#coldStartMutableTaskListLoadsHomeWithoutSwitchingTabs'
    run_one swipeChangesContinuationTargetWithoutPageCounter 'com.framebynavin.app.ui.P6HomeContinuityUiTest#swipeChangesContinuationTargetWithoutPageCounter'
    run_one freshHomeOffersCaptureWithoutCreatingProject 'com.framebynavin.app.ui.P6HomeContinuityUiTest#freshHomeOffersCaptureWithoutCreatingProject'
    run_one creatorReminder 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#creatorRespondedCannotReplayPreviouslyQueuedAudibleRetry'
    run_one personalReminder 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#personalSnoozeRotatesTokenAndCancelsOldAutomaticRetry'
    ;;
  entry-confirmed)
    run_one localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding'
    run_one signedSetupAndSixChapterTourReplayWorkOffline 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#signedSetupAndSixChapterTourReplayWorkOffline'
    run_one coldStartMutableTaskListLoadsHomeWithoutSwitchingTabs 'com.framebynavin.app.ui.V222ColdStartProjectsUiTest#coldStartMutableTaskListLoadsHomeWithoutSwitchingTabs'
    run_one swipeChangesContinuationTargetWithoutPageCounter 'com.framebynavin.app.ui.P6HomeContinuityUiTest#swipeChangesContinuationTargetWithoutPageCounter'
    run_one freshHomeOffersCaptureWithoutCreatingProject 'com.framebynavin.app.ui.P6HomeContinuityUiTest#freshHomeOffersCaptureWithoutCreatingProject'
    run_one creatorReminder 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#creatorRespondedCannotReplayPreviouslyQueuedAudibleRetry'
    run_one personalReminder 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#personalSnoozeRotatesTokenAndCancelsOldAutomaticRetry'
    ;;
  capture)
    run_one interruptionAtEveryWriteRecoversOneProjectLinkAndRewardWithOriginalAudio 'com.framebynavin.app.data.V185IdeaProjectConversionTest#interruptionAtEveryWriteRecoversOneProjectLinkAndRewardWithOriginalAudio'
    run_one concurrentRetriesShareOneProjectAndPersistExplicitReminderChoice 'com.framebynavin.app.data.V185IdeaProjectConversionTest#concurrentRetriesShareOneProjectAndPersistExplicitReminderChoice'
    run_one restoreGenerationRejectsPendingConversionAndOldRequest 'com.framebynavin.app.data.V185IdeaProjectConversionTest#restoreGenerationRejectsPendingConversionAndOldRequest'
    run_one removedArchivedOrMissingLinkedProjectNeverCreatesAReplacement 'com.framebynavin.app.data.V185IdeaProjectConversionTest#removedArchivedOrMissingLinkedProjectNeverCreatesAReplacement'
    run_one textAndFinalizedTakeSurviveStoreRecreationAndCleanup 'com.framebynavin.app.data.V184QuickCaptureDraftTest#textAndFinalizedTakeSurviveStoreRecreationAndCleanup'
    run_one fullEditorMetadataSurvivesSharedDraftRecreation 'com.framebynavin.app.data.V184QuickCaptureDraftTest#fullEditorMetadataSurvivesSharedDraftRecreation'
    run_one savedIdeaEditKeepsExactRevisionAndDoesNotReplaceNewerDraft 'com.framebynavin.app.data.V184QuickCaptureDraftTest#savedIdeaEditKeepsExactRevisionAndDoesNotReplaceNewerDraft'
    run_one staleDraftIsNotRecoveredOrRewrittenAfterGenerationChange 'com.framebynavin.app.data.V184QuickCaptureDraftTest#staleDraftIsNotRecoveredOrRewrittenAfterGenerationChange'
    run_one discardNeverDeletesAnAlreadySavedTakeOrExternalFile 'com.framebynavin.app.data.V184QuickCaptureDraftTest#discardNeverDeletesAnAlreadySavedTakeOrExternalFile'
    ;;
  d33-native-final)
    run_one materialsSearchAndSelectedSectionSurviveRecreationWithoutWrites 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#materialsSearchAndSelectedSectionSurviveRecreationWithoutWrites'
    run_one taskDiscardAndNoOpSavePreserveCanonicalWorkspace 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#taskDiscardAndNoOpSavePreserveCanonicalWorkspace'
    run_one stageConflictRetainsBothDraftsAndEarlierStageReviewIsNonDestructive 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#stageConflictRetainsBothDraftsAndEarlierStageReviewIsNonDestructive'
    ;;
  d33-native-recreation)
    run_one dirtyTaskEditorRecoversAfterRecreationAndSavesExactlyOnce 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#dirtyTaskEditorRecoversAfterRecreationAndSavesExactlyOnce'
    run_one dirtyPreparationStageRecoversExactOwnerAfterRecreation 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#dirtyPreparationStageRecoversExactOwnerAfterRecreation'
    run_one materialsSearchAndSelectedSectionSurviveRecreationWithoutWrites 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#materialsSearchAndSelectedSectionSurviveRecreationWithoutWrites'
    ;;
  d33-native-preparation)
    run_one preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow'
    run_one actualPreparationTaskSaveReturnsAndChangesOnlyChecklist 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#actualPreparationTaskSaveReturnsAndChangesOnlyChecklist'
    run_one closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation'
    ;;
  research-asset-recovery)
    run_one validSourceGetsOpenActionButLocalPathDoesNot 'com.framebynavin.app.ui.V196ResearchAssetUiTest#validSourceGetsOpenActionButLocalPathDoesNot'
    run_one unsafeSourceHiddenButPersistedDocumentCanOpen 'com.framebynavin.app.ui.V196ResearchAssetUiTest#unsafeSourceHiddenButPersistedDocumentCanOpen'
    ;;
  handoffs)
    run_one validSourceGetsOpenActionButLocalPathDoesNot 'com.framebynavin.app.ui.V196ResearchAssetUiTest#validSourceGetsOpenActionButLocalPathDoesNot'
    run_one unsafeSourceHiddenButPersistedDocumentCanOpen 'com.framebynavin.app.ui.V196ResearchAssetUiTest#unsafeSourceHiddenButPersistedDocumentCanOpen'
    run_one planFooterActionsAreFullyVisibleNotJustClickable 'com.framebynavin.app.ui.V197AdaptiveWorkspaceUiTest#planFooterActionsAreFullyVisibleNotJustClickable'
    run_one selectedTabIsReachableBeyondInitialHorizontalViewport 'com.framebynavin.app.ui.V197AdaptiveWorkspaceUiTest#selectedTabIsReachableBeyondInitialHorizontalViewport'
    run_one planOffersSaveAndScriptWithoutSkippingCanonicalSave 'com.framebynavin.app.ui.V196PlanScriptHandoffUiTest#planOffersSaveAndScriptWithoutSkippingCanonicalSave'
    run_one scriptShowsSavedPlanBriefOnDemand 'com.framebynavin.app.ui.V196PlanScriptHandoffUiTest#scriptShowsSavedPlanBriefOnDemand'
    run_one scriptSaveAndPublishCallsExistingSaveContractWithCurrentDraft 'com.framebynavin.app.ui.V196ScriptPublishHandoffUiTest#scriptSaveAndPublishCallsExistingSaveContractWithCurrentDraft'
    run_one publishRequiresExplicitTargetTitleConfirmationAndKeepsDraftSaveSeparate 'com.framebynavin.app.ui.V196ScriptPublishHandoffUiTest#publishRequiresExplicitTargetTitleConfirmationAndKeepsDraftSaveSeparate'
    run_one releasedOutputNeverOffersScriptTitleReplacement 'com.framebynavin.app.ui.V196ScriptPublishHandoffUiTest#releasedOutputNeverOffersScriptTitleReplacement'
    run_one scriptFooterActionsAreFullyInsideViewport 'com.framebynavin.app.ui.V197AdaptiveWorkspaceUiTest#scriptFooterActionsAreFullyInsideViewport'
    ;;
  safety)
    run_one twoProjectsCanRoundTripWithoutStageScriptOrPublicationCrossContamination 'com.framebynavin.app.data.CW6IntegratedWorkspaceLifecycleAndroidTest#twoProjectsCanRoundTripWithoutStageScriptOrPublicationCrossContamination'
    run_one trueBackupRestoreRetainsBothProjectsAndRejectsPreRestoreEpoch 'com.framebynavin.app.data.CW6IntegratedWorkspaceLifecycleAndroidTest#trueBackupRestoreRetainsBothProjectsAndRejectsPreRestoreEpoch'
    run_one confirmedEarlierNotesReachUnsavedScriptWithoutReplacingBeats 'com.framebynavin.app.ui.V211HeldDraftReviewUiTest#confirmedEarlierNotesReachUnsavedScriptWithoutReplacingBeats'
    run_one staleScriptRecoveryEventDoesNotReplaceCurrentNotes 'com.framebynavin.app.ui.V211HeldDraftReviewUiTest#staleScriptRecoveryEventDoesNotReplaceCurrentNotes'
    run_one historicalPublishDescriptionSelectionUsesStableOutputIdNotListPosition 'com.framebynavin.app.ui.V211HeldDraftReviewUiTest#historicalPublishDescriptionSelectionUsesStableOutputIdNotListPosition'
    run_one completeDraftTextExportPreservesAllLongUnicodeFieldsWithoutRestoringState 'com.framebynavin.app.ui.V211HeldDraftReviewUiTest#completeDraftTextExportPreservesAllLongUnicodeFieldsWithoutRestoringState'
    ;;
  external-shell)
    # The real setup/replay test leaves a completed isolated Lab profile; subsequent
    # cold launches do not clear its data, and none run on a physical device.
    run_one full-opening-replay com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#signedSetupAndSixChapterTourReplayWorkOffline
    test "$failed" = 0
    personal="$(git grep -h -E 'const val ACTION_OPEN_PERSONAL[[:space:]]*=' -- app/src/main \
      | sed -nE 's/.*=[[:space:]]*"([^"]+)".*/\1/p')"
    [[ "$personal" =~ ^com\.framebynavin\.app\.[A-Za-z0-9_.]+$ ]]
    # Quickstep's device-level ANR obscured the target app in the previous run.
    # Suppress system error dialogs for the emulator only and retain logcat/ANRs.
    adb shell settings put global window_animation_scale 0.0
    adb shell settings put global transition_animation_scale 0.0
    adb shell settings put global animator_duration_scale 0.0
    adb shell settings put global hide_error_dialogs 1
    adb shell settings put secure anr_show_background 0
    adb shell am force-stop com.android.launcher3
    cold_launch android.intent.action.MAIN returning-cold-process 'REMINDER HUB' || failed=1
    cold_launch com.framebynavin.app.widget.OPEN_REMINDERS widget-action-cold 'My day' || failed=1
    cold_launch "$personal" reminder-action-cold 'My day' || failed=1
    cold_launch android.intent.action.MAIN home-before-warm-widget 'REMINDER HUB' || failed=1
    warm_launch com.framebynavin.app.widget.OPEN_REMINDERS widget-action-warm || failed=1
    cold_launch android.intent.action.MAIN home-before-warm-reminder 'REMINDER HUB' || failed=1
    warm_launch "$personal" reminder-action-warm || failed=1
    ;;
  native-creators)
    run_one eightActualCreatorVariantsOpenBriefResearchAndSharedScript 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#eightActualCreatorVariantsOpenBriefResearchAndSharedScript'
    run_one realClosedWorkspaceShowsSavedBriefResearchAndScriptWithoutEditing 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#realClosedWorkspaceShowsSavedBriefResearchAndScriptWithoutEditing'
    ;;
  same-base-conflict)
    run_one independentSameBaseScriptEditorsCannotOverwriteOrEraseEachOther 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#independentSameBaseScriptEditorsCannotOverwriteOrEraseEachOther'
    run_one lateSameBaseWriterCannotResurrectAJournalAfterItWasSavedAndCleared 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#lateSameBaseWriterCannotResurrectAJournalAfterItWasSavedAndCleared'
    ;;
  native-recovery)
    run_one scriptEditsRecoverAfterRealActivityRecreationThenSaveExactlyOnce 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#scriptEditsRecoverAfterRealActivityRecreationThenSaveExactlyOnce'
    run_one staleNativeScriptSaveKeepsSubmittedDraftAndDoesNotOverwriteNewerProject 'com.framebynavin.app.ui.D30D32RealCreatorJourneyTest#staleNativeScriptSaveKeepsSubmittedDraftAndDoesNotOverwriteNewerProject'
    ;;
  d33-plan)
    run_one matchingClaimRecoversAndUpdatesExactBase 'com.framebynavin.app.data.D33PlanJournalTest#matchingClaimRecoversAndUpdatesExactBase'
    run_one competingClaimRetainsBothDraftsAndRejectsStaleClear 'com.framebynavin.app.data.D33PlanJournalTest#competingClaimRetainsBothDraftsAndRejectsStaleClear'
    run_one markerPreventsResurrectionAfterWriteAndClear 'com.framebynavin.app.data.D33PlanJournalTest#markerPreventsResurrectionAfterWriteAndClear'
    run_one earlierBaseIsHeldAndNewerBaseCannotBeClaimedByStaleEditor 'com.framebynavin.app.data.D33PlanJournalTest#earlierBaseIsHeldAndNewerBaseCannotBeClaimedByStaleEditor'
    run_one legacyWriterAdvancesClaimMarker 'com.framebynavin.app.data.D33PlanJournalTest#legacyWriterAdvancesClaimMarker'
    run_one malformedEarlierRecordIsRetainedByteForByte 'com.framebynavin.app.data.D33PlanJournalTest#malformedEarlierRecordIsRetainedByteForByte'
    run_one explicitHoldRetainsExactSubmittedBytesAndReleasesActiveDraft 'com.framebynavin.app.data.D33PlanJournalTest#explicitHoldRetainsExactSubmittedBytesAndReleasesActiveDraft'
    run_one staleClaimCannotHoldIndependentActiveDraft 'com.framebynavin.app.data.D33PlanJournalTest#staleClaimCannotHoldIndependentActiveDraft'
    run_one successfulDiscardFencesLateAutosave 'com.framebynavin.app.data.D33PlanSessionTest#successfulDiscardFencesLateAutosave'
    run_one failedFinishRetainsSubmittedDraftAndAllowsRetry 'com.framebynavin.app.data.D33PlanSessionTest#failedFinishRetainsSubmittedDraftAndAllowsRetry'
    run_one cleanAutosaveDoesNotInvalidateIndependentEmptyClaim 'com.framebynavin.app.data.D33PlanSessionTest#cleanAutosaveDoesNotInvalidateIndependentEmptyClaim'
    run_one reopenRecoversSameBaseAndClosedProjectCannotClaim 'com.framebynavin.app.data.D33PlanSessionTest#reopenRecoversSameBaseAndClosedProjectCannotClaim'
    ;;
  d33-stage)
    run_one independentEditorsRetainCompetingDraftAndRejectStaleClear 'com.framebynavin.app.data.D33StageJournalTest#independentEditorsRetainCompetingDraftAndRejectStaleClear'
    run_one writeThenClearCannotBeResurrectedByStaleClaim 'com.framebynavin.app.data.D33StageJournalTest#writeThenClearCannotBeResurrectedByStaleClaim'
    run_one priorRevisionRetainedExactlyAndNewerClaimCannotBeTakenOver 'com.framebynavin.app.data.D33StageJournalTest#priorRevisionRetainedExactlyAndNewerClaimCannotBeTakenOver'
    run_one malformedRawRecordIsRetainedWithoutRebase 'com.framebynavin.app.data.D33StageJournalTest#malformedRawRecordIsRetainedWithoutRebase'
    run_one failedFinishRetainsDraftAndSuccessfulFinishFencesLateAutosave 'com.framebynavin.app.data.D33StageJournalTest#failedFinishRetainsDraftAndSuccessfulFinishFencesLateAutosave'
    run_one invalidAndClosedStageOpenDoNotTouchActiveJournal 'com.framebynavin.app.data.D33StageJournalTest#invalidAndClosedStageOpenDoNotTouchActiveJournal'
    run_one cleanClaimDoesNotInvalidateAnotherCleanClaim 'com.framebynavin.app.data.D33StageJournalTest#cleanClaimDoesNotInvalidateAnotherCleanClaim'
    run_one explicitHoldReleasesActiveClaimAndRetainsOriginalBytesForReview 'com.framebynavin.app.data.D33StageJournalTest#explicitHoldReleasesActiveClaimAndRetainsOriginalBytesForReview'
    run_one staleClaimCannotHoldIndependentActiveStageDraft 'com.framebynavin.app.data.D33StageJournalTest#staleClaimCannotHoldIndependentActiveStageDraft'
    run_one exportNeverReturnsActiveOrOtherOwnerRecords 'com.framebynavin.app.data.D33StageJournalTest#exportNeverReturnsActiveOrOtherOwnerRecords'
    run_one malformedHeldIdentityCannotBeExposedByPreviewOrExport 'com.framebynavin.app.data.D33StageJournalTest#malformedHeldIdentityCannotBeExposedByPreviewOrExport'
    ;;
  d33-conflicts)
    run_one planChecksAllFiveOtherWorkspaceOwnersWithoutMutatingRecords 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#planChecksAllFiveOtherWorkspaceOwnersWithoutMutatingRecords'
    run_one stageExcludesOnlyItsExactOwnerAndChecksOtherStageAndPlan 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#stageExcludesOnlyItsExactOwnerAndChecksOtherStageAndPlan'
    run_one earlierRevisionIsNotRebasedAndNewerRevisionBlocks 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#earlierRevisionIsNotRebasedAndNewerRevisionBlocks'
    run_one malformedOrMismatchedJournalCannotBeMistakenForNoDraft 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#malformedOrMismatchedJournalCannotBeMistakenForNoDraft'
    run_one otherProjectsAndHeldRecordsDoNotBlockCurrentRevision 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#otherProjectsAndHeldRecordsDoNotBlockCurrentRevision'
    run_one blockerNamesOtherOwnerAndLeavesSubmittedDraftUntouched 'com.framebynavin.app.data.D33WorkspaceDraftConflictTest#blockerNamesOtherOwnerAndLeavesSubmittedDraftUntouched'
    ;;
  d33-deletion)
    run_one staleOutputCraftCannotSaveOrExplicitlyDiscardNewEpochDraft 'com.framebynavin.app.data.D33OutputDraftEpochTest#staleOutputCraftCannotSaveOrExplicitlyDiscardNewEpochDraft'
    run_one staleLearningCannotSaveOrClearNewEpochDraft 'com.framebynavin.app.data.D33OutputDraftEpochTest#staleLearningCannotSaveOrClearNewEpochDraft'
    run_one purgeRemovesOnlyExactProjectPrimaryHeldAndMarkerKeys 'com.framebynavin.app.data.D33ReviewedDraftCleanupTest#purgeRemovesOnlyExactProjectPrimaryHeldAndMarkerKeys'
    run_one allWorkspaceWritersRejectDeletedProjectWithoutInvalidatingUnrelatedEditors 'com.framebynavin.app.data.D33ReviewedDraftCleanupTest#allWorkspaceWritersRejectDeletedProjectWithoutInvalidatingUnrelatedEditors'
    run_one durableFenceSurvivesFailedCleanupAndReplayThenFreshRestoreEpochCanEdit 'com.framebynavin.app.data.D33ReviewedDraftCleanupTest#durableFenceSurvivesFailedCleanupAndReplayThenFreshRestoreEpochCanEdit'
    run_one reviewedDeletionReplayFencesLateDraftAndRestoredProjectCanEditAgain 'com.framebynavin.app.data.D33ReviewedDeletionIntegrationTest#reviewedDeletionReplayFencesLateDraftAndRestoredProjectCanEditAgain'
    ;;
  studio-publish-journal)
    run_one sameBaseClaimRecoversAndIndependentStaleSavePreservesBoth 'com.framebynavin.app.data.PublishJournalSafetyTest#sameBaseClaimRecoversAndIndependentStaleSavePreservesBoth'
    run_one writeThenClearDoesNotAllowLateWriterResurrection 'com.framebynavin.app.data.PublishJournalSafetyTest#writeThenClearDoesNotAllowLateWriterResurrection'
    run_one earlierBaseIsRetainedAndNewerBaseCannotBeClaimedByStaleEditor 'com.framebynavin.app.data.PublishJournalSafetyTest#earlierBaseIsRetainedAndNewerBaseCannotBeClaimedByStaleEditor'
    run_one explicitHoldPreservesExactBytesAndReleasesActiveClaim 'com.framebynavin.app.data.PublishJournalSafetyTest#explicitHoldPreservesExactBytesAndReleasesActiveClaim'
    run_one legacyWriteThenClearAdvancesMutationMarker 'com.framebynavin.app.data.PublishJournalSafetyTest#legacyWriteThenClearAdvancesMutationMarker'
    run_one malformedNestedRecordIsHeldInsteadOfSilentlyDropped 'com.framebynavin.app.data.PublishJournalSafetyTest#malformedNestedRecordIsHeldInsteadOfSilentlyDropped'
    run_one sessionFinishFencesLateAutosaveAndFailureKeepsEditorOpen 'com.framebynavin.app.data.PublishJournalSafetyTest#sessionFinishFencesLateAutosaveAndFailureKeepsEditorOpen'
    ;;
  studio-output-claims)
    run_one competingCraftClaimsKeepBothAndRejectStaleClear 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#competingCraftClaimsKeepBothAndRejectStaleClear'
    run_one competingLearningClaimsKeepBothAndRejectStaleClear 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#competingLearningClaimsKeepBothAndRejectStaleClear'
    run_one legacyCraftWriteThenClearFencesLateClaim 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#legacyCraftWriteThenClearFencesLateClaim'
    run_one legacyLearningWriteThenClearFencesLateClaim 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#legacyLearningWriteThenClearFencesLateClaim'
    run_one earlierCraftRecordRetainedAndNewerRevisionCannotBeTakenOver 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#earlierCraftRecordRetainedAndNewerRevisionCannotBeTakenOver'
    run_one explicitLearningHoldRetainsRawAndReleasesExactClaim 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#explicitLearningHoldRetainsRawAndReleasesExactClaim'
    run_one sessionFinishFailureRetainsSubmissionAndSuccessfulFinishFencesLateAutosave 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#sessionFinishFailureRetainsSubmissionAndSuccessfulFinishFencesLateAutosave'
    run_one outputConflictExemptionIsLimitedToExactOutputAndOwner 'com.framebynavin.app.data.ScopedOutputJournalSafetyTest#outputConflictExemptionIsLimitedToExactOutputAndOwner'
    ;;
  studio-visual-evidence)
    mkdir -p output/d33/runtime/screens/upstream output/d33/runtime/screens/downstream
    run_one briefResearchScriptAndPreparationStayConnectedWithoutAdvancingWorkflow 'com.framebynavin.app.ui.CreatorPreparationJourneyTest#briefResearchScriptAndPreparationStayConnectedWithoutAdvancingWorkflow'
    if ! adb pull "/sdcard/Android/data/$pkg/files/studio-audit/." output/d33/runtime/screens/upstream/; then failed=1; fi
    for screen in studio-hub creative-brief research-sources research-observations script-write preparation preparation-stage preparation-tasks; do
      test -s "output/d33/runtime/screens/upstream/$screen.png" || failed=1
    done
    run_one preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites 'com.framebynavin.app.ui.CreatorReleaseJourneyTest#preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites'
    if ! adb pull "/sdcard/Android/data/$pkg/files/studio-audit/." output/d33/runtime/screens/downstream/; then failed=1; fi
    for screen in output-craft output-saved-cut publish-studio publish-confirmation output-learning learning-saved-record; do
      test -s "output/d33/runtime/screens/downstream/$screen.png" || failed=1
    done
    find output/d33/runtime/screens -type f -name '*.png' -print | sort | tee output/d33/runtime/screen-inventory.txt
    ;;
  studio-real-idea-continuous)
    run_one realIdeaThroughNativeCreatorWorkspacesAndLearningKeepsCanonicalProject 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#realIdeaThroughNativeCreatorWorkspacesAndLearningKeepsCanonicalProject'
    mkdir -p output/d33/runtime/screens/real-idea
    adb pull "/sdcard/Android/data/$pkg/files/studio-audit/." output/d33/runtime/screens/real-idea/ || failed=1
    for name in idea-reader-create idea-reader-reopen idea-journey-research publish-confirmation idea-journey-learning; do
      test -s "output/d33/runtime/screens/real-idea/$name.png" || failed=1
    done
    ;;
  studio-continuous)
    run_one briefResearchScriptAndPreparationStayConnectedWithoutAdvancingWorkflow 'com.framebynavin.app.ui.CreatorPreparationJourneyTest#briefResearchScriptAndPreparationStayConnectedWithoutAdvancingWorkflow'
    run_one preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites 'com.framebynavin.app.ui.CreatorReleaseJourneyTest#preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites'
    ;;
  studio-learning-recovery)
    run_one learningConflictRetainsSubmittedReflectionAndEarlierReviewIsNonDestructive 'com.framebynavin.app.ui.OutputWorkspaceNativeJourneyTest#learningConflictRetainsSubmittedReflectionAndEarlierReviewIsNonDestructive'
    adb logcat -d -s BacklotOutputQA:E BacklotWorkspace:W AndroidRuntime:E | tee output/d33/runtime/learning-diagnostics.txt
    ;;
  studio-output-native)
    run_one derivativeFooterSavesOnlySelectedOutputScript 'com.framebynavin.app.ui.OutputWorkspaceNativeJourneyTest#derivativeFooterSavesOnlySelectedOutputScript'
    idea_reader_journey
    run_one cutSaveRecoversExactDraftAndChangesOnlyEditVersions 'com.framebynavin.app.ui.OutputWorkspaceNativeJourneyTest#cutSaveRecoversExactDraftAndChangesOnlyEditVersions'
    run_one learningConflictRetainsSubmittedReflectionAndEarlierReviewIsNonDestructive 'com.framebynavin.app.ui.OutputWorkspaceNativeJourneyTest#learningConflictRetainsSubmittedReflectionAndEarlierReviewIsNonDestructive'
    ;;
  studio-compact-large-text)
    # Compact portrait, normal display density, enlarged system text.
    adb shell wm size 1080x1750
    adb shell settings put system font_scale 1.30
    adb shell wm size | tee output/d33/runtime/compact-size.txt
    grep -Fq 'Override size: 1080x1750' output/d33/runtime/compact-size.txt
    adb shell wm density | tee output/d33/runtime/compact-density.txt
    adb shell settings get system font_scale | tr -d '\r' | tee output/d33/runtime/compact-font-scale.txt
    grep -Eq '^1\.30?$' output/d33/runtime/compact-font-scale.txt
    idea_reader_journey
    run_one preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow'
    adb pull "/sdcard/Android/data/$pkg/files/studio-audit/stage-work-ime.png" "output/d33/runtime/stage-work-ime.png" || failed=1
    run_one derivativeFooterSavesOnlySelectedOutputScript 'com.framebynavin.app.ui.OutputWorkspaceNativeJourneyTest#derivativeFooterSavesOnlySelectedOutputScript'
    if grep -Fq 'PASS: derivativeFooterSavesOnlySelectedOutputScript' output/d33/runtime/result.txt; then
      adb pull "/sdcard/Android/data/$pkg/files/studio-audit/derivative-footer-ime.png" output/d33/runtime/derivative-footer-ime.png || failed=1
    else
      adb pull "/sdcard/Android/data/$pkg/files/studio-audit/derivative-footer-failure.png" output/d33/runtime/derivative-footer-failure.png || true
    fi
    mkdir -p output/d33/runtime/screens/compact
    run_one preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites 'com.framebynavin.app.ui.CreatorReleaseJourneyTest#preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites'
    adb pull "/sdcard/Android/data/$pkg/files/studio-audit/." output/d33/runtime/screens/compact/ || failed=1
    test -s output/d33/runtime/screens/compact/output-footer-ime.png || failed=1
    test -s output/d33/runtime/screens/compact/publish-confirmation.png || failed=1
    adb shell wm size reset
    adb shell settings delete system font_scale >/dev/null
    ;;
  studio-output-cleanup)
    run_one exactOutputCleanupPreservesOlderAndNewerRevisionDrafts 'com.framebynavin.app.data.D33OutputDraftEpochTest#exactOutputCleanupPreservesOlderAndNewerRevisionDrafts'
    run_one exactOutputCleanupWithCapturedEpochRejectsPostRestoreRecord 'com.framebynavin.app.data.D33OutputDraftEpochTest#exactOutputCleanupWithCapturedEpochRejectsPostRestoreRecord'
    run_one learningCleanupWithCapturedEpochCannotClearPostRestoreDraft 'com.framebynavin.app.data.D33OutputDraftEpochTest#learningCleanupWithCapturedEpochCannotClearPostRestoreDraft'
    ;;
  studio-stage-footer)
    run_one preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#preparationStageSaveReturnsToDeskWithoutAdvancingWorkflow'
    adb pull "/sdcard/Android/data/$pkg/files/studio-audit/stage-work-final.png" "output/d33/runtime/stage-work-final.png" || failed=1
    run_one dirtyPreparationStageRecoversExactOwnerAfterRecreation 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#dirtyPreparationStageRecoversExactOwnerAfterRecreation'
    run_one stageConflictRetainsBothDraftsAndEarlierStageReviewIsNonDestructive 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#stageConflictRetainsBothDraftsAndEarlierStageReviewIsNonDestructive'
    run_one closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation 'com.framebynavin.app.ui.D33NativePreparationJourneyTest#closedPreparationReaderShowsTasksAndMaterialsWithoutEditorOrMutation'
    ;;
  studio-native)
    run_one skippedLearningReaderClosesWithoutClearingRetainedReflection 'com.framebynavin.app.ui.PublishNativeJourneyTest#skippedLearningReaderClosesWithoutClearingRetainedReflection'
    run_one actualHubRetainsAllToolsAndOpensExactWorkflowStageWithoutAdvancing 'com.framebynavin.app.ui.WorkingStudioHubJourneyTest#actualHubRetainsAllToolsAndOpensExactWorkflowStageWithoutAdvancing'
    run_one skippedHubShowsSavedStageAndBriefRatherThanActiveInstructions 'com.framebynavin.app.ui.WorkingStudioHubJourneyTest#skippedHubShowsSavedStageAndBriefRatherThanActiveInstructions'
    run_one dirtyPublishDraftRecoversAndSaveChangesOnlyOutputRecords 'com.framebynavin.app.ui.PublishNativeJourneyTest#dirtyPublishDraftRecoversAndSaveChangesOnlyOutputRecords'
    run_one skippedPublishReaderNeverOpensOrClearsExistingDraft 'com.framebynavin.app.ui.PublishNativeJourneyTest#skippedPublishReaderNeverOpensOrClearsExistingDraft'
    run_one publishConflictBlocksCanonicalWriteAndExplicitHoldKeepsBothDrafts 'com.framebynavin.app.ui.PublishNativeJourneyTest#publishConflictBlocksCanonicalWriteAndExplicitHoldKeepsBothDrafts'
    run_one invalidPublicationUpdateShowsErrorInsideDialogAndAllowsCorrection 'com.framebynavin.app.ui.V196ScriptPublishHandoffUiTest#invalidPublicationUpdateShowsErrorInsideDialogAndAllowsCorrection'
    ;;
  *) echo 'Unknown D33 acceptance shard' >&2; exit 2 ;;
esac

exit "$failed"
