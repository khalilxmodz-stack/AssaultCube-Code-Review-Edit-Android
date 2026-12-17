package com.kix.assaultcube;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Inspects a user-selected source folder without changing any of its files. */
final class ProjectScanner {
    private static final int MAX_DEPTH = 14;
    private static final int MAX_ENTRIES = 30000;

    private static final Set<String> SOURCE_EXTENSIONS = new HashSet<>();
    private static final Set<String> ASSET_DIRS = new HashSet<>();

    static {
        SOURCE_EXTENSIONS.add(".c");
        SOURCE_EXTENSIONS.add(".cc");
        SOURCE_EXTENSIONS.add(".cpp");
        SOURCE_EXTENSIONS.add(".cxx");
        SOURCE_EXTENSIONS.add(".h");
        SOURCE_EXTENSIONS.add(".hh");
        SOURCE_EXTENSIONS.add(".hpp");
        SOURCE_EXTENSIONS.add(".hxx");

        ASSET_DIRS.add("packages");
        ASSET_DIRS.add("config");
        ASSET_DIRS.add("assets");
        ASSET_DIRS.add("maps");
        ASSET_DIRS.add("bot");
        ASSET_DIRS.add("mods");
    }

    private ProjectScanner() { }

    static ScanResult scan(Context context, Uri treeUri) {
        DocumentFile root = DocumentFile.fromTreeUri(context, treeUri);
        if (root == null || !root.exists() || !root.isDirectory()) {
            return ScanResult.error("The selected folder is not accessible.");
        }

        ScanResult result = new ScanResult();
        result.rootName = root.getName() == null ? "Game project" : root.getName();

        ArrayDeque<Entry> pending = new ArrayDeque<>();
        pending.add(new Entry(root, "", 0));
        int visited = 0;

        while (!pending.isEmpty() && visited < MAX_ENTRIES) {
            Entry current = pending.removeFirst();
            visited++;

            DocumentFile[] children;
            try {
                children = current.file.listFiles();
            } catch (SecurityException error) {
                result.warnings.add("Some folders could not be read: " + current.path);
                continue;
            }

            for (DocumentFile child : children) {
                if (child == null || child.getName() == null) continue;
                String relative = current.path.isEmpty()
                        ? child.getName()
                        : current.path + "/" + child.getName();

                if (child.isDirectory()) {
                    String name = child.getName().toLowerCase(Locale.ROOT);
                    if (ASSET_DIRS.contains(name)) {
                        result.assetDirectories.add(relative);
                    }
                    if (current.depth < MAX_DEPTH) {
                        pending.addLast(new Entry(child, relative, current.depth + 1));
                    }
                } else if (child.isFile()) {
                    String lower = child.getName().toLowerCase(Locale.ROOT);
                    if (isSourceFileName(lower)) {
                        result.sourceFiles++;
                    }
                    if (isBuildFile(relative)) {
                        result.buildFiles.add(relative);
                    }
                    if (lower.endsWith(".apk")) {
                        result.apkFiles.add(relative);
                    }
                }
            }
        }

        result.entriesVisited = visited;
        result.truncated = !pending.isEmpty() || visited >= MAX_ENTRIES;
        result.hasSource = result.sourceFiles > 0;
        result.hasAssets = !result.assetDirectories.isEmpty();
        result.hasAndroidBuildRecipe = result.buildFiles.contains("ac-android-build.sh")
                || result.buildFiles.contains("android/build.sh")
                || result.buildFiles.contains("android/CMakeLists.txt");
        result.valid = result.hasSource;

        if (!result.hasSource) {
            result.warnings.add("No C/C++ source files were found in the selected folder.");
        }
        if (!result.hasAssets) {
            result.warnings.add("No familiar game asset folders were found (packages, config, assets, maps, bot, mods).");
        }
        if (!result.hasAndroidBuildRecipe) {
            result.warnings.add("No Android build adapter was found. A desktop Makefile alone is not an Android port.");
        }
        if (result.truncated) {
            result.warnings.add("The scan reached its safety limit; some files may not be listed.");
        }
        return result;
    }

    static boolean isSourceFileName(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (String extension : SOURCE_EXTENSIONS) {
            if (lower.endsWith(extension)) return true;
        }
        return false;
    }

    private static boolean isBuildFile(String path) {
        String normalized = path.replace('\\', '/');
        return normalized.equals("ac-android-build.sh")
                || normalized.equals("android/build.sh")
                || normalized.equals("android/CMakeLists.txt");
    }

    static final class ScanResult {
        boolean valid;
        boolean hasSource;
        boolean hasAssets;
        boolean hasAndroidBuildRecipe;
        boolean truncated;
        String rootName = "";
        String error = "";
        int sourceFiles;
        int entriesVisited;
        final List<String> assetDirectories = new ArrayList<>();
        final List<String> buildFiles = new ArrayList<>();
        final List<String> apkFiles = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();

        static ScanResult error(String message) {
            ScanResult result = new ScanResult();
            result.error = message;
            result.warnings.add(message);
            return result;
        }
    }

    private static final class Entry {
        final DocumentFile file;
        final String path;
        final int depth;

        Entry(DocumentFile file, String path, int depth) {
            this.file = file;
            this.path = path;
            this.depth = depth;
        }
    }
}
