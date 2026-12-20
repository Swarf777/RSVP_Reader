# Recitation Reader for iOS

Shows one sentence at a time, large, in sepia paper and ocean-blue type. Read it aloud; an on-device adaptive pause detector advances to the next sentence. Opens PDF, EPUB, MOBI/AZW, TXT, HTML, DOCX, ODT, RTF. PDF running heads, footers and page numbers are removed so they never interrupt a sentence. Presentation mode, bookmarks.

Swift + SwiftUI + PDFKit + AVAudioEngine, iOS 16+, no third-party dependencies.

    brew install xcodegen
    xcodegen generate
    open RecitationReader.xcodeproj

- Guides: `docs/TESTING.md`, `docs/GITHUB.md`, `docs/APP_STORE.md`
- Core logic is a port of the desktop Java app (and mirrors the Android Kotlin app). The UI layer and all Swift code need their first real compile on a Mac or in CI.

Limitations: tapping text jumps to the paragraph start; PDF sepia relies on PDFKit page subclassing (falls back to a plain paper fill); no scanned-PDF OCR; no legacy .doc; Merriweather not bundled (Georgia fallback).
