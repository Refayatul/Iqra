package com.refayatul.iqra.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import dev.tilawa.SessionPolicy
import java.util.Locale

/**
 * Supported app UI & reading languages. Original Arabic Quran text always remains visible.
 */
enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val isRtl: Boolean,
    val defaultTafsir: TafsirSource,
    val defaultShowEnglish: Boolean,
    val defaultShowBangla: Boolean
) {
    ARABIC("ar", "العربية", true, TafsirSource.MUYASSAR_AR, false, false),
    ENGLISH("en", "English", false, TafsirSource.IBN_KATHIR_EN, true, false),
    BANGLA("bn", "বাংলা", false, TafsirSource.ABU_BAKR_ZAKARIA, false, true),
    URDU("ur", "اردو", true, TafsirSource.IBN_KATHIR_EN, true, false),
    INDONESIAN("id", "Bahasa Indonesia", false, TafsirSource.IBN_KATHIR_EN, true, false),
    MALAY("ms", "Bahasa Melayu", false, TafsirSource.IBN_KATHIR_EN, true, false),
    TURKISH("tr", "Türkçe", false, TafsirSource.IBN_KATHIR_EN, true, false),
    FRENCH("fr", "Français", false, TafsirSource.IBN_KATHIR_EN, true, false);

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.find { it.code == code } ?: ENGLISH
    }
}

private val LETTER_CLASSES = listOf(
    "consonant_qaf_kaf",
    "consonant_sad_sin",
    "consonant_dad_dal",
    "consonant_ta_ta",
    "consonant_h_ha",
    "consonant_ain_hamza",
    "consonant_dhal_zay",
    "consonant_tha_sin",
    "consonant_zha_dhal",
    "consonant_kha_ha",
    "consonant_shin_sin",
    "consonant_other"
)

/**
 * Individual pronunciation/tajweed rules matching Tilawa's customizable rule switches.
 */
enum class TajweedRule(val key: String, val classes: List<String>) {
    LETTERS("letters", LETTER_CLASSES),
    VOWELS("vowels", listOf("short_vowel")),
    SHADDA("shadda", listOf("missing_shadda")),
    MADD("madd", listOf("madd_natural")),
    TAFKHEEM("tafkheem", listOf("tafkheem")),
    GHUNNA("ghunna", listOf("ghunna")),
    QALQALAH("qalqalah", listOf("qalqalah"));

    companion object {
        fun fromKey(key: String): TajweedRule? = entries.find { it.key == key }
    }
}

data class BookmarkEntry(val surah: Int, val ayah: Int)

fun encodeBookmarks(list: List<BookmarkEntry>): String =
    list.joinToString(",") { "${it.surah}:${it.ayah}" }

fun decodeBookmarks(raw: String?): List<BookmarkEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(",").mapNotNull { token ->
        val parts = token.trim().split(":")
        val s = parts.getOrNull(0)?.toIntOrNull()
        val a = parts.getOrNull(1)?.toIntOrNull()
        if (s != null && a != null && s > 0 && a > 0) BookmarkEntry(s, a) else null
    }.distinct()
}

fun toggleBookmarkEntry(list: List<BookmarkEntry>, entry: BookmarkEntry): List<BookmarkEntry> =
    if (entry in list) list.filterNot { it == entry } else listOf(entry) + list

/**
 * Tilawa sensitivity presets matching Easy (words only), Normal (default), and Strict (all 6 rules).
 */
enum class CheckingLevel(val key: String) {
    EASY("easy"),
    NORMAL("normal"),
    STRICT("strict");

    fun defaultRules(): Set<TajweedRule> = when (this) {
        EASY -> emptySet()
        NORMAL -> setOf(TajweedRule.LETTERS, TajweedRule.VOWELS, TajweedRule.SHADDA, TajweedRule.MADD)
        STRICT -> TajweedRule.entries.toSet()
    }

    fun toSessionPolicy(): SessionPolicy = buildSessionPolicy(this, defaultRules())

    companion object {
        fun fromKey(key: String?): CheckingLevel = entries.find { it.key == key } ?: NORMAL
    }
}

fun buildSessionPolicy(level: CheckingLevel, enabledRules: Set<TajweedRule>): SessionPolicy {
    val classes = TajweedRule.entries
        .filter { it in enabledRules }
        .flatMap { it.classes }
    val pronunciation = when {
        classes.isEmpty() -> null
        enabledRules.size == TajweedRule.entries.size -> SessionPolicy.Pronunciation.All
        else -> SessionPolicy.Pronunciation.Only(classes)
    }
    return when (level) {
        CheckingLevel.EASY -> SessionPolicy(
            confirm = SessionPolicy.Confirm.AfterDelay(2000L),
            countSelfCorrections = false,
            pronunciation = pronunciation
        )
        CheckingLevel.NORMAL -> SessionPolicy(
            pronunciation = pronunciation
        )
        CheckingLevel.STRICT -> SessionPolicy(
            confirm = SessionPolicy.Confirm.AfterDelay(1500L),
            pronunciation = pronunciation
        )
    }
}

class PreferenceStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasSelectedLanguage(): Boolean = prefs.contains(KEY_LANGUAGE)

    fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null))

    fun saveLanguage(language: AppLanguage, applyDefaults: Boolean) {
        prefs.edit().apply {
            putString(KEY_LANGUAGE, language.code)
            if (applyDefaults) {
                putBoolean(KEY_SHOW_ENGLISH, language.defaultShowEnglish)
                putBoolean(KEY_SHOW_BANGLA, language.defaultShowBangla)
                putString(KEY_TAFSIR_NAME, language.defaultTafsir.name)
            }
        }.apply()
    }

    fun getShowEnglish(defaultValue: Boolean): Boolean =
        prefs.getBoolean(KEY_SHOW_ENGLISH, defaultValue)

    fun setShowEnglish(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ENGLISH, enabled).apply()
    }

    fun getShowBangla(defaultValue: Boolean): Boolean =
        prefs.getBoolean(KEY_SHOW_BANGLA, defaultValue)

    fun setShowBangla(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_BANGLA, enabled).apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, false)

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun getCheckingLevel(): CheckingLevel =
        CheckingLevel.fromKey(prefs.getString(KEY_CHECKING_LEVEL, null))

    fun setCheckingLevel(level: CheckingLevel) {
        prefs.edit().putString(KEY_CHECKING_LEVEL, level.key).apply()
    }

    fun getArabicFontSizeSp(): Float =
        prefs.getFloat(KEY_FONT_SIZE_SP, 32f).coerceIn(24f, 42f)

    fun setArabicFontSizeSp(sizeSp: Float) {
        prefs.edit().putFloat(KEY_FONT_SIZE_SP, sizeSp.coerceIn(24f, 42f)).apply()
    }

    fun getSelectedTafsir(defaultSource: TafsirSource): TafsirSource {
        val savedName = prefs.getString(KEY_TAFSIR_NAME, null) ?: return defaultSource
        return TafsirSource.entries.find { it.name == savedName } ?: defaultSource
    }

    fun setSelectedTafsir(source: TafsirSource) {
        prefs.edit().putString(KEY_TAFSIR_NAME, source.name).apply()
    }

    fun isVibrateOnMistake(): Boolean = prefs.getBoolean(KEY_VIBRATE_MISTAKE, true)

    fun setVibrateOnMistake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATE_MISTAKE, enabled).apply()
    }

    fun isSoundOnMistake(): Boolean = prefs.getBoolean(KEY_SOUND_MISTAKE, false)

    fun setSoundOnMistake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_MISTAKE, enabled).apply()
    }

    fun isAutoHintOnStall(): Boolean = prefs.getBoolean(KEY_AUTO_HINT_STALL, true)

    fun setAutoHintOnStall(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_HINT_STALL, enabled).apply()
    }

    fun getEnabledTajweedRules(level: CheckingLevel): Set<TajweedRule> {
        val raw = prefs.getString(KEY_TAJWEED_RULES, null) ?: return level.defaultRules()
        if (raw.isBlank()) return emptySet()
        return raw.split(",").mapNotNull { TajweedRule.fromKey(it.trim()) }.toSet()
    }

    fun setEnabledTajweedRules(rules: Set<TajweedRule>) {
        prefs.edit().putString(KEY_TAJWEED_RULES, rules.joinToString(",") { it.key }).apply()
    }

    fun getLastRead(): BookmarkEntry? =
        decodeBookmarks(prefs.getString(KEY_LAST_READ, null)).firstOrNull()

    fun setLastRead(entry: BookmarkEntry) {
        prefs.edit().putString(KEY_LAST_READ, "${entry.surah}:${entry.ayah}").apply()
    }

    fun getBookmarks(): List<BookmarkEntry> =
        decodeBookmarks(prefs.getString(KEY_BOOKMARKS, null))

    fun setBookmarks(list: List<BookmarkEntry>) {
        prefs.edit().putString(KEY_BOOKMARKS, encodeBookmarks(list)).apply()
    }

    companion object {
        const val PREFS_NAME = "iqra_prefs"
        const val KEY_LANGUAGE = "app_language"
        private const val KEY_SHOW_ENGLISH = "show_english_translation"
        private const val KEY_SHOW_BANGLA = "show_bangla_translation"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_CHECKING_LEVEL = "checking_level"
        private const val KEY_FONT_SIZE_SP = "arabic_font_size_sp"
        private const val KEY_TAFSIR_NAME = "selected_tafsir"
        private const val KEY_VIBRATE_MISTAKE = "vibrate_on_mistake"
        private const val KEY_SOUND_MISTAKE = "sound_on_mistake"
        private const val KEY_AUTO_HINT_STALL = "auto_hint_stall"
        private const val KEY_TAJWEED_RULES = "tajweed_rules"
        private const val KEY_LAST_READ = "last_read"
        private const val KEY_BOOKMARKS = "bookmarks"
    }
}

object LocaleHelper {
    fun wrapContext(base: Context): Context {
        val prefs = base.getSharedPreferences(PreferenceStore.PREFS_NAME, Context.MODE_PRIVATE)
        val savedCode = prefs.getString(PreferenceStore.KEY_LANGUAGE, null) ?: return base
        val language = AppLanguage.fromCode(savedCode)
        val locale = Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
