package com.termux.view;

/**
 * Resolves the unobscured main-screen height of {@link TerminalView} across IME transitions,
 * rotations, and toolbar geometry changes.
 *
 * <p>A measured baseline (captured with no active IME for the current root window geometry) is
 * tracked separately from a layout-derived estimate (used when entering a new window geometry
 * while the IME is already visible). Estimates are never locked as a baseline, so intermediate
 * rotation or IME animation frames cannot pin a stale height and trigger an extra PTY resize
 * when the keyboard is later dismissed.
 */
final class MainScreenLayoutHeightResolver {

    private int mRootWidth;
    private int mRootHeight;
    private int mUnobscuredHeight;
    private boolean mHasMeasuredBaseline;
    private boolean mWasImeActive;

    void reset() {
        mRootWidth = 0;
        mRootHeight = 0;
        mUnobscuredHeight = 0;
        mHasMeasuredBaseline = false;
        mWasImeActive = false;
    }

    void invalidateBaseline() {
        mUnobscuredHeight = 0;
        mHasMeasuredBaseline = false;
    }

    int resolve(int viewHeight, int rootWidth, int rootHeight,
                boolean insetsImeActive, int rootBottomMargin,
                int layoutImeShrinkPx, boolean bypass) {
        if (bypass) {
            reset();
            return viewHeight;
        }

        int shrinkPx = Math.max(0, layoutImeShrinkPx);
        boolean imeActive = insetsImeActive
            || rootBottomMargin > 0
            || (mWasImeActive && shrinkPx > 0);
        mWasImeActive = imeActive;

        boolean sameGeometry = (rootWidth == mRootWidth && rootHeight == mRootHeight);

        if (!imeActive) {
            mRootWidth = rootWidth;
            mRootHeight = rootHeight;
            mUnobscuredHeight = viewHeight;
            mHasMeasuredBaseline = true;
            return viewHeight;
        }

        if (sameGeometry && mHasMeasuredBaseline && mUnobscuredHeight >= viewHeight) {
            return mUnobscuredHeight;
        }

        int estimated = viewHeight + shrinkPx;
        if (rootHeight >= viewHeight) {
            estimated = Math.min(rootHeight, estimated);
        }
        mRootWidth = rootWidth;
        mRootHeight = rootHeight;
        mUnobscuredHeight = Math.max(viewHeight, estimated);
        mHasMeasuredBaseline = false;
        return mUnobscuredHeight;
    }
}
