package org.cowjumping.FitsUtils;

import nom.tam.fits.Header;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FitsImageFileGainTest {

    private static Header header(Object... keyValues) throws Exception {
        Header h = new Header();
        for (int i = 0; i < keyValues.length; i += 2) {
            Object v = keyValues[i + 1];
            if (v instanceof Double)
                h.addValue((String) keyValues[i], (Double) v, "");
            else
                h.addValue((String) keyValues[i], (String) v, "");
        }
        return h;
    }

    @Test
    public void gainFromTheImageHeader() throws Exception {
        assertEquals(1.6, FitsImageFile.Plane.gainOf(header("GAIN", 1.6), header("GAIN", 9.0)), 0);
    }

    @Test
    public void gainFromThePrimaryHeaderIfTheImageHasNone() throws Exception {
        assertEquals(2.2, FitsImageFile.Plane.gainOf(header(), header("GAIN", 2.2)), 0);
    }

    @Test
    public void noGain() throws Exception {
        assertNull(FitsImageFile.Plane.gainOf(header(), header()));
        assertNull(FitsImageFile.Plane.gainOf(header(), null));
        assertNull("zero is not a gain", FitsImageFile.Plane.gainOf(header("GAIN", 0.0), null));
        assertNull("negative is not a gain", FitsImageFile.Plane.gainOf(header("GAIN", -1.0), null));
    }

    @Test
    public void dataInElectronsHaveGainOne() throws Exception {
        assertEquals(1.0, FitsImageFile.Plane.gainOf(header("GAIN", 1.6, "BUNIT", "electron"), null), 0);
        assertEquals(1.0, FitsImageFile.Plane.gainOf(header("GAIN", 1.6), header("BUNIT", "ELECTRONS")), 0);
        assertTrue(FitsImageFile.Plane.isInElectrons("e-"));
        assertFalse(FitsImageFile.Plane.isInElectrons("ADU"));
        assertFalse(FitsImageFile.Plane.isInElectrons(null));
    }
}
