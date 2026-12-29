package com.example.kilo.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.example.kilo.R
import com.google.common.collect.ImmutableList

@UnstableApi
class VybeMediaNotificationProvider(
    private val context: Context,
    @DrawableRes smallIconResId: Int = R.drawable.ic_launcher_foreground
) : MediaNotification.Provider {
    companion object {
        private const val NOTIF_ID = 4041
        private const val NOTIF_CHANNEL_ID = "vybe_playback_channel"
        private const val ACTION_CLOSE_APP = "com.example.kilo.ACTION_CLOSE_APP"
        private const val EXTRA_MEDIA_NOTIFICATION_DELETE_INTENT = "com.example.kilo.EXTRA_MEDIA_NOTIFICATION_DELETE_INTENT"
    }

    private val delegate =
        DefaultMediaNotificationProvider(
            context,
            { NOTIF_ID },
            NOTIF_CHANNEL_ID,
            R.string.app_name,
        ).apply {
            setSmallIcon(smallIconResId)
        }

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val mediaNotification =
            delegate.createNotification(
                mediaSession,
                mediaButtonPreferences,
                actionFactory,
                onNotificationChangedCallback,
            )

        val originalDeleteIntent = mediaNotification.notification.deleteIntent ?: return mediaNotification
        mediaNotification.notification.deleteIntent =
            PendingIntent.getService(
                context,
                mediaNotification.notificationId,
                Intent(context, com.example.kilo.VybeMediaService::class.java).apply {
                    action = ACTION_CLOSE_APP
                    putExtra(
                        EXTRA_MEDIA_NOTIFICATION_DELETE_INTENT,
                        originalDeleteIntent,
                    )
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return mediaNotification
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        delegate.getNotificationChannelInfo()
}