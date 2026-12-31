package com.termux.app.api.file;

import android.app.AlertDialog;
import android.content.Intent;
import android.widget.EditText;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class FileReceiverActivityTest {

    @Test
    @Config(sdk = 33)
    public void testShareTextWithLongTitle() {
        // The .txt suffix pushes the suggested name past the single-line EditText limit.
        String title = String.join("", Collections.nCopies(5000, "a"));
        Intent intent = new Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Shared text")
            .putExtra(Intent.EXTRA_TITLE, title);

        try (ActivityController<FileReceiverActivity> controller =
                 Robolectric.buildActivity(FileReceiverActivity.class, intent)) {
            controller.setup();
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            EditText input = (EditText) dialog.getCurrentFocus();
            Assert.assertEquals(title, input.getText().toString());
            Assert.assertEquals(input.length(), input.getSelectionStart());
            Assert.assertEquals(input.length(), input.getSelectionEnd());
            dialog.dismiss();
        }
    }

    @Test
    public void testIsSharedTextAnUrl() {
        List<String> validUrls = new ArrayList<>();
        validUrls.add("http://example.com");
        validUrls.add("https://example.com");
        validUrls.add("https://example.com/path/parameter=foo");
        validUrls.add("magnet:?xt=urn:btih:d540fc48eb12f2833163eed6421d449dd8f1ce1f&dn=Ubuntu+desktop+19.04+%2864bit%29&tr=udp%3A%2F%2Ftracker.openbittorrent.com%3A80&tr=udp%3A%2F%2Ftracker.publicbt.com%3A80&tr=udp%3A%2F%2Ftracker.ccc.de%3A80");
        for (String url : validUrls) {
            Assert.assertTrue(FileReceiverActivity.isSharedTextAnUrl(url));
        }

        List<String> invalidUrls = new ArrayList<>();
        invalidUrls.add("a test with example.com");
        invalidUrls.add("");
        invalidUrls.add(null);
        for (String url : invalidUrls) {
            Assert.assertFalse(FileReceiverActivity.isSharedTextAnUrl(url));
        }
    }

}
