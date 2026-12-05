package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null

        private const val SPOT_DP = 46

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

    // ---- Floating spot (gol icon) ----
    private val uiHandler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var spotView: TextView? = null
    private var spotLp: WindowManager.LayoutParams? = null
    private var spotEditable = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        try {
            if (getSharedPreferences("kb", Context.MODE_PRIVATE).getBoolean("spot_on", false)) {
                ensureSpot()
            }
        } catch (e: Exception) {
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        removeSpot()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        removeSpot()
        super.onDestroy()
    }

    private fun dpPx(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------- Spot: dikhana / chhupana ----------------
    fun setSpotVisible(show: Boolean) {
        if (show) ensureSpot() else removeSpot()
    }

    fun hasSpot(): Boolean = spotView != null

    private fun ensureSpot() {
        if (spotView != null) return
        try {
            val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val size = dpPx(SPOT_DP)
            val dm = resources.displayMetrics
            val prefs = getSharedPreferences("kb", Context.MODE_PRIVATE)

            val tv = TextView(this)
            tv.text = "◎"
            tv.textSize = 22f
            tv.setTextColor(Color.WHITE)
            tv.gravity = Gravity.CENTER
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6FF3B30"))
                setStroke(dpPx(2), Color.WHITE)
            }

            val lp = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = prefs.getInt("spot_x", dm.widthPixels / 2 - size / 2)
                .coerceIn(0, (dm.widthPixels - size).coerceAtLeast(0))
            lp.y = prefs.getInt("spot_y", dm.heightPixels / 3)
                .coerceIn(0, (dm.heightPixels - size).coerceAtLeast(0))

            var startX = 0
            var startY = 0
            var downX = 0f
            var downY = 0f
            tv.setOnTouchListener { _, e ->
                if (!spotEditable) return@setOnTouchListener false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        downX = e.rawX
                        downY = e.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val m = resources.displayMetrics
                        lp.x = (startX + (e.rawX - downX).toInt())
                            .coerceIn(0, (m.widthPixels - size).coerceAtLeast(0))
                        lp.y = (startY + (e.rawY - downY).toInt())
                            .coerceIn(0, (m.heightPixels - size).coerceAtLeast(0))
                        try { w.updateViewLayout(tv, lp) } catch (ex: Exception) {}
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        prefs.edit().putInt("spot_x", lp.x).putInt("spot_y", lp.y).apply()
                    }
                }
                true
            }

            w.addView(tv, lp)
            wm = w
            spotView = tv
            spotLp = lp
            applyTouchable()
        } catch (e: Exception) {
            spotView = null
            spotLp = null
        }
    }

    private fun removeSpot() {
        try {
            val v = spotView
            if (v != null) wm?.removeView(v)
        } catch (e: Exception) {
        }
        spotView = null
        spotLp = null
        spotEditable = false
    }

    // Editable = settings khuli ho tab drag ho sakta hai. Warna icon touch ko seedha neeche pass kar deta hai
    fun setSpotEditable(editable: Boolean) {
        if (spotEditable == editable) return
        spotEditable = editable
        applyTouchable()
    }

    private fun applyTouchable() {
        val v = spotView ?: return
        val lp = spotLp ?: return
        lp.flags = if (spotEditable) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        v.alpha = if (spotEditable) 1f else 0.55f
        try { wm?.updateViewLayout(v, lp) } catch (e: Exception) {}
    }

    fun resetSpot() {
        val v = spotView ?: return
        val lp = spotLp ?: return
        val dm = resources.displayMetrics
        val size = dpPx(SPOT_DP)
        lp.x = dm.widthPixels / 2 - size / 2
        lp.y = dm.heightPixels / 3
        try { wm?.updateViewLayout(v, lp) } catch (e: Exception) {}
        getSharedPreferences("kb", Context.MODE_PRIVATE).edit()
            .putInt("spot_x", lp.x).putInt("spot_y", lp.y).apply()
    }

    // Spot ki jagah delayMs baad tap karta hai. true = tap schedule ho gaya
    fun tapSpot(delayMs: Long): Boolean {
        if (spotView == null || Build.VERSION.SDK_INT < 24) return false
        if (delayMs <= 0L) doTap() else uiHandler.postDelayed({ doTap() }, delayMs)
        return true
    }

    private fun doTap() {
        val v = spotView ?: return
        if (Build.VERSION.SDK_INT < 24) return
        try {
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            val cx = loc[0] + v.width / 2f
            val cy = loc[1] + v.height / 2f
            val path = Path()
            path.moveTo(cx, cy)
            val stroke = GestureDescription.StrokeDescription(path, 0L, 40L)
            val g = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(g, null, null)
        } catch (e: Exception) {
        }
    }

    // ---------------- Purana Send button dhoondne wala tareeka ----------------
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

    private fun fastClick(root: AccessibilityNodeInfo): Boolean {
        val found = root.findAccessibilityNodeInfosByText("send") ?: return false
        for (n in found) {
            if (isSendNode(n) && tryClick(n)) return true
        }
        return false
    }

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
