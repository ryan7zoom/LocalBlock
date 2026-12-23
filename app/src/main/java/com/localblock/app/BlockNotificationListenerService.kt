package com.localblock.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Cancels notifications posted by blocked apps while a LocalBlock session is active.
 */
class BlockNotificationListenerService : NotificationListenerService() {

    private lateinit var sessionStore: BlockSessionStore

    override fun onCreate() {
        super.onCreate()
        sessionStore = BlockSessionStore(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        if (sessionStore.isBlockingActive() && pkg in sessionStore.blockedPackages) {
            cancelNotification(sbn.key)
        }
    }
}
