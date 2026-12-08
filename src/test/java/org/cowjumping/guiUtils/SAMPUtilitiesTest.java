package org.cowjumping.guiUtils;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public class SAMPUtilitiesTest {

    @Test
    public void ds9IsLaunchedWithZscaleAndTheExtension() {
        File patch = new File("/home/me/.VisualFitsBrowser-ds9.tcl");
        assertEquals(Arrays.asList("/usr/bin/ds9", "-samp", "connect", "-zscale", "-source", patch.getAbsolutePath()),
                SAMPUtilities.ds9Command("/usr/bin/ds9", patch));
    }

    @Test
    public void ds9IsLaunchedWithZscaleWithoutTheExtension() {
        assertEquals(Arrays.asList("/usr/bin/ds9", "-samp", "connect", "-zscale"),
                SAMPUtilities.ds9Command("/usr/bin/ds9", null));
    }
}
