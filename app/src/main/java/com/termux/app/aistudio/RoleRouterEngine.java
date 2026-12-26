package com.termux.app.aistudio;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Penentu peran (Role Routing) dan penyimpanan model yang terdeteksi sesuai akun pengguna.
 */
public class RoleRouterEngine {

    private static final String PREFS = "aistudio_role_config";
    private static final String KEY_PLANNER_MODEL = "planner_model";
    private static final String KEY_EXECUTOR_MODEL = "executor_model";
    private static final String KEY_SIDANG_ENABLED = "sidang_enabled";
    private static final String KEY_AUDITOR_DEEPSEEK = "auditor_deepseek";
    private static final String KEY_AUDITOR_CLAUDE = "auditor_claude";
    private static final String KEY_AUDITOR_CHATGPT = "auditor_chatgpt";
    private static final String KEY_DEEPSEEK_R1 = "deepseek_r1";
    private static final String KEY_DETECTED_MODELS = "detected_models_gemini";

    private final SharedPreferences mPrefs;

    public RoleRouterEngine(Context context) {
        this.mPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public String getPlannerModel() {
        return mPrefs.getString(KEY_PLANNER_MODEL, "Gemini Neon Tinggi");
    }

    public void setPlannerModel(String model) {
        mPrefs.edit().putString(KEY_PLANNER_MODEL, model).apply();
    }

    public String getExecutorModel() {
        return mPrefs.getString(KEY_EXECUTOR_MODEL, "Gemini Neon Tugas");
    }

    public void setExecutorModel(String model) {
        mPrefs.edit().putString(KEY_EXECUTOR_MODEL, model).apply();
    }

    public boolean isSidangModeEnabled() {
        return mPrefs.getBoolean(KEY_SIDANG_ENABLED, true);
    }

    public boolean toggleSidangMode() {
        boolean next = !isSidangModeEnabled();
        mPrefs.edit().putBoolean(KEY_SIDANG_ENABLED, next).apply();
        return next;
    }

    public boolean isDeepSeekR1Enabled() {
        return mPrefs.getBoolean(KEY_DEEPSEEK_R1, true);
    }

    public void setDeepSeekR1Enabled(boolean enabled) {
        mPrefs.edit().putBoolean(KEY_DEEPSEEK_R1, enabled).apply();
    }

    public boolean isAuditorEnabled(String tabKey) {
        if (AiTabPoolManager.TAB_DEEPSEEK.equals(tabKey)) return mPrefs.getBoolean(KEY_AUDITOR_DEEPSEEK, true);
        if (AiTabPoolManager.TAB_CLAUDE.equals(tabKey)) return mPrefs.getBoolean(KEY_AUDITOR_CLAUDE, false);
        if (AiTabPoolManager.TAB_CHATGPT.equals(tabKey)) return mPrefs.getBoolean(KEY_AUDITOR_CHATGPT, false);
        return false;
    }

    public void setAuditorEnabled(String tabKey, boolean enabled) {
        if (AiTabPoolManager.TAB_DEEPSEEK.equals(tabKey)) {
            mPrefs.edit().putBoolean(KEY_AUDITOR_DEEPSEEK, enabled).apply();
        } else if (AiTabPoolManager.TAB_CLAUDE.equals(tabKey)) {
            mPrefs.edit().putBoolean(KEY_AUDITOR_CLAUDE, enabled).apply();
        } else if (AiTabPoolManager.TAB_CHATGPT.equals(tabKey)) {
            mPrefs.edit().putBoolean(KEY_AUDITOR_CHATGPT, enabled).apply();
        }
    }

    public List<String> getActiveAuditorQueue() {
        List<String> queue = new ArrayList<>();
        if (isAuditorEnabled(AiTabPoolManager.TAB_DEEPSEEK)) queue.add(AiTabPoolManager.TAB_DEEPSEEK);
        if (isAuditorEnabled(AiTabPoolManager.TAB_CLAUDE)) queue.add(AiTabPoolManager.TAB_CLAUDE);
        if (isAuditorEnabled(AiTabPoolManager.TAB_CHATGPT)) queue.add(AiTabPoolManager.TAB_CHATGPT);
        return queue;
    }

    public void saveDetectedGeminiModels(List<String> models) {
        if (models == null || models.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < models.size(); i++) {
            if (i > 0) sb.append("||");
            sb.append(models.get(i));
        }
        mPrefs.edit().putString(KEY_DETECTED_MODELS, sb.toString()).apply();
    }

    public List<String> getAvailableGeminiModels() {
        Set<String> set = new LinkedHashSet<>();
        set.add("Gemini Neon Tinggi");
        set.add("Gemini Neon Tugas");
        set.add("Gemini 2.5 Pro");
        set.add("Gemini 2.5 Flash");

        String saved = mPrefs.getString(KEY_DETECTED_MODELS, "");
        if (!saved.isEmpty()) {
            set.addAll(Arrays.asList(saved.split("\\|\\|")));
        }
        return new ArrayList<>(set);
    }
}
