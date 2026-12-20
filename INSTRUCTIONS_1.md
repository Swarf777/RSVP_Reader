# Recitation Reader: testing, GitHub and app-store instructions

Covers the Android and iOS projects. The same files are inside each zip under docs/.


---

# Testing the Android app

## 1. Unit tests (no device needed)
The reading logic (sentence splitter, line breaker, pause detector, recite engine, PDF header/footer filter, text index) has 27 JUnit tests.

    ./gradlew testDebugUnitTest

Reports: `app/build/reports/tests/testDebugUnitTest/index.html`. In Android Studio: right-click `app/src/test` > Run Tests.
The same tests run on GitHub on every push (see `.github/workflows/android.yml`).

## 2. First build
1. Install Android Studio (current stable) and open this folder. Accept the SDK/Platform 36 download prompts.
2. Let Gradle sync, then Run on an emulator (Pixel, API 34+) or a phone.
3. If sync or compile fails, send the error text back: the UI code was written without an Android SDK available, so the first real compile is yours or the CI's.

## 3. Manual test checklist
| Area | Check |
|---|---|
| Open | Open a PDF, EPUB, TXT, HTML, DOCX, RTF; the first sentence appears, highlighted in the page |
| Mic | Settings > Mic test: the meter moves when you talk and rests when you are quiet; permission prompt appears once |
| Recite | Press Listen, read the sentence aloud: it advances when you finish. A breath mid-sentence must NOT advance |
| Short read | Skip words: after the grace period it advances anyway |
| Retry / Back / Next | Work and re-arm the listener |
| PDF | Page keeps sepia colour (not white); running heads, footers and page numbers never appear inside a sentence |
| Bookmarks | Mark, close the app, reopen: Marks lists it and jumps to it |
| Presentation mode | Immersive; tap sentence toggles controls; Back exits |
| Rotation | Landscape shows text and document side by side; reading position kept |
| Interruptions | Incoming call / switching apps pauses listening cleanly |
| Permissions | Deny mic: app explains, does not crash |

The emulator can use the host microphone (Extended controls > Microphone). A real phone is better for pause tuning.

## 4. Release-build smoke test
    ./gradlew bundleRelease          # AAB for Play
    ./gradlew assembleRelease        # APK to sideload
Install the release APK on a device before uploading anything; it is the build users will get.

---

# Putting the Android project on GitHub

1. Create an empty repository on github.com (no README/licence/gitignore; they exist here). Private is fine.
2. In this folder:

       git init -b main
       git add .
       git commit -m "Initial commit: Recitation Reader for Android"
       git remote add origin https://github.com/<you>/recitation-reader-android.git
       git push -u origin main

3. Open the repository's **Actions** tab. `Android CI` runs unit tests and builds a debug APK. Fix anything red first.
4. Never commit signing material. `.gitignore` already excludes `keystore.properties`, `*.jks` and `local.properties`. Back the keystore up somewhere private (password manager).
5. Add a `LICENSE` file of your choice. Dependencies: PDFBox-Android is Apache-2.0. If you bundle Merriweather (SIL Open Font License) keep its licence text next to the font.
6. Tag releases: `git tag v1.0.0 && git push --tags`.
7. Optional: GitHub Pages or a repo file can host your privacy policy (Play requires a public URL). Enable Settings > Pages, publish `docs/privacy.md`-style content.

---

# Submitting to Google Play

Facts below were checked in Dec 2026; Play policy changes often, so re-check the Play Console help pages when you start.

## Before you start
- **Developer account**: one-time US$25 fee, identity verification. Personal accounts created after 13 Nov 2023 must run a **closed test with at least 12 testers opted in for 14 continuous days** before they can apply for production. Organization accounts are exempt.
- **Application ID**: change `applicationId` in `app/build.gradle.kts` from the placeholder `app.recitationreader` to an ID you own (e.g. `com.yourname.recitationreader`; not `com.example`). It cannot be changed after the first upload. The Kotlin `namespace` can stay.
- **Target API**: new apps and updates must target API 36 from 31 Aug 2026 (already set). Apps must also support 16 KB memory pages; the code is pure Kotlin/Java, but PDFBox-Android is too, so no native libraries are bundled. Check with Android Studio's APK Analyzer or Play Console's pre-launch report.
- **Font (optional)**: put `merriweather.ttf` in `app/src/main/res/font/` (see `FONT.md`). Without it the app uses a serif fallback.

## Signing
1. Create an upload key (keep it safe):

       keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000

2. Copy `keystore.properties.example` to `keystore.properties`, fill in the path and passwords.
3. Enrol in **Play App Signing** when creating the app (default). Google keeps the real signing key; yours is just the upload key, which can be reset if lost.

## Build
    ./gradlew bundleRelease
Output: `app/build/outputs/bundle/release/app-release.aab`. Increase `versionCode` by 1 for every upload.

## Play Console steps
1. **Create app** > name "Recitation Reader", language, App, Free.
2. **Store listing**: short description (80 chars), full description (4000), icon `store-assets/play-icon-512.png`, feature graphic `store-assets/play-feature-graphic-1024x500.png`, at least 2 phone screenshots (take them from the emulator/phone).
3. **App content**:
   - *Privacy policy*: a public URL. Suggested text: "Recitation Reader processes microphone audio on your device only to detect when you stop speaking. Audio is never recorded, stored or transmitted. The app has no Internet permission and collects no data."
   - *Data safety*: collects no data, shares no data (audio is processed on device and never leaves it). Declare the RECORD_AUDIO permission use honestly in the permissions declaration if asked.
   - *Content rating* questionnaire: no objectionable content (the app displays whatever documents the user opens).
   - *Target audience*: 13+/general, not designed for children.
   - *Ads*: none. *News app*, *government*, *financial features*: no.
4. **Testing > Closed testing**: create a track, upload the AAB, add testers (email list or Google Group), send the opt-in link. Keep 12+ testers opted in for 14 days (personal accounts).
5. **Production**: when eligible, "Apply for production", answer the questions, create a production release with the same (or newer) AAB, roll out. First reviews can take several days.
6. Reviewer notes: "No login needed. Open any PDF/EPUB/TXT, press Listen, read the highlighted sentence aloud. Microphone permission is used only for on-device pause detection."

## After release
Bump `versionCode`/`versionName`, rebuild the AAB, upload to a release, review pre-launch report and Android vitals.

---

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

---

# Putting the iOS project on GitHub

1. Create an empty repository on github.com (private is fine).
2. In this folder:

       git init -b main
       git add .
       git commit -m "Initial commit: Recitation Reader for iOS"
       git remote add origin https://github.com/<you>/recitation-reader-ios.git
       git push -u origin main

3. **Actions** tab: `iOS CI` installs XcodeGen, generates the project, builds and runs the tests on a macOS runner. Fix anything red first. (Private repos use paid macOS minutes after the free allowance.)
4. Do not commit certificates, provisioning profiles, `.p8` API keys or `.xcodeproj`/`xcuserdata` (`.gitignore` covers the last two).
5. Add a `LICENSE`. The app has no third-party code dependencies. Merriweather (if you bundle it) is SIL OFL: keep its licence next to the font.
6. Tag releases: `git tag v1.0.0 && git push --tags`.
7. Host your privacy policy at a public URL (GitHub Pages works); App Store Connect requires one.

---

# Submitting to the Apple App Store

Re-check Apple's pages when you start; rules change. Known as of Dec 2026: since 28 Apr 2026 uploads must be built with **Xcode 26 or later (iOS 26 SDK)**. Apple Developer Program membership is required (it was US$99 per year when last I knew; confirm on developer.apple.com/programs).

## Before you start
1. Enrol in the Apple Developer Program (individual or organization).
2. Pick a bundle ID you own (e.g. `com.yourname.recitationreader`) and set it in `project.yml`; set `DEVELOPMENT_TEAM` to your Team ID (Xcode > Settings > Accounts, or developer.apple.com > Membership).
3. Optional: add Merriweather `.ttf` files to `RecitationReader/Resources/Fonts/` (see the README there). Fallback is Georgia.
4. Regenerate: `xcodegen generate`, open the project, let Xcode manage signing ("Automatically manage signing").

## App Store Connect setup
1. appstoreconnect.apple.com > Apps > **+ New App**: platform iOS, name "Recitation Reader" (must be unique on the Store; add a subtitle if taken), primary language, the bundle ID, an SKU.
2. **App Information**: category Education or Productivity; privacy policy URL.
3. **App Privacy** (nutrition label): *Data Not Collected*. Audio is analysed on device and never leaves it. The bundle includes `PrivacyInfo.xcprivacy` declaring UserDefaults use (reason CA92.1).
4. **Age rating** questionnaire: answer "none" to all content questions.
5. **Pricing**: Free (or your tier). **Availability**: countries.
6. **Version page**: description, keywords, support URL, screenshots (6.9-inch iPhone set is required; iPad screenshots if you keep iPad support), icon is taken from the build (`AppIcon-1024.png`, opaque, already included; copy also in `store-assets/`).
7. **Export compliance**: already answered in the build (`ITSAppUsesNonExemptEncryption = NO`) because the app uses no encryption.
8. **Review notes**: "No login. Open any PDF/EPUB/TXT file, press Listen, read the highlighted sentence aloud. Microphone is used only on device to detect pauses; nothing is recorded or transmitted." Attach a sample PDF if you like.

## Build and upload
1. In Xcode choose destination **Any iOS Device (arm64)**.
2. Increase the build number (`CURRENT_PROJECT_VERSION` in `project.yml`) for each upload.
3. Product > **Archive**. In the Organizer: **Distribute App > App Store Connect > Upload**.
4. After processing (minutes), the build shows in App Store Connect > TestFlight.

## TestFlight (recommended first)
- Internal testing (up to 100 members of your team) needs no review.
- External testing needs a short Beta App Review and lets you invite by email or public link.
- Collect crashes and feedback in Xcode Organizer.

## Submit for review
Version page > choose the build > **Add for Review** > Submit. Reviews usually take a day or two. Common rejections to avoid: missing privacy policy URL, mic usage text unclear (ours explains the purpose), crashes on first launch (test on a real device with a clean install), placeholder metadata.

## After release
Bump the marketing and build numbers, archive, upload, submit the update.
