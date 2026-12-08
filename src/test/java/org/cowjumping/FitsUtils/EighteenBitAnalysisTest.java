package org.cowjumping.FitsUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Star analysis must not treat 18 bit star pixels as saturated 16 bit pixels. */
public class EighteenBitAnalysisTest {

    private static ImageContainer star(float sky, float peak) {
        int n = 31;
        float[] img = new float[n * n];
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) {
                double r2 = (x - 15) * (x - 15) + (y - 15) * (y - 15);
                img[y * n + x] = (float) (sky + peak * Math.exp(-r2 / (2 * 2.0 * 2.0)));
            }
        ImageContainer gs = new ImageContainer();
        gs.setImage(img, n, n);
        return gs;
    }

    @Test
    public void peakOf18BitStarIsFound() {
        ImageContainer gs = star(1000, 200000);
        CentroidSupport.findSkyandPeak(gs, 2, 3);
        assertEquals(201000, gs.getPeak(), 1);
        assertEquals(15, gs.getPeakX(), 0);
        assertEquals(15, gs.getPeakY(), 0);
    }

    @Test
    public void saturatedPixelsAreStillIgnoredIn16BitData() {
        ImageContainer gs = star(1000, 64000);
        gs.rawImageBuffer[15 * 31 + 15] = 65535; // saturated centre
        CentroidSupport.findSkyandPeak(gs, 2, 3);
        assertEquals(CentroidSupport.SATURATION_16BIT,
                CentroidSupport.saturationLimit(gs.rawImageBuffer), 0);
        // the saturated centre is skipped; the brightest neighbour is found
        assertEquals(1000 + 64000 * Math.exp(-1 / 8.0), gs.getPeak(), 1);
    }

    @Test
    public void saturationLimitFollowsBitDepth() {
        assertEquals(CentroidSupport.SATURATION_16BIT, CentroidSupport.saturationLimit(new float[] { 1, 65535 }), 0);
        assertEquals(CentroidSupport.SATURATION_18BIT, CentroidSupport.saturationLimit(new float[] { 1, 70000 }), 0);
        assertEquals(Float.POSITIVE_INFINITY, CentroidSupport.saturationLimit(new float[] { 1, 300000 }), 0);
    }

    @Test
    public void pixelAccessorsKeepTheValue() {
        ImageContainer gs = new ImageContainer();
        gs.setImage(new float[4], 2, 2);
        gs.setPixel(1, 1, 250000);
        gs.setPixel(0, 1, -20);
        assertEquals(250000, gs.getPixel(1, 1), 0);
        assertEquals(-20, gs.getPixel(0, 1), 0);
    }
}
