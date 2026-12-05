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
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null
    }

    private var wm: WindowManager? = null
    private var dotView: View? = null
    private var dotParams: WindowManager.LayoutParams? = null

    // Same X/Y par bar-bar tap ho to gesture dobara nahi banta (tez)
    // Tap 5 ms ka hai (games me miss na ho). Miss ho to neeche 5L ko 20L kar dein
    private var cachedX = -1f
    private var cachedY = -1f
    private var cachedGesture: GestureDescription? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        hideDot()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideDot()
        instance = null
        super.onDestroy()
    }

    // ---------------- Tap (X/Y par seedha, 1 ms ka tap) ----------------
    fun tapAt(x: Float, y: Float): Boolean {
        if (x <= 0f || y <= 0f) return false
        val cached = cachedGesture
        val gesture: GestureDescription
        if (cached != null && cachedX == x && cachedY == y) {
            gesture = cached
        } else {
            val path = Path()
            path.moveTo(x, y)
            val built = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 5L))
                .build()
            cachedGesture = built
            cachedX = x
            cachedY = y
            gesture = built
        }
        return try {
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            false
        }
    }

    // ---------------- Normal chat apps me "Send" button dhoond kar dabata hai (aapka purana logic) ----------------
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

    // ---------------- Floating gol dot ----------------
    // locked = true: dot dikhta hai par touch ko rokta nahi (tap seedha neeche game par jata hai)
    // locked = false: dot ko ungli se drag karke send button par rakhein; chhodte hi lock ho jata hai
    fun showDot(x: Int, y: Int, locked: Boolean, onMoved: (Int, Int) -> Unit) {
        hideDot()
        val w = wm ?: return
        val density = resources.displayMetrics.density
        val size = (44 * density).toInt()

        val shape = GradientDrawable()
        shape.shape = GradientDrawable.OVAL
        shape.setColor(Color.parseColor("#CCFF3B30"))
        shape.setStroke((2 * density).toInt(), Color.WHITE)

        val v = View(this)
        v.background = shape

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (locked) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val m = resources.displayMetrics
        val cx = if (x > 0) x else m.widthPixels / 2
        val cy = if (y > 0) y else m.heightPixels / 2
        lp.x = cx - size / 2
        lp.y = cy - size / 2

        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    lp.x = (e.rawX - size / 2f).toInt()
                    lp.y = (e.rawY - size / 2f).toInt()
                    try { w.updateViewLayout(v, lp) } catch (ex: Exception) {}
                }
                MotionEvent.ACTION_UP -> {
                    lp.x = (e.rawX - size / 2f).toInt()
                    lp.y = (e.rawY - size / 2f).toInt()
                    try { w.updateViewLayout(v, lp) } catch (ex: Exception) {}
                    onMoved(e.rawX.toInt(), e.rawY.toInt())
                    setDotLocked(true)
                }
            }
            true
        }

        try {
            w.addView(v, lp)
            dotView = v
            dotParams = lp
        } catch (e: Exception) {
            dotView = null
            dotParams = null
        }
    }

    fun setDotLocked(locked: Boolean) {
        val v = dotView ?: return
        val lp = dotParams ?: return
        lp.flags = if (locked) {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        try { wm?.updateViewLayout(v, lp) } catch (e: Exception) {}
    }

    fun hideDot() {
        val v = dotView ?: return
        try { wm?.removeView(v) } catch (e: Exception) {}
        dotView = null
        dotParams = null
    }
}
