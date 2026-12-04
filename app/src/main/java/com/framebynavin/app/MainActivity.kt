package com.framebynavin.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.framebynavin.app.cloud.CreatorCloudSyncWorker
import com.framebynavin.app.data.CreatorBackupManager
import com.framebynavin.app.data.IdeaVaultStore
import com.framebynavin.app.reminders.CreatorAutoPlanWorker
import com.framebynavin.app.reminders.CreatorContextNudgeWorker
import com.framebynavin.app.reminders.CreatorRoutineWorker
import com.framebynavin.app.reminders.IdeaReminderScheduler
import com.framebynavin.app.reminders.ReminderHealthScheduler
import com.framebynavin.app.reminders.ReminderNotifications
import com.framebynavin.app.reminders.ReminderRecoveryEngine
import com.framebynavin.app.ui.BacklotCharacterPrefs
import com.framebynavin.app.ui.V144GuidePrefs
import com.framebynavin.app.ui.V131LaunchGate
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import com.framebynavin.app.ui.theme.VisualExperiencePrefs
import com.framebynavin.app.voice.VoiceIdeaRecorder
import com.framebynavin.app.widget.CreatorWidgetContract
import com.framebynavin.app.widget.CreatorWidgetLaunch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var externalLaunch by mutableStateOf<CreatorWidgetLaunch?>(null)
    private var startupReady by mutableStateOf(false)
    private var startupError by mutableStateOf<String?>(null)
    private var startupRunning = false
    private var ideaReminderObserverStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        VisualExperiencePrefs.initialize(applicationContext)
        BacklotCharacterPrefs.initialize(applicationContext)
        // Load the historical companion selection before the first Compose frame.
        // Returning creators skip the choice gate, so gate-only initialization
        // would silently display the default guide despite their saved choice.
        V144GuidePrefs.initialize(applicationContext)
        CreatorAppCheck.install(applicationContext)
        splash.setKeepOnScreenCondition { !startupReady && startupError == null }
        externalLaunch = widgetLaunch(intent)
        enableEdgeToEdge()
        setContent {
            FrameByNavinTheme {
                when {
                    startupReady -> Box(Modifier.fillMaxSize()) {
                        V131LaunchGate(externalLaunch = externalLaunch)
                        // The notification still opens its original Personal workspace.
                        // The selected gallery is only an overlay, never a delivery target.
                        com.framebynavin.app.reminders.P1ChallengeNotificationEntrance(
                            challengeId = externalLaunch
                                ?.takeIf { it.action ==
                                    com.framebynavin.app.personal.PersonalDeliveryContract.ACTION_OPEN_PERSONAL }
                                ?.taskId?.takeIf { it.startsWith("challenge:") }
                                ?.removePrefix("challenge:"),
                            launchNonce = externalLaunch?.nonce ?: 0L,
                        )
                    }
                    startupError != null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                            Text("Recovery needs attention", color = MaterialTheme.colorScheme.onSurface, fontSize = 24.sp)
                            Spacer(Modifier.height(12.dp))
                            Text(startupError.orEmpty(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f), fontSize = 14.sp)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { beginStartup() }) { Text("RETRY RECOVERY") }
                            TextButton(onClick = {
                                val destination = if (packageName == "com.framebynavin.app.lab" ||
                                    com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(applicationContext))
                                    com.framebynavin.app.ui.V269DataPrivacyActivity::class.java
                                else com.framebynavin.app.ui.BackupActivity::class.java
                                startActivity(Intent(this@MainActivity, destination))
                            }) {
                                Text(if (packageName == "com.framebynavin.app.lab" ||
                                    com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(applicationContext))
                                    "OPEN DATA & PRIVACY" else "OPEN BACKUP TOOLS")
                            }
                        }
                    }
                    else -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { }
                }
            }
        }
        beginStartup()
    }

    private fun beginStartup() {
        if (startupRunning || startupReady) return
        startupRunning = true
        startupError = null
        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                // A torn combined restore must NOT be mistaken for an
                // ordinary Creator recovery. Do not launch background
                // reconcile/cloud workers before owner-reviewed evidence.
                // BackupActivity stays accessible from the recovery screen.
                check(!com.framebynavin.app.data.V344UnifiedRestoreJournal
                    .hasPendingFor(applicationContext)) {
                    "An interrupted combined restore needs owner review. " +
                        "Open the recovery tools to review the original and selected encrypted copies. " +
                        "After verified recovery, return here and retry startup."
                }
                check(!com.framebynavin.app.cloud.CoveredCloudRecoveryRoute.pending(applicationContext)) {
                    "An interrupted Personal cloud replacement needs owner review. " +
                        "Open Data & Privacy to resume using the retained encrypted copies."
                }
                CreatorBackupManager(applicationContext).recoverPendingRestore()
                VoiceIdeaRecorder.cleanupAbandonedWorkingFiles(applicationContext)
                ReminderNotifications.ensureChannel(applicationContext)
                ReminderHealthScheduler.ensurePeriodic(applicationContext)
                // Crash after atomic Personal deletion must not leave an orphan alarm
                // with no cleanup retry until the next hourly health scan.
                runCatching {
                    com.framebynavin.app.personal.PersonalDeletionCleanupScheduler
                        .enqueue(applicationContext)
                }
                CreatorContextNudgeWorker.ensurePeriodic(applicationContext)
                CreatorAutoPlanWorker.ensurePeriodic(applicationContext)
                CreatorRoutineWorker.ensurePeriodic(applicationContext)
                CreatorCloudSyncWorker.ensurePeriodic(applicationContext)
                ReminderRecoveryEngine.reconcile(applicationContext)
                IdeaReminderScheduler(applicationContext).reconcile()
                runCatching {
                    com.framebynavin.app.personal.Phase1HabitAlarmScheduler(applicationContext)
                        .reconcile()
                }.onFailure {
                    android.util.Log.w("BacklotHabit", "Startup 21-day scheduler failed", it)
                }
                // Personal recovery is independent and cannot prevent the
                // creator workspace from opening if Personal data is damaged.
                runCatching {
                    com.framebynavin.app.personal.PersonalDeliveryCoordinator(applicationContext).reconcile()
                }.onFailure {
                    android.util.Log.e("BacklotPersonal", "Startup personal reconcile failed", it)
                }
            }
            withContext(Dispatchers.Main) {
                startupRunning = false
                result.onSuccess {
                    startupReady = true
                    startIdeaReminderObserver()
                    CreatorCloudSyncWorker.enqueueSoon(applicationContext)
                }.onFailure { startupError = it.message ?: "Could not safely recover the previous data. Your recovery files have been retained." }
            }
        }
    }

    private fun startIdeaReminderObserver() {
        if (ideaReminderObserverStarted) return
        ideaReminderObserverStarted = true
        lifecycleScope.launch(Dispatchers.IO) {
            IdeaVaultStore(applicationContext).ideasFlow.collectLatest {
                IdeaReminderScheduler(applicationContext).reconcile()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (startupReady) lifecycleScope.launch(Dispatchers.IO) {
            ReminderRecoveryEngine.reconcile(applicationContext)
            IdeaReminderScheduler(applicationContext).reconcile()
            runCatching {
                com.framebynavin.app.personal.Phase1HabitAlarmScheduler(applicationContext)
                    .reconcile()
            }.onFailure {
                android.util.Log.w("BacklotHabit", "Resume 21-day scheduler failed", it)
            }
            runCatching {
                com.framebynavin.app.personal.PersonalDeliveryCoordinator(applicationContext).reconcile()
            }.onFailure {
                android.util.Log.e("BacklotPersonal", "Resume personal reconcile failed", it)
            }
            CreatorCloudSyncWorker.enqueueSoon(applicationContext)
        }
    }

    override fun onPause() {
        if (startupReady) CreatorCloudSyncWorker.enqueueSoon(applicationContext)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        externalLaunch = widgetLaunch(intent)
    }

    private fun widgetLaunch(intent: Intent?): CreatorWidgetLaunch? {
        val action = intent?.action ?: return null
        val supported = setOf(
            CreatorWidgetContract.ACTION_OPEN_TODAY,
            CreatorWidgetContract.ACTION_OPEN_STUDIO,
            CreatorWidgetContract.ACTION_NEW_PROJECT,
            CreatorWidgetContract.ACTION_RELEASE_DAY,
            CreatorWidgetContract.ACTION_DAILY_BRIEF,
            CreatorWidgetContract.ACTION_CONTENT_CALENDAR,
            CreatorWidgetContract.ACTION_IDEA_VAULT,
            CreatorWidgetContract.ACTION_OPEN_INSIGHTS,
            CreatorWidgetContract.ACTION_AUTOMATION_CENTER,
            CreatorWidgetContract.ACTION_OPEN_REMINDERS,
            com.framebynavin.app.personal.PersonalDeliveryContract.ACTION_OPEN_PERSONAL,
        )
        if (action !in supported) return null
        // A challenge notification uses a private, explicit "backlot-habit://open/<id>"
        // URI. Pass the exact source ID through the existing in-memory navigation
        // envelope; never interpret it as a CreatorTask.
        val challengeId = if (
            action == com.framebynavin.app.personal.PersonalDeliveryContract.ACTION_OPEN_PERSONAL &&
            intent.data?.scheme == "backlot-habit" &&
            intent.data?.host == "open"
        ) intent.data?.lastPathSegment?.takeIf {
            it.matches(Regex("[A-Za-z0-9_-]{1,100}"))
        } else null
        return CreatorWidgetLaunch(
            action = action,
            taskId = challengeId?.let { "challenge:" + it }
                ?: intent.getStringExtra(CreatorWidgetContract.EXTRA_TASK_ID).orEmpty(),
            ideaId = intent.getStringExtra(CreatorWidgetContract.EXTRA_IDEA_ID).orEmpty(),
            ideaMode = intent.getStringExtra(CreatorWidgetContract.EXTRA_IDEA_MODE).orEmpty(),
        )
    }
}
