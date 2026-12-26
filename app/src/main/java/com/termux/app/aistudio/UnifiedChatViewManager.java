package com.termux.app.aistudio;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Mengelola 1 Jendela Percakapan Gabungan (Unified Chat Room)
 * sehingga semua pesan Boss, Planner, Sidang Koreksi AI, dan status Terminal tampil rapi di 1 tempat.
 */
public class UnifiedChatViewManager {

    private static final int MAX_BUBBLES = 60;

    private final Context mContext;
    private final ScrollView mScrollView;
    private final LinearLayout mContainer;
    private final SimpleDateFormat mTimeFormat = new SimpleDateFormat("HH:mm", Locale.US);

    public UnifiedChatViewManager(Context context, ScrollView scrollView, LinearLayout container) {
        this.mContext = context;
        this.mScrollView = scrollView;
        this.mContainer = container;

        addSystemMessage("Termux AI Studio siap. Ketuk [Web/Login] di atas untuk login akun AI pertama kali, lalu ketik Perintah Boss di bawah.");
    }

    public void addBossMessage(String text) {
        addBubble("BOSS", text, "#1B3B2B", "#68D391", false);
    }

    public void addAiMessage(String senderTag, String text, String accentHex) {
        String display = text == null ? "" : text.trim();
        if (display.length() > 1600) {
            display = display.substring(0, 1600) + "\n... (dipotong untuk hemat layar)";
        }
        addBubble(senderTag, display, "#161E2E", accentHex, false);
    }

    public void addCodePreviewMessage(String senderTag, String code) {
        addBubble(senderTag + " -> TERMINAL", code, "#111722", "#90CDF4", true);
    }

    public void addSystemMessage(String text) {
        addBubble("SISTEM", text, "#1C1F26", "#A0AEC0", false);
    }

    public void addErrorMessage(String senderTag, String text) {
        addBubble(senderTag, text, "#2D161A", "#FC8181", false);
    }

    private void addBubble(String sender, String body, String bgHex, String accentHex, boolean monospace) {
        if (mContainer == null) return;

        if (mContainer.getChildCount() >= MAX_BUBBLES) {
            mContainer.removeViewAt(0);
        }

        LinearLayout card = new LinearLayout(mContext);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, dp(6));
        card.setLayoutParams(lp);
        card.setPadding(dp(8), dp(6), dp(8), dp(6));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(bgHex));
        bg.setCornerRadius(dp(6));
        bg.setStroke(dp(1), Color.parseColor(accentHex));
        card.setBackground(bg);

        TextView header = new TextView(mContext);
        header.setText(sender + "  •  " + mTimeFormat.format(new Date()));
        header.setTextColor(Color.parseColor(accentHex));
        header.setTextSize(10f);
        header.setTypeface(null, Typeface.BOLD);
        card.addView(header);

        TextView content = new TextView(mContext);
        content.setText(body);
        content.setTextColor(Color.parseColor("#E6EDF3"));
        content.setTextSize(monospace ? 11f : 12f);
        if (monospace) {
            content.setTypeface(Typeface.MONOSPACE);
        }
        content.setPadding(0, dp(3), 0, 0);
        content.setTextIsSelectable(true);
        card.addView(content);

        mContainer.addView(card);
        scrollToBottom();
    }

    public void scrollToBottom() {
        if (mScrollView == null) return;
        mScrollView.post(() -> mScrollView.fullScroll(View.FOCUS_DOWN));
    }

    private int dp(int value) {
        float density = mContext.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
