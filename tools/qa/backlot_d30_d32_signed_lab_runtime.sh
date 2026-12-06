#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/d30-d32/runtime
trap 'adb logcat -d > output/d30-d32/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
ada="$(adb shell settings get global airplane_mode_on | tr -d '\r')"
test "$ada" = 1
(cd output/d30-d32/apks && sha256sum -c SHA256SUMS)
adb install -r output/d30-d32/apks/app.apk
adb install -r output/d30-d32/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
adb shell pm list instrumentation | tee output/d30-d32/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/d30-d32/runtime/instrumentation.txt
failed=0
run_one() {
  local name="$1" cls="$2" log="output/d30-d32/runtime/$1.txt"
  if adb shell pm clear "$pkg" | grep -Fq Success &&
    timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e class "$cls" "$runner" | tee "$log" &&
    grep -Eq '^OK \(1 test\)' "$log" &&
    ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then
    echo "PASS: $name" | tee -a output/d30-d32/runtime/result.txt
  else
    failed=1
    echo "FAIL: $name" | tee -a output/d30-d32/runtime/result.txt
  fi
  adb exec-out screencap -p > "output/d30-d32/runtime/$name-post-test.png" || true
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
  handoffs)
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
  *) echo 'Expected staged, entry, capture, handoffs, or safety' >&2; exit 2 ;;
esac

exit "$failed"
