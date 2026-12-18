package com.tmwrath.evokb

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Explicitly opt-in, local-only context capture for the landscape Side Dock.
 * Screenshots are held only in process memory by [AccessibilityContextStore].
 */
class EvoKbContextAccessibilityService : AccessibilityService() {
    companion object {
        private const val TAG = "EvoKBContextCapture"
        private const val CLEAN_FRAME_STABILIZE_MS = 900L
        @Volatile private var activeInstance: EvoKbContextAccessibilityService? = null

        fun requestTextContext(sourcePackage: String): Boolean {
            val service = activeInstance ?: return false
            service.handler.post { service.extractVisibleText(sourcePackage, force = true) }
            return true
        }

        fun requestExplicitCapture(sourcePackage: String, completion: (Boolean) -> Unit): Boolean {
            val service = activeInstance ?: return false
            service.handler.post {
                service.pendingPackage = sourcePackage
                service.capture(sourcePackage, explicit = true, completion = completion)
            }
            return true
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pendingPackage: String? = null
    private var captureInFlight = false
    private var lastCaptureMs = 0L
    private var lastTextExtractMs = 0L

    private val captureRunnable = Runnable {
        val source = pendingPackage ?: return@Runnable
        if (source == packageName || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@Runnable
        if (isImeWindowVisible()) {
            Log.d(TAG, "skip source=$source reason=ime-visible")
            return@Runnable
        }
        if (hasScreenshotOverlay()) {
            Log.d(TAG, "skip source=$source reason=screenshot-overlay")
            return@Runnable
        }
        Log.d(TAG, "attempt-stable source=$source")
        capture(source)
    }

    private fun isImeWindowVisible(): Boolean = runCatching {
        windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    }.getOrDefault(true)

    private fun hasScreenshotOverlay(): Boolean = runCatching {
        windows.any { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
            val title = window.title?.toString().orEmpty()
            val rootPackage = window.root?.packageName?.toString().orEmpty()
            (title.contains("screenshot", ignoreCase = true) ||
                title.contains("screen capture", ignoreCase = true) ||
                (rootPackage == "com.android.systemui" && title.contains("edit", ignoreCase = true)))
        }
    }.getOrDefault(true)

    private fun extractVisibleText(sourcePackage: String, force: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && now - lastTextExtractMs < 250L) return
        lastTextExtractMs = now

        val root = windows.asSequence()
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
            .firstOrNull { it.packageName?.toString() == sourcePackage }
            ?: rootInActiveWindow?.takeIf { it.packageName?.toString() == sourcePackage }
            ?: return

        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        val seen = LinkedHashSet<String>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 600 && seen.sumOf { it.length } < 12_000) {
            val node = queue.removeFirst()
            visited++
            if (!node.isPassword && node.isVisibleToUser) {
                listOf(node.text, node.contentDescription)
                    .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
                    .forEach { seen.add(it) }
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::addLast)
            }
        }
        val result = seen.joinToString("\n\n").take(12_000)
        Log.d(TAG, "text-context source=$sourcePackage nodes=$visited chars=${result.length}")
        AccessibilityContextStore.updateContextText(sourcePackage, result)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        Log.i(TAG, "service-connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val source = event?.packageName?.toString()?.takeIf { it.isNotBlank() }
        val expected = AccessibilityContextStore.expectedPackage
        val isUnrelatedTransition = expected != null && source != null && source != expected
        val isInfrastructureEvent = source == packageName || source == "com.android.systemui" || source == null || isUnrelatedTransition

        if (!isInfrastructureEvent) pendingPackage = source
        if (expected != null) pendingPackage = expected
        // SystemUI/IME window-change events are exactly what tell us the keyboard has
        // disappeared. Keep the last real app package and retry rather than discarding.
        if (pendingPackage == null) return
        extractVisibleText(pendingPackage!!)
        // Screenshot capture is intentionally disabled for Side Dock. Accessibility
        // text remains live while the IME is visible and cannot recurse visually.
    }

    private fun capture(
        sourcePackage: String,
        explicit: Boolean = false,
        completion: ((Boolean) -> Unit)? = null
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || captureInFlight || (!explicit && isImeWindowVisible())) {
            completion?.invoke(false)
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!explicit && now - lastCaptureMs < 350L) {
            completion?.invoke(false)
            return
        }
        captureInFlight = true
        lastCaptureMs = now
        Log.i(TAG, "capture-start source=$sourcePackage explicit=$explicit ime=${isImeWindowVisible()}")
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    captureInFlight = false
                    val buffer = screenshot.hardwareBuffer
                    try {
                        val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        if (hardware == null) {
                            completion?.invoke(false)
                            return
                        }
                        val safeCopy = hardware.copy(Bitmap.Config.ARGB_8888, false)
                        if (safeCopy != null) {
                            Log.i(TAG, "success source=$sourcePackage size=${safeCopy.width}x${safeCopy.height}")
                            AccessibilityContextStore.update(safeCopy, sourcePackage)
                            completion?.invoke(true)
                        } else {
                            completion?.invoke(false)
                        }
                    } finally {
                        buffer.close()
                    }
                }

                override fun onFailure(errorCode: Int) {
                    captureInFlight = false
                    Log.w(TAG, "failure source=$sourcePackage errorCode=$errorCode")
                    completion?.invoke(false)
                    // Secure windows intentionally land here. Never retain a previous app's
                    // frame under a new package identity.
                    if (pendingPackage == sourcePackage) AccessibilityContextStore.clear()
                }
            })
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        handler.removeCallbacksAndMessages(null)
        AccessibilityContextStore.clear()
        super.onDestroy()
    }
}
