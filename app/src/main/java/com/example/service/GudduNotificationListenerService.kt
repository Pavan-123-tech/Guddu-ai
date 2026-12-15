package com.example.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val appPackage: String,
    val title: String,
    val text: String,
    val postedAtMillis: Long
)

class GudduNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty().trim()
        if (title.isBlank() && text.isBlank()) return

        val item = CapturedNotification(
            key = sbn.key,
            appPackage = sbn.packageName,
            title = title.ifBlank { sbn.packageName },
            text = text,
            postedAtMillis = sbn.postTime
        )
        _recentNotifications.value = (listOf(item) + _recentNotifications.value.filterNot { it.key == item.key }).take(15)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        _recentNotifications.value = _recentNotifications.value.filterNot { it.key == sbn.key }
    }

    companion object {
        private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }

        fun clearCaptured() {
            _recentNotifications.value = emptyList()
        }
    }
}
