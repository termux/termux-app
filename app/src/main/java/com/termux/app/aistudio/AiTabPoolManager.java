package com.termux.app.aistudio;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import com.termux.app.TermuxActivity;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mengelola kolam WebView Multi-AI (Gemini, DeepSeek, Claude, ChatGPT) di balik layar:
 * - Login web resmi via Chrome Android UA spoofing + CookieManager permanen.
 * - Auto-Sleep 3-tingkat: hanya 1 AI yang bangun saat giliran kerja agar RAM tetap < 1 GB.
 */
public class AiTabPoolManager {

    public static final String TAB_GEMINI = "gemini";
    public static final String TAB_DEEPSEEK = "deepseek";
    public static final String TAB_CLAUDE = "claude";
    public static final String TAB_CHATGPT = "chatgpt";

    private static final String CHROME_ANDROID_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36";

    private static final long DEEP_SLEEP_IDLE_MS = 90_000L;
    private static final long SWEEP_INTERVAL_MS = 35_000L;

    public interface OnPageReadyAction {
        void onReady(WebView webView);
    }

    private final TermuxActivity mActivity;
    private final FrameLayout mContainer;
    private final Object mJsBridge;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private final Map<String, String> mDefaultUrls = new LinkedHashMap<>();
    private final Map<String, WebView> mWebViews = new HashMap<>();
    private final Map<String, String> mSavedUrls = new HashMap<>();
    private final Map<String, Boolean> mSleeping = new HashMap<>();
    private final Map<String, Boolean> mPageLoaded = new HashMap<>();
    private final Map<String, Long> mLastActive = new HashMap<>();
    private final Map<String, OnPageReadyAction> mPendingActions = new HashMap<>();

    private String mActiveTab = TAB_GEMINI;

    private final Runnable mSleepSweeper = new Runnable() {
        @Override
        public void run() {
            putInactiveTabsToSleep(false);
            mHandler.postDelayed(this, SWEEP_INTERVAL_MS);
        }
    };

    public AiTabPoolManager(TermuxActivity activity, FrameLayout container, Object jsBridge) {
        this.mActivity = activity;
        this.mContainer = container;
        this.mJsBridge = jsBridge;

        mDefaultUrls.put(TAB_GEMINI, "https://gemini.google.com/app");
        mDefaultUrls.put(TAB_DEEPSEEK, "https://chat.deepseek.com/");
        mDefaultUrls.put(TAB_CLAUDE, "https://claude.ai/");
        mDefaultUrls.put(TAB_CHATGPT, "https://chatgpt.com/");

        CookieManager.getInstance().setAcceptCookie(true);
        mHandler.postDelayed(mSleepSweeper, SWEEP_INTERVAL_MS);
    }

    public String getActiveTab() {
        return mActiveTab;
    }

    public static String getDisplayName(String tabKey) {
        if (TAB_GEMINI.equals(tabKey)) return "Gemini";
        if (TAB_DEEPSEEK.equals(tabKey)) return "DeepSeek";
        if (TAB_CLAUDE.equals(tabKey)) return "Claude";
        if (TAB_CHATGPT.equals(tabKey)) return "ChatGPT";
        return tabKey;
    }

    public static String getAccentColor(String tabKey) {
        if (TAB_GEMINI.equals(tabKey)) return "#4FD1C5";
        if (TAB_DEEPSEEK.equals(tabKey)) return "#63B3ED";
        if (TAB_CLAUDE.equals(tabKey)) return "#F6AD55";
        if (TAB_CHATGPT.equals(tabKey)) return "#68D391";
        return "#A0AEC0";
    }

    public void wakeAndRun(final String tabKey, boolean sleepOthersImmediately, final OnPageReadyAction action) {
        if (!mDefaultUrls.containsKey(tabKey)) return;

        for (Map.Entry<String, WebView> entry : mWebViews.entrySet()) {
            String key = entry.getKey();
            if (key.equals(tabKey)) continue;
            WebView other = entry.getValue();
            if (sleepOthersImmediately) {
                deepSleepTab(key, other);
            } else {
                other.onPause();
                other.setVisibility(View.GONE);
                mLastActive.put(key, System.currentTimeMillis());
            }
        }

        mActiveTab = tabKey;
        mLastActive.put(tabKey, System.currentTimeMillis());

        WebView wv = mWebViews.get(tabKey);
        if (wv == null) {
            wv = createWebView(tabKey);
            mWebViews.put(tabKey, wv);
            mContainer.addView(wv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ));
            mPageLoaded.put(tabKey, false);
            if (action != null) mPendingActions.put(tabKey, action);
            wv.loadUrl(mDefaultUrls.get(tabKey));
            return;
        }

        wv.setVisibility(View.VISIBLE);
        wv.onResume();

        if (Boolean.TRUE.equals(mSleeping.get(tabKey))) {
            mSleeping.put(tabKey, false);
            mPageLoaded.put(tabKey, false);
            if (action != null) mPendingActions.put(tabKey, action);
            String url = mSavedUrls.get(tabKey);
            wv.loadUrl(url != null ? url : mDefaultUrls.get(tabKey));
            return;
        }

        if (Boolean.TRUE.equals(mPageLoaded.get(tabKey))) {
            if (action != null) action.onReady(wv);
        } else if (action != null) {
            mPendingActions.put(tabKey, action);
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private WebView createWebView(final String tabKey) {
        WebView wv = new WebView(mActivity);
        wv.setBackgroundColor(Color.parseColor("#0D1117"));

        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(CHROME_ANDROID_UA);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
        wv.addJavascriptInterface(mJsBridge, "TermuxAIBridge");

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url == null || "about:blank".equals(url)) return;

                mSavedUrls.put(tabKey, url);
                mPageLoaded.put(tabKey, true);
                CookieManager.getInstance().flush();

                view.evaluateJavascript(AiDomScriptRegistry.getObserverBootstrapJs(tabKey), null);

                final OnPageReadyAction pending = mPendingActions.remove(tabKey);
                if (pending != null) {
                    mHandler.postDelayed(() -> pending.onReady(view), 1200);
                }
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView tmp = new WebView(mActivity);
                tmp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        view.loadUrl(req.getUrl().toString());
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }
        });

        mSleeping.put(tabKey, false);
        return wv;
    }

    public void stopActiveGeneration() {
        WebView wv = mWebViews.get(mActiveTab);
        if (wv != null) {
            wv.evaluateJavascript(AiDomScriptRegistry.getStopGenerationJs(), null);
        }
    }

    public void scanModelsInActiveTab() {
        WebView wv = mWebViews.get(mActiveTab);
        if (wv != null && Boolean.TRUE.equals(mPageLoaded.get(mActiveTab))) {
            wv.evaluateJavascript(AiDomScriptRegistry.getModelScannerJs(mActiveTab), null);
        }
    }

    public void putInactiveTabsToSleep(boolean forceImmediate) {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, WebView> entry : mWebViews.entrySet()) {
            String key = entry.getKey();
            if (key.equals(mActiveTab)) continue;
            if (Boolean.TRUE.equals(mSleeping.get(key))) continue;

            Long last = mLastActive.get(key);
            boolean expired = (last != null && (now - last) >= DEEP_SLEEP_IDLE_MS);
            if (forceImmediate || expired) {
                deepSleepTab(key, entry.getValue());
            }
        }
    }

    private void deepSleepTab(String key, WebView wv) {
        if (wv == null || Boolean.TRUE.equals(mSleeping.get(key))) return;
        String current = wv.getUrl();
        if (current != null && !"about:blank".equals(current)) {
            mSavedUrls.put(key, current);
        }
        wv.stopLoading();
        wv.loadUrl("about:blank");
        wv.clearHistory();
        wv.onPause();
        wv.setVisibility(View.GONE);
        mSleeping.put(key, true);
        mPageLoaded.put(key, false);
    }

    public boolean canActiveGoBack() {
        WebView wv = mWebViews.get(mActiveTab);
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
            return true;
        }
        return false;
    }

    public void onResume() {
        WebView wv = mWebViews.get(mActiveTab);
        if (wv != null) wv.onResume();
    }

    public void onStop() {
        CookieManager.getInstance().flush();
        putInactiveTabsToSleep(true);
    }

    public void onTrimMemory() {
        putInactiveTabsToSleep(true);
    }

    public void onDestroy() {
        mHandler.removeCallbacks(mSleepSweeper);
        mPendingActions.clear();
        for (WebView wv : mWebViews.values()) {
            if (wv != null) {
                wv.removeJavascriptInterface("TermuxAIBridge");
                wv.stopLoading();
                wv.destroy();
            }
        }
        mWebViews.clear();
    }
}
