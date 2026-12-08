package com.example.scheduler

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.MayaLocalStore
import com.example.model.ScheduledActionType

class ScheduledTaskReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty().ifBlank { "माया शेड्यूल्ड टास्क" }
        val targetName = intent.getStringExtra(EXTRA_TARGET_NAME).orEmpty()
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).orEmpty()
        val actionTypeName = intent.getStringExtra(EXTRA_ACTION_TYPE) ?: ScheduledActionType.CALL.name
        val actionType = runCatching { ScheduledActionType.valueOf(actionTypeName) }
            .getOrDefault(ScheduledActionType.CALL)

        // Acquire brief wake lock to reliably deliver alert
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "maya:scheduled_task_wakelock"
        )
        runCatching { wakeLock?.acquire(5_000L) }

        if (taskId.isNotBlank()) {
            MayaLocalStore(context).markTaskCompleted(taskId)
        }

        // Notify active app UI if running
        val uiBroadcast = Intent(ACTION_TASK_TRIGGERED_UI).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
            putExtra(EXTRA_TARGET_NAME, targetName)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_ACTION_TYPE, actionType.name)
        }
        context.sendBroadcast(uiBroadcast)

        // Post high-priority notification with alert sound and action button
        showTaskNotification(context, taskId, title, targetName, phoneNumber, actionType)

        // Attempt direct call / dial trigger if phone number is available
        if (actionType == ScheduledActionType.CALL && phoneNumber.isNotBlank()) {
            TaskScheduler.triggerPhoneCall(context, phoneNumber)
        }

        runCatching {
            if (wakeLock?.isHeld == true) wakeLock.release()
        }
    }

    private fun showTaskNotification(
        context: Context,
        taskId: String,
        title: String,
        targetName: String,
        phoneNumber: String,
        actionType: ScheduledActionType
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Maya Scheduled Calls & Timers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "शेड्यूल्ड कॉल और रिमाइंडर अलार्म नोटिफिकेशन"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_TARGET_NAME, targetName)
            putExtra(EXTRA_ACTION_TYPE, actionType.name)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = when {
            actionType == ScheduledActionType.CALL && phoneNumber.isNotBlank() ->
                "${targetName.ifBlank { phoneNumber }} पर कॉल का समय हो गया है।"
            else -> title
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Maya • समय पूरा हुआ")
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setContentIntent(contentPi)

        if (actionType == ScheduledActionType.CALL && phoneNumber.isNotBlank()) {
            val hasCallPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            val callIntent = Intent(
                if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                Uri.parse("tel:$phoneNumber")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val callPi = PendingIntent.getActivity(
                context,
                taskId.hashCode() + 7,
                callIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.sym_action_call, "कॉल लगाएं", callPi)
        }

        manager.notify(taskId.hashCode().and(0x7fffffff), builder.build())
    }

    companion object {
        const val CHANNEL_ID = "maya_scheduled_tasks"
        const val ACTION_EXECUTE_SCHEDULED_TASK = "com.akshay.maya.ACTION_EXECUTE_SCHEDULED_TASK"
        const val ACTION_TASK_TRIGGERED_UI = "com.akshay.maya.ACTION_TASK_TRIGGERED_UI"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_TARGET_NAME = "extra_target_name"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_ACTION_TYPE = "extra_action_type"
    }
}
