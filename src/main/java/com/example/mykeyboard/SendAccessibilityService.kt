package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    // Screen par jo "Send" button hai usko dabata hai. Mil gaya to true.
    fun clickSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() == packageName) return false
        val target = findSend(root, 0) ?: return false
        var n: AccessibilityNodeInfo? = target
        var up = 0
        while (n != null && up < 4) {
            if (n.isClickable && n.isEnabled) {
                return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            n = n.parent
            up++
        }
        return false
    }

    private fun isSend(n: AccessibilityNodeInfo): Boolean {
        val label = (n.contentDescription?.toString() ?: n.text?.toString() ?: "").trim().lowercase()
        if (label == "send" || label == "send message") return true
        val id = n.viewIdResourceName?.lowercase() ?: return false
        return id.contains("send") && !id.contains("sender") && !id.contains("sent") && !id.contains("resend")
    }

    private fun findSend(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 25) return null
        if (n.isVisibleToUser && n.isEnabled && isSend(n)) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val r = findSend(c, depth + 1)
            if (r != null) return r
        }
        return null
    }
}
