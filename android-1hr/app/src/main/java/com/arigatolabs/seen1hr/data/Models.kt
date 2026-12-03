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
    val siteUrl: String = "https://seen-tasks.vercel.app",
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
    val carriedFrom: String? = null,
    val createdAt: String? = null,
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
    val durationSeconds: Int = 3600,
    val mode: String = "oneHour",
    val flowId: String? = null,
    val extendedMinutes: Int = 0,
) {
    val durationMinutes: Int
        get() = (durationSeconds / 60).coerceIn(1, 240)
}

data class TimerUiState(
    val active: Boolean = false,
    val running: Boolean = false,
    val paused: Boolean = false,
    val completed: Boolean = false,
    val mode: String = "oneHour",
    val durationSeconds: Int = 3600,
    val extendedMinutes: Int = 0,
    val secondsLeft: Int = 3600,
    val endTimeMs: Long? = null,
    val taskId: String? = null,
    val taskTitle: String = "1 Hr Deep Work",
    val flowId: String? = null,
    val sessionId: String? = null,
    val hasExtended: Boolean = false,
    val pausedTasks: Map<String, PausedTaskTimer> = emptyMap(),
) {
    val durationMinutes: Int
        get() = (durationSeconds / 60).coerceIn(1, 240)
}

data class RemoteLiveTimer(
    val active: Boolean,
    val running: Boolean,
    val mode: String,
    val taskId: String?,
    val taskTitle: String,
    val flowId: String?,
    val sessionId: String? = null,
    val durationSeconds: Int,
    val secondsLeft: Int,
    val targetEndTime: Long?,
    val extendedMinutes: Int,
    val autoCompleted: Boolean,
    val pausedTasks: Map<String, PausedTaskTimer>,
    val sourceClientId: String,
    val updateTime: String,
    val updatedAtMs: Long,
)

data class OtaReleaseEntry(
    val versionCode: Int,
    val versionName: String,
    val points: List<String>,
    val updatedAt: String = "",
)

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val updatedAt: String,
    val missedReleases: List<OtaReleaseEntry> = emptyList(),
)

data class GoogleAuthCallback(
    val id: Long,
    val name: String,
    val email: String,
)

sealed interface HashVerifyResult {
    data object Valid : HashVerifyResult
    data class Revoked(val reason: String) : HashVerifyResult
    data class TransientError(val message: String) : HashVerifyResult
}
