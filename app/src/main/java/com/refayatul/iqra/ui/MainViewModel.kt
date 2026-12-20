package com.refayatul.iqra.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.refayatul.iqra.*
import com.refayatul.iqra.BuildConfig
import dev.tilawa.*

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class RecordingScope { NONE, HOME_FREE, SURAH_FOLLOW, SURAH_HIFZ }

enum class TafsirSource(val id: String, val displayName: String, val path: String, val language: String) {
    // Bengali
    FATHUL_MAJID("381", "Tafsir Fathul Majid", "bn-tafisr-fathul-majid", "Bengali"),
    IBN_KATHIR_BN("164", "Tafseer ibn Kathir", "bn-tafseer-ibn-e-kaseer", "Bengali"),
    AHSANUL_BAYAAN("165", "Tafsir Ahsanul Bayaan", "bn-tafsir-ahsanul-bayaan", "Bengali"),
    ABU_BAKR_ZAKARIA("166", "Tafsir Abu Bakr Zakaria", "bn-tafsir-abu-bakr-zakaria", "Bengali"),
    
    // English
    IBN_KATHIR_EN("169", "Tafsir Ibn Kathir (abridged)", "en-tafisr-ibn-kathir", "English"),
    TAZKIRUL_QURAN_EN("817", "Tazkirul Quran", "en-tazkirul-quran", "English"),
    MAARIF_UL_QURAN_EN("168", "Maarif-ul-Quran", "en-tafsir-maarif-ul-quran", "English"),
    AL_JALALAYN_EN("74", "Al-Jalalayn", "en-al-jalalayn", "English"),
    IBN_ABBAS_EN("73", "Tanwîr al-Miqbâs", "en-tafsir-ibn-abbas", "English"),
    ASBAB_AL_NUZUL_EN("86", "Asbab Al-Nuzul", "en-asbab-al-nuzul-by-al-wahidi", "English"),
    TUSTARI_EN("93", "Tafsir al-Tustari", "en-tafsir-al-tustari", "English"),
    KASHANI_EN("107", "Kashani Tafsir", "en-kashani-tafsir", "English"),
    AL_QUSHAIRI_EN("108", "Al Qushairi Tafsir", "en-al-qushairi-tafsir", "English"),
    KASHF_AL_ASRAR_EN("109", "Kashf Al-Asrar Tafsir", "en-kashf-al-asrar-tafsir", "English"),

    // Arabic
    SADDI_AR("91", "Tafseer Al Saddi", "ar-tafseer-al-saddi", "Arabic"),
    IBN_KATHIR_AR("14", "Tafsir Ibn Kathir", "ar-tafsir-ibn-kathir", "Arabic"),
    BAGHAWY_AR("94", "Tafseer Al-Baghawi", "ar-tafsir-al-baghawi", "Arabic"),
    TANWEER_AR("92", "Tafseer Tanwir al-Miqbas", "ar-tafseer-tanwir-al-miqbas", "Arabic"),
    WASEET_AR("93", "Tafsir Al Wasit", "ar-tafsir-al-wasit", "Arabic"),
    TABARI_AR("15", "Tafsir al-Tabari", "ar-tafsir-al-tabari", "Arabic"),
    MUYASSAR_AR("16", "Tafsir Muyassar", "ar-tafsir-muyassar", "Arabic"),
    QURTUBI_AR("90", "Tafseer Al Qurtubi", "ar-tafseer-al-qurtubi", "Arabic")
}

data class IqraUiState(
    val isRecording: Boolean = false,
    val recordingScope: RecordingScope = RecordingScope.NONE,
    val isProcessing: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val downloadProgress: Float = 0f,
    val isModelLoaded: Boolean = false,
    val matchedSurahId: Int? = null,
    val matchedSurahName: String? = null,
    val matchedSurahNameEn: String? = null,
    val matchedAyahNumber: Int? = null,
    val arabicText: String? = null,
    val translationEn: String? = null,
    val translationBn: String? = null,
    val transcript: String? = null,
    val errorMessage: String? = null,
    val isNoMatch: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val hasSelectedLanguage: Boolean = false,
    val showEnglishTranslation: Boolean = true,
    val isDarkMode: Boolean = false, // Default to Light Mode
    val isBanglaEnabled: Boolean = true,
    val checkingLevel: CheckingLevel = CheckingLevel.NORMAL,
    val enabledTajweedRules: Set<TajweedRule> = CheckingLevel.NORMAL.defaultRules(),
    val vibrateOnMistake: Boolean = true,
    val soundOnMistake: Boolean = false,
    val autoHintOnStall: Boolean = true,
    val lastReadBookmark: BookmarkEntry? = null,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val arabicFontSizeSp: Float = 32f,
    val searchQuery: String = "",
    val searchResults: List<Ayah> = emptyList(),
    val surahIndex: List<SurahInfo> = emptyList(),
    val currentScreen: AppScreen = AppScreen.Home,
    val fullSurahAyahs: List<Ayah> = emptyList(),
    val verseCorrection: List<WordCorrection> = emptyList(),
    val activeMistakes: List<AyahMistakeSummary> = emptyList(),
    val activeWordRef: WordRef? = null,
    val maxReachedWordRef: WordRef? = null,
    val isHifzMode: Boolean = false,
    val surahWordCorrections: Map<Int, List<WordCorrection>> = emptyMap(),
    val surahMistakeSummaries: Map<Int, List<AyahMistakeSummary>> = emptyMap(),
    val surahFollowAlongAyah: Int? = null,
    val hasPrevAyah: Boolean = false,
    val hasNextAyah: Boolean = false,
    val isPlaying: Boolean = false,
    val isOnline: Boolean = true,
    val currentTafsir: String? = null,
    val isTafsirLoading: Boolean = false,
    val selectedTafsirSource: TafsirSource = TafsirSource.ABU_BAKR_ZAKARIA
)

data class SurahInfo(
    val id: Int,
    val name: String,
    val nameEn: String
)

sealed class AppScreen {
    object Home : AppScreen()
    object Search : AppScreen()
    data class SurahDetail(val surahId: Int, val ayahId: Int) : AppScreen()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "MainViewModel"
    private val prefs = PreferenceStore(application)
    private val _uiState = MutableStateFlow(createInitialUiState())
    val uiState = _uiState.asStateFlow()

    private fun createInitialUiState(): IqraUiState {
        val lang = prefs.getLanguage()
        val level = prefs.getCheckingLevel()
        return IqraUiState(
            appLanguage = lang,
            hasSelectedLanguage = prefs.hasSelectedLanguage(),
            showEnglishTranslation = prefs.getShowEnglish(lang.defaultShowEnglish),
            isBanglaEnabled = prefs.getShowBangla(lang.defaultShowBangla),
            isDarkMode = prefs.isDarkMode(),
            checkingLevel = level,
            enabledTajweedRules = prefs.getEnabledTajweedRules(level),
            vibrateOnMistake = prefs.isVibrateOnMistake(),
            soundOnMistake = prefs.isSoundOnMistake(),
            autoHintOnStall = prefs.isAutoHintOnStall(),
            lastReadBookmark = prefs.getLastRead(),
            bookmarks = prefs.getBookmarks(),
            arabicFontSizeSp = prefs.getArabicFontSizeSp(),
            selectedTafsirSource = prefs.getSelectedTafsir(lang.defaultTafsir)
        )
    }

    private val assetManager = QuranAssetManager(application)
    private var tilawaEngine: Tilawa? = null
    private var tilawaSession: TilawaSession? = null
    private var tilawaMicrophone: Microphone? = null
    private val currentMistakes = mutableMapOf<String, TilawaEvent.Checker>()
    private val dismissedMistakeIds = mutableSetOf<String>()
    private var lastSurah = -1
    private var lastAyah = -1
    private var lastWord = -1
    private var maxReachedWord: WordRef? = null
    
    private var vocab: Map<Int, String>? = null
    private var quran: List<Ayah>? = null
    
    private var recordingJob: Job? = null
    private var stallHintJob: Job? = null
    private var searchJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    
    private val audioBuffer = mutableListOf<FloatArray>()

    private var exoPlayer: ExoPlayer? = null

    init {
        checkNetworkStatus()
        pingCloudflareAnalytics("app_open")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isProcessing = true) }
                vocab = assetManager.loadVocab()
                quran = assetManager.loadQuran()
                val surahs = quran?.groupBy { it.surah }?.map { (id, ayahs) ->
                    val first = ayahs.first()
                    SurahInfo(id, first.surah_name, first.surah_name_en)
                } ?: emptyList()
                
                tilawaEngine = Tilawa.create(
                    getApplication(),
                    TilawaOptions(
                        onProgress = { progressState ->
                            val progress = if (progressState.total > 0) progressState.loaded.toFloat() / progressState.total.toFloat() else 0f
                            _uiState.update { it.copy(isDownloadingModel = true, downloadProgress = progress) }
                        }
                    )
                )
                _uiState.update { it.copy(isDownloadingModel = false) }
                _uiState.update { 
                    it.copy(
                        isProcessing = false, 
                        isModelLoaded = true,
                        surahIndex = surahs
                    ) 
                }
            } catch (e: Exception) {
                Log.e(TAG, "Initialization failed", e)
                _uiState.update { 
                    it.copy(
                        isProcessing = false, 
                        isModelLoaded = false,
                        errorMessage = "Model Load Failed: ${e.localizedMessage}"
                    ) 
                }
            }
        }
    }

    
    fun retryInitialization() {
        if (_uiState.value.isProcessing) return
        _uiState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { it.copy(isProcessing = true) }
                if (vocab == null) vocab = assetManager.loadVocab()
                if (quran == null) quran = assetManager.loadQuran()
                val surahs = quran?.groupBy { it.surah }?.map { (id, ayahs) ->
                    val first = ayahs.first()
                    SurahInfo(id, first.surah_name, first.surah_name_en)
                } ?: emptyList()
                
                if (tilawaEngine == null) {
                    tilawaEngine = Tilawa.create(
                    getApplication(),
                    TilawaOptions(
                        onProgress = { progressState ->
                            val progress = if (progressState.total > 0) progressState.loaded.toFloat() / progressState.total.toFloat() else 0f
                            _uiState.update { it.copy(isDownloadingModel = true, downloadProgress = progress) }
                        }
                    )
                )
                _uiState.update { it.copy(isDownloadingModel = false) }
                }
                _uiState.update { 
                    it.copy(
                        isProcessing = false, 
                        isModelLoaded = true,
                        surahIndex = surahs
                    ) 
                }
            } catch (e: Exception) {
                Log.e(TAG, "Initialization failed on retry", e)
                _uiState.update { 
                    it.copy(
                        isProcessing = false, 
                        isModelLoaded = false,
                        errorMessage = "Model Load Failed: ${e.localizedMessage}"
                    ) 
                }
            }
        }
    }

    
    private fun pingCloudflareAnalytics(event: String = "app_open") {
        if (!_uiState.value.isOnline) return
        viewModelScope.launch(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                // Injected from local.properties so personal analytics endpoints never leak to GitHub.
                val endpoint = BuildConfig.CLOUDFLARE_ANALYTICS_URL
                if (endpoint.isBlank() || endpoint == "DEBUG_MODE_NO_TELEMETRY") return@launch

                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    if (BuildConfig.CLOUDFLARE_ANALYTICS_KEY.isNotBlank()) {
                        setRequestProperty("X-App-Key", BuildConfig.CLOUDFLARE_ANALYTICS_KEY)
                    }
                    doOutput = true
                }

                val payload = JSONObject()
                    .put("event", event)
                    .put("version", BuildConfig.VERSION_NAME)
                    .toString()
                connection.outputStream.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }

                val status = connection.responseCode
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Analytics [$event] HTTP $status")
                }
            } catch (_: Exception) {
                // Silently fail offline or on timeout so telemetry never disrupts the user
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun checkNetworkStatus() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val capabilities = cm.getNetworkCapabilities(network)
        val isOnline = capabilities != null && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
        _uiState.update { it.copy(isOnline = isOnline) }
    }

    fun fetchTafsir(surah: Int, ayah: Int) {
        checkNetworkStatus()
        pingCloudflareAnalytics("tafsir_open")
        if (!_uiState.value.isOnline) {
            _uiState.update { it.copy(errorMessage = "Tafsir requires internet connection") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isTafsirLoading = true, currentTafsir = null) }
            try {
                val source = _uiState.value.selectedTafsirSource
                val url = "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir/${source.path}/$surah/$ayah.json"
                
                val result = withContext(Dispatchers.IO) {
                    val jsonString = URL(url).readText()
                    val jsonObject = Json.decodeFromString<JsonObject>(jsonString)
                    jsonObject["text"]?.jsonPrimitive?.content ?: "Tafsir content not found."
                }
                
                _uiState.update { it.copy(isTafsirLoading = false, currentTafsir = result) }
            } catch (e: Exception) {
                Log.e(TAG, "Tafsir fetch failed", e)
                _uiState.update { it.copy(isTafsirLoading = false, errorMessage = "Failed to load Tafsir") }
            }
        }
    }

    fun selectTafsirSource(source: TafsirSource) {
        prefs.setSelectedTafsir(source)
        _uiState.update { it.copy(selectedTafsirSource = source) }
        val state = _uiState.value
        if (state.matchedSurahId != null && state.matchedAyahNumber != null && state.currentTafsir != null) {
            fetchTafsir(state.matchedSurahId, state.matchedAyahNumber)
        }
    }

    @OptIn(UnstableApi::class)
    fun playRecitation(surah: Int, ayah: Int) {
        checkNetworkStatus()
        pingCloudflareAnalytics("play_recitation")
        if (!_uiState.value.isOnline) {
            _uiState.update { it.copy(errorMessage = "Playback requires internet connection") }
            return
        }
        stopRecitation()
        try {
            val surahStr = surah.toString().padStart(3, '0')
            val ayahStr = ayah.toString().padStart(3, '0')
            val url = "https://everyayah.com/data/Mishary_Rashid_Alafasy_64kbps/$surahStr$ayahStr.mp3"
            
            viewModelScope.launch(Dispatchers.Main) {
                exoPlayer = ExoPlayer.Builder(getApplication()).build().apply {
                    val mediaItem = MediaItem.fromUri(url)
                    setMediaItem(mediaItem)
                    prepare()
                    play()
                    addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _uiState.update { it.copy(isPlaying = isPlaying) }
                        }
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) {
                                stopRecitation()
                            }
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "ExoPlayer error", e)
            _uiState.update { it.copy(errorMessage = "Audio playback failed") }
        }
    }

    fun stopRecitation() {
        viewModelScope.launch(Dispatchers.Main) {
            exoPlayer?.stop()
            exoPlayer?.release()
            exoPlayer = null
            _uiState.update { it.copy(isPlaying = false) }
        }
    }

    fun selectLanguage(language: AppLanguage, applyDefaults: Boolean = true) {
        prefs.saveLanguage(language, applyDefaults = applyDefaults)
        _uiState.update { state ->
            state.copy(
                appLanguage = language,
                hasSelectedLanguage = true,
                showEnglishTranslation = if (applyDefaults) language.defaultShowEnglish else state.showEnglishTranslation,
                isBanglaEnabled = if (applyDefaults) language.defaultShowBangla else state.isBanglaEnabled,
                selectedTafsirSource = if (applyDefaults) language.defaultTafsir else state.selectedTafsirSource,
                currentTafsir = if (applyDefaults) null else state.currentTafsir
            )
        }
    }

    fun setShowEnglishTranslation(enabled: Boolean) {
        prefs.setShowEnglish(enabled)
        _uiState.update { it.copy(showEnglishTranslation = enabled) }
    }

    fun setBanglaEnabled(enabled: Boolean) {
        prefs.setShowBangla(enabled)
        _uiState.update { it.copy(isBanglaEnabled = enabled) }
    }

    fun setCheckingLevel(level: CheckingLevel) {
        val rules = level.defaultRules()
        prefs.setCheckingLevel(level)
        prefs.setEnabledTajweedRules(rules)
        _uiState.update { it.copy(checkingLevel = level, enabledTajweedRules = rules) }
    }

    fun toggleTajweedRule(rule: TajweedRule) {
        val current = _uiState.value.enabledTajweedRules
        val updated = if (rule in current) current - rule else current + rule
        prefs.setEnabledTajweedRules(updated)
        _uiState.update { it.copy(enabledTajweedRules = updated) }
    }

    fun setVibrateOnMistake(enabled: Boolean) {
        prefs.setVibrateOnMistake(enabled)
        _uiState.update { it.copy(vibrateOnMistake = enabled) }
    }

    fun setSoundOnMistake(enabled: Boolean) {
        prefs.setSoundOnMistake(enabled)
        _uiState.update { it.copy(soundOnMistake = enabled) }
    }

    fun setAutoHintOnStall(enabled: Boolean) {
        prefs.setAutoHintOnStall(enabled)
        _uiState.update { it.copy(autoHintOnStall = enabled) }
    }

    fun toggleBookmark(surah: Int, ayah: Int) {
        val updated = toggleBookmarkEntry(_uiState.value.bookmarks, BookmarkEntry(surah, ayah))
        prefs.setBookmarks(updated)
        _uiState.update { it.copy(bookmarks = updated) }
    }

    private fun recordLastRead(surah: Int, ayah: Int) {
        if (surah <= 0 || ayah <= 0) return
        val entry = BookmarkEntry(surah, ayah)
        prefs.setLastRead(entry)
        _uiState.update { it.copy(lastReadBookmark = entry) }
    }

    fun setArabicFontSize(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(24f, 42f)
        prefs.setArabicFontSizeSp(clamped)
        _uiState.update { it.copy(arabicFontSizeSp = clamped) }
    }

    fun toggleDarkMode() {
        val next = !_uiState.value.isDarkMode
        prefs.setDarkMode(next)
        _uiState.update { it.copy(isDarkMode = next) }
    }

    fun toggleBangla() {
        setBanglaEnabled(!_uiState.value.isBanglaEnabled)
    }

    fun dismissMistake(mistakeId: String) {
        if (mistakeId.isBlank()) return
        dismissedMistakeIds.add(mistakeId)
        val removed = currentMistakes.remove(mistakeId) ?: return
        val scope = _uiState.value.recordingScope
        viewModelScope.launch {
            if (_uiState.value.currentScreen is AppScreen.SurahDetail) {
                refreshSurahCorrections(
                    if (lastSurah != -1) lastSurah else removed.location.surah,
                    if (lastAyah != -1) lastAyah else removed.location.ayah
                )
            } else if (_uiState.value.matchedSurahId != null && _uiState.value.matchedAyahNumber != null) {
                val curSurah = _uiState.value.matchedSurahId!!
                val curAyah = _uiState.value.matchedAyahNumber!!
                val match = quran?.find { it.surah == curSurah && it.ayah == curAyah } ?: return@launch
                presentAyah(match, _uiState.value.activeWordRef, _uiState.value.transcript)
            } else if (scope != RecordingScope.NONE && lastSurah != -1 && lastAyah != -1) {
                refreshActiveDisplay(scope)
            }
        }
    }

    fun revealNextHifzWord(surahId: Int, startAyah: Int) {
        if (!_uiState.value.isHifzMode) return
        val ayahs = _uiState.value.fullSurahAyahs
        val nextWord = nextWordToReveal(ayahs, maxReachedWord, surahId, startAyah) ?: return
        maxReachedWord = maxWordRef(maxReachedWord, nextWord)
        lastSurah = nextWord.surah
        lastAyah = nextWord.ayah
        lastWord = nextWord.word
        viewModelScope.launch {
            refreshSurahCorrections(nextWord.surah, nextWord.ayah)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300) // 300ms debounce
            performSearch(query)
        }
    }

    private fun performSearch(query: String) {
        if (query.length < 3) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val isBangla = _uiState.value.isBanglaEnabled
            val results = quran?.filter { ayah ->
                ayah.text_clean.contains(query) ||
                ayah.text_uthmani.contains(query) ||
                ayah.surah_name.contains(query) ||
                ayah.surah_name_en.contains(query, ignoreCase = true) ||
                ayah.translationEn.contains(query, ignoreCase = true) ||
                (isBangla && ayah.translationBn.contains(query, ignoreCase = true))
            } ?: emptyList()
            _uiState.update { it.copy(searchResults = results.take(50)) }
        }
    }

    fun navigateToSearch() {
        if (_uiState.value.isRecording) stopRecording()
        _uiState.update { it.copy(currentScreen = AppScreen.Search, searchQuery = "", searchResults = emptyList()) }
    }

    fun navigateToSurah(surahId: Int, ayahId: Int) {
        if (_uiState.value.isRecording && _uiState.value.recordingScope == RecordingScope.HOME_FREE) {
            stopRecording()
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ayahs = assetManager.getFullSurah(surahId)
            val isHifz = _uiState.value.isHifzMode
            recordLastRead(surahId, ayahId)
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.SurahDetail(surahId, ayahId),
                    fullSurahAyahs = ayahs,
                    surahFollowAlongAyah = ayahId,
                    surahWordCorrections = if (isHifz) {
                        ayahs.associate { a ->
                            a.ayah to buildWordCorrections(a, currentMistakes.values, null, maxReachedWord, hideUnrecited = true)
                        }
                    } else emptyMap(),
                    surahMistakeSummaries = emptyMap()
                )
            }
        }
    }

    fun navigateBack() {
        if (_uiState.value.recordingScope != RecordingScope.NONE &&
            _uiState.value.recordingScope != RecordingScope.HOME_FREE
        ) {
            stopRecording()
        }
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.Home,
                isHifzMode = false,
                surahWordCorrections = emptyMap(),
                surahMistakeSummaries = emptyMap(),
                surahFollowAlongAyah = null
            )
        }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun stepMatchedAyah(delta: Int) {
        val state = _uiState.value
        val curSurah = state.matchedSurahId ?: return
        val curAyah = state.matchedAyahNumber ?: return
        val all = quran ?: return
        val target = adjacentAyah(all, curSurah, curAyah, delta) ?: return
        if (state.isRecording) stopRecording()
        stopRecitation()
        currentMistakes.clear()
        lastSurah = target.surah
        lastAyah = target.ayah
        lastWord = -1
        maxReachedWord = null
        presentAyah(target, activeWord = null, transcript = null)
    }

    fun toggleHifzMode() {
        if (_uiState.value.recordingScope != RecordingScope.NONE) {
            stopRecording()
        }
        currentMistakes.clear()
        maxReachedWord = null
        lastSurah = -1
        lastAyah = -1
        lastWord = -1
        val nextHifz = !_uiState.value.isHifzMode
        val ayahs = _uiState.value.fullSurahAyahs
        _uiState.update { state ->
            state.copy(
                isHifzMode = nextHifz,
                activeWordRef = null,
                maxReachedWordRef = null,
                surahWordCorrections = if (nextHifz) {
                    ayahs.associate { a ->
                        a.ayah to buildWordCorrections(a, emptyList(), null, null, hideUnrecited = true)
                    }
                } else emptyMap(),
                surahMistakeSummaries = emptyMap()
            )
        }
    }

    fun toggleSurahRecording(surahId: Int, startAyah: Int) {
        if (_uiState.value.isRecording) {
            stopRecording()
            return
        }
        val ayahs = _uiState.value.fullSurahAyahs
        val isHifz = _uiState.value.isHifzMode
        if (isHifz) {
            val endAyah = ayahs.lastOrNull()?.ayah ?: startAyah
            val safeStart = startAyah.coerceIn(ayahs.firstOrNull()?.ayah ?: 1, endAyah)
            startRecordingSession(
                passage = Passage(surahId, safeStart, endAyah),
                scope = RecordingScope.SURAH_HIFZ,
                anchorAyah = safeStart
            )
        } else {
            startRecordingSession(
                passage = null,
                scope = RecordingScope.SURAH_FOLLOW,
                anchorAyah = startAyah
            )
        }
    }

    fun resetState() {
        stopRecitation()
        currentMistakes.clear()
        lastSurah = -1
        lastAyah = -1
        lastWord = -1
        maxReachedWord = null
        _uiState.update {
            it.copy(
                matchedSurahId = null,
                matchedSurahName = null,
                matchedSurahNameEn = null,
                matchedAyahNumber = null,
                arabicText = null,
                translationEn = null,
                translationBn = null,
                transcript = null,
                errorMessage = null,
                isNoMatch = false,
                isProcessing = false,
                isRecording = false,
                recordingScope = RecordingScope.NONE,
                verseCorrection = emptyList(),
                activeMistakes = emptyList(),
                activeWordRef = null,
                maxReachedWordRef = null,
                hasPrevAyah = false,
                hasNextAyah = false,
                currentTafsir = null
            )
        }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            stopRecording()
        } else {
            startRecordingSession(passage = null, scope = RecordingScope.HOME_FREE)
        }
    }

    private fun startRecordingSession(
        passage: Passage?,
        scope: RecordingScope,
        anchorAyah: Int? = null
    ) {
        if (!_uiState.value.isModelLoaded || _uiState.value.isProcessing) return
        stopRecitation()

        val engine = tilawaEngine ?: return

        viewModelScope.launch {
            recordingJob?.cancel()
            recordingJob?.join()
            delay(150)

            currentMistakes.clear()
            dismissedMistakeIds.clear()
            lastSurah = passage?.surah ?: -1
            lastAyah = anchorAyah ?: -1
            lastWord = -1
            maxReachedWord = null

            val ayahs = _uiState.value.fullSurahAyahs
            _uiState.update {
                it.copy(
                    isRecording = true,
                    recordingScope = scope,
                    errorMessage = null,
                    isNoMatch = false,
                    matchedSurahName = if (scope == RecordingScope.HOME_FREE) null else it.matchedSurahName,
                    verseCorrection = if (scope == RecordingScope.HOME_FREE) emptyList() else it.verseCorrection,
                    activeMistakes = if (scope == RecordingScope.HOME_FREE) emptyList() else it.activeMistakes,
                    activeWordRef = null,
                    maxReachedWordRef = null,
                    currentTafsir = null,
                    surahFollowAlongAyah = if (scope != RecordingScope.HOME_FREE) anchorAyah else it.surahFollowAlongAyah,
                    surahWordCorrections = if (scope == RecordingScope.SURAH_HIFZ) {
                        ayahs.associate { a ->
                            a.ayah to buildWordCorrections(a, emptyList(), null, null, hideUnrecited = true)
                        }
                    } else emptyMap(),
                    surahMistakeSummaries = emptyMap()
                )
            }

            try {
                tilawaSession?.dispose()
                val stateSnap = _uiState.value
                val policy = buildSessionPolicy(stateSnap.checkingLevel, stateSnap.enabledTajweedRules)
                val session = if (passage != null) {
                    engine.startMemorization(passage, policy)
                } else {
                    engine.startFreeRecitation(policy)
                }
                tilawaSession = session

                // Start collecting synchronously before listen() pushes the first audio frame.
                recordingJob = viewModelScope.launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                    session.events.collect { event ->
                        when (event) {
                            is TilawaEvent.Position -> handlePositionEvent(event, scope)
                            is TilawaEvent.Checker -> handleCheckerEvent(event, scope)
                            else -> {}
                        }
                    }
                }

                tilawaMicrophone = session.listen()
                resetStallHintTimer(scope, passage?.surah ?: -1, anchorAyah ?: 1)
            } catch (e: Exception) {
                tilawaMicrophone = null
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        recordingScope = RecordingScope.NONE,
                        errorMessage = "Recording failed: ${e.message}"
                    )
                }
            }
        }
    }

    private suspend fun handlePositionEvent(event: TilawaEvent.Position, scope: RecordingScope) {
        val candidateWord = event.observed.firstOrNull()?.word
        if (event.state == "locked" && candidateWord != null) {
            lastSurah = candidateWord.surah
            lastAyah = candidateWord.ayah
            lastWord = candidateWord.word
            maxReachedWord = maxWordRef(maxReachedWord, candidateWord)
            resetStallHintTimer(scope, candidateWord.surah, candidateWord.ayah)
            refreshActiveDisplay(scope)
        } else if ((event.state == "acquiring" || event.state == "ambiguous") && candidateWord != null) {
            if (candidateWord.surah == lastSurah && candidateWord.ayah == lastAyah) {
                lastWord = candidateWord.word
                maxReachedWord = maxWordRef(maxReachedWord, candidateWord)
                resetStallHintTimer(scope, candidateWord.surah, candidateWord.ayah)
                refreshActiveDisplay(scope)
            }
        }
    }

    private suspend fun handleCheckerEvent(event: TilawaEvent.Checker, scope: RecordingScope) {
        if (event.id in dismissedMistakeIds) return
        val wasActive = currentMistakes.containsKey(event.id)
        applyCheckerEvent(currentMistakes, event)
        if (!wasActive && currentMistakes.containsKey(event.id)) {
            triggerMistakeFeedback()
        }
        resetStallHintTimer(scope, event.location.surah, event.location.ayah)
        if (lastSurah != -1 && lastAyah != -1) {
            refreshActiveDisplay(scope)
        } else if (scope != RecordingScope.HOME_FREE) {
            refreshSurahCorrections(event.location.surah, event.location.ayah)
        }
    }

    private fun resetStallHintTimer(scope: RecordingScope, surah: Int, ayah: Int) {
        stallHintJob?.cancel()
        if (scope != RecordingScope.SURAH_HIFZ || !_uiState.value.autoHintOnStall) return
        val targetSurah = if (surah > 0) surah else (_uiState.value.currentScreen as? AppScreen.SurahDetail)?.surahId ?: return
        val targetAyah = if (ayah > 0) ayah else _uiState.value.surahFollowAlongAyah ?: 1
        stallHintJob = viewModelScope.launch {
            delay(4000L)
            if (_uiState.value.isRecording && _uiState.value.recordingScope == RecordingScope.SURAH_HIFZ) {
                revealNextHifzWord(targetSurah, targetAyah)
            }
        }
    }

    private fun triggerMistakeFeedback() {
        val state = _uiState.value
        if (state.vibrateOnMistake) {
            try {
                val app = getApplication<Application>()
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    app.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(45L)
                    }
                }
            } catch (_: Exception) { }
        }
        if (state.soundOnMistake) {
            try {
                val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 40).also {
                    toneGenerator = it
                }
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
            } catch (_: Exception) { }
        }
    }

    private suspend fun refreshActiveDisplay(scope: RecordingScope) {
        if (scope == RecordingScope.HOME_FREE) {
            updateHomeMatch(lastSurah, lastAyah)
        } else {
            refreshSurahCorrections(lastSurah, lastAyah)
        }
    }

    private suspend fun refreshSurahCorrections(surahId: Int, ayahNumber: Int) {
        val screen = _uiState.value.currentScreen
        var ayahs = _uiState.value.fullSurahAyahs
        if (screen is AppScreen.SurahDetail && screen.surahId != surahId && _uiState.value.recordingScope == RecordingScope.SURAH_FOLLOW) {
            ayahs = assetManager.getFullSurah(surahId)
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.SurahDetail(surahId, ayahNumber),
                    fullSurahAyahs = ayahs
                )
            }
        }
        val activeRef = if (lastSurah != -1 && lastAyah != -1 && lastWord != -1) {
            WordRef(lastSurah, lastAyah, lastWord)
        } else null
        val isHifz = _uiState.value.isHifzMode
        val correctionsByAyah = ayahs.associate { a ->
            a.ayah to buildWordCorrections(
                ayah = a,
                mistakes = currentMistakes.values,
                activeWord = activeRef,
                maxReachedWord = maxReachedWord,
                hideUnrecited = isHifz
            )
        }
        val summariesByAyah = ayahs
            .mapNotNull { a ->
                val list = extractMistakeSummaries(a, currentMistakes.values)
                if (list.isNotEmpty()) a.ayah to list else null
            }
            .toMap()

        _uiState.update {
            it.copy(
                activeWordRef = activeRef,
                maxReachedWordRef = maxReachedWord,
                surahFollowAlongAyah = if (ayahNumber > 0) ayahNumber else it.surahFollowAlongAyah,
                surahWordCorrections = correctionsByAyah,
                surahMistakeSummaries = summariesByAyah
            )
        }
    }

    private fun updateHomeMatch(surah: Int, ayah: Int) {
        val match = quran?.find { it.surah == surah && it.ayah == ayah } ?: return
        val activeRef = if (lastWord != -1) WordRef(surah, ayah, lastWord) else null
        presentAyah(match, activeRef, "(Live tracking...)")
    }

    private fun presentAyah(match: Ayah, activeWord: WordRef?, transcript: String?) {
        val all = quran.orEmpty()
        val corrections = buildWordCorrections(
            ayah = match,
            mistakes = currentMistakes.values,
            activeWord = activeWord
        )
        val summaries = extractMistakeSummaries(match, currentMistakes.values)
        val keepTafsir = _uiState.value.matchedSurahId == match.surah && _uiState.value.matchedAyahNumber == match.ayah

        recordLastRead(match.surah, match.ayah)
        _uiState.update { state ->
            state.copy(
                isProcessing = false,
                isNoMatch = false,
                matchedSurahId = match.surah,
                matchedSurahName = match.surah_name,
                matchedSurahNameEn = match.surah_name_en,
                matchedAyahNumber = match.ayah,
                arabicText = match.text_uthmani,
                translationEn = match.translationEn,
                translationBn = match.translationBn,
                transcript = transcript,
                verseCorrection = corrections,
                activeMistakes = summaries,
                activeWordRef = activeWord,
                hasPrevAyah = adjacentAyah(all, match.surah, match.ayah, -1) != null,
                hasNextAyah = adjacentAyah(all, match.surah, match.ayah, +1) != null,
                currentTafsir = if (keepTafsir) state.currentTafsir else null
            )
        }
    }

    private fun stopRecording() {
        val scope = _uiState.value.recordingScope
        stallHintJob?.cancel()
        stallHintJob = null
        _uiState.update { it.copy(isRecording = false, isProcessing = true) }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val mic = tilawaMicrophone
                tilawaMicrophone = null
                if (mic != null) {
                    mic.stop() // Drains queued audio and triggers session.end()
                } else {
                    tilawaSession?.end()
                }
                recordingJob?.join()
                tilawaSession?.dispose()
                tilawaSession = null
                if (scope == RecordingScope.HOME_FREE && lastSurah != -1 && lastAyah != -1) {
                    updateHomeMatch(lastSurah, lastAyah)
                } else if (scope != RecordingScope.HOME_FREE && lastSurah != -1 && lastAyah != -1) {
                    refreshSurahCorrections(lastSurah, lastAyah)
                }
                _uiState.update { it.copy(isProcessing = false, recordingScope = RecordingScope.NONE) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        recordingScope = RecordingScope.NONE,
                        errorMessage = "Processing error: ${e.message}"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stallHintJob?.cancel()
        toneGenerator?.release()
        toneGenerator = null
        stopRecitation()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            tilawaSession?.dispose()
            tilawaEngine?.dispose()
        }
    }
}
