# AssaultCube Code Review Edit Android

Android launcher for a user-provided AssaultCube source/assets folder.

**No editor is included.** Edit `.c`, `.cpp`, and header files in MT Manager,
ZArchiver, or another editor. Return to this app, select/scan the folder, build,
and install/run the resulting Android APK.

## Current first milestone

- Android folder picker with persisted Storage Access Framework access.
- C/C++ source and game-resource folder scanner.
- Android build-adapter detection.
- Dark launcher UI with build log and run/install entry point.
- Build staging is designed to use a private copy, not modify the selected folder.
- Android CI workflow builds the launcher APK and runs JVM unit tests.

## Important status

This first milestone is a **launcher/scanner foundation**, not a completed
AssaultCube Android port. It does not yet include the ARM32 on-device Clang/NDK
toolchain package, nor the Android SDL2/OpenGL ES game port. Therefore the
Build button reports the missing toolchain instead of pretending that a
desktop-only AssaultCube source tree can be compiled on the phone.

The original AssaultCube source requires platform-specific dependencies and
Android integration. A community Android port has used SDL2 and gl4es; its
published setup currently targets arm64-v8a, while this project is being
prepared for armeabi-v7a devices.

## Folder selection

Choose the folder corresponding to:

```
/storage/emulated/0/Elumated/as_game/
```

Android may display it through the system folder picker instead of exposing
the absolute path. Grant access to the folder itself. The app remembers that
grant after restart.

## Build the launcher APK

Use Android Studio with JDK 17 and Android SDK 35, or run:

```bash
gradle assembleDebug testDebugUnitTest
```

The debug APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Documentation

See [Android build adapter contract](docs/ANDROID_BUILD_ADAPTER.md).

## Upstream project

- AssaultCube source: https://github.com/assaultcube/AC
- Android port research reference: https://github.com/SarahRoseLives/AssaultCubeAndroid
