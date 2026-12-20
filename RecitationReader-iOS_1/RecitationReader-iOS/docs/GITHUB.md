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
