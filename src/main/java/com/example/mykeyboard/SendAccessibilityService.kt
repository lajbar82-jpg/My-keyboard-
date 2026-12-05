package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null

        // Send button ke naam (symbol hata kar, chhote akshar me)
        private val SEND_LABELS = setOf("send", "send message", "send button", "send now", "भेजें")

        // Send button ki id ke naam
        private val SEND_IDS = setOf(
            "send", "send_button", "send_btn", "btn_send", "button_send", "sendbutton",
            "send_message_button", "send_message", "chat_send", "chat_send_button",
            "message_send", "message_send_button", "send_icon", "iv_send", "img_send", "imgsend", "ivsend"
        )
    }

    @Volatile
    private var searchDeadline = Long.MAX_VALUE

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    // App ka "Send" button dhoond kar dabata hai.
    // deep = false : sirf tez raasta (kam se kam IPC), deep = true : poora tree bhi (120 ms tak)
    fun clickSend(deep: Boolean = true): Boolean {
        return try {
            val roots = candidateRoots()
            for (r in roots) {
                if (fastClick(r)) return true
            }
            if (deep) {
                searchDeadline = SystemClock.uptimeMillis() + 120
                for (r in roots) {
                    if (findAndClickSend(r)) return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    // App ki window. Pehle active window (ek hi call); wo keyboard ki apni ho ya na mile tabhi baaki windows dekhte hain
    private fun candidateRoots(): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>()
        val active = rootInActiveWindow
        if (active != null && active.packageName?.toString() != packageName) {
            list.add(active)
            return list
        }
        try {
            for (w in windows) {
                if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    val r = w.root
                    if (r != null && r.packageName?.toString() != packageName) list.add(r)
                }
            }
        } catch (e: Exception) {
        }
        if (list.isEmpty() && active != null) list.add(active)
        return list
    }

    private fun isSendLabel(s: CharSequence?): Boolean {
        if (s == null) return false
        val t = s.toString().filter { it.isLetter() || it == ' ' }.trim().lowercase()
        return t in SEND_LABELS
    }

    private fun isSendId(id: String?): Boolean {
        if (id == null) return false
        return id.lowercase().substringAfterLast('/') in SEND_IDS
    }

    private fun isSendNode(n: AccessibilityNodeInfo): Boolean =
        isSendLabel(n.text) || isSendLabel(n.contentDescription) || isSendId(n.viewIdResourceName)

    // Node ya uske upar ka pehla clickable (max 6 level) dabata hai
    private fun tryClick(n: AccessibilityNodeInfo): Boolean {
        if (!n.isEnabled) return false
        var t: AccessibilityNodeInfo? = n
        var hops = 0
        while (t != null && hops < 6) {
            if (t.isClickable && t.isEnabled) {
                return t.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            t = t.parent
            hops++
        }
        return false
    }

    // System se seedha "send" wale nodes maangte hain (ek hi call)
    private fun fastClick(root: AccessibilityNodeInfo): Boolean {
        val found = root.findAccessibilityNodeInfosByText("send") ?: return false
        for (n in found) {
            if (isSendNode(n) && tryClick(n)) return true
        }
        return false
    }

    // Dheema raasta: tree dekhta hai (sirf id wale icon button bhi mil jate hain)
    private fun findAndClickSend(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (SystemClock.uptimeMillis() > searchDeadline) return false
        if (isSendNode(node) && tryClick(node)) return true
        for (i in 0 until node.childCount) {
            if (findAndClickSend(node.getChild(i))) return true
        }
        return false
    }
}
