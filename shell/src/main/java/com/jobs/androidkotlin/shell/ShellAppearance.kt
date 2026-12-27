package com.jobs.androidkotlin.shell

import android.content.Context
import android.content.res.Configuration
import org.json.JSONObject
import java.util.Locale

public enum class ShellTheme(val label: String, val icon: String) {
    SYSTEM("跟随系统", "◐"), LIGHT("白天", "☀"), DARK("黑夜", "☾")
}

public data class ShellLanguage(val key: String, val label: String)

public class ShellAppearance(private val context: Context) {
    private val preferences = context.getSharedPreferences("jobs.kotlin.shell", Context.MODE_PRIVATE)
    private val titles = dictionary("titles.json")
    private val uiStrings = dictionary("ui-strings.json")
    private val configuration get() = context.resources.configuration
    val languages = listOf(
        ShellLanguage("system", "🌐"), ShellLanguage("zh-Hans", "🇨🇳 简体中文"), ShellLanguage("zh-Hant", "🇨🇳 繁體中文"),
        ShellLanguage("bo", "🇨🇳 བོད་སྐད།"), ShellLanguage("en", "🇺🇸 English"), ShellLanguage("ja", "🇯🇵 日本語"),
        ShellLanguage("fr", "🇫🇷 Français"), ShellLanguage("es", "🇪🇸 Español"), ShellLanguage("de", "🇩🇪 Deutsch"),
        ShellLanguage("ru", "🇷🇺 Русский"), ShellLanguage("ko", "🇰🇷 한국어"), ShellLanguage("tl", "🇵🇭 Filipino"))
    var theme: ShellTheme
        get() = ShellTheme.entries.find { it.name == preferences.getString("theme", "SYSTEM") } ?: ShellTheme.SYSTEM
        set(value) { preferences.edit().putString("theme", value.name).apply() }
    var language: String
        get() = preferences.getString("language", "system")?.takeIf { key -> languages.any { it.key == key } } ?: "system"
        set(value) { preferences.edit().putString("language", value).apply() }
    var launchSplash: Boolean
        get() = preferences.getBoolean("splash", true)
        set(value) { preferences.edit().putBoolean("splash", value).apply() }
    var returnToTop: Boolean
        get() = preferences.getBoolean("returnToTop", true)
        set(value) { preferences.edit().putBoolean("returnToTop", value).apply() }
    var collapseOnReturn: Boolean
        get() = preferences.getBoolean("collapseOnReturn", true)
        set(value) { preferences.edit().putBoolean("collapseOnReturn", value).apply() }
    var showClock: Boolean
        get() = preferences.getBoolean("clock", true)
        set(value) { preferences.edit().putBoolean("clock", value).apply() }

    val colors get() = when (theme) {
        ShellTheme.LIGHT -> ShellColors.day
        ShellTheme.DARK -> ShellColors.night
        ShellTheme.SYSTEM -> if ((configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) {
            ShellColors.night
        } else ShellColors.day
    }
    val languageKey: String get() {
        if (language != "system") return language
        val configured = configuration.locales
        for (index in 0 until configured.size()) systemKey(configured[index])?.let { return it }
        return "zh-Hans"
    }
    val locale: Locale get() = Locale.forLanguageTag(languageKey)

    fun text(source: String): String {
        val key = languageKey
        return uiStrings.optJSONObject(key)?.optString(source)?.takeIf { it.isNotBlank() }
            ?: titles.optJSONObject(key)?.optString(source)?.takeIf { it.isNotBlank() }
            ?: source
    }

    fun languageLabel(candidate: ShellLanguage): String =
        if (candidate.key == "system") "${candidate.label} ${text("跟随系统")}" else candidate.label

    private fun systemKey(configured: Locale): String? {
        if (configured.language == "fil") return "tl"
        if (configured.language == "zh") {
            if (configured.script == "Hans") return "zh-Hans"
            return if (configured.script == "Hant" || configured.country in setOf("TW", "HK", "MO")) "zh-Hant" else "zh-Hans"
        }
        return configured.language.takeIf { key -> languages.any { it.key == key } }
    }

    private fun dictionary(name: String): JSONObject = context.assets.open(name).bufferedReader().use { JSONObject(it.readText()) }
}
