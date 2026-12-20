package com.termux.view;

import junit.framework.TestCase;

public class MainScreenLayoutHeightResolverTest extends TestCase {

    public void testNormalImeToggleUsesMeasuredBaseline() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Portrait, keyboard closed: baseline measured at 2100 px.
        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
        // Keyboard opens smoothly across intermediate frames.
        assertEquals(2100, resolver.resolve(1700, 1080, 2400, true, 0, 400, false));
        assertEquals(2100, resolver.resolve(1300, 1080, 2400, true, 0, 800, false));
        // Keyboard dismissed: exact match with baseline.
        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
    }

    public void testRotateWithImeOpenConvergesAndDismissCausesNoJump() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Portrait baseline -> keyboard opens.
        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
        assertEquals(2100, resolver.resolve(1300, 1080, 2400, true, 0, 800, false));

        // Rotate to landscape (2400x1080, true unobscured height = 900 px) while IME stays open.
        // Frame 1: transient wrong/partial shrink (e.g. inset/layout mid-transition yields 760).
        int transientHeight = resolver.resolve(460, 2400, 1080, true, 0, 300, false);
        assertEquals(760, transientHeight);

        // Frame 2: steady landscape keyboard (viewHeight=380, layoutImeShrink=520 -> 900).
        // Must NOT stay pinned at transient 760 because estimates are never locked as baseline.
        assertEquals(900, resolver.resolve(380, 2400, 1080, true, 0, 520, false));

        // Dismiss keyboard in landscape: real viewHeight is 900, identical to steady estimate.
        assertEquals(900, resolver.resolve(900, 2400, 1080, false, 0, 0, false));

        // Re-open keyboard in landscape: now locked to measured baseline 900.
        assertEquals(900, resolver.resolve(380, 2400, 1080, true, 0, 520, false));
    }

    public void testRotateWithStalePaddingResidueDoesNotPoisonMeasuredBaseline() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Portrait with IME active.
        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
        assertEquals(2100, resolver.resolve(1300, 1080, 2400, true, 0, 800, false));

        // Rotation transient where insets briefly report imeActive=false while old padding still
        // shrinks the layout by 500 px (viewHeight=400, true unobscured=900).
        assertEquals(900, resolver.resolve(400, 2400, 1080, false, 0, 500, false));

        // Next frame: IME confirmed active at steady landscape height (viewHeight=380, shrink=520).
        assertEquals(900, resolver.resolve(380, 2400, 1080, true, 0, 520, false));

        // Dismiss keyboard: unobscured height remains 900 without jump.
        assertEquals(900, resolver.resolve(900, 2400, 1080, false, 0, 0, false));
    }

    public void testStackedPaddingAndBottomMarginOnRotation() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Landscape rotation with IME active: padding/frame shrinks 420 px + Gboard candidate bar
        // adds 100 px bottomMargin -> total layout shrink is 520 px (viewHeight=380, unobscured=900).
        assertEquals(900, resolver.resolve(380, 2400, 1080, true, 100, 520, false));

        // Dismiss keyboard: both padding and bottomMargin clear, viewHeight returns to 900.
        assertEquals(900, resolver.resolve(900, 2400, 1080, false, 0, 0, false));
    }

    public void testFloatingImeZeroShrinkDoesNotInflateHeight() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Entering landscape directly with a floating IME (insets active, 0 layout shrink).
        assertEquals(900, resolver.resolve(900, 2400, 1080, true, 0, 0, false));
        assertEquals(900, resolver.resolve(900, 2400, 1080, false, 0, 0, false));
    }

    public void testToolbarGeometryInvalidationWhileImeOpen() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Measured baseline with toolbar hidden: 2100 px.
        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
        // Keyboard opens (800 px shrink -> viewHeight=1300).
        assertEquals(2100, resolver.resolve(1300, 1080, 2400, true, 0, 800, false));

        // Extra-keys toolbar (120 px) shown while keyboard stays open.
        resolver.invalidateBaseline();
        assertEquals(1980, resolver.resolve(1180, 1080, 2400, true, 0, 800, false));

        // Dismiss keyboard: real viewHeight is 1980, matching updated estimate with zero jump.
        assertEquals(1980, resolver.resolve(1980, 1080, 2400, false, 0, 0, false));
    }

    public void testMultiWindowBypassResetsStateAndReacquiresAfterExit() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        assertEquals(2100, resolver.resolve(2100, 1080, 2400, false, 0, 0, false));
        // Enter multi-window: always return raw viewHeight and drop cached baseline.
        assertEquals(950, resolver.resolve(950, 1080, 1200, true, 0, 400, true));

        // Exit multi-window while IME is still visible: must re-estimate, not reuse stale 2100.
        assertEquals(1980, resolver.resolve(1180, 1080, 2400, true, 0, 800, false));
        assertEquals(1980, resolver.resolve(1980, 1080, 2400, false, 0, 0, false));
    }

    public void testEstimatedHeightClampedToRootHeight() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();

        // Guard against any pathological shrink exceeding rootHeight.
        assertEquals(1080, resolver.resolve(900, 2400, 1080, true, 0, 500, false));
    }

    public void testRowCountStableAcrossRotateOpenAndDismiss() {
        MainScreenLayoutHeightResolver resolver = new MainScreenLayoutHeightResolver();
        final int lineSpacing = 40;
        final int lineSpacingAndAscent = 10;

        int portraitOpenLayoutH = resolver.resolve(2100, 1080, 2400, false, 0, 0, false);
        int portraitImeLayoutH = resolver.resolve(1300, 1080, 2400, true, 0, 800, false);
        assertEquals(toRows(portraitOpenLayoutH, lineSpacing, lineSpacingAndAscent),
            toRows(portraitImeLayoutH, lineSpacing, lineSpacingAndAscent));

        // Rotate to landscape with keyboard open: PTY picks up landscape rows once.
        int landscapeImeLayoutH = resolver.resolve(380, 2400, 1080, true, 0, 520, false);
        int landscapeRowsWithIme = toRows(landscapeImeLayoutH, lineSpacing, lineSpacingAndAscent);
        assertTrue(landscapeRowsWithIme < toRows(portraitOpenLayoutH, lineSpacing, lineSpacingAndAscent));

        // Dismiss keyboard in landscape: row count must not change again.
        int landscapeDismissedLayoutH = resolver.resolve(900, 2400, 1080, false, 0, 0, false);
        assertEquals(landscapeRowsWithIme,
            toRows(landscapeDismissedLayoutH, lineSpacing, lineSpacingAndAscent));
    }

    private static int toRows(int heightPx, int lineSpacing, int lineSpacingAndAscent) {
        return Math.max(4, (heightPx - lineSpacingAndAscent) / lineSpacing);
    }
}
