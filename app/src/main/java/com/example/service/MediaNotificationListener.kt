package com.example.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService

class MediaNotificationListener : NotificationListenerService() {

    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, MediaNotificationListener::class.java)
        }
    }
}
