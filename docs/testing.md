# AccessAI Testing Log

Actual verification results are recorded phase by phase. No unverified metrics or placeholder accuracy percentages are listed.

## Phase 1 — Project Setup & Accessible Home Screen

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| Backend Python syntax | `python -m py_compile` on all Phase 1 files | Exit code 0, no syntax errors | Passed (`PY_COMPILE_EXIT=0`) |
| Backend `/api/health` runtime test | `pytest` in `backend/.venv` | HTTP 200 JSON without secrets | Pending local `.venv` install |
| Android unit tests | `.\gradlew.bat testDebugUnitTest` | `HomeViewModelTest` passes | Passed (`BUILD SUCCESSFUL`) |
| Android debug APK build | `.\gradlew.bat assembleDebug` | Builds `app-debug.apk` without errors | Passed (`BUILD SUCCESSFUL`, 44 tasks) |
| Home screen touch targets | XML dimensions (`minHeight` 60dp–84dp) | All buttons >= 48dp height | Verified in XML (device check pending) |
| Home screen TalkBack & navigation | Physical Android device + TalkBack | Logical focus order, clear labels, spoken status feedback | Pending user device test |
| Hindi & Marathi string resources | Device locale switch | Labels display correctly in `en`, `hi`, `mr` | Pending user device test |

## Phase 2 — Voice Interaction & CameraX

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| Android unit tests (`HomeViewModelTest`, `VoiceCommandParserTest`, `CameraViewModelTest`) | `.\gradlew.bat testDebugUnitTest` | All 8 tests pass | Passed (`BUILD SUCCESSFUL`) |
| Devanagari command parsing catch & fix | `VoiceCommandParserTest` | Preserve `\p{M}` combining marks (matras) in Hindi/Marathi | Caught failure on first run, fixed, re-verified |
| Android debug APK build (with CameraX + ExifInterface) | `.\gradlew.bat assembleDebug` | Builds `app-debug.apk` cleanly | Passed (`BUILD SUCCESSFUL`, 46 tasks) |
| Live CameraX preview, capture, & EXIF rotation | Physical Android device | Captures upright photo resized <= 1024px | Pending user device test |
| Gallery Photo Picker | Physical Android device | Loads image, resizes & displays metadata | Pending user device test |
| Push-to-talk `SpeechRecognizer` & TTS cues | Physical Android device | Commands execute without mic/TTS collision | Pending user device test |
| Camera & mic permission denial | Physical Android device | Graceful spoken error + Gallery/touch fallback | Pending user device test |
| Hindi & Marathi TTS voice pack availability | Physical Android device | Speaks target language or falls back cleanly to English | Pending user device test |

## Phase 3 — FastAPI Backend & Android Retrofit Connection

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| FastAPI `pytest` suite (`test_health.py` + `test_visual_api.py`) | `.\.venv\Scripts\pytest.exe -v` | All 9 tests pass (health, empty/corrupt reject, invalid history, honest `503`, `422`) | Passed (`9 passed in 0.75s`) |
| Android unit tests (`HomeViewModelTest`, `VoiceCommandParserTest`, `CameraViewModelTest`, `VisionRepositoryTest`) | `.\gradlew.bat testDebugUnitTest` | All 11 tests pass | Passed (`BUILD SUCCESSFUL`) |
| Android debug APK build (with Retrofit/OkHttp/Coroutines) | `.\gradlew.bat assembleDebug` | Builds `app-debug.apk` cleanly | Passed (`BUILD SUCCESSFUL`, 46 tasks) |
| Live Android -> FastAPI multipart upload | Emulator (`10.0.2.2:8000`) or Wi-Fi phone | Server validates image and returns honest `503 AI_NOT_CONFIGURED` spoken by TTS | Pending user live test |

## Phase 4 — Real AI Integration (MVP Complete)

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| `google-genai` SDK install | `pip install "google-genai>=1.0.0"` | Installed cleanly (`3.12.0`) | Passed |
| Full backend `pytest` suite (`test_health`, `test_visual_api`, `test_ai_providers`) | `.\.venv\Scripts\pytest.exe -v` | All 14 tests pass (including mocked provider, history passing, JSON fence stripping, `429`/`401` mapping) | Passed (`14 passed in 0.72s`) |
| Android unit tests & debug APK build | `.\gradlew.bat testDebugUnitTest assembleDebug` | All 11 tests pass + APK built | Passed (`BUILD SUCCESSFUL in 35s`) |
| Live Gemini VLM inference (real API key) | User adds `GEMINI_API_KEY` to `backend/.env` and tests indoor/outdoor photos | Real scene descriptions spoken via TTS | Pending user API key & live test |
| Optional OpenRouter fallback | User sets `AI_PROVIDER=openrouter` + `OPENROUTER_API_KEY` | Switches provider with zero Android changes | Pending user API key & live test |

## Phase 5 — On-Device ML Kit OCR & Contextual Visual Q&A

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| Android unit tests (15 tests across 6 test classes incl. `MlKitOcrSelectorTest`, `VqaViewModelTest`) | `.\gradlew.bat testDebugUnitTest` | All unit tests pass | Passed (`BUILD SUCCESSFUL`) |
| Android debug APK build (with ML Kit v2 Latin + Devanagari & RecyclerView) | `.\gradlew.bat assembleDebug` | Builds `app-debug.apk` cleanly | Passed (`BUILD SUCCESSFUL`, 46 tasks) |
| Offline printed English OCR | Physical Android device | Extracts printed text without internet | Pending user device test |
| Offline Hindi & Marathi Devanagari OCR | Physical Android device (books/notices) | Extracts Devanagari script accurately | Pending user device test |
| OCR AI summarization (`/api/ocr/summarize`) | Physical device + backend with API key | Short spoken summary preserving key facts | Pending user live test |
| Multi-turn Visual Q&A (`/api/visual/ask`) | Physical device + backend with API key | Follow-up questions retain context for same image | Pending user live test |

## Phase 6 — Accessibility Settings, Local History & TalkBack Polish

| Check | Method | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| Android unit tests (incl. `SettingsDataStoreTest`) & KSP Room codegen | `.\gradlew.bat testDebugUnitTest` | All unit tests pass, Room DAO/Database generated | Passed (`BUILD SUCCESSFUL`) |
| Android debug APK build (with DataStore + Room + KSP) | `.\gradlew.bat assembleDebug` | Builds `app-debug.apk` cleanly | Passed (`BUILD SUCCESSFUL`, 48 tasks) |
| Language switching (`en` / `hi` / `mr`) & TTS voice pack check | Physical Android device | App locale updates & speaks fallback warning if TTS pack missing | Pending user device test |
| High-contrast dark mode, speech-rate slider, large text | Physical Android device | Persists across app restarts via DataStore | Pending user device test |
| Room history save, Read Aloud, single delete, Clear All | Physical Android device | Saves text only (no images), deletes cleanly | Pending user device test |
| Eyes-closed TalkBack navigation audit | Physical Android device + TalkBack | No startup double-speech, logical focus order on all 5 screens | Pending user device test |

## Upcoming Test Matrix (Phase 7)

- CameraX capture & gallery picking (good light, low light, blurry images)
- Push-to-talk `SpeechRecognizer` commands & TTS audio-focus conflict handling
- Real indoor/outdoor scene descriptions & spatial positions
- Multi-object scenes, food/products, charts/diagrams
- Printed English, Hindi, and Marathi OCR accuracy (books, notices, labels)
- Follow-up VQA context retention
- Internet disconnection, backend cold-start, HTTP `429` quota errors
- Camera & microphone permission denial
- Eyes-closed TalkBack full-app audit
