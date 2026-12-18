package com.friday.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class FridayAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: FridayAccessibilityService? = null
            private set

        @Volatile
        private var pendingWhatsAppSendUntil: Long = 0L

        fun armWhatsAppAutoSend() {
            pendingWhatsAppSendUntil = SystemClock.elapsedRealtime() + 12000L
        }

        fun isConnected(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        if (pendingWhatsAppSendUntil > SystemClock.elapsedRealtime() &&
            (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b")
        ) {
            val root = rootInActiveWindow ?: return
            val sendNodes = root.findAccessibilityNodeInfosByViewId("$pkg:id/send")
            if (!sendNodes.isNullOrEmpty()) {
                for (node in sendNodes) {
                    if (node.isClickable && node.isEnabled) {
                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        pendingWhatsAppSendUntil = 0L
                        return
                    }
                }
            }
            val descNodes = root.findAccessibilityNodeInfosByText("Send")
            if (!descNodes.isNullOrEmpty()) {
                for (node in descNodes) {
                    if (node.isClickable && node.isEnabled) {
                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        pendingWhatsAppSendUntil = 0L
                        return
                    }
                }
            }
        }
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun takeScreenshotAction(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun lockScreenAction(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun scrollDown(): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val startY = dm.heightPixels * 0.72f
        val endY = dm.heightPixels * 0.28f
        return performSwipe(x, startY, x, endY)
    }

    fun scrollUp(): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val startY = dm.heightPixels * 0.28f
        val endY = dm.heightPixels * 0.72f
        return performSwipe(x, startY, x, endY)
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 260)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun readScreenText(): String {
        val root = rootInActiveWindow ?: return "Screen par kuch read nahi ho paya."
        val sb = StringBuilder()
        collectText(root, sb, 0)
        val result = sb.toString().trim()
        return if (result.isEmpty()) "Screen par koi text nahi dikha." else result.take(260)
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 12 || sb.length > 280) return
        val txt = node.text?.toString()?.trim()
        if (!txt.isNullOrEmpty()) {
            sb.append(txt).append(". ")
        }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), sb, depth + 1)
        }
    }
}
