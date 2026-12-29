package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AiProvider
import com.example.model.AppSettings

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val highlightlyKey = prefs.getString(KEY_HIGHLIGHTLY, "").orEmpty().trim()
        val highlightlyBaseUrl = prefs.getString(KEY_HIGHLIGHTLY_BASE_URL, AppSettings.DEFAULT_HIGHLIGHTLY_BASE_URL)
            .orEmpty().trim().ifBlank { AppSettings.DEFAULT_HIGHLIGHTLY_BASE_URL }
        val geminiKey = prefs.getString(KEY_GEMINI, "").orEmpty().trim()
        val groqKey = prefs.getString(KEY_GROQ, "").orEmpty().trim()
        val openRouterKey = prefs.getString(KEY_OPEN_ROUTER, "").orEmpty().trim()
        val primaryAi = AiProvider.fromId(prefs.getString(KEY_PRIMARY_AI, AiProvider.GEMINI.id))
        val season = prefs.getInt(KEY_SEASON, DEFAULT_SEASON)

        return AppSettings(
            highlightlyKey = highlightlyKey,
            highlightlyBaseUrl = highlightlyBaseUrl,
            geminiKey = geminiKey,
            groqKey = groqKey,
            openRouterKey = openRouterKey,
            primaryAiProvider = primaryAi,
            season = season
        )
    }

    fun saveSettings(
        highlightlyKey: String,
        highlightlyBaseUrl: String,
        geminiKey: String,
        groqKey: String,
        openRouterKey: String,
        primaryAiProvider: AiProvider,
        season: Int
    ) {
        val cleanBase = highlightlyBaseUrl.trim()
            .ifBlank { AppSettings.DEFAULT_HIGHLIGHTLY_BASE_URL }
            .trimEnd('/')
        prefs.edit()
            .putString(KEY_HIGHLIGHTLY, highlightlyKey.trim())
            .putString(KEY_HIGHLIGHTLY_BASE_URL, cleanBase)
            .putString(KEY_GEMINI, geminiKey.trim())
            .putString(KEY_GROQ, groqKey.trim())
            .putString(KEY_OPEN_ROUTER, openRouterKey.trim())
            .putString(KEY_PRIMARY_AI, primaryAiProvider.id)
            .putInt(KEY_SEASON, season.coerceIn(2015, 2035))
            // Remove legacy keys if they existed on device
            .remove("apiFootballKey")
            .remove("footballDataKey")
            .remove("dataProvider")
            .apply()
    }

    fun loadFavoriteLeagues(): Set<Int> =
        prefs.getStringSet(KEY_FAVORITE_LEAGUES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

    fun saveFavoriteLeagues(ids: Set<Int>) {
        prefs.edit()
            .putStringSet(KEY_FAVORITE_LEAGUES, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun loadFavoriteFixtures(): Set<Int> =
        prefs.getStringSet(KEY_FAVORITE_FIXTURES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

    fun saveFavoriteFixtures(ids: Set<Int>) {
        prefs.edit()
            .putStringSet(KEY_FAVORITE_FIXTURES, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun clearSessionCache() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(CACHE_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "predicsport_prefs"
        private const val KEY_HIGHLIGHTLY = "highlightlyKey"
        private const val KEY_HIGHLIGHTLY_BASE_URL = "highlightlyBaseUrl"
        private const val KEY_GEMINI = "geminiKey"
        private const val KEY_GROQ = "groqKey"
        private const val KEY_OPEN_ROUTER = "openRouterKey"
        private const val KEY_PRIMARY_AI = "primaryAiProvider"
        private const val KEY_SEASON = "temporada"
        private const val KEY_FAVORITE_LEAGUES = "favorite_leagues"
        private const val KEY_FAVORITE_FIXTURES = "favorite_fixtures"
        private const val CACHE_PREFIX = "session_cache_"
        const val DEFAULT_SEASON = 2026
    }
}
