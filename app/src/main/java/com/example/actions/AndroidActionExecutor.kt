package com.example.actions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class ActionExecutionResult(
    val success: Boolean,
    val message: String
)

object AndroidActionExecutor {

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Guddu AI Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Clock app opened to confirm alarm at %02d:%02d.".format(hour, minute))
    }

    fun dialPhone(context: Context, phone: String): ActionExecutionResult {
        val uri = if (phone.isNotBlank()) Uri.parse("tel:${Uri.encode(phone)}") else Uri.parse("tel:")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Phone dialer opened for confirmation.")
    }

    fun draftSms(context: Context, phone: String, message: String): ActionExecutionResult {
        val target = if (phone.isNotBlank()) "smsto:${Uri.encode(phone)}" else "smsto:"
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(target)).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Messages app opened with your drafted SMS.")
    }

    fun createCalendarEvent(context: Context, title: String, description: String): ActionExecutionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Guddu AI Event" })
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Calendar opened to save '$title'.")
    }

    fun searchWeb(context: Context, query: String): ActionExecutionResult {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Opened web search for '$query'.")
    }

    fun openUrl(context: Context, url: String): ActionExecutionResult {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Opened $safeUrl.")
    }

    fun openSettings(context: Context, target: String): ActionExecutionResult {
        val action = when (target.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "notifications" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Opened device settings.")
    }

    fun openContacts(context: Context): ActionExecutionResult {
        val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, intent, "Opened Contacts.")
    }

    fun shareText(context: Context, text: String): ActionExecutionResult {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, "Share via Guddu AI").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(context, chooser, "Opened share sheet.")
    }

    fun openInstalledApp(context: Context, appName: String): ActionExecutionResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val needle = appName.trim().lowercase()
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            label == needle || label.contains(needle)
        } ?: return ActionExecutionResult(false, "Could not find an installed app matching '$appName'.")

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ActionExecutionResult(false, "Cannot launch '$appName'.")

        return launchIntent(context, launch, "Opening ${match.loadLabel(pm)}.")
    }

    private fun launchIntent(context: Context, intent: Intent, successMsg: String): ActionExecutionResult {
        return try {
            context.startActivity(intent)
            ActionExecutionResult(true, successMsg)
        } catch (_: ActivityNotFoundException) {
            ActionExecutionResult(false, "No compatible app found on this device for that action.")
        } catch (e: Exception) {
            ActionExecutionResult(false, "Action could not be completed: ${e.localizedMessage}")
        }
    }
}
