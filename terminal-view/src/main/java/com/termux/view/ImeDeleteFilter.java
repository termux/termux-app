package com.termux.view;

import android.view.KeyEvent;

/**
 * Decides when the deletions an IME requests with
 * {@link android.view.inputmethod.InputConnection#deleteSurroundingText(int, int)} are sent to the
 * terminal as {@link KeyEvent#KEYCODE_DEL} key events, and which ones are dropped.
 *
 * Some keyboards like SwiftKey remove a trailing space typed with them when the enter key is
 * pressed, i.e "word |" -> "word|\n", which may be done to remove a space they auto inserted after
 * a word. In a terminal, the space may have been typed in the middle of a command line, like
 * "rm -rf| dir" and removing it changes the command.
 *
 * Deletions are kept pending until the IME is done with the current edit: until the batch edit
 * ends, or until the flush scheduled with {@link Callbacks#scheduleFlush()} runs, or until any other
 * input is received. If that input is the enter key and the pending deletions would only remove
 * whitespace committed by the IME itself, they are dropped.
 */
class ImeDeleteFilter {

    interface Callbacks {
        /** Send {@code count} {@link KeyEvent#KEYCODE_DEL} key events to the terminal. */
        void sendDeleteKeys(int count);

        /** Schedule a call to {@link #flushPendingDeletes()} after the current input is handled. */
        void scheduleFlush();

        /** Cancel a call scheduled with {@link #scheduleFlush()}. */
        void cancelScheduledFlush();

        /** Called when {@code count} pending deletions were dropped. */
        void onPendingDeletesDropped(int count);
    }

    /** Max length of {@link #mCommittedTail}. */
    static final int COMMITTED_TAIL_MAX_LENGTH = 64;

    private final Callbacks mCallbacks;

    /**
     * The tail of the text committed by the IME and sent to the terminal, minus the characters
     * deleted by the IME since. Used to know what text a deletion requested by the IME refers to,
     * since the IME editable is cleared after each commit.
     */
    private final StringBuilder mCommittedTail = new StringBuilder();

    /** Number of characters the IME requested to delete that have not been sent yet. */
    private int mPendingDeleteCount = 0;

    private int mBatchEditNesting = 0;

    ImeDeleteFilter(Callbacks callbacks) {
        mCallbacks = callbacks;
    }

    void onBeginBatchEdit() {
        mBatchEditNesting++;
    }

    void onEndBatchEdit() {
        // Defer the flush instead of flushing right away, in case the IME sends the enter key right
        // after ending the batch edit that deleted the trailing whitespace.
        if (mBatchEditNesting > 0 && --mBatchEditNesting == 0) schedulePendingDeletesFlush();
    }

    void onCloseConnection() {
        // The IME may never end a batch edit if it is switched, hidden or dies, so reset the
        // nesting and do not lose any deletes still pending.
        mBatchEditNesting = 0;
        flushPendingDeletes();
    }

    void onDeleteSurroundingText(int leftLength) {
        if (leftLength <= 0) return;
        mPendingDeleteCount += leftLength;
        if (mBatchEditNesting == 0) schedulePendingDeletesFlush();
    }

    /** Must be called before text committed by the IME is sent to the terminal. */
    void onCommitText(CharSequence text) {
        // The AOSP keyboard and descendants send the enter key as "\n" text.
        boolean isEnter = text.length() > 0 && (text.charAt(0) == '\n' || text.charAt(0) == '\r');
        if (!isEnter || !dropPendingDeletesIfOfCommittedWhitespace())
            flushPendingDeletes();

        mCommittedTail.append(text);
        if (mCommittedTail.length() > COMMITTED_TAIL_MAX_LENGTH)
            mCommittedTail.delete(0, mCommittedTail.length() - COMMITTED_TAIL_MAX_LENGTH);
    }

    /** Must be called before a key event sent by the IME is sent to the terminal. */
    void onSendKeyEvent(int keyCode, int action) {
        boolean isDown = action == KeyEvent.ACTION_DOWN;
        if (keyCode != KeyEvent.KEYCODE_ENTER || !isDown || !dropPendingDeletesIfOfCommittedWhitespace())
            flushPendingDeletes();

        if (isDown) {
            if (keyCode == KeyEvent.KEYCODE_DEL)
                mCommittedTail.setLength(Math.max(0, mCommittedTail.length() - 1));
            else if (!isCursorKey(keyCode))
                mCommittedTail.setLength(0);
        }
    }

    /**
     * Cursor keys do not change what the IME thinks it committed last. SwiftKey still removes its
     * trailing space before the enter key after its arrow keys moved the cursor, i.e typing the
     * space in "rm -rf |dir", moving to "rm -rf dir|" and pressing enter would delete the last "r".
     */
    private static boolean isCursorKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_MOVE_HOME:
            case KeyEvent.KEYCODE_MOVE_END:
                return true;
            default:
                return false;
        }
    }

    void flushPendingDeletes() {
        mCallbacks.cancelScheduledFlush();
        int count = mPendingDeleteCount;
        if (count <= 0) return;
        mPendingDeleteCount = 0;

        mCommittedTail.setLength(Math.max(0, mCommittedTail.length() - count));
        mCallbacks.sendDeleteKeys(count);
    }

    /**
     * Drop the pending deletes if they would only remove whitespace the IME committed itself.
     *
     * @return Returns {@code true} if the pending deletes were dropped.
     */
    private boolean dropPendingDeletesIfOfCommittedWhitespace() {
        int count = mPendingDeleteCount;
        int tailLength = mCommittedTail.length();
        if (count <= 0 || count > tailLength) return false;
        for (int i = tailLength - count; i < tailLength; i++) {
            if (!Character.isWhitespace(mCommittedTail.charAt(i))) return false;
        }

        mCallbacks.cancelScheduledFlush();
        mPendingDeleteCount = 0;
        mCommittedTail.setLength(0);
        mCallbacks.onPendingDeletesDropped(count);
        return true;
    }

    private void schedulePendingDeletesFlush() {
        if (mPendingDeleteCount <= 0) return;
        mCallbacks.cancelScheduledFlush();
        mCallbacks.scheduleFlush();
    }

}
