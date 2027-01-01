package com.termux.view;

import android.graphics.Typeface;

import com.termux.terminal.TerminalBuffer;
import com.termux.terminal.TerminalRow;
import com.termux.terminal.TextStyle;
import com.termux.terminal.WcWidth;

import java.text.Bidi;
import java.util.Arrays;

/**
 * Maps logical terminal grid cells to visual display columns using Unicode Bidirectional
 * Algorithm (UAX #9) reordering, shell-prompt isolation, and TUI box-border awareness.
 *
 * <p>Stores visual selection bounds in visual column space consistently across both cache-hit
 * and cache-miss paths, avoids heap boxing on reordering, and tracks paragraph base direction
 * so wrapped continuation rows preserve the paragraph's RTL/LTR base direction.
 */
public final class BidiLayout {

    /** Infer base direction from prompt-isolated content using first-strong UAX #9. */
    public static final byte DIR_DEFAULT = 0;
    /** Explicit Left-to-Right paragraph base direction. */
    public static final byte DIR_LTR = 1;
    /** Explicit Right-to-Left paragraph base direction. */
    public static final byte DIR_RTL = 2;
    /** Bitmask flag indicating an unwrapped paragraph root began with a left-anchored prompt. */
    static final int INHERITED_PROMPT_FLAG = 0x10;
    static final int INHERITED_DIR_MASK = 0x03;

    /** Cached visual pixel geometry per row so rendering, hit-testing, selection, and cursor agree to the sub-pixel. */
    public static final class PixelGeometry {
        public final float[] visLeft;
        public final float[] visRight;
        public final boolean continuousFlow;
        public final float contentLeft;
        public final float contentRight;
        public final float scaleX;
        public final float rtlSpaceWidth;
        final int textSize;
        final Typeface typeface;
        final float fontWidth;
        final boolean altBuffer;

        PixelGeometry(float[] visLeft, float[] visRight, boolean continuousFlow,
                      float contentLeft, float contentRight, float scaleX, float rtlSpaceWidth,
                      int textSize, Typeface typeface, float fontWidth, boolean altBuffer) {
            this.visLeft = visLeft;
            this.visRight = visRight;
            this.continuousFlow = continuousFlow;
            this.contentLeft = contentLeft;
            this.contentRight = contentRight;
            this.scaleX = scaleX;
            this.rtlSpaceWidth = rtlSpaceWidth;
            this.textSize = textSize;
            this.typeface = typeface;
            this.fontWidth = fontWidth;
            this.altBuffer = altBuffer;
        }

        boolean matches(int textSize, Typeface typeface, float fontWidth, boolean altBuffer) {
            return this.textSize == textSize
                    && this.typeface == typeface
                    && this.fontWidth == fontWidth
                    && this.altBuffer == altBuffer;
        }

        public int findVisualColAtX(float x, boolean clampToActive, int activeLength) {
            int columns = visLeft.length;
            if (columns <= 0) return 0;
            if (!continuousFlow) {
                int col = (fontWidth > 0f) ? (int) (x / fontWidth) : 0;
                return Math.max(0, Math.min(columns - 1, col));
            }
            if (activeLength <= 0) return 0;
            if (x < visLeft[0]) return 0;
            int limit = clampToActive ? activeLength : columns;
            for (int v = 0; v < limit; v++) {
                if (x < visRight[v]) return v;
            }
            return limit - 1;
        }
    }

    private static final int MAX_COMBINING = 15;
    private static final int MAX_WRAP_WALK = 32;
    private static final int PROMPT_SCAN_LIMIT = 64;

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {
        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    private static final class Scratch {
        char[] bidiChars = new char[256];
        byte[] levels = new byte[256];
        int[] activeVisToLog = new int[256];

        void ensureCapacity(int size) {
            if (bidiChars.length < size) {
                int newCap = Math.max(size, bidiChars.length * 2);
                bidiChars = new char[newCap];
                levels = new byte[newCap];
                activeVisToLog = new int[newCap];
            }
        }
    }

    /** Visual representation of a single terminal grid column. */
    public static final class LogicalCell {
        public int codePoint;
        public int[] combiningChars;
        public int combiningCount;
        public long style;
        public boolean insideCursor;
        public boolean insideSelection;
        public int displayWidth;
        public boolean isRtl;
        public int originalColumn;
        public boolean hasBitmap;

        void reset(long cellStyle, int column) {
            codePoint = ' ';
            combiningCount = 0;
            style = cellStyle;
            insideCursor = false;
            insideSelection = false;
            displayWidth = 1;
            isRtl = false;
            originalColumn = column;
            hasBitmap = TextStyle.isTerminalBitmap(cellStyle);
        }

        void addCombiningChar(int cp) {
            if (combiningChars == null) {
                combiningChars = new int[4];
            } else if (combiningCount >= combiningChars.length) {
                if (combiningCount >= MAX_COMBINING) return;
                combiningChars = Arrays.copyOf(combiningChars, Math.min(MAX_COMBINING, combiningChars.length * 2));
            }
            if (combiningCount < MAX_COMBINING) {
                combiningChars[combiningCount++] = cp;
            }
        }
    }

    public final LogicalCell[] visualCells;
    public final int[] logicalToVisual;
    public final int[] visualToLogical;
    public final byte inputParagraphDirection;
    public final boolean inputParagraphStartsWithPrompt;
    public final byte resolvedBaseDirection;
    public final boolean isIdentity;
    public final int trimmedActiveLength;
    public final int promptPrefixLength;
    public final boolean hasBoxBorder;
    public final boolean hasBitmap;
    public final boolean hasColumnarMultiSpace;
    public final boolean paragraphStartsWithPrompt;

    // Tracks last rendered dynamic cursor/selection state to skip per-cell loops on static frames.
    private int mRenderedCursorCol = -2;
    private int mRenderedVSelStart = -2;
    private int mRenderedVSelEnd = -2;
    public PixelGeometry mPixelGeometry;

    private BidiLayout(LogicalCell[] visualCells, int[] logicalToVisual, int[] visualToLogical,
                       byte inputParagraphDirection, boolean inputParagraphStartsWithPrompt,
                       byte resolvedBaseDirection, boolean isIdentity,
                       int trimmedActiveLength, int promptPrefixLength,
                       boolean hasBoxBorder, boolean hasBitmap, boolean hasColumnarMultiSpace,
                       boolean paragraphStartsWithPrompt) {
        this.visualCells = visualCells;
        this.logicalToVisual = logicalToVisual;
        this.visualToLogical = visualToLogical;
        this.inputParagraphDirection = inputParagraphDirection;
        this.inputParagraphStartsWithPrompt = inputParagraphStartsWithPrompt;
        this.resolvedBaseDirection = resolvedBaseDirection;
        this.isIdentity = isIdentity;
        this.trimmedActiveLength = trimmedActiveLength;
        this.promptPrefixLength = promptPrefixLength;
        this.hasBoxBorder = hasBoxBorder;
        this.hasBitmap = hasBitmap;
        this.hasColumnarMultiSpace = hasColumnarMultiSpace;
        this.paragraphStartsWithPrompt = paragraphStartsWithPrompt;
    }

    /** Backward-compatible entry point defaulting to {@link #DIR_DEFAULT}. */
    public static BidiLayout build(TerminalRow rowObject, int columns, int cursorCol, boolean cursorVisible,
                                   int selectionY1, int selectionY2, int selectionX1, int selectionX2,
                                   int row, boolean isForRendering) {
        return build(rowObject, columns, cursorCol, cursorVisible,
                selectionY1, selectionY2, selectionX1, selectionX2, row, isForRendering, DIR_DEFAULT, false);
    }

    /** Backward-compatible entry point preserving 11-argument callers. */
    public static BidiLayout build(TerminalRow rowObject, int columns, int cursorCol, boolean cursorVisible,
                                   int selectionY1, int selectionY2, int selectionX1, int selectionX2,
                                   int row, boolean isForRendering, byte paragraphDirection) {
        return build(rowObject, columns, cursorCol, cursorVisible,
                selectionY1, selectionY2, selectionX1, selectionX2, row, isForRendering, paragraphDirection, false);
    }

    /**
     * Builds or retrieves a cached visual layout for {@code rowObject}.
     * Selection coordinates {@code selectionX1}/{@code selectionX2} are always in visual column space.
     */
    public static BidiLayout build(TerminalRow rowObject, int columns, int cursorCol, boolean cursorVisible,
                                   int selectionY1, int selectionY2, int selectionX1, int selectionX2,
                                   int row, boolean isForRendering, byte paragraphDirection,
                                   boolean inheritedStartsWithPrompt) {
        int effectiveCursorCol = cursorVisible ? cursorCol : -1;
        int vSelStart = -1;
        int vSelEnd = -1;
        if (isForRendering && selectionY1 >= Integer.MIN_VALUE && row >= selectionY1 && row <= selectionY2 && selectionX1 >= 0 && selectionX2 >= 0) {
            if (selectionY1 == selectionY2) {
                vSelStart = Math.min(selectionX1, selectionX2);
                vSelEnd = Math.max(selectionX1, selectionX2);
            } else if (row == selectionY1) {
                vSelStart = selectionX1;
                vSelEnd = columns - 1;
            } else if (row == selectionY2) {
                vSelStart = 0;
                vSelEnd = selectionX2;
            } else {
                vSelStart = 0;
                vSelEnd = columns - 1;
            }
        }

        // 1. Fast-path: reuse cached layout on matching columns and paragraph context.
        if (rowObject.mCachedBidiLayout instanceof BidiLayout) {
            BidiLayout cached = (BidiLayout) rowObject.mCachedBidiLayout;
            if (cached.visualCells.length == columns
                    && cached.inputParagraphDirection == paragraphDirection
                    && cached.inputParagraphStartsWithPrompt == inheritedStartsWithPrompt) {
                if (isForRendering) {
                    if (cached.mRenderedCursorCol == effectiveCursorCol
                            && cached.mRenderedVSelStart == vSelStart
                            && cached.mRenderedVSelEnd == vSelEnd) {
                        return cached;
                    }
                    boolean hasSel = (vSelStart >= 0);
                    for (int i = 0; i < columns; i++) {
                        LogicalCell cell = cached.visualCells[i];
                        int lCol = cached.visualToLogical[i];
                        cell.style = rowObject.getStyle(lCol);
                        cell.insideCursor = (lCol == effectiveCursorCol);
                        cell.insideSelection = hasSel && (i >= vSelStart && i <= vSelEnd);
                    }
                    cached.mRenderedCursorCol = effectiveCursorCol;
                    cached.mRenderedVSelStart = vSelStart;
                    cached.mRenderedVSelEnd = vSelEnd;
                }
                return cached;
            }
        }

        // 2. Cache miss: extract logical cells from TerminalRow.
        LogicalCell[] logicalCells = new LogicalCell[columns];
        for (int i = 0; i < columns; i++) {
            LogicalCell c = new LogicalCell();
            c.reset(rowObject.getStyle(i), i);
            logicalCells[i] = c;
        }

        char[] rowChars = rowObject.mText;
        int rowCharsLen = rowObject.getSpaceUsed();
        int charIdx = 0;
        int col = 0;

        while (col < columns && charIdx < rowCharsLen) {
            int cp = Character.codePointAt(rowChars, charIdx);
            charIdx += Character.charCount(cp);

            int w = WcWidth.width(cp);
            if (w <= 0) {
                // Guard against orphan combining char at start of cell without stalling column cursor.
                w = 1;
            }

            LogicalCell cell = logicalCells[col];
            cell.codePoint = cp;
            cell.displayWidth = (w == 2 && col + 1 >= columns) ? 1 : w;

            // Consume all zero-width modifiers/diacritics attached to this cell (up to MAX_COMBINING).
            while (charIdx < rowCharsLen) {
                int nextCp = Character.codePointAt(rowChars, charIdx);
                if (WcWidth.width(nextCp) == 0) {
                    cell.addCombiningChar(nextCp);
                    charIdx += Character.charCount(nextCp);
                } else {
                    break;
                }
            }

            if (cell.displayWidth == 2) {
                LogicalCell cont = logicalCells[col + 1];
                cont.codePoint = 0;
                cont.displayWidth = 0;
                col += 2;
            } else {
                col += 1;
            }
        }

        // Trim trailing plain blank spaces so trailing padding stays on visual right.
        int activeLength = columns;
        while (activeLength > 0) {
            LogicalCell c = logicalCells[activeLength - 1];
            if (c.codePoint == ' ' && c.combiningCount == 0 && !c.hasBitmap) {
                activeLength--;
            } else {
                break;
            }
        }

        LogicalCell[] visualCells = new LogicalCell[columns];
        int[] logicalToVisual = new int[columns];
        int[] visualToLogical = new int[columns];

        byte resolvedDir = (paragraphDirection == DIR_RTL) ? DIR_RTL : DIR_LTR;
        boolean allIdentity = true;
        int promptEnd = 0;
        boolean hasShellPrompt = false;
        boolean hasBoxBorder = false;
        boolean hasBitmap = false;
        boolean hasColumnarMultiSpace = false;

        if (activeLength == 0 || (!rowObject.mMayContainRtlOrBidi && paragraphDirection != DIR_RTL)) {
            for (int i = 0; i < columns; i++) {
                logicalToVisual[i] = i;
                visualToLogical[i] = i;
                visualCells[i] = logicalCells[i];
                if (logicalCells[i].hasBitmap) hasBitmap = true;
            }
            resolvedDir = (paragraphDirection == DIR_RTL) ? DIR_RTL : DIR_LTR;
        } else {
            Scratch s = SCRATCH.get();
            s.ensureCapacity(activeLength);
            char[] bidiChars = s.bidiChars;
            byte[] levels = s.levels;
            int[] activeVisToLog = s.activeVisToLog;

            int verticalBorders = 0;
            int otherBoxChars = 0;
            boolean hasAnyRtl = false;
            for (int i = 0; i < activeLength; i++) {
                LogicalCell lc = logicalCells[i];
                int cp = lc.codePoint;
                char mapped;
                if (lc.hasBitmap) {
                    hasBitmap = true;
                    mapped = 'A'; // Never reverse pixel tiles of a Sixel/inline bitmap.
                } else if (cp == 0) {
                    mapped = (i > 0) ? bidiChars[i - 1] : ' ';
                } else if (cp <= 0xFFFF) {
                    mapped = (char) cp;
                    if (isBoxDrawingChar(cp)) {
                        if (isVerticalBoxBorder(cp)) {
                            verticalBorders++;
                        } else {
                            otherBoxChars++;
                        }
                    }
                } else {
                    mapped = mapSupplementaryToDirectionChar(cp);
                }
                bidiChars[i] = mapped;
                activeVisToLog[i] = i;
                levels[i] = 0;
                if (!hasAnyRtl && isRtlCharacterDirection(mapped)) {
                    hasAnyRtl = true;
                }
            }

            // Treat '│' as a TUI table border only when repeated or framed by whitespace/box chars,
            // never when cited inline inside Arabic prose (e.g. "وجداول │)، لكن").
            boolean hasVerticalBoxBorder = false;
            if (verticalBorders > 0) {
                for (int i = 0; i < activeLength; i++) {
                    if (isVerticalBoxBorder(logicalCells[i].codePoint)
                            && isStructuralVerticalBorder(logicalCells, i, activeLength, verticalBorders)) {
                        hasVerticalBoxBorder = true;
                        break;
                    }
                }
            }
            hasBoxBorder = hasVerticalBoxBorder || otherBoxChars >= 2 || (otherBoxChars == 1 && activeLength == 1);

            if (paragraphDirection != DIR_DEFAULT) {
                int bidiFlag = (paragraphDirection == DIR_RTL)
                        ? Bidi.DIRECTION_RIGHT_TO_LEFT
                        : Bidi.DIRECTION_LEFT_TO_RIGHT;
                reorderSlice(bidiChars, 0, activeLength, bidiFlag, activeVisToLog, levels, logicalCells);
                resolvedDir = paragraphDirection;
            } else if (hasVerticalBoxBorder && hasAnyRtl) {
                reorderBoxTableCells(logicalCells, bidiChars, activeLength, activeVisToLog, levels);
                resolvedDir = DIR_LTR;
            } else {
                promptEnd = hasAnyRtl ? detectPromptPrefixLength(logicalCells, bidiChars, activeLength) : 0;
                hasShellPrompt = (promptEnd > 0);
                if (!hasShellPrompt && hasAnyRtl) {
                    promptEnd = detectLeadingIndentLength(logicalCells, bidiChars, activeLength);
                }
                int sliceStart = (promptEnd > 0) ? promptEnd : 0;
                int bidiDir = resolvePayloadBidiDirection(bidiChars, sliceStart, activeLength, hasShellPrompt);
                boolean payloadLtr = reorderSlice(bidiChars, sliceStart, activeLength,
                        bidiDir, activeVisToLog, levels, logicalCells);
                resolvedDir = payloadLtr ? DIR_LTR : DIR_RTL;
            }

            for (int i = 0; i < activeLength; i++) {
                int lCol = activeVisToLog[i];
                visualToLogical[i] = lCol;
                logicalToVisual[lCol] = i;
                visualCells[i] = logicalCells[lCol];
                if (lCol != i || visualCells[i].isRtl) {
                    allIdentity = false;
                }
            }
            for (int i = activeLength; i < columns; i++) {
                logicalToVisual[i] = i;
                visualToLogical[i] = i;
                visualCells[i] = logicalCells[i];
                if (logicalCells[i].hasBitmap) hasBitmap = true;
            }

            hasColumnarMultiSpace = detectColumnarMultiSpace(logicalCells, activeLength, promptEnd);
        }

        if (isForRendering) {
            boolean hasSel = (vSelStart >= 0);
            for (int i = 0; i < columns; i++) {
                LogicalCell cell = visualCells[i];
                int lCol = visualToLogical[i];
                cell.insideCursor = (lCol == effectiveCursorCol);
                cell.insideSelection = hasSel && (i >= vSelStart && i <= vSelEnd);
            }
        }

        boolean effectiveStartsWithPrompt = (paragraphDirection == DIR_DEFAULT)
                ? hasShellPrompt
                : inheritedStartsWithPrompt;

        BidiLayout newLayout = new BidiLayout(visualCells, logicalToVisual, visualToLogical,
                paragraphDirection, inheritedStartsWithPrompt,
                resolvedDir, allIdentity, activeLength, promptEnd,
                hasBoxBorder, hasBitmap, hasColumnarMultiSpace, effectiveStartsWithPrompt);
        if (isForRendering) {
            newLayout.mRenderedCursorCol = effectiveCursorCol;
            newLayout.mRenderedVSelStart = vSelStart;
            newLayout.mRenderedVSelEnd = vSelEnd;
        }
        rowObject.mLogicalToVisual = logicalToVisual;
        rowObject.mVisualToLogical = visualToLogical;
        rowObject.mCachedBidiLayout = newLayout;
        return newLayout;
    }

    /**
     * Resolves the inherited paragraph base direction for {@code row} by walking backward through
     * wrapped lines ({@code mLineWrap == true}). Returns {@link #DIR_DEFAULT} if {@code row} starts
     * a new unwrapped paragraph.
     */
    public static byte resolveInheritedDirection(TerminalBuffer screen, int row, int columns) {
        return (byte) (resolveInheritedContext(screen, row, columns) & INHERITED_DIR_MASK);
    }

    /**
     * Resolves both inherited base direction (low 2 bits) and whether the unwrapped paragraph root
     * started with a left-anchored shell prompt ({@link #INHERITED_PROMPT_FLAG}).
     */
    public static int resolveInheritedContext(TerminalBuffer screen, int row, int columns) {
        if (screen == null || columns <= 0) return DIR_DEFAULT;
        int minRow = -screen.getActiveTranscriptRows();
        if (row <= minRow || !screen.getLineWrap(row - 1)) {
            return DIR_DEFAULT;
        }

        int firstWrappedRow = row - 1;
        int steps = 1;
        while (firstWrappedRow > minRow && steps < MAX_WRAP_WALK && screen.getLineWrap(firstWrappedRow - 1)) {
            firstWrappedRow--;
            steps++;
        }

        byte dir = DIR_DEFAULT;
        boolean startsWithPrompt = false;
        for (int r = firstWrappedRow; r < row; r++) {
            int internalRow = screen.externalToInternalRow(r);
            TerminalRow tr = screen.allocateFullLineIfNecessary(internalRow);
            if (tr == null) {
                dir = DIR_LTR;
                startsWithPrompt = false;
                continue;
            }
            if (!tr.mMayContainRtlOrBidi && dir != DIR_RTL) {
                dir = DIR_LTR;
                if (r == firstWrappedRow) startsWithPrompt = false;
            } else {
                BidiLayout l = build(tr, columns, -1, false, -1, -1, -1, -1, r, false, dir, startsWithPrompt);
                dir = l.resolvedBaseDirection;
                startsWithPrompt = l.paragraphStartsWithPrompt;
            }
        }
        byte resolvedDir = (dir == DIR_DEFAULT) ? DIR_LTR : dir;
        return resolvedDir | (startsWithPrompt ? INHERITED_PROMPT_FLAG : 0);
    }

    /**
     * Detects leading structural indentation ({@code >= 2} plain spaces, optionally followed by a CLI/Markdown
     * bullet or ordered-list marker and up to two spaces) before RTL content so indented prose and lists
     * stay vertically aligned on the left margin instead of throwing spaces or markers to the visual right.
     */
    private static int detectLeadingIndentLength(LogicalCell[] cells, char[] bidiChars, int activeLength) {
        int spaceCount = 0;
        while (spaceCount < activeLength && isPlainBlank(cells[spaceCount])) {
            spaceCount++;
        }
        if (spaceCount < 2 || spaceCount >= activeLength) {
            return 0;
        }
        boolean tailHasRtl = false;
        for (int i = spaceCount; i < activeLength; i++) {
            if (isRtlCharacterDirection(bidiChars[i])) {
                tailHasRtl = true;
                break;
            }
        }
        if (!tailHasRtl) {
            return 0;
        }

        int pos = spaceCount;
        int cp = cells[pos].codePoint;
        if ((cp == 0x2022 || cp == '-' || cp == '*' || cp == '+'
                || cp == 0x25E6 || cp == 0x25AA || cp == 0x2023)
                && pos + 1 < activeLength && isPlainBlank(cells[pos + 1])) {
            pos += 2;
            if (pos < activeLength && isPlainBlank(cells[pos])) pos++;
        } else if (cp >= '0' && cp <= '9') {
            int numEnd = pos;
            while (numEnd < activeLength && cells[numEnd].codePoint >= '0' && cells[numEnd].codePoint <= '9') {
                numEnd++;
            }
            if (numEnd > pos && numEnd + 1 < activeLength
                    && (cells[numEnd].codePoint == '.' || cells[numEnd].codePoint == ')')
                    && isPlainBlank(cells[numEnd + 1])) {
                pos = numEnd + 2;
                if (pos < activeLength && isPlainBlank(cells[pos])) pos++;
            }
        }
        return (pos < activeLength) ? pos : spaceCount;
    }

    /** Returns true when logical cells contain >= 3 consecutive plain spaces bounded by non-space tokens (table columns). */
    private static boolean detectColumnarMultiSpace(LogicalCell[] logicalCells, int activeLength, int promptEnd) {
        int scanStart = Math.max(0, promptEnd);
        int i = scanStart;
        while (i < activeLength && isPlainBlank(logicalCells[i])) {
            i++; // Skip leading indentation.
        }
        int consecutiveSpaces = 0;
        for (; i < activeLength; i++) {
            if (isPlainBlank(logicalCells[i])) {
                consecutiveSpaces++;
                if (consecutiveSpaces >= 3) {
                    return true;
                }
            } else {
                consecutiveSpaces = 0;
            }
        }
        return false;
    }

    private static boolean isPlainBlank(LogicalCell cell) {
        return cell == null || (cell.codePoint == ' ' && cell.combiningCount == 0 && !cell.hasBitmap && cell.displayWidth == 1);
    }

    /**
     * Extracts clipboard text matching visual selection bounds across single-line, multi-line,
     * mixed RTL/LTR, wide characters, and wrapped rows.
     */
    public static String extractSelectedText(TerminalBuffer screen, int columns, int screenRows,
                                             int selX1, int selY1, int selX2, int selY2) {
        if (screen == null || columns <= 0 || selY1 > selY2) return "";
        int minRow = -screen.getActiveTranscriptRows();
        if (selY1 < minRow) selY1 = minRow;
        if (selY2 >= screenRows) selY2 = screenRows - 1;
        if (selY1 > selY2) return "";

        StringBuilder result = new StringBuilder();
        int inheritedCtx = resolveInheritedContext(screen, selY1, columns);
        byte paragraphDir = (byte) (inheritedCtx & INHERITED_DIR_MASK);
        boolean paragraphHasPrompt = (inheritedCtx & INHERITED_PROMPT_FLAG) != 0;

        for (int row = selY1; row <= selY2; row++) {
            int vStart;
            int vEnd;
            if (selY1 == selY2) {
                vStart = Math.min(selX1, selX2);
                vEnd = Math.max(selX1, selX2);
            } else if (row == selY1) {
                vStart = selX1;
                vEnd = columns - 1;
            } else if (row == selY2) {
                vStart = 0;
                vEnd = selX2;
            } else {
                vStart = 0;
                vEnd = columns - 1;
            }
            if (vStart < 0) vStart = 0;
            if (vEnd >= columns) vEnd = columns - 1;

            int internalRow = screen.externalToInternalRow(row);
            TerminalRow rowObject = screen.allocateFullLineIfNecessary(internalRow);
            boolean rowLineWrap = screen.getLineWrap(row);

            if (rowObject == null) {
                if (!rowLineWrap && row < selY2 && row < screenRows - 1) result.append('\n');
                paragraphDir = rowLineWrap ? DIR_LTR : DIR_DEFAULT;
                paragraphHasPrompt = rowLineWrap && paragraphHasPrompt;
                continue;
            }

            if (!rowObject.mMayContainRtlOrBidi && paragraphDir != DIR_RTL) {
                appendLtrRowSelection(result, rowObject, columns, vStart, vEnd, rowLineWrap);
                if (!rowLineWrap && row < selY2 && row < screenRows - 1) result.append('\n');
                paragraphDir = rowLineWrap ? DIR_LTR : DIR_DEFAULT;
                if (!rowLineWrap) paragraphHasPrompt = false;
                continue;
            }

            BidiLayout layout = build(rowObject, columns, -1, false, -1, -1, -1, -1, row, false,
                    paragraphDir, paragraphHasPrompt);
            if (layout.isIdentity) {
                appendLtrRowSelection(result, rowObject, columns, vStart, vEnd, rowLineWrap);
            } else {
                appendBidiRowSelection(result, rowObject, layout, columns, vStart, vEnd, rowLineWrap);
            }

            if (!rowLineWrap && row < selY2 && row < screenRows - 1) result.append('\n');
            paragraphDir = rowLineWrap ? layout.resolvedBaseDirection : DIR_DEFAULT;
            paragraphHasPrompt = rowLineWrap && layout.paragraphStartsWithPrompt;
        }
        return result.toString();
    }

    private static void appendLtrRowSelection(StringBuilder out, TerminalRow rowObject, int columns,
                                              int x1, int x2Inclusive, boolean rowLineWrap) {
        int x2 = Math.min(columns, x2Inclusive + 1);
        int x1Index = rowObject.findStartOfColumn(x1);
        int x2Index = (x2 < columns) ? rowObject.findStartOfColumn(x2) : rowObject.getSpaceUsed();
        if (x2Index == x1Index && x2 + 1 <= columns) {
            x2Index = (x2 + 1 < columns) ? rowObject.findStartOfColumn(x2 + 1) : rowObject.getSpaceUsed();
        }
        char[] line = rowObject.mText;
        int lastPrintingCharIndex = -1;
        if (rowLineWrap && x2 == columns) {
            lastPrintingCharIndex = x2Index - 1;
        } else {
            for (int i = x1Index; i < x2Index; i++) {
                if (line[i] != ' ') lastPrintingCharIndex = i;
            }
        }
        int len = lastPrintingCharIndex - x1Index + 1;
        if (lastPrintingCharIndex != -1 && len > 0) {
            out.append(line, x1Index, len);
        }
    }

    private static void appendBidiRowSelection(StringBuilder out, TerminalRow rowObject, BidiLayout layout,
                                               int columns, int vStart, int vEnd, boolean rowLineWrap) {
        boolean[] selectedLogical = new boolean[columns];
        for (int v = vStart; v <= vEnd; v++) {
            int l = layout.visualToLogical[v];
            selectedLogical[l] = true;
            if (l > 0 && rowObject.wideDisplayCharacterStartingAt(l - 1)) {
                selectedLogical[l - 1] = true;
            }
        }

        char[] line = rowObject.mText;
        int spaceUsed = rowObject.getSpaceUsed();
        int rowOutStart = out.length();
        int lastPrintingOutLen = rowOutStart;

        int c = 0;
        while (c < columns) {
            if (!selectedLogical[c]) {
                c++;
                continue;
            }
            if (c > 0 && rowObject.wideDisplayCharacterStartingAt(c - 1) && selectedLogical[c - 1]) {
                // Skip second half of wide char whose lead half was already emitted.
                c++;
                continue;
            }
            int runEndCol = c + 1;
            while (runEndCol < columns && selectedLogical[runEndCol]) {
                runEndCol++;
            }
            int startIdx = rowObject.findStartOfColumn(c);
            int endIdx = (runEndCol < columns) ? rowObject.findStartOfColumn(runEndCol) : spaceUsed;
            for (int i = startIdx; i < endIdx; i++) {
                char ch = line[i];
                out.append(ch);
                if (ch != ' ') {
                    lastPrintingOutLen = out.length();
                }
            }
            c = runEndCol;
        }

        if (!(rowLineWrap && vEnd == columns - 1)) {
            out.setLength(lastPrintingOutLen);
        }
    }

    private static boolean reorderSlice(char[] chars, int start, int end, int bidiDirection,
                                        int[] activeVisToLog, byte[] levels, LogicalCell[] logicalCells) {
        int len = end - start;
        if (len <= 0) return true;

        Bidi bidi = new Bidi(chars, start, null, 0, len, bidiDirection);
        boolean baseIsLtr = bidi.baseIsLeftToRight();

        if (bidi.isLeftToRight()) {
            for (int i = 0; i < len; i++) {
                int idx = start + i;
                levels[idx] = 0;
                activeVisToLog[idx] = idx;
                logicalCells[idx].isRtl = false;
            }
            return baseIsLtr;
        }

        for (int i = 0; i < len; i++) {
            int idx = start + i;
            byte lvl = (byte) bidi.getLevelAt(i);
            levels[idx] = lvl;
            activeVisToLog[idx] = idx;
            logicalCells[idx].isRtl = ((lvl & 1) != 0);
        }

        adjustTechnicalTokenLevels(chars, start, end, baseIsLtr, levels, logicalCells);
        if (!baseIsLtr) {
            adjustRtlCodeLevels(chars, start, end, levels, logicalCells);
        }

        byte minOdd = Byte.MAX_VALUE;
        byte maxLvl = 0;
        for (int idx = start; idx < end; idx++) {
            byte lvl = levels[idx];
            if (lvl > maxLvl) maxLvl = lvl;
            if ((lvl & 1) != 0 && lvl < minOdd) minOdd = lvl;
        }

        // UAX #9 L2: Reverse contiguous sequences >= lvl from highest level down to lowest odd level.
        if (minOdd <= maxLvl) {
            for (byte lvl = maxLvl; lvl >= minOdd; lvl--) {
                int i = 0;
                while (i < len) {
                    if (levels[start + i] >= lvl) {
                        int runEnd = i + 1;
                        while (runEnd < len && levels[start + runEnd] >= lvl) {
                            runEnd++;
                        }
                        int lo = start + i;
                        int hi = start + runEnd - 1;
                        while (lo < hi) {
                            int tmp = activeVisToLog[lo];
                            activeVisToLog[lo] = activeVisToLog[hi];
                            activeVisToLog[hi] = tmp;
                            lo++;
                            hi--;
                        }
                        i = runEnd;
                    } else {
                        i++;
                    }
                }
            }
        }

        // Preserve [lead, continuation] visual LTR pair order for width-2 characters on odd levels.
        for (int i = start + 1; i < end; i++) {
            int leadIdx = activeVisToLog[i];
            if (logicalCells[leadIdx].displayWidth == 2 && activeVisToLog[i - 1] == leadIdx + 1) {
                activeVisToLog[i - 1] = leadIdx;
                activeVisToLog[i] = leadIdx + 1;
            }
        }
        return baseIsLtr;
    }

    /**
     * Resolves paragraph base direction for non-prompt payloads. Falls back to UAX #9 first-strong
     * direction except when clearly Arabic-dominant prose (or an indented CLI continuation line
     * containing Arabic clauses/punctuation) happens to start with an inline English/code token.
     */
    private static int resolvePayloadBidiDirection(char[] chars, int start, int end, boolean hasShellPrompt) {
        if (hasShellPrompt || end - start <= 0) {
            return Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT;
        }
        // If first strong character is already RTL, default UAX #9 already resolves RTL.
        for (int i = start; i < end; i++) {
            char c = chars[i];
            if (isRtlCharacterDirection(c)) {
                return Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT;
            }
            if (Character.getDirectionality(c) == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
                break;
            }
        }

        int rtlWords = 0;
        int ltrWords = 0;
        boolean hasArabicPunct = false;
        boolean seenRtl = false;
        boolean seenLtrAfterRtl = false;
        boolean hasSplitRtl = false;

        int i = start;
        while (i < end) {
            char c = chars[i];
            if (c == '\u060C' || c == '\u061B' || c == '\u061F') {
                hasArabicPunct = true;
            }
            if (c == ' ') {
                i++;
                continue;
            }
            boolean tokRtl = false;
            boolean tokLtr = false;
            while (i < end && chars[i] != ' ') {
                char tc = chars[i];
                if (tc == '\u060C' || tc == '\u061B' || tc == '\u061F') {
                    hasArabicPunct = true;
                }
                if (isRtlCharacterDirection(tc)) {
                    tokRtl = true;
                } else if (Character.getDirectionality(tc) == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
                    tokLtr = true;
                }
                i++;
            }
            if (tokRtl) {
                rtlWords++;
                if (seenLtrAfterRtl) hasSplitRtl = true;
                seenRtl = true;
            } else if (tokLtr) {
                ltrWords++;
                if (seenRtl) seenLtrAfterRtl = true;
            }
        }

        if (rtlWords >= 3 && rtlWords > ltrWords) {
            return Bidi.DIRECTION_RIGHT_TO_LEFT;
        }
        if (hasArabicPunct && rtlWords >= 2 && rtlWords * 2 >= ltrWords) {
            return Bidi.DIRECTION_RIGHT_TO_LEFT;
        }
        if (start >= 2 && rtlWords >= 2 && rtlWords > ltrWords) {
            return Bidi.DIRECTION_RIGHT_TO_LEFT;
        }
        if (start >= 2 && hasSplitRtl && rtlWords >= 3 && rtlWords * 2 >= ltrWords) {
            return Bidi.DIRECTION_RIGHT_TO_LEFT;
        }
        return Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT;
    }

    /**
     * Keeps contiguous technical tokens (hex hashes like {@code 25f64d98}, issue refs {@code #5179},
     * percentages {@code 100%} / {@code ~60%}, ISO dates {@code 2026-09-26}, semver/branches like
     * {@code 2026.02.12-r1} / {@code 0.118.3-}, ranges {@code 69..83}, ellipses {@code ident...},
     * and signed diffs {@code +6,489} / {@code +892/-177}) on one coherent even LTR level so
     * UAX #9 AN/EN resolution never splits or reverses them.
     */
    private static void adjustTechnicalTokenLevels(char[] chars, int start, int end, boolean baseIsLtr,
                                                   byte[] levels, LogicalCell[] cells) {
        if (end - start < 2) return;
        final byte rtlEmbeddedLtr = 2;

        int i = start;
        while (i < end) {
            if (!isTechTokenChar(chars[i])) {
                i++;
                continue;
            }
            int rawStart = i;
            while (i < end && isTechTokenChar(chars[i])) {
                i++;
            }
            int rawEnd = i;

            int tokStart = rawStart;
            while (tokStart < rawEnd && isTrimmedLeadingTechPunct(chars, tokStart, rawEnd)) {
                tokStart++;
            }
            int tokEnd = rawEnd;
            while (tokEnd > tokStart && isTrimmedTrailingTechPunct(chars, tokStart, tokEnd, end)) {
                tokEnd--;
            }
            if (tokEnd - tokStart < 2) continue;

            boolean hasDigit = false;
            boolean hasAsciiLetter = false;
            boolean hasTechSym = false;
            boolean hasOddOrMixed = false;
            boolean hasLevel0 = false;
            byte firstLvl = levels[tokStart];

            for (int k = tokStart; k < tokEnd; k++) {
                char c = chars[k];
                if (c >= '0' && c <= '9') hasDigit = true;
                else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) hasAsciiLetter = true;
                else if (c == '#' || c == '%' || c == '-' || c == '+' || c == '~'
                        || c == '/' || c == ':' || c == '_' || c == ',') hasTechSym = true;
                else if (c == '.' && k + 1 < tokEnd && chars[k + 1] == '.') hasTechSym = true;

                byte lvl = levels[k];
                if ((lvl & 1) != 0 || lvl != firstLvl) hasOddOrMixed = true;
                if (lvl == 0) hasLevel0 = true;
            }

            boolean identEllipsis = hasAsciiLetter && (tokEnd - tokStart >= 3)
                    && chars[tokEnd - 1] == '.' && chars[tokEnd - 2] == '.';
            if (((hasDigit && (hasAsciiLetter || hasTechSym)) || identEllipsis) && hasOddOrMixed) {
                byte target = (baseIsLtr && hasLevel0) ? (byte) 0 : rtlEmbeddedLtr;
                promoteSpanToLtrLevel(levels, cells, tokStart, tokEnd, target);
            }
        }
    }

    private static boolean isTechTokenChar(char c) {
        return isStrongAsciiLtrChar(c)
                || c == '#' || c == '%' || c == ',' || c == '-' || c == '+'
                || c == '~' || c == '.' || c == '/' || c == '_' || c == ':' || c == '@';
    }

    private static boolean isTrimmedLeadingTechPunct(char[] chars, int idx, int rawEnd) {
        char c = chars[idx];
        if (c == '#') {
            return !(idx + 1 < rawEnd && isStrongAsciiLtrChar(chars[idx + 1]));
        }
        if (c == '+' || c == '-' || c == '~') {
            return !(idx + 1 < rawEnd && chars[idx + 1] >= '0' && chars[idx + 1] <= '9');
        }
        return c == '.' || c == ',' || c == ':' || c == '/' || c == '%';
    }

    private static boolean isTrimmedTrailingTechPunct(char[] chars, int tokStart, int endIdx, int sliceEnd) {
        char c = chars[endIdx - 1];
        if (c == '%') {
            return !(endIdx - 2 >= tokStart && chars[endIdx - 2] >= '0' && chars[endIdx - 2] <= '9');
        }
        if (c == '.') {
            if (endIdx - 2 >= tokStart && chars[endIdx - 2] == '.' && hasAsciiAlnum(chars, tokStart, endIdx - 1)) {
                return false;
            }
            return !(endIdx == sliceEnd && isWrappedTechnicalTokenBeforeDot(chars, tokStart, endIdx - 1));
        }
        if (c == '-') {
            if (endIdx == sliceEnd) {
                for (int k = tokStart; k < endIdx - 1; k++) {
                    char pk = chars[k];
                    if ((pk >= '0' && pk <= '9') || pk == '.' || pk == '/') return false;
                }
            }
            return true;
        }
        return c == ',' || c == ':' || c == '/' || c == '+' || c == '~' || c == '#';
    }

    private static boolean hasAsciiAlnum(char[] chars, int from, int to) {
        for (int k = from; k < to; k++) {
            if (isStrongAsciiLtrChar(chars[k])) return true;
        }
        return false;
    }

    private static boolean isBoxDrawingChar(int cp) {
        return cp >= 0x2500 && cp <= 0x257F;
    }

    private static boolean isVerticalBoxBorder(int cp) {
        return cp == 0x2502 || cp == 0x2503 || cp == 0x2551;
    }

    private static boolean isSpaceOrBoxChar(int cp) {
        return cp == ' ' || isBoxDrawingChar(cp);
    }

    private static boolean isStructuralVerticalBorder(LogicalCell[] cells, int idx, int activeLength, int totalVerticalBorders) {
        if (totalVerticalBorders >= 2) return true;
        boolean leftOk = (idx == 0) || isSpaceOrBoxChar(cells[idx - 1].codePoint);
        boolean rightOk = (idx + 1 >= activeLength) || isSpaceOrBoxChar(cells[idx + 1].codePoint);
        return leftOk && rightOk;
    }

    /**
     * Preserves LTR cohesion of programming expressions and wrapped line-end code punctuation
     * (e.g. {@code func(...)}, {@code grid).}, {@code (c.}, {@code * 0.}, {@code >= 3}) inside RTL
     * paragraphs without altering normal RTL prose punctuation such as lists or quoted Arabic text.
     */
    private static void adjustRtlCodeLevels(char[] chars, int start, int end, byte[] levels, LogicalCell[] cells) {
        if (end - start < 2) return;

        // 0. Paired ASCII quotes ("...", '...', `...`) containing purely LTR text (e.g. versionName "0.118.0").
        for (int i = start; i < end - 1; i++) {
            char q = chars[i];
            if (q != '"' && q != '\'' && q != '`') continue;
            int closeIdx = -1;
            boolean hasRtlInside = false;
            boolean hasStrongLtrInside = false;
            for (int k = i + 1; k < end; k++) {
                char ck = chars[k];
                if (isRtlCharacterDirection(ck)) {
                    hasRtlInside = true;
                    break;
                }
                if (ck == q) {
                    closeIdx = k;
                    break;
                }
                if (isStrongAsciiLtrChar(ck)) hasStrongLtrInside = true;
            }
            if (closeIdx > i + 1 && !hasRtlInside && hasStrongLtrInside) {
                byte target = (i > start && (levels[i - 1] & 1) == 0) ? levels[i - 1] : (byte) 2;
                promoteSpanToLtrLevel(levels, cells, i, closeIdx + 1, target);
                i = closeIdx;
            }
        }

        // 1. Paired ASCII brackets directly attached to a preceding LTR token with no RTL inside: func(...)
        for (int i = start + 1; i < end; i++) {
            char open = chars[i];
            if (!isAsciiOpener(open) || (levels[i] & 1) == 0 || (levels[i - 1] & 1) != 0) continue;
            if (!isCodeTokenLeftNeighbor(chars[i - 1])) continue;
            char close = matchingAsciiCloser(open);
            int depth = 1;
            int closeIdx = -1;
            boolean hasRtlInside = false;
            for (int k = i + 1; k < end; k++) {
                char ck = chars[k];
                if (isRtlCharacterDirection(ck)) {
                    hasRtlInside = true;
                    break;
                }
                if (ck == open) depth++;
                else if (ck == close) {
                    depth--;
                    if (depth == 0) {
                        closeIdx = k;
                        break;
                    }
                }
            }
            if (closeIdx > i && !hasRtlInside) {
                promoteSpanToLtrLevel(levels, cells, i, closeIdx + 1, levels[i - 1]);
            }
        }

        // 2. Unclosed opening bracket directly before an LTR token: (x, (c., (scaleX = 1.0f
        for (int i = start; i < end - 1; i++) {
            char open = chars[i];
            if (!isAsciiOpener(open) || (levels[i] & 1) == 0 || (levels[i + 1] & 1) != 0) continue;
            if (!isStrongAsciiLtrChar(chars[i + 1])) continue;
            char close = matchingAsciiCloser(open);
            int depth = 1;
            boolean hasRtlTail = false;
            for (int k = i + 1; k < end; k++) {
                char ck = chars[k];
                if (isRtlCharacterDirection(ck)) {
                    hasRtlTail = true;
                }
                if (ck == open) depth++;
                else if (ck == close) {
                    depth--;
                    if (depth == 0) break;
                }
            }
            if (depth > 0 && (!hasRtlTail || hasCodeSyntaxBeforeRtl(chars, i + 1, end))) {
                promoteSpanToLtrLevel(levels, cells, i, i + 1, levels[i + 1]);
            }
        }

        // 3. Unmatched closing bracket directly after a code expression: grid)., = 0)
        boolean[] promotedCloser = new boolean[end - start];
        for (int i = start + 1; i < end; i++) {
            char close = chars[i];
            if (!isAsciiCloser(close) || (levels[i] & 1) == 0 || (levels[i - 1] & 1) != 0) continue;
            char open = matchingAsciiOpener(close);
            int depth = 1;
            boolean matchedEarlier = false;
            for (int k = i - 1; k >= start; k--) {
                char ck = chars[k];
                if (ck == close) depth++;
                else if (ck == open) {
                    depth--;
                    if (depth == 0) {
                        matchedEarlier = true;
                        break;
                    }
                }
            }
            if (!matchedEarlier && hasCodeEvidenceBeforeCloser(chars, start, i, levels)) {
                promoteSpanToLtrLevel(levels, cells, i, i + 1, levels[i - 1]);
                promotedCloser[i - start] = true;
            }
        }

        // 4. Bridge '.' immediately separating two LTR tokens (e.g. foo().bar after closing paren promotion).
        for (int i = start + 1; i < end - 1; i++) {
            if ((levels[i] & 1) != 0 && (chars[i] == '.')
                    && (levels[i - 1] & 1) == 0 && (levels[i + 1] & 1) == 0) {
                promoteSpanToLtrLevel(levels, cells, i, i + 1, levels[i - 1]);
            }
        }

        // 5. Trailing '.' or ',' at end of line inside unclosed LTR parens or attached to a promoted closer:
        //    e.g. activeLength,, (c., mFontWidth * 0., grid).
        int openLtrParens = 0;
        for (int i = start; i < end; i++) {
            char c = chars[i];
            if ((levels[i] & 1) == 0) {
                if (isAsciiOpener(c)) openLtrParens++;
                else if (isAsciiCloser(c) && openLtrParens > 0) openLtrParens--;
            }
            if ((c == '.' || c == ',') && (levels[i] & 1) != 0 && i > start && (levels[i - 1] & 1) == 0) {
                boolean afterPromotedCloser = isAsciiCloser(chars[i - 1]) && promotedCloser[i - 1 - start];
                boolean trailingOpenCodePunct = (i == end - 1 && openLtrParens > 0);
                boolean trailingWrappedTechDot = (c == '.' && i == end - 1 && isWrappedTechnicalTokenBeforeDot(chars, start, i));
                if (afterPromotedCloser || trailingOpenCodePunct || trailingWrappedTechDot) {
                    promoteSpanToLtrLevel(levels, cells, i, i + 1, levels[i - 1]);
                }
            }
        }

        // 5b. Unclosed '(' after a space before "<digits> <RTL>" (e.g. "RTL (22 في") is an Arabic
        //     parenthetical opener, not a function call; demote it from LTR level back to RTL base.
        for (int i = start + 1; i < end - 2; i++) {
            if (chars[i] != '(' || (levels[i] & 1) != 0 || chars[i - 1] != ' ') continue;
            if (chars[i + 1] < '0' || chars[i + 1] > '9') continue;
            int d = i + 1;
            while (d < end && chars[d] >= '0' && chars[d] <= '9') d++;
            if (d + 1 >= end || chars[d] != ' ' || !isRtlCharacterDirection(chars[d + 1])) continue;
            boolean hasClose = false;
            for (int k = d + 1; k < end; k++) {
                if (chars[k] == ')') {
                    hasClose = true;
                    break;
                }
            }
            if (!hasClose) {
                levels[i] = 1;
                cells[i].isRtl = true;
                if ((levels[i - 1] & 1) == 0) {
                    levels[i - 1] = 1;
                    cells[i - 1].isRtl = true;
                }
            }
        }

        // 5c. Bridge single space or " / " between two even-level LTR tokens where UAX #9 AN rules
        //     left the separator at RTL level (e.g. "0 commits", "+2367 / -804", 'versionName "0.118.0"').
        for (int i = start + 1; i < end - 1; i++) {
            if (chars[i] == ' ' && (levels[i] & 1) != 0 && (levels[i - 1] & 1) == 0) {
                if ((levels[i + 1] & 1) == 0 && isLtrBridgeLeft(chars[i - 1]) && isLtrBridgeRight(chars[i + 1])) {
                    promoteSpanToLtrLevel(levels, cells, i, i + 1, levels[i - 1]);
                } else if (i + 3 < end && chars[i + 1] == '/' && chars[i + 2] == ' '
                        && (levels[i + 3] & 1) == 0 && isLtrBridgeLeft(chars[i - 1]) && isLtrBridgeRight(chars[i + 3])) {
                    promoteSpanToLtrLevel(levels, cells, i, i + 3, levels[i - 1]);
                    i += 2;
                }
            }
        }

        // 6. Multi-char ASCII operators immediately preceding an LTR token/number (>= 3, <= 5, -> x)
        //    and standalone leading '=' before a promoted closer expression (= 0)).
        for (int i = start; i < end - 2; i++) {
            if (isTwoCharAsciiOperator(chars[i], chars[i + 1]) && ((levels[i] & 1) != 0 || (levels[i + 1] & 1) != 0)) {
                int target = i + 2;
                if (target < end && chars[target] == ' ' && target + 1 < end) target++;
                if (target < end && (levels[target] & 1) == 0 && isStrongAsciiLtrChar(chars[target])) {
                    promoteSpanToLtrLevel(levels, cells, i, target, levels[target]);
                }
            }
        }
        for (int i = start; i < end - 1; i++) {
            if (chars[i] == '=' && (levels[i] & 1) != 0 && (i == start || chars[i - 1] == ' ')) {
                int target = i + 1;
                if (target < end && chars[target] == ' ' && target + 1 < end) target++;
                if (target < end && (levels[target] & 1) == 0 && spanHasPromotedCloser(chars, levels, promotedCloser, start, end, target)) {
                    promoteSpanToLtrLevel(levels, cells, i, target, levels[target]);
                }
            }
        }
    }

    private static void promoteSpanToLtrLevel(byte[] levels, LogicalCell[] cells, int from, int to, byte targetLevel) {
        byte even = ((targetLevel & 1) == 0) ? targetLevel : (byte) (targetLevel + 1);
        for (int k = from; k < to; k++) {
            levels[k] = even;
            cells[k].isRtl = false;
        }
    }

    private static boolean isAsciiOpener(char c) {
        return c == '(' || c == '[' || c == '{';
    }

    private static boolean isAsciiCloser(char c) {
        return c == ')' || c == ']' || c == '}';
    }

    private static char matchingAsciiCloser(char open) {
        if (open == '(') return ')';
        if (open == '[') return ']';
        return '}';
    }

    private static char matchingAsciiOpener(char close) {
        if (close == ')') return '(';
        if (close == ']') return '[';
        return '{';
    }

    private static boolean isStrongAsciiLtrChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    private static boolean hasCodeSyntaxBeforeRtl(char[] chars, int from, int end) {
        char lastNonSpace = 0;
        boolean hasCodeSym = false;
        boolean hasCamelCase = false;
        for (int k = from; k < end; k++) {
            char c = chars[k];
            if (isRtlCharacterDirection(c)) break;
            if (c != ' ') lastNonSpace = c;
            if (c == '=' || c == '_' || c == '/' || c == '.' || c == '(' || c == ')'
                    || c == '[' || c == ']' || c == '+' || c == '*' || c == ';') {
                hasCodeSym = true;
            }
            if (k > from && chars[k - 1] >= 'a' && chars[k - 1] <= 'z' && c >= 'A' && c <= 'Z') {
                hasCamelCase = true;
            }
        }
        if (lastNonSpace == ':') return false;
        return hasCodeSym || hasCamelCase;
    }

    private static boolean isLtrBridgeLeft(char c) {
        return isStrongAsciiLtrChar(c) || c == '%' || c == '.' || c == '"' || c == '\'' || c == '`' || isAsciiCloser(c);
    }

    private static boolean isLtrBridgeRight(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                || c == '"' || c == '\'' || c == '`' || c == '+' || c == '-';
    }

    private static boolean isWrappedTechnicalTokenBeforeDot(char[] chars, int start, int dotIdx) {
        int k = dotIdx - 1;
        boolean hasSlashOrUnderscore = false;
        boolean hasHyphen = false;
        boolean hasDigit = false;
        boolean allDigits = true;
        int len = 0;
        while (k >= start && isTechTokenChar(chars[k])) {
            char c = chars[k];
            len++;
            if (c == '/' || c == '_') hasSlashOrUnderscore = true;
            if (c == '-') hasHyphen = true;
            if (c >= '0' && c <= '9') hasDigit = true;
            else allDigits = false;
            k--;
        }
        return len > 0 && (allDigits || hasSlashOrUnderscore || (hasHyphen && hasDigit));
    }

    private static boolean isCodeTokenLeftNeighbor(char c) {
        return isStrongAsciiLtrChar(c) || c == '_' || isAsciiCloser(c) || c == '>';
    }

    private static boolean hasCodeEvidenceBeforeCloser(char[] chars, int start, int closerIdx, byte[] levels) {
        boolean hasLetterOrCodeSym = false;
        for (int k = closerIdx - 1; k >= start; k--) {
            char c = chars[k];
            if (isRtlCharacterDirection(c)) break;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_'
                    || c == '=' || c == '.' || isAsciiCloser(c)) {
                hasLetterOrCodeSym = true;
                break;
            }
            if ((levels[k] & 1) != 0 && c != ' ') break;
        }
        return hasLetterOrCodeSym;
    }

    private static boolean isTwoCharAsciiOperator(char a, char b) {
        return (a == '>' && b == '=')
                || (a == '<' && b == '=')
                || (a == '!' && b == '=')
                || (a == '=' && b == '=')
                || (a == '-' && b == '>')
                || (a == '=' && b == '>')
                || (a == ':' && b == ':')
                || (a == '&' && b == '&')
                || (a == '|' && b == '|');
    }

    private static boolean spanHasPromotedCloser(char[] chars, byte[] levels, boolean[] promotedCloser,
                                                 int sliceStart, int sliceEnd, int from) {
        for (int k = from; k < sliceEnd && (levels[k] & 1) == 0; k++) {
            if (promotedCloser[k - sliceStart]) return true;
        }
        return false;
    }

    private static void reorderBoxTableCells(LogicalCell[] cells, char[] bidiChars, int activeLength,
                                             int[] activeVisToLog, byte[] levels) {
        int segStart = 0;
        for (int i = 0; i <= activeLength; i++) {
            boolean isBorder = (i == activeLength)
                    || (cells[i].codePoint == 0x2502 || cells[i].codePoint == 0x2503 || cells[i].codePoint == 0x2551);
            if (!isBorder) continue;

            if (i > segStart) {
                int innerStart = segStart;
                while (innerStart < i && cells[innerStart].codePoint == ' ' && cells[innerStart].combiningCount == 0) {
                    innerStart++;
                }
                int innerEnd = i;
                while (innerEnd > innerStart && cells[innerEnd - 1].codePoint == ' ' && cells[innerEnd - 1].combiningCount == 0) {
                    innerEnd--;
                }
                if (innerEnd > innerStart) {
                    reorderSlice(bidiChars, innerStart, innerEnd,
                            Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT, activeVisToLog, levels, cells);
                }
            }
            if (i < activeLength) {
                levels[i] = 0;
                activeVisToLog[i] = i;
                cells[i].isRtl = false;
            }
            segStart = i + 1;
        }
    }

    /**
     * Detects an unambiguous shell/REPL prompt prefix before the first RTL character so prompts
     * remain anchored at visual left while the command/text after them resolves its own UAX #9 direction.
     */
    private static int detectPromptPrefixLength(LogicalCell[] cells, char[] bidiChars, int activeLength) {
        int limit = Math.min(activeLength, PROMPT_SCAN_LIMIT);
        int firstRtl = -1;
        for (int i = 0; i < limit; i++) {
            if (isRtlCharacterDirection(bidiChars[i])) {
                firstRtl = i;
                break;
            }
        }
        if (firstRtl <= 1) return 0;

        for (int k = firstRtl - 2; k >= 0; k--) {
            int cp = cells[k].codePoint;
            if (cells[k + 1].codePoint != ' ') continue;

            boolean strongPrompt = (cp == '$' || cp == '>' || cp == 0x276F || cp == 0x279C
                    || cp == 0x03BB || cp == 0x203A || cp == 0x00BB);
            boolean prefixedPrompt = (cp == '#' || cp == '%') && hasNonSpacePrefix(cells, k);
            if (!strongPrompt && !prefixedPrompt) continue;

            // Avoid splitting prose like "USD$ مرحبا" where '$' is attached to an alphanumeric token.
            if (cp == '$' && k > 0 && Character.isLetterOrDigit(cells[k - 1].codePoint)) {
                continue;
            }
            // Allow leading "> ", indented "  > ", ">>> ", and prefixed "host> ", but exclude "->" / "=>" arrows
            // or mid-prose '>' preceded by non-prompt punctuation.
            if (cp == '>' && k > 0) {
                int prev = cells[k - 1].codePoint;
                if (prev == '-' || prev == '=') continue;
                boolean hasAlnumBefore = false;
                boolean onlySpacesOrChevrons = true;
                for (int j = 0; j < k; j++) {
                    int p = cells[j].codePoint;
                    if (Character.isLetterOrDigit(p)) hasAlnumBefore = true;
                    if (p != ' ' && p != '>') onlySpacesOrChevrons = false;
                }
                if (!hasAlnumBefore && !onlySpacesOrChevrons) continue;
            }

            int end = k + 2;
            while (end < firstRtl && cells[end].codePoint == ' ') {
                end++;
            }
            return end;
        }
        return 0;
    }

    private static boolean hasNonSpacePrefix(LogicalCell[] cells, int endExclusive) {
        for (int i = 0; i < endExclusive; i++) {
            if (cells[i].codePoint != ' ') return true;
        }
        return false;
    }

    private static boolean isRtlCharacterDirection(char ch) {
        byte dir = Character.getDirectionality(ch);
        return dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
                || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING
                || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE;
    }

    private static char mapSupplementaryToDirectionChar(int cp) {
        byte dir = Character.getDirectionality(cp);
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT) return '\u05D0';
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return '\u0627';
        if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return 'A';
        return '\uFFFD';
    }
}
