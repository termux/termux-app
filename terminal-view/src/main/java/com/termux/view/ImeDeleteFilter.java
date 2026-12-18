package com.termux.view;

import android.view.KeyEvent;

/**
 * Decides when the deletions an IME requests with
 * {@link android.view.inputmethod.InputConnection#deleteSurroundingText(int, int)} are sent to the
 * terminal as {@link KeyEvent#KEYCODE_DEL} key events.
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

    private final Callbacks mCallbacks;

    ImeDeleteFilter(Callbacks callbacks) {
        mCallbacks = callbacks;
    }

    void onBeginBatchEdit() {
    }

    void onEndBatchEdit() {
    }

    void onCloseConnection() {
    }

    void onDeleteSurroundingText(int leftLength) {
        if (leftLength > 0) mCallbacks.sendDeleteKeys(leftLength);
    }

    /** Must be called before text committed by the IME is sent to the terminal. */
    void onCommitText(CharSequence text) {
    }

    /** Must be called before a key event sent by the IME is sent to the terminal. */
    void onSendKeyEvent(int keyCode, int action) {
    }

    void flushPendingDeletes() {
    }

}
