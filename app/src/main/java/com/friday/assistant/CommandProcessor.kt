package com.friday.assistant

import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CommandProcessor(
    private val context: Context,
    private val actions: DeviceActions,
    private val memory: LocalMemory
) {

    private val jokes = listOf(
        "Engineering student ki life aisi hai Boss, exam se ek raat pehle poora syllabus khatam kar deta hai aur subah apna roll number bhool jata hai!",
        "Teacher ne poocha beta Wi-Fi aur pyaar mein kya farq hai? Student bola Wi-Fi free ho toh sab connect ho jate hain, pyaar mein password bhi badal jata hai!",
        "Ek dost bola bhai tu itna smart kaise hai? Maine kaha mera dimag offline chalta hai, cloud ki zaroorat hi nahi padti!"
    )

    private val shayaris = listOf(
        "Waqt aane de dost, jawaab hum bhi denge, abhi khamosh hain kyunki kaam bada chal raha hai.",
        "Manzil unhi ko milti hai jinke sapno mein jaan hoti hai, pankh se kuch nahi hota hauslon se udaan hoti hai.",
        "Khud par bharosa rakho Boss, jo aaj has rahe hain kal wahi poochenge ye kaise banaya!"
    )

    private val facts = listOf(
        "Kya aapko pata hai, aaj ke ek smartphone mein NASA ke Apollo 11 moon rocket ke computer se lakhon guna zyada processing power hoti hai!",
        "Human brain lagbhag 20 watt power par chalta hai, ek chhote LED bulb se bhi kam, aur fir bhi duniya ka sabse fast supercomputer hai."
    )

    fun process(rawInput: String): String {
        val original = rawInput.trim()
        if (original.isEmpty()) return "Kuch sunai nahi diya, Boss."

        val cleaned = normalizeText(original)
        val boss = memory.getBossName()

        // 1. Introduction / Party Showstopper
        if (containsAny(cleaned, listOf("introduce yourself", "apna intro", "intro do", "who are you", "tum kaun ho", "aap kaun ho", "parichay"))) {
            return "Hello everyone! I am F.R.I.D.A.Y., $boss ka personal offline AI voice assistant. Main bina kisi cloud ya paid server ke, seedha phone ke hardware par chalti hoon. Calls, WhatsApp, Flashlight, Screen Control, Alarms aur System Diagnostics — sab kuch sirf aawaz se 1 second mein!"
        }

        if (containsAny(cleaned, listOf("hello friday", "hi friday", "hey friday", "namaste", "good morning", "good afternoon", "good evening")) && cleaned.split(" ").size <= 3) {
            return "Hello $boss! Sabhi systems online hain. Boliye kya kaam karna hai?"
        }

        // Save Boss Name
        val nameMatch = Regex("(?:mera naam|my name is|call me)\\s+([a-zA-Z]+)").find(cleaned)
        if (nameMatch != null) {
            val newName = nameMatch.groupValues[1].replaceFirstChar { it.uppercase() }
            memory.setBossName(newName)
            return "Done! Ab se main aapko $newName keh kar bulaungi."
        }

        // 2. Flashlight / Torch
        if (containsAny(cleaned, listOf("torch", "flashlight", "flash light", "light"))) {
            if (containsAny(cleaned, listOf("off", "band", "bujha", "close", "stop"))) {
                return actions.setFlashlight(false)
            }
            if (containsAny(cleaned, listOf("on", "chalu", "jala", "open", "start"))) {
                return actions.setFlashlight(true)
            }
        }

        // 3. System Health & Diagnostics (Battery, Temp, RAM, Storage)
        if (containsAny(cleaned, listOf("system status", "health check", "phone status", "device info", "diagnostics"))) {
            val (bat, temp, chg) = actions.getBatteryInfo()
            val (freeRam, totalRam) = actions.getRamInfo()
            val (freeSto, totalSto) = actions.getStorageInfo()
            val chargeText = if (chg) "charging par hai" else "discharging par hai"
            return String.format(
                Locale.US,
                "System report $boss: Battery %d percent hai aur %s. Phone temperature %.1f degree Celsius hai. RAM %.1f GB free hai out of %.0f GB. Storage %.1f GB khali hai out of %.0f GB. Sabhi core modules normal hain.",
                bat, chargeText, temp, freeRam, totalRam, freeSto, totalSto
            )
        }

        if (containsAny(cleaned, listOf("battery", "charge kitna", "charging"))) {
            val (bat, temp, chg) = actions.getBatteryInfo()
            val st = if (chg) "aur phone charge ho raha hai" else ""
            return "Battery abhi $bat percent hai $st. Temperature ${String.format(Locale.US, "%.1f", temp)} degree hai."
        }

        if (containsAny(cleaned, listOf("temperature", "garam", "thermal"))) {
            val (_, temp, _) = actions.getBatteryInfo()
            val status = if (temp > 40f) "thoda garam hai" else "bilkul normal hai"
            return "Phone ka temperature ${String.format(Locale.US, "%.1f", temp)} degree Celsius hai, jo $status."
        }

        if (containsAny(cleaned, listOf("ram kitni", "ram status", "memory kitni"))) {
            val (freeRam, totalRam) = actions.getRamInfo()
            return String.format(Locale.US, "Total %.0f GB RAM mein se %.1f GB abhi khali hai.", totalRam, freeRam)
        }

        if (containsAny(cleaned, listOf("storage", "space kitna"))) {
            val (freeSto, totalSto) = actions.getStorageInfo()
            return String.format(Locale.US, "Phone mein %.1f GB storage khali hai, total %.0f GB mein se.", freeSto, totalSto)
        }

        // 4. Time & Date
        if (containsAny(cleaned, listOf("time kya", "kitne baje", "what time", "current time", "samay"))) {
            val time = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
            return "Abhi time $time hua hai, $boss."
        }

        if (containsAny(cleaned, listOf("date kya", "aaj ki date", "kaun sa din", "what date", "today date", "tarikh"))) {
            val date = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())
            return "Aaj $date hai, $boss."
        }

        // 5. WhatsApp Message
        if (cleaned.contains("whatsapp")) {
            val p1 = Regex("^(.+?)\\s+ko\\s+whatsapp\\s+(?:karo|bhejo|message karo|msg karo|kar do|send karo)\\s+(.+)$").find(cleaned)
            if (p1 != null) {
                return actions.sendWhatsApp(p1.groupValues[1], p1.groupValues[2], memory)
            }
            val p2 = Regex("whatsapp\\s+(?:message\\s+|msg\\s+)?([a-zA-Z0-9]+)\\s+(.+)$").find(cleaned)
            if (p2 != null && !containsAny(p2.groupValues[1], listOf("kholo", "open"))) {
                return actions.sendWhatsApp(p2.groupValues[1], p2.groupValues[2], memory)
            }
            if (containsAny(cleaned, listOf("kholo", "open"))) {
                return actions.openAppByName("whatsapp")
            }
        }

        // 6. Save Contact Relation
        val relMatch = Regex("^([a-zA-Z ]+?)\\s+(?:meri|mera)\\s+(mummy|papa|bhai|behen|dost|boss)\\s+hai$").find(cleaned)
        if (relMatch != null) {
            val contactName = relMatch.groupValues[1].trim()
            val rel = relMatch.groupValues[2].trim()
            memory.saveRelation(rel, contactName)
            return "Yaad rakh liya $boss! $rel matlab $contactName."
        }

        // 7. Phone Call
        if (containsAny(cleaned, listOf("call ", "call karo", "call lagao", "phone lagao", "dial "))) {
            val hindiCall = Regex("^(.+?)\\s+ko\\s+(?:call|phone)\\s+(?:karo|lagao|kar do|mila do).*$").find(cleaned)
            if (hindiCall != null) {
                return actions.callContactOrNumber(hindiCall.groupValues[1].trim(), memory)
            }
            val engCall = Regex("(?:call|dial)\\s+(.+)$").find(cleaned)
            if (engCall != null) {
                val target = engCall.groupValues[1]
                    .replace("karo", "")
                    .replace("lagao", "")
                    .trim()
                if (target.isNotEmpty()) {
                    return actions.callContactOrNumber(target, memory)
                }
            }
        }

        // 8. Volume & Ringer
        if (containsAny(cleaned, listOf("volume", "awaaz", "awaz", "sound"))) {
            val pctMatch = Regex("(\\d+)").find(cleaned)
            if (pctMatch != null) {
                return actions.adjustVolume("set", pctMatch.groupValues[1].toIntOrNull())
            }
            if (containsAny(cleaned, listOf("full", "max", "100"))) return actions.adjustVolume("max")
            if (containsAny(cleaned, listOf("mute", "band", "zero"))) return actions.adjustVolume("mute")
            if (containsAny(cleaned, listOf("up", "badha", "zyada", "increase", "tez"))) return actions.adjustVolume("up")
            if (containsAny(cleaned, listOf("down", "kam", "decrease", "slow", "dhime"))) return actions.adjustVolume("down")
        }

        if (containsAny(cleaned, listOf("silent mode", "phone silent"))) return actions.setRingerMode("silent")
        if (containsAny(cleaned, listOf("vibrate mode", "phone vibrate"))) return actions.setRingerMode("vibrate")
        if (containsAny(cleaned, listOf("normal mode", "ring mode", "ring par"))) return actions.setRingerMode("normal")

        // 9. Brightness
        if (cleaned.contains("brightness")) {
            val pctMatch = Regex("(\\d+)").find(cleaned)
            val pct = when {
                pctMatch != null -> pctMatch.groupValues[1].toIntOrNull() ?: 50
                containsAny(cleaned, listOf("full", "max", "high")) -> 100
                containsAny(cleaned, listOf("up", "badha", "increase")) -> 80
                containsAny(cleaned, listOf("down", "kam", "low", "decrease")) -> 25
                else -> 50
            }
            return actions.setBrightness(pct)
        }

        // 10. Alarms & Timers
        if (cleaned.contains("alarm")) {
            val nums = Regex("(\\d+)").findAll(cleaned).map { it.value.toInt() }.toList()
            if (nums.isNotEmpty()) {
                var hour = nums[0]
                val min = if (nums.size > 1) nums[1] else 0
                if (containsAny(cleaned, listOf("pm", "shaam", "raat", "dopahar")) && hour in 1..11) {
                    hour += 12
                }
                return actions.setAlarm(hour, min)
            }
            return "Alarm kitne baje ka lagana hai? Jaise bolo subah 7 baje alarm lagao."
        }

        if (cleaned.contains("timer")) {
            val num = Regex("(\\d+)").find(cleaned)?.value?.toIntOrNull()
            if (num != null) {
                val secs = if (containsAny(cleaned, listOf("minute", "min"))) num * 60 else num
                return actions.setTimer(secs)
            }
            return "Kitne minute ka timer lagana hai, $boss?"
        }

        // 11. Accessibility Screen Controls
        if (containsAny(cleaned, listOf("screenshot", "screen shot"))) {
            val ok = FridayAccessibilityService.instance?.takeScreenshotAction() ?: false
            return if (ok) "Screenshot le liya, $boss." else "Screenshot ke liye ACCESS se Friday Screen Control on karo."
        }

        if (containsAny(cleaned, listOf("lock phone", "phone lock", "screen lock"))) {
            val ok = FridayAccessibilityService.instance?.lockScreenAction() ?: false
            return if (ok) "Phone lock kar diya." else "Phone lock ke liye Accessibility on karo."
        }

        if (containsAny(cleaned, listOf("scroll down", "neeche scroll", "niche scroll"))) {
            val ok = FridayAccessibilityService.instance?.scrollDown() ?: false
            return if (ok) "Neeche scroll kar diya." else "Scroll ke liye Accessibility on karo."
        }

        if (containsAny(cleaned, listOf("scroll up", "upar scroll"))) {
            val ok = FridayAccessibilityService.instance?.scrollUp() ?: false
            return if (ok) "Upar scroll kar diya." else "Scroll ke liye Accessibility on karo."
        }

        if (containsAny(cleaned, listOf("back jao", "go back", "piche jao"))) {
            val ok = FridayAccessibilityService.instance?.goBack() ?: false
            return if (ok) "Back kar diya." else "Accessibility on karo pehle."
        }

        if (containsAny(cleaned, listOf("home jao", "go home", "home screen"))) {
            val ok = FridayAccessibilityService.instance?.goHome() ?: false
            return if (ok) "Home screen par aa gaye." else "Accessibility on karo pehle."
        }

        if (containsAny(cleaned, listOf("recent apps", "recents"))) {
            val ok = FridayAccessibilityService.instance?.openRecents() ?: false
            return if (ok) "Recent apps khol diye." else "Accessibility on karo pehle."
        }

        if (containsAny(cleaned, listOf("notification panel", "notifications kholo"))) {
            val ok = FridayAccessibilityService.instance?.openNotifications() ?: false
            return if (ok) "Notification panel khol diya." else "Accessibility on karo pehle."
        }

        if (containsAny(cleaned, listOf("quick settings", "quick panel"))) {
            val ok = FridayAccessibilityService.instance?.openQuickSettings() ?: false
            return if (ok) "Quick settings khol diya." else "Accessibility on karo pehle."
        }

        if (containsAny(cleaned, listOf("read screen", "screen padho", "screen par kya"))) {
            val svc = FridayAccessibilityService.instance
                ?: return "Screen padhne ke liye Accessibility on karo."
            return svc.readScreenText()
        }

        // 12. Camera & Selfie
        if (containsAny(cleaned, listOf("selfie", "front camera"))) return actions.openSelfieCamera()
        if (containsAny(cleaned, listOf("video record", "video camera"))) return actions.openVideoCamera()

        // 13. Media Controls
        if (containsAny(cleaned, listOf("pause", "gaana roko", "gana roko", "music roko"))) {
            return actions.controlMedia(KeyEvent.KEYCODE_MEDIA_PAUSE, "Music pause kar diya.")
        }
        if (containsAny(cleaned, listOf("resume", "gaana chalao", "gana chalao", "music play"))) {
            return actions.controlMedia(KeyEvent.KEYCODE_MEDIA_PLAY, "Music play kar diya.")
        }
        if (containsAny(cleaned, listOf("next song", "agla gaana", "agla gana", "next karo", "skip"))) {
            return actions.controlMedia(KeyEvent.KEYCODE_MEDIA_NEXT, "Agla gaana laga diya.")
        }
        if (containsAny(cleaned, listOf("previous song", "pichla gaana", "pichla gana"))) {
            return actions.controlMedia(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Pichla gaana laga diya.")
        }

        // 14. YouTube / Spotify / Google / Maps
        if (cleaned.contains("youtube") && containsAny(cleaned, listOf("par", "pe", "me", "mein", "play", "search", "bajao", "chalao"))) {
            val q = cleaned
                .replace(Regex("youtube\\s*(par|pe|me|mein)?"), "")
                .replace(Regex("\\b(search karo|bajao|chalao|play|search|ka gaana|song)\\b"), "")
                .trim()
            if (q.isNotEmpty()) return actions.searchYouTube(q)
        }

        if (cleaned.contains("spotify") && containsAny(cleaned, listOf("par", "pe", "me", "mein", "play", "search", "bajao", "chalao"))) {
            val q = cleaned
                .replace(Regex("spotify\\s*(par|pe|me|mein)?"), "")
                .replace(Regex("\\b(search karo|bajao|chalao|play|search)\\b"), "")
                .trim()
            if (q.isNotEmpty()) return actions.playOnSpotify(q)
        }

        if (containsAny(cleaned, listOf("google par", "google search", "search karo"))) {
            val q = cleaned
                .replace(Regex("\\b(google par|google|search karo|search|par)\\b"), "")
                .trim()
            if (q.isNotEmpty()) return actions.searchGoogle(q)
        }

        if (containsAny(cleaned, listOf("rasta dikhao", "navigate to", "route dikhao", "maps par"))) {
            val q = cleaned
                .replace(Regex("\\b(ka rasta dikhao|rasta dikhao|navigate to|ka route dikhao|route dikhao|maps par)\\b"), "")
                .trim()
            if (q.isNotEmpty()) return actions.navigateMaps(q)
        }

        // 15. Phone Settings Pages
        if (containsAny(cleaned, listOf("wifi", "wi-fi"))) return actions.openSettingsPage(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi")
        if (cleaned.contains("bluetooth")) return actions.openSettingsPage(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth")
        if (containsAny(cleaned, listOf("airplane", "flight mode"))) return actions.openSettingsPage(Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Airplane Mode")
        if (containsAny(cleaned, listOf("mobile data", "data settings"))) return actions.openSettingsPage(Settings.ACTION_DATA_ROAMING_SETTINGS, "Mobile Data")
        if (cleaned.contains("location")) return actions.openSettingsPage(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location")

        // 16. Local Memory / Notes
        if (containsAny(cleaned, listOf("note karo", "yaad rakhna", "likh lo", "add note", "save note"))) {
            val noteText = original
                .replace(Regex("(?i)(note karo|yaad rakhna|likh lo|add note|save note)"), "")
                .trim()
            if (noteText.isNotEmpty()) {
                memory.addNote(noteText)
                return "Note local memory mein save kar liya, $boss: $noteText"
            }
        }

        if (containsAny(cleaned, listOf("mere notes", "notes sunao", "notes dikhao", "read notes"))) {
            val notes = memory.getNotes()
            if (notes.isEmpty()) return "Abhi koi note save nahi hai, $boss."
            return "Aapke saved notes hain: " + notes.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString(". ")
        }

        if (containsAny(cleaned, listOf("notes delete", "clear notes", "note delete"))) {
            memory.clearNotes()
            return "Saare saved notes delete kar diye."
        }

        // 17. Open Any App
        val openEng = Regex("^(?:open|launch|start)\\s+(.+)$").find(cleaned)
        if (openEng != null) {
            return actions.openAppByName(openEng.groupValues[1].trim())
        }
        val openHin = Regex("^(.+?)\\s+(?:kholo|khol do|open karo|chalu karo)$").find(cleaned)
        if (openHin != null) {
            return actions.openAppByName(openHin.groupValues[1].trim())
        }

        // 18. Offline Quick Math Calculator
        val mathResult = tryBasicMath(cleaned)
        if (mathResult != null) return mathResult

        // 19. Fun & Talk
        if (containsAny(cleaned, listOf("joke", "hasao", "chutkula"))) return jokes.random()
        if (containsAny(cleaned, listOf("shayari", "shayeri"))) return shayaris.random()
        if (containsAny(cleaned, listOf("fact", "interesting"))) return facts.random()
        if (containsAny(cleaned, listOf("kya kar sakti", "features", "help", "commands"))) {
            return "Main offline hi Calls, WhatsApp, Torch, Volume, Brightness, Alarms, Timers, Apps Open, YouTube, Spotify, Notes, Screen Control aur System Diagnostics sab kar sakti hoon, $boss!"
        }
        if (containsAny(cleaned, listOf("thank", "shukriya", "dhanyawad", "nice", "good job", "badhiya"))) {
            return "Always at your service, $boss!"
        }

        return "Command samajh aaya: '$original', par iska action abhi v1.0 mein add nahi hai. Aap Torch, Call, WhatsApp, Volume, System Status, Open App ya Intro try kar sakte hain."
    }

    private fun tryBasicMath(text: String): String? {
        val m = Regex("(\\d+)\\s*(plus|\\+|minus|-|into|multiply|x|\\*|divided by|divide|/)\\s*(\\d+)").find(text)
            ?: return null
        val a = m.groupValues[1].toDoubleOrNull() ?: return null
        val op = m.groupValues[2]
        val b = m.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "plus", "+" -> a + b
            "minus", "-" -> a - b
            "into", "multiply", "x", "*" -> a * b
            "divided by", "divide", "/" -> if (b != 0.0) a / b else return "Zero se divide nahi kar sakte, Boss."
            else -> return null
        }
        val formatted = if (res == res.toLong().toDouble()) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
        return "Answer hai $formatted, Boss."
    }

    private fun containsAny(text: String, keywords: List<String>): Boolean {
        return keywords.any { text.contains(it) }
    }

    private fun normalizeText(input: String): String {
        var s = input.lowercase(Locale.ROOT).trim()
        val replacements = listOf(
            "फ़्राइडे" to "friday", "फ्राइडे" to "friday", "फ्राईडे" to "friday",
            "टॉर्च" to "torch", "फ्लैशलाइट" to "flashlight", "लाइट" to "light",
            "ऑन" to "on", "ऑफ" to "off", "बंद" to "band", "चालू" to "chalu", "जला" to "jala",
            "कॉल" to "call", "फोन" to "phone", "लगाओ" to "lagao", "करो" to "karo", "को" to "ko",
            "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "मैसेज" to "message", "भेजो" to "bhejo",
            "वॉल्यूम" to "volume", "आवाज" to "awaaz", "बढ़ाओ" to "badhao", "कम" to "kam", "फुल" to "full", "म्यूट" to "mute",
            "ब्राइटनेस" to "brightness", "बैटरी" to "battery", "कितनी" to "kitni", "स्टोरेज" to "storage", "रैम" to "ram",
            "टाइम" to "time", "बजे" to "baje", "डेट" to "date", "तारीख" to "tarikh", "क्या" to "kya",
            "अलार्म" to "alarm", "टाइमर" to "timer", "मिनट" to "minute", "सेकंड" to "second", "सुबह" to "subah", "शाम" to "shaam",
            "यूट्यूब" to "youtube", "इंस्टाग्राम" to "instagram", "कैमरा" to "camera", "सेल्फी" to "selfie", "सेटिंग" to "setting",
            "खोलो" to "kholo", "ओपन" to "open", "पर" to "par", "सर्च" to "search", "बजाओ" to "bajao", "चलाओ" to "chalao",
            "नीचे" to "neeche", "ऊपर" to "upar", "स्क्रॉल" to "scroll", "स्क्रीनशॉट" to "screenshot", "लॉक" to "lock",
            "बैक" to "back", "होम" to "home", "नोट" to "note", "याद" to "yaad", "रखना" to "rakhna", "सुनाओ" to "sunao",
            "जोक" to "joke", "शायरी" to "shayari", "इंट्रो" to "intro", "परिचय" to "parichay", "सिस्टम" to "system", "स्टेटस" to "status",
            "मम्मी" to "mummy", "पापा" to "papa", "भाई" to "bhai", "बहन" to "behen", "दोस्त" to "dost",
            "वाइफाई" to "wifi", "वाईफाई" to "wifi", "ब्लूटूथ" to "bluetooth", "साइलेंट" to "silent", "वाइब्रेट" to "vibrate",
            "गाना" to "gaana", "रोको" to "roko", "अगला" to "agla", "पिछला" to "pichla", "रास्ता" to "rasta", "दिखाओ" to "dikhao"
        )
        for ((hi, en) in replacements) {
            s = s.replace(hi, en)
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }
}
