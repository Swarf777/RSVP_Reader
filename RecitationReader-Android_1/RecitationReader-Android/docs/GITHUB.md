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
