package com.termux.app.aistudio;

import com.termux.app.TermuxActivity;
import com.termux.shared.termux.TermuxConstants;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Memindai kondisi Termux terbaru (riwayat perintah, isi folder lokal, dan paket terpasang)
 * agar AI selalu paham apa yang sudah diinput dan apa yang sudah terinstal.
 */
public class TermuxContextScanner {

    private static final long PACKAGE_CACHE_TTL_MS = 60_000L;
    private static final String[] KEY_CLI_TOOLS = new String[] {
        "git", "python", "python3", "pip", "node", "npm", "curl", "wget",
        "gh", "ssh", "jq", "nano", "vim", "clang", "make", "ffmpeg", "zip", "unzip", "rish"
    };

    private final TermuxActivity mActivity;
    private String mCachedToolsSummary = "";
    private long mLastPackageScanTime = 0L;

    public TermuxContextScanner(TermuxActivity activity) {
        this.mActivity = activity;
    }

    public void invalidatePackageCache() {
        mLastPackageScanTime = 0L;
    }

    public String buildCompactContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("[KONTEKS TERMUX SAAT INI]\n");

        String homePath = TermuxConstants.TERMUX_HOME_DIR_PATH;
        sb.append("HOME: ").append(homePath).append("\n");

        sb.append("File/Folder di $HOME: ").append(listDirectoryNames(new File(homePath), 25)).append("\n");
        File userBin = new File(homePath, "bin");
        if (userBin.isDirectory()) {
            sb.append("Skrip di ~/bin: ").append(listDirectoryNames(userBin, 20)).append("\n");
        }

        long now = System.currentTimeMillis();
        if (mCachedToolsSummary.isEmpty() || (now - mLastPackageScanTime) > PACKAGE_CACHE_TTL_MS) {
            mCachedToolsSummary = scanInstalledTools();
            mLastPackageScanTime = now;
        }
        sb.append("Tool & Paket Terpasang: ").append(mCachedToolsSummary).append("\n");

        String history = readTailHistory(new File(homePath, ".bash_history"), 15);
        if (!history.isEmpty()) {
            sb.append("Riwayat Input Terakhir:\n").append(history).append("\n");
        }

        String screenTail = readTerminalTail(12);
        if (!screenTail.isEmpty()) {
            sb.append("Layar Terminal Terakhir:\n").append(screenTail).append("\n");
        }

        sb.append("[/KONTEKS TERMUX]");
        return sb.toString();
    }

    private String listDirectoryNames(File dir, int limit) {
        if (dir == null || !dir.isDirectory()) return "(kosong)";
        File[] list = dir.listFiles();
        if (list == null || list.length == 0) return "(kosong)";
        Arrays.sort(list, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (File f : list) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (count > 0) sb.append(", ");
            sb.append(f.isDirectory() ? name + "/" : name);
            count++;
            if (count >= limit) {
                sb.append(", ...");
                break;
            }
        }
        return count == 0 ? "(kosong)" : sb.toString();
    }

    private String scanInstalledTools() {
        List<String> found = new ArrayList<>();
        String binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH;
        for (String tool : KEY_CLI_TOOLS) {
            File f = new File(binDir, tool);
            if (f.exists()) found.add(tool);
        }

        int dpkgCount = 0;
        File statusFile = new File(TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/var/lib/dpkg/status");
        if (statusFile.isFile()) {
            try (BufferedReader br = new BufferedReader(new FileReader(statusFile))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("Package: ")) {
                        dpkgCount++;
                    }
                }
            } catch (Exception ignored) {}
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < found.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(found.get(i));
        }
        if (dpkgCount > 0) {
            if (sb.length() > 0) sb.append(" ");
            sb.append("(total ").append(dpkgCount).append(" paket dpkg)");
        }
        return sb.length() == 0 ? "minimal bootstrap" : sb.toString();
    }

    private String readTailHistory(File histFile, int maxLines) {
        if (histFile == null || !histFile.isFile()) return "";
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(histFile))) {
            String line;
            while ((line = br.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.contains("AISTUDIO_RUN_")) {
                    lines.add(trimmed);
                }
            }
        } catch (Exception ignored) {
            return "";
        }
        int start = Math.max(0, lines.size() - maxLines);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.size(); i++) {
            sb.append("- ").append(lines.get(i)).append("\n");
        }
        return sb.toString().trim();
    }

    public String readTerminalTail(int maxLines) {
        try {
            TerminalSession session = mActivity.getCurrentSession();
            if (session == null) return "";
            TerminalEmulator emulator = session.getEmulator();
            if (emulator == null || emulator.getScreen() == null) return "";
            String full = emulator.getScreen().getTranscriptText();
            if (full == null) return "";
            String[] lines = full.split("\\r?\\n");
            int start = Math.max(0, lines.length - maxLines);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < lines.length; i++) {
                String ln = lines[i].trim();
                if (!ln.isEmpty()) {
                    sb.append(ln).append("\n");
                }
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }
}
