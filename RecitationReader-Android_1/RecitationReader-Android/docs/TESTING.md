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
