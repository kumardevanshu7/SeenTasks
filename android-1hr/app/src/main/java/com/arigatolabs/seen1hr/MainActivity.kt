package com.arigatolabs.seen1hr

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.arigatolabs.seen1hr.data.TimerUiState
import com.arigatolabs.seen1hr.ui.OneHourDashboardScreen
import com.arigatolabs.seen1hr.ui.OtaUpdateDialog
import com.arigatolabs.seen1hr.ui.QrScanScreen
import com.arigatolabs.seen1hr.ui.Seen1HrTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.util.UUID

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

                var flow by remember { mutableStateOf<OneHourFlow?>(null) }
                var sessions by remember { mutableStateOf<List<FocusSessionRecord>>(emptyList()) }
                var isSyncing by remember { mutableStateOf(session != null) }
                var isOfflineWaiting by remember { mutableStateOf(false) }
                var syncError by remember { mutableStateOf<String?>(null) }
                var lastSyncedLabel by remember { mutableStateOf("Synced") }
                var timer by remember { mutableStateOf(TimerPersistence.decode(authManager.loadTimerStateJson())) }

                var availableUpdate by remember { mutableStateOf<OtaReleaseInfo?>(null) }
                var otaUiState by remember { mutableStateOf<OtaUiState>(OtaUiState.Hidden) }
                var pendingInstallApk by remember { mutableStateOf<Pair<OtaReleaseInfo, File>?>(null) }
                var timerPushJob by remember { mutableStateOf<Job?>(null) }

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
                    val nextCompleted = remote.autoCompleted || (remote.running && computedLeft <= 0)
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
                        secondsLeft = computedLeft,
                        endTimeMs = if (nextRunning) remote.targetEndTime else null,
                        taskId = remote.taskId,
                        taskTitle = remote.taskTitle,
                        flowId = remote.flowId,
                        pausedTasks = remote.pausedTasks,
                    )
                    persistTimerLocal(updated)
                    if (remote.updateTime.isNotBlank()) {
                        authManager.setLastRemoteTimerUpdateTime(remote.updateTime)
                    }
                }

                fun playCompletionFeedback() {
                    try {
                        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        RingtoneManager.getRingtone(applicationContext, uri)?.play()
                    } catch (_: Exception) {
                    }
                    try {
                        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                        } else {
                            @Suppress("DEPRECATION")
                            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                        }
                        vibrator?.vibrate(
                            VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
                        )
                    } catch (_: Exception) {
                    }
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
                            .onSuccess { release ->
                                availableUpdate = release
                                if (release != null) {
                                    otaUiState = OtaUiState.UpdateAvailable(release)
                                } else if (userInitiated) {
                                    otaUiState = OtaUiState.UpToDate(BuildConfig.VERSION_NAME)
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

                        flowRes.onSuccess { fetched -> flow = fetched }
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

                    // All wake retries hit transient DNS/offline — stay calm in Connecting state without scary raw error
                    isSyncing = false
                    isOfflineWaiting = true
                    syncError = null
                }

                suspend fun pushFlowToCloud(updated: OneHourFlow) {
                    val activeSession = session ?: return
                    flow = updated
                    val idToken = authManager.getValidIdToken(activeSession).getOrElse { err ->
                        if (isTransientNetworkMessage(err.message)) {
                            isOfflineWaiting = true
                        } else {
                            syncError = "Saved locally; retry sync: ${err.message}"
                        }
                        return
                    }
                    repository.saveOneHourStepsAndBank(activeSession, idToken, updated)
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

                suspend fun completeAndLogFocusSession(markStepDone: Boolean) {
                    val current = timer
                    val activeSession = session
                    val currentFlow = flow
                    val nowIso = Instant.now().toString()
                    val today = repository.todayDateKey()

                    val plannedTotalSec = ((current.durationMinutes + current.extendedMinutes) * 60).coerceAtLeast(60)
                    val elapsedMinutes = ((plannedTotalSec - current.secondsLeft) / 60)
                        .coerceAtLeast(1)
                    val loggedTotal = if (current.secondsLeft == 0) {
                        current.durationMinutes + current.extendedMinutes
                    } else {
                        elapsedMinutes
                    }

                    val record = FocusSessionRecord(
                        id = UUID.randomUUID().toString(),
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

                    if (markStepDone && currentFlow != null && current.taskId != null) {
                        val updatedSteps = currentFlow.steps.map { st ->
                            if (st.id == current.taskId) {
                                st.copy(done = true, completedAt = nowIso)
                            } else st
                        }
                        pushFlowToCloud(currentFlow.copy(steps = updatedSteps, dayKey = today))
                    }

                    if (activeSession != null) {
                        val idToken = authManager.getValidIdToken(activeSession).getOrNull()
                        if (idToken != null) {
                            repository.upsertFocusSession(activeSession, idToken, record)
                                .onSuccess {
                                    sessions = listOf(record) + sessions.filterNot { it.id == record.id }
                                }
                        }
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

                // Resume lifecycle: silent cloud sync AND resume pending OTA install after permission grant
                DisposableEffect(lifecycleOwner, session?.uid, session?.hashDigest) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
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
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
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
                            persistAndPushTimer(
                                timer.copy(
                                    active = true,
                                    running = false,
                                    paused = false,
                                    completed = true,
                                    secondsLeft = 0,
                                    endTimeMs = null,
                                )
                            )
                            break
                        }
                        if (left != timer.secondsLeft) {
                            timer = timer.copy(secondsLeft = left)
                        }
                        delay(500L)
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
                    OneHourDashboardScreen(
                        session = currentSession,
                        flow = flow,
                        todayKey = repository.todayDateKey(),
                        sessions = sessions,
                        timer = timer,
                        isSyncing = isSyncing,
                        isOfflineWaiting = isOfflineWaiting,
                        syncError = syncError,
                        lastSyncedLabel = lastSyncedLabel,
                        appVersionLabel = versionLabel,
                        hasUpdateAvailable = availableUpdate != null,
                        onCheckUpdate = { checkOtaUpdate(userInitiated = true) },
                        onRefreshSync = {
                            scope.launch { syncAllFromCloud(currentSession, verifyHash = true) }
                        },
                        onUnlinkDevice = {
                            authManager.clearSession()
                            session = null
                            flow = null
                            sessions = emptyList()
                            pairingError = null
                        },
                        onAddTask = { title ->
                            val clean = title.trim().take(120)
                            val f = flow ?: return@OneHourDashboardScreen
                            val today = repository.todayDateKey()
                            val catId = f.categories.firstOrNull()?.id ?: "cat-main"
                            val newStep = OneHourStep(
                                id = UUID.randomUUID().toString(),
                                title = clean,
                                done = false,
                                categoryId = catId,
                                dateKey = today,
                            )
                            val updatedBank = (listOf(clean) + f.taskBank)
                                .distinctBy { it.lowercase() }
                                .take(150)
                            scope.launch {
                                pushFlowToCloud(
                                    f.copy(
                                        steps = f.steps + newStep,
                                        taskBank = updatedBank,
                                        dayKey = today,
                                    )
                                )
                            }
                        },
                        onToggleTask = { target ->
                            val f = flow ?: return@OneHourDashboardScreen
                            val today = repository.todayDateKey()
                            val nextDone = !target.done
                            val nextCompletedAt = if (nextDone) Instant.now().toString() else null
                            val updatedSteps = f.steps.map {
                                if (it.id == target.id) it.copy(done = nextDone, completedAt = nextCompletedAt) else it
                            }
                            if (nextDone && timer.pausedTasks.containsKey(target.id)) {
                                persistAndPushTimer(timer.copy(pausedTasks = timer.pausedTasks - target.id))
                            }
                            scope.launch {
                                pushFlowToCloud(f.copy(steps = updatedSteps, dayKey = today))
                            }
                        },
                        onDeleteTask = { target ->
                            val f = flow ?: return@OneHourDashboardScreen
                            val updatedSteps = f.steps.filterNot { it.id == target.id }
                            if (timer.taskId == target.id) {
                                persistAndPushTimer(TimerUiState(pausedTasks = timer.pausedTasks - target.id))
                            } else if (timer.pausedTasks.containsKey(target.id)) {
                                persistAndPushTimer(timer.copy(pausedTasks = timer.pausedTasks - target.id))
                            }
                            scope.launch {
                                pushFlowToCloud(f.copy(steps = updatedSteps))
                            }
                        },
                        onRemoveSuggestion = { title ->
                            val f = flow ?: return@OneHourDashboardScreen
                            val targetLower = title.trim().lowercase()
                            val nextBank = f.taskBank.filterNot { it.trim().lowercase() == targetLower }
                            scope.launch {
                                pushFlowToCloud(f.copy(taskBank = nextBank))
                            }
                        },
                        onClearTodaySteps = {
                            val f = flow ?: return@OneHourDashboardScreen
                            val today = repository.todayDateKey()
                            val nextBank = (f.steps.map { it.title } + f.taskBank)
                                .distinctBy { it.trim().lowercase() }
                                .take(150)
                            persistAndPushTimer(TimerUiState())
                            scope.launch {
                                pushFlowToCloud(
                                    f.copy(
                                        steps = emptyList(),
                                        taskBank = nextBank,
                                        dayKey = today,
                                    )
                                )
                            }
                        },
                        onStartTaskTimer = { step ->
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

                            persistAndPushTimer(
                                TimerUiState(
                                    active = true,
                                    running = true,
                                    paused = false,
                                    completed = false,
                                    mode = saved?.mode ?: "oneHour",
                                    durationSeconds = resumeDurSec,
                                    extendedMinutes = saved?.extendedMinutes ?: 0,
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
                            val clamped = mins.coerceIn(5, 60)
                            if (!timer.running && !timer.completed) {
                                persistAndPushTimer(
                                    timer.copy(
                                        durationSeconds = clamped * 60,
                                        secondsLeft = clamped * 60,
                                        extendedMinutes = 0,
                                        paused = false,
                                    ),
                                    debounceMs = 250L,
                                )
                            }
                        },
                        onTimerStartOrResume = {
                            val secs = timer.secondsLeft.coerceAtLeast(60)
                            persistAndPushTimer(
                                timer.copy(
                                    active = true,
                                    running = true,
                                    paused = false,
                                    completed = false,
                                    secondsLeft = secs,
                                    endTimeMs = System.currentTimeMillis() + secs * 1000L,
                                    flowId = timer.flowId ?: flow?.id,
                                )
                            )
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
                        onTimerAdd10Min = {
                            val nextSecs = timer.secondsLeft + 600
                            val nextEnd = if (timer.running) System.currentTimeMillis() + nextSecs * 1000L else null
                            persistAndPushTimer(
                                timer.copy(
                                    active = true,
                                    extendedMinutes = timer.extendedMinutes + 10,
                                    secondsLeft = nextSecs,
                                    endTimeMs = nextEnd,
                                )
                            )
                        },
                        onTimerCompleteAndLog = {
                            scope.launch { completeAndLogFocusSession(markStepDone = true) }
                        },
                    )
                }

                OtaUpdateDialog(
                    state = otaUiState,
                    onDismiss = { otaUiState = OtaUiState.Hidden },
                    onStartDownload = { info -> startOtaDownload(info) },
                    onOpenPermissionSettings = { otaManager.openInstallPermissionSettings(applicationContext) },
                    onInstallApk = { info, apkFile -> triggerApkInstallOrPermission(info, apkFile) },
                    onRestartApp = { otaManager.restartApp(this@MainActivity) },
                )
            }
        }
    }
}
