package com.termux.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class ClimManager {

    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private final Activity activity;
    private WebView webView;
    private Button returnToUiBtn;

    public ClimManager(Activity activity) {
        this.activity = activity;
    }

    public void attach() {
        setupBackendFiles();
        setupUiOverlay();
    }

    private void setupBackendFiles() {
        try {
            File homeDir = new File(TERMUX_HOME);
            if (!homeDir.exists()) homeDir.mkdirs();

            File backendDir = new File(homeDir, "clim-backend");
            if (!backendDir.exists()) backendDir.mkdirs();

            copyAsset("backend/setup.sh", new File(backendDir, "setup.sh"));
            copyAsset("backend/bridge.js", new File(backendDir, "bridge.js"));

            new File(backendDir, "setup.sh").setExecutable(true);

            // Terminal açılanda setup.sh avtomatik arxa planda işə düşsün
            File bashrc = new File(homeDir, ".bashrc");
            String autoStartCmd = "\n# Gemini CLIM Auto-Start\n" +
                    "if ! pgrep -f \"clim-backend/bridge.js\" > /dev/null; then\n" +
                    "  bash \"$HOME/clim-backend/setup.sh\" > \"$HOME/clim-backend/clim.log\" 2>&1 &\n" +
                    "fi\n";

            String existing = "";
            if (bashrc.exists()) {
                byte[] bytes = new byte[(int) bashrc.length()];
                try (InputStream is = new java.io.FileInputStream(bashrc)) {
                    is.read(bytes);
                }
                existing = new String(bytes, StandardCharsets.UTF_8);
            }

            if (!existing.contains("Gemini CLIM Auto-Start")) {
                try (FileOutputStream fos = new FileOutputStream(bashrc, true)) {
                    fos.write(autoStartCmd.getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void copyAsset(String assetPath, File outFile) throws IOException {
        AssetManager assets = activity.getAssets();
        try (InputStream in = assets.open(assetPath);
             OutputStream out = new FileOutputStream(outFile)) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupUiOverlay() {
        ViewGroup root = activity.findViewById(android.R.id.content);

        // 1. Tam ekran WebView (Çat UI)
        webView = new WebView(activity);
        webView.setBackgroundColor(Color.parseColor("#0F1117"));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);

        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/ui/index.html");

        FrameLayout.LayoutParams webParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(webView, webParams);

        // 2. Terminala keçəndə geri qayıtmaq üçün kiçik düymə
        returnToUiBtn = new Button(activity);
        returnToUiBtn.setText("CLIM UI");
        returnToUiBtn.setTextColor(Color.WHITE);
        returnToUiBtn.setBackgroundColor(Color.parseColor("#2563EB"));
        returnToUiBtn.setVisibility(View.GONE);
        returnToUiBtn.setOnClickListener(v -> showUi());

        FrameLayout.LayoutParams btnParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        btnParams.gravity = Gravity.TOP | Gravity.END;
        btnParams.setMargins(0, 80, 24, 0);
        root.addView(returnToUiBtn, btnParams);
    }

    public void showTerminal() {
        activity.runOnUiThread(() -> {
            if (webView != null) webView.setVisibility(View.GONE);
            if (returnToUiBtn != null) returnToUiBtn.setVisibility(View.VISIBLE);
        });
    }

    public void showUi() {
        activity.runOnUiThread(() -> {
            if (webView != null) webView.setVisibility(View.VISIBLE);
            if (returnToUiBtn != null) returnToUiBtn.setVisibility(View.GONE);
        });
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void toggleTerminal() {
            showTerminal();
        }
    }
}
