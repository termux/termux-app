package com.termux.view;

import com.termux.terminal.WcWidth;

import java.text.Bidi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Visual (bidi aware) layout of a single terminal row.
 *
 * Terminal rows are stored in logical order, with every cell occupying one (or two for wide
 * characters) columns. For right-to-left scripts such as Arabic the cells have to be reordered
 * and drawn from right to left, otherwise the text is rendered mirrored and with unjoined
 * glyphs. This class splits a row into runs of a single bidi level, orders those runs visually
 * and exposes the mapping between logical columns and visual columns which is needed to place
 * the cursor and the selection correctly.
 *
 * Only pure Java APIs are used so that the layout can be unit tested on the JVM.
 */
final class BidiRowLayout {

    /** A run of the row with a single bidi level. */
    static final class Run {
        /** Index of the first java char of this run in the row text. */
        final int charStart;
        /** Number of java chars of this run. */
        final int charCount;
        /** First logical column of this run. */
        final int columnStart;
        /** Logical column after the last column of this run. */
        final int columnEnd;
        /** Bidi embedding level of this run. */
        final int level;
        /** First visual column of this run, filled in after the runs have been reordered. */
        int visualColumnStart;

        Run(int charStart, int charCount, int columnStart, int columnEnd, int level) {
            this.charStart = charStart;
            this.charCount = charCount;
            this.columnStart = columnStart;
            this.columnEnd = columnEnd;
            this.level = level;
        }

        boolean isRtl() {
            return (level & 1) != 0;
        }
    }

    /** The runs of the row in visual order, from the left edge of the screen to the right. */
    final List<Run> runs;
    /** Index of the first java char of each column (including its combining characters), -1 for the second half of a wide character. */
    final int[] columnCharStart;
    /** Number of java chars of each column, 0 for the second half of a wide character. */
    final int[] columnCharCount;
    /** Number of columns occupied by the cell starting at the column, 0 for the second half of a wide character. */
    final int[] columnWidth;
    /** Visual column of each logical column. */
    final int[] visualColumn;
    /** Bidi base level of the row, 1 means the row is laid out right to left. */
    final int baseLevel;

    private BidiRowLayout(List<Run> runs, int[] columnCharStart, int[] columnCharCount, int[] columnWidth,
                          int[] visualColumn, int baseLevel) {
        this.runs = runs;
        this.columnCharStart = columnCharStart;
        this.columnCharCount = columnCharCount;
        this.columnWidth = columnWidth;
        this.visualColumn = visualColumn;
        this.baseLevel = baseLevel;
    }

    /** Whether the given text contains at least one strong right-to-left character. */
    static boolean containsRtl(char[] text, int textLength) {
        for (int i = 0; i < textLength; ) {
            final char c = text[i];
            final int codePoint = (Character.isHighSurrogate(c) && i + 1 < textLength)
                ? Character.toCodePoint(c, text[i + 1]) : c;
            final int directionality = Character.getDirectionality(codePoint);
            if (directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                return true;
            }
            i += Character.charCount(codePoint);
        }
        return false;
    }

    static BidiRowLayout compute(char[] text, int textLength, int columns) {
        final int[] columnCharStart = new int[columns];
        final int[] columnCharCount = new int[columns];
        final int[] columnWidth = new int[columns];

        int charIndex = 0;
        int column = 0;
        while (column < columns) {
            int start = charIndex;
            int width = 1;
            int count = 0;

            if (charIndex < textLength) {
                final char c = text[charIndex];
                final boolean highSurrogate = Character.isHighSurrogate(c) && charIndex + 1 < textLength;
                final int codePoint = highSurrogate ? Character.toCodePoint(c, text[charIndex + 1]) : c;
                width = Math.max(WcWidth.width(codePoint), 1);
                count = Math.min(Character.charCount(codePoint), textLength - charIndex);
                charIndex += count;

                // Eat the combining characters so that they are drawn with their base character.
                while (charIndex < textLength) {
                    if (WcWidth.width(text, charIndex) > 0) break;
                    final int next = Character.isHighSurrogate(text[charIndex]) ? 2 : 1;
                    if (charIndex + next > textLength) break;
                    count += next;
                    charIndex += next;
                }
            }

            columnCharStart[column] = start;
            columnCharCount[column] = count;
            columnWidth[column] = width;

            if (width == 2 && column + 1 < columns) {
                // Second half of a wide character.
                columnCharStart[column + 1] = -1;
                columnCharCount[column + 1] = 0;
                columnWidth[column + 1] = 0;
                column++;
            }
            column++;
        }

        final Bidi bidi = new Bidi(text, 0, null, 0, textLength, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        final int baseLevel = bidi.getBaseLevel();

        final int[] columnLevel = new int[columns];
        int lastLevel = baseLevel;
        for (int c = 0; c < columns; c++) {
            final int start = columnCharStart[c];
            final int level;
            if (start < 0) {
                // Second half of a wide character, belongs to the previous cell.
                level = lastLevel;
            } else if (start < textLength) {
                level = bidi.getLevelAt(start);
            } else {
                level = baseLevel;
            }
            columnLevel[c] = level;
            lastLevel = level;
        }

        final List<Run> logicalRuns = new ArrayList<>();
        int runStartColumn = 0;
        for (int c = 1; c <= columns; c++) {
            if (c < columns && columnLevel[c] == columnLevel[runStartColumn]) continue;

            final int startChar = Math.max(columnCharStart[runStartColumn], 0);
            int endChar = textLength;
            if (c < columns && columnCharStart[c] >= 0) {
                endChar = Math.min(columnCharStart[c], textLength);
            }
            logicalRuns.add(new Run(startChar, endChar - startChar, runStartColumn, c, columnLevel[runStartColumn]));
            runStartColumn = c;
        }

        // Reorder the runs visually, as described by the unicode bidi algorithm (rule L2). The
        // java Bidi class always returns the runs in logical order.
        final List<Run> visualRuns = new ArrayList<>(logicalRuns);
        int maxLevel = 0;
        for (Run run : visualRuns) maxLevel = Math.max(maxLevel, run.level);
        for (int level = maxLevel; level >= 1; level--) {
            int i = 0;
            while (i < visualRuns.size()) {
                if (visualRuns.get(i).level < level) {
                    i++;
                    continue;
                }
                int j = i;
                while (j < visualRuns.size() && visualRuns.get(j).level >= level) j++;
                Collections.reverse(visualRuns.subList(i, j));
                i = j;
            }
        }

        final int[] visualColumn = new int[columns];
        int nextVisualColumn = 0;
        for (Run run : visualRuns) {
            run.visualColumnStart = nextVisualColumn;
            final int runWidth = runWidth(run, columnWidth);
            int v = run.isRtl() ? nextVisualColumn + runWidth : nextVisualColumn;
            for (int c = run.columnStart; c < run.columnEnd; c++) {
                final int width = columnWidth[c];
                if (width <= 0) continue;
                if (run.isRtl()) {
                    v -= width;
                    visualColumn[c] = v;
                    if (width == 2 && c + 1 < columns) visualColumn[c + 1] = v + 1;
                } else {
                    visualColumn[c] = v;
                    if (width == 2 && c + 1 < columns) visualColumn[c + 1] = v + 1;
                    v += width;
                }
            }
            nextVisualColumn += runWidth;
        }

        return new BidiRowLayout(visualRuns, columnCharStart, columnCharCount, columnWidth, visualColumn, baseLevel);
    }

    private static int runWidth(Run run, int[] columnWidth) {
        int width = 0;
        for (int c = run.columnStart; c < run.columnEnd; c++) width += columnWidth[c];
        return width;
    }

}
