package org.cowjumping.VisualFitsBrowser.ImageActions;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Replies as ds9 8.7 gives them to Ds9ImexamEvent.IEXAM_MACRO. */
public class Ds9ImexamEventTest {

    @Test
    public void parsesReplyOfPatchedDs9() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("r 29.75625 30.33125 |2500| /data/mef.fits[SCI2]");
        assertEquals("r", e.getKey());
        assertEquals(29.75625, e.getX(), 0);
        assertEquals(30.33125, e.getY(), 0);
        assertEquals(2500., e.getValue(), 0);
        assertTrue(e.isOnImage());
        assertEquals("/data/mef.fits", e.getFileName());
        assertEquals("SCI2", e.getExtSpec());
        assertTrue(e.isCursorFileName());
    }

    @Test
    public void recognizesDs9WithoutPatch() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("x 39.7 20.35 |4500| /data/mef.fits[SCI1](cursor)");
        assertFalse(e.isCursorFileName());
        assertEquals("/data/mef.fits", e.getFileName());
        assertEquals("SCI1", e.getExtSpec());
    }

    @Test
    public void keepsSpacesAndBracketsInFileNames() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("r 1 2 |3| /my data/run [2]/file 1.fits.fz[SCI,2]");
        assertEquals("/my data/run [2]/file 1.fits.fz", e.getFileName());
        assertEquals("SCI,2", e.getExtSpec());
    }

    @Test
    public void fileWithoutExtension() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("r 4.96875 59.947917 |88184.2| /data/t_float.fits");
        assertEquals("/data/t_float.fits", e.getFileName());
        assertNull(e.getExtSpec());
        assertEquals(88184.2, e.getValue(), 0);
    }

    @Test
    public void offImage() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("r 0 0 || /data/t_float.fits");
        assertFalse(e.isOnImage());
        assertNull(e.getValue());
    }

    @Test
    public void nanPixel() {
        Ds9ImexamEvent e = Ds9ImexamEvent.parse("x 9.5729167 10.385417 |nan| /data/t_float.fits");
        assertTrue(e.isOnImage());
        assertTrue(Double.isNaN(e.getValue()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsReplyOfOtherRequest() {
        // the reply to "iexam key coordinate image"
        Ds9ImexamEvent.parse("r 21.73125 37.31875");
    }
}
