package com.termux.app.aistudio;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.termux.app.TermuxActivity;
import com.termux.shared.termux.TermuxConstants;
import com.termux.terminal.TerminalSession;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mengelola Quick-Trigger Bar (pintasan skrip seperti hzsmart, UUpdate, MVupdate, dll.)
 * yang sinkron otomatis dengan filesystem Termux: jika file/folder asli dihapus,
 * tombol otomatis menghilang dari bar.
 */
public class QuickTriggerBarManager {

    private static final String PREFS_NAME = "aistudio_quick_triggers";
    private static final String KEY_PINNED_JSON = "pinned_triggers_json";

    private static class TriggerItem {
        final String label;
        final String command;
        final String watchPath;
        final boolean isPinned;

        TriggerItem(String label, String command, String watchPath, boolean isPinned) {
            this.label = label;
            this.command = command;
            this.watchPath = watchPath;
            this.isPinned = isPinned;
        }
    }

    private final TermuxActivity mActivity;
    private final LinearLayout mContainer;
    private final SharedPreferences mPrefs;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<FileObserver> mObservers = new ArrayList<>();

    private final Runnable mDebouncedRefresh = this::refreshTriggers;

    public QuickTriggerBarManager(TermuxActivity activity, LinearLayout container) {
        this.mActivity = activity;
        this.mContainer = container;
        this.mPrefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        setupFileObservers();
        refreshTriggers();
    }

    @SuppressWarnings("deprecation")
    private void setupFileObservers() {
        String homePath = TermuxConstants.TERMUX_HOME_DIR_PATH;
        String[] watchDirs = new String[] {
            homePath,
            homePath + "/bin",
            homePath + "/scripts",
            homePath + "/tools"
        };
        for (String dirPath : watchDirs) {
            File d = new File(dirPath);
            if (!d.exists() || !d.isDirectory()) continue;
            FileObserver obs = new FileObserver(dirPath,
                FileObserver.CREATE | FileObserver.DELETE | FileObserver.MOVED_FROM | FileObserver.MOVED_TO) {
                @Override
                public void onEvent(int event, String path) {
                    mHandler.removeCallbacks(mDebouncedRefresh);
                    mHandler.postDelayed(mDebouncedRefresh, 400);
                }
            };
            obs.startWatching();
            mObservers.add(obs);
        }
    }

    public void refreshTriggers() {
        if (mContainer == null) return;
        mContainer.removeAllViews();

        Map<String, TriggerItem> merged = new LinkedHashMap<>();

        List<TriggerItem> validPins = loadAndPrunePinnedTriggers();
        for (TriggerItem item : validPins) {
            merged.put(item.label.toLowerCase(), item);
        }

        String homePath = TermuxConstants.TERMUX_HOME_DIR_PATH;
        scanExecutableDir(new File(homePath, "bin"), "~/bin/", merged);
        scanExecutableDir(new File(homePath, "scripts"), "~/scripts/", merged);
        scanExecutableDir(new File(homePath, "tools"), "~/tools/", merged);
        scanHomeTopLevel(new File(homePath), merged);

        if (merged.isEmpty()) {
            TextView hint = new TextView(mActivity);
            hint.setText("Belum ada skrip di $HOME atau ~/bin (ketuk + untuk tambah)");
            hint.setTextColor(Color.parseColor("#6E7681"));
            hint.setTextSize(10f);
            hint.setPadding(dp(6), 0, dp(6), 0);
            mContainer.addView(hint);
            return;
        }

        for (TriggerItem item : merged.values()) {
            mContainer.addView(createChipButton(item));
        }
    }

    private void scanExecutableDir(File dir, String cmdPrefix, Map<String, TriggerItem> target) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File f : files) {
            if (!f.isFile() || f.getName().startsWith(".")) continue;
            String name = f.getName();
            String key = name.toLowerCase();
            if (target.containsKey(key)) continue;
            String cmd;
            if (name.endsWith(".py")) {
                cmd = "python " + cmdPrefix + name;
            } else if (name.endsWith(".sh")) {
                cmd = "bash " + cmdPrefix + name;
            } else {
                cmd = cmdPrefix + name;
            }
            target.put(key, new TriggerItem(name, cmd, f.getAbsolutePath(), false));
        }
    }

    private void scanHomeTopLevel(File homeDir, Map<String, TriggerItem> target) {
        if (homeDir == null || !homeDir.isDirectory()) return;
        File[] files = homeDir.listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        int added = 0;
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith(".") || "storage".equals(name) || "bin".equals(name)) continue;
            String key = name.toLowerCase();
            if (target.containsKey(key)) continue;

            if (f.isDirectory()) {
                target.put(key, new TriggerItem("cd " + name, "cd ~/" + name + " && ls", f.getAbsolutePath(), false));
                added++;
            } else if (name.endsWith(".sh")) {
                target.put(key, new TriggerItem(name, "bash ~/" + name, f.getAbsolutePath(), false));
                added++;
            } else if (name.endsWith(".py")) {
                target.put(key, new TriggerItem(name, "python ~/" + name, f.getAbsolutePath(), false));
                added++;
            } else if (f.canExecute()) {
                target.put(key, new TriggerItem(name, "~/" + name, f.getAbsolutePath(), false));
                added++;
            }
            if (added >= 20) break;
        }
    }

    private Button createChipButton(final TriggerItem item) {
        Button btn = new Button(mActivity);
        btn.setText(item.label);
        btn.setAllCaps(false);
        btn.setTextColor(Color.parseColor(item.isPinned ? "#F6E05E" : "#E6EDF3"));
        btn.setTextSize(10f);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(0);
        btn.setMinimumHeight(0);
        btn.setPadding(dp(8), dp(2), dp(8), dp(2));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#1D2636"));
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor(item.isPinned ? "#D69E2E" : "#30363D"));
        btn.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(24)
        );
        lp.setMargins(dp(3), 0, dp(3), 0);
        btn.setLayoutParams(lp);

        btn.setOnClickListener(v -> {
            if (item.watchPath != null && !item.watchPath.isEmpty() && !new File(item.watchPath).exists()) {
                mActivity.showToast("File " + item.label + " sudah dihapus — tombol dibersihkan.", false);
                refreshTriggers();
                return;
            }
            executeTriggerCommand(item.command, item.label);
        });

        btn.setOnLongClickListener(v -> {
            showTriggerInfoDialog(item);
            return true;
        });

        return btn;
    }

    private void executeTriggerCommand(String command, String label) {
        TerminalSession session = mActivity.getCurrentSession();
        if (session == null || !session.isRunning()) {
            mActivity.showToast("Sesi Termux belum aktif.", false);
            return;
        }
        session.write(command + "\n");
        mActivity.showToast("Trigger: " + label, false);
    }

    private void showTriggerInfoDialog(final TriggerItem item) {
        AlertDialog.Builder b = new AlertDialog.Builder(mActivity);
        b.setTitle("Trigger: " + item.label);
        String msg = "Perintah:\n" + item.command;
        if (item.watchPath != null && !item.watchPath.isEmpty()) {
            msg += "\n\nTerikat ke path:\n" + item.watchPath + "\n(Otomatis hilang jika file/folder ini dihapus)";
        }
        b.setMessage(msg);
        b.setPositiveButton("Jalankan", (d, w) -> executeTriggerCommand(item.command, item.label));
        if (item.isPinned) {
            b.setNegativeButton("Hapus Pin", (d, w) -> {
                removePinnedTrigger(item.label);
                refreshTriggers();
            });
        } else {
            b.setNegativeButton("Tutup", null);
        }
        b.show();
    }

    public void showAddTriggerDialog() {
        LinearLayout form = new LinearLayout(mActivity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(8));

        final EditText labelIn = new EditText(mActivity);
        labelIn.setHint("Nama tombol (misal: hzsmart / UUpdate)");
        form.addView(labelIn);

        final EditText cmdIn = new EditText(mActivity);
        cmdIn.setHint("Perintah (misal: cd ~/UUpdate && ./run.sh)");
        form.addView(cmdIn);

        final EditText pathIn = new EditText(mActivity);
        pathIn.setHint("Path file/folder pengikat (opsional, misal: ~/UUpdate)");
        form.addView(pathIn);

        new AlertDialog.Builder(mActivity)
            .setTitle("Tambah Quick-Trigger")
            .setView(form)
            .setPositiveButton("Simpan", (d, w) -> {
                String label = labelIn.getText().toString().trim();
                String cmd = cmdIn.getText().toString().trim();
                String rawPath = pathIn.getText().toString().trim();
                if (label.isEmpty() || cmd.isEmpty()) {
                    mActivity.showToast("Nama dan perintah wajib diisi.", false);
                    return;
                }
                String resolvedPath = "";
                if (!rawPath.isEmpty()) {
                    if (rawPath.startsWith("~/")) {
                        resolvedPath = TermuxConstants.TERMUX_HOME_DIR_PATH + rawPath.substring(1);
                    } else {
                        resolvedPath = rawPath;
                    }
                }
                savePinnedTrigger(new TriggerItem(label, cmd, resolvedPath, true));
                refreshTriggers();
            })
            .setNegativeButton("Batal", null)
            .show();
    }

    private List<TriggerItem> loadAndPrunePinnedTriggers() {
        List<TriggerItem> result = new ArrayList<>();
        String jsonStr = mPrefs.getString(KEY_PINNED_JSON, "[]");
        boolean changed = false;
        try {
            JSONArray arr = new JSONArray(jsonStr);
            JSONArray kept = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String label = obj.optString("label", "");
                String cmd = obj.optString("command", "");
                String watchPath = obj.optString("watchPath", "");
                if (label.isEmpty() || cmd.isEmpty()) {
                    changed = true;
                    continue;
                }
                if (!watchPath.isEmpty() && !new File(watchPath).exists()) {
                    changed = true;
                    continue;
                }
                result.add(new TriggerItem(label, cmd, watchPath, true));
                kept.put(obj);
            }
            if (changed) {
                mPrefs.edit().putString(KEY_PINNED_JSON, kept.toString()).apply();
            }
        } catch (Exception ignored) {}
        return result;
    }

    private void savePinnedTrigger(TriggerItem newItem) {
        List<TriggerItem> list = loadAndPrunePinnedTriggers();
        JSONArray arr = new JSONArray();
        try {
            for (TriggerItem it : list) {
                if (it.label.equalsIgnoreCase(newItem.label)) continue;
                JSONObject o = new JSONObject();
                o.put("label", it.label);
                o.put("command", it.command);
                o.put("watchPath", it.watchPath);
                arr.put(o);
            }
            JSONObject added = new JSONObject();
            added.put("label", newItem.label);
            added.put("command", newItem.command);
            added.put("watchPath", newItem.watchPath);
            arr.put(added);
            mPrefs.edit().putString(KEY_PINNED_JSON, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void removePinnedTrigger(String label) {
        List<TriggerItem> list = loadAndPrunePinnedTriggers();
        JSONArray arr = new JSONArray();
        try {
            for (TriggerItem it : list) {
                if (it.label.equalsIgnoreCase(label)) continue;
                JSONObject o = new JSONObject();
                o.put("label", it.label);
                o.put("command", it.command);
                o.put("watchPath", it.watchPath);
                arr.put(o);
            }
            mPrefs.edit().putString(KEY_PINNED_JSON, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void destroy() {
        mHandler.removeCallbacks(mDebouncedRefresh);
        for (FileObserver obs : mObservers) {
            try {
                obs.stopWatching();
            } catch (Exception ignored) {}
        }
        mObservers.clear();
    }

    private int dp(int value) {
        float density = mActivity.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
