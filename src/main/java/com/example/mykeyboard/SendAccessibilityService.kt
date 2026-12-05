package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null
    }

    private val handler = Handler(Looper.getMainLooper())

    // Same X/Y par bar-bar tap ho to gesture dobara nahi banta (tez)
    private var cachedX = -1f
    private var cachedY = -1f
    private var cachedDur = -1L
    private var cachedGesture: GestureDescription? = null

    private var captureView: FrameLayout? = null
    private var captureWm: WindowManager? = null
    private val captureTimeout = Runnable { cancelCapture() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        cancelCapture()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelCapture()
        instance = null
        super.onDestroy()
    }

    // ---------------- Normal chat apps me "Send" button dhoond kar dabata hai ----------------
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

    // ---------------- Games ke liye: X/Y par seedha tap (time keyboard settings me "Tap time" se) ----------------
    fun tapAt(x: Float, y: Float, debug: Boolean = false, durationMs: Long = 50L): Boolean {
        if (x <= 0f || y <= 0f) {
            if (debug) toast("Send spot set nahi hai")
            return false
        }
        val cached = cachedGesture
        val gesture: GestureDescription
        if (cached != null && cachedX == x && cachedY == y && cachedDur == durationMs) {
            gesture = cached
        } else {
            val path = Path()
            path.moveTo(x, y)
            val built = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(1L, 500L)))
                .build()
            cachedGesture = built
            cachedX = x
            cachedY = y
            cachedDur = durationMs
            gesture = built
        }
        return doTap(gesture, 1, debug)
    }

    // Android tap cancel kar de to khud dobara try karta hai (3 baar tak)
    // debug = true (Test tap) par screen par result ka message dikhta hai
    private fun doTap(gesture: GestureDescription, attempt: Int, debug: Boolean): Boolean {
        return try {
            val ok = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) {
                    if (debug) toast("Tap bhej diya: ${cachedX.toInt()}, ${cachedY.toInt()}")
                }

                override fun onCancelled(g: GestureDescription?) {
                    if (attempt < 3) {
                        handler.postDelayed({ doTap(gesture, attempt + 1, debug) }, 25L)
                    } else if (debug) {
                        toast("Tap cancel ho gaya")
                    }
                }
            }, null)
            if (!ok && debug) toast("Android ne tap nahi liya: accessibility me gesture permission band hai")
            ok
        } catch (e: Exception) {
            if (debug) toast("Tap error: ${e.message}")
            false
        }
    }

    private fun toast(msg: String) {
        handler.post { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    // ---------------- "Set spot": screen par ek baar touch karo, jagah save ----------------
    // Poori screen par halka parda aata hai. Game ke Send button par EK BAAR touch karein,
    // jagah save ho jati hai aur parda khud hat jata hai. Koi dot nahi rehta.
    fun captureTap(onDone: (Int, Int) -> Unit) {
        cancelCapture()
        val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val box = FrameLayout(this)
        box.setBackgroundColor(Color.parseColor("#66000000"))
        val tv = TextView(this)
        tv.text = "Game ke Send button par\nek baar touch karein"
        tv.textSize = 22f
        tv.setTextColor(Color.WHITE)
        tv.gravity = Gravity.CENTER
        box.addView(
            tv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START

        box.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) {
                val x = e.rawX.toInt()
                val y = e.rawY.toInt()
                cancelCapture()
                onDone(x, y)
                Toast.makeText(
                    this@SendAccessibilityService,
                    "Send jagah save: $x, $y",
                    Toast.LENGTH_SHORT
                ).show()
            }
            true
        }

        try {
            w.addView(box, lp)
            captureView = box
            captureWm = w
            handler.postDelayed(captureTimeout, 20000L)
        } catch (e: Exception) {
            captureView = null
            captureWm = null
        }
    }

    fun cancelCapture() {
        handler.removeCallbacks(captureTimeout)
        val v = captureView ?: return
        try { captureWm?.removeView(v) } catch (e: Exception) {}
        captureView = null
        captureWm = null
    }
}
