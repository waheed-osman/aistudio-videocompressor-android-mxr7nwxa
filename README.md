# Masar Smart File Organizer — Android APK Edition

Native Android edition built with **Kotlin + Jetpack Compose + Material 3**, mirroring the full safety architecture of the Windows desktop edition:

- Bilingual **Arabic (RTL)** / **English (LTR)** and **Dark / Light** theme toggle
- Phone storage & folder scanning (`Download`, `DCIM`, `Pictures`, `Documents`, `Movies`, `Music`, or custom folder picker) with protected exclusions (`Android/data`, `Android/obb`, `.thumbnails`, `.MasarTrash`)
- Coroutine background scanning with **Pause / Resume / Cancel**
- Two-stage exact byte size + **SHA-256** duplicate detection & Keep Rules
- Native `BitmapFactory` resolution + **Laplacian variance** blur detection
- **Dry-Run Mode ON by default**, safe `.MasarTrash` folder deletion default, **Zero Unapproved Actions** approval queue, and Move **Undo / Rollback**

## Building the APK on GitHub Actions

Push this repository to GitHub and open the **Actions** tab. The workflow **Build Masar Android APK** (`.github/workflows/build-android.yml`) will automatically:
1. Run `gradle testDebugUnitTest`
2. Build `app-debug.apk` with `gradle assembleDebug`
3. Upload **`MasarFileOrganizer-Android-APK`** in the workflow **Artifacts** section for direct installation on your Android phone.
