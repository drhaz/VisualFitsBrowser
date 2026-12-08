package org.cowjumping.VisualFitsBrowser.ImageActions;

import nom.tam.fits.Fits;
import nom.tam.image.compression.hdu.CompressedImageHDU;
import org.cowjumping.FitsUtils.FitsImageFile;
import org.cowjumping.FitsUtils.FitsImageFile.Plane;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImexamDataLocator.ImexamException;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImexamDataLocator.Location;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.cowjumping.VisualFitsBrowser.ImageActions.ImexamTestFiles.N;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ImexamDataLocatorTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** The reply ds9 gives for a key press at 0-based pixel (x, y), with ds9's 6 significant digits. */
    private static String reply(String key, int x, int y, float value, File file, String ext, boolean patched) {
        String v = Float.isNaN(value) ? "nan" : String.format("%.6g", value);
        return String.format("%s %.3f %.3f |%s| %s%s%s", key, x + 1 + 0.2, y + 1 - 0.3, v, file.getAbsolutePath(),
                ext == null ? "" : "[" + ext + "]", patched ? "" : "(cursor)");
    }

    private static Location locate(String reply) throws ImexamException {
        return ImexamDataLocator.locate(Ds9ImexamEvent.parse(reply));
    }

    @Test
    public void readsFloatImage() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        Location loc = locate(reply("r", 30, 40, ImexamTestFiles.floatValue(30, 40), f, null, false));
        assertEquals(30, loc.getPixelX());
        assertEquals(40, loc.getPixelY());

        ImageContainer c = ImexamDataLocator.cutoutAround(loc, 10);
        assertEquals(10, c.getImageDimX());
        assertEquals(10, c.getImageDimY());
        // window offset: ds9 image coordinate of the cutout's first pixel
        assertEquals(26, c.getWindow_Offset_X());
        assertEquals(36, c.getWindow_Offset_Y());
        assertEquals(ImexamTestFiles.floatValue(25, 35), c.rawImageBuffer[0], 0);
        assertEquals(ImexamTestFiles.floatValue(30, 40), c.rawImageBuffer[5 * 10 + 5], 0);
        assertEquals("float.fits", c.MetaInfo.get(ImexamDataLocator.SOURCE_LABEL));
        assertFalse("no GAIN keyword", c.hasGain());
    }

    @Test
    public void matchesNanPixel() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        Location loc = locate(reply("r", 9, 9, Float.NaN, f, null, false));
        assertEquals(9, loc.getPixelX());
    }

    @Test
    public void appliesBzeroAndBlank() throws Exception {
        File f = ImexamTestFiles.int16Image(tmp.getRoot());
        Location loc = locate(reply("r", 3, 4, 60034, f, null, false));
        assertEquals(60034, loc.getPlane().getPixel(3, 4), 0);
        assertTrue(Float.isNaN(loc.getPlane().getPixel(5, 5)));
    }

    @Test
    public void clipsCutoutAtImageEdge() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        Location loc = locate(reply("r", 2, 60, ImexamTestFiles.floatValue(2, 60), f, null, false));
        ImageContainer c = ImexamDataLocator.cutoutAround(loc, 50);
        assertEquals(2 + 25, c.getImageDimX());
        assertEquals(N - 35, c.getImageDimY());
        assertEquals(1, c.getWindow_Offset_X());
        assertEquals(36, c.getWindow_Offset_Y());
        assertEquals(ImexamTestFiles.floatValue(0, 35), c.rawImageBuffer[0], 0);
    }

    @Test
    public void findsMosaicImageThatDs9WithoutPatchMisnames() throws Exception {
        File f = ImexamTestFiles.mosaic(tmp.getRoot());
        // the star of SCI3 is at 0-based pixel 34, 24; ds9 without the patch names SCI1
        float value = ImexamTestFiles.mosaicValue(3, 34, 24);
        Location loc = locate(reply("r", 34, 24, value, f, "SCI1", false));
        assertEquals("SCI3", loc.getPlane().getExtName());

        ImageContainer c = ImexamDataLocator.cutoutAround(loc, 50);
        assertEquals("mosaic.fits[SCI3]", c.MetaInfo.get(ImexamDataLocator.SOURCE_LABEL));
        // the gain is that of SCI3, not of the image ds9 named
        assertTrue(c.hasGain());
        assertEquals(ImexamTestFiles.mosaicGain(3), c.getGain(), 1e-6);
        // the cutout is clipped at the bottom of the image
        int ox = c.getWindow_Offset_X() - 1;
        int oy = c.getWindow_Offset_Y() - 1;
        assertEquals(0, oy);
        assertEquals(value, c.rawImageBuffer[(24 - oy) * c.getImageDimX() + 34 - ox], 0);
    }

    @Test
    public void usesNameFromPatchedDs9() throws Exception {
        File f = ImexamTestFiles.mosaic(tmp.getRoot());
        Location loc = locate(reply("r", 10, 10, ImexamTestFiles.mosaicValue(4, 10, 10), f, "SCI4", true));
        assertEquals("SCI4", loc.getPlane().getExtName());
    }

    @Test
    public void reportsAmbiguousMosaicImage() throws Exception {
        File f = new File(tmp.getRoot(), "ambiguous.fits");
        // two images with the same value at the key press
        Fits fits = new Fits();
        fits.addHDU(new nom.tam.fits.NullDataHDU());
        for (int e = 1; e <= 2; e++) {
            float[][] d = new float[N][N];
            nom.tam.fits.BasicHDU<?> hdu = Fits.makeHDU(d);
            hdu.addValue("EXTNAME", "SCI" + e, "");
            hdu.addValue("DETSEC", e == 1 ? "[1:64,1:64]" : "[65:128,1:64]", "");
            fits.addHDU(hdu);
        }
        fits.write(f);
        fits.close();

        try {
            locate(reply("r", 10, 10, 0, f, "SCI1", false));
            fail("expected an ImexamException");
        } catch (ImexamException e) {
            assertFalse(e.isUseDs9Cutout());
            assertTrue(e.getMessage(), e.getMessage().contains("ambiguous.fits[SCI1], ambiguous.fits[SCI2]"));
        }
        // with the patch, ds9's name decides
        assertEquals("SCI2", locate(reply("r", 10, 10, 0, f, "SCI2", true)).getPlane().getExtName());
    }

    @Test
    public void fallsBackToDs9WhenFileDiffers() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        try {
            locate(reply("r", 30, 40, 1.5f, f, null, false));
            fail("expected an ImexamException");
        } catch (ImexamException e) {
            assertTrue(e.isUseDs9Cutout());
        }
    }

    @Test
    public void fallsBackToDs9WhenFileIsMissing() throws Exception {
        try {
            locate(reply("r", 30, 40, 1.5f, new File(tmp.getRoot(), "missing.fits"), null, false));
            fail("expected an ImexamException");
        } catch (ImexamException e) {
            assertTrue(e.isUseDs9Cutout());
        }
    }

    @Test
    public void offImageIsNotEvaluated() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        try {
            ImexamDataLocator.locate(Ds9ImexamEvent.parse("r 0 0 || " + f.getAbsolutePath()));
            fail("expected an ImexamException");
        } catch (ImexamException e) {
            assertFalse(e.isUseDs9Cutout());
        }
    }

    @Test
    public void readsCompressedDitheredImageAsFullDecompression() throws Exception {
        File f = ImexamTestFiles.compressedFloatImage(tmp.getRoot());
        Plane p = FitsImageFile.open(f).resolve("SCI");
        float[] region = p.read(10, 20, 30, 5);

        Fits fits = new Fits(f);
        float[][] full = (float[][]) ((CompressedImageHDU) fits.getHDU(1)).asImageHDU().getKernel();
        fits.close();
        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 30; x++)
                assertEquals(full[20 + y][10 + x], region[y * 30 + x], 0);
    }

    @Test
    public void vectorCutoutContainsBothEnds() throws Exception {
        File f = ImexamTestFiles.floatImage(tmp.getRoot());
        Location a = locate(reply("v", 10, 20, ImexamTestFiles.floatValue(10, 20), f, null, false));
        Location b = locate(reply("v", 40, 30, ImexamTestFiles.floatValue(40, 30), f, null, false));
        assertTrue(a.isSameImage(b));
        ImageContainer c = ImexamDataLocator.cutoutAround(a, b, 5, 2000);
        int ox = c.getWindow_Offset_X() - 1;
        int oy = c.getWindow_Offset_Y() - 1;
        assertTrue(ox <= 10 - 5 && oy <= 20 - 5);
        assertTrue(ox + c.getImageDimX() > 40 + 5 && oy + c.getImageDimY() > 30);
        assertEquals(ImexamTestFiles.floatValue(40, 30), c.rawImageBuffer[(30 - oy) * c.getImageDimX() + 40 - ox], 0);
    }
}
