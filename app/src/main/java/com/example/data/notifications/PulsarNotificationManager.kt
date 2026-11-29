package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.CallType

class PulsarNotificationManager(context: Context) {
    private val appContext = context.applicationContext

    companion object {
        const val CHANNEL_MESSAGES = "pulsarchat_messages"
        const val CHANNEL_CALLS = "pulsarchat_calls"
    }

    init {
        createChannels()
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                appContext.getString(R.string.notif_channel_messages_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = appContext.getString(R.string.notif_channel_messages_desc)
                enableVibration(true)
            }

            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                appContext.getString(R.string.notif_channel_calls_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = appContext.getString(R.string.notif_channel_calls_desc)
                enableVibration(true)
            }

            nm.createNotificationChannel(msgChannel)
            nm.createNotificationChannel(callChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewMessage(convId: String, senderName: String, preview: String) {
        if (!hasNotificationPermission()) return
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_conv_id", convId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            convId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_pulsarchat_icon)
            .setContentTitle("$senderName • Cifrado E2EE")
            .setContentText(preview)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(convId.hashCode(), notification)
        } catch (_: SecurityException) {
        }
    }

    fun notifyIncomingCall(callId: String, callerName: String, callType: CallType) {
        if (!hasNotificationPermission()) return
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_call_id", callId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            callId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = if (callType == CallType.VIDEO) "Videollamada entrante" else "Llamada de voz entrante"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_pulsarchat_icon)
            .setContentTitle(label)
            .setContentText("$callerName • Cifrado E2EE")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(callId.hashCode(), notification)
        } catch (_: SecurityException) {
        }
    }
}
