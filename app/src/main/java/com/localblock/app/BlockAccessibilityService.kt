package com.localblock.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executors

/**
 * Watches foreground window changes to:
 * 1. Return the user to the home screen if a blocked app is opened during an active session.
 * 2. Record foreground app usage sessions asynchronously in [UsageLogStore].
 */
class BlockAccessibilityService : AccessibilityService() {

    private lateinit var sessionStore: BlockSessionStore
    private lateinit var usageLogStore: UsageLogStore
    private val logExecutor = Executors.newSingleThreadExecutor()

    private var currentForegroundPkg: String? = null
    private var currentStartEpochMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        sessionStore = BlockSessionStore(this)
        usageLogStore = UsageLogStore(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }
        val foregroundPackage = event.packageName?.toString() ?: return
        val now = System.currentTimeMillis()

        val prevPkg = currentForegroundPkg
        if (prevPkg != foregroundPackage) {
            if (prevPkg != null && prevPkg != packageName) {
                val start = currentStartEpochMs
                val duration = now - start
                if (duration > 0L) {
                    logExecutor.execute {
                        usageLogStore.recordSession(prevPkg, start, duration)
                    }
                }
            }
            currentForegroundPkg = foregroundPackage
            currentStartEpochMs = now
        }

        if (foregroundPackage == packageName) return

        if (sessionStore.isBlockingActive(now) && foregroundPackage in sessionStore.blockedPackages) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {
        flushCurrentSession()
    }

    override fun onDestroy() {
        flushCurrentSession()
        logExecutor.shutdown()
        super.onDestroy()
    }

    private fun flushCurrentSession() {
        val pkg = currentForegroundPkg ?: return
        val start = currentStartEpochMs
        val now = System.currentTimeMillis()
        currentForegroundPkg = null
        currentStartEpochMs = 0L
        if (pkg != packageName && start > 0L) {
            val duration = now - start
            if (duration > 0L) {
                logExecutor.execute {
                    usageLogStore.recordSession(pkg, start, duration)
                }
            }
        }
    }
}
