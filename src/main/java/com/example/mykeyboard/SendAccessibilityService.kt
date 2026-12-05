package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        var instance: SendAccessibilityService? = null
    }

    // Gesture pehle se bana kar rakha jata hai, taake har tap par dobara na banana pade
    private var cachedX = -1f
    private var cachedY = -1f
    private var cachedGesture: GestureDescription? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    // Normal chat apps me "Send" button dhoond kar dabata hai
    fun clickSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            findAndClickSend(root)
        } catch (e: Exception) {
            false
        }
    }

    private fun findAndClickSend(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val id = node.viewIdResourceName?.lowercase() ?: ""

        val looksLikeSend =
            text == "send" || desc == "send" || desc.contains("send") ||
            id.contains("send")

        if (looksLikeSend && node.isEnabled) {
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) {
                target = target.parent
            }
            if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }

        for (i in 0 until node.childCount) {
            if (findAndClickSend(node.getChild(i))) return true
        }
        return false
    }

    // Fast tap: X, Y par (Yalla Ludo jaise games ke liye)
    // Agar tap kabhi miss ho to neeche 5 ko 20 kar dein
    fun tapAt(x: Float, y: Float): Boolean {
        var g = cachedGesture
        if (g == null || x != cachedX || y != cachedY) {
            val path = Path().apply { moveTo(x, y) }
            g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 5))
                .build()
            cachedGesture = g
            cachedX = x
            cachedY = y
        }
        return dispatchGesture(g, null, null)
    }
}
