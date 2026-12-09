package com.example.cipherchat.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.cipherchat.data.local.TokenManager

object NotificationHelper {

    private const val CHANNEL_ID = "cipherchat_alerts_channel"
    private var lastNotifiedMessageId: String? = null
    private var activeRingtone: Ringtone? = null

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "In-App & Call Alerts"
            val descriptionText = "Notifications for incoming messages and calls"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun notifyIncomingMessage(context: Context, messageId: String, senderName: String, messageText: String) {
        if (lastNotifiedMessageId == messageId) return
        lastNotifiedMessageId = messageId

        val tokenManager = TokenManager.getInstance(context)
        val user = tokenManager.currentUser.value
        val inAppAlerts = user?.settings?.notifications?.inAppAlerts ?: true

        if (!inAppAlerts) return

        // Play default notification sound natively handled by Android System
        try {
            val notificationUri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = android.media.RingtoneManager.getRingtone(context, notificationUri)
            ringtone.play()
        } catch (e: Exception) {
            // Ignore if custom ROMs strip the default tone
        }

        // Send system notification
        createChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(senderName)
            .setContentText(messageText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(messageId.hashCode(), builder.build())
    }

    fun notifyIncomingCall(context: Context, callId: String, callerName: String, callType: String) {
        val tokenManager = TokenManager.getInstance(context)
        val user = tokenManager.currentUser.value
        val inAppAlerts = user?.settings?.notifications?.inAppAlerts ?: true

        if (!inAppAlerts) return

        stopRingtone()

        // Play call ringtone
        try {
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            activeRingtone = RingtoneManager.getRingtone(context, ringtoneUri)
            activeRingtone?.play()
        } catch (e: Exception) {
            // ignore
        }

        // Send notification
        createChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Incoming ${callType.uppercase()} Call")
            .setContentText("$callerName is calling you...")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(callId.hashCode(), builder.build())
    }

    fun notifySmsOtp(context: Context, phoneNumber: String, code: String) {
        createChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("📱 CipherChat Verification Code")
            .setContentText("Your OTP code for $phoneNumber is: $code")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(phoneNumber.hashCode(), builder.build())
    }

    fun stopRingtone() {
        try {
            activeRingtone?.stop()
        } catch (e: Exception) {
            // ignore
        }
        activeRingtone = null
    }
}
