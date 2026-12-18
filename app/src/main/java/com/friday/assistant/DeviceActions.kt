package com.friday.assistant

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.util.Locale

class DeviceActions(private val context: Context) {

    fun setFlashlight(turnOn: Boolean): String {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var targetId: String? = null
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                if (hasFlash && facingBack) {
                    targetId = id
                    break
                }
            }
            if (targetId == null && cm.cameraIdList.isNotEmpty()) {
                targetId = cm.cameraIdList[0]
            }
            if (targetId != null) {
                cm.setTorchMode(targetId, turnOn)
                if (turnOn) "Flashlight on kar di, Boss." else "Flashlight band kar di, Boss."
            } else {
                "Is phone mein flashlight camera nahi mila."
            }
        } catch (e: Exception) {
            "Flashlight control nahi ho paya: ${e.localizedMessage ?: "error"}"
        }
    }

    fun adjustVolume(action: String, percent: Int? = null): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return when (action) {
            "up" -> {
                val next = (curVol + (maxVol / 5).coerceAtLeast(1)).coerceAtMost(maxVol)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
                "Volume badha diya, ab ${(next * 100) / maxVol} percent hai."
            }
            "down" -> {
                val next = (curVol - (maxVol / 5).coerceAtLeast(1)).coerceAtLeast(0)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
                "Volume kam kar diya, ab ${(next * 100) / maxVol} percent hai."
            }
            "max" -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, AudioManager.FLAG_SHOW_UI)
                "Media volume full 100 percent kar diya."
            }
            "mute" -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                "Awaaz mute kar di, Boss."
            }
            "set" -> {
                val p = (percent ?: 50).coerceIn(0, 100)
                val target = (maxVol * p) / 100
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                "Volume $p percent set kar diya."
            }
            else -> "Volume action samajh nahi aaya."
        }
    }

    fun setRingerMode(mode: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            when (mode) {
                "silent" -> {
                    if (!nm.isNotificationPolicyAccessGranted) {
                        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        "Vibrate mode on kar diya. Full silent ke liye DND permission chahiye."
                    } else {
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        "Phone silent mode par kar diya."
                    }
                }
                "vibrate" -> {
                    am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    "Phone vibrate mode par kar diya."
                }
                else -> {
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    "Phone normal ring mode par kar diya."
                }
            }
        } catch (_: Exception) {
            "Ringer mode badalne ke liye Do Not Disturb permission on karni hogi."
        }
    }

    fun setBrightness(percent: Int): String {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return "Brightness control ke liye Modify System Settings permission on kar do."
        }
        val p = percent.coerceIn(5, 100)
        val value = (p * 255) / 100
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return "Screen brightness $p percent kar di."
    }

    fun findContactNumber(queryName: String): Pair<String, String>? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val target = queryName.lowercase(Locale.ROOT).trim()
        if (target.isEmpty()) return null

        var bestMatch: Pair<String, String>? = null
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            null
        )
        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                val name = it.getString(nameIdx) ?: continue
                val num = it.getString(numIdx) ?: continue
                val lower = name.lowercase(Locale.ROOT)
                if (lower == target) {
                    return Pair(name, num)
                }
                if (lower.contains(target) && bestMatch == null) {
                    bestMatch = Pair(name, num)
                }
            }
        }
        return bestMatch
    }

    fun callContactOrNumber(rawTarget: String, memory: LocalMemory): String {
        val digits = rawTarget.replace(Regex("[^0-9+]"), "")
        if (digits.length >= 10) {
            return placeCall(digits, digits)
        }
        val mappedName = memory.getRelation(rawTarget) ?: rawTarget
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "Contacts permission nahi mili hai. Upar ACCESS button se permission allow karo."
        }
        val found = findContactNumber(mappedName)
            ?: return "$mappedName naam ka contact phone mein nahi mila."
        return placeCall(found.first, found.second)
    }

    private fun placeCall(displayName: String, phoneNumber: String): String {
        val cleanNum = phoneNumber.replace(" ", "")
        val hasCallPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val intent = Intent(if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$cleanNum")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return if (hasCallPerm) "$displayName ko call laga rahi hoon, Boss." else "$displayName ka number dialer mein khol diya."
    }

    fun sendWhatsApp(contactQuery: String, message: String, memory: LocalMemory): String {
        val mapped = memory.getRelation(contactQuery) ?: contactQuery
        val digits = mapped.replace(Regex("[^0-9]"), "")
        val (name, rawNumber) = if (digits.length >= 10) {
            Pair(digits, digits)
        } else {
            val found = findContactNumber(mapped)
                ?: return "$mapped ka number contacts mein nahi mila."
            found
        }

        var clean = rawNumber.replace(Regex("[^0-9]"), "")
        if (clean.length == 10) clean = "91$clean"

        return try {
            val encodedMsg = URLEncoder.encode(message, "UTF-8")
            val uri = Uri.parse("https://api.whatsapp.com/send?phone=$clean&text=$encodedMsg")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (FridayAccessibilityService.isConnected()) {
                FridayAccessibilityService.armWhatsAppAutoSend()
            }
            context.startActivity(intent)
            if (FridayAccessibilityService.isConnected()) {
                "$name ko WhatsApp message bhej rahi hoon."
            } else {
                "$name ki WhatsApp chat mein message likh diya hai, Send daba do."
            }
        } catch (_: Exception) {
            "WhatsApp open nahi ho paya."
        }
    }

    fun openAppByName(appQuery: String): String {
        val q = appQuery.lowercase(Locale.ROOT).trim()
        val pm = context.packageManager

        val aliases = mapOf(
            "youtube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "insta" to "com.instagram.android",
            "chrome" to "com.android.chrome",
            "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger",
            "maps" to "com.google.android.apps.maps",
            "bgmi" to "com.pubg.imobile",
            "play store" to "com.android.vending",
            "playstore" to "com.android.vending"
        )

        aliases[q]?.let { pkg ->
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return "$appQuery open kar diya, Boss."
            }
        }

        if (q.contains("setting")) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Phone settings khol di."
        }
        if (q.contains("camera")) {
            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Camera khol diya."
        }

        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase(Locale.ROOT)
            if (label == q || label.contains(q)) {
                val launch = pm.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return "${pm.getApplicationLabel(app)} open kar diya, Boss."
                }
            }
        }
        return "$appQuery naam ka app phone mein nahi mila."
    }

    fun openSelfieCamera(): String {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Front selfie camera khol diya, smile karo Boss!"
        } catch (_: Exception) {
            "Camera open nahi ho paya."
        }
    }

    fun openVideoCamera(): String {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Video camera open kar diya."
        } catch (_: Exception) {
            "Video camera open nahi ho paya."
        }
    }

    fun setAlarm(hour: Int, minute: Int): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val minStr = String.format(Locale.US, "%02d", minute)
            "Alarm $hour bajkar $minStr minute par set kar diya."
        } catch (_: Exception) {
            "Alarm app nahi khul paya."
        }
    }

    fun setTimer(seconds: Int): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if (seconds >= 60) "${seconds / 60} minute ka timer laga diya." else "$seconds second ka timer laga diya."
        } catch (_: Exception) {
            "Timer set nahi ho paya."
        }
    }

    fun searchYouTube(query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "YouTube par $query khol rahi hoon."
    }

    fun playOnSpotify(query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "Spotify par $query search kar rahi hoon."
        } catch (_: Exception) {
            searchYouTube(query)
        }
    }

    fun searchGoogle(query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Google par $query search kar diya."
    }

    fun navigateMaps(destination: String): String {
        val encoded = URLEncoder.encode(destination, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "$destination ka rasta Maps par laga diya."
        } catch (_: Exception) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(web)
            "$destination Maps par khol diya."
        }
    }

    fun controlMedia(keyCode: Int, reply: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        return reply
    }

    fun openSettingsPage(action: String, label: String): String {
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "$label settings khol di."
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Settings khol di."
        }
    }

    fun getBatteryInfo(): Triple<Int, Float, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val temp = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return Triple(pct, temp, charging)
    }

    fun getRamInfo(): Pair<Double, Double> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        return Pair(availGb, totalGb)
    }

    fun getStorageInfo(): Pair<Double, Double> {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val availGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        return Pair(availGb, totalGb)
    }

    fun getTelemetryLine(): String {
        val (bat, temp, charging) = getBatteryInfo()
        val (freeRam, totalRam) = getRamInfo()
        val acc = if (FridayAccessibilityService.isConnected()) "ACC:ON" else "ACC:OFF"
        val chg = if (charging) "+" else ""
        return String.format(
            Locale.US,
            "OFFLINE | BAT %d%%%s | %.1f°C | RAM %.1f/%.0fG | %s",
            bat, chg, temp, freeRam, totalRam, acc
        )
    }
}
