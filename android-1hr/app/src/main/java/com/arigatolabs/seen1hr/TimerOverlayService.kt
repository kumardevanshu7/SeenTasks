package com.arigatolabs.seen1hr

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.arigatolabs.seen1hr.data.AuthPairingManager
import com.arigatolabs.seen1hr.data.TimerPersistence

class TimerOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: LinearLayout? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        removeExistingOverlay()

        val taskTitle = intent?.getStringExtra(TimerAlarmScheduler.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "1 Hr Deep Work"
        val totalMin = intent?.getIntExtra(TimerAlarmScheduler.EXTRA_TOTAL_MIN, 60) ?: 60
        val hasExtended = intent?.getBooleanExtra(TimerAlarmScheduler.EXTRA_HAS_EXTENDED, false) ?: false

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FAF9F5"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#DFDBD0"))
            }
            elevation = dp(10).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        // Top row: Arigato logo + title + Dismiss X
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.arigato_logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(10)
            }
        }
        headerRow.addView(logoView)

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTv = TextView(this).apply {
            text = taskTitle
            setTextColor(Color.parseColor("#181613"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val subTv = TextView(this).apply {
            text = "Seen 1hr · ${totalMin}m session complete"
            setTextColor(Color.parseColor("#2A7C4A"))
            textSize = 12f
        }
        textCol.addView(titleTv)
        textCol.addView(subTv)
        headerRow.addView(textCol)

        val closeTv = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#6E6B65"))
            textSize = 16f
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener {
                CompletionToneManager.stopAll()
                TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                stopSelf()
            }
        }
        headerRow.addView(closeTv)
        card.addView(headerRow)

        // Action row: Done / +10m / Open
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(10)
            }
        }

        if (!hasExtended) {
            val extBtn = TextView(this).apply {
                text = "+10m"
                setTextColor(Color.parseColor("#9A3412"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FFEDD5"))
                    cornerRadius = dp(999).toFloat()
                }
                setPadding(dp(12), dp(6), dp(12), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    CompletionToneManager.stopAll()
                    TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                    val authManager = AuthPairingManager(applicationContext)
                    val cur = TimerPersistence.decode(authManager.loadTimerStateJson())
                    val nextSecs = cur.secondsLeft.coerceAtLeast(0) + 10 * 60
                    val nextEnd = System.currentTimeMillis() + nextSecs * 1000L
                    val nextExt = cur.extendedMinutes + 10
                    val nextState = cur.copy(
                        active = true,
                        running = true,
                        paused = false,
                        completed = false,
                        extendedMinutes = nextExt,
                        hasExtended = true,
                        secondsLeft = nextSecs,
                        endTimeMs = nextEnd,
                    )
                    authManager.saveTimerStateJson(TimerPersistence.encode(nextState))
                    TimerNotificationService.syncRunningNotification(
                        context = applicationContext,
                        running = true,
                        taskTitle = nextState.taskTitle,
                        endTimeMs = nextEnd,
                        extendedMinutes = nextExt,
                    )
                    TimerAlarmScheduler.scheduleExactCompletion(
                        context = applicationContext,
                        endTimeMs = nextEnd,
                        taskTitle = nextState.taskTitle,
                        totalMinutes = nextState.durationMinutes + nextExt,
                        hasExtended = true,
                    )
                    stopSelf()
                }
            }
            actionsRow.addView(extBtn)
        }

        val doneBtn = TextView(this).apply {
            text = "Open Seen 1hr"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC785C"))
                cornerRadius = dp(999).toFloat()
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener {
                CompletionToneManager.stopAll()
                TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                startActivity(
                    Intent(applicationContext, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
                stopSelf()
            }
        }
        actionsRow.addView(doneBtn)
        card.addView(actionsRow)

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(36), dp(14), dp(8))
            addView(card)
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }

        runCatching {
            wm.addView(wrapper, params)
            overlayView = wrapper
        }.onFailure {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun removeExistingOverlay() {
        val v = overlayView ?: return
        runCatching { windowManager?.removeView(v) }
        overlayView = null
    }

    override fun onDestroy() {
        removeExistingOverlay()
        super.onDestroy()
    }
}
