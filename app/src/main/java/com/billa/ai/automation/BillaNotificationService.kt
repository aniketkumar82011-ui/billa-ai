package com.billa.ai.automation

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SimpleNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long
)

/**
 * Optional Notification Listener Service.
 * Only active if the user explicitly enables it in Android Settings -> Notification Access.
 * Keeps at most 15 recent notification summaries in memory only (never uploaded automatically).
 */
class BillaNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshActive()
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActive()
    }

    private fun refreshActive() {
        try {
            val items = activeNotifications
                ?.sortedByDescending { it.postTime }
                ?.take(15)
                ?.mapNotNull { sbn ->
                    val extras = sbn.notification?.extras ?: return@mapNotNull null
                    val title = extras.getString("android.title").orEmpty()
                    val text = extras.getCharSequence("android.text")?.toString().orEmpty()
                    if (title.isBlank() && text.isBlank()) null
                    else SimpleNotification(
                        packageName = sbn.packageName.orEmpty(),
                        title = title,
                        text = text,
                        postTime = sbn.postTime
                    )
                }
                .orEmpty()
            _recentNotifications.value = items
        } catch (_: Exception) {}
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<SimpleNotification>>(emptyList())
        val recentNotifications: StateFlow<List<SimpleNotification>> = _recentNotifications.asStateFlow()
    }
}
