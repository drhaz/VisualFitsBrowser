package org.cowjumping.guiUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Expected labels are those of jsky's Convert.shortString, which RangeSlider.shortString replaces. */
public class RangeSliderTest {

    @Test
    public void boundLabels() {
        assertEquals("0", RangeSlider.shortString(0));
        assertEquals("65000", RangeSlider.shortString(65000));
        assertEquals("262143", RangeSlider.shortString(262143));
        assertEquals("-50", RangeSlider.shortString(-50));
        assertEquals("0.500", RangeSlider.shortString(0.5));
        assertEquals("1234.568", RangeSlider.shortString(1234.5678));
        assertEquals("-0.750", RangeSlider.shortString(-0.75));
        assertEquals("0", RangeSlider.shortString(Double.NaN));
    }
}
