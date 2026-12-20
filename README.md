# Iqra — Offline Voice Quran

**Iqra — Offline Voice Quran** is a native Android application for high-accuracy, 100% offline Quranic voice recognition. It combines on-device AI with a calm manuscript-inspired design for recitation verification, memorization, and Tafsir study.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%7B%22id%22%3A%22com.refayatul.iqra%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FRefayatul%2FIqra%22%2C%22author%22%3A%22Refayatul%22%2C%22name%22%3A%22Iqra%22%7D"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54"></a>

## 🚀 Key Features

- **Tilawa v3 Integration & v5 Verifier:** Powered by the open-source `dev.tilawa:tilawa-android` SDK for real-time word-by-word tracking and Tajweed/vowel mistake detection. Downloads a ~25 MB ONNX model on first launch.
- **Smooth Free Recitation Tracking:** Locks onto an Ayah only when the recognizer is confident (`locked` state), preventing UI jumps during ambiguous voice input.
- **100% Offline Recognition:** Once the model is downloaded, all voice recognition runs completely on-device with no internet required.
- **Word-by-Word Correction Mode:** Highlights correctly recited words in theme colors and marks missed or incorrect words (including vowels and shadda) in red.
- **Identify & Play:** Stream Mishary Rashid Alafasy recitations for any matched verse to verify Tajweed (requires internet).
- **Deep Study with 22 Tafsirs:** Read 22 classical and contemporary Tafsir sources across **Bengali, English, and Arabic** (requires internet).
- **Smart Search & Full Surah View:** Instant Surah index and keyword search across English and Bangla translations with 300 ms debouncing.
- **Shareable Ayah Cards:** Export any verse as a styled 1080×1920 image card with Arabic Uthmani text and translation.
- **Multilingual UI & Typography:** Uses the **KFGQPC Uthman Taha** font (`1.6em` line spacing) with localized UI in **English, Arabic, French, Indonesian, Malay, Turkish, and Urdu**, plus toggleable **Bengali** translations.
- **Dual Themes:**
  - **Classic Manuscript (Light):** Deep forest green & ink on warm cream (default).
  - **Deep Forest (Dark):** Antique gold on charcoal & obsidian.

## 🏗 Architecture & Tech Stack

- **UI:** Jetpack Compose (Material 3) with `FlowRow` word alignment and `AnimatedContent` transitions.
- **AI Inference:** Open-source [Tilawa Android SDK](https://github.com/yazinsai/tilawa) via QuickJS and ONNX Runtime.
- **Media:** AndroidX Media3 ExoPlayer.
- **Parsing & Assets:** `kotlinx.serialization` with explicit GC-friendly JSON loading and caching.
- **Privacy-First Telemetry (Optional in Release):** Built without third-party ad or tracking SDKs; release builds can optionally send anonymous aggregate event counts (no device IDs, IPs, or recited content) when configured via `local.properties`. Unconfigured source/FOSS builds disable telemetry at compile time.

## 🛠 Building from Source

1. Clone the repository and open it in Android Studio (or build via Gradle with JDK 17+ and Android SDK 36).
2. Ensure bundled data assets are present in `app/src/main/assets/data/` (`vocab.json`, `quran.json`, `quran_en.json`, `quran_bn.json`) and `app/src/main/res/font/quran_font.ttf`.
3. Build a debug or release APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   *(Optional: release builds remain telemetry-free unless `CLOUDFLARE_ANALYTICS_URL` is configured in `local.properties`.)*

## 📜 License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
