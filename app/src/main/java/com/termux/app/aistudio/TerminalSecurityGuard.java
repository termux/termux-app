package com.termux.app.aistudio;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Filter keamanan perintah terminal dan sanitasi karakter sebelum dieksekusi ke PTY.
 */
public final class TerminalSecurityGuard {

    private static final Pattern[] DANGEROUS_PATTERNS = new Pattern[] {
        Pattern.compile("\\brm\\s+[^\\n]*-[a-zA-Z]*[rR][a-zA-Z]*[fF]\\b"),
        Pattern.compile("\\brm\\s+[^\\n]*-[a-zA-Z]*[fF][a-zA-Z]*[rR]\\b"),
        Pattern.compile("\\brm\\s+[^\\n]*--no-preserve-root\\b"),
        Pattern.compile("\\brm\\s+-[a-zA-Z]*r[a-zA-Z]*\\s+(/\\s*$|/system|/data|/sdcard|\\$HOME|\\*)"),
        Pattern.compile("\\bmkfs(\\.[a-z0-9]+)?\\b"),
        Pattern.compile("\\bdd\\s+[^\\n]*of=/dev/"),
        Pattern.compile(":\\(\\)\\s*\\{\\s*:\\s*\\|\\s*:\\s*&\\s*\\}\\s*;\\s*:"),
        Pattern.compile("\\bchmod\\s+-R\\s+777\\s+/\\b"),
        Pattern.compile(">\\s*/dev/(sd[a-z]|block/|mmcblk)")
    };

    private TerminalSecurityGuard() {}

    public static String sanitizeCode(String raw) {
        if (raw == null) return "";
        return raw.replace('\u00A0', ' ')
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim();
    }

    public static boolean isShellLanguage(String language) {
        if (language == null || language.trim().isEmpty()) return true;
        String lower = language.toLowerCase(Locale.US);
        return lower.contains("sh")
            || lower.contains("bash")
            || lower.contains("shell")
            || lower.contains("zsh")
            || lower.contains("console")
            || lower.contains("termux");
    }

    /**
     * Mengembalikan alasan penolakan jika perintah berbahaya, atau null jika aman.
     */
    public static String findDangerReason(String command) {
        if (command == null || command.trim().isEmpty()) return null;
        for (Pattern pattern : DANGEROUS_PATTERNS) {
            if (pattern.matcher(command).find()) {
                return "Pola destruktif diblokir (" + pattern.pattern() + ")";
            }
        }
        return null;
    }
}
