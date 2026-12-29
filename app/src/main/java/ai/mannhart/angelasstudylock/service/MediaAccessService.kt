package ai.mannhart.angelasstudylock.service

import android.service.notification.NotificationListenerService

/**
 * Does nothing itself: Android only lets apps with notification access see and pause the
 * media sessions of other apps, and that access is granted to a listener service. The
 * manifest opts out of all notification types, so it doesn't receive any notifications.
 */
class MediaAccessService : NotificationListenerService()
