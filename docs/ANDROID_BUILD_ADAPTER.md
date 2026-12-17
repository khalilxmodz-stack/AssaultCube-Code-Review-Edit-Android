# Android build adapter contract

The launcher does not contain a code editor. Edit source files with MT Manager,
ZArchiver, or another file manager/editor, then return to the launcher and scan
the selected folder again.

## Expected project folder

Select the folder that contains the AssaultCube source and its game resources.
The scanner looks for common source files and resource directories such as
`packages/`, `config/`, `assets/`, `maps/`, `bot/`, and `mods/`.

A desktop-only `source/src/Makefile` is not enough to produce an Android game.
The source tree must include an Android port/build adapter.

## Build entry point

Provide one of these scripts in the selected project:

- `ac-android-build.sh` at the project root (preferred)
- `android/build.sh`

The launcher stages a private copy of the selected project under its app-private
storage and runs the script there. It never executes the build inside the user's
shared-storage source folder.

The script is launched with `/system/bin/sh` and receives:

| Variable | Value |
| --- | --- |
| `AC_TOOLCHAIN_ROOT` | Private offline toolchain directory |
| `ANDROID_NDK_HOME` | NDK/sysroot directory inside the toolchain |
| `ANDROID_ABI` | `armeabi-v7a` |
| `ANDROID_PLATFORM` | `android-23` |
| `CC` / `CXX` | Local offline Clang binaries |
| `CMAKE` / `NINJA` | Local offline build tools |

The build script must write a signed or debug-installable APK to one of:

- `dist/AssaultCube.apk`
- `dist/assaultcube.apk`
- `app/build/outputs/apk/debug/app-debug.apk`
- `android/app/build/outputs/apk/debug/app-debug.apk`

The launcher copies that APK to its private builds folder. Pressing **Install /
Run Game** opens Android's package installer. Once installed, the launcher can
open the AssaultCube package `net.cubers.assault.AssaultCube`.

## Offline toolchain layout

The app expects the bundled toolchain in its private files directory:

```
files/offline-toolchain/
  bin/clang
  bin/clang++
  bin/cmake
  bin/ninja
  ndk/
    toolchains/llvm/prebuilt/
    sysroot/
```

The ARM32 host compiler package is deliberately a separate deliverable. A
desktop Android NDK compiler executable cannot simply be copied into an APK
and run on an ARM32 Android phone: its host architecture is different. The
offline ARM32 compiler and Android port dependencies must be built and tested
for the actual device ABI before being advertised as available.

## Safety and storage

- The selected folder is accessed through Android's Storage Access Framework.
- Read/write permission is persisted using the folder picker grant.
- Source files are copied to app-private temporary storage for builds.
- Build output and temporary files do not overwrite the original source tree.
- No network permission is requested by the launcher.
