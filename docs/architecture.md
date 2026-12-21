# AccessAI Architecture

## High-Level Design

AccessAI follows a **hybrid edge + cloud architecture**:

```text
User (Voice / Touch / TalkBack)
        │
        ▼
Android App (Kotlin + XML + MVVM)
  ├── UI Layer (Activities, XML layouts, ViewBinding, Material 3)
  ├── ViewModel Layer (UI state via StateFlow)
  ├── Voice Layer (Phase 2: SpeechRecognizer + TextToSpeech)
  ├── Camera Layer (Phase 2: CameraX + Photo Picker + resize/EXIF)
  ├── OCR Layer (Phase 5: ML Kit Text Recognition v2 — on-device Latin + Devanagari)
  ├── Local Data (Phase 6: DataStore preferences + Room history)
  └── Remote Data (Phase 3: Retrofit + OkHttp over HTTPS)
        │
        ▼
FastAPI Backend (Python)
  ├── Validation & Image Preprocessing (Pillow: MIME check, EXIF fix, resize)
  ├── Modular AI Service Layer (VisionProvider interface)
  │     ├── Primary: Google Gemini API (Flash-Lite / Flash)
  │     └── Optional Fallback: OpenRouter (:free VLMs)
  └── Environment-based secret management (.env, never committed)
```

## Key Architectural Decisions (Viva Reference)

1. **Why XML + MVVM instead of Jetpack Compose?**
   XML layouts are straightforward, widely taught, and easy to inspect in Android Studio. MVVM separates UI state (`HomeUiState` via `StateFlow`) from Android Activity lifecycle logic, keeping screens testable and maintainable.
2. **Why a separate FastAPI backend instead of calling the AI API directly from Android?**
   Embedding cloud API keys inside an Android APK exposes them to decompilation. Routing requests through FastAPI keeps secrets server-side, validates/resizes images before spending tokens, and lets us switch AI providers without updating the APK.
3. **Why Hybrid On-Device OCR + Cloud VLM?**
   Google ML Kit Text Recognition v2 works offline, handles Latin (English) and Devanagari (Hindi/Marathi) scripts, and extracts printed text verbatim with lower hallucination risk than a VLM. Cloud VLMs handle scene understanding, spatial relationships, charts, and multi-turn visual Q&A.
4. **Why no custom model training?**
   Pretrained Vision-Language Models and ML Kit OCR provide stronger general-purpose visual understanding than a custom model trained on a small student dataset.
5. **Privacy by design:**
   Uploaded images are processed temporarily in memory on the backend and are not saved persistently by default. Local Room history (Phase 6) stores text outputs only—never original images by default.
