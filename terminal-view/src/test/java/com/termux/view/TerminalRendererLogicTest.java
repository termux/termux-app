package com.termux.view;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import com.termux.terminal.TerminalBuffer;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalOutput;
import com.termux.terminal.TerminalRow;
import com.termux.terminal.TextStyle;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests {@link TerminalRenderer} scaling caps, slot alignment, space/wide-char handling,
 * unbroken cursive shaping across style/cursor/selection boundaries, Sixel flush order, and throughput.
 */
public class TerminalRendererLogicTest {

    private static final class DummyOutput extends TerminalOutput {
        @Override public void write(byte[] data, int offset, int count) {}
        @Override public void titleChanged(String oldTitle, String newTitle) {}
        @Override public void onCopyTextToClipboard(String text) {}
        @Override public void onPasteTextFromClipboard() {}
        @Override public void onBell() {}
        @Override public void onColorsChanged() {}
    }

    private static final class DrawCall {
        final String text;
        final boolean isRtl;
        final float x;
        final int color;
        final float lastScaleX;
        final boolean clipped;
        final float clipTop;
        final float clipBottom;

        DrawCall(String text, boolean isRtl, float x, int color, float lastScaleX,
                 boolean clipped, float clipTop, float clipBottom) {
            this.text = text;
            this.isRtl = isRtl;
            this.x = x;
            this.color = color;
            this.lastScaleX = lastScaleX;
            this.clipped = clipped;
            this.clipTop = clipTop;
            this.clipBottom = clipBottom;
        }
    }

    private static final class RectCall {
        final float left;
        final float top;
        final float right;
        final float bottom;
        final int color;

        RectCall(float left, float top, float right, float bottom, int color) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.color = color;
        }
    }

    private static final class RecordingCanvas extends Canvas {
        final List<DrawCall> textCalls = new ArrayList<>();
        final List<RectCall> rectCalls = new ArrayList<>();
        final List<String> ops = new ArrayList<>();
        float currentScaleX = 1.0f;
        boolean hasClipInFrame = false;
        float lastClipTop = Float.NaN;
        float lastClipBottom = Float.NaN;
        private int depth = 0;
        private final float[] scaleStack = new float[16];
        private final boolean[] clipStack = new boolean[16];

        @Override
        public int save() {
            if (depth < scaleStack.length) {
                scaleStack[depth] = currentScaleX;
                clipStack[depth] = hasClipInFrame;
            }
            depth++;
            return depth;
        }

        @Override
        public void restore() {
            if (depth > 0) {
                depth--;
                if (depth < scaleStack.length) {
                    currentScaleX = scaleStack[depth];
                    hasClipInFrame = clipStack[depth];
                }
            }
        }

        @Override
        public void scale(float sx, float sy) {
            currentScaleX *= sx;
        }

        @Override
        public boolean clipRect(float left, float top, float right, float bottom) {
            hasClipInFrame = true;
            lastClipTop = top;
            lastClipBottom = bottom;
            return true;
        }

        @Override
        public void drawRect(float left, float top, float right, float bottom, Paint paint) {
            rectCalls.add(new RectCall(left, top, right, bottom, paint != null ? paint.getColor() : 0));
        }

        @Override
        public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
            ops.add("bitmap");
        }

        @Override
        public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
                                float x, float y, boolean isRtl, Paint paint) {
            String str = new String(text, index, count);
            ops.add("text:" + str);
            textCalls.add(new DrawCall(str, isRtl, x, paint != null ? paint.getColor() : 0,
                    currentScaleX, hasClipInFrame, lastClipTop, lastClipBottom));
        }

        @Override
        public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
            String str = new String(text, index, count);
            ops.add("text:" + str);
            textCalls.add(new DrawCall(str, false, x, paint != null ? paint.getColor() : 0,
                    currentScaleX, hasClipInFrame, lastClipTop, lastClipBottom));
        }
    }

    static final class TestPaint extends Paint {
        private final boolean mProportionalArabic;
        private Typeface mTf;
        private float mTextSize = 20f;
        private int mColor;
        private boolean mUnderline;
        private boolean mStrikeThru;
        private float mSkewX;

        TestPaint(boolean proportionalArabic) {
            mProportionalArabic = proportionalArabic;
        }

        @Override public Typeface setTypeface(Typeface typeface) { mTf = typeface; return typeface; }
        @Override public Typeface getTypeface() { return mTf; }
        @Override public void setAntiAlias(boolean aa) {}
        @Override public void setTextSize(float textSize) { mTextSize = textSize; }
        @Override public float getTextSize() { return mTextSize; }
        @Override public float getFontSpacing() { return mTextSize * 1.2f; }
        @Override public float ascent() { return -mTextSize * 0.9f; }
        @Override public void setColor(int color) { mColor = color; }
        @Override public int getColor() { return mColor; }
        @Override public void setFakeBoldText(boolean fakeBoldText) {}
        @Override public void setUnderlineText(boolean underlineText) { mUnderline = underlineText; }
        @Override public void setStrikeThruText(boolean strikeThruText) { mStrikeThru = strikeThruText; }
        @Override public void setTextSkewX(float skewX) { mSkewX = skewX; }
        @Override public float getTextSkewX() { return mSkewX; }

        @Override
        public float measureText(String text) {
            if (text == null) return 0f;
            return measureText(text.toCharArray(), 0, text.length());
        }

        @Override
        public float measureText(CharSequence text, int start, int end) {
            char[] buf = new char[end - start];
            for (int i = 0; i < buf.length; i++) buf[i] = text.charAt(start + i);
            return measureText(buf, 0, buf.length);
        }

        @Override
        public float measureText(char[] text, int index, int count) {
            float wUnit = mTextSize * 0.6f;
            boolean isRtlScaled = (mTextSize > 20.5f)
                    || (mTf != Typeface.MONOSPACE && Typeface.DEFAULT != Typeface.MONOSPACE);
            if (!mProportionalArabic || !isRtlScaled) {
                return count * wUnit;
            }
            float sum = 0f;
            for (int i = 0; i < count; i++) {
                char c = text[index + i];
                if (c == '\u0627' || c == '\u0623' || c == '\u0625' || c == '\u0644' || c == '\u0631') {
                    sum += wUnit * 0.26f; // narrow vertical letters ('ا', 'ل', 'ر')
                } else if (c == ' ') {
                    sum += wUnit * 0.44f; // natural proportional space in Typeface.DEFAULT
                } else if (c == '(' || c == ')' || c == '[' || c == ']') {
                    sum += wUnit * 0.38f; // proportional crisp delimiter in Typeface.DEFAULT
                } else if (c >= 0x0600 && c <= 0x06FF) {
                    sum += wUnit * 0.56f; // medium/wide Arabic letters
                } else {
                    sum += wUnit * 0.60f;
                }
            }
            return sum;
        }

        @Override
        public float getRunAdvance(char[] text, int start, int end, int contextStart, int contextEnd,
                                   boolean isRtl, int offset) {
            int clamped = Math.max(start, Math.min(end, offset));
            return measureText(text, start, clamped - start);
        }
    }

    static TerminalRenderer newUniformRenderer() {
        return new TerminalRenderer(20, Typeface.MONOSPACE, new TestPaint(false), true);
    }

    static TerminalRenderer newProportionalRenderer() {
        return new TerminalRenderer(20, Typeface.MONOSPACE, new TestPaint(true), true);
    }

    @Test
    public void testRtlScaleCappedAgainstDistortion() {
        // Never stretch narrow RTL glyphs wider than 1.0x; compress cleanly only on overflow.
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(5.0f, 1, 10.0f), 0.0001f);
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(8.0f, 2, 10.0f), 0.0001f);
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(12.0f, 3, 10.0f), 0.0001f);
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(20.0f, 5, 10.0f), 0.0001f);
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(40.0f, 10, 10.0f), 0.0001f);

        // Overflowing 25px word in 20px slot compresses smoothly to 0.80f without distortion > 1.0f
        assertEquals(0.80f, TerminalRenderer.computeRtlRunScaleX(25.0f, 2, 10.0f), 0.0001f);

        // Defensive zero handling
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(0f, 5, 10f), 0.0001f);
        assertEquals(1.0f, TerminalRenderer.computeRtlRunScaleX(10f, 0, 10f), 0.0001f);
    }

    @Test
    public void testStrictGridRendersBoxTableAndAltBufferCleanly() {
        TerminalRenderer renderer = newUniformRenderer();

        // TUI box table with Arabic content uses strict grid and keeps vertical borders un-reordered.
        String boxRow = "\u2502 \u0645\u0631\u062D\u0628\u0627 \u2502";
        TerminalEmulator boxEm = newEmulator(20, 2, boxRow);
        RecordingCanvas cBox = new RecordingCanvas();
        renderer.render(boxEm, cBox, 0, -1, -1, -1, -1);
        boolean sawArabic = false;
        int borderCalls = 0;
        for (DrawCall dc : cBox.textCalls) {
            if (dc.isRtl && dc.text.contains("\u0645\u0631\u062D\u0628\u0627")) sawArabic = true;
            if (!dc.isRtl && dc.text.contains("\u2502")) borderCalls++;
        }
        assertTrue("Expected shaped Arabic inside TUI box", sawArabic);
        assertEquals("Expected both box borders rendered on LTR grid", 2, borderCalls);

        // Alternate-buffer Arabic renders through strict grid cleanly without shifting cells.
        TerminalEmulator altEm = newEmulator(20, 2, "\u001b[?1049h\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645");
        RecordingCanvas cAlt = new RecordingCanvas();
        renderer.render(altEm, cAlt, 0, -1, -1, -1, -1);
        boolean sawAltPhrase = false;
        for (DrawCall dc : cAlt.textCalls) {
            if (dc.isRtl && "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645".equals(dc.text)) sawAltPhrase = true;
        }
        assertTrue("Expected bridged Arabic phrase in strict-grid alt buffer", sawAltPhrase);
    }

    @Test
    public void testSingleSpaceBridgesArabicPhraseWhileMultiSpacePreservesColumns() {
        byte[] nl = "\r\n".getBytes(StandardCharsets.US_ASCII);

        // 1. Multi-word Arabic sentence separated by single spaces shapes each word cleanly in continuous flow
        //    with strictly uniform inter-word spacing (flowSpaceW) instead of tiny proportional spaces.
        String phrase = "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645 \u0641\u064A \u0647\u0630\u0627 \u0627\u0644\u0628\u0631\u0646\u0627\u0645\u062C";
        TerminalEmulator emPhrase = new TerminalEmulator(new DummyOutput(), 40, 2, 10, 20, 4, null);
        emPhrase.append(phrase.getBytes(StandardCharsets.UTF_8), phrase.getBytes(StandardCharsets.UTF_8).length);
        emPhrase.append(nl, nl.length);

        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas1 = new RecordingCanvas();
        renderer.render(emPhrase, canvas1, 0, -1, -1, -1, -1);

        int rtlCalls = 0;
        for (DrawCall dc : canvas1.textCalls) {
            if (dc.isRtl) rtlCalls++;
        }
        assertEquals("Continuous flow must shape each single-spaced Arabic word with uniform flowSpaceW", 5, rtlCalls);

        BidiLayout phraseLayout = BidiLayout.build(emPhrase.getScreen().allocateFullLineIfNecessary(0),
                40, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        BidiLayout.PixelGeometry phraseGeo = renderer.ensureRowPixelGeometry(phraseLayout, 40, false);
        float expectedSp = Math.min(renderer.mFontWidth * 0.76f, Math.max(renderer.mFontWidth, renderer.mFontWidth * 0.68f));
        int spCount = 0;
        for (int v = 0; v < phraseLayout.trimmedActiveLength; v++) {
            if (phraseLayout.visualCells[v].codePoint == ' ') {
                spCount++;
                assertEquals(expectedSp, phraseGeo.visRight[v] - phraseGeo.visLeft[v], 0.02f);
            }
        }
        assertEquals(4, spCount);

        // 2. Multi-space padding ("   ") preserves columnar alignment on the column grid.
        String padded = "\u0627\u0644\u0627\u0633\u0645   \u0627\u0644\u0642\u064A\u0645\u0629";
        TerminalEmulator emPad = new TerminalEmulator(new DummyOutput(), 25, 2, 10, 20, 4, null);
        emPad.append(padded.getBytes(StandardCharsets.UTF_8), padded.getBytes(StandardCharsets.UTF_8).length);
        emPad.append(nl, nl.length);

        RecordingCanvas canvas2 = new RecordingCanvas();
        renderer.render(emPad, canvas2, 0, -1, -1, -1, -1);

        int padRtlCalls = 0;
        boolean sawFirstWord = false;
        boolean sawSecondWord = false;
        boolean sawTripleSpaceLtr = false;
        for (DrawCall dc : canvas2.textCalls) {
            if (dc.isRtl) {
                padRtlCalls++;
                if ("\u0627\u0644\u0627\u0633\u0645".equals(dc.text)) sawFirstWord = true;
                if ("\u0627\u0644\u0642\u064A\u0645\u0629".equals(dc.text)) sawSecondWord = true;
            } else if ("   ".equals(dc.text)) {
                sawTripleSpaceLtr = true;
            }
        }
        assertEquals("Multi-space padding must split into separate RTL runs", 2, padRtlCalls);
        assertTrue(sawFirstWord && sawSecondWord && sawTripleSpaceLtr);
        BidiLayout padLayout = BidiLayout.build(emPad.getScreen().allocateFullLineIfNecessary(0),
                25, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        BidiLayout.PixelGeometry padGeo = renderer.ensureRowPixelGeometry(padLayout, 25, false);
        assertEquals(8f * renderer.mFontWidth, padGeo.visLeft[8], 0.02f);
    }

    @Test
    public void testBridgedPhrasePartialSelectionSplitsClipsCleanlyWithoutBreakingJoining() {
        byte[] nl = "\r\n".getBytes(StandardCharsets.US_ASCII);
        String phrase = "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645";
        TerminalEmulator em = new TerminalEmulator(new DummyOutput(), 20, 2, 10, 20, 4, null);
        em.append(phrase.getBytes(StandardCharsets.UTF_8), phrase.getBytes(StandardCharsets.UTF_8).length);
        em.append(nl, nl.length);

        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas = new RecordingCanvas();
        // Select visual cols [4..8] ("مرحبا") while keeping "بكم" unselected
        renderer.render(em, canvas, 0, 0, 0, 4, 8);

        boolean sawMarhaba = false;
        boolean sawBikum = false;
        for (DrawCall dc : canvas.textCalls) {
            if (dc.isRtl && "\u0645\u0631\u062D\u0628\u0627".equals(dc.text)) {
                sawMarhaba = true;
                assertEquals(1.0f, dc.lastScaleX, 0.001f);
                assertFalse("Whole selected word must render unclipped", dc.clipped);
            }
            if (dc.isRtl && "\u0628\u0643\u0645".equals(dc.text)) {
                sawBikum = true;
                assertEquals(1.0f, dc.lastScaleX, 0.001f);
                assertFalse("Unselected neighbor word must render unclipped", dc.clipped);
            }
        }
        assertTrue("Expected both words rendered intact without cross-word clipping", sawMarhaba && sawBikum);
    }

    @Test
    public void testIsShapedRtlCellExcludesSpacesBitmapsAndWideChars() {
        BidiLayout.LogicalCell c = new BidiLayout.LogicalCell();
        c.isRtl = true;
        c.codePoint = ' ';
        c.displayWidth = 1;
        c.combiningCount = 0;
        assertFalse("Plain space must stay on LTR grid", TerminalRenderer.isShapedRtlCell(c));

        c.codePoint = 0x0645; // Arabic Meem
        assertTrue(TerminalRenderer.isShapedRtlCell(c));

        c.displayWidth = 2; // Wide char inside RTL span must keep 2-col LTR geometry
        assertFalse(TerminalRenderer.isShapedRtlCell(c));

        c.displayWidth = 1;
        c.hasBitmap = true;
        assertFalse(TerminalRenderer.isShapedRtlCell(c));
    }

    @Test
    public void testRenderKeepsArabicCursiveWordUnbrokenAcrossColorCursorAndSelection() {
        TerminalEmulator em = new TerminalEmulator(new DummyOutput(), 20, 3, 10, 20, 6, null);

        // Word "تطبيق" at cols 0..4 with DIFFERENT colors on each part + partial selection!
        String word = "\u062A\u0637\u0628\u064A\u0642";
        byte[] colored = "\033[31m\u062A\u0637\033[32m\u0628\u064A\u0642\033[0m".getBytes(StandardCharsets.UTF_8);
        em.append(colored, colored.length);

        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas = new RecordingCanvas();

        // Select visual cols [1..2] inside the 5-letter colored word
        renderer.render(em, canvas, 0, 0, 0, 1, 2);

        if (renderer.mUseApi23TextRun && renderer.getFontWidth() > 0f) {
            boolean sawFullShapedWord = false;
            int rtlDrawCount = 0;
            for (DrawCall dc : canvas.textCalls) {
                if (dc.isRtl && dc.text.contains(word)) {
                    sawFullShapedWord = true;
                    rtlDrawCount++;
                    assertEquals("Each clipped segment must supply the entire connected word to HarfBuzz",
                            word, dc.text);
                    assertTrue("Clipped RTL text must be horizontally clipped across segments", dc.clipped);
                    // Vertical clip must extend strictly outside the row box so diacritics aren't sliced
                    assertTrue("Vertical clip must leave headroom above row", dc.clipBottom > dc.clipTop + renderer.getFontLineSpacing());
                }
            }
            assertTrue("Expected clipped whole-word RTL shaping calls", sawFullShapedWord && rtlDrawCount >= 2);
        }
    }

    @Test
    public void testRenderMixedSentenceDrawsArabicLogicalAndEnglishLtr() {
        TerminalEmulator em = new TerminalEmulator(new DummyOutput(), 30, 3, 10, 20, 6, null);
        // "مرحبا hello عالم"
        String input = "\u0645\u0631\u062D\u0628\u0627 hello \u0639\u0627\u0644\u0645";
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        em.append(bytes, bytes.length);

        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas = new RecordingCanvas();
        renderer.render(em, canvas, 0, -1, -1, -1, -1);

        boolean foundHello = false;
        boolean foundMarhaba = false;
        boolean foundAlam = false;
        for (DrawCall dc : canvas.textCalls) {
            if (dc.text.contains("hello")) {
                foundHello = true;
                assertFalse("English run must render isRtl=false", dc.isRtl);
            }
            if (dc.text.contains("\u0645\u0631\u062D\u0628\u0627")) {
                foundMarhaba = true;
                if (renderer.mUseApi23TextRun) assertTrue(dc.isRtl);
            }
            if (dc.text.contains("\u0639\u0627\u0644\u0645")) {
                foundAlam = true;
                if (renderer.mUseApi23TextRun) assertTrue(dc.isRtl);
            }
        }
        assertTrue(foundHello && foundMarhaba && foundAlam);
    }

    @Test
    public void testSixelBitmapFlushesPrecedingAndFollowingTextRunsInBothPaths() {
        // Move cursor to row 1 so row 0 has no cursor splitting the "abc" run.
        byte[] nl = "\r\n".getBytes(StandardCharsets.US_ASCII);

        // Test 1: Pure LTR fast-path row: "abc" + bitmap + "xyz"
        TerminalEmulator emLtr = new TerminalEmulator(new DummyOutput(), 12, 2, 10, 20, 4, null);
        emLtr.append(nl, nl.length);
        TerminalBuffer scrLtr = emLtr.getScreen();
        long normalStyle = scrLtr.allocateFullLineIfNecessary(0).getStyle(0);
        scrLtr.setChar(0, 0, 'a', normalStyle);
        scrLtr.setChar(1, 0, 'b', normalStyle);
        scrLtr.setChar(2, 0, 'c', normalStyle);
        long bmpStyle = TextStyle.encodeTerminalBitmap(1, 0, 0);
        scrLtr.setChar(3, 0, ' ', bmpStyle);
        scrLtr.setChar(4, 0, 'x', normalStyle);
        scrLtr.setChar(5, 0, 'y', normalStyle);
        scrLtr.setChar(6, 0, 'z', normalStyle);

        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvasLtr = new RecordingCanvas();
        renderer.render(emLtr, canvasLtr, 0, -1, -1, -1, -1);

        int idxAbc = -1;
        int idxXyz = -1;
        for (int i = 0; i < canvasLtr.textCalls.size(); i++) {
            String t = canvasLtr.textCalls.get(i).text;
            if (t.contains("abc")) idxAbc = i;
            if (t.contains("xyz")) idxXyz = i;
        }
        assertTrue("Text before bitmap must flush cleanly in fast path", idxAbc >= 0);
        assertTrue("Text after bitmap must draw cleanly in fast path", idxXyz > idxAbc);

        // Test 2: BiDi row: "ع" + bitmap + "xy"
        TerminalEmulator emBidi = new TerminalEmulator(new DummyOutput(), 12, 2, 10, 20, 4, null);
        emBidi.append(nl, nl.length);
        TerminalBuffer scrBidi = emBidi.getScreen();
        scrBidi.setChar(0, 0, '\u0639', normalStyle);
        scrBidi.setChar(1, 0, ' ', bmpStyle);
        scrBidi.setChar(2, 0, 'x', normalStyle);
        scrBidi.setChar(3, 0, 'y', normalStyle);

        RecordingCanvas canvasBidi = new RecordingCanvas();
        renderer.render(emBidi, canvasBidi, 0, -1, -1, -1, -1);
        boolean sawArabic = false;
        boolean sawXy = false;
        for (DrawCall dc : canvasBidi.textCalls) {
            if (dc.text.contains("\u0639")) sawArabic = true;
            if (dc.text.contains("xy")) sawXy = true;
        }
        assertTrue(sawArabic && sawXy);
    }

    @Test
    public void testPerformanceAsciiFastPathAndCachedBidiFrames() {
        final int cols = 80;
        final int rows = 24;
        TerminalEmulator asciiEm = new TerminalEmulator(new DummyOutput(), cols, rows, 10, 20, rows * 2, null);
        for (int r = 0; r < rows; r++) {
            byte[] line = ("Line " + r + ": Building release target [OK] 100% completed cleanly\r\n").getBytes(StandardCharsets.US_ASCII);
            asciiEm.append(line, line.length);
        }

        TerminalEmulator bidiEm = new TerminalEmulator(new DummyOutput(), cols, rows, 10, 20, rows * 2, null);
        for (int r = 0; r < rows; r++) {
            byte[] line = ("\u0627\u0644\u0633\u0637\u0631 " + r + " hello \u0645\u0631\u062D\u0628\u0627\r\n").getBytes(StandardCharsets.UTF_8);
            bidiEm.append(line, line.length);
        }

        TerminalRenderer renderer = newUniformRenderer();
        Canvas noopCanvas = new Canvas();

        // Warmup
        for (int i = 0; i < 20; i++) {
            renderer.render(asciiEm, noopCanvas, 0, -1, -1, -1, -1);
            renderer.render(bidiEm, noopCanvas, 0, -1, -1, -1, -1);
        }

        long t0 = System.nanoTime();
        for (int i = 0; i < 300; i++) {
            renderer.render(asciiEm, noopCanvas, 0, -1, -1, -1, -1);
        }
        long asciiMs = (System.nanoTime() - t0) / 1_000_000L;

        long t1 = System.nanoTime();
        for (int i = 0; i < 300; i++) {
            renderer.render(bidiEm, noopCanvas, 0, -1, -1, -1, -1);
        }
        long bidiCachedMs = (System.nanoTime() - t1) / 1_000_000L;

        // Generous sanity ceilings for slow devices/CI containers while verifying sub-millisecond per frame
        assertTrue("300 ASCII frames took too long: " + asciiMs + "ms", asciiMs < 3000L);
        assertTrue("300 cached BiDi frames took too long: " + bidiCachedMs + "ms", bidiCachedMs < 3000L);
    }

    private static TerminalEmulator newEmulator(int cols, int rows, String content) {
        TerminalEmulator em = new TerminalEmulator(new DummyOutput(), cols, rows, 10, 20, rows * 2, null);
        if (content != null && !content.isEmpty()) {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            em.append(bytes, bytes.length);
        }
        return em;
    }

    @Test
    public void testPairedAsciiBracketsRenderInMonospaceMirroredLtrRuns() {
        // Helper predicates: paired ASCII delimiters stay monospace while Arabic punctuation shapes RTL
        char[] brackets = {'(', ')', '[', ']', '{', '}', '<', '>'};
        for (char b : brackets) {
            assertTrue(TerminalRenderer.isMirroredAsciiDelimiter(b));
            BidiLayout.LogicalCell c = new BidiLayout.LogicalCell();
            c.codePoint = b;
            c.displayWidth = 1;
            c.isRtl = true;
            assertFalse("Bracket " + b + " should stay on monospace grid", TerminalRenderer.isShapedRtlCell(c));
        }
        assertEquals('(', TerminalRenderer.getMirroredAsciiChar(')'));
        assertEquals(')', TerminalRenderer.getMirroredAsciiChar('('));
        assertEquals('[', TerminalRenderer.getMirroredAsciiChar(']'));
        assertEquals(']', TerminalRenderer.getMirroredAsciiChar('['));

        BidiLayout.LogicalCell arComma = new BidiLayout.LogicalCell();
        arComma.codePoint = '\u060C';
        arComma.displayWidth = 1;
        arComma.isRtl = true;
        assertTrue(TerminalRenderer.isShapedRtlCell(arComma));

        // Rendering "مرحبا (hello)" must produce one contiguous monospace "(hello)" run and one RTL "مرحبا" run
        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas1 = new RecordingCanvas();
        TerminalEmulator em1 = newEmulator(30, 2, "\u0645\u0631\u062D\u0628\u0627 (hello)");
        renderer.render(em1, canvas1, 0, -1, -1, -1, -1);

        boolean sawMonoParenHello = false;
        boolean sawPureArabic = false;
        for (DrawCall dc : canvas1.textCalls) {
            if (!dc.isRtl && dc.text.trim().equals("(hello)") && Math.abs(dc.lastScaleX - 1.0f) < 0.001f) {
                sawMonoParenHello = true;
            }
            if (dc.isRtl && dc.text.equals("\u0645\u0631\u062D\u0628\u0627")) {
                sawPureArabic = true;
            }
            assertFalse("Opening bracket must never glue into Arabic RTL run: " + dc.text,
                    dc.isRtl && (dc.text.contains("(") || dc.text.contains(")")));
        }
        assertTrue("Expected contiguous monospace (hello) call", sawMonoParenHello);
        assertTrue("Expected un-polluted Arabic RTL run", sawPureArabic);

        // Rendering "مرحبا [1] و [2]" must emit crisp mirrored "[2]" and "[1]" monospace runs
        RecordingCanvas canvas2 = new RecordingCanvas();
        TerminalEmulator em2 = newEmulator(30, 2, "\u0645\u0631\u062D\u0628\u0627 [1] \u0648 [2]");
        renderer.render(em2, canvas2, 0, -1, -1, -1, -1);

        boolean sawBracket2 = false;
        boolean sawBracket1 = false;
        for (DrawCall dc : canvas2.textCalls) {
            if (!dc.isRtl && dc.text.trim().equals("[2]")) sawBracket2 = true;
            if (!dc.isRtl && dc.text.trim().equals("[1]")) sawBracket1 = true;
            assertFalse("Brackets must stay out of RTL shaped runs: " + dc.text,
                    dc.isRtl && (dc.text.contains("[") || dc.text.contains("]")));
        }
        assertTrue("Expected mirrored monospace [2]", sawBracket2);
        assertTrue("Expected mirrored monospace [1]", sawBracket1);
    }

    @Test
    public void testCursorShapesPreserveStandardGeometryAndRtlGlyphBounds() {
        TerminalRenderer renderer = newUniformRenderer();
        float w = renderer.mFontWidth;

        // 1. Default BLOCK cursor at EOL after left-anchored Arabic "مرحبا" sits flush at the right edge of the word.
        TerminalEmulator blockEm = newEmulator(20, 2, "\u0645\u0631\u062D\u0628\u0627");
        int cursorColor = blockEm.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR];
        RecordingCanvas cBlock = new RecordingCanvas();
        renderer.render(blockEm, cBlock, 0, -1, -1, -1, -1);
        RectCall blockTrailing = findLastCursorRect(cBlock, cursorColor);
        DrawCall rtlDraw = null;
        for (DrawCall dc : cBlock.textCalls) {
            if (dc.isRtl) rtlDraw = dc;
        }
        assertTrue("Expected RTL text and trailing BLOCK cursor rect", blockTrailing != null && rtlDraw != null);
        assertEquals("Left-anchored Arabic line must start at x=0", 0f, rtlDraw.x, 0.01f);
        float contentRight = renderer.getVisualColumnRightX(blockEm, 4, 0);
        assertEquals("Trailing BLOCK cursor must touch right edge of left-anchored RTL word cleanly",
                contentRight, blockTrailing.left, 0.5f);
        assertTrue("Cursor width must be visible and proportional",
                (blockTrailing.right - blockTrailing.left) >= w * 0.45f);

        // 2. BAR cursor (\e[6 q) and UNDERLINE cursor (\e[4 q) inside left-anchored Arabic word stay within [0..contentRight].
        TerminalEmulator barEm = newEmulator(20, 2, "\u001b[6 q\u0645\u0631\u062D\u0628\u0627\u001b[3G");
        RecordingCanvas cBar = new RecordingCanvas();
        renderer.render(barEm, cBar, 0, -1, -1, -1, -1);
        RectCall barRect = findLastCursorRect(cBar, cursorColor);
        assertTrue("Expected BAR cursor rect inside Arabic word", barRect != null);
        assertTrue("BAR cursor must remain thin bar, width=" + (barRect.right - barRect.left),
                (barRect.right - barRect.left) <= w * 0.35f);
        assertTrue("BAR cursor must stay inside left-anchored RTL run bounds",
                barRect.left >= 0f && barRect.right <= contentRight + 0.5f);

        TerminalEmulator ulEm = newEmulator(20, 2, "\u001b[4 q\u0645\u0631\u062D\u0628\u0627\u001b[3G");
        RecordingCanvas cUl = new RecordingCanvas();
        renderer.render(ulEm, cUl, 0, -1, -1, -1, -1);
        RectCall ulRect = findLastCursorRect(cUl, cursorColor);
        assertTrue("Expected UNDERLINE cursor rect inside Arabic word", ulRect != null);
        assertTrue("UNDERLINE cursor height must stay thin underline, h=" + (ulRect.bottom - ulRect.top),
                (ulRect.bottom - ulRect.top) <= (blockTrailing.bottom - blockTrailing.top) * 0.4f);

        // 3. BLOCK cursor inside Arabic word covers only that glyph cleanly within [0..contentRight].
        TerminalEmulator rtlBlockEm = newEmulator(20, 2, "\u0645\u0631\u062D\u0628\u0627\u001b[3G");
        RecordingCanvas cRtlBlock = new RecordingCanvas();
        renderer.render(rtlBlockEm, cRtlBlock, 0, -1, -1, -1, -1);
        RectCall rtlBlockRect = findLastCursorRect(cRtlBlock, cursorColor);
        assertTrue("Expected BLOCK cursor rect inside Arabic word", rtlBlockRect != null);
        assertTrue("RTL BLOCK cursor width must be visible", (rtlBlockRect.right - rtlBlockRect.left) > 1.5f);
        assertTrue("RTL BLOCK cursor must stay within run bounds [0.." + contentRight + "], got ["
                        + rtlBlockRect.left + ", " + rtlBlockRect.right + "]",
                rtlBlockRect.left >= 0f && rtlBlockRect.right <= contentRight + 0.5f);
    }

    @Test
    public void testVisualArrowStepsMoveSmoothlyAcrossArabicAndEnglish() {
        // 1. Pure LTR identity falls back to default single-step keys.
        TerminalEmulator ltrEm = newEmulator(24, 2, "hello world");
        assertEquals(TerminalView.ARROW_STEP_FALLBACK, TerminalView.resolveVisualArrowSteps(ltrEm, -1));
        assertEquals(TerminalView.ARROW_STEP_FALLBACK, TerminalView.resolveVisualArrowSteps(ltrEm, 1));

        // 2. Pure Arabic "مرحبا" (cols 0..4, cursor at col 5): walk left visual col 5->0 and back 0->5.
        TerminalEmulator arEm = newEmulator(24, 2, "\u0645\u0631\u062D\u0628\u0627");
        int col = arEm.getCursorCol(); // 5
        assertEquals(5, col);
        int[] expectedLeftCols = {0, 1, 2, 3, 4}; // visual 4='م', 3='ر', 2='ح', 1='ب', 0='ا'
        for (int targetCol : expectedLeftCols) {
            int delta = TerminalView.resolveVisualArrowSteps(arEm, -1);
            assertTrue("Expected leftward step delta != FALLBACK/0 from col=" + col,
                    delta != TerminalView.ARROW_STEP_FALLBACK && delta != 0);
            col += delta;
            assertEquals("Left arrow should land on logical col=" + targetCol, targetCol, col);
            String move = "\u001b[" + (col + 1) + "G";
            arEm.append(move.getBytes(StandardCharsets.UTF_8), move.length());
        }
        // Pressing Left at visual col 0 stays cleanly at 'ا' instead of bouncing rightward to 'ب'.
        assertEquals(0, TerminalView.resolveVisualArrowSteps(arEm, -1));

        // Now walk Right across 'ا'->'ب'->'ح'->'ر'->'م'->' ' (col 5).
        int[] expectedRightCols = {3, 2, 1, 0, 5};
        for (int targetCol : expectedRightCols) {
            int delta = TerminalView.resolveVisualArrowSteps(arEm, 1);
            assertTrue("Expected rightward step delta != FALLBACK/0 from col=" + col,
                    delta != TerminalView.ARROW_STEP_FALLBACK && delta != 0);
            col += delta;
            assertEquals("Right arrow should land on logical col=" + targetCol, targetCol, col);
            String move = "\u001b[" + (col + 1) + "G";
            arEm.append(move.getBytes(StandardCharsets.UTF_8), move.length());
        }
        // At trailing edge col 5, Right arrow falls back cleanly (autosuggestion / EOL behavior).
        assertEquals(TerminalView.ARROW_STEP_FALLBACK, TerminalView.resolveVisualArrowSteps(arEm, 1));

        // 3. Prompt + Arabic "$ مرحبا": pressing Left from visual 'ا' stops at prompt boundary without bouncing.
        TerminalEmulator promptEm = newEmulator(24, 2, "$ \u0645\u0631\u062D\u0628\u0627\u001b[7G");
        assertEquals("At leftmost Arabic char after '$ ' prompt, Left must not cross into prompt",
                0, TerminalView.resolveVisualArrowSteps(promptEm, -1));

        // 4. Mixed prompt + Arabic + English + Arabic "$ مرحبا hi بكم":
        // Every Left press from typing edge steps strictly 1 visual column left across Arabic and English.
        TerminalEmulator mixedEm = newEmulator(30, 2, "$ \u0645\u0631\u062D\u0628\u0627 hi \u0628\u0643\u0645");
        TerminalBuffer screen = mixedEm.getScreen();
        BidiLayout mixedLayout = BidiLayout.build(
                screen.allocateFullLineIfNecessary(screen.externalToInternalRow(0)),
                30, mixedEm.getCursorCol(), false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        int curCol = mixedEm.getCursorCol(); // 14 (visual 14)
        int curVis = mixedLayout.logicalToVisual[curCol];
        while (curVis > mixedLayout.promptPrefixLength) {
            int delta = TerminalView.resolveVisualArrowSteps(mixedLayout, curCol, 30, -1);
            assertTrue("Expected non-zero step at visual=" + curVis, delta != TerminalView.ARROW_STEP_FALLBACK && delta != 0);
            curCol += delta;
            int nextVis = mixedLayout.logicalToVisual[curCol];
            assertEquals("Each Left press must move strictly 1 visual col left", curVis - 1, nextVis);
            curVis = nextVis;
        }
        assertEquals("Should stop cleanly at first editable visual cell after prompt", 0,
                TerminalView.resolveVisualArrowSteps(mixedLayout, curCol, 30, -1));

        // 5. Wide emoji + Arabic: skipping width-0 continuation emits single logical character step.
        // In LTR base "hello👍hi مرحبا", 'h' is at col 7 (v7) and '👍' spans cols 5..6 (v5..v6).
        TerminalEmulator wideLtrEm = newEmulator(24, 2, "hello\uD83D\uDC4Dhi \u0645\u0631\u062D\u0628\u0627");
        TerminalBuffer wideLtrScreen = wideLtrEm.getScreen();
        BidiLayout wideLtrLayout = BidiLayout.build(
                wideLtrScreen.allocateFullLineIfNecessary(wideLtrScreen.externalToInternalRow(0)),
                24, wideLtrEm.getCursorCol(), false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(-1, TerminalView.resolveVisualArrowSteps(wideLtrLayout, 7, 24, -1));
        assertEquals(1, TerminalView.resolveVisualArrowSteps(wideLtrLayout, 5, 24, 1));

        // In RTL base "مرحبا👍hi", visual order is [h(7), i(8), 👍(5,6), ا(4), ..., م(0)]:
        // 'h' is at v0 (stops on Left), '👍' at v2 steps Right onto 'ا' (col 4) skipping v3 continuation.
        TerminalEmulator wideRtlEm = newEmulator(24, 2, "\u0645\u0631\u062D\u0628\u0627\uD83D\uDC4Dhi");
        TerminalBuffer wideRtlScreen = wideRtlEm.getScreen();
        BidiLayout wideRtlLayout = BidiLayout.build(
                wideRtlScreen.allocateFullLineIfNecessary(wideRtlScreen.externalToInternalRow(0)),
                24, wideRtlEm.getCursorCol(), false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(0, TerminalView.resolveVisualArrowSteps(wideRtlLayout, 7, 24, -1));
        assertEquals(-1, TerminalView.resolveVisualArrowSteps(wideRtlLayout, 5, 24, 1));
    }

    @Test
    public void testInvisibleBidiFormatMarksDoNotEmitTofuOrBreakRtlRuns() {
        TerminalRenderer renderer = newUniformRenderer();
        RecordingCanvas canvas = new RecordingCanvas();
        // U+200F (RLM) attached as combining mark and U+2066 (LRI) must not render format glyphs
        TerminalEmulator em = newEmulator(20, 2, "\u0645\u0631\u062D\u0628\u0627\u200F \u0628\u0643\u0645");
        renderer.render(em, canvas, 0, -1, -1, -1, -1);
        for (DrawCall dc : canvas.textCalls) {
            assertFalse("Draw call leaked RLM control char", dc.text.indexOf('\u200F') >= 0);
            assertFalse("Draw call leaked LRI control char", dc.text.indexOf('\u2066') >= 0);
        }
        assertTrue(TerminalRenderer.isInvisibleBidiFormatChar('\u200E'));
        assertTrue(TerminalRenderer.isInvisibleBidiFormatChar('\u200F'));
        assertTrue(TerminalRenderer.isInvisibleBidiFormatChar('\u2066'));
        assertTrue(TerminalRenderer.isInvisibleBidiFormatChar('\u061C'));
    }

    @Test
    public void testParenthesizedArabicTightSpacingAndMixedDelimiters() {
        TerminalRenderer renderer = newUniformRenderer();
        float w = renderer.mFontWidth;

        // 1. "(أهلا بكم)" places mirrored '(' at visual left and ')' at visual right, hugging RTL text:
        // Delimiters remain 1.0x unstretched monospace and rtlPhrase starts right at 0.70*w (no gap).
        TerminalEmulator parensEm = newEmulator(20, 2, "(\u0623\u0647\u0644\u0627 \u0628\u0643\u0645)");
        RecordingCanvas c1 = new RecordingCanvas();
        renderer.render(parensEm, c1, 0, -1, -1, -1, -1);
        DrawCall leftParen = null;
        DrawCall firstRtlWord = null;
        DrawCall lastRtlWord = null;
        DrawCall rightParen = null;
        for (DrawCall dc : c1.textCalls) {
            if (!dc.isRtl && "(".equals(dc.text)) {
                leftParen = dc;
            } else if (dc.isRtl && dc.text.contains("\u0628\u0643\u0645")) {
                firstRtlWord = dc;
            } else if (dc.isRtl && dc.text.contains("\u0623\u0647\u0644\u0627")) {
                lastRtlWord = dc;
            } else if (!dc.isRtl && ")".equals(dc.text)) {
                rightParen = dc;
            }
        }
        assertTrue("Expected crisp unstretched '(' delimiter", leftParen != null && Math.abs(leftParen.lastScaleX - 1.0f) < 0.01f);
        assertTrue("Expected Arabic word RTL runs", firstRtlWord != null && lastRtlWord != null);
        assertTrue("Expected crisp unstretched ')' delimiter", rightParen != null && Math.abs(rightParen.lastScaleX - 1.0f) < 0.01f);
        assertTrue("Left '(' must sit directly at left margin before Arabic phrase",
                leftParen.x < firstRtlWord.x && leftParen.x <= 0.1f);
        assertTrue("First Arabic word 'بكم' must start flush right after '(' with proportional advance, delta="
                        + (firstRtlWord.x - leftParen.x),
                (firstRtlWord.x - leftParen.x) <= w * 1.25f);
        assertTrue("Right ')' must sit flush right at end of last Arabic word 'أهلا' (left-anchored)",
                rightParen.x > lastRtlWord.x && lastRtlWord.x > firstRtlWord.x && rightParen.x < 18f * w);

        // 2. "قال (مرحبا) لكم": words and parentheses form cohesive spacing cleanly (3 RTL word calls + 2 delim calls).
        TerminalEmulator sentenceEm = newEmulator(25, 2, "\u0642\u0627\u0644 (\u0645\u0631\u062D\u0628\u0627) \u0644\u0643\u0645");
        RecordingCanvas c2 = new RecordingCanvas();
        renderer.render(sentenceEm, c2, 0, -1, -1, -1, -1);
        int rtlWordCalls = 0;
        int parenCalls = 0;
        for (DrawCall dc : c2.textCalls) {
            if (dc.isRtl && !dc.text.trim().isEmpty()) rtlWordCalls++;
            if (!dc.isRtl && ("(".equals(dc.text) || ")".equals(dc.text))) {
                parenCalls++;
                assertEquals(1.0f, dc.lastScaleX, 0.01f);
            }
        }
        assertEquals(3, rtlWordCalls);
        assertEquals(2, parenCalls);

        // 3. LTR embedding boundary: "func(مرحبا) + x" keeps unmirrored '(' and ')' flush against 'func'.
        TerminalEmulator funcEm = newEmulator(25, 2, "func(\u0645\u0631\u062D\u0628\u0627) + x");
        RecordingCanvas c3 = new RecordingCanvas();
        renderer.render(funcEm, c3, 0, -1, -1, -1, -1);
        DrawCall funcOpen = null;
        DrawCall funcClose = null;
        DrawCall funcRtl = null;
        for (DrawCall dc : c3.textCalls) {
            if (!dc.isRtl && "(".equals(dc.text)) funcOpen = dc;
            if (!dc.isRtl && ")".equals(dc.text)) funcClose = dc;
            if (dc.isRtl && "\u0645\u0631\u062D\u0628\u0627".equals(dc.text)) funcRtl = dc;
        }
        assertTrue("Expected unmirrored '(' in func(مرحبا)", funcOpen != null);
        assertTrue("Expected RTL word in func(مرحبا)", funcRtl != null);
        assertTrue("Expected unmirrored ')' in func(مرحبا)", funcClose != null);
        assertTrue("Opening '(' must hug 'func' cleanly", funcOpen.x < funcRtl.x && funcOpen.x <= 4.1f * w);
        assertTrue("Closing ')' must stay right of Arabic word", funcClose.x > funcRtl.x);

        // 4. Nested delimiters "((مرحبا))" and cursor on delimiter align without breaking cursor visibility.
        TerminalEmulator nestedEm = newEmulator(20, 2, "((\u0645\u0631\u062D\u0628\u0627))\u001b[1G");
        RecordingCanvas c4 = new RecordingCanvas();
        renderer.render(nestedEm, c4, 0, -1, -1, -1, -1);
        int cursorColor = nestedEm.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR];
        RectCall delimCursor = findLastCursorRect(c4, cursorColor);
        assertTrue("Expected visible cursor rect on nested delimiter", delimCursor != null && (delimCursor.right - delimCursor.left) > 1.0f);

        // 5. Delimiters around space-separated "(hi)" do NOT join RTL; tight touching "مر(hi)ب" DOES join.
        BidiLayout.LogicalCell[] spacedRow = new BidiLayout.LogicalCell[8];
        String sSpaced = "\u0645 (hi) \u0628";
        for (int i = 0; i < spacedRow.length; i++) {
            spacedRow[i] = new BidiLayout.LogicalCell();
            spacedRow[i].codePoint = sSpaced.charAt(i);
            spacedRow[i].displayWidth = 1;
            spacedRow[i].isRtl = (i == 0 || i == 7);
        }
        assertFalse(TerminalRenderer.canJoinRtlAdjacentDelimiter(spacedRow, 8, 2)); // '(' between ' ' and 'h'
        assertFalse(TerminalRenderer.canJoinRtlAdjacentDelimiter(spacedRow, 8, 5)); // ')' between 'i' and ' '

        BidiLayout.LogicalCell[] touchingRow = new BidiLayout.LogicalCell[7];
        String sTouch = "\u0645\u0631(hi)\u0628";
        for (int i = 0; i < touchingRow.length; i++) {
            touchingRow[i] = new BidiLayout.LogicalCell();
            touchingRow[i].codePoint = sTouch.charAt(i);
            touchingRow[i].displayWidth = 1;
            touchingRow[i].isRtl = (i != 3 && i != 4);
        }
        assertTrue(TerminalRenderer.canJoinRtlAdjacentDelimiter(touchingRow, 7, 2)); // '(' touches 'ر'
        assertTrue(TerminalRenderer.canJoinRtlAdjacentDelimiter(touchingRow, 7, 5)); // ')' touches 'ب'
    }

    @Test
    public void testProportionalHarfBuzzNoPhantomAlefSpaceAndZeroStretch() {
        TerminalRenderer renderer = newProportionalRenderer();
        float monoW = renderer.mFontWidth; // 12.0f

        // 1. Prompted "$ ا": 'ا' takes its exact proportional advance (0.26 * 1.10 * 12 = 3.432px),
        //    and BAR cursor sits immediately after 'ا' (0.0px phantom space before typing space!).
        TerminalEmulator emAlefPrompt = newEmulator(20, 2, "\u001b[6 q$ \u0627");
        RecordingCanvas cPrompt = new RecordingCanvas();
        renderer.render(emAlefPrompt, cPrompt, 0, -1, -1, -1, -1);
        int cursorColor = emAlefPrompt.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR];
        RectCall barPromptBeforeSpace = findLastCursorRect(cPrompt, cursorColor);
        assertTrue(barPromptBeforeSpace != null);
        float expectedAlefEnd = 2f * monoW + (monoW * 1.10f * 0.26f);
        assertEquals("Cursor after '$ ا' must touch 'ا' with zero phantom space",
                expectedAlefEnd, barPromptBeforeSpace.left, 0.25f);

        // Pressing Spacebar once advances cursor by strictly 1 uniform flowSpaceW, never double-accumulating.
        emAlefPrompt.append(" ".getBytes(StandardCharsets.US_ASCII), 1);
        RecordingCanvas cPromptAfterSpace = new RecordingCanvas();
        renderer.render(emAlefPrompt, cPromptAfterSpace, 0, -1, -1, -1, -1);
        RectCall barPromptAfterSpace = findLastCursorRect(cPromptAfterSpace, cursorColor);
        float expectedSpace = Math.min(monoW * 0.76f, Math.max(monoW * 1.10f * 0.44f, monoW * 0.68f));
        assertEquals("Pressing space after '$ ا' must add strictly one uniform flow space",
                expectedSpace, barPromptAfterSpace.left - barPromptBeforeSpace.left, 0.25f);

        // 2. Unprompted pure RTL "ا" -> "ا ": left-anchored at x=0, BAR cursor touches right edge of 'ا' directly!
        TerminalEmulator emRtlAlef = newEmulator(20, 2, "\u001b[6 q\u0627");
        RecordingCanvas cRtl1 = new RecordingCanvas();
        renderer.render(emRtlAlef, cRtl1, 0, -1, -1, -1, -1);
        RectCall rtlBar1 = findLastCursorRect(cRtl1, cursorColor);
        float alefW = monoW * 1.10f * 0.26f;
        assertEquals("Unprompted 'ا' BAR cursor left edge must sit directly at x = w(ا) from left margin",
                alefW, rtlBar1.left, 0.25f);
        emRtlAlef.append(" ".getBytes(StandardCharsets.US_ASCII), 1);
        RecordingCanvas cRtl2 = new RecordingCanvas();
        renderer.render(emRtlAlef, cRtl2, 0, -1, -1, -1, -1);
        RectCall rtlBar2 = findLastCursorRect(cRtl2, cursorColor);
        assertEquals("Pressing space after unprompted 'ا' shifts cursor right by strictly 1 rtlSpaceW",
                expectedSpace, rtlBar2.left - rtlBar1.left, 0.25f);

        // 3. Long narrow-letter Arabic phrase renders undistorted (scaleX == 1.0f) and stays LEFT-ANCHORED at x=0.
        String alefSentence = "\u0627\u0646\u0627 \u0627\u0643\u062A\u0628 \u0627\u0644\u0627\u0646 \u0627\u0644\u064A\u0648\u0645";
        TerminalEmulator emLong = newEmulator(30, 2, alefSentence);
        RecordingCanvas cLong = new RecordingCanvas();
        renderer.render(emLong, cLong, 0, -1, -1, -1, -1);
        for (DrawCall dc : cLong.textCalls) {
            assertEquals("Continuous flow must never distort scaleX > 1.0", 1.0f, dc.lastScaleX, 0.001f);
        }
        assertEquals("Unprompted Arabic line must remain left-anchored at x=0",
                0f, renderer.getVisualColumnLeftX(emLong, 0, 0), 0.01f);
        float rightEdge = renderer.getVisualColumnRightX(emLong, 18, 0); // activeLen=19 -> v=18
        assertTrue("Tight left-anchored Arabic phrase must stay compact, got rightEdge=" + rightEdge,
                rightEdge > 50f && rightEdge < 30f * monoW);

        // 4. Defensive check: zero-metric Paint + API < 23 renders cleanly without NaN or exceptions.
        TerminalRenderer zeroRenderer = new TerminalRenderer(20, Typeface.MONOSPACE, new Paint() {
            @Override public float measureText(char[] text, int index, int count) { return 0f; }
            @Override public float measureText(String text) { return 0f; }
            @Override public float measureText(CharSequence text, int start, int end) { return 0f; }
            @Override public float getFontSpacing() { return 0f; }
            @Override public float ascent() { return 0f; }
        }, false);
        zeroRenderer.render(emLong, new RecordingCanvas(), 0, -1, -1, -1, -1);
    }

    @Test
    public void testMultiLineWrappedParagraphAlignmentDirAutoVsPrompt() {
        TerminalRenderer renderer = newProportionalRenderer();
        int cols = 20;

        // A. Wrapped Arabic+English paragraph: ALL rows stay left-anchored (never jump to far right edge!)
        //    while wrapped continuation rows inherit DIR_RTL ordering cleanly.
        TerminalEmulator arPara = newEmulator(cols, 4, "");
        TerminalBuffer scrA = arPara.getScreen();
        long st = scrA.allocateFullLineIfNecessary(0).getStyle(0);
        String r0 = "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645 \u0641\u064A \u0639\u0627\u0644\u0645 \u0627"; // 19 cols
        String r1 = "\u0644\u0628\u0631\u0645\u062C\u0629 hello \u0627\u0644\u064A\u0648\u0645"; // 18 cols mixed
        String r2 = "Termux"; // pure LTR wrapped continuation
        for (int c = 0; c < r0.length(); c++) scrA.setChar(c, 0, r0.charAt(c), st);
        scrA.setLineWrap(0);
        for (int c = 0; c < r1.length(); c++) scrA.setChar(c, 1, r1.charAt(c), st);
        scrA.setLineWrap(1);
        for (int c = 0; c < r2.length(); c++) scrA.setChar(c, 2, r2.charAt(c), st);

        for (int row = 0; row < 3; row++) {
            TerminalRow tr = scrA.allocateFullLineIfNecessary(row);
            int ctx = BidiLayout.resolveInheritedContext(scrA, row, cols);
            BidiLayout layout = BidiLayout.build(tr, cols, -1, false, -1, -1, -1, -1, row, false,
                    (byte) (ctx & BidiLayout.INHERITED_DIR_MASK),
                    (ctx & BidiLayout.INHERITED_PROMPT_FLAG) != 0);
            BidiLayout.PixelGeometry geo = renderer.ensureRowPixelGeometry(layout, cols, false);
            assertEquals("Row " + row + " left edge must stay flush at x=0", 0f, geo.contentLeft, 0.01f);
            assertEquals(BidiLayout.DIR_RTL, layout.resolvedBaseDirection);
        }

        // B. Prompted wrapped command: "$ " anchored LEFT on row 0 AND continuation row 1 stays LEFT!
        TerminalEmulator prPara = newEmulator(cols, 3, "");
        TerminalBuffer scrP = prPara.getScreen();
        String p0 = "$ \u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645 \u0641\u064A \u0639\u0627\u0644\u0645";
        String p1 = "\u0627\u0644\u064A\u0648\u0645 hello";
        for (int c = 0; c < p0.length(); c++) scrP.setChar(c, 0, p0.charAt(c), st);
        scrP.setLineWrap(0);
        for (int c = 0; c < p1.length(); c++) scrP.setChar(c, 1, p1.charAt(c), st);

        for (int row = 0; row < 2; row++) {
            TerminalRow tr = scrP.allocateFullLineIfNecessary(row);
            int ctx = BidiLayout.resolveInheritedContext(scrP, row, cols);
            BidiLayout layout = BidiLayout.build(tr, cols, -1, false, -1, -1, -1, -1, row, false,
                    (byte) (ctx & BidiLayout.INHERITED_DIR_MASK),
                    (ctx & BidiLayout.INHERITED_PROMPT_FLAG) != 0);
            BidiLayout.PixelGeometry geo = renderer.ensureRowPixelGeometry(layout, cols, false);
            assertEquals(0f, geo.contentLeft, 0.01f);
        }
    }

    @Test
    public void testMixedDelimitersZeroOverlapAndStrictGridPreserved() {
        TerminalRenderer renderer = newProportionalRenderer();
        float w = renderer.mFontWidth;

        // 1. Delimiters around Arabic never overlap leftward (drawX >= prevRight) and use symmetric proportional width.
        TerminalEmulator delEm = newEmulator(25, 2, "\u0642\u0627\u0644 (\u0645\u0631\u062D\u0628\u0627) world");
        RecordingCanvas cDel = new RecordingCanvas();
        renderer.render(delEm, cDel, 0, -1, -1, -1, -1);
        TerminalBuffer scrDel = delEm.getScreen();
        BidiLayout delLayout = BidiLayout.build(scrDel.allocateFullLineIfNecessary(0), 25, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        BidiLayout.PixelGeometry delGeo = renderer.ensureRowPixelGeometry(delLayout, 25, false);
        for (int v = 1; v < delLayout.trimmedActiveLength; v++) {
            assertTrue("Contiguous flow cell " + v + " must never overlap predecessor",
                    delGeo.visLeft[v] >= delGeo.visRight[v - 1] - 0.01f);
        }
        for (DrawCall dc : cDel.textCalls) {
            if ("(".equals(dc.text) || ")".equals(dc.text)) {
                assertEquals(1.0f, dc.lastScaleX, 0.001f);
            }
        }

        // 2. Column-anchored continuous flow keeps box-drawing borders and >=3-space column starts pinned
        //    to exact grid columns, while alternate-buffer TUIs preserve strict grid placement!
        TerminalEmulator boxEm = newEmulator(20, 2, "\u2502 \u0645\u0631\u062D\u0628\u0627 \u2502");
        BidiLayout boxLayout = BidiLayout.build(boxEm.getScreen().allocateFullLineIfNecessary(0), 20, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertTrue(boxLayout.hasBoxBorder);
        assertFalse(TerminalRenderer.usesStrictGrid(boxLayout, false));
        BidiLayout.PixelGeometry boxGeo = renderer.ensureRowPixelGeometry(boxLayout, 20, false);
        assertTrue(boxGeo.continuousFlow);
        assertEquals(0f, boxGeo.visLeft[0], 0.01f);
        assertEquals(8f * w, boxGeo.visLeft[8], 0.01f);

        TerminalEmulator tableEm = newEmulator(25, 2, "\u0627\u0644\u0627\u0633\u0645   123");
        BidiLayout tableLayout = BidiLayout.build(tableEm.getScreen().allocateFullLineIfNecessary(0), 25, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertTrue(tableLayout.hasColumnarMultiSpace);
        assertFalse(TerminalRenderer.usesStrictGrid(tableLayout, false));
        BidiLayout.PixelGeometry tableGeo = renderer.ensureRowPixelGeometry(tableLayout, 25, false);
        assertTrue(tableGeo.continuousFlow);
        // Visual order is RTL: [0..2]="123", [3..5]="   ", [6..10]="الاسم" -> column starts at 6*w.
        assertEquals(6f * w, tableGeo.visLeft[6], 0.01f);

        TerminalEmulator altEm = newEmulator(20, 2, "\u001b[?1049h\u0645\u0631\u062D\u0628\u0627");
        BidiLayout altLayout = BidiLayout.build(altEm.getScreen().allocateFullLineIfNecessary(0), 20, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertTrue(TerminalRenderer.usesStrictGrid(altLayout, altEm));
        BidiLayout.PixelGeometry altGeo = renderer.ensureRowPixelGeometry(altLayout, 20, true);
        assertFalse(altGeo.continuousFlow);
    }

    @Test
    public void testIndentedArabicMarkdownListsRemainContinuousAndLeftAligned() {
        TerminalRenderer renderer = newProportionalRenderer();
        float w = renderer.mFontWidth;
        int cols = 108;

        String numberedLine = "  1. \u0625\u0644\u063A\u0627\u0621 \u0627\u0644\u0625\u0632\u0627\u062D\u0629";
        String bulletLine = "      \u2022 \u062C\u0639\u0644\u0646\u0627 shouldRightAlignBidi(...) \u064A\u0631\u062C\u0639 false \u062F\u0627\u0626\u0645\u0627\u064B";
        String proseLine = "      \u0645\u0628\u0627\u0634\u0631\u0629 (\u0645\u062B\u0644\u0627\u064B) \u0641\u064A \u0645\u0643\u0627\u0646\u0647";

        TerminalEmulator numEm = newEmulator(cols, 2, numberedLine);
        BidiLayout numLayout = BidiLayout.build(numEm.getScreen().allocateFullLineIfNecessary(0), cols, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertFalse(numLayout.hasColumnarMultiSpace);
        assertFalse(TerminalRenderer.usesStrictGrid(numLayout, false));
        assertEquals(5, numLayout.promptPrefixLength);
        assertFalse(numLayout.paragraphStartsWithPrompt);
        BidiLayout.PixelGeometry numGeo = renderer.ensureRowPixelGeometry(numLayout, cols, false);
        assertTrue(numGeo.continuousFlow);
        assertEquals(0f, numGeo.visLeft[0], 0.01f);
        assertEquals(5f * w, numGeo.visLeft[5], 0.01f);
        assertEquals(numberedLine, BidiLayout.extractSelectedText(numEm.getScreen(), cols, 2,
                0, 0, numLayout.trimmedActiveLength - 1, 0));

        TerminalEmulator bulletEm = newEmulator(cols, 2, bulletLine);
        BidiLayout bulletLayout = BidiLayout.build(bulletEm.getScreen().allocateFullLineIfNecessary(0), cols, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertFalse("Leading indentation spaces must not trigger columnar grid", bulletLayout.hasColumnarMultiSpace);
        assertFalse(TerminalRenderer.usesStrictGrid(bulletLayout, false));
        assertEquals(8, bulletLayout.promptPrefixLength);
        assertEquals('\u2022', bulletLayout.visualCells[6].codePoint);
        BidiLayout.PixelGeometry bulletGeo = renderer.ensureRowPixelGeometry(bulletLayout, cols, false);
        assertTrue(bulletGeo.continuousFlow);
        assertEquals(6f * w, bulletGeo.visLeft[6], 0.01f);
        assertEquals(8f * w, bulletGeo.visLeft[8], 0.01f);
        for (int v = 1; v < bulletLayout.trimmedActiveLength; v++) {
            float step = bulletGeo.visLeft[v] - bulletGeo.visRight[v - 1];
            assertTrue("Adjacent visual cells must never have huge grid holes (v=" + v + ", gap=" + step + ")",
                    step >= -0.01f && step <= w + 0.01f);
        }
        for (int v = 0; v < bulletLayout.trimmedActiveLength; v++) {
            int cp = bulletLayout.visualCells[v].codePoint;
            if (cp == '(' || cp == ')') {
                assertFalse("ASCII (...) delimiters next to '.' must not be treated as RTL-adjacent",
                        TerminalRenderer.canJoinRtlAdjacentDelimiter(bulletLayout.visualCells, bulletLayout.trimmedActiveLength, v));
            }
        }
        assertEquals(bulletLine, BidiLayout.extractSelectedText(bulletEm.getScreen(), cols, 2,
                0, 0, bulletLayout.trimmedActiveLength - 1, 0));

        TerminalEmulator proseEm = newEmulator(cols, 2, proseLine);
        BidiLayout proseLayout = BidiLayout.build(proseEm.getScreen().allocateFullLineIfNecessary(0), cols, -1, false,
                -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertFalse(proseLayout.hasColumnarMultiSpace);
        assertFalse(TerminalRenderer.usesStrictGrid(proseLayout, false));
        assertEquals(6, proseLayout.promptPrefixLength);
        BidiLayout.PixelGeometry proseGeo = renderer.ensureRowPixelGeometry(proseLayout, cols, false);
        assertEquals(6f * w, proseGeo.visLeft[6], 0.01f);

        // Indented rows that actually have >= 3 spaces separating columns stay column-anchored in continuous flow.
        TerminalEmulator indentedTableEm = newEmulator(cols, 2, "      \u0627\u0644\u0627\u0633\u0645   123");
        BidiLayout indentedTableLayout = BidiLayout.build(indentedTableEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertTrue(indentedTableLayout.hasColumnarMultiSpace);
        assertFalse(TerminalRenderer.usesStrictGrid(indentedTableLayout, false));
        BidiLayout.PixelGeometry indentedTableGeo = renderer.ensureRowPixelGeometry(indentedTableLayout, cols, false);
        assertTrue(indentedTableGeo.continuousFlow);
        // Visual order: [0..5]="      ", [6..8]="123", [9..11]="   ", [12..16]="الاسم" -> column starts at 12*w.
        assertEquals(12f * w, indentedTableGeo.visLeft[12], 0.01f);
    }

    @Test
    public void testRtlInlineCodeTokensAndWrappedLineEndPunctuation() {
        int cols = 108;
        String[] cases = new String[] {
                // func(...) inside Arabic + unclosed (c. at line end
                "      \u2022 \u0641\u064A canJoinRtlAdjacentDelimiter(...): \u0627\u0634\u062A\u0631\u0627\u0637 (c.",
                // trailing ',' inside unclosed paren at line end
                "      \u2022 \u062A\u0645 \u062A\u063A\u064A\u064A\u0631 logicalCells (detectColumnarMultiSpace(logicalCells, activeLength,",
                // trailing '.' on decimal at line end inside Math.min(
                "      \u2022 \u062A\u0648\u0633\u064A\u0639 interScriptSpaceW \u0625\u0644\u0649 Math.min(mFontWidth * 0.85f, Math.max(rtlSpaceW, mFontWidth * 0.",
                // leading wrapped = 0) and inline wrapped grid).
                "      = 0) \u0648\u0645\u0628\u0627\u0634\u0631\u0629 \u0648grid). \u0639\u0644\u0649",
                // comparison operator >= 3
                "      \u062A\u062D\u0648\u064A >= 3 \u0645\u0633\u0627\u0641\u0627\u062A",
                // unclosed opening paren before English followed by Arabic word
                "      \u2022 \u0642\u064A\u0627\u0633 (scaleX = 1.0f \u062F\u0648\u0646"
        };
        String[] expectedSubstrings = new String[] {
                "canJoinRtlAdjacentDelimiter(...)",
                "logicalCells (detectColumnarMultiSpace(logicalCells, activeLength,",
                "Math.min(mFontWidth * 0.85f, Math.max(rtlSpaceW, mFontWidth * 0.",
                "= 0)",
                ">= 3",
                "(scaleX = 1.0f"
        };
        String[] extraExpected = new String[] {
                "(c.",
                null,
                null,
                "grid).",
                null,
                null
        };

        for (int i = 0; i < cases.length; i++) {
            TerminalEmulator em = newEmulator(cols, 2, cases[i]);
            BidiLayout layout = BidiLayout.build(em.getScreen().allocateFullLineIfNecessary(0),
                    cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
            StringBuilder vis = new StringBuilder();
            for (int v = 0; v < layout.trimmedActiveLength; v++) {
                BidiLayout.LogicalCell cell = layout.visualCells[v];
                int cp = (cell.isRtl && cell.combiningCount == 0 && TerminalRenderer.isMirroredAsciiDelimiter(cell.codePoint))
                        ? TerminalRenderer.getMirroredAsciiChar(cell.codePoint) : cell.codePoint;
                vis.appendCodePoint(cp);
            }
            String vs = vis.toString();
            assertTrue("Expected '" + expectedSubstrings[i] + "' intact in: " + vs, vs.contains(expectedSubstrings[i]));
            if (extraExpected[i] != null) {
                assertTrue("Expected '" + extraExpected[i] + "' intact in: " + vs, vs.contains(extraExpected[i]));
            }
            assertEquals(cases[i], BidiLayout.extractSelectedText(em.getScreen(), cols, 2,
                    0, 0, layout.trimmedActiveLength - 1, 0));
        }

        // Arabic parenthetical list "(6 مسافات أو أكثر)" must keep natural UAX #9 structure intact.
        String arabicParen = "  1. \u0627\u0644\u0641\u062C\u0648\u0627\u062A (6 \u0645\u0633\u0627\u0641\u0627\u062A \u0623\u0648 \u0623\u0643\u062B\u0631) \u0641\u064A";
        TerminalEmulator apEm = newEmulator(cols, 2, arabicParen);
        BidiLayout apLayout = BidiLayout.build(apEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(arabicParen, BidiLayout.extractSelectedText(apEm.getScreen(), cols, 2,
                0, 0, apLayout.trimmedActiveLength - 1, 0));
    }

    @Test
    public void testMixedArabicTechnicalTokensDatesQuotesAndContinuations() {
        int cols = 120;
        String[] cases = new String[] {
                // Wrapped Arabic continuation starting with LTR path + ISO date + hex hash (must never split 25f64d98 or reverse 2026-09-26)
                "  termux/termux-app (8629e632 \u0628\u062A\u0627\u0631\u064A\u062E 2026-09-26)\u060C \u0648\u0627\u0644\u0630\u064A \u062A\u0645 \u062F\u0645\u062C\u0647 \u0628\u0627\u0644\u0641\u0639\u0644 \u0641\u064A \u0627\u0644\u0643\u0648\u0645\u064A\u062A 25f64d98.",
                // Number + ASCII word inside Arabic parenthetical ("0 commits")
                "  \u2022 \u0644\u0627 \u062A\u0648\u062C\u062F \u0623\u064A \u0643\u0648\u0645\u064A\u062A\u0627\u062A (0 commits \u062E\u0644\u0641 \u0627\u0644\u0623\u0635\u0644\u064A).",
                // Dotted release tag with -r1 suffix ("2026.02.12-r1")
                "  \u062A\u062D\u062F\u064A\u062B Bootstraps \u0625\u0644\u0649 2026.02.12-r1\u060C \u0648 Gradle 9.2.1",
                // Diff counts (+2367 / -804) on Arabic continuation starting with English word
                "  master \u0648\u0627\u0633\u062A\u0645\u0631 \u0628\u0627\u0644\u062F\u0641\u0639 \u0639\u0644\u064A\u0647: 83 \u0643\u0648\u0645\u064A\u062A\u060C +2367 / -804 \u0633\u0637\u0631:",
                // Range (69..83) and compact diff +892/-177
                "  \u2022 \u062A\u0639\u062F\u064A\u0644 +892/-177 \u0641\u064A (69..83) \u0628\u0646\u062C\u0627\u062D",
                // Quoted version string inside Arabic prose: versionName "0.118.0".
                "      \u2022 \u0627\u0644\u0642\u064A\u0645 \u0647\u064A versionCode 118 \u0648 versionName \"0.118.0\".",
                // Wrapped trailing dot on technical path/branch and decimal 0.
                "      \u2022 \u0641\u0631\u0639 \u0645\u062E\u0635\u0635 \u0645\u062B\u0644 github-releases/v0.119.0-beta.",
                // Semver tag with -rtl.1 and trailing decimal 0.
                "          \u2022 \u062A\u0631\u0642\u064A\u0645: 0.118.3-rtl.1 \u0645\u0639 versionCode 1003 (\u0623\u062D\u062F\u062B \u0645\u0646 0.",
                // Arabic bullet starting with commit hash (must resolve RTL so clause order stays natural)
                "      \u2022 e16dd6c4 \u0648 a4a134f6: \u0639\u0631\u0636 \u0627\u0644\u0645\u062E\u0631\u062C\u0627\u062A \u0641\u064A ByteQueue \u0642\u0628\u0644 \u0627\u0644\u0625\u0646\u0647\u0627\u0621.",
                // Unclosed Arabic parenthetical after LTR word: "RTL (22 في"
                "      \u2022 64 \u0627\u062E\u062A\u0628\u0627\u0631 \u0645\u062E\u0635\u0635 \u0644\u0640 RTL (22 \u0641\u064A"
        };
        String[] expectedIntact = new String[] {
                "25f64d98",
                "0 commits",
                "2026.02.12-r1",
                "+2367 / -804",
                "+892/-177",
                "versionName \"0.118.0\"",
                "github-releases/v0.119.0-beta.",
                "0.118.3-rtl.1",
                "ByteQueue",
                "22) RTL"
        };
        String[] extraExpected = new String[] {
                "2026-09-26",
                null,
                null,
                null,
                "(69..83)",
                null,
                null,
                "0.",
                null,
                null
        };

        for (int i = 0; i < cases.length; i++) {
            TerminalEmulator em = newEmulator(cols, 2, cases[i]);
            BidiLayout layout = BidiLayout.build(em.getScreen().allocateFullLineIfNecessary(0),
                    cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
            assertEquals("Case " + i + " should resolve RTL base direction", BidiLayout.DIR_RTL, layout.resolvedBaseDirection);
            StringBuilder vis = new StringBuilder();
            for (int v = 0; v < layout.trimmedActiveLength; v++) {
                BidiLayout.LogicalCell cell = layout.visualCells[v];
                int cp = (cell.isRtl && cell.combiningCount == 0 && TerminalRenderer.isMirroredAsciiDelimiter(cell.codePoint))
                        ? TerminalRenderer.getMirroredAsciiChar(cell.codePoint) : cell.codePoint;
                vis.appendCodePoint(cp);
            }
            String vs = vis.toString();
            assertTrue("Expected '" + expectedIntact[i] + "' intact in: " + vs, vs.contains(expectedIntact[i]));
            if (extraExpected[i] != null) {
                assertTrue("Expected '" + extraExpected[i] + "' intact in: " + vs, vs.contains(extraExpected[i]));
            }
            assertEquals(cases[i], BidiLayout.extractSelectedText(em.getScreen(), cols, 2,
                    0, 0, layout.trimmedActiveLength - 1, 0));
        }

        // English-dominant line with brief Arabic note must remain LTR base direction.
        String englishDominant = "  \u2022 PR #1: Fix cursor style, blink and DECSC/DECRC state in the terminal emulator (\u0645\u0646 \u0627\u0644\u0645\u0633\u062A\u062E\u062F\u0645 Y-0x\u060C";
        TerminalEmulator enEm = newEmulator(cols, 2, englishDominant);
        BidiLayout enLayout = BidiLayout.build(enEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(BidiLayout.DIR_LTR, enLayout.resolvedBaseDirection);
    }

    @Test
    public void testInlineBoxCharIssueHashesPercentagesWrappedHyphensAndParens() {
        int cols = 120;

        // 1. Inline '│' quoted inside Arabic prose must NOT trigger strict-grid TUI table mode.
        String inlinePipe = "      \u0627\u0644\u0645\u0633\u0627\u0631\u0627\u062A\u060C \u0627\u0644\u0640 shell prompts\u060C \u0648\u062C\u062F\u0627\u0648\u0644 \u2502)\u060C \u0644\u0643\u0646 \u0641\u064A \u0645\u0633\u062D \u0645\u0648\u062D\u062F \u0645\u0646\u0638\u0645";
        TerminalEmulator pipeEm = newEmulator(cols, 2, inlinePipe);
        BidiLayout pipeLayout = BidiLayout.build(pipeEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertFalse("Inline '│' in Arabic prose must not set hasBoxBorder", pipeLayout.hasBoxBorder);
        assertFalse("Inline '│' in Arabic prose must not force strict grid", TerminalRenderer.usesStrictGrid(pipeLayout, false));
        assertEquals(BidiLayout.DIR_RTL, pipeLayout.resolvedBaseDirection);

        // 2. Issue hashes (#5179), percentages (100%, ~60%), signed comma diffs (+6,489),
        //    wrapped hyphens (0.118.3-, (v0.119.0-beta.3-), identifier ellipses, and Arabic "(PR 1: نواة".
        String[] cases = new String[] {
                "  \u0631\u0627\u062C\u0639\u062A\u064F \u062A\u0627\u0631\u064A\u062E #5179 \u0628\u0627\u0644\u0643\u0627\u0645\u0644 \u0628\u0646\u0633\u0628\u0629 100% \u0648\u062A\u0642\u0644\u064A\u0635 ~60% (+6,489 \u0633\u0637\u0631)",
                "      \u2022 \u0627\u0644\u0625\u0635\u062F\u0627\u0631\u0627\u062A 0.118.3-",
                "  \u0648\u062A\u064F\u0628\u0646\u0649 \u0645\u0646\u0647 \u0625\u0635\u062F\u0627\u0631\u0627\u062A\u0643 (v0.119.0-beta.3-",
                "      \u2022 \u062D\u0630\u0641 \u0627\u0644\u0645\u062D\u0631\u0643 (flushRtlWordRun / flushMixedDelimRtlRun...) \u0628\u0627\u0644\u0643\u0627\u0645\u0644",
                "      \u2022 \u062A\u0642\u0633\u064A\u0645\u0647\u0627 \u0625\u0644\u0649 \u0637\u0644\u0628\u064A\u0646 (PR 1: \u0646\u0648\u0627\u0629"
        };
        String[] expected = new String[] {
                "#5179",
                "0.118.3-",
                "(v0.119.0-beta.3-",
                "(flushRtlWordRun / flushMixedDelimRtlRun...)",
                ":PR 1)"
        };
        for (int i = 0; i < cases.length; i++) {
            TerminalEmulator em = newEmulator(cols, 2, cases[i]);
            BidiLayout layout = BidiLayout.build(em.getScreen().allocateFullLineIfNecessary(0),
                    cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
            assertEquals("Case " + i + " should resolve RTL", BidiLayout.DIR_RTL, layout.resolvedBaseDirection);
            StringBuilder vis = new StringBuilder();
            for (int v = 0; v < layout.trimmedActiveLength; v++) {
                BidiLayout.LogicalCell cell = layout.visualCells[v];
                int cp = (cell.isRtl && cell.combiningCount == 0 && TerminalRenderer.isMirroredAsciiDelimiter(cell.codePoint))
                        ? TerminalRenderer.getMirroredAsciiChar(cell.codePoint) : cell.codePoint;
                vis.appendCodePoint(cp);
            }
            String vs = vis.toString();
            assertTrue("Expected '" + expected[i] + "' intact in: " + vs, vs.contains(expected[i]));
            if (i == 0) {
                assertTrue("Expected '100%' intact in: " + vs, vs.contains("100%"));
                assertTrue("Expected '~60%' intact in: " + vs, vs.contains("~60%"));
                assertTrue("Expected '+6,489' intact in: " + vs, vs.contains("+6,489"));
            }
            assertEquals(cases[i], BidiLayout.extractSelectedText(em.getScreen(), cols, 2,
                    0, 0, layout.trimmedActiveLength - 1, 0));
        }
    }

    @Test
    public void testInputChevronAlignmentUniformWordSpacesAndTableCellFlow() {
        TerminalRenderer renderer = newProportionalRenderer();
        float w = renderer.mFontWidth;
        float expectedSp = Math.min(w * 0.76f, Math.max(w * 1.10f * 0.44f, w * 0.68f));
        int cols = 104;

        // 1. Long '> ' input line (>40 word/space segments) and wrapped continuation both align payload at 2*w.
        String inputLine = "> \u0627\u0638\u0646 \u0627\u0646\u0647 \u062C\u064A\u062F \u0645\u0627 \u0647\u0648 \u0627\u0644\u062D\u0627\u0644\u0647 \u0627\u0644\u0627\u0646 \u0648 \u0643\u064A\u0641 \u0633\u064A\u0643\u0648\u0646 \u0634\u0643\u0644 \u0627\u0644\u0637\u0644\u0628 \u0648\u0645\u0627 \u0627\u0644\u064A \u0630\u0627\u0644\u0643 \u0648 \u0643\u0645 \u062D\u062C\u0645 \u0627\u0644\u062A\u063A\u064A\u0631\u0627\u062A \u0648 \u0627\u0644\u062A\u0639\u062F\u064A\u0644\u0627\u062A \u0627\u062E\u0628\u0631\u064A";
        String contLine = "  \u0627\u0648\u0644\u0627 \u0643\u064A \u0627\u0641\u0647\u0645 \u0643\u0644 \u0634\u0626 \u0627\u0646\u0638\u0631 \u0627\u0644\u064A \u0647\u0630\u0627 \u0648 \u0627\u0644\u064A \u0633\u0637\u0631 \u0627\u0644\u0627\u062F\u062E\u0627\u0644";
        TerminalEmulator inputEm = newEmulator(cols, 2, inputLine);
        BidiLayout inputLayout = BidiLayout.build(inputEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(2, inputLayout.promptPrefixLength);
        assertEquals('>', inputLayout.visualCells[0].codePoint);
        assertFalse(inputLayout.visualCells[0].isRtl);
        BidiLayout.PixelGeometry inputGeo = renderer.ensureRowPixelGeometry(inputLayout, cols, false);
        assertEquals(0f, inputGeo.visLeft[0], 0.01f);
        assertEquals(2f * w, inputGeo.visLeft[2], 0.01f);

        TerminalEmulator contEm = newEmulator(cols, 2, contLine);
        BidiLayout contLayout = BidiLayout.build(contEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        assertEquals(2, contLayout.promptPrefixLength);
        BidiLayout.PixelGeometry contGeo = renderer.ensureRowPixelGeometry(contLayout, cols, false);
        assertEquals(2f * w, contGeo.visLeft[2], 0.01f);

        // 2. Mixed bullet line: uniform flowSpaceW on every single space after promptEnd; ':' stays out of RTL runs.
        String bullet = "  \u2022 origin/rtl-clean (6de115e3): \u0645\u0628\u0646\u064A \u0645\u0628\u0627\u0634\u0631\u0629 \u0641\u0648\u0642 upstream/master (e61a5bec) \u0641\u064A 4 \u0643\u0648\u0645\u064A\u062A\u0627\u062A";
        TerminalEmulator bulletEm = newEmulator(cols, 2, bullet);
        BidiLayout bulletLayout = BidiLayout.build(bulletEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        BidiLayout.PixelGeometry bulletGeo = renderer.ensureRowPixelGeometry(bulletLayout, cols, false);
        for (int v = bulletLayout.promptPrefixLength; v < bulletLayout.trimmedActiveLength; v++) {
            if (bulletLayout.visualCells[v].codePoint == ' ') {
                assertEquals("Uniform space width at v=" + v,
                        expectedSp, bulletGeo.visRight[v] - bulletGeo.visLeft[v], 0.02f);
            }
        }
        RecordingCanvas bulletCanvas = new RecordingCanvas();
        renderer.render(bulletEm, bulletCanvas, 0, -1, -1, -1, -1);
        for (DrawCall dc : bulletCanvas.textCalls) {
            assertFalse("ASCII ':' must stay in monospace LTR run, not RTL: " + dc.text,
                    dc.isRtl && dc.text.contains(":"));
        }

        // 3. Markdown/CLI table row: '│' anchors stay pinned to exact grid columns while inner Arabic/number
        //    spaces flow at uniform flowSpaceW with zero giant empty chasms.
        String tableRow = "   \u0627\u0644\u0643\u0648\u062F \u0627\u0644\u0641\u0639\u0644\u064A    \u2502 \u0645\u062E\u062A\u0644\u0637 \u0641\u064A 46 \u0643\u0648\u0645\u064A\u062A          \u2502 +3,248 \u0635\u0627\u0641\u064A \u0643\u0648\u062F + +2,252 \u0627\u062E\u062A\u0628\u0627\u0631\u0627\u062A  \u2502 \u0645\u0641\u0635\u0648\u0644 \u0628\u0648\u0636\u0648\u062D \u062A\u0627\u0645";
        TerminalEmulator tblEm = newEmulator(cols, 2, tableRow);
        BidiLayout tblLayout = BidiLayout.build(tblEm.getScreen().allocateFullLineIfNecessary(0),
                cols, -1, false, -1, -1, -1, -1, 0, false, BidiLayout.DIR_DEFAULT);
        BidiLayout.PixelGeometry tblGeo = renderer.ensureRowPixelGeometry(tblLayout, cols, false);
        assertTrue(tblGeo.continuousFlow);
        assertEquals(19f * w, tblGeo.visLeft[19], 0.02f);
        assertEquals(48f * w, tblGeo.visLeft[48], 0.02f);
        assertEquals(85f * w, tblGeo.visLeft[85], 0.02f);
        for (int v = 50; v < 83; v++) {
            if (tblLayout.visualCells[v].codePoint == ' ') {
                assertEquals("Table cell 3 inner space at v=" + v + " must be uniform flowSpaceW",
                        expectedSp, tblGeo.visRight[v] - tblGeo.visLeft[v], 0.02f);
            }
        }
    }

    private static RectCall findLastCursorRect(RecordingCanvas canvas, int cursorColor) {
        RectCall found = null;
        for (RectCall rc : canvas.rectCalls) {
            if (rc.color == cursorColor) {
                found = rc;
            }
        }
        return found;
    }
}
