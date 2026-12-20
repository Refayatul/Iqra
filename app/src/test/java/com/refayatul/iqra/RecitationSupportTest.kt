package com.refayatul.iqra

import com.refayatul.iqra.ui.*
import dev.tilawa.SessionPolicy
import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef
import org.junit.Assert.*
import org.junit.Test

class RecitationSupportTest {

    private fun sampleAyah(surah: Int = 1, ayah: Int = 2): Ayah = Ayah(
        surah = surah,
        ayah = ayah,
        text_uthmani = "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ",
        text_clean = "الحمد لله رب العالمين",
        surah_name = "سورة الفاتحة",
        surah_name_en = "Al-Faatiha",
        translationEn = "All praise is due to Allah, Lord of the worlds",
        translationBn = "যাবতীয় প্রশংসা আল্লাহ তাআলার"
    )

    private fun checker(
        id: String,
        state: String,
        errorClass: String,
        surah: Int = 1,
        ayah: Int = 2,
        word: Int = 2,
        due: Boolean = false
    ) = TilawaEvent.Checker(
        id = id,
        timeMs = 100L,
        state = state,
        errorClass = errorClass,
        location = WordRef(surah, ayah, word),
        expected = null,
        observed = null,
        confidence = 0.9,
        occurrence = 1,
        due = due,
        json = "{}"
    )

    @Test
    fun applyCheckerEvent_tracksConfirmedAndDueAndRemovesResolved() {
        val map = mutableMapOf<String, TilawaEvent.Checker>()

        // Plain suspected without due should not be added
        applyCheckerEvent(map, checker("m1", "suspected", "omitted_word", due = false))
        assertTrue(map.isEmpty())

        // Suspected with due=true should be shown
        applyCheckerEvent(map, checker("m1", "suspected", "omitted_word", due = true))
        assertEquals(1, map.size)

        // Resolved should remove it by id
        applyCheckerEvent(map, checker("m1", "resolved", "omitted_word"))
        assertTrue(map.isEmpty())

        // Confirmed should add, uncertain should remove
        applyCheckerEvent(map, checker("m2", "confirmed", "ghunna"))
        assertEquals("ghunna", map["m2"]?.errorClass)
        applyCheckerEvent(map, checker("m2", "uncertain", "ghunna"))
        assertTrue(map.isEmpty())
    }

    @Test
    fun classifyErrorState_handlesAllMemorizationAndTajweedClasses() {
        assertEquals(WordState.MISSING, classifyErrorState("omitted_word"))
        assertEquals(WordState.MISSING, classifyErrorState("skipped_passage"))

        listOf(
            "wrong_word",
            "added_word",
            "short_vowel",
            "missing_shadda",
            "madd_natural",
            "tafkheem",
            "ghunna",
            "qalqalah",
            "consonant_other",
            "consonant_emphatic"
        ).forEach { errorClass ->
            assertEquals("Expected WRONG for $errorClass", WordState.WRONG, classifyErrorState(errorClass))
        }
    }

    @Test
    fun buildWordCorrections_hidesUnrecitedWordsInHifzModeAndRevealsProgressAndMistakes() {
        val ayah = sampleAyah(1, 2) // 4 words
        val mistakes = listOf(checker("m1", "confirmed", "tafkheem", 1, 2, 4))

        val corrections = buildWordCorrections(
            ayah = ayah,
            mistakes = mistakes,
            activeWord = WordRef(1, 2, 2),
            maxReachedWord = WordRef(1, 2, 2),
            hideUnrecited = true
        )

        assertEquals(4, corrections.size)
        assertEquals(WordState.CORRECT, corrections[0].state) // word 1 already reached
        assertEquals(WordState.ACTIVE, corrections[1].state)  // word 2 currently active
        assertEquals(WordState.HIDDEN, corrections[2].state)  // word 3 not reached yet
        assertEquals(WordState.WRONG, corrections[3].state)   // word 4 has mistake, stays visible
        assertEquals("tafkheem", corrections[3].errorClass)
    }

    @Test
    fun adjacentAyah_navigatesAcrossAyahsAndStopsAtQuranBoundaries() {
        val ayahs = listOf(
            sampleAyah(1, 1),
            sampleAyah(1, 2),
            sampleAyah(2, 1)
        )

        assertNull(adjacentAyah(ayahs, 1, 1, -1))
        assertEquals(2, adjacentAyah(ayahs, 1, 1, +1)?.ayah)
        assertEquals(2, adjacentAyah(ayahs, 1, 2, +1)?.surah)
        assertEquals(2, adjacentAyah(ayahs, 2, 1, -1)?.ayah)
        assertNull(adjacentAyah(ayahs, 2, 1, +1))
    }

    @Test
    fun appLanguage_resolvesAllEightLocalesAndDefaultsWithoutHidingArabic() {
        assertEquals(8, AppLanguage.entries.size)
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("ar"))
        assertEquals(AppLanguage.BANGLA, AppLanguage.fromCode("bn"))
        assertEquals(AppLanguage.URDU, AppLanguage.fromCode("ur"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))

        // Arabic selection avoids forced English/Bangla translation clutter
        assertFalse(AppLanguage.ARABIC.defaultShowEnglish)
        assertFalse(AppLanguage.ARABIC.defaultShowBangla)
        // Bangla enables Bangla cleanly by default
        assertTrue(AppLanguage.BANGLA.defaultShowBangla)
        // English enables English cleanly by default
        assertTrue(AppLanguage.ENGLISH.defaultShowEnglish)
    }

    @Test
    fun checkingLevel_buildsTilawaPoliciesForEasyNormalStrict() {
        val easy = CheckingLevel.EASY.toSessionPolicy()
        assertNull(easy.pronunciation)
        assertEquals(SessionPolicy.Confirm.AfterDelay(2000L), easy.confirm)

        val normal = CheckingLevel.NORMAL.toSessionPolicy()
        assertTrue(normal.pronunciation is SessionPolicy.Pronunciation.Only)

        val strict = CheckingLevel.STRICT.toSessionPolicy()
        assertEquals(SessionPolicy.Pronunciation.All, strict.pronunciation)
    }

    @Test
    fun nextWordToReveal_stepsThroughAyahsAndStopsAtSurahEnd() {
        val ayah1 = sampleAyah(1, 2) // 4 words
        val ayah2 = sampleAyah(1, 3) // 4 words
        val surah = listOf(ayah1, ayah2)

        assertEquals(WordRef(1, 2, 1), nextWordToReveal(surah, null, fallbackSurah = 1, fallbackAyah = 2))
        assertEquals(WordRef(1, 2, 2), nextWordToReveal(surah, WordRef(1, 2, 1), fallbackSurah = 1, fallbackAyah = 2))
        assertEquals(WordRef(1, 3, 1), nextWordToReveal(surah, WordRef(1, 2, 4), fallbackSurah = 1, fallbackAyah = 2))
        assertNull(nextWordToReveal(surah, WordRef(1, 3, 4), fallbackSurah = 1, fallbackAyah = 2))
    }

    @Test
    fun extractMistakeSummaries_preservesIdExpectedAndObserved() {
        val ayah = sampleAyah(1, 2)
        val event = TilawaEvent.Checker(
            id = "m-42",
            timeMs = 150L,
            state = "confirmed",
            errorClass = "wrong_word",
            location = WordRef(1, 2, 2),
            expected = "لِلَّهِ",
            observed = "لِلْحَمْدِ",
            confidence = 0.88,
            occurrence = 1,
            due = false,
            json = "{}"
        )

        val summaries = extractMistakeSummaries(ayah, listOf(event))
        assertEquals(1, summaries.size)
        assertEquals("m-42", summaries[0].id)
        assertEquals("لِلَّهِ", summaries[0].expected)
        assertEquals("لِلْحَمْدِ", summaries[0].observed)
        assertEquals("﴿١٢﴾", formatAyahOrnament(12, arabicDigits = true))
        assertEquals("﴿12﴾", formatAyahOrnament(12, arabicDigits = false))
    }

    @Test
    fun buildSessionPolicy_supportsCustomTajweedRuleFiltering() {
        val custom = buildSessionPolicy(
            level = CheckingLevel.NORMAL,
            enabledRules = setOf(TajweedRule.GHUNNA, TajweedRule.QALQALAH)
        )
        assertTrue(custom.pronunciation is SessionPolicy.Pronunciation.Only)
        val classes = (custom.pronunciation as SessionPolicy.Pronunciation.Only).classes
        assertEquals(listOf("ghunna", "qalqalah"), classes)

        val none = buildSessionPolicy(CheckingLevel.NORMAL, emptySet())
        assertNull(none.pronunciation)
    }

    @Test
    fun bookmarks_roundTripAndToggleCleanly() {
        val initial = listOf(BookmarkEntry(2, 255), BookmarkEntry(1, 1))
        val encoded = encodeBookmarks(initial)
        assertEquals(listOf(BookmarkEntry(2, 255), BookmarkEntry(1, 1)), decodeBookmarks(encoded))

        val added = toggleBookmarkEntry(initial, BookmarkEntry(36, 1))
        assertEquals(BookmarkEntry(36, 1), added.first())

        val removed = toggleBookmarkEntry(added, BookmarkEntry(2, 255))
        assertFalse(BookmarkEntry(2, 255) in removed)
        assertEquals(2, removed.size)
    }
}
