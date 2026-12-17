package com.kix.assaultcube;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Offline build adapter.
 *
 * The project owns its Android port build script. This app stages a private copy
 * before executing it, so generated files never overwrite the selected source tree.
 */
final class BuildManager {
    private static final long BUILD_TIMEOUT_MINUTES = 30;
    private final Context context;

    BuildManager(Context context) {
        this.context = context.getApplicationContext();
    }

    String toolchainStatus() {
        File root = new File(context.getFilesDir(), "offline-toolchain");
        File clang = new File(root, "bin/clang++");
        File cmake = new File(root, "bin/cmake");
        File ninja = new File(root, "bin/ninja");
        File sysroot = new File(root, "ndk/toolchains/llvm/prebuilt");

        if (!clang.isFile() || !cmake.isFile() || !ninja.isFile() || !sysroot.isDirectory()) {
            return "Offline ARM toolchain: not installed in this build";
        }
        return "Offline toolchain: detected";
    }

    BuildResult build(Uri projectTree, ProjectScanner.ScanResult scan) {
        if (projectTree == null || scan == null || !scan.valid) {
            return BuildResult.failure("Choose a folder containing the game's C/C++ source first.");
        }
        if (!scan.hasAndroidBuildRecipe) {
            return BuildResult.failure(
                    "This folder has no Android build adapter. Add ac-android-build.sh or android/build.sh. " +
                    "The original desktop Makefile cannot be run as an Android build by itself.");
        }

        File toolchain = new File(context.getFilesDir(), "offline-toolchain");
        File clang = new File(toolchain, "bin/clang++");
        File cmake = new File(toolchain, "bin/cmake");
        File ninja = new File(toolchain, "bin/ninja");
        File sysroot = new File(toolchain, "ndk/toolchains/llvm/prebuilt");
        if (!clang.isFile() || !cmake.isFile() || !ninja.isFile() || !sysroot.isDirectory()) {
            return BuildResult.failure(
                    "The offline ARM32 compiler package is not included yet. " +
                    "No source files were changed and no network connection was used. " +
                    "The launcher and project scanner are ready; the ARM32 Clang/NDK runtime still needs to be bundled and tested.");
        }

        File workspace = new File(context.getFilesDir(), "work/assaultcube-project");
        deleteRecursively(workspace);
        if (!workspace.mkdirs() && !workspace.isDirectory()) {
            return BuildResult.failure("Could not create the private build workspace.");
        }

        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, projectTree);
            if (root == null || !copyTree(root, workspace)) {
                return BuildResult.failure("Could not copy the selected project into the private build workspace.");
            }

            File script = new File(workspace, "ac-android-build.sh");
            if (!script.isFile()) script = new File(workspace, "android/build.sh");
            if (!script.isFile()) {
                return BuildResult.failure("The Android build script disappeared from the copied project.");
            }

            File tempDir = new File(context.getCacheDir(), "build-tmp");
            if (!tempDir.exists() && !tempDir.mkdirs()) {
                return BuildResult.failure("Could not create the temporary build directory.");
            }
            File logFile = new File(workspace, "launcher-build.log");
            ProcessBuilder builder = new ProcessBuilder("/system/bin/sh", script.getAbsolutePath());
            builder.directory(workspace);
            builder.redirectErrorStream(true);
            builder.redirectOutput(logFile);
            builder.environment().put("AC_TOOLCHAIN_ROOT", toolchain.getAbsolutePath());
            builder.environment().put("ANDROID_NDK_HOME", new File(toolchain, "ndk").getAbsolutePath());
            builder.environment().put("ANDROID_ABI", "armeabi-v7a");
            builder.environment().put("ANDROID_PLATFORM", "android-23");
            builder.environment().put("CC", new File(toolchain, "bin/clang").getAbsolutePath());
            builder.environment().put("CXX", clang.getAbsolutePath());
            builder.environment().put("CMAKE", cmake.getAbsolutePath());
            builder.environment().put("NINJA", ninja.getAbsolutePath());
            String oldPath = builder.environment().get("PATH");
            builder.environment().put("PATH", new File(toolchain, "bin").getAbsolutePath()
                    + (oldPath == null ? "" : ":" + oldPath));
            builder.environment().put("TMPDIR", tempDir.getAbsolutePath());

            Process process = builder.start();
            boolean finished = process.waitFor(BUILD_TIMEOUT_MINUTES, TimeUnit.MINUTES);
            String log = readLog(logFile);
            if (!finished) {
                process.destroyForcibly();
                return BuildResult.failure("Build timed out after " + BUILD_TIMEOUT_MINUTES + " minutes.\n" + log);
            }
            if (process.exitValue() != 0) {
                return BuildResult.failure("Build failed (exit " + process.exitValue() + ").\n" + log);
            }

            File apk = locateApk(workspace);
            if (apk == null) {
                return BuildResult.failure("The build script completed but did not create a supported APK output.\n" + log);
            }
            File outputDir = new File(context.getFilesDir(), "builds");
            if (!outputDir.exists() && !outputDir.mkdirs()) {
                return BuildResult.failure("Could not create the APK output folder.\n" + log);
            }
            File savedApk = new File(outputDir, "AssaultCube.apk");
            copyFile(apk, savedApk);
            return BuildResult.success(savedApk, log);
        } catch (Exception error) {
            return BuildResult.failure("Build error: " + error.getClass().getSimpleName()
                    + ": " + error.getMessage());
        }
    }

    File latestApk() {
        File apk = new File(context.getFilesDir(), "builds/AssaultCube.apk");
        return apk.isFile() && apk.length() > 0 ? apk : null;
    }

    private static File locateApk(File workspace) {
        File[] candidates = {
                new File(workspace, "dist/AssaultCube.apk"),
                new File(workspace, "dist/assaultcube.apk"),
                new File(workspace, "app/build/outputs/apk/debug/app-debug.apk"),
                new File(workspace, "android/app/build/outputs/apk/debug/app-debug.apk")
        };
        for (File candidate : candidates) {
            if (candidate.isFile() && candidate.length() > 0) return candidate;
        }
        return null;
    }

    private boolean copyTree(DocumentFile source, File destination) throws Exception {
        if (source.isDirectory()) {
            if (!destination.exists() && !destination.mkdirs()) return false;
            DocumentFile[] children = source.listFiles();
            for (DocumentFile child : children) {
                if (child == null || child.getName() == null) continue;
                File target = new File(destination, child.getName());
                if (!copyTree(child, target)) return false;
            }
            return true;
        }
        if (!source.isFile()) return true;
        InputStream opened = context.getContentResolver().openInputStream(source.getUri());
        if (opened == null) return false;
        try (InputStream input = opened; OutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        return true;
    }

    private static String readLog(File file) {
        if (!file.isFile()) return "(No build output was produced.)";
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (output.length() < 30000) output.append(line).append('\n');
            }
        } catch (Exception error) {
            return "Could not read build log: " + error.getMessage();
        }
        return output.toString();
    }

    private static void copyFile(File source, File destination) throws Exception {
        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    static final class BuildResult {
        final boolean success;
        final String message;
        final File apk;

        private BuildResult(boolean success, String message, File apk) {
            this.success = success;
            this.message = message;
            this.apk = apk;
        }

        static BuildResult success(File apk, String log) {
            return new BuildResult(true, "APK built: " + apk.getAbsolutePath() + "\n" + log, apk);
        }

        static BuildResult failure(String message) {
            return new BuildResult(false, message, null);
        }
    }
}
