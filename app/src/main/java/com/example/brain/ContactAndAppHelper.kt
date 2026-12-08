package com.example.brain

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ContactSearchResult(
    val displayName: String,
    val phoneNumber: String
)

object ContactAndAppHelper {

    fun normalizeDigits(input: String): String {
        val devanagariMap = mapOf(
            '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
            '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
        )
        return buildString(input.length) {
            for (ch in input) {
                append(devanagariMap[ch] ?: ch)
            }
        }
    }

    fun extractPhoneNumber(raw: String): String? {
        val normalized = normalizeDigits(raw)
        val match = Regex("(\\+?\\d[\\d\\s-]{6,14}\\d)").find(normalized)
        val digits = match?.value?.replace(Regex("[\\s-]"), "") ?: return null
        return if (digits.count { it.isDigit() } >= 7) digits else null
    }

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Smart Hindi + English contact search:
     * Loads all contacts from ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
     * matches both with and without honorifics ("जी", "ji", "साहब", "sir"),
     * uses Devanagari-to-Roman transliteration, common family aliases, and phonetic fuzzy matching.
     */
    fun findContactByName(context: Context, rawQueryName: String): ContactSearchResult? {
        if (!hasContactsPermission(context)) return null
        val cleaned = cleanContactQuery(rawQueryName)
        if (cleaned.length < 2) return null

        val allContacts = loadAllPhoneContacts(context)
        if (allContacts.isEmpty()) return null

        val queryVariants = buildQueryVariants(cleaned)

        var bestScore = 0.0
        var bestContact: ContactSearchResult? = null

        for (contact in allContacts) {
            val contactName = contact.displayName.trim()
            if (contactName.isBlank()) continue
            val contactVariants = buildContactNameVariants(contactName)

            val score = scoreMatch(queryVariants, contactVariants)
            if (score > bestScore) {
                bestScore = score
                bestContact = contact
            }
        }

        return if (bestScore >= 0.72) bestContact else null
    }

    private fun loadAllPhoneContacts(context: Context): List<ContactSearchResult> {
        val results = mutableListOf<ContactSearchResult>()
        val seen = HashSet<String>()
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    val num = rawNum.replace(Regex("[^+0-9*#]"), "")
                    if (name.isNotBlank() && num.isNotBlank()) {
                        val key = "${name.lowercase(Locale.ROOT)}|$num"
                        if (seen.add(key)) {
                            results.add(ContactSearchResult(displayName = name, phoneNumber = num))
                        }
                    }
                }
            }
        }
        return results
    }

    private fun cleanContactQuery(raw: String): String {
        return raw
            .replace(
                Regex(
                    "(?i)(?:को\\s+कॉल\\s+करो|पर\\s+कॉल\\s+करो|को\\s+कॉल\\s+लगाओ|पर\\s+कॉल\\s+लगाओ|को\\s+फोन\\s+करो|को\\s+फ़ोन\\s+करो|को\\s+डायल\\s+करो|को\\s+मैसेज\\s+करो|कॉल\\s+करो|कॉल\\s+लगाओ|कॉल\\s+कर\\s+दो|फ़ोन\\s+करो|फोन\\s+करो|डायल\\s+करो|माया|maya|कृपया|please|जल्दी|अभी|call|dial)"
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripHonorifics(name: String): String {
        return name
            .replace(Regex("(?i)(?:^|\\s)(?:जी|साहब|साहिब|सर|मैडम|ji|jee|sahab|sir|madam)(?:$|\\s)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun buildQueryVariants(cleaned: String): List<String> {
        val variants = LinkedHashSet<String>()
        val withoutHonorific = stripHonorifics(cleaned)
        val rawForms = listOf(cleaned, withoutHonorific).filter { it.isNotBlank() }

        for (form in rawForms) {
            val lower = form.lowercase(Locale.ROOT)
            variants.add(lower)
            variants.add(phoneticKey(lower))

            val roman = transliterateDevanagariToRoman(lower)
            if (roman.isNotBlank()) {
                variants.add(roman)
                variants.add(phoneticKey(roman))
            }

            // Expand common Hindi/English relationship aliases
            for ((key, aliases) in RELATION_ALIASES) {
                if (lower == key || lower.contains(key) || roman == key || phoneticKey(roman) == key) {
                    aliases.forEach { alias ->
                        variants.add(alias)
                        variants.add(phoneticKey(alias))
                    }
                }
            }
        }

        return variants.filter { it.length >= 2 }
    }

    private fun buildContactNameVariants(contactName: String): List<String> {
        val variants = LinkedHashSet<String>()
        val lower = contactName.lowercase(Locale.ROOT).trim()
        val noHonorific = stripHonorifics(lower)

        for (form in listOf(lower, noHonorific).filter { it.isNotBlank() }) {
            variants.add(form)
            variants.add(phoneticKey(form))
            val roman = transliterateDevanagariToRoman(form)
            if (roman.isNotBlank()) {
                variants.add(roman)
                variants.add(phoneticKey(roman))
            }
            // Individual words in multi-word contact names (e.g. "Papa Home" -> "papa")
            form.split(Regex("[\\s._-]+")).filter { it.length >= 2 }.forEach { token ->
                variants.add(token)
                variants.add(phoneticKey(token))
                val tokenRoman = transliterateDevanagariToRoman(token)
                if (tokenRoman.isNotBlank()) {
                    variants.add(tokenRoman)
                    variants.add(phoneticKey(tokenRoman))
                }
            }
        }
        return variants.toList()
    }

    private fun scoreMatch(queryVariants: List<String>, contactVariants: List<String>): Double {
        var best = 0.0
        for (q in queryVariants) {
            for (c in contactVariants) {
                if (q == c) return 1.0
                val score = when {
                    c.startsWith(q) && q.length >= 3 -> 0.94
                    q.startsWith(c) && c.length >= 3 -> 0.90
                    c.contains(q) && q.length >= 3 -> 0.88
                    q.contains(c) && c.length >= 4 -> 0.84
                    else -> {
                        val maxLen = max(q.length, c.length)
                        if (maxLen < 3) 0.0
                        else {
                            val dist = levenshteinDistance(q, c)
                            1.0 - (dist.toDouble() / maxLen.toDouble())
                        }
                    }
                }
                if (score > best) best = score
            }
        }
        return best
    }

    private fun phoneticKey(input: String): String {
        val ascii = input.lowercase(Locale.ROOT)
            .replace("ph", "f")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace("v", "w")
            .replace("z", "j")
            .replace("c", "k")
            .replace(Regex("[^a-z0-9\\u0900-\\u097F]"), "")

        // Collapse consecutive duplicate characters (e.g., "pappa" -> "papa", "mummy" -> "mumy")
        return buildString(ascii.length) {
            var prev: Char? = null
            for (ch in ascii) {
                if (ch != prev) {
                    append(ch)
                    prev = ch
                }
            }
        }
    }

    /**
     * Basic Devanagari -> Roman transliteration fallback for Hindi names like पापा, मम्मी, भैया, राहुल, अक्षय.
     */
    fun transliterateDevanagariToRoman(text: String): String {
        val vowels = mapOf(
            'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
            'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri",
            'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au"
        )
        val matras = mapOf(
            'ा' to "a", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
            'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
            'ं' to "n", 'ँ' to "n", 'ः' to "h", '्' to ""
        )
        val consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
            'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
            'क़' to "q", 'ख़' to "kh", 'ग़' to "g", 'ज़' to "z", 'ड़' to "d",
            'ढ़' to "dh", 'फ़' to "f"
        )

        val chars = text.toCharArray()
        val sb = StringBuilder()
        var i = 0
        while (i < chars.size) {
            val ch = chars[i]
            when {
                vowels.containsKey(ch) -> sb.append(vowels[ch])
                consonants.containsKey(ch) -> {
                    // Handle conjuncts क्ष, त्र, ज्ञ
                    if (i + 2 < chars.size && chars[i + 1] == '्') {
                        val base = when {
                            ch == 'क' && chars[i + 2] == 'ष' -> { i += 2; "ksh" }
                            ch == 'त' && chars[i + 2] == 'र' -> { i += 2; "tr" }
                            ch == 'ज' && chars[i + 2] == 'ञ' -> { i += 2; "gy" }
                            else -> consonants[ch]!!
                        }
                        sb.append(base)
                    } else {
                        sb.append(consonants[ch])
                    }
                    val next = chars.getOrNull(i + 1)
                    if (next == '्') {
                        i++ // skip virama, no inherent 'a'
                    } else if (next != null && matras.containsKey(next)) {
                        sb.append(matras[next])
                        i++
                    } else if (next != null && (consonants.containsKey(next) || vowels.containsKey(next))) {
                        sb.append('a') // inherent schwa before next syllable
                    }
                }
                matras.containsKey(ch) -> sb.append(matras[ch])
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = IntArray(n + 1) { it }
        for (i in 1..m) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..n) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[n]
    }

    private val RELATION_ALIASES = mapOf(
        "पापा" to listOf("papa", "pappa", "papa ji", "dad", "daddy", "father"),
        "papa" to listOf("papa", "pappa", "papa ji", "dad", "daddy", "father"),
        "मम्मी" to listOf("mummy", "mammi", "mom", "maa", "mother", "mamma"),
        "माँ" to listOf("maa", "mummy", "mom", "mother", "mata"),
        "मां" to listOf("maa", "mummy", "mom", "mother", "mata"),
        "mummy" to listOf("mummy", "mammi", "mom", "maa", "mother"),
        "भैया" to listOf("bhaiya", "bhai", "bro", "brother"),
        "भाई" to listOf("bhai", "bhaiya", "bro", "brother"),
        "दीदी" to listOf("didi", "di", "sister"),
        "चाचा" to listOf("chacha", "uncle"),
        "मामा" to listOf("mama", "uncle"),
        "दादा" to listOf("dada", "dadaji", "grandpa"),
        "दादी" to listOf("dadi", "dadiji", "grandma"),
        "बॉस" to listOf("boss", "akshay")
    )

    /**
     * Opens YouTube directly with the requested song/video query using ACTION_SEARCH
     * on com.google.android.youtube first, with YouTube results URL Intent.ACTION_VIEW fallback.
     */
    fun openYouTubeSearch(context: Context, songQuery: String): Boolean {
        val cleanQuery = songQuery.trim()
        if (cleanQuery.isBlank()) return openAppByQuery(context, "youtube") != null

        val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(SearchManager.QUERY, cleanQuery)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (searchIntent.resolveActivity(context.packageManager) != null) {
            val launched = runCatching {
                context.startActivity(searchIntent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }

    fun openWhatsApp(context: Context, phoneNumber: String? = null, message: String? = null): Boolean {
        if (!phoneNumber.isNullOrBlank()) {
            val digits = phoneNumber.replace(Regex("[^0-9]"), "")
            val finalDigits = if (digits.length == 10) "91$digits" else digits
            val encodedMsg = if (!message.isNullOrBlank()) {
                "?text=${URLEncoder.encode(message, "UTF-8")}"
            } else {
                ""
            }
            val uri = Uri.parse("https://wa.me/$finalDigits$encodedMsg")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return true
            }
        }
        return launchPackage(context, "com.whatsapp") || launchPackage(context, "com.whatsapp.w4b")
    }

    fun openAppByQuery(context: Context, lowerText: String): String? {
        data class AppTarget(
            val label: String,
            val keywords: List<String>,
            val packages: List<String>,
            val fallbackAction: (() -> Intent)? = null
        )

        val targets = listOf(
            AppTarget(
                label = "YouTube",
                keywords = listOf("youtube", "यूट्यूब", "यू ट्यूब"),
                packages = listOf("com.google.android.youtube"),
                fallbackAction = {
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
                }
            ),
            AppTarget(
                label = "WhatsApp",
                keywords = listOf("whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "वाट्सएप"),
                packages = listOf("com.whatsapp", "com.whatsapp.w4b")
            ),
            AppTarget(
                label = "Camera",
                keywords = listOf("camera", "कैमरा", "केमरा"),
                packages = emptyList(),
                fallbackAction = { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
            ),
            AppTarget(
                label = "Phone",
                keywords = listOf("phone", "dialer", "फ़ोन", "फोन", "डायलर"),
                packages = emptyList(),
                fallbackAction = { Intent(Intent.ACTION_DIAL) }
            ),
            AppTarget(
                label = "Settings",
                keywords = listOf("device settings", "फोन सेटिंग", "फ़ोन सेटिंग", "settings", "सेटिंग्स", "सेटिंग"),
                packages = emptyList(),
                fallbackAction = { Intent(Settings.ACTION_SETTINGS) }
            ),
            AppTarget(
                label = "Gallery",
                keywords = listOf("gallery", "photos", "गैलरी", "फ़ोटो", "फोटो"),
                packages = listOf("com.google.android.apps.photos"),
                fallbackAction = {
                    Intent(Intent.ACTION_VIEW).apply { type = "image/*" }
                }
            ),
            AppTarget(
                label = "Chrome",
                keywords = listOf("chrome", "browser", "क्रोम", "ब्राउज़र"),
                packages = listOf("com.android.chrome"),
                fallbackAction = { Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")) }
            ),
            AppTarget(
                label = "Google Maps",
                keywords = listOf("maps", "मैप्स", "मैप", "नक्शा"),
                packages = listOf("com.google.android.apps.maps"),
                fallbackAction = { Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")) }
            ),
            AppTarget(
                label = "Gmail",
                keywords = listOf("gmail", "जीमेल", "ईमेल", "mail"),
                packages = listOf("com.google.android.gm"),
                fallbackAction = { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL) }
            ),
            AppTarget(
                label = "Instagram",
                keywords = listOf("instagram", "इंस्टाग्राम", "इंस्टा"),
                packages = listOf("com.instagram.android")
            ),
            AppTarget(
                label = "Spotify",
                keywords = listOf("spotify", "स्पॉटिफाई"),
                packages = listOf("com.spotify.music")
            ),
            AppTarget(
                label = "Play Store",
                keywords = listOf("play store", "प्ले स्टोर"),
                packages = listOf("com.android.vending")
            ),
            AppTarget(
                label = "Calculator",
                keywords = listOf("calculator", "कैलकुलेटर"),
                packages = listOf("com.google.android.calculator", "com.android.calculator2"),
                fallbackAction = { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR) }
            ),
            AppTarget(
                label = "Messages",
                keywords = listOf("messages", "sms", "मैसेज", "एसएमएस"),
                packages = emptyList(),
                fallbackAction = { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING) }
            )
        )

        val matched = targets.firstOrNull { target ->
            target.keywords.any { kw -> lowerText.contains(kw) }
        } ?: return null

        for (pkg in matched.packages) {
            if (launchPackage(context, pkg)) return matched.label
        }

        val fallback = matched.fallbackAction?.invoke()
        if (fallback != null) {
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
            if (launched) return matched.label
        }
        return null
    }

    private fun launchPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
