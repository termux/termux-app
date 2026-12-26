package com.termux.app.aistudio;

import com.termux.app.TermuxActivity;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

/**
 * State Machine misi Termux AI Studio:
 * - Menyelipkan konteks Termux (riwayat input & paket terpasang).
 * - Mode Sidang AI gantian (Gemini Planner -> Pengaudit bergantian -> Gemini Executor).
 * - Mode Cepat (Estafet langsung Gemini Planner -> Gemini Executor).
 * - Self-Healing otomatis lintas-AI hingga 5x percobaan saat EXIT_CODE != 0.
 */
public class MissionOrchestrator implements AiTerminalBridge.Listener {

    public interface UiCallback {
        void onStatusBadgeUpdate(String badgeText);
        void onRefreshTriggersRequested();
    }

    private static final int MAX_SELF_HEAL_RETRIES = 5;

    private final TermuxActivity mActivity;
    private final RoleRouterEngine mRouter;
    private final TermuxContextScanner mContextScanner;
    private final UnifiedChatViewManager mChatView;
    private final UiCallback mUiCallback;

    private AiTabPoolManager mTabPool;
    private AiTerminalBridge mBridge;

    private String mBossGoal = "";
    private String mTermuxContextSnapshot = "";
    private String mPlannerDraft = "";
    private final StringBuilder mSidangFeedback = new StringBuilder();
    private final Queue<String> mAuditorQueue = new ArrayDeque<>();
    private int mSelfHealAttempt = 0;

    public MissionOrchestrator(TermuxActivity activity,
                               RoleRouterEngine router,
                               TermuxContextScanner contextScanner,
                               UnifiedChatViewManager chatView,
                               UiCallback uiCallback) {
        this.mActivity = activity;
        this.mRouter = router;
        this.mContextScanner = contextScanner;
        this.mChatView = chatView;
        this.mUiCallback = uiCallback;
    }

    public void attachEngines(AiTabPoolManager tabPool, AiTerminalBridge bridge) {
        this.mTabPool = tabPool;
        this.mBridge = bridge;
    }

    public void startBossMission(String bossPrompt) {
        if (mTabPool == null || mBridge == null) return;

        mBossGoal = bossPrompt;
        mPlannerDraft = "";
        mSidangFeedback.setLength(0);
        mAuditorQueue.clear();
        mSelfHealAttempt = 0;
        mBridge.armForMission();

        mChatView.addBossMessage(bossPrompt);
        mTermuxContextSnapshot = mContextScanner.buildCompactContext();

        final String plannerModel = mRouter.getPlannerModel();
        setBadge("PLAN");
        mChatView.addSystemMessage("Giliran 1: Membangunkan " + plannerModel + " untuk menyusun rencana...");

        final String prompt =
            "Kamu adalah Senior Linux & Termux Architect.\n"
            + mTermuxContextSnapshot + "\n\n"
            + "TUGAS BOSS: " + mBossGoal + "\n\n"
            + "INSTRUKSI:\n"
            + "1. Gunakan konteks di atas — JANGAN menyuruh instal ulang paket/tool yang sudah terpasang.\n"
            + "2. Susun rencana teknis singkat dan draf perintah bash Termux yang aman (dilarang rm -rf).";

        mTabPool.wakeAndRun(AiTabPoolManager.TAB_GEMINI, true, webView ->
            webView.evaluateJavascript(
                AiDomScriptRegistry.getDispatchPromptJs(
                    AiTabPoolManager.TAB_GEMINI, plannerModel, prompt, "PLAN", false
                ),
                null
            )
        );
    }

    public void stopEverything() {
        mAuditorQueue.clear();
        if (mBridge != null) mBridge.triggerKillSwitch();
        if (mTabPool != null) mTabPool.stopActiveGeneration();
        setBadge("STOPPED");
        mChatView.addErrorMessage("KILL SWITCH", "Semua proses AI dan terminal (Ctrl+C) dihentikan.");
    }

    public void runExternalClipboardCode(String code) {
        if (mBridge == null) return;
        mBridge.armForMission();
        mChatView.addCodePreviewMessage("CLIPBOARD", code);
        mBridge.executeInTerminal(code);
    }

    @Override
    public void onAiResponseReceived(String tabKey, String phaseMode, String fullText, String codeBlock, String lang) {
        String senderLabel = AiTabPoolManager.getDisplayName(tabKey);
        if (AiTabPoolManager.TAB_GEMINI.equals(tabKey)) {
            senderLabel = "PLAN".equals(phaseMode) ? mRouter.getPlannerModel() : mRouter.getExecutorModel();
        } else if (AiTabPoolManager.TAB_DEEPSEEK.equals(tabKey) && mRouter.isDeepSeekR1Enabled()) {
            senderLabel = "DeepSeek DeepThink R1";
        }

        mChatView.addAiMessage(senderLabel, fullText, AiTabPoolManager.getAccentColor(tabKey));

        if ("PLAN".equals(phaseMode)) {
            mPlannerDraft = fullText;
            if (mRouter.isSidangModeEnabled()) {
                List<String> auditors = mRouter.getActiveAuditorQueue();
                if (!auditors.isEmpty()) {
                    mAuditorQueue.clear();
                    mAuditorQueue.addAll(auditors);
                    dispatchNextAuditor();
                    return;
                }
            }
            dispatchToFinalExecutor();
        } else if ("AUDIT".equals(phaseMode)) {
            mSidangFeedback.append("[").append(senderLabel).append("]:\n").append(fullText).append("\n\n");
            if (!mAuditorQueue.isEmpty()) {
                dispatchNextAuditor();
            } else {
                dispatchToFinalExecutor();
            }
        } else if ("EXEC".equals(phaseMode) || "HEAL".equals(phaseMode)) {
            if (codeBlock != null && !codeBlock.trim().isEmpty() && TerminalSecurityGuard.isShellLanguage(lang)) {
                mChatView.addCodePreviewMessage(senderLabel, codeBlock);
                if (codeBlock.contains("pkg ") || codeBlock.contains("apt ") || codeBlock.contains("pip ")) {
                    mContextScanner.invalidatePackageCache();
                }
                mBridge.executeInTerminal(codeBlock);
            } else {
                setBadge("DONE");
                mChatView.addSystemMessage("Respons tidak berisi blok kode bash baru. Menunggu instruksi Boss.");
            }
        }
    }

    private void dispatchNextAuditor() {
        final String nextTab = mAuditorQueue.poll();
        if (nextTab == null) {
            dispatchToFinalExecutor();
            return;
        }
        String name = AiTabPoolManager.getDisplayName(nextTab);
        setBadge("SIDANG");
        mChatView.addSystemMessage("Sidang Koreksi: Menidurkan tab sebelumnya & membangunkan " + name + "...");

        final String auditPrompt =
            "Kamu adalah Pengaudit Keamanan & Bug Linux Termux dalam rapat tim AI.\n"
            + mTermuxContextSnapshot + "\n\n"
            + "TUGAS BOSS: " + mBossGoal + "\n\n"
            + "DRAF DARI PERENCANA:\n" + mPlannerDraft + "\n\n"
            + "Berikan komentar singkat, temukan potensi bug/error di Android Termux, dan tuliskan koreksi konkret jika ada.";

        final boolean deepThink = AiTabPoolManager.TAB_DEEPSEEK.equals(nextTab) && mRouter.isDeepSeekR1Enabled();
        mTabPool.wakeAndRun(nextTab, true, webView ->
            webView.evaluateJavascript(
                AiDomScriptRegistry.getDispatchPromptJs(nextTab, "", auditPrompt, "AUDIT", deepThink),
                null
            )
        );
    }

    private void dispatchToFinalExecutor() {
        final String execModel = mRouter.getExecutorModel();
        setBadge("EXEC");
        mChatView.addSystemMessage("Finalisasi Estafet: Mengirim hasil sidang ke " + execModel + " untuk eksekusi...");

        StringBuilder sb = new StringBuilder();
        sb.append("Kamu adalah Eksekutor Termux. Gabungkan rencana dan hasil koreksi tim AI berikut.\n");
        sb.append(mTermuxContextSnapshot).append("\n\n");
        sb.append("TUGAS BOSS: ").append(mBossGoal).append("\n\n");
        sb.append("RENCANA AWAL:\n").append(mPlannerDraft).append("\n\n");
        if (mSidangFeedback.length() > 0) {
            sb.append("KOMENTAR & KOREKSI SIDANG AI LAIN:\n").append(mSidangFeedback).append("\n");
        }
        sb.append("ATURAN WAJIB: Jawab HANYA dengan SATU blok kode ```bash ... ``` yang sudah dikoreksi, aman (tanpa rm -rf), dan siap langsung dijalankan di Termux.");

        final String finalPrompt = sb.toString();
        mTabPool.wakeAndRun(AiTabPoolManager.TAB_GEMINI, true, webView ->
            webView.evaluateJavascript(
                AiDomScriptRegistry.getDispatchPromptJs(
                    AiTabPoolManager.TAB_GEMINI, execModel, finalPrompt, "EXEC", false
                ),
                null
            )
        );
    }

    @Override
    public void onManualCodeRequested(String code, String lang) {
        mChatView.addCodePreviewMessage("MANUAL", code);
        mBridge.executeInTerminal(code);
    }

    @Override
    public void onModelsDetected(String tabKey, List<String> models) {
        if (AiTabPoolManager.TAB_GEMINI.equals(tabKey) && !models.isEmpty()) {
            mRouter.saveDetectedGeminiModels(models);
            mChatView.addSystemMessage("Terdeteksi " + models.size() + " model aktif di akun Gemini Anda.");
            mActivity.showToast("Model terdeteksi: " + models.size() + " model.", false);
        }
    }

    @Override
    public void onWebInputMissing(String tabKey) {
        setBadge("LOGIN?");
        mChatView.addErrorMessage("PERLU LOGIN",
            "Kotak input " + AiTabPoolManager.getDisplayName(tabKey)
            + " tidak ditemukan. Ketuk [Web/Login] di atas untuk login akun resmi terlebih dahulu.");
    }

    @Override
    public void onCommandBlocked(String reason, String snippet) {
        setBadge("BLOCKED");
        mChatView.addErrorMessage("KEAMANAN", "Perintah diblokir: " + reason + "\n" + snippet);
        mActivity.showToast("Perintah berbahaya diblokir!", true);
    }

    @Override
    public void onTerminalExitCode(int exitCode, String terminalTailLog) {
        if (mUiCallback != null) mUiCallback.onRefreshTriggersRequested();

        if (exitCode == 0) {
            mSelfHealAttempt = 0;
            setBadge("OK (0)");
            mChatView.addSystemMessage("Terminal selesai sukses (EXIT_CODE:0).");
            return;
        }

        if (mSelfHealAttempt >= MAX_SELF_HEAL_RETRIES) {
            setBadge("FAIL");
            mChatView.addErrorMessage("SELF-HEAL STOP",
                "Gagal setelah " + MAX_SELF_HEAL_RETRIES + "x percobaan otomatis (EXIT_CODE:" + exitCode + "). Periksa terminal.");
            return;
        }

        mSelfHealAttempt++;
        setBadge("FIX #" + mSelfHealAttempt);

        final String targetTab;
        final String targetModel;
        final boolean deepThink;
        if (mSelfHealAttempt <= 2) {
            targetTab = AiTabPoolManager.TAB_GEMINI;
            targetModel = mRouter.getExecutorModel();
            deepThink = false;
        } else if (mSelfHealAttempt <= 4) {
            targetTab = AiTabPoolManager.TAB_DEEPSEEK;
            targetModel = "";
            deepThink = mRouter.isDeepSeekR1Enabled();
        } else {
            targetTab = AiTabPoolManager.TAB_GEMINI;
            targetModel = mRouter.getPlannerModel();
            deepThink = false;
        }

        mChatView.addErrorMessage("AUTO-FIX #" + mSelfHealAttempt,
            "EXIT_CODE:" + exitCode + " — Mengoper log error ke "
            + (targetModel.isEmpty() ? AiTabPoolManager.getDisplayName(targetTab) : targetModel) + "...");

        final String healPrompt =
            "Perintah Termux sebelumnya gagal dengan EXIT_CODE:" + exitCode + " (Percobaan perbaikan #" + mSelfHealAttempt + "/5).\n"
            + mContextScanner.buildCompactContext() + "\n\n"
            + "LOG ERROR TERMINAL:\n```\n" + terminalTailLog + "\n```\n"
            + "Analisa singkat errornya lalu berikan SATU blok kode ```bash ... ``` pengganti yang sudah diperbaiki dan aman.";

        mTabPool.wakeAndRun(targetTab, true, webView ->
            webView.evaluateJavascript(
                AiDomScriptRegistry.getDispatchPromptJs(targetTab, targetModel, healPrompt, "HEAL", deepThink),
                null
            )
        );
    }

    @Override
    public void onTerminalStatus(String badge, String message) {
        setBadge(badge);
        if (message != null && !message.isEmpty()) {
            mChatView.addSystemMessage(message);
        }
    }

    private void setBadge(String text) {
        if (mUiCallback != null) mUiCallback.onStatusBadgeUpdate(text);
    }
}
