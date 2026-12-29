package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettings
import com.example.model.DataProvider

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val providerId = prefs.getString(KEY_DATA_PROVIDER, DataProvider.FOOTBALL_DATA.id)
        val dataProvider = DataProvider.fromId(providerId)
        val footballDataKey = prefs.getString(KEY_FOOTBALL_DATA, "").orEmpty().trim()
        val apiFootballKey = prefs.getString(KEY_API_FOOTBALL, "").orEmpty().trim()
        val geminiKey = prefs.getString(KEY_GEMINI, "").orEmpty().trim()
        val season = prefs.getInt(KEY_SEASON, DEFAULT_SEASON)

        return AppSettings(
            dataProvider = dataProvider,
            footballDataKey = footballDataKey,
            apiFootballKey = apiFootballKey,
            geminiKey = geminiKey,
            season = season
        )
    }

    fun saveSettings(
        dataProvider: DataProvider,
        footballDataKey: String,
        apiFootballKey: String,
        geminiKey: String,
        season: Int
    ) {
        prefs.edit()
            .putString(KEY_DATA_PROVIDER, dataProvider.id)
            .putString(KEY_FOOTBALL_DATA, footballDataKey.trim())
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
        private const val KEY_DATA_PROVIDER = "dataProvider"
        private const val KEY_FOOTBALL_DATA = "footballDataKey"
        private const val KEY_API_FOOTBALL = "apiFootballKey"
        private const val KEY_GEMINI = "geminiKey"
        private const val KEY_SEASON = "temporada"
        private const val KEY_FAVORITE_LEAGUES = "favorite_leagues"
        private const val KEY_FAVORITE_FIXTURES = "favorite_fixtures"
        private const val CACHE_PREFIX = "session_cache_"
        const val DEFAULT_SEASON = 2026
    }
}
