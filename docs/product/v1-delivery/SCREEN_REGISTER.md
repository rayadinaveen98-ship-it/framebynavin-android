# V1 screen register — source-backed capture queue
Source: app/src/main/java/com/framebynavin/app/ui/FrameByNavinV101BApp.kt, ContentWorkspaceActivity.kt and supporting UI files at #519. Main tabs Home, Ideas, central Create project action, Projects, Insights; Calendar exists separately. Baseline groups below must expand to actual reachable screens, dialogs and state variants in emulator audit. Not a claim of exhaustive screen capture.
| ID | Screen group and routes | Source anchor | Evidence |
|---|---|---|---|
| S01 | Welcome/startup/recovery entry | MainActivity, V131LaunchGate, P3BacklotSignatureWelcome | source only |
| S02 | account choice, sign-in/up, profile, companion, five-page setup, permissions, tour | V23AccountOnboarding, P6aUnifiedFirstRunPolicy, V18CreatorOnboarding | source; historical owner tour gap |
| S03 | Home, Up Next, Next Move, weekly focus, overflow, progress | V18TodayScreen, V339HomeOverflowMenu, V2214HomeCompanion | source only |
| S04 | Ideas, quick capture, voice, editor, search/filter, deleted, conversion | V09IdeaVaultUi, V14QuickCaptureUi | source only |
| S05 | Projects, quick/full wizard, edit/archive/delete, details | V131PolishUi, V20NewProjectWizard, V175ProjectDetailsUi | source only |
| S06 | Workspace hub, Plan/Brief, Script, Publish, Blueprint, Stage, Output, Board, Learn | ContentWorkspaceActivity, V19ContentWorkspaceAlpha3/4/5/6Ui, CW3StageDesk, CW4OutputCraftDesk, CW51CreativeBoard, CW52OutputLearningDesk | source only |
| S07 | Calendar, week plan, daily brief, Quick Actions, Auto Plan, focus, release day | V15ContextUi, V08WeeklyScheduleUi, V161QuickActionsHubUi | source only |
| S08 | Insights, channel connect, video detail/catalog, project link, review, progress | V11YouTubeInsights, V189VideoDetailScreen, V20VideoPostmortemUi, V282ProgressJourneyUi | source only |
| S09 | Reminder Hub, Creator list/editor, voice/alarm entry, actions/history | V101BReminderUi, V157ReminderCenterUi, AlarmActivity, VoiceReminderActivity | source only |
| S10 | Personal My Day, list/editor, routine, groups, spaces/notes/photos, challenges/progress | V2232PersonalReminderHub, V289PersonalSpacesScreen, V297ChallengeScreen, V298ReminderGroupsScreen | source only |
| S11 | Activity Center, companion, shortcuts, widget entry | V306ActivityCenterScreen, V2214HomeCompanion, QuickIdeaActivity | source only |
| S12 | Settings, personalization, voice, notifications, profile, about, tour | V144SettingsHub, V127AppearanceSettings | source only |
| S13 | Privacy, backup/recovery, local copies, reset, deletion review, existing sync | V269DataPrivacyActivity, BackupActivity, PersonalBackupActivity, RecoveryCopiesActivity, FreshStartActivity, CloudSyncActivity | six owner screenshots; not full functional certification |
Capture each route on clean disposable emulator with synthetic data: entry/back/deep link, empty/populated, error/offline/permission/disabled, portrait/landscape where relevant, normal/enlarged fonts. Record screenshot/video paths, source and APK SHA, device/API, clicks and timings, observed behavior, expected result, severity. Never clear owner storage or test deletion on owner identity. Identify inaccessible/blocked routes rather than invent screenshots.
