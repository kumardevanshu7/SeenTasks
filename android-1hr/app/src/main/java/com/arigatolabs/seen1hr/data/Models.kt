package com.arigatolabs.seen1hr.data

data class PairedSession(
    val uid: String,
    val email: String,
    val displayName: String,
    val pairingHash: String,
    val hashDigest: String,
    val refreshToken: String,
    val apiKey: String,
    val projectId: String,
)

data class FlowCategory(
    val id: String,
    val name: String,
    val color: String,
)

data class OneHourStep(
    val id: String,
    val title: String,
    val done: Boolean,
    val completedAt: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val gapDays: Int? = null,
    val daysOfWeek: List<Int>? = null,
    val categoryId: String = "cat-main",
    val dateKey: String? = null,
    val isMandatory: Boolean = false,
)

data class OneHourFlow(
    val id: String,
    val name: String,
    val color: String,
    val steps: List<OneHourStep>,
    val categories: List<FlowCategory>,
    val anyOrder: Boolean,
    val repeat: String?,
    val is1HrWork: Boolean,
    val taskBank: List<String>,
    val dayKey: String?,
)

data class FocusSessionRecord(
    val id: String,
    val taskId: String?,
    val taskTitle: String,
    val flowId: String?,
    val mode: String = "oneHour",
    val durationMinutes: Int = 60,
    val extendedMinutes: Int = 0,
    val totalMinutes: Int = 60,
    val completedAt: String,
    val dateKey: String,
)

data class PausedTaskTimer(
    val taskId: String,
    val taskTitle: String,
    val secondsLeft: Int,
    val durationMinutes: Int,
)

data class TimerUiState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val completed: Boolean = false,
    val durationMinutes: Int = 60,
    val extendedMinutes: Int = 0,
    val secondsLeft: Int = 3600,
    val endTimeMs: Long? = null,
    val taskId: String? = null,
    val taskTitle: String = "1 Hr Deep Work",
    val flowId: String? = null,
    val pausedTasks: Map<String, PausedTaskTimer> = emptyMap(),
)

sealed interface HashVerifyResult {
    data object Valid : HashVerifyResult
    data class Revoked(val reason: String) : HashVerifyResult
    data class TransientError(val message: String) : HashVerifyResult
}
