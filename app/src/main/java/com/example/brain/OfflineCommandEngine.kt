package com.example.brain

import android.content.Context
import com.example.model.MemoryItem
import com.example.model.ScheduledActionType
import com.example.model.ScheduledTask
import com.example.scheduler.TaskScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class OfflineResult(
    val replyText: String,
    val badge: String = "ऑफ़लाइन कोर",
    val newMemoryText: String? = null,
    val createdTask: ScheduledTask? = null,
    val needsContactsPermission: Boolean = false
)

class OfflineCommandEngine(
    private val context: Context,
    private val scheduler: TaskScheduler
) {

    fun tryHandle(
        userText: String,
        memories: List<MemoryItem>,
        hasImage: Boolean
    ): OfflineResult? {
        val raw = userText.trim()
        if (raw.isBlank()) return null
        val normalized = ContactAndAppHelper.normalizeDigits(raw)
        val lower = normalized.lowercase(Locale.getDefault())

        // 1. STRICT HARDCODED CREATOR IDENTITY — Highest Priority, Zero API Calls!
        if (isCreatorQuery(lower)) {
            return OfflineResult(
                replyText = CREATOR_RESPONSE,
                badge = "माया पहचान"
            )
        }

        // 2. Save memory ("याद रखना...", "याद रखो...", "remember...")
        val memoryToSave = extractMemoryToSave(raw)
        if (memoryToSave != null) {
            return OfflineResult(
                replyText = "जी बॉस, मैंने सुरक्षित याद रख लिया है: \"$memoryToSave\"",
                badge = "मेमोरी सेव",
                newMemoryText = memoryToSave
            )
        }

        // 3. Recall saved memories
        if (isMemoryRecallQuery(lower)) {
            val reply = if (memories.isEmpty()) {
                "अभी कोई अतिरिक्त मेमोरी सेव नहीं है। आप 'याद रखना...' कहकर कुछ भी सेव कर सकते हैं।"
            } else {
                val listed = memories.take(8).mapIndexed { idx, item ->
                    "${idx + 1}. ${item.text}"
                }.joinToString("\n")
                "ये बातें मेरी स्थायी मेमोरी में सुरक्षित हैं:\n$listed"
            }
            return OfflineResult(replyText = reply, badge = "मेमोरी वॉल्ट")
        }

        // 4. Scheduled Call / Timer / Alarm (relative or clock time)
        val scheduledResult = tryScheduleTask(normalized, lower)
        if (scheduledResult != null) return scheduledResult

        // 5. WhatsApp message command
        if ((lower.contains("whatsapp") || lower.contains("व्हाट्सएप") || lower.contains("व्हाट्सऐप") || lower.contains("वाट्सएप")) &&
            (lower.contains("मैसेज") || lower.contains("message") || lower.contains("भेज") || lower.contains("send") || ContactAndAppHelper.extractPhoneNumber(normalized) != null)
        ) {
            val number = ContactAndAppHelper.extractPhoneNumber(normalized)
            val contactMatch = if (number == null) {
                extractTargetName(normalized)?.let { ContactAndAppHelper.findContactByName(context, it) }
            } else null
            val finalPhone = number ?: contactMatch?.phoneNumber
            val msgBody = extractWhatsAppMessageBody(normalized)
            val opened = ContactAndAppHelper.openWhatsApp(context, finalPhone, msgBody)
            return if (opened) {
                val targetLabel = contactMatch?.displayName ?: finalPhone ?: "WhatsApp"
                OfflineResult(
                    replyText = "$targetLabel के लिए WhatsApp खोल रही हूँ।",
                    badge = "WhatsApp कमांड"
                )
            } else {
                OfflineResult(
                    replyText = "इस डिवाइस पर WhatsApp इंस्टॉल नहीं मिला।",
                    badge = "ऑफ़लाइन कोर"
                )
            }
        }

        // 6. Immediate Call / Dial command
        if (isImmediateCallCommand(lower)) {
            val directNumber = ContactAndAppHelper.extractPhoneNumber(normalized)
            if (directNumber != null) {
                val ok = TaskScheduler.triggerPhoneCall(context, directNumber)
                return OfflineResult(
                    replyText = if (ok) {
                        "$directNumber पर कॉल लगा रही हूँ।"
                    } else {
                        "$directNumber डायल करने में समस्या आई। कृपया फ़ोन परमिशन जांचें।"
                    },
                    badge = "कॉल कमांड"
                )
            } else {
                val nameCandidate = extractTargetName(normalized)
                if (!nameCandidate.isNullOrBlank()) {
                    if (!ContactAndAppHelper.hasContactsPermission(context)) {
                        return OfflineResult(
                            replyText = "कांटेक्ट खोजने के लिए कृपया Contacts (READ_CONTACTS) परमिशन दें।",
                            badge = "कॉल कमांड",
                            needsContactsPermission = true
                        )
                    }
                    val contact = ContactAndAppHelper.findContactByName(context, nameCandidate)
                    if (contact != null) {
                        val ok = TaskScheduler.triggerPhoneCall(context, contact.phoneNumber)
                        return OfflineResult(
                            replyText = if (ok) {
                                "${contact.displayName} (${contact.phoneNumber}) को कॉल लगा रही हूँ।"
                            } else {
                                "${contact.displayName} को कॉल लगाने में समस्या आई।"
                            },
                            badge = "कॉल कमांड"
                        )
                    } else {
                        return OfflineResult(
                            replyText = "'$nameCandidate' नाम का कोई कांटेक्ट फ़ोन में नहीं मिला। कृपया पूरा नाम या नंबर बोलें।",
                            badge = "कॉल कमांड"
                        )
                    }
                }
            }
        }

        // 7. YouTube search & play command ("YouTube खोलो और [गाने का नाम] सर्च करो" / "YouTube पर [गाने का नाम] चलाओ")
        val youtubeQuery = extractYouTubeSearchQuery(normalized, lower)
        if (youtubeQuery != null) {
            val opened = ContactAndAppHelper.openYouTubeSearch(context, youtubeQuery)
            return OfflineResult(
                replyText = if (opened) {
                    "YouTube पर \"$youtubeQuery\" सर्च करके चला रही हूँ।"
                } else {
                    "YouTube खोलने में समस्या आई। कृपया जांचें कि ब्राउज़र या YouTube ऐप उपलब्ध है।"
                },
                badge = "YouTube सर्च"
            )
        }

        // 8. Open Apps ("YouTube खोलो", "open camera", etc.)
        if (isOpenAppIntent(lower)) {
            val openedApp = ContactAndAppHelper.openAppByQuery(context, lower)
            if (openedApp != null) {
                return OfflineResult(
                    replyText = "$openedApp खोल रही हूँ।",
                    badge = "ऐप लॉन्चर"
                )
            }
        }

        // 8. Time & Date
        if (isTimeOrDateQuery(lower)) {
            val now = Date()
            val timeFmt = SimpleDateFormat("hh:mm a", Locale("hi", "IN")).format(now)
            val dateFmt = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("hi", "IN")).format(now)
            val reply = when {
                (lower.contains("समय") || lower.contains("टाइम") || lower.contains("time") || lower.contains("बजे")) &&
                    !(lower.contains("तारीख") || lower.contains("date") || lower.contains("दिन")) ->
                    "अभी समय $timeFmt हुआ है।"
                (lower.contains("तारीख") || lower.contains("date") || lower.contains("दिन") || lower.contains("day")) &&
                    !(lower.contains("समय") || lower.contains("टाइम") || lower.contains("time")) ->
                    "आज $dateFmt है।"
                else -> "अभी समय $timeFmt है और आज $dateFmt है।"
            }
            return OfflineResult(replyText = reply, badge = "समय • ऑफ़लाइन")
        }

        // 9. Simple offline arithmetic (if no image attached)
        if (!hasImage) {
            val calcReply = tryQuickCalculation(lower)
            if (calcReply != null) {
                return OfflineResult(replyText = calcReply, badge = "कैलकुलेटर")
            }
        }

        // 10. Maya Intro / Greetings / Help (fast offline response if no image attached)
        if (!hasImage) {
            if (isIntroQuery(lower)) {
                return OfflineResult(
                    replyText = "मैं माया हूँ — अक्षय बॉस द्वारा बनाई गई आपकी निजी साइबर AI वॉइस असिस्टेंट। मैं बिना इंटरनेट के भी कॉल लगाने, 5 मिनट बाद कॉल शेड्यूल करने, ऐप्स खोलने, समय बताने और आपकी बातें याद रखने में मदद कर सकती हूँ।",
                    badge = "माया पहचान"
                )
            }
            if (isGreetingOnly(lower)) {
                return OfflineResult(
                    replyText = "नमस्ते अक्षय बॉस! मैं माया हूँ, पूरी तरह तैयार। बताइए, आज क्या आदेश है?",
                    badge = "माया ऑनलाइन"
                )
            }
            if (isHelpQuery(lower)) {
                return OfflineResult(
                    replyText = "मैं ये सभी काम तुरंत कर सकती हूँ:\n• कॉल लगाओ / 5 मिनट बाद कॉल करो\n• YouTube, WhatsApp, Camera, Settings, Gallery खोलो\n• समय और तारीख बताओ\n• 'याद रखना...' बोलकर स्थायी मेमोरी सेव करो\n• Live मोड में लगातार बातचीत करो और Settings में Gemini Key डालकर जटिल सवाल व फ़ोटो विश्लेषण करो।",
                    badge = "माया गाइड"
                )
            }
        }

        return null
    }

    fun buildSmartOfflineFallback(
        userText: String,
        memories: List<MemoryItem>,
        hasImage: Boolean
    ): OfflineResult {
        val lower = userText.lowercase(Locale.getDefault())

        // Check if any saved memory matches the question
        val matchedMemory = memories.firstOrNull { mem ->
            val words = lower.split(Regex("\\s+")).filter { it.length >= 3 }
            words.any { w -> mem.text.lowercase(Locale.getDefault()).contains(w) }
        }
        if (matchedMemory != null && !hasImage) {
            return OfflineResult(
                replyText = "मेरी सेव्ड मेमोरी के अनुसार: ${matchedMemory.text}",
                badge = "ऑफ़लाइन मेमोरी"
            )
        }

        if (hasImage) {
            return OfflineResult(
                replyText = "फ़ोटो मिल गई है। फ़ोटो के गहरे AI विश्लेषण के लिए इंटरनेट चालू रखें और Settings [⚙] में अपनी वैध Gemini API Key सेव करें — तब तक आप मुझसे ऑफ़लाइन कॉल, टाइमर, ऐप लॉन्च या मेमोरी कमांड चला सकते हैं।",
                badge = "ऑफ़लाइन मोड"
            )
        }

        return OfflineResult(
            replyText = "मैं अभी ऑफ़लाइन साइबर कोर मोड में हूँ। मैं अभी कॉल लगाने, '5 मिनट बाद कॉल करो' शेड्यूल करने, ऐप्स (YouTube, WhatsApp, Camera, Settings) खोलने, समय बताने और बातें याद रखने जैसे काम तुरंत कर सकती हूँ। विस्तृत AI उत्तरों के लिए Settings [⚙] में वैध Gemini API Key सेव करके इंटरनेट से जुड़ें।",
            badge = "ऑफ़लाइन मोड"
        )
    }

    private fun isCreatorQuery(lower: String): Boolean {
        val triggers = listOf(
            "किसने बनाया",
            "किसने बनाई",
            "किसने तैयार किया",
            "तुमको किसने",
            "तुम्हें किसने",
            "तुम्हे किसने",
            "आपका मालिक",
            "तुम्हारा मालिक",
            "तुम्हारे मालिक",
            "तुम्हारा बॉस",
            "तुम्हारे बॉस",
            "तुम किसकी हो",
            "तुम्हारा क्रिएटर",
            "तुम्हारा निर्माता",
            "kisne banaya",
            "kisne banayi",
            "tumko kisne",
            "tumhe kisne",
            "tumhara malik",
            "tumhare malik",
            "tumhara boss",
            "who made you",
            "who created you",
            "who built you",
            "who is your creator",
            "who is your boss",
            "who is your owner",
            "who owns you",
            "who developed you"
        )
        return triggers.any { lower.contains(it) }
    }

    private fun extractMemoryToSave(raw: String): String? {
        val patterns = listOf(
            Regex("^(?:माया[,\\s]*)?(?:याद रखना|याद रखो|मेमोरी में सेव करो|सेव करो कि)\\s*(?:कि\\s*)?(.+)$", RegexOption.IGNORE_CASE),
            Regex("^(?:maya[,\\s]*)?(?:remember that|remember|save memory)\\s+(.+)$", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val match = p.find(raw)
            if (match != null) {
                val content = match.groupValues[1].trim()
                if (content.length >= 2) return content
            }
        }
        return null
    }

    private fun isMemoryRecallQuery(lower: String): Boolean {
        val triggers = listOf(
            "मेरी मेमोरी", "सेव्ड मेमोरी", "क्या याद है", "तुम्हें क्या याद है",
            "saved memories", "my memories", "what do you remember", "memory dikhao"
        )
        return triggers.any { lower.contains(it) }
    }

    private fun tryScheduleTask(normalized: String, lower: String): OfflineResult? {
        val hasScheduleCue = lower.contains("बाद") ||
            lower.contains("बजे") ||
            lower.contains("baje") ||
            lower.contains("baad") ||
            lower.contains("टाइमर") ||
            lower.contains("timer") ||
            lower.contains("रिमाइंडर") ||
            lower.contains("reminder") ||
            lower.contains("अलार्म") ||
            lower.contains("alarm") ||
            lower.contains("after ") ||
            lower.contains("in ")

        if (!hasScheduleCue) return null

        val triggerMillis = parseRelativeTimeMillis(lower) ?: parseAbsoluteClockMillis(lower) ?: return null

        val isCallTask = lower.contains("कॉल") || lower.contains("call") ||
            lower.contains("फोन") || lower.contains("फ़ोन") || lower.contains("डायल")

        val extractedPhone = ContactAndAppHelper.extractPhoneNumber(normalized)
        val extractedName = if (extractedPhone == null) extractTargetNameForSchedule(normalized) else null
        val resolvedContact = if (extractedPhone == null && !extractedName.isNullOrBlank()) {
            ContactAndAppHelper.findContactByName(context, extractedName)
        } else null

        val finalPhone = extractedPhone ?: resolvedContact?.phoneNumber.orEmpty()
        val finalName = resolvedContact?.displayName ?: extractedName.orEmpty()

        val actionType = if (isCallTask) ScheduledActionType.CALL else ScheduledActionType.REMINDER
        val title = when {
            isCallTask && finalName.isNotBlank() -> "$finalName को शेड्यूल्ड कॉल"
            isCallTask && finalPhone.isNotBlank() -> "$finalPhone पर शेड्यूल्ड कॉल"
            isCallTask -> "शेड्यूल्ड कॉल अलर्ट"
            else -> normalized.take(60)
        }

        val task = ScheduledTask(
            title = title,
            targetName = finalName,
            phoneNumber = finalPhone,
            triggerAtMillis = triggerMillis,
            actionType = actionType
        )
        scheduler.scheduleTask(task)

        val timeFormatted = SimpleDateFormat("hh:mm:ss a", Locale("hi", "IN")).format(Date(triggerMillis))
        val targetInfo = when {
            finalName.isNotBlank() && finalPhone.isNotBlank() -> "$finalName ($finalPhone)"
            finalPhone.isNotBlank() -> finalPhone
            finalName.isNotBlank() -> finalName
            else -> ""
        }

        val reply = if (isCallTask) {
            if (targetInfo.isNotBlank()) {
                "ठीक है बॉस! $targetInfo के लिए कॉल $timeFormatted पर शेड्यूल कर दी गई है। लाइव काउंटडाउन शुरू हो गया है।"
            } else {
                "ठीक है बॉस! कॉल रिमाइंडर $timeFormatted पर शेड्यूल कर दिया गया है। लाइव काउंटडाउन शुरू हो गया है।"
            }
        } else {
            "ठीक है बॉस! आपका टाइमर/रिमाइंडर $timeFormatted पर सेट कर दिया गया है।"
        }

        return OfflineResult(
            replyText = reply,
            badge = "शेड्यूलर सक्रिय",
            createdTask = task
        )
    }

    private fun parseRelativeTimeMillis(lower: String): Long? {
        val text = replaceHindiNumberWords(lower)
        val regex = Regex("(\\d+)\\s*(सेकंड|सेकेंड|सेकण्ड|sec|second|seconds|मिनट|मिनिट|min|minute|minutes|घंटा|घंटे|घण्टे|hr|hour|hours)")
        val matches = regex.findAll(text).toList()
        if (matches.isEmpty()) return null

        var totalMillis = 0L
        for (m in matches) {
            val value = m.groupValues[1].toLongOrNull() ?: continue
            val unit = m.groupValues[2]
            totalMillis += when {
                unit.startsWith("सेक") || unit.startsWith("sec") -> value * 1_000L
                unit.startsWith("मिन") || unit.startsWith("min") -> value * 60_000L
                else -> value * 3_600_000L
            }
        }
        if (totalMillis <= 0L) return null
        return System.currentTimeMillis() + totalMillis
    }

    private fun parseAbsoluteClockMillis(lower: String): Long? {
        val text = replaceHindiNumberWords(lower)
        val match = Regex("(\\d{1,2})(?:[:.](\\d{1,2}))?\\s*(बजे|baje|am|pm)").find(text) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val marker = match.groupValues[3]

        val isEveningOrNight = lower.contains("शाम") || lower.contains("रात") ||
            lower.contains("दोपहर") || marker == "pm"
        val isMorning = lower.contains("सुबह") || marker == "am"

        if (isEveningOrNight && hour in 1..11) {
            hour += 12
        } else if (isMorning && hour == 12) {
            hour = 0
        }

        if (hour !in 0..23 || minute !in 0..59) return null

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun replaceHindiNumberWords(input: String): String {
        val replacements = listOf(
            "एक" to "1", "दो" to "2", "तीन" to "3", "चार" to "4", "पांच" to "5", "पाँच" to "5",
            "छह" to "6", "सात" to "7", "आठ" to "8", "नौ" to "9", "दस" to "10",
            "पंद्रह" to "15", "बीस" to "20", "तीस" to "30", "पैंतालीस" to "45", "साठ" to "60"
        )
        var out = input
        for ((word, digit) in replacements) {
            out = out.replace(Regex("(?<![\\p{L}])$word(?![\\p{L}])"), digit)
        }
        return out
    }

    private fun isImmediateCallCommand(lower: String): Boolean {
        return lower.contains("कॉल करो") ||
            lower.contains("कॉल लगाओ") ||
            lower.contains("कॉल कर दो") ||
            lower.contains("कॉल कीजिए") ||
            lower.contains("कॉल मिलाओ") ||
            lower.contains("फ़ोन करो") ||
            lower.contains("फोन करो") ||
            lower.contains("फ़ोन लगाओ") ||
            lower.contains("फोन लगाओ") ||
            lower.contains("फोन मिलाओ") ||
            lower.contains("डायल करो") ||
            lower.startsWith("call ") ||
            lower.contains(" call ") ||
            lower.startsWith("dial ")
    }

    private fun extractYouTubeSearchQuery(normalized: String, lower: String): String? {
        val mentionsYouTube = lower.contains("youtube") || lower.contains("यूट्यूब") || lower.contains("यू ट्यूब")
        if (!mentionsYouTube) return null

        val hasSearchOrPlayVerb = lower.contains("सर्च") ||
            lower.contains("खोज") ||
            lower.contains("चला") ||
            lower.contains("बजा") ||
            lower.contains("दिखा") ||
            lower.contains("लगा") ||
            lower.contains("search") ||
            lower.contains("play") ||
            lower.contains("chalao") ||
            lower.contains("bajao") ||
            lower.contains("sunao") ||
            lower.contains("सुनाओ")
        if (!hasSearchOrPlayVerb) return null

        val patterns = listOf(
            // "YouTube खोलो और [गाने का नाम] सर्च करो / चलाओ"
            Regex(
                "(?:youtube|यूट्यूब|यू\\s*ट्यूब)\\s*(?:ऐप\\s*)?(?:खोलो|खोल\\s*दो|ओपन\\s*करो|open\\s*(?:करो)?)?\\s*(?:और|and|फिर)?\\s*(.+?)\\s*(?:सर्च\\s*करो|सर्च\\s*कर\\s*दो|खोजो|चलाओ|चला\\s*दो|बजाओ|सुनाओ|दिखाओ|search\\s*करो|play\\s*करो|chalao|bajao|search|play)$",
                RegexOption.IGNORE_CASE
            ),
            // "YouTube पर/में [गाने का नाम] चलाओ/सर्च करो"
            Regex(
                "(?:youtube|यूट्यूब|यू\\s*ट्यूब)\\s*(?:पर|में|pe|par|me|in|on)\\s+(.+?)\\s*(?:सर्च\\s*करो|सर्च\\s*कर\\s*दो|खोजो|चलाओ|चला\\s*दो|बजाओ|सुनाओ|दिखाओ|लगाओ|chalao|bajao|search|play)?$",
                RegexOption.IGNORE_CASE
            ),
            // "play/search [song] on YouTube"
            Regex(
                "^(?:open\\s+youtube\\s+and\\s+)?(?:play|search\\s+for|search)\\s+(.+?)\\s+(?:on|in)\\s+(?:youtube|यूट्यूब)$",
                RegexOption.IGNORE_CASE
            ),
            // "[song] YouTube पर चलाओ/सर्च करो"
            Regex(
                "^(.+?)\\s+(?:youtube|यूट्यूब|यू\\s*ट्यूब)\\s*(?:पर|में|pe|par|me|on)\\s*(?:सर्च\\s*करो|खोजो|चलाओ|बजाओ|सुनाओ|दिखाओ|search|play)?$",
                RegexOption.IGNORE_CASE
            )
        )

        for (pattern in patterns) {
            val match = pattern.find(normalized.trim())
            if (match != null) {
                val candidate = cleanYouTubeQuery(match.groupValues[1])
                if (candidate.isNotBlank()) return candidate
            }
        }

        // Generic fallback cleanup if YouTube + search/play verb both exist
        val fallbackClean = cleanYouTubeQuery(
            normalized.replace(
                Regex("(?i)(?:youtube|यूट्यूब|यू\\s*ट्यूब|माया|maya|खोलो|खोल\\s*दो|और|पर|में|सर्च\\s*करो|सर्च|चलाओ|बजाओ|सुनाओ|दिखाओ|open|and|on|in|search|play)"),
                " "
            )
        )
        return fallbackClean.takeIf { it.length >= 2 }
    }

    private fun cleanYouTubeQuery(raw: String): String {
        return raw
            .replace(Regex("(?i)^(?:गाना|सॉन्ग|song|video|वीडियो)\\s+"), "")
            .replace(Regex("(?i)\\s+(?:गाना|सॉन्ग|वीडियो)$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractTargetName(normalized: String): String? {
        val cleaned = normalized
            .replace(
                Regex(
                    "(?i)(?:को\\s+कॉल\\s+करो|पर\\s+कॉल\\s+करो|को\\s+कॉल\\s+लगाओ|पर\\s+कॉल\\s+लगाओ|को\\s+फोन\\s+करो|को\\s+फ़ोन\\s+करो|को\\s+डायल\\s+करो|माया|maya|कृपया|please|जल्दी|अभी|पर|को|कॉल\\s*करो|कॉल\\s*लगाओ|कॉल\\s*कर\\s*दो|कॉल\\s*कीजिए|कॉल\\s*मिलाओ|कॉल|फ़ोन\\s*करो|फोन\\s*करो|फ़ोन\\s*लगाओ|फोन\\s*लगाओ|फोन\\s*मिलाओ|डायल\\s*करो|व्हाट्सएप|whatsapp|मैसेज|message|भेजो|send|call|dial)"
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    private fun extractTargetNameForSchedule(normalized: String): String? {
        val cleaned = normalized
            .replace(Regex("\\d+\\s*(?:सेकंड|सेकेंड|सेकण्ड|sec|second|seconds|मिनट|मिनिट|min|minute|minutes|घंटा|घंटे|hr|hour|hours)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\d{1,2}(?:[:.]\\d{1,2})?\\s*(?:बजे|baje|am|pm)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?i)(माया|maya|शाम|सुबह|रात|दोपहर|बाद|baad|after|in|at|पर|को|कॉल करो|कॉल लगाओ|कॉल|call|फोन|फ़ोन|करो|लगाओ|शेड्यूल|रिमाइंडर|टाइमर)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    private fun extractWhatsAppMessageBody(normalized: String): String? {
        val match = Regex("(?:मैसेज|message|बोलो|लिखो|send)\\s*(?:करो|भेजो)?\\s*[:\\-]?\\s*(.+)$", RegexOption.IGNORE_CASE)
            .find(normalized)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun isOpenAppIntent(lower: String): Boolean {
        return lower.contains("खोलो") ||
            lower.contains("खोल दो") ||
            lower.contains("चालू करो") ||
            lower.contains("चलाओ") ||
            lower.contains("open ") ||
            lower.contains("launch ") ||
            lower.contains("start ") ||
            lower.contains("kholo")
    }

    private fun isTimeOrDateQuery(lower: String): Boolean {
        val cues = listOf(
            "समय क्या", "कितने बजे", "टाइम क्या", "टाइम बताओ", "समय बताओ",
            "आज की तारीख", "तारीख क्या", "आज कौन सा दिन", "आज क्या दिन",
            "what time", "current time", "what is the time", "what date", "today's date", "time batao"
        )
        return cues.any { lower.contains(it) }
    }

    private fun tryQuickCalculation(lower: String): String? {
        val match = Regex("(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/×÷])\\s*(-?\\d+(?:\\.\\d+)?)").find(lower)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "×" -> a * b
            "/", "÷" -> if (b != 0.0) a / b else return "शून्य से भाग नहीं किया जा सकता।"
            else -> return null
        }
        val formatted = if (result % 1.0 == 0.0) result.toLong().toString() else String.format(Locale.US, "%.2f", result)
        return "इसका उत्तर $formatted है।"
    }

    private fun isIntroQuery(lower: String): Boolean {
        val cues = listOf(
            "तुम कौन हो", "आप कौन हो", "अपना परिचय", "तुम्हारा नाम क्या",
            "who are you", "what is your name", "introduce yourself", "tum kaun ho"
        )
        return cues.any { lower.contains(it) }
    }

    private fun isGreetingOnly(lower: String): Boolean {
        val exact = setOf(
            "hi", "hello", "hey", "hi maya", "hello maya", "hey maya", "maya",
            "हेलो", "हाय", "नमस्ते", "नमस्कार", "हेलो माया", "हे माया", "माया",
            "गुड मॉर्निंग", "गुड इवनिंग", "गुड नाइट", "good morning", "good evening", "good night",
            "कैसी हो", "कैसी हो माया", "kaisi ho", "how are you"
        )
        return exact.contains(lower.trim().trimEnd('!', '?', '.'))
    }

    private fun isHelpQuery(lower: String): Boolean {
        val cues = listOf(
            "तुम क्या कर सकती हो", "क्या कर सकती हो", "मदद", "help", "what can you do", "commands"
        )
        return cues.any { lower.contains(it) }
    }

    companion object {
        const val CREATOR_RESPONSE =
            "मुझे अक्षय बॉस (अक्षय कुमार प्रजापति) ने बनाया है। मैं उनकी निजी साइबर AI असिस्टेंट माया हूँ।"
    }
}
