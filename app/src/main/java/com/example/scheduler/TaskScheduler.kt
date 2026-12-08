package com.example.scheduler

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ScheduledTask

class TaskScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun scheduleTask(task: ScheduledTask): Boolean {
        val am = alarmManager ?: return false
        val intent = Intent(context, ScheduledTaskReceiver::class.java).apply {
            action = ScheduledTaskReceiver.ACTION_EXECUTE_SCHEDULED_TASK
            putExtra(ScheduledTaskReceiver.EXTRA_TASK_ID, task.id)
            putExtra(ScheduledTaskReceiver.EXTRA_TASK_TITLE, task.title)
            putExtra(ScheduledTaskReceiver.EXTRA_TARGET_NAME, task.targetName)
            putExtra(ScheduledTaskReceiver.EXTRA_PHONE_NUMBER, task.phoneNumber)
            putExtra(ScheduledTaskReceiver.EXTRA_ACTION_TYPE, task.actionType.name)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            task.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    task.triggerAtMillis,
                    pendingIntent
                )
            } else {
                am.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    task.triggerAtMillis,
                    pendingIntent
                )
            }
            true
        }.getOrElse {
            runCatching {
                am.set(AlarmManager.RTC_WAKEUP, task.triggerAtMillis, pendingIntent)
                true
            }.getOrDefault(false)
        }
    }

    fun cancelTask(task: ScheduledTask) {
        val am = alarmManager ?: return
        val intent = Intent(context, ScheduledTaskReceiver::class.java).apply {
            action = ScheduledTaskReceiver.ACTION_EXECUTE_SCHEDULED_TASK
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            task.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.cancel(pendingIntent) }
    }

    companion object {
        fun triggerPhoneCall(context: Context, phoneNumber: String): Boolean {
            val cleaned = phoneNumber.replace(Regex("[^+0-9*#]"), "")
            if (cleaned.isBlank()) return false

            val hasCallPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED

            val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val callIntent = Intent(action, Uri.parse("tel:$cleaned")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(callIntent)
                true
            }.getOrElse {
                val dialFallback = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    context.startActivity(dialFallback)
                    true
                }.getOrDefault(false)
            }
        }
    }
}
