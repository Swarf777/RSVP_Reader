# Recitation Reader for Android

Shows one sentence at a time, large, in sepia paper and ocean-blue type. Read it aloud; a pause detector (on-device, adaptive to your pace) advances to the next sentence. Opens PDF, EPUB, MOBI/AZW, TXT, HTML, DOCX, ODT, RTF. PDF running heads, footers and page numbers are removed so they never interrupt a sentence. Presentation mode, bookmarks, side-by-side document view in landscape.

Kotlin, minSdk 26, targetSdk 36. Permissions: microphone only (no Internet).

- Build: open in Android Studio, or `./gradlew assembleDebug`
- Tests: `./gradlew testDebugUnitTest`
- Guides: `docs/TESTING.md`, `docs/GITHUB.md`, `docs/GOOGLE_PLAY.md`

Ported from the desktop Java app; the core logic (sentence splitter, line breaker, recite engine, PDF filter) is a line-by-line port and was checked against the Java original on 400 random inputs. The Android UI layer needs its first real build on your machine or in CI.

Limitations: no scanned-PDF OCR; no legacy .doc; PDF word order is content-stream order; fit-to-width PDF pages (no pinch zoom); Merriweather is not bundled.
