package com.visionai.smartcamera.data.voice

import java.util.Locale

enum class VoiceProfile(
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val defaultPitch: Float,
    val defaultRate: Float,
    val wantsMale: Boolean,
    val wantsSubtleDsp: Boolean,
    val wantsBritishForEnglish: Boolean
) {
    DEEP_JARVIS_MALE(
        displayName = "Deep JARVIS Male",
        shortLabel = "JARVIS Deep",
        description = "Deep, calm, authoritative baritone with subtle cinematic warmth (inspired character, not a clone)",
        defaultPitch = 0.78f,
        defaultRate = 0.92f,
        wantsMale = true,
        wantsSubtleDsp = true,
        wantsBritishForEnglish = true
    ),
    NATURAL_MALE(
        displayName = "Natural Male",
        shortLabel = "Natural Male",
        description = "Clear, balanced masculine voice without audio processing",
        defaultPitch = 0.88f,
        defaultRate = 0.97f,
        wantsMale = true,
        wantsSubtleDsp = false,
        wantsBritishForEnglish = true
    ),
    FEMALE(
        displayName = "Female",
        shortLabel = "Female",
        description = "Optional natural female assistant voice",
        defaultPitch = 1.02f,
        defaultRate = 1.00f,
        wantsMale = false,
        wantsSubtleDsp = false,
        wantsBritishForEnglish = false
    )
}

enum class VoiceGender(val label: String) {
    MALE("Male"),
    FEMALE("Female"),
    UNSPECIFIED("Unverified")
}

data class TtsEngineDescriptor(
    val packageName: String,
    val label: String,
    val isDefault: Boolean = false
)

data class VoiceDescriptor(
    val name: String,
    val localeTag: String,
    val quality: Int = 300,
    val isNetworkRequired: Boolean = false,
    val features: Set<String> = emptySet(),
    val detectedGender: VoiceGender = JarvisVoiceCatalog.classifyGender(name, features)
) {
    val isHindi: Boolean
        get() = localeTag.lowercase(Locale.ROOT).startsWith("hi")

    val isBritishEnglish: Boolean
        get() {
            val tag = localeTag.lowercase(Locale.ROOT).replace('_', '-')
            return tag.startsWith("en-gb")
        }

    val isEnglish: Boolean
        get() = localeTag.lowercase(Locale.ROOT).startsWith("en")

    fun displayTitle(): String {
        val langLabel = when {
            isHindi -> "Hindi"
            isBritishEnglish -> "English (UK)"
            isEnglish -> "English"
            else -> localeTag
        }
        val mode = if (isNetworkRequired) "Online" else "Offline"
        val genderText = when (detectedGender) {
            VoiceGender.MALE -> "Male"
            VoiceGender.FEMALE -> "Female"
            VoiceGender.UNSPECIFIED -> "Gender unverified"
        }
        return "$langLabel • $genderText • $mode"
    }
}

data class VoiceSelectionResult(
    val selectedVoice: VoiceDescriptor?,
    val hasConfirmedGenderMatch: Boolean,
    val hasHindiVoice: Boolean,
    val usedManualOverride: Boolean,
    val statusMessage: String
)

/**
 * Pure-JVM voice metadata classifier and ranking engine for Android TTS voices.
 * Honest by design: opaque vendor IDs (such as Google TTS hi-in-x-hi* names) are marked
 * [VoiceGender.UNSPECIFIED] rather than claiming unverified gender accuracy.
 */
object JarvisVoiceCatalog {

    private val explicitMaleTokens = listOf(
        "male", "masculine", "_man", "-man", "boy", "baritone", "bass",
        "rishi", "arjun", "kunal", "prabhat", "madhur", "vikram", "amit", "rohan",
        "daniel", "george", "arthur", "oliver", "brian", "ryan", "alfie", "harry",
        "en-gb-x-gbb", "en-gb-x-gbd", "en-gb-x-rjs",
        "en-us-x-iom", "en-us-x-iol", "en-us-x-tpd", "en-us-x-tpc",
        "hi_in_male", "hi-in-male", "-m-", "_m_"
    )

    private val explicitFemaleTokens = listOf(
        "female", "feminine", "woman", "girl", "soprano",
        "swara", "aditi", "priya", "neerja", "heera", "ananya", "kajal", "kavya",
        "sonia", "libby", "serena", "kate", "martha", "amy", "emma",
        "en-gb-x-gba", "en-gb-x-gbc", "en-gb-x-fis",
        "hi_in_female", "hi-in-female", "-f-", "_f_"
    )

    fun classifyGender(voiceName: String, features: Set<String>): VoiceGender {
        val normalizedFeatures = features.map { it.trim().lowercase(Locale.ROOT) }
        for (feat in normalizedFeatures) {
            when {
                feat == "gender=male" || feat == "male" || feat == "masculine" -> return VoiceGender.MALE
                feat == "gender=female" || feat == "female" || feat == "feminine" -> return VoiceGender.FEMALE
                feat.contains("gender") && feat.contains("female") -> return VoiceGender.FEMALE
                feat.contains("gender") && feat.contains("male") -> return VoiceGender.MALE
            }
        }

        val lower = voiceName.trim().lowercase(Locale.ROOT)
        // Check female first so "female" never matches the substring "male".
        if (explicitFemaleTokens.any { lower.contains(it) }) return VoiceGender.FEMALE
        if (explicitMaleTokens.any { lower.contains(it) }) return VoiceGender.MALE

        // eSpeak-style suffixes (e.g., hi+m3, en-gb+m1, hi+f2)
        if (Regex("\\+f\\d*$").containsMatchIn(lower)) return VoiceGender.FEMALE
        if (Regex("\\+m\\d*$").containsMatchIn(lower)) return VoiceGender.MALE

        return VoiceGender.UNSPECIFIED
    }

    fun selectBestVoice(
        voices: List<VoiceDescriptor>,
        profile: VoiceProfile,
        preferHindi: Boolean,
        preferredVoiceName: String? = null
    ): VoiceSelectionResult {
        if (voices.isEmpty()) {
            return VoiceSelectionResult(
                selectedVoice = null,
                hasConfirmedGenderMatch = false,
                hasHindiVoice = false,
                usedManualOverride = false,
                statusMessage = "No TTS voices reported by the active engine. Install supported voice data."
            )
        }

        val hasHindi = voices.any { it.isHindi }
        val manualClean = preferredVoiceName?.trim().orEmpty()
        if (manualClean.isNotEmpty()) {
            val manual = voices.firstOrNull { it.name == manualClean }
            if (manual != null) {
                val genderMatched = when {
                    profile.wantsMale -> manual.detectedGender == VoiceGender.MALE
                    else -> manual.detectedGender == VoiceGender.FEMALE
                }
                val message = when {
                    genderMatched -> "Manual voice active: ${manual.name} (${manual.displayTitle()})."
                    manual.detectedGender == VoiceGender.UNSPECIFIED ->
                        "Manual voice active: ${manual.name} (engine does not disclose gender)."
                    else -> "Manual voice active: ${manual.name} (${manual.detectedGender.label})."
                }
                return VoiceSelectionResult(
                    selectedVoice = manual,
                    hasConfirmedGenderMatch = genderMatched,
                    hasHindiVoice = hasHindi,
                    usedManualOverride = true,
                    statusMessage = message
                )
            }
        }

        val ranked = voices.sortedByDescending { scoreVoice(it, profile, preferHindi) }
        val best = ranked.first()
        val confirmedGender = if (profile.wantsMale) {
            best.detectedGender == VoiceGender.MALE
        } else {
            best.detectedGender == VoiceGender.FEMALE
        }

        val missingGenderHint = when {
            profile.wantsMale && preferHindi && !hasHindi ->
                "No Hindi voice pack installed. Using ${best.name} (${best.localeTag}). Install Hindi voice data for natural Hindi speech."
            profile.wantsMale && !confirmedGender && best.detectedGender == VoiceGender.FEMALE ->
                "No male voice installed on this engine. Using ${best.name} as fallback; install a male voice pack or switch TTS engine."
            profile.wantsMale && !confirmedGender ->
                "Selected ${best.name} (${best.displayTitle()}). This engine hides voice gender metadata; tap Test or choose another Hindi voice below if it sounds female."
            !profile.wantsMale && !confirmedGender ->
                "Selected ${best.name} (${best.displayTitle()}). Gender not disclosed by engine."
            else ->
                "Selected ${best.name} (${best.displayTitle()})."
        }

        return VoiceSelectionResult(
            selectedVoice = best,
            hasConfirmedGenderMatch = confirmedGender,
            hasHindiVoice = hasHindi,
            usedManualOverride = false,
            statusMessage = missingGenderHint
        )
    }

    /** Returns installed voices prioritized for display in Settings (Hindi first, then UK English, then others). */
    fun sortVoicesForPicker(
        voices: List<VoiceDescriptor>,
        profile: VoiceProfile,
        preferHindi: Boolean
    ): List<VoiceDescriptor> {
        return voices
            .filter { it.isHindi || it.isBritishEnglish || it.isEnglish }
            .ifEmpty { voices }
            .sortedByDescending { scoreVoice(it, profile, preferHindi) }
    }

    private fun scoreVoice(
        voice: VoiceDescriptor,
        profile: VoiceProfile,
        preferHindi: Boolean
    ): Int {
        var score = 0
        val tag = voice.localeTag.lowercase(Locale.ROOT).replace('_', '-')

        // Language score
        score += if (preferHindi) {
            when {
                tag == "hi-in" || tag.startsWith("hi-in-") -> 100
                voice.isHindi -> 85
                voice.isBritishEnglish && profile.wantsBritishForEnglish -> 35
                voice.isBritishEnglish -> 20
                voice.isEnglish -> 10
                else -> -20
            }
        } else {
            when {
                voice.isBritishEnglish && profile.wantsBritishForEnglish -> 105
                tag == "en-us" || tag.startsWith("en-us-") -> 85
                voice.isEnglish -> 75
                voice.isHindi -> 25
                else -> -20
            }
        }

        // Gender match score
        score += if (profile.wantsMale) {
            when (voice.detectedGender) {
                VoiceGender.MALE -> 70
                VoiceGender.UNSPECIFIED -> 20
                VoiceGender.FEMALE -> -70
            }
        } else {
            when (voice.detectedGender) {
                VoiceGender.FEMALE -> 70
                VoiceGender.UNSPECIFIED -> 15
                VoiceGender.MALE -> -70
            }
        }

        // Prefer offline voices for low-latency dashcam alerts
        if (!voice.isNetworkRequired) {
            score += 25
        }

        // Quality bonus
        score += (voice.quality / 100).coerceIn(0, 5) * 3

        return score
    }

    /** Formats a human-readable diagnostic summary of the active TTS voice setup. */
    fun buildDiagnosticsSummary(
        enginePackage: String,
        engineLabel: String,
        voice: VoiceDescriptor?,
        profile: VoiceProfile,
        pitch: Float,
        rate: Float,
        dspStatus: String
    ): String {
        val engineText = engineLabel.ifBlank { enginePackage.ifBlank { "System default" } }
        val voiceText = voice?.name ?: "Engine default (none enumerated)"
        return "Engine: $engineText | Voice: $voiceText | Profile: ${profile.displayName} | " +
            "Pitch: ${String.format(Locale.US, "%.2f", pitch)} | " +
            "Rate: ${String.format(Locale.US, "%.2f", rate)}x | DSP: $dspStatus"
    }
}
