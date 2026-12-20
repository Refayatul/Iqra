# Quran Finder (اقরأ) - Premium Offline Quran Recognition & Learning

**Quran Finder** is a state-of-the-art native Android application designed for high-accuracy, 100% offline Quranic voice recognition. It combines on-device AI with a premium manuscript-inspired design to create a powerful tool for recitation improvement, memorization, and discovery.

<a href="https://github.com/RookieEnough/Orion-Store"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" height="50"></a>

## 🚀 Key Features

- **Tilawa v3 Integration & v5 Verifier**: Uses the official `dev.tilawa:tilawa-android` SDK for cutting-edge, real-time word-by-word tracking and mistake detection. It downloads a lightweight 25MB ONNX model on first launch and includes the latest v5 word verifier for detecting vowel and Tajweed mistakes (missing shadda, madd errors).
- **Smooth Free Recitation Tracking**: Enhanced UX tracking logic guarantees that the screen only jumps to a new Ayah when the AI is 100% confident (`locked` state), preventing jitter and erratic scrolling during ambiguous voice inputs.
- **100% Offline AI**: After the initial model download, all inference happens on-device. No internet is required for recognition.
- **Correction Mode**: Real-time visual feedback on your recitation. Correct words are highlighted in theme colors, while missed or incorrect words (including vowels and shadda) are marked in red.
- **Identify & Play**: Listen to professional recitation by Mishary Rashid Alafasy for any identified verse to verify your Tajweed (requires internet).
- **Deep Study with Tafsir**: Access 22+ high-quality Tafsir sources in **Bengali, English, and Arabic** (requires internet). Includes classical works like Ibn Kathir, Al-Jalalayn, and modern interpretations.
- **Smart Topic Search**: Quickly find verses by keywords in English or Bangla. Features 300ms debouncing and background filtering for zero lag.
- **Premium Quranic Typography**: Features the professional **KFGQPC Uthman Taha** font with optimized 1.6em line spacing for clear diacritics.
- **Language Customization**: Enable or disable Bengali translations via the top-right menu for a tailored reading experience.
- **Dual Premium Themes**:
    - **Classic Manuscript (Light)**: Traditional ink-on-cream feel (Default).
    - **Deep Forest (Dark)**: Gold-on-charcoal luxury aesthetic.

## 🏗 Architecture & Tech Stack

- **UI**: Jetpack Compose (Material 3) with `FlowRow` for word-by-word alignment and `AnimatedContent` for screen transitions.
- **AI Inference**: Official [Tilawa Android SDK](https://github.com/yazinsai/tilawa) utilizing QuickJS and ONNX Runtime.
- **Media**: Media3 ExoPlayer for high-quality audio streaming.
- **Memory Optimization**: Explicit GC-friendly JSON parsing and caching of processed datasets.

## 📦 Asset Requirements

Ensure these files are in `app/src/main/assets/data/`:
- `vocab.json`: CTC vocabulary mapping.
- `quran.json`: Flat Arabic dataset.
- `quran_en.json` & `quran_bn.json`: Nested translations.
- `quran_font.ttf`: Professional font in `app/src/main/res/font/`.

*(Note: The ONNX model is no longer bundled in assets; it is downloaded automatically by the Tilawa engine.)*

## 📜 License

This project is licensed under the **GPL-3.0 License**.
