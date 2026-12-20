package fr.tofpon.mentor

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService

internal data class Notice(val app: String, val title: String, val preview: String,
                               val time: Long, val open: PendingIntent?)

class NoticeListener : NotificationListenerService() {
    override fun onListenerConnected() { current = this }
    override fun onListenerDisconnected() { if (current === this) current = null }
    override fun onDestroy() {
        onListenerDisconnected()
        super.onDestroy()
    }

    companion object {
        @Volatile private var current: NoticeListener? = null

        fun enabled(context: Context) = context.getSystemService(NotificationManager::class.java)!!
            .isNotificationListenerAccessGranted(ComponentName(context, NoticeListener::class.java))

        // Snapshot only. Never log or persist the content, never inspect other apps' extras.
        internal fun snapshot(context: Context, selected: Set<String>): List<Notice>? {
            if (selected.isEmpty() || !context.canListen() || !enabled(context)) return null
            val active = current?.activeNotifications ?: return null
            return notices(context, selected, active.toList())
        }

        internal fun notices(context: Context, selected: Set<String>,
                             active: List<android.service.notification.StatusBarNotification>): List<Notice> {
            val own = android.os.Process.myUserHandle()
            val allowed = active.filter { it.user == own && it.packageName in selected && !it.isOngoing &&
                it.notification.visibility != Notification.VISIBILITY_SECRET }
            val groups = allowed.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
                .map { it.groupKey }.toSet()
            return allowed.sortedByDescending { it.postTime }.mapNotNull {
                val n = it.notification
                if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 && it.groupKey in groups) return@mapNotNull null
                val pm = context.packageManager
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it.packageName, 0)).toString() }
                    .getOrDefault(it.packageName)
                val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(120)
                val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().take(220)
                Notice(app, title.ifBlank { app }, body, it.postTime, n.contentIntent?.takeIf { p -> p.isActivity && p.creatorPackage == it.packageName })
            }
        }
    }
}
