package com.arigatolabs.seen1hr

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.arigatolabs.seen1hr.data.GoogleAuthCallback
import com.arigatolabs.seen1hr.data.HashVerifyResult
import com.arigatolabs.seen1hr.data.OfflineFlowMutation
import com.arigatolabs.seen1hr.data.OfflineStore
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourRepository
import com.arigatolabs.seen1hr.data.OneHourStep
import com.arigatolabs.seen1hr.data.OtaReleaseInfo
import com.arigatolabs.seen1hr.data.OtaUiState
import com.arigatolabs.seen1hr.data.OtaUpdateManager
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.PausedTaskTimer
import com.arigatolabs.seen1hr.data.RemoteLiveTimer
import com.arigatolabs.seen1hr.data.StandaloneProfile
import com.arigatolabs.seen1hr.data.TimerPersistence
import com.arigatolabs.seen1hr.data.TimerSettingsStore
import com.arigatolabs.seen1hr.data.TimerUiState
import com.arigatolabs.seen1hr.ui.AlarmsScreen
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
    Alarms("Alarms"),
    Logs("Logs"),
    Analytics("Analytics"),
}

class MainActivity : ComponentActivity() {
    private var googleSignInEvent by mutableStateOf<GoogleAuthCallback?>(null)

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "seen1hr" && data.host == "auth") {
            val email = data.getQueryParameter("email")?.trim().orEmpty()
            val name = data.getQueryParameter("name")?.trim().orEmpty()
            if (email.isNotBlank() || name.isNotBlank()) {
                googleSignInEvent = GoogleAuthCallback(
                    id = System.currentTimeMillis(),
                    name = name,
                    email = email,
                )
                setIntent(Intent())
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleDeepLinkIntent(intent)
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

                val offlineStore = remember { OfflineStore(applicationContext) }
                var savedSyncSession by remember { mutableStateOf(authManager.loadSession()) }
                var isStandaloneActive by remember { mutableStateOf(offlineStore.isStandaloneMode()) }
                var standaloneProfile by remember { mutableStateOf(offlineStore.loadStandaloneProfile()) }
                var showLandingChooser by remember { mutableStateOf(false) }

                val session: PairedSession? = if (!isStandaloneActive && !showLandingChooser) savedSyncSession else null
                val activeScopeKey: String? = when {
                    isStandaloneActive && !showLandingChooser -> offlineStore.scopeForStandalone()
                    session != null -> offlineStore.scopeForSync(session.uid)
                    else -> null
                }

                var pairingBusy by remember { mutableStateOf(false) }
                var pairingError by remember { mutableStateOf<String?>(null) }

                var activeTab by remember { mutableStateOf(AppTab.Focus) }
                var showUnlinkDialog by remember { mutableStateOf(false) }

                var todayKey by remember { mutableStateOf(repository.todayDateKey()) }
                var flow by remember {
                    mutableStateOf(
                        activeScopeKey?.let { key ->
                            offlineStore.loadCachedFlow(key)?.let { cached ->
                                OneHourRepository.rollOverIfNeeded(cached, todayKey).first
                            } ?: if (isStandaloneActive) OfflineStore.createEmptyFlow(todayKey) else null
                        }
                    )
                }
                var sessions by remember {
                    mutableStateOf(activeScopeKey?.let { offlineStore.loadCachedSessions(it) } ?: emptyList())
                }
                var pendingOutboxCount by remember {
                    mutableIntStateOf(activeScopeKey?.let { offlineStore.pendingOutboxCount(it) } ?: 0)
                }
                var isSyncing by remember { mutableStateOf(session != null && flow == null) }
                var isOfflineWaiting by remember { mutableStateOf(false) }
                var syncError by remember { mutableStateOf<String?>(null) }
                var lastSyncedLabel by remember { mutableStateOf("Synced") }
                var timer by remember { mutableStateOf(TimerPersistence.decode(authManager.loadTimerStateJson())) }

                val flowWriteMutex = remember { Mutex() }
                val syncMutex = remember { Mutex() }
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

                fun refreshOutboxCount(scopeKey: String? = activeScopeKey) {
                    pendingOutboxCount = if (!isStandaloneActive && scopeKey != null) {
                        offlineStore.pendingOutboxCount(scopeKey)
                    } else {
                        0
                    }
                }

                fun persistTimerLocal(next: TimerUiState) {
                    timer = next
                    val encoded = TimerPersistence.encode(next)
                    authManager.saveTimerStateJson(encoded)
                    activeScopeKey?.let { offlineStore.saveScopedTimerJson(it, encoded) }
                }

                fun persistAndPushTimer(next: TimerUiState, debounceMs: Long = 0L) {
                    persistTimerLocal(next)
                    val activeSession = session ?: return
                    val scopeKey = offlineStore.scopeForSync(activeSession.uid)
                    offlineStore.setTimerSyncDirty(scopeKey, true)
                    refreshOutboxCount(scopeKey)
                    timerPushJob?.cancel()
                    timerPushJob = scope.launch {
                        if (debounceMs > 0L) delay(debounceMs)
                        val idToken = authManager.getValidIdToken(activeSession).getOrNull() ?: return@launch
                        repository.pushLiveTimer(activeSession, idToken, clientId, next)
                            .onSuccess { updateTime ->
                                offlineStore.setTimerSyncDirty(scopeKey, false)
                                refreshOutboxCount(scopeKey)
                                if (updateTime.isNotBlank()) {
                                    authManager.setLastRemoteTimerUpdateTime(updateTime)
                                }
                            }
                    }
                }

                fun applyRemoteLiveTimerIfNewer(remote: RemoteLiveTimer) {
                    val computedLeft = if (remote.running && remote.targetEndTime != null && remote.targetEndTime > 0L) {
                        ((remote.targetEndTime - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                    } else {
                        remote.secondsLeft
                    }

                    val nextRunning = remote.running && computedLeft > 0
                    val nextCompleted = !nextRunning && (computedLeft <= 0 || remote.autoCompleted)
                    val nextPausedFlag = !nextRunning && !nextCompleted &&
                        (remote.active || (remote.taskId != null && computedLeft < remote.durationSeconds))
                    val nextActive = remote.active || nextRunning || nextPausedFlag

                    val localAlreadyMatches =
                        timer.running == nextRunning &&
                        timer.active == nextActive &&
                        timer.paused == nextPausedFlag &&
                        timer.completed == nextCompleted &&
                        timer.taskId == remote.taskId &&
                        timer.durationSeconds == remote.durationSeconds &&
                        timer.extendedMinutes == remote.extendedMinutes &&
                        timer.pausedTasks == remote.pausedTasks &&
                        kotlin.math.abs(timer.secondsLeft - computedLeft) <= 2

                    val isLocalIdle = !timer.running && !timer.active && !timer.paused && timer.pausedTasks.isEmpty()
                    val remoteHasState = nextRunning || nextPausedFlag || remote.pausedTasks.isNotEmpty() || nextActive
                    val lastSeen = authManager.getLastRemoteTimerUpdateTime()

                    if (remote.sourceClientId == clientId && (localAlreadyMatches || !isLocalIdle || !remoteHasState)) return
                    if (remote.updateTime.isNotBlank() && remote.updateTime == lastSeen && !(isLocalIdle && remoteHasState)) return
                    if (localAlreadyMatches) {
                        if (remote.updateTime.isNotBlank()) authManager.setLastRemoteTimerUpdateTime(remote.updateTime)
                        return
                    }

                    val updated = TimerUiState(
                        active = nextActive,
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

                suspend fun flushPendingSessions(activeSession: PairedSession, idToken: String, scopeKey: String) {
                    val pending = offlineStore.loadPendingSessions(scopeKey)
                    for (rec in pending) {
                        val res = repository.upsertFocusSession(activeSession, idToken, rec)
                        if (res.isSuccess) {
                            offlineStore.removePendingSession(scopeKey, rec.id)
                        }
                    }
                    refreshOutboxCount(scopeKey)
                }

                suspend fun pushLatestFlowUnderLock(hadQueuedBacklog: Boolean = false) {
                    val activeSession = session ?: return
                    val scopeKey = offlineStore.scopeForSync(activeSession.uid)
                    var targetFlow = flow ?: return
                    val idToken = authManager.getValidIdToken(activeSession).getOrElse { err ->
                        if (isTransientNetworkMessage(err.message)) {
                            isOfflineWaiting = true
                        } else {
                            syncError = "Saved locally; retry sync: ${err.message}"
                        }
                        return
                    }

                    // When flushing offline backlog, fetch latest cloud flow first so desktop edits are preserved
                    val pendingOps = offlineStore.loadFlowMutations(scopeKey)
                    val flushedOpsCount = pendingOps.size
                    if (hadQueuedBacklog && pendingOps.isNotEmpty()) {
                        val remoteRes = repository.fetchOrCreateOneHourFlow(activeSession, idToken)
                        remoteRes.onSuccess { remoteFlow ->
                            val merged = offlineStore.applyMutationsToFlow(remoteFlow, pendingOps)
                            val rolled = OneHourRepository.rollOverIfNeeded(merged, repository.todayDateKey()).first
                            targetFlow = rolled
                            flow = rolled
                            offlineStore.saveCachedFlow(scopeKey, rolled)
                        }.onFailure { err ->
                            if (isTransientNetworkMessage(err.message)) {
                                isOfflineWaiting = true
                                return
                            }
                        }
                    }

                    repository.saveOneHourStepsAndBank(activeSession, idToken, targetFlow)
                        .onSuccess {
                            offlineStore.consumeFlowMutationsPrefix(scopeKey, flushedOpsCount)
                            refreshOutboxCount(scopeKey)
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

                fun mutateFlow(
                    outboxOp: OfflineFlowMutation? = null,
                    transform: (OneHourFlow) -> OneHourFlow,
                ) {
                    val current = flow ?: return
                    val updated = transform(current)
                    flow = updated
                    activeScopeKey?.let { offlineStore.saveCachedFlow(it, updated) }
                    if (isStandaloneActive || session == null) return

                    val activeSession = session ?: return
                    val scopeKey = offlineStore.scopeForSync(activeSession.uid)
                    val hadBacklog = offlineStore.loadFlowMutations(scopeKey).isNotEmpty()
                    if (outboxOp != null) {
                        offlineStore.enqueueFlowMutation(scopeKey, outboxOp)
                        refreshOutboxCount(scopeKey)
                    }
                    flowMutationVersion += 1L
                    lastFlowMutationMs = System.currentTimeMillis()
                    scope.launch {
                        flowWriteMutex.withLock {
                            pushLatestFlowUnderLock(hadQueuedBacklog = hadBacklog)
                        }
                    }
                }

                suspend fun syncAllFromCloud(
                    currentSession: PairedSession,
                    verifyHash: Boolean = true,
                    silent: Boolean = false,
                ) {
                    if (isStandaloneActive || showLandingChooser || session?.uid != currentSession.uid) return
                    if (!syncMutex.tryLock()) return
                    try {
                    val scopeKey = offlineStore.scopeForSync(currentSession.uid)
                    if (!silent && flow == null) {
                        isSyncing = true
                    }
                    syncError = null

                    val retryDelaysMs = longArrayOf(0L, 1_100L, 2_000L)
                    for (attempt in retryDelaysMs.indices) {
                        if (retryDelaysMs[attempt] > 0L) {
                            delay(retryDelaysMs[attempt])
                        }
                        if (isStandaloneActive || showLandingChooser || session?.uid != currentSession.uid) return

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
                                    savedSyncSession = null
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

                        flushPendingSessions(currentSession, idToken, scopeKey)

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

                        // Merge any offline outbox mutations safely onto remote flow, else apply fresh remote snapshot
                        flowRes.onSuccess { fetched ->
                            val freshDay = repository.todayDateKey()
                            if (freshDay != todayKey) todayKey = freshDay

                            val pendingOps = offlineStore.loadFlowMutations(scopeKey)
                            if (pendingOps.isNotEmpty()) {
                                flowWriteMutex.withLock {
                                    val latestOps = offlineStore.loadFlowMutations(scopeKey)
                                    val merged = offlineStore.applyMutationsToFlow(fetched, latestOps)
                                    val (rolledMerged, _) = OneHourRepository.rollOverIfNeeded(merged, freshDay)
                                    flow = rolledMerged
                                    offlineStore.saveCachedFlow(scopeKey, rolledMerged)
                                    flowMutationVersion += 1L
                                    lastFlowMutationMs = System.currentTimeMillis()
                                    repository.saveOneHourStepsAndBank(currentSession, idToken, rolledMerged)
                                        .onSuccess {
                                            offlineStore.consumeFlowMutationsPrefix(scopeKey, latestOps.size)
                                            refreshOutboxCount(scopeKey)
                                        }
                                }
                            } else {
                                val (rolled, rolledChanged) = OneHourRepository.rollOverIfNeeded(fetched, freshDay)
                                val cooldownOver = System.currentTimeMillis() - lastFlowMutationMs >= 2_500L
                                if (!flowWriteMutex.isLocked && flowMutationVersion == versionBeforeFetch && (flow == null || cooldownOver)) {
                                    flow = rolled
                                    offlineStore.saveCachedFlow(scopeKey, rolled)
                                    if (rolledChanged) {
                                        flowMutationVersion += 1L
                                        lastFlowMutationMs = System.currentTimeMillis()
                                        scope.launch {
                                            flowWriteMutex.withLock {
                                                pushLatestFlowUnderLock(hadQueuedBacklog = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        sessRes.onSuccess { fetchedList ->
                            val stillPending = offlineStore.loadPendingSessions(scopeKey)
                            val combined = OneHourRepository.dedupeFocusSessions(stillPending + fetchedList)
                            sessions = combined
                            offlineStore.saveCachedSessions(scopeKey, combined)
                        }

                        liveTimerRes.onSuccess { remoteTimer ->
                            if (offlineStore.isTimerSyncDirty(scopeKey)) {
                                repository.pushLiveTimer(currentSession, idToken, clientId, timer)
                                    .onSuccess { ut ->
                                        offlineStore.setTimerSyncDirty(scopeKey, false)
                                        refreshOutboxCount(scopeKey)
                                        if (ut.isNotBlank()) authManager.setLastRemoteTimerUpdateTime(ut)
                                    }
                            } else if (remoteTimer != null) {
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
                        refreshOutboxCount(scopeKey)
                        isSyncing = false
                        return
                    }

                    // Ensure even brand-new offline sync launches can create & work on a queue locally
                    if (flow == null) {
                        val fallback = OfflineStore.createEmptyFlow(repository.todayDateKey())
                        flow = fallback
                        offlineStore.saveCachedFlow(scopeKey, fallback)
                    }
                    isSyncing = false
                    isOfflineWaiting = true
                    syncError = null
                    refreshOutboxCount(scopeKey)
                    } finally {
                        syncMutex.unlock()
                    }
                }

                suspend fun saveFocusRecord(record: FocusSessionRecord) {
                    val scopeKey = activeScopeKey ?: return
                    val updated = OneHourRepository.dedupeFocusSessions(
                        listOf(record) + sessions.filterNot { it.id == record.id }
                    )
                    sessions = updated
                    offlineStore.saveCachedSessions(scopeKey, updated)
                    if (isStandaloneActive) return

                    val activeSession = session ?: return
                    offlineStore.enqueueSessionUpsert(scopeKey, record)
                    refreshOutboxCount(scopeKey)
                    val idToken = authManager.getValidIdToken(activeSession).getOrNull() ?: return
                    repository.upsertFocusSession(activeSession, idToken, record)
                        .onSuccess {
                            offlineStore.removePendingSession(scopeKey, record.id)
                            refreshOutboxCount(scopeKey)
                        }
                }

                fun markTaskStepDoneIfNeeded(stepId: String?, completedAtIso: String) {
                    if (stepId == null) return
                    val step = flow?.steps?.firstOrNull { it.id == stepId } ?: return
                    if (step.done) return
                    val today = repository.todayDateKey()
                    mutateFlow(OfflineFlowMutation.ToggleStep(stepId, true, completedAtIso)) { cur ->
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
                        if (changed) {
                            mutateFlow(OfflineFlowMutation.RolloverDay(freshDay)) { rolled }
                        }
                    }
                }

                // Connectivity observer: silently flush offline backlog the moment internet returns
                DisposableEffect(session?.uid, isStandaloneActive, showLandingChooser) {
                    val active = session
                    if (active == null || isStandaloneActive || showLandingChooser) {
                        onDispose { }
                    } else {
                        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                        val callback = object : ConnectivityManager.NetworkCallback() {
                            override fun onAvailable(network: Network) {
                                scope.launch {
                                    syncAllFromCloud(active, verifyHash = false, silent = true)
                                }
                            }
                        }
                        val req = NetworkRequest.Builder()
                            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            .build()
                        runCatching { cm?.registerNetworkCallback(req, callback) }
                        onDispose {
                            runCatching { cm?.unregisterNetworkCallback(callback) }
                        }
                    }
                }

                // Startup OTA check + Alarm reschedule + Just-Updated celebration check
                LaunchedEffect(Unit) {
                    StandaloneAlarmScheduler.rescheduleAll(applicationContext)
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
                                val backgroundCompleted = diskTimer.completed && !timer.completed
                                val backgroundSessionChanged = diskTimer.sessionId != timer.sessionId &&
                                    (!diskTimer.running || diskTimer.endTimeMs != timer.endTimeMs)
                                if (pendingLog != null || backgroundCompleted || backgroundSessionChanged) {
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
                                        if (changed) {
                                            mutateFlow(OfflineFlowMutation.RolloverDay(freshDay)) { rolled }
                                        }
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

                var pendingAlarmRingtoneCallback by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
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
                            val alarmCb = pendingAlarmRingtoneCallback
                            if (alarmCb != null) {
                                pendingAlarmRingtoneCallback = null
                                alarmCb(pickedUri.toString(), title)
                            } else {
                                val next = timerSettings.copy(
                                    selectedToneId = "device_custom",
                                    customToneUri = pickedUri.toString(),
                                    customToneTitle = title,
                                )
                                timerSettings = next
                                settingsStore.save(next)
                                CompletionToneManager.previewTone(applicationContext, "device_custom", pickedUri.toString())
                            }
                        } else {
                            pendingAlarmRingtoneCallback = null
                        }
                    } else {
                        pendingAlarmRingtoneCallback = null
                    }
                }

                fun switchIntoScope(scopeKey: String, standalone: Boolean) {
                    val dayNow = repository.todayDateKey()
                    todayKey = dayNow
                    val cachedFlow = offlineStore.loadCachedFlow(scopeKey)?.let {
                        OneHourRepository.rollOverIfNeeded(it, dayNow).first
                    } ?: if (standalone) OfflineStore.createEmptyFlow(dayNow) else null
                    flow = cachedFlow
                    sessions = offlineStore.loadCachedSessions(scopeKey)
                    val scopedTimer = TimerPersistence.decode(offlineStore.loadScopedTimerJson(scopeKey))
                    timer = scopedTimer
                    authManager.saveTimerStateJson(TimerPersistence.encode(scopedTimer))
                    if (!standalone) {
                        authManager.setLastRemoteTimerUpdateTime("")
                        val isTimerIdle = !scopedTimer.running && !scopedTimer.active &&
                            !scopedTimer.paused && scopedTimer.pausedTasks.isEmpty()
                        if (isTimerIdle) {
                            offlineStore.setTimerSyncDirty(scopeKey, false)
                        }
                    }
                    isOfflineWaiting = false
                    syncError = null
                    isSyncing = !standalone && cachedFlow == null
                    refreshOutboxCount(scopeKey)
                }

                val activeDisplaySession: PairedSession? = when {
                    isStandaloneActive && !showLandingChooser -> PairedSession(
                        uid = "local",
                        email = standaloneProfile?.identifier ?: "Offline on Phone",
                        displayName = standaloneProfile?.displayName ?: "Local Focus",
                        pairingHash = "",
                        hashDigest = "",
                        refreshToken = "",
                        apiKey = "",
                        projectId = "",
                        siteUrl = "https://seen-tasks.vercel.app",
                    )
                    !showLandingChooser -> session
                    else -> null
                }
                LaunchedEffect(googleSignInEvent?.id) {
                    if (googleSignInEvent != null) {
                        showLandingChooser = true
                    }
                }
                val versionLabel = "v${BuildConfig.VERSION_NAME}"
                if (activeDisplaySession == null) {
                    QrScanScreen(
                        isConnecting = pairingBusy,
                        errorMessage = pairingError,
                        appVersionLabel = versionLabel,
                        hasUpdateAvailable = availableUpdate != null,
                        savedSyncSession = savedSyncSession,
                        savedStandaloneProfile = standaloneProfile,
                        googleAuthCallback = googleSignInEvent,
                        onConsumeGoogleAuth = { googleSignInEvent = null },
                        onCheckUpdate = { checkOtaUpdate(userInitiated = true) },
                        onClearError = { pairingError = null },
                        onResumeSyncSession = {
                            val saved = savedSyncSession ?: return@QrScanScreen
                            offlineStore.setStandaloneMode(false)
                            isStandaloneActive = false
                            showLandingChooser = false
                            switchIntoScope(offlineStore.scopeForSync(saved.uid), standalone = false)
                        },
                        onStartStandaloneApp = { profile ->
                            offlineStore.saveStandaloneProfile(profile)
                            offlineStore.setStandaloneMode(true)
                            standaloneProfile = profile
                            isStandaloneActive = true
                            showLandingChooser = false
                            switchIntoScope(offlineStore.scopeForStandalone(), standalone = true)
                        },
                        onOpenAlarmsOnly = {
                            val profile = standaloneProfile ?: StandaloneProfile(
                                displayName = "Offline Alarms",
                                identifier = "Phone only · no sync",
                            )
                            if (standaloneProfile == null) {
                                offlineStore.saveStandaloneProfile(profile)
                                standaloneProfile = profile
                            }
                            offlineStore.setStandaloneMode(true)
                            isStandaloneActive = true
                            activeTab = AppTab.Alarms
                            showLandingChooser = false
                            switchIntoScope(offlineStore.scopeForStandalone(), standalone = true)
                        },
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
                                        offlineStore.setStandaloneMode(false)
                                        isStandaloneActive = false
                                        showLandingChooser = false
                                        savedSyncSession = parsed
                                        pairingBusy = false
                                        switchIntoScope(offlineStore.scopeForSync(parsed.uid), standalone = false)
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
                    val currentSession = activeDisplaySession
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SeenColors.Canvas)
                            .statusBarsPadding(),
                    ) {
                        SeenSharedTopBar(
                            session = currentSession,
                            isStandaloneMode = isStandaloneActive,
                            pendingOutboxCount = pendingOutboxCount,
                            showSyncing = !isStandaloneActive && (isSyncing || isOfflineWaiting || flow == null),
                            isOfflineWaiting = !isStandaloneActive && isOfflineWaiting,
                            syncError = syncError,
                            lastSyncedLabel = lastSyncedLabel,
                            appVersionLabel = versionLabel,
                            hasUpdateAvailable = availableUpdate != null,
                            onCheckUpdate = { checkOtaUpdate(userInitiated = true) },
                            onOpenSettings = { showSettingsDialog = true },
                            onRefreshSync = {
                                if (!isStandaloneActive) {
                                    session?.let { s ->
                                        scope.launch { syncAllFromCloud(s, verifyHash = true) }
                                    }
                                }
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
                                        val catId = flow?.categories?.firstOrNull()?.id ?: "cat-main"
                                        val newStep = OneHourStep(
                                            id = UUID.randomUUID().toString(),
                                            title = clean,
                                            done = false,
                                            categoryId = catId,
                                            dateKey = today,
                                            createdAt = Instant.now().toString(),
                                        )
                                        mutateFlow(OfflineFlowMutation.AddStep(newStep)) { f ->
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
                                        mutateFlow(OfflineFlowMutation.ToggleStep(target.id, nextDone, nextCompletedAt)) { f ->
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
                                        mutateFlow(OfflineFlowMutation.DeleteStep(target.id)) { f ->
                                            f.copy(steps = f.steps.filterNot { it.id == target.id })
                                        }
                                    },
                                    onRemoveSuggestion = { title ->
                                        val targetLower = title.trim().lowercase()
                                        mutateFlow(OfflineFlowMutation.RemoveBankTitle(targetLower)) { f ->
                                            f.copy(taskBank = f.taskBank.filterNot { it.trim().lowercase() == targetLower })
                                        }
                                    },
                                    onClearTodaySteps = {
                                        val today = repository.todayDateKey()
                                        persistAndPushTimer(TimerUiState())
                                        mutateFlow(OfflineFlowMutation.ClearSteps(today)) { f ->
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

                                AppTab.Alarms -> AlarmsScreen(
                                    onPickAlarmRingtone = { currentUriStr, onPicked ->
                                        pendingAlarmRingtoneCallback = onPicked
                                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                            putExtra(
                                                RingtoneManager.EXTRA_RINGTONE_TYPE,
                                                RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION,
                                            )
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Alarm Tone")
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                            val curUri = currentUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, curUri)
                                        }
                                        ringtonePickerLauncher.launch(intent)
                                    }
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
                                selected = activeTab == AppTab.Alarms,
                                onClick = { activeTab = AppTab.Alarms },
                                icon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
                                label = { Text("Alarms", fontWeight = FontWeight.Medium) },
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
                        title = {
                            Text(
                                if (isStandaloneActive) "Switch Mode?" else "Switch Mode or Unlink?"
                            )
                        },
                        text = {
                            Text(
                                text = when {
                                    isStandaloneActive ->
                                        "Your local standalone tasks & sessions stay saved on this phone. You can pair with Desktop or resume local mode anytime."
                                    pendingOutboxCount > 0 ->
                                        "You have $pendingOutboxCount unsynced offline changes queued. Switching modes keeps them safely cached until you resume Sync — unlinking clears your Desktop pairing."
                                    else ->
                                        "Return to the landing page to switch to Standalone App Mode, or permanently unlink your paired Desktop account."
                                },
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showUnlinkDialog = false
                                    offlineStore.setStandaloneMode(false)
                                    isStandaloneActive = false
                                    showLandingChooser = true
                                }
                            ) {
                                Text("Switch Mode", color = SeenColors.PrimaryActive)
                            }
                        },
                        dismissButton = {
                            Row {
                                if (!isStandaloneActive) {
                                    TextButton(
                                        onClick = {
                                            showUnlinkDialog = false
                                            authManager.clearSession()
                                            savedSyncSession = null
                                            showLandingChooser = false
                                            flow = null
                                            sessions = emptyList()
                                            pendingOutboxCount = 0
                                            pairingError = null
                                        }
                                    ) {
                                        Text("Unlink", color = SeenColors.Error)
                                    }
                                }
                                TextButton(onClick = { showUnlinkDialog = false }) {
                                    Text("Cancel")
                                }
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
    isStandaloneMode: Boolean,
    pendingOutboxCount: Int,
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
    val badgeDot = when {
        isStandaloneMode -> SeenColors.Primary
        syncError != null -> SeenColors.Error
        isOfflineWaiting || pendingOutboxCount > 0 -> SeenColors.Amber
        showSyncing -> SeenColors.Amber
        else -> SeenColors.Success
    }
    val badgeText = when {
        isStandaloneMode -> "Local App"
        syncError != null -> "Sync issue"
        isOfflineWaiting && pendingOutboxCount > 0 -> "Offline · $pendingOutboxCount queued"
        isOfflineWaiting -> "Offline"
        pendingOutboxCount > 0 -> "Syncing $pendingOutboxCount…"
        showSyncing -> "Syncing…"
        else -> lastSyncedLabel
    }
    val badgeTextColor = when {
        isStandaloneMode -> SeenColors.PrimaryActive
        syncError != null -> SeenColors.Error
        isOfflineWaiting || showSyncing || pendingOutboxCount > 0 -> Color(0xFF9A5518)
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
                    if (isStandaloneMode || showSyncing || syncError != null || isOfflineWaiting || pendingOutboxCount > 0) {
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
                if (!isStandaloneMode) {
                    IconButton(onClick = onRefreshSync) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh sync",
                            tint = SeenColors.Ink,
                        )
                    }
                }
                IconButton(onClick = onRequestUnlink) {
                    Icon(
                        imageVector = if (isStandaloneMode) Icons.Rounded.SwapHoriz else Icons.Rounded.LinkOff,
                        contentDescription = "Switch mode or unlink",
                        tint = SeenColors.Muted,
                    )
                }
            }
        }
        HorizontalDivider(color = SeenColors.Hairline, thickness = 1.dp)
    }
}
