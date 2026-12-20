package com.refayatul.iqra.ui

import com.refayatul.iqra.Ayah
import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef

enum class WordState { CORRECT, MISSING, WRONG, ACTIVE, HIDDEN }

data class WordCorrection(
    val word: String,
    val state: WordState,
    val errorClass: String? = null,
    val isDue: Boolean = false,
    val isRecited: Boolean = false
)

data class AyahMistakeSummary(
    val wordRef: WordRef,
    val wordText: String,
    val errorClass: String,
    val isDue: Boolean,
    val id: String = "",
    val expected: String? = null,
    val observed: String? = null
)

private val MISSING_ERROR_CLASSES = setOf("omitted_word", "skipped_passage")

/**
 * Updates the active mistake map keyed by [TilawaEvent.Checker.id], matching the Tilawa SDK contract:
 * show once `confirmed` or `due`, and remove if `resolved` or `uncertain`.
 */
fun applyCheckerEvent(
    mistakesById: MutableMap<String, TilawaEvent.Checker>,
    event: TilawaEvent.Checker
) {
    when {
        event.state == "confirmed" || event.due -> mistakesById[event.id] = event
        event.state != "suspected" -> mistakesById.remove(event.id)
    }
}

/**
 * Maps any Tilawa memorization or pronunciation/tajweed error class to a visual [WordState].
 */
fun classifyErrorState(errorClass: String): WordState =
    if (errorClass in MISSING_ERROR_CLASSES) WordState.MISSING else WordState.WRONG

fun WordRef.isAtOrBefore(other: WordRef): Boolean =
    surah < other.surah ||
        (surah == other.surah && ayah < other.ayah) ||
        (surah == other.surah && ayah == other.ayah && word <= other.word)

fun maxWordRef(a: WordRef?, b: WordRef): WordRef =
    if (a == null || a.isAtOrBefore(b)) b else a

/**
 * Builds word-level visual states for [ayah] given current [mistakes], [activeWord],
 * [maxReachedWord] (used to reveal recited words in Hifz mode), and [hideUnrecited].
 */
fun buildWordCorrections(
    ayah: Ayah,
    mistakes: Collection<TilawaEvent.Checker>,
    activeWord: WordRef?,
    maxReachedWord: WordRef? = null,
    hideUnrecited: Boolean = false
): List<WordCorrection> {
    val words = ayah.text_uthmani.split("\\s+".toRegex()).filter { it.isNotBlank() }
    val mistakesByWord = mistakes
        .filter { it.location.surah == ayah.surah && it.location.ayah == ayah.ayah }
        .associateBy { it.location.word }

    return words.mapIndexed { index, text ->
        val ref = WordRef(ayah.surah, ayah.ayah, index + 1)
        val mistake = mistakesByWord[ref.word]
        val state = when {
            mistake != null -> classifyErrorState(mistake.errorClass)
            activeWord == ref -> WordState.ACTIVE
            hideUnrecited && (maxReachedWord == null || !ref.isAtOrBefore(maxReachedWord)) -> WordState.HIDDEN
            else -> WordState.CORRECT
        }
        val isRecited = mistake == null && activeWord != null && ref != activeWord && ref.isAtOrBefore(activeWord)
        WordCorrection(
            word = text,
            state = state,
            errorClass = mistake?.errorClass,
            isDue = mistake?.due == true,
            isRecited = isRecited
        )
    }
}

fun extractMistakeSummaries(
    ayah: Ayah,
    mistakes: Collection<TilawaEvent.Checker>
): List<AyahMistakeSummary> {
    val words = ayah.text_uthmani.split("\\s+".toRegex()).filter { it.isNotBlank() }
    return mistakes
        .filter { it.location.surah == ayah.surah && it.location.ayah == ayah.ayah }
        .sortedBy { it.location.word }
        .map { checker ->
            val wordText = words.getOrNull(checker.location.word - 1) ?: ""
            AyahMistakeSummary(
                wordRef = checker.location,
                wordText = wordText,
                errorClass = checker.errorClass,
                isDue = checker.due,
                id = checker.id,
                expected = checker.expected,
                observed = checker.observed
            )
        }
}

fun adjacentAyah(allAyahs: List<Ayah>, surahId: Int, ayahNumber: Int, delta: Int): Ayah? {
    val index = allAyahs.indexOfFirst { it.surah == surahId && it.ayah == ayahNumber }
    if (index == -1) return null
    return allAyahs.getOrNull(index + delta)
}

fun nextWordToReveal(
    ayahs: List<Ayah>,
    currentMax: WordRef?,
    fallbackSurah: Int,
    fallbackAyah: Int
): WordRef? {
    if (ayahs.isEmpty()) return null
    val surahId = currentMax?.surah ?: fallbackSurah
    val targetAyah = currentMax?.ayah ?: fallbackAyah
    val ayahIndex = ayahs.indexOfFirst { it.surah == surahId && it.ayah == targetAyah }
    if (ayahIndex == -1) {
        val startAyah = ayahs.firstOrNull { it.ayah >= fallbackAyah } ?: ayahs.first()
        return WordRef(startAyah.surah, startAyah.ayah, 1)
    }
    if (currentMax == null) {
        return WordRef(ayahs[ayahIndex].surah, ayahs[ayahIndex].ayah, 1)
    }
    val wordCount = ayahs[ayahIndex].text_uthmani.split("\\s+".toRegex()).count { it.isNotBlank() }
    return if (currentMax.word < wordCount) {
        WordRef(surahId, currentMax.ayah, currentMax.word + 1)
    } else {
        ayahs.getOrNull(ayahIndex + 1)?.let { next ->
            WordRef(next.surah, next.ayah, 1)
        }
    }
}

private val ARABIC_INDIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

fun formatAyahOrnament(ayah: Int, arabicDigits: Boolean): String {
    val numStr = ayah.toString()
    val formatted = if (arabicDigits) {
        buildString(numStr.length) {
            numStr.forEach { ch ->
                append(if (ch in '0'..'9') ARABIC_INDIC_DIGITS[ch - '0'] else ch)
            }
        }
    } else {
        numStr
    }
    return "﴿$formatted﴾"
}
