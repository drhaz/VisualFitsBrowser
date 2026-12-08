package org.cowjumping.guiUtils;

import org.junit.Test;

import java.awt.image.BufferedImage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

/** The imexam image display must show 18 bit data without wrapping at 65535. */
public class EighteenBitDisplayTest {

    @Test
    public void displayKeepsValuesAbove16Bit() {
        GuideStarDisplayComponent gd = new GuideStarDisplayComponent(100, 100, 0, 262143);
        float[] data = { 100f, 65535f, 70000f, 262143f, -50f, 1234.5f };
        gd.updateImage(data, 3, 2, 1, 1, 0);

        for (int i = 0; i < data.length; i++)
            assertEquals(data[i], gd.RawImage.getRaster().getSampleFloat(i % 3, i / 3, 0), 0);
    }

    @Test
    public void unsignedShortInputIsStillUnsigned() {
        GuideStarDisplayComponent gd = new GuideStarDisplayComponent(100, 100, 0, 65535);
        gd.updateImage(new short[] { (short) 60000, 10 }, 2, 1, 1, 1, 0);
        assertEquals(60000f, gd.RawImage.getRaster().getSampleFloat(0, 0, 0), 0);
        assertEquals(10f, gd.RawImage.getRaster().getSampleFloat(1, 0, 0), 0);
    }

    @Test
    public void zScaleUsesTheFull18BitRange() {
        zScaleTransformOp op = new zScaleTransformOp(0, 262143, 1);
        BufferedImage src = GuideStarDisplayComponent.createFloatImage(3, 1);
        // 70000 used to wrap to 4464 and would then look nearly as dark as 0
        src.getRaster().setSamples(0, 0, 3, 1, 0, new float[] { 0f, 70000f, 262143f });
        BufferedImage dst = op.filter(src, null);

        int dark = op.filterValue(0);
        int bright = op.filterValue(262143);
        assertEquals(dark, dst.getRGB(0, 0) | 0xFF000000);
        assertEquals(op.filterValue(70000), dst.getRGB(1, 0) | 0xFF000000);
        assertEquals(bright, dst.getRGB(2, 0) | 0xFF000000);
        assertNotEquals(op.filterValue(4464), op.filterValue(70000));
    }

    @Test
    public void sliderRangeFollowsTheData() {
        assertEquals(65000, ZScaleSelectorComponent.upperBoundFor(1000), 0);
        assertEquals(65000, ZScaleSelectorComponent.upperBoundFor(65000), 0);
        assertEquals(65535, ZScaleSelectorComponent.upperBoundFor(65001), 0);
        assertEquals(131071, ZScaleSelectorComponent.upperBoundFor(70000), 0);
        assertEquals(262143, ZScaleSelectorComponent.upperBoundFor(200000), 0);
        assertEquals(262143, ZScaleSelectorComponent.upperBoundFor(262143), 0);
        assertEquals(65000, ZScaleSelectorComponent.upperBoundFor(Double.NaN), 0);
    }
}
