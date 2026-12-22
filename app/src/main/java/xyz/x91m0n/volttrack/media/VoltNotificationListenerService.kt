package xyz.x91m0n.volttrack.media

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import xyz.x91m0n.volttrack.VoltTrackApp

class VoltNotificationListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        (applicationContext as? VoltTrackApp)?.mediaMonitor?.onSystemListenerConnected()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        (applicationContext as? VoltTrackApp)?.mediaMonitor?.refreshPermissionState()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit
}
