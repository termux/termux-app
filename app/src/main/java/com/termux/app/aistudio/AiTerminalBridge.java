package com.termux.app.aistudio;

import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;

import com.termux.app.TermuxActivity;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jembatan @JavascriptInterface ('TermuxAIBridge') antara WebView AI dan TerminalSession.
 * Menangani eksekusi perintah aman + Enter (\n), pelacakan EXIT_CODE:$?, dan Kill Switch.
 */
public class AiTerminalBridge {

    public interface Listener {
        void onAiResponseReceived(String tabKey, String phaseMode, String fullText, String codeBlock, String lang);
        void onManualCodeRequested(String code, String lang);
        void onModelsDetected(String tabKey, List<String> models);
        void onWebInputMissing(String tabKey);
        void onCommandBlocked(String reason, String snippet);
        void onTerminalExitCode(int exitCode, String terminalTailLog);
        void onTerminalStatus(String badge, String message);
    }

    private static final long POLL_INTERVAL_MS = 800L;
    private static final int MAX_POLL_CYCLES = 80;

    private final TermuxActivity mActivity;
    private final Listener mListener;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean mKilled = new AtomicBoolean(false);

    private Runnable mActivePollTask;
    private int mPollCounter = 0;

    public AiTerminalBridge(TermuxActivity activity, Listener listener) {
        this.mActivity = activity;
        this.mListener = listener;
    }

    public void armForMission() {
        mKilled.set(false);
        cancelPoll();
    }

    public void triggerKillSwitch() {
        mKilled.set(true);
        cancelPoll();
        mMainHandler.post(() -> {
            TerminalSession session = mActivity.getCurrentSession();
            if (session != null && session.isRunning()) {
                session.write("\u0003\u0003\n");
            }
        });
    }

    @JavascriptInterface
    public void onAiResponseCompleted(final String tabKey, final String phaseMode,
                                      final String fullText, final String codeBlock, final String lang) {
        if (mKilled.get()) return;
        mMainHandler.post(() -> {
            if (mListener != null) {
                mListener.onAiResponseReceived(tabKey, phaseMode, fullText, codeBlock, lang);
            }
        });
    }

    @JavascriptInterface
    public void onManualRunCode(final String rawCode, final String lang) {
        mKilled.set(false);
        mMainHandler.post(() -> {
            if (mListener != null) {
                mListener.onManualCodeRequested(rawCode, lang);
            }
        });
    }

    @JavascriptInterface
    public void onModelsDetected(final String tabKey, final String jsonArrayStr) {
        final List<String> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(jsonArrayStr);
            for (int i = 0; i < arr.length(); i++) {
                String item = arr.optString(i, "").trim();
                if (!item.isEmpty()) list.add(item);
            }
        } catch (Exception ignored) {}

        mMainHandler.post(() -> {
            if (mListener != null) {
                mListener.onModelsDetected(tabKey, list);
            }
        });
    }

    @JavascriptInterface
    public void onWebInputMissing(final String tabKey) {
        mMainHandler.post(() -> {
            if (mListener != null) {
                mListener.onWebInputMissing(tabKey);
            }
        });
    }

    public boolean executeInTerminal(String rawCode) {
        String cleaned = TerminalSecurityGuard.sanitizeCode(rawCode);
        if (cleaned.isEmpty()) return false;

        String danger = TerminalSecurityGuard.findDangerReason(cleaned);
        if (danger != null) {
            if (mListener != null) mListener.onCommandBlocked(danger, cleaned);
            return false;
        }

        TerminalSession session = mActivity.getCurrentSession();
        if (session == null || !session.isRunning()) {
            if (mListener != null) mListener.onTerminalStatus("NO_TTY", "Sesi Termux belum aktif.");
            return false;
        }

        cancelPoll();
        String runId = String.valueOf(System.currentTimeMillis() % 100000);
        String marker = "AISTUDIO_RUN_" + runId + "_EXIT_CODE:";

        String payload;
        if (cleaned.contains("\n")) {
            payload = "cat << 'AISTUDIO_EOF_" + runId + "' > ~/.aistudio_exec.sh\n"
                + cleaned + "\n"
                + "AISTUDIO_EOF_" + runId + "\n"
                + "bash ~/.aistudio_exec.sh; printf '\\n" + marker + "%d\\n' $?\n";
        } else {
            payload = cleaned + "; printf '\\n" + marker + "%d\\n' $?\n";
        }

        if (mListener != null) mListener.onTerminalStatus("RUN", null);
        session.write(payload);
        startExitCodeMonitor(marker);
        return true;
    }

    private void startExitCodeMonitor(final String markerPrefix) {
        mPollCounter = 0;
        final Pattern pattern = Pattern.compile(Pattern.quote(markerPrefix) + "(\\d+)");

        mActivePollTask = new Runnable() {
            @Override
            public void run() {
                if (mKilled.get()) return;
                mPollCounter++;

                String transcript = readFullTranscript();
                if (transcript != null) {
                    Matcher m = pattern.matcher(transcript);
                    int foundCode = -1;
                    while (m.find()) {
                        try {
                            foundCode = Integer.parseInt(m.group(1));
                        } catch (NumberFormatException ignored) {}
                    }
                    if (foundCode >= 0) {
                        String tail = extractTail(transcript, 30);
                        if (mListener != null) mListener.onTerminalExitCode(foundCode, tail);
                        return;
                    }
                }

                if (mPollCounter < MAX_POLL_CYCLES) {
                    mMainHandler.postDelayed(this, POLL_INTERVAL_MS);
                } else if (mListener != null) {
                    mListener.onTerminalStatus("TIMEOUT", "Perintah masih berjalan / timeout deteksi exit code.");
                }
            }
        };
        mMainHandler.postDelayed(mActivePollTask, POLL_INTERVAL_MS);
    }

    private String readFullTranscript() {
        try {
            TerminalSession session = mActivity.getCurrentSession();
            if (session == null) return null;
            TerminalEmulator emu = session.getEmulator();
            if (emu == null || emu.getScreen() == null) return null;
            return emu.getScreen().getTranscriptText();
        } catch (Throwable t) {
            return null;
        }
    }

    private String extractTail(String text, int maxLines) {
        String[] lines = text.split("\\r?\\n");
        int start = Math.max(0, lines.length - maxLines);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (!ln.isEmpty()) sb.append(ln).append("\n");
        }
        return sb.toString().trim();
    }

    private void cancelPoll() {
        if (mActivePollTask != null) {
            mMainHandler.removeCallbacks(mActivePollTask);
            mActivePollTask = null;
        }
    }

    public void destroy() {
        mKilled.set(true);
        cancelPoll();
    }
}
