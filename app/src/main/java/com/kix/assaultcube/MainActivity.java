package com.kix.assaultcube;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_PROJECT_FOLDER = 4101;
    private static final String PREFS = "launcher_settings";
    private static final String KEY_PROJECT_URI = "project_tree_uri";
    private static final String GAME_PACKAGE = "net.cubers.assault.AssaultCube";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Uri projectUri;
    private ProjectScanner.ScanResult lastScan;
    private TextView projectPath;
    private TextView scanSummary;
    private TextView toolchainStatus;
    private TextView logView;
    private TextView stateLabel;
    private Button scanButton;
    private Button buildButton;
    private Button runButton;
    private BuildManager buildManager;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildManager = new BuildManager(this);
        createInterface();
        restoreProject();
        updateToolchainStatus();
        if (projectUri != null) scanProject();
    }

    private void createInterface() {
        int background = Color.rgb(12, 15, 21);
        int surface = Color.rgb(23, 28, 38);
        int accent = Color.rgb(105, 170, 255);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(background);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(page);

        TextView brand = text("ASSAULTCUBE", 13, Color.rgb(137, 174, 224), true);
        brand.setLetterSpacing(0.18f);
        page.addView(brand);

        TextView title = text("Code Review Launcher", 27, Color.WHITE, true);
        LinearLayout.LayoutParams titleParams = params(-1, -2);
        titleParams.topMargin = dp(7);
        page.addView(title, titleParams);

        TextView subtitle = text("Offline project scanner • Build • Run", 13,
                Color.rgb(157, 167, 184), false);
        LinearLayout.LayoutParams subtitleParams = params(-1, -2);
        subtitleParams.topMargin = dp(5);
        page.addView(subtitle, subtitleParams);

        stateLabel = text("READY", 11, Color.rgb(118, 224, 166), true);
        stateLabel.setPadding(dp(12), dp(8), dp(12), dp(8));
        stateLabel.setBackground(round(Color.rgb(26, 54, 45), 30));
        LinearLayout.LayoutParams stateParams = params(-2, -2);
        stateParams.topMargin = dp(20);
        page.addView(stateLabel, stateParams);

        LinearLayout folderCard = card(surface);
        addSectionTitle(folderCard, "GAME PROJECT");
        projectPath = text("No folder selected", 14, Color.WHITE, true);
        projectPath.setPadding(0, dp(8), 0, dp(12));
        folderCard.addView(projectPath);
        Button chooseButton = button("Select Game Folder", accent, Color.rgb(8, 20, 38));
        chooseButton.setOnClickListener(v -> chooseProjectFolder());
        folderCard.addView(chooseButton);
        page.addView(folderCard, sectionParams());

        LinearLayout scanCard = card(surface);
        addSectionTitle(scanCard, "PROJECT CHECK");
        scanSummary = text("Select your as_game folder to inspect C/C++ source and game assets.", 13,
                Color.rgb(190, 199, 213), false);
        scanSummary.setLineSpacing(dp(4), 1f);
        scanCard.addView(scanSummary);
        scanButton = button("Scan Project", Color.rgb(58, 69, 86), Color.WHITE);
        scanButton.setOnClickListener(v -> scanProject());
        LinearLayout.LayoutParams actionParams = params(-1, dp(48));
        actionParams.topMargin = dp(14);
        scanCard.addView(scanButton, actionParams);
        page.addView(scanCard, sectionParams());

        LinearLayout toolchainCard = card(surface);
        addSectionTitle(toolchainCard, "OFFLINE BUILD TOOLS");
        toolchainStatus = text("", 13, Color.rgb(255, 202, 120), false);
        toolchainStatus.setLineSpacing(dp(4), 1f);
        toolchainCard.addView(toolchainStatus);
        buildButton = button("Build Game", Color.rgb(40, 139, 93), Color.WHITE);
        buildButton.setOnClickListener(v -> buildProject());
        LinearLayout.LayoutParams buildParams = params(-1, dp(50));
        buildParams.topMargin = dp(14);
        toolchainCard.addView(buildButton, buildParams);
        page.addView(toolchainCard, sectionParams());

        LinearLayout runCard = card(surface);
        addSectionTitle(runCard, "GAME");
        TextView runInfo = text("Run starts the installed AssaultCube Android package. If a new APK has been built, Install / Run opens Android's package installer.", 12,
                Color.rgb(157, 167, 184), false);
        runInfo.setLineSpacing(dp(3), 1f);
        runCard.addView(runInfo);
        runButton = button("Install / Run Game", Color.rgb(75, 110, 180), Color.WHITE);
        runButton.setOnClickListener(v -> runGame());
        LinearLayout.LayoutParams runParams = params(-1, dp(50));
        runParams.topMargin = dp(14);
        runCard.addView(runButton, runParams);
        page.addView(runCard, sectionParams());

        LinearLayout logsCard = card(surface);
        addSectionTitle(logsCard, "BUILD LOG");
        logView = text("No build has been started.", 12, Color.rgb(190, 199, 213), false);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setLineSpacing(dp(3), 1f);
        logsCard.addView(logView);
        page.addView(logsCard, sectionParams());

        TextView footer = text("No code editor is included. Edit source files with MT Manager or ZArchiver, then scan and rebuild here.", 11,
                Color.rgb(117, 128, 146), false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(12), dp(8), dp(12), dp(8));
        page.addView(footer);

        setContentView(scroll);
    }

    private void chooseProjectFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_PROJECT_FOLDER);
        } catch (ActivityNotFoundException error) {
            toast("Android folder picker is not available on this device.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PROJECT_FOLDER || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;

        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (SecurityException ignored) {
            // The current grant can still be used for this session.
        }
        projectUri = uri;
        getPreferences(MODE_PRIVATE).edit().putString(KEY_PROJECT_URI, uri.toString()).apply();
        DocumentFile folder = DocumentFile.fromTreeUri(this, uri);
        projectPath.setText(folder == null ? uri.toString() : folder.getName());
        lastScan = null;
        scanSummary.setText("Folder selected. Scan it to check source files, assets and Android build support.");
        logView.setText("Selected folder: " + uri);
        scanProject();
    }

    private void restoreProject() {
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        String saved = preferences.getString(KEY_PROJECT_URI, null);
        if (saved == null) return;
        projectUri = Uri.parse(saved);
        DocumentFile folder = DocumentFile.fromTreeUri(this, projectUri);
        if (folder == null || !folder.exists()) {
            projectUri = null;
            preferences.edit().remove(KEY_PROJECT_URI).apply();
            return;
        }
        projectPath.setText(folder.getName() == null ? saved : folder.getName());
    }

    private void scanProject() {
        if (projectUri == null) {
            toast("Select the game folder first.");
            return;
        }
        setBusy(true, "SCANNING");
        scanButton.setEnabled(false);
        worker.execute(() -> {
            ProjectScanner.ScanResult result = ProjectScanner.scan(this, projectUri);
            runOnUiThread(() -> {
                lastScan = result;
                scanButton.setEnabled(true);
                setBusy(false, result.valid ? "PROJECT READY" : "CHECK PROJECT");
                scanSummary.setText(formatScanResult(result));
                projectPath.setText(result.rootName);
                logView.setText(result.warnings.isEmpty()
                        ? "Project scan completed without warnings."
                        : joinLines(result.warnings));
            });
        });
    }

    private void buildProject() {
        if (projectUri == null || lastScan == null) {
            toast("Select and scan the game folder first.");
            return;
        }
        setBusy(true, "BUILDING");
        buildButton.setEnabled(false);
        logView.setText("Preparing offline build...\nThe selected source folder will not be modified.");
        Uri uri = projectUri;
        ProjectScanner.ScanResult scan = lastScan;
        worker.execute(() -> {
            BuildManager.BuildResult result = buildManager.build(uri, scan);
            runOnUiThread(() -> {
                buildButton.setEnabled(true);
                setBusy(false, result.success ? "BUILD SUCCESS" : "BUILD BLOCKED");
                logView.setText(result.message);
                if (result.success) {
                    toast("APK built successfully.");
                } else {
                    toast("Build could not start or failed. See Build Log.");
                }
            });
        });
    }

    private void runGame() {
        File apk = buildManager.latestApk();
        if (apk != null) {
            try {
                if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                    Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(settings);
                    toast("Allow installs from this app, then press Install / Run again.");
                    return;
                }
                Uri apkUri = FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider", apk);
                Intent install = new Intent(Intent.ACTION_VIEW);
                install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(install);
                return;
            } catch (Exception error) {
                logView.setText("Could not open APK installer: " + error.getMessage());
                return;
            }
        }

        Intent launch = getPackageManager().getLaunchIntentForPackage(GAME_PACKAGE);
        if (launch != null) {
            startActivity(launch);
        } else {
            toast("No built APK or installed AssaultCube Android game was found.");
        }
    }

    private void updateToolchainStatus() {
        toolchainStatus.setText(buildManager.toolchainStatus()
                + "\nExpected target: armeabi-v7a (Android 6.0+)."
                + "\nBuilds are local; the app does not download source or tools.");
    }

    private String formatScanResult(ProjectScanner.ScanResult result) {
        if (!result.error.isEmpty()) return result.error;
        StringBuilder text = new StringBuilder();
        text.append(result.sourceFiles).append(" C/C++ source/header files found\n");
        text.append(result.assetDirectories.size()).append(" asset folders found\n");
        text.append(result.buildFiles.size()).append(" Android build adapter files found\n");
        text.append(result.entriesVisited).append(" filesystem entries inspected");
        if (result.hasAndroidBuildRecipe) {
            text.append("\nAndroid build recipe detected.");
        } else {
            text.append("\nAndroid port/build recipe is missing.");
        }
        return text.toString();
    }

    private String joinLines(java.util.List<String> lines) {
        StringBuilder value = new StringBuilder();
        for (String line : lines) value.append("• ").append(line).append('\n');
        return value.toString();
    }

    private void setBusy(boolean busy, String label) {
        stateLabel.setText(label);
        scanButton.setEnabled(!busy);
        buildButton.setEnabled(!busy);
        runButton.setEnabled(!busy);
    }

    private LinearLayout card(int color) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(15), dp(16), dp(16));
        layout.setBackground(round(color, 18));
        return layout;
    }

    private void addSectionTitle(LinearLayout parent, String value) {
        TextView title = text(value, 11, Color.rgb(137, 174, 224), true);
        title.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams params = params(-1, -2);
        params.bottomMargin = dp(10);
        parent.addView(title, params);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String label, int background, int foreground) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTextColor(foreground);
        button.setBackground(round(background, 12));
        return button;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout.LayoutParams sectionParams() {
        LinearLayout.LayoutParams params = params(-1, -2);
        params.topMargin = dp(14);
        return params;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
