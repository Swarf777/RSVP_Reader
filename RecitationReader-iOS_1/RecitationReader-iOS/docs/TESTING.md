# Testing the iOS app

Requires a Mac with **Xcode 26 or later**.

## 1. Generate the Xcode project
The `.xcodeproj` is generated from `project.yml` (and git-ignored).

    brew install xcodegen
    xcodegen generate
    open RecitationReader.xcodeproj

In Xcode: select the RecitationReader target > Signing & Capabilities > pick your Team and change the bundle identifier from the placeholder `app.recitationreader.reader` to one you own (also edit `PRODUCT_BUNDLE_IDENTIFIER` in `project.yml` so regenerating keeps it).

## 2. Unit tests
Product > Test (Cmd+U), or

    xcodebuild test -project RecitationReader.xcodeproj -scheme RecitationReader \
      -destination 'platform=iOS Simulator,name=iPhone 16' CODE_SIGNING_ALLOWED=NO

(Use a simulator name that exists on your Mac: `xcrun simctl list devices available`.) The tests mirror the Android ones: sentence splitting, line breaking, recite engine, pause detector, PDF header/footer filter, text index, ZIP/DOCX reading. GitHub runs them on every push (`.github/workflows/ios.yml`).
This Swift code was written without a Swift compiler available, so expect to fix a few compile errors on first build; paste them back and they are quick.

## 3. Manual test checklist
| Area | Check |
|---|---|
| Open | Open (Files picker) PDF, EPUB, TXT, HTML, DOCX, RTF |
| Mic | Settings > Mic test meter moves; permission prompt shows the usage text |
| Recite | Listen, read aloud: advances at the end of the sentence, not on a breath |
| PDF | Pages sepia, highlight over the current sentence, no headers/footers inside sentences |
| Bookmarks | Mark, relaunch, jump |
| Presentation | Tap to toggle controls |
| Rotation / iPad | Layouts adapt |
| Interruptions | Phone call or Siri pauses cleanly |
| Real PDFs | Try a rotated page and a large (300+ page) PDF: word extraction speed |

The Simulator can use the Mac microphone; a real iPhone is better for tuning.

## 4. Real device
Plug in an iPhone, enable Developer Mode (Settings > Privacy & Security), choose it as destination, Run.
