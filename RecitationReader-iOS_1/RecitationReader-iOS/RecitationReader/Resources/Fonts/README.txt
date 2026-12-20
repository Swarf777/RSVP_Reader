Adding the Merriweather font
============================

The sentence display is designed for Merriweather, but the font file is not included in this project.
It is free to use and to ship inside an app (SIL Open Font License 1.1).

1. Download Merriweather from Google Fonts: https://fonts.google.com/specimen/Merriweather
   (press "Get font" > "Download all"), or from https://github.com/SorkinType/Merriweather.
2. Copy Merriweather-Regular.ttf (or the variable font .ttf) into THIS folder (RecitationReader/Resources/Fonts).
3. Run `xcodegen` again (or drag the file into the Xcode project, with "Copy items" and the app target ticked).
4. Build. The app registers every .ttf/.otf in the bundle at launch, so no Info.plist change is needed.
   Settings shows which font is in use.

Keep a copy of the font's licence (OFL.txt from the download) in your repository.
