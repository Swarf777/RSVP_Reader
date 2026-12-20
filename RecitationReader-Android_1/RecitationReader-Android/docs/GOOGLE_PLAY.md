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
