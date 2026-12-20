# Adding the Merriweather font

The sentence display is designed for Merriweather, but the font file is not included in this project
(it is not part of Android). It is free to use and to ship inside an app (SIL Open Font License 1.1).

1. Download Merriweather from Google Fonts: https://fonts.google.com/specimen/Merriweather
   (press "Get font" > "Download all"), or from https://github.com/SorkinType/Merriweather.
2. From the download, take the regular weight (`Merriweather-Regular.ttf`, or the variable font file
   `Merriweather[opsz,wdth,wght].ttf`).
3. Copy it into `app/src/main/res/font/` and name it exactly `merriweather.ttf`
   (create the `font` folder if it does not exist; Android resource names must be lower case).
4. Rebuild. The sentence display then uses Merriweather and the empty-state note about the fallback disappears.
   Settings > about line says which font is in use.

If you publish the app, also keep a copy of the font's licence (OFL.txt from the download) in your repository.
