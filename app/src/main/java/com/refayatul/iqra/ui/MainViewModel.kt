package com.refayatul.iqra.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlin.math.sqrt

enum class WordState { CORRECT, MISSING, WRONG, ACTIVE }
data class WordCorrection(val word: String, val state: WordState)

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
    val isDarkMode: Boolean = false, // Default to Light Mode
    val isBanglaEnabled: Boolean = true,
    val searchQuery: String = "",
    val searchResults: List<Ayah> = emptyList(),
    val surahIndex: List<SurahInfo> = emptyList(),
    val currentScreen: AppScreen = AppScreen.Home,
    val fullSurahAyahs: List<Ayah> = emptyList(),
    val currentAmplitude: List<Float> = List(30) { 0f },
    val verseCorrection: List<WordCorrection> = emptyList(),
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
    private val _uiState = MutableStateFlow(IqraUiState())
    val uiState = _uiState.asStateFlow()

    private val assetManager = QuranAssetManager(application)
    private var tilawaEngine: Tilawa? = null
    private var tilawaSession: TilawaSession? = null
    private var tilawaMicrophone: Microphone? = null
    private val currentMistakes = mutableMapOf<String, TilawaEvent.Checker>()
    private var lastSurah = -1
    private var lastAyah = -1
    private var lastWord = -1
    
    private var vocab: Map<Int, String>? = null
    private var quran: List<Ayah>? = null
    
    private var recordingJob: Job? = null
    private var searchJob: Job? = null
    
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

    fun toggleDarkMode() {
        _uiState.update { it.copy(isDarkMode = !it.isDarkMode) }
    }

    fun toggleBangla() {
        _uiState.update { it.copy(isBanglaEnabled = !it.isBanglaEnabled) }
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
                ayah.translationEn.contains(query, ignoreCase = true) ||
                (isBangla && ayah.translationBn.contains(query, ignoreCase = true)) ||
                ayah.surah_name_en.contains(query, ignoreCase = true)
            } ?: emptyList()
            _uiState.update { it.copy(searchResults = results.take(50)) }
        }
    }

    fun navigateToSearch() {
        _uiState.update { it.copy(currentScreen = AppScreen.Search, searchQuery = "", searchResults = emptyList()) }
    }

    fun navigateToSurah(surahId: Int, ayahId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val ayahs = assetManager.getFullSurah(surahId)
            _uiState.update { 
                it.copy(
                    currentScreen = AppScreen.SurahDetail(surahId, ayahId),
                    fullSurahAyahs = ayahs
                )
            }
        }
    }

    fun navigateBack() {
        _uiState.update { it.copy(currentScreen = AppScreen.Home) }
    }

    fun resetState() {
        stopRecitation()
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
                currentAmplitude = List(30) { 0f },
                verseCorrection = emptyList(),
                currentTafsir = null
            )
        }
        audioBuffer.clear()
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        if (!_uiState.value.isModelLoaded || _uiState.value.isProcessing) return
        stopRecitation()
        
        val engine = tilawaEngine ?: return
        
        viewModelScope.launch {
            recordingJob?.cancel()
            recordingJob?.join()
            delay(200)
            
            _uiState.update { 
                it.copy(
                    isRecording = true, 
                    errorMessage = null,
                    isNoMatch = false,
                    matchedSurahName = null,
                    currentAmplitude = List(30) { 0f },
                    verseCorrection = emptyList(),
                    currentTafsir = null
                ) 
            }
            
            try {
                tilawaSession?.dispose()
                val session = engine.startFreeRecitation(SessionPolicy(pronunciation = SessionPolicy.Pronunciation.All))
                tilawaSession = session
                
                recordingJob = viewModelScope.launch(Dispatchers.IO) {
                    session.events.collect { event ->
                        when (event) {
                            is TilawaEvent.Position -> {
                                // Only jump to the ayah if the engine is locked onto a position. 
                                // Otherwise, let the user finish their phrase before jumping erratically.
                                if (event.state == "locked") {
                                    val word = event.observed.firstOrNull()?.word
                                    if (word != null) {
                                        lastSurah = word.surah
                                        lastAyah = word.ayah
                                        lastWord = word.word
                                        updateUIWithMatch(word.surah, word.ayah)
                                    }
                                } else if (event.state == "acquiring" || event.state == "ambiguous") {
                                    // Soft update the word if we are on the same Ayah, but don't jump Ayahs yet.
                                    val word = event.observed.firstOrNull()?.word
                                    if (word != null && word.surah == lastSurah && word.ayah == lastAyah) {
                                        lastWord = word.word
                                        updateUIWithMatch(lastSurah, lastAyah)
                                    }
                                }
                            }
                            is TilawaEvent.Checker -> {
                                val key = "${event.location.surah}:${event.location.ayah}:${event.location.word}"
                                if (event.state == "confirmed" || event.due) {
                                    currentMistakes[key] = event
                                } else if (event.state == "resolved" || event.state == "withdrawn" || (event.state == "uncertain" && currentMistakes[key] == null)) {
                                    currentMistakes.remove(key)
                                }
                                if (lastSurah != -1 && lastAyah != -1) {
                                    updateUIWithMatch(lastSurah, lastAyah)
                                }
                            }
                            else -> {}
                        }
                    }
                }
                
                tilawaMicrophone = session.listen()
            } catch (e: Exception) {
                _uiState.update { it.copy(isRecording = false, errorMessage = "Recording failed: ${e.message}") }
            }
        }
    }

    private fun updateUIWithMatch(surah: Int, ayah: Int) {
        val match = quran?.find { it.surah == surah && it.ayah == ayah } ?: return
        val words = match.text_uthmani.split("\\s+".toRegex()).filter { it.isNotBlank() }
        
        val corrections = words.mapIndexed { index, text ->
            val wordRef = index + 1
            val key = "${surah}:${ayah}:${wordRef}"
            val mistake = currentMistakes[key]
            
            val state = when {
                mistake != null && (mistake.errorClass == "wrong_word" || mistake.errorClass == "added_word" || mistake.errorClass == "short_vowel" || mistake.errorClass == "missing_shadda" || mistake.errorClass == "madd_natural") -> WordState.WRONG
                mistake != null && (mistake.errorClass == "omitted_word" || mistake.errorClass == "skipped_passage") -> WordState.MISSING
                surah == lastSurah && ayah == lastAyah && wordRef == lastWord -> WordState.ACTIVE
                else -> WordState.CORRECT
            }
            WordCorrection(text, state)
        }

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
                transcript = "(Live tracking...)",
                verseCorrection = corrections,
                currentTafsir = null
            )
        }
    }





    private fun stopRecording() {
        _uiState.update { it.copy(isRecording = false, isProcessing = true) }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                tilawaMicrophone?.stop()
                tilawaSession?.dispose()
                recordingJob?.cancel()
                recordingJob?.join()
                _uiState.update { it.copy(isProcessing = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = "Processing error: ${e.message}") }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopRecitation()
        kotlinx.coroutines.GlobalScope.launch {
            tilawaSession?.dispose()
            tilawaEngine?.dispose()
        }
    }
}
