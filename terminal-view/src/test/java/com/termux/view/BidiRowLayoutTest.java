package com.termux.view;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BidiRowLayoutTest {

    private static char[] row(String content, int columns) {
        StringBuilder builder = new StringBuilder(content);
        while (builder.length() < columns) builder.append(' ');
        return builder.toString().toCharArray();
    }

    @Test
    public void asciiRowsDoNotNeedBidiLayout() {
        char[] text = row("ls -la /sdcard", 20);
        assertFalse(BidiRowLayout.containsRtl(text, 20));
        assertTrue(BidiRowLayout.containsRtl(row("مرحبا", 20), 20));
    }

    @Test
    public void arabicRowIsMirroredAndRightAligned() {
        int columns = 10;
        char[] text = row("مرحبا", columns);
        BidiRowLayout layout = BidiRowLayout.compute(text, columns, columns);

        assertEquals(1, layout.baseLevel);
        assertEquals(1, layout.runs.size());
        assertTrue(layout.runs.get(0).isRtl());
        assertEquals(0, layout.runs.get(0).visualColumnStart);

        // The first logical character is drawn at the right edge, trailing blanks end up at the left.
        assertEquals(9, layout.visualColumn[0]);
        assertEquals(8, layout.visualColumn[1]);
        assertEquals(4, layout.visualColumn[5]);
        assertEquals(0, layout.visualColumn[9]);
    }

    @Test
    public void leftToRightRowKeepsPositionsOfItsRtlPart() {
        int columns = 12;
        char[] text = row("abc مرحبا", columns);
        BidiRowLayout layout = BidiRowLayout.compute(text, columns, columns);

        assertEquals(0, layout.baseLevel);
        assertEquals(3, layout.runs.size());
        assertEquals(0, layout.runs.get(0).visualColumnStart);

        assertEquals(0, layout.visualColumn[0]);
        assertEquals(8, layout.visualColumn[4]);
        assertEquals(4, layout.visualColumn[8]);
        assertEquals(9, layout.visualColumn[9]);
        assertEquals(11, layout.visualColumn[11]);
    }

    @Test
    public void rightToLeftRowReordersItsLatinPart() {
        int columns = 14;
        char[] text = row("مرحبا abc", columns);
        BidiRowLayout layout = BidiRowLayout.compute(text, columns, columns);

        assertEquals(1, layout.baseLevel);
        assertEquals(3, layout.runs.size());

        // Visual order: trailing blanks, then the latin word, then the arabic word at the right edge.
        assertTrue(layout.runs.get(0).isRtl());
        assertFalse(layout.runs.get(1).isRtl());
        assertTrue(layout.runs.get(2).isRtl());
        assertEquals(0, layout.runs.get(0).visualColumnStart);
        assertEquals(5, layout.runs.get(1).visualColumnStart);
        assertEquals(8, layout.runs.get(2).visualColumnStart);

        assertEquals(13, layout.visualColumn[0]);
        assertEquals(8, layout.visualColumn[5]);
        assertEquals(5, layout.visualColumn[6]);
        assertEquals(7, layout.visualColumn[8]);
        assertEquals(4, layout.visualColumn[9]);
        assertEquals(0, layout.visualColumn[13]);
    }

    @Test
    public void wideCharactersKeepTheirColumns() {
        int columns = 12;
        char[] text = row("مرحبا 世界", columns);
        BidiRowLayout layout = BidiRowLayout.compute(text, columns, columns);

        int totalColumns = 0;
        for (BidiRowLayout.Run run : layout.runs) {
            for (int c = run.columnStart; c < run.columnEnd; c++) totalColumns += layout.columnWidth[c];
        }
        assertEquals(columns, totalColumns);

        // The wide characters occupy two columns each, the second half is not a separate cell.
        int worldColumn = 6;
        assertEquals(2, layout.columnWidth[worldColumn]);
        assertEquals(0, layout.columnWidth[worldColumn + 1]);
        assertEquals(-1, layout.columnCharStart[worldColumn + 1]);
        assertEquals(layout.visualColumn[worldColumn] + 1, layout.visualColumn[worldColumn + 1]);
    }
}
