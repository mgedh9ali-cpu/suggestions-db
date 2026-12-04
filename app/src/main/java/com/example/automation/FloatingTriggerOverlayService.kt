package com.example.automation

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionStatus
import com.example.data.repository.AutomationRuleRepository
import com.example.data.repository.ExecutionLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingTriggerOverlayService : Service() {

    companion object {
        const val EXTRA_RULE_ID = "extra_rule_id"
        const val EXTRA_RULE_NAME = "extra_rule_name"
        const val EXTRA_QUICK_REPLY = "extra_quick_reply"

        fun showForRule(context: Context, ruleId: Long, ruleName: String, quickReply: String?) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingTriggerOverlayService::class.java).apply {
                putExtra(EXTRA_RULE_ID, ruleId)
                putExtra(EXTRA_RULE_NAME, ruleName)
                putExtra(EXTRA_QUICK_REPLY, quickReply)
            }
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                android.util.Log.w("RoutineOverlay", "Unable to start overlay from the background", e)
            } catch (e: SecurityException) {
                android.util.Log.w("RoutineOverlay", "Overlay permission changed", e)
            }
        }

        fun hide(context: Context) {
            context.stopService(Intent(context, FloatingTriggerOverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var menuLayout: LinearLayout? = null
    private var menuTitle: TextView? = null
    private var isMenuExpanded = false

    private var currentRuleId: Long = -1L
    private var currentRuleName: String = "VpnFlow"
    private var currentQuickReply: String = "أهلاً! سأرد عليك حالاً."

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        currentRuleId = intent?.getLongExtra(EXTRA_RULE_ID, -1L) ?: -1L
        currentRuleName = intent?.getStringExtra(EXTRA_RULE_NAME)?.takeIf { it.isNotBlank() } ?: "VpnFlow"
        currentQuickReply = intent?.getStringExtra(EXTRA_QUICK_REPLY)?.takeIf { it.isNotBlank() }
            ?: "أهلاً! سأرد عليك حالاً."

        if (rootContainer == null) {
            try {
                createOverlayView()
            } catch (e: WindowManager.BadTokenException) {
                android.util.Log.w("RoutineOverlay", "Window manager rejected the overlay", e)
                stopSelf()
            } catch (e: SecurityException) {
                android.util.Log.w("RoutineOverlay", "Overlay permission changed", e)
                stopSelf()
            }
        } else {
            menuTitle?.text = currentRuleName
        }
        return START_NOT_STICKY
    }

    private fun createOverlayView() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 380
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val bubbleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE60B1220.toInt())
            setStroke(4, 0xFF00E5C3.toInt())
        }

        val bubbleBtn = TextView(this).apply {
            text = "⚡"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(0xFF00E5C3.toInt())
            background = bubbleBg
            val sizePx = (52 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }

        val menuBg = GradientDrawable().apply {
            cornerRadius = 28f
            setColor(0xF0131D31.toInt())
            setStroke(2, 0xFF2D3F5E.toInt())
        }

        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = menuBg
            val pad = (12 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE

            addView(buildMenuTitle(currentRuleName).also { menuTitle = it })
            addView(buildMenuAction("🛡️ تبديل VPN الآن / Toggle VPN") {
                collapseMenu()
                triggerVpnToggle()
            })
            addView(buildMenuAction("👁️ نقر ذكي (Gemini Vision)") {
                collapseMenu()
                triggerVisionTap()
            })
            addView(buildMenuAction("📋 نسخ الرد السريع / Quick Snippet") {
                collapseMenu()
                val cb = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Quick Reply", currentQuickReply))
                Toast.makeText(applicationContext, "تم نسخ: $currentQuickReply", Toast.LENGTH_SHORT).show()
            })
            addView(buildMenuAction("⚙️ فتح VpnFlow") {
                collapseMenu()
                val launch = Intent(applicationContext, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(launch)
            })
        }

        // Draggable + Tap detection
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        bubbleBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isMenuExpanded = !isMenuExpanded
                        menu.visibility = if (isMenuExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(bubbleBtn)
        container.addView(menu)
        rootContainer = container
        menuLayout = menu
        windowManager?.addView(container, params)
    }

    private fun buildMenuTitle(title: String): TextView {
        return TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(0xFF00E5C3.toInt())
            setPadding(8, 4, 8, 10)
        }
    }

    private fun buildMenuAction(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(0xFFE9F0FA.toInt())
            setPadding(12, 16, 12, 16)
            setOnClickListener { onClick() }
        }
    }

    private fun collapseMenu() {
        isMenuExpanded = false
        menuLayout?.visibility = View.GONE
    }

    private fun triggerVpnToggle() {
        scope.launch {
            val service = AppMonitorAccessibilityService.ServiceRef.current
            val db = AppDatabase.getInstance(applicationContext)
            val ruleRepo = AutomationRuleRepository(db.automationRuleDao())
            val logRepo = ExecutionLogRepository(db.executionLogDao())
            val rule = ruleRepo.getRuleById(currentRuleId) ?: return@launch
            if (service != null) {
                val desired = if (VpnAutomationExecutor.isVpnTransportActive(applicationContext)) {
                    VpnDesiredState.DISCONNECT
                } else {
                    VpnDesiredState.CONNECT
                }
                service.triggerManualExecution(rule, desired)
            } else {
                logRepo.log(
                    workflowName = rule.ruleName,
                    actionType = "Floating Bubble Toggle",
                    status = ExecutionStatus.FAILED,
                    detailMessage = "Accessibility service is disabled.",
                    failedReasonCode = com.example.data.local.FailedReasonCode.ACCESSIBILITY_OFF
                )
            }
        }
    }

    private fun triggerVisionTap() {
        scope.launch {
            val service = AppMonitorAccessibilityService.ServiceRef.current
            if (service != null) {
                service.triggerVisionClickOnCurrentScreen("Connect, Confirm, or Primary Action")
            } else {
                Toast.makeText(applicationContext, "Enable Accessibility Service first", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        rootContainer?.let { runCatching { windowManager?.removeView(it) } }
        rootContainer = null
        menuLayout = null
        scope.cancel()
    }
}
