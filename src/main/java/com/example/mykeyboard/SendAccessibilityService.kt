package com.example.mykeyboard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private var captureView: View? = null
    @Volatile private var searchDeadline = Long.MAX_VALUE

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        main.post { removeCapture() }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        main.post { removeCapture() }
        super.onDestroy()
    }

    // Screen par (x, y) jagah par tap bhejta hai
    fun tapAt(x: Float, y: Float, showMark: Boolean, durationMs: Long): Boolean {
        return try {
            val path = Path()
            path.moveTo(x, y)
            val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceAtLeast(1))
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            if (showMark) main.post { showMark(x, y) }
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            false
        }
    }

    // Poori screen par ek baar touch karke jagah (x, y) wapas deta hai
    fun captureTap(callback: (Int, Int) -> Unit) {
        main.post {
            removeCapture()
            try {
                val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                val tv = TextView(this)
                tv.text = "Send button par ek baar touch karein"
                tv.textSize = 18f
                tv.setTextColor(Color.WHITE)
                tv.gravity = Gravity.CENTER
                tv.setBackgroundColor(Color.parseColor("#88000000"))
                tv.setOnTouchListener { _, e ->
                    if (e.action == MotionEvent.ACTION_DOWN) {
                        val x = e.rawX.toInt()
                        val y = e.rawY.toInt()
                        removeCapture()
                        callback(x, y)
                    }
                    true
                }
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT
                )
                wm.addView(tv, lp)
                captureView = tv
            } catch (e: Exception) {
            }
        }
    }

    private fun removeCapture() {
        val v = captureView ?: return
        captureView = null
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (e: Exception) {
        }
    }

    // Tap ki jagah par chhota sa gola dikhata hai (Test tap ke liye)
    private fun showMark(x: Float, y: Float) {
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val size = (28 * resources.displayMetrics.density).toInt()
            val dot = View(this)
            val shape = GradientDrawable()
            shape.shape = GradientDrawable.OVAL
            shape.setColor(Color.parseColor("#CCFF3B30"))
            dot.background = shape
            val lp = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = (x - size / 2f).toInt()
            lp.y = (y - size / 2f).toInt()
            wm.addView(dot, lp)
            main.postDelayed({
                try { wm.removeView(dot) } catch (e: Exception) {}
            }, 500)
        } catch (e: Exception) {
        }
    }

    // Normal chat apps me "Send" button dhoond kar dabata hai.
    // deep = false : sirf tez raasta (retry ke beech me), deep = true : dheema raasta bhi (150 ms tak)
    fun clickSend(deep: Boolean = true): Boolean {
        return try {
            val roots = candidateRoots()
            for (r in roots) {
                if (fastClick(r)) return true
            }
            if (deep) {
                searchDeadline = SystemClock.uptimeMillis() + 150
                for (r in roots) {
                    if (findAndClickSend(r)) return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    // App ki windows (keyboard ki apni window chhod kar)
    private fun candidateRoots(): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>()
        val active = rootInActiveWindow
        if (active != null && active.packageName?.toString() != packageName) list.add(active)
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

    // System se seedha "send" wale nodes maangte hain (ek hi call)
    private fun fastClick(root: AccessibilityNodeInfo): Boolean {
        val found = root.findAccessibilityNodeInfosByText("send") ?: return false
        for (n in found) {
            if (!n.isEnabled) continue
            var t: AccessibilityNodeInfo? = n
            var hops = 0
            while (t != null && !t.isClickable && hops < 5) {
                t = t.parent
                hops++
            }
            if (t != null && t.isClickable &&
                t.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ) return true
        }
        return false
    }

    private fun findAndClickSend(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (SystemClock.uptimeMillis() > searchDeadline) return false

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
}
