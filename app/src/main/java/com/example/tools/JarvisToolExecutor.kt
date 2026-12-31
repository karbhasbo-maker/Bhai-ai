package com.example.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.ActionStatus
import com.example.data.ToolCommand
import com.example.data.ToolExecutionResult
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisToolExecutor(private val context: Context) {

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCallPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun execute(
        command: ToolCommand,
        directCallEnabled: Boolean,
        forceDialer: Boolean = false
    ): ToolExecutionResult {
        return when (command.tool.lowercase()) {
            "call_phone", "dial_number", "call" -> handleCall(command, directCallEnabled, forceDialer)
            "set_alarm", "alarm" -> handleSetAlarm(command)
            "set_timer", "timer" -> handleSetTimer(command)
            "open_app", "launch_app" -> handleOpenApp(command)
            "open_settings", "settings" -> handleOpenSettings(command)
            "web_search", "search" -> handleWebSearch(command)
            "open_url", "browser" -> handleOpenUrl(command)
            "device_status", "battery", "telemetry" -> handleDeviceStatus()
            "share_text", "share" -> handleShareText(command)
            else -> ToolExecutionResult(
                toolName = command.tool,
                status = ActionStatus.FAILED,
                summary = "Unsupported tool: ${command.tool}",
                details = "This action is not supported on this device."
            )
        }
    }

    private fun handleCall(
        command: ToolCommand,
        directCallEnabled: Boolean,
        forceDialer: Boolean
    ): ToolExecutionResult {
        val rawTarget = command.target.trim()
        val sanitizedNumber = rawTarget.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (sanitizedNumber.isBlank()) {
            // Open blank dialer truthfully with contact note
            val opened = safeStartActivity(Intent(Intent.ACTION_DIAL))
            return if (opened) {
                ToolExecutionResult(
                    toolName = "call_phone",
                    status = ActionStatus.COMPLETED,
                    summary = "Opened Phone dialer (no number provided for ${rawTarget.ifBlank { "contact" }})",
                    details = "Contact lookup requires entering the phone number."
                )
            } else {
                ToolExecutionResult(
                    toolName = "call_phone",
                    status = ActionStatus.FAILED,
                    summary = "No dialer app available on this device."
                )
            }
        }

        val telUri = Uri.parse("tel:$sanitizedNumber")

        if (directCallEnabled && !forceDialer) {
            if (!hasCallPhonePermission()) {
                return ToolExecutionResult(
                    toolName = "call_phone",
                    status = ActionStatus.PENDING_PERMISSION,
                    summary = "CALL_PHONE permission required to call $sanitizedNumber directly",
                    details = "Grant Phone permission for direct calling, or tap Open Dialer safely.",
                    requiredPermission = Manifest.permission.CALL_PHONE,
                    pendingCommand = command
                )
            }
            val placed = safeStartActivity(Intent(Intent.ACTION_CALL, telUri))
            return if (placed) {
                ToolExecutionResult(
                    toolName = "call_phone",
                    status = ActionStatus.COMPLETED,
                    summary = "Placed call to $sanitizedNumber",
                    details = "tel:$sanitizedNumber"
                )
            } else {
                ToolExecutionResult(
                    toolName = "call_phone",
                    status = ActionStatus.FAILED,
                    summary = "Could not launch phone call to $sanitizedNumber"
                )
            }
        }

        val opened = safeStartActivity(Intent(Intent.ACTION_DIAL, telUri))
        return if (opened) {
            ToolExecutionResult(
                toolName = "dial_number",
                status = ActionStatus.COMPLETED,
                summary = "Opened dialer with $sanitizedNumber ready",
                details = "Zero-permission ACTION_DIAL"
            )
        } else {
            ToolExecutionResult(
                toolName = "dial_number",
                status = ActionStatus.FAILED,
                summary = "No phone dialer app found on this device."
            )
        }
    }

    private fun handleSetAlarm(command: ToolCommand): ToolExecutionResult {
        if (command.hour !in 0..23 || command.minute !in 0..59) {
            return ToolExecutionResult(
                toolName = "set_alarm",
                status = ActionStatus.FAILED,
                summary = "Alarm time missing or invalid",
                details = "Specify hour (0-23) and minute (0-59)."
            )
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, command.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, command.label.ifBlank { "Jarvis Bhai Reminder" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val formattedTime = String.format(Locale.US, "%02d:%02d", command.hour, command.minute)
        val launched = safeStartActivity(intent)
        return if (launched) {
            ToolExecutionResult(
                toolName = "set_alarm",
                status = ActionStatus.COMPLETED,
                summary = "Dispatched alarm for $formattedTime (${command.label})",
                details = "Clock app opened to confirm alarm"
            )
        } else {
            ToolExecutionResult(
                toolName = "set_alarm",
                status = ActionStatus.FAILED,
                summary = "No Clock app found to handle alarm for $formattedTime"
            )
        }
    }

    private fun handleSetTimer(command: ToolCommand): ToolExecutionResult {
        val seconds = command.durationSeconds
        if (seconds <= 0) {
            return ToolExecutionResult(
                toolName = "set_timer",
                status = ActionStatus.FAILED,
                summary = "Timer duration must be greater than zero seconds"
            )
        }
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, command.label.ifBlank { "Jarvis Bhai Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val launched = safeStartActivity(intent)
        return if (launched) {
            ToolExecutionResult(
                toolName = "set_timer",
                status = ActionStatus.COMPLETED,
                summary = "Dispatched ${formatDuration(seconds)} timer",
                details = command.label
            )
        } else {
            ToolExecutionResult(
                toolName = "set_timer",
                status = ActionStatus.FAILED,
                summary = "No Clock app found to start timer"
            )
        }
    }

    private fun handleOpenApp(command: ToolCommand): ToolExecutionResult {
        val query = command.target.trim().lowercase()
        if (query.isBlank()) {
            return ToolExecutionResult(
                toolName = "open_app",
                status = ActionStatus.FAILED,
                summary = "No app name specified"
            )
        }

        // Handle special system shortcuts directly
        if (query in listOf("settings", "setting", "सेटिंग्स", "ছেটিংছ")) {
            return handleOpenSettings(command.copy(target = "general"))
        }
        if (query in listOf("camera", "कैमरा", "কেমেৰা")) {
            val camIntent = Intent("android.media.action.STILL_IMAGE_CAMERA")
            if (safeStartActivity(camIntent)) {
                return ToolExecutionResult(
                    toolName = "open_app",
                    status = ActionStatus.COMPLETED,
                    summary = "Opened Camera app"
                )
            }
        }
        if (query in listOf("phone", "dialer", "फ़ोन", "ফোন")) {
            if (safeStartActivity(Intent(Intent.ACTION_DIAL))) {
                return ToolExecutionResult(
                    toolName = "open_app",
                    status = ActionStatus.COMPLETED,
                    summary = "Opened Phone dialer"
                )
            }
        }

        // Match against Play-Policy-compliant launcher query list
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedApps = pm.queryIntentActivities(mainIntent, 0)
        val matched = resolvedApps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label == query || label.contains(query) || pkg.contains(query)
        }

        if (matched != null) {
            val pkg = matched.activityInfo.packageName
            val appName = matched.loadLabel(pm).toString()
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null && safeStartActivity(launchIntent)) {
                return ToolExecutionResult(
                    toolName = "open_app",
                    status = ActionStatus.COMPLETED,
                    summary = "Opened $appName",
                    details = pkg
                )
            }
        }

        return ToolExecutionResult(
            toolName = "open_app",
            status = ActionStatus.FAILED,
            summary = "App \"$query\" was not found or could not be opened on this device."
        )
    }

    private fun handleOpenSettings(command: ToolCommand): ToolExecutionResult {
        val action = when (command.target.trim().lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "battery", "power" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "notifications", "notification" -> Settings.ACTION_NOTIFICATION_ASSISTANT_SETTINGS
            "apps", "app" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val label = command.target.ifBlank { "System" }.replaceFirstChar { it.uppercase() }
        val launched = safeStartActivity(Intent(action)) ||
            safeStartActivity(Intent(Settings.ACTION_SETTINGS))
        return if (launched) {
            ToolExecutionResult(
                toolName = "open_settings",
                status = ActionStatus.COMPLETED,
                summary = "Opened $label Settings"
            )
        } else {
            ToolExecutionResult(
                toolName = "open_settings",
                status = ActionStatus.FAILED,
                summary = "Could not open Android Settings."
            )
        }
    }

    private fun handleWebSearch(command: ToolCommand): ToolExecutionResult {
        val query = command.target.trim()
        if (query.isBlank()) {
            return ToolExecutionResult(
                toolName = "web_search",
                status = ActionStatus.FAILED,
                summary = "Search query is empty"
            )
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val uri = Uri.parse("https://www.google.com/search?q=$encoded")
        return if (safeStartActivity(Intent(Intent.ACTION_VIEW, uri))) {
            ToolExecutionResult(
                toolName = "web_search",
                status = ActionStatus.COMPLETED,
                summary = "Opened web search for \"$query\"",
                details = uri.toString()
            )
        } else {
            ToolExecutionResult(
                toolName = "web_search",
                status = ActionStatus.FAILED,
                summary = "No browser app available for web search."
            )
        }
    }

    private fun handleOpenUrl(command: ToolCommand): ToolExecutionResult {
        val raw = command.target.trim()
        val uri = try {
            val normalized = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
            Uri.parse(normalized)
        } catch (_: Exception) {
            null
        }
        val scheme = uri?.scheme?.lowercase()
        if (uri == null || scheme !in listOf("http", "https")) {
            return ToolExecutionResult(
                toolName = "open_url",
                status = ActionStatus.FAILED,
                summary = "Invalid or unsupported URL: $raw"
            )
        }
        return if (safeStartActivity(Intent(Intent.ACTION_VIEW, uri))) {
            ToolExecutionResult(
                toolName = "open_url",
                status = ActionStatus.COMPLETED,
                summary = "Opened ${uri.host ?: raw}",
                details = uri.toString()
            )
        } else {
            ToolExecutionResult(
                toolName = "open_url",
                status = ActionStatus.FAILED,
                summary = "No browser app found to open link."
            )
        }
    }

    fun handleDeviceStatus(): ToolExecutionResult {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val isCharging = bm?.isCharging == true

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val networkLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
        val volPct = (mediaVol * 100) / maxVol

        val timeStr = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()).format(Date())
        val batteryStr = if (batteryPct in 0..100) {
            "$batteryPct%${if (isCharging) " (Charging)" else ""}"
        } else {
            "Unavailable"
        }

        val summary = "Battery $batteryStr • $networkLabel • Media $volPct%"
        return ToolExecutionResult(
            toolName = "device_status",
            status = ActionStatus.COMPLETED,
            summary = summary,
            details = timeStr
        )
    }

    private fun handleShareText(command: ToolCommand): ToolExecutionResult {
        val body = command.target.trim().ifBlank { command.notes.trim() }
        if (body.isBlank()) {
            return ToolExecutionResult(
                toolName = "share_text",
                status = ActionStatus.FAILED,
                summary = "Nothing to share"
            )
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(sendIntent, "Share via Jarvis Bhai")
        return if (safeStartActivity(chooser)) {
            ToolExecutionResult(
                toolName = "share_text",
                status = ActionStatus.COMPLETED,
                summary = "Opened Android share sheet"
            )
        } else {
            ToolExecutionResult(
                toolName = "share_text",
                status = ActionStatus.FAILED,
                summary = "Unable to open share sheet."
            )
        }
    }

    fun openAppPermissionSettings(): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return safeStartActivity(intent)
    }

    private fun safeStartActivity(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun formatDuration(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return when {
            mins > 0 && secs > 0 -> "${mins}m ${secs}s"
            mins > 0 -> "${mins} min"
            else -> "${secs} sec"
        }
    }
}
