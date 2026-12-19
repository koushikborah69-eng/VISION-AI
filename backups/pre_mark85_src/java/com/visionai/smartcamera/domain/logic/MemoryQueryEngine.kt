package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.data.memory.VisualMemoryRecord
import com.visionai.smartcamera.domain.model.ObjectCategory
import java.util.Calendar
import java.util.TimeZone

enum class MemoryTimePeriod(val displayLabel: String) {
    ALL("All"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_WEEK("Last 7 Days"),
    LAST_MONTH("Last 30 Days")
}

data class ParsedMemoryQuery(
    val rawQuery: String,
    val period: MemoryTimePeriod = MemoryTimePeriod.ALL,
    val objectLabelFilter: String? = null,
    val categoryFilter: ObjectCategory? = null,
    val imagesOnly: Boolean = false,
    val wantsCount: Boolean = false,
    val oldestFirst: Boolean = false
)

data class MemoryQueryResult(
    val query: ParsedMemoryQuery,
    val matchedRecords: List<VisualMemoryRecord>,
    val matchedImageRecords: List<VisualMemoryRecord>,
    val totalObjectCount: Int,
    val countsByLabel: Map<String, Int>,
    val answerText: String,
    val isDevanagariQuery: Boolean
)

/**
 * Pure-Kotlin Hindi (Devanagari + Hinglish) and English query engine backed strictly
 * by real Room VisualMemoryRecord entries. Never fabricates detections.
 */
object MemoryQueryEngine {

    private data class KeywordRule(
        val keywords: List<String>,
        val label: String?,
        val category: ObjectCategory
    )

    private val objectRules = listOf(
        KeywordRule(listOf("लोग", "व्यक्ति", "इंसान", "आदमी", "महिला", "log", "vyakti", "insaan", "aadmi", "person", "people", "human"), "person", ObjectCategory.HUMAN),
        KeywordRule(listOf("कारें", "कार", "गाड़ियाँ", "गाड़ी", "गाडियां", "गाडी", "car", "cars", "gaadi"), "car", ObjectCategory.CAR),
        KeywordRule(listOf("बाइक", "मोटरसाइकिल", "साइकिल", "bike", "bikes", "motorcycle", "bicycle"), null, ObjectCategory.BIKE),
        KeywordRule(listOf("बस", "bus", "buses"), "bus", ObjectCategory.BUS),
        KeywordRule(listOf("ट्रक", "truck", "trucks"), "truck", ObjectCategory.TRUCK),
        KeywordRule(listOf("कुत्ता", "कुत्ते", "dog", "dogs", "kutta"), "dog", ObjectCategory.ANIMAL),
        KeywordRule(listOf("बिल्ली", "cat", "cats", "billi"), "cat", ObjectCategory.ANIMAL),
        KeywordRule(listOf("कुर्सी", "कुर्सियां", "chair", "chairs", "kursi"), "chair", ObjectCategory.FURNITURE),
        KeywordRule(listOf("फोन", "मोबाइल", "सेल फोन", "phone", "mobile", "cell phone"), "cell phone", ObjectCategory.ELECTRONICS),
        KeywordRule(listOf("लैपटॉप", "laptop"), "laptop", ObjectCategory.ELECTRONICS),
        KeywordRule(listOf("टीवी", "tv", "television"), "tv", ObjectCategory.ELECTRONICS),
        KeywordRule(listOf("बोतल", "bottle", "botal"), "bottle", ObjectCategory.HOUSEHOLD),
        KeywordRule(listOf("किताब", "बुक", "book", "books", "kitab"), "book", ObjectCategory.HOUSEHOLD),
        KeywordRule(listOf("कप", "cup", "cups"), "cup", ObjectCategory.HOUSEHOLD),
        KeywordRule(listOf("पक्षी", "चिड़िया", "bird", "birds"), "bird", ObjectCategory.BIRD)
    )

    fun parse(rawQuery: String): ParsedMemoryQuery {
        val text = rawQuery.trim().lowercase()

        val period = when {
            "कल" in text || "yesterday" in text || "kal " in text || text == "kal" -> MemoryTimePeriod.YESTERDAY
            "आज" in text || "today" in text || "aaj" in text -> MemoryTimePeriod.TODAY
            "पिछले सप्ताह" in text || "इस सप्ताह" in text || "सप्ताह" in text ||
                "हफ्ते" in text || "हफ्ता" in text || "last week" in text ||
                "this week" in text || "pichle hafte" in text || "pichle saptah" in text -> MemoryTimePeriod.LAST_WEEK
            "पिछले महीने" in text || "इस महीने" in text || "महीने" in text ||
                "महीना" in text || "last month" in text || "this month" in text ||
                "pichle mahine" in text -> MemoryTimePeriod.LAST_MONTH
            else -> MemoryTimePeriod.ALL
        }

        val matchedRule = objectRules.firstOrNull { rule ->
            rule.keywords.any { kw -> kw in text }
        }

        val imagesOnly = "तस्वीर" in text || "तस्वीरें" in text || "फोटो" in text ||
            "image" in text || "photo" in text || "picture" in text ||
            "tasveer" in text || "tasveerein" in text

        val wantsCount = "कितने" in text || "कितनी" in text || "कितना" in text ||
            "how many" in text || "count" in text || "kitne" in text || "kitni" in text

        val oldestFirst = "पुरानी" in text || "oldest" in text || "first" in text

        return ParsedMemoryQuery(
            rawQuery = rawQuery.trim(),
            period = period,
            objectLabelFilter = matchedRule?.label,
            categoryFilter = matchedRule?.category,
            imagesOnly = imagesOnly,
            wantsCount = wantsCount,
            oldestFirst = oldestFirst
        )
    }

    fun execute(
        rawQuery: String,
        allRecords: List<VisualMemoryRecord>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): MemoryQueryResult {
        val parsed = parse(rawQuery)
        val isDevanagari = rawQuery.any { it in '\u0900'..'\u097F' }
        val (startMs, endMs) = computeTimeBounds(parsed.period, nowMs, timeZone)

        val filtered = allRecords
            .asSequence()
            .filter { it.timestampMs in startMs..endMs }
            .filter { rec ->
                when {
                    parsed.objectLabelFilter != null ->
                        rec.objectName.equals(parsed.objectLabelFilter, ignoreCase = true) ||
                            rec.category.equals(parsed.categoryFilter?.name, ignoreCase = true)
                    parsed.categoryFilter != null ->
                        rec.category.equals(parsed.categoryFilter.name, ignoreCase = true)
                    else -> true
                }
            }
            .filter { rec ->
                if (parsed.imagesOnly) !rec.imagePath.isNullOrBlank() || !rec.thumbnailPath.isNullOrBlank()
                else true
            }
            .toList()
            .let { list ->
                if (parsed.oldestFirst) list.sortedBy { it.timestampMs }
                else list.sortedByDescending { it.timestampMs }
            }

        val matchedImages = filtered.filter { !it.imagePath.isNullOrBlank() || !it.thumbnailPath.isNullOrBlank() }
        val countsByLabel = mutableMapOf<String, Int>()
        var totalObjectCount = 0
        for (rec in filtered) {
            totalObjectCount += rec.objectCount
            countsByLabel[rec.objectName] = (countsByLabel[rec.objectName] ?: 0) + rec.objectCount
        }
        val sortedCounts = countsByLabel.entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value }

        val answer = buildAnswerText(
            parsed = parsed,
            totalRecords = filtered.size,
            totalImages = matchedImages.size,
            totalObjectCount = totalObjectCount,
            countsByLabel = sortedCounts,
            isDevanagari = isDevanagari
        )

        return MemoryQueryResult(
            query = parsed,
            matchedRecords = filtered,
            matchedImageRecords = matchedImages,
            totalObjectCount = totalObjectCount,
            countsByLabel = sortedCounts,
            answerText = answer,
            isDevanagariQuery = isDevanagari
        )
    }

    fun computeTimeBounds(
        period: MemoryTimePeriod,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        if (period == MemoryTimePeriod.ALL) return 0L to Long.MAX_VALUE

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis
        val endOfToday = startOfToday + 86_400_000L - 1L

        return when (period) {
            MemoryTimePeriod.TODAY -> startOfToday to endOfToday
            MemoryTimePeriod.YESTERDAY -> {
                val startYesterday = startOfToday - 86_400_000L
                startYesterday to (startOfToday - 1L)
            }
            MemoryTimePeriod.LAST_WEEK -> (startOfToday - 6L * 86_400_000L) to nowMs
            MemoryTimePeriod.LAST_MONTH -> (startOfToday - 29L * 86_400_000L) to nowMs
            MemoryTimePeriod.ALL -> 0L to Long.MAX_VALUE
        }
    }

    private fun buildAnswerText(
        parsed: ParsedMemoryQuery,
        totalRecords: Int,
        totalImages: Int,
        totalObjectCount: Int,
        countsByLabel: Map<String, Int>,
        isDevanagari: Boolean
    ): String {
        val periodHindi = when (parsed.period) {
            MemoryTimePeriod.TODAY -> "आज"
            MemoryTimePeriod.YESTERDAY -> "कल"
            MemoryTimePeriod.LAST_WEEK -> "पिछले 7 दिनों में"
            MemoryTimePeriod.LAST_MONTH -> "पिछले 30 दिनों में"
            MemoryTimePeriod.ALL -> "अब तक"
        }
        val periodRoman = when (parsed.period) {
            MemoryTimePeriod.TODAY -> "aaj"
            MemoryTimePeriod.YESTERDAY -> "kal"
            MemoryTimePeriod.LAST_WEEK -> "pichle 7 dinon mein"
            MemoryTimePeriod.LAST_MONTH -> "pichle 30 dinon mein"
            MemoryTimePeriod.ALL -> "ab tak"
        }

        if (totalRecords == 0) {
            val target = parsed.objectLabelFilter ?: parsed.categoryFilter?.displayName
            return if (isDevanagari) {
                if (target != null) "$periodHindi विज़ुअल मेमोरी में '$target' का कोई सेव रिकॉर्ड नहीं मिला।"
                else "$periodHindi विज़ुअल मेमोरी में कोई डिटेक्शन रिकॉर्ड सेव नहीं है।"
            } else {
                if (target != null) "Sir, $periodRoman visual memory mein '$target' ka koi saved record nahi mila."
                else "Sir, $periodRoman visual memory mein koi detection record save nahi hai."
            }
        }

        if (parsed.imagesOnly) {
            return if (isDevanagari) {
                "$periodHindi कुल $totalImages सेव तस्वीरें मिलीं ($totalRecords रिकॉर्ड)।"
            } else {
                "Sir, $periodRoman kul $totalImages saved images mili hain ($totalRecords records)."
            }
        }

        if (parsed.wantsCount && parsed.objectLabelFilter != null) {
            return if (isDevanagari) {
                "$periodHindi कुल $totalObjectCount बार '${parsed.objectLabelFilter}' देखा गया ($totalRecords रिकॉर्ड, $totalImages तस्वीरें)।"
            } else {
                "Sir, $periodRoman kul $totalObjectCount baar '${parsed.objectLabelFilter}' detect hua ($totalRecords records, $totalImages images)."
            }
        }

        val summary = countsByLabel.entries.take(6).joinToString(", ") { (label, count) -> "$label: $count" }
        return if (isDevanagari) {
            "$periodHindi $totalRecords रिकॉर्ड ($totalObjectCount ऑब्जेक्ट, $totalImages तस्वीरें): $summary।"
        } else {
            "Sir, $periodRoman $totalRecords records ($totalObjectCount objects, $totalImages images): $summary."
        }
    }

    fun isMemoryVoiceQuery(spokenText: String): Boolean {
        val text = spokenText.trim().lowercase()
        return "मेमोरी" in text || "memory" in text || "इतिहास" in text || "history" in text ||
            "आज कैमरे" in text || "कल कौन" in text || "पिछले सप्ताह" in text ||
            "पिछले महीने" in text || "पहले कितनी" in text || "सभी तस्वीरें" in text ||
            "kitni car" in text || "pichle hafte" in text || "kal kya" in text
    }
}
