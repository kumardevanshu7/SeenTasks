package com.arigatolabs.seen1hr

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arigatolabs.seen1hr.data.AuthPairingManager
import com.arigatolabs.seen1hr.data.FocusSessionRecord
import com.arigatolabs.seen1hr.data.HashVerifyResult
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourRepository
import com.arigatolabs.seen1hr.data.OneHourStep
import com.arigatolabs.seen1hr.data.OtaReleaseInfo
import com.arigatolabs.seen1hr.data.OtaUiState
import com.arigatolabs.seen1hr.data.OtaUpdateManager
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.PausedTaskTimer
import com.arigatolabs.seen1hr.data.RemoteLiveTimer
import com.arigatolabs.seen1hr.data.TimerPersistence
import com.arigatolabs.seen1hr.data.TimerSettingsStore
import com.arigatolabs.seen1hr.data.TimerUiState
import com.arigatolabs.seen1hr.ui.AnalyticsScreen
import com.arigatolabs.seen1hr.ui.FocusMotivationDialog
import com.arigatolabs.seen1hr.ui.LogsScreen
import com.arigatolabs.seen1hr.ui.OneHourDashboardScreen
import com.arigatolabs.seen1hr.ui.OtaUpdateDialog
import com.arigatolabs.seen1hr.ui.QrScanScreen
import com.arigatolabs.seen1hr.ui.Seen1HrTheme
import com.arigatolabs.seen1hr.ui.SeenColors
import com.arigatolabs.seen1hr.ui.TimerSettingsDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

private enum class AppTab(val label: String) {
    Focus("Focus"),
    Logs("Logs"),
    Analytics("Analytics"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )

        val authManager = AuthPairingManager(applicationContext)
        val repository = OneHourRepository(authManager.httpClient)
        val otaManager = OtaUpdateManager(authManager.httpClient)
        val clientId = authManager.androidClientId

        setContent {
            Seen1HrTheme {
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                var session by remember { mutableStateOf(authManager.loadSession()) }
                var pairingBusy by remember { mutableStateOf(false) }
                var pairingError by remember { mutableStateOf<String?>(null) }

                var activeTab by remember { mutableStateOf(AppTab.Focus) }
                var showUnlinkDialog by remember { mutableStateOf(false) }

                var flow by remember { mutableStateOf<OneHourFlow?>(null) }
                var sessions by remember { mutableStateOf<List<FocusSessionRecord>>(emptyList()) }
                var isSyncing by remember { mutableStateOf(session != null) }
                var isOfflineWaiting by remember { mutableStateOf(false) }
                var syncError by remember { mutableStateOf<String?>(null) }
                var lastSyncedLabel by remember { mutableStateOf("Synced") }
                var todayKey by remember { mutableStateOf(repository.todayDateKey()) }
                var timer by remember { mutableStateOf(TimerPersistence.decode(authManager.loadTimerStateJson())) }

                val flowWriteMutex = remember { Mutex() }
                var flowMutationVersion by remember { mutableLongStateOf(0L) }
                var lastFlowMutationMs by remember { mutableLongStateOf(0L) }

                var availableUpdate by remember { mutableStateOf<OtaReleaseInfo?>(null) }
                var otaUiState by remember { mutableStateOf<OtaUiState>(OtaUiState.Hidden) }
                var pendingInstallApk by remember { mutableStateOf<Pair<OtaReleaseInfo, File>?>(null) }
                var timerPushJob by remember { mutableStateOf<Job?>(null) }
                var showMotivationDialog by remember { mutableStateOf(false) }

                val settingsStore = remember { TimerSettingsStore(applicationContext) }
                var timerSettings by remember { mutableStateOf(settingsStore.load()) }
                var showSettingsDialog by remember { mutableStateOf(false) }

                fun persistTimerLocal(next: TimerUiState) {
                    timer = next
                    authManager.saveTimerStateJson(TimerPersistence.encode(next))
                }

                fun persistAndPushTimer(next: TimerUiState, debounceMs: Long = 0L) {
                    persistTimerLocal(next)
                    val activeSession = session ?: return
                    timerPushJob?.cancel()
                    timerPushJob = scope.launch {
                        if (debounceMs > 0L) delay(debounceMs)
                        val idToken = authManager.getValidIdToken(activeSession).getOrNull() ?: return@launch
                        repository.pushLiveTimer(activeSession, idToken, clientId, next)
                            .onSuccess { updateTime ->
                                if (updateTime.isNotBlank()) {
                                    authManager.setLastRemoteTimerUpdateTime(updateTime)
                                }
                            }
                    }
                }

                fun applyRemoteLiveTimerIfNewer(remote: RemoteLiveTimer) {
                    if (remote.sourceClientId == clientId) return
                    val lastSeen = authManager.getLastRemoteTimerUpdateTime()
                    if (remote.updateTime.isNotBlank() && remote.updateTime == lastSeen) return

                    val computedLeft = if (remote.running && remote.targetEndTime != null && remote.targetEndTime > 0L) {
                        ((remote.targetEndTime - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                    } else {
                        remote.secondsLeft
                    }

                    val nextRunning = remote.running && computedLeft > 0
                    val nextCompleted = !nextRunning && (computedLeft <= 0 || remote.autoCompleted)
                    val nextPausedFlag = !nextRunning && !nextCompleted &&
                        (remote.active || (remote.taskId != null && computedLeft < remote.durationSeconds))

                    val updated = TimerUiState(
                        active = remote.active || nextRunning || nextPausedFlag,
                        running = nextRunning,
                        paused = nextPausedFlag,
                        completed = nextCompleted,
                        mode = remote.mode.ifBlank { "oneHour" },
                        durationSeconds = remote.durationSeconds,
                        extendedMinutes = remote.extendedMinutes,
                        hasExtended = remote.extendedMinutes > 0,
                        secondsLeft = computedLeft,
                        endTimeMs = if (nextRunning) remote.targetEndTime else null,
                        taskId = remote.taskId,
                        taskTitle = remote.taskTitle,
                        flowId = remote.flowId,
                        sessionId = remote.sessionId ?: if (remote.taskId == timer.taskId) timer.sessionId else null,
                        pausedTasks = remote.pausedTasks,
                    )
                    persistTimerLocal(updated)
                    if (remote.updateTime.isNotBlank()) {
                        authManager.setLastRemoteTimerUpdateTime(remote.updateTime)
                    }
                }

                fun playCompletionFeedback() {
                    CompletionToneManager.playSavedCompletion(applicationContext)
                }

                fun triggerApkInstallOrPermission(info: OtaReleaseInfo, apkFile: File) {
                    if (otaManager.canInstallPackages(applicationContext)) {
                        pendingInstallApk = null
                        otaManager.launchApkInstaller(applicationContext, apkFile)
                            .onSuccess {
                                otaUiState = OtaUiState.ReadyRestartOrInstall(info, apkFile)
                            }
                            .onFailure { err ->
                                otaUiState = OtaUiState.Error(
                                    err.message ?: "Could not launch Android installer.",
                                    info,
                                )
                            }
                    } else {
                        pendingInstallApk = info to apkFile
                        otaUiState = OtaUiState.NeedsInstallPermission(info, apkFile)
                    }
                }

                fun startOtaDownload(info: OtaReleaseInfo) {
                    scope.launch {
                        otaUiState = OtaUiState.Downloading(info, 0, 0f, 0f)
                        otaManager.downloadUpdateApk(applicationContext, info) { pct, dlMb, totMb ->
                            scope.launch {
                                otaUiState = OtaUiState.Downloading(info, pct, dlMb, totMb)
                            }
                        }.onSuccess { apkFile ->
                            triggerApkInstallOrPermission(info, apkFile)
                        }.onFailure { err ->
                            otaUiState = OtaUiState.Error(
                                "Download failed: ${err.message ?: "Check internet connection."}",
                                info,
                            )
                        }
                    }
                }

                fun checkOtaUpdate(userInitiated: Boolean) {
                    scope.launch {
                        if (userInitiated) {
                            otaUiState = OtaUiState.Checking
                        }
                        otaManager.checkForUpdate()
                            .onSuccess { outcome ->
                                availableUpdate = outcome.updateAvailable
                                if (outcome.updateAvailable != null) {
                                    otaUiState = OtaUiState.UpdateAvailable(
                                        info = outcome.updateAvailable,
                                        sourceLabel = outcome.sourceLabel,
                                    )
                                } else if (userInitiated) {
                                    otaUiState = OtaUiState.UpToDate(
                                        currentVersion = BuildConfig.VERSION_NAME,
                                        fetchedCode = outcome.fetchedVersionCode,
                                        fetchedName = outcome.fetchedVersionName,
                                        sourceLabel = outcome.sourceLabel,
                                        checkedAt = outcome.checkedAt,
                                    )
                                }
                            }
                            .onFailure { err ->
                                if (userInitiated) {
                                    otaUiState = OtaUiState.Error(
                                        err.message ?: "Could not check GitHub updates."
                                    )
                                }
                            }
                    }
                }

                fun isTransientNetworkMessage(msg: String?): Boolean {
                    val m = (msg ?: "").lowercase()
                    return m.contains("unable to resolve host") ||
                        m.contains("no address associated") ||
                        m.contains("unknownhost") ||
                        m.contains("failed to connect") ||
                        m.contains("timeout") ||
                        m.contains("timed out") ||
                        m.contains("network") ||
                        m.contains("offline") ||
                        m.contains("connection reset") ||
                        m.contains("software caused connection") ||
                        m.contains("unexpected end of stream")
                }

                suspend fun pushLatestFlowUnderLock() {
                    val activeSession = session ?: return
                    val latestFlow = flow ?: return
                    val idToken = authManager.getValidIdToken(activeSession).getOrElse { err ->
                        if (isTransientNetworkMessage(err.message)) {
                            isOfflineWaiting = true
                        } else {
                            syncError = "Saved locally; retry sync: ${err.message}"
                        }
                        return
                    }
                    repository.saveOneHourStepsAndBank(activeSession, idToken, latestFlow)
                        .onSuccess {
                            syncError = null
                            isOfflineWaiting = false
                            lastSyncedLabel = "Synced"
                        }
                        .onFailure { err ->
                            if (isTransientNetworkMessage(err.message)) {
                                isOfflineWaiting = true
                            } else {
                                syncError = err.message ?: "Could not save task"
                            }
                        }
                }

                fun mutateFlow(transform: (OneHourFlow) -> OneHourFlow) {
                    val current = flow ?: return
                    val updated = transform(current)
                    flow = updated
                    flowMutationVersion += 1L
                    lastFlowMutationMs = System.currentTimeMillis()
                    scope.launch {
                        flowWriteMutex.withLock {
                            pushLatestFlowUnderLock()
                        }
                    }
                }

                suspend fun syncAllFromCloud(
                    currentSession: PairedSession,
                    verifyHash: Boolean = true,
                    silent: Boolean = false,
                ) {
                    if (!silent) {
                        isSyncing = true
                    }
                    syncError = null

                    val retryDelaysMs = longArrayOf(0L, 1_100L, 2_000L)
                    for (attempt in retryDelaysMs.indices) {
                        if (retryDelaysMs[attempt] > 0L) {
                            delay(retryDelaysMs[attempt])
                        }

                        val tokenRes = authManager.getValidIdToken(currentSession)
                        val idToken = tokenRes.getOrElse { err ->
                            val msg = err.message
                            if (isTransientNetworkMessage(msg)) {
                                isOfflineWaiting = true
                                continue
                            }
                            isSyncing = false
                            isOfflineWaiting = false
                            syncError = "Authentication refresh failed. Re-pair if this persists."
                            return
                        }

                        if (verifyHash) {
                            when (val hashCheck = authManager.verifyRemoteHash(currentSession, idToken)) {
                                is HashVerifyResult.Revoked -> {
                                    isSyncing = false
                                    isOfflineWaiting = false
                                    authManager.clearSession()
                                    session = null
                                    flow = null
                                    sessions = emptyList()
                                    pairingError = hashCheck.reason
                                    return
                                }
                                is HashVerifyResult.TransientError -> {
                                    isOfflineWaiting = true
                                    continue
                                }
                                HashVerifyResult.Valid -> Unit
                            }
                        }

                        val versionBeforeFetch = flowMutationVersion
                        val flowRes = repository.fetchOrCreateOneHourFlow(currentSession, idToken)
                        val sessRes = repository.fetchOneHourSessions(currentSession, idToken)
                        val liveTimerRes = repository.fetchLiveTimer(currentSession, idToken)

                        val flowErr = flowRes.exceptionOrNull()
                        val sessErr = sessRes.exceptionOrNull()
                        val timerErr = liveTimerRes.exceptionOrNull()

                        if (flowRes.isFailure && isTransientNetworkMessage(flowErr?.message)) {
                            isOfflineWaiting = true
                            continue
                        }

                        // Guard against overwriting an optimistic Add / Delete / Toggle with an older in-flight GET
                        flowRes.onSuccess { fetched ->
                            val freshDay = repository.todayDateKey()
                            if (freshDay != todayKey) todayKey = freshDay
                            val (rolled, rolledChanged) = OneHourRepository.rollOverIfNeeded(fetched, freshDay)
                            val cooldownOver = System.currentTimeMillis() - lastFlowMutationMs >= 2_500L
                            if (!flowWriteMutex.isLocked && flowMutationVersion == versionBeforeFetch && (flow == null || cooldownOver)) {
                                flow = rolled
                                if (rolledChanged) {
                                    flowMutationVersion += 1L
                                    lastFlowMutationMs = System.currentTimeMillis()
                                    scope.launch {
                                        flowWriteMutex.withLock {
                                            pushLatestFlowUnderLock()
                                        }
                                    }
                                }
                            }
                        }
                        sessRes.onSuccess { fetchedList -> sessions = fetchedList }
                        liveTimerRes.onSuccess { remoteTimer ->
                            if (remoteTimer != null) {
                                applyRemoteLiveTimerIfNewer(remoteTimer)
                            } else if (timer.active || timer.running || timer.pausedTasks.isNotEmpty()) {
                                repository.pushLiveTimer(currentSession, idToken, clientId, timer)
                                    .onSuccess { ut ->
                                        if (ut.isNotBlank()) authManager.setLastRemoteTimerUpdateTime(ut)
                                    }
                            }
                        }

                        val nonTransientErr = listOfNotNull(flowErr, sessErr, timerErr)
                            .firstOrNull { !isTransientNetworkMessage(it.message) }

                        if (nonTransientErr != null && flowRes.isFailure) {
                            syncError = nonTransientErr.message ?: "Sync could not complete"
                            isOfflineWaiting = false
                        } else {
                            syncError = null
                            isOfflineWaiting = false
                            lastSyncedLabel = "Synced"
                        }
                        isSyncing = false
                        return
                    }

                    isSyncing = false
                    isOfflineWaiting = true
                    syncError = null
                }

                suspend fun saveFocusRecord(record: FocusSessionRecord) {
                    val activeSession = session ?: return
                    sessions = OneHourRepository.dedupeFocusSessions(
                        listOf(record) + sessions.filterNot { it.id == record.id }
                    )
                    val idToken = authManager.getValidIdToken(activeSession).getOrNull() ?: return
                    repository.upsertFocusSession(activeSession, idToken, record)
                }

                fun markTaskStepDoneIfNeeded(stepId: String?, completedAtIso: String) {
                    if (stepId == null) return
                    val step = flow?.steps?.firstOrNull { it.id == stepId } ?: return
                    if (step.done) return
                    val today = repository.todayDateKey()
                    mutateFlow { cur ->
                        cur.copy(
                            steps = cur.steps.map { st ->
                                if (st.id == stepId) st.copy(done = true, completedAt = completedAtIso) else st
                            },
                            dayKey = today,
                        )
                    }
                }

                suspend fun handleNaturalTimerZero() {
                    val current = timer
                    if (current.completed && current.secondsLeft <= 0 && !current.running) return
                    val currentFlow = flow
                    val nowIso = Instant.now().toString()
                    val today = repository.todayDateKey()
                    val sid = current.sessionId ?: UUID.randomUUID().toString()
                    val nextPaused = current.pausedTasks.toMutableMap()
                    current.taskId?.let { nextPaused.remove(it) }

                    persistAndPushTimer(
                        current.copy(
                            active = true,
                            running = false,
                            paused = false,
                            completed = true,
                            secondsLeft = 0,
                            endTimeMs = null,
                            sessionId = sid,
                            pausedTasks = nextPaused,
                        )
                    )

                    markTaskStepDoneIfNeeded(current.taskId, nowIso)

                    val record = FocusSessionRecord(
                        id = sid,
                        taskId = current.taskId,
                        taskTitle = current.taskTitle,
                        flowId = current.flowId ?: currentFlow?.id,
                        mode = "oneHour",
                        durationMinutes = current.durationMinutes,
                        extendedMinutes = current.extendedMinutes,
                        totalMinutes = current.durationMinutes + current.extendedMinutes,
                        completedAt = nowIso,
                        dateKey = today,
                    )
                    saveFocusRecord(record)
                }

                suspend fun completeAndLogFocusSession(markStepDone: Boolean) {
                    val current = timer
                    val currentFlow = flow
                    val nowIso = Instant.now().toString()
                    val today = repository.todayDateKey()
                    val sid = current.sessionId ?: UUID.randomUUID().toString()

                    val plannedTotalSec = ((current.durationMinutes + current.extendedMinutes) * 60).coerceAtLeast(60)
                    val elapsedMinutes = ((plannedTotalSec - current.secondsLeft) / 60).coerceAtLeast(1)
                    val loggedTotal = if (current.secondsLeft == 0) {
                        current.durationMinutes + current.extendedMinutes
                    } else {
                        elapsedMinutes
                    }

                    val record = FocusSessionRecord(
                        id = sid,
                        taskId = current.taskId,
                        taskTitle = current.taskTitle,
                        flowId = current.flowId ?: currentFlow?.id,
                        mode = "oneHour",
                        durationMinutes = current.durationMinutes,
                        extendedMinutes = current.extendedMinutes,
                        totalMinutes = loggedTotal,
                        completedAt = nowIso,
                        dateKey = today,
                    )

                    val nextPaused = current.pausedTasks.toMutableMap()
                    current.taskId?.let { nextPaused.remove(it) }
                    persistAndPushTimer(
                        TimerUiState(
                            active = false,
                            running = false,
                            paused = false,
                            completed = false,
                            durationSeconds = 3600,
                            secondsLeft = 3600,
                            taskTitle = "1 Hr Deep Work",
                            pausedTasks = nextPaused,
                        )
                    )

                    if (markStepDone) {
                        markTaskStepDoneIfNeeded(current.taskId, nowIso)
                    }
                    saveFocusRecord(record)
                }

                suspend fun persistExtensionRecord(sid: String, addOrTotalExtMins: Int, isAbsoluteExt: Boolean) {
                    val existing = sessions.firstOrNull { it.id == sid }
                    val baseDur = existing?.durationMinutes ?: timer.durationMinutes
                    val nextExt = if (isAbsoluteExt) {
                        addOrTotalExtMins
                    } else {
                        (existing?.extendedMinutes ?: 0) + addOrTotalExtMins
                    }
                    val updatedRec = FocusSessionRecord(
                        id = sid,
                        taskId = timer.taskId,
                        taskTitle = timer.taskTitle,
                        flowId = timer.flowId ?: flow?.id,
                        mode = "oneHour",
                        durationMinutes = baseDur,
                        extendedMinutes = nextExt,
                        totalMinutes = baseDur + nextExt,
                        completedAt = existing?.completedAt ?: Instant.now().toString(),
                        dateKey = existing?.dateKey ?: repository.todayDateKey(),
                    )
                    saveFocusRecord(updatedRec)
                }

                // Watch local midnight (12:00 AM) and shift incomplete tasks to the next day with carried label
                LaunchedEffect(todayKey) {
                    val nowDt = LocalDateTime.now()
                    val nextMidnight = LocalDate.now().plusDays(1).atStartOfDay()
                    val waitMs = Duration.between(nowDt, nextMidnight).toMillis().coerceAtLeast(1_000L) + 400L
                    delay(waitMs)
                    val freshDay = repository.todayDateKey()
                    todayKey = freshDay
                    flow?.let { cur ->
                        val (rolled, changed) = OneHourRepository.rollOverIfNeeded(cur, freshDay)
                        if (changed) mutateFlow { rolled }
                    }
                }

                // Startup OTA check + Just-Updated celebration check
                LaunchedEffect(Unit) {
                    val prevCode = authManager.getLastLaunchedVersionCode()
                    if (prevCode in 1 until BuildConfig.VERSION_CODE) {
                        otaUiState = OtaUiState.JustUpdated(BuildConfig.VERSION_NAME)
                    }
                    authManager.setLastLaunchedVersionCode(BuildConfig.VERSION_CODE)
                    checkOtaUpdate(userInitiated = false)
                }

                // Fast silent background polling (every 3s for tasks + timer; verifies QR hash every ~15s)
                LaunchedEffect(session?.uid, session?.hashDigest) {
                    val active = session ?: return@LaunchedEffect
                    var tickCount = 0
                    syncAllFromCloud(active, verifyHash = true, silent = (flow != null))
                    while (true) {
                        delay(3_000L)
                        tickCount += 1
                        syncAllFromCloud(active, verifyHash = (tickCount % 5 == 0), silent = true)
                    }
                }

                // Resume / Pause lifecycle: foreground flag, pending alarm logs, cloud sync & OTA resume
                DisposableEffect(lifecycleOwner, session?.uid, session?.hashDigest) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                TimerAlarmScheduler.isAppInForeground = true
                                TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                runCatching { stopService(Intent(applicationContext, TimerOverlayService::class.java)) }
                                timerSettings = settingsStore.load()

                                val diskTimer = TimerPersistence.decode(authManager.loadTimerStateJson())
                                val pendingLog = TimerAlarmScheduler.consumePendingFirestoreLog(applicationContext)
                                if (diskTimer != timer || pendingLog != null) {
                                    timer = diskTimer
                                    if (pendingLog != null) {
                                        val (sid, completedIso) = pendingLog
                                        markTaskStepDoneIfNeeded(diskTimer.taskId, completedIso)
                                        scope.launch {
                                            val rec = FocusSessionRecord(
                                                id = sid,
                                                taskId = diskTimer.taskId,
                                                taskTitle = diskTimer.taskTitle,
                                                flowId = diskTimer.flowId ?: flow?.id,
                                                mode = "oneHour",
                                                durationMinutes = diskTimer.durationMinutes,
                                                extendedMinutes = diskTimer.extendedMinutes,
                                                totalMinutes = diskTimer.durationMinutes + diskTimer.extendedMinutes,
                                                completedAt = completedIso,
                                                dateKey = repository.todayDateKey(),
                                            )
                                            saveFocusRecord(rec)
                                        }
                                    }
                                    persistAndPushTimer(diskTimer)
                                }

                                val freshDay = repository.todayDateKey()
                                if (freshDay != todayKey) {
                                    todayKey = freshDay
                                    flow?.let { cur ->
                                        val (rolled, changed) = OneHourRepository.rollOverIfNeeded(cur, freshDay)
                                        if (changed) mutateFlow { rolled }
                                    }
                                }
                                val active = session
                                if (active != null) {
                                    scope.launch {
                                        syncAllFromCloud(active, verifyHash = true, silent = (flow != null))
                                    }
                                }
                                val pending = pendingInstallApk
                                if (pending != null && otaManager.canInstallPackages(applicationContext)) {
                                    triggerApkInstallOrPermission(pending.first, pending.second)
                                }
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                TimerAlarmScheduler.isAppInForeground = false
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        TimerAlarmScheduler.isAppInForeground = false
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Wall-clock 1-second timer ticker
                LaunchedEffect(timer.running, timer.endTimeMs) {
                    if (!timer.running || timer.endTimeMs == null) return@LaunchedEffect
                    while (true) {
                        val endMs = timer.endTimeMs ?: break
                        val left = ((endMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                        if (left <= 0) {
                            playCompletionFeedback()
                            handleNaturalTimerZero()
                            break
                        }
                        if (left != timer.secondsLeft) {
                            timer = timer.copy(secondsLeft = left)
                        }
                        delay(500L)
                    }
                }

                // Live sticky timer notification synced cleanly with running state
                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted && timer.running) {
                        TimerNotificationService.syncRunningNotification(
                            context = applicationContext,
                            running = true,
                            taskTitle = timer.taskTitle,
                            endTimeMs = timer.endTimeMs,
                            extendedMinutes = timer.extendedMinutes,
                        )
                    }
                }

                fun ensureNotificationPermissionIfNeeded() {
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !TimerNotificationService.hasNotificationPermission(applicationContext)
                    ) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                LaunchedEffect(timer.running, timer.endTimeMs, timer.taskTitle, timer.extendedMinutes) {
                    TimerNotificationService.syncRunningNotification(
                        context = applicationContext,
                        running = timer.running,
                        taskTitle = timer.taskTitle,
                        endTimeMs = timer.endTimeMs,
                        extendedMinutes = timer.extendedMinutes,
                    )
                    val endMs = timer.endTimeMs
                    if (timer.running && endMs != null && endMs > System.currentTimeMillis()) {
                        TimerAlarmScheduler.scheduleExactCompletion(
                            context = applicationContext,
                            endTimeMs = endMs,
                            taskTitle = timer.taskTitle,
                            totalMinutes = timer.durationMinutes + timer.extendedMinutes,
                            hasExtended = timer.hasExtended,
                        )
                    } else {
                        TimerAlarmScheduler.cancelCompletionAlarm(applicationContext)
                    }
                }

                val ringtonePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    if (result.resultCode == Activity.RESULT_OK) {
                        val data = result.data
                        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                        }
                        if (pickedUri != null) {
                            val title = runCatching {
                                RingtoneManager.getRingtone(applicationContext, pickedUri)?.getTitle(applicationContext)
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Phone Tone"
                            val next = timerSettings.copy(
                                selectedToneId = "device_custom",
                                customToneUri = pickedUri.toString(),
                                customToneTitle = title,
                            )
                            timerSettings = next
                            settingsStore.save(next)
                            CompletionToneManager.previewTone(applicationContext, "device_custom", pickedUri.toString())
                        }
                    }
                }

                val currentSession = session
                val versionLabel = "v${BuildConfig.VERSION_NAME}"
                if (currentSession == null) {
                    QrScanScreen(
                        isConnecting = pairingBusy,
                        errorMessage = pairingError,
                        appVersionLabel = versionLabel,
                        hasUpdateAvailable = availableUpdate != null,
                        onCheckUpdate = { checkOtaUpdate(userInitiated = true) },
                        onClearError = { pairingError = null },
                        onScannedOrPasted = { raw ->
                            if (pairingBusy) return@QrScanScreen
                            pairingBusy = true
                            pairingError = null
                            scope.launch {
                                val parsed = authManager.parsePairingInput(raw).getOrElse { err ->
                                    pairingBusy = false
                                    pairingError = err.message ?: "Invalid QR code."
                                    return@launch
                                }

                                val tokenRes = authManager.getValidIdToken(parsed, forceRefresh = true)
                                val idToken = tokenRes.getOrElse { err ->
                                    pairingBusy = false
                                    pairingError = "Firebase login failed: ${err.message ?: "try a fresh QR"}"
                                    return@launch
                                }

                                when (val verify = authManager.verifyRemoteHash(parsed, idToken)) {
                                    HashVerifyResult.Valid -> {
                                        authManager.saveSession(parsed)
                                        session = parsed
                                        pairingBusy = false
                                    }
                                    is HashVerifyResult.Revoked -> {
                                        pairingBusy = false
                                        pairingError = verify.reason
                                    }
                                    is HashVerifyResult.TransientError -> {
                                        pairingBusy = false
                                        pairingError = "Could not verify hash: ${verify.message}"
                                    }
                                }
                            }
                        },
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SeenColors.Canvas)
                            .statusBarsPadding(),
                    ) {
                        SeenSharedTopBar(
                            session = currentSession,
                            showSyncing = isSyncing || isOfflineWaiting || flow == null,
                            isOfflineWaiting = isOfflineWaiting,
                            syncError = syncError,
                            lastSyncedLabel = lastSyncedLabel,
                            appVersionLabel = versionLabel,
                            hasUpdateAvailable = availableUpdate != null,
                            onCheckUpdate = { checkOtaUpdate(userInitiated = true) },
                            onOpenSettings = { showSettingsDialog = true },
                            onRefreshSync = {
                                scope.launch { syncAllFromCloud(currentSession, verifyHash = true) }
                            },
                            onRequestUnlink = { showUnlinkDialog = true },
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            when (activeTab) {
                                AppTab.Focus -> OneHourDashboardScreen(
                                    session = currentSession,
                                    flow = flow,
                                    todayKey = todayKey,
                                    timer = timer,
                                    syncError = syncError,
                                    onAddTask = { title ->
                                        val clean = title.trim().take(120)
                                        val today = repository.todayDateKey()
                                        mutateFlow { f ->
                                            val catId = f.categories.firstOrNull()?.id ?: "cat-main"
                                            val newStep = OneHourStep(
                                                id = UUID.randomUUID().toString(),
                                                title = clean,
                                                done = false,
                                                categoryId = catId,
                                                dateKey = today,
                                                createdAt = Instant.now().toString(),
                                            )
                                            val updatedBank = (listOf(clean) + f.taskBank)
                                                .distinctBy { it.lowercase() }
                                                .take(150)
                                            f.copy(
                                                steps = f.steps + newStep,
                                                taskBank = updatedBank,
                                                dayKey = today,
                                            )
                                        }
                                    },
                                    onToggleTask = { target ->
                                        val today = repository.todayDateKey()
                                        val nextDone = !target.done
                                        val nextCompletedAt = if (nextDone) Instant.now().toString() else null
                                        if (nextDone && timer.pausedTasks.containsKey(target.id)) {
                                            persistAndPushTimer(timer.copy(pausedTasks = timer.pausedTasks - target.id))
                                        }
                                        mutateFlow { f ->
                                            f.copy(
                                                steps = f.steps.map {
                                                    if (it.id == target.id) it.copy(done = nextDone, completedAt = nextCompletedAt) else it
                                                },
                                                dayKey = today,
                                            )
                                        }
                                    },
                                    onDeleteTask = { target ->
                                        if (timer.taskId == target.id) {
                                            persistAndPushTimer(TimerUiState(pausedTasks = timer.pausedTasks - target.id))
                                        } else if (timer.pausedTasks.containsKey(target.id)) {
                                            persistAndPushTimer(timer.copy(pausedTasks = timer.pausedTasks - target.id))
                                        }
                                        mutateFlow { f ->
                                            f.copy(steps = f.steps.filterNot { it.id == target.id })
                                        }
                                    },
                                    onRemoveSuggestion = { title ->
                                        val targetLower = title.trim().lowercase()
                                        mutateFlow { f ->
                                            f.copy(taskBank = f.taskBank.filterNot { it.trim().lowercase() == targetLower })
                                        }
                                    },
                                    onClearTodaySteps = {
                                        val today = repository.todayDateKey()
                                        persistAndPushTimer(TimerUiState())
                                        mutateFlow { f ->
                                            val nextBank = (f.steps.map { it.title } + f.taskBank)
                                                .distinctBy { it.trim().lowercase() }
                                                .take(150)
                                            f.copy(
                                                steps = emptyList(),
                                                taskBank = nextBank,
                                                dayKey = today,
                                            )
                                        }
                                    },
                                    onStartTaskTimer = { step ->
                                        CompletionToneManager.stopAll()
                                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                        val current = timer
                                        val updatedPaused = current.pausedTasks.toMutableMap()
                                        val prevTaskId = current.taskId
                                        if (
                                            prevTaskId != null &&
                                            prevTaskId != step.id &&
                                            (current.running || current.paused || current.active) &&
                                            current.secondsLeft > 0
                                        ) {
                                            updatedPaused[prevTaskId] = PausedTaskTimer(
                                                taskId = prevTaskId,
                                                taskTitle = current.taskTitle,
                                                secondsLeft = current.secondsLeft,
                                                durationSeconds = current.durationSeconds,
                                                mode = current.mode,
                                                flowId = current.flowId,
                                                extendedMinutes = current.extendedMinutes,
                                            )
                                        }

                                        val saved = updatedPaused.remove(step.id)
                                        val resumeSecs = saved?.secondsLeft ?: 3600
                                        val resumeDurSec = saved?.durationSeconds ?: 3600
                                        val endMs = System.currentTimeMillis() + resumeSecs * 1000L

                                        ensureNotificationPermissionIfNeeded()
                                        persistAndPushTimer(
                                            TimerUiState(
                                                active = true,
                                                running = true,
                                                paused = false,
                                                completed = false,
                                                mode = saved?.mode ?: "oneHour",
                                                durationSeconds = resumeDurSec,
                                                extendedMinutes = saved?.extendedMinutes ?: 0,
                                                hasExtended = (saved?.extendedMinutes ?: 0) > 0,
                                                secondsLeft = resumeSecs,
                                                endTimeMs = endMs,
                                                taskId = step.id,
                                                taskTitle = step.title,
                                                flowId = flow?.id,
                                                pausedTasks = updatedPaused,
                                            )
                                        )
                                    },
                                    onDialMinutesChange = { mins ->
                                        val clamped = mins.coerceIn(1, 60)
                                        if (!timer.running) {
                                            val isExtensionEligible = timer.completed ||
                                                timer.sessionId != null ||
                                                (timer.active && timer.secondsLeft <= 0)
                                            when {
                                                isExtensionEligible && timer.hasExtended -> {
                                                    showMotivationDialog = true
                                                }
                                                isExtensionEligible -> {
                                                    // Dialing after a finished session stages Extended Mode while preserving base duration & sessionId
                                                    persistAndPushTimer(
                                                        timer.copy(
                                                            active = true,
                                                            running = false,
                                                            paused = true,
                                                            completed = false,
                                                            extendedMinutes = clamped,
                                                            hasExtended = false,
                                                            secondsLeft = clamped * 60,
                                                            endTimeMs = null,
                                                        ),
                                                        debounceMs = 250L,
                                                    )
                                                }
                                                timer.paused && timer.extendedMinutes > 0 -> {
                                                    // Adjusting dial while paused inside an active extension keeps base session intact
                                                    persistAndPushTimer(
                                                        timer.copy(
                                                            extendedMinutes = clamped,
                                                            secondsLeft = clamped * 60,
                                                            endTimeMs = null,
                                                        ),
                                                        debounceMs = 250L,
                                                    )
                                                }
                                                else -> {
                                                    persistAndPushTimer(
                                                        timer.copy(
                                                            durationSeconds = clamped * 60,
                                                            secondsLeft = clamped * 60,
                                                            extendedMinutes = 0,
                                                            hasExtended = false,
                                                            sessionId = null,
                                                            completed = false,
                                                            paused = false,
                                                        ),
                                                        debounceMs = 250L,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onDialLockedAttempt = {
                                        showMotivationDialog = true
                                    },
                                    onTimerStartOrResume = {
                                        CompletionToneManager.stopAll()
                                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                        ensureNotificationPermissionIfNeeded()
                                        val secs = timer.secondsLeft.coerceAtLeast(60)
                                        val startingDialExtension = !timer.hasExtended &&
                                            timer.extendedMinutes > 0 &&
                                            timer.sessionId != null
                                        val sid = timer.sessionId
                                        persistAndPushTimer(
                                            timer.copy(
                                                active = true,
                                                running = true,
                                                paused = false,
                                                completed = false,
                                                hasExtended = timer.hasExtended || startingDialExtension,
                                                secondsLeft = secs,
                                                endTimeMs = System.currentTimeMillis() + secs * 1000L,
                                                flowId = timer.flowId ?: flow?.id,
                                            )
                                        )
                                        if (startingDialExtension && sid != null) {
                                            val extMins = timer.extendedMinutes
                                            scope.launch {
                                                persistExtensionRecord(
                                                    sid = sid,
                                                    addOrTotalExtMins = extMins,
                                                    isAbsoluteExt = true,
                                                )
                                            }
                                        }
                                    },
                                    onTimerPause = {
                                        val updatedPaused = timer.pausedTasks.toMutableMap()
                                        val exactLeft = if (timer.running && timer.endTimeMs != null) {
                                            ((timer.endTimeMs!! - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(1)
                                        } else {
                                            timer.secondsLeft
                                        }
                                        timer.taskId?.let { tid ->
                                            updatedPaused[tid] = PausedTaskTimer(
                                                taskId = tid,
                                                taskTitle = timer.taskTitle,
                                                secondsLeft = exactLeft,
                                                durationSeconds = timer.durationSeconds,
                                                mode = timer.mode,
                                                flowId = timer.flowId,
                                                extendedMinutes = timer.extendedMinutes,
                                            )
                                        }
                                        persistAndPushTimer(
                                            timer.copy(
                                                active = true,
                                                running = false,
                                                paused = true,
                                                secondsLeft = exactLeft,
                                                endTimeMs = null,
                                                pausedTasks = updatedPaused,
                                            )
                                        )
                                    },
                                    onTimerReset = {
                                        CompletionToneManager.stopAll()
                                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                        val updatedPaused = timer.pausedTasks.toMutableMap()
                                        timer.taskId?.let { updatedPaused.remove(it) }
                                        persistAndPushTimer(
                                            TimerUiState(
                                                active = false,
                                                running = false,
                                                paused = false,
                                                completed = false,
                                                durationSeconds = 3600,
                                                secondsLeft = 3600,
                                                taskId = timer.taskId,
                                                taskTitle = timer.taskTitle,
                                                flowId = timer.flowId,
                                                pausedTasks = updatedPaused,
                                            )
                                        )
                                    },
                                    onTimerExtendMinutes = { addMins ->
                                        if (timer.hasExtended) {
                                            showMotivationDialog = true
                                        } else {
                                            CompletionToneManager.stopAll()
                                            TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                            ensureNotificationPermissionIfNeeded()
                                            val mins = addMins.coerceIn(1, 60)
                                            val nextSecs = timer.secondsLeft.coerceAtLeast(0) + mins * 60
                                            val nextExtended = timer.extendedMinutes + mins
                                            val nextEnd = System.currentTimeMillis() + nextSecs * 1000L
                                            val sid = timer.sessionId
                                            persistAndPushTimer(
                                                timer.copy(
                                                    active = true,
                                                    running = true,
                                                    paused = false,
                                                    completed = false,
                                                    extendedMinutes = nextExtended,
                                                    hasExtended = true,
                                                    secondsLeft = nextSecs,
                                                    endTimeMs = nextEnd,
                                                )
                                            )
                                            if (sid != null) {
                                                scope.launch {
                                                    persistExtensionRecord(
                                                        sid = sid,
                                                        addOrTotalExtMins = mins,
                                                        isAbsoluteExt = false,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onTimerCompleteAndLog = {
                                        CompletionToneManager.stopAll()
                                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                                        scope.launch { completeAndLogFocusSession(markStepDone = true) }
                                    },
                                )

                                AppTab.Logs -> LogsScreen(
                                    session = currentSession,
                                    flow = flow,
                                    todayKey = todayKey,
                                    sessions = sessions,
                                )

                                AppTab.Analytics -> AnalyticsScreen(
                                    session = currentSession,
                                    flow = flow,
                                    todayKey = todayKey,
                                    sessions = sessions,
                                )
                            }
                        }

                        HorizontalDivider(color = SeenColors.Hairline, thickness = 1.dp)
                        NavigationBar(
                            containerColor = SeenColors.SurfaceSoft,
                            tonalElevation = 0.dp,
                            modifier = Modifier.navigationBarsPadding(),
                        ) {
                            NavigationBarItem(
                                selected = activeTab == AppTab.Focus,
                                onClick = { activeTab = AppTab.Focus },
                                icon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                label = { Text("Focus", fontWeight = FontWeight.Medium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SeenColors.PrimaryActive,
                                    selectedTextColor = SeenColors.Ink,
                                    indicatorColor = Color(0xFFFFE7DB),
                                    unselectedIconColor = SeenColors.Muted,
                                    unselectedTextColor = SeenColors.Muted,
                                ),
                            )
                            NavigationBarItem(
                                selected = activeTab == AppTab.Logs,
                                onClick = { activeTab = AppTab.Logs },
                                icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                label = { Text("Logs", fontWeight = FontWeight.Medium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SeenColors.PrimaryActive,
                                    selectedTextColor = SeenColors.Ink,
                                    indicatorColor = Color(0xFFFFE7DB),
                                    unselectedIconColor = SeenColors.Muted,
                                    unselectedTextColor = SeenColors.Muted,
                                ),
                            )
                            NavigationBarItem(
                                selected = activeTab == AppTab.Analytics,
                                onClick = { activeTab = AppTab.Analytics },
                                icon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                                label = { Text("Analytics", fontWeight = FontWeight.Medium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SeenColors.PrimaryActive,
                                    selectedTextColor = SeenColors.Ink,
                                    indicatorColor = Color(0xFFFFE7DB),
                                    unselectedIconColor = SeenColors.Muted,
                                    unselectedTextColor = SeenColors.Muted,
                                ),
                            )
                        }
                    }
                }

                if (showUnlinkDialog) {
                    AlertDialog(
                        onDismissRequest = { showUnlinkDialog = false },
                        title = { Text("Unlink SeenTasks Account?") },
                        text = { Text("You will return to the Scan QR screen. You can scan a new QR from desktop Sep 1 hr anytime.") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showUnlinkDialog = false
                                    authManager.clearSession()
                                    session = null
                                    flow = null
                                    sessions = emptyList()
                                    pairingError = null
                                }
                            ) {
                                Text("Unlink", color = SeenColors.Error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showUnlinkDialog = false }) {
                                Text("Cancel")
                            }
                        },
                    )
                }

                if (showMotivationDialog) {
                    FocusMotivationDialog(onDismiss = { showMotivationDialog = false })
                }

                if (showSettingsDialog) {
                    TimerSettingsDialog(
                        state = timerSettings,
                        onUpdateState = { next ->
                            timerSettings = next
                            settingsStore.save(next)
                        },
                        onPickDeviceTone = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                                    RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM,
                                )
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Completion Tune")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                val curUri = timerSettings.customToneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, curUri)
                            }
                            ringtonePickerLauncher.launch(intent)
                        },
                        onDismiss = { showSettingsDialog = false },
                    )
                }

                OtaUpdateDialog(
                    state = otaUiState,
                    onDismiss = { otaUiState = OtaUiState.Hidden },
                    onFetchLive = { checkOtaUpdate(userInitiated = true) },
                    onStartDownload = { info -> startOtaDownload(info) },
                    onOpenPermissionSettings = { otaManager.openInstallPermissionSettings(applicationContext) },
                    onInstallApk = { info, apkFile -> triggerApkInstallOrPermission(info, apkFile) },
                    onRestartApp = { otaManager.restartApp(this@MainActivity) },
                )
            }
        }
    }
}

@Composable
private fun SeenSharedTopBar(
    session: PairedSession,
    showSyncing: Boolean,
    isOfflineWaiting: Boolean,
    syncError: String?,
    lastSyncedLabel: String,
    appVersionLabel: String,
    hasUpdateAvailable: Boolean,
    onCheckUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshSync: () -> Unit,
    onRequestUnlink: () -> Unit,
) {
    val badgeBg = when {
        syncError != null -> SeenColors.ErrorBg
        showSyncing -> Color(0xFFFFF5E8)
        else -> SeenColors.SuccessBg
    }
    val badgeDot = when {
        syncError != null -> SeenColors.Error
        showSyncing -> SeenColors.Amber
        else -> SeenColors.Success
    }
    val badgeText = when {
        syncError != null -> "Sync issue"
        isOfflineWaiting -> "Connecting…"
        showSyncing -> "Syncing…"
        else -> lastSyncedLabel
    }
    val badgeTextColor = when {
        syncError != null -> SeenColors.Error
        showSyncing -> Color(0xFF9A5518)
        else -> SeenColors.SuccessText
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SeenColors.Canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Seen 1hr",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Serif,
                        color = SeenColors.Ink,
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeDot)
                    )
                    if (showSyncing || syncError != null || isOfflineWaiting) {
                        Text(
                            text = badgeText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = badgeTextColor,
                        )
                    }
                }
                Text(
                    text = session.email.ifBlank { session.displayName.ifBlank { "Firebase Paired" } },
                    fontSize = 11.sp,
                    color = SeenColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Settings & Completion Tune",
                        tint = SeenColors.Ink,
                    )
                }
                IconButton(onClick = onCheckUpdate) {
                    Box {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = "Check app updates ($appVersionLabel)",
                            tint = if (hasUpdateAvailable) SeenColors.PrimaryActive else SeenColors.Muted,
                        )
                        if (hasUpdateAvailable) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(SeenColors.Primary)
                            )
                        }
                    }
                }
                IconButton(onClick = onRefreshSync) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh sync",
                        tint = SeenColors.Ink,
                    )
                }
                IconButton(onClick = onRequestUnlink) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = "Unlink QR account",
                        tint = SeenColors.Muted,
                    )
                }
            }
        }
        HorizontalDivider(color = SeenColors.Hairline, thickness = 1.dp)
    }
}
