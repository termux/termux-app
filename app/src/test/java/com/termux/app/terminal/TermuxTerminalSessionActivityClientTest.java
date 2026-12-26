package com.termux.app.terminal;

import com.termux.shared.termux.settings.properties.TermuxPropertyConstants;
import com.termux.shared.termux.settings.properties.TermuxSharedProperties;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class TermuxTerminalSessionActivityClientTest {

    @Test
    public void testSystemBarColorPropertiesAreRegistered() {
        Assert.assertTrue(TermuxPropertyConstants.TERMUX_APP_PROPERTIES_LIST.contains(TermuxPropertyConstants.KEY_STATUS_BAR_COLOR));
        Assert.assertTrue(TermuxPropertyConstants.TERMUX_APP_PROPERTIES_LIST.contains(TermuxPropertyConstants.KEY_NAVIGATION_BAR_COLOR));
    }

    @Test
    public void testColorPropertyParsing() {
        Assert.assertEquals(Integer.valueOf(0xFF112233),
            TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, TermuxPropertyConstants.KEY_STATUS_BAR_COLOR, "#112233"));
        Assert.assertEquals(Integer.valueOf(0x80112233),
            TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, TermuxPropertyConstants.KEY_NAVIGATION_BAR_COLOR, " #80112233 "));
        Assert.assertNull(TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, TermuxPropertyConstants.KEY_STATUS_BAR_COLOR, null));
        Assert.assertNull(TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, TermuxPropertyConstants.KEY_STATUS_BAR_COLOR, "   "));
        Assert.assertNull(TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, TermuxPropertyConstants.KEY_STATUS_BAR_COLOR, "not-a-color"));
    }

    @Test
    public void testLightColorLuminanceThreshold() {
        Assert.assertFalse(TermuxTerminalSessionActivityClient.isLightColor(0xFF000000));
        Assert.assertTrue(TermuxTerminalSessionActivityClient.isLightColor(0xFFFFFFFF));
        Assert.assertFalse(TermuxTerminalSessionActivityClient.isLightColor(0xFF808080));
        Assert.assertTrue(TermuxTerminalSessionActivityClient.isLightColor(0xFFC0C0C0));
    }

}
