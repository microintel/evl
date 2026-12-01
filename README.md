# EVL · English Vocabulary Learning — Android (Kotlin)

Native Android port of the EVL web app. All features are kept: 180 lists × 20 words, flashcards / quiz / spelling / mixed study,
Leitner spaced-repetition review, Reels (random + serial with resume), 60-second challenge, day-by-day vocabulary test,
printable worksheet PDF, word family sheet, XP / levels / badges / streak freeze / daily chest / confetti / sounds,
progress charts, White and Black themes, and JSON backup (same format as the web app, so backups are interchangeable).

## Stack
- **Kotlin** + Jetpack Compose (Material 3 only for the theme shell; every component is custom to match the web design)
- **SQLite** (`SQLiteOpenHelper`) — `evl.db`: `words`, `daily`, `meta`, `defs` (mirrors the four IndexedDB stores).
  The 8,209-word dictionary (`lexicon.json`) is shipped as a read-only SQLite file `assets/lexicon.db` (copied on first launch).
- **Bootstrap Icons** — all icons are Bootstrap Icons vector drawables (`res/drawable/bi_*.xml`).
- Network: dictionaryapi.dev (audio + extra examples), cached in SQLite.

## Build
Open the `EVL-Android` folder in Android Studio (Koala or newer, JDK 17). Let it sync (it creates the Gradle wrapper), then Run.
Min SDK 26, target SDK 34.

## Release APK
`./gradlew assembleRelease` (or Build > Build APK(s) in Android Studio, variant **release**) → `app/build/outputs/apk/release/app-release.apk`.
It is signed automatically (debug key by default). For your own key, create `keystore.properties` next to `settings.gradle.kts`:
```
storeFile=my-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```
Keep using the same key for every update, otherwise Android will refuse to update over an older install.

## Website / APK download (GitHub Pages)
The `docs/` folder is the project website. To publish it:
1. Rename your latest release APK to `EVL.apk` and put it in `docs/` (replace the old one for each new version).
2. Push to GitHub.
3. Repo **Settings → Pages → Source: Deploy from a branch → Branch: `main`, folder `/docs`**.
4. The site is live at `https://<your-username>.github.io/<repo-name>/` and the *Download APK* button serves `docs/EVL.apk`.
