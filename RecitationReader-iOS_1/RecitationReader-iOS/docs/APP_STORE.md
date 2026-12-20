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
