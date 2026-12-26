package com.termux.app.aistudio;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import com.termux.R;
import com.termux.app.TermuxActivity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller utama (Facade) yang menghubungkan TermuxActivity dengan seluruh subsistem
 * Termux AI Studio: Unified Chat, Multi-AI WebView Auto-Sleep, Quick-Trigger Bar,
 * Role Router, dan Mission Orchestrator.
 */
public class AiStudioController implements MissionOrchestrator.UiCallback {

    private final TermuxActivity mActivity;
    private final RoleRouterEngine mRouter;
    private final TermuxContextScanner mContextScanner;
    private final UnifiedChatViewManager mChatView;
    private final QuickTriggerBarManager mTriggerBar;
    private final MissionOrchestrator mOrchestrator;
    private final AiTerminalBridge mBridge;
    private final AiTabPoolManager mTabPool;

    private LinearLayout mTopPanel;
    private FrameLayout mTerminalContainer;
    private FrameLayout mWorkspaceStack;
    private ScrollView mChatScroll;
    private LinearLayout mWebTabStrip;
    private EditText mBossInput;
    private TextView mStatusBadge;

    private Button mBtnViewChat;
    private Button mBtnViewWeb;
    private Button mBtnModeSidang;
    private Button mBtnCollapse;

    private final Map<String, Button> mWebTabButtons = new HashMap<>();
    private boolean mShowingWeb = false;
    private boolean mIsCollapsed = false;

    public AiStudioController(TermuxActivity activity) {
        this.mActivity = activity;
        this.mRouter = new RoleRouterEngine(activity);
        this.mContextScanner = new TermuxContextScanner(activity);

        ScrollView chatScroll = activity.findViewById(R.id.aistudio_chat_scroll);
        LinearLayout chatContainer = activity.findViewById(R.id.aistudio_chat_container);
        LinearLayout triggerContainer = activity.findViewById(R.id.aistudio_trigger_container);
        FrameLayout webViewContainer = activity.findViewById(R.id.aistudio_webview_container);

        this.mChatView = new UnifiedChatViewManager(activity, chatScroll, chatContainer);
        this.mTriggerBar = new QuickTriggerBarManager(activity, triggerContainer);
        this.mOrchestrator = new MissionOrchestrator(activity, mRouter, mContextScanner, mChatView, this);
        this.mBridge = new AiTerminalBridge(activity, mOrchestrator);
        this.mTabPool = new AiTabPoolManager(activity, webViewContainer, mBridge);
        this.mOrchestrator.attachEngines(mTabPool, mBridge);

        bindViews();
        updateSidangButtonVisual();
        setWebViewMode(false);
    }

    private void bindViews() {
        mTopPanel = mActivity.findViewById(R.id.aistudio_top_panel);
        mTerminalContainer = mActivity.findViewById(R.id.aistudio_terminal_container);
        mWorkspaceStack = mActivity.findViewById(R.id.aistudio_workspace_stack);
        mChatScroll = mActivity.findViewById(R.id.aistudio_chat_scroll);
        mWebTabStrip = mActivity.findViewById(R.id.aistudio_web_tab_strip);
        mBossInput = mActivity.findViewById(R.id.aistudio_boss_input);
        mStatusBadge = mActivity.findViewById(R.id.aistudio_status_badge);

        mBtnViewChat = mActivity.findViewById(R.id.aistudio_btn_view_chat);
        mBtnViewWeb = mActivity.findViewById(R.id.aistudio_btn_view_web);
        mBtnModeSidang = mActivity.findViewById(R.id.aistudio_btn_mode_sidang);
        mBtnCollapse = mActivity.findViewById(R.id.aistudio_btn_collapse);

        if (mBtnViewChat != null) mBtnViewChat.setOnClickListener(v -> setWebViewMode(false));
        if (mBtnViewWeb != null) mBtnViewWeb.setOnClickListener(v -> {
            setWebViewMode(true);
            mTabPool.wakeAndRun(mTabPool.getActiveTab(), false, null);
        });

        if (mBtnModeSidang != null) {
            mBtnModeSidang.setOnClickListener(v -> {
                boolean on = mRouter.toggleSidangMode();
                updateSidangButtonVisual();
                mActivity.showToast(on ? "Mode Sidang AI: AKTIF (saling koreksi gantian)"
                    : "Mode Cepat: AKTIF (langsung estafet Gemini)", false);
            });
        }

        Button btnModels = mActivity.findViewById(R.id.aistudio_btn_models);
        if (btnModels != null) btnModels.setOnClickListener(v -> showModelAndSidangDialog());

        Button btnClipRun = mActivity.findViewById(R.id.aistudio_btn_clip_run);
        if (btnClipRun != null) btnClipRun.setOnClickListener(v -> promptRunClipboardCode());

        if (mBtnCollapse != null) mBtnCollapse.setOnClickListener(v -> toggleCollapseTopPanel());

        registerWebTabButton(AiTabPoolManager.TAB_GEMINI, R.id.tab_gemini);
        registerWebTabButton(AiTabPoolManager.TAB_DEEPSEEK, R.id.tab_deepseek);
        registerWebTabButton(AiTabPoolManager.TAB_CLAUDE, R.id.tab_claude);
        registerWebTabButton(AiTabPoolManager.TAB_CHATGPT, R.id.tab_chatgpt);

        Button btnScan = mActivity.findViewById(R.id.btn_scan_models);
        if (btnScan != null) {
            btnScan.setOnClickListener(v -> {
                mTabPool.scanModelsInActiveTab();
                mActivity.showToast("Memindai model aktif di akun...", false);
            });
        }

        Button btnStart = mActivity.findViewById(R.id.aistudio_btn_start);
        if (btnStart != null) btnStart.setOnClickListener(v -> submitBossInput());

        Button btnStop = mActivity.findViewById(R.id.aistudio_btn_stop);
        if (btnStop != null) btnStop.setOnClickListener(v -> mOrchestrator.stopEverything());

        if (mBossInput != null) {
            mBossInput.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitBossInput();
                    return true;
                }
                return false;
            });
        }

        Button btnAddTrigger = mActivity.findViewById(R.id.aistudio_btn_add_trigger);
        if (btnAddTrigger != null) {
            btnAddTrigger.setOnClickListener(v -> mTriggerBar.showAddTriggerDialog());
        }
    }

    private void registerWebTabButton(final String tabKey, int resId) {
        Button b = mActivity.findViewById(resId);
        if (b == null) return;
        mWebTabButtons.put(tabKey, b);
        b.setOnClickListener(v -> {
            mTabPool.wakeAndRun(tabKey, false, null);
            updateWebTabHighlight(tabKey);
        });
    }

    private void submitBossInput() {
        if (mBossInput == null) return;
        String text = mBossInput.getText().toString().trim();
        if (text.isEmpty()) {
            mActivity.showToast("Tulis Perintah Boss terlebih dahulu.", false);
            return;
        }
        mBossInput.setText("");
        if (mIsCollapsed) toggleCollapseTopPanel();
        setWebViewMode(false);
        mOrchestrator.startBossMission(text);
    }

    private void setWebViewMode(boolean showWeb) {
        mShowingWeb = showWeb;
        if (mChatScroll != null) {
            mChatScroll.setVisibility(showWeb ? View.GONE : View.VISIBLE);
        }
        if (mWebTabStrip != null) {
            mWebTabStrip.setVisibility(showWeb ? View.VISIBLE : View.GONE);
        }
        if (mBtnViewChat != null) {
            mBtnViewChat.setTextColor(Color.parseColor(showWeb ? "#9AA5B1" : "#4FD1C5"));
        }
        if (mBtnViewWeb != null) {
            mBtnViewWeb.setTextColor(Color.parseColor(showWeb ? "#4FD1C5" : "#9AA5B1"));
        }
        if (showWeb) {
            updateWebTabHighlight(mTabPool.getActiveTab());
        }
    }

    private void updateWebTabHighlight(String activeTab) {
        for (Map.Entry<String, Button> entry : mWebTabButtons.entrySet()) {
            boolean active = entry.getKey().equals(activeTab);
            entry.getValue().setTextColor(Color.parseColor(active ? "#4FD1C5" : "#8B949E"));
        }
    }

    private void updateSidangButtonVisual() {
        if (mBtnModeSidang == null) return;
        boolean on = mRouter.isSidangModeEnabled();
        mBtnModeSidang.setText(on ? "Sidang: ON" : "Mode Cepat");
        mBtnModeSidang.setTextColor(Color.parseColor(on ? "#F6AD55" : "#9AE6B4"));
    }

    private void toggleCollapseTopPanel() {
        if (mTopPanel == null || mTerminalContainer == null || mWorkspaceStack == null) return;
        mIsCollapsed = !mIsCollapsed;

        LinearLayout.LayoutParams topLp = (LinearLayout.LayoutParams) mTopPanel.getLayoutParams();
        LinearLayout.LayoutParams termLp = (LinearLayout.LayoutParams) mTerminalContainer.getLayoutParams();

        if (mIsCollapsed) {
            mWorkspaceStack.setVisibility(View.GONE);
            if (mWebTabStrip != null) mWebTabStrip.setVisibility(View.GONE);
            topLp.height = dp(34);
            topLp.weight = 0f;
            termLp.weight = 100f;
            if (mBtnCollapse != null) mBtnCollapse.setText("▼");
        } else {
            mWorkspaceStack.setVisibility(View.VISIBLE);
            if (mWebTabStrip != null) mWebTabStrip.setVisibility(mShowingWeb ? View.VISIBLE : View.GONE);
            topLp.height = 0;
            topLp.weight = 45f;
            termLp.weight = 55f;
            if (mBtnCollapse != null) mBtnCollapse.setText("▲");
        }
        mTopPanel.setLayoutParams(topLp);
        mTerminalContainer.setLayoutParams(termLp);
    }

    private void showModelAndSidangDialog() {
        LinearLayout box = new LinearLayout(mActivity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(10));

        List<String> models = mRouter.getAvailableGeminiModels();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(mActivity, android.R.layout.simple_spinner_dropdown_item, models);

        TextView lblPlan = new TextView(mActivity);
        lblPlan.setText("Model Perencana (Fase 1):");
        box.addView(lblPlan);

        final Spinner spinPlan = new Spinner(mActivity);
        spinPlan.setAdapter(adapter);
        int idxPlan = models.indexOf(mRouter.getPlannerModel());
        if (idxPlan >= 0) spinPlan.setSelection(idxPlan);
        box.addView(spinPlan);

        TextView lblExec = new TextView(mActivity);
        lblExec.setText("Model Eksekutor (Fase 2):");
        lblExec.setPadding(0, dp(8), 0, 0);
        box.addView(lblExec);

        final Spinner spinExec = new Spinner(mActivity);
        spinExec.setAdapter(adapter);
        int idxExec = models.indexOf(mRouter.getExecutorModel());
        if (idxExec >= 0) spinExec.setSelection(idxExec);
        box.addView(spinExec);

        TextView lblAudit = new TextView(mActivity);
        lblAudit.setText("AI Pengaudit dalam Mode Sidang (gantian):");
        lblAudit.setPadding(0, dp(10), 0, dp(4));
        box.addView(lblAudit);

        final CheckBox cbDeepSeek = new CheckBox(mActivity);
        cbDeepSeek.setText("DeepSeek (Aktifkan DeepThink R1)");
        cbDeepSeek.setChecked(mRouter.isAuditorEnabled(AiTabPoolManager.TAB_DEEPSEEK));
        box.addView(cbDeepSeek);

        final CheckBox cbClaude = new CheckBox(mActivity);
        cbClaude.setText("Claude");
        cbClaude.setChecked(mRouter.isAuditorEnabled(AiTabPoolManager.TAB_CLAUDE));
        box.addView(cbClaude);

        final CheckBox cbChatGpt = new CheckBox(mActivity);
        cbChatGpt.setText("ChatGPT");
        cbChatGpt.setChecked(mRouter.isAuditorEnabled(AiTabPoolManager.TAB_CHATGPT));
        box.addView(cbChatGpt);

        new AlertDialog.Builder(mActivity)
            .setTitle("Pengaturan Model & Sidang AI")
            .setView(box)
            .setPositiveButton("Simpan", (d, w) -> {
                Object p = spinPlan.getSelectedItem();
                Object e = spinExec.getSelectedItem();
                if (p != null) mRouter.setPlannerModel(p.toString());
                if (e != null) mRouter.setExecutorModel(e.toString());
                mRouter.setAuditorEnabled(AiTabPoolManager.TAB_DEEPSEEK, cbDeepSeek.isChecked());
                mRouter.setDeepSeekR1Enabled(cbDeepSeek.isChecked());
                mRouter.setAuditorEnabled(AiTabPoolManager.TAB_CLAUDE, cbClaude.isChecked());
                mRouter.setAuditorEnabled(AiTabPoolManager.TAB_CHATGPT, cbChatGpt.isChecked());
                mActivity.showToast("Konfigurasi model & sidang disimpan.", false);
            })
            .setNeutralButton("Scan Akun", (d, w) -> {
                setWebViewMode(true);
                mTabPool.wakeAndRun(AiTabPoolManager.TAB_GEMINI, false, wv ->
                    wv.evaluateJavascript(AiDomScriptRegistry.getModelScannerJs(AiTabPoolManager.TAB_GEMINI), null)
                );
            })
            .setNegativeButton("Batal", null)
            .show();
    }

    private void promptRunClipboardCode() {
        ClipboardManager cm = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) {
            mActivity.showToast("Clipboard kosong.", false);
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return;
        CharSequence cs = clip.getItemAt(0).coerceToText(mActivity);
        final String text = cs == null ? "" : cs.toString().trim();
        if (text.isEmpty()) {
            mActivity.showToast("Clipboard kosong.", false);
            return;
        }

        String preview = text.length() > 350 ? text.substring(0, 350) + "\n..." : text;
        new AlertDialog.Builder(mActivity)
            .setTitle("Jalankan Kode dari Clipboard?")
            .setMessage(preview)
            .setPositiveButton("Jalankan", (d, w) -> mOrchestrator.runExternalClipboardCode(text))
            .setNegativeButton("Batal", null)
            .show();
    }

    @Override
    public void onStatusBadgeUpdate(String badgeText) {
        if (mStatusBadge != null && badgeText != null) {
            mStatusBadge.setText(badgeText);
        }
    }

    @Override
    public void onRefreshTriggersRequested() {
        mTriggerBar.refreshTriggers();
    }

    public boolean handleBackPressed() {
        if (mShowingWeb) {
            if (mTabPool.canActiveGoBack()) return true;
            setWebViewMode(false);
            return true;
        }
        return false;
    }

    public void onResume() {
        mTabPool.onResume();
        mTriggerBar.refreshTriggers();
    }

    public void onStop() {
        mTabPool.onStop();
    }

    public void onTrimMemory(int level) {
        mTabPool.onTrimMemory();
    }

    public void onDestroy() {
        mTriggerBar.destroy();
        mBridge.destroy();
        mTabPool.onDestroy();
    }

    private int dp(int value) {
        float density = mActivity.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
