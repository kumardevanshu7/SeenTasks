package com.arigatolabs.seen1hr

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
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
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.PausedTaskTimer
import com.arigatolabs.seen1hr.data.TimerPersistence
import com.arigatolabs.seen1hr.data.TimerUiState
import com.arigatolabs.seen1hr.ui.OneHourDashboardScreen
import com.arigatolabs.seen1hr.ui.QrScanScreen
import com.arigatolabs.seen1hr.ui.Seen1HrTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val authManager = AuthPairingManager(applicationContext)
        val repository = OneHourRepository(authManager.httpClient)

        setContent {
            Seen1HrTheme {
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                var session by remember { mutableStateOf(authManager.loadSession()) }
                var pairingBusy by remember { mutableStateOf(false) }
                var pairingError by remember { mutableStateOf<String?>(null) }

                var flow by remember { mutableStateOf<OneHourFlow?>(null) }
                var sessions by remember { mutableStateOf<List<FocusSessionRecord>>(emptyList()) }
                var isSyncing by remember { mutableStateOf(false) }
                var syncError by remember { mutableStateOf<String?>(null) }
                var lastSyncedLabel by remember { mutableStateOf("Synced") }
                var timer by remember { mutableStateOf(TimerPersistence.decode(authManager.loadTimerStateJson())) }

                fun persistTimer(next: TimerUiState) {
                    timer = next
                    authManager.saveTimerStateJson(TimerPersistence.encode(next))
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

                suspend fun syncAllFromCloud(currentSession: PairedSession, verifyHash: Boolean = true) {
                    isSyncing = true
                    val tokenRes = authManager.getValidIdToken(currentSession)
                    val idToken = tokenRes.getOrElse { err ->
                        isSyncing = false
                        syncError = "Offline or token issue: ${err.message ?: "check internet"}"
                        return
                    }

                    if (verifyHash) {
                        when (val hashCheck = authManager.verifyRemoteHash(currentSession, idToken)) {
                            is HashVerifyResult.Revoked -> {
                                isSyncing = false
                                authManager.clearSession()
                                session = null
                                flow = null
                                sessions = emptyList()
                                pairingError = hashCheck.reason
                                return
                            }
                            is HashVerifyResult.TransientError -> {
                                isSyncing = false
                                syncError = "Sync delayed: ${hashCheck.message}"
                                return
                            }
                            HashVerifyResult.Valid -> Unit
                        }
                    }

                    val flowRes = repository.fetchOrCreateOneHourFlow(currentSession, idToken)
                    val sessRes = repository.fetchOneHourSessions(currentSession, idToken)

                    flowRes.onSuccess { fetched -> flow = fetched }
                    sessRes.onSuccess { fetchedList -> sessions = fetchedList }

                    val failure = flowRes.exceptionOrNull() ?: sessRes.exceptionOrNull()
                    if (failure != null) {
                        syncError = failure.message ?: "Sync failed"
                    } else {
                        syncError = null
                        lastSyncedLabel = "Synced"
                    }
                    isSyncing = false
                }

                suspend fun pushFlowToCloud(updated: OneHourFlow) {
                    val activeSession = session ?: return
                    flow = updated
                    isSyncing = true
                    val idToken = authManager.getValidIdToken(activeSession).getOrElse { err ->
                        isSyncing = false
                        syncError = "Saved locally; retry sync: ${err.message}"
                        return
                    }
                    repository.saveOneHourStepsAndBank(activeSession, idToken, updated)
                        .onSuccess {
                            syncError = null
                            lastSyncedLabel = "Synced"
                        }
                        .onFailure { err ->
                            syncError = err.message ?: "Could not save task"
                        }
                    isSyncing = false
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
                    persistTimer(
                        TimerUiState(
                            durationMinutes = 60,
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

                // Initial load + periodic background polling every 6s when paired
                LaunchedEffect(session?.uid, session?.hashDigest) {
                    val active = session ?: return@LaunchedEffect
                    syncAllFromCloud(active, verifyHash = true)
                    while (true) {
                        delay(6_000L)
                        syncAllFromCloud(active, verifyHash = true)
                    }
                }

                // Re-sync immediately whenever phone returns from sleep / app switch
                DisposableEffect(lifecycleOwner, session?.uid, session?.hashDigest) {
                    val active = session
                    if (active == null) {
                        onDispose { }
                    } else {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                scope.launch { syncAllFromCloud(active, verifyHash = true) }
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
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
                            persistTimer(
                                timer.copy(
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
                if (currentSession == null) {
                    QrScanScreen(
                        isConnecting = pairingBusy,
                        errorMessage = pairingError,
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
                        syncError = syncError,
                        lastSyncedLabel = lastSyncedLabel,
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
                            scope.launch {
                                pushFlowToCloud(f.copy(steps = updatedSteps, dayKey = today))
                            }
                        },
                        onDeleteTask = { target ->
                            val f = flow ?: return@OneHourDashboardScreen
                            val updatedSteps = f.steps.filterNot { it.id == target.id }
                            if (timer.taskId == target.id) {
                                persistTimer(TimerUiState(pausedTasks = timer.pausedTasks - target.id))
                            } else if (timer.pausedTasks.containsKey(target.id)) {
                                persistTimer(timer.copy(pausedTasks = timer.pausedTasks - target.id))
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
                            persistTimer(TimerUiState())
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
                            if (prevTaskId != null && prevTaskId != step.id && (current.running || current.paused) && current.secondsLeft > 0) {
                                updatedPaused[prevTaskId] = PausedTaskTimer(
                                    taskId = prevTaskId,
                                    taskTitle = current.taskTitle,
                                    secondsLeft = current.secondsLeft,
                                    durationMinutes = current.durationMinutes,
                                )
                            }

                            val saved = updatedPaused.remove(step.id)
                            val resumeSecs = saved?.secondsLeft ?: 3600
                            val resumeDur = saved?.durationMinutes ?: 60
                            val endMs = System.currentTimeMillis() + resumeSecs * 1000L

                            persistTimer(
                                TimerUiState(
                                    running = true,
                                    paused = false,
                                    completed = false,
                                    durationMinutes = resumeDur,
                                    extendedMinutes = 0,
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
                                persistTimer(
                                    timer.copy(
                                        durationMinutes = clamped,
                                        secondsLeft = clamped * 60,
                                        extendedMinutes = 0,
                                        paused = false,
                                    )
                                )
                            }
                        },
                        onTimerStartOrResume = {
                            val secs = timer.secondsLeft.coerceAtLeast(60)
                            persistTimer(
                                timer.copy(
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
                            timer.taskId?.let { tid ->
                                updatedPaused[tid] = PausedTaskTimer(
                                    taskId = tid,
                                    taskTitle = timer.taskTitle,
                                    secondsLeft = timer.secondsLeft,
                                    durationMinutes = timer.durationMinutes,
                                )
                            }
                            persistTimer(
                                timer.copy(
                                    running = false,
                                    paused = true,
                                    endTimeMs = null,
                                    pausedTasks = updatedPaused,
                                )
                            )
                        },
                        onTimerReset = {
                            val updatedPaused = timer.pausedTasks.toMutableMap()
                            timer.taskId?.let { updatedPaused.remove(it) }
                            persistTimer(
                                TimerUiState(
                                    durationMinutes = 60,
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
                            persistTimer(
                                timer.copy(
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
            }
        }
    }
}
