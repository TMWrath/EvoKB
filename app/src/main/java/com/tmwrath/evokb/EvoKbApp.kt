package com.tmwrath.evokb

import android.app.Application

/**
 * Process-wide Application. Its [onCreate] runs once when the app process starts — for the keyboard
 * service and the settings activities alike — which is exactly where we install the crash handler so
 * uncaught exceptions anywhere (including inside the IME) get written to a report file.
 */
class EvoKbApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        KeyboardPrefs.migrateSupersededPrefs(this)
    }
}
