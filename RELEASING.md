# Releasing

1. Bump `versionCode` and `versionName` in `app/build.gradle`, update `CHANGELOG.md`.
2. Keep one release keystore (never in the repo) and export its location and passwords:

   ```bash
   export WALLWAKE_KEYSTORE=/path/to/wallwake-release.jks
   export WALLWAKE_KEYSTORE_PASSWORD=...
   export WALLWAKE_KEY_ALIAS=wallwake
   ./gradlew assembleRelease
   ```

3. `app/build/outputs/apk/release/app-release.apk` is signed. Rename it `wallwake-<version>.apk` and attach it to
   a GitHub release (`gh release create v<version> wallwake-<version>.apk --notes-file ...`).

Every release must be signed with the same key: Android refuses to update an app signed with a different key.
Back the keystore up somewhere safe; losing it means users must uninstall and reinstall.
