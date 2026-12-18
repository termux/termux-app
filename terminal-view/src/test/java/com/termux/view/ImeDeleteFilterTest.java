package com.termux.view;

import android.view.KeyEvent;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ImeDeleteFilterTest {

    /** The input sent to the terminal, in order. */
    private final List<String> mOutput = new ArrayList<>();
    private boolean mFlushScheduled;
    private int mDroppedCount;
    private ImeDeleteFilter mFilter;

    @Before
    public void setUp() {
        mFilter = new ImeDeleteFilter(new ImeDeleteFilter.Callbacks() {
            @Override
            public void sendDeleteKeys(int count) {
                for (int i = 0; i < count; i++) mOutput.add("DEL");
            }

            @Override
            public void scheduleFlush() {
                mFlushScheduled = true;
            }

            @Override
            public void cancelScheduledFlush() {
                mFlushScheduled = false;
            }

            @Override
            public void onPendingDeletesDropped(int count) {
                mDroppedCount += count;
            }
        });
    }

    private void commitText(String text) {
        mFilter.onCommitText(text);
        mOutput.add(text);
    }

    private void sendKey(int keyCode) {
        mFilter.onSendKeyEvent(keyCode, KeyEvent.ACTION_DOWN);
        mOutput.add(keyCode == KeyEvent.KEYCODE_ENTER ? "ENTER" : "KEY_" + keyCode);
        mFilter.onSendKeyEvent(keyCode, KeyEvent.ACTION_UP);
    }

    private void runScheduledFlush() {
        if (mFlushScheduled) {
            mFlushScheduled = false;
            mFilter.flushPendingDeletes();
        }
    }

    private void assertOutput(String... expected) {
        assertEquals(Arrays.asList(expected), mOutput);
    }

    /** SwiftKey: "rm -rf| dir" + space + enter must not delete the space. */
    @Test
    public void trailingSpaceDeletedBeforeEnterKey_isDropped() {
        commitText(" ");
        mFilter.onDeleteSurroundingText(1);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput(" ", "ENTER");
        assertEquals(1, mDroppedCount);
        assertFalse(mFlushScheduled);
    }

    /** The AOSP keyboard and descendants send the enter key as "\n" text. */
    @Test
    public void trailingSpaceDeletedBeforeNewlineText_isDropped() {
        commitText(" ");
        mFilter.onDeleteSurroundingText(1);
        commitText("\n");

        assertOutput(" ", "\n");
        assertEquals(1, mDroppedCount);
    }

    @Test
    public void trailingSpaceDeletedInBatchEndedBeforeEnterKey_isDropped() {
        commitText(" ");
        mFilter.onBeginBatchEdit();
        mFilter.onDeleteSurroundingText(1);
        mFilter.onEndBatchEdit();
        assertTrue(mFlushScheduled);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput(" ", "ENTER");
        assertFalse(mFlushScheduled);
    }

    @Test
    public void backspace_isSentOnceIdle() {
        commitText("abc");
        mFilter.onDeleteSurroundingText(1);
        assertOutput("abc");
        assertTrue(mFlushScheduled);

        runScheduledFlush();
        assertOutput("abc", "DEL");

        // A later space and enter are not affected by the earlier backspace.
        commitText("d");
        sendKey(KeyEvent.KEYCODE_ENTER);
        assertOutput("abc", "DEL", "d", "ENTER");
        assertEquals(0, mDroppedCount);
    }

    @Test
    public void backspaceOfNonWhitespaceBeforeEnter_isSentBeforeEnter() {
        commitText("abc");
        mFilter.onDeleteSurroundingText(1);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput("abc", "DEL", "ENTER");
        assertEquals(0, mDroppedCount);
    }

    @Test
    public void backspaceBeforeOtherText_isSentBeforeText() {
        commitText("ab ");
        mFilter.onDeleteSurroundingText(1);
        commitText("c");

        assertOutput("ab ", "DEL", "c");
    }

    /** Samsung keyboard 'Auto check spelling' replaces the word with a corrected one. */
    @Test
    public void autoCorrection_sendsDeletesBeforeCorrectedText() {
        commitText("teh");
        mFilter.onBeginBatchEdit();
        mFilter.onDeleteSurroundingText(3);
        assertFalse(mFlushScheduled);
        commitText("the ");
        mFilter.onEndBatchEdit();

        assertOutput("teh", "DEL", "DEL", "DEL", "the ");
        assertFalse(mFlushScheduled);
    }

    @Test
    public void deleteOfMoreThanCommittedWhitespaceBeforeEnter_isSent() {
        commitText("a ");
        mFilter.onDeleteSurroundingText(2);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput("a ", "DEL", "DEL", "ENTER");
    }

    @Test
    public void trailingSpaceDeletedBeforeEnterAfterImeCursorKeys_isDropped() {
        // SwiftKey arrow keys move the cursor to the end of the line, but SwiftKey still removes
        // the space it committed before sending enter.
        commitText(" ");
        sendKey(KeyEvent.KEYCODE_DPAD_RIGHT);
        sendKey(KeyEvent.KEYCODE_MOVE_END);
        mFilter.onDeleteSurroundingText(1);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput(" ", "KEY_" + KeyEvent.KEYCODE_DPAD_RIGHT, "KEY_" + KeyEvent.KEYCODE_MOVE_END, "ENTER");
        assertEquals(1, mDroppedCount);
    }

    @Test
    public void deleteOfWhitespaceBeforeOtherKey_isSent() {
        // A key that is not a cursor key changes the text before the cursor, so the deletion may
        // not be of the space the IME committed.
        commitText(" ");
        sendKey(KeyEvent.KEYCODE_TAB);
        mFilter.onDeleteSurroundingText(1);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput(" ", "KEY_" + KeyEvent.KEYCODE_TAB, "DEL", "ENTER");
    }

    @Test
    public void deleteKeyEventsFromIme_updateCommittedText() {
        // "a " + DEL key leaves "a", so a deletion of 1 before enter is not of whitespace.
        commitText("a ");
        sendKey(KeyEvent.KEYCODE_DEL);
        mFilter.onDeleteSurroundingText(1);
        sendKey(KeyEvent.KEYCODE_ENTER);

        assertOutput("a ", "KEY_" + KeyEvent.KEYCODE_DEL, "DEL", "ENTER");
    }

    @Test
    public void closeConnection_sendsDeletesOfUnfinishedBatchEdit() {
        commitText("abc");
        mFilter.onBeginBatchEdit();
        mFilter.onDeleteSurroundingText(3);
        mFilter.onCloseConnection();

        assertOutput("abc", "DEL", "DEL", "DEL");

        // The batch edit nesting is reset, so a later deletion is sent once idle.
        mFilter.onDeleteSurroundingText(1);
        assertTrue(mFlushScheduled);
    }

}
