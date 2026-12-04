package com.example.src/main/java/com/example/mykeyboard/SendAccessibilityService.kt

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null

        fun isEnabled(): Boolean = instance != null

        fun clickSend(): Boolean = instance?.doClickSend() ?: false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    private val words = listOf("send", "भेजें", "ارسال", "إرسال")

    private fun matches(n: AccessibilityNodeInfo): Boolean {
        val desc = n.contentDescription?.toString()?.trim()?.lowercase() ?: ""
        val text = n.text?.toString()?.trim()?.lowercase() ?: ""
        val id = n.viewIdResourceName?.lowercase() ?: ""
        for (w in words) {
            if (desc == w || text == w || desc.startsWith("$w ") || desc.endsWith(" $w")) return true
        }
        val short = id.substringAfter(":id/", "")
        return short == "send" || short == "send_button" || short == "btn_send" ||
            short == "send_btn" || short == "composer_send_button" || short == "send_message"
    }

    private fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (matches(n)) return n
        for (i in 0 until n.childCount) {
            val r = find(n.getChild(i))
            if (r != null) return r
        }
        return null
    }

    private fun doClickSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = find(root) ?: return false
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable && n.isEnabled) {
                return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            n = n.parent
        }
        return false
    }
}
