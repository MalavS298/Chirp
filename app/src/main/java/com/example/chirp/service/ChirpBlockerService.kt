package com.example.chirp.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.chirp.ChirpApplication
import com.example.chirp.ui.BlockedActivity
import kotlinx.coroutines.launch

/**
 * Monitors foreground app launches in real time (like Opal / Bloom / Brick) and displays
 * the Chirp focus shield immediately when a blocked app is opened during a focus session
 * or after hitting a group's daily limit.
 */
class ChirpBlockerService : AccessibilityService() {

    private var lastForegroundPkg: String? = null
    private var lastForegroundAt: Long = 0L
    private var lastBlockedLaunchAt: Long = 0L
    private var lastBlockedPkg: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val app = (applicationContext as? ChirpApplication) ?: return
        val now = System.currentTimeMillis()

        // Credit time spent in previous app
        val prev = lastForegroundPkg
        if (prev != null && prev != pkg && lastForegroundAt > 0L) {
            val elapsedSec = ((now - lastForegroundAt) / 1000.0).coerceIn(0.0, 3600.0)
            if (elapsedSec >= 2.0) {
                app.recordForegroundTick(prev, elapsedSec)
            }
        }
        lastForegroundPkg = pkg
        lastForegroundAt = now

        // Trigger background sync opportunistically (throttled inside SupabaseSyncManager)
        app.appScope.launch { app.syncManager.run(force = false) }

        val blockInfo = app.getBlockReason(pkg) ?: return

        // Avoid launching BlockedActivity multiple times within 1.2s for the same app
        if (lastBlockedPkg == pkg && now - lastBlockedLaunchAt < 1200L) return
        lastBlockedPkg = pkg
        lastBlockedLaunchAt = now

        val intent = Intent(this, BlockedActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(BlockedActivity.EXTRA_PACKAGE, blockInfo.packageName)
            putExtra(BlockedActivity.EXTRA_APP_LABEL, blockInfo.appLabel)
            putExtra(BlockedActivity.EXTRA_GROUP_NAME, blockInfo.groupName)
            putExtra(BlockedActivity.EXTRA_IS_SESSION, blockInfo.isFocusSession)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {
        // No-op
    }
}
