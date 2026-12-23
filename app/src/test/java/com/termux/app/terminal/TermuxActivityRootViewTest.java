package com.termux.app.terminal;

import android.app.Application;
import android.graphics.Insets;
import android.view.View;
import android.view.WindowInsets;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static android.view.View.MeasureSpec.EXACTLY;
import static android.view.View.MeasureSpec.makeMeasureSpec;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class TermuxActivityRootViewTest {

    private static final int HEIGHT = 2340;
    private static final int STATUS_BAR = 66;
    private static final int FULL_IME = HEIGHT - STATUS_BAR;

    private TermuxActivityRootView root;
    private View editor;

    @Before
    public void setUp() {
        root = new TermuxActivityRootView(RuntimeEnvironment.getApplication());
        root.setFitsSystemWindows(true);
        root.setOnApplyWindowInsetsListener(new TermuxActivityRootView.WindowInsetsListener());
        editor = new View(root.getContext());
        editor.setFocusableInTouchMode(true);
        root.addView(editor, MATCH_PARENT, MATCH_PARENT);
        applyInsets(833, 833);
        assertTrue(editor.requestFocus());
    }

    @Test
    public void testFullHeightImeDuringKeyboardSwitch() {
        int initialHeight = editor.getHeight();
        assertTrue(initialHeight > 0);
        applyInsets(FULL_IME, FULL_IME);
        assertEquals(initialHeight, editor.getHeight());
        assertTrue(editor.hasFocus());

        applyInsets(864, 864);
        assertEquals(864, root.getPaddingBottom());
        applyInsets(0, 0);
        assertEquals(0, root.getPaddingBottom());
    }

    @Test
    public void testFullHeightImeOutsideSystemWindowInsets() {
        applyInsets(48, FULL_IME);
        assertEquals(48, root.getPaddingBottom());
    }

    private void applyInsets(int systemBottom, int imeHeight) {
        // fitsSystemWindows reads the legacy system window insets, which can include the IME.
        root.dispatchApplyWindowInsets(new WindowInsets.Builder()
            .setSystemWindowInsets(Insets.of(0, STATUS_BAR, 0, systemBottom))
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, imeHeight))
            .build());
        root.measure(makeMeasureSpec(1080, EXACTLY), makeMeasureSpec(HEIGHT, EXACTLY));
        root.layout(0, 0, 1080, HEIGHT);
    }
}
