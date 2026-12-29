package com.example.data

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Resolves real team crests using a strict 4-tier priority chain:
 * 1. Explicit logo/crest/image URL (or numeric team ID) from the Open Matchday CSV.
 * 2. Live logo returned by Highlightly (registered at runtime when configured).
 * 3. Bundled dictionary in assets/team_logos.json mapped to public API-Sports PNG CDN URLs.
 * 4. Fallback: deterministic colored circular badge with 2-letter uppercase initials (handled in UI).
 */
object TeamLogoResolver {

    private const val DEFAULT_CDN_BASE = "https://media.api-sports.io/football/teams/"
    private const val ASSET_FILE = "team_logos.json"

    @Volatile
    private var initialized = false

    @Volatile
    private var cdnBase: String = DEFAULT_CDN_BASE

    private val localIdMap = ConcurrentHashMap<String, Int>()
    private val highlightlyLogoMap = ConcurrentHashMap<String, String>()
    private val resolvedUrlCache = ConcurrentHashMap<String, String>()

    // Curated dark-theme-friendly saturated colors for deterministic monogram fallback badges
    private val FALLBACK_COLORS = longArrayOf(
        0xFF0E7490L, // Deep Cyan
        0xFF1D4ED8L, // Royal Blue
        0xFF047857L, // Emerald
        0xFFB91C1CL, // Crimson
        0xFF6D28D9L, // Violet
        0xFFB45309L, // Amber Dark
        0xFF0F766EL, // Teal
        0xFFBE185DL, // Berry
        0xFF4338CAL, // Indigo
        0xFF334155L, // Slate
        0xFF15803DL, // Forest Green
        0xFFC2410CL  // Burnt Orange
    )

    private val IGNORED_PREFIXES = setOf(
        "fc", "cf", "afc", "ac", "as", "sc", "sv", "ssc", "ss", "rc", "rcd",
        "ud", "cd", "sd", "ca", "us", "sl", "cp", "vfb", "vfl", "fsv", "tsg",
        "bsc", "bv", "rb", "losc", "ogc", "aj", "stade", "olympique", "rc",
        "deportivo", "club", "fk", "sk", "bc", "calcio", "1"
    )

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            try {
                val jsonText = context.applicationContext.assets
                    .open(ASSET_FILE)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                loadFromJson(jsonText)
            } catch (_: Exception) {
                // Keep empty map so UI safely falls back to monogram badges
            } finally {
                initialized = true
            }
        }
    }

    internal fun loadFromJson(jsonText: String) {
        val root = JSONObject(jsonText)
        cdnBase = root.optString("cdnBase", DEFAULT_CDN_BASE)
            .ifBlank { DEFAULT_CDN_BASE }
            .let { if (it.endsWith("/")) it else "$it/" }
        val teamsObj = root.optJSONObject("teams") ?: return
        val keys = teamsObj.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val id = teamsObj.optInt(rawKey, -1)
            if (id > 0) {
                localIdMap[normalize(rawKey)] = id
            }
        }
        resolvedUrlCache.clear()
    }

    /**
     * Priority 2 registration: stores a verified crest URL returned by Highlightly.
     */
    fun registerHighlightlyLogo(teamName: String, logoUrl: String?) {
        val cleanUrl = logoUrl?.trim().orEmpty()
        if (!isValidHttpUrl(cleanUrl)) return
        val key = normalize(teamName)
        if (key.isEmpty()) return
        highlightlyLogoMap[key] = cleanUrl
        resolvedUrlCache[key] = cleanUrl
    }

    fun clearHighlightlyLogos() {
        highlightlyLogoMap.clear()
        resolvedUrlCache.clear()
    }

    /**
     * Resolves the best crest URL for [teamName], or returns empty string when UI should show initials.
     */
    fun resolveLogoUrl(
        teamName: String,
        csvLogoUrl: String? = null,
        csvTeamId: String? = null
    ): String {
        // Priority 1a: Direct logo/crest/image URL from CSV
        val directUrl = csvLogoUrl?.trim().orEmpty()
        if (isValidHttpUrl(directUrl)) return directUrl

        // Priority 1b: Numeric team ID from CSV mapped to public CDN URL
        val cleanCsvId = csvTeamId?.trim().orEmpty()
        if (cleanCsvId.isNotEmpty() && cleanCsvId.all { it.isDigit() } && cleanCsvId.toIntOrNull()?.let { it > 0 } == true) {
            return "$cdnBase$cleanCsvId.png"
        }

        val normName = normalize(teamName)
        if (normName.isEmpty()) return ""

        // Priority 2: Highlightly cached logo
        highlightlyLogoMap[normName]?.let { return it }
        highlightlyLogoMap.entries.firstOrNull { (k, _) ->
            k.length >= 4 && (normName.contains(k) || k.contains(normName))
        }?.value?.let { return it }

        // Fast memoized lookup for Priority 3
        resolvedUrlCache[normName]?.let { return it }

        // Priority 3: Local JSON dictionary (exact -> stripped prefix/suffix -> safe substring)
        val matchedId = lookupLocalTeamId(teamName, normName)
        if (matchedId != null && matchedId > 0) {
            val url = "$cdnBase$matchedId.png"
            resolvedUrlCache[normName] = url
            return url
        }

        return ""
    }

    private fun lookupLocalTeamId(rawName: String, normName: String): Int? {
        localIdMap[normName]?.let { return it }

        // Try stripped tokens (e.g. "FC Barcelona" -> "barcelona", "AC Milan" -> "milan")
        val stripped = stripClubAffixes(rawName)
        if (stripped.isNotEmpty()) {
            localIdMap[stripped]?.let { return it }
        }

        // Guard against ambiguous Manchester matches
        if (normName.contains("manchester") || normName.startsWith("man")) {
            return when {
                normName.contains("city") -> localIdMap["manchestercity"]
                normName.contains("united") || normName.contains("utd") -> localIdMap["manchesterunited"]
                else -> null
            }
        }

        // Safe substring matching prioritizing longest alias to avoid false positives
        val bestKey = localIdMap.keys
            .filter { key ->
                key.length >= 5 && (normName.contains(key) || (stripped.length >= 5 && stripped.contains(key)))
            }
            .maxByOrNull { it.length }
        if (bestKey != null) return localIdMap[bestKey]

        return null
    }

    /**
     * Generates 2-letter uppercase initials for the fallback badge (e.g., Hull City -> HU, Leeds -> LE,
     * Spurs -> SP, Brighton -> BR).
     */
    fun extractInitials(teamName: String): String {
        val cleaned = teamName
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .trim()
        if (cleaned.isEmpty()) return "FC"

        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val meaningfulWord = words.firstOrNull { w ->
            w.lowercase(Locale.US) !in IGNORED_PREFIXES && w.length >= 2
        } ?: words.first()

        val ascii = foldAccents(meaningfulWord)
            .uppercase(Locale.US)
            .filter { it.isLetterOrDigit() }

        return when {
            ascii.length >= 2 -> ascii.take(2)
            ascii.length == 1 && words.size >= 2 -> {
                val second = foldAccents(words[1]).uppercase(Locale.US).filter { it.isLetterOrDigit() }
                (ascii + second.take(1)).padEnd(2, 'X')
            }
            ascii.length == 1 -> "${ascii}X"
            else -> "FC"
        }
    }

    /**
     * Returns an ARGB color Long chosen deterministically from the team name.
     */
    fun deterministicColorArgb(teamName: String): Long {
        val key = normalize(teamName).ifEmpty { teamName }
        val idx = abs(key.hashCode()) % FALLBACK_COLORS.size
        return FALLBACK_COLORS[idx]
    }

    fun normalize(name: String): String = foldAccents(name)
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]"), "")

    private fun stripClubAffixes(name: String): String {
        val tokens = foldAccents(name)
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in IGNORED_PREFIXES }
        return tokens.joinToString("")
    }

    private fun foldAccents(input: String): String = input
        .replace("á", "a").replace("à", "a").replace("ä", "a").replace("â", "a")
        .replace("é", "e").replace("è", "e").replace("ë", "e").replace("ê", "e")
        .replace("í", "i").replace("ì", "i").replace("ï", "i").replace("î", "i")
        .replace("ó", "o").replace("ò", "o").replace("ö", "o").replace("ô", "o")
        .replace("ú", "u").replace("ù", "u").replace("ü", "u").replace("û", "u")
        .replace("ñ", "n").replace("ç", "c").replace("ø", "o").replace("ß", "ss")
        .replace("Á", "A").replace("É", "E").replace("Í", "I").replace("Ó", "O")
        .replace("Ú", "U").replace("Ü", "U").replace("Ö", "O").replace("Ä", "A")
        .replace("Ñ", "N").replace("Ç", "C")

    private fun isValidHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}
