package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettings

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val apiFootballKey = prefs.getString(KEY_API_FOOTBALL, "").orEmpty().trim()
        val geminiKey = prefs.getString(KEY_GEMINI, "").orEmpty().trim()
        val season = prefs.getInt(KEY_SEASON, DEFAULT_SEASON)

        return AppSettings(
            apiFootballKey = apiFootballKey,
            geminiKey = geminiKey,
            season = season
        )
    }

    fun saveSettings(apiFootballKey: String, geminiKey: String, season: Int) {
        prefs.edit()
            .putString(KEY_API_FOOTBALL, apiFootballKey.trim())
            .putString(KEY_GEMINI, geminiKey.trim())
            .putInt(KEY_SEASON, season.coerceIn(2015, 2035))
            .apply()
    }

    fun loadFavoriteLeagues(): Set<Int> {
        return prefs.getStringSet(KEY_FAVORITE_LEAGUES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()
    }

    fun saveFavoriteLeagues(ids: Set<Int>) {
        prefs.edit()
            .putStringSet(KEY_FAVORITE_LEAGUES, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun loadFavoriteFixtures(): Set<Int> {
        return prefs.getStringSet(KEY_FAVORITE_FIXTURES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()
    }

    fun saveFavoriteFixtures(ids: Set<Int>) {
        prefs.edit()
            .putStringSet(KEY_FAVORITE_FIXTURES, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun saveSessionCache(key: String, json: String) {
        prefs.edit().putString(CACHE_PREFIX + key, json).apply()
    }

    fun loadSessionCache(key: String): String? {
        return prefs.getString(CACHE_PREFIX + key, null)
    }

    fun clearSessionCache() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(CACHE_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "predicsport_prefs"
        private const val KEY_API_FOOTBALL = "apiFootballKey"
        private const val KEY_GEMINI = "geminiKey"
        private const val KEY_SEASON = "temporada"
        private const val KEY_FAVORITE_LEAGUES = "favorite_leagues"
        private const val KEY_FAVORITE_FIXTURES = "favorite_fixtures"
        private const val CACHE_PREFIX = "session_cache_"
        const val DEFAULT_SEASON = 2026
    }
}
