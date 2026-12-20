package com.refayatul.iqra

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.refayatul.iqra.ui.*
import com.refayatul.iqra.ui.theme.*
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()

            IqraTheme(darkTheme = uiState.isDarkMode) {
                IqraApp(
                    viewModel = viewModel,
                    uiState = uiState
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IqraApp(
    viewModel: MainViewModel,
    uiState: IqraUiState
) {
    val context = LocalContext.current
    val view = LocalView.current
    val micPermissionError = stringResource(R.string.error_mic_permission)
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showDisplaySheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var inspectedMistake by remember { mutableStateOf<AyahMistakeSummary?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.showError(micPermissionError)
        }
    }

    val requestMicAndRun: (() -> Unit) -> Unit = { action ->
        if (uiState.isRecording ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val applyLanguageSelection: (AppLanguage) -> Unit = { chosen ->
        val changed = chosen != uiState.appLanguage
        viewModel.selectLanguage(chosen, applyDefaults = true)
        showLanguageSheet = false
        showDisplaySheet = false
        if (changed) {
            (context as? Activity)?.recreate()
        }
    }

    DisposableEffect(uiState.isRecording) {
        val previous = view.keepScreenOn
        view.keepScreenOn = uiState.isRecording || previous
        onDispose {
            view.keepScreenOn = previous
        }
    }

    BackHandler(enabled = uiState.hasSelectedLanguage && uiState.currentScreen !is AppScreen.Home) {
        viewModel.navigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!uiState.hasSelectedLanguage) {
            LanguageOnboardingScreen(
                onConfirm = applyLanguageSelection
            )
        } else {
            AnimatedContent(
                targetState = uiState.currentScreen,
                transitionSpec = {
                    if (targetState is AppScreen.Home) {
                        slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
                    } else {
                        slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
                    }
                },
                label = "ScreenNavigation"
            ) { screen ->
                when (screen) {
                    is AppScreen.Home -> HomeScreen(
                        viewModel = viewModel,
                        uiState = uiState,
                        onRequestMicAndRun = requestMicAndRun,
                        onOpenDisplaySheet = { showDisplaySheet = true },
                        onMistakeClick = { inspectedMistake = it }
                    )
                    is AppScreen.Search -> SearchScreen(viewModel, uiState)
                    is AppScreen.SurahDetail -> SurahDetailScreen(
                        surahId = screen.surahId,
                        initialAyahId = screen.ayahId,
                        ayahs = uiState.fullSurahAyahs,
                        appLanguage = uiState.appLanguage,
                        showEnglishTranslation = uiState.showEnglishTranslation,
                        isBanglaEnabled = uiState.isBanglaEnabled,
                        isDarkMode = uiState.isDarkMode,
                        arabicFontSizeSp = uiState.arabicFontSizeSp,
                        isModelLoaded = uiState.isModelLoaded,
                        isProcessing = uiState.isProcessing,
                        isHifzMode = uiState.isHifzMode,
                        bookmarks = uiState.bookmarks,
                        recordingScope = uiState.recordingScope,
                        followAlongAyah = uiState.surahFollowAlongAyah,
                        wordCorrections = uiState.surahWordCorrections,
                        mistakeSummaries = uiState.surahMistakeSummaries,
                        errorMessage = uiState.errorMessage,
                        onToggleHifzMode = { viewModel.toggleHifzMode() },
                        onToggleSurahRecording = { startAyah ->
                            requestMicAndRun { viewModel.toggleSurahRecording(screen.surahId, startAyah) }
                        },
                        onHintNextWord = { startAyah ->
                            viewModel.revealNextHifzWord(screen.surahId, startAyah)
                        },
                        onToggleBookmark = { ayahNum ->
                            viewModel.toggleBookmark(screen.surahId, ayahNum)
                        },
                        onOpenDisplaySheet = { showDisplaySheet = true },
                        onMistakeClick = { inspectedMistake = it },
                        onBack = { viewModel.navigateBack() }
                    )
                }
            }
        }
    }

    if (showDisplaySheet) {
        DisplaySettingsBottomSheet(
            uiState = uiState,
            onDismiss = { showDisplaySheet = false },
            onToggleEnglish = { viewModel.setShowEnglishTranslation(it) },
            onToggleBangla = { viewModel.setBanglaEnabled(it) },
            onCheckingLevelSelect = { viewModel.setCheckingLevel(it) },
            onToggleTajweedRule = { viewModel.toggleTajweedRule(it) },
            onToggleVibrate = { viewModel.setVibrateOnMistake(it) },
            onToggleSound = { viewModel.setSoundOnMistake(it) },
            onToggleAutoHint = { viewModel.setAutoHintOnStall(it) },
            onFontSizeChange = { viewModel.setArabicFontSize(it) },
            onToggleDarkMode = { viewModel.toggleDarkMode() },
            onOpenLanguagePicker = {
                showDisplaySheet = false
                showLanguageSheet = true
            }
        )
    }

    if (showLanguageSheet) {
        ModalBottomSheet(onDismissRequest = { showLanguageSheet = false }) {
            LanguagePickerSheetContent(
                initialSelection = uiState.appLanguage,
                onSelect = applyLanguageSelection
            )
        }
    }

    inspectedMistake?.let { mistake ->
        MistakeDetailBottomSheet(
            mistake = mistake,
            onDismissSheet = { inspectedMistake = null },
            onDismissMistake = {
                viewModel.dismissMistake(mistake.id)
                inspectedMistake = null
            }
        )
    }
}

@Composable
fun LanguageOnboardingScreen(
    onConfirm: (AppLanguage) -> Unit
) {
    val deviceCode = remember { java.util.Locale.getDefault().language }
    var selected by remember { mutableStateOf(AppLanguage.fromCode(deviceCode)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "اقرأ",
            style = TextStyle(
                fontFamily = QuranFont,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.title_choose_language),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.msg_choose_language_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(AppLanguage.entries) { lang ->
                val isSelected = lang == selected
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selected = lang }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lang.nativeName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(languageNoteRes(lang)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = { onConfirm(selected) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = stringResource(R.string.btn_continue),
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private fun languageNoteRes(language: AppLanguage): Int = when (language) {
    AppLanguage.ARABIC -> R.string.lang_note_arabic
    AppLanguage.ENGLISH -> R.string.lang_note_english
    AppLanguage.BANGLA -> R.string.lang_note_bangla
    else -> R.string.lang_note_fallback_en
}

@Composable
fun LanguagePickerSheetContent(
    initialSelection: AppLanguage,
    onSelect: (AppLanguage) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.title_choose_language),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.msg_arabic_always_shown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        AppLanguage.entries.forEach { lang ->
            val isSelected = lang == initialSelection
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                } else {
                    ComposeColor.Transparent
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(lang) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lang.nativeName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(languageNoteRes(lang)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DisplaySettingsBottomSheet(
    uiState: IqraUiState,
    onDismiss: () -> Unit,
    onToggleEnglish: (Boolean) -> Unit,
    onToggleBangla: (Boolean) -> Unit,
    onCheckingLevelSelect: (CheckingLevel) -> Unit,
    onToggleTajweedRule: (TajweedRule) -> Unit,
    onToggleVibrate: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleAutoHint: (Boolean) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenLanguagePicker: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.title_display_settings),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.msg_arabic_always_shown),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // App Language row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenLanguagePicker() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.label_app_language),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = uiState.appLanguage.nativeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Translations
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.label_translations),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.label_translation_english), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = uiState.showEnglishTranslation, onCheckedChange = onToggleEnglish)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.label_translation_bangla), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = uiState.isBanglaEnabled, onCheckedChange = onToggleBangla)
                }
            }

            // Arabic Font Size
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.label_arabic_font_size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${uiState.arabicFontSizeSp.toInt()}sp",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = uiState.arabicFontSizeSp,
                    onValueChange = onFontSizeChange,
                    valueRange = 24f..42f
                )
            }

            // Checking Level
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.label_checking_level),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CheckingLevel.entries.forEach { level ->
                        val selected = uiState.checkingLevel == level
                        val titleRes = when (level) {
                            CheckingLevel.EASY -> R.string.level_easy
                            CheckingLevel.NORMAL -> R.string.level_normal
                            CheckingLevel.STRICT -> R.string.level_strict
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = !uiState.isRecording) {
                                    onCheckingLevelSelect(level)
                                }
                        ) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }
                val descRes = when (uiState.checkingLevel) {
                    CheckingLevel.EASY -> R.string.level_easy_desc
                    CheckingLevel.NORMAL -> R.string.level_normal_desc
                    CheckingLevel.STRICT -> R.string.level_strict_desc
                }
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.label_customize_rules),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TajweedRule.entries.forEach { rule ->
                        FilterChip(
                            selected = rule in uiState.enabledTajweedRules,
                            onClick = { onToggleTajweedRule(rule) },
                            enabled = !uiState.isRecording,
                            label = {
                                Text(
                                    text = stringResource(tajweedRuleLabelRes(rule)),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            // Recitation & Hifz feedback toggles
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.label_recitation_feedback),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.toggle_vibrate_mistake), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = uiState.vibrateOnMistake, onCheckedChange = onToggleVibrate)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.toggle_sound_mistake), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = uiState.soundOnMistake, onCheckedChange = onToggleSound)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.toggle_auto_hint), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = uiState.autoHintOnStall, onCheckedChange = onToggleAutoHint)
                }
            }

            // Theme toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.menu_dark_mode), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = uiState.isDarkMode, onCheckedChange = { onToggleDarkMode() })
            }
        }
    }
}

private fun tajweedRuleLabelRes(rule: TajweedRule): Int = when (rule) {
    TajweedRule.LETTERS -> R.string.err_consonant
    TajweedRule.VOWELS -> R.string.err_short_vowel
    TajweedRule.SHADDA -> R.string.err_missing_shadda
    TajweedRule.MADD -> R.string.err_madd
    TajweedRule.TAFKHEEM -> R.string.err_tafkheem
    TajweedRule.GHUNNA -> R.string.err_ghunna
    TajweedRule.QALQALAH -> R.string.err_qalqalah
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MistakeDetailBottomSheet(
    mistake: AyahMistakeSummary,
    onDismissSheet: () -> Unit,
    onDismissMistake: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismissSheet) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(mistakeLabelRes(mistake.errorClass)),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(mistakeDetailRes(mistake.errorClass)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_expected),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = mistake.expected?.takeIf { it.isNotBlank() } ?: mistake.wordText,
                        style = TextStyle(
                            fontFamily = QuranFont,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textDirection = TextDirection.Rtl
                        )
                    )
                    if (!mistake.observed.isNullOrBlank() && mistake.observed != mistake.expected) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                        Text(
                            text = stringResource(R.string.label_observed),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = mistake.observed,
                            style = TextStyle(
                                fontFamily = QuranFont,
                                fontSize = 28.sp,
                                color = MaterialTheme.colorScheme.error,
                                textDirection = TextDirection.Rtl
                            )
                        )
                    }
                }
            }

            if (mistake.id.isNotBlank()) {
                TextButton(
                    onClick = onDismissMistake,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.btn_not_a_mistake))
                }
            }

            TextButton(onClick = onDismissSheet) {
                Text(stringResource(R.string.btn_close))
            }
        }
    }
}

private fun mistakeDetailRes(errorClass: String): Int = when {
    errorClass == "omitted_word" -> R.string.desc_err_omitted_word
    errorClass == "skipped_passage" -> R.string.desc_err_skipped_passage
    errorClass == "wrong_word" -> R.string.desc_err_wrong_word
    errorClass == "added_word" -> R.string.desc_err_added_word
    errorClass == "short_vowel" -> R.string.desc_err_short_vowel
    errorClass == "missing_shadda" -> R.string.desc_err_missing_shadda
    errorClass.startsWith("madd") -> R.string.desc_err_madd
    errorClass == "tafkheem" -> R.string.desc_err_tafkheem
    errorClass == "ghunna" -> R.string.desc_err_ghunna
    errorClass == "qalqalah" -> R.string.desc_err_qalqalah
    errorClass.startsWith("consonant") -> R.string.desc_err_consonant
    else -> R.string.desc_err_tajweed_general
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    uiState: IqraUiState,
    onRequestMicAndRun: (() -> Unit) -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onMistakeClick: (AyahMistakeSummary) -> Unit
) {
    Scaffold(
        containerColor = ComposeColor.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 2.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateToSearch() }) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenDisplaySheet) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = stringResource(R.string.title_display_settings)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ComposeColor.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.primary
                ),
                windowInsets = WindowInsets.statusBars
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                                ErrorMessage(uiState.errorMessage)
                if (uiState.errorMessage?.contains("Model Load Failed") == true) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { viewModel.retryInitialization() }) {
                        Text(stringResource(R.string.btn_retry_download))
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = uiState.isProcessing,
                        label = "ProcessingAnimation"
                    ) { isProcessing ->
                        if (isProcessing) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                if (uiState.isDownloadingModel) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.msg_downloading_ai, (uiState.downloadProgress * 100).toInt()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { uiState.downloadProgress },
                                        modifier = Modifier.fillMaxWidth(0.6f),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        } else {
                            if (uiState.isNoMatch) {
                                NoMatchDisplay { viewModel.resetState() }
                            } else {
                                ResultDisplay(
                                    uiState = uiState,
                                    onCardClick = { id, ayah -> viewModel.navigateToSurah(id, ayah) },
                                    onPlayClick = { id, ayah -> viewModel.playRecitation(id, ayah) },
                                    onStopClick = { viewModel.stopRecitation() },
                                    onFetchTafsir = { id, ayah -> viewModel.fetchTafsir(id, ayah) },
                                    onTafsirSourceSelect = { viewModel.selectTafsirSource(it) },
                                    onStepAyah = { delta -> viewModel.stepMatchedAyah(delta) },
                                    onToggleBookmark = { id, ayah -> viewModel.toggleBookmark(id, ayah) },
                                    onMistakeClick = onMistakeClick
                                )
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(120.dp))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ListeningLabel(uiState.isRecording)
                    AudioWaveformVisualizer(uiState.isRecording)
                    Spacer(modifier = Modifier.height(16.dp))
                    RecordingButtonPremium(
                        enabled = uiState.isModelLoaded && !uiState.isProcessing,
                        isRecording = uiState.isRecording,
                        onClick = {
                            onRequestMicAndRun { viewModel.toggleRecording() }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(viewModel: MainViewModel, uiState: IqraUiState) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    TextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.onSearchQueryChanged(it) },
                        placeholder = { Text(stringResource(R.string.hint_search_surah_verse)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = ComposeColor.Transparent,
                            unfocusedContainerColor = ComposeColor.Transparent,
                            focusedIndicatorColor = ComposeColor.Transparent,
                            unfocusedIndicatorColor = ComposeColor.Transparent
                        ),
                        singleLine = true,
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.searchQuery.length < 3) {
                item {
                    Text(
                        stringResource(R.string.title_surah_index),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(uiState.surahIndex) { surah ->
                    ListItem(
                        supportingContent = {
                            Text(surah.name, fontFamily = QuranFont, fontSize = 20.sp)
                        },
                        leadingContent = { Text(surah.id.toString()) },
                        modifier = Modifier.clickable { viewModel.navigateToSurah(surah.id, 1) },
                        content = { Text(surah.nameEn) }
                    )
                }
            } else {
                if (uiState.searchResults.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.msg_no_verses_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(uiState.searchResults) { ayah ->
                        ListItem(
                            supportingContent = {
                                val parts = buildList {
                                    add("${ayah.surah_name_en} : ${ayah.ayah}")
                                    if (uiState.showEnglishTranslation) add(ayah.translationEn)
                                    if (uiState.isBanglaEnabled) add(ayah.translationBn)
                                }
                                Text(parts.joinToString("\n"))
                            },
                            modifier = Modifier.clickable { viewModel.navigateToSurah(ayah.surah, ayah.ayah) },
                            content = {
                                Text(
                                    ayah.text_uthmani,
                                    fontFamily = QuranFont,
                                    fontSize = 24.sp,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahDetailScreen(
    surahId: Int,
    initialAyahId: Int,
    ayahs: List<Ayah>,
    appLanguage: AppLanguage,
    showEnglishTranslation: Boolean,
    isBanglaEnabled: Boolean,
    isDarkMode: Boolean,
    arabicFontSizeSp: Float,
    isModelLoaded: Boolean,
    isProcessing: Boolean,
    isHifzMode: Boolean,
    bookmarks: List<BookmarkEntry>,
    recordingScope: RecordingScope,
    followAlongAyah: Int?,
    wordCorrections: Map<Int, List<WordCorrection>>,
    mistakeSummaries: Map<Int, List<AyahMistakeSummary>>,
    errorMessage: String?,
    onToggleHifzMode: () -> Unit,
    onToggleSurahRecording: (Int) -> Unit,
    onHintNextWord: (Int) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onMistakeClick: (AyahMistakeSummary) -> Unit,
    onBack: () -> Unit
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val useArabicDigits = appLanguage == AppLanguage.ARABIC
    val surahName = if (useArabicDigits) {
        ayahs.firstOrNull()?.surah_name ?: ayahs.firstOrNull()?.surah_name_en ?: ""
    } else {
        ayahs.firstOrNull()?.surah_name_en ?: ""
    }
    val isSurahRecording =
        recordingScope == RecordingScope.SURAH_FOLLOW || recordingScope == RecordingScope.SURAH_HIFZ
    var selectedStartAyah by remember(surahId, initialAyahId) { mutableStateOf(initialAyahId) }

    LaunchedEffect(surahId, initialAyahId) {
        val index = ayahs.indexOfFirst { it.ayah == initialAyahId }
        if (index != -1) {
            listState.animateScrollToItem(index)
        }
    }

    LaunchedEffect(followAlongAyah) {
        val targetAyah = followAlongAyah ?: return@LaunchedEffect
        val index = ayahs.indexOfFirst { it.ayah == targetAyah }
        if (index != -1) {
            listState.animateScrollToItem(index)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = surahName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilterChip(
                        selected = isHifzMode,
                        onClick = onToggleHifzMode,
                        enabled = !isSurahRecording,
                        label = {
                            Text(stringResource(R.string.btn_hifz_mode))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isHifzMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = onOpenDisplaySheet) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = stringResource(R.string.title_display_settings)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 176.dp)
            ) {
                items(ayahs, key = { it.ayah }) { ayah ->
                    val isHighlighted = if (followAlongAyah != null) {
                        ayah.ayah == followAlongAyah
                    } else {
                        ayah.ayah == selectedStartAyah
                    }
                    val ayahCorrections = wordCorrections[ayah.ayah].orEmpty().ifEmpty {
                        if (isHifzMode) {
                            buildWordCorrections(ayah, emptyList(), null, null, hideUnrecited = true)
                        } else {
                            emptyList()
                        }
                    }
                    val ayahMistakes = mistakeSummaries[ayah.ayah].orEmpty()
                    val ornament = formatAyahOrnament(ayah.ayah, useArabicDigits)

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSurahRecording) {
                                selectedStartAyah = ayah.ayah
                            },
                        color = if (isHighlighted)
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                        else
                            MaterialTheme.colorScheme.background,
                        border = if (isHighlighted)
                            BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        else null
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                ) {
                                    Text(
                                        text = ornament,
                                        style = TextStyle(
                                            fontFamily = QuranFont,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val isBookmarked = BookmarkEntry(surahId, ayah.ayah) in bookmarks
                                    IconButton(onClick = { onToggleBookmark(ayah.ayah) }) {
                                        Icon(
                                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = stringResource(R.string.btn_bookmark),
                                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            shareAyahAsImage(
                                                context = context,
                                                ayah = ayah,
                                                showEnglish = showEnglishTranslation,
                                                showBangla = isBanglaEnabled
                                            )
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Share,
                                            contentDescription = stringResource(R.string.btn_share),
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            WordByWordVerse(
                                corrections = ayahCorrections,
                                fallbackText = ayah.text_uthmani,
                                mistakes = ayahMistakes,
                                fontSizeSp = arabicFontSizeSp,
                                isDarkMode = isDarkMode,
                                endOrnament = ornament,
                                ayahKey = "$surahId:${ayah.ayah}:$isHifzMode",
                                onMistakeClick = onMistakeClick
                            )

                            if (showEnglishTranslation || isBanglaEnabled) {
                                Spacer(modifier = Modifier.height(20.dp))
                            }

                            if (showEnglishTranslation) {
                                Text(
                                    text = ayah.translationEn,
                                    style = TextStyle(
                                        fontSize = 18.sp,
                                        lineHeight = 28.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        textDirection = TextDirection.ContentOrLtr
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                )
                            }

                            if (isBanglaEnabled) {
                                if (showEnglishTranslation) Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = ayah.translationBn,
                                    style = TextStyle(
                                        fontSize = 18.sp,
                                        lineHeight = 28.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        textDirection = TextDirection.ContentOrLtr
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(28.dp))

                            HorizontalDivider(
                                modifier = Modifier.width(100.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ComposeColor.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(top = 16.dp, bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ErrorMessage(errorMessage)
                    if (isSurahRecording) {
                        ListeningLabel(true)
                        AudioWaveformVisualizer(true)
                    } else {
                        Text(
                            text = if (isHifzMode) {
                                stringResource(R.string.msg_hifz_hint, selectedStartAyah)
                            } else {
                                stringResource(R.string.msg_follow_along_hint, selectedStartAyah)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        RecordingButtonPremium(
                            enabled = isModelLoaded && !isProcessing,
                            isRecording = isSurahRecording,
                            onClick = { onToggleSurahRecording(selectedStartAyah) }
                        )
                        if (isHifzMode) {
                            OutlinedButton(
                                onClick = { onHintNextWord(selectedStartAyah) },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lightbulb,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.btn_hint))
                            }
                        }
                    }
                }
            }
        }
    }
}

fun shareAyahAsImage(
    context: Context,
    ayah: Ayah,
    showEnglish: Boolean = true,
    showBangla: Boolean = false
) {
    val width = 1080
    val height = 1920
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    
    val bgGradient = android.graphics.LinearGradient(
        0f, 0f, 0f, height.toFloat(),
        intArrayOf(android.graphics.Color.parseColor("#1A1A1A"), android.graphics.Color.BLACK),
        null, android.graphics.Shader.TileMode.CLAMP
    )
    paint.shader = bgGradient
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    paint.shader = null

    val quranTypeface = ResourcesCompat.getFont(context, R.font.quran_font)

    paint.color = android.graphics.Color.parseColor("#D4AF37")
    paint.textSize = 50f
    paint.textAlign = android.graphics.Paint.Align.CENTER
    canvas.drawText(context.getString(R.string.format_surah_ayah_colon, ayah.surah_name_en, ayah.ayah), width / 2f, 200f, paint)

    val arabicPaint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 80f
        typeface = quranTypeface
    }
    val arabicLayout = StaticLayout.Builder.obtain(
        ayah.text_uthmani, 0, ayah.text_uthmani.length, arabicPaint, width - 200
    )
    .setAlignment(Layout.Alignment.ALIGN_CENTER)
    .setLineSpacing(0f, 1.6f)
    .build()

    canvas.save()
    canvas.translate(width / 2f - (width - 200) / 2f, 400f)
    arabicLayout.draw(canvas)
    canvas.restore()

    val translationText = buildList {
        if (showEnglish && ayah.translationEn.isNotBlank()) add(ayah.translationEn)
        if (showBangla && ayah.translationBn.isNotBlank()) add(ayah.translationBn)
    }.joinToString("\n\n")

    if (translationText.isNotEmpty()) {
        paint.color = android.graphics.Color.WHITE
        paint.alpha = 40
        val dividerY = 450f + arabicLayout.height
        canvas.drawLine(300f, dividerY, width - 300f, dividerY, paint)
        paint.alpha = 255

        val transPaint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#BDBDBD")
            textSize = 44f
        }
        val transLayout = StaticLayout.Builder.obtain(
            translationText, 0, translationText.length, transPaint, width - 240
        )
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, 1.3f)
        .build()

        canvas.save()
        canvas.translate(width / 2f - (width - 240) / 2f, dividerY + 100f)
        transLayout.draw(canvas)
        canvas.restore()
    }

    paint.color = android.graphics.Color.WHITE
    paint.textSize = 40f
    paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
    canvas.drawText(context.getString(R.string.title_quran_finder), width / 2f, height - 150f, paint)

    try {
        val cachePath = File(context.cacheDir, "images")
        cachePath.mkdirs()
        val imageFile = File(cachePath, "ayah_share.png")
        FileOutputStream(imageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        val contentUri = FileProvider.getUriForFile(context, "com.refayatul.iqra.fileprovider", imageFile)
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_STREAM, contentUri)
            type = "image/png"
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.title_share_ayah)))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

@Composable
fun AudioWaveformVisualizer(isRecording: Boolean, barCount: Int = 16) {
    AnimatedVisibility(
        visible = isRecording,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "waveform")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveformPhase"
        )
        val secondaryPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1700, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveformSecondaryPhase"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until barCount) {
                val centerWeight = 1f - (abs(index - (barCount - 1) / 2f) / (barCount / 2f)) * 0.45f
                val waveA = sin(phase.toDouble() + index * 0.55).toFloat()
                val waveB = cos(secondaryPhase.toDouble() - index * 0.35).toFloat()
                val normalized = (((waveA * 0.6f + waveB * 0.4f) + 1f) * 0.5f) * centerWeight
                val heightDp = 10f + normalized * 42f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(heightDp.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

private fun mistakeLabelRes(errorClass: String): Int = when {
    errorClass == "omitted_word" -> R.string.err_omitted_word
    errorClass == "skipped_passage" -> R.string.err_skipped_passage
    errorClass == "wrong_word" -> R.string.err_wrong_word
    errorClass == "added_word" -> R.string.err_added_word
    errorClass == "short_vowel" -> R.string.err_short_vowel
    errorClass == "missing_shadda" -> R.string.err_missing_shadda
    errorClass.startsWith("madd") -> R.string.err_madd
    errorClass == "tafkheem" -> R.string.err_tafkheem
    errorClass == "ghunna" -> R.string.err_ghunna
    errorClass == "qalqalah" -> R.string.err_qalqalah
    errorClass.startsWith("consonant") -> R.string.err_consonant
    else -> R.string.err_tajweed_general
}

private fun copyAyahToClipboard(
    context: Context,
    uiState: IqraUiState,
    copiedToast: String
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val surahLabel = "${uiState.matchedSurahNameEn ?: ""} (${uiState.matchedSurahId ?: 0}:${uiState.matchedAyahNumber ?: 0})"
    val text = buildString {
        append(uiState.arabicText.orEmpty())
        if (uiState.showEnglishTranslation && !uiState.translationEn.isNullOrBlank()) {
            append("\n\n")
            append(uiState.translationEn)
        }
        if (uiState.isBanglaEnabled && !uiState.translationBn.isNullOrBlank()) {
            append("\n\n")
            append(uiState.translationBn)
        }
        append("\n— ")
        append(surahLabel)
    }
    clipboard.setPrimaryClip(ClipData.newPlainText(surahLabel, text))
    Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordByWordVerse(
    corrections: List<WordCorrection>,
    fallbackText: String,
    mistakes: List<AyahMistakeSummary> = emptyList(),
    fontSizeSp: Float = 32f,
    isDarkMode: Boolean = false,
    endOrnament: String? = null,
    ayahKey: Any = Unit,
    onMistakeClick: (AyahMistakeSummary) -> Unit = {}
) {
    var selectedWordPos by remember(ayahKey, corrections.size) { mutableStateOf<Int?>(null) }
    var peekedIndices by remember(ayahKey) { mutableStateOf<Set<Int>>(emptySet()) }
    val activeGoldPill = if (isDarkMode) ComposeColor(0xFF5A4516) else ComposeColor(0xFFFFEAB5)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            if (corrections.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                ) {
                    corrections.forEachIndexed { index, correction ->
                        val wordPos = index + 1
                        val isPeeked = index in peekedIndices
                        val effectiveState = if (correction.state == WordState.HIDDEN && isPeeked) {
                            WordState.CORRECT
                        } else {
                            correction.state
                        }
                        val isSelected = selectedWordPos == wordPos

                        if (effectiveState == WordState.HIDDEN) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        peekedIndices = peekedIndices + index
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = correction.word,
                                    style = TextStyle(
                                        fontFamily = QuranFont,
                                        fontSize = (fontSizeSp * 0.88f).sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 1.5.em,
                                        color = ComposeColor.Transparent
                                    )
                                )
                            }
                        } else {
                            val hasError = effectiveState == WordState.WRONG || effectiveState == WordState.MISSING
                            val wordColor = when (effectiveState) {
                                WordState.CORRECT -> if (correction.isRecited) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                                WordState.WRONG -> MaterialTheme.colorScheme.onSurface
                                WordState.MISSING -> MaterialTheme.colorScheme.error.copy(alpha = 0.72f)
                                WordState.ACTIVE -> MaterialTheme.colorScheme.onSurface
                                WordState.HIDDEN -> ComposeColor.Transparent
                            }
                            val bgColor = when {
                                isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                effectiveState == WordState.ACTIVE -> activeGoldPill
                                hasError -> MaterialTheme.colorScheme.error.copy(alpha = 0.09f)
                                else -> ComposeColor.Transparent
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .then(
                                        if (hasError) {
                                            Modifier.clickable {
                                                selectedWordPos = if (isSelected) null else wordPos
                                                mistakes.find { it.wordRef.word == wordPos }?.let(onMistakeClick)
                                            }
                                        } else if (correction.state == WordState.HIDDEN && isPeeked) {
                                            Modifier.clickable {
                                                peekedIndices = peekedIndices - index
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = if (bgColor != ComposeColor.Transparent) 6.dp else 0.dp)
                            ) {
                                Text(
                                    text = correction.word,
                                    style = TextStyle(
                                        fontFamily = QuranFont,
                                        fontSize = fontSizeSp.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 1.6.em,
                                        color = wordColor,
                                        textDecoration = if (hasError) TextDecoration.Underline else TextDecoration.None
                                    )
                                )
                            }
                        }
                    }

                    if (!endOrnament.isNullOrBlank()) {
                        Text(
                            text = endOrnament,
                            style = TextStyle(
                                fontFamily = QuranFont,
                                fontSize = (fontSizeSp * 0.75f).sp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                lineHeight = 1.6.em
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            } else {
                val combinedText = if (!endOrnament.isNullOrBlank()) "$fallbackText  $endOrnament" else fallbackText
                Text(
                    text = combinedText,
                    style = TextStyle(
                        fontFamily = QuranFont,
                        fontSize = fontSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 1.6.em,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (mistakes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            MistakeChipsRow(
                mistakes = mistakes,
                selectedWordPos = selectedWordPos,
                onSelectMistake = { mistake ->
                    selectedWordPos = if (selectedWordPos == mistake.wordRef.word) null else mistake.wordRef.word
                    onMistakeClick(mistake)
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MistakeChipsRow(
    mistakes: List<AyahMistakeSummary>,
    selectedWordPos: Int?,
    onSelectMistake: (AyahMistakeSummary) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        mistakes.forEach { mistake ->
            val isSelected = selectedWordPos == mistake.wordRef.word
            val label = stringResource(mistakeLabelRes(mistake.errorClass))
            val chipBg = if (isSelected) {
                MaterialTheme.colorScheme.error
            } else if (mistake.isDue) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
            }
            val chipFg = if (isSelected) {
                MaterialTheme.colorScheme.onError
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = chipBg,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 0.75.dp,
                    color = MaterialTheme.colorScheme.error.copy(alpha = if (isSelected) 1f else 0.4f)
                ),
                modifier = Modifier.clickable { onSelectMistake(mistake) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (mistake.wordText.isNotBlank()) {
                        Text(
                            text = mistake.wordText,
                            style = TextStyle(
                                fontFamily = QuranFont,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = chipFg
                            )
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = chipFg,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultDisplay(
    uiState: IqraUiState,
    onCardClick: (Int, Int) -> Unit,
    onPlayClick: (Int, Int) -> Unit,
    onStopClick: () -> Unit,
    onFetchTafsir: (Int, Int) -> Unit,
    onTafsirSourceSelect: (TafsirSource) -> Unit,
    onStepAyah: (Int) -> Unit,
    onToggleBookmark: (Int, Int) -> Unit,
    onMistakeClick: (AyahMistakeSummary) -> Unit
) {
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.msg_ayah_copied)
    val surahName = uiState.matchedSurahName
    val useArabicDigits = uiState.appLanguage == AppLanguage.ARABIC
    if (surahName != null) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .clickable { 
                    onCardClick(uiState.matchedSurahId!!, uiState.matchedAyahNumber!!)
                }
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                            ComposeColor.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(32.dp)
                ),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onStepAyah(-1) },
                            enabled = uiState.hasPrevAyah
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                                contentDescription = stringResource(R.string.btn_prev_ayah)
                            )
                        }
                        IconButton(
                            onClick = { onStepAyah(1) },
                            enabled = uiState.hasNextAyah
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                                contentDescription = stringResource(R.string.btn_next_ayah)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.isOnline) {
                            IconButton(onClick = {
                                if (uiState.isPlaying) onStopClick()
                                else onPlayClick(uiState.matchedSurahId!!, uiState.matchedAyahNumber!!)
                            }) {
                                Icon(
                                    imageVector = if (uiState.isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (uiState.isPlaying) stringResource(R.string.btn_stop) else stringResource(R.string.btn_play)
                                )
                            }
                        }
                        IconButton(onClick = { copyAyahToClipboard(context, uiState, copiedToast) }) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.btn_copy)
                            )
                        }
                        val isBookmarked = BookmarkEntry(
                            uiState.matchedSurahId ?: 0,
                            uiState.matchedAyahNumber ?: 0
                        ) in uiState.bookmarks
                        IconButton(onClick = {
                            onToggleBookmark(uiState.matchedSurahId!!, uiState.matchedAyahNumber!!)
                        }) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = stringResource(R.string.btn_bookmark),
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                                else LocalContentColor.current
                            )
                        }
                        IconButton(onClick = {
                            shareAyahAsImage(
                                context = context,
                                ayah = Ayah(
                                    uiState.matchedSurahId!!,
                                    uiState.matchedAyahNumber!!,
                                    uiState.arabicText.orEmpty(),
                                    "",
                                    surahName,
                                    uiState.matchedSurahNameEn.orEmpty(),
                                    uiState.translationEn.orEmpty(),
                                    uiState.translationBn.orEmpty()
                                ),
                                showEnglish = uiState.showEnglishTranslation,
                                showBangla = uiState.isBanglaEnabled
                            )
                        }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.btn_share))
                        }
                    }
                }
                Text(
                    text = if (useArabicDigits) surahName else (uiState.matchedSurahNameEn ?: ""),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.format_surah_ayah, surahName, uiState.matchedAyahNumber ?: 0),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                WordByWordVerse(
                    corrections = uiState.verseCorrection,
                    fallbackText = uiState.arabicText ?: "",
                    mistakes = uiState.activeMistakes,
                    fontSizeSp = uiState.arabicFontSizeSp,
                    isDarkMode = uiState.isDarkMode,
                    endOrnament = formatAyahOrnament(uiState.matchedAyahNumber ?: 0, useArabicDigits),
                    ayahKey = "${uiState.matchedSurahId}:${uiState.matchedAyahNumber}",
                    onMistakeClick = onMistakeClick
                )

                if (uiState.showEnglishTranslation || uiState.isBanglaEnabled) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 24.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                    )
                }

                if (uiState.showEnglishTranslation) {
                    Text(
                        text = uiState.translationEn ?: "",
                        style = TextStyle(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            textAlign = TextAlign.Start,
                            textDirection = TextDirection.ContentOrLtr,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }

                if (uiState.isBanglaEnabled) {
                    if (uiState.showEnglishTranslation) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    Text(
                        text = uiState.translationBn ?: "",
                        style = TextStyle(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            textAlign = TextAlign.Start,
                            textDirection = TextDirection.ContentOrLtr,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Tafsir Section
                if (uiState.isOnline) {
                    TafsirSection(
                        uiState = uiState,
                        onFetchTafsir = { onFetchTafsir(uiState.matchedSurahId!!, uiState.matchedAyahNumber!!) },
                        onSourceSelect = onTafsirSourceSelect
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = stringResource(R.string.msg_tap_view_full_surah),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (uiState.isModelLoaded) stringResource(R.string.msg_recite_to_begin) else stringResource(R.string.msg_initializing_ai),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                if (uiState.isModelLoaded && uiState.isBanglaEnabled && uiState.appLanguage != AppLanguage.BANGLA) {
                    Text(
                        text = stringResource(R.string.msg_recite_to_begin_bn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (uiState.isModelLoaded && (uiState.lastReadBookmark != null || uiState.bookmarks.isNotEmpty())) {
                    Spacer(modifier = Modifier.height(24.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.lastReadBookmark?.let { last ->
                            val sInfo = uiState.surahIndex.find { it.id == last.surah }
                            val sName = if (useArabicDigits) (sInfo?.name ?: "") else (sInfo?.nameEn ?: "${last.surah}")
                            SuggestionChip(
                                onClick = { onCardClick(last.surah, last.ayah) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(stringResource(R.string.chip_last_read, sName, last.ayah))
                                }
                            )
                        }
                        uiState.bookmarks.take(4).forEach { bm ->
                            val sInfo = uiState.surahIndex.find { it.id == bm.surah }
                            val sName = if (useArabicDigits) (sInfo?.name ?: "") else (sInfo?.nameEn ?: "${bm.surah}")
                            SuggestionChip(
                                onClick = { onCardClick(bm.surah, bm.ayah) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text("$sName : ${bm.ayah}")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TafsirSection(
    uiState: IqraUiState,
    onFetchTafsir: () -> Unit,
    onSourceSelect: (TafsirSource) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { 
                    expanded = !expanded
                    if (expanded && uiState.currentTafsir == null) onFetchTafsir()
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.title_tafsir, uiState.selectedTafsirSource.displayName),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.btn_change_source), tint = MaterialTheme.colorScheme.primary)
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            TafsirSource.entries.groupBy { it.language }.forEach { (lang, sources) ->
                Text(
                    text = lang,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                sources.forEach { source ->
                    DropdownMenuItem(
                        text = { Text(source.displayName) },
                        onClick = {
                            onSourceSelect(source)
                            menuExpanded = false
                            if (!expanded) expanded = true
                        }
                    )
                }
                HorizontalDivider()
            }
        }

        AnimatedVisibility(visible = expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                if (uiState.isTafsirLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(24.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = uiState.currentTafsir ?: stringResource(R.string.msg_tap_load_tafsir),
                        style = TextStyle(
                            fontSize = 16.sp,
                            lineHeight = 1.5.em,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun NoMatchDisplay(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.msg_recitation_not_recognized),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.msg_try_quieter_place),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.btn_retry))
        }
    }
}

@Composable
fun ListeningLabel(isRecording: Boolean) {
    AnimatedVisibility(
        visible = isRecording,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "listening")
        val alpha by infiniteTransition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alpha"
        )
        Text(
            text = stringResource(R.string.msg_listening),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.graphicsLayer(alpha = alpha)
        )
    }
}

@Composable
fun ErrorMessage(error: String?) {
    AnimatedVisibility(
        visible = error != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Text(
            text = error ?: "",
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        )
    }
}

@Composable
fun RecordingButtonPremium(
    enabled: Boolean,
    isRecording: Boolean,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.4f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "alpha"
    )

    Box(contentAlignment = Alignment.Center) {
        if (isRecording) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                        alpha = pulseAlpha
                    }
                    .background(ComposeColor.Red.copy(alpha = 0.5f), CircleShape)
                    .blur(20.dp)
            )
        }

        val backgroundColor by animateColorAsState(
            targetValue = when {
                !enabled -> ComposeColor.DarkGray
                isRecording -> ComposeColor.Red
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            },
            label = "color"
        )

        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(backgroundColor)
                .then(if (!isRecording) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape) else Modifier)
                .clickable(enabled = enabled) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = null,
                tint = if (isRecording) ComposeColor.White else if (enabled) MaterialTheme.colorScheme.primary else ComposeColor.Gray,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
