package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null
            private set
    }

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

    fun clickSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            val knownIds = listOf(
                "com.whatsapp:id/send",
                "com.whatsapp.w4b:id/send",
                "org.telegram.messenger:id/chat_send_button",
                "org.telegram.messenger.web:id/chat_send_button",
                "com.instagram.android:id/row_thread_composer_button_send",
                "com.facebook.orca:id/composer_send_button"
            )
            for (id in knownIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(id)
                if (!nodes.isNullOrEmpty()) {
                    for (node in nodes) {
                        if (performClick(node)) return true
                    }
                }
            }

            val texts = listOf("Send", "send", "SEND", "Submit", "Post")
            for (text in texts) {
                val nodes = root.findAccessibilityNodeInfosByText(text)
                if (!nodes.isNullOrEmpty()) {
                    for (node in nodes) {
                        if (performClick(node)) return true
                    }
                }
            }

            if (findAndClickByPartialId(root, "send")) return true
            findAndClickSend(root)
        } catch (e: Exception) {
            false
        }
    }

    fun clickYallaLudoSend(): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.92f
        val y = dm.heightPixels * 0.93f
        return tapAt(x, y, 40)
    }

    fun clickYallaLudoSendAlt(): Boolean {
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.88f
        val y = dm.heightPixels * 0.925f
        return tapAt(x, y, 40)
    }

    fun tapAt(x: Float, y: Float, durationMs: Long = 40): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun performClick(node: AccessibilityNodeInfo?): Boolean {
        if (node == null || !node.isEnabled) return false
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true

        var parent = node.parent
        var depth = 0
        while (parent != null && depth < 6) {
            if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            parent = parent.parent
            depth++
        }

        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            return tapAt(rect.exactCenterX(), rect.exactCenterY(), 40)
        }
        return false
    }

    private fun findAndClickByPartialId(node: AccessibilityNodeInfo?, partial: String): Boolean {
        if (node == null) return false
        val id = node.viewIdResourceName?.lowercase() ?: ""
        if (id.contains(partial) && performClick(node)) return true
        for (i in 0 until node.childCount) {
            if (findAndClickByPartialId(node.getChild(i), partial)) return true
        }
        return false
    }

    private fun findAndClickSend(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val id = node.viewIdResourceName?.lowercase() ?: ""
        val isSend = text.contains("send") || desc.contains("send") || id.contains("send") ||
                text == "submit" || desc.contains("submit")
        if (isSend && performClick(node)) return true
        for (i in 0 until node.childCount) {
            if (findAndClickSend(node.getChild(i))) return true
        }
        return false
    }
}
fun tapAt(x: Float, y: Float): Boolean {
    val path = Path().apply { moveTo(x, y) }
    val gesture = GestureDescription.Builder()
        .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
        .build()
    return dispatchGesture(gesture, null, null)
}
