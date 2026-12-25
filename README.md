# PocketSpace — Native Android Virtual Space (`NewBlackbox Bcore` + GitHub Actions CI)

Standalone multi-space Android app (**NO Android Work Profile / zero `DevicePolicyManager`**) wired directly to the open-source **`ALEX5402/NewBlackbox`** (`Bcore` + `Dobby` + `xDL`) userspace virtualization engine so you can:

1. **Install Google Play Store / GMS inside a space** (`BlackBoxCore.installGms(userId)`)
2. **Clone apps already installed on your main Android phone** (`BlackBoxCore.installPackageAsUser(packageName, userId)`) — both copies stay completely separate!
3. **Install third-party APK files directly into a space** (`BlackBoxCore.installPackageAsUser(apkFile, userId)`) without installing them onto main Android!
4. **Create multiple isolated spaces** (`userId = 0, 1, 2, ...`) with separate data, storage folders, and optional PIN lock.

---

## Automated GitHub Actions CI → Auto Engine Build & APK

Push this repo to GitHub (`main` or `master`). `.github/workflows/android-ci.yml` automatically:

1. Installs JDK 17, Android SDK 34/35, CMake, and the NDK version required by `NewBlackbox`
2. Runs `scripts/fetch_engine.sh` to clone **`ALEX5402/NewBlackbox`**
3. Compiles `:Bcore:assembleRelease` and copies the `.aar` + `black-reflection` `.jar` into `app/libs/`
4. Runs `gradle :app:lintDebug` (error check), `gradle :app:testDebugUnitTest` (unit tests), and `gradle :app:assembleDebug`
5. Uploads **`PocketSpace-debug-apk`** (and **`NewBlackbox-Bcore-AAR`**) to GitHub Actions **Artifacts**

Download `app-debug.apk` from the latest green workflow run and install it on your phone (Android 8.0+ / API 26+).

---

## Local Build with BlackBox Engine

```bash
bash scripts/fetch_engine.sh
cd engine/NewBlackbox
./gradlew :Bcore:assembleRelease
mkdir -p ../../app/libs
cp Bcore/build/outputs/aar/*.aar ../../app/libs/
cp black-reflection/build/libs/*.jar ../../app/libs/
cd ../..
gradle :app:assembleDebug
```

> **Web preview note:** `src/`, `index.html`, and `package.json` keep the interactive browser preview running cleanly without interfering with Gradle builds.
