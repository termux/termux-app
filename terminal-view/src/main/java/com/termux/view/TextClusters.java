package com.termux.view;

import com.termux.terminal.TerminalRow;
import com.termux.terminal.TextStyle;
import com.termux.terminal.WcWidth;

/**
 * Finds cells which must be drawn together so that the font can shape them: Bengali text
 * (vowel signs and conjuncts) and multi code point emoji. The cell grid is not changed.
 */
final class TextClusters {

    private static final int ZWJ = 0x200D;

    private TextClusters() {}

    static boolean isBengali(int codePoint) {
        return codePoint >= 0x0980 && codePoint <= 0x09FF;
    }

    /** Vowel signs and other marks which belong to the syllable before them. */
    private static boolean isBengaliDependent(int codePoint) {
        return (codePoint >= 0x0981 && codePoint <= 0x0983) || codePoint == 0x09BC
            || (codePoint >= 0x09BE && codePoint <= 0x09CD) || codePoint == 0x09D7
            || codePoint == 0x09E2 || codePoint == 0x09E3 || codePoint == 0x09FE;
    }

    /** A virama or joiner makes the following letter part of the same conjunct. */
    private static boolean joinsNext(char c) {
        return c == 0x09CD || c == ZWJ || c == 0x200C;
    }

    private static boolean isRegionalIndicator(int codePoint) {
        return codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF;
    }

    private static boolean isSkinTone(int codePoint) {
        return codePoint >= 0x1F3FB && codePoint <= 0x1F3FF;
    }

    private static boolean isEmojiBase(int codePoint) {
        return (codePoint >= 0x1F300 && codePoint <= 0x1FAFF) || (codePoint >= 0x2600 && codePoint <= 0x27BF);
    }

    /**
     * When a line wraps inside a syllable, for example before a vowel sign, the start of the next
     * row belongs to the last syllable of this one.
     *
     * @return {@code {columns, chars}} of that continuation at the start of {@code next}, both zero
     * if there is none.
     */
    static int[] continuation(TerminalRow row, TerminalRow next, int columns) {
        final char[] line = next.mText;
        final int used = next.getSpaceUsed();
        int column = 0;
        int index = 0;
        if (row.getSpaceUsed() > 0) {
            char previous = row.mText[row.getSpaceUsed() - 1];
            // All Bengali characters are in the basic plane, so a single char identifies them.
            while (isBengali(previous) || previous == ZWJ || previous == 0x200C) {
                if (column >= columns || index >= used) break;
                final int codePoint = Character.codePointAt(line, index, used);
                if (!isBengali(codePoint) || !(isBengaliDependent(codePoint) || joinsNext(previous))) break;
                column += Math.max(0, WcWidth.width(codePoint));
                index++;
                while (index < used && WcWidth.width(line, index) <= 0) index++;
                previous = line[index - 1];
            }
        }
        return new int[]{column, index};
    }

    /**
     * The syllables of a cluster found by {@link #find}, as {@code {column, charIndex}} pairs. The
     * cursor and selection are placed at syllable boundaries of the shaped text.
     */
    static int[][] syllables(TerminalRow row, int column, int charIndex, int endIndex) {
        final char[] line = row.mText;
        int[][] result = new int[endIndex - charIndex][];
        int count = 0;
        int index = charIndex;
        while (index < endIndex) {
            final int codePoint = Character.codePointAt(line, index, endIndex);
            if (index == charIndex || (isBengali(codePoint) && !isBengaliDependent(codePoint) && !joinsNext(line[index - 1])))
                result[count++] = new int[]{column, index};
            column += Math.max(0, WcWidth.width(codePoint));
            index += Character.charCount(codePoint);
        }
        return java.util.Arrays.copyOf(result, count);
    }

    /**
     * @return {@code {endColumn, endCharIndex}} of the cluster starting at the given cell, or
     * {@code null} if the cell should be drawn the normal way.
     */
    static int[] find(TerminalRow row, int column, int charIndex, int columns) {
        final char[] line = row.mText;
        final int used = row.getSpaceUsed();
        if (charIndex >= used) return null;
        final int first = Character.codePointAt(line, charIndex, used);
        final boolean bengali = isBengali(first);
        if (!bengali && !isEmojiBase(first) && !isRegionalIndicator(first)) return null;

        final long style = row.getStyle(column);
        int endColumn = column;
        int index = charIndex;
        int parts = 0;
        while (endColumn < columns && index < used) {
            final int codePoint = Character.codePointAt(line, index, used);
            if (endColumn > column) {
                if (row.getStyle(endColumn) != style) break;
                if (bengali) {
                    // A whole word at once, so that all letters get the same scale and the headline is unbroken.
                    if (!isBengali(codePoint)) break;
                } else {
                    final boolean joined = line[index - 1] == ZWJ && isEmojiBase(codePoint);
                    final boolean flag = parts == 1 && isRegionalIndicator(first) && isRegionalIndicator(codePoint);
                    if (!joined && !flag && !isSkinTone(codePoint)) break;
                }
            }
            endColumn += Math.max(1, WcWidth.width(codePoint));
            index += Character.charCount(codePoint);
            // Keep trailing zero width code points (virama, ZWJ, variation selector) with their cell.
            while (index < used && WcWidth.width(line, index) <= 0)
                index += Character.isHighSurrogate(line[index]) ? 2 : 1;
            parts++;
        }

        // A lone emoji is already handled correctly by the normal path.
        if (!bengali && parts < 2) return null;
        return new int[]{Math.min(endColumn, columns), index};
    }
}
