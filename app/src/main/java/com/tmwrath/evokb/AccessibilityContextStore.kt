package com.tmwrath.evokb

import android.graphics.Bitmap

/** In-memory only bridge between the opt-in AccessibilityService and the IME UI. */
object AccessibilityContextStore {
    @Volatile private var bitmap: Bitmap? = null
    @Volatile var expectedPackage: String? = null
        private set
    @Volatile var contextText: String = ""
        private set
    @Volatile var packageName: String? = null
        private set
    @Volatile var capturedAtMs: Long = 0L
        private set

    var onChanged: (() -> Unit)? = null

    fun setExpectedPackage(value: String?) {
        expectedPackage = value?.takeIf { it.isNotBlank() }
        // Do not clear a valid frame merely because Android is between editor callbacks.
        // A newly expected app simply won't receive the old app's bitmap.
        onChanged?.invoke()
    }

    @Synchronized
    fun update(image: Bitmap, sourcePackage: String?) {
        val expected = expectedPackage
        if (expected != null && sourcePackage != expected) {
            if (!image.isRecycled) image.recycle()
            return
        }
        val old = bitmap
        bitmap = image
        packageName = sourcePackage
        capturedAtMs = android.os.SystemClock.elapsedRealtime()
        if (old !== image && old?.isRecycled == false) old.recycle()
        onChanged?.invoke()
    }

    fun snapshotFor(expectedPackage: String?, landscape: Boolean? = null): Bitmap? {
        if (expectedPackage.isNullOrBlank() || packageName != expectedPackage) return null
        val image = bitmap?.takeUnless { it.isRecycled } ?: return null
        if (landscape != null && (image.width > image.height) != landscape) return null
        return image
    }

    fun updateContextText(sourcePackage: String?, text: String) {
        val expected = expectedPackage
        if (expected != null && sourcePackage != expected) return
        val normalized = text.trim().take(12_000)
        // Android apps commonly detach/rebuild their accessibility tree during
        // animation, rotation, and list recycling. A transient empty traversal must
        // never erase the last valid context for the same editor package.
        if (normalized.isEmpty() || (packageName == sourcePackage && contextText == normalized)) return
        packageName = sourcePackage
        contextText = normalized
        capturedAtMs = android.os.SystemClock.elapsedRealtime()
        onChanged?.invoke()
    }

    fun textFor(expectedPackage: String?): String {
        if (expectedPackage.isNullOrBlank() || packageName != expectedPackage) return ""
        return contextText
    }

    @Synchronized
    fun clear() {
        bitmap?.takeUnless { it.isRecycled }?.recycle()
        bitmap = null
        packageName = null
        capturedAtMs = 0L
        onChanged?.invoke()
    }
}
